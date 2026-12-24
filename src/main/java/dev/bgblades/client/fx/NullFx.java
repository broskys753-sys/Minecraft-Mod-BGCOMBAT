package dev.bgblades.client.fx;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.bgblades.BGBlades;
import dev.bgblades.client.animation.AnimationSystem;
import dev.bgblades.combat.CombatAction;
import dev.bgblades.combat.SeiranM1;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 0.84: everything Null shows, none of it Seiran's: the pale blue light crackling round his fists while he transforms, the
 * shock waves that open (big) and close (small) his dashes, the white strokes and the dust of his M1s, and the turning kick
 * of the user's video: a brushed sweep along the leg, a star of white ink where it lands, torn white splinters flying out,
 * crumbs of black and white, and the crash of whoever it threw away. Textures: tools/nullgen.py.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, value = Dist.CLIENT)
public final class NullFx {
    static final ResourceLocation GLOW = tex("null_glow"), RING = tex("null_ring"), STREAK = tex("null_streak"), SWEEP = tex("null_sweep"),
            STAR = tex("null_star"), SHARD = tex("null_shard"), PUFF = tex("null_puff"), BIT = tex("null_bit");
    static final float[] WHITE = {1f, 1f, 1f}, PALE = {0.80f, 0.93f, 1f}, SKY = {0.35f, 0.75f, 1f}, BLACK = {0.03f, 0.03f, 0.04f}, DUST = {0.95f, 0.93f, 0.88f};
    private static final Vec3 UP = new Vec3(0, 1, 0);

    private static ResourceLocation tex(String n) {
        return new ResourceLocation(BGBlades.MOD_ID, "textures/entity/" + n + ".png");
    }

    /** One picture: turned to the camera, or lying across 'normal', or stretched along 'dir' (length, width). */
    static final class Piece {
        Vec3 pos, vel = Vec3.ZERO, normal, dir;
        ResourceLocation tex;
        boolean light;
        float s0, s1, wide = 1f, spin, turn, born, life, alpha = 1f, fall, hold = 0.35f;
        float[] col = WHITE;
    }

    /** A brush stroke round a centre, from angle a0 through 'sweep' in the plane (x, y), its width along 'across'. */
    private record Sweep(Vec3 c, Vec3 x, Vec3 y, Vec3 across, float r0, float r1, float a0, float sweep, float width, float born, float draw, float life, float alpha) {}

    private static final List<Piece> PIECES = new ArrayList<>();
    private static final List<Sweep> SWEEPS = new ArrayList<>();
    /** Who is transforming: entity id -> age (ticks). */
    private static final Map<Integer, Integer> AURAS = new HashMap<>();
    /** Whose fist is on its way at the end of a forward dash: entity id -> ticks since it started (0.90). */
    private static final Map<Integer, Integer> FISTS = new HashMap<>();
    /** The tick at which that fist is all the way out. */
    private static final int FIST_OUT = 5;
    /** Thrown away by the kick: entity id -> ticks since. */
    private static final Map<Integer, Integer> THROWN = new HashMap<>();

    private NullFx() {}

    /** Time as these effects live it: slower while the slow motion of his second ability lasts (0.88). */
    static float now() {
        return real() - behind;
    }

    static float real() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? 0 : mc.level.getGameTime() % 100000L;
    }

    private static float behind, pace = 1f;

    /** Once a tick: how fast time goes now (1 = as always). */
    static void pace(float p) {
        pace = p;
        behind = (behind + 1 - p) % 100000f;
    }

    static float paced(float partial) {
        return now() + partial * pace;
    }

    // ================================================================== the pieces
    static Piece add(Vec3 at, ResourceLocation tex, float s0, float s1, float after, float life, float alpha, float[] col) {
        Piece p = new Piece();
        p.pos = at;
        p.tex = tex;
        p.s0 = s0;
        p.s1 = s1;
        p.born = now() + after;
        p.life = life;
        p.alpha = alpha;
        p.col = col;
        p.spin = (float) (Math.random() * Math.PI * 2);
        if (PIECES.size() < 900) PIECES.add(p);
        return p;
    }

    static void ring(Vec3 at, Vec3 normal, float s0, float s1, float after, float life, float alpha, float[] col) {
        add(at, RING, s0, s1, after, life, alpha, col).normal = normal.normalize();
    }

    /** A splinter / stroke of white from 'at' along 'dir', len blocks long. */
    static Piece dart(Vec3 at, Vec3 dir, ResourceLocation tex, float len0, float len1, float wide, float after, float life, float alpha) {
        Piece p = add(at, tex, len0, len1, after, life, alpha, WHITE);
        p.dir = dir.normalize();
        p.wide = wide;
        return p;
    }

    static void puff(RandomSource r, Vec3 at, Vec3 vel, float size, float life, float alpha) {
        Piece p = add(at, PUFF, size * 0.5f, size * 1.5f, r.nextFloat(), life, alpha, DUST);
        p.vel = vel;
        p.turn = (float) (r.nextGaussian() * 0.03);
        p.hold = 0.15f;
    }

    static void crumbs(RandomSource r, Vec3 at, Vec3 way, int n, double speed, float size) {
        for (int i = 0; i < n; i++) {
            Piece p = add(at.add(sph(r, 0.25)), BIT, size * (0.4f + r.nextFloat()), size * 0.3f, r.nextFloat(), 10 + r.nextInt(14), 1f, r.nextFloat() < 0.4f ? BLACK : WHITE);
            p.vel = way.scale(speed * (0.4 + r.nextDouble())).add(sph(r, speed * 0.7));
            p.fall = 0.012f + 0.012f * r.nextFloat();
            p.turn = (float) (r.nextGaussian() * 0.5);
            p.hold = 0.6f;
        }
    }

    static Vec3 sph(RandomSource r, double s) {
        return new Vec3(r.nextGaussian() * s * 0.5, r.nextGaussian() * s * 0.5, r.nextGaussian() * s * 0.5);
    }

    static void sound(ClientLevel level, Vec3 p, SoundEvent s, float vol, float pitch) {
        level.playLocalSound(p.x, p.y, p.z, s, SoundSource.PLAYERS, vol, pitch, false);
    }

    private static Vec3 right(Vec3 f) {
        return new Vec3(-f.z, 0, f.x);
    }

    /** How big things are drawn round him: smaller when they are right before the eyes of whoever plays him. */
    static float near(Entity a) {
        Minecraft mc = Minecraft.getInstance();
        return a == mc.player && mc.getCameraEntity() == a && mc.options.getCameraType().isFirstPerson() ? 0.55f : 1f;
    }

    // ================================================================== what starts them
    /** One of his own actions begins (AnimationSystem.playAction). */
    public static void onAction(LivingEntity e, CombatAction a) {
        if (!(e.level() instanceof ClientLevel level)) return;
        if (a == CombatAction.NULL_TRANSFORM) {
            AURAS.put(e.getId(), 0);
            sound(level, e.position(), SoundEvents.RESPAWN_ANCHOR_CHARGE, 0.35f, 1.8f);
        } else if (a == CombatAction.NULL_DASH_PUNCH) {
            FISTS.put(e.getId(), 0);
        } else if (a.isNullM1()) {
            SrM1Fx.start(level, e, a); // (walks him up to the target; the effects come back to m1())
        }
    }

    /** Somebody is on their way through the air: dust behind them, the crash where they land. */
    static void thrown(int id) {
        THROWN.put(id, 0);
    }

    /** The wave of a dash: a ring of air standing across his way, another along the ground, the air bent, dust blown back. */
    private static void wave(ClientLevel level, LivingEntity e, Vec3 d, float k) {
        RandomSource r = level.random;
        Vec3 feet = e.position(), c = feet.add(0, e.getBbHeight() * 0.5, 0);
        float s = k * near(e);
        ring(c, d, 0.5f * s, 4.6f * s, 0, 7 + 4 * k, 0.95f, WHITE);
        ring(c.subtract(d.scale(0.25 * k)), d, 0.4f * s, 3.2f * s, 1f, 7 + 3 * k, 0.7f, PALE);
        ring(feet.add(0, 0.08, 0), UP, 0.8f * k, 6.4f * k, 0, 8 + 4 * k, 0.9f, WHITE);
        Distortion.add(c, d, 0.8f * s, 5.4f * s, real(), 8 + 4 * k, 1f);
        if (k > 0.7f) {
            ring(feet.add(0, 0.12, 0), UP, 0.6f * k, 4.2f * k, 1.5f, 11, 0.6f, PALE);
            Distortion.add(feet.add(0, 0.3, 0), UP, 1f, 6.5f * k, real(), 11, 0.8f);
        }
        int n = Math.round(20 * k);
        for (int i = 0; i < n; i++) {
            double g = (i + r.nextDouble()) * Math.PI * 2 / n;
            Vec3 o = new Vec3(Math.cos(g), 0, Math.sin(g));
            puff(r, feet.add(o.scale(0.5 * k)).add(0, 0.12, 0), o.scale(0.17 * k).add(0, 0.012, 0), 0.7f * k, 9 + r.nextInt(5), 0.5f);
        }
        stones(level, feet, 14 * k, 0.22 * k);
    }

    static void stones(ClientLevel level, Vec3 feet, double n, double speed) {
        BlockState under = SeiranFx.groundAt(level, feet);
        if (under.isAir()) return;
        BlockParticleOption bits = new BlockParticleOption(ParticleTypes.BLOCK, under);
        RandomSource r = level.random;
        for (int i = 0; i < n; i++) {
            double g = r.nextDouble() * Math.PI * 2;
            level.addParticle(bits, feet.x + Math.cos(g) * 0.5, feet.y + 0.1, feet.z + Math.sin(g) * 0.5, Math.cos(g) * speed, 0.15 + r.nextDouble() * speed, Math.sin(g) * speed);
        }
    }

    /** The small wave that closes his forward dash, at the end of the fist (0.90). */
    private static void fistWave(ClientLevel level, LivingEntity e) {
        Vec3 f = SeiranFx.fwd(e), p = SeiranFx.limb(e, 1, 1f);
        p = p == null ? e.position().add(f.scale(0.9)).add(0, 1.35, 0) : p.add(f.scale(0.15));
        float s = near(e);
        ring(p, f, 0.2f * s, 2.0f * s, 0, 8, 0.95f, WHITE);
        ring(p.subtract(f.scale(0.12)), f, 0.15f * s, 1.35f * s, 1f, 8, 0.7f, PALE);
        Distortion.add(p, f, 0.35f * s, 2.0f * s, real(), 7, 0.25f); // (light: seen from behind, his head is in it)
        RandomSource r = level.random;
        Vec3 side = right(f);
        for (int i = 0; i < 7; i++) {
            double g = (i + r.nextDouble()) * Math.PI * 2 / 7;
            Vec3 o = side.scale(Math.cos(g)).add(UP.scale(Math.sin(g)));
            Vec3 out = o.add(f.scale(0.8));
            dart(p.add(o.scale(0.25 * s)), out, STREAK, 0.2f * s, 0.7f * s, 0.07f, 0.3f, 5, 0.8f).vel = out.scale(0.07);
        }
    }

    /** He dashes: a big wave where he leaves from, nothing behind him (0.90: the small one only at the end of the forward dash, on the fist: fistWave). */
    static void dash(ClientLevel level, Entity e, Vec3 d) {
        if (!(e instanceof LivingEntity le)) return;
        wave(level, le, d, 1f);
        sound(level, e.position(), SoundEvents.GENERIC_EXPLODE, 0.35f, 1.7f);
        EffectsManager.shakeOnly(e.position(), 0.35f, 5);
    }

    /** A blow of his landed (HitMsg). */
    static void landed(ClientLevel level, Entity attacker, Entity target, Vec3 at, CombatAction a) {
        SrM1Fx.landed(attacker, target, a);
        if (a == CombatAction.NULL_DASH_PUNCH) {
            Vec3 f = attacker instanceof LivingEntity le ? SeiranFx.fwd(le) : at.subtract(attacker.position()).multiply(1, 0, 1).normalize();
            punch(level, attacker, at.subtract(f.scale(0.3)), f, 1.2f);
        }
        if (a == CombatAction.NULL_M1_4 && target != null) THROWN.put(target.getId(), 0);
        if (a == CombatAction.NULL_M1_4_AIR && target != null) THROWN.put(target.getId(), 3); // (on the ground at once)
    }

    /** A fist on a body: a small star, a ring of air along the blow, a few splinters, crumbs. */
    static void punch(ClientLevel level, Entity a, Vec3 p, Vec3 way, float k0) {
        RandomSource r = level.random;
        float k = k0 * near(a);
        add(p, STAR, 0.7f * k, 1.35f * k, 0, 3.5f, 1f, WHITE);
        add(p, GLOW, 1.6f * k, 2.4f * k, 0, 4, 0.55f, PALE).light = true;
        ring(p, way, 0.3f * k, 1.9f * k, 0.3f, 6, 0.8f, WHITE);
        Distortion.add(p, way, 0.4f * k, 2.2f * k, real(), 6, 0.7f);
        Vec3 side = Math.abs(way.y) > 0.8 ? new Vec3(1, 0, 0) : way.cross(UP).normalize(), over = side.cross(way);
        for (int i = 0; i < 6; i++) {
            double g = (i + r.nextDouble() * 0.8) * Math.PI / 3;
            Vec3 o = side.scale(Math.cos(g)).add(over.scale(Math.sin(g))).add(way.scale(0.35));
            Piece s = dart(p.add(o.scale(0.35 * k)), o, SHARD, 0.35f * k, (0.6f + 0.4f * r.nextFloat()) * k, 0.38f, 0.4f, 4, 0.95f);
            s.vel = o.scale(0.10 * k);
        }
        crumbs(r, p, way, 10, 0.16, 0.05f);
        EffectsManager.shakeOnly(p, 0.35f * k0, 4);
        sound(level, p, SoundEvents.PLAYER_ATTACK_STRONG, 0.9f, 0.85f + 0.1f * r.nextFloat());
        sound(level, p, SoundEvents.PLAYER_ATTACK_CRIT, 0.45f, 0.75f);
    }

    // ================================================================== the M1s (SrM1Fx: tick by tick)
    /** f = towards the target, d = how far it is, v = it (null: nobody there, the blow meets air). */
    static void m1(ClientLevel level, LivingEntity a, LivingEntity v, Vec3 f, double d, CombatAction action, int t) {
        Vec3 o = a.position(), rt = right(f);
        float k = near(a);
        switch (action) {
            case NULL_M1_1, NULL_M1_2 -> {
                boolean first = action == CombatAction.NULL_M1_1;
                double s = first ? 1 : -1; // (his side: right, left)
                if (t == 1) sound(level, o, SoundEvents.PLAYER_ATTACK_SWEEP, 0.55f, first ? 1.25f : 1.4f);
                if (t == 2) {
                    // the fist's way round, from outside to in
                    Vec3 x = rt.scale(s);
                    sweep(o.add(0, 1.36, 0), x, f, UP, 0.95f * k, 1.12f * k, -0.35f, 2.1f, 0.34f, 0, 1.6f, 5, 0.85f);
                    sweep(o.add(0, 1.30, 0), x, f, UP, 0.80f * k, 0.90f * k, -0.10f, 1.8f, 0.16f, 0.3f, 1.6f, 4, 0.6f);
                }
                if (t == 3 && v != null) punch(level, a, o.add(f.scale(d - 0.28)).add(rt.scale(0.12 * s)).add(0, 1.45, 0), f.scale(0.35).add(rt.scale(-s)).normalize(), 0.9f);
            }
            case NULL_M1_3 -> {
                if (t == 2) sound(level, o, SoundEvents.PLAYER_ATTACK_SWEEP, 0.6f, 1.05f);
                if (t == 3) {
                    // from the hip up in front of him
                    Vec3 c = o.add(rt.scale(0.15)).add(0, 1.25, 0);
                    sweep(c, UP.scale(-1), f, rt, 0.85f * k, 1.0f * k, 0.15f, 2.5f, 0.36f, 0, 1.6f, 5, 0.9f);
                }
                if (t == 4) {
                    if (v != null) {
                        Vec3 p = o.add(f.scale(d - 0.25)).add(0, 1.55, 0);
                        punch(level, a, p, UP, 1.05f);
                        for (int i = 0; i < 5; i++) {
                            Vec3 up = UP.add(sph(level.random, 0.35));
                            dart(p.add(sph(level.random, 0.4)), up, STREAK, 0.5f * k, 1.6f * k, 0.10f, 0.3f * i, 5, 0.8f).vel = up.scale(0.12);
                        }
                    }
                    stones(level, o, 8, 0.12);
                    ring(o.add(0, 0.06, 0), UP, 0.4f, 2.2f, 0, 7, 0.6f, WHITE);
                }
            }
            case NULL_M1_4_AIR -> heel(level, a, v, o, f, rt, d, t, k);
            default -> kick(level, a, v, o, f, rt, d, t, k);
        }
    }

    /** 0.87: the turn in the air and the heel (8): the leg's way over his head in white, the blow driven down. */
    private static void heel(ClientLevel level, LivingEntity a, LivingEntity v, Vec3 o, Vec3 f, Vec3 rt, double d, int t, float k) {
        RandomSource r = level.random;
        Vec3 hip = o.add(0, 0.85, 0);
        if (t == 1) {
            sound(level, o, SoundEvents.PLAYER_ATTACK_SWEEP, 0.6f, 1.2f);
            ring(o.add(0, 0.05, 0), UP, 0.3f, 2.4f, 0, 7, 0.65f, WHITE);
            for (int i = 0; i < 6; i++) puff(r, o.add(sph(r, 0.4)), sph(r, 0.10).add(0, -0.03, 0), 0.5f, 9, 0.4f);
        }
        // the turn itself: thin strokes round him, forwards
        if (t == 3) sweep(hip, UP, f, rt, 0.85f * k, 1.0f * k, -0.4f, 3.6f, 0.22f, 0, 2.2f, 5, 0.6f);
        if (t == 6) {
            sound(level, o, SoundEvents.PLAYER_ATTACK_SWEEP, 1.0f, 0.7f);
            // the leg: from behind his head, over it, down in front
            sweep(hip, UP, f, rt, 1.30f * k, 1.55f * k, -1.1f, 3.0f, 0.75f, 0, 1.7f, 8, 1f);
            sweep(hip.add(rt.scale(0.25)), UP, f, rt, 1.05f * k, 1.95f * k, -0.7f, 2.7f, 0.45f, 0.3f, 1.7f, 7, 0.75f);
            Distortion.add(hip.add(f.scale(0.6)), rt, 0.8f, 3.4f, real(), 7, 0.6f);
        }
        if (t != SeiranM1.HEEL || v == null) return;
        Vec3 p = o.add(f.scale(d - 0.15)).add(0, 0.75, 0), down = UP.scale(-1);
        add(p, STAR, 1.6f * k, 2.6f * k, 0, 5f, 1f, WHITE);
        add(p, GLOW, 2.4f * k, 3.4f * k, 0, 4, 0.45f, WHITE).light = true;
        ring(p, UP, 0.5f * k, 3.4f * k, 0, 7, 0.9f, WHITE);
        Distortion.add(p, UP, 0.6f, 4.0f, real(), 8, 0.9f);
        for (int i = 0; i < 9; i++) dart(p.add(sph(r, 0.8)), down, STREAK, 0.7f, 1.9f, 0.07f, 0.2f * i, 5, 0.8f).vel = down.scale(0.22);
        crumbs(r, p, down, 20, 0.20, 0.06f);
        EffectsManager.shakeOnly(p, 0.9f, 7);
        sound(level, p, SoundEvents.PLAYER_ATTACK_STRONG, 1.1f, 0.6f);
        sound(level, p, SoundEvents.PLAYER_ATTACK_CRIT, 0.9f, 0.6f);
        sound(level, p, SoundEvents.GENERIC_EXPLODE, 0.45f, 1.25f);
    }

    /** The kick of the video: tick = (frame - 1.5) / 1.5. */
    private static void kick(ClientLevel level, LivingEntity a, LivingEntity v, Vec3 o, Vec3 f, Vec3 rt, double d, int t, float k) {
        RandomSource r = level.random;
        Vec3 left = rt.scale(-1), hip = o.add(0, 0.98, 0);
        if (t == 1) {
            // he turns on the spot: dust off the foot
            sound(level, o, SoundEvents.PLAYER_ATTACK_SWEEP, 0.5f, 0.9f);
            for (int i = 0; i < 6; i++) puff(r, o.add(sph(r, 0.4)).add(0, 0.1, 0), sph(r, 0.10).add(0, 0.01, 0), 0.5f, 10, 0.4f);
            crumbs(r, o.add(0, 0.2, 0), UP, 8, 0.10, 0.045f);
        }
        if (t == 5) stones(level, o, 6, 0.10);
        if (t == 6) {
            // frames 10-17: the brushed sweeps of the leg, from behind his left round to the front, and over him
            sound(level, o, SoundEvents.PLAYER_ATTACK_SWEEP, 1.0f, 0.65f);
            sweep(hip, left, f, UP, 1.25f * k, 1.7f * k, -0.75f, 3.5f, 0.80f, -0.4f, 1.6f, 8, 1f);
            sweep(hip.add(0, 0.42, 0), left.add(UP.scale(-0.12)), f, UP, 1.6f * k, 2.5f * k, -0.95f, 3.7f, 0.70f, -0.2f, 1.8f, 9, 1f);
            sweep(hip.add(0, -0.42, 0), left, f, UP, 1.4f * k, 2.1f * k, -0.80f, 2.9f, 0.42f, 0.2f, 1.8f, 7, 0.75f);
            Distortion.add(hip.add(f.scale(0.5)), UP, 1.2f, 4.0f, real(), 8, 0.6f);
        }
        if (v == null) return;
        Vec3 p = o.add(f.scale(d - 0.30)).add(0, 1.0, 0);
        if (t == 7) {
            // frame 12: the star of white ink, grey at its edges
            add(p, STAR, 1.8f * k, 2.8f * k, 0, 5f, 1f, WHITE);
            add(p, STAR, 1.0f * k, 3.0f * k, 0.6f, 4f, 0.55f, new float[]{0.62f, 0.64f, 0.68f});
            add(p, GLOW, 2.6f * k, 3.6f * k, 0, 4, 0.45f, WHITE).light = true;
            Distortion.add(p, f, 0.8f, 5.0f, real(), 10, 1f);
            crumbs(r, p, f.scale(0.2).add(0, 0.4, 0), 34, 0.20, 0.06f);
            EffectsManager.shakeOnly(p, 0.95f, 8);
            sound(level, p, SoundEvents.PLAYER_ATTACK_STRONG, 1.1f, 0.6f);
            sound(level, p, SoundEvents.PLAYER_ATTACK_CRIT, 0.9f, 0.6f);
            sound(level, p, SoundEvents.GENERIC_EXPLODE, 0.45f, 1.35f);
        }
        if (t == 8) {
            // frames 14-16: torn splinters of white flung out all round, across his way
            for (int i = 0; i < 13; i++) {
                double g = (i + r.nextDouble() * 0.7) * Math.PI * 2 / 13;
                Vec3 out = rt.scale(Math.cos(g)).add(0, Math.sin(g) * 0.8, 0).add(f.scale(r.nextGaussian() * 0.25)).normalize();
                float len = (0.9f + 1.0f * r.nextFloat()) * k;
                Piece s = dart(p.add(out.scale((0.7 + 0.5 * r.nextDouble()) * k)), out, SHARD, len * 0.7f, len * 1.35f, 0.42f, 0.25f * r.nextFloat() * 4, 5 + r.nextInt(3), 1f);
                s.vel = out.scale(0.26 * k);
            }
            ring(p, f, 0.8f * k, 4.4f * k, 0, 8, 0.75f, WHITE);
            ring(o.add(f.scale(0.6)).add(0, 0.07, 0), UP, 0.8f, 4.6f, 0, 9, 0.7f, WHITE);
        }
        if (t == 9 || t == 11) {
            // the flakes that hang about for long, the grey dust behind
            for (int i = 0; i < 9; i++) {
                Piece s = dart(p.add(sph(r, 2.0)), sph(r, 1).add(0.01, 0, 0), BIT, 0.10f, 0.05f, 0.5f, r.nextFloat() * 2, 16 + r.nextInt(12), 0.95f);
                s.vel = sph(r, 0.12).add(f.scale(0.03));
                s.fall = 0.002f;
                s.hold = 0.7f;
            }
            for (int i = 0; i < 6; i++) puff(r, p.add(sph(r, 1.6)), sph(r, 0.06).add(0, 0.02, 0), 1.0f, 14, 0.35f);
        }
        if (t == SeiranM1.FLING) {
            // the leg goes through: off it flies
            sound(level, p, SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1.0f, 0.7f);
            ring(p.add(f.scale(0.4)), f, 0.5f * k, 3.0f * k, 0, 8, 0.9f, WHITE);
            for (int i = 0; i < 7; i++) dart(p.add(sph(r, 0.7)), f.add(0, 0.15, 0), STREAK, 0.8f, 2.6f, 0.07f, 0.2f * i, 6, 0.75f).vel = f.scale(0.25);
        }
    }

    static void sweep(Vec3 c, Vec3 x, Vec3 y, Vec3 across, float r0, float r1, float a0, float sweep, float width, float after, float draw, float life, float alpha) {
        if (SWEEPS.size() < 40) SWEEPS.add(new Sweep(c, x.normalize(), y.normalize(), across.normalize(), r0, r1, a0, sweep, width, now() + after, draw, life, alpha));
    }

    /** Whoever the kick threw away hits the ground. */
    static void crash(ClientLevel level, LivingEntity v) {
        RandomSource r = level.random;
        Vec3 c = v.position();
        ring(c.add(0, 0.07, 0), UP, 0.8f, 5.0f, 0, 10, 0.95f, WHITE);
        ring(c.add(0, 0.12, 0), UP, 0.5f, 3.2f, 1.5f, 9, 0.6f, PALE);
        Distortion.add(c.add(0, 0.3, 0), UP, 0.8f, 5.0f, real(), 10, 0.8f);
        for (int i = 0; i < 20; i++) {
            double g = (i + r.nextDouble()) * Math.PI / 10;
            Vec3 o = new Vec3(Math.cos(g), 0, Math.sin(g));
            puff(r, c.add(o.scale(0.5)).add(0, 0.15, 0), o.scale(0.12 + 0.06 * r.nextDouble()).add(0, 0.025, 0), 1.0f, 13 + r.nextInt(6), 0.6f);
        }
        crumbs(r, c.add(0, 0.3, 0), UP, 16, 0.18, 0.06f);
        stones(level, c, 26, 0.24);
        EffectsManager.groundFractureDark(level, c, 2.2, false); // (without Epic Fight's cloud: it would hide him)
        EffectsManager.shakeOnly(c, 0.8f, 8);
        sound(level, c, dev.bgblades.registry.ModSounds.LAND_HEAVY.get(), 1.0f, 0.8f);
    }

    // ================================================================== tick
    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || mc.isPaused()) return;
        ClientLevel level = mc.level;
        if (level == null) {
            clear();
            return;
        }
        for (Iterator<Map.Entry<Integer, Integer>> it = AURAS.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<Integer, Integer> en = it.next();
            int t = en.getValue() + 1;
            en.setValue(t);
            if (!(level.getEntity(en.getKey()) instanceof LivingEntity e) || !e.isAlive() || t > 31 || t > 1 && AnimationSystem.current(e) != CombatAction.NULL_TRANSFORM) {
                it.remove();
                continue;
            }
            float g = aura(t);
            if (t == STAMP) {
                // the foot comes down behind him (0.90)
                Vec3 p = SeiranFx.limb(e, 5, 1f);
                p = p == null ? e.position().subtract(SeiranFx.fwd(e).scale(0.4)) : new Vec3(p.x, e.getY(), p.z);
                sound(level, p, dev.bgblades.registry.ModSounds.LAND_HEAVY.get(), 0.45f, 1.35f);
                stones(level, p, 12, 0.14);
                for (int i = 0; i < 8; i++) {
                    double a = i * Math.PI / 4 + level.random.nextDouble() * 0.6;
                    Vec3 o = new Vec3(Math.cos(a), 0, Math.sin(a));
                    puff(level.random, p.add(o.scale(0.2)).add(0, 0.08, 0), o.scale(0.09).add(0, 0.01, 0), 0.4f, 8 + level.random.nextInt(4), 0.45f);
                }
                EffectsManager.shakeOnly(p, 0.25f, 4);
            }
            if (t == 8) sound(level, e.position(), SoundEvents.PLAYER_ATTACK_SWEEP, 0.4f, 1.2f); // (the arm torn back)
            if (t == 11) {
                // he is in it: the light flares, a breath of air along the ground
                sound(level, e.position(), SoundEvents.AMETHYST_BLOCK_RESONATE, 0.8f, 1.5f);
                sound(level, e.position(), SoundEvents.FIRECHARGE_USE, 0.25f, 1.7f);
                ring(e.position().add(0, 0.06, 0), UP, 0.8f, 3.6f, 0, 9, 0.55f, PALE);
            }
            RandomSource r = level.random;
            for (int h : new int[]{1, 3}) {
                Vec3 p = SeiranFx.limb(e, h, 1f);
                if (p == null || g < 0.4f) continue;
                // flames coming loose from it, rising
                {
                    Vec3 d = sph(r, 1).normalize();
                    NullFlame.lick(p.add(d.scale(0.16)).add(0, 0.12, 0), d.scale(0.018).add(0, 0.045 + 0.03 * r.nextDouble(), 0), (0.15f + 0.13f * r.nextFloat()) * g, r.nextFloat(), 5 + r.nextInt(4));
                }
                if (t % 3 == 0) {
                    Piece s = add(p.add(sph(r, 0.4)), BIT, 0.05f, 0.02f, 0, 9, 0.9f, SKY);
                    s.vel = sph(r, 0.05).add(0, 0.05, 0);
                }
            }
        }
        for (Iterator<Map.Entry<Integer, Integer>> it = FISTS.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<Integer, Integer> en = it.next();
            int t = en.getValue() + 1;
            en.setValue(t);
            if (!(level.getEntity(en.getKey()) instanceof LivingEntity e) || !e.isAlive() || t > 1 && AnimationSystem.current(e) != CombatAction.NULL_DASH_PUNCH) {
                it.remove();
            } else if (t >= FIST_OUT) {
                it.remove();
                fistWave(level, e);
            }
        }
        for (Iterator<Map.Entry<Integer, Integer>> it = THROWN.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<Integer, Integer> en = it.next();
            int t = en.getValue() + 1;
            en.setValue(t);
            if (t > 80 || !(level.getEntity(en.getKey()) instanceof LivingEntity v)) {
                it.remove();
                continue;
            }
            Vec3 mv = v.position().subtract(v.xo, v.yo, v.zo);
            if (t > 1 && mv.horizontalDistanceSqr() > 0.01 && mv.lengthSqr() > 0.01) {
                puff(level.random, v.position().add(0, 0.7, 0), mv.scale(-0.05), 0.8f, 10, 0.4f);
                if (t % 2 == 0) dart(v.position().add(sph(level.random, 0.6)).add(0, 0.8, 0), mv, STREAK, 0.6f, 1.6f, 0.07f, 0, 5, 0.6f);
            }
            // (a mob's onGround does not reach the client while the server moves it by hand)
            boolean down = v.onGround() || Math.abs(mv.y) < 0.03 && !level.noCollision(v, v.getBoundingBox().move(0, -0.12, 0));
            if (t > 4 && down) {
                it.remove();
                if (v.isAlive()) crash(level, v);
            }
        }
    }

    /** The tick at which the foot hits the ground as he is chosen. */
    private static final int STAMP = 7;

    /** How strong the light round his fists is at this tick of the transformation: up with phase one, down with phase three. */
    private static float aura(float t) {
        return Mth.clamp((t - 1.5f) / 5f, 0f, 1f) * Mth.clamp((30f - t) / 7f, 0f, 1f);
    }

    public static void clear() {
        PIECES.clear();
        SWEEPS.clear();
        AURAS.clear();
        NullFlame.clear();
        FISTS.clear();
        THROWN.clear();
    }

    /** For the test run's log. */
    public static String debug() {
        return "pieces=" + PIECES.size() + " sweeps=" + SWEEPS.size() + " auras=" + AURAS + " fists=" + FISTS.size() + " thrown=" + THROWN;
    }

    // ================================================================== drawing
    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        if (PIECES.isEmpty() && SWEEPS.isEmpty() && AURAS.isEmpty() && NullFlame.idle() && !NullPullFx.lit() && !NullCounterFx.lit() && !NullHonoredFx.lit()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        SrComboFx.resync();
        float time = paced(event.getPartialTick());
        Vec3 cam = event.getCamera().getPosition();
        PoseStack.Pose ps = event.getPoseStack().last();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        Set<RenderType> used = new LinkedHashSet<>();
        PIECES.removeIf(p -> time - p.born > p.life || time - p.born < -60);
        SWEEPS.removeIf(s -> time - s.born > s.life || time - s.born < -60);
        // the dust first: the white over it
        for (Piece p : PIECES) if (p.tex == PUFF) draw(buffers, used, ps, cam, p, time);
        for (Sweep s : SWEEPS) draw(buffers, used, ps, cam, s, time);
        for (Piece p : PIECES) if (p.tex != PUFF) draw(buffers, used, ps, cam, p, time);
        for (Map.Entry<Integer, Integer> en : AURAS.entrySet())
            if (mc.level.getEntity(en.getKey()) instanceof LivingEntity e) hands(buffers, used, ps, cam, e, en.getValue() + event.getPartialTick(), event.getPartialTick());
        NullPullFx.fists(event.getPartialTick(), (e, g) -> {
            fist(buffers, used, ps, cam, e, 1, g, time, event.getPartialTick(), 1.08f * NullPullFx.size());
            // (and up the forearm)
            Vec3 a = SeiranFx.limb(e, 0, event.getPartialTick()), b = SeiranFx.limb(e, 1, event.getPartialTick());
            if (a != null && b != null) flame(buffers, used, ps, cam, a.lerp(b, 0.35), 5, g * 0.85f, time, 0.80f * NullPullFx.size());
        });
        for (RenderType rt : used) buffers.endBatch(rt);
        NullCounterFx.fire(cam, event.getPartialTick());
        NullHonoredFx.fire(cam, event.getPartialTick());
        NullFlame.draw(ps, cam, time);
    }

    /** Additive light is culled by its render type: both faces are given. */
    private static boolean both;

    private static VertexConsumer into(MultiBufferSource buffers, Set<RenderType> used, ResourceLocation tex, boolean light) {
        RenderType rt = light ? RenderType.eyes(tex) : RenderType.entityTranslucentEmissive(tex);
        used.add(rt);
        both = light;
        return buffers.getBuffer(rt);
    }

    /** 0.87: blue fire over his fists (NullFlame), a soft light round it. */
    private static void hands(MultiBufferSource buffers, Set<RenderType> used, PoseStack.Pose ps, Vec3 cam, LivingEntity e, float t, float partial) {
        float g = aura(t);
        if (g <= 0.02f) return;
        Minecraft mc = Minecraft.getInstance();
        if (e == mc.player && mc.getCameraEntity() == e && mc.options.getCameraType().isFirstPerson()) return;
        for (int h : new int[]{1, 3}) fist(buffers, used, ps, cam, e, h, g, t, partial, 1f);
    }

    private static void fist(MultiBufferSource buffers, Set<RenderType> used, PoseStack.Pose ps, Vec3 cam, LivingEntity e, int h, float g, float t, float partial, float size) {
        Vec3 fist = SeiranFx.limb(e, h, partial);
        if (fist != null) flame(buffers, used, ps, cam, fist, h, g, t, size);
    }

    private static void flame(MultiBufferSource buffers, Set<RenderType> used, PoseStack.Pose ps, Vec3 cam, Vec3 at, int seed, float g, float t, float size) {
        Vec3 to = cam.subtract(at).normalize(), q = at.add(to.scale(0.30)).subtract(cam);
        Vec3 ax = to.cross(UP).normalize(), ay = ax.cross(to).normalize();
        card(into(buffers, used, GLOW, true), ps, q, ax, ay, 1.15f * g * size, 0, 0, 0, 1, 1, 0.05f * g, 0.34f * g, 0.70f * g, 1f);
        NullFlame.hand(q, ax, UP, (0.66f + 0.03f * Mth.sin(t * 0.9f + seed)) * (0.45f + 0.55f * g) * size, (seed * 0.27f) % 1f, g);
    }

    private static void card(VertexConsumer vc, PoseStack.Pose ps, Vec3 q, Vec3 ax, Vec3 ay, float size, float spin, float u0, float v0, float u1, float v1, float r, float g, float b, float a) {
        double c = Math.cos(spin), s = Math.sin(spin);
        Vec3 x = ax.scale(c).add(ay.scale(s)).scale(size * 0.5), y = ay.scale(c).subtract(ax.scale(s)).scale(size * 0.5);
        quad(vc, ps, q.subtract(x).subtract(y), q.add(x).subtract(y), q.add(x).add(y), q.subtract(x).add(y), u0, v0, u1, v1, r, g, b, a);
    }

    private static void quad(VertexConsumer vc, PoseStack.Pose ps, Vec3 a, Vec3 b, Vec3 c, Vec3 d, float u0, float v0, float u1, float v1, float r, float g, float bl, float al) {
        SeiranFx.raw(vc, ps.pose(), ps.normal(), a, u0, v1, r, g, bl, al);
        SeiranFx.raw(vc, ps.pose(), ps.normal(), b, u1, v1, r, g, bl, al);
        SeiranFx.raw(vc, ps.pose(), ps.normal(), c, u1, v0, r, g, bl, al);
        SeiranFx.raw(vc, ps.pose(), ps.normal(), d, u0, v0, r, g, bl, al);
        if (!both) return;
        SeiranFx.raw(vc, ps.pose(), ps.normal(), d, u0, v0, r, g, bl, al);
        SeiranFx.raw(vc, ps.pose(), ps.normal(), c, u1, v0, r, g, bl, al);
        SeiranFx.raw(vc, ps.pose(), ps.normal(), b, u1, v1, r, g, bl, al);
        SeiranFx.raw(vc, ps.pose(), ps.normal(), a, u0, v1, r, g, bl, al);
    }

    private static void draw(MultiBufferSource buffers, Set<RenderType> used, PoseStack.Pose ps, Vec3 cam, Piece p, float time) {
        float age = time - p.born;
        if (age < 0) return;
        float k = Mth.clamp(age / p.life, 0f, 1f), grow = 1f - (1f - k) * (1f - k) * (1f - k);
        float size = p.s0 + (p.s1 - p.s0) * grow, a = p.alpha * (k < p.hold ? 1f : 1f - (k - p.hold) / (1f - p.hold));
        if (p.tex == PUFF) a *= Math.min(1f, age / 1.5f);
        if (a <= 0.01f || size <= 0.001f) return;
        // (the way it has gone slows down with time)
        double gone = p.life * 0.62 * (1 - Math.exp(-age / (p.life * 0.62)));
        Vec3 at = p.pos.add(p.vel.scale(gone)).add(0, -p.fall * age * age * 0.5, 0), q = at.subtract(cam);
        float r = p.col[0], g = p.col[1], b = p.col[2];
        if (p.light) {
            r *= a;
            g *= a;
            b *= a;
        }
        VertexConsumer vc = into(buffers, used, p.tex, p.light);
        if (p.dir != null) {
            Vec3 half = p.dir.scale(size * 0.5), side = p.dir.cross(q);
            if (side.lengthSqr() < 1e-6) return;
            side = side.normalize().scale(size * p.wide * 0.5);
            quad(vc, ps, q.subtract(half).subtract(side), q.add(half).subtract(side), q.add(half).add(side), q.subtract(half).add(side), 0, 0, 1, 1, r, g, b, a);
            return;
        }
        Vec3 n = p.normal != null ? p.normal : q.normalize();
        Vec3 ax = Math.abs(n.y) < 0.95 ? n.cross(UP).normalize() : n.cross(new Vec3(1, 0, 0)).normalize(), ay = n.cross(ax).normalize();
        card(vc, ps, q, ax, ay, size, p.spin + p.turn * age, 0, 0, 1, 1, r, g, b, a);
    }

    private static void draw(MultiBufferSource buffers, Set<RenderType> used, PoseStack.Pose ps, Vec3 cam, Sweep s, float time) {
        float age = time - s.born;
        if (age < 0) return;
        float k = Mth.clamp(age / s.life, 0f, 1f), head = Mth.clamp(age / s.draw, 0f, 1f);
        head = 1f - (1f - head) * (1f - head);
        // drawn round, then its tail is wiped off after it
        float tail = Mth.clamp((k - 0.45f) / 0.55f, 0f, 1f) * 0.85f, a0 = s.alpha * (k < 0.4f ? 1f : 1f - (k - 0.4f) / 0.6f);
        if (head - tail < 0.02f || a0 <= 0.01f) return;
        float rad = s.r0 + (s.r1 - s.r0) * (1f - (1f - k) * (1f - k));
        VertexConsumer vc = into(buffers, used, SWEEP, false);
        int seg = 28;
        Vec3 pi = null, po = null;
        float pu = 0;
        for (int i = 0; i <= seg; i++) {
            float u = i / (float) seg, w = s.width * (0.04f + 0.96f * Mth.sin((float) Math.PI * (0.10f + 0.90f * u * Mth.sqrt(u)))) * (1f - 0.35f * k);
            double th = s.a0 + s.sweep * (tail + (head - tail) * u);
            Vec3 c = s.c.add(s.x.scale(Math.cos(th) * rad)).add(s.y.scale(Math.sin(th) * rad)).subtract(cam);
            Vec3 in = c.subtract(s.across.scale(w * 0.5)), out = c.add(s.across.scale(w * 0.5));
            // (the head is the solid end of the stroke)
            float uu = 1f - u;
            if (pi != null) {
                SeiranFx.raw(vc, ps.pose(), ps.normal(), pi, pu, 0f, 1, 1, 1, a0);
                SeiranFx.raw(vc, ps.pose(), ps.normal(), po, pu, 1f, 1, 1, 1, a0);
                SeiranFx.raw(vc, ps.pose(), ps.normal(), out, uu, 1f, 1, 1, 1, a0);
                SeiranFx.raw(vc, ps.pose(), ps.normal(), in, uu, 0f, 1, 1, 1, a0);
            }
            pi = in;
            po = out;
            pu = uu;
        }
    }
}
