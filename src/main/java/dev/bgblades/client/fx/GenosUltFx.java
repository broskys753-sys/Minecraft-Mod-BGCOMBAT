package dev.bgblades.client.fx;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.bgblades.BGBlades;
import dev.bgblades.client.ClientCharacters;
import dev.bgblades.client.animation.AnimationSystem;
import dev.bgblades.combat.CharacterType;
import dev.bgblades.combat.CombatAction;
import dev.bgblades.registry.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.function.BiFunction;

import static dev.bgblades.combat.GenosUltSystem.*;

/**
 * 0.234: Genos' ultimate on the client (the user's video, without its change of scene; the last pose from the user's photo): the film of the activation (GenosFilm, for himself), the lightning, the ground that
 * burns and melts, the rings on his arms, the stones in the air, the thrusters on his shoulders, the small wave of the stamp; then, as long as the ultimate runs: fire and small lightning round him,
 * flames along his arms (the user's wish: only now, never outside the ultimate). The fins: tools/genosmodel.js "pauldron_ult_", FighterSkin (fins). The ticks: combat/GenosUltSystem.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, value = Dist.CLIENT)
public final class GenosUltFx {
    private static final Vec3 SKY = new Vec3(0, 1, 0);
    /** How wide the ground is burnt, how wide it melts (blocks from the middle); how long the soot stays: about as long as the ultimate runs. */
    private static final double BURNT = 6.4, MELTS = 4.6;
    private static final int SOOT = 1500, STONES = 15;
    private static final double MISTY = 10;

    private static final class Run {
        final int owner;
        final Vec3 at, ahead;
        final BlockState ground;
        int t;

        Run(int owner, Vec3 at, Vec3 ahead, BlockState ground) {
            this.owner = owner;
            this.at = at;
            this.ahead = ahead;
            this.ground = ground;
        }
    }

    /** What burns round him: how much of it there is, how far the fins are out; now and a tick ago; the nozzles between them and where they point, as he is drawn. */
    private static final class Glow {
        float aura, auraO, fins, finsO;
        Vec3[] nozzles;
        int seen;
    }

    private static final Map<Integer, Run> ALL = new HashMap<>();
    private static final Map<Integer, Glow> GLOWS = new HashMap<>();
    private static int clock;

    private GenosUltFx() {}

    public static boolean playing(Entity e) {
        return e != null && ALL.containsKey(e.getId());
    }

    // ================================================================== what his body shows (FighterSkin, GenosFx)
    /** How far the thrusters on his shoulders are out, 0..1. */
    public static float fins(LivingEntity e, float partial) {
        Glow g = GLOWS.get(e.getId());
        return g == null ? 0 : smooth(Mth.lerp(partial, g.finsO, g.fins));
    }

    static float aura(LivingEntity e, float partial) {
        Glow g = GLOWS.get(e.getId());
        return g == null ? 0 : Mth.lerp(partial, g.auraO, g.aura);
    }

    /** Both hands open, 0..1: hanging over the ground. */
    public static float palms(LivingEntity e, float partial) {
        Run c = ALL.get(e.getId());
        return c == null ? 0 : smooth(bump(c.t + partial, RISE + 1, UP - 1, SLAM - 5, SLAM - 2));
    }

    /** The plates of both arms. */
    static float plates(float t) {
        return Math.max(bump(t, 1, 4, RAISE + 4, RAISE + 8), Math.max(bump(t, RAISE + 3, RAISE + 7, SWING, SWING + 5), bump(t, HANDS, HANDS + 4, SLAM + 6, SLAM + 16)));
    }

    static void posed(LivingEntity e, BiFunction<Integer, Vec3, Vec3> to) {
        Glow g = GLOWS.get(e.getId());
        if (g == null || g.fins < 0.02f) return;
        Vec3[] n = new Vec3[4];
        // (they stand on his chest: FighterSkin)
        for (int i = 0; i < 4; i++) if ((n[i] = to.apply(11, new Vec3((i < 2 ? 6.0 : -6.0) / 16, (i % 2 == 0 ? 25.8 : 30.0) / 16, 0))) == null) return;
        g.nozzles = n;
        g.seen = clock;
    }

    // ================================================================== begins, ends
    static void start(ClientLevel level, int owner) {
        if (!(level.getEntity(owner) instanceof LivingEntity a)) return;
        Vec3 o = a.position();
        Run c = new Run(owner, GenosBlazeFx.ground(level, o, o.y), Vec3.directionFromRotation(0, a.getYRot()), AkazaFx.groundAt(level, o));
        ALL.put(owner, c);
        GLOWS.computeIfAbsent(owner, k -> new Glow());
        film(c, a);
        GojoFx.sound(level, o, SoundEvents.PISTON_EXTEND, 0.6f, 0.6f);
        GojoFx.sound(level, o, SoundEvents.BEACON_POWER_SELECT, 0.6f, 0.6f);
    }

    static void end(int owner) {
        Run c = ALL.remove(owner);
        if (c == null) return;
        GenosFilm.stop(owner);
        ClientLevel level = Minecraft.getInstance().level;
        if (c.t < LEN - 4 && level != null && level.getEntity(owner) instanceof LivingEntity a && AnimationSystem.current(a) == CombatAction.GENOS_ULT) AnimationSystem.stopAction(a);
    }

    // ================================================================== the film
    private static void film(Run c, LivingEntity a) {
        if (!GenosFilm.mine(a)) return;
        // (where there is room for the last picture: straight ahead of him if it can be)
        double[] turns = {12, -12, 40, -40, 75, -75, 180};
        double most = 0, best = 12;
        for (double g : turns) {
            double r = GenosFilm.room(last(c, g, UP));
            if (r > most + 0.12) {
                most = r;
                best = g;
            }
        }
        final double turn = best;
        final int side = GenosFilm.room(arm(c, 1, SWING)) >= GenosFilm.room(arm(c, -1, SWING)) - 0.05 ? 1 : -1;
        GenosFilm.start(a, LEN - 12, new GenosFilm.Cut(0, 0, t -> bowed(c, t)), new GenosFilm.Cut(RAISE + 0.4f, 0, t -> raised(c, t)), new GenosFilm.Cut(SWING, 0, t -> arm(c, side, t)),
                new GenosFilm.Cut(HANDS, 0, t -> held(c, t)), new GenosFilm.Cut(VOLTS, 0, t -> low(c, t)), new GenosFilm.Cut(RISE + 1, 0, t -> last(c, turn, t)), new GenosFilm.Cut(SLAM + 13, 0, t -> after(c, t)));
    }

    private static Vec3 right(Vec3 w) {
        return new Vec3(-w.z, 0, w.x);
    }

    /** Close before him, a little from above: he sinks out of the lower edge. */
    private static Vec3[] bowed(Run c, float t) {
        double u = Mth.clamp(t / RAISE, 0, 1);
        return new Vec3[]{c.at.add(c.ahead.scale(2.15 - 0.25 * u)).add(0, 1.85, 0).add(right(c.ahead).scale(0.12)), c.at.add(c.ahead.scale(0.40)).add(0, 1.20, 0)};
    }

    /** His face, the arms over it; drawing back a little. */
    private static Vec3[] raised(Run c, float t) {
        double u = 1 - Math.exp(-0.25 * (t - RAISE));
        return new Vec3[]{c.at.add(c.ahead.scale(1.35 + 0.35 * u)).add(0, 1.62, 0), c.at.add(0, 1.78, 0)};
    }

    /** From behind his shoulder, down along the arm to the ground. */
    private static Vec3[] arm(Run c, int side, float t) {
        double u = GenosFilm.smooth((t - SWING - 1.5f) / (HANDS - SWING - 1.5f));
        Vec3 r = right(c.ahead).scale(side);
        return new Vec3[]{c.at.add(r.scale(1.75)).add(c.ahead.scale(-0.75)).add(0, 1.95 - 0.35 * u, 0), c.at.add(c.ahead.scale(0.35 + 0.35 * u)).add(r.scale(0.25)).add(0, 1.85 - 1.75 * u, 0)};
    }

    /** Close and low before him: both arms in the ground, the rings running down them. (The video looks between his legs: on this body the thighs hide the arms from there.) */
    private static Vec3[] held(Run c, float t) {
        double u = GenosFilm.smooth((t - HANDS) / (VOLTS - HANDS)), s = 0.03 * bump(t, HANDS, HANDS + 1, HANDS + 2, HANDS + 10);
        return new Vec3[]{c.at.add(c.ahead.scale(2.05 - 0.35 * u)).add(right(c.ahead).scale(0.75 - 0.25 * u + s * Math.sin(t * 9.3))).add(0, 0.42 + s * Math.sin(t * 7.1), 0), c.at.add(c.ahead.scale(0.35)).add(0, 0.48, 0)};
    }

    /** Low behind him, further and further back as it breaks out. */
    private static Vec3[] low(Run c, float t) {
        double u = GenosFilm.smooth((t - VOLTS) / 14), s = 0.010 * bump(t, VOLTS, MOLTEN, RISE, RISE + 1);
        return new Vec3[]{c.at.add(c.ahead.scale(-1.9 - 1.1 * u)).add(0, 0.45 + 0.32 * u + s * Math.sin(t * 7.1), 0).add(right(c.ahead).scale(0.05 + 0.5 * u + s * Math.sin(t * 9.3))), c.at.add(c.ahead.scale(0.45)).add(0, 0.50 + 0.26 * u, 0)};
    }

    /** Before him, low and wide, closing in; thrown back by the stamp. */
    private static Vec3[] last(Run c, double turn, float t) {
        double u = Mth.clamp((t - RISE) / (float) (SLAM - RISE), 0, 1), back = t < SLAM ? 0 : 1 - Math.exp(-0.30 * (t - SLAM));
        Vec3 w = c.ahead.yRot((float) Math.toRadians(turn));
        double wave = t < SLAM ? 0 : 0.05 * Math.exp(-0.35 * (t - SLAM)) * Math.sin(t * 8.3);
        return new Vec3[]{c.at.add(w.scale(4.7 - 1.4 * u + 1.2 * back)).add(0, 0.60 + 0.45 * back + wave, 0), c.at.add(0, 1.72 - 0.45 * back, 0)};
    }

    /** From behind him, over the burnt ground: from there back to his own view. */
    private static Vec3[] after(Run c, float t) {
        double u = 1 - Math.exp(-0.22 * (t - SLAM - 13));
        return new Vec3[]{c.at.add(c.ahead.scale(-4.4 - 0.3 * u)).add(right(c.ahead).scale(0.9 * (1 - u))).add(0, 2.9 - 0.4 * u, 0), c.at.add(0, 1.25, 0)};
    }

    // ================================================================== tick
    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || mc.isPaused()) return;
        if (mc.level == null) {
            ALL.clear();
            GLOWS.clear();
            return;
        }
        clock++;
        for (Iterator<Run> it = ALL.values().iterator(); it.hasNext(); ) {
            Run c = it.next();
            c.t++;
            if (!(mc.level.getEntity(c.owner) instanceof LivingEntity a) || !a.isAlive() || c.t > LEN + 8) {
                it.remove();
                continue;
            }
            a.setDeltaMovement(0, Math.min(0, a.getDeltaMovement().y), 0);
            play(mc.level, c, a, c.t);
        }
        for (Player p : mc.level.players()) if (AkazaFx.hot(p.getId()) && ClientCharacters.of(p) == CharacterType.GENOS) GLOWS.computeIfAbsent(p.getId(), k -> new Glow());
        for (Iterator<Map.Entry<Integer, Glow>> it = GLOWS.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<Integer, Glow> en = it.next();
            Glow g = en.getValue();
            Run c = ALL.get(en.getKey());
            if (!(mc.level.getEntity(en.getKey()) instanceof LivingEntity a) || !a.isAlive()) {
                it.remove();
                continue;
            }
            boolean hot = ClientCharacters.of(a) == CharacterType.GENOS && AkazaFx.hot(en.getKey());
            g.auraO = g.aura;
            g.finsO = g.fins;
            float aura = c == null ? hot ? 1 : 0 : c.t >= SLAM ? 1 : c.t >= UP - 4 ? 0.6f : c.t >= MOLTEN ? 0.35f : 0;
            g.aura = Mth.approach(g.aura, aura, 0.08f);
            g.fins = Mth.approach(g.fins, c != null || hot ? 1 : 0, 0.20f);
            if (c == null && !hot && g.aura <= 0 && g.fins <= 0 && g.finsO <= 0) {
                it.remove();
                continue;
            }
            if (c == null && hot && g.finsO == 0) GojoFx.sound(mc.level, a.position(), SoundEvents.PISTON_EXTEND, 0.5f, 0.8f);
            if (hot || c != null) GenosFx.light(a);
            if (c == null && hot) burns(mc.level, a);
        }
    }

    /** While it runs: embers and now and then the crackle of it. */
    private static void burns(ClientLevel level, LivingEntity a) {
        RandomSource r = level.random;
        float k = GojoFx.near(a);
        if (clock % (k < 1 ? 5 : 2) == 0) {
            Vec3 p = a.position().add(GojoFx.sph(r, 0.55).multiply(1, 0, 1)).add(0, 0.2 + 1.3 * r.nextDouble(), 0);
            GenosFx.bit(GenosFire.SPARK, p, 0.16f * k, 0.07f, r.nextFloat(), 12 + r.nextInt(9), 1).wide(0.05f * k).vel(new Vec3(0, 0.07 + 0.05 * r.nextDouble(), 0).add(GojoFx.sph(r, 0.03)), 0.03f, 0);
        }
        if (clock % 26 == a.getId() % 26) GojoFx.sound(level, a.position(), SoundEvents.FIRE_AMBIENT, 0.55f, 0.9f + 0.3f * r.nextFloat());
        if (r.nextInt(60) == 0) GojoFx.sound(level, a.position(), SoundEvents.FIREWORK_ROCKET_TWINKLE, 0.18f, 1.8f);
    }

    // ================================================================== what is seen while he calls it up
    private static void play(ClientLevel level, Run c, LivingEntity a, int t) {
        RandomSource r = level.random;
        Vec3 o = c.at, hands = o.add(c.ahead.scale(0.62)), rt = right(c.ahead);
        float k = GojoFx.near(a);
        boolean dry = !GojoVoidFx.onWater(o);
        if (t == 3 && dry) soot(level, o, 3.2);
        if (t < SWING && t % 3 == 0) GenosFx.smoke(r, o.subtract(c.ahead.scale(0.5)).add(GojoFx.sph(r, 0.7).multiply(1, 0.2, 1)).add(0, 0.3, 0), new Vec3(0, 0.05, 0), 1.0f * k, 0, 26, 0.40f);
        if (t < RAISE && t % 7 == 1) GojoFx.sound(level, o, SoundEvents.FIREWORK_ROCKET_TWINKLE, 0.5f, 1.4f + 0.5f * r.nextFloat());
        if (t == 2 || t == 14) GojoFx.sound(level, o, SoundEvents.LIGHTNING_BOLT_IMPACT, 0.35f, 1.7f);
        if (t < RAISE) GenosFx.sparks(r, o.add(0, 0.15, 0).add(GojoFx.sph(r, 0.6).multiply(1, 0, 1)), SKY.scale(0.5), 1, 0.18, 0.6, 0.10f);
        if (t == RAISE) {
            GojoFx.sound(level, o, SoundEvents.PLAYER_ATTACK_SWEEP, 1.0f, 0.5f);
            GojoFx.sound(level, o, SoundEvents.FIRECHARGE_USE, 1.0f, 0.6f);
            GojoFx.sound(level, o, SoundEvents.RESPAWN_ANCHOR_CHARGE, 1.0f, 0.8f);
        }
        if (t > RAISE && t < HANDS) for (int s = 0; s < 2; s++) {
            // white hot, both of them
            Vec3 p = GenosFx.along(a, s, 0.55f);
            if (p == null) continue;
            GenosFx.bit(GenosFire.GLOW, p, 1.5f * k, 1.1f * k, 0, 3, 0.55f);
            if (t % 2 == 0) GenosFx.sparks(r, p, SKY.scale(0.4), 2, 0.14, 0.7, 0.10f);
        }
        if (t == SWING) {
            GojoFx.sound(level, o, SoundEvents.PLAYER_ATTACK_SWEEP, 1.2f, 0.6f);
            GojoFx.sound(level, o, SoundEvents.FIREWORK_ROCKET_LAUNCH, 1.0f, 0.6f);
        }
        if (t == HANDS) driven(level, r, c, hands, k, dry);
        if (t > HANDS && t < RISE) {
            // they stay in it: smoke, embers, the ground boils
            if (t % 2 == 0) GenosFx.smoke(r, hands.add(GojoFx.sph(r, 1.4).multiply(1, 0, 1)).add(0, 0.2, 0), new Vec3(0, 0.05, 0), 0.8f * k, 0, 24, 0.28f);
            for (int i = 0; i < (t > MOLTEN ? 3 : 1); i++) ember(r, o, 0.4, 3.6);
            if (t % 9 == 4) GojoFx.sound(level, hands, SoundEvents.LAVA_POP, 0.9f, 0.7f + 0.4f * r.nextFloat());
            if (t % 20 == 10) GojoFx.sound(level, hands, SoundEvents.LAVA_AMBIENT, 1.0f, 0.8f);
            EffectsManager.rumble(0.10f + (t > VOLTS ? 0.30f : 0) + (t > GREAT ? 0.25f : 0));
        }
        if (t >= RINGS && t < RINGS + 22 && t % 4 == RINGS % 4) for (int s = 0; s < 2; s++) {
            // a ring of fire down each arm
            Vec3 top = GenosFx.along(a, s, 0.62f), low = GenosFx.along(a, s, 0.05f);
            if (top == null || low == null) continue;
            GenosFx.bit(GenosFire.HOOP, top, 0.62f * k, 0.95f * k, s * 1.5f, 13, 1).dir(SKY).vel(low.subtract(top).scale(1 / 11.0), 0, 0);
            GenosFx.bit(GenosFire.GLOW, top, 0.9f * k, 0.9f * k, s * 1.5f, 12, 0.5f).vel(low.subtract(top).scale(1 / 11.0), 0, 0);
            if (s == 0) GojoFx.sound(level, top, SoundEvents.RESPAWN_ANCHOR_CHARGE, 0.5f, 1.2f + 0.04f * (t - RINGS));
        }
        if (t >= RINGS + 14 && t < RINGS + 24 && t % 4 == 1) GenosFx.bit(GenosFire.ARC, hands.add(0, 0.10, 0), 0.6f, 3.4f, 0, 11, 0.85f).dir(SKY);
        if (t == VOLTS) {
            GojoFx.sound(level, o, SoundEvents.LIGHTNING_BOLT_THUNDER, 1.6f, 1.3f);
            GojoFx.sound(level, o, SoundEvents.LIGHTNING_BOLT_IMPACT, 1.4f, 0.9f);
            EffectsManager.shakeOnly(hands, 0.9f, 10);
            Distortion.add(hands.add(0, 0.3, 0), SKY, 0.6f, 6f, GojoFx.real(), 10, 0.8f);
        }
        if (t >= VOLTS && t < MOLTEN) for (int i = 0; i < 3; i++) {
            Vec3 w = GojoFx.sph(r, 1).normalize();
            w = new Vec3(w.x, Math.abs(w.y) * 0.9 + 0.12, w.z);
            GenosFx.bit(GenosFire.VOLT, hands.add(rt.scale(r.nextBoolean() ? 0.35 : -0.35)).add(0, 0.2, 0), 2.0f, 3.0f + 1.6f * r.nextFloat(), r.nextFloat(), 4 + r.nextInt(3), 1).dir(w).wide(1.3f * k);
        }
        if (t >= MOLTEN && t < GREAT && t % 2 == 0) {
            // thin, along the ground
            double g = r.nextDouble() * Math.PI * 2;
            GenosFx.bit(GenosFire.VOLT, o.add(Math.cos(g) * 0.7, 0.22, Math.sin(g) * 0.7), 2.0f, 3.4f, 0, 5, 0.9f).dir(new Vec3(Math.cos(g), 0.05, Math.sin(g))).wide(0.6f);
        }
        if (t == MOLTEN) {
            GenosFx.bit(GenosFire.RING, o.add(0, 0.12, 0), 1.0f, 9.0f, 0, 12, 0.9f).dir(SKY);
            GenosFx.bit(GenosFire.GLOW, o.add(0, 0.14, 0), 8f, 9f, 0, 60, 0.35f).dir(SKY);
            GojoFx.sound(level, o, SoundEvents.FIRECHARGE_USE, 1.2f, 0.5f);
            GojoFx.sound(level, o, SoundEvents.BUCKET_EMPTY_LAVA, 1.4f, 0.6f);
        }
        if (t >= SPARKS && t < SPARKS + 8 && t % 2 == 1) {
            double g = r.nextDouble() * Math.PI * 2, d = 1.1 + 1.6 * r.nextDouble();
            Vec3 p = o.add(Math.cos(g) * d, 0.1, Math.sin(g) * d);
            GenosFx.sparks(r, p, SKY.scale(1.2), 26, 0.42, 0.28, 0.17f);
            for (int i = 0; i < 4; i++) GenosFx.bit(GenosFire.BLOOM, p, 0.25f, 0.8f + 0.5f * r.nextFloat(), r.nextFloat(), 9, 0.95f).vel(new Vec3(0, 0.16 + 0.10 * r.nextDouble(), 0).add(GojoFx.sph(r, 0.05)), 0.12f, 0);
            GojoFx.sound(level, p, SoundEvents.FIREWORK_ROCKET_BLAST, 0.7f, 0.7f);
        }
        if (t >= GREAT && t < RISE + 1 && t % 2 == 1) {
            // great ones, crossing over him
            double g = Math.atan2(c.ahead.z, c.ahead.x) + (r.nextDouble() - 0.5) * 3.6; // (not before the eye, behind him)
            Vec3 p = o.add(Math.cos(g) * 2.8, 0.1, Math.sin(g) * 2.8), to = o.add(-Math.cos(g) * (1 + r.nextDouble()), 3.0 + 2.2 * r.nextDouble(), -Math.sin(g) * (1 + r.nextDouble()));
            GenosFx.bit(GenosFire.VOLT, p, (float) to.distanceTo(p), (float) to.distanceTo(p) * 1.1f, 0, 7, 1).dir(to.subtract(p)).wide(1.9f);
            GenosFx.bit(GenosFire.GLOW, p, 2.4f, 1.2f, 0, 5, 0.6f);
            if (t % 4 == 1) GojoFx.sound(level, p, SoundEvents.LIGHTNING_BOLT_IMPACT, 1.0f, 1.0f + 0.4f * r.nextFloat());
        }
        if (t == RISE) {
            GenosFx.bit(GenosFire.DOME, o.add(0, 0.6, 0), 1.5f, 8f, 0, 10, 0.8f);
            GojoFx.sound(level, o, SoundEvents.FIREWORK_ROCKET_LAUNCH, 1.4f, 0.5f);
            GojoFx.sound(level, o, SoundEvents.BLAZE_SHOOT, 1.0f, 0.5f);
        }
        if (t >= RISE - 5 && t < SLAM - 6) {
            // black smoke behind him and on both sides, red from below: the sky of the video
            for (int i = 0; i < (t < UP ? 4 : 2); i++) {
                double g = Math.PI * (0.02 + 0.96 * r.nextDouble()), d = 3.6 + 2.2 * r.nextDouble();
                Vec3 p = o.add(rt.scale(Math.cos(g) * d * 1.35)).subtract(c.ahead.scale(Math.sin(g) * d)).add(0, 0.6 + 3.8 * r.nextDouble() * r.nextDouble() + 0.6 * (i % 2), 0);
                GenosFx.bit(GenosFire.SOOT, p, 3.4f, 5.6f, 0, Math.min(44, SLAM + 12 - t), 0.90f).vel(new Vec3(0, 0.030, 0), 0, 0);
            }
            if (t > RISE && t % 3 == 0) GenosFx.bit(GenosFire.HAZE, o.add(rt.scale((r.nextDouble() - 0.5) * 7)).subtract(c.ahead.scale(2.6)).add(0, 0.5, 0), 3.0f, 4.4f, 0, 26, 0.5f);
            for (int i = 0; i < 3; i++) ember(r, o, 0.6, 4.4);
            EffectsManager.rumble(0.12f);
        }
        if (t >= RISE - 2 && t < SLAM - 8) mist(level, r, o, t < RISE + 10 ? 14 : 6, 0.10, 46, 0.74f);
        if (t == UP) GojoFx.sound(level, o, SoundEvents.BLAZE_SHOOT, 0.9f, 0.6f);
        if (t >= UP - 4 && t < SLAM && t % 6 == 0) GojoFx.sound(level, o, SoundEvents.FIREWORK_ROCKET_TWINKLE, 0.7f, 1.1f + 0.5f * r.nextFloat());
        if (t >= UP - 4 && t < SLAM && t % 12 == 0) GojoFx.sound(level, o, SoundEvents.FIRE_AMBIENT, 1.4f, 0.6f);
        if (t == SLAM - 2) GojoFx.sound(level, o, SoundEvents.PLAYER_ATTACK_SWEEP, 1.0f, 0.7f);
        if (t == SLAM) stamp(level, r, c, k, dry);
        if (t > SLAM && t < SLAM + 20) {
            for (int i = 0; i < 2; i++) ember(r, o, 0.6, 4.0);
            if (t % 3 == 0) GenosFx.smoke(r, o.add(GojoFx.sph(r, 2.2).multiply(1, 0, 1)).add(0, 0.2, 0), new Vec3(0, 0.04, 0), 0.9f * k, 0, 26, 0.30f);
        }
    }

    private static void ember(RandomSource r, Vec3 o, double in, double out) {
        double g = r.nextDouble() * Math.PI * 2, d = in + (out - in) * Math.sqrt(r.nextDouble());
        GenosFx.bit(GenosFire.SPARK, o.add(Math.cos(g) * d, 0.12, Math.sin(g) * d), 0.20f, 0.08f, r.nextFloat(), 16 + r.nextInt(12), 1).wide(0.06f).vel(new Vec3((r.nextDouble() - 0.5) * 0.05, 0.06 + 0.09 * r.nextDouble(), (r.nextDouble() - 0.5) * 0.05), 0.03f, 0);
    }

    /** The reddish mist (the user's wish): out of him along the ground, all round, up to MISTY blocks away. */
    private static void mist(ClientLevel level, RandomSource r, Vec3 o, int n, double drag, int life, float strength) {
        for (int i = 0; i < n; i++) {
            double g = r.nextDouble() * Math.PI * 2, d = (MISTY - 1.2) * Math.sqrt(r.nextDouble());
            Vec3 w = new Vec3(Math.cos(g), 0, Math.sin(g)), from = o.add(0, 0.6, 0);
            HitResult wall = level.clip(new ClipContext(from, from.add(w.scale(d + 1)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, Minecraft.getInstance().player));
            if (wall.getType() != HitResult.Type.MISS) d = Math.max(0.2, wall.getLocation().distanceTo(from) - 0.8);
            Vec3 to = GenosBlazeFx.ground(level, o.add(w.scale(d)), o.y);
            if (to.y < o.y - 3) continue;
            boolean flat = i % 2 == 0;
            GenosFire.Bit b = GenosFx.bit(GenosFire.MIST, o.add(0, flat ? 0.10 + 0.10 * r.nextDouble() : 0.42, 0), 1.6f, flat ? 4.6f : 3.4f, 0, life + r.nextInt(12), strength * (flat ? 1 : 0.8f)).vel(to.subtract(o).scale(drag), (float) drag, 0);
            if (!flat) b.dir(SKY);
        }
    }

    private static void soot(ClientLevel level, Vec3 o, double wide) {
        GenosShotFx.scar(level, o, SKY, wide, 0).stays = SOOT;
    }

    /** Both hands into the ground. */
    private static void driven(ClientLevel level, RandomSource r, Run c, Vec3 p, float k, boolean dry) {
        if (dry) {
            soot(level, c.at, BURNT);
            GenosShotFx.Scar lava = GenosShotFx.scar(level, c.at.add(c.ahead.scale(0.25)), SKY, MELTS, 0);
            lava.kind = GenosFire.LAVA;
            lava.stays = LAVA;
        }
        GenosFx.bit(GenosFire.BURST, p.add(0, 0.35, 0), 0.9f * k, 2.4f * k, 0, 8, 0.9f);
        GenosFx.bit(GenosFire.GLOW, p.add(0, 0.3, 0), 4.0f * k, 2.4f * k, 0, 7, 0.9f);
        GenosFx.bit(GenosFire.RING, p.add(0, 0.10, 0), 0.8f, 6.0f, 0, 10, 0.9f).dir(SKY);
        GenosFx.sparks(r, p.add(0, 0.2, 0), SKY.scale(0.8), 40, 0.36, 0.9, 0.15f);
        for (int i = 0; i < 9; i++) GenosFx.smoke(r, p.add(GojoFx.sph(r, 0.9).multiply(1, 0.2, 1)).add(0, 0.2, 0), GojoFx.sph(r, 0.09).multiply(1, 0, 1).add(0, 0.04, 0), 0.9f * k, r.nextFloat() * 3, 26, 0.45f);
        GojoFx.stones(level, p, 26, 0.34);
        GenosFx.shimmer(p.add(0, 0.6, 0), 60);
        Distortion.add(p.add(0, 0.2, 0), SKY, 0.6f, 5.5f, GojoFx.real(), 10, 0.9f);
        EffectsManager.shakeOnly(p, 1.2f, 10);
        GojoFx.sound(level, p, SoundEvents.GENERIC_EXPLODE, 1.3f, 0.7f);
        GojoFx.sound(level, p, ModSounds.LAND_HEAVY.get(), 1.2f, 0.7f);
        GojoFx.sound(level, p, SoundEvents.ANVIL_LAND, 0.25f, 0.6f);
    }

    /** Both feet stamped down: a small wave (the user's wish). */
    private static void stamp(ClientLevel level, RandomSource r, Run c, float k, boolean dry) {
        Vec3 o = c.at;
        GenosFx.bit(GenosFire.ARC, o.add(0, 0.10, 0), 1.0f, 10.0f, 0, 14, 0.95f).dir(SKY);
        GenosFx.bit(GenosFire.RING, o.add(0, 0.16, 0), 0.8f, 8.0f, 0.5f, 11, 1).dir(SKY);
        if (k == 1) GenosFx.bit(GenosFire.DOME, o.add(0, 0.4, 0), 1.0f, 7.5f, 0, 9, 0.75f);
        GenosFx.bit(GenosFire.GLOW, o.add(0, 0.2, 0), 5.0f * k, 3.0f * k, 0, 7, 0.8f);
        for (int i = 0; i < 26; i++) {
            double g = (i + r.nextDouble()) * Math.PI / 13;
            Vec3 w = new Vec3(Math.cos(g), 0, Math.sin(g));
            GojoFx.puff(r, o.add(w.scale(0.7)).add(0, 0.15, 0), w.scale(0.26 + 0.08 * r.nextDouble()).add(0, 0.02, 0), 1.0f, 13 + r.nextInt(6), 0.5f);
            if (i % 2 == 0) GenosFx.bit(GenosFire.BLOOM, o.add(w.scale(0.8)).add(0, 0.12, 0), 0.4f, 1.0f + 0.5f * r.nextFloat(), r.nextFloat(), 9 + r.nextInt(5), 0.95f).vel(w.scale(0.30).add(0, 0.03, 0), 0.16f, 0);
        }
        for (int i = 0; i < 6; i++) {
            double g = (i + r.nextDouble()) * Math.PI / 3;
            Vec3 w = new Vec3(Math.cos(g), 0.08, Math.sin(g));
            GenosFx.bit(GenosFire.VOLT, o.add(w.scale(0.4)).add(0, 0.15, 0), 1.6f, 3.2f, r.nextFloat() * 2, 6, 1).dir(w).wide(0.8f);
        }
        GenosFx.sparks(r, o.add(0, 0.2, 0), SKY.scale(0.7), 34, 0.36, 1.0, 0.14f);
        GojoFx.stones(level, o, 44, 0.36);
        mist(level, r, o, 60, 0.20, 64, 0.70f);
        // (no broken blocks: they would hide the burnt ground)
        if (dry) GenosFx.bit(GenosFire.CRACK, o.add(0, 0.05, 0), 7.5f, 8.5f, 0, 60, 1).dir(SKY);
        GenosFx.shimmer(o.add(0, 0.8, 0), 40);
        Distortion.add(o.add(0, 0.2, 0), SKY, 0.8f, 7.0f, GojoFx.real(), 11, 1f);
        EffectsManager.shakeOnly(o, 1.3f, 10);
        GojoFx.sound(level, o, SoundEvents.GENERIC_EXPLODE, 1.3f, 0.8f);
        GojoFx.sound(level, o, ModSounds.LAND_HEAVY.get(), 1.4f, 0.8f);
        GojoFx.sound(level, o, SoundEvents.LIGHTNING_BOLT_IMPACT, 0.8f, 1.1f);
        GojoFx.sound(level, o, SoundEvents.BLAZE_SHOOT, 1.0f, 0.5f);
    }

    /** How long the melted ground is there; how much of it is melted; how much of it is seen (ticks since the hands went in; GenosShotFx). */
    static final int LAVA = SLAM - HANDS + 130;

    static float melted(float age) {
        float m = 0.10f + 0.22f * Mth.clamp(age / 30, 0, 1) + 0.55f * smooth((age - MOLTEN + HANDS + 2) / 9);
        return m * (1 - 0.95f * smooth((age - SLAM + HANDS - 4) / 100)) * (0.97f + 0.03f * Mth.sin(age * 0.6f));
    }

    static float there(float age) {
        return Mth.clamp(age / 2.5f, 0, 1) * Mth.clamp((LAVA - age) / 50, 0, 1);
    }

    // ================================================================== drawn anew in every frame (GenosFx.onRender)
    static void draw(float time, float partial, Vec3 cam) {
        Minecraft mc = Minecraft.getInstance();
        float now = clock + partial;
        GLOWS.forEach((id, g) -> {
            if (!(mc.level.getEntity(id) instanceof LivingEntity a) || a.isInvisible()) return;
            Run c = ALL.get(id);
            boolean first = a == mc.player && mc.getCameraEntity() == a && mc.options.getCameraType().isFirstPerson();
            float aura = Mth.lerp(partial, g.auraO, g.aura), fins = Mth.lerp(partial, g.finsO, g.fins), t = c == null ? -1 : c.t + partial;
            if (!first && fins > 0.5f && g.nozzles != null && clock - g.seen < 3) thrusters(g, c, now, t, aura, fins);
            if (c != null) charged(c, a, now, t, first ? 0.5f : 1);
            if (aura > 0.02f) {
                float calm = Math.max(GenosKickFx.calm(a, partial), Math.max(GenosCannonFx.calm(a, partial), GenosFurnaceFx.calm(a, partial))); // (0.240: the cannon and its blades have to be seen)
                flames(a, now, aura, first, partial, calm);
                if (!first) fire(a, now, aura * (1 - 0.6f * calm), partial, cam);
                volts(a, now, aura, first, partial, calm);
            }
        });
    }

    /** The jets out of his shoulders: small as he bends down, tall while he hangs there (the photo), small again after that. */
    private static void thrusters(Glow g, Run c, float now, float t, float aura, float fins) {
        float len = c == null ? 0.42f * aura : Math.max(Math.max(0.30f * bump(t, 2, 5, RISE, RISE + 4), 0.75f * bump(t, RAISE, RAISE + 4, HANDS, HANDS + 6)), Math.max(2.7f * bump(t, RISE + 1, UP, SLAM - 1, SLAM + 5), 0.42f * bump(t, SLAM - 2, SLAM, 9999, 10000)));
        if (len < 0.03f) return;
        for (int s = 0; s < 2; s++) {
            Vec3 n = g.nozzles[s * 2], w = g.nozzles[s * 2 + 1].subtract(n).normalize().add(0, 0.7, 0).normalize();
            float l = len * (0.90f + 0.07f * Mth.sin(now * 2.3f + s * 2) + 0.05f * Mth.sin(now * 5.1f + s));
            GenosFire.along(GenosFire.JET, n, w.scale(l), 0.24f + 0.20f * l, 0.2f + 0.4f * s, 0, fins, false);
            if (l > 1) {
                GenosFire.along(GenosFire.JET, n, w.scale(l * 0.62), 0.20f + 0.13f * l, 0.45f + 0.3f * s, 0, fins, false);
                GenosFire.facing(GenosFire.GLOW, n.add(w.scale(l * 0.35)), l * 1.1f, 0, 0, 0, 0.45f);
            }
            GenosFire.facing(GenosFire.GLOW, n, 0.6f + 0.35f * l, 0, 0, 0, 0.7f * fins);
        }
    }

    /** Lightning on him while he gathers it: from his hands into the ground as he hangs over it. */
    private static void charged(Run c, LivingEntity a, float now, float t, float k) {
        float on = Math.max(bump(t, 1, 3, RAISE - 2, RAISE + 3), 0.8f * bump(t, HANDS + 1, HANDS + 4, RISE, RISE + 3));
        if (on > 0.05f) for (int i = 0; i < 6; i++) {
            int beat = Mth.floor(now / 3 + i * 0.37f);
            if (dice(beat, i) > (t < 17 && t > 5 ? 0.85f : 0.5f)) continue;
            int s = i % 2;
            Vec3 p = GenosFx.along(a, s, 0.05f + 0.35f * dice(beat, i + 20)), q = GenosFx.along(a, s, 0.55f + 0.45f * dice(beat, i + 40));
            if (p == null || q == null) return;
            Vec3 off = new Vec3(dice(beat, i + 60) - 0.5, dice(beat, i + 70) - 0.5, dice(beat, i + 80) - 0.5).scale(0.7);
            GenosFire.along(GenosFire.VOLT, p.subtract(off.scale(0.4)), q.subtract(p).add(off), 0.62f * k, dice(beat, i + 90), 0, on, false);
        }
        float hang = bump(t, RISE + 3, UP, SLAM - 3, SLAM - 1);
        if (hang > 0.05f) for (int s = 0; s < 2; s++) {
            Vec3 p = GenosFx.along(a, s, 0);
            if (p == null) return;
            for (int i = 0; i < 3; i++) {
                int beat = Mth.floor(now / 2.5f + i * 0.33f + s * 0.5f);
                if (i > 0 && dice(beat, s * 7 + i) > 0.65f) continue;
                double g = dice(beat, s * 7 + i + 11) * Math.PI * 2, d = 0.75 * dice(beat, s * 7 + i + 23);
                Vec3 to = new Vec3(p.x + Math.cos(g) * d, c.at.y + 0.05, p.z + Math.sin(g) * d);
                GenosFire.along(GenosFire.VOLT, p, to.subtract(p), 0.85f * k, dice(beat, s * 7 + i + 37), 0, hang, false);
                GenosFire.facing(GenosFire.GLOW, to, 0.6f, 0, 0, 0, 0.45f * hang);
            }
        }
    }

    /** Flames along both arms, drawn back as he moves. */
    private static void flames(LivingEntity a, float now, float aura, boolean first, float partial, float calm) {
        Vec3 go = new Vec3(a.getX() - a.xo, 0, a.getZ() - a.zo);
        if (go.lengthSqr() > 4) go = Vec3.ZERO;
        int most = first ? 6 : 11;
        float k = first ? 0.42f : 1;
        for (int s = 0; s < 2; s++) {
            if (s == 1 && (aura *= 1 - calm) < 0.02f) break;
            for (int i = 0; i < most; i++) {
                float run = now * (0.085f + 0.04f * dice(i, s + 5)) + dice(i, s + 9), u = run - Mth.floor(run);
                int life = Mth.floor(run);
                Vec3 p = GenosFx.along(a, s, Mth.clamp((i + dice(life, i * 2 + s)) / most, 0, 1));
                if (p == null) return;
                float l = (0.34f + 0.30f * dice(life, i + 31 * s)) * Mth.sin((float) Math.PI * Math.min(1, u * 1.15f + 0.08f)) * k;
                if (l < 0.03f) continue;
                Vec3 out = new Vec3(dice(life, i + 3) - 0.5, 0, dice(life, i + 7) - 0.5), w = out.scale(0.55).add(0, 1, 0).add(go.scale(-3.2)).normalize();
                GenosFire.along(GenosFire.JET, p.add(out.scale(0.24 * k)).add(0, 0.10 * u - 0.04, 0), w.scale(l), 0.20f * k + l * 0.34f, dice(life, i + 50 + s), 0, aura * 0.92f, false);
            }
            for (int i = 0; i < 3; i++) {
                Vec3 p = GenosFx.along(a, s, 0.08f + 0.40f * i);
                if (p != null) GenosFire.facing(GenosFire.GLOW, p, 0.85f * k, 0, 0, 0, 0.32f * aura);
            }
        }
    }

    /** Fire all round him, rising; thin where it would be before him. */
    private static void fire(LivingEntity a, float now, float aura, float partial, Vec3 cam) {
        Vec3 o = a.getPosition(partial), see = o.subtract(cam).multiply(1, 0, 1).normalize(), go = new Vec3(a.getX() - a.xo, 0, a.getZ() - a.zo);
        if (go.lengthSqr() > 4) go = Vec3.ZERO;
        Run c = ALL.get(a.getId());
        if (c != null) o = o.add(0, 0.5 * bump(c.t + partial, RISE, UP, SLAM - 1, SLAM), 0);
        for (int i = 0; i < 26; i++) {
            float run = now * (0.050f + 0.030f * dice(i, 91)) + dice(i, 92), u = run - Mth.floor(run);
            int life = Mth.floor(run);
            double g = (i + dice(life, i + 93)) * Math.PI / 13, d = 0.50 - 0.16 * u;
            Vec3 at = new Vec3(Math.cos(g), 0, Math.sin(g));
            double behind = at.dot(see); // (1 = beyond him)
            float show = aura * (float) (0.16 + 0.84 * Mth.clamp(behind * 0.8 + 0.45, 0, 1)) * Mth.sin((float) Math.PI * Math.min(1, u * 1.1f + 0.05f));
            if (show < 0.03f) continue;
            float l = 0.80f + 0.65f * dice(life, i + 94);
            Vec3 p = o.add(at.scale(d)).add(0, 0.02 + 1.45 * u, 0), w = new Vec3(-at.x * 0.18, 1, -at.z * 0.18).add(go.scale(-2.6)).normalize();
            GenosFire.along(GenosFire.JET, p, w.scale(l), 0.42f + 0.20f * dice(life, i + 95), dice(life, i + 96), 0, show, false);
        }
        GenosFire.facing(GenosFire.GLOW, o.add(see.scale(0.4)).add(0, 1.0, 0), 3.4f, 0, 0, 0, 0.26f * aura);
        GenosFire.facing(GenosFire.GLOW, o.add(0, 0.15, 0), 1.9f, 0, 0, 0, 0.30f * aura);
    }

    /** Small lightning, here and there on him. */
    private static void volts(LivingEntity a, float now, float aura, boolean first, float partial, float calm) {
        Vec3 o = a.getPosition(partial);
        for (int i = 0; i < (first ? 2 : 5); i++) {
            float run = now / 4 + i * 0.41f;
            int beat = Mth.floor(run);
            if (dice(beat, i + 110) > (first ? 0.22f : 0.42f)) continue;
            Vec3 p, w;
            if (first || i < 2) {
                if ((first || i % 2 == 1) && calm > 0.5f) continue;
                p = GenosFx.along(a, i % 2, 0.6f * dice(beat, i + 111));
                if (p == null) continue;
                w = new Vec3(dice(beat, i + 112) - 0.5, dice(beat, i + 113) - 0.35, dice(beat, i + 114) - 0.5).normalize().scale(first ? 0.30 : 0.60);
            } else {
                double g = dice(beat, i + 115) * Math.PI * 2, h = g + 0.9 + dice(beat, i + 116), y = 0.2 + 1.5 * dice(beat, i + 117);
                p = o.add(Math.cos(g) * 0.46, y, Math.sin(g) * 0.46);
                w = o.add(Math.cos(h) * 0.58, y + 0.9 * (dice(beat, i + 118) - 0.5), Math.sin(h) * 0.58).subtract(p);
            }
            GenosFire.along(GenosFire.VOLT, p, w, first ? 0.22f : 0.46f, dice(beat, i + 119), 0, aura * (first ? 0.7f : 1), false);
        }
    }

    /** Stones hanging in the air over the melted ground, till the stamp. */
    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || ALL.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        PoseStack ps = event.getPoseStack();
        Vec3 cam = event.getCamera().getPosition();
        boolean any = false;
        for (Run c : ALL.values()) {
            float t = c.t + event.getPartialTick();
            if (t < GREAT || c.ground.isAir()) continue;
            for (int i = 0; i < STONES; i++) {
                float from = GREAT + 9 * dice(i, 1), up = smooth((t - from) / 16), fall = Math.max(0, t - SLAM - 1);
                double g = i * 2.39996, d = 1.7 + 2.9 * dice(i, 2), high = (0.35 + 2.3 * dice(i, 3)) * up + 0.07 * Math.sin(t * 0.12 + i) * up - 0.045 * fall * fall;
                float size = 0.13f + 0.24f * dice(i, 4) * dice(i, 5);
                if (up <= 0 || high < -size) continue;
                Vec3 p = c.at.add(Math.cos(g) * d, high, Math.sin(g) * d);
                ps.pushPose();
                ps.translate(p.x - cam.x, p.y - cam.y, p.z - cam.z);
                ps.mulPose(Axis.YP.rotationDegrees(i * 47 + t * (2 * dice(i, 6) - 1) * 3));
                ps.mulPose(Axis.XP.rotationDegrees(i * 31 + t * (2 * dice(i, 7) - 1) * 4));
                ps.scale(size, size * 0.8f, size * 1.1f);
                ps.translate(-0.5, -0.5, -0.5);
                mc.getBlockRenderer().renderSingleBlock(c.ground, ps, buffers, LevelRenderer.getLightColor(mc.level, BlockPos.containing(p.x, p.y + 0.5, p.z)), OverlayTexture.NO_OVERLAY);
                ps.popPose();
                any = true;
            }
        }
        if (any) buffers.endBatch();
    }

    /** For himself: the line of the video under the picture. */
    @SubscribeEvent
    public static void onGui(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        Run c = mc.player == null ? null : ALL.get(mc.player.getId());
        if (c == null) return;
        SrUltFx.line(event.getGuiGraphics(), mc, c.t + event.getPartialTick(), 5, RAISE - 1, "film.bgblades.genos_ult", event.getWindow().getGuiScaledWidth(), event.getWindow().getGuiScaledHeight());
    }

    // ================================================================== numbers
    /** 0 before a, up to 1 at b, there till c, 0 again at d. */
    private static float bump(float t, float a, float b, float c, float d) {
        return Mth.clamp(Math.min((t - a) / (b - a), (d - t) / (d - c)), 0, 1);
    }

    private static float smooth(float u) {
        u = Mth.clamp(u, 0, 1);
        return u * u * (3 - 2 * u);
    }

    /** Always the same for the same two numbers, 0..1. */
    private static float dice(int a, int b) {
        int h = a * 374761393 + b * 668265263;
        h = (h ^ h >>> 13) * 1274126177;
        return ((h ^ h >>> 16) & 0xFFFF) / 65536f;
    }

    /** For the test run's log. */
    public static String debug(LivingEntity e) {
        Run c = ALL.get(e.getId());
        Glow g = GLOWS.get(e.getId());
        return "ult t=" + (c == null ? "-" : c.t) + (g == null ? " cold" : String.format(java.util.Locale.ROOT, " aura=%.2f fins=%.2f nozzles=%b", g.aura, g.fins, g.nozzles != null)) + " bits=" + GenosFire.count() + GenosFilm.debug();
    }
}
