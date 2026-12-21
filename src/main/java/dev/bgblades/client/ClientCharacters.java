package dev.bgblades.client;

import dev.bgblades.combat.CharacterType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

import java.util.HashMap;
import java.util.Map;

/** Which character each player plays, as the server told this client (DEFAULT when not told). */
public final class ClientCharacters {
    private static final Map<Integer, CharacterType> BY_ID = new HashMap<>();

    private ClientCharacters() {}

    public static void set(int entityId, CharacterType c) {
        BY_ID.put(entityId, c);
    }

    /** From the server: who it plays from now on; intro = it has just been chosen in the wheel. */
    public static void told(int entityId, CharacterType c, boolean intro) {
        set(entityId, c);
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
        if (mc.player != null && mc.player.getId() == entityId) ClientCombatController.INSTANCE.becomes(mc.player, c, intro);
        else BladeClient.onCharacter(entityId, c, intro);
    }

    public static CharacterType of(Entity e) {
        if (!(e instanceof Player)) return CharacterType.DEFAULT;
        return BY_ID.getOrDefault(e.getId(), CharacterType.DEFAULT);
    }

    public static boolean isSeiran(Entity e) {
        return of(e) == CharacterType.SEIRAN;
    }

    public static void clear() {
        BY_ID.clear();
    }
}
