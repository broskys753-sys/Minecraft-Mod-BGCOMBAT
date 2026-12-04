package dev.bgcombat.combat;

import dev.bgcombat.config.CombatConfig;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.Box;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Keeps the last few bounding boxes of every player so that hitboxes can also be tested against where a
 * target WAS when the attacker saw it (attacker ping). Only applied to player targets; mobs are simulated
 * on the server and are where the server says.
 */
public final class LagCompensation {
    private static final int HISTORY = 12;
    private static final Map<UUID, Box[]> HISTORY_BY_PLAYER = new HashMap<>();
    private static int cursor;

    private LagCompensation() {}

    public static void recordTick(MinecraftServer server) {
        cursor = (cursor + 1) % HISTORY;
        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
            HISTORY_BY_PLAYER.computeIfAbsent(p.getUuid(), k -> new Box[HISTORY])[cursor] = p.getBoundingBox();
        }
    }

    public static void forget(UUID uuid) {
        HISTORY_BY_PLAYER.remove(uuid);
    }

    /**
     * The box of {@code target} as seen by {@code attacker}, or null if no rewind applies.
     * Rewind = attacker one-way latency + ~2 ticks of client interpolation, clamped by config.
     */
    public static Box rewoundBox(ServerPlayerEntity attacker, ServerPlayerEntity target) {
        int max = CombatConfig.get().lagCompensationMaxTicks;
        if (max <= 0) return null;
        int ticks = Math.min(max, Math.round(attacker.pingMilliseconds / 2f / 50f) + 2);
        if (ticks <= 0) return null;
        Box[] hist = HISTORY_BY_PLAYER.get(target.getUuid());
        if (hist == null) return null;
        int idx = Math.floorMod(cursor - ticks, HISTORY);
        return hist[idx];
    }
}
