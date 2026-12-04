package dev.bgcombat.combat;

import dev.bgcombat.combat.data.AttackDefinition;
import dev.bgcombat.combat.state.CombatHolder;
import dev.bgcombat.combat.state.CombatState;
import dev.bgcombat.combat.state.CombatStateType;
import dev.bgcombat.config.CombatConfig;
import dev.bgcombat.network.NetworkManager;
import dev.bgcombat.registry.ModDamageTypes;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.networking.v1.EntityTrackingEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.ActionResult;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.UUID;

/**
 * Coordinates the combat systems on the server: per-entity tick of the state machine, hit resolution,
 * movement penalties, vanilla integration (damage, attacks) and state synchronization.
 */
public final class CombatSystem {
    private static final UUID SLOW_MODIFIER_ID = UUID.fromString("6f3b2a71-4c3e-4f0a-9b8e-2b6c1d9a7e15");
    private static final String SLOW_MODIFIER_NAME = "bgcombat.slow";

    private CombatSystem() {}

    // ================================================================== init

    public static void init() {
        ServerTickEvents.END_SERVER_TICK.register(LagCompensation::recordTick);

        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            ServerPlayerEntity player = handler.getPlayer();
            NetworkManager.sendConfig(player);
            CombatState s = NetworkManager.state(player);
            s.combatMode = CombatConfig.get().combatModeDefaultOn;
            s.flagsDirty = true;
            s.selfDirty = true;
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> LagCompensation.forget(handler.getPlayer().getUuid()));

        // Someone starts seeing a player: tell them its stance (combat idle / guard).
        EntityTrackingEvents.START_TRACKING.register((tracked, viewer) -> {
            if (tracked instanceof LivingEntity living) {
                CombatState s = ((CombatHolder) living).bgcombat$getStateOrNull();
                if (s != null && (s.combatMode || s.isBlockingVisual())) {
                    NetworkManager.sendFlagsTo(viewer, living, s);
                }
            }
        });

        // Stunned players cannot use vanilla attacks; combat-mode players attack only through M1.
        AttackEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
            if (world.isClient) return ActionResult.PASS;
            CombatState s = ((CombatHolder) player).bgcombat$getStateOrNull();
            if (s == null) return ActionResult.PASS;
            if (s.type().isIncapacitated() || canUseCombat(player, s)) return ActionResult.FAIL;
            return ActionResult.PASS;
        });

        // Vanilla damage: dash invulnerability and frontal blocking of non-M1 attacks.
        ServerLivingEntityEvents.ALLOW_DAMAGE.register(CombatSystem::allowVanillaDamage);
    }

    // ================================================================== rules

    /** The player is allowed to use the combat system right now (combat mode, empty hand, alive...). */
    public static boolean canUseCombat(PlayerEntity player, CombatState s) {
        if (!s.combatMode || !player.isAlive() || player.isSpectator() || player.isSleeping()) return false;
        return !CombatConfig.get().requireEmptyHand || player.getMainHandStack().isEmpty();
    }

    public static void setCombatMode(ServerPlayerEntity player, boolean enabled) {
        CombatState s = NetworkManager.state(player);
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

    /** Called from LivingEntityMixin at the end of every server tick of an entity that has a combat state. */
    public static void tickEntity(LivingEntity entity, CombatState s) {
        long now = entity.getWorld().getTime();
        CombatConfig cfg = CombatConfig.get();
        s.stateTicks++;

        // A player who left combat mode (or took an item in hand) drops out of block/attack immediately.
        if (entity instanceof PlayerEntity p && !canUseCombat(p, s)) {
            s.blockHeld = false;
            if (s.is(CombatStateType.BLOCKING)) s.setType(CombatStateType.IDLE, -1);
        }

        switch (s.type()) {
            case ATTACKING -> M1System.tickAttack(entity, s);
            case DASHING, HITSTUN, BLOCK_STAGGER, GUARD_BROKEN, KNOCKDOWN, ENDLAG -> {
                if (s.stateDuration >= 0 && s.stateTicks >= s.stateDuration) {
                    if (s.is(CombatStateType.BLOCK_STAGGER) && s.blockHeld) {
                        s.setType(CombatStateType.BLOCKING, -1);
                    } else {
                        s.setType(CombatStateType.IDLE, -1);
                    }
                }
            }
            default -> {
            }
        }

        M1System.tickBuffer(entity, s);
        BlockSystem.tick(entity, s, now);
        tickReactions(entity, s, cfg);
        updateMovementPenalty(entity, s, cfg);

        if (entity instanceof ServerPlayerEntity player) {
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
        // Air-combo float. Players simulate their own movement, so for them it is applied client side
        // (the value is sent in self_state); for mobs the server does it.
        if (s.hoverTicks > 0) {
            s.hoverTicks--;
            if (!(entity instanceof PlayerEntity)) {
                Vec3d v = entity.getVelocity();
                if (v.y < -0.04) {
                    entity.setVelocity(v.x, -0.04, v.z);
                    entity.velocityModified = true;
                }
            }
        }

        // Knockdown when a finisher victim lands.
        if (s.knockdownOnLand) {
            s.knockdownArmTicks++;
            if (s.knockdownArmTicks > 3 && entity.isOnGround()) {
                s.knockdownOnLand = false;
                s.setType(CombatStateType.KNOCKDOWN, cfg.knockdownTicks);
                if (entity instanceof PlayerEntity) {
                    NetworkManager.sendAction(entity, CombatAction.KNOCKDOWN_GETUP, -1);
                }
            } else if (s.knockdownArmTicks > 80) {
                s.knockdownOnLand = false;
            }
        }

        // Stunned mobs stop chasing (their attacks are cancelled in MobEntityMixin).
        if (s.type().isIncapacitated() && entity instanceof MobEntity mob) {
            mob.getNavigation().stop();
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
        EntityAttributeInstance speed = entity.getAttributeInstance(EntityAttributes.GENERIC_MOVEMENT_SPEED);
        if (speed == null) return;
        EntityAttributeModifier current = speed.getModifier(SLOW_MODIFIER_ID);
        double wanted = -MathHelper.clamp(penalty, 0f, 1f);
        if (current != null && Math.abs(current.getValue() - wanted) < 1.0E-4) return;
        if (current != null) speed.removeModifier(SLOW_MODIFIER_ID);
        if (penalty > 0f) {
            speed.addTemporaryModifier(new EntityAttributeModifier(SLOW_MODIFIER_ID, SLOW_MODIFIER_NAME,
                    wanted, EntityAttributeModifier.Operation.MULTIPLY_TOTAL));
        }
    }

    // ================================================================== hits

    /** Resolves one M1 hit of {@code attacker} on {@code target} (block, damage, stun, knockback, effects). */
    public static void applyHit(LivingEntity attacker, LivingEntity target, AttackDefinition def) {
        CombatConfig cfg = CombatConfig.get();
        CombatState ts = ((CombatHolder) target).bgcombat$getState();
        long now = target.getWorld().getTime();
        if (now < ts.invulnerableUntil) return;

        Vec3d hitPos = target.getPos().add(0, target.getHeight() * 0.6, 0);
        CombatAction action = def.action();

        // ---- blocked?
        if (BlockSystem.blocks(target, ts, attacker.getPos())) {
            HitKind kind = BlockSystem.absorb(target, ts, action.isFinisher() ? 2 : 1, now);
            if (cfg.blockChipDamage > 0f) {
                target.timeUntilRegen = 0;
                target.damage(ModDamageTypes.punch(attacker), def.damage() * cfg.blockChipDamage);
            }
            // a small push back on the defender
            pushAway(attacker, target, 0.12, 0.0);
            NetworkManager.sendHit(attacker, target, kind, hitPos);
            return;
        }

        // ---- damage (vanilla i-frames would eat fast combos: reset them for our hits)
        target.timeUntilRegen = 0;
        DamageSource source = ModDamageTypes.punch(attacker);
        boolean damaged = target.damage(source, def.damage());
        if (!damaged || !target.isAlive()) {
            if (damaged) NetworkManager.sendHit(attacker, target, action.isFinisher() ? HitKind.FINISHER : HitKind.HIT, hitPos);
            return;
        }

        // ---- interrupt whatever the target was doing
        ts.bufferedM1 = false;
        double kbScale = 1.0 - MathHelper.clamp(target.getAttributeValue(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE), 0.0, 1.0);

        HitKind kind;
        switch (action) {
            case M1_4 -> {
                kind = HitKind.FINISHER;
                ts.setType(CombatStateType.HITSTUN, 60);
                ts.knockdownOnLand = true;
                ts.knockdownArmTicks = 0;
                ts.hoverTicks = 0;
                pushAway(attacker, target, cfg.finisherKnockbackHorizontal * kbScale, cfg.finisherKnockbackVertical);
            }
            case M1_4_UPPERCUT -> {
                kind = HitKind.UPPERCUT;
                ts.setType(CombatStateType.HITSTUN, 22);
                ts.knockdownOnLand = false;
                ts.hoverTicks = 0;
                pushAway(attacker, target, 0.15 * kbScale, cfg.uppercutVertical * Math.max(0.35, kbScale));
            }
            case AIR_M1_4 -> {
                kind = HitKind.DOWNSLAM;
                ts.setType(CombatStateType.HITSTUN, 60);
                ts.knockdownOnLand = true;
                ts.knockdownArmTicks = 0;
                ts.hoverTicks = 0;
                pushAway(attacker, target, 0.25 * kbScale, cfg.downslamVertical);
            }
            default -> {
                kind = HitKind.HIT;
                ts.setType(CombatStateType.HITSTUN, cfg.m1Hitstun);
                boolean aerial = !target.isOnGround() || action.comboIndex() >= 0 && action.name().startsWith("AIR_");
                if (aerial) {
                    ts.hoverTicks = cfg.airHoverTicks;
                    ts.selfDirty = true;
                    Vec3d v = target.getVelocity();
                    target.setVelocity(v.x * 0.3, Math.max(v.y, 0.12), v.z * 0.3);
                    target.velocityModified = true;
                    pushAway(attacker, target, cfg.m1SmallPush * 0.5 * kbScale, 0.12);
                } else {
                    pushAway(attacker, target, cfg.m1SmallPush * kbScale, 0.0);
                }
            }
        }
        NetworkManager.sendHit(attacker, target, kind, hitPos);
    }

    /** Sets the target's horizontal velocity away from the attacker (along the attacker's facing). */
    private static void pushAway(LivingEntity attacker, LivingEntity target, double horizontal, double vertical) {
        float rad = (attacker instanceof PlayerEntity ? attacker.getYaw() : attacker.getHeadYaw()) * MathHelper.RADIANS_PER_DEGREE;
        Vec3d dir = new Vec3d(-MathHelper.sin(rad), 0, MathHelper.cos(rad));
        Vec3d v = target.getVelocity();
        double y = vertical != 0.0 ? vertical : Math.min(v.y, 0.0);
        target.setVelocity(dir.x * horizontal, y, dir.z * horizontal);
        target.velocityModified = true;
    }

    // ================================================================== vanilla damage

    private static boolean allowVanillaDamage(LivingEntity entity, DamageSource source, float amount) {
        CombatState s = ((CombatHolder) entity).bgcombat$getStateOrNull();
        if (s == null || ModDamageTypes.isPunch(source)) return true;
        long now = entity.getWorld().getTime();
        if (now < s.invulnerableUntil && source.getAttacker() != null) return false;

        CombatConfig cfg = CombatConfig.get();
        if (!cfg.blockVanillaDamage || source.isIn(DamageTypeTags.BYPASSES_SHIELD)) return true;
        Vec3d pos = source.getPosition();
        if (pos == null || !BlockSystem.blocks(entity, s, pos)) return true;

        HitKind kind = BlockSystem.absorb(entity, s, amount >= 6f ? 2 : 1, now);
        LivingEntity attacker = source.getAttacker() instanceof LivingEntity l ? l : null;
        NetworkManager.sendHit(attacker, entity, kind, entity.getPos().add(0, entity.getHeight() * 0.6, 0));
        return false;
    }
}
