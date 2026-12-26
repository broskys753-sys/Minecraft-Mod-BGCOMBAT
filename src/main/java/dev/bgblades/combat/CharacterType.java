package dev.bgblades.combat;

/** The playable characters of the mod. (0.157: Seiran is now called Akaza, Null Gojo: only what the players read; in the code, the saved data and the files they keep the old names.) The ordinal goes over the network and into the player's saved data. */
public enum CharacterType {
    /** Bare hands, blue strikes, his own ultimate. */
    SEIRAN("Akaza"),
    /** 0.83: the second character: for now his own parry, his forward dash ending in a punch, his ultimate (THE HONORED ONE: full health at once). */
    NULL("Gojo"),
    /** 0.85: nobody: the player as Minecraft has him - hotbar, items, vanilla blows. Whoever has not chosen yet is this. */
    DEFAULT("Default"),
    /** 0.144: the red knight: for now only his looks (armour, cape, plume; 0.145: his greatsword and his own way of standing, walking and running): he walks, jumps and dashes; 0.147: his four M1s, nothing else yet. */
    IGRIS("Igris");

    public final String displayName;

    CharacterType(String displayName) {
        this.displayName = displayName;
    }

    /** Fights with the moves of the mod (everybody but Default): there is no other way in or out of it since 0.85. */
    public boolean fights() {
        return this != DEFAULT;
    }

    /** Has M1s of his own. */
    public boolean strikes() {
        return this != DEFAULT;
    }

    /** Has a parry, a blow at the end of the dash, abilities and an ultimate of his own. */
    public boolean moves() {
        return this == SEIRAN || this == NULL;
    }

    public static CharacterType byId(int id) {
        CharacterType[] v = values();
        return id >= 0 && id < v.length ? v[id] : DEFAULT;
    }

    /** By the name players see, or by the one in the code (saved data; what was typed before 0.157). */
    public static CharacterType byName(String name) {
        for (CharacterType c : values()) if (c.displayName.equalsIgnoreCase(name) || c.name().equalsIgnoreCase(name)) return c;
        return null;
    }

}
