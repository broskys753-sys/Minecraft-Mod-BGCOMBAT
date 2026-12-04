package dev.bgcombat.client.fx;

import dev.bgcombat.combat.CombatAction;
import dev.bgcombat.combat.DashDirection;
import dev.bgcombat.combat.HitKind;
import dev.bgcombat.config.CombatConfig;
import dev.bgcombat.entity.VfxEntity;
import dev.bgcombat.registry.ModEntities;
import dev.bgcombat.registry.ModParticles;
import dev.bgcombat.registry.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/** Client-side visual and sound feedback; light-weight, everything expires within a second. */
public final class EffectsManager {
    private static final List<Trail> TRAILS = new ArrayList<>();
    private static final Map<Entity, Boolean> REACT_ALTERNATE = new WeakHashMap<>();
    private static int nextVfxId = -1_000_000;

    private EffectsManager() {}

    private record Trail(Entity entity, int[] ticksLeft) {}

    private static ClientLevel level() {
        return Minecraft.getInstance().level;
    }

    public static void onAction(Entity entity, CombatAction action) {
        ClientLevel level = level();
        if (level == null) return;
        Vec3 pos = entity.position();
        if (action.isAttack()) {
            boolean heavy = action.isFinisher();
            sound(pos, heavy ? ModSounds.SWING_HEAVY.get() : ModSounds.SWING_LIGHT.get(), heavy ? 0.9f : 0.6f, 0.9f + level.random.nextFloat() * 0.2f);
            Vec3 fwd = forward(entity.getYRot());
            Vec3 chest = pos.add(0, entity.getBbHeight() * 0.62, 0).add(fwd.scale(0.9));
            for (int i = 0; i < (heavy ? 5 : 3); i++) {
                level.addParticle(ModParticles.SWING_STREAK.get(),
                        chest.x + (level.random.nextDouble() - 0.5) * 0.4, chest.y + (level.random.nextDouble() - 0.5) * 0.3,
                        chest.z + (level.random.nextDouble() - 0.5) * 0.4, fwd.x * 0.25, 0.0, fwd.z * 0.25);
            }
        } else if (action.isDash()) {
            DashDirection dir = switch (action) {
                case DASH_BACK -> DashDirection.BACK;
                case DASH_LEFT -> DashDirection.LEFT;
                case DASH_RIGHT -> DashDirection.RIGHT;
                default -> DashDirection.FORWARD;
            };
            sound(pos, ModSounds.DASH.get(), 0.8f, 0.95f + level.random.nextFloat() * 0.1f);
            Vec3 d = dir.vector(entity.getYRot());
            float streakYaw = (float) (Mth.atan2(-d.x, d.z) * Mth.RAD_TO_DEG);
            spawnVfx(ModEntities.DASH_STREAK.get(), pos.add(0, entity.getBbHeight() * 0.5, 0), streakYaw, 1f);
            TRAILS.add(new Trail(entity, new int[]{CombatConfig.get().dashDurationTicks + 2}));
            burst(ModParticles.IMPACT_PUFF.get(), pos.add(0, 0.1, 0), 3, 0.25, 0.02);
        }
    }

    public static void onHit(Entity attacker, Entity target, HitKind kind, Vec3 pos) {
        ClientLevel level = level();
        if (level == null) return;
        RandomSource r = level.random;
        switch (kind) {
            case HIT -> {
                burst(ModParticles.IMPACT_SPARK.get(), pos, 8, 0.35, 0.25);
                burst(ModParticles.IMPACT_PUFF.get(), pos, 1, 0.0, 0.0);
                SoundEvent s = switch (r.nextInt(3)) {
                    case 0 -> ModSounds.HIT_1.get();
                    case 1 -> ModSounds.HIT_2.get();
                    default -> ModSounds.HIT_3.get();
                };
                sound(pos, s, 0.9f, 0.95f + r.nextFloat() * 0.15f);
            }
            case FINISHER, UPPERCUT, DOWNSLAM -> {
                burst(ModParticles.IMPACT_SPARK.get(), pos, 18, 0.5, 0.45);
                burst(ModParticles.IMPACT_PUFF.get(), pos, 4, 0.3, 0.05);
                float scale = kind == HitKind.DOWNSLAM ? 1.6f : 1.15f;
                Vec3 at = kind == HitKind.DOWNSLAM && target != null ? target.position().add(0, 0.1, 0) : pos;
                spawnVfx(ModEntities.SHOCKWAVE.get(), at, attacker != null ? attacker.getYRot() : 0f, scale);
                sound(pos, ModSounds.HIT_FINISHER.get(), 1.0f, 0.9f + r.nextFloat() * 0.1f);
                if (kind == HitKind.DOWNSLAM) sound(pos, ModSounds.LAND_HEAVY.get(), 0.9f, 0.8f);
            }
            case BLOCKED -> {
                burst(ModParticles.BLOCK_SPARK.get(), pos, 10, 0.3, 0.2);
                if (target != null) {
                    Vec3 front = target.position().add(0, target.getBbHeight() * 0.55, 0).add(forward(target.getYHeadRot()).scale(0.55));
                    spawnVfx(ModEntities.BLOCK_FLASH.get(), front, target.getYHeadRot(), 1f);
                }
                sound(pos, ModSounds.BLOCK_HIT.get(), 0.9f, 0.9f + r.nextFloat() * 0.2f);
            }
            case GUARD_BREAK -> {
                burst(ModParticles.BLOCK_SPARK.get(), pos, 24, 0.5, 0.4);
                burst(ModParticles.IMPACT_PUFF.get(), pos, 3, 0.3, 0.05);
                spawnVfx(ModEntities.SHOCKWAVE.get(), pos, target != null ? target.getYHeadRot() : 0f, 0.8f);
                sound(pos, ModSounds.GUARD_BREAK.get(), 1.0f, 1.0f);
            }
        }
    }

    public static CombatAction nextHitReaction(Entity target) {
        boolean alt = REACT_ALTERNATE.getOrDefault(target, false);
        REACT_ALTERNATE.put(target, !alt);
        return alt ? CombatAction.HIT_REACT_2 : CombatAction.HIT_REACT_1;
    }

    public static void tick() {
        ClientLevel level = level();
        if (level == null) {
            TRAILS.clear();
            return;
        }
        Iterator<Trail> it = TRAILS.iterator();
        while (it.hasNext()) {
            Trail t = it.next();
            if (t.entity.isRemoved() || --t.ticksLeft[0] < 0) {
                it.remove();
                continue;
            }
            Vec3 p = t.entity.position();
            for (int i = 0; i < 2; i++) {
                level.addParticle(ModParticles.DASH_TRAIL.get(),
                        p.x + (level.random.nextDouble() - 0.5) * 0.5,
                        p.y + 0.2 + level.random.nextDouble() * t.entity.getBbHeight() * 0.8,
                        p.z + (level.random.nextDouble() - 0.5) * 0.5, 0, 0.01, 0);
            }
        }
    }

    public static void clear() {
        TRAILS.clear();
    }

    private static Vec3 forward(float yaw) {
        float rad = yaw * Mth.DEG_TO_RAD;
        return new Vec3(-Mth.sin(rad), 0, Mth.cos(rad));
    }

    private static void burst(ParticleOptions type, Vec3 pos, int count, double spread, double speed) {
        ClientLevel level = level();
        RandomSource r = level.random;
        for (int i = 0; i < count; i++) {
            level.addParticle(type,
                    pos.x + (r.nextDouble() - 0.5) * spread, pos.y + (r.nextDouble() - 0.5) * spread, pos.z + (r.nextDouble() - 0.5) * spread,
                    (r.nextDouble() - 0.5) * speed, (r.nextDouble() - 0.3) * speed, (r.nextDouble() - 0.5) * speed);
        }
    }

    private static void sound(Vec3 pos, SoundEvent sound, float volume, float pitch) {
        level().playLocalSound(pos.x, pos.y, pos.z, sound, SoundSource.PLAYERS, volume, pitch, false);
    }

    private static void spawnVfx(EntityType<VfxEntity> type, Vec3 pos, float yaw, float scale) {
        ClientLevel level = level();
        VfxEntity e = type.create(level);
        if (e == null) return;
        e.moveTo(pos.x, pos.y, pos.z, yaw, 0f);
        e.vfxScale = scale;
        level.putNonPlayerEntity(nextVfxId--, e);
        if (nextVfxId < -2_000_000) nextVfxId = -1_000_000;
    }
}
