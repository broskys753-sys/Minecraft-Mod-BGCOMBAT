package dev.bgblades.client.fx;

import dev.bgblades.BGBlades;
import dev.bgblades.client.animation.AnimationSystem;
import dev.bgblades.combat.GenosShotSystem;
import dev.bgblades.combat.GojoShotSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import static dev.bgblades.combat.GenosShotSystem.LEAVE;
import static dev.bgblades.combat.GenosShotSystem.READY;
import static dev.bgblades.combat.GenosShotSystem.REACH;
import static dev.bgblades.combat.GenosShotSystem.SPEED;

/**
 * 0.228: Genos' third ability as it is seen: the right hand opens (open: FighterSkin, GenosHand), sparks run into the orange circle of its palm, the ball of fire grows there and stays;
 * it flies with a tail of fire, bursts, and on a block leaves soot, embers in its cracks at first (Scar: laid on every face round the place, no block is changed).
 * The pieces of fire: GenosFire; the light of his arms, the thrusters: GenosFx. The server's part: combat/GenosShotSystem.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, value = Dist.CLIENT)
public final class GenosShotFx {
    private static final Vec3 UP = new Vec3(0, 1, 0);
    /** How large it is in his hand (radius): no larger than the orange circle of the palm, it swells to BALL and more once it is thrown (the user's wish). */
    private static final double HELD = 0.085;
    /** The streams of fire that run into the palm while it is made: how many at a time, how long each takes (ticks), when the first sets out. */
    private static final int STREAMS = 24, RUNS = 10, FROM = 5;
    /** Its radius (blocks), what part of its picture the body fills (kind 12 of ge_fire), when it begins. */
    private static final double BALL = 0.29, BODY = 0.62;
    private static final int LIT = 8;
    /** The soot: how far it reaches, how long it stays (30 seconds), fades; how long its embers glow; how many there may be. */
    private static final double WIDE = 2.3;
    private static final int STAYS = 600, FADES = 90, EMBERS = 90, MOST = 44;

    private static final class Run {
        final int owner;
        final float born;
        float left = -1;
        boolean asked;
        /** 0.246: jumped into it: how high he is held, how fast he goes there; how much of it there is (thrusters, legs), 0..1; when he lets go of the height. */
        boolean air;
        double top, vy;
        float up, upBefore, fired = -1;
        Vec3[] nozzles;
        int seen = -9;

        Run(int owner, float born) {
            this.owner = owner;
            this.born = born;
        }
    }

    private static final class Ball {
        Vec3 from, dir, end, normal;
        float born, seed;
        int what = GojoShotSystem.LEAVES;
        /** How far it can go for all this client knows, or how far it went. */
        double far;

        double gone(float time) {
            return Mth.clamp((time - born) * SPEED, 0, far);
        }
    }

    /** One face it lies on. */
    private record Tile(BlockPos on, Vec3[] at, float[] u, float[] v, float dim) {}

    static final class Scar {
        final List<Tile> tiles = new ArrayList<>();
        Vec3 at, normal;
        float born, seed;
        double wide = WIDE;
        /** 0.234: SCAR, or LAVA: melted ground (GenosUltFx says how much); how long it is there. */
        int kind = GenosFire.SCAR, stays = STAYS;
    }

    private static final Map<Integer, Run> ALL = new HashMap<>();
    private static final Map<Integer, Ball> BALLS = new HashMap<>();
    private static final List<Scar> SCARS = new ArrayList<>();
    private static ClientLevel where;
    private static int clock;

    private GenosShotFx() {}

    // ================================================================== who, when
    static boolean busy(int id) {
        return ALL.containsKey(id);
    }

    static boolean idle() {
        return ALL.isEmpty() && BALLS.isEmpty() && SCARS.isEmpty();
    }

    static void clear() {
        ALL.clear();
        BALLS.clear();
        SCARS.clear();
    }

    /** The view goes over his shoulder (ShoulderCam). */
    public static boolean aiming(Entity e) {
        Run c = ALL.get(e.getId());
        return c != null && (c.left < 0 || clock - c.left < 14);
    }

    /** Once a tick: true = the key has come up while he holds it: to be told to the server (once). */
    public static boolean letGo(LivingEntity e, boolean down) {
        Run c = ALL.get(e.getId());
        if (c == null || c.asked || down) return false;
        c.asked = true;
        return true;
    }

    /** How far his right hand is open: 0 = a fist, 1 = the fingers spread. */
    public static float open(LivingEntity e, float partial) {
        Run c = ALL.isEmpty() ? null : ALL.get(e.getId());
        if (c == null) return 0;
        float t = clock + partial, k = Mth.clamp((t - c.born - 2.5f) / 4.5f, 0, 1);
        if (c.left >= 0) k = 1 - Mth.clamp((t - c.left - 9) / 6, 0, 1);
        return k * k * (3 - 2 * k);
    }

    /** 0.246: how far he hangs on his thrusters, 0..1 (his legs: BGAnimations.hang; the nozzles on his back). */
    public static float aloft(LivingEntity e, float partial) {
        Run c = ALL.isEmpty() ? null : ALL.get(e.getId());
        return c == null || !c.air ? 0 : soft(Mth.lerp(partial, c.upBefore, c.up));
    }

    /** The thrusters as he is drawn (GenosFx.posed). */
    static void posed(LivingEntity e, java.util.function.BiFunction<Integer, Vec3, Vec3> to) {
        Run c = ALL.isEmpty() ? null : ALL.get(e.getId());
        if (c == null || !c.air) return;
        Vec3[] n = GenosGrabFx.nozzles(to);
        if (n == null) return;
        c.nozzles = n;
        c.seen = clock;
    }

    /** How hard they push (blocks of flame): up; enough to hang there; down. */
    private static float thrust(Run c, float partial) {
        return Mth.lerp(partial, c.upBefore, c.up) * (0.85f + 4.0f * (float) Mth.clamp(c.vy, -0.08, 0.35));
    }

    /** Every tick: up there, held, down again. */
    private static void hover(Minecraft mc, ClientLevel level, Run c, LivingEntity a, int t) {
        int since = c.fired < 0 ? -1 : (int) (clock - c.fired);
        a.fallDistance = 0;
        boolean down = since > GenosShotSystem.LOWER && a.onGround();
        c.upBefore = c.up;
        c.up = Mth.clamp(c.up + (down ? -0.34f : 0.25f), 0, 1);
        double was = c.vy;
        c.vy = GenosShotSystem.climb(a, c.vy, c.top, since);
        if (a == mc.player) a.setDeltaMovement(0, c.vy, 0);
        RandomSource r = level.random;
        Vec3 o = a.position();
        float k = GojoFx.near(a);
        if (t == 1) {
            Vec3 p = o.add(0, 0.2, 0);
            for (int i = 0; i < 8; i++) GenosFx.bit(GenosFire.BLOOM, p, 0.3f * k, (0.6f + 0.6f * r.nextFloat()) * k, r.nextFloat(), 8 + r.nextInt(6), 0.9f).vel(new Vec3(0, -0.10, 0).add(GojoFx.sph(r, 0.13)), 0.15f, 0);
            GenosFx.bit(GenosFire.RING, GenosBlazeFx.ground(level, o, o.y).add(0, 0.08, 0), 0.5f, 3.2f, 0, 9, 0.7f).dir(UP);
            EffectsManager.shakeOnly(p, 0.35f, 4);
            GojoFx.sound(level, p, SoundEvents.FIREWORK_ROCKET_LAUNCH, 0.8f, 0.7f);
            GojoFx.sound(level, p, SoundEvents.BLAZE_SHOOT, 0.4f, 0.7f);
        }
        if (c.up < 0.3f) return;
        if (t % 2 == 0) GenosFlyFx.blown(level, r, o);
        if (t % 6 == 1) GojoFx.sound(level, o, SoundEvents.BLAZE_SHOOT, 0.12f, 0.5f + 0.1f * r.nextFloat());
        if (t % 9 == 4) GojoFx.sound(level, o, SoundEvents.FIRECHARGE_USE, 0.12f, 0.55f);
        if (c.nozzles != null && clock - c.seen < 2 && k >= 1) for (int i = 0; i < c.nozzles.length / 2; i++) {
            if ((t + i) % 3 != 0) continue;
            Vec3 n = c.nozzles[2 * i], w = c.nozzles[2 * i + 1].subtract(n).normalize();
            GenosFx.sparks(r, n.add(w.scale(0.4)), w, 1, 0.22, 0.3, 0.08f);
            if (i < 2) GenosFx.smoke(r, n.add(w.scale(0.9)), w.scale(0.05), 0.28f, 1, 14, 0.25f);
        }
    }

    /** The key has come up (AkazaFx). */
    static void fired(int owner) {
        Run c = ALL.get(owner);
        if (c != null) c.fired = clock;
    }

    static boolean high(int owner) {
        Run c = ALL.get(owner);
        return c != null && c.air;
    }

    static void start(ClientLevel level, int owner, boolean air) {
        if (!(level.getEntity(owner) instanceof LivingEntity a)) return;
        Run c = new Run(owner, clock);
        if (air) {
            c.air = true;
            c.top = GenosShotSystem.top(a);
            c.vy = Math.max(0, a.getDeltaMovement().y);
        }
        ALL.put(owner, c);
        GojoFx.sound(level, a.position(), SoundEvents.PISTON_EXTEND, 0.3f, 1.6f);
        GojoFx.sound(level, a.position(), SoundEvents.PISTON_CONTRACT, 0.2f, 2f);
    }

    static void end(ClientLevel level, int owner) {
        Run c = ALL.remove(owner);
        if (c != null && c.left < 0 && level.getEntity(owner) instanceof LivingEntity a) {
            // struck out of it: the fire goes up in smoke
            Vec3 p = middle(a, 1f);
            for (int i = 0; i < 6; i++) GenosFx.smoke(level.random, p, UP.scale(0.04), 0.4f, i * 0.5f, 18, 0.5f);
            GojoFx.sound(level, p, SoundEvents.FIRE_EXTINGUISH, 0.5f, 1.1f);
            if (AnimationSystem.current(a) != null && AnimationSystem.current(a).isGenosShot()) AnimationSystem.stopAction(a);
        }
    }

    /** Every frame: his body is turned where he looks. */
    static void face(ClientLevel level) {
        for (Run c : ALL.values()) if (level.getEntity(c.owner) instanceof LivingEntity a) {
            if (a == Minecraft.getInstance().player) {
                a.setYHeadRot(a.getYRot());
                a.yHeadRotO = a.yRotO;
            }
            a.setYBodyRot(a.getYHeadRot());
            a.yBodyRotO = a.yHeadRotO;
        }
    }

    private static float soft(float u) {
        u = Mth.clamp(u, 0, 1);
        return u * u * (3 - 2 * u);
    }

    /** How big it is, 1 = whole. */
    private static float size(float t) {
        return soft((t - LIT) / (READY - LIT)) * 0.94f + 0.06f * Mth.clamp(t - LIT, 0, 1);
    }

    /** The middle of the ball: off the open palm, along his look. */
    private static Vec3 middle(LivingEntity a, float partial) {
        Vec3 look = a.getViewVector(partial);
        return GenosFx.palm(a, a.getEyePosition(partial).add(look.scale(0.9)).add(0, -0.25, 0)).add(look.scale(HELD * GojoFx.near(a) + 0.02));
    }

    // ================================================================== the ball on its way
    /** ShotMsg (its ids begin at GenosShotSystem.IDS). */
    public static void onShot(int owner, int id, int what, Vec3 pos, Vec3 dir) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        if (what == GojoShotSystem.LEAVES) {
            Vec3 from = pos;
            if (level.getEntity(owner) instanceof LivingEntity a) {
                Vec3 p = middle(a, 1f);
                if (p.distanceToSqr(pos) < 3) from = p;
                leave(level, a, from, dir);
            }
            Ball b = new Ball();
            b.from = from;
            b.dir = pos.add(dir.scale(REACH)).subtract(from).normalize(); // (from the very hand, to where the server's goes)
            b.born = clock;
            b.seed = level.random.nextFloat();
            var wall = level.clip(new ClipContext(from, from.add(b.dir.scale(REACH)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, level.getEntity(owner)));
            b.far = wall.getType() == HitResult.Type.MISS ? REACH : wall.getLocation().distanceTo(from);
            BALLS.put(id, b);
            Run c = ALL.get(owner);
            if (c != null) c.left = clock;
            return;
        }
        Ball b = BALLS.get(id);
        if (b == null) return;
        b.what = what;
        b.end = pos;
        b.normal = what == GojoShotSystem.WALL ? dir : b.dir.scale(-1);
        b.far = pos.distanceTo(b.from);
        if (b.far > 0.05) b.dir = pos.subtract(b.from).normalize();
    }

    private static void leave(ClientLevel level, LivingEntity a, Vec3 p, Vec3 f) {
        RandomSource r = level.random;
        float k = GojoFx.near(a);
        GenosFx.bit(GenosFire.BURST, p, 0.8f * k, 2.0f * k, 0, 7, 1).vel(f.scale(0.08), 0, 0);
        GenosFx.bit(GenosFire.GLOW, p, 3.4f * k, 2.2f * k, 0, 6, 0.9f);
        GenosFx.bit(GenosFire.RING, p, 0.4f * k, 3.0f * k, 0, 8, 1).dir(f);
        GenosFx.bit(GenosFire.RING, p.add(f.scale(0.9)), 0.3f * k, 1.8f * k, 1, 7, 0.8f).dir(f);
        GenosFx.sparks(r, p, f, 16, 0.4, 0.4, 0.14f * k);
        for (int i = 0; i < 5; i++) GenosFx.smoke(r, p.subtract(f.scale(0.3)), f.scale(-0.03).add(0, 0.03, 0), 0.4f * k, 2 + i * 0.6f, 20, 0.45f);
        GenosFx.dust(level, r, a.position(), f.scale(-1), 10);
        Distortion.add(p, f, 0.4f * k, 2.8f * k, GojoFx.real(), 8, 0.8f);
        EffectsManager.shakeOnly(p, 0.6f, 6);
        GojoFx.sound(level, p, SoundEvents.BLAZE_SHOOT, 0.9f, 0.7f);
        GojoFx.sound(level, p, SoundEvents.FIREWORK_ROCKET_LAUNCH, 0.8f, 0.7f);
        GojoFx.sound(level, p, SoundEvents.GENERIC_EXPLODE, 0.35f, 1.7f);
    }

    private static void burst(ClientLevel level, Ball b) {
        RandomSource r = level.random;
        Vec3 n = b.normal, p = b.end.add(n.scale(0.35));
        if (b.what == GojoShotSystem.OUT) {
            GenosFx.bit(GenosFire.BURST, p, 0.8f, 1.8f, 0, 9, 0.9f);
            for (int i = 0; i < 5; i++) GenosFx.smoke(r, p, UP.scale(0.03), 0.6f, i * 0.5f, 22, 0.4f);
            return;
        }
        GenosFx.bit(GenosFire.BURST, p, 1.6f, 4.4f, 0, 12, 1).vel(n.scale(0.05), 0, 0);
        GenosFx.bit(GenosFire.BURST, p.add(n.scale(0.5)), 1.0f, 3.0f, 1.2f, 12, 0.95f).vel(n.scale(0.08).add(0, 0.03, 0), 0, 0);
        GenosFx.bit(GenosFire.GLOW, p, 8f, 5f, 0, 9, 0.95f);
        GenosFx.bit(GenosFire.RING, p, 0.9f, 6.2f, 0, 10, 1).dir(n);
        for (int i = 0; i < 10; i++) {
            Vec3 out = n.scale(0.7).add(GojoFx.sph(r, 1.0));
            if (out.dot(n) < 0.1) out = out.add(n);
            GenosFx.bit(GenosFire.JET, p.add(out.normalize().scale(0.2)), 1.2f, 2.0f + 1.2f * r.nextFloat(), r.nextFloat(), 7 + r.nextInt(4), 0.95f).dir(out).wide(0.38f);
        }
        GenosFx.sparks(r, p, n.scale(0.8).add(0, 0.35, 0), 46, 0.42, 0.7, 0.18f);
        for (int i = 0; i < 14; i++) GenosFx.smoke(r, p.add(GojoFx.sph(r, 1.0)), n.scale(0.05).add(GojoFx.sph(r, 0.09)).add(0, 0.045, 0), 1.0f, 4 + r.nextFloat() * 7, 32, 0.6f);
        GenosFx.shimmer(p, 34);
        Distortion.add(p, n, 0.8f, 6.0f, GojoFx.real(), 11, 1f);
        EffectsManager.shakeOnly(p, 1.0f, 9);
        GojoFx.sound(level, p, SoundEvents.GENERIC_EXPLODE, 1.3f, 0.95f);
        GojoFx.sound(level, p, SoundEvents.BLAZE_SHOOT, 0.7f, 0.6f);
        if (b.what >= 0) GenosFx.thrown(b.what);
        if (b.what == GojoShotSystem.WALL) scar(level, b.end, b.normal, WIDE, 0);
    }

    // ================================================================== what it leaves on the blocks
    /** On every face that looks the way of the one it struck, a block higher or two lower too. */
    static Scar scar(ClientLevel level, Vec3 end, Vec3 normal, double wide, float after) {
        Direction side = Direction.getNearest(normal.x, normal.y, normal.z), across = side.getAxis() == Direction.Axis.Y ? Direction.EAST : Direction.UP, along = side.getAxis() == Direction.Axis.X ? Direction.SOUTH : side.getAxis() == Direction.Axis.Y ? Direction.SOUTH : Direction.EAST;
        Scar s = new Scar();
        s.at = end;
        s.wide = wide;
        s.normal = Vec3.atLowerCornerOf(side.getNormal());
        s.born = clock + after;
        s.seed = level.random.nextFloat();
        double lift = 0.012 + 0.0012 * (SCARS.size() % 8);
        BlockPos base = BlockPos.containing(end.subtract(s.normal.scale(0.05)));
        int far = (int) Math.ceil(wide);
        for (int i = -far; i <= far; i++) for (int j = -far; j <= far; j++) for (int d = 1; d >= -2; d--) {
            BlockPos on = base.relative(across, i).relative(along, j).relative(side, d), front = on.relative(side);
            VoxelShape shape = level.getBlockState(on).getCollisionShape(level, on);
            if (shape.isEmpty()) continue;
            if (level.getBlockState(front).isCollisionShapeFullBlock(level, front)) break; // (covered: nothing to be seen in this column from here)
            AABB box = shape.bounds().move(on);
            boolean up = side.getAxisDirection() == Direction.AxisDirection.POSITIVE;
            Vec3[] at = new Vec3[4];
            float[] u = new float[4], v = new float[4];
            for (int q = 0; q < 4; q++) {
                boolean a = q == 1 || q == 2, c = q > 1;
                double x = side.getAxis() == Direction.Axis.X ? up ? box.maxX : box.minX : (side.getAxis() == Direction.Axis.Y ? a : c) ? box.maxX : box.minX;
                double y = side.getAxis() == Direction.Axis.Y ? up ? box.maxY : box.minY : a ? box.maxY : box.minY;
                double z = side.getAxis() == Direction.Axis.Z ? up ? box.maxZ : box.minZ : c ? box.maxZ : box.minZ;
                Vec3 p = new Vec3(x, y, z), o = p.subtract(end);
                at[q] = p.add(s.normal.scale(lift));
                u[q] = (float) (0.5 + 0.5 * o.dot(Vec3.atLowerCornerOf(across.getNormal())) / wide);
                v[q] = (float) (0.5 + 0.5 * o.dot(Vec3.atLowerCornerOf(along.getNormal())) / wide);
            }
            s.tiles.add(new Tile(on, at, u, v, 1 - 0.22f * (float) Math.min(2, Math.abs(at[0].subtract(end).dot(s.normal)))));
            break;
        }
        SCARS.add(s);
        if (SCARS.size() > MOST) SCARS.remove(0);
        return s;
    }

    // ================================================================== tick
    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || mc.isPaused()) return;
        if (mc.level != where) {
            clear();
            where = mc.level;
        }
        if (mc.level == null) return;
        clock++;
        if (idle()) return;
        ClientLevel level = mc.level;
        for (Iterator<Run> it = ALL.values().iterator(); it.hasNext(); ) {
            Run c = it.next();
            if (!(level.getEntity(c.owner) instanceof LivingEntity a) || !a.isAlive()) {
                it.remove();
                continue;
            }
            hold(mc, level, c, a, (int) (clock - c.born));
        }
        for (Iterator<Ball> it = BALLS.values().iterator(); it.hasNext(); ) {
            Ball b = it.next();
            double gone = b.gone(clock);
            if (b.end != null && gone >= b.far - 1e-4) {
                burst(level, b);
                it.remove();
                continue;
            }
            if (clock - b.born > REACH / SPEED + 20) {
                it.remove();
                continue;
            }
            // what it loses on its way
            RandomSource r = level.random;
            Vec3 p = b.from.add(b.dir.scale(gone)), back = b.dir.scale(-1);
            GenosFx.sparks(r, p, back.add(0, 0.1, 0), 3, 0.16, 0.8, 0.10f);
            GenosFx.smoke(r, p.add(back.scale(0.8)), new Vec3(0, 0.02, 0), 0.5f, 1.5f, 18, 0.35f);
            if ((clock - (int) b.born) % 4 == 2) GenosFx.bit(GenosFire.RING, p, 0.5f, 1.9f, 0, 7, 0.45f).dir(b.dir);
            if ((clock - (int) b.born) % 5 == 1) GojoFx.sound(level, p, SoundEvents.FIRE_AMBIENT, 1.2f, 0.7f);
        }
        SCARS.removeIf(s -> clock - s.born > s.stays || s.tiles.isEmpty());
        for (Scar s : SCARS) {
            float age = clock - s.born;
            // (a block that is gone takes its soot along)
            if ((int) age % 10 == 0) s.tiles.removeIf(t -> level.getBlockState(t.on).getCollisionShape(level, t.on).isEmpty());
            RandomSource r = level.random;
            if (s.tiles.isEmpty() || age > EMBERS) continue;
            Vec3 p = s.tiles.get(r.nextInt(s.tiles.size())).at[r.nextInt(4)];
            if (age < 0 || p.distanceTo(s.at) > s.wide * 0.7) continue;
            if (age < 46) GenosFx.bit(GenosFire.JET, p, 0.25f, 0.35f + 0.35f * r.nextFloat(), r.nextFloat(), 8 + r.nextInt(5), 0.8f).dir(UP.add(s.normal.scale(0.4))).wide(0.55f);
            if ((int) age % 3 == 0) GenosFx.smoke(r, p, new Vec3(0, 0.035, 0).add(s.normal.scale(0.01)), 0.35f, 0, 26, 0.35f * (1 - age / EMBERS));
        }
    }

    private static void hold(Minecraft mc, ClientLevel level, Run c, LivingEntity a, int t) {
        if (c.air) hover(mc, level, c, a, t);
        else if (a == mc.player) a.setDeltaMovement(0, Math.min(0, a.getDeltaMovement().y), 0);
        if (c.left >= 0) return;
        GenosFx.keep(a);
        RandomSource r = level.random;
        float k = GojoFx.near(a);
        Vec3 p = middle(a, 1f);
        if (t == LIT) {
            GojoFx.sound(level, p, SoundEvents.FIRECHARGE_USE, 0.6f, 0.8f);
            GojoFx.sound(level, p, SoundEvents.RESPAWN_ANCHOR_CHARGE, 0.4f, 1.5f);
        }
        if (t >= LIT - 2 && t < READY) for (int i = 0; i < 3; i++) {
            // drawn in from all round
            Vec3 o = GojoFx.sph(r, 1).normalize().scale((0.9 + 0.5 * r.nextFloat()) * k);
            GenosFx.bit(GenosFire.SPARK, p.add(o), 0.14f * k, 0.08f * k, r.nextFloat(), 5, 0.95f).wide(0.05f * k).vel(o.scale(-1 / 5.5), 0, 0);
        }
        if (t == READY) {
            GenosFx.bit(GenosFire.RING, p, 0.4f * k, 2.4f * k, 0, 8, 0.9f).dir(a.getLookAngle());
            GenosFx.bit(GenosFire.GLOW, p, 2.6f * k, 1.6f * k, 0, 6, 0.7f);
            Distortion.add(p, a.getLookAngle(), 0.3f * k, 1.8f * k, GojoFx.real(), 7, 0.5f);
            GojoFx.sound(level, p, SoundEvents.BLAZE_SHOOT, 0.4f, 1.4f);
        }
        if (t < READY) return;
        if (t % 2 == 0) GenosFx.sparks(r, p, UP, 1, 0.09, 0.9, 0.07f * k);
        if (t % 7 == 0) GenosFx.smoke(r, p.add(0, 0.3 * k, 0), new Vec3(0, 0.03, 0), 0.24f * k, 0, 16, 0.25f);
        if ((t - READY) % 16 == 0) GojoFx.sound(level, p, SoundEvents.FIRE_AMBIENT, 0.8f, 1.1f);
        if ((t - READY) % 40 == 20) GojoFx.sound(level, p, SoundEvents.BLAZE_BURN, 0.35f, 0.8f);
    }

    // ================================================================== drawing (inside GenosFire's batch: GenosFx.onRender)
    static void draw(float ignored, float partial) {
        if (idle()) return;
        Minecraft mc = Minecraft.getInstance();
        float time = clock + partial;
        for (Scar s : SCARS) {
            float age = time - s.born, k = Mth.clamp(age / EMBERS, 0, 1), there = Mth.clamp((s.stays - age) / FADES, 0, 1) * Mth.clamp(age / 2, 0, 1);
            if (s.kind == GenosFire.LAVA) {
                k = GenosUltFx.melted(age);
                there = GenosUltFx.there(age);
            }
            for (Tile t : s.tiles) GenosFire.tile(s.kind, t.at, t.u, t.v, s.seed, k, there * t.dim);
        }
        for (Run c : ALL.values()) {
            float t = time - c.born;
            if (c.air && c.nozzles != null && clock - c.seen < 2 && c.up > 0.02f && !(mc.player != null && c.owner == mc.player.getId() && mc.getCameraEntity() == mc.player && mc.options.getCameraType().isFirstPerson())) GenosGrabFx.jet(c.nozzles, thrust(c, partial), time); // (0.246)
            if (c.left >= 0 || t < FROM || !(mc.level.getEntity(c.owner) instanceof LivingEntity a)) continue;
            if (t < READY + 1) streams(c, a, t, partial);
            if (t < LIT) continue;
            orb(middle(a, partial), HELD * size(t) * GojoFx.near(a), (c.owner * 0.37f) % 1f, 1);
        }
        for (Ball b : BALLS.values()) {
            double gone = b.gone(time);
            if (b.end != null && gone >= b.far) continue;
            Vec3 p = b.from.add(b.dir.scale(gone));
            double tail = Math.min(3.4, gone);
            if (tail > 0.3) {
                GenosFire.along(GenosFire.JET, p.add(b.dir.scale(0.25)), b.dir.scale(-tail - 0.25), 1.35f, b.seed, 0, 1, false);
                GenosFire.along(GenosFire.JET, p, b.dir.scale(-tail * 0.7), 0.8f, 1 - b.seed, 0, 1, false);
            }
            orb(p, Mth.lerp(soft((float) gone / 5), HELD, BALL * 1.7), b.seed, 1);
        }
    }

    /** From every side, each on a bend of its own, faster the nearer it gets: the fire gathers in the circle of the palm. */
    private static void streams(Run c, LivingEntity a, float t, float partial) {
        Vec3 heart = middle(a, partial);
        float near = GojoFx.near(a);
        GenosFire.facing(GenosFire.GLOW, heart, 0.9f * near, 0, 0, 0, 0.8f * soft((t - FROM) / 6) * soft((READY + 1 - t) / 3));
        for (int i = 0; i < STREAMS; i++) {
            float u = t - FROM - i * (float) RUNS / STREAMS;
            int turn = Mth.floor(u / RUNS);
            if (u < 0 || FROM + i * (float) RUNS / STREAMS + (turn + 1) * RUNS > READY + 2) continue; // (all of them are in when it is whole)
            RandomSource r = RandomSource.create(c.owner * 7919L + (long) c.born * 131 + i * 977L + turn * 31L);
            r.nextFloat();
            Vec3 out = GojoFx.sph(r, 1).normalize(), side = out.cross(GojoFx.sph(r, 1)).normalize();
            double far = (0.9 + 0.7 * r.nextFloat()) * near, bend = (0.4 + 0.5 * r.nextFloat()) * near;
            float seed = r.nextFloat(), wide = (0.045f + 0.035f * r.nextFloat()) * near, k = u / RUNS - turn;
            // (the head is in at 0.7, the tail follows)
            double head = Math.min(1, Math.pow(k / 0.7, 1.5)), tail = Math.pow(Mth.clamp((k - 0.36) / 0.64, 0, 1), 1.5);
            if (head - tail < 0.02) continue;
            float there = Mth.clamp(k * 5, 0, 1);
            Vec3 last = null, half = null;
            float ul = 0;
            for (int n = 0; n <= 10; n++) {
                float v = n / 10f;
                double s = Mth.lerp(v, tail, head), left = 1 - s;
                Vec3 p = heart.add(out.scale(far * left)).add(side.scale(bend * Math.sin(Math.PI * left) * left));
                Vec3 way = out.scale(-far).add(side.scale(-bend * (Math.sin(Math.PI * left) + Math.PI * left * Math.cos(Math.PI * left))));
                Vec3 w = way.cross(p.subtract(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition()));
                w = w.lengthSqr() < 1e-8 ? Vec3.ZERO : w.normalize().scale(wide * (0.35 + 0.65 * Math.min(1, left * 2.5)));
                if (last != null) GenosFire.stretch(GenosFire.STREAM, last, half, ul, there, p, w, v, there, seed);
                last = p;
                half = w;
                ul = v;
            }
        }
    }

    private static void orb(Vec3 p, double rad, float seed, float strength) {
        GenosFire.facing(GenosFire.GLOW, p, (float) rad * 7.5f, 0, 0, 0, 0.55f * strength);
        GenosFire.facing(GenosFire.ORB, p, (float) (rad * 2 / BODY), 0, seed, 0, strength);
    }

    /** For the test run's log. */
    public static String debug(LivingEntity e) {
        Run c = ALL.get(e.getId());
        return String.format(java.util.Locale.ROOT, "open=%.2f %s balls=%d scars=%d tiles=%d", open(e, 0), c == null ? "-" : "t=" + (int) (clock - c.born) + (c.left >= 0 ? " left" : ""), BALLS.size(), SCARS.size(), SCARS.stream().mapToInt(s -> s.tiles.size()).sum());
    }
}
