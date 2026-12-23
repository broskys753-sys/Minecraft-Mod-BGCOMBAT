package dev.bgblades.client.fx;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.bgblades.BGBlades;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;

/**
 * 0.103: the energy of Seiran's Z (SrComboFx.energy), after the user's picture: wide brush strokes of light, a needle at the tail and white at the head,
 * and where they land a jagged burst with thin rays and splinters. Nothing is a picture turned over: the shader sr_punch works every piece out for the
 * very moment of the frame, so all of it runs as smoothly as the game does. The clock is its own: the level's is put right by the server once a
 * second, which made everything jump.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, value = Dist.CLIENT)
final class SrPunchFx {
    /** What the shader draws (the numbers are its 'kind'). */
    private static final int STROKE = 0, BURST = 1, SMOKE = 2, SPLINTER = 3, LIGHT = 4;

    private static final float BLUE = 0.1f, HOT = 0.5f, RED = 0.8f;
    /** How big Seiran's Z is drawn. */
    private static final double SIZE = 0.86;
    /** 0.110: 1, or a little less while the normal moves add their own (the user's request: slightly smaller effects there). */
    static double less = 1;
    /** The size of the normal moves (0.111). */
    private static final double NORMAL = 0.74;

    private enum Shape {ARC, FACE, BEAM}

    /** ARC: round p in the plane (x, y) from angle a over b (radians), r = its radius, w wide. FACE: turned to the eye, w across. BEAM: from p to x. */
    private record Piece(Shape shape, int kind, Vec3 p, Vec3 x, Vec3 y, float r, float a, float b, float w, float born, float life, float seed, float force, double floor, float heat) {}

    /** Thrown out at v, slowed by the air, falling. */
    private record Spark(Vec3 p, Vec3 v, float w, float born, float life, float seed, float heat) {
        Vec3 at(float t) {
            double k = (1 - Math.exp(-0.28 * t)) / 0.28;
            return p.add(v.scale(k)).add(0, -0.012 * t * t, 0);
        }
    }

    private static final List<Piece> PIECES = new ArrayList<>();
    private static final List<Spark> SPARKS = new ArrayList<>();
    /** The height of the ground under the two: nothing is drawn into it. */
    static double floor = -1e9;
    private static int clock;
    /** Added to the kind of what is made now: 0.1 blue, 0.5 the red outline of the ultimate, 0.8 red all through. */
    private static float heat = BLUE;
    private static ShaderInstance shader;
    private static boolean broken;

    private SrPunchFx() {}

    /** 0.112: what 'play' makes for one of the normal moves: k = its size, blue or with the red outline, nothing drawn below 'ground'. */
    static void normal(double k, double ground, Runnable play) {
        less = NORMAL * k;
        outline(SrFlame.hot, ground);
        try {
            play.run();
        } finally {
            less = 1;
            outline(false, -1e9);
        }
    }

    static void clear() {
        PIECES.clear();
        SPARKS.clear();
    }

    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent event) {
        // (at the start: whatever this tick makes is born on the new number)
        if (event.phase == TickEvent.Phase.START && !Minecraft.getInstance().isPaused()) clock = (clock + 1) % 100000;
    }

    private static void add(Shape shape, int kind, Vec3 p, Vec3 x, Vec3 y, double r, double a, double b, double w, float delay, float life, float force) {
        PIECES.add(new Piece(shape, kind, p, x, y, (float) r, (float) a, (float) b, (float) w, clock + delay, life, Minecraft.getInstance().level.random.nextFloat(), force, floor, heat));
    }

    /** A blow swung from angle a over 'sweep' (degrees) round c, dark wisps curling on where it ends. */
    static void swing(Vec3 c, Vec3 x, Vec3 y, double r, double a, double sweep, double w, float delay, float life) {
        r *= SIZE * (0.5 + 0.5 * less); // (the way of the fist or the foot hardly changes)
        w *= SIZE * less;
        add(Shape.ARC, STROKE, c, x, y, r, Math.toRadians(a), Math.toRadians(sweep), w, delay, life, 1f);
        add(Shape.ARC, SMOKE, c, x, y, r * 1.04, Math.toRadians(a + sweep * 0.72), Math.toRadians(sweep * 0.40), w * 0.60, delay + life * 0.22f, life * 1.2f, 1f);
    }

    static void smoke(Vec3 c, Vec3 x, Vec3 y, double r, double a, double sweep, double w, float delay, float life) {
        add(Shape.ARC, SMOKE, c, x, y, r * SIZE, Math.toRadians(a), Math.toRadians(sweep), w * SIZE * less, delay, life, 1f);
    }

    /** A blow straight through. */
    static void thrust(Vec3 from, Vec3 to, double w, float delay, float life) {
        add(Shape.BEAM, STROKE, from, to, Vec3.ZERO, 0, 0, 0, w * SIZE * less, delay, life, 1f);
    }

    /** A blow landing: the burst, its light, splinters thrown along 'dir'. */
    static void impact(Vec3 p, double size, Vec3 dir, int sparks, float delay) {
        RandomSource r = Minecraft.getInstance().level.random;
        size *= SIZE * less;
        sparks = (int) Math.round(sparks * Math.sqrt(less));
        add(Shape.FACE, LIGHT, p, Vec3.ZERO, Vec3.ZERO, 0, 0, 0, size * 1.5, delay, 8, 0.6f);
        add(Shape.FACE, BURST, p, Vec3.ZERO, Vec3.ZERO, 0, r.nextFloat() * 6.28, 0, size, delay, 8f + (float) size * 0.5f, 1f);
        Vec3 d = dir.normalize().scale(0.45);
        for (int i = 0; i < sparks; i++) {
            Vec3 v = new Vec3(r.nextGaussian(), r.nextGaussian() + 0.35, r.nextGaussian()).normalize().add(d).scale((0.12 + 0.30 * r.nextDouble()) * (0.6 + 0.16 * size));
            SPARKS.add(new Spark(p.add(v.normalize().scale(0.16 * size)), v, 0.05f + 0.05f * r.nextFloat(), clock + delay + 0.4f * r.nextFloat(), 7 + 7 * r.nextFloat(), r.nextFloat(), heat));
        }
    }

    private record Dash(Vec3 a, Vec3 b, float w, float seed, float force, float heat) {}

    private static final List<Dash> DASHES = new ArrayList<>();

    /** A stroke for the frame that is being drawn, by one who moves it himself (SrNovaFx). */
    static void dash(Vec3 a, Vec3 b, float w, float seed, float force, boolean hot) {
        DASHES.add(new Dash(a, b, w, seed, force, hot ? HOT : BLUE));
    }

    /** What is made from now on has the red outline of the ultimate, or not; 'ground' = the height nothing is drawn below. */
    static void outline(boolean hot, double ground) {
        heat = hot ? HOT : BLUE;
        floor = ground;
    }

    private record Trail(List<Vec3> way, float w, float seed, float force, float heat) {}

    private static final List<Trail> TRAILS = new ArrayList<>();

    /** 0.106: the same stroke along the way a fist or a foot has really gone in the last moments (first = the tail), for the frame that is being drawn. */
    static void trail(List<Vec3> way, float w, float seed, float force, boolean hot) {
        TRAILS.add(new Trail(way, w, seed, force, hot ? HOT : BLUE));
    }

    private static void trail(BufferBuilder out, PoseStack.Pose ps, Vec3 cam, Trail q) {
        double len = 0;
        for (int i = 1; i < q.way.size(); i++) len += q.way.get(i).distanceTo(q.way.get(i - 1));
        // (never a wall before the camera)
        double near = 1e9, gone = 0;
        for (Vec3 p : q.way) near = Math.min(near, p.distanceTo(cam));
        double w = Math.min(Math.min(q.w, len * 0.6), near * 0.35);
        if (w < 0.02) return;
        int code = code(len / w);
        Vec3 pa = null, pb = null, was = null;
        float pu = 0;
        for (int i = 0; i < q.way.size(); i++) {
            Vec3 p = q.way.get(i), run = q.way.get(Math.min(i + 1, q.way.size() - 1)).subtract(q.way.get(Math.max(i - 1, 0))), m = p.subtract(cam);
            if (i > 0) gone += p.distanceTo(q.way.get(i - 1));
            Vec3 side = run.cross(m);
            side = side.lengthSqr() < 1e-9 ? was == null ? new Vec3(0, 1, 0) : was : side.normalize();
            if (was != null && side.dot(was) < 0) side = side.scale(-1);
            was = side;
            Vec3 a = m.subtract(side.scale(w * 0.5)), b = m.add(side.scale(w * 0.5));
            float u = (float) (gone / len);
            if (pa != null) quad(out, ps, pa, pb, b, a, pu, u, code, q.seed, 0.30f, STROKE + q.heat, q.force);
            pa = a;
            pb = b;
            pu = u;
        }
    }

    /** Draws them (the caller is within a render stage of the world). */
    static void dashes(PoseStack.Pose ps, Vec3 cam, float partial) {
        if (!TRAILS.isEmpty() && ready()) {
            BufferBuilder out = Tesselator.getInstance().getBuilder();
            out.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            for (Trail q : TRAILS) trail(out, ps, cam, q);
            flush(out, clock + partial);
        }
        TRAILS.clear();
        if (!DASHES.isEmpty() && ready()) {
            BufferBuilder out = Tesselator.getInstance().getBuilder();
            out.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            for (Dash q : DASHES) beam(out, ps, q.a.subtract(cam), q.b.subtract(cam), q.w, q.seed, 0.30f, STROKE + q.heat, q.force);
            flush(out, clock + partial);
        }
        DASHES.clear();
    }

    // ================================================================== the ultimate
    /** What 'play' adds to the pieces of SrComboFx, SrFlame and SrAirFx is taken out again and made here, in this brush: the ultimate's Z, X and C
     *  (not its G, nor the moves outside it, which draw those pieces as they always have). */
    static void brush(Runnable play) {
        if (!ready() || !SrFlame.ready()) {
            play.run();
            return;
        }
        int arcs = SrComboFx.ARCS.size(), cards = SrComboFx.CARDS.size(), bolts = SrComboFx.BOLTS.size(), darts = SrComboFx.DARTS.size(), crowns = SrComboFx.CROWNS.size(),
                tufts = SrFlame.TUFTS.size(), airs = SrAirFx.PIECES.size();
        play.run();
        RandomSource r = Minecraft.getInstance().level.random;
        float now = SrComboFx.now();
        floor = -1e9;
        for (SrComboFx.Arc a : since(SrComboFx.ARCS, arcs)) {
            heat = a.hot() ? HOT : BLUE;
            boolean stroke = a.tex().getPath().contains("slash");
            // (a thin ring of threads far out would only be specks)
            if (!stroke && a.width() < 0.5f && a.r1() > 2.2f && a.tex().getPath().contains("wisp")) continue;
            // (nothing wider than its own way round)
            float rad = stroke ? a.r0() * 1.04f : (a.r0() + a.r1()) * 0.5f, wide = Math.min(a.width() * (stroke ? 1.3f : 1.4f), rad * 1.15f);
            add(Shape.ARC, stroke ? STROKE : SMOKE, a.c(), a.x().normalize(), a.y().normalize(), rad, a.a0(), a.sweep(), wide, a.born() - now, a.life() + (stroke ? 5 : 2), a.alpha());
        }
        int n = 0;
        for (SrComboFx.Card c : List.copyOf(SrComboFx.CARDS.subList(Math.min(cards, SrComboFx.CARDS.size()), SrComboFx.CARDS.size()))) {
            if (c.add()) continue;
            heat = c.hot() ? HOT : BLUE;
            if (c.dir() != null) {
                // one in three of a sheaf: these are wider
                if (n++ % 3 == 0) add(Shape.BEAM, STROKE, c.pos().subtract(c.dir().scale(0.25 * c.s1())), c.pos().add(c.dir().scale(c.s1() * 1.15)), Vec3.ZERO, 0, 0, 0,
                        Math.min(0.8, c.w() * 0.38) * c.s1(), c.born() - now, c.life() + 3, c.alpha());
            } else {
                int kind = SrComboFx.fire(c.tex());
                if (kind == -1) continue;
                if (kind == SrFlame.STAR) add(Shape.FACE, BURST, c.pos(), Vec3.ZERO, Vec3.ZERO, 0, c.rot(), 0, Math.max(c.s0(), c.s1()) * 2.4, c.born() - now, Math.max(8, c.life() * 1.5f), c.alpha());
            }
            SrComboFx.CARDS.remove(c);
        }
        for (SrComboFx.Bolt b : since(SrComboFx.BOLTS, bolts)) {
            heat = b.hot() ? HOT : BLUE;
            boolean ray = b.tex().getPath().contains("sr_ray");
            add(Shape.BEAM, ray ? SPLINTER : STROKE, b.a(), b.b(), Vec3.ZERO, 0, 0, 0, b.width() * (ray ? 0.3f : 1.3f), b.born() - now, b.life() + (ray ? 0 : 3), 1f);
        }
        for (SrComboFx.Dart d : since(SrComboFx.DARTS, darts))
            SPARKS.add(new Spark(d.pos(), d.vel(), d.width() * 1.1f, clock + d.born() - now, d.life() + 3, r.nextFloat(), d.red() ? RED : d.hot() ? HOT : BLUE));
        for (SrFlame.Tuft q : since(SrFlame.TUFTS, tufts))
            SPARKS.add(new Spark(q.pos(), q.vel().scale(1.6).add(0, 0.05, 0), 0.05f + 0.10f * q.size(), clock + q.born() - now, q.life(), r.nextFloat(), q.red() ? RED : q.hot() ? HOT : BLUE));
        for (SrComboFx.Crown c : since(SrComboFx.CROWNS, crowns)) {
            heat = c.hot() ? HOT : BLUE;
            for (int i = 0; i < 9; i++) {
                double w = c.a0() + Math.PI * 2 * i / 9;
                Vec3 o = new Vec3(Math.cos(w), 0, Math.sin(w)), foot = c.c().add(o.scale(c.r0() * 0.8));
                add(Shape.BEAM, STROKE, foot, foot.add(o.scale(c.r1() - c.r0() * 0.4)).add(0, c.h() * (1.0 + 0.5 * r.nextDouble()), 0), Vec3.ZERO, 0, 0, 0, c.h() * 0.7, c.born() - now, c.life() + 3, 1f);
            }
        }
        for (SrAirFx.Piece q : List.copyOf(SrAirFx.PIECES.subList(Math.min(airs, SrAirFx.PIECES.size()), SrAirFx.PIECES.size()))) {
            heat = q.red() ? RED : q.hot() ? HOT : BLUE;
            float delay = q.born() - now;
            switch (q.kind()) {
                case SrFlame.STAR -> add(Shape.FACE, BURST, q.pos(), Vec3.ZERO, Vec3.ZERO, 0, q.seed() * 6.28, 0, q.s1() * 1.6, delay, q.life() * 1.4f, q.alpha());
                // the ring: a stroke that runs right round
                case SrFlame.HOOP -> {
                    Vec3 up = q.dir() == null ? new Vec3(0, 1, 0) : q.dir().normalize(), x = up.cross(Math.abs(up.y) < 0.9 ? new Vec3(0, 1, 0) : new Vec3(1, 0, 0)).normalize();
                    add(Shape.ARC, STROKE, q.pos().add(up.scale(0.15)), x, up.cross(x).normalize(), q.s1() * 0.40, q.seed() * 6.28, 5.6, Math.min(1.1, q.s1() * 0.20), delay, q.life() + 3, q.alpha());
                }
                // the pillar: strokes shot up side by side
                case SrFlame.COLUMN -> {
                    for (int i = 0; i < 5; i++) {
                        double w = q.seed() * 6.28 + i * 1.2566, far = i == 0 ? 0 : q.s0() * 0.16;
                        Vec3 foot = q.pos().add(Math.cos(w) * far, -0.1, Math.sin(w) * far);
                        add(Shape.BEAM, STROKE, foot, foot.add(0, q.s1() * (i == 0 ? 1.15 : 0.65 + 0.35 * r.nextDouble()), 0), Vec3.ZERO, 0, 0, 0, q.s0() * (i == 0 ? 0.50 : 0.30), delay + 0.5f * i, q.life() + 2, q.alpha());
                    }
                }
                default -> {
                    continue;
                }
            }
            SrAirFx.PIECES.remove(q);
        }
        heat = BLUE;
    }

    /** Takes out what was added after the first n. */
    private static <T> List<T> since(List<T> list, int n) {
        List<T> tail = list.subList(Math.min(n, list.size()), list.size()), out = List.copyOf(tail);
        tail.clear();
        return out;
    }

    private static boolean ready() {
        if (shader != null) return true;
        if (broken) return false;
        try {
            shader = new ShaderInstance(Minecraft.getInstance().getResourceManager(), new ResourceLocation(BGBlades.MOD_ID, "sr_punch"), DefaultVertexFormat.POSITION_TEX_COLOR);
        } catch (Throwable ex) {
            broken = true;
            BGBlades.LOGGER.warn("[bgblades] punch shader not loaded: {}", ex.toString());
        }
        return shader != null;
    }

    // ================================================================== drawing
    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || PIECES.isEmpty() && SPARKS.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            clear();
            return;
        }
        if (!ready()) return;
        float partial = event.getPartialTick(), time = clock + partial;
        // (the clock starts again after 100000)
        PIECES.removeIf(q -> time >= q.born + q.life || q.born - time > 60);
        SPARKS.removeIf(q -> time >= q.born + q.life || q.born - time > 60);
        Vec3 cam = event.getCamera().getPosition();
        PoseStack.Pose ps = event.getPoseStack().last();
        BufferBuilder out = Tesselator.getInstance().getBuilder();
        out.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        // what lies under comes first
        for (int layer = 0; layer < 3; layer++) {
            for (Piece q : PIECES) if (time >= q.born && layer(q.kind) == layer) draw(out, ps, cam, q, (time - q.born) / q.life);
            if (layer == 0) for (Spark q : SPARKS) if (time >= q.born) spark(out, ps, cam, q, time - q.born);
        }
        flush(out, time);
    }

    private static void flush(BufferBuilder out, float time) {
        SrComboFx.resync();
        RenderSystem.enableBlend();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(() -> shader);
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        shader.safeGetUniform("Ult").set(time % 4096f, 0f, 0f, 0f);
        BufferUploader.drawWithShader(out.end());
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        SrComboFx.resync();
    }

    private static int layer(int kind) {
        return switch (kind) {
            case LIGHT, SMOKE -> 0;
            case STROKE -> 2;
            default -> 1;
        };
    }

    private static void draw(BufferBuilder out, PoseStack.Pose ps, Vec3 cam, Piece q, float l) {
        switch (q.shape) {
            case ARC -> {
                Vec3 pi = null, po = null, was = null;
                Vec3 pn = q.x.cross(q.y).normalize();
                int seg = Mth.clamp((int) (Math.abs(q.b) * q.r * 22), 72, 220), code = code(Math.abs(q.b) * q.r / q.w);
                for (int i = 0; i <= seg; i++) {
                    float s = (float) i / seg;
                    double th = q.a + q.b * s, cs = Math.cos(th), sn = Math.sin(th);
                    Vec3 o = q.x.scale(cs).add(q.y.scale(sn)), run = q.y.scale(cs).subtract(q.x.scale(sn)), mid = q.p.add(o.scale(q.r)).subtract(cam);
                    // its width across the line of sight, its inside always on the inside
                    Vec3 w = run.cross(mid).normalize();
                    if (was == null ? w.dot(o) < 0 : w.dot(was) < 0) w = w.scale(-1);
                    was = w;
                    w = w.add(pn.scale(0.15 * Math.tanh(4 * w.dot(pn)))).normalize().scale(q.w * 0.5);
                    Vec3 a = above(mid.subtract(w), q, cam, 0.03), b = above(mid.add(w), q, cam, 0.05);
                    if (pi != null) quad(out, ps, pi, po, b, a, (i - 1f) / seg, s, code, q.seed, l, q.kind + q.heat, q.force);
                    pi = a;
                    po = b;
                }
            }
            case FACE -> {
                Vec3 m = q.p.subtract(cam), view = m.normalize(), ax = view.cross(new Vec3(0, 1, 0.001)).normalize(), ay = ax.cross(view).normalize();
                // (never more than most of the picture, however near)
                double wide = q.kind == BURST ? Math.min(q.w, m.length() * (SrNovaFx.filming() ? 0.8 : 1.15)) : q.w, cs = Math.cos(q.a) * wide * 0.5, sn = Math.sin(q.a) * wide * 0.5;
                Vec3 x = ax.scale(cs).add(ay.scale(sn)), y = ay.scale(cs).subtract(ax.scale(sn));
                // nearer to the eye and smaller by as much: the same to see, but before the bodies and the ground it lands on
                double low = q.p.y - 0.36 * wide, near = 1 - Math.min(0.6 / m.length(), 0.3);
                if (low < q.floor && cam.y > q.floor + 0.1) near = Math.min(near, Math.max(0.5, (cam.y - q.floor) / (cam.y - low)));
                face(out, ps, m.scale(near), x.scale(near), y.scale(near), q.seed, l, q.kind + q.heat, q.force);
            }
            case BEAM -> beam(out, ps, q.p.subtract(cam), q.x.subtract(cam), SrNovaFx.filming() && q.kind == STROKE ? (float) Math.min(q.w, reach(q.p.subtract(cam), q.x.subtract(cam)) * 0.32) : q.kind == SPLINTER ? (float) Math.min(q.w, q.p.add(q.x).scale(0.5).distanceTo(cam) * 0.012) : q.w, q.seed, l, q.kind + q.heat, q.force);
        }
    }

    /** How near the camera (the origin) the way from a to b comes. */
    private static double reach(Vec3 a, Vec3 b) {
        Vec3 d = b.subtract(a);
        return a.add(d.scale(Mth.clamp(-a.dot(d) / Math.max(d.lengthSqr(), 1e-6), 0, 1))).length();
    }

    private static void spark(BufferBuilder out, PoseStack.Pose ps, Vec3 cam, Spark q, float t) {
        Vec3 head = q.at(t + 0.15f).subtract(cam);
        beam(out, ps, q.at(Math.max(0, t - 1.6f)).subtract(cam), head, (float) Math.min(q.w, head.length() * 0.022), q.seed, t / q.life, SPLINTER + q.heat, 1f);
    }

    /** From a (u = 0) to b, turned to the eye, its upper edge up. */
    private static void beam(BufferBuilder out, PoseStack.Pose ps, Vec3 a, Vec3 b, float w, float seed, float l, float kind, float force) {
        Vec3 side = b.subtract(a).cross(a.add(b));
        if (side.lengthSqr() < 1e-9) return;
        side = side.normalize().scale(w * 0.5);
        if (side.y < 0) side = side.scale(-1);
        quad(out, ps, a.subtract(side), a.add(side), b.add(side), b.subtract(side), 0, 1, code(b.subtract(a).length() / w), seed, l, kind, force);
    }

    private static void face(BufferBuilder out, PoseStack.Pose ps, Vec3 m, Vec3 x, Vec3 y, float seed, float l, float kind, float force) {
        quad(out, ps, m.subtract(x).subtract(y), m.subtract(x).add(y), m.add(x).add(y), m.add(x).subtract(y), 0, 1, 8, seed, l, kind, force);
    }

    private static Vec3 above(Vec3 p, Piece q, Vec3 cam, double by) {
        // (flattened little by little as it comes down, or it would bend at a corner)
        double y = q.floor + by - cam.y, h = p.y - y, k = 0.25;
        return h < k && h > -1.8 ? new Vec3(p.x, y + k * Math.exp(h / k - 1), p.z) : p;
    }

    /** Length / width, in eighths, as the shader reads it. */
    private static int code(double ratio) {
        return Mth.clamp((int) Math.round(ratio * 8), 1, 400);
    }

    /** a (u0, v 0), b (u0, v 1), c (u1, v 1), d (u1, v 0). */
    private static void quad(BufferBuilder out, PoseStack.Pose ps, Vec3 a, Vec3 b, Vec3 c, Vec3 d, float u0, float u1, int code, float seed, float l, float kind, float force) {
        float v = 2f * code;
        vertex(out, ps, a, u0, v, seed, l, kind, force);
        vertex(out, ps, b, u0, v + 1, seed, l, kind, force);
        vertex(out, ps, c, u1, v + 1, seed, l, kind, force);
        vertex(out, ps, d, u1, v, seed, l, kind, force);
    }

    private static void vertex(BufferBuilder out, PoseStack.Pose ps, Vec3 p, float u, float v, float seed, float l, float kind, float force) {
        out.vertex(ps.pose(), (float) p.x, (float) p.y, (float) p.z).uv(u, v)
                .color(seed, Mth.clamp(l, 0f, 1f), kind / 16f, Mth.clamp(force, 0f, 1f)).endVertex();
    }
}
