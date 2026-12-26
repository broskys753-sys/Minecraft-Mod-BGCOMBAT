package dev.bgblades.client.fx;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.bgblades.BGBlades;
import dev.bgblades.client.ClientCharacters;
import dev.bgblades.client.animation.AnimationSystem;
import dev.bgblades.combat.CharacterType;
import dev.bgblades.combat.CombatAction;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL30;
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
 * 0.86: Gojo's parry: a white contour all round him, a line and a soft glow outside it, breathing; it flares when a blow is
 * taken. Only a picture: what the parry stops is decided by BlockSystem, as before.
 * <p>
 * The contour is the body's own boxes made a little bigger and laid, along the lines of sight, on one upright sheet right
 * behind the whole body: the body hides all of it but the rim, and nothing of it ever cuts into him. Every size lies a hair
 * behind the one before and writes its depth, so that each point of the screen gets one of them only. Where the sheet would
 * go under the ground he stands on, the contour lies on the ground instead.
 * <p>
 * 0.125: whoever has a model of his own (FighterSkin: Gojo, Akaza) gets the contour of that very model, hair and clothes
 * included: every side drawn is written down (trace), its silhouette painted aside (mask), and the shader gojo_guard measures
 * the distance from it on the screen. The boxes are left for all the others, and for when the shader does not load.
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
    /** 0.126: in red, weaker: the light of the sphere of his third ability along the edges of his clothes. */
    private static final Map<LivingEntity, Shield> LIT = new WeakHashMap<>();
    private static final float[] WHITE = {1f, 1f, 1f}, BLUE = {0.36f, 0.82f, 1f}, RED = {0.95f, 0.05f, 0.07f};
    /** What is being drawn now. */
    private static float[] col = WHITE;

    private GuardFx() {}

    /** Every tick, for every player in view. */
    public static void tick(Player p, boolean blocking) {
        boolean up = blocking && ClientCharacters.of(p) == CharacterType.GOJO;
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

    /** Every tick while the red light is on him. */
    static void redden(LivingEntity e, boolean on, boolean flare) {
        Shield s = LIT.get(e);
        if (s == null) {
            if (!on) return;
            LIT.put(e, s = new Shield());
        }
        s.before = s.on;
        s.flareBefore = s.flare;
        s.on = Mth.clamp(s.on + (on ? 0.08f : -0.12f), 0f, 0.7f);
        s.flare = flare ? 1f : s.flare * 0.8f;
        if (s.on <= 0 && s.before <= 0) LIT.remove(e);
    }

    /** 0.168: drawn once too faint to be seen: the first time holds the picture up, so it is done while nothing moves. */
    static void warm(LivingEntity e) {
        if (LIT.containsKey(e)) return;
        Shield s = new Shield();
        s.on = s.before = 0.004f;
        LIT.put(e, s);
    }

    static void letGo(LivingEntity e) {
        PULLED.remove(e);
    }

    /** How much of the contour is there now (0..1). */
    public static float shown(LivingEntity e) {
        Shield s = SHIELDS.get(e);
        return s == null ? 0 : s.on;
    }

    // ================================================================== the silhouette of a model
    /** The corners of all that was last drawn of 'traced' (before the camera), four to a side. */
    private static final it.unimi.dsi.fastutil.floats.FloatArrayList TRACE = new it.unimi.dsi.fastutil.floats.FloatArrayList();
    private static LivingEntity traced;
    private static ShaderInstance shader;

    private static void make() throws java.io.IOException {
        if (shader == null) shader = new ShaderInstance(Minecraft.getInstance().getResourceManager(), new ResourceLocation(BGBlades.MOD_ID, "gojo_guard"), DefaultVertexFormat.POSITION_COLOR);
    }

    /** 0.168: made before it is needed (if it fails: told where it is used). */
    static void prepare() {
        if (shader != null || prepared) return;
        prepared = true;
        try {
            make();
        } catch (Throwable ignored) {
        }
    }

    private static boolean prepared;
    private static boolean broken;
    private static RenderTarget mask, rows;

    /** FighterSkin is about to draw e: true = every corner is to be passed on (trace). */
    public static boolean traces(LivingEntity e) {
        TRACE.clear();
        traced = null;
        if (broken || !SHIELDS.containsKey(e) && !PULLED.containsKey(e) && !LIT.containsKey(e)) return false;
        traced = e;
        return true;
    }

    /** Draws into 'to' and writes down where. */
    public static VertexConsumer trace(VertexConsumer to) {
        return new VertexConsumer() {
            @Override
            public VertexConsumer vertex(double x, double y, double z) {
                TRACE.add((float) x);
                TRACE.add((float) y);
                TRACE.add((float) z);
                to.vertex(x, y, z);
                return this;
            }

            @Override
            public VertexConsumer color(int r, int g, int b, int a) {
                to.color(r, g, b, a);
                return this;
            }

            @Override
            public VertexConsumer uv(float u, float v) {
                to.uv(u, v);
                return this;
            }

            @Override
            public VertexConsumer overlayCoords(int u, int v) {
                to.overlayCoords(u, v);
                return this;
            }

            @Override
            public VertexConsumer uv2(int u, int v) {
                to.uv2(u, v);
                return this;
            }

            @Override
            public VertexConsumer normal(float x, float y, float z) {
                to.normal(x, y, z);
                return this;
            }

            @Override
            public void endVertex() {
                to.endVertex();
            }

            @Override
            public void defaultColor(int r, int g, int b, int a) {
                to.defaultColor(r, g, b, a);
            }

            @Override
            public void unsetDefaultColor() {
                to.unsetDefaultColor();
            }
        };
    }

    private static RenderTarget fit(RenderTarget t, RenderTarget main) {
        if (t != null && t.width == main.width && t.height == main.height) return t;
        if (t != null) t.destroyBuffers();
        t = new TextureTarget(main.width, main.height, false, Minecraft.ON_OSX);
        t.setClearColor(0, 0, 0, 0);
        return t;
    }

    /** The contour of the traced model; false = not possible, the boxes are to be used. */
    private static boolean outline(Matrix4f view, Shield s, float partial, float time) {
        if (broken) return false;
        float on = Mth.lerp(partial, s.before, s.on), flare = Mth.lerp(partial, s.flareBefore, s.flare), breath = 0.5f + 0.5f * Mth.sin(time * 0.22f);
        if (on <= 0.01f) return true;
        // the sheet, as for the boxes: behind the farthest point of him
        Vector3f up = view.transformDirection(0, 1, 0, new Vector3f()).normalize(), n = new Vector3f(0, 0, -1);
        float slope = n.dot(up), upright = Mth.clamp((0.9f - Math.abs(slope)) / 0.25f, 0f, 1f);
        n.add(new Vector3f(up).mul(-slope * upright)).normalize();
        Matrix4f clip = new Matrix4f(RenderSystem.getProjectionMatrix()).mul(RenderSystem.getModelViewMatrix());
        float[] p = TRACE.elements();
        int size = TRACE.size();
        float far = 0, deep = 0, x0 = 1, y0 = 1, x1 = -1, y1 = -1;
        boolean close = false;
        Vector4f q = new Vector4f();
        for (int i = 0; i < size; i += 3) {
            far = Math.max(far, n.x * p[i] + n.y * p[i + 1] + n.z * p[i + 2]);
            deep -= p[i + 2];
            clip.transform(q.set(p[i], p[i + 1], p[i + 2], 1));
            if (q.w < 0.05f) {
                close = true;
                continue;
            }
            x0 = Math.min(x0, q.x / q.w);
            x1 = Math.max(x1, q.x / q.w);
            y0 = Math.min(y0, q.y / q.w);
            y1 = Math.max(y1, q.y / q.w);
        }
        deep /= size / 3f;
        if (far < 0.3f || deep < 0.2f) return true;
        far += 0.03f;
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        float pixels = RenderSystem.getProjectionMatrix().m11() * main.height / 2 / deep; // to a block
        float line = Math.max(1, (float) (LINE * (0.4 + 0.6 * on) * (1 + 0.8 * flare)) * pixels), wide = Math.max(1, (float) (GLOW_WIDTH * on * (0.85 + 0.2 * breath + 0.7 * flare)) * pixels);
        float mx = 2 * (line + wide + 2) / main.width, my = 2 * (line + wide + 2) / main.height;
        x0 = close ? -1 : Math.max(-1, x0 - mx);
        x1 = close ? 1 : Math.min(1, x1 + mx);
        y0 = close ? -1 : Math.max(-1, y0 - my);
        y1 = close ? 1 : Math.min(1, y1 + my);
        if (x0 >= x1 || y0 >= y1) return true; // (out of the picture)
        int bound = GlStateManager._getInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int[] port = {GlStateManager.Viewport.x(), GlStateManager.Viewport.y(), GlStateManager.Viewport.width(), GlStateManager.Viewport.height()};
        try {
            make();
            mask = fit(mask, main);
            rows = fit(rows, main);
            BufferBuilder b = Tesselator.getInstance().getBuilder();
            RenderSystem.disableCull();
            RenderSystem.disableBlend();
            RenderSystem.disableDepthTest();
            RenderSystem.depthMask(false);
            RenderSystem.setShaderColor(1, 1, 1, 1);
            // his silhouette
            mask.clear(Minecraft.ON_OSX);
            mask.bindWrite(true);
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            for (int i = 0; i + 11 < size; i += 12) for (int k = 0; k < 12; k += 3) b.vertex(p[i + k], p[i + k + 1], p[i + k + 2]).color(255, 255, 255, 255).endVertex();
            BufferUploader.drawWithShader(b.end());
            // the lines of sight through the corners of the part of the screen it takes up
            Matrix4f back = new Matrix4f(clip).invert();
            Vector3f[] ray = new Vector3f[4];
            boolean flat = false;
            for (int i = 0; i < 4; i++) {
                float x = i == 0 || i == 3 ? x0 : x1, y = i < 2 ? y0 : y1;
                ray[i] = back.transformProject(new Vector3f(x, y, 0.9f)).sub(back.transformProject(new Vector3f(x, y, -1))).normalize();
                flat |= n.dot(ray[i]) < 0.1f;
            }
            if (flat) { // (the upright sheet runs nearly along a line of sight: straight before the camera, then)
                n.set(0, 0, -1);
                far = 0;
                for (int i = 2; i < size; i += 3) far = Math.max(far, -p[i]);
                far += 0.03f;
            }
            // how far from it, along the rows
            rows.clear(Minecraft.ON_OSX);
            rows.bindWrite(true);
            RenderSystem.setShader(() -> shader);
            shader.safeGetUniform("Guard").set(line, wide, 0, 0);
            RenderSystem.setShaderTexture(0, mask.getColorTextureId());
            b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            for (Vector3f v : ray) b.vertex(v.x * 2, v.y * 2, v.z * 2).color(1f, 1f, 1f, 1f).endVertex();
            BufferUploader.drawWithShader(b.end());
            // and down the columns: the contour itself, in the world again
            GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, bound);
            GlStateManager._viewport(port[0], port[1], port[2], port[3]);
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(true);
            RenderSystem.setShader(() -> shader);
            shader.safeGetUniform("Guard").set(line, wide, Math.min(1f, GLOW_ALPHA * (0.85f + 0.15f * breath + 0.4f * flare)), 1);
            RenderSystem.setShaderTexture(0, rows.getColorTextureId());
            b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            sheet(b, ray, n, far, up, view.transformPosition(0, 0, 0, new Vector3f()).dot(up) + 0.016f, on);
            BufferUploader.drawWithShader(b.end());
        } catch (Throwable t) {
            broken = true;
            BGBlades.LOGGER.warn("[bgblades] the contour of the model is off: {}", t.toString());
            GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, bound);
            GlStateManager._viewport(port[0], port[1], port[2], port[3]);
        } finally {
            RenderSystem.enableCull();
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(true);
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableBlend();
        }
        return !broken;
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    public static final class Layer extends PatchedLayer {
        @Override
        protected void renderLayer(LivingEntityPatch patch, LivingEntity e, RenderLayer vanilla, PoseStack poseStack, MultiBufferSource buffer,
                                   int light, OpenMatrix4f[] poses, float bob, float yRot, float xRot, float partial) {
            Shield s = SHIELDS.get(e), p = PULLED.get(e), l = LIT.get(e);
            boolean red = s == null && p == null;
            if (red) s = l;
            if (s == null && p == null || e.isInvisible() || poses == null) return;
            try {
                col = p != null ? BLUE : red ? RED : WHITE;
                Matrix4f view = poseStack.last().pose();
                if (traced == e && !TRACE.isEmpty() && outline(view, p != null ? p : s, partial, e.tickCount + partial)) return;
                draw(patch.getArmature(), poses, e, p != null ? p : s, view, buffer, partial);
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
            sheet(vc, new Vector3f[]{c[f[0]], c[f[1]], c[f[2]], c[f[3]]}, n, far, up, ground, alpha);
        }
    }

    /** Four points, laid along the lines of sight on the sheet n . x = far, or on the ground where that comes first. */
    private static void sheet(VertexConsumer vc, Vector3f[] c, Vector3f n, float far, Vector3f up, float ground, float alpha) {
        // the corners on the sheet, and how high each is over the ground there
        Vector3f[] s = new Vector3f[4];
        float[] h = new float[4];
        boolean above = true;
        for (int i = 0; i < 4; i++) {
            s[i] = new Vector3f(c[i]).mul(far / n.dot(c[i]));
            h[i] = ground < -0.05f ? up.dot(s[i]) - ground : 1;
            above &= h[i] >= 0;
        }
        if (above) {
            fan(vc, java.util.Arrays.asList(s), alpha);
            return;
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
