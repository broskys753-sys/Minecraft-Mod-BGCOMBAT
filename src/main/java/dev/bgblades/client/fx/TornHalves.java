package dev.bgblades.client.fx;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.bgblades.BGBlades;
import dev.bgblades.client.ClientLimbs;
import dev.bgblades.combat.LimbSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * A body torn in two by the impale's final: the top half (torso, arms, head) and the bottom half (legs), each
 * flying its own way spinning and bleeding, lying on the ground several seconds, then sinking away. Built from
 * the body's own skin (vanilla humanoid layout), missing limbs left out; the torn ends are raw flesh.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, value = Dist.CLIENT)
public final class TornHalves {
    private static final ResourceLocation CAP = new ResourceLocation(BGBlades.MOD_ID, "textures/entity/flesh_cap.png");
    private static final int LIFE = 260, SINK = 40;

    private static final class Half {
        Vec3 pos, prevPos, vel;
        final Quaternionf rot = new Quaternionf(), prevRot = new Quaternionf();
        final Vector3f spin;
        final ResourceLocation skin;
        final boolean top, player;
        /** Ticks left of slow motion (a third of the speed): the counter's final. */
        int slow;
        /** Split down the middle instead (the rush's rising cut): 1 = the body's right half, -1 = its left, 0 = no. */
        final int side;
        final int armW;
        final byte[] cut;
        int age, restTicks;
        boolean landed;
        /** Height of the piece's centre above its origin (the tear, at the waist), px: to rest on the ground. */
        final float restLift;
        /** Toppling over forward on its feet (the headless body of Malakor's final): ticks it takes (0 = no), ticks
         *  so far, its feet, the way it falls, its turn. */
        int topple, toppleAge;
        Vec3 feet, fwd;
        float yawRad;

        Half(Vec3 pos, Vec3 vel, Vector3f spin, ResourceLocation skin, boolean top, boolean player, int armW, byte[] cut) {
            this(pos, vel, spin, skin, top, player, armW, cut, 0);
        }

        Half(Vec3 pos, Vec3 vel, Vector3f spin, ResourceLocation skin, boolean top, boolean player, int armW, byte[] cut, int side) {
            this.pos = pos; this.prevPos = pos; this.vel = vel; this.spin = spin; this.skin = skin;
            this.top = top; this.player = player; this.armW = armW; this.cut = cut; this.side = side;
            this.restLift = side == HEAD ? 0.25f : side != 0 ? 0.16f : top ? 0.25f : 0.13f;
        }
    }

    private static final List<Half> HALVES = new ArrayList<>();

    private TornHalves() {}

    /** The body of e torn at the waist: top half flies along 'topDir', legs along 'legsDir'. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void spawn(ClientLevel level, LivingEntity e, Vec3 topDir, Vec3 legsDir) {
        ResourceLocation skin;
        try {
            EntityRenderer r = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(e);
            skin = r.getTextureLocation(e);
        } catch (Throwable t) {
            return;
        }
        boolean player = e instanceof Player;
        int armW = e instanceof AbstractClientPlayer acp && "slim".equals(acp.getModelName()) ? 3 : 4;
        byte[] cut = new byte[4];
        ClientLimbs.View v = ClientLimbs.view(e);
        if (v != null) System.arraycopy(v.cut, 0, cut, 0, 4);
        float yaw = e.yBodyRot * Mth.DEG_TO_RAD;
        Vec3 waist = e.position().add(0, e.getBbHeight() * 0.42, 0);
        var rnd = level.random;
        Half top = new Half(waist, topDir.scale(0.4).add(0, 0.26, 0),
                new Vector3f((float) rnd.nextGaussian() * 0.25f, (float) rnd.nextGaussian() * 0.15f, (float) rnd.nextGaussian() * 0.25f),
                skin, true, player, armW, cut.clone());
        Half legs = new Half(waist, legsDir.scale(0.3).add(0, 0.18, 0),
                new Vector3f((float) rnd.nextGaussian() * 0.3f, (float) rnd.nextGaussian() * 0.15f, (float) rnd.nextGaussian() * 0.3f),
                skin, false, player, armW, cut.clone());
        for (Half h : new Half[]{top, legs}) {
            h.rot.rotateY(-yaw + Mth.PI);
            h.prevRot.set(h.rot);
            HALVES.add(h);
        }
        while (HALVES.size() > 20) HALVES.remove(0);
    }

    /** Pieces that are not halves: a head off at the neck (origin = the head's centre), the body without it (origin = the waist). */
    static final int HEAD = 2, HEADLESS = 3;
    /** The beheading's slow motion: this long at a third of the speed, then easing back to full over the last third. */
    static final int SLOW_TICKS = 30;

    /**
     * The head of e off at the neck: it pops up and away along 'pop', spinning; the body without it drops where it
     * stood and topples over backwards ('back' = the way it falls).
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void spawnBeheaded(ClientLevel level, LivingEntity e, Vec3 pop, Vec3 back) {
        ResourceLocation skin;
        try {
            EntityRenderer r = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(e);
            skin = r.getTextureLocation(e);
        } catch (Throwable t) {
            return;
        }
        boolean player = e instanceof Player;
        int armW = e instanceof AbstractClientPlayer acp && "slim".equals(acp.getModelName()) ? 3 : 4;
        byte[] cut = new byte[4];
        ClientLimbs.View v = ClientLimbs.view(e);
        if (v != null) System.arraycopy(v.cut, 0, cut, 0, 4);
        float yaw = e.yBodyRot * Mth.DEG_TO_RAD;
        var rnd = level.random;
        Half head = new Half(e.position().add(0, 1.75, 0), pop,
                new Vector3f(-0.35f + (float) rnd.nextGaussian() * 0.05f, (float) rnd.nextGaussian() * 0.12f, (float) rnd.nextGaussian() * 0.08f),
                skin, true, player, armW, cut.clone(), HEAD);
        head.rot.rotateY(-yaw + Mth.PI);
        head.prevRot.set(head.rot);
        head.slow = SLOW_TICKS;
        HALVES.add(head);
        Half body = new Half(e.position().add(0, 0.75, 0), back.scale(0.08).add(0, -0.02, 0),
                new Vector3f(0.075f, (float) rnd.nextGaussian() * 0.01f, (float) rnd.nextGaussian() * 0.01f),
                skin, true, player, armW, cut.clone(), HEADLESS);
        body.rot.rotateY(-yaw + Mth.PI);
        body.prevRot.set(body.rot);
        body.slow = SLOW_TICKS;
        HALVES.add(body);
        while (HALVES.size() > 20) HALVES.remove(0);
    }

    /**
     * The body of e without its head (the head is flying already): it stays on its feet a moment, then topples slowly
     * forward over them, faster as it goes, until it lies on its front; then the neck pours a fan of blood out
     * ahead of it. 'ticks' = how long the fall takes.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void spawnHeadlessFall(ClientLevel level, LivingEntity e, int ticks) {
        ResourceLocation skin;
        try {
            EntityRenderer r = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(e);
            skin = r.getTextureLocation(e);
        } catch (Throwable t) {
            return;
        }
        boolean player = e instanceof Player;
        int armW = e instanceof AbstractClientPlayer acp && "slim".equals(acp.getModelName()) ? 3 : 4;
        byte[] cut = new byte[4];
        ClientLimbs.View v = ClientLimbs.view(e);
        if (v != null) System.arraycopy(v.cut, 0, cut, 0, 4);
        float yaw = e.yBodyRot * Mth.DEG_TO_RAD;
        Half body = new Half(e.position().add(0, 0.75, 0), Vec3.ZERO, new Vector3f(), skin, true, player, armW, cut, HEADLESS);
        body.yawRad = -yaw + Mth.PI;
        body.rot.rotateY(body.yawRad);
        body.prevRot.set(body.rot);
        body.feet = e.position();
        body.fwd = new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw));
        body.topple = Math.max(4, ticks);
        HALVES.add(body);
        while (HALVES.size() > 20) HALVES.remove(0);
    }

    /**
     * The trunk of e with nothing left on it - no head, no arms, no legs (the final of Malakor's storm): it flies up
     * with the given velocity, turning (spin, radians a tick), in slow motion a moment, and falls.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void spawnLimbless(ClientLevel level, LivingEntity e, Vec3 vel, Vector3f spin) {
        ResourceLocation skin;
        try {
            EntityRenderer r = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(e);
            skin = r.getTextureLocation(e);
        } catch (Throwable t) {
            return;
        }
        boolean player = e instanceof Player;
        int armW = e instanceof AbstractClientPlayer acp && "slim".equals(acp.getModelName()) ? 3 : 4;
        byte[] cut = {dev.bgblades.combat.LimbSystem.GONE, dev.bgblades.combat.LimbSystem.GONE,
                dev.bgblades.combat.LimbSystem.GONE, dev.bgblades.combat.LimbSystem.GONE};
        float yaw = e.yBodyRot * Mth.DEG_TO_RAD;
        Half body = new Half(e.position().add(0, 1.1, 0), vel, spin, skin, true, player, armW, cut, HEADLESS);
        body.rot.rotateY(-yaw + Mth.PI);
        body.prevRot.set(body.rot);
        body.slow = SLOW_TICKS;
        HALVES.add(body);
        while (HALVES.size() > 20) HALVES.remove(0);
    }

    /**
     * The body of e cut in two at the waist (the counter's final): the top half flies up into the air spinning
     * ('topVel'), the legs stay on their feet a moment and topple slowly forward over them ('ticks'), and from the
     * cut end of them lying there a pool of blood wells out for a few seconds, slower and slower, and stops.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void spawnWaistCut(ClientLevel level, LivingEntity e, Vec3 topVel, int ticks) {
        ResourceLocation skin;
        try {
            EntityRenderer r = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(e);
            skin = r.getTextureLocation(e);
        } catch (Throwable t) {
            return;
        }
        boolean player = e instanceof Player;
        int armW = e instanceof AbstractClientPlayer acp && "slim".equals(acp.getModelName()) ? 3 : 4;
        byte[] cut = new byte[4];
        ClientLimbs.View v = ClientLimbs.view(e);
        if (v != null) System.arraycopy(v.cut, 0, cut, 0, 4);
        float yaw = e.yBodyRot * Mth.DEG_TO_RAD;
        var rnd = level.random;
        Half top = new Half(e.position().add(0, 0.75, 0), topVel,
                new Vector3f(-0.32f + (float) rnd.nextGaussian() * 0.05f, (float) rnd.nextGaussian() * 0.1f, (float) rnd.nextGaussian() * 0.08f),
                skin, true, player, armW, cut.clone());
        top.rot.rotateY(-yaw + Mth.PI);
        top.prevRot.set(top.rot);
        HALVES.add(top);
        Half legs = new Half(e.position().add(0, 0.75, 0), Vec3.ZERO, new Vector3f(), skin, false, player, armW, cut.clone());
        legs.yawRad = -yaw + Mth.PI;
        legs.rot.rotateY(legs.yawRad);
        legs.prevRot.set(legs.rot);
        legs.feet = e.position();
        legs.fwd = new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw));
        legs.topple = Math.max(4, ticks);
        HALVES.add(legs);
        while (HALVES.size() > 20) HALVES.remove(0);
    }

    /**
     * The body of e without its head, lying on its back where it lay (the eye gouge's final): its head was toward
     * 'head'; the neck keeps pouring a while.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void spawnHeadlessLying(ClientLevel level, LivingEntity e, Vec3 head) {
        ResourceLocation skin;
        try {
            EntityRenderer r = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(e);
            skin = r.getTextureLocation(e);
        } catch (Throwable t) {
            return;
        }
        boolean player = e instanceof Player;
        int armW = e instanceof AbstractClientPlayer acp && "slim".equals(acp.getModelName()) ? 3 : 4;
        byte[] cut = new byte[4];
        ClientLimbs.View v = ClientLimbs.view(e);
        if (v != null) System.arraycopy(v.cut, 0, cut, 0, 4);
        Vec3 hd = head.subtract(e.position()).multiply(1, 0, 1);
        if (hd.lengthSqr() < 1e-4) hd = Vec3.directionFromRotation(0, e.getYRot());
        hd = hd.normalize();
        // toppled forward (rotateX(-90)) the head goes the way it faces: on its back (rotateX(+90)) it goes the other way
        Vec3 fwd = hd.scale(-1);
        float yaw = (float) Mth.atan2(-fwd.x, fwd.z);
        Half body = new Half(e.position().add(0, 0.13, 0), Vec3.ZERO, new Vector3f(), skin, true, player, armW, cut, HEADLESS);
        body.yawRad = -yaw + Mth.PI;
        body.rot.rotateY(body.yawRad).rotateX(Mth.HALF_PI);
        body.prevRot.set(body.rot);
        body.feet = e.position();
        body.fwd = fwd;
        body.landed = true;
        body.restTicks = 1;
        HALVES.add(body);
        while (HALVES.size() > 20) HALVES.remove(0);
    }

    /** One tick of a body toppling forward: true while it is still falling. */
    private static boolean toppleTick(ClientLevel level, Half h) {
        h.toppleAge++;
        float k = Mth.clamp(h.toppleAge / (float) h.topple, 0f, 1f);
        double th = Math.toRadians(90.0 * k * k);
        Vec3 up = new Vec3(0, Math.cos(th), 0).add(h.fwd.scale(Math.sin(th)));
        // the waist swings round the feet; lying, it rests on its front (half the body's depth above the ground)
        h.pos = h.feet.add(up.scale(0.75)).add(0, 0.13 * Math.sin(th), 0);
        h.rot.identity().rotateY(h.yawRad).rotateX((float) -th);
        // the end that bleeds: the neck of a headless body, the cut waist of the legs
        Vec3 neck = h.top ? h.feet.add(up.scale(1.5)).add(0, 0.13 * Math.sin(th), 0) : h.pos;
        if (h.toppleAge % 2 == 0) BladeFx.bleed(level, neck, 2);
        if (k < 1f) return true;
        // down: the thud, and the blood fans out of the neck ahead of it
        level.playLocalSound(h.pos.x, h.pos.y, h.pos.z, SoundEvents.PLAYER_ATTACK_KNOCKBACK, SoundSource.NEUTRAL, 0.9f, 0.6f, false);
        level.playLocalSound(h.pos.x, h.pos.y, h.pos.z, SoundEvents.SLIME_SQUISH, SoundSource.NEUTRAL, 1.0f, 0.5f, false);
        if (h.top) BloodStains.fan(level, h.feet.add(h.fwd.scale(1.45)), h.fwd, 2.4);
        else BloodStains.spreadingPool(level, h.pos.add(h.fwd.scale(0.6)), 3.4, 100);
        BladeFx.spray(level, neck, h.fwd.add(0, 0.2, 0).normalize(), 14, 0.25);
        h.landed = true;
        h.restTicks = 1;
        h.topple = 0;
        return false;
    }

    /**
     * The body of e cut in two from the crotch to the top of the head: its right half (right arm and leg) flies along
     * 'rightDir', its left half along 'leftDir', each toppling away from the cut.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void spawnSplit(ClientLevel level, LivingEntity e, Vec3 rightDir, Vec3 leftDir) {
        ResourceLocation skin;
        try {
            EntityRenderer r = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(e);
            skin = r.getTextureLocation(e);
        } catch (Throwable t) {
            return;
        }
        boolean player = e instanceof Player;
        int armW = e instanceof AbstractClientPlayer acp && "slim".equals(acp.getModelName()) ? 3 : 4;
        byte[] cut = new byte[4];
        ClientLimbs.View v = ClientLimbs.view(e);
        if (v != null) System.arraycopy(v.cut, 0, cut, 0, 4);
        float yaw = e.yBodyRot * Mth.DEG_TO_RAD;
        Vec3 waist = e.position().add(0, 0.75, 0);
        var rnd = level.random;
        for (int side = -1; side <= 1; side += 2) {
            Vec3 dir = side > 0 ? rightDir : leftDir;
            // each half topples outwards: a roll about the body's front axis, away from the cut
            Half h = new Half(waist, dir.scale(0.26).add(0, 0.22, 0),
                    new Vector3f((float) rnd.nextGaussian() * 0.05f, (float) rnd.nextGaussian() * 0.06f, side * (0.16f + rnd.nextFloat() * 0.06f)),
                    skin, true, player, armW, cut.clone(), side);
            h.rot.rotateY(-yaw + Mth.PI);
            h.prevRot.set(h.rot);
            HALVES.add(h);
        }
        while (HALVES.size() > 20) HALVES.remove(0);
    }

    private static boolean solid(ClientLevel level, Vec3 at) {
        BlockPos bp = BlockPos.containing(at);
        BlockState st = level.getBlockState(bp);
        VoxelShape shape = st.getCollisionShape(level, bp);
        if (shape.isEmpty()) return false;
        double y = at.y - bp.getY();
        return y <= shape.max(Direction.Axis.Y) && y >= shape.min(Direction.Axis.Y);
    }

    public static void tick(Minecraft mc) {
        ClientLevel level = mc.level;
        if (level == null) {
            HALVES.clear();
            return;
        }
        Iterator<Half> it = HALVES.iterator();
        while (it.hasNext()) {
            Half h = it.next();
            h.age++;
            h.prevPos = h.pos;
            h.prevRot.set(h.rot);
            if (h.age > LIFE) {
                it.remove();
                continue;
            }
            if (h.age > LIFE - SINK) {
                h.pos = h.pos.add(0, -0.008, 0);
                continue;
            }
            if (h.topple > 0) {
                toppleTick(level, h);
                continue;
            }
            Vec3 tear = h.pos; // the torn end keeps pouring
            if (h.restTicks > 0) {
                h.restTicks++;
                if (h.restTicks < 100 && h.restTicks % 4 == 0) BladeFx.bleed(level, tear, 1);
                continue;
            }
            // slow motion: everything (fall, flight, spin) at a fraction of the speed, easing back to full
            float f = 1f;
            if (h.slow > 0) {
                float k = Mth.clamp((SLOW_TICKS / 3f - h.slow) / (SLOW_TICKS / 3f), 0f, 1f);
                f = 0.3f + 0.7f * Math.max(0f, k);
                h.slow--;
            }
            Vec3 v = h.vel.add(0, -0.05 * f, 0);
            Vec3 next = h.pos.add(v.scale(f));
            if (solid(level, new Vec3(next.x, h.pos.y, h.pos.z))) {
                v = new Vec3(-v.x * 0.3, v.y, v.z);
                next = new Vec3(h.pos.x, next.y, next.z);
            }
            if (solid(level, new Vec3(next.x, h.pos.y, next.z))) {
                v = new Vec3(v.x, v.y, -v.z * 0.3);
                next = new Vec3(next.x, next.y, h.pos.z);
            }
            Vec3 below = next.add(0, -h.restLift, 0);
            if (v.y < 0 && solid(level, below)) {
                BlockPos bp = BlockPos.containing(below);
                double topY = bp.getY() + level.getBlockState(bp).getCollisionShape(level, bp).max(Direction.Axis.Y);
                next = new Vec3(next.x, topY + h.restLift, next.z);
                if (!h.landed) {
                    h.landed = true;
                    BloodStains.pool(level, next, 1.0 + level.random.nextDouble() * 0.5);
                    level.playLocalSound(next.x, next.y, next.z, SoundEvents.SLIME_SQUISH, SoundSource.NEUTRAL, 1.0f, 0.5f, false);
                }
                v = new Vec3(v.x * 0.45, -v.y * 0.2, v.z * 0.45);
                h.spin.mul(0.4f);
                if (Math.abs(v.y) < 0.06 && v.horizontalDistanceSqr() < 0.002) {
                    v = Vec3.ZERO;
                    h.restTicks = 1;
                    // at rest: lying on its back / its side
                    float yaw = level.random.nextFloat() * Mth.TWO_PI;
                    h.rot.identity().rotateY(yaw).rotateX(Mth.HALF_PI); // on its back
                    h.prevRot.set(h.rot);
                }
            } else if (!h.landed) {
                BladeFx.bleed(level, tear, 2);
            }
            h.pos = next;
            h.vel = v;
            if (h.restTicks == 0) h.rot.rotateXYZ(h.spin.x * f, h.spin.y * f, h.spin.z * f);
        }
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || HALVES.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        float partial = event.getPartialTick();
        Vec3 cam = event.getCamera().getPosition();
        PoseStack stack = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        for (Half h : HALVES) {
            Vec3 at = h.prevPos.lerp(h.pos, partial);
            int light = LevelRenderer.getLightColor(mc.level, BlockPos.containing(at.add(0, 0.3, 0)));
            stack.pushPose();
            stack.translate(at.x - cam.x, at.y - cam.y, at.z - cam.z);
            stack.mulPose(new Quaternionf(h.prevRot).slerp(h.rot, partial));
            // one buffer at a time: asking for the next one ends the previous
            draw(buffers.getBuffer(RenderType.entityCutoutNoCull(h.skin)), stack.last(), h, light, false);
            draw(buffers.getBuffer(RenderType.entityCutoutNoCull(CAP)), stack.last(), h, light, true);
            stack.popPose();
        }
        buffers.endBatch();
    }

    /**
     * Origin = the tear (the waist), +Y up the body, -Z its front, in pixels / 16. Top: torso (8x12x4) above the
     * origin, head (8x8x8) on it, arms (w x 12 x 4) at the shoulders. Bottom: the legs (4x12x4) under it.
     */
    private static void draw(VertexConsumer vc, PoseStack.Pose ps, Half h, int light, boolean flesh) {
        boolean pl = h.player;
        if (h.side == HEAD) {
            if (!flesh) box(vc, ps, 0, 0, 0, 8, 8, 8, 0, 0, 0, 8, true, false, light);
            else cap(vc, ps, 0, -4, 0, 8, 8, -1, light);                       // the neck, cut through
            return;
        }
        if (h.side == HEADLESS) {
            if (!flesh) {
                box(vc, ps, 0, 6, 0, 8, 12, 4, 16, 16, 0, 12, false, true, light);  // torso, no head on it
                arm(vc, ps, h, LimbSystem.ARM_R, 40, 16, light);
                arm(vc, ps, h, LimbSystem.ARM_L, pl ? 32 : 40, pl ? 48 : 16, light);
                for (int limb = 2; limb < 4; limb++) {
                    byte c = h.cut[limb];
                    if (c == LimbSystem.GONE) continue;
                    boolean right = limb == LimbSystem.LEG_R;
                    int u = right || !pl ? 0 : 16, v = right || !pl ? 16 : 48;
                    int y1 = c == LimbSystem.HALF ? 6 : 12;
                    box(vc, ps, right ? 2 : -2, -y1 / 2f, 0, 4, y1, 4, u, v, 0, y1, false, c == LimbSystem.INTACT, light);
                }
            } else {
                cap(vc, ps, 0, 12, 0, 8, 4, 1, light);                         // the stump of the neck
            }
            return;
        }
        if (h.side != 0) {
            drawSplit(vc, ps, h, light, flesh);
            return;
        }
        if (h.top) {
            if (!flesh) {
                box(vc, ps, 0, 6, 0, 8, 12, 4, 16, 16, 0, 12, true, false, light);   // torso
                box(vc, ps, 0, 16, 0, 8, 8, 8, 0, 0, 0, 8, true, true, light);      // head
                arm(vc, ps, h, LimbSystem.ARM_R, pl ? 40 : 40, 16, light);
                arm(vc, ps, h, LimbSystem.ARM_L, pl ? 32 : 40, pl ? 48 : 16, light);
            } else {
                cap(vc, ps, 0, 0, 0, 8, 4, -1, light);                          // the torn waist
                for (int limb = 0; limb < 2; limb++) {
                    if (h.cut[limb] == LimbSystem.INTACT) continue;
                    float x = (limb == LimbSystem.ARM_R ? 1 : -1) * (4 + h.armW / 2f);
                    float y = h.cut[limb] == LimbSystem.HALF ? 6 : 12;
                    cap(vc, ps, x, y, 0, h.armW, 4, -1, light);
                }
            }
        } else {
            for (int limb = 2; limb < 4; limb++) {
                byte c = h.cut[limb];
                if (c == LimbSystem.GONE) continue;
                boolean right = limb == LimbSystem.LEG_R;
                float x = right ? 2 : -2; // the body's right is +x here (front faces +Z of the rotation)
                int u = right || !pl ? 0 : 16, v = right || !pl ? 16 : 48;
                int y1 = c == LimbSystem.HALF ? 6 : 12;
                if (!flesh) box(vc, ps, x, -y1 / 2f, 0, 4, y1, 4, u, v, 0, y1, false, c == LimbSystem.INTACT, light);
                else {
                    cap(vc, ps, x, 0, 0, 4, 4, 1, light);              // the torn top of the legs
                    if (c == LimbSystem.HALF) cap(vc, ps, x, -6, 0, 4, 4, -1, light);
                }
            }
        }
    }

    /**
     * One half of a body cut down the middle. Origin = the waist at the cut, +x = the body's right. Head and torso are
     * the half on this side (x 0..4 px, or -4..0), the arm and the leg of this side whole; the cut is raw flesh.
     */
    private static void drawSplit(VertexConsumer vc, PoseStack.Pose ps, Half h, int light, boolean flesh) {
        boolean pl = h.player, right = h.side > 0;
        if (!flesh) {
            // the right half is the +x half of each box: local x 4..8 of the torso / head (from its -x edge)
            part(vc, ps, -4, 6, 0, 8, 12, 4, 16, 16, right ? 4 : 0, right ? 8 : 4, light);   // torso
            part(vc, ps, -4, 16, 0, 8, 8, 8, 0, 0, right ? 4 : 0, right ? 8 : 4, light);     // head
            if (right) arm(vc, ps, h, LimbSystem.ARM_R, 40, 16, light);
            else arm(vc, ps, h, LimbSystem.ARM_L, pl ? 32 : 40, pl ? 48 : 16, light);
            int limb = right ? LimbSystem.LEG_R : LimbSystem.LEG_L;
            byte c = h.cut[limb];
            if (c != LimbSystem.GONE) {
                int u = right || !pl ? 0 : 16, v = right || !pl ? 16 : 48;
                int y1 = c == LimbSystem.HALF ? 6 : 12;
                box(vc, ps, right ? 2 : -2, -y1 / 2f, 0, 4, y1, 4, u, v, 0, y1, false, c == LimbSystem.INTACT, light);
            }
        } else {
            // the cut face, looking towards the other half
            int nx = right ? -1 : 1;
            capX(vc, ps, 0, 0, 12, 4, nx, light);     // torso
            capX(vc, ps, 0, 12, 20, 8, nx, light);    // head
            capX(vc, ps, 0, -12, 0, 4, nx, light);    // between the legs
        }
    }

    /**
     * The slice xa..xb (px from its -x edge) of a box w x hh x d px whose -x edge is at x0 and centre at (cy, cz) px,
     * textured like the whole box (vanilla box UV at u, v): the slice's own share of the front, back, top and bottom,
     * the side faces only where the slice reaches the box's sides.
     */
    private static void part(VertexConsumer vc, PoseStack.Pose ps, float x0px, float cy, float cz, int w, int hh, int d, int u, int v,
                             int xa, int xb, int light) {
        float s = 1f / 16f, tw = 64f, th = 64f;
        float x0 = (x0px + xa) * s, x1 = (x0px + xb) * s, yb = (cy - hh / 2f) * s, yt = (cy + hh / 2f) * s, z0 = (cz - d / 2f) * s, z1 = (cz + d / 2f) * s;
        float vt = (v + d) / th, vb = (v + d + hh) / th;
        if (xa == 0) face(vc, ps, x0, yt, z0, x0, yt, z1, x0, yb, z1, x0, yb, z0, u / tw, vt, (u + d) / tw, vb, -1, 0, 0, light);
        // front (-z): the texture runs from the +x side (left of the image) to the -x side
        face(vc, ps, x1, yt, z0, x0, yt, z0, x0, yb, z0, x1, yb, z0, (u + d + w - xb) / tw, vt, (u + d + w - xa) / tw, vb, 0, 0, -1, light);
        if (xb == w) face(vc, ps, x1, yt, z1, x1, yt, z0, x1, yb, z0, x1, yb, z1, (u + d + w) / tw, vt, (u + 2 * d + w) / tw, vb, 1, 0, 0, light);
        // back (+z): from the -x side to the +x side
        face(vc, ps, x0, yt, z1, x1, yt, z1, x1, yb, z1, x0, yb, z1, (u + 2 * d + w + xa) / tw, vt, (u + 2 * d + w + xb) / tw, vb, 0, 0, 1, light);
        face(vc, ps, x0, yt, z0, x1, yt, z0, x1, yt, z1, x0, yt, z1, (u + d + xa) / tw, v / th, (u + d + xb) / tw, (v + d) / th, 0, 1, 0, light);
        face(vc, ps, x0, yb, z1, x1, yb, z1, x1, yb, z0, x0, yb, z0, (u + d + w + xa) / tw, v / th, (u + d + w + xb) / tw, (v + d) / th, 0, -1, 0, light);
    }

    /** Raw flesh on a vertical cut at x (px): y0..y1, d deep, facing nx. */
    private static void capX(VertexConsumer vc, PoseStack.Pose ps, float x, float y0, float y1, int d, int nx, int light) {
        float s = 1f / 16f;
        float xx = x * s + nx * 0.002f, ya = y0 * s, yb = y1 * s, z0 = -d / 2f * s, z1 = d / 2f * s;
        if (nx > 0) face(vc, ps, xx, yb, z0, xx, yb, z1, xx, ya, z1, xx, ya, z0, 0f, 0f, 1f, 1f, nx, 0, 0, light);
        else face(vc, ps, xx, yb, z1, xx, yb, z0, xx, ya, z0, xx, ya, z1, 0f, 0f, 1f, 1f, nx, 0, 0, light);
    }

    private static void arm(VertexConsumer vc, PoseStack.Pose ps, Half h, int limb, int u, int v, int light) {
        byte c = h.cut[limb];
        if (c == LimbSystem.GONE) return;
        int w = h.armW;
        float x = (limb == LimbSystem.ARM_R ? 1 : -1) * (4 + w / 2f);
        int y1 = c == LimbSystem.HALF ? 6 : 12;
        // hanging from the shoulder (top at y 12)
        box(vc, ps, x, 12 - y1 / 2f, 0, w, y1, 4, u, v, 0, y1, true, c == LimbSystem.INTACT, light);
    }

    /**
     * A box of w x hh x d px centred on (cx, cy, cz) px, with vanilla box UV at (u, v) for a full box of height
     * (y0..y1 = the rows of the side texture used, from the top).
     */
    private static void box(VertexConsumer vc, PoseStack.Pose ps, float cx, float cy, float cz, int w, int hh, int d, int u, int v,
                            int y0, int y1, boolean topFace, boolean bottomFace, int light) {
        float s = 1f / 16f, tw = 64f, th = 64f;
        float x0 = (cx - w / 2f) * s, x1 = (cx + w / 2f) * s, yb = (cy - hh / 2f) * s, yt = (cy + hh / 2f) * s, z0 = (cz - d / 2f) * s, z1 = (cz + d / 2f) * s;
        float vt = (v + d + y0) / th, vb = (v + d + y1) / th;
        // -x, front (-z), +x, back (+z)
        face(vc, ps, x0, yt, z0, x0, yt, z1, x0, yb, z1, x0, yb, z0, u / tw, vt, (u + d) / tw, vb, -1, 0, 0, light);
        face(vc, ps, x1, yt, z0, x0, yt, z0, x0, yb, z0, x1, yb, z0, (u + d) / tw, vt, (u + d + w) / tw, vb, 0, 0, -1, light);
        face(vc, ps, x1, yt, z1, x1, yt, z0, x1, yb, z0, x1, yb, z1, (u + d + w) / tw, vt, (u + 2 * d + w) / tw, vb, 1, 0, 0, light);
        face(vc, ps, x0, yt, z1, x1, yt, z1, x1, yb, z1, x0, yb, z1, (u + 2 * d + w) / tw, vt, (u + 2 * d + 2 * w) / tw, vb, 0, 0, 1, light);
        if (topFace) face(vc, ps, x0, yt, z0, x1, yt, z0, x1, yt, z1, x0, yt, z1, (u + d) / tw, v / th, (u + d + w) / tw, (v + d) / th, 0, 1, 0, light);
        if (bottomFace) face(vc, ps, x0, yb, z1, x1, yb, z1, x1, yb, z0, x0, yb, z0, (u + d + w) / tw, v / th, (u + d + 2 * w) / tw, (v + d) / th, 0, -1, 0, light);
    }

    /** Raw flesh across a cut: a w x d px square at (cx, cy, cz) px facing up (ny = 1) or down (ny = -1). */
    private static void cap(VertexConsumer vc, PoseStack.Pose ps, float cx, float cy, float cz, int w, int d, int ny, int light) {
        float s = 1f / 16f;
        float x0 = (cx - w / 2f) * s, x1 = (cx + w / 2f) * s, y = cy * s + ny * 0.002f, z0 = (cz - d / 2f) * s, z1 = (cz + d / 2f) * s;
        face(vc, ps, x0, y, z0, x1, y, z0, x1, y, z1, x0, y, z1, 0f, 0f, 1f, 1f, 0, ny, 0, light);
    }

    private static void face(VertexConsumer vc, PoseStack.Pose ps, float x0, float y0, float z0, float x1, float y1, float z1,
                             float x2, float y2, float z2, float x3, float y3, float z3, float u0, float v0, float u1, float v1,
                             float nx, float ny, float nz, int light) {
        Matrix4f m = ps.pose();
        Matrix3f n = ps.normal();
        vc.vertex(m, x0, y0, z0).color(1f, 1f, 1f, 1f).uv(u0, v0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, nx, ny, nz).endVertex();
        vc.vertex(m, x1, y1, z1).color(1f, 1f, 1f, 1f).uv(u1, v0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, nx, ny, nz).endVertex();
        vc.vertex(m, x2, y2, z2).color(1f, 1f, 1f, 1f).uv(u1, v1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, nx, ny, nz).endVertex();
        vc.vertex(m, x3, y3, z3).color(1f, 1f, 1f, 1f).uv(u0, v1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, nx, ny, nz).endVertex();
    }

    /** Test log: where the halves are. */
    public static void log() {
        for (Half h : HALVES)
            BGBlades.LOGGER.info("[autotest] torn half top={} pos={} landed={} rest={}", h.top, h.pos, h.landed, h.restTicks);
    }

    public static void clear() {
        HALVES.clear();
    }
}
