package dev.bgblades.client.fx;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.bgblades.BGBlades;
import dev.bgblades.client.animation.AnimationSystem;
import dev.bgblades.combat.CombatAction;
import dev.bgblades.combat.GenosFurnaceSystem;
import dev.bgblades.registry.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.function.BiFunction;

import static dev.bgblades.combat.GenosFurnaceSystem.ARMS;
import static dev.bgblades.combat.GenosFurnaceSystem.BLADES;
import static dev.bgblades.combat.GenosFurnaceSystem.BLOCKS;
import static dev.bgblades.combat.GenosFurnaceSystem.ENDS;
import static dev.bgblades.combat.GenosFurnaceSystem.FADE;
import static dev.bgblades.combat.GenosFurnaceSystem.FIRE;
import static dev.bgblades.combat.GenosFurnaceSystem.JOIN;
import static dev.bgblades.combat.GenosFurnaceSystem.LEN;
import static dev.bgblades.combat.GenosFurnaceSystem.LIGHTS;
import static dev.bgblades.combat.GenosFurnaceSystem.NOZZLES;
import static dev.bgblades.combat.GenosFurnaceSystem.OUT;
import static dev.bgblades.combat.GenosFurnaceSystem.QUAKE;
import static dev.bgblades.combat.GenosFurnaceSystem.REACH;
import static dev.bgblades.combat.GenosFurnaceSystem.SURGE;
import static dev.bgblades.combat.GenosFurnaceSystem.WIDE;

/**
 * 0.242: the furnace of Genos' ultimate as it is seen, after the user's video (tick = frame / 1.5): the forearms become one block, blades, nozzles, lights and two great discs unfold (rig: FighterSkin),
 * the ground breaks up round him, the cone of fire (GenosConeFx), molten and burnt ground, the last flames. The film: before him while it unfolds and as the fire comes, then round to his side.
 * The user's sound is played whole from tick 0. The server's part: combat/GenosFurnaceSystem.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, value = Dist.CLIENT)
public final class GenosFurnaceFx {
    private static final Vec3 UP = new Vec3(0, 1, 0);
    private static final int PARTS = 25, STAYS = 60, SLABS = 64, CHUNKS = 34, WAYS = GenosConeFx.WAYS;
    /** Its small discs in the model (pixels): lit nozzles, ends, feet of the lower blades; then the two great ones. */
    private static final double[][] DISCS = {{9.4, 23.9}, {3.3, 24}, {15.6, 19.6}, {9, 16.6}, {3.5, 19.6}};

    private static final class Run {
        final int owner;
        final float seed;
        int t;
        boolean over;
        /** Which way (settled at QUAKE; the server's word: aimed). */
        float yaw;
        Vec3 at, ground;
        BlockState block;
        /** How far the fire gets, each way across it (0..1), how many of them have been asked. */
        final float[] reach = new float[WAYS * WAYS];
        int asked;
        DynamicTexture map;
        /** Where its discs are, as he was drawn last. */
        final Vec3[] discs = new Vec3[DISCS.length * 2];
        float posed = -99;
        int burnt;

        Run(int owner, LivingEntity a) {
            this.owner = owner;
            seed = (owner * 0.37f) % 1f;
            at = a.position();
            yaw = a.getYRot();
            Arrays.fill(reach, 1);
        }

        Vec3 dir() {
            return Vec3.directionFromRotation(0, yaw);
        }

        Vec3 mouth() {
            return GenosFurnaceSystem.mouth(at, dir());
        }

        void close() {
            if (map != null) map.close();
            map = null;
        }
    }

    private static final Map<Integer, Run> ALL = new HashMap<>();

    private GenosFurnaceFx() {}

    // ================================================================== who, when
    static boolean busy(int id) {
        Run c = ALL.get(id);
        return c != null && !c.over;
    }

    static boolean idle() {
        return ALL.isEmpty();
    }

    static void clear() {
        ALL.values().forEach(Run::close);
        ALL.clear();
    }

    static void start(ClientLevel level, int owner) {
        if (!(level.getEntity(owner) instanceof LivingEntity a)) return;
        Run old = ALL.remove(owner);
        if (old != null) old.close();
        Run c = new Run(owner, a);
        ALL.put(owner, c);
        if (GenosConeFx.ready()) c.map = GenosConeFx.map(); // (read now, not when the fire breaks out)
        SrFilmSound.start(ModSounds.GENOS_FURNACE.get(), owner, -1);
        film(c, a);
    }

    /** The server's word which way it goes. */
    static void aimed(int owner, float yaw) {
        Run c = ALL.get(owner);
        if (c == null || Math.abs(Mth.wrapDegrees(yaw - c.yaw)) < 0.2f && c.t >= QUAKE) return;
        c.yaw = yaw;
        c.asked = 0;
    }

    static void end(ClientLevel level, int owner) {
        Run c = ALL.get(owner);
        if (c == null || c.over) return;
        c.over = true;
        GenosFilm.stop(owner);
        if (c.t >= LEN - 5) return; // (the last of the sound is heard)
        SrFilmSound.end(owner);
        if (!(level.getEntity(owner) instanceof LivingEntity a)) return;
        for (int i = 0; i < 8; i++) GenosFx.smoke(level.random, c.mouth().add(GojoFx.sph(level.random, 0.4)), UP.scale(0.04), 0.5f, i * 0.5f, 18, 0.5f);
        if (AnimationSystem.current(a) == CombatAction.GENOS_U4) AnimationSystem.stopAction(a);
    }

    /** Every frame: his body goes where he looks till the ground breaks; from then on it stays. */
    static void face(ClientLevel level) {
        for (Run c : ALL.values()) if (!c.over && level.getEntity(c.owner) instanceof LivingEntity a) {
            boolean me = a == Minecraft.getInstance().player;
            if (c.t < QUAKE) c.yaw = me ? a.getYRot() : a.getYHeadRot();
            a.setYBodyRot(c.yaw);
            a.yBodyRotO = c.yaw;
            a.setYHeadRot(c.yaw);
            a.yHeadRotO = c.yaw;
        }
    }

    private static float soft(float u) {
        u = Mth.clamp(u, 0, 1);
        return u * u * (3 - 2 * u);
    }

    private static float curve(float t, float... k) {
        if (t <= k[0]) return k[1];
        for (int i = 2; i < k.length; i += 2) if (t <= k[i]) return Mth.lerp((t - k[i - 2]) / (k[i] - k[i - 2]), k[i - 1], k[i + 1]);
        return k[k.length - 1];
    }

    private static float dice(int i, int n) {
        double x = Math.sin(i * 127.1 + n * 311.7) * 43758.5453;
        return (float) (x - Math.floor(x));
    }

    // ================================================================== the parts of it (FighterSkin)
    /** When each part comes (frames 57-111 of the video / 1.5): the block, its ends, ten blades (the upper right one first), four lit nozzles, four dark ones, the ends, the feet of the lower blades, the two great discs. */
    private static final float[] WHEN = {JOIN + 1.6f, BLOCKS, BLADES, BLADES + 0.9f, BLADES + 0.5f, BLADES + 1.2f, BLADES + 1.5f, BLADES + 1.8f, BLADES + 1.6f, BLADES + 2.3f, BLADES + 2.0f, BLADES + 2.6f,
            NOZZLES, NOZZLES + 2, NOZZLES + 3.5f, NOZZLES + 5.5f, NOZZLES + 7.5f, NOZZLES + 8.5f, NOZZLES + 9.5f, NOZZLES + 10.5f, ENDS + 2, ENDS + 5, ENDS, ENDS + 1, LIGHTS - 0.6f};

    /** {how far each part is out (0 = not there), ... how hot each one is}; null = none of it. */
    public static float[] rig(LivingEntity e, float partial) {
        Run c = ALL.isEmpty() ? null : ALL.get(e.getId());
        if (c == null || c.over) return null;
        float t = c.t - 1 + partial;
        if (t < WHEN[0] || t > LEN - 3) return null;
        float[] out = new float[PARTS * 2];
        float cold = curve(t, OUT - 4, 1, OUT + 6, 0.12f);
        for (int i = 0; i < PARTS; i++) {
            float u = (t - WHEN[i]) / (i < 2 ? 1.6f : 1.3f), fold = soft((t - (LEN - 17) - 0.25f * (PARTS - i)) / 4.5f);
            float up = u <= 0 ? 0 : u < 1 ? (i < 2 || i == 24 ? 1 : 1.16f) * soft(u) : i < 2 || i == 24 ? 1 : 1 + 0.16f * (float) (Math.exp(-(u - 1) * 0.9) * Math.cos((u - 1) * 3.4));
            if (i > 1 && t > FIRE && t < OUT) up += 0.03f * Mth.sin(t * 3.1f + i * 2);
            out[i] = up * (1 - fold);
            out[PARTS + i] = cold * (i == 0 ? curve(t, LIGHTS - 0.5f, 0, LIGHTS + 0.5f, 1) : i >= 16 && i < 20 ? 0.75f : i < 12 ? 1 : soft((t - WHEN[i] - 0.6f) / 1.5f));
        }
        return out;
    }

    public static float lit(LivingEntity e, float partial) {
        Run c = ALL.isEmpty() ? null : ALL.get(e.getId());
        if (c == null || c.over) return 0;
        return curve(c.t - 1 + partial, BLOCKS, 0, BLADES + 3, 0.45f, LIGHTS, 0.55f, LIGHTS + 1, 0.9f, FIRE, 0.95f, FIRE + 1, 1, FADE, 1, OUT + 8, 0);
    }

    /** How far the fire of his ultimate draws back from his arms (what unfolds there has to be seen). */
    static float calm(LivingEntity e, float partial) {
        Run c = ALL.isEmpty() ? null : ALL.get(e.getId());
        return c == null || c.over ? 0 : curve(c.t - 1 + partial, ARMS - 6, 0, ARMS + 1, 1, LEN - 12, 1, LEN - 3, 0);
    }

    /** As he is drawn in this frame (GenosFx.posed). */
    static void posed(LivingEntity e, BiFunction<Integer, Vec3, Vec3> to) {
        Run c = ALL.isEmpty() ? null : ALL.get(e.getId());
        if (c == null || c.over) return;
        for (int i = 0; i < c.discs.length; i++) {
            double[] d = DISCS[i / 2];
            c.discs[i] = to.apply(11, new Vec3((i % 2 == 0 ? d[0] : -d[0]) / 16, d[1] / 16, -8.6 / 16));
        }
        c.posed = c.t;
    }

    // ================================================================== how strong
    private static float power(float t) {
        return curve(t, FIRE - 0.5f, 0, FIRE + 1, 0.06f, FIRE + 3, 0.16f, FIRE + 5, 0.55f, FIRE + 8, 1, FADE, 1, FADE + 8, 0.85f, OUT, 0.6f, LEN, 0.45f, LEN + 34, 0);
    }

    private static float foot(float t) {
        return curve(t, FIRE + 3, 0.2f, FIRE + 8, 0.45f, SURGE - 2, 0.35f, SURGE + 1, 1.25f, SURGE + 4, 0.9f, FADE + 1, 0.2f, FADE + 5, 0);
    }

    /** The player's own choice of clouds while there are none (they are drawn after everything: they would lie over the fire). */
    private static net.minecraft.client.CloudStatus clouds;

    private static void clouds(Minecraft mc) {
        boolean none = false;
        for (Run c : ALL.values()) none |= !(c.over && c.t < LEN - 5) && c.t >= FIRE && c.t < LEN + 20;
        if (none && clouds == null) {
            clouds = mc.options.cloudStatus().get();
            mc.options.cloudStatus().set(net.minecraft.client.CloudStatus.OFF);
        } else if (!none && clouds != null) {
            mc.options.cloudStatus().set(clouds);
            clouds = null;
        }
    }

    private static float torn(float t) {
        return curve(t, FADE - 1, 0, FADE + 8, 0.30f, OUT, 0.46f, LEN, 0.56f, LEN + 34, 0.85f);
    }

    private static float front(float t) {
        return (float) Math.min(REACH + 4, Math.max(0, t - FIRE + 0.4f) * 13);
    }

    /** Whether the fire gets as far as this place on the ground. */
    private static boolean burns(Run c, Vec3 p, double more) {
        Vec3 f = c.dir(), x = UP.cross(f), o = p.subtract(c.mouth());
        double z = o.dot(f), w = GenosFurnaceSystem.wide(z);
        if (z < -0.5 || z > REACH) return false;
        double a = o.dot(x) / w, b = Math.max(-0.95, o.y / w);
        if (Math.abs(a) > more) return false;
        int i = Mth.clamp((int) ((a + 1) / 2 * WAYS), 0, WAYS - 1), j = Mth.clamp((int) ((b + 1) / 2 * WAYS), 0, WAYS - 1);
        return z < c.reach[j * WAYS + i] * REACH;
    }

    // ================================================================== the film
    private static void film(Run c, LivingEntity a) {
        if (!GenosFilm.mine(a)) return;
        // (to the side of him where there is more room)
        int side = GenosFilm.room(beside(c, 1, SURGE)) >= GenosFilm.room(beside(c, -1, SURGE)) - 0.05 ? 1 : -1;
        GenosFilm.start(a, LEN - 14, new GenosFilm.Cut(0, 5, t -> round(c, side, t)));
    }

    /** From behind him round to his front while he still stands there; before him till the fire is over the camera; round to his side, a little behind him: the whole of it. */
    private static Vec3[] round(Run c, int side, float t) {
        float in = GenosFilm.smooth(t / 16), out = GenosFilm.smooth((t - FIRE - 6) / 28);
        double g = 180 * (1 - in), far = Mth.lerp(in, 4.0, 5.3);
        Vec3 p = c.at.add(c.dir().yRot((float) Math.toRadians(-g * side)).scale(far)).add(0, 1.95 - 0.15 * in, 0), look = c.at.add(0, 1.22, 0);
        if (out <= 0) return new Vec3[]{p, look};
        // (round, not straight through him)
        Vec3[] b = beside(c, side, t);
        Vec3 off = b[0].subtract(c.at), f = c.dir();
        double turn = Math.toDegrees(Math.atan2(off.dot(right(f)) * side, off.dot(f))), wide = Math.hypot(off.x, off.z);
        Vec3 q = c.at.add(f.yRot((float) Math.toRadians(-turn * out * side)).scale(Mth.lerp(out, far, wide))).add(0, Mth.lerp(out, 1.8, off.y), 0);
        return new Vec3[]{q, look.lerp(b[1], out)};
    }

    private static Vec3 right(Vec3 f) {
        return new Vec3(-f.z, 0, f.x);
    }

    private static Vec3[] beside(Run c, int side, float t) {
        Vec3 f = c.dir(), r = right(f).scale(side);
        double u = Mth.clamp((t - FIRE) / (OUT - FIRE), 0, 1);
        return new Vec3[]{c.at.add(r.scale(4.4 + 0.8 * u)).add(f.scale(-7.0 - 1.5 * u)).add(0, 3.6 + 0.5 * u, 0), c.at.add(f.scale(10)).add(r.scale(0.4)).add(0, 6.0, 0)};
    }

    // ================================================================== tick
    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END) return;
        clouds(mc);
        if (mc.isPaused() || idle()) return;
        if (mc.level == null) {
            clear();
            return;
        }
        for (Iterator<Run> it = ALL.values().iterator(); it.hasNext(); ) {
            Run c = it.next();
            c.t++;
            LivingEntity a = mc.level.getEntity(c.owner) instanceof LivingEntity l && l.isAlive() ? l : null;
            if (a == null && !c.over) {
                c.over = true;
                SrFilmSound.end(c.owner);
                GenosFilm.stop(c.owner);
            }
            if (c.t > LEN + 10) c.over = true; // (the server's word has been lost)
            if (c.t > LEN + STAYS || c.over && c.ground == null) {
                c.close();
                it.remove();
                continue;
            }
            SrFilmSound.mute = !c.over;
            try {
                if (!c.over) tick(mc, mc.level, c, a, c.t);
                // (the last flames stand there a while)
                if (c.burnt > 0 && c.t > FADE - 6 && c.t < LEN + STAYS - 24) last(mc.level, c);
            } finally {
                SrFilmSound.mute = false;
            }
        }
    }

    private static void tick(Minecraft mc, ClientLevel level, Run c, LivingEntity a, int t) {
        boolean me = a == mc.player;
        if (me) a.setDeltaMovement(0, Math.min(0, a.getDeltaMovement().y), 0);
        // (the film has his eyes off him: the server would not learn that he turns)
        if (me && mc.getCameraEntity() != a && t <= LEN - 5) mc.player.connection.send(new net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.PosRot(a.getX(), a.getY(), a.getZ(), a.getYRot(), a.getXRot(), a.onGround()));
        GenosFx.keep(a);
        c.at = a.position();
        RandomSource r = level.random;
        Vec3 f = c.dir(), x = right(f), p = c.mouth(), feet = c.at;
        double away = mc.gameRenderer.getMainCamera().getPosition().distanceTo(feet);
        // each thing that unfolds: a breath of steam, sparks
        if (t == JOIN + 2) for (int i = -4; i <= 4; i++) GenosFx.steam(r, p.add(x.scale(i * 0.13)), GojoFx.sph(r, 0.05).add(0, 0.03, 0), 0.28f, r.nextFloat(), 13, 0.45f);
        if (t == BLOCKS + 1 || t == LIGHTS + 1) for (int i = 0; i < 8; i++) GenosFx.steam(r, p.add(x.scale(i % 2 == 0 ? 0.75 : -0.75)), x.scale(i % 2 == 0 ? 0.09 : -0.09).add(GojoFx.sph(r, 0.04)), 0.30f, i * 0.2f, 15, 0.5f);
        if (t >= BLADES && t <= BLADES + 4 || t >= NOZZLES && t < NOZZLES + 11 && t % 2 == 0) GenosFx.sparks(r, p.add(x.scale(1.2 * (r.nextDouble() - 0.5))).add(0, 0.15, 0), UP, 4, 0.12, 0.8, 0.07f);
        if (t == LIGHTS) for (int s = -1; s < 2; s += 2) {
            GenosFx.bit(GenosFire.GLOW, p.add(x.scale(0.22 * s)).add(f.scale(0.2)), 2.6f, 1.2f, 0, 7, 1);
            GenosFx.sparks(r, p.add(x.scale(0.22 * s)).add(f.scale(0.2)), f, 9, 0.14, 0.9, 0.08f);
        }
        if (t > LIGHTS && t < FIRE) for (int i = 0; i < (t < QUAKE ? 2 : 5); i++) {
            Vec3 o = GojoFx.sph(r, 1).normalize().scale(1.0 + 0.9 * r.nextFloat());
            GenosFx.bit(GenosFire.SPARK, p.add(o), 0.13f, 0.06f, r.nextFloat(), 5, 0.95f).wide(0.045f).vel(o.scale(-1 / 5.5), 0, 0);
        }
        if (t >= QUAKE - 1 && t < FIRE && c.asked < WAYS * WAYS || t < FIRE + 8 && t >= FIRE && c.asked < WAYS * WAYS) ask(level, c, a);
        if (t == QUAKE) {
            c.ground = GenosBlazeFx.ground(level, feet, feet.y);
            c.block = AkazaFx.groundAt(level, c.ground);
            GenosFx.dust(level, r, feet, UP.scale(0.4), 24);
            GojoFx.stones(level, feet, 40, 0.34);
            EffectsManager.shakeOnly(feet, 1.3f, 12);
            Distortion.add(feet.add(0, 0.3, 0), UP, 0.5f, 8f, GojoFx.real(), 12, 0.7f);
        }
        if (t > QUAKE && t < OUT) {
            float near = me ? 1 : (float) Math.max(0, 1 - away / 70);
            EffectsManager.rumble(near * (t < FIRE ? 0.55f : t < FADE ? t >= SURGE ? 1.2f : 0.90f : 0.40f));
        }
        if (t > LIGHTS && t < OUT - 4) around(r, c, feet, t, me && mc.options.getCameraType().isFirstPerson());
        if (t > FIRE + 2 && t < FADE + 6) outside(r, p, f, x, t, mc.gameRenderer.getMainCamera().getPosition());
        if (t > FIRE && t < OUT - 3) behind(level, r, feet, f, x, t, me && mc.options.getCameraType().isFirstPerson());
        if (t > FIRE + 5 && t < OUT + 6) falling(level, r, c, p, f, x, t);
        if (t == FIRE || t == SURGE) burst(level, r, c, p, f, x, feet, t == FIRE);
        if (t > FIRE && t < OUT) burn(level, c, r, p, f, x, feet, t);
        if (t > OUT - 4 && t < LEN && !(me && mc.options.getCameraType().isFirstPerson())) for (int i = 0; i < 2; i++) GenosFx.steam(r, p.add(x.scale(1.5 * (r.nextDouble() - 0.5))), UP.scale(0.06), 0.4f, r.nextFloat(), 22, 0.5f);
    }

    /** (Asked for by the user.) Flames that go round him, rising: a few while it gathers, a whirl of them as long as the fire lasts. */
    private static void around(RandomSource r, Run c, Vec3 feet, int t, boolean own) {
        int n = t < FIRE ? 2 : 4;
        for (int i = 0; i < n; i++) {
            double g = t * (t < FIRE ? 0.28 : 0.42) + i * Math.PI * 2 / n + 0.5 * r.nextDouble(), d = (own ? 2.6 : 1.45) + 0.9 * r.nextDouble();
            Vec3 out = new Vec3(Math.cos(g), 0, Math.sin(g)), go = new Vec3(-out.z, 0, out.x);
            GenosFx.bit(GenosFire.SPARK, feet.add(out.scale(d + 0.3)).add(0, 0.2, 0), 0.20f, 0.08f, r.nextFloat(), 16 + r.nextInt(8), 1).wide(0.05f).vel(go.scale(0.16).add(0, 0.15, 0), 0.02f, 0);
        }
        if (t >= FIRE && t % 9 == 0 && !own) GenosFx.bit(GenosFire.ARC, feet.add(0, 0.10, 0), 2.0f, 8.5f, r.nextFloat(), 13, 0.75f).dir(UP);
        if (t >= FIRE && t % 3 == 0) {
            double g = r.nextDouble() * Math.PI * 2;
            GenosFx.bit(GenosFire.AMBER, feet.add(Math.cos(g) * 1.2, 0.2, Math.sin(g) * 1.2), 2.2f, 3.8f, 0, 5, 0.9f).dir(new Vec3(Math.cos(g), 0.15, Math.sin(g))).wide(0.7f);
        }
    }

    /** (Asked for by the user.) The orange behind him, stronger: jets out of his back and shoulders, rings blown backwards, bursts on the ground, embers streaming off. */
    private static void behind(ClientLevel level, RandomSource r, Vec3 feet, Vec3 f, Vec3 x, int t, boolean own) {
        if (own) return;
        float k = t >= SURGE && t < FADE ? 1.35f : t > FADE ? 0.7f : 1;
        for (int s = -1; s < 2; s += 2) {
            Vec3 at = feet.add(0, 1.45, 0).add(x.scale(0.34 * s)).subtract(f.scale(0.30)), way = f.scale(-1).add(x.scale(s * (0.45 + 0.5 * r.nextDouble()))).add(0, 0.10 + 0.55 * r.nextDouble(), 0);
            float len = (2.6f + 1.8f * r.nextFloat()) * k;
            GenosFx.bit(GenosFire.JET, at, len * 0.7f, len, r.nextFloat(), 5, 1).dir(way).wide(0.30f);
            for (int i = 0; i < 2; i++) GenosFx.bit(GenosFire.SPARK, at.add(way.scale(0.6)), 0.34f, 0.12f, r.nextFloat(), 14 + r.nextInt(10), 1).wide(0.07f).vel(way.add(GojoFx.sph(r, 0.35)).scale(0.30 + 0.25 * r.nextDouble()), 0.03f, 0.008f);
        }
        // five cracks of fire that run away from him, backwards, one after the other
        int run = t % 14, line = t / 14 % 5;
        if (run < 9) {
            double g = (line - 2) * 0.52 + 0.06 * (r.nextDouble() - 0.5), d = 2.4 + 1.25 * run;
            Vec3 at = GenosBlazeFx.ground(level, feet.subtract(f.scale(Math.cos(g) * d)).add(x.scale(Math.sin(g) * d)).add(0, 1, 0), feet.y);
            if (Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().distanceToSqr(at) > 16) {
                GenosFx.bit(GenosFire.JET, at, 1.6f, (2.4f + 0.22f * run) * k, r.nextFloat(), 9, 1).dir(UP.subtract(f.scale(0.25))).wide(0.40f);
                GenosFx.bit(GenosFire.ARC, at.add(0, 0.08, 0), 0.4f, 2.6f, 0, 8, 0.7f).dir(UP);
                GenosFx.sparks(r, at, UP, 5, 0.35, 0.5, 0.13f);
                GojoFx.stones(level, at, 3, 0.2);
            }
        }
        if (t % 7 == 0) GenosFx.bit(GenosFire.ARC, feet.add(0, 1.3, 0).subtract(f.scale(0.9)), 1.0f, 6.5f * k, r.nextFloat(), 11, 0.8f).dir(f);
        if (t % 5 == 0) {
            double g = (r.nextDouble() - 0.5) * 2.4, d = 2.6 + 2.2 * r.nextDouble();
            Vec3 at = GenosBlazeFx.ground(level, feet.subtract(f.scale(Math.cos(g) * d)).add(x.scale(Math.sin(g) * d)).add(0, 1, 0), feet.y);
            GenosFx.bit(GenosFire.BLOOM, at.add(0, 0.5, 0), 0.7f * k, 2.3f * k, r.nextFloat(), 11, 1);
            GenosFx.sparks(r, at, UP, 8, 0.32, 0.8, 0.14f);
        }
    }

    /** (Asked for by the user.) Balls of fire thrown out of it on both sides, high over its edge; where they come down they burst. One every four ticks, sixteen in the air. */
    private static void falling(ClientLevel level, RandomSource r, Run c, Vec3 p, Vec3 f, Vec3 x, int t) {
        for (int i = Math.max(0, (t - FIRE - 6 - 16) / 4); i <= (t - FIRE - 6) / 4; i++) {
            int age = t - FIRE - 6 - 4 * i;
            if (age < 0 || age > 16 || FIRE + 6 + 4 * i > FADE) continue;
            double z = 9 + 50 * dice(i, 31), side = (i % 2 == 0 ? 1 : -1) * (GenosFurnaceSystem.wide(z) * (0.80 + 0.45 * dice(i, 32))), u = age / 16.0;
            Vec3 from = p.add(f.scale(z * 0.35)).add(x.scale(side * 0.25)), to = GenosBlazeFx.ground(level, c.at.add(f.scale(z)).add(x.scale(side)).add(0, 2, 0), c.at.y);
            double high = 10 + 12 * dice(i, 33);
            Vec3 at = from.lerp(to, u).add(0, high * 4 * u * (1 - u), 0), next = from.lerp(to, u + 0.0625).add(0, high * 4 * (u + 0.0625) * (0.9375 - u), 0), way = next.subtract(at);
            float size = 1.3f + 1.2f * dice(i, 34);
            if (GojoVoidFx.kept(p, at, 0.3).distanceToSqr(at) > 1e-6) continue; // (not through the wall of a domain)
            if (age < 16) {
                GenosFx.bit(GenosFire.GLOW, at, size * 2.4f, size * 1.2f, 0, 5, 0.45f).vel(way, 0.25f, 0);
                GenosFx.bit(GenosFire.BLOOM, at, size * 1.3f, size * 1.5f, r.nextFloat(), 6, 1).vel(way.scale(0.6), 0.1f, 0);
                for (int k = 0; k < 4; k++) GenosFx.bit(GenosFire.SPARK, at.add(GojoFx.sph(r, 0.3 * size)), size * 0.75f, size * 0.25f, r.nextFloat(), 7 + r.nextInt(5), 1).wide(0.14f * size).vel(way.scale(0.65 + 0.35 * r.nextDouble()), 0.04f, 0);
                continue;
            }
            GenosFx.bit(GenosFire.BLOOM, to.add(0, 0.6 * size, 0), size * 1.4f, size * 4.6f, r.nextFloat(), 15, 1);
            GenosFx.bit(GenosFire.ARC, to.add(0, 0.10, 0), 1.5f, size * 6, 0, 13, 0.9f).dir(UP);
            GenosFx.bit(GenosFire.GLOW, to.add(0, 0.5, 0), size * 7, size * 4, 0, 8, 0.9f);
            for (int k = 0; k < 3; k++) GenosFx.bit(GenosFire.AMBER, to.add(0, 0.3, 0), size * 1.5f, size * 2.6f, 0, 6, 1).dir(GojoFx.sph(r, 1).multiply(1, 0, 1).add(0, 0.45, 0)).wide(0.8f);
            GenosFx.sparks(r, to.add(0, 0.3, 0), UP, 18, 0.42, 0.9, 0.22f);
            GojoFx.stones(level, to, 10, 0.3);
            GenosShotFx.scar(level, to, UP, size * 1.6, 0);
            EffectsManager.shakeOnly(to, 0.5f, 6);
        }
        // the ground bursts open along the edges, farther and farther out, again and again
        if (t < FADE && t % 5 == 0) for (int s = -1; s < 2; s += 2) {
            double z = 4 + (t - FIRE) * 1.9 % 58;
            Vec3 at = GenosBlazeFx.ground(level, c.at.add(f.scale(z)).add(x.scale(s * GenosFurnaceSystem.wide(z) * 0.93)).add(0, 1.5, 0), -1e6);
            if (at.y < -1e5 || !burns(c, at.add(0, 1, 0), 1)) continue;
            float w = 1.6f + 0.05f * (float) z;
            GenosFx.bit(GenosFire.BLOOM, at.add(0, w * 0.8, 0), w, w * 3.4f, r.nextFloat(), 14, 1);
            GenosFx.bit(GenosFire.ARC, at.add(0, 0.10, 0), 1, w * 4.2f, 0, 12, 0.8f).dir(UP);
            GenosFx.sparks(r, at, UP.add(f.scale(0.4)), 14, 0.55, 0.6, 0.24f);
            GojoFx.stones(level, at, 6, 0.3);
        }
    }

    /** (Asked for by the user.) What tears itself off the outside of the fire: tongues, embers, lightning along its edge. */
    private static void outside(RandomSource r, Vec3 p, Vec3 f, Vec3 x, int t, Vec3 cam) {
        for (int i = 0; i < 7; i++) {
            double z = 1.5 + 56 * r.nextDouble() * r.nextDouble(), g = Math.PI * (1.08 * r.nextDouble() - 0.04), w = GenosFurnaceSystem.wide(z);
            if (front(t) < z) continue;
            Vec3 out = x.scale(Math.cos(g)).add(0, Math.sin(g), 0), at = p.add(f.scale(z)).add(out.scale(w * (0.50 + 0.28 * r.nextDouble())));
            float len = (float) (w * (0.26 + 0.24 * r.nextDouble()));
            if (at.distanceTo(cam) < 5 + len * 1.5) continue;
            Vec3 way = f.scale(0.9).add(out.scale(0.75 + 0.5 * r.nextDouble()));
            if (i == 0 && t % 2 == 0) GenosFx.bit(GenosFire.AMBER, at.subtract(f.scale(len)), len * 1.6f, len * 2.6f, 0, 6, 1).dir(f.add(out.scale(0.35))).wide((float) (0.12 * w));
            else GenosFx.bit(GenosFire.SPARK, at, 0.22f + 0.02f * (float) w, 0.10f, r.nextFloat(), 22 + r.nextInt(16), 1).wide(0.05f + 0.004f * (float) w).vel(way.scale(0.30 + 0.35 * r.nextDouble()), 0.02f, 0.010f);
        }
    }

    /** How far the fire gets, a part of the ways in each tick. */
    private static void ask(ClientLevel level, Run c, LivingEntity a) {
        if (c.map == null) c.map = GenosConeFx.map();
        Vec3 f = c.dir(), x = UP.cross(f), from = c.mouth();
        for (int n = 0; n < WAYS * WAYS / 6 + 1 && c.asked < WAYS * WAYS; n++, c.asked++) {
            double u = (c.asked % WAYS + 0.5) / WAYS * 2 - 1, v = (c.asked / WAYS + 0.5) / WAYS * 2 - 1, l = Math.hypot(u, v);
            if (l > 1) {
                u /= l;
                v /= l;
            }
            // (its lowest ones begin at his feet, not under them)
            Vec3 o = from.add(x.scale(u * GenosFurnaceSystem.MOUTH)).add(0, Math.max(-1.0, v * GenosFurnaceSystem.MOUTH), 0), to = from.add(x.scale(u * WIDE)).add(0, v * WIDE, 0).add(f.scale(REACH));
            c.reach[c.asked] = (float) Mth.clamp(GenosFurnaceSystem.flow(level, a, o, to, p -> GojoVoidFx.kept(from, p, 0.3)) / to.distanceTo(o), 0, 1);
        }
        for (int i = 0; i < c.reach.length; i++) c.map.getPixels().setPixelRGBA(i % WAYS, i / WAYS, 0xFF000000 | Math.round(c.reach[i] * 255) * 0x010101);
        c.map.upload();
    }

    /** It breaks out; once more, brighter. */
    private static void burst(ClientLevel level, RandomSource r, Run c, Vec3 p, Vec3 f, Vec3 x, Vec3 feet, boolean first) {
        for (int i = 0; i < (first ? 0 : 6); i++) {
            double g = r.nextDouble() * Math.PI * 2, wide = 0.10 + 0.22 * r.nextDouble();
            float len = 9 + 10 * r.nextFloat();
            GenosFx.bit(GenosFire.TONGUE, p.add(f.scale(0.4)), len * 0.5f, len, r.nextFloat() * 2, 7 + r.nextInt(6), 0.9f).dir(f.add(x.scale(Math.cos(g) * wide)).add(0, Math.abs(Math.sin(g)) * wide, 0)).wide(0.22f + 0.12f * r.nextFloat());
        }
        if (!first) for (int i = 0; i < 12; i++) { // (frame 290: rays of yellow out of him)
            Vec3 way = f.scale(0.6).add(x.scale(1.6 * (r.nextDouble() - 0.5))).add(0, 0.9 * r.nextDouble(), 0);
            float len = 5 + 5 * r.nextFloat();
            GenosFx.bit(GenosFire.TONGUE, p, len * 0.6f, len, r.nextFloat(), 6 + r.nextInt(5), 1).dir(way).wide(0.14f);
        }
        GenosFx.bit(GenosFire.GLOW, p.add(f.scale(0.6)), first ? 3 : 9, first ? 2 : 6, 0, 8, first ? 0.6f : 0.85f);
        GenosFx.bit(GenosFire.RING, feet.add(0, 0.12, 0), 1.5f, 17, 0, 14, 0.6f).dir(UP);
        GenosFx.sparks(r, p, f.scale(0.6).add(0, 0.6, 0), 40, 0.6, 0.9, 0.24f);
        Distortion.add(p.add(f.scale(1.0)), f, 0.8f, 10f, GojoFx.real(), 13, 1f);
        EffectsManager.shakeOnly(p, first ? 1.6f : 1.8f, 16);
    }

    /** As long as it lasts: burnt ground farther and farther out, melted before him; tongues at its edges, embers carried along. */
    private static void burn(ClientLevel level, Run c, RandomSource r, Vec3 p, Vec3 f, Vec3 x, Vec3 feet, int t) {
        if (t > FIRE + 1 && c.burnt < REACH) for (int i = 0; i < 3 && c.burnt < REACH; i++) scorch(level, c, c.burnt++);
        // (melted ground, frame 170 on: it is there till after the end)
        if (t == FIRE + 14 || t == FIRE + 18 || t == FIRE + 22) {
            int n = (t - FIRE - 14) / 4;
            Vec3 at = GenosBlazeFx.ground(level, feet.add(f.scale(5.0 + 6.5 * n)).add(0, 0.8, 0), -1e6);
            if (at.y > -1e5 && burns(c, at.add(0, 1, 0), 1)) {
                GenosShotFx.Scar lava = GenosShotFx.scar(level, at, UP, 3.2 + 1.7 * n, 0);
                lava.kind = GenosFire.LAVA;
                lava.stays = GenosUltFx.LAVA;
            }
        }
        if (t < FADE) for (int i = 0; i < 4; i++) {
            Vec3 way = f.add(x.scale(0.6 * (r.nextDouble() - 0.5))).add(0, 0.30 * r.nextDouble(), 0);
            GenosFx.bit(GenosFire.SPARK, p.add(way.scale(1.5)), 0.30f, 0.14f, r.nextFloat(), 14 + r.nextInt(14), 1).wide(0.07f).vel(way.scale(0.8 + 0.8 * r.nextDouble()), 0.03f, 0.004f);
        }
        if (t % 12 == 0 && t < FADE) Distortion.add(p.add(f.scale(0.8)), f, 0.5f, 5f, GojoFx.real(), 11, 0.4f);
    }

    /** One row of blocks across the cone: burnt where the fire has been. */
    private static void scorch(ClientLevel level, Run c, int row) {
        Vec3 f = c.dir(), x = right(f), o = c.at.add(f.scale(0.45));
        double w = GenosFurnaceSystem.wide(row) + 1;
        java.util.Set<Long> done = new java.util.HashSet<>();
        for (double s = -w; s <= w; s += 0.6) for (double d = 0; d < 1; d += 0.5) {
            Vec3 q = o.add(f.scale(row + d)).add(x.scale(s));
            int bx = Mth.floor(q.x), bz = Mth.floor(q.z);
            if (!done.add(BlockPos.asLong(bx, 0, bz))) continue;
            Vec3 g = null;
            for (int up = 1; up <= 9 && g == null; up += 4) { // (up or down the slopes)
                Vec3 h = GenosBlazeFx.ground(level, new Vec3(bx + 0.5, c.at.y + up, bz + 0.5), -1e6);
                if (h.y > -1e5) g = h;
            }
            if (g == null || !burns(c, g.add(0, 0.6, 0), 1.1)) continue;
            float[] b = new float[4];
            for (int i = 0; i < 4; i++) {
                Vec3 k = new Vec3(bx + (i == 1 || i == 2 ? 1 : 0), 0, bz + (i > 1 ? 1 : 0)).subtract(o);
                double z = k.x * f.x + k.z * f.z, off = Math.abs(k.x * x.x + k.z * x.z), wide = GenosFurnaceSystem.wide(z);
                b[i] = (float) (Mth.clamp((wide * 1.04 - off) / (0.22 * wide + 0.4), 0, 1) * Mth.clamp((z + 0.4) / 1.2, 0, 1) * Mth.clamp((REACH - z) / 6, 0, 1));
            }
            GenosCannonFx.char_(bx, g.y, bz, b);
        }
    }

    /** Frames 296-339: long red flames that still stand there, fewer and fewer. */
    private static void last(ClientLevel level, Run c) {
        RandomSource r = level.random;
        float many = curve(c.t, OUT - 6, 0, OUT + 4, 1, OUT + 5, 1, LEN, 0.8f, LEN + STAYS - 24, 0);
        Vec3 f = c.dir(), x = right(f);
        for (int i = 0; i < 5; i++) if (r.nextFloat() * 5 < many) {
            double z = 5 + 34 * r.nextDouble(), w = GenosFurnaceSystem.wide(z);
            Vec3 g = GenosBlazeFx.ground(level, c.at.add(f.scale(z)).add(x.scale(w * 0.75 * (2 * r.nextDouble() - 1))).add(0, 1, 0), -1e6);
            if (g.y < -1e5 || !burns(c, g.add(0, 0.5, 0), 1)) continue;
            GenosFx.bit(GenosFire.SPARK, g.add(0, 0.3, 0), 0.30f, 0.12f, r.nextFloat(), 24 + r.nextInt(16), 0.9f).wide(0.07f).vel(new Vec3(0.05 * (r.nextDouble() - 0.5), 0.10 + 0.12 * r.nextDouble(), 0.05 * (r.nextDouble() - 0.5)), 0, 0);
            if (r.nextInt(3) == 0) GenosFx.smoke(r, g.add(0, 1, 0), UP.scale(0.10), 1.4f, 3, 40, 0.35f);
        }
    }

    // ================================================================== drawing
    /** The fire itself, over what is there already (GenosFx.onRender). */
    static void solid(PoseStack.Pose pose, Vec3 cam, float partial) {
        for (Run c : ALL.values()) {
            float t = c.t - 1 + partial;
            if (c.map == null || c.over && c.t < LEN - 5 || t < LIGHTS || t > LEN + STAYS - 14) continue;
            // (before his own eyes only a little of what goes round him)
            Minecraft mc = Minecraft.getInstance();
            float round = curve(t, LIGHTS, 0, QUAKE, 0.45f, FIRE - 1, 0.6f, FIRE + 1, 1, SURGE, 1, SURGE + 1, 1.0f, FADE + 2, 0.9f, OUT, 0) * (mc.getCameraEntity() != null && mc.getCameraEntity().getId() == c.owner && mc.options.getCameraType().isFirstPerson() && !c.over ? 0.45f : 1);
            float rays = curve(t, FIRE - 1, 0, FIRE + 1, 0.8f, FADE, 1, OUT - 3, 0.35f, OUT + 1, 0), wall = curve(t, FIRE - 0.5f, 0, FIRE + 0.6f, 1, FADE, 1, FADE + 8, 0.5f, OUT, 0);
            GenosConeFx.draw(pose, cam, c.mouth(), c.dir(), t - FIRE, front(t), power(t), foot(t), torn(t), rays, wall, c.map, c.seed, curve(t, FIRE, 0, FIRE + 6, 0.9f, FADE, 1, OUT, 0.80f, LEN, 0.62f, LEN + STAYS - 15, 0), round);
        }
    }

    /** The light of its discs (inside GenosFire's batch). */
    static void draw(float partial, Vec3 cam) {
        for (Run c : ALL.values()) {
            float t = c.t - 1 + partial;
            if (c.over || c.t - c.posed > 2.5f || t < NOZZLES) continue;
            float cold = curve(t, OUT - 6, 1, OUT + 4, 0);
            for (int i = 0; i < c.discs.length && cold > 0; i++) {
                if (c.discs[i] == null) continue;
                boolean great = i >= 8;
                float on = great ? curve(t, LIGHTS - 0.5f, 0, LIGHTS + 0.5f, 1) : soft((t - WHEN[i < 4 ? 12 + i : i < 6 ? 16 + i : 16 + i] - 0.6f) / 1.5f);
                // (seen from behind there is nothing of it)
                Vec3 to = cam.subtract(c.discs[i]).normalize();
                on *= cold * (float) Mth.clamp(to.dot(c.dir()) * 2.5 + 0.35, 0, 1);
                if (on <= 0.02f) continue;
                Vec3 p = c.discs[i].add(to.scale(0.06));
                float beat = 1 + 0.07f * Mth.sin(t * 1.9f + i);
                GenosFire.facing(GenosFire.GLOW, p, (great ? 1.05f : 0.38f) * beat, 0, c.seed, 0, on * (great ? 0.75f : 0.6f));
            }
        }
    }

    /** The ground broken up all round him: slabs that stay tilted till long after the end, stones that fly in the fire. */
    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || ALL.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        PoseStack ps = event.getPoseStack();
        Vec3 cam = event.getCamera().getPosition();
        for (Run c : ALL.values()) {
            float t = c.t - 1 + event.getPartialTick();
            if (c.ground == null || c.block == null || c.block.isAir() || GojoVoidFx.onWater(c.ground)) continue;
            for (int i = 0; i < SLABS; i++) {
                float up = soft((t - QUAKE - 5 * dice(i, 1) - 0.4f * (i / 8)) / 4) * (1 - soft((t - LEN - STAYS + 18 + 5 * dice(i, 1)) / 12));
                if (up <= 0) continue;
                double g = (i + 0.7 * dice(i, 2)) * 2.399963, d = 1.8 + 10.5 * Math.sqrt((i + 0.5) / SLABS) + 0.6 * dice(i, 3);
                float size = (0.45f + 0.75f * dice(i, 4)) * (0.65f + 0.085f * (float) d);
                Vec3 p = c.ground.add(Math.cos(g) * d, 0, Math.sin(g) * d), on = GenosBlazeFx.ground(mc.level, p.add(0, 1, 0), -1e6);
                if (on.y < c.ground.y - 2.5) continue;
                if (p.distanceToSqr(cam) < 6 + size * size * 4) continue; // (not into one's eyes)
                p = new Vec3(p.x, on.y - 0.34 * size + 0.42 * size * up, p.z);
                block(mc, ps, buffers, c.block, p, cam, -g, (18 + 26 * dice(i, 5)) * up, 50 * dice(i, 6) - 25, size * 1.4f, size * 0.42f, size * 1.7f, LevelRenderer.getLightColor(mc.level, BlockPos.containing(p.x, on.y + 0.6, p.z)));
            }
            // frames 128-137: great pieces thrown up before the fire comes; then small ones carried off in it
            for (int i = 0; i < CHUNKS + 14; i++) {
                boolean great = i >= CHUNKS;
                float born = great ? QUAKE + 3 * dice(i, 11) : FIRE + 2 + (FADE - FIRE - 30) * dice(i, 11), age = t - born;
                if (age <= 0 || age > 46) continue;
                Vec3 f = c.dir(), x = right(f);
                double fast = great ? 0.05 + 0.12 * dice(i, 13) : 0.28 + 0.35 * dice(i, 13), high = (great ? 0.42 + 0.26 * dice(i, 14) : 0.38 + 0.30 * dice(i, 14)) * age - (great ? 0.020 : 0.014) * age * age, a = dice(i, 12) * Math.PI * 2;
                if (high < -0.6) continue;
                Vec3 p = great ? c.ground.add(Math.cos(a) * (2 + fast * age), high, Math.sin(a) * (2 + fast * age)) : c.ground.add(f.scale(1.5 + fast * age)).add(x.scale((dice(i, 12) - 0.5) * (2 + 0.3 * age))).add(0, high, 0);
                if (p.distanceToSqr(cam) < 9) continue;
                float size = great ? 0.28f + 0.42f * dice(i, 15) : 0.25f + 0.70f * dice(i, 15);
                block(mc, ps, buffers, c.block, p, cam, i * 0.8 + age * 0.12 * (dice(i, 17) - 0.5), i * 31 + age * 15 * (dice(i, 18) - 0.5f), i * 57, size * (great ? 1.5f : 1), size, size, great ? LevelRenderer.getLightColor(mc.level, BlockPos.containing(p)) : LightTexture.FULL_BRIGHT);
            }
        }
        buffers.endBatch();
        RenderSystem.setShaderColor(1, 1, 1, 1);
    }

    private static void block(Minecraft mc, PoseStack ps, MultiBufferSource buffers, BlockState b, Vec3 p, Vec3 cam, double turn, float tilt, float spin, float x, float y, float z, int light) {
        ps.pushPose();
        ps.translate(p.x - cam.x, p.y - cam.y, p.z - cam.z);
        ps.mulPose(Axis.YP.rotation((float) turn));
        ps.mulPose(Axis.ZP.rotationDegrees(tilt));
        ps.mulPose(Axis.YP.rotationDegrees(spin));
        ps.scale(x, y, z);
        ps.translate(-0.5, -0.5, -0.5);
        // (its own colour, as it lies there: renderSingleBlock knows nothing of the biome)
        int tint = mc.getBlockColors().getColor(b, mc.level, BlockPos.containing(p), 0);
        var model = mc.getBlockRenderer().getBlockModel(b);
        for (var type : model.getRenderTypes(b, RandomSource.create(42), net.minecraftforge.client.model.data.ModelData.EMPTY))
            mc.getBlockRenderer().getModelRenderer().renderModel(ps.last(), buffers.getBuffer(net.minecraftforge.client.RenderTypeHelper.getEntityRenderType(type, false)), b, model, (tint >> 16 & 255) / 255f, (tint >> 8 & 255) / 255f, (tint & 255) / 255f,
                    light, OverlayTexture.NO_OVERLAY, net.minecraftforge.client.model.data.ModelData.EMPTY, type);
        ps.popPose();
    }

    /** For the test run's log. */
    public static String debug(LivingEntity e) {
        Run c = ALL.get(e.getId());
        if (c == null) return "none";
        float least = 1, all = 0;
        for (float v : c.reach) {
            least = Math.min(least, v);
            all += v;
        }
        return String.format(java.util.Locale.ROOT, "t=%d over=%b yaw=%.0f power=%.2f asked=%d reach=%.2f/%.2f burnt=%d%s", c.t, c.over, c.yaw, power(c.t), c.asked, least, all / c.reach.length, c.burnt, GenosFilm.debug());
    }
}
