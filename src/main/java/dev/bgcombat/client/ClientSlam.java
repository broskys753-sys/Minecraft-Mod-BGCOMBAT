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
import yesman.epicfight.world.capabilities.EpicFightCapabilities;
import yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * Explosive Slam on every client: the effects of each step (driven by the server's step messages), the local
 * player's own step, and the held target placed every frame at SlamSystem.offset in front of its holder.
 */
@Mod.EventBusSubscriber(modid = BGCombat.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class ClientSlam {
    private static final class Run {
        int step;
        long start;
        int targetId;
        Vec3 last;

        Run(int step, long start, int targetId) {
            this.step = step;
            this.start = start;
            this.targetId = targetId;
        }
    }

    /** attacker id -> its current step. */
    private static final Map<Integer, Run> RUNS = new HashMap<>();
    /** Slammed targets bouncing: trail until (client tick). */
    private static final Map<Integer, Long> BOUNCING = new HashMap<>();
    private static long ticks;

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
            // slammed: let go, the big explosion
            RUNS.remove(m.attackerId());
            if (attacker instanceof LivingEntity a) {
                Vec3 at = SlamSystem.toWorld(a.position(), a.yBodyRot, new Vec3(0, 0, 1.0));
                ExplosionFx.slamImpact(level, at, Vec3.directionFromRotation(0, a.getYRot()));
            }
            if (target != null) BOUNCING.put(target.getId(), ticks + 30);
            if (target instanceof Player tp) AnimationSystem.playAction(tp, CombatAction.BLAST_FLYING);
            if (own) setOwnStep(SlamSystem.NONE);
            return;
        }
        RUNS.put(m.attackerId(), new Run(step, ticks, m.targetId()));
        if (own) {
            setOwnStep(step);
            ClientCombatController.INSTANCE.onSlamStep(step);
        }
        if (attacker instanceof LivingEntity a) {
            Vec3 dir = Vec3.directionFromRotation(0, a.getYRot());
            switch (step) {
                case SlamSystem.RUSH -> ExplosionFx.slamRush(level, a.position(), dir);
                case SlamSystem.TACKLE -> {
                    if (target != null) ExplosionFx.grabCatch(level, target.position().add(0, target.getBbHeight() * 0.6, 0));
                    if (target instanceof Player tp) AnimationSystem.playAction(tp, CombatAction.STUN_GUT);
                }
                default -> {
                }
            }
        }
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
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
            if (!(level.getEntity(e.getKey()) instanceof LivingEntity a) || t > 60) {
                it.remove();
                continue;
            }
            Entity target = run.targetId >= 0 ? level.getEntity(run.targetId) : null;
            Vec3 dir = Vec3.directionFromRotation(0, a.getYRot());
            switch (run.step) {
                case SlamSystem.RUSH -> {
                    Vec3 p = a.position();
                    if (t > 0 && t <= 14) ExplosionFx.propulsionTrail(level, run.last == null ? p : run.last, p, t);
                    run.last = p;
                }
                case SlamSystem.TACKLE -> {
                    if (t == SlamSystem.TACKLE_IMPACT && target != null) {
                        ExplosionFx.tackleImpact(level, target.position(), dir);
                        if (target instanceof Player tp) AnimationSystem.playAction(tp, CombatAction.SLAM_HELD);
                    }
                }
                case SlamSystem.DRAG -> {
                    if (target != null) ExplosionFx.dragTick(level, target.position(), dir, t);
                }
                case SlamSystem.LIFT -> {
                    if (target != null) ExplosionFx.liftTick(level, a.position(), target.position().add(0, 0.3, 0),
                            Mth.clamp(t / (double) SlamSystem.LIFT_TICKS, 0, 1), t);
                }
                case SlamSystem.SLAM -> {
                    if (t <= 3 && target != null) ExplosionFx.liftTick(level, a.position(), target.position(), 1.0, t);
                }
                default -> {
                }
            }
        }
        BOUNCING.entrySet().removeIf(e -> {
            Entity t = level.getEntity(e.getKey());
            if (t == null || ticks > e.getValue() || (t.onGround() && ticks > e.getValue() - 24)) return true;
            ExplosionFx.thrownTrail(level, t.position().add(0, t.getBbHeight() * 0.5, 0));
            return false;
        });
    }

    /** Before the entities are drawn: every held target at its place in front of its holder for this frame. */
    @SubscribeEvent
    public static void onRenderStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_SKY || RUNS.isEmpty()) return;
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        float partial = event.getPartialTick();
        for (Map.Entry<Integer, Run> e : RUNS.entrySet()) {
            Run run = e.getValue();
            if (run.step < SlamSystem.TACKLE || run.targetId < 0) continue;
            if (!(level.getEntity(e.getKey()) instanceof LivingEntity a) || !(level.getEntity(run.targetId) instanceof LivingEntity t)) continue;
            float tt = (ticks - run.start) + partial;
            if (run.step == SlamSystem.SLAM && tt > SlamSystem.SLAM_IMPACT) continue;
            bind(a, t, run.step, tt, partial);
        }
    }

    private static void bind(LivingEntity a, LivingEntity t, int step, float tt, float partial) {
        Vec3 base = new Vec3(Mth.lerp(partial, a.xo, a.getX()), Mth.lerp(partial, a.yo, a.getY()), Mth.lerp(partial, a.zo, a.getZ()));
        float bodyYaw = Mth.rotLerp(partial, a.yBodyRotO, a.yBodyRot);
        Vec3 p = SlamSystem.toWorld(base, bodyYaw, SlamSystem.offset(step, tt));
        t.setPos(p.x, p.y, p.z);
        t.xo = p.x;
        t.yo = p.y;
        t.zo = p.z;
        t.xOld = p.x;
        t.yOld = p.y;
        t.zOld = p.z;
        t.setDeltaMovement(Vec3.ZERO);
        t.fallDistance = 0;
        float yaw = SlamSystem.targetYaw(bodyYaw);
        t.setYRot(yaw);
        t.yRotO = yaw;
        t.yBodyRot = yaw;
        t.yBodyRotO = yaw;
        t.yHeadRot = yaw;
        t.yHeadRotO = yaw;
        LivingEntityPatch<?> tp = EpicFightCapabilities.getEntityPatch(t, LivingEntityPatch.class);
        if (tp != null) {
            try {
                tp.setYRot(yaw);
                tp.setYRotO(yaw);
            } catch (Throwable ignored) {
            }
        }
    }

    public static void clear() {
        RUNS.clear();
        BOUNCING.clear();
        ownStep = SlamSystem.NONE;
    }
}