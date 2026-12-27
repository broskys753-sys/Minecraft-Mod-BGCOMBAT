package dev.bgblades.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.bgblades.BGBlades;
import dev.bgblades.animation.BGAnimations;
import dev.bgblades.combat.CombatAction;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import yesman.epicfight.api.animation.types.LayerOffAnimation;
import yesman.epicfight.api.animation.types.LinkAnimation;
import yesman.epicfight.api.client.animation.ClientAnimator;
import yesman.epicfight.api.client.animation.Layer;
import yesman.epicfight.api.utils.math.OpenMatrix4f;
import yesman.epicfight.world.capabilities.EpicFightCapabilities;
import yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch;

import java.io.Reader;

/**
 * 0.173: the way of Muichiro's katana through his four M1s (0.174: the cut of his dash and his parry too), as his clips have it (skins/muichiro_blade.json, written by tools/muichirom1.py:
 * fist and point at every one of their frames): the trails, the cuts in the ground and the sword before his own eyes follow it.
 */
public final class MuichiroBlade {
    private MuichiroBlade() {}

    /** Fist, and from there to the point; model space (x = his right, y = up, -z = ahead), blocks. */
    public record Way(Vec3 fist, Vec3 way) {}

    /** Which of his clips he is in, and at which of its ticks (its clip runs on after the M1 is over). */
    public record Now(CombatAction action, float t) {}

    private static final CombatAction[] CLIPS = {CombatAction.MUICHIRO_M1_1, CombatAction.MUICHIRO_M1_2, CombatAction.MUICHIRO_M1_3, CombatAction.MUICHIRO_M1_4,
            CombatAction.MUICHIRO_DASH_SLASH, CombatAction.MUICHIRO_BLOCK_START, CombatAction.MUICHIRO_BLOCK_HOLD, CombatAction.MUICHIRO_BLOCK_IMPACT};
    /** When each clip begins to put the sword away (tools/efanim/anims_muichiro_m1.py: _away). */
    private static final float[] AWAY = {11, 10, 17, 24, 22};
    private static Way[][] ways;
    private static boolean broken;

    /** 0..3 = his M1s, 4 = the cut of the dash, 5..7 = the parry. */
    public static int index(CombatAction a) {
        for (int i = 0; i < CLIPS.length; i++) if (CLIPS[i] == a) return i;
        return 0;
    }

    static boolean parry(CombatAction a) {
        return index(a) >= 5;
    }

    private static boolean load() {
        if (ways != null) return true;
        if (broken) return false;
        try (Reader in = Minecraft.getInstance().getResourceManager().openAsReader(new ResourceLocation(BGBlades.MOD_ID, "skins/muichiro_blade.json"))) {
            JsonObject all = JsonParser.parseReader(in).getAsJsonObject();
            Way[][] out = new Way[CLIPS.length][];
            for (int i = 0; i < CLIPS.length; i++) {
                JsonArray a = all.getAsJsonArray(CLIPS[i].animation);
                out[i] = new Way[a.size()];
                int n = 0;
                for (JsonElement e : a) {
                    JsonArray p = e.getAsJsonArray();
                    Vec3 f = new Vec3(p.get(0).getAsDouble(), p.get(1).getAsDouble(), -p.get(2).getAsDouble());
                    out[i][n++] = new Way(f, new Vec3(p.get(3).getAsDouble(), p.get(4).getAsDouble(), -p.get(5).getAsDouble()).subtract(f));
                }
            }
            ways = out;
        } catch (Exception ex) {
            broken = true;
            BGBlades.LOGGER.error("The way of Muichiro's katana cannot be read", ex);
        }
        return ways != null;
    }

    private static Vec3 spline(Vec3 a, Vec3 b, Vec3 c, Vec3 d, double u) {
        double u2 = u * u, u3 = u2 * u;
        return a.scale(-0.5 * u3 + u2 - 0.5 * u).add(b.scale(1.5 * u3 - 2.5 * u2 + 1)).add(c.scale(-1.5 * u3 + 2 * u2 + 0.5 * u)).add(d.scale(0.5 * u3 - 0.5 * u2));
    }

    /** Where it is at that tick of that M1; null = the file cannot be read. */
    public static Way at(CombatAction a, float t) {
        if (!load()) return null;
        Way[] w = ways[index(a)];
        float x = Mth.clamp(t * 3, 0, w.length - 1.001f);
        int i = (int) x;
        Way p = w[Math.max(0, i - 1)], q = w[i], r = w[i + 1], s = w[Math.min(w.length - 1, i + 2)];
        return new Way(spline(p.fist, q.fist, r.fist, s.fist, x - i), spline(p.way, q.way, r.way, s.way, x - i).normalize().scale(q.way.length()));
    }

    /** His clip in this picture, or null. */
    public static Now now(LivingEntityPatch<?> patch, float partial) {
        ClientAnimator a = patch == null ? null : patch.getClientAnimator();
        if (a == null) return null;
        for (Layer l : a.getAllLayers()) {
            if (l.isOff() || l.animationPlayer.getAnimation().get() instanceof LayerOffAnimation) continue;
            for (CombatAction m : CLIPS) {
                if (l.animationPlayer.getRealAnimation() != BGAnimations.get(m)) continue;
                boolean link = l.animationPlayer.getAnimation().get() instanceof LinkAnimation;
                return new Now(m, link ? 0 : 20 * Mth.lerp(partial, l.animationPlayer.getPrevElapsedTime(), l.animationPlayer.getElapsedTime()));
            }
        }
        return null;
    }

    public static Now now(LivingEntity e, float partial) {
        return now(patch(e), partial);
    }

    private static LivingEntityPatch<?> patch(LivingEntity e) {
        return EpicFightCapabilities.getEntityPatch(e, LivingEntityPatch.class);
    }

    /** Model space -> world, for him in this picture; null = he has no body of Epic Fight's. */
    public static java.util.function.UnaryOperator<Vec3> frame(LivingEntity e, float partial) {
        LivingEntityPatch<?> patch = patch(e);
        if (patch == null) return null;
        OpenMatrix4f model = patch.getModelMatrix(partial);
        Vec3 base = new Vec3(Mth.lerp(partial, e.xo, e.getX()), Mth.lerp(partial, e.yo, e.getY()), Mth.lerp(partial, e.zo, e.getZ()));
        return p -> BladeRenderer.toWorld(model, base, p);
    }

    /** {how much it is in its scabbard 0..1, how far out of it along itself, blocks} at that moment of the clip: the same numbers as in anims_muichiro_m1.py. */
    static float[] sheathed(Now n) {
        if (n.action == CombatAction.MUICHIRO_BLOCK_HOLD || n.action == CombatAction.MUICHIRO_BLOCK_IMPACT) return new float[]{0, 0};
        if (n.action == CombatAction.MUICHIRO_BLOCK_START) return drawn(n.t, 0.3f, 1.1f, 1.7f, 0.6f);
        if (n.action == CombatAction.MUICHIRO_DASH_SLASH && n.t < 2.2f) return drawn(n.t, 0.2f, 0.9f, 1.4f, 0.7f);
        float away = AWAY[index(n.action)], k, out;
        if (n.action == CombatAction.MUICHIRO_M1_1 && n.t < 2.2f) {
            k = 1 - Mth.clamp((n.t - 1.6f) / 0.6f, 0, 1);
            out = n.t < 0.7f ? 0 : n.t < 1.6f ? 0.7f * (n.t - 0.7f) / 0.9f : 0.7f + 0.1f * (n.t - 1.6f) / 0.6f;
        } else {
            k = Mth.clamp((n.t - away - 2) / 3, 0, 1);
            out = 0.55f * (1 - Mth.clamp((n.t - away - 5) / 4, 0, 1));
        }
        return new float[]{k * k * (3 - 2 * k), out};
    }

    /** It slides out from tick a to b, and is in his hand at c. */
    private static float[] drawn(float t, float a, float b, float c, float far) {
        float k = 1 - Mth.clamp((t - b) / (c - b), 0, 1);
        return new float[]{k * k * (3 - 2 * k), far * Mth.clamp((t - a) / (b - a), 0, 1) + (0.8f - far) * (1 - k)};
    }

    /** The point of the blade as the picture has it and as the file says (test run's log). */
    static double off(LivingEntity e, float partial, Vec3 tip) {
        Now n = now(e, partial);
        Way w = n == null ? null : at(n.action, n.t);
        return w == null ? -1 : w.fist.add(w.way).distanceTo(tip);
    }
}
