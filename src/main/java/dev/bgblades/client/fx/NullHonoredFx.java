package dev.bgblades.client.fx;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;
import dev.bgblades.BGBlades;
import dev.bgblades.client.CamLock;
import dev.bgblades.combat.NullHonoredSystem;
import dev.bgblades.config.CombatConfig;
import dev.bgblades.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.client.CameraType;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

import static dev.bgblades.combat.NullHonoredSystem.*;

/**
 * 0.131: the film of Null's ultimate (NullHonoredSystem has the ticks). Only he sees the film; the others see him rise from where they stand,
 * lying on the air till the column hides him. One line for each shot in shot(). What only he sees: the ground gone (backdrop), himself spread
 * out from above (the clip null_ult_self), himself black in the column, the white, the video. FighterSkin asks here for his eyes, the wind in his
 * hair and the black. Light: the shader null_honored. 0.132 (the user's wishes): the column is the ray of his video "Raggioenergetico"; the others see it
 * being loaded in the sky (loading), a huge glint on him as he opens his eyes (glint) and the world as dark as in a storm (storm).
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, value = Dist.CLIENT)
public final class NullHonoredFx {
    private static final Vec3 UP3 = new Vec3(0, 1, 0);
    private static final ResourceLocation HALF = eyesOf("half"), OPEN = eyesOf("open"), STARE = eyesOf("wide");
    /** The voice: as long as the video. */
    private static final int VOICE = FIRE - VIDEO;
    /** From when the rays fall on him; how much darker the world is round them (only to him). */
    private static final int SHINE = 3;
    private static final float DIM = 0.60f;
    /** How high in the sky the column begins, and where the others see it being loaded; from when; how big the ball gets (blocks, half across). */
    private static final double SKY = 42, BALL = 9.5;
    private static final int LOAD = EYES - 2;
    /** The blue burst the column ends in; how long what it throws away may fly; how long the crumbs of a piece last. */
    private static final int BLOW = FADE + 3, FLIGHT = 90, CRUMBS = 14;
    /** What pulls the pieces down (blocks a tick, every tick); how fast they go round the column (1.25 up to 0.132: too fast for the user). */
    private static final double FALL = 0.045, ORBIT = 0.42;

    private static ResourceLocation eyesOf(String name) {
        return new ResourceLocation(BGBlades.MOD_ID, "textures/entity/null_skin_" + name + ".png");
    }

    private static final class Run {
        final int owner;
        final Vec3 at, fwd, right;
        final float yaw, top;
        final CameraType view;
        final boolean night;
        int t;
        /** The blocks torn from the ground by the column. */
        Bit[] bits;

        Run(int owner, Vec3 at, float yaw, float top, CameraType view, boolean night) {
            this.owner = owner;
            this.at = at;
            this.yaw = yaw;
            this.top = top;
            this.view = view;
            this.night = night;
            fwd = Vec3.directionFromRotation(0, yaw);
            right = new Vec3(-fwd.z, 0, fwd.x);
        }

        /** x = his right, y = over the ground, z = ahead of him. */
        Vec3 p(double x, double y, double z) {
            return at.add(right.scale(x)).add(fwd.scale(z)).add(0, y, 0);
        }

        /** How high he is drawn (a tick behind the clock, as every entity). */
        double high(float t) {
            return height(t - 1, top);
        }
    }

    private static final Map<Integer, Run> ALL = new HashMap<>();

    private NullHonoredFx() {}

    // ================================================================== who, when
    public static boolean playing(LivingEntity e) {
        return ALL.containsKey(e.getId());
    }

    /** The film on this screen: only his own. */
    private static Run filming() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null && CamLock.filming() ? ALL.get(mc.player.getId()) : null;
    }

    static void start(ClientLevel level, int owner, Vec3 at, float yaw, float top) {
        Minecraft mc = Minecraft.getInstance();
        if (!(level.getEntity(owner) instanceof LivingEntity a)) return;
        long day = level.getDayTime() % 24000L;
        Run run = new Run(owner, at, yaw, top, CamLock.typeBefore(mc), day > 12800 && day < 23200);
        ALL.put(owner, run);
        NullCounterFx.FACES.remove(owner);
        place(mc, run, a, 0);
        ready();
        if (a == mc.player && CombatConfig.get().cinematicCamera) CamLock.film(mc, partial -> camera(mc, run, partial), LEN + 2);
    }

    static void end(int owner) {
        Run run = ALL.remove(owner);
        if (run != null) over(Minecraft.getInstance(), run);
    }

    private static void over(Minecraft mc, Run run) {
        SrFilmSound.end(run.owner);
        if (mc.player != null && mc.player.getId() == run.owner && CamLock.filming()) CamLock.stop(mc);
    }

    // ================================================================== what FighterSkin asks for
    /** His body with other eyes, or null. */
    public static ResourceLocation eyes(LivingEntity e, float partial) {
        Run c = ALL.get(e.getId());
        if (c == null) return null;
        float t = c.t + partial;
        // (his own again as soon as the column falls: the user's wish)
        if (t < SPREAD || t >= COLUMN) return null;
        return t < WIDE ? HALF : t < WIDE + 0.7f ? OPEN : STARE;
    }

    /** How hard the wind blows in his hair, from his left (0..1). */
    public static float wind(LivingEntity e, float partial) {
        Run c = ALL.isEmpty() ? null : ALL.get(e.getId());
        if (c == null) return 0;
        float t = c.t + partial;
        return mix(FLOAT - 10, FLOAT, t) * (1 - mix(HOME, DROP + 1, t));
    }

    /** Nothing but a black shape before the light: only to himself. */
    public static boolean black(LivingEntity e) {
        Run c = filming();
        return c != null && c.owner == e.getId() && c.t >= COLUMN && c.t < VIDEO;
    }

    static boolean wantsFace(int id) {
        Run c = ALL.get(id);
        return c != null && (c.t >= SPREAD && c.t < COLUMN || c.t >= FIRE - 4 && c.t <= DROP);
    }

    // ================================================================== the camera
    private static float mix(float from, float to, float t) {
        float u = Mth.clamp((t - from) / (to - from), 0f, 1f);
        return u * u * (3 - 2 * u);
    }

    private static float line(float from, float to, float t) {
        return Mth.clamp((t - from) / (to - from), 0f, 1f);
    }

    /** {where the camera stands, what it looks at, a point it must be seen from}. */
    private static Vec3[] shot(Run c, float t) {
        double h = c.high(t);
        if (t < LIGHT) // over his left shoulder, from his head down to his waist
            return new Vec3[]{c.p(-1.0, 2.22, 0.62 - 0.05 * t / LIGHT), c.p(0.02, 1.50, 0.02), c.p(0, 1.6, 0)};
        if (t < RISE) // five blocks to his left, half his height: all of him and the rays
            return new Vec3[]{c.p(-5, 0.92, 0), c.p(0, 1.55, 0), c.p(0, 1, 0)};
        if (t < FLOAT) // his shins and the ground; it does not follow them
            return new Vec3[]{c.p(-1.95, 0.50, 0.32), c.p(0, 0.40, 0.32), c.p(-0.3, 0.6, 0.1)};
        if (t < SPREAD) { // the third picture: from his left, as high as he is, up with him
            double u = (t - FLOAT) / (SPREAD - FLOAT);
            return new Vec3[]{c.p(-3.9 + 0.15 * u, h + 1.0, 0.0), c.p(0, h + 0.68, -0.02), c.p(0, h + 0.8, 0)};
        }
        if (t < EYES) { // the second picture: straight from above, his head at the top
            double u = (t - SPREAD) / (EYES - SPREAD);
            return new Vec3[]{c.p(0, h + 3.55 + 0.25 * u, 0.0), c.p(0, h + 0.75, -0.03), c.p(0, h + 1.1, 0)};
        }
        if (t < COLUMN) { // the fourth: his eyes
            Vec3[] f = face(c, t);
            Vec3 mid = f[0].subtract(f[2].scale(0.085)).add(f[2].cross(f[1]).scale(-0.021));
            double near = 0.45 - 0.03 * line(EYES, WIDE, t);
            return new Vec3[]{mid.add(f[1].scale(near)), mid, mid.add(f[1].scale(0.2))};
        }
        if (t < VIDEO) { // the fifth: on his left, then evenly to before him and back (the user's wish), till the whole column is in the picture
            double u = line(MOVE, FINAL, t), high = Math.min(10, c.top + 2);
            Vec3 a = c.p(-3, h + 0.95, 0), b = c.p(0, high, 17.3 + RADIUS);
            return new Vec3[]{a.lerp(b, u), c.p(0, h + 0.75, 0).lerp(c.p(0, high, 0), u), c.p(0, Mth.lerp(u, h + 0.95, high), 0)};
        }
        double f = (t - VIDEO) * 1.5; // (frame of the video)
        if (t < CUT) {
            double u = f / 56;
            return new Vec3[]{c.p(0.35 + 0.14 * u, h + 1.40, 5.7), c.p(0.36 + 0.14 * u, h + 0.72, 0), c.p(0, h + 1.2, 0.3)};
        }
        // close: from his chest up to his face, there it stays
        double u = 1 - Math.pow(1 - Mth.clamp((f - 60) / 40.0, 0, 1), 2.4), slow = Mth.clamp((f - 60) / 104.0, 0, 1);
        return new Vec3[]{c.p(0.06, h + Mth.lerp(u, 1.02, 1.42), 2.15 - 0.10 * slow), c.p(0.06, h + Mth.lerp(u, 0.80, 1.50), 0), c.p(0, h + 1.5, 0.5)};
    }

    private static double fov(float t) {
        if (t < LIGHT) return 62;
        if (t < RISE) return 55;
        if (t < FLOAT) return 45;
        if (t < SPREAD) return 48;
        if (t < EYES) return 50;
        if (t < COLUMN) return 34;
        if (t < VIDEO) return 61;
        return t < CUT ? 40 : 37;
    }

    private static Vec3[] camera(Minecraft mc, Run c, float partial) {
        float t = c.t + partial, own = line(BACK, HOME, t);
        Vec3[] s = shot(c, Math.min(t, BACK));
        Vec3 at = s[0], look = s[1];
        if (own <= 0f) {
            Vec3 free = NullCounterFx.clear(mc, s[2], at);
            if (t >= SPREAD && t < EYES) { // (straight under a ceiling, of glass too)
                var hit = mc.level.clip(new net.minecraft.world.level.ClipContext(s[2], at, net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, mc.player));
                if (hit.getType() != net.minecraft.world.phys.HitResult.Type.MISS) free = hit.getLocation().subtract(0, 0.3, 0);
            }
            return new Vec3[]{free, look};
        }
        // back to his own view, evenly (as at the end of the first ability)
        Vec3 eye = mc.player.getEyePosition(partial), d = look.subtract(at).normalize();
        float yaw = (float) (Mth.atan2(-d.x, d.z) * Mth.RAD_TO_DEG), pitch = (float) (-Mth.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)) * Mth.RAD_TO_DEG);
        Vec3 first = c.p(0, c.high(BACK) + mc.player.getEyeHeight(), 0);
        double r = first.subtract(at).dot(d);
        Vec3 left = at.subtract(first.subtract(d.scale(r)));
        float[] home = CamLock.home(mc, c.view, partial);
        float turn = Mth.wrapDegrees(home[0] - yaw);
        Vec3 way = Vec3.directionFromRotation(Mth.lerp(own, pitch, home[1]), yaw + turn * own);
        // (round him, never through him: farther out half way)
        double back = Mth.lerp(own, r, home[2]) + (c.view.isFirstPerson() ? 0 : 0.8 * Math.sin(Math.PI * own));
        Vec3 pos = NullCounterFx.clear(mc, eye, eye.subtract(way.scale(back)).add(left.scale(1 - own)));
        return new Vec3[]{pos, pos.add(way.scale(4))};
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onFov(ViewportEvent.ComputeFov event) {
        Run c = filming();
        if (c == null || !event.usedConfiguredFov()) return;
        float t = (float) (c.t + event.getPartialTick());
        event.setFOV(Mth.lerp(line(BACK, HOME, t), fov(Math.min(t, BACK)), event.getFOV()));
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onAngles(ViewportEvent.ComputeCameraAngles event) {
        Run c = filming();
        if (c == null) {
            if (ALL.isEmpty() || CamLock.filming()) return;
            // the others feel it too, the more the nearer they are
            for (Run o : ALL.values()) {
                float t = (float) (o.t + event.getPartialTick());
                if (t >= COLUMN && t < VIDEO + 3) tremble(event, t, felt(o, t, event.getCamera().getPosition()));
            }
            return;
        }
        float t = (float) (c.t + event.getPartialTick());
        if (t >= EYES && t < COLUMN) {
            // his face upright in the picture, whichever way he lies
            Vec3[] f = face(c, t);
            Vec3 d = f[1].scale(-1), up = f[2].cross(f[1]), r0 = d.cross(UP3);
            if (r0.lengthSqr() < 1e-8) return;
            r0 = r0.normalize();
            event.setRoll((float) (Mth.atan2(up.dot(r0), up.dot(r0.cross(d))) * Mth.RAD_TO_DEG));
        } else if (t >= COLUMN && t < VIDEO + 3) {
            tremble(event, t, shake(t));
        }
    }

    /** How hard the column shakes the picture (degrees): more and more, over when all is white. */
    private static float shake(float t) {
        float k = line(COLUMN, WHITE, t);
        return (0.45f + 2.3f * k * Mth.sqrt(k)) * (1 - line(WHITE, VIDEO + 3, t));
    }

    /** The same for somebody who stands by: half as much again at its foot, less and less away from it, nothing from 56 blocks on. */
    private static float felt(Run c, float t, Vec3 eye) {
        Vec3 d = eye.subtract(c.at);
        double up = Math.max(0, d.y - c.top - 6), away = Math.max(0, Math.sqrt(d.x * d.x + d.z * d.z + up * up) - RADIUS);
        double near = Mth.clamp(1 - away / 56, 0, 1);
        return shake(t) * 1.5f * (float) (near * near);
    }

    private static void tremble(ViewportEvent.ComputeCameraAngles event, float t, float a) {
        if (a <= 0) return;
        event.setYaw(event.getYaw() + a * (0.6f * Mth.sin(t * 2.9f) + 0.4f * Mth.sin(t * 5.3f + 1)));
        event.setPitch(event.getPitch() + a * (0.6f * Mth.sin(t * 3.3f + 2) + 0.4f * Mth.sin(t * 6.1f)));
        event.setRoll(event.getRoll() + a * 0.5f * Mth.sin(t * 2.3f + 4));
    }

    /** In his film nobody else is in the picture; the others do not see him in the column. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLiving(RenderLivingEvent.Pre<?, ?> event) {
        if (ALL.isEmpty()) return;
        LivingEntity e = event.getEntity();
        Run film = filming(), c = ALL.get(e.getId());
        if (film != null) {
            if (e.getId() != film.owner) {
                if (film.t < DROP) event.setCanceled(true);
            } else if (film.view.isFirstPerson() && film.t >= BACK
                    && Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().distanceTo(e.getEyePosition(event.getPartialTick())) < 0.8) event.setCanceled(true);
        } else if (c != null && c.t >= COLUMN + 2 && c.t < FADE + 6) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onNameTag(net.minecraftforge.client.event.RenderNameTagEvent event) {
        Run c = ALL.isEmpty() ? null : ALL.get(event.getEntity().getId());
        if (filming() != null || c != null && c.t >= COLUMN && c.t < FADE + 6) event.setResult(net.minecraftforge.eventbus.api.Event.Result.DENY);
    }

    // ================================================================== the ticks
    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || mc.isPaused()) return;
        if (mc.level == null) {
            ALL.clear();
            noClouds(mc);
            return;
        }
        Iterator<Run> it = ALL.values().iterator();
        while (it.hasNext()) {
            Run c = it.next();
            int t = ++c.t;
            if (!(mc.level.getEntity(c.owner) instanceof LivingEntity a) || !a.isAlive() || t > LEN + 4) {
                it.remove();
                over(mc, c);
                continue;
            }
            place(mc, c, a, t);
            play(mc, mc.level, c, a, t);
            // (the camera is where the game itself would have it by now)
            if (t == DOWN + 5 && a == mc.player && filming() == c) CamLock.stop(mc);
        }
        noClouds(mc);
    }

    private static void place(Minecraft mc, Run c, LivingEntity a, int t) {
        if (t > DOWN + 6) return;
        Vec3 p = c.at.add(0, height(t, c.top), 0);
        boolean mine = a == mc.player;
        if (mine && t > DOWN) {
            a.setDeltaMovement(0, Math.min(0, a.getDeltaMovement().y), 0);
            if (mc.getCameraEntity() != a) tell(mc);
            return;
        }
        a.setPos(p.x, p.y, p.z);
        a.setDeltaMovement(Vec3.ZERO);
        a.fallDistance = 0;
        a.setYBodyRot(c.yaw);
        a.yBodyRotO = c.yaw;
        if (!mine) {
            a.setYRot(c.yaw);
            a.yRotO = c.yaw;
            a.setYHeadRot(c.yaw);
            if (a instanceof net.minecraft.world.entity.player.Player) a.yHeadRotO = c.yaw;
            return;
        }
        a.setOnGround(t <= RISE || t >= DOWN);
        if (t > 0) tell(mc);
    }

    /** While the camera is not the player the game does not send where he is. */
    private static void tell(Minecraft mc) {
        var p = mc.player;
        if (mc.getCameraEntity() != p) p.connection.send(new net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.PosRot(p.getX(), p.getY(), p.getZ(), p.getYRot(), p.getXRot(), p.onGround()));
    }

    /** Heard from where it is; in the film from where the camera is. */
    private static void sound(Minecraft mc, Run c, Vec3 p, net.minecraft.sounds.SoundEvent s, float vol, float pitch) {
        NullFx.sound(mc.level, filming() == c ? mc.gameRenderer.getMainCamera().getPosition() : p, s, vol, pitch);
    }

    private static void play(Minecraft mc, ClientLevel level, Run c, LivingEntity a, int t) {
        RandomSource r = level.random;
        boolean mine = filming() == c;
        Vec3 body = c.p(0, height(t, c.top) + 0.9, 0);
        if (t == SHINE) {
            sound(mc, c, body, SoundEvents.AMETHYST_BLOCK_RESONATE, 1.0f, c.night ? 0.8f : 1.1f);
            sound(mc, c, body, SoundEvents.BEACON_ACTIVATE, 0.35f, 1.6f);
        }
        if (t > LIGHT + 4 && t < FLOAT - 26 && t % 3 == 0) { // motes in the light
            double g = r.nextDouble() * Math.PI * 2, d = 0.95 * Math.sqrt(r.nextDouble());
            NullFx.Piece m = NullFx.add(c.p(Math.cos(g) * d, 0.2 + 3.2 * r.nextDouble(), Math.sin(g) * d), NullFx.GLOW, 0.05f, 0.03f, 0, 26, 0.9f, c.night ? NullFx.PALE : GOLD);
            m.vel = new Vec3(0.004 * r.nextGaussian(), 0.010 + 0.01 * r.nextDouble(), 0.004 * r.nextGaussian());
            m.light = true;
            m.hold = 0.5f;
        }
        if (t == RISE + 3) sound(mc, c, body, SoundEvents.BEACON_AMBIENT, 0.9f, 0.7f);
        if (t == RISE + 8) for (int i = 0; i < 12; i++) { // the dust his feet leave
            double g = i * Math.PI / 6;
            NullFx.puff(r, c.p(0.3 * Math.cos(g), 0.05, 0.3 * Math.sin(g)), new Vec3(Math.cos(g) * 0.03, 0.006, Math.sin(g) * 0.03), 0.4f, 14, 0.35f);
        }
        if (t == EYES + 2 || t == EYES + 12) sound(mc, c, body, SoundEvents.WARDEN_HEARTBEAT, 1.2f, 0.7f);
        if (t == WIDE && mine) {
            sound(mc, c, body, SoundEvents.AMETHYST_CLUSTER_BREAK, 1.0f, 1.9f);
            sound(mc, c, body, SoundEvents.TRIDENT_RETURN, 0.8f, 1.9f);
        }
        if (!mine && (t == LOAD + 1 || t == LOAD + 12)) sound(mc, c, c.p(0, SKY * 0.6, 0), SoundEvents.RESPAWN_ANCHOR_CHARGE, 2.0f, t < LOAD + 9 ? 0.5f : 0.7f);
        if (t >= COLUMN && t < FADE + 10) column(mc, level, c, t, r, mine);
        if (t > BLOW && t <= BLOW + FLIGHT + 1 && filming() == null) crumble(level, c, t, r);
        if (t == VIDEO) SrFilmSound.start(ModSounds.NULL_HONORED.get(), c.owner, c.owner);
        if (t == FIRE) SrFilmSound.end(c.owner);
        if (t >= FIRE && t < DROP) burn(mc, level, c, t, r);
        if (t == DROP || t == DOWN) drop(level, c, t, r);
    }

    private static final float[] GOLD = {1f, 0.85f, 0.55f};

    private static void column(Minecraft mc, ClientLevel level, Run c, int t, RandomSource r, boolean mine) {
        Vec3 foot = c.p(0, 0.08, 0);
        if (t == COLUMN) {
            c.bits = bitsOf(level, c);
            sound(mc, c, foot, SoundEvents.LIGHTNING_BOLT_THUNDER, 2.2f, 1.3f);
            sound(mc, c, foot, SoundEvents.WARDEN_SONIC_BOOM, 2.0f, 0.6f);
            sound(mc, c, foot, SoundEvents.BEACON_POWER_SELECT, 2.0f, 0.5f);
        }
        if (t == COLUMN + 2) {
            NullFx.ring(foot, UP3, 7f, 28f, 0, 12, 0.95f, NullFx.WHITE);
            NullFx.ring(foot.add(0, 0.05, 0), UP3, 6f, 20f, 2, 13, 0.8f, NullFx.SKY);
            Distortion.add(foot.add(0, 0.4, 0), UP3, 7f, 26f, NullFx.real(), 12, 1f);
            NullFx.stones(level, foot, 40, 0.5);
        }
        if (t >= COLUMN + 2 && t < FADE) {
            if (t % 6 == 0) sound(mc, c, foot, SoundEvents.LIGHTNING_BOLT_IMPACT, 1.1f, 0.7f + 0.3f * r.nextFloat());
            for (int i = 0; i < 6; i++) { // dust driven away from its foot, sparks thrown up round it
                double g = r.nextDouble() * Math.PI * 2;
                Vec3 o = round(g), on = round(g + Math.PI / 2);
                NullFx.puff(r, foot.add(o.scale(RADIUS + 0.4 + 2.5 * r.nextDouble())), on.scale(0.55).add(o.scale(0.10)).add(0, 0.06, 0), 2.2f, 14, 0.5f);
                NullFx.Piece s = NullFx.dart(foot.add(o.scale(RADIUS + 0.1 + 1.2 * r.nextDouble())), o.scale(0.5).add(0, 1, 0), NullFx.STREAK, 0.8f, 2.4f, 0.06f, 0, 8, 0.9f);
                s.col = r.nextBoolean() ? NullFx.WHITE : NullFx.SKY;
                s.vel = on.scale(0.30).add(0, 0.35, 0);
            }
        }
        if (t == BLOW) throwOff(level, c, r);
        if (t == BLOW) {
            // it closes: small blue bursts all along where it was
            sound(mc, c, foot, SoundEvents.GENERIC_EXPLODE, 2.0f, 1.2f);
            sound(mc, c, foot, SoundEvents.BEACON_DEACTIVATE, 1.5f, 1.3f);
            for (int i = 0; i < 15; i++) {
                Vec3 p = c.p(0, 0.6 + i * 1.5, 0);
                NullFx.ring(p, UP3, 1f, 11f + 3f * r.nextFloat(), r.nextFloat() * 2, 9, 0.8f, i % 2 == 0 ? NullFx.SKY : NullFx.WHITE);
                for (int k = 0; k < 6; k++) {
                    double g = r.nextDouble() * Math.PI * 2;
                    Vec3 o = new Vec3(Math.cos(g), 0.6 * r.nextGaussian(), Math.sin(g)).normalize();
                    NullFx.Piece s = NullFx.dart(p.add(o.scale(0.7)), o, NullFx.STREAK, 0.6f, 2.2f, 0.09f, r.nextFloat(), 8 + r.nextInt(4), 1f);
                    s.col = NullFx.SKY;
                    s.vel = o.scale(0.8);
                    NullFx.Piece b = NullFx.add(p.add(o.scale(0.6)), NullFx.GLOW, 2.2f, 0.4f, r.nextFloat() * 2, 8 + r.nextInt(5), 0.9f, NullFx.SKY);
                    b.vel = o.scale(0.4);
                    b.light = true;
                }
            }
        }
    }

    /** His right eye takes fire, as in his counter. */
    private static void burn(Minecraft mc, ClientLevel level, Run c, int t, RandomSource r) {
        Vec3[] f = face(c, t);
        if (t == FIRE) {
            sound(mc, c, f[0], SoundEvents.FIRECHARGE_USE, 0.9f, 1.5f);
            sound(mc, c, f[0], SoundEvents.AMETHYST_CLUSTER_BREAK, 0.8f, 1.7f);
            for (int i = 0; i < 12; i++) {
                double g = i * Math.PI / 6 + 0.2 * r.nextGaussian();
                Vec3 o = f[2].scale(Math.cos(g)).add(f[2].cross(f[1]).scale(Math.sin(g))).add(f[1].scale(0.3));
                NullFlame.lick(f[0].add(o.scale(0.05)), o.scale(0.016 + 0.014 * r.nextDouble()), 0.05f + 0.04f * r.nextFloat(), r.nextFloat(), 6 + r.nextInt(4));
                NullFx.Piece s = NullFx.add(f[0].add(o.scale(0.05)), NullFx.GLOW, 0.06f, 0.02f, 0, 9 + r.nextInt(5), 1f, NullFx.SKY);
                s.vel = o.scale(0.03 + 0.03 * r.nextDouble());
                s.light = true;
            }
        }
        if (filming() == c && c.view.isFirstPerson() && t > BACK + 5) return; // (it would hang before his own eyes)
        Vec3 p = NullCounterFx.cling(f, 0.15 + 0.55 * r.nextDouble(), t);
        if (t % 2 == 0) NullFlame.lick(p, f[2].scale(0.022).add(0, 0.012, 0), 0.06f + 0.04f * r.nextFloat(), r.nextFloat(), 5 + r.nextInt(3));
        NullFx.Piece s = NullFx.add(p.add(NullFx.sph(r, 0.04)), NullFx.GLOW, 0.05f, 0.02f, 0, 8, 1f, NullFx.SKY);
        s.vel = f[2].scale(0.03).add(0, 0.012 + 0.012 * r.nextGaussian(), 0);
        s.light = true;
    }

    /** Down, as at the end of his counter; the fire of the eye stays behind, torn into sparks. */
    private static void drop(ClientLevel level, Run c, int t, RandomSource r) {
        Vec3 hip = c.p(0, height(DROP, c.top) + 0.8, 0), o = c.at;
        if (t == DROP) {
            NullFx.ring(hip, UP3, 0.4f, 2.2f, 0, 7, 0.7f, NullFx.WHITE);
            NullFx.sound(level, hip, SoundEvents.PLAYER_ATTACK_SWEEP, 1.0f, 1.5f);
            Vec3[] f = face(c, t);
            for (int i = 0; i < 18; i++) {
                NullFx.Piece s = NullFx.add(NullCounterFx.cling(f, 0.8 * i / 18, t).add(NullFx.sph(r, 0.08)), NullFx.GLOW, 0.08f, 0.03f, 0, 8 + r.nextInt(6), 1f, r.nextInt(3) == 0 ? NullFx.WHITE : NullFx.SKY);
                s.vel = new Vec3(0.01 * r.nextGaussian(), -0.05, 0.01 * r.nextGaussian());
                s.light = true;
            }
            return;
        }
        for (int i = 0; i < 16 + (int) (c.top * 2); i++) {
            Vec3 p = o.add(r.nextGaussian() * 0.28, 0.3 + r.nextDouble() * (c.top + 1.4), r.nextGaussian() * 0.28);
            NullFx.dart(p, new Vec3(0, -1, 0), NullFx.STREAK, 1.6f, 0.9f, 0.06f, 0, 5 + r.nextInt(3), 0.85f);
        }
        NullFx.ring(o.add(0, 0.07, 0), UP3, 0.6f, 4.4f, 0, 9, 0.9f, NullFx.WHITE);
        NullFx.ring(o.add(0, 0.11, 0), UP3, 0.4f, 2.6f, 1.2f, 9, 0.6f, NullFx.PALE);
        for (int i = 0; i < 16; i++) {
            double g = (i + r.nextDouble()) * Math.PI / 8;
            Vec3 w = new Vec3(Math.cos(g), 0, Math.sin(g));
            NullFx.puff(r, o.add(w.scale(0.5)).add(0, 0.1, 0), w.scale(0.11 + 0.05 * r.nextDouble()).add(0, 0.015, 0), 0.8f, 11 + r.nextInt(6), 0.5f);
        }
        NullFx.stones(level, o, 16, 0.2);
        EffectsManager.shakeOnly(o, 0.7f, 7);
        NullFx.sound(level, o, ModSounds.LAND_HEAVY.get(), 1.0f, 1.0f);
    }

    // ================================================================== his face
    /** {his right eye, straight out of his face, his right}, as he was drawn last. */
    private static Vec3[] face(Run c, float t) {
        Vec3[] f = NullCounterFx.FACES.get(c.owner);
        if (f != null) return f;
        double h = c.high(t);
        return t < COLUMN ? new Vec3[]{c.p(0.085, h + 0.96, -0.86), new Vec3(0, 1, 0), c.right} : new Vec3[]{c.p(0.085, h + 1.62, 0.25), c.fwd, c.right};
    }

    static boolean lit() {
        for (Run c : ALL.values()) if (c.t >= FIRE - 1 && c.t < DROP) return true;
        return false;
    }

    /** Every frame: the fire on his right eye (drawn by NullFlame, called by NullFx). */
    static void fire(Vec3 cam, float partial) {
        for (Run c : ALL.values()) {
            float t = c.t + partial, on = line(FIRE - 0.5f, FIRE + 2.5f, t);
            if (on <= 0 || t >= DROP) continue;
            Vec3[] f = face(c, t);
            if (filming() == c && c.view.isFirstPerson() && t > BACK && cam.distanceTo(c.p(0, c.high(t) + 1.62, 0)) < 0.9) continue;
            NullCounterFx.near(f, cam, t, on);
        }
    }

    // ================================================================== the light (shader null_honored)
    private static ShaderInstance shader;
    private static boolean broken;
    private static BufferBuilder out;
    private static PoseStack.Pose pose;

    private static boolean ready() {
        if (shader != null) return true;
        if (broken) return false;
        try {
            shader = new ShaderInstance(Minecraft.getInstance().getResourceManager(), new ResourceLocation(BGBlades.MOD_ID, "null_honored"), DefaultVertexFormat.POSITION_TEX_COLOR);
        } catch (Throwable ex) {
            broken = true;
            BGBlades.LOGGER.warn("[bgblades] honored shader not loaded: {}", ex.toString());
        }
        return shader != null;
    }

    private static void vertex(Vec3 q, double u, double v, int kind, float seed, float l, float force) {
        out.vertex(pose.pose(), (float) q.x, (float) q.y, (float) q.z).uv((float) u, (float) v).color(Mth.clamp(seed, 0f, 1f), Mth.clamp(l, 0f, 1f), kind / 16f, Mth.clamp(force, 0f, 1f)).endVertex();
    }

    private static void begin() {
        out = Tesselator.getInstance().getBuilder();
        out.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
    }

    /** From where the column is seen: round it (radians), over its ground, how far away (blocks). */
    private static float round, high, away;

    private static void flush(float time) {
        SrComboFx.resync();
        RenderSystem.enableBlend();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(() -> shader);
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        shader.safeGetUniform("Ult").set(time % 4096f, round, high, away);
        BufferUploader.drawWithShader(out.end());
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        SrComboFx.resync();
    }

    /** Upright, turned to the camera round its own axis; wide = half its width, seen as u = -edge..edge; v0, v1 at its two ends. */
    private static void pillar(Vec3 cam, Vec3 foot, double tall, double wide, double edge, double v0, double v1, int kind, float seed, float l, float force) {
        Vec3 q = foot.subtract(cam), n = new Vec3(q.x, 0, q.z);
        if (n.lengthSqr() < 1e-4) n = new Vec3(1, 0, 0);
        Vec3 side = n.normalize().cross(UP3).scale(wide), top = q.add(0, tall, 0);
        vertex(q.subtract(side), -edge, v0, kind, seed, l, force);
        vertex(q.add(side), edge, v0, kind, seed, l, force);
        vertex(top.add(side), edge, v1, kind, seed, l, force);
        vertex(top.subtract(side), -edge, v1, kind, seed, l, force);
    }

    private static void disc(Vec3 cam, Vec3 at, double size, int kind, float seed, float l, float force) {
        Vec3 q = at.subtract(cam);
        for (int[] k : new int[][]{{-1, -1}, {1, -1}, {1, 1}, {-1, 1}}) vertex(q.add(k[0] * size, 0, k[1] * size), k[0], k[1], kind, seed, l, force);
    }

    private static void card(Vec3 cam, Vec3 at, double size, int kind, float force) {
        card(cam, at, size, kind, 0.3f, 0, force);
    }

    private static void card(Vec3 cam, Vec3 at, double size, int kind, float seed, float l, float force) {
        Vec3 q = at.subtract(cam);
        var c = Minecraft.getInstance().gameRenderer.getMainCamera();
        Vec3 x = new Vec3(c.getLeftVector()).scale(size), y = new Vec3(c.getUpVector()).scale(size);
        for (int[] k : new int[][]{{-1, -1}, {1, -1}, {1, 1}, {-1, 1}}) vertex(q.add(x.scale(k[0])).add(y.scale(k[1])), k[0], k[1], kind, seed, l, force);
    }

    /** How wide the column is now (1 = whole). */
    private static float open(float t) {
        float in = line(COLUMN - 0.2f, COLUMN + 1.2f, t), u = line(FADE, FADE + 7, t);
        return in * (1 - u * u * (3 - 2 * u));
    }

    /** Round the column, against the clock seen from above. */
    private static Vec3 round(double g) {
        return new Vec3(Math.cos(g), 0, -Math.sin(g));
    }

    /** How much wider than its radius a cylinder looks from so far away (from close by no more than this). */
    private static double swell(double away, double wide) {
        return 1 / Math.sqrt(1 - Math.min(0.6, wide * wide / Math.max(1e-3, away * away)));
    }

    /** The column, as the ray in the user's video: its burst in the sky, itself, the one on the ground, small lightning that springs from it. */
    private static void beam(Run c, float t, Vec3 cam) {
        float w = open(t), shut = line(FADE, FADE + 7, t);
        if (w <= 0.01f) return;
        // (it comes down from the sky in two ticks)
        double low = SKY * (1 - line(COLUMN - 0.4f, COLUMN + 1.6f, t)), from = low <= 0 ? -1 : low, away = cam.subtract(c.at).horizontalDistance(), wide = RADIUS * w * swell(away, RADIUS * w);
        float foot = line(COLUMN + 1.2f, COLUMN + 2.2f, t) * (1 - shut);
        if (low <= 0) disc(cam, c.p(0, 0.09, 0), 24, 4, 0.4f, 0, line(COLUMN + 1.5f, COLUMN + 4, t) * (1 - shut));
        NullHonoredFx.round = (float) Mth.atan2(cam.z - c.at.z, cam.x - c.at.x);
        NullHonoredFx.high = (float) (cam.y - c.at.y);
        NullHonoredFx.away = (float) away;
        if (low <= 0) hoops(c, t, cam, wide, 1 - shut, false);
        pillar(cam, c.p(0, from, 0), SKY - from, wide * 3, 3, from, SKY, 7, 0.35f, shut, 1f);
        if (low <= 0) hoops(c, t, cam, wide, 1 - shut, true);
        // small bolts that leave its edge and come back to it
        RandomSource r = RandomSource.create((long) (t / 1.5f) * 7919L + 5);
        if (low <= 0) for (int i = 0; i < 7; i++) {
            Vec3 to = cam.subtract(c.at).multiply(1, 0, 1).normalize(), side = to.cross(UP3).scale(r.nextBoolean() ? 1 : -1);
            double y = 2 + (SKY - 6) * r.nextDouble(), tall = 2.5 + 4 * r.nextDouble(), out = 0.8 + 2.2 * r.nextDouble();
            Vec3[] way = new Vec3[9];
            for (int k = 0; k < 9; k++) way[k] = c.at.add(side.scale(wide * 0.98 + out * Math.sin(Math.PI * k / 8) + 0.30 * r.nextGaussian())).add(0, y + tall * k / 8 + 0.25 * r.nextGaussian(), 0);
            spark(way, cam, 0.55, 1 - shut);
        }
        // the long needles that shoot along it
        RandomSource n = RandomSource.create((long) (t / 3f) * 7919L + 3);
        double run = t / 3f - Math.floor(t / 3f);
        if (low <= 0) for (int i = 0; i < 9; i++) {
            Vec3 o = round(n.nextDouble() * Math.PI * 2).scale(RADIUS * (1.5 + 1.1 * n.nextDouble()));
            double y = 6 + (SKY - 8) * n.nextDouble() - 7 * run, tall = 5 + 5 * n.nextDouble();
            Vec3[] way = new Vec3[7];
            for (int k = 0; k < 7; k++) way[k] = c.at.add(o.scale(1 + 0.006 * k)).add(0, y - tall * k / 6, 0);
            if (way[3].distanceTo(cam) > 9 && y - tall > 0) spark(way, cam, 0.26, (float) (1 - run * run) * (1 - shut));
        }
        Vec3 sky = c.p(0, SKY, 0);
        double burst = (17 + 2.5 * Math.sin(t * 2.7)) * w;
        card(cam, sky, burst, 8, 0.6f, 0, 1f);
        if (low > 0) card(cam, c.p(0, low, 0), 15 * w, 8, 0.4f, 0, 1f); // (its head as it comes down)
        if (foot > 0) disc(cam, c.p(0, 0.13, 0), 17 * foot, 8, 0.3f, 0, 1f);
        // (before its foot, so that this one is not seen cut off)
        if (foot > 0) card(cam, c.at.add(cam.subtract(c.at).multiply(1, 0, 1).normalize().scale(Math.min(RADIUS * 0.85, away * 0.5))).add(0, 1.0, 0), 13.5 * foot * (0.92 + 0.10 * Math.sin(t * 3.1)), 8, 0.2f, 0, 1f);
        float u = line(COLUMN + 0.5f, COLUMN + 9, t);
        if (u > 0 && u < 1) {
            card(cam, sky, 20 + 26 * Math.sqrt(u), 10, 0.1f, u, 1f);
            if (foot > 0) card(cam, c.p(0, 2, 0), 16 + 20 * Math.sqrt(u), 10, 0.55f, u, 1f);
        }
    }

    /** Open rings of light that run down round it, wider and wider: their far halves behind it (near = false), their near ones before it. */
    private static void hoops(Run c, float t, Vec3 cam, double wide, float force, boolean near) {
        Vec3 eye = cam.subtract(c.at).multiply(1, 0, 1);
        for (int i = 0; i < 3; i++) {
            double u = (t - COLUMN) / 21 + i / 3.0, on = u - Math.floor(u), y = 1.5 + (SKY - 6) * (1 - on), size = wide * (1.10 + 0.30 * on), g0 = Math.floor(u) * 2.1 + i * 2.4 + t * 0.10;
            float k = force * (float) (Math.min(1, on * 7) * Math.min(1, (1 - on) * 5));
            if (k <= 0.02f) continue;
            Vec3[] way = new Vec3[73];
            for (int n = 0; n < way.length; n++) way[n] = c.at.add(round(g0 + n * Math.PI * 1.75 / 72).scale(size)).add(0, y, 0);
            ribbon(way, cam, eye, c.at, 0.42, k * (near ? 1f : 0.7f), near);
        }
    }

    /** The ball the others see in the sky while he opens his eyes: it grows and grows, till the column shoots out of it. */
    private static void loading(Run c, float t, Vec3 cam) {
        float u = line(LOAD, COLUMN, t), go = line(COLUMN - 0.5f, COLUMN + 2, t);
        if (u <= 0 || go >= 1) return;
        Vec3 at = c.p(0, SKY, 0);
        // (it trembles, and swells for an instant as it goes off)
        double size = (0.5 + (BALL - 0.5) * Math.pow(u, 1.25)) * (1 + 0.05 * Math.sin(t * 4.1)) * (1 + 0.45 * Math.sin(Math.PI * go));
        boolean splash = (int) t % 2 == 1;
        card(cam, at, size * (splash ? 0.90 : 1) / 0.42, 9, 0.5f, splash ? 1 : 0, 1 - go * go);
        RandomSource r = RandomSource.create((long) (t / 1.5f) * 7919L + 11);
        var view = Minecraft.getInstance().gameRenderer.getMainCamera();
        Vec3 x = new Vec3(view.getLeftVector()), y = new Vec3(view.getUpVector()), near = cam.subtract(at).normalize().scale(0.6);
        for (int i = 0; i < 5; i++) { // lightning out of it
            double g = r.nextDouble() * Math.PI * 2, bend = 0.5 * r.nextGaussian();
            Vec3[] way = new Vec3[10];
            for (int k = 0; k < 10; k++) {
                double d = size * (0.95 + 1.5 * k / 9), a = g + bend * k / 9 + 0.10 * r.nextGaussian();
                way[k] = at.add(near).add(x.scale(Math.cos(a) * d)).add(y.scale(Math.sin(a) * d));
            }
            spark(way, cam, 0.12 * size, (1 - go) * Math.min(1, u * 6));
        }
    }

    /** All of a strip of lightning, whichever side it is on. */
    private static void spark(Vec3[] way, Vec3 cam, double thick, float force) {
        ribbon(way, cam, UP3, new Vec3(0, -1e6, 0), thick, force, true);
    }

    /** One huge glint on him for whoever looks at him as he opens his eyes: always turned to the one who looks, there and gone as the two small ones. */
    private static void glint(Run c, float t, Vec3 cam) {
        float k = 1 - Math.abs(t - WIDE - 0.8f) / 1.2f;
        if (k <= 0) return;
        Vec3 him = c.p(0, c.high(t) + 0.9, 0), d = him.subtract(cam);
        double far = d.length(), look = new Vec3(Minecraft.getInstance().gameRenderer.getMainCamera().getLookVector()).dot(d.scale(1 / far));
        float seen = mix(0.55f, 0.82f, (float) look); // (from 57 degrees off to 35)
        if (seen <= 0) return;
        Vec3 at = cam.add(d.scale(Math.max(0.5, far - 1.5) / far));
        double size = Math.max(7, far * 0.95) * (0.6 + 0.4 * k);
        for (double part : new double[]{1, 0.6, 0.3}) card(cam, at, size * part, 6, 0.3f, 0, k * seen);
    }

    /** How dark the column makes the world for somebody who stands by (by night it is dark enough). */
    private static float storm(Run c, float t, Vec3 cam) {
        double away = cam.subtract(c.at).horizontalDistance();
        return c.night ? 0 : 0.78f * line(COLUMN - 1, COLUMN + 1, t) * (1 - line(FADE, VIDEO, t)) * (1 - mix(70, 130, (float) away));
    }

    /** A strip of lightning; front = only its pieces on the near side of the column (or only the others). */
    private static void ribbon(Vec3[] way, Vec3 cam, Vec3 eye, Vec3 axis, double thick, float force, boolean front) {
        Vec3 pa = null, pb = null, was = null;
        float pf = 0;
        for (int k = 0; k < way.length; k++) {
            Vec3 q = way[k].subtract(cam), on = (k == 0 ? way[1].subtract(way[0]) : way[k].subtract(way[k - 1])).normalize();
            if (k > 0 && k < way.length - 1) on = way[k + 1].subtract(way[k - 1]).normalize();
            Vec3 side = q.cross(on);
            // (thinner where it comes towards the eye, and never twisted over: no spikes in its bends)
            double flat = Mth.clamp(side.length() / q.length() * 1.3, 0.25, 1);
            side = side.lengthSqr() < 1e-6 ? was == null ? UP3 : was : side.normalize();
            if (was != null) {
                if (side.dot(was) < 0) side = side.scale(-1);
                side = side.add(was.scale(0.8)).normalize();
            }
            was = side;
            // (never across the lens)
            float f = force * Mth.clamp((float) (q.length() - 3) / 3f, 0f, 1f);
            Vec3 half = side.scale(thick * flat * Math.min(1, 3.2 * Math.sin(Math.PI * (k + 0.15) / (way.length - 0.7)))), a = q.subtract(half), b = q.add(half);
            if (pa != null && way[k].subtract(axis).dot(eye) > 0 == front) {
                vertex(pa, 0, -1, 5, 0, 0, pf);
                vertex(pb, 0, 1, 5, 0, 0, pf);
                vertex(b, 1, 1, 5, 0, 0, f);
                vertex(a, 1, -1, 5, 0, 0, f);
            }
            pa = a;
            pb = b;
            pf = f;
        }
    }

    /** A piece torn from the ground: its place in the whirl, then its flight. */
    private static final class Bit {
        BlockState state;
        double far, g0, y0, up, size;
        float spin, late;
        org.joml.Vector3f axis;
        /** The flight: from where, how fast (blocks a tick), how big it was, after how many ticks it strikes the ground (less than 0: it does not), where. */
        Vec3 from, speed, hit;
        double was;
        float lands = -1;

        Vec3 fly(double a) {
            return from.add(speed.scale(a)).add(0, -FALL * a * a / 2, 0);
        }
    }

    private static Bit[] bitsOf(ClientLevel level, Run c) {
        BlockState[] ground = groundOf(level, c);
        if (ground == null) return null;
        RandomSource r = RandomSource.create(c.owner * 31L + 7);
        Bit[] all = new Bit[150];
        for (int i = 0; i < all.length; i++) {
            Bit b = all[i] = new Bit();
            b.state = ground[r.nextInt(ground.length)];
            b.far = RADIUS + 1.3 + 6.5 * r.nextDouble() * r.nextDouble();
            b.g0 = r.nextDouble() * Math.PI * 2;
            b.y0 = r.nextDouble();
            b.up = 0.07 + 0.15 * r.nextDouble();
            b.size = i % 9 == 0 ? 1.0 + 0.6 * r.nextDouble() : 0.22 + 0.48 * r.nextDouble();
            b.spin = 4 + 10 * r.nextFloat();
            b.late = 9 * r.nextFloat();
            b.axis = new org.joml.Vector3f(r.nextFloat() - 0.5f, r.nextFloat() - 0.5f, r.nextFloat() + 0.1f).normalize();
        }
        return all;
    }

    /** {where a piece is in the whirl, (how much of its size it has, 0, 0)}, or null: up from the ground in a spiral, wider the higher; at the top it starts again. */
    private static Vec3[] whirl(Run c, Bit b, float t) {
        float age = t - COLUMN - 1;
        if (age < b.late) return null;
        double roof = c.top + 3, run = (age - b.late) * b.up / roof + b.y0 * 0.75 * Mth.clamp((age - b.late) / 12, 0, 1), y = Math.max(0.2, (run % 1) * roof);
        double grow = Math.min(1, 6 * (run % 1)) * Math.min(1, 8 * (1 - run % 1));
        return new Vec3[]{c.at.add(round(b.g0 + age * ORBIT / Math.sqrt(b.far)).scale(b.far + 1.6 * (run % 1))).add(0, y, 0), new Vec3(grow, 0, 0)};
    }

    /** The burst drives them all away from the column; where each will strike the ground is found at once. */
    private static void throwOff(ClientLevel level, Run c, RandomSource r) {
        if (c.bits == null || !(level.getEntity(c.owner) instanceof LivingEntity a)) return;
        for (Bit b : c.bits) {
            Vec3[] w = whirl(c, b, BLOW);
            if (w == null) continue;
            Vec3 out = w[0].subtract(c.at).multiply(1, 0, 1).normalize(), on = new Vec3(out.z, 0, -out.x);
            // (the small ones farther than the big ones)
            double push = (0.55 + 0.65 * r.nextDouble()) * (b.size > 0.9 ? 0.75 : 1);
            b.from = w[0];
            b.was = b.size * w[1].x;
            b.speed = out.scale(push).add(on.scale(0.12 * r.nextGaussian())).add(0, 0.12 + 0.40 * r.nextDouble(), 0);
            for (int k = 0; k < FLIGHT; k++) {
                Vec3 p = b.fly(k), q = b.fly(k + 1);
                var hit = level.clip(new net.minecraft.world.level.ClipContext(p, q, net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, a));
                if (hit.getType() == net.minecraft.world.phys.HitResult.Type.MISS) continue;
                b.hit = hit.getLocation();
                b.lands = k + (float) (b.hit.distanceTo(p) / Math.max(1e-3, q.distanceTo(p)));
                break;
            }
        }
    }

    /** Those that have struck the ground in this tick break up on it. */
    private static void crumble(ClientLevel level, Run c, int t, RandomSource r) {
        if (c.bits == null) return;
        int heard = 0;
        for (Bit b : c.bits) {
            if (b.lands < 0 || (int) Math.ceil(b.lands) != t - BLOW) continue;
            var dust = new net.minecraft.core.particles.BlockParticleOption(net.minecraft.core.particles.ParticleTypes.BLOCK, b.state);
            Vec3 on = b.speed.multiply(1, 0, 1).scale(0.12);
            for (int i = 0; i < 7 + (int) (b.size * 14); i++)
                level.addParticle(dust, true, b.hit.x + b.size * 0.35 * r.nextGaussian(), b.hit.y + 0.08 + b.size * 0.3 * r.nextDouble(), b.hit.z + b.size * 0.35 * r.nextGaussian(),
                        on.x + 0.10 * r.nextGaussian(), 0.12 + 0.15 * r.nextDouble(), on.z + 0.10 * r.nextGaussian());
            if (heard++ < 2) NullFx.sound(level, b.hit, b.state.getSoundType().getBreakSound(), b.size > 0.9 ? 1.2f : 0.7f, 0.65f + 0.3f * r.nextFloat());
        }
    }

    /** What the column tears from the ground: carried round it and up, as by a whirlwind; thrown away by the burst it ends in, down to the ground, where it crumbles. */
    private static void debris(Minecraft mc, Run c, float t, Vec3 cam, PoseStack ps) {
        boolean mine = filming() == c;
        // (in his own film all is white by then)
        if (c.bits == null || t < COLUMN + 1 || t >= (mine ? VIDEO : BLOW + FLIGHT + CRUMBS)) return;
        var buffers = mc.renderBuffers().bufferSource();
        float age = t - COLUMN - 1, off = t - BLOW;
        int n = 0;
        for (Bit b : c.bits) {
            n++;
            if (off < 0 || b.from == null) {
                Vec3[] w = off < 0 ? whirl(c, b, t) : null;
                if (w == null) continue;
                Vec3 p = w[0].subtract(cam);
                double grow = w[1].x;
                // (nothing between him and the camera)
                if (mine && p.length() < 6.5) continue;
                if (mine) { // (nor before him in the picture)
                    Vec3 him = c.p(0, c.high(t) + 0.9, 0).subtract(cam);
                    if (p.length() < him.length()) grow *= Mth.clamp((p.normalize().distanceTo(him.normalize()) * him.length() - 0.9) / 0.8, 0, 1);
                }
                block(mc, ps, buffers, b.state, p, b.size * grow, b.axis, b.spin * age, net.minecraft.client.renderer.LightTexture.pack(8, 5));
                continue;
            }
            if (mine && b.fly(off).distanceTo(cam) < 6.5) continue;
            if (b.lands < 0 || off < b.lands) {
                // (whole again if it was just growing; it tumbles faster)
                double size = Mth.lerp(Math.min(1, off / 3), b.was, b.size) * (b.lands < 0 ? Mth.clamp((FLIGHT - off) / 10, 0, 1) : 1);
                Vec3 p = b.fly(off);
                block(mc, ps, buffers, b.state, p.subtract(cam), size, b.axis, b.spin * (BLOW - COLUMN - 1) + b.spin * 2.2f * off, lightAt(mc, p, off));
                continue;
            }
            float a = off - b.lands;
            if (a >= CRUMBS) continue;
            // its crumbs hop on a little and are gone
            RandomSource r = RandomSource.create(c.owner * 31L + n * 977L);
            int light = lightAt(mc, b.hit.add(0, 0.3, 0), off), crumbs = b.size > 0.9 ? 9 : 5;
            for (int i = 0; i < crumbs; i++) {
                Vec3 v = b.speed.multiply(1, 0, 1).scale(0.10 + 0.22 * r.nextDouble()).add(0.09 * r.nextGaussian(), 0.10 + 0.16 * r.nextDouble(), 0.09 * r.nextGaussian());
                double part = b.size * (0.22 + 0.22 * r.nextDouble()), x = r.nextGaussian() * b.size * 0.25, z = r.nextGaussian() * b.size * 0.25;
                float turn = 10 + 25 * r.nextFloat();
                Vec3 p = b.hit.add(x + v.x * a, Math.max(part * 0.3, part * 0.3 + v.y * a - 0.022 * a * a), z + v.z * a);
                block(mc, ps, buffers, b.state, p.subtract(cam), part * (1 - Math.pow(a / CRUMBS, 3)), b.axis, turn * Math.min(a, 9) + i * 70, light);
            }
        }
        buffers.endBatch();
    }

    /** Out of the storm's dark into the light of where it is. */
    private static int lightAt(Minecraft mc, Vec3 p, float off) {
        int real = net.minecraft.client.renderer.LevelRenderer.getLightColor(mc.level, BlockPos.containing(p));
        float u = Mth.clamp(off / 12, 0, 1);
        return net.minecraft.client.renderer.LightTexture.pack((int) Mth.lerp(u, 8, net.minecraft.client.renderer.LightTexture.block(real)), (int) Mth.lerp(u, 5, net.minecraft.client.renderer.LightTexture.sky(real)));
    }

    private static void block(Minecraft mc, PoseStack ps, net.minecraft.client.renderer.MultiBufferSource buffers, BlockState state, Vec3 p, double size, org.joml.Vector3f axis, float turn, int light) {
        float s = (float) size;
        if (s < 0.02f) return;
        ps.pushPose();
        ps.translate(p.x, p.y, p.z);
        ps.mulPose(new org.joml.Quaternionf().rotationAxis((float) Math.toRadians(turn), axis.x, axis.y, axis.z));
        ps.scale(s, s * 0.7f, s * 0.85f);
        ps.translate(-0.5, -0.5, -0.5);
        mc.getBlockRenderer().renderSingleBlock(state, ps, buffers, light, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY);
        ps.popPose();
    }

    /** What lies on the ground round him: the pieces the column takes with it. */
    private static BlockState[] groundOf(ClientLevel level, Run c) {
        java.util.List<BlockState> all = new java.util.ArrayList<>();
        BlockPos o = BlockPos.containing(c.at.x, c.at.y - 0.5, c.at.z);
        for (BlockPos p : BlockPos.betweenClosed(o.offset(-4, -2, -4), o.offset(4, 0, 4))) {
            BlockState s = level.getBlockState(p);
            if (s.isCollisionShapeFullBlock(level, p) && s.getRenderShape() == net.minecraft.world.level.block.RenderShape.MODEL) all.add(s);
        }
        return all.isEmpty() ? null : all.toArray(new BlockState[0]);
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (ALL.isEmpty()) return;
        boolean before = event.getStage() == RenderLevelStageEvent.Stage.AFTER_CUTOUT_BLOCKS, after = event.getStage() == RenderLevelStageEvent.Stage.AFTER_PARTICLES;
        boolean solid = event.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES, last = event.getStage() == RenderLevelStageEvent.Stage.AFTER_WEATHER;
        if (!before && !after && !solid && !last || !ready()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Run film = filming();
        Vec3 cam = event.getCamera().getPosition();
        if (solid) {
            for (Run c : ALL.values()) if (film == null || film == c) debris(mc, c, c.t + event.getPartialTick(), cam, event.getPoseStack());
            return;
        }
        float partial = event.getPartialTick(), time = NullFx.real() + partial;
        PoseStack own = event.getPoseStack();
        if (last) { // (there the game has already put the camera's turn into its own matrix)
            own = new PoseStack();
            own.last().pose().set(new Matrix4f(RenderSystem.getModelViewMatrix()).invert().mul(event.getPoseStack().last().pose()));
        }
        pose = own.last();
        if (last) { // what only the others see, over everything (the clouds too)
            if (film != null) return;
            float dark = 0;
            boolean some = false;
            for (Run c : ALL.values()) {
                float t = c.t + partial;
                dark = Math.max(dark, storm(c, t, cam));
                some |= t >= LOAD && t < FADE + 7;
            }
            sheet(event.getProjectionMatrix(), new float[]{0.010f, 0.016f, 0.035f, dark * 0.92f}, new float[]{0.008f, 0.012f, 0.030f, dark}, 0);
            if (!some) return;
            begin();
            for (Run c : ALL.values()) {
                float t = c.t + partial;
                if (t < LOAD || t >= FADE + 7) continue;
                beam(c, t, cam);
                loading(c, t, cam);
                glint(c, t, cam);
            }
            flush(time);
            return;
        }
        if (before) {
            if (film == null) return;
            float t = film.t + partial;
            // behind him and over the ground: the dimmed world round the rays, the open sky, the column he is a black shape in
            if (t >= SHINE && t < FLOAT) {
                float k = DIM * line(SHINE, SHINE + 9, t);
                sheet(event.getProjectionMatrix(), new float[]{0.01f, 0.012f, 0.04f, k}, new float[]{0.01f, 0.012f, 0.04f, k}, 0);
            } else if (t >= FLOAT && t < SPREAD) {
                Vec3 sky = mc.level.getSkyColor(cam, partial);
                float[] fog = RenderSystem.getShaderFogColor(), top = {(float) sky.x, (float) sky.y, (float) sky.z, 1f}, low = new float[4];
                for (int i = 0; i < 3; i++) low[i] = Mth.lerp(0.75f, top[i], fog[i]);
                // (as dim as the world was before, or the rays would be lost in it)
                for (int i = 0; i < 3; i++) {
                    low[i] = low[i] * (1 - DIM) + (i == 2 ? 0.04f : 0.011f) * DIM;
                    top[i] = top[i] * (1 - DIM) + (i == 2 ? 0.04f : 0.011f) * DIM;
                }
                low[3] = 1f;
                sheet(event.getProjectionMatrix(), low, top, 30);
            } else if (t >= COLUMN - 1 && t < VIDEO && open(t) > 0.01f) {
                // a storm: sky and ground dark, only the column gives light
                float k = film.night ? 0 : 0.80f * line(COLUMN - 1, COLUMN + 1, t); // (by night it is dark enough: the user's wish)
                sheet(event.getProjectionMatrix(), new float[]{0.010f, 0.016f, 0.035f, k * 0.92f}, new float[]{0.008f, 0.012f, 0.030f, k}, 0);
                begin();
                beam(film, t, cam);
                flush(time);
                wall(film, cam, open(t));
            }
            return;
        }
        boolean any = false;
        begin();
        for (Run c : ALL.values()) {
            float t = c.t + partial, l = c.night ? 1 : 0;
            // the rays: from the first picture to the fourth, none from the fifth on (the user's wish)
            if (t >= SHINE && t < SPREAD) {
                boolean mine = c == film;
                float k = line(SHINE, SHINE + 7, t) * (mine ? 1 : 1 - line(SPREAD - 8, SPREAD, t));
                if (mine) k *= t < LIGHT ? 0.55f : t >= RISE && t < FLOAT ? 0.55f : t >= FLOAT ? 0.75f : 1f; // (seen from so near they would be a wall)
                Vec3 to = cam.subtract(c.at).multiply(1, 0, 1).normalize();
                if (mine && t >= FLOAT) { // round all of him as he lies there, up with him
                    double h = c.high(t);
                    for (int i = -1; i <= 1; i++) pillar(cam, c.at.add(to.scale(0.8 * i)).add(0, h - 9, 0), 24, i == 0 ? 2.9 : 2.4, 1, 0, 1, 0, 0.2f + 0.3f * i, l, k * (i == 1 ? 0.45f : 0.9f));
                } else {
                    double reach = 24 * line(SHINE - 3, SHINE + 4, t);
                    disc(cam, c.p(0, 0.03, 0), 2.0, 1, 0.3f, l, k * line(SHINE + 2, SHINE + 7, t));
                    // (three veils, so that it has a depth)
                    for (int i = -1; i <= 1; i++) pillar(cam, c.at.add(to.scale(0.62 * i)).add(0, 24 - reach, 0), reach, i == 0 ? 1.15 : 0.92, 1, 1 - reach / 24, 1, 0, 0.2f + 0.3f * i, l, k * (i == 0 ? 0.9f : 0.6f));
                }
                any = true;
            }
            if (t >= WIDE && t < WIDE + 2.0f && c == film) {
                Vec3[] f = face(c, t);
                float k = 1 - Math.abs(t - WIDE - 0.8f) / 1.2f;
                if (k > 0) for (int i = 0; i < 2; i++) card(cam, f[0].subtract(f[2].scale(0.005 + 0.16 * i)).add(f[2].cross(f[1]).scale(-0.021)).add(f[1].scale(0.012)), 0.10 + 0.05 * k, 6, k);
                any = true;
            }
            if (t >= FIRE - 0.5f && t < FIRE + 5) {
                float k = 1 - Math.abs(t - FIRE - 1.2f) / 3.8f;
                Vec3[] f = face(c, t);
                if (k > 0) card(cam, f[0].add(f[1].scale(0.08)), 0.15 + 0.32 * k, 6, k);
                any = true;
            }
        }
        if (any) flush(time);
        else out.end().release();
    }

    /** 0.146: one glint of the kind his eyes give, anywhere (his domain: the left eye). */
    static void glint(PoseStack.Pose by, Vec3 cam, Vec3 at, double size, float force, float time, boolean blue) {
        if (!ready()) return;
        pose = by;
        begin();
        card(cam, at, size, 6, 0.3f, blue ? 1 : 0, force);
        flush(time);
    }

    /** Nothing seen, but whoever is behind the column stays behind it. */
    private static void wall(Run c, Vec3 cam, float w) {
        Vec3 q = c.at.subtract(cam), n = new Vec3(q.x, 0, q.z).normalize(), side = n.cross(UP3);
        // (as wide, a little behind him, as the cylinder looks from here)
        double far = q.horizontalDistance(), r = RADIUS * w;
        side = side.scale(far > r + 0.5 ? r * (far + 1.4) / Math.sqrt(far * far - r * r) : r * 3);
        q = q.add(n.scale(1.4));
        RenderSystem.colorMask(false, false, false, false);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.disableCull();
        BufferBuilder b = Tesselator.getInstance().getBuilder();
        b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        Vec3[] k = {q.subtract(side), q.add(side), q.add(side).add(0, 60, 0), q.subtract(side).add(0, 60, 0)};
        for (Vec3 p : k) b.vertex(pose.pose(), (float) p.x, (float) p.y, (float) p.z).color(255, 255, 255, 255).endVertex();
        BufferUploader.drawWithShader(b.end());
        RenderSystem.enableCull();
        RenderSystem.colorMask(true, true, true, true);
    }

    /** All over the screen, over the ground and under everybody; far > 0: whatever is farther than that is hidden by it from then on. */
    static void sheet(Matrix4f projection, float[] low, float[] top, double far) {
        if (low[3] <= 0.004f) return;
        float z = far <= 0 ? 0 : (float) ((projection.m22() * -far + projection.m32()) / far);
        flat(b -> {
            b.vertex(-1, -1, z).color(low[0], low[1], low[2], low[3]).endVertex();
            b.vertex(1, -1, z).color(low[0], low[1], low[2], low[3]).endVertex();
            b.vertex(1, 1, z).color(top[0], top[1], top[2], top[3]).endVertex();
            b.vertex(-1, 1, z).color(top[0], top[1], top[2], top[3]).endVertex();
        }, far > 0, -1);
    }

    /** Four corners in the screen's own terms (-1..1); texture < 0: only colours. */
    static void flat(java.util.function.Consumer<BufferBuilder> corners, boolean depth, int texture) {
        Matrix4f was = RenderSystem.getProjectionMatrix();
        VertexSorting sort = RenderSystem.getVertexSorting();
        RenderSystem.setProjectionMatrix(new Matrix4f(), VertexSorting.ORTHOGRAPHIC_Z);
        PoseStack mv = RenderSystem.getModelViewStack();
        mv.pushPose();
        mv.setIdentity();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_ALWAYS);
        RenderSystem.depthMask(depth);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        BufferBuilder b = Tesselator.getInstance().getBuilder();
        if (texture < 0) {
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        } else {
            RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
            RenderSystem.setShaderTexture(0, texture);
            b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        }
        corners.accept(b);
        BufferUploader.drawWithShader(b.end());
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        mv.popPose();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.setProjectionMatrix(was, sort);
    }

    // ================================================================== over the whole screen
    /** The last picture of the shot from afar: it dissolves over the near one, as in the video. */
    private static RenderTarget kept;
    private static boolean keeps;

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onFrame(TickEvent.RenderTickEvent event) {
        if (event.phase != TickEvent.Phase.END || ALL.isEmpty()) return;
        Run c = filming();
        if (c == null) return;
        Minecraft mc = Minecraft.getInstance();
        float t = c.t + event.renderTickTime;
        if (t > CUT - 3 && t < CUT) keep(mc);
        else if (keeps && t >= CUT) {
            float a = 1 - mix(CUT, CUT_END, t);
            if (a > 0.004f) flat(b -> {
                b.vertex(-1, -1, 0).uv(0, 0).color(1f, 1f, 1f, a).endVertex();
                b.vertex(1, -1, 0).uv(1, 0).color(1f, 1f, 1f, a).endVertex();
                b.vertex(1, 1, 0).uv(1, 1).color(1f, 1f, 1f, a).endVertex();
                b.vertex(-1, 1, 0).uv(0, 1).color(1f, 1f, 1f, a).endVertex();
            }, false, kept.getColorTextureId());
            else {
                kept.destroyBuffers();
                kept = null;
                keeps = false;
            }
        }
        // pure white: in over six ticks, for six, out into the video
        float white = t < VIDEO ? line(FADE, WHITE, t) : 1 - mix(VIDEO, VIDEO + 7, t);
        // (the instant the column falls on him)
        if (t >= COLUMN && t < COLUMN + 3) white = Math.max(white, 0.85f * (1 - (t - COLUMN) / 3f));
        if (white > 0.004f) {
            float w = white;
            flat(b -> {
                for (int[] q : new int[][]{{-1, -1}, {1, -1}, {1, 1}, {-1, 1}}) b.vertex(q[0], q[1], 0).color(1f, 1f, 1f, w).endVertex();
            }, false, -1);
        }
    }

    private static void keep(Minecraft mc) {
        RenderTarget main = mc.getMainRenderTarget();
        if (kept == null || kept.width != main.width || kept.height != main.height) {
            if (kept != null) kept.destroyBuffers();
            kept = new TextureTarget(main.width, main.height, false, Minecraft.ON_OSX);
        }
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, main.frameBufferId);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, kept.frameBufferId);
        GlStateManager._glBlitFrameBuffer(0, 0, main.width, main.height, 0, 0, main.width, main.height, GL30.GL_COLOR_BUFFER_BIT, GL30.GL_NEAREST);
        // (the game leaves holes in the alpha at the horizon)
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, kept.frameBufferId);
        RenderSystem.colorMask(false, false, false, true);
        RenderSystem.clearColor(0f, 0f, 0f, 1f);
        RenderSystem.clear(GL11.GL_COLOR_BUFFER_BIT, Minecraft.ON_OSX);
        RenderSystem.colorMask(true, true, true, true);
        main.bindWrite(false);
        keeps = true;
    }

    /** No HUD in the film, only what he says; back when he is down. */
    @SubscribeEvent
    public static void onGui(RenderGuiEvent.Pre event) {
        Run c = filming();
        if (c == null) return;
        float t = c.t + event.getPartialTick();
        if (t >= DOWN + 4) return;
        event.setCanceled(true);
        if (t >= VIDEO && t < VIDEO + VOICE) SrUltFx.line(event.getGuiGraphics(), Minecraft.getInstance(), t, VIDEO, VIDEO + VOICE, "film.bgblades.null_ult", event.getWindow().getGuiScaledWidth(), event.getWindow().getGuiScaledHeight());
    }

    /** The player's own choice of clouds while there are none. */
    private static CloudStatus clouds;

    /** They are drawn after everybody, over the open sky and the column: none in those shots. */
    private static void noClouds(Minecraft mc) {
        Run c = mc.level == null ? null : filming();
        boolean none = c != null && (c.t >= FLOAT - 1 && c.t < SPREAD || c.t >= COLUMN - 1 && c.t < VIDEO);
        if (none && clouds == null) {
            clouds = mc.options.cloudStatus().get();
            mc.options.cloudStatus().set(CloudStatus.OFF);
        } else if (!none && clouds != null) {
            mc.options.cloudStatus().set(clouds);
            clouds = null;
        }
    }

    /** For the tests. */
    public static String debug() {
        StringBuilder s = new StringBuilder();
        ALL.forEach((id, c) -> s.append(id).append(" t=").append(c.t).append(" top=").append(c.top).append(" shader=").append(shader != null)
                .append(c.t >= COLUMN && c.t < VIDEO + 3 ? String.format(java.util.Locale.ROOT, " felt=%.2f", felt(c, c.t, Minecraft.getInstance().gameRenderer.getMainCamera().getPosition())) : ""));
        for (Run c : ALL.values()) if (c.bits != null && c.t >= BLOW && c.t <= BLOW + FLIGHT) {
            int thrown = 0, down = 0, never = 0;
            for (Bit b : c.bits) {
                if (b.from == null) continue;
                thrown++;
                if (b.lands < 0) never++;
                else if (b.lands <= c.t - BLOW) down++;
            }
            s.append(" thrown=").append(thrown).append(" down=").append(down).append(" never=").append(never);
        }
        return s.toString();
    }
}
