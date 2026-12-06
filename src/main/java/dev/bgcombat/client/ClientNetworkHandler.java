package dev.bgcombat.client;

import dev.bgcombat.client.animation.AnimationSystem;
import dev.bgcombat.client.fx.EffectsManager;
import dev.bgcombat.combat.CombatAction;
import dev.bgcombat.combat.HitKind;
import dev.bgcombat.combat.state.CombatStateType;
import dev.bgcombat.config.CombatConfig;
import dev.bgcombat.network.NetworkManager;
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
        ClientCombatController.INSTANCE.syncCombatMode();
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
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Entity attacker = m.attackerId() >= 0 ? mc.level.getEntity(m.attackerId()) : null;
        Entity target = mc.level.getEntity(m.targetId());
        HitKind kind = HitKind.byId(m.kind());
        EffectsManager.onHit(attacker, target, kind, new Vec3(m.x(), m.y(), m.z()));
        if (target != null && m.reaction() == CombatAction.STUN_DAZED.ordinal()) EffectsManager.dazed(target, CombatConfig.get().dashPunchStunTicks);
        if (target != null && m.reaction() == CombatAction.FIRE_PILLAR_REACT.ordinal()) {
            dev.bgcombat.client.fx.ExplosionFx.firePillar((net.minecraft.client.multiplayer.ClientLevel) target.level(), target);
        }
        // Reaction animations are ours for players; Epic Fight plays its own hit animations on mobs (and the
        // flying-kick knockdown of humanoid mobs is played by the server through Epic Fight, see CombatSystem).
        if (target instanceof Player player) {
            CombatAction reaction = switch (kind) {
                case HIT -> m.reaction() >= 0 && CombatAction.byId(m.reaction()) != null
                        ? CombatAction.byId(m.reaction()) : EffectsManager.nextHitReaction(player);
                case FINISHER -> CombatAction.KNOCKBACK; // blown away; the fall is sent by the server on landing
                case KNOCKDOWN -> CombatAction.KNOCKDOWN_FALL;
                case BLOCKED -> CombatAction.BLOCK_IMPACT;
                case GUARD_BREAK -> CombatAction.GUARD_BREAK;
                case MEGA_BLAST -> CombatAction.BLAST_FLYING; // the fall is sent by the server on landing
            };
            AnimationSystem.playAction(player, reaction);
        }
    }

    public static void onFlags(NetworkManager.FlagsMsg m) {
        FLAGS.put(m.entityId(), new boolean[]{m.combat(), m.blocking()});
    }

    public static void onSelfState(NetworkManager.SelfStateMsg m) {
        ClientCombatController.INSTANCE.onSelfState(CombatStateType.byId(m.type()), m.ticks(), m.duration(), m.hover(),
                m.guard(), m.nextCombo(), m.dash(), m.block(), m.ability(), m.ability2());
    }

    public static void onWallImpact(NetworkManager.WallImpactMsg m) {
        var level = Minecraft.getInstance().level;
        if (level == null) return;
        dev.bgcombat.client.fx.ExplosionFx.wallImpact(level, new net.minecraft.world.phys.Vec3(m.x(), m.y(), m.z()),
                new net.minecraft.world.phys.Vec3(m.dx(), 0, m.dz()), net.minecraft.world.level.block.Block.stateById(m.blockState()),
                m.broke(), m.count());
    }
}
