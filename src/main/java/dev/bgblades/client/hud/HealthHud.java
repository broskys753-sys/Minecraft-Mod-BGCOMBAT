package dev.bgblades.client.hud;

import dev.bgblades.BGBlades;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * The health bar in place of the hearts and the food: as wide as the hotbar, where the hearts were, the percentage
 * of health (0-100 %) written in the middle of it. Full it is a bright, pure red; the lower it goes, the darker the
 * red. A pale strip shows for a moment the health just lost, then drains away; healing fills it smoothly.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, value = Dist.CLIENT)
public final class HealthHud {
    private static final int W = 182, H = 9;
    /** What the bar shows (eases towards the real value) and the trail of what was just lost. */
    private static float shown = -1f, lost = -1f;
    private static long lostHoldUntil;
    private static long lastFrame;

    private HealthHud() {}

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onOverlay(RenderGuiOverlayEvent.Pre event) {
        boolean health = event.getOverlay().id().equals(VanillaGuiOverlay.PLAYER_HEALTH.id());
        boolean food = event.getOverlay().id().equals(VanillaGuiOverlay.FOOD_LEVEL.id());
        if (!health && !food) return;
        event.setCanceled(true);
        if (!health) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.gameMode == null || !mc.gameMode.canHurtPlayer()) return;
        render(event.getGuiGraphics(), mc, mc.player, event.getWindow().getGuiScaledWidth(), event.getWindow().getGuiScaledHeight());
        // the rows above (armour, air) go above the bar, as they would above the hearts
        if (mc.gui instanceof ForgeGui fg) {
            fg.leftHeight += 17;
            fg.rightHeight += 17;
        }
    }

    /** Pure bright red at full health, darker as it goes down (about a third as bright at 0). */
    static int color(float pct) {
        float k = Mth.clamp(pct, 0f, 1f);
        int r = Math.round(Mth.lerp(k, 85f, 255f));
        return 0xFF000000 | (r << 16);
    }

    private static void render(GuiGraphics g, Minecraft mc, LocalPlayer p, int width, int height) {
        float max = Math.max(1f, p.getMaxHealth());
        float real = Mth.clamp(p.getHealth() / max, 0f, 1f);
        long now = net.minecraft.Util.getMillis();
        float dt = lastFrame == 0 ? 0f : Math.min(0.1f, (now - lastFrame) / 1000f);
        lastFrame = now;
        if (shown < 0f) shown = lost = real;
        // down at once (the trail keeps the old value a moment), up smoothly
        if (real < shown) {
            if (lost < shown) lost = shown;
            shown = real;
            lostHoldUntil = now + 450;
        } else {
            shown = Math.min(real, shown + Math.max(0.002f, (real - shown) * 8f * dt));
        }
        if (lost > shown && now > lostHoldUntil) lost = Math.max(shown, lost - 0.6f * dt);
        if (lost < shown) lost = shown;

        // just above the experience level number (which sits in the middle above the xp bar)
        int x = width / 2 - W / 2, y = height - 46;
        // frame and empty bar
        g.fill(x - 1, y - 1, x + W + 1, y + H + 1, 0xFF000000);
        g.fill(x, y, x + W, y + H, 0xFF1A0505);
        // the trail of the health just lost
        int lw = Math.round(W * lost), sw = Math.round(W * shown);
        if (lw > sw) g.fill(x + sw, y, x + lw, y + H, 0xFFE8D8D8);
        // the health
        if (sw > 0) {
            int c = color(shown);
            g.fill(x, y, x + sw, y + H, c);
            // a lighter line along the top and a darker one along the bottom: a little depth
            g.fill(x, y, x + sw, y + 1, brighten(c, 0.35f));
            g.fill(x, y + H - 2, x + sw, y + H, darken(c, 0.35f));
        }
        // absorption (golden apples): a gold edge over the bar
        float abs = p.getAbsorptionAmount();
        if (abs > 0f) {
            int aw = Math.round(W * Mth.clamp(abs / max, 0f, 1f));
            g.fill(x, y - 1, x + aw, y + 1, 0xFFFFD040);
        }
        // the percentage, in the middle
        int pct = Math.round(real * 100f);
        if (pct == 0 && p.getHealth() > 0f) pct = 1;
        String text = pct + "%";
        Font font = mc.font;
        g.drawString(font, text, x + W / 2 - font.width(text) / 2, y + 1, 0xFFFFFFFF, true);
    }

    private static int brighten(int c, float k) {
        int r = (c >> 16) & 255, gg = (c >> 8) & 255, b = c & 255;
        r = Math.min(255, Math.round(r + (255 - r) * k));
        gg = Math.min(255, Math.round(gg + (255 - gg) * k * 0.5f));
        b = Math.min(255, Math.round(b + (255 - b) * k * 0.5f));
        return 0xFF000000 | (r << 16) | (gg << 8) | b;
    }

    private static int darken(int c, float k) {
        int r = (c >> 16) & 255, gg = (c >> 8) & 255, b = c & 255;
        return 0xFF000000 | (Math.round(r * (1 - k)) << 16) | (Math.round(gg * (1 - k)) << 8) | Math.round(b * (1 - k));
    }
}
