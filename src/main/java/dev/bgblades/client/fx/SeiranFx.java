package dev.bgblades.client.fx;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.bgblades.BGBlades;
import dev.bgblades.client.ClientFxJoints;
import dev.bgblades.client.animation.AnimationSystem;
import dev.bgblades.combat.CombatAction;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;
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
 * Seiran's blue strikes (after the effects of the user's reference video), all drawn here:
 * <ul>
 * <li>the striking forearm lit up bright blue (haze, core, rings running down it, spiralling glints) and Kryos'
 * cold blue fire on the fists;</li>
 * <li>a burst at the fist (a white-hot star with cyan spikes) and rings inside rings of force flying out from it,
 * a ragged white spiked edge, speed lines, a blue haze (M1 1 right, M1 2 left);</li>
 * <li>the fist in the ground: rings flat on the ground, a burst, earth and dust thrown up, blue drops (M1 2);</li>
 * <li>the leg's path in the flip: a ribbon, cyan in the middle with a black edge, the heel's impact (M1 3);</li>
 * <li>the hook's ribbon, a ball of blue light with a ring at each blow of the flurry, and the last punch: a huge
 * burst, white ink crescents flung round him, a dark ring of torn air, blue glints rising after (M1 4);</li>
 * <li>his stance: a burst from the chest and a ring on the ground (transformation); faint blue glints at the fists.</li>
 * </ul>
 * The ticks are those of the clips (tools/efanim/anims_seiran.py) and of the hits (combat/SeiranM1.java).
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, value = Dist.CLIENT)
public final class SeiranFx {
    private static final ResourceLocation BURST = tex("sr_burst"), RING = tex("sr_ring"), ORB = tex("sr_orb"), SPARK = tex("sr_spark"),
            BAND = tex("sr_band"), BRUSH = tex("sr_brush"), SMOKE = tex("sr_smoke");
    private static final int FULL_BRIGHT = 0xF000F0;
    private static final boolean DEBUG = Boolean.getBoolean("bgblades.autotest");
    /** Cyan, and the light blue of the glints. */
    private static final float[] CYAN = {0.25f, 0.85f, 1f}, ICE = {0.55f, 0.85f, 1f}, WHITE = {1f, 1f, 1f}, DEEP = {0.15f, 0.45f, 1f};

    private static ResourceLocation tex(String n) {
        return new ResourceLocation(BGBlades.MOD_ID, "textures/entity/" + n + ".png");
    }

    private SeiranFx() {}

    // ================================================================== what is going on
    /** entity id -> {action, start game time, last tick whose events were played}. */
    private static final Map<Integer, Object[]> ACTIVE = new HashMap<>();

    public static void onAction(LivingEntity e, CombatAction a) {
        ACTIVE.put(e.getId(), new Object[]{a, e.level().getGameTime(), -1});
        if (a == CombatAction.SR_M1_3) track(e, "Leg_R", new Vec3(0, -0.72, 0), 4, 11.5f, 0.65f);
        if (a == CombatAction.SR_M1_4) track(e, "Tool_R", Vec3.ZERO, 1.2f, 4.8f, 0.5f);
        // the limb that strikes lights up, bright blue, from just before the blow to just after
        switch (a) {
            case SR_M1_1 -> glow(e, true, false, 0.5f, 9f);
            case SR_M1_2 -> glow(e, false, false, 0.5f, 9f);
            case SR_M1_3 -> glow(e, true, true, 2f, 12f);
            case SR_M1_4 -> {
                glow(e, true, false, 0f, 22f);
                glow(e, false, false, 4.5f, 15f);
            }
            default -> {}
        }
    }

    /** Every client tick for a Seiran in his stance (BladeClient): the events of what he is doing, the glints. */
    public static void tickFx(ClientLevel level, LivingEntity e, boolean on, int sinceToggle) {
        RandomSource r = level.random;
        if (on && sinceToggle > 9) {
            // the cold blue fire burning on his fists (Kryos' flames), stronger on the arm that strikes
            for (boolean right : new boolean[]{true, false}) {
                Vec3 p = limb(e, right ? 1 : 3, 1f);
                if (p == null) continue;
                float g = glowNow(e, right, false);
                PhotonFx.coldFlame(p, 0.75f + 0.9f * g);
                if (g > 0.3f) {
                    Vec3 el = limb(e, right ? 0 : 2, 1f);
                    if (el != null) {
                        for (double u : new double[]{0.25, 0.55, 0.85}) PhotonFx.coldFlame(el.add(p.subtract(el).scale(u)), 0.9f * g);
                        // sparks thrown off the lit forearm
                        for (int i = 0; i < 2; i++) {
                            Vec3 q = el.add(p.subtract(el).scale(r.nextDouble()));
                            sprite(q, sph(r, 0.06).add(0, 0.02, 0), null, SPARK, true, 0.13f, 0.02f, 7 + r.nextInt(5), r.nextBoolean() ? CYAN : WHITE, 1f);
                        }
                    }
                }
                if (e.tickCount % 4 == 0 && r.nextFloat() < 0.5f)
                    sprite(p.add(sph(r, 0.12)), new Vec3(0, 0.025, 0), null, SPARK, true, 0.12f, 0.02f, 10, ICE, 0.9f);
            }
            float gl = glowNow(e, true, true);
            if (gl > 0.3f) {
                Vec3 foot = limb(e, 5, 1f);
                if (foot != null) PhotonFx.coldFlame(foot, 1.1f * gl);
            }
        }
        Object[] st = ACTIVE.get(e.getId());
        if (st == null) return;
        CombatAction a = (CombatAction) st[0];
        int t = (int) (level.getGameTime() - (Long) st[1]);
        int done = (Integer) st[2];
        if (t > 40 || (t > 1 && AnimationSystem.current(e) != a)) {
            ACTIVE.remove(e.getId());
            return;
        }
        for (int k = done + 1; k <= t; k++) event(level, e, a, k);
        st[2] = t;
    }

    private static Vec3 fwd(LivingEntity e) {
        float yaw = e.getYRot() * Mth.DEG_TO_RAD;
        return new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw));
    }

    private static Vec3 fist(LivingEntity e, boolean right, double ahead) {
        Vec3 f = fwd(e);
        Vec3 p = limb(e, right ? 1 : 3, 1f);
        if (p == null) p = e.position().add(f.scale(0.9)).add(0, 1.35, 0);
        return p.add(f.scale(ahead));
    }

    private static void event(ClientLevel level, LivingEntity e, CombatAction a, int t) {
        RandomSource r = level.random;
        Vec3 f = fwd(e), feet = e.position();
        switch (a) {
            case SR_TRANSFORM -> {
                if (t == 9) {
                    Vec3 chest = feet.add(0, 1.3, 0);
                    sprite(chest, Vec3.ZERO, null, BURST, true, 0.6f, 3.0f, 7, CYAN, 1f);
                    sprite(chest, Vec3.ZERO, null, BURST, true, 0.3f, 1.4f, 4, WHITE, 1f);
                    sprite(feet.add(0, 0.06, 0), Vec3.ZERO, new Vec3(0, 1, 0), RING, true, 0.6f, 4.5f, 10, CYAN, 1f);
                    glints(r, chest, 24, 0.9, 0.12);
                    sound(level, chest, SoundEvents.AMETHYST_BLOCK_RESONATE, 1.0f, 0.6f);
                    sound(level, chest, SoundEvents.GENERIC_EXPLODE, 0.35f, 1.6f);
                }
            }
            case SR_M1_1 -> {
                if (t == 5) punchBlast(level, e, fist(e, true, 0.35), f, 1.0f);
                if (t == 2) sound(level, feet, SoundEvents.PLAYER_ATTACK_SWEEP, 0.5f, 1.6f);
            }
            case SR_M1_2 -> {
                if (t == 5) punchBlast(level, e, fist(e, false, 0.35), f, 1.0f);
                if (t == 2) sound(level, feet, SoundEvents.PLAYER_ATTACK_SWEEP, 0.5f, 1.7f);
            }
            case SR_M1_3 -> {
                if (t == 4) sound(level, feet, SoundEvents.PLAYER_ATTACK_SWEEP, 0.7f, 0.9f);
                if (t == 10) groundSmash(level, e, feet.add(f.scale(1.5)), 0.8f);
            }
            case SR_M1_4 -> {
                if (t == 2) sound(level, feet, SoundEvents.PLAYER_ATTACK_SWEEP, 0.7f, 1.2f);
                if (t == 4) {
                    Vec3 p = fist(e, true, 0.1);
                    sprite(p, Vec3.ZERO, null, BURST, true, 0.3f, 1.2f, 4, CYAN, 0.9f);
                    sound(level, p, SoundEvents.PLAYER_ATTACK_STRONG, 0.8f, 1.2f);
                }
                // the flurry (6, 7.5, 9, 10.5, 12, 13.5): a ball of blue light where each blow lands
                int[] at = {7, 9, 10, 12, 13, 15};
                for (int i = 0; i < at.length; i++) {
                    if (t != at[i]) continue;
                    boolean right = i % 2 == 0;
                    Vec3 p = fist(e, right, 0.3).add(sph(r, 0.15));
                    sprite(p, Vec3.ZERO, null, ORB, true, 0.25f, 1.15f, 7, CYAN, 1f);
                    sprite(p, Vec3.ZERO, f, RING, true, 0.3f, 1.5f, 6, CYAN, 0.8f);
                    sprite(p, Vec3.ZERO, null, BURST, true, 0.15f, 0.7f, 3, WHITE, 0.8f);
                    glints(r, p, 5, 0.25, 0.08);
                    sound(level, p, SoundEvents.PLAYER_ATTACK_KNOCKBACK, 0.7f, 1.3f + 0.1f * i);
                    sound(level, p, SoundEvents.AMETHYST_BLOCK_HIT, 0.6f, 1.4f);
                }
                if (t == 17) {
                    Vec3 p = fist(e, true, 0.4);
                    punchBlast(level, e, p, f, 1.6f);
                    // white ink crescents flung round him (in the plane across his front) and a dark ring of torn air
                    Vec3 c = feet.add(0, 1.2, 0).add(f.scale(0.6));
                    Vec3 x = new Vec3(-f.z, 0, f.x), y = new Vec3(0, 1, 0);
                    crescent(c, x, y, 1.6f, 3.4f, 0.4f, 4.4f, 0.42f, 10, 0f);
                    crescent(c, x, y, 2.0f, 4.1f, 2.4f, 4.0f, 0.36f, 11, 1.2f);
                    crescent(c, x, y, 1.3f, 2.6f, 4.3f, 3.6f, 0.28f, 9, 2.2f);
                    sprite(p.add(f.scale(0.5)), Vec3.ZERO, f, SMOKE, false, 0.8f, 3.6f, 12, new float[]{0.05f, 0.06f, 0.1f}, 0.75f);
                    DustFx.burst(level, feet.add(f.scale(1.2)).add(0, 0.3, 0), f, groundAt(level, feet), 14);
                    sound(level, p, SoundEvents.GENERIC_EXPLODE, 0.7f, 1.4f);
                }
                if (t >= 18 && t <= 28 && t % 2 == 0) {
                    // blue glints drifting up round him after the last blow
                    for (int i = 0; i < 5; i++) {
                        Vec3 p = feet.add(sph(r, 0.7)).add(0, 0.6 + r.nextDouble() * 1.2, 0);
                        sprite(p, new Vec3(r.nextGaussian() * 0.01, 0.03 + r.nextDouble() * 0.04, r.nextGaussian() * 0.01), null, SPARK, true,
                                0.14f, 0.04f, 14 + r.nextInt(8), r.nextBoolean() ? DEEP : ICE, 1f);
                    }
                }
            }
            default -> {}
        }
    }

    /** A blow of his landing on something at 'at' (BladeFx.landed): a small blue burst and a thud. */
    public static void landed(ClientLevel level, net.minecraft.world.entity.Entity attacker, Vec3 at, CombatAction a, int window) {
        RandomSource r = level.random;
        sprite(at, Vec3.ZERO, null, BURST, true, 0.3f, 1.3f, 4, CYAN, 0.9f);
        sprite(at, Vec3.ZERO, null, BURST, true, 0.15f, 0.6f, 3, WHITE, 0.9f);
        glints(r, at, 6, 0.3, 0.09);
        sound(level, at, SoundEvents.PLAYER_ATTACK_STRONG, 0.8f, 0.9f + 0.1f * r.nextFloat());
        sound(level, at, SoundEvents.ZOMBIE_ATTACK_WOODEN_DOOR, 0.25f, 1.6f);
    }

    /** A punch's blast at p going along f: the burst, rings inside rings of force, the white spiked edge, glints. */
    private static void punchBlast(ClientLevel level, LivingEntity e, Vec3 p, Vec3 f, float k) {
        RandomSource r = level.random;
        // speed lines shot forward out of the blow, the cold fire bursting off the fist, a lingering blue haze,
        // a ripple along the ground under it
        Vec3 side = new Vec3(-f.z, 0, f.x), up = new Vec3(0, 1, 0);
        for (int i = 0; i < 14 * k; i++) {
            Vec3 d = f.add(side.scale(r.nextGaussian() * 0.35)).add(up.scale(r.nextGaussian() * 0.3)).normalize();
            STREAKS.add(new Streak(p.add(sph(r, 0.25)), d, (float) (0.5 + r.nextDouble() * 0.6) * k, 0.6f + r.nextFloat() * 0.8f, 0.05f + r.nextFloat() * 0.05f,
                    now(0f) + r.nextFloat() * 1.5f, 5 + r.nextInt(3), r.nextFloat() < 0.35f ? WHITE : CYAN));
        }
        for (int i = 0; i < 3; i++) PhotonFx.coldFlame(p.add(f.scale(0.3 * i)), 1.5f * k);
        sprite(p.add(f.scale(0.6)), f.scale(0.03), null, ORB, true, 1.2f * k, 2.6f * k, 14, DEEP, 0.35f);
        sprite(new Vec3(p.x, e.getY() + 0.05, p.z).add(f.scale(0.5)), Vec3.ZERO, up, RING, true, 0.3f * k, 2.4f * k, 9, CYAN, 0.6f);
        sprite(p, Vec3.ZERO, null, BURST, true, 0.5f * k, 2.8f * k, 6, CYAN, 1f);
        sprite(p, Vec3.ZERO, null, BURST, true, 0.3f * k, 1.5f * k, 4, WHITE, 1f);
        Vec3 c = p.add(f.scale(0.4));
        ring(c, f, 0.4f * k, 2.4f * k, 9, 0);
        ring(c.add(f.scale(0.2)), f, 0.3f * k, 1.7f * k, 8, 1.2f);
        ring(c.subtract(f.scale(0.2)), f, 0.6f * k, 3.0f * k, 10, 2.4f);
        sprite(c, Vec3.ZERO, f, BURST, true, 1.2f * k, 3.8f * k, 7, WHITE, 0.55f);
        glints(level.random, p, (int) (14 * k), 0.6 * k, 0.1);
        sound(level, p, SoundEvents.PLAYER_ATTACK_STRONG, 1.0f, 0.8f);
        sound(level, p, SoundEvents.AMETHYST_BLOCK_BREAK, 0.9f, 0.6f);
        sound(level, p, SoundEvents.GENERIC_EXPLODE, 0.35f * k, 1.7f);
    }

    /** A blow into the ground at g: rings flat on it, a burst, earth and dust thrown up, blue drops. */
    private static void groundSmash(ClientLevel level, LivingEntity e, Vec3 g, float k) {
        RandomSource r = level.random;
        Vec3 ground = new Vec3(g.x, e.getY() + 0.05, g.z);
        sprite(ground, Vec3.ZERO, new Vec3(0, 1, 0), RING, true, 0.3f * k, 3.0f * k, 10, CYAN, 1f);
        sprite(ground.add(0, 0.02, 0), Vec3.ZERO, new Vec3(0, 1, 0), RING, true, 0.2f * k, 1.8f * k, 7, CYAN, 0.8f);
        sprite(ground.add(0, 0.35, 0), Vec3.ZERO, null, BURST, true, 0.4f * k, 2.2f * k, 5, CYAN, 1f);
        sprite(ground.add(0, 0.3, 0), Vec3.ZERO, null, BURST, true, 0.2f * k, 1.0f * k, 3, WHITE, 1f);
        BlockState under = groundAt(level, e.position());
        DustFx.burst(level, ground.add(0, 0.3, 0), new Vec3(0, 1, 0), under, (int) (16 * k));
        if (!under.isAir()) {
            BlockParticleOption bits = new BlockParticleOption(ParticleTypes.BLOCK, under);
            for (int i = 0; i < 26 * k; i++) {
                Vec3 v = sph(r, 0.25).add(0, 0.25 + r.nextDouble() * 0.35, 0);
                level.addParticle(bits, ground.x + r.nextGaussian() * 0.4, ground.y + 0.1, ground.z + r.nextGaussian() * 0.4, v.x, v.y, v.z);
            }
        }
        for (int i = 0; i < 14 * k; i++) {
            Vec3 v = sph(r, 0.1).add(0, 0.12 + r.nextDouble() * 0.16, 0);
            sprite(ground.add(sph(r, 0.4)).add(0, 0.2, 0), v, null, SPARK, true, 0.16f, 0.04f, 12 + r.nextInt(6), r.nextBoolean() ? CYAN : ICE, 1f, 0.012f);
        }
        sound(level, ground, SoundEvents.GENERIC_EXPLODE, 0.55f * k, 1.3f);
        sound(level, ground, SoundEvents.AMETHYST_BLOCK_BREAK, 0.8f, 0.7f);
    }

    private static BlockState groundAt(ClientLevel level, Vec3 feet) {
        return level.getBlockState(BlockPos.containing(feet.x, feet.y - 0.2, feet.z));
    }

    private static void glints(RandomSource r, Vec3 at, int n, double spread, double speed) {
        for (int i = 0; i < n; i++) {
            Vec3 v = sph(r, speed);
            sprite(at.add(sph(r, spread * 0.3)), v, null, SPARK, true, 0.16f, 0.03f, 10 + r.nextInt(8), r.nextBoolean() ? CYAN : ICE, 1f);
        }
    }

    private static Vec3 sph(RandomSource r, double s) {
        return new Vec3(r.nextGaussian(), r.nextGaussian(), r.nextGaussian()).normalize().scale(s * (0.4 + 0.6 * r.nextDouble()));
    }

    private static void sound(ClientLevel level, Vec3 at, SoundEvent s, float vol, float pitch) {
        level.playLocalSound(at.x, at.y, at.z, s, SoundSource.PLAYERS, vol, pitch, false);
    }

    // ================================================================== the pieces
    /** A picture (billboard when normal is null, else lying across 'normal'), growing s0 -> s1, fading. */
    private record Sprite(Vec3 pos, Vec3 vel, Vec3 normal, ResourceLocation tex, boolean add, float s0, float s1, float born, float life,
                          float[] col, float alpha, float gravity, float spin, float spinRate) {}

    /** A speed line: shot from pos along dir at 'speed' blocks a tick, 'length' long. */
    private record Streak(Vec3 pos, Vec3 dir, float speed, float length, float width, float born, float life, float[] col) {}

    /** A limb lit up: elbow -> fist (or knee -> foot), from 'from' to 'to' ticks after 'start'. */
    private record Glow(int id, boolean right, boolean leg, float start, float from, float to) {}

    private static final List<Streak> STREAKS = new ArrayList<>();
    /** entity id -> {elbow R, fist R, elbow L, fist L, knee R, foot R} where they were drawn this frame (BladeRenderer). */
    private static final Map<Integer, Vec3[]> JOINTS = new HashMap<>();

    public static void recordJoints(int id, Vec3[] pts) {
        JOINTS.put(id, pts);
    }

    /** Where a limb point was drawn this frame (index into JOINTS), or the animator's guess. */
    private static Vec3 limb(LivingEntity e, int i, float partial) {
        Vec3[] j = JOINTS.get(e.getId());
        if (j != null && j[i] != null) return j[i];
        return switch (i) {
            case 0 -> ClientFxJoints.point(e, "Hand_R", Vec3.ZERO, partial);
            case 1 -> ClientFxJoints.point(e, "Tool_R", Vec3.ZERO, partial);
            case 2 -> ClientFxJoints.point(e, "Hand_L", Vec3.ZERO, partial);
            case 3 -> ClientFxJoints.point(e, "Tool_L", Vec3.ZERO, partial);
            case 4 -> ClientFxJoints.point(e, "Leg_R", Vec3.ZERO, partial);
            default -> ClientFxJoints.point(e, "Leg_R", new Vec3(0, -0.72, 0), partial);
        };
    }
    private static final List<Glow> GLOWS = new ArrayList<>();

    private static void glow(LivingEntity e, boolean right, boolean leg, float from, float to) {
        GLOWS.removeIf(g -> g.id == e.getId() && g.right == right && g.leg == leg);
        GLOWS.add(new Glow(e.getId(), right, leg, now(0f), from, to));
    }

    /** How lit that limb is now (0..1): up in 1.5 ticks, down over 3. */
    private static float glowNow(LivingEntity e, boolean right, boolean leg) {
        return glowNow(e.getId(), right, leg, now(0f));
    }

    private static float glowNow(int id, boolean right, boolean leg, float time) {
        float best = 0f;
        for (Glow g : GLOWS) {
            if (g.id != id || g.right != right || g.leg != leg) continue;
            float age = time - g.start;
            float k = Mth.clamp((age - g.from) / 1.5f, 0f, 1f) * Mth.clamp((g.to - age) / 3f + 1f, 0f, 1f);
            if (age > g.to) k = Mth.clamp(1f - (age - g.to) / 3f, 0f, 1f);
            best = Math.max(best, k);
        }
        return best;
    }

    /** A white ink crescent round c in the plane (x, y): radius r0 -> r1, from angle a0 over sweep, 'delay' ticks late. */
    private record Crescent(Vec3 c, Vec3 x, Vec3 y, float r0, float r1, float a0, float sweep, float width, float born, float life) {}

    /** A limb's path: a joint (plus an offset in its frame) followed from 'from' to 'to' ticks after it starts. */
    private static final class Track {
        final int id;
        final String joint;
        final Vec3 local;
        final float start, from, to, width;
        final ArrayDeque<float[]> samples = new ArrayDeque<>(); // x, y, z, time

        Track(int id, String joint, Vec3 local, float start, float from, float to, float width) {
            this.id = id;
            this.joint = joint;
            this.local = local;
            this.start = start;
            this.from = from;
            this.to = to;
            this.width = width;
        }
    }

    private static final List<Sprite> SPRITES = new ArrayList<>();
    private static final List<Crescent> CRESCENTS = new ArrayList<>();
    private static final List<Track> TRACKS = new ArrayList<>();

    private static float now(float partial) {
        ClientLevel level = Minecraft.getInstance().level;
        return level == null ? 0f : (float) (level.getGameTime() % 100000L) + partial;
    }

    private static void sprite(Vec3 p, Vec3 v, Vec3 n, ResourceLocation tex, boolean add, float s0, float s1, float life, float[] col, float alpha) {
        sprite(p, v, n, tex, add, s0, s1, life, col, alpha, 0f);
    }

    private static void sprite(Vec3 p, Vec3 v, Vec3 n, ResourceLocation tex, boolean add, float s0, float s1, float life, float[] col, float alpha, float gravity) {
        SPRITES.add(new Sprite(p, v, n == null ? null : n.normalize(), tex, add, s0, s1, now(0f), life, col, alpha, gravity,
                (float) (Math.random() * Math.PI * 2), tex == RING ? 0.18f : tex == BURST ? 0.05f : tex == ORB ? -0.12f : 0f));
    }

    private static void ring(Vec3 c, Vec3 n, float r0, float r1, float life, float delay) {
        SPRITES.add(new Sprite(c, Vec3.ZERO, n.normalize(), RING, true, r0 * 2, r1 * 2, now(0f) + delay, life, CYAN, 1f, 0f,
                (float) (Math.random() * Math.PI * 2), (Math.random() < 0.5 ? -1 : 1) * 0.22f));
    }

    private static void crescent(Vec3 c, Vec3 x, Vec3 y, float r0, float r1, float a0, float sweep, float width, float life, float delay) {
        CRESCENTS.add(new Crescent(c, x.normalize(), y.normalize(), r0, r1, a0, sweep, width, now(0f) + delay, life));
    }

    private static void track(LivingEntity e, String joint, Vec3 local, float from, float to, float width) {
        TRACKS.removeIf(t -> t.id == e.getId() && t.joint.equals(joint));
        TRACKS.add(new Track(e.getId(), joint, local, now(0f), from, to, width));
    }

    // ================================================================== drawing
    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            SPRITES.clear();
            CRESCENTS.clear();
            TRACKS.clear();
            ACTIVE.clear();
            STREAKS.clear();
            GLOWS.clear();
            JOINTS.clear();
            return;
        }
        if (SPRITES.isEmpty() && CRESCENTS.isEmpty() && TRACKS.isEmpty() && STREAKS.isEmpty() && GLOWS.isEmpty()) return;
        float time = now(event.getPartialTick());
        Vec3 cam = event.getCamera().getPosition();
        PoseStack.Pose ps = event.getPoseStack().last();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        List<RenderType> used = new ArrayList<>();

        // the limbs' paths: sample where the joint is now, draw the ribbon (black edge under a cyan core)
        Iterator<Track> ti = TRACKS.iterator();
        while (ti.hasNext()) {
            Track tr = ti.next();
            float age = time - tr.start;
            if (age > tr.to + 8 || age < -1) {
                ti.remove();
                continue;
            }
            if (age >= tr.from && age <= tr.to && mc.level.getEntity(tr.id) instanceof LivingEntity le) {
                Vec3 p = tr.joint.equals("Tool_R") ? limb(le, 1, event.getPartialTick()) : tr.joint.equals("Leg_R") ? limb(le, 5, event.getPartialTick())
                        : ClientFxJoints.point(le, tr.joint, tr.local, event.getPartialTick());
                if (DEBUG && mc.level.getGameTime() % 2 == 0)
                    BGBlades.LOGGER.info("[autotest] seiran track {} age={} p={} samples={}", tr.joint, age, p, tr.samples.size());
                float[] last = tr.samples.peekLast();
                if (p != null && (last == null || p.distanceToSqr(last[0], last[1], last[2]) > 0.0025))
                    tr.samples.addLast(new float[]{(float) p.x, (float) p.y, (float) p.z, time});
            }
            while (!tr.samples.isEmpty() && time - tr.samples.peekFirst()[3] > 4.5f) tr.samples.pollFirst();
            if (tr.samples.size() < 2) continue;
            RenderType edge = RenderType.entityTranslucentEmissive(BAND), core = RenderType.eyes(BAND);
            ribbon(buffers.getBuffer(edge), ps, cam, tr, time, tr.width * 1.7f, new float[]{0.02f, 0.03f, 0.06f}, 0.85f, false);
            ribbon(buffers.getBuffer(core), ps, cam, tr, time, tr.width, CYAN, 1f, true);
            ribbon(buffers.getBuffer(core), ps, cam, tr, time, tr.width * 0.35f, WHITE, 0.9f, true);
            if (!used.contains(edge)) used.add(edge);
            if (!used.contains(core)) used.add(core);
        }

        Iterator<Streak> sti = STREAKS.iterator();
        while (sti.hasNext()) {
            Streak st = sti.next();
            float age = time - st.born;
            if (age > st.life) {
                sti.remove();
                continue;
            }
            if (age < 0) continue;
            RenderType rt = RenderType.eyes(BAND);
            float k = age / st.life;
            Vec3 head = st.pos.add(st.dir.scale(st.speed * age * (1.4f - 0.4f * k) + st.length));
            Vec3 tail = head.subtract(st.dir.scale(st.length * (1f - 0.6f * k)));
            float a = (1f - k) * (1f - k);
            segment(buffers.getBuffer(rt), ps, cam, tail, head, st.width * (1f - 0.5f * k), st.col, a, true);
            if (!used.contains(rt)) used.add(rt);
        }

        Iterator<Glow> gi = GLOWS.iterator();
        while (gi.hasNext()) {
            Glow gw = gi.next();
            if (time - gw.start > gw.to + 4) {
                gi.remove();
                continue;
            }
            float k = glowNow(gw.id, gw.right, gw.leg, time);
            if (k <= 0.01f || !(mc.level.getEntity(gw.id) instanceof LivingEntity le)) continue;
            float pt = event.getPartialTick();
            Vec3 a0 = limb(le, gw.leg ? 4 : gw.right ? 0 : 2, pt);
            Vec3 a1 = limb(le, gw.leg ? 5 : gw.right ? 1 : 3, pt);
            if (a0 == null || a1 == null) continue;
            drawGlow(buffers, used, ps, cam, a0, a1, k, time + gw.id);
        }

        Iterator<Sprite> si = SPRITES.iterator();
        while (si.hasNext()) {
            Sprite sp = si.next();
            float age = time - sp.born;
            if (age > sp.life) {
                si.remove();
                continue;
            }
            if (age < 0) continue;
            RenderType rt = sp.add ? RenderType.eyes(sp.tex) : RenderType.entityTranslucentEmissive(sp.tex);
            drawSprite(buffers.getBuffer(rt), ps, cam, sp, age);
            if (!used.contains(rt)) used.add(rt);
        }

        Iterator<Crescent> ci = CRESCENTS.iterator();
        while (ci.hasNext()) {
            Crescent cr = ci.next();
            float age = time - cr.born;
            if (age > cr.life) {
                ci.remove();
                continue;
            }
            if (age < 0) continue;
            RenderType rt = RenderType.entityTranslucentEmissive(BRUSH);
            drawCrescent(buffers.getBuffer(rt), ps, cam, cr, age);
            if (!used.contains(rt)) used.add(rt);
        }
        for (RenderType rt : used) buffers.endBatch(rt);
    }

    private static void drawSprite(VertexConsumer vc, PoseStack.Pose ps, Vec3 cam, Sprite sp, float age) {
        float k = Mth.clamp(age / sp.life, 0f, 1f);
        float grow = 1f - (1f - k) * (1f - k) * (1f - k);
        float size = sp.s0 + (sp.s1 - sp.s0) * grow;
        float fade = (float) Math.pow(1f - k, 1.3);
        Vec3 p = sp.pos.add(sp.vel.scale(age)).add(0, -sp.gravity * age * age * 0.5, 0);
        Vec3 n = sp.normal != null ? sp.normal : p.subtract(cam).normalize();
        Vec3 ax = Math.abs(n.y) < 0.95 ? n.cross(new Vec3(0, 1, 0)).normalize() : n.cross(new Vec3(1, 0, 0)).normalize();
        Vec3 ay = n.cross(ax).normalize();
        double ang = sp.spin + sp.spinRate * age;
        double c = Math.cos(ang), s = Math.sin(ang);
        Vec3 ux = ax.scale(c).add(ay.scale(s)).scale(size * 0.5), uy = ay.scale(c).subtract(ax.scale(s)).scale(size * 0.5);
        Vec3 q = p.subtract(cam);
        float a = sp.alpha * fade * (0.85f + 0.15f * (float) Math.sin(age * 3.1f + sp.spin * 5f));
        float r = sp.col[0], g = sp.col[1], b = sp.col[2];
        if (sp.add) {
            r *= a;
            g *= a;
            b *= a;
        }
        quad(vc, ps, q.subtract(ux).subtract(uy), q.add(ux).subtract(uy), q.add(ux).add(uy), q.subtract(ux).add(uy), r, g, b, a);
    }

    private static void drawCrescent(VertexConsumer vc, PoseStack.Pose ps, Vec3 cam, Crescent cr, float age) {
        float k = Mth.clamp(age / cr.life, 0f, 1f);
        float grow = 1f - (1f - k) * (1f - k);
        float rad = cr.r0 + (cr.r1 - cr.r0) * grow;
        float fade = k < 0.35f ? 1f : 1f - (k - 0.35f) / 0.65f;
        float draw = Mth.clamp(age / 2.0f, 0f, 1f); // the stroke drawn round in 2 ticks
        int seg = 40;
        Matrix4f m = ps.pose();
        Matrix3f nm = ps.normal();
        Vec3 pi = null, po = null;
        float pu = 0;
        for (int i = 0; i <= seg; i++) {
            float u = i / (float) seg;
            double th = cr.a0 + cr.sweep * u * draw;
            Vec3 radial = cr.x.scale(Math.cos(th)).add(cr.y.scale(Math.sin(th)));
            double w = cr.width * (0.6 + 0.4 * fade);
            Vec3 in = cr.c.add(radial.scale(rad - w * 0.5)).subtract(cam), out = cr.c.add(radial.scale(rad + w * 0.5)).subtract(cam);
            if (pi != null) {
                v(vc, m, nm, pi, pu, 0f, 1f, 1f, 1f, fade);
                v(vc, m, nm, po, pu, 1f, 1f, 1f, 1f, fade);
                v(vc, m, nm, out, u, 1f, 1f, 1f, 1f, fade);
                v(vc, m, nm, in, u, 0f, 1f, 1f, 1f, fade);
                v(vc, m, nm, in, u, 0f, 1f, 1f, 1f, fade);
                v(vc, m, nm, out, u, 1f, 1f, 1f, 1f, fade);
                v(vc, m, nm, po, pu, 1f, 1f, 1f, 1f, fade);
                v(vc, m, nm, pi, pu, 0f, 1f, 1f, 1f, fade);
            }
            pi = in;
            po = out;
            pu = u;
        }
    }

    private static void ribbon(VertexConsumer vc, PoseStack.Pose ps, Vec3 cam, Track tr, float time, float width, float[] col, float alpha, boolean add) {
        Matrix4f m = ps.pose();
        Matrix3f nm = ps.normal();
        float[][] raw = tr.samples.toArray(new float[0][]);
        // smoothed: 4 points between each pair of samples (Catmull-Rom), the time interpolated too
        int sub = 4;
        float[][] s = new float[(raw.length - 1) * sub + 1][];
        for (int i = 0; i < raw.length - 1; i++) {
            float[] a0 = raw[Math.max(0, i - 1)], a1 = raw[i], a2 = raw[i + 1], a3 = raw[Math.min(raw.length - 1, i + 2)];
            for (int k = 0; k < sub; k++) {
                float u = k / (float) sub, u2 = u * u, u3 = u2 * u;
                float[] q = new float[4];
                for (int c = 0; c < 4; c++)
                    q[c] = 0.5f * (2 * a1[c] + (-a0[c] + a2[c]) * u + (2 * a0[c] - 5 * a1[c] + 4 * a2[c] - a3[c]) * u2 + (-a0[c] + 3 * a1[c] - 3 * a2[c] + a3[c]) * u3);
                s[i * sub + k] = q;
            }
        }
        s[s.length - 1] = raw[raw.length - 1];
        Vec3 pi = null, po = null;
        float pa = 0, pu = 0;
        for (int i = 0; i < s.length; i++) {
            Vec3 p = new Vec3(s[i][0], s[i][1], s[i][2]);
            Vec3 nb = new Vec3(s[Math.min(s.length - 1, i + 1)][0], s[Math.min(s.length - 1, i + 1)][1], s[Math.min(s.length - 1, i + 1)][2]);
            Vec3 pb = new Vec3(s[Math.max(0, i - 1)][0], s[Math.max(0, i - 1)][1], s[Math.max(0, i - 1)][2]);
            Vec3 tan = nb.subtract(pb);
            Vec3 side = tan.cross(p.subtract(cam));
            if (side.lengthSqr() < 1e-8) continue;
            side = side.normalize();
            float k = Mth.clamp(1f - (time - s[i][3]) / 4.5f, 0f, 1f);
            float u = i / (float) Math.max(1, s.length - 1);
            float w = width * (0.3f + 0.7f * (float) Math.sin(Math.PI * Math.min(1f, u * 1.1f))) * (0.5f + 0.5f * k);
            float a = alpha * k * k;
            float r = col[0], g = col[1], b = col[2];
            if (add) {
                r *= a;
                g *= a;
                b *= a;
            }
            Vec3 in = p.subtract(side.scale(w * 0.5)).subtract(cam), out = p.add(side.scale(w * 0.5)).subtract(cam);
            if (pi != null) {
                v(vc, m, nm, pi, pu, 0f, r, g, b, pa);
                v(vc, m, nm, po, pu, 1f, r, g, b, pa);
                v(vc, m, nm, out, u, 1f, r, g, b, a);
                v(vc, m, nm, in, u, 0f, r, g, b, a);
                v(vc, m, nm, in, u, 0f, r, g, b, a);
                v(vc, m, nm, out, u, 1f, r, g, b, a);
                v(vc, m, nm, po, pu, 1f, r, g, b, pa);
                v(vc, m, nm, pi, pu, 0f, r, g, b, pa);
            }
            pi = in;
            po = out;
            pa = a;
            pu = u;
        }
    }

    /** A camera-facing band from a to b ('add': premultiplied, for the additive types). */
    private static void segment(VertexConsumer vc, PoseStack.Pose ps, Vec3 cam, Vec3 a, Vec3 b, float width, float[] col, float alpha, boolean add) {
        Vec3 d = b.subtract(a);
        Vec3 side = d.cross(a.add(b).scale(0.5).subtract(cam));
        if (side.lengthSqr() < 1e-9) return;
        side = side.normalize().scale(width * 0.5);
        float r = col[0], g = col[1], bl = col[2];
        if (add) {
            r *= alpha;
            g *= alpha;
            bl *= alpha;
        }
        Vec3 qa = a.subtract(cam), qb = b.subtract(cam);
        Matrix4f m = ps.pose();
        Matrix3f n = ps.normal();
        Vec3 p0 = qa.subtract(side), p1 = qa.add(side), p2 = qb.add(side), p3 = qb.subtract(side);
        v(vc, m, n, p0, 0f, 0f, r, g, bl, alpha);
        v(vc, m, n, p1, 0f, 1f, r, g, bl, alpha);
        v(vc, m, n, p2, 1f, 1f, r, g, bl, alpha);
        v(vc, m, n, p3, 1f, 0f, r, g, bl, alpha);
        v(vc, m, n, p3, 1f, 0f, r, g, bl, alpha);
        v(vc, m, n, p2, 1f, 1f, r, g, bl, alpha);
        v(vc, m, n, p1, 0f, 1f, r, g, bl, alpha);
        v(vc, m, n, p0, 0f, 0f, r, g, bl, alpha);
    }

    /**
     * A forearm (or shin) lit up from a0 to a1: a deep blue haze round it, a cyan body, a white-hot core, rings of
     * light running down it to the fist and turning, glints spiralling round it, a bright ball at the fist.
     */
    private static void drawGlow(MultiBufferSource.BufferSource buffers, List<RenderType> used, PoseStack.Pose ps, Vec3 cam, Vec3 a0, Vec3 a1,
                                 float k, float time) {
        float pulse = 0.85f + 0.15f * (float) Math.sin(time * 2.6f);
        Vec3 axis = a1.subtract(a0);
        double len = axis.length();
        if (len < 1e-4) return;
        Vec3 ax = axis.scale(1 / len);
        // a little past both ends: the light spills over the elbow and the knuckles
        Vec3 b0 = a0.subtract(ax.scale(0.06)), b1 = a1.add(ax.scale(0.1));
        RenderType band = RenderType.eyes(BAND);
        VertexConsumer vc = buffers.getBuffer(band);
        // wider than the arm itself (0.25 thick): the light wraps round it
        segment(vc, ps, cam, b0, b1, 1.0f * k, DEEP, 0.75f * k * pulse, true);
        segment(vc, ps, cam, b0, b1, 0.62f * k, CYAN, 1.0f * k * pulse, true);
        segment(vc, ps, cam, b0, b1, 0.36f * k, CYAN, 1.0f * k, true);
        segment(vc, ps, cam, b0, b1, 0.18f * k, WHITE, 0.95f * k, true);
        if (!used.contains(band)) used.add(band);
        // rings of light running down to the fist, turning
        Vec3 px = Math.abs(ax.y) < 0.95 ? ax.cross(new Vec3(0, 1, 0)).normalize() : ax.cross(new Vec3(1, 0, 0)).normalize();
        Vec3 py = ax.cross(px).normalize();
        RenderType ring = RenderType.eyes(RING);
        VertexConsumer rv = buffers.getBuffer(ring);
        for (int i = 0; i < 3; i++) {
            float ph = (time * 0.3f + i / 3f) % 1f;
            Vec3 c = a0.add(axis.scale(0.15 + 0.85 * ph)).subtract(cam);
            float size = (0.42f - 0.16f * ph) * k;
            double ang = time * 0.5 + i * 2.1;
            Vec3 ux = px.scale(Math.cos(ang)).add(py.scale(Math.sin(ang))).scale(size * 0.5), uy = py.scale(Math.cos(ang)).subtract(px.scale(Math.sin(ang))).scale(size * 0.5);
            float a = k * (float) Math.sin(Math.PI * ph);
            quad(rv, ps, c.subtract(ux).subtract(uy), c.add(ux).subtract(uy), c.add(ux).add(uy), c.subtract(ux).add(uy), CYAN[0] * a, CYAN[1] * a, CYAN[2] * a, a);
        }
        if (!used.contains(ring)) used.add(ring);
        // glints spiralling round it, and the ball of light at the fist
        RenderType sp = RenderType.eyes(SPARK);
        VertexConsumer sv = buffers.getBuffer(sp);
        for (int i = 0; i < 6; i++) {
            float u = (time * 0.22f + i / 6f) % 1f;
            double ang = time * 1.1 + i * Math.PI / 3;
            Vec3 c = a0.add(axis.scale(u)).add(px.scale(Math.cos(ang) * 0.17)).add(py.scale(Math.sin(ang) * 0.17));
            billboard(sv, ps, cam, c, 0.16f * k, WHITE, k * (float) Math.sin(Math.PI * u));
        }
        if (!used.contains(sp)) used.add(sp);
        RenderType orb = RenderType.eyes(ORB);
        billboard(buffers.getBuffer(orb), ps, cam, a1.add(ax.scale(0.08)), 0.95f * k * pulse, CYAN, 1f * k);
        if (!used.contains(orb)) used.add(orb);
    }

    private static void billboard(VertexConsumer vc, PoseStack.Pose ps, Vec3 cam, Vec3 p, float size, float[] col, float a) {
        Vec3 n = p.subtract(cam).normalize();
        Vec3 ax = Math.abs(n.y) < 0.95 ? n.cross(new Vec3(0, 1, 0)).normalize() : n.cross(new Vec3(1, 0, 0)).normalize();
        Vec3 ay = n.cross(ax).normalize();
        Vec3 ux = ax.scale(size * 0.5), uy = ay.scale(size * 0.5), q = p.subtract(cam);
        quad(vc, ps, q.subtract(ux).subtract(uy), q.add(ux).subtract(uy), q.add(ux).add(uy), q.subtract(ux).add(uy), col[0] * a, col[1] * a, col[2] * a, a);
    }

    private static void quad(VertexConsumer vc, PoseStack.Pose ps, Vec3 p0, Vec3 p1, Vec3 p2, Vec3 p3, float r, float g, float b, float a) {
        Matrix4f m = ps.pose();
        Matrix3f n = ps.normal();
        v(vc, m, n, p0, 0f, 0f, r, g, b, a);
        v(vc, m, n, p1, 1f, 0f, r, g, b, a);
        v(vc, m, n, p2, 1f, 1f, r, g, b, a);
        v(vc, m, n, p3, 0f, 1f, r, g, b, a);
        v(vc, m, n, p3, 0f, 1f, r, g, b, a);
        v(vc, m, n, p2, 1f, 1f, r, g, b, a);
        v(vc, m, n, p1, 1f, 0f, r, g, b, a);
        v(vc, m, n, p0, 0f, 0f, r, g, b, a);
    }

    private static void v(VertexConsumer vc, Matrix4f m, Matrix3f n, Vec3 p, float u, float vv, float r, float g, float b, float a) {
        vc.vertex(m, (float) p.x, (float) p.y, (float) p.z).color(Mth.clamp(r, 0f, 1f), Mth.clamp(g, 0f, 1f), Mth.clamp(b, 0f, 1f), Mth.clamp(a, 0f, 1f))
                .uv(u, vv).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_BRIGHT).normal(n, 0f, 1f, 0f).endVertex();
    }

    public static void clear() {
        STREAKS.clear();
        GLOWS.clear();
        SPRITES.clear();
        CRESCENTS.clear();
        TRACKS.clear();
        ACTIVE.clear();
    }
}
