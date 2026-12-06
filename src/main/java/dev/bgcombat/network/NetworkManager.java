package dev.bgcombat.network;

import dev.bgcombat.BGCombat;
import dev.bgcombat.combat.BlockSystem;
import dev.bgcombat.combat.CombatAction;
import dev.bgcombat.combat.CombatSystem;
import dev.bgcombat.combat.DashDirection;
import dev.bgcombat.combat.DashSystem;
import dev.bgcombat.combat.HitKind;
import dev.bgcombat.combat.M1System;
import dev.bgcombat.combat.state.CombatState;
import dev.bgcombat.config.CombatConfig;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.function.Supplier;

/**
 * Protocol. C2S packets are REQUESTS validated by the server; S2C packets are facts.
 * <pre>
 * C2S M1(seq, airborne, jumpHeld) | Dash(seq, dir) | Block(held) | CombatMode(enabled)
 * S2C Action(entity, action, seq)  -> animation + FX on every client that sees the entity
 *     Reject(seq)                  -> cancel the local prediction
 *     Hit(attacker, target, kind, pos) -> FX, sound, reaction animation
 *     Flags(entity, combat, blocking)  -> stance of other players
 *     SelfState(...)               -> authoritative state of the receiving player
 *     Config(json)                 -> server timings for prediction
 * </pre>
 */
public final class NetworkManager {
    private static final String VERSION = "9";
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(BGCombat.MOD_ID, "main"), () -> VERSION, VERSION::equals, VERSION::equals);

    private NetworkManager() {}

    // ================================================================== messages
    public record M1Msg(int seq, boolean airborne, boolean jumpHeld) {
        static void encode(M1Msg m, FriendlyByteBuf b) { b.writeVarInt(m.seq); b.writeBoolean(m.airborne); b.writeBoolean(m.jumpHeld); }
        static M1Msg decode(FriendlyByteBuf b) { return new M1Msg(b.readVarInt(), b.readBoolean(), b.readBoolean()); }
        static void handle(M1Msg m, Supplier<NetworkEvent.Context> ctx) {
            ServerPlayer p = ctx.get().getSender();
            if (p != null) M1System.request(p, m.seq, m.airborne, m.jumpHeld);
        }
    }

    public record DashMsg(int seq, int dir) {
        static void encode(DashMsg m, FriendlyByteBuf b) { b.writeVarInt(m.seq); b.writeByte(m.dir); }
        static DashMsg decode(FriendlyByteBuf b) { return new DashMsg(b.readVarInt(), b.readByte()); }
        static void handle(DashMsg m, Supplier<NetworkEvent.Context> ctx) {
            ServerPlayer p = ctx.get().getSender();
            if (p != null) DashSystem.request(p, m.seq, DashDirection.byId(m.dir));
        }
    }

    public record AbilityMsg(int seq, int ability) {
        static void encode(AbilityMsg m, FriendlyByteBuf b) { b.writeVarInt(m.seq); b.writeByte(m.ability); }
        static AbilityMsg decode(FriendlyByteBuf b) { return new AbilityMsg(b.readVarInt(), b.readByte()); }
        static void handle(AbilityMsg m, Supplier<NetworkEvent.Context> ctx) {
            ServerPlayer p = ctx.get().getSender();
            if (p == null) return;
            if (m.ability == 1) dev.bgcombat.combat.AbilitySystem.requestExplosivePunch(p, m.seq);
            else if (m.ability == 2) DashSystem.requestPunch(p, m.seq); // forward dash into a target
            else if (m.ability == 3) dev.bgcombat.combat.PursuitGrabSystem.request(p, m.seq);     // X: first / second activation
            else if (m.ability == 5) dev.bgcombat.combat.PursuitGrabSystem.requestGrab(p, m.seq); // the hand reached the foot
            else if (m.ability == 7) dev.bgcombat.combat.SlamSystem.request(p, m.seq);           // C: Explosive Slam
        }
    }

    /** A launched target hit a wall: broke = the blocks were destroyed (count of them), state = what it hit. */
    public record WallImpactMsg(int entityId, double x, double y, double z, float dx, float dz, int blockState, boolean broke, int count) {
        static void encode(WallImpactMsg m, FriendlyByteBuf b) {
            b.writeVarInt(m.entityId); b.writeDouble(m.x); b.writeDouble(m.y); b.writeDouble(m.z);
            b.writeFloat(m.dx); b.writeFloat(m.dz); b.writeVarInt(m.blockState); b.writeBoolean(m.broke); b.writeVarInt(m.count);
        }
        static WallImpactMsg decode(FriendlyByteBuf b) {
            return new WallImpactMsg(b.readVarInt(), b.readDouble(), b.readDouble(), b.readDouble(), b.readFloat(), b.readFloat(),
                    b.readVarInt(), b.readBoolean(), b.readVarInt());
        }
        static void handle(WallImpactMsg m, Supplier<NetworkEvent.Context> ctx) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> dev.bgcombat.client.ClientNetworkHandler.onWallImpact(m));
        }
    }

    /** Explosive Pursuit & Grab step of an attacker (PursuitGrabSystem.POSE..THROW; 0 = thrown, -1 = over); target or -1. */
    /** Explosive Descent state of an attacker (1 = started, 2 = the target stands dazed, 3 = final blast, -1 = over),
     *  its target (or -1), the anchors (player start, target start or where it stands) and the facing. */
    public record SlamMsg(int attackerId, int step, int targetId, double ax, double ay, double az, double tx, double ty, double tz, float yaw) {
        static void encode(SlamMsg m, FriendlyByteBuf b) {
            b.writeVarInt(m.attackerId); b.writeVarInt(m.step + 1); b.writeVarInt(m.targetId + 1);
            b.writeDouble(m.ax); b.writeDouble(m.ay); b.writeDouble(m.az); b.writeDouble(m.tx); b.writeDouble(m.ty); b.writeDouble(m.tz);
            b.writeFloat(m.yaw);
        }
        static SlamMsg decode(FriendlyByteBuf b) {
            return new SlamMsg(b.readVarInt(), b.readVarInt() - 1, b.readVarInt() - 1, b.readDouble(), b.readDouble(), b.readDouble(),
                    b.readDouble(), b.readDouble(), b.readDouble(), b.readFloat());
        }
        static void handle(SlamMsg m, Supplier<NetworkEvent.Context> ctx) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> dev.bgcombat.client.ClientSlam.onMessage(m));
        }
    }

    public record PgMsg(int attackerId, int step, int targetId) {
        static void encode(PgMsg m, FriendlyByteBuf b) { b.writeVarInt(m.attackerId); b.writeVarInt(m.step + 1); b.writeVarInt(m.targetId + 1); }
        static PgMsg decode(FriendlyByteBuf b) { return new PgMsg(b.readVarInt(), b.readVarInt() - 1, b.readVarInt() - 1); }
        static void handle(PgMsg m, Supplier<NetworkEvent.Context> ctx) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> dev.bgcombat.client.ClientPursuitGrab.onMessage(m));
        }
    }

    public record BlockMsg(boolean held) {
        static void encode(BlockMsg m, FriendlyByteBuf b) { b.writeBoolean(m.held); }
        static BlockMsg decode(FriendlyByteBuf b) { return new BlockMsg(b.readBoolean()); }
        static void handle(BlockMsg m, Supplier<NetworkEvent.Context> ctx) {
            ServerPlayer p = ctx.get().getSender();
            if (p != null) BlockSystem.setHeld(p, m.held);
        }
    }

    public record CombatModeMsg(boolean enabled) {
        static void encode(CombatModeMsg m, FriendlyByteBuf b) { b.writeBoolean(m.enabled); }
        static CombatModeMsg decode(FriendlyByteBuf b) { return new CombatModeMsg(b.readBoolean()); }
        static void handle(CombatModeMsg m, Supplier<NetworkEvent.Context> ctx) {
            ServerPlayer p = ctx.get().getSender();
            if (p != null) CombatSystem.setCombatMode(p, m.enabled);
        }
    }

    public record ActionMsg(int entityId, int action, int seq) {
        static void encode(ActionMsg m, FriendlyByteBuf b) { b.writeVarInt(m.entityId); b.writeVarInt(m.action); b.writeVarInt(m.seq); }
        static ActionMsg decode(FriendlyByteBuf b) { return new ActionMsg(b.readVarInt(), b.readVarInt(), b.readVarInt()); }
        static void handle(ActionMsg m, Supplier<NetworkEvent.Context> ctx) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> dev.bgcombat.client.ClientNetworkHandler.onAction(m));
        }
    }

    public record RejectMsg(int seq) {
        static void encode(RejectMsg m, FriendlyByteBuf b) { b.writeVarInt(m.seq); }
        static RejectMsg decode(FriendlyByteBuf b) { return new RejectMsg(b.readVarInt()); }
        static void handle(RejectMsg m, Supplier<NetworkEvent.Context> ctx) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> dev.bgcombat.client.ClientNetworkHandler.onReject(m));
        }
    }

    /** reaction: the CombatAction the target plays (stun animations), -1 = by kind. */
    public record HitMsg(int attackerId, int targetId, int kind, double x, double y, double z, int reaction) {
        static void encode(HitMsg m, FriendlyByteBuf b) {
            b.writeVarInt(m.attackerId); b.writeVarInt(m.targetId); b.writeByte(m.kind);
            b.writeDouble(m.x); b.writeDouble(m.y); b.writeDouble(m.z); b.writeVarInt(m.reaction + 1);
        }
        static HitMsg decode(FriendlyByteBuf b) {
            return new HitMsg(b.readVarInt(), b.readVarInt(), b.readByte(), b.readDouble(), b.readDouble(), b.readDouble(), b.readVarInt() - 1);
        }
        static void handle(HitMsg m, Supplier<NetworkEvent.Context> ctx) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> dev.bgcombat.client.ClientNetworkHandler.onHit(m));
        }
    }

    public record FlagsMsg(int entityId, boolean combat, boolean blocking) {
        static void encode(FlagsMsg m, FriendlyByteBuf b) { b.writeVarInt(m.entityId); b.writeBoolean(m.combat); b.writeBoolean(m.blocking); }
        static FlagsMsg decode(FriendlyByteBuf b) { return new FlagsMsg(b.readVarInt(), b.readBoolean(), b.readBoolean()); }
        static void handle(FlagsMsg m, Supplier<NetworkEvent.Context> ctx) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> dev.bgcombat.client.ClientNetworkHandler.onFlags(m));
        }
    }

    public record SelfStateMsg(int type, int ticks, int duration, int hover, float guard, int nextCombo, int[] dash, int block, int ability, int ability2, int ability3) {
        static void encode(SelfStateMsg m, FriendlyByteBuf b) {
            b.writeByte(m.type); b.writeVarInt(m.ticks); b.writeVarInt(m.duration); b.writeVarInt(m.hover);
            b.writeFloat(m.guard); b.writeVarInt(m.nextCombo); b.writeVarIntArray(m.dash); b.writeVarInt(m.block); b.writeVarInt(m.ability);
            b.writeVarInt(m.ability2);
            b.writeVarInt(m.ability3);
        }
        static SelfStateMsg decode(FriendlyByteBuf b) {
            return new SelfStateMsg(b.readByte(), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readFloat(), b.readVarInt(), b.readVarIntArray(), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt());
        }
        static void handle(SelfStateMsg m, Supplier<NetworkEvent.Context> ctx) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> dev.bgcombat.client.ClientNetworkHandler.onSelfState(m));
        }
    }

    public record ConfigMsg(CombatConfig config) {
        static void encode(ConfigMsg m, FriendlyByteBuf b) { m.config.write(b); }
        static ConfigMsg decode(FriendlyByteBuf b) { return new ConfigMsg(CombatConfig.read(b)); }
        static void handle(ConfigMsg m, Supplier<NetworkEvent.Context> ctx) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> dev.bgcombat.client.ClientNetworkHandler.onConfig(m));
        }
    }

    public static void register() {
        int id = 0;
        CHANNEL.messageBuilder(M1Msg.class, id++, NetworkDirection.PLAY_TO_SERVER).encoder(M1Msg::encode).decoder(M1Msg::decode).consumerMainThread(M1Msg::handle).add();
        CHANNEL.messageBuilder(DashMsg.class, id++, NetworkDirection.PLAY_TO_SERVER).encoder(DashMsg::encode).decoder(DashMsg::decode).consumerMainThread(DashMsg::handle).add();
        CHANNEL.messageBuilder(BlockMsg.class, id++, NetworkDirection.PLAY_TO_SERVER).encoder(BlockMsg::encode).decoder(BlockMsg::decode).consumerMainThread(BlockMsg::handle).add();
        CHANNEL.messageBuilder(CombatModeMsg.class, id++, NetworkDirection.PLAY_TO_SERVER).encoder(CombatModeMsg::encode).decoder(CombatModeMsg::decode).consumerMainThread(CombatModeMsg::handle).add();
        CHANNEL.messageBuilder(ActionMsg.class, id++, NetworkDirection.PLAY_TO_CLIENT).encoder(ActionMsg::encode).decoder(ActionMsg::decode).consumerMainThread(ActionMsg::handle).add();
        CHANNEL.messageBuilder(RejectMsg.class, id++, NetworkDirection.PLAY_TO_CLIENT).encoder(RejectMsg::encode).decoder(RejectMsg::decode).consumerMainThread(RejectMsg::handle).add();
        CHANNEL.messageBuilder(HitMsg.class, id++, NetworkDirection.PLAY_TO_CLIENT).encoder(HitMsg::encode).decoder(HitMsg::decode).consumerMainThread(HitMsg::handle).add();
        CHANNEL.messageBuilder(FlagsMsg.class, id++, NetworkDirection.PLAY_TO_CLIENT).encoder(FlagsMsg::encode).decoder(FlagsMsg::decode).consumerMainThread(FlagsMsg::handle).add();
        CHANNEL.messageBuilder(SelfStateMsg.class, id++, NetworkDirection.PLAY_TO_CLIENT).encoder(SelfStateMsg::encode).decoder(SelfStateMsg::decode).consumerMainThread(SelfStateMsg::handle).add();
        CHANNEL.messageBuilder(ConfigMsg.class, id++, NetworkDirection.PLAY_TO_CLIENT).encoder(ConfigMsg::encode).decoder(ConfigMsg::decode).consumerMainThread(ConfigMsg::handle).add();
        CHANNEL.messageBuilder(AbilityMsg.class, id++, NetworkDirection.PLAY_TO_SERVER).encoder(AbilityMsg::encode).decoder(AbilityMsg::decode).consumerMainThread(AbilityMsg::handle).add();
        CHANNEL.messageBuilder(WallImpactMsg.class, id++, NetworkDirection.PLAY_TO_CLIENT).encoder(WallImpactMsg::encode).decoder(WallImpactMsg::decode).consumerMainThread(WallImpactMsg::handle).add();
        CHANNEL.messageBuilder(SlamMsg.class, id++, NetworkDirection.PLAY_TO_CLIENT).encoder(SlamMsg::encode).decoder(SlamMsg::decode).consumerMainThread(SlamMsg::handle).add();
        CHANNEL.messageBuilder(PgMsg.class, id++, NetworkDirection.PLAY_TO_CLIENT).encoder(PgMsg::encode).decoder(PgMsg::decode).consumerMainThread(PgMsg::handle).add();
    }

    // ================================================================== senders

    private static PacketDistributor.PacketTarget audience(LivingEntity entity) {
        return PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> entity);
    }

    public static void sendAction(LivingEntity entity, CombatAction action, int seq) {
        CHANNEL.send(audience(entity), new ActionMsg(entity.getId(), action.ordinal(), seq));
    }

    public static void sendReject(ServerPlayer player, int seq) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new RejectMsg(seq));
    }

    public static void sendHit(LivingEntity attacker, LivingEntity target, HitKind kind, Vec3 pos) {
        sendHit(attacker, target, kind, pos, null);
    }

    public static void sendHit(LivingEntity attacker, LivingEntity target, HitKind kind, Vec3 pos, CombatAction reaction) {
        HitMsg msg = new HitMsg(attacker == null ? -1 : attacker.getId(), target.getId(), kind.ordinal(), pos.x, pos.y, pos.z,
                reaction == null ? -1 : reaction.ordinal());
        CHANNEL.send(audience(target), msg);
        // an attacker player that does not track the target (rare: far hitbox) still needs the feedback
        if (attacker instanceof ServerPlayer ap && ap != target) CHANNEL.send(PacketDistributor.PLAYER.with(() -> ap), msg);
    }

    public static void sendFlags(ServerPlayer player, CombatState s) {
        CHANNEL.send(audience(player), new FlagsMsg(player.getId(), s.combatMode, s.isBlockingVisual()));
    }

    public static void sendFlagsTo(ServerPlayer receiver, LivingEntity entity, CombatState s) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> receiver), new FlagsMsg(entity.getId(), s.combatMode, s.isBlockingVisual()));
    }

    public static void sendSelfState(ServerPlayer player, CombatState s) {
        long now = player.level().getGameTime();
        CombatConfig cfg = CombatConfig.get();
        int[] dash = new int[s.dashReadyAt.length];
        for (int i = 0; i < dash.length; i++) dash[i] = (int) Math.max(0, s.dashReadyAt[i] - now);
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new SelfStateMsg(
                s.type().ordinal(), s.stateTicks, s.stateDuration, s.hoverTicks,
                s.guard < 0 ? cfg.guardMax : s.guard, s.nextComboIndex, dash, (int) Math.max(0, s.blockAllowedAt - now),
                (int) Math.max(0, s.abilityReadyAt - now), (int) Math.max(0, s.ability2ReadyAt - now), (int) Math.max(0, s.ability3ReadyAt - now)));
    }

    public static void sendWallImpact(net.minecraft.world.entity.Entity e, Vec3 at, Vec3 dir, net.minecraft.world.level.block.state.BlockState state, boolean broke, int count) {
        WallImpactMsg msg = new WallImpactMsg(e.getId(), at.x, at.y, at.z, (float) dir.x, (float) dir.z,
                net.minecraft.world.level.block.Block.getId(state), broke, count);
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> e), msg);
    }

    public static void sendSlam(ServerPlayer attacker, SlamMsg msg) {
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> attacker), msg);
        if (msg.targetId() >= 0 && attacker.level().getEntity(msg.targetId()) instanceof ServerPlayer tp && tp != attacker) {
            CHANNEL.send(PacketDistributor.PLAYER.with(() -> tp), msg);
        }
    }

    /** To everybody who sees the attacker (and to it), and to a player target. */
    public static void sendPg(ServerPlayer attacker, int step, int targetId) {
        PgMsg msg = new PgMsg(attacker.getId(), step, targetId);
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> attacker), msg);
        if (targetId >= 0 && attacker.level().getEntity(targetId) instanceof ServerPlayer tp && tp != attacker) {
            CHANNEL.send(PacketDistributor.PLAYER.with(() -> tp), msg);
        }
    }

    public static void sendConfig(ServerPlayer player) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new ConfigMsg(CombatConfig.get()));
    }

    public static void sendToServer(Object msg) {
        CHANNEL.sendToServer(msg);
    }
}
