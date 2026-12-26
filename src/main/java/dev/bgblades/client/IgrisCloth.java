package dev.bgblades.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.bgblades.BGBlades;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import yesman.epicfight.api.utils.math.OpenMatrix4f;
import yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.UnaryOperator;

/**
 * 0.144: Igris' cape and the plume of his helmet: real cloth and real hair, worked out in the world at every picture (about 240
 * small steps a second), nothing of it is an animation. The cape is a sheet of points held together along the threads, across them and
 * against folding, hanging from his shoulders; the plume is made of locks, stiff where they leave the helmet and loose at the tips.
 * Both have weight and inertia, are carried by the air they are dragged through (and by the wind, stronger under the open sky, in the
 * rain and in a storm), float in water, rest on his body as it is posed in this very picture and on the blocks around him; the plume lies on the cape.
 * Everything is computed in the space of the world; in the inventory (no world around him) a second one hangs in his own space.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, value = Dist.CLIENT)
public final class IgrisCloth {
    private static final ResourceLocation CAPE = tex("igris_cape"), PLUME = tex("igris_plume");
    /** The sheet: columns, rows; its width at the shoulders and at the hem, its length (model units: 16 pixels). */
    private static final int N = 17, M = 21, CLOTH = N * M;
    private static final double TOP = 15.6 / 16, HEM = 27.0 / 16, LONG = 23.2 / 16;
    /** The cuts of the hem: between which columns, from which row down (the same places as in tools/igrisskin.py: SLITS). */
    private static final int[] SLITS = {3, 7, 10, 13};
    private static final int SLIT_ROW = 14;
    /** The plume: locks, points of each. */
    private static final int LOCKS = 40, K = 18, HAIR = LOCKS * K, ALL = CLOTH + HAIR;
    /** How strongly each point of a lock keeps the bend it was given (share of the way back at every step). */
    private static final double[] STIFF = {1, 1, 0.45, 0.30, 0.19, 0.12, 0.070, 0.036, 0.015, 0.006, 0.0025, 0.001, 0, 0, 0, 0, 0, 0};
    private static final double GRAVITY = 17, STEP = 1 / 240.0;

    private static final Map<LivingEntity, IgrisCloth> WORLD = new WeakHashMap<>(), ALONE = new WeakHashMap<>();
    private static boolean inWorld;

    private static ResourceLocation tex(String name) {
        return new ResourceLocation(BGBlades.MOD_ID, "textures/entity/" + name + ".png");
    }

    @SubscribeEvent
    public static void onStage(RenderLevelStageEvent event) {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY) inWorld = true;
        else if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL) inWorld = false;
    }

    @SubscribeEvent
    public static void onRender(TickEvent.RenderTickEvent event) {
        inWorld = false;
    }

    // ================================================================== what it hangs from and rests on
    /** A rounded box of his body, at rest: which joint it follows (FighterSkin.JOINTS), its middle and half sizes; back = whatever is caught inside comes out behind. */
    private record Box(int joint, double x, double y, double z, double a, double b, double c, boolean back) {}

    private static Box box(int joint, double x0, double y0, double z0, double x1, double y1, double z1, boolean back) {
        return new Box(joint, (x0 + x1) / 32, (y0 + y1) / 32, (z0 + z1) / 32, (x1 - x0) / 32, (y1 - y0) / 32, (z1 - z0) / 32, back);
    }

    /** The joints of FighterSkin, then his sword. */
    private static final int SWORD = 12, PARTS = 13;

    private static final Box[] BODY = {
            box(11, -4.2, 18, -3.2, 4.2, 23.6, 2.4, true), box(10, -3.6, 12.5, -2.6, 3.6, 18.5, 2.2, true), box(1, -3.8, 9.2, -2.4, 3.8, 13.2, 2.4, true),
            box(6, 0.3, 5.6, -2.0, 4.0, 12, 1.9, false), box(8, -4.0, 5.6, -2.0, -0.3, 12, 1.9, false),
            box(7, 0.4, 0.3, -2.0, 3.8, 6, 1.9, false), box(9, -3.8, 0.3, -2.0, -0.4, 6, 1.9, false),
            box(2, 4.2, 18, -1.9, 8.0, 24.6, 1.9, false), box(4, -8.0, 18, -1.9, -4.2, 24.6, 1.9, false),
            box(3, 4.2, 11.8, -1.7, 7.7, 18, 1.7, false), box(5, -7.7, 11.8, -1.7, -4.2, 18, 1.7, false),
            box(0, -3.1, 24.5, -3.8, 3.1, 32.4, 3.4, false),
            box(SWORD, 4.35, 10.2, -39, 5.55, 14.9, -5, false)}; // (0.145: the blade; at rest it points ahead from his right fist)

    // ================================================================== the state
    private final double[] x = new double[ALL * 3], v = new double[ALL * 3], old = new double[ALL * 3], normal = new double[CLOTH * 3];
    /** Joint -> space (3 x 4), at the last picture, now, and at the step being worked out. */
    private final double[][] was = new double[PARTS][], now = new double[PARTS][], at = new double[PARTS][], back = new double[PARTS][], before = new double[PARTS][];
    private double scale = 1, clock;
    private long last;
    private boolean ready;
    private final int[] near = new int[HAIR];
    /** The blocks around him (x0 y0 z0 x1 y1 z1), looked up once a tick. */
    private double[] blocks = new double[0];
    private long looked = Long.MIN_VALUE;
    private double open, water;

    // the plume at rest: where each lock leaves the helmet and how it goes on (steps from point to point, in the space of the head)
    private static final double[] ROOT = new double[LOCKS * 3], REST = new double[HAIR * 3], SPREAD = new double[HAIR * 3], LENGTH = new double[LOCKS];
    private static final double[] THICK = new double[LOCKS], TURN = new double[LOCKS];

    static {
        java.util.Random r = new java.util.Random(144);
        for (int i = 0; i < LOCKS; i++) {
            double g = i * 2.39996, q = Math.sqrt((i + 0.5) / LOCKS), ox = Math.cos(g) * q, oz = Math.sin(g) * q;
            ROOT[i * 3] = ox * 0.95 / 16;
            ROOT[i * 3 + 1] = 33.2 / 16;
            ROOT[i * 3 + 2] = (1.4 + oz * 1.3) / 16;
            double len = (43 - 15 * Math.pow(r.nextDouble(), 1.4)) / 16, seg = len / (K - 1);
            LENGTH[i] = seg;
            THICK[i] = (1.05 + 0.5 * r.nextDouble()) / 16;
            TURN[i] = r.nextDouble() * 1.2 - 0.6;
            for (int k = 1; k < K; k++) {
                // up out of the helmet, over in a wide arch, down behind his back
                double t = Math.min(1, (k - 1) * seg * 16 / 25), up = Math.toRadians(Mth.lerp(Math.min(1, t / 0.62), 72 - 26 * oz, -80)), side = ox * 0.55 * (1 - t) + (r.nextDouble() - 0.5) * 0.12;
                double c = Math.cos(up), n = Math.sqrt(1 + side * side);
                REST[(i * K + k) * 3] = side / n * seg;
                REST[(i * K + k) * 3 + 1] = Math.sin(up) / n * seg;
                REST[(i * K + k) * 3 + 2] = c / n * seg;
                double w = Math.sin(Math.min(1, 0.25 + t) * Math.PI * 0.8) * 2.4 / 16;
                SPREAD[(i * K + k) * 3] = ox * w;
                SPREAD[(i * K + k) * 3 + 1] = -oz * w * 0.55;
                SPREAD[(i * K + k) * 3 + 2] = oz * w * 0.55;
            }
        }
    }

    // ================================================================== small matrices (rows: xx xy xz x0 | yx yy yz y0 | zx zy zz z0)
    private static double[] matrix(UnaryOperator<Vec3> f) {
        Vec3 o = f.apply(Vec3.ZERO), a = f.apply(new Vec3(1, 0, 0)).subtract(o), b = f.apply(new Vec3(0, 1, 0)).subtract(o), c = f.apply(new Vec3(0, 0, 1)).subtract(o);
        return new double[]{a.x, b.x, c.x, o.x, a.y, b.y, c.y, o.y, a.z, b.z, c.z, o.z};
    }

    /** null = flat (a limb that has been cut off). */
    private static double[] inverse(double[] m) {
        double a = m[5] * m[10] - m[6] * m[9], b = m[6] * m[8] - m[4] * m[10], c = m[4] * m[9] - m[5] * m[8], det = m[0] * a + m[1] * b + m[2] * c;
        if (Math.abs(det) < 1e-5) return null;
        double[] r = {a / det, (m[2] * m[9] - m[1] * m[10]) / det, (m[1] * m[6] - m[2] * m[5]) / det, 0, b / det, (m[0] * m[10] - m[2] * m[8]) / det, (m[2] * m[4] - m[0] * m[6]) / det, 0,
                c / det, (m[1] * m[8] - m[0] * m[9]) / det, (m[0] * m[5] - m[1] * m[4]) / det, 0};
        for (int i = 0; i < 12; i += 4) r[i + 3] = -(r[i] * m[3] + r[i + 1] * m[7] + r[i + 2] * m[11]);
        return r;
    }

    private static double tx(double[] m, double x, double y, double z) { return m[0] * x + m[1] * y + m[2] * z + m[3]; }
    private static double ty(double[] m, double x, double y, double z) { return m[4] * x + m[5] * y + m[6] * z + m[7]; }
    private static double tz(double[] m, double x, double y, double z) { return m[8] * x + m[9] * y + m[10] * z + m[11]; }

    // ================================================================== one picture
    static void draw(LivingEntity e, LivingEntityPatch<?> patch, OpenMatrix4f[] joints, Matrix4f sword, PoseStack.Pose ps, UnaryOperator<VertexConsumer> trace, MultiBufferSource buffer,
                     Vector4f tint, int overlay, int light, float partial) {
        if (joints[0] == null || joints[10] == null || joints[11] == null) return;
        boolean world = inWorld;
        double[] frame;
        if (world) {
            OpenMatrix4f model = patch.getModelMatrix(partial);
            Vec3 base = new Vec3(Mth.lerp(partial, e.xo, e.getX()), Mth.lerp(partial, e.yo, e.getY()), Mth.lerp(partial, e.zo, e.getZ()));
            frame = matrix(p -> BladeRenderer.toWorld(model, base, p));
        } else {
            frame = new double[]{1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0};
        }
        double[] out = inverse(frame);
        if (out == null) return;
        if (world && sword != null) dev.bgblades.client.fx.IgrisFx.blade(e, partial, p -> {
            org.joml.Vector3f q = sword.transformPosition(p.toVector3f());
            return new Vec3(tx(frame, q.x, q.y, q.z), ty(frame, q.x, q.y, q.z), tz(frame, q.x, q.y, q.z));
        });
        IgrisCloth c = (world ? WORLD : ALONE).computeIfAbsent(e, k -> new IgrisCloth());
        c.move(e, joints, sword, frame, world);
        c.paint(ps, trace, buffer, tint, overlay, light, out);
    }

    private void move(LivingEntity e, OpenMatrix4f[] joints, Matrix4f sword, double[] frame, boolean world) {
        long t = Util.getNanos();
        double dt = (t - last) / 1e9;
        if (ready && dt < 0.0012) return; // (drawn again in the same picture: a shadow, a copy of the screen)
        if (Minecraft.getInstance().isPaused() && ready) {
            last = t;
            return;
        }
        last = t;
        scale = Math.sqrt(frame[0] * frame[0] + frame[4] * frame[4] + frame[8] * frame[8]);
        for (int j = 0; j < PARTS; j++) {
            double[] was = now[j];
            OpenMatrix4f m = j == SWORD ? null : joints[j];
            now[j] = j == SWORD ? sword == null ? null : matrix(p -> {
                org.joml.Vector3f q = sword.transformPosition(p.toVector3f());
                return new Vec3(tx(frame, q.x, q.y, q.z), ty(frame, q.x, q.y, q.z), tz(frame, q.x, q.y, q.z));
            }) : m == null ? null : matrix(p -> {
                Vec3 q = OpenMatrix4f.transform(m, p);
                return new Vec3(tx(frame, q.x, q.y, q.z), ty(frame, q.x, q.y, q.z), tz(frame, q.x, q.y, q.z));
            });
            this.was[j] = was == null ? now[j] : was;
        }
        around(e, world);
        if (!ready || dt > 0.6) {
            hang();
            return;
        }
        // taken somewhere else at once (a command, a portal, a move that puts him behind somebody): all of it comes along
        double dx = now[11][3] - was[11][3], dy = now[11][7] - was[11][7], dz = now[11][11] - was[11][11];
        if (dx * dx + dy * dy + dz * dz > 9) {
            for (int i = 0; i < ALL * 3; i += 3) {
                x[i] += dx;
                x[i + 1] += dy;
                x[i + 2] += dz;
            }
            for (int j = 0; j < PARTS; j++) was[j] = now[j];
        }
        dt = Math.min(dt, 0.1);
        int n = Math.max(1, (int) Math.ceil(dt / STEP));
        neighbours();
        for (int i = 1; i <= n; i++) step(i / (double) n, dt / n, world);
    }

    /** From nothing: it hangs as it was cut, then falls into its folds. */
    private void hang() {
        for (int j = 0; j < PARTS; j++) was[j] = now[j];
        pose(1);
        double[] p = new double[3];
        for (int c = 0; c < N; c++) {
            anchor(c, p);
            for (int r = 0; r < M; r++) {
                int i = (r * N + c) * 3;
                double s = c / (N - 1.0) - 0.5, back = 0.02 + 0.10 * r / M + 0.03 * Math.cos(c * Math.PI);
                x[i] = p[0] + (at[11][0] * s * 0.5 * r / M + at[11][2] * back);
                x[i + 1] = p[1] - r * LONG / (M - 1) * scale;
                x[i + 2] = p[2] + (at[11][8] * s * 0.5 * r / M + at[11][10] * back);
            }
        }
        for (int i = 0; i < LOCKS; i++) {
            root(i);
            for (int k = 1; k < K; k++) {
                int q = (CLOTH + i * K + k) * 3, b = (i * K + k) * 3;
                for (int a = 0; a < 3; a++) x[q + a] = x[q - 3 + a] + at[0][a * 4] * REST[b] + at[0][a * 4 + 1] * REST[b + 1] + at[0][a * 4 + 2] * REST[b + 2];
            }
        }
        java.util.Arrays.fill(v, 0);
        ready = true;
        double was = open;
        open = 0;
        neighbours();
        for (int i = 0; i < 200; i++) {
            step(1, STEP, true);
            for (int k = 0; k < v.length; k++) v[k] *= 0.985;
        }
        open = was;
    }

    private void around(LivingEntity e, boolean world) {
        if (!world) {
            blocks = new double[0];
            open = 0.1;
            water = 0;
            return;
        }
        long tick = e.level().getGameTime();
        if (tick == looked) return;
        looked = tick;
        List<AABB> all = new ArrayList<>();
        for (VoxelShape s : e.level().getBlockCollisions(e, e.getBoundingBox().inflate(1.9, 1.1, 1.9))) all.addAll(s.toAabbs());
        blocks = new double[all.size() * 6];
        for (int i = 0; i < all.size(); i++) {
            AABB b = all.get(i);
            System.arraycopy(new double[]{b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ}, 0, blocks, i * 6, 6);
        }
        double sky = e.level().canSeeSky(BlockPos.containing(e.getEyePosition())) ? 1 : 0.12;
        open += (sky * (1 + 1.2 * e.level().getRainLevel(1) + 1.5 * e.level().getThunderLevel(1)) - open) * 0.05;
        water = e.isInWater() ? Mth.clamp(e.getFluidHeight(net.minecraft.tags.FluidTags.WATER) + e.getY(), -1e6, 1e6) : -1e6;
    }

    /** The joints a share k of the way from the last picture to this one. */
    private void pose(double k) {
        for (int j = 0; j < PARTS; j++) {
            before[j] = at[j];
            if (now[j] == null || was[j] == null) {
                at[j] = back[j] = null;
                continue;
            }
            double[] m = new double[12];
            for (int i = 0; i < 12; i++) m[i] = was[j][i] + (now[j][i] - was[j][i]) * k;
            at[j] = m;
            back[j] = inverse(m);
            if (before[j] == null) before[j] = m;
        }
    }

    private final double[] middle = new double[BODY.length * 4];

    /** The boxes of his body now: their middles, and how far around them it is worth looking. */
    private void boxes() {
        for (int n = 0; n < BODY.length; n++) {
            Box b = BODY[n];
            double[] m = at[b.joint];
            if (m == null) continue;
            middle[n * 4] = tx(m, b.x, b.y, b.z);
            middle[n * 4 + 1] = ty(m, b.x, b.y, b.z);
            middle[n * 4 + 2] = tz(m, b.x, b.y, b.z);
            middle[n * 4 + 3] = Math.pow(Math.sqrt(b.a * b.a + b.b * b.b + b.c * b.c) * Math.max(scale, 0.2) + 0.08, 2);
        }
    }

    /** Where column c of the cape is held: under the edge of the collar, from one shoulder to the other. */
    private void anchor(int c, double[] p) {
        double s = c / (N - 1.0) * 2 - 1, q = s * s, ax = s * 6.3 / 16, ay = (24.1 - 1.1 * q) / 16, az = 3.05 / 16;
        double[] a = at[11], b = at[10];
        double w = 0.85; // (as the trunk bends at that height)
        p[0] = tx(a, ax, ay, az) * w + tx(b, ax, ay, az) * (1 - w);
        p[1] = ty(a, ax, ay, az) * w + ty(b, ax, ay, az) * (1 - w);
        p[2] = tz(a, ax, ay, az) * w + tz(b, ax, ay, az) * (1 - w);
    }

    private void root(int lock) {
        int q = (CLOTH + lock * K) * 3, b = lock * 3;
        x[q] = tx(at[0], ROOT[b], ROOT[b + 1], ROOT[b + 2]);
        x[q + 1] = ty(at[0], ROOT[b], ROOT[b + 1], ROOT[b + 2]);
        x[q + 2] = tz(at[0], ROOT[b], ROOT[b + 1], ROOT[b + 2]);
    }

    // ================================================================== one step
    private void step(double k, double h, boolean full) {
        pose(k);
        boxes();
        clock += h;
        normals();
        carry();
        System.arraycopy(x, 0, old, 0, x.length);
        air(h);
        for (int i = 0; i < ALL * 3; i++) x[i] += v[i] * h;
        double[] p = new double[3];
        for (int c = 0; c < N; c++) {
            anchor(c, p);
            System.arraycopy(p, 0, x, c * 3, 3);
        }
        for (int i = 0; i < LOCKS; i++) root(i);
        for (int i = 0; i < 2; i++) cloth(i == 0);
        hair(h);
        lie();
        for (int i = N; i < ALL; i++) if (i < CLOTH || (i - CLOTH) % K > 1) touch(i, h);
        // caught on something, it gives way rather than stretch: from the collar down no thread is longer than a tenth more than it was cut
        double dl = LONG / (M - 1) * scale;
        for (int r = 1; r < M; r++) {
            double w = width(r) / (N - 1) * scale;
            for (int c = 0; c < N; c++) rein((r * N + c) * 3, ((r - 1) * N + c) * 3, dl * 1.1);
            for (int c = N / 2; c + 1 < N; c++) if (!slit(r, c)) rein((r * N + c + 1) * 3, (r * N + c) * 3, w * 1.25);
            for (int c = N / 2; c > 0; c--) if (!slit(r, c - 1)) rein((r * N + c - 1) * 3, (r * N + c) * 3, w * 1.25);
        }
        for (int i = 0; i < ALL * 3; i++) {
            v[i] = (x[i] - old[i]) / h;
            if (v[i] > 45) v[i] = 45;
            else if (v[i] < -45) v[i] = -45;
        }
        for (int i = 0; i < rubs; i++) { // what lies on something goes along with it
            int q = rub[i] * 3;
            for (int a = 0; a < 3; a++) v[q + a] += (drag[i * 3 + a] - v[q + a]) * Math.min(1, h * 14);
        }
        rubs = 0;
        calm(h);
    }

    /** A part of what his shoulders do is theirs at once (CARRY: along the ground and turning; LIFT: up and down): they follow him with a swing, they are not flung about (asked for by the user, twice). */
    private static final double CARRY = 0.4, LIFT = 0.75;

    private void carry() {
        double[] neck = new double[3], l = new double[3], r = new double[3];
        anchor(N / 2, neck);
        anchor(0, l);
        anchor(N - 1, r);
        int mid = N / 2 * 3, end = (N - 1) * 3;
        double ox = x[mid], oz = x[mid + 2], gx = neck[0] - ox, gy = neck[1] - x[mid + 1], gz = neck[2] - oz;
        if (gx * gx + gy * gy + gz * gz > 0.25) return; // (carried off somewhere else)
        double ax = x[end] - x[0], az = x[end + 2] - x[2], bx = r[0] - l[0], bz = r[2] - l[2];
        double turn = Math.atan2(az * bx - ax * bz, ax * bx + az * bz) * CARRY, cos = Math.cos(turn), sin = Math.sin(turn);
        for (int i = N; i < ALL; i++) {
            int q = i * 3;
            double dx = x[q] - ox, dz = x[q + 2] - oz;
            x[q] = ox + dx * cos + dz * sin + gx * CARRY;
            x[q + 1] += gy * LIFT;
            x[q + 2] = oz + dz * cos - dx * sin + gz * CARRY;
        }
    }

    /** Weight, wind, and the air it is dragged through: a sheet catches it with its face, a lock all round. */
    private void air(double h) {
        double gust = 0.55 + 0.45 * Math.sin(clock * 0.61) * Math.sin(clock * 0.23 + 1.3), way = 0.7 + 0.35 * Math.sin(clock * 0.11);
        double wx = Math.cos(way) * 1.15 * open * gust, wz = Math.sin(way) * 1.15 * open * gust;
        for (int i = N; i < ALL; i++) {
            boolean sheet = i < CLOTH;
            int q = i * 3;
            boolean wet = x[q + 1] < water && water > -1e5;
            // (above his shoulders the cape falls back at once)
            double high = sheet ? Mth.clamp((x[q + 1] - x[N / 2 * 3 + 1] + 0.30) * 4, 0, 2.6)
                    : Mth.clamp((x[q + 1] - x[(CLOTH + (i - CLOTH) / K * K) * 3 + 1] - 0.30) * 4, 0, 1) * 3; // (nor does the plume stand up over the crest)
            v[q + 1] -= (wet ? GRAVITY * 0.12 : GRAVITY * ((sheet ? 1 : 1.25) + high)) * h;
            double rx = v[q] - wx, ry = v[q + 1] * 0.35, rz = v[q + 2] - wz, fast = Math.sqrt(rx * rx + ry * ry + rz * rz);
            if (fast > 4) { // (a heavy cloth: at a dash it streams out behind him, it is not torn away)
                double less = (4 + (fast - 4) * 0.22) / fast;
                rx *= less;
                ry *= less;
                rz *= less;
                fast *= less;
            }
            // the air breaks up behind him: slow eddies running down the cloth, stronger the faster he goes, and more towards the hem
            double e = Math.min(0.2, fast * 0.033) * (sheet ? 0.25 + 0.75 * (i / N) / (M - 1.0) : 0.55);
            double a = x[q] * 2.2 + x[q + 1] * 3.4 - clock * (3 + fast * 1.1), b = x[q + 2] * 2.2 - x[q + 1] * 2.6 + clock * (2.3 + fast * 0.9);
            rx += e * Math.sin(a + 0.8 * Math.sin(b * 0.6));
            ry += e * 0.35 * Math.sin(a * 1.3 + b);
            rz += e * Math.cos(b + 0.7 * Math.sin(a * 0.7));
            if (sheet) {
                double nx = normal[q], ny = normal[q + 1], nz = normal[q + 2], n = rx * nx + ry * ny + rz * nz;
                double lost = n * (1 / (1 + (wet ? 6 : 0.22) * Math.abs(n) * h) - 1), slip = 1 - 1 / (1 + (wet ? 3 : 0.10 + 0.02 * fast) * h);
                v[q] += nx * lost - (rx - nx * n) * slip;
                v[q + 1] += ny * lost - (ry - ny * n) * slip;
                v[q + 2] += nz * lost - (rz - nz * n) * slip;
            } else {
                double lost = 1 - 1 / (1 + (wet ? 5 : 0.45 + 0.14 * fast) * h);
                v[q] -= rx * lost;
                v[q + 1] -= ry * lost;
                v[q + 2] -= rz * lost;
            }
        }
    }

    private static double width(int r) {
        return TOP + (HEM - TOP) * Math.pow(r / (M - 1.0), 0.8);
    }

    private static boolean slit(int r, int c) {
        if (r < SLIT_ROW) return false;
        for (int s : SLITS) if (s == c) return true;
        return false;
    }

    private void cloth(boolean down) {
        double dl = LONG / (M - 1) * scale;
        for (int rr = 0; rr < M; rr++) {
            int r = down ? rr : M - 1 - rr;
            double w = width(r) / (N - 1) * scale, w2 = width(Math.min(M - 1, r + 1)) / (N - 1) * scale, di = Math.sqrt(dl * dl + (w + w2) * (w + w2) / 4);
            for (int cc = 0; cc < N; cc++) {
                int c = down ? cc : N - 1 - cc, i = r * N + c;
                boolean cut = slit(r, c), under = slit(Math.min(M - 1, r + 1), c);
                if (r + 1 < M) link(i, i + N, dl, 1, 0.55);
                if (c + 1 < N && r > 0) link(i, i + 1, cut ? w * 2.4 : w, 1, cut ? 0 : 0.35);
                if (r + 1 < M && c + 1 < N && !under) {
                    link(i, i + N + 1, di, 0.55, 0.15);
                    link(i + 1, i + N, di, 0.55, 0.15);
                }
                // against folding (a heavy cloth: wide folds, no creases)
                if (r + 2 < M) link(i, i + 2 * N, dl * 2, 0.35, 0.12);
                if (r + 4 < M) link(i, i + 4 * N, dl * 4, 0, 0.05);
                if (c + 2 < N && r > 0 && !cut && !slit(r, c + 1)) link(i, i + 2, w * 2, 0.35, 0.05);
            }
        }
        // no thread ever gets longer than it is, however hard he starts
        for (int c = 0; c < N; c++) for (int r = 2; r < M; r++) rein((r * N + c) * 3, c * 3, r * dl * 1.015);
    }

    /** Brings two points to this distance: pull = how much of it when they are too far apart, push = when too close. */
    private void link(int a, int b, double rest, double pull, double push) {
        int i = a * 3, j = b * 3;
        double dx = x[j] - x[i], dy = x[j + 1] - x[i + 1], dz = x[j + 2] - x[i + 2], d = Math.sqrt(dx * dx + dy * dy + dz * dz);
        double s = d > rest ? pull : push;
        if (s == 0 || d < 1e-7) return;
        boolean ha = a < N, hb = b < N; // (held by the collar)
        if (ha && hb) return;
        double k = s * (d - rest) / d, ka = ha ? 0 : hb ? k : k / 2, kb = hb ? 0 : ha ? k : k / 2;
        x[i] += dx * ka;
        x[i + 1] += dy * ka;
        x[i + 2] += dz * ka;
        x[j] -= dx * kb;
        x[j + 1] -= dy * kb;
        x[j + 2] -= dz * kb;
    }

    private void rein(int i, int to, double most) {
        double dx = x[i] - x[to], dy = x[i + 1] - x[to + 1], dz = x[i + 2] - x[to + 2], d = dx * dx + dy * dy + dz * dz;
        if (d <= most * most) return;
        d = most / Math.sqrt(d);
        x[i] = x[to] + dx * d;
        x[i + 1] = x[to + 1] + dy * d;
        x[i + 2] = x[to + 2] + dz * d;
    }

    private final double[] side = new double[3];

    private void hair(double h) {
        double[] m = at[0], mid = new double[K * 3];
        double soft = Math.min(1.5, h / STEP);
        for (int i = 0; i < HAIR; i++) for (int a = 0; a < 3; a++) mid[i % K * 3 + a] += x[(CLOTH + i) * 3 + a] / LOCKS;
        for (int i = 0; i < LOCKS; i++) {
            double seg = LENGTH[i] * scale;
            int first = (CLOTH + i * K) * 3;
            for (int k = 1; k < K; k++) {
                int q = first + k * 3, b = (i * K + k) * 3;
                double s = Math.min(1, STIFF[k] * soft), g = k < 3 ? 0 : 0.022 * soft;
                // which way the lock runs here: the bunch draws it sideways only (along it, locks of different length would crumple each other)
                int on = k + 1 < K ? q + 3 : q;
                double lx = x[on] - x[q - 3], ly = x[on + 1] - x[q - 2], lz = x[on + 2] - x[q - 1], ll = Math.max(1e-9, lx * lx + ly * ly + lz * lz), along = 0;
                double[] to = side;
                for (int a = 0; a < 3; a++) {
                    to[a] = mid[k * 3 + a] + m[a * 4] * SPREAD[b] + m[a * 4 + 1] * SPREAD[b + 1] + m[a * 4 + 2] * SPREAD[b + 2] - x[q + a];
                    along += to[a] * (a == 0 ? lx : a == 1 ? ly : lz) / ll;
                }
                to[0] -= along * lx;
                to[1] -= along * ly;
                to[2] -= along * lz;
                for (int a = 0; a < 3; a++) {
                    // the bend it was given, and the bunch it belongs to
                    double want = x[q - 3 + a] + m[a * 4] * REST[b] + m[a * 4 + 1] * REST[b + 1] + m[a * 4 + 2] * REST[b + 2];
                    x[q + a] += (want - x[q + a]) * s;
                    x[q + a] += to[a] * g;
                    old[q + a] += to[a] * g; // (gathering the locks is no push: taken for speed it kept the plume moving by itself, even with him standing still)
                }
            }
            // it bends in curves, never in corners
            for (int k = 2; k < K - 1; k++) {
                int q = CLOTH + i * K + k;
                link(q - 1, q + 1, seg * 1.985, 0, 0.12 * soft);
                if (k + 2 < K) link(q - 2, q + 2, seg * 3.9, 0, 0.05 * soft);
            }
            for (int n = 0; n < 3; n++) for (int k = 1; k < K; k++) {
                int q = first + k * 3, p = q - 3;
                double dx = x[q] - x[p], dy = x[q + 1] - x[p + 1], dz = x[q + 2] - x[p + 2], d = Math.sqrt(dx * dx + dy * dy + dz * dz);
                if (d < 1e-7) continue;
                double e = (d - seg) / d, up = k == 1 ? 0 : 0.5;
                x[p] += dx * e * up;
                x[p + 1] += dy * e * up;
                x[p + 2] += dz * e * up;
                x[q] -= dx * e * (1 - up);
                x[q + 1] -= dy * e * (1 - up);
                x[q + 2] -= dz * e * (1 - up);
            }
            for (int k = 2; k < K; k++) rein(first + k * 3, first, k * seg * 1.01);
        }
    }

    /** Which point of the cape each point of the plume is next to (once a picture). */
    private void neighbours() {
        for (int i = 0; i < HAIR; i++) {
            near[i] = -1;
            if (i % K < 4) continue;
            int q = (CLOTH + i) * 3;
            double best = 0.05;
            for (int c = 0; c < CLOTH; c++) {
                double dx = x[c * 3] - x[q], dy = x[c * 3 + 1] - x[q + 1], dz = x[c * 3 + 2] - x[q + 2], d = dx * dx + dy * dy + dz * dz;
                if (d < best) {
                    best = d;
                    near[i] = c;
                }
            }
        }
    }

    /** The plume lies on the outside of the cape, and weighs on it. */
    private void lie() {
        double gap = 0.050 * scale;
        for (int i = 0; i < HAIR; i++) {
            int c = near[i] * 3, q = (CLOTH + i) * 3;
            if (c < 0) continue;
            double d = (x[q] - x[c]) * normal[c] + (x[q + 1] - x[c + 1]) * normal[c + 1] + (x[q + 2] - x[c + 2]) * normal[c + 2];
            if (d >= gap || d < -0.3) continue;
            double push = Math.min(gap - d, 0.02), own = c < N * 3 ? 1 : 0.85;
            for (int a = 0; a < 3; a++) {
                x[q + a] += normal[c + a] * push * own;
                x[c + a] -= normal[c + a] * push * (1 - own);
            }
        }
    }

    private final int[] rub = new int[ALL * 2];
    private final double[] drag = new double[ALL * 6];
    private int rubs;

    private void rubs(int point, double vx, double vy, double vz) {
        if (rubs >= rub.length) return;
        rub[rubs] = point;
        drag[rubs * 3] = vx;
        drag[rubs * 3 + 1] = vy;
        drag[rubs * 3 + 2] = vz;
        rubs++;
    }

    /** Out of his body, out of the blocks. */
    private void touch(int i, double h) {
        int q = i * 3;
        boolean hair = i >= CLOTH;
        double gap = hair ? 0.075 : 0.045;
        if (!hair) { // it hangs from his back: it may wrap round his sides, not come round to his chest
            double[] in = back[11];
            double pz = in == null ? 1 : in[8] * x[q] + in[9] * x[q + 1] + in[10] * x[q + 2] + in[11], late = 0.03 - pz;
            if (late > 0) {
                double k = Math.min(late, 0.4) * 0.12;
                for (int a = 0; a < 3; a++) x[q + a] += at[11][a * 4 + 2] * k;
            }
        }
        double cx = x[q], cy = x[q + 1], cz = x[q + 2];
        for (int n = 0; n < BODY.length; n++) {
            Box b = BODY[n];
            double[] in = back[b.joint];
            if (in == null) continue;
            double fx = x[q] - middle[n * 4], fy = x[q + 1] - middle[n * 4 + 1], fz = x[q + 2] - middle[n * 4 + 2];
            if (fx * fx + fy * fy + fz * fz > middle[n * 4 + 3]) continue;
            double px = tx(in, x[q], x[q + 1], x[q + 2]) - b.x, py = ty(in, x[q], x[q + 1], x[q + 2]) - b.y, pz = tz(in, x[q], x[q + 1], x[q + 2]) - b.z;
            double ax = Math.abs(px) - b.a, ay = Math.abs(py) - b.b, az = Math.abs(pz) - b.c;
            if (ax >= gap || ay >= gap || az >= gap) continue;
            double ox = Math.max(ax, 0), oy = Math.max(ay, 0), oz = Math.max(az, 0), d = Math.sqrt(ox * ox + oy * oy + oz * oz);
            if (d >= gap) continue;
            if (d > 1e-6) { // near a side or an edge: straight away from it
                double k = (gap - d) / d;
                px += Math.signum(px) * ox * k;
                py += Math.signum(py) * oy * k;
                pz += Math.signum(pz) * oz * k;
            } else if (b.back && pz > -b.c * 0.6) pz = Math.min(pz + 0.06, b.c + gap); // (inside: out behind him, not at one bound)
            else if (ax > az) px += Math.signum(px) * Math.min(0.06, gap - ax);
            else pz += Math.signum(pz) * Math.min(0.06, gap - az);
            px += b.x;
            py += b.y;
            pz += b.z;
            double[] m = at[b.joint], w = before[b.joint];
            x[q] = tx(m, px, py, pz);
            x[q + 1] = ty(m, px, py, pz);
            x[q + 2] = tz(m, px, py, pz);
            rubs(i, (x[q] - tx(w, px, py, pz)) / h, (x[q + 1] - ty(w, px, py, pz)) / h, (x[q + 2] - tz(w, px, py, pz)) / h);
        }
        // a knee or a heel moves the cloth out of its way, it does not kick it into the air
        old[q] += (x[q] - cx) * 0.65;
        old[q + 1] += (x[q + 1] - cy) * 0.65;
        old[q + 2] += (x[q + 2] - cz) * 0.65;
        double g = hair ? 0.03 : 0.022;
        for (int b = 0; b < blocks.length; b += 6) {
            double x0 = blocks[b] - g, y1 = blocks[b + 4] + g, z0 = blocks[b + 2] - g, x1 = blocks[b + 3] + g, z1 = blocks[b + 5] + g;
            if (!inside(b, g, x[q], x[q + 1], x[q + 2])) continue;
            // the nearest way out that does not lead into the next block (a wall has no steps)
            double[] far = {y1 - x[q + 1], x[q] - x0, x1 - x[q], x[q + 2] - z0, z1 - x[q + 2]};
            int best = -1;
            for (int w = 0; w < 5; w++) {
                if (best >= 0 && far[w] - (w == 0 ? 0.1 : 0) >= far[best] - (best == 0 ? 0.1 : 0)) continue;
                double nx = w == 1 ? x0 : w == 2 ? x1 : x[q], ny = w == 0 ? y1 : x[q + 1], nz = w == 3 ? z0 : w == 4 ? z1 : x[q + 2];
                boolean free = true;
                for (int o = 0; o < blocks.length && free; o += 6) free = o == b || !inside(o, g, nx, ny, nz);
                if (free) best = w;
            }
            if (best == 0) x[q + 1] = y1;
            else if (best == 1) x[q] = x0;
            else if (best == 2) x[q] = x1;
            else if (best == 3) x[q + 2] = z0;
            else if (best == 4) x[q + 2] = z1;
            else for (int a = 0; a < 3; a++) x[q + a] += (at[11][a * 4 + 3] - x[q + a]) * 0.1; // (deep in a corner: back towards him)
            rubs(i, 0, 0, 0);
        }
    }

    private boolean inside(int b, double g, double px, double py, double pz) {
        return px > blocks[b] - g && px < blocks[b + 3] + g && py > blocks[b + 1] && py < blocks[b + 4] + g && pz > blocks[b + 2] - g && pz < blocks[b + 5] + g;
    }

    /** What the threads lose rubbing on each other: neighbours go the same way, the whole keeps its swing. */
    private void calm(double h) {
        double k = 1 - Math.exp(-h * 30), g = 1 - Math.exp(-h * 4);
        for (int r = 1; r < M; r++) for (int c = 0; c < N; c++) {
            int q = (r * N + c) * 3;
            for (int a = 0; a < 3; a++) {
                double sum = v[q + a - N * 3];
                int n = 1;
                if (r + 1 < M) { sum += v[q + a + N * 3]; n++; }
                if (c > 0 && !slit(r, c - 1)) { sum += v[q + a - 3]; n++; }
                if (c + 1 < N && !slit(r, c)) { sum += v[q + a + 3]; n++; }
                v[q + a] += (sum / n - v[q + a]) * k;
            }
        }
        double[] mid = new double[K * 3];
        for (int i = 0; i < HAIR; i++) for (int a = 0; a < 3; a++) mid[i % K * 3 + a] += v[(CLOTH + i) * 3 + a] / LOCKS;
        for (int i = 0; i < HAIR; i++) for (int a = 0; a < 3; a++) v[(CLOTH + i) * 3 + a] += (mid[i % K * 3 + a] - v[(CLOTH + i) * 3 + a]) * g;
    }

    /** The outside of the cape at each point. */
    private void normals() {
        for (int r = 0; r < M; r++) for (int c = 0; c < N; c++) {
            int l = (r * N + Math.max(0, c - 1)) * 3, e = (r * N + Math.min(N - 1, c + 1)) * 3, u = (Math.max(0, r - 1) * N + c) * 3, d = (Math.min(M - 1, r + 1) * N + c) * 3, q = (r * N + c) * 3;
            double ax = x[e] - x[l], ay = x[e + 1] - x[l + 1], az = x[e + 2] - x[l + 2], bx = x[u] - x[d], by = x[u + 1] - x[d + 1], bz = x[u + 2] - x[d + 2];
            double nx = ay * bz - az * by, ny = az * bx - ax * bz, nz = ax * by - ay * bx, n = Math.sqrt(nx * nx + ny * ny + nz * nz);
            if (n < 1e-9) continue;
            normal[q] = nx / n;
            normal[q + 1] = ny / n;
            normal[q + 2] = nz / n;
        }
    }

    // ================================================================== drawing (back in his own space)
    private static final int FINE = 2, FN = (N - 1) * FINE + 1, FM = (M - 1) * FINE + 1;

    private static double curve(double a, double b, double c, double d) { // halfway between b and c
        return (9 * (b + c) - a - d) / 16;
    }

    private void paint(PoseStack.Pose ps, UnaryOperator<VertexConsumer> trace, MultiBufferSource buffer, Vector4f tint, int overlay, int light, double[] out) {
        Matrix4f m = ps.pose();
        Matrix3f nm = ps.normal();
        double[] s = new double[ALL * 3];
        for (int q = 0; q < ALL * 3; q += 3) {
            s[q] = tx(out, x[q], x[q + 1], x[q + 2]);
            s[q + 1] = ty(out, x[q], x[q + 1], x[q + 2]);
            s[q + 2] = tz(out, x[q], x[q + 1], x[q + 2]);
        }
        // twice as fine, rounded
        double[] f = new double[FN * FM * 3];
        for (int r = 0; r < M; r++) for (int c = 0; c < N; c++) for (int a = 0; a < 3; a++) {
            int to = (r * FINE * FN + c * FINE) * 3 + a, q = (r * N + c) * 3 + a;
            f[to] = s[q];
            if (c + 1 < N) f[to + 3] = curve(c > 0 ? s[q - 3] : 2 * s[q] - s[q + 3], s[q], s[q + 3], c + 2 < N ? s[q + 6] : 2 * s[q + 3] - s[q]);
        }
        for (int r = 0; r + 1 < M; r++) for (int c = 0; c < FN; c++) for (int a = 0; a < 3; a++) {
            int q = (r * FINE * FN + c) * 3 + a, d = FINE * FN * 3;
            f[q + FN * 3] = curve(r > 0 ? f[q - d] : 2 * f[q] - f[q + d], f[q], f[q + d], r + 2 < M ? f[q + 2 * d] : 2 * f[q + d] - f[q]);
        }
        float[] n = new float[FN * FM * 3];
        for (int r = 0; r < FM; r++) for (int c = 0; c < FN; c++) {
            int l = (r * FN + Math.max(0, c - 1)) * 3, e = (r * FN + Math.min(FN - 1, c + 1)) * 3, u = (Math.max(0, r - 1) * FN + c) * 3, d = (Math.min(FM - 1, r + 1) * FN + c) * 3, q = (r * FN + c) * 3;
            double ax = f[e] - f[l], ay = f[e + 1] - f[l + 1], az = f[e + 2] - f[l + 2], bx = f[u] - f[d], by = f[u + 1] - f[d + 1], bz = f[u + 2] - f[d + 2];
            double nx = ay * bz - az * by, ny = az * bx - ax * bz, nz = ax * by - ay * bx, k = Math.max(1e-9, Math.sqrt(nx * nx + ny * ny + nz * nz));
            n[q] = (float) (nx / k);
            n[q + 1] = (float) (ny / k);
            n[q + 2] = (float) (nz / k);
        }
        VertexConsumer vc = trace.apply(buffer.getBuffer(RenderType.entityCutoutNoCull(CAPE)));
        int[][] corner = {{0, 0}, {0, 1}, {1, 1}, {1, 0}};
        for (int side = 1; side >= -1; side -= 2) for (int r = 0; r + 1 < FM; r++) for (int c = 0; c + 1 < FN; c++) for (int[] w : corner) {
            int q = ((r + w[0]) * FN + c + w[1]) * 3;
            float t = side * 0.009f, u = (c + w[1]) / (FN - 1f) * 0.5f;
            vc.vertex(m, (float) f[q] + n[q] * t, (float) f[q + 1] + n[q + 1] * t, (float) f[q + 2] + n[q + 2] * t).color(tint.x, tint.y, tint.z, tint.w)
                    .uv(side > 0 ? u : u + 0.5f, (r + w[0]) / (FM - 1f)).overlayCoords(overlay).uv2(light).normal(nm, n[q] * side, n[q + 1] * side, n[q + 2] * side).endVertex();
        }
        vc = trace.apply(buffer.getBuffer(RenderType.entityCutoutNoCull(PLUME)));
        for (int i = 0; i < LOCKS; i++) lock(vc, m, nm, s, i, tint, overlay, light);
    }

    /** A lock: four sides round a rounded line, thicker in the middle, down to nothing at the tip. */
    private static void lock(VertexConsumer vc, Matrix4f m, Matrix3f nm, double[] s, int lock, Vector4f tint, int overlay, int light) {
        int first = (CLOTH + lock * K) * 3, F = (K - 1) * 2 + 1;
        double[] p = new double[F * 3];
        for (int k = 0; k < K; k++) for (int a = 0; a < 3; a++) {
            int q = first + k * 3 + a;
            p[k * 6 + a] = s[q];
            if (k + 1 < K) p[k * 6 + 3 + a] = curve(k > 0 ? s[q - 3] : 2 * s[q] - s[q + 3], s[q], s[q + 3], k + 2 < K ? s[q + 6] : 2 * s[q + 3] - s[q]);
        }
        Vec3 across = new Vec3(Math.cos(TURN[lock]), 0, Math.sin(TURN[lock]));
        Vec3[][] ring = new Vec3[F][4], way = new Vec3[F][4];
        for (int k = 0; k < F; k++) {
            int a = Math.max(0, k - 1) * 3, b = Math.min(F - 1, k + 1) * 3;
            Vec3 t = new Vec3(p[b] - p[a], p[b + 1] - p[a + 1], p[b + 2] - p[a + 2]).normalize();
            across = across.subtract(t.scale(across.dot(t)));
            across = across.lengthSqr() < 1e-8 ? new Vec3(1, 0, 0) : across.normalize();
            Vec3 up = across.cross(t), at = new Vec3(p[k * 3], p[k * 3 + 1], p[k * 3 + 2]);
            double g = k / (F - 1.0), w = THICK[lock] * (g < 0.25 ? 0.55 + 0.45 * g / 0.25 : Math.pow((1 - g) / 0.75, 0.62)), d = w * 0.55;
            for (int c = 0; c < 4; c++) {
                double cs = c == 0 ? 1 : c == 2 ? -1 : 0, sn = c == 1 ? 1 : c == 3 ? -1 : 0;
                ring[k][c] = at.add(across.scale(cs * w)).add(up.scale(sn * d));
                way[k][c] = across.scale(cs * 0.6).add(up.scale(sn)).add(0, 0.35, 0).normalize();
            }
        }
        for (int k = 0; k + 1 < F; k++) for (int c = 0; c < 4; c++) {
            int e = (c + 1) % 4;
            float u0 = (c + (lock * 0.37f) % 1) / 4f % 1f * 0.75f, u1 = u0 + 0.25f, v0 = k / (F - 1f), v1 = (k + 1) / (F - 1f);
            put(vc, m, nm, ring[k][c], way[k][c], u0, v0, tint, overlay, light);
            put(vc, m, nm, ring[k][e], way[k][e], u1, v0, tint, overlay, light);
            put(vc, m, nm, ring[k + 1][e], way[k + 1][e], u1, v1, tint, overlay, light);
            put(vc, m, nm, ring[k + 1][c], way[k + 1][c], u0, v1, tint, overlay, light);
        }
    }

    private static void put(VertexConsumer vc, Matrix4f m, Matrix3f nm, Vec3 p, Vec3 n, float u, float v, Vector4f tint, int overlay, int light) {
        vc.vertex(m, (float) p.x, (float) p.y, (float) p.z).color(tint.x, tint.y, tint.z, tint.w).uv(u, v).overlayCoords(overlay).uv2(light).normal(nm, (float) n.x, (float) n.y, (float) n.z).endVertex();
    }

    // ================================================================== for the test run
    /** What the test looks at: the longest thread against its own length, how deep the deepest point is in a block, whether anything is lost, the time a step takes. */
    static String report(LivingEntity e) {
        IgrisCloth c = WORLD.get(e);
        if (c == null) return "none";
        double worst = 0, deep = 0, dl = LONG / (M - 1) * c.scale, swing = 0;
        boolean lost = false;
        for (double q : c.x) lost |= !Double.isFinite(q);
        for (int i = 0; i + N < CLOTH; i++) worst = Math.max(worst, Math.sqrt(Math.pow(c.x[i * 3] - c.x[(i + N) * 3], 2) + Math.pow(c.x[i * 3 + 1] - c.x[(i + N) * 3 + 1], 2) + Math.pow(c.x[i * 3 + 2] - c.x[(i + N) * 3 + 2], 2)) / dl);
        for (int i = N; i < ALL; i++) {
            int q = i * 3;
            swing += Math.sqrt(c.v[q] * c.v[q] + c.v[q + 1] * c.v[q + 1] + c.v[q + 2] * c.v[q + 2]) / (ALL - N);
            for (int b = 0; b < c.blocks.length; b += 6) if (c.x[q] > c.blocks[b] && c.x[q] < c.blocks[b + 3] && c.x[q + 1] > c.blocks[b + 1] && c.x[q + 1] < c.blocks[b + 4] && c.x[q + 2] > c.blocks[b + 2] && c.x[q + 2] < c.blocks[b + 5])
                deep = Math.max(deep, Math.min(c.blocks[b + 4] - c.x[q + 1], Math.min(Math.min(c.x[q] - c.blocks[b], c.blocks[b + 3] - c.x[q]), Math.min(c.x[q + 2] - c.blocks[b + 2], c.blocks[b + 5] - c.x[q + 2]))));
        }
        int hem = ((M - 1) * N + N / 2) * 3, tip = (CLOTH + K - 1) * 3;
        long t0 = Util.getNanos();
        double[] x = c.x.clone(), v = c.v.clone();
        double clock = c.clock;
        for (int i = 0; i < 40; i++) c.step(1, STEP, true);
        double ms = (Util.getNanos() - t0) / 40e6;
        System.arraycopy(x, 0, c.x, 0, x.length);
        System.arraycopy(v, 0, c.v, 0, v.length);
        c.clock = clock;
        return String.format(java.util.Locale.ROOT, "lost=%s stretch=%.2f in blocks=%.3f speed=%.2f hem=(%.2f,%.2f,%.2f) tip=(%.2f,%.2f,%.2f) step=%.3fms", lost, worst, deep, swing,
                c.x[hem] - e.getX(), c.x[hem + 1] - e.getY(), c.x[hem + 2] - e.getZ(), c.x[tip] - e.getX(), c.x[tip + 1] - e.getY(), c.x[tip + 2] - e.getZ(), ms);
    }
}
