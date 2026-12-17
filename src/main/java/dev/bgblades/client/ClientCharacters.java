package dev.bgblades.client;

import dev.bgblades.combat.CharacterType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

import java.util.HashMap;
import java.util.Map;

/** Which character each player plays, as the server told this client (BLADES when not told). */
public final class ClientCharacters {
    private static final Map<Integer, CharacterType> BY_ID = new HashMap<>();

    private ClientCharacters() {}

    public static void set(int entityId, CharacterType c) {
        BY_ID.put(entityId, c);
    }

    public static CharacterType of(Entity e) {
        if (!(e instanceof Player)) return CharacterType.BLADES;
        return BY_ID.getOrDefault(e.getId(), CharacterType.BLADES);
    }

    public static boolean isMalakor(Entity e) {
        return of(e) == CharacterType.MALAKOR;
    }

    public static boolean isKryos(Entity e) {
        return of(e) == CharacterType.KRYOS;
    }

    public static boolean isSeiran(Entity e) {
        return of(e) == CharacterType.SEIRAN;
    }

    public static void clear() {
        BY_ID.clear();
    }
}
