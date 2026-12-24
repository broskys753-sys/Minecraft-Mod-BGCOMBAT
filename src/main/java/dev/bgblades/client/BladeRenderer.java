package dev.bgblades.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.bgblades.BGBlades;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import yesman.epicfight.api.animation.Joint;
import yesman.epicfight.api.client.forgeevent.PatchedRenderersEvent;
import yesman.epicfight.api.model.Armature;
import yesman.epicfight.api.utils.math.OpenMatrix4f;
import yesman.epicfight.client.renderer.patched.entity.PatchedEntityRenderer;
import yesman.epicfight.client.renderer.patched.entity.PatchedLivingEntityRenderer;
import yesman.epicfight.client.renderer.patched.layer.PatchedLayer;
import yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch;

/**
 * A layer of Epic Fight's own player renderer: nothing is drawn, but the joints of the fighter are recorded exactly
 * as posed this frame, so that the effects follow his hands and feet (SeiranFx.recordJoints). Also hooks in the layer
 * of the stumps and regrowing limbs (LimbLayer) and holds the joint helpers it uses.
 * Everything is in Epic Fight's model space (1 unit = 16 px; +Y up, +X the body's right, -Z forward).
 */
public final class BladeRenderer {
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
                living.addCustomLayer(new FighterSkin.Layer()); // 0.114: the bodies of Seiran and Null (0.125) and their parts in relief
                FighterSkin.host = living;
                BGBlades.LOGGER.info("Fighter: layer attached to Epic Fight's player renderer");
            } else {
                BGBlades.LOGGER.warn("Fighter: no Epic Fight player renderer to attach to ({})", r);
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
                    living.addCustomLayer(new dev.bgblades.client.fx.GuardFx.Layer()); // the contour: of Null's parry (0.86), of whoever he pulls (0.88)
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

    // ================================================================== drawing
    private static void draw(LivingEntityPatch<?> patch, LivingEntity e, PoseStack poseStack, MultiBufferSource buffer,
                             int light, OpenMatrix4f[] poses, float partial) {
        if (e.isInvisible() || poses == null) return;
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
        // 0.136: the middle of his face, for the camera of the red variant of the second ability
        OpenMatrix4f face = dev.bgblades.client.fx.NullRedFx.playing(e) ? delta(am, poses, "Head") : null;
        if (face != null) {
            Vec3 mid = toWorld(model, base, OpenMatrix4f.transform(face, new Vec3(0, 1.62, -0.21)));
            dev.bgblades.client.fx.NullRedFx.face(e.getId(), mid, toWorld(model, base, OpenMatrix4f.transform(face, new Vec3(0, 1.62, -1.21))).subtract(mid).normalize());
        }
        // 0.96: his right eye, for the fire on it in Null's counter (model space: x = his right, -z = ahead; on his own head: FighterSkin.shape)
        OpenMatrix4f head = dev.bgblades.client.fx.NullCounterFx.wantsFace(e.getId()) ? delta(am, poses, "Head") : null;
        if (head == null) return;
        Vec3 eye = toWorld(model, base, OpenMatrix4f.transform(head, new Vec3(0.085, 1.69, -0.21)));
        dev.bgblades.client.fx.NullCounterFx.face(e.getId(), eye, toWorld(model, base, OpenMatrix4f.transform(head, new Vec3(0.085, 1.69, -1.21))).subtract(eye).normalize(),
                toWorld(model, base, OpenMatrix4f.transform(head, new Vec3(1.085, 1.69, -0.21))).subtract(eye).normalize());
    }

    /** Model space -> world: Epic Fight's model matrix, then its 180-degree turn, at the entity's position. */
    static Vec3 toWorld(OpenMatrix4f model, Vec3 base, Vec3 p) {
        Vec3 m = OpenMatrix4f.transform(model, p);
        return base.add(-m.x, m.y, -m.z);
    }

}
