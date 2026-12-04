package dev.bgcombat.client.hud;

import dev.bgcombat.client.ClientCombatController;
import dev.bgcombat.combat.DashDirection;
import dev.bgcombat.config.CombatConfig;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;

/**
 * Minimal HUD under the crosshair, only in combat mode: guard bar (blue) and dash cooldowns
 * (forward / back / side). Hidden with F1 like the rest of the HUD.
 */
public final class CombatHud {
    private CombatHud() {}

    public static void render(DrawContext ctx, float tickDelta) {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientCombatController c = ClientCombatController.INSTANCE;
        if (client.player == null || client.options.hudHidden || !c.isActive()) return;

        int cx = ctx.getScaledWindowWidth() / 2;
        int y = ctx.getScaledWindowHeight() / 2 + 12;
        int width = 40;

        // guard
        float guard = c.guard() / CombatConfig.get().guardMax;
        bar(ctx, cx - width / 2, y, width, 3, guard, guard < 0.34f ? 0xFFE0453A : 0xFF4AA8FF);

        // dashes: three small bars (forward, back, side)
        int small = 12, gap = 2;
        int x0 = cx - (small * 3 + gap * 2) / 2;
        DashDirection[] dirs = {DashDirection.FORWARD, DashDirection.BACK, DashDirection.RIGHT};
        for (int i = 0; i < dirs.length; i++) {
            float cd = c.dashCooldownFraction(dirs[i]);
            bar(ctx, x0 + i * (small + gap), y + 5, small, 2, 1f - cd, cd > 0 ? 0xFF9A9A9A : 0xFFFFFFFF);
        }
    }

    private static void bar(DrawContext ctx, int x, int y, int w, int h, float fill, int color) {
        ctx.fill(x - 1, y - 1, x + w + 1, y + h + 1, 0x88000000);
        int fw = Math.round(w * Math.max(0f, Math.min(1f, fill)));
        if (fw > 0) ctx.fill(x, y, x + fw, y + h, color);
    }
}
