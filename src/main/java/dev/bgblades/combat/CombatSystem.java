package dev.bgblades.combat;

import dev.bgblades.CombatHooks;
import dev.bgblades.combat.data.AttackDefinition;
import dev.bgblades.combat.state.CombatState;
import dev.bgblades.combat.state.CombatStateType;
import dev.bgblades.combat.state.CombatStates;
import dev.bgblades.config.CombatConfig;
import dev.bgblades.network.NetworkManager;
import dev.bgblades.registry.ModDamageTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import yesman.epicfight.api.forgeevent.BattleModeSustainableEvent;
import yesman.epicfight.gameasset.Animations;
import yesman.epicfight.model.armature.HumanoidArmature;
import yesman.epicfight.world.capabilities.EpicFightCapabilities;
import yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch;

import java.util.UUID;

/**
 * Server-side coordinator: per-entity state machine tick, hit resolution, movement penalties, vanilla
 * damage integration and state sync. Registered on the Forge event bus.
 */
public final class CombatSystem {
    private static final UUID SLOW_MODIFIER_ID = UUID.fromString("6f3b2a71-4c3e-4f0a-9b8e-2b6c1d9a7e15");
    private static final String SLOW_MODIFIER_NAME = "bgblades.slow";
    /** Dev-only hit log for the automated in-game test (JVM property bgblades.autotest). */
    private static final boolean DEBUG_HITS = Boolean.getBoolean("bgblades.autotest");

    // ================================================================== events

    @SubscribeEvent
    public void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.END) LagCompensation.recordTick(event.getServer());
    }

    @SubscribeEvent
    public void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            NetworkManager.sendConfig(player);
            CombatState s = CombatStates.get(player);
            s.flagsDirty = true;
            s.selfDirty = true;
        }
    }

    @SubscribeEvent
    public void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        LagCompensation.forget(event.getEntity().getUUID());
        CombatStates.remove(event.getEntity());
    }

    @SubscribeEvent
    public void onStartTracking(PlayerEvent.StartTracking event) {
        if (event.getTarget() instanceof LivingEntity living && event.getEntity() instanceof ServerPlayer viewer) {
            CombatState s = CombatStates.getOrNull(living);
            if (s != null && (s.combatMode || s.isBlockingVisual())) NetworkManager.sendFlagsTo(viewer, living, s);
        }
    }

    /**
     * Epic Fight puts every new player in its battle mode, where its own combat takes over (and ours is off).
     * While Battlegrounds mode is on we veto that mode: Epic Fight keeps the player in vanilla mode (it
     * remembers the battle mode and restores it by itself when Battlegrounds mode is switched off).
     * Runs on both logical sides, each with its own view of the toggle, so they always agree.
     */
    @SubscribeEvent
    public void onBattleModeSustain(BattleModeSustainableEvent event) {
        Player player = event.getPlayerPatch().getOriginal();
        if (player != null && CombatHooks.isBattlegroundsMode(player)) event.setCanceled(true);
    }

    @SubscribeEvent
    public void onLivingTick(LivingEvent.LivingTickEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide) return;
        CombatState s = CombatStates.getOrNull(entity);
        if (s != null) tickEntity(entity, s);
    }

    /** No fall damage while flagged. */
    @SubscribeEvent
    public void onFall(net.minecraftforge.event.entity.living.LivingFallEvent event) {
        CombatState s = CombatStates.getOrNull(event.getEntity());
        if (s != null && s.noFallUntilLanding) event.setCanceled(true);
    }

    /** Stunned entities cannot jump (players are handled on their own client). */
    @SubscribeEvent
    public void onJump(LivingEvent.LivingJumpEvent event) {
        LivingEntity e = event.getEntity();
        if (CombatHooks.isMovementLocked(e)) {
            Vec3 v = e.getDeltaMovement();
            e.setDeltaMovement(v.x, Math.min(v.y, 0.0), v.z);
        }
    }

    /** Stunned players cannot use vanilla attacks; combat-mode players attack only through M1. */
    @SubscribeEvent
    public void onVanillaAttack(AttackEntityEvent event) {
        Player player = event.getEntity();
        if (player.level().isClientSide) return;
        CombatState s = CombatStates.getOrNull(player);
        if (s != null && (s.type().isIncapacitated() || canUseCombat(player, s) || SrUltimateSystem.isBusy(player) || SrPunishSystem.isBusy(player) || SrRuinSystem.isBusy(player) || SrLegsSystem.isBusy(player) || SrNovaSystem.isBusy(player) || (GenosRushSystem.isBusy(player) || GojoComboSystem.isBusy(player) || GojoPullSystem.isBusy(player) || GojoShotSystem.isBusy(player) || GojoBlueSystem.isBusy(player) || GojoPurpleSystem.isBusy(player) || GojoCounterSystem.isBusy(player)))) event.setCanceled(true);
    }

    /** Vanilla damage: stunned mobs can't hit, dash invulnerability, frontal blocking of non-M1 damage. */
    @SubscribeEvent
    public void onLivingAttack(LivingAttackEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide) return;
        DamageSource source = event.getSource();
        if (ModDamageTypes.isPunch(source)) return;

        if (source.getDirectEntity() instanceof Mob mob) {
            CombatState ms = CombatStates.getOrNull(mob);
            if (ms != null && ms.type().isIncapacitated()) {
                event.setCanceled(true);
                return;
            }
        }
        CombatState s = CombatStates.getOrNull(entity);
        if (s == null) return;
        long now = entity.level().getGameTime();
        if (now < s.invulnerableUntil && source.getEntity() != null) {
            event.setCanceled(true);
            return;
        }
        CombatConfig cfg = CombatConfig.get();
        if (!cfg.blockVanillaDamage || source.is(DamageTypeTags.BYPASSES_SHIELD)) return;
        Vec3 pos = source.getSourcePosition();
        if (pos == null || !BlockSystem.blocks(entity, s, pos)) return;
        HitKind kind = BlockSystem.absorb(entity, s, event.getAmount() >= 6f ? 2 : 1, now);
        LivingEntity attacker = source.getEntity() instanceof LivingEntity l ? l : null;
        NetworkManager.sendHit(attacker, entity, kind, entity.position().add(0, entity.getBbHeight() * 0.6, 0));
        event.setCanceled(true);
    }

    // ================================================================== rules

    public static boolean canUseCombat(Player player, CombatState s) {
        return canUseCombat(player, s, true);
    }

    /** armsNeeded false: everything but the arms (the impale rush can be run with no arms left). */
    public static boolean canUseCombat(Player player, CombatState s, boolean armsNeeded) {
        if (!s.combatMode || !player.isAlive() || player.isSpectator() || player.isSleeping()) return false;
        if (CombatHooks.isEpicFightBattleMode(player)) return false;
        if (armsNeeded ? LimbSystem.cannotFight(player) : LimbSystem.isDowned(player)) return false; // down, or no arms left
        if (SrUltimateSystem.isBusy(player) || SrPunishSystem.isBusy(player) || SrRuinSystem.isBusy(player) || SrLegsSystem.isBusy(player) || SrNovaSystem.isBusy(player) || (GenosRushSystem.isBusy(player) || GojoComboSystem.isBusy(player) || GojoPullSystem.isBusy(player) || GojoShotSystem.isBusy(player) || GojoBlueSystem.isBusy(player) || GojoPurpleSystem.isBusy(player) || GojoCounterSystem.isBusy(player))) return false;   // or of the ultimate being called up, or of its film
        return !CombatConfig.get().requireEmptyHand || player.getMainHandItem().isEmpty();
    }

    /** 0.85: on for every character, off for Default (CharacterSystem). */
    static void setCombatMode(ServerPlayer player, boolean enabled) {
        CombatState s = CombatStates.get(player);
        if (s.combatMode == enabled) return;
        s.combatMode = enabled;
        if (!enabled) {
            s.blockHeld = false;
            s.bufferedM1 = false;
        }
        s.flagsDirty = true;
        s.selfDirty = true;
    }

    // ================================================================== tick

    public static void tickEntity(LivingEntity entity, CombatState s) {
        long now = entity.level().getGameTime();
        CombatConfig cfg = CombatConfig.get();
        s.stateTicks++;

        if (entity instanceof Player p && !canUseCombat(p, s)) {
            s.blockHeld = false;
            if (s.is(CombatStateType.BLOCKING)) s.setType(CombatStateType.IDLE, -1);
        }

        switch (s.type()) {
            case ATTACKING -> M1System.tickAttack(entity, s);
            case DASHING, HITSTUN, BLOCK_STAGGER, GUARD_BROKEN, KNOCKDOWN, ENDLAG -> {
                if (s.stateDuration >= 0 && s.stateTicks >= s.stateDuration) {
                    s.setType(s.is(CombatStateType.BLOCK_STAGGER) && s.blockHeld ? CombatStateType.BLOCKING : CombatStateType.IDLE, -1);
                }
            }
            default -> {
            }
        }

        M1System.tickBuffer(entity, s);
        BlockSystem.tick(entity, s, now);
        tickReactions(entity, s, cfg);
        updateMovementPenalty(entity, s, cfg);

        if (entity instanceof ServerPlayer player) {
            if (s.selfDirty) {
                s.selfDirty = false;
                NetworkManager.sendSelfState(player, s);
            }
            if (s.flagsDirty) {
                s.flagsDirty = false;
                NetworkManager.sendFlags(player, s);
            }
        }
    }

    private static void tickReactions(LivingEntity entity, CombatState s, CombatConfig cfg) {
        if (s.hoverTicks > 0) {
            s.hoverTicks--;
            if (!(entity instanceof Player)) {
                Vec3 v = entity.getDeltaMovement();
                if (v.y < -0.04) setVelocity(entity, new Vec3(v.x, -0.04, v.z));
            }
        }
        if (s.knockdownOnLand) {
            s.knockdownArmTicks++;
            if (s.knockdownArmTicks > 3 && entity.onGround()) {
                s.knockdownOnLand = false;
                s.setType(CombatStateType.KNOCKDOWN, cfg.knockdownTicks);
                if (entity instanceof Player) NetworkManager.sendAction(entity, CombatAction.KNOCKDOWN_GETUP, -1);
            } else if (s.knockdownArmTicks > 80) {
                s.knockdownOnLand = false;
            }
        }
        if (s.type().isIncapacitated() && entity instanceof Mob mob) mob.getNavigation().stop();
        if (s.is(CombatStateType.KNOCKDOWN) && s.fallOnLanding && entity.onGround() && s.stateTicks > 2) {
            // blown away (4th M1, Explosive Punch) and just landed: it falls to the ground here, lies down and gets up
            s.fallOnLanding = false;
            s.setType(CombatStateType.KNOCKDOWN, s.fallTicks > 0 ? s.fallTicks : CombatConfig.get().blastKnockdownTicks);
            if (entity instanceof Player) NetworkManager.sendAction(entity, CombatAction.KNOCKDOWN_FALL, -1);
            else playKnockdown(entity);
            // the body hitting the ground: dust, cracks and a thud for everybody around (unless the move says not)
            if (!s.quietLanding) NetworkManager.sendHit(null, entity, HitKind.GROUND_SLAM, entity.position(), null);
            s.quietLanding = false;
        }
        if (s.is(CombatStateType.KNOCKDOWN) && !(entity instanceof Player)) {
            // lying on the ground: no sliding (neither from velocity nor from the root motion of the knockdown
            // animation). A target blown away (4th M1) is pinned only once it has landed; players are pinned by
            // their own client
            if (Double.isNaN(s.knockdownX) && !s.fallOnLanding && entity.onGround()) {
                s.knockdownX = entity.getX();
                s.knockdownZ = entity.getZ();
            }
            if (!Double.isNaN(s.knockdownX)) {
                Vec3 v = entity.getDeltaMovement();
                if (v.x != 0.0 || v.z != 0.0) {
                    entity.setDeltaMovement(0.0, Math.min(v.y, 0.0), 0.0);
                    entity.hurtMarked = true;
                }
                double dx = entity.getX() - s.knockdownX, dz = entity.getZ() - s.knockdownZ;
                if (dx * dx + dz * dz > 4.0) {
                    // moved far in one go: a teleport (command, ender pearl...), not a slide - lie down there
                    s.knockdownX = entity.getX();
                    s.knockdownZ = entity.getZ();
                } else if (dx != 0.0 || dz != 0.0) {
                    entity.setPos(s.knockdownX, entity.getY(), s.knockdownZ);
                }
            }
        } else if (!Double.isNaN(s.knockdownX)) {
            s.knockdownX = Double.NaN;
            s.knockdownZ = Double.NaN;
        }
    }

    private static void updateMovementPenalty(LivingEntity entity, CombatState s, CombatConfig cfg) {
        float penalty = switch (s.type()) {
            case BLOCKING, BLOCK_STAGGER -> cfg.blockingSpeedPenalty;
            case HITSTUN, GUARD_BROKEN -> cfg.stunSpeedPenalty;
            case KNOCKDOWN -> 0.95f;
            case ATTACKING -> cfg.attackSpeedPenalty;
            default -> 0f;
        };
        AttributeInstance speed = entity.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null) return;
        AttributeModifier current = speed.getModifier(SLOW_MODIFIER_ID);
        double wanted = -Mth.clamp(penalty, 0f, 1f);
        if (current != null && Math.abs(current.getAmount() - wanted) < 1.0E-4) return;
        if (current != null) speed.removeModifier(SLOW_MODIFIER_ID);
        if (penalty > 0f) {
            speed.addTransientModifier(new AttributeModifier(SLOW_MODIFIER_ID, SLOW_MODIFIER_NAME, wanted, AttributeModifier.Operation.MULTIPLY_TOTAL));
        }
    }

    // ================================================================== hits

    public static void applyHit(LivingEntity attacker, LivingEntity target, AttackDefinition def, float damage) {
        applyHit(attacker, target, def, damage, 0);
    }

    /** One cut landing (window = which cut of the attack: the cross slash has two). */
    public static void applyHit(LivingEntity attacker, LivingEntity target, AttackDefinition def, float damage, int window) {
        CombatConfig cfg = CombatConfig.get();
        CombatState ts = CombatStates.get(target);
        long now = target.level().getGameTime();
        if (now < ts.invulnerableUntil) return;
        if (ts.is(CombatStateType.KNOCKDOWN)) return; // downed: cannot be comboed until back on its feet
        Vec3 hitPos = target.position().add(0, target.getBbHeight() * 0.6, 0);
        CombatAction action = def.action();

        if (BlockSystem.blocks(target, ts, attacker.position())) {
            CharacterSystem.fought(attacker, target);
            HitKind kind = BlockSystem.absorb(target, ts, action.isFinisher() ? 2 : 1, now);
            if (cfg.blockChipDamage > 0f) {
                target.invulnerableTime = 0;
                target.hurt(ModDamageTypes.punch(attacker), damage * cfg.blockChipDamage);
            }
            pushAway(attacker, target, 0.12, 0.0);
            NetworkManager.sendHit(attacker, target, kind, hitPos, null, action, window);
            return;
        }

        target.invulnerableTime = 0; // vanilla i-frames would eat fast combos
        boolean damaged = target.hurt(ModDamageTypes.punch(attacker), damage);
        if (!damaged || !target.isAlive()) {
            if (damaged) NetworkManager.sendHit(attacker, target, action.isFinisher() ? HitKind.FINISHER : HitKind.HIT, hitPos, null, action, window);
            return;
        }
        ts.bufferedM1 = false;
        // part of the damage goes to the limb the attacker aimed at (it may be cut off)
        LimbSystem.onCombatHit(attacker, target, damage, action.isFinisher());
        if (LimbSystem.isDowned(target)) {
            // already on the ground: no reaction, no knockback - just the cut
            NetworkManager.sendHit(attacker, target, HitKind.HIT, hitPos, null, action, window);
            return;
        }
        double kbScale = 1.0 - Mth.clamp(target.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE), 0.0, 1.0);

        HitKind kind;
        CombatAction reaction = null;
        switch (action) {
            case SR_M1_1, SR_M1_2, SR_M1_3, SR_M1_4, GOJO_M1_1, GOJO_M1_2, GOJO_M1_3, GOJO_M1_4, GOJO_M1_4_AIR, IGRIS_M1_1, IGRIS_M1_2, IGRIS_M1_3, IGRIS_M1_4, MUICHIRO_M1_1, MUICHIRO_M1_2, MUICHIRO_M1_3, MUICHIRO_M1_4, GENOS_M1_1, GENOS_M1_2, GENOS_M1_3, GENOS_M1_4 -> {
                // 0.67: the one he has hold of goes where the video has it (AkazaM1.hold), one clip for the whole M1; the
                // others caught by the blow are stunned and pushed
                boolean last = AkazaM1.isLast(action, window), had = AkazaM1.holds(attacker, target, action);
                boolean held = AkazaM1.take(attacker, target, action);
                if (action == CombatAction.GOJO_M1_4 || action == CombatAction.MUICHIRO_M1_4 || action == CombatAction.GENOS_M1_4 || action == CombatAction.SR_M1_4 && last) AkazaM1.caught(attacker, target);
                kind = last ? HitKind.FINISHER : HitKind.HIT;
                ts.setType(CombatStateType.HITSTUN, last ? AkazaM1.LAST_STUN : action == CombatAction.IGRIS_M1_3 || action == CombatAction.GENOS_M1_3 ? cfg.m1Hitstun + 4 : cfg.m1Hitstun);
                if (action.isMuichiroM1()) ts.setType(CombatStateType.HITSTUN, (last ? AkazaM1.LAST_STUN : cfg.m1Hitstun) + AkazaM1.LEAD); // (0.147: his fourth comes later)
                ts.blockHeld = false;
                if (action == CombatAction.GOJO_M1_4_AIR || action == CombatAction.IGRIS_M1_4) {
                    // 0.87: everyone under the heel goes down (but what nothing can move)
                    reaction = AkazaM1.reaction(action);
                    if (kbScale > 0.1) AkazaM1.smash(target, action == CombatAction.IGRIS_M1_4 ? AkazaM1.DOWN : AkazaM1.HEEL_DOWN);
                }
                // 0.140: Akaza's last straight throws all it hits, a moment later (AkazaM1.fling)
                else if (action == CombatAction.SR_M1_4 && last) reaction = CombatAction.SR_M1_V5;
                else if (held) reaction = window == 0 ? AkazaM1.reaction(action) : had ? null : action.stunReaction(window);
                else {
                    reaction = action == CombatAction.GOJO_M1_4 || action == CombatAction.MUICHIRO_M1_4 || action == CombatAction.GENOS_M1_4 ? AkazaM1.reaction(action) : action.stunReaction(window);
                    // (0.84: Gojo's kick throws all it catches, a moment later: AkazaM1.fling)
                    if (action != CombatAction.GOJO_M1_4 && action != CombatAction.MUICHIRO_M1_4 && action != CombatAction.GENOS_M1_4) pushAway(attacker, target, (last ? 0.9 : action == CombatAction.IGRIS_M1_3 || action == CombatAction.GENOS_M1_3 ? 0.5 : cfg.m1SmallPush) * kbScale, 0.0);
                }
                playReaction(target, reaction);
            }
            default -> {
                // a normal hit stuns: the target plays the stun animation of this hit (head, ribs, stomach, dizzy)
                kind = HitKind.HIT;
                reaction = action.stunReaction(window);
                ts.setType(CombatStateType.HITSTUN, action.isDashPunch() ? cfg.dashSlashStunTicks + (action == CombatAction.MUICHIRO_DASH_SLASH ? AkazaM1.LEAD : 0) : cfg.m1Hitstun);
                ts.blockHeld = false;
                boolean aerial = !target.onGround();
                if (action == CombatAction.MUICHIRO_DASH_SLASH) setVelocity(target, Vec3.ZERO); // (0.175: it stays on the blade; thrown back later: DashSystem.muichiro)
                else if (aerial) {
                    ts.hoverTicks = cfg.airHoverTicks;
                    ts.selfDirty = true;
                    Vec3 v = target.getDeltaMovement();
                    setVelocity(target, new Vec3(v.x * 0.3, Math.max(v.y, 0.12), v.z * 0.3));
                    pushAway(attacker, target, cfg.m1SmallPush * 0.5 * kbScale, 0.12);
                } else {
                    pushAway(attacker, target, (action.isDashPunch() ? 0.34
                            : cfg.m1SmallPush) * kbScale, 0.0);
                }
                playReaction(target, reaction);
            }
        }
        if (DEBUG_HITS) {
            dev.bgblades.BGBlades.LOGGER.info("[autotest] server hit {} on {} kind={} dmg={} tick={} pos={} vel={} state={}",
                    action, target.getType().toShortString(), kind, damage, CombatStates.get(attacker).stateTicks,
                    target.position(), target.getDeltaMovement(), ts.type());
        }
        if (target instanceof Mob mob && ts.type().isIncapacitated()) MobControl.hold(mob); // no punches while stunned
        NetworkManager.sendHit(attacker, target, kind, hitPos, reaction, action, window);
    }

    /**
     * A secondary hit (somebody caught by a sweeping blow):
     * damage, pushed along dir, stunned with a stun animation. Respects the block like any hit.
     */
    public static void stunHit(LivingEntity attacker, LivingEntity target, float damage, int stunTicks, Vec3 dir,
                               double horizontal, double vertical, CombatAction reaction) {
        CombatState ts = CombatStates.get(target);
        long now = target.level().getGameTime();
        if (now < ts.invulnerableUntil || ts.is(CombatStateType.KNOCKDOWN)) return;
        Vec3 hitPos = target.position().add(0, target.getBbHeight() * 0.6, 0);
        if (BlockSystem.blocks(target, ts, attacker.position())) {
            CharacterSystem.fought(attacker, target);
            HitKind kind = BlockSystem.absorb(target, ts, 2, now);
            pushAway(attacker, target, 0.2, 0.0);
            NetworkManager.sendHit(attacker, target, kind, hitPos);
            return;
        }
        target.invulnerableTime = 0;
        boolean damaged = target.hurt(ModDamageTypes.punch(attacker), damage);
        if (!damaged || !target.isAlive()) {
            if (damaged) NetworkManager.sendHit(attacker, target, HitKind.HIT, hitPos);
            return;
        }
        double kbScale = 1.0 - Mth.clamp(target.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE), 0.0, 1.0);
        ts.setType(CombatStateType.HITSTUN, stunTicks);
        ts.bufferedM1 = false;
        ts.blockHeld = false;
        setVelocity(target, new Vec3(dir.x * horizontal * kbScale, vertical, dir.z * horizontal * kbScale));
        playReaction(target, reaction);
        if (DEBUG_HITS) dev.bgblades.BGBlades.LOGGER.info("[autotest] server stunHit {} on {} dmg={} pos={}", reaction,
                target.getType().toShortString(), damage, target.position());
        NetworkManager.sendHit(attacker, target, HitKind.HIT, hitPos, reaction);
    }

    /** Humanoid mobs: the stun animation of the hit, through Epic Fight's server (players: client side). */
    public static void playReaction(LivingEntity target, CombatAction reaction) {
        if (target instanceof Player || reaction == null) return;
        LivingEntityPatch<?> patch = EpicFightCapabilities.getEntityPatch(target, LivingEntityPatch.class);
        var anim = dev.bgblades.animation.BGAnimations.get(reaction);
        if (patch != null && anim != null && patch.getArmature() instanceof HumanoidArmature) {
            if (reaction.isMuichiroVictim()) patch.playAnimation(anim, 0.0F); // (0.176: the clients begin it themselves, as the blade touches it)
            else patch.playAnimationSynchronized(anim, 0.0F);
        }
    }

    /**
     * An ability's reaction on whoever it hits: on mobs through Epic Fight (as {@link #playReaction}), on players
     * through our own animations, on every client (the player hit included).
     */
    public static void playAbilityReaction(LivingEntity target, CombatAction reaction) {
        if (target instanceof Player) {
            if (reaction != null) NetworkManager.sendAction(target, reaction, -1);
        } else {
            playReaction(target, reaction);
        }
    }

    public static void playKnockdown(LivingEntity target) {
        if (target instanceof Player) return;
        LivingEntityPatch<?> patch = EpicFightCapabilities.getEntityPatch(target, LivingEntityPatch.class);
        if (patch != null && patch.getArmature() instanceof HumanoidArmature) {
            patch.playAnimationSynchronized(Animations.BIPED_KNOCKDOWN, 0.0F);
        }
    }

    static void pushAway(LivingEntity attacker, LivingEntity target, double horizontal, double vertical) {
        float rad = (attacker instanceof Player ? attacker.getYRot() : attacker.getYHeadRot()) * Mth.DEG_TO_RAD;
        Vec3 dir = new Vec3(-Mth.sin(rad), 0, Mth.cos(rad));
        Vec3 v = target.getDeltaMovement();
        double y = vertical != 0.0 ? vertical : Math.min(v.y, 0.0);
        setVelocity(target, new Vec3(dir.x * horizontal, y, dir.z * horizontal));
    }

    /**
     * Sets a target's speed. Mobs fly it under MobControl with their AI off (Epic Fight's attack animations would
     * cancel it, and a mob with no AI does not move by itself).
     */
    static void setVelocity(LivingEntity target, Vec3 v) {
        if (GojoShotSystem.safe(target) || GojoBlueSystem.safe(target) || GojoPurpleSystem.safe(target)) return; // (0.163)
        AkazaM1.release(target);
        if (target instanceof Mob mob) {
            MobControl.launch(mob, v);
        } else {
            target.setDeltaMovement(v);
            target.hurtMarked = true;
        }
    }
}
