package dev.bgblades.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import yesman.epicfight.api.utils.math.OpenMatrix4f;

/**
 * 0.171: Muichiro's katana (skins/muichiro_katana.bbmodel, made by tools/muichirokatana.py), sheathed at his left hip: the scabbard follows his
 * pelvis, the sword is in it. They are two pieces of one model: when he gets his blows the sword alone goes to his hand (draw with another place).
 */
final class MuichiroKatana {
    private MuichiroKatana() {}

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
