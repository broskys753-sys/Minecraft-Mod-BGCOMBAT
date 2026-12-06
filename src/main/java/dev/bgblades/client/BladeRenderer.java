package dev.bgblades.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.bgblades.BGBlades;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import yesman.epicfight.api.animation.Joint;
import yesman.epicfight.api.animation.Pose;
import yesman.epicfight.api.model.Armature;
import yesman.epicfight.api.utils.math.OpenMatrix4f;
import yesman.epicfight.world.capabilities.EpicFightCapabilities;
import yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch;

/**
 * Draws the blade demon's blades and horns on Epic Fight's animated body, every frame:
 * <ul>
 *   <li>a blade through each forearm, from the elbow down past the hand to about the feet (arms hanging), two
 *   pixels wider than the arm on each side (it sticks out above and below the forearm);</li>
 *   <li>two demon horns out of the forehead, curving up and back.</li>
 * </ul>
 * Positions come from the joints of Epic Fight's current pose (elbow = Hand_*, hand = Tool_*, Chest, Head).
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class BladeRenderer {
    private static final ResourceLocation BLADE = new ResourceLocation(BGBlades.MOD_ID, "textures/entity/blade.png");
    private static final ResourceLocation HORN = new ResourceLocation(BGBlades.MOD_ID, "textures/entity/horn.png");
    /** Blade length (blocks), from the elbow. */
    private static final double LENGTH = 0.72;
    /** Half the blade's width: half the forearm (2 px) + 2 px each side = 4 px. */
    private static final double HALF_WIDTH = 3.0 / 16.0 * 0.9375;
    private static final double THICK = 0.022;

    /** Head frame of Epic Fight's biped, found once: which local axis is up, which is forward (index 0..2, sign). */
    private static int headUp = -1, headUpSign = 1, headFwd = -1, headFwdSign = 1;

    private BladeRenderer() {}

    /** One frame of an entity's skeleton: where its joints are in the world. */
    private static final class Frame {
        final Armature armature;
        final Pose pose;
        final OpenMatrix4f model;
        final Vec3 base;

        Frame(Armature armature, Pose pose, OpenMatrix4f model, Vec3 base) {
            this.armature = armature;
            this.pose = pose;
            this.model = model;
            this.base = base;
        }

        Vec3 at(String joint, Vec3 local) {
            Joint j = armature.searchJointByName(joint);
            if (j == null) return null;
            OpenMatrix4f jt = armature.getBoundTransformFor(pose, j);
            return base.add(OpenMatrix4f.transform(model, OpenMatrix4f.transform(jt, local)));
        }
    }

    private static Frame frame(LivingEntity e, float partial) {
        try {
            LivingEntityPatch<?> patch = EpicFightCapabilities.getEntityPatch(e, LivingEntityPatch.class);
            if (patch == null || patch.getAnimator() == null || patch.getArmature() == null) return null;
            Pose pose = patch.getAnimator().getPose(partial);
            if (pose == null) return null;
            Vec3 base = new Vec3(Mth.lerp(partial, e.xo, e.getX()), Mth.lerp(partial, e.yo, e.getY()), Mth.lerp(partial, e.zo, e.getZ()));
            return new Frame(patch.getArmature(), pose, patch.getModelMatrix(partial), base);
        } catch (Throwable t) {
            return null;
        }
    }

    // ================================================================== blades
    /** {elbow, axis along the forearm (unit), width direction (unit), thickness direction (unit)} or null. */
    private static Vec3[] bladeFrame(Frame f, boolean right) {
        Vec3 elbow = f.at(right ? "Hand_R" : "Hand_L", Vec3.ZERO);
        Vec3 hand = f.at(right ? "Tool_R" : "Tool_L", Vec3.ZERO);
        Vec3 chest = f.at("Chest", Vec3.ZERO);
        if (elbow == null || hand == null || chest == null) return null;
        Vec3 a = hand.subtract(elbow);
        if (a.lengthSqr() < 1e-6) return null;
        a = a.normalize();
        // the blade's flat faces the side of the body: its edges stick out in front and behind the hanging arm,
        // above and below the arm held out
        Vec3 side = elbow.subtract(chest);
        side = side.subtract(a.scale(a.dot(side)));
        if (side.lengthSqr() < 1e-4) side = new Vec3(0, 1, 0).cross(a);
        if (side.lengthSqr() < 1e-6) side = new Vec3(1, 0, 0);
        side = side.normalize();
        Vec3 w = a.cross(side).normalize();
        // screenshots: the (w, side) pair came out rotated 90 degrees in Epic Fight's model space - swapped
        return new Vec3[]{elbow, a, side, w};
    }

    /** Where the tip of a blade is now (for the drips), or null. */
    public static Vec3 bladeTip(LivingEntity e, boolean right) {
        Frame f = frame(e, 1f);
        if (f == null) return null;
        Vec3[] b = bladeFrame(f, right);
        if (b == null) return null;
        return b[0].add(b[1].scale(LENGTH * BladeClient.blades(e, 1f)));
    }

    private static void blade(VertexConsumer vc, PoseStack.Pose ps, Vec3 cam, Vec3[] b, float ext, int light) {
        if (ext <= 0.01f) return;
        Vec3 o = b[0].subtract(cam), a = b[1], w = b[2], n = b[3];
        double len = LENGTH * ext;
        float v0 = 1f - ext;
        for (int face = -1; face <= 1; face += 2) {
            Vec3 off = n.scale(THICK * 0.5 * face);
            Vec3 p0 = o.add(off).add(w.scale(-HALF_WIDTH));
            Vec3 p1 = o.add(off).add(w.scale(HALF_WIDTH));
            Vec3 p2 = p1.add(a.scale(len));
            Vec3 p3 = p0.add(a.scale(len));
            Vec3 nn = n.scale(face);
            quad(vc, ps, p0, p1, p2, p3, 0f, v0, 1f, 1f, nn, light);
        }
        // the spine and the edge: thin strips so the blade is never invisible edge-on
        for (int edge = -1; edge <= 1; edge += 2) {
            Vec3 e0 = o.add(w.scale(HALF_WIDTH * 0.97 * edge));
            Vec3 q0 = e0.add(n.scale(-THICK * 0.5)), q1 = e0.add(n.scale(THICK * 0.5));
            Vec3 q2 = q1.add(a.scale(len * 0.9)), q3 = q0.add(a.scale(len * 0.9));
            quad(vc, ps, q0, q1, q2, q3, edge < 0 ? 0.02f : 0.96f, v0, edge < 0 ? 0.04f : 0.98f, v0 + (1f - v0) * 0.9f, w.scale(edge), light);
        }
    }

    // ================================================================== horns
    private static Vec3 axisDir(Frame f, int idx, int sign) {
        Vec3 o = f.at("Head", Vec3.ZERO);
        Vec3 unit = idx == 0 ? new Vec3(1, 0, 0) : idx == 1 ? new Vec3(0, 1, 0) : new Vec3(0, 0, 1);
        Vec3 p = f.at("Head", unit);
        if (o == null || p == null) return null;
        Vec3 d = p.subtract(o);
        return d.lengthSqr() < 1e-8 ? null : d.normalize().scale(sign);
    }

    /** Finds the head's up and forward local axes on an upright body facing yaw (done once). */
    private static void calibrate(LivingEntity e, Frame f) {
        float yaw = e.yHeadRot * Mth.DEG_TO_RAD;
        Vec3 fwd = new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw));
        Vec3 up = new Vec3(0, 1, 0);
        double bestUp = 0, bestFwd = 0;
        int u = -1, us = 1, fw = -1, fs = 1;
        Vec3[] ax = new Vec3[3];
        for (int i = 0; i < 3; i++) ax[i] = axisDir(f, i, 1);
        for (int i = 0; i < 3; i++) {
            if (ax[i] == null) return;
            double d = ax[i].dot(up);
            if (Math.abs(d) > bestUp) {
                bestUp = Math.abs(d);
                u = i;
                us = d >= 0 ? 1 : -1;
            }
        }
        for (int i = 0; i < 3; i++) {
            if (i == u) continue;
            double d = ax[i].dot(fwd);
            if (Math.abs(d) > bestFwd) {
                bestFwd = Math.abs(d);
                fw = i;
                fs = d >= 0 ? 1 : -1;
            }
        }
        if (bestUp > 0.9 && bestFwd > 0.85) {
            headUp = u;
            headUpSign = us;
            headFwd = fw;
            headFwdSign = fs;
            BGBlades.LOGGER.info("Blade demon: head axes up={}{} forward={}{}", us > 0 ? "+" : "-", "xyz".charAt(u), fs > 0 ? "+" : "-", "xyz".charAt(fw));
        }
    }

    private static void horns(VertexConsumer vc, PoseStack.Pose ps, Vec3 cam, Frame f, float ext, int light) {
        if (ext <= 0.01f || headUp < 0) return;
        Vec3 head = f.at("Head", Vec3.ZERO);
        Vec3 U = axisDir(f, headUp, headUpSign), F = axisDir(f, headFwd, headFwdSign);
        if (head == null || U == null || F == null) return;
        Vec3 R = F.cross(U).normalize();
        for (int side = -1; side <= 1; side += 2) {
            // base on the forehead, a little above the middle of the face, either side of the centre
            Vec3 base = head.add(U.scale(0.30)).add(F.scale(0.24)).add(R.scale(0.115 * side));
            int segs = 7;
            Vec3 prev = null;
            double prevR = 0;
            for (int k = 0; k <= segs; k++) {
                double s = ext * k / (double) segs;
                Vec3 p = base.add(U.scale(0.26 * s + 0.12 * s * s)).add(F.scale(0.12 * s - 0.30 * s * s)).add(R.scale(0.07 * s * side));
                double r = 0.052 * (1 - s / Math.max(ext, 1e-3) * 0.85) * (0.6 + 0.4 * ext);
                if (prev != null) tube(vc, ps, cam, prev, p, prevR, r, R, (k - 1) / (float) segs, k / (float) segs, light);
                prev = p;
                prevR = r;
            }
        }
    }

    /** A square tube segment from a (half-size ra) to b (half-size rb). */
    private static void tube(VertexConsumer vc, PoseStack.Pose ps, Vec3 cam, Vec3 a, Vec3 b, double ra, double rb, Vec3 ref, float v0, float v1, int light) {
        Vec3 t = b.subtract(a);
        if (t.lengthSqr() < 1e-8) return;
        t = t.normalize();
        Vec3 x = t.cross(ref);
        if (x.lengthSqr() < 1e-6) x = t.cross(new Vec3(0, 1, 0));
        x = x.normalize();
        Vec3 y = t.cross(x).normalize();
        Vec3[] da = {x.add(y), x.subtract(y), x.scale(-1).subtract(y), y.subtract(x)};
        a = a.subtract(cam);
        b = b.subtract(cam);
        for (int i = 0; i < 4; i++) {
            Vec3 c0 = da[i], c1 = da[(i + 1) % 4];
            Vec3 n = c0.add(c1).normalize();
            quad(vc, ps, a.add(c0.scale(ra)), a.add(c1.scale(ra)), b.add(c1.scale(rb)), b.add(c0.scale(rb)),
                    i * 0.25f, v0, i * 0.25f + 0.25f, v1, n, light);
        }
    }

    private static void quad(VertexConsumer vc, PoseStack.Pose ps, Vec3 p0, Vec3 p1, Vec3 p2, Vec3 p3,
                             float u0, float v0, float u1, float v1, Vec3 n, int light) {
        Matrix4f m = ps.pose();
        Matrix3f nm = ps.normal();
        vert(vc, m, nm, p0, u0, v0, n, light);
        vert(vc, m, nm, p1, u1, v0, n, light);
        vert(vc, m, nm, p2, u1, v1, n, light);
        vert(vc, m, nm, p3, u0, v1, n, light);
    }

    private static void vert(VertexConsumer vc, Matrix4f m, Matrix3f nm, Vec3 p, float u, float v, Vec3 n, int light) {
        vc.vertex(m, (float) p.x, (float) p.y, (float) p.z).color(255, 255, 255, 255).uv(u, v)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(nm, (float) n.x, (float) n.y, (float) n.z).endVertex();
    }

    // ================================================================== the frame
    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;
        float partial = event.getPartialTick();
        if (headUp < 0 && mc.player != null && mc.player.onGround() && !mc.player.isShiftKeyDown() && !mc.player.isSwimming()
                && !BladeClient.isTransformed(mc.player)) {
            Frame f = frame(mc.player, partial);
            if (f != null) calibrate(mc.player, f);
        }
        Camera camera = event.getCamera();
        Vec3 cam = camera.getPosition();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        PoseStack.Pose ps = event.getPoseStack().last();
        boolean drew = false;
        for (Entity ent : level.entitiesForRendering()) {
            if (!(ent instanceof LivingEntity e) || e.isInvisible()) continue;
            float blades = BladeClient.blades(e, partial), horns = BladeClient.horns(e, partial);
            if (blades <= 0.01f && horns <= 0.01f) continue;
            if (e == mc.player && !camera.isDetached()) continue; // first person: the body is not drawn
            if (e.distanceToSqr(cam) > 96 * 96) continue;
            Frame f = frame(e, partial);
            if (f == null) continue;
            int light = LevelRenderer.getLightColor(level, BlockPos.containing(e.getEyePosition(partial)));
            VertexConsumer vb = buffers.getBuffer(RenderType.entityCutoutNoCull(BLADE));
            for (boolean right : new boolean[]{true, false}) {
                Vec3[] b = bladeFrame(f, right);
                if (b != null) blade(vb, ps, cam, b, blades, light);
            }
            VertexConsumer vh = buffers.getBuffer(RenderType.entityCutoutNoCull(HORN));
            horns(vh, ps, cam, f, horns, light);
            drew = true;
        }
        if (drew) {
            buffers.endBatch(RenderType.entityCutoutNoCull(BLADE));
            buffers.endBatch(RenderType.entityCutoutNoCull(HORN));
        }
    }
}
