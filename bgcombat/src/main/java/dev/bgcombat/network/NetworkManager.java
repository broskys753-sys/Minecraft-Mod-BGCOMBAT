package dev.bgcombat.network;

import dev.bgcombat.BGCombat;
import dev.bgcombat.combat.BlockSystem;
import dev.bgcombat.combat.CombatAction;
import dev.bgcombat.combat.CombatSystem;
import dev.bgcombat.combat.DashDirection;
import dev.bgcombat.combat.DashSystem;
import dev.bgcombat.combat.HitKind;
import dev.bgcombat.combat.M1System;
import dev.bgcombat.combat.state.CombatHolder;
import dev.bgcombat.combat.state.CombatState;
import dev.bgcombat.config.CombatConfig;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * All packets of the mod. Client → server packets are REQUESTS (the server validates everything);
 * server → client packets are facts (play this animation, this hit happened, this is your state).
 *
 * <pre>
 * C2S  m1           seq, airborne, jumpHeld          → M1System.request
 * C2S  dash         seq, direction                   → DashSystem.request
 * C2S  block        held                             → BlockSystem.setHeld
 * C2S  combat_mode  enabled                          → CombatSystem.setCombatMode
 * S2C  action       entityId, action, seq            play an action animation on that entity (+FX)
 * S2C  reject       seq                              your predicted action was refused: cancel it
 * S2C  hit          attacker, target, kind, x,y,z    a hit/block happened: FX, sound, reaction animation
 * S2C  flags        entityId, combatMode, blocking   stance of a player (combat idle, guard pose)
 * S2C  self_state   state, ticks, cooldowns, guard   authoritative state of the receiving player
 * S2C  config       json                             server combat config (timings for prediction)
 * </pre>
 */
public final class NetworkManager {
    // NOTE: a fresh copy of the buffer is sent to each player. On the integrated server packets are not
    // serialized, so sharing one buffer between recipients would let the first reader consume it.

    public static final Identifier C2S_M1 = id("m1");
    public static final Identifier C2S_DASH = id("dash");
    public static final Identifier C2S_BLOCK = id("block");
    public static final Identifier C2S_COMBAT_MODE = id("combat_mode");

    public static final Identifier S2C_ACTION = id("action");
    public static final Identifier S2C_REJECT = id("reject");
    public static final Identifier S2C_HIT = id("hit");
    public static final Identifier S2C_FLAGS = id("flags");
    public static final Identifier S2C_SELF_STATE = id("self_state");
    public static final Identifier S2C_CONFIG = id("config");

    private NetworkManager() {}

    private static Identifier id(String path) {
        return new Identifier(BGCombat.MOD_ID, path);
    }

    // ================================================================== server receivers

    public static void registerServerReceivers() {
        ServerPlayNetworking.registerGlobalReceiver(C2S_M1, (server, player, handler, buf, sender) -> {
            int seq = buf.readVarInt();
            boolean airborne = buf.readBoolean();
            boolean jumpHeld = buf.readBoolean();
            server.execute(() -> M1System.request(player, seq, airborne, jumpHeld));
        });
        ServerPlayNetworking.registerGlobalReceiver(C2S_DASH, (server, player, handler, buf, sender) -> {
            int seq = buf.readVarInt();
            DashDirection dir = DashDirection.byId(buf.readByte());
            server.execute(() -> DashSystem.request(player, seq, dir));
        });
        ServerPlayNetworking.registerGlobalReceiver(C2S_BLOCK, (server, player, handler, buf, sender) -> {
            boolean held = buf.readBoolean();
            server.execute(() -> BlockSystem.setHeld(player, held));
        });
        ServerPlayNetworking.registerGlobalReceiver(C2S_COMBAT_MODE, (server, player, handler, buf, sender) -> {
            boolean enabled = buf.readBoolean();
            server.execute(() -> CombatSystem.setCombatMode(player, enabled));
        });
    }

    // ================================================================== server senders

    /** Everyone who can see {@code entity}, plus the entity itself if it is a player. */
    private static Set<ServerPlayerEntity> audience(Entity entity) {
        Set<ServerPlayerEntity> set = new LinkedHashSet<>(PlayerLookup.tracking(entity));
        if (entity instanceof ServerPlayerEntity p) set.add(p);
        return set;
    }

    public static void sendAction(LivingEntity entity, CombatAction action, int seq) {
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeVarInt(entity.getId());
        buf.writeVarInt(action.ordinal());
        buf.writeVarInt(seq);
        for (ServerPlayerEntity p : audience(entity)) {
            ServerPlayNetworking.send(p, S2C_ACTION, PacketByteBufs.copy(buf));
        }
    }

    public static void sendReject(ServerPlayerEntity player, int seq) {
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeVarInt(seq);
        ServerPlayNetworking.send(player, S2C_REJECT, buf);
    }

    public static void sendHit(LivingEntity attacker, LivingEntity target, HitKind kind, Vec3d pos) {
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeVarInt(attacker == null ? -1 : attacker.getId());
        buf.writeVarInt(target.getId());
        buf.writeByte(kind.ordinal());
        buf.writeDouble(pos.x);
        buf.writeDouble(pos.y);
        buf.writeDouble(pos.z);
        Set<ServerPlayerEntity> set = audience(target);
        if (attacker != null) set.addAll(audience(attacker));
        for (ServerPlayerEntity p : set) {
            ServerPlayNetworking.send(p, S2C_HIT, PacketByteBufs.copy(buf));
        }
    }

    public static void sendFlags(ServerPlayerEntity player, CombatState s) {
        for (ServerPlayerEntity p : audience(player)) {
            sendFlagsTo(p, player, s);
        }
    }

    public static void sendFlagsTo(ServerPlayerEntity receiver, LivingEntity entity, CombatState s) {
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeVarInt(entity.getId());
        buf.writeBoolean(s.combatMode);
        buf.writeBoolean(s.isBlockingVisual());
        ServerPlayNetworking.send(receiver, S2C_FLAGS, buf);
    }

    public static void sendSelfState(ServerPlayerEntity player, CombatState s) {
        long now = player.getWorld().getTime();
        CombatConfig cfg = CombatConfig.get();
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeByte(s.type().ordinal());
        buf.writeVarInt(s.stateTicks);
        buf.writeVarInt(s.stateDuration);
        buf.writeVarInt(s.hoverTicks);
        buf.writeFloat(s.guard < 0 ? cfg.guardMax : s.guard);
        buf.writeVarInt(s.nextComboIndex);
        buf.writeVarInt(s.attack == null ? -1 : s.attack.action().ordinal());
        for (long readyAt : s.dashReadyAt) {
            buf.writeVarInt((int) Math.max(0, readyAt - now));
        }
        buf.writeVarInt((int) Math.max(0, s.blockAllowedAt - now));
        ServerPlayNetworking.send(player, S2C_SELF_STATE, buf);
    }

    public static void sendConfig(ServerPlayerEntity player) {
        PacketByteBuf buf = PacketByteBufs.create();
        CombatConfig.get().write(buf);
        ServerPlayNetworking.send(player, S2C_CONFIG, buf);
    }

    /** Convenience for systems that only have a LivingEntity. */
    public static CombatState state(LivingEntity e) {
        return ((CombatHolder) e).bgcombat$getState();
    }
}
