package dev.bgcombat.combat;

import dev.bgcombat.CombatHooks;
import dev.bgcombat.combat.data.AttackDefinition;
import dev.bgcombat.combat.state.CombatState;
import dev.bgcombat.combat.state.CombatStateType;
import dev.bgcombat.combat.state.CombatStates;
import dev.bgcombat.config.CombatConfig;
import dev.bgcombat.network.NetworkManager;
import dev.bgcombat.registry.ModDamageTypes;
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
    private static final String SLOW_MODIFIER_NAME = "bgcombat.slow";
    /** Dev-only hit log for the automated in-game test (JVM property bgcombat.autotest). */
    private static final boolean DEBUG_HITS = Boolean.getBoolean("bgcombat.autotest");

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
            s.combatMode = CombatConfig.get().combatModeDefaultOn;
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

    /** No fall damage from the Explosive Sky Grab's heights (the player, and the target until it lands). */
    @SubscribeEvent
    public void onFall(net.minecraftforge.event.entity.living.LivingFallEvent event) {
        CombatState s = CombatStates.getOrNull(event.getEntity());
        if (s != null && (s.noFallUntilLanding || s.heldBy >= 0)) event.setCanceled(true);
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
        if (s != null && (s.type().isIncapacitated() || canUseCombat(player, s))) event.setCanceled(true);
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
        if (!s.combatMode || !player.isAlive() || player.isSpectator() || player.isSleeping()) return false;
        if (CombatHooks.isEpicFightBattleMode(player)) return false;
        return !CombatConfig.get().requireEmptyHand || player.getMainHandItem().isEmpty();
    }

    public static void setCombatMode(ServerPlayer player, boolean enabled) {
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

        SkyGrabSystem.tick(entity, s, cfg);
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
                if (v.y < -0.04) {
                    entity.setDeltaMovement(v.x, -0.04, v.z);
                    entity.hurtMarked = true;
                }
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
        if (s.is(CombatStateType.KNOCKDOWN) && LaunchSystem.isLaunching(s)) LaunchSystem.tick(entity, s, cfg);
        else if (!s.is(CombatStateType.KNOCKDOWN)) s.launchRemaining = 0;
        if (s.is(CombatStateType.KNOCKDOWN) && s.fallOnLanding && !LaunchSystem.isLaunching(s) && entity.onGround() && s.stateTicks > 2) {
            // blown away (4th M1, Explosive Punch) and just landed: it falls to the ground here, lies down and gets up
            s.fallOnLanding = false;
            s.setType(CombatStateType.KNOCKDOWN, s.fallTicks > 0 ? s.fallTicks : CombatConfig.get().blastKnockdownTicks);
            if (entity instanceof Player) NetworkManager.sendAction(entity, CombatAction.KNOCKDOWN_FALL, -1);
            else playKnockdown(entity);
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
        CombatConfig cfg = CombatConfig.get();
        CombatState ts = CombatStates.get(target);
        long now = target.level().getGameTime();
        if (now < ts.invulnerableUntil) return;
        if (ts.is(CombatStateType.KNOCKDOWN)) return; // downed: cannot be comboed until back on its feet
        Vec3 hitPos = target.position().add(0, target.getBbHeight() * 0.6, 0);
        CombatAction action = def.action();

        if (BlockSystem.blocks(target, ts, attacker.position())) {
            HitKind kind = BlockSystem.absorb(target, ts, action.isAbility() ? 3 : action.isFinisher() ? 2 : 1, now);
            if (cfg.blockChipDamage > 0f) {
                target.invulnerableTime = 0;
                target.hurt(ModDamageTypes.punch(attacker), damage * cfg.blockChipDamage);
            }
            pushAway(attacker, target, 0.12, 0.0);
            NetworkManager.sendHit(attacker, target, kind, hitPos);
            return;
        }

        target.invulnerableTime = 0; // vanilla i-frames would eat fast combos
        boolean damaged = target.hurt(ModDamageTypes.punch(attacker), damage);
        if (!damaged || !target.isAlive()) {
            if (damaged) NetworkManager.sendHit(attacker, target, action.isFinisher() ? HitKind.FINISHER : HitKind.HIT, hitPos);
            return;
        }
        ts.bufferedM1 = false;
        double kbScale = 1.0 - Mth.clamp(target.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE), 0.0, 1.0);

        HitKind kind;
        CombatAction reaction = null;
        switch (action) {
            case M1_4 -> {
                // charged straight: the explosion blows the target away (visual only on the client, no blocks broken)
                // ...and falls: knocked down while flying, it lies where it lands (pinned from the landing on)
                kind = HitKind.FINISHER;
                ts.setType(CombatStateType.KNOCKDOWN, cfg.blastKnockdownTicks);
                ts.knockdownX = Double.NaN;
                ts.knockdownZ = Double.NaN;
                ts.knockdownOnLand = false;
                ts.hoverTicks = 0;
                ts.bufferedM1 = false;
                ts.blockHeld = false;
                ts.fallOnLanding = true; // the knockdown animation starts on landing: its root motion would stop the flight
                ts.fallTicks = cfg.blastKnockdownTicks;
                pushAway(attacker, target, cfg.blastKnockbackHorizontal * kbScale, cfg.blastKnockbackVertical);
            }
            case SKY_UPPERCUT -> {
                // Explosive Sky Grab, phase 1: straight up ~15 blocks, stunned in the air (KNOCKDOWN)
                kind = HitKind.HIT;
                reaction = CombatAction.SKY_LAUNCHED;
                ts.knockdownOnLand = false;
                ts.hoverTicks = 0;
                SkyGrabSystem.onUppercutHit(attacker, target, ts);
            }
            case ABILITY_EXPLOSIVE_PUNCH -> {
                // mega punch: stunned for the whole flight (KNOCKDOWN = no attack, ability, dash or block), launched
                // ~10 blocks through breakable walls (LaunchSystem), falls on landing and stays down, then gets up
                kind = HitKind.MEGA_BLAST;
                ts.setType(CombatStateType.KNOCKDOWN, 200); // flight; replaced by the ground time on landing
                ts.knockdownX = Double.NaN;
                ts.knockdownZ = Double.NaN;
                ts.knockdownOnLand = false;
                ts.hoverTicks = 0;
                ts.bufferedM1 = false;
                ts.blockHeld = false;
                ts.fallOnLanding = true;
                ts.fallTicks = cfg.explosivePunchGroundTicks;
                LaunchSystem.launch(attacker, target, ts, cfg, kbScale);
                playFlying(target);
            }
            case M1_4_AIR_KICK -> {
                // flying kick: the target goes down WHERE IT IS (no horizontal knockback), lies, then gets up
                kind = HitKind.KNOCKDOWN;
                knockDownInPlace(target, ts, cfg);
            }
            default -> {
                // a normal hit stuns: the target plays the stun animation of this hit (head, ribs, stomach, dizzy)
                kind = HitKind.HIT;
                reaction = action.stunReaction();
                ts.setType(CombatStateType.HITSTUN, action == CombatAction.DASH_PUNCH ? cfg.dashPunchStunTicks : cfg.m1Hitstun);
                ts.blockHeld = false;
                boolean aerial = !target.onGround() || action.name().startsWith("AIR_");
                if (aerial) {
                    ts.hoverTicks = cfg.airHoverTicks;
                    ts.selfDirty = true;
                    Vec3 v = target.getDeltaMovement();
                    target.setDeltaMovement(v.x * 0.3, Math.max(v.y, 0.12), v.z * 0.3);
                    target.hurtMarked = true;
                    pushAway(attacker, target, cfg.m1SmallPush * 0.5 * kbScale, 0.12);
                } else {
                    pushAway(attacker, target, (action == CombatAction.DASH_PUNCH ? 0.34 : cfg.m1SmallPush) * kbScale, 0.0);
                }
                playReaction(target, reaction);
            }
        }
        if (DEBUG_HITS) {
            dev.bgcombat.BGCombat.LOGGER.info("[autotest] server hit {} on {} kind={} dmg={} tick={} pos={} vel={} state={}",
                    action, target.getType().toShortString(), kind, damage, CombatStates.get(attacker).stateTicks,
                    target.position(), target.getDeltaMovement(), ts.type());
        }
        NetworkManager.sendHit(attacker, target, kind, hitPos, reaction);
    }

    /**
     * A secondary blast hit (the splash of the Explosive Punch, a body bowled over by the launched target):
     * damage, pushed along dir, stunned with a stun animation. Respects the block like any hit.
     */
    public static void stunHit(LivingEntity attacker, LivingEntity target, float damage, int stunTicks, Vec3 dir,
                               double horizontal, double vertical, CombatAction reaction) {
        CombatState ts = CombatStates.get(target);
        long now = target.level().getGameTime();
        if (now < ts.invulnerableUntil || ts.is(CombatStateType.KNOCKDOWN)) return;
        Vec3 hitPos = target.position().add(0, target.getBbHeight() * 0.6, 0);
        if (BlockSystem.blocks(target, ts, attacker.position())) {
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
        target.setDeltaMovement(dir.x * horizontal * kbScale, vertical, dir.z * horizontal * kbScale);
        target.hurtMarked = true;
        playReaction(target, reaction);
        if (DEBUG_HITS) dev.bgcombat.BGCombat.LOGGER.info("[autotest] server stunHit {} on {} dmg={} pos={}", reaction,
                target.getType().toShortString(), damage, target.position());
        NetworkManager.sendHit(attacker, target, HitKind.HIT, hitPos, reaction);
    }

    /**
     * The blast of the Explosive Punch around the fist (on the last tick of its hit window): everybody else in
     * the radius, in sight of the blast, is hit, pushed away from the attacker and stunned. The main target of
     * the punch is not hit twice.
     */
    public static void explosionSplash(LivingEntity attacker, CombatState s) {
        CombatConfig cfg = CombatConfig.get();
        double r = cfg.explosivePunchSplashRadius;
        if (r <= 0 || cfg.explosivePunchSplashDamage <= 0) return;
        float rad = attacker.getYRot() * Mth.DEG_TO_RAD;
        Vec3 fwd = new Vec3(-Mth.sin(rad), 0, Mth.cos(rad));
        Vec3 centre = attacker.position().add(fwd.scale(1.8)).add(0, 1.0, 0);
        var level = attacker.level();
        for (LivingEntity t : level.getEntitiesOfClass(LivingEntity.class, new net.minecraft.world.phys.AABB(centre, centre).inflate(r),
                t -> t != attacker && HitboxSystem.isValidTarget(attacker, t))) {
            if (s.hitThisAttack.contains(t.getId() * 4)) continue;
            Vec3 c = t.position().add(0, t.getBbHeight() * 0.5, 0);
            if (c.distanceTo(centre) > r + t.getBbWidth() * 0.5) continue;
            var clip = level.clip(new net.minecraft.world.level.ClipContext(centre, c, net.minecraft.world.level.ClipContext.Block.COLLIDER,
                    net.minecraft.world.level.ClipContext.Fluid.NONE, attacker));
            if (clip.getType() != net.minecraft.world.phys.HitResult.Type.MISS) continue;
            Vec3 away = new Vec3(t.getX() - attacker.getX(), 0, t.getZ() - attacker.getZ());
            away = away.lengthSqr() < 1e-4 ? fwd : away.normalize();
            if (away.dot(fwd) < -0.2) continue; // the blast goes forward: nobody behind the attacker
            stunHit(attacker, t, cfg.explosivePunchSplashDamage, cfg.explosivePunchSplashStunTicks, away,
                    cfg.explosivePunchSplashKnockback, 0.35, CombatAction.STUN_GUT);
        }
    }

    /**
     * Drops the target on the spot: horizontal motion cancelled, an airborne target is slammed straight down,
     * then KNOCKDOWN for airKickKnockdownTicks (tickReactions keeps non-players from sliding meanwhile).
     */
    private static void knockDownInPlace(LivingEntity target, CombatState ts, CombatConfig cfg) {
        ts.setType(CombatStateType.KNOCKDOWN, cfg.airKickKnockdownTicks);
        ts.knockdownX = target.getX();
        ts.knockdownZ = target.getZ();
        ts.knockdownOnLand = false;
        ts.hoverTicks = 0;
        ts.bufferedM1 = false;
        ts.blockHeld = false;
        Vec3 v = target.getDeltaMovement();
        double y = target.onGround() ? Math.min(v.y, 0.0) : Math.min(v.y, cfg.airKickSlamSpeed);
        target.setDeltaMovement(0.0, y, 0.0);
        target.hurtMarked = true;
        if (target instanceof Mob mob) mob.getNavigation().stop();
        playKnockdown(target);
    }

    /**
     * Humanoid mobs are animated by Epic Fight's server: play its knockdown there so it is synced to every client
     * and not replaced by Epic Fight's own hit reaction (players get it client-side, see ClientNetworkHandler).
     */
    /** Humanoid mobs: the flying reaction of the Explosive Punch, through Epic Fight's server (players: client side). */
    private static void playFlying(LivingEntity target) {
        if (target instanceof Player) return;
        LivingEntityPatch<?> patch = EpicFightCapabilities.getEntityPatch(target, LivingEntityPatch.class);
        var anim = dev.bgcombat.animation.BGAnimations.get(CombatAction.BLAST_FLYING);
        if (patch != null && anim != null && patch.getArmature() instanceof HumanoidArmature) {
            patch.playAnimationSynchronized(anim, 0.0F);
        }
    }

    /** Humanoid mobs: plays one of our animations through Epic Fight's server (synchronised to every client). */
    public static void playOnMob(LivingEntity target, CombatAction action) {
        playReaction(target, action);
    }

    /** Humanoid mobs: the stun animation of the hit, through Epic Fight's server (players: client side). */
    private static void playReaction(LivingEntity target, CombatAction reaction) {
        if (target instanceof Player || reaction == null) return;
        LivingEntityPatch<?> patch = EpicFightCapabilities.getEntityPatch(target, LivingEntityPatch.class);
        var anim = dev.bgcombat.animation.BGAnimations.get(reaction);
        if (patch != null && anim != null && patch.getArmature() instanceof HumanoidArmature) {
            patch.playAnimationSynchronized(anim, 0.0F);
        }
    }

    private static void playKnockdown(LivingEntity target) {
        if (target instanceof Player) return;
        LivingEntityPatch<?> patch = EpicFightCapabilities.getEntityPatch(target, LivingEntityPatch.class);
        if (patch != null && patch.getArmature() instanceof HumanoidArmature) {
            patch.playAnimationSynchronized(Animations.BIPED_KNOCKDOWN, 0.0F);
        }
    }

    private static void pushAway(LivingEntity attacker, LivingEntity target, double horizontal, double vertical) {
        float rad = (attacker instanceof Player ? attacker.getYRot() : attacker.getYHeadRot()) * Mth.DEG_TO_RAD;
        Vec3 dir = new Vec3(-Mth.sin(rad), 0, Mth.cos(rad));
        Vec3 v = target.getDeltaMovement();
        double y = vertical != 0.0 ? vertical : Math.min(v.y, 0.0);
        target.setDeltaMovement(dir.x * horizontal, y, dir.z * horizontal);
        target.hurtMarked = true;
    }
}
