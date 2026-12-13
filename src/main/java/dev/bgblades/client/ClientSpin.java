package dev.bgblades.client;

import dev.bgblades.client.fx.BladeFx;
import dev.bgblades.client.fx.EffectsManager;
import dev.bgblades.client.fx.SlashFx;
import dev.bgblades.combat.CombatAction;
import dev.bgblades.combat.SpinSystem;
import dev.bgblades.config.CombatConfig;
import dev.bgblades.network.NetworkManager;
import dev.bgblades.registry.ModParticles;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * Ability 2 - the black whirl, on the client, all in black ink and all turning the way he turns (clockwise seen from
 * above, like the body):
 * <ul>
 *   <li>the charge (to WIND): crouched, a little swirl of darkness round his feet, black specks circling;</li>
 *   <li>he starts to turn (WIND-MINI): the swirl on the ground grows and turns with him;</li>
 *   <li>the little black circle (MINI-RING): two thick black bands whipping round him on the ground;</li>
 *   <li>the circle (RING-hit): a thick black ring spinning round his feet, thin rings of wind rolling out of it;</li>
 *   <li>the blow (spinHitTick): a huge black disk bursting out on the ground, a black column straight up, black ink
 *   flung out all round, black crescents; then a ring of black beads turning round him and fading;</li>
 *   <li>after: black cuts scored on the ground in a whirl round him (a spiral of crescents, curling the way he
 *   turned) and specks of ink, that stay a few seconds and fade.</li>
 * </ul>
 */
public final class ClientSpin {
    public static final int WIND = 6, MINI = 12, RING = 15;

    private static final class State {
        final long start;
        final Vec3 feet, f, rt;

        State(long start, Vec3 feet, float yaw) {
            this.start = start;
            this.feet = feet;
            Vec3 d = Vec3.directionFromRotation(0, yaw);
            this.f = new Vec3(d.x, 0, d.z).normalize();
            this.rt = new Vec3(-f.z, 0, f.x);
        }
    }

    private static final Map<Integer, State> STATES = new HashMap<>();
    private static long ticks;
    private static long readyAt;
    private static int cooldownTotal = 1;
    private static final Vec3 UP = new Vec3(0, 1, 0);

    private ClientSpin() {}

    public static boolean isBusy(Entity e) {
        return e != null && STATES.containsKey(e.getId());
    }

    public static void resetCooldown() {
        readyAt = 0;
    }

    public static int cooldownLeft() {
        return (int) Math.max(0, readyAt - ticks);
    }

    public static float cooldownFraction() {
        return Mth.clamp(cooldownLeft() / (float) Math.max(1, cooldownTotal), 0f, 1f);
    }

    public static void clear() {
        STATES.clear();
    }

    private static void sound(ClientLevel level, Vec3 at, SoundEvent s, float vol, float pitch) {
        level.playLocalSound(at.x, at.y, at.z, s, SoundSource.PLAYERS, vol, pitch, false);
    }

    /** How far he has turned at tick t (radians, clockwise from where he faced): wound up a little the other way, then
     *  faster and faster, three full turns by the blow, where he stops (the clip blade_spin turns the same way). */
    static double turn(double t, int hit) {
        double wind = -0.8;
        if (t < WIND) return wind * Math.min(1, t / WIND);
        double total = Math.PI * 2 * 3 - wind;
        if (t <= hit) return wind + total * Math.pow((t - WIND) / (double) (hit - WIND), 1.5);
        return wind + total;
    }

    public static void onMessage(NetworkManager.SpinMsg m) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;
        Entity owner = level.getEntity(m.ownerId());
        if (owner == mc.player) {
            if (m.phase() == SpinSystem.START) cooldownTotal = Math.max(1, m.cooldown());
            readyAt = ticks + m.cooldown();
        }
        if (m.phase() == SpinSystem.END) {
            return; // the ground scars and the rest of the tail run out on their own clock
        }
        if (!(owner instanceof LivingEntity a)) return;
        if (m.phase() == SpinSystem.START) {
            STATES.put(m.ownerId(), new State(ticks, m.v() != null ? m.v() : a.position(), a.getYRot()));
            SlashFx.arm(a, CombatAction.BLADE_SPIN);
            sound(level, a.position(), SoundEvents.WARDEN_SONIC_CHARGE, 0.6f, 1.6f);
        } else if (m.phase() == SpinSystem.HIT) {
            State st = STATES.get(m.ownerId());
            if (st != null) blow(level, a, st, mc);
        }
    }

    /** Direction at angle th (clockwise from his facing at the start). */
    private static Vec3 dir(State st, double th) {
        return st.f.scale(Math.cos(th)).add(st.rt.scale(Math.sin(th)));
    }

    /** A flat black band on the ground round him, from angle th over sweep (clockwise). */
    private static void band(State st, double y, double r, double th, double sweep, double width, float life, int extra) {
        SlashFx.arcStyled(st.feet.add(0, y, 0), st.f, st.rt, r, 0.0, th, sweep, width, life, SlashFx.DARK | SlashFx.FLAT | extra);
    }

    // ================================================================== the blow
    private static void blow(ClientLevel level, LivingEntity a, State st, Minecraft mc) {
        RandomSource r = level.random;
        double R = CombatConfig.get().spinRadius;
        Vec3 feet = st.feet, c = feet.add(0, 1.0, 0);
        double th0 = turn(CombatConfig.get().spinHitTick, CombatConfig.get().spinHitTick);
        // the black disk bursting out on the ground: bands from the middle out, and the shock rolling out past them
        for (int i = 0; i < 7; i++) band(st, 0.06 + i * 0.004, 0.5 + i * 0.85, th0 + i * 0.4, Math.PI * 2, 0.95, 5f + i * 0.4f, SlashFx.UNIFORM);
        SlashFx.ring(feet.add(0, 0.12, 0), UP, 1.0, R + 2.0, 1.6, 7f, false);
        SlashFx.ring(feet.add(0, 0.2, 0), UP, 0.6, R + 0.5, 0.5, 9f, false);
        // a black column straight up out of him
        SlashFx.darkFlash(feet.add(0, 4.0, 0), UP, 9.0, 0.35, 7f);
        SlashFx.darkFlash(feet.add(0, 3.0, 0), UP, 6.5, 0.18, 9f);
        // black ink flung out all round, low; crescents
        for (int i = 0; i < 26; i++) {
            double th = r.nextDouble() * Math.PI * 2;
            Vec3 d = dir(st, th);
            Vec3 tan = dir(st, th + Math.PI / 2);
            double d0 = 1.2 + r.nextDouble() * 2.5;
            Vec3 p = feet.add(d.scale(d0)).add(0, 0.15 + r.nextDouble() * 0.9, 0);
            SlashFx.darkFlash(p, d.add(tan.scale(0.35)).add(0, (r.nextDouble() - 0.3) * 0.5, 0), 0.8 + r.nextDouble() * 1.8, 0.08 + r.nextDouble() * 0.12, 6f + r.nextInt(5));
        }
        for (int i = 0; i < 5; i++) {
            double th = th0 + i * Math.PI * 2 / 5;
            SlashFx.arcStyled(c.add(0, -0.4 + r.nextDouble() * 0.6, 0), st.f, st.rt, 1.8 + r.nextDouble() * 1.2, 0.1, th, 1.6, 0.35, 8f, SlashFx.DARK);
        }
        // the ground: read before it is broken
        BlockState ground = level.getBlockState(BlockPos.containing(feet.x, feet.y - 0.3, feet.z));
        if (ground.isAir()) ground = level.getBlockState(BlockPos.containing(feet.x, feet.y - 1.2, feet.z));
        if (!"minecraft".equals(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(ground.getBlock()).getNamespace()))
            ground = net.minecraft.world.level.block.Blocks.DIRT.defaultBlockState();
        if (!ground.isAir()) {
            for (int i = 0; i < 16; i++) {
                double ang = r.nextDouble() * Math.PI * 2, d = 2.5 + r.nextDouble() * 2.0;
                Vec3 p = feet.add(Math.cos(ang) * d, 0.15 + r.nextDouble() * 0.4, Math.sin(ang) * d);
                double sp = 0.7 + r.nextDouble() * 0.6;
                level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, ground), p.x, p.y, p.z,
                        Math.cos(ang) * sp, 0.15 + r.nextDouble() * 0.35, Math.sin(ang) * sp);
            }
        }
        for (int i = 0; i < 40; i++) {
            Vec3 d = BladeFx.sphere(r, 1.0);
            BladeFx.add(level, ModParticles.DARK_SHARD.get(), c.add(d.scale(0.5)), new Vec3(d.x, Math.abs(d.y) * 0.4, d.z).normalize().scale(0.5 + r.nextDouble() * 0.5));
        }
        for (int i = 0; i < 24; i++) {
            Vec3 d = dir(st, i * Math.PI * 2 / 24);
            BladeFx.add(level, ModParticles.WING_CLOUD.get(), feet.add(d.scale(1.0)).add(0, 0.3, 0), d.scale(0.45 + r.nextDouble() * 0.2));
        }
        // the cuts scored on the ground: a whirl of black crescents curling the way he turned, and specks of ink
        for (int i = 0; i < 20; i++) {
            double rad = 1.6 + r.nextDouble() * (R + 0.6 - 1.6);
            band(st, 0.03 + r.nextDouble() * 0.01, rad, r.nextDouble() * Math.PI * 2, 0.5 + r.nextDouble() * 1.1,
                    0.1 + r.nextDouble() * 0.22, 80f + r.nextInt(30), SlashFx.HOLD);
        }
        for (int i = 0; i < 14; i++) {
            double rad = 2.2 + i * 0.25;
            band(st, 0.035, rad, i * 0.9, 1.4 + r.nextDouble() * 0.8, 0.07, 90f + r.nextInt(20), SlashFx.HOLD);
        }
        for (int i = 0; i < 40; i++) {
            double th = r.nextDouble() * Math.PI * 2, rad = 0.8 + r.nextDouble() * (R + 1.5);
            Vec3 p = feet.add(dir(st, th).scale(rad)).add(0, 0.04, 0);
            SlashFx.arcStyled(p, st.f, st.rt, 0.12 + r.nextDouble() * 0.2, 0.0, th, 0.6 + r.nextDouble(), 0.05 + r.nextDouble() * 0.06,
                    70f + r.nextInt(40), SlashFx.DARK | SlashFx.FLAT | SlashFx.HOLD);
        }
        sound(level, c, SoundEvents.GENERIC_EXPLODE, 1.2f, 0.75f);
        sound(level, c, SoundEvents.PLAYER_ATTACK_SWEEP, 1.4f, 0.5f);
        sound(level, c, SoundEvents.WARDEN_SONIC_BOOM, 0.7f, 1.1f);
        sound(level, c, SoundEvents.TRIDENT_RIPTIDE_3, 0.8f, 0.7f);
        sound(level, c, dev.bgblades.registry.ModSounds.HIT_FINISHER.get(), 1.1f, 0.9f);
        EffectsManager.shake(c, 1.8f, 12);
    }

    // ================================================================== tick
    public static void tick(Minecraft mc) {
        ticks++;
        ClientLevel level = mc.level;
        if (level == null) {
            STATES.clear();
            return;
        }
        RandomSource r = level.random;
        CombatConfig cfg = CombatConfig.get();
        int hit = cfg.spinHitTick;
        Iterator<Map.Entry<Integer, State>> it = STATES.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Integer, State> en = it.next();
            State st = en.getValue();
            long t = ticks - st.start;
            Entity e = level.getEntity(en.getKey());
            if (!(e instanceof LivingEntity a) || t > Math.max(cfg.spinTicks, hit + 12)) {
                it.remove();
                continue;
            }
            if (a == mc.player && t <= cfg.spinTicks) a.setDeltaMovement(0, Math.min(0, a.getDeltaMovement().y), 0);
            double th = turn(t, hit), dth = Math.max(0.05, turn(t + 1, hit) - th);
            Vec3 c = st.feet.add(0, 1.0, 0);
            if (t < hit) {
                // black specks circling him, faster as he turns
                for (int i = 0; i < 4; i++) {
                    double ang = th + i * Math.PI / 2 + r.nextDouble() * 0.5, d = 0.9 + r.nextDouble() * 0.5;
                    Vec3 p = st.feet.add(dir(st, ang).scale(d)).add(0, 0.1 + r.nextDouble() * 0.8, 0);
                    BladeFx.add(level, ModParticles.DARK_SHARD.get(), p, dir(st, ang + Math.PI / 2).scale(0.12 + dth * 0.2));
                }
            }
            if (t < MINI) {
                // the swirl of darkness round his feet, growing, turning with him
                double k = Math.min(1, t / (double) MINI);
                for (int i = 0; i < 3; i++)
                    band(st, 0.05, 0.6 + 0.5 * k + i * 0.18, th + i * 2.1, 1.2 + dth, 0.06 + 0.06 * k, 3f, 0);
                if (t % 2 == 0) BladeFx.add(level, ModParticles.DUST_PUFF.get(), st.feet.add(dir(st, th).scale(0.8)).add(0, 0.05, 0), dir(st, th + Math.PI / 2).scale(0.1));
            } else if (t < RING) {
                // the little black circle: two thick black bands whipping round him
                for (int i = 0; i < 2; i++) band(st, 0.08, 1.15, th + i * Math.PI, 2.2, 0.42, 2.5f, SlashFx.UNIFORM);
                band(st, 0.06, 1.6, th + 1.0, 2.0, 0.07, 3f, 0);
            } else if (t < hit) {
                // the circle: a thick black ring spinning round his feet, rings of wind rolling out
                for (int i = 0; i < 3; i++) band(st, 0.09, 1.55, th + i * Math.PI * 2 / 3, 2.3, 0.85, 2.5f, SlashFx.UNIFORM);
                band(st, 0.07, 2.1, th + 0.5, 2.6, 0.1, 3f, 0);
                if (t % 2 == 0) SlashFx.ring(st.feet.add(0, 0.12, 0), UP, 1.9, 4.6, 0.07, 9f, false);
                for (int i = 0; i < 3; i++) {
                    Vec3 d = dir(st, th + i * 2.1);
                    BladeFx.add(level, ModParticles.DUST_PUFF.get(), st.feet.add(d.scale(1.8)).add(0, 0.05, 0), dir(st, th + i * 2.1 + Math.PI / 2).scale(0.25).add(d.scale(0.1)));
                }
            } else if (t <= hit + 10) {
                // a ring of black beads turning round him, fading out
                int k = (int) (t - hit);
                for (int i = 0; i < 16; i++)
                    band(st, 0.1, 4.2 + k * 0.05, th + i * Math.PI * 2 / 16, 0.14, 0.38 * (1 - k / 12.0), 2f, SlashFx.UNIFORM);
                if (k < 5) {
                    for (int i = 0; i < 2; i++)
                        SlashFx.arcStyled(c.add(0, -0.6 + r.nextDouble() * 0.8, 0), st.f, st.rt, 2.0 + r.nextDouble() * 1.3, 0.05,
                                th + r.nextDouble() * Math.PI * 2, 1.5, 0.3, 6f, SlashFx.DARK);
                }
            }
            if (t == WIND) sound(level, c, SoundEvents.PLAYER_ATTACK_SWEEP, 0.8f, 0.6f);
            if (t > WIND && t < hit && t % 3 == 0) sound(level, c, SoundEvents.PLAYER_ATTACK_SWEEP, 0.5f + t * 0.02f, 0.7f + t * 0.03f);
            if (t == RING) sound(level, c, SoundEvents.TRIDENT_RIPTIDE_2, 0.7f, 1.2f);
        }
    }
}
