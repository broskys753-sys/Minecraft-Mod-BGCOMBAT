package dev.bgblades.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.bgblades.BGBlades;
import dev.bgblades.client.animation.AnimationSystem;
import dev.bgblades.client.fx.GenosFx;
import dev.bgblades.combat.CharacterType;
import dev.bgblades.combat.CombatAction;
import dev.bgblades.combat.LimbSystem;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import static dev.bgblades.combat.GenosRushSystem.BLOWS;
import static dev.bgblades.combat.GenosRushSystem.FIN;
import static dev.bgblades.combat.GenosRushSystem.LEN;

/** 0.223: Genos before his own eyes: his own arms, out of his model, striking, alight, their plates opening; the right leg in the turning kick. */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, value = Dist.CLIENT)
public final class GenosHand {
    /** {tick, the right fist: right, up, ahead; the left one} (view space, blocks). */
    private static final float[] REST = {.46f, -.50f, .74f, -.62f, -1.15f, .55f}, B0 = {.52f, -.46f, .60f, -.60f, -.44f, .50f}, C0 = {.72f, -.40f, .45f, -.34f, -.46f, .82f}, D0 = {.40f, -.50f, .80f, -.60f, -.52f, .52f};
    private static final float[][][] FISTS = {
            {f(0, REST), {1.5f, .64f, -.42f, .48f, -.42f, -.50f, .72f}, {3, .10f, -.22f, 1.18f, -.52f, -.52f, .56f}, {4.6f, .13f, -.27f, 1.08f, -.54f, -.52f, .54f}, f(7, B0), f(13, REST)},
            {f(0, B0), {1.4f, .50f, -.46f, .66f, -.66f, -.42f, .44f}, {3, .64f, -.52f, .50f, -.08f, -.22f, 1.18f}, {4.4f, .66f, -.52f, .48f, -.11f, -.27f, 1.08f}, f(7, C0), f(13, REST)},
            {f(0, C0), {3.2f, .78f, -.34f, .40f, -.26f, -.40f, .92f}, {6.2f, .80f, -.33f, .38f, -.26f, -.41f, .92f}, {8, .05f, -.17f, 1.36f, -.66f, -.58f, .42f}, {10, .08f, -.24f, 1.24f, -.66f, -.58f, .42f}, f(13, D0), f(20, REST)},
            {f(0, D0), {3, .16f, -.48f, .74f, -.68f, -.44f, .50f}, {6, .66f, -.44f, .60f, -.30f, -.50f, .74f}, {10, .74f, -.40f, .52f, -.24f, -.48f, .80f}, {15, .52f, -.46f, .66f, -.40f, -.50f, .72f}, f(24, REST)}};
    /** 0.224: the first ability: both back, off, left and right in turn, the right wound up, through. */
    private static final float[] L = {.66f, -.44f, .46f, -.06f, -.20f, 1.18f}, R = {.08f, -.22f, 1.18f, -.66f, -.44f, .46f};
    private static final float[][] RUSH = rush();

    private static float[][] rush() {
        java.util.List<float[]> k = new java.util.ArrayList<>(java.util.List.of(f(0, REST), new float[]{5, .62f, -.50f, .66f, -.62f, -.50f, .66f}, new float[]{10, .66f, -.52f, .58f, -.66f, -.52f, .58f}, new float[]{12.4f, .68f, -.50f, .56f, -.68f, -.50f, .56f}));
        for (int i = 0; i < BLOWS.length; i++) for (int j = 0; j < 2; j++) {
            float[] q = f(BLOWS[i] + 0.6f * j, i % 2 == 0 ? L : R);
            q[i % 2 == 0 ? 5 : 2] += (i % 4 < 2 ? 0 : -.07f); // (not twice at one height)
            k.add(q);
        }
        float n = FIN;
        java.util.Collections.addAll(k, new float[]{n - 10.4f, .66f, -.44f, .46f, -.10f, -.25f, 1.08f}, new float[]{n - 6, .68f, -.34f, .62f, -.26f, -.40f, .92f}, new float[]{n - 1.8f, .70f, -.33f, .58f, -.26f, -.41f, .92f},
                new float[]{n, .04f, -.15f, 1.42f, -.70f, -.62f, .38f}, new float[]{n + 4, .06f, -.20f, 1.34f, -.70f, -.62f, .38f}, new float[]{n + 11, .34f, -.50f, .86f, -.62f, -.70f, .48f}, f(LEN, REST));
        return k.toArray(new float[0][]);
    }

    /** 0.229 (0.232): what follows: through; both behind him, off; together, open, against the flame; down. */
    private static final float[][] BLAZE = {{0, .04f, -.15f, 1.42f, -.70f, -.62f, .38f}, {5, .06f, -.20f, 1.34f, -.70f, -.62f, .38f}, {12, .66f, -.51f, .55f, -.66f, -.51f, .55f}, {25.5f, .70f, -.54f, .46f, -.70f, -.54f, .46f},
            {27.7f, .74f, -.62f, .40f, -.74f, -.62f, .40f}, {31.5f, .70f, -.58f, .46f, -.70f, -.58f, .46f}, {37.6f, .13f, -.36f, 1.12f, -.13f, -.36f, 1.12f}, {40, .13f, -.36f, 1.12f, -.13f, -.36f, 1.12f}, {41, .13f, -.34f, 1.02f, -.13f, -.34f, 1.02f}, {50, .13f, -.34f, 1.04f, -.13f, -.34f, 1.04f}, {58, .40f, -.62f, .80f, -.42f, -.64f, .78f}, f(76, REST)};

    /** 0.232: the right loaded, out (hidden till it is on him again), held out with it in his grip, the left one behind him; let go. */
    private static final float[][] HURL = {{0, .50f, -.50f, .60f, -.60f, -.54f, .50f}, {4, .74f, -.44f, .40f, -.24f, -.42f, .90f}, {5.6f, .75f, -.44f, .38f, -.24f, -.43f, .90f}, {7, .06f, -.16f, 1.34f, -.66f, -.58f, .42f}, {12, .20f, -.20f, 1.2f, .10f, -.56f, .66f}, {17, .20f, -.20f, 1.2f, -.66f, -.62f, .48f}, {24, .16f, -.20f, 1.24f, -.70f, -.60f, .44f},
            {33, .18f, -.18f, 1.26f, -.62f, -.58f, .50f}, {36, .34f, -.24f, 1.16f, -.56f, -.52f, .56f}, {42, .16f, -.22f, 1.24f, -.86f, -.44f, .56f}, {63, .16f, -.22f, 1.24f, -.88f, -.44f, .56f}, {65, .02f, -.12f, 1.36f, -.72f, -.60f, .42f}, {70, -.10f, -.22f, 1.22f, -.72f, -.62f, .42f}, {80, .34f, -.54f, .84f, -.58f, -.66f, .52f}, f(96, REST)};

    /** 0.227: the second: up from below, across from the left, loaded, out; without the right one (hidden meanwhile), it is back, held up, down. */
    private static final float[][] GRAB = {f(0, REST), {3.4f, .58f, -.74f, .54f, -.34f, -.42f, .80f}, {6, .10f, -.14f, 1.12f, -.64f, -.52f, .46f}, {7.6f, .14f, .32f, 1.02f, -.66f, -.50f, .46f}, {11, .50f, -.44f, .62f, -.82f, -.30f, .62f}, {13, .64f, -.48f, .48f, -.02f, -.18f, 1.16f},
            {14.4f, .66f, -.48f, .46f, .30f, -.22f, 1.0f}, {19, .74f, -.44f, .40f, -.24f, -.42f, .90f}, {25.2f, .76f, -.44f, .38f, -.24f, -.43f, .90f}, {27, .06f, -.16f, 1.34f, -.66f, -.58f, .42f}, {30, .08f, -.18f, 1.30f, -.66f, -.58f, .42f}, f(46, REST)};
    private static final float[][] PULL = {{0, .06f, -.16f, 1.34f, -.66f, -.58f, .42f}, {1.4f, .06f, -.16f, 1.34f, -.60f, -.58f, .46f}, {5, .20f, -.20f, 1.2f, .10f, -.56f, .66f}, {11, .20f, -.20f, 1.2f, .10f, -.57f, .66f}, {15, .20f, -.20f, 1.2f, -.66f, -.62f, .48f}, {29, .16f, -.20f, 1.24f, -.62f, -.60f, .50f},
            {31.5f, .16f, -.22f, 1.18f, -.62f, -.58f, .50f}, {35.5f, .18f, .02f, 1.16f, -.62f, -.50f, .54f}, {38, .18f, .03f, 1.16f, -.62f, -.50f, .54f}, {41, .10f, -.42f, 1.12f, -.70f, -.30f, .44f}, {44, .10f, -.58f, 1.04f, -.72f, -.24f, .42f}, {51, .10f, -.58f, 1.04f, -.72f, -.26f, .42f}, f(64, REST)};

    /** 0.230: the fourth: low, both down beside him while he shoots up, spread as he hangs there, thrown up on the way down, on the ground. */
    private static final float[][] DROP = {f(0, REST), {5, .56f, -.66f, .56f, -.56f, -.66f, .56f}, {8, .58f, -.70f, .52f, -.58f, -.70f, .52f}, {10, .60f, -.92f, .50f, -.60f, -.92f, .50f}, {18, .62f, -.86f, .52f, -.62f, -.86f, .52f}, {23, .78f, -.46f, .72f, -.78f, -.46f, .72f}, {35, .80f, -.44f, .70f, -.80f, -.44f, .70f},
            {38, .82f, -.22f, .62f, -.82f, -.22f, .62f}, {43, .82f, -.20f, .62f, -.82f, -.20f, .62f}, {45, .66f, -.40f, .72f, -.30f, -.60f, .90f}, {55, .66f, -.42f, .70f, -.32f, -.60f, .88f}, f(68, REST)};

    /** 0.234: his ultimate called up: hanging before him, both up, down, in the ground; open beside him as he hangs there; the stamp. */
    private static final float[][] ULT = {f(0, REST), {4, .52f, -.52f, .80f, -.52f, -.52f, .80f}, {22, .50f, -.60f, .78f, -.50f, -.60f, .78f}, {30, .40f, .42f, .92f, -.40f, .42f, .92f}, {38, .42f, .48f, .84f, -.42f, .48f, .84f}, {42, .30f, .05f, 1.20f, -.30f, .05f, 1.20f}, {47, .30f, -.74f, .92f, -.30f, -.74f, .92f},
            {111, .30f, -.72f, .92f, -.30f, -.72f, .92f}, {120, .70f, -.40f, .92f, -.70f, -.40f, .92f}, {142, .72f, -.38f, .92f, -.72f, -.38f, .92f}, {146, .62f, -.22f, .86f, -.62f, -.22f, .86f}, {149, .64f, -.66f, .76f, -.64f, -.66f, .76f}, {160, .62f, -.62f, .76f, -.62f, -.62f, .76f}, f(172, REST)};

    /** 0.240: the cannon of his ultimate: the left one out before him, thrown back by each of the two surges, down again; the right one behind him. */
    private static final float[][] CANNON = {f(0, REST), {6.7f, .46f, -.50f, .74f, -.60f, -.80f, .60f}, {9.6f, .74f, -.70f, .40f, -.42f, -.36f, 1.16f}, {18, .74f, -.70f, .40f, -.42f, -.36f, 1.16f}, {20.4f, .74f, -.70f, .40f, -.41f, -.38f, 1.20f}, {21.8f, .78f, -.70f, .40f, -.46f, -.26f, .92f}, {26, .76f, -.70f, .40f, -.43f, -.34f, 1.08f},
            {50.4f, .76f, -.70f, .40f, -.43f, -.35f, 1.10f}, {51.8f, .78f, -.70f, .40f, -.46f, -.26f, .92f}, {57, .76f, -.70f, .40f, -.43f, -.34f, 1.08f}, {88, .74f, -.70f, .40f, -.42f, -.36f, 1.16f}, {97, .74f, -.70f, .40f, -.42f, -.38f, 1.14f}, {104, .56f, -.58f, .60f, -.56f, -.66f, .80f}, f(112, REST), f(117, REST)};

    /** 0.242: the furnace: both flung out, together before him, pushed back by the fire. */
    private static final float[][] FLYKICK = {f(0, REST), {5, .62f, -.84f, .50f, -.62f, -.84f, .50f}, {7, .80f, -.60f, .46f, -.80f, -.60f, .46f}, {10, .86f, -.46f, .56f, -.80f, -.62f, .50f}, {31, .84f, -.48f, .56f, -.78f, -.62f, .50f}, {37, .46f, -.62f, .82f, -.46f, -.62f, .82f},
            {42, .46f, -.64f, .82f, -.46f, -.64f, .82f}, {46, .70f, -.72f, .56f, -.70f, -.72f, .56f}, {55, .78f, -.40f, .66f, -.78f, -.40f, .66f}, {62, .72f, -.20f, .72f, -.72f, -.20f, .72f}, {63.6f, .40f, -.62f, .92f, -.60f, -.80f, .60f}, {76, .42f, -.62f, .90f, -.60f, -.80f, .60f}, f(90, REST)};
    /** 0.244: nobody there: both fists before him, then the leg; down. */
    private static final float[][] MISSED = {f(0, REST), {5, .62f, -.84f, .50f, -.62f, -.84f, .50f}, {7, .80f, -.60f, .46f, -.80f, -.60f, .46f}, {9, .26f, -.40f, 1.16f, -.34f, -.46f, 1.00f}, {17.5f, .26f, -.40f, 1.16f, -.34f, -.46f, 1.00f}, {20.5f, .86f, -.46f, .56f, -.80f, -.62f, .50f}, {44, .84f, -.48f, .56f, -.78f, -.62f, .50f}},
            MISSDOWN = {{0, .84f, -.48f, .56f, -.78f, -.62f, .50f}, {5, .46f, -.66f, .84f, -.62f, -.78f, .60f}, {9, .46f, -.66f, .84f, -.62f, -.78f, .60f}, f(19, REST)};
    private static final float[][] FURNACE = {f(0, REST), {17, .60f, -.62f, .72f, -.60f, -.62f, .72f}, {20, 1.15f, -.20f, .66f, -1.15f, -.20f, .66f}, {26.7f, 1.15f, -.20f, .66f, -1.15f, -.20f, .66f}, {28.8f, .10f, -.40f, .92f, -.10f, -.40f, .92f}, {91.5f, .10f, -.42f, .94f, -.10f, -.42f, .94f},
            {93, .10f, -.36f, .76f, -.10f, -.36f, .76f}, {99, .10f, -.42f, .90f, -.10f, -.42f, .90f}, {212, .10f, -.42f, .92f, -.10f, -.42f, .92f}, f(226, REST)};

    /** 0.228: the end of the dash; the parry; the third ability: drawn back, out (the open hand stays there), thrown up by the shot. */
    private static final float[][] DASH = {{0, .68f, -.50f, .46f, -.30f, -.40f, .86f}, {2.4f, .72f, -.48f, .40f, -.28f, -.40f, .88f}, {4, .06f, -.18f, 1.34f, -.66f, -.58f, .42f}, {8, .09f, -.22f, 1.26f, -.66f, -.58f, .42f}, f(16, REST)};
    private static final float[] GUARD = {.27f, -.27f, .74f, -.27f, -.30f, .70f}, PALM = {.40f, -.30f, 1.16f, -.30f, -.62f, .80f};
    private static final float[][] CHARGE = {f(0, REST), {2.6f, .60f, -.56f, .56f, -.36f, -.62f, .74f}, f(6.4f, PALM), f(20, PALM)}, SHOT3 = {f(0, PALM), f(1.6f, PALM), {3.2f, .46f, -.02f, .92f, -.44f, -.62f, .66f}, {7, .46f, -.06f, .94f, -.44f, -.64f, .66f}, {14, .46f, -.44f, .80f, -.56f, -.90f, .58f}, f(24, REST)};

    /** 0.233: flying: down beside him; both together before him, open, thrown up by the blast; spread on the way down; the ground. */
    private static final float[] WINGS = {.68f, -.44f, .70f, -.68f, -.44f, .70f}, SWEPT = {.76f, -.56f, .56f, -.76f, -.56f, .56f}, FALL = {.80f, -.46f, .70f, -.80f, -.46f, .70f};
    private static final float[][] FLY_OFF = {f(0, REST), {1.6f, .60f, -.90f, .50f, -.60f, -.90f, .50f}, {8, .64f, -.80f, .52f, -.64f, -.80f, .52f}, f(12, WINGS)},
            FLY_BLAST = {f(0, WINGS), {3.6f, .50f, -.56f, .60f, -.50f, -.56f, .60f}, {7.2f, .13f, -.36f, 1.12f, -.13f, -.36f, 1.12f}, {8.7f, .13f, -.36f, 1.12f, -.13f, -.36f, 1.12f}, {10, .15f, -.14f, .98f, -.15f, -.14f, .98f}, {11.6f, .22f, -.04f, .92f, -.22f, -.04f, .92f}, {14.5f, .44f, -.44f, .64f, -.44f, -.44f, .64f}, {20, .44f, -.46f, .62f, -.44f, -.46f, .62f}, f(25, FALL)},
            FLY_LAND = {f(0, FALL), {2, .62f, -.72f, .62f, -.62f, -.72f, .62f}, {6, .60f, -.70f, .62f, -.60f, -.70f, .62f}, f(18, REST)};

    /** The tick of the kick of the fourth M1. */
    private static float kicks(CombatAction a, float t) {
        // (0.243: out before him, held there in its head, swung off it)
        if (a == CombatAction.GENOS_U2_MISS) return t < 18 ? 0 : t < 21 ? 5.5f + (t - 18) / 3 * 3.5f : 9 + Math.min(1, (t - 21) / 13) * 1.0f; // (0.244)
        if (a == CombatAction.GENOS_U2_DOWN) return t > 5 ? 0 : 10 + t / 4 * 3.5f;
        if (a == CombatAction.GENOS_U2) return t < 10 ? 5.5f + (t - 7) / 3 * 3.5f : t < 31 ? 9 + Math.min(1, (t - 10) / 21) * 1.0f : 10 + (t - 31) / 4 * 3.5f;
        return a == CombatAction.GENOS_M1_4 ? t : a == CombatAction.GENOS_S4 ? t < 37 ? 0 : t < 44 ? 7.5f + Math.min(1.5f, (t - 37) * 0.75f) : 9 + (t - 44) * 0.6f : 0;
    }

    /** The right foot in the fourth. */
    private static final float[][] KICK = {{5.5f, 1.55f, -1.0f, .20f}, {7.5f, 1.15f, -.50f, .75f}, {9, .16f, -.42f, 1.45f}, {10.4f, .06f, -.44f, 1.42f}, {12, -.95f, -.62f, .95f}, {13.5f, -1.6f, -1.3f, .30f}};

    private GenosHand() {}

    private static float[] f(float t, float[] at) {
        return new float[]{t, at[0], at[1], at[2], at[3], at[4], at[5]};
    }

    private static float[] at(float[][] k, float t) {
        int i = 0;
        while (i < k.length - 2 && t > k[i + 1][0]) i++;
        float u = Mth.clamp((t - k[i][0]) / (k[i + 1][0] - k[i][0]), 0, 1);
        u = u * u * (3 - 2 * u);
        float[] out = new float[k[0].length];
        for (int j = 0; j < out.length; j++) out[j] = Mth.lerp(u, k[i][j], k[i + 1][j]);
        return out;
    }

    private static float[] fists(LocalPlayer p, float partial) {
        CombatAction a = AnimationSystem.current(p);
        return fists(a, AnimationSystem.age(p) + partial);
    }

    /** 0.246: his arms while he flies: out beside him; swept back, out of sight, as he goes as fast as he can. */
    private static float[] about() {
        float k = dev.bgblades.client.fx.GenosFlyFx.swept(net.minecraft.client.Minecraft.getInstance().player, net.minecraft.client.Minecraft.getInstance().getFrameTime());
        float[] q = new float[WINGS.length];
        for (int i = 0; i < q.length; i++) q[i] = net.minecraft.util.Mth.lerp(k, WINGS[i], SWEPT[i]);
        return q;
    }

    private static float[] fists(CombatAction a, float t) {
        float[] k = a == CombatAction.GENOS_U2 ? at(FLYKICK, t) : a == CombatAction.GENOS_U2_MISS ? at(MISSED, t) : a == CombatAction.GENOS_U2_DOWN ? at(MISSDOWN, t) : a == CombatAction.GENOS_U4 ? at(FURNACE, t) : a == CombatAction.GENOS_U3 ? at(CANNON, t) : a == CombatAction.GENOS_ULT ? at(ULT, t) : a == CombatAction.GENOS_DASH_PUNCH ? at(DASH, t) : a == CombatAction.GENOS_S3_CHARGE ? at(CHARGE, t) : a == CombatAction.GENOS_S3_HOLD ? f(0, PALM) : a == CombatAction.GENOS_S3 ? at(SHOT3, t) : a == CombatAction.BLOCK_START || a == CombatAction.BLOCK_HOLD || a == CombatAction.BLOCK_IMPACT ? f(0, GUARD) : a == CombatAction.GENOS_S1 ? at(RUSH, t) : a == CombatAction.GENOS_S1_BLAZE ? at(BLAZE, t) : a == CombatAction.GENOS_S1_HURL ? at(HURL, t) : a == CombatAction.GENOS_S2 ? at(GRAB, t) : a == CombatAction.GENOS_S2_PULL ? at(PULL, t) : a == CombatAction.GENOS_S4 ? at(DROP, t) : a == CombatAction.GENOS_FLY_OFF ? at(FLY_OFF, t) : a != null && a.isGenosAbout() ? f(0, about()) : a == CombatAction.GENOS_FLY_BLAST ? at(FLY_BLAST, t) : a == CombatAction.GENOS_FLY_LAND ? at(FLY_LAND, t) : a != null && a.isGenosM1() ? at(FISTS[a.comboIndex()], t) : f(0, REST);
        if (a == CombatAction.GENOS_FLY_OFF || a != null && a.isGenosAbout() || a == CombatAction.GENOS_U4 && t > 92 && t < 205 || a == CombatAction.GENOS_U3 && (t > 17 && t < 20.5f || t > 21 && t < 96) || a == CombatAction.GENOS_M1_3 && t > 3 && t < 6.4f || a == CombatAction.GENOS_S1_BLAZE && (t > 14 && t < 31 || t > 40 && t < 47) || a == CombatAction.GENOS_S1_HURL && (t > 2 && t < 6 || t > 38 && t < 64) || a == CombatAction.GENOS_S2 && t > 18 && t < 25.4f || a == CombatAction.GENOS_S1 && (t > 5.5f && t < 10 || t > FIN - 8 && t < FIN - 1.6f)) { // (the thrusters shake it)
            k[1] += 0.012f * Mth.sin(t * 9);
            k[2] += 0.012f * Mth.sin(t * 13);
        }
        return k;
    }

    private static Vector3f shoulder(boolean right) {
        return new Vector3f(right ? .72f : -.72f, -.95f, .20f);
    }

    /** Where his fists and elbows are seen, in the world: for the fire (fx/GenosFx): right fist, right shoulder, left fist, left shoulder, foot, hip. */
    public static Vec3[] world(LocalPlayer p, float partial) {
        Minecraft mc = Minecraft.getInstance();
        Camera c = mc.gameRenderer.getMainCamera();
        // (the hand is drawn with an angle of view of its own)
        double wide = Math.tan(Math.toRadians(mc.options.fov().get() / 2.0)) / Math.tan(Math.toRadians(35));
        float[] k = fists(p, partial);
        CombatAction a = AnimationSystem.current(p);
        float[] foot = at(KICK, kicks(a, AnimationSystem.age(p) + partial));
        Vector3f[] v = {new Vector3f(k[1], k[2], k[3]), shoulder(true), new Vector3f(k[4], k[5], k[6]), shoulder(false), new Vector3f(foot[1], foot[2], foot[3]), new Vector3f(.35f, -1.25f, .10f)};
        Vec3 left = new Vec3(c.getLeftVector()), up = new Vec3(c.getUpVector()), look = new Vec3(c.getLookVector());
        Vec3[] out = new Vec3[v.length];
        for (int i = 0; i < v.length; i++) out[i] = c.getPosition().add(left.scale(-v[i].x * wide)).add(up.scale(v[i].y * wide)).add(look.scale(v[i].z));
        return out;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onHand(RenderHandEvent event) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null || event.getHand() != InteractionHand.MAIN_HAND || !event.getItemStack().isEmpty() || p.isInvisible() || p.isScoping() || ClientCharacters.of(p) != CharacterType.GENOS) return;
        event.setCanceled(true);
        float partial = event.getPartialTick();
        float[] k = fists(p, partial);
        float[] open = GenosFx.open(p, partial);
        float heat = GenosFx.heat(p, partial), low = event.getEquipProgress() * 0.6f;
        for (int s = 0; s < 2; s++) {
            boolean right = s == 0;
            if (right && dev.bgblades.client.fx.GenosGrabFx.apart(p, partial)) continue; // (0.227)
            if (!right && k[5] < -1.0f || ClientLimbs.shownCut(p, right ? LimbSystem.ARM_R : LimbSystem.ARM_L, 0f) != LimbSystem.INTACT) continue;
            draw(event, new Vector3f(k[1 + 3 * s], k[2 + 3 * s] - low, k[3 + 3 * s]), shoulder(right), new Vector3f(right ? 6.0f : -6.0f, 11.9f, 0), j -> FighterSkin.ofArm(j, right), heat, open == null ? 0 : open[s], 1, Math.max(dev.bgblades.client.fx.GenosBlazeFx.open(p, partial), right ? dev.bgblades.client.fx.GenosShotFx.open(p, partial) : 0), right ? null : dev.bgblades.client.fx.GenosCannonFx.guns(p, partial));
        }
        CombatAction a = AnimationSystem.current(p);
        float t = AnimationSystem.age(p) + partial;
        // 0.224: the after-images of the fists in the flurry
        if (a == CombatAction.GENOS_S1) for (int s = 0; s < 2; s++) for (int j = 1; j < 4; j++) {
            float then = t - 0.5f * j, seen = GenosFx.trail(a, s, then) * (0.50f - 0.12f * j);
            float[] w = fists(a, then);
            if (seen < 0.05f || new Vector3f(w[1 + 3 * s], w[2 + 3 * s], w[3 + 3 * s]).distance(k[1 + 3 * s], k[2 + 3 * s], k[3 + 3 * s]) < 0.06f) continue;
            boolean right = s == 0;
            draw(event, new Vector3f(w[1 + 3 * s], w[2 + 3 * s] - low, w[3 + 3 * s]), shoulder(right), new Vector3f(right ? 6.0f : -6.0f, 11.9f, 0), i -> FighterSkin.ofArm(i, right), 1, 0, seen, 0);
        }
        t = kicks(a, t);
        if (t < KICK[0][0] || t > KICK[KICK.length - 1][0]) return;
        float[] foot = at(KICK, t);
        draw(event, new Vector3f(foot[1], foot[2], foot[3]), new Vector3f(.35f, -1.25f, .10f), new Vector3f(1.9f, 1.2f, 0), FighterSkin::ofRightLeg, 0, 0, 1, 0);
    }

    private static void draw(RenderHandEvent event, Vector3f end, Vector3f from, Vector3f rest, java.util.function.IntPredicate joints, float heat, float open, float seen, float palm) {
        draw(event, end, from, rest, joints, heat, open, seen, palm, null);
    }

    /** A straight limb of the model from 'from' to 'end' (view space, z = ahead); rest = its end in the model (pixels). */
    private static void draw(RenderHandEvent event, Vector3f end, Vector3f from, Vector3f rest, java.util.function.IntPredicate joints, float heat, float open, float seen, float palm, float[] guns) {
        Vector3f way = new Vector3f(end).sub(from).mul(1, 1, -1).normalize();
        PoseStack ps = event.getPoseStack();
        ps.pushPose();
        ps.translate(end.x, end.y, -end.z);
        ps.mulPose(new Quaternionf().rotationTo(new Vector3f(0, -1, 0), way));
        ps.translate(-rest.x / 16, -rest.y / 16, -rest.z / 16);
        FighterSkin.limb(ps.last(), event.getMultiBufferSource(), joints, heat, open, event.getPackedLight(), seen, palm, guns);
        ps.popPose();
    }
}
