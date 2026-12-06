package dev.bgcombat.client;

import dev.bgcombat.BGCombat;
import dev.bgcombat.client.animation.AnimationSystem;
import dev.bgcombat.client.fx.ExplosionFx;
import dev.bgcombat.combat.CombatAction;
import dev.bgcombat.combat.PursuitGrabSystem;
import dev.bgcombat.config.CombatConfig;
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
 * Explosive Pursuit & Grab on every client: the effects of each step (driven by the server's step messages, so
 * every player sees the same sequence), the local player's own step (its movement), and the hand-foot link.
 * <p>
 * While a player holds a target, the target is drawn with its grabbed foot exactly on the player's animated
 * right hand: every frame the hand is read from Epic Fight (the player's current pose, joint Tool_R, model
 * matrix) and the target is put there (its pg_grabbed clip keeps its right ankle on its own origin, and is
 * authored in the holder's model frame: the target takes the holder's model yaw).
 */
@Mod.EventBusSubscriber(modid = BGCombat.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class ClientPursuitGrab {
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

    private static final class Run {
        final int step;
        final long start;
        Vec3 last;

        Run(int step, long start) {
            this.step = step;
            this.start = start;
        }
    }

    private static final Map<Integer, Link> LINKS = new HashMap<>();
    /** Every attacker's current step (for its effects). */
    private static final Map<Integer, Run> RUNS = new HashMap<>();
    /** Blasted targets hanging in the air (entity id -> client tick it may end). */
    private static final Map<Integer, Long> SUSPENDED = new HashMap<>();
    /** Thrown targets: trail (entity id -> client tick it ends). */
    private static final Map<Integer, Long> THROWN = new HashMap<>();
    private static long ticks;
    private static int handFailures;

    public static int ownStep = PursuitGrabSystem.NONE;
    public static int ownTarget = -1;
    public static long ownStepTick;
    public static long windowUntil;

    private ClientPursuitGrab() {}

    public static long now() {
        return ticks;
    }

    /** 1 = the window just opened, 0 = closed. */
    public static float windowLeft() {
        if (!windowOpen()) return 0f;
        return Math.min(1f, (windowUntil - ticks) / (float) Math.max(1, CombatConfig.get().pgWindowTicks));
    }

    public static boolean windowOpen() {
        return ownStep == PursuitGrabSystem.WINDOW && ticks <= windowUntil;
    }

    public static void setOwnStep(int step) {
        ownStep = step;
        ownStepTick = ticks;
    }

    // ---------------------------------------------------------------- server messages
    public static void onMessage(NetworkManager.PgMsg m) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;
        Entity attacker = level.getEntity(m.attackerId());
        Entity target = m.targetId() >= 0 ? level.getEntity(m.targetId()) : null;
        boolean own = attacker != null && attacker == mc.player;
        CombatConfig cfg = CombatConfig.get();
        int step = m.step();
        if (step < 0) {
            // over (miss, timeout, interrupted)
            LINKS.remove(m.attackerId());
            RUNS.remove(m.attackerId());
            if (own) {
                setOwnStep(PursuitGrabSystem.NONE);
                ownTarget = -1;
                ClientCombatController.INSTANCE.onPgStep(-1);
            }
            return;
        }
        if (step == PursuitGrabSystem.NONE) {
            // thrown: let go, effects, trail behind the body
            LINKS.remove(m.attackerId());
            RUNS.remove(m.attackerId());
            if (attacker instanceof LivingEntity a && target != null) {
                Vec3 dir = a.getLookAngle();
                ExplosionFx.grabThrow(level, target.position(), new Vec3(dir.x, 0, dir.z).normalize());
                THROWN.put(target.getId(), ticks + 26);
            }
            if (target instanceof Player tp) AnimationSystem.playAction(tp, CombatAction.PG_THROWN);
            if (own) {
                setOwnStep(PursuitGrabSystem.NONE);
                ownTarget = -1;
            }
            return;
        }
        if (step == PursuitGrabSystem.WINDOW) {
            // the big explosion caught somebody: it hangs in the air, the second press is possible
            if (target != null) {
                SUSPENDED.put(target.getId(), ticks + cfg.pgWindowTicks + 6);
                dev.bgcombat.client.fx.EffectsManager.dazed(target, cfg.pgWindowTicks); // dizzy, sparks over the head
            }
            if (own) {
                setOwnStep(PursuitGrabSystem.WINDOW);
                ownTarget = m.targetId();
                windowUntil = ticks + cfg.pgWindowTicks;
            }
            return;
        }
        RUNS.put(m.attackerId(), new Run(step, ticks));
        if (own) {
            setOwnStep(step);
            if (m.targetId() >= 0) ownTarget = m.targetId();
            ClientCombatController.INSTANCE.onPgStep(step);
        }
        if (attacker instanceof LivingEntity a) {
            Vec3 dir = Vec3.directionFromRotation(0, a.getYRot());
            switch (step) {
                case PursuitGrabSystem.PROPEL -> ExplosionFx.propulsion(level, a.position(), dir, 1.0f);
                case PursuitGrabSystem.PURSUIT -> {
                    Vec3 to = target != null ? new Vec3(target.getX() - a.getX(), 0, target.getZ() - a.getZ()) : dir;
                    ExplosionFx.propulsion(level, a.position(), to.lengthSqr() < 1e-4 ? dir : to.normalize(), 0.7f);
                }
                case PursuitGrabSystem.HOLD -> {
                    SUSPENDED.remove(m.targetId());
                    LINKS.put(m.attackerId(), new Link(m.targetId(), ticks, PursuitGrabSystem.HOLD));
                    if (target instanceof Player tp) AnimationSystem.playAction(tp, CombatAction.PG_GRABBED);
                    if (target != null) ExplosionFx.grabCatch(level, target.position());
                }
                case PursuitGrabSystem.THROW -> {
                    Link l = LINKS.get(m.attackerId());
                    if (l != null) {
                        l.phase = PursuitGrabSystem.THROW;
                        l.start = ticks - PursuitGrabSystem.HOLD_TICKS; // the hand table continues past the spin
                    }
                }
                default -> {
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
            clear();
            return;
        }
        if (mc.isPaused()) return;
        ticks++;
        if (ownStep == PursuitGrabSystem.WINDOW && ticks > windowUntil + 4) setOwnStep(PursuitGrabSystem.NONE);

        Iterator<Map.Entry<Integer, Run>> runs = RUNS.entrySet().iterator();
        while (runs.hasNext()) {
            Map.Entry<Integer, Run> e = runs.next();
            Run run = e.getValue();
            int t = (int) (ticks - run.start);
            if (!(level.getEntity(e.getKey()) instanceof LivingEntity a) || t > 90) {
                runs.remove();
                continue;
            }
            Vec3 dir = Vec3.directionFromRotation(0, a.getYRot());
            switch (run.step) {
                case PursuitGrabSystem.POSE -> ExplosionFx.pgPose(level, ClientFxJoints.joint(a, "Tool_R"), ClientFxJoints.joint(a, "Tool_L"),
                        a.position().add(dir.scale(-0.5)).add(0, 1.1, 0), Mth.clamp(t / (double) PursuitGrabSystem.POSE_TICKS, 0, 1), t);
                case PursuitGrabSystem.PROPEL, PursuitGrabSystem.PURSUIT -> {
                    Vec3 p = a.position();
                    if (t > 0) ExplosionFx.propulsionTrail(level, run.last == null ? p : run.last, p, t);
                    run.last = p;
                }
                case PursuitGrabSystem.BLAST -> {
                    if (t == PursuitGrabSystem.BLAST_IMPACT) {
                        Vec3 r = ClientFxJoints.joint(a, "Tool_R"), l = ClientFxJoints.joint(a, "Tool_L");
                        Vec3 hands = r != null && l != null ? r.add(l).scale(0.5) : a.position().add(0, 1.2, 0).add(dir.scale(0.8));
                        ExplosionFx.pgBlast(level, hands, dir, a.position());
                    }
                }
                default -> {
                }
            }
        }
        SUSPENDED.entrySet().removeIf(e -> {
            Entity t = level.getEntity(e.getKey());
            if (t == null || ticks > e.getValue() || t.onGround()) return true;
            ExplosionFx.suspended(level, t.position().add(0, t.getBbHeight() * 0.5, 0), (int) ticks);
            return false;
        });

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
            if (e.getValue().phase == PursuitGrabSystem.HOLD && tick > PursuitGrabSystem.CATCH_TICKS && hand != null) {
                Vec3 centre = attacker.position().add(0, 1.1, 0);
                Vec3 out = new Vec3(hand.x - attacker.getX(), 0, hand.z - attacker.getZ());
                out = out.lengthSqr() < 1e-4 ? Vec3.ZERO : out.normalize();
                Vec3 body = hand.add(out.scale(0.9)).add(0, -0.2, 0);
                Vec3 prev = e.getValue().lastBody == null ? body : e.getValue().lastBody;
                double k = Mth.clamp((tick - PursuitGrabSystem.CATCH_TICKS) / 55.0, 0.0, 1.0);
                ExplosionFx.spinTick(level, centre, body, prev, k, tick);
                if (tick % 2 == 0) ExplosionFx.propulsionTrail(level, attacker.position().subtract(attacker.getDeltaMovement()), attacker.position(), tick);
                e.getValue().lastBody = body;
            }
        }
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
        return PursuitGrabSystem.handAt(attacker, tick).subtract(attacker.position()).add(base);
    }

    public static void clear() {
        LINKS.clear();
        RUNS.clear();
        SUSPENDED.clear();
        THROWN.clear();
        YAW_OFFSET.clear();
        ownStep = PursuitGrabSystem.NONE;
        ownTarget = -1;
    }
}
