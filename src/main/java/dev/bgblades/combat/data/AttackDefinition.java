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
        if (comboIndex >= 3 || comboIndex < 0) return totalTicks;
        return lastActiveEnd() + Math.max(0, (totalTicks - lastActiveEnd()) / 2);
    }

    /** Tick from which a dash or a block may cancel the recovery (not for finishers). */
    public int cancelTick() {
        if (comboIndex >= 3 || comboIndex < 0) return totalTicks;
        return lastActiveEnd();
    }

    public static AttackDefinition of(CombatAction action) {
        return of(action, false);
    }

    /** oneArm: the attacker has one arm left - its 3rd M1 is a single thrust (one window). */
    public static AttackDefinition of(CombatAction action, boolean oneArm) {
        CombatConfig cfg = CombatConfig.get();
        if (action.isTransform()) {
            int t = switch (action) {
                case TRANSFORM -> cfg.transformTicks;
                case MK_TRANSFORM -> cfg.mkTransformTicks;
                case MK_SHEATHE -> cfg.mkSheatheTicks;
                case KR_TRANSFORM -> cfg.krTransformTicks;
                case KR_SHEATHE -> cfg.krSheatheTicks;
                case SR_TRANSFORM -> cfg.srTransformTicks;
                case SR_SHEATHE -> cfg.srSheatheTicks;
                default -> cfg.retractTicks;
            };
            return new AttackDefinition(action, -1, new HitWindow[0], t, 1.0f);
        }
        if (action == CombatAction.DASH_SLASH || action == CombatAction.SR_DASH_PUNCH) {
            int s = cfg.dashSlashStartup, a = cfg.dashSlashActive;
            return new AttackDefinition(action, -1, new HitWindow[]{new HitWindow(s, s + a, cfg.dashSlashDamage)},
                    s + a + cfg.dashSlashRecovery, cfg.dashSlashHitboxScale);
        }
        if (action == CombatAction.MK_DASH_X) {
            int st = cfg.mkDashXStartup, a = cfg.mkDashXActive;
            return new AttackDefinition(action, -1, new HitWindow[]{new HitWindow(st, st + a, cfg.mkDashXDamage)},
                    st + a + cfg.mkDashXRecovery, cfg.mkDashXHitboxScale);
        }
        if (dev.bgblades.combat.KryosM1.is(action)) {
            // Kryos: the cleavers thrown on their chains - long reach, the hits wherever they pass (KryosM1)
            int i = action.comboIndex();
            int[][] w = dev.bgblades.combat.KryosM1.windows(action);
            HitWindow[] hw = new HitWindow[w.length];
            for (int k = 0; k < w.length; k++) hw[k] = new HitWindow(w[k][0], w[k][1], cfg.m1Damage[i]);
            return new AttackDefinition(action, i, hw, dev.bgblades.combat.KryosM1.total(action), 1.0f);
        }
        if (dev.bgblades.combat.SeiranM1.is(action)) {
            // Seiran: bare hands - balls of force in front of him, one per blow (SeiranM1)
            int i = action.comboIndex();
            int[][] w = dev.bgblades.combat.SeiranM1.windows(action);
            HitWindow[] hw = new HitWindow[w.length];
            for (int k = 0; k < w.length; k++) hw[k] = new HitWindow(w[k][0], w[k][1], cfg.m1Damage[i] * dev.bgblades.combat.SeiranM1.share(action, k));
            return new AttackDefinition(action, i, hw, dev.bgblades.combat.SeiranM1.total(action), 1.0f);
        }
        if (action.isMalakorAttack()) {
            int i = action.comboIndex(), st = cfg.mkM1Startup[i], a = cfg.mkM1Active[i];
            return new AttackDefinition(action, i, new HitWindow[]{new HitWindow(st, st + a, cfg.mkM1Damage[i])},
                    st + a + cfg.mkM1Recovery[i], action.isFinisher() ? cfg.finisherHitboxScale * 1.1f : 1.1f);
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
        if (action == CombatAction.M1_3 && cfg.m1DoubleSecondHitTick > 0 && !oneArm) {
            // right + left in one input: the second punch has its own window and its own damage
            int s2 = Math.max(s + a, cfg.m1DoubleSecondHitTick);
            HitWindow second = new HitWindow(s2, s2 + a, cfg.m1DoubleSecondDamage);
            return new AttackDefinition(action, i, new HitWindow[]{first, second}, s2 + a + cfg.m1Recovery[i], scale);
        }
        return new AttackDefinition(action, i, new HitWindow[]{first}, s + a + cfg.m1Recovery[i], scale);
    }
}
