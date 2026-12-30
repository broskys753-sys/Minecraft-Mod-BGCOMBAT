package dev.bgblades.client.fx;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.bgblades.BGBlades;
import dev.bgblades.client.ClientFxJoints;
import dev.bgblades.client.animation.AnimationSystem;
import dev.bgblades.combat.CombatAction;
import dev.bgblades.combat.SrAfterSystem;
import dev.bgblades.combat.SrPunishSystem;
import dev.bgblades.combat.GojoComboSystem;
import dev.bgblades.combat.GojoPullSystem;
import dev.bgblades.combat.GojoBlueSystem;
import dev.bgblades.combat.GojoPurpleSystem;
import dev.bgblades.combat.GojoShotSystem;
import dev.bgblades.combat.GojoCounterSystem;
import dev.bgblades.combat.SrLegsSystem;
import dev.bgblades.combat.SrNovaSystem;
import dev.bgblades.combat.SrRuinSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * Akaza's blue strikes (after the effects of the user's reference video), all drawn here:
 * <ul>
 * <li>the striking forearm lit up bright blue (haze, core, rings running down it, spiralling glints) and the
 * cold blue fire on the fists;</li>
 * <li>a burst at the fist (a white-hot star with cyan spikes) and rings inside rings of force flying out from it,
 * a ragged white spiked edge, speed lines, a blue haze (M1 1 right, M1 2 left);</li>
 * <li>the fist in the ground: rings flat on the ground, a burst, earth and dust thrown up, blue drops (M1 2);</li>
 * <li>the leg's path in the flip: a ribbon, cyan in the middle with a black edge, the heel's impact (M1 3);</li>
 * <li>the hook's ribbon, a ball of blue light with a ring at each blow of the flurry, and the last punch: a huge
 * burst, white ink crescents flung round him, a dark ring of torn air, blue glints rising after (M1 4);</li>
 * <li>his stance: a burst from the chest and a ring on the ground (transformation); faint blue glints at the fists.</li>
 * </ul>
 * The ticks are those of the clips (tools/efanim/anims_akaza.py) and of the hits (combat/AkazaM1.java).
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, value = Dist.CLIENT)
public final class AkazaFx {
    private static final ResourceLocation BURST = tex("sr_burst"), RING = tex("sr_ring"), ORB = tex("sr_orb"), SPARK = tex("sr_spark"),
            BAND = tex("sr_band"), BRUSH = tex("sr_brush"), SMOKE = tex("sr_smoke"), WAVE = tex("sr_wave");
    private static final int FULL_BRIGHT = 0xF000F0;
    private static final boolean DEBUG = Boolean.getBoolean("bgblades.autotest");
    /** Cyan, and the light blue of the glints. */
    private static final float[] CYAN = {0.25f, 0.85f, 1f}, ICE = {0.55f, 0.85f, 1f}, WHITE = {1f, 1f, 1f}, DEEP = {0.15f, 0.45f, 1f}, VIOLET = {0.55f, 0.35f, 1f};

    static ResourceLocation tex(String n) {
        return new ResourceLocation(BGBlades.MOD_ID, "textures/entity/" + n + ".png");
    }

    private AkazaFx() {}

    // ================================================================== what is going on
    /** entity id -> {action, start game time, last tick whose events were played}. */
    private static final Map<Integer, Object[]> ACTIVE = new HashMap<>();

    public static void onAction(LivingEntity e, CombatAction a) {
        ACTIVE.put(e.getId(), new Object[]{a, e.level().getGameTime(), -1});
        if (dev.bgblades.combat.AkazaM1.is(a) && e.level() instanceof ClientLevel level) SrM1Fx.start(level, e, a);
        // the limb that strikes lights up, bright blue, from just before the blow to just after
        switch (a) {
            case SR_DASH_PUNCH -> glow(e, true, false, 0.5f, 11f);
            default -> {}
        }
    }

    // ================================================================== the barrage (ability 1): who, how long, the slow motion
    /** owner id -> target id. */
    private static final Map<Integer, Integer> BARRAGE_TARGET = new HashMap<>();
    /** id -> game time until which it is busy (the owner) / held in the air (the target). */
    private static final Map<Integer, Long> BUSY = new HashMap<>(), HELD = new HashMap<>();
    private static long cooldownUntil;

    /** 0.77: whose ultimate runs, until when: his fire has a red outline (SrFlame.hot). */
    private static final Map<Integer, Long> HOT = new HashMap<>();

    static boolean hot(int id) {
        Minecraft mc = Minecraft.getInstance();
        Long until = HOT.get(id);
        return until != null && mc.level != null && mc.level.getGameTime() < until;
    }

    /** What is made from now on is his. */
    static void heat(int id) {
        SrFlame.hot = hot(id);
    }

    /** 0.92: Gojo has been struck in his stance: the film begins. */
    public static void onCounter(int owner, int target, int cooldown, GojoCounterSystem.Frame frame) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        long now = mc.level.getGameTime();
        boolean mine = mc.player.getId() == owner;
        if (mine) gojo4Until = now + cooldown;
        BUSY.put(owner, now + GojoCounterSystem.LEN);
        BARRAGE_TARGET.put(owner, target);
        HELD.put(target, now + GojoCounterSystem.LAND);
        if (mine || mc.player.getId() == target) {
            // (he faces the way it will be thrown; it has its back to him)
            lockYaw = Mth.wrapDegrees(mine ? frame.hisYaw() : frame.yaw());
            lockPitch = mc.player.getXRot();
            lockTurn = 0;
            viewLocked = true;
        }
        GojoCounterFx.start(mc.level, owner, target, frame);
    }

    /** 0.227: Genos' arm has somebody by the throat and goes off. */
    public static void onGrab(int owner, int target, int cooldown, dev.bgblades.combat.GenosGrabSystem.Frame frame) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        long now = mc.level.getGameTime();
        if (mc.player != null && mc.player.getId() == owner) genos2Until = now + cooldown;
        BUSY.put(owner, now + dev.bgblades.combat.GenosGrabSystem.LEN2);
        BARRAGE_TARGET.put(owner, target);
        HELD.put(target, now + dev.bgblades.combat.GenosGrabSystem.SLAM);
        if (mc.player != null && mc.player.getId() == target) look(frame.yaw() + 180, mc.player.getXRot());
        GenosGrabFx.grab(mc.level, owner, target, frame);
    }

    /** 0.243: the second of Genos' ultimate: he is thrown at his target (-1 = nobody). */
    public static void onKick(int owner, int target, int cooldown, dev.bgblades.combat.GenosKickSystem.Frame frame) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        long now = mc.level.getGameTime();
        if (mc.player != null && mc.player.getId() == owner) genosU2Until = now + cooldown;
        BUSY.put(owner, now + (target < 0 ? frame.down() + dev.bgblades.combat.GenosKickSystem.STAND : dev.bgblades.combat.GenosKickSystem.LEN) - dev.bgblades.combat.GenosKickSystem.GO);
        if (target >= 0) {
            BARRAGE_TARGET.put(owner, target);
            HELD.put(target, now + dev.bgblades.combat.GenosKickSystem.SLAM - dev.bgblades.combat.GenosKickSystem.GO);
            if (mc.player != null && mc.player.getId() == target) look(frame.yaw() + 180, mc.player.getXRot());
        }
        GenosKickFx.go(mc.level, owner, target, frame);
    }

    /** 0.230: Genos' fourth: he goes up; he dives. */
    public static void onDrop(int owner, int cooldown, dev.bgblades.combat.GenosDropSystem.Frame frame) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        long now = mc.level.getGameTime();
        if (frame.dive() && mc.player != null && mc.player.getId() == owner) genos4Until = now + cooldown;
        if (!frame.dive()) BUSY.put(owner, now + dev.bgblades.combat.GenosDropSystem.LEN);
        GenosDropFx.onDrop(mc.level, owner, frame);
    }

    /** 0.229: the last punch of Genos' first ability has landed: all the rest of it. */
    public static void onTrack(int owner, int target, int cooldown, dev.bgblades.combat.GenosBlazeSystem.Track track) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        long now = mc.level.getGameTime();
        if (mc.player != null && mc.player.getId() == owner) genosUntil = now + cooldown;
        GenosRushFx.end(owner);
        BUSY.put(owner, now + track.len());
        BARRAGE_TARGET.put(owner, target);
        HELD.put(target, now + track.down());
        GenosBlazeFx.start(mc.level, owner, target, track);
    }

    /** 0.136: the red variant of Gojo's second ability begins. */
    public static void onRed(int owner, int target, dev.bgblades.combat.GojoRedSystem.Frame frame) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        long now = mc.level.getGameTime();
        BARRAGE_TARGET.put(owner, target);
        boolean mine = mc.player.getId() == owner;
        if (mine || mc.player.getId() == target) {
            lockYaw = Mth.wrapDegrees(frame.yaw() + 180);
            if (!viewLocked) lockPitch = mc.player.getXRot(); // (the server has just put him elsewhere, looking level: his own is the one kept since the X began)
            lockTurn = 0;
            viewLocked = true;
        }
        GojoRedFx.start(mc.level, owner, target, frame);
        BUSY.put(owner, now + dev.bgblades.combat.GojoRedSystem.LEN + 4 + GojoPullFx.early);
        HELD.put(target, now + dev.bgblades.combat.GojoRedSystem.FREE + GojoPullFx.early);
    }

    /** 0.131: Gojo's ultimate begins. */
    public static void onHonored(int owner, Vec3 at, float yaw, float top) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        BUSY.put(owner, mc.level.getGameTime() + dev.bgblades.combat.GojoHonoredSystem.LEN);
        if (mc.player.getId() == owner) {
            lockYaw = Mth.wrapDegrees(yaw);
            lockPitch = mc.player.getXRot();
            lockTurn = 0;
            viewLocked = true;
        }
        GojoHonoredFx.start(mc.level, owner, at, yaw, top);
    }

    /** 0.146: what cannot be done again: no number of ticks. */
    public static final int USED = 1_000_000;

    /** 0.146: Gojo's domain: he is in the middle of it, somebody is held in it, for a few ticks more. */
    static void busy(int id, int ticks) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) BUSY.merge(id, mc.level.getGameTime() + ticks, Math::max);
    }

    static void hold(int id, int ticks) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) HELD.merge(id, mc.level.getGameTime() + ticks, Math::max);
    }

    static void free(int id) {
        BUSY.remove(id);
        HELD.remove(id);
    }

    /** This player's own eyes stay there (as long as he is busy or held). */
    static void look(float yaw, float pitch) {
        lockYaw = Mth.wrapDegrees(yaw);
        lockPitch = pitch;
        lockTurn = 0;
        viewLocked = true;
    }

    /** He has them back, busy or not (0.163). */
    static void unlook() {
        viewLocked = false;
        lockTurn = 0;
    }

    /** The one whose view is locked is turned (0.94: taken round on the leg), 'by' of it in this tick. */
    static void turnLocked(float yaw, float by) {
        if (!viewLocked) return;
        lockYaw = Mth.wrapDegrees(yaw);
        lockTurn = by;
    }

    /** SrBarrageMsg: START (target), MISS, END. */
    public static void onBarrage(int owner, int phase, int cooldown, int target, float yaw) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        long now = mc.level.getGameTime();
        if (phase == dev.bgblades.combat.SrUltimateSystem.HOT) {
            HOT.put(owner, now + cooldown);
            return;
        }
        // 0.142: more of the first ability
        if (phase == SrAfterSystem.START || phase == SrAfterSystem.END) {
            boolean mine = mc.player != null && mc.player.getId() == owner;
            if (mine) cooldownUntil = now + cooldown;
            if (phase == SrAfterSystem.END) {
                BUSY.remove(owner);
                Integer held = BARRAGE_TARGET.remove(owner);
                if (held != null) HELD.remove(held);
                SrAfterFx.end(owner);
                return;
            }
            SrComboFx.end(owner);
            BUSY.put(owner, now + SrAfterSystem.LEN);
            BARRAGE_TARGET.put(owner, target);
            HELD.put(target, now + SrAfterSystem.LAND);
            if (mine || mc.player != null && mc.player.getId() == target) {
                net.minecraft.world.entity.Entity other = mc.level.getEntity(mine ? target : owner);
                lockYaw = mc.player.getYRot();
                if (other != null) {
                    Vec3 d = other.position().subtract(mc.player.position());
                    lockYaw = (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90f;
                }
                lockPitch = mc.player.getXRot();
                viewLocked = true;
            }
            SrAfterFx.start(mc.level, owner, target);
            return;
        }
        // 0.85: Gojo's first ability
        if (phase >= GojoComboSystem.START && phase <= GojoComboSystem.MISS) {
            boolean mine = mc.player != null && mc.player.getId() == owner;
            if (mine) gojoUntil = now + cooldown;
            if (phase == GojoComboSystem.END) {
                BUSY.remove(owner);
                Integer held = BARRAGE_TARGET.remove(owner);
                if (held != null) HELD.remove(held);
                GojoComboFx.end(owner);
                return;
            }
            boolean miss = phase == GojoComboSystem.MISS;
            BUSY.put(owner, now + (miss ? GojoComboSystem.MISS_LEN : GojoComboSystem.LEN));
            if (!miss) {
                BARRAGE_TARGET.put(owner, target);
                HELD.put(target, now + GojoComboSystem.LAND);
                if (mine || mc.player != null && mc.player.getId() == target) {
                    net.minecraft.world.entity.Entity other = mc.level.getEntity(mine ? target : owner);
                    lockYaw = mc.player.getYRot();
                    if (other != null) {
                        Vec3 d = other.position().subtract(mc.player.position());
                        lockYaw = (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90f;
                    }
                    // (he looks up or down as before: the camera goes back there)
                    lockPitch = mc.player.getXRot();
                    viewLocked = true;
                }
            }
            GojoComboFx.start(mc.level, owner, miss ? -1 : target);
            return;
        }
        // 0.228: Genos' third: the fire in the open hand; let go; over (the ball itself: GenosShotFx.onShot)
        if (phase >= dev.bgblades.combat.GenosShotSystem.START && phase <= dev.bgblades.combat.GenosShotSystem.FIRE) {
            if (mc.player != null && mc.player.getId() == owner && phase != dev.bgblades.combat.GenosShotSystem.START) genos3Until = now + cooldown;
            if (phase == dev.bgblades.combat.GenosShotSystem.END) {
                BUSY.remove(owner);
                GenosShotFx.end(mc.level, owner);
            } else if (phase == dev.bgblades.combat.GenosShotSystem.FIRE) {
                BUSY.put(owner, now + dev.bgblades.combat.GenosShotSystem.AFTER + (GenosShotFx.high(owner) ? 90 : 0)); // (0.246: from up there: till he is down)
                GenosShotFx.fired(owner);
            }
            else {
                BUSY.put(owner, Long.MAX_VALUE); // (till the server says it is over)
                GenosShotFx.start(mc.level, owner, cooldown == 1);
            }
            return;
        }
        // 0.242: the furnace of Genos' ultimate; which way it goes; over
        if (phase == dev.bgblades.combat.GenosFurnaceSystem.AIMED) {
            GenosFurnaceFx.aimed(owner, yaw);
            return;
        }
        if (phase == dev.bgblades.combat.GenosFurnaceSystem.START || phase == dev.bgblades.combat.GenosFurnaceSystem.END) {
            if (mc.player != null && mc.player.getId() == owner) genosU4Until = now + cooldown;
            if (phase == dev.bgblades.combat.GenosFurnaceSystem.END) {
                BUSY.remove(owner);
                GenosFurnaceFx.end(mc.level, owner);
            } else {
                BUSY.put(owner, Long.MAX_VALUE); // (till the server says it is over)
                GenosFurnaceFx.start(mc.level, owner);
            }
            return;
        }
        // 0.243: the second of Genos' ultimate; over (from GO on: onKick)
        if (phase == dev.bgblades.combat.GenosKickSystem.START || phase == dev.bgblades.combat.GenosKickSystem.END) {
            if (mc.player != null && mc.player.getId() == owner) genosU2Until = now + cooldown;
            Integer held = BARRAGE_TARGET.remove(owner);
            if (held != null) HELD.remove(held);
            if (phase == dev.bgblades.combat.GenosKickSystem.END) {
                BUSY.remove(owner);
                GenosKickFx.end(mc.level, owner);
            } else {
                BUSY.put(owner, now + dev.bgblades.combat.GenosKickSystem.LEN);
                GenosKickFx.start(mc.level, owner);
            }
            return;
        }
        // 0.240: the cannon of Genos' ultimate; over
        if (phase == dev.bgblades.combat.GenosCannonSystem.START || phase == dev.bgblades.combat.GenosCannonSystem.END) {
            if (mc.player != null && mc.player.getId() == owner) genosU3Until = now + cooldown;
            if (phase == dev.bgblades.combat.GenosCannonSystem.END) {
                BUSY.remove(owner);
                GenosCannonFx.end(mc.level, owner);
            } else {
                BUSY.put(owner, Long.MAX_VALUE); // (till the server says it is over)
                GenosCannonFx.start(mc.level, owner);
            }
            return;
        }
        // 0.233: Genos about in the air: off; the hands together; over
        if (phase >= dev.bgblades.combat.GenosFlySystem.START && phase <= dev.bgblades.combat.GenosFlySystem.END) {
            if (mc.player != null && mc.player.getId() == owner && phase != dev.bgblades.combat.GenosFlySystem.START) genos2Until = now + cooldown;
            if (phase == dev.bgblades.combat.GenosFlySystem.END) {
                BUSY.remove(owner);
                GenosFlyFx.end(mc.level, owner);
            } else if (phase == dev.bgblades.combat.GenosFlySystem.GATHER) GenosFlyFx.gather(mc.level, owner);
            else {
                BUSY.put(owner, Long.MAX_VALUE); // (till the server says it is over)
                GenosFlyFx.start(mc.level, owner);
            }
            return;
        }
        // 0.230: Genos' fourth is over (it begins with onDrop)
        if (phase == dev.bgblades.combat.GenosDropSystem.END) {
            if (mc.player != null && mc.player.getId() == owner) genos4Until = now + cooldown;
            BUSY.remove(owner);
            GenosDropFx.end(owner);
            return;
        }
        // 0.227: Genos' second (from the throat on: onGrab)
        if (phase >= dev.bgblades.combat.GenosGrabSystem.START && phase <= dev.bgblades.combat.GenosGrabSystem.END) {
            if (mc.player != null && mc.player.getId() == owner) genos2Until = now + cooldown;
            Integer held = BARRAGE_TARGET.remove(owner);
            if (held != null) HELD.remove(held);
            if (phase == dev.bgblades.combat.GenosGrabSystem.END) {
                BUSY.remove(owner);
                GenosGrabFx.end(owner);
                return;
            }
            BUSY.put(owner, now + dev.bgblades.combat.GenosGrabSystem.LEN1);
            if (target >= 0) {
                BARRAGE_TARGET.put(owner, target);
                HELD.put(target, now + dev.bgblades.combat.GenosGrabSystem.SHOT + 4);
                if (mc.player != null && mc.player.getId() == target) look(yaw + 180, mc.player.getXRot());
            }
            if (phase == dev.bgblades.combat.GenosGrabSystem.START) GenosGrabFx.start(mc.level, owner, target, yaw);
            else GenosGrabFx.lost(owner);
            return;
        }
        // 0.229: the end of Genos' first is over (it begins with onTrack)
        if (phase == dev.bgblades.combat.GenosBlazeSystem.END) {
            if (mc.player != null && mc.player.getId() == owner) genosUntil = now + cooldown;
            Integer held = BARRAGE_TARGET.remove(owner);
            if (held != null) HELD.remove(held);
            BUSY.remove(owner);
            GenosBlazeFx.end(owner);
            return;
        }
        // 0.224: Genos' first
        if (phase >= dev.bgblades.combat.GenosRushSystem.START && phase <= dev.bgblades.combat.GenosRushSystem.END) {
            boolean mine = mc.player != null && mc.player.getId() == owner;
            if (mine) genosUntil = now + cooldown;
            Integer held = BARRAGE_TARGET.remove(owner);
            if (held != null) HELD.remove(held);
            if (phase == dev.bgblades.combat.GenosRushSystem.END) {
                BUSY.remove(owner);
                GenosRushFx.end(owner);
            } else if (phase == dev.bgblades.combat.GenosRushSystem.START) {
                BUSY.put(owner, now + dev.bgblades.combat.GenosRushSystem.LEN);
                GenosRushFx.start(owner);
            } else {
                if (target >= 0) {
                    BARRAGE_TARGET.put(owner, target);
                    HELD.put(target, now + dev.bgblades.combat.GenosRushSystem.FIN - dev.bgblades.combat.GenosRushSystem.DASH);
                    if (mc.player != null && mc.player.getId() == target) look(yaw + 180, mc.player.getXRot());
                }
                GenosRushFx.go(mc.level, owner, target, yaw);
            }
            return;
        }
        // 0.92: Gojo's fourth: the stance; over (the film of it: onCounter)
        if (phase == GojoCounterSystem.STANCE || phase == GojoCounterSystem.END) {
            if (mc.player != null && mc.player.getId() == owner) gojo4Until = now + cooldown;
            if (phase == GojoCounterSystem.STANCE) {
                BUSY.put(owner, now + GojoCounterSystem.LOCK);
                GojoCounterFx.stance(mc.level, owner);
                return;
            }
            BUSY.remove(owner);
            Integer held = BARRAGE_TARGET.remove(owner);
            if (held != null) HELD.remove(held);
            GojoCounterFx.end(owner);
            return;
        }
        // 0.88: Gojo's second ability
        if (phase >= GojoPullSystem.START && phase <= GojoPullSystem.MISS || phase == GojoPullSystem.BLACK) {
            boolean mine = mc.player != null && mc.player.getId() == owner;
            if (mine) gojo2Until = now + cooldown;
            if (phase == GojoPullSystem.END) {
                BUSY.remove(owner);
                Integer held = BARRAGE_TARGET.remove(owner);
                if (held != null && !GojoRedFx.done(owner)) HELD.remove(held);
                GojoPullFx.end(owner);
                GojoRedFx.end(owner);
                return;
            }
            boolean miss = phase == GojoPullSystem.MISS;
            BUSY.put(owner, now + (miss ? GojoPullSystem.MISS_LEN : GojoPullSystem.LEN));
            if (!miss) {
                BARRAGE_TARGET.put(owner, target);
                HELD.put(target, now + GojoPullSystem.KNEEL);
                if (mine || mc.player != null && mc.player.getId() == target) {
                    // (0.218: along the line of the server, not the one between where this client has the two)
                    lockYaw = Mth.wrapDegrees(mine ? yaw : yaw + 180);
                    // (he looks up or down as before: the camera goes back there)
                    lockPitch = mc.player.getXRot();
                    viewLocked = true;
                }
            }
            GojoPullFx.start(mc.level, owner, miss ? -1 : target, phase == GojoPullSystem.BLACK, yaw);
            return;
        }
        // 0.126: Gojo's third ability: the sphere filling, held; let go; over (the sphere itself: GojoShotFx.onShot)
        if (phase >= GojoShotSystem.START && phase <= GojoShotSystem.FIRE) {
            boolean mine = mc.player != null && mc.player.getId() == owner;
            if (mine && phase != GojoShotSystem.START) gojo3Until = now + cooldown;
            switch (phase) {
                case GojoShotSystem.START -> {
                    BUSY.put(owner, Long.MAX_VALUE); // (till the server says it is over)
                    GojoShotFx.start(mc.level, owner, cooldown == 1);
                }
                case GojoShotSystem.FIRE -> {
                    BUSY.put(owner, now + GojoShotSystem.AFTER);
                    GojoShotFx.fire(owner);
                }
                default -> {
                    BUSY.remove(owner);
                    GojoShotFx.end(mc.level, owner);
                }
            }
            return;
        }
        // 0.188: the second ability of Gojo's ultimate: the blue sphere
        if (phase >= GojoBlueSystem.START && phase <= GojoBlueSystem.END) {
            if (phase == GojoBlueSystem.START) BUSY.put(owner, Long.MAX_VALUE); // (till the server says it is over)
            if (phase == GojoBlueSystem.END) {
                BUSY.remove(owner);
                if (mc.player != null && mc.player.getId() == owner) blueUntil = now + cooldown;
            }
            GojoBlueFx.phase(mc.level, owner, phase);
            return;
        }
        // 0.190: the last one of Gojo's ultimate: the purple sphere; what it leaves of somebody
        if (phase >= GojoPurpleSystem.START && phase <= GojoPurpleSystem.LEGS) {
            if (phase == GojoPurpleSystem.LEGS) {
                LegsOnly.phase(mc.level, owner, cooldown);
                return;
            }
            if (phase == GojoPurpleSystem.START) BUSY.put(owner, Long.MAX_VALUE); // (till the server says it is over)
            else if (mc.player != null && mc.player.getId() == owner) purpleUntil = now + cooldown;
            if (phase == GojoPurpleSystem.END) BUSY.remove(owner);
            GojoPurpleFx.phase(mc.level, owner, phase);
            return;
        }
        // 0.77: the first ability of the ultimate: the series, the two fists
        if (phase >= SrRuinSystem.START && phase <= SrRuinSystem.MISS) {
            boolean mine = mc.player != null && mc.player.getId() == owner;
            if (mine) punishUntil = now + cooldown;
            if (phase == SrRuinSystem.END) {
                BUSY.remove(owner);
                Integer held = BARRAGE_TARGET.remove(owner);
                if (held != null) HELD.remove(held);
                SrRuinFx.end(owner);
                return;
            }
            boolean miss = phase == SrRuinSystem.MISS;
            BUSY.put(owner, now + (miss ? SrRuinSystem.MISS_LEN : SrRuinSystem.LEN));
            if (!miss) {
                BARRAGE_TARGET.put(owner, target);
                HELD.put(target, now + SrRuinSystem.LAND);
                if (mine || mc.player != null && mc.player.getId() == target) {
                    net.minecraft.world.entity.Entity other = mc.level.getEntity(mine ? target : owner);
                    lockYaw = mc.player.getYRot();
                    if (other != null) {
                        Vec3 d = other.position().subtract(mc.player.position());
                        lockYaw = (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90f;
                    }
                    lockPitch = 0;
                    viewLocked = true;
                }
            }
            SrRuinFx.start(mc.level, owner, miss ? -1 : target);
            return;
        }
        // 0.80: the third: the dark room and the star
        if (phase >= SrNovaSystem.START && phase <= SrNovaSystem.MISS) {
            boolean mine = mc.player != null && mc.player.getId() == owner;
            if (mine) novaUntil = now + cooldown;
            if (phase == SrNovaSystem.END) {
                BUSY.remove(owner);
                Integer held = BARRAGE_TARGET.remove(owner);
                if (held != null) HELD.remove(held);
                SrNovaFx.end(owner);
                return;
            }
            boolean miss = phase == SrNovaSystem.MISS;
            BUSY.put(owner, now + (miss ? SrNovaSystem.MISS_LEN : SrNovaSystem.LEN));
            if (!miss) {
                BARRAGE_TARGET.put(owner, target);
                HELD.put(target, now + SrNovaSystem.LEN);
                if (mine || mc.player != null && mc.player.getId() == target) {
                    net.minecraft.world.entity.Entity other = mc.level.getEntity(mine ? target : owner);
                    lockYaw = mc.player.getYRot();
                    if (other != null) {
                        Vec3 d = other.position().subtract(mc.player.position());
                        lockYaw = (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90f;
                    }
                    lockPitch = 0;
                    viewLocked = true;
                }
            }
            SrNovaFx.start(mc.level, owner, miss ? -1 : target);
            return;
        }
        // 0.78: the second: the nine kicks and the heel
        if (phase >= SrLegsSystem.START && phase <= SrLegsSystem.MISS) {
            boolean mine = mc.player != null && mc.player.getId() == owner;
            if (mine) legsUntil = now + cooldown;
            if (phase == SrLegsSystem.END) {
                BUSY.remove(owner);
                Integer held = BARRAGE_TARGET.remove(owner);
                if (held != null) HELD.remove(held);
                SrLegsFx.end(owner);
                return;
            }
            boolean miss = phase == SrLegsSystem.MISS;
            BUSY.put(owner, now + (miss ? SrLegsSystem.MISS_LEN : SrLegsSystem.LEN));
            if (!miss) {
                BARRAGE_TARGET.put(owner, target);
                HELD.put(target, now + SrLegsSystem.LAND);
                if (mine || mc.player != null && mc.player.getId() == target) {
                    net.minecraft.world.entity.Entity other = mc.level.getEntity(mine ? target : owner);
                    lockYaw = mc.player.getYRot();
                    if (other != null) {
                        Vec3 d = other.position().subtract(mc.player.position());
                        lockYaw = (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90f;
                    }
                    lockPitch = 0;
                    viewLocked = true;
                }
            }
            SrLegsFx.start(mc.level, owner, miss ? -1 : target);
            return;
        }
        // 0.234: Genos' called up
        if (phase == dev.bgblades.combat.GenosUltSystem.START) {
            BUSY.put(owner, now + dev.bgblades.combat.GenosUltSystem.LEN);
            if (mc.player != null && mc.player.getId() == owner) {
                lockYaw = mc.player.getYRot();
                lockPitch = mc.player.getXRot();
                viewLocked = true;
            }
            GenosUltFx.start(mc.level, owner);
            return;
        }
        // 0.72: the ultimate called up
        if (phase == dev.bgblades.combat.SrUltimateSystem.START) {
            BUSY.put(owner, now + dev.bgblades.combat.SrUltimateSystem.LEN);
            if (mc.player != null && mc.player.getId() == owner) {
                lockYaw = mc.player.getYRot();
                lockPitch = mc.player.getXRot();
                viewLocked = true;
            }
            SrUltFx.start(mc.level, owner);
            return;
        }
        if (phase == dev.bgblades.combat.SrUltimateSystem.END) {
            BUSY.remove(owner);
            GojoHonoredFx.end(owner);
            GenosUltFx.end(owner);
            SrUltFx.end(owner);
            return;
        }
        // 0.73: the first ability of the ultimate
        if (phase >= SrPunishSystem.START && phase <= SrPunishSystem.MISS) {
            boolean mine = mc.player != null && mc.player.getId() == owner;
            if (mine) punishUntil = now + cooldown;
            if (phase == SrPunishSystem.END) {
                BUSY.remove(owner);
                Integer held = BARRAGE_TARGET.remove(owner);
                if (held != null) HELD.remove(held);
                SrPunishFx.end(owner);
                return;
            }
            boolean miss = phase == SrPunishSystem.MISS;
            BUSY.put(owner, now + (miss ? SrPunishSystem.MISS_LEN : SrPunishSystem.LEN));
            if (!miss) {
                BARRAGE_TARGET.put(owner, target);
                HELD.put(target, now + SrPunishSystem.LAND);
                if (mine || mc.player != null && mc.player.getId() == target) {
                    net.minecraft.world.entity.Entity other = mc.level.getEntity(mine ? target : owner);
                    lockYaw = mc.player.getYRot();
                    if (other != null) {
                        Vec3 d = other.position().subtract(mc.player.position());
                        lockYaw = (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90f;
                    }
                    lockPitch = 0;
                    viewLocked = true;
                }
            }
            SrPunishFx.start(mc.level, owner, miss ? -1 : target);
            return;
        }
        // 0.76: the spheres: nothing is locked, he looks where he wants
        if (phase >= dev.bgblades.combat.SrAirSystem.GROUND) {
            boolean ult = phase >= dev.bgblades.combat.SrAirSystem.GROUND_ULT || SrAirFx.ult(owner);
            if (mc.player != null && mc.player.getId() == owner) {
                if (ult) redUntil = now + cooldown;
                else cooldown4Until = now + cooldown;
            }
            if (phase == dev.bgblades.combat.SrAirSystem.STOP) {
                BUSY.remove(owner);
                SrAirFx.end(owner);
            } else if (phase == dev.bgblades.combat.SrAirSystem.LANDED) SrAirFx.landed(owner);
            else {
                boolean air = phase == dev.bgblades.combat.SrAirSystem.AIR || phase == dev.bgblades.combat.SrAirSystem.AIR_ULT;
                ult = phase >= dev.bgblades.combat.SrAirSystem.GROUND_ULT;
                BUSY.put(owner, now + (air ? dev.bgblades.combat.SrAirSystem.AIR_MAX + (ult ? dev.bgblades.combat.SrAirSystem.LATER : 0) : dev.bgblades.combat.SrAirSystem.len(ult)));
                SrAirFx.start(mc.level, owner, air, ult);
            }
            return;
        }
        // the four moves share the message: three phases each
        int move = phase / 3;
        boolean rush = move == 1, compass = move == 2, dragon = move == 3;
        phase %= 3;
        if (mc.player != null && mc.player.getId() == owner) {
            if (dragon) cooldown4Until = now + cooldown;
            else if (compass) cooldown3Until = now + cooldown;
            else if (rush) cooldown2Until = now + cooldown;
            else cooldownUntil = now + cooldown;
        }
        if (phase == dev.bgblades.combat.SrBarrageSystem.START) {
            BARRAGE_TARGET.put(owner, target);
            BUSY.put(owner, now + (dragon ? dev.bgblades.combat.SrDragonSystem.LEN : compass ? dev.bgblades.combat.SrCompassSystem.LEN : rush ? dev.bgblades.combat.SrRushSystem.LEN : dev.bgblades.combat.SrBarrageSystem.LEN));
            HELD.put(target, now + (dragon ? dev.bgblades.combat.SrDragonSystem.LAND : compass ? dev.bgblades.combat.SrCompassSystem.LEN : rush ? dev.bgblades.combat.SrRushSystem.LAND : dev.bgblades.combat.SrBarrageSystem.LEN));
            // 0.54: the view locked for the whole move - his on the target, the target's on him
            if (mc.player != null && (mc.player.getId() == owner || mc.player.getId() == target)) {
                net.minecraft.world.entity.Entity other = mc.level.getEntity(mc.player.getId() == owner ? target : owner);
                lockYaw = mc.player.getYRot();
                if (other != null) {
                    Vec3 d = other.position().subtract(mc.player.position());
                    lockYaw = (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90f;
                }
                lockPitch = mc.player.getXRot();
                viewLocked = true;
                // 0.65: the camera goes round the two of them (CineCam)
                if (mc.player.getId() == owner) dev.bgblades.client.CamLock.beginOrbit(mc, lockYaw);
            }
            if (dragon) SrDragonFx.start(mc.level, owner, target);
            else if (compass) SrCompassFx.start(mc.level, owner, target);
            else if (rush) SrRushFx.start(mc.level, owner, target);
            else SrComboFx.start(mc.level, owner, target);
        } else if (phase == dev.bgblades.combat.SrBarrageSystem.MISS) {
            BUSY.put(owner, now + dev.bgblades.combat.SrBarrageSystem.MISS_LEN);
            if (dragon) SrDragonFx.start(mc.level, owner, -1);
            else if (compass) SrCompassFx.start(mc.level, owner, -1);
            else if (rush) SrRushFx.start(mc.level, owner, -1);
            else SrComboFx.start(mc.level, owner, -1);
        } else {
            BUSY.remove(owner);
            if (dragon) SrDragonFx.end(owner);
            else if (compass) SrCompassFx.end(owner);
            else if (rush) SrRushFx.end(owner);
            else SrComboFx.end(owner);
            if (mc.player != null && mc.player.getId() == owner) dev.bgblades.client.CamLock.stopOrbit(mc);
            Integer t = BARRAGE_TARGET.remove(owner);
            if (t != null) HELD.remove(t);
        }
    }

    private static boolean viewLocked;
    static float lockYaw, lockPitch;
    /** How much of lockYaw he has been turned in this tick (0.96: drawn smoothly in between). */
    private static float lockTurn;

    /** 0.54: while the barrage runs neither he nor his target can turn the view. */
    @SubscribeEvent
    public static void onRenderTick(net.minecraftforge.event.TickEvent.RenderTickEvent event) {
        lockView();
    }

    @SubscribeEvent
    public static void onClientTick(net.minecraftforge.event.TickEvent.ClientTickEvent event) {
        lockView();
    }

    private static void lockView() {
        if (!viewLocked) return;
        var p = Minecraft.getInstance().player;
        if (p == null || !(isBusy(p) || isHeld(p))) {
            viewLocked = false;
            lockTurn = 0;
            dev.bgblades.client.CamLock.stopOrbit(Minecraft.getInstance());
            return;
        }
        p.setYRot(lockYaw);
        p.yRotO = lockYaw - lockTurn;
        p.setXRot(lockPitch);
        p.xRotO = lockPitch;
        p.setYHeadRot(lockYaw);
        p.yHeadRotO = lockYaw - lockTurn;
        p.setYBodyRot(lockYaw);
        p.yBodyRotO = lockYaw - lockTurn;
    }

    public static boolean isBusy(net.minecraft.world.entity.Entity e) {
        Long u = BUSY.get(e.getId());
        return u != null && e.level().getGameTime() < u;
    }

    public static boolean isHeld(net.minecraft.world.entity.Entity e) {
        Long u = HELD.get(e.getId());
        return u != null && e.level().getGameTime() < u;
    }

    /** 0.198: the game rule shortCooldowns has been turned on: what still recharges is ready in a second. */
    public static void shorten() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        long till = mc.level.getGameTime() + dev.bgblades.combat.MoveRules.SHORT;
        cooldownUntil = Math.min(cooldownUntil, till);
        cooldown2Until = Math.min(cooldown2Until, till);
        cooldown3Until = Math.min(cooldown3Until, till);
        cooldown4Until = Math.min(cooldown4Until, till);
        punishUntil = Math.min(punishUntil, till);
        legsUntil = Math.min(legsUntil, till);
        redUntil = Math.min(redUntil, till);
        novaUntil = Math.min(novaUntil, till);
        gojoUntil = Math.min(gojoUntil, till);
        gojo2Until = Math.min(gojo2Until, till);
        gojo3Until = Math.min(gojo3Until, till);
        gojo4Until = Math.min(gojo4Until, till);
        blueUntil = Math.min(blueUntil, till);
        purpleUntil = Math.min(purpleUntil, till);
        genosUntil = Math.min(genosUntil, till);
        genos2Until = Math.min(genos2Until, till);
        genos3Until = Math.min(genos3Until, till);
        genos4Until = Math.min(genos4Until, till);
        genosU3Until = Math.min(genosU3Until, till);
        genosU2Until = Math.min(genosU2Until, till);
        genosU4Until = Math.min(genosU4Until, till);
    }

    private static long cooldown2Until, cooldown3Until, cooldown4Until;

    /** Ticks left before ability 0..3 (Z, X, C, G) is ready. */
    public static int cooldown(int ability) {
        if (dev.bgblades.client.ClientCharacters.of(Minecraft.getInstance().player) == dev.bgblades.combat.CharacterType.GENOS)
            return ability > 3 || Minecraft.getInstance().level == null ? 0 : (int) Math.max(0, (ability == 0 ? genosUntil : ability == 1 ? dev.bgblades.client.hud.UltimateHud.running() ? genosU2Until : genos2Until : ability == 2 ? dev.bgblades.client.hud.UltimateHud.running() ? genosU3Until : genos3Until : dev.bgblades.client.hud.UltimateHud.running() ? genosU4Until : genos4Until) - Minecraft.getInstance().level.getGameTime()); // (0.224)
        if (dev.bgblades.client.ClientCharacters.of(Minecraft.getInstance().player) == dev.bgblades.combat.CharacterType.GOJO) return ability == 0 ? dev.bgblades.client.hud.UltimateHud.running() ? GojoVoidFx.used() ? USED : 0 : gojoLeft() : ability == 1 ? dev.bgblades.client.hud.UltimateHud.running() ? blueLeft() : gojo2Left() : ability == 2 ? gojo3Left() : dev.bgblades.client.hud.UltimateHud.running() ? purpleLeft() : gojo4Left();
        return switch (ability) {
            case 0 -> dev.bgblades.client.hud.UltimateHud.running() ? punishLeft() : cooldownLeft();
            case 1 -> dev.bgblades.client.hud.UltimateHud.running() ? legsLeft() : cooldown2Left();
            case 2 -> dev.bgblades.client.hud.UltimateHud.running() ? novaLeft() : cooldown3Left();
            default -> dev.bgblades.client.hud.UltimateHud.running() ? redLeft() : cooldown4Left();
        };
    }

    private static long punishUntil, legsUntil, redUntil, novaUntil, gojoUntil, gojo2Until, gojo3Until, gojo4Until, blueUntil, purpleUntil, genosUntil, genos2Until, genos3Until, genos4Until, genosU2Until, genosU3Until, genosU4Until;

    /** 0.190: the last of his ultimate. */
    private static int purpleLeft() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? 0 : (int) Math.max(0, purpleUntil - mc.level.getGameTime());
    }

    /** 0.188: the second of his ultimate. */
    private static int blueLeft() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? 0 : (int) Math.max(0, blueUntil - mc.level.getGameTime());
    }

    /** 0.92: his fourth. */
    private static int gojo4Left() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? 0 : (int) Math.max(0, gojo4Until - mc.level.getGameTime());
    }

    /** 0.98: his third. */
    private static int gojo3Left() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? 0 : (int) Math.max(0, gojo3Until - mc.level.getGameTime());
    }

    /** 0.88: his second. */
    public static int gojo2Left() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? 0 : (int) Math.max(0, gojo2Until - mc.level.getGameTime());
    }

    /** 0.85: Gojo's first ability. */
    public static int gojoLeft() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? 0 : (int) Math.max(0, gojoUntil - mc.level.getGameTime());
    }

    /** 0.80: the one of the third: the dark room. */
    private static int novaLeft() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? 0 : (int) Math.max(0, novaUntil - mc.level.getGameTime());
    }

    /** 0.79: the one of the fourth: the red spheres. */
    private static int redLeft() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? 0 : (int) Math.max(0, redUntil - mc.level.getGameTime());
    }

    /** 0.78: the one of the second. */
    private static int legsLeft() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? 0 : (int) Math.max(0, legsUntil - mc.level.getGameTime());
    }

    /** 0.73: the one of the ultimate's first ability. */
    private static int punishLeft() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? 0 : (int) Math.max(0, punishUntil - mc.level.getGameTime());
    }

    /** 0.71: ability 4's. */
    public static int cooldown4Left() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? 0 : (int) Math.max(0, cooldown4Until - mc.level.getGameTime());
    }

    /** 0.69: ability 3's. */
    public static int cooldown3Left() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? 0 : (int) Math.max(0, cooldown3Until - mc.level.getGameTime());
    }

    /** 0.63: ability 2's cooldown (the 0.59 barrage). */
    public static int cooldown2Left() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? 0 : (int) Math.max(0, cooldown2Until - mc.level.getGameTime());
    }

    public static int cooldownLeft() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? 0 : (int) Math.max(0, cooldownUntil - mc.level.getGameTime());
    }

    /** Every client tick for a Akaza in his stance (BladeClient): the events of what he is doing, the glints. */
    public static void tickFx(ClientLevel level, LivingEntity e, boolean on, int sinceToggle) {
        heat(e.getId());
        RandomSource r = level.random;
        if (on && sinceToggle > 9) {
            // the cold blue fire burning on his fists, stronger on the arm that strikes
            for (boolean right : new boolean[]{true, false}) {
                Vec3 p = limb(e, right ? 1 : 3, 1f);
                if (p == null) continue;
                float g = glowNow(e, right, false);
                // the blue fire on his fists only while an arm is lit
                if (g < 0.05f) continue;
                PhotonFx.coldFlame(p, 0.75f + 0.9f * g);
                if (g > 0.3f) {
                    Vec3 el = limb(e, right ? 0 : 2, 1f);
                    if (el != null) {
                        for (double u : new double[]{0.25, 0.55, 0.85}) PhotonFx.coldFlame(el.add(p.subtract(el).scale(u)), 0.9f * g);
                        // sparks thrown off the lit forearm
                        for (int i = 0; i < 2; i++) {
                            Vec3 q = el.add(p.subtract(el).scale(r.nextDouble()));
                            sprite(q, sph(r, 0.06).add(0, 0.02, 0), null, SPARK, true, 0.13f, 0.02f, 7 + r.nextInt(5), r.nextBoolean() ? CYAN : WHITE, 1f);
                        }
                    }
                }
                if (e.tickCount % 4 == 0 && r.nextFloat() < 0.5f)
                    sprite(p.add(sph(r, 0.12)), new Vec3(0, 0.025, 0), null, SPARK, true, 0.12f, 0.02f, 10, ICE, 0.9f);
            }
            for (boolean right : new boolean[]{true, false}) {
                float gl = glowNow(e, right, true);
                if (gl > 0.3f) {
                    Vec3 foot = limb(e, right ? 5 : 7, 1f);
                    if (foot != null) PhotonFx.coldFlame(foot, 1.1f * gl);
                }
            }
        }
        Object[] st = ACTIVE.get(e.getId());
        if (st == null) return;
        CombatAction a = (CombatAction) st[0];
        int t = (int) (level.getGameTime() - (Long) st[1]);
        int done = (Integer) st[2];
        if (t > 120 || (t > 1 && AnimationSystem.current(e) != a)) {
            ACTIVE.remove(e.getId());
            return;
        }
        for (int k = done + 1; k <= t; k++) event(level, e, a, k);
        st[2] = t;
    }

    static Vec3 fwd(LivingEntity e) {
        float yaw = e.getYRot() * Mth.DEG_TO_RAD;
        return new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw));
    }

    private static Vec3 fist(LivingEntity e, boolean right, double ahead) {
        Vec3 f = fwd(e);
        Vec3 p = limb(e, right ? 1 : 3, 1f);
        if (p == null) p = e.position().add(f.scale(0.9)).add(0, 1.35, 0);
        return p.add(f.scale(ahead));
    }

    private static void event(ClientLevel level, LivingEntity e, CombatAction a, int t) {
        RandomSource r = level.random;
        Vec3 f = fwd(e), feet = e.position();
        switch (a) {
            case SR_TRANSFORM -> {
                if (t == 9) {
                    Vec3 chest = feet.add(0, 1.3, 0);
                    sprite(chest, Vec3.ZERO, null, BURST, false, 0.6f, 3.0f, 7, WHITE, 1f); // (its empty part is not black: added to the light it showed as a square)
                    sprite(chest, Vec3.ZERO, null, BURST, false, 0.3f, 1.4f, 4, WHITE, 1f);
                    sprite(feet.add(0, 0.06, 0), Vec3.ZERO, new Vec3(0, 1, 0), RING, true, 0.6f, 4.5f, 10, CYAN, 1f);
                    glints(r, chest, 24, 0.9, 0.12);
                    EffectsManager.shake(chest, 0.9f, 8);
                    sound(level, chest, SoundEvents.AMETHYST_BLOCK_RESONATE, 1.0f, 0.6f);
                    sound(level, chest, SoundEvents.GENERIC_EXPLODE, 0.35f, 1.6f);
                }
            }
            case SR_DASH_PUNCH -> {
                // 0.57: the forward dash ending in a straight right into whoever it ran into
                if (t == 1) sound(level, feet, SoundEvents.PLAYER_ATTACK_SWEEP, 0.6f, 1.4f);
                // 0.112: a stroke straight through and a burst, in the brush of the Z (the user's request)
                Vec3 p = fist(e, true, 0.35);
                SrPunchFx.normal(1, e.getY(), () -> {
                    if (t == 4) SrPunchFx.thrust(p.subtract(f.scale(2.6)).add(0, -0.1, 0), p.add(f.scale(1.9)), 1.8, 0.3f, 9);
                    if (t == 5) SrPunchFx.impact(p.add(f.scale(0.3)), 5.8, f, 22, 0);
                    if (t == 6) SrPunchFx.smoke(p.subtract(f.scale(0.4)), new Vec3(-f.z, 0, f.x), new Vec3(0, 1, 0), 1.3, 30, 310, 1.2, 0, 9);
                });
                if (t == 5) punchBlast(level, e, p, f, 1.1f);
            }
            default -> {}
        }
    }

    /** A blow of his landing on something at 'at' (BladeFx.landed): a small blue burst and a thud. */
    public static void landed(ClientLevel level, net.minecraft.world.entity.Entity attacker, Vec3 at, CombatAction a, int window) {
        if (dev.bgblades.combat.AkazaM1.is(a)) return; // 0.67: SrM1Fx
        heat(attacker.getId());
        RandomSource r = level.random;
        // (0.112: the dash has its own burst)
        if (a != CombatAction.SR_DASH_PUNCH) {
            SrM1Fx.burst(level, at, 0.6f, r);
            glints(r, at, 6, 0.3, 0.09);
        }
        sound(level, at, SoundEvents.PLAYER_ATTACK_STRONG, 0.8f, 0.9f + 0.1f * r.nextFloat());
        sound(level, at, SoundEvents.ZOMBIE_ATTACK_WOODEN_DOOR, 0.25f, 1.6f);
    }

    /** What is heard and felt of the dash's punch, the air bent before it, dust and stones off the ground. */
    private static void punchBlast(ClientLevel level, LivingEntity e, Vec3 p, Vec3 f, float k) {
        RandomSource r = level.random;
        EffectsManager.shakeOnly(p, 0.32f * k, 5);
        Vec3 c = p.add(f.scale(0.5));
        Distortion.add(c, f, 1.6f * k, 5.4f * k, now(0f), 14, 1f);
        BlockState under = groundAt(level, e.position());
        Vec3 ground = new Vec3(c.x, e.getY() + 0.1, c.z);
        DustFx.burst(level, ground, f.add(0, 0.4, 0).normalize(), under, (int) (10 * k));
        if (!under.isAir()) {
            BlockParticleOption bits = new BlockParticleOption(ParticleTypes.BLOCK, under);
            for (int i = 0; i < 14 * k; i++) {
                Vec3 v = f.scale(0.15 + r.nextDouble() * 0.2).add(sph(r, 0.15)).add(0, 0.2 + r.nextDouble() * 0.25, 0);
                level.addParticle(bits, ground.x + r.nextGaussian() * 0.6, ground.y, ground.z + r.nextGaussian() * 0.6, v.x, v.y, v.z);
            }
        }
        sound(level, p, SoundEvents.PLAYER_ATTACK_STRONG, 1.0f, 0.8f);
        sound(level, p, SoundEvents.AMETHYST_BLOCK_BREAK, 0.9f, 0.6f);
        sound(level, p, SoundEvents.GENERIC_EXPLODE, 0.35f * k, 1.7f);
    }

    static BlockState groundAt(ClientLevel level, Vec3 feet) {
        BlockPos at = BlockPos.containing(feet.x, feet.y - 0.2, feet.z);
        BlockState s = level.getBlockState(at);
        // 0.87: ground still broken by an earlier blow is Epic Fight's stand-in block, whose bits are magenta: what was there
        if (s instanceof yesman.epicfight.world.level.block.FractureBlockState broken) {
            BlockState was = broken.getOriginalBlockState(at);
            return was != null ? was : net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
        }
        return s;
    }

    private static void glints(RandomSource r, Vec3 at, int n, double spread, double speed) {
        for (int i = 0; i < n; i++) {
            Vec3 v = sph(r, speed);
            sprite(at.add(sph(r, spread * 0.3)), v, null, SPARK, true, 0.16f, 0.03f, 10 + r.nextInt(8), r.nextBoolean() ? CYAN : ICE, 1f);
        }
    }

    /** A fleck of light drifting up (violet, blue). */
    static void fleck(RandomSource r, Vec3 p) {
        sprite(p, new Vec3(r.nextGaussian() * 0.012, 0.015 + r.nextDouble() * 0.035, r.nextGaussian() * 0.012), null, SPARK, true,
                0.13f, 0.03f, 12 + r.nextInt(10), SrFlame.red ? r.nextInt(3) == 0 ? new float[]{1f, 0.75f, 0.65f} : new float[]{1f, 0.08f, 0.10f} : r.nextInt(3) == 0 ? VIOLET : r.nextBoolean() ? DEEP : ICE, 1f);
    }

    static Vec3 sph(RandomSource r, double s) {
        return new Vec3(r.nextGaussian(), r.nextGaussian(), r.nextGaussian()).normalize().scale(s * (0.4 + 0.6 * r.nextDouble()));
    }

    static void sound(ClientLevel level, Vec3 at, SoundEvent s, float vol, float pitch) {
        level.playLocalSound(at.x, at.y, at.z, s, SoundSource.PLAYERS, vol, pitch, false);
    }

    // ================================================================== the pieces
    /** A picture (billboard when normal is null, else lying across 'normal'), growing s0 -> s1, fading. */
    private record Sprite(Vec3 pos, Vec3 vel, Vec3 normal, ResourceLocation tex, boolean add, float s0, float s1, float born, float life,
                          float[] col, float alpha, float gravity, float spin, float spinRate) {}

    /** A speed line: shot from pos along dir at 'speed' blocks a tick, 'length' long. */
    private record Streak(Vec3 pos, Vec3 dir, float speed, float length, float width, float born, float life, float[] col) {}

    /** A limb lit up: elbow -> fist (or knee -> foot), from 'from' to 'to' ticks after 'start'. */
    private record Glow(int id, boolean right, boolean leg, float start, float from, float to, float power) {}

    private static final List<Streak> STREAKS = new ArrayList<>();
    /** entity id -> {elbow R, fist R, elbow L, fist L, knee R, foot R} where they were drawn this frame (BladeRenderer). */
    private static final Map<Integer, Vec3[]> JOINTS = new HashMap<>();

    public static void recordJoints(int id, Vec3[] pts) {
        JOINTS.put(id, pts);
    }

    /** Where a limb point was drawn this frame (index into JOINTS), or the animator's guess. */
    static Vec3 limb(LivingEntity e, int i, float partial) {
        Vec3[] j = JOINTS.get(e.getId());
        if (j != null && i < j.length && j[i] != null) return j[i];
        return switch (i) {
            case 0 -> ClientFxJoints.point(e, "Hand_R", Vec3.ZERO, partial);
            case 1 -> ClientFxJoints.point(e, "Tool_R", Vec3.ZERO, partial);
            case 2 -> ClientFxJoints.point(e, "Hand_L", Vec3.ZERO, partial);
            case 3 -> ClientFxJoints.point(e, "Tool_L", Vec3.ZERO, partial);
            case 4 -> ClientFxJoints.point(e, "Leg_R", Vec3.ZERO, partial);
            case 5 -> ClientFxJoints.point(e, "Leg_R", new Vec3(0, -0.72, 0), partial);
            case 6 -> ClientFxJoints.point(e, "Leg_L", Vec3.ZERO, partial);
            case 7 -> ClientFxJoints.point(e, "Leg_L", new Vec3(0, -0.72, 0), partial);
            case 8 -> ClientFxJoints.point(e, "Arm_R", Vec3.ZERO, partial);
            default -> ClientFxJoints.point(e, "Arm_L", Vec3.ZERO, partial);
        };
    }
    private static final List<Glow> GLOWS = new ArrayList<>();

    private static void glow(LivingEntity e, boolean right, boolean leg, float from, float to) {
        glow(e, right, leg, from, to, 1f);
    }

    /** power above 1: the whole limb blue (the upper arm too), brighter. */
    private static void glow(LivingEntity e, boolean right, boolean leg, float from, float to, float power) {
        GLOWS.removeIf(g -> g.id == e.getId() && g.right == right && g.leg == leg);
        GLOWS.add(new Glow(e.getId(), right, leg, now(0f), from, to, power));
    }

    /** How lit that limb is now (0..1): up in 1.5 ticks, down over 3. */
    private static float glowNow(LivingEntity e, boolean right, boolean leg) {
        return glowNow(e.getId(), right, leg, now(0f));
    }

    private static float glowNow(int id, boolean right, boolean leg, float time) {
        float best = 0f;
        for (Glow g : GLOWS) {
            if (g.id != id || g.right != right || g.leg != leg) continue;
            float age = time - g.start;
            float k = Mth.clamp((age - g.from) / 1.5f, 0f, 1f) * Mth.clamp((g.to - age) / 3f + 1f, 0f, 1f);
            if (age > g.to) k = Mth.clamp(1f - (age - g.to) / 3f, 0f, 1f);
            if (age < g.from - 0.01f) k = 0f;
            best = Math.max(best, k);
        }
        return best;
    }

    /** A white ink crescent round c in the plane (x, y): radius r0 -> r1, from angle a0 over sweep, 'delay' ticks late. */
    private record Crescent(Vec3 c, Vec3 x, Vec3 y, float r0, float r1, float a0, float sweep, float width, float born, float life, float[] col) {}

    /** A limb's path: a joint (plus an offset in its frame) followed from 'from' to 'to' ticks after it starts. */
    private static final class Track {
        final int id;
        final String joint;
        final Vec3 local;
        final float start, from, to, width;
        final ArrayDeque<float[]> samples = new ArrayDeque<>(); // x, y, z, time

        Track(int id, String joint, Vec3 local, float start, float from, float to, float width) {
            this.id = id;
            this.joint = joint;
            this.local = local;
            this.start = start;
            this.from = from;
            this.to = to;
            this.width = width;
        }
    }

    private static final List<Sprite> SPRITES = new ArrayList<>();
    private static final List<Crescent> CRESCENTS = new ArrayList<>();
    private static final List<Track> TRACKS = new ArrayList<>();

    private static float now(float partial) {
        ClientLevel level = Minecraft.getInstance().level;
        return level == null ? 0f : (float) (level.getGameTime() % 100000L) + partial;
    }

    private static void sprite(Vec3 p, Vec3 v, Vec3 n, ResourceLocation tex, boolean add, float s0, float s1, float life, float[] col, float alpha) {
        sprite(p, v, n, tex, add, s0, s1, life, col, alpha, 0f);
    }

    private static void sprite(Vec3 p, Vec3 v, Vec3 n, ResourceLocation tex, boolean add, float s0, float s1, float life, float[] col, float alpha, float gravity) {
        SPRITES.add(new Sprite(p, v, n == null ? null : n.normalize(), tex, add, s0, s1, now(0f), life, col, alpha, gravity,
                (float) (Math.random() * Math.PI * 2), tex == RING ? 0.18f : tex == BURST ? 0.05f : tex == ORB ? -0.12f : 0f));
        if (SrFlame.hot && add && col != SrComboFx.RED && (tex == RING || tex == WAVE || tex == BURST)) sprite(p, v, n, tex, true, s0 * 1.16f, s1 * 1.16f, life, SrComboFx.RED, alpha * 0.9f, gravity);
    }

    private static void ring(Vec3 c, Vec3 n, float r0, float r1, float life, float delay) {
        SPRITES.add(new Sprite(c, Vec3.ZERO, n.normalize(), RING, true, r0 * 2, r1 * 2, now(0f) + delay, life, CYAN, 1f, 0f,
                (float) (Math.random() * Math.PI * 2), (Math.random() < 0.5 ? -1 : 1) * 0.22f));
    }

    private static void crescent(Vec3 c, Vec3 x, Vec3 y, float r0, float r1, float a0, float sweep, float width, float life, float delay) {
        crescent(c, x, y, r0, r1, a0, sweep, width, life, delay, new float[]{1f, 1f, 1f});
    }

    private static void crescent(Vec3 c, Vec3 x, Vec3 y, float r0, float r1, float a0, float sweep, float width, float life, float delay, float[] col) {
        CRESCENTS.add(new Crescent(c, x.normalize(), y.normalize(), r0, r1, a0, sweep, width, now(0f) + delay, life, col));
    }

    private static void track(LivingEntity e, String joint, Vec3 local, float from, float to, float width) {
        TRACKS.removeIf(t -> t.id == e.getId() && t.joint.equals(joint));
        TRACKS.add(new Track(e.getId(), joint, local, now(0f), from, to, width));
    }

    // ================================================================== drawing
    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        SrComboFx.resync();
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            SPRITES.clear();
            Distortion.clear();
            CRESCENTS.clear();
            TRACKS.clear();
            ACTIVE.clear();
            STREAKS.clear();
            GLOWS.clear();
            JOINTS.clear();
            BUSY.clear();
            HELD.clear();
            BARRAGE_TARGET.clear();
            return;
        }
        if (SPRITES.isEmpty() && CRESCENTS.isEmpty() && TRACKS.isEmpty() && STREAKS.isEmpty() && GLOWS.isEmpty() && Distortion.isEmpty()) return;
        float time = now(event.getPartialTick());
        Vec3 cam = event.getCamera().getPosition();
        PoseStack.Pose ps = event.getPoseStack().last();
        // 0.57: what is behind the energy waves seen bent through them (before the waves themselves are drawn)
        Distortion.render(ps.pose(), cam, time);
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        List<RenderType> used = new ArrayList<>();

        // the limbs' paths: sample where the joint is now, draw the ribbon (black edge under a cyan core)
        Iterator<Track> ti = TRACKS.iterator();
        while (ti.hasNext()) {
            Track tr = ti.next();
            float age = time - tr.start;
            if (age > tr.to + 8 || age < -1) {
                ti.remove();
                continue;
            }
            if (age >= tr.from && age <= tr.to && mc.level.getEntity(tr.id) instanceof LivingEntity le) {
                Vec3 p = tr.joint.equals("Tool_R") ? limb(le, 1, event.getPartialTick()) : tr.joint.equals("Leg_R") ? limb(le, 5, event.getPartialTick())
                        : ClientFxJoints.point(le, tr.joint, tr.local, event.getPartialTick());
                if (DEBUG && mc.level.getGameTime() % 2 == 0)
                    BGBlades.LOGGER.info("[autotest] akaza track {} age={} p={} samples={}", tr.joint, age, p, tr.samples.size());
                float[] last = tr.samples.peekLast();
                if (p != null && (last == null || p.distanceToSqr(last[0], last[1], last[2]) > 0.0025))
                    tr.samples.addLast(new float[]{(float) p.x, (float) p.y, (float) p.z, time});
            }
            while (!tr.samples.isEmpty() && time - tr.samples.peekFirst()[3] > 4.5f) tr.samples.pollFirst();
            if (tr.samples.size() < 2) continue;
            RenderType edge = RenderType.entityTranslucentEmissive(BAND), core = RenderType.eyes(BAND);
            ribbon(buffers.getBuffer(edge), ps, cam, tr, time, tr.width * 1.7f, new float[]{0.02f, 0.03f, 0.06f}, 0.85f, false);
            ribbon(buffers.getBuffer(core), ps, cam, tr, time, tr.width, CYAN, 1f, true);
            ribbon(buffers.getBuffer(core), ps, cam, tr, time, tr.width * 0.35f, WHITE, 0.9f, true);
            if (!used.contains(edge)) used.add(edge);
            if (!used.contains(core)) used.add(core);
        }

        Iterator<Streak> sti = STREAKS.iterator();
        while (sti.hasNext()) {
            Streak st = sti.next();
            float age = time - st.born;
            if (age > st.life) {
                sti.remove();
                continue;
            }
            if (age < 0) continue;
            RenderType rt = RenderType.eyes(BAND);
            float k = age / st.life;
            Vec3 head = st.pos.add(st.dir.scale(st.speed * age * (1.4f - 0.4f * k) + st.length));
            Vec3 tail = head.subtract(st.dir.scale(st.length * (1f - 0.6f * k)));
            float a = (1f - k) * (1f - k);
            segment(buffers.getBuffer(rt), ps, cam, tail, head, st.width * (1f - 0.5f * k), st.col, a, true);
            if (!used.contains(rt)) used.add(rt);
        }

        Iterator<Glow> gi = GLOWS.iterator();
        while (gi.hasNext()) {
            Glow gw = gi.next();
            if (time - gw.start > gw.to + 4) {
                gi.remove();
                continue;
            }
            float k = glowNow(gw.id, gw.right, gw.leg, time);
            if (k <= 0.01f || !(mc.level.getEntity(gw.id) instanceof LivingEntity le)) continue;
            float pt = event.getPartialTick();
            Vec3 a0 = limb(le, gw.leg ? (gw.right ? 4 : 6) : gw.right ? 0 : 2, pt);
            Vec3 a1 = limb(le, gw.leg ? (gw.right ? 5 : 7) : gw.right ? 1 : 3, pt);
            if (a0 == null || a1 == null) continue;
            Vec3 sh = gw.power > 1.2f && !gw.leg ? limb(le, gw.right ? 8 : 9, pt) : null;
            drawGlow(buffers, used, ps, cam, a0, a1, sh, k * Math.min(1.3f, gw.power), time + gw.id);
        }

        Iterator<Sprite> si = SPRITES.iterator();
        while (si.hasNext()) {
            Sprite sp = si.next();
            float age = time - sp.born;
            if (age > sp.life) {
                si.remove();
                continue;
            }
            if (age < 0) continue;
            RenderType rt = sp.add ? RenderType.eyes(sp.tex) : RenderType.entityTranslucentEmissive(sp.tex);
            drawSprite(buffers.getBuffer(rt), ps, cam, sp, age);
            if (!used.contains(rt)) used.add(rt);
        }

        Iterator<Crescent> ci = CRESCENTS.iterator();
        while (ci.hasNext()) {
            Crescent cr = ci.next();
            float age = time - cr.born;
            if (age > cr.life) {
                ci.remove();
                continue;
            }
            if (age < 0) continue;
            RenderType rt = RenderType.entityTranslucentEmissive(BRUSH);
            drawCrescent(buffers.getBuffer(rt), ps, cam, cr, age);
            if (!used.contains(rt)) used.add(rt);
        }
        for (RenderType rt : used) buffers.endBatch(rt);
    }

    private static void drawSprite(VertexConsumer vc, PoseStack.Pose ps, Vec3 cam, Sprite sp, float age) {
        float k = Mth.clamp(age / sp.life, 0f, 1f);
        float grow = 1f - (1f - k) * (1f - k) * (1f - k);
        float size = sp.s0 + (sp.s1 - sp.s0) * grow;
        float fade = (float) Math.pow(1f - k, 1.3);
        Vec3 p = sp.pos.add(sp.vel.scale(age)).add(0, -sp.gravity * age * age * 0.5, 0);
        Vec3 n = sp.normal != null ? sp.normal : p.subtract(cam).normalize();
        Vec3 ax = Math.abs(n.y) < 0.95 ? n.cross(new Vec3(0, 1, 0)).normalize() : n.cross(new Vec3(1, 0, 0)).normalize();
        Vec3 ay = n.cross(ax).normalize();
        double ang = sp.spin + sp.spinRate * age;
        double c = Math.cos(ang), s = Math.sin(ang);
        Vec3 ux = ax.scale(c).add(ay.scale(s)).scale(size * 0.5), uy = ay.scale(c).subtract(ax.scale(s)).scale(size * 0.5);
        Vec3 q = p.subtract(cam);
        float a = sp.alpha * fade * (0.85f + 0.15f * (float) Math.sin(age * 3.1f + sp.spin * 5f));
        float r = sp.col[0], g = sp.col[1], b = sp.col[2];
        if (sp.add) {
            r *= a;
            g *= a;
            b *= a;
        }
        quad(vc, ps, q.subtract(ux).subtract(uy), q.add(ux).subtract(uy), q.add(ux).add(uy), q.subtract(ux).add(uy), r, g, b, a);
    }

    private static void drawCrescent(VertexConsumer vc, PoseStack.Pose ps, Vec3 cam, Crescent cr, float age) {
        float k = Mth.clamp(age / cr.life, 0f, 1f);
        float grow = 1f - (1f - k) * (1f - k);
        float rad = cr.r0 + (cr.r1 - cr.r0) * grow;
        float fade = k < 0.35f ? 1f : 1f - (k - 0.35f) / 0.65f;
        float draw = Mth.clamp(age / 2.0f, 0f, 1f); // the stroke drawn round in 2 ticks
        int seg = 40;
        Matrix4f m = ps.pose();
        Matrix3f nm = ps.normal();
        Vec3 pi = null, po = null;
        float pu = 0;
        for (int i = 0; i <= seg; i++) {
            float u = i / (float) seg;
            double th = cr.a0 + cr.sweep * u * draw;
            Vec3 radial = cr.x.scale(Math.cos(th)).add(cr.y.scale(Math.sin(th)));
            double w = cr.width * (0.6 + 0.4 * fade);
            Vec3 in = cr.c.add(radial.scale(rad - w * 0.5)).subtract(cam), out = cr.c.add(radial.scale(rad + w * 0.5)).subtract(cam);
            if (pi != null) {
                v(vc, m, nm, pi, pu, 0f, cr.col[0], cr.col[1], cr.col[2], fade);
                v(vc, m, nm, po, pu, 1f, cr.col[0], cr.col[1], cr.col[2], fade);
                v(vc, m, nm, out, u, 1f, cr.col[0], cr.col[1], cr.col[2], fade);
                v(vc, m, nm, in, u, 0f, cr.col[0], cr.col[1], cr.col[2], fade);
                v(vc, m, nm, in, u, 0f, cr.col[0], cr.col[1], cr.col[2], fade);
                v(vc, m, nm, out, u, 1f, cr.col[0], cr.col[1], cr.col[2], fade);
                v(vc, m, nm, po, pu, 1f, cr.col[0], cr.col[1], cr.col[2], fade);
                v(vc, m, nm, pi, pu, 0f, cr.col[0], cr.col[1], cr.col[2], fade);
            }
            pi = in;
            po = out;
            pu = u;
        }
    }

    private static void ribbon(VertexConsumer vc, PoseStack.Pose ps, Vec3 cam, Track tr, float time, float width, float[] col, float alpha, boolean add) {
        Matrix4f m = ps.pose();
        Matrix3f nm = ps.normal();
        float[][] raw = tr.samples.toArray(new float[0][]);
        // smoothed: 4 points between each pair of samples (Catmull-Rom), the time interpolated too
        int sub = 4;
        float[][] s = new float[(raw.length - 1) * sub + 1][];
        for (int i = 0; i < raw.length - 1; i++) {
            float[] a0 = raw[Math.max(0, i - 1)], a1 = raw[i], a2 = raw[i + 1], a3 = raw[Math.min(raw.length - 1, i + 2)];
            for (int k = 0; k < sub; k++) {
                float u = k / (float) sub, u2 = u * u, u3 = u2 * u;
                float[] q = new float[4];
                for (int c = 0; c < 4; c++)
                    q[c] = 0.5f * (2 * a1[c] + (-a0[c] + a2[c]) * u + (2 * a0[c] - 5 * a1[c] + 4 * a2[c] - a3[c]) * u2 + (-a0[c] + 3 * a1[c] - 3 * a2[c] + a3[c]) * u3);
                s[i * sub + k] = q;
            }
        }
        s[s.length - 1] = raw[raw.length - 1];
        Vec3 pi = null, po = null;
        float pa = 0, pu = 0;
        for (int i = 0; i < s.length; i++) {
            Vec3 p = new Vec3(s[i][0], s[i][1], s[i][2]);
            Vec3 nb = new Vec3(s[Math.min(s.length - 1, i + 1)][0], s[Math.min(s.length - 1, i + 1)][1], s[Math.min(s.length - 1, i + 1)][2]);
            Vec3 pb = new Vec3(s[Math.max(0, i - 1)][0], s[Math.max(0, i - 1)][1], s[Math.max(0, i - 1)][2]);
            Vec3 tan = nb.subtract(pb);
            Vec3 side = tan.cross(p.subtract(cam));
            if (side.lengthSqr() < 1e-8) continue;
            side = side.normalize();
            float k = Mth.clamp(1f - (time - s[i][3]) / 4.5f, 0f, 1f);
            float u = i / (float) Math.max(1, s.length - 1);
            float w = width * (0.3f + 0.7f * (float) Math.sin(Math.PI * Math.min(1f, u * 1.1f))) * (0.5f + 0.5f * k);
            float a = alpha * k * k;
            float r = col[0], g = col[1], b = col[2];
            if (add) {
                r *= a;
                g *= a;
                b *= a;
            }
            Vec3 in = p.subtract(side.scale(w * 0.5)).subtract(cam), out = p.add(side.scale(w * 0.5)).subtract(cam);
            if (pi != null) {
                v(vc, m, nm, pi, pu, 0f, r, g, b, pa);
                v(vc, m, nm, po, pu, 1f, r, g, b, pa);
                v(vc, m, nm, out, u, 1f, r, g, b, a);
                v(vc, m, nm, in, u, 0f, r, g, b, a);
                v(vc, m, nm, in, u, 0f, r, g, b, a);
                v(vc, m, nm, out, u, 1f, r, g, b, a);
                v(vc, m, nm, po, pu, 1f, r, g, b, pa);
                v(vc, m, nm, pi, pu, 0f, r, g, b, pa);
            }
            pi = in;
            po = out;
            pa = a;
            pu = u;
        }
    }

    /** A camera-facing band from a (width w0, colour c0) to b (w1, c1), additive (premultiplied). */
    private static void gradient(VertexConsumer vc, PoseStack.Pose ps, Vec3 cam, Vec3 a, Vec3 b, float w0, float w1, float[] c0, float[] c1, float al0, float al1) {
        Vec3 d = b.subtract(a);
        Vec3 side = d.cross(a.add(b).scale(0.5).subtract(cam));
        if (side.lengthSqr() < 1e-9) return;
        side = side.normalize();
        Vec3 qa = a.subtract(cam), qb = b.subtract(cam);
        Vec3 s0 = side.scale(w0 * 0.5), s1 = side.scale(w1 * 0.5);
        Matrix4f m = ps.pose();
        Matrix3f n = ps.normal();
        Vec3 p0 = qa.subtract(s0), p1 = qa.add(s0), p2 = qb.add(s1), p3 = qb.subtract(s1);
        float r0 = c0[0] * al0, g0 = c0[1] * al0, bl0 = c0[2] * al0, r1 = c1[0] * al1, g1 = c1[1] * al1, bl1 = c1[2] * al1;
        v(vc, m, n, p0, 0f, 0f, r0, g0, bl0, al0);
        v(vc, m, n, p1, 0f, 1f, r0, g0, bl0, al0);
        v(vc, m, n, p2, 1f, 1f, r1, g1, bl1, al1);
        v(vc, m, n, p3, 1f, 0f, r1, g1, bl1, al1);
        v(vc, m, n, p3, 1f, 0f, r1, g1, bl1, al1);
        v(vc, m, n, p2, 1f, 1f, r1, g1, bl1, al1);
        v(vc, m, n, p1, 0f, 1f, r0, g0, bl0, al0);
        v(vc, m, n, p0, 0f, 0f, r0, g0, bl0, al0);
    }

    /** A camera-facing band from a to b ('add': premultiplied, for the additive types). */
    private static void segment(VertexConsumer vc, PoseStack.Pose ps, Vec3 cam, Vec3 a, Vec3 b, float width, float[] col, float alpha, boolean add) {
        Vec3 d = b.subtract(a);
        Vec3 side = d.cross(a.add(b).scale(0.5).subtract(cam));
        if (side.lengthSqr() < 1e-9) return;
        side = side.normalize().scale(width * 0.5);
        float r = col[0], g = col[1], bl = col[2];
        if (add) {
            r *= alpha;
            g *= alpha;
            bl *= alpha;
        }
        Vec3 qa = a.subtract(cam), qb = b.subtract(cam);
        Matrix4f m = ps.pose();
        Matrix3f n = ps.normal();
        Vec3 p0 = qa.subtract(side), p1 = qa.add(side), p2 = qb.add(side), p3 = qb.subtract(side);
        v(vc, m, n, p0, 0f, 0f, r, g, bl, alpha);
        v(vc, m, n, p1, 0f, 1f, r, g, bl, alpha);
        v(vc, m, n, p2, 1f, 1f, r, g, bl, alpha);
        v(vc, m, n, p3, 1f, 0f, r, g, bl, alpha);
        v(vc, m, n, p3, 1f, 0f, r, g, bl, alpha);
        v(vc, m, n, p2, 1f, 1f, r, g, bl, alpha);
        v(vc, m, n, p1, 0f, 1f, r, g, bl, alpha);
        v(vc, m, n, p0, 0f, 0f, r, g, bl, alpha);
    }

    /**
     * A forearm (or shin) lit up from a0 to a1: a deep blue haze round it, a cyan body, a white-hot core, rings of
     * light running down it to the fist and turning, glints spiralling round it, a bright ball at the fist.
     */
    private static void drawGlow(MultiBufferSource.BufferSource buffers, List<RenderType> used, PoseStack.Pose ps, Vec3 cam, Vec3 a0, Vec3 a1,
                                 Vec3 shoulder, float k, float time) {
        float pulse = 0.85f + 0.15f * (float) Math.sin(time * 2.6f);
        Vec3 axis = a1.subtract(a0);
        double len = axis.length();
        if (len < 1e-4) return;
        Vec3 ax = axis.scale(1 / len);
        // a little past both ends: the light spills over the elbow and the knuckles
        Vec3 b0 = a0.subtract(ax.scale(0.06)), b1 = a1.add(ax.scale(0.1));
        RenderType band = RenderType.eyes(BAND);
        VertexConsumer vc = buffers.getBuffer(band);
        // wider than the arm itself (0.25 thick): the light wraps round it; bright at the fist, darker and darker
        // blue towards the elbow (and, the whole arm lit, on up the upper arm to a deep dark blue at the shoulder)
        float kk = Math.min(1f, k);
        float[] DARK = {0.03f, 0.12f, 0.55f};
        gradient(vc, ps, cam, b0, b1, 0.7f * kk, 1.1f * kk, DARK, DEEP, 0.6f * kk * pulse, 0.85f * kk * pulse);
        gradient(vc, ps, cam, b0, b1, 0.38f * kk, 0.72f * kk, DEEP, CYAN, 0.7f * kk * pulse, 1.0f * kk * pulse);
        gradient(vc, ps, cam, b0, b1, 0.16f * kk, 0.4f * kk, DEEP, WHITE, 0.5f * kk, 1.0f * kk);
        if (shoulder != null) {
            gradient(vc, ps, cam, shoulder, a0, 0.45f * kk, 0.7f * kk, new float[]{0.01f, 0.04f, 0.3f}, DARK, 0.35f * kk * pulse, 0.6f * kk * pulse);
            gradient(vc, ps, cam, shoulder, a0, 0.2f * kk, 0.36f * kk, DARK, DEEP, 0.3f * kk, 0.6f * kk);
        }
        if (!used.contains(band)) used.add(band);
        // rings of light running down to the fist, turning
        Vec3 px = Math.abs(ax.y) < 0.95 ? ax.cross(new Vec3(0, 1, 0)).normalize() : ax.cross(new Vec3(1, 0, 0)).normalize();
        Vec3 py = ax.cross(px).normalize();
        RenderType ring = RenderType.eyes(RING);
        VertexConsumer rv = buffers.getBuffer(ring);
        for (int i = 0; i < 3; i++) {
            float ph = (time * 0.3f + i / 3f) % 1f;
            Vec3 c = a0.add(axis.scale(0.15 + 0.85 * ph)).subtract(cam);
            float size = (0.42f - 0.16f * ph) * k;
            double ang = time * 0.5 + i * 2.1;
            Vec3 ux = px.scale(Math.cos(ang)).add(py.scale(Math.sin(ang))).scale(size * 0.5), uy = py.scale(Math.cos(ang)).subtract(px.scale(Math.sin(ang))).scale(size * 0.5);
            float a = k * (float) Math.sin(Math.PI * ph);
            quad(rv, ps, c.subtract(ux).subtract(uy), c.add(ux).subtract(uy), c.add(ux).add(uy), c.subtract(ux).add(uy), CYAN[0] * a, CYAN[1] * a, CYAN[2] * a, a);
        }
        if (!used.contains(ring)) used.add(ring);
        // glints spiralling round it, and the ball of light at the fist
        RenderType sp = RenderType.eyes(SPARK);
        VertexConsumer sv = buffers.getBuffer(sp);
        for (int i = 0; i < 6; i++) {
            float u = (time * 0.22f + i / 6f) % 1f;
            double ang = time * 1.1 + i * Math.PI / 3;
            Vec3 c = a0.add(axis.scale(u)).add(px.scale(Math.cos(ang) * 0.17)).add(py.scale(Math.sin(ang) * 0.17));
            billboard(sv, ps, cam, c, 0.16f * k, WHITE, k * (float) Math.sin(Math.PI * u));
        }
        if (!used.contains(sp)) used.add(sp);
        RenderType orb = RenderType.eyes(ORB);
        billboard(buffers.getBuffer(orb), ps, cam, a1.add(ax.scale(0.08)), 0.95f * k * pulse, CYAN, Math.min(1f, k));
        if (!used.contains(orb)) used.add(orb);
    }

    private static void billboard(VertexConsumer vc, PoseStack.Pose ps, Vec3 cam, Vec3 p, float size, float[] col, float a) {
        Vec3 n = p.subtract(cam).normalize();
        Vec3 ax = Math.abs(n.y) < 0.95 ? n.cross(new Vec3(0, 1, 0)).normalize() : n.cross(new Vec3(1, 0, 0)).normalize();
        Vec3 ay = n.cross(ax).normalize();
        Vec3 ux = ax.scale(size * 0.5), uy = ay.scale(size * 0.5), q = p.subtract(cam);
        quad(vc, ps, q.subtract(ux).subtract(uy), q.add(ux).subtract(uy), q.add(ux).add(uy), q.subtract(ux).add(uy), col[0] * a, col[1] * a, col[2] * a, a);
    }

    private static void quad(VertexConsumer vc, PoseStack.Pose ps, Vec3 p0, Vec3 p1, Vec3 p2, Vec3 p3, float r, float g, float b, float a) {
        Matrix4f m = ps.pose();
        Matrix3f n = ps.normal();
        v(vc, m, n, p0, 0f, 0f, r, g, b, a);
        v(vc, m, n, p1, 1f, 0f, r, g, b, a);
        v(vc, m, n, p2, 1f, 1f, r, g, b, a);
        v(vc, m, n, p3, 0f, 1f, r, g, b, a);
        v(vc, m, n, p3, 0f, 1f, r, g, b, a);
        v(vc, m, n, p2, 1f, 1f, r, g, b, a);
        v(vc, m, n, p1, 1f, 0f, r, g, b, a);
        v(vc, m, n, p0, 0f, 0f, r, g, b, a);
    }

    /** 0.122: Akaza's blue, a little lighter (the same numbers as in shaders/include/sr_light.glsl and tools/srlight.py). */
    static final float LIGHTER_R = 0.18f, LIGHTER_G = 0.34f, LIGHTER_B = 0.20f;

    /** One of Akaza's corners: its blue a little lighter. */
    static void v(VertexConsumer vc, Matrix4f m, Matrix3f n, Vec3 p, float u, float vv, float r, float g, float b, float a) {
        float d = Math.max(b - Math.max(r, g), 0f);
        raw(vc, m, n, p, u, vv, r + LIGHTER_R * d, g + LIGHTER_G * d, b + LIGHTER_B * d, a);
    }

    /** A corner in the very colour it is given (Gojo's effects come here). */
    static void raw(VertexConsumer vc, Matrix4f m, Matrix3f n, Vec3 p, float u, float vv, float r, float g, float b, float a) {
        vc.vertex(m, (float) p.x, (float) p.y, (float) p.z).color(Mth.clamp(r, 0f, 1f), Mth.clamp(g, 0f, 1f), Mth.clamp(b, 0f, 1f), Mth.clamp(a, 0f, 1f))
                .uv(u, vv).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_BRIGHT).normal(n, 0f, 1f, 0f).endVertex();
    }

    public static void clear() {
        STREAKS.clear();
        GLOWS.clear();
        SPRITES.clear();
        CRESCENTS.clear();
        TRACKS.clear();
        ACTIVE.clear();
    }
}
