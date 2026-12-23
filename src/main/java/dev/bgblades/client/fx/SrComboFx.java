package dev.bgblades.client.fx;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.bgblades.BGBlades;
import dev.bgblades.combat.SrBarrageSystem;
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
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import yesman.epicfight.config.ClientConfig;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import static dev.bgblades.combat.SrBarrageSystem.*;

/**
 * Seiran's combo (ability 1, 0.66) on the client: where the two stand (the tables of SrBarrageSystem, applied every tick
 * here so that nothing jerks) and all its effects, after the user's reference video - flat inked cyan shapes with a blue
 * rim and an indigo outline: brush strokes swept round the two of them that fray into violet threads, ragged stars with
 * thin violet rays, fans of splinters, sheaves of dashes for the flurry, black blots behind the heavy blows, and the pale
 * crown torn off the ground by the last one. Textures: tools/srcombogen.py.
 * Positions are given in the pair's frame: x = his right, y = up, z = forward (from his feet).
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, value = Dist.CLIENT)
public final class SrComboFx {
    static final ResourceLocation SLASH = SeiranFx.tex("sr_slash"), SLASH_B = SeiranFx.tex("sr_slash_b"), WISP = SeiranFx.tex("sr_wisp"),
            RUSH = SeiranFx.tex("sr_rush"), RUSH_B = SeiranFx.tex("sr_rush_b"), STAR = SeiranFx.tex("sr_star"), STAR_B = SeiranFx.tex("sr_star_b"),
            NOVA = SeiranFx.tex("sr_nova"), NOVA_B = SeiranFx.tex("sr_nova_b"), NEEDLES = SeiranFx.tex("sr_needles"), SHARDS = SeiranFx.tex("sr_shards"),
            SHARDS_B = SeiranFx.tex("sr_shards_b"), INK = SeiranFx.tex("sr_inkblot"), HALO = SeiranFx.tex("sr_halo"), CROWN = SeiranFx.tex("sr_crown"),
            GUST = SeiranFx.tex("sr_brush"), GLOW = SeiranFx.tex("sr_glow"), CLOUD = SeiranFx.tex("sr_cloud");
    static final float[] RED = {0.95f, 0.02f, 0.08f}, PLAIN = {1f, 1f, 1f}, GREY = {0.78f, 0.78f, 0.82f};

    private SrComboFx() {}

    // ================================================================== who, where
    private static final class Combo {
        final int owner, target;
        final Vec3 origin, fwd;
        final double d0;
        int t;

        Combo(int owner, int target, Vec3 origin, Vec3 fwd, double d0) {
            this.owner = owner;
            this.target = target;
            this.origin = origin;
            this.fwd = fwd;
            this.d0 = d0;
        }
    }

    private static final Map<Integer, Combo> COMBOS = new HashMap<>();

    /** The move starts (target -1: nothing in reach, into the air). */
    static void start(ClientLevel level, int owner, int target) {
        if (!(level.getEntity(owner) instanceof LivingEntity a)) return;
        Entity v = target < 0 ? null : level.getEntity(target);
        Vec3 fwd = SeiranFx.fwd(a);
        double d0 = 1.0;
        if (v != null) {
            Vec3 d = v.position().subtract(a.position()).multiply(1, 0, 1);
            d0 = d.length();
            if (d0 > 0.03) fwd = d.normalize();
        }
        COMBOS.put(owner, new Combo(owner, target, a.position(), fwd, d0));
    }

    static void end(int owner) {
        COMBOS.remove(owner);
    }

    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || mc.isPaused()) return;
        if (mc.level == null) {
            COMBOS.clear();
            plainTarget(false);
            return;
        }
        plainTarget(mc.player != null && (COMBOS.containsKey(mc.player.getId()) || SrM1Fx.busy(mc.player.getId()) || SrRushFx.busy(mc.player.getId())
                || SrCompassFx.busy(mc.player.getId()) || SrDragonFx.busy(mc.player.getId()) || SrAirFx.busy(mc.player.getId()) || SrPunishFx.busy(mc.player.getId()) || SrRuinFx.busy(mc.player.getId()) || SrLegsFx.busy(mc.player.getId()) || SrNovaFx.busy(mc.player.getId()) || NullComboFx.busy(mc.player.getId()) || NullPullFx.busy(mc.player.getId()) || NullShotFx.busy(mc.player.getId()) || NullCounterFx.busy(mc.player.getId())));
        Iterator<Combo> it = COMBOS.values().iterator();
        while (it.hasNext()) {
            Combo c = it.next();
            int t = ++c.t;
            boolean miss = c.target < 0;
            SeiranFx.heat(c.owner);
            if (!(mc.level.getEntity(c.owner) instanceof LivingEntity a) || !a.isAlive() || t > (miss ? MISS_LEN : LEN)) {
                it.remove();
                continue;
            }
            LivingEntity v = !miss && mc.level.getEntity(c.target) instanceof LivingEntity le && le.isAlive() ? le : null;
            if (!miss) place(mc, c, a, v, t);
            play(mc.level, c, a, v, t, miss);
        }
    }

    /** Every frame: nobody is red while the move beats it. */
    static void unred(ClientLevel level) {
        for (Combo c : COMBOS.values()) if (c.target >= 0 && level.getEntity(c.target) instanceof LivingEntity v) v.hurtTime = 0;
    }

    private static boolean[] guides;

    /** Epic Fight's red outline and arrow on the target are put away while he does the move, then set back. */
    static void plainTarget(boolean on) {
        if (on == (guides != null)) return;
        if (on) {
            guides = new boolean[]{ClientConfig.enableTargetEntityGuide, ClientConfig.showTargetIndicator};
            ClientConfig.enableTargetEntityGuide = ClientConfig.showTargetIndicator = false;
            bars = ClientConfig.healthBarVisibility;
            ClientConfig.healthBarVisibility = ClientConfig.HealthBarVisibility.NONE;
        } else {
            ClientConfig.enableTargetEntityGuide = guides[0];
            ClientConfig.showTargetIndicator = guides[1];
            ClientConfig.healthBarVisibility = bars;
            guides = null;
        }
    }

    private static ClientConfig.HealthBarVisibility bars;

    /** The player walks his own part of the plan, the target is drawn at its distance from him. */
    private static void place(Minecraft mc, Combo c, LivingEntity a, LivingEntity v, int t) {
        if (a == mc.player) {
            double along = a.position().subtract(c.origin).dot(c.fwd);
            double[] next = SrBarrageSystem.plan(c.d0, t + 1);
            double step = Mth.clamp(next[0] - along, -0.5, 1.3);
            // the target held back by a wall: he does not walk into it
            if (v != null && step > 0) step = Mth.clamp(v.position().subtract(a.position()).dot(c.fwd) - next[1] + 0.45, 0, step);
            Vec3 d = c.fwd.scale(step);
            a.setDeltaMovement(d.x, Math.min(0, a.getDeltaMovement().y), d.z);
            // while the camera is not the player (the orbit) vanilla no longer sends his position
            if (mc.getCameraEntity() != a) mc.player.connection.send(new net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.PosRot(
                    a.getX(), a.getY(), a.getZ(), a.getYRot(), a.getXRot(), a.onGround()));
        }
        // none of the red of the hurt: a blow lands every few ticks, the target would be red all along
        if (v != null) v.hurtTime = 0;
        if (v != null && v != mc.player) {
            double[] now = SrBarrageSystem.plan(c.d0, t);
            Vec3 to = a.position().add(c.fwd.scale(now[1]));
            Vec3 by = new Vec3(to.x - v.getX(), 0, to.z - v.getZ());
            if (by.lengthSqr() < 9 && mc.level.noCollision(v, v.getBoundingBox().move(by).deflate(1e-3))) v.setPos(to.x, v.getY(), to.z);
        }
    }

    // ================================================================== the blows
    /** A point of the pair's frame at this tick. */
    private static Vec3 at(Combo c, LivingEntity a, double x, double y, double z) {
        return a.position().add(dir(c, x, y, z));
    }

    private static Vec3 dir(Combo c, double x, double y, double z) {
        return new Vec3(-c.fwd.z * x + c.fwd.x * z, y, c.fwd.x * x + c.fwd.z * z);
    }

    private static void play(ClientLevel level, Combo c, LivingEntity a, LivingEntity v, int t, boolean miss) {
        RandomSource r = level.random;
        double d = miss ? 1.0 : SrBarrageSystem.plan(c.d0, t)[1];
        if (t == 2 || t == 14 || t == 33 || t == 38 || t == 47 || t == 57) SeiranFx.sound(level, a.position(), SoundEvents.PLAYER_ATTACK_SWEEP, 0.6f, t == 57 ? 0.6f : 1.1f);
        if (t == 2 || t == 15 || t == 34 || t == 57) DustFx.step(level, a, c.fwd.scale(-1), 7);
        if (!miss && t > FIN + 2 && t <= FIN + 12) {
            // skidding away on its heels
            ground(level, at(c, a, 0, 0, d - 0.3), c.fwd.scale(-1), t < FIN + 8 ? 7 : 4);
        }
        // ---- the drawings, each at its moment of the video (0.102)
        paint(c, a, d, t, miss);
        // ---- what is heard and felt, and the earth
        switch (t) {
            case H1 -> blow(level, a, 0.45f, 1.25f, false);
            case H2 -> {
                ground(level, at(c, a, 0, 0, d), c.fwd, 8);
                blow(level, a, 0.5f, 1.1f, false);
            }
            case RAM -> {
                if (miss) return;
                ground(level, at(c, a, 0, 0, d), c.fwd, 16);
                blow(level, a, 0.95f, 0.9f, true);
            }
            case RISE -> {
                ground(level, at(c, a, 0, 0, 0.6), dir(c, 0, 1, 0), 10);
                blow(level, a, 0.8f, 0.95f, true);
            }
            case KICK1 -> blow(level, a, 0.6f, 1.05f, false);
            case KICK2 -> blow(level, a, 0.65f, 1.0f, false);
            case KICK3 -> blow(level, a, 0.7f, 0.95f, false);
            case FLIP -> {
                ground(level, at(c, a, 0, 0, d - 0.2), dir(c, 0, 1, 0), 10);
                blow(level, a, 0.95f, 0.85f, true);
            }
            case FIN -> {
                Vec3 g = at(c, a, 0, 0.02, 0.35);
                ground(level, at(c, a, 0, 0, 0.6), dir(c, 0, 1, 0), 30);
                BlockState under = SeiranFx.groundAt(level, a.position());
                for (int i = 0; i < 5; i++) {
                    double q = Math.PI * 2 * i / 5;
                    Vec3 out = new Vec3(Math.cos(q), 0.25, Math.sin(q));
                    DustFx.burst(level, g.add(out.scale(1.3)), out, under, 2);
                }
                blow(level, a, 1.5f, 0.7f, true);
                SeiranFx.sound(level, g, SoundEvents.LIGHTNING_BOLT_IMPACT, 0.35f, 1.5f);
            }
            default -> {
                if (t >= RUSH0 && t <= RUSH1 && !miss) {
                    EffectsManager.shakeOnly(a.position(), 0.35f, 4);
                    SeiranFx.sound(level, a.position(), SoundEvents.PLAYER_ATTACK_STRONG, 0.7f, 1.1f + 0.1f * r.nextFloat());
                    SeiranFx.sound(level, a.position(), SoundEvents.FIREWORK_ROCKET_BLAST, 0.35f, 1.5f);
                }
            }
        }
    }

    /** Ticks from now to the drawing 'frame' of the video (30 a second; the clip runs a moment behind its keys), -1 if it is not of this tick. */
    private static float due(int t, float frame) {
        float at = frame / 1.5f + 1.67f + 0.25f;
        return (int) at == t ? at - t : -1f;
    }

    /** Every effect of the video, where it is and when: x towards the eye (his right), y up, z ahead; measured in blocks on the two bodies. */
    private static void paint(Combo c, LivingEntity a, double d, int t, boolean miss) {
        float f;
        SrPaintFx.floor = a.getY();
        // ---- 4: the first blow: low round from behind him, before him, up behind the target
        if ((f = due(t, 4)) >= 0) {
            SrPaintFx.stroke(SrPaintFx.STROKE_A, at(c, a, 0, 0.62, 0.25), dir(c, -0.05, 0.16, 1), dir(c, 1, -0.30, 0), 1.95, 188, -212, 0.90, f);
            SrPaintFx.light(at(c, a, 0.3, 0.8, d), 5.5, f, 4);
        }
        if ((f = due(t, 5)) >= 0) SrPaintFx.burst(SrPaintFx.STAR, at(c, a, 0.25, 0.80, d - 0.35), 2.7, 0, f);
        // the smoke it leaves behind the target
        if ((f = due(t, 7)) >= 0) SrPaintFx.stroke(SrPaintFx.STROKE_B, at(c, a, -0.1, 1.0, d), dir(c, 0.1, 0, 1), dir(c, 0, 1, 0), 0.85, -60, 210, 0.8, f, 6, 1.0f, 1f);
        // ---- 10: up behind the target and over it; a second stroke straight through
        if ((f = due(t, 10)) >= 0) {
            SrPaintFx.stroke(SrPaintFx.STROKE_C, at(c, a, 0, 1.12, d - 0.05), dir(c, 0.15, 0, 1), dir(c, 0, 1, 0), 1.05, -72, 205, 0.95, f, 0, 1.05f, 1f);
            SrPaintFx.stroke(SrPaintFx.STROKE_B, at(c, a, 0.05, 0.98, d - 0.35), dir(c, 0.2, 0.32, 1), dir(c, 1, -0.10, 0), 1.25, -12, 200, 0.55, f, 0, 1.15f, 1f);
            SrPaintFx.light(at(c, a, 0.3, 1.0, d), 5.5, f, 5);
        }
        if ((f = due(t, 11)) >= 0) SrPaintFx.burst(SrPaintFx.STAR_B, at(c, a, 0.25, 0.85, d - 0.55), 2.9, 25, f);
        if ((f = due(t, 14)) >= 0) SrPaintFx.stroke(SrPaintFx.STROKE_A, at(c, a, -0.1, 1.1, d), dir(c, 0.1, 0, 1), dir(c, 0, 1, 0), 0.95, -70, 190, 0.95, f, 6, 0.9f, 1f);
        if (miss) return;
        // ---- 21-29: the flurry: two fists at a time, high and low
        for (int i = 0; i < 7; i++) if ((f = due(t, 21.5f + i)) >= 0) {
            double y = new double[]{1.42, 0.62, 1.12, 1.50, 0.80, 1.30, 0.95}[i], y2 = new double[]{0.55, 1.30, 0.40, 0.70, 1.45, 0.45, 1.42}[i], back = i < 3 ? -0.55 : -1.35, on = i < 3 ? 0.55 : 1.0;
            SrPaintFx.beam(i % 2 == 0 ? SrPaintFx.RUSH : SrPaintFx.RUSH_B, at(c, a, 0.25, y - 0.05, back), at(c, a, 0.2, y, d + on), 0.95, f);
            SrPaintFx.beam(i % 2 == 0 ? SrPaintFx.RUSH_B : SrPaintFx.RUSH, at(c, a, 0.35, y2 - 0.08, back + 0.3), at(c, a, 0.3, y2, d + on - 0.25), 0.80, f + 0.3f);
            if (i == 0 || i == 4) SrPaintFx.light(at(c, a, 0.4, 1.0, d), 6, f, 4);
            if (i == 2 || i == 4) SrPaintFx.up(SrPaintFx.SPRAY, at(c, a, 0.1, 0.8, d + 0.1), dir(c, 0, i == 2 ? 0.75 : 0.25, 1), 1.9, 1.9, f);
        }
        // ---- 28-34: the ram: everything bursts out behind the target
        if ((f = due(t, 27.5f)) >= 0) SrPaintFx.up(SrPaintFx.FAN, at(c, a, 0.1, 0.8, d + 0.15), dir(c, 0, 1.0, 0.75), 2.2, 2.0, f);
        if ((f = due(t, 29)) >= 0) {
            SrPaintFx.up(SrPaintFx.SPRAY, at(c, a, 0.05, 0.85, d), dir(c, 0, 0.42, 1), 3.7, 3.9, f);
            SrPaintFx.beam(SrPaintFx.TONGUE, at(c, a, 0, 0.80, d + 0.15), at(c, a, 0, 1.10, d + 3.4), 1.5, f);
            SrPaintFx.beam(SrPaintFx.TONGUE, at(c, a, 0.1, 0.65, d + 0.15), at(c, a, 0.2, 0.75, d + 2.6), 1.1, f + 0.6f);
            SrPaintFx.light(at(c, a, 0.2, 1.0, d + 1), 7, f, 5);
        }
        // ---- 39: the great C: down from above him, under the two, up on the far side; feathers up at the target
        if ((f = due(t, 38.8f)) >= 0) {
            SrPaintFx.stroke(SrPaintFx.STROKE_A, at(c, a, 0.1, 1.05, 0.40), dir(c, 0.05, 0, 1), dir(c, -0.75, 0.52, 0), 1.95, 122, 258, 0.95, f, 0, 1.0f, 1f);
            SrPaintFx.up(SrPaintFx.FAN, at(c, a, 0.15, 0.62, d - 0.05), dir(c, 0, 1, 0.50), 3.0, 2.9, f);
            SrPaintFx.up(SrPaintFx.FAN, at(c, a, 0.2, 0.62, d + 0.05), dir(c, 0, 0.35, 1), 2.1, 2.0, f + 0.2f);
            SrPaintFx.burst(SrPaintFx.STAR_B, at(c, a, 0.25, 0.72, d - 0.1), 1.9, 70, f);
            SrPaintFx.light(at(c, a, 0.3, 0.9, d), 7, f, 6);
        }
        if ((f = due(t, 41.5f)) >= 0) {
            SrPaintFx.up(SrPaintFx.SPRAY, at(c, a, 0, 0.8, d), dir(c, 0, 1, 0.6), 3.7, 3.7, f);
            SrPaintFx.beam(SrPaintFx.TONGUE, at(c, a, 0, 0.75, d + 0.4), at(c, a, 0, 0.95, d + 3.0), 1.0, f);
        }
        // ---- 49: the spinning kick: low round again, its head licking up behind the target
        if ((f = due(t, 48.8f)) >= 0) {
            SrPaintFx.stroke(SrPaintFx.STROKE_B, at(c, a, 0, 0.52, 0.10), dir(c, 0, 0.20, 1), dir(c, 1, -0.28, 0), 1.70, 190, -215, 0.80, f);
            SrPaintFx.burst(SrPaintFx.STAR, at(c, a, 0.25, 0.62, d - 0.35), 2.7, 50, f);
            SrPaintFx.light(at(c, a, 0.3, 0.8, d), 5.5, f, 4);
        }
        if ((f = due(t, 50.8f)) >= 0) SrPaintFx.stroke(SrPaintFx.STROKE_C, at(c, a, 0.05, 0.85, d - 0.25), dir(c, 0.1, 0.1, 1), dir(c, 0.2, 1, 0), 0.72, -110, 190, 0.70, f, 1, 1.4f, 1f);
        // ---- 58: the kick in the air
        if ((f = due(t, 57.8f)) >= 0) {
            SrPaintFx.stroke(SrPaintFx.STROKE_A, at(c, a, 0, 0.70, 0.25), dir(c, 0, 0.35, 1), dir(c, 0.85, -0.55, 0), 1.65, 192, -225, 0.75, f);
            SrPaintFx.burst(SrPaintFx.NOVA, at(c, a, 0.25, 0.78, d - 0.1), 2.3, 15, f);
            SrPaintFx.light(at(c, a, 0.3, 0.9, d), 5.5, f, 4);
        }
        if ((f = due(t, 59.6f)) >= 0) SrPaintFx.stroke(SrPaintFx.STROKE_C, at(c, a, 0.05, 0.90, d - 0.05), dir(c, 0.1, 0, 1), dir(c, 0.1, 1, 0), 0.76, -85, 205, 0.75, f, 1, 1.4f, 1f);
        // ---- 64: the leg whipped up: the widest round, the star with its feathers up
        if ((f = due(t, 63.8f)) >= 0) {
            SrPaintFx.stroke(SrPaintFx.STROKE_B, at(c, a, 0, 0.60, 0.0), dir(c, 0, 0.12, 1), dir(c, 1, -0.32, 0), 2.0, 195, -215, 0.95, f, 0, 1.1f, 1f);
            SrPaintFx.burst(SrPaintFx.STAR_B, at(c, a, 0.25, 0.80, d - 0.2), 3.0, 0, f);
            SrPaintFx.up(SrPaintFx.FAN, at(c, a, 0.2, 0.80, d - 0.2), dir(c, 0, 1, 0.15), 1.7, 1.8, f);
            SrPaintFx.light(at(c, a, 0.3, 0.9, d), 5.5, f, 4);
        }
        if ((f = due(t, 66)) >= 0) SrPaintFx.stroke(SrPaintFx.STROKE_C, at(c, a, 0.05, 0.85, d - 0.35), dir(c, 0.1, 0.1, 1), dir(c, 0.15, 1, 0), 0.80, -95, 185, 0.78, f, 1, 1.2f, 1f);
        // ---- 70: over backwards: two strokes one inside the other, up on the far side and over him; the widest burst
        if ((f = due(t, 70)) >= 0) SrPaintFx.stroke(SrPaintFx.STROKE_C, at(c, a, -0.05, 1.25, 0.75), dir(c, 0.05, 0, 1), dir(c, 0, 1, 0), 1.58, -62, 212, 0.95, f, 0, 0.95f, 1f);
        if ((f = due(t, 71)) >= 0) {
            SrPaintFx.burst(SrPaintFx.NOVA_B, at(c, a, 0.25, 0.72, d - 0.1), 3.7, 0, f);
            SrPaintFx.stroke(SrPaintFx.STROKE_A, at(c, a, 0.05, 1.15, 0.90), dir(c, 0.05, 0, 1), dir(c, 0, 1, 0), 1.02, -58, 190, 0.68, f, 0, 1.05f, 1f);
            SrPaintFx.light(at(c, a, 0.3, 1.0, d), 7.5, f, 5);
        }
        if ((f = due(t, 74.5f)) >= 0) SrPaintFx.stroke(SrPaintFx.STROKE_B, at(c, a, -0.1, 1.25, 0.8), dir(c, 0.05, 0, 1), dir(c, 0, 1, 0), 1.45, -50, 180, 1.1, f, 6, 0.8f, 1f);
        // ---- 86: the last right
        if ((f = due(t, 86)) >= 0) {
            SrPaintFx.burst(SrPaintFx.NOVA, at(c, a, 0.25, 0.85, d - 0.2), 3.5, 0, f);
            SrPaintFx.light(at(c, a, 0.3, 1.0, d), 9, f, 7);
        }
        if ((f = due(t, 87)) >= 0) {
            // the stroke over their heads, from the ground on the far side to high behind him
            SrPaintFx.stroke(SrPaintFx.STROKE_B, at(c, a, 0, 0.62, 0.85), dir(c, 0.10, -0.26, 1), dir(c, 0.55, 0.50, 0), 2.35, -34, 210, 0.70, f, 0, 0.9f, 1f);
            SrPaintFx.up(SrPaintFx.FAN, at(c, a, -0.2, 0.85, d - 0.1), dir(c, 0, 1, 0.05), 2.1, 3.0, f);
            SrPaintFx.up(SrPaintFx.DUST, at(c, a, 0.35, -0.03, -0.75), dir(c, 0, 1, 0), 1.2, 2.6, f);
            for (int i = 0; i < 4; i++)
                SrPaintFx.stroke(SrPaintFx.WIND, at(c, a, 0, 0.15 + 0.42 * i, 0.5), dir(c, 0, 0.05 * i, 1), dir(c, 1, 0.04, 0), 2.7 + 0.35 * i, 40 + 97 * i, 170, 0.32, f + 0.3f * i, 0, 0.85f, 1f);
        }
        // the smoke that goes on turning round him
        for (int i = 0; i < 3; i++) if ((f = due(t, 90.5f + 3 * i)) >= 0) {
            SrPaintFx.stroke(SrPaintFx.STROKE_A, at(c, a, 0, 1.05, 0.7), dir(c, 0.1, -0.12, 1), dir(c, -0.6, 0.38, 0), 2.05 + 0.1 * i, -45 + 25 * i, 200, 0.95, f, 6, 0.55f, 0.85f);
            SrPaintFx.stroke(SrPaintFx.STROKE_B, at(c, a, 0, 0.35, 0.4), dir(c, 0, 0.05, 1), dir(c, 1, -0.15, 0), 2.0, 210 + 40 * i, -190, 0.8, f, 6, 0.6f, 0.8f);
        }
    }

    /** What every blow has: the star (its picture changed half way, as if drawn by hand), rays, a glow, blue on the air. */
    private static void hit(ClientLevel level, Vec3 p, float size, ResourceLocation tex, float rays) {
        RandomSource r = level.random;
        ResourceLocation other = tex == STAR ? STAR_B : tex == STAR_B ? STAR : tex == NOVA ? NOVA_B : NOVA;
        float rot = r.nextFloat() * 360;
        if (SrFlame.ready()) {
            // 0.75: the star of the user's picture, fire thrown off it
            card(p, size * 3.0f, size * 3.6f, GLOW, 0.4f, 5f, 0.45f, new float[]{0.10f, 0.20f, 1f}, 0, 0, true);
            card(p, size * 1.2f, size * 1.75f, tex, 0.3f, 5.5f, 1f, PLAIN, rot, 0, false);
            SrFlame.tufts(r, p, new Vec3(0, 1, 0), (int) (4 + 3 * size), 0.55f * size);
            return;
        }
        card(p, size * 0.9f, size * 1.9f, NEEDLES, 0.4f, 3.6f, 0.95f, PLAIN, rot, 0, false);
        if (rays > 1.15f) card(p, size * 0.8f, size * 2.5f, NEEDLES, 1.0f, 3.2f, 0.8f, PLAIN, rot + 33, 0, false);
        card(p, size * 3.0f, size * 3.6f, GLOW, 0.4f, 4f, 0.55f, new float[]{0.10f, 0.28f, 1f}, 0, 0, true);
        card(p, size * 0.55f, size * 0.9f, tex, 0.4f, 1.5f, 1f, PLAIN, rot, 0, false);
        card(p, size * 0.95f, size * 0.7f, other, 1.9f, 2.4f, 1f, PLAIN, rot + 70, 0, false);
    }

    /** The sound and the shake of a blow. */
    static void blow(ClientLevel level, LivingEntity a, float k, float pitch, boolean heavy) {
        Vec3 p = a.position().add(0, 1, 0);
        // (the wave of bent air comes with the heavy ones: EffectsManager.shake)
        EffectsManager.shake(p, k, heavy ? 8 : 5);
        SeiranFx.sound(level, p, SoundEvents.PLAYER_ATTACK_CRIT, 0.9f, pitch);
        SeiranFx.sound(level, p, SoundEvents.PLAYER_ATTACK_KNOCKBACK, 0.8f, pitch);
        SeiranFx.sound(level, p, SoundEvents.TRIDENT_RIPTIDE_1, 0.3f, pitch * 1.3f);
        if (heavy) SeiranFx.sound(level, p, SoundEvents.GENERIC_EXPLODE, 0.35f + 0.25f * k, pitch * 1.25f);
    }

    /** Earth and grit knocked up. */
    static void ground(ClientLevel level, Vec3 at, Vec3 dir, int n) {
        RandomSource r = level.random;
        BlockState under = SeiranFx.groundAt(level, at.add(0, 0.2, 0));
        if (under.isAir()) return;
        DustFx.burst(level, at.add(0, 0.2, 0), dir.add(0, 0.6, 0), under, Math.max(3, n / 3));
        BlockParticleOption bits = new BlockParticleOption(ParticleTypes.BLOCK, under);
        for (int i = 0; i < n; i++)
            level.addParticle(bits, at.x + r.nextGaussian() * 0.35, at.y + 0.1, at.z + r.nextGaussian() * 0.35, dir.x * 0.2 + r.nextGaussian() * 0.15,
                    0.2 + r.nextDouble() * 0.35, dir.z * 0.2 + r.nextGaussian() * 0.15);
    }

    /** Violet threads left hanging round the two of them between the blows. */
    private static void threads(Combo c, LivingEntity a, double z, double y) {
        RandomSource r = a.level().random;
        for (int i = 0; i < 2; i++)
            wisp(at(c, a, 0, y - 0.3 * i, z * 0.7), dir(c, 0.2, r.nextDouble() * 0.6 - 0.1, 1), dir(c, i == 0 ? 1 : 0.2, i == 0 ? 0.2 : 1, 0),
                    1.0f + 0.3f * i, r.nextFloat() * 360, (i == 0 ? -1 : 1) * 160, 0.55f, 35, i * 0.6f, 6f);
    }

    // ================================================================== the pieces
    /** A stroke of the brush round an arc: x, y = its plane; r0 -> r1; a0, sweep in radians; lean = how far its width leaves
     *  the plane (radians); wisp = it frays into violet threads. */
    record Arc(Vec3 c, Vec3 x, Vec3 y, float r0, float r1, float a0, float sweep, float width, float lean, ResourceLocation tex, float[] col, float alpha,
                       float born, float life, boolean fray, boolean hot) {
        Arc(Vec3 c, Vec3 x, Vec3 y, float r0, float r1, float a0, float sweep, float width, float lean, ResourceLocation tex, float[] col, float alpha,
                       float born, float life, boolean fray) {
            this(c, x, y, r0, r1, a0, sweep, width, lean, tex, col, alpha, born, life, fray, SrFlame.hot);
        }
    }

    /** A picture: facing the camera; dir != null = standing on 'pos' and growing along dir. */
    record Card(Vec3 pos, Vec3 dir, float s0, float s1, float w, ResourceLocation tex, float[] col, float alpha, float rot, float born, float life, boolean add, boolean hot) {
        Card(Vec3 pos, Vec3 dir, float s0, float s1, float w, ResourceLocation tex, float[] col, float alpha, float rot, float born, float life, boolean add) {
            this(pos, dir, s0, s1, w, tex, col, alpha, rot, born, life, add, SrFlame.hot);
        }
    }

    /** A sheaf of dashes from a to b. */
    record Bolt(Vec3 a, Vec3 b, float width, ResourceLocation tex, float born, float life, boolean hot) {
        Bolt(Vec3 a, Vec3 b, float width, ResourceLocation tex, float born, float life) {
            this(a, b, width, tex, born, life, SrFlame.hot);
        }
    }

    /** A splinter in flight. */
    record Dart(Vec3 pos, Vec3 vel, float len, float width, float born, float life, boolean hot, boolean red) {
        Dart(Vec3 pos, Vec3 vel, float len, float width, float born, float life) {
            this(pos, vel, len, width, born, life, SrFlame.hot, SrFlame.red);
        }
    }

    /** 0.68: a picture lying in the plane (x, y), opening from s0 to s1, turning 'spin' radians a tick. */
    record Disc(Vec3 c, Vec3 x, Vec3 y, float s0, float s1, ResourceLocation tex, float[] col, float alpha, float rot, float spin, float born, float life, boolean hot) {
        Disc(Vec3 c, Vec3 x, Vec3 y, float s0, float s1, ResourceLocation tex, float[] col, float alpha, float rot, float spin, float born, float life) {
            this(c, x, y, s0, s1, tex, col, alpha, rot, spin, born, life, SrFlame.hot);
        }
    }

    /** The ragged wall torn off the ground round a point. */
    private record Crown(Vec3 c, float r0, float r1, float h, float a0, float born, float life, boolean hot) {
        Crown(Vec3 c, float r0, float r1, float h, float a0, float born, float life) {
            this(c, r0, r1, h, a0, born, life, SrFlame.hot);
        }
    }

    static final List<Arc> ARCS = new ArrayList<>();
    static final List<Disc> DISCS = new ArrayList<>();
    static final List<Card> CARDS = new ArrayList<>();
    static final List<Bolt> BOLTS = new ArrayList<>();
    private static final List<Dart> DARTS = new ArrayList<>();
    private static final List<Crown> CROWNS = new ArrayList<>();

    static float now() {
        return now(0f);
    }

    private static float now(float partial) {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? 0 : (mc.level.getGameTime() % 100000L) + partial;
    }

    static void slash(Vec3 c, Vec3 x, Vec3 y, float r, float a0, float sweep, float width, float lean, float delay, float life) {
        ARCS.add(new Arc(c, x.normalize(), y.normalize(), r * 1.08f, r * 1.26f, (float) Math.toRadians(a0), (float) Math.toRadians(sweep), width * 1.4f, (float) Math.toRadians(lean),
                ARCS.size() % 2 == 0 ? SLASH : SLASH_B, PLAIN, 1f, now() + 0.2f + delay, life, true));
        if (SrFlame.ready()) SrFlame.shed(ARCS.get(ARCS.size() - 1), Minecraft.getInstance().level.random);
    }

    static void wisp(Vec3 c, Vec3 x, Vec3 y, float r, float a0, float sweep, float width, float lean, float delay, float life) {
        ARCS.add(new Arc(c, x.normalize(), y.normalize(), r, r * 1.25f, (float) Math.toRadians(a0), (float) Math.toRadians(sweep), width, (float) Math.toRadians(lean),
                WISP, PLAIN, 0.8f, now() + delay, life, false));
    }

    static void card(Vec3 p, float s0, float s1, ResourceLocation tex, float delay, float life, float alpha, float[] col, float rot, float w, boolean add) {
        CARDS.add(new Card(p, null, s0, s1, w, tex, col, alpha, (float) Math.toRadians(rot), now() + delay, life, add));
        // (a blue light has a wider red one round it)
        if (SrFlame.hot && add && tex == GLOW) CARDS.add(new Card(p, null, s0 * 1.45f, s1 * 1.45f, w, tex, RED, alpha * 0.5f, 0, now() + delay, life, true));
    }

    static void halo(Vec3 p, float s0, float s1, float life) {
        card(p, s0, s1, HALO, 0f, life, 1f, PLAIN, (p.hashCode() & 255) * 1.4f, 0, false);
    }

    static void ink(Vec3 p, float size, float life) {
        card(p, size * 0.8f, size * 1.15f, INK, 0.3f, life, 0.9f, PLAIN, (p.hashCode() & 255) * 1.4f, 0, false);
    }

    /** Splinters bursting from 'p' along 'dir', 'len' long. */
    static void fan(Vec3 p, Vec3 dir, float len, float width, float delay, float life, ResourceLocation tex) {
        CARDS.add(new Card(p, dir.normalize(), len * 0.55f, len, width / len, tex, PLAIN, 1f, 0, now() + 0.3f + delay, life, false));
    }

    static void darts(RandomSource r, Vec3 p, Vec3 dir, int n, double spread) {
        Vec3 f = dir.normalize();
        for (int i = 0; i < n; i++) {
            Vec3 d = f.add(new Vec3(r.nextGaussian(), r.nextGaussian(), r.nextGaussian()).scale(0.45 * spread)).normalize();
            DARTS.add(new Dart(p.add(d.scale(0.3)), d.scale(0.28 + r.nextDouble() * 0.4), 0.3f + r.nextFloat() * 0.5f, 0.05f + r.nextFloat() * 0.09f,
                    now() + 0.3f + r.nextFloat(), 4 + r.nextInt(5)));
        }
    }

    // ================================================================== drawing
    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            clear();
            return;
        }
        // (a film that darkens the world draws them itself, over the dark)
        if (SrPunishFx.owns()) return;
        render(event.getPoseStack().last(), event.getCamera().getPosition(), event.getPartialTick());
    }

    /** Everything there is, seen from 'cam'. */
    static void render(PoseStack.Pose ps, Vec3 cam, float partial) {
        Minecraft mc = Minecraft.getInstance();
        if (ARCS.isEmpty() && CARDS.isEmpty() && BOLTS.isEmpty() && DARTS.isEmpty() && CROWNS.isEmpty() && DISCS.isEmpty() && SrFlame.idle()) return;
        float time = now(partial);
        ARCS.removeIf(a -> over(time, a.born, a.life + (a.fray ? SrFlame.EMBER : 0)));
        CARDS.removeIf(a -> over(time, a.born, a.life));
        BOLTS.removeIf(a -> over(time, a.born, a.life));
        DARTS.removeIf(a -> over(time, a.born, a.life));
        CROWNS.removeIf(a -> over(time, a.born, a.life));
        DISCS.removeIf(a -> over(time, a.born, a.life));
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        resync();
        if (SrFlame.ready()) {
            burning(buffers, ps, cam, time);
            return;
        }
        // back to front by kind: the black, the crown, the threads, the strokes, the dashes, the splinters, the stars
        for (Card c : CARDS) if (c.tex == INK || c.tex == CLOUD) draw(buffers, ps, cam, c, time);
        for (Crown c : CROWNS) draw(buffers, ps, cam, c, time);
        // the farthest ring first
        DISCS.sort(java.util.Comparator.comparingDouble(q -> -q.c.distanceToSqr(cam)));
        for (Disc q : DISCS) draw(buffers, ps, cam, q, time);
        for (Arc a : ARCS) draw(buffers, ps, cam, a, time, true);
        for (Arc a : ARCS) draw(buffers, ps, cam, a, time, false);
        for (Bolt b : BOLTS) draw(buffers, ps, cam, b, time);
        for (Card c : CARDS) if (c.dir != null) draw(buffers, ps, cam, c, time);
        for (Dart d : DARTS) draw(buffers, ps, cam, d, time);
        for (Card c : CARDS) if (c.dir == null && c.tex != INK && c.tex != CLOUD) draw(buffers, ps, cam, c, time);
        buffers.endLastBatch();
    }

    private static boolean tunnel(ResourceLocation tex) {
        return tex.getPath().contains("tunnel");
    }

    /** The piece of fire drawn in place of a picture; -1: the picture stays, -2: not needed any more. */
    private static int fire(ResourceLocation tex) {
        if (tex == STAR || tex == STAR_B || tex == NOVA || tex == NOVA_B) return SrFlame.STAR;
        if (tex == HALO) return SrFlame.HOOP;
        if (tex == NEEDLES) return -2;
        String s = tex.getPath();
        if (s.contains("sr_blaze") || s.contains("sr_flash") || s.endsWith("sr_burst.png") || s.endsWith("sr_burst_b.png")) return SrFlame.STAR;
        if (s.contains("sr_corona") || s.contains("sr_swirl") || s.contains("sr_plume")) return SrFlame.HOOP;
        return -1;
    }

    /** 0.75: the same pieces made of fire (SrFlame); ink, dust, glows and the pictures on the ground stay as they are. */
    private static void burning(MultiBufferSource.BufferSource buffers, PoseStack.Pose ps, Vec3 cam, float time) {
        for (Card c : CARDS) if (c.tex == INK || c.tex == CLOUD) draw(buffers, ps, cam, c, time);
        DISCS.sort(java.util.Comparator.comparingDouble(q -> -q.c.distanceToSqr(cam)));
        for (Disc q : DISCS) if (!tunnel(q.tex)) draw(buffers, ps, cam, q, time);
        for (Card c : CARDS) if (c.tex != INK && c.tex != CLOUD && (c.add || c.dir == null && fire(c.tex) == -1)) draw(buffers, ps, cam, c, time);
        buffers.endLastBatch();

        SrFlame.begin(ps);
        for (Crown c : CROWNS) {
            float age = time - c.born, k = age / c.life;
            if (age < 0) continue;
            SrFlame.lit = c.hot;
            float rad = c.r0 + (c.r1 - c.r0) * (1f - (1f - k) * (1f - k));
            int n = 11;
            for (int i = 0; i < n; i++) {
                double th = c.a0 + Math.PI * 2 * i / n;
                Vec3 o = new Vec3(Math.cos(th), 0, Math.sin(th));
                SrFlame.jet(cam, c.c.add(o.scale(rad)), o.scale(0.45).add(0, 1, 0).normalize(), c.h * (1.3f + 0.5f * (i * 7 % 5) / 4f), c.h * 1.1f, k, SrFlame.JET, (i * 37 % 100) / 100f, 1f);
            }
        }
        for (Disc q : DISCS) if (tunnel(q.tex)) {
            float age = time - q.born, k = age / q.life;
            if (age < 0) continue;
            SrFlame.lit = q.hot;
            float g = 1f - (1f - k) * (1f - k), size = (q.s0 + (q.s1 - q.s0) * g) * 0.62f;
            double th = q.rot + q.spin * age, cs = Math.cos(th) * size, sn = Math.sin(th) * size;
            SrFlame.flat(q.c.subtract(cam), q.x.scale(cs).add(q.y.scale(sn)), q.y.scale(cs).subtract(q.x.scale(sn)), SrFlame.seed(q.c), k, SrFlame.HOOP, q.alpha);
        }
        // the air behind the strokes, then the strokes
        for (int pass = 0; pass < 2; pass++) for (Arc a : ARCS) {
            float age = time - a.born;
            if (age < 0) continue;
            SrFlame.lit = a.hot;
            float head = Mth.clamp(age / 1.5f, 0f, 1f), k = age / (a.life + (a.fray ? SrFlame.EMBER : 0));
            head = 1f - (1f - head) * (1f - head);
            boolean stroke = a.tex == SLASH || a.tex == SLASH_B;
            if (pass == 0 && stroke) SrFlame.arc(cam, a, k, age / a.life, head, 1.75f, a.width * 0.35f, SrFlame.VEIL, 0.9f);
            else if (pass == 0 && a.tex != WISP) SrFlame.arc(cam, a, k, k, head, 1.5f, 0f, SrFlame.VEIL, a.alpha);
            else if (pass == 1 && stroke) SrFlame.arc(cam, a, k, age / a.life, head, 1.2f, 0f, SrFlame.STROKE, a.alpha);
            else if (pass == 1 && a.tex == WISP) SrFlame.arc(cam, a, 0.15f + 0.85f * k, k, head, 0.8f, 0f, SrFlame.THREAD, a.alpha);
        }
        for (Bolt b : BOLTS) {
            float age = time - b.born, k = age / b.life;
            if (age < 0) continue;
            SrFlame.lit = b.hot;
            Vec3 d = b.b.subtract(b.a), p = b.a.add(d.scale(0.45 * k * k)), q = b.a.add(d.scale(Math.min(1.12, 0.55 + 0.9 * k)));
            boolean light = b.tex.getPath().contains("sr_ray");
            SrFlame.beam(cam, p, q, b.width * (light ? 0.6f : 0.95f), light ? k : 0.1f + 0.9f * k, light ? SrFlame.SPARK : SrFlame.THREAD, SrFlame.seed(b.a), 1f);
        }
        for (Card c : CARDS) if (c.dir != null) {
            float age = time - c.born, k = age / c.life;
            if (age < 0) continue;
            SrFlame.lit = c.hot;
            float g = 1f - (1f - Math.min(1f, k * 2.2f)) * (1f - Math.min(1f, k * 2.2f)), size = (c.s0 + (c.s1 - c.s0) * g) * (1f + 0.2f * k);
            SrFlame.jet(cam, c.pos.add(c.dir.scale(size * 0.3 * Math.max(0, k - 0.4))), c.dir, size, size * c.w * 1.1f, k, SrFlame.JET, SrFlame.seed(c.pos.add(c.dir)), c.alpha);
        }
        SrFlame.loose(cam, time);
        for (Dart d : DARTS) {
            float age = time - d.born, k = age / d.life;
            if (age < 0) continue;
            SrFlame.lit = d.hot;
            SrFlame.redLit = d.red;
            Vec3 p = d.pos.add(d.vel.scale(age * (1f - 0.45f * k))).add(0, -0.012 * age * age, 0);
            SrFlame.beam(cam, p.subtract(d.vel.normalize().scale(d.len * (1.5f - 0.7f * k))), p, d.width * 1.3f, k, SrFlame.SPARK, 0.5f, 1f);
        }
        SrFlame.redLit = false;
        for (int pass = 0; pass < 2; pass++) for (Card c : CARDS) if (c.dir == null && !c.add && c.tex != INK && c.tex != CLOUD) {
            int kind = fire(c.tex);
            if (kind != (pass == 0 ? SrFlame.HOOP : SrFlame.STAR)) continue;
            float age = time - c.born, k = age / c.life;
            if (age < 0) continue;
            SrFlame.lit = c.hot;
            float g = 1f - (1f - Math.min(1f, k * 2.2f)) * (1f - Math.min(1f, k * 2.2f)), size = c.s0 + (c.s1 - c.s0) * g;
            SrFlame.sprite(cam, c.pos, size * (kind == SrFlame.STAR ? 1.75f : 1.25f), c.rot, k, kind, c.alpha, kind == SrFlame.STAR ? 0.45f : 0.2f);
        }
        SrFlame.end(time);
        resync();
    }

    /** A shader brings its own blend mode and puts it in place whenever the last one applied was different (BlendMode.apply)
     *  - after the render type has set the additive one: the first light drawn after Photon's shaders came out as a black
     *  square. Applied once here, it leaves the types alone afterwards. */
    static void resync() {
        net.minecraft.client.renderer.ShaderInstance eyes = net.minecraft.client.renderer.GameRenderer.getRendertypeEyesShader();
        if (eyes == null) return;
        eyes.apply();
        eyes.clear();
    }

    /** Finished (or left over from before the clock jumped). */
    private static boolean over(float time, float born, float life) {
        return time - born > life || born - time > 40;
    }

    private static VertexConsumer buffer(MultiBufferSource buffers, ResourceLocation tex) {
        return buffers.getBuffer(RenderType.entityTranslucentEmissive(tex));
    }

    private static void draw(MultiBufferSource buffers, PoseStack.Pose ps, Vec3 cam, Arc a, float time, boolean threads) {
        float age = time - a.born;
        if (age < 0) return;
        boolean wisp = a.tex == WISP;
        if (threads) {
            if (wisp) band(buffer(buffers, WISP), ps, cam, a, age / a.life, Mth.clamp(age / 1.5f, 0, 1), 0f, 1f, a.alpha * bell(age / a.life));
            else if (a.fray && age > a.life * 0.45f) {
                // where the stroke was, coming apart
                float k = (age - a.life * 0.45f) / (a.life * 0.55f + 5.5f);
                band(buffer(buffers, WISP), ps, cam, a, 1f + 0.6f * k, 1f, 0.25f * k, 1.15f + 0.5f * k, 0.9f * bell(0.15f + 0.85f * k));
            }
        } else if (!wisp && age <= a.life) {
            float k = age / a.life;
            // swept round in a tick and a half; then the tail runs up into the head
            float head = Mth.clamp(age / 1.5f, 0f, 1f), tail = Mth.clamp((k - 0.45f) / 0.55f, 0f, 1f);
            head = 1f - (1f - head) * (1f - head);
            float al = a.fray ? Mth.clamp((1f - k) / 0.25f, 0f, 1f) : 1f - k * k;
            band(buffer(buffers, a.tex), ps, cam, a, k, head, a.fray ? 0.8f * tail * tail : 0f, 1f - 0.25f * k, a.alpha * al);
        }
    }

    private static float bell(float k) {
        return Mth.clamp(k / 0.2f, 0f, 1f) * Mth.clamp((1f - k) / 0.7f, 0f, 1f);
    }

    /** The part from..head of an arc; the picture is stretched over the whole stroke, its end always at the head. */
    private static void band(VertexConsumer vc, PoseStack.Pose ps, Vec3 cam, Arc a, float grow, float head, float from, float widen, float alpha) {
        if (alpha <= 0.01f || head <= from) return;
        Vec3 n = a.x.cross(a.y).normalize();
        // (its width leans outward and up, whichever way the plane is turned)
        if (n.y < 0) n = n.scale(-1);
        float rad = a.r0 + (a.r1 - a.r0) * Math.min(1.6f, grow);
        double cl = Math.cos(a.lean) * a.width * widen * 0.5, sl = Math.sin(a.lean) * a.width * widen * 0.5;
        int seg = 36;
        Vec3 pi = null, po = null;
        float pu = 0;
        for (int i = 0; i <= seg; i++) {
            float s = from + (head - from) * i / seg, u = Mth.clamp(s / head, 0.002f, 0.998f);
            double th = a.a0 + a.sweep * s;
            Vec3 out = a.x.scale(Math.cos(th)).add(a.y.scale(Math.sin(th)));
            Vec3 mid = a.c.add(out.scale(rad)).subtract(cam), w = out.scale(cl).add(n.scale(sl));
            Vec3 in = mid.subtract(w), ex = mid.add(w);
            if (pi != null) strip(vc, ps, pi, po, in, ex, pu, u, a.col, alpha);
            pi = in;
            po = ex;
            pu = u;
        }
    }

    /** A quad seen from both sides: edge a0-b0 at u0, a1-b1 at u1; a = v 0, b = v 1. */
    private static void strip(VertexConsumer vc, PoseStack.Pose ps, Vec3 a0, Vec3 b0, Vec3 a1, Vec3 b1, float u0, float u1, float[] c, float al) {
        var m = ps.pose();
        var n = ps.normal();
        SeiranFx.v(vc, m, n, a0, u0, 0f, c[0], c[1], c[2], al);
        SeiranFx.v(vc, m, n, b0, u0, 1f, c[0], c[1], c[2], al);
        SeiranFx.v(vc, m, n, b1, u1, 1f, c[0], c[1], c[2], al);
        SeiranFx.v(vc, m, n, a1, u1, 0f, c[0], c[1], c[2], al);
    }

    private static void draw(MultiBufferSource buffers, PoseStack.Pose ps, Vec3 cam, Card c, float time) {
        float age = time - c.born;
        if (age < 0) return;
        float k = age / c.life, g = 1f - (1f - Math.min(1f, k * 2.2f)) * (1f - Math.min(1f, k * 2.2f));
        float size = c.s0 + (c.s1 - c.s0) * g, al = c.alpha * Mth.clamp((1f - k) / 0.35f, 0f, 1f);
        Vec3 q = c.pos.subtract(cam), view = q.normalize();
        float[] col = c.col;
        if (c.add) col = new float[]{col[0] * al, col[1] * al, col[2] * al};
        VertexConsumer vc = c.add ? buffers.getBuffer(RenderType.eyes(c.tex)) : buffer(buffers, c.tex);
        if (c.dir != null) {
            // standing on its root, turned about its own axis to face the camera; its points shoot on as it thins
            Vec3 side = c.dir.cross(view);
            if (side.lengthSqr() < 0.02) side = c.dir.cross(new Vec3(0, 1, 0.1));
            side = side.normalize().scale(size * c.w * 0.5 * (1f - 0.45f * k));
            Vec3 tip = q.add(c.dir.scale(size * (1f + 0.25f * k)));
            q = q.add(c.dir.scale(size * 0.35f * Math.max(0, k - 0.4f)));
            var m = ps.pose();
            var n = ps.normal();
            SeiranFx.v(vc, m, n, q.subtract(side), 0f, 1f, col[0], col[1], col[2], al);
            SeiranFx.v(vc, m, n, q.add(side), 1f, 1f, col[0], col[1], col[2], al);
            SeiranFx.v(vc, m, n, tip.add(side), 1f, 0f, col[0], col[1], col[2], al);
            SeiranFx.v(vc, m, n, tip.subtract(side), 0f, 0f, col[0], col[1], col[2], al);
            return;
        }
        Vec3 ax = Math.abs(view.y) < 0.95 ? view.cross(new Vec3(0, 1, 0)).normalize() : view.cross(new Vec3(1, 0, 0)).normalize(), ay = view.cross(ax).normalize();
        double cs = Math.cos(c.rot) * size * 0.5, sn = Math.sin(c.rot) * size * 0.5;
        Vec3 ux = ax.scale(cs).add(ay.scale(sn)), uy = ay.scale(cs).subtract(ax.scale(sn));
        // a little towards the camera: the star is never cut by the body it lands on
        if (c.tex != INK && c.tex != CLOUD) q = q.subtract(view.scale(Math.min(0.45, q.length() * 0.3)));
        strip(vc, ps, q.subtract(ux).subtract(uy), q.subtract(ux).add(uy), q.add(ux).subtract(uy), q.add(ux).add(uy), 0f, 1f, col, al);
    }

    /** A strip from a to b turned to the camera. */
    private static void beam(VertexConsumer vc, PoseStack.Pose ps, Vec3 cam, Vec3 a, Vec3 b, float width, float al) {
        Vec3 p = a.subtract(cam), q = b.subtract(cam), side = b.subtract(a).cross(p.add(q));
        if (side.lengthSqr() < 1e-6) return;
        side = side.normalize().scale(width * 0.5);
        strip(vc, ps, p.subtract(side), p.add(side), q.subtract(side), q.add(side), 0.002f, 0.998f, PLAIN, al);
    }

    private static void draw(MultiBufferSource buffers, PoseStack.Pose ps, Vec3 cam, Bolt b, float time) {
        float age = time - b.born;
        if (age < 0) return;
        float k = age / b.life;
        Vec3 d = b.b.subtract(b.a);
        beam(buffer(buffers, b.tex), ps, cam, b.a.add(d.scale(0.55 * k * k)), b.a.add(d.scale(Math.min(1.12, 0.55 + 0.9 * k))), b.width * (1f - 0.35f * k), Mth.clamp((1f - k) / 0.4f, 0f, 1f));
    }

    private static void draw(MultiBufferSource buffers, PoseStack.Pose ps, Vec3 cam, Dart d, float time) {
        float age = time - d.born;
        if (age < 0) return;
        float k = age / d.life, run = age * (1f - 0.45f * k);
        Vec3 p = d.pos.add(d.vel.scale(run)).add(0, -0.012 * age * age, 0);
        beam(buffer(buffers, SLASH), ps, cam, p.subtract(d.vel.normalize().scale(d.len * (1f - 0.5f * k))), p, d.width * 2.2f * (1f - k), 1f);
    }

    private static void draw(MultiBufferSource buffers, PoseStack.Pose ps, Vec3 cam, Disc c, float time) {
        float age = time - c.born;
        if (age < 0) return;
        float k = age / c.life, g = 1f - (1f - k) * (1f - k), size = c.s0 + (c.s1 - c.s0) * g;
        double th = c.rot + c.spin * age * (1 - 0.4 * k), cs = Math.cos(th) * size * 0.5, sn = Math.sin(th) * size * 0.5;
        Vec3 ux = c.x.scale(cs).add(c.y.scale(sn)), uy = c.y.scale(cs).subtract(c.x.scale(sn)), q = c.c.subtract(cam);
        strip(buffer(buffers, c.tex), ps, q.subtract(ux).subtract(uy), q.subtract(ux).add(uy), q.add(ux).subtract(uy), q.add(ux).add(uy), 0f, 1f, c.col,
                c.alpha * Mth.clamp(age / 0.6f, 0f, 1f) * Mth.clamp((1f - k) / 0.55f, 0f, 1f));
    }

    private static void draw(MultiBufferSource buffers, PoseStack.Pose ps, Vec3 cam, Crown c, float time) {
        float age = time - c.born;
        if (age < 0) return;
        float k = age / c.life, g = 1f - (1f - k) * (1f - k);
        float rad = c.r0 + (c.r1 - c.r0) * g, h = c.h * (float) Math.sin(Math.PI * Math.min(1f, 0.12f + 0.88f * (float) Math.sqrt(k))), al = Mth.clamp((1f - k) / 0.5f, 0f, 1f);
        VertexConsumer vc = buffer(buffers, CROWN);
        int seg = 40;
        Vec3 pl = null, ph = null;
        for (int i = 0; i <= seg; i++) {
            double th = c.a0 + Math.PI * 2 * i / seg;
            Vec3 out = new Vec3(Math.cos(th), 0, Math.sin(th));
            Vec3 lo = c.c.add(out.scale(rad)).subtract(cam), hi = lo.add(out.scale(0.45 * h)).add(0, h, 0);
            if (pl != null) strip(vc, ps, ph, pl, hi, lo, Math.min(0.998f, (i - 1f) / seg + 0.002f), Math.min(0.998f, i / (float) seg), PLAIN, al);
            pl = lo;
            ph = hi;
        }
    }

    public static void clear() {
        ARCS.clear();
        CARDS.clear();
        SrPaintFx.clear();
        BOLTS.clear();
        DARTS.clear();
        CROWNS.clear();
        DISCS.clear();
        SrFlame.clear();
        COMBOS.clear();
    }
}
