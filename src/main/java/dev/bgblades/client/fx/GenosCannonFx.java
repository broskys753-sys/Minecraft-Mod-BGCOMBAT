package dev.bgblades.client.fx;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.bgblades.BGBlades;
import dev.bgblades.client.animation.AnimationSystem;
import dev.bgblades.combat.CombatAction;
import dev.bgblades.combat.GenosCannonSystem;
import dev.bgblades.registry.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.function.BiFunction;

import static dev.bgblades.combat.GenosCannonSystem.AGAIN;
import static dev.bgblades.combat.GenosCannonSystem.FIRE;
import static dev.bgblades.combat.GenosCannonSystem.FOLD;
import static dev.bgblades.combat.GenosCannonSystem.GATHER;
import static dev.bgblades.combat.GenosCannonSystem.GUN;
import static dev.bgblades.combat.GenosCannonSystem.LEN;
import static dev.bgblades.combat.GenosCannonSystem.OPEN;
import static dev.bgblades.combat.GenosCannonSystem.OUT;
import static dev.bgblades.combat.GenosCannonSystem.REACH;
import static dev.bgblades.combat.GenosCannonSystem.THIN;

/**
 * 0.240: the cannon of Genos' ultimate as it is seen, after the user's video (tick = frame / 1.5): the hand turns into the mouth, six blades spring out one after the other (guns: FighterSkin, GenosHand),
 * a star at the mouth, two rings that close on it, the great blast, the beam with its crown of flames, once more, thinner, gone; the blades dark, folded in. The user's sound is played whole from tick 0
 * (SrFilmSound: nothing else is heard beside him meanwhile). The pieces of fire: GenosFire (kinds 28-31 are its own). The server's part: combat/GenosCannonSystem.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, value = Dist.CLIENT)
public final class GenosCannonFx {
    private static final Vec3 UP = new Vec3(0, 1, 0);
    /** Which blade comes when (the first one upwards); how long the broken ground stays after it. */
    private static final int[] TURN = {0, 3, 2, 4, 1, 5};
    private static final int STAYS = 50, SLABS = 11, CHUNKS = 9, CELLS = 30, BIG_TILL = 91;
    private static final float GREAT = 2.0f;

    private static final class Run {
        final int owner;
        int t;
        boolean over;
        Vec3 dir, dirO, end, endO, ground, scarred;
        BlockHitResult wall;
        BlockState block;
        /** How high the ground is in each cell round him (NaN = none that is lit). */
        double[] floor;
        double fx, fz;
        /** What it strikes: since when, where the last wave of fire began. */
        int struck = -1, waved = -99;
        Vec3 wave;
        /** Where the mouth is, as he was drawn last. */
        Vec3 mouth;
        float scarWide;
        float posed = -99, yaw;
        /** How far down he was looking when it began. */
        float low;

        Run(int owner) {
            this.owner = owner;
        }

        void survey(ClientLevel level, Vec3 feet) {
            floor = new double[CELLS * CELLS];
            fx = Math.floor(feet.x) - CELLS / 2;
            fz = Math.floor(feet.z) - CELLS / 2;
            for (int i = 0; i < floor.length; i++) {
                double x = fx + i % CELLS + 0.5, z = fz + i / CELLS + 0.5;
                floor[i] = Double.NaN;
                if (Math.hypot(x - feet.x, z - feet.z) > CELLS / 2.0) continue;
                double y = GenosBlazeFx.ground(level, new Vec3(x, feet.y + 1.2, z), -1e6).y;
                if (y > feet.y - 3.5) floor[i] = y + 0.03;
            }
        }
    }

    private static final Map<Integer, Run> ALL = new HashMap<>();

    /** A wave of fire on a wall. */
    private record Wave(Vec3 at, Vec3 normal, float born, float life, float size, float seed) {}

    private static final java.util.List<Wave> WAVES = new java.util.ArrayList<>();

    private GenosCannonFx() {}

    // ================================================================== who, when
    static boolean busy(int id) {
        Run c = ALL.get(id);
        return c != null && !c.over;
    }

    /** The view goes over his right shoulder: the left arm stays in the picture (ShoulderCam). */
    public static boolean aiming(Entity e) {
        Run c = ALL.get(e.getId());
        return c != null && !c.over && c.t >= GenosCannonSystem.TURN && c.t < OUT;
    }

    static void clear() {
        ALL.clear();
        BURNT.clear();
        WAVES.clear();
    }

    static boolean idle() {
        return ALL.isEmpty() && BURNT.isEmpty() && WAVES.isEmpty();
    }

    // ================================================================== what the beam leaves on the ground all along its way (drawn on the blocks, none is changed)
    /** One block's top: how far each of its corners is burnt (0..1), when it was in the beam last. */
    private static final class Cell {
        final int x, z;
        final double y;
        final float[] burnt = new float[4];
        float last;

        Cell(int x, double y, int z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }
    }

    private static final Map<Long, Cell> BURNT = new HashMap<>();
    private static final int LASTS = 600, GONE = 80, GLOWS = 70, MOST = 6000;
    private static float clock;

    /** Half as wide as the beam is there. */
    private static double half(double d, float pow, float k) {
        return (0.42 * k + 1.2 * (1 - Math.exp(-d / 3.0)) + 0.036 * d) * Math.min(3, 0.08 + 0.92 * pow);
    }

    /** As wide as the beam itself; less where it goes high over the ground, nothing where it does not come near it. */
    private static void scorch(ClientLevel level, Vec3 p, Vec3 end, float pow) {
        Vec3 f = end.subtract(p);
        double far = f.length(), flat = Math.sqrt(f.x * f.x + f.z * f.z);
        if (flat < 0.5 || BURNT.size() > MOST) return;
        f = f.scale(1 / far);
        double fx = f.x * far / flat, fz = f.z * far / flat, most = half(far, pow, 1) + 1;
        int x0 = Mth.floor(Math.min(p.x, end.x) - most), x1 = Mth.floor(Math.max(p.x, end.x) + most), z0 = Mth.floor(Math.min(p.z, end.z) - most), z1 = Mth.floor(Math.max(p.z, end.z) + most);
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) {
            double ax = x + 0.5 - p.x, az = z + 0.5 - p.z, along = ax * fx + az * fz, off = Math.abs(ax * fz - az * fx), d = along * far / flat;
            if (along < -0.8 || along > flat + 0.8 || off > half(Math.max(0, d), pow, 1) + 0.8) continue;
            double h = half(Mth.clamp(d, 0, far), pow, 1), high = p.y + f.y * Mth.clamp(d, 0, far);
            BlockPos at = new BlockPos(x, Mth.floor(high), z);
            Cell c = BURNT.get(at.asLong());
            if (c == null) {
                Vec3 g = GenosBlazeFx.ground(level, new Vec3(x + 0.5, high - 0.4, z + 0.5), -1e6);
                if (g.y < high - h - 1.3) continue;
                BURNT.put(at.asLong(), c = new Cell(x, g.y, z));
            }
            float deep = (float) Mth.clamp((h + 1.3 - (high - c.y)) / 1.1, 0, 1);
            for (int i = 0; i < 4; i++) {
                double cx = x + (i == 1 || i == 2 ? 1 : 0) - p.x, cz = z + (i > 1 ? 1 : 0) - p.z, a = cx * fx + cz * fz, o = Math.abs(cx * fz - cz * fx), w = half(Mth.clamp(a * far / flat, 0, far), pow, 1);
                float b = deep * (float) (Mth.clamp((w * 1.08 - o) / (0.45 * w), 0, 1) * Mth.clamp((a + 0.6) / 1.2, 0, 1) * Mth.clamp((flat + 0.6 - a) / 1.5, 0, 1));
                if (b > c.burnt[i]) c.burnt[i] = Math.min(b, c.burnt[i] + 0.34f);
                if (b > 0.2f) c.last = clock;
            }
        }
    }

    /** 0.242: the top of one block burnt by something else (GenosFurnaceFx), its four corners; hot again. */
    static void char_(int x, double y, int z, float[] burnt) {
        if (BURNT.size() > MOST) return;
        Cell c = BURNT.computeIfAbsent(new BlockPos(x, Mth.floor(y + 0.4), z).asLong(), k -> new Cell(x, y, z));
        for (int i = 0; i < 4; i++) c.burnt[i] = Math.max(c.burnt[i], burnt[i]);
        c.last = clock;
    }

    /** Before the fire itself (it lies under it): the burnt ground, the light on it. */
    static void ground(float partial) {
        for (Cell c : BURNT.values()) {
            float age = clock + partial - c.last, s = Mth.clamp((LASTS - age) / GONE, 0, 1), hot = Mth.clamp(1 - age / GLOWS, 0, 1);
            if (s <= 0 || c.burnt[0] + c.burnt[1] + c.burnt[2] + c.burnt[3] <= 0) continue;
            GenosFire.burnt(new Vec3(c.x, c.y + 0.022, c.z), Math.floorMod(c.x, 64), Math.floorMod(c.z, 64), hot, c.burnt, s);
        }
        Minecraft mc = Minecraft.getInstance();
        for (Run c : ALL.values()) {
            if (c.over || c.end == null || c.floor == null || !(mc.level.getEntity(c.owner) instanceof LivingEntity a)) continue;
            float t = c.t - 1 + partial, seed = (c.owner * 0.37f) % 1f, pow = power(t);
            Vec3 floor = a.getPosition(partial), f = c.endO.lerp(c.end, partial).subtract(a.getEyePosition(partial)).normalize();
            float light = curve(t, OPEN, 0, OPEN + 3, 0.35f, FIRE, 0.30f, FIRE + 1, 1, FIRE + 12, 0.80f, AGAIN, 0.72f, AGAIN + 1, 1, AGAIN + 8, 0.72f, BIG_TILL, 0.70f, OUT, 0);
            if (light <= 0.01f) continue;
            floor(c, floor, (t < FIRE ? 7 : 20) * (own(a) ? 0.8f : 1), GenosFire.GLOW, seed, 0, light);
            if (t > FIRE) floor(c, floor.add(f.multiply(1, 0, 1).scale(2.2)), 10.5f + 6.5f * Math.min(2.4f, pow), GenosFire.STAR, seed, 0.7f, Math.min(1, light * 1.15f) * Math.min(1, pow * 1.3f));
        }
    }

    static void start(ClientLevel level, int owner) {
        if (!(level.getEntity(owner) instanceof LivingEntity a)) return;
        Run c = new Run(owner);
        c.dir = c.dirO = GenosCannonSystem.look(a);
        c.low = Math.max(0, a.getXRot());
        ALL.put(owner, c);
        SrFilmSound.start(ModSounds.GENOS_CANNON.get(), owner, -1);
    }

    static void end(ClientLevel level, int owner) {
        Run c = ALL.get(owner);
        if (c == null || c.over) return;
        c.over = true;
        if (c.t >= LEN - 5) return; // (the last of the sound is heard)
        SrFilmSound.end(owner);
        if (!(level.getEntity(owner) instanceof LivingEntity a)) return;
        Vec3 p = mouth(c, a, 1);
        for (int i = 0; i < 6; i++) GenosFx.smoke(level.random, p, UP.scale(0.04), 0.4f, i * 0.5f, 18, 0.5f);
        if (AnimationSystem.current(a) == CombatAction.GENOS_U3) AnimationSystem.stopAction(a);
    }

    /** Every frame: his body is turned where he looks. */
    static void face(ClientLevel level) {
        for (Run c : ALL.values()) if (!c.over && level.getEntity(c.owner) instanceof LivingEntity a) {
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

    private static float bump(float t, float a, float b, float c, float d) {
        return Mth.clamp(Math.min((t - a) / (b - a), (d - t) / (d - c)), 0, 1);
    }

    /** Between the points {t, value, t, value ...}. */
    private static float curve(float t, float... k) {
        if (t <= k[0]) return k[1];
        for (int i = 2; i < k.length; i += 2) if (t <= k[i]) return Mth.lerp((t - k[i - 2]) / (k[i] - k[i - 2]), k[i - 1], k[i + 1]);
        return k[k.length - 1];
    }

    // ================================================================== what his left arm shows (FighterSkin, GenosHand)
    /** {how far the mouth is out of the wrist, the six blades (0 folded in, 1 open; a little over it as they spring), how it glows}; null = an arm like the other. */
    public static float[] guns(LivingEntity e, float partial) {
        Run c = ALL.isEmpty() ? null : ALL.get(e.getId());
        if (c == null || c.over) return null;
        float t = c.t - 1 + partial;
        if (t < GUN || t > LEN - 5) return null;
        float[] out = new float[8];
        out[0] = soft((t - GUN) / 2.5f) * (1 - soft((t - LEN + 11) / 5));
        for (int i = 0; i < 6; i++) {
            float u = (t - OPEN - 0.55f * TURN[i]) / 1.9f, fold = soft((t - FOLD - 0.7f * (5 - TURN[i])) / 7);
            float up = u <= 0 ? 0 : u < 1 ? 1.13f * soft(u) : 1 + 0.13f * (float) (Math.exp(-(u - 1) * 1.1) * Math.cos((u - 1) * 4.2));
            // (they tremble in the blast)
            if (t > FIRE && t < THIN + 6) up += (0.05f * power(t) * Mth.sin(t * 2.9f + i * 2) + 0.05f * power(t)) * (1 - soft((t - THIN) / 6));
            out[1 + i] = up * (1 - fold);
        }
        out[7] = curve(t, GUN, 0, OPEN, 0.75f, OPEN + 2, 1, THIN, 1, 90, 0.8f, 96, 0.12f, 104, 0);
        return out;
    }

    /** The light of it on himself. */
    public static float lit(LivingEntity e, float partial) {
        Run c = ALL.isEmpty() ? null : ALL.get(e.getId());
        if (c == null || c.over) return 0;
        float t = c.t - 1 + partial;
        return curve(t, OPEN, 0, OPEN + 3, 0.7f, FIRE, 0.9f, FIRE + 1, 1, THIN, 1, OUT, 0);
    }

    /** How far the fire of his ultimate draws back from that arm. */
    static float calm(LivingEntity e, float partial) {
        Run c = ALL.isEmpty() ? null : ALL.get(e.getId());
        return c == null || c.over ? 0 : bump(c.t - 1 + partial, GenosCannonSystem.TURN, GUN + 1, LEN - 10, LEN - 2);
    }

    /** How large the beam is: the same from the first tick on, twice as large from the second surge to its end (the user's wish); then it is gone quickly. */
    private static float power(float t) {
        return curve(t, FIRE, 0, FIRE + 0.8f, 1, AGAIN, 1, AGAIN + 1.5f, GREAT, BIG_TILL, GREAT, BIG_TILL + 5, 0.55f, BIG_TILL + 8, 0.12f, OUT, 0);
    }

    /** As he is drawn in this frame (GenosFx.posed). */
    static void posed(LivingEntity e, BiFunction<Integer, Vec3, Vec3> to) {
        Run c = ALL.isEmpty() ? null : ALL.get(e.getId());
        if (c == null || c.over) return;
        Vec3 p = to.apply(5, new Vec3(-5.8 / 16, 10.1 / 16, 0));
        if (p == null) return;
        c.mouth = p;
        c.posed = c.t;
    }

    private static boolean own(LivingEntity a) {
        Minecraft mc = Minecraft.getInstance();
        return a == mc.player && mc.getCameraEntity() == a && mc.options.getCameraType().isFirstPerson();
    }

    private static Vec3 mouth(Run c, LivingEntity a, float partial) {
        Vec3 look = Vec3.directionFromRotation(Math.min(0, a.getViewXRot(partial)), a.getViewYRot(partial));
        if (own(a)) return GenosFx.fist(a, 1, a.getEyePosition(partial).add(look)).add(look.scale(0.12));
        if (c.mouth != null && c.t - c.posed < 2.5f) return c.mouth;
        return a.getEyePosition(partial).add(look.scale(0.95)).add(0, -0.3, 0);
    }

    /** Which way it goes from the hand; when what it strikes is near (a wall right before him) the hand may be beyond it: then simply the way he looks. */
    private static Vec3 way(Run c, Vec3 p, Vec3 end) {
        Vec3 to = end.subtract(p);
        double far = to.dot(c.dir), k = Mth.clamp((far - 0.6) / 2.4, 0, 1);
        return far < 0.1 ? c.dir : c.dir.lerp(to.normalize(), k * k * (3 - 2 * k)).normalize();
    }

    /** How long it is from the hand: never nothing at all. */
    private static double length(Run c, Vec3 p, Vec3 end) {
        return Math.max(0.7, Math.min(end.distanceTo(p), Math.max(0, end.subtract(p).dot(c.dir)) * 1.2));
    }

    /** 0.241 (the user): while it lasts his view does not go below the horizon: raised to it softly before he fires, if he was looking down. */
    @SubscribeEvent
    public static void onRenderTick(TickEvent.RenderTickEvent event) {
        if (event.phase != TickEvent.Phase.START || ALL.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.isPaused()) return;
        Run c = ALL.get(mc.player.getId());
        if (c == null || c.over || c.t >= OUT) return;
        float u = Mth.clamp((c.t + event.renderTickTime) / (GATHER - 2), 0, 1), low = c.low * (1 - u * u * (3 - 2 * u));
        if (mc.player.getXRot() > low) mc.player.setXRot(low);
        if (mc.player.xRotO > low) mc.player.xRotO = low;
    }

    // ================================================================== tick
    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || mc.isPaused() || idle()) return;
        if (mc.level == null) {
            clear();
            return;
        }
        clock++;
        WAVES.removeIf(w -> clock - w.born > w.life);
        if ((int) clock % 10 == 0) BURNT.values().removeIf(b -> clock - b.last > LASTS || mc.level.getBlockState(BlockPos.containing(b.x + 0.5, b.y - 0.05, b.z + 0.5)).getCollisionShape(mc.level, BlockPos.containing(b.x + 0.5, b.y - 0.05, b.z + 0.5)).isEmpty());
        for (Iterator<Run> it = ALL.values().iterator(); it.hasNext(); ) {
            Run c = it.next();
            c.t++;
            LivingEntity a = mc.level.getEntity(c.owner) instanceof LivingEntity l && l.isAlive() ? l : null;
            if (a == null && !c.over) {
                c.over = true;
                SrFilmSound.end(c.owner);
            }
            if (c.t > LEN + 10) c.over = true; // (the server's word has been lost)
            if (c.t > LEN + STAYS || c.over && c.ground == null) {
                it.remove();
                continue;
            }
            if (!c.over) {
                SrFilmSound.mute = true;
                try {
                    tick(mc, mc.level, c, a, c.t);
                } finally {
                    SrFilmSound.mute = false;
                }
            }
        }
    }

    private static void tick(Minecraft mc, ClientLevel level, Run c, LivingEntity a, int t) {
        if (a == mc.player) a.setDeltaMovement(0, Math.min(0, a.getDeltaMovement().y), 0);
        GenosFx.keep(a);
        c.dirO = c.dir;
        c.dir = GenosCannonSystem.follow(c.dir, GenosCannonSystem.look(a));
        Vec3 eye = a.getEyePosition();
        c.wall = GenosCannonSystem.reach(level, a, eye, c.dir);
        c.endO = c.end;
        c.end = GenosCannonSystem.held(eye, c.wall.getLocation(), p -> GojoVoidFx.kept(eye, p, 0.3));
        if (c.endO == null || c.endO.distanceTo(c.end) > 12) c.endO = c.end;
        RandomSource r = level.random;
        float k = GojoFx.near(a), pow = power(t);
        Vec3 p = mouth(c, a, 1), f = way(c, p, c.end), side = f.cross(UP).lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : f.cross(UP).normalize(), over = side.cross(f), feet = a.position();
        boolean near = mc.player != null && mc.player.distanceTo(a) < 14;
        if (t == GUN + 1) for (int i = 0; i < 5; i++) GenosFx.steam(r, p.subtract(f.scale(0.25)), GojoFx.sph(r, 0.06), 0.3f * k, i * 0.3f, 14, 0.5f);
        if (t >= OPEN && t < GATHER) GenosFx.sparks(r, p.subtract(f.scale(0.2)), GojoFx.sph(r, 1), 3, 0.14, 0.8, 0.08f * k); // (each blade)
        // small lights run into it
        if (t >= GATHER - 2 && t < FIRE - 1) for (int i = 0; i < 5; i++) {
            Vec3 o = GojoFx.sph(r, 1).normalize().scale((1.0 + 0.9 * r.nextFloat()) * k);
            GenosFx.bit(GenosFire.SPARK, p.add(o), 0.16f * k, 0.08f * k, r.nextFloat(), 4, 0.95f).wide(0.05f * k).vel(o.scale(-1 / 4.5), 0, 0);
        }
        if (t == OPEN) c.survey(level, feet);
        if (t == FIRE) {
            c.ground = GenosBlazeFx.ground(level, feet, feet.y);
            c.block = level.getBlockState(BlockPos.containing(c.ground.add(0, -0.2, 0)));
            c.yaw = a.getYRot();
        }
        if (t == FIRE || t == AGAIN) surge(level, r, a, p, f, side, over, feet, k, t == FIRE);
        if (t > FIRE && t < OUT - 4) scorch(level, a.getEyePosition().add(f.scale(0.95)).add(0, -0.3, 0), c.end, pow);
        if (t > FIRE && t < OUT) {
            burn(level, c, r, a, p, f, side, over, feet, k, pow, t);
            if (near) EffectsManager.rumble((a == mc.player ? 0.42f : 0.42f * Math.max(0, 1 - mc.player.distanceTo(a) / 14)) * Math.min(1.8f, pow));
        }
        // what is left along its way
        if (t >= THIN + 8 && t < OUT + 7) for (int i = 0; i < 16; i++) {
            double d = r.nextDouble() * r.nextDouble() * Math.min(40, c.end.distanceTo(p));
            GenosFx.bit(GenosFire.SPARK, p.add(f.scale(d)).add(GojoFx.sph(r, 0.5 + 0.02 * d)), 0.11f, 0.05f, r.nextFloat(), 12 + r.nextInt(14), 0.95f).wide(0.05f).vel(GojoFx.sph(r, 0.05).add(0, 0.02, 0), 0.05f, 0.003f);
        }
        if (t > OUT - 6 && t < LEN) for (int i = 0; i < 2; i++) GenosFx.smoke(r, p.add(GojoFx.sph(r, 0.2)), UP.scale(0.05), 0.4f * k, r.nextFloat(), 22, 0.5f);
        if (t == FOLD + 3) for (int i = 0; i < 6; i++) GenosFx.steam(r, p.subtract(f.scale(0.3)), GojoFx.sph(r, 0.12), 0.35f * k, i * 0.4f, 16, 0.6f);
    }

    /** All of it at once: the great cone of fire, the tongues thrown up and back, the air driven off, the ground whipped. */
    private static void surge(ClientLevel level, RandomSource r, LivingEntity a, Vec3 p, Vec3 f, Vec3 side, Vec3 over, Vec3 feet, float k, boolean first) {
        boolean own = own(a);
        float great = first ? 0.8f : 1.2f;
        // ahead: wide tongues, the hot ones inside
        for (int i = 0; i < 20; i++) {
            double g = (i + r.nextDouble()) * Math.PI / 10, wide = 0.12 + 0.34 * r.nextDouble();
            Vec3 way = f.add(side.scale(Math.cos(g) * wide)).add(over.scale(Math.sin(g) * wide));
            float len = (12 + 12 * r.nextFloat()) * great;
            GenosFx.bit(GenosFire.TONGUE, p.add(f.scale(own ? 0.8 : 0.1)), len * 0.5f, len, r.nextFloat() * 1.5f, 6 + r.nextInt(6), 1).dir(way).wide(0.26f + 0.14f * r.nextFloat());
        }
        for (int i = 0; i < 11; i++) {
            double d = 1.2 + i * 1.5;
            GenosFx.bit(GenosFire.BLOOM, p.add(f.scale(d + (own ? 1.5 : 0))).add(GojoFx.sph(r, 0.25 * i)), (2.2f + 0.4f * i) * great, (5.5f + 0.8f * i) * great, 0.12f * i, 9 + r.nextInt(5), 1).vel(f.scale(0.25), 0.1f, 0);
        }
        // up and back round him: long, red at their points
        for (int i = 0; i < 18; i++) {
            double g = Math.PI * (i + 0.7 * r.nextDouble()) / 18 * 1.3 - 0.45;
            Vec3 way = side.scale(Math.cos(g)).add(over.scale(Math.sin(g))).add(f.scale(-0.75 + 1.1 * r.nextDouble()));
            float len = (own ? 2.4f : 7) + (own ? 4.5f : 8 * great) * r.nextFloat();
            GenosFx.bit(GenosFire.TONGUE, p.add(f.scale(own ? 0.9 : 0)), len * 0.45f, len, 0.5f + 2 * r.nextFloat(), 8 + r.nextInt(8), 0.95f).dir(way).wide(0.18f + 0.16f * r.nextFloat());
        }
        // (the fire swallows him for a moment)
        if (!own) for (int i = 0; i < 7; i++) GenosFx.bit(GenosFire.BLOOM, p.add(GojoFx.sph(r, 1.2)).add(0, 0.5, 0), 2.6f, 5.0f + 2.5f * r.nextFloat(), r.nextFloat(), 6 + r.nextInt(3), 1).vel(GojoFx.sph(r, 0.1).add(0, 0.08, 0), 0.1f, 0);
        for (int i = 0; i < 2; i++) GenosFx.bit(GenosFire.GLOW, p.add(f.scale(1.2)), (34 - 14 * i) * k, (20 - 8 * i) * k, 0, 10 - 2 * i, 1);
        GenosFx.bit(GenosFire.STAR, p.add(f.scale(0.1)), 11 * k, 6 * k, 0, 6, 1);
        // the ring of air behind him, whitish pink
        GenosFx.bit(GenosFire.HOOP, p.subtract(f.scale(0.2)), 0.8f * k, 5.5f, 0, 8, 0.9f).dir(f);
        for (int i = 0; i < 3; i++) GenosFx.bit(GenosFire.HALO, p.add(f.scale(1.0 + 1.8 * i)), 1.5f, 11 - 2 * i, i * 0.8f, 10, 0.95f).dir(f);
        if (!own) for (int i = 0; i < 12; i++) {
            double g = i * Math.PI / 6;
            Vec3 o = side.scale(Math.cos(g)).add(over.scale(Math.sin(g)));
            GenosFx.steam(r, p.subtract(f.scale(0.4)).add(o.scale(0.6)), o.scale(0.24).subtract(f.scale(0.12)), 1.2f, r.nextFloat(), 13, 0.55f);
        }
        GenosFx.sparks(r, p, f.scale(0.4).add(0, 0.7, 0), 50, 0.55, 0.9, 0.26f);
        for (int i = 0; i < 8; i++) GenosFx.bit(GenosFire.BOLT, p, 1.6f * k, 2.8f + 2.5f * r.nextFloat(), r.nextFloat() * 3, 6 + r.nextInt(5), 1).dir(GojoFx.sph(r, 1).add(0, 0.3, 0)).wide(1.0f);
        GenosFx.dust(level, r, feet, f.scale(-2.5), first ? 26 : 16);
        for (int i = 0; i < 10; i++) GenosFx.smoke(r, feet.add(GojoFx.sph(r, 1.2)).add(0, 0.5, 0), f.scale(-0.14).add(GojoFx.sph(r, 0.08)).add(0, 0.05, 0), 1.3f, 5 + r.nextFloat() * 6, 34, 0.45f);
        Distortion.add(p.add(f.scale(0.8)), f, 0.8f, 8.0f, GojoFx.real(), 12, 1f);
        EffectsManager.shakeOnly(p, first ? 1.4f : 1.8f, 14);
        if (first) GenosShotFx.scar(level, GenosBlazeFx.ground(level, feet, feet.y), UP, 3.0, 2);
    }

    /** The beam as long as it lasts: the crown round the mouth, sparks, arcs, rings that run out, smoke behind him, where it strikes. */
    private static void burn(ClientLevel level, Run c, RandomSource r, LivingEntity a, Vec3 p, Vec3 f, Vec3 side, Vec3 over, Vec3 feet, float k, float pow, int t) {
        boolean own = own(a);
        float busy = Math.min(1.3f, pow);
        Vec3 from = p.add(f.scale(own ? 0.5 : 0));
        for (int i = 0; i < (own ? 2 : 5); i++) if (r.nextFloat() < busy) {
            double g = r.nextDouble() * Math.PI * 2;
            Vec3 way = side.scale(Math.cos(g)).add(over.scale(Math.sin(g))).add(f.scale(own ? 0.9 : -0.65 + 1.0 * r.nextDouble()));
            float len = (1.3f + 2.7f * r.nextFloat() * r.nextFloat() + 0.7f * pow) * (own ? 0.7f : 1);
            GenosFx.bit(GenosFire.AMBER, from, len * 0.7f, len, r.nextFloat(), 3 + r.nextInt(3), 1).dir(way).wide(0.45f);
        }
        // along it: discharges that leap off its wall (a laser: no tongues of fire on it, the user)
        double far = c.end.distanceTo(p);
        for (int i = 0; i < 4; i++) if (r.nextFloat() < busy) {
            double g = r.nextDouble() * Math.PI * 2, d = (own ? 2.5 : 0.8) + r.nextDouble() * Math.min(20, Math.max(0, far - 3));
            Vec3 o = side.scale(Math.cos(g)).add(over.scale(Math.sin(g)));
            GenosFx.bit(GenosFire.AMBER, p.add(f.scale(d)).add(o.scale(half(d, pow, k))), 2.2f, 2.6f + 2.4f * r.nextFloat(), r.nextFloat(), 3 + r.nextInt(3), 1).dir(f.add(o.scale(0.25 + 0.4 * r.nextFloat()))).wide(0.6f);
        }
        GenosFx.sparks(r, from, f.scale(0.5).add(over.scale(0.8)), Math.round(5 * busy), 0.42, 0.9, 0.20f * (own ? 0.6f : 1));
        // (some fly far, on wide bends)
        if (t < THIN) for (int i = 0; i < 2; i++) GenosFx.bit(GenosFire.SPARK, from, 0.35f, 0.18f, r.nextFloat(), 16 + r.nextInt(10), 1).wide(0.07f).vel(over.scale(0.30 + 0.3 * r.nextDouble()).add(side.scale(r.nextDouble() - 0.5)).add(f.scale(0.7 * r.nextDouble() - 0.1)), 0.05f, 0.032f);
        if (t % 2 == 0 && t < THIN + 4) {
            Vec3 g = GojoFx.sph(r, 1).multiply(1, 0.3, 1);
            GenosFx.bit(GenosFire.BOLT, t % 4 == 0 ? from : c.ground.add(g.x * 2, 0.15, g.z * 2), 1.2f, 1.9f + 1.4f * r.nextFloat(), 0, 5, 1).dir(g.add(0, 0.25, 0)).wide(0.7f);
        }
        if (t < THIN && t % 9 == 5) GenosFx.bit(GenosFire.HALO, p.add(f.scale(0.6)), 1.2f, 7.5f, 0, 13, 0.55f).dir(f);
        if (t == 40) { // (the large ones of the video: frame 60)
            GenosFx.bit(GenosFire.HALO, feet.add(0, 0.6, 0), 3, 19, 0, 13, 0.85f).dir(f);
            for (int i = -1; i < 2; i += 2) GenosFx.bit(GenosFire.HALO, feet.add(0, 0.6, 0), 2, 13, 2, 13, 0.6f).dir(f.add(side.scale(i * 0.9)));
        }
        if (t % 6 == 0 && t < THIN) Distortion.add(p.add(f.scale(0.5)), f, 0.5f, 3.2f, GojoFx.real(), 10, 0.45f);
        if (!own && r.nextFloat() < 0.8f) GenosFx.smoke(r, feet.subtract(f.scale(0.9)).add(GojoFx.sph(r, 0.9)).add(0, 0.5, 0), f.scale(-0.12).add(0, 0.03, 0), 1.0f, 0, 30, 0.34f);
        if (t % 5 == 0 && t < THIN) GenosFx.dust(level, r, feet, f.scale(-1.6), 4);
        // where it strikes (the user's second video)
        boolean struck = c.end.distanceTo(a.getEyePosition()) < REACH - 0.5;
        if (!struck || t < FIRE + 2) {
            c.struck = -1;
            return;
        }
        if (c.struck < 0) c.struck = t;
        Vec3 n = c.wall.getType() == HitResult.Type.MISS ? f.scale(-1) : Vec3.atLowerCornerOf(c.wall.getDirection().getNormal()), e = c.end.add(n.scale(0.2));
        float wide = (float) half(far, pow, 1);
        boolean again = t == AGAIN + 2;
        if (again || t < THIN && t - c.waved > 7 && (c.wave == null || c.struck == t || c.wave.distanceTo(c.end) > 1.5 + wide)) {
            flood(r, e, n, wide * (t < AGAIN ? 1.25f : 1), t >= AGAIN);
            c.wave = c.end;
            c.waved = t;
        }
        Vec3 x = across(n), y = n.cross(x);
        // flames running out from it over the wall
        for (int i = 0; i < 4; i++) if (r.nextFloat() < busy) {
            double g = r.nextDouble() * Math.PI * 2;
            Vec3 o = x.scale(Math.cos(g)).add(y.scale(Math.sin(g)));
            float len = wide * (1.5f + 1.3f * r.nextFloat());
            GenosFx.bit(GenosFire.TONGUE, e.add(o.scale(wide * 0.3)), len * 0.5f, len, r.nextFloat(), 5 + r.nextInt(5), 1).dir(o.add(n.scale(0.12 + 0.35 * r.nextFloat()))).wide(0.20f + 0.1f * r.nextFloat());
        }
        if (t % 2 == 0) GenosFx.bit(GenosFire.BLOOM, e.add(GojoFx.sph(r, wide * 0.6)), wide * 0.7f, wide * (1.3f + 0.6f * r.nextFloat()), 0, 10 + r.nextInt(6), 0.9f).vel(n.scale(0.05).add(0, 0.10, 0), 0, 0);
        GenosFx.sparks(r, e, n.scale(0.9).add(0, 0.4, 0), 6, 0.5, 0.9, 0.22f);
        if (t % 5 == 0) GenosFx.bit(GenosFire.HALO, e.add(n.scale(0.3)), wide * 1.4f, wide * 4.6f, 0, 9, 0.8f).dir(n);
        if (t % 4 == 0) GenosFx.bit(GenosFire.BOLT, e.add(n.scale(0.2)), wide, wide * (1.3f + r.nextFloat()), 0, 5, 1).dir(x.scale(r.nextDouble() - 0.5).add(y.scale(r.nextDouble() - 0.5)).add(n.scale(0.15))).wide(0.8f);
        if (t % 3 == 0) GenosFx.smoke(r, e.add(GojoFx.sph(r, wide)).add(0, wide * 0.6, 0), n.scale(0.05).add(0, 0.09, 0), 1.6f, 4, 38, 0.5f);
        boolean bigger = t >= AGAIN + 3 && c.scarred != null && c.scarWide < wide;
        if (c.wall.getType() != HitResult.Type.MISS && t % 4 == 0 && (c.scarred == null || bigger || c.scarred.distanceTo(c.end) > 0.5 * wide + 0.4)) {
            c.scarWide = Math.min(6.5f, wide * 1.6f);
            GenosShotFx.scar(level, c.end, n, c.scarWide, 0);
            c.scarred = c.end;
        }
    }

    private static Vec3 across(Vec3 n) {
        return (Math.abs(n.y) > 0.9 ? new Vec3(1, 0, 0) : n.cross(UP)).normalize();
    }

    /** It breaks on the wall: a ball of fire that opens into a ring running out over it, yellow, orange, dark red; the second time far larger, with rays. */
    private static void flood(RandomSource r, Vec3 e, Vec3 n, float wide, boolean great) {
        Vec3 x = across(n), y = n.cross(x);
        float size = wide * (great ? 7.0f : 6.4f);
        WAVES.add(new Wave(e, n, clock, great ? 26 : 22, size, r.nextFloat()));
        WAVES.add(new Wave(e.add(n.scale(0.25)), n, clock + 4, great ? 20 : 17, size * 0.62f, r.nextFloat()));
        for (int i = 0; i < 12; i++) {
            double g = (i + r.nextDouble()) * Math.PI / 6;
            Vec3 o = x.scale(Math.cos(g)).add(y.scale(Math.sin(g)));
            GenosFx.bit(GenosFire.BLOOM, e.add(o.scale(wide * 0.5)), wide * 0.9f, wide * (1.7f + 0.7f * r.nextFloat()), r.nextFloat() * 2, 13 + r.nextInt(8), 1).vel(o.scale(wide * 0.13).add(n.scale(0.10)).add(0, 0.05, 0), 0.12f, 0);
        }
        for (int i = 0; i < (great ? 16 : 9); i++) {
            double g = r.nextDouble() * Math.PI * 2;
            Vec3 o = x.scale(Math.cos(g)).add(y.scale(Math.sin(g)));
            float len = wide * (2.6f + 2.4f * r.nextFloat());
            GenosFx.bit(GenosFire.TONGUE, e, len * 0.4f, len, r.nextFloat() * 2, 7 + r.nextInt(7), 1).dir(o.add(n.scale(0.15 + 0.5 * r.nextFloat()))).wide(0.16f + 0.12f * r.nextFloat());
        }
        for (int i = 0; i < 2; i++) GenosFx.bit(GenosFire.HALO, e.add(n.scale(0.4)), wide, wide * (6.0f + 2.5f * i), i * 1.5f, 12, 1).dir(n);
        GenosFx.bit(GenosFire.GLOW, e.add(n.scale(0.6)), wide * 9, wide * 5, 0, 11, 1);
        GenosFx.bit(GenosFire.STAR, e.add(n.scale(0.5)), wide * 4.5f, wide * 2, 0, 6, 1);
        GenosFx.sparks(r, e, n.scale(1.1).add(0, 0.6, 0), great ? 60 : 36, 0.75, 1.0, 0.28f);
        Distortion.add(e.add(n.scale(0.5)), n, 0.9f, wide * 5, GojoFx.real(), 13, 1f);
        EffectsManager.shakeOnly(e, great ? 1.6f : 1.1f, 12);
    }

    // ================================================================== drawing (inside GenosFire's batch: GenosFx.onRender)
    static void draw(float time, float partial, Vec3 cam) {
        for (Wave w : WAVES) {
            float k = (clock + partial - w.born) / w.life;
            if (k >= 0 && k < 1) flat(GenosFire.WAVE, w.at.add(w.normal.scale(0.12 + 0.5 * k)), w.normal, w.size, w.seed, k, 1);
        }
        if (ALL.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        for (Run c : ALL.values()) {
            if (c.over || c.end == null || !(mc.level.getEntity(c.owner) instanceof LivingEntity a)) continue;
            float t = c.t - 1 + partial, k = GojoFx.near(a), seed = (c.owner * 0.37f) % 1f;
            Vec3 p = mouth(c, a, partial), end = c.endO.lerp(c.end, partial), f = way(c, p, end);
            float pow = power(t);
            if (t >= OPEN + 3 && t < FIRE) gather(p, t, k, seed);
            if (pow > 0.01f) beam(c, a, p, end, f, t, pow, seed, k);
        }
    }

    /** Light lying on the ground as it is there: a piece on every block. */
    private static void floor(Run c, Vec3 p, float size, int kind, float seed, float k, float strength) {
        double h = size / 2;
        for (int i = 0; i < c.floor.length; i++) {
            double y = c.floor[i], x = c.fx + i % CELLS, z = c.fz + i / CELLS;
            if (Double.isNaN(y) || Math.hypot(x + 0.5 - p.x, z + 0.5 - p.z) > h + 0.8) continue;
            float u0 = (float) ((x - p.x) / size + 0.5), v0 = (float) ((z - p.z) / size + 0.5), s = 1 / size;
            GenosFire.tile(kind, new Vec3[]{new Vec3(x, y, z), new Vec3(x + 1, y, z), new Vec3(x + 1, y, z + 1), new Vec3(x, y, z + 1)}, new float[]{u0, u0 + s, u0 + s, u0}, new float[]{v0, v0, v0 + s, v0 + s}, seed, k, strength);
        }
    }

    /** Frames 24-30: a four-pointed star at the mouth, a ring of light and a wide arc with two stars on it that close on it; a small star, calm. */
    private static void gather(Vec3 p, float t, float k, float seed) {
        float in = curve(t, 15.4f, 3.2f, 16.7f, 2.7f, 17.3f, 2.3f, 18, 1.8f, 18.7f, 0.6f, 19.2f, 0), out = curve(t, 15.4f, 8, 16.7f, 7, 17.3f, 5.8f, 18, 3.7f, 18.7f, 1.4f, 19.2f, 0), seen = bump(t, 15.2f, 16.6f, 18.3f, 19.1f);
        if (in > 0.05f) GenosFire.facing(GenosFire.HALO, p, in * 2.3f * k, 0, seed, 0.10f, seen);
        if (out > 0.05f) {
            GenosFire.facing(GenosFire.HALO, p, out * 2.2f * k, 0, seed, 0.30f, seen * 0.75f);
            Vec3 view = p.subtract(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition()).normalize(), x = view.cross(UP).normalize(), y = x.cross(view);
            for (int s = -1; s < 2; s += 2) GenosFire.facing(GenosFire.STAR, p.add(x.scale(s * out * 0.62 * k)).add(y.scale(out * 0.78 * k)), out * 0.55f * k, 0.8f, seed, 0, seen * 0.9f);
        }
        float star = curve(t, 15, 0, 16.5f, 4.2f, 18, 3.8f, 19, 2.6f, 20, 1.5f, 21, 0.9f);
        GenosFire.facing(GenosFire.STAR, p, star * k, 0, seed, 0, 1);
        GenosFire.facing(GenosFire.GLOW, p, star * 1.1f * k, 0, seed, 0, 0.8f);
    }

    /** A flat piece in the plane across n. */
    private static void flat(int kind, Vec3 p, Vec3 n, float size, float seed, float k, float s) {
        Vec3 x = across(n).scale(size / 2), y = n.cross(across(n)).scale(size / 2);
        GenosFire.tile(kind, new Vec3[]{p.subtract(x).subtract(y), p.add(x).subtract(y), p.add(x).add(y), p.subtract(x).add(y)}, new float[]{0, 1, 1, 0}, new float[]{0, 0, 1, 1}, seed, k, s);
    }

    /** The body of the beam, before everything else that burns (GenosBeamFx). */
    static void solid(PoseStack.Pose pose, Vec3 cam, float partial) {
        Minecraft mc = Minecraft.getInstance();
        for (Run c : ALL.values()) {
            if (c.over || c.end == null || !(mc.level.getEntity(c.owner) instanceof LivingEntity a)) continue;
            float t = c.t - 1 + partial, k = GojoFx.near(a), pow = power(t);
            if (pow <= 0.01f || t <= FIRE) continue;
            Vec3 p = mouth(c, a, partial), end = c.endO.lerp(c.end, partial);
            double whole = length(c, p, end), far = Math.min(whole, (t - FIRE) * 26);
            boolean open = far < whole - 0.1 || end.distanceTo(a.getEyePosition()) > REACH - 0.5;
            GenosBeamFx.draw(pose, cam, p, way(c, p, end), t - FIRE, far, half(far, pow, k) * flicker(t), pow, k, flicker(t), Mth.clamp(pow - 1, 0, 1), Math.min(1, pow * 3), open, (c.owner * 0.37f) % 1f);
        }
    }

    private static float flicker(float t) {
        return 1 + 0.05f * Mth.sin(t * 2.7f) + 0.03f * Mth.sin(t * 6.1f);
    }

    private static void beam(Run c, LivingEntity a, Vec3 p, Vec3 end, Vec3 f, float t, float pow, float seed, float k) {
        Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        double far = Math.min(length(c, p, end), (t - FIRE) * 26);
        boolean open = end.distanceTo(a.getEyePosition()) > REACH - 0.5;
        float flicker = flicker(t), seen = Math.min(1, pow * 3);
        if (pow > 0.3f) winding(p, f, t, far, pow, k, seed, seen, cam);
        // (the light of the mouth stands before the body, which would hide it)
        Vec3 to = cam.subtract(p), out = to.subtract(f.scale(to.dot(f)));
        Vec3 lit = p.add(cam.subtract(p).normalize().scale(0.45 * k)).add(out.normalize().scale(Math.min(0.6 * half(0.6, pow, k), out.length() * 0.4)));
        // (looking along it that light would wash the body out: a flat yellow disc)
        float along = (float) Mth.clamp((Math.abs(f.dot(to.normalize())) - 0.55) / 0.35, 0, 1);
        GenosFire.facing(GenosFire.GLOW, p, (4.6f + 2.4f * pow) * k, 0, seed, 0, Math.min(1, pow) * (1 - 0.88f * along));
        GenosFire.facing(GenosFire.STAR, lit, (2.8f + 2.0f * pow) * k * flicker * (1 - 0.55f * along), 0, seed, 0, Math.min(1, pow * 1.4f) * (1 - 0.35f * along));
        if (!open && far > end.distanceTo(p) - 0.1) {
            Vec3 n = c.wall == null || c.wall.getType() == HitResult.Type.MISS ? f.scale(-1) : Vec3.atLowerCornerOf(c.wall.getDirection().getNormal());
            float wide = (float) half(far, pow, 1), s = Math.min(1, pow * 1.5f);
            flat(GenosFire.WHEEL, end.add(n.scale(0.30)), n, wide * 5.4f * flicker, seed, 0, s);
            flat(GenosFire.WHEEL, end.add(n.scale(0.75)), n, wide * 3.4f, (seed + 0.4f) % 1f, 0, s);
            GenosFire.facing(GenosFire.GLOW, end.add(n.scale(0.4)), wide * 5, 0, seed, 0, s);
            GenosFire.facing(GenosFire.STAR, end.add(n.scale(0.5)), wide * 2.6f * flicker, 0, seed, 0, s);
        }
    }

    /** Three strands of fire wound round it, turning as they run along; rings of light racing away from the mouth. (The body itself hides what is behind it.) */
    private static void winding(Vec3 p, Vec3 f, float t, double far, float pow, float k, float seed, float seen, Vec3 cam) {
        Vec3 x = across(f), y = f.cross(x);
        double till = Math.min(far, 44);
        for (int i = 0; i < 3; i++) {
            Vec3 last = null, before = null;
            float u0 = 0, s0 = 0;
            for (double d = 0.4; d < till; d += 0.35 + 0.022 * d) {
                double g = d * 0.62 / (1 + 0.012 * d) - t * 0.95 + i * Math.PI * 2 / 3, r = half(d, pow, k) * (1.24 + 0.09 * Math.sin(d * 0.7 + i * 2 - t * 0.6));
                Vec3 o = x.scale(Math.cos(g)).add(y.scale(Math.sin(g))), q = p.add(f.scale(d)).add(o.scale(r)), way = f.add(o.cross(f).scale(-r * 0.62)), side = way.cross(q.subtract(cam));
                if (side.lengthSqr() < 1e-8) side = UP;
                side = side.normalize().scale(0.10 + 0.075 * r);
                float s = seen * (float) (Mth.clamp((till - d) / 6, 0, 1) * Mth.clamp((d - 0.4) / 0.8, 0, 1)) * 0.95f, u = (float) d;
                if (last != null) GenosFire.span(GenosFire.STRAND, last, before, u0, s0, q, side, u, s, (seed + i * 0.29f) % 1f, 0);
                last = q;
                before = side;
                u0 = u;
                s0 = s;
            }
        }
        // spikes of plasma on its wall, bent back as they run along it (the user: its edges not quite straight)
        double pace = 0.36, gone = t * 1.15;
        for (int n = (int) Math.ceil((0.8 - gone) / pace); n * pace + gone < till; n++) for (int i = 0; i < 2; i++) {
            double d = n * pace + gone + 0.6 * dice(n, i + 31), g = (i + dice(n, i + 34)) * Math.PI + n * 0.7, r = half(d, pow, k);
            float life = 0.5f + 0.5f * Mth.sin(t * (0.5f + 0.5f * dice(n, i + 37)) + n * 2.4f + i), tall = dice(n, i + 40);
            double len = Math.min(r * (0.40 + 0.60 * tall * tall) * (0.45 + 0.55 * life) * Mth.clamp(d / 3, 0.25, 1), 0.16 * p.add(f.scale(d)).distanceTo(cam));
            Vec3 o = x.scale(Math.cos(g)).add(y.scale(Math.sin(g))), way = o.scale(0.46).subtract(f.scale(0.89)), foot = p.add(f.scale(d)).add(o.scale(r * 0.93)), see = cam.subtract(foot).normalize(), side = way.cross(see);
            if (side.lengthSqr() < 1e-8 || Math.abs(o.dot(see)) > 0.55) continue; // (only where they break its outline)
            side = side.normalize().scale(len * (0.20 + 0.08 * dice(n, i + 43)));
            GenosFire.span(GenosFire.SPIKE, foot, side, 0, seen * (float) Mth.clamp((till - d) / 4, 0, 1), foot.add(way.scale(len * 1.7)), side, 1, seen * (float) Mth.clamp((till - d) / 4, 0, 1), 0, 0);
        }
        double step = 7.5, run = t * 2.1 % step;
        for (double d = run; d < far - 0.5; d += step)
            flat(GenosFire.HALO, p.add(f.scale(d)), f, (float) (half(d, pow, k) * (3.1 + 0.4 * Math.min(1, d / 10))), seed, 0, seen * (float) (Mth.clamp(d / 3, 0, 1) * Mth.clamp((far - d) / 8, 0.35, 1)) * 0.9f);
    }

    // ================================================================== the ground he stands on, broken up
    private static float dice(int i, int n) {
        double x = Math.sin(i * 127.1 + n * 311.7) * 43758.5453;
        return (float) (x - Math.floor(x));
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || ALL.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        PoseStack ps = event.getPoseStack();
        Vec3 cam = event.getCamera().getPosition();
        boolean any = false;
        for (Run c : ALL.values()) {
            float t = c.t - 1 + event.getPartialTick();
            if (c.ground == null || c.block == null || c.block.isAir() || GojoVoidFx.onWater(c.ground)) continue;
            // slabs tilted up all round him; they sink back at the end
            for (int i = 0; i < SLABS; i++) {
                float up = soft((t - FIRE - 2 * dice(i, 1)) / 3) * (1 - soft((t - LEN - STAYS + 16 + 4 * dice(i, 1)) / 11));
                if (up <= 0) continue;
                double g = (i + 0.6 * dice(i, 2)) * Math.PI * 2 / SLABS, d = 1.15 + 1.0 * dice(i, 3);
                float size = 0.38f + 0.34f * dice(i, 4);
                Vec3 p = c.ground.add(Math.cos(g) * d, -0.30 + 0.36 * up, Math.sin(g) * d);
                ps.pushPose();
                ps.translate(p.x - cam.x, p.y - cam.y, p.z - cam.z);
                ps.mulPose(Axis.YP.rotation((float) -g));
                ps.mulPose(Axis.ZP.rotationDegrees((22 + 24 * dice(i, 5)) * up));
                ps.mulPose(Axis.YP.rotationDegrees(40 * dice(i, 6) - 20));
                ps.scale(size * 1.3f, size * 0.42f, size * 1.6f);
                ps.translate(-0.5, -0.5, -0.5);
                mc.getBlockRenderer().renderSingleBlock(c.block, ps, buffers, LevelRenderer.getLightColor(mc.level, BlockPos.containing(p.x, c.ground.y + 0.5, p.z)), OverlayTexture.NO_OVERLAY);
                ps.popPose();
                any = true;
            }
            // pieces thrown up by each of the two, bright in its light
            if (any) buffers.endBatch();
            for (int w = 0; w < 2; w++) {
                float warm = 1 - soft((t - (w == 0 ? FIRE : AGAIN) - 16) / 16);
                RenderSystem.setShaderColor(1 + 2.4f * warm, 1 + 1.5f * warm, 1 + 0.2f * warm, 1);
                for (int i = 0; i < CHUNKS; i++) {
                float age = t - (w == 0 ? FIRE : AGAIN) - 1.5f * dice(i, 11 + w);
                if (age <= 0 || age > 40) continue;
                double g = c.yaw * Mth.DEG_TO_RAD + Math.PI / 2 + (dice(i, 12 + w) - 0.5) * 4.6, fast = 0.10 + 0.20 * dice(i, 13 + w), high = (0.32 + 0.30 * dice(i, 14 + w)) * age - 0.021 * age * age;
                if (high < -0.4) continue;
                float size = 0.16f + 0.42f * dice(i, 15 + w) * dice(i, 16 + w);
                Vec3 p = c.ground.add(Math.cos(g) * (0.8 + fast * age), high, Math.sin(g) * (0.8 + fast * age));
                if (p.distanceToSqr(cam) < 2.2) continue;
                ps.pushPose();
                ps.translate(p.x - cam.x, p.y - cam.y, p.z - cam.z);
                ps.mulPose(Axis.YP.rotationDegrees(i * 47 + age * 11 * (dice(i, 17) - 0.5f)));
                ps.mulPose(Axis.XP.rotationDegrees(i * 31 + age * 17 * (dice(i, 18) - 0.5f)));
                ps.scale(size, size, size);
                ps.translate(-0.5, -0.5, -0.5);
                mc.getBlockRenderer().renderSingleBlock(c.block, ps, buffers, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
                ps.popPose();
                }
                buffers.endBatch();
            }
            RenderSystem.setShaderColor(1, 1, 1, 1);
        }
        if (any) buffers.endBatch();
    }

    /** For the test run's log. */
    public static String debug(LivingEntity e) {
        Run c = ALL.get(e.getId());
        if (c == null) return "none";
        float[] g = guns(e, 0);
        return String.format(java.util.Locale.ROOT, "t=%d over=%b power=%.2f blades=%s far=%.1f", c.t, c.over, power(c.t), g == null ? "-" : String.format(java.util.Locale.ROOT, "%.2f/%.2f/%.2f glow=%.2f", g[0], g[1], g[6], g[7]), c.end == null ? 0 : c.end.distanceTo(e.getEyePosition()));
    }
}
