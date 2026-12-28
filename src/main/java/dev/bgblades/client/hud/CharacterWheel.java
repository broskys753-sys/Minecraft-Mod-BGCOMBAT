package dev.bgblades.client.hud;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.bgblades.BGBlades;
import dev.bgblades.client.ClientCharacters;
import dev.bgblades.client.ClientCombatController;
import dev.bgblades.client.KeybindManager;
import dev.bgblades.combat.CharacterType;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/**
 * 0.84: the wheel of the characters, up while V is held: the mouse picks a slice, letting go of the key makes him that
 * character (in the middle, or with Esc: nothing changes). One slice each: Akaza up on the left, Gojo up on the right, Igris (0.144) on the right, Genos (0.203) at the bottom right, Default (0.85) at the bottom left, Muichiro (0.169) on the left; icons (0.156): the models themselves, tools/wheelicons.py and igrisskin.py; Steve: SteveIcon.
 */
public final class CharacterWheel extends Screen {
    private static final CharacterType[] ALL = {CharacterType.AKAZA, CharacterType.GOJO, CharacterType.IGRIS, CharacterType.GENOS, CharacterType.DEFAULT, CharacterType.MUICHIRO};
    private static final float INNER = 30f, OUTER = 104f, ICON = 58f;
    private final long opened = Util.getMillis();
    private final float[] lit = new float[ALL.length];
    private long last = opened;
    private int over = -1;

    public CharacterWheel() {
        super(Component.translatable("screen.bgblades.characters"));
    }

    private static ResourceLocation icon(CharacterType c) {
        if (c == CharacterType.DEFAULT) return SteveIcon.get();
        return new ResourceLocation(BGBlades.MOD_ID, "textures/gui/character_" + c.name().toLowerCase(java.util.Locale.ROOT) + ".png");
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** Smaller where the window leaves no room for it. */
    private float fit() {
        return Mth.clamp((Math.min(width, height) - 72f) / (2f * (OUTER + 9f)), 0.4f, 1f);
    }

    /** The middle of a slice (radians, screen: + = clockwise); the first one on the left. */
    private static double middle(int i) {
        return -Math.PI / 2 + (i - 0.5) * Math.PI * 2 / ALL.length; // (the first two side by side on top)
    }

    /** The slice under this point, -1 = the hole in the middle. */
    int at(double mx, double my) {
        double dx = mx - width / 2.0, dy = my - height / 2.0;
        if (Math.hypot(dx, dy) < INNER * fit()) return -1;
        double step = Math.PI * 2 / ALL.length, a = Math.atan2(dy, dx) - middle(0) + step / 2;
        return (int) Math.floor(((a % (Math.PI * 2)) + Math.PI * 2) % (Math.PI * 2) / step) % ALL.length;
    }

    @Override
    public boolean keyReleased(int key, int scan, int mods) {
        if (!KeybindManager.TRANSFORM.matches(key, scan)) return super.keyReleased(key, scan, mods);
        choose();
        return true;
    }

    @Override
    public boolean mouseReleased(double x, double y, int button) {
        if (!KeybindManager.TRANSFORM.matchesMouse(button)) return super.mouseReleased(x, y, button);
        choose();
        return true;
    }

    private double[] pointed;

    /** The test run: the mouse this far from the middle. */
    public void point(double dx, double dy) {
        pointed = new double[]{width / 2.0 + dx, height / 2.0 + dy};
    }

    /** The key is let go: the slice under the mouse. */
    private void choose() {
        double x = minecraft.mouseHandler.xpos() * width / minecraft.getWindow().getScreenWidth();
        double y = minecraft.mouseHandler.ypos() * height / minecraft.getWindow().getScreenHeight();
        int i = pointed != null ? at(pointed[0], pointed[1]) : at(x, y);
        onClose();
        if (i >= 0 && minecraft.player != null) ClientCombatController.INSTANCE.pick(minecraft.player, ALL[i]);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        long now = Util.getMillis();
        float dt = Math.min(0.1f, (now - last) / 1000f), in = Mth.clamp((now - opened) / 140f, 0f, 1f);
        last = now;
        in = 1f - (1f - in) * (1f - in);
        int i = pointed != null ? at(pointed[0], pointed[1]) : at(mx, my);
        if (i != over) {
            over = i;
            if (i >= 0) minecraft.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK.value(), 1.6f, 0.15f));
        }
        g.fill(0, 0, width, height, (int) (110 * in) << 24);
        CharacterType mine = ClientCharacters.of(minecraft.player);
        float cx = width / 2f, cy = height / 2f, fit = fit(), inner = INNER * fit, outer = OUTER * fit;
        double step = Math.PI * 2 / ALL.length;
        for (int k = 0; k < ALL.length; k++) {
            lit[k] += ((k == over ? 1f : 0f) - lit[k]) * Math.min(1f, dt * 14f);
            float l = lit[k], out = (outer + 7f * l) * (0.8f + 0.2f * in);
            double a0 = middle(k) - step / 2, a1 = a0 + step, gap = 0.022;
            slice(g, cx, cy, inner, out, a0 + gap, a1 - gap, 0.03f + 0.05f * l, 0.04f + 0.16f * l, 0.07f + 0.32f * l, 0.80f * in);
            // its rim: pale blue, white under the mouse
            slice(g, cx, cy, out, out + 1.6f + 1.4f * l, a0 + gap, a1 - gap, 0.35f + 0.6f * l, 0.65f + 0.35f * l, 1f, (0.6f + 0.4f * l) * in);
            slice(g, cx, cy, inner - 1.5f, inner, a0 + gap, a1 - gap, 0.35f, 0.65f, 1f, 0.6f * in);
        }
        for (int k = 0; k < ALL.length; k++) {
            float size = ICON * fit * (1f + 0.12f * lit[k]) * in, r = (inner + outer) / 2f + 3f;
            float x = cx + (float) Math.cos(middle(k)) * r, y = cy + (float) Math.sin(middle(k)) * r - 5f;
            slice(g, x, y, 0, size / 2f + 1.5f, 0, Math.PI * 2, 0.35f + 0.6f * lit[k], 0.65f + 0.35f * lit[k], 1f, in);
            disc(g, icon(ALL[k]), x, y, size / 2f, in);
            Component name = Component.literal(ALL[k].displayName);
            int c = ALL[k] == mine ? 0x7FD4FF : 0xFFFFFF;
            g.drawString(font, name, Math.round(x - font.width(name) / 2f), Math.round(y + size / 2f + 4f), (int) (255 * Math.max(0.05f, in)) << 24 | c, true);
        }
        Component t = i >= 0 ? Component.literal(ALL[i].displayName) : Component.literal("...");
        g.drawCenteredString(font, t, width / 2, height / 2 - 4, 0xFFFFFFFF);
        g.drawCenteredString(font, title, width / 2, Math.round(cy - outer - 22f), 0xFFFFFFFF);
        g.drawCenteredString(font, Component.translatable("screen.bgblades.characters.hint", KeybindManager.TRANSFORM.getTranslatedKeyMessage()), width / 2, Math.round(cy + outer + 13f), 0xFFB8D8F0);
    }

    /** A piece of a ring in one colour. */
    private static void slice(GuiGraphics g, float cx, float cy, float r0, float r1, double a0, double a1, float r, float gr, float b, float a) {
        g.flush();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        Matrix4f m = g.pose().last().pose();
        BufferBuilder bb = Tesselator.getInstance().getBuilder();
        bb.begin(VertexFormat.Mode.TRIANGLE_STRIP, DefaultVertexFormat.POSITION_COLOR);
        int seg = Math.max(6, (int) ((a1 - a0) * 28));
        for (int i = 0; i <= seg; i++) {
            double t = a0 + (a1 - a0) * i / seg;
            float c = (float) Math.cos(t), s = (float) Math.sin(t);
            bb.vertex(m, cx + c * r0, cy + s * r0, 0).color(r, gr, b, a).endVertex();
            bb.vertex(m, cx + c * r1, cy + s * r1, 0).color(r, gr, b, a).endVertex();
        }
        Tesselator.getInstance().end();
        RenderSystem.enableCull();
    }

    /** The icon, cut round. */
    private static void disc(GuiGraphics g, ResourceLocation tex, float cx, float cy, float rad, float a) {
        g.flush();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.setShaderTexture(0, tex);
        net.minecraft.client.Minecraft.getInstance().getTextureManager().getTexture(tex).setFilter(true, false);
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        Matrix4f m = g.pose().last().pose();
        BufferBuilder bb = Tesselator.getInstance().getBuilder();
        bb.begin(VertexFormat.Mode.TRIANGLE_FAN, DefaultVertexFormat.POSITION_TEX_COLOR);
        bb.vertex(m, cx, cy, 0).uv(0.5f, 0.5f).color(1f, 1f, 1f, a).endVertex();
        for (int i = 0; i <= 48; i++) {
            float c = (float) Math.cos(i * Math.PI / 24), s = (float) Math.sin(i * Math.PI / 24);
            bb.vertex(m, cx + c * rad, cy + s * rad, 0).uv(0.5f + c * 0.5f, 0.5f + s * 0.5f).color(1f, 1f, 1f, a).endVertex();
        }
        Tesselator.getInstance().end();
        RenderSystem.enableCull();
    }
}
