package dev.bgblades.client;

import dev.bgblades.BGBlades;
import dev.bgblades.CombatHooks;
import dev.bgblades.client.animation.AnimationSystem;
import dev.bgblades.client.fx.BladeFx;
import dev.bgblades.client.fx.BloodScreen;
import dev.bgblades.client.fx.LimbFx;
import dev.bgblades.client.fx.SeveredLimbs;
import dev.bgblades.combat.CombatAction;
import dev.bgblades.combat.LimbSystem;
import dev.bgblades.config.CombatConfig;
import dev.bgblades.network.NetworkManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderArmEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import yesman.epicfight.api.animation.Joint;
import yesman.epicfight.api.client.forgeevent.PrepareModelEvent;
import yesman.epicfight.api.model.Armature;
import yesman.epicfight.api.utils.math.OpenMatrix4f;
import yesman.epicfight.api.utils.math.Vec3f;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * The client's view of everybody's limbs: which are cut (hidden from the body by collapsing their joints in Epic
 * Fight's pose right before the mesh is drawn), the bleeding stumps, the fall to the ground without legs, and the
 * regeneration (the missing limbs grow back: red muscle first, then a pale bare limb steaming, then normal).
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, value = Dist.CLIENT)
public final class ClientLimbs {
    /** Share of the regeneration spent growing muscle (limb hidden), then the pale limb until PALE_END. */
    public static final float MUSCLE_END = 0.55f, PALE_END = 0.9f;

    public static final class View {
        public final byte[] cut = new byte[4];
        public boolean downed;
        int regenLeft, regenTotal;
        /** Client tick when the regeneration started, and what was cut then (what grows back). */
        long regenStart = -1;
        public final byte[] regrow = new byte[4];
        boolean regenDowned;
        boolean getupPlayed;
        long lastCutAt;
    }

    private static final Map<Integer, View> VIEWS = new HashMap<>();
    /** The unmodified joint matrices of the entity drawn right now (for the stumps and the regrowing limbs). */
    private static final Map<Integer, OpenMatrix4f[]> ORIGINAL = new HashMap<>();
    private static long ticks;

    static {
        CombatHooks.clientDowned = ClientLimbs::isDowned;
    }

    private ClientLimbs() {}

    /** Loads this class (and its hook into CombatHooks). */
    public static void init() {}

    // ================================================================== queries
    public static View view(Entity e) {
        return e == null ? null : VIEWS.get(e.getId());
    }

    public static boolean isDowned(Entity e) {
        View v = view(e);
        return v != null && v.downed;
    }

    public static boolean isRegenerating(Entity e) {
        View v = view(e);
        return v != null && v.regenLeft > 0;
    }

    /** 0..1 progress of the growing back (the part before getting up), or -1. */
    public static float regenProgress(Entity e, float partial) {
        View v = view(e);
        if (v == null || v.regenStart < 0) return -1f;
        int grow = Math.max(1, CombatConfig.get().regenTicks);
        float t = (ticks - v.regenStart) + partial;
        return t > grow + 2 ? -1f : Math.min(1f, t / grow);
    }

    /** What the body shows for a limb now: its cut, or during the regeneration the limb coming back. */
    public static byte shownCut(Entity e, int limb, float partial) {
        View v = view(e);
        if (v == null) return LimbSystem.INTACT;
        float p = regenProgress(e, partial);
        if (p >= 0 && v.regrow[limb] != LimbSystem.INTACT) return p < MUSCLE_END ? v.regrow[limb] : LimbSystem.INTACT;
        return v.cut[limb];
    }

    /** Exactly one arm cut: true if the one left is the right arm, false if the left; null otherwise. */
    public static Boolean oneArmRight(Entity e) {
        View v = view(e);
        if (v == null) return null;
        boolean r = v.cut[LimbSystem.ARM_R] == LimbSystem.INTACT, l = v.cut[LimbSystem.ARM_L] == LimbSystem.INTACT;
        return r == l ? null : r;
    }

    public static boolean cannotFight(Entity e) {
        View v = view(e);
        return v != null && (v.downed || v.regenLeft > 0
                || (v.cut[LimbSystem.ARM_R] != LimbSystem.INTACT && v.cut[LimbSystem.ARM_L] != LimbSystem.INTACT));
    }

    public static boolean anyCut(Entity e) {
        View v = view(e);
        if (v == null) return false;
        for (byte c : v.cut) if (c != LimbSystem.INTACT) return true;
        return false;
    }

    public static OpenMatrix4f[] originalPoses(Entity e) {
        return ORIGINAL.get(e.getId());
    }

    // ================================================================== network
    public static void onMessage(NetworkManager.LimbMsg m) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;
        Entity ent = level.getEntity(m.entityId());
        View v = VIEWS.computeIfAbsent(m.entityId(), k -> new View());
        boolean wasDowned = v.downed;
        boolean wasRegen = v.regenLeft > 0;
        byte[] before = v.cut.clone();
        System.arraycopy(m.cut(), 0, v.cut, 0, 4);
        v.downed = m.downed();
        v.regenLeft = m.regenLeft();
        v.regenTotal = m.regenTotal();
        if (!(ent instanceof LivingEntity e)) return;

        if (m.severed() >= 0) {
            v.lastCutAt = ticks;
            LimbFx.sever(level, e, m.severed(), m.severedTo(), before[m.severed()], new Vec3(m.dirX(), 0, m.dirZ()));
            // limbs the tendrils tore off are already flying (they fly them themselves)
            if (!ClientTendrils.tookLimb(e, m.severed()))
                SeveredLimbs.spawn(level, e, m.severed(), before[m.severed()], m.severedTo(), new Vec3(m.dirX(), 0, m.dirZ()));
        }
        if (v.regenLeft > 0 && !wasRegen) {
            // the regeneration starts: what is cut now grows back
            System.arraycopy(before, 0, v.regrow, 0, 4);
            v.regenStart = ticks;
            v.regenDowned = wasDowned;
            v.getupPlayed = false;
            if (e instanceof Player p) AnimationSystem.playAction(p, wasDowned ? CombatAction.REGEN_DOWNED : CombatAction.REGEN);
            LimbFx.regenStart(level, e);
        }
        if (v.regenLeft == 0 && wasRegen) {
            v.regenStart = -1;
            if (e instanceof Player p) AnimationSystem.stopAction(p);
        }
        if (v.downed != wasDowned) {
            e.refreshDimensions();
            if (v.downed && e instanceof Player p) AnimationSystem.playAction(p, CombatAction.DOWNED_FALL);
        }
        if (v.regenLeft == 0 && !v.downed && !anyCut(e)) VIEWS.remove(m.entityId());
    }

    // ================================================================== tick
    public static void tick(Minecraft mc) {
        ticks++;
        ClientLevel level = mc.level;
        if (level == null) {
            VIEWS.clear();
            return;
        }
        Iterator<Map.Entry<Integer, View>> it = VIEWS.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Integer, View> en = it.next();
            Entity ent = level.getEntity(en.getKey());
            View v = en.getValue();
            if (!(ent instanceof LivingEntity e) || !e.isAlive()) {
                if (ent == null || ent.isRemoved()) it.remove();
                continue;
            }
            // the stumps keep bleeding, a lot at first
            long since = ticks - v.lastCutAt;
            int every = since < 40 ? 2 : since < 200 ? 6 : 14;
            if (v.regenStart < 0 && ticks % every == 0) {
                for (int limb = 0; limb < 4; limb++) {
                    if (v.cut[limb] == LimbSystem.INTACT) continue;
                    Vec3 stump = stumpWorld(e, limb, v.cut[limb]);
                    if (stump != null) BladeFx.bleed(level, stump, since < 40 ? 2 : 1);
                }
            }
            if (v.regenStart >= 0) {
                float p = regenProgress(e, 0f);
                LimbFx.regenTick(level, e, v, p, (int) (ticks - v.regenStart));
                if (v.regenDowned && !v.getupPlayed && p >= 1f && e instanceof Player pl) {
                    v.getupPlayed = true;
                    AnimationSystem.playAction(pl, CombatAction.REGEN_GETUP);
                }
            } else if (v.downed && e instanceof Player p) {
                // lying there: keep the lying loop on (nothing else may stand it up)
                CombatAction cur = AnimationSystem.current(p);
                int age = AnimationSystem.age(p);
                if (cur == CombatAction.DOWNED_FALL ? age >= 14 : cur != CombatAction.DOWNED) AnimationSystem.playAction(p, CombatAction.DOWNED);
            }
        }
    }

    /** World position of a stump (the cut end left on the body). */
    public static Vec3 stumpWorld(LivingEntity e, int limb, byte cut) {
        String joint = switch (limb) {
            case LimbSystem.ARM_R -> cut == LimbSystem.HALF ? "Hand_R" : "Arm_R";
            case LimbSystem.ARM_L -> cut == LimbSystem.HALF ? "Hand_L" : "Arm_L";
            case LimbSystem.LEG_R -> cut == LimbSystem.HALF ? "Leg_R" : "Thigh_R";
            default -> cut == LimbSystem.HALF ? "Leg_L" : "Thigh_L";
        };
        return ClientFxJoints.joint(e, joint);
    }

    // ================================================================== hiding the cut limbs
    private static final String[][] ARM_JOINTS = {{"Arm_R", "Elbow_R", "Hand_R", "Tool_R"}, {"Arm_L", "Elbow_L", "Hand_L", "Tool_L"}};
    private static final String[][] LEG_JOINTS = {{"Thigh_R", "Knee_R", "Leg_R"}, {"Thigh_L", "Knee_L", "Leg_L"}};

    @SubscribeEvent
    public static void onPrepareModel(PrepareModelEvent event) {
        var patch = event.getEntityPatch();
        if (patch == null) return;
        LivingEntity e = patch.getOriginal();
        if (e == null) return;
        View v = VIEWS.get(e.getId());
        if (v == null) {
            ORIGINAL.remove(e.getId());
            return;
        }
        Armature armature = patch.getArmature();
        OpenMatrix4f[] poses = armature.getPoseMatrices();
        if (poses == null) return;
        OpenMatrix4f[] copy = new OpenMatrix4f[poses.length];
        for (int i = 0; i < poses.length; i++) copy[i] = poses[i] == null ? null : OpenMatrix4f.mul(poses[i], new OpenMatrix4f(), null);
        ORIGINAL.put(e.getId(), copy);
        float partial = event.getPartialTicks();
        for (int limb = 0; limb < 4; limb++) {
            byte cut = shownCut(e, limb, partial);
            if (cut == LimbSystem.INTACT) continue;
            boolean arm = limb < 2;
            String[] js = arm ? ARM_JOINTS[limb] : LEG_JOINTS[limb - 2];
            if (cut == LimbSystem.GONE) {
                collapse(armature, poses, js[0], js);
            } else if (arm) {
                collapse(armature, poses, js[2], new String[]{js[2], js[3]});
            } else {
                collapse(armature, poses, js[2], new String[]{js[2]});
            }
        }
    }

    /** Squeezes every listed joint into the base joint's origin: the part of the mesh they carry disappears. */
    private static void collapse(Armature armature, OpenMatrix4f[] poses, String base, String[] joints) {
        Joint b = armature.searchJointByName(base);
        if (b == null || b.getId() < 0 || b.getId() >= poses.length) return;
        OpenMatrix4f squeezed = OpenMatrix4f.mul(poses[b.getId()], new OpenMatrix4f().scale(new Vec3f(0.001f, 0.001f, 0.001f)), null);
        for (String n : joints) {
            Joint j = armature.searchJointByName(n);
            if (j != null && j.getId() >= 0 && j.getId() < poses.length) poses[j.getId()] = squeezed;
        }
    }

    /** First person (vanilla hands): no hand where the arm is cut. */
    @SubscribeEvent
    public static void onRenderArm(RenderArmEvent event) {
        int limb = event.getArm() == HumanoidArm.RIGHT ? LimbSystem.ARM_R : LimbSystem.ARM_L;
        if (shownCut(event.getPlayer(), limb, 0f) != LimbSystem.INTACT) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onRenderHand(RenderHandEvent event) {
        Player p = Minecraft.getInstance().player;
        if (p == null) return;
        HumanoidArm side = event.getHand() == net.minecraft.world.InteractionHand.MAIN_HAND ? p.getMainArm() : p.getMainArm().getOpposite();
        int limb = side == HumanoidArm.RIGHT ? LimbSystem.ARM_R : LimbSystem.ARM_L;
        if (shownCut(p, limb, 0f) != LimbSystem.INTACT) event.setCanceled(true);
    }

    public static void clear() {
        VIEWS.clear();
        ORIGINAL.clear();
    }
}
