package dev.bgblades.client;

import dev.bgblades.client.fx.BladeFx;
import dev.bgblades.client.fx.BloodScreen;
import dev.bgblades.client.fx.EffectsManager;
import dev.bgblades.client.fx.MalakorFx;
import dev.bgblades.client.fx.PhotonFx;
import dev.bgblades.client.fx.SeveredLimbs;
import dev.bgblades.client.fx.SlashFx;
import dev.bgblades.combat.CombatAction;
import dev.bgblades.combat.MkStrikeSystem;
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
import java.util.Map;

/**
 * Malakor's ability 1 - the eye gouge, on the client: the cuts (black trails, blood, the cut marks), the black smoke
 * where he vanishes and where he comes out (gone in about 0.3 s), the blood out of its eyes while he turns it, and
 * the slam on the ground. Also the cooldown for the HUD, and who is busy / held (no moving).
 */
public final class ClientMkStrike {
    private static final class State {
        int phase = MkStrikeSystem.CUT1;
        int targetId = -1;
        /** On its shoulders: the way both face when the turn starts, its feet, its size, and when the turn started. */
        float baseYaw;
        Vec3 feet;
        double scale = 1.0;
        long spinAt = -1;
    }

    private static final Map<Integer, State> STATES = new HashMap<>();
    private static long ticks;
    private static long readyAt;
    private static int cooldownTotal = 1;

    private ClientMkStrike() {}

    public static boolean isBusy(Entity e) {
        return e != null && STATES.containsKey(e.getId());
    }

    /** Cut, shoved, ridden, thrown over: it does not move by itself. */
    public static boolean isHeld(Entity e) {
        if (e == null) return false;
        for (State s : STATES.values())
            if (s.targetId == e.getId() && s.phase >= MkStrikeSystem.HIT1 && s.phase < MkStrikeSystem.IMPACT) return true;
        return false;
    }

    public static int phaseOf(Entity e) {
        State s = e == null ? null : STATES.get(e.getId());
        return s == null ? -1 : s.phase;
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

    private static Vec3 chest(Entity t) {
        return t.position().add(0, t.getBbHeight() * 0.6, 0);
    }

    private static Vec3 facing(Entity e) {
        float yaw = e.getYRot() * Mth.DEG_TO_RAD;
        return new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw));
    }

    // ================================================================== messages
    public static void onMessage(NetworkManager.MkStrikeMsg m) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;
        Entity owner = level.getEntity(m.ownerId());
        if (owner == mc.player) {
            if (m.phase() == MkStrikeSystem.CUT1 || m.phase() == MkStrikeSystem.MISS) cooldownTotal = Math.max(1, m.cooldown());
            readyAt = ticks + m.cooldown();
        }
        if (m.phase() == MkStrikeSystem.END) {
            STATES.remove(m.ownerId());
            if (owner == mc.player) MkCamLock.stop(mc);
            return;
        }
        // his own move, in third person: the camera keeps its angle for the whole of it
        if (owner == mc.player && m.phase() == MkStrikeSystem.CUT1) MkCamLock.begin(mc);
        if (!(owner instanceof LivingEntity a)) return;
        State s = STATES.computeIfAbsent(m.ownerId(), k -> new State());
        Entity target = m.targetId() >= 0 ? level.getEntity(m.targetId()) : null;
        if (target != null) s.targetId = target.getId();
        s.phase = m.phase();
        RandomSource r = level.random;
        switch (m.phase()) {
            case MkStrikeSystem.CUT1 -> {
                SlashFx.arm(a, CombatAction.MK_S1_CUT1);
                EffectsManager.later(MkStrikeSystem.HIT1_TICK - 1, () -> sound(level, chest(a), SoundEvents.PLAYER_ATTACK_SWEEP, 0.9f, 1.3f));
            }
            case MkStrikeSystem.HIT1 -> {
                if (target != null) {
                    Vec3 at = chest(target);
                    MalakorFx.landed(level, a, target, at, CombatAction.MK_S1_CUT1);
                    SlashFx.mark(a, at, 72, 2.2, 0.13, true);
                    PhotonFx.sparks(at, facing(a), true);
                    BladeFx.spray(level, at, facing(a), 10, 0.25);
                    if (target == mc.player) BloodScreen.splash(0.3f);
                    EffectsManager.shake(at, 0.6f, 6);
                }
            }
            case MkStrikeSystem.TP1, MkStrikeSystem.TP2 -> {
                Vec3 from = m.from(), to = m.to();
                if (from != null) smoke(level, from, a.getBbHeight());
                if (to != null) smoke(level, to, a.getBbHeight());
                if (from != null) sound(level, from, SoundEvents.ENDERMAN_TELEPORT, 0.6f, 0.55f);
                if (to != null) {
                    sound(level, to, SoundEvents.ENDERMAN_TELEPORT, 0.7f, 0.5f);
                    sound(level, to, SoundEvents.FIRE_EXTINGUISH, 0.5f, 0.6f);
                }
                if (m.phase() == MkStrikeSystem.TP1) {
                    SlashFx.arm(a, CombatAction.MK_S1_CUT2);
                    EffectsManager.later(MkStrikeSystem.HIT2_TICK - 1, () -> sound(level, chest(a), SoundEvents.PLAYER_ATTACK_SWEEP, 1.0f, 1.1f));
                }
            }
            case MkStrikeSystem.HIT2 -> {
                if (target != null) {
                    Vec3 at = chest(target);
                    MalakorFx.landed(level, a, target, at, CombatAction.MK_S1_CUT2);
                    SlashFx.mark(a, at, 0, 2.8, 0.16, true);
                    PhotonFx.sparks(at, facing(a), true);
                    BladeFx.spray(level, at, facing(a), 12, 0.28);
                    if (target == mc.player) BloodScreen.splash(0.35f);
                    EffectsManager.shake(at, 0.7f, 6);
                }
            }
            case MkStrikeSystem.GOUGE -> {
                if (target != null) {
                    Vec3 eyes = eyes(target);
                    BladeFx.spray(level, eyes, facing(target).add(0, 0.4, 0), 16, 0.22);
                    PhotonFx.blood(eyes, facing(target), 10, 0.2);
                    sound(level, eyes, SoundEvents.TRIDENT_HIT, 0.9f, 0.7f);
                    sound(level, eyes, SoundEvents.SLIME_SQUISH, 1.0f, 0.6f);
                    sound(level, eyes, SoundEvents.PLAYER_HURT_SWEET_BERRY_BUSH, 0.8f, 0.6f);
                    if (target == mc.player) BloodScreen.splash(0.9f);
                    EffectsManager.shake(eyes, 0.5f, 6);
                }
            }
            case MkStrikeSystem.F_TP -> {
                Vec3 from = m.from(), to = m.to();
                if (from != null) smoke(level, from, a.getBbHeight());
                if (to != null) smoke(level, to, a.getBbHeight());
                if (from != null) sound(level, from, SoundEvents.ENDERMAN_TELEPORT, 0.6f, 0.55f);
                if (to != null) {
                    sound(level, to, SoundEvents.ENDERMAN_TELEPORT, 0.7f, 0.45f);
                    sound(level, to, SoundEvents.FIRE_EXTINGUISH, 0.5f, 0.5f);
                }
                SlashFx.arm(a, CombatAction.MK_S1_FINAL);
                EffectsManager.later(MkStrikeSystem.F_CUT_TICK - 1, () -> {
                    sound(level, chest(a), SoundEvents.PLAYER_ATTACK_SWEEP, 1.1f, 0.8f);
                    sound(level, chest(a), SoundEvents.TRIDENT_RIPTIDE_1, 0.6f, 1.4f);
                });
            }
            case MkStrikeSystem.F_CUT -> {
                if (target instanceof LivingEntity t) finalCut(level, a, t, mc);
            }
            case MkStrikeSystem.SPIN -> {
                sound(level, chest(a), SoundEvents.PLAYER_ATTACK_SWEEP, 0.7f, 0.6f);
                if (target != null) {
                    // the server turns both from here: the same turn is drawn on both, frame by frame (syncFrame)
                    s.baseYaw = target.getYRot();
                    s.feet = target.position();
                    s.scale = Mth.clamp(target.getBbHeight() / 1.8, 0.6, 1.6);
                    s.spinAt = ticks;
                }
            }
            case MkStrikeSystem.FALL -> sound(level, chest(a), SoundEvents.PLAYER_ATTACK_KNOCKBACK, 0.8f, 0.7f);
            case MkStrikeSystem.IMPACT -> {
                Vec3 feet = m.from() != null ? m.from() : a.position();
                Vec3 fwd = target != null ? facing(target) : facing(a);
                Vec3 down = feet.add(fwd.scale(-1.0));
                dust(level, down, r);
                EffectsManager.groundFractureAt(level, down, 2.2);
                PhotonFx.impact(down, 2.4);
                PhotonFx.shockwave(down.add(0, 0.1, 0), new Vec3(0, 1, 0), 3.0);
                if (target != null) BladeFx.spray(level, eyes(target), new Vec3(0, 1, 0), 14, 0.3);
                sound(level, down, SoundEvents.GENERIC_EXPLODE, 0.6f, 0.8f);
                sound(level, down, SoundEvents.ANVIL_LAND, 0.4f, 0.5f);
                sound(level, down, dev.bgblades.registry.ModSounds.HIT_FINISHER.get(), 1.0f, 0.8f);
                EffectsManager.shake(down, 1.3f, 10);
                if (target == mc.player) BloodScreen.splash(0.6f);
            }
            default -> { }
        }
    }

    /**
     * The scissor cut of the final lands: two red cuts across the neck, blood; the head flies up off the neck turning
     * slowly all the way, and the body without it falls slowly forward to the ground, where the neck pours a fan of
     * blood ahead of it (bodies with a head on a neck: humanoids).
     */
    private static void finalCut(ClientLevel level, LivingEntity a, LivingEntity t, Minecraft mc) {
        Vec3 neck = ClientFxJoints.joint(t, "Head");
        if (neck == null) neck = t.position().add(0, t.getBbHeight() * 0.82, 0);
        Vec3 fwd = facing(a);
        Vec3 right = new Vec3(-fwd.z, 0, fwd.x);
        MalakorFx.landed(level, a, t, neck, CombatAction.MK_S1_FINAL);
        SlashFx.mark(a, neck, 6, 2.8, 0.14, true);
        SlashFx.mark(a, neck, -6, 2.8, 0.14, true);
        PhotonFx.blood(neck, right, 12, 0.24);
        PhotonFx.blood(neck, right.scale(-1), 12, 0.24);
        if (dev.bgblades.combat.LimbSystem.hasLimbs(t)) {
            RandomSource r = level.random;
            Vec3 vel = right.scale(0.03).add(fwd.scale(0.04)).add(0, 0.62 + r.nextDouble() * 0.08, 0);
            SeveredLimbs.head(level, t, vel, new org.joml.Vector3f(0.05f, 0.09f, 0.04f));
            // the body in its place: without the head, falling slowly forward
            dev.bgblades.client.fx.TornHalves.spawnHeadlessFall(level, t, 26);
            ClientImpale.markTorn(t.getId());
            for (int i = 0; i < 4; i++) BladeFx.spray(level, neck, new Vec3(0, 1, 0).add(BladeFx.sphere(r, 0.2)).normalize(), 10, 0.4);
        } else {
            BladeFx.spray(level, neck, new Vec3(0, 1, 0), 18, 0.3);
        }
        sound(level, neck, SoundEvents.TRIDENT_HIT, 1.0f, 0.7f);
        sound(level, neck, SoundEvents.PLAYER_ATTACK_CRIT, 1.0f, 0.7f);
        sound(level, neck, dev.bgblades.registry.ModSounds.HIT_FINISHER.get(), 1.0f, 0.85f);
        sound(level, neck, SoundEvents.SLIME_SQUISH, 1.0f, 0.6f);
        EffectsManager.shake(neck, 1.2f, 10);
        if (t == mc.player) BloodScreen.splash(1.0f);
    }

    /**
     * Every frame, while he turns it round on its shoulders and while the two go over: both are drawn turned the
     * same way at the same moment - the turn is worked out here from when it started (the server's own curve) and
     * put on both, and he is put on its neck for that turn. Without this the victim (smoothed over a few ticks) and
     * he (placed every tick) turned out of step.
     */
    public static void syncFrame(float partial) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;
        for (Map.Entry<Integer, State> en : STATES.entrySet()) {
            State s = en.getValue();
            if (s.spinAt < 0 || (s.phase != MkStrikeSystem.SPIN && s.phase != MkStrikeSystem.FALL)) continue;
            Entity owner = level.getEntity(en.getKey()), target = s.targetId >= 0 ? level.getEntity(s.targetId) : null;
            float k = 1f;
            if (s.phase == MkStrikeSystem.SPIN) {
                float u = Mth.clamp((ticks - s.spinAt + partial) / (float) MkStrikeSystem.SPIN_TICKS, 0f, 1f);
                k = u * u * (3f - 2f * u);
            }
            float yaw = s.baseYaw + 180f * k;
            if (target != null) turn(target, yaw);
            if (owner != null) {
                turn(owner, yaw);
                if (s.phase == MkStrikeSystem.SPIN && s.feet != null) {
                    float r = yaw * Mth.DEG_TO_RAD;
                    Vec3 back = new Vec3(Mth.sin(r), 0, -Mth.cos(r));
                    Vec3 at = s.feet.add(0, (MkStrikeSystem.HIPS + MkStrikeSystem.SPINE) * s.scale - MkStrikeSystem.SEAT, 0)
                            .add(back.scale(MkStrikeSystem.SEAT_BACK));
                    owner.setPos(at.x, at.y, at.z);
                    owner.xo = owner.xOld = at.x;
                    owner.yo = owner.yOld = at.y;
                    owner.zo = owner.zOld = at.z;
                }
            }
        }
    }

    private static void turn(Entity e, float yaw) {
        e.setYRot(yaw);
        e.yRotO = yaw;
        if (e instanceof LivingEntity l) {
            l.yBodyRot = l.yBodyRotO = yaw;
            l.yHeadRot = l.yHeadRotO = yaw;
        }
    }

    /** Where its eyes are: the front of its head. */
    private static Vec3 eyes(Entity t) {
        return t.getEyePosition().add(facing(t).scale(0.26));
    }

    /** A burst of red smoke (his kama's aura) the size of a body, gone in about 0.3 s. */
    private static void smoke(ClientLevel level, Vec3 feet, double height) {
        RandomSource r = level.random;
        for (int i = 0; i < 46; i++) {
            Vec3 p = feet.add((r.nextDouble() - 0.5) * 0.9, r.nextDouble() * height * 1.05, (r.nextDouble() - 0.5) * 0.9);
            Vec3 v = new Vec3(p.x - feet.x, 0, p.z - feet.z).scale(0.12).add(BladeFx.sphere(r, 0.02));
            BladeFx.add(level, ModParticles.MK_SMOKE.get(), p, v);
        }
    }

    private static void dust(ClientLevel level, Vec3 at, RandomSource r) {
        BlockState ground = level.getBlockState(BlockPos.containing(at.x, at.y - 0.2, at.z));
        if (ground.isAir()) return;
        // the broken ground of an earlier blow (Epic Fight's fracture) has no particle texture: dirt instead
        if (!"minecraft".equals(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(ground.getBlock()).getNamespace()))
            ground = net.minecraft.world.level.block.Blocks.DIRT.defaultBlockState();
        for (int i = 0; i < 30; i++) {
            Vec3 p = at.add((r.nextDouble() - 0.5) * 2.2, 0.1, (r.nextDouble() - 0.5) * 2.2);
            level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, ground), p.x, p.y, p.z,
                    (r.nextDouble() - 0.5) * 0.3, 0.2 + r.nextDouble() * 0.3, (r.nextDouble() - 0.5) * 0.3);
        }
    }

    // ================================================================== tick
    public static void tick(Minecraft mc) {
        ticks++;
        MkCamLock.tick(mc);
        ClientLevel level = mc.level;
        if (level == null) return;
        // on its shoulders: his own client holds still (the server places him every tick)
        State own = mc.player == null ? null : STATES.get(mc.player.getId());
        if (own != null && ((own.phase >= MkStrikeSystem.TP2 && own.phase < MkStrikeSystem.IMPACT)
                || own.phase == MkStrikeSystem.F_TP || own.phase == MkStrikeSystem.F_CUT)) {
            mc.player.setDeltaMovement(Vec3.ZERO);
            mc.player.fallDistance = 0;
        }
        if (ticks % 2 != 0) return;
        // the eyes bleed while he rides it round
        for (State s : STATES.values()) {
            if (s.phase != MkStrikeSystem.GOUGE && s.phase != MkStrikeSystem.SPIN && s.phase != MkStrikeSystem.FALL) continue;
            Entity t = s.targetId >= 0 ? level.getEntity(s.targetId) : null;
            if (t == null) continue;
            BladeFx.spray(level, eyes(t), facing(t).add(0, -0.3, 0), 3, 0.08);
        }
    }

}
