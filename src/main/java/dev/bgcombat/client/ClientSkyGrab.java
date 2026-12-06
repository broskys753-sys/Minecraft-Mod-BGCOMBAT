package dev.bgcombat.client;

import dev.bgcombat.BGCombat;
import dev.bgcombat.client.animation.AnimationSystem;
import dev.bgcombat.client.fx.EffectsManager;
import dev.bgcombat.client.fx.ExplosionFx;
import dev.bgcombat.combat.CombatAction;
import dev.bgcombat.combat.SkyGrabSystem;
import dev.bgcombat.network.NetworkManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import yesman.epicfight.api.animation.Joint;
import yesman.epicfight.api.animation.Pose;
import yesman.epicfight.api.model.Armature;
import yesman.epicfight.api.utils.math.OpenMatrix4f;
import yesman.epicfight.world.capabilities.EpicFightCapabilities;
import yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * Explosive Sky Grab on every client: the hand-foot link and the effects.
 * <p>
 * While an attacker holds a target, the target is drawn with its grabbed foot exactly on the attacker's
 * animated right hand: every frame the hand is read from Epic Fight itself (the attacker's current pose,
 * the Tool_R joint, the model matrix), and the target's position is set there (its sky_grabbed clip keeps its
 * right ankle on its own origin). So the two models stay joined whatever the camera, the latency or the
 * spin speed; the server keeps the target's real position next to it (SkyGrabSystem.hold).
 */
@Mod.EventBusSubscriber(modid = BGCombat.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class ClientSkyGrab {
    private static final class Link {
        final int targetId;
        long start;
        int phase;
        Vec3 lastBody;

        Link(int targetId, long start, int phase) {
            this.targetId = targetId;
            this.start = start;
            this.phase = phase;
        }
    }

    private static final Map<Integer, Link> LINKS = new HashMap<>();
    /** Attackers in the pursuit flight (entity id -> client tick it ends). */
    private static final Map<Integer, Long> PURSUING = new HashMap<>();
    /** Thrown targets: trail (entity id -> client tick it ends). */
    private static final Map<Integer, Long> THROWN = new HashMap<>();
    private static long ticks;
    private static int handFailures;

    // ---------------------------------------------------------------- the local player's own sequence
    public static int ownPhase = SkyGrabSystem.NONE;
    public static int ownTarget = -1;
    public static long ownPhaseTick;
    public static long windowUntil;

    private ClientSkyGrab() {}

    public static long now() {
        return ticks;
    }

    public static boolean windowOpen() {
        return ownPhase == SkyGrabSystem.WINDOW && ticks <= windowUntil;
    }

    public static void setOwnPhase(int phase) {
        ownPhase = phase;
        ownPhaseTick = ticks;
    }

    // ---------------------------------------------------------------- server messages
    public static void onMessage(NetworkManager.SkyGrabMsg m) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;
        Entity attacker = level.getEntity(m.attackerId());
        Entity target = m.targetId() >= 0 ? level.getEntity(m.targetId()) : null;
        boolean own = attacker != null && attacker == mc.player;
        switch (m.phase()) {
            case SkyGrabSystem.WINDOW -> {
                if (own) {
                    setOwnPhase(SkyGrabSystem.WINDOW);
                    ownTarget = m.targetId();
                    windowUntil = ticks + dev.bgcombat.config.CombatConfig.get().skyGrabPursuitWindowTicks;
                }
            }
            case SkyGrabSystem.PURSUIT -> {
                PURSUING.put(m.attackerId(), ticks + dev.bgcombat.config.CombatConfig.get().skyGrabPursuitMaxTicks + 8);
                if (!own && attacker != null) ExplosionFx.skyPursuit(level, attacker.position(), Vec3.ZERO);
            }
            case SkyGrabSystem.HOLD -> {
                PURSUING.remove(m.attackerId());
                LINKS.put(m.attackerId(), new Link(m.targetId(), ticks, SkyGrabSystem.HOLD));
                if (target instanceof Player tp) AnimationSystem.playAction(tp, CombatAction.SKY_GRABBED);
                if (target != null) ExplosionFx.skyCatch(level, target.position());
                if (own) {
                    setOwnPhase(SkyGrabSystem.HOLD);
                    ClientCombatController.INSTANCE.onSkyPhase(SkyGrabSystem.HOLD);
                }
            }
            case SkyGrabSystem.THROW -> {
                Link l = LINKS.get(m.attackerId());
                if (l != null) {
                    l.phase = SkyGrabSystem.THROW;
                    l.start = ticks - SkyGrabSystem.HOLD_TICKS; // the table continues past the spin
                }
                if (own) {
                    setOwnPhase(SkyGrabSystem.THROW);
                    ClientCombatController.INSTANCE.onSkyPhase(SkyGrabSystem.THROW);
                }
            }
            case SkyGrabSystem.NONE -> {
                // thrown: let go, effects, trail behind the body
                Link l = LINKS.remove(m.attackerId());
                if (attacker instanceof LivingEntity a && target != null) {
                    Vec3 hand = target.position();
                    Vec3 dir = a.getLookAngle();
                    ExplosionFx.skyThrow(level, hand, new Vec3(dir.x, 0, dir.z).normalize());
                    THROWN.put(target.getId(), ticks + 26);
                }
                if (target instanceof Player tp) AnimationSystem.playAction(tp, CombatAction.SKY_THROWN);
                if (own) {
                    setOwnPhase(SkyGrabSystem.NONE);
                    ownTarget = -1;
                }
            }
            default -> {
                // aborted
                LINKS.remove(m.attackerId());
                PURSUING.remove(m.attackerId());
                if (own) {
                    setOwnPhase(SkyGrabSystem.NONE);
                    ownTarget = -1;
                    ClientCombatController.INSTANCE.onSkyPhase(-1);
                }
            }
        }
    }

    // ---------------------------------------------------------------- tick and frame
    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        restoreHeads(); // safety: never let a borrowed look angle reach the game logic
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            LINKS.clear();
            PURSUING.clear();
            THROWN.clear();
            ownPhase = SkyGrabSystem.NONE;
            return;
        }
        if (mc.isPaused()) return;
        ticks++;
        if (ownPhase == SkyGrabSystem.WINDOW && ticks > windowUntil + 4) setOwnPhase(SkyGrabSystem.NONE);

        Iterator<Map.Entry<Integer, Link>> it = LINKS.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Integer, Link> e = it.next();
            Entity a = level.getEntity(e.getKey());
            Entity t = level.getEntity(e.getValue().targetId);
            if (!(a instanceof LivingEntity attacker) || !(t instanceof LivingEntity target) || !t.isAlive() || ticks - e.getValue().start > 90) {
                it.remove();
                continue;
            }
            Vec3 hand = bind(attacker, target, 1.0f);
            int tick = (int) (ticks - e.getValue().start);
            if (e.getValue().phase == SkyGrabSystem.HOLD && tick > SkyGrabSystem.CATCH_TICKS && hand != null) {
                Vec3 centre = attacker.position().add(0, 1.1, 0);
                Vec3 out = new Vec3(hand.x - attacker.getX(), 0, hand.z - attacker.getZ());
                out = out.lengthSqr() < 1e-4 ? Vec3.ZERO : out.normalize();
                Vec3 body = hand.add(out.scale(0.9)).add(0, -0.4, 0);
                Vec3 prev = e.getValue().lastBody == null ? body : e.getValue().lastBody;
                double k = Mth.clamp((tick - SkyGrabSystem.CATCH_TICKS) / 55.0, 0.0, 1.0);
                ExplosionFx.spinTick(level, centre, body, prev, k, tick);
                e.getValue().lastBody = body;
            }
        }
        PURSUING.entrySet().removeIf(e -> {
            Entity a = level.getEntity(e.getKey());
            if (a == null || ticks > e.getValue()) return true;
            ExplosionFx.pursuitTrail(level, a.position(), a.getDeltaMovement());
            return false;
        });
        THROWN.entrySet().removeIf(e -> {
            Entity t = level.getEntity(e.getKey());
            if (t == null || ticks > e.getValue() || (t.onGround() && ticks > e.getValue() - 20)) return true;
            ExplosionFx.thrownTrail(level, t.position().add(0, t.getBbHeight() * 0.5, 0));
            return false;
        });
    }

    /** Spinning players whose head look was neutralised for this frame: entity -> {xRot, xRotO, yHeadRot, yHeadRotO}. */
    private static final Map<LivingEntity, float[]> HEADS = new HashMap<>();

    /**
     * Before the entities are drawn: every held target exactly on its holder's hand for this frame, and the
     * holder's head straight, in line with the spinning body (Epic Fight turns the head toward where the player
     * looks: during the spin that would twist it round). The camera is already placed for this frame, so the
     * look angles are only borrowed while the entities are drawn, then put back.
     */
    @SubscribeEvent
    public static void onRenderStage(RenderLevelStageEvent event) {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            restoreHeads();
            return;
        }
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_SKY) return;
        restoreHeads();
        if (LINKS.isEmpty()) return;
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        float partial = event.getPartialTick();
        for (Map.Entry<Integer, Link> e : LINKS.entrySet()) {
            if (level.getEntity(e.getKey()) instanceof LivingEntity a && level.getEntity(e.getValue().targetId) instanceof LivingEntity t) {
                bind(a, t, partial);
                HEADS.put(a, new float[]{a.getXRot(), a.xRotO, a.yHeadRot, a.yHeadRotO});
                a.setXRot(0f);
                a.xRotO = 0f;
                a.yHeadRot = a.yBodyRot;
                a.yHeadRotO = a.yBodyRotO;
            }
        }
    }

    private static void restoreHeads() {
        if (HEADS.isEmpty()) return;
        for (Map.Entry<LivingEntity, float[]> e : HEADS.entrySet()) {
            LivingEntity a = e.getKey();
            float[] v = e.getValue();
            a.setXRot(v[0]);
            a.xRotO = v[1];
            a.yHeadRot = v[2];
            a.yHeadRotO = v[3];
        }
        HEADS.clear();
    }

    /** Puts the target's origin (= its grabbed ankle) on the attacker's right hand; returns the hand. */
    private static Vec3 bind(LivingEntity attacker, LivingEntity target, float partial) {
        Vec3 hand = handWorld(attacker, partial);
        if (hand == null) return null;
        target.setPos(hand.x, hand.y, hand.z);
        target.xo = hand.x;
        target.yo = hand.y;
        target.zo = hand.z;
        target.xOld = hand.x;
        target.yOld = hand.y;
        target.zOld = hand.z;
        target.setDeltaMovement(Vec3.ZERO);
        target.fallDistance = 0;
        // the target's animation (sky_grabbed) is authored in the attacker's model frame: the target takes the
        // attacker's MODEL yaw (as Epic Fight draws it), calibrated each frame against both model matrices
        LivingEntityPatch<?> ap = EpicFightCapabilities.getEntityPatch(attacker, LivingEntityPatch.class);
        LivingEntityPatch<?> tp = EpicFightCapabilities.getEntityPatch(target, LivingEntityPatch.class);
        float off = YAW_OFFSET.getOrDefault(target.getId(), 0f);
        float yaw = attacker.yBodyRot + off;
        setYaw(target, tp, yaw);
        Float aAng = modelAngle(ap, partial), tAng = modelAngle(tp, partial);
        if (aAng != null && tAng != null) {
            float err = Mth.wrapDegrees(aAng - tAng);
            if (Math.abs(err) > 0.2f) {
                off = Mth.wrapDegrees(off + err);
                YAW_OFFSET.put(target.getId(), off);
                setYaw(target, tp, attacker.yBodyRot + off);
            }
        }
        return hand;
    }

    private static final Map<Integer, Float> YAW_OFFSET = new HashMap<>();

    private static void setYaw(LivingEntity target, LivingEntityPatch<?> tp, float yaw) {
        target.setYRot(yaw);
        target.yRotO = yaw;
        target.yBodyRot = yaw;
        target.yBodyRotO = yaw;
        target.yHeadRot = yaw;
        target.yHeadRotO = yaw;
        if (tp != null) {
            try {
                tp.setYRot(yaw);
                tp.setYRotO(yaw);
            } catch (Throwable ignored) {
            }
        }
    }

    /** Horizontal angle (deg, atan2(z, x)) of the model's forward axis as Epic Fight draws it, or null. */
    private static Float modelAngle(LivingEntityPatch<?> patch, float partial) {
        if (patch == null) return null;
        try {
            OpenMatrix4f mm = patch.getModelMatrix(partial);
            Vec3 o = OpenMatrix4f.transform(mm, Vec3.ZERO);
            Vec3 f = OpenMatrix4f.transform(mm, new Vec3(0, 0, 1)).subtract(o);
            if (f.x * f.x + f.z * f.z < 1e-6) return null;
            return (float) (Mth.atan2(f.z, f.x) * Mth.RAD_TO_DEG);
        } catch (Throwable t) {
            return null;
        }
    }

    /** The attacker's animated right hand in the world (Epic Fight pose); falls back to the authored table. */
    public static Vec3 handWorld(LivingEntity attacker, float partial) {
        Vec3 base = new Vec3(Mth.lerp(partial, attacker.xo, attacker.getX()), Mth.lerp(partial, attacker.yo, attacker.getY()),
                Mth.lerp(partial, attacker.zo, attacker.getZ()));
        try {
            LivingEntityPatch<?> patch = EpicFightCapabilities.getEntityPatch(attacker, LivingEntityPatch.class);
            if (patch != null && patch.getAnimator() != null) {
                Armature armature = patch.getArmature();
                Joint joint = armature.searchJointByName("Tool_R");
                Pose pose = patch.getAnimator().getPose(partial);
                if (joint != null && pose != null) {
                    OpenMatrix4f jt = armature.getBoundTransformFor(pose, joint);
                    Vec3 inModel = OpenMatrix4f.transform(jt, Vec3.ZERO);
                    Vec3 local = OpenMatrix4f.transform(patch.getModelMatrix(partial), inModel);
                    if (local.lengthSqr() < 9.0) return base.add(local);
                }
            }
        } catch (Throwable t) {
            if (handFailures++ < 3) BGCombat.LOGGER.warn("Sky Grab: hand from Epic Fight failed, using the table", t);
        }
        Link l = LINKS.get(attacker.getId());
        int tick = l == null ? 0 : (int) (ticks - l.start);
        return SkyGrabSystem.handAt(attacker, tick).subtract(attacker.position()).add(base);
    }

    public static void clear() {
        LINKS.clear();
        PURSUING.clear();
        THROWN.clear();
        ownPhase = SkyGrabSystem.NONE;
        ownTarget = -1;
    }
}
