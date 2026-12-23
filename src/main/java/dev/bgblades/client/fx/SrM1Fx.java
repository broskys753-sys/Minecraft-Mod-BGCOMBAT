package dev.bgblades.client.fx;

import dev.bgblades.BGBlades;
import dev.bgblades.client.animation.AnimationSystem;
import dev.bgblades.combat.CombatAction;
import dev.bgblades.combat.SeiranM1;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

import static dev.bgblades.client.fx.SrComboFx.*;

/**
 * Seiran's M1s on the client (0.67, after the user's second reference video): he walks up to the target and the target is
 * drawn at the distance of the tables of SeiranM1, and the effects: a white-hot burst of crystal that opens into a hollow
 * corona, brushed rings turning round the first blow, a stroke over his head with the flip, rays of light and white ink
 * for the last ones, dust hanging behind him. Textures: tools/srm1gen.py; the pieces are SrComboFx's.
 * Positions are in the pair's frame: x = his right, y = up, z = forward (from his feet).
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, value = Dist.CLIENT)
public final class SrM1Fx {
    private static final ResourceLocation BLAZE = SeiranFx.tex("sr_blaze"), BLAZE_B = SeiranFx.tex("sr_blaze_b"), CORONA = SeiranFx.tex("sr_corona"),
            CORONA_B = SeiranFx.tex("sr_corona_b"), SWIRL = SeiranFx.tex("sr_swirl"), SWIRL_B = SeiranFx.tex("sr_swirl_b"),
            WHITEINK = SeiranFx.tex("sr_whiteink"), RAY = SeiranFx.tex("sr_ray");
    private static final float[] BLUE = {0.10f, 0.42f, 0.85f}, WHITE = {1f, 1f, 1f};

    /** How big the effects of the M1s are drawn, and how many of the small bits are left (0.110, 0.111: the user's requests, a little less each time). */
    private static final float LESS = 0.74f, FEWER = 0.87f;

    private static final class Run {
        final int owner;
        final CombatAction action;
        final Vec3 origin;
        Vec3 fwd;
        double d0;
        int target, t;
        boolean landed;
        /** Where the M1 before this one left the target: it waits there for the next blow. */
        Vec3 left;

        Run(int owner, CombatAction action, Vec3 origin, Vec3 fwd) {
            this.owner = owner;
            this.action = action;
            this.origin = origin;
            this.fwd = fwd;
        }
    }

    private static final Map<Integer, Run> RUNS = new HashMap<>();

    private SrM1Fx() {}

    static boolean busy(int id) {
        return RUNS.containsKey(id);
    }

    /** An M1 starts: whoever is in front of him is the one he goes for. */
    static void start(ClientLevel level, LivingEntity a, CombatAction action) {
        Vec3 fwd = SeiranFx.fwd(a);
        Run run = new Run(a.getId(), action, a.position(), fwd);
        LivingEntity v = SeiranM1.find(a, fwd);
        run.target = -1;
        run.d0 = 1.1;
        if (v != null) {
            aim(run, a, v);
            Run before = RUNS.get(a.getId());
            if (before != null && before.landed && before.target == v.getId()) run.left = v.position();
        }
        RUNS.put(a.getId(), run);
    }

    private static void aim(Run run, LivingEntity a, Entity v) {
        Vec3 d = v.position().subtract(a.position()).multiply(1, 0, 1);
        run.target = v.getId();
        run.d0 = d.length();
        if (run.d0 > 0.3) run.fwd = d.normalize();
    }

    /** The server says a blow landed on 'target'. */
    static void landed(Entity attacker, Entity target, CombatAction action) {
        if (!(attacker instanceof LivingEntity a) || target == null) return;
        Run run = RUNS.get(a.getId());
        if (run == null || run.action != action || run.landed) return;
        if (run.target != target.getId()) aim(run, a, target);
        run.landed = true;
    }

    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || mc.isPaused()) return;
        if (mc.level == null) {
            RUNS.clear();
            return;
        }
        Iterator<Run> it = RUNS.values().iterator();
        while (it.hasNext()) {
            Run run = it.next();
            int t = ++run.t;
            SeiranFx.heat(run.owner);
            if (!(mc.level.getEntity(run.owner) instanceof LivingEntity a) || !a.isAlive() || t > SeiranM1.total(run.action)
                    || (t > 1 && AnimationSystem.current(a) != run.action)) {
                it.remove();
                continue;
            }
            LivingEntity v = run.target >= 0 && mc.level.getEntity(run.target) instanceof LivingEntity le && le.isAlive() ? le : null;
            place(mc, run, a, v, t);
            play(mc.level, run, a, v, t);
        }
    }

    /** He walks up to the target and on with it; once a blow has landed the target is drawn at its distance from him. */
    private static void place(Minecraft mc, Run run, LivingEntity a, LivingEntity v, int t) {
        if (v == null) return;
        if (a == mc.player) {
            double along = a.position().subtract(run.origin).dot(run.fwd);
            double step = Mth.clamp(SeiranM1.advance(run.action, run.d0, t + 1, v) - along, -0.2, 1.2);
            double gap = v.position().subtract(a.position()).multiply(1, 0, 1).dot(run.fwd), want = SeiranM1.distance(run.action, t + 1, v);
            // he never walks into it: before the blow it stands still, after it a wall may hold it
            if (step > 0) step = Mth.clamp(gap - want + (run.landed && run.action != CombatAction.NULL_M1_4_AIR ? 0.45 : 0.02), 0, step);
            double rise = a.getDeltaMovement().y;
            if (run.action == CombatAction.NULL_M1_4_AIR) {
                // 0.87: over the target for the turn, a block above its feet as the heel comes down, then down himself
                int end = t < 5 ? 5 : SeiranM1.HEEL;
                if (t < SeiranM1.HEEL) rise = Mth.clamp((v.getY() + (t < 5 ? 1.35 : 1.0) - a.getY()) / (end - t), -0.45, 0.5);
                else if (t < SeiranM1.HEEL + 2) rise = 0;
                else rise = Math.min(rise, -0.3);
                a.fallDistance = 0;
            }
            a.setDeltaMovement(run.fwd.x * step, rise, run.fwd.z * step);
            // while the camera is not the player vanilla does not send his position
            if (mc.getCameraEntity() != a) mc.player.connection.send(new net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.PosRot(
                    a.getX(), a.getY(), a.getZ(), a.getYRot(), a.getXRot(), a.onGround()));
        }
        if (!run.landed) {
            if (run.left != null && v != mc.player && v.position().subtract(run.left).horizontalDistanceSqr() < 4) v.setPos(run.left.x, v.getY(), run.left.z);
            return;
        }
        // (0.84: Null's kick has let it go: it flies where the server says)
        if (run.action == CombatAction.NULL_M1_4 && t > SeiranM1.FLING || run.action == CombatAction.NULL_M1_4_AIR) return;
        if (v != mc.player) {
            Vec3 to = a.position().add(run.fwd.scale(SeiranM1.distance(run.action, t, v)));
            Vec3 by = new Vec3(to.x - v.getX(), 0, to.z - v.getZ());
            if (by.lengthSqr() < 6 && mc.level.noCollision(v, v.getBoundingBox().move(by).deflate(1e-3))) v.setPos(to.x, v.getY(), to.z);
        }
    }

    private static long lastFrame;

    /** His view is drawn gently onto the target while he strikes (only when it is well off it). */
    @SubscribeEvent
    public static void onRenderTick(TickEvent.RenderTickEvent event) {
        if (event.phase != TickEvent.Phase.START) return;
        long now = System.nanoTime();
        float dt = Mth.clamp((now - lastFrame) / 1e9f, 0f, 0.1f);
        lastFrame = now;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.isPaused()) return;
        // none of the red of the hurt, as in the video
        SrComboFx.unred(mc.level);
        SrRushFx.unred(mc.level);
        SrCompassFx.unred(mc.level);
        SrDragonFx.unred(mc.level);
        SrAirFx.face(mc.level);
        SrPunishFx.unred(mc.level);
        SrRuinFx.unred(mc.level);
        SrLegsFx.unred(mc.level);
        SrNovaFx.unred(mc.level);
        NullComboFx.unred(mc.level);
        NullPullFx.unred(mc.level);
        NullShotFx.unred(mc.level);
        NullCounterFx.unred(mc.level);
        for (Run x : RUNS.values()) if (x.target >= 0 && mc.level.getEntity(x.target) instanceof LivingEntity v) v.hurtTime = 0;
        Run run = RUNS.get(mc.player.getId());
        if (run == null || run.target < 0) return;
        float want = (float) (Mth.atan2(run.fwd.z, run.fwd.x) * Mth.RAD_TO_DEG) - 90f, off = Mth.wrapDegrees(want - mc.player.getYRot());
        if (Math.abs(off) < 5f) return;
        float by = off * (1f - (float) Math.exp(-9f * dt));
        mc.player.setYRot(mc.player.getYRot() + by);
        mc.player.yRotO += by;
    }

    // ================================================================== the blows
    private static Vec3 at(Run c, LivingEntity a, double x, double y, double z) {
        return a.position().add(dir(c, x, y, z));
    }

    private static Vec3 dir(Run c, double x, double y, double z) {
        return new Vec3(-c.fwd.z * x + c.fwd.x * z, y, c.fwd.x * x + c.fwd.z * z);
    }

    private static void play(ClientLevel level, Run c, LivingEntity a, LivingEntity v, int t) {
        RandomSource r = level.random;
        double d = SeiranM1.distance(c.action, t, v);
        if (v == null) d = Math.min(d, 1.6);
        // in the first person the bursts are right before his eyes
        Minecraft mc = Minecraft.getInstance();
        float k = a == mc.player && mc.getCameraEntity() == a && mc.options.getCameraType().isFirstPerson() ? 0.6f * LESS : LESS;
        if (c.action.isNullM1()) {
            NullFx.m1(level, a, v, c.fwd, d, c.action, t);
            return;
        }
        switch (c.action) {
            case SR_M1_1 -> first(level, c, a, d, t, k, r);
            case SR_M1_2 -> second(level, c, a, d, t, k, r);
            case SR_M1_3 -> third(level, c, a, d, t, k, r);
            default -> fourth(level, c, a, d, t, k, r);
        }
    }

    /** The level right: the burst, then rings turning round the target inside a white blaze; they thin and go. */
    private static void first(ClientLevel level, Run c, LivingEntity a, double d, int t, float k, RandomSource r) {
        if (t == 1) {
            SeiranFx.sound(level, a.position(), SoundEvents.PLAYER_ATTACK_SWEEP, 0.6f, 1.3f);
            DustFx.step(level, a, c.fwd.scale(-1), 6);
        }
        Vec3 p = at(c, a, 0.1, 1.15, d - 0.25);
        if (t == 3) {
            burst(level, p, 1.05f * k, r);
            darts(r, p, c.fwd, 10, 1.2);
            // thin dark lines of speed through the fist
            BOLTS.add(new Bolt(at(c, a, 0.25, 1.2, -1.1), at(c, a, 0.15, 1.2, 0.5), 0.3f, RUSH, now() + 0.2f, 3f));
            ground(level, at(c, a, 0, 0, 0.1), c.fwd.scale(-1), 10);
            blow(level, a, 0.5f, 1.15f, false);
        }
        if (t == 4) {
            Vec3 m = at(c, a, 0, 1.15, d - 0.15);
            card(m, 1.5f * k, 2.5f * k, SWIRL, 0.6f, 7f, 1f, PLAIN, r.nextFloat() * 360, 0, false);
            card(m, 1.0f * k, 2.1f * k, SWIRL_B, 1.2f, 5f, 1f, PLAIN, r.nextFloat() * 360, 0, false);
            card(m, 2.4f * k, 2.9f * k, SWIRL_B, 2.5f, 7.5f, 0.8f, PLAIN, r.nextFloat() * 360, 0, false);
            card(m, 2.0f * k, 2.9f * k, HALO, 1.4f, 3.2f, 0.95f, PLAIN, r.nextFloat() * 360, 0, false);
        }
        if (t == 5) {
            // the white blaze round the rings
            Vec3 m = at(c, a, 0, 1.2, d - 0.1);
            for (int i = 0; i < 5; i++) {
                double g = Math.toRadians(-20 + 55 * i + r.nextInt(20));
                fan(m.add(dir(c, 0, Math.sin(g) * 0.75 * k, Math.cos(g) * 0.75 * k)), dir(c, 0.1, Math.sin(g), Math.cos(g)), (1.0f + 0.5f * r.nextFloat()) * k, 0.9f * k, 0.2f * i, 3f, WHITEINK);
            }
            SeiranFx.sound(level, p, SoundEvents.TRIDENT_RIPTIDE_1, 0.35f, 1.5f);
        }
        // a splash of ice off the ground between them
        if (t == 6) {
            fan(at(c, a, 0.1, 0.02, 0.75), dir(c, 0, 1, -0.3), 0.9f * k, 0.7f * k, 0f, 6f, SHARDS_B);
            for (int i = 0; i < 8; i++) SeiranFx.fleck(r, at(c, a, r.nextGaussian() * 0.5, 0.4 + r.nextDouble() * 1.4, d + r.nextGaussian() * 0.6));
        }
        if (t >= 3 && t <= 7) dust(c, a, r, 1);
    }

    /** The dive: a low burst, then a bigger one a step on, white specks and earth flying. */
    private static void second(ClientLevel level, Run c, LivingEntity a, double d, int t, float k, RandomSource r) {
        if (t == 1) {
            SeiranFx.sound(level, a.position(), SoundEvents.PLAYER_ATTACK_SWEEP, 0.7f, 0.9f);
            for (int i = 0; i < 3; i++)
                BOLTS.add(new Bolt(at(c, a, 0.3 - 0.3 * i, 0.9 - 0.15 * i, -1.2), at(c, a, 0.2 - 0.2 * i, 0.55, 0.9), 0.35f, GUST, now() + 0.3f * i, 4f));
        }
        if (t == 3) {
            Vec3 p = at(c, a, -0.05, 0.65, d - 0.15);
            card(p, 2.0f * k, 3.4f * k, NEEDLES, 0.2f, 2.2f, 0.9f, PLAIN, r.nextFloat() * 360, 0, false);
            burst(level, p, 0.95f * k, r);
            ground(level, at(c, a, 0, 0, d - 0.2), dir(c, 0, 1, 0), 16);
            blow(level, a, 0.55f, 1.1f, false);
        }
        if (t == 6) {
            Vec3 p = at(c, a, 0.1, 0.6, d + 0.1);
            burst(level, p, 1.15f * k, r);
            fan(p, dir(c, 0, 0.5, 1), 2.0f * k, 1.5f * k, 0.2f, 4f, SHARDS);
            fan(at(c, a, 0, 0.05, d), dir(c, 0.1, 1, 0.5), 1.6f * k, 1.4f * k, 0.6f, 4f, SHARDS_B);
            darts(r, p, dir(c, 0, 1, -0.2), 26, 2.2);
            ground(level, at(c, a, 0, 0, d), dir(c, 0, 1, 0), 26);
            DustFx.burst(level, at(c, a, 0, 0.3, d), dir(c, 0, 0.5, 1), SeiranFx.groundAt(level, a.position()), 8);
            blow(level, a, 0.9f, 0.95f, true);
        }
        if (t >= 2 && t <= 9) dust(c, a, r, t < 7 ? 2 : 1);
    }

    /** Up, over, and the leg's great stroke from behind him over the top and down on the target. */
    private static void third(ClientLevel level, Run c, LivingEntity a, double d, int t, float k, RandomSource r) {
        if (t == 2) {
            SeiranFx.sound(level, a.position(), SoundEvents.PLAYER_ATTACK_SWEEP, 0.6f, 0.8f);
            DustFx.step(level, a, c.fwd.scale(-1), 9);
        }
        if (t == 5) {
            Vec3 m = at(c, a, 0.12, 1.55, 0.35), x = dir(c, 0.04, 0, 1), y = dir(c, 0, 1, 0);
            slash(m, x, y, 1.35f * Math.max(k, 0.7f), 208, -200, 0.62f, 14, 0.3f, 4.6f);
            // the air it turns over, grey, farther out
            for (int i = 0; i < 2; i++)
                ARCS.add(new Arc(m, x, y, 1.95f + 0.22f * i, 2.1f + 0.25f * i, (float) Math.toRadians(215), (float) Math.toRadians(-245), 0.34f, (float) Math.toRadians(20), GUST,
                        GREY, 0.75f, now() + 1.1f + 0.5f * i, 7.5f, false));
            SeiranFx.sound(level, m, SoundEvents.PLAYER_ATTACK_SWEEP, 0.9f, 0.6f);
        }
        if (t == 8) {
            Vec3 p = at(c, a, 0.1, 1.1, d - 0.2);
            card(p, 2.0f * k, 3.8f * k, NEEDLES, 0.2f, 2.2f, 0.9f, PLAIN, r.nextFloat() * 360, 0, false);
            burst(level, p, 1.25f * k, r);
            fan(p, dir(c, 0, 0.9, 1), 2.0f * k, 1.4f * k, 0.5f, 4.5f, SHARDS);
            darts(r, p, dir(c, 0, 0.8, 1), 16, 1.6);
            blow(level, a, 0.95f, 0.9f, true);
        }
        if (t == 9) ground(level, at(c, a, 0, 0, 0.2), dir(c, 0, 1, 0), 18);
        if (t >= 2 && t <= 9) dust(c, a, r, 1);
    }

    /** The belly; three long blows with rays of light through them; the last right, with everything. */
    private static void fourth(ClientLevel level, Run c, LivingEntity a, double d, int t, float k, RandomSource r) {
        switch (t) {
            case 1 -> {
                SeiranFx.sound(level, a.position(), SoundEvents.PLAYER_ATTACK_SWEEP, 0.7f, 0.8f);
                // the fist comes round low from far behind him
                slash(at(c, a, 0.1, 0.95, 0.1), dir(c, 0, -0.16, 1), dir(c, 1, 0, 0), 1.35f * Math.max(k, 0.7f), 196, -190, 0.36f, 60, 0.6f, 5f);
            }
            case 3 -> {
                Vec3 p = at(c, a, 0.1, 0.95, d - 0.1);
                burst(level, p, 1.2f * k, r);
                fan(p, dir(c, 0, 1, 0.5), 1.9f * k, 1.2f * k, 0.6f, 4.5f, SHARDS);
                darts(r, p, dir(c, 0, 0.7, 1), 14, 1.6);
                ground(level, at(c, a, 0, 0, d), c.fwd, 10);
                blow(level, a, 0.8f, 1.0f, true);
            }
            case 8 -> {
                ray(c, a, -0.35, 1.45, -0.5, d + 1.3, 0.55f, 5f);
                card(at(c, a, -0.3, 1.45, 0.3), 0.5f, 0.32f, GLOW, 0f, 4f, 1f, new float[]{0.3f, 0.9f, 1f}, 0, 0, true);
                SeiranFx.sound(level, a.position(), SoundEvents.AMETHYST_BLOCK_CHIME, 0.9f, 1.6f);
            }
            case 10, 12, 14 -> {
                int i = (t - 10) / 2;
                Vec3 p = at(c, a, i == 1 ? 0.1 : -0.1, 1.2 - 0.08 * i, d * 0.72);
                burst(level, p, (1.0f + 0.08f * i) * k, r);
                for (int j = 0; j < 3; j++)
                    ray(c, a, r.nextGaussian() * 0.35, 0.45 + 0.45 * j + r.nextDouble() * 0.25, 0.4 + r.nextDouble() * 0.5, d + 1.6 + r.nextDouble(), 0.34f + 0.2f * r.nextFloat(), 3.6f);
                darts(r, p, c.fwd, 9, 1.3);
                blow(level, a, 0.5f + 0.08f * i, 1.2f - 0.06f * i, false);
                DustFx.step(level, a, c.fwd.scale(-1), 5);
            }
            case 15 -> {
                Vec3 p = at(c, a, 0.2, 1.05, 0.9);
                card(p, 0.5f * k, 0.95f * k, SWIRL_B, 0f, 5f, 1f, PLAIN, 0, 0, false);
                card(p.add(0, 0.35, 0), 0.4f * k, 0.8f * k, SWIRL, 0.6f, 4.5f, 1f, PLAIN, 90, 0, false);
                SeiranFx.sound(level, a.position(), SoundEvents.PLAYER_ATTACK_SWEEP, 0.8f, 0.6f);
            }
            case 17 -> last(level, c, a, d, k, r);
            case 18 -> {
                // what went through the target bursts behind it
                Vec3 q = at(c, a, 0, 1.15, d + 1.5);
                card(q, 1.6f * k, 3.4f * k, BLAZE_B, 0f, 2.6f, 1f, PLAIN, r.nextFloat() * 360, 0, false);
                card(q, 2.6f * k, 4.2f * k, CORONA, 1.4f, 4f, 0.95f, PLAIN, r.nextFloat() * 360, 0, false);
                fan(at(c, a, 0, 1.1, d + 0.5), dir(c, 0, 0.1, 1), 3.2f * k, 2.8f * k, 0f, 4.5f, SHARDS);
                fan(at(c, a, 0, 1.2, d), dir(c, 0, 1, 0.5), 2.8f * k, 2.0f * k, 0.3f, 5f, SHARDS_B);
            }
            default -> {}
        }
        // blue and violet flecks rising round him while he holds the pose
        if (t >= 17 && t <= 28) for (int i = 0; i < (t < 22 ? 7 : 3); i++)
            SeiranFx.fleck(r, at(c, a, r.nextGaussian() * 0.5, 0.5 + r.nextDouble() * 1.3, 0.2 + r.nextGaussian() * 0.6));
        // the target skidding away
        if (t >= 19 && t <= 25 && c.landed) ground(level, at(c, a, 0, 0, d - 0.3), c.fwd.scale(-1), 5);
        if (t >= 10 && t <= 20) dust(c, a, r, t >= 17 ? 2 : 1);
    }

    private static void last(ClientLevel level, Run c, LivingEntity a, double d, float k, RandomSource r) {
        Vec3 p = at(c, a, 0.1, 1.15, d - 0.35);
        card(p, 2.6f * k, 4.4f * k, NEEDLES, 0.2f, 2.4f, 0.95f, PLAIN, r.nextFloat() * 360, 0, false);
        burst(level, p, 1.35f * k, r);
        // white ink thrown back past him, and a little over the top
        fan(at(c, a, 0, 1.0, 0.5), dir(c, 0.15, 0.12, -1), 3.6f * k, 3.4f * k, 0f, 5.5f, WHITEINK);
        fan(at(c, a, 0, 0.9, 0.3), dir(c, -0.2, 0.75, -1), 2.6f * k, 2.0f * k, 0.5f, 5f, WHITEINK);
        fan(at(c, a, 0, 0.8, 0.4), dir(c, 0, -0.18, -1), 2.8f * k, 1.6f * k, 0.9f, 5f, WHITEINK);
        // hoops of white standing across the line of the blow, one after the other
        Vec3 x = dir(c, 1, 0, 0), y = dir(c, 0, 1, 0);
        for (int i = 0; i < 5; i++) {
            float rad = 1.25f + 0.28f * i;
            ARCS.add(new Arc(at(c, a, 0, 1.05, -0.25 + 0.42 * i), x, y, rad * k, rad * 1.35f * k, r.nextFloat() * 6.28f, 4.6f + r.nextFloat(), 0.24f, (float) Math.toRadians(68),
                    GUST, WHITE, 0.95f, now() + 0.3f + 0.35f * i, 5.5f + i, false));
        }
        for (int j = 0; j < 5; j++) ray(c, a, r.nextGaussian() * 0.5, 0.4 + 0.35 * j, 0.6, d + 2.6 + r.nextDouble(), 0.4f, 4f);
        ink(at(c, a, -0.6, 1.4, d + 0.3), 2.6f * k, 3.4f);
        darts(r, p, dir(c, 0, 0.3, 1), 28, 1.9);
        ground(level, at(c, a, 0, 0, 0.5), dir(c, 0, 1, 0), 34);
        DustFx.burst(level, at(c, a, 0, 0.4, 0), dir(c, 0, 0.2, -1), SeiranFx.groundAt(level, a.position()), 14);
        blow(level, a, 1.4f, 0.75f, true);
        SeiranFx.sound(level, p, SoundEvents.LIGHTNING_BOLT_IMPACT, 0.35f, 1.6f);
    }

    // ================================================================== what they are made of
    /** A hit: white-hot crystal for two ticks, then the hollow corona running out, a spark of blue left in the middle. */
    static void burst(ClientLevel level, Vec3 p, float k, RandomSource r) {
        float rot = r.nextFloat() * 360;
        boolean b = r.nextBoolean();
        card(p, 4.2f * k, 5.2f * k, GLOW, 0.2f, 6f, 0.5f, BLUE, 0, 0, true);
        if (SrFlame.ready()) {
            // 0.75: blue fire: the star, a ring of flame running out of it, flames thrown about
            card(p, 1.7f * k, 2.6f * k, b ? BLAZE : BLAZE_B, 0.2f, 6f, 1f, PLAIN, rot, 0, false);
            card(p, 1.5f * k, 2.9f * k, b ? CORONA : CORONA_B, 1.2f, 7.5f, 0.95f, PLAIN, rot + 50, 0, false);
            SrFlame.tufts(r, p, new Vec3(0, 1, 0), (int) (5 + 5 * k), 0.95f * k);
            return;
        }
        card(p, 1.2f * k, 2.9f * k, NEEDLES, 0.2f, 2.0f, 0.9f, PLAIN, rot + 20, 0, false);
        card(p, 1.5f * k, 2.35f * k, b ? BLAZE : BLAZE_B, 0.2f, 2.0f, 1f, PLAIN, rot, 0, false);
        card(p, 2.2f * k, 2.75f * k, b ? CORONA : CORONA_B, 1.7f, 2.2f, 1f, PLAIN, rot + 50, 0, false);
        card(p, 2.75f * k, 3.3f * k, b ? CORONA_B : CORONA, 3.2f, 3.0f, 0.85f, PLAIN, rot + 95, 0, false);
        card(p, 0.75f * k, 0.35f * k, b ? BLAZE_B : BLAZE, 1.8f, 3.4f, 1f, new float[]{0.55f, 0.9f, 1f}, rot, 0, false);
    }

    private static void darts(RandomSource r, Vec3 p, Vec3 dir, int n, double speed) {
        SrComboFx.darts(r, p, dir, Math.round(n * FEWER), speed);
    }

    private static void ground(ClientLevel level, Vec3 at, Vec3 dir, int n) {
        SrComboFx.ground(level, at, dir, Math.round(n * FEWER));
    }

    private static void ray(Run c, LivingEntity a, double x, double y, double z0, double z1, float width, float life) {
        BOLTS.add(new Bolt(at(c, a, x, y, z0), at(c, a, x * 1.1, y, z1), width * LESS, RAY, now() + 0.2f, life));
    }

    /** Dust left hanging low behind him. */
    private static void dust(Run c, LivingEntity a, RandomSource r, int n) {
        for (int i = 0; i < n; i++)
            card(at(c, a, r.nextGaussian() * 0.45, 0.3 + r.nextDouble() * 0.35, -0.5 + r.nextGaussian() * 0.5), 0.7f, 1.7f + r.nextFloat() * 0.6f, CLOUD, r.nextFloat(), 11 + r.nextInt(6),
                    0.42f, PLAIN, r.nextFloat() * 360, 0, false);
    }
}
