package dev.bgblades.client.fx;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.bgblades.BGBlades;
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

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * The black smoke trail of the impale rush and of its final's dash: a ribbon of dark, streaky smoke along the path
 * the body took, as tall as the body where it has just been, rising, spreading and thinning out behind it. Two sheets
 * crossed along the path (one upright, one flat at the chest), so it reads from the side, from behind and from above.
 * The texture scrolls slowly along the ribbon, so the smoke churns.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, value = Dist.CLIENT)
public final class RushTrailFx {
    private static final ResourceLocation TEX = new ResourceLocation(BGBlades.MOD_ID, "textures/entity/rush_trail.png");
    private static final int FULL_BRIGHT = 0xF000F0;
    /** How long a stretch of smoke lasts, in ticks. */
    private static final float LIFE = 16f;

    private record Pt(Vec3 pos, float time, float height) {}

    private static final class Trail {
        final List<Pt> pts = new ArrayList<>();
        /** Still being laid down (the body is drawn as its head). */
        boolean live;
        float lastPush = -1f;
    }

    private static final Map<Integer, Trail> TRAILS = new HashMap<>();

    private RushTrailFx() {}

    private static float now(float partial) {
        ClientLevel level = Minecraft.getInstance().level;
        return level == null ? 0f : (level.getGameTime() % 100000L) + partial;
    }

    /** Called every tick while e lays smoke down. */
    public static void push(Entity e) {
        Trail t = TRAILS.computeIfAbsent(e.getId(), k -> new Trail());
        float time = now(0f);
        t.live = true;
        t.lastPush = time;
        Vec3 p = e.position();
        if (!t.pts.isEmpty()) {
            Pt last = t.pts.get(t.pts.size() - 1);
            // a jump (teleport, respawn): a new stretch, not a ribbon across the world
            if (last.pos.distanceToSqr(p) > 9.0 * 9.0) t.pts.clear();
            else if (last.pos.distanceToSqr(p) < 1e-4) return;
        }
        t.pts.add(new Pt(p, time, e.getBbHeight()));
        while (t.pts.size() > 64) t.pts.remove(0);
    }

    public static void clear() {
        TRAILS.clear();
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            TRAILS.clear();
            return;
        }
        if (TRAILS.isEmpty()) return;
        float partial = event.getPartialTick();
        float time = now(partial);
        Vec3 cam = event.getCamera().getPosition();
        PoseStack.Pose ps = event.getPoseStack().last();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        RenderType type = RenderType.entityTranslucentEmissive(TEX);
        VertexConsumer vc = null;

        Iterator<Map.Entry<Integer, Trail>> it = TRAILS.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Integer, Trail> en = it.next();
            Trail t = en.getValue();
            if (time - t.lastPush > 1.5f) t.live = false;
            t.pts.removeIf(p -> time - p.time > LIFE);
            if (t.pts.isEmpty() && !t.live) {
                it.remove();
                continue;
            }
            // the path: the stored points, smoothed, then the body itself where it is this frame
            List<Pt> path = new ArrayList<>(t.pts);
            if (t.live) {
                Entity e = mc.level.getEntity(en.getKey());
                if (e != null) path.add(new Pt(e.getPosition(partial), time, e.getBbHeight()));
            }
            if (path.size() < 2) continue;
            List<Pt> smooth = smooth(path);
            if (vc == null) vc = buffers.getBuffer(type);
            draw(vc, ps, cam, smooth, time, true);
            draw(vc, ps, cam, smooth, time, false);
        }
        if (vc != null) buffers.endBatch(type);
    }

    /** Catmull-Rom through the points, 4 pieces between each two: no corners at the tick samples. */
    private static List<Pt> smooth(List<Pt> p) {
        List<Pt> out = new ArrayList<>();
        int n = p.size();
        for (int i = 0; i < n - 1; i++) {
            Pt p0 = p.get(Math.max(0, i - 1)), p1 = p.get(i), p2 = p.get(i + 1), p3 = p.get(Math.min(n - 1, i + 2));
            for (int k = 0; k < 4; k++) {
                float s = k / 4f;
                out.add(new Pt(cr(p0.pos, p1.pos, p2.pos, p3.pos, s), Mth.lerp(s, p1.time, p2.time), Mth.lerp(s, p1.height, p2.height)));
            }
        }
        out.add(p.get(n - 1));
        return out;
    }

    private static Vec3 cr(Vec3 a, Vec3 b, Vec3 c, Vec3 d, float s) {
        double s2 = s * s, s3 = s2 * s;
        return a.scale(-0.5 * s3 + s2 - 0.5 * s)
                .add(b.scale(1.5 * s3 - 2.5 * s2 + 1.0))
                .add(c.scale(-1.5 * s3 + 2.0 * s2 + 0.5 * s))
                .add(d.scale(0.5 * s3 - 0.5 * s2));
    }

    /**
     * One sheet along the path. upright: from the ankles to the head where the body has just been, the smoke rising
     * and spreading as it ages; flat: across the path at the chest, spreading sideways.
     */
    private static void draw(VertexConsumer vc, PoseStack.Pose ps, Vec3 cam, List<Pt> path, float time, boolean upright) {
        Matrix4f m = ps.pose();
        Matrix3f n = ps.normal();
        double dist = 0;
        Vec3 pa = null, pb = null;
        float ua = 0, alphaA = 0;
        for (int i = 0; i < path.size(); i++) {
            Pt p = path.get(i);
            float age = Mth.clamp((time - p.time) / LIFE, 0f, 1f);
            if (i > 0) dist += p.pos.distanceTo(path.get(i - 1).pos);
            // fades in over the first stretch behind the body (no hard edge at it), out as it ages
            float near = (float) Mth.clamp((path.get(path.size() - 1).pos.distanceTo(p.pos)) / 0.8, 0.0, 1.0);
            float alpha = (float) Math.pow(1f - age, 1.6) * (0.35f + 0.65f * near) * (upright ? 0.9f : 0.7f);
            double h = p.height;
            double rise = age * 0.6;
            Vec3 a, b;
            if (upright) {
                double half = h * (0.46 + 0.22 * age);
                Vec3 mid = p.pos.add(0, h * 0.5 + rise, 0);
                a = mid.add(0, -half, 0);
                b = mid.add(0, half, 0);
            } else {
                Vec3 tan = i + 1 < path.size() ? path.get(i + 1).pos.subtract(p.pos) : p.pos.subtract(path.get(i - 1).pos);
                Vec3 side = new Vec3(-tan.z, 0, tan.x);
                side = side.lengthSqr() < 1e-8 ? new Vec3(1, 0, 0) : side.normalize();
                double half = 0.32 + 0.55 * age;
                Vec3 mid = p.pos.add(0, h * 0.55 + rise, 0);
                a = mid.add(side.scale(-half));
                b = mid.add(side.scale(half));
            }
            // the smoke drifts slowly backwards along the ribbon as it churns
            float u = (float) (dist / 3.5) - time * 0.02f;
            if (pa != null) {
                quad(vc, m, n, pa.subtract(cam), pb.subtract(cam), b.subtract(cam), a.subtract(cam), ua, u, alphaA, alpha);
            }
            pa = a;
            pb = b;
            ua = u;
            alphaA = alpha;
        }
    }

    private static void quad(VertexConsumer vc, Matrix4f m, Matrix3f n, Vec3 a0, Vec3 b0, Vec3 b1, Vec3 a1,
                             float u0, float u1, float al0, float al1) {
        // both windings: seen from either side
        v(vc, m, n, a0, u0, 1f, al0);
        v(vc, m, n, b0, u0, 0f, al0);
        v(vc, m, n, b1, u1, 0f, al1);
        v(vc, m, n, a1, u1, 1f, al1);
        v(vc, m, n, a1, u1, 1f, al1);
        v(vc, m, n, b1, u1, 0f, al1);
        v(vc, m, n, b0, u0, 0f, al0);
        v(vc, m, n, a0, u0, 1f, al0);
    }

    private static void v(VertexConsumer vc, Matrix4f m, Matrix3f n, Vec3 p, float u, float vv, float a) {
        vc.vertex(m, (float) p.x, (float) p.y, (float) p.z).color(1f, 1f, 1f, Mth.clamp(a, 0f, 1f)).uv(u, vv)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_BRIGHT).normal(n, 0f, 1f, 0f).endVertex();
    }
}
