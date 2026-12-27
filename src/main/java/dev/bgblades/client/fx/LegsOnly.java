package dev.bgblades.client.fx;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.bgblades.BGBlades;
import dev.bgblades.combat.GojoPurpleSystem;
import dev.bgblades.registry.ModParticles;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import yesman.epicfight.api.model.Armature;
import yesman.epicfight.world.capabilities.EpicFightCapabilities;
import yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch;

import java.util.Iterator;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * 0.190: whoever Gojo's purple sphere would have killed (GojoPurpleSystem): only their legs are drawn. A body with Epic Fight's joints: all the
 * others are squeezed away (ClientLimbs), the raw ends of the thighs are in LimbLayer, the fall is a clip. Any other creature is drawn by the
 * game itself, but only what of it is low enough, and tipped over backwards here. The blood as they hit the ground.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, value = Dist.CLIENT)
public final class LegsOnly {
    /** The joints of all that is gone. */
    public static final String[] UPPER = {"Torso", "Chest", "Head", "Shoulder_R", "Arm_R", "Elbow_R", "Hand_R", "Tool_R", "Shoulder_L", "Arm_L", "Elbow_L", "Hand_L", "Tool_L"};

    /** falls = ticks since they began to fall, -1 = they stand. */
    private static final class Rest {
        int falls = -1;
    }

    private static final Map<LivingEntity, Rest> ALL = new WeakHashMap<>();

    private LegsOnly() {}

    public static boolean of(LivingEntity e) {
        return !ALL.isEmpty() && ALL.containsKey(e);
    }

    static void phase(ClientLevel level, int id, int what) {
        if (!(level.getEntity(id) instanceof LivingEntity v)) return;
        if (what == 2) ALL.remove(v);
        else if (what == 1) ALL.computeIfAbsent(v, k -> new Rest()).falls = 0;
        else ALL.put(v, new Rest());
    }

    /** No red of a blow on them. */
    static void unred(ClientLevel level) {
        for (LivingEntity v : ALL.keySet()) if (v.level() == level) v.hurtTime = 0;
    }

    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || mc.isPaused() || ALL.isEmpty()) return;
        for (Iterator<Map.Entry<LivingEntity, Rest>> it = ALL.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<LivingEntity, Rest> x = it.next();
            LivingEntity v = x.getKey();
            if (mc.level == null || v.isRemoved() || v.level() != mc.level) {
                it.remove();
                continue;
            }
            Rest r = x.getValue();
            if (r.falls < 0) continue;
            int t = ++r.falls;
            double high = v.getBbHeight() * 0.42, over = Math.toRadians(tipped(v, t));
            Vec3 back = Vec3.directionFromRotation(0, v.yBodyRot).scale(-1), open = v.position().add(back.scale(Math.sin(over) * high)).add(0, Math.max(0.12, Math.cos(over) * high), 0);
            // a little of it on the way down
            if (t < GojoPurpleSystem.DOWN && t % 3 == 0) BladeFx.bleed(mc.level, open, 2);
            if (t == GojoPurpleSystem.DOWN) splash(mc.level, open, back);
            if (t > GojoPurpleSystem.DOWN && t < GojoPurpleSystem.DOWN + 8) BladeFx.spray(mc.level, open, back.add(0, 0.25, 0), 4, 0.22f);
        }
    }

    /** The big one. */
    private static void splash(ClientLevel level, Vec3 p, Vec3 back) {
        Vec3 up = p.add(0, 0.1, 0), side = new Vec3(-back.z, 0, back.x);
        for (int i = 0; i < 9; i++) {
            double g = i * Math.PI * 2 / 9;
            Vec3 d = back.scale(Math.cos(g)).add(side.scale(Math.sin(g)));
            BladeFx.spray(level, up, d.add(0, 0.9, 0), 9, 0.34f);
        }
        BladeFx.spray(level, up, back.add(0, 0.35, 0), 34, 0.55f);
        BladeFx.spray(level, up, new Vec3(0, 1, 0), 22, 0.45f);
        for (int i = 0; i < 9; i++) BladeFx.add(level, ModParticles.BLOOD_MIST.get(), up.add((level.random.nextDouble() - 0.5) * 0.9, 0.15, (level.random.nextDouble() - 0.5) * 0.9), back.scale(0.05).add(0, 0.05, 0));
        BloodStains.pool(level, p.add(back.scale(0.25)), 2.6f);
        BloodStains.splatter(level, up, back, 14, 4.2f);
        BloodStains.splatter(level, up, side, 7, 2.6f);
        BloodStains.splatter(level, up, side.scale(-1), 7, 2.6f);
        GojoFx.sound(level, p, SoundEvents.SLIME_SQUISH, 1.6f, 0.55f);
        GojoFx.sound(level, p, SoundEvents.GENERIC_SPLASH, 0.9f, 0.7f);
        GojoFx.sound(level, p, SoundEvents.PLAYER_BIG_FALL, 0.9f, 0.7f);
    }

    /** Degrees, for those without the clip too (its keys: anims_gojo.gojo_u4_legs). */
    private static final float[][] FALL = {{0, 0}, {6, 2}, {12, 7}, {18, 18}, {24, 37}, {29, 60}, {34, 90}, {37, 86}, {41, 90}};

    private static float tipped(LivingEntity v, float t) {
        for (int i = 1; i < FALL.length; i++) if (t < FALL[i][0]) return Mth.lerp((t - FALL[i - 1][0]) / (FALL[i][0] - FALL[i - 1][0]), FALL[i - 1][1], FALL[i][1]);
        return 90;
    }

    // ================================================================== those Epic Fight has no human body for
    private static boolean own(LivingEntity e) {
        LivingEntityPatch<?> patch = EpicFightCapabilities.getEntityPatch(e, LivingEntityPatch.class);
        Armature a = patch == null ? null : patch.getArmature();
        return a == null || a.searchJointByName("Thigh_R") == null || a.searchJointByName("Torso") == null;
    }

    private static boolean drawing;

    @SuppressWarnings({"unchecked", "rawtypes"})
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLiving(RenderLivingEvent.Pre<?, ?> event) {
        LivingEntity e = event.getEntity();
        if (!of(e) || event.isCanceled() || !own(e)) return;
        event.setCanceled(true); // (drawing: so that nobody else takes it over; onLast lets the game go on)
        if (drawing) return;
        Rest r = ALL.get(e);
        float partial = event.getPartialTick(), over = r.falls < 0 ? 0 : tipped(e, r.falls + partial), yaw = Mth.rotLerp(partial, e.yBodyRotO, e.yBodyRot);
        PoseStack ps = event.getPoseStack();
        ps.pushPose();
        // over their heels
        Vec3 back = Vec3.directionFromRotation(0, yaw).scale(-1), axis = new Vec3(back.z, 0, -back.x);
        double heel = e.getBbWidth() * 0.25;
        ps.translate(back.x * heel, 0, back.z * heel);
        ps.mulPose(Axis.of(axis.toVector3f()).rotationDegrees(over));
        ps.translate(-back.x * heel, 0, -back.z * heel);
        int death = e.deathTime;
        e.deathTime = 0;
        drawing = true;
        try {
            Low low = new Low(event.getMultiBufferSource(), new Matrix4f(ps.last().pose()).invert(), e.getBbHeight() * (e instanceof net.minecraft.world.entity.animal.IronGolem ? 0.46f : 0.56f));
            ((net.minecraft.client.renderer.entity.LivingEntityRenderer) event.getRenderer()).render(e, Mth.rotLerp(partial, e.yRotO, e.getYRot()), partial, ps, low, event.getPackedLight());
        } finally {
            drawing = false;
            e.deathTime = death;
            ps.popPose();
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void onLast(RenderLivingEvent.Pre<?, ?> event) {
        if (drawing && of(event.getEntity())) event.setCanceled(false);
    }

    /** Lets through only the faces that lie wholly under 'top'. */
    private record Low(MultiBufferSource to, Matrix4f back, float top) implements MultiBufferSource {
        @Override
        public VertexConsumer getBuffer(net.minecraft.client.renderer.RenderType type) {
            return new Faces(to.getBuffer(type), back, top);
        }
    }

    private static final class Faces implements VertexConsumer {
        private final VertexConsumer to;
        private final Matrix4f back;
        private final float top;
        private final float[][] at = new float[4][14];
        private int n;
        private boolean out;
        private float[] v = at[0];

        Faces(VertexConsumer to, Matrix4f back, float top) {
            this.to = to;
            this.back = back;
            this.top = top;
        }

        @Override
        public VertexConsumer vertex(double x, double y, double z) {
            v[0] = (float) x;
            v[1] = (float) y;
            v[2] = (float) z;
            if (back.transformPosition(new Vector3f(v[0], v[1], v[2])).y > top) out = true;
            return this;
        }

        @Override
        public VertexConsumer color(int r, int g, int b, int a) {
            v[3] = r / 255f;
            v[4] = g / 255f;
            v[5] = b / 255f;
            v[6] = a / 255f;
            return this;
        }

        @Override
        public VertexConsumer uv(float u, float w) {
            v[7] = u;
            v[8] = w;
            return this;
        }

        @Override
        public VertexConsumer overlayCoords(int u, int w) {
            v[9] = u | w << 16;
            return this;
        }

        @Override
        public VertexConsumer uv2(int u, int w) {
            v[10] = Float.intBitsToFloat(u | w << 16);
            return this;
        }

        @Override
        public VertexConsumer normal(float x, float y, float z) {
            v[11] = x;
            v[12] = y;
            v[13] = z;
            return this;
        }

        @Override
        public void endVertex() {
            if (++n == 4) {
                if (!out) for (float[] q : at) to.vertex(q[0], q[1], q[2], q[3], q[4], q[5], q[6], q[7], q[8], (int) q[9], Float.floatToRawIntBits(q[10]), q[11], q[12], q[13]);
                n = 0;
                out = false;
            }
            v = at[n];
        }

        @Override
        public void defaultColor(int r, int g, int b, int a) {}

        @Override
        public void unsetDefaultColor() {}
    }

    /** No hands left to see. */
    @SubscribeEvent
    public static void onHand(RenderHandEvent event) {
        if (Minecraft.getInstance().player != null && of(Minecraft.getInstance().player)) event.setCanceled(true);
    }

    /** For the test run's log. */
    public static String debug() {
        StringBuilder s = new StringBuilder("legs");
        for (Map.Entry<LivingEntity, Rest> x : ALL.entrySet()) s.append(' ').append(x.getKey().getId()).append(':').append(x.getValue().falls).append(own(x.getKey()) ? "(own)" : "");
        return s.toString();
    }
}
