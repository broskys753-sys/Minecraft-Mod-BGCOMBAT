package dev.bgblades.combat;

import dev.bgblades.combat.state.CombatState;
import dev.bgblades.combat.state.CombatStateType;
import dev.bgblades.combat.state.CombatStates;
import dev.bgblades.config.CombatConfig;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** Block: frontal cone, guard meter, guard break. Attacks from behind are never blocked. */
public final class BlockSystem {
    private BlockSystem() {}

    public static void setHeld(ServerPlayer player, boolean held) {
        CombatState s = CombatStates.get(player);
        s.blockHeld = held && CharacterSystem.of(player).parries() && CombatSystem.canUseCombat(player, s);
    }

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
        if (!s.isBlockingVisual() && s.guard < cfg.guardMax) {
            s.guard = Math.min(cfg.guardMax, s.guard + cfg.guardRegenPerSecond / 20f);
            if (now % 10 == 0) s.selfDirty = true;
        }
    }

    public static boolean isInFront(LivingEntity defender, Vec3 sourcePos) {
        Vec3 to = sourcePos.subtract(defender.position());
        to = new Vec3(to.x, 0, to.z);
        if (to.lengthSqr() < 1.0E-4) return true;
        to = to.normalize();
        float rad = defender.getYHeadRot() * Mth.DEG_TO_RAD;
        Vec3 look = new Vec3(-Mth.sin(rad), 0, Mth.cos(rad));
        double cosHalf = Math.cos(Math.toRadians(CombatConfig.get().blockConeDegrees / 2.0));
        return look.dot(to) >= cosHalf;
    }

    public static boolean blocks(LivingEntity defender, CombatState s, Vec3 sourcePos) {
        return s != null && s.isBlockingVisual() && isInFront(defender, sourcePos);
    }

    public static HitKind absorb(LivingEntity defender, CombatState s, int guardCost, long now) {
        CombatConfig cfg = CombatConfig.get();
        if (s.guard < 0) s.guard = cfg.guardMax;
        s.guard -= guardCost;
        if (s.guard <= 0) {
            s.guard = cfg.guardMax;
            s.setType(CombatStateType.GUARD_BROKEN, cfg.guardBreakStunTicks);
            s.blockAllowedAt = now + cfg.guardBreakStunTicks + cfg.guardBreakBlockCooldown;
            return HitKind.GUARD_BREAK;
        }
        s.setType(CombatStateType.BLOCK_STAGGER, cfg.blockStaggerTicks);
        return HitKind.BLOCKED;
    }
}
