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
    private static double shakePhase;
    /** 0.162: an unbroken tremble, as long as somebody asks for it every tick (rumble); it swells and dies away by itself. */
    private static float rumble, rumbleO, rumbleWanted;
    private static int rumbleClock;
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
        shakeOnly(pos, strength, ticks);
        // 0.65: a heavy blow bends the air round it (a wave facing the camera)
        Minecraft mc = Minecraft.getInstance();
        if (strength < 0.9f || mc.level == null) return;
        Vec3 c = pos.add(0, 0.4, 0);
        Vec3 n = mc.gameRenderer.getMainCamera().getPosition().subtract(c);
        if (n.lengthSqr() < 0.25 || n.lengthSqr() > 40 * 40) return;
        float k = Math.min(1.8f, strength);
        Distortion.add(c, n, 0.8f * k, 4.2f * k, mc.level.getGameTime() % 100000L, 9, 0.8f);
    }

    /** The shake (and the view's punch) alone, for blows that draw their own wave. */
    public static void shakeOnly(Vec3 pos, float strength, int ticks) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        double d = mc.player.position().distanceTo(pos);
        float amp = strength * (float) Math.max(0.0, 1.0 - d / 18.0);
        if (amp <= 0.02f) return;
        startShake(amp, ticks);
    }

    /** This tick the view trembles (degrees, about). */
    static void rumble(float degrees) {
        rumbleWanted = Math.max(rumbleWanted, degrees);
    }

    /** For the test run's log. */
    public static float rumbling() {
        return rumble;
    }

    private static void startShake(float amp, int ticks) {
        dev.bgblades.client.CineCam.impact(amp);
        if (amp >= shakeAmp * shakeTicks / Math.max(1f, shakeTotal)) {
            shakeAmp = amp;
            shakeTicks = shakeTotal = ticks;
            shakePhase = Math.random() * Math.PI * 2;
        }
    }

    /** The ground broken round a point, with no light at all (the dark moves: no Photon flash, no embers). */
    public static void groundFractureDark(ClientLevel level, Vec3 feet, double radius) {
        groundFractureDark(level, feet, radius, true);
    }

    /** smoke = false: the broken ground alone, without Epic Fight's cloud over it. */
    public static void groundFractureDark(ClientLevel level, Vec3 feet, double radius, boolean smoke) {
        if (GojoVoidFx.onWater(feet)) return;
        try {
            yesman.epicfight.api.utils.LevelUtil.circleSlamFracture(null, level, new Vec3(feet.x, feet.y - 0.5, feet.z), radius, false, !smoke);
        } catch (Throwable t) {
            // an Epic Fight version without the fracture
        }
    }

    /** Current shake offsets (pitch, yaw, roll) in degrees, for the camera event. */
    public static float[] cameraShake(float partialTick) {
        float[] blow = blowShake(partialTick);
        float a = rumbleO + (rumble - rumbleO) * partialTick;
        if (a < 0.005f) return blow;
        double t = rumbleClock + partialTick;
        float[] all = {(float) (0.6 * Math.sin(t * 2.9) + 0.4 * Math.sin(t * 5.3 + 1)) * a, (float) (0.6 * Math.sin(t * 2.5 + 2) + 0.4 * Math.sin(t * 4.7)) * a,
                (float) (0.5 * Math.sin(t * 2.1 + 4) + 0.3 * Math.sin(t * 4.1)) * a};
        if (blow != null) for (int i = 0; i < 3; i++) all[i] += blow[i];
        return all;
    }

    private static float[] blowShake(float partialTick) {
        if (shakeTicks <= 0) return null;
        float k = (shakeTicks - partialTick) / (float) shakeTotal;
        if (k <= 0) return null;
        float a = shakeAmp * k * k * 2.2f;
        // 0.65: the blow first (the view kicked up at once), then two waves on each axis that never repeat together
        double t = shakeTotal - shakeTicks + partialTick;
        return new float[]{(float) (0.75 * Math.cos(t * 2.3) + 0.35 * Math.sin(t * 4.9 + shakePhase)) * -a,
                (float) (0.6 * Math.sin(t * 2.0 + shakePhase) + 0.3 * Math.sin(t * 4.3)) * a,
                (float) (0.45 * Math.sin(t * 1.7 + shakePhase * 1.7) + 0.2 * Math.sin(t * 3.9)) * a};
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
            // the front foot driven into the ground with each blow
            if (!action.isGojos()) for (int tick : action.isDashPunch() ? new int[]{4} : new int[0]) laterOwned(entity, tick, () -> {
                ClientLevel lv = level();
                if (lv != null && !entity.isRemoved() && entity.onGround()) DustFx.step(lv, entity, forward(entity.getYRot()), 4);
            });
        } else if (action.isDash()) {
            DashDirection dir = switch (action) {
                case DASH_BACK -> DashDirection.BACK;
                case DASH_LEFT -> DashDirection.LEFT;
                case DASH_RIGHT -> DashDirection.RIGHT;
                default -> DashDirection.FORWARD;
            };
            sound(pos, ModSounds.DASH.get(), 0.8f, 0.95f + level.random.nextFloat() * 0.1f);
            Vec3 d = dir.vector(entity.getYRot());
            if (dev.bgblades.client.ClientCharacters.of(entity) == dev.bgblades.combat.CharacterType.GOJO) {
                // 0.84: a big shock wave as he goes, nothing trailing behind him (0.90: the small one is on the fist, GojoFx.fistWave)
                GojoFx.dash(level, entity, d);
                return;
            }
            if (dir == DashDirection.LEFT || dir == DashDirection.RIGHT || !dev.bgblades.client.ClientCharacters.of(entity).moves()) { // (0.144: Igris: dust alone)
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

    /** Runs an effect later unless the owner is hit or starts something else first. */
    private static void laterOwned(Entity owner, int ticks, Runnable run) {
        PENDING.add(new Pending(owner, new int[]{ticks}, run));
    }

    public static void onHit(Entity attacker, Entity target, HitKind kind, Vec3 pos) {
        onHit(attacker, target, kind, pos, null, 0);
    }

    public static void onHit(Entity attacker, Entity target, HitKind kind, Vec3 pos, CombatAction action, int window) {
        ClientLevel level = level();
        if (level == null) return;
        RandomSource r = level.random;
        if (target != null && kind != HitKind.GROUND_SLAM) {
            cancelPending(target); // a hit interrupts the target's own attack
        }
        if (action != null && action.isAttack() && (kind == HitKind.HIT || kind == HitKind.FINISHER || kind == HitKind.KNOCKDOWN)) {
            BladeFx.landed(level, attacker, target, pos, action, window);
            // 0.65: every blow is felt by the two of them, and a body thrown away drags the air and the dust after it
            Entity me = Minecraft.getInstance().player;
            if (me != null && (attacker == me || target == me)) shakeOnly(pos, target == me ? 0.4f : 0.24f, 4);
            if (kind == HitKind.FINISHER && target != null && !dev.bgblades.combat.AkazaM1.is(action)) thrownWake(target);
            return;
        }
        switch (kind) {
            case GROUND_SLAM -> {
                if (target != null && MuichiroFx.fell(level, target)) return; // (0.174: dust and earth only, no blood, no glowing cracks)
                if (target != null) BladeFx.groundSlam(level, target);
                if (target != null) groundFracture(level, target);
                sound(pos, ModSounds.LAND_HEAVY.get(), 1.0f, 0.75f);
            }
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
    static void groundFracture(ClientLevel level, Entity target) {
        Vec3 c = target.position();
        if (GojoVoidFx.onWater(c)) return;
        // the block under the feet (the slam starts from the ground block, not from the air above it)
        Vec3 ground = new Vec3(c.x, c.y - 0.5, c.z);
        try {
            yesman.epicfight.api.utils.LevelUtil.circleSlamFracture(null, level, ground, 2.6, false, false);
        } catch (Throwable t) {
            // an Epic Fight version without the fracture: the explosion and the dirt are still there
        }
    }

    /** Streaks of air behind a body thrown away, dust off the ground where it skims it. */
    private static void thrownWake(Entity t) {
        for (int k = 1; k <= 14; k++) {
            later(k, () -> {
                ClientLevel lv = level();
                if (lv == null || t.isRemoved()) return;
                Vec3 mv = t.position().subtract(t.xo, t.yo, t.zo);
                if (mv.lengthSqr() < 0.02) return;
                RandomSource r = lv.random;
                for (int i = 0; i < 3; i++) {
                    Vec3 p = t.position().subtract(mv.scale(r.nextDouble()))
                            .add((r.nextDouble() - 0.5) * 0.7, r.nextDouble() * t.getBbHeight(), (r.nextDouble() - 0.5) * 0.7);
                    lv.addParticle(ModParticles.DASH_TRAIL.get(), p.x, p.y, p.z, -mv.x * 0.08, 0.01, -mv.z * 0.08);
                }
                Vec3 flat = new Vec3(mv.x, 0, mv.z);
                boolean low = !lv.getBlockState(net.minecraft.core.BlockPos.containing(t.getX(), t.getY() - 0.8, t.getZ())).isAir();
                if (low && flat.lengthSqr() > 1e-4) DustFx.trail(lv, t, flat.normalize(), 0);
            });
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
            rumble = rumbleO = rumbleWanted = 0;
            return;
        }
        rumbleClock = (rumbleClock + 1) % 100000;
        rumbleO = rumble;
        rumble += (rumbleWanted - rumble) * 0.35f;
        if (rumbleWanted == 0 && rumble < 0.01f) rumble = 0;
        rumbleWanted = 0;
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
        BloodStains.clear();
        BloodScreen.clear();
        SeveredLimbs.clear();
        dev.bgblades.client.ClientLimbs.clear();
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
