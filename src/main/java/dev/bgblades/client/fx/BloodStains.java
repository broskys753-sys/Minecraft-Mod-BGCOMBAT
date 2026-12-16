package dev.bgblades.client.fx;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.bgblades.BGBlades;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Blood on the world: stains of every size and shape on the ground AND on walls and blocks - small specks where a
 * drop lands, splats, long streaks where a spray hit a surface at a slant, pools where blood keeps falling. Deep
 * red in the middle, lighter and see-through at the edges (the texture atlas), darkening as they dry, gone after
 * several seconds. Client-side only.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, value = Dist.CLIENT)
public final class BloodStains {
    private static final ResourceLocation TEX = new ResourceLocation(BGBlades.MOD_ID, "textures/entity/blood_stain.png");
    private static final int MAX = 600;
    private static final float FADE = 40f;

    /** Atlas rows: 4 variants each. */
    private static final int SPLAT = 0, POOL = 1, STREAK = 2, SPECKS = 3;

    private static final class Stain {
        final Vec3 pos, normal, u, v;  // centre (already off the surface), plane axes (u = along the stretch)
        double size;
        final double stretch;
        final int row, col, light;
        final float born, life;
        /** Spreading out slowly over this many ticks, slower and slower (0 = the usual quick splash). */
        float spread;

        Stain(Vec3 pos, Vec3 normal, Vec3 u, Vec3 v, double size, double stretch, int row, int col, int light, float born, float life) {
            this.pos = pos; this.normal = normal; this.u = u; this.v = v; this.size = size; this.stretch = stretch;
            this.row = row; this.col = col; this.light = light; this.born = born; this.life = life;
        }
    }

    private static final List<Stain> STAINS = new ArrayList<>();

    private BloodStains() {}

    private static float now(float partial) {
        ClientLevel level = Minecraft.getInstance().level;
        return level == null ? 0f : (level.getGameTime() % 100000L) + partial;
    }

    /**
     * Adds a stain on a surface.
     *
     * @param hit     a point on the surface
     * @param face    the face of the block it is on (UP = ground)
     * @param along   direction the blood was flying (stretches streaks along it), or null
     */
    public static void add(ClientLevel level, Vec3 hit, Direction face, Vec3 along, int row, double size, double stretch) {
        float t = now(0f);
        Vec3 n = new Vec3(face.getStepX(), face.getStepY(), face.getStepZ());
        // pool up: a drop on an existing stain makes it spread instead of piling up
        if (row == SPECKS || size < 0.25) {
            for (Stain s : STAINS) {
                if (s.normal.equals(n) && s.pos.distanceToSqr(hit) < s.size * s.size * 0.1) {
                    s.size = Math.min(1.6, s.size + 0.03);
                    return;
                }
            }
        }
        RandomSource r = level.random;
        Vec3 u;
        if (along != null) u = along.subtract(n.scale(along.dot(n)));
        else u = Vec3.ZERO;
        if (u.lengthSqr() < 1e-4) {
            // no direction on this plane: a random rotation (on walls, runs tend to go down)
            Vec3 ref = Math.abs(n.y) > 0.5 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
            Vec3 a = ref.subtract(n.scale(ref.dot(n))).normalize();
            Vec3 b = n.cross(a);
            double ang = r.nextDouble() * Math.PI * 2;
            u = a.scale(Math.cos(ang)).add(b.scale(Math.sin(ang)));
        }
        u = u.normalize();
        Vec3 v = n.cross(u).normalize();
        double lift = 0.006 + (STAINS.size() % 11) * 0.0005; // off the surface, no z-fighting between stains
        Vec3 p = hit.add(n.scale(lift));
        if (STAINS.size() >= MAX) STAINS.remove(0);
        int light = LevelRenderer.getLightColor(level, BlockPos.containing(hit.add(n.scale(0.3))));
        float life = 200f + r.nextFloat() * 80f; // 10..14 s
        STAINS.add(new Stain(p, n, u, v, size, stretch, row, r.nextInt(4), light, t, life));
    }

    /** A drop of blood landed on the ground at (x, y, z) (y = top of the block): a speck or a little splat. */
    public static void drop(ClientLevel level, double x, double y, double z) {
        RandomSource r = level.random;
        boolean speck = r.nextInt(3) > 0;
        add(level, new Vec3(x, y, z), Direction.UP, null, speck ? SPECKS : SPLAT, speck ? 0.16 + r.nextDouble() * 0.14 : 0.22 + r.nextDouble() * 0.18, 1.0);
    }

    /** A drop flying sideways hit a wall: a small stain on that face. */
    public static void dropOnWall(ClientLevel level, Vec3 at, Direction face, Vec3 motion) {
        RandomSource r = level.random;
        add(level, at, face, motion, r.nextBoolean() ? SPECKS : SPLAT, 0.16 + r.nextDouble() * 0.16, 1.0);
    }

    /**
     * Blood thrown out of a wound: a few rays fly from it, mostly along dir and falling; wherever one meets a block
     * (ground, wall, a tree...) it leaves a stain - big and splashed close by, a long streak at a slant, specks
     * far away.
     */
    public static void splatter(ClientLevel level, Vec3 from, Vec3 dir, int rays, double reach) {
        RandomSource r = level.random;
        for (int i = 0; i < rays; i++) {
            Vec3 d = dir.scale(0.8).add((r.nextDouble() - 0.5) * 1.6, -0.25 - r.nextDouble() * 0.9, (r.nextDouble() - 0.5) * 1.6);
            if (d.lengthSqr() < 1e-4) continue;
            d = d.normalize();
            double len = reach * (0.4 + r.nextDouble() * 0.6);
            BlockHitResult hit = level.clip(new ClipContext(from, from.add(d.scale(len)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, null));
            if (hit.getType() != HitResult.Type.BLOCK) continue;
            Vec3 at = hit.getLocation();
            Direction face = hit.getDirection();
            double dist = at.distanceTo(from);
            Vec3 n = new Vec3(face.getStepX(), face.getStepY(), face.getStepZ());
            double slant = 1.0 - Math.abs(d.dot(n));   // 0 = head-on, 1 = grazing
            int row;
            double size, stretch = 1.0;
            if (slant > 0.55) {
                row = STREAK;
                size = 0.6 + r.nextDouble() * 0.7;
                stretch = 1.6 + slant * 1.4;
            } else if (dist < reach * 0.45) {
                row = r.nextInt(3) == 0 ? POOL : SPLAT;
                size = 0.7 + r.nextDouble() * 0.8;
            } else {
                row = r.nextBoolean() ? SPECKS : SPLAT;
                size = 0.4 + r.nextDouble() * 0.5;
            }
            add(level, at, face, d, row, size, stretch);
        }
    }

    /**
     * A fan of blood on the ground spreading out from 'from' (the end of a neck lying there) along dir: a pool where
     * it starts, then streaks running out at angles across about 80 degrees, longer in the middle, specks at the ends.
     */
    public static void fan(ClientLevel level, Vec3 from, Vec3 dir, double reach) {
        Vec3 f = new Vec3(dir.x, 0, dir.z);
        if (f.lengthSqr() < 1e-6) return;
        f = f.normalize();
        RandomSource r = level.random;
        pool(level, from, 0.8);
        int rays = 9;
        for (int i = 0; i < rays; i++) {
            double ang = Math.toRadians(-40 + 80.0 * i / (rays - 1) + (r.nextDouble() - 0.5) * 6);
            Vec3 d = new Vec3(f.x * Math.cos(ang) - f.z * Math.sin(ang), 0, f.x * Math.sin(ang) + f.z * Math.cos(ang));
            double len = reach * (1.0 - 0.45 * Math.abs(ang) / Math.toRadians(40)) * (0.85 + r.nextDouble() * 0.3);
            for (int k = 0; k < 3; k++) {
                double dist = len * (0.3 + 0.33 * k);
                Vec3 p = from.add(d.scale(dist));
                BlockHitResult hit = level.clip(new ClipContext(p.add(0, 0.6, 0), p.add(0, -2.0, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, null));
                if (hit.getType() != HitResult.Type.BLOCK || hit.getDirection() != Direction.UP) continue;
                int row = k == 2 ? SPECKS : STREAK;
                double size = k == 2 ? 0.35 + r.nextDouble() * 0.2 : 0.55 + r.nextDouble() * 0.3 - 0.1 * k;
                add(level, hit.getLocation(), Direction.UP, d, row, size, k == 2 ? 1.0 : 2.2);
            }
        }
    }

    /** A pool of blood welling out from pos (ground under it, if any) and spreading over 'ticks', slowing down all
     *  the while until it stops at 'size'. */
    public static void spreadingPool(ClientLevel level, Vec3 pos, double size, int ticks) {
        BlockHitResult hit = level.clip(new ClipContext(pos.add(0, 0.5, 0), pos.add(0, -2.5, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, null));
        if (hit.getType() != HitResult.Type.BLOCK || hit.getDirection() != Direction.UP) return;
        add(level, hit.getLocation(), Direction.UP, null, POOL, size, 1.0);
        Stain s = STAINS.get(STAINS.size() - 1);
        Stain t = new Stain(s.pos, s.normal, s.u, s.v, size, 1.0, POOL, s.col, s.light, s.born, ticks + 260f);
        t.spread = ticks;
        STAINS.set(STAINS.size() - 1, t);
    }

    /** A wide pool where a body lies or blood pours out (ground under pos, if any). */
    public static void pool(ClientLevel level, Vec3 pos, double size) {
        BlockHitResult hit = level.clip(new ClipContext(pos.add(0, 0.5, 0), pos.add(0, -2.5, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, null));
        if (hit.getType() != HitResult.Type.BLOCK || hit.getDirection() != Direction.UP) return;
        add(level, hit.getLocation(), Direction.UP, null, POOL, size, 1.0);
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            STAINS.clear();
            return;
        }
        if (STAINS.isEmpty()) return;
        float time = now(event.getPartialTick());
        Vec3 cam = event.getCamera().getPosition();
        PoseStack.Pose ps = event.getPoseStack().last();
        Matrix4f m = ps.pose();
        Matrix3f nm = ps.normal();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        RenderType type = RenderType.entityTranslucent(TEX);
        VertexConsumer vc = buffers.getBuffer(type);
        Iterator<Stain> it = STAINS.iterator();
        while (it.hasNext()) {
            Stain s = it.next();
            float age = time - s.born;
            if (age > s.life || age < -5f) {
                it.remove();
                continue;
            }
            if (s.pos.distanceToSqr(cam) > 64 * 64) continue;
            float alpha = age > s.life - FADE ? (s.life - age) / FADE : 1f;
            float shade = 1f - 0.4f * Mth.clamp(age / s.life, 0f, 1f); // drying: darker
            double grow = 0.55 + 0.45 * Math.min(1f, age / 5f);       // splashes out in a quarter of a second
            if (s.spread > 0) {
                float k = Mth.clamp(age / s.spread, 0f, 1f);
                grow = 0.06 + 0.94 * (1 - Math.pow(1 - k, 3));         // welling out, slower and slower, then still
            }
            double hu = s.size * 0.5 * grow * s.stretch, hv = s.size * 0.5 * grow;
            Vec3 c = s.pos.subtract(cam);
            Vec3 a = s.u.scale(hu), b = s.v.scale(hv);
            float u0 = s.col * 0.25f, u1 = u0 + 0.25f, v0 = s.row * 0.25f, v1 = v0 + 0.25f;
            Vec3 p0 = c.subtract(a).subtract(b), p1 = c.subtract(a).add(b), p2 = c.add(a).add(b), p3 = c.add(a).subtract(b);
            float nx = (float) s.normal.x, ny = (float) s.normal.y, nz = (float) s.normal.z;
            vert(vc, m, nm, p0, u0, v0, shade, alpha, s.light, nx, ny, nz);
            vert(vc, m, nm, p1, u0, v1, shade, alpha, s.light, nx, ny, nz);
            vert(vc, m, nm, p2, u1, v1, shade, alpha, s.light, nx, ny, nz);
            vert(vc, m, nm, p3, u1, v0, shade, alpha, s.light, nx, ny, nz);
        }
        buffers.endBatch(type);
    }

    private static void vert(VertexConsumer vc, Matrix4f m, Matrix3f n, Vec3 p, float u, float v, float shade, float a, int light,
                             float nx, float ny, float nz) {
        vc.vertex(m, (float) p.x, (float) p.y, (float) p.z).color(shade, shade, shade, Mth.clamp(a, 0f, 1f)).uv(u, v)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, nx, ny, nz).endVertex();
    }

    public static void clear() {
        STAINS.clear();
    }
}
