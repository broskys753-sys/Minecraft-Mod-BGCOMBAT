package dev.bgblades.client.fx;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.bgblades.BGBlades;
import dev.bgblades.client.animation.AnimationSystem;
import dev.bgblades.combat.CombatAction;
import dev.bgblades.combat.GojoPurpleSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static dev.bgblades.combat.GojoPurpleSystem.FULL;
import static dev.bgblades.combat.GojoPurpleSystem.GREAT;
import static dev.bgblades.combat.GojoPurpleSystem.MEET;
import static dev.bgblades.combat.GojoPurpleSystem.MOVE;
import static dev.bgblades.combat.GojoPurpleSystem.SIDE;
import static dev.bgblades.combat.GojoPurpleSystem.SMALL;
import static dev.bgblades.combat.GojoPurpleSystem.SPEED;
import static dev.bgblades.combat.GojoPurpleSystem.THERE;

/**
 * 0.190: the last ability of Gojo's ultimate on the client (GojoPurpleSystem): the spheres of the user's "Purple.mp4" and what surrounds them,
 * nothing else of it. The camera is never touched. The blue one to his left, the red one to his right, each with its haze, its needles of light,
 * its sparks; threads of lightning between them; they are one: a flash of rays, a white ring; the purple ball with its swirl, its lightning,
 * its pulses of light; on its way; smaller and smaller, a little violet wave.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, value = Dist.CLIENT)
public final class GojoPurpleFx {
    private static final int TWIN = 0, ORB = 1, SWIRL = 2, RAYS = 3, RING = 4, HAZE = 5, NEEDLE = 6, SPECK = 7, BOLT = 8, LIGHT = 9, DOME = 10;
    private static final float RED = 0f, BLUE = 1f;
    private static final Vec3 UP = new Vec3(0, 1, 0);
    /** How far the swirl reaches, in radii of the ball (the same in the shader). */
    private static final double SWIRLS = 2.35;
    /** How long the flash of the two becoming one lasts; the little wave at the end; how often light runs out through the swirl. */
    private static final float FLASH = 7, WAVE = 9, PULSE = 34;
    /** 0.196: it makes the view of everybody tremble who is so near to it (blocks from its surface), the more the nearer; how much at most (degrees), how much of that he feels himself. */
    private static final double QUAKE = 10;
    private static final float TREMBLE = 0.95f, OWN = 0.35f;

    private static final class Run {
        final int owner;
        final float born;
        Vec3 at, off, offO, met;
        boolean left;

        Run(int owner, float born) {
            this.owner = owner;
            this.born = born;
        }

        float t() {
            return clock - born;
        }

        Vec3 middle(LivingEntity a, float t, float partial) {
            Vec3 o = offO.lerp(off, partial);
            Vec3 eye = a.getEyePosition(partial);
            return GojoVoidFx.kept(eye, eye.add((o.lengthSqr() < 0.5 ? off : o).normalize().scale(GojoPurpleSystem.ahead(t))), t < MEET ? SMALL : GREAT);
        }
    }

    /** On its way: where it is, was; how far it has come; how far off the picture was from the server's as it left. */
    private static final class Ball {
        int owner;
        Vec3 pos, old, dir, shift;
        double gone, goneO;
        float born, since;
    }

    private record Wave(Vec3 at, float born, float seed) {}

    private static final Map<Integer, Run> ALL = new HashMap<>();
    private static final Map<Integer, Ball> BALLS = new HashMap<>();
    private static final List<Wave> WAVES = new ArrayList<>();
    private static int clock;
    private static ShaderInstance shader;
    private static boolean broken;

    private GojoPurpleFx() {}

    // ================================================================== who, when
    static void phase(ClientLevel level, int owner, int phase) {
        LivingEntity a = level.getEntity(owner) instanceof LivingEntity l ? l : null;
        if (phase == GojoPurpleSystem.START) {
            if (a == null) return;
            Run c = new Run(owner, clock);
            c.at = a.position();
            c.off = c.offO = GojoPurpleSystem.want(a, a.getLookAngle(), 0);
            ALL.put(owner, c);
            GojoFx.sound(level, a.position(), SoundEvents.PLAYER_ATTACK_SWEEP, 0.6f, 0.7f);
            GojoFx.sound(level, a.position(), SoundEvents.RESPAWN_ANCHOR_CHARGE, 1.3f, 1.3f);
            GojoFx.sound(level, a.position(), SoundEvents.AMETHYST_BLOCK_RESONATE, 1.4f, 0.8f);
        } else if (phase == GojoPurpleSystem.END) {
            Run c = ALL.remove(owner);
            if (a == null || c == null || c.left) return;
            // struck out of it: it bursts into nothing
            if (c.t() >= MEET) WAVES.add(new Wave(c.middle(a, c.t(), 1), clock, 0.3f));
            CombatAction now = AnimationSystem.current(a);
            if (now == CombatAction.GOJO_U4 || now == CombatAction.GOJO_U4_HOLD) AnimationSystem.stopAction(a);
        }
    }

    public static void onShot(int owner, int id, int what, Vec3 pos, Vec3 dir) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        if (what == GojoPurpleSystem.LEAVES) {
            Ball b = new Ball();
            b.owner = owner;
            b.pos = b.old = pos;
            b.dir = dir.normalize();
            b.shift = Vec3.ZERO;
            b.born = clock;
            Run c = ALL.get(owner);
            if (c != null) {
                b.since = c.born;
                if (level.getEntity(owner) instanceof LivingEntity a) {
                    Vec3 seen = c.middle(a, c.t(), 1);
                    if (seen.distanceTo(pos) < 6) b.shift = seen.subtract(pos);
                }
                c.left = true;
            }
            BALLS.put(id, b);
            GojoFx.sound(level, pos, SoundEvents.WARDEN_SONIC_BOOM, 3f, 0.55f);
            GojoFx.sound(level, pos, SoundEvents.GENERIC_EXPLODE, 2f, 0.5f);
            GojoFx.sound(level, pos, SoundEvents.TRIDENT_RIPTIDE_3, 2f, 0.5f);
            Distortion.add(pos, dir, 1f, 7f, GojoFx.real(), 9, 1.1f);
            return;
        }
        Ball b = BALLS.remove(id);
        if (b == null) return;
        // nothing of it any more: a very small wave
        WAVES.add(new Wave(pos, clock, 0.6f));
        Vec3 n = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().subtract(pos);
        if (n.lengthSqr() > 1) Distortion.add(pos, n, 0.3f, 4f, GojoFx.real(), WAVE, 0.8f);
        GojoFx.sound(level, pos, SoundEvents.WARDEN_SONIC_BOOM, 1.4f, 1.6f);
        GojoFx.sound(level, pos, SoundEvents.AMETHYST_BLOCK_BREAK, 2f, 0.7f);
    }

    static boolean shown() {
        return !ALL.isEmpty() || !BALLS.isEmpty();
    }

    /** The two are one and the key can send it off. */
    public static boolean held(LivingEntity e) {
        Run c = ALL.get(e.getId());
        return c != null && !c.left && c.t() > MEET + 1;
    }

    /** Every frame: his body is turned where he looks. */
    static void face(ClientLevel level) {
        for (Run c : ALL.values()) if (level.getEntity(c.owner) instanceof LivingEntity a) {
            if (a == Minecraft.getInstance().player) {
                a.setYHeadRot(a.getYRot());
                a.yHeadRotO = a.yRotO;
            }
            a.setYBodyRot(a.getYHeadRot());
            a.yBodyRotO = a.yHeadRotO;
        }
    }

    // ================================================================== the ticks
    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || mc.isPaused()) return;
        if (mc.level == null || mc.player == null) {
            ALL.clear();
            BALLS.clear();
            WAVES.clear();
            return;
        }
        clock++;
        if (dev.bgblades.client.ClientCharacters.of(mc.player) == dev.bgblades.combat.CharacterType.GOJO) ready(); // (not at the first use: it would hold up a frame)
        for (Iterator<Run> it = ALL.values().iterator(); it.hasNext(); ) {
            Run c = it.next();
            if (!(mc.level.getEntity(c.owner) instanceof LivingEntity a) || !a.isAlive()) {
                it.remove();
                continue;
            }
            hold(mc, c, a, (int) c.t());
        }
        for (Iterator<Ball> it = BALLS.values().iterator(); it.hasNext(); ) {
            Ball b = it.next();
            b.old = b.pos;
            b.goneO = b.gone;
            b.pos = GojoPurpleSystem.step(b.pos, b.dir);
            b.gone += SPEED;
            b.pos = GojoVoidFx.kept(b.old, b.pos, GREAT * GojoPurpleSystem.size(b.gone)); // (at the wall of a domain it waits for the server to end it)
            if (b.gone < GojoPurpleSystem.GONE) quake(mc, b.pos, GREAT * GojoPurpleSystem.size(b.gone), b.owner);
            if (b.gone > GojoPurpleSystem.GONE + 8) it.remove(); // (the server's word never came)
            else if (((int) (b.gone / SPEED)) % 6 == 0) GojoFx.sound(mc.level, b.pos, SoundEvents.WARDEN_SONIC_CHARGE, 1.6f, 0.6f);
        }
        WAVES.removeIf(w -> clock - w.born > WAVE + 1);
    }

    /** The view of whoever is near the purple one trembles, held (0.197) or on its way; his own far less. */
    private static void quake(Minecraft mc, Vec3 p, double radius, int owner) {
        double off = Math.max(0, mc.player.getEyePosition().distanceTo(p) - radius);
        if (off < QUAKE) EffectsManager.rumble(TREMBLE * (mc.player.getId() == owner ? OWN : 1) * (float) (0.12 + 0.88 * Math.pow(1 - off / QUAKE, 1.4)));
    }

    private static void hold(Minecraft mc, Run c, LivingEntity a, int t) {
        c.offO = c.off;
        c.off = GojoPurpleSystem.follow(c.off, GojoPurpleSystem.want(a, a.getLookAngle(), t), t);
        if (t == MEET) {
            c.met = a.getEyePosition().add(c.offO); // (where the two ran into each other)
            c.offO = c.off;
        }
        if (a == mc.player) {
            a.setDeltaMovement(0, Math.min(0, a.getDeltaMovement().y), 0);
            if (a.position().distanceToSqr(c.at) > 9) c.at = a.position();
            else a.setPos(c.at.x, a.getY(), c.at.z);
        }
        if (c.left) return;
        Vec3 p = c.middle(a, t, 1);
        double far = mc.player.position().distanceTo(p);
        if (t >= MEET) quake(mc, p, GojoPurpleSystem.radius(t), c.owner);
        if (t == MOVE) GojoFx.sound(mc.level, p, SoundEvents.WARDEN_SONIC_CHARGE, 1.5f, 1.2f);
        if (t == MEET) {
            GojoFx.sound(mc.level, p, SoundEvents.WARDEN_SONIC_BOOM, 1.6f, 0.9f);
            GojoFx.sound(mc.level, p, SoundEvents.LIGHTNING_BOLT_IMPACT, 1.2f, 1.2f);
            Distortion.add(p, a.getLookAngle(), 0.5f, 5f, GojoFx.real(), 9, 0.9f);
        }
        if (t > MEET && (t - MEET) % 24 == 3) GojoFx.sound(mc.level, p, SoundEvents.BEACON_AMBIENT, 1.8f, 0.6f);
        if (t > MEET && (t - MEET) % 13 == 5) GojoFx.sound(mc.level, p, SoundEvents.AMETHYST_BLOCK_RESONATE, 1.2f, 0.5f);
        if (t == FULL) {
            // it has all its size: the ground shakes for a moment
            if (far < 26) EffectsManager.shakeOnly(mc.player.position(), 1.5f, 12);
            GojoFx.sound(mc.level, p, SoundEvents.GENERIC_EXPLODE, 1.4f, 0.5f);
            GojoFx.sound(mc.level, p, SoundEvents.RESPAWN_ANCHOR_DEPLETE.value(), 1.6f, 0.6f);
        }
    }

    // ================================================================== drawing
    private static boolean ready() {
        if (shader != null) return true;
        if (broken) return false;
        try {
            shader = new ShaderInstance(Minecraft.getInstance().getResourceManager(), new ResourceLocation(BGBlades.MOD_ID, "gojo_purple"), DefaultVertexFormat.POSITION_TEX_COLOR);
        } catch (Throwable ex) {
            broken = true;
            BGBlades.LOGGER.warn("[bgblades] Gojo's purple shader not loaded: {}", ex.toString());
        }
        return shader != null;
    }

    private static BufferBuilder out;
    private static PoseStack.Pose pose;
    private static Vec3 cam = Vec3.ZERO;
    /** For the ball of this batch: the eye as it sees it. */
    private static final Vector4f eye = new Vector4f(0, 0, 3, 1);
    private static float round = 1;
    /** For the test run: only he is to be seen. */
    public static boolean hidden;

    private static void begin() {
        out = Tesselator.getInstance().getBuilder();
        out.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
    }

    private static void flush(float time, float hot) {
        SrComboFx.resync();
        RenderSystem.enableBlend();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(() -> shader);
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        shader.safeGetUniform("Ult").set(time % 4096f, hot, round, 0f);
        shader.safeGetUniform("Turn").set(new Matrix4f(pose.pose()).invert());
        shader.safeGetUniform("Eye").set(eye.x, eye.y, eye.z, eye.w);
        BufferUploader.drawWithShader(out.end());
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        SrComboFx.resync();
    }

    /** q = from the camera. */
    private static void vertex(Vec3 q, double u, double v, int kind, float seed, float l, double force) {
        out.vertex(pose.pose(), (float) q.x, (float) q.y, (float) q.z).uv((float) u, (float) v).color(Mth.clamp(seed, 0f, 1f), Mth.clamp(l, 0f, 1f), kind / 16f, (float) Mth.clamp(force, 0, 1)).endVertex();
    }

    /** Turned to the camera. */
    private static void card(Vec3 at, double size, int kind, float seed, float l, double force) {
        Vec3 q = at.subtract(cam);
        if (q.lengthSqr() < 0.04 || force <= 0.01 || size <= 0) return;
        Vec3 to = q.normalize(), x = (Math.abs(to.y) < 0.98 ? to.cross(UP).normalize() : new Vec3(1, 0, 0)), y = x.cross(to).normalize().scale(size * 0.5);
        x = x.scale(size * 0.5);
        vertex(q.subtract(x).subtract(y), 0, 0, kind, seed, l, force);
        vertex(q.add(x).subtract(y), 1, 0, kind, seed, l, force);
        vertex(q.add(x).add(y), 1, 1, kind, seed, l, force);
        vertex(q.subtract(x).add(y), 0, 1, kind, seed, l, force);
    }

    /** A band through the points, its flat side to the camera; w0, w1 = how wide at its two ends. */
    private static void band(List<Vec3> p, double w0, double w1, int kind, float seed, float l, double force) {
        int n = p.size();
        if (n < 2 || force <= 0.01) return;
        Vec3 a0 = null, b0 = null;
        double f0 = 0;
        for (int i = 0; i < n; i++) {
            Vec3 q = p.get(i).subtract(cam), side = p.get(Math.min(i + 1, n - 1)).subtract(p.get(Math.max(i - 1, 0))).cross(q);
            double u = i / (n - 1.0), f = force * Mth.clamp((q.length() - 0.5) / 1.2, 0, 1);
            side = side.lengthSqr() < 1e-10 ? Vec3.ZERO : side.normalize().scale(Mth.lerp(u, w0, w1) * 0.5);
            Vec3 a = q.subtract(side), b = q.add(side);
            if (i > 0) {
                double w = (i - 1) / (n - 1.0);
                vertex(a0, w, 0, kind, seed, l, f0);
                vertex(b0, w, 1, kind, seed, l, f0);
                vertex(b, u, 1, kind, seed, l, f);
                vertex(a, u, 0, kind, seed, l, f);
            }
            a0 = a;
            b0 = b;
            f0 = f;
        }
    }

    private static float mix(float from, float to, float t) {
        float u = Mth.clamp((t - from) / (to - from), 0f, 1f);
        return u * u * (3 - 2 * u);
    }

    private static Random chance(int what, int i, int n) {
        Random r = new Random(what * 7919L + i * 104729L + n * 1299709L);
        r.nextInt();
        return r;
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_WEATHER || hidden || ALL.isEmpty() && BALLS.isEmpty() && WAVES.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !ready()) return;
        float partial = event.getPartialTick(), time = clock + partial;
        cam = event.getCamera().getPosition();
        // (after the clouds, or they would lie over the swirl; there the game has already put the camera's turn into its own matrix)
        PoseStack own = new PoseStack();
        own.last().pose().set(new Matrix4f(RenderSystem.getModelViewMatrix()).invert().mul(event.getPoseStack().last().pose()));
        pose = own.last();
        for (Run c : ALL.values()) if (!c.left && mc.level.getEntity(c.owner) instanceof LivingEntity a && !GojoVoidFx.parted(a.position())) {
            float t = time - c.born;
            Vec3 mid = c.middle(a, t, partial);
            if (t < MEET) pair(a, mid, t, time, partial);
            else {
                double rad = GojoPurpleSystem.radius(t) * (1 - 0.12 * Math.exp(-(t - MEET) * 0.9));
                great(mid, rad, t, time, 1, t - MEET);
                float left = 1 - mix(0, 6, t - MEET);
                if (left > 0 && c.met != null) { // the light where the two became one
                    begin();
                    card(c.met, 3.2 + 2.2 * (1 - left), LIGHT, 0, 1, left * left);
                    flush(time, 0);
                }
            }
        }
        for (Ball b : BALLS.values()) {
            double gone = Mth.lerp(partial, b.goneO, b.gone), size = GojoPurpleSystem.size(gone);
            float age = time - b.born;
            Vec3 p = b.old.lerp(b.pos, partial).add(b.shift.scale(1 - mix(0, 8, age)));
            if (size > 0.01 && !GojoVoidFx.parted(b.pos)) great(p, GREAT * size, time - b.since, time, size, 1000);
        }
        for (Wave w : WAVES) wave(w, time);
    }

    // ------------------------------------------------------------------ the two
    /** Where they are: 1 = as far apart as they begin, 0 = they touch. */
    private static double apart(float t) {
        return 1 - GojoPurpleSystem.nearing(t);
    }

    private static void pair(LivingEntity a, Vec3 mid, float t, float time, float partial) {
        Vec3 right = Vec3.directionFromRotation(0, a.getViewYRot(partial) + 90);
        float in = mix(-1.2f, THERE, t);
        double rad = SMALL * (0.42 + 0.58 * (1 - (1 - in) * (1 - in))), far = Mth.lerp(apart(t), SMALL * 0.99, SIDE), force = mix(-0.6f, THERE - 1.5f, t);
        Vec3 eye = a.getEyePosition(partial), red = GojoVoidFx.kept(eye, mid.add(right.scale(far)), rad), blue = GojoVoidFx.kept(eye, mid.add(right.scale(-far)), rad);
        boolean first = red.distanceToSqr(cam) > blue.distanceToSqr(cam);
        for (int k = 0; k < 2; k++) {
            boolean isRed = first == (k == 0);
            one(isRed ? red : blue, isRed ? right : right.scale(-1), rad, isRed ? RED : BLUE, t, time, force);
        }
        // threads of light from the heart of each to the other: only once they are near each other (0.196: half of the way behind them)
        float on = mix(0.42f, 0.80f, (float) GojoPurpleSystem.nearing(t));
        if (on > 0) {
            begin();
            for (int k = 0; k < 2; k++) for (int i = 0; i < 5; i++) {
                int n = (int) (time / 1.6f + i * 0.37f);
                Random r = chance(1, i + 10 * k, n);
                Vec3 from = k == 0 ? red : blue, to = from.lerp(k == 0 ? blue : red, 0.35 + 0.35 * r.nextDouble());
                bolt(from.add(ball(r).scale(rad * 0.25)), to.add(ball(r).scale(rad * 0.7)), r, 0.10, 0.16, on * (0.55 + 0.45 * r.nextDouble()), 0);
            }
            card(mid, 1.6 + 1.4 * on, LIGHT, 0, 1, 0.75 * on * on);
            flush(time, 0);
        }
    }

    private static Vec3 ball(Random r) {
        return new Vec3(r.nextGaussian(), r.nextGaussian(), r.nextGaussian()).normalize();
    }

    /** One of the two with all that is its own; 'away' = from the other one. */
    private static void one(Vec3 p, Vec3 away, double rad, float l, float t, float time, double force) {
        float seed = l == RED ? 0.23f : 0.71f;
        // (0.194: whatever looks like movement only while they are gathering speed)
        float rush = mix(MOVE, MOVE + 8, t);
        begin();
        // the haze it trails, longer and longer as it runs
        double run = SIDE * (1 - apart(t)), len = rad * (1.0 + 2.4 * rush) + run * 2.2;
        for (int k = 0; k < 2; k++) {
            List<Vec3> q = new ArrayList<>();
            for (int i = 0; i <= 14; i++) {
                double u = i / 14.0;
                q.add(p.add(away.scale(rad * 0.2 + len * u * (k == 0 ? 1 : 0.7))).add(0, rad * 0.35 * u * Math.sin(u * 3 + seed * 9 + k * 2.6), 0));
            }
            band(q, rad * 2.4, rad * (k == 0 ? 3.2 : 2.3), HAZE, seed + 0.2f * k, l, 0.85 * force * rush);
        }
        card(p, rad * 5.2, LIGHT, 0, l == RED ? 0 : 0.33f, 0.40 * force);
        ground(p, rad * 5, l == RED ? 0 : 0.33f, 0.40 * force);
        flush(time, 0);
        begin();
        orb(p, rad, TWIN, seed, l, force);
        flush(time, 0);
        if (rush <= 0) return;
        force *= rush;
        begin();
        // the needles, a little fanned out, running off outwards
        Vec3 deep = away.cross(UP).normalize();
        for (int i = 0; i < 13; i++) {
            float life = 5 + i % 4, at = time + i * 2.3f;
            int n = (int) (at / life);
            float h = at / life - n;
            Random r = chance(2, i + (l == RED ? 0 : 50), n);
            double up = (r.nextDouble() * 2 - 1) * 0.95, side = (r.nextDouble() * 2 - 1) * 0.7, out1 = rad * (0.75 + 1.7 * r.nextDouble() + 1.3 * h) + run * r.nextDouble() * 0.9, long1 = rad * (0.35 + 0.75 * r.nextDouble());
            Vec3 d = away.add(0, up * 0.16, 0).add(deep.scale(side * 0.12)).normalize(), s = p.add(UP.scale(up * rad)).add(deep.scale(side * rad)).add(d.scale(out1));
            band(List.of(s, s.add(d.scale(long1 * 0.5)), s.add(d.scale(long1))), 0.075, 0.075, NEEDLE, 0, l, Math.sin(Math.PI * h) * force);
        }
        // blurred points of light in the haze, small sparks falling
        for (int i = 0; i < 26; i++) {
            float life = 12 + i % 9, at = time + i * 3.1f;
            int n = (int) (at / life);
            float h = at / life - n;
            Random r = chance(3, i + (l == RED ? 0 : 50), n);
            boolean spark = i % 2 == 0;
            Vec3 q = p.add(away.scale(rad * (0.2 + 3.0 * r.nextDouble()) + run * r.nextDouble())).add(deep.scale((r.nextDouble() * 2 - 1) * rad)).add(0, rad * (r.nextDouble() * 2.4 - 1.1) + (spark ? -1.6 * h * h : 0.3 * h), 0);
            card(q, spark ? 0.07 + 0.05 * r.nextDouble() : 0.14 + 0.20 * r.nextDouble(), SPECK, 0, spark ? 1 : 0, Math.sin(Math.PI * h) * force * (spark ? 0.95 : 0.7));
        }
        flush(time, 0);
    }

    // ------------------------------------------------------------------ the purple one
    /** 'k' = how much of its size is left; 'since' = ticks since the two became one. */
    private static void great(Vec3 p, double rad, float t, float time, double k, float since) {
        float open = mix(0, 8, since), seed = 0.4f, beat = ((t - MEET) / PULSE) % 1f, pulse = since < PULSE * 0.8f ? 0 : mix(0, 0.12f, beat) * (1 - mix(0.18f, 0.55f, beat));
        double far = p.distanceTo(cam) / rad, near = Mth.clamp((far - 0.9) / 0.8, 0, 1);
        begin();
        card(p, rad * 6.2, LIGHT, 0, 0.66f, 0.45 * near);
        ground(p, rad * 5.5, 0.66f, 0.55);
        // two layers of it, a little one behind the other
        Vec3 to = p.subtract(cam).normalize();
        card(p.add(to.scale(rad * 0.45)), rad * 2 * SWIRLS * (0.45 + 0.55 * open) * 1.06, SWIRL, 0.8f, pulse, 0.75 * open * near);
        card(p, rad * 2 * SWIRLS * (0.45 + 0.55 * open), SWIRL, 0.2f, pulse, open * near);
        flush(time, 0);
        begin();
        orb(p, rad, ORB, seed, 0, 1);
        // (hotter and hotter in its heart till it is whole)
        flush(time, Math.max(pulse, 0.25f + 0.55f * (float) GojoPurpleSystem.grown(t)));
        begin();
        // lightning: from its outline outwards, over it; another way every other tick
        for (int i = 0; i < 7; i++) {
            int n = (int) (time / 2.2f + i * 0.41f);
            Random r = chance(4, i, n);
            if (r.nextDouble() > 0.62) continue;
            Vec3 d = ball(r);
            // (rather where one sees it: round its outline)
            d = d.subtract(to.scale(d.dot(to) * 0.75 - 0.15)).normalize();
            double from = 0.80 + 0.25 * r.nextDouble(), out1 = 1.4 + 0.75 * r.nextDouble();
            Vec3 e = d.add(ball(r).scale(0.45)).normalize();
            bolt(p.add(d.scale(rad * from)), p.add(e.scale(rad * out1)), r, 0.075 * rad, 0.15 * rad, (0.8 + 0.2 * r.nextDouble()) * open * near, 2);
        }
        // points of light drifting round it
        for (int i = 0; i < 44; i++) {
            float life = 16 + i % 13, at = time + i * 4.7f;
            int n = (int) (at / life);
            float h = at / life - n;
            Random r = chance(5, i, n);
            Vec3 q = p.add(ball(r).scale(rad * (1.05 + 1.7 * r.nextDouble()))).add(0, 0.5 * h, 0);
            card(q, (0.05 + 0.10 * r.nextDouble() * r.nextDouble()) * Math.sqrt(rad), SPECK, 0, 1, Math.sin(Math.PI * h) * open * k);
        }
        if (since < FLASH + 8) {
            // the moment they are one: rays, white rings running out
            float h = since / FLASH;
            if (h < 1) {
                card(p, rad * 2 * (1.5 + 0.9 * mix(0, 0.5f, h)), RAYS, 0.5f, h, 0.95 * (1 - mix(0.45f, 1f, h)) * near);
                card(p, rad * 5, LIGHT, 0, 1, (1 - h) * near);
            }
            for (int i = 0; i < 2; i++) {
                float w = (since - i * 2.5f) / (FLASH + 5);
                if (w > 0 && w < 1) card(p, rad * 2 * (2.1 + 3.0 * (1 - (1 - w) * (1 - w))), RING, 0, 0, (i == 0 ? 0.9 : 0.6) * (1 - mix(0.25f, 1, w)) * near);
            }
        }
        // a pulse has run out through the swirl: a faint ring goes on
        float w = (beat - 0.12f) / 0.55f;
        if (since > PULSE && w > 0 && w < 1) card(p, rad * 2 * (1.3 + 1.9 * w), RING, 0, 0.45f, 0.38 * (1 - w) * near);
        flush(time, 0);
    }

    /** A jagged thread of light with some branches; w = how wide, off = how far it strays. */
    private static void bolt(Vec3 a, Vec3 b, Random r, double wide, double off, double force, int branches) {
        List<Vec3> q = new ArrayList<>();
        int n = 6 + r.nextInt(3);
        for (int i = 0; i <= n; i++) {
            double u = i / (double) n;
            q.add(a.lerp(b, u).add(ball(r).scale(i == 0 ? 0 : off * (0.5 + r.nextDouble()))));
        }
        // (corners stay corners: one piece at a time)
        for (int i = 0; i < n; i++) band(List.of(q.get(i), q.get(i + 1)), wide * (1.25 - 0.85 * i / n), wide * (1.25 - 0.85 * (i + 1) / n), BOLT, 0, 0, force);
        for (int i = 0; i < branches; i++) {
            Vec3 s = q.get(1 + r.nextInt(n - 1)), e = s.add(b.subtract(a).scale(0.30)).add(ball(r).scale(off * 2.4));
            bolt(s, e, r, wide * 0.6, off * 0.6, force * 0.85, 0);
        }
    }

    /** The ball itself: the shader follows the line of sight through it; one in a batch (GojoBlueFx.ball). */
    private static void orb(Vec3 p, double rad, int kind, float seed, float l, double force) {
        Vec3 q = p.subtract(cam);
        double far = q.length() / rad;
        round = (float) rad;
        eye.set((float) (-q.x / rad), (float) (-q.y / rad), (float) (-q.z / rad), (float) Mth.clamp((far - 1.0) / 0.5, 0, 1));
        if (far > 1.9) {
            card(p, rad * 2 * 1.5 / Math.sqrt(1 - 1.5 * 1.5 / (far * far)), kind, seed, l, force);
            return;
        }
        var c = Minecraft.getInstance().gameRenderer.getMainCamera();
        Vec3 f = new Vec3(c.getLookVector()).scale(0.12), x = new Vec3(c.getLeftVector()).scale(0.6), y = new Vec3(c.getUpVector()).scale(0.6);
        vertex(f.subtract(x).subtract(y), 0, 0, kind, seed, l, force);
        vertex(f.add(x).subtract(y), 1, 0, kind, seed, l, force);
        vertex(f.add(x).add(y), 1, 1, kind, seed, l, force);
        vertex(f.subtract(x).add(y), 0, 1, kind, seed, l, force);
    }

    /** Its light on the ground under it. */
    private static void ground(Vec3 p, double size, float l, double force) {
        ClientLevel level = Minecraft.getInstance().level;
        for (double d = 0; d < 6; d += 0.5) {
            BlockPos b = BlockPos.containing(p.x, p.y - d, p.z);
            if (level.getBlockState(b).getCollisionShape(level, b).isEmpty()) continue;
            Vec3 q = new Vec3(p.x, b.getY() + 1.04, p.z).subtract(cam);
            double h = size * 0.5, f = force * (1 - d / 6);
            vertex(q.add(-h, 0, -h), 0, 0, LIGHT, 0, l, f);
            vertex(q.add(h, 0, -h), 1, 0, LIGHT, 0, l, f);
            vertex(q.add(h, 0, h), 1, 1, LIGHT, 0, l, f);
            vertex(q.add(-h, 0, h), 0, 1, LIGHT, 0, l, f);
            return;
        }
    }

    // ------------------------------------------------------------------ the end of it
    private static void wave(Wave b, float time) {
        float h = (time - b.born) / WAVE;
        if (h <= 0 || h >= 1) return;
        double rad = 0.15 + 2.1 * (1 - Math.pow(1 - h, 2.2));
        float fade = 1 - h * h;
        begin();
        card(b.at, 2.4 * (1 - h), LIGHT, 0, 1, 1 - h);
        card(b.at, rad * 2.35, RING, 0, 1, 0.9 * fade);
        int m = 40, n = 20;
        for (int j = 0; j < n; j++) for (int i = 0; i < m; i++) {
            double[][] c = {{i, j}, {i + 1, j}, {i + 1, j + 1}, {i, j + 1}};
            for (double[] q : c) {
                double g = q[0] * Math.PI * 2 / m, e = (q[1] / n - 0.5) * Math.PI;
                Vec3 d = new Vec3(Math.cos(g) * Math.cos(e), Math.sin(e), Math.sin(g) * Math.cos(e)), p = b.at.add(d.scale(rad)).subtract(cam);
                vertex(p, q[0] * 24.0 / m, q[1] * 12.0 / n, DOME, b.seed, (float) (1 - Math.abs(p.normalize().dot(d))), fade);
            }
        }
        flush(time, 0);
    }

    /** For the test run's log. */
    public static String debug() {
        StringBuilder s = new StringBuilder();
        for (Run c : ALL.values()) s.append(String.format(java.util.Locale.ROOT, "t=%.0f left=%s off=%.2f,%.2f,%.2f ", c.t(), c.left, c.off.x, c.off.y, c.off.z));
        for (Ball b : BALLS.values()) s.append(String.format(java.util.Locale.ROOT, "ball gone=%.1f at=%.1f,%.1f,%.1f ", b.gone, b.pos.x, b.pos.y, b.pos.z));
        return s + "waves=" + WAVES.size() + " shader=" + (shader != null) + String.format(java.util.Locale.ROOT, " rumble=%.2f", EffectsManager.rumbling());
    }
}
