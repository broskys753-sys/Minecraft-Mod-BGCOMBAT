package dev.bgblades.client.fx;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.bgblades.client.ClientCharacters;
import dev.bgblades.client.animation.AnimationSystem;
import dev.bgblades.combat.CharacterType;
import dev.bgblades.combat.CombatAction;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import yesman.epicfight.api.animation.Joint;
import yesman.epicfight.api.model.Armature;
import yesman.epicfight.api.utils.math.OpenMatrix4f;
import yesman.epicfight.client.renderer.patched.layer.PatchedLayer;
import yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * 0.86: Null's parry: a white contour all round him, a line and a soft glow outside it, breathing; it flares when a blow is
 * taken. Only a picture: what the parry stops is decided by BlockSystem, as before.
 * <p>
 * The contour is the body's own boxes made a little bigger and laid, along the lines of sight, on one upright sheet right
 * behind the whole body: the body hides all of it but the rim, and nothing of it ever cuts into him. Every size lies a hair
 * behind the one before and writes its depth, so that each point of the screen gets one of them only. Where the sheet would
 * go under the ground he stands on, the contour lies on the ground instead.
 */
public final class GuardFx {
    /** joint, x of the centre (the right side; model space, 1 = 16 px), y from, y to, half width, half depth. */
    private record Part(String joint, double x, double y0, double y1, double w, double d) {}

    private static final Part[] WIDE = parts(0.375, 0.125), SLIM = parts(0.34375, 0.09375);

    private static Part[] parts(double ax, double aw) {
        return new Part[]{
                new Part("Head", 0, 1.5, 2.0, 0.25, 0.25), new Part("Chest", 0, 1.1, 1.5, 0.25, 0.125), new Part("Torso", 0, 0.75, 1.15, 0.25, 0.125),
                new Part("Arm_R", ax, 1.125, 1.5, aw, 0.125), new Part("Hand_R", ax, 0.75, 1.125, aw, 0.125),
                new Part("Arm_L", -ax, 1.125, 1.5, aw, 0.125), new Part("Hand_L", -ax, 0.75, 1.125, aw, 0.125),
                new Part("Thigh_R", 0.125, 0.375, 0.75, 0.125, 0.125), new Part("Leg_R", 0.125, 0.0, 0.375, 0.125, 0.125),
                new Part("Thigh_L", -0.125, 0.375, 0.75, 0.125, 0.125), new Part("Leg_L", -0.125, 0.0, 0.375, 0.125, 0.125)};
    }

    /** The second layer of a skin stands out by half a pixel (the hat) or a quarter. */
    private static final double HAT = 0.036, SLEEVE = 0.02;
    private static final double LINE = 0.014;
    /** The glow beyond the line: how many sizes, how wide in all, how strong right by the line. */
    private static final int GLOW = 9;
    private static final double GLOW_WIDTH = 0.095;
    private static final float GLOW_ALPHA = 0.62f;

    private static final class Shield {
        float on, before, flare, flareBefore;
    }

    private static final Map<LivingEntity, Shield> SHIELDS = new WeakHashMap<>();
    /** 0.88: the same contour in light blue: round whoever his second ability draws to him. */
    private static final Map<LivingEntity, Shield> PULLED = new WeakHashMap<>();
    private static final float[] WHITE = {1f, 1f, 1f}, BLUE = {0.36f, 0.82f, 1f};
    /** What is being drawn now. */
    private static float[] col = WHITE;

    private GuardFx() {}

    /** Every tick, for every player in view. */
    public static void tick(Player p, boolean blocking) {
        boolean up = blocking && ClientCharacters.of(p) == CharacterType.NULL;
        Shield s = SHIELDS.get(p);
        if (s == null) {
            if (!up) return;
            SHIELDS.put(p, s = new Shield());
        }
        s.before = s.on;
        s.flareBefore = s.flare;
        s.on = Mth.clamp(s.on + (up ? 0.34f : -0.25f), 0f, 1f);
        s.flare = AnimationSystem.current(p) == CombatAction.BLOCK_IMPACT && AnimationSystem.age(p) <= 1 ? 1f : s.flare * 0.72f;
        if (s.on <= 0 && s.before <= 0) SHIELDS.remove(p);
    }

    /** Every tick while his second ability has it; flare = 1 when it lights up. */
    static void pull(LivingEntity e, boolean on, boolean flare) {
        Shield s = PULLED.get(e);
        if (s == null) {
            if (!on) return;
            PULLED.put(e, s = new Shield());
        }
        s.before = s.on;
        s.flareBefore = s.flare;
        s.on = Mth.clamp(s.on + (on ? 0.2f : -0.5f), 0f, 1f);
        s.flare = flare ? 1f : s.flare * 0.8f;
        if (s.on <= 0 && s.before <= 0) PULLED.remove(e);
    }

    static void letGo(LivingEntity e) {
        PULLED.remove(e);
    }

    /** How much of the contour is there now (0..1). */
    public static float shown(LivingEntity e) {
        Shield s = SHIELDS.get(e);
        return s == null ? 0 : s.on;
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    public static final class Layer extends PatchedLayer {
        @Override
        protected void renderLayer(LivingEntityPatch patch, LivingEntity e, RenderLayer vanilla, PoseStack poseStack, MultiBufferSource buffer,
                                   int light, OpenMatrix4f[] poses, float bob, float yRot, float xRot, float partial) {
            Shield s = SHIELDS.get(e), p = PULLED.get(e);
            if (s == null && p == null || e.isInvisible() || poses == null) return;
            try {
                col = p != null ? BLUE : WHITE;
                draw(patch.getArmature(), poses, e, p != null ? p : s, poseStack.last().pose(), buffer, partial);
            } catch (Throwable t) {
                // never break the player's rendering
            }
        }
    }

    private static void draw(Armature a, OpenMatrix4f[] poses, LivingEntity e, Shield s, Matrix4f view, MultiBufferSource buffer, float partial) {
        float on = Mth.lerp(partial, s.before, s.on), flare = Mth.lerp(partial, s.flareBefore, s.flare);
        if (on <= 0.01f) return;
        float t = e.tickCount + partial;
        float breath = 0.5f + 0.5f * Mth.sin(t * 0.22f);
        Part[] parts = e instanceof AbstractClientPlayer p && "slim".equals(p.getModelName()) ? SLIM : WIDE;
        OpenMatrix4f[] d = new OpenMatrix4f[parts.length];
        for (int i = 0; i < parts.length; i++) {
            Joint j = a.searchJointByName(parts[i].joint);
            if (j == null || j.getId() < 0 || j.getId() >= poses.length || poses[j.getId()] == null) continue;
            d[i] = OpenMatrix4f.mul(poses[j.getId()], j.getToOrigin(), null);
        }
        // the sheet: upright, facing the camera (which is at the origin), behind the farthest point of him
        Vector3f ahead = new Vector3f(0, 0, -1), up = view.transformDirection(0, 1, 0, new Vector3f()).normalize();
        float slope = ahead.dot(up), upright = Mth.clamp((0.9f - Math.abs(slope)) / 0.25f, 0f, 1f);
        Vector3f n = new Vector3f(up).mul(-slope * upright).add(ahead).normalize();
        float far = 0;
        for (int i = 0; i < parts.length; i++) if (d[i] != null) for (Vector3f c : corners(view, d[i], parts[i], 0)) far = Math.max(far, n.dot(c));
        if (far < 0.3f) return;
        far += 0.03f;
        float hair = Math.max(4e-4f, 5e-5f * far * far);
        double line = LINE * (0.4 + 0.6 * on) * (1 + 0.8 * flare), wide = GLOW_WIDTH * on * (0.85 + 0.2 * breath + 0.7 * flare);
        // the ground (only seen from above): its height over the camera is negative
        float ground = view.transformPosition(0, 0, 0, new Vector3f()).dot(up);
        VertexConsumer vc = buffer.getBuffer(Types.CONTOUR);
        int k = 0;
        for (int g = 0; g <= GLOW; g++) {
            float out = g / (float) (GLOW + 1), alpha = g == 0 ? on : on * Math.min(1f, GLOW_ALPHA * (0.85f + 0.15f * breath + 0.4f * flare)) * (1 - out) * (1 - out);
            for (int i = 0; i < parts.length; i++) if (d[i] != null) hull(vc, corners(view, d[i], parts[i], line + wide * out), n, far + hair * k, up, ground + 0.016f - 1.1e-4f * k++, alpha);
        }
    }

    /** The corners of one box of the body, every side 'grow' further out (0 = the body itself), before the camera. */
    private static Vector3f[] corners(Matrix4f view, OpenMatrix4f d, Part p, double grow) {
        double g = grow <= 0 ? 0 : grow + ("Head".equals(p.joint) ? HAT : SLEEVE);
        Vector3f[] c = new Vector3f[8];
        for (int i = 0; i < 8; i++) {
            Vec3 m = OpenMatrix4f.transform(d, new Vec3(p.x + ((i & 1) == 0 ? -1 : 1) * (p.w + g), (i & 2) == 0 ? p.y0 - g : p.y1 + g, ((i & 4) == 0 ? -1 : 1) * (p.d + g)));
            c[i] = view.transformPosition((float) m.x, (float) m.y, (float) m.z, new Vector3f());
        }
        return c;
    }

    /** The outline of one box on the sheet n . x = far, or on the ground up . x = ground where that comes first (its faces turned away from the camera: they never overlap). */
    private static void hull(VertexConsumer vc, Vector3f[] c, Vector3f n, float far, Vector3f up, float ground, float alpha) {
        Vector3f mid = new Vector3f(), q = new Vector3f();
        for (Vector3f v : c) {
            if (n.dot(v) < 0.1f) return; // (right on the camera)
            mid.add(v);
        }
        mid.mul(1f / 8);
        for (int[] f : FACES) {
            q.set(c[f[0]]).add(c[f[2]]).mul(0.5f);
            if (q.dot(q) - mid.dot(q) <= 0) continue;
            // the corners on the sheet, and how high each is over the ground there
            Vector3f[] s = new Vector3f[4];
            float[] h = new float[4];
            boolean above = true;
            for (int i = 0; i < 4; i++) {
                s[i] = new Vector3f(c[f[i]]).mul(far / n.dot(c[f[i]]));
                h[i] = ground < -0.05f ? up.dot(s[i]) - ground : 1;
                above &= h[i] >= 0;
            }
            if (above) {
                fan(vc, java.util.Arrays.asList(s), alpha);
                continue;
            }
            List<Vector3f> high = new ArrayList<>(), low = new ArrayList<>();
            for (int i = 0; i < 4; i++) {
                int j = (i + 1) % 4;
                (h[i] >= 0 ? high : low).add(s[i]);
                if (h[i] >= 0 == h[j] >= 0) continue;
                Vector3f cut = new Vector3f(s[i]).lerp(s[j], h[i] / (h[i] - h[j]));
                high.add(cut);
                low.add(cut);
            }
            // (every point of 'low' is under the ground, that is further down than the camera: its line of sight meets the ground)
            low.replaceAll(p -> new Vector3f(p).mul(ground / up.dot(p)));
            fan(vc, high, alpha);
            fan(vc, low, alpha);
        }
    }

    /** A flat convex shape, in quads. */
    private static void fan(VertexConsumer vc, List<Vector3f> p, float alpha) {
        for (int i = 1; i + 1 < p.size(); i += 2)
            for (Vector3f v : new Vector3f[]{p.get(0), p.get(i), p.get(i + 1), p.get(Math.min(i + 2, p.size() - 1))}) vc.vertex(v.x, v.y, v.z).color(col[0], col[1], col[2], alpha).endVertex();
    }

    private static final int[][] FACES = {{0, 1, 3, 2}, {4, 5, 7, 6}, {0, 1, 5, 4}, {2, 3, 7, 6}, {0, 2, 6, 4}, {1, 3, 7, 5}};

    private static final class Types extends RenderStateShard {
        private Types() {
            super("", () -> {}, () -> {});
        }

        static final RenderType CONTOUR = RenderType.create("bgblades_guard", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 8192, false, false,
                RenderType.CompositeState.builder().setShaderState(new ShaderStateShard(GameRenderer::getPositionColorShader))
                        .setTransparencyState(TRANSLUCENT_TRANSPARENCY).setCullState(NO_CULL).createCompositeState(false));
    }
}
