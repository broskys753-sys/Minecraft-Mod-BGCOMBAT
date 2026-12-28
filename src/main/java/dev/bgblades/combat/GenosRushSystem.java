package dev.bgblades.combat;

import dev.bgblades.BGBlades;
import dev.bgblades.combat.state.CombatState;
import dev.bgblades.combat.state.CombatStateType;
import dev.bgblades.combat.state.CombatStates;
import dev.bgblades.config.CombatConfig;
import dev.bgblades.network.NetworkManager;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingChangeTargetEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.MobEffectEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * 0.224: Genos' first ability (Z), the user's description: he goes down low with both arms a little behind him, the thrusters of
 * his elbows light, at DASH they throw him at whoever is in front of him; a flurry, left and right in turn
 * (0.225, from the user's video: one hit a tick, RUSH0-RUSH1), then all the thrust on the right arm and the last one (FIN), which flings the target far away.
 * Whom he goes for is settled at DASH, not when the key is pressed: till then the target may walk out of it, and a blow stops
 * him. Nobody there: the same into the air, a short cooldown. Where the two stand is in plan, read by the client too
 * (client/fx/GenosRushFx); the ticks are those of the clips (tools/efanim/anims_genos_m1.py, S1_*). Damage: genosS1DamagePercent
 * of the target's life bar, half of it with the last punch; what would kill it waits till it hits the ground.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID)
public final class GenosRushSystem {
    /** Phases on the SrBarrageMsg: he goes down; off he goes, at that target (-1 = nobody, or it has been lost); over. */
    public static final int START = 55, GO = 56, END = 57;
    /** The flurry, 0.225 (the user's video): a hit every tick from RUSH0 to RUSH1; his own body strikes on BLOWS, left and right in turn. */
    public static final int RUSH0 = 12, RUSH1 = 30;
    public static final int[] BLOWS = {12, 15, 18, 21, 24, 27, 30};
    public static final int DASH = 8, FIN = 42, LEN = 62;
    /** He is out of reach of everything from DASH to here, if he has somebody. */
    private static final int SAFE = FIN + 4;
    /** How far he goes for somebody; how far from it he stops; how far he flies with nobody there. */
    private static final double REACH = 7.5, NEAR = 1.52, EMPTY = 4.6;
    /** The speed the last punch gives (blocks a tick). */
    private static final double OUT = 1.45, UP = 0.40;
    /** {tick, how far he has come since the first punch}, {.., how far in front of him the target is}. */
    private static final double[][] ON = {{12, 0}, {30, 1.5}, {33, 1.5}, {38, 1.2}, {40.2, 1.2}, {FIN, 1.75}, {46, 2.25}},
            DIST = {{12, NEAR}, {30, 1.56}, {34, 1.80}, {38, 2.10}, {40.2, 2.10}, {FIN, 1.62}};

    private static double at(double[][] table, float t) {
        if (t <= table[0][0]) return table[0][1];
        for (int i = 1; i < table.length; i++) if (t < table[i][0]) return Mth.lerp((t - table[i - 1][0]) / (table[i][0] - table[i - 1][0]), table[i - 1][1], table[i][1]);
        return table[table.length - 1][1];
    }

    /** At tick t (d0 = how far the target was at DASH; v = it, for its width, or null): {how far he has come, how far in front of him the target is}. */
    public static double[] plan(double d0, float t, LivingEntity v) {
        double near = AkazaM1.wide(v), way = Math.max(0, d0 - NEAR - near), u = Mth.clamp((t - DASH) / (BLOWS[0] - DASH), 0, 1);
        double he = way * (1 - Math.pow(1 - u, 1.5)) + at(ON, t);
        return new double[]{he, t < BLOWS[0] ? Math.max(d0 - he, NEAR + near) : at(DIST, t) + near};
    }

    /** With nobody there. */
    public static double empty() {
        return NEAR + EMPTY;
    }

    /** How hard the blow of a tick is (0 = none). */
    private static float weight(int t) {
        if (t == FIN) return 5f;
        return t >= RUSH0 && t <= RUSH1 ? 5f / (RUSH1 - RUSH0 + 1) : 0f;
    }

    private static final class Beat {
        LivingEntity target;
        Vec3 fwd, origin, spot;
        double d0, baseY;
        float share, owed;
        int ticks;
    }

    /** Whoever the last punch sent flying: by whom, what is still owed to it, since when. */
    private static final class Flight {
        LivingEntity by;
        float owed;
        int ticks;
        boolean killed, up;
    }

    private static final Map<LivingEntity, Beat> ACTIVE = new WeakHashMap<>();
    private static final Map<LivingEntity, Flight> FLIGHTS = new WeakHashMap<>();
    private static final Map<LivingEntity, Long> READY_AT = MoveRules.cooldowns();

    private GenosRushSystem() {}

    public static boolean isBusy(LivingEntity e) {
        return ACTIVE.containsKey(e);
    }

    /** Nothing else reaches it: he, once he is on his way to somebody, or the one he has. */
    static boolean filmed(LivingEntity e) {
        for (Map.Entry<LivingEntity, Beat> q : ACTIVE.entrySet()) {
            Beat c = q.getValue();
            if (c.target != null && (c.target == e && c.ticks <= FIN || q.getKey() == e && c.ticks < SAFE)) return true;
        }
        return false;
    }

    public static int cooldownLeft(LivingEntity e) {
        Long at = READY_AT.get(e);
        return at == null ? 0 : (int) Math.max(0, at - e.level().getGameTime());
    }

    public static void request(ServerPlayer player, int seq) {
        CombatState s = CombatStates.get(player);
        if (!s.combatMode || !CombatSystem.canUseCombat(player, s) || ACTIVE.containsKey(player) || cooldownLeft(player) > 0 || SrUltimateSystem.isBusy(player)
                || !player.onGround() || player.isPassenger() || CharacterSystem.of(player) != CharacterType.GENOS
                || !PlayerStateManager.canStartAbility(s.type(), s.stateTicks, s.attack)) {
            NetworkManager.sendReject(player, seq);
            s.selfDirty = true;
            return;
        }
        s.blockHeld = false;
        s.bufferedM1 = false;
        act(player);
    }

    /** He goes down. (Also the test run's: a husk does it to the player.) */
    public static void act(LivingEntity a) {
        Beat c = new Beat();
        c.origin = a.position();
        ACTIVE.put(a, c);
        READY_AT.put(a, a.level().getGameTime() + MoveRules.ticks(CombatConfig.get().genosS1CooldownTicks));
        if (a instanceof ServerPlayer) NetworkManager.sendAction(a, CombatAction.GENOS_S1, -1);
        else CombatSystem.playAbilityReaction(a, CombatAction.GENOS_S1);
        NetworkManager.sendSrBarrage(a, START, cooldownLeft(a), -1);
    }

    /** The nearest in front of him; the further away it is the more exactly he has to look at it. */
    private static LivingEntity find(LivingEntity a, Vec3 fwd) {
        LivingEntity t = SrRushSystem.find(a, fwd, REACH);
        if (t != null) {
            Vec3 d = t.position().subtract(a.position()).multiply(1, 0, 1);
            if (d.length() > 3 && d.normalize().dot(fwd) < Math.cos(Math.toRadians(40))) t = SrRushSystem.find(a, fwd, 3);
        }
        return t == null || !a.hasLineOfSight(t) || SrUltimateSystem.safe(t) || GojoComboSystem.filmed(t) || GojoPullSystem.filmed(t) || filmed(t) || LimbSystem.isDowned(t) ? null : t;
    }

    /** The thrusters throw him: from here on he has it, or nobody. */
    private static void go(LivingEntity a, Beat c) {
        c.fwd = Vec3.directionFromRotation(0, a.getYRot()).multiply(1, 0, 1).normalize();
        c.origin = a.position();
        LivingEntity t = c.target = find(a, c.fwd);
        if (t == null) {
            lost(a, c);
            return;
        }
        Vec3 d = t.position().subtract(a.position()).multiply(1, 0, 1);
        if (d.lengthSqr() > 1e-3) c.fwd = d.normalize();
        float yaw = (float) (Math.atan2(-c.fwd.x, c.fwd.z) * 180 / Math.PI);
        a.setYRot(yaw);
        a.setYBodyRot(yaw);
        a.setYHeadRot(yaw);
        c.d0 = d.length();
        c.spot = t.position();
        c.baseY = t.getY();
        float total = 0;
        for (int k = 0; k <= FIN; k++) total += weight(k);
        c.share = t.getMaxHealth() * CombatConfig.get().genosS1DamagePercent / 100f / total;
        AkazaM1.release(t);
        for (Mob m : a.level().getEntitiesOfClass(Mob.class, a.getBoundingBox().inflate(24), m -> m.getTarget() == a)) m.setTarget(null);
        NetworkManager.sendSrBarrage(a, GO, cooldownLeft(a), t.getId());
    }

    /** Nobody (any more): the rest of it into the air. */
    private static void lost(LivingEntity a, Beat c) {
        c.target = null;
        READY_AT.put(a, a.level().getGameTime() + LEN - c.ticks + MoveRules.ticks(CombatConfig.get().genosS1MissCooldownTicks));
        NetworkManager.sendSrBarrage(a, GO, cooldownLeft(a), -1);
    }

    @SubscribeEvent
    public static void onTick(LivingEvent.LivingTickEvent event) {
        LivingEntity a = event.getEntity();
        if (a.level().isClientSide) return;
        if (!FLIGHTS.isEmpty()) flying(a);
        Beat c = ACTIVE.get(a);
        if (c == null) return;
        int t = ++c.ticks;
        LivingEntity v = c.target;
        CombatState s = CombatStates.get(a);
        boolean has = v != null && t <= SAFE;
        if (!a.isAlive() || a.isRemoved() || LimbSystem.isDowned(a) || t >= LEN || !has && s.type().isIncapacitated()) {
            if (v != null && t <= FIN && v.isAlive() && !v.isRemoved()) SrRushSystem.falling(v);
            end(a, t < LEN && t <= DASH);
            return;
        }
        a.setDeltaMovement(0, Math.min(0, a.getDeltaMovement().y), 0);
        if (t == DASH) {
            go(a, c);
            v = c.target;
            has = v != null;
        }
        if (!has) return;
        s.invulnerableUntil = a.level().getGameTime() + 3;
        if (s.type().isIncapacitated()) s.setType(CombatStateType.IDLE, -1);
        a.fallDistance = 0;
        a.clearFire();
        double[] pl = plan(c.d0, t, v);
        if (!(a instanceof ServerPlayer)) SrRushSystem.put(a, new Vec3(c.origin.x + c.fwd.x * pl[0], a.getY(), c.origin.z + c.fwd.z * pl[0]));
        if (t > FIN) {
            if (t == FIN + 1) fling(a, v, c);
            return;
        }
        if (!v.isAlive() || v.isRemoved() || v.level() != a.level()) {
            lost(a, c);
            return;
        }
        // where he really is, when something stopped him
        double along = a.position().subtract(c.origin).dot(c.fwd);
        if (t == BLOWS[0] + 2 && pl[0] - along > 1.6) {
            // a hole, a fence: he never got to it
            lost(a, c);
            return;
        }
        SrRushSystem.face(v, a);
        SrRushSystem.stun(v, 6);
        Vec3 to = t < BLOWS[0] ? c.spot : c.origin.add(c.fwd.scale((Math.abs(pl[0] - along) > 1.2 && t > BLOWS[0] + 2 ? along : pl[0]) + pl[1]));
        follow(c, v, to);
        if (SrRushSystem.free(v, to.x, c.baseY, to.z)) SrRushSystem.put(v, new Vec3(to.x, c.baseY, to.z));
        else SrRushSystem.put(v, v.position());
        v.clearFire();
        if (t == BLOWS[0]) CombatSystem.playAbilityReaction(v, CombatAction.GENOS_S1_VICTIM);
        float w = weight(t);
        if (w <= 0) return;
        float dmg = w * c.share, can = Math.max(0f, v.getHealth() - 0.5f);
        if (dmg > can) {
            c.owed += dmg - can;
            dmg = can;
        }
        if (dmg > 0) SrRushSystem.hit(a, v, dmg);
    }

    /** The last punch: far away, flat. */
    private static void fling(LivingEntity a, LivingEntity v, Beat c) {
        if (!v.isAlive() || v.isRemoved()) return;
        double k = 1.0 - Mth.clamp(v.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE), 0.0, 1.0);
        Flight f = new Flight();
        f.by = a;
        f.owed = c.owed;
        FLIGHTS.put(v, f);
        if (k < 0.1) return; // (nothing moves it)
        SrRushSystem.falling(v);
        CombatStates.get(v).quietLanding = true; // (GenosFx shows the crash)
        // (a player loses nearly half of it to the ground he stands on at the first step, a mob under MobControl does not)
        double speed = OUT * (v instanceof ServerPlayer && v.onGround() ? 1.5 : 1.0) * k;
        CombatSystem.setVelocity(v, new Vec3(c.fwd.x * speed, UP * k, c.fwd.z * speed));
    }

    /** What would have killed it comes as it hits the ground. */
    private static void flying(LivingEntity v) {
        Flight f = FLIGHTS.get(v);
        if (f == null) return;
        f.ticks++;
        // (Epic Fight's own fall, played on landing, lets no damage through: the one that is to die lies there as its own clip has it)
        if (f.owed > 0 && f.ticks > 1 && !v.onGround()) CombatStates.get(v).fallOnLanding = false;
        if (f.killed) {
            CombatSystem.playAbilityReaction(v, CombatAction.GENOS_S1_DEAD);
            FLIGHTS.remove(v);
            return;
        }
        if (v instanceof Mob m) {
            // (one MobControl has let go of lies there without ever being "on the ground")
            if (f.ticks < 3 || MobControl.isFlying(m) && f.ticks < 80) return;
        } else {
            // a player takes off when his own client has heard of it: till then he has not landed
            if (!v.onGround()) f.up = true;
            else if (!f.up && f.ticks < 10) CombatStates.get(v).stateTicks = 0;
            if (f.ticks < 80 && (!v.onGround() || !f.up && f.ticks < 10)) return;
        }
        if (f.owed > 0 && v.isAlive()) {
            SrRushSystem.hit(f.by, v, f.owed + 1f);
            f.killed = !v.isAlive();
        }
        if (!f.killed) FLIGHTS.remove(v);
    }

    /** The ground it is driven over: up a step, down with the slope. */
    private static void follow(Beat c, LivingEntity v, Vec3 to) {
        if (!SrRushSystem.free(v, to.x, c.baseY, to.z)) {
            for (double up = 0.25; up <= 1.01; up += 0.25) if (SrRushSystem.free(v, to.x, c.baseY + up, to.z)) {
                c.baseY += up;
                return;
            }
            return;
        }
        for (int i = 0; i < 4 && SrRushSystem.free(v, to.x, c.baseY - 0.125, to.z); i++) c.baseY -= 0.125;
    }

    /** early = stopped before he was off: only the short cooldown. */
    private static void end(LivingEntity a, boolean early) {
        ACTIVE.remove(a);
        if (early) READY_AT.put(a, a.level().getGameTime() + MoveRules.ticks(CombatConfig.get().genosS1MissCooldownTicks));
        MoveRules.over(READY_AT, a);
        NetworkManager.sendSrBarrage(a, END, cooldownLeft(a), -1);
    }

    @SubscribeEvent
    public static void onLogout(net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent event) {
        Beat c = ACTIVE.remove(event.getEntity());
        if (c != null && c.target != null && c.target.isAlive() && c.ticks <= FIN) SrRushSystem.falling(c.target);
    }

    // ================================================================== nothing reaches the two of them
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onAttacked(LivingAttackEvent event) {
        if (ACTIVE.isEmpty() || event.getEntity().level().isClientSide || event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY) || !filmed(event.getEntity())) return;
        Beat own = event.getSource().getEntity() instanceof LivingEntity by ? ACTIVE.get(by) : null;
        if (own == null || own.target != event.getEntity()) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onTargeted(LivingChangeTargetEvent event) {
        if (!ACTIVE.isEmpty() && event.getNewTarget() != null && filmed(event.getNewTarget())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onEffect(MobEffectEvent.Applicable event) {
        MobEffect e = event.getEffectInstance().getEffect();
        if (!ACTIVE.isEmpty() && !e.isBeneficial() && filmed(event.getEntity())) event.setResult(Event.Result.DENY);
    }
}
