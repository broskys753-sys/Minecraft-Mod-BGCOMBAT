package dev.bgblades.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.bgblades.BGBlades;
import dev.bgblades.client.fx.SlashFx;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import yesman.epicfight.api.animation.Joint;
import yesman.epicfight.api.client.forgeevent.PatchedRenderersEvent;
import yesman.epicfight.api.model.Armature;
import yesman.epicfight.api.utils.math.OpenMatrix4f;
import yesman.epicfight.client.renderer.patched.entity.PatchedEntityRenderer;
import yesman.epicfight.client.renderer.patched.entity.PatchedLivingEntityRenderer;
import yesman.epicfight.client.renderer.patched.layer.PatchedLayer;
import yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch;

/**
 * Draws the blade demon's blades and horns as a layer of Epic Fight's own player renderer, so they are built from
 * exactly the joint matrices the body mesh is skinned with this frame (same pose, same head look, same model
 * transform): they move with the arms and the head, never on their own.
 * <ul>
 *   <li>a black 3D blade through each forearm (hexagonal section: honed edges, bevels, flat), from a spike behind
 *   the elbow down past the hand to about the feet (arms hanging), half a pixel wider than the arm on each side,
 *   edges sticking out above and below the forearm;</li>
 *   <li>two demon horns out of the forehead, curving up and back.</li>
 * </ul>
 * Everything is in Epic Fight's model space (1 unit = 16 px; +Y up, +X the body's right, -Z forward).
 */
public final class BladeRenderer {
    private static final ResourceLocation BLADE = new ResourceLocation(BGBlades.MOD_ID, "textures/entity/blade.png");
    /** Blade length from the elbow forward, past the hand (model units; about the feet with the arm hanging). */
    static final double FRONT = 1.18;
    /** How far the blade spikes out behind the elbow (model units). */
    static final double TAIL = 0.34;
    /** Overall length, for the effects. */
    static final double LENGTH = FRONT;
    /** Half the blade's width: half the forearm (2 px) + 0.5 px each side. */
    private static final double HALF_WIDTH = 2.5 / 16.0;
    /** Half the blade's thickness at its flat (the bevels run from here out to the edges). */
    private static final double HALF_THICK = 0.042;

    private static final Vec3 UP0 = new Vec3(0, 1, 0);

    private BladeRenderer() {}

    /** Hooks the layer into Epic Fight's player renderer. */
    @Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class Registration {
        private Registration() {}

        @SuppressWarnings({"rawtypes", "unchecked"})
        @SubscribeEvent
        public static void onModify(PatchedRenderersEvent.Modify event) {
            PatchedEntityRenderer r = event.get(EntityType.PLAYER);
            if (r instanceof PatchedLivingEntityRenderer living) {
                living.addCustomLayer(new Layer());
                BGBlades.LOGGER.info("Blade demon: layer attached to Epic Fight's player renderer");
            } else {
                BGBlades.LOGGER.warn("Blade demon: no Epic Fight player renderer to attach the blades to ({})", r);
            }
            // stumps and regrowing limbs on every humanoid Epic Fight draws
            int n = 0;
            for (EntityType<?> type : net.minecraftforge.registries.ForgeRegistries.ENTITY_TYPES.getValues()) {
                PatchedEntityRenderer pr;
                try {
                    pr = event.get(type);
                } catch (Throwable t) {
                    continue;
                }
                if (pr instanceof PatchedLivingEntityRenderer living) {
                    living.addCustomLayer(new LimbLayer());
                    n++;
                }
            }
            BGBlades.LOGGER.info("Limbs: layer attached to {} Epic Fight renderers", n);
        }
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    static final class Layer extends PatchedLayer {
        @Override
        protected void renderLayer(LivingEntityPatch patch, LivingEntity e, RenderLayer vanilla, PoseStack poseStack,
                                   MultiBufferSource buffer, int light, OpenMatrix4f[] poses, float bob, float yRot,
                                   float xRot, float partialTicks) {
            try {
                draw(patch, e, poseStack, buffer, light, poses, partialTicks);
            } catch (Throwable t) {
                // never break the player's rendering
            }
        }
    }

    // ================================================================== joints (model space)
    static OpenMatrix4f jointMatrix(Armature armature, OpenMatrix4f[] poses, String name) {
        Joint j = armature.searchJointByName(name);
        if (j == null || j.getId() < 0 || j.getId() >= poses.length) return null;
        return poses[j.getId()];
    }

    /** The joint's rotation since the bind pose (current * inverse(bind)), for turning rest directions. */
    static OpenMatrix4f delta(Armature armature, OpenMatrix4f[] poses, String name) {
        Joint j = armature.searchJointByName(name);
        if (j == null || j.getId() < 0 || j.getId() >= poses.length) return null;
        return OpenMatrix4f.mul(poses[j.getId()], j.getToOrigin(), null);
    }

    static Vec3 pos(OpenMatrix4f m) {
        return OpenMatrix4f.transform(m, Vec3.ZERO);
    }

    static Vec3 dir(OpenMatrix4f m, Vec3 d) {
        Vec3 v = OpenMatrix4f.transform(m, d).subtract(OpenMatrix4f.transform(m, Vec3.ZERO));
        return v.lengthSqr() < 1e-10 ? null : v.normalize();
    }

    /** The body's right at rest, from the bind positions of the shoulders (+X for Epic Fight's biped). */
    static Vec3 restRight(Armature armature) {
        Joint r = armature.searchJointByName("Arm_R"), l = armature.searchJointByName("Arm_L");
        if (r != null && l != null) {
            Vec3 pr = pos(OpenMatrix4f.invert(r.getToOrigin(), null)), pl = pos(OpenMatrix4f.invert(l.getToOrigin(), null));
            Vec3 d = new Vec3(pr.x - pl.x, 0, pr.z - pl.z);
            if (d.lengthSqr() > 1e-6) return d.normalize();
        }
        return new Vec3(1, 0, 0);
    }

    // ================================================================== drawing
    private static void draw(LivingEntityPatch<?> patch, LivingEntity e, PoseStack poseStack, MultiBufferSource buffer,
                             int light, OpenMatrix4f[] poses, float partial) {
        if (e.isInvisible() || poses == null) return;
        if (ClientCharacters.isSeiran(e)) {
            // bare hands: nothing to draw on him - but his effects follow his limbs exactly as drawn this frame
            Armature am = patch.getArmature();
            if (am == null) return;
            OpenMatrix4f model = patch.getModelMatrix(partial);
            Vec3 base = new Vec3(Mth.lerp(partial, e.xo, e.getX()), Mth.lerp(partial, e.yo, e.getY()), Mth.lerp(partial, e.zo, e.getZ()));
            String[] names = {"Hand_R", "Tool_R", "Hand_L", "Tool_L", "Leg_R", "Leg_R", "Leg_L", "Leg_L", "Arm_R", "Arm_L"};
            Vec3[] pts = new Vec3[names.length];
            for (int i = 0; i < names.length; i++) {
                OpenMatrix4f m = jointMatrix(am, poses, names[i]);
                if (m == null) return;
                pts[i] = toWorld(model, base, OpenMatrix4f.transform(m, i == 5 || i == 7 ? new Vec3(0, -0.72, 0) : Vec3.ZERO));
            }
            dev.bgblades.client.fx.SeiranFx.recordJoints(e.getId(), pts);
            return;
        }
        if (ClientCharacters.isKryos(e)) {
            // Kryos: the chains round his forearms (the loose ends swinging), the ice cleavers when transformed
            Armature am = patch.getArmature();
            if (am != null) CleaverRenderer.draw(patch, e, poseStack, buffer, light, poses, partial, am);
            return;
        }
        if (ClientCharacters.isMalakor(e)) {
            // Malakor: no blades nor horns - his two kama, on his back or in his hands
            Armature am = patch.getArmature();
            if (am != null) KamaRenderer.draw(patch, e, poseStack, buffer, light, poses, partial, am);
            return;
        }
        // the dark wings (ability 4), out of his back
        if (ClientWings.isBusy(e) && patch.getArmature() != null) WingsRenderer.draw(patch, e, poseStack, buffer, light, poses, partial, patch.getArmature());
        // the counter draws the forehead blade into the head (and the final drives it out through a skull)
        float blades = BladeClient.blades(e, partial), horns = BladeClient.horns(e, partial) * ClientCounter.headBlade(e, partial);
        if (blades <= 0.01f && horns <= 0.01f) return;
        Armature armature = patch.getArmature();
        if (armature == null) return;
        // the hands, for the tendrils (ability 2)
        if (ClientTendrils.isBusy(e) || ClientSky.wantsHands(e) || ClientFlurry.isBusy(e)) {
            OpenMatrix4f model0 = patch.getModelMatrix(partial);
            Vec3 base0 = new Vec3(Mth.lerp(partial, e.xo, e.getX()), Mth.lerp(partial, e.yo, e.getY()), Mth.lerp(partial, e.zo, e.getZ()));
            for (boolean right : new boolean[]{true, false}) {
                OpenMatrix4f hm = jointMatrix(armature, poses, right ? "Tool_R" : "Tool_L");
                if (hm != null) ClientTendrils.recordHand(e, right, toWorld(model0, base0, pos(hm)));
            }
        }
        Vec3 right0 = restRight(armature);
        Vec3 fwd0 = UP0.cross(right0).normalize(); // -Z for the biped
        PoseStack.Pose ps = poseStack.last();

        if (blades > 0.01f) {
            VertexConsumer vb = buffer.getBuffer(RenderType.entityCutoutNoCull(BLADE));
            OpenMatrix4f model = patch.getModelMatrix(partial);
            Vec3 base = new Vec3(Mth.lerp(partial, e.xo, e.getX()), Mth.lerp(partial, e.yo, e.getY()), Mth.lerp(partial, e.zo, e.getZ()));
            for (boolean right : new boolean[]{true, false}) {
                // no blade where the forearm was cut off
                if (ClientLimbs.shownCut(e, right ? dev.bgblades.combat.LimbSystem.ARM_R : dev.bgblades.combat.LimbSystem.ARM_L, partial)
                        != dev.bgblades.combat.LimbSystem.INTACT) continue;
                Vec3[] b = bladeFrame(armature, poses, right, fwd0);
                if (b == null) continue;
                // the left blade drawn back into the forearm for the rush's final
                float ext = right ? blades * ClientCounter.rightBlade(e, partial) : blades * ClientRush.leftBlade(e, partial);
                if (ext <= 0.01f) continue;
                blade(vb, ps, b, ext, light);
                // the cutting part of the blade, for the trail of the swing (world space)
                Vec3 inner = b[0].add(b[1].scale(FRONT * 0.30 * ext)), outer = b[0].add(b[1].scale(FRONT * ext));
                SlashFx.sample(e, right, toWorld(model, base, inner), toWorld(model, base, outer), partial);
            }
        }
        Minecraft mc = Minecraft.getInstance();
        // hidden only from inside the head it grows from (the view entity, not always the player, in first person)
        boolean firstPerson = e == mc.getCameraEntity() && !mc.gameRenderer.getMainCamera().isDetached();
        if (horns > 0.01f && !firstPerson) {
            // a third blade, out of the forehead: the same blade as the forearms, growing forward and up
            Vec3[] hb = headBladeFrame(armature, poses, right0, fwd0);
            if (hb != null) blade(buffer.getBuffer(RenderType.entityCutoutNoCull(BLADE)), ps, hb, horns, light);
        }
    }

    /** {elbow, axis along the forearm, width direction (edges), thickness direction}, model space, or null. */
    private static Vec3[] bladeFrame(Armature armature, OpenMatrix4f[] poses, boolean right, Vec3 fwd0) {
        String fore = right ? "Hand_R" : "Hand_L";
        OpenMatrix4f em = jointMatrix(armature, poses, fore), hm = jointMatrix(armature, poses, right ? "Tool_R" : "Tool_L");
        OpenMatrix4f d = delta(armature, poses, fore);
        if (em == null || hm == null || d == null) return null;
        Vec3 elbow = pos(em), hand = pos(hm);
        Vec3 a = hand.subtract(elbow);
        if (a.lengthSqr() < 1e-8) return null;
        a = a.normalize();
        // the edges point where the forearm's front pointed at rest: front/back with the arm hanging, up/down
        // with the arm held out - turned by the forearm's own rotation, so they twist with it
        Vec3 w = dir(d, fwd0);
        if (w == null) return null;
        w = w.subtract(a.scale(a.dot(w)));
        if (w.lengthSqr() < 1e-6) return null;
        w = w.normalize();
        Vec3 n = a.cross(w).normalize();
        return new Vec3[]{elbow, a, w, n};
    }

    /** Cross-section of the blade (w = across to the edges, n = thickness): a flat hexagon - two honed edges, bevels, a flat face. */
    private static final double[][] SECTION = {{1, 0}, {0.5, 1}, {-0.5, 1}, {-1, 0}, {-0.5, -1}, {0.5, -1}};
    /**
     * Stations along the forearm axis from the elbow: {distance (model units), width (0..1 of the full blade),
     * thickness scale, anchored}. Anchored stations keep the back edge (-w) straight and narrow from the front edge
     * only - the old blade's tanto tip: the front edge steps in a little along the blade, then a steep clip runs
     * down to a point on the straight back edge. The spike behind the elbow is symmetric.
     */
    private static final double[][] STATIONS = {
            {-TAIL, 0, 0, 0},
            {-TAIL + 0.07, 0.55, 0.6, 0},
            {-TAIL + 0.16, 1, 1, 0},
            {FRONT * 0.40, 1, 1, 1},
            {FRONT * 0.56, 15 / 16.0, 1, 1},
            {FRONT * 0.73, 14 / 16.0, 1, 1},
            {FRONT * 0.88, 13 / 16.0, 0.95, 1},
            {FRONT * 0.92, 9 / 16.0, 0.8, 1},
            {FRONT * 0.955, 5 / 16.0, 0.6, 1},
            {FRONT * 0.985, 2 / 16.0, 0.35, 1},
            {FRONT, 0, 0.1, 1},
    };

    /** A real 3D blade along the forearm: faceted hexagonal section, shaded by the light like the body. */
    private static void blade(VertexConsumer vc, PoseStack.Pose ps, Vec3[] b, float ext, int light) {
        Vec3 o = b[0], a = b[1], w = b[2], n = b[3];
        int m = SECTION.length;
        double span = TAIL + FRONT;
        for (int i = 0; i + 1 < STATIONS.length; i++) {
            double[] s0 = STATIONS[i], s1 = STATIONS[i + 1];
            Vec3 c0 = o.add(a.scale(s0[0] * ext)), c1 = o.add(a.scale(s1[0] * ext));
            float v0 = (float) ((s0[0] + TAIL) / span), v1 = (float) ((s1[0] + TAIL) / span);
            for (int k = 0; k < m; k++) {
                double[] pa = SECTION[k], pb = SECTION[(k + 1) % m];
                Vec3 a0 = sect(c0, w, n, s0, pa), b0 = sect(c0, w, n, s0, pb);
                Vec3 b1 = sect(c1, w, n, s1, pb), a1 = sect(c1, w, n, s1, pa);
                // outward normal of this facet in the section plane
                double hw = HALF_WIDTH * Math.max(0.1, (s0[1] + s1[1]) * 0.5), ht = HALF_THICK * Math.max(0.1, (s0[2] + s1[2]) * 0.5);
                double ew = (pb[0] - pa[0]) * hw, en = (pb[1] - pa[1]) * ht;
                double nw = en, nn = -ew;
                if (nw * (pa[0] + pb[0]) + nn * (pa[1] + pb[1]) < 0) {
                    nw = -nw;
                    nn = -nn;
                }
                Vec3 nrm = w.scale(nw).add(n.scale(nn)).normalize();
                float ua = (float) ((1 - pa[0]) * 0.5), ub = (float) ((1 - pb[0]) * 0.5);
                quadUv(vc, ps, a0, b0, b1, a1, ua, ub, v0, v1, nrm, light);
            }
        }
    }

    /**
     * The same blade standing anywhere (the garden of blades): its foot at base (camera-relative), along axis, its
     * edges across w, scaled by size; grown out to ext (0..1). The part behind the foot sinks into the ground.
     */
    public static void spike(PoseStack poseStack, MultiBufferSource buffer, Vec3 base, Vec3 axis, Vec3 w, float size, float ext, int light) {
        if (ext <= 0.01f) return;
        Vec3 a = axis.normalize();
        Vec3 ww = w.subtract(a.scale(w.dot(a)));
        if (ww.lengthSqr() < 1e-6) return;
        ww = ww.normalize();
        Vec3 n = a.cross(ww).normalize();
        poseStack.pushPose();
        poseStack.translate(base.x, base.y, base.z);
        poseStack.scale(size, size, size);
        blade(buffer.getBuffer(RenderType.entityCutoutNoCull(BLADE)), poseStack.last(), new Vec3[]{Vec3.ZERO, a, ww, n}, ext, light);
        poseStack.popPose();
    }

    /** A section point at a station: width scale st[1], thickness st[2], back edge held at -w when anchored. */
    private static Vec3 sect(Vec3 c, Vec3 w, Vec3 n, double[] st, double[] p) {
        double half = HALF_WIDTH * st[1];
        double centre = st[3] > 0 ? -HALF_WIDTH + half : 0;
        return c.add(w.scale(centre + p[0] * half)).add(n.scale(p[1] * HALF_THICK * st[2]));
    }

    private static void quadUv(VertexConsumer vc, PoseStack.Pose ps, Vec3 p0, Vec3 p1, Vec3 p2, Vec3 p3,
                               float ua, float ub, float v0, float v1, Vec3 n, int light) {
        Matrix4f m = ps.pose();
        Matrix3f nm = ps.normal();
        vert(vc, m, nm, p0, ua, v0, n, light);
        vert(vc, m, nm, p1, ub, v0, n, light);
        vert(vc, m, nm, p2, ub, v1, n, light);
        vert(vc, m, nm, p3, ua, v1, n, light);
    }

    /**
     * The forehead blade, in the same frame as the forearm blades: the base sits in the middle of the forehead (the
     * head is 0.5 tall, its face 0.25 in front of the neck), the edges turn with the head, and the blade points forward
     * and a little up. {base, axis, across-the-edges, thickness}, or null.
     */
    private static Vec3[] headBladeFrame(Armature armature, OpenMatrix4f[] poses, Vec3 right0, Vec3 fwd0) {
        OpenMatrix4f hm = jointMatrix(armature, poses, "Head"), d = delta(armature, poses, "Head");
        if (hm == null || d == null) return null;
        Vec3 head = pos(hm);
        Vec3 U = dir(d, UP0), F = dir(d, fwd0), R = dir(d, right0);
        if (U == null || F == null || R == null) return null;
        Vec3 base = head.add(U.scale(0.33)).add(F.scale(0.235));
        Vec3 a = F.scale(0.88).add(U.scale(0.42)).normalize();
        Vec3 w = R.subtract(a.scale(a.dot(R)));
        if (w.lengthSqr() < 1e-6) return null;
        w = w.normalize();
        Vec3 n = a.cross(w).normalize();
        // turned about its own axis: its edges up and down, a fin out of the forehead - a quarter to the right, then
        // half a turn to the left (seen from behind: what was its right side now points up)
        return new Vec3[]{base, a, n, w.scale(-1)};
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

    /** Model space -> world: Epic Fight's model matrix, then its 180-degree turn, at the entity's position. */
    static Vec3 toWorld(OpenMatrix4f model, Vec3 base, Vec3 p) {
        Vec3 m = OpenMatrix4f.transform(model, p);
        return base.add(-m.x, m.y, -m.z);
    }

    // ================================================================== for the effects (world space)
    /** Where the tip of a blade is now (for the drips), or null. */
    public static Vec3 bladeTip(LivingEntity e, boolean right) {
        Vec3 elbow = ClientFxJoints.joint(e, right ? "Hand_R" : "Hand_L");
        Vec3 hand = ClientFxJoints.joint(e, right ? "Tool_R" : "Tool_L");
        if (elbow == null || hand == null) return null;
        Vec3 a = hand.subtract(elbow);
        if (a.lengthSqr() < 1e-8) return null;
        return elbow.add(a.normalize().scale(LENGTH * 0.9375 * BladeClient.blades(e, 1f)));
    }
}
