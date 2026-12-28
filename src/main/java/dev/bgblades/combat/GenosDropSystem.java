package dev.bgblades.combat;

import dev.bgblades.BGBlades;
import dev.bgblades.combat.state.CombatState;
import dev.bgblades.combat.state.CombatStateType;
import dev.bgblades.combat.state.CombatStates;
import dev.bgblades.config.CombatConfig;
import dev.bgblades.network.NetworkManager;
import dev.bgblades.registry.ModDamageTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * 0.230: Genos' fourth ability (G; the user's video and words: up some 13 blocks, then down with the kick). Low; OFF his thrusters shoot him straight up, RISE blocks (less under a roof),
 * TOP; he hangs there till DIVE and comes down slantwise, the right leg first, on whoever he had in front of him at the start (it is not held: where it is at AIM; nobody there: whoever is in front
 * of him now, else where he looks); SLAM: everybody within WIDE of it is hurt and thrown away. Nothing reaches him from OFF till a little after SLAM; struck out of it before OFF: short cooldown.
 * The clients move him by the same Frame (client/fx/GenosDropFx); the server puts him right if he is not there.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID)
public final class GenosDropSystem {
    /** Phase on the SrBarrageMsg: over (it begins, and dives, with a DropMsg). */
    public static final int END = 66;
    public static final int OFF = 8, TOP = 20, AIM = 27, DIVE = 30, SLAM = 37, LEN = 62;
    public static final double RISE = 13;
    /** How far (along the ground) he can come down from where he went up: on somebody, with nobody there. */
    private static final double FAR = 16, LOOK = 14, WIDE = 3.6;

    /** Where he is: from here straight up by 'top', then down to 'to'. target = -1: nobody; dive = the second message: 'to' is known now. */
    public record Frame(double x, double y, double z, float yaw, float top, double toX, double toY, double toZ, int target, boolean dive) {
        public Vec3 from() {
            return new Vec3(x, y, z);
        }

        public Vec3 to() {
            return new Vec3(toX, toY, toZ);
        }

        public Vec3 peak() {
            return new Vec3(x, y + top, z);
        }

        public Vec3 his(float t) {
            if (t <= OFF) return from();
            if (t <= DIVE) {
                float u = Math.min(1, (t - OFF) / (TOP - OFF));
                return new Vec3(x, y + top * (1 - Math.pow(1 - u, 2.4)), z);
            }
            float u = Math.min(1, (t - DIVE) / (SLAM - DIVE));
            return peak().lerp(to(), Math.pow(u, 1.5));
        }

        /** The way he comes down along the ground. */
        public Vec3 way() {
            Vec3 d = to().subtract(from()).multiply(1, 0, 1);
            return d.lengthSqr() < 0.04 ? Vec3.directionFromRotation(0, yaw) : d.normalize();
        }
    }

    private static final class Drop {
        int ticks;
        Frame frame;
        LivingEntity target;
        boolean flew;
    }

    private static final Map<LivingEntity, Drop> ACTIVE = new WeakHashMap<>();
    private static final Map<LivingEntity, Long> READY_AT = MoveRules.cooldowns();

    private GenosDropSystem() {}

    public static boolean isBusy(LivingEntity e) {
        return ACTIVE.containsKey(e);
    }

    static boolean filmed(LivingEntity e) {
        Drop c = ACTIVE.get(e);
        return c != null && c.ticks >= OFF && c.ticks < SLAM + 6;
    }

    private static int cooldownLeft(LivingEntity e) {
        Long at = READY_AT.get(e);
        return at == null ? 0 : (int) Math.max(0, at - e.level().getGameTime());
    }

    public static void request(ServerPlayer player, int seq) {
        CombatState s = CombatStates.get(player);
        if (!s.combatMode || !CombatSystem.canUseCombat(player, s) || GenosRushSystem.isBusy(player) || cooldownLeft(player) > 0 || SrUltimateSystem.isBusy(player)
                || !player.onGround() || player.isPassenger() || CharacterSystem.of(player) != CharacterType.GENOS || !PlayerStateManager.canStartAbility(s.type(), s.stateTicks, s.attack) || room(player) < 3) {
            NetworkManager.sendReject(player, seq);
            s.selfDirty = true;
            return;
        }
        s.blockHeld = false;
        s.bufferedM1 = false;
        if (s.is(CombatStateType.ATTACKING)) s.setType(CombatStateType.IDLE, -1);
        act(player);
    }

    /** (For the test run too: a mob does it.) */
    public static void act(LivingEntity a) {
        Drop c = new Drop();
        Vec3 o = a.position();
        c.target = GenosRushSystem.find(a, Vec3.directionFromRotation(0, a.getYRot()), 12);
        c.frame = new Frame(o.x, o.y, o.z, c.target == null ? Mth.wrapDegrees(a.getYRot()) : yaw(c.target.position().subtract(o), a.getYRot()), (float) room(a), o.x, o.y, o.z, c.target == null ? -1 : c.target.getId(), false);
        ACTIVE.put(a, c);
        if (a instanceof ServerPlayer) NetworkManager.sendAction(a, CombatAction.GENOS_S4, -1);
        else CombatSystem.playAbilityReaction(a, CombatAction.GENOS_S4);
        NetworkManager.sendDrop(a, 0, c.frame);
    }

    private static float yaw(Vec3 way, float or) {
        return way.horizontalDistanceSqr() < 0.04 ? Mth.wrapDegrees(or) : (float) (Mth.atan2(way.z, way.x) * Mth.RAD_TO_DEG) - 90f;
    }

    /** How high he can go here. */
    private static double room(LivingEntity a) {
        double up = 0;
        while (up < RISE && SrRushSystem.free(a, a.getX(), a.getY() + up + 0.25, a.getZ())) up += 0.25;
        return up;
    }

    @SubscribeEvent
    public static void onTick(LivingEvent.LivingTickEvent event) {
        LivingEntity a = event.getEntity();
        if (ACTIVE.isEmpty() || a.level().isClientSide) return;
        Drop c = ACTIVE.get(a);
        if (c == null) return;
        int t = ++c.ticks;
        CombatState s = CombatStates.get(a);
        if (!a.isAlive() || a.isRemoved() || LimbSystem.isDowned(a) || t >= LEN || t < OFF && (s.type().isIncapacitated() || a.isPassenger()) || a instanceof ServerPlayer p && CharacterSystem.of(p) != CharacterType.GENOS) {
            end(a, c, t < OFF);
            return;
        }
        a.fallDistance = 0;
        if (t > SLAM + 6) { // (from here on he can be struck; he is still getting up)
            if (s.type().isIncapacitated()) end(a, c, false);
            else a.setDeltaMovement(0, Math.min(0, a.getDeltaMovement().y), 0);
            return;
        }
        a.setDeltaMovement(Vec3.ZERO);
        if (t < OFF) return;
        if (t == OFF) {
            READY_AT.put(a, a.level().getGameTime() + MoveRules.ticks(CombatConfig.get().genosS4CooldownTicks));
            c.flew = GojoCounterSystem.aloft(a, true);
        }
        s.invulnerableUntil = a.level().getGameTime() + 3;
        if (s.type().isIncapacitated()) s.setType(CombatStateType.IDLE, -1);
        a.clearFire();
        if (t == AIM) {
            aim(a, c);
            NetworkManager.sendDrop(a, cooldownLeft(a), c.frame);
        }
        // (a player moves himself; from here only if he is not where he should be)
        Vec3 his = c.frame.his(t);
        if (!(a instanceof ServerPlayer)) {
            a.setYRot(c.frame.yaw);
            a.setYBodyRot(c.frame.yaw);
            a.setYHeadRot(c.frame.yaw);
        }
        if (t <= SLAM && (!(a instanceof ServerPlayer) || a.position().distanceToSqr(his) > (t == SLAM ? 1 : 25))) SrRushSystem.put(a, his);
        if (t != SLAM) return;
        grounded(a, c);
        slam(a, c.frame);
    }

    // ================================================================== where he comes down
    private static void aim(LivingEntity a, Drop c) {
        Frame f = c.frame;
        Vec3 from = f.from(), look = Vec3.directionFromRotation(0, a.getYRot());
        LivingEntity v = c.target;
        if (v == null || !reach(a, v, from, FAR)) {
            // whoever is in front of him now
            v = null;
            double best = 1e9;
            for (LivingEntity q : a.level().getEntitiesOfClass(LivingEntity.class, new AABB(from, from).inflate(LOOK, RISE + 4, LOOK), q -> SrAirSystem.prey(q, a) && reach(a, q, from, LOOK))) {
                Vec3 d = q.position().subtract(from).multiply(1, 0, 1);
                double far = d.length();
                if (far > 1.5 && d.normalize().dot(look) < 0.5) continue;
                if (far < best) {
                    best = far;
                    v = q;
                }
            }
        }
        Vec3 want;
        if (v != null) {
            // the foot is ahead of him: he himself a little this side of it
            Vec3 d = v.position().subtract(from).multiply(1, 0, 1);
            double far = d.length();
            want = far < 0.2 ? from : from.add(d.scale(Math.max(0, far - 0.8) / far));
        } else {
            Vec3 eye = a.getEyePosition(), way = a.getLookAngle();
            BlockHitResult hit = a.level().clip(new ClipContext(eye, eye.add(way.scale(40)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, a));
            double far = hit.getLocation().subtract(from).horizontalDistance();
            want = from.add(look.scale(hit.getType() == HitResult.Type.MISS || far > LOOK ? 7 : Math.max(1, far)));
        }
        Vec3 to = null;
        for (double k = 1; k > 0.05 && to == null; k -= 0.125) to = down(a, f.peak(), from.lerp(want, k));
        if (to == null) to = down(a, f.peak(), from);
        if (to == null) to = from;
        c.target = v;
        c.frame = new Frame(f.x, f.y, f.z, yaw(to.subtract(from), v == null ? a.getYRot() : f.yaw), f.top, to.x, to.y, to.z, v == null ? -1 : v.getId(), true);
    }

    private static boolean reach(LivingEntity a, LivingEntity v, Vec3 from, double far) {
        return v.isAlive() && !v.isRemoved() && v.level() == a.level() && v.position().subtract(from).horizontalDistance() < far && !SrUltimateSystem.safe(v) && !GenosRushSystem.filmed(v);
    }

    /** The ground there, if nothing is in his way to it from up there. */
    private static Vec3 down(LivingEntity a, Vec3 peak, Vec3 over) {
        double y = peak.y;
        if (!SrRushSystem.free(a, over.x, y, over.z)) return null;
        for (double by : new double[]{0.25, 0.01}) while (y > peak.y - RISE - 16 && SrRushSystem.free(a, over.x, y - by, over.z)) y -= by;
        Vec3 to = new Vec3(over.x, y, over.z);
        for (int i = 1; i < 16; i++) {
            Vec3 p = peak.lerp(to, i / 16.0);
            if (!SrRushSystem.free(a, p.x, p.y, p.z)) return null;
        }
        return to;
    }

    // ================================================================== the ground
    private static void slam(LivingEntity a, Frame f) {
        Vec3 at = f.to().add(f.way().scale(0.7)), from = f.to().add(0, 1.0, 0);
        for (LivingEntity v : a.level().getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(WIDE + 1, 3, WIDE + 1), v -> SrAirSystem.prey(v, a) && !SrUltimateSystem.safe(v) && !GenosRushSystem.filmed(v))) {
            Vec3 heart = v.position().add(0, v.getBbHeight() * 0.55, 0);
            double d = Math.max(0, v.position().subtract(at).horizontalDistance() - v.getBbWidth() / 2);
            if (d > WIDE || a.level().clip(new ClipContext(from, heart, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, a)).getType() != HitResult.Type.MISS) continue;
            strike(a, v, f, v.position().subtract(f.to()), d < 1.2 ? 1f : 0.6f);
        }
    }

    private static void strike(LivingEntity a, LivingEntity v, Frame f, Vec3 way, float k) {
        CombatState vs = CombatStates.get(v);
        long now = v.level().getGameTime();
        if (now < vs.invulnerableUntil) return;
        if (BlockSystem.blocks(v, vs, f.to())) {
            CharacterSystem.fought(a, v);
            NetworkManager.sendHit(a, v, BlockSystem.absorb(v, vs, 3, now), v.position().add(0, v.getBbHeight() * 0.55, 0));
            return;
        }
        v.invulnerableTime = 0;
        if (!v.hurt(ModDamageTypes.punch(a), v.getMaxHealth() * CombatConfig.get().genosS4DamagePercent / 100f * k) || !v.isAlive()) return;
        Vec3 flat = way.multiply(1, 0, 1);
        flat = flat.lengthSqr() < 0.01 ? f.way() : flat.normalize();
        double kb = 1.0 - Mth.clamp(v.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE), 0.0, 1.0);
        if (!(v instanceof ServerPlayer)) { // (it faces what threw it)
            float yaw = yaw(flat.scale(-1), 0);
            v.setYRot(yaw);
            v.setYBodyRot(yaw);
            v.setYHeadRot(yaw);
        }
        GenosRushSystem.flight(a, v, 0, flat.scale(0.85 * kb).add(0, 0.35 + 0.35 * kb, 0));
        CombatSystem.playAbilityReaction(v, CombatAction.BLAST_FLYING);
    }

    // ================================================================== over
    private static void grounded(LivingEntity a, Drop c) {
        if (c.flew) GojoCounterSystem.aloft(a, false);
        c.flew = false;
    }

    /** early = stopped before he was off the ground: only the short cooldown. */
    private static void end(LivingEntity a, Drop c, boolean early) {
        ACTIVE.remove(a);
        grounded(a, c);
        GenosBlazeSystem.soft(a);
        if (early) READY_AT.put(a, a.level().getGameTime() + MoveRules.ticks(CombatConfig.get().genosS4MissCooldownTicks));
        MoveRules.over(READY_AT, a);
        NetworkManager.sendSrBarrage(a, END, cooldownLeft(a), -1);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        Drop c = ACTIVE.remove(event.getEntity());
        if (c != null) grounded(event.getEntity(), c);
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        ACTIVE.clear();
        READY_AT.clear();
    }
}
