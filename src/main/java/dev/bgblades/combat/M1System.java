package dev.bgblades.combat;

import dev.bgblades.combat.data.AttackDefinition;
import dev.bgblades.combat.state.CombatState;
import dev.bgblades.combat.state.CombatStateType;
import dev.bgblades.combat.state.CombatStates;
import dev.bgblades.config.CombatConfig;
import dev.bgblades.network.NetworkManager;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

/** 4-hit M1 combo with chain windows, input buffer, combo reset and finisher endlag. */
public final class M1System {
    private static final int BUFFER_TICKS = 4;
    private static final boolean DEBUG = Boolean.getBoolean("bgblades.autotest");

    private M1System() {}

    public static void request(ServerPlayer player, int seq, boolean airborne, boolean jumpHeld) {
        CombatState s = CombatStates.get(player);
        if (DEBUG) dev.bgblades.BGBlades.LOGGER.info("[autotest] server M1 request seq={} airborne={} jump={} onGround={} state={} t={} pos={}",
                seq, airborne, jumpHeld, player.onGround(), s.type(), s.stateTicks, player.position());
        if (!CharacterSystem.of(player).strikes() || !CombatSystem.canUseCombat(player, s) || SrBarrageSystem.isBusy(player) || SrRushSystem.isBusy(player) || SrCompassSystem.isBusy(player) || SrDragonSystem.isBusy(player) || SrAirSystem.isBusy(player)) {
            NetworkManager.sendReject(player, seq);
            return;
        }
        // 0.87: as his client saw it: here his jump may arrive a tick after the click (it only picks which fourth M1, same damage)
        if (tryStart(player, s, seq, airborne, jumpHeld)) return;
        if (PlayerStateManager.canBufferM1(s.type())) {
            s.bufferedM1 = true;
            s.bufferedSeq = seq;
            s.bufferedAirborne = airborne;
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
        CombatAction action = CombatAction.m1(index, CharacterSystem.of(entity), airborne);
        AttackDefinition def = AttackDefinition.of(action);
        s.setType(CombatStateType.ATTACKING, def.totalTicks());
        s.attack = def;
        s.hitThisAttack.clear();
        s.bufferedM1 = false;
        s.lastSeq = seq;
        s.nextComboIndex = (index + 1) % 4;
        s.lastAttackTime = now + def.comboTicks() + cfg.comboResetTicks;
        NetworkManager.sendAction(entity, action, seq);
        if (DEBUG) dev.bgblades.BGBlades.LOGGER.info("[autotest] server start {} pos={}", action, entity.position());
        return true;
    }

    static void tickAttack(LivingEntity attacker, CombatState s) {
        AttackDefinition def = s.attack;
        if (def == null) {
            s.setType(CombatStateType.IDLE, -1);
            return;
        }
        int t = s.stateTicks;
        boolean akaza = AkazaM1.is(def.action());
        if (akaza) AkazaM1.hold(attacker, def.action(), t);
        if (def.action() == CombatAction.GOJO_M1_4 && t == AkazaM1.FLING) AkazaM1.fling(attacker);
        if (def.action() == CombatAction.SR_M1_4 && t >= AkazaM1.SR_FLING || def.action() == CombatAction.MUICHIRO_M1_4 && t >= AkazaM1.U_FLING || def.action() == CombatAction.GENOS_M1_4 && t >= AkazaM1.G_FLING) AkazaM1.fling(attacker);
        if (def.action() == CombatAction.MUICHIRO_DASH_SLASH) DashSystem.muichiro(attacker, s, t);
        AttackDefinition.HitWindow[] hits = def.hits();
        for (int w = 0; w < hits.length; w++) {
            AttackDefinition.HitWindow hit = hits[w];
            if (t < hit.start() || t >= hit.end()) continue;
            if (DEBUG) {
                HitboxSystem.OrientedBox box = HitboxSystem.build(attacker, def);
                dev.bgblades.BGBlades.LOGGER.info("[autotest] server window {} t={} attacker={} box={} targets={}", def.action(), t,
                        attacker.position(), box.broadPhase(), HitboxSystem.findTargets(attacker, def).size());
            }
            for (LivingEntity target : akaza ? AkazaM1.targets(attacker, def.action(), w) : HitboxSystem.findTargets(attacker, def)) {
                // once per target PER WINDOW: the two punches of the 3rd M1 each land separately
                if (s.hitThisAttack.add(target.getId() * 16 + w)) CombatSystem.applyHit(attacker, target, def, hit.damage(), w);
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
