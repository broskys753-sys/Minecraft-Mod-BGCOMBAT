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
import dev.bgblades.combat.NullRedSystem;
import dev.bgblades.config.CombatConfig;
import net.minecraft.client.CameraType;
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
import net.minecraft.world.phys.HitResult;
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
import org.lwjgl.opengl.GL30;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

import static dev.bgblades.combat.NullShotSystem.READY;
import static dev.bgblades.combat.NullRedSystem.BALL;
import static dev.bgblades.combat.NullRedSystem.DOWN;
import static dev.bgblades.combat.NullRedSystem.FILM;
import static dev.bgblades.combat.NullRedSystem.HIT;
import static dev.bgblades.combat.NullRedSystem.KNEEL;
import static dev.bgblades.combat.NullRedSystem.LEN;
import static dev.bgblades.combat.NullRedSystem.RETURN;
import static dev.bgblades.combat.NullRedSystem.SHOT;
import static dev.bgblades.combat.NullRedSystem.SLOW;

/**
 * 0.136: the red variant of Null's second ability on the client (NullRedSystem). For the one who does it the film goes on: from the side,
 * as his first ability begins, along with the target till he himself is in the middle (one); his face, upside down, all of it painted
 * over by the shader null_face after the user's video (two); the first picture again for the shot, then evenly back to the view he
 * had (three). The rest see it in the world. The red things are those of his third ability (NullShotFx).
 * Positions are in this frame: x = the right of the way the target was sent, y = up, z = that way, from the ground under him.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, value = Dist.CLIENT)
public final class NullRedFx {
    private static final float[] RED = {1f, 0.10f, 0.08f};
    private static final float[] ICE = {0.42f, 0.80f, 1f};
    private static final Vec3 UP = new Vec3(0, 1, 0);
    /** The tick he is there, out of nothing (the user's wish: he teleports into the picture). */
    private static final int HERE = 4;

    private static final class Run {
        final int owner, target;
        final NullRedSystem.Frame f;
        final Vec3 fwd;
        final CameraType view;
        /** Where something on its way back stopped it; when the shot left (NullShotFx's clock). */
        double far = 99;
        float left = -1;
        Vec3 face, ahead;
        /** As in NullPullFx.Run: the film's own clock for him, the world's for all others. */
        int t, real;
        final boolean own;
        double last, y;
        /** Where the world has the target when it begins (NullRedSystem.its). */
        double rest = 99;
        int early;

        float time(float partial) {
            return own ? t + partial : Mth.lerp(partial, NullRedSystem.world(real), NullRedSystem.world(real + 1));
        }

        Run(int owner, int target, NullRedSystem.Frame f, CameraType view) {
            this.owner = owner;
            this.target = target;
            this.f = f;
            this.view = view;
            fwd = f.fwd();
            own = Minecraft.getInstance().player != null && Minecraft.getInstance().player.getId() == owner;
            last = f.gap();
            y = f.itsY();
        }

        Vec3 at(double x, double y, double z) {
            return new Vec3(f.x() - fwd.z * x + fwd.x * z, f.y() + y, f.z() + fwd.x * x + fwd.z * z);
        }

        double its(float t) {
            return Math.min(own ? f.its(t) : NullRedSystem.its(f, t, rest), t >= HIT ? far : 99);
        }
    }

    private static final Map<Integer, Run> ALL = new HashMap<>();
    private static ShaderInstance shader;
    private static boolean broken;
    private static RenderTarget copy;

    private NullRedFx() {}

    // ================================================================== who, when
    static boolean busy(int id) {
        return ALL.containsKey(id);
    }

    static float clipPace(Entity e, float w) {
        for (Run c : ALL.values()) if (c.owner == e.getId() || c.target == e.getId())
            return c.own ? 1f : c.target == e.getId() && w >= KNEEL - 0.05f ? NullRedSystem.kneels(c.early) : NullRedSystem.pace(w);
        return 1f;
    }

    /** Played to the end: the target is still on its knees for a while (FREE). */
    static boolean done(int owner) {
        Run c = ALL.get(owner);
        return c != null && c.real >= LEN - 6;
    }

    /** The target, as long as the film has not yet come to the shot. */
    static int early(int player) {
        Run c = ALL.get(player);
        return c != null && c.t < HIT - 1 ? c.target : -1;
    }

    static boolean running() {
        return !ALL.isEmpty();
    }

    public static boolean playing(Entity e) {
        return ALL.containsKey(e.getId());
    }

    /** His own run while the camera is in the film. */
    private static Run filming() {
        Minecraft mc = Minecraft.getInstance();
        Run run = mc.player == null ? null : ALL.get(mc.player.getId());
        return run != null && CamLock.filming() ? run : null;
    }

    private static boolean two(Run c) {
        return c != null && c.t >= FILM && c.t < SHOT;
    }

    /** His face fills the picture. */
    public static boolean close(LivingEntity e) {
        Run c = filming();
        return two(c) && e.getId() == c.owner;
    }

    /** Where the middle of his face was drawn this frame, and which way it looks. */
    public static void face(int id, Vec3 at, Vec3 ahead) {
        Run c = ALL.get(id);
        if (c == null) return;
        c.face = at;
        c.ahead = ahead;
    }

    static void start(ClientLevel level, int owner, int target, NullRedSystem.Frame f) {
        Minecraft mc = Minecraft.getInstance();
        CameraType view = NullPullFx.handOver(owner);
        if (!(level.getEntity(owner) instanceof LivingEntity a)) return;
        Run run = new Run(owner, target, f, view);
        run.early = NullPullFx.early;
        ALL.put(owner, run);
        if (level.getEntity(target) instanceof LivingEntity lies) run.rest = run.at(0, 0, 0).subtract(lies.position()).dot(run.fwd);
        if (NullPullFx.stood != null) gone(level, NullPullFx.stood);
        place(mc, run, a, level.getEntity(target) instanceof LivingEntity v ? v : null, 0, 0);
        if (a == mc.player && CombatConfig.get().cinematicCamera) {
            ready();
            CamLock.film(mc, partial -> camera(mc, run, a, partial), LEN + 2);
        }
    }

    static void end(int owner) {
        Run run = ALL.remove(owner);
        if (run != null) over(Minecraft.getInstance(), run);
    }

    private static void over(Minecraft mc, Run run) {
        if (mc.level != null && mc.level.getEntity(run.owner) instanceof LivingEntity a) {
            for (int i = 0; i < 12; i++) GuardFx.redden(a, false, false);
            if (run.t < HERE + 3) a.setInvisible(a.hasEffect(net.minecraft.world.effect.MobEffects.INVISIBILITY));
        }
        if (mc.player == null || mc.player.getId() != run.owner) return;
        mc.player.setMaxUpStep(0.6f);
        CamLock.stop(mc);
    }

    static void unred(ClientLevel level) {
        for (Run c : ALL.values()) if (level.getEntity(c.target) instanceof LivingEntity v && v.isAlive()) v.hurtTime = 0;
    }

    /** How fast time goes for the effects. */
    static float pace() {
        Run c = filming();
        return c == null ? 1f : c.t >= SLOW && c.t < FILM ? 0.25f : 1f;
    }

    // ================================================================== the camera
    private static float mix(float from, float to, float t) {
        float u = Mth.clamp((t - from) / (to - from), 0f, 1f);
        return u * u * (3 - 2 * u);
    }

    private static Vec3 clear(Minecraft mc, Vec3 from, Vec3 at) {
        HitResult hit = mc.level.clip(new ClipContext(from, at, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player));
        if (hit.getType() == HitResult.Type.MISS) return at;
        Vec3 d = at.subtract(from);
        return from.add(d.scale(Math.max(0.1, (hit.getLocation().distanceTo(from) - 0.2) / d.length())));
    }

    private static Vec3 jolt(float q, double k) {
        double e = k * Math.exp(-0.45 * q);
        return new Vec3(e * 0.4 * Math.sin(q * 7.7), e * Math.sin(q * 5.3 + 1), e * Math.sin(q * 6.1 + 2));
    }

    /** From the side, square to them: along with the target, then he is in the middle; the third part is the picture the first one ended with. */
    private static Vec3[] shot(Run c, float t) {
        float k = t >= SHOT ? 1 : mix(0, SLOW + 2, t), near = t >= SHOT ? 1 : mix(SLOW, FILM, t);
        // (after the shot it draws straight back till the target, down on its knees, is in it too)
        float wide = mix(HIT + 3, HIT + 15, t);
        double z = Mth.lerp(k, -0.46 * c.f.gap(), 0) - 3.9 * wide, far = 4.45 - 0.30 * near + 3.3 * wide;
        Vec3 by = t >= HIT && t < HIT + 12 ? jolt(t - HIT, 0.12) : Vec3.ZERO;
        return new Vec3[]{new Vec3(far, 1.36, z).add(by), new Vec3(0, 1.36, z).add(by)};
    }

    private static Vec3[] camera(Minecraft mc, Run c, LivingEntity a, float partial) {
        float t = c.t + partial, own = Mth.clamp((t - RETURN) / (LEN - 1 - RETURN), 0f, 1f);
        if (two(c) && c.face != null) {
            // before his face, from afar through a long lens (the hand before it is no bigger than it is), drawing nearer very slowly
            double away = 1.55 - 0.10 * (t - FILM) / (SHOT - FILM);
            return new Vec3[]{c.face.add(c.ahead.scale(away)), c.face};
        }
        Vec3[] s = shot(c, Math.min(t, RETURN));
        Vec3 at = c.at(s[0].x, s[0].y, s[0].z), look = c.at(s[1].x, s[1].y, s[1].z);
        at = clear(mc, look, at);
        if (own <= 0f) return new Vec3[]{at, look};
        // evenly back to the view it was all taken from
        Vec3 eye = a.getEyePosition(partial), d = look.subtract(at).normalize();
        float yaw = (float) (Mth.atan2(-d.x, d.z) * Mth.RAD_TO_DEG), pitch = (float) (-Mth.atan2(d.y, d.horizontalDistance()) * Mth.RAD_TO_DEG);
        double r = eye.subtract(at).dot(d);
        Vec3 left = at.subtract(eye.subtract(d.scale(r)));
        float[] home = CamLock.home(mc, c.view, partial);
        float y = yaw + Mth.wrapDegrees(home[0] - yaw) * own, p = Mth.lerp(own, pitch, home[1]);
        Vec3 way = Vec3.directionFromRotation(p, y);
        Vec3 pos = clear(mc, eye, eye.subtract(way.scale(Mth.lerp(own, r, home[2]))).add(left.scale(1 - own)));
        return new Vec3[]{pos, pos.add(way.scale(4))};
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onFov(ViewportEvent.ComputeFov event) {
        Run c = filming();
        if (c == null || !event.usedConfiguredFov()) return;
        float t = (float) (c.t + event.getPartialTick());
        event.setFOV(two(c) ? 13.6 : Mth.lerp(Mth.clamp((t - RETURN) / (LEN - 1 - RETURN), 0f, 1f), 54, event.getFOV()));
    }

    /** Nobody else is in the picture (before his face not even the target); and he is not either, when the camera is in his own eyes. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLiving(RenderLivingEvent.Pre<?, ?> event) {
        Run there = ALL.get(event.getEntity().getId());
        if (there != null && away(there.t)) {
            event.setCanceled(true);
            return;
        }
        Run c = filming();
        if (c == null) return;
        Minecraft mc = Minecraft.getInstance();
        LivingEntity e = event.getEntity();
        if (e == mc.player) {
            if (c.t >= RETURN && c.view.isFirstPerson() && mc.gameRenderer.getMainCamera().getPosition().distanceTo(e.getEyePosition(event.getPartialTick())) < 0.8) event.setCanceled(true);
        } else if (c.t < RETURN && (e.getId() != c.target || two(c))) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onGui(RenderGuiEvent.Pre event) {
        Run c = filming();
        if (c != null && c.t < RETURN + 10) event.setCanceled(true);
    }

    // ================================================================== the ticks
    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || mc.isPaused()) return;
        if (mc.level == null) {
            ALL.clear();
            return;
        }
        for (Iterator<Run> it = ALL.values().iterator(); it.hasNext(); ) {
            Run c = it.next();
            float was = c.time(0);
            int from = c.t, t = ++c.real;
            if (!(mc.level.getEntity(c.owner) instanceof LivingEntity a) || !a.isAlive() || t > LEN + 6 + c.early) {
                it.remove();
                over(mc, c);
                continue;
            }
            LivingEntity v = mc.level.getEntity(c.target) instanceof LivingEntity le ? le : null;
            if (!c.own) t = (int) (NullRedSystem.world(t) + 0.05f);
            c.t = t;
            place(mc, c, a, v, t, was);
            GuardFx.redden(a, t >= BALL && t < HIT, t == HIT);
            for (int k = from + 1; k <= t; k++) {
                c.t = k;
                blink(mc.level, c, a, k);
                play(mc.level, c, a, v, k);
            }
            c.t = t;
            if (c.own && t == HIT) NullPullFx.tell();
        }
    }

    private static void set(Entity e, Vec3 to, boolean cut) {
        e.setPos(to.x, to.y, to.z);
        if (!cut) return;
        e.xo = e.xOld = to.x;
        e.yo = e.yOld = to.y;
        e.zo = e.zOld = to.z;
    }

    private static void face(LivingEntity e, float yaw) {
        e.setYRot(yaw);
        e.yRotO = yaw;
        e.setYBodyRot(yaw);
        e.yBodyRotO = yaw;
        e.setYHeadRot(yaw);
        e.yHeadRotO = yaw;
    }

    private static void place(Minecraft mc, Run c, LivingEntity a, LivingEntity v, int t, float before) {
        boolean cut = t <= 1;
        float w = c.time(0);
        float yaw = c.f.yaw();
        // (the server has him where the film has him: for all others he is ahead of that, to the end)
        if (t <= DOWN + 2 || !c.own) {
            set(a, c.f.his(w), cut);
            face(a, yaw + 180);
            a.fallDistance = 0;
        }
        if (a == mc.player) {
            a.setDeltaMovement(0, t <= DOWN ? 0 : Math.min(0, a.getDeltaMovement().y), 0);
            a.setOnGround(true);
            if (t > 0 && mc.getCameraEntity() != a) mc.player.connection.send(new net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.PosRot(
                    a.getX(), a.getY(), a.getZ(), a.getYRot(), a.getXRot(), a.onGround()));
        }
        if (v == null || !v.isAlive() || t > KNEEL) return;
        v.hurtTime = 0;
        if (v == mc.player) {
            return; // (moved by the server)
        }
        face(v, yaw + 180); // (its back to him all through)
        Vec3 way = c.fwd.scale(-1);
        if (c.own) {
            film(mc, c, v, t, cut);
            return;
        }
        double was = v.position().subtract(c.at(0, 0, 0)).dot(way), now = c.its(w);
        if (t > HIT) for (double x = was + 0.25; x < now; x += 0.25) if (!passes(mc, c, v, x)) {
            c.far = now = Math.max(was, x - 0.25);
            break;
        }
        Vec3 to = c.at(0, 0, -now);
        if (cut) set(v, new Vec3(to.x, v.getY(), to.z), true);
        else set(v, new Vec3(to.x, v.getY(), to.z), false);
    }

    /** The target where the film has it, whatever the server says. */
    private static void film(Minecraft mc, Run c, LivingEntity v, int t, boolean cut) {
        double now = c.its(t);
        if (t > HIT) for (double x = c.last + 0.25; x < now; x += 0.25) if (Double.isNaN(NullPullFx.ground(mc, v, c.at(0, 0, -x), c.y))) {
            c.far = now = Math.max(c.last, x - 0.25);
            break;
        }
        Vec3 to = c.at(0, 0, -now);
        double y = NullPullFx.ground(mc, v, to, c.y);
        if (!Double.isNaN(y)) c.y = y;
        c.last = now;
        if (cut) set(v, new Vec3(to.x, c.y, to.z), true);
        NullPullFx.hold(v, new Vec3(to.x, c.y, to.z));
    }

    private static boolean passes(Minecraft mc, Run c, LivingEntity v, double x) {
        Vec3 to = c.at(0, 0, -x);
        for (double up = 0; up <= 1.01; up += 0.5) if (mc.level.noCollision(v, v.getBoundingBox().move(to.x - v.getX(), up, to.z - v.getZ()).deflate(1e-3))) return true;
        return false;
    }

    /** The middle of the sphere: on his right hand, on the side away from him. */
    private static Vec3 hand(Run c, LivingEntity a, float t, float partial) {
        Vec3 h = SeiranFx.limb(a, 1, partial), e = SeiranFx.limb(a, 0, partial);
        if (h == null || e == null || h.distanceToSqr(a.position()) > 12) return c.at(0.05, 0.95, -0.75);
        Vec3 out = c.fwd.scale(-1), on = h.subtract(e).normalize();
        // (before his face it lies off the fingers; with the arm out, ahead of the fist)
        return h.add(out.scale(Mth.lerp(mix(SHOT + 1, HIT - 1, t), 0.13, 0.30))).add(on.scale(0.07));
    }

    // ================================================================== the teleport
    /** Not there yet; and for a blink once more, right after. */
    private static boolean away(int t) {
        return t < HERE || t == HERE + 1;
    }

    /** Where he was: drawn together into a line that shoots up. */
    private static void gone(ClientLevel level, Vec3 at) {
        RandomSource r = level.random;
        Vec3 m = at.add(0, 1, 0);
        NullFx.add(m, NullFx.GLOW, 1.8f, 0.1f, 0, 4, 0.8f, ICE).light = true;
        NullFx.dart(m, UP, NullFx.STREAK, 3.4f, 0.3f, 0.10f, 0, 5, 1f);
        NullFx.ring(at.add(0, 0.06, 0), UP, 1.5f, 0.1f, 0, 5, 0.8f, ICE);
        for (int i = 0; i < 12; i++)
            NullFx.dart(at.add(r.nextGaussian() * 0.35, 0.3 + r.nextDouble() * 1.7, r.nextGaussian() * 0.35), UP, NullFx.STREAK, 0.3f, 1.1f, 0.05f, r.nextInt(2), 4, 0.8f).vel = UP.scale(0.12);
        NullFx.sound(level, at, SoundEvents.ENDERMAN_TELEPORT, 0.8f, 1.5f);
    }

    /** Where he comes: the air is drawn in to a thin line of light, it splits and he hangs there; slices of light off him to both sides, the air and the grass pushed out. */
    private static void blink(ClientLevel level, Run c, LivingEntity a, int t) {
        if (t > HERE + 7) return;
        if (t <= HERE + 2) a.setInvisible(away(t) || a.hasEffect(net.minecraft.world.effect.MobEffects.INVISIBILITY));
        RandomSource r = level.random;
        Vec3 g = c.at(0, 0, 0), m = c.at(0, 1.48, 0), side = c.fwd, out = c.at(1, 1.48, 0).subtract(m);
        if (t < HERE) {
            float k = t / (float) HERE;
            for (int i = 0; i < 7; i++) {
                double h = r.nextDouble() * Math.PI * 2, d = 0.9 + r.nextDouble() * 0.9;
                Vec3 o = side.scale(Math.cos(h) * d).add(0, Math.sin(h) * d * 1.15, 0).add(out.scale(r.nextGaussian() * 0.3));
                NullFx.Piece s = NullFx.dart(m.add(o), o.normalize(), NullFx.STREAK, 0.7f, 0.15f, 0.06f, 0, 4, 0.75f);
                s.vel = o.scale(-0.22);
                if (i % 2 == 0) s.col = ICE;
            }
            NullFx.dart(m, UP, NullFx.STREAK, 0.6f + 2.2f * k, 0.9f + 2.4f * k, 0.03f + 0.03f * k, 0, 2, 1f);
            NullFx.add(m, NullFx.GLOW, 0.3f + 0.5f * k, 0.4f + 0.7f * k, 0, 2, 0.55f, ICE).light = true;
            return;
        }
        if (t == HERE) {
            NullFx.dart(m, UP, NullFx.STREAK, 4.6f, 5.6f, 0.17f, 0, 3, 1f);
            NullFx.dart(m, UP, NullFx.STREAK, 4.0f, 6.0f, 0.30f, 0, 3, 0.55f).col = ICE;
            NullFx.add(m, NullFx.GLOW, 3.4f, 1.2f, 0, 3, 0.9f, ICE).light = true;
            NullFx.add(m, NullFx.GLOW, 1.7f, 0.3f, 0, 3, 1f, NullFx.WHITE).light = true;
            NullFx.ring(m, out, 0.3f, 3.6f, 0, 4, 0.9f, ICE);
            NullFx.ring(m, out, 0.2f, 2.4f, 0.5f, 3.5f, 0.8f, NullFx.WHITE);
            NullFx.ring(g.add(0, 0.06, 0), UP, 0.3f, 3.0f, 0, 4.2f, 0.8f, ICE);
            Distortion.add(m, out, 0.5f, 3.6f, NullFx.real(), 6, 0.9f);
            // he is there in slices: light torn off to both sides, at every height of him
            for (int i = 0; i < 12; i++) {
                Vec3 w = side.scale(i % 2 == 0 ? 1 : -1), p = c.at(r.nextGaussian() * 0.12, 0.55 + 1.85 * i / 11, 0).add(w.scale(0.45 + r.nextDouble() * 0.3));
                NullFx.Piece s = NullFx.dart(p, w, NullFx.STREAK, 0.7f, 1.7f, 0.05f, i % 3 * 0.5f, 3.2f, 0.95f);
                s.vel = w.scale(0.10 + 0.08 * r.nextDouble());
                if (i % 3 == 0) s.col = ICE;
            }
            for (int i = 0; i < 10; i++) {
                double h = i * Math.PI / 5;
                NullFx.puff(r, g.add(Math.cos(h) * 0.45, 0.08, Math.sin(h) * 0.45), new Vec3(Math.cos(h) * 0.09, 0.01, Math.sin(h) * 0.09), 0.5f, 10, 0.45f);
            }
            NullFx.sound(level, m, SoundEvents.ENDERMAN_TELEPORT, 1.0f, 1.25f);
            NullFx.sound(level, m, SoundEvents.TRIDENT_RETURN, 0.8f, 1.4f);
            return;
        }
        // what is left of it runs off him upwards
        for (int i = 0; i < 4; i++) {
            NullFx.Piece s = NullFx.dart(c.at(r.nextGaussian() * 0.22, 0.5 + r.nextDouble() * 1.9, r.nextGaussian() * 0.26), UP, NullFx.STREAK, 0.25f, 0.7f, 0.04f, 0, 2, 0.8f - 0.08f * (t - HERE));
            s.vel = UP.scale(0.10);
            if (i % 2 == 0) s.col = ICE;
        }
    }

    private static void play(ClientLevel level, Run c, LivingEntity a, LivingEntity v, int t) {
        RandomSource r = level.random;
        boolean own = filming() == c;
        if (v != null && t > 0 && t < BALL && (t < SLOW || t % 4 == 0)) NullPullFx.skid(level, c.fwd, v, t < SLOW ? 0.75f - 0.03f * t : 0.12f, t, r);
        if (v != null && t < FILM) {
            // the air it goes through
            if (t < SLOW || t % 5 == 0) {
                Vec3 q = v.position().add(c.fwd.scale(-0.5)).add(r.nextGaussian() * 0.35, 0.3 + r.nextDouble() * 1.2, r.nextGaussian() * 0.35);
                NullFx.dart(q, c.fwd.scale(-1), NullFx.STREAK, 0.4f, 1.3f, 0.045f, 0, 6, 0.6f).vel = c.fwd.scale(-0.06);
            }
        }
        if (t == SLOW && own) {
            NullFx.sound(level, a.position(), SoundEvents.WARDEN_SONIC_CHARGE, 0.7f, 0.5f);
            NullFx.sound(level, a.position(), SoundEvents.BEACON_DEACTIVATE, 0.8f, 0.5f);
        }
        if (t == BALL) {
            Vec3 p = hand(c, a, t, 1f);
            NullFx.ring(p, c.fwd, 0.04f, 0.55f, 0, 3, 0.9f, RED);
            NullFx.sound(level, p, SoundEvents.RESPAWN_ANCHOR_CHARGE, 0.7f, 1.3f);
            NullFx.sound(level, p, SoundEvents.AMETHYST_BLOCK_RESONATE, 1.0f, 0.8f);
        }
        if (own && t >= FILM && t < SHOT) {
            // the circles closing, the heart, the flash, the drops
            int k = t - FILM;
            if (k == 0 || k == 7 || k == 16) NullFx.sound(level, a.position(), SoundEvents.TRIDENT_RIPTIDE_1, 0.5f, 0.6f + 0.02f * k);
            if (k % 13 == 3) NullFx.sound(level, a.position(), SoundEvents.WARDEN_HEARTBEAT, 1.2f, 0.65f);
            if (k == 26) NullFx.sound(level, a.position(), SoundEvents.AMETHYST_BLOCK_RESONATE, 1.0f, 1.2f);
            if (k == 31) NullFx.sound(level, a.position(), SoundEvents.WARDEN_SONIC_CHARGE, 0.8f, 1.5f);
            if (k == 36) NullFx.sound(level, a.position(), SoundEvents.FIRECHARGE_USE, 0.6f, 0.6f);
        }
        if (t == HIT) {
            Vec3 p = hand(c, a, t, 1f);
            double far = Math.max(0.3, p.subtract(c.at(0, 0, 0)).dot(c.fwd) + c.its(HIT) - 0.15);
            c.left = NullShotFx.shoot(level, a, p, c.fwd.scale(-1), far);
        }
        if (v == null) return;
        if (t > HIT + 1 && t < KNEEL - 3) {
            float k = 1 - (t - HIT) / (float) (KNEEL - 2 - HIT);
            NullPullFx.skid(level, c.fwd.scale(-1), v, k, t, r);
            for (int i = 0; i < 2; i++) {
                // red torn off along with it
                Vec3 o = c.fwd.scale(-1).add(NullFx.sph(r, 0.4)).normalize();
                NullFx.Piece s = NullFx.dart(v.position().add(c.fwd.scale(0.35)).add(r.nextGaussian() * 0.25, 0.5 + r.nextDouble() * 0.8, r.nextGaussian() * 0.25), o, NullFx.SHARD, 0.25f, 0.5f * k + 0.1f, 0.3f, 0, 5, 0.9f);
                s.col = RED;
                s.vel = o.scale(0.1);
            }
        }
        if (t == KNEEL) {
            for (int i = 0; i < 8; i++) {
                double g = i * Math.PI / 4;
                NullFx.puff(r, v.position().add(Math.cos(g) * 0.3, 0.07, Math.sin(g) * 0.3), new Vec3(Math.cos(g) * 0.04, 0.01, Math.sin(g) * 0.04), 0.45f, 10, 0.45f);
            }
            NullFx.sound(level, v.position(), SoundEvents.PLAYER_SMALL_FALL, 0.9f, 0.7f);
        }
        if (t == DOWN) {
            for (int i = 0; i < 10; i++) {
                double g = i * Math.PI / 5;
                NullFx.puff(r, a.position().add(Math.cos(g) * 0.35, 0.07, Math.sin(g) * 0.35), new Vec3(Math.cos(g) * 0.05, 0.01, Math.sin(g) * 0.05), 0.45f, 10, 0.45f);
            }
            NullFx.sound(level, a.position(), SoundEvents.PLAYER_SMALL_FALL, 0.9f, 0.9f);
        }
    }

    // ================================================================== drawn along with the third ability's (NullShotFx.onRender)
    /** Is there red behind everybody? */
    static boolean red() {
        Run c = filming();
        return c != null && c.t >= BALL - 1 && c.t < HIT + NullShotFx.RUSH;
    }

    static void behind(RenderLevelStageEvent event, float time, float partial) {
        Run c = filming();
        if (c == null || c.t < BALL || two(c)) return;
        float t = c.t + partial;
        NullShotFx.behind(event, time, c.left < 0 ? -1 : (time - c.left) / NullShotFx.RUSH, 0.80f * mix(BALL, BALL + 5, t), c.at(0, 0.95, -c.its(HIT)));
    }

    /** The sphere on his hand, and what the shot throws round him. */
    static void sphere(float time, float partial) {
        Minecraft mc = Minecraft.getInstance();
        for (Run c : ALL.values()) {
            float t = c.time(partial);
            if (two(filming()) || t < BALL || !(mc.level.getEntity(c.owner) instanceof LivingEntity a)) continue;
            if (c.left >= 0) {
                Vec3 side = new Vec3(c.fwd.z, 0, -c.fwd.x);
                NullShotFx.around(c.owner, c.left, a.getPosition(partial), c.fwd.scale(-1), side, time);
                continue;
            }
            Vec3 p = hand(c, a, t, partial);
            if (t >= SHOT) {
                // (the one that grew before his face; it swells as the arm goes out)
                NullShotFx.twin(p, t - SHOT, 0.19 * Mth.lerp(mix(SHOT, HIT - 1, t), 0.40, 1.0), 0.08);
                continue;
            }
            double k = 0.30 * mix(BALL, BALL + 4, t);
            NullShotFx.card(p, 2.3 * k, 0, NullShotFx.LIGHT, 0, 0, 0.75f);
            float on = t - BALL + READY;
            NullShotFx.hooks(p, on, 0.75 * k, (float) Math.min(1, k * 1.6));
            NullShotFx.threads(p, on, k, 0.06);
            NullShotFx.card(p, 0.31 / 0.42 * k, 0.08, NullShotFx.ORB, 0.3f, 1f, 1f);
        }
    }


    // ================================================================== the second part
    static boolean ready() {
        if (shader != null) return true;
        if (broken) return false;
        try {
            shader = new ShaderInstance(Minecraft.getInstance().getResourceManager(), new ResourceLocation(BGBlades.MOD_ID, "null_face"), DefaultVertexFormat.POSITION_TEX_COLOR);
        } catch (Throwable ex) {
            broken = true;
            BGBlades.LOGGER.warn("[bgblades] face shader not loaded: {}", ex.toString());
        }
        return shader != null;
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (ALL.isEmpty() || event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL) return;
        Run c = filming();
        if (!two(c) || !ready()) return;
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        try {
            if (copy == null || copy.width != main.width || copy.height != main.height) {
                if (copy != null) copy.destroyBuffers();
                copy = new TextureTarget(main.width, main.height, true, Minecraft.ON_OSX);
                if (main.isStencilEnabled()) copy.enableStencil();
            }
            copy.copyDepthFrom(main);
            GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, main.frameBufferId);
            GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, copy.frameBufferId);
            GlStateManager._glBlitFrameBuffer(0, 0, main.width, main.height, 0, 0, main.width, main.height, GL30.GL_COLOR_BUFFER_BIT, GL30.GL_NEAREST);
            main.bindWrite(false);
            shader.safeGetUniform("Ult").set((c.t + event.getPartialTick() - FILM) * 1.5f, main.width / (float) main.height, 1.2f, (float) (c.face == null ? 1.5 : c.face.distanceTo(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition())));
            RenderSystem.backupProjectionMatrix();
            RenderSystem.setProjectionMatrix(new Matrix4f(), VertexSorting.ORTHOGRAPHIC_Z);
            PoseStack view = RenderSystem.getModelViewStack();
            view.pushPose();
            view.setIdentity();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.disableDepthTest();
            RenderSystem.depthMask(false);
            RenderSystem.disableCull();
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.setShader(() -> shader);
            RenderSystem.setShaderTexture(0, copy.getColorTextureId());
            RenderSystem.setShaderTexture(1, copy.getDepthTextureId());
            BufferBuilder b = Tesselator.getInstance().getBuilder();
            b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            for (int[] q : new int[][]{{-1, -1}, {1, -1}, {1, 1}, {-1, 1}}) b.vertex(q[0], q[1], 0).uv((q[0] + 1) / 2f, (q[1] + 1) / 2f).color(1f, 1f, 1f, 1f).endVertex();
            BufferUploader.drawWithShader(b.end());
            view.popPose();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.restoreProjectionMatrix();
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableBlend();
            RenderSystem.depthMask(true);
            RenderSystem.enableDepthTest();
            RenderSystem.enableCull();
        } catch (Throwable ex) {
            broken = true;
            shader = null;
            BGBlades.LOGGER.warn("[bgblades] face shader disabled: {}", ex.toString());
            main.bindWrite(false);
        }
    }

    /** For the test run's log. */
    public static String debug() {
        Run c = ALL.isEmpty() ? null : ALL.values().iterator().next();
        return c == null ? "none" : "t=" + c.t + " shader=" + (shader != null) + " far=" + c.far + " face=" + c.face;
    }
}
