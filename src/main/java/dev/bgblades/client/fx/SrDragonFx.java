package dev.bgblades.client.fx;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.bgblades.BGBlades;
import dev.bgblades.combat.SrDragonSystem;
import dev.bgblades.config.CombatConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import static dev.bgblades.client.fx.SrComboFx.*;
import static dev.bgblades.combat.SrDragonSystem.*;

/**
 * Seiran's ability 4 (G, 0.71) on the client, after the user's three reference videos of one move, in the blue of his other
 * moves: where the two stand (plan of SrDragonSystem), what each blow tears out of the air - crescents thrown up over the
 * target, brought down from overhead, double blades laid flat, and always the streaks that go on beyond it -, the blow that
 * stays in with the white wind going round it, the dragons of light that circle the drill (Wyrm: a ribbon with the whole
 * animal on it, bent along its orbit), the uppercut, the dome of white and the ring of blue, the dust.
 * Textures: tools/srs4gen.py; the pieces are SrComboFx's, the lumps of ground SrCompassFx's.
 * Positions are in the pair's frame: x = his right, y = up, z = forward (from his feet).
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, value = Dist.CLIENT)
public final class SrDragonFx {
    private static final ResourceLocation WYRM = SeiranFx.tex("sr_dragon"), WYRM_B = SeiranFx.tex("sr_dragon_b"), RAY = SeiranFx.tex("sr_ray"), STAR8 = SeiranFx.tex("sr_star8"),
            BURST = SeiranFx.tex("sr_burst"), BURST_B = SeiranFx.tex("sr_burst_b"), WHITEINK = SeiranFx.tex("sr_whiteink"), CRATER = SeiranFx.tex("sr_crater"), CORONA = SeiranFx.tex("sr_corona"), VEIL = SeiranFx.tex("sr_veil");
    private static final float[] BLUE = {0.10f, 0.35f, 1f}, DEEP = {0.16f, 0.30f, 1f}, ICE = {0.70f, 0.88f, 1f}, WHITE = {1f, 1f, 1f}, DUSTY = {0.62f, 0.62f, 0.66f};
    private static final Vec3 X = new Vec3(1, 0, 0), Z = new Vec3(0, 0, 1), UP = new Vec3(0, 1, 0);
    /** What each of the twelve blows is (anims_seiran_dragon.HITS): thrown Up, Hammered down, hooKed; the arm. */
    private static final String KINDS = "UHKUUHKUUUUH", ARMS = "RLRLRLRLRLRL";
    private static final int[] HOPS = {21, 25, 38, 43};

    private static final class Run {
        final int owner, target;
        final Vec3 origin, fwd;
        final double d0;
        final BlockState ground;
        double baseY;
        int t;

        Run(int owner, int target, Vec3 origin, Vec3 fwd, double d0, BlockState ground) {
            this.owner = owner;
            this.target = target;
            this.origin = origin;
            this.fwd = fwd;
            this.d0 = d0;
            this.ground = ground;
        }
    }

    /** One of the dragons: its orbit (the plane leans 'lean' towards 'node'), how far out, how high, where it starts. */
    private record Wyrm(float born, float life, float phase, float speed, float node, float lean, float r0, float r1, float h0, float h1, float length, float width, Vec3 centre) {}

    private static final Map<Integer, Run> RUNS = new HashMap<>();
    private static final List<Wyrm> WYRMS = new ArrayList<>();

    private SrDragonFx() {}

    static boolean busy(int id) {
        return RUNS.containsKey(id);
    }

    /** The move starts (target -1: nobody in reach). */
    static void start(ClientLevel level, int owner, int target) {
        if (!(level.getEntity(owner) instanceof LivingEntity a)) return;
        Entity v = target < 0 ? null : level.getEntity(target);
        Vec3 fwd = SeiranFx.fwd(a);
        double d0 = 1.2;
        if (v != null) {
            Vec3 d = v.position().subtract(a.position()).multiply(1, 0, 1);
            d0 = d.length();
            if (d0 > 0.03) fwd = d.normalize();
        }
        RUNS.put(owner, new Run(owner, target, a.position(), fwd, d0, SeiranFx.groundAt(level, a.position())));
    }

    static void end(int owner) {
        Run c = RUNS.remove(owner);
        if (c == null) return;
        restore(owner);
        // stopped half way: the dragons go with him
        if (c.t < SPIN1) WYRMS.clear();
    }

    private static void restore(int owner) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && mc.player.getId() == owner) mc.player.setMaxUpStep(0.6f);
    }

    // ================================================================== who, where
    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || mc.isPaused()) return;
        if (mc.level == null) {
            RUNS.clear();
            WYRMS.clear();
            return;
        }
        Iterator<Run> it = RUNS.values().iterator();
        while (it.hasNext()) {
            Run run = it.next();
            int t = ++run.t;
            SeiranFx.heat(run.owner);
            boolean miss = run.target < 0;
            if (!(mc.level.getEntity(run.owner) instanceof LivingEntity a) || !a.isAlive() || t > (miss ? MISS_LEN : LEN)) {
                restore(run.owner);
                it.remove();
                continue;
            }
            LivingEntity v = !miss && mc.level.getEntity(run.target) instanceof LivingEntity le ? le : null;
            if (!miss) place(mc, run, a, v, t);
            play(mc.level, run, a, v, t, miss);
        }
    }

    /** Every frame: nobody is red while the move has hold of it. */
    static void unred(ClientLevel level) {
        for (Run c : RUNS.values()) if (c.target >= 0 && level.getEntity(c.target) instanceof LivingEntity v && v.isAlive()) v.hurtTime = 0;
    }

    private static void place(Minecraft mc, Run c, LivingEntity a, LivingEntity v, int t) {
        if (a == mc.player) {
            // nine blocks of ground: a step in the way does not stop him
            a.setMaxUpStep(1.05f);
            double along = a.position().subtract(c.origin).dot(c.fwd);
            double[] next = SrDragonSystem.plan(c.d0, t + 1);
            double step = Mth.clamp(next[0] - along, -0.5, 1.2);
            // the target held back by a wall: he does not walk into it
            if (v != null && step > 0 && t < UPPER) step = Mth.clamp(v.position().subtract(a.position()).dot(c.fwd) - next[1] + 0.45, 0, step);
            Vec3 d = c.fwd.scale(step);
            a.setDeltaMovement(d.x, Math.min(0, a.getDeltaMovement().y), d.z);
            // while the camera is not the player vanilla no longer sends his position
            if (mc.getCameraEntity() != a) mc.player.connection.send(new net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.PosRot(
                    a.getX(), a.getY(), a.getZ(), a.getYRot(), a.getXRot(), a.onGround()));
        }
        if (v == null || v == mc.player || !v.isAlive() || t > LAND) return;
        v.hurtTime = 0;
        double[] now = SrDragonSystem.plan(c.d0, t);
        if (t <= UPPER) c.baseY = v.getY();
        Vec3 to = a.position().add(c.fwd.scale(now[1]));
        double y = t > UPPER ? c.baseY + now[2] : v.getY();
        Vec3 by = new Vec3(to.x - v.getX(), y - v.getY(), to.z - v.getZ());
        if (by.horizontalDistanceSqr() < 9 && mc.level.noCollision(v, v.getBoundingBox().move(by).deflate(1e-3))) v.setPos(to.x, y, to.z);
    }

    private static Vec3 at(Run c, LivingEntity a, double x, double y, double z) {
        return a.position().add(dir(c, x, y, z));
    }

    private static Vec3 dir(Run c, double x, double y, double z) {
        return new Vec3(-c.fwd.z * x + c.fwd.x * z, y, c.fwd.x * x + c.fwd.z * z);
    }

    private static Arc wind(Vec3 p, float r0, float r1, float sweep, float width, float lean, float[] col, float alpha, float delay, float life, RandomSource r) {
        return new Arc(p, X, Z, r0, r1, r.nextFloat() * 6.28f, sweep, width, lean, GUST, col, alpha, now() + delay, life, false);
    }

    // ================================================================== what is seen
    /** 0.77: the series of twelve alone (the first ability of the ultimate, SrRuinFx): tick t of it. */
    static void series(ClientLevel level, int owner, Vec3 origin, Vec3 fwd, double d0, BlockState ground, LivingEntity a, int t, double d) {
        if (t > BLOWS[BLOWS.length - 1]) return;
        RandomSource r = level.random;
        Run c = new Run(owner, -1, origin, fwd, d0, ground);
        int next = 0;
        while (BLOWS[next] < t) next++;
        aura(c, a, r, ARMS.charAt(next) == 'R', t);
        if (t == 2) {
            SeiranFx.sound(level, a.position(), SoundEvents.AMETHYST_BLOCK_RESONATE, 0.9f, 0.8f);
            SeiranFx.sound(level, a.position(), SoundEvents.WARDEN_SONIC_CHARGE, 0.35f, 1.9f);
        }
        if (BLOWS[next] - t == 2) SeiranFx.sound(level, a.position(), SoundEvents.PLAYER_ATTACK_SWEEP, 0.6f, 0.9f + 0.3f * r.nextFloat());
        if (BLOWS[next] == t) strike(level, c, a, d, KINDS.charAt(next), ARMS.charAt(next) == 'R' ? 1 : -1, next, r);
        for (int h : HOPS) if (t == h - 2) {
            ARCS.add(wind(at(c, a, 0, 0.10, -0.1), 0.35f, 1.35f, 6.0f, 0.34f, 0.6f, WHITE, 0.9f, 0f, 8f, r));
            ARCS.add(wind(at(c, a, 0, 0.25, -0.1), 0.25f, 0.9f, 5.0f, 0.24f, 0.9f, WHITE, 0.7f, 0.8f, 7f, r));
        }
    }

    private static void play(ClientLevel level, Run c, LivingEntity a, LivingEntity v, int t, boolean miss) {
        RandomSource r = level.random;
        double d = miss ? 1.1 : SrDragonSystem.plan(c.d0, t)[1];
        int next = 0;
        while (next < BLOWS.length - 1 && BLOWS[next] < t) next++;
        // ---- he is alight the whole time: the fist that comes next most of all
        if (t < HEAVY || t >= UPPER - 4 && t < 128) aura(c, a, r, t >= HEAVY || ARMS.charAt(next) == 'R', t);
        if (t == 2) {
            SeiranFx.sound(level, a.position(), SoundEvents.AMETHYST_BLOCK_RESONATE, 0.9f, 0.8f);
            SeiranFx.sound(level, a.position(), SoundEvents.WARDEN_SONIC_CHARGE, 0.35f, 1.9f);
        }
        if (BLOWS[next] - t == 2) SeiranFx.sound(level, a.position(), SoundEvents.PLAYER_ATTACK_SWEEP, 0.6f, 0.9f + 0.3f * r.nextFloat());
        if (BLOWS[next] == t) strike(level, c, a, d, KINDS.charAt(next), ARMS.charAt(next) == 'R' ? 1 : -1, next, r);
        if (miss) return;
        // the white ring of wind left on the ground where he jumped
        for (int h : HOPS) if (t == h - 2) {
            ARCS.add(wind(at(c, a, 0, 0.10, -0.1), 0.35f, 1.35f, 6.0f, 0.34f, 0.6f, WHITE, 0.9f, 0f, 8f, r));
            ARCS.add(wind(at(c, a, 0, 0.25, -0.1), 0.25f, 0.9f, 5.0f, 0.24f, 0.9f, WHITE, 0.7f, 0.8f, 7f, r));
        }
        Vec3 belly = at(c, a, 0.12, 0.85, d - 0.35), mid = at(c, a, 0, 1.0, d * 0.6);
        if (t == HEAVY) heavy(level, c, a, belly, mid, r);
        if (t > HEAVY && t < SPIN0) held(level, c, a, belly, mid, t, r);
        if (t >= SPIN0 && t <= SPIN1 + 1) drill(level, c, a, t, r);
        if (t == UPPER - 2) {
            // the fist goes down to the ground first
            Vec3 p = at(c, a, 0.15, 0.12, 0.55);
            card(p, 1.6f, 2.6f, STAR8, 0f, 3f, 1f, PLAIN, 10, 0, false);
            card(p, 3f, 4f, GLOW, 0f, 4f, 0.9f, BLUE, 0, 0, true);
            EffectsManager.groundFractureDark(level, at(c, a, 0, 0, 0.6), 3.0, false);
            SeiranFx.sound(level, p, SoundEvents.ANVIL_LAND, 0.2f, 0.6f);
        }
        if (t == UPPER) upper(level, c, a, d, r);
        if (t == BLAST) blast(level, c, a, r);
        if (t > BLAST) after(level, c, a, v, t, r);
    }

    private static void aura(Run c, LivingEntity a, RandomSource r, boolean right, int t) {
        Vec3 fist = SeiranFx.limb(a, right ? 1 : 3, 1f);
        if (fist != null) {
            card(fist, 0.55f, 0.7f, GLOW, 0f, 1.6f, 0.9f, BLUE, 0, 0, true);
            if (t % 2 == 0) card(fist, 0.34f, 0.62f, STAR8, 0f, 2f, 0.95f, PLAIN, r.nextFloat() * 40, 0, false);
            if (t % 2 == 1) PhotonFx.blueFire(fist, 0.42f);
        }
        // blots of light over his back and shoulders
        if (t % 3 == 0) PhotonFx.blueFire(at(c, a, r.nextGaussian() * 0.22, 0.5 + r.nextDouble() * 0.8, 0.25 + r.nextGaussian() * 0.18), 0.42f);
        SeiranFx.fleck(r, at(c, a, r.nextGaussian() * 0.4, 0.3 + r.nextDouble() * 1.3, -0.1 + r.nextGaussian() * 0.35));
    }

    /** One of the twelve. side: 1 = the right arm, -1 = the left. */
    private static void strike(ClientLevel level, Run c, LivingEntity a, double d, char kind, int side, int i, RandomSource r) {
        Vec3 p = at(c, a, 0.08 * side, kind == 'U' ? 1.25 : kind == 'H' ? 1.0 : 1.15, d - 0.25);
        float k = 0.9f + 0.1f * (i % 3);
        double tip = 0.28 * side;
        switch (kind) {
            case 'U' -> {
                // thrown up over the target from under it, a second feather inside the first
                slash(at(c, a, 0.1 * side, 1.15, d - 0.15), dir(c, 0.12 * side, 0, 1), dir(c, tip, 1, 0), 1.45f * k, -112, 205, 1.0f, 14, 0f, 4.6f);
                slash(at(c, a, -0.05 * side, 1.25, d - 0.1), dir(c, -0.1 * side, 0, 1), dir(c, 0.1 * side, 1, -0.1), 1.0f * k, -95, 175, 0.62f, -10, 0.5f, 4.2f);
                wisp(at(c, a, 0, 1.3, d), dir(c, 0, 0, 1), dir(c, tip, 1, 0), 1.75f * k, -70, 150, 0.6f, 20, 1.0f, 7f);
                fan(p, dir(c, 0.1 * side, 1, 0.55), 2.3f, 1.6f, 0.1f, 4f, i % 4 < 2 ? SHARDS : SHARDS_B);
            }
            case 'H' -> {
                // the great fan from behind his head over the target and down
                slash(at(c, a, 0.1 * side, 0.95, 0.35), dir(c, 0.1 * side, 0, 1), dir(c, tip, 1, 0), 1.55f * k, 168, -205, 1.15f, 10, 0f, 5f);
                slash(at(c, a, -0.1 * side, 1.0, 0.4), dir(c, -0.1 * side, 0, 1), dir(c, 0.1 * side, 1, 0), 1.15f * k, 160, -185, 0.7f, -14, 0.4f, 4.4f);
                wisp(at(c, a, 0, 1.0, 0.4), dir(c, 0, 0, 1), dir(c, -tip, 1, 0), 2.1f * k, 160, -170, 0.7f, 16, 0.8f, 7f);
                wisp(at(c, a, 0, 1.1, 0.4), dir(c, 0.2, 0, 1), dir(c, tip, 1, 0), 1.8f * k, 150, -150, 0.5f, -16, 1.4f, 7f);
                fan(p, dir(c, 0, -0.15, 1), 2.2f, 1.5f, 0.2f, 4f, SHARDS_B);
                ground(level, at(c, a, 0, 0, d), c.fwd, 10);
            }
            default -> {
                // two blades laid flat, one over the other, right round to behind the target
                for (int q = 0; q < 2; q++)
                    slash(at(c, a, 0, 1.0 + 0.36 * q, 0.55), dir(c, 0, 0.16 - 0.3 * q, 1), dir(c, side, 0.1, 0), 1.45f + 0.2f * q, 160, -255, 0.5f, 62, 0.3f * q, 4.4f);
                wisp(at(c, a, 0, 1.2, 0.6), dir(c, 0, 0, 1), dir(c, side, 0.2, 0), 2.0f, 120, -220, 0.5f, 50, 0.8f, 6f);
            }
        }
        SrM1Fx.burst(level, p, 0.50f + 0.05f * (i % 3), r);
        // the streaks that go on beyond the target (not with the hooks), three white ones through the two of them
        if (kind != 'K') for (int q = 0; q < 5; q++) {
            double y = 0.75 + 0.17 * q, x = r.nextGaussian() * 0.14;
            BOLTS.add(new Bolt(at(c, a, x, y, d), at(c, a, x * 1.5, y + r.nextGaussian() * 0.05, d + 3.6 + r.nextDouble() * 2.2), 0.5f + 0.35f * r.nextFloat(), q % 2 == 0 ? RUSH : RUSH_B, now() + 0.15f * q, 4.6f));
        }
        for (int q = 0; q < 3; q++)
            BOLTS.add(new Bolt(at(c, a, 0.1 * (q - 1), 0.75 + 0.28 * q, -1.7), at(c, a, 0.1 * (q - 1), 0.75 + 0.28 * q, d + 1.1), 0.14f, RAY, now() + 0.2f * q, 4f));
        // the air he leaves behind: white veils
        for (int q = 0; q < 2; q++)
            fan(at(c, a, 0.25 * (q * 2 - 1), 0.35, -0.2), dir(c, 0.25 * (q * 2 - 1), 0.55 - 0.3 * q, -1), 1.7f + 0.5f * r.nextFloat(), 1.0f, 0.2f * q, 6f, WHITEINK);
        darts(r, p, kind == 'U' ? dir(c, 0, 1, 0.6) : kind == 'H' ? dir(c, 0, -0.1, 1) : dir(c, -side, 0.1, 0.6), 7, 1.0);
        DustFx.step(level, a, c.fwd.scale(-1), 6);
        if (i % 2 == 0) PhotonFx.blueImpact(p, 0.45f);
        blow(level, a, kind == 'H' ? 0.7f : 0.5f, 1.2f - 0.02f * i + 0.1f * r.nextFloat(), kind == 'H');
    }

    /** The one that stays in: the star, the dome of feathers, the white ring that runs out, black splinters. */
    private static void heavy(ClientLevel level, Run c, LivingEntity a, Vec3 p, Vec3 mid, RandomSource r) {
        SrM1Fx.burst(level, p, 1.25f, r);
        card(p, 2.0f, 3.6f, STAR8, 0f, 5f, 1f, PLAIN, 0, 0, false);
        ink(mid.add(0, 0.2, 0), 2.6f, 4f);
        for (int i = 0; i < 12; i++) {
            double g = Math.PI * 2 * i / 12 + r.nextDouble() * 0.25;
            fan(mid, dir(c, Math.cos(g), 0.35 + 0.75 * r.nextDouble(), Math.sin(g)), 2.5f + 0.9f * r.nextFloat(), 2.0f, 0.12f * (i % 3), 6f, i % 2 == 0 ? BURST : BURST_B);
        }
        for (int i = 0; i < 3; i++) card(p, 1.6f + i, 3.4f + 0.9f * i, NEEDLES, 0.2f + i, 5f, 1f, PLAIN, 31 * i, 0, false);
        card(mid, 1.2f, 4.6f, HALO, 0f, 9f, 1f, PLAIN, 0, 0, false);
        card(mid, 0.8f, 6.2f, HALO, 1.5f, 12f, 0.75f, PLAIN, 70, 0, false);
        for (int i = 0; i < 5; i++)
            BOLTS.add(new Bolt(p, p.add(dir(c, r.nextGaussian() * 0.4, 0.1 * i, 5 + i * 0.5)), 1.0f, i % 2 == 0 ? RUSH : RUSH_B, now() + 0.2f * i, 5.5f));
        darts(r, p, dir(c, 0, 0.5, 1), 30, 2.0);
        ground(level, at(c, a, 0, 0, 0.7), UP, 30);
        PhotonFx.blueImpact(p, 1.3f);
        Distortion.add(mid, c.fwd, 1.2f, 5.5f, now(), 12, 0.9f);
        blow(level, a, 1.5f, 0.6f, true);
        SeiranFx.sound(level, p, SoundEvents.WARDEN_SONIC_BOOM, 0.45f, 1.5f);
        SeiranFx.sound(level, p, SoundEvents.PLAYER_ATTACK_CRIT, 1.0f, 0.5f);
    }

    /** The fist stays where it is: the white wind goes round the two of them, the light gathers. */
    private static void held(ClientLevel level, Run c, LivingEntity a, Vec3 p, Vec3 mid, int t, RandomSource r) {
        boolean gather = t >= GATHER;
        Vec3 fist = SeiranFx.limb(a, 1, 1f);
        if (fist == null) fist = p;
        float pulse = 0.85f + 0.2f * Mth.sin(t * 1.9f);
        card(fist, 2.3f * pulse, 2.6f * pulse, GLOW, 0f, 2f, 0.75f, BLUE, 0, 0, true);
        card(fist, 0.9f * pulse, 1.3f * pulse, t % 2 == 0 ? STAR8 : STAR, 0f, 2f, 0.95f, PLAIN, t * 23, 0, false);
        if (t % 2 == 0) {
            // brush strokes of wind, each in a plane of its own
            double g = r.nextDouble() * Math.PI * 2, tilt = 0.25 + r.nextDouble() * 0.9;
            Vec3 x = dir(c, Math.cos(g), 0, Math.sin(g)), y = dir(c, -Math.sin(g) * Math.cos(tilt), Math.sin(tilt), Math.cos(g) * Math.cos(tilt));
            ARCS.add(new Arc(mid, x, y, 1.25f + 0.5f * r.nextFloat(), 1.9f + 0.6f * r.nextFloat(), r.nextFloat() * 6.28f, 3.6f + r.nextFloat() * 1.6f, 0.28f, 0.4f, GUST, WHITE, 0.95f, now(), 9f, false));
        }
        if (t % 4 == 1) {
            fan(mid, dir(c, r.nextGaussian(), 0.6 + r.nextDouble(), r.nextGaussian()), 2.2f, 1.6f, 0f, 5f, t % 8 == 1 ? BURST : BURST_B);
            if (t % 8 == 1) card(mid, 2.4f, 3.0f, CORONA, 0f, 4f, 0.6f, PLAIN, r.nextFloat() * 360, 0, false);
        }
        if (t % 6 == 0) {
            card(mid, 2.0f, 4.4f, HALO, 0f, 9f, 0.6f, PLAIN, r.nextFloat() * 360, 0, false);
            EffectsManager.shakeOnly(a.position(), 0.35f, 5);
            SeiranFx.sound(level, mid, SoundEvents.PLAYER_ATTACK_SWEEP, 0.4f, 1.5f);
        }
        if (t % 5 == 0) card(at(c, a, r.nextGaussian() * 0.8, 0.35, -0.6 + r.nextGaussian() * 0.7), 0.9f, 2.4f, CLOUD, 0f, 16, 0.4f, DUSTY, r.nextFloat() * 360, 0, false);
        PhotonFx.blueFire(fist, gather ? 1.5f : 1.0f);
        if (t == GATHER) {
            SeiranFx.sound(level, mid, SoundEvents.WARDEN_SONIC_CHARGE, 0.8f, 1.5f);
            DISCS.add(new Disc(at(c, a, 0, 0.05, 0.6), X, Z, 1.0f, 4.6f, CRATER, PLAIN, 1f, r.nextFloat() * 6, 0.02f, now(), 26f));
        }
        if (!gather) return;
        // drawn in from all round
        for (int i = 0; i < 4; i++) {
            Vec3 o = new Vec3(r.nextGaussian(), 0.2 + Math.abs(r.nextGaussian()) * 0.7, r.nextGaussian()).normalize();
            BOLTS.add(new Bolt(fist.add(o.scale(3.0)), fist.add(o.scale(0.3)), 0.22f, i % 2 == 0 ? RAY : RUSH, now(), 4f));
        }
        if (t % 3 == 0) {
            PhotonFx.lightCurtain(at(c, a, 0, 0, 0.6), 1.5f, 1f);
            SrCompassFx.lumps(c.ground, at(c, a, 0, 0, 0.6), 4, 0.07f, 0.15f, 0.06, 0.12, 0.004, 16, r);
        }
    }

    /** {where its orbit leans to, how much (degrees), height at first, at last, radius at last} of the five. */
    private static final float[][] ORBITS = {{0, 12, 0.1f, 0.2f, 3.1f}, {75, 22, 0.9f, 1.2f, 3.5f}, {150, 14, -0.4f, -0.35f, 3.9f}, {220, 24, 1.3f, 1.9f, 3.2f}, {290, 12, -0.3f, -0.1f, 4.5f}};

    /** Flat in the air: the dragons come out of the light and circle wider and wider, all the same way round. */
    private static void drill(ClientLevel level, Run c, LivingEntity a, int t, RandomSource r) {
        Vec3 o = at(c, a, 0, 1.05, 0.65);
        if (t == SPIN0) {
            for (int i = 0; i < ORBITS.length; i++) {
                float[] w = ORBITS[i];
                WYRMS.add(new Wyrm(now() + 0.7f * i, SPIN1 - SPIN0 + 4.5f - 0.7f * i, (float) Math.toRadians(72 * i), (float) Math.toRadians(25 - 1.5f * i), (float) Math.toRadians(w[0]), (float) Math.toRadians(w[1]),
                        1.5f, w[4], w[2], w[3], 2.15f, i % 2 == 0 ? 1.1f : 0.95f, o));
            }
            card(o, 3f, 5.5f, GLOW, 0f, 6f, 0.9f, BLUE, 0, 0, true);
            PhotonFx.lightColumn(at(c, a, 0, 0, 0.6), true);
            halo(o, 1.2f, 5.5f, 7f);
            Distortion.add(o, UP, 1.0f, 5f, now(), 12, 0.8f);
            SeiranFx.sound(level, o, SoundEvents.TRIDENT_RIPTIDE_3, 1.0f, 0.7f);
            SeiranFx.sound(level, o, SoundEvents.ENDER_DRAGON_GROWL, 0.35f, 1.7f);
            blow(level, a, 1.0f, 0.8f, true);
        }
        if (t % 2 == 1) {
            // blades of light standing round them
            double g = t * 0.9;
            Vec3 q = o.add(Math.cos(g) * 0.75, 0, Math.sin(g) * 0.75);
            BOLTS.add(new Bolt(q.add(0, -1.1, 0), q.add(0.15 * Math.cos(g), 1.7, 0.15 * Math.sin(g)), 0.55f, t % 4 == 1 ? RUSH : RUSH_B, now(), 4.5f));
            // the two of them are the drill: turns wound about the line between them
            slash(o, dir(c, 1, 0, 0), UP, 0.85f + 0.02f * (t - SPIN0), t * 67, 230, 0.5f, 70, 0f, 3.6f);
            wisp(at(c, a, 0, 1.0, 1.5), dir(c, 1, 0, 0), UP, 1.2f, t * 49, 260, 0.55f, 60, 0.3f, 6f);
        }
        // the wind along the ground
        float out = (t - SPIN0) / 16f;
        ARCS.add(wind(o.add(0, -0.9 + 0.25 * r.nextDouble(), 0), 1.4f + 1.8f * out, 2.0f + 2.8f * out, 2.6f, 0.32f, 0.35f, t % 3 == 0 ? ICE : WHITE, 0.8f, 0f, 7f, r));
        if (t % 3 == 0) {
            card(o.add(r.nextGaussian(), -0.8, r.nextGaussian()), 1.2f, 2.8f, CLOUD, 0f, 14, 0.35f, DUSTY, r.nextFloat() * 360, 0, false);
            SrM1Fx.burst(level, at(c, a, 0, 1.15, SrDragonSystem.plan(c.d0, t)[1] - 0.2), 0.45f, r);
            EffectsManager.shakeOnly(o, 0.5f, 4);
            SeiranFx.sound(level, o, SoundEvents.PLAYER_ATTACK_STRONG, 0.8f, 1.2f);
            SeiranFx.sound(level, o, SoundEvents.PLAYER_ATTACK_SWEEP, 0.8f, 0.7f + 0.04f * (t - SPIN0));
        }
        for (int i = 0; i < 3; i++) SeiranFx.fleck(r, o.add(r.nextGaussian() * 1.5, r.nextGaussian() * 0.8, r.nextGaussian() * 1.5));
    }

    /** Off the ground with everything: the target leaves. */
    private static void upper(ClientLevel level, Run c, LivingEntity a, double d, RandomSource r) {
        Vec3 p = at(c, a, 0.1, 1.7, d - 0.4), g = at(c, a, 0, 0, 0.6);
        slash(at(c, a, 0.1, 1.2, 0.5), dir(c, 0.1, 0, 1), dir(c, 0.2, 1, 0), 1.9f, -115, 225, 1.3f, 12, 0f, 5.5f);
        slash(at(c, a, -0.1, 1.4, 0.5), dir(c, -0.1, 0, 1), dir(c, 0, 1, 0), 1.3f, -100, 200, 0.8f, -12, 0.4f, 5f);
        SrM1Fx.burst(level, p, 1.1f, r);
        for (int i = 0; i < 5; i++) {
            Vec3 o = dir(c, r.nextGaussian() * 0.25, 0, r.nextGaussian() * 0.25);
            BOLTS.add(new Bolt(p.add(o), p.add(o.scale(1.5)).add(0, 7 + 1.5 * i, 0), 0.9f, i % 2 == 0 ? RUSH : RUSH_B, now() + 0.2f * i, 7f));
        }
        darts(r, p, UP, 24, 1.2);
        SrCompassFx.lumps(c.ground, g, 12, 0.28f, 0.60f, 0.22, 0.38, 0.026, 40, r);
        SrCompassFx.lumps(c.ground, g, 16, 0.10f, 0.24f, 0.26, 0.48, 0.030, 38, r);
        blow(level, a, 1.4f, 0.6f, true);
        SeiranFx.sound(level, p, SoundEvents.PLAYER_ATTACK_CRIT, 1.0f, 0.6f);
        SeiranFx.sound(level, p, SoundEvents.TRIDENT_RIPTIDE_2, 0.8f, 1.1f);
    }

    /** The dome of white, the wide blue ring, the light straight up, the ground in pieces. */
    private static void blast(ClientLevel level, Run c, LivingEntity a, RandomSource r) {
        Vec3 g = at(c, a, 0, 0.1, 0.6);
        for (int ring = 0; ring < 3; ring++) {
            int n = 16 - 3 * ring;
            for (int i = 0; i < n; i++) {
                double q = Math.PI * 2 * (i + 0.5 * ring) / n + r.nextDouble() * 0.12;
                Vec3 o = new Vec3(Math.cos(q), 0, Math.sin(q));
                fan(g.add(o.scale(1.4 - 0.45 * ring)), o.scale(0.95 - 0.30 * ring).add(0, 0.55 + 0.45 * ring, 0), 4.2f + 1.5f * r.nextFloat(), 2.2f, 0.25f * ring, 8f, ring == 1 && i % 2 == 0 ? (i % 4 == 0 ? BURST : BURST_B) : WHITEINK);
            }
        }
        // soft white under the ink: the bowl of light itself
        for (int i = 0; i < 14; i++) {
            double q = Math.PI * 2 * i / 14;
            Vec3 o = new Vec3(Math.cos(q), 0, Math.sin(q));
            CARDS.add(new Card(g.add(o.scale(0.5)), o.scale(0.8).add(0, 0.75, 0).normalize(), 2.6f, 5.4f, 0.75f, VEIL, WHITE, 0.95f, 0, now() + 0.1f + 0.15f * (i % 3), 10f, false));
        }
        card(g.add(0, 1.0, 0), 5f, 9f, GLOW, 0f, 8f, 1f, new float[]{0.55f, 0.75f, 1f}, 0, 0, true);
        card(g.add(0, 1.3, 0), 7f, 11f, GLOW, 1f, 11f, 0.7f, BLUE, 0, 0, true);
        card(g.add(0, 1.4, 0), 4f, 6.5f, STAR8, 0f, 5f, 1f, PLAIN, 0, 0, false);
        // the blue ring, flat and wide, at the height of his head; white ones on the ground
        for (int i = 0; i < 2; i++) ARCS.add(wind(g.add(0, 1.6 - 0.25 * i, 0), 1.8f, 6.6f - i, 6.283f, 1.5f, 0.12f, DEEP, 1f, 0.5f * i, 8f, r));
        for (int i = 0; i < 3; i++) ARCS.add(wind(g.add(0, 0.1 + 0.12 * i, 0), 1.2f, 5.0f + 1.4f * i, 5.8f, 0.7f, 0.4f, WHITE, 0.95f, 0.7f * i, 10f + 2 * i, r));
        for (int i = 0; i < 10; i++) {
            Vec3 o = new Vec3(r.nextGaussian() * 0.8, 0, r.nextGaussian() * 0.8);
            BOLTS.add(new Bolt(g.add(o), g.add(o.scale(1.7)).add(0, 6 + r.nextDouble() * 6, 0), 0.35f + 0.5f * r.nextFloat(), i % 3 == 0 ? RAY : i % 3 == 1 ? RUSH : RUSH_B, now() + 0.15f * i, 8f));
        }
        DISCS.add(new Disc(g.subtract(0, 0.055, 0), X, Z, 3f, 8.5f, CRATER, PLAIN, 1f, r.nextFloat() * 6.28f, 0f, now(), 30f));
        SrCompassFx.lumps(c.ground, g, 16, 0.35f, 0.80f, 0.24, 0.46, 0.024, 50, r);
        SrCompassFx.lumps(c.ground, g, 26, 0.10f, 0.28f, 0.28, 0.55, 0.030, 46, r);
        EffectsManager.groundFractureDark(level, g, 4.5, false);
        if (!c.ground.isAir()) {
            var grit = new BlockParticleOption(ParticleTypes.BLOCK, c.ground);
            for (int i = 0; i < 90; i++)
                level.addParticle(grit, g.x + r.nextGaussian() * 1.8, g.y + 0.1, g.z + r.nextGaussian() * 1.8, r.nextGaussian() * 0.3, 0.3 + r.nextDouble() * 0.6, r.nextGaussian() * 0.3);
        }
        PhotonFx.lightBurst(g.add(0, 0.3, 0));
        PhotonFx.lightColumn(g, true);
        PhotonFx.lightCurtain(g, 2.4f, 1.6f);
        darts(r, g.add(0, 0.6, 0), UP, 40, 2.4);
        Distortion.add(g.add(0, 0.8, 0), UP, 2.0f, 9f, now(), 18, 1f);
        blow(level, a, 2.1f, 0.5f, true);
        SeiranFx.sound(level, g, SoundEvents.DRAGON_FIREBALL_EXPLODE, 1.0f, 0.7f);
        SeiranFx.sound(level, g, SoundEvents.LIGHTNING_BOLT_IMPACT, 0.7f, 0.8f);
        SeiranFx.sound(level, g, SoundEvents.WARDEN_SONIC_BOOM, 0.6f, 0.9f);
    }

    /** He crouches in the hole, the dust stands over it, the wind runs off; the target comes down. */
    private static void after(ClientLevel level, Run c, LivingEntity a, LivingEntity v, int t, RandomSource r) {
        Vec3 g = at(c, a, 0, 0.1, 0.6);
        int q = t - BLAST;
        if (q <= 12 && q % 2 == 0) {
            BOLTS.add(new Bolt(g, g.add(0, 11 - 0.4 * q, 0), 0.8f - 0.05f * q, q % 4 == 0 ? RAY : RUSH, now(), 4f));
            PhotonFx.lightCurtain(g, 2.2f + 0.15f * q, 1.1f);
        }
        if (q <= 16 && q % 4 == 0) ARCS.add(wind(g.add(0, 0.2, 0), 1.6f, 6.0f + 0.2f * q, 4.6f, 0.5f, 0.35f, q % 8 == 0 ? ICE : WHITE, 0.7f, 0f, 12f, r));
        // grey dust, rising behind him rather than over him
        if (q >= 2 && q <= 16 && q % 2 == 0)
            card(at(c, a, r.nextGaussian() * 0.9, 1.2 + 0.22 * q, -1.0 - r.nextDouble()), 1.4f, 3.6f, CLOUD, 0f, 20 + r.nextInt(8), 0.38f, DUSTY, r.nextFloat() * 360, 0, false);
        if (t < 130) for (int i = 0; i < 2; i++) {
            double w = r.nextDouble() * Math.PI * 2, o = r.nextDouble() * 4;
            SeiranFx.fleck(r, g.add(Math.cos(w) * o, 0.2 + r.nextDouble() * 1.6, Math.sin(w) * o));
        }
        if (v == null) return;
        // up in the air: a thread of light it falls out of
        if (t < LAND - 8 && t % 2 == 0) {
            card(v.position().add(0, 0.9, 0), 0.9f, 1.6f, GLOW, 0f, 4f, 0.6f, BLUE, 0, 0, true);
            PhotonFx.blueEmbers(v.position().add(0, 0.9, 0), 0.8f);
        }
        if (t == LAND) {
            BlockState under = SeiranFx.groundAt(level, v.position());
            for (int i = 0; i < 8; i++) {
                double w = Math.PI * 2 * i / 8;
                DustFx.burst(level, v.position().add(Math.cos(w) * 0.6, 0.1, Math.sin(w) * 0.6), new Vec3(Math.cos(w), 0.3, Math.sin(w)), under, 2);
            }
            EffectsManager.shakeOnly(v.position(), 0.6f, 6);
            SeiranFx.sound(level, v.position(), SoundEvents.PLAYER_BIG_FALL, 1.0f, 0.7f);
            SeiranFx.sound(level, v.position(), SoundEvents.GENERIC_EXPLODE, 0.35f, 1.4f);
        }
    }

    /** The white of the blast over the screen, three ticks of it. */
    @SubscribeEvent
    public static void onGui(RenderGuiEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        Run run = mc.player == null ? null : RUNS.get(mc.player.getId());
        if (run == null || run.target < 0 || run.t < BLAST || run.t > BLAST + 4 || !CombatConfig.get().cinematicCamera) return;
        float al = Mth.clamp(1 - (run.t + event.getPartialTick() - BLAST) / 3.5f, 0f, 1f) * 0.5f;
        if (al > 0.02f) event.getGuiGraphics().fill(0, 0, event.getGuiGraphics().guiWidth(), event.getGuiGraphics().guiHeight(), (int) (al * 255) << 24 | 0xE4F2FF);
    }

    // ================================================================== the dragons
    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || WYRMS.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        float time = now() + event.getPartialTick();
        WYRMS.removeIf(w -> time - w.born > w.life || w.born - time > 40);
        Vec3 cam = event.getCamera().getPosition();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        resync();
        for (Wyrm w : WYRMS) draw(buffers, event.getPoseStack().last(), cam, w, time - w.born);
    }

    /** 0 .. 1: how wide its orbit has opened. */
    private static float open(Wyrm w, float age) {
        float k = 1 - Mth.clamp(age / w.life, 0f, 1f);
        return 1 - k * k * k;
    }

    /** The point of its orbit at the angle g, at the moment 'age' (the orbit widens: the tail trails on a narrower turn). */
    private static Vec3 orbit(Wyrm w, float g, float age) {
        float k = open(w, age);
        double r = Mth.lerp(k, w.r0, w.r1) + 0.16 * Math.sin(g * 3 + w.node), h = Mth.lerp(k, w.h0, w.h1) + 0.18 * Math.sin(g * 2.3 + w.node * 2);
        return w.centre.add(Math.cos(g) * r, h + Math.sin(g - w.node) * r * Math.sin(w.lean), Math.sin(g) * r);
    }

    private static void draw(MultiBufferSource.BufferSource buffers, PoseStack.Pose pose, Vec3 cam, Wyrm w, float age) {
        if (age < 0) return;
        float al = Mth.clamp(age / 1.5f, 0f, 1f) * Mth.clamp((w.life - age) / 3.5f, 0f, 1f), grown = Mth.clamp(age / 5f, 0.15f, 1f);
        if (al < 0.02f) return;
        // two drawings in turn: the jaws open and close
        RenderType type = RenderType.entityTranslucentEmissive(((int) (age / 2.2f) & 1) == 0 ? WYRM : WYRM_B);
        VertexConsumer vc = buffers.getBuffer(type);
        float head = w.phase + w.speed * age;
        // as tall as it is long: the whole animal grows with its turn
        double tall = w.width * w.length * Mth.lerp(open(w, age), w.r0, w.r1) / 4.4 * grown;
        int n = 44;
        Vec3 pa = null, pb = null;
        float pu = 0;
        for (int i = 0; i <= n; i++) {
            float u = i / (float) n, back = w.length * grown * (1 - u), g = head - back, then = age - back / w.speed * 0.5f;
            Vec3 p = orbit(w, g, then), along = orbit(w, g + 0.03f, then).subtract(p).normalize();
            // upright, leaning out a little, so that it is seen from above and from the side alike
            Vec3 out = p.subtract(w.centre).multiply(1, 0, 1).normalize(), up = UP.scale(0.86).subtract(out.scale(0.5));
            up = up.subtract(along.scale(up.dot(along))).normalize().scale(0.5 * tall);
            Vec3 a = p.add(up).subtract(cam), b = p.subtract(up).subtract(cam);
            if (pa != null) {
                float u0 = Mth.clamp(pu, 0.002f, 0.998f), u1 = Mth.clamp(u, 0.002f, 0.998f);
                SeiranFx.v(vc, pose.pose(), pose.normal(), pa, u0, 0.004f, 1f, 1f, 1f, al);
                SeiranFx.v(vc, pose.pose(), pose.normal(), pb, u0, 0.996f, 1f, 1f, 1f, al);
                SeiranFx.v(vc, pose.pose(), pose.normal(), b, u1, 0.996f, 1f, 1f, 1f, al);
                SeiranFx.v(vc, pose.pose(), pose.normal(), a, u1, 0.004f, 1f, 1f, 1f, al);
            }
            pa = a;
            pb = b;
            pu = u;
        }
        buffers.endBatch(type);
    }
}
