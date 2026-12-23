package dev.bgblades.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.minecraft.MinecraftProfileTexture;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.bgblades.BGBlades;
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
 * 0.114: Seiran's looks. Whoever plays him wears a painted body - a common player skin, put in the place of his own for as
 * long as he plays Seiran, so that everything that draws him shows it: the body, the bare hands, a limb cut off - and over it
 * the parts in relief (hair, jacket, trousers, cord, beads), boxes that follow the joints of Epic Fight's body.
 * Both come from tools/seiranskin.py; the boxes are read from the Blockbench file itself (skins/seiran.bbmodel).
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, value = Dist.CLIENT)
public final class SeiranSkin {
    private static final ResourceLocation SKIN = tex("seiran_skin"), PARTS = tex("seiran_parts");
    private static final ResourceLocation MODEL = new ResourceLocation(BGBlades.MOD_ID, "skins/seiran.bbmodel");

    private SeiranSkin() {}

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
                if (info != null) dress(info, ClientCharacters.of(p) == CharacterType.SEIRAN);
            }
        } catch (Throwable t) {
            failed = true;
            BGBlades.LOGGER.error("Seiran's skin cannot be put on", t);
        }
    }

    @SuppressWarnings("unchecked")
    private static void dress(PlayerInfo info, boolean seiran) throws IllegalAccessException {
        Own own = OWN.get(info);
        if (!seiran && own == null) return;
        if (pictures == null) {
            for (Field f : PlayerInfo.class.getDeclaredFields()) {
                if (f.getType() == Map.class) pictures = f;
                if (f.getType() == String.class) arms = f;
            }
            pictures.setAccessible(true);
            arms.setAccessible(true);
        }
        Map<MinecraftProfileTexture.Type, ResourceLocation> m = (Map<MinecraftProfileTexture.Type, ResourceLocation>) pictures.get(info);
        if (seiran) {
            info.getSkinLocation(); // (asks for his own, if nobody has yet: it comes later and is kept for afterwards)
            boolean first = own == null, came = !SKIN.equals(m.get(MinecraftProfileTexture.Type.SKIN)), cape = m.containsKey(MinecraftProfileTexture.Type.CAPE);
            if (!first && !came && !cape) return;
            OWN.put(info, new Own(first || came ? m.get(MinecraftProfileTexture.Type.SKIN) : own.skin,
                    cape ? m.get(MinecraftProfileTexture.Type.CAPE) : first ? null : own.cape, first || came ? (String) arms.get(info) : own.arms));
            m.put(MinecraftProfileTexture.Type.SKIN, SKIN);
            m.remove(MinecraftProfileTexture.Type.CAPE);
            arms.set(info, "default");
        } else {
            OWN.remove(info);
            if (SKIN.equals(m.get(MinecraftProfileTexture.Type.SKIN))) {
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
    /** One side of a box at rest (model space, 1 = 16 px): four corners, the way it faces, its picture; joint = what it follows (-1 = the trunk: chest and waist share it by height; KNEE_R/L = halfway between thigh and shin). */
    private record Side(int joint, boolean painted, Vec3[] at, Vec3 normal, float[] u, float[] v) {}

    private static final String[] JOINTS = {"Head", "Root", "Arm_R", "Hand_R", "Arm_L", "Hand_L", "Thigh_R", "Leg_R", "Thigh_L", "Leg_L", "Torso", "Chest"};
    private static final int TORSO = 10, CHEST = 11, KNEE_R = 12, KNEE_L = 13;
    private static List<Side> sides;
    /** The jacket is cut in slices this high (pixels), to bend with the trunk. */
    private static final float SLICE = 2;

    /** Which corners make each side: x, y, z of the lower (0) or upper (1) bound, from the top left as seen from outside. */
    private static final Map<String, String[]> CORNERS = Map.of("north", new String[]{"110", "010", "000", "100"}, "south", new String[]{"011", "111", "101", "001"},
            "east", new String[]{"111", "110", "100", "101"}, "west", new String[]{"010", "011", "001", "000"},
            "up", new String[]{"010", "110", "111", "011"}, "down", new String[]{"001", "101", "100", "000"});
    private static final Map<String, Vector3f> FACING = Map.of("north", new Vector3f(0, 0, -1), "south", new Vector3f(0, 0, 1), "east", new Vector3f(1, 0, 0),
            "west", new Vector3f(-1, 0, 0), "up", new Vector3f(0, 1, 0), "down", new Vector3f(0, -1, 0));

    private static List<Side> sides() {
        if (sides != null) return sides;
        List<Side> out = new ArrayList<>();
        try (Reader r = Minecraft.getInstance().getResourceManager().openAsReader(MODEL)) {
            JsonObject model = JsonParser.parseReader(r).getAsJsonObject();
            float res = model.getAsJsonObject("resolution").get("width").getAsFloat();
            Map<String, String> group = new HashMap<>();
            for (JsonElement g : model.getAsJsonArray("outliner")) {
                if (g.isJsonObject()) gather(g.getAsJsonObject(), g.getAsJsonObject().get("name").getAsString(), group);
            }
            for (JsonElement el : model.getAsJsonArray("elements")) {
                JsonObject e = el.getAsJsonObject();
                String g = group.getOrDefault(e.get("uuid").getAsString(), "base");
                if (!g.equals("base")) box(out, e, g, res);
            }
        } catch (Throwable t) {
            BGBlades.LOGGER.error("Seiran's model cannot be read", t);
        }
        BGBlades.LOGGER.info("Seiran's skin: {} sides in relief", out.size());
        return sides = out;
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

    private static void box(List<Side> out, JsonObject e, String group, float res) {
        Vector3f from = vec(e, "from"), to = vec(e, "to"), pivot = vec(e, "origin"), turn = vec(e, "rotation").mul((float) Math.PI / 180);
        Quaternionf q = new Quaternionf().rotationZYX(turn.z, turn.y, turn.x);
        Vector3f mid = new Vector3f(from).add(to).mul(0.5f);
        boolean right = group.endsWith("_R");
        int joint = switch (group) {
            case "head" -> 0;
            case "root" -> 1;
            case "arm_R", "arm_L" -> (right ? 2 : 4) + (mid.y < 18 ? 1 : 0);
            case "leg_R", "leg_L" -> (right ? 6 : 8) + (mid.y < 6 ? 1 : 0);
            default -> -1;
        };
        int build = joint < 0 ? TRUNK : joint == 0 ? HEAD : joint == 1 ? WAIST : joint < 6 ? ARM : LEG;
        String name = e.get("name").getAsString();
        if (group.startsWith("leg") && name.startsWith("knee")) joint = right ? KNEE_R : KNEE_L;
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
            for (int i = 0; i < 4; i++) {
                String c = CORNERS.get(f.getKey())[i];
                at[i] = new Vector3f(c.charAt(0) == '1' ? to.x : from.x, c.charAt(1) == '1' ? to.y : from.y, c.charAt(2) == '1' ? to.z : from.z);
                q.transform(at[i].sub(pivot)).add(pivot);
            }
            boolean upright = !f.getKey().equals("up") && !f.getKey().equals("down");
            int cuts = joint < 0 && upright ? Math.max(1, Math.round((to.y - from.y) / SLICE)) : 1;
            for (int k = 0; k < cuts; k++) {
                float a = k / (float) cuts, b = (k + 1) / (float) cuts;
                out.add(new Side(joint, face.get("texture").getAsInt() == 0,
                        new Vec3[]{on(build, at[0], at[3], a), on(build, at[1], at[2], a), on(build, at[1], at[2], b), on(build, at[0], at[3], b)}, new Vec3(n),
                        new float[]{u0, u1, u1, u0}, new float[]{v0 + (v1 - v0) * a, v0 + (v1 - v0) * a, v0 + (v1 - v0) * b, v0 + (v1 - v0) * b}));
            }
        }
    }

    private static Vec3 on(int build, Vector3f a, Vector3f b, float k) {
        return new Vec3(shape(build, new Vector3f(a).lerp(b, k)).mul(1 / 16f));
    }

    // ================================================================== his build
    private static final int HEAD = 0, TRUNK = 1, WAIST = 2, ARM = 3, LEG = 4;

    /**
     * 0.121: slimmer than a common player - smaller head, narrow trunk with a narrower waist, thin arms close to it. Moves a
     * point at rest (pixels); the painted body and the parts in relief go through here alike (and tools/seiranpreview.py: change both).
     */
    private static Vector3f shape(int build, Vector3f p) {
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
        if (e == null || e.isSpectator() || e.isInvisible() || ClientCharacters.of(e) != CharacterType.SEIRAN) return;
        bodyMesh = m;
        take(m.head, HEAD);
        take(m.torso, TRUNK);
        take(m.rightArm, ARM);
        take(m.leftArm, ARM);
        take(m.rightLeg, LEG);
        take(m.leftLeg, LEG);
        for (SkinnedMesh.SkinnedMeshPart p : new SkinnedMesh.SkinnedMeshPart[]{m.hat, m.jacket, m.rightSleeve, m.leftSleeve, m.rightPants, m.leftPants}) if (p != null) p.setHidden(true); // (empty in his skin)
    }

    private static void take(SkinnedMesh.SkinnedMeshPart part, int build) {
        if (part == null || part.isHidden()) return;
        part.setHidden(true);
        BODY.put(part, build);
    }

    /** Epic Fight's body, each point reshaped before it follows its joints. */
    private static void body(Armature a, OpenMatrix4f[] poses, VertexConsumer vc, Matrix4f m, Matrix3f nm, Vector4f tint, int overlay, int shine) {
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
                Vec3 p = new Vec3(shape(part.getValue(), new Vector3f(at[q], at[q + 1], at[q + 2]).mul(16)).mul(1 / 16f)), n = new Vec3(ns[w], ns[w + 1], ns[w + 2]);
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
    private static double chest(double y) {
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
        static Bend of(OpenMatrix4f thigh, OpenMatrix4f shin, float x) {
            if (thigh == null || shin == null) return null;
            Vec3 knee = new Vec3(x / 16, 6 / 16.0, 0);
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
            if (poses == null || ClientCharacters.of(e) != CharacterType.SEIRAN || e.isInvisible()) return;
            try {
                draw(patch, e, poses, poseStack.last(), buffer, light, partial);
            } catch (Throwable t) {
                // never break the player's rendering
            }
        }
    }

    private static void draw(LivingEntityPatch<?> patch, LivingEntity e, OpenMatrix4f[] poses, PoseStack.Pose ps, MultiBufferSource buffer, int light, float partial) {
        Armature a = patch.getArmature();
        OpenMatrix4f[] d = new OpenMatrix4f[JOINTS.length + 2];
        for (int i = 0; i < JOINTS.length; i++) {
            Joint j = a.searchJointByName(JOINTS[i]);
            if (j != null && j.getId() >= 0 && j.getId() < poses.length && poses[j.getId()] != null) d[i] = OpenMatrix4f.mul(poses[j.getId()], j.getToOrigin(), null);
        }
        Bend[] knees = {Bend.of(d[6], d[7], 2), Bend.of(d[8], d[9], -2)};
        // tint, light and the red of a blow: the same as the body's
        Vector4f tint = new Vector4f(1, 1, 1, 1);
        Vec2i lit = new Vec2i((light & 240) >> 4, (light & 15728640) >> 20), over = new Vec2i(0, OverlayTexture.v(e.hurtTime > 0 || e.deathTime > 0));
        patch.getEntityDecorations().modifyColor(tint, partial);
        patch.getEntityDecorations().modifyLight(lit, partial);
        patch.getEntityDecorations().modifyOverlay(over, partial);
        int shine = LightTexture.pack(lit.x, lit.y), overlay = OverlayTexture.pack(over.x, over.y);
        Matrix4f m = ps.pose();
        Matrix3f nm = ps.normal();
        // one picture at a time: asking for a second kind of drawing closes the first
        for (int pass = 0; pass < 2; pass++) {
            VertexConsumer vc = buffer.getBuffer(RenderType.entityCutoutNoCull(pass == 0 ? SKIN : PARTS));
            if (pass == 0 && !BODY.isEmpty()) body(a, poses, vc, m, nm, tint, overlay, shine);
            for (Side s : sides()) {
                if (s.painted != (pass == 0)) continue;
                if (s.joint >= KNEE_R) {
                    Bend b = knees[s.joint - KNEE_R];
                    if (b == null) continue;
                    Vector3f n = b.turn.transform(new Vector3f((float) s.normal.x, (float) s.normal.y, (float) s.normal.z));
                    for (int i = 0; i < 4; i++) {
                        Vector3f p = b.at(s.at[i]);
                        vc.vertex(m, p.x, p.y, p.z).color(tint.x, tint.y, tint.z, tint.w).uv(s.u[i], s.v[i]).overlayCoords(overlay).uv2(shine)
                                .normal(nm, n.x, n.y, n.z).endVertex();
                    }
                    continue;
                }
                OpenMatrix4f by = s.joint < 0 ? d[CHEST] : d[s.joint];
                if (by == null || s.joint < 0 && d[TORSO] == null) continue;
                Vec3 n = OpenMatrix4f.transform(by, s.normal).subtract(OpenMatrix4f.transform(by, Vec3.ZERO));
                if (n.lengthSqr() < 1e-4) continue; // (a limb that has been cut off)
                n = n.normalize();
                for (int i = 0; i < 4; i++) {
                    Vec3 p = OpenMatrix4f.transform(by, s.at[i]);
                    if (s.joint < 0) p = OpenMatrix4f.transform(d[TORSO], s.at[i]).lerp(p, chest(s.at[i].y));
                    vc.vertex(m, (float) p.x, (float) p.y, (float) p.z).color(tint.x, tint.y, tint.z, tint.w).uv(s.u[i], s.v[i]).overlayCoords(overlay).uv2(shine)
                            .normal(nm, (float) n.x, (float) n.y, (float) n.z).endVertex();
                }
            }
        }
    }
}
