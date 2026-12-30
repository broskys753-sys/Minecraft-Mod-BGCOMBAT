package dev.bgblades.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.minecraft.MinecraftProfileTexture;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.bgblades.BGBlades;
import dev.bgblades.client.fx.GuardFx;
import dev.bgblades.client.fx.GojoHonoredFx;
import dev.bgblades.client.fx.GojoRedFx;
import dev.bgblades.combat.CharacterType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector4f;
import yesman.epicfight.api.animation.Joint;
import yesman.epicfight.api.client.forgeevent.PrepareModelEvent;
import yesman.epicfight.api.client.model.SkinnedMesh;
import yesman.epicfight.api.client.model.VertexBuilder;
import yesman.epicfight.api.model.Armature;
import yesman.epicfight.api.utils.math.OpenMatrix4f;
import yesman.epicfight.api.utils.math.Vec2i;
import yesman.epicfight.client.mesh.HumanoidMesh;
import yesman.epicfight.client.renderer.patched.entity.PatchedLivingEntityRenderer;
import yesman.epicfight.client.renderer.patched.layer.PatchedLayer;
import yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch;

import java.io.Reader;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * The looks of the fighters: Akaza's (0.114), Gojo's (0.125), Igris' (0.144; tools/igrisskin.py: his pieces are meshes, his cape and plume are in IgrisCloth). Whoever plays one wears a painted body - a common player skin,
 * put in the place of his own for as long as he plays that character, so that everything that draws him shows it: the body, the bare hands, a limb cut off - and over it
 * the parts in relief (hair, jacket, trousers, cord, beads), boxes that follow the joints of Epic Fight's body.
 * Akaza's come from tools/akazaskin.py, Gojo's from Blockbench (tools/gojomodel.js, then tools/gojoexport.py); the boxes are
 * read from the Blockbench files themselves (skins/akaza.bbmodel, skins/gojo.bbmodel).
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, value = Dist.CLIENT)
public final class FighterSkin {
    /** What one character looks like: the painted body, the picture and the model of the parts in relief. */
    private static final class Look {
        final String name;
        final ResourceLocation skin, parts, model;
        List<Side> sides;

        Look(String name) {
            this.name = name;
            skin = tex(name + "_skin");
            parts = tex(name + "_parts");
            model = new ResourceLocation(BGBlades.MOD_ID, "skins/" + name + ".bbmodel");
        }
    }

    private static final Look AKAZA = new Look("akaza"), GOJO = new Look("gojo"), IGRIS = new Look("igris"), SWORD = new Look("igris_sword"), KATANA = new Look("muichiro_katana"),
            MUICHIRO = new Look("muichiro"), // (0.169; tools/muichiroskin.py; his haori and long hair: MuichiroCloth)
            GENOS = new Look("genos"); // (0.222; tools/genosmodel.js in Blockbench, tools/genosexport.py)
    private static final ResourceLocation EMBERS = tex("genos_embers");
    /** 0.203: how much the lines of Genos' arms burn, by the player's id: 0 (not in here) = black, 1 = fire. Only the test sets it: in play fx/GenosFx.heat does (0.223). */
    private static final Map<Integer, Float> KINDLED = new HashMap<>();

    public static void kindle(int id, float heat) {
        if (heat <= 0) KINDLED.remove(id);
        else KINDLED.put(id, Math.min(1, heat));
    }

    /** null = he keeps his own looks. */
    private static Look look(LivingEntity e) {
        CharacterType c = ClientCharacters.of(e);
        return c == CharacterType.AKAZA ? AKAZA : c == CharacterType.GOJO ? GOJO : c == CharacterType.IGRIS ? IGRIS : c == CharacterType.MUICHIRO ? MUICHIRO : c == CharacterType.GENOS ? GENOS : null;
    }

    private static boolean ours(ResourceLocation skin) {
        return AKAZA.skin.equals(skin) || GOJO.skin.equals(skin) || IGRIS.skin.equals(skin) || MUICHIRO.skin.equals(skin) || GENOS.skin.equals(skin);
    }

    /** 0.145: Igris' greatsword (IgrisSword draws it). */
    static List<Side> sword() {
        return sides(SWORD);
    }

    /** 0.171: Muichiro's katana and scabbard (MuichiroKatana draws them). */
    static List<Side> katana() {
        return sides(KATANA);
    }

    static RenderType katanaLook() {
        return RenderType.entityCutoutNoCull(KATANA.parts);
    }

    static RenderType swordLook() {
        return RenderType.entityCutoutNoCull(SWORD.parts);
    }

    private FighterSkin() {}

    private static ResourceLocation tex(String name) {
        return new ResourceLocation(BGBlades.MOD_ID, "textures/entity/" + name + ".png");
    }

    // ================================================================== the painted body
    /** What a player wore before: his own skin, cape and arms. */
    private record Own(ResourceLocation skin, ResourceLocation cape, String arms) {}

    private static final Map<PlayerInfo, Own> OWN = new WeakHashMap<>();
    /** PlayerInfo's pictures and the width of the arms, found by their types (the names change outside the workshop). */
    private static Field pictures, arms;
    private static boolean failed;

    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.START || mc.level == null || mc.getConnection() == null || failed) return;
        try {
            for (AbstractClientPlayer p : mc.level.players()) {
                PlayerInfo info = mc.getConnection().getPlayerInfo(p.getUUID());
                if (info != null) dress(info, look(p));
            }
        } catch (Throwable t) {
            failed = true;
            BGBlades.LOGGER.error("The fighter's skin cannot be put on", t);
        }
    }

    @SuppressWarnings("unchecked")
    private static void dress(PlayerInfo info, Look look) throws IllegalAccessException {
        Own own = OWN.get(info);
        if (look == null && own == null) return;
        if (pictures == null) {
            for (Field f : PlayerInfo.class.getDeclaredFields()) {
                if (f.getType() == Map.class) pictures = f;
                if (f.getType() == String.class) arms = f;
            }
            pictures.setAccessible(true);
            arms.setAccessible(true);
        }
        Map<MinecraftProfileTexture.Type, ResourceLocation> m = (Map<MinecraftProfileTexture.Type, ResourceLocation>) pictures.get(info);
        if (look != null) {
            info.getSkinLocation(); // (asks for his own, if nobody has yet: it comes later and is kept for afterwards)
            boolean first = own == null, came = !ours(m.get(MinecraftProfileTexture.Type.SKIN)), cape = m.containsKey(MinecraftProfileTexture.Type.CAPE);
            if (!first && !came && !cape && look.skin.equals(m.get(MinecraftProfileTexture.Type.SKIN))) return;
            OWN.put(info, new Own(first || came ? m.get(MinecraftProfileTexture.Type.SKIN) : own.skin,
                    cape ? m.get(MinecraftProfileTexture.Type.CAPE) : first ? null : own.cape, first || came ? (String) arms.get(info) : own.arms));
            m.put(MinecraftProfileTexture.Type.SKIN, look.skin);
            m.remove(MinecraftProfileTexture.Type.CAPE);
            arms.set(info, "default");
        } else {
            OWN.remove(info);
            if (ours(m.get(MinecraftProfileTexture.Type.SKIN))) {
                put(m, MinecraftProfileTexture.Type.SKIN, own.skin);
                arms.set(info, own.arms);
            }
            if (own.cape != null) m.putIfAbsent(MinecraftProfileTexture.Type.CAPE, own.cape);
        }
    }

    private static void put(Map<MinecraftProfileTexture.Type, ResourceLocation> m, MinecraftProfileTexture.Type type, ResourceLocation what) {
        if (what == null) m.remove(type);
        else m.put(type, what);
    }

    // ================================================================== the parts in relief
    /** One side of a box at rest (model space, 1 = 16 px): four corners, the way it faces, its picture; joint = what it follows (-1 = the trunk: chest and waist share it by height; KNEE_R/L = halfway between thigh and shin, SHOULDER_R/L = halfway between chest and arm); glow = always in full light; ember = catches fire (Genos' arms: kindle);
     *  open = where a plate of Genos' arms goes when it opens (0.223: fx/GenosFx.open), vent = what then burns in its place (null = it does not open, there is nothing under it); rear = a mouth of the thrusters on his back (0.227: alight only in his second ability: fx/GenosGrabFx.back);
     *  hand = 0.228, Genos': CLOSED, OPEN (shown in its stead: fx/GenosShotFx.open, 0.229 both: fx/GenosBlazeFx.open; the left one is the right one mirrored), FINGER and THUMB of the open one, which unfold; 0 = neither;
     *  sway = how much the wind moves each corner (0.131: the locks of the hair, more towards the tip; null = not at all). */
    record Side(int joint, boolean painted, Vec3[] at, Vec3 normal, float[] u, float[] v, float[] sway, float seed, boolean glow, boolean ember, Vec3[] round, Vec3 open, Vec3[] vent, boolean rear, int hand) {
        /** Which way the light sees a corner: rounded pieces (round, 0.178) have a normal for each. */
        Vec3 facing(int i) {
            return round == null ? normal : round[i];
        }
    }

    private static final String[] JOINTS = {"Head", "Root", "Arm_R", "Hand_R", "Arm_L", "Hand_L", "Thigh_R", "Leg_R", "Thigh_L", "Leg_L", "Torso", "Chest", "Tool_R"};
    private static final int TORSO = 10, CHEST = 11, TOOL = 12, KNEE_R = 13, KNEE_L = 14, SHOULDER_R = 15, SHOULDER_L = 16;
    /** The jacket is cut in slices this high (pixels), to bend with the trunk. */
    private static final float SLICE = 2;

    /** Which corners make each side: x, y, z of the lower (0) or upper (1) bound, from the top left as seen from outside. */
    private static final Map<String, String[]> CORNERS = Map.of("north", new String[]{"110", "010", "000", "100"}, "south", new String[]{"011", "111", "101", "001"},
            "east", new String[]{"111", "110", "100", "101"}, "west", new String[]{"010", "011", "001", "000"},
            "up", new String[]{"010", "110", "111", "011"}, "down", new String[]{"001", "101", "100", "000"});
    private static final Map<String, Vector3f> FACING = Map.of("north", new Vector3f(0, 0, -1), "south", new Vector3f(0, 0, 1), "east", new Vector3f(1, 0, 0),
            "west", new Vector3f(-1, 0, 0), "up", new Vector3f(0, 1, 0), "down", new Vector3f(0, -1, 0));

    private static List<Side> sides(Look look) {
        if (look.sides != null) return look.sides;
        List<Side> out = new ArrayList<>();
        try (Reader r = Minecraft.getInstance().getResourceManager().openAsReader(look.model)) {
            JsonObject model = JsonParser.parseReader(r).getAsJsonObject();
            float res = model.getAsJsonObject("resolution").get("width").getAsFloat();
            Map<String, String> group = new HashMap<>();
            for (JsonElement g : model.getAsJsonArray("outliner")) {
                if (g.isJsonObject()) gather(g.getAsJsonObject(), g.getAsJsonObject().get("name").getAsString(), group);
            }
            for (JsonElement el : model.getAsJsonArray("elements")) {
                JsonObject e = el.getAsJsonObject();
                String g = group.getOrDefault(e.get("uuid").getAsString(), "base");
                if (g.equals("base")) continue;
                if (e.has("vertices")) mesh(look, out, e, g, res);
                else box(look, out, e, g, res);
            }
        } catch (Throwable t) {
            BGBlades.LOGGER.error("The model of {} cannot be read", look.name, t);
        }
        BGBlades.LOGGER.info("Skin of {}: {} sides in relief", look.name, out.size());
        // 0.229: the open left hand: the right one in a mirror
        if (look == GENOS) for (Side s : List.copyOf(out)) if (s.hand >= OPEN && s.joint == 3) {
            Vec3[] at = new Vec3[4];
            for (int i = 0; i < 4; i++) at[i] = new Vec3(-s.at[i].x, s.at[i].y, s.at[i].z);
            out.add(new Side(5, s.painted, at, new Vec3(-s.normal.x, s.normal.y, s.normal.z), s.u, s.v, s.sway, s.seed, s.glow, s.ember, s.round, s.open, s.vent, s.rear, s.hand));
        }
        return look.sides = out;
    }

    private static void gather(JsonObject group, String name, Map<String, String> into) {
        for (JsonElement c : group.getAsJsonArray("children")) {
            if (c.isJsonObject()) gather(c.getAsJsonObject(), name, into);
            else into.put(c.getAsString(), name);
        }
    }

    private static Vector3f vec(JsonObject e, String key) {
        JsonArray a = e.getAsJsonArray(key);
        return a == null ? new Vector3f() : new Vector3f(a.get(0).getAsFloat(), a.get(1).getAsFloat(), a.get(2).getAsFloat());
    }

    /** 0.144: a piece with slanted sides (a mesh of Blockbench): three or four corners each, in their order round the side. */
    private static void mesh(Look look, List<Side> out, JsonObject e, String group, float res) {
        String name = e.get("name").getAsString();
        Vector3f origin = vec(e, "origin"), turn = vec(e, "rotation").mul((float) Math.PI / 180);
        Quaternionf q = new Quaternionf().rotationZYX(turn.z, turn.y, turn.x);
        Map<String, Vector3f> at = new HashMap<>();
        float mid = 0;
        for (Map.Entry<String, JsonElement> v : e.getAsJsonObject("vertices").entrySet()) {
            JsonArray a = v.getValue().getAsJsonArray();
            Vector3f p = q.transform(new Vector3f(a.get(0).getAsFloat(), a.get(1).getAsFloat(), a.get(2).getAsFloat())).add(origin);
            at.put(v.getKey(), p);
            mid += p.y;
        }
        mid /= Math.max(1, at.size());
        boolean right = group.endsWith("_R"), arm = group.startsWith("arm"), leg = group.startsWith("leg");
        int joint = group.equals("head") ? 0 : group.equals("root") ? 1 : arm ? (right ? 2 : 4) : leg ? (right ? 6 : 8) : -1;
        int build = joint < 0 ? TRUNK : joint == 0 ? HEAD : joint == 1 ? WAIST : arm ? ARM : LEG;
        if (arm) joint = name.startsWith("pauldron") ? right ? SHOULDER_R : SHOULDER_L : name.startsWith("low_") ? joint + 1 : joint;
        if (leg) joint = name.startsWith("knee") ? right ? KNEE_R : KNEE_L : mid < 6 ? joint + 1 : joint;
        // 0.178: "soft_": a rounded piece (Muichiro's hair): every point faces the way its sides do together
        Map<String, Vec3> round = name.startsWith("soft_") ? new HashMap<>() : null;
        if (round != null) for (Map.Entry<String, JsonElement> f : e.getAsJsonObject("faces").entrySet()) {
            JsonArray ids = f.getValue().getAsJsonObject().getAsJsonArray("vertices");
            Vec3[] p = new Vec3[4];
            for (int i = 0; i < 4; i++) p[i] = new Vec3(at.get(ids.get(Math.min(i, ids.size() - 1)).getAsString()));
            Vec3 n = p[2].subtract(p[0]).cross(p[3].subtract(p[1]));
            for (JsonElement id : ids) round.merge(id.getAsString(), n, Vec3::add);
        }
        for (Map.Entry<String, JsonElement> f : e.getAsJsonObject("faces").entrySet()) {
            JsonObject face = f.getValue().getAsJsonObject();
            JsonArray ids = face.getAsJsonArray("vertices");
            if (ids.size() < 3 || !face.has("texture") || face.get("texture").isJsonNull()) continue;
            Vec3[] p = new Vec3[4];
            float[] u = new float[4], v = new float[4];
            Vec3[] soft = round == null ? null : new Vec3[4];
            for (int i = 0; i < 4; i++) {
                String id = ids.get(Math.min(i, ids.size() - 1)).getAsString();
                JsonArray uv = face.getAsJsonObject("uv").getAsJsonArray(id);
                p[i] = new Vec3((look == SWORD || look == KATANA ? new Vector3f(at.get(id)) : shape(look, build, new Vector3f(at.get(id)))).mul(1 / 16f));
                u[i] = uv.get(0).getAsFloat() / res;
                v[i] = uv.get(1).getAsFloat() / res;
                if (soft != null) soft[i] = round.get(id).normalize();
            }
            out.add(new Side(joint, face.get("texture").getAsInt() == 0, p, p[2].subtract(p[0]).cross(p[3].subtract(p[1])).normalize(), u, v, null, 0, name.startsWith("glow"), name.contains("ember_"), soft, null, null, false, 0));
        }
    }

    private static void box(Look look, List<Side> out, JsonObject e, String group, float res) {
        Vector3f from = vec(e, "from"), to = vec(e, "to"), pivot = vec(e, "origin"), turn = vec(e, "rotation").mul((float) Math.PI / 180);
        Quaternionf q = new Quaternionf().rotationZYX(turn.z, turn.y, turn.x);
        Vector3f mid = new Vector3f(from).add(to).mul(0.5f);
        // (lock_<name>_<n>, fringe_<x>_<n>: the pieces of one lock from the root to the tip, each with its tip end at +z)
        String[] piece = e.get("name").getAsString().split("_");
        boolean loose = look == GOJO && (piece[0].equals("lock") || piece[0].equals("fringe")) && piece[piece.length - 1].matches("\\d+");
        int nth = loose ? Integer.parseInt(piece[piece.length - 1]) : 0;
        float seed = loose ? (e.get("name").getAsString().replaceAll("_\\d+$", "").hashCode() & 1023) / 1023f * 6.28f : 0;
        boolean right = group.endsWith("_R");
        int joint = switch (group) {
            case "head" -> 0;
            case "root" -> 1;
            case "arm_R", "arm_L" -> (right ? 2 : 4) + (mid.y < 18 || e.get("name").getAsString().startsWith("low_blade_") ? 1 : 0);
            case "leg_R", "leg_L" -> (right ? 6 : 8) + (mid.y < 6 ? 1 : 0);
            default -> -1;
        };
        int build = joint < 0 ? TRUNK : joint == 0 ? HEAD : joint == 1 ? WAIST : joint < 6 ? ARM : LEG;
        String name = e.get("name").getAsString();
        if (group.startsWith("leg") && name.startsWith("knee")) joint = right ? KNEE_R : KNEE_L;
        if (group.startsWith("arm") && name.startsWith("pauldron")) joint = right ? SHOULDER_R : SHOULDER_L;
        if (name.startsWith("pauldron_ult_")) joint = -1; // (0.234: upright on the shoulder, whatever the arm does)
        Vec3 open = look == GENOS && group.startsWith("arm") ? opening(name, right) : null;
        boolean hair = name.startsWith("hair") || name.startsWith("fringe") || name.startsWith("lock");
        for (Map.Entry<String, JsonElement> f : e.getAsJsonObject("faces").entrySet()) {
            JsonObject face = f.getValue().getAsJsonObject();
            if (!face.has("texture") || face.get("texture").isJsonNull()) continue;
            JsonArray uv = face.getAsJsonArray("uv");
            float u0 = uv.get(0).getAsFloat() / res, v0 = uv.get(1).getAsFloat() / res, u1 = uv.get(2).getAsFloat() / res, v1 = uv.get(3).getAsFloat() / res;
            // the hair takes the light partly by its own sides, partly like the round head it makes up
            Vector3f n = q.transform(new Vector3f(FACING.get(f.getKey())));
            if (hair) n.mul(1.2f).add(new Vector3f(mid).sub(0, 28.5f, 0.2f).normalize()).add(0, 0.5f, 0).normalize();
            Vector3f[] at = new Vector3f[4];
            float[] sway = loose ? new float[4] : null;
            for (int i = 0; i < 4; i++) {
                String c = CORNERS.get(f.getKey())[i];
                at[i] = new Vector3f(c.charAt(0) == '1' ? to.x : from.x, c.charAt(1) == '1' ? to.y : from.y, c.charAt(2) == '1' ? to.z : from.z);
                q.transform(at[i].sub(pivot)).add(pivot);
                if (loose) sway[i] = Math.min(1f, (float) Math.pow((nth + (c.charAt(2) == '1' ? 1 : 0)) / 4.5f, 1.25));
            }
            boolean upright = !f.getKey().equals("up") && !f.getKey().equals("down");
            // 0.223: under a plate that opens: the same box, a little smaller
            Vec3[] vent = null;
            if (open != null && !name.contains("ember_")) {
                vent = new Vec3[4];
                for (int i = 0; i < 4; i++) {
                    String c = CORNERS.get(f.getKey())[i];
                    Vector3f p = new Vector3f(c.charAt(0) == '1' ? to.x - VENT : from.x + VENT, c.charAt(1) == '1' ? to.y - VENT : from.y + VENT, c.charAt(2) == '1' ? to.z - VENT : from.z + VENT);
                    vent[i] = new Vec3(q.transform(p.sub(pivot)).add(pivot).mul(1 / 16f));
                }
            }
            if (look == GENOS && name.startsWith("low_ember_cross") && f.getKey().equals("north")) hot = new float[]{(u0 + u1) / 2, (v0 + v1) / 2};
            int cuts = joint < 0 && upright ? Math.max(1, Math.round((to.y - from.y) / SLICE)) : 1;
            for (int k = 0; k < cuts; k++) {
                float a = k / (float) cuts, b = (k + 1) / (float) cuts;
                out.add(new Side(joint, face.get("texture").getAsInt() == 0,
                        new Vec3[]{on(look, build, at[0], at[3], a), on(look, build, at[1], at[2], a), on(look, build, at[1], at[2], b), on(look, build, at[0], at[3], b)}, new Vec3(n),
                        new float[]{u0, u1, u1, u0}, new float[]{v0 + (v1 - v0) * a, v0 + (v1 - v0) * a, v0 + (v1 - v0) * b, v0 + (v1 - v0) * b}, sway, seed, name.startsWith("glow"), name.contains("ember_") && (joint >= 0 || name.startsWith("rig_")), null, open, vent, look == GENOS && name.startsWith("vent_ember"), look == GENOS ? hand(name) : 0));
            }
        }
    }

    /** How much smaller than its plate the fire under it is (pixels); where the picture of the fire is brightest. */
    private static final float VENT = 0.13f;
    private static float[] hot = {0, 0};

    private static final int CLOSED = 1, OPEN = 2, FINGER = 3, THUMB = 4, FIN = 5, GUN = 6, RIG = 13; // (0.242: RIG + n: part n of the furnace, fx/GenosFurnaceFx.rig) // (0.240: GUN the mouth of the cannon, GUN + 1 .. 6 its blades: fx/GenosCannonFx.guns) // (0.234: a piece of the thrusters of the ultimate)

    private static int hand(String name) {
        if (name.startsWith("rig_")) return RIG + Integer.parseInt(name.substring(4, 6));
        if (name.startsWith("low_gun_")) return GUN;
        if (name.startsWith("low_blade_")) return GUN + 1 + name.charAt(10) - '0';
        return name.startsWith("pauldron_ult_") ? FIN : name.startsWith("low_open_finger") ? FINGER : name.startsWith("low_open_thumb") ? THUMB : name.startsWith("low_open") ? OPEN : name.startsWith("low_hand") || name.startsWith("low_finger") || name.startsWith("low_thumb") ? CLOSED : 0;
    }

    /** Not to be seen: the open hand while it is closed, the closed one while it is not. */
    private static boolean hidden(Side s, float palm) {
        if (s.hand == FIN || s.hand >= GUN) return palm < 0.02f; // (how far they are up)
        return s.hand != 0 && (s.hand == CLOSED) == (palm > 0.01f);
    }

    /** The open hand at rest is bent back from the wrist, the fingers spread; k = how far it has got to that out of a fist. way = p is a direction, not a place. */
    private static Vec3 unfold(Side s, Vec3 p, float k, boolean way) {
        if (s.hand >= RIG) return way || k == 1 ? p : rig(s.hand - RIG, p, k);
        if (s.hand >= GUN) return gun(s.hand - GUN, p, k, way);
        if (s.hand < OPEN || k >= 1) return p;
        if (s.hand == FIN) return way ? p : p.add(0, (k - 1) * 5.8 / 16, 0);
        if (s.joint != 5) return unfolded(s, p, k, way);
        p = unfolded(s, new Vec3(-p.x, p.y, p.z), k, way);
        return new Vec3(-p.x, p.y, p.z);
    }

    /** 0.242: where each part of the furnace grows from (pixels, his right one; tools/genosmodel.js: GEN.furnace has the same numbers): blades, nozzles, dark ones, discs. */
    private static final float[][] ROOTS = {{8.4f, 22}, {4.3f, 22}, {13, 19.6f}, {8.9f, 17.2f}, {5, 17.2f}, {9.4f, 23.9f}, {3.3f, 24}, {6.7f, 22}, {12.4f, 22}, {15.6f, 19.6f}, {9, 16.6f}};

    /** The block unfolds from its middle, its ends slide out of it, everything else grows out of its root. */
    private static Vec3 rig(int part, Vec3 p, float k) {
        double y = 19.6 / 16, z = -6.6 / 16;
        if (part == 0) return new Vec3(p.x * (0.75 + 0.25 * k), y + (p.y - y) * k, z + 2.3 / 16 + (p.z - z - 2.3 / 16) * k);
        if (part == 1) return p.add(-Math.signum(p.x) * (1 - k) * 5.2 / 16, 0, 0).multiply(1, 1, 0.98);
        if (part == 24) return new Vec3(Math.signum(p.x) * 3.5 / 16 + (p.x - Math.signum(p.x) * 3.5 / 16) * k, y + (p.y - y) * k, p.z);
        float[] r = ROOTS[(part - 2) / 2];
        double x0 = (part % 2 == 0 ? r[0] : -r[0]) / 16, y0 = r[1] / 16;
        return new Vec3(x0 + (p.x - x0) * k, y0 + (p.y - y0) * k, z + (p.z - z) * Math.min(1, k));
    }

    /** 0.240: the mouth slides out of the wrist; a blade swings out from where it is held, folded back along the forearm (tools/genosmodel.js: GEN.cannon). */
    private static Vec3 gun(int part, Vec3 p, float k, boolean way) {
        if (part == 0) return way || k >= 1 ? p : new Vec3((p.x + 5.8 / 16) * (0.8 + 0.2 * k) - 5.8 / 16, p.y + (1 - k) * 2.6 / 16, p.z * (0.8 + 0.2 * k));
        double g = Math.toRadians(30 + (part - 1) * 60), dx = Math.sin(g), dz = Math.cos(g), x0 = (-5.8 + 1.5 * dx) / 16, y0 = 13.35 / 16, z0 = 1.5 * dz / 16;
        double x = way ? p.x : p.x - x0, y = way ? p.y : p.y - y0, z = way ? p.z : p.z - z0, out = x * dx + z * dz, ax = x - out * dx, az = z - out * dz;
        double a = (1 - k) * 1.5, c = Math.cos(a), n = Math.sin(a), size = way ? 1 : 0.22 + 0.78 * Math.min(1, Math.sqrt(Math.max(0, k)));
        double o = (out * c - y * n) * size, u = (y * c + out * n) * size;
        ax *= size;
        az *= size;
        return way ? new Vec3(o * dx + ax, u, o * dz + az) : new Vec3(x0 + o * dx + ax, y0 + u, z0 + o * dz + az);
    }

    private static Vec3 unfolded(Side s, Vec3 p, float k, boolean way) {
        if (s.hand == FINGER) p = hinge(p, 12.6 / 16, -1.9 / 16, (1 - k) * 1.8, way);
        if (s.hand == THUMB) {
            double a = (1 - k) * 1.1, c = Math.cos(a), n = Math.sin(a), x = p.x - (way ? 0 : 4.3 / 16), y = p.y - (way ? 0 : 12.6 / 16);
            p = new Vec3(x * c - y * n + (way ? 0 : 4.3 / 16), y * c + x * n + (way ? 0 : 12.6 / 16), p.z);
        }
        return hinge(p, 13.3 / 16, 0, (1 - k) * 1.3, way);
    }

    /** What points ahead goes down. */
    private static Vec3 hinge(Vec3 p, double y0, double z0, double a, boolean way) {
        if (way) y0 = z0 = 0;
        double c = Math.cos(a), n = Math.sin(a), y = p.y - y0, z = p.z - z0;
        return new Vec3(p.x, y0 + y * c + z * n, z0 + z * c - y * n);
    }

    /** 0.223: the plates of Genos' arms that open while a blow gets ready, and how far (pixels; the lines on them go along). */
    private static Vec3 opening(String name, boolean right) {
        float[] by = name.startsWith("up_plate_out") || name.startsWith("up_ember_line_out") ? new float[]{0.42f, 0, 0} : name.startsWith("low_plate_out") || name.startsWith("low_ember_side") ? new float[]{0.60f, 0.12f, 0}
                : name.startsWith("low_plate_in") ? new float[]{-0.45f, 0.12f, 0} : name.startsWith("low_elbow_cap") ? new float[]{0.55f, 0.20f, 0} : name.startsWith("low_elbow_rear") ? new float[]{0, 0.20f, 0.70f}
                : name.startsWith("low_elbow_front") ? new float[]{0, 0, -0.45f} : name.startsWith("pauldron_side") || name.startsWith("pauldron_ember_dash") ? new float[]{0.60f, -0.10f, 0}
                : name.startsWith("pauldron_top") ? new float[]{0.10f, 0.60f, 0} : name.startsWith("low_hand_back") ? new float[]{0.32f, 0, 0} : null;
        return by == null ? null : new Vec3((right ? by[0] : -by[0]) / 16, by[1] / 16, by[2] / 16);
    }

    private static Vec3 on(Look look, int build, Vector3f a, Vector3f b, float k) {
        return new Vec3(shape(look, build, new Vector3f(a).lerp(b, k)).mul(1 / 16f));
    }

    // ================================================================== his build
    private static final int HEAD = 0, TRUNK = 1, WAIST = 2, ARM = 3, LEG = 4;

    /**
     * 0.121: slimmer than a common player - smaller head, narrow trunk with a narrower waist, thin arms close to it. Moves a
     * point at rest (pixels); the painted body and the parts in relief go through here alike (and tools/akazapreview.py: change both).
     */
    private static Vector3f shape(Look look, int build, Vector3f p) {
        if (look == GOJO) return shapeGojo(build, p);
        if (look == IGRIS) return shapeIgris(build, p);
        if (look == MUICHIRO) return shapeMuichiro(build, p);
        if (look == GENOS) return shapeGenos(build, p);
        switch (build) {
            case HEAD -> p.set(p.x * 0.82f, 24 + (p.y - 24) * 0.82f, p.z * 0.82f);
            case TRUNK -> {
                float k = Mth.clamp((19 - p.y) / 4, 0, 1);
                p.mul(Mth.lerp(k, 0.86f, 0.7f), 1, Mth.lerp(k, 0.9f, 0.84f));
            }
            case WAIST -> p.mul(0.78f, 1, 0.88f);
            case ARM -> p.set(Math.copySign(5.4f + (Math.abs(p.x) - 6) * 0.82f, p.x), p.y, p.z * 0.84f);
            default -> {
                float k = Mth.clamp((12.3f - p.y) / 4.1f, 0, 1);
                p.mul(Mth.lerp(k, 0.82f, 1), 1, Mth.lerp(k, 0.9f, 1));
            }
        }
        return p;
    }

    /** 0.144: Igris: a narrow helmet, broad plates over a narrow waist (also in tools/akazapreview.py: change both). */
    private static Vector3f shapeIgris(int build, Vector3f p) {
        switch (build) {
            case HEAD -> p.set(p.x * 0.73f, 25 + (p.y - 24) * 0.82f, p.z * 0.80f);
            case TRUNK -> {
                float k = Mth.clamp((20 - p.y) / 6, 0, 1);
                p.mul(Mth.lerp(k, 0.95f, 0.74f), 1, Mth.lerp(k, 0.94f, 0.84f));
            }
            case WAIST -> p.mul(0.80f, 1, 0.88f);
            case ARM -> p.set(Math.copySign(5.5f + (Math.abs(p.x) - 6) * 0.80f, p.x), p.y, p.z * 0.80f);
            default -> p.set(Math.copySign(2 + (Math.abs(p.x) - 2) * 0.84f, p.x), p.y, p.z * 0.86f);
        }
        return p;
    }

    /** 0.169: Muichiro: slim, Gojo's arms (the user's wish), the head on a neck (also in tools/akazapreview.py: change both). */
    private static Vector3f shapeMuichiro(int build, Vector3f p) {
        switch (build) {
            case HEAD -> p.set(p.x * 0.84f, 24.75f + (p.y - 24) * 0.84f, p.z * 0.84f);
            case TRUNK -> {
                float k = Mth.clamp((20 - p.y) / 5, 0, 1);
                p.mul(Mth.lerp(k, 0.90f, 0.78f), 1, Mth.lerp(k, 0.92f, 0.86f));
            }
            case WAIST -> p.mul(0.82f, 1, 0.90f);
            case ARM -> shapeGojo(ARM, p);
            default -> p.set(Math.copySign(1.9f + (Math.abs(p.x) - 2) * 0.86f, p.x), p.y, p.z * 0.88f);
        }
        return p;
    }

    /** 0.222: Genos: his model (made in Blockbench, tools/genosmodel.js) already has its true measures, the narrow belly too; only the head is a little smaller: the user's wish (also in tools/akazapreview.py: change both). */
    private static Vector3f shapeGenos(int build, Vector3f p) {
        if (build == HEAD) p.set(p.x * 0.9f, 24 + (p.y - 24) * 0.9f, p.z * 0.9f);
        return p;
    }

    /** The painted body: under Igris' armour it is thinner than the armour. */
    private static Vector3f under(Look look, int build, Vector3f p) {
        if (look != IGRIS) return p;
        return switch (build) {
            case HEAD -> p.set(p.x * 0.84f, 28 + (p.y - 28) * 0.84f, p.z * 0.84f);
            case TRUNK, WAIST -> p.mul(0.88f, 1, 0.84f);
            default -> {
                float c = Math.copySign(build == ARM ? 6 : 2, p.x);
                yield p.set(c + (p.x - c) * 0.84f, p.y, p.z * 0.84f);
            }
        };
    }

    /** 0.125: Gojo's build: slim shoulders and arms (0.127, the user's wish) over a narrow waist (also in tools/akazapreview.py: change both). */
    private static Vector3f shapeGojo(int build, Vector3f p) {
        switch (build) {
            case HEAD -> p.set(p.x * 0.84f, 24 + (p.y - 24) * 0.84f, p.z * 0.84f);
            case TRUNK -> {
                float k = Mth.clamp((20 - p.y) / 5, 0, 1);
                p.mul(Mth.lerp(k, 0.93f, 0.8f), 1, Mth.lerp(k, 0.95f, 0.88f));
            }
            case WAIST -> p.mul(0.86f, 1, 0.92f);
            case ARM -> p.set(Math.copySign(5.3f + (Math.abs(p.x) - 6) * 0.76f, p.x), p.y, p.z * 0.78f);
            default -> {
                float k = Mth.clamp((12.3f - p.y) / 5, 0, 1);
                p.mul(Mth.lerp(k, 0.86f, 1), 1, Mth.lerp(k, 0.92f, 1));
            }
        }
        return p;
    }

    /** Epic Fight's own renderer of the players, the one our layer hangs on. */
    static PatchedLivingEntityRenderer<?, ?, ?, ?, ?> host;
    /** The parts of the body to draw in our own way this time (they are hidden from Epic Fight, which shows them again by itself at every drawing). */
    private static final Map<SkinnedMesh.SkinnedMeshPart, Integer> BODY = new LinkedHashMap<>();
    private static HumanoidMesh bodyMesh;

    @SubscribeEvent
    public static void onPrepareModel(PrepareModelEvent event) {
        if (event.getRenderer() != host || !(event.getMesh() instanceof HumanoidMesh m)) return;
        BODY.clear();
        LivingEntity e = event.getEntityPatch() == null ? null : event.getEntityPatch().getOriginal();
        if (e == null || e.isSpectator() || e.isInvisible() || look(e) == null) return;
        bodyMesh = m;
        take(m.head, HEAD);
        take(m.torso, TRUNK);
        take(m.rightArm, ARM);
        take(m.leftArm, ARM);
        take(m.rightLeg, LEG);
        take(m.leftLeg, LEG);
        if (look(e) == MUICHIRO) BODY.values().removeIf(b -> b == LEG || b == HEAD); // (his head is a piece of its own, his legs are all trousers, wraps and sandals)
        if (look(e) == GENOS) BODY.clear(); // (0.222: he is all pieces of his own)
        for (SkinnedMesh.SkinnedMeshPart p : new SkinnedMesh.SkinnedMeshPart[]{m.hat, m.jacket, m.rightSleeve, m.leftSleeve, m.rightPants, m.leftPants}) if (p != null) p.setHidden(true); // (empty in their skins)
    }

    private static void take(SkinnedMesh.SkinnedMeshPart part, int build) {
        if (part == null || part.isHidden()) return;
        part.setHidden(true);
        BODY.put(part, build);
    }

    /** Epic Fight's body, each point reshaped before it follows its joints. */
    private static void body(Look look, Armature a, OpenMatrix4f[] poses, VertexConsumer vc, Matrix4f m, Matrix3f nm, Vector4f tint, int overlay, int shine) {
        OpenMatrix4f[] by = new OpenMatrix4f[poses.length];
        for (int i = 0; i < poses.length; i++) {
            Joint j = a.searchJointById(i);
            if (j != null && poses[i] != null) by[i] = OpenMatrix4f.mul(poses[i], j.getToOrigin(), null);
        }
        float[] at = bodyMesh.positions(), uv = bodyMesh.uvs(), ns = bodyMesh.normals(), weights = bodyMesh.weights();
        int[] count = bodyMesh.affectingJointCounts();
        int[][] joints = bodyMesh.affectingJointIndices(), which = bodyMesh.affectingWeightIndices();
        for (Map.Entry<SkinnedMesh.SkinnedMeshPart, Integer> part : BODY.entrySet()) {
            List<VertexBuilder> corners = part.getKey().getVertices();
            for (int c = 0; c < corners.size() / 3 * 4; c++) { // (triangles, for a drawing that wants four corners: the third twice)
                VertexBuilder v = corners.get(c / 4 * 3 + Math.min(c % 4, 2));
                int q = v.position * 3, w = v.normal * 3;
                Vec3 p = new Vec3(shape(look, part.getValue(), under(look, part.getValue(), new Vector3f(at[q], at[q + 1], at[q + 2]).mul(16))).mul(1 / 16f)), n = new Vec3(ns[w], ns[w + 1], ns[w + 2]);
                Vec3 sum = Vec3.ZERO, turned = Vec3.ZERO;
                for (int i = 0; i < count[v.position]; i++) {
                    OpenMatrix4f t = by[joints[v.position][i]];
                    if (t == null) continue;
                    float k = weights[which[v.position][i]];
                    sum = sum.add(OpenMatrix4f.transform(t, p).scale(k));
                    turned = turned.add(OpenMatrix4f.transform(t, n).subtract(OpenMatrix4f.transform(t, Vec3.ZERO)).scale(k));
                }
                turned = turned.normalize();
                vc.vertex(m, (float) sum.x, (float) sum.y, (float) sum.z).color(tint.x, tint.y, tint.z, tint.w).uv(uv[v.uv * 2], uv[v.uv * 2 + 1]).overlayCoords(overlay).uv2(shine)
                        .normal(nm, (float) turned.x, (float) turned.y, (float) turned.z).endVertex();
            }
        }
        BODY.clear();
    }

    /** How much of the trunk's bending comes from the chest at this height (as in Epic Fight's own body). */
    static double chest(double y) {
        double p = y * 16;
        if (p <= 12) return 0;
        if (p <= 14) return 0.25 * (p - 12) / 2;
        if (p <= 16) return 0.25;
        if (p <= 20) return 0.25 + 0.49 * (p - 16) / 4;
        if (p <= 22) return 0.74 + 0.03 * (p - 20) / 2;
        return Math.min(1, 0.77 + 0.23 * (p - 22) / 2);
    }

    /** The balloon of the trousers: it sits on the knee and turns halfway between the thigh and the shin. */
    private record Bend(Quaternionf turn, Vector3f from, Vector3f to, float size) {
        static Bend of(OpenMatrix4f thigh, OpenMatrix4f shin, float x, float y) {
            if (thigh == null || shin == null) return null;
            Vec3 knee = new Vec3(x / 16, y / 16, 0);
            float size = (float) axis(thigh, 1, 0, 0).length();
            if (size < 0.01 || axis(shin, 1, 0, 0).length() < 0.01) return null; // (a leg that has been cut off)
            return new Bend(turn(thigh).slerp(turn(shin), 0.5f), knee.toVector3f(), OpenMatrix4f.transform(thigh, knee).toVector3f(), size);
        }

        private static Vec3 axis(OpenMatrix4f m, double x, double y, double z) {
            return OpenMatrix4f.transform(m, new Vec3(x, y, z)).subtract(OpenMatrix4f.transform(m, Vec3.ZERO));
        }

        private static Quaternionf turn(OpenMatrix4f m) {
            return new Quaternionf().setFromUnnormalized(new Matrix3f(axis(m, 1, 0, 0).toVector3f(), axis(m, 0, 1, 0).toVector3f(), axis(m, 0, 0, 1).toVector3f()));
        }

        Vector3f at(Vec3 p) {
            return turn.transform(p.toVector3f().sub(from).mul(size)).add(to);
        }
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    static final class Layer extends PatchedLayer {
        @Override
        protected void renderLayer(LivingEntityPatch patch, LivingEntity e, RenderLayer vanilla, PoseStack poseStack, MultiBufferSource buffer,
                                   int light, OpenMatrix4f[] poses, float bob, float yRot, float xRot, float partial) {
            if (poses == null || look(e) == null || e.isInvisible()) return;
            try {
                draw(look(e), patch, e, poses, poseStack.last(), buffer, light, partial);
            } catch (Throwable t) {
                // never break the player's rendering
            }
        }
    }

    /** A corner of a lock in the wind from his left: carried to his right, fluttering, each lock in its own time. */
    private static Vec3 blown(Side s, int i, float wind, float time) {
        Vec3 p = s.at[i];
        double w = wind * s.sway[i], a = time * 0.42 + s.seed - s.sway[i] * 1.3, b = time * 0.73 + s.seed * 2.1 - s.sway[i] * 1.8;
        // (on his left they are pressed to the head: up and back along it instead)
        double free = p.x < -0.10 ? 0.45 : 1;
        return p.add(w * free * (0.085 + 0.035 * Math.sin(a) + 0.018 * Math.sin(b)), w * (0.022 * Math.sin(b + 1) + (free < 1 ? 0.03 : 0)), w * 0.030 * Math.sin(a + 2));
    }

    /** 0.223: which parts of the model Genos sees of himself (GenosHand). */
    public static boolean ofArm(int joint, boolean right) {
        return right ? joint == 2 || joint == 3 || joint == SHOULDER_R : joint == 4 || joint == 5 || joint == SHOULDER_L;
    }

    /** 0.224: an arm of Genos as it is drawn in this frame, for its after-image (fx/GenosRushFx): four corners a side, each x, y, z from 'from', u, v. to = fx/GenosFx.posed's. */
    public static float[] arm(boolean right, java.util.function.BiFunction<Integer, Vec3, Vec3> to, Vec3 from) {
        List<Side> of = new ArrayList<>();
        for (Side s : sides(GENOS)) if (!s.painted && s.hand < OPEN && (right ? s.joint == 2 || s.joint == 3 : s.joint == 4 || s.joint == 5)) of.add(s);
        float[] out = new float[of.size() * 20];
        int n = 0;
        for (Side s : of) for (int i = 0; i < 4; i++) {
            Vec3 p = to.apply(s.joint, s.at[i]);
            if (p == null) return new float[0];
            out[n++] = (float) (p.x - from.x);
            out[n++] = (float) (p.y - from.y);
            out[n++] = (float) (p.z - from.z);
            out[n++] = s.u[i];
            out[n++] = s.v[i];
        }
        return out;
    }

    public static ResourceLocation genosParts() {
        return GENOS.parts;
    }

    static boolean ofRightLeg(int joint) {
        return joint == 6 || joint == 7 || joint == KNEE_R;
    }

    /** One limb of Genos as it is at rest, straight, where ps has put it. */
    /** His whole right arm, the cap of the shoulder too. */
    public static boolean right(int joint) {
        return joint == 2 || joint == 3 || joint == SHOULDER_R;
    }

    public static void limb(PoseStack.Pose ps, MultiBufferSource buffer, java.util.function.IntPredicate joints, float heat, float open, int light, float seen) {
        limb(ps, buffer, joints, heat, open, light, seen, 0);
    }

    /** palm = how far its hand is open. */
    static void limb(PoseStack.Pose ps, MultiBufferSource buffer, java.util.function.IntPredicate joints, float heat, float open, int light, float seen, float palm) {
        limb(ps, buffer, joints, heat, open, light, seen, palm, null);
    }

    /** guns = the cannon of the left arm (fx/GenosCannonFx.guns), or null. */
    static void limb(PoseStack.Pose ps, MultiBufferSource buffer, java.util.function.IntPredicate joints, float heat, float open, int light, float seen, float palm, float[] guns) {
        for (int pass = 0; pass < (heat > 0 ? 2 : 1); pass++) {
            VertexConsumer vc = buffer.getBuffer(pass == 1 ? RenderType.entityTranslucent(EMBERS) : seen < 1 ? RenderType.entityTranslucent(GENOS.parts) : RenderType.entityCutoutNoCull(GENOS.parts));
            for (Side s : sides(GENOS)) {
                boolean vent = pass == 1 && s.vent != null && open > 0.02f;
                float out = s.hand >= RIG ? 0 : s.hand >= GUN ? guns == null ? 0 : guns[s.hand - GUN] : palm;
                if (s.painted || s.hand >= RIG || !joints.test(s.joint) || pass == 1 && !s.ember && !vent || s.hand == FIN || hidden(s, out) || swapped(s, guns)) continue;
                float warm = s.hand >= GUN ? guns[7] : heat;
                Vec3 facing = unfold(s, s.normal, out, true);
                Vector3f n = pass == 1 ? new Vector3f(0, 1, 0) : ps.normal().transform(new Vector3f((float) facing.x, (float) facing.y, (float) facing.z)); // (the fire is not shaded)
                for (int i = 0; i < 4; i++) {
                    Vec3 p = vent ? s.vent[i] : s.open != null ? s.at[i].add(s.open.scale(open)) : unfold(s, s.at[i], out, false);
                    vc.vertex(ps.pose(), (float) p.x, (float) p.y, (float) p.z).color(1f, 1f, 1f, pass == 1 ? warm * seen : seen).uv(vent ? hot[0] : s.u[i], vent ? hot[1] : s.v[i]).overlayCoords(OverlayTexture.NO_OVERLAY)
                            .uv2(pass == 1 ? LightTexture.FULL_BRIGHT : light).normal(n.x, n.y, n.z).endVertex();
                }
            }
        }
    }

    /** The closed left hand while the cannon is in its stead. */
    private static boolean swapped(Side s, float[] guns) {
        return guns != null && s.hand == CLOSED && s.joint == 5 && guns[0] > 0.3f;
    }

    private static void draw(Look look, LivingEntityPatch<?> patch, LivingEntity e, OpenMatrix4f[] poses, PoseStack.Pose ps, MultiBufferSource buffer, int light, float partial) {
        Armature a = patch.getArmature();
        OpenMatrix4f[] d = new OpenMatrix4f[JOINTS.length];
        for (int i = 0; i < JOINTS.length; i++) {
            Joint j = a.searchJointByName(JOINTS[i]);
            if (j != null && j.getId() >= 0 && j.getId() < poses.length && poses[j.getId()] != null) d[i] = OpenMatrix4f.mul(poses[j.getId()], j.getToOrigin(), null);
        }
        Bend[] knees = {Bend.of(d[6], d[7], 2, 6), Bend.of(d[8], d[9], -2, 6), look == IGRIS || look == GENOS ? Bend.of(d[CHEST], d[2], 5, 22) : null, look == IGRIS || look == GENOS ? Bend.of(d[CHEST], d[4], -5, 22) : null};
        // tint, light and the red of a blow: the same as the body's
        Vector4f tint = new Vector4f(1, 1, 1, 1);
        Vec2i lit = new Vec2i((light & 240) >> 4, (light & 15728640) >> 20), over = new Vec2i(0, OverlayTexture.v(e.hurtTime > 0 || e.deathTime > 0));
        patch.getEntityDecorations().modifyColor(tint, partial);
        patch.getEntityDecorations().modifyLight(lit, partial);
        patch.getEntityDecorations().modifyOverlay(over, partial);
        // 0.163: the black behind him does not take the light off him
        if (look == GOJO) lit.x = Math.max(lit.x, Math.round(15 * dev.bgblades.client.fx.GojoShotFx.lit(e)));
        if (look == GENOS) lit.x = Math.max(lit.x, Math.round(15 * dev.bgblades.client.fx.GenosCannonFx.lit(e, partial))); // (0.240)
        if (look == GENOS) lit.x = Math.max(lit.x, Math.round(15 * dev.bgblades.client.fx.GenosFurnaceFx.lit(e, partial))); // (0.242)
        int shine = LightTexture.pack(lit.x, lit.y), overlay = OverlayTexture.pack(over.x, over.y);
        Matrix4f m = ps.pose();
        Matrix3f nm = ps.normal();
        // 0.131: the film of Gojo's ultimate: a black shape before the light, other eyes, the wind in his hair
        float wind = look == GOJO ? GojoHonoredFx.wind(e, partial) : 0, time = (e.level().getGameTime() % 100000L) + partial;
        ResourceLocation eyes = look == GOJO ? GojoHonoredFx.eyes(e, partial) : null;
        if (look == GOJO && GojoHonoredFx.black(e)) tint.set(0, 0, 0, 1);
        if (look == GOJO && dev.bgblades.client.fx.GojoVoidFx.pale(e)) tint.set(dev.bgblades.client.fx.GojoVoidFx.LIGHT[0], dev.bgblades.client.fx.GojoVoidFx.LIGHT[1], dev.bgblades.client.fx.GojoVoidFx.LIGHT[2], 1); // (0.146: in the light of the void)
        // 0.136: his face fills the picture: only the head and the right hand, in full light (the eyes his own: the user's wish)
        boolean face = look == GOJO && GojoRedFx.close(e);
        if (face) {
            shine = LightTexture.FULL_BRIGHT;
            BODY.keySet().removeIf(part -> part != bodyMesh.head && part != bodyMesh.rightArm);
        }
        boolean trace = !face && GuardFx.traces(e); // (the contour of the parry follows all that is drawn here)
        // one picture at a time: asking for a second kind of drawing closes the first
        // (0.203: the third: the fire on the black parts of Genos' arms, over them)
        float heat = look == GENOS ? Math.max(KINDLED.getOrDefault(e.getId(), 0f), dev.bgblades.client.fx.GenosFx.heat(e, partial)) : 0;
        float[] open = look == GENOS ? dev.bgblades.client.fx.GenosFx.open(e, partial) : null;
        // 0.227: his right arm is on its way without him; the thrusters on his back burn
        boolean apart = look == GENOS && dev.bgblades.client.fx.GenosGrabFx.apart(e, partial);
        float back = look == GENOS ? dev.bgblades.client.fx.GenosGrabFx.back(e, partial) : 0;
        if (look == GENOS) {
            OpenMatrix4f model = patch.getModelMatrix(partial);
            Vec3 base = new Vec3(net.minecraft.util.Mth.lerp(partial, e.xo, e.getX()), net.minecraft.util.Mth.lerp(partial, e.yo, e.getY()), net.minecraft.util.Mth.lerp(partial, e.zo, e.getZ()));
            dev.bgblades.client.fx.GenosFx.posed(e, partial, (j, p) -> d[j] == null ? null : BladeRenderer.toWorld(model, base, OpenMatrix4f.transform(d[j], p)));
        }
        float[] guns = look == GENOS ? dev.bgblades.client.fx.GenosCannonFx.guns(e, partial) : null; // (0.240)
        float[] rig = look == GENOS ? dev.bgblades.client.fx.GenosFurnaceFx.rig(e, partial) : null; // (0.242)
        if (rig != null) heat = Math.max(heat, 0.01f);
        float fins = look == GENOS ? dev.bgblades.client.fx.GenosUltFx.fins(e, partial) : 0;
        float both = look == GENOS ? Math.max(dev.bgblades.client.fx.GenosUltFx.palms(e, partial), dev.bgblades.client.fx.GenosBlazeFx.open(e, partial)) : 0, single = look == GENOS ? Math.max(both, dev.bgblades.client.fx.GenosShotFx.open(e, partial)) : 0; // (0.228; 0.229)
        for (int pass = 0; pass < (heat > 0 ? 3 : 2); pass++) {
            VertexConsumer vc = buffer.getBuffer(pass == 2 ? RenderType.entityTranslucent(EMBERS) : RenderType.entityCutoutNoCull(pass == 0 ? eyes != null ? eyes : look.skin : look.parts));
            if (trace && pass < 2) vc = GuardFx.trace(vc);
            if (pass == 0 && !BODY.isEmpty()) body(look, a, poses, vc, m, nm, tint, overlay, shine);
            for (Side s : sides(look)) {
                float seen = pass == 2 ? tint.w * heat : tint.w, palm = s.hand >= RIG ? rig == null ? 0 : rig[s.hand - RIG] : s.hand >= GUN ? guns == null ? 0 : guns[s.hand - GUN] : s.hand == FIN ? fins : s.joint == 5 ? both : single;
                float wide = open == null || s.open == null ? 0 : open[s.joint == 2 || s.joint == 3 || s.joint == SHOULDER_R ? 0 : 1];
                boolean vent = pass == 2 && s.vent != null && wide > 0.02f;
                boolean rear = pass == 2 && s.rear && back > 0.02f;
                if (pass == 2 && !s.ember && !vent && !rear || apart && right(s.joint) || hidden(s, palm) || swapped(s, guns)) continue;
                if (rear) seen = tint.w * back;
                if (pass == 2 && s.hand >= GUN) seen = tint.w * (s.hand >= RIG ? rig[rig.length / 2 + s.hand - RIG] : guns[7]);
                if (s.painted != (pass == 0) || face && s.joint != 0 && s.joint != 2 && s.joint != 3) continue;
                if (s.joint >= KNEE_R) {
                    Bend b = knees[s.joint - KNEE_R];
                    if (b == null) continue;
                    Vector3f n = pass == 2 ? new Vector3f(0, 1, 0) : b.turn.transform(new Vector3f((float) s.normal.x, (float) s.normal.y, (float) s.normal.z));
                    for (int i = 0; i < 4; i++) {
                        Vector3f p = b.at(vent ? s.vent[i] : wide > 0 ? s.at[i].add(s.open.scale(wide)) : s.hand == FIN ? unfold(s, s.at[i], palm, false) : s.at[i]);
                        vc.vertex(m, p.x, p.y, p.z).color(tint.x, tint.y, tint.z, seen).uv(vent ? hot[0] : s.u[i], vent ? hot[1] : s.v[i]).overlayCoords(overlay).uv2(pass == 2 ? LightTexture.FULL_BRIGHT : shine)
                                .normal(nm, n.x, n.y, n.z).endVertex();
                    }
                    continue;
                }
                OpenMatrix4f by = s.joint < 0 ? d[CHEST] : d[s.joint];
                if (by == null || s.joint < 0 && d[TORSO] == null) continue;
                Vec3 zero = OpenMatrix4f.transform(by, Vec3.ZERO), n = OpenMatrix4f.transform(by, unfold(s, s.normal, palm, true)).subtract(zero);
                if (n.lengthSqr() < 1e-4) continue; // (a limb that has been cut off)
                n = s.glow || pass == 2 ? new Vec3(0, 1, 0) : n.normalize();
                int bright = s.glow || pass == 2 ? LightTexture.FULL_BRIGHT : shine;
                for (int i = 0; i < 4; i++) {
                    Vec3 p = OpenMatrix4f.transform(by, wind > 0 && s.sway != null ? blown(s, i, wind, time) : vent ? s.vent[i] : wide > 0 ? s.at[i].add(s.open.scale(wide)) : unfold(s, s.at[i], palm, false));
                    if (s.round != null) n = OpenMatrix4f.transform(by, s.facing(i)).subtract(zero).normalize();
                    if (s.joint < 0 && s.hand < RIG) p = OpenMatrix4f.transform(d[TORSO], s.at[i]).lerp(p, chest(s.at[i].y));
                    vc.vertex(m, (float) p.x, (float) p.y, (float) p.z).color(tint.x, tint.y, tint.z, seen).uv(vent || rear ? hot[0] : s.u[i], vent || rear ? hot[1] : s.v[i]).overlayCoords(overlay).uv2(bright)
                            .normal(nm, (float) n.x, (float) n.y, (float) n.z).endVertex();
                }
            }
        }
        if (dev.bgblades.client.fx.LegsOnly.of(e)) return; // (0.190: neither cloth nor blade)
        if (look == MUICHIRO) {
            Matrix4f hip = MuichiroKatana.hip(d[1]), sword = MuichiroKatana.place(e, patch, d[1], d[3], d[TOOL], hip, partial); // (0.173: in his hand while he strikes)
            if (hip != null) {
                VertexConsumer vc = buffer.getBuffer(katanaLook());
                if (trace) vc = GuardFx.trace(vc);
                MuichiroKatana.draw(MuichiroKatana.SCABBARD, hip, ps, vc, tint, overlay, shine);
                MuichiroKatana.draw(MuichiroKatana.SWORD, sword, ps, vc, tint, overlay, shine);
            }
            MuichiroCloth.draw(e, patch, d, ps, c -> trace ? GuardFx.trace(c) : c, buffer, tint, overlay, shine, partial);
        }
        if (look != IGRIS) return;
        Matrix4f sword = IgrisSword.place(e, patch, d[1], d[3], d[TOOL]);
        if (sword != null) {
            VertexConsumer vc = buffer.getBuffer(swordLook());
            IgrisSword.draw(sword, ps, trace ? GuardFx.trace(vc) : vc, tint, overlay, shine);
            IgrisSword.heat(sword, ps, buffer, dev.bgblades.client.fx.IgrisFx.heat(e, partial), dev.bgblades.client.fx.IgrisFx.point(e, partial));
        }
        IgrisCloth.draw(e, patch, d, sword, ps, c -> trace ? GuardFx.trace(c) : c, buffer, tint, overlay, shine, partial);
    }
}
