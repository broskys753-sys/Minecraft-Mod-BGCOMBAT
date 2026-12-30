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
    private static final String VERSION = "63";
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

    /** Server -> clients: the character a player plays; intro = just chosen: his first animation is played. */
    public record CharacterMsg(int entityId, int character, boolean intro) {
        static void encode(CharacterMsg m, FriendlyByteBuf b) { b.writeVarInt(m.entityId); b.writeVarInt(m.character); b.writeBoolean(m.intro); }
        static CharacterMsg decode(FriendlyByteBuf b) { return new CharacterMsg(b.readVarInt(), b.readVarInt(), b.readBoolean()); }
        static void handle(CharacterMsg m, Supplier<NetworkEvent.Context> ctx) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> dev.bgblades.client.ClientCharacters.told(m.entityId, dev.bgblades.combat.CharacterType.byId(m.character), m.intro));
        }
    }

    public static void sendCharacter(ServerPlayer player, dev.bgblades.combat.CharacterType c, boolean intro) {
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> player), new CharacterMsg(player.getId(), c.ordinal(), intro));
    }

    public static void sendCharacterTo(ServerPlayer receiver, net.minecraft.world.entity.Entity of, dev.bgblades.combat.CharacterType c) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> receiver), new CharacterMsg(of.getId(), c.ordinal(), false));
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
            if (p == null) return;
            // 0.98: Gojo: all four
            if (dev.bgblades.combat.CharacterSystem.of(p) == dev.bgblades.combat.CharacterType.GOJO && m.ability < 4) {
                if (m.ability == 0) {
                    // 0.146: the same key while the ultimate runs: the domain
                    if (dev.bgblades.combat.SrUltimateSystem.isActive(p)) dev.bgblades.combat.GojoVoidSystem.request(p, m.seq);
                    else dev.bgblades.combat.GojoComboSystem.request(p, m.seq);
                }
                else if (m.ability == 1) {
                    // 0.188: while the ultimate runs: the blue sphere
                    if (dev.bgblades.combat.SrUltimateSystem.isActive(p)) dev.bgblades.combat.GojoBlueSystem.request(p, m.seq);
                    else dev.bgblades.combat.GojoPullSystem.request(p, m.seq);
                }
                else if (m.ability == 2) dev.bgblades.combat.GojoShotSystem.request(p, m.seq);
                // 0.190: while the ultimate runs: the purple sphere
                else if (dev.bgblades.combat.SrUltimateSystem.isActive(p)) dev.bgblades.combat.GojoPurpleSystem.request(p, m.seq);
                else dev.bgblades.combat.GojoCounterSystem.request(p, m.seq);
                return;
            }
            // 0.224: Genos: the first; 0.227: and the second
            if (dev.bgblades.combat.CharacterSystem.of(p) == dev.bgblades.combat.CharacterType.GENOS && m.ability >= 0 && m.ability < 4) {
                if (m.ability == 0) dev.bgblades.combat.GenosRushSystem.request(p, m.seq);
                else if (m.ability == 2 && dev.bgblades.combat.SrUltimateSystem.isActive(p)) dev.bgblades.combat.GenosCannonSystem.request(p, m.seq); // (0.240)
                else if (m.ability == 2) dev.bgblades.combat.GenosShotSystem.request(p, m.seq); // (0.228)
                else if (m.ability == 3 && dev.bgblades.combat.SrUltimateSystem.isActive(p)) dev.bgblades.combat.GenosFurnaceSystem.request(p, m.seq); // (0.242)
                else if (m.ability == 3) dev.bgblades.combat.GenosDropSystem.request(p, m.seq); // (0.230)
                else if (dev.bgblades.combat.SrUltimateSystem.isActive(p)) dev.bgblades.combat.GenosKickSystem.request(p, m.seq); // (0.243)
                else if (!p.onGround()) dev.bgblades.combat.GenosFlySystem.request(p, m.seq); // (0.233: jump + X)
                else dev.bgblades.combat.GenosGrabSystem.request(p, m.seq);
                return;
            }
            if (m.ability == dev.bgblades.combat.GojoBlueSystem.AGAIN) { // 0.188: the same key while the blue sphere is there
                dev.bgblades.combat.GojoBlueSystem.again(p);
                return;
            }
            if (m.ability == dev.bgblades.combat.GojoPurpleSystem.AGAIN) { // 0.190: the same key while he holds the purple one
                dev.bgblades.combat.GojoPurpleSystem.again(p);
                return;
            }
            if (m.ability == dev.bgblades.combat.GenosFlySystem.AGAIN) { // 0.233: the key of Genos' second again while he flies: the blast
                dev.bgblades.combat.GenosFlySystem.again(p);
                return;
            }
            if (m.ability == dev.bgblades.combat.GenosBlazeSystem.ARM) { // 0.232: the key of Genos' second after the blast of his first
                if (dev.bgblades.combat.CharacterSystem.of(p) == dev.bgblades.combat.CharacterType.GENOS) dev.bgblades.combat.GenosBlazeSystem.ask(p);
                return;
            }
            if (m.ability == dev.bgblades.combat.GojoRedSystem.ASK) { // 0.136: the same key during his second
                dev.bgblades.combat.GojoRedSystem.request(p);
                return;
            }
            if (m.ability == dev.bgblades.combat.SrBarrageSystem.MORE) { // 0.142: the key of Akaza's first again, at its end
                dev.bgblades.combat.SrBarrageSystem.more(p);
                return;
            }
            if (m.ability == dev.bgblades.combat.GojoShotSystem.RELEASE) { // 0.126: the key of Gojo's third has come up
                dev.bgblades.combat.GojoShotSystem.release(p);
                dev.bgblades.combat.GenosShotSystem.release(p); // (0.228: Genos' the same)
                return;
            }
            switch (m.ability) {
                case 0 -> {
                    // 0.73: the same key while the ultimate runs: the ability that belongs to it
                    // (0.77: the series and the two fists; the claws of 0.74 are put by)
                    if (dev.bgblades.combat.SrUltimateSystem.isActive(p)) {
                        if (dev.bgblades.config.CombatConfig.get().srClawsInUlt) dev.bgblades.combat.SrPunishSystem.request(p, m.seq);
                        else dev.bgblades.combat.SrRuinSystem.request(p, m.seq);
                    }
                    else dev.bgblades.combat.SrBarrageSystem.request(p, m.seq);
                }
                case 1 -> {
                    // 0.78: while the ultimate runs: the nine kicks and the heel
                    if (dev.bgblades.combat.SrUltimateSystem.isActive(p)) dev.bgblades.combat.SrLegsSystem.request(p, m.seq);
                    else dev.bgblades.combat.SrRushSystem.request(p, m.seq);
                }
                case 2 -> {
                    // 0.80: while the ultimate runs: the dark room and the star
                    if (dev.bgblades.combat.SrUltimateSystem.isActive(p)) dev.bgblades.combat.SrNovaSystem.request(p, m.seq);
                    else dev.bgblades.combat.SrCompassSystem.request(p, m.seq);
                }
                case 3 -> {
                    // 0.76: the spheres; the dragons are put by
                    // (0.79: while the ultimate runs always the spheres: the red ones)
                    if (dev.bgblades.config.CombatConfig.get().srDragonsOnG && !dev.bgblades.combat.SrUltimateSystem.isActive(p)) dev.bgblades.combat.SrDragonSystem.request(p, m.seq);
                    else dev.bgblades.combat.SrAirSystem.request(p, m.seq);
                }
                case 4 -> dev.bgblades.combat.SrUltimateSystem.request(p, m.seq);
                default -> sendReject(p, m.seq);
            }
        }
    }

    /** Akaza's ability 1 - the barrage: phase (SrBarrageSystem.*: START / END / MISS), the cooldown left, its target. */
    /** (yaw = the way the owner is turned on the server: 0.218, the one line both sides put the two on) */
    public record SrBarrageMsg(int ownerId, int phase, int cooldown, int target, float yaw) {
        static void encode(SrBarrageMsg m, FriendlyByteBuf b) {
            b.writeVarInt(m.ownerId); b.writeByte(m.phase); b.writeVarInt(m.cooldown); b.writeVarInt(m.target); b.writeFloat(m.yaw);
        }
        static SrBarrageMsg decode(FriendlyByteBuf b) {
            return new SrBarrageMsg(b.readVarInt(), b.readByte(), b.readVarInt(), b.readVarInt(), b.readFloat());
        }
        static void handle(SrBarrageMsg m, Supplier<NetworkEvent.Context> ctx) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> dev.bgblades.client.fx.AkazaFx.onBarrage(m.ownerId(), m.phase(), m.cooldown(), m.target(), m.yaw()));
        }
    }

    public static void sendSrBarrage(LivingEntity owner, int phase, int cooldown, int target) {
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> owner), new SrBarrageMsg(owner.getId(), phase, cooldown, target, owner.getYRot()));
    }

    /** The same to one player only. */
    public static void sendSrBarrageTo(ServerPlayer to, LivingEntity owner, int phase, int cooldown) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> to), new SrBarrageMsg(owner.getId(), phase, cooldown, -1, owner.getYRot()));
    }

    /** 0.76: a sphere of Akaza's ability 4. what: 0-15 a big one leaves (its number), 16-31 a small one; -1 it has turned;
     *  -2 it bursts on a block (dir = the face), -3 it dies out, 256 + id = it bursts on that entity. */
    public record SrOrbMsg(int owner, int id, int what, Vec3 pos, Vec3 dir) {
        static void encode(SrOrbMsg m, FriendlyByteBuf b) {
            b.writeVarInt(m.owner); b.writeVarInt(m.id); b.writeVarInt(m.what + 3);
            b.writeDouble(m.pos.x); b.writeDouble(m.pos.y); b.writeDouble(m.pos.z);
            b.writeFloat((float) m.dir.x); b.writeFloat((float) m.dir.y); b.writeFloat((float) m.dir.z);
        }
        static SrOrbMsg decode(FriendlyByteBuf b) {
            return new SrOrbMsg(b.readVarInt(), b.readVarInt(), b.readVarInt() - 3, new Vec3(b.readDouble(), b.readDouble(), b.readDouble()), new Vec3(b.readFloat(), b.readFloat(), b.readFloat()));
        }
        static void handle(SrOrbMsg m, Supplier<NetworkEvent.Context> ctx) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> dev.bgblades.client.fx.SrAirFx.onOrb(m.owner(), m.id(), m.what(), m.pos(), m.dir()));
        }
    }

    public static void sendSrOrb(LivingEntity owner, int id, int what, Vec3 pos, Vec3 dir) {
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> owner), new SrOrbMsg(owner.getId(), id, what, pos, dir));
    }

    /** 0.126: the red sphere of Gojo's third ability (GojoShotSystem): it leaves (LEAVES), bursts on a block (WALL, dir = the face), dies out
     *  (OUT), or the id of whoever it struck. 0.162: BENDS = where it is after this tick, dir = its way; LEAVES_ULT = the one of the ultimate. */
    public record ShotMsg(int owner, int id, int what, Vec3 pos, Vec3 dir) {
        static void encode(ShotMsg m, FriendlyByteBuf b) {
            b.writeVarInt(m.owner); b.writeVarInt(m.id); b.writeVarInt(m.what + 9);
            b.writeDouble(m.pos.x); b.writeDouble(m.pos.y); b.writeDouble(m.pos.z);
            b.writeFloat((float) m.dir.x); b.writeFloat((float) m.dir.y); b.writeFloat((float) m.dir.z);
        }
        static ShotMsg decode(FriendlyByteBuf b) {
            return new ShotMsg(b.readVarInt(), b.readVarInt(), b.readVarInt() - 9, new Vec3(b.readDouble(), b.readDouble(), b.readDouble()), new Vec3(b.readFloat(), b.readFloat(), b.readFloat()));
        }
        static void handle(ShotMsg m, Supplier<NetworkEvent.Context> ctx) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> {
                if (m.id() == dev.bgblades.combat.GenosFlySystem.BLAST) dev.bgblades.client.fx.GenosFlyFx.fire(m.owner(), m.dir()); // (0.233)
                else if (m.id() >= dev.bgblades.combat.GenosShotSystem.IDS) dev.bgblades.client.fx.GenosShotFx.onShot(m.owner(), m.id(), m.what(), m.pos(), m.dir()); // (0.228)
                else if (m.what() <= dev.bgblades.combat.GojoPurpleSystem.LEAVES) dev.bgblades.client.fx.GojoPurpleFx.onShot(m.owner(), m.id(), m.what(), m.pos(), m.dir()); // (0.190)
                else dev.bgblades.client.fx.GojoShotFx.onShot(m.owner(), m.id(), m.what(), m.pos(), m.dir());
            });
        }
    }

    public static void sendShot(LivingEntity owner, int id, int what, Vec3 pos, Vec3 dir) {
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> owner), new ShotMsg(owner.getId(), id, what, pos, dir));
    }

    /** 0.136: the red variant of Gojo's second ability begins; where it is played. */
    public record RedMsg(int owner, int target, dev.bgblades.combat.GojoRedSystem.Frame frame) {
        static void encode(RedMsg m, FriendlyByteBuf b) {
            var f = m.frame;
            b.writeVarInt(m.owner); b.writeVarInt(m.target);
            b.writeDouble(f.x()); b.writeDouble(f.y()); b.writeDouble(f.z());
            b.writeFloat(f.yaw()); b.writeFloat(f.gap()); b.writeDouble(f.itsY()); b.writeFloat(f.back()); b.writeDouble(f.backY());
        }
        static RedMsg decode(FriendlyByteBuf b) {
            return new RedMsg(b.readVarInt(), b.readVarInt(), new dev.bgblades.combat.GojoRedSystem.Frame(b.readDouble(), b.readDouble(), b.readDouble(),
                    b.readFloat(), b.readFloat(), b.readDouble(), b.readFloat(), b.readDouble()));
        }
        static void handle(RedMsg m, Supplier<NetworkEvent.Context> ctx) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> dev.bgblades.client.fx.AkazaFx.onRed(m.owner(), m.target(), m.frame()));
        }
    }

    public static void sendRedTo(ServerPlayer to, LivingEntity owner, LivingEntity target, dev.bgblades.combat.GojoRedSystem.Frame frame) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> to), new RedMsg(owner.getId(), target.getId(), frame));
    }

    /** 0.92: Gojo's counter: somebody has struck him; where the film of it is played (GojoCounterSystem.Frame). */
    public record CounterMsg(int owner, int target, int cooldown, dev.bgblades.combat.GojoCounterSystem.Frame frame) {
        static void encode(CounterMsg m, FriendlyByteBuf b) {
            b.writeVarInt(m.owner); b.writeVarInt(m.target); b.writeVarInt(m.cooldown);
            b.writeDouble(m.frame.x()); b.writeDouble(m.frame.y()); b.writeDouble(m.frame.z());
            for (float f : new float[]{m.frame.yaw(), m.frame.low(), m.frame.wide(), m.frame.far(), m.frame.floor(), m.frame.own()}) b.writeFloat(f);
        }
        static CounterMsg decode(FriendlyByteBuf b) {
            return new CounterMsg(b.readVarInt(), b.readVarInt(), b.readVarInt(), new dev.bgblades.combat.GojoCounterSystem.Frame(b.readDouble(), b.readDouble(), b.readDouble(),
                    b.readFloat(), b.readFloat(), b.readFloat(), b.readFloat(), b.readFloat(), b.readFloat()));
        }
        static void handle(CounterMsg m, Supplier<NetworkEvent.Context> ctx) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> dev.bgblades.client.fx.AkazaFx.onCounter(m.owner(), m.target(), m.cooldown(), m.frame()));
        }
    }

    public static void sendCounter(LivingEntity owner, LivingEntity target, int cooldown, dev.bgblades.combat.GojoCounterSystem.Frame frame) {
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> owner), new CounterMsg(owner.getId(), target.getId(), cooldown, frame));
    }

    /** 0.243: Genos is thrown at his target (-1 = nobody): where the two of them will be (GenosKickSystem). */
    public record KickMsg(int owner, int target, int cooldown, dev.bgblades.combat.GenosKickSystem.Frame frame) {
        static void encode(KickMsg m, FriendlyByteBuf b) {
            b.writeVarInt(m.owner); b.writeInt(m.target); b.writeVarInt(m.cooldown);
            var f = m.frame;
            b.writeDouble(f.x()); b.writeDouble(f.y()); b.writeDouble(f.z());
            b.writeFloat(f.yaw()); b.writeBoolean(f.caught());
            for (float q : new float[]{f.d(), f.dy(), f.wide(), f.tall(), f.push(), f.rise(), f.on(), f.own(), f.floor()}) b.writeFloat(q);
            b.writeVarInt(f.way().length);
            for (float q : f.way()) b.writeFloat(q);
        }
        static KickMsg decode(FriendlyByteBuf b) {
            int owner = b.readVarInt(), target = b.readInt(), cooldown = b.readVarInt();
            var f = new dev.bgblades.combat.GenosKickSystem.Frame(b.readDouble(), b.readDouble(), b.readDouble(), b.readFloat(), b.readBoolean(),
                    b.readFloat(), b.readFloat(), b.readFloat(), b.readFloat(), b.readFloat(), b.readFloat(), b.readFloat(), b.readFloat(), b.readFloat());
            float[] way = new float[Math.min(200, b.readVarInt())];
            for (int i = 0; i < way.length; i++) way[i] = b.readFloat();
            return new KickMsg(owner, target, cooldown, f.along(way));
        }
        static void handle(KickMsg m, Supplier<NetworkEvent.Context> ctx) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> dev.bgblades.client.fx.AkazaFx.onKick(m.owner(), m.target(), m.cooldown(), m.frame()));
        }
    }

    public static void sendKick(LivingEntity owner, int target, int cooldown, dev.bgblades.combat.GenosKickSystem.Frame frame) {
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> owner), new KickMsg(owner.getId(), target, cooldown, frame));
    }

    /** 0.227: Genos' arm has its target by the throat and goes off (GenosGrabSystem). */
    public record GrabMsg(int owner, int target, int cooldown, dev.bgblades.combat.GenosGrabSystem.Frame frame) {
        static void encode(GrabMsg m, FriendlyByteBuf b) {
            b.writeVarInt(m.owner); b.writeVarInt(m.target); b.writeVarInt(m.cooldown);
            var f = m.frame;
            b.writeDouble(f.x()); b.writeDouble(f.y()); b.writeDouble(f.z());
            for (float q : new float[]{f.yaw(), f.wide(), f.far(), f.over(), f.mid(), f.rise(), f.own(), f.floor()}) b.writeFloat(q);
        }
        static GrabMsg decode(FriendlyByteBuf b) {
            return new GrabMsg(b.readVarInt(), b.readVarInt(), b.readVarInt(), new dev.bgblades.combat.GenosGrabSystem.Frame(b.readDouble(), b.readDouble(), b.readDouble(),
                    b.readFloat(), b.readFloat(), b.readFloat(), b.readFloat(), b.readFloat(), b.readFloat(), b.readFloat(), b.readFloat()));
        }
        static void handle(GrabMsg m, Supplier<NetworkEvent.Context> ctx) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> dev.bgblades.client.fx.AkazaFx.onGrab(m.owner(), m.target(), m.cooldown(), m.frame()));
        }
    }

    public static void sendGrab(LivingEntity owner, LivingEntity target, int cooldown, dev.bgblades.combat.GenosGrabSystem.Frame frame) {
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> owner), new GrabMsg(owner.getId(), target.getId(), cooldown, frame));
    }

    /** 0.229: the last punch of Genos' first has landed: where the two of them will be, tick by tick (GenosBlazeSystem). */
    public record TrackMsg(int owner, int target, int cooldown, dev.bgblades.combat.GenosBlazeSystem.Track track) {
        static void encode(TrackMsg m, FriendlyByteBuf b) {
            b.writeVarInt(m.owner); b.writeVarInt(m.target); b.writeVarInt(m.cooldown);
            var f = m.track;
            b.writeDouble(f.x()); b.writeDouble(f.y()); b.writeDouble(f.z()); b.writeFloat(f.fire()); b.writeBoolean(f.hurl());
            for (float[] of : new float[][]{f.his(), f.its()}) for (float q : of) b.writeFloat(q);
        }
        static TrackMsg decode(FriendlyByteBuf b) {
            int owner = b.readVarInt(), target = b.readVarInt(), cooldown = b.readVarInt();
            double x = b.readDouble(), y = b.readDouble(), z = b.readDouble();
            float fire = b.readFloat();
            boolean hurl = b.readBoolean();
            float[][] of = new float[2][((hurl ? dev.bgblades.combat.GenosHurl.LEN : dev.bgblades.combat.GenosBlazeSystem.LEN) + 1) * 4];
            for (float[] q : of) for (int i = 0; i < q.length; i++) q[i] = b.readFloat();
            return new TrackMsg(owner, target, cooldown, new dev.bgblades.combat.GenosBlazeSystem.Track(of[0], of[1], x, y, z, fire, hurl));
        }
        static void handle(TrackMsg m, Supplier<NetworkEvent.Context> ctx) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> dev.bgblades.client.fx.AkazaFx.onTrack(m.owner(), m.target(), m.cooldown(), m.track()));
        }
    }

    public static void sendTrack(LivingEntity owner, LivingEntity target, int cooldown, dev.bgblades.combat.GenosBlazeSystem.Track track) {
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> owner), new TrackMsg(owner.getId(), target.getId(), cooldown, track));
    }

    /** 0.230: Genos' fourth (GenosDropSystem): he goes up here; later: he comes down there. */
    public record DropMsg(int owner, int cooldown, dev.bgblades.combat.GenosDropSystem.Frame frame) {
        static void encode(DropMsg m, FriendlyByteBuf b) {
            b.writeVarInt(m.owner); b.writeVarInt(m.cooldown);
            var f = m.frame;
            for (double q : new double[]{f.x(), f.y(), f.z(), f.px(), f.pz(), f.toX(), f.toY(), f.toZ()}) b.writeDouble(q);
            b.writeFloat(f.yaw()); b.writeFloat(f.top()); b.writeBoolean(f.dive());
        }
        static DropMsg decode(FriendlyByteBuf b) {
            int owner = b.readVarInt(), cooldown = b.readVarInt();
            double[] q = new double[8];
            for (int i = 0; i < 8; i++) q[i] = b.readDouble();
            float yaw = b.readFloat(), top = b.readFloat();
            return new DropMsg(owner, cooldown, new dev.bgblades.combat.GenosDropSystem.Frame(q[0], q[1], q[2], yaw, top, q[3], q[4], q[5], q[6], q[7], b.readBoolean()));
        }
        static void handle(DropMsg m, Supplier<NetworkEvent.Context> ctx) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> dev.bgblades.client.fx.AkazaFx.onDrop(m.owner(), m.cooldown(), m.frame()));
        }
    }

    public static void sendDrop(LivingEntity owner, int cooldown, dev.bgblades.combat.GenosDropSystem.Frame frame) {
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> owner), new DropMsg(owner.getId(), cooldown, frame));
    }

    /** 0.131: Gojo's ultimate begins (GojoHonoredSystem): where he stands, which way he faces, how high he can rise there. */
    public record HonoredMsg(int owner, Vec3 at, float yaw, float top) {
        static void encode(HonoredMsg m, FriendlyByteBuf b) {
            b.writeVarInt(m.owner); b.writeDouble(m.at.x); b.writeDouble(m.at.y); b.writeDouble(m.at.z); b.writeFloat(m.yaw); b.writeFloat(m.top);
        }
        static HonoredMsg decode(FriendlyByteBuf b) {
            return new HonoredMsg(b.readVarInt(), new Vec3(b.readDouble(), b.readDouble(), b.readDouble()), b.readFloat(), b.readFloat());
        }
        static void handle(HonoredMsg m, Supplier<NetworkEvent.Context> ctx) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> dev.bgblades.client.fx.AkazaFx.onHonored(m.owner(), m.at(), m.yaw(), m.top()));
        }
    }

    public static void sendHonored(LivingEntity owner, Vec3 at, float yaw, float top) {
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> owner), new HonoredMsg(owner.getId(), at, yaw, top));
    }

    /** 0.146: Gojo's domain (GojoVoidSystem): what = START (t = its tick), INSIDE (ids: the one he sees in the film or -1, then
     *  everybody who is in there), BREAK, CRACK (at = where). */
    public record VoidMsg(int owner, int what, Vec3 at, float yaw, int t, int[] ids) {
        static void encode(VoidMsg m, FriendlyByteBuf b) {
            b.writeVarInt(m.owner); b.writeByte(m.what); b.writeDouble(m.at.x); b.writeDouble(m.at.y); b.writeDouble(m.at.z); b.writeFloat(m.yaw);
            b.writeVarInt(m.t); b.writeVarIntArray(m.ids);
        }
        static VoidMsg decode(FriendlyByteBuf b) {
            return new VoidMsg(b.readVarInt(), b.readByte(), new Vec3(b.readDouble(), b.readDouble(), b.readDouble()), b.readFloat(), b.readVarInt(), b.readVarIntArray());
        }
        static void handle(VoidMsg m, Supplier<NetworkEvent.Context> ctx) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> dev.bgblades.client.fx.GojoVoidFx.onMessage(m));
        }
    }

    /** To one player, or (null) to all of the dimension. */
    public static void sendVoid(net.minecraft.server.level.ServerLevel level, ServerPlayer to, VoidMsg m) {
        CHANNEL.send(to != null ? PacketDistributor.PLAYER.with(() -> to) : PacketDistributor.DIMENSION.with(level::dimension), m);
    }

    /** The ultimate of the receiving player: how full the bar is (0-100), ticks left of it when it runs (-1: none, but it goes on: 0.164), out of how many. */
    public record UltimateMsg(float charge, int left, int total, boolean endless) {
        static void encode(UltimateMsg m, FriendlyByteBuf b) { b.writeFloat(m.charge); b.writeVarInt(m.left); b.writeVarInt(m.total); b.writeBoolean(m.endless); }
        static UltimateMsg decode(FriendlyByteBuf b) { return new UltimateMsg(b.readFloat(), b.readVarInt(), b.readVarInt(), b.readBoolean()); }
        static void handle(UltimateMsg m, Supplier<NetworkEvent.Context> ctx) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> dev.bgblades.client.hud.UltimateHud.set(m.charge(), m.left(), m.total(), m.endless()));
        }
    }

    public static void sendUltimate(ServerPlayer player, float charge, int left, int total, boolean endless) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new UltimateMsg(charge, left, total, endless));
    }

    /** 0.198: the game rules the moves read (combat/MoveRules). */
    public record RulesMsg(boolean shortCooldowns, boolean noAnimation, int ultimate, int seconds) {
        static void encode(RulesMsg m, FriendlyByteBuf b) { b.writeBoolean(m.shortCooldowns); b.writeBoolean(m.noAnimation); b.writeByte(m.ultimate); b.writeByte(m.seconds); }
        static RulesMsg decode(FriendlyByteBuf b) { return new RulesMsg(b.readBoolean(), b.readBoolean(), b.readByte(), b.readByte()); }
        static void handle(RulesMsg m, Supplier<NetworkEvent.Context> ctx) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> dev.bgblades.client.ClientNetworkHandler.onRules(m));
        }
    }

    /** To one player, or (null) to all. */
    public static void sendRules(ServerPlayer to) {
        CHANNEL.send(to != null ? PacketDistributor.PLAYER.with(() -> to) : PacketDistributor.ALL.noArg(), new RulesMsg(dev.bgblades.combat.MoveRules.shortCooldowns,
                dev.bgblades.combat.MoveRules.noUltimateAnimation, dev.bgblades.combat.MoveRules.ultimate.ordinal(), dev.bgblades.combat.MoveRules.seconds));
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

    /** 0.84: the character picked in the wheel (V held). */
    public record SelectCharacterMsg(int character) {
        static void encode(SelectCharacterMsg m, FriendlyByteBuf b) { b.writeVarInt(m.character); }
        static SelectCharacterMsg decode(FriendlyByteBuf b) { return new SelectCharacterMsg(b.readVarInt()); }
        static void handle(SelectCharacterMsg m, Supplier<NetworkEvent.Context> ctx) {
            ServerPlayer p = ctx.get().getSender();
            if (p == null || m.character < 0 || m.character >= dev.bgblades.combat.CharacterType.values().length) return;
            dev.bgblades.combat.CharacterSystem.select(p, dev.bgblades.combat.CharacterType.byId(m.character));
        }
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
        CHANNEL.messageBuilder(ActionMsg.class, id++, NetworkDirection.PLAY_TO_CLIENT).encoder(ActionMsg::encode).decoder(ActionMsg::decode).consumerMainThread(ActionMsg::handle).add();
        CHANNEL.messageBuilder(RejectMsg.class, id++, NetworkDirection.PLAY_TO_CLIENT).encoder(RejectMsg::encode).decoder(RejectMsg::decode).consumerMainThread(RejectMsg::handle).add();
        CHANNEL.messageBuilder(HitMsg.class, id++, NetworkDirection.PLAY_TO_CLIENT).encoder(HitMsg::encode).decoder(HitMsg::decode).consumerMainThread(HitMsg::handle).add();
        CHANNEL.messageBuilder(FlagsMsg.class, id++, NetworkDirection.PLAY_TO_CLIENT).encoder(FlagsMsg::encode).decoder(FlagsMsg::decode).consumerMainThread(FlagsMsg::handle).add();
        CHANNEL.messageBuilder(SelfStateMsg.class, id++, NetworkDirection.PLAY_TO_CLIENT).encoder(SelfStateMsg::encode).decoder(SelfStateMsg::decode).consumerMainThread(SelfStateMsg::handle).add();
        CHANNEL.messageBuilder(ConfigMsg.class, id++, NetworkDirection.PLAY_TO_CLIENT).encoder(ConfigMsg::encode).decoder(ConfigMsg::decode).consumerMainThread(ConfigMsg::handle).add();
        CHANNEL.messageBuilder(LimbMsg.class, id++, NetworkDirection.PLAY_TO_CLIENT).encoder(LimbMsg::encode).decoder(LimbMsg::decode).consumerMainThread(LimbMsg::handle).add();
        CHANNEL.messageBuilder(RegenMsg.class, id++, NetworkDirection.PLAY_TO_SERVER).encoder(RegenMsg::encode).decoder(RegenMsg::decode).consumerMainThread(RegenMsg::handle).add();
        CHANNEL.messageBuilder(AbilityMsg.class, id++, NetworkDirection.PLAY_TO_SERVER).encoder(AbilityMsg::encode).decoder(AbilityMsg::decode).consumerMainThread(AbilityMsg::handle).add();
        CHANNEL.messageBuilder(CharacterMsg.class, id++, NetworkDirection.PLAY_TO_CLIENT).encoder(CharacterMsg::encode).decoder(CharacterMsg::decode).consumerMainThread(CharacterMsg::handle).add();
        CHANNEL.messageBuilder(SrBarrageMsg.class, id++, NetworkDirection.PLAY_TO_CLIENT).encoder(SrBarrageMsg::encode).decoder(SrBarrageMsg::decode).consumerMainThread(SrBarrageMsg::handle).add();
        CHANNEL.messageBuilder(UltimateMsg.class, id++, NetworkDirection.PLAY_TO_CLIENT).encoder(UltimateMsg::encode).decoder(UltimateMsg::decode).consumerMainThread(UltimateMsg::handle).add();
        CHANNEL.messageBuilder(SrOrbMsg.class, id++, NetworkDirection.PLAY_TO_CLIENT).encoder(SrOrbMsg::encode).decoder(SrOrbMsg::decode).consumerMainThread(SrOrbMsg::handle).add();
        CHANNEL.messageBuilder(SelectCharacterMsg.class, id++, NetworkDirection.PLAY_TO_SERVER).encoder(SelectCharacterMsg::encode).decoder(SelectCharacterMsg::decode).consumerMainThread(SelectCharacterMsg::handle).add();
        CHANNEL.messageBuilder(HonoredMsg.class, id++, NetworkDirection.PLAY_TO_CLIENT).encoder(HonoredMsg::encode).decoder(HonoredMsg::decode).consumerMainThread(HonoredMsg::handle).add();
        CHANNEL.messageBuilder(CounterMsg.class, id++, NetworkDirection.PLAY_TO_CLIENT).encoder(CounterMsg::encode).decoder(CounterMsg::decode).consumerMainThread(CounterMsg::handle).add();
        CHANNEL.messageBuilder(RedMsg.class, id++, NetworkDirection.PLAY_TO_CLIENT).encoder(RedMsg::encode).decoder(RedMsg::decode).consumerMainThread(RedMsg::handle).add();
        CHANNEL.messageBuilder(ShotMsg.class, id++, NetworkDirection.PLAY_TO_CLIENT).encoder(ShotMsg::encode).decoder(ShotMsg::decode).consumerMainThread(ShotMsg::handle).add();
        CHANNEL.messageBuilder(VoidMsg.class, id++, NetworkDirection.PLAY_TO_CLIENT).encoder(VoidMsg::encode).decoder(VoidMsg::decode).consumerMainThread(VoidMsg::handle).add();
        CHANNEL.messageBuilder(DropMsg.class, id++, NetworkDirection.PLAY_TO_CLIENT).encoder(DropMsg::encode).decoder(DropMsg::decode).consumerMainThread(DropMsg::handle).add();
        CHANNEL.messageBuilder(TrackMsg.class, id++, NetworkDirection.PLAY_TO_CLIENT).encoder(TrackMsg::encode).decoder(TrackMsg::decode).consumerMainThread(TrackMsg::handle).add();
        CHANNEL.messageBuilder(KickMsg.class, id++, NetworkDirection.PLAY_TO_CLIENT).encoder(KickMsg::encode).decoder(KickMsg::decode).consumerMainThread(KickMsg::handle).add();
        CHANNEL.messageBuilder(GrabMsg.class, id++, NetworkDirection.PLAY_TO_CLIENT).encoder(GrabMsg::encode).decoder(GrabMsg::decode).consumerMainThread(GrabMsg::handle).add();
        CHANNEL.messageBuilder(RulesMsg.class, id++, NetworkDirection.PLAY_TO_CLIENT).encoder(RulesMsg::encode).decoder(RulesMsg::decode).consumerMainThread(RulesMsg::handle).add();
    }

    // ================================================================== senders

    private static PacketDistributor.PacketTarget audience(LivingEntity entity) {
        return PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> entity);
    }

    public static void sendAction(LivingEntity entity, CombatAction action, int seq) {
        CHANNEL.send(audience(entity), new ActionMsg(entity.getId(), action.ordinal(), seq));
    }

    /** The same to one player only. */
    public static void sendActionTo(ServerPlayer to, LivingEntity entity, CombatAction action) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> to), new ActionMsg(entity.getId(), action.ordinal(), -1));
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
