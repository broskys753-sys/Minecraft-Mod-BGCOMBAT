package dev.bgblades.client.fx;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.bgblades.BGBlades;
import dev.bgblades.client.CamLock;
import dev.bgblades.combat.GojoComboSystem;
import dev.bgblades.config.CombatConfig;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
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

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

import static dev.bgblades.combat.GojoComboSystem.BLOWS;
import static dev.bgblades.combat.GojoComboSystem.FIN;
import static dev.bgblades.combat.GojoComboSystem.HIT;
import static dev.bgblades.combat.GojoComboSystem.LAND;
import static dev.bgblades.combat.GojoComboSystem.LEN;
import static dev.bgblades.combat.GojoComboSystem.MISS_LEN;
import static dev.bgblades.combat.GojoComboSystem.PART2;
import static dev.bgblades.combat.GojoComboSystem.RETURN;

/**
 * 0.85: Gojo's first ability on the client (GojoComboSystem). For the one who does it: phase one seen from his right side,
 * phase two the four shots of the user's "Mossa1.mp4" (side on; from straight above; over the target's shoulder
 * into his face; the last blow in black and white), then the camera goes slowly back to the view it was taken from. The rest
 * see it all in the world. Positions are in the pair's frame: x = his right, y = up, z = forward (from his feet).
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, value = Dist.CLIENT)
public final class GojoComboFx {
    private static final ResourceLocation DROP = tex("gojo_drop");
    private static final float[] DARK = {0.02f, 0.02f, 0.03f}, RED = {0.42f, 0.03f, 0.07f}, WHITE = GojoFx.WHITE;
    private static final Vec3 UP = new Vec3(0, 1, 0);
    /** The cuts: from above, over its shoulder. The black and white: the two of them, scraps, white strokes, over. */
    private static final float ABOVE = GojoComboSystem.quick(69.3f), FACE = GojoComboSystem.quick(94.7f), INK = FIN + 0.5f, SCRAPS = FIN + 2.2f, STROKES = FIN + 3.6f, CLEAR = FIN + 7.6f;
    /** The swing from one of its shoulders to the other and back. */
    private static final float OVER0 = GojoComboSystem.quick(98.6f), OVER1 = GojoComboSystem.quick(101f), OVER2 = GojoComboSystem.quick(103.6f), OVER3 = GojoComboSystem.quick(105.6f);
    /** Which of BLOWS go to the body. */
    private static final String WHERE = "ffbfbfbbffbffffffff";

    private static final class Run {
        final int owner, target;
        final Vec3 origin, fwd;
        final double d0;
        final float yaw0;
        final CameraType view;
        double baseY;
        int t;

        Run(int owner, int target, Vec3 origin, Vec3 fwd, double d0, float yaw0, CameraType view) {
            this.owner = owner;
            this.target = target;
            this.origin = origin;
            this.fwd = fwd;
            this.d0 = d0;
            this.yaw0 = yaw0;
            this.view = view;
        }

        Vec3 dir(double x, double y, double z) {
            return new Vec3(-fwd.z * x + fwd.x * z, y, fwd.x * x + fwd.z * z);
        }
    }

    private static final Map<Integer, Run> ALL = new HashMap<>();
    private static ShaderInstance shader;
    private static RenderTarget copy;
    private static boolean broken;

    private GojoComboFx() {}

    private static ResourceLocation tex(String n) {
        return new ResourceLocation(BGBlades.MOD_ID, "textures/entity/" + n + ".png");
    }

    // ================================================================== who, where
    static boolean busy(int id) {
        return ALL.containsKey(id);
    }

    public static boolean playing(LivingEntity e) {
        Run run = ALL.get(e.getId());
        return run != null && run.target >= 0;
    }

    /** His own run while the camera is in the film. */
    private static Run filming() {
        Minecraft mc = Minecraft.getInstance();
        Run run = mc.player == null ? null : ALL.get(mc.player.getId());
        return run != null && run.target >= 0 && CamLock.filming() ? run : null;
    }

    static void start(ClientLevel level, int owner, int target) {
        if (!(level.getEntity(owner) instanceof LivingEntity a)) return;
        Minecraft mc = Minecraft.getInstance();
        Entity v = target < 0 ? null : level.getEntity(target);
        Vec3 fwd = AkazaFx.fwd(a);
        double d0 = 1.2;
        if (v != null) {
            Vec3 d = v.position().subtract(a.position()).multiply(1, 0, 1);
            d0 = d.length();
            if (d0 > 0.03) fwd = d.normalize();
        }
        Run run = new Run(owner, target, a.position(), fwd, d0, a.getYRot(), CamLock.typeBefore(mc));
        run.baseY = v != null ? v.getY() : a.getY();
        ALL.put(owner, run);
        if (target >= 0 && a == mc.player && CombatConfig.get().cinematicCamera) CamLock.film(mc, partial -> camera(mc, run, a, partial), LEN + 2);
    }

    static void end(int owner) {
        Run run = ALL.remove(owner);
        Minecraft mc = Minecraft.getInstance();
        if (run == null || mc.player == null || mc.player.getId() != owner) return;
        mc.player.setMaxUpStep(0.6f);
        if (run.target >= 0) CamLock.stop(mc);
    }

    static void unred(ClientLevel level) {
        for (Run c : ALL.values()) if (c.target >= 0 && level.getEntity(c.target) instanceof LivingEntity v && v.isAlive()) v.hurtTime = 0;
    }

    // ================================================================== the camera
    private static float mix(float from, float to, float t) {
        float u = Mth.clamp((t - from) / (to - from), 0f, 1f);
        return u * u * (3 - 2 * u);
    }

    private static double side(Vec3 a, Vec3 b, double k, int axis) {
        return Mth.lerp(k, axis == 0 ? a.x : axis == 1 ? a.y : a.z, axis == 0 ? b.x : axis == 1 ? b.y : b.z);
    }

    private static Vec3 lerp(Vec3 a, Vec3 b, double k) {
        return new Vec3(side(a, b, k, 0), side(a, b, k, 1), side(a, b, k, 2));
    }

    private static Vec3 clear(Minecraft mc, Vec3 from, Vec3 at) {
        if (mc.level == null || mc.player == null || at.distanceToSqr(from) < 0.01) return at;
        HitResult hit = mc.level.clip(new ClipContext(from, at, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player));
        if (hit.getType() == HitResult.Type.MISS) return at;
        Vec3 d = at.subtract(from);
        double l = d.length(), k = hit.getLocation().subtract(from).length() - 0.2;
        return from.add(d.scale(Math.max(0.1, k / l)));
    }

    /** Where the camera stands and what it looks at, in the pair's frame. */
    private static Vec3[] shot(Run c, float t) {
        double d = GojoComboSystem.plan(c.d0, Math.min(t, FIN))[1];
        Vec3 by = Vec3.ZERO;
        for (int b : BLOWS) if (t >= b && t < b + 6) by = jolt(t - b, 0.028);
        if (t >= HIT && t < HIT + 8) by = jolt(t - HIT, 0.07);
        if (t >= FIN && t < FIN + 9) by = jolt(t - FIN, 0.09);
        Vec3 at, look;
        if (t < PART2) {
            // from his right, square to the two of them, whole; it draws off a little
            double z = 0.5 * d;
            at = new Vec3(3.5 + 0.55 * mix(HIT, PART2, t), 1.25, z);
            look = new Vec3(0, 1.0, z);
        } else if (t < ABOVE) {
            // the same side, close: from the waist up, a slow push
            double k = mix(PART2, 33, t), u = (t - PART2) / (ABOVE - PART2);
            double z = 0.55 * d;
            at = new Vec3(2.45 - 0.2 * u, 1.38, z - 0.10 + 0.1 * u);
            look = new Vec3(0, 1.36 + 0.02 * k, z);
        } else if (t < FACE) {
            // from straight above, his way to the right of the picture
            double u = (t - ABOVE) / (FACE - ABOVE), z = 0.5 * d + 0.05 * u;
            at = new Vec3(0.03, 3.45 - 0.12 * u, z);
            look = new Vec3(0, 1.0, z);
        } else {
            // over the target's shoulder, into his face; it swings from one side to the other with the blows
            double over = mix(OVER0, OVER1, t) * (1 - mix(OVER2, OVER3, t)), after = t < SCRAPS ? 0 : 1;
            double x = -0.98 + 1.96 * over + 0.10 * mix(OVER3, FIN - 1, t) + 1.13 * after, aim = (0.22 + 0.16 * mix(FIN - 8, FIN - 4, t)) * (1 - 2 * over) - 0.75 * after;
            at = new Vec3(x, 1.66, 2.42 + 0.25 * after);
            look = new Vec3(aim, 1.46, 0.15);
        }
        return new Vec3[]{at.add(by), look.add(by)};
    }

    private static Vec3 jolt(float q, double k) {
        double e = k * Math.exp(-0.55 * q);
        return new Vec3(e * 0.4 * Math.sin(q * 7.7), e * Math.sin(q * 5.3 + 1), e * Math.sin(q * 6.1 + 2));
    }

    /** The film, every frame: in from his own view, the shots, and back to that view. A view is an angle, how far it stands from
     *  his eyes along it, and what is left over: each goes from one to the other evenly, so the camera comes round him and never through him. */
    private static Vec3[] camera(Minecraft mc, Run run, LivingEntity a, float partial) {
        float t = run.t + partial;
        Vec3 feet = a.getPosition(partial), eye = a.getEyePosition(partial);
        float in = mix(0, 4.5f, t), out = Mth.clamp((t - RETURN) / (LEN - 1 - RETURN), 0f, 1f);
        Vec3[] s = shot(run, Math.min(t, RETURN));
        Vec3 at = feet.add(run.dir(s[0].x, s[0].y, s[0].z)), look = feet.add(run.dir(s[1].x, s[1].y, s[1].z));
        float own = in < 1f ? 1f - in : out;
        if (own <= 0f) {
            at = clear(mc, feet.add(run.dir(0, 1.3, 0.3)), at);
            return new Vec3[]{at, look};
        }
        Vec3 d = look.subtract(at).normalize();
        float yaw = (float) (Mth.atan2(-d.x, d.z) * Mth.RAD_TO_DEG), pitch = (float) (-Mth.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)) * Mth.RAD_TO_DEG);
        double r = eye.subtract(at).dot(d);
        Vec3 left = at.subtract(eye.subtract(d.scale(r)));
        float[] home = CamLock.home(mc, run.view, partial);
        float y = yaw + Mth.wrapDegrees(home[0] - yaw) * own, p = Mth.lerp(own, pitch, home[1]);
        Vec3 way = Vec3.directionFromRotation(p, y);
        Vec3 pos = eye.subtract(way.scale(Mth.lerp(own, r, home[2]))).add(left.scale(1 - own));
        pos = clear(mc, eye, pos);
        return new Vec3[]{pos, pos.add(way.scale(4))};
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onFov(ViewportEvent.ComputeFov event) {
        Run run = filming();
        if (run == null || !event.usedConfiguredFov()) return;
        float t = (float) (run.t + event.getPartialTick());
        double fov = t < PART2 ? 54 : t < ABOVE ? 44 : t < FACE ? 50 : 46;
        float own = Math.max(1 - mix(0, 4.5f, t), Mth.clamp((t - RETURN) / (LEN - 1 - RETURN), 0f, 1f));
        event.setFOV(Mth.lerp(own, fov, event.getFOV()));
    }

    /** Nobody else is in the picture; and he is not either, when the camera is in his own eyes. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLiving(RenderLivingEvent.Pre<?, ?> event) {
        Run run = filming();
        if (run == null) return;
        Minecraft mc = Minecraft.getInstance();
        LivingEntity e = event.getEntity();
        if (e == mc.player) {
            if (run.view.isFirstPerson() && mc.gameRenderer.getMainCamera().getPosition().distanceTo(e.getEyePosition(event.getPartialTick())) < 0.8) event.setCanceled(true);
        } else if (e.getId() != run.target && run.t >= PART2 && run.t < RETURN) event.setCanceled(true);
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
        Iterator<Run> it = ALL.values().iterator();
        while (it.hasNext()) {
            Run run = it.next();
            int t = ++run.t;
            boolean miss = run.target < 0;
            if (!(mc.level.getEntity(run.owner) instanceof LivingEntity a) || !a.isAlive() || t > (miss ? MISS_LEN : LEN) + 4) {
                it.remove();
                if (mc.player != null && mc.player.getId() == run.owner) {
                    mc.player.setMaxUpStep(0.6f);
                    if (!miss) CamLock.stop(mc);
                }
                continue;
            }
            LivingEntity v = !miss && mc.level.getEntity(run.target) instanceof LivingEntity le ? le : null;
            if (!miss) place(mc, run, a, v, t);
            play(mc.level, run, a, v, t, miss);
        }
    }

    private static void place(Minecraft mc, Run c, LivingEntity a, LivingEntity v, int t) {
        double along = a.position().subtract(c.origin).dot(c.fwd);
        if (a == mc.player) {
            a.setMaxUpStep(1.05f);
            double[] next = GojoComboSystem.plan(c.d0, t + 1);
            double step = Mth.clamp(next[0] - along, -0.5, 1.2);
            // the target held back by a wall: he does not walk into it
            if (v != null && step > 0 && t < FIN) step = Mth.clamp(v.position().subtract(a.position()).dot(c.fwd) - next[1] + 0.45, 0, step);
            Vec3 d = c.fwd.scale(step);
            a.setDeltaMovement(d.x, Math.min(0, a.getDeltaMovement().y), d.z);
            // the way he looked before it began, by the time the camera is back
            if (t >= RETURN) {
                float to = (float) (Mth.atan2(c.fwd.z, c.fwd.x) * Mth.RAD_TO_DEG) - 90f;
                AkazaFx.lockYaw = to + Mth.wrapDegrees(c.yaw0 - to) * Mth.clamp((t - RETURN) / (float) (LEN - 2 - RETURN), 0f, 1f);
            }
            if (mc.getCameraEntity() != a) mc.player.connection.send(new net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.PosRot(
                    a.getX(), a.getY(), a.getZ(), a.getYRot(), a.getXRot(), a.onGround()));
        }
        if (v == null || v == mc.player || !v.isAlive() || t > LAND) return;
        v.hurtTime = 0;
        double[] now = GojoComboSystem.plan(c.d0, t);
        if (now[3] < 0.01 && t < FIN) c.baseY = v.getY();
        Vec3 to = a.position().add(c.dir(now[2], 0, now[1]));
        double y = t < FIN ? v.getY() : c.baseY + now[3];
        Vec3 by = new Vec3(to.x - v.getX(), y - v.getY(), to.z - v.getZ());
        if (by.horizontalDistanceSqr() < 9 && mc.level.noCollision(v, v.getBoundingBox().move(by).deflate(1e-3))) v.setPos(to.x, y, to.z);
    }

    private static Vec3 at(Run c, LivingEntity a, double x, double y, double z) {
        return a.position().add(c.dir(x, y, z));
    }

    // ================================================================== what is seen
    private static void play(ClientLevel level, Run c, LivingEntity a, LivingEntity v, int t, boolean miss) {
        RandomSource r = level.random;
        double d = miss ? 1.2 : GojoComboSystem.plan(c.d0, t)[1];
        if (t == 1) {
            GojoFx.ring(a.position().add(0, 0.07, 0), UP, 0.5f, 2.4f, 0, 7, 0.6f, WHITE);
            GojoFx.sound(level, a.position(), SoundEvents.PLAYER_ATTACK_SWEEP, 0.7f, 0.7f);
        }
        if (t == HIT) {
            Vec3 p = at(c, a, 0, 0.98, miss ? 0.95 : d - 0.22);
            if (miss) {
                GojoFx.ring(p, c.fwd, 0.2f, 1.2f, 0, 6, 0.6f, WHITE);
                return;
            }
            GojoFx.punch(level, a, p, c.fwd, 1.15f);
            GojoFx.ring(at(c, a, 0, 0.98, d + 0.45), c.fwd, 0.4f, 3.0f, 0.6f, 8, 0.75f, WHITE);
            for (int i = 0; i < 9; i++) {
                Vec3 o = c.dir(r.nextGaussian() * 0.35, r.nextGaussian() * 0.35, 1);
                GojoFx.dart(p.add(o.scale(0.5)), o, GojoFx.STREAK, 0.5f, 1.5f, 0.05f, 0.2f, 5, 0.8f).vel = o.scale(0.08);
            }
            GojoFx.stones(level, a.position(), 10, 0.14);
            EffectsManager.shakeOnly(p, 0.7f, 7);
            GojoFx.sound(level, p, SoundEvents.GENERIC_EXPLODE, 0.35f, 1.5f);
        }
        if (miss) return;
        if (t == 13 || t == 18) {
            // the hop: dust where he leaves from, where he comes down
            for (int i = 0; i < 6; i++) {
                double g = r.nextDouble() * Math.PI * 2;
                GojoFx.puff(r, a.position().add(Math.cos(g) * 0.25, 0.08, Math.sin(g) * 0.25), new Vec3(Math.cos(g) * 0.05, 0.01, Math.sin(g) * 0.05), 0.45f, 9, 0.45f);
            }
            GojoFx.sound(level, a.position(), t == 13 ? SoundEvents.PLAYER_ATTACK_WEAK : SoundEvents.PLAYER_SMALL_FALL, 0.6f, 0.9f);
        }
        if (t == PART2 + 1) {
            if (filming() != c) GojoFx.ring(at(c, a, 0, 0.95, 0.1), c.fwd, 0.4f, 2.2f, 0, 6, 0.6f, WHITE);
            GojoFx.sound(level, a.position(), SoundEvents.PLAYER_ATTACK_SWEEP, 0.9f, 0.8f);
        }
        for (int i = 0; i < BLOWS.length; i++) {
            boolean right = GojoComboSystem.ARMS.charAt(i) == 'R', low = WHERE.charAt(i) == 'b';
            if (t == BLOWS[i] - 1) {
                // the fist seen all along its way, as in the video
                double s = right ? 1 : -1;
                GojoFx.sweep(at(c, a, 0.12 * s, low ? 1.0 : 1.38, d * 0.42), c.dir(s, low ? -0.25 : 0.12, 0), c.dir(0, 0, 1), UP, 0.45f, 0.62f, 0.1f, 1.45f, 0.20f, 0.2f, 0.9f, 3f, 0.55f);
                GojoFx.sound(level, a.position(), SoundEvents.PLAYER_ATTACK_SWEEP, 0.5f, 1.1f + 0.3f * r.nextFloat());
            }
            if (t == BLOWS[i]) blow(level, c, a, d, right, low, i == 0 || i == 8 || i >= 16, t, r);
        }
        if (t == FIN - 6) GojoFx.sound(level, a.position(), SoundEvents.WARDEN_SONIC_CHARGE, 0.4f, 1.9f);
        if (t == FIN) {
            Vec3 p = at(c, a, 0, 1.5, d - 0.2), f = c.dir(-0.75, 0.1, 0.65);
            GojoFx.punch(level, a, p, f, 1.7f);
            GojoFx.ring(at(c, a, -0.5, 1.5, d + 0.35), f, 0.6f, 4.6f, 0.4f, 9, 0.9f, WHITE);
            Distortion.add(p, f, 0.8f, 5f, GojoFx.real(), 9, 1f);
            specks(c, p, f, 26, 0.20, 0.085f, DARK, r);
            GojoFx.stones(level, a.position(), 22, 0.2);
            EffectsManager.shakeOnly(p, 1.0f, 9);
            GojoFx.sound(level, p, SoundEvents.GENERIC_EXPLODE, 0.7f, 1.2f);
            GojoFx.sound(level, p, SoundEvents.PLAYER_ATTACK_CRIT, 1.0f, 0.55f);
        }
        if (t > FIN && t < LAND && v != null && t % 2 == 0) GojoFx.puff(r, v.position().add(0, 0.6, 0), Vec3.ZERO, 0.7f, 9, 0.35f);
        if (t == FIN + 7) {
            // what flies after it
            Vec3 from = at(c, a, -0.35, 1.55, 0.75);
            for (int i = 0; i < 26; i++) {
                Vec3 o = c.dir(-0.25 - 0.8 * r.nextDouble(), (r.nextDouble() - 0.35) * 0.75, (r.nextDouble() - 0.5) * 0.7);
                GojoFx.Piece p = GojoFx.add(from.add(o.scale(0.5)), DROP, 0.05f + 0.13f * r.nextFloat() * r.nextFloat(), 0.04f, r.nextFloat() * 0.6f, 12 + r.nextInt(6), 1f, RED);
                p.vel = o.scale(0.045);
                p.fall = 0.004f;
                p.hold = 0.8f;
                p.dir = r.nextInt(3) == 0 ? o.normalize() : null;
                p.wide = 0.35f;
            }
        }
        if (t == LAND && v != null) GojoFx.crash(level, v);
    }

    /** Hard little scraps, thrown on along the blow. */
    private static void specks(Run c, Vec3 p, Vec3 way, int n, double speed, float size, float[] col, RandomSource r) {
        for (int i = 0; i < n; i++) {
            GojoFx.Piece q = GojoFx.add(p.add(GojoFx.sph(r, 0.35)), DROP, size * (0.35f + r.nextFloat()), size * 0.35f, r.nextFloat() * 0.7f, 8 + r.nextInt(8), 1f, col);
            q.vel = way.scale(speed * (0.1 + 0.6 * r.nextDouble())).add(GojoFx.sph(r, speed * 0.6)).add(0, speed * 0.45 * r.nextDouble(), 0);
            q.turn = (float) (r.nextGaussian() * 0.35);
            q.fall = 0.006f;
            q.hold = 0.7f;
        }
    }

    private static void blow(ClientLevel level, Run c, LivingEntity a, double d, boolean right, boolean low, boolean big, int t, RandomSource r) {
        Vec3 p = at(c, a, 0, low ? 1.0 : 1.52, d - (low ? 0.2 : 0.3)), way = c.dir(right ? -0.45 : 0.45, low ? 0.1 : 0.15, 0.85).normalize();
        boolean above = t >= ABOVE && t < FACE, own = filming() != null && filming().owner == c.owner;
        float k = big ? 1f : 0.7f;
        specks(c, p, way, big ? 16 : 10, 0.15, 0.06f, above ? WHITE : DARK, r);
        for (int i = 0; i < (above ? 6 : 3); i++) {
            Vec3 o = way.add(GojoFx.sph(r, 1.1)).normalize();
            GojoFx.dart(p.add(o.scale(0.28)), o, GojoFx.SHARD, 0.12f, 0.34f * k, 0.16f, 0.2f, 4, 0.9f).vel = o.scale(0.06);
        }
        // (seen from so near in the film a star would hide the two of them, and the video has none)
        if (!own) GojoFx.add(p, GojoFx.STAR, 0.5f * k, 1.0f * k, 0, 3, 0.9f, WHITE);
        if (!own) GojoFx.ring(p, way, 0.15f * k, 1.5f * k, 0.2f, 5, 0.7f, WHITE);
        Distortion.add(p, way, 0.3f, 1.4f * k, GojoFx.real(), 5, 0.6f);
        if (!own) EffectsManager.shakeOnly(p, 0.25f * k, 3);
        GojoFx.sound(level, p, SoundEvents.PLAYER_ATTACK_STRONG, 0.8f, (low ? 0.70f : 0.88f) + 0.12f * r.nextFloat());
        GojoFx.sound(level, p, big ? SoundEvents.PLAYER_ATTACK_CRIT : SoundEvents.PLAYER_ATTACK_KNOCKBACK, 0.5f, 0.75f + 0.1f * r.nextFloat());
    }

    // ================================================================== over them (behind them the real world: no painted sky or floor, the user does not want them)
    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (ALL.isEmpty() || event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL) return;
        Run run = filming();
        if (run == null) return;
        float t = run.t + event.getPartialTick();
        if (t >= INK && t < CLEAR) ink(t);
    }

    private static boolean ready() {
        if (shader != null) return true;
        if (broken) return false;
        try {
            shader = new ShaderInstance(Minecraft.getInstance().getResourceManager(), new ResourceLocation(BGBlades.MOD_ID, "gojo_ink"), DefaultVertexFormat.POSITION_TEX_COLOR);
        } catch (Throwable ex) {
            broken = true;
            BGBlades.LOGGER.warn("[bgblades] ink shader not loaded: {}", ex.toString());
        }
        return shader != null;
    }

    /** The last blow: whatever stands near the camera (read off the depth of the picture) in black on white, scraps, strokes. */
    private static void ink(float t) {
        if (!ready()) return;
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        try {
            if (copy == null || copy.width != main.width || copy.height != main.height) {
                if (copy != null) copy.destroyBuffers();
                copy = new TextureTarget(main.width, main.height, true, Minecraft.ON_OSX);
                if (main.isStencilEnabled()) copy.enableStencil();
            }
            copy.copyDepthFrom(main);
            main.bindWrite(false);
            int what = t < SCRAPS ? 0 : t < STROKES ? 1 : 2;
            shader.safeGetUniform("Ult").set((float) what, t - (what == 0 ? INK : what == 1 ? SCRAPS : STROKES), 3.3f, main.width / (float) main.height);
            RenderSystem.backupProjectionMatrix();
            RenderSystem.setProjectionMatrix(new Matrix4f(), com.mojang.blaze3d.vertex.VertexSorting.ORTHOGRAPHIC_Z);
            com.mojang.blaze3d.vertex.PoseStack view = RenderSystem.getModelViewStack();
            view.pushPose();
            view.setIdentity();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.disableDepthTest();
            RenderSystem.depthMask(false);
            RenderSystem.disableCull();
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.setShader(() -> shader);
            RenderSystem.setShaderTexture(0, copy.getDepthTextureId());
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
            BGBlades.LOGGER.warn("[bgblades] ink disabled: {}", ex.toString());
            main.bindWrite(false);
        }
    }

    /** No HUD in the film; in phase two the black bands of the video, gone as the camera leaves. */
    @SubscribeEvent
    public static void onGui(RenderGuiEvent.Pre event) {
        Run run = filming();
        if (run == null) return;
        float t = run.t + event.getPartialTick();
        GuiGraphics g = event.getGuiGraphics();
        int h = t < PART2 ? 0 : Math.round(g.guiHeight() * 0.115f * (1 - mix(RETURN, RETURN + 8, t)));
        if (h > 0) {
            g.fill(0, 0, g.guiWidth(), h, 0xFF000000);
            g.fill(0, g.guiHeight() - h, g.guiWidth(), g.guiHeight(), 0xFF000000);
        }
        if (t < RETURN + 8) event.setCanceled(true);
    }
}
