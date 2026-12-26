package dev.bgblades.client.fx;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.bgblades.BGBlades;
import dev.bgblades.client.IgrisSword;
import dev.bgblades.client.animation.AnimationSystem;
import dev.bgblades.combat.CombatAction;
import dev.bgblades.registry.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;

/**
 * 0.147: what Igris' greatsword leaves behind in his four M1s (the user's request): a black trail for the first three, red and black
 * for the last, whose blade burns red; there a short dark red arc of energy where it comes down and bits rising from the ground.
 * <p>
 * The trail is the real way of the blade: at every drawn frame the sword says where its fist and its point are (blade()), and a ribbon is laid
 * through those places. Textures: tools/igrisfxgen.py. The bits and dust are NullFx' pieces in his colours.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, value = Dist.CLIENT)
public final class IgrisFx {
    private static final ResourceLocation TRAIL = tex("ig_trail"), TRAIL_RED = tex("ig_trail_red"), ARC = tex("ig_arc"), BIT = tex("ig_bit"), CUT = tex("ig_cut");
    private static final float[] BLACK = {0.02f, 0.015f, 0.02f}, DARK = {0.42f, 0.02f, 0.05f}, RED = {0.80f, 0.06f, 0.08f}, SOOT = {0.10f, 0.06f, 0.07f};
    private static final Vec3 UP = new Vec3(0, 1, 0), FORE = new Vec3(0, 0, 0);
    /** Along the sword (pixels from the pommel): the fist, where the trail begins, the point. */
    private static final double FIST = 12.3, INNER = 25, POINT = 55;
    /** How long a stretch of the trail stays (ticks). */
    private static final float LIFE = 5.5f;
    /** From which tick to which each blow draws its trail. */
    private static final float[][] DRAWN = {{3.6f, 7.4f}, {2.3f, 6.6f}, {3.4f, 7.6f}, {6.5f, 10.4f}};

    /** Where the sword was: fist and point; since = how long after the trail began (it begins thin); cut = the first of its blow. */
    private record Place(Vec3 fist, Vec3 way, float time, float since, boolean red, boolean cut) {}

    private record Wave(Vec3 c, Vec3 f, float born) {}

    private static final Map<Integer, List<Place>> TRAILS = new HashMap<>();
    /** The same before his own eyes, in the space of the view. */
    private static final List<Place> FIRST = new ArrayList<>();
    private static final List<Wave> WAVES = new ArrayList<>();
    private static final float WAVE = 8f;

    private IgrisFx() {}

    private static ResourceLocation tex(String n) {
        return new ResourceLocation(BGBlades.MOD_ID, "textures/entity/" + n + ".png");
    }

    // ================================================================== the glow of the blade
    private static float age(LivingEntity e, float partial) {
        return AnimationSystem.age(e) + partial;
    }

    /** The whole blade, 0..1: it takes fire as it goes up for the fourth, and cools once it is down. */
    public static float heat(LivingEntity e, float partial) {
        if (AnimationSystem.current(e) != CombatAction.IGRIS_M1_4) return 0;
        float t = age(e, partial);
        return Mth.clamp((t - 1.5f) / 4f, 0, 1) * Mth.clamp((24f - t) / 6f, 0, 1);
    }

    /** The point alone, as each of the first three strikes. */
    public static float point(LivingEntity e, float partial) {
        CombatAction a = AnimationSystem.current(e);
        if (a == null || !a.isIgrisM1() || a == CombatAction.IGRIS_M1_4) return 0;
        float t = age(e, partial), hit = a == CombatAction.IGRIS_M1_2 ? 4 : 5;
        return Mth.clamp((t - hit + 1.5f) / 1.5f, 0, 1) * Mth.clamp((hit + 5f - t) / 4f, 0, 1);
    }

    // ================================================================== the trail
    /** Where his sword is drawn in this frame (sword space -> world). */
    public static void blade(LivingEntity e, float partial, UnaryOperator<Vec3> to) {
        note(TRAILS.computeIfAbsent(e.getId(), k -> new ArrayList<>()), e, partial, to);
        Vec3 fist = to.apply(IgrisSword.along(FIST));
        IgrisSmoke.at(e.getId(), fist, to.apply(IgrisSword.along(POINT)).subtract(fist), NullFx.real() + partial, heat(e, partial));
    }

    private static void note(List<Place> l, LivingEntity e, float partial, UnaryOperator<Vec3> to) {
        CombatAction a = AnimationSystem.current(e);
        if (a == null || !a.isIgrisM1()) return;
        float t = age(e, partial), time = NullFx.real() + partial;
        float[] w = DRAWN[a.comboIndex()];
        if (t < w[0] || t > w[1]) return;
        Place last = l.isEmpty() ? null : l.get(l.size() - 1);
        if (last != null && time - last.time < 0.02f && time >= last.time) return; // (drawn twice in one frame)
        Vec3 fist = to.apply(IgrisSword.along(FIST));
        l.add(new Place(fist, to.apply(IgrisSword.along(POINT)).subtract(fist), time, t - w[0], a == CombatAction.IGRIS_M1_4, last == null || time - last.time > 2.5f || time < last.time));
        if (l.size() > 400) l.remove(0);
    }

    /** First person: the same, drawn at once (sword space -> view). */
    public static void firstPerson(LivingEntity e, float partial, UnaryOperator<Vec3> to, MultiBufferSource buffers) {
        float heat = heat(e, partial);
        if (heat > 0.01f) {
            if (buffers instanceof MultiBufferSource.BufferSource b) b.endBatch(); // (the sword first: the smoke lies round it)
            Vec3 fist = to.apply(IgrisSword.along(FIST));
            IgrisSmoke.first(fist, to.apply(IgrisSword.along(POINT)).subtract(fist), NullFx.real() + partial, heat);
        }
        note(FIRST, e, partial, to);
        ribbon(FIRST, NullFx.real() + partial, FORE, new Matrix4f(), new Matrix3f(), buffers, 0.9f);
    }

    private static void ribbon(List<Place> l, float time, Vec3 cam, Matrix4f m, Matrix3f n, MultiBufferSource buffers, float strength) {
        l.removeIf(p -> time - p.time > LIFE || p.time - time > 2);
        if (l.size() < 2) return;
        for (int pass = 0; pass < 2; pass++) {
            VertexConsumer vc = null;
            for (int i = 0; i < l.size() - 1; i++) {
                Place b = l.get(i), c = l.get(i + 1);
                if (c.cut || pass == 1 && !c.red) continue;
                if (vc == null) vc = buffers.getBuffer(RenderType.entityTranslucentEmissive(pass == 0 ? TRAIL : TRAIL_RED));
                Place a = i > 0 && !b.cut ? l.get(i - 1) : b, d = i + 2 < l.size() && !l.get(i + 2).cut ? l.get(i + 2) : c;
                // (as many steps as the angle asks for)
                double cos = b.way.normalize().dot(c.way.normalize());
                int steps = Mth.clamp((int) Math.ceil(Math.toDegrees(Math.acos(Mth.clamp(cos, -1, 1))) / 5), 1, 24);
                for (int k = 0; k < steps; k++) {
                    corners(vc, a, b, c, d, k / (float) steps, time, cam, m, n, pass, strength, false);
                    corners(vc, a, b, c, d, (k + 1) / (float) steps, time, cam, m, n, pass, strength, true);
                }
            }
        }
    }

    private static void corners(VertexConsumer vc, Place a, Place b, Place c, Place d, float u, float time, Vec3 cam, Matrix4f m, Matrix3f n, int pass, float strength, boolean back) {
        Vec3 fist = spline(a.fist, b.fist, c.fist, d.fist, u), way = spline(a.way, b.way, c.way, d.way, u);
        way = way.normalize().scale(Mth.lerp(u, b.way.length(), c.way.length()));
        float k = Mth.clamp((time - Mth.lerp(u, b.time, c.time)) / LIFE, 0, 1), open = Mth.clamp(Mth.lerp(u, b.since, c.since) / 1.3f, 0, 1), al = strength * (1 - k * k) * (pass == 0 ? 0.92f : 1f) * Math.min(1, open * 3);
        double in = (POINT - (POINT - INNER - 12 * k) * (0.05 + 0.95 * Math.sqrt(open)) - FIST) / (POINT - FIST), out = 1.02 - 0.05 * k; // (thinner towards its end)
        Vec3 p = fist.add(way.scale(in)).subtract(cam), q = fist.add(way.scale(out)).subtract(cam);
        float[] col = pass == 0 ? BLACK : RED;
        float hot = pass == 0 ? 0 : 0.35f * (1 - k); // (brightest at the blade)
        SeiranFx.raw(vc, m, n, back ? q : p, k, back ? 0 : 1, col[0] + hot, col[1] + hot * 0.5f, col[2] + hot * 0.35f, al);
        SeiranFx.raw(vc, m, n, back ? p : q, k, back ? 1 : 0, col[0] + hot, col[1] + hot * 0.5f, col[2] + hot * 0.35f, al);
    }

    private static Vec3 spline(Vec3 a, Vec3 b, Vec3 c, Vec3 d, double u) {
        double u2 = u * u, u3 = u2 * u;
        return a.scale(-0.5 * u3 + u2 - 0.5 * u).add(b.scale(1.5 * u3 - 2.5 * u2 + 1)).add(c.scale(-1.5 * u3 + 2 * u2 + 0.5 * u)).add(d.scale(0.5 * u3 - 0.5 * u2));
    }

    // ================================================================== the blows
    /** One of his M1s begins (AnimationSystem.playAction). */
    public static void onAction(LivingEntity e, CombatAction a) {
        if (e.level() instanceof ClientLevel level) SrM1Fx.start(level, e, a);
    }

    /** Tick by tick (SrM1Fx); f = towards the target, d = how far it is, v = it (null: nobody there). */
    static void m1(ClientLevel level, LivingEntity a, LivingEntity v, Vec3 f, double d, CombatAction action, int t) {
        Vec3 o = a.position();
        RandomSource r = level.random;
        switch (action) {
            case IGRIS_M1_1 -> {
                if (t == 4) NullFx.sound(level, o, ModSounds.SWING_HEAVY.get(), 0.8f, 1.05f);
                if (t == 5) NullFx.stones(level, o.add(f.scale(0.35)), 5, 0.08); // (the weight onto the front foot)
            }
            case IGRIS_M1_2 -> {
                if (t == 3) NullFx.sound(level, o, ModSounds.SWING_HEAVY.get(), 0.8f, 1.2f);
            }
            case IGRIS_M1_3 -> {
                if (t == 4) NullFx.sound(level, o, ModSounds.SWING_HEAVY.get(), 0.85f, 0.95f);
                if (t == 5) NullFx.stones(level, o.add(f.scale(0.8)), 7, 0.10);
            }
            default -> {
                if (t == 2) NullFx.sound(level, o, SoundEvents.FIRECHARGE_USE, 0.35f, 0.7f); // (the blade takes fire)
                if (t == 8) NullFx.sound(level, o, ModSounds.SWING_HEAVY.get(), 1.1f, 0.75f);
                if (t == 9) down(level, a, v, o, f, r);
                if (t > 9 && t <= 14) rise(r, o.add(f.scale(2.1)), 4, 1.3);
            }
        }
    }

    /** The blade reaches the ground in front of him. */
    private static void down(ClientLevel level, LivingEntity a, LivingEntity v, Vec3 o, Vec3 f, RandomSource r) {
        Vec3 g = o.add(f.scale(2.0));
        boolean ground = a.onGround() || !level.noCollision(a, a.getBoundingBox().move(0, -0.6, 0));
        WAVES.add(new Wave(o.add(f.scale(0.75)).add(0, 0.06, 0), f, NullFx.real()));
        NullFx.sound(level, g, SoundEvents.GENERIC_EXPLODE, v != null ? 0.45f : 0.3f, 1.1f);
        EffectsManager.shakeOnly(g, v != null ? 0.85f : 0.45f, 7);
        rise(r, g, 18, 1.5);
        if (!ground) return;
        NullFx.sound(level, g, ModSounds.LAND_HEAVY.get(), 0.9f, 0.9f);
        NullFx.stones(level, g, 22, 0.20);
        EffectsManager.groundFractureDark(level, g, 1.2, false);
        for (int i = 0; i < 8; i++) {
            Vec3 w = NullFx.sph(r, 1).multiply(1, 0, 1).add(f.scale(0.2)).normalize();
            NullFx.Piece p = NullFx.add(g.add(w.scale(0.5)).add(0, 0.12, 0), NullFx.PUFF, 0.45f, 1.2f, r.nextFloat(), 10 + r.nextInt(5), 0.40f, SOOT);
            p.vel = w.scale(0.10).add(0, 0.015, 0);
            p.hold = 0.15f;
        }
    }

    /** Bits of black and dark red coming up from the ground. */
    private static void rise(RandomSource r, Vec3 g, int n, double wide) {
        for (int i = 0; i < n; i++) {
            float s = 0.07f + 0.09f * r.nextFloat(), c = r.nextFloat();
            NullFx.Piece p = NullFx.add(g.add((r.nextDouble() - 0.5) * 2 * wide, 0.05, (r.nextDouble() - 0.5) * 2 * wide), BIT, s, s * 0.35f, r.nextFloat() * 2, 14 + r.nextInt(12), 1f, c < 0.4f ? BLACK : c < 0.75f ? DARK : RED);
            p.vel = new Vec3(r.nextGaussian() * 0.012, 0.07 + 0.10 * r.nextDouble(), r.nextGaussian() * 0.012);
            p.turn = (float) (r.nextGaussian() * 0.15);
            p.hold = 0.55f;
        }
    }

    /** A blow of his landed (HitMsg): the slit it opens, along the way of the blade. */
    static void landed(ClientLevel level, Entity attacker, Entity target, Vec3 at, CombatAction a) {
        RandomSource r = level.random;
        Vec3 f = (target == null ? at : target.position()).subtract(attacker == null ? at : attacker.position()).multiply(1, 0, 1);
        f = f.lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : f.normalize();
        Vec3 left = new Vec3(f.z, 0, -f.x), way = switch (a) {
            case IGRIS_M1_1 -> left.add(0, -0.9, 0);
            case IGRIS_M1_2 -> left.scale(-1).add(0, 0.05, 0);
            case IGRIS_M1_3 -> UP.add(f.scale(0.2));
            default -> UP.scale(-1).add(f.scale(0.2));
        };
        way = way.normalize();
        boolean last = a == CombatAction.IGRIS_M1_4;
        float k = last ? 1.35f : 1f;
        Vec3 p = at.subtract(f.scale(0.35));
        NullFx.dart(p, way, CUT, 1.1f * k, 2.5f * k, 0.11f, 0, 3.2f, 1f).col = last ? DARK : BLACK;
        NullFx.dart(p.subtract(f.scale(0.02)), way, CUT, 0.8f * k, 2.0f * k, 0.04f, 0, 2.6f, 1f).col = RED;
        for (int i = 0; i < (last ? 12 : 8); i++) {
            float s = 0.05f + 0.06f * r.nextFloat();
            NullFx.Piece b = NullFx.add(p.add(NullFx.sph(r, 0.4)), BIT, s, s * 0.3f, r.nextFloat(), 8 + r.nextInt(9), 1f, r.nextFloat() < 0.6f ? BLACK : RED);
            b.vel = way.scale(0.10 + 0.12 * r.nextDouble()).add(NullFx.sph(r, 0.14));
            b.fall = 0.014f;
            b.hold = 0.6f;
        }
        EffectsManager.shakeOnly(at, last ? 0.5f : 0.35f, 4);
        NullFx.sound(level, at, SoundEvents.PLAYER_ATTACK_STRONG, 0.9f, last ? 0.6f : 0.8f);
        NullFx.sound(level, at, SoundEvents.PLAYER_ATTACK_CRIT, 0.45f, 0.7f);
    }

    // ================================================================== drawing
    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            clear();
            return;
        }
        if (TRAILS.isEmpty() && WAVES.isEmpty() && IgrisSmoke.idle()) return;
        float time = NullFx.real() + event.getPartialTick();
        Vec3 cam = event.getCamera().getPosition();
        PoseStack.Pose ps = event.getPoseStack().last();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        for (List<Place> l : TRAILS.values()) ribbon(l, time, cam, ps.pose(), ps.normal(), buffers, 1f);
        TRAILS.values().removeIf(List::isEmpty);
        WAVES.removeIf(w -> time - w.born > WAVE || w.born - time > 2);
        for (Wave w : WAVES) wave(buffers.getBuffer(RenderType.entityTranslucentEmissive(ARC)), w, time, cam, ps);
        buffers.endBatch(RenderType.entityTranslucentEmissive(TRAIL));
        buffers.endBatch(RenderType.entityTranslucentEmissive(TRAIL_RED));
        buffers.endBatch(RenderType.entityTranslucentEmissive(ARC));
        IgrisSmoke.draw(ps.pose(), cam, time);
    }

    /** The short arc: a crescent bursting forward out of the ground, its outer edge curling up. */
    private static void wave(VertexConsumer vc, Wave w, float time, Vec3 cam, PoseStack.Pose ps) {
        float k = Mth.clamp((time - w.born) / WAVE, 0, 1), grow = 1 - (1 - k) * (1 - k) * (1 - k), al = k < 0.4f ? 1 : 1 - (k - 0.4f) / 0.6f;
        double r = 1.0 + 1.9 * grow, wide = 0.95 * (1 - 0.35 * k), high = 0.75 * Math.sin(Math.PI * (0.18 + 0.72 * k)), open = Math.toRadians(62);
        Vec3 rt = new Vec3(-w.f.z, 0, w.f.x);
        int n = 24;
        Vec3[] in = new Vec3[n + 1], out = new Vec3[n + 1];
        for (int i = 0; i <= n; i++) {
            double g = open * (2.0 * i / n - 1), up = Math.cos(g * Math.PI / 2 / open);
            Vec3 d = w.f.scale(Math.cos(g)).add(rt.scale(Math.sin(g)));
            in[i] = w.c.add(d.scale(r - wide)).subtract(cam);
            out[i] = w.c.add(d.scale(r)).add(0, high * up + 0.03, 0).subtract(cam);
        }
        for (int i = 0; i < n; i++) {
            float u0 = i / (float) n, u1 = (i + 1) / (float) n;
            SeiranFx.raw(vc, ps.pose(), ps.normal(), in[i], u0, 1, 1, 1, 1, al);
            SeiranFx.raw(vc, ps.pose(), ps.normal(), out[i], u0, 0, 1, 1, 1, al);
            SeiranFx.raw(vc, ps.pose(), ps.normal(), out[i + 1], u1, 0, 1, 1, 1, al);
            SeiranFx.raw(vc, ps.pose(), ps.normal(), in[i + 1], u1, 1, 1, 1, 1, al);
        }
    }

    public static void clear() {
        TRAILS.clear();
        FIRST.clear();
        WAVES.clear();
        IgrisSmoke.clear();
    }

    /** For the test run's log. */
    public static String debug() {
        return "trails=" + TRAILS.values().stream().mapToInt(List::size).sum() + " first=" + FIRST.size() + " arcs=" + WAVES.size() + " smoke=" + IgrisSmoke.count();
    }
}
