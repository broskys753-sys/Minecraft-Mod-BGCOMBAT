package dev.bgcombat.client.hud;

import dev.bgcombat.client.ClientCombatController;
import dev.bgcombat.combat.DashDirection;
import dev.bgcombat.config.CombatConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraftforge.client.gui.overlay.ForgeGui;

/** Guard bar + dash cooldowns under the crosshair, only in combat mode. */
public final class CombatHud {
    private CombatHud() {}

    public static void render(ForgeGui gui, GuiGraphics g, float partialTick, int width, int height) {
        Minecraft mc = Minecraft.getInstance();
        ClientCombatController c = ClientCombatController.INSTANCE;
        if (mc.player == null || mc.options.hideGui || !c.isActive()) return;
        int cx = width / 2;
        int y = height / 2 + 12;
        float guard = c.guard() / CombatConfig.get().guardMax;
        bar(g, cx - 20, y, 40, 3, guard, guard < 0.34f ? 0xFFE0453A : 0xFF4AA8FF);
        int small = 12, gap = 2;
        int x0 = cx - (small * 3 + gap * 2) / 2;
        DashDirection[] dirs = {DashDirection.FORWARD, DashDirection.BACK, DashDirection.RIGHT};
        for (int i = 0; i < dirs.length; i++) {
            float cd = c.dashCooldownFraction(dirs[i]);
            bar(g, x0 + i * (small + gap), y + 5, small, 2, 1f - cd, cd > 0 ? 0xFF9A9A9A : 0xFFFFFFFF);
        }
    }

    private static void bar(GuiGraphics g, int x, int y, int w, int h, float fill, int color) {
        g.fill(x - 1, y - 1, x + w + 1, y + h + 1, 0x88000000);
        int fw = Math.round(w * Math.max(0f, Math.min(1f, fill)));
        if (fw > 0) g.fill(x, y, x + fw, y + h, color);
    }
}
