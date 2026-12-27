package dev.bgblades.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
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
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import yesman.epicfight.api.utils.math.OpenMatrix4f;
import yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch;

import java.io.Reader;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.UnaryOperator;

import static dev.bgblades.client.IgrisCloth.inverse;
import static dev.bgblades.client.IgrisCloth.matrix;
import static dev.bgblades.client.IgrisCloth.tx;
import static dev.bgblades.client.IgrisCloth.ty;
import static dev.bgblades.client.IgrisCloth.tz;

/**
 * 0.169: Muichiro's white haori and his long hair: real cloth and real hair worked out in the world at every picture, as Igris' cape and
 * plume are (IgrisCloth: the same laws). How they hang at rest, and from what, is read from skins/muichiro_cloth.json (tools/muichiroskin.py):
 * a sheet from the edge of one breast round his back to the other, a tube on each arm, locks that leave his head. The first rows of
 * each piece of cloth are sewn to him. The user's wish: the hair free, the haori alive but not too much: it is held a little to its shape (goal).
 */
final class MuichiroCloth {
    private static final ResourceLocation HAORI = tex("muichiro_haori"), HAIR = tex("muichiro_hair");
    private static final double GRAVITY = 17, STEP = 1 / 240.0;
    /** How strongly each point of a lock keeps the way it was given (share of the way back at every step). */
    private static final double[] STIFF = {1, 1, 0.40, 0.17, 0.070, 0.026, 0.010, 0.0040, 0.0018, 0.0010, 0.0007, 0.0005, 0.0004, 0.0003, 0.0003};
    /** A part of what his shoulders do is the cloth's and the hair's at once: they follow him with a swing, they are not flung about. */
    private static final double CARRY = 0.78, LIFT = 0.92;
    /** 0.170 (the user's wish: less realistic, calmer): share of the wind and the eddies that is left, the least pull of the haori and of the hair back to how they hang at rest, the damping (per second). */
    private static final double WIND = 0.35, SHAPE = 0.014, KEEP = 0.016, DAMP = 5;
    private static final int PARTS = 12, TRUNK = -1;

    private static final Map<LivingEntity, MuichiroCloth> WORLD = new WeakHashMap<>(), ALONE = new WeakHashMap<>();

    private static ResourceLocation tex(String name) {
        return new ResourceLocation(BGBlades.MOD_ID, "textures/entity/" + name + ".png");
    }

    /** 0.171: how the katana hangs at his hip (3 x 4, tools/muichirokatana.py: hip), blocks. */
    private static double[] HIP;

    static double[] hip() {
        return load() ? HIP : null;
    }

    // ================================================================== how he is dressed
    /** A piece of cloth: rows from the top down, columns round him; the first rows (pin) are sewn on. */
    private static final class Sheet {
        int off, n, m, pin, joint;
        boolean closed;
        double out = 1;
        double[] goal;
        float[] uv;

        int at(int r, int c) {
            return off + r * n + (closed ? Math.floorMod(c, n) : Mth.clamp(c, 0, n - 1));
        }
    }

    private static List<Sheet> sheets;
    private static int CLOTH, LOCKS, K, ALL;
    /** Each point of the cloth at rest (blocks), then the threads between them: ends, length, how much of the way back when too long and when too short. */
    private static double[] rest, len, pull, push;
    private static int[] ends;
    private static boolean[] sewn;
    /** Which way a point caught inside him comes out: 0 = behind, 1 = in front, 2 = at the side. */
    private static int[] way;
    private static double[] root, step, spread, seg, thick, turn, curl, waves, phase;
    private static int[] group, tint;
    private static boolean failed;

    private static boolean load() {
        if (sheets != null || failed) return !failed;
        try (Reader in = Minecraft.getInstance().getResourceManager().openAsReader(new ResourceLocation(BGBlades.MOD_ID, "skins/muichiro_cloth.json"))) {
            JsonObject all = JsonParser.parseReader(in).getAsJsonObject();
            HIP = numbers(all.getAsJsonArray("hip"), 1);
            for (int i = 3; i < 12; i += 4) HIP[i] /= 16;
            List<Sheet> list = new ArrayList<>();
            List<double[]> at = new ArrayList<>();
            int off = 0;
            for (JsonElement e : all.getAsJsonArray("sheets")) {
                JsonObject o = e.getAsJsonObject();
                Sheet s = new Sheet();
                s.off = off;
                s.n = o.get("n").getAsInt();
                s.m = o.get("m").getAsInt();
                s.pin = o.get("pin").getAsInt();
                s.closed = o.get("closed").getAsBoolean();
                s.joint = switch (o.get("joint").getAsString()) {
                    case "arm_R" -> 2;
                    case "arm_L" -> 4;
                    default -> TRUNK;
                };
                s.goal = numbers(o.getAsJsonArray("goal"), 1);
                double[] uv = numbers(o.getAsJsonArray("uv"), 1);
                s.uv = new float[]{(float) uv[0], (float) uv[1], (float) uv[2], (float) uv[3]};
                at.add(numbers(o.getAsJsonArray("at"), 1 / 16.0));
                off += s.n * s.m;
                list.add(s);
            }
            CLOTH = off;
            rest = new double[CLOTH * 3];
            sewn = new boolean[CLOTH];
            for (int i = 0; i < list.size(); i++) System.arraycopy(at.get(i), 0, rest, list.get(i).off * 3, at.get(i).length);
            threads(list);
            JsonArray locks = all.getAsJsonArray("locks");
            K = all.get("k").getAsInt();
            LOCKS = locks.size();
            ALL = CLOTH + LOCKS * K;
            root = new double[LOCKS * 3];
            step = new double[LOCKS * K * 3];
            spread = new double[LOCKS * K * 3];
            seg = new double[LOCKS];
            thick = new double[LOCKS];
            turn = new double[LOCKS];
            curl = new double[LOCKS];
            waves = new double[LOCKS];
            phase = new double[LOCKS];
            group = new int[LOCKS];
            tint = new int[LOCKS];
            way = new int[ALL];
            for (int i = 0; i < CLOTH; i++) way[i] = Math.abs(rest[i * 3]) > 3.6 / 16 && Math.abs(rest[i * 3 + 2]) < 1.9 / 16 ? 2 : rest[i * 3 + 2] < 0 ? 1 : 0;
            double[] place = new double[LOCKS * K * 3], mid = new double[3 * K * 3];
            int[] many = new int[3];
            for (int i = 0; i < LOCKS; i++) {
                JsonObject l = locks.get(i).getAsJsonObject();
                double[] r = numbers(l.getAsJsonArray("root"), 1 / 16.0), w = numbers(l.getAsJsonArray("way"), 1 / 16.0);
                System.arraycopy(r, 0, root, i * 3, 3);
                System.arraycopy(w, 0, step, (i * K + 1) * 3, w.length);
                seg[i] = Math.sqrt(w[0] * w[0] + w[1] * w[1] + w[2] * w[2]);
                thick[i] = l.get("thick").getAsDouble() / 16;
                turn[i] = l.get("turn").getAsDouble();
                curl[i] = l.get("curl").getAsDouble() / 16;
                waves[i] = l.get("waves").getAsDouble();
                phase[i] = l.get("phase").getAsDouble();
                group[i] = l.get("group").getAsInt();
                tint[i] = l.get("tint").getAsInt();
                many[group[i]]++;
                for (int k = 0; k < K; k++) {
                    way[CLOTH + i * K + k] = r[2] > 0 ? 0 : 1;
                    for (int a = 0; a < 3; a++) {
                        int q = (i * K + k) * 3 + a;
                        place[q] = k == 0 ? r[a] : place[q - 3] + step[q];
                        mid[(group[i] * K + k) * 3 + a] += place[q];
                    }
                }
            }
            for (int i = 0; i < LOCKS; i++) for (int k = 0; k < K * 3; k++) spread[i * K * 3 + k] = place[i * K * 3 + k] - mid[group[i] * K * 3 + k] / many[group[i]];
            sheets = list;
            BGBlades.LOGGER.info("Muichiro's haori and hair: {} points, {} threads, {} locks", ALL, len.length, LOCKS);
        } catch (Throwable t) {
            failed = true;
            BGBlades.LOGGER.error("Muichiro's haori and hair cannot be read", t);
        }
        return !failed;
    }

    private static double[] numbers(JsonArray a, double by) {
        double[] out = new double[a.size()];
        for (int i = 0; i < out.length; i++) out[i] = a.get(i).getAsDouble() * by;
        return out;
    }

    private static void threads(List<Sheet> list) {
        List<double[]> t = new ArrayList<>();
        for (Sheet s : list) {
            for (int r = 0; r < s.m; r++) for (int c = 0; c < s.n; c++) {
                int i = s.at(r, c);
                sewn[i] = r < s.pin;
                boolean right = s.closed || c + 1 < s.n, right2 = s.closed || c + 2 < s.n;
                if (r + 1 < s.m) thread(t, i, s.at(r + 1, c), 1, 0.55);
                if (right) thread(t, i, s.at(r, c + 1), 1, 0.35);
                if (right && r + 1 < s.m) {
                    thread(t, i, s.at(r + 1, c + 1), 0.55, 0.15);
                    thread(t, s.at(r, c + 1), s.at(r + 1, c), 0.55, 0.15);
                }
                // against folding: wide folds, no creases
                if (r + 2 < s.m) thread(t, i, s.at(r + 2, c), 0.35, 0.12);
                if (r + 4 < s.m) thread(t, i, s.at(r + 4, c), 0, 0.05);
                if (right2) thread(t, i, s.at(r, c + 2), 0.35, 0.08);
            }
            // which side is the outside
            double sum = 0;
            for (int r = s.pin; r + 1 < s.m; r++) for (int c = 0; c + 1 < s.n; c++) {
                int a = s.at(r, c) * 3, b = s.at(r, c + 1) * 3, d = s.at(r + 1, c) * 3;
                double ux = rest[b] - rest[a], uy = rest[b + 1] - rest[a + 1], uz = rest[b + 2] - rest[a + 2], vx = rest[a] - rest[d], vy = rest[a + 1] - rest[d + 1], vz = rest[a + 2] - rest[d + 2];
                double mx = s.joint == TRUNK ? 0 : (s.joint == 2 ? 5.2 : -5.2) / 16;
                sum += (uy * vz - uz * vy) * (rest[a] - mx) + (ux * vy - uy * vx) * rest[a + 2];
            }
            s.out = sum < 0 ? -1 : 1;
        }
        ends = new int[t.size() * 2];
        len = new double[t.size()];
        pull = new double[t.size()];
        push = new double[t.size()];
        for (int i = 0; i < t.size(); i++) {
            double[] q = t.get(i);
            ends[i * 2] = (int) q[0];
            ends[i * 2 + 1] = (int) q[1];
            len[i] = q[2];
            pull[i] = q[3];
            push[i] = q[4];
        }
    }

    private static double apart(int a, int b) {
        double dx = rest[a * 3] - rest[b * 3], dy = rest[a * 3 + 1] - rest[b * 3 + 1], dz = rest[a * 3 + 2] - rest[b * 3 + 2];
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    private static void thread(List<double[]> t, int a, int b, double pull, double push) {
        if (!sewn[a] || !sewn[b]) t.add(new double[]{a, b, apart(a, b), pull, push});
    }

    // ================================================================== what it rests on
    /** A box of his body at rest: the joint it follows (FighterSkin.JOINTS), middle and half sizes; what it holds off: 1 = the haori, 2 = the right sleeve, 4 = the left one, 8 = the hair; how far off the hair stays (it lies on the haori). */
    private record Box(int joint, double x, double y, double z, double a, double b, double c, int what, double hair) {}

    private static Box box(int joint, double x0, double y0, double z0, double x1, double y1, double z1, int what, double hair) {
        return new Box(joint, (x0 + x1) / 32, (y0 + y1) / 32, (z0 + z1) / 32, (x1 - x0) / 32, (y1 - y0) / 32, (z1 - z0) / 32, what, hair);
    }

    private static final Box[] BODY = {
            box(11, -3.7, 18, -2.4, 3.7, 24.0, 2.3, 9, 0.080), box(10, -3.4, 12.5, -2.15, 3.4, 18.5, 2.15, 9, 0.085), box(1, -4.1, 9.6, -2.65, 4.1, 14.0, 2.65, 9, 0.095),
            box(6, 0.2, 5.2, -2.85, 4.9, 12, 2.8, 1, 0), box(8, -4.9, 5.2, -2.85, -0.2, 12, 2.8, 1, 0),
            box(7, 0.2, 3.0, -3.05, 5.1, 6.5, 3.05, 1, 0), box(9, -5.1, 3.0, -3.05, -0.2, 6.5, 3.05, 1, 0),
            box(2, 3.8, 18, -1.75, 7.0, 24.6, 1.75, 10, 0.085), box(4, -7.0, 18, -1.75, -3.8, 24.6, 1.75, 12, 0.085),
            box(3, 3.8, 12, -1.7, 7.0, 18, 1.7, 10, 0.10), box(5, -7.0, 12, -1.7, -3.8, 18, 1.7, 12, 0.10),
            box(0, -3.4, 24.9, -3.4, 3.4, 32, 3.4, 8, 0.045)};

    // ================================================================== the state
    private final double[] x = new double[ALL * 3], v = new double[ALL * 3], old = new double[ALL * 3], normal = new double[CLOTH * 3];
    /** Joint -> space (3 x 4), at the last picture, now, and at the step being worked out. */
    private final double[][] was = new double[PARTS][], now = new double[PARTS][], at = new double[PARTS][], back = new double[PARTS][], before = new double[PARTS][];
    private final double[] middle = new double[BODY.length * 4];
    private double scale = 1, clock;
    private long last;
    private boolean ready;
    private final int[] near = new int[LOCKS * K], rub = new int[ALL * 2];
    private final double[] drag = new double[ALL * 6];
    private int rubs;
    private double[] blocks = new double[0];
    private long looked = Long.MIN_VALUE;
    private double open, water;

    // ================================================================== one picture
    static void draw(LivingEntity e, LivingEntityPatch<?> patch, OpenMatrix4f[] joints, PoseStack.Pose ps, UnaryOperator<VertexConsumer> trace, MultiBufferSource buffer,
                     Vector4f tint, int overlay, int light, float partial) {
        if (joints[0] == null || joints[1] == null || joints[10] == null || joints[11] == null || !load()) return;
        boolean world = IgrisCloth.inWorld;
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
        MuichiroCloth c = (world ? WORLD : ALONE).computeIfAbsent(e, k -> new MuichiroCloth());
        c.move(e, joints, frame, world);
        c.paint(ps, trace, buffer, tint, overlay, light, out);
    }

    private void move(LivingEntity e, OpenMatrix4f[] joints, double[] frame, boolean world) {
        long t = Util.getNanos();
        double dt = (t - last) / 1e9;
        if (ready && dt < 0.0012) return; // (drawn again in the same picture)
        last = t;
        if (Minecraft.getInstance().isPaused() && ready) return;
        scale = Math.sqrt(frame[0] * frame[0] + frame[4] * frame[4] + frame[8] * frame[8]);
        for (int j = 0; j < PARTS; j++) {
            double[] then = now[j];
            OpenMatrix4f m = joints[j];
            now[j] = m == null ? null : matrix(p -> {
                Vec3 q = OpenMatrix4f.transform(m, p);
                return new Vec3(tx(frame, q.x, q.y, q.z), ty(frame, q.x, q.y, q.z), tz(frame, q.x, q.y, q.z));
            });
            was[j] = then == null ? now[j] : then;
        }
        around(e, world);
        if (!ready || dt > 0.6) {
            hang();
            return;
        }
        // taken somewhere else at once: all of it comes along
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
        for (int i = 1; i <= n; i++) step(i / (double) n, dt / n);
    }

    /** From nothing: as it was cut, then it falls into its folds. */
    private void hang() {
        for (int j = 0; j < PARTS; j++) was[j] = now[j];
        pose(1);
        double[] p = new double[3];
        for (Sheet s : sheets) for (int i = s.off; i < s.off + s.n * s.m; i++) {
            place(s, i, p);
            System.arraycopy(p, 0, x, i * 3, 3);
        }
        for (int i = 0; i < LOCKS; i++) {
            root(i);
            for (int k = 1; k < K; k++) {
                int q = (CLOTH + i * K + k) * 3, b = (i * K + k) * 3;
                for (int a = 0; a < 3; a++) x[q + a] = x[q - 3 + a] + turned(0, a, step, b);
            }
        }
        Arrays.fill(v, 0);
        ready = true;
        double wind = open;
        open = 0;
        neighbours();
        for (int i = 0; i < 160; i++) {
            step(1, STEP);
            for (int k = 0; k < v.length; k++) v[k] *= 0.98;
        }
        open = wind;
    }

    private void around(LivingEntity e, boolean world) {
        if (!world) {
            blocks = new double[0];
            open = 0.1;
            water = -1e6;
            return;
        }
        long tick = e.level().getGameTime();
        if (tick == looked) return;
        looked = tick;
        List<AABB> all = new ArrayList<>();
        for (VoxelShape s : e.level().getBlockCollisions(e, e.getBoundingBox().inflate(1.5, 0.9, 1.5))) all.addAll(s.toAabbs());
        blocks = new double[all.size() * 6];
        for (int i = 0; i < all.size(); i++) {
            AABB b = all.get(i);
            System.arraycopy(new double[]{b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ}, 0, blocks, i * 6, 6);
        }
        double sky = e.level().canSeeSky(BlockPos.containing(e.getEyePosition())) ? 1 : 0.12;
        open += (sky * (1 + 1.2 * e.level().getRainLevel(1) + 1.5 * e.level().getThunderLevel(1)) - open) * 0.05;
        water = e.isInWater() ? e.getFluidHeight(net.minecraft.tags.FluidTags.WATER) + e.getY() : -1e6;
    }

    /** The joints a share k of the way from the last picture to this one, and the boxes on them. */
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
        for (int n = 0; n < BODY.length; n++) {
            Box b = BODY[n];
            double[] m = at[b.joint];
            if (m == null) continue;
            middle[n * 4] = tx(m, b.x, b.y, b.z);
            middle[n * 4 + 1] = ty(m, b.x, b.y, b.z);
            middle[n * 4 + 2] = tz(m, b.x, b.y, b.z);
            middle[n * 4 + 3] = Math.pow(Math.sqrt(b.a * b.a + b.b * b.b + b.c * b.c) * Math.max(scale, 0.2) + 0.11, 2);
        }
    }

    /** Where a point of the cloth would be if it were stiff: on the trunk as it bends, or on the arm. */
    private void place(Sheet s, int i, double[] p) {
        double px = rest[i * 3], py = rest[i * 3 + 1], pz = rest[i * 3 + 2];
        double[] a = s.joint == TRUNK ? at[11] : at[s.joint];
        if (a == null) a = at[11];
        double w = s.joint == TRUNK ? FighterSkin.chest(py) : 1;
        double[] b = at[10];
        p[0] = tx(a, px, py, pz) * w + tx(b, px, py, pz) * (1 - w);
        p[1] = ty(a, px, py, pz) * w + ty(b, px, py, pz) * (1 - w);
        p[2] = tz(a, px, py, pz) * w + tz(b, px, py, pz) * (1 - w);
    }

    private double turned(int joint, int axis, double[] of, int b) {
        double[] m = at[joint];
        return m[axis * 4] * of[b] + m[axis * 4 + 1] * of[b + 1] + m[axis * 4 + 2] * of[b + 2];
    }

    private void root(int lock) {
        int q = (CLOTH + lock * K) * 3, b = lock * 3;
        x[q] = tx(at[0], root[b], root[b + 1], root[b + 2]);
        x[q + 1] = ty(at[0], root[b], root[b + 1], root[b + 2]);
        x[q + 2] = tz(at[0], root[b], root[b + 1], root[b + 2]);
    }

    private static boolean held(int i) {
        return i < CLOTH ? sewn[i] : (i - CLOTH) % K == 0;
    }

    // ================================================================== one step
    private void step(double k, double h) {
        pose(k);
        clock += h;
        normals();
        carry();
        System.arraycopy(x, 0, old, 0, x.length);
        air(h);
        for (int i = 0; i < ALL * 3; i++) x[i] += v[i] * h;
        double[] p = new double[3];
        double soft = Math.min(1.5, h / STEP);
        for (Sheet s : sheets) for (int r = 0; r < s.m; r++) for (int c = 0; c < s.n; c++) {
            int i = s.off + r * s.n + c, q = i * 3;
            place(s, i, p);
            double g = r < s.pin ? 1 : Math.max(s.goal[r], SHAPE) * soft;
            for (int a = 0; a < 3; a++) x[q + a] += (p[a] - x[q + a]) * g;
        }
        for (int i = 0; i < LOCKS; i++) {
            root(i);
            // the hair as it was combed: near the head it goes with the head, the ends with his back
            double[] head = at[0], trunk = at[11];
            double rx = root[i * 3], ry = root[i * 3 + 1], rz = root[i * 3 + 2];
            for (int n = 1; n < K; n++) {
                int q = (CLOTH + i * K + n) * 3, b = (i * K + n) * 3;
                rx += step[b];
                ry += step[b + 1];
                rz += step[b + 2];
                double w = Mth.clamp((n - 1) / 6.0, 0, 1), g = KEEP * soft;
                x[q] += (tx(head, rx, ry, rz) * (1 - w) + tx(trunk, rx, ry, rz) * w - x[q]) * g;
                x[q + 1] += (ty(head, rx, ry, rz) * (1 - w) + ty(trunk, rx, ry, rz) * w - x[q + 1]) * g;
                x[q + 2] += (tz(head, rx, ry, rz) * (1 - w) + tz(trunk, rx, ry, rz) * w - x[q + 2]) * g;
            }
        }
        for (int i = 0; i < len.length; i++) link(i);
        for (int i = len.length - 1; i >= 0; i--) link(i);
        hair(h);
        lie();
        for (int i = 0; i < ALL; i++) if (!held(i) && (i < CLOTH || (i - CLOTH) % K > 1)) touch(i, h);
        strap();
        // caught on something it gives way rather than stretch
        for (Sheet s : sheets) for (int r = s.pin; r < s.m; r++) for (int c = 0; c < s.n; c++) rein(s.at(r, c) * 3, s.at(r - 1, c) * 3, apart(s.at(r, c), s.at(r - 1, c)) * scale * 1.08);
        for (int i = 0; i < ALL * 3; i++) v[i] = Mth.clamp((x[i] - old[i]) / h, -45, 45);
        for (int i = 0; i < rubs; i++) { // what lies on something goes along with it
            int q = rub[i] * 3;
            for (int a = 0; a < 3; a++) v[q + a] += (drag[i * 3 + a] - v[q + a]) * Math.min(1, h * 14);
        }
        rubs = 0;
        calm(h);
    }

    /** 0.171: the scabbard hangs outside the haori and holds it to his left hip: along it the cloth cannot come out past it. */
    private void strap() {
        double[] in = back[1], m = at[1];
        if (in == null || HIP == null) return;
        Sheet s = sheets.get(0);
        // (HIP: its own -z is the way along the scabbard, the last column its mouth)
        double dy = HIP[6] / HIP[10], dx = HIP[2] / HIP[10], px = 1 / 16.0;
        for (int i = s.off + s.pin * s.n; i < s.off + s.n * s.m; i++) {
            int q = i * 3;
            double z = tz(in, x[q], x[q + 1], x[q + 2]), far = z - HIP[11];
            if (far < -1.5 * px || z > 6.5 * px) continue;
            double a = tx(in, x[q], x[q + 1], x[q + 2]), y = ty(in, x[q], x[q + 1], x[q + 2]);
            if (a > -2 * px) continue;
            double off = y - (HIP[7] + dy * far), most = HIP[3] + dx * far + 0.62 * px - Math.max(0, Math.abs(off) - 0.9 * px) * (off < 0 ? 0.4 : 1.1);
            if (a >= most) continue;
            double x0 = x[q], y0 = x[q + 1], z0 = x[q + 2];
            x[q] = tx(m, most, y, z);
            x[q + 1] = ty(m, most, y, z);
            x[q + 2] = tz(m, most, y, z);
            old[q] += x[q] - x0; // (held, not thrown inwards)
            old[q + 1] += x[q + 1] - y0;
            old[q + 2] += x[q + 2] - z0;
        }
    }

    private void carry() {
        Sheet s = sheets.get(0);
        int l = s.at(1, 4), r = s.at(1, s.n - 5), mid = s.at(1, s.n / 2) * 3;
        double[] neck = new double[3], a = new double[3], b = new double[3];
        place(s, mid / 3, neck);
        place(s, l, a);
        place(s, r, b);
        l *= 3;
        r *= 3;
        double ox = x[mid], oz = x[mid + 2], gx = neck[0] - ox, gy = neck[1] - x[mid + 1], gz = neck[2] - oz;
        if (gx * gx + gy * gy + gz * gz > 0.25) return; // (carried off somewhere else)
        double ax = x[r] - x[l], az = x[r + 2] - x[l + 2], bx = b[0] - a[0], bz = b[2] - a[2];
        double turn = Math.atan2(az * bx - ax * bz, ax * bx + az * bz) * CARRY, cos = Math.cos(turn), sin = Math.sin(turn);
        for (int i = 0; i < ALL; i++) {
            if (held(i)) continue;
            int q = i * 3;
            double dx = x[q] - ox, dz = x[q + 2] - oz;
            x[q] = ox + dx * cos + dz * sin + gx * CARRY;
            x[q + 1] += gy * (i < CLOTH ? LIFT : 0.92); // (landing does not throw the hair up)
            x[q + 2] = oz + dz * cos - dx * sin + gz * CARRY;
        }
    }

    /** Weight, wind, and the air it is dragged through: a sheet catches it with its face, a lock all round. */
    private void air(double h) {
        double gust = 0.55 + 0.45 * Math.sin(clock * 0.61) * Math.sin(clock * 0.23 + 1.3), from = 0.7 + 0.35 * Math.sin(clock * 0.11);
        double wx = Math.cos(from) * open * gust, wz = Math.sin(from) * open * gust, neck = x[sheets.get(0).at(1, sheets.get(0).n / 2) * 3 + 1];
        for (int i = 0; i < ALL; i++) {
            if (held(i)) continue;
            boolean sheet = i < CLOTH;
            int q = i * 3;
            boolean wet = x[q + 1] < water;
            // (above his shoulders the haori falls back at once; nor does the hair stand up over his head)
            double high = sheet ? Mth.clamp((x[q + 1] - neck + 0.25) * 4, 0, 2.6) : Mth.clamp((x[q + 1] - x[(CLOTH + (i - CLOTH) / K * K) * 3 + 1] - 0.10) * 4, 0, 1) * 3;
            v[q + 1] -= (wet ? GRAVITY * 0.12 : GRAVITY * ((sheet ? 1.1 : 1.35) + high)) * h;
            double much = (sheet ? 0.75 : 1.3) * WIND, rx = v[q] - wx * much, ry = v[q + 1] * 0.35, rz = v[q + 2] - wz * much, fast = Math.sqrt(rx * rx + ry * ry + rz * rz);
            if (fast > 4) {
                double less = (4 + (fast - 4) * 0.22) / fast;
                rx *= less;
                ry *= less;
                rz *= less;
                fast *= less;
            }
            double e = WIND * Math.min(0.2, fast * 0.033) * (sheet ? 0.45 : 0.4 + 0.6 * ((i - CLOTH) % K) / K);
            double a = x[q] * 2.2 + x[q + 1] * 3.4 - clock * (3 + fast * 1.1), b = x[q + 2] * 2.2 - x[q + 1] * 2.6 + clock * (2.3 + fast * 0.9);
            rx += e * Math.sin(a + 0.8 * Math.sin(b * 0.6));
            ry += e * 0.35 * Math.sin(a * 1.3 + b);
            rz += e * Math.cos(b + 0.7 * Math.sin(a * 0.7));
            if (sheet) {
                double nx = normal[q], ny = normal[q + 1], nz = normal[q + 2], n = rx * nx + ry * ny + rz * nz;
                double lost = n * (1 / (1 + (wet ? 6 : 0.20) * Math.abs(n) * h) - 1), slip = 1 - 1 / (1 + (wet ? 3 : 0.35 + 0.02 * fast) * h);
                v[q] += nx * lost - (rx - nx * n) * slip;
                v[q + 1] += ny * lost - (ry - ny * n) * slip;
                v[q + 2] += nz * lost - (rz - nz * n) * slip;
            } else {
                double lost = 1 - 1 / (1 + (wet ? 5 : 0.60 + 0.11 * fast) * h);
                v[q] -= rx * lost;
                v[q + 1] -= ry * lost;
                v[q + 2] -= rz * lost;
            }
        }
    }

    private void link(int t) {
        int a = ends[t * 2], b = ends[t * 2 + 1], i = a * 3, j = b * 3;
        double dx = x[j] - x[i], dy = x[j + 1] - x[i + 1], dz = x[j + 2] - x[i + 2], d = Math.sqrt(dx * dx + dy * dy + dz * dz), r = len[t] * scale, s = d > r ? pull[t] : push[t];
        if (s == 0 || d < 1e-7) return;
        double k = s * (d - r) / d, ka = sewn[a] ? 0 : sewn[b] ? k : k / 2, kb = sewn[b] ? 0 : sewn[a] ? k : k / 2;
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

    /** The middle of every bunch of locks, point by point. */
    private double[] bunch(double[] of) {
        double[] mid = new double[3 * K * 3];
        int[] many = new int[3];
        for (int i = 0; i < LOCKS; i++) {
            many[group[i]]++;
            for (int k = 0; k < K * 3; k++) mid[group[i] * K * 3 + k] += of[(CLOTH + i * K) * 3 + k];
        }
        for (int g = 0; g < 3; g++) for (int k = 0; k < K * 3; k++) mid[g * K * 3 + k] /= Math.max(1, many[g]);
        return mid;
    }

    private void hair(double h) {
        double[] mid = bunch(x), to = new double[3];
        double soft = Math.min(1.5, h / STEP);
        for (int i = 0; i < LOCKS; i++) {
            double one = seg[i] * scale;
            int first = (CLOTH + i * K) * 3;
            for (int k = 1; k < K; k++) {
                int q = first + k * 3, b = (i * K + k) * 3, on = k + 1 < K ? q + 3 : q;
                double s = Math.min(1, STIFF[k] * soft), g = k < 3 ? 0 : 0.050 * soft, ll = 1e-9, along = 0;
                double[] l = new double[3];
                for (int a = 0; a < 3; a++) {
                    l[a] = x[on + a] - x[q - 3 + a];
                    ll += l[a] * l[a];
                    to[a] = mid[(group[i] * K + k) * 3 + a] + turned(k < 6 ? 0 : 11, a, spread, b) - x[q + a];
                }
                for (int a = 0; a < 3; a++) along += to[a] * l[a] / ll; // (the bunch draws it sideways only)
                for (int a = 0; a < 3; a++) {
                    double pulled = (to[a] - along * l[a]) * g;
                    x[q + a] += (x[q - 3 + a] + turned(0, a, step, b) - x[q + a]) * s + pulled;
                    old[q + a] += pulled; // (gathering the locks is no push)
                }
            }
            for (int k = 2; k < K - 1; k++) bend(first + (k - 1) * 3, first + (k + 1) * 3, one * 1.97, 0.14 * soft); // (curves, never corners)
            for (int n = 0; n < 3; n++) for (int k = 1; k < K; k++) {
                int q = first + k * 3, p = q - 3;
                double dx = x[q] - x[p], dy = x[q + 1] - x[p + 1], dz = x[q + 2] - x[p + 2], d = Math.sqrt(dx * dx + dy * dy + dz * dz);
                if (d < 1e-7) continue;
                double e = (d - one) / d, up = k == 1 ? 0 : 0.5;
                x[p] += dx * e * up;
                x[p + 1] += dy * e * up;
                x[p + 2] += dz * e * up;
                x[q] -= dx * e * (1 - up);
                x[q + 1] -= dy * e * (1 - up);
                x[q + 2] -= dz * e * (1 - up);
            }
            for (int k = 2; k < K; k++) rein(first + k * 3, first, k * one * 1.01);
        }
    }

    private void bend(int i, int j, double least, double s) {
        double dx = x[j] - x[i], dy = x[j + 1] - x[i + 1], dz = x[j + 2] - x[i + 2], d = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (d >= least || d < 1e-7) return;
        double k = s * (d - least) / d / 2;
        for (int a = 0; a < 3; a++) {
            double w = (a == 0 ? dx : a == 1 ? dy : dz) * k;
            x[i + a] += w;
            x[j + a] -= w;
        }
    }

    /** Which point of the haori (not of the sleeves) each point of the hair is next to (once a picture). */
    private void neighbours() {
        Sheet s = sheets.get(0);
        for (int i = 0; i < near.length; i++) {
            near[i] = -1;
            if (i % K < 3) continue;
            int q = (CLOTH + i) * 3;
            double best = 0.05;
            for (int c = 0; c < s.n * s.m; c++) {
                double dx = x[c * 3] - x[q], dy = x[c * 3 + 1] - x[q + 1], dz = x[c * 3 + 2] - x[q + 2], d = dx * dx + dy * dy + dz * dz;
                if (d < best) {
                    best = d;
                    near[i] = c;
                }
            }
        }
    }

    /** The hair lies on the outside of the haori, and weighs on it. */
    private void lie() {
        double gap = 0.055 * scale;
        for (int i = 0; i < near.length; i++) {
            int c = near[i] * 3, q = (CLOTH + i) * 3;
            if (c < 0) continue;
            double d = (x[q] - x[c]) * normal[c] + (x[q + 1] - x[c + 1]) * normal[c + 1] + (x[q + 2] - x[c + 2]) * normal[c + 2];
            if (d >= gap || d < -0.25) continue;
            double much = Math.min(gap - d, 0.02), own = sewn[near[i]] ? 1 : 0.85;
            for (int a = 0; a < 3; a++) {
                x[q + a] += normal[c + a] * much * own;
                x[c + a] -= normal[c + a] * much * (1 - own);
                old[q + a] += normal[c + a] * much * own * 0.65;
            }
        }
    }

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
        int q = i * 3, what = i >= CLOTH ? 8 : i < sheets.get(1).off ? 1 : i < sheets.get(2).off ? 2 : 4;
        double cx = x[q], cy = x[q + 1], cz = x[q + 2];
        for (int n = 0; n < BODY.length; n++) {
            Box b = BODY[n];
            if ((b.what & what) == 0) continue;
            double[] in = back[b.joint];
            if (in == null) continue;
            double gap = what == 8 ? b.hair : 0.035, fx = x[q] - middle[n * 4], fy = x[q + 1] - middle[n * 4 + 1], fz = x[q + 2] - middle[n * 4 + 2];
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
            } else if ((what == 1 || what == 8) && way[i] != 2) { // (inside: out on its own side of him, not at one bound)
                double w = way[i] == 0 ? 1 : -1;
                pz = w * Math.min(w * pz + 0.06, b.c + gap);
            } else if (ax > az) px += Math.signum(px) * Math.min(0.06, gap - ax);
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
        // a knee moves the cloth out of its way, it does not kick it into the air
        old[q] += (x[q] - cx) * 0.65;
        old[q + 1] += (x[q + 1] - cy) * 0.65;
        old[q + 2] += (x[q + 2] - cz) * 0.65;
        double g = what == 8 ? 0.03 : 0.022;
        for (int b = 0; b < blocks.length; b += 6) {
            if (!inside(b, g, x[q], x[q + 1], x[q + 2])) continue;
            double x0 = blocks[b] - g, y1 = blocks[b + 4] + g, z0 = blocks[b + 2] - g, x1 = blocks[b + 3] + g, z1 = blocks[b + 5] + g;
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
        double k = 1 - Math.exp(-h * 34), g = 1 - Math.exp(-h * 3.5);
        for (Sheet s : sheets) for (int r = s.pin; r < s.m; r++) for (int c = 0; c < s.n; c++) {
            int q = s.at(r, c) * 3, u = s.at(r - 1, c) * 3, d = s.at(Math.min(s.m - 1, r + 1), c) * 3, l = s.at(r, c - 1) * 3, e = s.at(r, c + 1) * 3;
            for (int a = 0; a < 3; a++) v[q + a] += ((v[u + a] + v[d + a] + v[l + a] + v[e + a]) / 4 - v[q + a]) * k;
        }
        double[] mid = bunch(v);
        for (int i = 0; i < LOCKS; i++) for (int j = 0; j < K * 3; j++) {
            int q = (CLOTH + i * K) * 3 + j;
            v[q] += (mid[group[i] * K * 3 + j] - v[q]) * g;
        }
        // the swing dies soon, against the speed of his body
        double less = 1 - Math.exp(-h * DAMP);
        for (int a = 0; a < 3; a++) {
            double own = before[11] == null || at[11] == null ? 0 : (at[11][a * 4 + 3] - before[11][a * 4 + 3]) / h * (1 - (a == 1 ? LIFT : CARRY));
            for (int i = 0; i < ALL; i++) if (!held(i)) v[i * 3 + a] += (own - v[i * 3 + a]) * less;
        }
    }

    /** The outside of the cloth at each point. */
    private void normals() {
        for (Sheet s : sheets) for (int r = 0; r < s.m; r++) for (int c = 0; c < s.n; c++)
            normal(x, normal, s.at(r, c) * 3, s.at(r, c - 1) * 3, s.at(r, c + 1) * 3, s.at(Math.max(0, r - 1), c) * 3, s.at(Math.min(s.m - 1, r + 1), c) * 3, s.out);
    }

    private static void normal(double[] x, double[] into, int q, int l, int e, int u, int d, double side) {
        double ax = x[e] - x[l], ay = x[e + 1] - x[l + 1], az = x[e + 2] - x[l + 2], bx = x[u] - x[d], by = x[u + 1] - x[d + 1], bz = x[u + 2] - x[d + 2];
        double nx = ay * bz - az * by, ny = az * bx - ax * bz, nz = ax * by - ay * bx, n = Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (n < 1e-9) return;
        into[q] = nx / n * side;
        into[q + 1] = ny / n * side;
        into[q + 2] = nz / n * side;
    }

    // ================================================================== drawing (back in his own space)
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
        VertexConsumer vc = trace.apply(buffer.getBuffer(RenderType.entityCutoutNoCull(HAORI)));
        for (Sheet t : sheets) if (t.joint == TRUNK || back[t.joint] != null) sheet(vc, m, nm, s, t, tint, overlay, light);
        vc = trace.apply(buffer.getBuffer(RenderType.entityCutoutNoCull(HAIR)));
        for (int i = 0; i < LOCKS; i++) lock(vc, m, nm, s, i, tint, overlay, light);
    }

    private static final int[][] CORNER = {{0, 0}, {0, 1}, {1, 1}, {1, 0}};

    /** Twice as fine as it is worked out, rounded; the outside and the lining. */
    private static void sheet(VertexConsumer vc, Matrix4f m, Matrix3f nm, double[] s, Sheet t, Vector4f tint, int overlay, int light) {
        int wide = t.closed ? t.n * 2 + 1 : t.n * 2 - 1, high = t.m * 2 - 1;
        double[] f = new double[wide * high * 3], n = new double[wide * high * 3];
        for (int r = 0; r < t.m; r++) for (int c = 0; c < wide; c++) for (int a = 0; a < 3; a++) {
            int to = (r * 2 * wide + c) * 3 + a, k = c / 2;
            if (c % 2 == 0) f[to] = s[t.at(r, k) * 3 + a];
            else {
                double p = s[t.at(r, k) * 3 + a], q = s[t.at(r, k + 1) * 3 + a];
                f[to] = curve(t.closed || k > 0 ? s[t.at(r, k - 1) * 3 + a] : 2 * p - q, p, q, t.closed || k + 2 < t.n ? s[t.at(r, k + 2) * 3 + a] : 2 * q - p);
            }
        }
        for (int r = 0; r + 1 < t.m; r++) for (int c = 0; c < wide; c++) for (int a = 0; a < 3; a++) {
            int q = (r * 2 * wide + c) * 3 + a, d = 2 * wide * 3;
            f[q + wide * 3] = curve(r > 0 ? f[q - d] : 2 * f[q] - f[q + d], f[q], f[q + d], r + 2 < t.m ? f[q + 2 * d] : 2 * f[q + d] - f[q]);
        }
        for (int r = 0; r < high; r++) for (int c = 0; c < wide; c++) {
            int l = t.closed ? Math.floorMod(c - 1, wide - 1) : Math.max(0, c - 1), e = t.closed ? (c + 1) % (wide - 1) : Math.min(wide - 1, c + 1);
            normal(f, n, (r * wide + c) * 3, (r * wide + l) * 3, (r * wide + e) * 3, (Math.max(0, r - 1) * wide + c) * 3, (Math.min(high - 1, r + 1) * wide + c) * 3, t.out);
        }
        for (int side = 1; side >= -1; side -= 2) {
            float u0 = t.uv[side > 0 ? 0 : 2], u1 = t.uv[side > 0 ? 1 : 3];
            for (int r = 0; r + 1 < high; r++) for (int c = 0; c + 1 < wide; c++) for (int[] w : CORNER) {
                int q = ((r + w[0]) * wide + c + w[1]) * 3;
                double o = side * 0.007;
                vc.vertex(m, (float) (f[q] + n[q] * o), (float) (f[q + 1] + n[q + 1] * o), (float) (f[q + 2] + n[q + 2] * o)).color(tint.x, tint.y, tint.z, tint.w)
                        .uv(Mth.lerp((c + w[1]) / (wide - 1f), u0 + 0.0005f, u1 - 0.0005f), (r + w[0]) / (high - 1f) * 0.998f + 0.001f).overlayCoords(overlay).uv2(light)
                        .normal(nm, (float) n[q] * side, (float) n[q + 1] * side, (float) n[q + 2] * side).endVertex();
            }
        }
    }

    /** A lock: six sides round a rounded line that waves towards the tip (the wave is only drawn), down to nothing at the end. */
    private static void lock(VertexConsumer vc, Matrix4f m, Matrix3f nm, double[] s, int lock, Vector4f tint, int overlay, int light) {
        int first = (CLOTH + lock * K) * 3, F = (K - 1) * 2 + 1;
        double[] p = new double[F * 3];
        for (int k = 0; k < K; k++) for (int a = 0; a < 3; a++) {
            int q = first + k * 3 + a;
            p[k * 6 + a] = s[q];
            if (k + 1 < K) p[k * 6 + 3 + a] = curve(k > 0 ? s[q - 3] : 2 * s[q] - s[q + 3], s[q], s[q + 3], k + 2 < K ? s[q + 6] : 2 * s[q + 3] - s[q]);
        }
        Vec3 across = new Vec3(Math.cos(turn[lock]), 0, Math.sin(turn[lock]));
        Vec3[] line = new Vec3[F], side = new Vec3[F];
        for (int k = 0; k < F; k++) {
            int a = Math.max(0, k - 1) * 3, b = Math.min(F - 1, k + 1) * 3;
            across = side[k] = square(across, new Vec3(p[b] - p[a], p[b + 1] - p[a + 1], p[b + 2] - p[a + 2]).normalize());
            double g = k / (F - 1.0);
            line[k] = new Vec3(p[k * 3], p[k * 3 + 1], p[k * 3 + 2]).add(across.scale(curl[lock] * Math.pow(g, 1.1) * Math.sin(Math.PI * (g * waves[lock] + phase[lock]))));
        }
        Vec3[][] ring = new Vec3[F][ROUND], face = new Vec3[F][ROUND];
        for (int k = 0; k < F; k++) {
            Vec3 t = line[Math.min(F - 1, k + 1)].subtract(line[Math.max(0, k - 1)]).normalize(), wide = square(side[k], t), up = wide.cross(t);
            double g = k / (F - 1.0), w = thick[lock] * (g < 0.2 ? 0.65 + 0.35 * g / 0.2 : Math.pow(1 - Math.pow((g - 0.2) / 0.8, 2.2), 0.9));
            for (int c = 0; c < ROUND; c++) {
                double cs = Math.cos(c * Math.PI * 2 / ROUND), sn = Math.sin(c * Math.PI * 2 / ROUND);
                ring[k][c] = line[k].add(wide.scale(cs * w)).add(up.scale(sn * w * 0.34));
                face[k][c] = wide.scale(cs * 0.6).add(up.scale(sn)).add(0, 0.35, 0).normalize();
            }
        }
        for (int k = 0; k + 1 < F; k++) for (int c = 0; c < ROUND; c++) for (int[] w : CORNER) {
            int e = (c + w[1]) % ROUND;
            Vec3 at = ring[k + w[0]][e], n = face[k + w[0]][e];
            vc.vertex(m, (float) at.x, (float) at.y, (float) at.z).color(tint.x, tint.y, tint.z, tint.w).uv(MuichiroCloth.tint[lock] * 0.5f + (c + w[1]) / (2f * ROUND), (k + w[0]) / (F - 1f))
                    .overlayCoords(overlay).uv2(light).normal(nm, (float) n.x, (float) n.y, (float) n.z).endVertex();
        }
    }

    private static final int ROUND = 6;

    private static Vec3 square(Vec3 a, Vec3 t) {
        Vec3 q = a.subtract(t.scale(a.dot(t)));
        return q.lengthSqr() < 1e-8 ? new Vec3(1, 0, 0) : q.normalize();
    }

    // ================================================================== for the test run
    /** The longest thread against its own length, how deep the deepest point is in a block, whether anything is lost, how fast it all moves, the time a step takes. */
    private double[] first;

    /** How far cloth and hair are from where they hung at the first report, seen from his chest (blocks: the haori's, the hair's). */
    private double[] sway() {
        double[] p = new double[ALL * 3], far = new double[2];
        double[] m = back[11];
        if (m == null) return far;
        for (int q = 0; q < ALL * 3; q += 3) {
            p[q] = tx(m, x[q], x[q + 1], x[q + 2]);
            p[q + 1] = ty(m, x[q], x[q + 1], x[q + 2]);
            p[q + 2] = tz(m, x[q], x[q + 1], x[q + 2]);
        }
        if (first == null) first = p;
        for (int i = 0; i < ALL; i++) far[i < CLOTH ? 0 : 1] += Math.sqrt(Math.pow(p[i * 3] - first[i * 3], 2) + Math.pow(p[i * 3 + 1] - first[i * 3 + 1], 2) + Math.pow(p[i * 3 + 2] - first[i * 3 + 2], 2)) / (i < CLOTH ? CLOTH : ALL - CLOTH);
        return far;
    }

    static String report(LivingEntity e) {
        MuichiroCloth c = WORLD.get(e);
        if (c == null) return "none";
        double worst = 0, deep = 0, cloth = 0, hair = 0;
        boolean lost = false;
        for (double q : c.x) lost |= !Double.isFinite(q);
        for (Sheet s : sheets) for (int r = s.pin; r < s.m; r++) for (int k = 0; k < s.n; k++) {
            int a = s.at(r, k), b = s.at(r - 1, k);
            worst = Math.max(worst, Math.sqrt(Math.pow(c.x[a * 3] - c.x[b * 3], 2) + Math.pow(c.x[a * 3 + 1] - c.x[b * 3 + 1], 2) + Math.pow(c.x[a * 3 + 2] - c.x[b * 3 + 2], 2)) / (apart(a, b) * c.scale));
        }
        for (int i = 0; i < ALL; i++) {
            int q = i * 3;
            if (held(i)) continue;
            double w = Math.sqrt(c.v[q] * c.v[q] + c.v[q + 1] * c.v[q + 1] + c.v[q + 2] * c.v[q + 2]);
            if (i < CLOTH) cloth += w / CLOTH;
            else hair += w / (ALL - CLOTH);
            for (int b = 0; b < c.blocks.length; b += 6) if (c.inside(b, 0, c.x[q], c.x[q + 1], c.x[q + 2]))
                deep = Math.max(deep, Math.min(c.blocks[b + 4] - c.x[q + 1], Math.min(Math.min(c.x[q] - c.blocks[b], c.blocks[b + 3] - c.x[q]), Math.min(c.x[q + 2] - c.blocks[b + 2], c.blocks[b + 5] - c.x[q + 2]))));
        }
        long t0 = Util.getNanos();
        double[] x = c.x.clone(), v = c.v.clone();
        double clock = c.clock;
        for (int i = 0; i < 40; i++) c.step(1, STEP);
        double ms = (Util.getNanos() - t0) / 40e6;
        System.arraycopy(x, 0, c.x, 0, x.length);
        System.arraycopy(v, 0, c.v, 0, v.length);
        c.clock = clock;
        return String.format(java.util.Locale.ROOT, "lost=%s stretch=%.2f in blocks=%.3f speed: haori=%.2f hair=%.2f sway: haori=%.3f hair=%.3f step=%.3fms", lost, worst, deep, cloth, hair, c.sway()[0], c.sway()[1], ms);
    }
}
