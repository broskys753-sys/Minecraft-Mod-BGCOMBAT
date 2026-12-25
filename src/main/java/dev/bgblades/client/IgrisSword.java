package dev.bgblades.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.bgblades.BGBlades;
import dev.bgblades.animation.BGAnimations;
import dev.bgblades.combat.CharacterType;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector4f;
import yesman.epicfight.api.asset.AssetAccessor;
import yesman.epicfight.api.client.animation.ClientAnimator;
import yesman.epicfight.api.client.animation.Layer;
import yesman.epicfight.api.utils.math.OpenMatrix4f;
import yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * 0.145: Igris' greatsword (skins/igris_sword.bbmodel, made by tools/igrissword.py): always in his right fist. His own clips
 * (tools/efanim/anims_igris.py: standing, walking, running) say through Tool_R which way it points; under every other clip (a dash,
 * a jump, a blow taken: made for empty hands) it streams behind him on his right, and it goes from the one to the other smoothly.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, value = Dist.CLIENT)
public final class IgrisSword {
    private IgrisSword() {}

    /** Where the fist holds it, at rest (tools/igrissword.py: GRIP). */
    private static final Vec3 GRIP = new Vec3(4.95 / 16, 12.55 / 16, 0);
    /** Under the clips that know nothing of it: degrees from ahead to his right, below the horizon, about its own length. */
    private static final Quaternionf BEHIND = way(158, 9, 10);
    private static final double CHANGE = 0.18; // seconds

    private static final class Hold {
        double own = 1;
        long last;
    }

    private static final Map<LivingEntity, Hold> HOLDS = new WeakHashMap<>();

    private static Quaternionf way(double heading, double dip, double roll) {
        return new Quaternionf().rotateY((float) Math.toRadians(-heading)).rotateX((float) Math.toRadians(-dip)).rotateZ((float) Math.toRadians(-roll));
    }

    private static boolean own(LivingEntityPatch<?> patch) {
        ClientAnimator a = patch.getClientAnimator();
        if (a == null) return true;
        AssetAccessor<?> now = a.baseLayer.animationPlayer.getRealAnimation();
        if (now != BGAnimations.IGRIS_IDLE && now != BGAnimations.IGRIS_WALK && now != BGAnimations.IGRIS_RUN) return false;
        for (Layer l : a.getAllLayers()) if (l != a.baseLayer && !l.isOff()) return false;
        return true;
    }

    private static Vec3 axis(OpenMatrix4f m, double x, double y, double z) {
        return OpenMatrix4f.transform(m, new Vec3(x, y, z)).subtract(OpenMatrix4f.transform(m, Vec3.ZERO));
    }

    private static Quaternionf turn(OpenMatrix4f m) {
        return new Quaternionf().setFromUnnormalized(new Matrix3f(axis(m, 1, 0, 0).toVector3f(), axis(m, 0, 1, 0).toVector3f(), axis(m, 0, 0, 1).toVector3f()));
    }

    /** From the sword at rest to where it is in this picture (model space); null = no hand to hold it. root, hand, tool: what each joint has done since the rest. */
    static Matrix4f place(LivingEntity e, LivingEntityPatch<?> patch, OpenMatrix4f root, OpenMatrix4f hand, OpenMatrix4f tool) {
        if (root == null || hand == null || tool == null) return null;
        float size = (float) axis(hand, 1, 0, 0).length();
        if (size < 0.01 || axis(tool, 1, 0, 0).length() < 0.01) return null; // (an arm that has been cut off)
        Hold h = HOLDS.computeIfAbsent(e, k -> new Hold());
        long t = Util.getNanos();
        double dt = Math.min(0.1, (t - h.last) / 1e9);
        h.last = t;
        h.own = Mth.clamp(h.own + (own(patch) ? dt : -dt) / CHANGE, 0, 1);
        float k = (float) (h.own * h.own * (3 - 2 * h.own));
        Quaternionf q = k >= 1 ? turn(tool) : turn(root).mul(BEHIND).slerp(turn(tool), k);
        Vector3f at = OpenMatrix4f.transform(hand, GRIP).toVector3f();
        return new Matrix4f().translation(at).rotate(q).scale(size).translate((float) -GRIP.x, (float) -GRIP.y, (float) -GRIP.z);
    }

    static void draw(Matrix4f place, PoseStack.Pose ps, VertexConsumer vc, Vector4f tint, int overlay, int light) {
        Matrix4f m = new Matrix4f(ps.pose()).mul(place);
        Matrix3f n = new Matrix3f(ps.normal()).mul(new Matrix3f(place));
        Vector3f p = new Vector3f(), f = new Vector3f();
        for (FighterSkin.Side s : FighterSkin.sword()) {
            n.transform(f.set((float) s.normal().x, (float) s.normal().y, (float) s.normal().z)).normalize();
            for (int i = 0; i < 4; i++) {
                m.transformPosition(p.set((float) s.at()[i].x, (float) s.at()[i].y, (float) s.at()[i].z));
                vc.vertex(p.x, p.y, p.z).color(tint.x, tint.y, tint.z, tint.w).uv(s.u()[i], s.v()[i]).overlayCoords(overlay).uv2(light).normal(f.x, f.y, f.z).endVertex();
            }
        }
    }

    /** First person: in the bare fist of the game's own arm, the blade rising across the right of the picture. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onHand(RenderHandEvent event) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null || event.getHand() != InteractionHand.MAIN_HAND || !event.getItemStack().isEmpty() || p.isInvisible() || p.isScoping() || ClientCharacters.of(p) != CharacterType.IGRIS) return;
        boolean left = p.getMainArm() == HumanoidArm.LEFT;
        float swing = event.getSwingProgress(), a = Mth.sin(Mth.sqrt(swing) * Mth.PI), b = Mth.sin(swing * swing * Mth.PI);
        PoseStack ps = event.getPoseStack();
        ps.pushPose();
        if (left) ps.scale(-1, 1, 1);
        ps.translate(0.50 - 0.30 * a, -0.50 - event.getEquipProgress() * 0.6 + 0.10 * a, -0.86 - 0.15 * b);
        ps.mulPose(Axis.YP.rotationDegrees(14 + 30 * a));
        ps.mulPose(Axis.XP.rotationDegrees(24 - 40 * a));
        ps.mulPose(Axis.ZP.rotationDegrees(-24));
        ps.scale(0.62f, 0.62f, 0.62f);
        ps.translate(-GRIP.x, -GRIP.y, -GRIP.z);
        MultiBufferSource buffer = event.getMultiBufferSource();
        draw(new Matrix4f(), ps.last(), buffer.getBuffer(FighterSkin.swordLook()), new Vector4f(1, 1, 1, 1), OverlayTexture.NO_OVERLAY, event.getPackedLight());
        ps.popPose();
    }
}
