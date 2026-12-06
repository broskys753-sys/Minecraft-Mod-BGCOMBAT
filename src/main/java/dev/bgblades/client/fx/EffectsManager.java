package dev.bgblades.client.fx;

import dev.bgblades.combat.CombatAction;
import dev.bgblades.combat.DashDirection;
import dev.bgblades.combat.HitKind;
import dev.bgblades.config.CombatConfig;
import dev.bgblades.entity.VfxEntity;
import dev.bgblades.registry.ModEntities;
import dev.bgblades.registry.ModParticles;
import dev.bgblades.registry.ModSounds;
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
    private static final List<Pending> PENDING = new ArrayList<>();
    private static float shakeAmp;
    private static int shakeTicks, shakeTotal;
    private static final Map<Entity, Boolean> REACT_ALTERNATE = new WeakHashMap<>();
    private static int nextVfxId = -1_000_000;

    private EffectsManager() {}

    /** Trail behind a dashing entity; dust = ground dust (side dashes) instead of the air streak. */
    private record Trail(Entity entity, int[] ticksLeft, boolean dust, Vec3 dir) {}

    /** A delayed effect; when owner is set, it is dropped if the owner starts something else or is hit. */
    private record Pending(Entity owner, int[] ticksLeft, Runnable run) {}

    /** Runs an effect a number of ticks later (client). */
    public static void later(int ticks, Runnable run) {
        PENDING.add(new Pending(null, new int[]{ticks}, run));
    }

    /** Shakes the camera of the local player, weaker with the distance from pos (0 beyond 18 blocks). */
    public static void shake(Vec3 pos, float strength, int ticks) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        double d = mc.player.position().distanceTo(pos);
        float amp = strength * (float) Math.max(0.0, 1.0 - d / 18.0);
        if (amp <= 0.02f) return;
        if (amp >= shakeAmp * shakeTicks / Math.max(1f, shakeTotal)) {
            shakeAmp = amp;
            shakeTicks = shakeTotal = ticks;
        }
    }

    /** Current shake offsets (pitch, yaw, roll) in degrees, for the camera event. */
    public static float[] cameraShake(float partialTick) {
        if (shakeTicks <= 0) return null;
        float k = (shakeTicks - partialTick) / (float) shakeTotal;
        if (k <= 0) return null;
        float a = shakeAmp * k * k * 2.2f;
        double t = (Minecraft.getInstance().level != null ? Minecraft.getInstance().level.getGameTime() : 0) + partialTick;
        return new float[]{(float) Math.sin(t * 2.9) * a, (float) Math.sin(t * 2.3 + 1.7) * a * 0.8f, (float) Math.sin(t * 3.7 + 0.4) * a * 0.6f};
    }

    private static void cancelPending(Entity owner) {
        PENDING.removeIf(p -> p.owner == owner);
    }

    private static ClientLevel level() {
        return Minecraft.getInstance().level;
    }

    public static void onAction(Entity entity, CombatAction action) {
        ClientLevel level = level();
        if (level == null) return;
        Vec3 pos = entity.position();
        cancelPending(entity);
        if (action.isAttack()) {
            BladeFx.swing(level, entity, action);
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
            if (dir == DashDirection.LEFT || dir == DashDirection.RIGHT) {
                // side dodge: a physical, low dash on the ground - dust and debris, nothing glowing
                DustFx.start(level, entity, d);
                TRAILS.add(new Trail(entity, new int[]{dir.duration(CombatConfig.get()) + 2}, true, d));
                return;
            }
            float streakYaw = (float) (Mth.atan2(-d.x, d.z) * Mth.RAD_TO_DEG);
            spawnVfx(ModEntities.DASH_STREAK.get(), pos.add(0, entity.getBbHeight() * 0.5, 0), streakYaw, 1f);
            TRAILS.add(new Trail(entity, new int[]{dir.duration(CombatConfig.get()) + 2}, false, d));
            burst(ModParticles.IMPACT_PUFF.get(), pos.add(0, 0.1, 0), 3, 0.25, 0.02);
            // air ring bursting at the start, facing the direction of the dash
            level.addParticle(ModParticles.WIND_RING.get(), true, pos.x + d.x * 0.3, pos.y + entity.getBbHeight() * 0.5, pos.z + d.z * 0.3,
                    d.x * 1.5, 0.0, d.z * 1.5);
        }
    }

    public static void onHit(Entity attacker, Entity target, HitKind kind, Vec3 pos) {
        ClientLevel level = level();
        if (level == null) return;
        RandomSource r = level.random;
        if (target != null) cancelPending(target); // a hit interrupts the target's own attack (and its blast)
        switch (kind) {
            case HIT -> {
                BladeFx.cut(level, pos, attacker, false);
                SoundEvent s = switch (r.nextInt(3)) {
                    case 0 -> ModSounds.HIT_1.get();
                    case 1 -> ModSounds.HIT_2.get();
                    default -> ModSounds.HIT_3.get();
                };
                sound(pos, s, 0.6f, 1.15f + r.nextFloat() * 0.15f);
                sound(pos, net.minecraft.sounds.SoundEvents.PLAYER_ATTACK_SWEEP, 0.8f, 1.2f + r.nextFloat() * 0.2f);
            }
            case FINISHER, KNOCKDOWN, MEGA_BLAST -> {
                BladeFx.cut(level, pos, attacker, true);
                sound(pos, ModSounds.HIT_FINISHER.get(), 0.9f, 1.0f + r.nextFloat() * 0.1f);
                sound(pos, net.minecraft.sounds.SoundEvents.PLAYER_ATTACK_CRIT, 1.0f, 0.8f);
                if (target != null) {
                    // blood trailing behind the body thrown away
                    Entity t = target;
                    for (int k = 1; k <= 8; k += 2) {
                        later(k, () -> {
                            if (t.isRemoved() || level() == null) return;
                            BladeFx.bleed(level(), t.position().add(0, t.getBbHeight() * 0.5, 0), 3);
                        });
                    }
                }
                if (kind == HitKind.KNOCKDOWN) {
                    sound(pos, ModSounds.LAND_HEAVY.get(), 0.9f, 0.8f);
                    if (target != null) groundFracture(level, target);
                }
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

    /**
     * Heel drop (jump + 4th M1) smashing the target into the ground: Epic Fight's ground fracture - the blocks
     * around the target tilt, crack and bounce, then settle back. Purely visual and client-side (Epic Fight
     * swaps the blocks for a fake "fracture" block in the client world only and restores them): nothing is
     * broken. Run on every client that receives the hit, so everybody sees it.
     */
    private static void groundFracture(ClientLevel level, Entity target) {
        Vec3 c = target.position();
        // the block under the feet (the slam starts from the ground block, not from the air above it)
        Vec3 ground = new Vec3(c.x, c.y - 0.5, c.z);
        try {
            yesman.epicfight.api.utils.LevelUtil.circleSlamFracture(null, level, ground, 2.6, false, false);
        } catch (Throwable t) {
            // an Epic Fight version without the fracture: the explosion and the dirt are still there
        }
    }

    private static final Map<Entity, int[]> DAZED = new WeakHashMap<>();

    /** Dizzy stun (dash punch): little sparks circling over the head for the length of the stun. */
    public static void dazed(Entity target, int ticks) {
        DAZED.put(target, new int[]{Math.max(1, ticks)});
    }

    private static void tickDazed(ClientLevel level) {
        Iterator<Map.Entry<Entity, int[]>> it = DAZED.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Entity, int[]> e = it.next();
            Entity t = e.getKey();
            if (t.isRemoved() || --e.getValue()[0] < 0) {
                it.remove();
                continue;
            }
            double a0 = (level.getGameTime() % 360) * 0.45;
            Vec3 head = t.position().add(0, t.getBbHeight() + 0.25, 0);
            for (int i = 0; i < 3; i++) {
                double a = a0 + i * Math.PI * 2 / 3;
                level.addParticle(ModParticles.IMPACT_SPARK.get(), head.x + Math.cos(a) * 0.42, head.y, head.z + Math.sin(a) * 0.42, 0, 0, 0);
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
            PENDING.clear();
            shakeTicks = 0;
            return;
        }
        if (shakeTicks > 0) shakeTicks--;
        if (!DAZED.isEmpty()) tickDazed(level);
        if (!PENDING.isEmpty()) {
            List<Pending> due = new ArrayList<>();
            Iterator<Pending> pit = PENDING.iterator();
            while (pit.hasNext()) {
                Pending p = pit.next();
                if (--p.ticksLeft[0] <= 0) {
                    pit.remove();
                    due.add(p);
                }
            }
            for (Pending p : due) p.run.run();
        }
        Iterator<Trail> it = TRAILS.iterator();
        while (it.hasNext()) {
            Trail t = it.next();
            if (t.entity.isRemoved() || --t.ticksLeft[0] < 0) {
                it.remove();
                continue;
            }
            if (t.dust) {
                // the real direction of motion (walls, slopes), falling back to the dash direction
                Vec3 mv = t.entity.position().subtract(t.entity.xo, t.entity.yo, t.entity.zo);
                Vec3 dir = mv.horizontalDistanceSqr() > 1e-4 ? new Vec3(mv.x, 0, mv.z).normalize() : t.dir;
                if (t.entity.onGround()) DustFx.trail(level, t.entity, dir, t.ticksLeft[0]);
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
        DAZED.clear();
        TRAILS.clear();
        PENDING.clear();
        shakeTicks = 0;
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

    /** Adds a client-only visual entity (negative id) to the client level. */
    public static void addClientEntity(Entity e) {
        ClientLevel level = level();
        if (level == null) return;
        level.putNonPlayerEntity(nextVfxId--, e);
        if (nextVfxId < -2_000_000) nextVfxId = -1_000_000;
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
