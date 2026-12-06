package dev.bgcombat.client;

import dev.bgcombat.BGCombat;
import dev.bgcombat.client.animation.AnimationSystem;
import dev.bgcombat.client.fx.EffectsManager;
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
import yesman.epicfight.api.utils.math.OpenMatrix4f;
import yesman.epicfight.world.capabilities.EpicFightCapabilities;
import yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * Explosive Rampage on every client: the small explosions of every blow, the wind and rocks of the giant swing, the
 * local player's own state, and the target put every frame at SlamSystem.ORIGIN in front of its holder, with the
 * holder's model yaw (its rg_victim clip is authored in the holder's model frame).
 */
@Mod.EventBusSubscriber(modid = BGCombat.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class ClientSlam {
    private static final class Run {
        final long start;
        final int targetId;
        Vec3 lastBody;

        Run(long start, int targetId) {
            this.start = start;
            this.targetId = targetId;
        }
    }

    private static final Map<Integer, Run> RUNS = new HashMap<>();
    private static final Map<Integer, Float> YAW_OFFSET = new HashMap<>();
    private static long ticks;

    public static int ownStep = SlamSystem.NONE;
    /** When the local player pressed the key (its own clip started then, before the server's answer). */
    private static long ownPressTick = -100000L;

    public static void markPress() {
        ownPressTick = ticks;
    }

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
            // smashed into the ground: let go (on the crater, the server's position follows), the explosion
            RUNS.remove(m.attackerId());
            if (attacker instanceof LivingEntity a && target instanceof LivingEntity t) bind(a, t, SlamSystem.T_SLAM, 1.0f);
            if (attacker instanceof LivingEntity a) {
                Vec3 at = target != null ? target.position() : SlamSystem.originAt(a.position(), a.yBodyRot, SlamSystem.T_SLAM);
                ExplosionFx.rampageSlam(level, at, Vec3.directionFromRotation(0, a.getYRot()));
            }
            if (target instanceof Player tp) AnimationSystem.playAction(tp, CombatAction.BLAST_FLYING);
            return;
        }
        long start = own && ticks - ownPressTick <= 20 ? ownPressTick : ticks;
        RUNS.put(m.attackerId(), new Run(start, m.targetId()));
        if (own) {
            setOwnStep(step);
            ClientCombatController.INSTANCE.onSlamStep(step);
        }
        if (target instanceof Player tp) AnimationSystem.playAction(tp, CombatAction.RG_VICTIM);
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
            Entity te = run.targetId >= 0 ? level.getEntity(run.targetId) : null;
            if (!(level.getEntity(e.getKey()) instanceof LivingEntity a) || !(te instanceof LivingEntity target) || t > SlamSystem.T_SLAM + 4) {
                it.remove();
                continue;
            }
            if (t <= SlamSystem.T_SLAM) bind(a, target, t, 1.0f);
            fx(level, a, target, run, t);
        }
    }

    /** The small explosions of every blow, the wind and rocks of the giant swing. */
    private static void fx(ClientLevel level, LivingEntity a, LivingEntity target, Run run, int t) {
        Vec3 dir = Vec3.directionFromRotation(0, a.yBodyRot);
        Vec3 gut = a.position().add(dir.scale(0.85)).add(0, 0.95, 0);
        if (t == SlamSystem.T_PUNCH) {
            ExplosionFx.dashPunch(level, gut, dir);
            EffectsManager.shake(gut, 0.6f, 6);
        } else if (t == SlamSystem.T_KNEE1 || t == SlamSystem.T_KNEE2) {
            ExplosionFx.small(level, gut.add(0, -0.15, 0), dir);
            ExplosionFx.dashPunch(level, gut.add(0, -0.15, 0), dir);
            EffectsManager.shake(gut, 0.5f, 5);
        } else if (SlamSystem.isBarrage(t)) {
            int i = (t - SlamSystem.T_BARRAGE0) / 2;
            Vec3 right = new Vec3(-dir.z, 0, dir.x);
            Vec3 p = gut.add(right.scale(i % 2 == 0 ? -0.18 : 0.18)).add(0, 0.05 * (i % 3), 0);
            ExplosionFx.small(level, p, dir);
        } else if (t == SlamSystem.T_UPPER) {
            ExplosionFx.dashPunch(level, gut.add(0, 0.5, 0), new Vec3(dir.x * 0.3, 1, dir.z * 0.3).normalize());
            ExplosionFx.small(level, gut.add(0, 0.6, 0), new Vec3(0, 1, 0));
            EffectsManager.shake(gut, 0.8f, 8);
        } else if (t == SlamSystem.T_CATCH) {
            ExplosionFx.grabCatch(level, target.position().add(0, 0.6, 0));
        }
        if (t > SlamSystem.T_CATCH && t <= SlamSystem.T_SPIN_END + 2) {
            Vec3 body = target.position().add(0, 0.5, 0);
            Vec3 prev = run.lastBody == null ? body : run.lastBody;
            ExplosionFx.spinTick(level, a.position().add(0, 1.2, 0), body, prev, 0.3, t);
            if (t % 3 == 0) ExplosionFx.rockRing(level, a.position(), 2.2 + 0.4 * level.random.nextDouble(), 3, 0.12f, 0.22f, 0);
            run.lastBody = body;
        }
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
            if (!(level.getEntity(e.getKey()) instanceof LivingEntity a) || !(level.getEntity(run.targetId) instanceof LivingEntity t)) continue;
            float tt = Math.min(SlamSystem.T_SLAM, (ticks - run.start) + partial);
            bind(a, t, tt, partial);
        }
    }

    private static void bind(LivingEntity a, LivingEntity target, float tt, float partial) {
        Vec3 base = new Vec3(Mth.lerp(partial, a.xo, a.getX()), Mth.lerp(partial, a.yo, a.getY()), Mth.lerp(partial, a.zo, a.getZ()));
        float bodyYaw = Mth.rotLerp(partial, a.yBodyRotO, a.yBodyRot);
        Vec3 p = SlamSystem.originAt(base, bodyYaw, tt);
        target.setPos(p.x, p.y, p.z);
        target.xo = p.x;
        target.yo = p.y;
        target.zo = p.z;
        target.xOld = p.x;
        target.yOld = p.y;
        target.zOld = p.z;
        target.setDeltaMovement(Vec3.ZERO);
        target.fallDistance = 0;
        LivingEntityPatch<?> ap = EpicFightCapabilities.getEntityPatch(a, LivingEntityPatch.class);
        LivingEntityPatch<?> tp = EpicFightCapabilities.getEntityPatch(target, LivingEntityPatch.class);
        float off = YAW_OFFSET.getOrDefault(target.getId(), 0f);
        setYaw(target, tp, bodyYaw + off);
        Float aAng = modelAngle(ap, partial), tAng = modelAngle(tp, partial);
        if (aAng != null && tAng != null) {
            float err = Mth.wrapDegrees(aAng - tAng);
            if (Math.abs(err) > 0.2f) {
                off = Mth.wrapDegrees(off + err);
                YAW_OFFSET.put(target.getId(), off);
                setYaw(target, tp, bodyYaw + off);
            }
        }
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

    public static void clear() {
        RUNS.clear();
        YAW_OFFSET.clear();
        ownStep = SlamSystem.NONE;
    }
}
