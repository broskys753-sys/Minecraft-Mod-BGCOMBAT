package dev.bgblades.client;

import dev.bgblades.BGBlades;
import dev.bgblades.client.animation.AnimationSystem;
import dev.bgblades.client.fx.BladeFx;
import dev.bgblades.client.fx.BloodScreen;
import dev.bgblades.client.fx.EffectsManager;
import dev.bgblades.client.fx.SlashFx;
import dev.bgblades.combat.CombatAction;
import dev.bgblades.combat.CounterSystem;
import dev.bgblades.config.CombatConfig;
import dev.bgblades.network.NetworkManager;
import dev.bgblades.registry.ModParticles;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * Ability 4 - counter attack, on the client: the right blade drawn in and out (BladeRenderer asks
 * {@link #rightBlade}), the owner kept still, the one held by the face drawn in the hand from the owner's own
 * positions, and the effects: the counter going off (a flash, a ring of wind, a hard shake), the grip, the blade
 * bursting out through the hold, the throw.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, value = Dist.CLIENT)
public final class ClientCounter {
    private static final class State {
        int phase = CounterSystem.SHEATHE;
        int targetId = -1;
        long since;
    }

    private static final Map<Integer, State> STATES = new HashMap<>();
    private static long ticks;
    private static long readyAt;
    private static int cooldownTotal = 1;

    private ClientCounter() {}

    public static boolean isBusy(Entity e) {
        return e != null && STATES.containsKey(e.getId());
    }

    /** Held by the face: nothing moves it but the hand. */
    public static boolean isHeld(Entity e) {
        if (e == null) return false;
        for (State s : STATES.values())
            if (s.targetId == e.getId() && (s.phase == CounterSystem.GRAB || s.phase == CounterSystem.BURST
                    || s.phase == CounterSystem.F_GRAB)) return true;
        return false;
    }

    /** How far the right blade is out (0..1): drawn into the forearm, bursting out through the hold, or back out. */
    public static float rightBlade(Entity e, float partial) {
        State s = STATES.get(e.getId());
        if (s == null) return 1f;
        CombatConfig cfg = CombatConfig.get();
        float age = ticks - s.since + partial;
        return switch (s.phase) {
            case CounterSystem.SHEATHE -> 1f - Mth.clamp((age - 1f) / 5f, 0f, 1f);
            case CounterSystem.STANCE, CounterSystem.GRAB -> 0f;
            // out in a burst, in a tick and a half
            case CounterSystem.BURST -> Mth.clamp((age - (cfg.counterBurstTick - 1.2f)) / 1.5f, 0f, 1f);
            case CounterSystem.REARM -> Mth.clamp((age - 4f) / 5f, 0f, 1f);
            // the final: it is the forehead blade that does it; the right one comes back out at the end
            case CounterSystem.F_GRAB -> 0f;
            case CounterSystem.F_END -> Mth.clamp((age - 9f) / 3f, 0f, 1f);
            default -> 1f;
        };
    }

    /**
     * How far the forehead blade is out (0..1): drawn into the head with the right blade, out again at the end - in
     * the final, out slowly through the held skull while the x-ray plays (all the way at the cut).
     */
    public static float headBlade(Entity e, float partial) {
        State s = STATES.get(e.getId());
        if (s == null) return 1f;
        CombatConfig cfg = CombatConfig.get();
        float age = ticks - s.since + partial;
        return switch (s.phase) {
            case CounterSystem.SHEATHE -> 1f - Mth.clamp((age - 2f) / 3f, 0f, 1f);
            case CounterSystem.STANCE, CounterSystem.GRAB -> 0f;
            case CounterSystem.BURST -> Mth.clamp((age - 10f) / 3f, 0f, 1f);
            case CounterSystem.REARM -> Mth.clamp((age - 5f) / 3f, 0f, 1f);
            case CounterSystem.F_GRAB -> {
                float x0 = CounterCinema.xrayStart(), x1 = cfg.counterFinalCutTick;
                float k = Mth.clamp((age - x0) / (x1 - x0), 0f, 1f);
                yield k * k * (3f - 2f * k);
            }
            default -> 1f;
        };
    }

    /** Test log: the counter phase this entity is in (-1 = none). */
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

    private static void sound(ClientLevel level, Vec3 at, SoundEvent s, float vol, float pitch) {
        level.playLocalSound(at.x, at.y, at.z, s, SoundSource.PLAYERS, vol, pitch, false);
    }

    private static Vec3 facing(float yawDeg) {
        float yaw = yawDeg * Mth.DEG_TO_RAD;
        return new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw));
    }

    private static Vec3 head(Entity t) {
        return t.position().add(0, t.getBbHeight() * 0.88, 0);
    }

    // ================================================================== messages
    public static void onMessage(NetworkManager.CounterMsg m) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;
        Entity owner = level.getEntity(m.ownerId());
        Entity target = m.targetId() >= 0 ? level.getEntity(m.targetId()) : null;
        if (owner == mc.player) {
            readyAt = ticks + m.cooldown();
            if (m.phase() == CounterSystem.SHEATHE) cooldownTotal = Math.max(1, m.cooldown());
        }
        if (m.phase() == CounterSystem.END) {
            STATES.remove(m.ownerId());
            return;
        }
        if (!(owner instanceof LivingEntity a)) return;
        State s = STATES.computeIfAbsent(m.ownerId(), k -> new State());
        if (m.phase() != CounterSystem.PUSH && m.phase() != CounterSystem.F_CUT) {
            s.phase = m.phase();
            s.since = ticks;
        }
        if (target != null) s.targetId = target.getId();
        RandomSource rnd = level.random;
        switch (m.phase()) {
            case CounterSystem.SHEATHE -> BladeFx.sheatheSound(level, a, false);
            case CounterSystem.STANCE -> sound(level, a.position(), SoundEvents.ARMOR_EQUIP_CHAIN, 0.6f, 0.6f);
            case CounterSystem.GRAB, CounterSystem.F_GRAB -> {
                if (target instanceof LivingEntity t && m.phase() == CounterSystem.F_GRAB) {
                    // the final: the white flash for both of them, the film for the one who countered
                    if (a == mc.player) faceTowards(mc.player, t);
                    if (a == mc.player || t == mc.player) CounterCinema.begin(mc, a, t, a == mc.player);
                    sound(level, head(t), SoundEvents.WARDEN_HEARTBEAT, 1.0f, 0.6f);
                }
                if (target instanceof LivingEntity t) {
                    Vec3 h = head(t);
                    // the counter going off: a white flash and sparks where the blow was caught, a ring of wind
                    BladeFx.add(level, ModParticles.BLADE_FLASH.get(), h, Vec3.ZERO);
                    for (int i = 0; i < 10; i++)
                        BladeFx.add(level, ModParticles.BLOCK_SPARK.get(), h, BladeFx.sphere(rnd, 0.35));
                    BladeFx.add(level, ModParticles.WIND_RING.get(), a.position().add(0, 0.1, 0), new Vec3(0, 2.6, 0));
                    for (int i = 0; i < 6; i++)
                        BladeFx.add(level, ModParticles.DUST_PUFF.get(), a.position().add(BladeFx.sphere(rnd, 0.5)).add(0, 0.1, 0),
                                BladeFx.sphere(rnd, 0.05).add(0, 0.02, 0));
                    sound(level, h, SoundEvents.TRIDENT_RETURN, 1.0f, 0.6f);
                    sound(level, h, SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1.0f, 0.5f);
                    sound(level, h, SoundEvents.ANVIL_LAND, 0.35f, 1.8f);
                    EffectsManager.shake(h, 0.7f, 6);
                    if (t instanceof Player) AnimationSystem.playAction(t, CombatAction.COUNTER_GRABBED);
                    if (t == mc.player) EffectsManager.shakeHard(0.5f, 6);
                    if (a == mc.player) faceTowards(mc.player, t);
                }
            }
            case CounterSystem.BURST -> {
                sound(level, a.position(), SoundEvents.ARMOR_EQUIP_NETHERITE, 0.9f, 0.6f);
                SlashFx.arm(a, CombatAction.COUNTER_BURST);
            }
            case CounterSystem.PUSH -> {
                if (target instanceof LivingEntity t) burst(mc, level, a, t);
            }
            case CounterSystem.F_CUT -> {
                if (target instanceof LivingEntity t) behead(mc, level, a, t);
            }
            case CounterSystem.REARM -> {
                sound(level, a.position(), SoundEvents.ARMOR_EQUIP_NETHERITE, 0.8f, 0.8f);
                sound(level, a.position(), SoundEvents.SLIME_SQUISH_SMALL, 0.7f, 0.7f);
            }
            default -> { }
        }
    }

    /** The right blade bursting out of the forearm through the hold: blood out of the back of the head, the throw. */
    private static void burst(Minecraft mc, ClientLevel level, LivingEntity a, LivingEntity t) {
        RandomSource rnd = level.random;
        Vec3 f = facing(a.getYRot());
        Vec3 h = head(t);
        BladeFx.spray(level, h, f.add(0, 0.2, 0).normalize(), 26, 0.5);
        BladeFx.spray(level, h, f.scale(-1).add(0, 0.5, 0).normalize(), 8, 0.25);
        for (int i = 0; i < 8; i++)
            BladeFx.add(level, ModParticles.BLOOD_MIST.get(), h.add(f.scale(0.4)).add(BladeFx.sphere(rnd, 0.3)), f.scale(0.12).add(BladeFx.sphere(rnd, 0.04)));
        BladeFx.add(level, ModParticles.BLADE_FLASH.get(), h.add(f.scale(0.3)), Vec3.ZERO);
        // the thrust drives the air ahead of it
        BladeFx.add(level, ModParticles.WIND_RING.get(), h.add(f.scale(0.5)), f.scale(1.6));
        level.addParticle(ParticleTypes.SWEEP_ATTACK, h.x + f.x * 0.6, h.y, h.z + f.z * 0.6, 0, 0, 0);
        sound(level, h, SoundEvents.TRIDENT_HIT, 1.1f, 0.7f);
        sound(level, h, SoundEvents.SLIME_SQUISH, 1.0f, 0.5f);
        sound(level, h, SoundEvents.PLAYER_ATTACK_STRONG, 1.0f, 0.6f);
        sound(level, h, SoundEvents.GENERIC_EXPLODE, 0.35f, 1.6f);
        EffectsManager.shake(h, 0.9f, 8);
        if (t == mc.player) BloodScreen.splash(1.0f);
        else if (a == mc.player) BloodScreen.splash(0.4f);
    }

    /** The final's cut: the skull split by the blade, the head flies off upward, the body drops and falls back. */
    private static void behead(Minecraft mc, ClientLevel level, LivingEntity a, LivingEntity t) {
        RandomSource rnd = level.random;
        Vec3 f = facing(a.getYRot());
        Vec3 h = head(t);
        Vec3 neck = t.position().add(0, t.getBbHeight() * 0.75, 0);
        // the head torn upward off the forehead blade, slowed down for the first moments of its flight
        dev.bgblades.client.fx.TornHalves.spawnBeheaded(level, t, f.scale(-0.08).add(0, 0.46, 0), f);
        ClientImpale.markTorn(t.getId());
        CounterCinema.cut();
        // the blood: a fountain out of the neck, a spray out of the back of the skull, mist
        for (int i = 0; i < 4; i++) BladeFx.spray(level, neck, new Vec3(0, 1, 0).add(BladeFx.sphere(rnd, 0.25)).normalize(), 12, 0.45);
        BladeFx.spray(level, h, f.add(0, 0.4, 0).normalize(), 24, 0.5);
        for (int i = 0; i < 10; i++)
            BladeFx.add(level, ModParticles.BLOOD_MIST.get(), h.add(BladeFx.sphere(rnd, 0.35)), BladeFx.sphere(rnd, 0.05).add(0, 0.03, 0));
        // bone: a few pale shards
        for (int i = 0; i < 10; i++)
            BladeFx.add(level, ModParticles.IMPACT_SPARK.get(), h, f.scale(0.2).add(BladeFx.sphere(rnd, 0.25)).add(0, 0.15, 0));
        BladeFx.add(level, ModParticles.BLADE_FLASH.get(), h, Vec3.ZERO);
        dev.bgblades.client.fx.BloodStains.splatter(level, h, f, 10, 4.0);
        dev.bgblades.client.fx.BloodStains.pool(level, t.position().add(0, 0.05, 0), 1.4);
        sound(level, h, SoundEvents.SKELETON_HURT, 1.0f, 0.5f);
        sound(level, h, SoundEvents.BONE_BLOCK_BREAK, 1.2f, 0.6f);
        sound(level, h, SoundEvents.SLIME_SQUISH, 1.2f, 0.4f);
        sound(level, h, SoundEvents.TRIDENT_HIT, 1.0f, 0.5f);
        EffectsManager.shake(h, 1.0f, 10);
        if (t == mc.player) BloodScreen.splash(1.0f);
        else if (a == mc.player) BloodScreen.splash(0.5f);
    }

    private static void faceTowards(LocalPlayer p, Entity t) {
        float yaw = (float) (Mth.atan2(t.getZ() - p.getZ(), t.getX() - p.getX()) * Mth.RAD_TO_DEG) - 90f;
        p.setYRot(yaw);
        p.yRotO = yaw;
        p.setYHeadRot(yaw);
        p.yBodyRot = yaw;
    }

    // ================================================================== tick
    public static void tick(Minecraft mc) {
        ClientLevel level = mc.level;
        if (level == null) {
            clear();
            return;
        }
        ticks++;
        CounterCinema.tick(mc);
        CombatConfig cfg = CombatConfig.get();
        Iterator<Map.Entry<Integer, State>> it = STATES.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Integer, State> en = it.next();
            State s = en.getValue();
            Entity ae = level.getEntity(en.getKey());
            if (!(ae instanceof LivingEntity a) || ticks - s.since > 20L * 6) {
                it.remove();
                continue;
            }
            Entity te = s.targetId >= 0 ? level.getEntity(s.targetId) : null;
            boolean holding = s.phase == CounterSystem.GRAB || s.phase == CounterSystem.F_GRAB
                    || (s.phase == CounterSystem.BURST && ticks - s.since < cfg.counterBurstTick);
            if (holding && te instanceof LivingEntity t) {
                if (t != mc.player) place(a, t, cfg);
                if ((ticks - s.since) % 6 == 0) BladeFx.bleed(level, head(t), 1);
            }
            // standing still: no sliding, no keys (see onInput)
            if (a == mc.player) {
                Vec3 v = a.getDeltaMovement();
                a.setDeltaMovement(0, Math.min(v.y, 0), 0);
            }
            // a faint dark shimmer round the waiting stance
            if (s.phase == CounterSystem.STANCE && (ticks - s.since) % 3 == 0) {
                RandomSource r = level.random;
                Vec3 p = a.position().add((r.nextDouble() - 0.5) * 1.0, r.nextDouble() * a.getBbHeight(), (r.nextDouble() - 0.5) * 1.0);
                level.addParticle(ParticleTypes.SMOKE, p.x, p.y, p.z, 0, 0.02, 0);
            }
        }
    }

    /** Held by the face, drawn on this client from the owner's own positions (no lag behind the hand). */
    private static void place(LivingEntity a, LivingEntity t, CombatConfig cfg) {
        Vec3 now = spot(a.getX(), a.getY(), a.getZ(), a.getYRot(), cfg);
        Vec3 then = spot(a.xo, a.yo, a.zo, a.yRotO, cfg);
        t.setPos(now.x, now.y, now.z);
        t.xo = t.xOld = then.x;
        t.yo = t.yOld = then.y;
        t.zo = t.zOld = then.z;
        t.setDeltaMovement(Vec3.ZERO);
        float yaw = (float) (Mth.atan2(a.getZ() - now.z, a.getX() - now.x) * Mth.RAD_TO_DEG) - 90f;
        t.setYRot(yaw);
        t.yRotO = yaw;
        t.yBodyRot = t.yBodyRotO = yaw;
        t.yHeadRot = t.yHeadRotO = yaw;
    }

    private static Vec3 spot(double x, double y, double z, float yaw, CombatConfig cfg) {
        Vec3 f = facing(yaw), right = new Vec3(-f.z, 0, f.x);
        return new Vec3(x, y, z).add(f.scale(cfg.counterHoldForward)).add(right.scale(cfg.counterHoldRight)).add(0, cfg.counterHoldLift, 0);
    }

    /** The whole counter: the owner's movement keys do nothing. */
    @SubscribeEvent
    public static void onInput(net.minecraftforge.client.event.MovementInputUpdateEvent event) {
        if (!isBusy(event.getEntity())) return;
        net.minecraft.client.player.Input in = event.getInput();
        in.forwardImpulse = 0;
        in.leftImpulse = 0;
        in.up = in.down = in.left = in.right = false;
        in.jumping = false;
        in.shiftKeyDown = false;
    }

    public static void clear() {
        STATES.clear();
        CounterCinema.clear();
    }
}
