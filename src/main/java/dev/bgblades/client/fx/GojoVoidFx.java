package dev.bgblades.client.fx;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;
import com.mojang.math.Axis;
import dev.bgblades.BGBlades;
import dev.bgblades.client.CamLock;
import dev.bgblades.network.NetworkManager;
import dev.bgblades.registry.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderHighlightEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.client.event.sound.PlaySoundEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL11;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static dev.bgblades.combat.GojoVoidSystem.*;

/**
 * 0.146, the pictures made anew in 0.150, sharper in 0.151: the pictures and the sounds of Gojo's domain (combat/GojoVoidSystem: the ticks), after the user's three videos.
 * <ul>
 * <li>the strip across the screen of whoever is near (shader gojo_strip, Gojo himself drawn into it);</li>
 * <li>the white half sphere (gojo_domain), its cracks where it is struck, its pieces when it breaks;</li>
 * <li>the film for those inside: Gojo from the chest up, the glint in his left eye; the user's second video (gojo_film) with one of those inside
 * in it, everyone their own self; his head that bows; white;</li>
 * <li>the void inside (gojo_void), rings on the water under whoever walks or lands, formulas that run down into the heads of those held there.</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, value = Dist.CLIENT)
public final class GojoVoidFx {
    private static final Vec3 UP = new Vec3(0, 1, 0);
    private static final ResourceLocation WORDS = new ResourceLocation(BGBlades.MOD_ID, "textures/gui/gojo_domain_words.png");
    /** How long the second sound is (then 0.3 s of nothing), the film's angle, how long a crack lasts, a ring on the water, the pieces. */
    private static final int SPOKEN = 41;
    private static final float FOV = 40;
    private static final int CRACKED = 70, RING = 34, FLIES = 46;

    private static final class Run {
        final int owner;
        final Vec3 at, fwd;
        final float yaw;
        int t;
        int broken = -1;
        /** This player was near enough to see the strip; the wall has passed over them; they are one of those inside. */
        boolean strip, caught, inside;
        final Set<Integer> victims = new HashSet<>();
        final Map<Integer, Float> faces = new HashMap<>();
        int chosen = -1;
        float pitch, myYaw, myPitch;
        final List<Crack> cracks = new ArrayList<>();
        final List<double[]> rings = new ArrayList<>();
        final Map<Integer, double[]> steps = new HashMap<>();
        boolean voidSeen;
        /** What stood there before (0.151), and when this player was told to be inside (-1 = not). */
        VoidGhosts ghosts;
        int told = -1;
        /** Where this player is held. */
        Vec3 pin;

        Run(int owner, Vec3 at, float yaw, int t) {
            this.owner = owner;
            this.at = at;
            this.yaw = yaw;
            this.t = t;
            fwd = Vec3.directionFromRotation(0, yaw);
        }

        boolean stands() {
            return broken < 0;
        }
    }

    private static final Map<Integer, Run> ALL = new HashMap<>();
    private static boolean used;
    private static float rain = -1;
    private static int warm;

    private GojoVoidFx() {}

    // ================================================================== who, when
    public static boolean used() {
        return used;
    }

    /** This player can do nothing at all: in the film, or held in the void. */
    public static boolean stuck(Entity e) {
        for (Run c : ALL.values()) if (c.stands() ? c.owner == e.getId() ? c.t < OPEN : c.t >= BLACK && c.victims.contains(e.getId()) : c.t < c.broken + WAKE && c.victims.contains(e.getId())) return true;
        return false;
    }

    /** The domain this player is in. */
    private static Run mine() {
        for (Run c : ALL.values()) if (c.stands() && c.inside) return c;
        return null;
    }

    /** 0.189: this place is inside a domain that stands (GojoVoidSystem.holds). */
    static boolean holds(Vec3 p) {
        for (Run c : ALL.values()) if (c.stands() && c.t >= BLACK && p.distanceTo(c.at) <= RADIUS + 1) return true;
        return false;
    }

    /** 0.197: the wall of a domain holds back the spheres (GojoVoidSystem.kept). */
    static Vec3 kept(Vec3 from, Vec3 p, double r) {
        for (Run c : ALL.values()) if (c.stands() && c.t >= BLACK) p = dev.bgblades.combat.GojoVoidSystem.keep(c.at, from, p, r);
        return p;
    }

    /** 0.197: the wall of a domain is between the player and this place: nothing of what is there can be seen. */
    static boolean parted(Vec3 p) {
        var me = Minecraft.getInstance().player;
        return me != null && !ALL.isEmpty() && holds(me.getEyePosition()) != holds(p);
    }

    /** 0.151: under the water there is no ground for whoever sees the inside: no stones, no broken blocks, nothing in the colour of the grass that is hidden there. */
    static boolean onWater(Vec3 p) {
        if (ALL.isEmpty()) return false;
        Run c = mine();
        return c != null && p.distanceTo(c.at) < RADIUS + 3;
    }

    private static java.lang.reflect.Field particles;
    private static int swept;
    private static boolean unswept;

    /**
     * Bits of blocks thrown up by a body that strikes the ground or by feet (every move's, Epic Fight's, the game's own): gone before they are drawn once.
     * New ones come among the others in the particles' tick, which is over when this runs.
     */
    @SuppressWarnings("unchecked")
    private static void sweep(Minecraft mc) {
        if (mine() == null) return;
        try {
            if (particles == null) particles = net.minecraftforge.fml.util.ObfuscationReflectionHelper.findField(net.minecraft.client.particle.ParticleEngine.class, "f_107289_");
            var all = (Map<net.minecraft.client.particle.ParticleRenderType, java.util.Queue<net.minecraft.client.particle.Particle>>) particles.get(mc.particleEngine);
            var bits = all.get(net.minecraft.client.particle.ParticleRenderType.TERRAIN_SHEET);
            if (bits != null) bits.removeIf(b -> {
                if (!(b instanceof net.minecraft.client.particle.TerrainParticle) || !onWater(b.getPos())) return false;
                swept++;
                return true;
            });
        } catch (Exception ex) {
            if (!unswept) BGBlades.LOGGER.warn("[bgblades] bits of blocks not swept: {}", ex.toString());
            unswept = true;
        }
    }

    private static Run filming() {
        if (ALL.isEmpty() || !CamLock.filming()) return null;
        Run c = mine();
        return c != null && c.t >= BLACK && c.t < OPEN ? c : null;
    }

    /** Nothing of Epic Fight's round the target. */
    static boolean shown() {
        return !ALL.isEmpty() && filming() != null;
    }

    static boolean wantsFace(int id) {
        Run c = ALL.get(id);
        return c != null && c.t >= VOICE - 4 && c.t < FILM;
    }

    /** The light of the void on whoever is in it. */
    public static final float[] LIGHT = {0.60f, 0.76f, 0.90f};

    /** Gojo in the light of the void (the others: lit). */
    public static boolean pale(LivingEntity e) {
        Run c = ALL.isEmpty() ? null : ALL.get(e.getId());
        return c != null && c.stands() && c.t >= BOW && c.inside && !drawing;
    }

    public static void onMessage(NetworkManager.VoidMsg m) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        Run c = ALL.get(m.owner());
        int me = mc.player.getId();
        switch (m.what()) {
            case START -> {
                c = new Run(m.owner(), m.at(), m.yaw(), m.t());
                ALL.put(m.owner(), c);
                c.strip = m.t() < 5 && mc.player.position().distanceTo(m.at()) <= SEEN;
                c.pitch = mc.player.getXRot();
                if (m.owner() == me) used = true;
                GojoCounterFx.FACES.remove(m.owner());
                for (Shade s : Shade.values()) s.ready();
                if (m.t() < 5 && mc.player.position().distanceTo(m.at()) < 64) c.ghosts = new VoidGhosts(mc.level, m.at(), RADIUS);
                if (c.strip) sound(ModSounds.GOJO_DOMAIN.get(), c, 0, GROW);
            }
            case INSIDE -> {
                if (c == null) return;
                // (a client that has fallen behind catches up: it is black now)
                c.t = Math.max(c.t, m.t());
                c.victims.clear();
                for (int i = 1; i < m.ids().length; i++) c.victims.add(m.ids()[i]);
                c.chosen = m.ids()[0];
                boolean was = c.inside;
                c.inside = m.owner() == me || c.victims.contains(me);
                // (everyone in there sees themselves)
                if (c.victims.contains(me)) c.chosen = me;
                if (c.inside && !was) enter(mc, c);
            }
            case BREAK -> {
                if (c != null) shatter(mc, c);
            }
            default -> {
                if (c == null) return;
                Vec3 d = m.at().subtract(c.at).normalize();
                c.cracks.add(new Crack(d, c.t, 2.4 + 1.6 * mc.level.random.nextDouble(), mc.level.random.nextInt()));
                GojoFx.sound(mc.level, m.at(), SoundEvents.GLASS_BREAK, 1.2f, 0.7f + 0.3f * mc.level.random.nextFloat());
                GojoFx.sound(mc.level, m.at(), SoundEvents.AMETHYST_BLOCK_HIT, 1.0f, 0.6f);
            }
        }
    }

    /** The wall is whole and this player is inside: black, and from it into the film. */
    private static void enter(Minecraft mc, Run c) {
        boolean own = mc.player.getId() == c.owner;
        c.told = c.t;
        c.myYaw = own ? c.yaw : c.t < OPEN ? towards(c.at, mc.player.position(), mc.player.getYRot()) : mc.player.getYRot();
        c.myPitch = own ? c.pitch : c.t < OPEN ? 0 : mc.player.getXRot();
        AkazaFx.look(c.myYaw, c.myPitch);
        hold(mc, c);
        if (mc.screen instanceof AbstractContainerScreen<?>) mc.player.closeContainer();
        if (c.t < OPEN - 5) {
            Run run = c;
            CamLock.stop(mc);
            CamLock.film(mc, partial -> camera(mc, run, partial), OPEN - c.t + 6);
        }
    }

    private static void hold(Minecraft mc, Run c) {
        if (c.t < OPEN) AkazaFx.busy(c.owner, 2);
        // (0.154: after the film they look about as they like: only the body stays as it is, stand())
        if (c.t >= BLACK && c.t < OPEN) for (int id : c.victims) AkazaFx.hold(id, 2);
        if (c.inside && c.t < OPEN) AkazaFx.look(c.myYaw, c.myPitch);
    }

    private static void shatter(Minecraft mc, Run c) {
        if (!c.stands()) return;
        c.broken = c.t;
        if (c.ghosts != null) c.ghosts.hide();
        c.ghosts = null;
        boolean in = c.inside;
        AkazaFx.free(c.owner);
        for (int id : c.victims) AkazaFx.free(id);
        if (in && CamLock.filming()) CamLock.stop(mc);
        if (in) mc.getEntityRenderDispatcher().setRenderShadow(mc.options.entityShadows().get());
        for (Track s : TRACKS) if (s.run == c) s.fade();
        c.inside = false;
        c.voidSeen = in && c.t >= OPEN;
        if (c.t < GROW) { // (struck out of it: the clip of what struck him is already there, if there is one)
            if (mc.level.getEntity(c.owner) instanceof LivingEntity a && dev.bgblades.client.animation.AnimationSystem.current(a) == dev.bgblades.combat.CombatAction.GOJO_U1) dev.bgblades.client.animation.AnimationSystem.stopAction(a);
            return;
        }
        for (int i = 0; i < 3; i++) GojoFx.sound(mc.level, in ? mc.player.position() : c.at.add(0, 6, 0), SoundEvents.GLASS_BREAK, 3f, 0.5f + 0.22f * i);
        GojoFx.sound(mc.level, in ? mc.player.position() : c.at, SoundEvents.GENERIC_EXPLODE, 1.2f, 1.6f);
        EffectsManager.shakeOnly(in ? mc.player.position() : c.at, 0.8f, 10);
    }

    // ================================================================== the sounds
    private static final List<Track> TRACKS = new ArrayList<>();

    /** The user's own: in stereo, as loud as they are, for whoever is in it. */
    private static final class Track extends AbstractTickableSoundInstance {
        final Run run;
        int left, fading;

        Track(SoundEvent sound, Run run, int ticks) {
            super(sound, SoundSource.PLAYERS, RandomSource.create());
            this.run = run;
            left = ticks + 20;
            relative = true;
            attenuation = Attenuation.NONE;
            volume = 1;
        }

        /** Unheard till the last part of the film begins. */
        boolean hum;

        Track hum() {
            hum = true;
            volume = 0.001f;
            return this;
        }

        void fade() {
            if (fading == 0) fading = 1;
        }

        @Override
        public boolean canStartSilent() {
            return true;
        }

        @Override
        public void tick() {
            if (Minecraft.getInstance().level == null || --left < 0 || fading > 0 && ++fading > 8) {
                stop();
                TRACKS.remove(this);
                return;
            }
            volume = (1 - fading / 8f) * (hum ? Math.max(0.001f, line(BOW - 2, BOW + 1, run.t)) : 1);
        }
    }

    private static void sound(SoundEvent s, Run c, int from, int to) {
        play(new Track(s, c, to - from));
    }

    private static void play(Track track) {
        TRACKS.add(track);
        Minecraft.getInstance().getSoundManager().play(track);
    }

    /** In the film only its own sounds; in the void no other music. */
    @SubscribeEvent
    public static void onSound(PlaySoundEvent event) {
        if (ALL.isEmpty() || event.getSound() == null || event.getSound() instanceof Track) return;
        Run c = mine();
        if (c == null || c.t < BLACK) return;
        SoundInstance s = event.getSound();
        if (c.t < OPEN ? s.getSource() != SoundSource.MASTER : s.getSource() == SoundSource.MUSIC || s.getSource() == SoundSource.WEATHER || s.getSource() == SoundSource.AMBIENT) event.setSound(null);
    }

    // ================================================================== the camera
    private static float line(float from, float to, float t) {
        return Mth.clamp((t - from) / (to - from), 0f, 1f);
    }

    private static float mix(float from, float to, float t) {
        float u = line(from, to, t);
        return u * u * (3 - 2 * u);
    }

    /** The video's shots of the two: frame, where the head is in the picture (across, down: 0..1), how many blocks the picture is high. */
    private static final float[][] HIM = {{0, .5f, .43f, 1.32f}, {12, .5f, .43f, 1.38f}, {18, .5f, .43f, 1.55f}, {23, .5f, .42f, 1.95f}, {28, .495f, .44f, 2.4f}, {32, .475f, .46f, 3.1f}, {36, .37f, .47f, 4.2f}, {40, .265f, .49f, 5.2f}, {43, .175f, .52f, 6.2f}, {47, .02f, .53f, 7.4f}, {50, -.15f, .53f, 8.2f}};
    private static final float[][] FOE = {{79, 1.12f, .44f, 8.6f}, {82, 1.0f, .43f, 8.4f}, {86, .94f, .41f, 8.0f}, {91, .868f, .375f, 6.9f}, {98, .735f, .355f, 5.9f}, {104, .682f, .35f, 5.6f}, {116, .682f, .3366f, 5.0f}, {137, .682f, .3314f, 4.8f}}; // (from 104 on he only grows, the middle of his body stays where it is: the head goes up by as much as the feet go down)
    private static final float[][] BACK_ = {{136, .82f, .13f, 1.45f}, {142, .78f, .15f, 1.55f}, {158, .66f, .27f, 1.95f}, {170, .605f, .34f, 2.35f}, {175, .575f, .37f, 2.65f}, {178, .51f, .42f, 3.5f}, {180, .495f, .42f, 3.6f}};

    private static float[] key(float[][] k, float f) {
        if (f <= k[0][0]) return k[0];
        for (int i = 1; i < k.length; i++) if (f < k[i][0]) {
            float u = (f - k[i - 1][0]) / (k[i][0] - k[i - 1][0]);
            float[] o = new float[4];
            for (int j = 0; j < 4; j++) o[j] = Mth.lerp(u, k[i - 1][j], k[i][j]);
            return o;
        }
        return k[k.length - 1];
    }

    /** The same places at the same frames, but no corner in the way there: the speed goes over from one stretch to the next (never past a key). */
    private static float[] soft(float[][] k, float f) {
        int n = k.length - 1, i = 0;
        if (f <= k[0][0]) return k[0];
        if (f >= k[n][0]) return k[n];
        while (f >= k[i + 1][0]) i++;
        float h = k[i + 1][0] - k[i][0], u = (f - k[i][0]) / h;
        float[] o = new float[4];
        for (int j = 0; j < 4; j++) {
            float a = slope(k, i, j), b = slope(k, i + 1, j), v = 1 - u;
            o[j] = v * v * (1 + 2 * u) * k[i][j] + u * v * v * h * a + u * u * (3 - 2 * u) * k[i + 1][j] - u * u * v * h * b;
        }
        return o;
    }

    private static float slope(float[][] k, int i, int j) {
        if (i == 0) return (k[1][j] - k[0][j]) / (k[1][0] - k[0][0]);
        if (i == k.length - 1) return 0;
        float a = (k[i][j] - k[i - 1][j]) / (k[i][0] - k[i - 1][0]), b = (k[i + 1][j] - k[i][j]) / (k[i + 1][0] - k[i][0]);
        return a * b <= 0 ? 0 : 2 * a * b / (a + b);
    }

    /** The camera that has 'head' at that place in the picture; from = the way from the one there to it. */
    private static Vec3[] frame(Vec3 head, Vec3 from, float[] k) {
        double tall = k[3], d = tall / 2 / Math.tan(Math.toRadians(FOV / 2));
        Vec3 look = from.scale(-1), right = look.cross(UP).normalize();
        Vec3 at = head.add(from.scale(d)).subtract(right.scale((k[1] - 0.5) * 3.5556 * tall / 2)).subtract(0, (0.5 - k[2]) * tall, 0);
        return new Vec3[]{at, at.add(look.scale(4))};
    }

    /** The frame where it cuts to behind the other one. */
    private static final int CUT = 136;
    /** The jolt as the hole breaks out of the white: measured in the video, frames 180...195, in 640ths of the picture's width (right, down). */
    private static final float[][] JOLT = {{7.5f, -2}, {7.5f, -2}, {-7.5f, -12}, {-5, -4.5f}, {0, -2.5f}, {1.5f, -4}, {1.5f, -4}, {-6.5f, 2.5f}, {1, 3.5f}, {-5.5f, -4}, {.5f, -4.5f}, {.5f, -4.5f}, {5, -.5f}, {2.5f, 3.5f}, {2, -.5f}, {.5f, 0}};

    /** All the shaking from the cut on, against the video's (0.250: a little more; twice as much was refused in 0.183). */
    private static final float HARDER = 1.3f;

    /** How far the picture is shaken at a frame (right, down; 1 = its width, its height): the shot from behind trembles all through, a new place every two frames. */
    private static float[] shaken(float f) {
        float x = 0, y = 0;
        if (f >= 180 && f < 196) {
            float[] k = JOLT[(int) f - 180];
            x = k[0];
            y = k[1];
        } else if (f >= CUT && f < 180) {
            int n = (int) (f / 2);
            float hard = f >= 175 ? 1.8f : 1;
            x = (Mth.frac((float) Math.sin(n * 12.9898) * 4375.85f) - 0.5f) * 8 * hard;
            y = (Mth.frac((float) Math.sin(n * 78.233 + 3) * 2347.13f) - 0.5f) * 7 * hard;
        }
        return new float[]{x * HARDER / 640, y * HARDER / 360};
    }

    /** The video's last frame: it stays till BOW. */
    private static final float LAST = 259;

    private static float frameOf(float t) {
        return Math.min((t - FILM) * 1.5f, LAST);
    }

    /** Whether a block there would stand between the camera and him, as long as the world is behind him: the camera would see nothing else. */
    private static boolean inTheWay(Minecraft mc, Run c, net.minecraft.core.BlockPos p) {
        if (p.getY() < c.at.y - 0.5) return false;
        double wide = mc.getWindow().getWidth() / (double) Math.max(1, mc.getWindow().getHeight()), tan = Math.tan(Math.toRadians(FOV / 2));
        for (float f : new float[]{0, 12, 22}) {
            Vec3[] s = frame(c.at.add(0, 1.62, 0), c.fwd, key(HIM, f));
            Vec3 look = s[1].subtract(s[0]).normalize(), side = look.cross(UP).normalize(), v = Vec3.atCenterOf(p).subtract(s[0]);
            double deep = v.dot(look), far = c.at.subtract(s[0]).dot(look);
            // (0.9: from a block's middle to its corners; as far behind him as his shoulders reach)
            if (deep > -0.9 && deep < far + 0.9 && Math.abs(v.dot(side)) < Math.max(0, deep) * tan * wide + 0.9 && Math.abs(v.y) < Math.max(0, deep) * tan + 0.9) return true;
        }
        return false;
    }

    private static Vec3[] camera(Minecraft mc, Run c, float partial) {
        float t = c.t + partial, f = frameOf(t);
        if (t >= FILM && t < BOW && f >= 57 && mc.level.getEntity(c.chosen) instanceof LivingEntity v) {
            float yaw = c.faces.getOrDefault(c.chosen, v.yBodyRot), size = v.getBbHeight() / 1.8f;
            Vec3 way = Vec3.directionFromRotation(0, yaw + (f < CUT ? 8 : 0));
            float[] k = (f < CUT ? soft(FOE, f) : key(BACK_, f)).clone(), j = shaken(f);
            k[1] += j[0];
            k[2] += j[1];
            k[3] *= size;
            // (they stand upright, 0.153: close behind them the picture keeps the top of the head)
            return frame(v.getPosition(partial).add(0, (f < CUT ? 1.60 : 1.78 - 0.16 * mix(145, 176, f)) * size, 0), f < CUT ? way : way.scale(-1), k);
        }
        float[] k = soft(HIM, t < FILM || t >= BOW ? 0 : f).clone();
        // (the last part: slowly nearer to him, all the time)
        if (t >= BOW) k[3] *= 1.10f - 0.32f * line(BOW, OPEN, t);
        return frame(c.at.add(0, 1.62, 0), c.fwd, k);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onFov(ViewportEvent.ComputeFov event) {
        if (filming() != null && event.usedConfiguredFov()) event.setFOV(FOV);
    }

    /** Set while one of them is drawn by hand. */
    private static boolean drawing;

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLiving(RenderLivingEvent.Pre<?, ?> event) {
        if (ALL.isEmpty() || drawing) return;
        Run c = filming();
        if (c != null) {
            float f = frameOf(c.t + event.getPartialTick());
            if (event.getEntity().getId() != c.owner || c.t + event.getPartialTick() < BOW && f > 21) event.setCanceled(true);
            return;
        }
        // from the void nobody outside is seen
        c = mine();
        if (c == null || c.t < OPEN) return;
        if (event.getEntity().position().distanceTo(c.at) > RADIUS + 0.5) event.setCanceled(true);
        else if (event.getEntity().getId() != c.owner && !lighting) lit(event);
    }

    /** Set while one of those inside is drawn in the light of the void. */
    private static boolean lighting;

    /**
     * 0.159: everyone else in there in the same light as Gojo (his is in FighterSkin): drawn once more in place of this time, with all they wear and hold,
     * by whoever draws them (Epic Fight, the game itself), and all of it darker.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void lit(RenderLivingEvent.Pre<?, ?> event) {
        LivingEntity e = event.getEntity();
        MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        event.setCanceled(true);
        buffers.endBatch(); // (what waits there is not theirs)
        RenderSystem.setShaderColor(LIGHT[0], LIGHT[1], LIGHT[2], 1f);
        lighting = true;
        try {
            ((net.minecraft.client.renderer.entity.LivingEntityRenderer) event.getRenderer()).render(e, Mth.lerp(event.getPartialTick(), e.yRotO, e.getYRot()), event.getPartialTick(),
                    event.getPoseStack(), event.getMultiBufferSource(), event.getPackedLight());
            buffers.endBatch();
        } finally {
            lighting = false;
            RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        }
    }

    /** (Drawn again in the film, a block may stand where somebody inside is held.) */
    @SubscribeEvent
    public static void onBlind(net.minecraftforge.client.event.RenderBlockScreenEffectEvent event) {
        if (!ALL.isEmpty() && filming() != null) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onNameTag(net.minecraftforge.client.event.RenderNameTagEvent event) {
        if (ALL.isEmpty()) return;
        boolean hide = drawing || filming() != null;
        Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        for (Run c : ALL.values()) if (c.stands() && c.t > GROW) {
            double r = radius(c.t);
            hide |= cam.distanceTo(c.at) > r != event.getEntity().position().distanceTo(c.at) > r;
        }
        if (hide) event.setResult(net.minecraftforge.eventbus.api.Event.Result.DENY);
    }

    // ================================================================== what those held cannot do
    @SubscribeEvent
    public static void onClick(InputEvent.InteractionKeyMappingTriggered event) {
        Minecraft mc = Minecraft.getInstance();
        if (ALL.isEmpty() || mc.player == null || !stuck(mc.player)) return;
        event.setSwingHand(false);
        event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onScreen(ScreenEvent.Opening event) {
        Minecraft mc = Minecraft.getInstance();
        if (!ALL.isEmpty() && mc.player != null && event.getNewScreen() instanceof AbstractContainerScreen<?> && stuck(mc.player)) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onOutline(RenderHighlightEvent.Block event) {
        for (Run c : ALL.values()) if (c.stands() && c.t >= GROW && Vec3.atCenterOf(event.getTarget().getBlockPos()).distanceTo(c.at) < RADIUS + 2) event.setCanceled(true);
    }

    // ================================================================== the ticks
    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || mc.isPaused()) return;
        if (mc.level != null && !ALL.isEmpty()) sweep(mc);
        if (mc.level == null || mc.player == null) {
            ALL.clear();
            TRACKS.clear();
            used = false;
            rain = -1;
            warm = 0;
            return;
        }
        // (read one at a time, when the world opens: the first use would stop the picture for half a second)
        if (warm < 100 && ++warm % 15 == 0 && warm / 15 <= Shade.values().length) Shade.values()[warm / 15 - 1].ready();
        if (used && !dev.bgblades.client.hud.UltimateHud.running() && !ALL.containsKey(mc.player.getId())) used = false;
        Iterator<Run> it = ALL.values().iterator();
        while (it.hasNext()) {
            Run c = it.next();
            c.t++;
            if (!c.stands()) {
                if (c.t < c.broken + WAKE) {
                    stand(mc, c);
                    pin(mc, c);
                }
                if (c.t > c.broken + FLIES + 4) it.remove();
                continue;
            }
            // (the server says when it breaks; it has gone away without a word)
            if (c.t > END + 60) {
                shatter(mc, c);
                continue;
            }
            tick(mc, mc.level, c);
        }
        weather(mc);
    }

    private static void tick(Minecraft mc, ClientLevel level, Run c) {
        RandomSource r = level.random;
        int t = c.t, me = mc.player.getId();
        hold(mc, c);
        if (level.getEntity(c.owner) instanceof LivingEntity a && t < OPEN) {
            // he stays the way he stood, wherever he looks
            a.setYBodyRot(c.yaw);
            a.yBodyRotO = c.yaw;
            if (a == mc.player) {
                a.setDeltaMovement(0, Math.min(0, a.getDeltaMovement().y), 0);
                a.setPos(c.at.x, a.getY(), c.at.z);
            }
        }
        for (int id : c.victims) if (level.getEntity(id) instanceof LivingEntity v) {
            float yaw = c.faces.computeIfAbsent(id, k -> v == mc.player ? c.myYaw : t < OPEN ? towards(c.at, v.position(), v.yBodyRot) : v.yBodyRot);
            if (t < OPEN) {
                v.setYBodyRot(yaw);
                v.yBodyRotO = yaw;
                if (v != mc.player) {
                    v.setYRot(yaw);
                    v.yRotO = yaw;
                    v.setXRot(0);
                    v.xRotO = 0;
                    v.setYHeadRot(yaw);
                    v.yHeadRotO = yaw;
                }
            }
        }
        if (t >= OPEN) stand(mc, c);
        if (t >= BLACK) pin(mc, c);
        if (CamLock.filming() && c.inside) {
            var p = mc.player;
            if (mc.getCameraEntity() != p) p.connection.send(new net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.PosRot(p.getX(), p.getY(), p.getZ(), p.getYRot(), p.getXRot(), p.onGround()));
        }
        // the wall that grows
        if (t == GROW) {
            GojoFx.sound(level, c.at, SoundEvents.RESPAWN_ANCHOR_CHARGE, 2.5f, 0.5f);
            GojoFx.sound(level, c.at, SoundEvents.BEACON_ACTIVATE, 2.5f, 0.6f);
            GojoFx.ring(c.at.add(0, 0.1, 0), UP, 0.5f, 9f, 0, 12, 0.9f, GojoFx.WHITE);
        }
        if (t > GROW && t < BLACK) {
            double R = radius(t);
            if (t % 12 == 0) GojoFx.sound(level, c.at, SoundEvents.BEACON_AMBIENT, 2.5f, 0.6f + 0.5f * (t - GROW) / (BLACK - GROW));
            for (int i = 0; i < 5; i++) {
                double g = r.nextDouble() * Math.PI * 2;
                Vec3 o = new Vec3(Math.cos(g), 0, Math.sin(g));
                GojoFx.puff(r, c.at.add(o.scale(R + 0.3)).add(0, 0.15, 0), o.scale(0.16).add(0, 0.05, 0), 1.3f, 12, 0.5f);
            }
            var p = mc.player;
            if (me != c.owner && !p.isSpectator()) {
                Vec3 out = p.position().subtract(c.at);
                if (!c.caught) c.caught = out.length() < radius(t - 1) - 0.1 && out.y > -1.5;
                else if (out.length() > R - 0.45) { // it is a wall to them, from inside
                    Vec3 n = out.normalize(), to = c.at.add(n.scale(Math.max(0.2, R - 0.45)));
                    p.setPos(to.x, Math.max(c.at.y, to.y), to.z);
                    double way = p.getDeltaMovement().dot(n);
                    if (way > 0) p.setDeltaMovement(p.getDeltaMovement().subtract(n.scale(way)));
                }
            }
        }
        if (c.inside) {
            // what the wall has taken away stands there once more, for the eye alone, till the ink covers it (the last of it is taken a tick or two after the word)
            if (c.ghosts != null && t < FILM) {
                int since = t - c.told;
                if (since == 2 || since == 4 || since == 8 || since == 13) c.ghosts.show(p -> inTheWay(mc, c, p));
            } else if (c.ghosts != null && t >= FILM + 36) {
                c.ghosts.hide();
                c.ghosts = null;
            }
            if (t == VOICE) sound(ModSounds.GOJO_VOID.get(), c, VOICE, VOICE + SPOKEN);
            if (t == FILM) sound(ModSounds.GOJO_VOID_FILM.get(), c, FILM, OPEN); // (it rings out behind the last pictures)
            // (0.181: the hum of a beacon under the whole last part, till the white has gone. The game's sound takes more than a second to swell: it runs
            // unheard before that; two of them, one after the other, for one alone is faint)
            if (t == BOW - 24 || t == BOW - 14) play(new Track(SoundEvents.BEACON_AMBIENT, c, OPEN - t).hum());
            if (t == OPEN - 3) for (Track s : TRACKS) if (s.hum) s.fade();
            if (t == OPEN) {
                CamLock.stop(mc);
                mc.getEntityRenderDispatcher().setRenderShadow(mc.options.entityShadows().get());
                mc.getMusicManager().stopPlaying();
                sound(ModSounds.GOJO_VOID_MUSIC.get(), c, OPEN, END);
                mc.player.setYRot(c.myYaw);
                mc.player.setXRot(c.myPitch);
            }
            if (t >= OPEN) water(level, c, r);
        }
        // the first cracks, just before it breaks by itself
        if (t >= END - 18 && t < END && t % 2 == 0) for (int i = 0; i < 3; i++) {
            double g = r.nextDouble() * Math.PI * 2, y = 0.05 + 0.9 * r.nextDouble(), w = Math.sqrt(1 - y * y);
            c.cracks.add(new Crack(new Vec3(Math.cos(g) * w, y, Math.sin(g) * w), t, 6 + 5 * r.nextDouble(), r.nextInt()));
            if (i == 0) GojoFx.sound(level, c.inside ? mc.player.position() : c.at, SoundEvents.GLASS_BREAK, 1.6f, 0.5f + 0.5f * r.nextFloat());
        }
        c.cracks.removeIf(k -> t - k.born > CRACKED);
        c.rings.removeIf(k -> t - k[2] > RING * k[4]);
    }

    /** 0.154: a player held in there: the body and the head stay the way they stood, wherever the eyes go (it is only the camera that turns). When it
     *  has broken the body comes round to the eyes, as slowly as they come to themselves. */
    private static void stand(Minecraft mc, Run c) {
        for (int id : c.victims) {
            if (!(mc.level.getEntity(id) instanceof net.minecraft.world.entity.player.Player v) || id == c.owner) continue;
            var now = dev.bgblades.client.animation.AnimationSystem.current(v);
            // (one of his films turns them itself)
            if (AkazaFx.isHeld(v) || now != null && (now.name().endsWith("_VICTIM") || now.name().endsWith("_DEAD") || now.name().endsWith("_HIT"))) {
                if (c.stands()) c.faces.put(id, v.yBodyRot);
                continue;
            }
            float yaw = c.faces.computeIfAbsent(id, k -> v.yBodyRot);
            if (c.stands()) {
                v.setYBodyRot(yaw);
                v.yBodyRotO = yaw;
                v.setYHeadRot(yaw);
                v.yHeadRotO = yaw;
            } else {
                v.yBodyRotO = Mth.rotLerp(woken(c.t - 1 - c.broken), yaw, v.getYRot());
                v.setYBodyRot(Mth.rotLerp(woken(c.t - c.broken), yaw, v.getYRot()));
                if (v != mc.player) {
                    v.setYHeadRot(v.getYRot());
                    v.yHeadRotO = v.yRotO;
                }
            }
        }
    }

    /** Held: nobody moves them by walking into them (a blow of his does: that has its own reaction). */
    private static void pin(Minecraft mc, Run c) {
        var p = mc.player;
        if (p.getId() == c.owner || !c.victims.contains(p.getId())) return;
        var now = dev.bgblades.client.animation.AnimationSystem.current(p);
        if (now == dev.bgblades.combat.CombatAction.GOJO_U1_BOWED || now == dev.bgblades.combat.CombatAction.GOJO_U1_WAKE) {
            // (farther than that: something has really carried them off, there they stay)
            if (c.pin == null || Math.hypot(p.getX() - c.pin.x, p.getZ() - c.pin.z) > 0.6) c.pin = p.position();
            else p.setPos(c.pin.x, p.getY(), c.pin.z);
            p.setDeltaMovement(0, Math.min(0, p.getDeltaMovement().y), 0);
        } else c.pin = null;
    }

    /** Rings under whoever walks, a large one under whoever lands. */
    private static void water(ClientLevel level, Run c, RandomSource r) {
        for (Entity e : level.entitiesForRendering()) {
            if (!(e instanceof LivingEntity) || e.isSpectator() || e.position().distanceTo(c.at) > RADIUS) continue;
            boolean down = e.getY() - c.at.y < 0.08;
            double[] was = c.steps.computeIfAbsent(e.getId(), k -> new double[]{e.getX(), e.getZ(), 1, 0});
            double gone = Math.hypot(e.getX() - was[0], e.getZ() - was[1]);
            if (!down) was[3] = Math.max(was[3], e.getY() - c.at.y);
            if (down && was[2] == 0) {
                float big = (float) Mth.clamp(2.2 + was[3] * 1.1, 2.4, 6);
                c.rings.add(new double[]{e.getX(), e.getZ(), c.t, big, 1.0, r.nextDouble()});
                c.rings.add(new double[]{e.getX(), e.getZ(), c.t + 4, big * 0.6, 1.0, r.nextDouble()});
                was[3] = 0;
            } else if (down && gone > 0.85) {
                c.rings.add(new double[]{e.getX(), e.getZ(), c.t, 1.5 + 0.5 * r.nextDouble(), 0.9, r.nextDouble()});
                was[0] = e.getX();
                was[1] = e.getZ();
            }
            was[2] = down ? 1 : 0;
        }
    }

    /** It does not rain in there. */
    private static void weather(Minecraft mc) {
        Run c = mine();
        boolean dry = c != null && c.t >= BLACK;
        float now = mc.level.getRainLevel(1);
        if (dry && now > 0) {
            rain = now;
            mc.level.setRainLevel(0);
        } else if (!dry && rain >= 0) {
            mc.level.setRainLevel(rain);
            rain = -1;
        }
    }

    // ================================================================== the shaders
    private enum Shade {
        FILM_("gojo_film"), VOID("gojo_void"), DOMAIN("gojo_domain"), STRIP("gojo_strip");
        final String name;
        ShaderInstance made;
        boolean broken;

        Shade(String name) {
            this.name = name;
        }

        boolean ready() {
            if (made != null) return true;
            if (broken) return false;
            try {
                made = new ShaderInstance(Minecraft.getInstance().getResourceManager(), new ResourceLocation(BGBlades.MOD_ID, name), DefaultVertexFormat.POSITION_TEX_COLOR);
            } catch (Throwable ex) {
                broken = true;
                BGBlades.LOGGER.warn("[bgblades] {} shader not loaded: {}", name, ex.toString());
            }
            return made != null;
        }
    }

    private static BufferBuilder out;
    private static PoseStack.Pose pose;

    private static void begin() {
        out = Tesselator.getInstance().getBuilder();
        out.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
    }

    private static void vertex(Vec3 q, double u, double v, int kind, float seed, float l, float force) {
        out.vertex(pose.pose(), (float) q.x, (float) q.y, (float) q.z).uv((float) u, (float) v).color(Mth.clamp(seed, 0f, 1f), Mth.clamp(l, 0f, 1f), kind / 16f, Mth.clamp(force, 0f, 1f)).endVertex();
    }

    /** solid = hides what is behind it from then on. */
    private static void flush(Shade s, boolean solid) {
        SrComboFx.resync();
        RenderSystem.enableBlend();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(solid);
        RenderSystem.disableCull();
        RenderSystem.setShader(() -> s.made);
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        BufferUploader.drawWithShader(out.end());
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        SrComboFx.resync();
    }

    /** All the screen, texture coordinates from u0, v0 (bottom left) to u1, v1; behind everything that is drawn after it. */
    private static void whole(Shade s, float z, float u0, float v0, float u1, float v1) {
        part(s, z, u0, v0, u1, v1, -1, -1, 1, 1);
    }

    /** The same, only from x0, y0 to x1, y1 (-1..1). */
    private static void part(Shade s, float z, float u0, float v0, float u1, float v1, float x0, float y0, float x1, float y1) {
        Matrix4f was = RenderSystem.getProjectionMatrix();
        VertexSorting sort = RenderSystem.getVertexSorting();
        RenderSystem.setProjectionMatrix(new Matrix4f(), VertexSorting.ORTHOGRAPHIC_Z);
        PoseStack mv = RenderSystem.getModelViewStack();
        mv.pushPose();
        mv.setIdentity();
        RenderSystem.applyModelViewMatrix();
        begin();
        out.vertex(x0, y0, z).uv(u0, v0).color(255, 255, 255, 255).endVertex();
        out.vertex(x1, y0, z).uv(u1, v0).color(255, 255, 255, 255).endVertex();
        out.vertex(x1, y1, z).uv(u1, v1).color(255, 255, 255, 255).endVertex();
        out.vertex(x0, y1, z).uv(u0, v1).color(255, 255, 255, 255).endVertex();
        RenderSystem.depthFunc(GL11.GL_ALWAYS);
        // (flush asks for the depth test; what 'whole' draws always passes it)
        flush(s, true);
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        mv.popPose();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.setProjectionMatrix(was, sort);
    }

    // ================================================================== in the world
    /** (First of all: what is within is there before the others' own backgrounds, else it covers the black of the X and of the C: 0.164) */
    @SubscribeEvent(priority = net.minecraftforge.eventbus.api.EventPriority.HIGH)
    public static void onRender(RenderLevelStageEvent event) {
        if (ALL.isEmpty()) return;
        boolean before = event.getStage() == RenderLevelStageEvent.Stage.AFTER_CUTOUT_BLOCKS, after = event.getStage() == RenderLevelStageEvent.Stage.AFTER_PARTICLES,
                blocks = event.getStage() == RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES;
        if (!before && !blocks && !after) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        Vec3 cam = event.getCamera().getPosition();
        float partial = event.getPartialTick();
        pose = event.getPoseStack().last();
        Run film = filming(), in = mine();
        if (film != null) {
            float t = film.t + partial, f = frameOf(t);
            if (before) mc.getEntityRenderDispatcher().setRenderShadow(!(t >= FILM && t < BOW));
            if (before && t >= BOW && Shade.VOID.ready()) inside(event, film, t, cam);
            if (blocks && t >= FILM && t < BOW && f > 21 && Shade.FILM_.ready()) {
                float aspect = mc.getWindow().getWidth() / (float) Math.max(1, mc.getWindow().getHeight());
                float[] j = shaken(f);
                Shade.FILM_.made.safeGetUniform("Ult").set((t - FILM) * 1.5f, aspect, j[0] * 2 * aspect, -j[1] * 2);
                // (after all the world's things; till the ink is everywhere the world stays behind it. Then the one of the two who is in it, over it)
                Matrix4f m = event.getProjectionMatrix();
                float far = 90, z = (m.m22() * -far + m.m32()) / far;
                whole(Shade.FILM_, z, -aspect, -1, aspect, 1);
                if (f <= 48 && mc.level.getEntity(film.owner) instanceof LivingEntity a) {
                    // (0.152: as the camera flies off he turns after it, body and all, and a little ahead of it: to where it goes)
                    float aside = Mth.wrapDegrees(towards(cam, a.getPosition(partial), film.yaw) - film.yaw) * mix(14, 26, f) - 14 * mix(30, 44, f);
                    someone(mc, event.getPoseStack(), a, cam, partial, 1, 1, 1, aside);
                }
                if (f >= 78) {
                    // red in the dark, pink as the light breaks out, nothing but white, then burnt out and at last grey-blue before the hole
                    float w = f < 180 ? mix(177.0f, 178.8f, f) : 0.90f * (1 - mix(180, 185.5f, f)), hot = mix(174.6f, 176, f), late = 1 - mix(181, 190, f);
                    float[] c = f < CUT ? new float[]{0.92f, 0.80f, 0.92f} : f < 180 ? new float[]{1.0f + 0.9f * hot, 0.50f + 0.30f * hot, 0.46f + 0.95f * hot} : new float[]{0.62f + 1.0f * late, 0.82f + 0.95f * late, 1.30f + 0.9f * late};
                    // (nobody inside: all of it the same, only without them. Else half turned to where the lines run together, before and behind the cut: to the left of the picture)
                    if (mc.level.getEntity(film.chosen) instanceof LivingEntity v) someone(mc, event.getPoseStack(), v, cam, partial, c[0], c[1], c[2], f < CUT ? 45 : -45);
                    if (w > 0.02f) GojoHonoredFx.flat(q -> {
                        float a = w;
                        for (int[] k : new int[][]{{-1, -1}, {1, -1}, {1, 1}, {-1, 1}}) q.vertex(k[0], k[1], 0).color(1f, 0.985f, 1f, a).endVertex();
                    }, false, -1);
                }
                if (f > 46) { // (water, clouds, rain: none of them in front of it)
                    RenderSystem.colorMask(false, false, false, false);
                    whole(Shade.FILM_, -1, -aspect, -1, aspect, 1);
                    RenderSystem.colorMask(true, true, true, true);
                }
            }
            if (after && t >= VOICE && t < FILM) {
                // one glint in the left eye, azure, there and gone (a little slower since 0.151), while the arm comes down
                float k = 1 - Math.abs(t - VOICE - 11) / 2.8f;
                k = k <= 0 ? 0 : k * (1.6f - 0.6f * k);
                Vec3[] e = GojoCounterFx.FACES.get(film.owner);
                if (k > 0 && e != null) GojoHonoredFx.glint(pose, cam, e[0].subtract(e[2].scale(0.165)).add(e[2].cross(e[1]).scale(-0.021)).add(e[1].scale(0.02)), 0.10 + 0.13 * k, k, GojoFx.real() + partial, true);
            }
            return;
        }
        if (in != null && in.t >= OPEN) {
            float t = in.t + partial;
            if (before && Shade.VOID.ready()) inside(event, in, t, cam);
            if (after && Shade.DOMAIN.ready()) {
                Shade.DOMAIN.made.safeGetUniform("Ult").set(GojoFx.real() % 4096f + partial, 0f, 0f, 0f);
                begin();
                for (double[] k : in.rings) {
                    double age = (t - k[2]) / (RING * k[4]);
                    if (age <= 0 || age >= 1) continue;
                    Vec3 q = new Vec3(k[0], in.at.y + 0.025, k[1]).subtract(cam);
                    for (int[] n : new int[][]{{-1, -1}, {1, -1}, {1, 1}, {-1, 1}}) vertex(q.add(n[0] * k[3], 0, n[1] * k[3]), n[0], n[1], 2, (float) k[5], (float) age, 1);
                }
                for (Crack k : in.cracks) crack(in, k, t, cam, RADIUS - 0.6, true);
                flush(Shade.DOMAIN, false);
                formulas(mc, event.getPoseStack(), in, t, cam);
            }
            return;
        }
        if (!before && !after || !Shade.DOMAIN.ready()) return;
        Shade.DOMAIN.made.safeGetUniform("Ult").set(GojoFx.real() % 4096f + partial, 0f, 0f, 0f);
        for (Run c : ALL.values()) {
            float t = c.t + partial;
            if (!c.stands()) {
                if (before) pieces(c, t - c.broken, cam);
                continue;
            }
            double R = radius(t);
            if (t < GROW || R < 0.05) continue;
            begin();
            if (before) {
                dome(c, R, cam);
                if (cam.distanceTo(c.at) < R + 1) floor(c, R, cam);
            } else {
                for (Crack k : c.cracks) crack(c, k, t, cam, R + 0.06, false);
                if (t < BLACK) foot(c, R, cam);
            }
            flush(Shade.DOMAIN, before);
        }
    }

    /** What the camera sees of the void: the way of every point of the screen, from the game's own matrices. */
    private static void inside(RenderLevelStageEvent event, Run c, float t, Vec3 cam) {
        Matrix4f p = event.getProjectionMatrix(), back = new Matrix4f(p).mul(pose.pose()).invert();
        Vec3[] d = new Vec3[3];
        int i = 0;
        for (float[] k : new float[][]{{0, 0}, {1, 0}, {0, 1}}) {
            Vector4f a = back.transform(new Vector4f(k[0], k[1], -1, 1)), b = back.transform(new Vector4f(k[0], k[1], 0.5f, 1));
            Vec3 w = new Vec3(b.x / b.w - a.x / a.w, b.y / b.w - a.y / a.w, b.z / b.w - a.z / a.w);
            // (as long as one block of depth)
            Vector4f v = pose.pose().transform(new Vector4f((float) w.x, (float) w.y, (float) w.z, 0));
            d[i++] = w.scale(1 / Math.max(1e-6, -v.z));
        }
        ShaderInstance s = Shade.VOID.made;
        s.safeGetUniform("DirO").set((float) d[0].x, (float) d[0].y, (float) d[0].z);
        s.safeGetUniform("DirX").set((float) (d[1].x - d[0].x), (float) (d[1].y - d[0].y), (float) (d[1].z - d[0].z));
        s.safeGetUniform("DirY").set((float) (d[2].x - d[0].x), (float) (d[2].y - d[0].y), (float) (d[2].z - d[0].z));
        // (as one walks the picture sways: the game has that in its matrix, and the eye itself is moved by it, a hand's breadth. Traced from the camera's own place,
        // the water lay over its own rings, here and there: they came and went)
        Vector4f e = back.transform(new Vector4f(0, 0, 1, 0));
        e.div(e.w);
        s.safeGetUniform("Eye").set((float) (cam.x + e.x - c.at.x), (float) Math.max(0.05, cam.y + e.y - c.at.y), (float) (cam.z + e.z - c.at.z));
        Matrix4f m = new Matrix4f(p).mul(pose.pose());
        s.safeGetUniform("ClipZ").set(m.m02(), m.m12(), m.m22(), m.m32() + m.m02() * e.x + m.m12() * e.y + m.m22() * e.z);
        s.safeGetUniform("ClipW").set(m.m03(), m.m13(), m.m23(), m.m33() + m.m03() * e.x + m.m13() * e.y + m.m23() * e.z);
        // against the clock, seen from above, from when they first see it (the hole stays)
        s.safeGetUniform("Turn").set(TURN * (t - BOW));
        while (tiles < TILES) paint();
        s.setSampler("Sampler0", sky.getColorTextureId());
        RenderSystem.setShaderTexture(0, sky.getColorTextureId());
        s.safeGetUniform("Ult").set(t, (float) Math.atan2(c.fwd.z, c.fwd.x) + 0.22f, (float) RADIUS, 0f);
        whole(Shade.VOID, 0, -1, -1, 1, 1);
    }

    /** How far the inside turns in a tick (radians): once round in two and a half minutes. */
    private static final float TURN = (float) (Math.PI * 2 / 3000);
    /** The whole sky of the void, painted once, a tile at a time (it is dear): from when a domain begins till it is seen. */
    private static final int ACROSS = 16, TILES = ACROSS * 16;
    private static RenderTarget sky;
    private static int tiles;

    /** One more tile. */
    private static void paint() {
        if (sky == null) {
            int w = Math.min(8192, RenderSystem.maxSupportedTextureSize());
            sky = new TextureTarget(w, w / 4, false, Minecraft.ON_OSX);
            sky.setClearColor(0, 0, 0, 0);
            sky.clear(Minecraft.ON_OSX);
            tiles = 0;
        }
        if (tiles >= TILES) return;
        ShaderInstance s = Shade.VOID.made;
        sky.bindWrite(true);
        RenderSystem.setShaderTexture(0, 0);
        s.safeGetUniform("Ult").set(0f, 0f, 0f, 1f);
        float n = ACROSS, u = (tiles % ACROSS) / n, v = (tiles / ACROSS) / n;
        part(Shade.VOID, 0, u, v, u + 1 / n, v + 1 / n, u * 2 - 1, v * 2 - 1, (u + 1 / n) * 2 - 1, (v + 1 / n) * 2 - 1);
        Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
        if (++tiles < TILES) return;
        // whole: smaller ones of it for what is far or seen aslant, and no seam behind him
        RenderSystem.bindTexture(sky.getColorTextureId());
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL11.GL_REPEAT);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR_MIPMAP_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        org.lwjgl.opengl.GL30.glGenerateMipmap(GL11.GL_TEXTURE_2D);
        RenderSystem.bindTexture(0);
    }

    /** In good time, a tile a frame. */
    @SubscribeEvent
    public static void onPaint(TickEvent.RenderTickEvent event) {
        if (event.phase != TickEvent.Phase.START || Minecraft.getInstance().level == null) return;
        if (sky != null && tiles >= TILES || !Shade.VOID.ready()) return;
        for (Run c : ALL.values()) if (c.stands() && (c.inside || c.ghosts != null)) {
            paint();
            return;
        }
    }

    private static Vec3 ball(double az, double up) {
        return new Vec3(Math.cos(az) * Math.cos(up), Math.sin(up), Math.sin(az) * Math.cos(up));
    }

    private static void dome(Run c, double R, Vec3 cam) {
        int n = 64, m = 18;
        for (int i = 0; i < n; i++) for (int j = 0; j < m; j++) {
            double a0 = i * Math.PI * 2 / n, a1 = (i + 1) * Math.PI * 2 / n, b0 = j * Math.PI / 2 / m, b1 = (j + 1) * Math.PI / 2 / m;
            for (double[] k : new double[][]{{a0, b0}, {a1, b0}, {a1, b1}, {a0, b1}}) {
                Vec3 o = ball(k[0], k[1]), q = c.at.add(o.scale(R)).subtract(cam);
                vertex(q.add(0, k[1] == 0 ? -0.6 : 0, 0), k[0], k[1], 0, 0, (float) Math.abs(q.normalize().dot(o)), 1);
            }
        }
    }

    /** The floor of it, as white as the wall: laid over the ground as far as it has come. */
    private static void floor(Run c, double R, Vec3 cam) {
        int n = 64, m = 10;
        Vec3 o = c.at.subtract(cam).add(0, 0.03, 0);
        for (int i = 0; i < n; i++) for (int j = 0; j < m; j++) for (int[] k : new int[][]{{0, 0}, {1, 0}, {1, 1}, {0, 1}}) {
            double g = (i + k[0]) * Math.PI * 2 / n, r = R * (j + k[1]) / m;
            // (a little shade towards the wall, or nobody could tell where it begins)
            vertex(o.add(Math.cos(g) * r, 0, Math.sin(g) * r), g, 1.2, 0, 0, (float) (0.92 - 0.42 * Math.pow(r / RADIUS, 2)), 1);
        }
    }

    /** The light where it eats its way over the ground. */
    private static void foot(Run c, double R, Vec3 cam) {
        for (int i = 0; i < 64; i++) {
            Vec3 a = ball(i * Math.PI / 32, 0), b = ball((i + 1) * Math.PI / 32, 0), o = c.at.subtract(cam).add(0, 0.06, 0);
            vertex(o.add(a.scale(R - 0.1)), i, 0, 4, 0, 0, 1);
            vertex(o.add(b.scale(R - 0.1)), i + 1, 0, 4, 0, 0, 1);
            vertex(o.add(b.scale(R + 1.6)), i + 1, 1, 4, 0, 0, 1);
            vertex(o.add(a.scale(R + 1.6)), i, 1, 4, 0, 0, 1);
        }
    }

    /** Where the wall was struck: no two alike. Branches that wander, kink and fork as they like, a few long, most of them short. */
    private static final class Crack {
        final Vec3 n, x, y;
        final int born;
        final double size;
        final long seed;
        /** Stretches: from (x, y) to (x, y), half as wide as at both ends, how far along from the blow, 0..1 of what it reaches. */
        final List<double[]> parts = new ArrayList<>();

        Crack(Vec3 n, int born, double size, long seed) {
            this.n = n;
            this.born = born;
            this.size = size;
            this.seed = seed;
            x = n.cross(Math.abs(n.y) > 0.95 ? new Vec3(1, 0, 0) : UP).normalize();
            y = x.cross(n);
            RandomSource r = RandomSource.create(seed);
            int arms = 4 + r.nextInt(5);
            double g = r.nextDouble() * Math.PI * 2;
            for (int i = 0; i < arms; i++) {
                g += Math.PI * 2 / arms * (0.35 + 1.3 * r.nextDouble());
                double long_ = r.nextInt(3) == 0 ? 0.75 + 0.45 * r.nextDouble() : 0.22 + 0.45 * r.nextDouble();
                branch(r, 0.05 * Math.cos(g), 0.05 * Math.sin(g), g, long_ * size, 0.030 + 0.030 * r.nextDouble(), 0, 0);
            }
            // a few short ones across, that belong to no branch
            for (int i = r.nextInt(4); i > 0 && !parts.isEmpty(); i--) {
                double[] k = parts.get(r.nextInt(parts.size()));
                branch(r, k[2], k[3], r.nextDouble() * Math.PI * 2, size * (0.10 + 0.15 * r.nextDouble()), 0.014, k[7], 2);
            }
        }

        private void branch(RandomSource r, double px, double py, double g, double length, double wide, double gone, int depth) {
            double left = length, bend = 0.25 * r.nextGaussian();
            while (left > 0.02 && parts.size() < 260) {
                double step = Math.min(left, size * (0.035 + 0.085 * r.nextDouble()));
                // it wavers, and now and then breaks off sharply to one side
                g += bend * 0.4 + 0.24 * r.nextGaussian() + (r.nextInt(6) == 0 ? (r.nextBoolean() ? 1 : -1) * (0.5 + 0.6 * r.nextDouble()) : 0);
                double qx = px + Math.cos(g) * step, qy = py + Math.sin(g) * step, w0 = wide * Math.pow(left / length, 0.7), w1 = wide * Math.pow(Math.max(0, left - step) / length, 0.7), to = gone + step / (size * 1.2);
                parts.add(new double[]{px, py, qx, qy, w0, w1, gone, to});
                left -= step;
                gone = to;
                px = qx;
                py = qy;
                if (depth < 3 && left > size * 0.05 && r.nextFloat() < (depth == 0 ? 0.34f : 0.24f))
                    branch(r, px, py, g + (r.nextBoolean() ? 1 : -1) * (0.35 + 0.95 * r.nextDouble()), left * (0.35 + 0.65 * r.nextDouble()), w1 * (0.55 + 0.35 * r.nextDouble()), gone, depth + 1);
            }
        }
    }

    /** Laid on the wall, bent as it is: it shoots out from the blow in a few ticks, then closes slowly from its tips inwards. light = seen from the dark inside. */
    private static void crack(Run c, Crack k, float t, Vec3 cam, double R, boolean light) {
        float a = t - k.born, age = a / CRACKED;
        if (age < 0 || age >= 1) return;
        float seed = light ? 0.9f : 0.1f;
        double reach = 1.05 * (1 - Math.pow(1 - Math.min(1, a / 6), 2.2)), shut = Math.pow(line(0.38f, 1, age), 1.3);
        for (int[] o : new int[][]{{-1, -1}, {1, -1}, {1, 1}, {-1, 1}}) vertex(wall(c, k, o[0] * k.size * 0.6, o[1] * k.size * 0.6, R, cam), o[0], o[1], 1, (float) Mth.frac(k.seed * 0.0137), age, light ? 0.6f : 1);
        for (double[] p : k.parts) {
            if (p[6] >= reach) continue;
            double u = Math.min(1, (reach - p[6]) / Math.max(1e-6, p[7] - p[6])), ex = Mth.lerp(u, p[0], p[2]), ey = Mth.lerp(u, p[1], p[3]);
            // (what lies farthest from the blow closes first)
            double w0 = p[4] * open(p[6], shut), w1 = u < 1 ? 0 : p[5] * open(p[7], shut), dx = p[2] - p[0], dy = p[3] - p[1], l = Math.max(1e-6, Math.hypot(dx, dy));
            if (w0 <= 0.0005) continue;
            dx /= l;
            dy /= l;
            w0 *= 1.7;
            w1 *= 1.7;
            double b = w0 * 0.35; // (each reaches a little back into the one before it: no gaps where it turns)
            float strong = (float) Math.min(1, 1.5 * open(p[6], shut));
            vertex(wall(c, k, p[0] - dx * b + dy * w0, p[1] - dy * b - dx * w0, R + 0.01, cam), p[6] * 8, -1, 5, seed, age, strong);
            vertex(wall(c, k, ex + dy * w1, ey - dx * w1, R + 0.01, cam), p[7] * 8, -1, 5, seed, age, strong);
            vertex(wall(c, k, ex - dy * w1, ey + dx * w1, R + 0.01, cam), p[7] * 8, 1, 5, seed, age, strong);
            vertex(wall(c, k, p[0] - dx * b - dy * w0, p[1] - dy * b + dx * w0, R + 0.01, cam), p[6] * 8, 1, 5, seed, age, strong);
        }
        // splinters struck out of it
        if (a < 22 && !light) {
            RandomSource r = RandomSource.create(k.seed + 1);
            for (int i = 0; i < 16; i++) {
                double g = r.nextDouble() * Math.PI * 2, out = 0.10 + 0.16 * r.nextDouble(), side = 0.02 + 0.10 * r.nextDouble(), big = (0.05 + 0.10 * r.nextDouble()) * (1 - a / 22), spin = r.nextDouble() * 6 + a * (0.2 + 0.5 * r.nextDouble());
                Vec3 way = k.x.scale(Math.cos(g) * side).add(k.y.scale(Math.sin(g) * side)).add(k.n.scale(out)), q = c.at.add(k.n.scale(R)).add(way.scale(a * (1 - a * 0.012))).add(0, -0.012 * a * a, 0).subtract(cam);
                Vec3 e = k.x.scale(Math.cos(spin)).add(k.n.scale(Math.sin(spin))).scale(big), f = k.y.scale(Math.cos(spin * 0.7)).add(k.x.scale(Math.sin(spin * 0.7))).scale(big * 0.8);
                float s = r.nextFloat();
                vertex(q.subtract(e), 0, 0, 3, s, 0, 1);
                vertex(q.add(e), 1, 0, 3, s, 0, 1);
                vertex(q.add(f), 1, 1, 3, s, 0, 1);
                vertex(q.add(f), 1, 1, 3, s, 0, 1);
            }
        }
    }

    private static double open(double along, double shut) {
        return Mth.clamp((1.15 - shut * 1.25 - along * 0.9 * Math.min(1, shut * 3)) * 2.2, 0, 1);
    }

    private static Vec3 wall(Run c, Crack k, double x, double y, double R, Vec3 cam) {
        return c.at.add(k.n.scale(RADIUS).add(k.x.scale(x)).add(k.y.scale(y)).normalize().scale(R)).subtract(cam);
    }

    /** It flies apart: white to those outside, bits of the void to those who were in it. */
    private static void pieces(Run c, float a, Vec3 cam) {
        if (a >= FLIES || c.broken < GROW) return;
        double R = radius(c.broken);
        int n = 40, m = 11;
        RandomSource r = RandomSource.create(c.owner * 31L + 11);
        begin();
        for (int i = 0; i < n; i++) for (int j = 0; j < m; j++) {
            double a0 = i * Math.PI * 2 / n, a1 = (i + 1) * Math.PI * 2 / n, b0 = j * Math.PI / 2 / m, b1 = (j + 1) * Math.PI / 2 / m;
            Vec3 mid = ball((a0 + a1) / 2, (b0 + b1) / 2), push = mid.scale((0.05 + 0.13 * r.nextDouble()) * (c.voidSeen && r.nextInt(3) == 0 ? -0.6 : 1)).add(0.03 * r.nextGaussian(), 0.06 * r.nextDouble(), 0.03 * r.nextGaussian());
            Vec3 axis = new Vec3(r.nextGaussian(), r.nextGaussian(), r.nextGaussian()).normalize();
            double spin = (0.05 + 0.16 * r.nextDouble()) * a, late = 5 * r.nextDouble(), b = Math.max(0, a - late), small = 1 - Math.pow(Math.min(1, b / (FLIES - 6.0)), 3);
            float seed = r.nextFloat();
            Vec3 o = c.at.add(mid.scale(R)).add(push.scale(b * 1.4)).add(0, -0.016 * b * b, 0).subtract(cam);
            // (corners shared with the pieces next to it, moved at random: splinters, not tiles; one in two is broken across)
            double[][] k = {corner(i, j, n, m, 0, 0), corner(i, j, n, m, 1, 0), corner(i, j, n, m, 1, 1), corner(i, j, n, m, 0, 1)};
            if (r.nextBoolean()) k[3] = k[r.nextInt(2) * 2];
            for (double[] q : k) {
                Vec3 d = ball(q[0], q[1]).subtract(mid).scale(R * 0.96 * small);
                // (turned round its own axis)
                Vec3 e = d.scale(Math.cos(spin)).add(axis.cross(d).scale(Math.sin(spin))).add(axis.scale(axis.dot(d) * (1 - Math.cos(spin))));
                vertex(o.add(e), q[2], q[3], 3, seed, c.voidSeen ? 1 : 0, 1);
            }
        }
        flush(Shade.DOMAIN, true);
    }

    private static double[] corner(int i, int j, int n, int m, int x, int y) {
        int a = (i + x) % n, b = j + y;
        double u = Mth.frac((float) (Math.sin(a * 12.9898 + b * 78.233) * 4375.85)) - 0.5, v = Mth.frac((float) (Math.sin(a * 39.346 + b * 11.135) * 2347.13)) - 0.5;
        return new double[]{(i + x + u * 0.8) * Math.PI * 2 / n, Mth.clamp(b + (b == 0 || b == m ? 0 : v * 0.8), 0, m) * Math.PI / 2 / m, x, y};
    }

    private static void someone(Minecraft mc, PoseStack ps, LivingEntity e, Vec3 cam, float partial, float r, float g, float b, float turn) {
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        buffers.endBatch();
        EntityRenderDispatcher d = mc.getEntityRenderDispatcher();
        Vec3 p = e.getPosition(partial).subtract(cam);
        RenderSystem.setShaderColor(r, g, b, 1f);
        int hurt = e.hurtTime;
        e.hurtTime = 0;
        d.setRenderShadow(false);
        drawing = true;
        // (turn: degrees more than the way they stand, to their right)
        ps.pushPose();
        ps.translate(p.x, p.y, p.z);
        ps.mulPose(Axis.YP.rotationDegrees(-turn));
        ps.translate(-p.x, -p.y, -p.z);
        try {
            d.render(e, p.x, p.y, p.z, Mth.lerp(partial, e.yRotO, e.getYRot()), partial, ps, buffers, LightTexture.FULL_BRIGHT);
            buffers.endBatch();
        } finally {
            ps.popPose();
            drawing = false;
            // (onRender: none till the end of the film)
            e.hurtTime = hurt;
            RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        }
    }

    // ================================================================== what runs into their heads
    private static final String[] FORMULAS = {"e^(i\u03c0) + 1 = 0", "\u222b e^(-x\u00b2) dx = \u221a\u03c0", "a\u00b2 + b\u00b2 = c\u00b2", "\u2211 1/n\u00b2 = \u03c0\u00b2/6", "E = mc\u00b2", "\u2207\u00b7E = \u03c1/\u03b5\u2080",
            "\u0394x\u0394p \u2265 \u0127/2", "lim (1+1/n)^n = e", "i\u0127 \u2202\u03c8/\u2202t = H\u03c8", "x = (-b\u00b1\u221a\u0394)/2a", "\u2207\u00d7B = \u03bc\u2080J", "S = k ln \u03a9", "det(A-\u03bbI) = 0", "f(x) = \u2211 a\u2099x\u207f",
            "G = 8\u03c0T", "sin\u00b2\u03b8 + cos\u00b2\u03b8 = 1", "\u222e F\u00b7dr = 0", "n! \u2248 \u221a(2\u03c0n)(n/e)^n", "\u03b6(s) = \u2211 n^(-s)", "P(A|B) = P(B|A)P(A)/P(B)", "0.999\u2026 = 1", "\u221e - \u221e = ?", "r = 2GM/c\u00b2", "\u2202\u00b2u/\u2202t\u00b2 = c\u00b2\u2207\u00b2u"};

    /** Formulas over each of those held: a short cone that stands on its point, and the point is the head; they turn, sink and run into it. */
    private static void formulas(Minecraft mc, PoseStack ps, Run c, float t, Vec3 cam) {
        Font font = mc.font;
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        var view = mc.gameRenderer.getMainCamera();
        float come = line(OPEN, OPEN + 12, t);
        int shown = 0;
        for (int id : c.victims) {
            if (!(mc.level.getEntity(id) instanceof LivingEntity v) || !v.isAlive() || v == mc.getCameraEntity() && mc.options.getCameraType().isFirstPerson() || ++shown > 24) continue;
            double tall = v.getBbHeight(), size = Mth.clamp(tall / 1.8, 0.5, 2);
            Vec3 way = Vec3.directionFromRotation(0, v.yBodyRot), head = v.getPosition(mc.getFrameTime()).add(0, tall * 0.97, 0).add(way.scale(0.16 * size));
            int n = shown > 8 ? 26 : 60;
            for (int i = 0; i < n; i++) {
                float seed = Mth.frac(i * 0.61803f + id * 0.137f), run = Mth.frac(seed + t * (0.012f + 0.006f * Mth.frac(i * 0.37f)));
                double near = 1 - run, y = 1.55 * near * size, g = i * 2.39996 + t * 0.035 * (i % 2 == 0 ? 1 : 0.7) + run * 2;
                double r = (i % 4 == 0 ? 0.25 + 0.5 * Mth.frac(i * 0.7548f) : 0.88 + 0.12 * Mth.frac(i * 0.7548f)) * 0.82 * size * near; // (most of them on the cone itself)
                float a = come * Math.min(1, run * 6) * (float) Math.min(1, near / 0.05), scale = (float) (0.0105 * size * (0.22 + 0.78 * near));
                if (a < 0.05f) continue;
                Vec3 p = head.add(Math.cos(g) * r, y, Math.sin(g) * r).subtract(cam);
                String s = FORMULAS[(i * 7 + id) % FORMULAS.length];
                ps.pushPose();
                ps.translate(p.x, p.y, p.z);
                ps.mulPose(view.rotation());
                ps.scale(-scale, -scale, scale);
                int col = 0xFFFFFF;
                font.drawInBatch(s, -font.width(s) / 2f, -4, (int) (a * 255) << 24 | col, false, ps.last().pose(), buffers, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
                ps.popPose();
            }
        }
        buffers.endBatch();
    }

    // ================================================================== over the whole screen
    private static void sheet(float r, float g, float b, float a) {
        if (a > 0.004f) GojoHonoredFx.flat(q -> {
            for (int[] k : new int[][]{{-1, -1}, {1, -1}, {1, 1}, {-1, 1}}) q.vertex(k[0], k[1], 0).color(r, g, b, a).endVertex();
        }, false, -1);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onFrame(TickEvent.RenderTickEvent event) {
        if (event.phase != TickEvent.Phase.END || ALL.isEmpty() || Minecraft.getInstance().level == null) return;
        Run c = mine();
        if (c == null) {
            for (Run o : ALL.values()) if (!o.stands() && o.voidSeen) sheet(1, 1, 1, 0.85f * (1 - line(0, 7, o.t + event.renderTickTime - o.broken)));
            return;
        }
        float t = c.t + event.renderTickTime;
        // black at once, then half a second to come out of it
        if (t >= BLACK && t < VOICE) sheet(0, 0, 0, 1 - line(CLEAR, VOICE, t));
        // white: in within four ticks, for ten, out within four
        if (t >= WHITE && t < OPEN + 4) sheet(1, 1, 1, t < OPEN ? line(WHITE, WHITE + 4, t) : 1 - line(OPEN, OPEN + 4, t));
    }

    /** No HUD in the film, only what he says. */
    @SubscribeEvent
    public static void onGui(RenderGuiEvent.Pre event) {
        Run c = filming();
        if (c == null) return;
        event.setCanceled(true);
        float t = c.t + event.getPartialTick();
        if (t >= VOICE && t < VOICE + SPOKEN) SrUltFx.line(event.getGuiGraphics(), Minecraft.getInstance(), t, VOICE, VOICE + SPOKEN, "film.bgblades.gojo_u1", event.getWindow().getGuiScaledWidth(), event.getWindow().getGuiScaledHeight());
    }

    // ================================================================== the strip
    private static RenderTarget stage;
    /** The way he stands in it: side on, looking to the left of the screen. */
    private static final float SIDE = 98;
    /** The tick of his clip for the strip while he is drawn into it (-1 = he is not). */
    private static float posed = -1;

    /** While he is drawn into the strip: his own clip for it in place of the one he plays (BGAnimations). */
    public static void stripPose(yesman.epicfight.api.animation.Pose pose) {
        if (posed < 0) return;
        dev.bgblades.animation.BGAnimations.get(dev.bgblades.combat.CombatAction.GOJO_U1_STRIP).get().getRawPose(posed / 20f).getJointTransformData().forEach(pose::putJointData);
    }

    @SubscribeEvent
    public static void onStrip(RenderGuiEvent.Post event) {
        if (ALL.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (stage != null && ALL.values().stream().noneMatch(c -> c.strip && c.stands() && c.t < GROW)) {
            stage.destroyBuffers();
            stage = null;
        }
        for (Run c : ALL.values()) {
            float t = c.t + event.getPartialTick();
            if (!c.strip || !c.stands() || t >= GROW || !(mc.level.getEntity(c.owner) instanceof LivingEntity a) || !Shade.STRIP.ready()) continue;
            strip(mc, event.getGuiGraphics(), a, t, event.getPartialTick(), event.getWindow().getGuiScaledWidth(), event.getWindow().getGuiScaledHeight());
            return;
        }
    }

    private static void strip(Minecraft mc, GuiGraphics g, LivingEntity a, float t, float partial, int w, int h) {
        g.flush();
        RenderTarget main = mc.getMainRenderTarget();
        // (twice as large as the screen: his edges come out smooth)
        int big = Math.max(main.width, main.height) * 2 <= RenderSystem.maxSupportedTextureSize() ? 2 : 1;
        if (stage == null || stage.width != main.width * big || stage.height != main.height * big) {
            if (stage != null) stage.destroyBuffers();
            stage = new TextureTarget(main.width * big, main.height * big, true, Minecraft.ON_OSX);
            stage.setFilterMode(GL11.GL_LINEAR);
        }
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true); // (off at the end of the HUD: neither cleared nor written, his far side was drawn over his face)
        stage.setClearColor(0, 0, 0, 0);
        stage.clear(Minecraft.ON_OSX);
        stage.bindWrite(true);
        // himself, side on, from the middle of the chest up, right of the middle, leaning back by ten degrees; how he moves: stripPose. Nothing moves in the last 0.4 s
        PoseStack ps = g.pose();
        ps.pushPose();
        float size = h * 0.50f, push = 1 + 0.06f * mix(0, GROW - 8, t);
        ps.translate(w * 0.60f, h * (0.315f + 0.125f * (1 - mix(1.5f, 9, t * 1.5f))), 100);
        ps.mulPose(Axis.ZP.rotationDegrees(10));
        ps.scale(-size * push, size * push, size * push); // (x and z the other way round than in the inventory: with that one his far side came out over his face)
        ps.mulPose(Axis.ZP.rotationDegrees(180));
        ps.mulPose(Axis.XP.rotationDegrees(-4));
        ps.translate(0, -1.50, 0);
        float b = a.yBodyRot, y = a.getYRot(), p = a.getXRot(), ho = a.yHeadRotO, hr = a.yHeadRot, bo = a.yBodyRotO, yo = a.yRotO, po = a.xRotO;
        a.yBodyRot = a.yBodyRotO = a.yHeadRot = a.yHeadRotO = SIDE;
        a.setYRot(SIDE);
        a.yRotO = SIDE;
        a.setXRot(0);
        a.xRotO = 0;
        // (a player's body is turned by Epic Fight, wherever the player looks)
        var patch = yesman.epicfight.world.capabilities.EpicFightCapabilities.getEntityPatch(a, yesman.epicfight.world.capabilities.entitypatch.player.PlayerPatch.class);
        if (patch != null) ps.mulPose(Axis.YP.rotationDegrees(patch.getYRot() - SIDE));
        EntityRenderDispatcher d = mc.getEntityRenderDispatcher();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        // (light from where one looks: with the inventory's his face went dark for a moment as it turned)
        RenderSystem.setShaderLights(new org.joml.Vector3f(-0.35f, -0.75f, 1).normalize(), new org.joml.Vector3f(0.7f, -0.2f, 0.7f).normalize());
        d.setRenderShadow(false);
        drawing = true;
        posed = Math.min(t, GROW - 8);
        try {
            d.render(a, 0, 0, 0, 0, partial, ps, buffers, LightTexture.FULL_BRIGHT);
            buffers.endBatch();
        } finally {
            drawing = false;
            posed = -1;
            d.setRenderShadow(mc.options.entityShadows().get());
            a.yBodyRot = b;
            a.yBodyRotO = bo;
            a.setYRot(y);
            a.yRotO = yo;
            a.setXRot(p);
            a.xRotO = po;
            a.yHeadRot = hr;
            a.yHeadRotO = ho;
            Lighting.setupFor3DItems();
            ps.popPose();
            main.bindWrite(true);
        }
        ShaderInstance s = Shade.STRIP.made;
        s.setSampler("Sampler0", stage.getColorTextureId());
        s.safeGetUniform("Ult").set(t, main.width / (float) main.height, (float) GROW, (float) main.height);
        RenderSystem.setShaderTexture(0, stage.getColorTextureId());
        whole(Shade.STRIP, 0, 0, 0, 1, 1);
        // the two words: side by side in the strip at first, then one over it, one under it
        float f = t * 1.5f, apart = mix(2.5f, 9, f), alpha = 1 - line(28, 50, f);
        if (alpha > 0.02f) {
            word(g, 0, w, h, Mth.lerp(apart, 0.35f, 0.34f), Mth.lerp(apart, 0.462f, 0.175f), alpha);
            word(g, 256, w, h, Mth.lerp(apart, 0.65f, 0.66f), Mth.lerp(apart, 0.452f, 0.478f), alpha);
        }
        // (the depth 'whole' has left would hide the rest of the HUD)
        RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
    }

    private static void word(GuiGraphics g, int v, int w, int h, float x, float y, float alpha) {
        float s = w * 0.1875f / 628f;
        g.pose().pushPose();
        g.pose().translate(x * w, y * h, 200);
        g.pose().scale(s, s, 1);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        g.setColor(1, 1, 1, alpha);
        g.blit(WORDS, -512, -128, 0, v, 1024, 256, 1024, 512);
        g.setColor(1, 1, 1, 1);
        RenderSystem.enableDepthTest();
        g.pose().popPose();
    }

    /** For the tests. */
    public static String debug() {
        StringBuilder s = new StringBuilder();
        for (Run c : ALL.values()) s.append("t=").append(c.t).append(c.stands() ? "" : " broken").append(" inside=").append(c.inside).append(" caught=").append(c.caught).append(" victims=").append(c.victims.size())
                .append(" ghosts=").append(c.ghosts == null ? -1 : c.ghosts.count()).append(" rings=").append(c.rings.size()).append(" swept=").append(swept).append(" cracks=").append(c.cracks.size()).append(" film=").append(filming() == c);
        for (Track t : TRACKS) s.append(" sound=").append(t.getLocation().getPath()).append(String.format(java.util.Locale.ROOT, " vol %.2f", t.getVolume())).append(Minecraft.getInstance().getSoundManager().isActive(t) ? ":on" : ":off");
        for (Shade x : Shade.values()) if (x.broken) s.append(" BROKEN ").append(x.name);
        return s.toString();
    }
}
