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

    /** Kind of explosion at an impact. */
    private enum Blast { SMALL, DASH, BIG, GROUND, MEGA, SKY }

    /** Striking point at an impact tick, in blocks relative to the attacker: right, forward, up. */
    private record Impact(int tick, double right, double forward, double up, Blast blast) {}

    /**
     * Where each attack explodes. The points are the fist / knee / heel of the animations at their impact frame
     * (tools/efanim/anims_m1.py, fx_points(), rig units x 0.9), pushed a little forward to the contact point.
     */
    private static Impact[] impacts(CombatAction action) {
        CombatConfig cfg = CombatConfig.get();
        return switch (action) {
            case M1_1 -> new Impact[]{new Impact(cfg.m1Startup[0], -0.44, 1.15, 1.07, Blast.SMALL)}; // right hook, arm extended
            case M1_2 -> new Impact[]{new Impact(cfg.m1Startup[1], 0.27, 1.2, 1.06, Blast.SMALL)};   // left hook, arm extended
            case M1_3 -> new Impact[]{new Impact(cfg.m1Startup[2], -0.28, 0.9, 0.85, Blast.SMALL)};  // left roundhouse kick, foot
            case M1_4 -> new Impact[]{new Impact(cfg.m1Startup[3], -0.26, 1.35, 0.74, Blast.BIG)};
            case M1_4_AIR_KICK -> new Impact[]{new Impact(cfg.airKickStartup, 0.14, 0.9, 0.1, Blast.GROUND)};
            case SKY_UPPERCUT -> new Impact[]{new Impact(cfg.skyGrabStartup, -0.3, 0.45, 1.85, Blast.SKY)}; // the fist going up
            case DASH_PUNCH -> new Impact[]{new Impact(cfg.dashPunchStartup, -0.37, 1.45, 0.67, Blast.DASH)}; // lunging right straight
            case ABILITY_EXPLOSIVE_PUNCH -> new Impact[]{new Impact(cfg.explosivePunchStartup, -0.45, 1.45, 0.62, Blast.MEGA)};
            case AIR_M1_1, AIR_M1_2, AIR_M1_3 -> new Impact[]{new Impact(cfg.m1Startup[action.comboIndex()], 0.0, 1.2, 1.0, Blast.SMALL)};
            default -> new Impact[0];
        };
    }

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

    private static Vec3 point(Entity e, Impact im) {
        float yaw = e.getYRot() * Mth.DEG_TO_RAD;
        Vec3 fwd = new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw));
        Vec3 right = new Vec3(-Mth.cos(yaw), 0, -Mth.sin(yaw));
        return e.position().add(right.scale(im.right)).add(fwd.scale(im.forward)).add(0, im.up, 0);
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
            for (Impact im : impacts(action)) {
                // one tick early: the pending list runs at the end of the client tick and the fist is already out
                PENDING.add(new Pending(entity, new int[]{Math.max(1, im.tick - 1)}, () -> {
                    ClientLevel l = level();
                    if (l == null || entity.isRemoved()) return;
                    Vec3 at = point(entity, im);
                    float yaw = entity.getYRot() * Mth.DEG_TO_RAD;
                    Vec3 dir = new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw));
                    switch (im.blast) {
                        case SMALL -> ExplosionFx.small(l, at, dir);
                        case DASH -> ExplosionFx.dashPunch(l, at, dir);
                        case BIG -> ExplosionFx.big(l, at, dir);
                        case GROUND -> ExplosionFx.ground(l, at);
                        case MEGA -> ExplosionFx.mega(l, at, dir, entity.position());
                        case SKY -> ExplosionFx.skyUppercut(l, at, entity.position().add(dir.scale(1.0)));
                    }
                }));
            }
            if (action == CombatAction.ABILITY_EXPLOSIVE_PUNCH) {
                // the fist charges, drawn back behind the shoulder, until the punch
                Impact fist = new Impact(0, 0.21, -0.38, 1.07, Blast.SMALL);
                for (int t = 2; t < CombatConfig.get().explosivePunchStartup - 1; t++) {
                    final int tt = t;
                    PENDING.add(new Pending(entity, new int[]{t}, () -> {
                        ClientLevel l = level();
                        if (l != null && !entity.isRemoved()) ExplosionFx.charge(l, point(entity, fist), tt);
                    }));
                }
            }
            if (action == CombatAction.M1_4) {
                // the fist charges (drawn back by the shoulder) until the lunge
                Impact fist = new Impact(0, 0.40, -0.23, 1.03, Blast.SMALL);
                for (int t = 1; t < CombatConfig.get().m1Startup[3] - 1; t++) {
                    final int tt = t;
                    PENDING.add(new Pending(entity, new int[]{t}, () -> {
                        ClientLevel l = level();
                        if (l != null && !entity.isRemoved()) ExplosionFx.charge(l, point(entity, fist), tt);
                    }));
                }
            }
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
            if (dir == DashDirection.FORWARD) {
                // explosive start: a white burst, a ground ring and debris thrown up
                level.addParticle(ModParticles.WIND_RING.get(), true, pos.x, pos.y + 0.08, pos.z, 0.0, 2.6, 0.0);
                level.addParticle(ModParticles.WIND_RING.get(), true, pos.x, pos.y + entity.getBbHeight() * 0.5, pos.z, d.x * 2.4, 0.0, d.z * 2.4);
                burst(ModParticles.IMPACT_PUFF.get(), pos.add(0, 0.9, 0), 10, 1.2, 0.12);
                net.minecraft.world.level.block.state.BlockState under = level.getBlockState(entity.blockPosition().below());
                if (!under.isAir()) {
                    var dust = new net.minecraft.core.particles.BlockParticleOption(net.minecraft.core.particles.ParticleTypes.BLOCK, under);
                    for (int i = 0; i < 16; i++) {
                        double a = level.random.nextDouble() * Math.PI * 2, sp = 0.1 + level.random.nextDouble() * 0.2;
                        level.addParticle(dust, pos.x, pos.y + 0.1, pos.z, Math.cos(a) * sp, 0.2 + level.random.nextDouble() * 0.25, Math.sin(a) * sp);
                    }
                }
                sound(pos, net.minecraft.sounds.SoundEvents.GENERIC_EXPLODE, 0.35f, 1.9f);
            }
        }
    }

    public static void onHit(Entity attacker, Entity target, HitKind kind, Vec3 pos) {
        ClientLevel level = level();
        if (level == null) return;
        RandomSource r = level.random;
        if (target != null) cancelPending(target); // a hit interrupts the target's own attack (and its blast)
        switch (kind) {
            case HIT -> {
                burst(ModParticles.IMPACT_SPARK.get(), pos, 8, 0.35, 0.25);
                burst(ModParticles.BLAST_EMBER.get(), pos, 6, 0.2, 0.3);
                SoundEvent s = switch (r.nextInt(3)) {
                    case 0 -> ModSounds.HIT_1.get();
                    case 1 -> ModSounds.HIT_2.get();
                    default -> ModSounds.HIT_3.get();
                };
                sound(pos, s, 0.9f, 0.95f + r.nextFloat() * 0.15f);
            }
            case FINISHER, KNOCKDOWN, MEGA_BLAST -> {
                // the blast itself is drawn at the impact tick of the attack (onAction); here: the target burns
                burst(ModParticles.IMPACT_SPARK.get(), pos, 18, 0.5, 0.45);
                burst(ModParticles.BIG_FIRE.get(), pos, 6, 0.5, 0.08);
                burst(ModParticles.BLAST_EMBER.get(), pos, 16, 0.4, 0.5);
                if (kind == HitKind.MEGA_BLAST) {
                    // the brief impact moment: strong shake for everybody close, deep punch sound
                    shake(pos, 1.5f, 14);
                    sound(pos, net.minecraft.sounds.SoundEvents.WARDEN_SONIC_BOOM, 0.9f, 0.75f);
                }
                if (target != null && (kind == HitKind.FINISHER || kind == HitKind.MEGA_BLAST)) {
                    // a trail of smoke and embers behind the target flying away
                    Entity t = target;
                    for (int k = 1; k <= (kind == HitKind.MEGA_BLAST ? 16 : 8); k += 2) {
                        later(k, () -> {
                            if (t.isRemoved() || level() == null) return;
                            Vec3 c = t.position().add(0, t.getBbHeight() * 0.5, 0);
                            burst(ModParticles.BLAST_SMOKE.get(), c, 2, 0.4, 0.02);
                            burst(ModParticles.BLAST_FIRE.get(), c, 2, 0.4, 0.03);
                            burst(ModParticles.BLAST_EMBER.get(), c, 3, 0.3, 0.15);
                        });
                    }
                }
                sound(pos, ModSounds.HIT_FINISHER.get(), 1.0f, 0.9f + r.nextFloat() * 0.1f);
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
            if (e.getValue()[0] % 4 == 0) {
                level.addParticle(ModParticles.BLAST_EMBER.get(), head.x, head.y, head.z, 0, 0.02, 0);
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
