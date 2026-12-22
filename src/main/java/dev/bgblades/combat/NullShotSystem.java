package dev.bgblades.combat;

import dev.bgblades.BGBlades;
import dev.bgblades.combat.state.CombatState;
import dev.bgblades.combat.state.CombatStateType;
import dev.bgblades.combat.state.CombatStates;
import dev.bgblades.config.CombatConfig;
import dev.bgblades.network.NetworkManager;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingChangeTargetEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.MobEffectEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * 0.98: Null's third ability (C). 0.100: first the dash (DASH): down on both knees, the hands ahead (WIND ticks), then up to DASH_FAR blocks
 * straight ahead, till he touches somebody (touched, read by the client too): only then what follows begins, with its film; nobody
 * there: only the first punch, nothing of the camera changes. A left at the head (P1), a right and a left (P2, P3), he and the target going forward with
 * each; a longer left (P4) that sends it about two blocks off; the right hand on the left shoulder (CROSS), the arm slowly opened
 * out ahead (OPEN to AIM) (up first, then ahead) while a small white sphere with a red rim fills off the hand; the shot (SHOOT), the red blast in its face (BOOM), nine
 * blocks through the air and into the ground (LAND). From RETURN to LEN the camera goes back to where it was. Where the two
 * stand is in plan and Way, read by the client too (client/fx/NullShotFx). The empty one has a short
 * cooldown. Damage: nullS3DamagePercent of the target's life bar; what would kill it waits for the fall.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID)
public final class NullShotSystem {
    /** Phases on the SrBarrageMsg. */
    public static final int START = 41, END = 42, MISS = 43, DASH = 44;
    public static final int P1 = 5, P2 = 10, P3 = 14, P4 = 21, CROSS = 28, OPEN = 31, AIM = 48, SHOOT = 50, BOOM = 52, LAND = 70, RETURN = 74, LEN = 98, GETUP = 84, VLEN = 100, MISS_LEN = 20;
    /** How many blows it all is. */
    static final int ALL_BLOWS = 5;
    /** The dash: it leaves at WIND; how fast (blocks a tick), how far; the longest it may take (the player's own client moves him). */
    public static final int WIND = 7, DASH_MAX = 30;
    public static final double DASH_SPEED = 1.0, DASH_FAR = 6.0;
    private static final double NEAR = 1.30, PUSH = 2.0, THROW = 9.0, HIGH = 3.1;

    private static double ease(double t, double from, double to) {
        double u = Mth.clamp((t - from) / (to - from), 0, 1);
        return u * u * (3 - 2 * u);
    }

    /** How far into the dash he is meant to be at tick t. */
    public static double dashed(float t) {
        return Mth.clamp((t - WIND) * DASH_SPEED, 0, DASH_FAR);
    }

    /** The nearest one ahead of him within 'gap' blocks of its body: what the dash runs into. */
    public static LivingEntity touched(LivingEntity a, Vec3 fwd, double gap) {
        LivingEntity best = null;
        double bestD = 1e9;
        for (LivingEntity v : a.level().getEntitiesOfClass(LivingEntity.class, a.getBoundingBox().inflate(gap + 2), v -> v != a && v.isAlive() && !v.isSpectator() && v.isPickable())) {
            Vec3 d = v.position().subtract(a.position());
            double half = v.getBbWidth() * 0.5, on = d.x * fwd.x + d.z * fwd.z, side = Math.abs(d.x * fwd.z - d.z * fwd.x);
            if (on < -0.2 || on > gap + half || side > half + 1.0 || d.y > 1.6 || d.y + v.getBbHeight() < 0.2 || on >= bestD) continue;
            bestD = on;
            best = v;
        }
        return best;
    }

    /** At tick t (d0 = how far it was when the move began): {how far he has come, how far in front of him the target is, how
     *  high off the ground}. */
    public static double[] plan(double d0, float t) {
        double he = Math.max(0, d0 - NEAR) * ease(t, 0.8, P1) + 0.45 * ease(t, P1 - 0.5, P1 + 2.5) + 0.50 * ease(t, P2 - 1.5, P2 + 1.5) + 0.50 * ease(t, P3 - 1.5, P3 + 1.5) + 0.60 * ease(t, P4 - 2.5, P4 + 1);
        double near = Math.min(d0, NEAR), d = t < P1 ? Mth.lerp(ease(t, 0.8, P1), d0, near) : Mth.lerp(ease(t, P1, P1 + 2), near, NEAR);
        // (pushed off fast, slowing down)
        double off = Mth.clamp((t - P4) / 7.0, 0, 1), fly = Mth.clamp((t - BOOM) / (LAND - BOOM), 0, 1);
        d += PUSH * (1 - Math.pow(1 - off, 2.2)) + THROW * (1 - Math.pow(1 - fly, 1.35));
        return new double[]{he, d, 4 * HIGH * fly * (1 - fly)};
    }

    /** The ground it is sent over: up steps, down slopes, stopped for good by a wall, under a ceiling. The server and each client keep their own. */
    public static final class Way {
        private final Vec3 origin, fwd;
        private double baseY, wall = 1e9;

        public Way(Vec3 origin, Vec3 fwd, double baseY) {
            this.origin = origin;
            this.fwd = fwd;
            this.baseY = baseY;
        }

        /** Where it is now, meant to be 'to' along the way and 'high' above the ground. */
        public Vec3 next(LivingEntity v, double to, double high) {
            double was = v.position().subtract(origin).dot(fwd);
            for (double x = was + 0.2; x < Math.min(to, wall) + 0.2; x += 0.2) {
                double q = Math.min(x, to);
                if (Double.isNaN(fits(v, q, high))) wall = q - 0.2;
            }
            to = Math.min(to, Math.max(wall, was));
            double y = fits(v, to, high);
            if (Double.isNaN(y)) return v.position();
            if (y > baseY + high) baseY = y - high;
            else for (int i = 0; i < 8 && free(v, to, baseY - 0.125); i++) baseY -= 0.125;
            return at(to, Math.min(y, baseY + high));
        }

        private Vec3 at(double x, double y) {
            return new Vec3(origin.x + fwd.x * x, y, origin.z + fwd.z * x);
        }

        private boolean free(LivingEntity v, double x, double y) {
            Vec3 p = at(x, y);
            return SrRushSystem.free(v, p.x, p.y, p.z);
        }

        /** The height it can be at there: as meant, lower (a ceiling), up to a block higher (a step); NaN = nowhere. */
        private double fits(LivingEntity v, double x, double high) {
            if (free(v, x, baseY + high)) return baseY + high;
            for (double h = high - 0.25; h > 0; h -= 0.25) if (free(v, x, baseY + h)) return baseY + h;
            for (double up = 0.125; up <= 1.01; up += 0.125) if (free(v, x, baseY + high + up)) return baseY + high + up;
            return Double.NaN;
        }
    }

    /** How hard the blow of a tick is (0 = none). */
    private static float weight(int t) {
        return t == P1 || t == P2 || t == P3 ? 1f : t == P4 ? 1.6f : t == BOOM ? 4.4f : 0f;
    }

    private static final class Beat {
        LivingEntity target;
        Vec3 fwd, origin;
        Way way;
        double d0;
        float share, owed;
        boolean miss, killed, dash;
        /** The dash: how far he was a tick ago, for how many ticks he has not moved. */
        double was;
        int still, ticks;
    }

    private static final Map<LivingEntity, Beat> ACTIVE = new WeakHashMap<>();
    private static final Map<LivingEntity, Long> READY_AT = new WeakHashMap<>();

    private NullShotSystem() {}

    public static boolean isBusy(LivingEntity e) {
        return ACTIVE.containsKey(e);
    }

    /** In the film (not an empty swing): he, or the one he has. */
    static boolean filmed(LivingEntity e) {
        for (Map.Entry<LivingEntity, Beat> q : ACTIVE.entrySet())
            if (!q.getValue().miss && !q.getValue().dash && (q.getKey() == e || q.getValue().target == e)) return true;
        return false;
    }

    public static int cooldownLeft(LivingEntity e) {
        Long at = READY_AT.get(e);
        return at == null ? 0 : (int) Math.max(0, at - e.level().getGameTime());
    }

    public static void request(ServerPlayer player, int seq) {
        CombatState s = CombatStates.get(player);
        CombatConfig cfg = CombatConfig.get();
        if (!s.combatMode || !CombatSystem.canUseCombat(player, s) || ACTIVE.containsKey(player) || cooldownLeft(player) > 0 || SrUltimateSystem.isBusy(player)
                || !player.onGround() || player.isPassenger() || CharacterSystem.of(player) != CharacterType.NULL
                || !PlayerStateManager.canStartAbility(s.type(), PlayerStateManager.asked(s.type(), s.stateTicks, s.attack), s.attack)) {
            NetworkManager.sendReject(player, seq);
            s.selfDirty = true;
            return;
        }
        s.blockHeld = false;
        s.bufferedM1 = false;
        if (s.is(CombatStateType.ATTACKING)) s.setType(CombatStateType.IDLE, -1);
        Beat c = new Beat();
        c.fwd = Vec3.directionFromRotation(0, player.getYRot()).multiply(1, 0, 1).normalize();
        c.origin = player.position();
        READY_AT.put(player, player.level().getGameTime() + cfg.nullS3MissCooldownTicks); // (stopped half way: the short one)
        dash(player, c);
    }

    private static void dash(LivingEntity a, Beat c) {
        c.dash = true;
        ACTIVE.put(a, c);
        NetworkManager.sendAction(a, CombatAction.NULL_S3_DASH, -1);
        NetworkManager.sendSrBarrage(a, DASH, cooldownLeft(a), -1);
    }

    /** A tick of the dash: somebody touched, or it is over (all the way, against a wall, too long). */
    private static void dashing(LivingEntity a, Beat c, int t) {
        if (CombatStates.get(a).type().isIncapacitated()) {
            end(a); // (struck out of it: nothing protects him yet)
            return;
        }
        a.fallDistance = 0;
        if (t < WIND) return;
        LivingEntity v = touched(a, c.fwd, 1.25);
        if (v != null && NullCounterSystem.caught(v, a)) {
            end(a); // (another Null was waiting for just that)
            return;
        }
        if (v != null && a.hasLineOfSight(v) && !SrUltimateSystem.isBusy(v) && !NullCounterSystem.filmed(v) && !filmed(v) && !NullComboSystem.filmed(v) && !NullPullSystem.filmed(v)) {
            c.dash = false;
            c.ticks = 0;
            c.target = v;
            c.origin = a.position();
            if (a instanceof ServerPlayer) READY_AT.put(a, a.level().getGameTime() + CombatConfig.get().nullS3CooldownTicks);
            begin(a, v, c);
            return;
        }
        if (!(a instanceof ServerPlayer)) SrRushSystem.put(a, c.origin.add(c.fwd.scale(dashed(t))));
        double far = a.position().subtract(c.origin).dot(c.fwd);
        c.still = far - c.was < 0.05 ? c.still + 1 : 0;
        c.was = far;
        // (his steps come from his client, a little late: longer patience before the first of them)
        if (far < DASH_FAR - 0.1 && t < DASH_MAX && c.still < (far > 0.3 ? 2 : 6)) return;
        c.dash = false;
        c.miss = true;
        c.ticks = 0;
        if (a instanceof ServerPlayer) READY_AT.put(a, a.level().getGameTime() + CombatConfig.get().nullS3MissCooldownTicks);
        NetworkManager.sendAction(a, CombatAction.NULL_S3_MISS, -1);
        NetworkManager.sendSrBarrage(a, MISS, cooldownLeft(a), -1);
    }

    /** For the test run: 'a' (a mob) does it towards 't'. */
    public static void act(LivingEntity a, LivingEntity t) {
        Beat c = new Beat();
        c.fwd = Vec3.directionFromRotation(0, a.getYRot());
        c.origin = a.position();
        dash(a, c);
    }

    private static void begin(LivingEntity player, LivingEntity t, Beat c) {
        ACTIVE.put(player, c);
        Vec3 d = t.position().subtract(player.position()).multiply(1, 0, 1);
        if (d.lengthSqr() > 1e-3) c.fwd = d.normalize();
        float yaw = (float) (Math.atan2(-c.fwd.x, c.fwd.z) * 180 / Math.PI);
        player.setYRot(yaw);
        player.setYBodyRot(yaw);
        player.setYHeadRot(yaw);
        c.d0 = d.length();
        c.way = new Way(c.origin, c.fwd, t.getY());
        float total = 0;
        for (int k = 0; k <= LEN; k++) total += weight(k);
        c.share = t.getMaxHealth() * CombatConfig.get().nullS3DamagePercent / 100f / total;
        SeiranM1.release(t);
        SrRushSystem.face(t, player);
        SrRushSystem.stun(t, LAND);
        for (Mob m : player.level().getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(24), m -> m.getTarget() == player)) m.setTarget(null);
        NetworkManager.sendAction(player, CombatAction.NULL_S3, -1);
        CombatSystem.playAbilityReaction(t, CombatAction.NULL_S3_VICTIM);
        NetworkManager.sendSrBarrage(player, START, cooldownLeft(player), t.getId());
    }

    @SubscribeEvent
    public static void onTick(LivingEvent.LivingTickEvent event) {
        LivingEntity a = event.getEntity();
        if (a.level().isClientSide) return;
        Beat c = ACTIVE.get(a);
        if (c == null) return;
        int t = ++c.ticks;
        LivingEntity v = c.target;
        boolean gone = !c.miss && !c.dash && t < LAND && (!v.isAlive() || v.isRemoved() || v.level() != a.level());
        if (!a.isAlive() || a.isRemoved() || LimbSystem.isDowned(a) || gone) {
            // stopped half way: the target falls from where it is
            if (!c.miss && !c.dash && t < LAND && v.isAlive() && !v.isRemoved()) SrRushSystem.falling(v);
            end(a);
            return;
        }
        a.setDeltaMovement(0, Math.min(0, a.getDeltaMovement().y), 0);
        if (c.dash) {
            dashing(a, c, t);
            return;
        }
        if (t >= (c.miss ? MISS_LEN : LEN)) {
            end(a);
            return;
        }
        if (c.miss) return;
        CombatState s = CombatStates.get(a);
        s.invulnerableUntil = a.level().getGameTime() + 3;
        if (s.type().isIncapacitated()) s.setType(CombatStateType.IDLE, -1);
        a.fallDistance = 0;
        a.clearFire();
        if (c.killed && t == LAND + 1) CombatSystem.playAbilityReaction(v, CombatAction.NULL_S3_DEAD);
        double[] pl = plan(c.d0, t);
        if (!(a instanceof ServerPlayer)) SrRushSystem.put(a, c.origin.add(c.fwd.scale(pl[0]))); // (a player walks on his own client)
        if (!v.isAlive() || v.isRemoved() || t > LAND) return;
        SrRushSystem.face(v, a);
        // from where he really is when something stopped him
        double along = a.position().subtract(c.origin).dot(c.fwd);
        SrRushSystem.put(v, c.way.next(v, (Math.abs(pl[0] - along) > 0.8 ? along : pl[0]) + pl[1], pl[2]));
        v.clearFire();
        if (t < LAND) SrRushSystem.stun(v, 6);
        else SrCompassSystem.flatten(v, VLEN - LAND);
        float w = weight(t);
        if (w > 0) {
            float dmg = w * c.share, can = Math.max(0f, v.getHealth() - 0.5f);
            if (dmg > can) {
                c.owed += dmg - can;
                dmg = can;
            }
            if (dmg > 0) SrRushSystem.hit(a, v, dmg);
        }
        if (t == LAND && c.owed > 0) {
            SrRushSystem.hit(a, v, c.owed + 1f);
            c.killed = !v.isAlive();
        }
    }

    private static void end(LivingEntity a) {
        ACTIVE.remove(a);
        NetworkManager.sendSrBarrage(a, END, cooldownLeft(a), -1);
    }

    @SubscribeEvent
    public static void onLogout(net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent event) {
        Beat c = ACTIVE.remove(event.getEntity());
        if (c != null && !c.miss && !c.dash && c.target.isAlive() && c.ticks < LAND) SrRushSystem.falling(c.target);
    }

    // ================================================================== nothing reaches the two of them
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onAttacked(LivingAttackEvent event) {
        if (ACTIVE.isEmpty() || event.getEntity().level().isClientSide || event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY) || !filmed(event.getEntity())) return;
        Beat own = event.getSource().getEntity() instanceof LivingEntity by ? ACTIVE.get(by) : null;
        if (own == null || own.target != event.getEntity()) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onTargeted(LivingChangeTargetEvent event) {
        if (!ACTIVE.isEmpty() && event.getNewTarget() != null && filmed(event.getNewTarget())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onEffect(MobEffectEvent.Applicable event) {
        MobEffect e = event.getEffectInstance().getEffect();
        if (!ACTIVE.isEmpty() && !e.isBeneficial() && filmed(event.getEntity())) event.setResult(Event.Result.DENY);
    }
}
