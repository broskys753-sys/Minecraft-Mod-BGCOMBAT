package dev.bgcombat.client;

import dev.bgcombat.BGCombat;
import dev.bgcombat.client.animation.AnimationSystem;
import dev.bgcombat.client.fx.ExplosionFx;
import dev.bgcombat.combat.CombatAction;
import dev.bgcombat.combat.SlamSystem;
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
 * Explosive Slam on every client: the effects of each step (driven by the server's step messages), the local
 * player's own step, and the neck-hand link: every frame the held target's origin (its neck, see the slam_v_*
 * clips) is put on the holder's animated right hand, read from Epic Fight; the target takes the holder's model
 * yaw (its clips are authored in the holder's model frame).
 */
@Mod.EventBusSubscriber(modid = BGCombat.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class ClientSlam {
    private static final class Run {
        final int step;
        final long start;
        final int targetId;
        Vec3 lastBody;

        Run(int step, long start, int targetId) {
            this.step = step;
            this.start = start;
            this.targetId = targetId;
        }
    }

    private static final Map<Integer, Run> RUNS = new HashMap<>();
    private static final Map<Integer, Long> BOUNCING = new HashMap<>();
    private static final Map<Integer, Float> YAW_OFFSET = new HashMap<>();
    /** Spinning holders whose head look was neutralised for this frame: entity -> {xRot, xRotO, yHeadRot, yHeadRotO}. */
    private static final Map<LivingEntity, float[]> HEADS = new HashMap<>();
    private static long ticks;
    private static int handFailures;

    public static int ownStep = SlamSystem.NONE;

    private ClientSlam() {}

    public static void setOwnStep(int step) {
        ownStep = step;
    }

    public static void onMessage(NetworkManager.SlamMsg m) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;
        Entity attacker = level.getEntity(m.attackerId());
        Entity target = m.targetId() >= 0 ? level.getEntity(m.targetId()) : null;
        boolean own = attacker != null && attacker == mc.player;
        int step = m.step();
        if (step < 0) {
            RUNS.remove(m.attackerId());
            if (own) {
                setOwnStep(SlamSystem.NONE);
                ClientCombatController.INSTANCE.onSlamStep(-1);
            }
            return;
        }
        if (step == SlamSystem.NONE) {
            // slammed: let go, the big explosion where the body hit the ground
            RUNS.remove(m.attackerId());
            if (attacker instanceof LivingEntity a) {
                Vec3 at = target != null ? target.position() : SlamSystem.handAt(a.position(), a.yBodyRot, SlamSystem.SLAM, SlamSystem.SLAM_IMPACT);
                ExplosionFx.slamImpact(level, at, Vec3.directionFromRotation(0, a.getYRot()));
            }
            if (target != null) BOUNCING.put(target.getId(), ticks + 34);
            if (target instanceof Player tp) AnimationSystem.playAction(tp, CombatAction.BLAST_FLYING);
            if (own) setOwnStep(SlamSystem.NONE);
            return;
        }
        RUNS.put(m.attackerId(), new Run(step, ticks, m.targetId()));
        if (own) {
            setOwnStep(step);
            ClientCombatController.INSTANCE.onSlamStep(step);
        }
        if (target instanceof Player tp) AnimationSystem.playAction(tp, SlamSystem.victimOf(step));
        if (step == SlamSystem.TACKLE && target != null) {
            ExplosionFx.grabCatch(level, target.position().add(0, target.getBbHeight() * 0.8, 0));
        }
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        restoreHeads();
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            clear();
            return;
        }
        if (mc.isPaused()) return;
        ticks++;
        Iterator<Map.Entry<Integer, Run>> it = RUNS.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Integer, Run> e = it.next();
            Run run = e.getValue();
            int t = (int) (ticks - run.start);
            Entity te = run.targetId >= 0 ? level.getEntity(run.targetId) : null;
            if (!(level.getEntity(e.getKey()) instanceof LivingEntity a) || !(te instanceof LivingEntity target) || t > 60) {
                it.remove();
                continue;
            }
            Vec3 hand = bind(a, target, run, 1.0f);
            if (hand == null) hand = target.position();
            Vec3 dir = Vec3.directionFromRotation(0, a.getYRot());
            switch (run.step) {
                case SlamSystem.TACKLE -> {
                    if (t == SlamSystem.TACKLE_IMPACT) ExplosionFx.tackleImpact(level, hand, dir);
                }
                case SlamSystem.DRAG -> ExplosionFx.dragTick(level, hand, dir, t);
                case SlamSystem.LIFT -> ExplosionFx.liftTick(level, a.position(), hand, Mth.clamp(t / (double) SlamSystem.LIFT_TICKS, 0, 1), t);
                case SlamSystem.SPIN -> {
                    Vec3 centre = a.position().add(0, 1.3, 0);
                    Vec3 out = new Vec3(hand.x - a.getX(), 0, hand.z - a.getZ());
                    out = out.lengthSqr() < 1e-4 ? Vec3.ZERO : out.normalize();
                    Vec3 body = hand.add(out.scale(0.9)).add(0, -0.3, 0);
                    Vec3 prev = run.lastBody == null ? body : run.lastBody;
                    // light trails only: the spinning body must stay visible
                    ExplosionFx.spinTick(level, centre, body, prev, 0.3, t);
                    if (t % 3 == 0) ExplosionFx.liftTick(level, a.position(), body, 0.4, t);
                    run.lastBody = body;
                }
                default -> {
                }
            }
        }
        BOUNCING.entrySet().removeIf(e -> {
            Entity t = level.getEntity(e.getKey());
            if (t == null || ticks > e.getValue() || (t.onGround() && ticks > e.getValue() - 26)) return true;
            ExplosionFx.thrownTrail(level, t.position().add(0, t.getBbHeight() * 0.5, 0));
            return false;
        });
    }

    /** Before the entities are drawn: every held target's neck on its holder's hand; a spinning holder's head straight. */
    @SubscribeEvent
    public static void onRenderStage(RenderLevelStageEvent event) {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            restoreHeads();
            return;
        }
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_SKY) return;
        restoreHeads();
        if (RUNS.isEmpty()) return;
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        float partial = event.getPartialTick();
        for (Map.Entry<Integer, Run> e : RUNS.entrySet()) {
            Run run = e.getValue();
            if (!(level.getEntity(e.getKey()) instanceof LivingEntity a) || !(level.getEntity(run.targetId) instanceof LivingEntity t)) continue;
            bind(a, t, run, partial);
            if (run.step == SlamSystem.SPIN || run.step == SlamSystem.LIFT) {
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

    /** Puts the target's origin (= its neck) on the holder's right hand; returns the hand. */
    private static Vec3 bind(LivingEntity a, LivingEntity target, Run run, float partial) {
        int t = (int) (ticks - run.start);
        if (run.step == SlamSystem.SLAM && t > SlamSystem.SLAM_IMPACT) return null;
        Vec3 hand = handWorld(a, run, partial);
        target.setPos(hand.x, hand.y, hand.z);
        target.xo = hand.x;
        target.yo = hand.y;
        target.zo = hand.z;
        target.xOld = hand.x;
        target.yOld = hand.y;
        target.zOld = hand.z;
        target.setDeltaMovement(Vec3.ZERO);
        target.fallDistance = 0;
        LivingEntityPatch<?> ap = EpicFightCapabilities.getEntityPatch(a, LivingEntityPatch.class);
        LivingEntityPatch<?> tp = EpicFightCapabilities.getEntityPatch(target, LivingEntityPatch.class);
        float off = YAW_OFFSET.getOrDefault(target.getId(), 0f);
        setYaw(target, tp, a.yBodyRot + off);
        Float aAng = modelAngle(ap, partial), tAng = modelAngle(tp, partial);
        if (aAng != null && tAng != null) {
            float err = Mth.wrapDegrees(aAng - tAng);
            if (Math.abs(err) > 0.2f) {
                off = Mth.wrapDegrees(off + err);
                YAW_OFFSET.put(target.getId(), off);
                setYaw(target, tp, a.yBodyRot + off);
            }
        }
        return hand;
    }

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

    /** The holder's animated right hand in the world (Epic Fight pose); falls back to the authored table. */
    private static Vec3 handWorld(LivingEntity a, Run run, float partial) {
        Vec3 base = new Vec3(Mth.lerp(partial, a.xo, a.getX()), Mth.lerp(partial, a.yo, a.getY()), Mth.lerp(partial, a.zo, a.getZ()));
        try {
            LivingEntityPatch<?> patch = EpicFightCapabilities.getEntityPatch(a, LivingEntityPatch.class);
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
            if (handFailures++ < 3) BGCombat.LOGGER.warn("Explosive Slam: hand from Epic Fight failed, using the table", t);
        }
        int t = (int) (ticks - run.start);
        return SlamSystem.handAt(a.position(), a.yBodyRot, run.step, t).subtract(a.position()).add(base);
    }

    public static void clear() {
        RUNS.clear();
        BOUNCING.clear();
        YAW_OFFSET.clear();
        ownStep = SlamSystem.NONE;
    }
}
