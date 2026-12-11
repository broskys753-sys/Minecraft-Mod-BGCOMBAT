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
        /** Malakor's kama: an all-black trail (no crimson rim). */
        boolean poison;
    }

    /** entity id -> {right trail, left trail} */
    private static final Map<Integer, Trail[]> TRAILS = new HashMap<>();

    private static float now(float partial) {
        ClientLevel level = Minecraft.getInstance().level;
        return level == null ? 0f : (level.getGameTime() % 100000L) + partial;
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
            case MK_DASH_X -> new float[]{1.5f, 6f, 1.5f, 6f};
            case MK_S1_CUT1 -> new float[]{-1, -1, 3.5f, 8f};
            case MK_S1_CUT2 -> new float[]{1.5f, 6.5f, -1, -1};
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
        if (oneArm != null && action.comboIndex() >= 0 && action != CombatAction.M1_4_AIR_KICK) {
            // one arm left: only its blade cuts (the 4th is a kick)
            if (action == CombatAction.M1_4) return;
            float a = action == CombatAction.M1_3 ? 3.5f : 2.5f, b = action == CombatAction.M1_3 ? 9f : 8f;
            w = oneArm ? new float[]{a, b, -1, -1} : new float[]{-1, -1, a, b};
        }
        if (w == null) return;
        float t = now(0f);
        Trail[] tr = TRAILS.computeIfAbsent(e.getId(), k -> new Trail[]{new Trail(), new Trail()});
        boolean heavy = action.isFinisher() || action == CombatAction.RUSH_UPCUT || action == CombatAction.COUNTER_BURST
                || action == CombatAction.FL_COMBO || action == CombatAction.FL_FINISH;
        for (int side = 0; side < 2; side++) {
            float a = w[side * 2], b = w[side * 2 + 1];
            if (a < 0) continue;
            tr[side].from = t + a;
            tr[side].to = t + b;
            tr[side].heavy = heavy;
            tr[side].life = heavy ? 6f : 3.5f;
            tr[side].poison = action.isMalakorAttack() || action == CombatAction.MK_S1_CUT1 || action == CombatAction.MK_S1_CUT2;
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

    /** A cut in the air: life in ticks, poison = Malakor's (all black), inset = how far toward the attacker from 'at'. */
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

    // ================================================================== drawing
    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            TRAILS.clear();
            MARKS.clear();
            return;
        }
        float time = now(event.getPartialTick());
        if (TRAILS.isEmpty() && MARKS.isEmpty()) return;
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
                if (rim) {
                    float r = t.poison ? 0f : 0.62f, g = t.poison ? 0f : 0.03f, b = t.poison ? 0f : 0.06f, al = t.poison ? (t.heavy ? 0.55f : 0.4f) : (t.heavy ? 0.8f : 0.6f);
                    quad(vc, ps, cam, pi, po, out, in, r, g, b, prevA * al, a * al);
                } else if (t.poison) {
                    quad(vc, ps, cam, pi, po, out, in, 0f, 0f, 0f, prevA * 0.95f, a * 0.95f);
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
            r = 0f; g = 0f; b = 0f; a = (mk.heavy ? 0.6f : 0.45f) * fade;
        } else if (rim) {
            r = 0.70f; g = 0.04f; b = 0.07f; a = (mk.heavy ? 0.85f : 0.65f) * fade;
        } else if (mk.poison) {
            r = 0f; g = 0f; b = 0f; a = 0.98f * fade;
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
    }
}
