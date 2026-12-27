package dev.bgblades.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.bgblades.BGBlades;
import dev.bgblades.combat.LimbSystem;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import yesman.epicfight.api.animation.Joint;
import yesman.epicfight.api.model.Armature;
import yesman.epicfight.api.utils.math.OpenMatrix4f;
import yesman.epicfight.client.renderer.patched.layer.PatchedLayer;
import yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch;

/**
 * Drawn on every humanoid Epic Fight renders: the stumps where limbs were cut (raw flesh and bone), and the limbs
 * growing back during a regeneration - red muscle fibres reaching out of the stump, then a pale bare limb
 * fading into the real one. Built from the body's own joints (as they were before the cut limbs were hidden),
 * so everything follows the animation.
 * Model space: 1 unit = 16 px, +Y up, +X the body's right, -Z forward; the rest pose has the arms hanging.
 */
@SuppressWarnings({"rawtypes", "unchecked"})
public final class LimbLayer extends PatchedLayer {
    private static final ResourceLocation CAP = new ResourceLocation(BGBlades.MOD_ID, "textures/entity/flesh_cap.png");
    private static final ResourceLocation MUSCLE = new ResourceLocation(BGBlades.MOD_ID, "textures/entity/muscle.png");
    private static final ResourceLocation PALE = new ResourceLocation(BGBlades.MOD_ID, "textures/entity/pale_skin.png");

    @Override
    protected void renderLayer(LivingEntityPatch patch, LivingEntity e, RenderLayer vanilla, PoseStack poseStack, MultiBufferSource buffer,
                               int light, OpenMatrix4f[] poses, float bob, float yRot, float xRot, float partial) {
        try {
            if (dev.bgblades.client.fx.LegsOnly.of(e)) {
                if (!e.isInvisible()) open(patch.getArmature(), poses, poseStack.last(), buffer, light);
                return;
            }
            ClientLimbs.View v = ClientLimbs.view(e);
            if (v == null || e.isInvisible()) return;
            OpenMatrix4f[] orig = ClientLimbs.originalPoses(e);
            if (orig == null) orig = poses;
            draw(patch.getArmature(), orig, e, v, poseStack.last(), buffer, light, partial);
        } catch (Throwable t) {
            // never break the entity's rendering
        }
    }

    /** 0.190: only the legs are left: the raw ends of the thighs. */
    private static void open(Armature a, OpenMatrix4f[] poses, PoseStack.Pose ps, MultiBufferSource buffer, int light) {
        VertexConsumer vc = buffer.getBuffer(RenderType.entityCutoutNoCull(CAP));
        for (String leg : new String[]{"Thigh_R", "Thigh_L"}) {
            OpenMatrix4f d = delta(a, poses, leg);
            Joint j = a.searchJointByName(leg);
            if (d == null || j == null) continue;
            double x = Math.signum(OpenMatrix4f.transform(OpenMatrix4f.invert(j.getToOrigin(), null), Vec3.ZERO).x) * 0.12;
            cap(vc, ps, pt(d, x, 0.755, 0), dir(d, 1, 0, 0).scale(0.115), dir(d, 0, 0, 1).scale(0.12), dir(d, 0, 1, 0), light);
        }
    }

    private static OpenMatrix4f delta(Armature a, OpenMatrix4f[] poses, String name) {
        Joint j = a.searchJointByName(name);
        if (j == null || j.getId() < 0 || j.getId() >= poses.length || poses[j.getId()] == null) return null;
        return OpenMatrix4f.mul(poses[j.getId()], j.getToOrigin(), null);
    }

    /** +1 if the body's right is +X in the bind pose (Epic Fight's biped), from where the right arm sits. */
    private static double rightSign(Armature a) {
        Joint r = a.searchJointByName("Arm_R");
        if (r == null) return 1;
        Vec3 p = OpenMatrix4f.transform(OpenMatrix4f.invert(r.getToOrigin(), null), Vec3.ZERO);
        return p.x < 0 ? -1 : 1;
    }

    private static Vec3 pt(OpenMatrix4f d, double x, double y, double z) {
        return OpenMatrix4f.transform(d, new Vec3(x, y, z));
    }

    private static Vec3 dir(OpenMatrix4f d, double x, double y, double z) {
        return OpenMatrix4f.transform(d, new Vec3(x, y, z)).subtract(OpenMatrix4f.transform(d, Vec3.ZERO)).normalize();
    }

    private static void draw(Armature a, OpenMatrix4f[] poses, LivingEntity e, ClientLimbs.View v, PoseStack.Pose ps,
                             MultiBufferSource buffer, int light, float partial) {
        double rightSign = rightSign(a);
        for (int limb = 0; limb < 4; limb++) {
            float p = ClientLimbs.regenProgress(e, limb, partial);
            boolean arm = limb < 2;
            double side = ((limb % 2 == 0) ? 1 : -1) * rightSign;
            String up = arm ? (side > 0 ? "Arm_R" : "Arm_L") : (side > 0 ? "Thigh_R" : "Thigh_L");
            String low = arm ? (side > 0 ? "Hand_R" : "Hand_L") : (side > 0 ? "Leg_R" : "Leg_L");
            OpenMatrix4f dUp = delta(a, poses, up), dLow = delta(a, poses, low);
            if (dUp == null || dLow == null) continue;
            double x = arm ? 0.375 * side : 0.125 * side;
            double top = arm ? 1.5 : 0.75, joint = arm ? 1.125 : 0.375, end = arm ? 0.731 : 0.0;
            double half = 0.125;

            // ---- regeneration: the missing part growing back
            if (p >= 0 && p < ClientLimbs.PALE_END && v.regrow[limb] != LimbSystem.INTACT) {
                boolean whole = v.regrow[limb] == LimbSystem.GONE;
                if (p < ClientLimbs.MUSCLE_END) {
                    float q = p / ClientLimbs.MUSCLE_END;
                    VertexConsumer vc = buffer.getBuffer(RenderType.entityCutoutNoCull(MUSCLE));
                    float t = e.tickCount + partial;
                    if (whole) {
                        float qu = Math.min(1f, q * 2f), ql = Math.max(0f, q * 2f - 1f);
                        growing(vc, ps, dUp, x, top, joint, qu, half * 0.95, t, light);
                        if (ql > 0) growing(vc, ps, dLow, x, joint, end, ql, half * 0.95, t + 7, light);
                    } else {
                        growing(vc, ps, dLow, x, joint, end, q, half * 0.95, t, light);
                    }
                } else {
                    float k = (p - ClientLimbs.MUSCLE_END) / (ClientLimbs.PALE_END - ClientLimbs.MUSCLE_END);
                    float alpha = 1f - k;
                    VertexConsumer vc = buffer.getBuffer(RenderType.entityTranslucent(PALE));
                    if (whole) box(vc, ps, dUp, x, top, joint, half * 1.04, light, alpha, 0f, 1f);
                    box(vc, ps, dLow, x, joint, end, half * 1.04, light, alpha, 0f, 1f);
                }
            }

            // ---- the stump of a cut limb
            byte shown = ClientLimbs.shownCut(e, limb, partial);
            if (shown == LimbSystem.INTACT) continue;
            VertexConsumer vc = buffer.getBuffer(RenderType.entityCutoutNoCull(CAP));
            if (shown == LimbSystem.HALF) {
                // at the elbow / knee: the end of the upper part
                Vec3 c = pt(dUp, x, joint + 0.002, 0);
                cap(vc, ps, c, dir(dUp, 1, 0, 0).scale(half), dir(dUp, 0, 0, 1).scale(half), dir(dUp, 0, -1, 0), light);
            } else if (arm) {
                // whole arm: an open wound on the side of the chest
                OpenMatrix4f dChest = delta(a, poses, "Chest");
                if (dChest == null) continue;
                Vec3 c = pt(dChest, 0.252 * side, 1.32, 0);
                cap(vc, ps, c, dir(dChest, 0, 0, 1).scale(0.125), dir(dChest, 0, 1, 0).scale(0.17), dir(dChest, side, 0, 0), light);
            } else {
                // whole leg: under the hip
                OpenMatrix4f dRoot = delta(a, poses, "Root");
                if (dRoot == null) continue;
                Vec3 c = pt(dRoot, x, 0.748, 0);
                cap(vc, ps, c, dir(dRoot, 1, 0, 0).scale(half), dir(dRoot, 0, 0, 1).scale(half), dir(dRoot, 0, -1, 0), light);
            }
        }
    }

    /** Red muscle growing from y0 towards y1 (rest coordinates of that part): a thick bundle and loose fibres ahead. */
    private static void growing(VertexConsumer vc, PoseStack.Pose ps, OpenMatrix4f d, double x, double y0, double y1, float q,
                                double half, float t, int light) {
        if (q <= 0.01f) return;
        double yEnd = y0 + (y1 - y0) * q;
        // the bundle, a little thinner at its growing end
        box(vc, ps, d, x, y0, yEnd, half * (0.75 + 0.25 * q), light, 1f, 0f, q);
        // fibres reaching out ahead of it, writhing
        for (int i = 0; i < 4; i++) {
            double ang = i * Math.PI / 2 + t * 0.2;
            double ox = Math.cos(ang) * half * 0.55, oz = Math.sin(ang) * half * 0.55;
            double reach = (y1 - y0) * 0.12 * (0.6 + 0.4 * Math.sin(t * 0.5 + i));
            double ya = yEnd - (y1 - y0) * 0.1, yb = Math.max(Math.min(y0, y1), Math.min(Math.max(y0, y1), yEnd + reach));
            Vec3 a = pt(d, x + ox, ya, oz), b = pt(d, x + ox * 1.6, yb, oz * 1.6);
            strand(vc, ps, a, b, dir(d, 1, 0, 0), dir(d, 0, 0, 1), 0.018, light);
        }
    }

    /** A box from rest height y0 to y1 at x (half-width half), in the frame of one joint. */
    private static void box(VertexConsumer vc, PoseStack.Pose ps, OpenMatrix4f d, double x, double y0, double y1, double half,
                            int light, float alpha, float v0, float v1) {
        Vec3 ax = dir(d, 1, 0, 0).scale(half), az = dir(d, 0, 0, 1).scale(half);
        Vec3 a = pt(d, x, y0, 0), b = pt(d, x, y1, 0);
        Vec3[] c = {ax.add(az), ax.subtract(az), ax.scale(-1).subtract(az), az.subtract(ax)};
        for (int i = 0; i < 4; i++) {
            Vec3 c0 = c[i], c1 = c[(i + 1) % 4];
            Vec3 n = c0.add(c1).normalize();
            quad(vc, ps, a.add(c0), a.add(c1), b.add(c1), b.add(c0), i * 0.25f, v0, i * 0.25f + 0.25f, v1, n, light, alpha);
        }
        Vec3 nb = b.subtract(a).normalize();
        quad(vc, ps, b.add(c[0]), b.add(c[1]), b.add(c[2]), b.add(c[3]), 0f, v1 * 0.9f, 1f, v1, nb, light, alpha);
    }

    private static void strand(VertexConsumer vc, PoseStack.Pose ps, Vec3 a, Vec3 b, Vec3 ax, Vec3 az, double r, int light) {
        Vec3 x = ax.scale(r), z = az.scale(r);
        quad(vc, ps, a.add(x), a.subtract(x), b.subtract(x), b.add(x), 0.4f, 0f, 0.6f, 1f, az, light, 1f);
        quad(vc, ps, a.add(z), a.subtract(z), b.subtract(z), b.add(z), 0.4f, 0f, 0.6f, 1f, ax, light, 1f);
    }

    /** The raw end of a cut: a square of flesh and bone at c, spanned by u and v, facing n. */
    private static void cap(VertexConsumer vc, PoseStack.Pose ps, Vec3 c, Vec3 u, Vec3 v, Vec3 n, int light) {
        quad(vc, ps, c.subtract(u).subtract(v), c.add(u).subtract(v), c.add(u).add(v), c.subtract(u).add(v), 0f, 0f, 1f, 1f, n, light, 1f);
    }

    private static void quad(VertexConsumer vc, PoseStack.Pose ps, Vec3 p0, Vec3 p1, Vec3 p2, Vec3 p3,
                             float u0, float v0, float u1, float v1, Vec3 n, int light, float alpha) {
        Matrix4f m = ps.pose();
        Matrix3f nm = ps.normal();
        vert(vc, m, nm, p0, u0, v0, n, light, alpha);
        vert(vc, m, nm, p1, u1, v0, n, light, alpha);
        vert(vc, m, nm, p2, u1, v1, n, light, alpha);
        vert(vc, m, nm, p3, u0, v1, n, light, alpha);
    }

    private static void vert(VertexConsumer vc, Matrix4f m, Matrix3f nm, Vec3 p, float u, float v, Vec3 n, int light, float alpha) {
        vc.vertex(m, (float) p.x, (float) p.y, (float) p.z).color(1f, 1f, 1f, alpha).uv(u, v)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(nm, (float) n.x, (float) n.y, (float) n.z).endVertex();
    }
}
