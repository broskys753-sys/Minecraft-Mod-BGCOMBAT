package dev.bgblades.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.bgblades.BGBlades;
import dev.bgblades.animation.BGAnimations;
import dev.bgblades.client.animation.AnimationSystem;
import dev.bgblades.client.fx.IgrisFx;
import dev.bgblades.combat.CharacterType;
import dev.bgblades.combat.CombatAction;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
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
import yesman.epicfight.api.animation.types.LayerOffAnimation;
import yesman.epicfight.api.asset.AssetAccessor;
import yesman.epicfight.api.client.animation.ClientAnimator;
import yesman.epicfight.api.client.animation.Layer;
import yesman.epicfight.api.utils.math.OpenMatrix4f;
import yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * 0.145 (new shape in 0.148, the user's picture): Igris' greatsword (skins/igris_sword.bbmodel, made by tools/igrissword.py): always in his right fist. His own clips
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
    /** Its blade as it glows red (tools/igrissword.py). */
    private static final net.minecraft.resources.ResourceLocation HOT = new net.minecraft.resources.ResourceLocation(BGBlades.MOD_ID, "textures/entity/igris_sword_hot.png");
    private static final double CHANGE = 0.18; // seconds

    private static final CombatAction[] M1 = {CombatAction.IGRIS_M1_1, CombatAction.IGRIS_M1_2, CombatAction.IGRIS_M1_3, CombatAction.IGRIS_M1_4};

    private static final class Hold {
        double own = 1;
        long last;
    }

    private static final Map<LivingEntity, Hold> HOLDS = new WeakHashMap<>();

    private static Quaternionf way(double heading, double dip, double roll) {
        return new Quaternionf().rotateY((float) Math.toRadians(-heading)).rotateX((float) Math.toRadians(-dip)).rotateZ((float) Math.toRadians(-roll));
    }

    /** For the test run's log: 1 = the sword is where his own clip has it, 0 = it streams behind him. */
    static double own(LivingEntity e) {
        Hold h = HOLDS.get(e);
        return h == null ? 1 : h.own;
    }

    private static boolean own(LivingEntityPatch<?> patch) {
        ClientAnimator a = patch.getClientAnimator();
        if (a == null) return true;
        AssetAccessor<?> now = a.baseLayer.animationPlayer.getRealAnimation();
        boolean ground = now == BGAnimations.IGRIS_IDLE || now == BGAnimations.IGRIS_WALK || now == BGAnimations.IGRIS_RUN;
        boolean other = false;
        for (Layer l : a.getAllLayers()) {
            if (l == a.baseLayer || l.isOff()) continue;
            if (l.animationPlayer.getAnimation().get() instanceof LayerOffAnimation) continue; // (0.149: a clip that is over, fading out: it swung the sword behind him for a moment after every M1)
            AssetAccessor<?> over = l.animationPlayer.getRealAnimation();
            for (CombatAction m : M1) if (over == BGAnimations.get(m)) return true; // (0.147: his blows)
            other = true;
        }
        return !other && ground;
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

    /** A place on the blade: s = pixels from the pommel (55 = the point), in the space of the sword at rest. */
    public static Vec3 along(double s) {
        return new Vec3(GRIP.x, GRIP.y, GRIP.z - (s - 12.3) / 16);
    }

    /** 0.147: the red heat over the black blade: all of it (whole), its point alone (point); 0..1. */
    static void heat(Matrix4f place, PoseStack.Pose ps, MultiBufferSource buffer, float whole, float point) {
        if (whole <= 0.01f && point <= 0.01f) return;
        VertexConsumer vc = buffer.getBuffer(RenderType.entityTranslucentEmissive(HOT));
        Matrix4f m = new Matrix4f(ps.pose()).mul(place);
        Vector3f p = new Vector3f();
        for (FighterSkin.Side s : FighterSkin.sword()) {
            float most = 0;
            float[] a = new float[4];
            for (int i = 0; i < 4; i++) {
                float at = s.u()[i] * 64 - 0.5f; // (along the sword, pixels)
                a[i] = Math.max(whole, point * Mth.clamp((at - 43) / 5f, 0, 1));
                most = Math.max(most, a[i]);
            }
            if (most <= 0.01f) continue;
            for (int i = 0; i < 4; i++) {
                m.transformPosition(p.set((float) s.at()[i].x, (float) s.at()[i].y, (float) s.at()[i].z));
                vc.vertex(p.x, p.y, p.z).color(1f, 1f, 1f, a[i]).uv(s.u()[i], s.v()[i]).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(0xF000F0).normal(0, 1, 0).endVertex();
            }
        }
    }

    // ---- 0.147: the M1s before his own eyes: {tick, fist: right, up, ahead; the blade: degrees to the right, up, about its own length}
    // (never straight before his eyes: seen from there the trail would be a line)
    private static final float[] REST = {0.50f, -0.50f, 0.86f, -14, 24, -24}, F1 = {-0.12f, -0.56f, 0.85f, -72, -10, -60}, F2 = {0.60f, -0.44f, 0.80f, 78, 2, -100}, F3 = {-0.16f, -0.60f, 0.84f, -70, -18, -70};
    private static final float[][][] FIRST = {
            {f(0, REST), {3.4f, 0.62f, -0.06f, 0.78f, 34, 74, -30}, {5, 0.44f, -0.36f, 0.92f, -10, 16, -50}, f(6.6f, F1), f(10, F1), f(18, REST)},
            {f(0, F1), {2.2f, -0.20f, -0.50f, 0.80f, -84, 2, -90}, {4, 0.16f, -0.46f, 0.94f, 0, 4, -95}, f(6, F2), f(9, F2), f(17, REST)},
            {f(0, F2), {3.1f, 0.64f, -0.04f, 0.76f, 38, 78, -30}, {5, 0.44f, -0.36f, 0.92f, -10, 16, -50}, f(6.6f, F3), f(10, F3), f(18, REST)},
            {f(0, F3), {6.4f, 0.32f, 0.02f, 0.74f, 0, 112, 0}, {9, 0.30f, -0.34f, 0.96f, -7, 6, 0}, {10, 0.28f, -0.52f, 0.96f, -8, -14, 0}, {17, 0.28f, -0.52f, 0.96f, -8, -14, 0}, f(27, REST)}};

    /** The game's own arm, laid from below the picture to where the fist is (view space). */
    private static void arm(RenderHandEvent event, LocalPlayer p, Vector3f fist, boolean right) {
        if (!(Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(p) instanceof net.minecraft.client.renderer.entity.player.PlayerRenderer r)) return;
        float k = right ? 1 : -1;
        Vector3f way = new Vector3f(fist).sub(k * (right ? 0.78f : 0.62f), -1.05f, -0.20f).normalize();
        PoseStack ps = event.getPoseStack();
        ps.pushPose();
        ps.translate(fist.x, fist.y, fist.z);
        ps.mulPose(new Quaternionf().rotationTo(new Vector3f(0, 1, 0), way));
        ps.translate(k * 6 / 16f, -10.5f / 16f, 0); // (the middle of its fist)
        if (right) r.renderRightHand(ps, event.getMultiBufferSource(), event.getPackedLight(), p);
        else r.renderLeftHand(ps, event.getMultiBufferSource(), event.getPackedLight(), p);
        ps.popPose();
    }

    private static float[] f(float t, float[] at) {
        return new float[]{t, at[0], at[1], at[2], at[3], at[4], at[5]};
    }

    private static float[] first(CombatAction a, float t) {
        float[][] k = FIRST[a.comboIndex()];
        if (t >= k[k.length - 1][0]) return null;
        int i = 0;
        while (i < k.length - 2 && t > k[i + 1][0]) i++;
        float u = Mth.clamp((t - k[i][0]) / (k[i + 1][0] - k[i][0]), 0, 1);
        u = u * u * (3 - 2 * u);
        float[] out = new float[7];
        for (int j = 0; j < 7; j++) out[j] = Mth.lerp(u, k[i][j], k[i + 1][j]);
        return out;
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
        CombatAction now = AnimationSystem.current(p);
        float[] m1 = now != null && now.isIgrisM1() ? first(now, AnimationSystem.age(p) + event.getPartialTick()) : null;
        if (m1 != null) {
            ps.translate(m1[1], m1[2], -m1[3]);
            ps.mulPose(Axis.YP.rotationDegrees(-m1[4]));
            ps.mulPose(Axis.XP.rotationDegrees(m1[5]));
            ps.mulPose(Axis.ZP.rotationDegrees(m1[6]));
            ps.scale(0.62f, 0.62f, 0.62f);
            ps.translate(-GRIP.x, -GRIP.y, -GRIP.z);
            draw(new Matrix4f(), ps.last(), event.getMultiBufferSource().getBuffer(FighterSkin.swordLook()), new Vector4f(1, 1, 1, 1), OverlayTexture.NO_OVERLAY, event.getPackedLight());
            heat(new Matrix4f(), ps.last(), event.getMultiBufferSource(), IgrisFx.heat(p, event.getPartialTick()), IgrisFx.point(p, event.getPartialTick()));
            Matrix4f in = new Matrix4f(ps.last().pose());
            ps.popPose();
            if (!left) {
                // his hands go with it (both, for the fourth)
                event.setCanceled(true);
                arm(event, p, in.transformPosition(along(12.3).toVector3f()), true);
                float t = AnimationSystem.age(p) + event.getPartialTick();
                if (now == CombatAction.IGRIS_M1_4 && t > 3 && t < 21) arm(event, p, in.transformPosition(along(7.7).toVector3f()).add(0, -0.7f * Math.max(Mth.clamp((5 - t) / 2, 0, 1), Mth.clamp((t - 18) / 3, 0, 1)), 0), false);
            }
            IgrisFx.firstPerson(p, event.getPartialTick(), v -> new Vec3(in.transformPosition(v.toVector3f())), event.getMultiBufferSource());
            return;
        }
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
