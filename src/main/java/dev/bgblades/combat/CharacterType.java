package dev.bgblades.combat;

/** The playable characters of the mod. The ordinal goes over the network and into the player's saved data. */
public enum CharacterType {
    /** Bare hands, blue strikes, his own ultimate. */
    SEIRAN("Seiran"),
    /** 0.83: the second character: for now his own parry, his forward dash ending in a punch, his ultimate (THE HONORED ONE: full health at once). */
    NULL("Null"),
    /** 0.85: nobody: the player as Minecraft has him - hotbar, items, vanilla blows. Whoever has not chosen yet is this. */
    DEFAULT("Default");

    public final String displayName;

    CharacterType(String displayName) {
        this.displayName = displayName;
    }

    /** Fights with the moves of the mod (everybody but Default): there is no other way in or out of it since 0.85. */
    public boolean fights() {
        return this != DEFAULT;
    }

    public static CharacterType byId(int id) {
        CharacterType[] v = values();
        return id >= 0 && id < v.length ? v[id] : DEFAULT;
    }

    public static CharacterType byName(String name) {
        for (CharacterType c : values()) if (c.name().equalsIgnoreCase(name)) return c;
        return null;
    }

}
