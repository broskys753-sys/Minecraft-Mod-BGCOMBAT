package dev.bgcombat.client;

import dev.bgcombat.BGCombat;
import dev.bgcombat.client.animation.AnimationSystem;
import dev.bgcombat.client.fx.ExplosionFx;
import dev.bgcombat.combat.CombatAction;
import dev.bgcombat.combat.SlamSystem;
import dev.bgcombat.config.CombatConfig;
import dev.bgcombat.network.NetworkManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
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

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * Explosive Descent on every client, on the move's clock (from the server's start message): the effects, the target
 * put where the script wants it while it is carried (in the sky, in the hand, dazed in place), the local player's own
 * movement (onto the sphere, the sprint) and its cinematic camera (CinematicCamera).
 */
@Mod.EventBusSubscriber(modid = BGCombat.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class ClientSlam {
    private static final class Run {
        final long start;
        final int targetId;
        final Vec3 a0, t0;
        final float yaw;
        Vec3 hold;
        Vec3 last;

        Run(long start, int targetId, Vec3 a0, Vec3 t0, float yaw) {
            this.start = start;
            this.targetId = targetId;
            this.a0 = a0;
            this.t0 = t0;
            this.yaw = yaw;
        }
    }

    private static final Map<Integer, Run> RUNS = new HashMap<>();
    private static long ticks;

    public static int ownStep = SlamSystem.NONE;

    private ClientSlam() {}

    public static long ticks() {
        return ticks;
    }

    public static void setOwnStep(int step) {
        ownStep = step;
    }

    public static void onMessage(NetworkManager.SlamMsg m) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;
        Entity attacker = level.getEntity(m.attackerId());
        boolean own = attacker != null && attacker == mc.player;
        int step = m.step();
        if (step < 0) {
            RUNS.remove(m.attackerId());
            if (own) {
                setOwnStep(SlamSystem.NONE);
                ClientCombatController.INSTANCE.onSlamStep(-1);
                CinematicCamera.stop();
            }
            return;
        }
        if (step == SlamSystem.RUN) {
            Run run = new Run(ticks, m.targetId(), new Vec3(m.ax(), m.ay(), m.az()), new Vec3(m.tx(), m.ty(), m.tz()), m.yaw());
            RUNS.put(m.attackerId(), run);
            if (own) {
                LocalPlayer p = mc.player;
                setOwnStep(SlamSystem.RUN);
                face(p, m.yaw());
                AnimationSystem.playAction(p, CombatAction.DD_COMBO);
                ClientCombatController.INSTANCE.onSlamStep(SlamSystem.RUN);
                if (CombatConfig.get().slamCinematicCamera) CinematicCamera.begin(ticks, m.attackerId(), m.targetId(), run.a0, m.yaw());
            }
            return;
        }
        Run run = RUNS.get(m.attackerId());
        if (run == null) return;
        if (step == 2) run.hold = new Vec3(m.tx(), m.ty(), m.tz());
    }

    private static void face(LivingEntity e, float yaw) {
        e.setYRot(yaw);
        e.yRotO = yaw;
        e.setYHeadRot(yaw);
        e.yBodyRot = yaw;
        e.yBodyRotO = yaw;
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
            if (!(level.getEntity(e.getKey()) instanceof LivingEntity a) || t > SlamSystem.T_END + 5) {
                it.remove();
                continue;
            }
            LivingEntity target = run.targetId >= 0 && level.getEntity(run.targetId) instanceof LivingEntity l ? l : null;
            if (target != null) {
                bind(a, target, run, t, 1.0f);
                if (target instanceof Player tp) victimAnims(tp, t);
            }
            fx(level, a, target, run, t);
        }
    }

    /** A player target's clips (mobs get theirs from the server). */
    private static void victimAnims(Player tp, int t) {
        if (t == SlamSystem.T_ROAR) AnimationSystem.playAction(tp, CombatAction.DD_V_AIR);
        else if (t == SlamSystem.T_BURST || t == SlamSystem.T_FINAL) AnimationSystem.playAction(tp, CombatAction.BLAST_FLYING);
        else if (t == SlamSystem.T_STAND) AnimationSystem.playAction(tp, CombatAction.STUN_DAZED);
        else if (t == SlamSystem.T_PUNCH) AnimationSystem.playAction(tp, CombatAction.DD_V_FACE);
    }

    private static void fx(ClientLevel level, LivingEntity a, LivingEntity target, Run run, int t) {
        Vec3 A = a.position();
        Vec3 F = SlamSystem.fwd(run.yaw);
        if (t < SlamSystem.T_ROAR) ExplosionFx.auraTick(level, A, t / (double) SlamSystem.T_ROAR, t);
        else if (t == SlamSystem.T_ROAR) ExplosionFx.roar(level, A);
        if (t == 28) ExplosionFx.rockSphere(level, run.a0.add(0, 1.0, 0), 2.0, run.a0.y, 6, SlamSystem.T_BURST - 28);
        if (t >= 28 && t < SlamSystem.T_RISE) ExplosionFx.sphereSwirl(level, run.a0, 2.0, t);
        if (target != null) {
            Vec3 body = target.position().add(0, target.getBbHeight() * 0.5, 0);
            if ((t > SlamSystem.T_ROAR && t <= 36) || (t > SlamSystem.T_BURST && t < 98 && t % 2 == 0) || (t > SlamSystem.T_FINAL && t < 230)) {
                ExplosionFx.thrownTrail(level, body);
            }
            if (t == SlamSystem.T_CATCH) ExplosionFx.grabCatch(level, target.position().add(0, target.getBbHeight() * 0.85, 0));
            if (t == SlamSystem.T_PUNCH) {
                Vec3 face = target.position().add(0, target.getBbHeight() * 0.85, 0);
                ExplosionFx.faceHit(level, face, face.subtract(A.add(0, 1.4, 0)).normalize());
            }
        }
        if (t == SlamSystem.T_BURST) ExplosionFx.descentBurst(level, A.add(F.scale(0.9)).add(0, 1.4, 0), F);
        if (t >= SlamSystem.T_RUSH && t < SlamSystem.T_ARRIVE) {
            Vec3 v = run.last == null ? Vec3.ZERO : A.subtract(run.last);
            ExplosionFx.pursuitTrail(level, A, v);
        }
        if (t > SlamSystem.T_ARRIVE && t < SlamSystem.T_PUNCH) {
            Vec3 fist = ClientFxJoints.joint(a, "Tool_R");
            if (fist != null) ExplosionFx.charge(level, fist, t - SlamSystem.T_ARRIVE);
        }
        if (t == SlamSystem.T_FINAL) {
            Vec3 fist = ClientFxJoints.joint(a, "Tool_R");
            Vec3 dir = target != null ? new Vec3(target.getX() - A.x, 0, target.getZ() - A.z) : F;
            dir = dir.lengthSqr() < 1e-4 ? F : dir.normalize();
            ExplosionFx.mega(level, fist != null ? fist : A.add(dir.scale(0.8)).add(0, 1.4, 0), dir, A);
        }
        run.last = A;
    }

    /** The target where the script carries it: in the sky and in the hand (26-66), dazed in place (104-206). */
    private static void bind(LivingEntity a, LivingEntity target, Run run, float tt, float partial) {
        Vec3 ap = new Vec3(Mth.lerp(partial, a.xo, a.getX()), Mth.lerp(partial, a.yo, a.getY()), Mth.lerp(partial, a.zo, a.getZ()));
        Vec3 p;
        float yaw;
        if (tt >= SlamSystem.T_ROAR && tt < SlamSystem.T_BURST) {
            p = SlamSystem.airPos(tt, run.a0, run.t0, run.yaw, ap);
            yaw = run.yaw + 180f;
        } else if (tt >= SlamSystem.T_STAND && tt < SlamSystem.T_FINAL && run.hold != null) {
            p = run.hold;
            yaw = (float) (Mth.atan2(-(ap.x - p.x), ap.z - p.z) * Mth.RAD_TO_DEG);
        } else {
            return;
        }
        target.setPos(p.x, p.y, p.z);
        target.xo = p.x;
        target.yo = p.y;
        target.zo = p.z;
        target.xOld = p.x;
        target.yOld = p.y;
        target.zOld = p.z;
        target.setDeltaMovement(Vec3.ZERO);
        target.fallDistance = 0;
        face(target, yaw);
    }

    /** Before the entities are drawn: the carried targets at their place for this frame. */
    @SubscribeEvent
    public static void onRenderStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_SKY || RUNS.isEmpty()) return;
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        float partial = event.getPartialTick();
        for (Map.Entry<Integer, Run> e : RUNS.entrySet()) {
            Run run = e.getValue();
            if (!(level.getEntity(e.getKey()) instanceof LivingEntity a) || run.targetId < 0
                    || !(level.getEntity(run.targetId) instanceof LivingEntity t)) continue;
            bind(a, t, run, (ticks - run.start) + partial, partial);
        }
    }

    /**
     * The local player's own movement on the clock: rooted, up onto the sphere (44-52) and standing there until the
     * blast, falling back, the sprint at the dazed target (108-122), always facing where the move wants.
     */
    public static void ownMovement(LocalPlayer p) {
        Run run = RUNS.get(p.getId());
        if (run == null) return;
        int t = (int) (ticks - run.start);
        Vec3 v = p.getDeltaMovement();
        p.setSprinting(false);
        p.fallDistance = 0;
        Minecraft mc = Minecraft.getInstance();
        LivingEntity target = run.targetId >= 0 && mc.level.getEntity(run.targetId) instanceof LivingEntity l ? l : null;
        if (t < SlamSystem.T_BURST) face(p, run.yaw);
        if (t >= SlamSystem.T_RISE && t < SlamSystem.T_BURST) {
            double goal = run.a0.y + SlamSystem.TOP;
            double dy = goal - p.getY();
            double vy = t < SlamSystem.T_TOP ? Mth.clamp(dy * 0.45 + 0.08, -0.2, 0.9) : Mth.clamp(dy * 0.6, -0.3, 0.3);
            Vec3 h = new Vec3(run.a0.x - p.getX(), 0, run.a0.z - p.getZ()).scale(0.5);
            p.setDeltaMovement(h.x, vy, h.z);
            return;
        }
        if (t >= SlamSystem.T_RUSH && t < SlamSystem.T_PUNCH - 10 && target != null) {
            Vec3 tp = run.hold != null ? run.hold : target.position();
            Vec3 d = new Vec3(tp.x - p.getX(), 0, tp.z - p.getZ());
            double dist = d.length();
            if (dist > 1e-3) {
                Vec3 dir = d.scale(1 / dist);
                face(p, (float) (Mth.atan2(-dir.x, dir.z) * Mth.RAD_TO_DEG));
                double remaining = Math.max(0, dist - 1.25);
                if (remaining > 0.05) {
                    int left = Math.max(1, SlamSystem.T_ARRIVE - t);
                    // on the ground the step comes out at ~0.55 of the speed set here (ground friction first)
                    double sp = Math.min(3.2, remaining / left * 1.1 / (p.onGround() ? 0.55 : 0.91));
                    p.setDeltaMovement(dir.x * sp, Math.min(v.y, 0.0), dir.z * sp);
                    return;
                }
            }
        }
        if (t >= SlamSystem.T_ARRIVE && target != null) {
            Vec3 d = new Vec3(target.getX() - p.getX(), 0, target.getZ() - p.getZ());
            if (d.lengthSqr() > 1e-4 && t < SlamSystem.T_FINAL) face(p, (float) (Mth.atan2(-d.x, d.z) * Mth.RAD_TO_DEG));
        }
        p.setDeltaMovement(0, Math.min(v.y, 0.0), 0);
    }

    public static void clear() {
        RUNS.clear();
        ownStep = SlamSystem.NONE;
        CinematicCamera.stop();
    }
}
