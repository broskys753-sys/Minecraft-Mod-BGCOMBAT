package dev.bgcombat.combat.state;

import dev.bgcombat.combat.DashDirection;
import dev.bgcombat.combat.data.AttackDefinition;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;

/**
 * Server-side combat data of one LivingEntity (attached through {@link CombatHolder}).
 * Mutated only on the server thread by the combat systems.
 */
public final class CombatState {
    // ------------------------------------------------------------------ state machine
    private CombatStateType type = CombatStateType.IDLE;
    /** Ticks spent in the current state. */
    public int stateTicks;
    /** Length of timed states (HITSTUN, ENDLAG, ...). -1 = until changed. */
    public int stateDuration = -1;

    // ------------------------------------------------------------------ attack
    public AttackDefinition attack;
    public final IntSet hitThisAttack = new IntOpenHashSet();
    /** Index (0..3) the NEXT M1 will use. */
    public int nextComboIndex;
    /** World time of the last M1 start, for the combo reset. */
    public long lastAttackTime = Long.MIN_VALUE / 2;
    /** Latest client sequence number, echoed in rejections. */
    public int lastSeq;
    /** An M1 request that arrived slightly early, executed as soon as possible (input buffer). */
    public boolean bufferedM1;
    public boolean bufferedAirborne;
    public boolean bufferedJump;
    public int bufferedSeq;
    public int bufferAge;

    // ------------------------------------------------------------------ dash
    public DashDirection dashDirection = DashDirection.FORWARD;
    /** Game time the current/last dash started (the forward dash punch is accepted while it lasts). */
    public long dashStartedAt = -1000;
    /** Entities already bowled over by this launched body (Explosive Punch collateral). */
    public final IntSet launchBowled = new IntOpenHashSet();
    public final long[] dashReadyAt = new long[DashDirection.values().length];
    public long invulnerableUntil;

    // ------------------------------------------------------------------ block
    /** The block key is held (as reported by the client). */
    public boolean blockHeld;
    public float guard = -1; // -1 = not initialised, set to guardMax on first use
    public long blockAllowedAt;

    // ------------------------------------------------------------------ reactions
    /** Remaining ticks of reduced gravity (air combos). Applied server side to non-players. */
    public int hoverTicks;
    /** Set by a finisher: enter KNOCKDOWN when touching the ground. */
    public boolean knockdownOnLand;
    public int knockdownArmTicks;
    /** Spot where a flying kick dropped this entity: it is kept there while it lies on the ground. */
    public double knockdownX = Double.NaN, knockdownZ = Double.NaN;
    /** Blown away by the 4th M1: flying now, falls to the ground (knockdown animation) when it lands. */
    public boolean fallOnLanding;
    /** Ticks to stay down once landed after a launch (set by the attack that launched). */
    public int fallTicks;
    /** Explosive Punch launch in progress (server): direction, speed, blocks left, ticks, walls broken. */
    public double launchDirX, launchDirZ, launchSpeed, launchRemaining;
    public int launchTicks, launchImpacts;
    public java.util.UUID launchedBy;
    /** Game time from which the Explosive Punch is ready again. */
    public long abilityReadyAt;
    /** Ability 2 (Explosive Pursuit & Grab): cooldown, step (PursuitGrabSystem.*), the target (entity id), step start. */
    public long ability2ReadyAt;
    public int pgStep;
    public int pgTarget = -1;
    public long pgStepStart;
    /** Horizontal direction of the spin's advance (set at the grab). */
    public double pgAdvX, pgAdvZ;
    /** Hanging stunned in the air (blasted, waiting for the second press) until this game time; height above ground. */
    public long suspendUntil;
    /** Ability 3 (Explosive Slam): cooldown, step (SlamSystem.*), the target (entity id), step start. */
    public long ability3ReadyAt;
    public int slamStep;
    public int slamTarget = -1;
    public long slamStepStart;
    /** Explosive Descent anchors: the player's start, the target's start, where the target stands dazed; the facing. */
    public double slamAx, slamAy, slamAz, slamTx, slamTy, slamTz, slamHx, slamHy, slamHz;
    public float slamYaw;
    /** Held by somebody's grab (entity id of the holder), -1 = free. */
    public int heldBy = -1;
    /** No fall damage until the next landing. */
    public boolean noFallUntilLanding;
    /** Alternates the hit reaction animation. */
    public boolean reactAlternate;

    // ------------------------------------------------------------------ player-only flags
    public boolean combatMode;

    // ------------------------------------------------------------------ sync
    /** Something the owning player must know changed (state, stun, cooldowns...). */
    public boolean selfDirty = true;
    /** combatMode / blocking changed: tell the trackers. */
    public boolean flagsDirty = true;

    public CombatStateType type() {
        return type;
    }

    public void setType(CombatStateType newType, int duration) {
        boolean wasBlocking = isBlockingVisual();
        this.type = newType;
        this.stateTicks = 0;
        this.stateDuration = duration;
        if (newType != CombatStateType.ATTACKING) {
            this.attack = null;
            this.hitThisAttack.clear();
        }
        selfDirty = true;
        if (wasBlocking != isBlockingVisual()) flagsDirty = true;
    }

    public boolean is(CombatStateType t) {
        return type == t;
    }

    /** True while the entity should be shown in a guard pose. */
    public boolean isBlockingVisual() {
        return type == CombatStateType.BLOCKING || type == CombatStateType.BLOCK_STAGGER;
    }

    /** True when the state machine has nothing running and no reason to keep ticking. */
    public boolean isDormant(long now) {
        if (type != CombatStateType.IDLE || hoverTicks > 0 || knockdownOnLand || bufferedM1 || blockHeld) return false;
        for (long t : dashReadyAt) if (t > now) return false;
        return true;
    }
}
