package dev.bgblades.combat.data;

import dev.bgblades.combat.CombatAction;
import dev.bgblades.config.CombatConfig;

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
        if (comboIndex >= 3 || comboIndex < 0 || action == CombatAction.GOJO_M1_3) return totalTicks;
        return lastActiveEnd() + Math.max(0, (totalTicks - lastActiveEnd()) / 2);
    }

    /** Tick from which a dash or a block may cancel the recovery (not for finishers). */
    public int cancelTick() {
        if (comboIndex >= 3 || comboIndex < 0) return totalTicks;
        return lastActiveEnd();
    }

    /** How long after its start the combo is still remembered, without the config's own ticks (0.86: Gojo's third is over sooner
     *  for everything else, not for the kick). */
    public int comboTicks() {
        return action == CombatAction.GOJO_M1_3 ? 12 : totalTicks;
    }

    public static AttackDefinition of(CombatAction action) {
        CombatConfig cfg = CombatConfig.get();
        if (action.isTransform()) {
            int t = action == CombatAction.GOJO_TRANSFORM ? 30 : cfg.srTransformTicks;
            return new AttackDefinition(action, -1, new HitWindow[0], t, 1.0f);
        }
        if (action.isDashPunch()) {
            int s = cfg.dashSlashStartup, a = cfg.dashSlashActive;
            return new AttackDefinition(action, -1, new HitWindow[]{new HitWindow(action == CombatAction.MUICHIRO_DASH_SLASH ? Math.max(1, s - dev.bgblades.combat.AkazaM1.LEAD) : s, s + a, cfg.dashSlashDamage)},
                    s + a + cfg.dashSlashRecovery, cfg.dashSlashHitboxScale);
        }
        // bare hands - balls of force in front of him, one per blow (AkazaM1)
        int i = action.comboIndex();
        int[][] w = dev.bgblades.combat.AkazaM1.windows(action);
        HitWindow[] hw = new HitWindow[w.length];
        for (int k = 0; k < w.length; k++) hw[k] = new HitWindow(w[k][0], w[k][1], cfg.m1Damage[i] * dev.bgblades.combat.AkazaM1.share(action, k));
        return new AttackDefinition(action, i, hw, dev.bgblades.combat.AkazaM1.total(action), 1.0f);
    }
}
