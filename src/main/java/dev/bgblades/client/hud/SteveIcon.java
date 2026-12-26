package dev.bgblades.client.hud;

import com.mojang.blaze3d.platform.NativeImage;
import dev.bgblades.BGBlades;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import java.io.InputStream;

/**
 * 0.156: Default's icon in the wheel: Steve, head and shoulders, seen as the others are (tools/seiranpreview.py: the same camera and light). Drawn once,
 * a ray for each point against the boxes of the player's model, from the skin the game itself has: none of it is in the mod.
 */
final class SteveIcon {
    private static final ResourceLocation SKIN = new ResourceLocation("textures/entity/player/wide/steve.png");
    private static final ResourceLocation ICON = new ResourceLocation(BGBlades.MOD_ID, "wheel_steve");
    private static final int SIZE = 256, FINE = 2;
    private static final float YAW = 24, PITCH = -4, ZOOM = 25, EYE = 28.2f, FAR = 90;
    /** The model's boxes: from x, y, z; wide, high, deep; where in the skin; how much larger (the second layer). (+x = his right, -z = ahead.) */
    private static final float[][] BOXES = {
            {-4, 24, -4, 8, 8, 8, 0, 0, 0}, {-4, 24, -4, 8, 8, 8, 32, 0, 0.5f},
            {-4, 12, -2, 8, 12, 4, 16, 16, 0}, {-4, 12, -2, 8, 12, 4, 16, 32, 0.25f},
            {4, 12, -2, 4, 12, 4, 40, 16, 0}, {4, 12, -2, 4, 12, 4, 40, 32, 0.25f},
            {-8, 12, -2, 4, 12, 4, 32, 48, 0}, {-8, 12, -2, 4, 12, 4, 48, 48, 0.25f}};
    private static boolean made;

    private SteveIcon() {}

    static ResourceLocation get() {
        if (made) return ICON;
        Minecraft mc = Minecraft.getInstance();
        try (InputStream in = mc.getResourceManager().open(SKIN); NativeImage skin = NativeImage.read(in)) {
            mc.getTextureManager().register(ICON, new DynamicTexture(draw(skin)));
            made = true;
            return ICON;
        } catch (Exception ex) {
            BGBlades.LOGGER.warn("[bgblades] Steve's icon not drawn: {}", ex.toString());
            return SKIN;
        }
    }

    private static NativeImage draw(NativeImage skin) {
        NativeImage out = new NativeImage(SIZE, SIZE, false);
        float[] c = new float[3];
        for (int y = 0; y < SIZE; y++) for (int x = 0; x < SIZE; x++) {
            float r = 0, g = 0, b = 0;
            for (int i = 0; i < FINE * FINE; i++) {
                look(skin, (x + (i % FINE + 0.5f) / FINE) / SIZE, (y + (i / FINE + 0.5f) / FINE) / SIZE, c);
                r += c[0];
                g += c[1];
                b += c[2];
            }
            float n = FINE * FINE;
            out.setPixelRGBA(x, y, 0xFF000000 | Math.round(b / n) << 16 | Math.round(g / n) << 8 | Math.round(r / n));
        }
        return out;
    }

    /** What is seen at u, v (0...1) of the picture. */
    private static void look(NativeImage skin, float u, float v, float[] c) {
        // the glow behind him: the green Default has always had
        float x = u * 2 - 1, y = v * 2 - 1, glow = Mth.clamp(1.15f - (float) Math.hypot(x, y), 0, 1);
        c[0] = 6 + 60 * glow;
        c[1] = 22 + 150 * glow;
        c[2] = 8 + 45 * glow;
        // the ray, out of the camera's space into the model's
        float dx = -x * 256 / (ZOOM * FAR), dy = -y * 256 / (ZOOM * FAR), dz = 1;
        float[] d = turned(dx, dy, dz), o = turned(0, 0, -FAR);
        o[1] += EYE;
        float near = Float.MAX_VALUE;
        float[] sun = {-0.2f, 0.85f, -0.5f};
        for (float[] k : BOXES) {
            float in = -Float.MAX_VALUE, end = Float.MAX_VALUE;
            int axis = 0;
            for (int a = 0; a < 3; a++) {
                float lo = k[a] - k[8], hi = k[a] + k[a + 3] + k[8], inv = 1 / (Math.abs(d[a]) < 1e-7f ? 1e-7f : d[a]);
                float t0 = (lo - o[a]) * inv, t1 = (hi - o[a]) * inv;
                if (Math.min(t0, t1) > in) {
                    in = Math.min(t0, t1);
                    axis = a;
                }
                end = Math.min(end, Math.max(t0, t1));
            }
            if (in > end || in >= near) continue;
            // where on that side (0...1 each), and which side: right, front, left; above, below
            float[] p = new float[3];
            for (int a = 0; a < 3; a++) p[a] = Mth.clamp((o[a] + d[a] * in - k[a] + k[8]) / (k[a + 3] + 2 * k[8]), 0, 0.9999f);
            float w = k[3], h = k[4], deep = k[5], tu, tv;
            boolean up = d[axis] < 0;
            if (axis == 1) {
                tu = k[6] + deep + (up ? 0 : w) + (0.9999f - p[0]) * w;
                tv = k[7] + (0.9999f - p[2]) * deep;
            } else {
                tv = k[7] + deep + (0.9999f - p[1]) * h;
                tu = axis == 2 ? up ? k[6] + 2 * deep + w + p[0] * w : k[6] + deep + (0.9999f - p[0]) * w
                        : up ? k[6] + (0.9999f - p[2]) * deep : k[6] + deep + w + p[2] * deep;
            }
            float scale = skin.getWidth() / 64f;
            int texel = skin.getPixelRGBA(Math.min(skin.getWidth() - 1, (int) (tu * scale)), Math.min(skin.getHeight() - 1, (int) (tv * scale)));
            if ((texel >>> 24) < 26) continue;
            near = in;
            float lit = Math.min(1, 0.62f + 0.38f * Math.max(0, sun[axis] * (up ? 1 : -1) * 0.7f + 0.45f)) * 1.12f;
            c[0] = Math.min(255, (texel & 255) * lit);
            c[1] = Math.min(255, (texel >> 8 & 255) * lit);
            c[2] = Math.min(255, (texel >> 16 & 255) * lit);
        }
    }

    /** The camera's turn undone: first the pitch, then the yaw. */
    private static float[] turned(float x, float y, float z) {
        float cp = Mth.cos(PITCH * Mth.DEG_TO_RAD), sp = Mth.sin(PITCH * Mth.DEG_TO_RAD), cy = Mth.cos(YAW * Mth.DEG_TO_RAD), sy = Mth.sin(YAW * Mth.DEG_TO_RAD);
        float b = y * cp + z * sp, c = -y * sp + z * cp;
        return new float[]{x * cy - c * sy, b, x * sy + c * cy};
    }
}
