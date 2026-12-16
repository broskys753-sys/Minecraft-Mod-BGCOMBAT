package dev.bgblades.client.fx;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.bgblades.BGBlades;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Kryos' ice in the world (client side): spikes of clear blue ice that burst out of the ground in a ring and later
 * shatter, a patch of frost spreading on the ground and fading, and the particles (snow, cold mist, shards, glints).
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, value = Dist.CLIENT)
public final class IceFx {
    private static final ResourceLocation ICE = new ResourceLocation(BGBlades.MOD_ID, "textures/entity/kryos_ice.png");
    private static final ResourceLocation GLOW = new ResourceLocation(BGBlades.MOD_ID, "textures/entity/kryos_glow.png");
    private static final int FULL_BRIGHT = 0xF000F0;
    private static final DustParticleOptions MIST = new DustParticleOptions(new Vector3f(0.72f, 0.9f, 1.0f), 1.4f);
    private static final DustParticleOptions MIST_DEEP = new DustParticleOptions(new Vector3f(0.35f, 0.65f, 1.0f), 1.1f);

    private static final class Spike {
        final Vec3 base, dir, side;
        final double height, width;
        final int owner;
        int age, life;
        Spike(Vec3 base, Vec3 dir, Vec3 side, double height, double width, int owner, int life) {
            this.base = base; this.dir = dir; this.side = side; this.height = height; this.width = width; this.owner = owner; this.life = life;
        }
    }

    private static final class Patch {
        final Vec3 at;
        final float radius;
        final int life;
        int age;
        Patch(Vec3 at, float radius, int life) {
            this.at = at; this.radius = radius; this.life = life;
        }
    }

    private static final List<Spike> SPIKES = new ArrayList<>();
    private static final List<Patch> PATCHES = new ArrayList<>();
    private static final int GROW = 3;

    private IceFx() {}

    // ================================================================== particles
    /** Cold mist drifting down. */
    public static void mist(ClientLevel level, Vec3 at, int n, double spread) {
        RandomSource r = level.random;
        for (int i = 0; i < n; i++) {
            Vec3 p = at.add(BladeFx.sphere(r, spread));
            level.addParticle(r.nextInt(3) == 0 ? MIST_DEEP : MIST, p.x, p.y, p.z, 0, -0.01, 0);
        }
    }

    /** A burst of ice shards and snow. */
    public static void burst(ClientLevel level, Vec3 at, int n, double speed) {
        RandomSource r = level.random;
        BlockParticleOption shard = new BlockParticleOption(ParticleTypes.BLOCK, r.nextBoolean() ? Blocks.ICE.defaultBlockState() : Blocks.BLUE_ICE.defaultBlockState());
        for (int i = 0; i < n; i++) {
            Vec3 v = BladeFx.sphere(r, speed);
            level.addParticle(shard, at.x, at.y, at.z, v.x, v.y + 0.05, v.z);
            if (i % 2 == 0) level.addParticle(ParticleTypes.SNOWFLAKE, at.x, at.y, at.z, v.x * 0.6, v.y * 0.6, v.z * 0.6);
        }
        sparkle(level, at);
        mist(level, at, 3, 0.15);
    }

    /** A flake of rime cracking off: a tiny splinter of ice falling. */
    public static void flake(ClientLevel level, Vec3 at) {
        RandomSource r = level.random;
        BlockParticleOption shard = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.PACKED_ICE.defaultBlockState());
        Vec3 v = BladeFx.sphere(r, 0.04);
        level.addParticle(shard, at.x, at.y, at.z, v.x, v.y - 0.02, v.z);
    }

    /** Dense cold vapour: white, slow, sinking (cold air is heavy). */
    public static void vapour(ClientLevel level, Vec3 at, int n) {
        RandomSource r = level.random;
        for (int i = 0; i < n; i++) {
            Vec3 p = at.add(BladeFx.sphere(r, 0.08));
            level.addParticle(ParticleTypes.CLOUD, p.x, p.y, p.z, (r.nextDouble() - 0.5) * 0.02, -0.03 - r.nextDouble() * 0.02, (r.nextDouble() - 0.5) * 0.02);
            level.addParticle(MIST, p.x, p.y, p.z, 0, -0.02, 0);
        }
    }

    /** Cold vapour lying on the ground round 'at', creeping outward to about 'reach'. */
    public static void groundVapour(ClientLevel level, Vec3 at, double reach) {
        RandomSource r = level.random;
        for (int i = 0; i < 10; i++) {
            double a = r.nextDouble() * Math.PI * 2, d = reach * (0.3 + 0.7 * r.nextDouble());
            double sp = 0.02 + r.nextDouble() * 0.03;
            level.addParticle(ParticleTypes.CLOUD, at.x + Math.cos(a) * d * 0.4, at.y + 0.08, at.z + Math.sin(a) * d * 0.4,
                    Math.cos(a) * sp, 0.0, Math.sin(a) * sp);
            if (i % 2 == 0) level.addParticle(MIST, at.x + Math.cos(a) * d, at.y + 0.1, at.z + Math.sin(a) * d, 0, 0, 0);
        }
    }

    /** A cold glint. */
    public static void sparkle(ClientLevel level, Vec3 at) {
        RandomSource r = level.random;
        Vec3 p = at.add(BladeFx.sphere(r, 0.06));
        level.addParticle(ParticleTypes.WAX_OFF, p.x, p.y, p.z, 0, 0, 0);
    }

    /** A flat ring of snow and mist rushing out from 'at'. */
    public static void shockwave(ClientLevel level, Vec3 at, double reach) {
        RandomSource r = level.random;
        int n = 48;
        for (int i = 0; i < n; i++) {
            double a = Math.PI * 2 * i / n + r.nextDouble() * 0.1;
            double sp = reach * 0.11 * (0.85 + r.nextDouble() * 0.3);
            Vec3 v = new Vec3(Math.cos(a) * sp, 0.01 + r.nextDouble() * 0.02, Math.sin(a) * sp);
            level.addParticle(ParticleTypes.SNOWFLAKE, at.x, at.y + 0.1, at.z, v.x, v.y, v.z);
            if (i % 2 == 0) level.addParticle(MIST, at.x + v.x, at.y + 0.15, at.z + v.z, v.x * 0.6, 0, v.z * 0.6);
            if (i % 3 == 0) level.addParticle(ParticleTypes.CLOUD, at.x, at.y + 0.1, at.z, v.x * 0.7, 0.01, v.z * 0.7);
        }
    }

    // ================================================================== the ground
    /** A patch of frost spreading out on the ground round 'at' (to 'radius'), fading after 'life' ticks. */
    public static void frostPatch(ClientLevel level, Vec3 at, float radius, int life) {
        PATCHES.add(new Patch(at, radius, life));
        while (PATCHES.size() > 16) PATCHES.remove(0);
    }

    /** n spikes of ice burst out of the ground in a ring round e, leaning out; they stand 'life' ticks, then shatter. */
    public static void spikeRing(ClientLevel level, LivingEntity e, int n, int life) {
        RandomSource r = level.random;
        Vec3 c = e.position();
        double off = r.nextDouble() * Math.PI * 2;
        for (int i = 0; i < n; i++) {
            double a = off + Math.PI * 2 * i / n + (r.nextDouble() - 0.5) * 0.25;
            double rad = 1.5 + r.nextDouble() * 0.8;
            Vec3 out = new Vec3(Math.cos(a), 0, Math.sin(a));
            Vec3 base = groundAt(level, c.add(out.scale(rad)));
            if (base == null) continue;
            double lean = 0.35 + r.nextDouble() * 0.35;
            Vec3 dir = new Vec3(0, 1, 0).add(out.scale(lean)).add(BladeFx.sphere(r, 0.12)).normalize();
            Vec3 side = dir.cross(out).normalize();
            double hgt = 0.7 + r.nextDouble() * 0.9;
            SPIKES.add(new Spike(base.subtract(dir.scale(0.15)), dir, side, hgt, 0.13 + r.nextDouble() * 0.1, e.getId(), life));
            // and smaller ones round it
            if (r.nextBoolean()) {
                Vec3 b2 = groundAt(level, c.add(out.scale(rad + 0.35)).add(side.scale(0.25)));
                if (b2 != null) SPIKES.add(new Spike(b2.subtract(dir.scale(0.1)), dir.add(side.scale(0.3)).normalize(), side, hgt * 0.5, 0.08, e.getId(), life));
            }
            BlockState below = level.getBlockState(BlockPos.containing(base.x, base.y - 0.2, base.z));
            for (int k = 0; k < 6; k++) {
                Vec3 v = BladeFx.sphere(r, 0.12).add(0, 0.15, 0);
                level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, below.isAir() ? Blocks.SNOW_BLOCK.defaultBlockState() : below),
                        base.x, base.y + 0.1, base.z, v.x, v.y, v.z);
            }
            burst(level, base.add(dir.scale(hgt * 0.5)), 3, 0.08);
        }
        while (SPIKES.size() > 80) SPIKES.remove(0);
    }

    /** Shatters the spikes raised by e now. */
    public static void shatterSpikes(ClientLevel level, LivingEntity e) {
        for (Spike s : SPIKES) if (s.owner == e.getId() && s.age < s.life) s.life = s.age;
    }

    private static Vec3 groundAt(ClientLevel level, Vec3 p) {
        BlockPos.MutableBlockPos bp = new BlockPos.MutableBlockPos();
        for (int dy = 2; dy >= -3; dy--) {
            bp.set(Mth.floor(p.x), Mth.floor(p.y) + dy, Mth.floor(p.z));
            BlockState st = level.getBlockState(bp);
            BlockState above = level.getBlockState(bp.above());
            if (!st.getCollisionShape(level, bp).isEmpty() && above.getCollisionShape(level, bp.above()).isEmpty())
                return new Vec3(p.x, bp.getY() + st.getCollisionShape(level, bp).max(net.minecraft.core.Direction.Axis.Y), p.z);
        }
        return null;
    }

    // ================================================================== tick and drawing
    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            SPIKES.clear();
            PATCHES.clear();
            return;
        }
        if (mc.isPaused()) return;
        dev.bgblades.client.CleaverRenderer.prune();
        Iterator<Spike> it = SPIKES.iterator();
        while (it.hasNext()) {
            Spike s = it.next();
            s.age++;
            if (s.age >= s.life) {
                // shatter: shards fly out, glass breaking
                RandomSource r = level.random;
                BlockParticleOption shard = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.ICE.defaultBlockState());
                for (int k = 0; k < 12; k++) {
                    Vec3 p = s.base.add(s.dir.scale(s.height * r.nextDouble()));
                    Vec3 v = BladeFx.sphere(r, 0.2).add(0, 0.12, 0);
                    level.addParticle(shard, p.x, p.y, p.z, v.x, v.y, v.z);
                    if (k % 3 == 0) level.addParticle(ParticleTypes.SNOWFLAKE, p.x, p.y, p.z, v.x * 0.5, v.y * 0.5, v.z * 0.5);
                }
                if (r.nextInt(3) == 0)
                    level.playLocalSound(s.base.x, s.base.y, s.base.z, SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 0.5f, 0.8f + r.nextFloat() * 0.5f, false);
                it.remove();
            }
        }
        PATCHES.removeIf(p -> ++p.age > p.life);
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        if (SPIKES.isEmpty() && PATCHES.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        float partial = event.getPartialTick();
        Vec3 cam = event.getCamera().getPosition();
        PoseStack.Pose ps = event.getPoseStack().last();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        if (!PATCHES.isEmpty()) {
            VertexConsumer vc = buffers.getBuffer(RenderType.entityTranslucent(GLOW));
            for (Patch p : PATCHES) {
                float age = p.age + partial;
                float grow = Mth.clamp(age / 10f, 0f, 1f);
                float fade = Mth.clamp((p.life - age) / 30f, 0f, 1f);
                double rad = p.radius * (0.3 + 0.7 * (1 - (1 - grow) * (1 - grow)));
                Vec3 c = p.at.add(0, 0.02, 0).subtract(cam);
                quad(vc, ps, c.add(-rad, 0, -rad), c.add(-rad, 0, rad), c.add(rad, 0, rad), c.add(rad, 0, -rad),
                        0.8f, 0.93f, 1f, 0.75f * fade, new Vec3(0, 1, 0));
            }
            buffers.endBatch(RenderType.entityTranslucent(GLOW));
        }
        if (!SPIKES.isEmpty()) {
            VertexConsumer vc = buffers.getBuffer(RenderType.entityTranslucent(ICE));
            for (Spike s : SPIKES) {
                float age = s.age + partial;
                double k = Mth.clamp(age / GROW, 0f, 1f);
                k = 1 - (1 - k) * (1 - k);
                double hgt = s.height * k;
                Vec3 b = s.base.subtract(cam);
                Vec3 x = s.side, y = s.dir.cross(s.side).normalize();
                int sides = 6;
                double w = s.width, shaft = hgt * 0.72;
                Vec3 top = b.add(s.dir.scale(hgt));
                for (int i = 0; i < sides; i++) {
                    double a0 = Math.PI * 2 * i / sides, a1 = Math.PI * 2 * (i + 1) / sides;
                    Vec3 d0 = x.scale(Math.cos(a0)).add(y.scale(Math.sin(a0))), d1 = x.scale(Math.cos(a1)).add(y.scale(Math.sin(a1)));
                    Vec3 n = d0.add(d1).normalize();
                    float u0 = (float) i / sides, u1 = (float) (i + 1) / sides;
                    Vec3 p0 = b.add(d0.scale(w)), p1 = b.add(d1.scale(w));
                    Vec3 q0 = b.add(s.dir.scale(shaft)).add(d0.scale(w * 0.85)), q1 = b.add(s.dir.scale(shaft)).add(d1.scale(w * 0.85));
                    iceQuad(vc, ps, p0, q0, q1, p1, u0, u1, 0f, 0.7f, n, 0.75f, 0.9f, 1f, 0.8f);
                    iceQuad(vc, ps, q0, top, top, q1, u0, u1, 0.7f, 1f, n.add(s.dir).normalize(), 0.9f, 0.97f, 1f, 0.85f);
                }
            }
            buffers.endBatch(RenderType.entityTranslucent(ICE));
        }
    }

    private static void iceQuad(VertexConsumer vc, PoseStack.Pose ps, Vec3 p0, Vec3 p1, Vec3 p2, Vec3 p3, float u0, float u1, float v0, float v1,
                                Vec3 n, float r, float g, float b, float a) {
        Matrix4f m = ps.pose();
        Matrix3f nm = ps.normal();
        Vec3[] p = {p0, p1, p2, p3};
        float[] u = {u0, u0, u1, u1}, v = {v0, v1, v1, v0};
        for (int pass = 0; pass < 2; pass++) {
            for (int k = 0; k < 4; k++) {
                int i = pass == 0 ? k : 3 - k;
                Vec3 nn = pass == 0 ? n : n.scale(-1);
                vc.vertex(m, (float) p[i].x, (float) p[i].y, (float) p[i].z).color(r, g, b, a).uv(u[i], v[i]).overlayCoords(OverlayTexture.NO_OVERLAY)
                        .uv2(FULL_BRIGHT).normal(nm, (float) nn.x, (float) nn.y, (float) nn.z).endVertex();
            }
        }
    }

    private static void quad(VertexConsumer vc, PoseStack.Pose ps, Vec3 p0, Vec3 p1, Vec3 p2, Vec3 p3, float r, float g, float b, float a, Vec3 n) {
        Matrix4f m = ps.pose();
        Matrix3f nm = ps.normal();
        Vec3[] p = {p0, p1, p2, p3};
        float[] u = {0f, 0f, 1f, 1f}, v = {0f, 1f, 1f, 0f};
        for (int k = 0; k < 4; k++) {
            vc.vertex(m, (float) p[k].x, (float) p[k].y, (float) p[k].z).color(r, g, b, Mth.clamp(a, 0f, 1f)).uv(u[k], v[k])
                    .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_BRIGHT).normal(nm, (float) n.x, (float) n.y, (float) n.z).endVertex();
        }
    }

    public static void clear() {
        SPIKES.clear();
        PATCHES.clear();
    }
}
