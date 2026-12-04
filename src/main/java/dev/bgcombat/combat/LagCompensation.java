package dev.bgcombat.combat;

import dev.bgcombat.config.CombatConfig;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.AABB;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Last few bounding boxes of every player, to test hitboxes where the attacker SAW the target. */
public final class LagCompensation {
    private static final int HISTORY = 12;
    private static final Map<UUID, AABB[]> HISTORY_BY_PLAYER = new HashMap<>();
    private static int cursor;

    private LagCompensation() {}

    public static void recordTick(MinecraftServer server) {
        cursor = (cursor + 1) % HISTORY;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            HISTORY_BY_PLAYER.computeIfAbsent(p.getUUID(), k -> new AABB[HISTORY])[cursor] = p.getBoundingBox();
        }
    }

    public static void forget(UUID uuid) {
        HISTORY_BY_PLAYER.remove(uuid);
    }

    public static AABB rewoundBox(ServerPlayer attacker, ServerPlayer target) {
        int max = CombatConfig.get().lagCompensationMaxTicks;
        if (max <= 0) return null;
        int ticks = Math.min(max, Math.round(attacker.latency / 2f / 50f) + 2);
        if (ticks <= 0) return null;
        AABB[] hist = HISTORY_BY_PLAYER.get(target.getUUID());
        if (hist == null) return null;
        return hist[Math.floorMod(cursor - ticks, HISTORY)];
    }
}
