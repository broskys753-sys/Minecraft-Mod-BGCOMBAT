package dev.bgblades.combat;

import dev.bgblades.BGBlades;
import dev.bgblades.combat.state.CombatState;
import dev.bgblades.combat.state.CombatStates;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Mobs under our combat: while one is stunned, knocked down, flying or held, its AI is off - Epic Fight's attack
 * goals would keep throwing punches, and an attack animation pins the body in place (cancelling knockback and
 * throws). A mob with no AI does not move by itself, so every push on it is flown here like a projectile (gravity,
 * drag, collisions). The AI comes back when its combat state is idle again (never while it lies there legless).
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID)
public final class MobControl {
    /** Mobs we switched off: their NoAI before. */
    private static final Map<Mob, Boolean> HELD = new WeakHashMap<>();
    /** Mobs in the air from a push: their speed, and ticks in the air. */
    private static final Map<Mob, Vec3> FLYING = new WeakHashMap<>();
    private static final Map<Mob, Integer> AIR = new WeakHashMap<>();

    private MobControl() {}

    /** Switches the mob's AI off until its combat state is idle again. */
    public static void hold(Mob mob) {
        if (!HELD.containsKey(mob)) HELD.put(mob, mob.isNoAi());
        mob.setNoAi(true);
        mob.getNavigation().stop();
    }

    /** Pushes the mob (AI off while it flies): its speed from now on. */
    public static void launch(Mob mob, Vec3 vel) {
        hold(mob);
        FLYING.put(mob, vel);
        AIR.put(mob, 0);
        mob.setDeltaMovement(vel);
        mob.hurtMarked = true;
    }

    public static boolean isFlying(Mob mob) {
        return FLYING.containsKey(mob);
    }

    @SubscribeEvent
    public static void onTick(LivingEvent.LivingTickEvent event) {
        if (!(event.getEntity() instanceof Mob mob) || mob.level().isClientSide || !HELD.containsKey(mob)) return;
        if (!mob.isAlive()) {
            FLYING.remove(mob);
            AIR.remove(mob);
            HELD.remove(mob);
            return;
        }
        if (FLYING.containsKey(mob)) {
            fly(mob);
            return;
        }
        CombatState s = CombatStates.getOrNull(mob);
        boolean busy = (s != null && s.type().isIncapacitated()) || ImpaleSystem.isHeld(mob) || TendrilSystem.isHeld(mob) || RushSystem.isHeld(mob)
                || CounterSystem.isHeld(mob) || SkySystem.isHeld(mob) || ShadowSlashSystem.isHeld(mob) || ForestSystem.isHeld(mob) || FlurrySystem.isHeld(mob);
        if (!busy) release(mob);
    }

    private static void fly(Mob mob) {
        Vec3 v = FLYING.get(mob);
        int air = AIR.merge(mob, 1, Integer::sum);
        mob.move(MoverType.SELF, v);
        if (mob.horizontalCollision) v = new Vec3(0, v.y, 0);
        if ((mob.onGround() && air > 1 && v.y <= 0.0) || air > 120) {
            // landed: it slides a little and stops
            mob.setDeltaMovement(v.x * 0.3, 0, v.z * 0.3);
            FLYING.remove(mob);
            AIR.remove(mob);
            return;
        }
        boolean ground = mob.onGround();
        v = new Vec3(v.x * (ground ? 0.6 : 0.91), ground ? 0 : (v.y - 0.08) * 0.98, v.z * (ground ? 0.6 : 0.91));
        if (ground && v.horizontalDistanceSqr() < 1e-4) {
            FLYING.remove(mob);
            AIR.remove(mob);
            return;
        }
        FLYING.put(mob, v);
        mob.setDeltaMovement(v);
        mob.hasImpulse = true;
    }

    private static void release(Mob mob) {
        Boolean before = HELD.remove(mob);
        if (before == null) return;
        if (!LimbSystem.isDowned(mob)) mob.setNoAi(before);
    }
}
