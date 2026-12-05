package dev.bgcombat.combat;

import dev.bgcombat.combat.data.AttackDefinition;
import dev.bgcombat.combat.state.CombatState;
import dev.bgcombat.combat.state.CombatStateType;
import dev.bgcombat.combat.state.CombatStates;
import dev.bgcombat.config.CombatConfig;
import dev.bgcombat.network.NetworkManager;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

/** 4-hit M1 combo with chain windows, input buffer, combo reset and finisher endlag. */
public final class M1System {
    private static final int BUFFER_TICKS = 4;
    private static final boolean DEBUG = Boolean.getBoolean("bgcombat.autotest");

    private M1System() {}

    public static void request(ServerPlayer player, int seq, boolean airborne, boolean jumpHeld) {
        CombatState s = CombatStates.get(player);
        if (DEBUG) dev.bgcombat.BGCombat.LOGGER.info("[autotest] server M1 request seq={} airborne={} jump={} onGround={} state={} t={} pos={}",
                seq, airborne, jumpHeld, player.onGround(), s.type(), s.stateTicks, player.position());
        if (!CombatSystem.canUseCombat(player, s)) {
            NetworkManager.sendReject(player, seq);
            return;
        }
        boolean air = !player.onGround() && (airborne || player.fallDistance > 0.2f);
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

    static void tickBuffer(LivingEntity entity, CombatState s) {
        if (!s.bufferedM1) return;
        if (tryStart(entity, s, s.bufferedSeq, s.bufferedAirborne, s.bufferedJump)) {
            s.bufferedM1 = false;
            return;
        }
        if (++s.bufferAge > BUFFER_TICKS || !PlayerStateManager.canBufferM1(s.type())) {
            s.bufferedM1 = false;
            if (entity instanceof ServerPlayer p) NetworkManager.sendReject(p, s.bufferedSeq);
        }
    }

    private static boolean tryStart(LivingEntity entity, CombatState s, int seq, boolean airborne, boolean jumpHeld) {
        if (!PlayerStateManager.canStartM1(s.type(), s.stateTicks, s.attack)) return false;
        long now = entity.level().getGameTime();
        CombatConfig cfg = CombatConfig.get();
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
        s.lastAttackTime = now + def.totalTicks() + cfg.comboResetTicks;
        NetworkManager.sendAction(entity, action, seq);
        if (DEBUG) dev.bgcombat.BGCombat.LOGGER.info("[autotest] server start {} pos={}", action, entity.position());
        return true;
    }

    static void tickAttack(LivingEntity attacker, CombatState s) {
        AttackDefinition def = s.attack;
        if (def == null) {
            s.setType(CombatStateType.IDLE, -1);
            return;
        }
        int t = s.stateTicks;
        AttackDefinition.HitWindow[] hits = def.hits();
        for (int w = 0; w < hits.length; w++) {
            AttackDefinition.HitWindow hit = hits[w];
            if (t < hit.start() || t >= hit.end()) continue;
            if (DEBUG) {
                HitboxSystem.OrientedBox box = HitboxSystem.build(attacker, def);
                dev.bgcombat.BGCombat.LOGGER.info("[autotest] server window {} t={} attacker={} box={} targets={}", def.action(), t,
                        attacker.position(), box.broadPhase(), HitboxSystem.findTargets(attacker, def).size());
            }
            for (LivingEntity target : HitboxSystem.findTargets(attacker, def)) {
                // once per target PER WINDOW: the two punches of the 3rd M1 each land separately
                if (s.hitThisAttack.add(target.getId() * 4 + w)) CombatSystem.applyHit(attacker, target, def, hit.damage());
            }
        }
        if (def.action() == CombatAction.ABILITY_EXPLOSIVE_PUNCH && t == hits[0].end() - 1) {
            CombatSystem.explosionSplash(attacker, s); // the blast hits everybody else around the fist
            LaunchSystem.blastBlocksInFront(attacker, CombatConfig.get()); // ...and breaks the blocks in front (not below)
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
