package dev.bgcombat.combat.data;

import dev.bgcombat.combat.CombatAction;
import dev.bgcombat.config.CombatConfig;

/**
 * Frame data of one attack. This is the single place where the timeline of an attack is defined:
 * <pre>
 *   tick 0 ............ startup ......... active ......... recovery ...... end
 *   |--- startup ---|--- active ---|--- recovery ---|
 *                   ^ the animation's impact keyframe is authored on this tick
 * </pre>
 * The animations in {@code player_animation/} are generated (tools/animgen.py) with the impact pose placed
 * exactly at {@link #startup} with the default config, so the hit lands when the fist visually connects.
 */
public record AttackDefinition(
        CombatAction action,
        int comboIndex,
        int startup,
        int active,
        int recovery,
        float damage,
        float hitboxScale
) {
    /** First tick on which the hitbox is live. */
    public int activeStart() {
        return startup;
    }

    /** First tick after the hitbox (exclusive end). */
    public int activeEnd() {
        return startup + active;
    }

    /** Total length in ticks. */
    public int totalTicks() {
        return startup + active + recovery;
    }

    /**
     * Tick from which the next M1 may start (cancel into the next hit).
     * Hits 1..3 can be chained as soon as the active phase is over plus a short part of the recovery.
     */
    public int chainTick() {
        if (comboIndex >= 3) return totalTicks();
        return activeEnd() + Math.max(0, recovery / 2);
    }

    /** Tick from which a dash or a block may cancel the recovery (not for finishers). */
    public int cancelTick() {
        if (comboIndex >= 3) return totalTicks();
        return activeEnd();
    }

    public static AttackDefinition of(CombatAction action) {
        CombatConfig cfg = CombatConfig.get();
        int i = Math.max(0, action.comboIndex());
        float scale = action.isFinisher() ? cfg.finisherHitboxScale : 1f;
        return new AttackDefinition(action, i, cfg.m1Startup[i], cfg.m1Active[i], cfg.m1Recovery[i], cfg.m1Damage[i], scale);
    }
}
