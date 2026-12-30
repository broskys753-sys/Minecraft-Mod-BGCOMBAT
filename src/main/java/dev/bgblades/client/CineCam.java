package dev.bgblades.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.bgblades.BGBlades;
import dev.bgblades.client.animation.AnimationSystem;
import dev.bgblades.combat.CombatAction;
import dev.bgblades.config.CombatConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

import java.util.EnumMap;
import java.util.Map;
import java.util.Random;

/**
 * 0.65: the direction of every move, for the player doing it. Each action has a shot: keys on the ticks of its clip
 * that push the view in while a blow is loaded, let it open on the release, tilt it a little, and bring in the black
 * bars; every impact (EffectsManager.shake) punches the view in for an instant. It only reads the action being shown
 * and its age: nothing of the fight depends on it. The films (sky, counter, slash) keep the camera to themselves.
 * <p>
 * Off with cinematicCamera = false; scaled by cinematicStrength and by the game's own "FOV effects" option.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, value = Dist.CLIENT)
public final class CineCam {
    /** zoom = FOV multiplier (below 1 closer); roll = degrees; bars and lines 0..1; turn/rise (degrees) and dist
     *  (multiplier) move the camera round him, only where the move takes the camera (CamLock.beginOrbit). */
    private record Key(float tick, float zoom, float roll, float bars, float lines, float turn, float rise, float dist) {}

    private static final Map<CombatAction, Key[]> SHOTS = new EnumMap<>(CombatAction.class);
    private static final Key REST = new Key(0, 1f, 0f, 0f, 0f, 0f, 0f, 1f);
    /** The last key of a shot is held (loops, waits) at most this long. */
    private static final int HOLD_MAX = 320;

    private static Key k(double tick, double zoom, double roll, double bars, double lines) {
        return new Key((float) tick, (float) zoom, (float) roll, (float) bars, (float) lines, 0f, 0f, 1f);
    }

    private static Key o(double tick, double zoom, double roll, double bars, double turn, double rise, double dist) {
        return new Key((float) tick, (float) zoom, (float) roll, (float) bars, 0f, (float) turn, (float) rise, (float) dist);
    }

    /** Everything at once: zoom, roll, bars, lines, turn, rise, dist. */
    private static Key x(double tick, double zoom, double roll, double bars, double lines, double turn, double rise, double dist) {
        return new Key((float) tick, (float) zoom, (float) roll, (float) bars, (float) lines, (float) turn, (float) rise, (float) dist);
    }

    private static void shot(CombatAction a, Key... keys) {
        SHOTS.put(a, keys);
    }

    static {
        // the transformations: in on the strain, flung open on the burst
        shot(CombatAction.SR_TRANSFORM, k(0, 1, 0, 0, 0), k(7.5, 0.86, 0, 1, 0), k(9.5, 1.08, 0, 0.8, 0.3), k(18, 1, 0, 0, 0));
        // the dashes: the view opens, lines of speed; a tilt into the side ones
        Key[] dash = {k(0, 1, 0, 0, 0), k(2, 1.09, 0, 0, 0.45), k(5, 1.05, 0, 0, 0.2), k(9, 1, 0, 0, 0)};
        shot(CombatAction.DASH_FORWARD, dash);
        shot(CombatAction.DASH_LEFT, k(0, 1, 0, 0, 0), k(2, 1.03, -2.2, 0, 0), k(8, 1, 0, 0, 0));
        shot(CombatAction.DASH_RIGHT, k(0, 1, 0, 0, 0), k(2, 1.03, 2.2, 0, 0), k(8, 1, 0, 0, 0));
        // the finishers of the M1 chains
        shot(CombatAction.SR_M1_4, k(0, 1, 0, 0, 0), k(3, 0.94, 1, 0, 0), k(9, 0.96, 0, 0, 0), k(15.5, 0.9, -1.5, 0, 0), k(17.5, 1.08, 1, 0, 0.4), k(22, 1.03, 0, 0, 0), k(30, 1, 0, 0, 0));
        // 0.84: Gojo: in on the pose; a breath back as the kick turns, in on the blow, wide as the target flies
        shot(CombatAction.GOJO_TRANSFORM, k(0, 1, 0, 0, 0), k(10, 0.88, 0, 0.7, 0), k(22, 0.90, 0, 0.7, 0), k(30, 1, 0, 0, 0));
        shot(CombatAction.GOJO_M1_4_AIR, k(0, 1, 0, 0, 0), k(5, 1.07, 0, 0, 0.15), k(8, 0.90, 0, 0, 0.35), k(10, 0.95, 0, 0, 0), k(18, 1, 0, 0, 0));
        // 0.147: Igris: a breath back as the sword goes up, in with the blow
        shot(CombatAction.IGRIS_M1_4, k(0, 1, 0, 0, 0), k(7, 1.07, 1, 0, 0), k(10, 0.92, -0.8, 0, 0.3), k(13, 0.96, 0, 0, 0), k(24, 1, 0, 0, 0));
        shot(CombatAction.MUICHIRO_M1_4, k(0, 1, 0, 0, 0), k(5, 1.05, 0.8, 0, 0), k(8, 0.93, -0.8, 0, 0.25), k(12, 0.97, 0, 0, 0), k(24, 1, 0, 0, 0)); // 0.173
        // 0.223: Genos: in as he loads the third, flung open as he goes; round with the kick, in on the blow
        shot(CombatAction.GENOS_M1_3, k(0, 1, 0, 0, 0), k(5.5, 0.95, 0.6, 0, 0), k(7.5, 1.07, 0, 0, 0.35), k(9, 0.95, -0.6, 0, 0.2), k(15, 1, 0, 0, 0));
        shot(CombatAction.GENOS_M1_4, k(0, 1, 0, 0, 0), k(5, 1.05, -1.5, 0, 0), k(9, 0.92, 1.5, 0, 0.3), k(11, 0.95, 1, 0, 0), k(13.5, 1.06, 0, 0, 0.3), k(22, 1, 0, 0, 0));
        // 0.224: his first: in as he goes down, open as he is off, a nudge from side to side with each punch, in on the right arm, flung open by it
        shot(CombatAction.GENOS_S1, k(0, 1, 0, 0, 0), k(9, 0.95, 0, 0, 0), k(11.5, 1.08, 0, 0, 0.5), k(14, 0.99, 1, 0, 0.1), k(18, 0.97, -1, 0, 0), k(22, 0.96, 1.1, 0, 0), k(26, 0.95, -1.1, 0, 0), k(30, 0.945, 1.2, 0, 0), k(34, 0.94, -1.2, 0, 0), k(38, 0.935, 1.2, 0, 0),
                k(44, 0.93, -0.8, 0.4, 0), k(50, 0.86, -2.2, 0.9, 0.1), k(52, 1.05, 1.2, 1, 0.6), k(55, 1.09, 0.6, 0.6, 0.3), k(63, 1.02, 0, 0, 0), k(74, 1, 0, 0, 0));
        // 0.230: what follows, a film (fx/GenosBlazeFx.film; 0.232: shorter): open with the punch; closer and closer while he gathers, open as he is off; in on the hands; the blast throws it open
        shot(CombatAction.GENOS_S1_BLAZE, k(0, 1.05, 1.2, 1, 0.6), k(5, 1.05, 0.4, 1, 0.2), k(14.5, 1.0, 0, 1, 0), k(25, 0.90, 0, 1, 0), k(28, 1.14, 0, 1, 0.9), k(33, 1.02, 0, 1, 0), k(39.5, 0.88, -1.5, 1, 0), k(41, 1.14, 2, 1, 0.9), k(46, 1.05, 0.6, 1, 0.1), k(62, 1.03, 0, 0.8, 0), k(74, 1, 0, 0, 0), k(76, 1, 0, 0, 0));
        // 0.232: the arm after it (fx/GenosHurlFx.film): in as he loads, open as it goes; open again as he is off, in on the grip; leaning into the turns, wider and wider; flung open as he lets go
        shot(CombatAction.GENOS_S1_HURL, k(0, 1, 0, 1, 0), k(5.5, 0.90, -1.5, 1, 0), k(7.5, 1.12, 1, 1, 0.8), k(11, 1.03, 0, 1, 0.3), k(12.5, 0.93, 2, 1, 0.2), k(18, 0.98, 0, 1, 0), k(20.5, 1.14, 0, 1, 0.9), k(25, 0.92, -1.5, 1, 0.2), k(34, 0.90, 0, 1, 0), k(44, 1.0, 2.5, 1, 0.1), k(62, 1.08, 5, 1, 0.5), k(64.5, 1.18, -2, 1, 0.9), k(72, 1.04, 0, 1, 0.1), k(88, 1, 0, 0, 0), k(96, 1, 0, 0, 0));
        // 0.227: his second: a nudge with each of the two, in as he loads, flung open as the arm goes; in while he crouches, open as he is off, in on the grip, down with the slam
        shot(CombatAction.GENOS_S2, k(0, 1, 0, 0, 0), k(4, 0.97, 0, 0, 0), k(6, 0.93, -1.4, 0, 0.2), k(10, 0.97, 0, 0, 0), k(13, 0.93, 1.6, 0, 0.2), k(17, 0.96, 0, 0, 0), k(25, 0.89, -1.6, 0, 0), k(27, 1.05, 1.0, 0, 0.4), k(46, 1, 0, 0, 0));
        shot(CombatAction.GENOS_DASH_PUNCH, k(0, 1, 0, 0, 0), k(3, 1.05, 0, 0, 0.3), k(5, 0.93, 1.2, 0, 0.3), k(9, 0.98, 0, 0, 0), k(16, 1, 0, 0, 0));
        // 0.230: the fourth (its film: fx/GenosDropFx.film)
        // 0.233: off; the wind of it; drawn in, the blast
        shot(CombatAction.GENOS_FLY_OFF, k(0, 1, 0, 0, 0), k(1.5f, 1.14, 0, 0, 0.8), k(8, 1.07, 0, 0, 0.35), k(14, 1.10, 0, 0, 0.25));
        shot(CombatAction.GENOS_FLY, k(0, 1.10, 0, 0, 0.25), k(40, 1.11, 0, 0, 0.25));
        shot(CombatAction.GENOS_FLY_IDLE, k(0, 1.05, 0, 0, 0), k(8, 1, 0, 0, 0), k(56, 1, 0, 0, 0)); // (0.246)
        shot(CombatAction.GENOS_FLY_DART, k(0, 1.12, 0, 0, 0.5), k(6, 1.20, 0, 0, 0.7), k(20, 1.20, 0, 0, 0.7));
        shot(CombatAction.GENOS_FLY_BLAST, k(0, 1.10, 0, 0, 0), k(8.5f, 0.91, -1.2, 0, 0), k(10, 1.16, 1.6, 0, 0.9), k(17, 1.05, 0.4, 0, 0.1), k(30, 1, 0, 0, 0));
        shot(CombatAction.GENOS_S4, k(0, 1, 0, 0, 0), k(6, 0.90, -2, 0.8, 0), k(8, 1.16, 1, 1, 0.9), k(13, 1.06, 2, 1, 0.4), k(20, 0.98, 0, 1, 0), k(35, 0.90, 0, 1, 0), k(36.5, 1.14, 1.5, 1, 1), k(42, 1.06, 3, 1, 1), k(43.5, 1.24, -2, 1, 0.7), k(48, 1.08, 0, 0.8, 0), k(58, 1, 0, 0, 0), k(68, 1, 0, 0, 0));
        shot(CombatAction.GENOS_S3, k(0, 1, 0, 0, 0), k(2, 0.96, 0, 0, 0), k(4, 1.09, -0.8, 0, 0.4), k(10, 1.02, 0, 0, 0), k(24, 1, 0, 0, 0));
        // 0.240: his cannon: in as the blades open and the light gathers, flung open by the beam, once more by the second surge, back as it dies
        // 0.242: the furnace (its film: fx/GenosFurnaceFx.film): in a little with every part that unfolds, closer on the two discs, flung open by the fire, once more
        shot(CombatAction.GENOS_U4, k(0, 1, 0, 0, 0), k(28, 1, 0, 0, 0), k(29.5, 0.97, 0, 0, 0), k(38, 0.99, 0, 0, 0), k(41, 0.95, 0.5, 0, 0), k(60, 0.95, 0, 0, 0), k(73.5, 0.94, 0, 0, 0), k(75, 0.88, 0, 0, 0.3), k(85, 0.90, 0, 0, 0), k(91.5, 0.90, 0, 0, 0), k(94, 1.12, 1.0, 0, 0.8), k(106, 1.04, 0, 0, 0.2), k(190, 1.02, 0, 0, 0), k(193, 1.10, -0.8, 0, 0.6), k(205, 1, 0, 0, 0), k(226, 1, 0, 0, 0));
        // 0.243: across (its film: fx/GenosKickFx.film); aslant as long as time stands still; flung open; level from GRIP on
        shot(CombatAction.GENOS_U2, k(0, 1, 0, 0, 0), k(6, 0.92, 0, 0.6, 0), k(8, 1.14, 0, 1, 0.8), k(11, 1.02, 0, 1, 0.3), k(12, 1.0, 22, 1, 0), k(18.7, 0.98, 24, 1, 0), k(30.7, 0.90, 17, 1, 0), k(32, 1.14, 10, 1, 0.6), k(36, 1.20, -6, 1, 0.8), k(37.3, 1.06, 0, 1, 0),
                k(41, 1.0, 0, 1, 0), k(42.5, 1.14, 0, 1, 0.5), k(48, 1.0, 0, 1, 0), k(55, 0.98, 0, 1, 0), k(58, 1.08, 5, 1, 0.4), k(62.5, 1.04, -3, 1, 0.5), k(63.5, 1.22, 0, 1, 0.6), k(70, 1.04, 0, 1, 0), k(88, 1, 0, 0.6, 0), k(98, 1, 0, 0, 0), k(107, 1, 0, 0, 0));
        // (0.245: the same for whoever is hit; its 0 = HIT)
        shot(CombatAction.GENOS_U2_VICTIM, k(0, 1, 0, 0, 0), k(1.5, 1, 0, 0.6, 0), k(2, 1, 22, 1, 0), k(8.7, 0.98, 24, 1, 0), k(20.7, 0.90, 17, 1, 0), k(22, 1.12, 9, 0.8, 0.6), k(23, 1.04, 0, 0.5, 0.4), k(28, 1, 0, 0, 0), k(97, 1, 0, 0, 0));
        shot(CombatAction.GENOS_U2_MISS, k(0, 1, 0, 0, 0), k(6, 0.92, 0, 0, 0), k(8, 1.16, 0, 0, 0.8), k(12, 1.10, 0, 0, 0.35), k(18, 1.10, 0, 0, 0.35), k(20, 1.17, 0, 0, 0.6), k(33, 1.12, 0, 0, 0.45), k(40, 1, 0, 0, 0));
        shot(CombatAction.GENOS_U2_DOWN, k(0, 1.12, 0, 0, 0.4), k(9, 1, 0, 0, 0), k(19, 1, 0, 0, 0));
        shot(CombatAction.GENOS_U3, k(0, 1, 0, 0, 0), k(9, 0.97, 0, 0, 0), k(20, 0.88, -1.0, 0, 0), k(22, 1.18, 1.2, 0, 1), k(28, 1.08, 0, 0, 0.5), k(50, 1.05, 0, 0, 0.3), k(52, 1.17, -1.2, 0, 1), k(60, 1.06, 0, 0, 0.4), k(86, 1.03, 0, 0, 0.2), k(102, 1, 0, 0, 0), k(117, 1, 0, 0, 0));
        shot(CombatAction.GENOS_S2_PULL, k(0, 1.05, 1.0, 0, 0.5), k(4, 1.1, 0, 0, 0.3), k(11, 1.0, 0, 0, 0), k(16, 0.93, 0, 0, 0), k(18.5, 1.16, 0, 0, 0.9), k(22, 1.10, -1.5, 0, 0.5), k(24, 0.94, 1.5, 0, 0.2), k(31, 0.97, 0, 0, 0), k(35, 1.1, 0, 0, 0.7), k(38, 0.92, 2.4, 0, 0.3), k(43, 0.98, 0, 0, 0), k(58, 1, 0, 0, 0));
        shot(CombatAction.GOJO_M1_4, k(0, 1, 0, 0, 0), k(4, 1.05, 1.5, 0, 0), k(7, 0.92, -1.5, 0, 0.3), k(10, 0.94, -1, 0, 0), k(12.5, 1.07, 0, 0, 0.3), k(20, 1, 0, 0, 0));
        // Akaza: the camera goes round them both (third person)
        // 0.66: the combo of the video: from his right, him on the left and the target on the right, closer on the first
        // blows, back for the kicks, in again on the last one, then wide on the pose he is left in
        shot(CombatAction.SR_S1, o(0, 1, 0, 0, 0, 0, 1), o(5, 0.95, 0, 1, -62, 0, 0.82), o(16, 0.95, 0, 1, -74, -2, 0.82),
                o(22, 0.98, -1, 1, -78, -3, 0.88), o(28, 1.0, 0, 1, -76, -4, 0.95), o(40, 1.02, 1, 1, -70, -4, 1.02),
                o(49, 1.05, 0, 1, -76, -5, 1.08), o(55, 0.98, 0, 1, -74, -2, 0.98), o(59, 0.92, -1.5, 1, -72, -2, 0.9),
                o(64, 1.04, 0, 1, -66, 0, 1.1), o(70, 1.02, 0, 0.8, -56, 2, 1.1), o(78, 1, 0, 0, 0, 0, 1));
        // 0.142: its key again: closer and closer on him, lines of speed; tilted at their side on the fist, level again as the
        // target flies (where the camera stands: SrAfterFx.shot)
        shot(CombatAction.SR_S6, k(0, 0.94, 0, 1, 0), k(5, 0.92, 0, 1, 0.25), k(10, 0.84, -3, 1, 0.8), k(11.6, 0.82, -5, 1, 0.8), k(12, 1.0, -9, 1, 0.4), k(14, 1.06, -10, 1, 0.5), k(17, 0.98, -10, 1, 0), k(25, 0.94, -9, 1, 0),
                k(27, 1.06, -8, 1, 0.3), k(33, 1.0, -4, 1, 0), k(39, 1.0, 0, 1, 0), k(48, 1, 0, 0.8, 0), k(60, 1, 0, 0, 0));
        // 0.68: under the close ups (CamLock.film) the camera is already at their side; tilted in the barrage, round
        // behind him on the last blow to look down the tunnel after the target, then wide
        shot(CombatAction.SR_S2, x(0, 0.95, 0, 1, 0, -58, -2, 0.95), x(4, 0.88, 0, 1, 0.1, -58, -2, 0.95), x(9.5, 0.80, 0, 1, 0.55, -58, -2, 0.95),
                x(11, 0.96, 0, 1, 0, -60, -3, 0.95), x(15, 1.0, 5, 1, 0, -60, -3, 0.95), x(26, 0.97, 3, 1, 0, -54, -4, 0.92), x(37, 0.97, 5, 1, 0, -54, -4, 0.95),
                x(42, 0.90, 5, 1, 0, -50, -4, 0.92), x(45, 0.92, 2, 1, 0, -40, -3, 0.95), x(47.5, 1.10, -4, 1, 0.5, -30, -3, 1.15), x(54, 1.05, -5, 1, 0, -30, -3, 1.25),
                x(62, 1.0, -2, 0.8, 0, -34, -2, 1.2), x(72, 1, 0, 0, 0, 0, 0, 1));
        // 0.69: from his right, both of them and the circle in the picture; the cuts (CamLock.film, 16-41: the tilt on the
        // eye is here); then low over the broken ground, drawing back as he flips away
        shot(CombatAction.SR_S3, x(0, 1, 0, 0.6, 0, -40, 0, 1.1), x(4.5, 0.94, 0, 1, 0, -62, 3, 1.25), x(6.5, 1.08, 0, 1, 0.4, -64, 4, 1.35), x(9, 1.0, 0, 1, 0, -64, 4, 1.35),
                x(16, 0.96, 0, 1, 0, -62, 4, 1.35), x(22, 0.92, 0, 1, 0.5, -62, 8, 1.1), x(25, 1.0, 0, 1, 0, -62, 10, 1.1), x(28.2, 1.0, 0, 1, 0, -62, 14, 1.05), x(30.4, 0.95, -11, 1, 0, -62, 16, 1.05),
                x(33.3, 0.88, -14, 1, 0, -62, 16, 1.05), x(33.6, 1.0, 5, 1, 0, -62, 16, 1.05), x(39, 1.06, 2, 1, 0.5, -62, 16, 1.05), x(41.4, 1.10, 0, 1, 0.5, -62, 16, 1.05),
                x(46, 1.0, -2, 1, 0, -60, 14, 1.05), x(50, 1.0, 0, 1, 0, -58, 10, 1.15), x(57, 1.04, 2, 1, 0, -56, 2, 1.45), x(66, 1.0, 0, 0.8, 0, -50, 2, 1.35), x(74, 1, 0, 0, 0, 0, 0, 1));
        // 0.76: he aims with his own eyes: the view is only breathed on, never turned
        shot(CombatAction.SR_S5, k(0, 1, 0, 0, 0), k(1.5, 1.08, 0, 0, 0.4), k(5.5, 0.96, 0, 0, 0), k(7, 1.05, 0, 0, 0.35), k(12, 0.98, 0, 0, 0), k(14, 1.05, 0, 0, 0.3), k(19, 0.98, 0, 0, 0), k(21, 1.05, 0, 0, 0.3),
                k(26, 0.98, 0, 0, 0), k(28, 1.05, 0, 0, 0.3), k(33, 0.94, 0, 0, 0), k(35, 1.09, 0, 0, 0.55), k(44, 1.02, 0, 0, 0), k(58, 1, 0, 0, 0));
        shot(CombatAction.SR_S5_AIR, k(0, 1, 0, 0, 0), k(1.8, 0.92, 0, 0, 0), k(3, 1.10, 0, 0, 0.5), k(8, 1.0, 0, 0, 0), k(10, 1.06, 0, 0, 0.35), k(22, 1.06, 0, 0, 0.35), k(28, 1, 0, 0, 0), k(32, 1.05, 0, 0, 0.3), k(110, 1, 0, 0, 0));
        // 0.79: the red ones
        shot(CombatAction.SR_U4, k(0, 1, 0, 0, 0), k(1.5, 1.10, 0, 0, 0.5), k(5.5, 0.96, 0, 0, 0), k(7, 1.06, 0, 0, 0.35), k(11, 0.98, 0, 0, 0), k(13, 1.06, 0, 0, 0.3), k(17, 0.98, 0, 0, 0), k(19, 1.06, 0, 0, 0.3),
                k(23, 0.98, 0, 0, 0), k(25, 1.06, 0, 0, 0.3), k(29, 0.98, 0, 0, 0), k(31, 1.06, 0, 0, 0.3), k(35, 0.98, 0, 0, 0), k(37, 1.06, 0, 0, 0.3), k(41, 0.98, 0, 0, 0), k(43, 1.06, 0, 0, 0.3),
                k(47, 0.98, 0, 0, 0), k(49, 1.06, 0, 0, 0.3), k(54, 0.92, 0, 0, 0), k(56, 1.12, 0, 0, 0.6), k(65, 1.02, 0, 0, 0), k(79, 1, 0, 0, 0));
        shot(CombatAction.SR_U4_AIR, k(0, 1, 0, 0, 0), k(1.8, 0.92, 0, 0, 0), k(3, 1.10, 0, 0, 0.5), k(8, 1.0, 0, 0, 0), k(10, 1.07, 0, 0, 0.4), k(37, 1.07, 0, 0, 0.4), k(43, 1, 0, 0, 0), k(47, 1.05, 0, 0, 0.3), k(125, 1, 0, 0, 0));
        // 0.71: along at their side through the twelve blows; close on the one that stays in, drawing back with the light;
        // from further and higher for the dragons; low and far, looking up, as the target leaves and the ground goes
        shot(CombatAction.SR_S4, x(0, 1, 0, 0.6, 0, -30, 0, 1), x(6, 0.95, 0, 1, 0.2, -66, 0, 1.0), x(8, 0.92, 1, 1, 0.5, -68, 0, 1.0), x(16, 0.94, -1.5, 1, 0.4, -72, -1, 1.02),
                x(25, 0.94, 1.5, 1, 0.4, -76, -2, 1.05), x(35, 0.93, -1.5, 1, 0.5, -70, 0, 1.0), x(48, 0.94, 1.5, 1, 0.4, -64, 2, 1.05), x(60, 0.90, -2, 1, 0.5, -66, 0, 1.0), x(64, 0.96, 0, 1, 0, -70, -2, 1.0),
                x(66.4, 0.84, 3, 1, 0.8, -72, -3, 0.95), x(72, 0.96, 1, 1, 0.1, -76, -3, 1.0), x(88, 0.90, -2, 1, 0.3, -84, -2, 0.95), x(92, 1.06, 0, 1, 0.6, -74, 6, 1.45), x(100, 1.08, 2, 1, 0.3, -60, 9, 1.7),
                x(107, 1.04, 0, 1, 0.3, -52, 7, 1.65), x(109, 0.96, 0, 1, 0, -52, 0, 1.45), x(111, 1.08, -3, 1, 0.8, -54, -4, 1.7), x(113, 1.16, 2, 1, 0.8, -56, -3, 2.05), x(122, 1.08, 0, 1, 0, -60, 2, 1.9),
                x(132, 1.0, 0, 0.8, 0, -44, 2, 1.4), x(140, 1, 0, 0, 0, 0, 0, 1));
    }

    private static float zoom = 1f, roll, bars, lines, turn, rise, dist = 1f;
    private static long lastFrame;
    private static float punch, punchAge, flashLines;

    private CineCam() {}

    private static float strength() {
        CombatConfig cfg = CombatConfig.get();
        return cfg.cinematicCamera ? Mth.clamp(cfg.cinematicStrength, 0f, 2f) : 0f;
    }

    /** An impact felt by the local player ('amp' = the shake it gets): the view punched in, then springing back. */
    public static void impact(float amp) {
        float p = 0.032f * Math.min(amp, 2f);
        if (p >= punch * Math.exp(-0.45 * punchAge)) {
            punch = p;
            punchAge = 0f;
        }
        if (amp >= 0.85f) flashLines = Math.max(flashLines, Math.min(0.7f, 0.4f * amp));
    }

    static float orbitTurn() {
        return turn;
    }

    static float orbitRise() {
        return rise;
    }

    static float orbitDist() {
        return dist;
    }

    private static float ease(float a, float b, float u) {
        return a + (b - a) * u * u * (3 - 2 * u);
    }

    /** The shot of an action at an age (ticks). */
    private static Key sample(CombatAction a, float age) {
        Key[] ks = a == null ? null : SHOTS.get(a);
        if (ks == null || age > HOLD_MAX) return REST;
        if (age <= ks[0].tick) return ks[0];
        for (int i = 1; i < ks.length; i++) {
            Key p = ks[i - 1], n = ks[i];
            if (age > n.tick) continue;
            float u = (age - p.tick) / (n.tick - p.tick);
            return new Key(age, ease(p.zoom, n.zoom, u), ease(p.roll, n.roll, u), ease(p.bars, n.bars, u), ease(p.lines, n.lines, u),
                    ease(p.turn, n.turn, u), ease(p.rise, n.rise, u), ease(p.dist, n.dist, u));
        }
        return ks[ks.length - 1];
    }

    /** Before the camera is placed: one step toward the shot (a soft follow, so a move cut short never snaps). */
    static void frame(float partial) {
        Minecraft mc = Minecraft.getInstance();
        long now = System.nanoTime();
        float dt = lastFrame == 0 ? 0f : Math.min(4f, (now - lastFrame) / 5.0e7f);
        lastFrame = now;
        if (mc.level == null || mc.player == null) {
            reset();
            return;
        }
        if (mc.isPaused()) return;
        float s = strength();
        Key t = s <= 0f || !mc.player.isAlive() ? REST
                : sample(AnimationSystem.current(mc.player), AnimationSystem.age(mc.player) + partial);
        float f = 1f - (float) Math.exp(-0.75f * dt), one = Math.min(1f, s);
        zoom += (1f + (t.zoom - 1f) * s - zoom) * f;
        roll += (t.roll * s - roll) * f;
        bars += (t.bars - bars) * f;
        lines += (t.lines * one - lines) * f;
        turn += (t.turn * one - turn) * f;
        rise += (t.rise * one - rise) * f;
        dist += (1f + (t.dist - 1f) * one - dist) * f;
        punchAge += dt;
        flashLines = Math.max(0f, flashLines - 0.16f * dt);
    }

    @SubscribeEvent
    public static void onFov(ViewportEvent.ComputeFov event) {
        if (!event.usedConfiguredFov()) return; // the hand keeps its own
        float s = strength();
        if (s <= 0f) return;
        double fx = Minecraft.getInstance().options.fovEffectScale().get();
        double p = punch * s * Math.exp(-0.45 * punchAge) * Math.cos(0.8 * punchAge);
        double m = 1.0 + (zoom - 1.0 - p) * fx;
        if (Math.abs(m - 1.0) > 1e-4) event.setFOV(event.getFOV() * Mth.clamp(m, 0.6, 1.35));
    }

    @SubscribeEvent
    public static void onAngles(ViewportEvent.ComputeCameraAngles event) {
        if (Math.abs(roll) > 0.01f) event.setRoll(event.getRoll() + roll);
    }

    /** Under the HUD: the lines of speed, the black bars with a soft edge. */
    @SubscribeEvent
    public static void onGui(RenderGuiEvent.Pre event) {
        if (strength() <= 0f) return;
        GuiGraphics g = event.getGuiGraphics();
        int w = g.guiWidth(), h = g.guiHeight();
        float ln = Math.max(lines, flashLines);
        if (ln > 0.02f) speedLines(g, w, h, ln);
        if (bars > 0.01f && CombatConfig.get().cinematicBars) {
            int bar = Math.round(h * 0.065f * bars), soft = Math.round(h * 0.10f);
            int edge = (int) (110 * bars) << 24;
            g.fillGradient(0, bar, w, bar + soft, edge, 0);
            g.fillGradient(0, h - bar - soft, w, h - bar, 0, edge);
            g.fill(0, 0, w, bar, 0xFF000000);
            g.fill(0, h - bar, w, h, 0xFF000000);
        }
    }

    /** Thin wedges running in from the edges of the screen, new ones every tick: pale blue. */
    private static void speedLines(GuiGraphics g, int w, int h, float k) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        float r = 0.8f, gr = 0.92f, b = 1f;
        g.flush();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder bb = Tesselator.getInstance().getBuilder();
        bb.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        Matrix4f m = g.pose().last().pose();
        float cx = w / 2f, cy = h / 2f, far = (float) Math.hypot(cx, cy) * 1.05f;
        Random rnd = new Random(mc.level.getGameTime() * 131L);
        for (int i = 0; i < 44; i++) {
            double a = rnd.nextDouble() * Math.PI * 2, wd = 0.004 + rnd.nextDouble() * 0.012;
            float r0 = far * (0.56f + 0.3f * rnd.nextFloat()), al = Math.min(1f, k * (0.5f + 0.5f * rnd.nextFloat()));
            bb.vertex(m, cx + (float) Math.cos(a) * r0, cy + (float) Math.sin(a) * r0, 0).color(r, gr, b, 0f).endVertex();
            bb.vertex(m, cx + (float) Math.cos(a - wd) * far, cy + (float) Math.sin(a - wd) * far, 0).color(r, gr, b, al).endVertex();
            bb.vertex(m, cx + (float) Math.cos(a + wd) * far, cy + (float) Math.sin(a + wd) * far, 0).color(r, gr, b, al).endVertex();
        }
        Tesselator.getInstance().end();
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }

    private static void reset() {
        zoom = dist = 1f;
        roll = bars = lines = turn = rise = punch = flashLines = 0f;
    }

    /** For the test run's log. */
    static String debug() {
        return String.format(java.util.Locale.ROOT, "zoom=%.3f roll=%.2f bars=%.2f lines=%.2f turn=%.1f dist=%.2f", zoom, roll, bars,
                Math.max(lines, flashLines), turn, dist);
    }
}
