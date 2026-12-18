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
        if (!CombatSystem.canUseCombat(player, s) || SrBarrageSystem.isBusy(player) || SrRushSystem.isBusy(player)) {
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
        CombatAction action = CombatAction.attackFor(index, airborne, jumpHeld).forCharacter(CharacterSystem.of(entity));
        AttackDefinition def = AttackDefinition.of(action, LimbSystem.remainingArm(entity) >= 0);
        s.setType(CombatStateType.ATTACKING, def.totalTicks());
        s.attack = def;
        s.hitThisAttack.clear();
        s.bufferedM1 = false;
        s.lastSeq = seq;
        s.nextComboIndex = (index + 1) % 4;
        s.lastAttackTime = now + def.totalTicks() + cfg.comboResetTicks;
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
        AttackDefinition.HitWindow[] hits = def.hits();
        for (int w = 0; w < hits.length; w++) {
            AttackDefinition.HitWindow hit = hits[w];
            if (t < hit.start() || t >= hit.end()) continue;
            if (DEBUG) {
                HitboxSystem.OrientedBox box = HitboxSystem.build(attacker, def);
                dev.bgblades.BGBlades.LOGGER.info("[autotest] server window {} t={} attacker={} box={} targets={}", def.action(), t,
                        attacker.position(), box.broadPhase(), HitboxSystem.findTargets(attacker, def).size());
            }
            for (LivingEntity target : KryosM1.is(def.action()) ? KryosM1.targets(attacker, def.action(), t)
                    : SeiranM1.is(def.action()) ? SeiranM1.targets(attacker, def.action(), w) : HitboxSystem.findTargets(attacker, def)) {
                // once per target PER WINDOW: the two punches of the 3rd M1 each land separately
                if (s.hitThisAttack.add(target.getId() * 16 + w)) CombatSystem.applyHit(attacker, target, def, damageFor(attacker, target, def, hit.damage()), w);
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

    /** Malakor's M1s (and his flying kick in the air): a fixed share of the target's life bar. */
    private static float damageFor(LivingEntity attacker, LivingEntity target, AttackDefinition def, float base) {
        CombatAction act = def.action();
        if (CharacterSystem.of(attacker) != CharacterType.MALAKOR || act == CombatAction.MK_DASH_X || act == CombatAction.DASH_SLASH) return base;
        return target.getMaxHealth() * CombatConfig.get().mkM1DamagePercent / 100f;
    }
}
