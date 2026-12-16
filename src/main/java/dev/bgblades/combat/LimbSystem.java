package dev.bgblades.combat;

import dev.bgblades.BGBlades;
import dev.bgblades.CombatHooks;
import dev.bgblades.combat.state.CombatState;
import dev.bgblades.combat.state.CombatStates;
import dev.bgblades.config.CombatConfig;
import dev.bgblades.network.NetworkManager;
import dev.bgblades.registry.ModDamageTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.AbstractIllager;
import net.minecraft.world.entity.monster.AbstractSkeleton;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.monster.piglin.AbstractPiglin;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.EntityEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

/**
 * Limbs with their own health, for players and humanoid mobs (server side; clients get {@link NetworkManager.LimbMsg}).
 * <ul>
 *   <li>A hit goes to one limb, picked from where the attacker aims: right or left of the target's middle (as the
 *   target stands), high = an arm, low = a leg. Aiming at the middle splits it between the sides.</li>
 *   <li>A limb at 0 is cut from the elbow / knee down ({@link #HALF}); hit again it is lost whole ({@link #GONE}).
 *   A heavy hit can take it whole at once.</li>
 *   <li>A leg cut: slower. Both legs: down on the ground, bleeding to death (players can regenerate).
 *   One arm cut: the one-arm M1 set. Both arms: no fighting.</li>
 *   <li>Regeneration (players): each cut limb grows back by itself limbRegenDelayTicks after it was lost (15 s),
 *   in regenTicks, transformed or not, without stopping anything else; down with both legs, the player stands up
 *   as soon as one grows back.</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID)
public final class LimbSystem {
    public static final int ARM_R = 0, ARM_L = 1, LEG_R = 2, LEG_L = 3;
    public static final byte INTACT = 0, HALF = 1, GONE = 2;

    private static final UUID LEG_SLOW_ID = UUID.fromString("3c1e8a52-90d4-4c7b-a1f5-6d2e0b7c9a31");

    /** Server state of one body. */
    public static final class Limbs {
        public final byte[] cut = new byte[4];
        public final float[] hp = new float[4];
        public boolean downed;
        /** Entity tick it went down (the slow fall of the reaping final is not cut short by the lying pose). */
        int downedAt;
        /** Ticks left of the regeneration (growing back, then getting up), 0 = none. */
        public int regenLeft;
        public int regenTotal;
        boolean regrown;
        int bleedClock;
        /** Game time each limb was lost (or cut further), and the ticks left of its growing back (0 = not growing). */
        public final long[] lostAt = new long[4];
        public final int[] grow = new int[4];

        Limbs() {
            reset();
        }

        void reset() {
            CombatConfig cfg = CombatConfig.get();
            for (int i = 0; i < 4; i++) {
                cut[i] = INTACT;
                hp[i] = i < 2 ? cfg.limbHpArm : cfg.limbHpLeg;
            }
            downed = false;
        }

        public boolean any() {
            for (byte c : cut) if (c != INTACT) return true;
            return false;
        }
    }

    private static final Map<LivingEntity, Limbs> STATES = new WeakHashMap<>();

    private LimbSystem() {}

    // ================================================================== queries (server)
    @Nullable
    public static Limbs get(LivingEntity e) {
        return STATES.get(e);
    }

    private static Limbs getOrCreate(LivingEntity e) {
        return STATES.computeIfAbsent(e, k -> new Limbs());
    }

    /** Players and the humanoid mobs (two arms, two legs) take limb damage. */
    public static boolean hasLimbs(LivingEntity e) {
        return e instanceof Player || e instanceof Zombie || e instanceof AbstractSkeleton || e instanceof AbstractIllager
                || e instanceof AbstractPiglin;
    }

    public static boolean isDowned(LivingEntity e) {
        if (e.level().isClientSide) return CombatHooks.clientDowned.test(e);
        Limbs l = STATES.get(e);
        return l != null && l.downed;
    }

    public static boolean isRegenerating(LivingEntity e) {
        Limbs l = STATES.get(e);
        return l != null && l.regenLeft > 0;
    }

    /** Both arms cut: cannot fight. */
    public static boolean isArmless(LivingEntity e) {
        Limbs l = STATES.get(e);
        return l != null && l.cut[ARM_R] != INTACT && l.cut[ARM_L] != INTACT;
    }

    /** Every limb of the pair whole (arms: limb ARM_R, legs: LEG_R). */
    public static boolean pairIntact(LivingEntity e, int first) {
        Limbs l = STATES.get(e);
        return l == null || (l.cut[first] == INTACT && l.cut[first + 1] == INTACT);
    }

    public static boolean limbIntact(LivingEntity e, int limb) {
        Limbs l = STATES.get(e);
        return l == null || l.cut[limb] == INTACT;
    }

    /** The arm still whole when exactly one is cut (ARM_R / ARM_L), -1 otherwise. */
    public static int remainingArm(LivingEntity e) {
        Limbs l = STATES.get(e);
        if (l == null) return -1;
        boolean r = l.cut[ARM_R] == INTACT, lf = l.cut[ARM_L] == INTACT;
        return r == lf ? -1 : r ? ARM_R : ARM_L;
    }

    /** Down, regenerating or with no arms: our combat is off. */
    public static boolean cannotFight(LivingEntity e) {
        Limbs l = STATES.get(e);
        return l != null && (l.downed || l.regenLeft > 0 || (l.cut[ARM_R] != INTACT && l.cut[ARM_L] != INTACT));
    }

    // ================================================================== hits
    /**
     * Picks the limb a hit goes to from where the attacker aims: the aim line meets the target's vertical plane;
     * to the right of its middle (as the target stands) -> right limbs, left -> left; above the hips -> arm, below
     * -> leg. Close to the middle it can go either way. Returns {limb, share (0..1 of the damage)}.
     */
    static float[] pickLimb(LivingEntity attacker, LivingEntity target, RandomSource r) {
        Vec3 eye = attacker.getEyePosition();
        Vec3 look = attacker.getLookAngle();
        Vec3 c = target.position().add(0, target.getBbHeight() * 0.5, 0);
        Vec3 toT = new Vec3(c.x - eye.x, 0, c.z - eye.z);
        double dist = toT.length();
        Vec3 n = dist < 1e-4 ? new Vec3(look.x, 0, look.z) : toT.scale(1 / dist);
        double along = look.dot(n);
        Vec3 aim = along > 0.05 ? eye.add(look.scale(dist / along)) : c;
        float yaw = target.yBodyRot * Mth.DEG_TO_RAD;
        Vec3 right = new Vec3(-Mth.cos(yaw), 0, -Mth.sin(yaw)); // the target's own right
        double lateral = aim.subtract(c).dot(right);
        double h = (aim.y - target.getY()) / Math.max(0.5, target.getBbHeight());
        boolean leg = h < 0.40;
        boolean rightSide;
        float share = 1f;
        if (Math.abs(lateral) > 0.12) {
            rightSide = r.nextFloat() < 0.82 ? lateral > 0 : lateral < 0;
        } else {
            rightSide = r.nextBoolean();
            share = leg ? 0.8f : 0.55f; // the middle: the body takes part of it
        }
        int limb = leg ? (rightSide ? LEG_R : LEG_L) : (rightSide ? ARM_R : ARM_L);
        return new float[]{limb, share};
    }

    /** A combat hit landed (damage dealt, target alive): part of it goes to a limb. */
    public static void onCombatHit(LivingEntity attacker, LivingEntity target, float damage, boolean heavy) {
        CombatConfig cfg = CombatConfig.get();
        if (!cfg.limbsEnabled || attacker == null || !hasLimbs(target) || !target.isAlive()) return;
        damageLimb(attacker, target, damage * cfg.limbDamageFactor * (heavy ? cfg.limbFinisherFactor : 1f), heavy);
    }

    private static void damageLimb(LivingEntity attacker, LivingEntity target, float amount, boolean heavy) {
        Limbs l = getOrCreate(target);
        if (l.regenLeft > 0) return;
        float[] pick = pickLimb(attacker, target, target.getRandom());
        int limb = (int) pick[0];
        if (l.cut[limb] == GONE) {
            // nothing left there: the other limb of the pair takes it
            int other = limb ^ 1;
            if (l.cut[other] == GONE) return;
            limb = other;
        }
        // much harder to lose: a limb is cut only on a lucky hit - the game rule limbLossPercentage (4 % by default)
        // a hit; the damage itself does not wear the limb down any more
        CombatConfig cfg = CombatConfig.get();
        if (amount <= 0f || target.getRandom().nextFloat() >= dev.bgblades.registry.ModGameRules.limbLossChance(target.level())) return;
        // debugging: Resistance 255 (amplifier 254 or more) = never loses a limb, whatever the game rule says
        net.minecraft.world.effect.MobEffectInstance res = target.getEffect(net.minecraft.world.effect.MobEffects.DAMAGE_RESISTANCE);
        if (res != null && res.getAmplifier() >= 254) return;
        float full = limb < 2 ? cfg.limbHpArm : cfg.limbHpLeg;
        byte to;
        if (l.cut[limb] == INTACT && !(heavy && target.getRandom().nextFloat() < cfg.limbHeavyWholeChance)) {
            to = HALF;
            l.hp[limb] = full * 0.6f; // what is left of it can be lost too (on another lucky hit)
        } else {
            to = GONE;
            l.hp[limb] = 0f;
        }
        sever(attacker, target, l, limb, to);
    }

    private static void sever(@Nullable LivingEntity attacker, LivingEntity target, Limbs l, int limb, byte to) {
        l.cut[limb] = to;
        // its own clock for growing back starts now (cut again while growing: from the start)
        l.lostAt[limb] = target.level().getGameTime();
        l.grow[limb] = 0;
        boolean wasDowned = l.downed;
        l.downed = l.cut[LEG_R] != INTACT && l.cut[LEG_L] != INTACT;
        applyAttributes(target, l);
        Vec3 dir = attacker != null ? target.position().subtract(attacker.position()) : Vec3.directionFromRotation(0, target.getYRot());
        dir = new Vec3(dir.x, 0, dir.z);
        dir = dir.lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : dir.normalize();
        NetworkManager.sendLimbs(target, l, limb, to, dir);
        if (l.downed && !wasDowned) onDowned(target, l);
        // the arms holding the weapon / item: dropped if that hand is gone (mobs)
        if (target instanceof Mob mob && limb < 2) {
            boolean rightHand = limb == ARM_R;
            boolean main = rightHand == (mob.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT);
            var slot = main ? net.minecraft.world.entity.EquipmentSlot.MAINHAND : net.minecraft.world.entity.EquipmentSlot.OFFHAND;
            var stack = mob.getItemBySlot(slot);
            if (!stack.isEmpty()) {
                mob.spawnAtLocation(stack.copy());
                mob.setItemSlot(slot, net.minecraft.world.item.ItemStack.EMPTY);
            }
        }
    }

    private static void onDowned(LivingEntity e, Limbs l) {
        l.downedAt = e.tickCount;
        e.refreshDimensions();
        e.setDeltaMovement(0, Math.min(0, e.getDeltaMovement().y), 0);
        CombatState s = CombatStates.get(e);
        s.blockHeld = false;
        s.bufferedM1 = false;
        if (e instanceof Mob mob) {
            mob.getNavigation().stop();
            mob.setTarget(null);
            mob.setNoAi(true);
            CombatSystem.playReaction(e, MkReaperSystem.isFinalVictim(e) ? CombatAction.DOWNED_FALL_SLOW : CombatAction.DOWNED_FALL);
        }
    }

    /** Slower with cut legs (nothing extra when down: it cannot move anyway). */
    private static void applyAttributes(LivingEntity e, Limbs l) {
        AttributeInstance speed = e.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null) return;
        CombatConfig cfg = CombatConfig.get();
        double slow = 0;
        for (int i = LEG_R; i <= LEG_L; i++) {
            if (l.cut[i] == HALF) slow += cfg.legSlowHalf;
            else if (l.cut[i] == GONE) slow += cfg.legSlowGone;
        }
        speed.removeModifier(LEG_SLOW_ID);
        if (slow > 0) {
            speed.addTransientModifier(new AttributeModifier(LEG_SLOW_ID, "bgblades.legs", -Math.min(0.95, slow), AttributeModifier.Operation.MULTIPLY_TOTAL));
        }
    }

    // ================================================================== regeneration
    /** Key R: grow back every cut limb (players, not transformed, not already regenerating). */
    public static void requestRegen(ServerPlayer player) {
        // the limbs grow back by themselves now (see tickRegrowth): the key does nothing
        if (player != null) return;
        Limbs l = STATES.get(player);
        CombatState s = CombatStates.get(player);
        if (l == null || !l.any() || l.regenLeft > 0 || s.combatMode || !player.isAlive()) return;
        CombatConfig cfg = CombatConfig.get();
        l.regenTotal = cfg.regenTicks + (l.downed ? cfg.regenGetupTicks : 0);
        l.regenLeft = l.regenTotal;
        l.regrown = false;
        s.blockHeld = false;
        s.bufferedM1 = false;
        NetworkManager.sendLimbs(player, l, -1, INTACT, Vec3.ZERO);
    }

    // ================================================================== tick & events
    @SubscribeEvent
    public static void onLivingTick(LivingEvent.LivingTickEvent event) {
        LivingEntity e = event.getEntity();
        if (e.level().isClientSide) return;
        Limbs l = STATES.get(e);
        if (l == null) return;
        CombatConfig cfg = CombatConfig.get();
        if (e instanceof Player && e.isAlive()) tickRegrowth(e, l, cfg);
        if (l.regenLeft > 0) {
            l.regenLeft--;
            int done = l.regenTotal - l.regenLeft;
            if (!l.regrown && done >= cfg.regenTicks) {
                // grown back: whole again (still getting up if it was down)
                l.regrown = true;
                boolean wasDowned = l.downed;
                l.reset();
                applyAttributes(e, l);
                if (wasDowned) e.refreshDimensions();
                NetworkManager.sendLimbs(e, l, -1, INTACT, Vec3.ZERO);
            }
            if (l.regenLeft == 0) NetworkManager.sendLimbs(e, l, -1, INTACT, Vec3.ZERO);
            return;
        }
        if (l.downed && e.isAlive()) {
            Vec3 v = e.getDeltaMovement();
            e.setDeltaMovement(0, v.y, 0);
            // a mob put down has no AI - and a mob with no AI does not fall: let it drop to the ground itself
            if (e instanceof Mob m && m.isNoAi() && !e.onGround()) {
                double vy = (v.y - 0.08) * 0.98;
                e.move(net.minecraft.world.entity.MoverType.SELF, new Vec3(0, vy, 0));
                e.setDeltaMovement(0, e.onGround() ? 0 : vy, 0);
            }
            if (++l.bleedClock >= Math.max(1, cfg.bleedInterval)) {
                l.bleedClock = 0;
                e.invulnerableTime = 0;
                e.hurt(ModDamageTypes.bleed(e), e instanceof Player ? cfg.bleedDamagePlayer : cfg.bleedDamageMob);
            }
            // mobs: keep them lying there (Epic Fight's own animations would stand them up)
            if (!(e instanceof Player) && e.tickCount % 30 == 0 && !(MkReaperSystem.isFinalVictim(e) && e.tickCount - l.downedAt < 50))
                CombatSystem.playReaction(e, CombatAction.DOWNED);
        }
    }

    /**
     * Players' limbs grow back by themselves, each on its own clock: limbRegenDelayTicks after it was lost it starts
     * growing (regenTicks), then it is whole again. Nothing else is stopped meanwhile (transformed or not, fighting
     * or not); a leg back on a body that was down stands it up.
     */
    private static void tickRegrowth(LivingEntity e, Limbs l, CombatConfig cfg) {
        long now = e.level().getGameTime();
        boolean changed = false, regrown = false;
        for (int i = 0; i < 4; i++) {
            if (l.cut[i] == INTACT) {
                l.grow[i] = 0;
                continue;
            }
            if (l.grow[i] > 0) {
                if (--l.grow[i] == 0) {
                    l.cut[i] = INTACT;
                    l.hp[i] = i < 2 ? cfg.limbHpArm : cfg.limbHpLeg;
                    regrown = true;
                }
            } else if (now - l.lostAt[i] >= cfg.limbRegenDelayTicks) {
                l.grow[i] = Math.max(1, Math.min(255, cfg.regenTicks));
                changed = true;
            }
        }
        if (regrown) {
            boolean wasDowned = l.downed;
            l.downed = l.cut[LEG_R] != INTACT && l.cut[LEG_L] != INTACT;
            applyAttributes(e, l);
            if (wasDowned && !l.downed) e.refreshDimensions();
            changed = true;
        }
        if (changed) NetworkManager.sendLimbs(e, l, -1, INTACT, Vec3.ZERO);
    }

    /** The limbs growing back, packed for the clients: one byte a limb, the ticks it has left. */
    public static int packGrow(Limbs l) {
        int p = 0;
        for (int i = 0; i < 4; i++) p |= (Math.min(255, Math.max(0, l.grow[i])) & 255) << (8 * i);
        return p;
    }

    /** Vanilla melee hits (mobs, swords) damage limbs too, a bit less. */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onHurt(LivingHurtEvent event) {
        LivingEntity target = event.getEntity();
        if (target.level().isClientSide) return;
        DamageSource src = event.getSource();
        CombatConfig cfg = CombatConfig.get();
        if (!cfg.limbsEnabled || ModDamageTypes.isPunch(src) || ModDamageTypes.isBleed(src) || !hasLimbs(target)) return;
        if (!(src.getEntity() instanceof LivingEntity attacker) || src.getDirectEntity() != attacker) return; // melee only
        damageLimb(attacker, target, event.getAmount() * cfg.limbVanillaFactor, false);
    }

    /** Mobs with no arms, or down on the ground, cannot hit. */
    @SubscribeEvent
    public static void onAttack(LivingAttackEvent event) {
        if (event.getEntity().level().isClientSide) return;
        if (event.getSource().getDirectEntity() instanceof LivingEntity src && !(src instanceof Player)) {
            Limbs l = STATES.get(src);
            if (l != null && (l.downed || (l.cut[ARM_R] != INTACT && l.cut[ARM_L] != INTACT))) event.setCanceled(true);
        }
    }

    /** Down on the ground: a low body (both sides agree through CombatHooks.clientDowned). */
    @SubscribeEvent
    public static void onSize(EntityEvent.Size event) {
        if (!(event.getEntity() instanceof LivingEntity e) || !hasLimbs(e)) return;
        if (!isDowned(e)) return;
        float w = event.getNewSize().width;
        event.setNewSize(EntityDimensions.scalable(Math.max(0.6f, w), 0.6f), false);
        event.setNewEyeHeight(0.4f);
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        STATES.remove(event.getEntity());
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        LivingEntity e = event.getEntity();
        STATES.remove(e);
        AttributeInstance speed = e.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) speed.removeModifier(LEG_SLOW_ID);
        NetworkManager.sendLimbs(e, new Limbs(), -1, INTACT, Vec3.ZERO);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        STATES.remove(event.getEntity());
    }

    @SubscribeEvent
    public static void onStartTracking(PlayerEvent.StartTracking event) {
        if (event.getTarget() instanceof LivingEntity living && event.getEntity() instanceof ServerPlayer viewer) {
            Limbs l = STATES.get(living);
            if (l != null && (l.any() || l.regenLeft > 0)) NetworkManager.sendLimbsTo(viewer, living, l);
        }
    }

    // ================================================================== test hook
    /** Every limb whole again at once (automated test). */
    public static void forceRestore(LivingEntity target) {
        Limbs l = STATES.get(target);
        if (l == null) return;
        CombatConfig cfg = CombatConfig.get();
        for (int i = 0; i < 4; i++) {
            l.cut[i] = INTACT;
            l.grow[i] = 0;
            l.hp[i] = i < 2 ? cfg.limbHpArm : cfg.limbHpLeg;
        }
        boolean wasDowned = l.downed;
        l.downed = false;
        applyAttributes(target, l);
        if (wasDowned) target.refreshDimensions();
        NetworkManager.sendLimbs(target, l, -1, INTACT, Vec3.ZERO);
    }

    /** Cuts a limb directly (automated test / commands). */
    public static void forceCut(LivingEntity target, int limb, byte to) {
        Limbs l = getOrCreate(target);
        l.hp[limb] = to == HALF ? (limb < 2 ? CombatConfig.get().limbHpArm : CombatConfig.get().limbHpLeg) * 0.6f : 0f;
        sever(null, target, l, limb, to);
    }
}
