package dev.bgcombat.client;

import dev.bgcombat.BGCombat;
import dev.bgcombat.client.fx.ExplosionFx;
import dev.bgcombat.combat.FireComboSystem;
import dev.bgcombat.config.CombatConfig;
import dev.bgcombat.network.NetworkManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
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
 * Fire Explosion Combo on every client: the effects of each step, driven by the server's step messages (so every
 * player sees the same sequence), and the local player's own step (for its movement).
 */
@Mod.EventBusSubscriber(modid = BGCombat.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class ClientFireCombo {
    private static final class Run {
        int step;
        long start;
        int target;
        Vec3 last;

        Run(int step, long start, int target) {
            this.step = step;
            this.start = start;
            this.target = target;
        }
    }

    /** Attackers in a combo (entity id -> current step). */
    private static final Map<Integer, Run> RUNS = new HashMap<>();
    private static long ticks;
    private static int jointFailures;

    public static int ownStep = FireComboSystem.NONE;
    public static int ownTarget = -1;

    private ClientFireCombo() {}

    public static void setOwnStep(int step, int target) {
        ownStep = step;
        if (target >= 0 || step == FireComboSystem.NONE) ownTarget = target;
    }

    public static void onMessage(NetworkManager.FireMsg m) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;
        Entity attacker = level.getEntity(m.attackerId());
        boolean own = attacker != null && attacker == mc.player;
        if (m.step() < 0) {
            RUNS.remove(m.attackerId());
            if (own) {
                setOwnStep(FireComboSystem.NONE, -1);
                ClientCombatController.INSTANCE.onFireStep(-1);
            }
            return;
        }
        RUNS.put(m.attackerId(), new Run(m.step(), ticks, m.targetId()));
        if (own) {
            setOwnStep(m.step(), m.targetId());
            ClientCombatController.INSTANCE.onFireStep(m.step());
        }
        if (attacker instanceof LivingEntity a) {
            Vec3 dir = Vec3.directionFromRotation(0, a.getYRot());
            switch (m.step()) {
                case FireComboSystem.DASH -> ExplosionFx.fireDashStart(level, a.position(), dir);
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
        CombatConfig cfg = CombatConfig.get();
        Iterator<Map.Entry<Integer, Run>> it = RUNS.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Integer, Run> e = it.next();
            Run run = e.getValue();
            int t = (int) (ticks - run.start);
            if (!(level.getEntity(e.getKey()) instanceof LivingEntity a) || t > 80) {
                it.remove();
                continue;
            }
            Vec3 dir = Vec3.directionFromRotation(0, a.getYRot());
            switch (run.step) {
                case FireComboSystem.CHARGE -> ExplosionFx.fireHands(level, joint(a, "Tool_R", 1f), joint(a, "Tool_L", 1f), a.position(),
                        Mth.clamp(t / (double) FireComboSystem.CHARGE_TICKS, 0, 1), t);
                case FireComboSystem.BURST -> {
                    if (t < FireComboSystem.BURST_IMPACT) {
                        ExplosionFx.fireHands(level, joint(a, "Tool_R", 1f), joint(a, "Tool_L", 1f), a.position(), 1.0, t);
                    } else if (t == FireComboSystem.BURST_IMPACT) {
                        ExplosionFx.fireBurst(level, a.position(), dir);
                    }
                }
                case FireComboSystem.DASH -> {
                    Vec3 p = a.position();
                    ExplosionFx.fireDashTrail(level, run.last == null ? p : run.last, p, t);
                    run.last = p;
                }
                case FireComboSystem.FINAL_CHARGE -> ExplosionFx.fireFinalCharge(level, a.position(),
                        Mth.clamp(t / (double) FireComboSystem.FINAL_CHARGE_TICKS, 0, 1), t);
                case FireComboSystem.FINAL -> {
                    if (t == FireComboSystem.FINAL_IMPACT) ExplosionFx.fireFinal(level, a.position(), cfg.fireFinalRadius);
                }
                default -> {
                }
            }
        }
    }

    /** A joint of an entity in the world, read from Epic Fight's current pose (null if it cannot be read). */
    public static Vec3 joint(LivingEntity e, String name, float partial) {
        try {
            LivingEntityPatch<?> patch = EpicFightCapabilities.getEntityPatch(e, LivingEntityPatch.class);
            if (patch == null || patch.getAnimator() == null) return null;
            Armature armature = patch.getArmature();
            Joint joint = armature.searchJointByName(name);
            Pose pose = patch.getAnimator().getPose(partial);
            if (joint == null || pose == null) return null;
            OpenMatrix4f jt = armature.getBoundTransformFor(pose, joint);
            Vec3 local = OpenMatrix4f.transform(patch.getModelMatrix(partial), OpenMatrix4f.transform(jt, Vec3.ZERO));
            if (local.lengthSqr() > 9.0) return null;
            Vec3 base = new Vec3(Mth.lerp(partial, e.xo, e.getX()), Mth.lerp(partial, e.yo, e.getY()), Mth.lerp(partial, e.zo, e.getZ()));
            return base.add(local);
        } catch (Throwable t) {
            if (jointFailures++ < 3) BGCombat.LOGGER.warn("Fire combo: joint from Epic Fight failed", t);
            return null;
        }
    }

    public static void clear() {
        RUNS.clear();
        ownStep = FireComboSystem.NONE;
        ownTarget = -1;
    }
}
