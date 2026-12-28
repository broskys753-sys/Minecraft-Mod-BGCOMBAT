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
import net.minecraft.world.entity.RelativeMovement;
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
 * 0.230: Genos' fourth ability (G; the user's video and words: up some 13 blocks, then down with the kick). Low; OFF his thrusters shoot him up, RISE blocks (less under a roof), TOP. 0.231 (the
 * user's words): on the way up he turns once round himself and drifts a little back (BACK); then he comes down where the player looks: he hangs there with the view free till AIM, when the server
 * reads it (landing); DIVE: slantwise, the right leg first; SLAM: everybody within WIDE of it is hurt and thrown away. Nothing reaches him from OFF till a little after SLAM; struck out of it
 * before OFF: short cooldown.
 * The clients move him by the same Frame (client/fx/GenosDropFx); the server puts him right if he is not there.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID)
public final class GenosDropSystem {
    /** Phase on the SrBarrageMsg: over (it begins, and dives, with a DropMsg). */
    public static final int END = 66;
    public static final int OFF = 8, TOP = 20, AIM = 33, DIVE = 36, SLAM = 43, LEN = 68;
    public static final double RISE = 13;
    /** How far back he drifts on his way up. */
    private static final double BACK = 3;
    /** How far (along the ground) from under him he can come down; how far around it reaches. */
    private static final double FAR = 16, WIDE = 3.6;

    /** Where he is: from here up by 'top' and back to over px, pz; then down to 'to'. dive = the second message: 'to' is known now, yaw is the way there. */
    public record Frame(double x, double y, double z, float yaw, float top, double px, double pz, double toX, double toY, double toZ, boolean dive) {
        public Vec3 from() {
            return new Vec3(x, y, z);
        }

        public Vec3 to() {
            return new Vec3(toX, toY, toZ);
        }

        public Vec3 peak() {
            return new Vec3(px, y + top, pz);
        }

        public Vec3 his(float t) {
            if (t <= OFF) return from();
            if (t <= DIVE) {
                float u = Math.min(1, (t - OFF) / (TOP - OFF));
                double b = u * u * (3 - 2 * u);
                return new Vec3(x + (px - x) * b, y + top * (1 - Math.pow(1 - u, 2.4)), z + (pz - z) * b);
            }
            float u = Math.min(1, (t - DIVE) / (SLAM - DIVE));
            return peak().lerp(to(), Math.pow(u, 1.5));
        }

        /** The way he comes down along the ground. */
        public Vec3 way() {
            Vec3 d = to().subtract(peak()).multiply(1, 0, 1);
            return d.lengthSqr() < 0.04 ? Vec3.directionFromRotation(0, yaw) : d.normalize();
        }

        /** The same, coming down there; 'or' = the way he faces if that is right under him. */
        public Frame down(Vec3 to, float or) {
            return new Frame(x, y, z, GenosDropSystem.yaw(to.subtract(peak()), or), top, px, pz, to.x, to.y, to.z, true);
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
        c.frame = rise(a);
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

    /** The way up: back as far as nothing is in his way. */
    private static Frame rise(LivingEntity a) {
        Vec3 o = a.position(), way = Vec3.directionFromRotation(0, a.getYRot());
        float yaw = Mth.wrapDegrees(a.getYRot()), top = (float) room(a);
        for (double b = BACK; ; b = Math.max(0, b - 0.5)) {
            Frame f = new Frame(o.x, o.y, o.z, yaw, top, o.x - way.x * b, o.z - way.z * b, o.x, o.y, o.z, false);
            boolean free = true;
            for (float t = OFF; t <= TOP && free; t += 0.5f) {
                Vec3 p = f.his(t);
                free = SrRushSystem.free(a, p.x, p.y, p.z);
            }
            if (free || b == 0) return f;
        }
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
            // (a mob looks at whoever it had in front of it)
            Vec3 look = a instanceof ServerPlayer || c.target == null ? a.getLookAngle() : c.target.position().subtract(eye(a, c.frame)).normalize();
            c.frame = c.frame.down(landing(a, c.frame, look), a.getYRot());
            NetworkManager.sendDrop(a, cooldownLeft(a), c.frame);
        }
        // (a player moves himself; from here only if he is not where he should be)
        Vec3 his = c.frame.his(t);
        if (!(a instanceof ServerPlayer)) {
            a.setYRot(c.frame.yaw);
            a.setYBodyRot(c.frame.yaw);
            a.setYHeadRot(c.frame.yaw);
        }
        if (t <= SLAM && (!(a instanceof ServerPlayer) || a.position().distanceToSqr(his) > (t == SLAM ? 1 : 25))) {
            // (his view stays his own)
            if (a instanceof ServerPlayer p) p.connection.teleport(his.x, his.y, his.z, p.getYRot(), p.getXRot(), java.util.EnumSet.of(RelativeMovement.X_ROT, RelativeMovement.Y_ROT));
            else SrRushSystem.put(a, his);
        }
        if (t != SLAM) return;
        grounded(a, c);
        slam(a, c.frame);
    }

    // ================================================================== where he comes down
    private static Vec3 eye(LivingEntity a, Frame f) {
        return f.peak().add(0, a.getEyeHeight(), 0);
    }

    /** Looking this way from up there: the first thing in his sight, a block or somebody, no farther than FAR; he himself a little this side of it, the foot is ahead of him. (The client asks too.) */
    public static Vec3 landing(LivingEntity a, Frame f, Vec3 look) {
        Vec3 eye = eye(a, f), peak = f.peak(), end = eye.add(look.scale(60));
        BlockHitResult hit = a.level().clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, a));
        Vec3 at = hit.getLocation();
        double best = hit.getType() == HitResult.Type.MISS ? 60 : at.distanceTo(eye);
        for (LivingEntity q : a.level().getEntitiesOfClass(LivingEntity.class, new AABB(eye, at).inflate(1), q -> q != a && q.isAlive() && !q.isSpectator())) {
            Vec3 on = q.getBoundingBox().inflate(0.4).clip(eye, at).orElse(null);
            if (on == null || on.distanceTo(eye) >= best) continue;
            best = on.distanceTo(eye);
            at = q.position();
        }
        Vec3 d = at.subtract(peak).multiply(1, 0, 1);
        double far = d.length(), go = Mth.clamp(far - 0.7, 0, FAR);
        Vec3 want = far < 0.05 ? peak : peak.add(d.scale(go / far));
        if (go < FAR && at.y < peak.y) {
            // (right there, under something too)
            Vec3 to = down(a, peak, new Vec3(want.x, at.y + 0.6, want.z));
            if (to != null) return to;
        }
        for (double k = 1; k > 0.05; k -= 0.125) {
            Vec3 to = down(a, peak, peak.lerp(want, k));
            if (to != null) return to;
        }
        Vec3 to = down(a, peak, peak);
        return to == null ? f.from() : to;
    }

    /** The ground under that point, if nothing is in his way to it from up there. */
    private static Vec3 down(LivingEntity a, Vec3 peak, Vec3 over) {
        double y = over.y;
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
