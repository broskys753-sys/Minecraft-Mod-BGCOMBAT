package dev.bgcombat.combat.data;

import dev.bgcombat.combat.CombatAction;
import dev.bgcombat.config.CombatConfig;

/**
 * Frame data of one attack. This is the single place where the timeline of an attack is defined:
 * <pre>
 *   tick 0 ... startup ... [hit window 1] ... [hit window 2] ... recovery ... end
 * </pre>
 * Most attacks have one hit window. The 3rd M1 (right + left punch) has two: each window can damage every
 * target once, independently of the other window. The animations (tools/efanim/anims_m1.py) are authored so
 * that each fist / foot reaches full extension on the first tick of its window with the default config.
 *
 * @param hits        hit windows in order (at least one)
 * @param totalTicks  length of the whole attack
 */
public record AttackDefinition(
        CombatAction action,
        int comboIndex,
        HitWindow[] hits,
        int totalTicks,
        float hitboxScale
) {
    /** One live hitbox window: ticks [start, end), damage dealt to each target hit in it. */
    public record HitWindow(int start, int end, float damage) {}

    /** First tick after the last hit window. */
    public int lastActiveEnd() {
        return hits[hits.length - 1].end();
    }

    /**
     * Tick from which the next M1 may start (cancel into the next hit).
     * Hits 1..3 can be chained as soon as the last hit window is over plus half of the recovery.
     */
    public int chainTick() {
        if (comboIndex >= 3 || comboIndex < 0) return totalTicks;
        return lastActiveEnd() + Math.max(0, (totalTicks - lastActiveEnd()) / 2);
    }

    /** Tick from which a dash or a block may cancel the recovery (not for finishers). */
    public int cancelTick() {
        if (comboIndex >= 3 || comboIndex < 0) return totalTicks;
        return lastActiveEnd();
    }

    public static AttackDefinition of(CombatAction action) {
        CombatConfig cfg = CombatConfig.get();
        if (action == CombatAction.ABILITY_EXPLOSIVE_PUNCH) {
            int s = cfg.explosivePunchStartup, a = cfg.explosivePunchActive;
            return new AttackDefinition(action, -1, new HitWindow[]{new HitWindow(s, s + a, cfg.explosivePunchDamage)},
                    s + a + cfg.explosivePunchRecovery, cfg.explosivePunchHitboxScale);
        }
        if (action == CombatAction.SKY_UPPERCUT) {
            int s = cfg.skyGrabStartup, a = cfg.skyGrabActive;
            return new AttackDefinition(action, -1, new HitWindow[]{new HitWindow(s, s + a, cfg.skyGrabUppercutDamage)},
                    s + a + cfg.skyGrabRecovery, cfg.skyGrabHitboxScale);
        }
        if (action == CombatAction.SKY_PURSUIT || action == CombatAction.SKY_GRAB_SPIN || action == CombatAction.SKY_THROW) {
            // phases driven by SkyGrabSystem: no hitbox, they last until the system moves on
            int total = switch (action) {
                case SKY_PURSUIT -> cfg.skyGrabPursuitMaxTicks + 8;
                case SKY_GRAB_SPIN -> dev.bgcombat.combat.SkyGrabSystem.HOLD_TICKS + 4;
                default -> 16;
            };
            return new AttackDefinition(action, -1, new HitWindow[0], total, 1.0f);
        }
        if (action == CombatAction.DASH_PUNCH) {
            int s = cfg.dashPunchStartup, a = cfg.dashPunchActive;
            return new AttackDefinition(action, -1, new HitWindow[]{new HitWindow(s, s + a, cfg.dashPunchDamage)},
                    s + a + cfg.dashPunchRecovery, cfg.dashPunchHitboxScale);
        }
        int i = Math.max(0, action.comboIndex());
        float scale = action.isFinisher() ? cfg.finisherHitboxScale : 1f;
        if (action == CombatAction.M1_4_AIR_KICK) {
            int s = cfg.airKickStartup, a = cfg.airKickActive;
            return new AttackDefinition(action, 3, new HitWindow[]{new HitWindow(s, s + a, cfg.airKickDamage)},
                    s + a + cfg.airKickRecovery, scale);
        }
        int s = cfg.m1Startup[i], a = cfg.m1Active[i];
        HitWindow first = new HitWindow(s, s + a, cfg.m1Damage[i]);
        if (action == CombatAction.M1_3 && cfg.m1DoubleSecondHitTick > 0) {
            // right + left in one input: the second punch has its own window and its own damage
            int s2 = Math.max(s + a, cfg.m1DoubleSecondHitTick);
            HitWindow second = new HitWindow(s2, s2 + a, cfg.m1DoubleSecondDamage);
            return new AttackDefinition(action, i, new HitWindow[]{first, second}, s2 + a + cfg.m1Recovery[i], scale);
        }
        return new AttackDefinition(action, i, new HitWindow[]{first}, s + a + cfg.m1Recovery[i], scale);
    }
}
