package dev.bgcombat.client.hud;

import dev.bgcombat.client.ClientCombatController;
import dev.bgcombat.combat.DashDirection;
import dev.bgcombat.config.CombatConfig;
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
        if (mc.player == null || mc.options.hideGui || !c.isActive()) return;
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

        // ability 1 (Explosive Punch): a square slot left of the dashes, key letter or seconds left
        int ax = x0 - 24 - GAP, ay = labelY - 1, as = 22;
        float acd = c.abilityCooldownFraction();
        g.fill(ax - 1, ay - 1, ax + as + 1, ay + as + 1, BACK);
        if (acd > 0f) {
            int fh = Math.round(as * (1f - acd));
            g.fill(ax, ay + as - fh, ax + as, ay + as, CHARGING);
            String s = String.format(Locale.ROOT, "%.0f", Math.ceil(c.abilityCooldownSeconds()));
            g.drawString(font, s, ax + as / 2 - font.width(s) / 2, ay + 7, 0xFFFFFFFF, true);
        } else {
            g.fill(ax, ay, ax + as, ay + as, 0xFFE8541E);
            g.fill(ax, ay, ax + as, ay + 2, READY_TOP);
            String key = dev.bgcombat.client.KeybindManager.ABILITY_1.getTranslatedKeyMessage().getString().toUpperCase(Locale.ROOT);
            if (key.length() > 2) key = key.substring(0, 2);
            g.drawString(font, key, ax + as / 2 - font.width(key) / 2, ay + 7, 0xFFFFFFFF, true);
        }

        // ability 2 (Explosive Pursuit & Grab): a square slot right of the dashes; flashes while X can start the pursuit
        int bx = x0 + total + GAP + 2, by = ay;
        float bcd = c.ability2CooldownFraction();
        boolean window = dev.bgcombat.client.ClientPursuitGrab.windowOpen();
        g.fill(bx - 1, by - 1, bx + as + 1, by + as + 1, window && (System.currentTimeMillis() / 120) % 2 == 0 ? 0xFFFFFFFF : BACK);
        String key2 = dev.bgcombat.client.KeybindManager.ABILITY_2.getTranslatedKeyMessage().getString().toUpperCase(Locale.ROOT);
        if (key2.length() > 2) key2 = key2.substring(0, 2);
        if (window) {
            g.fill(bx, by, bx + as, by + as, 0xFFFFC23A);
            g.drawString(font, key2 + "!", bx + as / 2 - font.width(key2 + "!") / 2, by + 7, 0xFF000000, false);
            // time left for the second press: a bar under the slot
            float left = dev.bgcombat.client.ClientPursuitGrab.windowLeft();
            g.fill(bx - 1, by + as + 2, bx + as + 1, by + as + 5, BACK);
            g.fill(bx, by + as + 3, bx + Math.round(as * left), by + as + 4, 0xFFFFC23A);
        } else if (bcd > 0f) {
            int fh = Math.round(as * (1f - bcd));
            g.fill(bx, by + as - fh, bx + as, by + as, CHARGING);
            String s = String.format(Locale.ROOT, "%.0f", Math.ceil(c.ability2CooldownSeconds()));
            g.drawString(font, s, bx + as / 2 - font.width(s) / 2, by + 7, 0xFFFFFFFF, true);
        } else {
            g.fill(bx, by, bx + as, by + as, 0xFFE8541E);
            g.fill(bx, by, bx + as, by + 2, READY_TOP);
            g.drawString(font, key2, bx + as / 2 - font.width(key2) / 2, by + 7, 0xFFFFFFFF, true);
        }

        // ability 3 (Explosive Slam): right of slot 2
        int cx = bx + as + GAP, cy = ay;
        float ccd = c.ability3CooldownFraction();
        g.fill(cx - 1, cy - 1, cx + as + 1, cy + as + 1, BACK);
        String key3 = dev.bgcombat.client.KeybindManager.ABILITY_3.getTranslatedKeyMessage().getString().toUpperCase(Locale.ROOT);
        if (key3.length() > 2) key3 = key3.substring(0, 2);
        if (ccd > 0f) {
            int fh = Math.round(as * (1f - ccd));
            g.fill(cx, cy + as - fh, cx + as, cy + as, CHARGING);
            String s = String.format(Locale.ROOT, "%.0f", Math.ceil(c.ability3CooldownSeconds()));
            g.drawString(font, s, cx + as / 2 - font.width(s) / 2, cy + 7, 0xFFFFFFFF, true);
        } else {
            g.fill(cx, cy, cx + as, cy + as, 0xFFE8541E);
            g.fill(cx, cy, cx + as, cy + 2, READY_TOP);
            g.drawString(font, key3, cx + as / 2 - font.width(key3) / 2, cy + 7, 0xFFFFFFFF, true);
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
