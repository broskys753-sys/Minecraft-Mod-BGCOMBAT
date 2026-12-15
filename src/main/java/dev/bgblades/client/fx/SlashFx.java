package dev.bgblades.client.fx;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.bgblades.BGBlades;
import dev.bgblades.combat.CombatAction;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * The dark side of the cuts, drawn in the world:
 * <ul>
 *   <li>blade trails - a black ribbon with a dark red rim swept by each blade while it cuts (sampled from the
 *   blade itself every frame by BladeRenderer, so it follows the real arc of the animation);</li>
 *   <li>slash marks - a black cut hanging in the air where a blade went through the target, crimson round the
 *   edges: one per light hit, an X for the cross slash and a big X for the execution slash.</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, value = Dist.CLIENT)
public final class SlashFx {
    private static final ResourceLocation TRAIL = new ResourceLocation(BGBlades.MOD_ID, "textures/entity/trail.png");
    private static final ResourceLocation SLASH = new ResourceLocation(BGBlades.MOD_ID, "textures/entity/slash.png");
    private static final int FULL_BRIGHT = 0xF000F0;

    private SlashFx() {}

    // ================================================================== trails
    private record Sample(Vec3 inner, Vec3 outer, float time) {}

    private static final class Trail {
        final ArrayDeque<Sample> samples = new ArrayDeque<>();
        float from = Float.MAX_VALUE, to = -1f, life = 3.5f;
        boolean heavy;
        /** Malakor's kama: a trail in the red of his kama's aura. */
        boolean poison;
    }

    /** entity id -> {right trail, left trail} */
    private static final Map<Integer, Trail[]> TRAILS = new HashMap<>();

    /** The cuts' own clock: the game's, except in a slow motion (slowMo), when it runs at 'slowScale'. */
    private static double clock;
    private static long clockAt = Long.MIN_VALUE;
    private static long slowUntil;
    private static float slowScale = 1f;

    /** Slow motion for the cuts (trails, arcs, flashes, marks) until game time 'until', at 'scale' of the speed. */
    public static void slowMo(long until, float scale) {
        slowUntil = until;
        slowScale = scale;
    }

    private static float now(float partial) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return 0f;
        long gt = level.getGameTime();
        if (clockAt == Long.MIN_VALUE || gt < clockAt || gt - clockAt > 200) {
            clock = gt % 100000L;
            clockAt = gt;
        }
        while (clockAt < gt) {
            clock += clockAt < slowUntil ? slowScale : 1.0;
            clockAt++;
        }
        float k = gt < slowUntil ? slowScale : 1f;
        return (float) (clock % 100000.0) + partial * k;
    }

    /** When each blade of this attack is cutting: {right from, right to, left from, left to} in ticks after the start. */
    private static float[] windows(CombatAction a) {
        return switch (a) {
            case M1_1, AIR_M1_1 -> new float[]{2.5f, 8f, -1, -1};
            case M1_2, AIR_M1_2 -> new float[]{-1, -1, 2.5f, 8f};
            case M1_3 -> new float[]{4f, 8f, 7f, 11.5f};
            case AIR_M1_3 -> new float[]{4f, 8f, -1, -1};
            case M1_4 -> new float[]{10f, 16f, 10f, 16f};
            case DASH_SLASH -> new float[]{2.5f, 7.5f, -1, -1};
            case MK_M1_1 -> new float[]{2.5f, 7.5f, -1, -1};
            case MK_M1_2 -> new float[]{-1, -1, 2.5f, 7.5f};
            case MK_M1_3 -> new float[]{1.5f, 6f, -1, -1};
            case MK_M1_4 -> new float[]{3.5f, 9.5f, -1, -1};
            case MK_OA_M1_2 -> new float[]{2.5f, 7.5f, -1, -1};
            case MK_OA_M1_2_L -> new float[]{-1, -1, 2.5f, 7.5f};
            case MK_OA_M1_3_L -> new float[]{-1, -1, 1.5f, 6f};
            case MK_OA_M1_4_L -> new float[]{-1, -1, 3.5f, 9.5f};
            case MK_DASH_X -> new float[]{1.5f, 6f, 1.5f, 6f};
            case MK_S1_CUT1 -> new float[]{-1, -1, 1.5f, 7f};
            case BLADE_SPIN -> new float[]{6f, 23f, 6f, 23f};
            case MK_S1_CUT2 -> new float[]{2.5f, 8.5f, -1, -1};
            case MK_S1_FINAL -> new float[]{6.5f, 10.5f, 6.5f, 10.5f};
            case MK_S2_STORM -> new float[]{5f, 65f, 5f, 65f};
            case RUSH_UPCUT -> new float[]{2.5f, 9f, -1, -1};
            case COUNTER_BURST -> new float[]{3f, 8.5f, -1, -1};
            case FL_COMBO -> new float[]{1f, 27f, 5f, 27f};
            case FL_FINISH -> new float[]{4f, 9f, 4f, 9f};
            default -> null;
        };
    }

    /** An attack started: its blades leave trails during their cuts. */
    public static void arm(Entity e, CombatAction action) {
        float[] w = windows(action);
        Boolean oneArm = dev.bgblades.client.ClientLimbs.oneArmRight(e);
        if (oneArm != null && action.isMalakorAttack()) {
            // Malakor with one arm: the trail of the kama left, as its own one-arm cut
            w = windows(action.oneArm(oneArm));
        } else if (oneArm != null && action.comboIndex() >= 0 && action != CombatAction.M1_4_AIR_KICK) {
            // one arm left: only its blade cuts (the 4th is a kick)
            if (action == CombatAction.M1_4) return;
            float a = action == CombatAction.M1_3 ? 3.5f : 2.5f, b = action == CombatAction.M1_3 ? 9f : 8f;
            w = oneArm ? new float[]{a, b, -1, -1} : new float[]{-1, -1, a, b};
        }
        if (w == null) return;
        float t = now(0f);
        Trail[] tr = TRAILS.computeIfAbsent(e.getId(), k -> new Trail[]{new Trail(), new Trail()});
        boolean heavy = action.isFinisher() || action == CombatAction.MK_S1_FINAL || action == CombatAction.RUSH_UPCUT || action == CombatAction.COUNTER_BURST
                || action == CombatAction.FL_COMBO || action == CombatAction.FL_FINISH;
        for (int side = 0; side < 2; side++) {
            float a = w[side * 2], b = w[side * 2 + 1];
            if (a < 0) continue;
            tr[side].from = t + a;
            tr[side].to = t + b;
            tr[side].heavy = heavy;
            tr[side].life = heavy ? 6f : 3.5f;
            tr[side].poison = action.isMalakorAttack() || action == CombatAction.MK_S2_STORM || action == CombatAction.MK_S1_CUT1 || action == CombatAction.MK_S1_CUT2
                    || action == CombatAction.MK_S1_FINAL;
        }
    }

    /** Trails for a stretch of a longer move: w = {right from, right to, left from, left to} ticks from now (-1 = no),
     *  life = how long a piece of trail lasts (ticks), poison = Malakor's red. */
    public static void armWindows(Entity e, float[] w, float life, boolean heavy, boolean poison) {
        float t = now(0f);
        Trail[] tr = TRAILS.computeIfAbsent(e.getId(), k -> new Trail[]{new Trail(), new Trail()});
        for (int side = 0; side < 2; side++) {
            float a = w[side * 2], b = w[side * 2 + 1];
            if (a < 0) continue;
            tr[side].from = t + a;
            tr[side].to = t + b;
            tr[side].heavy = heavy;
            tr[side].life = life;
            tr[side].poison = poison;
        }
    }

    /** Stops the trails of an entity (it was hit, it started something else). */
    public static void disarm(Entity e) {
        Trail[] tr = TRAILS.get(e.getId());
        if (tr != null) for (Trail t : tr) t.to = -1f;
    }

    /** BladeRenderer: where a blade is this frame (world space), base of the cutting part and tip. */
    public static void sample(Entity e, boolean right, Vec3 inner, Vec3 outer, float partial) {
        Trail[] tr = TRAILS.get(e.getId());
        if (tr == null) return;
        Trail t = tr[right ? 0 : 1];
        float time = now(partial);
        if (time < t.from || time > t.to) return;
        Sample last = t.samples.peekLast();
        if (last != null && time - last.time < 0.12f) return;
        t.samples.addLast(new Sample(inner, outer, time));
        while (t.samples.size() > 80) t.samples.pollFirst();
    }

    // ================================================================== slash marks
    private record Mark(Vec3 centre, Vec3 dir, Vec3 side, double length, double width, float born, float life, boolean heavy, boolean poison) {}

    private static final List<Mark> MARKS = new ArrayList<>();

    /**
     * A cut in the air at the target: a black slash in the plane facing the attacker.
     *
     * @param angle degrees from the attacker's horizontal: 0 = level right-left, +45 = "/" (high right to low left
     *              as the attacker sees it), -45 = "\"
     */
    public static void mark(Entity attacker, Vec3 at, double angle, double length, double width, boolean heavy) {
        boolean poison = attacker != null && dev.bgblades.client.ClientCharacters.isMalakor(attacker);
        mark(attacker, at, angle, length, width, heavy, heavy ? 9f : 6f, poison, 0.35);
    }

    /** A cut in the air: life in ticks, poison = Malakor's (in his aura's red), inset = how far toward the attacker from 'at'. */
    public static void mark(Entity attacker, Vec3 at, double angle, double length, double width, boolean heavy, float life,
                            boolean poison, double inset) {
        Vec3 face;
        if (attacker != null) {
            Vec3 d = at.subtract(attacker.position().add(0, at.y - attacker.getY(), 0));
            face = d.horizontalDistanceSqr() < 1e-4 ? Vec3.directionFromRotation(0, attacker.getYRot()) : new Vec3(d.x, 0, d.z).normalize();
        } else {
            face = new Vec3(0, 0, 1);
        }
        Vec3 up = new Vec3(0, 1, 0);
        Vec3 rightOfAttacker = face.cross(up).normalize().scale(-1); // attacker's right as it faces the target
        double a = Math.toRadians(angle);
        Vec3 dir = rightOfAttacker.scale(Math.cos(a)).add(up.scale(Math.sin(a))).normalize();
        Vec3 side = dir.cross(face).normalize();
        // slightly in front of the body, toward the attacker
        Vec3 c = at.subtract(face.scale(inset));
        MARKS.add(new Mark(c, dir, side, length, width, now(0f), life, heavy, poison));
    }

    // ================================================================== cut rings and cut lines (the spin)
    /** A circle cut through the air round c, in the plane across 'normal', growing r0 -> r1; white = a burning white
     *  line (with a black edge), else a band of darkness. */
    private record Ring(Vec3 c, Vec3 normal, double r0, double r1, double width, float born, float life, boolean white) {}

    /** A straight cut through the air: a burning white line with a black edge, opening fast and fading. */
    private record Line(Vec3 c, Vec3 dir, Vec3 side, double length, double width, float born, float life) {}

    /** A crescent cut stroke in the air (the storm): part of a circle round c in the plane (x, y), from angle a0 over
     *  'sweep' radians; drawn in a few ticks from its start to its end, thick in the middle, thin at both ends, always
     *  turned to the camera; then it shrinks from its start and fades. Red (Malakor's aura) with a bright core. */
    private record Arc(Vec3 c, Vec3 x, Vec3 y, double radius, double grow, double a0, double sweep, double width, float born, float life, float tone, int style) {}

    /** Arc styles (bits): DARK = black ink (alpha blended) instead of red; FLAT = lying in its own plane (on the
     *  ground) instead of turned to the camera; UNIFORM = the same width all along (a band, not a crescent);
     *  HOLD = it stays whole and fades where it is (ground scars) instead of shrinking from its start. */
    public static final int DARK = 1, FLAT = 2, UNIFORM = 4, HOLD = 8;

    private static final List<Arc> ARCS = new ArrayList<>();

    /** A straight flash of a blade going through: a long thin streak, white-gold core with an orange glow. */
    private record Flash(Vec3 c, Vec3 dir, double length, double width, float born, float life, boolean dark, boolean red) {}

    private static final List<Flash> FLASHES = new ArrayList<>();

    public static void arc(Vec3 c, Vec3 normal, double radius, double grow, double a0, double sweep, double width, float life) {
        arc(c, normal, radius, grow, a0, sweep, width, life, 1f);
    }

    /** tone: 1 = bright blood red, lower = darker crimson. */
    public static void arc(Vec3 c, Vec3 normal, double radius, double grow, double a0, double sweep, double width, float life, float tone) {
        Vec3 n = normal.normalize();
        Vec3 x = Math.abs(n.y) < 0.9 ? n.cross(new Vec3(0, 1, 0)).normalize() : n.cross(new Vec3(1, 0, 0)).normalize();
        Vec3 y = n.cross(x).normalize();
        ARCS.add(new Arc(c, x, y, radius, grow, a0, sweep, width, now(0f), life, tone, 0));
    }

    /** A crescent cut stroke from direction 'from' to direction 'to' round c (the short way, in their plane). */
    public static void arcFromTo(Vec3 c, Vec3 from, Vec3 to, double radius, double grow, double width, float life, float tone) {
        Vec3 x = from.normalize();
        Vec3 t = to.normalize();
        Vec3 y = t.subtract(x.scale(t.dot(x)));
        if (y.lengthSqr() < 1e-6) return;
        y = y.normalize();
        double sweep = Math.acos(Mth.clamp(x.dot(t), -1.0, 1.0));
        ARCS.add(new Arc(c, x, y, radius, grow, 0.0, sweep, width, now(0f), life, tone, 0));
    }

    public static void flash(Vec3 c, Vec3 dir, double length, double width, float life) {
        FLASHES.add(new Flash(c, dir.normalize(), length, width, now(0f), life, false, false));
    }

    /** A black streak (ink) instead of the gold one. */
    public static void darkFlash(Vec3 c, Vec3 dir, double length, double width, float life) {
        FLASHES.add(new Flash(c, dir.normalize(), length, width, now(0f), life, true, false));
    }

    /** A red streak (Malakor's red, a bright core) instead of the gold one. */
    public static void redFlash(Vec3 c, Vec3 dir, double length, double width, float life) {
        FLASHES.add(new Flash(c, dir.normalize(), length, width, now(0f), life, false, true));
    }

    /**
     * An arc round c in the horizontal plane (normal up), at angle a0 (radians from the x axis 'east', toward
     * 'south'... in the frame given by fx/fz: a0 measured from fx toward fz) over sweep, styled (DARK | FLAT | ...).
     */
    public static void arcStyled(Vec3 c, Vec3 x, Vec3 y, double radius, double grow, double a0, double sweep, double width, float life, int style) {
        ARCS.add(new Arc(c, x.normalize(), y.normalize(), radius, grow, a0, sweep, width, now(0f), life, 1f, style));
    }

    private static void drawArc(VertexConsumer vc, PoseStack.Pose ps, Vec3 cam, Arc ar, float age) {
        boolean dark = (ar.style & DARK) != 0, flat = (ar.style & FLAT) != 0, uniform = (ar.style & UNIFORM) != 0, hold = (ar.style & HOLD) != 0;
        float head = Mth.clamp(age / 1.6f, 0f, 1f);
        head = 1f - (1f - head) * (1f - head);
        float tail = Mth.clamp((age - ar.life * 0.45f) / (ar.life * 0.55f), 0f, 1f);
        float fade = 1f - tail * tail;
        if (hold) {
            float k2 = Mth.clamp((age - ar.life * 0.5f) / (ar.life * 0.5f), 0f, 1f);
            fade = 1f - k2;
            tail = 0f;
        }
        if (head - tail < 0.02f) return;
        Matrix4f m = ps.pose();
        Matrix3f nm = ps.normal();
        // passes: a wide red glow, the deep red body, a thin bright core
        float k = ar.tone;
        float[][] pass = dark
                ? new float[][]{{1.8f, 0.1f, 0.1f, 0.11f, 0.3f * k}, {1.0f, 0.015f, 0.015f, 0.02f, 0.95f * k}}
                : new float[][]{{2.0f, 1.0f * k, 0.08f * k, 0.06f * k, 0.28f}, {1.0f, 0.88f * k, 0.02f, 0.03f, 0.95f},
                {0.3f, 1.0f, 0.18f + 0.3f * k, 0.12f + 0.22f * k, 0.8f * k}};
        int seg = Math.max(22, (int) (Math.abs(ar.sweep) * 12));
        for (float[] pp : pass) {
            Vec3 pin = null, pout = null;
            float pa = 0;
            for (int i = 0; i <= seg; i++) {
                double u = tail + (head - tail) * i / (double) seg;
                double th = ar.a0 + ar.sweep * u;
                double rad = ar.radius * (1 + ar.grow * u);
                Vec3 radial = ar.x.scale(Math.cos(th)).add(ar.y.scale(Math.sin(th)));
                Vec3 tan = ar.x.scale(-Math.sin(th)).add(ar.y.scale(Math.cos(th)));
                Vec3 p = ar.c.add(radial.scale(rad));
                Vec3 side = flat ? radial : tan.cross(p.subtract(cam));
                if (side.lengthSqr() < 1e-8) side = radial;
                side = side.normalize();
                // crescent: thick in the middle of the stroke, sharp at both ends (a band: the same all along)
                double prof = uniform ? 1.0 : Math.pow(Math.sin(Math.PI * u), 0.8);
                double w = ar.width * pp[0] * prof * (0.55 + 0.45 * fade) * 0.5;
                Vec3 in = p.subtract(side.scale(w)).subtract(cam), out = p.add(side.scale(w)).subtract(cam);
                float a = pp[4] * fade;
                if (pin != null) {
                    v(vc, m, nm, pin, 0.5f, 0f, pp[1], pp[2], pp[3], pa);
                    v(vc, m, nm, pout, 0.5f, 1f, pp[1], pp[2], pp[3], pa);
                    v(vc, m, nm, out, 0.5f, 1f, pp[1], pp[2], pp[3], a);
                    v(vc, m, nm, in, 0.5f, 0f, pp[1], pp[2], pp[3], a);
                    v(vc, m, nm, in, 0.5f, 0f, pp[1], pp[2], pp[3], a);
                    v(vc, m, nm, out, 0.5f, 1f, pp[1], pp[2], pp[3], a);
                    v(vc, m, nm, pout, 0.5f, 1f, pp[1], pp[2], pp[3], pa);
                    v(vc, m, nm, pin, 0.5f, 0f, pp[1], pp[2], pp[3], pa);
                }
                pin = in;
                pout = out;
                pa = a;
            }
        }
    }

    private static void drawFlash(VertexConsumer vc, PoseStack.Pose ps, Vec3 cam, Flash f, float age) {
        float open = Mth.clamp(age / 0.8f, 0f, 1f);
        float fade = Mth.clamp(age < f.life * 0.3f ? 1f : 1f - (age - f.life * 0.3f) / (f.life * 0.7f), 0f, 1f);
        Matrix4f m = ps.pose();
        Matrix3f nm = ps.normal();
        Vec3 c = f.c.subtract(cam);
        Vec3 side = f.dir.cross(f.c.subtract(cam));
        side = side.lengthSqr() < 1e-8 ? new Vec3(0, 1, 0) : side.normalize();
        float[][] pass = f.dark ? new float[][]{{2.6f, 0.12f, 0.12f, 0.13f, 0.35f}, {1.0f, 0.01f, 0.01f, 0.015f, 0.95f}}
                : f.red ? new float[][]{{2.8f, 1.0f, 0.08f, 0.06f, 0.5f}, {1.0f, 0.9f, 0.02f, 0.03f, 0.95f}, {0.3f, 1.0f, 0.5f, 0.45f, 0.9f}}
                : new float[][]{{3.0f, 1.0f, 0.5f, 0.08f, 0.55f}, {1.0f, 1.0f, 0.86f, 0.4f, 0.95f}, {0.35f, 1.0f, 1.0f, 0.92f, 1.0f}};
        for (float[] pp : pass) {
            double len = f.length * (0.25 + 0.75 * open) * (pp[0] > 2 ? 1.05 : 1.0);
            double wid = f.width * pp[0] * (0.3 + 0.7 * fade);
            Vec3 d = f.dir.scale(len * 0.5), sd = side.scale(wid * 0.5);
            float a = pp[4] * fade;
            Vec3 p0 = c.subtract(d), p1 = c.add(sd), p2 = c.add(d), p3 = c.subtract(sd);
            v(vc, m, nm, p0, 0.02f, 0.5f, pp[1], pp[2], pp[3], a);
            v(vc, m, nm, p1, 0.5f, 1f, pp[1], pp[2], pp[3], a);
            v(vc, m, nm, p2, 0.98f, 0.5f, pp[1], pp[2], pp[3], a);
            v(vc, m, nm, p3, 0.5f, 0f, pp[1], pp[2], pp[3], a);
            v(vc, m, nm, p3, 0.5f, 0f, pp[1], pp[2], pp[3], a);
            v(vc, m, nm, p2, 0.98f, 0.5f, pp[1], pp[2], pp[3], a);
            v(vc, m, nm, p1, 0.5f, 1f, pp[1], pp[2], pp[3], a);
            v(vc, m, nm, p0, 0.02f, 0.5f, pp[1], pp[2], pp[3], a);
        }
    }

    private static final List<Ring> RINGS = new ArrayList<>();
    private static final List<Line> LINES = new ArrayList<>();

    public static void ring(Vec3 c, Vec3 normal, double r0, double r1, double width, float life, boolean white) {
        RINGS.add(new Ring(c, normal.normalize(), r0, r1, width, now(0f), life, white));
    }

    /** A white cut line at c along dir; it faces 'face' (its flat side turned that way). */
    public static void line(Vec3 c, Vec3 dir, Vec3 face, double length, double width, float life) {
        Vec3 d = dir.normalize();
        Vec3 side = d.cross(face).normalize();
        if (side.lengthSqr() < 1e-6) side = d.cross(new Vec3(0, 1, 0)).normalize();
        LINES.add(new Line(c, d, side, length, width, now(0f), life));
    }

    private static void drawRing(VertexConsumer vc, PoseStack.Pose ps, Vec3 cam, Ring rg, float age) {
        float k = Mth.clamp(age / rg.life, 0f, 1f);
        double rad = rg.r0 + (rg.r1 - rg.r0) * (1 - (1 - k) * (1 - k));
        float fade = k < 0.3f ? 1f : 1f - (k - 0.3f) / 0.7f;
        Vec3 n = rg.normal;
        Vec3 x = Math.abs(n.y) < 0.9 ? n.cross(new Vec3(0, 1, 0)).normalize() : n.cross(new Vec3(1, 0, 0)).normalize();
        Vec3 y = n.cross(x).normalize();
        int seg = 56;
        Matrix4f m = ps.pose();
        Matrix3f nm = ps.normal();
        for (int pass = 0; pass < 2; pass++) {
            boolean core = pass == 1;
            if (core && !rg.white) continue;
            double w = rg.width * (core ? 0.5 : 1.0) * (0.5 + 0.5 * fade);
            float r = core ? 1f : 0f, g = core ? 1f : 0f, b = core ? 1f : 0.01f, a = (core ? 1f : 0.8f) * fade;
            for (int i = 0; i < seg; i++) {
                double a0 = Math.PI * 2 * i / seg, a1 = Math.PI * 2 * (i + 1) / seg;
                Vec3 d0 = x.scale(Math.cos(a0)).add(y.scale(Math.sin(a0))), d1 = x.scale(Math.cos(a1)).add(y.scale(Math.sin(a1)));
                Vec3 p0 = rg.c.add(d0.scale(rad - w)).subtract(cam), p1 = rg.c.add(d0.scale(rad + w)).subtract(cam);
                Vec3 p2 = rg.c.add(d1.scale(rad + w)).subtract(cam), p3 = rg.c.add(d1.scale(rad - w)).subtract(cam);
                v(vc, m, nm, p0, 0.5f, 0f, r, g, b, a);
                v(vc, m, nm, p1, 0.5f, 1f, r, g, b, a);
                v(vc, m, nm, p2, 0.5f, 1f, r, g, b, a);
                v(vc, m, nm, p3, 0.5f, 0f, r, g, b, a);
                v(vc, m, nm, p3, 0.5f, 0f, r, g, b, a);
                v(vc, m, nm, p2, 0.5f, 1f, r, g, b, a);
                v(vc, m, nm, p1, 0.5f, 1f, r, g, b, a);
                v(vc, m, nm, p0, 0.5f, 0f, r, g, b, a);
            }
        }
    }

    private static void drawLine(VertexConsumer vc, PoseStack.Pose ps, Vec3 cam, Line ln, float age) {
        float open = Mth.clamp(age / 1.2f, 0f, 1f);
        float fade = Mth.clamp(age < ln.life * 0.35f ? 1f : 1f - (age - ln.life * 0.35f) / (ln.life * 0.65f), 0f, 1f);
        Matrix4f m = ps.pose();
        Matrix3f nm = ps.normal();
        for (int pass = 0; pass < 2; pass++) {
            boolean core = pass == 1;
            double len = ln.length * (0.3 + 0.7 * open) * (core ? 1.0 : 1.06);
            double wid = ln.width * (core ? 0.35 : 1.6) * (0.4 + 0.6 * fade);
            float r = core ? 1f : 0f, g = core ? 1f : 0f, b = core ? 1f : 0.01f, a = (core ? 1f : 0.75f) * fade;
            Vec3 c = ln.c.subtract(cam), d = ln.dir.scale(len * 0.5), sd = ln.side.scale(wid * 0.5);
            // tapered: a diamond, thickest in the middle
            Vec3 p0 = c.subtract(d), p1 = c.add(sd), p2 = c.add(d), p3 = c.subtract(sd);
            v(vc, m, nm, p0, 0.02f, 0.5f, r, g, b, a);
            v(vc, m, nm, p1, 0.5f, 1f, r, g, b, a);
            v(vc, m, nm, p2, 0.98f, 0.5f, r, g, b, a);
            v(vc, m, nm, p3, 0.5f, 0f, r, g, b, a);
            v(vc, m, nm, p3, 0.5f, 0f, r, g, b, a);
            v(vc, m, nm, p2, 0.98f, 0.5f, r, g, b, a);
            v(vc, m, nm, p1, 0.5f, 1f, r, g, b, a);
            v(vc, m, nm, p0, 0.02f, 0.5f, r, g, b, a);
        }
    }

    // ================================================================== drawing
    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            TRAILS.clear();
            MARKS.clear();
            RINGS.clear();
            LINES.clear();
            ARCS.clear();
            FLASHES.clear();
            return;
        }
        float time = now(event.getPartialTick());
        if (TRAILS.isEmpty() && MARKS.isEmpty() && RINGS.isEmpty() && LINES.isEmpty() && ARCS.isEmpty() && FLASHES.isEmpty()) return;
        Vec3 cam = event.getCamera().getPosition();
        PoseStack.Pose ps = event.getPoseStack().last();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        RenderType trailType = RenderType.entityTranslucentEmissive(TRAIL);
        RenderType slashType = RenderType.entityTranslucentEmissive(SLASH);
        boolean drew = false;

        Iterator<Map.Entry<Integer, Trail[]>> it = TRAILS.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Integer, Trail[]> en = it.next();
            boolean alive = false;
            for (Trail t : en.getValue()) {
                while (!t.samples.isEmpty() && time - t.samples.peekFirst().time > t.life) t.samples.pollFirst();
                if (!t.samples.isEmpty() || time <= t.to) alive = true;
                if (t.samples.size() < 2) continue;
                VertexConsumer vc = buffers.getBuffer(trailType);
                drawTrail(vc, ps, cam, t, time, true);   // the crimson rim, wider
                drawTrail(vc, ps, cam, t, time, false);  // the black blade path
                drew = true;
            }
            if (!alive) it.remove();
        }

        Iterator<Mark> mi = MARKS.iterator();
        while (mi.hasNext()) {
            Mark m = mi.next();
            float age = time - m.born;
            if (age > m.life || age < -1f) {
                mi.remove();
                continue;
            }
            VertexConsumer vc = buffers.getBuffer(slashType);
            drawMark(vc, ps, cam, m, age, true);
            drawMark(vc, ps, cam, m, age, false);
            drew = true;
        }
        Iterator<Ring> ri = RINGS.iterator();
        while (ri.hasNext()) {
            Ring rg = ri.next();
            float age = time - rg.born;
            if (age > rg.life || age < -1f) {
                ri.remove();
                continue;
            }
            drawRing(buffers.getBuffer(slashType), ps, cam, rg, age);
            drew = true;
        }
        Iterator<Line> li = LINES.iterator();
        while (li.hasNext()) {
            Line ln = li.next();
            float age = time - ln.born;
            if (age > ln.life || age < -1f) {
                li.remove();
                continue;
            }
            drawLine(buffers.getBuffer(slashType), ps, cam, ln, age);
            drew = true;
        }
        Iterator<Arc> ai = ARCS.iterator();
        while (ai.hasNext()) {
            Arc ar = ai.next();
            float age = time - ar.born;
            if (age > ar.life || age < -1f) {
                ai.remove();
                continue;
            }
            drawArc(buffers.getBuffer(slashType), ps, cam, ar, age);
            drew = true;
        }
        Iterator<Flash> fi = FLASHES.iterator();
        while (fi.hasNext()) {
            Flash f = fi.next();
            float age = time - f.born;
            if (age > f.life || age < -1f) {
                fi.remove();
                continue;
            }
            drawFlash(buffers.getBuffer(slashType), ps, cam, f, age);
            drew = true;
        }
        if (drew) {
            buffers.endBatch(trailType);
            buffers.endBatch(slashType);
        }
    }

    private static void drawTrail(VertexConsumer vc, PoseStack.Pose ps, Vec3 cam, Trail t, float time, boolean rim) {
        Sample prev = null;
        float prevA = 0;
        Vec3 pi = null, po = null;
        for (Sample s : t.samples) {
            float k = 1f - (time - s.time) / t.life;
            float a = (float) Math.pow(Mth.clamp(k, 0f, 1f), 1.4);
            Vec3 span = s.outer.subtract(s.inner);
            Vec3 in = rim ? s.inner.add(span.scale(0.45)) : s.inner;
            Vec3 out = rim ? s.outer.add(span.scale(t.heavy ? 0.22 : 0.12)) : s.outer;
            if (prev != null) {
                if (rim && t.poison) {
                    // Malakor: a glowing rim in his kama's aura red
                    float al = t.heavy ? 0.65f : 0.5f;
                    quad(vc, ps, cam, pi, po, out, in, 1.0f, 0.1f, 0.07f, prevA * al, a * al);
                } else if (rim) {
                    float r = 0f, g = 0f, b = 0f, al = t.heavy ? 0.6f : 0.45f; // a smoky black rim (no more crimson)
                    quad(vc, ps, cam, pi, po, out, in, r, g, b, prevA * al, a * al);
                } else if (t.poison) {
                    quad(vc, ps, cam, pi, po, out, in, 0.75f, 0.03f, 0.03f, prevA * 0.95f, a * 0.95f);
                } else {
                    quad(vc, ps, cam, pi, po, out, in, 0.015f, 0.012f, 0.02f, prevA * 0.92f, a * 0.92f);
                }
            }
            prev = s;
            prevA = a;
            pi = in;
            po = out;
        }
    }

    private static void quad(VertexConsumer vc, PoseStack.Pose ps, Vec3 cam, Vec3 i0, Vec3 o0, Vec3 o1, Vec3 i1,
                             float r, float g, float b, float a0, float a1) {
        Matrix4f m = ps.pose();
        Matrix3f n = ps.normal();
        Vec3 p0 = i0.subtract(cam), p1 = o0.subtract(cam), p2 = o1.subtract(cam), p3 = i1.subtract(cam);
        // both windings: seen from either side
        v(vc, m, n, p0, 0f, 0f, r, g, b, a0);
        v(vc, m, n, p1, 0f, 1f, r, g, b, a0);
        v(vc, m, n, p2, 1f, 1f, r, g, b, a1);
        v(vc, m, n, p3, 1f, 0f, r, g, b, a1);
        v(vc, m, n, p3, 1f, 0f, r, g, b, a1);
        v(vc, m, n, p2, 1f, 1f, r, g, b, a1);
        v(vc, m, n, p1, 0f, 1f, r, g, b, a0);
        v(vc, m, n, p0, 0f, 0f, r, g, b, a0);
    }

    private static void drawMark(VertexConsumer vc, PoseStack.Pose ps, Vec3 cam, Mark mk, float age, boolean rim) {
        // the cut opens in 1.5 ticks, holds, then fades and thins out
        float open = Mth.clamp(age / 1.5f, 0f, 1f);
        float fade = age < mk.life * 0.45f ? 1f : 1f - (age - mk.life * 0.45f) / (mk.life * 0.55f);
        fade = Mth.clamp(fade, 0f, 1f);
        double len = mk.length * (0.35 + 0.65 * (1 - (1 - open) * (1 - open))) * (rim ? 1.08 : 1.0);
        double wid = mk.width * (rim ? 2.6 : 1.0) * (0.6 + 0.4 * fade);
        Vec3 c = mk.centre.subtract(cam);
        Vec3 d = mk.dir.scale(len * 0.5), s = mk.side.scale(wid * 0.5);
        float r, g, b, a;
        if (rim && mk.poison) {
            r = 1.0f; g = 0.1f; b = 0.07f; a = (mk.heavy ? 0.65f : 0.5f) * fade;
        } else if (rim) {
            r = 0f; g = 0f; b = 0.01f; a = (mk.heavy ? 0.7f : 0.55f) * fade;
        } else if (mk.poison) {
            r = 0.75f; g = 0.03f; b = 0.03f; a = 0.98f * fade;
        } else {
            r = 0.01f; g = 0.01f; b = 0.015f; a = 0.95f * fade;
        }
        Matrix4f m = ps.pose();
        Matrix3f n = ps.normal();
        Vec3 p0 = c.subtract(d).subtract(s), p1 = c.subtract(d).add(s), p2 = c.add(d).add(s), p3 = c.add(d).subtract(s);
        v(vc, m, n, p0, 0f, 0f, r, g, b, a);
        v(vc, m, n, p1, 0f, 1f, r, g, b, a);
        v(vc, m, n, p2, 1f, 1f, r, g, b, a);
        v(vc, m, n, p3, 1f, 0f, r, g, b, a);
        v(vc, m, n, p3, 1f, 0f, r, g, b, a);
        v(vc, m, n, p2, 1f, 1f, r, g, b, a);
        v(vc, m, n, p1, 0f, 1f, r, g, b, a);
        v(vc, m, n, p0, 0f, 0f, r, g, b, a);
    }

    private static void v(VertexConsumer vc, Matrix4f m, Matrix3f n, Vec3 p, float u, float vv, float r, float g, float b, float a) {
        vc.vertex(m, (float) p.x, (float) p.y, (float) p.z).color(r, g, b, Mth.clamp(a, 0f, 1f)).uv(u, vv)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_BRIGHT).normal(n, 0f, 1f, 0f).endVertex();
    }

    public static void clear() {
        TRAILS.clear();
        MARKS.clear();
        RINGS.clear();
        LINES.clear();
        ARCS.clear();
        FLASHES.clear();
    }
}
