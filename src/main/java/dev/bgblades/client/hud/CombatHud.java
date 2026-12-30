package dev.bgblades.client.hud;

import dev.bgblades.client.ClientCombatController;
import dev.bgblades.combat.DashDirection;
import dev.bgblades.config.CombatConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraftforge.client.gui.overlay.ForgeGui;

import java.util.Locale;

/**
 * Combat HUD, bottom centre above the hotbar (and above hearts / armour): one slot per dash direction
 * (left, forward, back, right) with an arrow and its cooldown bar - the seconds left are written instead of the
 * arrow while it recharges - and the guard bar under them. Only in combat mode.
 */
public final class CombatHud {
    private static final int SLOT_W = 34, SLOT_H = 6, GAP = 6;
    private static final int READY = 0xFFFFA83A, READY_TOP = 0xFFFFE2A6, CHARGING = 0xFF7A7A7A, BACK = 0xA0000000;
    private static final DashDirection[] ORDER = {DashDirection.LEFT, DashDirection.FORWARD, DashDirection.BACK, DashDirection.RIGHT};

    private CombatHud() {}

    public static void render(ForgeGui gui, GuiGraphics g, float partialTick, int width, int height) {
        Minecraft mc = Minecraft.getInstance();
        ClientCombatController c = ClientCombatController.INSTANCE;
        if (mc.player == null || mc.options.hideGui || !c.isActive() || dev.bgblades.client.CamLock.filming()) return;
        Font font = mc.font;
        int total = SLOT_W * ORDER.length + GAP * (ORDER.length - 1);
        int x0 = width / 2 - total / 2;
        int barY = height - 66;      // above the hotbar, the hearts and the armour row
        int labelY = barY - 10;

        for (int i = 0; i < ORDER.length; i++) {
            DashDirection dir = ORDER[i];
            int x = x0 + i * (SLOT_W + GAP);
            float cd = c.dashCooldownFraction(dir);
            int mid = x + SLOT_W / 2;
            if (cd > 0f) {
                String s = String.format(Locale.ROOT, "%.1f", c.dashCooldownSeconds(dir));
                g.drawString(font, s, mid - font.width(s) / 2, labelY, 0xFFB0B0B0, true);
            } else {
                arrow(g, dir, mid, labelY + 4, 0xFFFFFFFF);
            }
            // bar: dark frame, fill grows while it recharges, orange when ready
            g.fill(x - 1, barY - 1, x + SLOT_W + 1, barY + SLOT_H + 1, BACK);
            int fw = Math.round(SLOT_W * (1f - cd));
            if (cd > 0f) {
                if (fw > 0) g.fill(x, barY, x + fw, barY + SLOT_H, CHARGING);
            } else {
                g.fill(x, barY, x + SLOT_W, barY + SLOT_H, READY);
                g.fill(x, barY, x + SLOT_W, barY + 1, READY_TOP);
            }
        }

        // ability 1 (Z): a square slot right of the dashes, the seconds left while it recharges (the blade demon's)
        int ax = x0 + total + GAP + 2, asz = 16, ay = barY - 10;
        boolean nul = dev.bgblades.client.ClientCharacters.of(mc.player) == dev.bgblades.combat.CharacterType.GOJO;
        boolean genos = dev.bgblades.client.ClientCharacters.of(mc.player) == dev.bgblades.combat.CharacterType.GENOS;
        int has = dev.bgblades.client.ClientCharacters.of(mc.player).abilities();
        if (has > 0) {
            // 0.57: Akaza's ability 1 (Z); 0.63: and ability 2 (X) next to it; 0.69: and 3 (C); 0.71: and 4 (G)
            var cfg = dev.bgblades.config.CombatConfig.get();
            for (int k = 0; k < has; k++) {
                int left = k == 0 ? dev.bgblades.client.fx.AkazaFx.cooldown(0) : k == 1 ? dev.bgblades.client.fx.AkazaFx.cooldown(1)
                        : k == 2 ? dev.bgblades.client.fx.AkazaFx.cooldown(2) : dev.bgblades.client.fx.AkazaFx.cooldown(3);
                float full = Math.max(dev.bgblades.combat.MoveRules.ticks(genos ? k == 0 ? cfg.genosS1CooldownTicks : k == 1 ? UltimateHud.running() ? cfg.genosU2CooldownTicks : cfg.genosS2CooldownTicks : k == 2 ? UltimateHud.running() ? cfg.genosU3CooldownTicks : cfg.genosS3CooldownTicks : UltimateHud.running() ? cfg.genosU4CooldownTicks : cfg.genosS4CooldownTicks : nul ? k == 0 ? cfg.gojoS1CooldownTicks : k == 1 ? UltimateHud.running() ? cfg.gojoU2CooldownTicks : cfg.gojoS2CooldownTicks : k == 2 ? cfg.gojoS3CooldownTicks : UltimateHud.running() ? cfg.gojoU4CooldownTicks : cfg.gojoS4CooldownTicks : k == 0 ? UltimateHud.running() ? cfg.srU1CooldownTicks : cfg.srS1CooldownTicks : k == 1 ? UltimateHud.running() ? cfg.srU2CooldownTicks : cfg.srS2CooldownTicks : k == 2 ? UltimateHud.running() ? cfg.srU3CooldownTicks : cfg.srS3CooldownTicks : UltimateHud.running() ? cfg.srU4CooldownTicks : cfg.srDragonsOnG ? cfg.srS4CooldownTicks : cfg.srS5CooldownTicks), left);
                int bx = ax + k * (asz + 6);
                String key = k == 0 ? "Z" : k == 1 ? "X" : k == 2 ? "C" : "G";
                g.fill(bx - 1, ay - 1, bx + asz + 1, ay + asz + 1, BACK);
                int flies = genos && k == 1 ? dev.bgblades.client.fx.GenosFlyFx.left(mc.player) : 0;
                if (flies > 0) { // (0.233: he flies: the key again = the blast; it runs out from the top)
                    int gone = Math.round(asz * (1f - Math.min(1f, flies / (float) dev.bgblades.combat.GenosFlySystem.FLY)));
                    g.fill(bx - 2, ay - 2, bx + asz + 2, ay + asz + 2, READY_TOP);
                    g.fill(bx, ay, bx + asz, ay + asz, 0xFF26262A);
                    g.fill(bx, ay + gone, bx + asz, ay + asz, READY);
                    g.drawString(font, key, bx + asz / 2 - font.width(key) / 2, ay + 4, 0xFFFFFFFF, true);
                } else if (genos && k == 1 && dev.bgblades.client.fx.GenosBlazeFx.canHurl(mc.player)) { // (0.232: pressed now it sends the arm after the target, recharged or not)
                    g.fill(bx - 2, ay - 2, bx + asz + 2, ay + asz + 2, READY_TOP);
                    g.fill(bx, ay, bx + asz, ay + asz, READY);
                    g.drawString(font, key, bx + asz / 2 - font.width(key) / 2, ay + 4, 0xFFFFFFFF, true);
                } else if (left >= dev.bgblades.client.fx.AkazaFx.USED) { // (0.146: once in an ultimate)
                    g.fill(bx, ay, bx + asz, ay + asz, 0xFF26262A);
                    g.drawString(font, "-", bx + asz / 2 - font.width("-") / 2, ay + 4, 0xFF8A8A90, true);
                } else if (left > 0) {
                    int fh = Math.round(asz * (1f - left / full));
                    if (fh > 0) g.fill(bx, ay + asz - fh, bx + asz, ay + asz, CHARGING);
                    String sz = String.valueOf((left + 19) / 20);
                    g.drawString(font, sz, bx + asz / 2 - font.width(sz) / 2, ay + 4, 0xFFFFFFFF, true);
                } else {
                    g.fill(bx, ay, bx + asz, ay + asz, 0xFF0A1A2C);
                    g.fill(bx, ay, bx + asz, ay + 1, 0xFF40C0FF);
                    // 0.73: this key has another ability while the ultimate runs
                    if (UltimateHud.running() && (!genos || k >= 2)) { // (0.242: and the fourth of Genos') // (0.240: the third of Genos'; 0.234: Genos' keys stay the same; 0.131: Gojo's keys stay the same; 0.146: but the first; 0.163: and the third; 0.188: and the second; 0.190: and the fourth)
                        g.fill(bx, ay, bx + asz, ay + asz, 0xFF4A0A66);
                        g.renderOutline(bx - 1, ay - 1, asz + 2, asz + 2, 0xFFE060FF);
                    }
                    g.drawString(font, key, bx + asz / 2 - font.width(key) / 2, ay + 4, 0xFFFFFFFF, true);
                }
            }
        }

        float guard = c.guard() / CombatConfig.get().guardMax;
        int gy = barY + SLOT_H + 4;
        g.fill(x0 - 1, gy - 1, x0 + total + 1, gy + 3 + 1, BACK);
        int gw = Math.round(total * Math.max(0f, Math.min(1f, guard)));
        if (gw > 0) g.fill(x0, gy, x0 + gw, gy + 3, guard < 0.34f ? 0xFFE0453A : 0xFF4AA8FF);
    }

    /** Small pixel arrow (7 px) centred on (cx, cy). */
    private static void arrow(GuiGraphics g, DashDirection dir, int cx, int cy, int color) {
        for (int k = 0; k < 4; k++) {
            switch (dir) {
                case FORWARD -> g.fill(cx - k, cy - 2 + k, cx + k + 1, cy - 1 + k, color);
                case BACK -> g.fill(cx - k, cy + 1 - k, cx + k + 1, cy + 2 - k, color);
                case LEFT -> g.fill(cx - 2 + k, cy - k, cx - 1 + k, cy + k + 1, color);
                case RIGHT -> g.fill(cx + 1 - k, cy - k, cx + 2 - k, cy + k + 1, color);
            }
        }
    }
}
