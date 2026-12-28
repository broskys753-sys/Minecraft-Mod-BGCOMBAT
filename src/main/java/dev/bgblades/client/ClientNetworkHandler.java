package dev.bgblades.client;

import dev.bgblades.client.animation.AnimationSystem;
import dev.bgblades.client.fx.EffectsManager;
import dev.bgblades.combat.CombatAction;
import dev.bgblades.combat.HitKind;
import dev.bgblades.combat.state.CombatStateType;
import dev.bgblades.config.CombatConfig;
import dev.bgblades.network.NetworkManager;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;

/** Client handlers for the server packets (called on the client main thread). */
public final class ClientNetworkHandler {
    /** Stance flags of remote players: entity id → {combatMode, blocking}. */
    private static final Map<Integer, boolean[]> FLAGS = new HashMap<>();

    private ClientNetworkHandler() {}

    public static boolean remoteCombatMode(Entity e) {
        boolean[] f = FLAGS.get(e.getId());
        return f != null && f[0];
    }

    public static boolean remoteBlocking(Entity e) {
        boolean[] f = FLAGS.get(e.getId());
        return f != null && f[1];
    }

    public static void clear() {
        FLAGS.clear();
    }

    /** Used by the dev-only AutoTest to mark a client-side test dummy as a Battlegrounds player. */
    public static void setFlags(int entityId, boolean combat, boolean blocking) {
        FLAGS.put(entityId, new boolean[]{combat, blocking});
    }

    public static void onConfig(NetworkManager.ConfigMsg m) {
        CombatConfig.applyServerConfig(m.config());
    }

    public static void onAction(NetworkManager.ActionMsg m) {
        Minecraft mc = Minecraft.getInstance();
        CombatAction action = CombatAction.byId(m.action());
        if (mc.level == null || action == null) return;
        Entity entity = mc.level.getEntity(m.entityId());
        if (!(entity instanceof LivingEntity living)) return;
        if (entity == mc.player) {
            ClientCombatController.INSTANCE.onOwnAction(mc, action, m.seq());
            return;
        }
        AnimationSystem.playAction(living, action);
        EffectsManager.onAction(living, action);
    }

    public static void onReject(NetworkManager.RejectMsg m) {
        ClientCombatController.INSTANCE.onReject(Minecraft.getInstance(), m.seq());
    }

    public static void onHit(NetworkManager.HitMsg m) {
        // 0.176: a blow of Muichiro's comes a little before his blade does: it is shown as the blade touches the target
        CombatAction a = m.action() >= 0 ? CombatAction.byId(m.action()) : null;
        if (a != null && a.isMuichiroBlow() && dev.bgblades.client.fx.MuichiroFx.await(m.attackerId(), m.targetId(), a, m.window(), m.reaction() >= 0 ? CombatAction.byId(m.reaction()) : null, () -> show(m))) return;
        show(m);
    }

    private static void show(NetworkManager.HitMsg m) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Entity attacker = m.attackerId() >= 0 ? mc.level.getEntity(m.attackerId()) : null;
        Entity target = mc.level.getEntity(m.targetId());
        HitKind kind = HitKind.byId(m.kind());
        CombatAction landed = m.action() >= 0 ? CombatAction.byId(m.action()) : null;
        EffectsManager.onHit(attacker, target, kind, new Vec3(m.x(), m.y(), m.z()), landed, m.window());
        if (target != null && m.reaction() == CombatAction.STUN_DAZED.ordinal()) EffectsManager.dazed(target, CombatConfig.get().dashSlashStunTicks);
        // Reaction animations are ours for players; Epic Fight plays its own hit animations on mobs (and the
        // flying-kick knockdown of humanoid mobs is played by the server through Epic Fight, see CombatSystem).
        // (a later blow of one of Akaza's M1s: the target's clip for the whole M1 is already running)
        boolean running = landed != null && dev.bgblades.combat.AkazaM1.is(landed) && m.reaction() < 0 && (kind == HitKind.HIT || kind == HitKind.FINISHER);
        boolean begun = m.reaction() >= 0 && CombatAction.byId(m.reaction()) != null && CombatAction.byId(m.reaction()).isMuichiroVictim(); // (0.176: MuichiroFx.await has begun it)
        if (target instanceof Player player && kind != HitKind.GROUND_SLAM && !running && !begun) {
            CombatAction reaction = switch (kind) {
                case HIT -> m.reaction() >= 0 && CombatAction.byId(m.reaction()) != null
                        ? CombatAction.byId(m.reaction()) : EffectsManager.nextHitReaction(player);
                // an ability that names the reaction (thrown away by the rush, the counter, the tendrils) is played
                // as named: players fly like the mobs do
                case FINISHER -> m.reaction() >= 0 && CombatAction.byId(m.reaction()) != null ? CombatAction.byId(m.reaction())
                        : CombatAction.KNOCKBACK; // the fall is sent by the server on landing
                case KNOCKDOWN -> CombatAction.KNOCKDOWN_FALL;
                case BLOCKED -> CombatAction.BLOCK_IMPACT;
                case GUARD_BREAK -> CombatAction.GUARD_BREAK;
                case MEGA_BLAST -> CombatAction.BLAST_FLYING; // the fall is sent by the server on landing
                case GROUND_SLAM -> null;
            };
            AnimationSystem.playAction(player, reaction);
        }
    }

    public static void onFlags(NetworkManager.FlagsMsg m) {
        boolean[] old = FLAGS.put(m.entityId(), new boolean[]{m.combat(), m.blocking()});
        if (old == null || old[0] != m.combat()) BladeClient.onRemoteTransform(m.entityId(), m.combat());
    }

    public static void onSelfState(NetworkManager.SelfStateMsg m) {
        ClientCombatController.INSTANCE.onSelfState(CombatStateType.byId(m.type()), m.ticks(), m.duration(), m.hover(),
                m.guard(), m.nextCombo(), m.dash(), m.block());
    }

    /** 0.198: the game rules of the world. (In a world of one's own the server has written them already.) */
    public static void onRules(NetworkManager.RulesMsg m) {
        if (net.minecraft.client.Minecraft.getInstance().getSingleplayerServer() == null) {
            dev.bgblades.combat.MoveRules.shortCooldowns = m.shortCooldowns();
            dev.bgblades.combat.MoveRules.noUltimateAnimation = m.noAnimation();
            dev.bgblades.combat.MoveRules.ultimate = dev.bgblades.registry.UltimateRule.Kind.values()[m.ultimate()];
            dev.bgblades.combat.MoveRules.seconds = m.seconds();
        }
        if (m.shortCooldowns()) {
            dev.bgblades.client.fx.AkazaFx.shorten();
            ClientCombatController.INSTANCE.shorten();
        }
    }
}
