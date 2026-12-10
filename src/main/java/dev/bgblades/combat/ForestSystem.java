package dev.bgblades.combat;

import dev.bgblades.BGBlades;
import dev.bgblades.combat.state.CombatState;
import dev.bgblades.combat.state.CombatStateType;
import dev.bgblades.combat.state.CombatStates;
import dev.bgblades.config.CombatConfig;
import dev.bgblades.network.NetworkManager;
import dev.bgblades.registry.ModDamageTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingFallEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Ability 4 - garden of blades (key G, the blade demon; it replaced the counter). He springs up and drives both
 * forearm blades down into the ground: black cracks run out from him in a ring that widens to forestRadius, and as
 * the ring passes under each body around him, blades like his burst out of the ground beneath it and run it through,
 * lifting it forestLift blocks, held there bleeding. After forestHoldTicks he rips his blades out of the ground: every
 * blade of the garden shatters, the bodies drop - and those the rip kills are torn in two by the blades going. It
 * cannot be blocked. Server side; the clients get the phases through {@link NetworkManager.ForestMsg}.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID)
public final class ForestSystem {
    /** Phases sent to the clients. */
    public static final int PLUNGE = 0, SPREAD = 1, IMPALE = 2, RIP = 3, SPLIT = 4, END = 5;

    private static final class Garden {
        final LivingEntity owner;
        int phase = PLUNGE;
        int ticks;
        Vec3 centre = Vec3.ZERO;
        final List<Caught> caught = new ArrayList<>();
        final List<LivingEntity> passed = new ArrayList<>();

        Garden(LivingEntity owner) {
            this.owner = owner;
        }
    }

    private static final class Caught {
        final LivingEntity body;
        final Vec3 spot;
        int age;

        Caught(LivingEntity body, Vec3 spot) {
            this.body = body;
            this.spot = spot;
        }
    }

    private static final Map<LivingEntity, Garden> ACTIVE = new WeakHashMap<>();
    private static final Map<LivingEntity, Garden> HELD = new WeakHashMap<>();
    private static final Map<LivingEntity, Long> READY_AT = new WeakHashMap<>();
    private static final Map<LivingEntity, Long> NO_FALL_UNTIL = new WeakHashMap<>();

    private ForestSystem() {}

    public static boolean isBusy(LivingEntity e) {
        return ACTIVE.containsKey(e);
    }

    /** Run through on a blade of the garden: nothing moves it. */
    public static boolean isHeld(LivingEntity e) {
        return HELD.containsKey(e);
    }

    public static int phaseOf(LivingEntity e) {
        Garden g = ACTIVE.get(e);
        return g == null ? -1 : g.phase;
    }

    public static int caughtCount(LivingEntity e) {
        Garden g = ACTIVE.get(e);
        return g == null ? 0 : g.caught.size();
    }

    public static int cooldownLeft(LivingEntity e) {
        Long at = READY_AT.get(e);
        return at == null ? 0 : (int) Math.max(0, at - e.level().getGameTime());
    }

    public static void resetCooldown(LivingEntity e) {
        READY_AT.remove(e);
    }

    private static boolean taken(LivingEntity e) {
        return HELD.containsKey(e) || ImpaleSystem.isHeld(e) || TendrilSystem.isHeld(e) || RushSystem.isHeld(e)
                || CounterSystem.isHeld(e) || ShadowSlashSystem.isHeld(e) || SkySystem.isHeld(e) || FlurrySystem.isHeld(e);
    }

    /** Asked for by the key: on the ground, both arms (both blades go into it). */
    public static void request(ServerPlayer player, int seq) {
        CombatState s = CombatStates.get(player);
        CombatConfig cfg = CombatConfig.get();
        if (!s.combatMode || !CombatSystem.canUseCombat(player, s) || !LimbSystem.pairIntact(player, LimbSystem.ARM_R)
                || ACTIVE.containsKey(player) || cooldownLeft(player) > 0
                || !(s.is(CombatStateType.IDLE) || s.is(CombatStateType.ENDLAG)) || !player.onGround()) {
            NetworkManager.sendReject(player, seq);
            s.selfDirty = true;
            return;
        }
        s.blockHeld = false;
        s.bufferedM1 = false;
        Garden g = new Garden(player);
        ACTIVE.put(player, g);
        READY_AT.put(player, player.level().getGameTime() + cfg.forestCooldownTicks);
        NetworkManager.sendAction(player, CombatAction.FOREST_PLUNGE, -1);
        NetworkManager.sendForest(player, null, PLUNGE, Vec3.ZERO, cfg.forestCooldownTicks);
    }

    // ================================================================== tick
    @SubscribeEvent
    public static void onTick(LivingEvent.LivingTickEvent event) {
        LivingEntity e = event.getEntity();
        if (e.level().isClientSide) return;
        Garden g = ACTIVE.get(e);
        if (g == null) return;
        CombatConfig cfg = CombatConfig.get();
        g.ticks++;
        LivingEntity a = g.owner;
        a.setDeltaMovement(0, Math.min(0, a.getDeltaMovement().y), 0);
        if (!a.isAlive() || LimbSystem.isDowned(a)) {
            finish(g, cfg, false);
            return;
        }
        for (Caught c : g.caught) {
            c.age++;
            hold(c);
        }
        switch (g.phase) {
            case PLUNGE -> {
                if (g.ticks >= cfg.forestPlungeHitTick) {
                    // the blades go into the ground: the ring starts to run out from him
                    Vec3 gc = ground(a.level(), a.position().add(lookFlat(a).scale(0.9)), a.getY());
                    g.centre = gc != null ? gc : a.position();
                    g.phase = SPREAD;
                    g.ticks = 0;
                    NetworkManager.sendForest(a, null, SPREAD, g.centre, cooldownLeft(a));
                }
            }
            case SPREAD -> {
                // the ring reaches out to forestRadius over forestSpreadTicks: what it passes under is run through
                double r = cfg.forestRadius * Math.min(1.0, g.ticks / (double) cfg.forestSpreadTicks);
                for (LivingEntity t : a.level().getEntitiesOfClass(LivingEntity.class, a.getBoundingBox().inflate(cfg.forestRadius + 1, 4, cfg.forestRadius + 1),
                        t -> t != a && t.isAlive() && t.isAttackable() && !t.isSpectator() && !(t instanceof Player p && p.isCreative()))) {
                    if (g.passed.contains(t) || taken(t)) continue;
                    double dx = t.getX() - g.centre.x, dz = t.getZ() - g.centre.z;
                    double d = Math.sqrt(dx * dx + dz * dz);
                    if (d > r || d > cfg.forestRadius) continue;
                    g.passed.add(t);
                    Vec3 base = ground(a.level(), t.position(), t.getY());
                    if (base == null || t.getY() - base.y > 3.0 || Math.abs(base.y - g.centre.y) > 4.0) continue;
                    impale(g, t, base, cfg);
                }
                if (g.ticks >= cfg.forestSpreadTicks + cfg.forestHoldTicks) {
                    g.phase = RIP;
                    g.ticks = 0;
                    NetworkManager.sendAction(a, CombatAction.FOREST_RIP, -1);
                }
            }
            case RIP -> {
                if (g.ticks == cfg.forestRipHitTick) rip(g, cfg);
                if (g.ticks >= cfg.forestRipTicks) finish(g, cfg, true);
            }
            default -> { }
        }
        if (g.phase == SPREAD && g.ticks % 10 == 0) {
            for (Caught c : g.caught) if (c.body.isAlive()) hurt(c.body, a, cfg.forestBleedDamage);
        }
        if (g.phase == SPREAD && g.ticks == 1) NetworkManager.sendAction(a, CombatAction.FOREST_HOLD, -1);
    }

    /** Run through from below: lifted off the ground on the blades, stunned, held. */
    private static void impale(Garden g, LivingEntity t, Vec3 base, CombatConfig cfg) {
        LivingEntity a = g.owner;
        Caught c = new Caught(t, base.add(0, cfg.forestLift, 0));
        g.caught.add(c);
        HELD.put(t, g);
        t.setNoGravity(true);
        CombatState ts = CombatStates.get(t);
        ts.setType(CombatStateType.HITSTUN, cfg.forestHoldTicks + cfg.forestSpreadTicks + 20);
        ts.selfDirty = true;
        hold(c);
        hurt(t, a, cfg.forestImpaleDamage);
        if (t.isAlive()) CombatSystem.playAbilityReaction(t, CombatAction.RUSH_IMPALED);
        NetworkManager.sendForest(a, t, IMPALE, base, cooldownLeft(a));
    }

    private static void hold(Caught c) {
        LivingEntity t = c.body;
        if (!t.isAlive()) return;
        t.setDeltaMovement(Vec3.ZERO);
        t.fallDistance = 0;
        if (t instanceof Mob mob) MobControl.hold(mob);
        if (t.position().distanceToSqr(c.spot) > 0.01) {
            if (t instanceof ServerPlayer sp) sp.connection.teleport(c.spot.x, c.spot.y, c.spot.z, sp.getYRot(), sp.getXRot());
            else {
                t.moveTo(c.spot.x, c.spot.y, c.spot.z, t.getYRot(), t.getXRot());
                t.hurtMarked = true;
            }
        }
    }

    /** He rips the blades out: the garden shatters, the bodies drop; the ones it kills are torn in two. */
    private static void rip(Garden g, CombatConfig cfg) {
        LivingEntity a = g.owner;
        NetworkManager.sendForest(a, null, RIP, g.centre, cooldownLeft(a));
        for (Caught c : g.caught) {
            LivingEntity t = c.body;
            HELD.remove(t);
            t.setNoGravity(false);
            if (!t.isAlive()) continue;
            // the rip first (armour takes its share): whoever it kills - or leaves with next to nothing - is torn in two
            hurt(t, a, cfg.forestRipDamage);
            if (!t.isAlive() || t.getHealth() <= 1.0f) {
                NetworkManager.sendForest(a, t, SPLIT, t.position(), cooldownLeft(a));
                if (t.isAlive()) t.kill();
                continue;
            }
            if (t.isAlive()) {
                CombatState ts = CombatStates.get(t);
                ts.setType(CombatStateType.KNOCKDOWN, cfg.forestKnockdownTicks);
                ts.selfDirty = true;
                CombatSystem.playKnockdown(t);
                NO_FALL_UNTIL.put(t, t.level().getGameTime() + 40);
            }
        }
        g.caught.clear();
    }

    private static void finish(Garden g, CombatConfig cfg, boolean done) {
        ACTIVE.remove(g.owner);
        for (Caught c : g.caught) {
            HELD.remove(c.body);
            c.body.setNoGravity(false);
            NO_FALL_UNTIL.put(c.body, c.body.level().getGameTime() + 40);
        }
        g.caught.clear();
        if (!done && g.phase != RIP) NetworkManager.sendForest(g.owner, null, RIP, g.centre, cooldownLeft(g.owner));
        NetworkManager.sendForest(g.owner, null, END, g.centre, cooldownLeft(g.owner));
    }

    private static void hurt(LivingEntity t, LivingEntity a, float amount) {
        t.invulnerableTime = 0;
        t.hurt(ModDamageTypes.punch(a), amount);
    }

    private static Vec3 lookFlat(LivingEntity a) {
        float yaw = a.getYRot() * ((float) Math.PI / 180f);
        return new Vec3(-Math.sin(yaw), 0, Math.cos(yaw));
    }

    /** The top of the ground under p (searching from a little above down to 4 blocks under), or null. */
    static Vec3 ground(Level level, Vec3 p, double fromY) {
        BlockPos.MutableBlockPos b = new BlockPos.MutableBlockPos();
        int x = (int) Math.floor(p.x), z = (int) Math.floor(p.z);
        for (int y = (int) Math.floor(fromY) + 1; y >= (int) Math.floor(fromY) - 5; y--) {
            b.set(x, y, z);
            var st = level.getBlockState(b);
            var shape = st.getCollisionShape(level, b);
            if (!shape.isEmpty()) return new Vec3(p.x, y + shape.max(net.minecraft.core.Direction.Axis.Y), p.z);
        }
        return null;
    }

    @SubscribeEvent
    public static void onFall(LivingFallEvent event) {
        LivingEntity e = event.getEntity();
        if (e.level().isClientSide) return;
        Long until = NO_FALL_UNTIL.get(e);
        if (HELD.containsKey(e) || (until != null && e.level().getGameTime() <= until)) event.setCanceled(true);
    }
}
