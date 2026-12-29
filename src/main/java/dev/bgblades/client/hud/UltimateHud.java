package dev.bgblades.client.hud;

import dev.bgblades.client.ClientCharacters;
import dev.bgblades.client.ClientCombatController;
import dev.bgblades.client.KeybindManager;
import dev.bgblades.client.CamLock;
import dev.bgblades.client.fx.SrUltFx;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraftforge.client.gui.overlay.ForgeGui;

/**
 * 0.72: the bar of the ultimate, under the health bar and as wide (where the hotbar is when he is not transformed). It
 * fills with the blows that land (SrUltimateSystem), the percentage written in it; full, the key that calls the ultimate
 * up is in the middle of it; while the ultimate runs it empties, the seconds left in it.
 */
public final class UltimateHud {
    private static final int W = 182, H = 13;
    private static float charge, shown;
    private static int total = 1500;
    private static long until;
    private static long lastFrame;
    private static boolean draining;
    /** 0.164: no time left, but he is in his domain: it goes on till that breaks. */
    private static boolean over;
    /** 0.198: it runs till the key is pressed again (game rule ultimateType). */
    private static boolean endless;

    private UltimateHud() {}

    /** From the server. */
    public static void set(float percent, int left, int of, boolean noEnd) {
        // (0.91: a few percent less at a time: it is running down, another character has been chosen)
        draining = percent < charge ? charge - percent < 6f : draining && percent == charge && shown > charge / 100f;
        charge = percent;
        total = Math.max(1, of);
        over = left < 0;
        endless = noEnd;
        Minecraft mc = Minecraft.getInstance();
        until = left > 0 && mc.level != null ? mc.level.getGameTime() + left : 0;
    }

    public static boolean ready() {
        return charge >= 100f && until == 0 && !over && !endless && !locked();
    }

    public static boolean endless() {
        return endless;
    }

    /** For the test run's log. */
    public static String debug() {
        return String.format(java.util.Locale.ROOT, "%.1f%% shown=%.1f%%", charge, shown * 100f);
    }

    /** The ultimate is on (its abilities are on the keys). */
    public static boolean running() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level != null && (over || endless || until > 0 && mc.level.getGameTime() < until);
    }

    public static void render(ForgeGui gui, GuiGraphics g, float partialTick, int width, int height) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.options.hideGui || !ClientCombatController.INSTANCE.isTransformed()
                || !ClientCharacters.of(mc.player).ultimate()
                || mc.player.isSpectator() || CamLock.filming()) return;
        if (locked() && !running() && !SrUltFx.playing(mc.player) && !dev.bgblades.client.fx.GojoHonoredFx.playing(mc.player) && !dev.bgblades.client.fx.GenosUltFx.playing(mc.player)) {
            shown = 0;
            chained(g, width / 2 - W / 2, height - 19);
            return;
        }
        long now = net.minecraft.Util.getMillis();
        float dt = Math.min(0.1f, (now - lastFrame) / 1000f);
        lastFrame = now;
        float left = until == 0 ? 0 : Math.max(0, until - mc.level.getGameTime() - partialTick);
        boolean on = left > 0 || over || endless, film = SrUltFx.playing(mc.player) || dev.bgblades.client.fx.GojoHonoredFx.playing(mc.player) || dev.bgblades.client.fx.GenosUltFx.playing(mc.player);
        float want = endless ? 1f : on ? left / total : film ? 1f : charge / 100f;
        // (eases up to what was gained; the rest at once)
        if (want >= shown || on || film) draining = false;
        shown = draining ? Math.max(want, shown - Math.max(0.6f, (shown - want) * 14f) * dt) : on || film || want < shown ? want : Math.min(want, shown + Math.max(0.15f * dt, (want - shown) * 7f * dt));

        int x = width / 2 - W / 2, y = height - 19;
        boolean ready = ready();
        float beat = 0.5f + 0.5f * Mth.sin(now / 190f);
        // 0.155: Gojo's in the light blue of the fire on his fists (the tones of shaders/core/gojo_flame.fsh; the user's wish)
        boolean azure = ClientCharacters.of(mc.player) == dev.bgblades.combat.CharacterType.GOJO;
        // 0.234: Genos' in the colours of his fire
        boolean fire = ClientCharacters.of(mc.player) == dev.bgblades.combat.CharacterType.GENOS;
        int low = fire ? 0xFFC2330A : azure ? 0xFF1FA8FF : 0xFF0B3CB4, high = fire ? 0xFFFFB02A : azure ? 0xFF61E0FF : 0xFF28C8FF, rim = fire ? 0xFFF07A18 : azure ? 0xFF1FA8FF : 0xFF1C78D8;
        int frame = ready ? mix(fire ? 0xFFFF8A1E : azure ? 0xFF61E0FF : 0xFF1E9CFF, fire ? 0xFFFFF3D0 : 0xFFE4FBFF, beat) : on ? rim : 0xFF000000;
        g.fill(x - 1, y - 1, x + W + 1, y + H + 1, frame);
        g.fill(x, y, x + W, y + H, fire ? 0xFF180A05 : 0xFF050B18);
        int fw = Math.round(W * Mth.clamp(shown, 0f, 1f));
        if (fw > 0) {
            // deep blue to light, column by column; a glint running along it when it is full or running
            float run = (now % 1600) / 1600f * (W + 60) - 30;
            for (int i = 0; i < fw; i += 2) {
                int c = mix(low, high, i / (float) W);
                if (ready) c = mix(c, fire ? 0xFFFFE9A0 : azure ? 0xFFC2FAFF : 0xFF9AF0FF, 0.35f * beat);
                if (ready || on) c = mix(c, 0xFFFFFFFF, 0.65f * Math.max(0, 1 - Math.abs(i - run) / 14f));
                g.fill(x + i, y, Math.min(x + i + 2, x + fw), y + H, c);
            }
            g.fill(x, y, x + fw, y + 1, fire ? 0x80FFF2D0 : 0x80E0FAFF);
            g.fill(x, y + H - 2, x + fw, y + H, fire ? 0x60400800 : azure ? 0x500A66F2 : 0x60000830);
            if (fw < W) g.fill(x + fw - 1, y, x + fw, y + H, fire ? 0xFFFFF6DC : 0xFFE6FCFF);
        }
        // a mark every quarter
        for (int i = 1; i < 4; i++) g.fill(x + W * i / 4, y, x + W * i / 4 + 1, y + H, 0x50000000);
        Font font = mc.font;
        int cx = width / 2, ty = y + (H - 7) / 2;
        if (endless) centred(g, font, "\u221E", cx, ty);
        else if (on) centred(g, font, String.valueOf((int) Math.ceil(left / 20f)), cx, ty);
        else if (ready) {
            // the key, drawn as one
            String key = KeybindManager.ULTIMATE.getTranslatedKeyMessage().getString().toUpperCase(java.util.Locale.ROOT);
            int kw = Math.max(13, font.width(key) + 8);
            g.fill(cx - kw / 2 - 1, y - 2, cx - kw / 2 + kw + 1, y + H + 2, mix(fire ? 0xFF502008 : 0xFF0A2A50, 0xFFFFFFFF, 0.35f + 0.65f * beat));
            g.fill(cx - kw / 2, y - 1, cx - kw / 2 + kw, y + H + 1, fire ? 0xFF2A1007 : 0xFF07142A);
            g.fill(cx - kw / 2, y + H - 1, cx - kw / 2 + kw, y + H + 1, rim);
            g.drawString(font, key, cx - font.width(key) / 2, ty, 0xFFFFFFFF, true);
        } else if (!film) {
            // (0.83: Gojo's is THE HONORED ONE)
            g.drawString(font, Component.translatable(ClientCharacters.of(mc.player) == dev.bgblades.combat.CharacterType.GOJO ? "hud.bgblades.ultimate_gojo" : "hud.bgblades.ultimate"), x + 4, ty, fire ? 0xFFFFE6C0 : azure ? 0xFFFFFFFF : 0xFFBFDFFF, true);
            // (a decimal, so that every blow is seen going in)
            float c = draining ? Math.round(shown * 100f) : Math.round(Math.min(charge, shown * 100f + 0.05f) * 10f) / 10f;
            String s = (c == (int) c ? String.valueOf((int) c) : String.format(java.util.Locale.ROOT, "%.1f", c)) + "%";
            g.drawString(font, s, x + W - 4 - font.width(s), ty, 0xFFFFFFFF, true);
        }
    }

    /** 0.198: there is no ultimate in this world (game rule ultimateType none). */
    private static boolean locked() {
        return dev.bgblades.combat.MoveRules.ultimate == dev.bgblades.registry.UltimateRule.Kind.NONE;
    }

    /** The empty bar, locked: a grey padlock in the middle, held by four chains, one from every corner of the bar. */
    private static void chained(GuiGraphics g, int x, int y) {
        g.fill(x - 1, y - 1, x + W + 1, y + H + 1, 0xFF000000);
        g.fill(x, y, x + W, y + H, 0xFF17181B);
        g.fill(x, y, x + W, y + 1, 0xFF25272B);
        float cx = x + W / 2f, cy = y + H / 2f;
        for (int side = -1; side <= 1; side += 2) for (int up = -1; up <= 1; up += 2)
            chain(g, cx + side * W / 2f, cy + up * (H / 2f - 1.5f), cx + side * 6, cy + up * 2.5f + 1);
        // the padlock: shackle, body, keyhole
        int lx = x + W / 2 - 7, ly = y - 5;
        g.fill(lx + 2, ly, lx + 12, ly + 9, 0xFF0B0C0E);
        g.fill(lx + 1, ly + 1, lx + 13, ly + 9, 0xFF0B0C0E);
        g.fill(lx + 3, ly + 1, lx + 11, ly + 3, 0xFFB4B8BE);
        g.fill(lx + 2, ly + 2, lx + 4, ly + 9, 0xFFB4B8BE);
        g.fill(lx + 10, ly + 2, lx + 12, ly + 9, 0xFF7C8087);
        g.fill(lx + 4, ly + 3, lx + 10, ly + 8, 0xFF17181B);
        g.fill(lx - 1, ly + 7, lx + 15, ly + 20, 0xFF0B0C0E);
        g.fill(lx, ly + 8, lx + 14, ly + 19, 0xFF8D9198);
        g.fill(lx, ly + 8, lx + 14, ly + 9, 0xFFC3C7CD);
        g.fill(lx, ly + 9, lx + 1, ly + 19, 0xFFA9ADB4);
        g.fill(lx + 13, ly + 9, lx + 14, ly + 19, 0xFF676B72);
        g.fill(lx, ly + 18, lx + 14, ly + 19, 0xFF5A5E65);
        g.fill(lx + 5, ly + 11, lx + 9, ly + 14, 0xFF15161A);
        g.fill(lx + 6, ly + 14, lx + 8, ly + 17, 0xFF15161A);
    }

    /** A chain between two points: links seen from the front and from the side in turn. */
    private static void chain(GuiGraphics g, float x0, float y0, float x1, float y1) {
        float dx = x1 - x0, dy = y1 - y0, length = Mth.sqrt(dx * dx + dy * dy);
        int links = Math.round(length / 4f);
        g.pose().pushPose();
        g.pose().translate(x0, y0, 0);
        g.pose().mulPose(com.mojang.math.Axis.ZP.rotation((float) Mth.atan2(dy, dx)));
        g.pose().scale(length / (links * 4f), 1, 1);
        for (int i = 0; i < links; i++) {
            int a = i * 4;
            if (i % 2 == 0) {
                // (a ring: rim, light above, the hole)
                g.fill(a - 1, -2, a + 5, 2, 0xFF0B0C0E);
                g.fill(a, -2, a + 4, -1, 0xFFB4B8BE);
                g.fill(a, 1, a + 4, 2, 0xFF6E727A);
                g.fill(a - 1, -1, a, 1, 0xFF9A9EA5);
                g.fill(a + 4, -1, a + 5, 1, 0xFF82868D);
            } else g.fill(a - 1, -1, a + 5, 1, 0xFF8D9198);
        }
        g.pose().popPose();
    }

    private static void centred(GuiGraphics g, Font font, String s, int cx, int y) {
        g.drawString(font, s, cx - font.width(s) / 2, y, 0xFFFFFFFF, true);
    }

    private static int mix(int a, int b, float k) {
        k = Mth.clamp(k, 0f, 1f);
        int out = 0;
        for (int i = 0; i < 32; i += 8) out |= Math.round(Mth.lerp(k, a >>> i & 255, b >>> i & 255)) << i;
        return out;
    }
}
