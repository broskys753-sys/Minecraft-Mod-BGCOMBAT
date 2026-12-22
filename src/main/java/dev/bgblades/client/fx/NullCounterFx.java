package dev.bgblades.client.fx;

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
import dev.bgblades.combat.NullCounterSystem;
import dev.bgblades.config.CombatConfig;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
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

import static dev.bgblades.combat.NullCounterSystem.BEHIND;
import static dev.bgblades.combat.NullCounterSystem.BLACK;
import static dev.bgblades.combat.NullCounterSystem.DOWN;
import static dev.bgblades.combat.NullCounterSystem.DROP;
import static dev.bgblades.combat.NullCounterSystem.HIT;
import static dev.bgblades.combat.NullCounterSystem.KICK;
import static dev.bgblades.combat.NullCounterSystem.LAG;
import static dev.bgblades.combat.NullCounterSystem.LAND;
import static dev.bgblades.combat.NullCounterSystem.LEG;
import static dev.bgblades.combat.NullCounterSystem.LEN;
import static dev.bgblades.combat.NullCounterSystem.OVER;
import static dev.bgblades.combat.NullCounterSystem.SHOWN;
import static dev.bgblades.combat.NullCounterSystem.STRIKE;
import static dev.bgblades.combat.NullCounterSystem.TURN;
import static dev.bgblades.combat.NullCounterSystem.UP;
import static dev.bgblades.combat.NullCounterSystem.WINDOW;
import static dev.bgblades.combat.NullCounterSystem.ZOOM;

/**
 * 0.92: Null's counter on the client (NullCounterSystem). The stance has the white contour of his parry. The film: the screen
 * black, for him and for the one who struck; out of the black the eyes of that one, very close, then the camera torn back and
 * there he is, over its shoulder, light running off his eyes ("Counter-Video1.mp4"); its head turning, his
 * leg, level, coming at the camera, the kick seen from the side, far off, with its great white strokes ("Counter-Video2.mp4"); the camera goes
 * down with him and back to the view it was taken from. Positions are in the Frame's own terms: x = his right, y = over the
 * ground, z = in front of him (the one he counters is there till the kick, then behind him).
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, value = Dist.CLIENT)
public final class NullCounterFx {
    private static final float[] WHITE = NullFx.WHITE, SKY = NullFx.SKY, PALE = NullFx.PALE, VIOLET = {0.62f, 0.16f, 1f}, DEEP = {0.22f, 0.10f, 0.95f}, BLUE = {0.16f, 0.55f, 1f};
    private static final Vec3 WORLD_UP = new Vec3(0, 1, 0);

    private static final class Run {
        final int owner, target;
        final NullCounterSystem.Frame f;
        final CameraType view;
        int t;

        Run(int owner, int target, NullCounterSystem.Frame f, CameraType view) {
            this.owner = owner;
            this.target = target;
            this.f = f;
            this.view = view;
        }

        Vec3 dir(double x, double y, double z) {
            Vec3 w = f.fwd();
            return new Vec3(-w.z * x + w.x * z, y, w.x * x + w.z * z);
        }
    }

    private static final Map<Integer, Run> ALL = new HashMap<>();
    /** Who is in the stance: entity id -> ticks. */
    private static final Map<Integer, Integer> WAITING = new HashMap<>();

    private NullCounterFx() {}

    // ================================================================== who, where
    static boolean busy(int id) {
        return ALL.containsKey(id);
    }

    /** Has he the contour now? */
    public static boolean waiting(Entity e) {
        return WAITING.getOrDefault(e.getId(), WINDOW) < WINDOW;
    }

    public static boolean playing(LivingEntity e) {
        return ALL.containsKey(e.getId()) || WAITING.containsKey(e.getId());
    }

    private static Run filming() {
        Minecraft mc = Minecraft.getInstance();
        Run run = mc.player == null ? null : ALL.get(mc.player.getId());
        return run != null && CamLock.filming() ? run : null;
    }

    static void stance(ClientLevel level, int owner) {
        WAITING.put(owner, 0);
        if (!(level.getEntity(owner) instanceof LivingEntity a)) return;
        Vec3 fwd = SeiranFx.fwd(a), right = new Vec3(-fwd.z, 0, fwd.x);
        NullFx.sound(level, a.position(), SoundEvents.PLAYER_ATTACK_SWEEP, 0.6f, 0.7f);
        NullFx.sound(level, a.position(), SoundEvents.AMETHYST_BLOCK_RESONATE, 0.8f, 1.5f);
        // the foot slid out
        for (int i = 0; i < 9; i++) NullFx.puff(level.random, a.position().add(right.scale(0.2 + 0.06 * i)).add(0, 0.07, 0), right.scale(0.05).add(0, 0.008, 0), 0.4f, 9, 0.45f);
        NullFx.stones(level, a.position().add(right.scale(0.5)), 5, 0.08);
    }

    static void start(ClientLevel level, int owner, int target, NullCounterSystem.Frame f) {
        WAITING.remove(owner);
        if (!(level.getEntity(owner) instanceof LivingEntity a)) return;
        Minecraft mc = Minecraft.getInstance();
        Run run = new Run(owner, target, f, CamLock.typeBefore(mc));
        ALL.put(owner, run);
        place(mc, run, a, level.getEntity(target) instanceof LivingEntity v ? v : null, 0);
        if (a == mc.player && CombatConfig.get().cinematicCamera) CamLock.film(mc, partial -> camera(mc, run, a, partial), LEN + 2);
        if (mc.player != null && (mc.player.getId() == owner || mc.player.getId() == target)) {
            NullFx.sound(level, mc.player.position(), SoundEvents.WARDEN_HEARTBEAT, 1.2f, 0.6f);
            NullFx.sound(level, mc.player.position(), SoundEvents.BEACON_DEACTIVATE, 0.9f, 0.5f);
        }
    }

    static void end(int owner) {
        WAITING.remove(owner);
        Run run = ALL.remove(owner);
        if (run != null) over(Minecraft.getInstance(), run);
    }

    private static void over(Minecraft mc, Run run) {
        if (mc.player != null && mc.player.getId() == run.owner) CamLock.stop(mc);
    }

    /** How fast time goes for the effects: all but stopped as the kick lands. */
    static float pace() {
        Run run = filming();
        return run != null && run.t >= HIT + 2 && run.t < LAG ? 0.06f : 1f; // (the flash is out, then it hangs there)
    }

    static void unred(ClientLevel level) {
        for (Run c : ALL.values()) if (level.getEntity(c.target) instanceof LivingEntity v && v.isAlive()) v.hurtTime = 0;
    }

    // ================================================================== the camera
    private static float mix(float from, float to, float t) {
        float u = Mth.clamp((t - from) / (to - from), 0f, 1f);
        return u * u * (3 - 2 * u);
    }

    private static Vec3 clear(Minecraft mc, Vec3 from, Vec3 at) {
        if (mc.level == null || mc.player == null || at.distanceToSqr(from) < 0.01) return at;
        HitResult hit = mc.level.clip(new ClipContext(from, at, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player));
        if (hit.getType() == HitResult.Type.MISS) return at;
        Vec3 d = at.subtract(from);
        double l = d.length(), k = hit.getLocation().subtract(from).length() - 0.2;
        return from.add(d.scale(Math.max(0.1, k / l)));
    }

    private static Vec3 lerp(double u, Vec3 a, Vec3 b) {
        return a.add(b.subtract(a).scale(u));
    }

    /** How far the camera has been torn back from the eyes (0..1). */
    private static double torn(float t) {
        double u = Mth.clamp((t - ZOOM) / 3.0, 0, 1);
        return 1 - Math.pow(1 - u, 3);
    }

    /** Where the camera stands, what it looks at, a point it must be seen from: in the frame's terms. */
    private static Vec3[] shot(Run c, float t) {
        double d = BEHIND + c.f.wide();
        if (t < TURN) {
            // its eyes; torn back; from before it, low, he is over it; a slow drift away
            double u = torn(t), v = mix(ZOOM + 3, TURN, t), w = mix(SHOWN - 4, ZOOM, t);
            Vec3 at = lerp(u, new Vec3(0.03, 1.70, d + 0.62 - 0.03 * w), new Vec3(0.40, 1.52, d + 1.06 + 0.12 * v));
            Vec3 look = lerp(u, new Vec3(0, 1.70, d), new Vec3(0.24, 1.76 + 0.02 * v, d));
            return new Vec3[]{at, look, new Vec3(0, 1.6, d + 0.3)};
        }
        if (t < LEG) {
            // from right behind it (he is behind the camera): its head and no more than the shoulders, in the middle
            double u = mix(TURN, LEG, t);
            return new Vec3[]{new Vec3(0, 1.88, d - 1.16 + 0.10 * u), new Vec3(0, 1.80, d), new Vec3(0, 1.64, d - 0.3)};
        }
        if (t < KICK) {
            // his right leg and nothing else, stretched out all but level across the picture, the foot on the right, coming nearer and nearer to the camera; everything shakes, up and down
            double u = Mth.clamp((t - LEG) / (KICK - 1 - LEG), 0, 1), k = 0.010 + 0.022 * u, y = k * (Math.sin(t * 2.9) + 0.5 * Math.sin(t * 5.3 + 1));
            Vec3 foot = foot(c, t), way = new Vec3(0.90 - 0.06 * u, 0.20, 0.40 + 0.06 * u).normalize();
            Vec3 look = foot.add(0, y + Mth.lerp(u, 0.03, 0.02), Mth.lerp(u, -0.22, -0.18));
            return new Vec3[]{look.add(way.scale(Mth.lerp(u, 1.75, 0.66))), look, foot.add(0.3, 0.3, 0.2)};
        }
        // from behind him, to his left, so that he is on the right of the picture and what he kicks goes away before it; down with
        // him (he is drawn a tick behind; the camera a little more, as he drops)
        double g = Mth.lerp(mix(LAG, LAND, t), -0.34, -0.16), fly = mix(LAG, LAND, t), back = mix(LAND + 3, DROP, t), away = fly * (1 - back);
        double his = c.f.his(t - 1).y - c.f.y(), y = c.f.his(t - 1.12f).y - c.f.y();
        Vec3 fwd = new Vec3(-Math.sin(g), 0, Math.cos(g)), side = new Vec3(Math.cos(g), 0, Math.sin(g));
        Vec3 at = fwd.scale(-3.3 - 0.5 * away).add(side.scale(-1.35)).add(0, y + 1.75 + 0.25 * away, 0);
        Vec3 look = at.add(fwd.scale(4)).add(side.scale(0.12)).add(0, -0.85 - 0.55 * away, 0);
        Vec3 by = Vec3.ZERO;
        if (t >= HIT && t < LAG) by = side.scale(0.035 * Math.sin(t * 9.1)).add(0, 0.03 * Math.sin(t * 7.3 + 1), 0); // (held, it trembles)
        if (t >= LAG) by = jolt(t - LAG, 0.14);
        if (t >= LAND) by = by.add(jolt(t - LAND, 0.10));
        if (t >= DOWN) by = by.add(jolt(t - DOWN, 0.09));
        return new Vec3[]{at.add(by), look.add(by), new Vec3(0, his + 1.5, 0)};
    }

    /** His right heel as he holds the leg out (anims_null: g_leg*), in the frame's terms. */
    private static Vec3 foot(Run c, float t) {
        double u = Mth.clamp((t - LEG) / (KICK - LEG), 0, 1);
        return new Vec3(0.19, STRIKE + 0.58 + 0.05 * u, c.f.slid(Math.max(t - 1, LEG)) + 0.76 + 0.02 * u);
    }

    private static Vec3 jolt(float q, double k) {
        double e = k * Math.exp(-0.5 * q);
        return new Vec3(e * 0.3 * Math.sin(q * 7.7), e * Math.sin(q * 5.3 + 1), e * Math.sin(q * 6.1 + 2));
    }

    private static Vec3[] camera(Minecraft mc, Run run, LivingEntity a, float partial) {
        float t = run.t + partial, own = Mth.clamp((t - UP) / (LEN - 1 - UP), 0f, 1f);
        Vec3[] s = shot(run, Math.min(t, UP));
        Vec3 at = run.f.at(s[0].x, s[0].y, s[0].z), look = run.f.at(s[1].x, s[1].y, s[1].z);
        if (own <= 0f) return new Vec3[]{clear(mc, run.f.at(s[2].x, s[2].y, s[2].z), at), look};
        // back to his own view, evenly (as at the end of the first ability)
        Vec3 eye = a.getEyePosition(partial), d = look.subtract(at).normalize();
        float yaw = (float) (Mth.atan2(-d.x, d.z) * Mth.RAD_TO_DEG), pitch = (float) (-Mth.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)) * Mth.RAD_TO_DEG);
        double r = eye.subtract(at).dot(d);
        Vec3 left = at.subtract(eye.subtract(d.scale(r)));
        float[] home = CamLock.home(mc, run.view, partial);
        float y = yaw + Mth.wrapDegrees(home[0] - yaw) * own, p = Mth.lerp(own, pitch, home[1]);
        Vec3 way = Vec3.directionFromRotation(p, y);
        Vec3 pos = clear(mc, eye, eye.subtract(way.scale(Mth.lerp(own, r, home[2]))).add(left.scale(1 - own)));
        return new Vec3[]{pos, pos.add(way.scale(4))};
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onFov(ViewportEvent.ComputeFov event) {
        Run run = filming();
        if (run == null || !event.usedConfiguredFov()) return;
        float t = (float) (run.t + event.getPartialTick());
        double fov = t < TURN ? Mth.lerp(torn(t), 47, 60) : t < LEG ? 43 : t < KICK ? Mth.lerp((t - LEG) / (KICK - LEG), 21, 38) : 50;
        event.setFOV(Mth.lerp(Mth.clamp((t - UP) / (LEN - 1 - UP), 0f, 1f), fov, event.getFOV()));
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onAngles(ViewportEvent.ComputeCameraAngles event) {
        Run run = filming();
        if (run == null) return;
        float t = (float) (run.t + event.getPartialTick());
        // (askew, as in the video)
        if (t < TURN) event.setRoll((float) (11 * torn(t)));
    }

    /** Nobody else is in the picture; and he is not either, when the camera is in his own eyes. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLiving(RenderLivingEvent.Pre<?, ?> event) {
        Run run = filming();
        if (run == null) return;
        Minecraft mc = Minecraft.getInstance();
        LivingEntity e = event.getEntity();
        if (e == mc.player) {
            if (run.t >= TURN && run.t < LEG) event.setCanceled(true); // (the camera is right before him)
            if (run.view.isFirstPerson() && run.t >= UP && mc.gameRenderer.getMainCamera().getPosition().distanceTo(e.getEyePosition(event.getPartialTick())) < 0.8) event.setCanceled(true);
        } else if (e.getId() != run.target && run.t < UP || e.getId() == run.target && run.t >= LEG && run.t < KICK) event.setCanceled(true);
    }

    // ================================================================== the black
    /** For him and for the one who struck him: over everything there is on the screen. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onFrame(TickEvent.RenderTickEvent event) {
        if (event.phase != TickEvent.Phase.END || ALL.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        for (Run c : ALL.values()) {
            if (c.owner != mc.player.getId() && c.target != mc.player.getId()) continue;
            float t = c.t + event.renderTickTime, black = t <= BLACK ? 1f : 1f - (t - BLACK) / (SHOWN - BLACK);
            boolean tear = c.owner == mc.player.getId() && CamLock.filming() && t > ZOOM && t < ZOOM + 3;
            if (black <= 0 && !tear) continue;
            Matrix4f was = RenderSystem.getProjectionMatrix();
            VertexSorting sort = RenderSystem.getVertexSorting();
            RenderSystem.setProjectionMatrix(new Matrix4f(), VertexSorting.ORTHOGRAPHIC_Z);
            PoseStack mv = RenderSystem.getModelViewStack();
            mv.pushPose();
            mv.setIdentity();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.disableDepthTest();
            RenderSystem.depthMask(false);
            RenderSystem.disableCull();
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            BufferBuilder b = Tesselator.getInstance().getBuilder();
            b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            if (black > 0) for (int[] q : new int[][]{{-1, -1}, {1, -1}, {1, 1}, {-1, 1}}) b.vertex(q[0], q[1], 0).color(0f, 0f, 0f, Math.min(1f, black)).endVertex();
            else tear(b, 1 - (t - ZOOM) / 3f, (int) (t * 1.5f));
            BufferUploader.drawWithShader(b.end());
            RenderSystem.depthMask(true);
            RenderSystem.enableDepthTest();
            RenderSystem.enableCull();
            RenderSystem.disableBlend();
            mv.popPose();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(was, sort);
            return;
        }
    }

    /** The two frames of the video where all is a pale smear, drawn towards one point. */
    private static void tear(BufferBuilder b, float k, int seed) {
        java.util.Random r = new java.util.Random(seed * 7919L);
        for (int[] q : new int[][]{{-1, -1}, {1, -1}, {1, 1}, {-1, 1}}) b.vertex(q[0], q[1], 0).color(0.62f, 0.60f, 0.70f, 0.55f * k * k).endVertex();
        for (int i = 0; i < 70; i++) {
            double g = r.nextDouble() * Math.PI * 2, w = 0.01 + 0.05 * r.nextDouble(), in = 0.05 + 0.35 * r.nextDouble(), cx = 0.12, cy = 0.05;
            boolean dark = r.nextInt(3) == 0;
            float a = k * (0.25f + 0.45f * r.nextFloat()), c0 = dark ? 0.20f : 0.92f, c1 = dark ? 0.14f : 0.90f, c2 = dark ? 0.32f : 0.98f;
            b.vertex(cx + Math.cos(g) * in, cy + Math.sin(g) * in, 0).color(c0, c1, c2, 0f).endVertex();
            b.vertex(cx + Math.cos(g - w) * 2.4, cy + Math.sin(g - w) * 2.4, 0).color(c0, c1, c2, a).endVertex();
            b.vertex(cx + Math.cos(g + w) * 2.4, cy + Math.sin(g + w) * 2.4, 0).color(c0, c1, c2, a).endVertex();
            b.vertex(cx + Math.cos(g) * in, cy + Math.sin(g) * in, 0).color(c0, c1, c2, 0f).endVertex();
        }
    }

    // ================================================================== the ticks
    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || mc.isPaused()) return;
        if (mc.level == null) {
            ALL.clear();
            WAITING.clear();
            return;
        }
        WAITING.replaceAll((k, t) -> t + 1);
        WAITING.values().removeIf(t -> t > NullCounterSystem.LOCK + 4);
        Iterator<Run> it = ALL.values().iterator();
        while (it.hasNext()) {
            Run run = it.next();
            int t = ++run.t;
            if (!(mc.level.getEntity(run.owner) instanceof LivingEntity a) || !a.isAlive() || t > LEN + 4) {
                it.remove();
                over(mc, run);
                continue;
            }
            LivingEntity v = mc.level.getEntity(run.target) instanceof LivingEntity le ? le : null;
            place(mc, run, a, v, t);
            play(mc.level, run, a, v, t);
        }
    }

    private static void set(LivingEntity e, Vec3 p, boolean cut) {
        e.setPos(p.x, p.y, p.z);
        if (!cut) return;
        e.xo = e.xOld = p.x;
        e.yo = e.yOld = p.y;
        e.zo = e.zOld = p.z;
    }

    private static void place(Minecraft mc, Run c, LivingEntity a, LivingEntity v, int t) {
        boolean cut = t <= 1 || t == LEG || t == KICK; // (a new shot)
        if (a == mc.player) {
            if (t <= DOWN) {
                set(a, c.f.his(t), cut);
                a.setDeltaMovement(Vec3.ZERO);
                a.setOnGround(t >= DOWN);
                a.fallDistance = 0;
            } else a.setDeltaMovement(0, Math.min(0, a.getDeltaMovement().y), 0);
            if (t > 0 && mc.getCameraEntity() != a) mc.player.connection.send(new net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.PosRot(
                    a.getX(), a.getY(), a.getZ(), a.getYRot(), a.getXRot(), a.onGround()));
        } else if (t <= DOWN + 6) set(a, c.f.his(t), cut);
        if (v == null || v == mc.player || t > LAND + 6 || !v.isAlive() && t < LAND) return; // (a few ticks more: what the server last said of it is behind)
        v.hurtTime = 0;
        set(v, c.f.its(t), cut);
        float yaw = Mth.wrapDegrees(c.f.yaw());
        v.setYRot(yaw);
        v.setYBodyRot(yaw);
        v.setYHeadRot(yaw);
        v.yRotO = v.yBodyRotO = v.yHeadRotO = yaw;
    }

    // ================================================================== what is seen
    private static void play(ClientLevel level, Run c, LivingEntity a, LivingEntity v, int t) {
        RandomSource r = level.random;
        NullCounterSystem.Frame f = c.f;
        double d = BEHIND + f.wide();
        if (t == BLACK) NullFx.sound(level, f.at(0, 1.6, d), SoundEvents.WARDEN_HEARTBEAT, 1.2f, 0.7f);
        if (t == ZOOM) {
            NullFx.sound(level, f.at(0, 1.6, d), SoundEvents.PLAYER_ATTACK_SWEEP, 1.0f, 0.5f);
            NullFx.sound(level, f.at(0, 1.6, d), SoundEvents.WARDEN_SONIC_CHARGE, 0.6f, 0.8f);
        }
        if (t >= ZOOM && t < TURN) eyes(c, t, r);
        if (t == TURN + 2 || t == TURN + 13) NullFx.sound(level, f.at(0, 1.6, d), SoundEvents.WARDEN_HEARTBEAT, 1.1f, 0.65f);
        if (t >= LEG && t < KICK) leg(level, c, a, t, r);
        if (t >= KICK) kick(level, c, a, v, t, r);
    }

    /** His right eye, from the pose he is drawn in (null_s4_hit, 18..44). */
    private static Vec3 eye(Run c, float t) {
        double u = Mth.clamp((t - 18) / 24.0, 0, 1);
        return new Vec3(0.28 + 0.04 * u, OVER - c.f.low() + 1.49 - 0.03 * u, 0.50 + 0.02 * u);
    }

    /** What comes loose from the trail of his eye. */
    private static void eyes(Run c, int t, RandomSource r) {
        Vec3 e = eye(c, t);
        double x = 0.15 + 0.55 * r.nextDouble();
        Vec3 p = c.f.at(e.x + x, e.y + rise(x, t), e.z - 0.10 * x);
        if (t % 2 == 0) NullFlame.lick(p, c.dir(0.030, 0.012, 0), 0.10f + 0.07f * r.nextFloat(), r.nextFloat(), 6 + r.nextInt(4));
        NullFx.Piece s = NullFx.add(p.add(NullFx.sph(r, 0.05)), NullFx.BIT, 0.022f, 0.010f, 0, 9, 0.9f, BLUE);
        s.vel = c.dir(0.03, 0.012 + 0.012 * r.nextGaussian(), 0);
        if (t == ZOOM) NullFx.sound(Minecraft.getInstance().level, c.f.at(e.x, e.y, e.z), SoundEvents.FIRECHARGE_USE, 0.5f, 1.6f);
    }

    /** The trail of fire: how high it is, x away from the eye. */
    private static double rise(double x, float t) {
        return 0.16 * x + 0.13 * Math.min(1, x * 2.2) * Math.sin(x * 7.0 - t * 0.42);
    }

    static boolean lit() {
        for (Run c : ALL.values()) if (c.t >= ZOOM - 1 && c.t < TURN) return true;
        return false;
    }

    /** Every frame: a ball of light blue over his right eye, and the fire that streams from it to the left of the picture. */
    static void fire(Vec3 cam, float partial) {
        for (Run c : ALL.values()) {
            float t = c.t + partial, on = Mth.clamp((t - ZOOM + 1) / 3f, 0f, 1f);
            if (on <= 0 || t >= TURN) continue;
            Vec3 e = eye(c, t), at = c.f.at(e.x, e.y, e.z);
            int n = 9;
            for (int i = n; i >= 1; i--) {
                double k = i / (double) n, x = 0.92 * Math.pow(k, 1.1) * on, dx = 0.02;
                Vec3 p = c.f.at(e.x + x, e.y + rise(x, t), e.z - 0.10 * x), way = c.dir(dx, rise(x + dx, t) - rise(x, t), -0.10 * dx).normalize();
                Vec3 q = p.subtract(cam), side = q.cross(way);
                if (side.lengthSqr() < 1e-6) continue;
                NullFlame.hand(q, side.normalize(), way, (float) (0.31 - 0.17 * k), (float) ((i * 0.37) % 1.0), (float) (on * (1 - 0.35 * k)));
            }
            Vec3 q = at.subtract(cam), to = q.normalize(), ax = Math.abs(to.y) < 0.98 ? to.cross(WORLD_UP).normalize() : new Vec3(1, 0, 0);
            NullFlame.ball(q.subtract(to.scale(0.05)), ax, ax.cross(to).normalize(), 0.40f * on * (1 + 0.05f * Mth.sin(t * 1.1f)), 0.3f);
        }
    }

    /** The air his leg drives before it and leaves behind. */
    private static void leg(ClientLevel level, Run c, LivingEntity a, int t, RandomSource r) {
        Vec3 p0 = foot(c, t + 1), foot = c.f.at(p0.x, p0.y, p0.z), knee = foot.add(c.dir(-0.03, 0.09, -0.39)), way = c.dir(0.06, -0.20, 0.97).normalize();
        float k = Mth.clamp((t - LEG) / 40f, 0.25f, 1f);
        // strokes left behind along it
        for (int i = 0; i < 3; i++) {
            Vec3 p = lerp(r.nextDouble(), knee, foot).add(NullFx.sph(r, 0.24)).subtract(way.scale(0.16));
            NullFx.Piece s = NullFx.dart(p, way, NullFx.STREAK, 0.16f, 0.36f + 0.30f * k, 0.05f, 0, 5, 0.75f * k);
            s.vel = way.scale(-0.025 * k);
            if (r.nextInt(3) == 0) s.col = SKY;
        }
        // wind round the shin
        if (t % 2 == 0) {
            Vec3 along = foot.subtract(knee).normalize(), x = along.cross(c.dir(1, 0, 0)).normalize(), y = along.cross(x).normalize(), m = lerp(0.2 + 0.7 * r.nextDouble(), knee, foot);
            NullFx.sweep(m, x, y, along, 0.17f, 0.24f, r.nextFloat() * 6.28f, 3.4f, 0.05f, 0, 2.2f, 5, 0.7f * k);
        }
        if (t % 6 == 0) NullFx.ring(foot, way, 0.12f, 0.60f, 0, 7, 0.45f * k, WHITE);
        if (t % 5 == 0) {
            NullFx.Piece s = NullFx.add(foot.add(NullFx.sph(r, 0.4)), NullFx.BIT, 0.03f, 0.015f, 0, 9, 0.9f, SKY);
            s.vel = way.scale(-0.02).add(0, 0.01, 0);
        }
        if (t == LEG) NullFx.sound(level, foot, SoundEvents.ELYTRA_FLYING, 0.35f, 0.6f);
        if ((t - LEG) % 9 == 0) NullFx.sound(level, foot, SoundEvents.GENERIC_EXPLODE, 0.10f + 0.12f * k, 0.5f);
        if (t == KICK - 8) NullFx.sound(level, foot, SoundEvents.WARDEN_SONIC_CHARGE, 0.8f, 1.4f);
    }

    private static void kick(ClientLevel level, Run c, LivingEntity a, LivingEntity v, int t, RandomSource r) {
        NullCounterSystem.Frame f = c.f;
        Vec3 hip = c.f.his(Math.min(t, DROP)).add(0, 0.75, 0);
        Vec3 right = c.dir(1, 0, 0), ahead = c.dir(0, 0, 1);
        if (t == HIT - 1) {
            // the leg thrust out
            for (int i = 0; i < 6; i++) NullFx.dart(hip.add(NullFx.sph(r, 0.25)).add(ahead.scale(0.3)), ahead, NullFx.STREAK, 0.5f, 1.3f, 0.06f, 0, 5, 0.8f);
            NullFx.sound(level, hip, SoundEvents.PLAYER_ATTACK_SWEEP, 1.2f, 0.5f);
        }
        if (t == HIT) {
            Vec3 p = c.f.at(0, 1.6, BEHIND + c.f.wide() - 0.3); // its head
            // the violet and blue glare beyond it, the star, the burst
            NullFx.add(p.add(c.dir(-0.6, 0.35, 0.9)), NullFx.GLOW, 2.6f, 5.0f, 0, 9, 0.95f, VIOLET).light = true;
            NullFx.add(p.add(c.dir(-0.9, 0.6, 1.9)), NullFx.GLOW, 1.8f, 3.6f, 0, 9, 1f, DEEP).light = true;
            NullFx.add(p.add(c.dir(-0.5, 0.3, 1.2)), NullFx.GLOW, 3.4f, 5.6f, 0, 8, 0.8f, DEEP).light = true;
            NullFx.add(p.add(c.dir(-0.7, 0.5, 1.4)), NullFx.GLOW, 1.4f, 3.0f, 0, 6, 0.8f, SKY).light = true;
            NullFx.add(p, NullFx.STAR, 1.6f, 2.8f, 0, 4.5f, 1f, WHITE);
            NullFx.punch(level, a, p, ahead, 1.6f);
            NullFx.ring(p, ahead, 0.6f, 4.6f, 0, 9, 0.8f, WHITE);
            Distortion.add(p, right, 0.8f, 5f, NullFx.real(), 10, 0.9f);
            for (int i = 0; i < 16; i++) {
                double g = (i + r.nextDouble() * 0.7) * Math.PI / 8;
                Vec3 o = c.dir(r.nextGaussian() * 0.2, Math.sin(g), Math.cos(g) + 0.4).normalize();
                NullFx.dart(p.add(o.scale(0.6)), o, NullFx.SHARD, 0.6f, 1.3f + 0.7f * r.nextFloat(), 0.36f, 0.2f, 5 + r.nextInt(3), 0.95f).vel = o.scale(0.22);
            }
            // sparks of light blue left where his eyes were
            for (int i = 0; i < 16; i++) {
                NullFx.Piece s = NullFx.add(hip.add(c.dir(0.2, 1.0, -0.6)).add(NullFx.sph(r, 0.8)), NullFx.GLOW, 0.13f, 0.04f, 0, 8 + r.nextInt(8), 1f, SKY);
                s.vel = c.dir(0, 0.01, -0.10 - 0.08 * r.nextDouble());
                s.light = true;
            }
            NullFx.sound(level, p, SoundEvents.GENERIC_EXPLODE, 0.9f, 1.1f);
            NullFx.sound(level, p, SoundEvents.PLAYER_ATTACK_CRIT, 1.0f, 0.5f);
            NullFx.sound(level, p, SoundEvents.ANVIL_LAND, 0.25f, 0.6f);
        }
        if (t == LAG) {
            // it is gone, straight on: the air torn open along its way
            Vec3 p = c.f.at(0, 1.45, BEHIND + c.f.wide());
            NullFx.ring(p, ahead, 0.5f, 3.6f, 0, 8, 0.9f, WHITE);
            NullFx.ring(p.add(ahead.scale(0.9)), ahead, 0.4f, 2.6f, 1.2f, 8, 0.8f, SKY);
            NullFx.ring(p.add(ahead.scale(1.8)), ahead, 0.3f, 1.8f, 2.4f, 8, 0.7f, WHITE);
            Distortion.add(p, ahead, 0.6f, 4.0f, NullFx.real(), 8, 0.9f);
            for (int i = 0; i < 14; i++) NullFx.dart(p.add(NullFx.sph(r, 0.7)).add(ahead.scale(1.2 * r.nextDouble())), ahead, NullFx.STREAK, 0.8f, 3.0f + 1.5f * r.nextFloat(), 0.08f, 0, 6 + r.nextInt(3), 0.9f).vel = ahead.scale(0.35);
            EffectsManager.shakeOnly(hip, 1.1f, 8);
            NullFx.sound(level, p, SoundEvents.GENERIC_EXPLODE, 0.9f, 1.3f);
            NullFx.sound(level, p, SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1.0f, 0.6f);
            NullFx.sound(level, p, SoundEvents.TRIDENT_RIPTIDE_2, 0.6f, 1.1f);
        }
        if (v != null && t > LAG && t < LAND) {
            Vec3 way = v.position().subtract(v.xo, v.yo, v.zo).add(0, 1e-4, 0).normalize();
            for (int i = 0; i < 4; i++) NullFx.dart(v.position().add(0, 0.7, 0).add(NullFx.sph(r, 0.8)).subtract(way.scale(0.5)), way, NullFx.STREAK, 0.8f, 2.4f, 0.06f, 0, 6, 0.8f).vel = way.scale(0.12);
            // the dust it drags off the ground
            for (int i = 0; i < 2; i++) NullFx.puff(r, v.position().add(NullFx.sph(r, 0.3)).add(0, 0.1, 0), way.scale(0.04).add(0, 0.02, 0), 0.8f, 12, 0.45f);
        }
        if (t == LAND && v != null) {
            NullFx.crash(level, v);
            NullFx.sound(level, v.position(), SoundEvents.GENERIC_EXPLODE, 0.7f, 0.8f);
        }
        if (t == DROP) {
            NullFx.ring(hip, WORLD_UP, 0.4f, 2.2f, 0, 7, 0.7f, WHITE);
            NullFx.sound(level, hip, SoundEvents.PLAYER_ATTACK_SWEEP, 1.0f, 1.5f);
        }
        if (t == DOWN) {
            Vec3 o = f.his(DOWN), top = f.his(DROP);
            double tall = Math.max(0.5, top.y - o.y);
            for (int i = 0; i < 16; i++) {
                Vec3 p = o.add(c.dir(r.nextGaussian() * 0.28, 0.3 + r.nextDouble() * (tall + 0.8), r.nextGaussian() * 0.28));
                NullFx.dart(p, new Vec3(0, -1, 0), NullFx.STREAK, 1.6f, 0.9f, 0.06f, 0, 5 + r.nextInt(3), 0.85f);
            }
            NullFx.ring(o.add(0, 0.07, 0), WORLD_UP, 0.6f, 4.4f, 0, 9, 0.9f, WHITE);
            NullFx.ring(o.add(0, 0.11, 0), WORLD_UP, 0.4f, 2.6f, 1.2f, 9, 0.6f, PALE);
            for (int i = 0; i < 16; i++) {
                double g = (i + r.nextDouble()) * Math.PI / 8;
                Vec3 w = new Vec3(Math.cos(g), 0, Math.sin(g));
                NullFx.puff(r, o.add(w.scale(0.5)).add(0, 0.1, 0), w.scale(0.11 + 0.05 * r.nextDouble()).add(0, 0.015, 0), 0.8f, 11 + r.nextInt(6), 0.5f);
            }
            NullFx.stones(level, o, 16, 0.2); // (no broken ground: it would hide his knees)
            EffectsManager.shakeOnly(o, 0.7f, 7);
            NullFx.sound(level, o, dev.bgblades.registry.ModSounds.LAND_HEAVY.get(), 1.0f, 1.0f);
        }
    }

    /** No HUD in the film; back as the camera leaves. */
    @SubscribeEvent
    public static void onGui(RenderGuiEvent.Pre event) {
        Run run = filming();
        if (run != null && run.t + event.getPartialTick() < UP + 8) event.setCanceled(true);
    }
}
