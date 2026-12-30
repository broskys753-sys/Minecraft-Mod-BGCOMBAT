package dev.bgblades.client.fx;

import dev.bgblades.BGBlades;
import dev.bgblades.client.animation.AnimationSystem;
import dev.bgblades.combat.CombatAction;
import dev.bgblades.combat.AkazaM1;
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
 * Akaza's M1s on the client (0.67, after the user's second reference video): he walks up to the target and the target is
 * drawn at the distance of the tables of AkazaM1, and the effects: since 0.112 the brush strokes and bursts of his Z (SrPunchFx),
 * with dust hanging behind him.
 * Positions are in the pair's frame: x = his right, y = up, z = forward (from his feet).
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, value = Dist.CLIENT)
public final class SrM1Fx {
    private static final ResourceLocation BLAZE = AkazaFx.tex("sr_blaze"), BLAZE_B = AkazaFx.tex("sr_blaze_b"), CORONA = AkazaFx.tex("sr_corona"),
            CORONA_B = AkazaFx.tex("sr_corona_b");
    private static final float[] BLUE = {0.10f, 0.42f, 0.85f};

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
        Vec3 fwd = AkazaFx.fwd(a);
        Run run = new Run(a.getId(), action, a.position(), fwd);
        LivingEntity v = AkazaM1.find(a, fwd, action);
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
            AkazaFx.heat(run.owner);
            if (!(mc.level.getEntity(run.owner) instanceof LivingEntity a) || !a.isAlive() || t > AkazaM1.total(run.action)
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
        if (v == null) {
            // 0.223: Genos' thrusters throw him forward with nobody there too
            double by = run.action.isGenosM1() && a == mc.player && a.onGround() ? AkazaM1.advance(run.action, 0, t + 1, null) - AkazaM1.advance(run.action, 0, t, null) : 0;
            if (by > 0.02) a.setDeltaMovement(run.fwd.x * by, a.getDeltaMovement().y, run.fwd.z * by);
            return;
        }
        if (a == mc.player) {
            double along = a.position().subtract(run.origin).dot(run.fwd);
            double step = Mth.clamp(AkazaM1.advance(run.action, run.d0, t + 1, v) - along, -0.2, 1.2);
            double gap = v.position().subtract(a.position()).multiply(1, 0, 1).dot(run.fwd), want = AkazaM1.distance(run.action, t + 1, v);
            // he never walks into it: before the blow it stands still, after it a wall may hold it
            if (step > 0) step = Mth.clamp(gap - want + (run.landed && run.action != CombatAction.GOJO_M1_4_AIR ? 0.45 : 0.02), 0, step);
            double rise = a.getDeltaMovement().y;
            if (run.action == CombatAction.GOJO_M1_4_AIR) {
                // 0.87: over the target for the turn, a block above its feet as the heel comes down, then down himself
                int end = t < 5 ? 5 : AkazaM1.HEEL;
                if (t < AkazaM1.HEEL) rise = Mth.clamp((v.getY() + (t < 5 ? 1.35 : 1.0) - a.getY()) / (end - t), -0.45, 0.5);
                else if (t < AkazaM1.HEEL + 2) rise = 0;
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
        // (0.84: Gojo's kick has let it go: it flies where the server says; 0.140: Akaza's last straight too)
        if (run.action == CombatAction.SR_M1_4 && t > AkazaM1.SR_FLING || run.action == CombatAction.MUICHIRO_M1_4 && t > AkazaM1.U_FLING || run.action == CombatAction.GENOS_M1_4 && t > AkazaM1.G_FLING || run.action == CombatAction.IGRIS_M1_4) return; // (0.147: it lies where it was beaten down)
        if (run.action == CombatAction.GOJO_M1_4 && t > AkazaM1.FLING || run.action == CombatAction.GOJO_M1_4_AIR) return;
        if (v != mc.player) {
            Vec3 to = a.position().add(run.fwd.scale(AkazaM1.distance(run.action, t, v)));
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
        SrAfterFx.unred(mc.level);
        SrCompassFx.unred(mc.level);
        SrDragonFx.unred(mc.level);
        SrAirFx.face(mc.level);
        SrPunishFx.unred(mc.level);
        SrRuinFx.unred(mc.level);
        SrLegsFx.unred(mc.level);
        SrNovaFx.unred(mc.level);
        GojoComboFx.unred(mc.level);
        GenosRushFx.unred(mc.level);
        GenosBlazeFx.unred(mc.level);
        GenosGrabFx.unred(mc.level);
        GenosKickFx.unred(mc.level);
        GojoPullFx.unred(mc.level);
        GojoRedFx.unred(mc.level);
        GojoShotFx.face(mc.level);
        GenosShotFx.face(mc.level);
        GenosCannonFx.face(mc.level);
        GenosFurnaceFx.face(mc.level);
        GenosFlyFx.face(mc.level);
        GojoBlueFx.face(mc.level);
        GojoPurpleFx.face(mc.level);
        LegsOnly.unred(mc.level);
        GojoCounterFx.unred(mc.level);
        for (Run x : RUNS.values()) if (x.target >= 0 && mc.level.getEntity(x.target) instanceof LivingEntity v) v.hurtTime = 0;
        MuichiroFx.unred(mc.level);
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
        double d = AkazaM1.distance(c.action, t, v);
        if (v == null) d = Math.min(d, 1.6);
        // in the first person the bursts are right before his eyes
        Minecraft mc = Minecraft.getInstance();
        float k = a == mc.player && mc.getCameraEntity() == a && mc.options.getCameraType().isFirstPerson() ? 0.6f : 1f;
        if (c.action.isMuichiroM1()) {
            MuichiroFx.m1(level, a, v, c.fwd, c.action, t);
            return;
        }
        if (c.action.isGenosM1()) {
            GenosFx.m1(level, a, v, c.fwd, d, c.action, t);
            return;
        }
        if (c.action.isIgrisM1()) {
            IgrisFx.m1(level, a, v, c.fwd, d, c.action, t);
            return;
        }
        if (c.action.isGojoM1()) {
            GojoFx.m1(level, a, v, c.fwd, d, c.action, t);
            return;
        }
        double dist = d;
        SrPunchFx.normal(k, a.getY(), () -> energy(c, a, v, dist, t));
        switch (c.action) {
            case SR_M1_1 -> first(level, c, a, t, r);
            case SR_M1_2 -> second(level, c, a, d, t, r);
            case SR_M1_3 -> third(level, c, a, t, r);
            default -> fourth(level, c, a, d, t, r);
        }
    }

    /** 0.112: the energy of every blow in the brush of the Z (the user's request): a stroke that sets out a moment before the blow and a burst where it lands. */
    private static void energy(Run c, LivingEntity a, LivingEntity v, double d, int t) {
        // (a stroke stays where it is made and he is still walking up: it is drawn round where he will strike from)
        int hit = c.action == CombatAction.SR_M1_1 || c.action == CombatAction.SR_M1_4 && t < 3 ? 3 : c.action == CombatAction.SR_M1_2 ? t < 3 ? 3 : 6 : c.action == CombatAction.SR_M1_3 ? 8 : 17;
        double on = v == null || t >= hit ? 0 : Mth.clamp(AkazaM1.advance(c.action, c.d0, hit, v) - a.position().subtract(c.origin).dot(c.fwd), 0, 2.5);
        Vec3 up = dir(c, 0, 1, 0);
        switch (c.action) {
            case SR_M1_1 -> {
                // the right, level, round from behind him
                if (t == 1) SrPunchFx.swing(at(c, a, 0, 1.05, 0.25 + on), dir(c, -0.05, 0.12, 1), dir(c, 1, -0.20, 0), 2.1, 190, -212, 1.9, 0.5f, 10);
                if (t == 3) SrPunchFx.impact(at(c, a, 0.1, 1.15, d + 0.1), 5.0, c.fwd, 16, 0);
                if (t == 4) SrPunchFx.smoke(at(c, a, 0, 1.15, d), dir(c, 1, 0, 0.2), up, 1.25, 30, 310, 1.2, 0.3f, 9);
            }
            case SR_M1_2 -> {
                // the dive, low and straight, then up from under it
                if (t == 2) SrPunchFx.thrust(at(c, a, 0.25, 0.75, on - 1.5), at(c, a, 0, 0.65, d + 1.2), 1.6, 0, 8);
                if (t == 3) SrPunchFx.impact(at(c, a, 0.05, 0.70, d + 0.1), 4.0, c.fwd, 12, 0);
                if (t == 4) SrPunchFx.swing(at(c, a, 0.1, 1.15, d - 0.6 + on), dir(c, 0.1, 0, 1), dir(c, 0.15, 1, 0), 1.8, 190, 225, 1.9, 0.6f, 10);
                if (t == 6) SrPunchFx.impact(at(c, a, 0.1, 0.95, d + 0.2), 5.6, dir(c, 0, 0.8, 0.6), 22, 0);
            }
            case SR_M1_3 -> {
                // the leg over the top
                if (t == 5) SrPunchFx.swing(at(c, a, 0.12, 1.40, 0.40 + on), dir(c, 0.04, 0, 1), up, 2.0, 215, -238, 2.1, 0.2f, 12);
                if (t == 8) SrPunchFx.impact(at(c, a, 0.1, 1.05, d + 0.1), 5.8, dir(c, 0, 0.8, 1), 22, 0);
                if (t == 9) SrPunchFx.smoke(at(c, a, 0, 1.0, 0.5), dir(c, 0, 0, 1), up, 1.7, 40, -200, 1.2, 0, 9);
            }
            default -> {
                // the belly, low from far behind him
                if (t == 1) SrPunchFx.swing(at(c, a, 0, 0.85, 0.30 + on), dir(c, -0.05, 0.10, 1), dir(c, 1, -0.26, 0), 2.2, 192, -215, 1.9, 0.4f, 10);
                if (t == 3) SrPunchFx.impact(at(c, a, 0.1, 0.95, d + 0.1), 5.0, dir(c, 0, 0.4, 1), 16, 0);
                if (t == 6) SrPunchFx.smoke(at(c, a, 0, 1.0, 0.1), dir(c, 0.2, 0, 1), up, 1.2, 60, 300, 1.3, 0, 8);
                // three long ones straight through
                for (int i = 0; i < 3; i++) if (t == 9 + 2 * i) {
                    double x = i == 1 ? 0.25 : -0.25, y = 1.35 - 0.18 * i;
                    SrPunchFx.thrust(at(c, a, x, y, -1.4), at(c, a, x * 0.3, y, d + 1.7), 1.6, 0.3f, 8);
                    SrPunchFx.impact(at(c, a, x * 0.3, y, d + 0.3), 3.8 + 0.3 * i, c.fwd, 10, 1);
                }
                // the last right, with everything
                if (t == 15) SrPunchFx.swing(at(c, a, 0, 0.95, 0.7 + on), dir(c, -0.05, 0.18, 1), dir(c, 1, -0.32, 0), 2.7, 195, -222, 2.5, 0.4f, 14);
                if (t == 17) SrPunchFx.impact(at(c, a, 0, 1.20, d + 0.4), 7.8, c.fwd, 38, 0);
                if (t == 18) SrPunchFx.swing(at(c, a, 0, 1.0, 0.7), dir(c, 0.10, -0.26, 1), dir(c, 0.55, 0.60, 0), 2.4, 215, -235, 1.7, 0.3f, 12);
                if (t == 21) SrPunchFx.smoke(at(c, a, 0, 1.05, 0.4), dir(c, 0.1, -0.12, 1), dir(c, -0.6, 0.38, 0), 2.0, -45, 230, 1.3, 0, 12);
            }
        }
    }

    // ---- what is heard and felt, and the earth
    private static void first(ClientLevel level, Run c, LivingEntity a, int t, RandomSource r) {
        if (t == 1) {
            AkazaFx.sound(level, a.position(), SoundEvents.PLAYER_ATTACK_SWEEP, 0.6f, 1.3f);
            DustFx.step(level, a, c.fwd.scale(-1), 6);
        }
        if (t == 3) {
            ground(level, at(c, a, 0, 0, 0.1), c.fwd.scale(-1), 9);
            blow(level, a, 0.5f, 1.15f, false);
        }
        if (t == 5) AkazaFx.sound(level, a.position(), SoundEvents.TRIDENT_RIPTIDE_1, 0.35f, 1.5f);
        if (t >= 3 && t <= 7) dust(c, a, r, 1);
    }

    private static void second(ClientLevel level, Run c, LivingEntity a, double d, int t, RandomSource r) {
        if (t == 1) AkazaFx.sound(level, a.position(), SoundEvents.PLAYER_ATTACK_SWEEP, 0.7f, 0.9f);
        if (t == 3) {
            ground(level, at(c, a, 0, 0, d - 0.2), dir(c, 0, 1, 0), 14);
            blow(level, a, 0.55f, 1.1f, false);
        }
        if (t == 6) {
            ground(level, at(c, a, 0, 0, d), dir(c, 0, 1, 0), 22);
            DustFx.burst(level, at(c, a, 0, 0.3, d), dir(c, 0, 0.5, 1), AkazaFx.groundAt(level, a.position()), 7);
            blow(level, a, 0.9f, 0.95f, true);
        }
        if (t >= 2 && t <= 9) dust(c, a, r, 1);
    }

    private static void third(ClientLevel level, Run c, LivingEntity a, int t, RandomSource r) {
        if (t == 2) {
            AkazaFx.sound(level, a.position(), SoundEvents.PLAYER_ATTACK_SWEEP, 0.6f, 0.8f);
            DustFx.step(level, a, c.fwd.scale(-1), 9);
        }
        if (t == 5) AkazaFx.sound(level, at(c, a, 0.12, 1.55, 0.35), SoundEvents.PLAYER_ATTACK_SWEEP, 0.9f, 0.6f);
        if (t == 8) blow(level, a, 0.95f, 0.9f, true);
        if (t == 9) ground(level, at(c, a, 0, 0, 0.2), dir(c, 0, 1, 0), 16);
        if (t >= 2 && t <= 9) dust(c, a, r, 1);
    }

    private static void fourth(ClientLevel level, Run c, LivingEntity a, double d, int t, RandomSource r) {
        switch (t) {
            case 1 -> AkazaFx.sound(level, a.position(), SoundEvents.PLAYER_ATTACK_SWEEP, 0.7f, 0.8f);
            case 3 -> {
                ground(level, at(c, a, 0, 0, d), c.fwd, 9);
                blow(level, a, 0.8f, 1.0f, true);
            }
            case 8 -> AkazaFx.sound(level, a.position(), SoundEvents.AMETHYST_BLOCK_CHIME, 0.9f, 1.6f);
            case 10, 12, 14 -> {
                int i = (t - 10) / 2;
                blow(level, a, 0.5f + 0.08f * i, 1.2f - 0.06f * i, false);
                DustFx.step(level, a, c.fwd.scale(-1), 5);
            }
            case 15 -> AkazaFx.sound(level, a.position(), SoundEvents.PLAYER_ATTACK_SWEEP, 0.8f, 0.6f);
            case 17 -> {
                ground(level, at(c, a, 0, 0, 0.5), dir(c, 0, 1, 0), 30);
                DustFx.burst(level, at(c, a, 0, 0.4, 0), dir(c, 0, 0.2, -1), AkazaFx.groundAt(level, a.position()), 12);
                blow(level, a, 1.4f, 0.75f, true);
                AkazaFx.sound(level, at(c, a, 0, 1.15, d), SoundEvents.LIGHTNING_BOLT_IMPACT, 0.35f, 1.6f);
            }
            default -> {}
        }
        if (t >= 10 && t <= 20) dust(c, a, r, 1);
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

    /** Dust left hanging low behind him. */
    private static void dust(Run c, LivingEntity a, RandomSource r, int n) {
        for (int i = 0; i < n; i++)
            card(at(c, a, r.nextGaussian() * 0.45, 0.3 + r.nextDouble() * 0.35, -0.5 + r.nextGaussian() * 0.5), 0.7f, 1.7f + r.nextFloat() * 0.6f, CLOUD, r.nextFloat(), 11 + r.nextInt(6),
                    0.42f, PLAIN, r.nextFloat() * 360, 0, false);
    }
}
