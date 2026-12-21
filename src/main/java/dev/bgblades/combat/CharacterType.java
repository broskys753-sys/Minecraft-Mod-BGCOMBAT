package dev.bgblades.combat;

/** The playable characters of the mod. The ordinal goes over the network and into the player's saved data. */
public enum CharacterType {
    /** Bare hands, blue strikes, his own ultimate. */
    SEIRAN("Seiran"),
    /** 0.83: the second character: for now his own parry, his forward dash ending in a punch, his ultimate (THE HONORED ONE: full health at once). */
    NULL("Null");

    public final String displayName;

    CharacterType(String displayName) {
        this.displayName = displayName;
    }

    public static CharacterType byId(int id) {
        CharacterType[] v = values();
        return id >= 0 && id < v.length ? v[id] : SEIRAN;
    }

    public static CharacterType byName(String name) {
        for (CharacterType c : values()) if (c.name().equalsIgnoreCase(name)) return c;
        return null;
    }

}
