package dev.bgblades.network;

import dev.bgblades.BGBlades;
import dev.bgblades.combat.BlockSystem;
import dev.bgblades.combat.CombatAction;
import dev.bgblades.combat.CombatSystem;
import dev.bgblades.combat.DashDirection;
import dev.bgblades.combat.DashSystem;
import dev.bgblades.combat.HitKind;
import dev.bgblades.combat.M1System;
import dev.bgblades.combat.state.CombatState;
import dev.bgblades.config.CombatConfig;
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
    private static final String VERSION = "14";
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(BGBlades.MOD_ID, "main"), () -> VERSION, VERSION::equals, VERSION::equals);

    private NetworkManager() {}

    /** DashMsg.dir value asking for the dash slash (the forward dash ran into a target). */
    public static final int DASH_SLASH_CODE = 99;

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
            if (p == null) return;
            if (m.dir == DASH_SLASH_CODE) DashSystem.requestSlash(p, m.seq); // forward dash into a target
            else DashSystem.request(p, m.seq, DashDirection.byId(m.dir));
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

    /** Server -> clients: the character a player plays. */
    public record CharacterMsg(int entityId, int character) {
        static void encode(CharacterMsg m, FriendlyByteBuf b) { b.writeVarInt(m.entityId); b.writeVarInt(m.character); }
        static CharacterMsg decode(FriendlyByteBuf b) { return new CharacterMsg(b.readVarInt(), b.readVarInt()); }
        static void handle(CharacterMsg m, Supplier<NetworkEvent.Context> ctx) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> dev.bgblades.client.ClientCharacters.set(m.entityId, dev.bgblades.combat.CharacterType.byId(m.character)));
        }
    }

    /** Client -> server: play this character (key K). */
    public record SelectCharacterMsg(int character) {
        static void encode(SelectCharacterMsg m, FriendlyByteBuf b) { b.writeVarInt(m.character); }
        static SelectCharacterMsg decode(FriendlyByteBuf b) { return new SelectCharacterMsg(b.readVarInt()); }
        static void handle(SelectCharacterMsg m, Supplier<NetworkEvent.Context> ctx) {
            ServerPlayer p = ctx.get().getSender();
            if (p != null) dev.bgblades.combat.CharacterSystem.select(p, dev.bgblades.combat.CharacterType.byId(m.character));
        }
    }

    public static void sendCharacter(ServerPlayer player, dev.bgblades.combat.CharacterType c) {
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> player), new CharacterMsg(player.getId(), c.ordinal()));
    }

    public static void sendCharacterTo(ServerPlayer receiver, net.minecraft.world.entity.Entity of, dev.bgblades.combat.CharacterType c) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> receiver), new CharacterMsg(of.getId(), c.ordinal()));
    }

    public record ActionMsg(int entityId, int action, int seq) {
        static void encode(ActionMsg m, FriendlyByteBuf b) { b.writeVarInt(m.entityId); b.writeVarInt(m.action); b.writeVarInt(m.seq); }
        static ActionMsg decode(FriendlyByteBuf b) { return new ActionMsg(b.readVarInt(), b.readVarInt(), b.readVarInt()); }
        static void handle(ActionMsg m, Supplier<NetworkEvent.Context> ctx) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> dev.bgblades.client.ClientNetworkHandler.onAction(m));
        }
    }

    public record RejectMsg(int seq) {
        static void encode(RejectMsg m, FriendlyByteBuf b) { b.writeVarInt(m.seq); }
        static RejectMsg decode(FriendlyByteBuf b) { return new RejectMsg(b.readVarInt()); }
        static void handle(RejectMsg m, Supplier<NetworkEvent.Context> ctx) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> dev.bgblades.client.ClientNetworkHandler.onReject(m));
        }
    }

    /** reaction: the CombatAction the target plays (stun animations), -1 = by kind. */
    /** A hit: kind, the reaction the target plays, and which attack (and which cut of it) landed, for the effects. */
    public record HitMsg(int attackerId, int targetId, int kind, double x, double y, double z, int reaction, int action, int window) {
        static void encode(HitMsg m, FriendlyByteBuf b) {
            b.writeVarInt(m.attackerId); b.writeVarInt(m.targetId); b.writeByte(m.kind);
            b.writeDouble(m.x); b.writeDouble(m.y); b.writeDouble(m.z); b.writeVarInt(m.reaction + 1);
            b.writeVarInt(m.action + 1); b.writeByte(m.window);
        }
        static HitMsg decode(FriendlyByteBuf b) {
            return new HitMsg(b.readVarInt(), b.readVarInt(), b.readByte(), b.readDouble(), b.readDouble(), b.readDouble(), b.readVarInt() - 1,
                    b.readVarInt() - 1, b.readByte());
        }
        static void handle(HitMsg m, Supplier<NetworkEvent.Context> ctx) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> dev.bgblades.client.ClientNetworkHandler.onHit(m));
        }
    }

    public record FlagsMsg(int entityId, boolean combat, boolean blocking) {
        static void encode(FlagsMsg m, FriendlyByteBuf b) { b.writeVarInt(m.entityId); b.writeBoolean(m.combat); b.writeBoolean(m.blocking); }
        static FlagsMsg decode(FriendlyByteBuf b) { return new FlagsMsg(b.readVarInt(), b.readBoolean(), b.readBoolean()); }
        static void handle(FlagsMsg m, Supplier<NetworkEvent.Context> ctx) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> dev.bgblades.client.ClientNetworkHandler.onFlags(m));
        }
    }

    public record SelfStateMsg(int type, int ticks, int duration, int hover, float guard, int nextCombo, int[] dash, int block) {
        static void encode(SelfStateMsg m, FriendlyByteBuf b) {
            b.writeByte(m.type); b.writeVarInt(m.ticks); b.writeVarInt(m.duration); b.writeVarInt(m.hover);
            b.writeFloat(m.guard); b.writeVarInt(m.nextCombo); b.writeVarIntArray(m.dash); b.writeVarInt(m.block);
        }
        static SelfStateMsg decode(FriendlyByteBuf b) {
            return new SelfStateMsg(b.readByte(), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readFloat(), b.readVarInt(), b.readVarIntArray(), b.readVarInt());
        }
        static void handle(SelfStateMsg m, Supplier<NetworkEvent.Context> ctx) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> dev.bgblades.client.ClientNetworkHandler.onSelfState(m));
        }
    }

    /**
     * The limbs of an entity: cut state of the 4 limbs (0 whole, 1 from the elbow / knee down, 2 whole limb), down on
     * the ground, regeneration progress; plus, when a limb was just cut, which one and where it flies (dir).
     */
    /** A body's limbs: what is cut, down or not, the limbs growing back (a byte each: ticks left) of growTotal. */
    public record LimbMsg(int entityId, byte[] cut, boolean downed, int regenLeft, int regenTotal, int severed, byte severedTo,
                          float dirX, float dirZ) {
        static void encode(LimbMsg m, FriendlyByteBuf b) {
            b.writeVarInt(m.entityId); b.writeByteArray(m.cut); b.writeBoolean(m.downed); b.writeVarInt(m.regenLeft);
            b.writeVarInt(m.regenTotal); b.writeByte(m.severed); b.writeByte(m.severedTo); b.writeFloat(m.dirX); b.writeFloat(m.dirZ);
        }
        static LimbMsg decode(FriendlyByteBuf b) {
            return new LimbMsg(b.readVarInt(), b.readByteArray(8), b.readBoolean(), b.readVarInt(), b.readVarInt(), b.readByte(), b.readByte(),
                    b.readFloat(), b.readFloat());
        }
        static void handle(LimbMsg m, Supplier<NetworkEvent.Context> ctx) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> dev.bgblades.client.ClientLimbs.onMessage(m));
        }
    }

    /** An ability key (index: 0 = ability 1). */
    public record AbilityMsg(int ability, int seq) {
        static void encode(AbilityMsg m, FriendlyByteBuf b) { b.writeVarInt(m.ability); b.writeVarInt(m.seq); }
        static AbilityMsg decode(FriendlyByteBuf b) { return new AbilityMsg(b.readVarInt(), b.readVarInt()); }
        static void handle(AbilityMsg m, Supplier<NetworkEvent.Context> ctx) {
            ServerPlayer p = ctx.get().getSender();
            // Malakor: ability 1 is the eye gouge, ability 2 the storm of cuts (the others are not his yet)
            if (p != null && dev.bgblades.combat.CharacterSystem.of(p) == dev.bgblades.combat.CharacterType.MALAKOR) {
                if (m.ability == 0) dev.bgblades.combat.MkStrikeSystem.request(p, m.seq);
                else if (m.ability == 1) dev.bgblades.combat.MkStormSystem.request(p, m.seq);
                else if (m.ability == 2) dev.bgblades.combat.MkReaperSystem.request(p, m.seq);
                else if (m.ability == 3) dev.bgblades.combat.MkCounterSystem.request(p, m.seq);
                else if (m.ability != 10) sendReject(p, m.seq);
                return;
            }
            // Seiran: ability 1 is the barrage (the others are not his yet)
            if (p != null && dev.bgblades.combat.CharacterSystem.of(p) == dev.bgblades.combat.CharacterType.SEIRAN) {
                if (m.ability == 0) dev.bgblades.combat.SrBarrageSystem.request(p, m.seq);
                else if (m.ability == 1) dev.bgblades.combat.SrRushSystem.request(p, m.seq);
                else if (m.ability != 10) sendReject(p, m.seq);
                return;
            }
            // the rest belong to the blade demon
            if (p != null && dev.bgblades.combat.CharacterSystem.of(p) != dev.bgblades.combat.CharacterType.BLADES) {
                sendReject(p, m.seq);
                return;
            }
            // ability 1 is the shadow slash now (the impale is kept but no key starts it); 10 = its key let go
            if (p != null && m.ability == 0) dev.bgblades.combat.ShadowSlashSystem.request(p, m.seq);
            if (p != null && m.ability == 10) dev.bgblades.combat.ShadowSlashSystem.release(p);
            // ability 2 is the sky skewer now (the tendrils are kept but no key starts them)
            // ability 2 is the black whirl now (the sky skewer is kept but no key starts it)
            if (p != null && m.ability == 1) dev.bgblades.combat.SpinSystem.request(p, m.seq);
            // ability 3 is the dark leap now (the impale rush is kept but no key starts it)
            if (p != null && m.ability == 2) dev.bgblades.combat.LeapSystem.request(p, m.seq);
            // ability 4 is the dark wings now (the counter, the garden of blades and the blade flurry are kept but no
            // key starts them); pressed again in flight: the dive
            if (p != null && m.ability == 3) dev.bgblades.combat.WingsSystem.request(p, m.seq);
        }
    }

    /** The impale of an attacker: phase (ImpaleSystem.STAB/HIT/THROW/MISS/END), its target, the cooldown left. */
    public record ImpaleMsg(int attackerId, int targetId, int phase, int cooldown) {
        static void encode(ImpaleMsg m, FriendlyByteBuf b) {
            b.writeVarInt(m.attackerId); b.writeVarInt(m.targetId + 1); b.writeByte(m.phase); b.writeVarInt(m.cooldown);
        }
        static ImpaleMsg decode(FriendlyByteBuf b) {
            return new ImpaleMsg(b.readVarInt(), b.readVarInt() - 1, b.readByte(), b.readVarInt());
        }
        static void handle(ImpaleMsg m, Supplier<NetworkEvent.Context> ctx) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> dev.bgblades.client.ClientImpale.onMessage(m));
        }
    }

    /** The tendrils of an attacker: phase (TendrilSystem.CAST/MISS/PIERCE/SLAM/IMPACT/END), its target, the cooldown
     *  left, a direction (cast: the look; pierced and after: the flat way to the target) and a length / radius. */
    public record TendrilMsg(int attackerId, int targetId, int phase, int cooldown, float dx, float dy, float dz, float length) {
        static void encode(TendrilMsg m, FriendlyByteBuf b) {
            b.writeVarInt(m.attackerId); b.writeVarInt(m.targetId + 1); b.writeByte(m.phase); b.writeVarInt(m.cooldown);
            b.writeFloat(m.dx); b.writeFloat(m.dy); b.writeFloat(m.dz); b.writeFloat(m.length);
        }
        static TendrilMsg decode(FriendlyByteBuf b) {
            return new TendrilMsg(b.readVarInt(), b.readVarInt() - 1, b.readByte(), b.readVarInt(), b.readFloat(), b.readFloat(), b.readFloat(), b.readFloat());
        }
        static void handle(TendrilMsg m, Supplier<NetworkEvent.Context> ctx) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> dev.bgblades.client.ClientTendrils.onMessage(m));
        }
    }

    /** Ability 3 - impale rush: phase (RushSystem.*), target, cooldown left, a vector (the look), a value. */
    public record RushMsg(int attackerId, int targetId, int phase, int cooldown, float dx, float dy, float dz, float value) {
        static void encode(RushMsg m, FriendlyByteBuf b) {
            b.writeVarInt(m.attackerId); b.writeVarInt(m.targetId + 1); b.writeByte(m.phase); b.writeVarInt(m.cooldown);
            b.writeFloat(m.dx); b.writeFloat(m.dy); b.writeFloat(m.dz); b.writeFloat(m.value);
        }
        static RushMsg decode(FriendlyByteBuf b) {
            return new RushMsg(b.readVarInt(), b.readVarInt() - 1, b.readByte(), b.readVarInt(), b.readFloat(), b.readFloat(), b.readFloat(), b.readFloat());
        }
        static void handle(RushMsg m, Supplier<NetworkEvent.Context> ctx) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> dev.bgblades.client.ClientRush.onMessage(m));
        }
    }

    /** Ability 3 - the rushing client's blade has run into a body: the server checks it and holds it. */
    public record RushHitMsg(int targetId, int seq) {
        static void encode(RushHitMsg m, FriendlyByteBuf b) {
            b.writeVarInt(m.targetId + 1); b.writeVarInt(m.seq);
        }
        static RushHitMsg decode(FriendlyByteBuf b) {
            return new RushHitMsg(b.readVarInt() - 1, b.readVarInt());
        }
        static void handle(RushHitMsg m, Supplier<NetworkEvent.Context> ctx) {
            ServerPlayer p = ctx.get().getSender();
            if (p != null) dev.bgblades.combat.RushSystem.hit(p, m.targetId);
        }
    }

    /** Ability 2 - sky skewer: phase (SkySystem.*), the one kicked up, the cooldown left. */
    public record SkyMsg(int ownerId, int targetId, int phase, int cooldown) {
        static void encode(SkyMsg m, FriendlyByteBuf b) {
            b.writeVarInt(m.ownerId); b.writeVarInt(m.targetId + 1); b.writeByte(m.phase); b.writeVarInt(m.cooldown);
        }
        static SkyMsg decode(FriendlyByteBuf b) {
            return new SkyMsg(b.readVarInt(), b.readVarInt() - 1, b.readByte(), b.readVarInt());
        }
        static void handle(SkyMsg m, Supplier<NetworkEvent.Context> ctx) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> dev.bgblades.client.ClientSky.onMessage(m));
        }
    }

    public static void sendSky(LivingEntity owner, LivingEntity target, int phase, int cooldown) {
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> owner),
                new SkyMsg(owner.getId(), target == null ? -1 : target.getId(), phase, cooldown));
        // the one in the air sees its own part too even if it no longer tracks him
        if (target instanceof ServerPlayer tp && tp != owner && !tp.hasDisconnected())
            CHANNEL.send(PacketDistributor.PLAYER.with(() -> tp), new SkyMsg(owner.getId(), target.getId(), phase, cooldown));
    }

    /** Ability 4 - blade flurry: phase (FlurrySystem.*), the body, a number (the cut, or the ticks to reach it), the cooldown left. */
    public record FlurryMsg(int ownerId, int targetId, int phase, int index, int cooldown) {
        static void encode(FlurryMsg m, FriendlyByteBuf b) {
            b.writeVarInt(m.ownerId); b.writeVarInt(m.targetId + 1); b.writeByte(m.phase); b.writeVarInt(m.index); b.writeVarInt(m.cooldown);
        }
        static FlurryMsg decode(FriendlyByteBuf b) {
            return new FlurryMsg(b.readVarInt(), b.readVarInt() - 1, b.readByte(), b.readVarInt(), b.readVarInt());
        }
        static void handle(FlurryMsg m, Supplier<NetworkEvent.Context> ctx) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> dev.bgblades.client.ClientFlurry.onMessage(m));
        }
    }

    public static void sendFlurry(LivingEntity owner, LivingEntity target, int phase, int index, int cooldown) {
        FlurryMsg m = new FlurryMsg(owner.getId(), target == null ? -1 : target.getId(), phase, index, cooldown);
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> owner), m);
        if (target instanceof ServerPlayer tp && tp != owner && !tp.hasDisconnected()) CHANNEL.send(PacketDistributor.PLAYER.with(() -> tp), m);
    }

    /** Ability 4 - the dark wings: phase (WingsSystem.*), the cooldown left, a vector (the dive: its direction;
     *  the impact: where it hit). */
    public record WingsMsg(int ownerId, int phase, int cooldown, boolean hasV, double x, double y, double z) {
        static void encode(WingsMsg m, FriendlyByteBuf b) {
            b.writeVarInt(m.ownerId); b.writeByte(m.phase); b.writeVarInt(m.cooldown);
            b.writeBoolean(m.hasV); b.writeDouble(m.x); b.writeDouble(m.y); b.writeDouble(m.z);
        }
        static WingsMsg decode(FriendlyByteBuf b) {
            return new WingsMsg(b.readVarInt(), b.readByte(), b.readVarInt(), b.readBoolean(), b.readDouble(), b.readDouble(), b.readDouble());
        }
        static void handle(WingsMsg m, Supplier<NetworkEvent.Context> ctx) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> dev.bgblades.client.ClientWings.onMessage(m));
        }
        public Vec3 v() { return hasV ? new Vec3(x, y, z) : null; }
    }

    public static void sendWings(LivingEntity owner, int phase, int cooldown, Vec3 v) {
        WingsMsg m = new WingsMsg(owner.getId(), phase, cooldown, v != null, v == null ? 0 : v.x, v == null ? 0 : v.y, v == null ? 0 : v.z);
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> owner), m);
    }

    /** Ability 2 - the black whirl: phase (SpinSystem.*), the cooldown left, where he stands. */
    public record SpinMsg(int ownerId, int phase, int cooldown, boolean hasV, double x, double y, double z) {
        static void encode(SpinMsg m, FriendlyByteBuf b) {
            b.writeVarInt(m.ownerId); b.writeByte(m.phase); b.writeVarInt(m.cooldown);
            b.writeBoolean(m.hasV); b.writeDouble(m.x); b.writeDouble(m.y); b.writeDouble(m.z);
        }
        static SpinMsg decode(FriendlyByteBuf b) {
            return new SpinMsg(b.readVarInt(), b.readByte(), b.readVarInt(), b.readBoolean(), b.readDouble(), b.readDouble(), b.readDouble());
        }
        static void handle(SpinMsg m, Supplier<NetworkEvent.Context> ctx) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> dev.bgblades.client.ClientSpin.onMessage(m));
        }
        public Vec3 v() { return hasV ? new Vec3(x, y, z) : null; }
    }

    /** Malakor's ability 2 - the storm of cuts: phase (MkStormSystem.*) and the cooldown left. */
    public record MkStormMsg(int ownerId, int phase, int cooldown, int[] doomed) {
        static void encode(MkStormMsg m, FriendlyByteBuf b) {
            b.writeVarInt(m.ownerId); b.writeByte(m.phase); b.writeVarInt(m.cooldown); b.writeVarIntArray(m.doomed);
        }
        static MkStormMsg decode(FriendlyByteBuf b) {
            return new MkStormMsg(b.readVarInt(), b.readByte(), b.readVarInt(), b.readVarIntArray());
        }
        static void handle(MkStormMsg m, Supplier<NetworkEvent.Context> ctx) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> dev.bgblades.client.ClientMkStorm.onMessage(m));
        }
    }

    public static void sendMkStorm(LivingEntity owner, int phase, int cooldown) {
        sendMkStorm(owner, phase, cooldown, new int[0]);
    }

    /** doomed: the ids of those the storm kills (the final: cut to pieces). */
    public static void sendMkStorm(LivingEntity owner, int phase, int cooldown, int[] doomed) {
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> owner), new MkStormMsg(owner.getId(), phase, cooldown, doomed));
    }

    /** Malakor's ability 4 - the counter: phase (MkCounterSystem.*: START / COUNTER / END), the cooldown left, the
     *  one it caught (COUNTER). */
    public record MkCounterMsg(int ownerId, int phase, int cooldown, int target) {
        static void encode(MkCounterMsg m, FriendlyByteBuf b) {
            b.writeVarInt(m.ownerId); b.writeByte(m.phase); b.writeVarInt(m.cooldown); b.writeVarInt(m.target);
        }
        static MkCounterMsg decode(FriendlyByteBuf b) {
            return new MkCounterMsg(b.readVarInt(), b.readByte(), b.readVarInt(), b.readVarInt());
        }
        static void handle(MkCounterMsg m, Supplier<NetworkEvent.Context> ctx) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> dev.bgblades.client.ClientMkCounter.onMessage(m));
        }
    }

    public static void sendMkCounter(LivingEntity owner, int phase, int cooldown, int target) {
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> owner), new MkCounterMsg(owner.getId(), phase, cooldown, target));
    }

    /** Seiran's ability 1 - the barrage: phase (SrBarrageSystem.*: START / END / MISS), the cooldown left, its target. */
    public record SrBarrageMsg(int ownerId, int phase, int cooldown, int target) {
        static void encode(SrBarrageMsg m, FriendlyByteBuf b) {
            b.writeVarInt(m.ownerId); b.writeByte(m.phase); b.writeVarInt(m.cooldown); b.writeVarInt(m.target);
        }
        static SrBarrageMsg decode(FriendlyByteBuf b) {
            return new SrBarrageMsg(b.readVarInt(), b.readByte(), b.readVarInt(), b.readVarInt());
        }
        static void handle(SrBarrageMsg m, Supplier<NetworkEvent.Context> ctx) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> dev.bgblades.client.fx.SeiranFx.onBarrage(m.ownerId(), m.phase(), m.cooldown(), m.target()));
        }
    }

    public static void sendSrBarrage(LivingEntity owner, int phase, int cooldown, int target) {
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> owner), new SrBarrageMsg(owner.getId(), phase, cooldown, target));
    }

    /** Malakor's ability 3 - the reaping: phase (MkReaperSystem.*: START / END) and the cooldown left. */
    public record MkReaperMsg(int ownerId, int phase, int cooldown, int target) {
        static void encode(MkReaperMsg m, FriendlyByteBuf b) {
            b.writeVarInt(m.ownerId); b.writeByte(m.phase); b.writeVarInt(m.cooldown); b.writeVarInt(m.target);
        }
        static MkReaperMsg decode(FriendlyByteBuf b) {
            return new MkReaperMsg(b.readVarInt(), b.readByte(), b.readVarInt(), b.readVarInt());
        }
        static void handle(MkReaperMsg m, Supplier<NetworkEvent.Context> ctx) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> dev.bgblades.client.ClientMkReaper.onMessage(m));
        }
    }

    public static void sendMkReaper(LivingEntity owner, int phase, int cooldown) {
        sendMkReaper(owner, phase, cooldown, -1);
    }

    /** target: the victim of the final (phase FINAL). */
    public static void sendMkReaper(LivingEntity owner, int phase, int cooldown, int target) {
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> owner), new MkReaperMsg(owner.getId(), phase, cooldown, target));
    }

    public static void sendSpin(LivingEntity owner, int phase, int cooldown, Vec3 v) {
        SpinMsg m = new SpinMsg(owner.getId(), phase, cooldown, v != null, v == null ? 0 : v.x, v == null ? 0 : v.y, v == null ? 0 : v.z);
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> owner), m);
    }

    /** Ability 3 - the dark leap: phase (LeapSystem.*), the cooldown left, a vector (the jump: its direction; the slam:
     *  where he landed). */
    public record LeapMsg(int ownerId, int phase, int cooldown, boolean hasV, double x, double y, double z) {
        static void encode(LeapMsg m, FriendlyByteBuf b) {
            b.writeVarInt(m.ownerId); b.writeByte(m.phase); b.writeVarInt(m.cooldown);
            b.writeBoolean(m.hasV); b.writeDouble(m.x); b.writeDouble(m.y); b.writeDouble(m.z);
        }
        static LeapMsg decode(FriendlyByteBuf b) {
            return new LeapMsg(b.readVarInt(), b.readByte(), b.readVarInt(), b.readBoolean(), b.readDouble(), b.readDouble(), b.readDouble());
        }
        static void handle(LeapMsg m, Supplier<NetworkEvent.Context> ctx) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> dev.bgblades.client.ClientLeap.onMessage(m));
        }
        public Vec3 v() { return hasV ? new Vec3(x, y, z) : null; }
    }

    public static void sendLeap(LivingEntity owner, int phase, int cooldown, Vec3 v) {
        LeapMsg m = new LeapMsg(owner.getId(), phase, cooldown, v != null, v == null ? 0 : v.x, v == null ? 0 : v.y, v == null ? 0 : v.z);
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> owner), m);
    }

    /** The leap came down here: from the leaper's client. */
    public record LeapHitMsg(double x, double y, double z) {
        static void encode(LeapHitMsg m, FriendlyByteBuf b) { b.writeDouble(m.x); b.writeDouble(m.y); b.writeDouble(m.z); }
        static LeapHitMsg decode(FriendlyByteBuf b) { return new LeapHitMsg(b.readDouble(), b.readDouble(), b.readDouble()); }
        static void handle(LeapHitMsg m, Supplier<NetworkEvent.Context> ctx) {
            ServerPlayer p = ctx.get().getSender();
            if (p != null) dev.bgblades.combat.LeapSystem.landed(p, new Vec3(m.x, m.y, m.z));
        }
    }

    /** The dive hit something (the ground, a wall) here: from the diver's client. */
    public record WingsHitMsg(double x, double y, double z) {
        static void encode(WingsHitMsg m, FriendlyByteBuf b) { b.writeDouble(m.x); b.writeDouble(m.y); b.writeDouble(m.z); }
        static WingsHitMsg decode(FriendlyByteBuf b) { return new WingsHitMsg(b.readDouble(), b.readDouble(), b.readDouble()); }
        static void handle(WingsHitMsg m, Supplier<NetworkEvent.Context> ctx) {
            ServerPlayer p = ctx.get().getSender();
            if (p != null) dev.bgblades.combat.WingsSystem.diveHit(p, new Vec3(m.x, m.y, m.z));
        }
    }

    /** Malakor's ability 1 - the eye gouge: phase (MkStrikeSystem.*), the body, the cooldown left, and for the
     *  teleports where he vanished (from) and came out (to); for the impact, from = where it hit the ground. */
    public record MkStrikeMsg(int ownerId, int targetId, int phase, int cooldown, boolean hasFrom, double fx, double fy, double fz,
                              boolean hasTo, double tx, double ty, double tz) {
        static void encode(MkStrikeMsg m, FriendlyByteBuf b) {
            b.writeVarInt(m.ownerId); b.writeVarInt(m.targetId + 1); b.writeByte(m.phase); b.writeVarInt(m.cooldown);
            b.writeBoolean(m.hasFrom); b.writeDouble(m.fx); b.writeDouble(m.fy); b.writeDouble(m.fz);
            b.writeBoolean(m.hasTo); b.writeDouble(m.tx); b.writeDouble(m.ty); b.writeDouble(m.tz);
        }
        static MkStrikeMsg decode(FriendlyByteBuf b) {
            return new MkStrikeMsg(b.readVarInt(), b.readVarInt() - 1, b.readByte(), b.readVarInt(),
                    b.readBoolean(), b.readDouble(), b.readDouble(), b.readDouble(), b.readBoolean(), b.readDouble(), b.readDouble(), b.readDouble());
        }
        static void handle(MkStrikeMsg m, Supplier<NetworkEvent.Context> ctx) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> dev.bgblades.client.ClientMkStrike.onMessage(m));
        }
        public Vec3 from() { return hasFrom ? new Vec3(fx, fy, fz) : null; }
        public Vec3 to() { return hasTo ? new Vec3(tx, ty, tz) : null; }
    }

    public static void sendMkStrike(LivingEntity owner, LivingEntity target, int phase, int cooldown, Vec3 from, Vec3 to) {
        MkStrikeMsg m = new MkStrikeMsg(owner.getId(), target == null ? -1 : target.getId(), phase, cooldown,
                from != null, from == null ? 0 : from.x, from == null ? 0 : from.y, from == null ? 0 : from.z,
                to != null, to == null ? 0 : to.x, to == null ? 0 : to.y, to == null ? 0 : to.z);
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> owner), m);
        if (target instanceof ServerPlayer tp && tp != owner && !tp.hasDisconnected()) CHANNEL.send(PacketDistributor.PLAYER.with(() -> tp), m);
    }

    /** Ability 4 - garden of blades: phase (ForestSystem.*), the body (or none), a point (the ring's centre, a blade's foot), the cooldown left. */
    public record ForestMsg(int ownerId, int targetId, int phase, double x, double y, double z, int cooldown) {
        static void encode(ForestMsg m, FriendlyByteBuf b) {
            b.writeVarInt(m.ownerId); b.writeVarInt(m.targetId + 1); b.writeByte(m.phase);
            b.writeDouble(m.x); b.writeDouble(m.y); b.writeDouble(m.z); b.writeVarInt(m.cooldown);
        }
        static ForestMsg decode(FriendlyByteBuf b) {
            return new ForestMsg(b.readVarInt(), b.readVarInt() - 1, b.readByte(), b.readDouble(), b.readDouble(), b.readDouble(), b.readVarInt());
        }
        static void handle(ForestMsg m, Supplier<NetworkEvent.Context> ctx) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> dev.bgblades.client.ClientForest.onMessage(m));
        }
    }

    public static void sendForest(LivingEntity owner, LivingEntity target, int phase, net.minecraft.world.phys.Vec3 at, int cooldown) {
        ForestMsg m = new ForestMsg(owner.getId(), target == null ? -1 : target.getId(), phase, at.x, at.y, at.z, cooldown);
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> owner), m);
    }

    /** Ability 1 - shadow slash: phase (ShadowSlashSystem.*), the one cut, the cooldown left. */
    public record SlashMsg(int ownerId, int targetId, int phase, int cooldown) {
        static void encode(SlashMsg m, FriendlyByteBuf b) {
            b.writeVarInt(m.ownerId); b.writeVarInt(m.targetId + 1); b.writeByte(m.phase); b.writeVarInt(m.cooldown);
        }
        static SlashMsg decode(FriendlyByteBuf b) {
            return new SlashMsg(b.readVarInt(), b.readVarInt() - 1, b.readByte(), b.readVarInt());
        }
        static void handle(SlashMsg m, Supplier<NetworkEvent.Context> ctx) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> dev.bgblades.client.ClientSlash.onMessage(m));
        }
    }

    public static void sendSlash(LivingEntity owner, LivingEntity target, int phase, int cooldown) {
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> owner),
                new SlashMsg(owner.getId(), target == null ? -1 : target.getId(), phase, cooldown));
    }

    /** Ability 1 - the dashing client has run into a body: the server checks it and cuts it. */
    public record SlashHitMsg(int targetId) {
        static void encode(SlashHitMsg m, FriendlyByteBuf b) {
            b.writeVarInt(m.targetId + 1);
        }
        static SlashHitMsg decode(FriendlyByteBuf b) {
            return new SlashHitMsg(b.readVarInt() - 1);
        }
        static void handle(SlashHitMsg m, Supplier<NetworkEvent.Context> ctx) {
            ServerPlayer p = ctx.get().getSender();
            if (p != null) dev.bgblades.combat.ShadowSlashSystem.hit(p, m.targetId);
        }
    }

    /** Ability 4 - counter attack: phase (CounterSystem.*), the one countered, the cooldown left. */
    public record CounterMsg(int ownerId, int targetId, int phase, int cooldown) {
        static void encode(CounterMsg m, FriendlyByteBuf b) {
            b.writeVarInt(m.ownerId); b.writeVarInt(m.targetId + 1); b.writeByte(m.phase); b.writeVarInt(m.cooldown);
        }
        static CounterMsg decode(FriendlyByteBuf b) {
            return new CounterMsg(b.readVarInt(), b.readVarInt() - 1, b.readByte(), b.readVarInt());
        }
        static void handle(CounterMsg m, Supplier<NetworkEvent.Context> ctx) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> dev.bgblades.client.ClientCounter.onMessage(m));
        }
    }

    public static void sendCounter(LivingEntity owner, LivingEntity target, int phase, int cooldown) {
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> owner),
                new CounterMsg(owner.getId(), target == null ? -1 : target.getId(), phase, cooldown));
    }

    public static void sendRush(LivingEntity attacker, LivingEntity target, int phase, int cooldown, Vec3 dir, float value) {
        Vec3 d = dir == null ? Vec3.ZERO : dir;
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> attacker),
                new RushMsg(attacker.getId(), target == null ? -1 : target.getId(), phase, cooldown, (float) d.x, (float) d.y, (float) d.z, value));
    }

    public static void sendTendril(LivingEntity attacker, LivingEntity target, int phase, int cooldown, Vec3 dir, float length) {
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> attacker),
                new TendrilMsg(attacker.getId(), target == null ? -1 : target.getId(), phase, cooldown, (float) dir.x, (float) dir.y, (float) dir.z, length));
    }

    public static void sendImpale(LivingEntity attacker, LivingEntity target, int phase, int cooldown) {
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> attacker),
                new ImpaleMsg(attacker.getId(), target == null ? -1 : target.getId(), phase, cooldown));
    }

    /** Key R: regenerate. */
    public record RegenMsg(int seq) {
        static void encode(RegenMsg m, FriendlyByteBuf b) { b.writeVarInt(m.seq); }
        static RegenMsg decode(FriendlyByteBuf b) { return new RegenMsg(b.readVarInt()); }
        static void handle(RegenMsg m, Supplier<NetworkEvent.Context> ctx) {
            ServerPlayer p = ctx.get().getSender();
            if (p != null) dev.bgblades.combat.LimbSystem.requestRegen(p);
        }
    }

    public static void sendLimbs(LivingEntity e, dev.bgblades.combat.LimbSystem.Limbs l, int severed, byte to, Vec3 dir) {
        LimbMsg msg = new LimbMsg(e.getId(), l.cut.clone(), l.downed, dev.bgblades.combat.LimbSystem.packGrow(l),
                CombatConfig.get().regenTicks, severed, to, (float) dir.x, (float) dir.z);
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> e), msg);
    }

    public static void sendLimbsTo(ServerPlayer viewer, LivingEntity e, dev.bgblades.combat.LimbSystem.Limbs l) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> viewer),
                new LimbMsg(e.getId(), l.cut.clone(), l.downed, dev.bgblades.combat.LimbSystem.packGrow(l), CombatConfig.get().regenTicks,
                        -1, (byte) 0, 0f, 0f));
    }

    public record ConfigMsg(CombatConfig config) {
        static void encode(ConfigMsg m, FriendlyByteBuf b) { m.config.write(b); }
        static ConfigMsg decode(FriendlyByteBuf b) { return new ConfigMsg(CombatConfig.read(b)); }
        static void handle(ConfigMsg m, Supplier<NetworkEvent.Context> ctx) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> dev.bgblades.client.ClientNetworkHandler.onConfig(m));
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
        CHANNEL.messageBuilder(LimbMsg.class, id++, NetworkDirection.PLAY_TO_CLIENT).encoder(LimbMsg::encode).decoder(LimbMsg::decode).consumerMainThread(LimbMsg::handle).add();
        CHANNEL.messageBuilder(RegenMsg.class, id++, NetworkDirection.PLAY_TO_SERVER).encoder(RegenMsg::encode).decoder(RegenMsg::decode).consumerMainThread(RegenMsg::handle).add();
        CHANNEL.messageBuilder(AbilityMsg.class, id++, NetworkDirection.PLAY_TO_SERVER).encoder(AbilityMsg::encode).decoder(AbilityMsg::decode).consumerMainThread(AbilityMsg::handle).add();
        CHANNEL.messageBuilder(ImpaleMsg.class, id++, NetworkDirection.PLAY_TO_CLIENT).encoder(ImpaleMsg::encode).decoder(ImpaleMsg::decode).consumerMainThread(ImpaleMsg::handle).add();
        CHANNEL.messageBuilder(CharacterMsg.class, id++, NetworkDirection.PLAY_TO_CLIENT).encoder(CharacterMsg::encode).decoder(CharacterMsg::decode).consumerMainThread(CharacterMsg::handle).add();
        CHANNEL.messageBuilder(SelectCharacterMsg.class, id++, NetworkDirection.PLAY_TO_SERVER).encoder(SelectCharacterMsg::encode).decoder(SelectCharacterMsg::decode).consumerMainThread(SelectCharacterMsg::handle).add();
        CHANNEL.messageBuilder(RushMsg.class, id++, NetworkDirection.PLAY_TO_CLIENT).encoder(RushMsg::encode).decoder(RushMsg::decode).consumerMainThread(RushMsg::handle).add();
        CHANNEL.messageBuilder(CounterMsg.class, id++, NetworkDirection.PLAY_TO_CLIENT).encoder(CounterMsg::encode).decoder(CounterMsg::decode).consumerMainThread(CounterMsg::handle).add();
        CHANNEL.messageBuilder(SkyMsg.class, id++, NetworkDirection.PLAY_TO_CLIENT).encoder(SkyMsg::encode).decoder(SkyMsg::decode).consumerMainThread(SkyMsg::handle).add();
        CHANNEL.messageBuilder(FlurryMsg.class, id++, NetworkDirection.PLAY_TO_CLIENT).encoder(FlurryMsg::encode).decoder(FlurryMsg::decode).consumerMainThread(FlurryMsg::handle).add();
        CHANNEL.messageBuilder(ForestMsg.class, id++, NetworkDirection.PLAY_TO_CLIENT).encoder(ForestMsg::encode).decoder(ForestMsg::decode).consumerMainThread(ForestMsg::handle).add();
        CHANNEL.messageBuilder(SlashMsg.class, id++, NetworkDirection.PLAY_TO_CLIENT).encoder(SlashMsg::encode).decoder(SlashMsg::decode).consumerMainThread(SlashMsg::handle).add();
        CHANNEL.messageBuilder(SlashHitMsg.class, id++, NetworkDirection.PLAY_TO_SERVER).encoder(SlashHitMsg::encode).decoder(SlashHitMsg::decode).consumerMainThread(SlashHitMsg::handle).add();
        CHANNEL.messageBuilder(RushHitMsg.class, id++, NetworkDirection.PLAY_TO_SERVER).encoder(RushHitMsg::encode).decoder(RushHitMsg::decode).consumerMainThread(RushHitMsg::handle).add();
        CHANNEL.messageBuilder(TendrilMsg.class, id++, NetworkDirection.PLAY_TO_CLIENT).encoder(TendrilMsg::encode).decoder(TendrilMsg::decode).consumerMainThread(TendrilMsg::handle).add();
        CHANNEL.messageBuilder(WingsMsg.class, id++, NetworkDirection.PLAY_TO_CLIENT).encoder(WingsMsg::encode).decoder(WingsMsg::decode).consumerMainThread(WingsMsg::handle).add();
        CHANNEL.messageBuilder(WingsHitMsg.class, id++, NetworkDirection.PLAY_TO_SERVER).encoder(WingsHitMsg::encode).decoder(WingsHitMsg::decode).consumerMainThread(WingsHitMsg::handle).add();
        CHANNEL.messageBuilder(SpinMsg.class, id++, NetworkDirection.PLAY_TO_CLIENT).encoder(SpinMsg::encode).decoder(SpinMsg::decode).consumerMainThread(SpinMsg::handle).add();
        CHANNEL.messageBuilder(MkStormMsg.class, id++, NetworkDirection.PLAY_TO_CLIENT).encoder(MkStormMsg::encode).decoder(MkStormMsg::decode).consumerMainThread(MkStormMsg::handle).add();
        CHANNEL.messageBuilder(LeapMsg.class, id++, NetworkDirection.PLAY_TO_CLIENT).encoder(LeapMsg::encode).decoder(LeapMsg::decode).consumerMainThread(LeapMsg::handle).add();
        CHANNEL.messageBuilder(LeapHitMsg.class, id++, NetworkDirection.PLAY_TO_SERVER).encoder(LeapHitMsg::encode).decoder(LeapHitMsg::decode).consumerMainThread(LeapHitMsg::handle).add();
        CHANNEL.messageBuilder(MkStrikeMsg.class, id++, NetworkDirection.PLAY_TO_CLIENT).encoder(MkStrikeMsg::encode).decoder(MkStrikeMsg::decode).consumerMainThread(MkStrikeMsg::handle).add();
        CHANNEL.messageBuilder(MkReaperMsg.class, id++, NetworkDirection.PLAY_TO_CLIENT).encoder(MkReaperMsg::encode).decoder(MkReaperMsg::decode).consumerMainThread(MkReaperMsg::handle).add();
        CHANNEL.messageBuilder(MkCounterMsg.class, id++, NetworkDirection.PLAY_TO_CLIENT).encoder(MkCounterMsg::encode).decoder(MkCounterMsg::decode).consumerMainThread(MkCounterMsg::handle).add();
        CHANNEL.messageBuilder(SrBarrageMsg.class, id++, NetworkDirection.PLAY_TO_CLIENT).encoder(SrBarrageMsg::encode).decoder(SrBarrageMsg::decode).consumerMainThread(SrBarrageMsg::handle).add();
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
        sendHit(attacker, target, kind, pos, reaction, null, 0);
    }

    public static void sendHit(LivingEntity attacker, LivingEntity target, HitKind kind, Vec3 pos, CombatAction reaction,
                               CombatAction action, int window) {
        HitMsg msg = new HitMsg(attacker == null ? -1 : attacker.getId(), target.getId(), kind.ordinal(), pos.x, pos.y, pos.z,
                reaction == null ? -1 : reaction.ordinal(), action == null ? -1 : action.ordinal(), window);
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
                s.guard < 0 ? cfg.guardMax : s.guard, s.nextComboIndex, dash, (int) Math.max(0, s.blockAllowedAt - now)));
    }

    public static void sendConfig(ServerPlayer player) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new ConfigMsg(CombatConfig.get()));
    }

    public static void sendToServer(Object msg) {
        CHANNEL.sendToServer(msg);
    }
}
