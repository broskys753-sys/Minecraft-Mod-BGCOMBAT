package dev.bgblades.client.fx;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.bgblades.BGBlades;
import dev.bgblades.client.animation.AnimationSystem;
import dev.bgblades.combat.CombatAction;
import dev.bgblades.combat.GojoBlueSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static dev.bgblades.combat.GojoBlueSystem.AHEAD;
import static dev.bgblades.combat.GojoBlueSystem.LEAVE;
import static dev.bgblades.combat.GojoBlueSystem.OPEN;
import static dev.bgblades.combat.GojoBlueSystem.REACH;
import static dev.bgblades.combat.GojoBlueSystem.REACH_VOID;
import static dev.bgblades.combat.GojoBlueSystem.SHRINK;
import static dev.bgblades.combat.GojoBlueSystem.WAVE;

/**
 * 0.188: the second ability of Gojo's ultimate on the client (GojoBlueSystem). The camera is never touched (the user's wish).
 * While his hands move ("HandsAnimation.mp4", second() = where in the video he is): pale torn bands swinging round him, the wakes of his
 * hands, white stars, then black strokes and claws round the small blue sphere that is born between them. It goes over to the right hand,
 * leaves it, grows: the sphere of "Blue.mp4", a whirl of azure and of black bands running into it, the blocks round about drawn in
 * (only to the eye). It shrinks and bursts: the wave. 0.189: the screen of whoever is within NEAR blocks of its surface turns azure, never his own.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, value = Dist.CLIENT)
public final class GojoBlueFx {
    private static final int ORB = 0, BAND = 1, STAR = 2, LIGHT = 3, SPECK = 4, CLAWS = 5, RING = 6, DOME = 7;
    private static final float PALE = 0f, BLUE = 1 / 3f, BLACK = 2 / 3f, BRIGHT = 1f;
    private static final Vec3 UP = new Vec3(0, 1, 0);
    /** How big it is (to the edge of its body, not its light): between his hands, grown. */
    private static final double SMALL = 0.20, GREAT = GojoBlueSystem.GREAT;
    /** The tick of the video's first frame and how much of the video a tick is (anims_gojo.gojo_u2). */
    private static final float FROM = 4, SECOND = 10;
    /** It is born in this second of the video. */
    private static final float BORN = 1.5f;
    /** How many bands of each colour run into it, how many blocks. */
    private static final int WHIRL = 42, BITS = 105;
    /** 0.199: those running into the burning fist of his second ability: how many, from how far. */
    private static final int FIST = 0; // (none: the version to compare, the fire of his second ability alone; before 34)
    private static final double FIST_REACH = 0.95;
    /** How long the wave runs. */
    private static final float RUN = 15;

    private static final class Run {
        final int owner;
        final float born;
        /** When it began to shrink, when it burst (the clock; -1 = not yet). */
        float closing = -1, burst = -1;
        Vec3 at, off, offO;
        /** Where his hands were, frame by frame: {right, left}, when. */
        final List<Vec3[]> hands = new ArrayList<>();
        final List<Float> when = new ArrayList<>();
        Bit[] bits;

        Run(int owner, float born) {
            this.owner = owner;
            this.born = born;
        }

        float t() {
            return clock - born;
        }

        Vec3 middle(LivingEntity a, float partial) {
            Vec3 o = offO.lerp(off, partial);
            Vec3 eye = a.getEyePosition(partial);
            return GojoVoidFx.kept(eye, eye.add(o.lengthSqr() < 0.5 ? off : o.normalize().scale(AHEAD)), GREAT);
        }
    }

    /** A block on its way in: what, from where, when it set off, how long it takes. */
    private static final class Bit {
        BlockState state;
        Vec3 from;
        float set, takes, spin, size;
        Vector3f axis;
        int light;
    }

    private record Burst(Vec3 at, double floor, float born, float seed) {}

    private static final Map<Integer, Run> ALL = new HashMap<>();
    private static final List<Burst> BURSTS = new ArrayList<>();
    private static int clock;
    /** 0.189: how azure the screen is; how near the surface of a sphere one must be. */
    private static float tint, tintO;
    private static final double NEAR = 2;
    private static ShaderInstance shader;
    private static boolean broken;

    private GojoBlueFx() {}

    // ================================================================== who, when
    static void phase(ClientLevel level, int owner, int phase) {
        LivingEntity a = level.getEntity(owner) instanceof LivingEntity l ? l : null;
        Run c = ALL.get(owner);
        switch (phase) {
            case GojoBlueSystem.START -> {
                if (a == null) return;
                c = new Run(owner, clock);
                c.at = a.position();
                c.off = c.offO = GojoBlueSystem.want(a, a.getLookAngle());
                ALL.put(owner, c);
                GojoFx.sound(level, a.position(), SoundEvents.TRIDENT_RIPTIDE_1, 0.5f, 0.8f);
                GojoFx.sound(level, a.position(), SoundEvents.PLAYER_ATTACK_SWEEP, 0.6f, 0.6f);
            }
            case GojoBlueSystem.CLOSE -> {
                if (c == null || a == null) return;
                c.closing = clock;
                GojoFx.sound(level, c.middle(a, 1), SoundEvents.RESPAWN_ANCHOR_DEPLETE.value(), 1.6f, 0.6f);
                GojoFx.sound(level, c.middle(a, 1), SoundEvents.WARDEN_SONIC_CHARGE, 1.4f, 1.5f);
            }
            case GojoBlueSystem.BURST -> {
                if (c == null || a == null) return;
                c.burst = clock;
                burst(level, c.middle(a, 1));
            }
            default -> {
                ALL.remove(owner);
                if (a == null) return;
                // struck out of it (the clip of what struck him is already there, if there is one)
                CombatAction now = AnimationSystem.current(a);
                if (now == CombatAction.GOJO_U2 || now == CombatAction.GOJO_U2_HOLD) AnimationSystem.stopAction(a);
            }
        }
    }

    /** Is there one at all. */
    static boolean shown() {
        return !ALL.isEmpty();
    }

    /** It is there and the key can end it. */
    public static boolean stays(LivingEntity e) {
        Run c = ALL.get(e.getId());
        return c != null && c.t() >= OPEN && c.closing < 0;
    }

    /** What a sphere does to this player this tick (null = none has him). As the server chooses: GojoBlueSystem.draw. */
    public static Vec3 pull(Player p) {
        if (ALL.isEmpty() || AnimationSystem.current(p) != CombatAction.GOJO_U2_VICTIM) return null;
        Vec3 body = GojoBlueSystem.middle(p), best = null;
        double from = REACH;
        for (Run c : ALL.values()) {
            if (c.owner == p.getId() || c.t() < OPEN - 2 || c.burst >= 0 || !(p.level().getEntity(c.owner) instanceof LivingEntity a)) continue;
            Vec3 mid = c.middle(a, 1);
            if (mid.distanceTo(body) <= reach(a) + 2 && (best == null || mid.distanceTo(body) < best.distanceTo(body))) {
                best = mid;
                from = reach(a);
            }
        }
        return best == null ? null : GojoBlueSystem.pull(body, best, from);
    }

    /** From how far off it draws: farther inside a domain (0.189). */
    private static double reach(LivingEntity a) {
        return GojoVoidFx.holds(a.position()) ? REACH_VOID : REACH;
    }

    /** Every frame: his body is turned where he looks. */
    static void face(ClientLevel level) {
        for (Run c : ALL.values()) if (level.getEntity(c.owner) instanceof LivingEntity a) {
            if (a == Minecraft.getInstance().player) {
                a.setYHeadRot(a.getYRot());
                a.yHeadRotO = a.yRotO;
            }
            a.setYBodyRot(a.getYHeadRot());
            a.yBodyRotO = a.yHeadRotO;
        }
    }

    private static void burst(ClientLevel level, Vec3 p) {
        Minecraft mc = Minecraft.getInstance();
        double floor = p.y - 1.4;
        for (double d = 0; d < 6; d += 0.25) {
            BlockPos b = BlockPos.containing(p.x, p.y - d, p.z);
            if (level.getBlockState(b).getCollisionShape(level, b).isEmpty()) continue;
            floor = b.getY() + 1.06;
            break;
        }
        BURSTS.add(new Burst(p, floor, clock, (float) Math.random()));
        Vec3 n = mc.gameRenderer.getMainCamera().getPosition().subtract(p);
        if (n.lengthSqr() > 1) Distortion.add(p, n, 1f, (float) WAVE * 2, GojoFx.real(), RUN, 1.6f);
        Distortion.add(p, UP, 1f, (float) WAVE * 2, GojoFx.real(), RUN, 1f);
        GojoFx.sound(level, p, SoundEvents.WARDEN_SONIC_BOOM, 3f, 0.7f);
        GojoFx.sound(level, p, SoundEvents.GENERIC_EXPLODE, 3f, 0.6f);
        GojoFx.sound(level, p, SoundEvents.LIGHTNING_BOLT_THUNDER, 1.2f, 1.6f);
    }

    // ================================================================== the ticks
    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || mc.isPaused()) return;
        if (mc.level == null || mc.player == null) {
            ALL.clear();
            BURSTS.clear();
            tint = tintO = 0;
            return;
        }
        clock++;
        if (dev.bgblades.client.ClientCharacters.of(mc.player) == dev.bgblades.combat.CharacterType.GOJO) ready(); // (not at the first use: it would hold up a frame)
        float want = 0;
        for (Iterator<Run> it = ALL.values().iterator(); it.hasNext(); ) {
            Run c = it.next();
            if (!(mc.level.getEntity(c.owner) instanceof LivingEntity a) || !a.isAlive()) {
                it.remove();
                continue;
            }
            hold(mc, c, a, clock - (int) c.born);
            if (a != mc.player && c.t() >= OPEN && c.burst < 0) {
                double d = c.middle(a, 1).distanceTo(mc.player.getEyePosition()) - GREAT;
                if (d <= NEAR) want = Math.max(want, (float) Mth.clamp(1 - 0.45 * d / NEAR, 0.55, 1));
            }
        }
        tintO = tint;
        // (within some two and a half seconds; away again in less than one)
        tint = want > tint ? Math.min(want, tint + 0.02f) : Math.max(want, tint - 0.06f);
        for (Iterator<Burst> it = BURSTS.iterator(); it.hasNext(); ) {
            Burst b = it.next();
            float age = clock - b.born;
            if (age > RUN + 1) it.remove();
            double d = mc.player.position().distanceTo(b.at);
            if (d > WAVE) continue;
            // as the wave gets to him
            if (age >= 1 && reached(age) >= d && reached(age - 1) < d || age == 1 && d < reached(1)) EffectsManager.shakeOnly(mc.player.position(), 1.7f, 26);
            if (reached(age) >= d) EffectsManager.rumble(2.2f * (1 - age / (RUN + 6)));
        }
    }

    private static double reached(float age) {
        return age <= 0 ? 0 : WAVE * (1 - Math.pow(1 - Mth.clamp(age / RUN, 0, 1), 2.1));
    }

    private static void hold(Minecraft mc, Run c, LivingEntity a, int t) {
        c.offO = c.off;
        c.off = GojoBlueSystem.follow(c.off, GojoBlueSystem.want(a, a.getLookAngle()));
        if (a == mc.player) {
            a.setDeltaMovement(0, Math.min(0, a.getDeltaMovement().y), 0);
            if (a.position().distanceToSqr(c.at) > 9) c.at = a.position();
            else a.setPos(c.at.x, a.getY(), c.at.z);
        }
        Vec3 p = c.middle(a, 1);
        if (t == 9 || t == 14) GojoFx.sound(mc.level, a.position(), SoundEvents.PLAYER_ATTACK_SWEEP, 0.45f, t == 9 ? 0.8f : 0.7f);
        if (t == (int) at(BORN)) {
            GojoFx.sound(mc.level, a.position(), SoundEvents.RESPAWN_ANCHOR_CHARGE, 0.9f, 1.4f);
            GojoFx.sound(mc.level, a.position(), SoundEvents.AMETHYST_BLOCK_RESONATE, 1f, 1.2f);
        }
        if (t == LEAVE) {
            GojoFx.sound(mc.level, a.position(), SoundEvents.WARDEN_SONIC_CHARGE, 1.2f, 0.9f);
            GojoFx.sound(mc.level, a.position(), SoundEvents.TRIDENT_RIPTIDE_3, 0.9f, 0.7f);
            Distortion.add(hand(a, 1, 1), a.getLookAngle(), 0.2f, 3f, GojoFx.real(), 9, 0.5f);
        }
        if (t == OPEN) GojoFx.sound(mc.level, p, SoundEvents.WARDEN_SONIC_BOOM, 1.1f, 0.5f);
        if (t >= OPEN && c.closing < 0) {
            if ((t - OPEN) % 24 == 0) GojoFx.sound(mc.level, p, SoundEvents.BEACON_AMBIENT, 1.8f, 0.5f);
            if ((t - OPEN) % 30 == 4) GojoFx.sound(mc.level, p, SoundEvents.ELYTRA_FLYING, 0.22f, 0.7f);
        }
        bits(mc.level, c, p, t);
    }

    /** The tick of a second of the video; the second of a tick. */
    private static float at(float second) {
        return FROM + SECOND * second;
    }

    private static float second(float t) {
        return (t - FROM) / SECOND;
    }

    // ================================================================== the blocks
    private static void bits(ClientLevel level, Run c, Vec3 mid, int t) {
        if (level.getEntity(c.owner) instanceof LivingEntity a && GojoVoidFx.holds(a.position())) { // (0.189, the user: no blocks in the void)
            c.bits = null;
            return;
        }
        if (t < LEAVE + 5 || c.burst >= 0) return;
        if (c.bits == null) c.bits = new Bit[BITS];
        Random r = new Random();
        int more = 9;
        for (int i = 0; i < BITS && more > 0; i++) {
            Bit b = c.bits[i];
            if (b != null && clock - b.set < b.takes || c.closing >= 0) continue;
            more--;
            c.bits[i] = bit(level, mid, r);
        }
    }

    /** A block that is really there, seen from the open air. */
    private static Bit bit(ClientLevel level, Vec3 mid, Random r) {
        for (int k = 0; k < 6; k++) {
            double g = r.nextDouble() * Math.PI * 2, far = 2.5 + REACH * r.nextDouble();
            BlockPos p = BlockPos.containing(mid.x + Math.cos(g) * far, mid.y + 3 * r.nextDouble(), mid.z + Math.sin(g) * far);
            boolean open = false;
            for (int d = 0; d < 10; d++, p = p.below()) {
                BlockState s = level.getBlockState(p);
                if (s.isAir() || s.getRenderShape() != RenderShape.MODEL || !s.getFluidState().isEmpty()) {
                    open |= s.isAir();
                    continue;
                }
                if (!open) break;
                Bit b = new Bit();
                b.state = s;
                b.from = Vec3.atCenterOf(p).add(0, 0.5, 0);
                b.set = clock + r.nextFloat();
                b.takes = 11 + 9 * r.nextFloat() + (float) far * 0.7f;
                b.spin = (r.nextBoolean() ? 1 : -1) * (12 + 22 * r.nextFloat());
                b.size = r.nextInt(6) == 0 ? 0.85f + 0.25f * r.nextFloat() : 0.26f + 0.42f * r.nextFloat();
                b.axis = new Vector3f(r.nextFloat() - 0.5f, r.nextFloat() - 0.5f, r.nextFloat() + 0.1f).normalize();
                b.light = LevelRenderer.getLightColor(level, p.above());
                return b;
            }
        }
        return null;
    }

    private static void bits(Minecraft mc, Run c, Vec3 mid, float time, PoseStack ps) {
        if (c.bits == null || c.burst >= 0) return;
        var buffers = mc.renderBuffers().bufferSource();
        buffers.endBatch();
        // the far ones as they are, the near ones in its light
        for (int lit = 0; lit < 2; lit++) {
            if (lit == 1) RenderSystem.setShaderColor(0.50f, 0.86f, 1f, 1f);
            for (Bit b : c.bits) {
                if (b == null) continue;
                float u = (time - b.set) / b.takes;
                if (u <= 0 || u >= 1) continue;
                Vec3 d = b.from.subtract(mid);
                // it is torn loose, rises, and runs in on a narrowing curve
                double in = Math.pow(u, 1.9), far = d.length() * (1 - in);
                if (far < GREAT * 0.80 || far < 4 != (lit == 1)) continue;
                Vec3 p = mid.add(d.scale(1 - in).yRot((float) (-2.1 * in - 0.5 * u))).add(0, 0.9 * Math.sin(Math.PI * u) * (1 - in), 0);
                double size = b.size * Math.min(1, u * 9) * Mth.clamp((far - GREAT * 0.80) / (GREAT * 0.45), 0, 1);
                // (none right before the camera)
                size *= Mth.clamp((p.distanceTo(cam) - 2.2) / 2.2, 0, 1);
                block(mc, ps, buffers, b.state, p.subtract(cam), size, b.axis, b.spin * (time - b.set), lit == 1 ? LightTexture.FULL_BRIGHT : b.light);
            }
            buffers.endBatch();
        }
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
    }

    private static void block(Minecraft mc, PoseStack ps, net.minecraft.client.renderer.MultiBufferSource buffers, BlockState state, Vec3 p, double size, Vector3f axis, float turn, int light) {
        float s = (float) size;
        if (s < 0.02f) return;
        ps.pushPose();
        ps.translate(p.x, p.y, p.z);
        ps.mulPose(new Quaternionf().rotationAxis((float) Math.toRadians(turn), axis.x, axis.y, axis.z));
        ps.scale(s, s * 0.75f, s * 0.9f);
        ps.translate(-0.5, -0.5, -0.5);
        mc.getBlockRenderer().renderSingleBlock(state, ps, buffers, light, OverlayTexture.NO_OVERLAY);
        ps.popPose();
    }

    // ================================================================== drawing
    private static boolean ready() {
        if (shader != null) return true;
        if (broken) return false;
        try {
            shader = new ShaderInstance(Minecraft.getInstance().getResourceManager(), new ResourceLocation(BGBlades.MOD_ID, "gojo_blue"), DefaultVertexFormat.POSITION_TEX_COLOR);
        } catch (Throwable ex) {
            broken = true;
            BGBlades.LOGGER.warn("[bgblades] Gojo's blue shader not loaded: {}", ex.toString());
        }
        return shader != null;
    }

    private static BufferBuilder out;
    private static PoseStack.Pose pose;
    private static Vec3 cam = Vec3.ZERO;
    /** For the sphere of this batch: the eye as it sees it. */
    private static final org.joml.Vector4f eye = new org.joml.Vector4f(0, 0, 3, 1);
    private static float round = 1;

    private static void begin() {
        out = Tesselator.getInstance().getBuilder();
        out.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
    }

    private static void flush(float time, float hot) {
        send(out.end(), time, hot);
    }

    private static void send(BufferBuilder.RenderedBuffer made, float time, float hot) {
        SrComboFx.resync();
        RenderSystem.enableBlend();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(() -> shader);
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        shader.safeGetUniform("Ult").set(time % 4096f, hot, round, 0f);
        shader.safeGetUniform("Turn").set(new Matrix4f(pose.pose()).invert());
        shader.safeGetUniform("Eye").set(eye.x, eye.y, eye.z, eye.w);
        BufferUploader.drawWithShader(made);
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        SrComboFx.resync();
    }

    /** q = from the camera. */
    private static void vertex(Vec3 q, double u, double v, int kind, float seed, float l, double force) {
        out.vertex(pose.pose(), (float) q.x, (float) q.y, (float) q.z).uv((float) u, (float) v).color(Mth.clamp(seed, 0f, 1f), Mth.clamp(l, 0f, 1f), kind / 16f, (float) Mth.clamp(force, 0, 1)).endVertex();
    }

    /** Turned to the camera. */
    private static void card(Vec3 at, double size, int kind, float seed, float l, double force) {
        Vec3 q = at.subtract(cam);
        if (q.lengthSqr() < 0.04 || force <= 0.01 || size <= 0) return;
        Vec3 to = q.normalize(), x = (Math.abs(to.y) < 0.98 ? to.cross(UP).normalize() : new Vec3(1, 0, 0)), y = x.cross(to).normalize().scale(size * 0.5);
        x = x.scale(size * 0.5);
        vertex(q.subtract(x).subtract(y), 0, 0, kind, seed, l, force);
        vertex(q.add(x).subtract(y), 1, 0, kind, seed, l, force);
        vertex(q.add(x).add(y), 1, 1, kind, seed, l, force);
        vertex(q.subtract(x).add(y), 0, 1, kind, seed, l, force);
    }

    /** A band through the points, its flat side to the camera. half: 0 = all of it, -1 = only what is behind 'mid' as the camera sees it, 1 = only what is before it. */
    private static void band(List<Vec3> p, double wide, float seed, float l, double force, Vec3 mid, int half) {
        int n = p.size();
        if (n < 2 || force <= 0.01) return;
        Vec3 a0 = null, b0 = null, to = mid == null ? null : cam.subtract(mid);
        for (int i = 0; i < n; i++) {
            Vec3 q = p.get(i).subtract(cam), along = p.get(Math.min(i + 1, n - 1)).subtract(p.get(Math.max(i - 1, 0))), side = along.cross(q);
            double u = i / (n - 1.0);
            side = side.lengthSqr() < 1e-10 ? Vec3.ZERO : side.normalize().scale(wide * 0.5);
            Vec3 a = q.subtract(side), b = q.add(side);
            if (i > 0 && (half == 0 || p.get(i).subtract(mid).dot(to) > 0 == half > 0)) {
                double w = (i - 1) / (n - 1.0);
                double f0 = mid == null ? force : force * clear(p.get(i - 1), mid), f1 = mid == null ? force : force * clear(p.get(i), mid);
                vertex(a0, w, 0, BAND, seed, l, f0);
                vertex(b0, w, 1, BAND, seed, l, f0);
                vertex(b, u, 1, BAND, seed, l, f1);
                vertex(a, u, 0, BAND, seed, l, f1);
            }
            a0 = a;
            b0 = b;
        }
    }

    /** Nothing right before the eyes: 0 there, 1 from some blocks away; and hardly anything between them and the white core of the sphere. */
    private static double clear(Vec3 p, Vec3 mid) {
        Vec3 q = p.subtract(cam), to = mid.subtract(cam);
        double far = to.length(), along = q.dot(to) / far, off = Math.sqrt(Math.max(0, q.lengthSqr() - along * along)) * far / Math.max(0.5, along);
        double open = along > far || along < 0 ? 1 : 0.10 + 0.90 * Mth.clamp((off - 0.5 * round) / (0.35 * round), 0, 1);
        return open * Mth.clamp((q.length() - 1.8) / 1.8, 0, 1);
    }

    private static float mix(float from, float to, float t) {
        float u = Mth.clamp((t - from) / (to - from), 0f, 1f);
        return u * u * (3 - 2 * u);
    }

    private static boolean ownEyes(LivingEntity a) {
        Minecraft mc = Minecraft.getInstance();
        return a == mc.player && mc.getCameraEntity() == a && mc.options.getCameraType().isFirstPerson();
    }

    /** The end of a hand: 1 = the right one, 3 = the left one. */
    private static Vec3 hand(LivingEntity a, int i, float partial) {
        Vec3 h = AkazaFx.limb(a, i, partial);
        return h != null ? h : a.getEyePosition(partial).add(a.getViewVector(partial).scale(0.6)).add(0, -0.4, 0);
    }

    /** Between his hands, a little before them; at the end off the fingers of the right one. */
    private static Vec3 held(LivingEntity a, float t, float partial) {
        Vec3 f = a.getViewVector(partial);
        if (ownEyes(a)) {
            Vec3 side = Vec3.directionFromRotation(0, a.getViewYRot(partial) + 90);
            return a.getEyePosition(partial).add(f.scale(0.95)).add(0, -0.34 + 0.12 * mix(30, LEAVE, t), 0).add(side.scale(0.22 * mix(30, LEAVE, t)));
        }
        Vec3 r = hand(a, 1, partial), l = hand(a, 3, partial), e = AkazaFx.limb(a, 0, partial), flat = Vec3.directionFromRotation(0, a.getViewYRot(partial));
        Vec3 on = e == null || r.distanceToSqr(e) < 1e-4 ? f : r.subtract(e).normalize();
        return r.add(l).scale(0.5).add(flat.scale(0.16)).lerp(r.add(on.scale(0.10 + SMALL)), mix(29, 37, t));
    }

    private static Random chance(int what, int i, int n) {
        Random r = new Random(what * 7919L + i * 104729L + n * 1299709L);
        r.nextInt();
        return r;
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        boolean solid = event.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES;
        if (!solid && event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || ALL.isEmpty() && BURSTS.isEmpty() && !GojoPullFx.lit()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !ready()) return;
        float partial = event.getPartialTick(), time = clock + partial;
        cam = event.getCamera().getPosition();
        pose = event.getPoseStack().last();
        for (Run c : ALL.values()) if (mc.level.getEntity(c.owner) instanceof LivingEntity a && !GojoVoidFx.parted(a.position())) {
            float t = time - c.born;
            if (solid) {
                bits(mc, c, c.middle(a, partial), time, event.getPoseStack());
                continue;
            }
            begin();
            if (t < LEAVE + 4) gather(c, a, t, time, partial);
            float hot = 0;
            if (t >= at(BORN) && c.burst < 0) {
                float shrink = c.closing < 0 ? 0 : Mth.clamp((time - c.closing) / SHRINK, 0, 1);
                hot = shrink * shrink * 0.8f;
                orb(c, a, t, time, partial, shrink);
            }
            flush(time, hot);
        }
        if (!solid && GojoPullFx.lit()) {
            begin();
            float slow = GojoFx.paced(partial);
            GojoPullFx.fists(partial, (a, g) -> {
                if (!GojoVoidFx.parted(a.position())) fist(a, g, slow, partial);
            });
            var made = out.endOrDiscardIfEmpty();
            if (made != null) send(made, slow, 0);
        }
        if (solid || BURSTS.isEmpty()) return;
        begin();
        for (Burst b : BURSTS) wave(b, time);
        flush(time, 0);
    }

    // ------------------------------------------------------------------ the first part
    /** All that swings round him while his hands move. */
    private static void gather(Run c, LivingEntity a, float t, float time, float partial) {
        boolean eyes = ownEyes(a);
        float s = second(t), end = 1 - mix(LEAVE - 2, LEAVE + 4, t);
        Vec3 f = Vec3.directionFromRotation(0, a.getViewYRot(partial)), side = Vec3.directionFromRotation(0, a.getViewYRot(partial) + 90), feet = a.getPosition(partial);
        Vec3 mid = eyes ? a.getEyePosition(partial).add(a.getViewVector(partial).scale(1.5)).add(0, -0.2, 0) : feet.add(0, 1.25, 0);
        double k = eyes ? 0.75 : 1;
        // the bands: pale at first, black among them from the 1.2nd second, blue from the 1.5th
        for (int i = 0; i < 30; i++) {
            float set = -0.25f + i * 0.108f, h = (s - set) / 0.62f;
            if (h <= 0 || h >= 1) continue;
            Random r = chance(1, i, c.owner);
            float l = set < 1.05f ? PALE : i % 3 == 0 ? BLACK : set > 1.35f && i % 3 == 1 ? BLUE : PALE;
            // round him, the way his hands turn: near the ground of the circle they are wide, over his head narrow
            double tilt = (r.nextDouble() - 0.5) * 1.5, lean = (r.nextDouble() - 0.5) * 1.1, a0 = r.nextDouble() * Math.PI * 2, rx = (0.95 + 0.95 * r.nextDouble()) * k, ry = rx * (0.75 + 0.3 * r.nextDouble());
            // (in the second half all of it draws in towards what is born)
            double in = 1 - 0.55 * mix(1.3f, 2.4f, s) * h;
            Vec3 x = side.scale(Math.cos(tilt)).add(UP.scale(Math.sin(tilt))), y = f.scale(Math.cos(lean)).add(UP.scale(Math.sin(lean)));
            Vec3 m = mid.add(0, (0.9 * r.nextDouble() - 0.35) * k, 0);
            double head = 4.6 * mix(0, 0.72f, h), tail = 4.6 * mix(0.26f, 1f, h);
            if (head - tail < 0.05) continue;
            List<Vec3> q = new ArrayList<>();
            for (int j = 0; j <= 28; j++) {
                double u = tail + (head - tail) * j / 28.0, g = a0 - u, n = in * (1 + 0.10 * u);
                q.add(m.add(x.scale(Math.cos(g) * rx * n)).add(y.scale(Math.sin(g) * ry * n)).add(0, 0.07 * u * k, 0));
            }
            band(q, (0.20 + 0.34 * r.nextDouble()) * k * (l == PALE ? 1 : l == BLACK ? 1.2 : 1.7), r.nextFloat(), l, end * Mth.clamp(h * 6, 0, 1) * (eyes ? 0.7 : 1), null, 0);
        }
        // the wakes of the hands
        if (!eyes) {
            Vec3 r = hand(a, 1, partial), l = hand(a, 3, partial);
            if (c.when.isEmpty() || time - c.when.get(c.when.size() - 1) > 0.18f) {
                c.hands.add(new Vec3[]{r, l});
                c.when.add(time);
            }
            while (!c.when.isEmpty() && time - c.when.get(0) > 5.5f) {
                c.when.remove(0);
                c.hands.remove(0);
            }
            for (int h = 0; h < 2; h++) {
                List<Vec3> q = new ArrayList<>();
                double way = 0;
                for (Vec3[] p : c.hands) {
                    if (!q.isEmpty()) way += p[h].distanceTo(q.get(q.size() - 1));
                    q.add(p[h]);
                }
                q.add(h == 0 ? r : l);
                band(q, s < 1.3f ? 0.30 : 0.50, 0.23f + 0.4f * h, s < 1.3f ? BRIGHT : BLUE, 0.85 * Mth.clamp((way - 0.12) / 0.5, 0, 1) * end * mix(1, 4, t), null, 0);
            }
            // the white stars: at the hand by his face, by his shoulder, off to the side; {second, how long, how big, where}
            star(r, s, 0.62f, 0.26f, 0.95, 0.31f);
            star(l.add(side.scale(-0.25)), s, 0.84f, 0.30f, 0.55, 0.62f);
            star(mid.add(side.scale(0.75)).add(0, 0.55, 0), s, 1.02f, 0.34f, 0.42, 0.87f);
            star(mid.add(side.scale(0.95)).add(0, 0.75, 0), s, 1.55f, 0.40f, 0.60, 0.12f);
            star(mid.add(side.scale(-0.80)).add(0, 0.05, 0), s, 2.20f, 0.40f, 0.42, 0.45f);
            // the light the hands give in the middle of it
            card(r.lerp(l, 0.4), 2.3, LIGHT, 0, 0.8f, 0.55 * mix(0.45f, 0.7f, s) * (1 - mix(1.1f, 1.5f, s)));
        }
        for (int i = 0; i < 46; i++) {
            float life = 9 + i % 7, at = t + i * 1.7f;
            int n = (int) (at / life);
            float h = at / life - n;
            Random r = chance(2, i, n);
            Vec3 p = mid.add((r.nextDouble() - 0.5) * 3.4 * k, (r.nextDouble() - 0.45) * 2.4 * k, (r.nextDouble() - 0.5) * 3.4 * k).add(0, 0.35 * h, 0);
            card(p, (0.035 + 0.045 * r.nextDouble()) * k, SPECK, 0, r.nextFloat() < 0.5 ? 0f : 1f, Math.sin(Math.PI * h) * end * mix(0, 5, t));
        }
    }

    private static void star(Vec3 p, float s, float set, float lasts, double size, float seed) {
        float h = (s - set) / lasts;
        if (h > 0 && h < 1) card(p, size * (0.55 + 0.45 * Math.sin(Math.PI * Math.min(1, h * 1.5))), STAR, seed + (int) (h * 4) * 0.13f, 0, Math.min(1, 3.2 * (1 - h)));
    }

    // ------------------------------------------------------------------ the sphere
    private static void orb(Run c, LivingEntity a, float t, float time, float partial, float shrink) {
        boolean eyes = ownEyes(a);
        Vec3 mid = c.middle(a, partial);
        // off the hand: thrown, so fast at first
        float go = Mth.clamp((t - LEAVE + 1) / (OPEN - LEAVE + 1), 0, 1), way = 1 - (1 - go) * (1 - go), grown = mix(LEAVE - 1, OPEN + 5, t);
        Vec3 p = way >= 1 ? mid : held(a, Math.min(t, LEAVE), partial).lerp(mid, way);
        double small = SMALL * (eyes ? 0.8 : 1) * mix(at(BORN) - 1, at(2.1f), t) * (1 + 0.45 * mix(at(2.0f), at(2.6f), t));
        double rad = Mth.lerp(grown * grown, small, GREAT) * (1 + 0.03 * Math.sin(time * 0.55) * grown);
        rad *= 1 - 0.95 * shrink * shrink * (3 - 2 * shrink);
        double k = rad / GREAT;
        float seed = 0.4f;
        // its light: on the air, on the ground
        card(p, rad * (grown > 0 ? 4.6 : 8), LIGHT, 0, 0, 0.55 * Mth.clamp(p.distanceTo(cam) / rad - 1, 0, 1));
        if (grown > 0.3f) floor(c, p, rad * 5.5, 0.55 * grown);
        if (t < LEAVE + 4) {
            // born: black claws round it, blue splinters, thin threads running in
            float s = second(t), on = 1 - mix(LEAVE - 3, LEAVE + 3, t);
            double size = (0.24 + rad) * 2.3 * (eyes ? 0.8 : 1);
            card(p, size, LIGHT, 0, 1, 0.8 * (1 - mix(1.5f, 1.95f, s)));
            card(p, size, CLAWS, 0.2f, mix(1.5f, 2.0f, s), on * mix(1.45f, 1.6f, s));
            card(p, size * 1.35, CLAWS, 0.7f, mix(1.6f, 2.3f, s), 0.9 * on * mix(1.5f, 1.7f, s));
            threads(p, (0.75 + rad) * (eyes ? 0.7 : 1), t, on * mix(1.5f, 1.75f, s));
        }
        double whirl = mix(LEAVE + 2, OPEN + 4, t);
        round = (float) rad;
        if (whirl > 0) whirl(p, reach(a), k, time, whirl, shrink, -1);
        ball(p, rad, seed);
        if (whirl > 0) whirl(p, reach(a), k, time, whirl, shrink, 1);
    }

    /**
     * The sphere itself: the shader follows the line of sight through it (gojo_blue: sphere), so all this gives is where to draw:
     * a card through its middle, wide enough for its light; from within or close by one right before the eyes. One in a batch.
     */
    private static void ball(Vec3 p, double rad, float seed) {
        Vec3 q = p.subtract(cam);
        double far = q.length() / rad;
        round = (float) rad;
        eye.set((float) (-q.x / rad), (float) (-q.y / rad), (float) (-q.z / rad), (float) Mth.clamp((far - 1.0) / 0.6, 0, 1));
        if (far > 2.2) {
            // (seen in perspective a ball is a little wider than its radius)
            card(p, rad * 2 * 1.85 / Math.sqrt(1 - 1.85 * 1.85 / (far * far)), ORB, seed, 0, 1);
            return;
        }
        // (the picture is before everything here: what is in it still shows through)
        var c = Minecraft.getInstance().gameRenderer.getMainCamera();
        Vec3 f = new Vec3(c.getLookVector()).scale(0.12), x = new Vec3(c.getLeftVector()).scale(0.6), y = new Vec3(c.getUpVector()).scale(0.6);
        vertex(f.subtract(x).subtract(y), 0, 0, ORB, seed, 0, 0.8);
        vertex(f.add(x).subtract(y), 1, 0, ORB, seed, 0, 0.8);
        vertex(f.add(x).add(y), 1, 1, ORB, seed, 0, 0.8);
        vertex(f.subtract(x).add(y), 0, 1, ORB, seed, 0, 0.8);
    }

    /** Its light on the ground under it. */
    private static void floor(Run c, Vec3 p, double size, double force) {
        ClientLevel level = Minecraft.getInstance().level;
        for (double d = 0; d < 5; d += 0.5) {
            BlockPos b = BlockPos.containing(p.x, p.y - d, p.z);
            if (level.getBlockState(b).getCollisionShape(level, b).isEmpty()) continue;
            Vec3 q = new Vec3(p.x, b.getY() + 1.04, p.z).subtract(cam);
            double h = size * 0.5, f = force * (1 - d / 5);
            vertex(q.add(-h, 0, -h), 0, 0, LIGHT, 0, 0.1f, f);
            vertex(q.add(h, 0, -h), 1, 0, LIGHT, 0, 0.1f, f);
            vertex(q.add(h, 0, h), 1, 1, LIGHT, 0, 0.1f, f);
            vertex(q.add(-h, 0, h), 0, 1, LIGHT, 0, 0.1f, f);
            return;
        }
    }

    /** Thin ones round the small sphere, white, black and blue. */
    private static void threads(Vec3 p, double reach, float t, double force) {
        for (int i = 0; i < 15; i++) {
            float life = 6 + i % 4, at = t + i * 1.9f;
            int n = (int) (at / life);
            spiral(p, chance(3, i, n), at / life - n, reach, 0.05, i % 3 == 0 ? 0.10 : 0.20, i % 3 == 0 ? BRIGHT : i % 3 == 1 ? BLACK : BLUE, force, 0);
        }
    }

    /**
     * 0.199 (the user's wish, in place of the small tornado): the fist alight of his second ability (GojoPullFx): the same azure
     * ones as run into the sphere (0.214, the user's wish: no black ones among them any more, azure in their place), much shorter, from all round into the fire: most to the fist, some to the forearm. time = the slowed clock.
     */
    private static void fist(LivingEntity a, float g, float time, float partial) {
        Vec3 hand = AkazaFx.limb(a, 1, partial), elbow = AkazaFx.limb(a, 0, partial);
        if (hand == null) return;
        double k = GojoPullFx.size() < 1 ? 0.85 : 1, force = g * GojoPullFx.bands(a, partial) * Mth.clamp((hand.distanceTo(cam) - 0.5) / 0.6, 0, 1);
        if (force <= 0.002) return;
        for (int i = 0; i < FIST; i++) {
            boolean slim = i % 2 == 1; // (where the black ones were)
            float life = 8 + i % 5, round = life * 1.35f, at = time + i * 23.7f;
            int n = (int) (at / round);
            Random r = chance(5, i, n);
            float h = (at - n * round - (round - life) * r.nextFloat()) / life;
            if (h <= 0 || h >= 1) continue;
            Vec3 to = (i % 8 > 5 && elbow != null ? elbow.lerp(hand, 0.45) : hand).add(0, 0.06, 0);
            spiral(to, r, h, FIST_REACH * k * (0.75 + 0.5 * r.nextDouble()), 0.09, (slim ? 0.22 : 0.32) * k * (0.75 + 0.6 * r.nextDouble()), BLUE, force, 0, true);
        }
    }

    /** The whirl: as many black ones as azure ones, slimmer and a little shorter. */
    private static void whirl(Vec3 p, double from, double k, float time, double force, float shrink, int half) {
        double reach = (from + 0.8) * (0.25 + 0.75 * Math.min(1, k * 1.1));
        for (int i = 0; i < WHIRL * 2; i++) {
            boolean black = i % 2 == 1;
            // (0.189: each sets off when it likes: life = on its way, round = till the next)
            float life = (15 + i % 9) * (0.6f + 0.055f * (float) from) * (1 - 0.4f * shrink), round = life * 1.45f, at = time + i * 23.7f;
            int n = (int) (at / round);
            Random r = chance(4, i, n);
            float h = (at - n * round - (round - life) * r.nextFloat()) / life;
            if (h <= 0 || h >= 1) continue;
            spiral(p, r, h, reach * (0.75 + 0.4 * r.nextDouble()), GREAT * 0.62 * k, (black ? 0.42 : 0.95) * (0.75 + 0.6 * r.nextDouble()) * Math.min(1, 0.3 + k), black ? BLACK : BLUE, force, half);
        }
    }

    /** One band on its way in, from anywhere at all (0.189, the user: from any direction, by chance): above, below, all round, turning any way. */
    private static void spiral(Vec3 p, Random r, float h, double reach, double heart, double wide, float l, double force, int half) {
        spiral(p, r, h, reach, heart, wide, l, force, half, false);
    }

    /** bare: seen from near by too, and right before what it runs into (there is no sphere to be hidden). */
    private static void spiral(Vec3 p, Random r, float h, double reach, double heart, double wide, float l, double force, int half, boolean bare) {
        double up = r.nextDouble() * 2 - 1, dir = r.nextDouble() * Math.PI * 2, way = r.nextDouble() * Math.PI * 2, turn = 0.5 + 0.9 * r.nextDouble(), flat = Math.sqrt(1 - up * up), long1 = l == BLACK ? 0.26 : 0.36;
        // x = where it comes from (every direction as likely as any other), z = the side it bends to
        Vec3 x = new Vec3(Math.cos(dir) * flat, up, Math.sin(dir) * flat), e = (Math.abs(up) < 0.9 ? x.cross(UP) : x.cross(new Vec3(1, 0, 0))).normalize(), z = e.scale(Math.cos(way)).add(x.cross(e).scale(Math.sin(way)));
        List<Vec3> q = new ArrayList<>();
        for (int j = 0; j <= 26; j++) {
            double u = Mth.clamp(h * (1 + long1) - long1 * (1 - j / 26.0), 0, 1), d = heart + (reach - heart) * Math.pow(1 - u, 1.35), g = turn * (1.5 * Math.log(reach / d) + 0.7 * u);
            q.add(p.add(x.scale(Math.cos(g) * d)).add(z.scale(Math.sin(g) * d)));
        }
        band(q, wide, r.nextFloat(), l, force * Mth.clamp(h * 5, 0, 1) * Mth.clamp((1 - h) * 6, 0, 1), bare ? null : p, half);
    }

    // ------------------------------------------------------------------ the wave
    private static void wave(Burst b, float time) {
        float age = time - b.born, h = age / RUN;
        if (h <= 0 || h >= 1) return;
        double rad = Math.max(0.2, reached(age));
        float fade = 1 - h * h * h;
        // the flash
        if (age < 6) {
            card(b.at, 11 * (0.5 + age / 6), LIGHT, 0, 1, 1 - age / 6);
            card(b.at, 5 * (0.4 + age / 5), LIGHT, 0, 1, 1 - age / 6);
        }
        // the user: not like Akaza's: a bubble of air with its outline alight, a second one after it, thin rings of light over the ground; no jagged crown
        Vec3 g = new Vec3(b.at.x, b.floor, b.at.z);
        hoop(g, Math.max(0, rad - Math.min(rad, 5)), 0, rad, 0.02, b.seed, 0, fade);
        dome(b, rad, fade);
        if (age > 2) dome(b, Math.max(0.2, reached(age - 2)), fade * 0.45f);
    }

    /** Round about 'g': from the inner circle to the outer one. */
    private static void hoop(Vec3 g, double r0, double y0, double r1, double y1, float seed, float l, double force) {
        int m = 96;
        for (int i = 0; i < m; i++) {
            double[] w = {i * Math.PI * 2 / m, (i + 1) * Math.PI * 2 / m};
            Vec3[] in = new Vec3[2], ou = new Vec3[2];
            for (int s = 0; s < 2; s++) {
                Vec3 d = new Vec3(Math.cos(w[s]), 0, Math.sin(w[s]));
                in[s] = g.add(d.scale(r0)).add(0, y0, 0).subtract(cam);
                ou[s] = g.add(d.scale(r1)).add(0, y1, 0).subtract(cam);
            }
            // (48 pieces of the pattern round it)
            vertex(in[0], i * 0.5, 0, RING, seed, l, force);
            vertex(in[1], (i + 1) * 0.5, 0, RING, seed, l, force);
            vertex(ou[1], (i + 1) * 0.5, 1, RING, seed, l, force);
            vertex(ou[0], i * 0.5, 1, RING, seed, l, force);
        }
    }

    /** The whole of it as a shell of light, seen best where one looks along it. */
    private static void dome(Burst b, double rad, float fade) {
        int m = 72, n = 36;
        for (int j = 0; j < n; j++) for (int i = 0; i < m; i++) {
            double[][] c = {{i, j}, {i + 1, j}, {i + 1, j + 1}, {i, j + 1}};
            for (double[] q : c) {
                double g = q[0] * Math.PI * 2 / m, e = (q[1] / n - 0.5) * Math.PI;
                Vec3 d = new Vec3(Math.cos(g) * Math.cos(e), Math.sin(e), Math.sin(g) * Math.cos(e)), p = b.at.add(d.scale(rad)).subtract(cam);
                double rim = 1 - Math.abs(p.normalize().dot(d));
                vertex(p, q[0] * 24.0 / m, q[1] * 12.0 / n, DOME, b.seed, (float) rim, fade);
            }
        }
    }

    // ================================================================== the screen
    @SubscribeEvent
    public static void onGui(RenderGuiEvent.Pre event) {
        float k = Mth.lerp(event.getPartialTick(), tintO, tint);
        if (k <= 0.004f) return;
        float w = event.getWindow().getGuiScaledWidth(), h = event.getWindow().getGuiScaledHeight();
        Matrix4f m = event.getGuiGraphics().pose().last().pose();
        RenderSystem.enableBlend();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        // everything takes on its colour; then a little of its light over it
        RenderSystem.blendFunc(GlStateManager.SourceFactor.DST_COLOR, GlStateManager.DestFactor.ZERO);
        sheet(m, w, h, 1 - 0.72f * k, 1 - 0.28f * k, 1, 1);
        RenderSystem.defaultBlendFunc();
        sheet(m, w, h, 0.10f, 0.60f, 1, 0.24f * k);
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
    }

    private static void sheet(Matrix4f m, float w, float h, float r, float g, float b, float a) {
        BufferBuilder o = Tesselator.getInstance().getBuilder();
        o.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        o.vertex(m, 0, h, 0).color(r, g, b, a).endVertex();
        o.vertex(m, w, h, 0).color(r, g, b, a).endVertex();
        o.vertex(m, w, 0, 0).color(r, g, b, a).endVertex();
        o.vertex(m, 0, 0, 0).color(r, g, b, a).endVertex();
        BufferUploader.drawWithShader(o.end());
    }

    /** For the test run's log. */
    public static String debug() {
        StringBuilder s = new StringBuilder();
        for (Run c : ALL.values()) s.append(String.format(java.util.Locale.ROOT, "t=%.0f closing=%.0f off=%.2f,%.2f,%.2f(%.2f) ", c.t(), c.closing, c.off.x, c.off.y, c.off.z, c.off.length()));
        return s + String.format(java.util.Locale.ROOT, "tint=%.2f waves=%d shader=%s", tint, BURSTS.size(), shader != null);
    }
}
