package dev.bgblades.client.fx;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.bgblades.BGBlades;
import dev.bgblades.client.MuichiroBlade;
import dev.bgblades.combat.CombatAction;
import dev.bgblades.registry.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;

/**
 * 0.173, 0.174: the effects of Muichiro's four M1s, copied from the user's "Video Project 30.mp4": green strokes of a brush with a hot heart and black fibres along
 * the way of the blade, their grey after-image, and the cuts the katana leaves in the ground (the user's picture: a thin dark slit glowing green at its far end, green motes and white dashes
 * rising from it): in every M1 but the second, which never touches the ground.
 * <p>
 * Nothing is a picture: all is worked out in the shader core/mu_slash. Trails and cuts follow MuichiroBlade (the way his clips have the sword), at the
 * moment his clip is really at.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, value = Dist.CLIENT)
public final class MuichiroFx {
    private MuichiroFx() {}

    private static final int STROKE = 0, GHOST = 1, STAR = 2, HOT = 3, LINE = 4, EMBER = 5, MOTE = 6, DASH = 7, CUT = 8, GLOW = 9, MIST = 10, HALO = 11, SPECK = 12, BRUSH = 13;
    private static final Vec3 UP = new Vec3(0, 1, 0);

    /** The cuts of the blade through the air: which M1 (4 = the end of the dash), from which tick of its clip to which. */
    private record Swing(int m1, float from, float to) {}

    private static final Swing[] SWINGS = {new Swing(0, 3.7f, 5.8f), new Swing(1, 2.5f, 5.3f), new Swing(2, 1.7f, 3.7f), new Swing(2, 5.0f, 6.6f), new Swing(2, 10.0f, 12.3f), new Swing(3, 5.4f, 8.2f), new Swing(4, 3.5f, 5.7f)};
    /** Each is several strokes, one over the other: {begins, ends (parts of the swing), inner, outer edge (1 = the point of the blade), after-image}. */
    private static final float[][] LAYERS = {{-0.10f, 1.00f, 0.30f, 1.22f, 1}, {0.00f, 1.00f, 0.52f, 1.16f, 0}, {0.22f, 0.97f, 0.74f, 1.27f, 0}, {0.40f, 0.90f, 0.36f, 0.92f, 0}};
    /** How long a stretch of green, of grey, a cut in the ground stay (ticks). */
    private static final float GREEN = 6.5f, HELD = 9f, GREY = 10f, STAYS = 110f;

    /** Where the point goes through the ground: M1, when it begins and is through, from, to (his right, ahead; blocks). */
    private record Furrow(int m1, float from, float to, double x0, double z0, double x1, double z1) {}

    private static final Furrow[] FURROWS = {new Furrow(0, 5.05f, 5.9f, -0.20, 2.75, -1.45, -0.20), new Furrow(2, 5.95f, 6.6f, -0.30, 2.65, -1.20, 0.70), new Furrow(2, 10.1f, 11.05f, -0.85, -0.55, -0.12, 2.60), new Furrow(3, 7.15f, 8.1f, 1.05, 2.25, 1.90, -1.10)};

    /** (side = level, the way the blade leans out as it goes through the ground) */
    private record Place(Vec3 fist, Vec3 way, Vec3 side, float u, float time) {}

    private static final class Trail {
        Swing swing;
        float len, done, seed, floor;
        float[] sums;
        final List<Place> at = new ArrayList<>();
    }

    /** 0.175: a white stroke of the brush standing in the air where he leapt off. */
    private static final class Brush {
        final List<Vec3> in = new ArrayList<>(), out = new ArrayList<>();
        float born, life, seed, len;
    }

    private static final class Scar {
        final List<Vec3> at = new ArrayList<>(); // (null = the ground breaks off here)
        float born, grow, seed;
        double len;
    }

    private static final class Bit {
        int kind;
        Vec3 pos, vel = Vec3.ZERO, dir;
        float size, wide, seed, born, life, fall, drag = 0.90f, strength = 1;
    }

    /** One of his M1s, as long as its clip runs. */
    private static final class Run {
        CombatAction action;
        float t = -1;
        Vec3 base;
        final Trail[] trails = new Trail[SWINGS.length];
        int cut;
    }

    private static final Map<Integer, Run> RUNS = new HashMap<>();
    private static final List<Trail> TRAILS = new ArrayList<>();
    private static final List<Brush> BRUSHES = new ArrayList<>();
    private static final List<Scar> SCARS = new ArrayList<>();
    private static final List<Bit> BITS = new ArrayList<>();
    private static ShaderInstance shader;
    private static boolean broken;

    private static boolean ready() {
        if (shader != null) return true;
        if (broken) return false;
        try {
            shader = new ShaderInstance(Minecraft.getInstance().getResourceManager(), new ResourceLocation(BGBlades.MOD_ID, "mu_slash"), DefaultVertexFormat.POSITION_TEX_COLOR);
        } catch (Throwable ex) {
            broken = true;
            BGBlades.LOGGER.warn("[bgblades] Muichiro's shader not loaded: {}", ex.toString());
        }
        return shader != null;
    }

    // ================================================================== the blows
    /** One of his M1s begins (AnimationSystem.playAction). */
    public static void onAction(LivingEntity e, CombatAction a) {
        if (!(e.level() instanceof ClientLevel level)) return;
        if (a.isMuichiroM1()) SrM1Fx.start(level, e, a);
        else GojoFx.sound(level, e.position(), SoundEvents.ARMOR_EQUIP_IRON, 0.5f, 1.7f); // (0.174: the dash: out of the scabbard)
        if (!a.isMuichiroM1()) leap(level, e);
        Run r = new Run();
        r.action = a;
        RUNS.put(e.getId(), r);
    }

    /** 0.175, the first frames of the user's video of the dash: behind him a blue ring and its light, blue specks, white strokes of the brush arching over from behind down to where he left the ground. */
    private static void leap(ClientLevel level, LivingEntity e) {
        RandomSource r = level.random;
        float rad = e.getYRot() * Mth.DEG_TO_RAD;
        Vec3 f = new Vec3(-Mth.sin(rad), 0, Mth.cos(rad)), rt = new Vec3(-f.z, 0, f.x), o = e.position();
        bit(HALO, o.subtract(f.scale(0.9)).add(0, 1.05, 0), 2.0f, 6.5f);
        for (int i = 0; i < 34; i++) {
            Bit b = bit(SPECK, o.subtract(f.scale(r.nextDouble() * 2.4)).add(rt.scale(r.nextGaussian() * 0.5)).add(0, 0.1 + 1.8 * r.nextDouble(), 0), 0.014f + 0.020f * r.nextFloat(), 5 + r.nextInt(6));
            b.vel = GojoFx.sph(r, 0.05).add(f.scale(0.04));
        }
        float now = time(Minecraft.getInstance().getFrameTime());
        for (int i = 0; i < 5; i++) {
            // {where it comes down, how long, how high}
            double x1 = 0.25 - 0.42 * i + 0.1 * r.nextGaussian(), len = 1.1 + 0.45 * i, high = 1.7 + 0.25 * i + 0.2 * r.nextDouble(), side = (i % 2 == 0 ? 0.35 : -0.35) + 0.15 * r.nextGaussian(), wide = 0.10 + 0.05 * i;
            Brush b = new Brush();
            b.born = now + 0.15f * i;
            b.life = 5f + 2f * r.nextFloat();
            b.seed = r.nextFloat();
            Vec3 last = null;
            for (int j = 0; j <= 24; j++) {
                double g = Math.PI * j / 24, c = -Math.cos(g), up = Math.pow(Math.sin(g), 0.75);
                Vec3 p = o.add(f.scale(x1 - len * 0.5 + c * len * 0.5)).add(rt.scale(side + 0.12 * c)).add(0, 0.05 + high * up, 0);
                Vec3 n = f.scale(c).add(0, 0.35 + up, 0).normalize().scale(wide);
                b.in.add(p.subtract(n));
                b.out.add(p.add(n));
                if (last != null) b.len += (float) p.distanceTo(last);
                last = p;
            }
            BRUSHES.add(b);
        }
    }

    /** 0.175: the turn of the blade at the end of the dash is a whole one, as in the video: from behind him over his left, high, across the front, along the ground on his right and round behind again
     * (his arm stays in the blow meanwhile); model space, x = how far through it. */
    private static MuichiroBlade.Way round(double x) {
        double g = Math.toRadians(-165 + 335 * x), a = Math.sin(g), b = -Math.cos(g);
        Vec3 in = new Vec3(0.95 * a, 0.80 - 0.23 * a, 0.95 * b - 0.35), out = new Vec3(2.65 * a, 0.80 - 0.64 * a, 2.65 * b - 0.35);
        return new MuichiroBlade.Way(in, out.subtract(in));
    }

    private static MuichiroBlade.Way way(Swing s, float t) {
        return s.m1 == 4 ? round((t - start(s)) / (s.to - start(s))) : MuichiroBlade.at(M1(s.m1), t);
    }

    private static boolean grounded(LivingEntity a) {
        return a.onGround() || !a.level().noCollision(a, a.getBoundingBox().move(0, -0.6, 0));
    }

    /** Tick by tick (SrM1Fx): what is heard, dust and stones; f = towards the target. */
    static void m1(ClientLevel level, LivingEntity a, LivingEntity v, Vec3 f, CombatAction action, int t) {
        Vec3 o = a.position();
        boolean ground = grounded(a);
        switch (action) {
            case MUICHIRO_M1_1 -> {
                if (t == 1) GojoFx.sound(level, o, SoundEvents.ARMOR_EQUIP_IRON, 0.5f, 1.7f); // (out of the scabbard)
                if (t == 4) GojoFx.sound(level, o, ModSounds.SWING_LIGHT.get(), 0.9f, 1.0f);
                if (t == 5 && ground) earth(level, o.add(f.scale(1.3)), 0.7f);
            }
            case MUICHIRO_M1_2 -> {
                if (t == 3) GojoFx.sound(level, o, ModSounds.SWING_LIGHT.get(), 0.9f, 1.2f);
            }
            case MUICHIRO_M1_3 -> {
                if (t == 2) GojoFx.sound(level, o, ModSounds.SWING_LIGHT.get(), 0.85f, 1.25f);
                if (t == 5) GojoFx.sound(level, o, ModSounds.SWING_LIGHT.get(), 0.9f, 1.05f);
                if (t == 6 && ground) earth(level, o.add(f.scale(1.5)), 0.7f);
                if (t == 10) GojoFx.sound(level, o, ModSounds.SWING_HEAVY.get(), 0.8f, 1.2f);
                if (t == 11 && ground) earth(level, o.add(f.scale(1.4)), 0.9f);
                if (t >= 13 && t <= 20 && ground) motes(level.random, o.add(f.scale(0.4)), 3, 1.1);
            }
            default -> {
                if (t == 6) GojoFx.sound(level, o, ModSounds.SWING_HEAVY.get(), 1.0f, 1.0f);
                if (t == 7) {
                    if (ground) earth(level, o.add(f.scale(1.4)), 1.4f);
                    EffectsManager.shakeOnly(o, v != null ? 0.7f : 0.35f, 6);
                }
            }
        }
    }

    /** The blade goes through the ground: light on it, stones, dust, low mist. */
    private static void earth(ClientLevel level, Vec3 p, float k) {
        RandomSource r = level.random;
        Vec3 g = floor(level, p, 1.2, 2);
        if (g == null) return;
        GojoFx.sound(level, g, SoundEvents.STONE_BREAK, 0.7f * k, 0.9f);
        GojoFx.sound(level, g, SoundEvents.GRINDSTONE_USE, 0.12f * k, 1.9f);
        GojoFx.stones(level, g, 9 * k, 0.12);
        Bit b = bit(GLOW, g.add(0, 0.05, 0), 1.25f + 0.55f * k, 5.5f);
        b.strength = Math.min(1, 0.65f + 0.25f * k);
        for (int i = 0; i < 5 * k; i++) {
            Bit m = bit(MIST, g.add(r.nextGaussian() * 0.8, 0.18 + 0.12 * r.nextDouble(), r.nextGaussian() * 0.8), 0.55f + 0.4f * r.nextFloat(), 14 + r.nextInt(10));
            m.vel = new Vec3(r.nextGaussian() * 0.03, 0.008, r.nextGaussian() * 0.03);
        }
        motes(r, g, (int) (9 * k), 1.0);
    }

    private static void motes(RandomSource r, Vec3 g, int n, double wide) {
        for (int i = 0; i < n; i++) {
            Bit m = bit(MOTE, g.add(r.nextGaussian() * wide * 0.6, 0.05 + 0.25 * r.nextDouble(), r.nextGaussian() * wide * 0.6), 0.018f + 0.022f * r.nextFloat(), 14 + r.nextInt(18));
            m.vel = new Vec3(r.nextGaussian() * 0.012, 0.015 + 0.035 * r.nextDouble(), r.nextGaussian() * 0.012);
            m.drag = 0.97f;
        }
    }

    /** Whom he has struck, until when no red of the hurt is drawn on it (0.174, the user's wish: nothing red, nothing orange). */
    private static final Map<Integer, Float> STRUCK = new HashMap<>();

    /** 0.176: a blow the server has told of; it is shown when his blade, as it is drawn here, gets to the target ('at' = tick of his clip). */
    private static final class Coming {
        int owner, target;
        CombatAction action, reaction;
        float at;
        long till;
        Runnable show;
    }

    private static final List<Coming> COMING = new ArrayList<>();
    /** When the blade gets to the target's body, for each blow (reckoned from skins/muichiro_blade.json and where the two stand: do it again if a clip or a distance changes). */
    private static final float[][] TOUCH = {{4.6f}, {3.63f}, {2.93f, 5.53f, 10.9f}, {6.73f}, {3.77f}};

    /** The sound and the spark of the blow (show) wait for the blade; the target's clip begins at the beginning of that tick, and holds the pose it was in till then (BGAnimations.struck). False: show it now. */
    public static boolean await(int owner, int target, CombatAction a, int window, CombatAction reaction, Runnable show) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return false;
        STRUCK.put(target, time(0) + 14);
        float[] touch = TOUCH[MuichiroBlade.index(a)];
        Coming c = new Coming();
        c.owner = owner;
        c.target = target;
        c.action = a;
        c.reaction = reaction != null && reaction.isMuichiroVictim() ? reaction : null;
        c.at = touch[Math.min(window, touch.length - 1)];
        c.till = mc.level.getGameTime() + 10;
        c.show = show;
        COMING.add(c);
        return true;
    }

    /** How long till the blade is there (ticks); 0 = he is not drawn striking any more. */
    private static float left(Minecraft mc, Coming c, float partial) {
        if (mc.level.getGameTime() > c.till || !(mc.level.getEntity(c.owner) instanceof LivingEntity e) || !e.isAlive()) return 0;
        MuichiroBlade.Now n = MuichiroBlade.now(e, partial);
        return n == null || n.action() != c.action ? 0 : Math.max(0, c.at - n.t());
    }

    /** Before anything moves in this tick: a clip begun now shows its first tick (from 0.8 on) in this one. */
    @SubscribeEvent
    public static void onTick(net.minecraftforge.event.TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != net.minecraftforge.event.TickEvent.Phase.START || COMING.isEmpty() || mc.isPaused()) return;
        if (mc.level == null) {
            COMING.clear();
            return;
        }
        for (Coming c : COMING) {
            float left = left(mc, c, 1);
            if (c.reaction == null || left >= 1.02f) continue;
            if (mc.level.getEntity(c.target) instanceof LivingEntity v) dev.bgblades.client.animation.AnimationSystem.playReaction(v, c.reaction, 0.8f + left);
            c.reaction = null;
        }
    }

    @SubscribeEvent
    public static void onFrame(net.minecraftforge.event.TickEvent.RenderTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != net.minecraftforge.event.TickEvent.Phase.START || COMING.isEmpty() || mc.level == null || mc.isPaused()) return;
        List<Coming> now = new ArrayList<>();
        for (Coming c : COMING) if (c.reaction == null && left(mc, c, event.renderTickTime) <= 0) now.add(c);
        COMING.removeAll(now);
        for (Coming c : now) c.show.run();
    }

    /** For the test run's log: his clip and its target's in this picture. */
    public static String sync(LivingEntity a, LivingEntity v, float partial) {
        MuichiroBlade.Now n = MuichiroBlade.now(a, partial);
        var patch = yesman.epicfight.world.capabilities.EpicFightCapabilities.getEntityPatch(v, yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch.class);
        if (n == null || patch == null || patch.getClientAnimator() == null) return null;
        StringBuilder s = new StringBuilder(String.format(java.util.Locale.ROOT, "%s %.2f |", n.action(), n.t()));
        for (var l : patch.getClientAnimator().getAllLayers()) for (CombatAction c : CombatAction.values())
            if (c.isMuichiroVictim() && !l.isOff() && l.animationPlayer.getRealAnimation() == dev.bgblades.animation.BGAnimations.get(c))
                s.append(String.format(java.util.Locale.ROOT, " %s %.2f%s", c, 20 * Mth.lerp(partial, l.animationPlayer.getPrevElapsedTime(), l.animationPlayer.getElapsedTime()), l.animationPlayer.getAnimation().get() instanceof yesman.epicfight.api.animation.types.LinkAnimation ? " link" : ""));
        return s.append(String.format(java.util.Locale.ROOT, " | coming=%d away=%.2f", COMING.size(), v.getPosition(partial).distanceTo(a.getPosition(partial)))).toString();
    }

    /** Whom his fourth has thrown, until when its fall is his: see fell. */
    private static final Map<Integer, Float> THROWN = new HashMap<>();

    /** A body comes down: if his fourth threw it, dust and crumbs of the ground (the common crash has blood and glowing cracks: red and orange). */
    static boolean fell(ClientLevel level, Entity v) {
        Float till = THROWN.remove(v.getId());
        if (till == null || till < time(0) || till > time(0) + 100) return false;
        RandomSource r = level.random;
        Vec3 c = v.position();
        for (int i = 0; i < 18; i++) {
            double g = (i + r.nextDouble()) * Math.PI * 2 / 18;
            Vec3 o = new Vec3(Math.cos(g), 0, Math.sin(g));
            GojoFx.puff(r, c.add(o.scale(0.5)).add(0, 0.12, 0), o.scale(0.13).add(0, 0.015, 0), 0.6f, 10 + r.nextInt(6), 0.5f);
        }
        GojoFx.stones(level, c, 22, 0.20);
        GojoFx.sound(level, c, ModSounds.LAND_HEAVY.get(), 0.9f, 0.85f);
        EffectsManager.shakeOnly(c, 0.4f, 5);
        return true;
    }

    static void unred(ClientLevel level) {
        if (STRUCK.isEmpty()) return;
        STRUCK.values().removeIf(t -> t < time(0) || t > time(0) + 40);
        for (int id : STRUCK.keySet()) if (level.getEntity(id) instanceof LivingEntity v) v.hurtTime = 0;
    }

    /** A blow of his landed (HitMsg): 0.174 (the user's wish, in place of the orange star, the long lines and the crossed flash): a small yellow spark, a few short lines and crumbs of light. */
    static void landed(ClientLevel level, Entity attacker, Entity target, Vec3 at, CombatAction a) {
        RandomSource r = level.random;
        Vec3 f = (target == null ? at : target.position()).subtract(attacker == null ? at : attacker.position()).multiply(1, 0, 1);
        f = f.lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : f.normalize();
        boolean last = a == CombatAction.MUICHIRO_M1_4, dash = a == CombatAction.MUICHIRO_DASH_SLASH;
        if (target != null) STRUCK.put(target.getId(), time(0) + 12);
        if (target != null && last) THROWN.put(target.getId(), time(0) + 60);
        Vec3 rt = new Vec3(-f.z, 0, f.x), p = target == null ? at : target.position().add(0, target.getBbHeight() * 0.56, 0).subtract(f.scale(target.getBbWidth() * 0.5 + 0.08));
        // (before his own eyes it would be too big)
        Minecraft mc = Minecraft.getInstance();
        boolean own = attacker != null && attacker == mc.getCameraEntity() && mc.options.getCameraType().isFirstPerson();
        float s = own ? 0.6f : 1;
        bit(STAR, own ? p.add(f.scale(0.2)) : p, s * (last ? 0.42f : 0.30f), last ? 5f : 4f);
        for (int i = 0; i < (last ? 7 : 4); i++) {
            Vec3 d = rt.scale(r.nextGaussian()).add(0, r.nextGaussian() * 0.8 + 0.3, 0).add(f.scale(0.3 * r.nextGaussian())).normalize();
            Bit l = bit(LINE, p.add(d.scale(0.12)), s * (0.35f + 0.35f * r.nextFloat()), 3.5f + 2 * r.nextFloat());
            l.dir = d;
            l.wide = s * (0.010f + 0.008f * r.nextFloat());
        }
        for (int i = 0; i < (last ? 16 : 9); i++) {
            Bit e = bit(EMBER, p, s * (0.010f + 0.012f * r.nextFloat()), 6 + r.nextInt(7));
            e.vel = GojoFx.sph(r, last ? 0.20 : 0.14).add(0, 0.05, 0);
            e.drag = 0.86f;
            e.fall = 0.006f;
        }
        if (last && target != null) {
            // green left on its clothes
            for (int i = 0; i < 26; i++) {
                Bit m = bit(MOTE, target.position().add(r.nextGaussian() * 0.25, 0.1 + r.nextDouble() * 1.0, r.nextGaussian() * 0.25), 0.018f + 0.020f * r.nextFloat(), 14 + r.nextInt(16));
                m.vel = f.scale(0.05).add(0, 0.006, 0);
                m.drag = 0.95f;
            }
        }
        EffectsManager.shakeOnly(at, last || dash ? 0.65f : 0.32f, last ? 6 : 4);
        GojoFx.sound(level, at, SoundEvents.PLAYER_ATTACK_STRONG, 0.9f, last ? 0.75f : 1.05f);
        GojoFx.sound(level, at, SoundEvents.PLAYER_ATTACK_CRIT, 0.5f, last ? 0.7f : 1.0f);
    }

    private static Bit bit(int kind, Vec3 at, float size, float life) {
        Bit b = new Bit();
        b.kind = kind;
        b.pos = at;
        b.size = size;
        b.life = life;
        b.seed = (float) Math.random();
        b.born = time(Minecraft.getInstance().getFrameTime());
        if (BITS.size() < 1200) BITS.add(b);
        return b;
    }

    private static float time(float partial) {
        return GojoFx.real() + partial;
    }

    // ================================================================== the way of the blade
    private static Trail trail(Swing s, LivingEntity e) {
        Trail t = new Trail();
        t.swing = s;
        t.seed = (float) Math.random();
        t.done = start(s);
        t.floor = grounded(e) ? (float) e.getY() + 0.05f : -1e6f;
        // how far the point has gone, step by step: the strokes are measured along it
        int n = 40;
        t.sums = new float[n + 1];
        Vec3 last = null;
        for (int i = 0; i <= n; i++) {
            MuichiroBlade.Way w = way(s, Mth.lerp(i / (float) n, start(s), s.to));
            if (w == null) return null;
            Vec3 p = w.fist().add(w.way());
            t.sums[i] = i == 0 ? 0 : t.sums[i - 1] + (float) p.distanceTo(last);
            last = p;
        }
        t.len = t.sums[n];
        return t;
    }

    private static CombatAction M1(int i) {
        return i == 0 ? CombatAction.MUICHIRO_M1_1 : i == 1 ? CombatAction.MUICHIRO_M1_2 : i == 2 ? CombatAction.MUICHIRO_M1_3 : i == 3 ? CombatAction.MUICHIRO_M1_4 : CombatAction.MUICHIRO_DASH_SLASH;
    }

    /** (the after-image begins a little before the green) */
    private static float start(Swing s) {
        return s.from + LAYERS[0][0] * (s.to - s.from);
    }

    private static void follow(ClientLevel level, LivingEntity e, Run r, float partial, float time) {
        MuichiroBlade.Now now = MuichiroBlade.now(e, partial);
        UnaryOperator<Vec3> frame = now == null || now.action() != r.action ? null : MuichiroBlade.frame(e, partial);
        if (frame == null || now.t() < r.t) return;
        Vec3 base = frame.apply(Vec3.ZERO);
        float before = r.t, t = now.t();
        int m1 = MuichiroBlade.index(r.action);
        for (int i = 0; i < SWINGS.length; i++) {
            Swing s = SWINGS[i];
            if (s.m1 != m1 || t < start(s) || r.trails[i] != null && r.trails[i].done >= s.to) continue;
            Trail w = r.trails[i];
            if (w == null) {
                w = r.trails[i] = trail(s, e);
                if (w == null) return;
                TRAILS.add(w);
                if (m1 == 4) {
                    // (stones and grey dust all round the two, the ground breaks up under the blow)
                    GojoFx.sound(level, e.position(), ModSounds.SWING_HEAVY.get(), 1f, 1.1f);
                    Vec3 g = floor(level, frame.apply(new Vec3(0, 0.3, -1.0)), 1, 2);
                    if (g != null) {
                        GojoFx.stones(level, g, 26, 0.17);
                        GojoFx.stones(level, frame.apply(new Vec3(0.3, 0.05, 0.6)), 14, 0.12);
                        GojoFx.sound(level, g, SoundEvents.STONE_BREAK, 0.8f, 0.8f);
                        for (int j = 0; j < 9; j++) {
                            Bit m = bit(MIST, g.add(level.random.nextGaussian() * 1.1, 0.2, level.random.nextGaussian() * 1.1), 0.6f + 0.5f * level.random.nextFloat(), 14 + level.random.nextInt(8));
                            m.vel = new Vec3(level.random.nextGaussian() * 0.03, 0.008, level.random.nextGaussian() * 0.03);
                        }
                    }
                }
                w.done -= 0.07f;
            }
            for (float x = w.done + 0.07f; x <= Math.min(t, s.to) + 1e-3f; x += 0.07f) {
                MuichiroBlade.Way at = way(s, x);
                // (he moves on between two pictures)
                Vec3 off = r.base == null || t - before < 1e-3f ? Vec3.ZERO : r.base.subtract(base).scale(Mth.clamp((t - x) / (t - before), 0, 1));
                Vec3 fist = frame.apply(at.fist()), way = frame.apply(at.fist().add(at.way())).subtract(fist);
                float u = Mth.clamp((x - start(s)) / (s.to - start(s)), 0, 1) * (w.sums.length - 1);
                int k = Math.min((int) u, w.sums.length - 2);
                w.at.add(new Place(fist.add(off), way, frame.apply(new Vec3(m1 >= 3 ? 1 : -1, 0, 0)).subtract(base), Mth.lerp(u - k, w.sums[k], w.sums[k + 1]), time - (t - x)));
                w.done = x;
            }
            if (w.done + 0.07f > s.to) w.done = s.to;
        }
        for (int i = 0; i < FURROWS.length; i++) {
            Furrow c = FURROWS[i];
            if (c.m1 != m1 || t < c.from || (r.cut & 1 << i) != 0) continue;
            r.cut |= 1 << i;
            if (t < c.to + 3 && grounded(e)) furrow(level, frame, c, time);
        }
        if (m1 == 4 && t >= 6.4f && (r.cut & 1 << 20) == 0) {
            r.cut |= 1 << 20;
            GojoFx.sound(level, e.position(), ModSounds.SWING_LIGHT.get(), 0.7f, 1.3f); // (the arm whips up behind him)
        }
        r.t = t;
        r.base = base;
    }

    // ================================================================== the cuts in the ground
    /** The top of the ground there, or null: a hole, or a wall. */
    private static Vec3 floor(ClientLevel level, Vec3 p, double up, double down) {
        BlockHitResult hit = level.clip(new ClipContext(p.add(0, up, 0), p.add(0, -down, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, null));
        return hit.getType() == HitResult.Type.MISS || hit.isInside() || hit.getDirection() != net.minecraft.core.Direction.UP ? null : hit.getLocation();
    }

    private static void furrow(ClientLevel level, UnaryOperator<Vec3> frame, Furrow c, float time) {
        RandomSource r = level.random;
        Vec3 a = frame.apply(new Vec3(c.x0, 0, -c.z0)), b = frame.apply(new Vec3(c.x1, 0, -c.z1));
        // (never twice the very same)
        a = a.add(r.nextGaussian() * 0.05, 0, r.nextGaussian() * 0.05);
        b = b.add(r.nextGaussian() * 0.05, 0, r.nextGaussian() * 0.05);
        Scar s = new Scar();
        s.born = time;
        s.grow = c.to - c.from;
        s.seed = r.nextFloat();
        s.len = a.distanceTo(b);
        int n = (int) Math.ceil(s.len / 0.08);
        for (int i = 0; i <= n; i++) {
            Vec3 g = floor(level, a.lerp(b, i / (double) n), 0.7, 1.1);
            s.at.add(g == null ? null : g.add(0, 0.012, 0));
        }
        SCARS.add(s);
        if (SCARS.size() > 48) SCARS.remove(0);
    }

    /** What rises from a cut while it is fresh: green motes, small white dashes. */
    private static void rising(ClientLevel level, Scar s, float age) {
        RandomSource r = level.random;
        if (r.nextFloat() > (age < 12 ? 0.85f : 0.40f * (1 - age / STAYS))) return;
        double u = Math.pow(r.nextDouble(), 0.6);
        Vec3 p = s.at.get((int) (u * (s.at.size() - 1)));
        if (p == null) return;
        p = p.add(r.nextGaussian() * 0.07, 0.02, r.nextGaussian() * 0.07);
        if (r.nextInt(4) == 0) {
            Bit d = bit(DASH, p.add(0, 0.05 + 0.4 * r.nextDouble(), 0), 0.07f + 0.09f * r.nextFloat(), 8 + r.nextInt(8));
            double g = r.nextDouble() * Math.PI * 2;
            d.dir = new Vec3(Math.cos(g), 0.15, Math.sin(g)).normalize();
            d.wide = 0.007f;
            d.vel = new Vec3(0, 0.010, 0);
        } else {
            Bit m = bit(MOTE, p, 0.012f + 0.018f * r.nextFloat(), 18 + r.nextInt(18));
            m.vel = new Vec3(r.nextGaussian() * 0.006, 0.014 + 0.026 * r.nextDouble(), r.nextGaussian() * 0.006);
            m.drag = 0.985f;
        }
    }

    // ================================================================== drawing
    private static long ticked = Long.MIN_VALUE;

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            clear();
            return;
        }
        // (0.175: read as soon as there is one of him about: at his first blow the picture stood still for a moment)
        if (shader == null && !broken) for (var p : mc.level.players()) if (dev.bgblades.client.ClientCharacters.of(p) == dev.bgblades.combat.CharacterType.MUICHIRO && ready()) break;
        float partial = event.getPartialTick(), time = time(partial);
        Iterator<Map.Entry<Integer, Run>> it = RUNS.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Integer, Run> r = it.next();
            if (mc.level.getEntity(r.getKey()) instanceof LivingEntity e && e.isAlive() && r.getValue().t < 26) follow(mc.level, e, r.getValue(), partial, time);
            else it.remove();
        }
        SCARS.removeIf(s -> time - s.born > STAYS || s.born - time > 2);
        BRUSHES.removeIf(b -> time - b.born > b.life || b.born - time > 3);
        BITS.removeIf(b -> time - b.born > b.life || b.born - time > 2);
        TRAILS.removeIf(t -> !t.at.isEmpty() && (time - t.at.get(t.at.size() - 1).time > GREY || t.at.get(0).time - time > 5));
        if (ticked != (long) GojoFx.real()) {
            ticked = (long) GojoFx.real();
            for (Scar s : SCARS) if (time - s.born > s.grow) rising(mc.level, s, time - s.born);
        }
        if (TRAILS.isEmpty() && SCARS.isEmpty() && BITS.isEmpty() && BRUSHES.isEmpty()) return;
        if (!ready()) {
            clear();
            return;
        }
        Vec3 cam = event.getCamera().getPosition();
        Matrix4f m = event.getPoseStack().last().pose();
        BufferBuilder out = Tesselator.getInstance().getBuilder();
        out.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        for (Scar s : SCARS) scar(out, m, cam, s, time);
        for (int k : new int[]{GLOW, MIST, HALO}) for (Bit b : BITS) if (b.kind == k) draw(out, m, cam, b, time);
        for (Brush b : BRUSHES) brush(out, m, cam, b, time);
        for (Trail t : TRAILS) stroke(out, m, cam, t, 0, time);
        for (Trail t : TRAILS) for (int i = 1; i < LAYERS.length; i++) stroke(out, m, cam, t, i, time);
        for (int k : new int[]{SPECK, DASH, MOTE, LINE, EMBER, STAR}) for (Bit b : BITS) if (b.kind == k) draw(out, m, cam, b, time);
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(() -> shader);
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        shader.safeGetUniform("Ult").set(time % 4096f, 0f, 0f, 0f);
        BufferUploader.drawWithShader(out.end());
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
    }

    private static void corner(BufferBuilder out, Matrix4f m, Vec3 p, float u, float v, float seed, float k, int kind, float al) {
        out.vertex(m, (float) p.x, (float) p.y, (float) p.z).uv(u, v).color(Mth.clamp(seed, 0f, 1f), Mth.clamp(k, 0f, 1f), kind / 16f, Mth.clamp(al, 0f, 1f)).endVertex();
    }

    /** Fades before it reaches the eye. */
    private static float near(Vec3 p) {
        return (float) Mth.clamp((p.length() - 0.45) / 0.8, 0, 1);
    }

    private static void brush(BufferBuilder out, Matrix4f m, Vec3 cam, Brush b, float time) {
        float age = time - b.born, k = Mth.clamp(age / b.life, 0, 1), wrap = 2 * Math.max(1, Math.round(b.len * 4));
        if (age < 0) return;
        int n = b.in.size() - 1, shown = Math.min(n, 1 + (int) (n * age / 1.1f));
        for (int i = 0; i < shown; i++) {
            // (pointed at its head while it is still being drawn)
            double g = shown == n ? 1 : Math.min(1, (shown - i) / 6.0), h = shown == n ? 1 : Math.min(1, (shown - i - 1) / 6.0);
            Vec3 mid = b.in.get(i).lerp(b.out.get(i), 0.5), end = b.in.get(i + 1).lerp(b.out.get(i + 1), 0.5);
            Vec3 a = mid.lerp(b.in.get(i), g).subtract(cam), c = mid.lerp(b.out.get(i), g).subtract(cam), d = end.lerp(b.out.get(i + 1), h).subtract(cam), e = end.lerp(b.in.get(i + 1), h).subtract(cam);
            float u0 = i / (float) n, u1 = (i + 1) / (float) n;
            corner(out, m, a, u0, wrap + 0.001f, b.seed, k, BRUSH, near(a));
            corner(out, m, c, u0, wrap + 0.999f, b.seed, k, BRUSH, near(c));
            corner(out, m, d, u1, wrap + 0.999f, b.seed, k, BRUSH, near(d));
            corner(out, m, e, u1, wrap + 0.001f, b.seed, k, BRUSH, near(e));
        }
    }

    private static void stroke(BufferBuilder out, Matrix4f m, Vec3 cam, Trail t, int layer, float time) {
        float[] l = LAYERS[layer];
        Swing s = t.swing;
        float span = s.to - start(s), life = l[4] > 0 ? GREY : s.m1 == 4 ? HELD : GREEN;
        int kind = layer == 0 ? GHOST : s.m1 == 4 ? HOT : STROKE;
        // where this stroke begins and ends along the way of the point
        float a = sum(t, (s.from + l[0] * (s.to - s.from) - start(s)) / span), b = sum(t, (s.from + l[1] * (s.to - s.from) - start(s)) / span), len = b - a;
        float wrap = 2 * Math.max(1, Math.round(len * 4)), seed = (t.seed + layer * 0.31f) % 1f;
        Vec3 p0 = null, q0 = null;
        float u0 = 0, k0 = 0;
        for (Place p : t.at) {
            float u = (p.u - a) / len;
            if (u < 0 || u > 1) {
                p0 = null;
                continue;
            }
            float k = Mth.clamp((time - p.time) / life, 0, 1);
            Vec3 in = above(p.fist.add(p.way.scale(l[2])), p.side, t.floor + 0.01f * layer).subtract(cam), ou = above(p.fist.add(p.way.scale(l[3])), p.side, t.floor + 0.01f * layer).subtract(cam);
            if (p0 != null && k0 < 1) {
                corner(out, m, p0, u0, wrap + 0.001f, seed, k0, kind, near(p0));
                corner(out, m, q0, u0, wrap + 0.999f, seed, k0, kind, near(q0));
                corner(out, m, ou, u, wrap + 0.999f, seed, k, kind, near(ou));
                corner(out, m, in, u, wrap + 0.001f, seed, k, kind, near(in));
            }
            p0 = in;
            q0 = ou;
            u0 = u;
            k0 = k;
        }
    }

    private static float sum(Trail t, float part) {
        float u = Mth.clamp(part, 0, 1) * (t.sums.length - 1);
        int k = Math.min((int) u, t.sums.length - 2);
        return Mth.lerp(u - k, t.sums[k], t.sums[k + 1]);
    }

    /** The blade goes into the ground: its light bends smoothly along it instead, out to the side. */
    private static Vec3 above(Vec3 p, Vec3 side, float floor) {
        double h = (p.y - floor) / 0.16;
        if (h > 6) return p;
        double up = 0.16 * Math.log1p(Math.exp(h)), deep = up - (p.y - floor);
        return new Vec3(p.x, floor + up, p.z).add(side.scale(deep * 0.55));
    }

    private static void scar(BufferBuilder out, Matrix4f m, Vec3 cam, Scar s, float time) {
        float age = Math.max(0, time - s.born), k = age / STAYS, shown = Mth.clamp(age / s.grow, 0, 1);
        int n = s.at.size() - 1;
        Vec3 a = null, b = null;
        for (Vec3 p : s.at) if (p != null) {
            if (a == null) a = p;
            b = p;
        }
        if (a == null || a.distanceToSqr(b) < 0.01) return;
        Vec3 d = b.subtract(a).multiply(1, 0, 1).normalize(), side = new Vec3(-d.z, 0, d.x).scale(0.17);
        for (int i = 0; i < n * shown; i++) {
            Vec3 p = s.at.get(i), q = s.at.get(i + 1);
            if (p == null || q == null || Math.abs(p.y - q.y) > 0.3) continue;
            // (off the ground a little more the further away it is seen from: the two would flicker)
            double up = Math.min(0.05, p.distanceTo(cam) * 0.0012);
            p = p.add(0, up, 0).subtract(cam);
            q = q.add(0, up, 0).subtract(cam);
            float t0 = Math.max(0.004f, i / (float) n), t1 = (i + 1) / (float) n, u0 = (float) (t0 * s.len), u1 = (float) (t1 * s.len);
            corner(out, m, p.subtract(side), u0, 0, s.seed, k, CUT, t0);
            corner(out, m, p.add(side), u0, 1, s.seed, k, CUT, t0);
            corner(out, m, q.add(side), u1, 1, s.seed, k, CUT, t1);
            corner(out, m, q.subtract(side), u1, 0, s.seed, k, CUT, t1);
        }
    }

    private static void draw(BufferBuilder out, Matrix4f m, Vec3 cam, Bit b, float time) {
        float age = Math.max(0, time - b.born), k = age / b.life;
        // (how far something slowed down by the air has come)
        double far = b.drag >= 0.999f ? age : (1 - Math.pow(b.drag, age)) / (1 - b.drag);
        Vec3 p = b.pos.add(b.vel.scale(far)).add(0, -0.5 * b.fall * age * age, 0).subtract(cam), view = p.normalize();
        float al = b.strength * near(p);
        if (al <= 0) return;
        if (b.kind == GLOW) {
            quad(out, m, p, new Vec3(b.size, 0, 0), new Vec3(0, 0, b.size), 1, 1, b, k, al);
            return;
        }
        if (b.kind == LINE || b.kind == DASH) {
            // a line shoots out, then its beginning runs after its end
            double head = b.kind == DASH ? b.size : b.size * (1 - Math.pow(1 - k, 4)) + 0.25, tail = b.kind == DASH ? 0 : head * Mth.clamp((k - 0.12) / 0.88, 0, 1) * 0.92;
            Vec3 x = p.add(b.dir.scale(tail)), y = p.add(b.dir.scale(head)), side = b.dir.cross(view);
            if (side.lengthSqr() < 1e-4) return;
            side = side.normalize().scale(b.wide);
            corner(out, m, x.subtract(side), 0, 0, b.seed, k, b.kind, al);
            corner(out, m, x.add(side), 0, 1, b.seed, k, b.kind, al);
            corner(out, m, y.add(side), 1, 1, b.seed, k, b.kind, al);
            corner(out, m, y.subtract(side), 1, 0, b.seed, k, b.kind, al);
            return;
        }
        Vec3 x = Math.abs(view.y) < 0.98 ? view.cross(UP).normalize() : new Vec3(1, 0, 0), y = x.cross(view).normalize();
        if (b.kind == STAR) p = p.subtract(view.scale(0.30));
        double s = b.kind == MIST ? b.size * (0.8 + 0.7 * k) : b.size;
        quad(out, m, p, x.scale(s), y.scale(s), 1, 1, b, k, al);
    }

    private static void quad(BufferBuilder out, Matrix4f m, Vec3 p, Vec3 x, Vec3 y, float u, float v, Bit b, float k, float al) {
        corner(out, m, p.subtract(x).subtract(y), -u, -v, b.seed, k, b.kind, al);
        corner(out, m, p.add(x).subtract(y), u, -v, b.seed, k, b.kind, al);
        corner(out, m, p.add(x).add(y), u, v, b.seed, k, b.kind, al);
        corner(out, m, p.subtract(x).add(y), -u, v, b.seed, k, b.kind, al);
    }

    public static void clear() {
        RUNS.clear();
        TRAILS.clear();
        SCARS.clear();
        BITS.clear();
        BRUSHES.clear();
        STRUCK.clear();
        COMING.clear();
        THROWN.clear();
    }

    /** For the test run's log. */
    public static String debug() {
        return "trails=" + TRAILS.size() + " scars=" + SCARS.size() + " bits=" + BITS.size() + (broken ? " SHADER BROKEN" : "");
    }
}
