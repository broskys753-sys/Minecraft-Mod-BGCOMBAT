package dev.bgcombat.combat;

import dev.bgcombat.combat.data.AttackDefinition;
import dev.bgcombat.combat.state.CombatState;
import dev.bgcombat.combat.state.CombatStateType;
import dev.bgcombat.config.CombatConfig;
import dev.bgcombat.network.NetworkManager;
import net.minecraft.entity.LivingEntity;
import net.minecraft.server.network.ServerPlayerEntity;

import java.util.List;

/**
 * M1 combo: 4 hits, chained inside each hit's chain window, reset after {@code comboResetTicks}
 * without attacking. The 4th hit is a finisher (knockback / uppercut with jump held / downslam in the air)
 * followed by an endlag.
 */
public final class M1System {
    /** How long (ticks) an early M1 input is kept before being dropped. */
    private static final int BUFFER_TICKS = 4;

    private M1System() {}

    /** Network entry point: a player pressed M1. */
    public static void request(ServerPlayerEntity player, int seq, boolean airborne, boolean jumpHeld) {
        CombatState s = NetworkManager.state(player);
        if (!CombatSystem.canUseCombat(player, s)) {
            NetworkManager.sendReject(player, seq);
            return;
        }
        // Trust the client's "airborne" only if it is plausible (the server also tracks onGround).
        boolean air = airborne && !player.isOnGround() || !player.isOnGround() && player.fallDistance > 0.2f;
        if (tryStart(player, s, seq, air, jumpHeld)) return;
        if (PlayerStateManager.canBufferM1(s.type())) {
            s.bufferedM1 = true;
            s.bufferedSeq = seq;
            s.bufferedAirborne = air;
            s.bufferedJump = jumpHeld;
            s.bufferAge = 0;
        } else {
            NetworkManager.sendReject(player, seq);
        }
    }

    /** Called every tick by CombatSystem to execute a buffered input. */
    static void tickBuffer(LivingEntity entity, CombatState s) {
        if (!s.bufferedM1) return;
        if (tryStart(entity, s, s.bufferedSeq, s.bufferedAirborne, s.bufferedJump)) {
            s.bufferedM1 = false;
            return;
        }
        if (++s.bufferAge > BUFFER_TICKS || !PlayerStateManager.canBufferM1(s.type())) {
            s.bufferedM1 = false;
            if (entity instanceof ServerPlayerEntity p) NetworkManager.sendReject(p, s.bufferedSeq);
        }
    }

    private static boolean tryStart(LivingEntity entity, CombatState s, int seq, boolean airborne, boolean jumpHeld) {
        if (!PlayerStateManager.canStartM1(s.type(), s.stateTicks, s.attack)) return false;
        long now = entity.getWorld().getTime();
        CombatConfig cfg = CombatConfig.get();

        // Combo reset: too long since the last attack ended.
        if (now > s.lastAttackTime) s.nextComboIndex = 0;

        int index = s.nextComboIndex;
        CombatAction action = CombatAction.attackFor(index, airborne, jumpHeld);
        AttackDefinition def = AttackDefinition.of(action);

        s.setType(CombatStateType.ATTACKING, def.totalTicks());
        s.attack = def;
        s.hitThisAttack.clear();
        s.bufferedM1 = false;
        s.lastSeq = seq;
        s.nextComboIndex = (index + 1) % 4;
        // lastAttackTime stores the moment the combo expires
        s.lastAttackTime = now + def.totalTicks() + cfg.comboResetTicks;

        NetworkManager.sendAction(entity, action, seq);
        return true;
    }

    /** Ticked while ATTACKING: runs the hitbox during the active frames, then ends the attack. */
    static void tickAttack(LivingEntity attacker, CombatState s) {
        AttackDefinition def = s.attack;
        if (def == null) {
            s.setType(CombatStateType.IDLE, -1);
            return;
        }
        int t = s.stateTicks;
        if (t >= def.activeStart() && t < def.activeEnd()) {
            List<LivingEntity> targets = HitboxSystem.findTargets(attacker, def);
            for (LivingEntity target : targets) {
                if (s.hitThisAttack.add(target.getId())) {
                    CombatSystem.applyHit(attacker, target, def);
                }
            }
        }
        if (t >= def.totalTicks()) {
            if (def.action().isFinisher()) {
                s.setType(CombatStateType.ENDLAG, CombatConfig.get().comboEndlagTicks);
                s.nextComboIndex = 0;
            } else {
                s.setType(CombatStateType.IDLE, -1);
            }
        }
    }
}
