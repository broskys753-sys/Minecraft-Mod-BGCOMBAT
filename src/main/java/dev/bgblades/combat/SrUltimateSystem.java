package dev.bgblades.combat;

import dev.bgblades.BGBlades;
import dev.bgblades.combat.state.CombatState;
import dev.bgblades.combat.state.CombatStateType;
import dev.bgblades.combat.state.CombatStates;
import dev.bgblades.config.CombatConfig;
import dev.bgblades.network.NetworkManager;
import dev.bgblades.registry.ModDamageTypes;
import dev.bgblades.registry.UltimateRule;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingChangeTargetEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.MobEffectEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 0.72: the ultimate (Akaza's, for now). A bar fills with the blows that land - the first three M1s ultM1Percent, the
 * fourth ultM1FinisherPercent, every ability its own percentage (ultAbilityPercent). 0.73: the percentage of a move is split
 * between its blows (BLOWS_OF / the windows of the M1) and runs into the bar little by little (FLOW a tick). Full, the
 * ultimate key calls it up: the clip sr_ult and its film (client/fx/SrUltFx), LEN ticks in which nothing can touch him and
 * whoever is round him is thrown far away and kept there; from its end the ultimate runs for ultDurationTicks (75 s) while
 * the bar empties. What it gives him meanwhile: SrPunishSystem on the key of ability 1 (the other three are still to come).
 * The charge is kept through death and while he is Default; another character starts from nothing (0.91); it is lost when the server stops.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID)
public final class SrUltimateSystem {
    /** Phases on the SrBarrageMsg. */
    public static final int START = 12, END = 13;
    /** 0.77: it begins to run (the cooldown field = ticks left) / it is over (0): his fire is drawn with a red outline. */
    public static final int HOT = 21;
    /** Ticks of the clip: the foot comes down, the end. */
    public static final int STOMP = 8, LEN = 412;

    private static final class Ult {
        float charge;
        /** Ticks left of the ultimate, 0 = not running. */
        int left;
        /** The film: its tick, -1 = not running; where he stands in it. */
        int film = -1;
        Vec3 at;
        /** 0.131: it is Gojo's (GojoHonoredSystem): how high he can rise; he was given leave to hang in the air for it. */
        boolean honored, flew;
        /** 0.234: it is Genos' (GenosUltSystem). */
        boolean molten;
        double top;
        /** The move under way that counts (an AttackDefinition, or the number of the ability), what it has given so far out
         *  of what it can give, when its last blow counted; what is still to run into the bar. */
        Object move;
        float given, whole;
        long last;
        float flow;
        boolean dirty = true, hot;
        /** 0.164: its time is up, but he stands in his domain: it goes on till that breaks (left stays at 1). */
        boolean over;
        /** 0.91: whose blows filled the bar; another character has been chosen: it runs down to nothing. */
        CharacterType owner;
        boolean drain;
        /** 0.198: when it began to run; without an end (game rule ultimateType), but called off with the key: it is ending. */
        long began;
        boolean ending;
    }

    /** It runs till the key is pressed again. */
    private static boolean endless(Ult u) {
        return MoveRules.endlessUltimate() && !u.ending;
    }

    /** It begins to run (not at all when the rule has changed meanwhile). */
    private static void begin(Player p, Ult u) {
        u.left = MoveRules.normalUltimate() ? MoveRules.ultimateTicks() : 0;
        u.ending = false;
        u.began = p.level().getGameTime();
        u.dirty = true;
    }

    /** 0.198: the game rules are others: everybody's bar is told again. */
    static void rulesChanged() {
        for (Ult u : ULTS.values()) u.dirty = true;
    }

    private static final Map<UUID, Ult> ULTS = new HashMap<>();

    private SrUltimateSystem() {}

    private static Ult of(Player p) {
        return ULTS.computeIfAbsent(p.getUUID(), id -> new Ult());
    }

    /** In the film: he does nothing else and nothing reaches him. */
    public static boolean isBusy(LivingEntity e) {
        Ult u = e instanceof Player ? ULTS.get(e.getUUID()) : null;
        return u != null && u.film >= 0 || GojoVoidSystem.isBusy(e); // (0.146: nor in the film of Gojo's domain)
    }

    /** Nothing reaches him. (As isBusy, but Gojo can be struck while the strip of his domain is on the screens.) */
    public static boolean safe(LivingEntity e) {
        Ult u = e instanceof Player ? ULTS.get(e.getUUID()) : null;
        return u != null && u.film >= 0 || GojoVoidSystem.safe(e) || GojoShotSystem.safe(e) || GojoBlueSystem.safe(e) || GojoPurpleSystem.safe(e);
    }

    /** The ultimate is running (its abilities, when there are any). */
    public static boolean isActive(LivingEntity e) {
        Ult u = e instanceof Player ? ULTS.get(e.getUUID()) : null;
        return u != null && u.left > 0;
    }

    public static float charge(Player p) {
        return of(p).charge;
    }

    public static void setCharge(Player p, float percent) {
        Ult u = of(p);
        u.charge = Mth.clamp(percent, 0f, 100f);
        u.drain = false;
        u.dirty = true;
    }

    /** Running from now, without the film (the automatic test). */
    public static void run(Player p) {
        Ult u = of(p);
        u.charge = u.flow = 0;
        begin(p, u);
    }

    /** So many ticks left of it (the automatic test). */
    public static void left(Player p, int ticks) {
        Ult u = of(p);
        u.left = ticks;
        u.dirty = true;
    }

    /** Not running any more (the automatic test). */
    public static void stop(Player p) {
        Ult u = of(p);
        u.left = 0;
        u.dirty = true;
    }

    /** 0.91: he has chosen this character: the bar another one filled empties fast (Default leaves it as it is). */
    static void changed(Player p, CharacterType c) {
        if (!c.fights()) return;
        Ult u = of(p);
        if (u.owner != null && u.owner != c) {
            u.drain = u.charge > 0;
            u.flow = 0;
            u.move = null;
        }
        u.owner = c;
    }

    /** Percent a tick the bar loses then (the whole of it in a second and a quarter). */
    private static final float DRAIN = 4f;

    // ================================================================== the bar
    /** Which ability of his is under way (-1 = none). */
    private static int ability(LivingEntity e) {
        return GenosDropSystem.isBusy(e) || GenosFurnaceSystem.isBusy(e) ? 3 : SrBarrageSystem.isBusy(e) ? 0 : SrRushSystem.isBusy(e) || GenosGrabSystem.isBusy(e) || GenosFlySystem.isBusy(e) || GenosKickSystem.isBusy(e) ? 1 : SrCompassSystem.isBusy(e) || GojoShotSystem.isBusy(e) || GenosShotSystem.isBusy(e) || GenosCannonSystem.isBusy(e) ? 2 : GojoComboSystem.isBusy(e) || GenosRushSystem.isBusy(e) ? 0 : GojoPullSystem.isBusy(e) || GojoBlueSystem.isBusy(e) ? 1 : SrDragonSystem.isBusy(e) || SrAirSystem.isBusy(e) || GojoCounterSystem.isBusy(e) || GojoPurpleSystem.isBusy(e) ? 3 : -1;
    }

    /** Any move of the mod under way, his ultimate's film included. */
    static boolean busyWithMove(LivingEntity e) {
        return isBusy(e) || ability(e) >= 0 || SrPunishSystem.isBusy(e) || SrRuinSystem.isBusy(e) || SrLegsSystem.isBusy(e) || SrNovaSystem.isBusy(e);
    }

    /** 0.234: the ability a blow that lands just now belongs to, when that is over already (GenosShotSystem's ball); -1 = none. */
    static int landing = -1;

    /** A blow of his has landed. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDamage(LivingDamageEvent event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer p) || event.getEntity() == p || event.getAmount() <= 0f
                || !ModDamageTypes.isPunch(event.getSource()) || !CharacterSystem.of(p).ultimate()) return;
        Ult u = of(p);
        if (MoveRules.ultimate == UltimateRule.Kind.NONE || u.left > 0 || u.film >= 0 || u.charge >= 100f || u.drain) return;
        CombatState vs = CombatStates.getOrNull(event.getEntity());
        if (vs != null && vs.isBlockingVisual()) return; // parried
        long now = p.level().getGameTime();
        int a = landing >= 0 ? landing : ability(p);
        CombatState s = CombatStates.get(p);
        Object move = a >= 0 ? (Object) a : s.attack;
        if (move == null) return;
        CombatConfig cfg = CombatConfig.get();
        // (an M1 is the same one as long as it is the same definition object: each has its own)
        if (a >= 0 ? !move.equals(u.move) : move != u.move) {
            u.move = move;
            u.given = 0;
            u.last = -1;
            u.whole = a < 0 ? s.attack.action().isFinisher() ? cfg.ultM1FinisherPercent : cfg.ultM1Percent
                    : a < cfg.ultAbilityPercent.length ? cfg.ultAbilityPercent[a] : 4f;
        }
        if (u.last == now) return; // (the same blow on somebody else)
        u.last = now;
        give(u, u.whole / (a == 0 && GojoComboSystem.isBusy(p) ? GojoComboSystem.ALL_BLOWS : a == 1 && GojoPullSystem.isBusy(p) ? GojoPullSystem.ALL_BLOWS : a == 2 && GojoShotSystem.isBusy(p) ? GojoShotSystem.ALL_BLOWS : a == 3 && GojoCounterSystem.isBusy(p) ? GojoCounterSystem.ALL_BLOWS : a == 3 && SrAirSystem.isBusy(p) ? SrAirSystem.blows(p) : CharacterSystem.of(p) == CharacterType.GENOS && a >= 0 ? a == 1 && GenosFlySystem.isBusy(p) ? 1 : GENOS_BLOWS[a] : a >= 0 ? BLOWS_OF[a] : Math.max(1, s.attack.hits().length)));
    }

    private static void give(Ult u, float percent) {
        float g = Math.min(percent, u.whole - u.given);
        if (g <= 0) return;
        u.given += g;
        u.flow += g;
    }

    /** How many blows each ability lands (Z, X, C, G): the percentage of the ability is split between them. */
    private static final int[] BLOWS_OF = {15, 16, 2, 19};
    /** 0.234: Genos' (the flurry, the punch and the blast; the two punches and the slam; the ball; the kick). */
    private static final int[] GENOS_BLOWS = {27, 3, 1, 1};
    /** Percent running into the bar every tick. */
    private static final float FLOW = 0.2f;

    // ================================================================== calling it up
    public static void request(ServerPlayer player, int seq) {
        CombatState s = CombatStates.get(player);
        Ult u = of(player);
        // 0.198: without an end: the same key calls it off (in his domain it goes on till that breaks, as when time is up)
        if (u.left > 0 && u.film < 0 && endless(u)) {
            if (s.combatMode && CombatSystem.canUseCombat(player, s) && !busyWithMove(player) && player.level().getGameTime() - u.began > 20) {
                u.ending = true;
                u.left = 1;
            } else NetworkManager.sendReject(player, seq);
            u.dirty = true;
            return;
        }
        if (MoveRules.ultimate == UltimateRule.Kind.NONE) {
            NetworkManager.sendReject(player, seq);
            u.dirty = true;
            return;
        }
        if (CharacterSystem.of(player) == CharacterType.GOJO) {
            honored(player, s, u, seq);
            return;
        }
        boolean genos = CharacterSystem.of(player) == CharacterType.GENOS;
        if (!s.combatMode || !CombatSystem.canUseCombat(player, s) || u.charge < 100f || u.drain || u.left > 0 || u.film >= 0 || ability(player) >= 0 || SrPunishSystem.isBusy(player) || SrRuinSystem.isBusy(player) || SrLegsSystem.isBusy(player) || SrNovaSystem.isBusy(player) || !player.onGround()
                || player.isPassenger() || CharacterSystem.of(player) != CharacterType.AKAZA && !genos || !(s.is(CombatStateType.IDLE) || s.is(CombatStateType.ENDLAG))) {
            NetworkManager.sendReject(player, seq);
            s.selfDirty = true;
            u.dirty = true;
            return;
        }
        s.blockHeld = false;
        s.bufferedM1 = false;
        u.charge = u.flow = 0;
        if (without(player, u)) return;
        u.film = 0;
        u.at = player.position();
        u.dirty = true;
        player.setYBodyRot(player.getYRot());
        u.molten = genos;
        NetworkManager.sendAction(player, genos ? CombatAction.GENOS_ULT : CombatAction.SR_ULT, -1);
        NetworkManager.sendSrBarrage(player, genos ? GenosUltSystem.START : START, 0, -1);
    }

    /** 0.198: no film: by the rule onlyHeal he is healed whole and that is all; by noUltimateAnimation it runs from now. */
    private static boolean without(ServerPlayer player, Ult u) {
        u.move = null;
        if (MoveRules.ultimate == UltimateRule.Kind.ONLY_HEAL) player.setHealth(player.getMaxHealth());
        else if (MoveRules.noUltimateAnimation) begin(player, u);
        else return false;
        u.dirty = true;
        return true;
    }

    /** 0.131: Gojo's ultimate, THE HONORED ONE: his own film (GojoHonoredSystem), then it runs like Akaza's. */
    private static void honored(ServerPlayer player, CombatState s, Ult u, int seq) {
        if (!s.combatMode || !CombatSystem.canUseCombat(player, s) || u.charge < 100f || u.drain || u.film >= 0 || u.left > 0 || ability(player) >= 0 || !player.onGround() || player.isPassenger()
                || !(s.is(CombatStateType.IDLE) || s.is(CombatStateType.ENDLAG))) {
            NetworkManager.sendReject(player, seq);
            s.selfDirty = true;
            u.dirty = true;
            return;
        }
        u.charge = u.flow = 0;
        u.move = null;
        s.blockHeld = false;
        s.bufferedM1 = false;
        if (without(player, u)) {
            // (what the key does by itself, film or not)
            if (MoveRules.normalUltimate()) push(player);
            player.setHealth(player.getMaxHealth());
            return;
        }
        u.film = 0;
        u.honored = true;
        u.at = player.position();
        u.top = GojoHonoredSystem.room(player, u.at);
        u.flew = GojoCounterSystem.aloft(player, true);
        u.dirty = true;
        player.setYBodyRot(player.getYRot());
        for (Mob m : player.level().getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(24), m -> m.getTarget() == player)) m.setTarget(null);
        GojoHonoredSystem.start(player, u.at, u.top);
        push(player);
        // 0.136 (the user's wish): healed whole as the key goes down, without a sound
        player.setHealth(player.getMaxHealth());
    }

    /** Pushed away by push() and not yet down again: since when. */
    private static final Map<LivingEntity, Long> PUSHED = new java.util.WeakHashMap<>();

    /** 0.135 (the user's wish): as Gojo calls up his ultimate, everybody within three blocks is pushed away: no harm done, not even by the fall. */
    public static void push(LivingEntity p) {
        push(p, CombatConfig.get().gojoUltPushRadius, CombatConfig.get().gojoUltPush, 0.42);
    }

    /** So hard, so high. */
    private static void push(LivingEntity p, double r, double hard, double high) {
        for (LivingEntity v : p.level().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(r),
                v -> v != p && v.isAlive() && !v.isSpectator() && !(v instanceof Player q && q.isCreative() && q.getAbilities().flying) && !safe(v))) {
            Vec3 d = v.position().subtract(p.position()).multiply(1, 0, 1);
            double dist = d.length();
            if (dist > r) continue;
            Vec3 out = dist < 0.05 ? Vec3.directionFromRotation(0, p.getYRot()) : d.scale(1 / dist);
            if (v.isPassenger()) v.stopRiding();
            v.fallDistance = 0;
            PUSHED.put(v, p.level().getGameTime());
            CombatSystem.setVelocity(v, new Vec3(out.x * hard, high, out.z * hard));
        }
    }

    @SubscribeEvent
    public static void onFall(net.minecraftforge.event.entity.living.LivingFallEvent event) {
        LivingEntity v = event.getEntity();
        if (v.level().isClientSide) return;
        Long since = PUSHED.remove(v);
        if (since != null && v.level().getGameTime() - since < 200) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer p)) return;
        Ult u = of(p);
        CharacterType c = CharacterSystem.of(p);
        if (c.fights()) u.owner = c;
        if (u.film >= 0 || u.left > 0) CharacterSystem.inUltimate(p);
        if (MoveRules.ultimate == UltimateRule.Kind.NONE && (u.charge > 0 || u.flow > 0)) {
            u.charge = u.flow = 0;
            u.drain = false;
            u.dirty = true;
        }
        if (!MoveRules.normalUltimate() && u.left > 1 && u.film < 0) {
            // (0.198: one that runs is over with the rule; in his domain, when that breaks)
            u.left = 1;
            u.dirty = true;
        }
        if (u.drain) {
            u.charge = Math.max(0f, u.charge - DRAIN);
            u.drain = u.charge > 0;
            u.dirty = true;
        }
        if (u.move instanceof Integer && ability(p) < 0) {
            // the ability is over: what some of its blows did not give (parried parts aside, a target almost dead takes less)
            if (p.isAlive() && !LimbSystem.isDowned(p) && u.given >= u.whole * 0.5f) give(u, u.whole);
            u.move = null;
        }
        if (u.flow > 0) {
            float g = Math.min(u.flow, FLOW);
            u.flow -= g;
            if (u.left == 0 && u.film < 0 && u.charge < 100f) {
                // (0.02: sums of thirds and fifteenths never leave it at 99.99)
                u.charge = Math.min(100f, u.charge + g);
                if (u.charge > 99.98f) u.charge = 100f;
                u.dirty = true;
            } else u.flow = 0;
        }
        // 0.164 (the user's wish): time up in his own domain: his ultimate's moves are his till it breaks
        boolean over = u.left == 1 && !endless(u) && GojoVoidSystem.within(p);
        if (over != u.over) u.dirty = true;
        u.over = over;
        if (u.film >= 0) film(p, u);
        else if (u.left > 0 && GojoVoidSystem.isBusy(p)) {
            // 0.146 (the user's wish): slower while his domain unfolds; his own clock is told again every time
            if (p.level().getGameTime() % GojoVoidSystem.SLOW == 0 && u.left > 1 && !endless(u)) u.left--;
            if (p.level().getGameTime() % 2 == 0) tell(p, u);
            if (p.level().getGameTime() % 40 == 0) u.dirty = true;
        }
        else if (u.left > 0 && !u.over && !endless(u) && --u.left == 0) u.dirty = true;
        if (u.hot != u.left > 0 || u.dirty && u.left > 0) {
            u.hot = u.left > 0;
            NetworkManager.sendSrBarrage(p, HOT, lasts(u), -1);
        }
        if (u.dirty) {
            u.dirty = false;
            tell(p, u);
        }
    }

    /** Ticks left of it, as the others are told. */
    private static int lasts(Ult u) {
        return u.left > 0 && endless(u) ? 1_000_000_000 : u.left;
    }

    /** His own bar (-1 = no time left, but it goes on). */
    private static void tell(ServerPlayer p, Ult u) {
        NetworkManager.sendUltimate(p, u.charge, u.over ? -1 : u.left, MoveRules.ultimateTicks(), u.left > 0 && endless(u));
    }

    /** Somebody comes near while it runs: his fire is red-rimmed for them too. */
    @SubscribeEvent
    public static void onTracked(net.minecraftforge.event.entity.player.PlayerEvent.StartTracking event) {
        if (event.getTarget() instanceof ServerPlayer p && event.getEntity() instanceof ServerPlayer to && isActive(p)) NetworkManager.sendSrBarrageTo(to, p, HOT, lasts(of(p)));
    }

    private static void film(ServerPlayer p, Ult u) {
        int t = ++u.film;
        if (u.honored) {
            honored(p, u, t);
            return;
        }
        if (!p.isAlive() || t >= (u.molten ? GenosUltSystem.LEN : LEN)) {
            u.film = -1;
            if (p.isAlive()) begin(p, u);
            else u.left = 0;
            u.dirty = true;
            NetworkManager.sendSrBarrage(p, END, 0, -1);
            return;
        }
        // nailed to the spot, untouched
        CombatState s = CombatStates.get(p);
        s.invulnerableUntil = p.level().getGameTime() + 3;
        if (s.type().isIncapacitated()) s.setType(CombatStateType.IDLE, -1);
        p.setDeltaMovement(0, Math.min(0, p.getDeltaMovement().y), 0);
        p.fallDistance = 0;
        p.clearFire();
        if (p.position().subtract(u.at).horizontalDistanceSqr() > 0.04) p.connection.teleport(u.at.x, p.getY(), u.at.z, p.getYRot(), p.getXRot());
        if (u.molten) {
            if (t >= GenosUltSystem.HANDS && t < GenosUltSystem.SLAM && t % 4 == 3) push(p, GenosUltSystem.NEAR, 0.55, 0.22);
            if (t == GenosUltSystem.SLAM) push(p, GenosUltSystem.WAVE, 0.75, 0.32);
        } else if (t >= STOMP) repel(p, t == STOMP);
    }

    /** 0.131: the same for Gojo's; the seconds begin to run a little before he can move again. */
    private static void honored(ServerPlayer p, Ult u, int t) {
        if (!p.isAlive() || t >= GojoHonoredSystem.LEN) {
            grounded(p, u);
            u.film = -1;
            if (!p.isAlive()) u.left = 0;
            u.dirty = true;
            NetworkManager.sendSrBarrage(p, END, 0, -1);
            return;
        }
        CombatState s = CombatStates.get(p);
        s.invulnerableUntil = p.level().getGameTime() + 3;
        if (s.type().isIncapacitated()) s.setType(CombatStateType.IDLE, -1);
        p.clearFire();
        GojoHonoredSystem.tick(p, u.at, u.top, t);
        if (t == GojoHonoredSystem.RUN) {
            begin(p, u);
        } else if (u.left > 1 && !endless(u)) u.left--;
    }

    private static void grounded(Player p, Ult u) {
        if (u.flew) GojoCounterSystem.aloft(p, false);
        u.flew = u.honored = false;
        p.fallDistance = 0;
    }

    /** The stamp throws everybody far away; after it nobody comes back near while the film lasts. */
    private static void repel(ServerPlayer p, boolean blast) {
        CombatConfig cfg = CombatConfig.get();
        repel(p, blast ? cfg.ultRepelRadius : cfg.ultRepelRadius * 0.6, blast, null);
    }

    /** 0.82: the same for another move of the ultimate (SrNovaSystem): everybody but p and spare thrown out of r, then kept out. */
    public static void repel(LivingEntity p, double r, boolean blast, LivingEntity spare) {
        CombatConfig cfg = CombatConfig.get();
        for (LivingEntity v : p.level().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(r, 6, r),
                v -> v != p && v != spare && v.isAlive() && !v.isSpectator() && !(v instanceof Player q && q.isCreative() && q.getAbilities().flying) && !safe(v))) {
            Vec3 d = v.position().subtract(p.position()).multiply(1, 0, 1);
            double dist = d.length();
            if (dist > r) continue;
            if (v instanceof Mob m && m.getTarget() == p) m.setTarget(null);
            Vec3 out = dist < 0.05 ? Vec3.directionFromRotation(0, p.getYRot()).multiply(1, 0, 1).normalize() : d.scale(1 / dist);
            if (blast) {
                AkazaM1.release(v);
                SrRushSystem.falling(v);
                CombatSystem.setVelocity(v, new Vec3(out.x * cfg.ultRepelPush, 0.62, out.z * cfg.ultRepelPush));
                CombatSystem.playAbilityReaction(v, CombatAction.BLAST_FLYING);
            } else if (!(v instanceof Mob m && MobControl.isFlying(m)) && v.getDeltaMovement().horizontalDistanceSqr() < 0.25) {
                CombatSystem.setVelocity(v, new Vec3(out.x * 0.9, 0.22, out.z * 0.9));
            }
        }
    }

    // ================================================================== nothing reaches him
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onAttacked(LivingAttackEvent event) {
        if (safe(event.getEntity()) && !event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onTargeted(LivingChangeTargetEvent event) {
        if (event.getNewTarget() != null && safe(event.getNewTarget())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onEffect(MobEffectEvent.Applicable event) {
        MobEffect e = event.getEffectInstance().getEffect();
        if (safe(event.getEntity()) && !e.isBeneficial()) event.setResult(Event.Result.DENY);
    }

    // ================================================================== who comes and goes
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        Ult u = of(p);
        if (u.film >= 0) NetworkManager.sendSrBarrage(p, END, 0, -1);
        if (u.honored) grounded(p, u);
        u.film = -1;
        u.left = 0;
        u.dirty = true;
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        of(event.getEntity()).dirty = true;
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        Ult u = of(event.getEntity());
        if (u.film >= 0) begin(event.getEntity(), u);
        if (u.honored) {
            // (saved on the ground, not up there)
            if (u.film < GojoHonoredSystem.DOWN) event.getEntity().setPos(u.at);
            grounded(event.getEntity(), u);
        }
        u.film = -1;
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        of(event.getEntity()).dirty = true;
    }

    @SubscribeEvent
    public static void onDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        Ult u = of(event.getEntity());
        if (u.film >= 0 && u.honored) {
            // (its film belongs to the place it began in: over)
            grounded(event.getEntity(), u);
            u.film = -1;
            begin(event.getEntity(), u);
            if (event.getEntity() instanceof ServerPlayer p) NetworkManager.sendSrBarrage(p, END, 0, -1);
        }
        if (u.film >= 0) u.at = event.getEntity().position();
        u.dirty = true;
    }

    @SubscribeEvent
    public static void onStop(net.minecraftforge.event.server.ServerStoppedEvent event) {
        ULTS.clear();
        PUSHED.clear();
    }
}
