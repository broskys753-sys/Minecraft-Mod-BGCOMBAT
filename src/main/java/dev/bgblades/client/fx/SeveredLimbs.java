package dev.bgblades.client.fx;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.bgblades.BGBlades;
import dev.bgblades.client.ClientFxJoints;
import dev.bgblades.combat.LimbSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Cut-off limbs: the piece flies off the body spinning and bleeding, bounces, lies on the ground for several
 * seconds, then sinks away. Drawn with the body's own skin (the vanilla humanoid skin layout); the cut end is raw
 * flesh. Client-side only.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, value = Dist.CLIENT)
public final class SeveredLimbs {
    private static final ResourceLocation CAP = new ResourceLocation(BGBlades.MOD_ID, "textures/entity/flesh_cap.png");
    private static final int LIFE = 220, SINK = 40, MAX = 40;
    /** Pieces: the whole limb, the upper half, the lower half (forearm + hand / shin + foot). */
    private static final int WHOLE = 0, UPPER = 1, LOWER = 2, HEAD = 3;

    private static final class Piece {
        Vec3 pos, prevPos, vel;
        final Quaternionf rot = new Quaternionf(), prevRot = new Quaternionf();
        final Vector3f spin;
        final ResourceLocation skin;
        final int u, v, w, kind;       // skin UV of the limb box, its width in pixels, which part
        int age, restTicks;
        boolean landed;
        /** Slow motion: for its first slowTicks ticks it moves at 'slow' of its speed. */
        int slowTicks;
        float slow = 1f;
        /** Stuck on something (a kama's point): where it is held, until let go. */
        java.util.function.Supplier<Vec3> held;

        Piece(Vec3 pos, Vec3 vel, Vector3f spin, ResourceLocation skin, int u, int v, int w, int kind) {
            this.pos = pos; this.prevPos = pos; this.vel = vel; this.spin = spin; this.skin = skin;
            this.u = u; this.v = v; this.w = w; this.kind = kind;
        }
    }

    private static final List<Piece> PIECES = new ArrayList<>();

    private SeveredLimbs() {}

    /** The limb just cut flies off (from = what was left of it before, to = what is left now). */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void spawn(ClientLevel level, LivingEntity e, int limb, byte from, byte to, Vec3 dir) {
        Piece p = make(level, e, limb, from, to, dir, null);
        long[] sl = SLOW_FOR.get(e.getId());
        if (p != null && sl != null && level.getGameTime() <= sl[0]) {
            // the reaping final: in slow motion, and every limb its own way (all round, up)
            p.slowTicks = (int) sl[1];
            p.slow = 0.33f;
            double ang = level.random.nextDouble() * Math.PI * 2;
            p.vel = new Vec3(Math.cos(ang) * (0.2 + level.random.nextDouble() * 0.2), 0.35 + level.random.nextDouble() * 0.3,
                    Math.sin(ang) * (0.2 + level.random.nextDouble() * 0.2));
            p.spin.set((float) level.random.nextGaussian() * 0.5f, (float) level.random.nextGaussian() * 0.5f, (float) level.random.nextGaussian() * 0.5f);
        }
    }

    /** entity id -> {until game time, slow ticks}: limbs cut off it in that time fly in slow motion. */
    private static final java.util.Map<Integer, long[]> SLOW_FOR = new java.util.HashMap<>();

    /** The limbs cut off e in the next few ticks fly in slow motion (at 0.3 of the speed for slowTicks ticks). */
    public static void slowFor(ClientLevel level, int entityId, int slowTicks) {
        SLOW_FOR.put(entityId, new long[]{level.getGameTime() + 6, slowTicks});
    }

    /**
     * A head torn off and held on a point (Malakor's reaping final): it stays where 'holder' says (the kama's tip)
     * until the returned release is called with the velocity it flies off with.
     */
    public static java.util.function.Consumer<Vec3> impaledHead(ClientLevel level, LivingEntity e, java.util.function.Supplier<Vec3> holder) {
        ResourceLocation skin;
        try {
            EntityRenderer r = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(e);
            skin = r.getTextureLocation(e);
        } catch (Throwable t) {
            return v -> {};
        }
        Vec3 at = holder.get();
        if (at == null) at = e.position().add(0, 0.4, 0);
        Piece p = new Piece(at, Vec3.ZERO, new Vector3f(), skin, 0, 0, 8, HEAD);
        p.rot.rotateY(-e.getYHeadRot() * Mth.DEG_TO_RAD).rotateX(0.5f);
        p.prevRot.set(p.rot);
        p.held = holder;
        if (PIECES.size() >= MAX) PIECES.remove(0);
        PIECES.add(p);
        return vel -> {
            p.held = null;
            p.vel = vel;
            p.spin.set(0.35f, 0.12f, 0.2f);
        };
    }

    /**
     * A whole limb torn off and flung with the given velocity, in slow motion (speed 'slow') for its first
     * slowTicks ticks. Returns where it is (by partial tick), for whatever pulls it (the tendrils), or null.
     */
    public static java.util.function.Function<Float, Vec3> fling(ClientLevel level, LivingEntity e, int limb, Vec3 vel, int slowTicks, float slow) {
        Piece p = make(level, e, limb, LimbSystem.INTACT, LimbSystem.GONE, Vec3.ZERO, vel);
        if (p == null) return null;
        p.slowTicks = slowTicks;
        p.slow = slow;
        return partial -> p.prevPos.lerp(p.pos, partial);
    }

    private static Piece make(ClientLevel level, LivingEntity e, int limb, byte from, byte to, Vec3 dir, Vec3 forcedVel) {
        int kind = from == LimbSystem.INTACT ? (to == LimbSystem.GONE ? WHOLE : LOWER) : UPPER;
        boolean arm = limb < 2, right = limb % 2 == 0;
        ResourceLocation skin;
        try {
            EntityRenderer r = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(e);
            skin = r.getTextureLocation(e);
        } catch (Throwable t) {
            return null;
        }
        boolean player = e instanceof Player;
        int w = 4;
        if (arm && e instanceof AbstractClientPlayer acp && "slim".equals(acp.getModelName())) w = 3;
        // vanilla humanoid skin: right arm 40,16 / left arm 32,48 / right leg 0,16 / left leg 16,48 (players);
        // mobs use the right limbs mirrored for the left ones
        int u, v;
        if (arm) {
            u = right || !player ? 40 : 32;
            v = right || !player ? 16 : 48;
        } else {
            u = right || !player ? 0 : 16;
            v = right || !player ? 16 : 48;
        }
        String jointName = arm ? (kind == LOWER ? (right ? "Hand_R" : "Hand_L") : (right ? "Arm_R" : "Arm_L"))
                : (kind == LOWER ? (right ? "Leg_R" : "Leg_L") : (right ? "Thigh_R" : "Thigh_L"));
        Vec3 at = ClientFxJoints.joint(e, jointName);
        if (at == null) at = e.position().add(0, e.getBbHeight() * (arm ? 0.7 : 0.3), 0);
        double drop = kind == WHOLE ? 0.36 : 0.18;
        at = at.add(0, -drop, 0);
        RandomSource r = level.random;
        float yaw = e.getYRot() * Mth.DEG_TO_RAD;
        Vec3 sideDir = new Vec3(-Mth.cos(yaw), 0, -Mth.sin(yaw)).scale(right ? 1 : -1);
        Vec3 vel = forcedVel != null ? forcedVel
                : dir.scale(0.18 + r.nextDouble() * 0.1).add(sideDir.scale(0.12)).add(0, 0.22 + r.nextDouble() * 0.12, 0);
        Vector3f spin = new Vector3f((float) (r.nextGaussian() * 0.35), (float) (r.nextGaussian() * 0.2), (float) (r.nextGaussian() * 0.35));
        Piece p = new Piece(at, vel, spin, skin, u, v, w, kind);
        p.rot.rotateY(-yaw);
        p.prevRot.set(p.rot);
        if (PIECES.size() >= MAX) PIECES.remove(0);
        PIECES.add(p);
        return p;
    }

    /**
     * A head cut off (the final of Malakor's ability 1): it flies up from the neck with the given velocity, turning
     * slowly all the while it is in the air (spin, radians a tick), and falls; the cut neck is raw flesh.
     */
    public static void head(ClientLevel level, LivingEntity e, Vec3 vel, Vector3f spin) {
        ResourceLocation skin;
        try {
            EntityRenderer r = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(e);
            skin = r.getTextureLocation(e);
        } catch (Throwable t) {
            return;
        }
        Vec3 neck = ClientFxJoints.joint(e, "Head");
        if (neck == null) neck = e.position().add(0, e.getBbHeight() * 0.8, 0);
        Piece p = new Piece(neck.add(0, 0.25, 0), vel, spin, skin, 0, 0, 8, HEAD);
        p.rot.rotateY(-e.getYRot() * Mth.DEG_TO_RAD);
        p.prevRot.set(p.rot);
        if (PIECES.size() >= MAX) PIECES.remove(0);
        PIECES.add(p);
    }

    private static boolean solid(ClientLevel level, Vec3 at) {
        BlockPos bp = BlockPos.containing(at);
        BlockState st = level.getBlockState(bp);
        VoxelShape shape = st.getCollisionShape(level, bp);
        if (shape.isEmpty()) return false;
        double y = at.y - bp.getY();
        return y <= shape.max(Direction.Axis.Y) && y >= shape.min(Direction.Axis.Y);
    }

    public static void tick(Minecraft mc) {
        ClientLevel level = mc.level;
        if (level == null) {
            PIECES.clear();
            return;
        }
        Iterator<Piece> it = PIECES.iterator();
        while (it.hasNext()) {
            Piece p = it.next();
            p.age++;
            p.prevPos = p.pos;
            p.prevRot.set(p.rot);
            if (p.age > LIFE) {
                it.remove();
                continue;
            }
            if (p.age > LIFE - SINK) {
                p.pos = p.pos.add(0, -0.006, 0); // sinks away
                continue;
            }
            if (p.held != null) {
                Vec3 at = p.held.get();
                if (at != null) {
                    p.pos = at;
                    if (p.age < 3) p.prevPos = at;
                }
                if (p.age % 2 == 0) BladeFx.bleed(level, p.pos.add(0, -0.15, 0), 1);
                continue;
            }
            if (p.restTicks > 0) {
                p.restTicks++;
                if (p.restTicks < 60 && p.restTicks % 6 == 0) BladeFx.bleed(level, p.pos, 1);
                continue;
            }
            float dt = p.age <= p.slowTicks ? p.slow : 1f;
            Vec3 v = p.vel.add(0, -0.045 * dt, 0);
            Vec3 next = p.pos.add(v.scale(dt));
            // walls
            if (solid(level, new Vec3(next.x, p.pos.y, p.pos.z))) {
                v = new Vec3(-v.x * 0.3, v.y, v.z);
                next = new Vec3(p.pos.x, next.y, next.z);
            }
            if (solid(level, new Vec3(next.x, p.pos.y, next.z))) {
                v = new Vec3(v.x, v.y, -v.z * 0.3);
                next = new Vec3(next.x, next.y, p.pos.z);
            }
            // ground
            Vec3 below = next.add(0, -0.1, 0);
            if (v.y < 0 && solid(level, below)) {
                BlockPos bp = BlockPos.containing(below);
                double top = bp.getY() + level.getBlockState(bp).getCollisionShape(level, bp).max(Direction.Axis.Y);
                next = new Vec3(next.x, top + 0.1, next.z);
                if (!p.landed) {
                    p.landed = true;
                    BloodStains.pool(level, next, 0.5 + level.random.nextDouble() * 0.3);
                    level.playLocalSound(next.x, next.y, next.z, SoundEvents.SLIME_SQUISH, SoundSource.NEUTRAL, 0.7f, 0.7f, false);
                }
                v = new Vec3(v.x * 0.5, -v.y * 0.25, v.z * 0.5);
                p.spin.mul(0.5f);
                if (Math.abs(v.y) < 0.06 && v.horizontalDistanceSqr() < 0.002) {
                    // at rest: lying flat on its side
                    v = Vec3.ZERO;
                    p.restTicks = 1;
                    float yaw = level.random.nextFloat() * Mth.TWO_PI;
                    p.rot.identity().rotateY(yaw).rotateX(Mth.HALF_PI);
                    p.prevRot.set(p.rot);
                }
            } else if (!p.landed) {
                BladeFx.bleed(level, p.pos, 1); // a trail of blood through the air
            }
            p.pos = next;
            p.vel = v;
            if (p.restTicks == 0) p.rot.rotateXYZ(p.spin.x * dt, p.spin.y * dt, p.spin.z * dt);
        }
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || PIECES.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        float partial = event.getPartialTick();
        Vec3 cam = event.getCamera().getPosition();
        PoseStack stack = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        for (Piece p : PIECES) {
            Vec3 at = p.prevPos.lerp(p.pos, partial);
            int light = LevelRenderer.getLightColor(mc.level, BlockPos.containing(at.add(0, 0.3, 0)));
            stack.pushPose();
            stack.translate(at.x - cam.x, at.y - cam.y, at.z - cam.z);
            Quaternionf q = new Quaternionf(p.prevRot).slerp(p.rot, partial);
            stack.mulPose(q);
            PoseStack.Pose ps = stack.last();
            // one buffer at a time: asking for the next ends the previous one
            drawPiece(buffers.getBuffer(RenderType.entityCutoutNoCull(p.skin)), ps, p, light, false);
            drawPiece(buffers.getBuffer(RenderType.entityCutoutNoCull(CAP)), ps, p, light, true);
            stack.popPose();
        }
        buffers.endBatch();
    }

    /**
     * The limb box (w x 12 x 4 px, vanilla box UV) or half of it, centred on the origin, long axis on Y (the top =
     * the shoulder / hip end). The cut ends are drawn with the flesh texture.
     */
    private static void drawPiece(VertexConsumer vc, PoseStack.Pose ps, Piece p, int light, boolean fleshPass) {
        if (p.kind == HEAD) {
            drawHead(vc, ps, p, light, fleshPass);
            return;
        }
        VertexConsumer skin = fleshPass ? null : vc, flesh = fleshPass ? vc : null;
        float px = 1f / 16f;
        int y0 = p.kind == LOWER ? 6 : 0, y1 = p.kind == UPPER ? 6 : 12;
        float hx = p.w * px / 2f, hz = 4 * px / 2f, hy = (y1 - y0) * px / 2f;
        int w = p.w, d = 4;
        float tw = 64f, th = 64f;
        int vs = p.v + d; // first row of the sides
        // side faces: -x (u..u+d), front -z (u+d..u+d+w), +x (u+d+w..u+2d+w), back +z (u+2d+w..u+2d+2w)
        float vt = (vs + y0) / th, vb = (vs + y1) / th;
        if (!fleshPass) {
        face(skin, ps, -hx, hy, -hz, -hx, hy, hz, -hx, -hy, hz, -hx, -hy, -hz, p.u / tw, vt, (p.u + d) / tw, vb, -1, 0, 0, light);
        face(skin, ps, hx, hy, -hz, -hx, hy, -hz, -hx, -hy, -hz, hx, -hy, -hz, (p.u + d) / tw, vt, (p.u + d + w) / tw, vb, 0, 0, -1, light);
        face(skin, ps, hx, hy, hz, hx, hy, -hz, hx, -hy, -hz, hx, -hy, hz, (p.u + d + w) / tw, vt, (p.u + 2 * d + w) / tw, vb, 1, 0, 0, light);
        face(skin, ps, -hx, hy, hz, hx, hy, hz, hx, -hy, hz, -hx, -hy, hz, (p.u + 2 * d + w) / tw, vt, (p.u + 2 * d + 2 * w) / tw, vb, 0, 0, 1, light);
        }
        // the ends: skin where the limb ends naturally, flesh where it was cut
        if (p.kind == WHOLE || p.kind == LOWER) {
            if (fleshPass) face(flesh, ps, -hx, hy, -hz, hx, hy, -hz, hx, hy, hz, -hx, hy, hz, 0f, 0f, 1f, 1f, 0, 1, 0, light);
            else face(skin, ps, -hx, -hy, hz, hx, -hy, hz, hx, -hy, -hz, -hx, -hy, -hz, (p.u + d + w) / tw, p.v / th, (p.u + d + 2 * w) / tw, (p.v + d) / th, 0, -1, 0, light);
        } else {
            if (!fleshPass) face(skin, ps, -hx, hy, -hz, hx, hy, -hz, hx, hy, hz, -hx, hy, hz, (p.u + d) / tw, p.v / th, (p.u + d + w) / tw, (p.v + d) / th, 0, 1, 0, light);
            else face(flesh, ps, -hx, -hy, hz, hx, -hy, hz, hx, -hy, -hz, -hx, -hy, -hz, 0f, 0f, 1f, 1f, 0, -1, 0, light);
        }
    }

    /** The head: an 8 x 8 x 8 px box (vanilla head UV at 0,0), the top skin, the neck end raw flesh. */
    private static void drawHead(VertexConsumer vc, PoseStack.Pose ps, Piece p, int light, boolean fleshPass) {
        float px = 1f / 16f, h = 4 * px;
        int d = 8, w = 8;
        float tw = 64f, th = 64f;
        int u = p.u, vs = p.v + d;
        float vt = vs / th, vb = (vs + 8) / th;
        if (fleshPass) {
            face(vc, ps, -h, -h, h, h, -h, h, h, -h, -h, -h, -h, -h, 0f, 0f, 1f, 1f, 0, -1, 0, light);
            return;
        }
        face(vc, ps, -h, h, -h, -h, h, h, -h, -h, h, -h, -h, -h, u / tw, vt, (u + d) / tw, vb, -1, 0, 0, light);
        face(vc, ps, h, h, -h, -h, h, -h, -h, -h, -h, h, -h, -h, (u + d) / tw, vt, (u + d + w) / tw, vb, 0, 0, -1, light);
        face(vc, ps, h, h, h, h, h, -h, h, -h, -h, h, -h, h, (u + d + w) / tw, vt, (u + 2 * d + w) / tw, vb, 1, 0, 0, light);
        face(vc, ps, -h, h, h, h, h, h, h, -h, h, -h, -h, h, (u + 2 * d + w) / tw, vt, (u + 2 * d + 2 * w) / tw, vb, 0, 0, 1, light);
        face(vc, ps, -h, h, -h, h, h, -h, h, h, h, -h, h, h, (u + d) / tw, p.v / th, (u + d + w) / tw, (p.v + d) / th, 0, 1, 0, light);
    }

    private static void face(VertexConsumer vc, PoseStack.Pose ps, float x0, float y0, float z0, float x1, float y1, float z1,
                             float x2, float y2, float z2, float x3, float y3, float z3, float u0, float v0, float u1, float v1,
                             float nx, float ny, float nz, int light) {
        Matrix4f m = ps.pose();
        Matrix3f n = ps.normal();
        vc.vertex(m, x0, y0, z0).color(1f, 1f, 1f, 1f).uv(u0, v0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, nx, ny, nz).endVertex();
        vc.vertex(m, x1, y1, z1).color(1f, 1f, 1f, 1f).uv(u1, v0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, nx, ny, nz).endVertex();
        vc.vertex(m, x2, y2, z2).color(1f, 1f, 1f, 1f).uv(u1, v1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, nx, ny, nz).endVertex();
        vc.vertex(m, x3, y3, z3).color(1f, 1f, 1f, 1f).uv(u0, v1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, nx, ny, nz).endVertex();
    }

    public static void clear() {
        PIECES.clear();
    }
}
