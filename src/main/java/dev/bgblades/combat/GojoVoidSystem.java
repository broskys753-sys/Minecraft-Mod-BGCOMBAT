package dev.bgblades.combat;

import dev.bgblades.BGBlades;
import dev.bgblades.combat.state.CombatState;
import dev.bgblades.combat.state.CombatStateType;
import dev.bgblades.combat.state.CombatStates;
import dev.bgblades.network.NetworkManager;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityTeleportEvent;
import net.minecraftforge.event.entity.ProjectileImpactEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingFallEvent;
import net.minecraftforge.event.entity.living.LivingKnockBackEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;

/**
 * 0.146: the first ability of Gojo while his ultimate runs (in place of GojoComboSystem): the domain. Ticks: the hand comes up and the
 * strip crosses the screens round him (0...GROW, as long as the user's first sound); a white half sphere grows from him to RADIUS blocks and what
 * is in its way goes (GROW...BLACK); all black for those inside (BLACK), the arm comes down, the glint in the left eye, the second sound (VOICE);
 * the user's second video (FILM, 30 frames a second, tick = FILM + frame / 1.5), its last picture held for 0.5 s more; both arms down, the head bows (BOW), white (WHITE...OPEN); then
 * the inside is the void of his third video for as long as its music lasts (OPEN...END), whoever is in there but Gojo nailed to the spot; it breaks,
 * and what was there comes back little by little (BACK ticks). The blocks: VoidBlocks. The pictures: client/fx/GojoVoidFx.
 * Till OPEN nothing touches him (SrUltimateSystem asks isBusy) and his ultimate runs SLOW times slower.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID)
public final class GojoVoidSystem {
    public static final int GROW = 38, BLACK = 98, CLEAR = 102, VOICE = 112, FILM = 159, BOW = 343, WHITE = 370, OPEN = 384, END = 869, BACK = 100;
    /** Blocks from him to the wall; how near one must be to see the strip; how much slower his ultimate runs. */
    public static final double RADIUS = 20, SEEN = 20;
    public static final int SLOW = 4;
    /** 0.154: how long those held take to come to themselves when it has broken; till then they still cannot move. */
    public static final int WAKE = 40;
    /** What a VoidMsg says. */
    public static final int START = 0, INSIDE = 1, BREAK = 2, CRACK = 3;

    private static final class Domain {
        final LivingEntity owner;
        final int id;
        final ServerLevel level;
        /** Its middle, on the floor. */
        final Vec3 at;
        final float yaw;
        int t = -1;
        /** When it broke (its own tick), -1 = it stands. */
        int broken = -1;
        VoidBlocks.Site site;
        /** Those the wall has passed over: they do not come out again. */
        final Map<LivingEntity, Boolean> caught = new WeakHashMap<>();
        final List<LivingEntity> victims = new ArrayList<>();
        LivingEntity chosen;
        final Map<Entity, Long> cracked = new WeakHashMap<>();

        Domain(LivingEntity owner, Vec3 at) {
            this.owner = owner;
            id = owner.getId();
            level = (ServerLevel) owner.level();
            this.at = at;
            yaw = owner.getYRot();
        }

        boolean stands() {
            return broken < 0;
        }
    }

    private static final List<Domain> ALL = new ArrayList<>();
    /** Who has done it in the ultimate that runs: once is all (the user's wish). */
    private static final Set<UUID> USED = new HashSet<>();
    /** Whoever was in there when it broke: no harm from the fall. */
    private static final Map<LivingEntity, Long> SPARED = new WeakHashMap<>();

    private GojoVoidSystem() {}

    /** How far the wall is from him at a tick (parts of one too). Server and client. */
    public static double radius(double t) {
        return RADIUS * Mth.clamp((t - GROW) / (BLACK - GROW), 0, 1);
    }

    /** 0.154: how far they have come to themselves, so many ticks after it broke (0...1). Server and client. */
    public static float woken(float ticks) {
        float w = Mth.clamp(ticks / WAKE, 0, 1);
        return w * w * (3 - 2 * w);
    }

    /** The way (yaw) somebody at p must stand to look at him: all through the film the one he faces looks at him. Server and client. */
    public static float towards(Vec3 middle, Vec3 p, float else_) {
        double dx = middle.x - p.x, dz = middle.z - p.z;
        return dx * dx + dz * dz < 0.01 ? else_ : (float) (Mth.atan2(-dx, dz) * Mth.RAD_TO_DEG);
    }

    // ================================================================== who asks
    private static Domain of(LivingEntity e) {
        for (Domain d : ALL) if (d.owner == e && d.stands()) return d;
        return null;
    }

    /** Up to the end of the film: he does nothing else. */
    public static boolean isBusy(LivingEntity e) {
        if (ALL.isEmpty()) return false;
        Domain d = of(e);
        return d != null && d.t < OPEN;
    }

    /** Nothing touches him: from when the wall grows to the end of the film (not while the strip is still on the screens). */
    public static boolean safe(LivingEntity e) {
        if (ALL.isEmpty()) return false;
        Domain d = of(e);
        return d != null && d.t >= GROW && d.t < OPEN;
    }

    /** In somebody's film: no move may take them out of it. */
    public static boolean filmed(LivingEntity e) {
        for (Domain d : ALL) if (d.stands() && d.t >= BLACK && d.t < OPEN && d.victims.contains(e)) return true;
        return false;
    }

    public static boolean running(LivingEntity e) {
        return !ALL.isEmpty() && of(e) != null;
    }

    /** 0.164: his domain stands and he is in it. */
    public static boolean within(LivingEntity e) {
        if (ALL.isEmpty()) return false;
        Domain d = of(e);
        return d != null && d.level == e.level() && away(d, e) <= RADIUS + 1;
    }

    /** 0.189: somebody is inside a domain that stands (anybody's; from when its wall is shut). */
    public static boolean holds(LivingEntity e) {
        for (Domain d : ALL) if (d.stands() && d.t >= BLACK && d.level == e.level() && away(d, e) <= RADIUS + 1) return true;
        return false;
    }

    private static Domain near(Level level, BlockPos p) {
        for (Domain d : ALL) if (d.level == level && d.site != null && d.site.holds(p)) return d;
        return null;
    }

    // ================================================================== the key
    public static void request(ServerPlayer player, int seq) {
        CombatState s = CombatStates.get(player);
        if (!s.combatMode || CharacterSystem.of(player) != CharacterType.GOJO || !SrUltimateSystem.isActive(player) || !CombatSystem.canUseCombat(player, s) || SrUltimateSystem.busyWithMove(player)
                || USED.contains(player.getUUID()) || !player.onGround() || player.isPassenger() || crowded(player) || !(s.is(CombatStateType.IDLE) || s.is(CombatStateType.ENDLAG))) {
            NetworkManager.sendReject(player, seq);
            s.selfDirty = true;
            return;
        }
        s.blockHeld = false;
        s.bufferedM1 = false;
        USED.add(player.getUUID());
        act(player);
    }

    /** Two of them never share a block (what one hid the other would put back as air). */
    private static boolean crowded(LivingEntity e) {
        for (Domain d : ALL) if (d.level == e.level() && d.at.distanceTo(e.position()) < RADIUS * 2 + 8) return true;
        return false;
    }

    /** The move itself, by anybody (the tests: by a husk). */
    public static void act(LivingEntity a) {
        Domain d = new Domain(a, new Vec3(a.getX(), Mth.floor(a.getY() + 0.01), a.getZ()));
        ALL.add(d);
        d.t = 0;
        a.setYBodyRot(a.getYRot());
        NetworkManager.sendAction(a, CombatAction.GOJO_U1, -1);
        tell(d, null);
    }

    /** That it runs, to all of the dimension or to one who has just come. */
    private static void tell(Domain d, ServerPlayer to) {
        NetworkManager.sendVoid(d.level, to, new NetworkManager.VoidMsg(d.id, START, d.at, d.yaw, d.t, new int[0]));
        if (d.t >= BLACK) NetworkManager.sendVoid(d.level, to, inside(d));
    }

    private static NetworkManager.VoidMsg inside(Domain d) {
        int[] ids = new int[d.victims.size() + 1];
        ids[0] = d.chosen == null ? -1 : d.chosen.getId();
        for (int i = 0; i < d.victims.size(); i++) ids[i + 1] = d.victims.get(i).getId();
        return new NetworkManager.VoidMsg(d.id, INSIDE, d.at, d.yaw, d.t, ids);
    }

    // ================================================================== its ticks
    @SubscribeEvent
    public static void onTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (!USED.isEmpty()) USED.removeIf(id -> {
            ServerPlayer p = event.getServer().getPlayerList().getPlayer(id);
            return p != null && !SrUltimateSystem.isActive(p);
        });
        Iterator<Domain> it = ALL.iterator();
        while (it.hasNext()) {
            Domain d = it.next();
            d.t++;
            if (d.stands()) {
                // (once it is whole it outlives neither him nor his leaving)
                if (!d.owner.isAlive() || d.owner.isRemoved() || d.owner.level() != d.level || d.t >= END) shatter(d);
                else tick(d);
            }
            if (!d.stands() && (d.site == null || d.site.restore(d.t - d.broken, BACK, d.at))) it.remove();
        }
    }

    private static void tick(Domain d) {
        if (d.t < OPEN) stay(d);
        if (!d.stands()) return;
        if (d.t == GROW) for (Mob m : d.level.getEntitiesOfClass(Mob.class, d.owner.getBoundingBox().inflate(32), m -> m.getTarget() == d.owner)) m.setTarget(null);
        if (d.t == GROW) d.site = VoidBlocks.survey(d.level, d.at, RADIUS);
        if (d.site != null && d.t <= BLACK) {
            d.site.clear(radius(d.t), d.t >= BLACK);
            sweep(d);
        }
        if (d.t == BLACK) close(d);
        if (d.t > BLACK) hold(d);
        if (d.t >= BLACK) watch(d);
    }

    /** He stands where he stood: nobody pushes him, and once the wall grows nothing strikes him. */
    private static void stay(Domain d) {
        LivingEntity a = d.owner;
        CombatState s = CombatStates.get(a);
        if (d.t < GROW) { // (while the strip is on the screens he can be struck out of it: the user's wish)
            if (s.type().isIncapacitated() || GojoComboSystem.filmed(a) || GojoPullSystem.filmed(a) || GojoCounterSystem.filmed(a)) {
                shatter(d);
                return;
            }
        } else {
            s.invulnerableUntil = d.level.getGameTime() + 3;
            if (s.type().isIncapacitated()) s.setType(CombatStateType.IDLE, -1);
        }
        a.setDeltaMovement(0, Math.min(0, a.getDeltaMovement().y), 0);
        a.fallDistance = 0;
        a.clearFire();
        if (a.position().subtract(d.at).horizontalDistanceSqr() > 0.04) {
            if (a instanceof ServerPlayer p) p.connection.teleport(d.at.x, p.getY(), d.at.z, p.getYRot(), p.getXRot());
            else a.setPos(d.at.x, a.getY(), d.at.z);
        }
    }

    private static boolean counts(Domain d, Entity e) {
        return e instanceof LivingEntity v && v != d.owner && v.isAlive() && !(v instanceof ArmorStand) && !v.isSpectator();
    }

    private static double away(Domain d, Entity e) {
        return e.position().subtract(d.at).length();
    }

    /** The wall goes over whoever does not get away from it; from then on it is a wall to them too. */
    private static void sweep(Domain d) {
        double r = radius(d.t);
        for (LivingEntity v : d.level.getEntitiesOfClass(LivingEntity.class, new AABB(d.at, d.at).inflate(RADIUS + 6), v -> counts(d, v) && v.getY() > d.at.y - 1.5)) {
            double far = away(d, v);
            if (!d.caught.containsKey(v)) {
                if (far < r) d.caught.put(v, true);
                continue;
            }
            v.fallDistance = 0;
            // (a player's own client keeps him in: the server only if he is well out)
            if (far > r + (v instanceof Player ? 1.0 : -0.3)) inward(d, v, Math.max(0.5, r - 0.6));
        }
    }

    private static void inward(Domain d, LivingEntity v, double r) {
        Vec3 out = v.position().subtract(d.at);
        Vec3 to = d.at.add(out.scale(r / Math.max(1e-3, out.length())));
        to = new Vec3(to.x, Math.max(d.at.y, to.y), to.z);
        if (v instanceof ServerPlayer p) p.connection.teleport(to.x, to.y, to.z, p.getYRot(), p.getXRot());
        else v.teleportTo(to.x, to.y, to.z);
        v.setDeltaMovement(0, 0, 0);
    }

    /** Whole: who is inside; one of them, by chance, is the one Gojo sees in the film. */
    private static void close(Domain d) {
        for (LivingEntity v : d.level.getEntitiesOfClass(LivingEntity.class, new AABB(d.at, d.at).inflate(RADIUS + 1), v -> counts(d, v) && v.getY() > d.at.y - 1.5)) {
            if (!d.caught.containsKey(v) && away(d, v) > RADIUS - 0.5) continue;
            if (away(d, v) > RADIUS - 1.2) inward(d, v, RADIUS - 1.6);
            // (in a film of their own: when that is over)
            if (SrUltimateSystem.busyWithMove(v)) continue;
            if (v.isPassenger()) v.stopRiding();
            land(v);
            d.victims.add(v);
        }
        List<LivingEntity> foes = d.victims.stream().filter(v -> v instanceof Player || v instanceof Enemy).toList();
        List<LivingEntity> from = foes.isEmpty() ? d.victims : foes;
        d.chosen = from.isEmpty() ? null : from.get(d.level.random.nextInt(from.size()));
        for (LivingEntity v : d.victims) {
            AkazaM1.release(v);
            // (a player's own client turns him)
            float yaw = towards(d.at, v.position(), v.getYRot());
            v.setYRot(yaw);
            v.yRotO = yaw;
            v.setXRot(0);
            v.setYBodyRot(yaw);
            v.setYHeadRot(yaw);
            nail(d, v, CombatAction.GOJO_U1_BOWED); // (0.153: in the film as they stand after it)
        }
        NetworkManager.sendVoid(d.level, null, inside(d));
    }

    /** (0.154: everybody in there, somebody who flies in creative too) */
    private static void land(LivingEntity v) {
        if (v instanceof ServerPlayer p && p.getAbilities().flying) {
            p.getAbilities().flying = false;
            p.onUpdateAbilities();
        }
    }

    private static void nail(Domain d, LivingEntity v, CombatAction shown) {
        CombatState s = CombatStates.get(v);
        s.blockHeld = false;
        s.bufferedM1 = false;
        s.setType(CombatStateType.HITSTUN, Math.max(2, END - d.t + 4));
        if (v instanceof Mob m) MobControl.hold(m);
        CombatSystem.playAbilityReaction(v, shown);
    }

    /** They can do nothing till it breaks. (A blow of his has its own reaction; when that is over they stand there again.) */
    private static void hold(Domain d) {
        // whoever was in the middle of a move of their own, or has come into being in there
        if (d.t >= OPEN && d.t % 5 == 0) {
            boolean more = false;
            for (LivingEntity v : d.level.getEntitiesOfClass(LivingEntity.class, new AABB(d.at, d.at).inflate(RADIUS), v -> counts(d, v) && !d.victims.contains(v) && away(d, v) < RADIUS && v.getY() > d.at.y - 1.5)) {
                if (SrUltimateSystem.busyWithMove(v)) continue;
                land(v);
                d.victims.add(v);
                nail(d, v, CombatAction.GOJO_U1_BOWED);
                more = true;
            }
            if (more) NetworkManager.sendVoid(d.level, null, inside(d));
        }
        d.victims.removeIf(v -> !v.isAlive() || v.isRemoved() || v.level() != d.level);
        for (LivingEntity v : d.victims) {
            CombatState s = CombatStates.get(v);
            if (d.t < OPEN) {
                s.invulnerableUntil = d.level.getGameTime() + 3;
                Vec3 m = v.getDeltaMovement();
                v.setDeltaMovement(0, Math.min(0, m.y), 0);
            }
            v.fallDistance = 0;
            if (d.t == OPEN || !s.type().isIncapacitated() && !GojoComboSystem.filmed(v) && !GenosRushSystem.filmed(v) && !GojoPullSystem.filmed(v) && !GojoCounterSystem.filmed(v)) nail(d, v, CombatAction.GOJO_U1_BOWED);
        }
    }

    // ================================================================== from outside
    /** Blows struck at the wall from outside leave cracks in it. */
    private static void watch(Domain d) {
        for (ServerPlayer p : d.level.players()) {
            CombatState s = CombatStates.getOrNull(p);
            if (s == null || !s.is(CombatStateType.ATTACKING) || s.stateTicks != 3 || p.isSpectator()) continue;
            Vec3 eye = p.getEyePosition();
            double far = eye.distanceTo(d.at);
            if (far > RADIUS && far < RADIUS + 5) hit(d, p, eye.add(p.getLookAngle().scale(far - RADIUS + 0.5)));
        }
    }

    /** Something struck it there. */
    private static void hit(Domain d, Entity by, Vec3 p) {
        if (!d.stands() || d.t < BLACK) return;
        long now = d.level.getGameTime();
        if (by != null) {
            if (now - d.cracked.getOrDefault(by, -100L) < 4) return;
            d.cracked.put(by, now);
        }
        Vec3 out = p.subtract(d.at);
        if (out.length() < 1) return;
        out = new Vec3(out.x, Math.max(0.3, out.y), out.z).normalize();
        NetworkManager.sendVoid(d.level, null, new NetworkManager.VoidMsg(d.id, CRACK, d.at.add(out.scale(RADIUS)), 0, d.t, new int[0]));
    }

    /** 0.197: a sphere (its middle p, its radius r) does not go through the wall of a domain round c: it stays on the side of 'from'. */
    public static Vec3 keep(Vec3 c, Vec3 from, Vec3 p, double r) {
        boolean in = from.distanceTo(c) <= RADIUS;
        double far = p.distanceTo(c), most = in ? Math.max(0, RADIUS - 0.5 - r) : RADIUS + 0.5 + r;
        return in ? far <= most ? p : c.add(p.subtract(c).normalize().scale(most)) : far >= most ? p : c.add(p.subtract(c).normalize().scale(most));
    }

    /** ... of any that stands there (GojoVoidFx.kept: the same for a client). */
    static Vec3 kept(Level level, Vec3 from, Vec3 p, double r) {
        for (Domain d : ALL) if (d.stands() && d.t >= BLACK && d.level == level) p = keep(d.at, from, p, r);
        return p;
    }

    /** A sphere of somebody's burst on a block there. */
    public static void struck(Level level, BlockPos block, Vec3 at) {
        if (ALL.isEmpty()) return;
        Domain d = near(level, block);
        if (d != null) hit(d, null, at);
    }

    private static void shatter(Domain d) {
        d.broken = d.t;
        NetworkManager.sendVoid(d.level, null, new NetworkManager.VoidMsg(d.id, BREAK, d.at, d.yaw, d.t, new int[0]));
        long now = d.level.getGameTime();
        for (LivingEntity v : d.victims) {
            if (!v.isAlive() || v.isRemoved()) continue;
            SPARED.put(v, now);
            CombatState s = CombatStates.get(v);
            // (0.154: not at one bound: they come out of it slowly, and only then can they move. In a film of his other moves: that goes on)
            if (s.is(CombatStateType.HITSTUN) && !GojoBlueSystem.holds(v) && !GojoPurpleSystem.rests(v) && !GojoComboSystem.filmed(v) && !GenosRushSystem.filmed(v) && !GojoPullSystem.filmed(v) && !GojoCounterSystem.filmed(v)) {
                s.setType(CombatStateType.HITSTUN, WAKE);
                CombatSystem.playAbilityReaction(v, CombatAction.GOJO_U1_WAKE);
            }
            s.selfDirty = true;
        }
        SPARED.put(d.owner, now);
        if (d.site != null) d.site.open();
    }

    /** Struck before the wall begins to grow: it comes to nothing, and it was the only one of this ultimate all the same (USED stays). */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onStruck(net.minecraftforge.event.entity.living.LivingAttackEvent event) {
        LivingEntity a = event.getEntity();
        if (ALL.isEmpty() || a.level().isClientSide || event.getSource().getEntity() == null || event.getSource().getEntity() == a) return;
        Domain d = of(a);
        if (d == null || d.t >= GROW) return;
        shatter(d);
        CombatStates.get(a).selfDirty = true;
    }

    // ================================================================== what it does not let through
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onPush(LivingKnockBackEvent event) {
        if (safe(event.getEntity())) event.setCanceled(true);
        // (nor does an ordinary blow move those held; his moves have their own way of flinging)
        for (Domain d : ALL) if (d.stands() && d.victims.contains(event.getEntity())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onFall(LivingFallEvent event) {
        LivingEntity v = event.getEntity();
        if (v.level().isClientSide) return;
        Long since = SPARED.get(v);
        if (since != null && v.level().getGameTime() - since < BACK + 100) event.setCanceled(true);
        for (Domain d : ALL) if (d.stands() && (d.owner == v || d.caught.containsKey(v))) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onLeftClick(PlayerInteractEvent.LeftClickBlock event) {
        if (ALL.isEmpty() || event.getLevel().isClientSide) return;
        Domain d = near(event.getLevel(), event.getPos());
        if (d == null) return;
        event.setCanceled(true);
        if (away(d, event.getEntity()) > RADIUS) hit(d, event.getEntity(), Vec3.atCenterOf(event.getPos()));
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onBreak(BlockEvent.BreakEvent event) {
        if (!ALL.isEmpty() && event.getLevel() instanceof Level l && near(l, event.getPos()) != null) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (!ALL.isEmpty() && event.getLevel() instanceof Level l && near(l, event.getPos()) != null) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onProjectile(ProjectileImpactEvent event) {
        if (ALL.isEmpty() || event.getEntity().level().isClientSide || !(event.getRayTraceResult() instanceof net.minecraft.world.phys.BlockHitResult h)) return;
        Domain d = near(event.getEntity().level(), h.getBlockPos());
        if (d != null && away(d, event.getEntity()) > RADIUS - 1) hit(d, event.getEntity(), h.getLocation());
    }

    @SubscribeEvent
    public static void onExplosion(net.minecraftforge.event.level.ExplosionEvent.Detonate event) {
        if (ALL.isEmpty() || event.getLevel().isClientSide) return;
        for (Domain d : ALL) if (d.level == event.getLevel() && d.site != null) {
            event.getAffectedBlocks().removeIf(d.site::holds);
            double far = event.getExplosion().getPosition().distanceTo(d.at);
            if (far > RADIUS - 1 && far < RADIUS + 6) hit(d, null, event.getExplosion().getPosition());
        }
    }

    /** Pearls, fruit, endermen: nobody gets in or out that way. (A command may.) */
    @SubscribeEvent
    public static void onTeleport(EntityTeleportEvent event) {
        if (ALL.isEmpty() || event instanceof EntityTeleportEvent.TeleportCommand || event instanceof EntityTeleportEvent.SpreadPlayersCommand || event.getEntity().level().isClientSide) return;
        for (Domain d : ALL) if (d.stands() && d.level == event.getEntity().level() && d.t >= GROW) {
            boolean in = d.caught.containsKey(event.getEntity()) || d.owner == event.getEntity(), to = event.getTarget().distanceTo(d.at) < radius(d.t) + 1;
            if (in != to) event.setCanceled(true);
        }
    }

    // ================================================================== who comes and goes
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDeath(LivingDeathEvent event) {
        if (ALL.isEmpty()) return;
        Domain d = of(event.getEntity());
        if (d != null && !event.getEntity().level().isClientSide) shatter(d);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        Domain d = of(event.getEntity());
        if (d != null) shatter(d);
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        show(event.getEntity());
    }

    @SubscribeEvent
    public static void onDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        show(event.getEntity());
    }

    private static void show(Player who) {
        if (who instanceof ServerPlayer p) for (Domain d : ALL) if (d.stands() && d.level == p.level()) tell(d, p);
    }

    /** Before the world is saved for the last time everything is where it was. */
    @SubscribeEvent
    public static void onStopping(ServerStoppingEvent event) {
        for (Domain d : ALL) if (d.site != null) d.site.now();
        ALL.clear();
        USED.clear();
        SPARED.clear();
    }

    /** The game went down in the middle of it: put back what the world's own file remembers. */
    @SubscribeEvent
    public static void onStarted(ServerStartedEvent event) {
        for (ServerLevel level : event.getServer().getAllLevels()) VoidBlocks.recover(level);
    }

    /** For the tests: all of them break now. */
    public static void breakAll() {
        for (Domain d : ALL) if (d.stands()) shatter(d);
    }

    /** For the tests. */
    public static String debug() {
        StringBuilder s = new StringBuilder();
        for (Domain d : ALL) s.append("t=").append(d.t).append(d.stands() ? "" : " broken").append(" caught=").append(d.caught.size()).append(" victims=").append(d.victims.size()).append(d.site == null ? "" : " " + d.site);
        return s.toString();
    }
}
