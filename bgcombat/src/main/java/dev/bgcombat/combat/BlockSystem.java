package dev.bgcombat.combat;

import dev.bgcombat.combat.state.CombatState;
import dev.bgcombat.combat.state.CombatStateType;
import dev.bgcombat.config.CombatConfig;
import dev.bgcombat.network.NetworkManager;
import net.minecraft.entity.LivingEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

/**
 * Block (hold the block key). Blocks attacks coming from inside a frontal cone; every blocked attack
 * consumes guard. When the guard reaches zero the guard breaks: long stun and a cooldown before blocking again.
 * Attacks from behind are never blocked.
 */
public final class BlockSystem {
    private BlockSystem() {}

    public static void setHeld(ServerPlayerEntity player, boolean held) {
        CombatState s = NetworkManager.state(player);
        s.blockHeld = held && CombatSystem.canUseCombat(player, s);
        // transitions happen in tick(), so a block pressed during a recovery starts as soon as allowed
    }

    /** Called every tick by CombatSystem. */
    static void tick(LivingEntity entity, CombatState s, long now) {
        CombatConfig cfg = CombatConfig.get();
        if (s.guard < 0) s.guard = cfg.guardMax;

        switch (s.type()) {
            case IDLE, ATTACKING -> {
                if (s.blockHeld && now >= s.blockAllowedAt
                        && PlayerStateManager.canStartBlock(s.type(), s.stateTicks, s.attack)) {
                    s.setType(CombatStateType.BLOCKING, -1);
                }
            }
            case BLOCKING -> {
                if (!s.blockHeld) s.setType(CombatStateType.IDLE, -1);
            }
            default -> {
            }
        }

        // guard regenerates while not blocking
        if (!s.isBlockingVisual() && s.guard < cfg.guardMax) {
            s.guard = Math.min(cfg.guardMax, s.guard + cfg.guardRegenPerSecond / 20f);
            if (now % 10 == 0) s.selfDirty = true;
        }
    }

    /** True if {@code sourcePos} is inside the frontal block cone of {@code defender}. */
    public static boolean isInFront(LivingEntity defender, Vec3d sourcePos) {
        Vec3d to = sourcePos.subtract(defender.getPos());
        to = new Vec3d(to.x, 0, to.z);
        if (to.lengthSquared() < 1.0E-4) return true; // overlapping: treat as frontal
        to = to.normalize();
        float rad = defender.getHeadYaw() * MathHelper.RADIANS_PER_DEGREE;
        Vec3d look = new Vec3d(-MathHelper.sin(rad), 0, MathHelper.cos(rad));
        double cosHalf = Math.cos(Math.toRadians(CombatConfig.get().blockConeDegrees / 2.0));
        return look.dotProduct(to) >= cosHalf;
    }

    /** True if the defender is currently guarding and the source is in front. */
    public static boolean blocks(LivingEntity defender, CombatState s, Vec3d sourcePos) {
        return s != null && s.isBlockingVisual() && isInFront(defender, sourcePos);
    }

    /**
     * Applies a blocked attack to the defender's guard.
     *
     * @return BLOCKED or GUARD_BREAK
     */
    public static HitKind absorb(LivingEntity defender, CombatState s, int guardCost, long now) {
        CombatConfig cfg = CombatConfig.get();
        if (s.guard < 0) s.guard = cfg.guardMax;
        s.guard -= guardCost;
        if (s.guard <= 0) {
            s.guard = cfg.guardMax;
            s.setType(CombatStateType.GUARD_BROKEN, cfg.guardBreakStunTicks);
            s.blockAllowedAt = now + cfg.guardBreakStunTicks + cfg.guardBreakBlockCooldown;
            // the guard-break animation is triggered on clients by the GUARD_BREAK hit event
            return HitKind.GUARD_BREAK;
        }
        s.setType(CombatStateType.BLOCK_STAGGER, cfg.blockStaggerTicks);
        return HitKind.BLOCKED;
    }
}
