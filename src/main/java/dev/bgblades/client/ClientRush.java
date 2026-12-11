package dev.bgblades.client;

import dev.bgblades.BGBlades;
import dev.bgblades.client.animation.AnimationSystem;
import dev.bgblades.client.fx.BladeFx;
import dev.bgblades.client.fx.BloodScreen;
import dev.bgblades.client.fx.BloodStains;
import dev.bgblades.client.fx.EffectsManager;
import dev.bgblades.combat.CombatAction;
import dev.bgblades.combat.RushSystem;
import dev.bgblades.config.CombatConfig;
import dev.bgblades.network.NetworkManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * Ability 3 - impale rush, on the clients: the stance, the rush along the look (the local player's movement, with
 * vanilla physics), the black trail behind the runner, the catch and the blood, the body held on the blade (its
 * impaled animation), and the throw. The local client also reports the catch: its blade meeting a body.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, value = Dist.CLIENT)
public final class ClientRush {
    private static final class State {
        int phase = RushSystem.START;
        int targetId = -1;
        /** The local runner has reported a body this rush (once: the server answers, or ignores it). */
        boolean reported;
        long since;
        Vec3 fwd = new Vec3(0, 0, 1);
    }

    private static final Map<Integer, State> STATES = new HashMap<>();
    private static long ticks;
    private static long readyAt;
    private static int cooldownTotal = 1;

    private ClientRush() {}

    /** Any part of the rush is on (the stance, the run, the catch, the throw). */
    public static boolean isBusy(Entity e) {
        return e != null && STATES.containsKey(e.getId());
    }

    /** The body held on the blade: nothing moves it but the blade. */
    public static boolean isHeld(Entity e) {
        if (e == null) return false;
        for (State s : STATES.values())
            if (s.targetId == e.getId() && (s.phase == RushSystem.CATCH || s.phase == RushSystem.SHAKE
                    || s.phase == RushSystem.F_GRAB || s.phase == RushSystem.F_SLASH)) return true;
        return false;
    }

    /** The final's still parts (the blade drawn in, the hold, the cut, the blade out): the runner stands still. */
    public static boolean isLocked(Entity e) {
        if (e == null) return false;
        State s = STATES.get(e.getId());
        return s != null && s.phase >= RushSystem.F_SHEATHE && s.phase != RushSystem.F_DASH;
    }

    /** How far the left blade is out (0..1): drawn into the forearm for the final, out again at the end. */
    public static float leftBlade(Entity e, float partial) {
        State s = STATES.get(e.getId());
        if (s == null) return 1f;
        float age = ticks - s.since + partial;
        return switch (s.phase) {
            case RushSystem.F_SHEATHE -> 1f - Mth.clamp((age - 1f) / 5f, 0f, 1f);
            case RushSystem.F_DASH, RushSystem.F_GRAB, RushSystem.F_SLASH, RushSystem.F_CUT -> 0f;
            case RushSystem.F_REARM -> Mth.clamp((age - 4f) / 6f, 0f, 1f);
            default -> 1f;
        };
    }

    /** The local player is running (before and after the catch): the rush drives the movement. */
    public static boolean isRunning(Entity e) {
        if (e == null) return false;
        State s = STATES.get(e.getId());
        return s != null && (s.phase == RushSystem.RUN || s.phase == RushSystem.CATCH || s.phase == RushSystem.F_DASH);
    }

    /** Test log: the rush phase this entity is in (-1 = none). */
    public static int phaseOf(Entity e) {
        State s = e == null ? null : STATES.get(e.getId());
        return s == null ? -1 : s.phase;
    }

    public static void resetCooldown() {
        readyAt = 0;
    }

    public static int cooldownLeft() {
        return (int) Math.max(0, readyAt - ticks);
    }

    public static float cooldownFraction() {
        return Mth.clamp(cooldownLeft() / (float) Math.max(1, cooldownTotal), 0f, 1f);
    }

    private static void sound(ClientLevel level, Vec3 at, SoundEvent s, float vol, float pitch) {
        level.playLocalSound(at.x, at.y, at.z, s, SoundSource.PLAYERS, vol, pitch, false);
    }

    /** The way the body faces, flat. */
    private static Vec3 facing(float yawDeg) {
        float yaw = yawDeg * Mth.DEG_TO_RAD;
        return new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw));
    }

    private static Vec3 chest(Entity t) {
        return t.position().add(0, t.getBbHeight() * 0.6, 0);
    }

    // ================================================================== messages
    public static void onMessage(NetworkManager.RushMsg m) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;
        Entity attacker = level.getEntity(m.attackerId());
        Entity target = m.targetId() >= 0 ? level.getEntity(m.targetId()) : null;
        if (attacker == mc.player) {
            readyAt = ticks + m.cooldown();
            if (m.phase() == RushSystem.START) cooldownTotal = Math.max(1, m.cooldown());
        }
        if (m.phase() == RushSystem.END) {
            STATES.remove(m.attackerId());
            // the goring sprint off (cut short: stunned, or the rush ended without the shake)
            if (attacker instanceof LivingEntity a && AnimationSystem.current(a) == CombatAction.RUSH_RUN) AnimationSystem.stopAction(a);
            return;
        }
        State s = STATES.computeIfAbsent(m.attackerId(), k -> new State());
        s.phase = m.phase();
        s.since = ticks;
        if (m.phase() == RushSystem.START) {
            s.fwd = new Vec3(m.dx(), m.dy(), m.dz());
            s.targetId = -1;
            s.reported = false;
        }
        if (target != null) s.targetId = target.getId();
        if (!(attacker instanceof LivingEntity a)) return;
        switch (m.phase()) {
            case RushSystem.START -> {
                sound(level, a.position(), SoundEvents.ARMOR_EQUIP_IRON, 0.8f, 0.6f);
                sound(level, a.position(), SoundEvents.SLIME_SQUISH_SMALL, 0.8f, 0.6f);
            }
            case RushSystem.RUN -> {
                sound(level, a.position(), SoundEvents.PLAYER_ATTACK_SWEEP, 0.9f, 0.5f);
                if (a instanceof Player) AnimationSystem.playAction(a, CombatAction.RUSH_RUN);
            }
            case RushSystem.CATCH -> {
                if (target instanceof LivingEntity t) {
                    Vec3 c = chest(t);
                    BladeFx.spray(level, c, s.fwd.add(0, 0.2, 0).normalize(), 18, 0.28);
                    BladeFx.bleed(level, c, 6);
                    // the head blade goes in: a flash, sparks out of the back
                    dev.bgblades.client.fx.PhotonFx.flash(c, 1.1f);
                    dev.bgblades.client.fx.PhotonFx.sparks(c, s.fwd.add(0, 0.2, 0), true);
                    sound(level, c, SoundEvents.TRIDENT_HIT, 1.0f, 0.7f);
                    sound(level, c, SoundEvents.SLIME_SQUISH, 0.8f, 0.6f);
                    if (t instanceof Player) AnimationSystem.playAction(t, CombatAction.RUSH_IMPALED);
                    if (t == mc.player) BloodScreen.splash(0.5f);
                }
            }
            case RushSystem.SHAKE -> {
                sound(level, a.position(), SoundEvents.PLAYER_ATTACK_KNOCKBACK, 0.9f, 0.7f);
                // the feet dug in: the run stops in a short skid instead of sliding on
                if (a == mc.player) a.setDeltaMovement(a.getDeltaMovement().multiply(0.25, 1, 0.25));
            }
            case RushSystem.F_SHEATHE -> BladeFx.sheatheSound(level, a, false);
            case RushSystem.F_DASH -> {
                dev.bgblades.client.fx.PhotonFx.dark(a.position().add(0, a.getBbHeight() * 0.5, 0), 0.8f);
                sound(level, a.position(), SoundEvents.PLAYER_ATTACK_SWEEP, 1.0f, 1.4f);
                sound(level, a.position(), SoundEvents.ENDER_DRAGON_FLAP, 0.6f, 1.8f);
            }
            case RushSystem.F_GRAB -> {
                if (target instanceof LivingEntity t) {
                    sound(level, chest(t), SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1.0f, 0.6f);
                    sound(level, chest(t), SoundEvents.PLAYER_HURT, 0.7f, 0.6f);
                    BladeFx.bleed(level, chest(t), 4);
                    if (t instanceof Player) AnimationSystem.playAction(t, CombatAction.IMPALED);
                    if (t == mc.player) EffectsManager.shakeHard(0.4f, 5);
                }
                if (a == mc.player && target != null) faceTowards(mc.player, target);
            }
            case RushSystem.F_SLASH -> {
                sound(level, a.position(), SoundEvents.PLAYER_ATTACK_SWEEP, 1.0f, 0.45f);
                // the right blade leaves its cut trail through the rising swing
                dev.bgblades.client.fx.SlashFx.arm(a, CombatAction.RUSH_UPCUT);
            }
            case RushSystem.F_CUT -> {
                if (target instanceof LivingEntity t) cutInTwo(mc, level, a, t);
            }
            case RushSystem.F_REARM -> {
                sound(level, a.position(), SoundEvents.ARMOR_EQUIP_NETHERITE, 0.9f, 0.7f);
                sound(level, a.position(), SoundEvents.SLIME_SQUISH_SMALL, 0.8f, 0.6f);
                BladeFx.bleed(level, a.position().add(0, a.getBbHeight() * 0.6, 0), 3);
            }
            case RushSystem.THROW -> {
                if (target != null) dev.bgblades.client.fx.PhotonFx.shockwave(target.position().add(0, target.getBbHeight() * 0.5, 0), s.fwd, 1.6);
                sound(level, a.position(), SoundEvents.PLAYER_ATTACK_SWEEP, 1.0f, 0.55f);
                sound(level, a.position(), SoundEvents.PLAYER_ATTACK_STRONG, 0.8f, 0.7f);
                if (target instanceof LivingEntity t && t == mc.player) EffectsManager.shakeHard(0.6f, 6);
            }
            default -> {
            }
        }
    }

    // ================================================================== tick
    public static void tick(Minecraft mc) {
        ClientLevel level = mc.level;
        if (level == null) {
            clear();
            return;
        }
        ticks++;
        CombatConfig cfg = CombatConfig.get();
        Iterator<Map.Entry<Integer, State>> it = STATES.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Integer, State> en = it.next();
            State s = en.getValue();
            Entity ae = level.getEntity(en.getKey());
            if (!(ae instanceof LivingEntity a) || ticks - s.since > 20L * (cfg.rushRunTicks + cfg.rushShakeTicks + 40)) {
                it.remove();
                continue;
            }
            if (s.phase == RushSystem.RUN || s.phase == RushSystem.CATCH) {
                trail(level, a);
                if (a == mc.player) drive(mc, a, s, cfg);
            }
            Entity te = s.targetId >= 0 ? level.getEntity(s.targetId) : null;
            if (te instanceof LivingEntity t && (s.phase == RushSystem.CATCH || s.phase == RushSystem.SHAKE)) {
                if ((ticks - s.since) % 3 == 0) BladeFx.bleed(level, chest(t), 1);
                if (t != mc.player) place(a, t, s, cfg);
            }
            // the final: the dash to the body, held by the throat, standing still for the rest
            if (te instanceof LivingEntity t && (s.phase == RushSystem.F_GRAB || s.phase == RushSystem.F_SLASH)) {
                if (t != mc.player) placeNeck(a, t, cfg);
                if ((ticks - s.since) % 5 == 0) BladeFx.bleed(level, chest(t), 1);
            }
            if (a == mc.player) {
                if (s.phase == RushSystem.F_DASH && te instanceof LivingEntity t) dashTo(mc.player, t, cfg);
                else if (isLocked(a)) {
                    Vec3 v = a.getDeltaMovement();
                    a.setDeltaMovement(0, Math.min(v.y, 0), 0);
                }
            }
            if (s.phase == RushSystem.F_DASH) trail(level, a);
        }
    }

    private static final net.minecraft.core.particles.DustParticleOptions INK =
            new net.minecraft.core.particles.DustParticleOptions(new org.joml.Vector3f(0.02f, 0.02f, 0.025f), 1.6f);
    private static final net.minecraft.core.particles.DustParticleOptions INK_BIG =
            new net.minecraft.core.particles.DustParticleOptions(new org.joml.Vector3f(0.0f, 0.0f, 0.0f), 2.6f);

    /**
     * The black trail: a continuous streak of black dust filling the stretch the runner covered this tick, the height
     * of his body (thicker at the trunk), with a little dark smoke rising from it.
     */
    private static void trail(ClientLevel level, LivingEntity a) {
        // the smoke ribbon (RushTrailFx) and, for body, a few black motes thrown off it
        dev.bgblades.client.fx.RushTrailFx.push(a);
        Vec3 now = a.position(), was = new Vec3(a.xo, a.yo, a.zo);
        double h = a.getBbHeight();
        for (int i = 0; i < 2; i++) {
            Vec3 p = was.lerp(now, level.random.nextDouble());
            level.addParticle(INK, p.x + (level.random.nextDouble() - 0.5) * 0.5, p.y + h * (0.1 + 0.8 * level.random.nextDouble()),
                    p.z + (level.random.nextDouble() - 0.5) * 0.5, 0, 0.01, 0);
        }
        if (level.random.nextInt(2) == 0) dev.bgblades.client.fx.PhotonFx.mote(was.add(0, h * 0.5, 0));
    }

    /**
     * Head yaw (degrees, + = left) of rush_shake by tick: the body on the blade is swung with the head, and leaves it
     * at the throw (t5).
     */
    private static final float[] SHAKE_YAW = {0f, 20f, 38f, -2f, -42f, -24f};

    private static float shakeYaw(float t) {
        if (t <= 0) return 0f;
        if (t >= SHAKE_YAW.length - 1) return SHAKE_YAW[SHAKE_YAW.length - 1];
        int i = (int) t;
        return Mth.lerp(t - i, SHAKE_YAW[i], SHAKE_YAW[i + 1]);
    }

    /** Where the blade holds the body, for the runner at (x, z) facing yaw, tick t of the phase. */
    private static Vec3 holdSpot(double x, double y, double z, float yaw, float shakeT, boolean shaking, CombatConfig cfg) {
        Vec3 f = facing(yaw);
        if (shaking) {
            float hy = shakeYaw(shakeT) * Mth.DEG_TO_RAD;
            Vec3 left = new Vec3(f.z, 0, -f.x); // facing (-sin, cos) -> left (cos, sin)
            f = f.scale(Mth.cos(hy)).add(left.scale(Mth.sin(hy)));
        }
        return new Vec3(x, y, z).add(f.scale(cfg.rushHoldForward)).add(0, cfg.rushHoldLift, 0);
    }

    /**
     * The body on the blade, placed on this client from the runner's own positions (this tick and the last, so it is
     * drawn interpolated with him): the server's hold lags the runner by the ping, which would leave it behind the head.
     */
    private static void place(LivingEntity a, LivingEntity t, State s, CombatConfig cfg) {
        boolean shaking = s.phase == RushSystem.SHAKE;
        float st = ticks - s.since;
        Vec3 now = holdSpot(a.getX(), a.getY(), a.getZ(), a.getYRot(), st, shaking, cfg);
        Vec3 then = holdSpot(a.xo, a.yo, a.zo, a.yRotO, st - 1, shaking, cfg);
        t.setPos(now.x, now.y, now.z);
        t.xo = t.xOld = then.x;
        t.yo = t.yOld = then.y;
        t.zo = t.zOld = then.z;
        t.setDeltaMovement(Vec3.ZERO);
        // facing the runner
        float yaw = (float) (Mth.atan2(a.getZ() - now.z, a.getX() - now.x) * Mth.RAD_TO_DEG) - 90f;
        t.setYRot(yaw);
        t.yRotO = yaw;
        t.yBodyRot = t.yBodyRotO = yaw;
        t.yHeadRot = t.yHeadRotO = yaw;
    }

    /** Held by the throat, drawn on this client from the runner's own positions (no lag behind the hand). */
    private static void placeNeck(LivingEntity a, LivingEntity t, CombatConfig cfg) {
        Vec3 now = neckSpot(a.getX(), a.getY(), a.getZ(), a.getYRot(), cfg);
        Vec3 then = neckSpot(a.xo, a.yo, a.zo, a.yRotO, cfg);
        t.setPos(now.x, now.y, now.z);
        t.xo = t.xOld = then.x;
        t.yo = t.yOld = then.y;
        t.zo = t.zOld = then.z;
        t.setDeltaMovement(Vec3.ZERO);
        float yaw = (float) (Mth.atan2(a.getZ() - now.z, a.getX() - now.x) * Mth.RAD_TO_DEG) - 90f;
        t.setYRot(yaw);
        t.yRotO = yaw;
        t.yBodyRot = t.yBodyRotO = yaw;
        t.yHeadRot = t.yHeadRotO = yaw;
    }

    private static Vec3 neckSpot(double x, double y, double z, float yaw, CombatConfig cfg) {
        Vec3 f = facing(yaw), left = new Vec3(f.z, 0, -f.x);
        return new Vec3(x, y, z).add(f.scale(cfg.rushFinalHoldForward)).add(left.scale(0.22)).add(0, cfg.rushFinalHoldLift, 0);
    }

    private static void faceTowards(LocalPlayer p, Entity t) {
        float yaw = (float) (Mth.atan2(t.getZ() - p.getZ(), t.getX() - p.getX()) * Mth.RAD_TO_DEG) - 90f;
        p.setYRot(yaw);
        p.yRotO = yaw;
        p.setYHeadRot(yaw);
        p.yBodyRot = yaw;
    }

    /** The final's dash: straight at the body, turned to it, stopping a hand's reach short. */
    private static void dashTo(LocalPlayer p, LivingEntity t, CombatConfig cfg) {
        Vec3 to = new Vec3(t.getX() - p.getX(), 0, t.getZ() - p.getZ());
        double d = to.length();
        if (d > 1e-4) faceTowards(p, t);
        double go = Math.max(0, Math.min(cfg.rushFinalDashSpeed, d - cfg.rushFinalHoldForward));
        Vec3 v = d > 1e-4 ? to.scale(go / d) : Vec3.ZERO;
        p.setDeltaMovement(v.x, p.getDeltaMovement().y, v.z);
        if (p.horizontalCollision && p.onGround()) p.jumpFromGround();
    }

    /** The rising cut through the held body: it falls apart in two halves, left and right, in a burst of blood. */
    private static void cutInTwo(Minecraft mc, ClientLevel level, LivingEntity a, LivingEntity t) {
        float rad = a.getYRot() * Mth.DEG_TO_RAD;
        Vec3 f = facing(a.getYRot());
        Vec3 rightA = new Vec3(-Mth.cos(rad), 0, -Mth.sin(rad));
        // facing the runner: its right half falls to the runner's left; both pushed a little away and up by the cut
        Vec3 away = f.scale(0.35);
        dev.bgblades.client.fx.TornHalves.spawnSplit(level, t, rightA.scale(-1).add(away), rightA.add(away));
        ClientImpale.markTorn(t.getId());
        net.minecraft.util.RandomSource rnd = level.random;
        for (int i = 0; i <= 6; i++) {
            Vec3 p = t.position().add(0, t.getBbHeight() * (0.1 + 0.9 * i / 6.0), 0);
            BladeFx.spray(level, p, rightA.add(0, 0.3, 0).normalize(), 6, 0.3);
            BladeFx.spray(level, p, rightA.scale(-1).add(0, 0.3, 0).normalize(), 6, 0.3);
            BladeFx.bleed(level, p, 3);
        }
        Vec3 mid = t.position().add(0, t.getBbHeight() * 0.55, 0);
        BladeFx.spray(level, mid, f.scale(-0.4).add(0, 1, 0).normalize(), 30, 0.45); // up along the swing
        // the cut itself: a tall vertical slash through the body from the crotch to above the head, a thinner one
        // just off it, a white flash at the heart of it, sparks thrown up along the swing and a ring of wind at the feet
        double tall = t.getBbHeight() * 1.45;
        dev.bgblades.client.fx.SlashFx.mark(a, mid.add(0, 0.12, 0), 90, tall, 0.34, true, 14f, false, 0.05);
        dev.bgblades.client.fx.SlashFx.mark(a, mid.add(rightA.scale(0.12)).add(0, 0.3, 0), 84, tall * 0.8, 0.16, true, 10f, false, 0.25);
        BladeFx.add(level, dev.bgblades.registry.ModParticles.BLADE_FLASH.get(), mid, Vec3.ZERO);
        // the rising cut in light: a tall crescent up through the body, sparks down its whole length
        dev.bgblades.client.fx.PhotonFx.arc(mid, rightA, f.scale(-1).add(0, -0.3, 0), (float) (t.getBbHeight() * 0.8));
        dev.bgblades.client.fx.PhotonFx.splitLine(t.position(), t.getBbHeight(), rightA);
        for (int i = 0; i < 14; i++) {
            Vec3 at = t.position().add(0, t.getBbHeight() * rnd.nextDouble(), 0);
            BladeFx.add(level, dev.bgblades.registry.ModParticles.IMPACT_SPARK.get(), at,
                    new Vec3((rnd.nextDouble() - 0.5) * 0.3, 0.25 + rnd.nextDouble() * 0.35, (rnd.nextDouble() - 0.5) * 0.3));
        }
        BladeFx.add(level, dev.bgblades.registry.ModParticles.WIND_RING.get(), t.position().add(0, 0.1, 0), new Vec3(0, 2.2, 0)); // flat on the ground
        for (int i = 0; i < 8; i++)
            BladeFx.add(level, dev.bgblades.registry.ModParticles.DUST_PUFF.get(), t.position().add(BladeFx.sphere(rnd, 0.6)).add(0, 0.1, 0),
                    BladeFx.sphere(rnd, 0.06).add(0, 0.02, 0));
        sound(level, mid, SoundEvents.TRIDENT_RIPTIDE_1, 0.8f, 1.6f);
        for (int i = 0; i < 12; i++) BladeFx.add(level, dev.bgblades.registry.ModParticles.BLOOD_MIST.get(), mid.add(BladeFx.sphere(rnd, 0.4)), BladeFx.sphere(rnd, 0.08));
        BloodStains.splatter(level, mid, rightA, 8, 4.5);
        BloodStains.splatter(level, mid, rightA.scale(-1), 8, 4.5);
        BloodStains.pool(level, t.position().add(0, 0.05, 0), 1.6);
        sound(level, mid, SoundEvents.SLIME_SQUISH, 1.2f, 0.4f);
        sound(level, mid, SoundEvents.PLAYER_ATTACK_SWEEP, 1.0f, 0.5f);
        sound(level, mid, SoundEvents.PLAYER_ATTACK_CRIT, 1.0f, 0.6f);
        sound(level, mid, SoundEvents.ZOMBIE_BREAK_WOODEN_DOOR, 0.6f, 1.4f);
        EffectsManager.shake(mid, 1.0f, 10);
        if (t == mc.player) BloodScreen.splash(1.0f);
        else if (a == mc.player) BloodScreen.splash(0.6f);
    }

    /** The final's still parts: the local runner's movement keys do nothing. */
    @net.minecraftforge.eventbus.api.SubscribeEvent
    public static void onInput(net.minecraftforge.client.event.MovementInputUpdateEvent event) {
        if (!isLocked(event.getEntity()) && !(event.getEntity() != null && STATES.containsKey(event.getEntity().getId())
                && STATES.get(event.getEntity().getId()).phase == RushSystem.F_DASH)) return;
        net.minecraft.client.player.Input in = event.getInput();
        in.forwardImpulse = 0;
        in.leftImpulse = 0;
        in.up = in.down = in.left = in.right = false;
        in.jumping = false;
        in.shiftKeyDown = false;
    }

    /** The local runner: full speed along the look until the rush ends; the blade reports what it runs into. */
    private static void drive(Minecraft mc, LivingEntity a, State s, CombatConfig cfg) {
        LocalPlayer p = mc.player;
        Vec3 f = facing(p.getYRot());
        p.setDeltaMovement(f.x * cfg.rushSpeed, p.getDeltaMovement().y, f.z * cfg.rushSpeed);
        // a block in the way: hop it instead of grinding to a stop against it
        if (p.horizontalCollision && p.onGround()) p.jumpFromGround();
        if (s.reported) return;
        // a body within reach ahead, in a strip as wide as the blade's edge reaches: measured on the ground plane
        // from the runner's feet (a body already overlapping him counts)
        Vec3 from = a.position();
        LivingEntity best = null;
        double bestAlong = Double.MAX_VALUE;
        for (LivingEntity e : mc.level.getEntitiesOfClass(LivingEntity.class, a.getBoundingBox().inflate(cfg.rushReach + 1.0),
                e -> e != a && e.isAlive() && e.isAttackable() && !e.isSpectator())) {
            Vec3 d = e.position().subtract(from);
            double along = d.x * f.x + d.z * f.z;
            double across = Math.abs(d.x * f.z - d.z * f.x);
            double halfWidth = e.getBbWidth() * 0.5 + 0.5;
            if (along < -halfWidth || along > cfg.rushReach + e.getBbWidth() * 0.5 || across > halfWidth) continue;
            if (along < bestAlong) {
                bestAlong = along;
                best = e;
            }
        }
        if (best != null) {
            s.reported = true;
            NetworkManager.sendToServer(new NetworkManager.RushHitMsg(best.getId(), 0));
        }
    }

    public static void clear() {
        STATES.clear();
    }
}
