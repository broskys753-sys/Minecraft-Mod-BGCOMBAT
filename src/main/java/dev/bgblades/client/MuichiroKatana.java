package dev.bgblades.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.bgblades.BGBlades;
import dev.bgblades.combat.CharacterType;
import net.minecraft.Util;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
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
import yesman.epicfight.api.utils.math.OpenMatrix4f;
import yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch;

import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.UnaryOperator;

/**
 * 0.171: Muichiro's katana (skins/muichiro_katana.bbmodel, made by tools/muichirokatana.py), sheathed at his left hip: the scabbard follows his
 * pelvis, the sword is in it. They are two pieces of one model: in his M1s (0.173), the cut of his dash and his parry (0.174) the sword alone goes to his hand and comes back (place).
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, value = Dist.CLIENT)
public final class MuichiroKatana {
    private MuichiroKatana() {}

    /** Where the right fist holds it, at rest; from there to the guard (tools/efanim/anims_muichiro_m1.py: GRIP); how long the sword takes home when a blow of his is broken off (seconds). */
    private static final Vec3 FIST = new Vec3(4.95 / 16, 12.55 / 16, 0);
    private static final float GRIP = 2.4f / 16;
    private static final double HOME = 0.18;

    private static final class Hold {
        double hip = 1;
        long last;
        float out;
    }

    private static final Map<LivingEntity, Hold> HOLDS = new WeakHashMap<>();
    private static String log = "";

    private static Vec3 axis(OpenMatrix4f m, double x, double y, double z) {
        return OpenMatrix4f.transform(m, new Vec3(x, y, z)).subtract(OpenMatrix4f.transform(m, Vec3.ZERO));
    }

    /** 0.173: where the sword is in this picture (model space): in its scabbard, on its way out of it or back, in his fist. */
    static Matrix4f place(LivingEntity e, LivingEntityPatch<?> patch, OpenMatrix4f root, OpenMatrix4f hand, OpenMatrix4f tool, Matrix4f hip, float partial) {
        Hold h = HOLDS.computeIfAbsent(e, k -> new Hold());
        long t = Util.getNanos();
        double dt = Math.min(0.1, (t - h.last) / 1e9);
        h.last = t;
        MuichiroBlade.Now n = MuichiroBlade.now(patch, partial);
        if (n != null) {
            float[] s = MuichiroBlade.sheathed(n);
            // (0.174: it is out already: the parry does not begin in the scabbard again; and it never jumps back there)
            double to = n.action() == dev.bgblades.combat.CombatAction.MUICHIRO_BLOCK_START ? Math.min(h.hip, s[0]) : s[0];
            h.out = to > h.hip + dt * 14 ? h.out : s[1];
            h.hip = Math.min(to, h.hip + dt * 14);
        } else {
            h.hip = Math.min(1, h.hip + dt / HOME);
            h.out *= (float) (1 - h.hip);
        }
        if (hip == null) return null;
        Matrix4f home = new Matrix4f(hip).translate(0, 0, h.out);
        if (h.hip >= 1 || hand == null || tool == null || axis(hand, 1, 0, 0).length() < 0.01 || axis(tool, 1, 0, 0).length() < 0.01) return home; // (an arm that has been cut off)
        float size = (float) axis(hand, 1, 0, 0).length();
        Quaternionf q = new Quaternionf().setFromUnnormalized(new Matrix3f(axis(tool, 1, 0, 0).toVector3f(), axis(tool, 0, 1, 0).toVector3f(), axis(tool, 0, 0, 1).toVector3f()));
        Matrix4f held = new Matrix4f().translation(OpenMatrix4f.transform(hand, FIST).toVector3f()).rotate(q).scale(size).translate(0, 0, -GRIP);
        if (n != null && h.hip <= 0) {
            Vec3 tip = new Vec3(held.transformPosition(new Vector3f(0, 0, -30 / 16f)));
            log = String.format(java.util.Locale.ROOT, "%s t=%.2f off=%.2f", n.action(), n.t(), MuichiroBlade.off(e, partial, tip));
        }
        if (h.hip <= 0) return held;
        float k = (float) h.hip;
        Quaternionf r = held.getUnnormalizedRotation(new Quaternionf()).slerp(home.getUnnormalizedRotation(new Quaternionf()), k);
        Vector3f at = held.getTranslation(new Vector3f()).lerp(home.getTranslation(new Vector3f()), k);
        return new Matrix4f().translation(at).rotate(r).scale(size);
    }

    /** For the test run's log. */
    static String report(LivingEntity e) {
        Hold h = HOLDS.get(e);
        return h == null ? "-" : String.format(java.util.Locale.ROOT, "sheathed=%.2f (%s)", h.hip, log);
    }

    // ================================================================== before his own eyes
    /** First person: the katana where it really is before his eyes, and his arm to it (nothing to see while it is in its scabbard). */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onHand(RenderHandEvent event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || event.getHand() != InteractionHand.MAIN_HAND || !event.getItemStack().isEmpty() || p.isInvisible() || p.isScoping() || ClientCharacters.of(p) != CharacterType.MUICHIRO) return;
        float partial = event.getPartialTick();
        MuichiroBlade.Now n = MuichiroBlade.now(p, partial);
        if (n == null) return;
        event.setCanceled(true);
        if (MuichiroBlade.sheathed(n)[0] > 0.5f) return;
        MuichiroBlade.Way w = MuichiroBlade.at(n.action(), n.t()), a = MuichiroBlade.at(n.action(), n.t() - 0.15f);
        UnaryOperator<Vec3> world = MuichiroBlade.frame(p, partial);
        if (w == null || world == null) return;
        Camera cam = mc.gameRenderer.getMainCamera();
        UnaryOperator<Vec3> view = v -> {
            Vec3 d = world.apply(v).subtract(cam.getPosition());
            Vector3f o = d.toVector3f();
            return new Vec3(-o.dot(cam.getLeftVector()), o.dot(cam.getUpVector()), -o.dot(cam.getLookVector()));
        };
        Vec3 fist = view.apply(w.fist()), way = view.apply(w.fist().add(w.way())).subtract(fist), before = view.apply(a.fist().add(a.way()));
        // (a little lower and further off than it is: there it would be cut by the eye; the parry: his fists are before the belly, up into sight)
        Vec3 off = MuichiroBlade.parry(n.action()) ? new Vec3(0.06, 0.18, -0.35) : new Vec3(0, -0.10, -0.22);
        fist = fist.add(off);
        if (fist.z > -0.25) return;
        Vec3 d = way.normalize(), edge = fist.add(way).subtract(before.add(off));
        edge = edge.subtract(d.scale(edge.dot(d)));
        edge = edge.lengthSqr() < 1e-6 ? new Vec3(0, -1, 0).subtract(d.scale(-d.y)) : edge;
        Vec3 z = d.scale(-1), y = edge.normalize().scale(-1), x = y.cross(z); // (the edge leads)
        PoseStack ps = event.getPoseStack();
        Matrix4f place = new Matrix4f((float) x.x, (float) x.y, (float) x.z, 0, (float) y.x, (float) y.y, (float) y.z, 0, (float) z.x, (float) z.y, (float) z.z, 0, (float) fist.x, (float) fist.y, (float) fist.z, 1).translate(0, 0, -GRIP);
        draw(SWORD, place, ps.last(), event.getMultiBufferSource().getBuffer(FighterSkin.katanaLook()), new Vector4f(1, 1, 1, 1), OverlayTexture.NO_OVERLAY, event.getPackedLight());
        if (p.getMainArm() == HumanoidArm.RIGHT) IgrisSword.arm(event, p, fist.toVector3f(), true);
    }

    /** The groups of the model, as the reader of the models tells them apart. */
    static final int SWORD = -1, SCABBARD = 1;

    /** Where scabbard and sheathed sword are in this picture (model space); null = no hip to hang on. root = what the pelvis has done since the rest. */
    static Matrix4f hip(OpenMatrix4f root) {
        double[] h = MuichiroCloth.hip();
        if (root == null || h == null) return null;
        Vec3 o = OpenMatrix4f.transform(root, Vec3.ZERO), x = OpenMatrix4f.transform(root, new Vec3(1, 0, 0)).subtract(o), y = OpenMatrix4f.transform(root, new Vec3(0, 1, 0)).subtract(o), z = OpenMatrix4f.transform(root, new Vec3(0, 0, 1)).subtract(o);
        if (x.lengthSqr() < 1e-4) return null;
        return new Matrix4f((float) x.x, (float) x.y, (float) x.z, 0, (float) y.x, (float) y.y, (float) y.z, 0, (float) z.x, (float) z.y, (float) z.z, 0, (float) o.x, (float) o.y, (float) o.z, 1)
                .mul(new Matrix4f((float) h[0], (float) h[4], (float) h[8], 0, (float) h[1], (float) h[5], (float) h[9], 0, (float) h[2], (float) h[6], (float) h[10], 0, (float) h[3], (float) h[7], (float) h[11], 1));
    }

    static void draw(int piece, Matrix4f place, PoseStack.Pose ps, VertexConsumer vc, Vector4f tint, int overlay, int light) {
        Matrix4f m = new Matrix4f(ps.pose()).mul(place);
        Matrix3f n = new Matrix3f(ps.normal()).mul(new Matrix3f(place));
        Vector3f p = new Vector3f(), f = new Vector3f();
        for (FighterSkin.Side s : FighterSkin.katana()) {
            if (s.joint() != piece) continue;
            n.transform(f.set((float) s.normal().x, (float) s.normal().y, (float) s.normal().z)).normalize();
            for (int i = 0; i < 4; i++) {
                m.transformPosition(p.set((float) s.at()[i].x, (float) s.at()[i].y, (float) s.at()[i].z));
                vc.vertex(p.x, p.y, p.z).color(tint.x, tint.y, tint.z, tint.w).uv(s.u()[i], s.v()[i]).overlayCoords(overlay).uv2(light).normal(f.x, f.y, f.z).endVertex();
            }
        }
    }
}
