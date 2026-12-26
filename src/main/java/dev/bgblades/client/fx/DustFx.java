package dev.bgblades.client.fx;

import dev.bgblades.registry.ModParticles;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Ground dust of the side dashes: a thick burst where the push happens, a trail of dust puffs that stays behind
 * the character and fades slowly, and small bits of the ground kicked up. Not glowing: it takes the light of the
 * world and the colour of the ground under the feet.
 */
public final class DustFx {
    private DustFx() {}

    /** Start of the dash: the push foot digs in. dir = unit direction of the dash. */
    public static void start(ClientLevel level, Entity e, Vec3 dir) {
        RandomSource r = level.random;
        Vec3 p = e.position();
        float[] c = groundColor(level, e);
        for (int i = 0; i < 12; i++) {
            Vec3 v = dir.scale(-(0.04 + r.nextDouble() * 0.10)).add(BladeFx.sphere(r, 0.06)).add(0, 0.015 + r.nextDouble() * 0.03, 0);
            dust(level, p.add(BladeFx.sphere(r, 0.35)).add(0, 0.1, 0), v, c, 1.0f + r.nextFloat() * 0.6f);
        }
        debris(level, e, dir, 8, 1.0);
        BlockState under = level.getBlockState(e.blockPosition().below());
        if (!under.isAir()) {
            var st = under.getSoundType();
            level.playLocalSound(p.x, p.y, p.z, st.getStepSound(), SoundSource.PLAYERS, st.getVolume() * 0.9f, st.getPitch() * 0.75f, false);
        }
    }

    /** A foot driven into the ground ahead with a blow: a low puff spreading out from it, a few grains. */
    public static void step(ClientLevel level, Entity e, Vec3 fwd, int n) {
        RandomSource r = level.random;
        Vec3 p = e.position().add(fwd.scale(0.45));
        float[] c = groundColor(level, e);
        for (int i = 0; i < n; i++) {
            double a = (i + r.nextDouble()) * Math.PI * 2 / n;
            Vec3 out = new Vec3(Math.cos(a), 0, Math.sin(a));
            dust(level, p.add(out.scale(0.15)).add(0, 0.06, 0), out.scale(0.05 + r.nextDouble() * 0.04).add(fwd.scale(0.02)).add(0, 0.012, 0),
                    c, 0.6f + r.nextFloat() * 0.4f);
        }
        debris(level, e, fwd.scale(-1), Math.max(2, n / 3), 0.45);
    }

    /** Every tick of the dash: dust at the feet, left behind and drifting away from the direction of motion. */
    public static void trail(ClientLevel level, Entity e, Vec3 dir, int tick) {
        RandomSource r = level.random;
        Vec3 p = e.position().subtract(dir.scale(0.25));
        float[] c = groundColor(level, e);
        for (int i = 0; i < 3; i++) {
            Vec3 v = dir.scale(-(0.02 + r.nextDouble() * 0.05)).add(BladeFx.sphere(r, 0.03)).add(0, 0.01 + r.nextDouble() * 0.02, 0);
            dust(level, p.add(BladeFx.sphere(r, 0.25)).add(0, 0.08, 0), v, c, 0.7f + r.nextFloat() * 0.5f);
        }
        if (tick % 2 == 0) debris(level, e, dir, 2, 0.7);
    }

    /** A thick dust cloud at a point (wall impacts), tinted with the given block, thrown along dir. */
    public static void burst(ClientLevel level, Vec3 at, Vec3 dir, BlockState state, int n) {
        RandomSource r = level.random;
        float[] c = colorOf(level, state, BlockPos.containing(at));
        for (int i = 0; i < n; i++) {
            Vec3 v = dir.scale(0.04 + r.nextDouble() * 0.12).add(BladeFx.sphere(r, 0.08)).add(0, 0.02, 0);
            dust(level, at.add(BladeFx.sphere(r, 0.6)), v, c, 1.3f + r.nextFloat() * 0.9f);
        }
    }

    private static void dust(ClientLevel level, Vec3 p, Vec3 v, float[] c, float scale) {
        Particle part = Minecraft.getInstance().particleEngine.createParticle(ModParticles.DUST_PUFF.get(), p.x, p.y, p.z, v.x, v.y, v.z);
        if (part != null) {
            part.setColor(c[0], c[1], c[2]);
            part.scale(scale);
        }
    }

    private static void debris(ClientLevel level, Entity e, Vec3 dir, int n, double strength) {
        BlockState under = level.getBlockState(e.blockPosition().below());
        if (under.isAir()) return;
        RandomSource r = level.random;
        BlockParticleOption bits = new BlockParticleOption(ParticleTypes.BLOCK, under);
        Vec3 p = e.position();
        for (int i = 0; i < n; i++) {
            Vec3 v = dir.scale(-(0.08 + r.nextDouble() * 0.14) * strength).add(BladeFx.sphere(r, 0.08))
                    .add(0, (0.12 + r.nextDouble() * 0.2) * strength, 0);
            level.addParticle(bits, p.x + (r.nextDouble() - 0.5) * 0.4, p.y + 0.05, p.z + (r.nextDouble() - 0.5) * 0.4, v.x, v.y, v.z);
        }
    }

    /** Light dust mixed with the map colour of the block under the entity. */
    private static float[] groundColor(ClientLevel level, Entity e) {
        BlockPos below = e.blockPosition().below();
        return colorOf(level, level.getBlockState(below), below);
    }

    private static float[] colorOf(ClientLevel level, BlockState s, BlockPos below) {
        if (s == null) s = net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
        float br = 0.80f, bg = 0.77f, bb = 0.72f;
        if (!s.isAir() && !NullVoidFx.onWater(Vec3.atCenterOf(below))) {
            int col = s.getMapColor(level, below).col;
            float cr = ((col >> 16) & 255) / 255f, cg = ((col >> 8) & 255) / 255f, cb = (col & 255) / 255f;
            br = 0.45f * br + 0.55f * cr;
            bg = 0.45f * bg + 0.55f * cg;
            bb = 0.45f * bb + 0.55f * cb;
        }
        return new float[]{br, bg, bb};
    }
}
