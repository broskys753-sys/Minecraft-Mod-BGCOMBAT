package dev.bgblades.combat;

import dev.bgblades.BGBlades;
import dev.bgblades.combat.state.CombatState;
import dev.bgblades.combat.state.CombatStates;
import dev.bgblades.config.CombatConfig;
import dev.bgblades.network.NetworkManager;
import dev.bgblades.registry.ModGameRules;
import dev.bgblades.registry.UltimateRule;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.GameRules;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * 0.198: the game rules shortCooldowns, noUltimateAnimation and ultimateType as the moves read them. The server takes them from
 * the world and tells every client (RulesMsg); in a world of one's own both read these same fields.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID)
public final class MoveRules {
    /** Every cooldown with shortCooldowns: one second. */
    public static final int SHORT = 20;

    public static volatile boolean shortCooldowns, noUltimateAnimation;
    public static volatile UltimateRule.Kind ultimate = UltimateRule.Kind.NORMAL;
    /** Seconds of the ultimate: 0 = the config's, UltimateRule.INFINITE. */
    public static volatile int seconds;

    /** When each move is ready again, one map for every move. */
    private static final List<Map<LivingEntity, Long>> MAPS = new java.util.concurrent.CopyOnWriteArrayList<>();

    private MoveRules() {}

    static synchronized Map<LivingEntity, Long> cooldowns() {
        Map<LivingEntity, Long> m = new WeakHashMap<>();
        MAPS.add(m);
        return m;
    }

    /** A cooldown of so many ticks, as the rule has it. */
    public static int ticks(int normal) {
        return shortCooldowns ? SHORT : normal;
    }

    /** The move is over. (Most cooldowns run from its beginning: a second would be gone long before it ends, so it is counted from here.) */
    static void over(Map<LivingEntity, Long> ready, LivingEntity e) {
        if (shortCooldowns) ready.put(e, e.level().getGameTime() + SHORT);
    }

    public static boolean normalUltimate() {
        return ultimate == UltimateRule.Kind.NORMAL;
    }

    public static boolean endlessUltimate() {
        return normalUltimate() && seconds == UltimateRule.INFINITE;
    }

    /** Ticks an ultimate lasts. */
    public static int ultimateTicks() {
        return seconds > 0 ? seconds * 20 : CombatConfig.get().ultDurationTicks;
    }

    // ================================================================== from the world
    private static boolean read(MinecraftServer server) {
        GameRules r = server.getGameRules();
        boolean s = r.getBoolean(ModGameRules.SHORT_COOLDOWNS), n = r.getBoolean(ModGameRules.NO_ULTIMATE_ANIMATION);
        UltimateRule u = r.getRule(ModGameRules.ULTIMATE_TYPE);
        if (s == shortCooldowns && n == noUltimateAnimation && u.kind() == ultimate && u.seconds() == seconds) return false;
        shortCooldowns = s;
        noUltimateAnimation = n;
        ultimate = u.kind();
        seconds = u.seconds();
        return true;
    }

    @SubscribeEvent
    public static void onStarted(ServerStartedEvent event) {
        read(event.getServer());
    }

    @SubscribeEvent
    public static void onTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.START || !read(event.getServer())) return;
        MinecraftServer server = event.getServer();
        if (shortCooldowns) {
            // (those already running too)
            long till = server.overworld().getGameTime() + SHORT;
            for (Map<LivingEntity, Long> m : MAPS) m.replaceAll((e, at) -> Math.min(at, till));
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                CombatState s = CombatStates.get(p);
                for (int i = 0; i < s.dashReadyAt.length; i++) s.dashReadyAt[i] = Math.min(s.dashReadyAt[i], till);
            }
        }
        SrUltimateSystem.rulesChanged();
        NetworkManager.sendRules(null);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) NetworkManager.sendRules(p);
    }
}
