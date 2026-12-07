package dev.bgblades.client.fx;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.bgblades.BGBlades;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraftforge.client.gui.overlay.ForgeGui;

/**
 * Blood splashed over the screen of the player who transforms: it hits at full strength when the blades tear out
 * (again when the horns do), slides down a little and fades out over a few seconds.
 */
public final class BloodScreen {
    private static final ResourceLocation TEX = new ResourceLocation(BGBlades.MOD_ID, "textures/gui/blood_screen.png");
    /** Ticks the blood takes to fade away. */
    private static final float LIFE = 90f;

    private static float strength;
    private static long start = -1;

    private BloodScreen() {}

    private static long now() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? 0 : mc.level.getGameTime();
    }

    /** A splash on the screen (0..1). */
    public static void splash(float s) {
        float current = current(0f);
        strength = Math.min(1f, Math.max(current, 0f) + s);
        start = now();
    }

    private static float current(float partial) {
        if (start < 0) return 0f;
        float age = (now() - start) + partial;
        if (age < 0 || age > LIFE) return 0f;
        float k = age / LIFE;
        return strength * (1f - k * k);
    }

    /** GUI overlay. */
    public static void render(ForgeGui gui, GuiGraphics g, float partial, int width, int height) {
        float a = current(partial);
        if (a <= 0.01f) return;
        float age = start < 0 ? 0 : (now() - start) + partial;
        int slide = (int) (Math.min(age, LIFE) / LIFE * height * 0.05f); // the blood slides down the screen
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1f, 1f, 1f, Mth.clamp(a, 0f, 1f));
        g.blit(TEX, 0, slide, width, height, 0f, 0f, 256, 256, 256, 256);
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        RenderSystem.disableBlend();
    }

    public static void clear() {
        start = -1;
        strength = 0f;
    }
}
