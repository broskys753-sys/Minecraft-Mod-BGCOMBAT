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

        // ability 1 (Z): a square slot right of the dashes, the seconds left while it recharges (the blade demon's)
        int ax = x0 + total + GAP + 2, asz = 16, ay = barY - 10;
        boolean abilities = dev.bgblades.client.ClientCharacters.of(net.minecraft.client.Minecraft.getInstance().player)
                == dev.bgblades.combat.CharacterType.BLADES;
        if (dev.bgblades.client.ClientCharacters.isSeiran(net.minecraft.client.Minecraft.getInstance().player)) {
            // 0.57: Seiran's ability 1 (Z); 0.63: and ability 2 (X) next to it
            for (int k = 0; k < 2; k++) {
                int left = k == 0 ? dev.bgblades.client.fx.SeiranFx.cooldownLeft() : dev.bgblades.client.fx.SeiranFx.cooldown2Left();
                float full = Math.max(k == 0 ? dev.bgblades.config.CombatConfig.get().srS1CooldownTicks : dev.bgblades.config.CombatConfig.get().srS2CooldownTicks, left);
                int bx = ax + k * (asz + 6);
                String key = k == 0 ? "Z" : "X";
                g.fill(bx - 1, ay - 1, bx + asz + 1, ay + asz + 1, BACK);
                if (left > 0) {
                    int fh = Math.round(asz * (1f - left / full));
                    if (fh > 0) g.fill(bx, ay + asz - fh, bx + asz, ay + asz, CHARGING);
                    String sz = String.valueOf((left + 19) / 20);
                    g.drawString(font, sz, bx + asz / 2 - font.width(sz) / 2, ay + 4, 0xFFFFFFFF, true);
                } else {
                    g.fill(bx, ay, bx + asz, ay + asz, 0xFF0A1A2C);
                    g.fill(bx, ay, bx + asz, ay + 1, 0xFF40C0FF);
                    g.drawString(font, key, bx + asz / 2 - font.width(key) / 2, ay + 4, 0xFFFFFFFF, true);
                }
            }
        }
        if (dev.bgblades.client.ClientCharacters.isMalakor(net.minecraft.client.Minecraft.getInstance().player)) {
            // Malakor: ability 1 (Z), the eye gouge
            float mcd = dev.bgblades.client.ClientMkStrike.cooldownFraction();
            g.fill(ax - 1, ay - 1, ax + asz + 1, ay + asz + 1, BACK);
            if (mcd > 0f) {
                int fh = Math.round(asz * (1f - mcd));
                if (fh > 0) g.fill(ax, ay + asz - fh, ax + asz, ay + asz, CHARGING);
                String sm = String.valueOf((dev.bgblades.client.ClientMkStrike.cooldownLeft() + 19) / 20);
                g.drawString(font, sm, ax + asz / 2 - font.width(sm) / 2, ay + 4, 0xFFFFFFFF, true);
            } else {
                g.fill(ax, ay, ax + asz, ay + asz, 0xFF0A0A0C);
                g.fill(ax, ay, ax + asz, ay + 1, 0xFFB01020);
                g.drawString(font, "Z", ax + asz / 2 - font.width("Z") / 2, ay + 4, 0xFFFFFFFF, true);
            }
            // ability 2 (X), the storm of cuts, next to it
            int mx = ax + asz + 4;
            float scd = dev.bgblades.client.ClientMkStorm.cooldownFraction();
            g.fill(mx - 1, ay - 1, mx + asz + 1, ay + asz + 1, BACK);
            if (scd > 0f) {
                int fh = Math.round(asz * (1f - scd));
                if (fh > 0) g.fill(mx, ay + asz - fh, mx + asz, ay + asz, CHARGING);
                String sx = String.valueOf((dev.bgblades.client.ClientMkStorm.cooldownLeft() + 19) / 20);
                g.drawString(font, sx, mx + asz / 2 - font.width(sx) / 2, ay + 4, 0xFFFFFFFF, true);
            } else {
                g.fill(mx, ay, mx + asz, ay + asz, 0xFF0A0A0C);
                g.fill(mx, ay, mx + asz, ay + 1, 0xFFB01020);
                g.drawString(font, "X", mx + asz / 2 - font.width("X") / 2, ay + 4, 0xFFFFFFFF, true);
            }
            // ability 3 (C), the reaping
            int cx = mx + asz + 4;
            float rcd = dev.bgblades.client.ClientMkReaper.cooldownFraction();
            g.fill(cx - 1, ay - 1, cx + asz + 1, ay + asz + 1, BACK);
            if (rcd > 0f) {
                int fh = Math.round(asz * (1f - rcd));
                if (fh > 0) g.fill(cx, ay + asz - fh, cx + asz, ay + asz, CHARGING);
                String sc = String.valueOf((dev.bgblades.client.ClientMkReaper.cooldownLeft() + 19) / 20);
                g.drawString(font, sc, cx + asz / 2 - font.width(sc) / 2, ay + 4, 0xFFFFFFFF, true);
            } else {
                g.fill(cx, ay, cx + asz, ay + asz, 0xFF0A0A0C);
                g.fill(cx, ay, cx + asz, ay + 1, 0xFFB01020);
                g.drawString(font, "C", cx + asz / 2 - font.width("C") / 2, ay + 4, 0xFFFFFFFF, true);
            }
            // ability 4 (G), the counter
            int gx = cx + asz + 4;
            float gcd = dev.bgblades.client.ClientMkCounter.cooldownFraction();
            g.fill(gx - 1, ay - 1, gx + asz + 1, ay + asz + 1, BACK);
            if (gcd > 0f) {
                int fh = Math.round(asz * (1f - gcd));
                if (fh > 0) g.fill(gx, ay + asz - fh, gx + asz, ay + asz, CHARGING);
                String sg = String.valueOf((dev.bgblades.client.ClientMkCounter.cooldownLeft() + 19) / 20);
                g.drawString(font, sg, gx + asz / 2 - font.width(sg) / 2, ay + 4, 0xFFFFFFFF, true);
            } else {
                g.fill(gx, ay, gx + asz, ay + asz, 0xFF0A0A0C);
                g.fill(gx, ay, gx + asz, ay + 1, 0xFFB01020);
                g.drawString(font, "G", gx + asz / 2 - font.width("G") / 2, ay + 4, 0xFFFFFFFF, true);
            }
        }
        if (abilities) {
        float acd = dev.bgblades.client.ClientSlash.cooldownFraction();
        g.fill(ax - 1, ay - 1, ax + asz + 1, ay + asz + 1, BACK);
        if (acd > 0f) {
            int fh = Math.round(asz * (1f - acd));
            if (fh > 0) g.fill(ax, ay + asz - fh, ax + asz, ay + asz, CHARGING);
            String s = String.valueOf((dev.bgblades.client.ClientSlash.cooldownLeft() + 19) / 20);
            g.drawString(font, s, ax + asz / 2 - font.width(s) / 2, ay + 4, 0xFFFFFFFF, true);
        } else {
            g.fill(ax, ay, ax + asz, ay + asz, 0xFF8A0A12);
            g.fill(ax, ay, ax + asz, ay + 1, 0xFFE0404A);
            g.drawString(font, "Z", ax + asz / 2 - font.width("Z") / 2, ay + 4, 0xFFFFFFFF, true);
        }
        // ability 2 (X), next to it
        int bx = ax + asz + 4;
        float bcd = dev.bgblades.client.ClientSpin.cooldownFraction();
        g.fill(bx - 1, ay - 1, bx + asz + 1, ay + asz + 1, BACK);
        if (bcd > 0f) {
            int fh = Math.round(asz * (1f - bcd));
            if (fh > 0) g.fill(bx, ay + asz - fh, bx + asz, ay + asz, CHARGING);
            String s2 = String.valueOf((dev.bgblades.client.ClientSpin.cooldownLeft() + 19) / 20);
            g.drawString(font, s2, bx + asz / 2 - font.width(s2) / 2, ay + 4, 0xFFFFFFFF, true);
        } else {
            g.fill(bx, ay, bx + asz, ay + asz, 0xFF2A2A30);
            g.fill(bx, ay, bx + asz, ay + 1, 0xFF9A9AA4);
            g.drawString(font, "X", bx + asz / 2 - font.width("X") / 2, ay + 4, 0xFFFFFFFF, true);
        }
        // ability 3 (C), next to it
        int cx3 = bx + asz + 4;
        float ccd = dev.bgblades.client.ClientLeap.cooldownFraction();
        g.fill(cx3 - 1, ay - 1, cx3 + asz + 1, ay + asz + 1, BACK);
        if (ccd > 0f) {
            int fh = Math.round(asz * (1f - ccd));
            if (fh > 0) g.fill(cx3, ay + asz - fh, cx3 + asz, ay + asz, CHARGING);
            String s3 = String.valueOf((dev.bgblades.client.ClientLeap.cooldownLeft() + 19) / 20);
            g.drawString(font, s3, cx3 + asz / 2 - font.width(s3) / 2, ay + 4, 0xFFFFFFFF, true);
        } else {
            g.fill(cx3, ay, cx3 + asz, ay + asz, 0xFF101014);
            g.fill(cx3, ay, cx3 + asz, ay + 1, 0xFF5A5A70);
            g.drawString(font, "C", cx3 + asz / 2 - font.width("C") / 2, ay + 4, 0xFFFFFFFF, true);
        }
        // ability 4 (G), next to it
        int gx4 = cx3 + asz + 4;
        float gcd = dev.bgblades.client.ClientWings.cooldownFraction();
        g.fill(gx4 - 1, ay - 1, gx4 + asz + 1, ay + asz + 1, BACK);
        if (gcd > 0f) {
            int fh = Math.round(asz * (1f - gcd));
            if (fh > 0) g.fill(gx4, ay + asz - fh, gx4 + asz, ay + asz, CHARGING);
            String s4 = String.valueOf((dev.bgblades.client.ClientWings.cooldownLeft() + 19) / 20);
            g.drawString(font, s4, gx4 + asz / 2 - font.width(s4) / 2, ay + 4, 0xFFFFFFFF, true);
        } else {
            g.fill(gx4, ay, gx4 + asz, ay + asz, 0xFF3A3A44);
            g.fill(gx4, ay, gx4 + asz, ay + 1, 0xFFDADAE6);
            g.drawString(font, "G", gx4 + asz / 2 - font.width("G") / 2, ay + 4, 0xFFFFFFFF, true);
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
