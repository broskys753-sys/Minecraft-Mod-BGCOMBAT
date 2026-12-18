package dev.bgblades.client.fx;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.bgblades.BGBlades;
import dev.bgblades.client.ClientFxJoints;
import dev.bgblades.client.animation.AnimationSystem;
import dev.bgblades.combat.CombatAction;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * Seiran's blue strikes (after the effects of the user's reference video), all drawn here:
 * <ul>
 * <li>the striking forearm lit up bright blue (haze, core, rings running down it, spiralling glints) and Kryos'
 * cold blue fire on the fists;</li>
 * <li>a burst at the fist (a white-hot star with cyan spikes) and rings inside rings of force flying out from it,
 * a ragged white spiked edge, speed lines, a blue haze (M1 1 right, M1 2 left);</li>
 * <li>the fist in the ground: rings flat on the ground, a burst, earth and dust thrown up, blue drops (M1 2);</li>
 * <li>the leg's path in the flip: a ribbon, cyan in the middle with a black edge, the heel's impact (M1 3);</li>
 * <li>the hook's ribbon, a ball of blue light with a ring at each blow of the flurry, and the last punch: a huge
 * burst, white ink crescents flung round him, a dark ring of torn air, blue glints rising after (M1 4);</li>
 * <li>his stance: a burst from the chest and a ring on the ground (transformation); faint blue glints at the fists.</li>
 * </ul>
 * The ticks are those of the clips (tools/efanim/anims_seiran.py) and of the hits (combat/SeiranM1.java).
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, value = Dist.CLIENT)
public final class SeiranFx {
    private static final ResourceLocation BURST = tex("sr_burst"), RING = tex("sr_ring"), ORB = tex("sr_orb"), SPARK = tex("sr_spark"),
            BAND = tex("sr_band"), BRUSH = tex("sr_brush"), SMOKE = tex("sr_smoke"), WAVE = tex("sr_wave"), FISTFACE = tex("sr_fistface"), COMET = tex("sr_comet"), COMET_HEAD = tex("sr_comet_head");
    private static final int FULL_BRIGHT = 0xF000F0;
    private static final boolean DEBUG = Boolean.getBoolean("bgblades.autotest");
    /** Cyan, and the light blue of the glints. */
    private static final float[] CYAN = {0.25f, 0.85f, 1f}, ICE = {0.55f, 0.85f, 1f}, WHITE = {1f, 1f, 1f}, DEEP = {0.15f, 0.45f, 1f}, VIOLET = {0.55f, 0.35f, 1f};

    private static ResourceLocation tex(String n) {
        return new ResourceLocation(BGBlades.MOD_ID, "textures/entity/" + n + ".png");
    }

    private SeiranFx() {}

    // ================================================================== what is going on
    /** entity id -> {action, start game time, last tick whose events were played}. */
    private static final Map<Integer, Object[]> ACTIVE = new HashMap<>();

    public static void onAction(LivingEntity e, CombatAction a) {
        ACTIVE.put(e.getId(), new Object[]{a, e.level().getGameTime(), -1});
        if (a == CombatAction.SR_M1_3) track(e, "Leg_R", new Vec3(0, -0.72, 0), 4, 11.5f, 0.65f);
        if (a == CombatAction.SR_M1_4) track(e, "Tool_R", Vec3.ZERO, 1.2f, 4.8f, 0.5f);
        // the limb that strikes lights up, bright blue, from just before the blow to just after
        switch (a) {
            case SR_M1_1 -> glow(e, true, false, 0.5f, 9f);
            case SR_DASH_PUNCH -> glow(e, true, false, 0.5f, 11f);
            case SR_M1_2 -> glow(e, false, false, 0.5f, 9f);
            case SR_M1_3 -> glow(e, true, true, 2f, 12f);
            case SR_M1_4 -> {
                glow(e, true, false, 0f, 22f);
                glow(e, false, false, 4.5f, 15f);
            }
            case SR_S1 -> {
                // the whole right arm blue for the gut punch, both for the barrage, the left leg for the kick
                // 0.62: right punch, left punch, the right leg for the spinning kick, the whole right arm for the finish
                glow(e, true, false, 3f, 14f, 1.6f);
                glow(e, false, false, 13f, 24f, 1.6f); // 0.63: the left hook lit like the right
                glow(e, true, true, 24f, 39f, 2f);
                glow(e, true, false, 40f, 56f, 2.2f);
                slowMo(e, dev.bgblades.combat.SrBarrageSystem.FIN - 3, dev.bgblades.combat.SrBarrageSystem.FIN + 3);
            }
            case SR_S1_MISS -> glow(e, true, false, 3f, 14f, 1.6f);
            case SR_S2 -> {
                // 0.63 (the 0.59 move): the whole right arm for the gut punch, both for the barrage, the right leg for the kick
                glow(e, true, false, 1f, 17f, 2f);
                glow(e, false, false, 16f, 82f, 1.4f);
                GLOWS.add(new Glow(e.getId(), true, false, now(0f), 17f, 82f, 1.4f));
                glow(e, true, true, 82f, 101f, 2f);
                slowMo(e, 4, 15);
                slowMo(e, 84, 96);
            }
            case SR_S2_MISS -> {
                glow(e, true, false, 1f, 17f, 2f);
                slowMo(e, 4, 15);
            }
            default -> {}
        }
    }

    // ================================================================== the barrage (ability 1): who, how long, the slow motion
    /** owner id -> target id. */
    private static final Map<Integer, Integer> BARRAGE_TARGET = new HashMap<>();
    /** id -> game time until which it is busy (the owner) / held in the air (the target). */
    private static final Map<Integer, Long> BUSY = new HashMap<>(), HELD = new HashMap<>();
    private static long cooldownUntil;
    /** {owner id, from, to} (game time): the slow-motion moments (the screen's anime lines). */
    private static final List<long[]> SLOW = new ArrayList<>();

    /** SrBarrageMsg: START (target), MISS, END. */
    public static void onBarrage(int owner, int phase, int cooldown, int target) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        long now = mc.level.getGameTime();
        boolean rush = phase >= dev.bgblades.combat.SrRushSystem.START;   // 0.63: ability 2, the 0.59 barrage
        if (mc.player != null && mc.player.getId() == owner) {
            if (rush) cooldown2Until = now + cooldown;
            else cooldownUntil = now + cooldown;
        }
        if (phase == dev.bgblades.combat.SrBarrageSystem.START || phase == dev.bgblades.combat.SrRushSystem.START) {
            BARRAGE_TARGET.put(owner, target);
            BUSY.put(owner, now + (rush ? dev.bgblades.combat.SrRushSystem.LEN : dev.bgblades.combat.SrBarrageSystem.LEN));
            HELD.put(target, now + (rush ? dev.bgblades.combat.SrRushSystem.KICK : dev.bgblades.combat.SrBarrageSystem.KICK));
            // 0.54: the view locked for the whole move - his on the target, the target's on him
            if (mc.player != null && (mc.player.getId() == owner || mc.player.getId() == target)) {
                net.minecraft.world.entity.Entity other = mc.level.getEntity(mc.player.getId() == owner ? target : owner);
                lockYaw = mc.player.getYRot();
                if (other != null) {
                    Vec3 d = other.position().subtract(mc.player.position());
                    lockYaw = (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90f;
                }
                lockPitch = mc.player.getXRot();
                viewLocked = true;
            }
        } else if (phase == dev.bgblades.combat.SrBarrageSystem.MISS || phase == dev.bgblades.combat.SrRushSystem.MISS) {
            BUSY.put(owner, now + dev.bgblades.combat.SrBarrageSystem.MISS_LEN);
        } else {
            BUSY.remove(owner);
            Integer t = BARRAGE_TARGET.remove(owner);
            if (t != null) HELD.remove(t);
        }
    }

    private static boolean viewLocked;
    private static float lockYaw, lockPitch;

    /** 0.54: while the barrage runs neither he nor his target can turn the view. */
    @SubscribeEvent
    public static void onRenderTick(net.minecraftforge.event.TickEvent.RenderTickEvent event) {
        lockView();
    }

    @SubscribeEvent
    public static void onClientTick(net.minecraftforge.event.TickEvent.ClientTickEvent event) {
        lockView();
    }

    private static void lockView() {
        if (!viewLocked) return;
        var p = Minecraft.getInstance().player;
        if (p == null || !(isBusy(p) || isHeld(p))) {
            viewLocked = false;
            return;
        }
        p.setYRot(lockYaw);
        p.yRotO = lockYaw;
        p.setXRot(lockPitch);
        p.xRotO = lockPitch;
        p.setYHeadRot(lockYaw);
        p.yHeadRotO = lockYaw;
        p.setYBodyRot(lockYaw);
        p.yBodyRotO = lockYaw;
    }

    /** 0.57: whether he is in an M1 or the dash punch right now (the fire on his fists burns only then). */
    private static boolean striking(LivingEntity e) {
        Object[] st = ACTIVE.get(e.getId());
        if (st == null) return false;
        CombatAction a = (CombatAction) st[0];
        if (!(dev.bgblades.combat.SeiranM1.is(a) || a == CombatAction.SR_DASH_PUNCH)) return false;
        long t = e.level().getGameTime() - (Long) st[1];
        int len = a == CombatAction.SR_DASH_PUNCH ? 16 : dev.bgblades.combat.SeiranM1.total(a);
        return t <= len + 3;
    }

    public static boolean isBusy(net.minecraft.world.entity.Entity e) {
        Long u = BUSY.get(e.getId());
        return u != null && e.level().getGameTime() < u;
    }

    public static boolean isHeld(net.minecraft.world.entity.Entity e) {
        Long u = HELD.get(e.getId());
        return u != null && e.level().getGameTime() < u;
    }

    private static long cooldown2Until;

    /** 0.63: ability 2's cooldown (the 0.59 barrage). */
    public static int cooldown2Left() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? 0 : (int) Math.max(0, cooldown2Until - mc.level.getGameTime());
    }

    public static int cooldownLeft() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? 0 : (int) Math.max(0, cooldownUntil - mc.level.getGameTime());
    }

    private static void slowMo(LivingEntity e, int from, int to) {
        long g = e.level().getGameTime();
        SLOW.add(new long[]{e.getId(), g + from, g + to});
    }

    private static LivingEntity barrageTarget(ClientLevel level, LivingEntity owner) {
        Integer id = BARRAGE_TARGET.get(owner.getId());
        return id != null && level.getEntity(id) instanceof LivingEntity le ? le : null;
    }

    /** The torso of the target (or where it would be, in front of him). */
    private static Vec3 chest(ClientLevel level, LivingEntity e) {
        LivingEntity t = barrageTarget(level, e);
        if (t != null) return t.position().add(0, t.getBbHeight() * 0.62, 0).subtract(fwd(e).scale(t.getBbWidth() * 0.4));
        return e.position().add(fwd(e).scale(1.25)).add(0, 1.15, 0);
    }

    /**
     * The air pushed away by a blow, anime style: white rings flung out across 'n', white crescents of wind round it,
     * straight streaks of air shot out along it.
     */
    private static void airBlast(ClientLevel level, Vec3 c, Vec3 n, float k) {
        RandomSource r = level.random;
        n = n.normalize();
        sprite(c, Vec3.ZERO, n, RING, true, 0.6f * k, 4.2f * k, 8, WHITE, 0.55f);
        sprite(c.add(n.scale(0.4)), n.scale(0.08), n, RING, true, 0.4f * k, 3.0f * k, 7, WHITE, 0.4f);
        Vec3 x = Math.abs(n.y) < 0.9 ? n.cross(new Vec3(0, 1, 0)).normalize() : n.cross(new Vec3(1, 0, 0)).normalize();
        Vec3 y = n.cross(x).normalize();
        for (int i = 0; i < 3; i++)
            crescent(c.add(n.scale(0.2 * i)), x, y, 0.8f * k, (2.2f + 0.6f * i) * k, (float) (r.nextDouble() * 6.28), 2.2f + r.nextFloat(), 0.16f * k, 7 + i, i * 0.7f);
        for (int i = 0; i < 18 * k; i++) {
            double a = r.nextDouble() * Math.PI * 2;
            Vec3 out = x.scale(Math.cos(a)).add(y.scale(Math.sin(a)));
            Vec3 d = out.scale(0.8).add(n.scale(0.6)).normalize();
            STREAKS.add(new Streak(c.add(out.scale(0.3)), d, (float) (0.6 + r.nextDouble() * 0.6) * k, 0.8f + r.nextFloat(), 0.04f + r.nextFloat() * 0.04f,
                    now(0f) + r.nextFloat(), 5 + r.nextInt(3), WHITE));
        }
    }

    /** Wind spiralling in round him while he gathers himself (the slow-motion moments). */
    private static void windIn(ClientLevel level, LivingEntity e) {
        RandomSource r = level.random;
        Vec3 c = e.position().add(0, 0.9 + r.nextDouble() * 0.6, 0);
        Vec3 up = new Vec3(0, 1, 0);
        crescent(c, new Vec3(1, 0, 0), new Vec3(0, 0, 1), 1.9f, 1.1f, (float) (r.nextDouble() * 6.28), 2.4f, 0.1f, 6, 0f);
        for (int i = 0; i < 3; i++) {
            double a = r.nextDouble() * Math.PI * 2;
            Vec3 out = new Vec3(Math.cos(a), r.nextGaussian() * 0.3, Math.sin(a)).normalize();
            STREAKS.add(new Streak(c.add(out.scale(2.6)), out.scale(-1), 0.35f, 0.9f, 0.035f, now(0f), 6, r.nextBoolean() ? WHITE : ICE));
        }
    }

    /** Every client tick for a Seiran in his stance (BladeClient): the events of what he is doing, the glints. */
    public static void tickFx(ClientLevel level, LivingEntity e, boolean on, int sinceToggle) {
        RandomSource r = level.random;
        if (on && sinceToggle > 9) {
            // the cold blue fire burning on his fists (Kryos' flames), stronger on the arm that strikes
            for (boolean right : new boolean[]{true, false}) {
                Vec3 p = limb(e, right ? 1 : 3, 1f);
                if (p == null) continue;
                float g = glowNow(e, right, false);
                // 0.57: the blue fire on his fists only while he strikes (an M1, the dash punch) or an arm is lit
                if (!striking(e) && g < 0.05f) continue;
                PhotonFx.coldFlame(p, 0.75f + 0.9f * g);
                if (g > 0.3f) {
                    Vec3 el = limb(e, right ? 0 : 2, 1f);
                    if (el != null) {
                        for (double u : new double[]{0.25, 0.55, 0.85}) PhotonFx.coldFlame(el.add(p.subtract(el).scale(u)), 0.9f * g);
                        // sparks thrown off the lit forearm
                        for (int i = 0; i < 2; i++) {
                            Vec3 q = el.add(p.subtract(el).scale(r.nextDouble()));
                            sprite(q, sph(r, 0.06).add(0, 0.02, 0), null, SPARK, true, 0.13f, 0.02f, 7 + r.nextInt(5), r.nextBoolean() ? CYAN : WHITE, 1f);
                        }
                    }
                }
                if (e.tickCount % 4 == 0 && r.nextFloat() < 0.5f)
                    sprite(p.add(sph(r, 0.12)), new Vec3(0, 0.025, 0), null, SPARK, true, 0.12f, 0.02f, 10, ICE, 0.9f);
            }
            for (boolean right : new boolean[]{true, false}) {
                float gl = glowNow(e, right, true);
                if (gl > 0.3f) {
                    Vec3 foot = limb(e, right ? 5 : 7, 1f);
                    if (foot != null) PhotonFx.coldFlame(foot, 1.1f * gl);
                }
            }
        }
        Object[] st = ACTIVE.get(e.getId());
        if (st == null) return;
        CombatAction a = (CombatAction) st[0];
        int t = (int) (level.getGameTime() - (Long) st[1]);
        int done = (Integer) st[2];
        if (t > 120 || (t > 1 && AnimationSystem.current(e) != a)) {
            ACTIVE.remove(e.getId());
            return;
        }
        for (int k = done + 1; k <= t; k++) event(level, e, a, k);
        st[2] = t;
    }

    private static Vec3 fwd(LivingEntity e) {
        float yaw = e.getYRot() * Mth.DEG_TO_RAD;
        return new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw));
    }

    private static Vec3 fist(LivingEntity e, boolean right, double ahead) {
        Vec3 f = fwd(e);
        Vec3 p = limb(e, right ? 1 : 3, 1f);
        if (p == null) p = e.position().add(f.scale(0.9)).add(0, 1.35, 0);
        return p.add(f.scale(ahead));
    }

    private static void event(ClientLevel level, LivingEntity e, CombatAction a, int t) {
        RandomSource r = level.random;
        Vec3 f = fwd(e), feet = e.position();
        switch (a) {
            case SR_TRANSFORM -> {
                if (t == 9) {
                    Vec3 chest = feet.add(0, 1.3, 0);
                    sprite(chest, Vec3.ZERO, null, BURST, true, 0.6f, 3.0f, 7, CYAN, 1f);
                    sprite(chest, Vec3.ZERO, null, BURST, true, 0.3f, 1.4f, 4, WHITE, 1f);
                    sprite(feet.add(0, 0.06, 0), Vec3.ZERO, new Vec3(0, 1, 0), RING, true, 0.6f, 4.5f, 10, CYAN, 1f);
                    glints(r, chest, 24, 0.9, 0.12);
                    sound(level, chest, SoundEvents.AMETHYST_BLOCK_RESONATE, 1.0f, 0.6f);
                    sound(level, chest, SoundEvents.GENERIC_EXPLODE, 0.35f, 1.6f);
                }
            }
            case SR_DASH_PUNCH -> {
                // 0.57: the forward dash ending in a straight right into whoever it ran into
                if (t == 1) sound(level, feet, SoundEvents.PLAYER_ATTACK_SWEEP, 0.6f, 1.4f);
                if (t == 5) {
                    punchBlast(level, e, fist(e, true, 0.35), f, 1.1f);
                    airBlast(level, fist(e, true, 0.6), f, 0.9f);
                }
            }
            case SR_M1_1 -> {
                if (t == 5) punchBlast(level, e, fist(e, true, 0.35), f, 1.0f);
                if (t == 2) sound(level, feet, SoundEvents.PLAYER_ATTACK_SWEEP, 0.5f, 1.6f);
            }
            case SR_M1_2 -> {
                if (t == 5) punchBlast(level, e, fist(e, false, 0.35), f, 1.0f);
                if (t == 2) sound(level, feet, SoundEvents.PLAYER_ATTACK_SWEEP, 0.5f, 1.7f);
            }
            case SR_M1_3 -> {
                if (t == 4) sound(level, feet, SoundEvents.PLAYER_ATTACK_SWEEP, 0.7f, 0.9f);
                if (t == 10) groundSmash(level, e, feet.add(f.scale(1.5)), 0.8f);
            }
            case SR_M1_4 -> {
                if (t == 2) sound(level, feet, SoundEvents.PLAYER_ATTACK_SWEEP, 0.7f, 1.2f);
                if (t == 4) {
                    Vec3 p = fist(e, true, 0.1);
                    sprite(p, Vec3.ZERO, null, BURST, true, 0.3f, 1.2f, 4, CYAN, 0.9f);
                    sound(level, p, SoundEvents.PLAYER_ATTACK_STRONG, 0.8f, 1.2f);
                }
                // the flurry (6, 7.5, 9, 10.5, 12, 13.5): a ball of blue light where each blow lands
                int[] at = {7, 9, 10, 12, 13, 15};
                for (int i = 0; i < at.length; i++) {
                    if (t != at[i]) continue;
                    boolean right = i % 2 == 0;
                    Vec3 p = fist(e, right, 0.3).add(sph(r, 0.15));
                    sprite(p, Vec3.ZERO, null, ORB, true, 0.25f, 1.15f, 7, CYAN, 1f);
                    sprite(p, Vec3.ZERO, f, RING, true, 0.3f, 1.5f, 6, CYAN, 0.8f);
                    sprite(p, Vec3.ZERO, null, BURST, true, 0.15f, 0.7f, 3, WHITE, 0.8f);
                    glints(r, p, 5, 0.25, 0.08);
                    sound(level, p, SoundEvents.PLAYER_ATTACK_KNOCKBACK, 0.7f, 1.3f + 0.1f * i);
                    sound(level, p, SoundEvents.AMETHYST_BLOCK_HIT, 0.6f, 1.4f);
                }
                if (t == 17) {
                    Vec3 p = fist(e, true, 0.4);
                    punchBlast(level, e, p, f, 1.6f);
                    // white ink crescents flung round him (in the plane across his front) and a dark ring of torn air
                    Vec3 c = feet.add(0, 1.2, 0).add(f.scale(0.6));
                    Vec3 x = new Vec3(-f.z, 0, f.x), y = new Vec3(0, 1, 0);
                    crescent(c, x, y, 1.6f, 3.4f, 0.4f, 4.4f, 0.42f, 10, 0f);
                    crescent(c, x, y, 2.0f, 4.1f, 2.4f, 4.0f, 0.36f, 11, 1.2f);
                    crescent(c, x, y, 1.3f, 2.6f, 4.3f, 3.6f, 0.28f, 9, 2.2f);
                    sprite(p.add(f.scale(0.5)), Vec3.ZERO, f, SMOKE, false, 0.8f, 3.6f, 12, new float[]{0.05f, 0.06f, 0.1f}, 0.75f);
                    DustFx.burst(level, feet.add(f.scale(1.2)).add(0, 0.3, 0), f, groundAt(level, feet), 14);
                    sound(level, p, SoundEvents.GENERIC_EXPLODE, 0.7f, 1.4f);
                }
                if (t >= 18 && t <= 28 && t % 2 == 0) {
                    // blue glints drifting up round him after the last blow
                    for (int i = 0; i < 5; i++) {
                        Vec3 p = feet.add(sph(r, 0.7)).add(0, 0.6 + r.nextDouble() * 1.2, 0);
                        sprite(p, new Vec3(r.nextGaussian() * 0.01, 0.03 + r.nextDouble() * 0.04, r.nextGaussian() * 0.01), null, SPARK, true,
                                0.14f, 0.04f, 14 + r.nextInt(8), r.nextBoolean() ? DEEP : ICE, 1f);
                    }
                }
            }
            case SR_S1, SR_S1_MISS -> barrageEvent(level, e, a == CombatAction.SR_S1_MISS, t);
            case SR_S2, SR_S2_MISS -> rushEvent(level, e, a == CombatAction.SR_S2_MISS, t);
            default -> {}
        }
    }

    /** The barrage's moments (ticks = SrBarrageSystem). */
    private static void barrageEvent(ClientLevel level, LivingEntity e, boolean miss, int t) {
        RandomSource r = level.random;
        Vec3 f = fwd(e), feet = e.position();
        Vec3 c = chest(level, e);
        if (!miss && t >= dev.bgblades.combat.SrBarrageSystem.FIN - 6 && t < dev.bgblades.combat.SrBarrageSystem.FIN) windIn(level, e);
        if (t == 3) sound(level, feet, SoundEvents.PLAYER_ATTACK_SWEEP, 0.7f, 0.6f);
        if (t == dev.bgblades.combat.SrBarrageSystem.IMPACT) {
            // the gut punch: the biggest blast, the air flung away behind the target
            Vec3 p = miss ? fist(e, true, 0.4) : c;
            punchBlast(level, e, p, f, 1.05f);
            airBlast(level, p.add(f.scale(0.4)), f, 1.0f);
            sprite(p, Vec3.ZERO, f, SMOKE, false, 0.6f, 3.0f, 10, new float[]{0.05f, 0.06f, 0.1f}, 0.6f);
            sound(level, p, SoundEvents.GENERIC_EXPLODE, 0.6f, 1.2f);
            sound(level, p, SoundEvents.ANVIL_LAND, 0.25f, 1.8f);
        }
        if (miss) return;
        Integer tid = BARRAGE_TARGET.get(e.getId());
        // 0.60: the comet barrage - a comet thrown every 2 ticks from the hook to the kick, each round him in a
        // different plane, landing on a different spot of the target
        // 0.62: one comet per blow, thrown so it lands with it - not on the fist but a little off it (above, to the
        // side), each round him a different way: over the top, from below, a flat ring for the spinning kick, a wide
        // sweep out to his right for the finish
        if (tid != null) {
            int P1 = dev.bgblades.combat.SrBarrageSystem.P1, P2 = dev.bgblades.combat.SrBarrageSystem.P2,
                    SP = dev.bgblades.combat.SrBarrageSystem.SPIN, FN = dev.bgblades.combat.SrBarrageSystem.FIN;
            // 0.63: in time with the blows - each thrown as the arm (or leg) starts and landing with it - and smaller;
            // the left hook's the right hook's mirrored
            if (t == P1 - 4) COMETS.add(new Comet(e.getId(), tid, new Vec3(-1, 0.2, 0.1), new Vec3(0.45, 1.7, 0.3), now(0f), 4f, 0.6f, 200f, 0.1f));
            if (t == P2 - 4) COMETS.add(new Comet(e.getId(), tid, new Vec3(1, 0.2, 0.1), new Vec3(-0.45, 1.7, 0.3), now(0f), 4f, 0.6f, 200f, 0.1f));
            if (t == SP - 6) COMETS.add(new Comet(e.getId(), tid, new Vec3(0.05, 1, 0.1), new Vec3(0.25, 1.9, 0.3), now(0f), 6f, 0.8f, 320f, 0.5f));
            if (t == FN - 6) COMETS.add(new Comet(e.getId(), tid, new Vec3(0.1, -1, 0.15), new Vec3(0.5, 1.35, 0.3), now(0f), 6f, 1.0f, 230f, 0.0f));
            if (t == P2) {   // 0.63: the same as the first hook
                punchBlast(level, e, c, f, 1.05f);
                airBlast(level, c.add(f.scale(0.4)), f, 1.0f);
                sprite(c, Vec3.ZERO, f, SMOKE, false, 0.6f, 3.0f, 10, new float[]{0.05f, 0.06f, 0.1f}, 0.6f);
                sound(level, c, SoundEvents.GENERIC_EXPLODE, 0.6f, 1.2f);
                sound(level, c, SoundEvents.ANVIL_LAND, 0.25f, 1.8f);
            }
            if (t == SP) punchBlast(level, e, c.add(0, 0.4, 0), f, 1.2f);
        }
        cometTick(level, e, t);
        // blue fire round his feet and the target's for the whole move
        if (t % 2 == 0) {
            PhotonFx.blueFire(feet.add(sph(r, 0.8)).multiply(1, 0, 1).add(0, feet.y + 0.05, 0), 0.9f + r.nextFloat() * 0.6f);
            if (tid != null && level.getEntity(tid) instanceof LivingEntity tg && t < dev.bgblades.combat.SrBarrageSystem.KICK)
                PhotonFx.blueFire(tg.position().add(sph(r, 0.7)).multiply(1, 0, 1).add(0, tg.getY() + 0.05, 0), 0.8f + r.nextFloat() * 0.5f);
        }
        if (t == dev.bgblades.combat.SrBarrageSystem.FIN - 6) sound(level, feet, SoundEvents.WARDEN_SONIC_CHARGE, 0.5f, 1.6f);
        if (t == dev.bgblades.combat.SrBarrageSystem.KICK) {
            // the finish (0.62: the right swung out from the chest): the target thrown straight away in front of him
            Vec3 d = f;
            punchBlast(level, e, c, d, 1.6f);
            airBlast(level, c.add(d.scale(0.5)), d, 1.7f);
            Vec3 x = new Vec3(0, 1, 0), y = d.cross(x).normalize();
            crescent(c, y, x, 1.4f, 3.6f, 0.4f, 4.2f, 0.4f, 10, 0f);
            crescent(c, y, x, 1.9f, 4.3f, 2.6f, 3.8f, 0.32f, 11, 1.2f);
            DustFx.burst(level, feet.add(d.scale(1.5)).add(0, 0.3, 0), d, groundAt(level, feet), 16);
            sound(level, c, SoundEvents.GENERIC_EXPLODE, 0.9f, 1.0f);
            sound(level, c, SoundEvents.PLAYER_ATTACK_STRONG, 1.0f, 0.6f);
        }
        if (t > dev.bgblades.combat.SrBarrageSystem.FIN && t <= dev.bgblades.combat.SrBarrageSystem.FIN + 12 && t % 2 == 1) {
            for (int i = 0; i < 4; i++) {
                Vec3 p = feet.add(sph(r, 0.7)).add(0, 0.5 + r.nextDouble() * 1.3, 0);
                sprite(p, new Vec3(r.nextGaussian() * 0.01, 0.03 + r.nextDouble() * 0.04, r.nextGaussian() * 0.01), null, SPARK, true,
                        0.14f, 0.04f, 14 + r.nextInt(8), r.nextBoolean() ? DEEP : ICE, 1f);
            }
        }
    }

    /** 0.63: ability 2 - the 0.59 barrage brought back (ticks = SrRushSystem), its effects as they were. */
    private static void rushEvent(ClientLevel level, LivingEntity e, boolean miss, int t) {
        RandomSource r = level.random;
        Vec3 f = fwd(e), feet = e.position();
        Vec3 c = chest(level, e);
        if ((t >= 4 && t <= 11) || (!miss && t >= 84 && t <= 95)) windIn(level, e);
        if (t == 3) sound(level, feet, SoundEvents.PLAYER_ATTACK_SWEEP, 0.7f, 0.6f);
        if (t == dev.bgblades.combat.SrRushSystem.IMPACT) {
            // the gut punch: the biggest blast, the air flung away behind the target
            Vec3 p = miss ? fist(e, true, 0.4) : c;
            punchBlast(level, e, p, f, 1.35f);
            airBlast(level, p.add(f.scale(0.4)), f, 1.3f);
            sprite(p, Vec3.ZERO, f, SMOKE, false, 0.6f, 3.0f, 10, new float[]{0.05f, 0.06f, 0.1f}, 0.6f);
            sound(level, p, SoundEvents.GENERIC_EXPLODE, 0.6f, 1.2f);
            sound(level, p, SoundEvents.ANVIL_LAND, 0.25f, 1.8f);
        }
        if (miss) return;
        // 0.58: a fist every 1.5 ticks: two blows land in every three ticks
        if (t > dev.bgblades.combat.SrRushSystem.RUSH0 && t < dev.bgblades.combat.SrRushSystem.RUSH1
                && (t - dev.bgblades.combat.SrRushSystem.RUSH0 - 1) % 3 != 2) {
            // the barrage, copied from the user's video (its white turned blue): a fist every tick, each landing
            // with a flash, broken rings and swirling arcs wrapped round the target's body, thin spikes of light
            // shot out of it, and now and then a wide ring of force on the ground
            boolean right = t % 2 == 0;
            Vec3 side = new Vec3(-f.z, 0, f.x), up = new Vec3(0, 1, 0);
            // 0.53: anywhere on the torso and a little past its edges, never twice in the same place
            Vec3 p = c.add(side.scale((r.nextFloat() * 2 - 1) * 0.6)).add(0, (r.nextFloat() * 2 - 1) * 0.5, 0).add(f.scale(r.nextGaussian() * 0.08));
            Vec3 body = p.add(f.scale(0.3)); // round the spot just hit
            // 0.59: the wall of energy arms - two new ones every tick out of his chest and shoulders, fanned above,
            // below and to both sides, each driving a fist of light into a different spot on the target
            Integer tid = BARRAGE_TARGET.get(e.getId());
            if (tid != null) {
                for (int i = 0; i < 2; i++) {
                    boolean rs = (t + i) % 2 == 0;
                    Vec3 off = new Vec3((rs ? 1 : -1) * (0.4 + r.nextFloat() * 0.6), 0.8 + r.nextFloat() * 1.3, -0.15 + r.nextFloat() * 0.2);
                    Vec3 hit = new Vec3((r.nextFloat() * 2 - 1) * 0.5, 0.75 + r.nextFloat() * 0.85, 0.25);
                    EARMS.add(new EArm(e.getId(), tid, off, hit, now(0f) + i * 0.5f, 4.5f, 0.42f + r.nextFloat() * 0.08f));
                }
            }
            sprite(p, Vec3.ZERO, null, BURST, true, 0.3f, 1.0f, 3, WHITE, 0.5f);
            sprite(p, Vec3.ZERO, null, BURST, true, 0.4f, 1.4f, 4, CYAN, 0.6f);
            sprite(p, Vec3.ZERO, null, ORB, true, 0.3f, 1.0f, 5, ICE, 0.8f);
            // broken rings/arcs around the body, each in its own tilted plane, spinning open
            for (int i = 0; i < 2; i++) {
                Vec3 n = sph(r, 1).normalize();
                Vec3 x = n.cross(up).lengthSqr() < 1e-3 ? side : n.cross(up).normalize();
                Vec3 y = n.cross(x).normalize();
                float rad = 0.6f + r.nextFloat() * 0.6f;
                crescent(body.add(sph(r, 0.2)), x, y, rad, rad + 0.5f + r.nextFloat() * 0.5f, r.nextFloat() * 6.283f, 1.4f + r.nextFloat() * 2.2f,
                        0.06f + r.nextFloat() * 0.08f, 5 + r.nextInt(3), r.nextFloat() * 0.6f, r.nextFloat() < 0.3f ? ICE : BARRAGE_ARC);
            }
            if (t % 3 == 0) sprite(body, Vec3.ZERO, sph(r, 1), RING, true, 0.6f, 2.6f, 5, CYAN, 0.75f);
            // the spikes: thin, long, fast, straight out of the impact
            for (int i = 0; i < 3; i++) {
                Vec3 d = f.scale(0.6).add(sph(r, 1)).normalize();
                STREAKS.add(new Streak(p, d, 0.9f + r.nextFloat() * 0.6f, 0.9f + r.nextFloat() * 0.9f, 0.025f + r.nextFloat() * 0.025f, now(0f), 3 + r.nextInt(2),
                        r.nextFloat() < 0.5f ? CYAN : ICE));
            }
            glints(r, p, 4, 0.3, 0.14);
            if (t % 12 == 7) {
                sprite(new Vec3(body.x, e.getY() + 0.06, body.z), Vec3.ZERO, up, RING, true, 0.8f, 6.0f, 10, CYAN, 0.7f);
                sprite(body, Vec3.ZERO, f, RING, true, 1.0f, 4.2f, 7, WHITE, 0.5f);
            }
            if (t % 4 == 1) PhotonFx.coldFlame(p, 1.0f);
            if (t % 2 == 1) sound(level, p, SoundEvents.PLAYER_ATTACK_KNOCKBACK, 0.5f, 1.1f + r.nextFloat() * 0.6f);
            if (t % 4 == 1) sound(level, p, SoundEvents.AMETHYST_BLOCK_HIT, 0.5f, 1.2f + r.nextFloat() * 0.4f);
        }
        if (t == 84) sound(level, feet, SoundEvents.WARDEN_SONIC_CHARGE, 0.5f, 1.6f);
        if (t == dev.bgblades.combat.SrRushSystem.KICK) {
            // the kick: the target thrown away to his left - the air flung that way, a huge blast
            Vec3 left = new Vec3(f.z, 0, -f.x);
            Vec3 d = left.scale(0.85).add(f.scale(0.35)).normalize();
            punchBlast(level, e, c, d, 1.6f);
            airBlast(level, c.add(d.scale(0.5)), d, 1.7f);
            Vec3 x = new Vec3(0, 1, 0), y = d.cross(x).normalize();
            crescent(c, y, x, 1.4f, 3.6f, 0.4f, 4.2f, 0.4f, 10, 0f);
            crescent(c, y, x, 1.9f, 4.3f, 2.6f, 3.8f, 0.32f, 11, 1.2f);
            DustFx.burst(level, feet.add(d.scale(1.5)).add(0, 0.3, 0), d, groundAt(level, feet), 16);
            sound(level, c, SoundEvents.GENERIC_EXPLODE, 0.9f, 1.0f);
            sound(level, c, SoundEvents.PLAYER_ATTACK_STRONG, 1.0f, 0.6f);
        }
        if (t >= 97 && t <= 108 && t % 2 == 1) {
            for (int i = 0; i < 4; i++) {
                Vec3 p = feet.add(sph(r, 0.7)).add(0, 0.5 + r.nextDouble() * 1.3, 0);
                sprite(p, new Vec3(r.nextGaussian() * 0.01, 0.03 + r.nextDouble() * 0.04, r.nextGaussian() * 0.01), null, SPARK, true,
                        0.14f, 0.04f, 14 + r.nextInt(8), r.nextBoolean() ? DEEP : ICE, 1f);
            }
        }
    }

    /** A blow of his landing on something at 'at' (BladeFx.landed): a small blue burst and a thud. */
    public static void landed(ClientLevel level, net.minecraft.world.entity.Entity attacker, Vec3 at, CombatAction a, int window) {
        RandomSource r = level.random;
        sprite(at, Vec3.ZERO, null, BURST, true, 0.3f, 1.3f, 4, CYAN, 0.9f);
        sprite(at, Vec3.ZERO, null, BURST, true, 0.15f, 0.6f, 3, WHITE, 0.9f);
        glints(r, at, 6, 0.3, 0.09);
        sound(level, at, SoundEvents.PLAYER_ATTACK_STRONG, 0.8f, 0.9f + 0.1f * r.nextFloat());
        sound(level, at, SoundEvents.ZOMBIE_ATTACK_WOODEN_DOOR, 0.25f, 1.6f);
    }

    /** A punch's blast at p going along f: the burst, rings inside rings of force, the white spiked edge, glints. */
    private static void punchBlast(ClientLevel level, LivingEntity e, Vec3 p, Vec3 f, float k) {
        RandomSource r = level.random;
        energyWave(level, e, p, f, k);
        // speed lines shot forward out of the blow, the cold fire bursting off the fist, a lingering blue haze,
        // a ripple along the ground under it
        Vec3 side = new Vec3(-f.z, 0, f.x), up = new Vec3(0, 1, 0);
        for (int i = 0; i < 14 * k; i++) {
            Vec3 d = f.add(side.scale(r.nextGaussian() * 0.35)).add(up.scale(r.nextGaussian() * 0.3)).normalize();
            STREAKS.add(new Streak(p.add(sph(r, 0.25)), d, (float) (0.5 + r.nextDouble() * 0.6) * k, 0.6f + r.nextFloat() * 0.8f, 0.05f + r.nextFloat() * 0.05f,
                    now(0f) + r.nextFloat() * 1.5f, 5 + r.nextInt(3), r.nextFloat() < 0.35f ? WHITE : CYAN));
        }
        for (int i = 0; i < 3; i++) PhotonFx.coldFlame(p.add(f.scale(0.3 * i)), 1.5f * k);
        sprite(p.add(f.scale(0.6)), f.scale(0.03), null, ORB, true, 1.2f * k, 2.6f * k, 14, DEEP, 0.35f);
        sprite(new Vec3(p.x, e.getY() + 0.05, p.z).add(f.scale(0.5)), Vec3.ZERO, up, RING, true, 0.3f * k, 2.4f * k, 9, CYAN, 0.6f);
        sprite(p, Vec3.ZERO, null, BURST, true, 0.5f * k, 2.8f * k, 6, CYAN, 1f);
        sprite(p, Vec3.ZERO, null, BURST, true, 0.3f * k, 1.5f * k, 4, WHITE, 1f);
        Vec3 c = p.add(f.scale(0.4));
        ring(c, f, 0.4f * k, 2.4f * k, 9, 0);
        ring(c.add(f.scale(0.2)), f, 0.3f * k, 1.7f * k, 8, 1.2f);
        ring(c.subtract(f.scale(0.2)), f, 0.6f * k, 3.0f * k, 10, 2.4f);
        sprite(c, Vec3.ZERO, f, BURST, true, 1.2f * k, 3.8f * k, 7, WHITE, 0.55f);
        glints(level.random, p, (int) (14 * k), 0.6 * k, 0.1);
        sound(level, p, SoundEvents.PLAYER_ATTACK_STRONG, 1.0f, 0.8f);
        sound(level, p, SoundEvents.AMETHYST_BLOCK_BREAK, 0.9f, 0.6f);
        sound(level, p, SoundEvents.GENERIC_EXPLODE, 0.35f * k, 1.7f);
    }

    /**
     * 0.57: the energy wave of a blow, as in the user's image: big rings of blue light facing along the blow, one
     * inside the other with watery swirls streaming round, a white rim, the air behind bent (Distortion), white gusts
     * of wind curling round the sides, dust and stones kicked up off the ground.
     */
    private static void energyWave(ClientLevel level, LivingEntity e, Vec3 p, Vec3 f, float k) {
        RandomSource r = level.random;
        Vec3 c = p.add(f.scale(0.5));
        sprite(c, f.scale(0.02), f, WAVE, true, 1.4f * k, 4.2f * k, 11, CYAN, 1f);
        sprite(c.add(f.scale(0.15)), f.scale(0.03), f, WAVE, true, 1.0f * k, 3.0f * k, 10, ICE, 0.85f);
        sprite(c.subtract(f.scale(0.1)), f.scale(0.01), f, WAVE, true, 1.8f * k, 5.0f * k, 13, DEEP, 0.65f);
        sprite(c, Vec3.ZERO, f, RING, true, 1.2f * k, 4.6f * k, 7, WHITE, 0.55f);
        Distortion.add(c, f, 1.6f * k, 5.4f * k, now(0f), 14, 1f);
        // the white gusts curling round its sides
        Vec3 up = new Vec3(0, 1, 0), side = new Vec3(-f.z, 0, f.x);
        for (int i = 0; i < 4; i++) {
            Vec3 x = side.scale(i % 2 == 0 ? 1 : -1), y = up.add(f.scale(-0.4)).normalize();
            float a0 = (float) (r.nextFloat() * 0.6 - 0.3 + (i < 2 ? -0.9 : 0.6));
            crescent(c.subtract(f.scale(0.4 + 0.3 * r.nextFloat())), x, y, 1.6f * k, 2.4f * k, a0, 1.3f + r.nextFloat() * 0.6f,
                    0.28f + r.nextFloat() * 0.15f, 9 + r.nextInt(3), r.nextFloat() * 1.5f, WHITE);
        }
        for (int i = 0; i < 6; i++) {
            Vec3 d = f.scale(-0.3).add(sph(r, 1)).normalize();
            STREAKS.add(new Streak(c.add(d.scale(1.3 * k)), d, 0.4f, 0.9f + r.nextFloat(), 0.08f, now(0f) + r.nextFloat() * 2f, 6, WHITE));
        }
        // flecks of light in the swirl
        for (int i = 0; i < 12 * k; i++) {
            Vec3 q = c.add(side.scale(r.nextGaussian() * 0.9 * k)).add(0, r.nextGaussian() * 0.9 * k, 0);
            sprite(q, sph(r, 0.05), null, SPARK, true, 0.12f, 0.03f, 8 + r.nextInt(6), r.nextBoolean() ? ICE : WHITE, 1f);
        }
        // dust and stones off the ground
        BlockState under = groundAt(level, e.position());
        Vec3 ground = new Vec3(c.x, e.getY() + 0.1, c.z);
        DustFx.burst(level, ground, f.add(0, 0.4, 0).normalize(), under, (int) (10 * k));
        if (!under.isAir()) {
            BlockParticleOption bits = new BlockParticleOption(ParticleTypes.BLOCK, under);
            for (int i = 0; i < 14 * k; i++) {
                Vec3 v = f.scale(0.15 + r.nextDouble() * 0.2).add(sph(r, 0.15)).add(0, 0.2 + r.nextDouble() * 0.25, 0);
                level.addParticle(bits, ground.x + r.nextGaussian() * 0.6, ground.y, ground.z + r.nextGaussian() * 0.6, v.x, v.y, v.z);
            }
        }
    }

    /** A blow into the ground at g: rings flat on it, a burst, earth and dust thrown up, blue drops. */
    private static void groundSmash(ClientLevel level, LivingEntity e, Vec3 g, float k) {
        RandomSource r = level.random;
        Vec3 ground = new Vec3(g.x, e.getY() + 0.05, g.z);
        sprite(ground, Vec3.ZERO, new Vec3(0, 1, 0), RING, true, 0.3f * k, 3.0f * k, 10, CYAN, 1f);
        sprite(ground.add(0, 0.02, 0), Vec3.ZERO, new Vec3(0, 1, 0), RING, true, 0.2f * k, 1.8f * k, 7, CYAN, 0.8f);
        sprite(ground.add(0, 0.35, 0), Vec3.ZERO, null, BURST, true, 0.4f * k, 2.2f * k, 5, CYAN, 1f);
        sprite(ground.add(0, 0.3, 0), Vec3.ZERO, null, BURST, true, 0.2f * k, 1.0f * k, 3, WHITE, 1f);
        BlockState under = groundAt(level, e.position());
        DustFx.burst(level, ground.add(0, 0.3, 0), new Vec3(0, 1, 0), under, (int) (16 * k));
        if (!under.isAir()) {
            BlockParticleOption bits = new BlockParticleOption(ParticleTypes.BLOCK, under);
            for (int i = 0; i < 26 * k; i++) {
                Vec3 v = sph(r, 0.25).add(0, 0.25 + r.nextDouble() * 0.35, 0);
                level.addParticle(bits, ground.x + r.nextGaussian() * 0.4, ground.y + 0.1, ground.z + r.nextGaussian() * 0.4, v.x, v.y, v.z);
            }
        }
        for (int i = 0; i < 14 * k; i++) {
            Vec3 v = sph(r, 0.1).add(0, 0.12 + r.nextDouble() * 0.16, 0);
            sprite(ground.add(sph(r, 0.4)).add(0, 0.2, 0), v, null, SPARK, true, 0.16f, 0.04f, 12 + r.nextInt(6), r.nextBoolean() ? CYAN : ICE, 1f, 0.012f);
        }
        sound(level, ground, SoundEvents.GENERIC_EXPLODE, 0.55f * k, 1.3f);
        sound(level, ground, SoundEvents.AMETHYST_BLOCK_BREAK, 0.8f, 0.7f);
    }

    private static BlockState groundAt(ClientLevel level, Vec3 feet) {
        return level.getBlockState(BlockPos.containing(feet.x, feet.y - 0.2, feet.z));
    }

    private static void glints(RandomSource r, Vec3 at, int n, double spread, double speed) {
        for (int i = 0; i < n; i++) {
            Vec3 v = sph(r, speed);
            sprite(at.add(sph(r, spread * 0.3)), v, null, SPARK, true, 0.16f, 0.03f, 10 + r.nextInt(8), r.nextBoolean() ? CYAN : ICE, 1f);
        }
    }

    private static Vec3 sph(RandomSource r, double s) {
        return new Vec3(r.nextGaussian(), r.nextGaussian(), r.nextGaussian()).normalize().scale(s * (0.4 + 0.6 * r.nextDouble()));
    }

    private static void sound(ClientLevel level, Vec3 at, SoundEvent s, float vol, float pitch) {
        level.playLocalSound(at.x, at.y, at.z, s, SoundSource.PLAYERS, vol, pitch, false);
    }

    // ================================================================== the pieces
    /** A picture (billboard when normal is null, else lying across 'normal'), growing s0 -> s1, fading. */
    private record Sprite(Vec3 pos, Vec3 vel, Vec3 normal, ResourceLocation tex, boolean add, float s0, float s1, float born, float life,
                          float[] col, float alpha, float gravity, float spin, float spinRate) {}

    /** A speed line: shot from pos along dir at 'speed' blocks a tick, 'length' long. */
    private record Streak(Vec3 pos, Vec3 dir, float speed, float length, float width, float born, float life, float[] col) {}

    /** A limb lit up: elbow -> fist (or knee -> foot), from 'from' to 'to' ticks after 'start'. */
    private record Glow(int id, boolean right, boolean leg, float start, float from, float to, float power) {}

    private static final List<Streak> STREAKS = new ArrayList<>();
    /** entity id -> {elbow R, fist R, elbow L, fist L, knee R, foot R} where they were drawn this frame (BladeRenderer). */
    private static final Map<Integer, Vec3[]> JOINTS = new HashMap<>();

    public static void recordJoints(int id, Vec3[] pts) {
        JOINTS.put(id, pts);
    }

    /** Where a limb point was drawn this frame (index into JOINTS), or the animator's guess. */
    private static Vec3 limb(LivingEntity e, int i, float partial) {
        Vec3[] j = JOINTS.get(e.getId());
        if (j != null && i < j.length && j[i] != null) return j[i];
        return switch (i) {
            case 0 -> ClientFxJoints.point(e, "Hand_R", Vec3.ZERO, partial);
            case 1 -> ClientFxJoints.point(e, "Tool_R", Vec3.ZERO, partial);
            case 2 -> ClientFxJoints.point(e, "Hand_L", Vec3.ZERO, partial);
            case 3 -> ClientFxJoints.point(e, "Tool_L", Vec3.ZERO, partial);
            case 4 -> ClientFxJoints.point(e, "Leg_R", Vec3.ZERO, partial);
            case 5 -> ClientFxJoints.point(e, "Leg_R", new Vec3(0, -0.72, 0), partial);
            case 6 -> ClientFxJoints.point(e, "Leg_L", Vec3.ZERO, partial);
            case 7 -> ClientFxJoints.point(e, "Leg_L", new Vec3(0, -0.72, 0), partial);
            case 8 -> ClientFxJoints.point(e, "Arm_R", Vec3.ZERO, partial);
            default -> ClientFxJoints.point(e, "Arm_L", Vec3.ZERO, partial);
        };
    }
    private static final List<Glow> GLOWS = new ArrayList<>();

    private static void glow(LivingEntity e, boolean right, boolean leg, float from, float to) {
        glow(e, right, leg, from, to, 1f);
    }

    /** power above 1: the whole limb blue (the upper arm too), brighter. */
    private static void glow(LivingEntity e, boolean right, boolean leg, float from, float to, float power) {
        GLOWS.removeIf(g -> g.id == e.getId() && g.right == right && g.leg == leg);
        GLOWS.add(new Glow(e.getId(), right, leg, now(0f), from, to, power));
    }

    /** How lit that limb is now (0..1): up in 1.5 ticks, down over 3. */
    private static float glowNow(LivingEntity e, boolean right, boolean leg) {
        return glowNow(e.getId(), right, leg, now(0f));
    }

    private static float glowNow(int id, boolean right, boolean leg, float time) {
        float best = 0f;
        for (Glow g : GLOWS) {
            if (g.id != id || g.right != right || g.leg != leg) continue;
            float age = time - g.start;
            float k = Mth.clamp((age - g.from) / 1.5f, 0f, 1f) * Mth.clamp((g.to - age) / 3f + 1f, 0f, 1f);
            if (age > g.to) k = Mth.clamp(1f - (age - g.to) / 3f, 0f, 1f);
            if (age < g.from - 0.01f) k = 0f;
            best = Math.max(best, k);
        }
        return best;
    }

    /** A white ink crescent round c in the plane (x, y): radius r0 -> r1, from angle a0 over sweep, 'delay' ticks late. */
    private record Crescent(Vec3 c, Vec3 x, Vec3 y, float r0, float r1, float a0, float sweep, float width, float born, float life, float[] col) {}

    /** A limb's path: a joint (plus an offset in its frame) followed from 'from' to 'to' ticks after it starts. */
    private static final class Track {
        final int id;
        final String joint;
        final Vec3 local;
        final float start, from, to, width;
        final ArrayDeque<float[]> samples = new ArrayDeque<>(); // x, y, z, time

        Track(int id, String joint, Vec3 local, float start, float from, float to, float width) {
            this.id = id;
            this.joint = joint;
            this.local = local;
            this.start = start;
            this.from = from;
            this.to = to;
            this.width = width;
        }
    }

    private static final List<Sprite> SPRITES = new ArrayList<>();
    private static final List<Crescent> CRESCENTS = new ArrayList<>();
    /**
     * 0.59: an arm of blue energy fanned out of Seiran's upper body during the barrage (the user's option D): from
     * 'off' (side, up, back in his frame, above his feet) it shoots out to a spot on the target ('hit', in the
     * target's frame), holds, and pulls back; a glowing cube of a fist at its end.
     */
    private record EArm(int owner, int target, Vec3 off, Vec3 hit, float born, float life, float size) {}

    private static final List<EArm> EARMS = new ArrayList<>();
    /**
     * 0.60: a comet of the barrage (the user's images): it starts as a needle behind Seiran, sweeps round him in
     * its own plane ('n', in his frame: x right, y up, z forward) through 'deg' degrees, widening, and ends as a
     * ball of energy wrapped round a fist on the target ('hit', in the target's frame).
     */
    private record Comet(int owner, int target, Vec3 n, Vec3 hit, float born, float travel, float size, float deg, float lift) {}

    private static final List<Comet> COMETS = new ArrayList<>();
    /** The barrage's arcs: the video's white, turned a bright blue. */
    private static final float[] BARRAGE_ARC = {0.35f, 0.75f, 1f};
    private static final List<Track> TRACKS = new ArrayList<>();

    private static float now(float partial) {
        ClientLevel level = Minecraft.getInstance().level;
        return level == null ? 0f : (float) (level.getGameTime() % 100000L) + partial;
    }

    private static void sprite(Vec3 p, Vec3 v, Vec3 n, ResourceLocation tex, boolean add, float s0, float s1, float life, float[] col, float alpha) {
        sprite(p, v, n, tex, add, s0, s1, life, col, alpha, 0f);
    }

    private static void sprite(Vec3 p, Vec3 v, Vec3 n, ResourceLocation tex, boolean add, float s0, float s1, float life, float[] col, float alpha, float gravity) {
        SPRITES.add(new Sprite(p, v, n == null ? null : n.normalize(), tex, add, s0, s1, now(0f), life, col, alpha, gravity,
                (float) (Math.random() * Math.PI * 2), tex == RING ? 0.18f : tex == BURST ? 0.05f : tex == ORB ? -0.12f : 0f));
    }

    private static void ring(Vec3 c, Vec3 n, float r0, float r1, float life, float delay) {
        SPRITES.add(new Sprite(c, Vec3.ZERO, n.normalize(), RING, true, r0 * 2, r1 * 2, now(0f) + delay, life, CYAN, 1f, 0f,
                (float) (Math.random() * Math.PI * 2), (Math.random() < 0.5 ? -1 : 1) * 0.22f));
    }

    private static void crescent(Vec3 c, Vec3 x, Vec3 y, float r0, float r1, float a0, float sweep, float width, float life, float delay) {
        crescent(c, x, y, r0, r1, a0, sweep, width, life, delay, new float[]{1f, 1f, 1f});
    }

    private static void crescent(Vec3 c, Vec3 x, Vec3 y, float r0, float r1, float a0, float sweep, float width, float life, float delay, float[] col) {
        CRESCENTS.add(new Crescent(c, x.normalize(), y.normalize(), r0, r1, a0, sweep, width, now(0f) + delay, life, col));
    }

    private static void track(LivingEntity e, String joint, Vec3 local, float from, float to, float width) {
        TRACKS.removeIf(t -> t.id == e.getId() && t.joint.equals(joint));
        TRACKS.add(new Track(e.getId(), joint, local, now(0f), from, to, width));
    }

    // ================================================================== the slow motion on screen: anime speed lines
    @SubscribeEvent
    public static void onGui(net.minecraftforge.client.event.RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || SLOW.isEmpty()) return;
        long g = mc.level.getGameTime();
        float k = 0f;
        Iterator<long[]> it = SLOW.iterator();
        while (it.hasNext()) {
            long[] sl = it.next();
            if (g > sl[2] + 2) {
                it.remove();
                continue;
            }
            if (g < sl[1]) continue;
            net.minecraft.world.entity.Entity owner = mc.level.getEntity((int) sl[0]);
            if (owner == null || owner.distanceToSqr(mc.player) > 32 * 32) continue;
            float in = Mth.clamp((g + event.getPartialTick() - sl[1]) / 2f, 0f, 1f), out = Mth.clamp((sl[2] + 2 - g - event.getPartialTick()) / 2f, 0f, 1f);
            k = Math.max(k, Math.min(in, out));
        }
        if (k <= 0.01f) return;
        net.minecraft.client.gui.GuiGraphics gg = event.getGuiGraphics();
        int w = mc.getWindow().getGuiScaledWidth(), h = mc.getWindow().getGuiScaledHeight();
        // a faint blue cast over everything
        gg.fill(0, 0, w, h, ((int) (k * 38) << 24) | 0x0A1E50);
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        com.mojang.blaze3d.systems.RenderSystem.defaultBlendFunc();
        com.mojang.blaze3d.systems.RenderSystem.setShader(net.minecraft.client.renderer.GameRenderer::getPositionColorShader);
        com.mojang.blaze3d.vertex.BufferBuilder bb = com.mojang.blaze3d.vertex.Tesselator.getInstance().getBuilder();
        bb.begin(com.mojang.blaze3d.vertex.VertexFormat.Mode.TRIANGLES, com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION_COLOR);
        Matrix4f m = gg.pose().last().pose();
        float cx = w / 2f, cy = h / 2f, R = (float) Math.hypot(cx, cy) * 1.05f;
        java.util.Random rnd = new java.util.Random(g * 31L); // new lines every tick: they flicker
        for (int i = 0; i < 70; i++) {
            double a = rnd.nextDouble() * Math.PI * 2;
            float r0 = R * (0.42f + 0.35f * rnd.nextFloat());
            double wd = 0.004 + rnd.nextDouble() * 0.012;
            float x0 = cx + (float) Math.cos(a) * r0, y0 = cy + (float) Math.sin(a) * r0;
            float x1 = cx + (float) Math.cos(a - wd) * R, y1 = cy + (float) Math.sin(a - wd) * R;
            float x2 = cx + (float) Math.cos(a + wd) * R, y2 = cy + (float) Math.sin(a + wd) * R;
            float al = k * (0.35f + 0.4f * rnd.nextFloat());
            float b = rnd.nextFloat() < 0.3f ? 1f : 0.85f;
            bb.vertex(m, x0, y0, 0).color(b, b, 1f, 0f).endVertex();
            bb.vertex(m, x1, y1, 0).color(b, b, 1f, al).endVertex();
            bb.vertex(m, x2, y2, 0).color(b, b, 1f, al).endVertex();
        }
        com.mojang.blaze3d.vertex.Tesselator.getInstance().end();
        com.mojang.blaze3d.systems.RenderSystem.disableBlend();
    }

    // ================================================================== drawing
    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            SPRITES.clear();
            Distortion.clear();
            EARMS.clear();
            COMETS.clear();
            CRESCENTS.clear();
            TRACKS.clear();
            ACTIVE.clear();
            STREAKS.clear();
            GLOWS.clear();
            JOINTS.clear();
            SLOW.clear();
            BUSY.clear();
            HELD.clear();
            BARRAGE_TARGET.clear();
            return;
        }
        if (SPRITES.isEmpty() && CRESCENTS.isEmpty() && TRACKS.isEmpty() && STREAKS.isEmpty() && GLOWS.isEmpty() && Distortion.isEmpty() && EARMS.isEmpty() && COMETS.isEmpty()) return;
        float time = now(event.getPartialTick());
        Vec3 cam = event.getCamera().getPosition();
        PoseStack.Pose ps = event.getPoseStack().last();
        // 0.57: what is behind the energy waves seen bent through them (before the waves themselves are drawn)
        Distortion.render(ps.pose(), cam, time);
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        List<RenderType> used = new ArrayList<>();

        // the limbs' paths: sample where the joint is now, draw the ribbon (black edge under a cyan core)
        Iterator<Track> ti = TRACKS.iterator();
        while (ti.hasNext()) {
            Track tr = ti.next();
            float age = time - tr.start;
            if (age > tr.to + 8 || age < -1) {
                ti.remove();
                continue;
            }
            if (age >= tr.from && age <= tr.to && mc.level.getEntity(tr.id) instanceof LivingEntity le) {
                Vec3 p = tr.joint.equals("Tool_R") ? limb(le, 1, event.getPartialTick()) : tr.joint.equals("Leg_R") ? limb(le, 5, event.getPartialTick())
                        : ClientFxJoints.point(le, tr.joint, tr.local, event.getPartialTick());
                if (DEBUG && mc.level.getGameTime() % 2 == 0)
                    BGBlades.LOGGER.info("[autotest] seiran track {} age={} p={} samples={}", tr.joint, age, p, tr.samples.size());
                float[] last = tr.samples.peekLast();
                if (p != null && (last == null || p.distanceToSqr(last[0], last[1], last[2]) > 0.0025))
                    tr.samples.addLast(new float[]{(float) p.x, (float) p.y, (float) p.z, time});
            }
            while (!tr.samples.isEmpty() && time - tr.samples.peekFirst()[3] > 4.5f) tr.samples.pollFirst();
            if (tr.samples.size() < 2) continue;
            RenderType edge = RenderType.entityTranslucentEmissive(BAND), core = RenderType.eyes(BAND);
            ribbon(buffers.getBuffer(edge), ps, cam, tr, time, tr.width * 1.7f, new float[]{0.02f, 0.03f, 0.06f}, 0.85f, false);
            ribbon(buffers.getBuffer(core), ps, cam, tr, time, tr.width, CYAN, 1f, true);
            ribbon(buffers.getBuffer(core), ps, cam, tr, time, tr.width * 0.35f, WHITE, 0.9f, true);
            if (!used.contains(edge)) used.add(edge);
            if (!used.contains(core)) used.add(core);
        }

        Iterator<Streak> sti = STREAKS.iterator();
        while (sti.hasNext()) {
            Streak st = sti.next();
            float age = time - st.born;
            if (age > st.life) {
                sti.remove();
                continue;
            }
            if (age < 0) continue;
            RenderType rt = RenderType.eyes(BAND);
            float k = age / st.life;
            Vec3 head = st.pos.add(st.dir.scale(st.speed * age * (1.4f - 0.4f * k) + st.length));
            Vec3 tail = head.subtract(st.dir.scale(st.length * (1f - 0.6f * k)));
            float a = (1f - k) * (1f - k);
            segment(buffers.getBuffer(rt), ps, cam, tail, head, st.width * (1f - 0.5f * k), st.col, a, true);
            if (!used.contains(rt)) used.add(rt);
        }

        drawEnergyArms(buffers, used, ps, cam, time, mc);
        drawComets(buffers, used, ps, cam, time, mc);

        Iterator<Glow> gi = GLOWS.iterator();
        while (gi.hasNext()) {
            Glow gw = gi.next();
            if (time - gw.start > gw.to + 4) {
                gi.remove();
                continue;
            }
            float k = glowNow(gw.id, gw.right, gw.leg, time);
            if (k <= 0.01f || !(mc.level.getEntity(gw.id) instanceof LivingEntity le)) continue;
            float pt = event.getPartialTick();
            Vec3 a0 = limb(le, gw.leg ? (gw.right ? 4 : 6) : gw.right ? 0 : 2, pt);
            Vec3 a1 = limb(le, gw.leg ? (gw.right ? 5 : 7) : gw.right ? 1 : 3, pt);
            if (a0 == null || a1 == null) continue;
            Vec3 sh = gw.power > 1.2f && !gw.leg ? limb(le, gw.right ? 8 : 9, pt) : null;
            drawGlow(buffers, used, ps, cam, a0, a1, sh, k * Math.min(1.3f, gw.power), time + gw.id);
        }

        Iterator<Sprite> si = SPRITES.iterator();
        while (si.hasNext()) {
            Sprite sp = si.next();
            float age = time - sp.born;
            if (age > sp.life) {
                si.remove();
                continue;
            }
            if (age < 0) continue;
            RenderType rt = sp.add ? RenderType.eyes(sp.tex) : RenderType.entityTranslucentEmissive(sp.tex);
            drawSprite(buffers.getBuffer(rt), ps, cam, sp, age);
            if (!used.contains(rt)) used.add(rt);
        }

        Iterator<Crescent> ci = CRESCENTS.iterator();
        while (ci.hasNext()) {
            Crescent cr = ci.next();
            float age = time - cr.born;
            if (age > cr.life) {
                ci.remove();
                continue;
            }
            if (age < 0) continue;
            RenderType rt = RenderType.entityTranslucentEmissive(BRUSH);
            drawCrescent(buffers.getBuffer(rt), ps, cam, cr, age);
            if (!used.contains(rt)) used.add(rt);
        }
        for (RenderType rt : used) buffers.endBatch(rt);
    }

    private static void drawSprite(VertexConsumer vc, PoseStack.Pose ps, Vec3 cam, Sprite sp, float age) {
        float k = Mth.clamp(age / sp.life, 0f, 1f);
        float grow = 1f - (1f - k) * (1f - k) * (1f - k);
        float size = sp.s0 + (sp.s1 - sp.s0) * grow;
        float fade = (float) Math.pow(1f - k, 1.3);
        Vec3 p = sp.pos.add(sp.vel.scale(age)).add(0, -sp.gravity * age * age * 0.5, 0);
        Vec3 n = sp.normal != null ? sp.normal : p.subtract(cam).normalize();
        Vec3 ax = Math.abs(n.y) < 0.95 ? n.cross(new Vec3(0, 1, 0)).normalize() : n.cross(new Vec3(1, 0, 0)).normalize();
        Vec3 ay = n.cross(ax).normalize();
        double ang = sp.spin + sp.spinRate * age;
        double c = Math.cos(ang), s = Math.sin(ang);
        Vec3 ux = ax.scale(c).add(ay.scale(s)).scale(size * 0.5), uy = ay.scale(c).subtract(ax.scale(s)).scale(size * 0.5);
        Vec3 q = p.subtract(cam);
        float a = sp.alpha * fade * (0.85f + 0.15f * (float) Math.sin(age * 3.1f + sp.spin * 5f));
        float r = sp.col[0], g = sp.col[1], b = sp.col[2];
        if (sp.add) {
            r *= a;
            g *= a;
            b *= a;
        }
        quad(vc, ps, q.subtract(ux).subtract(uy), q.add(ux).subtract(uy), q.add(ux).add(uy), q.subtract(ux).add(uy), r, g, b, a);
    }

    private static void drawCrescent(VertexConsumer vc, PoseStack.Pose ps, Vec3 cam, Crescent cr, float age) {
        float k = Mth.clamp(age / cr.life, 0f, 1f);
        float grow = 1f - (1f - k) * (1f - k);
        float rad = cr.r0 + (cr.r1 - cr.r0) * grow;
        float fade = k < 0.35f ? 1f : 1f - (k - 0.35f) / 0.65f;
        float draw = Mth.clamp(age / 2.0f, 0f, 1f); // the stroke drawn round in 2 ticks
        int seg = 40;
        Matrix4f m = ps.pose();
        Matrix3f nm = ps.normal();
        Vec3 pi = null, po = null;
        float pu = 0;
        for (int i = 0; i <= seg; i++) {
            float u = i / (float) seg;
            double th = cr.a0 + cr.sweep * u * draw;
            Vec3 radial = cr.x.scale(Math.cos(th)).add(cr.y.scale(Math.sin(th)));
            double w = cr.width * (0.6 + 0.4 * fade);
            Vec3 in = cr.c.add(radial.scale(rad - w * 0.5)).subtract(cam), out = cr.c.add(radial.scale(rad + w * 0.5)).subtract(cam);
            if (pi != null) {
                v(vc, m, nm, pi, pu, 0f, cr.col[0], cr.col[1], cr.col[2], fade);
                v(vc, m, nm, po, pu, 1f, cr.col[0], cr.col[1], cr.col[2], fade);
                v(vc, m, nm, out, u, 1f, cr.col[0], cr.col[1], cr.col[2], fade);
                v(vc, m, nm, in, u, 0f, cr.col[0], cr.col[1], cr.col[2], fade);
                v(vc, m, nm, in, u, 0f, cr.col[0], cr.col[1], cr.col[2], fade);
                v(vc, m, nm, out, u, 1f, cr.col[0], cr.col[1], cr.col[2], fade);
                v(vc, m, nm, po, pu, 1f, cr.col[0], cr.col[1], cr.col[2], fade);
                v(vc, m, nm, pi, pu, 0f, cr.col[0], cr.col[1], cr.col[2], fade);
            }
            pi = in;
            po = out;
            pu = u;
        }
    }

    private static void ribbon(VertexConsumer vc, PoseStack.Pose ps, Vec3 cam, Track tr, float time, float width, float[] col, float alpha, boolean add) {
        Matrix4f m = ps.pose();
        Matrix3f nm = ps.normal();
        float[][] raw = tr.samples.toArray(new float[0][]);
        // smoothed: 4 points between each pair of samples (Catmull-Rom), the time interpolated too
        int sub = 4;
        float[][] s = new float[(raw.length - 1) * sub + 1][];
        for (int i = 0; i < raw.length - 1; i++) {
            float[] a0 = raw[Math.max(0, i - 1)], a1 = raw[i], a2 = raw[i + 1], a3 = raw[Math.min(raw.length - 1, i + 2)];
            for (int k = 0; k < sub; k++) {
                float u = k / (float) sub, u2 = u * u, u3 = u2 * u;
                float[] q = new float[4];
                for (int c = 0; c < 4; c++)
                    q[c] = 0.5f * (2 * a1[c] + (-a0[c] + a2[c]) * u + (2 * a0[c] - 5 * a1[c] + 4 * a2[c] - a3[c]) * u2 + (-a0[c] + 3 * a1[c] - 3 * a2[c] + a3[c]) * u3);
                s[i * sub + k] = q;
            }
        }
        s[s.length - 1] = raw[raw.length - 1];
        Vec3 pi = null, po = null;
        float pa = 0, pu = 0;
        for (int i = 0; i < s.length; i++) {
            Vec3 p = new Vec3(s[i][0], s[i][1], s[i][2]);
            Vec3 nb = new Vec3(s[Math.min(s.length - 1, i + 1)][0], s[Math.min(s.length - 1, i + 1)][1], s[Math.min(s.length - 1, i + 1)][2]);
            Vec3 pb = new Vec3(s[Math.max(0, i - 1)][0], s[Math.max(0, i - 1)][1], s[Math.max(0, i - 1)][2]);
            Vec3 tan = nb.subtract(pb);
            Vec3 side = tan.cross(p.subtract(cam));
            if (side.lengthSqr() < 1e-8) continue;
            side = side.normalize();
            float k = Mth.clamp(1f - (time - s[i][3]) / 4.5f, 0f, 1f);
            float u = i / (float) Math.max(1, s.length - 1);
            float w = width * (0.3f + 0.7f * (float) Math.sin(Math.PI * Math.min(1f, u * 1.1f))) * (0.5f + 0.5f * k);
            float a = alpha * k * k;
            float r = col[0], g = col[1], b = col[2];
            if (add) {
                r *= a;
                g *= a;
                b *= a;
            }
            Vec3 in = p.subtract(side.scale(w * 0.5)).subtract(cam), out = p.add(side.scale(w * 0.5)).subtract(cam);
            if (pi != null) {
                v(vc, m, nm, pi, pu, 0f, r, g, b, pa);
                v(vc, m, nm, po, pu, 1f, r, g, b, pa);
                v(vc, m, nm, out, u, 1f, r, g, b, a);
                v(vc, m, nm, in, u, 0f, r, g, b, a);
                v(vc, m, nm, in, u, 0f, r, g, b, a);
                v(vc, m, nm, out, u, 1f, r, g, b, a);
                v(vc, m, nm, po, pu, 1f, r, g, b, pa);
                v(vc, m, nm, pi, pu, 0f, r, g, b, pa);
            }
            pi = in;
            po = out;
            pa = a;
            pu = u;
        }
    }

    /** A camera-facing band from a (width w0, colour c0) to b (w1, c1), additive (premultiplied). */
    private static void gradient(VertexConsumer vc, PoseStack.Pose ps, Vec3 cam, Vec3 a, Vec3 b, float w0, float w1, float[] c0, float[] c1, float al0, float al1) {
        Vec3 d = b.subtract(a);
        Vec3 side = d.cross(a.add(b).scale(0.5).subtract(cam));
        if (side.lengthSqr() < 1e-9) return;
        side = side.normalize();
        Vec3 qa = a.subtract(cam), qb = b.subtract(cam);
        Vec3 s0 = side.scale(w0 * 0.5), s1 = side.scale(w1 * 0.5);
        Matrix4f m = ps.pose();
        Matrix3f n = ps.normal();
        Vec3 p0 = qa.subtract(s0), p1 = qa.add(s0), p2 = qb.add(s1), p3 = qb.subtract(s1);
        float r0 = c0[0] * al0, g0 = c0[1] * al0, bl0 = c0[2] * al0, r1 = c1[0] * al1, g1 = c1[1] * al1, bl1 = c1[2] * al1;
        v(vc, m, n, p0, 0f, 0f, r0, g0, bl0, al0);
        v(vc, m, n, p1, 0f, 1f, r0, g0, bl0, al0);
        v(vc, m, n, p2, 1f, 1f, r1, g1, bl1, al1);
        v(vc, m, n, p3, 1f, 0f, r1, g1, bl1, al1);
        v(vc, m, n, p3, 1f, 0f, r1, g1, bl1, al1);
        v(vc, m, n, p2, 1f, 1f, r1, g1, bl1, al1);
        v(vc, m, n, p1, 0f, 1f, r0, g0, bl0, al0);
        v(vc, m, n, p0, 0f, 0f, r0, g0, bl0, al0);
    }

    /** A camera-facing band from a to b ('add': premultiplied, for the additive types). */
    private static void segment(VertexConsumer vc, PoseStack.Pose ps, Vec3 cam, Vec3 a, Vec3 b, float width, float[] col, float alpha, boolean add) {
        Vec3 d = b.subtract(a);
        Vec3 side = d.cross(a.add(b).scale(0.5).subtract(cam));
        if (side.lengthSqr() < 1e-9) return;
        side = side.normalize().scale(width * 0.5);
        float r = col[0], g = col[1], bl = col[2];
        if (add) {
            r *= alpha;
            g *= alpha;
            bl *= alpha;
        }
        Vec3 qa = a.subtract(cam), qb = b.subtract(cam);
        Matrix4f m = ps.pose();
        Matrix3f n = ps.normal();
        Vec3 p0 = qa.subtract(side), p1 = qa.add(side), p2 = qb.add(side), p3 = qb.subtract(side);
        v(vc, m, n, p0, 0f, 0f, r, g, bl, alpha);
        v(vc, m, n, p1, 0f, 1f, r, g, bl, alpha);
        v(vc, m, n, p2, 1f, 1f, r, g, bl, alpha);
        v(vc, m, n, p3, 1f, 0f, r, g, bl, alpha);
        v(vc, m, n, p3, 1f, 0f, r, g, bl, alpha);
        v(vc, m, n, p2, 1f, 1f, r, g, bl, alpha);
        v(vc, m, n, p1, 0f, 1f, r, g, bl, alpha);
        v(vc, m, n, p0, 0f, 0f, r, g, bl, alpha);
    }

    /**
     * A forearm (or shin) lit up from a0 to a1: a deep blue haze round it, a cyan body, a white-hot core, rings of
     * light running down it to the fist and turning, glints spiralling round it, a bright ball at the fist.
     */
    private static void drawGlow(MultiBufferSource.BufferSource buffers, List<RenderType> used, PoseStack.Pose ps, Vec3 cam, Vec3 a0, Vec3 a1,
                                 Vec3 shoulder, float k, float time) {
        float pulse = 0.85f + 0.15f * (float) Math.sin(time * 2.6f);
        Vec3 axis = a1.subtract(a0);
        double len = axis.length();
        if (len < 1e-4) return;
        Vec3 ax = axis.scale(1 / len);
        // a little past both ends: the light spills over the elbow and the knuckles
        Vec3 b0 = a0.subtract(ax.scale(0.06)), b1 = a1.add(ax.scale(0.1));
        RenderType band = RenderType.eyes(BAND);
        VertexConsumer vc = buffers.getBuffer(band);
        // wider than the arm itself (0.25 thick): the light wraps round it; bright at the fist, darker and darker
        // blue towards the elbow (and, the whole arm lit, on up the upper arm to a deep dark blue at the shoulder)
        float kk = Math.min(1f, k);
        float[] DARK = {0.03f, 0.12f, 0.55f};
        gradient(vc, ps, cam, b0, b1, 0.7f * kk, 1.1f * kk, DARK, DEEP, 0.6f * kk * pulse, 0.85f * kk * pulse);
        gradient(vc, ps, cam, b0, b1, 0.38f * kk, 0.72f * kk, DEEP, CYAN, 0.7f * kk * pulse, 1.0f * kk * pulse);
        gradient(vc, ps, cam, b0, b1, 0.16f * kk, 0.4f * kk, DEEP, WHITE, 0.5f * kk, 1.0f * kk);
        if (shoulder != null) {
            gradient(vc, ps, cam, shoulder, a0, 0.45f * kk, 0.7f * kk, new float[]{0.01f, 0.04f, 0.3f}, DARK, 0.35f * kk * pulse, 0.6f * kk * pulse);
            gradient(vc, ps, cam, shoulder, a0, 0.2f * kk, 0.36f * kk, DARK, DEEP, 0.3f * kk, 0.6f * kk);
        }
        if (!used.contains(band)) used.add(band);
        // rings of light running down to the fist, turning
        Vec3 px = Math.abs(ax.y) < 0.95 ? ax.cross(new Vec3(0, 1, 0)).normalize() : ax.cross(new Vec3(1, 0, 0)).normalize();
        Vec3 py = ax.cross(px).normalize();
        RenderType ring = RenderType.eyes(RING);
        VertexConsumer rv = buffers.getBuffer(ring);
        for (int i = 0; i < 3; i++) {
            float ph = (time * 0.3f + i / 3f) % 1f;
            Vec3 c = a0.add(axis.scale(0.15 + 0.85 * ph)).subtract(cam);
            float size = (0.42f - 0.16f * ph) * k;
            double ang = time * 0.5 + i * 2.1;
            Vec3 ux = px.scale(Math.cos(ang)).add(py.scale(Math.sin(ang))).scale(size * 0.5), uy = py.scale(Math.cos(ang)).subtract(px.scale(Math.sin(ang))).scale(size * 0.5);
            float a = k * (float) Math.sin(Math.PI * ph);
            quad(rv, ps, c.subtract(ux).subtract(uy), c.add(ux).subtract(uy), c.add(ux).add(uy), c.subtract(ux).add(uy), CYAN[0] * a, CYAN[1] * a, CYAN[2] * a, a);
        }
        if (!used.contains(ring)) used.add(ring);
        // glints spiralling round it, and the ball of light at the fist
        RenderType sp = RenderType.eyes(SPARK);
        VertexConsumer sv = buffers.getBuffer(sp);
        for (int i = 0; i < 6; i++) {
            float u = (time * 0.22f + i / 6f) % 1f;
            double ang = time * 1.1 + i * Math.PI / 3;
            Vec3 c = a0.add(axis.scale(u)).add(px.scale(Math.cos(ang) * 0.17)).add(py.scale(Math.sin(ang) * 0.17));
            billboard(sv, ps, cam, c, 0.16f * k, WHITE, k * (float) Math.sin(Math.PI * u));
        }
        if (!used.contains(sp)) used.add(sp);
        RenderType orb = RenderType.eyes(ORB);
        billboard(buffers.getBuffer(orb), ps, cam, a1.add(ax.scale(0.08)), 0.95f * k * pulse, CYAN, Math.min(1f, k));
        if (!used.contains(orb)) used.add(orb);
    }

    /** A comet's path at render (or tick) time: centre, the direction to the hit, the plane's normal, the radius. */
    private static Vec3[] cometFrame(Comet c, net.minecraft.world.entity.Entity o, net.minecraft.world.entity.Entity tg, float partial) {
        Vec3 center = inFrame(o, new Vec3(0, 1.05 + c.lift, 0), partial);
        Vec3 hit = inFrame(tg, c.hit, partial);
        Vec3 d = hit.subtract(center);
        double len = Math.max(0.6, d.length());
        Vec3 dn = d.normalize();
        Vec3 nw = inFrame(o, c.n, partial).subtract(inFrame(o, Vec3.ZERO, partial));
        nw = nw.subtract(dn.scale(nw.dot(dn)));
        if (nw.lengthSqr() < 1e-4) nw = new Vec3(0, 1, 0).subtract(dn.scale(dn.y));
        return new Vec3[]{center, dn, nw.normalize(), new Vec3(len, 0, 0)};
    }

    /** Where comet c is at fraction k of its path (0 = its start behind him, 1 = the hit). */
    private static Vec3 cometAt(Vec3[] fr, Comet c, double k) {
        double ang = -Math.toRadians(c.deg) * (1 - k);
        Vec3 dn = fr[1], n = fr[2];
        Vec3 radial = dn.scale(Math.cos(ang)).add(n.cross(dn).scale(Math.sin(ang)));
        // 0.61: wide - it starts well away behind him and swings out round him, far from his body, closing on the hit
        double r0 = 1.5, len = fr[3].x;
        return fr[0].add(radial.scale(r0 + (len - r0) * k + 1.4 * Math.sin(Math.PI * Math.min(1, k * 1.12))));
    }

    /** Head travel (eased: a fast throw slowing into the hit) and how faded the comet is, at age a. */
    private static float cometProgress(Comet c, float a) {
        float p = Math.min(1f, a / c.travel);
        return 1f - (1f - p) * (1f - p);
    }

    /** Every tick: embers and cold fire shed off the comets in flight, the blast where one lands. */
    private static void cometTick(ClientLevel level, LivingEntity e, int t) {
        Minecraft mc = Minecraft.getInstance();
        RandomSource r = level.random;
        float time = now(0f);
        for (Comet c : COMETS) {
            if (c.owner != e.getId()) continue;
            float age = time - c.born;
            if (age < 0 || age > c.travel + 1) continue;
            net.minecraft.world.entity.Entity tg = level.getEntity(c.target);
            if (tg == null) continue;
            Vec3[] fr = cometFrame(c, e, tg, 1f);
            float p = cometProgress(c, age);
            if (age < c.travel) {
                Vec3 head = cometAt(fr, c, p);
                PhotonFx.blueEmbers(cometAt(fr, c, Math.max(0, p - 0.15)), 0.8f * c.size);
                PhotonFx.coldFlame(head.add(sph(r, 0.25 * c.size)), 1.3f * c.size);
                PhotonFx.coldFlame(cometAt(fr, c, Math.max(0, p - 0.25)).add(sph(r, 0.2 * c.size)), 1.0f * c.size);
            } else if (age - c.travel < 1f) {
                // landed
                Vec3 at = cometAt(fr, c, 1);
                PhotonFx.blueImpact(at, 0.6f + 0.5f * c.size);
                sprite(at, Vec3.ZERO, null, BURST, true, 0.4f * c.size, 1.8f * c.size, 4, CYAN, 0.9f);
                sprite(at, Vec3.ZERO, null, BURST, true, 0.25f * c.size, 1.0f * c.size, 3, WHITE, 0.8f);
                Vec3 fw = at.subtract(fr[0]).normalize();
                for (int i = 0; i < 8; i++) {   // speed lines out of the blow, violet and cyan
                    Vec3 d = fw.scale(0.5).add(sph(r, 1)).normalize();
                    STREAKS.add(new Streak(at.add(d.scale(0.35 * c.size)), d, 1.2f + r.nextFloat(), 0.9f + r.nextFloat() * 1.2f, 0.035f, now(0f), 4,
                            r.nextBoolean() ? VIOLET : CYAN));
                }
                if (t % 4 == 0 || c.size > 1f) sound(level, at, SoundEvents.PLAYER_ATTACK_KNOCKBACK, 0.6f, 0.9f + r.nextFloat() * 0.5f);
                if (c.size > 1f) sound(level, at, SoundEvents.GENERIC_EXPLODE, 0.5f, 1.4f);
            }
        }
    }

    private static void drawComets(MultiBufferSource.BufferSource buffers, List<RenderType> used, PoseStack.Pose ps, Vec3 cam, float time, Minecraft mc) {
        if (COMETS.isEmpty()) return;
        float partial = mc.getFrameTime();
        RenderType body = RenderType.entityTranslucentEmissive(COMET), head = RenderType.entityTranslucentEmissive(COMET_HEAD),
                glow = RenderType.eyes(ORB), fist = RenderType.eyes(FISTFACE), line = RenderType.eyes(BAND);
        Matrix4f m = ps.pose();
        Matrix3f nm = ps.normal();
        Iterator<Comet> it = COMETS.iterator();
        while (it.hasNext()) {
            Comet c = it.next();
            float age = time - c.born;
            if (age > c.travel + 9 || age < -40) {
                it.remove();
                continue;
            }
            if (age < 0) continue;
            net.minecraft.world.entity.Entity o = mc.level.getEntity(c.owner), tg = mc.level.getEntity(c.target);
            if (o == null || tg == null) {
                it.remove();
                continue;
            }
            Vec3[] fr = cometFrame(c, o, tg, partial);
            float p = cometProgress(c, age);
            float fade = age <= c.travel ? 1f : Math.max(0f, 1f - (age - c.travel) / 9f);
            float kt = Math.max(0f, p - 0.8f);
            if (age > c.travel) kt = Math.min(p, kt + (age - c.travel) / 9f * 0.8f);
            int n = 40;
            float wHead = c.size * (0.35f + 0.65f * p);
            VertexConsumer vc = buffers.getBuffer(body);
            Vec3 prevL = null, prevR = null;
            float prevU = 0, prevA = 0;
            Vec3 headPos = null, tang = null;
            for (int i = 0; i <= n; i++) {
                float q = i / (float) n;
                double k = kt + (p - kt) * q;
                Vec3 pt = cometAt(fr, c, k);
                Vec3 nx = cometAt(fr, c, Math.min(1, k + 0.01)), pv = cometAt(fr, c, Math.max(0, k - 0.01));
                Vec3 tg2 = nx.subtract(pv);
                if (tg2.lengthSqr() < 1e-8) continue;
                tg2 = tg2.normalize();
                Vec3 side = tg2.cross(pt.subtract(cam));
                if (side.lengthSqr() < 1e-8) continue;
                float w = 0.02f + wHead * (float) Math.pow(q, 1.8);
                side = side.normalize().scale(w * 0.5);
                Vec3 L = pt.add(side).subtract(cam), R = pt.subtract(side).subtract(cam);
                float u = (float) (k * 3.0 - time * 0.12);
                float al = Math.min(1f, q / 0.12f) * fade;
                if (prevL != null) {
                    v(vc, m, nm, prevL, prevU, 0f, 1f, 1f, 1f, prevA);
                    v(vc, m, nm, prevR, prevU, 1f, 1f, 1f, 1f, prevA);
                    v(vc, m, nm, R, u, 1f, 1f, 1f, 1f, al);
                    v(vc, m, nm, L, u, 0f, 1f, 1f, 1f, al);
                    v(vc, m, nm, L, u, 0f, 1f, 1f, 1f, al);
                    v(vc, m, nm, R, u, 1f, 1f, 1f, 1f, al);
                    v(vc, m, nm, prevR, prevU, 1f, 1f, 1f, 1f, prevA);
                    v(vc, m, nm, prevL, prevU, 0f, 1f, 1f, 1f, prevA);
                }
                prevL = L;
                prevR = R;
                prevU = u;
                prevA = al;
                headPos = pt;
                tang = tg2;
            }
            if (headPos == null) continue;
            // the ball round the fist, its glow, the fist of light inside, the bow wave pushed ahead of it
            Vec3 q0 = headPos.subtract(cam);
            Vec3 vn = headPos.subtract(cam).normalize();
            Vec3 ax = Math.abs(vn.y) < 0.95 ? vn.cross(new Vec3(0, 1, 0)).normalize() : vn.cross(new Vec3(1, 0, 0)).normalize();
            Vec3 ay = vn.cross(ax).normalize();
            float hs = (0.02f + wHead) * 0.58f;
            Vec3 ux = ax.scale(hs), uy = ay.scale(hs);
            quad(buffers.getBuffer(head), ps, q0.subtract(ux).subtract(uy), q0.add(ux).subtract(uy), q0.add(ux).add(uy), q0.subtract(ux).add(uy), 1f, 1f, 1f, 0.97f * fade);
            billboard(buffers.getBuffer(glow), ps, cam, headPos, wHead * 2.4f, CYAN, 0.45f * fade);
            Vec3 upv = Math.abs(tang.y) < 0.95 ? new Vec3(0, 1, 0) : new Vec3(1, 0, 0);
            Vec3 rt = tang.cross(upv).normalize(), uu = rt.cross(tang).normalize();
            cuboid(buffers.getBuffer(fist), ps, q0, tang.scale(wHead * 0.2), rt.scale(wHead * 0.17), uu.scale(wHead * 0.15), 0.75f * fade, 0.85f * fade, 0.9f * fade, fade);
            Vec3 scr = tang.cross(vn).normalize();
            Vec3 fw = vn.cross(scr).normalize().scale(-1);
            if (fw.dot(tang) < 0) fw = fw.scale(-1);
            for (int j = 0; j < 3; j++) {
                float rr = hs * (1.25f + 0.3f * j);
                Vec3 prev = null;
                for (int s2 = 0; s2 <= 12; s2++) {
                    double a2 = -1.15 + 2.3 * s2 / 12.0;
                    Vec3 pt = headPos.add(tang.scale(rr * 0.55 * Math.cos(a2) + hs * 0.35)).add(scr.scale(rr * Math.sin(a2)));
                    if (prev != null) segment(buffers.getBuffer(line), ps, cam, prev, pt, 0.05f - 0.012f * j, j == 0 ? WHITE : ICE, (0.8f - 0.2f * j) * fade, true);
                    prev = pt;
                }
            }
            for (RenderType t : new RenderType[]{body, head, glow, fist, line}) if (!used.contains(t)) used.add(t);
        }
    }

    /** A point given in an entity's frame (x = its right, y = up from its feet, z = forward), at the render time. */
    private static Vec3 inFrame(net.minecraft.world.entity.Entity en, Vec3 off, float partial) {
        float yaw = Mth.rotLerp(partial, en instanceof LivingEntity le ? le.yBodyRotO : en.yRotO, en instanceof LivingEntity le2 ? le2.yBodyRot : en.getYRot());
        double a = Math.toRadians(yaw);
        Vec3 fw = new Vec3(-Math.sin(a), 0, Math.cos(a)), rt = new Vec3(-fw.z, 0, fw.x);
        return en.getPosition(partial).add(rt.scale(off.x)).add(0, off.y, 0).add(fw.scale(off.z));
    }

    private static void drawEnergyArms(MultiBufferSource.BufferSource buffers, List<RenderType> used, PoseStack.Pose ps, Vec3 cam, float time, Minecraft mc) {
        if (EARMS.isEmpty()) return;
        float partial = mc.getFrameTime();
        RenderType haze = RenderType.entityTranslucentEmissive(BAND), core = RenderType.eyes(BAND), glow = RenderType.eyes(ORB),
                cube = RenderType.entityTranslucentEmissive(FISTFACE);
        Iterator<EArm> it = EARMS.iterator();
        while (it.hasNext()) {
            EArm a = it.next();
            float age = time - a.born;
            if (age > a.life) {
                it.remove();
                continue;
            }
            if (age < 0) continue;
            net.minecraft.world.entity.Entity o = mc.level.getEntity(a.owner), tg = mc.level.getEntity(a.target);
            if (o == null || tg == null) {
                it.remove();
                continue;
            }
            Vec3 from = inFrame(o, a.off, partial);
            Vec3 to = inFrame(tg, a.hit, partial);
            // out in 1.2 ticks (eased), held, back over the last 1.8
            float out = age < 1.2f ? 1f - (1f - age / 1.2f) * (1f - age / 1.2f) * (1f - age / 1.2f)
                    : age < a.life - 1.8f ? 1f : Math.max(0f, (a.life - age) / 1.8f);
            Vec3 tip = from.add(to.subtract(from).scale(0.12 + 0.88 * out));
            float al = Math.min(1f, age / 0.3f) * (age > a.life - 1f ? (a.life - age) : 1f);
            Vec3 dir = tip.subtract(from);
            if (dir.lengthSqr() < 1e-4) continue;
            Vec3 fw = dir.normalize();
            // the arm: a deep blue haze and a bright core, thinner towards the shoulder
            Vec3 wrist = tip.subtract(fw.scale(a.size * 0.5));
            gradient(buffers.getBuffer(haze), ps, cam, from, wrist, 0.16f, a.size * 0.9f, DEEP, CYAN, 0.5f * al, 0.85f * al);
            gradient(buffers.getBuffer(core), ps, cam, from, wrist, 0.04f, a.size * 0.4f, ICE, WHITE, 0.4f * al, 0.9f * al);
            // the fist: a solid glowing cube along the arm, with a halo
            Vec3 up = Math.abs(fw.y) < 0.95 ? new Vec3(0, 1, 0) : new Vec3(1, 0, 0);
            Vec3 rt = fw.cross(up).normalize(), uu = rt.cross(fw).normalize();
            cuboid(buffers.getBuffer(cube), ps, tip.subtract(cam), fw.scale(a.size * 0.55), rt.scale(a.size * 0.5), uu.scale(a.size * 0.45), 0.4f, 0.75f, 1f, 0.97f * al);
            billboard(buffers.getBuffer(glow), ps, cam, tip, a.size * 2.6f, CYAN, 0.5f * al);
            billboard(buffers.getBuffer(glow), ps, cam, tip, a.size * 1.1f, WHITE, 0.35f * al);
            for (RenderType t : new RenderType[]{haze, core, cube, glow}) if (!used.contains(t)) used.add(t);
        }
    }

    /** A box centred at c (camera-relative) with half-axes x, y, z: six faces. */
    private static void cuboid(VertexConsumer vc, PoseStack.Pose ps, Vec3 c, Vec3 x, Vec3 y, Vec3 z, float r, float g, float b, float a) {
        Vec3[] k = new Vec3[8];
        for (int i = 0; i < 8; i++) k[i] = c.add(x.scale((i & 1) == 0 ? -1 : 1)).add(y.scale((i & 2) == 0 ? -1 : 1)).add(z.scale((i & 4) == 0 ? -1 : 1));
        int[][] f = {{1, 3, 7, 5}, {0, 4, 6, 2}, {2, 6, 7, 3}, {0, 1, 5, 4}, {4, 5, 7, 6}, {0, 2, 3, 1}};
        for (int[] q : f) quad(vc, ps, k[q[0]], k[q[1]], k[q[2]], k[q[3]], r, g, b, a);
    }

    private static void billboard(VertexConsumer vc, PoseStack.Pose ps, Vec3 cam, Vec3 p, float size, float[] col, float a) {
        Vec3 n = p.subtract(cam).normalize();
        Vec3 ax = Math.abs(n.y) < 0.95 ? n.cross(new Vec3(0, 1, 0)).normalize() : n.cross(new Vec3(1, 0, 0)).normalize();
        Vec3 ay = n.cross(ax).normalize();
        Vec3 ux = ax.scale(size * 0.5), uy = ay.scale(size * 0.5), q = p.subtract(cam);
        quad(vc, ps, q.subtract(ux).subtract(uy), q.add(ux).subtract(uy), q.add(ux).add(uy), q.subtract(ux).add(uy), col[0] * a, col[1] * a, col[2] * a, a);
    }

    private static void quad(VertexConsumer vc, PoseStack.Pose ps, Vec3 p0, Vec3 p1, Vec3 p2, Vec3 p3, float r, float g, float b, float a) {
        Matrix4f m = ps.pose();
        Matrix3f n = ps.normal();
        v(vc, m, n, p0, 0f, 0f, r, g, b, a);
        v(vc, m, n, p1, 1f, 0f, r, g, b, a);
        v(vc, m, n, p2, 1f, 1f, r, g, b, a);
        v(vc, m, n, p3, 0f, 1f, r, g, b, a);
        v(vc, m, n, p3, 0f, 1f, r, g, b, a);
        v(vc, m, n, p2, 1f, 1f, r, g, b, a);
        v(vc, m, n, p1, 1f, 0f, r, g, b, a);
        v(vc, m, n, p0, 0f, 0f, r, g, b, a);
    }

    private static void v(VertexConsumer vc, Matrix4f m, Matrix3f n, Vec3 p, float u, float vv, float r, float g, float b, float a) {
        vc.vertex(m, (float) p.x, (float) p.y, (float) p.z).color(Mth.clamp(r, 0f, 1f), Mth.clamp(g, 0f, 1f), Mth.clamp(b, 0f, 1f), Mth.clamp(a, 0f, 1f))
                .uv(u, vv).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_BRIGHT).normal(n, 0f, 1f, 0f).endVertex();
    }

    public static void clear() {
        STREAKS.clear();
        GLOWS.clear();
        SPRITES.clear();
        CRESCENTS.clear();
        TRACKS.clear();
        ACTIVE.clear();
    }
}
