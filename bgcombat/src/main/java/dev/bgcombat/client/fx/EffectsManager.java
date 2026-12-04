package dev.bgcombat.client.fx;

import dev.bgcombat.combat.CombatAction;
import dev.bgcombat.combat.DashDirection;
import dev.bgcombat.combat.HitKind;
import dev.bgcombat.config.CombatConfig;
import dev.bgcombat.entity.VfxEntity;
import dev.bgcombat.registry.ModEntities;
import dev.bgcombat.registry.ModParticles;
import dev.bgcombat.registry.ModSounds;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * All client-side visual and sound feedback. Kept lightweight: a handful of particles per event,
 * VFX entities only for the big moments (finisher shockwave, block flash, dash streak), everything expires
 * within one second.
 */
public final class EffectsManager {
    private static final List<Trail> TRAILS = new ArrayList<>();
    private static final Map<Entity, Boolean> REACT_ALTERNATE = new WeakHashMap<>();
    private static int nextVfxId = -1_000_000;

    private EffectsManager() {}

    private record Trail(Entity entity, int[] ticksLeft) {}

    private static ClientWorld world() {
        return MinecraftClient.getInstance().world;
    }

    // ================================================================== actions

    public static void onAction(Entity entity, CombatAction action) {
        ClientWorld world = world();
        if (world == null) return;
        Vec3d pos = entity.getPos();
        if (action.isAttack()) {
            boolean heavy = action.isFinisher();
            sound(pos, heavy ? ModSounds.SWING_HEAVY : ModSounds.SWING_LIGHT, heavy ? 0.9f : 0.6f, 0.9f + world.random.nextFloat() * 0.2f);
            // a few streaks in front of the chest, along the punch
            Vec3d fwd = forward(entity.getYaw());
            Vec3d chest = pos.add(0, entity.getHeight() * 0.62, 0).add(fwd.multiply(0.9));
            int n = heavy ? 5 : 3;
            for (int i = 0; i < n; i++) {
                world.addParticle(ModParticles.SWING_STREAK,
                        chest.x + (world.random.nextDouble() - 0.5) * 0.4,
                        chest.y + (world.random.nextDouble() - 0.5) * 0.3,
                        chest.z + (world.random.nextDouble() - 0.5) * 0.4,
                        fwd.x * 0.25, 0.0, fwd.z * 0.25);
            }
        } else if (action.isDash()) {
            DashDirection dir = switch (action) {
                case DASH_BACK -> DashDirection.BACK;
                case DASH_LEFT -> DashDirection.LEFT;
                case DASH_RIGHT -> DashDirection.RIGHT;
                default -> DashDirection.FORWARD;
            };
            sound(pos, ModSounds.DASH, 0.8f, 0.95f + world.random.nextFloat() * 0.1f);
            Vec3d d = dir.vector(entity.getYaw());
            float streakYaw = (float) (MathHelper.atan2(-d.x, d.z) * MathHelper.DEGREES_PER_RADIAN);
            spawnVfx(ModEntities.DASH_STREAK, pos.add(0, entity.getHeight() * 0.5, 0), streakYaw, 1f);
            TRAILS.add(new Trail(entity, new int[]{CombatConfig.get().dashDurationTicks + 2}));
            burst(ModParticles.IMPACT_PUFF, pos.add(0, 0.1, 0), 3, 0.25, 0.02);
        }
    }

    // ================================================================== hits

    public static void onHit(Entity attacker, Entity target, HitKind kind, Vec3d pos) {
        ClientWorld world = world();
        if (world == null) return;
        Random r = world.random;
        switch (kind) {
            case HIT -> {
                burst(ModParticles.IMPACT_SPARK, pos, 8, 0.35, 0.25);
                burst(ModParticles.IMPACT_PUFF, pos, 1, 0.0, 0.0);
                SoundEvent s = switch (r.nextInt(3)) {
                    case 0 -> ModSounds.HIT_1;
                    case 1 -> ModSounds.HIT_2;
                    default -> ModSounds.HIT_3;
                };
                sound(pos, s, 0.9f, 0.95f + r.nextFloat() * 0.15f);
            }
            case FINISHER, UPPERCUT, DOWNSLAM -> {
                burst(ModParticles.IMPACT_SPARK, pos, 18, 0.5, 0.45);
                burst(ModParticles.IMPACT_PUFF, pos, 4, 0.3, 0.05);
                float scale = kind == HitKind.DOWNSLAM ? 1.6f : 1.15f;
                Vec3d at = kind == HitKind.DOWNSLAM && target != null ? target.getPos().add(0, 0.1, 0) : pos;
                float yaw = attacker != null ? attacker.getYaw() : 0f;
                spawnVfx(ModEntities.SHOCKWAVE, at, yaw, scale);
                sound(pos, ModSounds.HIT_FINISHER, 1.0f, 0.9f + r.nextFloat() * 0.1f);
                if (kind == HitKind.DOWNSLAM) sound(pos, ModSounds.LAND_HEAVY, 0.9f, 0.8f);
            }
            case BLOCKED -> {
                burst(ModParticles.BLOCK_SPARK, pos, 10, 0.3, 0.2);
                if (target != null) {
                    Vec3d front = target.getPos().add(0, target.getHeight() * 0.55, 0).add(forward(target.getHeadYaw()).multiply(0.55));
                    spawnVfx(ModEntities.BLOCK_FLASH, front, target.getHeadYaw(), 1f);
                }
                sound(pos, ModSounds.BLOCK_HIT, 0.9f, 0.9f + r.nextFloat() * 0.2f);
            }
            case GUARD_BREAK -> {
                burst(ModParticles.BLOCK_SPARK, pos, 24, 0.5, 0.4);
                burst(ModParticles.IMPACT_PUFF, pos, 3, 0.3, 0.05);
                spawnVfx(ModEntities.SHOCKWAVE, pos, target != null ? target.getHeadYaw() : 0f, 0.8f);
                sound(pos, ModSounds.GUARD_BREAK, 1.0f, 1.0f);
            }
        }
    }

    /** Alternates the two light hit reactions so consecutive hits look different. */
    public static CombatAction nextHitReaction(Entity target) {
        boolean alt = REACT_ALTERNATE.getOrDefault(target, false);
        REACT_ALTERNATE.put(target, !alt);
        return alt ? CombatAction.HIT_REACT_2 : CombatAction.HIT_REACT_1;
    }

    // ================================================================== tick

    public static void tick() {
        ClientWorld world = world();
        if (world == null) {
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
            Vec3d p = t.entity.getPos();
            for (int i = 0; i < 2; i++) {
                world.addParticle(ModParticles.DASH_TRAIL,
                        p.x + (world.random.nextDouble() - 0.5) * 0.5,
                        p.y + 0.2 + world.random.nextDouble() * t.entity.getHeight() * 0.8,
                        p.z + (world.random.nextDouble() - 0.5) * 0.5,
                        0, 0.01, 0);
            }
        }
    }

    public static void clear() {
        TRAILS.clear();
    }

    // ================================================================== helpers

    private static Vec3d forward(float yaw) {
        float rad = yaw * MathHelper.RADIANS_PER_DEGREE;
        return new Vec3d(-MathHelper.sin(rad), 0, MathHelper.cos(rad));
    }

    private static void burst(ParticleEffect type, Vec3d pos, int count, double spread, double speed) {
        ClientWorld world = world();
        Random r = world.random;
        for (int i = 0; i < count; i++) {
            world.addParticle(type,
                    pos.x + (r.nextDouble() - 0.5) * spread,
                    pos.y + (r.nextDouble() - 0.5) * spread,
                    pos.z + (r.nextDouble() - 0.5) * spread,
                    (r.nextDouble() - 0.5) * speed,
                    (r.nextDouble() - 0.3) * speed,
                    (r.nextDouble() - 0.5) * speed);
        }
    }

    private static void sound(Vec3d pos, SoundEvent sound, float volume, float pitch) {
        ClientWorld world = world();
        world.playSound(pos.x, pos.y, pos.z, sound, SoundCategory.PLAYERS, volume, pitch, false);
    }

    /** Spawns a client-only GeckoLib VFX entity (negative id: never collides with server entity ids). */
    private static void spawnVfx(EntityType<VfxEntity> type, Vec3d pos, float yaw, float scale) {
        ClientWorld world = world();
        VfxEntity e = type.create(world);
        if (e == null) return;
        e.refreshPositionAndAngles(pos.x, pos.y, pos.z, yaw, 0f);
        e.vfxScale = scale;
        world.addEntity(nextVfxId--, e);
        if (nextVfxId < -2_000_000) nextVfxId = -1_000_000;
    }
}
