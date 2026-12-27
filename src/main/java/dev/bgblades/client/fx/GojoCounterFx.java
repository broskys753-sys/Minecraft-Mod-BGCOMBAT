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
import dev.bgblades.combat.GojoCounterSystem;
import dev.bgblades.config.CombatConfig;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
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

import static dev.bgblades.combat.GojoCounterSystem.BEHIND;
import static dev.bgblades.combat.GojoCounterSystem.BLACK;
import static dev.bgblades.combat.GojoCounterSystem.DOWN;
import static dev.bgblades.combat.GojoCounterSystem.DROP;
import static dev.bgblades.combat.GojoCounterSystem.FLING;
import static dev.bgblades.combat.GojoCounterSystem.HIT;
import static dev.bgblades.combat.GojoCounterSystem.KICK;
import static dev.bgblades.combat.GojoCounterSystem.LAND;
import static dev.bgblades.combat.GojoCounterSystem.LEN;
import static dev.bgblades.combat.GojoCounterSystem.SHOWN;
import static dev.bgblades.combat.GojoCounterSystem.SWEEP;
import static dev.bgblades.combat.GojoCounterSystem.TURN;
import static dev.bgblades.combat.GojoCounterSystem.UP;
import static dev.bgblades.combat.GojoCounterSystem.ZOOM;

/**
 * 0.92, done again in 0.94: Gojo's counter on the client (GojoCounterSystem). The film is on both screens, his and that of the one who struck
 * (0.96): black; out of the black the eyes of that one, very close, then the camera
 * torn back and there he is, over its shoulder, fire running off his right eye ("Counter-Video1.mp4"); its head from behind, turning;
 * the kick from his right side, the trail of his eye breaking up, the great white
 * strokes of the leg ("Counter-Video2.mp4"); the camera goes down with him and back to the view it was taken from. Positions are in
 * the Frame's own terms: x = his right as he hangs behind it, y = over the ground, z = towards it. The shots were found outside the
 * game, beside the frames of the videos.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, value = Dist.CLIENT)
public final class GojoCounterFx {
    private static final float[] WHITE = GojoFx.WHITE, SKY = GojoFx.SKY, PALE = GojoFx.PALE;
    private static final Vec3 WORLD_UP = new Vec3(0, 1, 0);

    private static final class Run {
        final int owner, target;
        final GojoCounterSystem.Frame f;
        final CameraType view;
        int t;

        Run(int owner, int target, GojoCounterSystem.Frame f, CameraType view) {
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

    private GojoCounterFx() {}

    // ================================================================== who, where
    static boolean busy(int id) {
        return of(id) != null;
    }

    public static boolean playing(LivingEntity e) {
        return busy(e.getId()) || WAITING.containsKey(e.getId());
    }

    /** The film he is in, as the one who does it or (0.96) as the one it is done to. */
    private static Run of(int id) {
        Run run = ALL.get(id);
        if (run == null) for (Run c : ALL.values()) if (c.target == id) return c;
        return run;
    }

    /** The film on this screen: the two of them see the same. */
    private static Run filming() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null && CamLock.filming() ? of(mc.player.getId()) : null;
    }

    static void stance(ClientLevel level, int owner) {
        WAITING.put(owner, 0);
        if (!(level.getEntity(owner) instanceof LivingEntity a)) return;
        Vec3 fwd = AkazaFx.fwd(a), right = new Vec3(-fwd.z, 0, fwd.x);
        GojoFx.sound(level, a.position(), SoundEvents.PLAYER_ATTACK_SWEEP, 0.6f, 0.7f);
        GojoFx.sound(level, a.position(), SoundEvents.AMETHYST_BLOCK_RESONATE, 0.8f, 1.5f);
        // the foot slid back
        for (int i = 0; i < 9; i++) GojoFx.puff(level.random, a.position().add(right.scale(0.15)).subtract(fwd.scale(0.1 + 0.04 * i)).add(0, 0.07, 0), fwd.scale(-0.05).add(0, 0.008, 0), 0.4f, 9, 0.45f);
        GojoFx.stones(level, a.position().add(right.scale(0.15)).subtract(fwd.scale(0.4)), 5, 0.08);
    }

    static void start(ClientLevel level, int owner, int target, GojoCounterSystem.Frame f) {
        WAITING.remove(owner);
        if (!(level.getEntity(owner) instanceof LivingEntity a)) return;
        Minecraft mc = Minecraft.getInstance();
        Run run = new Run(owner, target, f, CamLock.typeBefore(mc));
        FACES.remove(owner);
        ALL.put(owner, run);
        place(mc, run, a, level.getEntity(target) instanceof LivingEntity v ? v : null, 0);
        if (mc.player != null && (mc.player.getId() == owner || mc.player.getId() == target) && CombatConfig.get().cinematicCamera) CamLock.film(mc, partial -> camera(mc, run, mc.player, partial), LEN + 2);
        if (mc.player != null && (mc.player.getId() == owner || mc.player.getId() == target)) {
            GojoFx.sound(level, mc.player.position(), SoundEvents.WARDEN_HEARTBEAT, 1.2f, 0.6f);
            GojoFx.sound(level, mc.player.position(), SoundEvents.BEACON_DEACTIVATE, 0.9f, 0.5f);
        }
    }

    static void end(int owner) {
        WAITING.remove(owner);
        Run run = ALL.remove(owner);
        if (run != null) over(Minecraft.getInstance(), run);
    }

    private static void over(Minecraft mc, Run run) {
        if (mc.player != null && (mc.player.getId() == run.owner || mc.player.getId() == run.target)) CamLock.stop(mc);
    }

    static void unred(ClientLevel level) {
        for (Run c : ALL.values()) if (level.getEntity(c.target) instanceof LivingEntity v && v.isAlive()) v.hurtTime = 0;
    }

    // ================================================================== the camera
    private static float mix(float from, float to, float t) {
        float u = Mth.clamp((t - from) / (to - from), 0f, 1f);
        return u * u * (3 - 2 * u);
    }

    static Vec3 clear(Minecraft mc, Vec3 from, Vec3 at) {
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

    /** How much higher or lower its eyes are than those the shots were made for. */
    private static double tall(Run c) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !(mc.level.getEntity(c.target) instanceof LivingEntity v)) return 0;
        // (a player who was sneaking stands up for it)
        return Mth.clamp((v instanceof net.minecraft.world.entity.player.Player ? 1.62 : v.getEyeHeight()) - 1.66, -1.0, 1.5);
    }

    /** Where the camera stands, what it looks at, a point it must be seen from: in the frame's terms. */
    /** How far behind its head the camera is while it turns round (0.181, the user's wish: a little nearer; before 1.38). */
    private static final double NEAR = 1.14;

    private static Vec3[] shot(Run c, float t) {
        double d = BEHIND + c.f.wide(), e = tall(c);
        if (t < TURN) {
            // its eyes; torn back; from before it he is there, over its shoulder; a slow drift
            double u = torn(t), v = mix(ZOOM + 3, TURN, t), w = mix(SHOWN - 4, ZOOM, t);
            Vec3 at = lerp(u, new Vec3(0.03, 1.70 + e, d + 0.60 - 0.03 * w), new Vec3(0.80 + 0.03 * v, 2.05 + e, d + 1.00 + 0.04 * v));
            Vec3 look = lerp(u, new Vec3(0, 1.70 + e, d), new Vec3(0.38, 1.81 + 0.02 * v + e * 0.8 - c.f.low() * 0.3, d - 0.10));
            return new Vec3[]{at, look, new Vec3(0, 1.6 + e, d + 0.3)};
        }
        if (t < KICK) {
            // from right behind it: its head, whole, in the middle, and no more than its shoulders
            double u = mix(TURN, KICK, t);
            return new Vec3[]{new Vec3(0, 1.84 + e, d - NEAR + 0.06 * u), new Vec3(0, 1.72 + e, d), new Vec3(0, 1.9 + e, d - 0.4)};
        }
        // from his right side, the one he kicks to the right of the picture; as it is let go of, a little higher and round after
        // it; down with him (he is drawn a tick behind)
        double p = mix(HIT + 2, FLING, t), low = c.f.his(DROP).y - c.f.his(Mth.clamp(t - 1.1f, DROP, DOWN)).y;
        Vec3 at = new Vec3(3.5 + 0.2 * p, 2.0 + 0.8 * p - 0.8 * low, 0.95 - 0.2 * p + c.f.wide() * 0.5), look = lerp(p, new Vec3(0, 1.2, 0.95 + c.f.wide() * 0.5), new Vec3(-1, 1.05, -0.22)).add(0, -0.8 * low, 0);
        Vec3 by = Vec3.ZERO;
        if (t >= HIT) by = jolt(t - HIT, 0.07);
        if (t >= FLING) by = by.add(jolt(t - FLING, 0.12));
        if (t >= LAND) by = by.add(jolt(t - LAND, 0.09));
        if (t >= DOWN) by = by.add(jolt(t - DOWN, 0.09));
        return new Vec3[]{at.add(by), look.add(by), new Vec3(0, c.f.his(t).y - c.f.y() + 1.3, 0.4)};
    }

    private static Vec3 jolt(float q, double k) {
        double e = k * Math.exp(-0.5 * q);
        return new Vec3(e * 0.3 * Math.sin(q * 7.7), e * Math.sin(q * 5.3 + 1), e * Math.sin(q * 6.1 + 2));
    }

    /** me = whose screen it is: each goes back to his own view. */
    private static Vec3[] camera(Minecraft mc, Run run, LivingEntity me, float partial) {
        float t = run.t + partial, own = Mth.clamp((t - UP) / (LEN - 1 - UP), 0f, 1f);
        Vec3[] s = shot(run, Math.min(t, UP));
        Vec3 at = run.f.at(s[0].x, s[0].y, s[0].z), look = run.f.at(s[1].x, s[1].y, s[1].z);
        if (own <= 0f) return new Vec3[]{clear(mc, run.f.at(s[2].x, s[2].y, s[2].z), at), look};
        // back to his own view, evenly (as at the end of the first ability)
        Vec3 eye = me.getEyePosition(partial), d = look.subtract(at).normalize();
        float yaw = (float) (Mth.atan2(-d.x, d.z) * Mth.RAD_TO_DEG), pitch = (float) (-Mth.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)) * Mth.RAD_TO_DEG);
        double r = eye.subtract(at).dot(d);
        Vec3 left = at.subtract(eye.subtract(d.scale(r)));
        float[] home = CamLock.home(mc, run.view, partial);
        float y = yaw + Mth.wrapDegrees(home[0] - yaw) * own, p = Mth.lerp(own, pitch, home[1]);
        Vec3 way = Vec3.directionFromRotation(p, y);
        Vec3 pos = clear(mc, eye, eye.subtract(way.scale(Mth.lerp(own, r, home[2]))).add(left.scale(1 - own))
                // (the other one lies beyond Gojo: over his head, not through him)
                .add(0, me.getId() == run.target ? 1.7 * Math.sin(Math.PI * own) : 0, 0));
        return new Vec3[]{pos, pos.add(way.scale(4))};
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onFov(ViewportEvent.ComputeFov event) {
        Run run = filming();
        if (run == null || !event.usedConfiguredFov()) return;
        float t = (float) (run.t + event.getPartialTick());
        double fov = t < TURN ? Mth.lerp(torn(t), 47, 55) : t < KICK ? 45 : 50;
        event.setFOV(Mth.lerp(Mth.clamp((t - UP) / (LEN - 1 - UP), 0f, 1f), fov, event.getFOV()));
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onAngles(ViewportEvent.ComputeCameraAngles event) {
        Run run = filming();
        if (run == null) return;
        float t = (float) (run.t + event.getPartialTick());
        // (askew, as in the video)
        if (t < TURN) event.setRoll((float) (12 * torn(t)));
    }

    /** Nobody else is in the picture; and he is not either, when the camera is in his own eyes. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLiving(RenderLivingEvent.Pre<?, ?> event) {
        Run run = filming();
        if (run == null) return;
        Minecraft mc = Minecraft.getInstance();
        LivingEntity e = event.getEntity();
        if (e.getId() == run.owner && run.t >= TURN && run.t < KICK) event.setCanceled(true); // (its head and nothing else)
        if (e == mc.player) {
            if (run.view.isFirstPerson() && run.t >= UP && mc.gameRenderer.getMainCamera().getPosition().distanceTo(e.getEyePosition(event.getPartialTick())) < 0.8) event.setCanceled(true);
        } else if (e.getId() != run.owner && e.getId() != run.target && run.t < UP) event.setCanceled(true);
    }

    /** No names over them in the film. */
    @SubscribeEvent
    public static void onNameTag(net.minecraftforge.client.event.RenderNameTagEvent event) {
        Run run = filming();
        if (run != null && run.t < UP) event.setResult(net.minecraftforge.eventbus.api.Event.Result.DENY);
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
            boolean tear = CamLock.filming() && t > ZOOM && t < ZOOM + 3;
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
            FACES.clear();
            return;
        }
        WAITING.replaceAll((k, t) -> t + 1);
        WAITING.values().removeIf(t -> t > GojoCounterSystem.LOCK + 4);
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
        boolean cut = t <= 1 || t == KICK; // (a new shot)
        if (a == mc.player) {
            if (t <= DOWN) {
                set(a, c.f.his(t), cut);
                a.setDeltaMovement(Vec3.ZERO);
                a.setOnGround(t >= DOWN);
                a.fallDistance = 0;
            } else a.setDeltaMovement(0, Math.min(0, a.getDeltaMovement().y), 0);
            if (t > 0) tell(mc);
        } else if (t <= DOWN + 6) {
            set(a, c.f.his(t), cut);
            if (t <= DOWN) face(a, c.f.hisYaw(), 0);
        }
        if (v != null && v == mc.player && v.isAlive()) {
            // 0.96: he sees the film too: his own client moves him along it (the server only if he is not where he should be)
            if (t <= LAND) {
                float by = c.f.itsYaw(t) - c.f.itsYaw(t - 1);
                AkazaFx.turnLocked(c.f.itsYaw(t), by);
                Vec3 to = c.f.its(t);
                if (t >= LAND - 1 || mc.level.noCollision(v, v.getBoundingBox().move(to.subtract(v.position())).deflate(1e-3))) set(v, to, t <= 1);
                v.setDeltaMovement(Vec3.ZERO);
                v.setOnGround(t < HIT || t >= LAND);
                v.fallDistance = 0;
            }
            if (t > 0) tell(mc);
        }
        if (v == null || v == mc.player || t > LAND + 6 || !v.isAlive() && t < LAND) return; // (a few ticks more: what the server last said of it is behind)
        v.hurtTime = 0;
        set(v, c.f.its(t), cut);
        face(v, c.f.itsYaw(t), c.f.itsYaw(t) - c.f.itsYaw(t - 1));
    }

    /** Turned to yaw, 'by' of it in this tick. */
    private static void face(LivingEntity e, float yaw, float by) {
        yaw = Mth.wrapDegrees(yaw);
        e.setYRot(yaw);
        e.setYBodyRot(yaw);
        e.setYHeadRot(yaw);
        e.yRotO = e.yBodyRotO = e.yHeadRotO = yaw - by;
    }

    /** While the camera is not the player the game does not send where he is. */
    private static void tell(Minecraft mc) {
        var p = mc.player;
        if (mc.getCameraEntity() != p) p.connection.send(new net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.PosRot(p.getX(), p.getY(), p.getZ(), p.getYRot(), p.getXRot(), p.onGround()));
    }

    // ================================================================== what is seen
    private static void play(ClientLevel level, Run c, LivingEntity a, LivingEntity v, int t) {
        RandomSource r = level.random;
        GojoCounterSystem.Frame f = c.f;
        double d = BEHIND + f.wide();
        if (t == BLACK) GojoFx.sound(level, f.at(0, 1.6, d), SoundEvents.WARDEN_HEARTBEAT, 1.2f, 0.7f);
        if (t == ZOOM) {
            GojoFx.sound(level, f.at(0, 1.6, d), SoundEvents.PLAYER_ATTACK_SWEEP, 1.0f, 0.5f);
            GojoFx.sound(level, f.at(0, 1.6, d), SoundEvents.WARDEN_SONIC_CHARGE, 0.6f, 0.8f);
        }
        if (t >= ZOOM && t < TURN) eyes(c, t, r);
        if (t == TURN + 2 || t == TURN + 13) GojoFx.sound(level, f.at(0, 1.6, d), SoundEvents.WARDEN_HEARTBEAT, 1.1f, 0.65f);
        if (t >= KICK) kick(level, c, a, v, t, r);
    }

    /** His right eye from where he stands, from the pose he is drawn in (gojo_s4_hit): ZOOM...TURN, then KICK, + 1... */
    private static final double[][] EYE = {{0.14, 1.72, 0.30}, {0.14, 1.72, 0.28}, {0.14, 1.72, 0.28}, {0.14, 1.72, 0.28}, {0.14, 1.72, 0.28}, {0.14, 1.72, 0.27}, {0.15, 1.73, 0.25}, {0.15, 1.73, 0.22}};

    private static Vec3 eye(Run c, float t) {
        double[] e = {-0.135, 1.63, 0.36};
        if (t >= KICK) e = EYE[Mth.clamp(Math.round(t) - KICK, 0, EYE.length - 1)];
        return c.f.his(t).add(c.dir(e[0], e[1], e[2]));
    }

    /** 0.96: his right eye as he was drawn last: on the skin, straight out of his face, to his right. */
    static final Map<Integer, Vec3[]> FACES = new HashMap<>();

    /** Does his face have to be known now (BladeRenderer)? */
    public static boolean wantsFace(int id) {
        Run c = ALL.get(id);
        return c != null && c.t < KICK || GojoHonoredFx.wantsFace(id) || GojoVoidFx.wantsFace(id);
    }

    public static void face(int id, Vec3 eye, Vec3 out, Vec3 right) {
        FACES.put(id, new Vec3[]{eye, out, right});
    }

    private static Vec3[] face(Run c, float t) {
        Vec3[] f = FACES.get(c.owner);
        // (from the pose, if he has not been drawn)
        return f != null ? f : new Vec3[]{c.f.his(t).add(c.dir(-0.150, 1.567, 0.338)), c.dir(0.09, -0.12, 0.99).normalize(), c.dir(0.95, 0.31, -0.05).normalize()};
    }

    /** As he hangs there the fire clings to him: over the skin to his temple, round it a little, and off beside his head, waving. */
    static Vec3 cling(Vec3[] f, double x, float t) {
        double edge = 0.12, on = Math.max(0, x - edge);
        Vec3 up = f[2].cross(f[1]);
        return f[0].add(f[2].scale(Math.min(x, edge) + 0.86 * on)).add(f[1].scale(0.035 - 0.20 * (1 - Math.exp(-5 * on))))
                .add(up.scale(0.05 * x + 0.075 * Math.min(1, on * 3) * Math.sin(x * 8 - t * 0.40)));
    }

    /** How its fire streams as he kicks: straight back from him. */
    private static Vec3 stream(Run c, double x, float t) {
        return c.dir(0.02, 0.55 * wave(x * 1.1, t), -x);
    }

    /** How high the stream is, x away from the eye. */
    private static double wave(double x, float t) {
        return 0.10 * x + 0.17 * Math.min(1, x * 2.6) * Math.sin(x * 6.4 - t * 0.40);
    }

    /** What comes loose from the trail of his eye. */
    private static void eyes(Run c, int t, RandomSource r) {
        Vec3[] f = face(c, t);
        Vec3 e = f[0];
        double x = 0.15 + 0.55 * r.nextDouble();
        Vec3 p = cling(f, x, t);
        if (t % 2 == 0) GojoFlame.lick(p, c.dir(0.022, 0.012, 0), 0.10f + 0.06f * r.nextFloat(), r.nextFloat(), 5 + r.nextInt(3));
        GojoFx.Piece s = GojoFx.add(p.add(GojoFx.sph(r, 0.04)), GojoFx.GLOW, 0.05f, 0.02f, 0, 8, 1f, SKY);
        s.vel = c.dir(0.03, 0.012 + 0.012 * r.nextGaussian(), 0);
        s.light = true;
        if (t == ZOOM) GojoFx.sound(Minecraft.getInstance().level, e, SoundEvents.FIRECHARGE_USE, 0.5f, 1.6f);
    }

    /** The trail of his eye as he kicks: it streams till here, then it is torn off (frame 6 of the video). */
    private static final int TORN = KICK + 4;

    static boolean lit() {
        for (Run c : ALL.values()) if (c.t >= ZOOM - 1 && c.t < TURN || c.t >= KICK && c.t < TORN) return true;
        return false;
    }

    /** Every frame: a ball of light blue over his right eye, and the fire that streams from it. */
    static void fire(Vec3 cam, float partial) {
        for (Run c : ALL.values()) {
            float t = c.t + partial, on = t < TURN ? Mth.clamp((t - ZOOM + 1) / 3f, 0f, 1f) : 1f;
            if (on <= 0 || t >= TURN && t < KICK || t >= TORN) continue;
            if (t < TURN) {
                near(face(c, t), cam, t, on);
                continue;
            }
            Vec3 e = eye(c, t);
            int n = 13;
            double len = 1.45 * on;
            for (int i = n; i >= 1; i--) {
                double k = i / (double) n, x = len * k, dx = 0.02;
                Vec3 p = e.add(stream(c, x, t)), way = stream(c, x + dx, t).subtract(stream(c, x, t)).normalize(), q = p.subtract(cam), side = q.cross(way);
                if (side.lengthSqr() < 1e-6) continue;
                // (its end is a bright knot, as in the video)
                float size = (float) (i == n ? 0.30 : 0.34 - 0.13 * k);
                GojoFlame.hand(q, side.normalize(), way, size, (float) ((i * 0.37) % 1.0), (float) (on * (1 - 0.22 * k)));
            }
            Vec3 q = e.subtract(cam), to = q.normalize(), ax = Math.abs(to.y) < 0.98 ? to.cross(WORLD_UP).normalize() : new Vec3(1, 0, 0);
            GojoFlame.ball(q.subtract(to.scale(0.05)), ax, ax.cross(to).normalize(), 0.34f * on * (1 + 0.05f * Mth.sin(t * 1.1f)), 0.3f);
        }
    }

    /** Phase two (0.96): the ball lies on the skin, over the eye, and turns with his face; the fire starts out of it and clings to him. */
    static void near(Vec3[] f, Vec3 cam, float t, float on) {
        int n = 13;
        double len = 0.78 * on;
        for (int i = n; i >= 1; i--) {
            double k = i / (double) n, x = len * k;
            Vec3 p = cling(f, x, t), way = cling(f, x + 0.02, t).subtract(p).normalize(), q = p.subtract(cam), side = q.cross(way);
            if (side.lengthSqr() < 1e-6) continue;
            float size = (float) (i == n ? 0.24 : 0.19 + 0.06 * Math.sin(Math.PI * k));
            GojoFlame.hand(q.subtract(q.normalize().scale(0.03)), side.normalize(), way, size, (float) ((i * 0.37) % 1.0), (float) (on * (1 - 0.22 * k)));
        }
        Vec3 q = f[0].add(f[1].scale(0.036)).subtract(cam), to = q.normalize();
        // flat on the face; towards the camera only when that is well off to the side
        double flat = Mth.clamp((-to.dot(f[1]) - 0.3) / 0.4, 0, 1);
        Vec3 out = f[1].scale(flat).subtract(to.scale(1 - flat)).normalize(), up = f[2].cross(f[1]), ax = up.cross(out).normalize();
        GojoFlame.ball(q, ax, out.cross(ax).normalize(), 0.31f * on * (1 + 0.05f * Mth.sin(t * 1.1f)), 0.3f);
    }

    private static void kick(ClientLevel level, Run c, LivingEntity a, LivingEntity v, int t, RandomSource r) {
        GojoCounterSystem.Frame f = c.f;
        Vec3 feet = f.his(Math.min(t, DROP)), hip = feet.add(0, 0.80, 0);
        Vec3 right = c.dir(1, 0, 0), ahead = c.dir(0, 0, 1);
        double g0 = SWEEP * Mth.DEG_TO_RAD;
        Vec3 out = c.dir(-Math.sin(g0), 0, Math.cos(g0));
        if (t == TORN) {
            // torn off: two straight strokes of light, back past the edge of the picture
            Vec3 e = eye(c, t);
            for (int i = 0; i < 4; i++) {
                GojoFx.Piece s = GojoFx.dart(e.add(c.dir(0, 0.03 - 0.05 * i, -1.6 - 0.2 * i)), c.dir(0, -0.05 - 0.02 * i, -1), GojoFx.STREAK, 2.6f, 3.4f, 0.035f, 0, 3.5f, 1f);
                s.col = i % 2 == 0 ? PALE : SKY;
                s.vel = c.dir(0, 0, -0.25);
            }
        }
        if (t == TORN + 2) {
            // and what is left of it: a string of sparks, drifting off
            for (int i = 0; i < 26; i++) {
                double x = 0.45 + 1.9 * i / 26 + 0.1 * r.nextGaussian();
                GojoFx.Piece s = GojoFx.add(eye(c, t).add(stream(c, x, t)).add(GojoFx.sph(r, 0.18)), GojoFx.GLOW, 0.10f + 0.10f * r.nextFloat(), 0.05f, 0, 9 + r.nextInt(8), 1f, r.nextInt(3) == 0 ? WHITE : SKY);
                s.vel = c.dir(0.01 * r.nextGaussian(), 0.008 * r.nextGaussian(), -0.05 - 0.03 * r.nextDouble());
                s.light = true;
                s.hold = 0.6f;
            }
        }
        if (t == HIT - 2) {
            for (int i = 0; i < 6; i++) GojoFx.dart(hip.add(GojoFx.sph(r, 0.3)).subtract(ahead.scale(0.4)), ahead, GojoFx.STREAK, 0.5f, 1.3f, 0.06f, 0, 5, 0.7f);
            GojoFx.sound(level, hip, SoundEvents.PLAYER_ATTACK_SWEEP, 1.2f, 0.5f);
        }
        if (t == HIT - 1) // the first small stroke, where the leg goes in
            GojoFx.sweep(hip, c.dir(1, -0.35, 0), ahead, WORLD_UP, 0.9f, 1.15f, 0.2f, 1.9f, 0.34f, 0.4f, 1.4f, 4, 0.8f);
        if (t == HIT) {
            Vec3 p = f.at(0, 1.40, BEHIND + f.wide() - 0.30);
            GojoFx.punch(level, a, p, ahead, 1.3f);
            GojoFx.ring(p, ahead, 0.4f, 3.0f, 0, 7, 0.7f, WHITE);
            Distortion.add(p, right, 0.6f, 3.6f, GojoFx.real(), 8, 0.7f);
            // over the leg and under it: two torn wedges of white
            GojoFx.sweep(hip.add(0, 0.35, 0), c.dir(0.25, 1, -0.35), ahead, right, 1.0f, 1.5f, -0.15f, 1.45f, 1.5f, 0.2f, 1.2f, 6, 0.95f);
            GojoFx.sweep(hip.add(0, -0.1, 0), c.dir(0.25, -1, -0.35), ahead, right, 1.0f, 1.45f, -0.1f, 1.35f, 1.15f, 0.2f, 1.2f, 6, 0.95f);
            EffectsManager.shakeOnly(p, 0.8f, 6);
            GojoFx.sound(level, p, SoundEvents.GENERIC_EXPLODE, 0.9f, 1.1f);
            GojoFx.sound(level, p, SoundEvents.PLAYER_ATTACK_CRIT, 1.0f, 0.5f);
        }
        if (t == HIT + 1) {
            // the great stroke, round behind him and up before the camera, across the left of the picture (frames 20-22)
            GojoFx.sweep(hip.add(0, 0.35, 0), c.dir(0.35, 1, -0.55), c.dir(0.75, -0.1, -1), c.dir(0.55, 0.1, 1), 1.25f, 2.0f, -0.9f, 3.0f, 2.3f, 0.2f, 1.8f, 7, 1f);
            GojoFx.sweep(hip, c.dir(1, 0.12, 0), ahead, WORLD_UP, 1.35f, 1.7f, -0.6f, 2.9f, 0.60f, 0.4f, 3.5f, 9, 0.85f);
            GojoFx.sound(level, hip, SoundEvents.PLAYER_ATTACK_SWEEP, 1.2f, 0.65f);
        }
        if (t == HIT + 4) {
            GojoFx.sweep(hip.add(0, 0.1, 0), ahead, c.dir(-1, 0.05, 0), WORLD_UP, 1.45f, 2.0f, 0.3f, 2.6f, 0.55f, 0, 2.2f, 8, 0.95f);
            GojoFx.sound(level, hip, SoundEvents.PLAYER_ATTACK_SWEEP, 1.1f, 0.8f);
        }
        if (v != null && t > HIT && t < FLING) for (int i = 0; i < 2; i++) GojoFx.puff(r, v.position().add(GojoFx.sph(r, 0.5)).add(0, 0.8, 0), GojoFx.sph(r, 0.04), 0.5f, 8, 0.35f);
        if (t == FLING) {
            // it is gone: the air torn open along its way
            Vec3 p = f.off(SWEEP, 1.35, GojoCounterSystem.HELD + f.wide());
            GojoFx.ring(p, out, 0.5f, 3.6f, 0, 8, 0.9f, WHITE);
            GojoFx.ring(p.add(out.scale(0.9)), out, 0.4f, 2.6f, 1.2f, 8, 0.8f, SKY);
            GojoFx.ring(p.add(out.scale(1.8)), out, 0.3f, 1.8f, 2.4f, 8, 0.7f, WHITE);
            Distortion.add(p, out, 0.6f, 4.0f, GojoFx.real(), 8, 0.9f);
            for (int i = 0; i < 12; i++) GojoFx.dart(p.add(GojoFx.sph(r, 0.7)).add(out.scale(1.2 * r.nextDouble())), out, GojoFx.STREAK, 0.8f, 3.0f + 1.5f * r.nextFloat(), 0.08f, 0, 6 + r.nextInt(3), 0.9f).vel = out.scale(0.35);
            EffectsManager.shakeOnly(hip, 1.0f, 8);
            GojoFx.sound(level, p, SoundEvents.GENERIC_EXPLODE, 0.9f, 1.3f);
            GojoFx.sound(level, p, SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1.0f, 0.6f);
            GojoFx.sound(level, p, SoundEvents.TRIDENT_RIPTIDE_2, 0.6f, 1.1f);
        }
        if (v != null && t > FLING && t < LAND) {
            Vec3 way = f.its(t).subtract(f.its(t - 1)).add(0, 1e-4, 0).normalize();
            for (int i = 0; i < 3; i++) GojoFx.dart(v.position().add(0, 0.8, 0).add(GojoFx.sph(r, 0.8)).subtract(way.scale(0.5)), way, GojoFx.STREAK, 0.8f, 2.2f, 0.06f, 0, 6, 0.75f).vel = way.scale(0.10);
            GojoFx.puff(r, v.position().add(GojoFx.sph(r, 0.3)).add(0, 0.6, 0), way.scale(0.04), 0.7f, 10, 0.35f);
        }
        if (t == LAND && v != null) {
            GojoFx.crash(level, v);
            GojoFx.sound(level, v.position(), SoundEvents.GENERIC_EXPLODE, 0.7f, 0.8f);
        }
        if (t == DROP) {
            GojoFx.ring(hip, WORLD_UP, 0.4f, 2.2f, 0, 7, 0.7f, WHITE);
            GojoFx.sound(level, hip, SoundEvents.PLAYER_ATTACK_SWEEP, 1.0f, 1.5f);
        }
        if (t == DOWN) {
            Vec3 o = f.his(DOWN), top = f.his(DROP);
            double tall = Math.max(0.5, top.y - o.y);
            for (int i = 0; i < 16; i++) {
                Vec3 p = o.add(c.dir(r.nextGaussian() * 0.28, 0.3 + r.nextDouble() * (tall + 1.4), r.nextGaussian() * 0.28));
                GojoFx.dart(p, new Vec3(0, -1, 0), GojoFx.STREAK, 1.6f, 0.9f, 0.06f, 0, 5 + r.nextInt(3), 0.85f);
            }
            GojoFx.ring(o.add(0, 0.07, 0), WORLD_UP, 0.6f, 4.4f, 0, 9, 0.9f, WHITE);
            GojoFx.ring(o.add(0, 0.11, 0), WORLD_UP, 0.4f, 2.6f, 1.2f, 9, 0.6f, PALE);
            for (int i = 0; i < 16; i++) {
                double g = (i + r.nextDouble()) * Math.PI / 8;
                Vec3 w = new Vec3(Math.cos(g), 0, Math.sin(g));
                GojoFx.puff(r, o.add(w.scale(0.5)).add(0, 0.1, 0), w.scale(0.11 + 0.05 * r.nextDouble()).add(0, 0.015, 0), 0.8f, 11 + r.nextInt(6), 0.5f);
            }
            GojoFx.stones(level, o, 16, 0.2); // (no broken ground: it would hide his knees)
            EffectsManager.shakeOnly(o, 0.7f, 7);
            GojoFx.sound(level, o, dev.bgblades.registry.ModSounds.LAND_HEAVY.get(), 1.0f, 1.0f);
        }
    }

    /** No HUD in the film; back as the camera leaves. */
    @SubscribeEvent
    public static void onGui(RenderGuiEvent.Pre event) {
        Run run = filming();
        if (run != null && run.t + event.getPartialTick() < UP + 8) event.setCanceled(true);
    }
}
