package dev.bgcombat.client;

import dev.bgcombat.client.animation.AnimationSystem;
import dev.bgcombat.client.fx.EffectsManager;
import dev.bgcombat.combat.CombatAction;
import dev.bgcombat.combat.DashDirection;
import dev.bgcombat.combat.HitKind;
import dev.bgcombat.combat.state.CombatStateType;
import dev.bgcombat.config.CombatConfig;
import dev.bgcombat.network.NetworkManager;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.Vec3d;

import java.util.HashMap;
import java.util.Map;

/** Client-side receivers of the server packets (see NetworkManager for the protocol). */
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

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(NetworkManager.S2C_CONFIG, (client, handler, buf, sender) -> {
            CombatConfig cfg = CombatConfig.read(buf);
            client.execute(() -> {
                CombatConfig.applyServerConfig(cfg);
                ClientCombatController.INSTANCE.syncCombatMode();
            });
        });

        ClientPlayNetworking.registerGlobalReceiver(NetworkManager.S2C_ACTION, (client, handler, buf, sender) -> {
            int entityId = buf.readVarInt();
            CombatAction action = CombatAction.byId(buf.readVarInt());
            int seq = buf.readVarInt();
            client.execute(() -> onAction(client, entityId, action, seq));
        });

        ClientPlayNetworking.registerGlobalReceiver(NetworkManager.S2C_REJECT, (client, handler, buf, sender) -> {
            int seq = buf.readVarInt();
            client.execute(() -> ClientCombatController.INSTANCE.onReject(client, seq));
        });

        ClientPlayNetworking.registerGlobalReceiver(NetworkManager.S2C_HIT, (client, handler, buf, sender) -> {
            int attackerId = buf.readVarInt();
            int targetId = buf.readVarInt();
            HitKind kind = HitKind.byId(buf.readByte());
            Vec3d pos = new Vec3d(buf.readDouble(), buf.readDouble(), buf.readDouble());
            client.execute(() -> onHit(client, attackerId, targetId, kind, pos));
        });

        ClientPlayNetworking.registerGlobalReceiver(NetworkManager.S2C_FLAGS, (client, handler, buf, sender) -> {
            int entityId = buf.readVarInt();
            boolean combat = buf.readBoolean();
            boolean blocking = buf.readBoolean();
            client.execute(() -> FLAGS.put(entityId, new boolean[]{combat, blocking}));
        });

        ClientPlayNetworking.registerGlobalReceiver(NetworkManager.S2C_SELF_STATE, (client, handler, buf, sender) -> {
            CombatStateType type = CombatStateType.byId(buf.readByte());
            int ticks = buf.readVarInt();
            int duration = buf.readVarInt();
            int hover = buf.readVarInt();
            float guard = buf.readFloat();
            int nextCombo = buf.readVarInt();
            buf.readVarInt(); // current attack action (informational)
            int[] dash = new int[DashDirection.values().length];
            for (int i = 0; i < dash.length; i++) dash[i] = buf.readVarInt();
            int block = buf.readVarInt();
            client.execute(() -> ClientCombatController.INSTANCE.onSelfState(type, ticks, duration, hover, guard, nextCombo, dash, block));
        });
    }

    private static void onAction(MinecraftClient client, int entityId, CombatAction action, int seq) {
        if (client.world == null || action == null) return;
        Entity entity = client.world.getEntityById(entityId);
        if (!(entity instanceof LivingEntity living)) return;
        if (client.player != null && entity == client.player) {
            ClientCombatController.INSTANCE.onOwnAction(client, action, seq);
            return;
        }
        if (living instanceof AbstractClientPlayerEntity player) {
            AnimationSystem.playAction(player, action);
        }
        EffectsManager.onAction(living, action);
    }

    private static void onHit(MinecraftClient client, int attackerId, int targetId, HitKind kind, Vec3d pos) {
        if (client.world == null) return;
        Entity attacker = attackerId >= 0 ? client.world.getEntityById(attackerId) : null;
        Entity target = client.world.getEntityById(targetId);
        EffectsManager.onHit(attacker, target, kind, pos);
        if (target instanceof AbstractClientPlayerEntity player) {
            CombatAction reaction = switch (kind) {
                case HIT -> EffectsManager.nextHitReaction(player);
                case FINISHER, UPPERCUT, DOWNSLAM -> CombatAction.KNOCKBACK;
                case BLOCKED -> CombatAction.BLOCK_IMPACT;
                case GUARD_BREAK -> CombatAction.GUARD_BREAK;
            };
            AnimationSystem.playAction(player, reaction);
        }
    }
}
