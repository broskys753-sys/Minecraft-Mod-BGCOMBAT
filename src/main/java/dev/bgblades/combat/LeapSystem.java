package dev.bgblades.combat;

import dev.bgblades.BGBlades;
import dev.bgblades.combat.state.CombatState;
import dev.bgblades.combat.state.CombatStateType;
import dev.bgblades.combat.state.CombatStates;
import dev.bgblades.config.CombatConfig;
import dev.bgblades.network.NetworkManager;
import dev.bgblades.registry.ModDamageTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingFallEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Ability 3 - the dark leap (key C, the blade demon; it replaced the impale rush). He sinks low, then leaps high
 * ahead - 10 blocks forward, 10 blocks up at the top - charging the blow over his head on the way, and lands driving
 * both blades into the ground: it breaks, darkness bursts out of it, and every body around is hurt and thrown up into
 * the air. Players only. The jump is flown by his own client (it moves the player along the arc); the server checks the
 * landing and deals the slam. Clients get the phases through {@link NetworkManager.LeapMsg}.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID)
public final class LeapSystem {
    /** Phases (sent to the clients). */
    public static final int CROUCH = 0, AIR = 1, SLAM = 2, END = 3;

    private static final class Leap {
        final ServerPlayer owner;
        int phase = CROUCH;
        int ticks;
        Vec3 dir;

        Leap(ServerPlayer owner) {
            this.owner = owner;
        }
    }

    private static final Map<LivingEntity, Leap> ACTIVE = new WeakHashMap<>();
    private static final Map<LivingEntity, Long> READY_AT = new WeakHashMap<>();
    private static final Map<LivingEntity, Long> NO_FALL_UNTIL = new WeakHashMap<>();

    private LeapSystem() {}

    public static boolean isBusy(LivingEntity e) {
        return ACTIVE.containsKey(e);
    }

    public static int phaseOf(LivingEntity e) {
        Leap l = ACTIVE.get(e);
        return l == null ? -1 : l.phase;
    }

    public static int cooldownLeft(LivingEntity e) {
        Long at = READY_AT.get(e);
        return at == null ? 0 : (int) Math.max(0, at - e.level().getGameTime());
    }

    public static void resetCooldown(LivingEntity e) {
        READY_AT.remove(e);
    }

    /** The key: on the ground, both arms (both blades go into the ground). */
    public static void request(ServerPlayer player, int seq) {
        CombatState s = CombatStates.get(player);
        CombatConfig cfg = CombatConfig.get();
        if (!s.combatMode || !CombatSystem.canUseCombat(player, s) || ACTIVE.containsKey(player) || cooldownLeft(player) > 0
                || !player.onGround() || !LimbSystem.pairIntact(player, LimbSystem.ARM_R)
                || !(s.is(CombatStateType.IDLE) || s.is(CombatStateType.ENDLAG))) {
            NetworkManager.sendReject(player, seq);
            s.selfDirty = true;
            return;
        }
        s.blockHeld = false;
        s.bufferedM1 = false;
        Leap l = new Leap(player);
        float yaw = player.getYRot() * Mth.DEG_TO_RAD;
        l.dir = new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw));
        ACTIVE.put(player, l);
        READY_AT.put(player, player.level().getGameTime() + cfg.leapCooldownTicks);
        NetworkManager.sendAction(player, CombatAction.LEAP_CROUCH, -1);
        NetworkManager.sendLeap(player, CROUCH, cooldownLeft(player), l.dir);
    }

    /** His client says he came down (at 'at'). */
    public static void landed(ServerPlayer player, Vec3 at) {
        Leap l = ACTIVE.get(player);
        if (l == null || l.phase != AIR || l.ticks < 4) return;
        slam(l, at.distanceToSqr(player.position()) < 36 ? at : player.position(), CombatConfig.get());
    }

    @SubscribeEvent
    public static void onTick(LivingEvent.LivingTickEvent event) {
        LivingEntity e = event.getEntity();
        if (e.level().isClientSide) return;
        Leap l = ACTIVE.get(e);
        if (l == null) return;
        CombatConfig cfg = CombatConfig.get();
        ServerPlayer a = l.owner;
        l.ticks++;
        if (!a.isAlive() || a.isSpectator() || LimbSystem.isDowned(a) || a.hasDisconnected()) {
            finish(l);
            return;
        }
        a.fallDistance = 0;
        switch (l.phase) {
            case CROUCH -> {
                if (l.ticks >= cfg.leapCrouchTicks) {
                    l.phase = AIR;
                    l.ticks = 0;
                    NetworkManager.sendAction(a, CombatAction.LEAP_AIR, -1);
                    NetworkManager.sendLeap(a, AIR, cooldownLeft(a), l.dir);
                }
            }
            case AIR -> {
                // the landing: his client tells us; if not, on the ground past the top by our reckoning, or too long
                if ((l.ticks > cfg.leapAirTicks / 2 + 2 && a.onGround()) || l.ticks >= cfg.leapAirTicks + 60) slam(l, a.position(), cfg);
            }
            case SLAM -> {
                if (l.ticks >= cfg.leapSlamTicks) finish(l);
            }
            default -> { }
        }
    }

    /** Both blades into the ground: it breaks; every body around is hurt and thrown up. */
    private static void slam(Leap l, Vec3 at, CombatConfig cfg) {
        ServerPlayer a = l.owner;
        l.phase = SLAM;
        l.ticks = 0;
        NO_FALL_UNTIL.put(a, a.level().getGameTime() + 30);
        NetworkManager.sendAction(a, CombatAction.LEAP_SLAM, -1);
        NetworkManager.sendLeap(a, SLAM, cooldownLeft(a), at);
        double r = cfg.leapImpactRadius;
        Vec3 centre = at.add(l.dir.scale(1.0)); // the blades go in a block ahead of him
        for (LivingEntity t : a.level().getEntitiesOfClass(LivingEntity.class, a.getBoundingBox().move(centre.subtract(a.position())).inflate(r + 1),
                t -> t != a && t.isAlive() && t.isAttackable() && !t.isSpectator() && !(t instanceof Player p && p.isCreative()))) {
            Vec3 d = t.position().subtract(centre);
            double dist = Math.sqrt(d.x * d.x + d.z * d.z);
            if (dist > r || Math.abs(d.y) > 3.0) continue;
            float k = (float) (1.0 - 0.35 * dist / r);
            t.invulnerableTime = 0;
            t.hurt(ModDamageTypes.punch(a), cfg.leapImpactDamage * k);
            if (!t.isAlive()) continue;
            Vec3 away = dist < 0.2 ? l.dir : new Vec3(d.x, 0, d.z).normalize();
            CombatState ts = CombatStates.get(t);
            ts.setType(CombatStateType.KNOCKDOWN, 55);
            ts.knockdownX = Double.NaN;
            ts.knockdownZ = Double.NaN;
            ts.knockdownOnLand = false;
            ts.hoverTicks = 0;
            ts.fallOnLanding = true; ts.quietLanding = false;
            ts.fallTicks = 45;
            ts.selfDirty = true;
            CombatSystem.setVelocity(t, away.scale(cfg.leapImpactAway).add(0, cfg.leapImpactUp * (0.8 + 0.2 * k), 0));
            if (t instanceof ServerPlayer sp) sp.connection.send(new net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket(sp));
            CombatSystem.playAbilityReaction(t, CombatAction.BLAST_FLYING);
            NO_FALL_UNTIL.put(t, t.level().getGameTime() + 60);
        }
    }

    private static void finish(Leap l) {
        ACTIVE.remove(l.owner);
        NO_FALL_UNTIL.put(l.owner, l.owner.level().getGameTime() + 20);
        NetworkManager.sendLeap(l.owner, END, cooldownLeft(l.owner), null);
    }

    @SubscribeEvent
    public static void onFall(LivingFallEvent event) {
        LivingEntity e = event.getEntity();
        if (e.level().isClientSide) return;
        Long until = NO_FALL_UNTIL.get(e);
        if (ACTIVE.containsKey(e) || (until != null && e.level().getGameTime() <= until)) event.setCanceled(true);
    }
}
