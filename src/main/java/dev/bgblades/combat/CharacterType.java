package dev.bgblades.combat;

/** The playable characters of the mod. (Akaza was called Seiran and Gojo Null until 0.156: the old names are still read, from saved worlds and typed commands.) The ordinal goes over the network and into the player's saved data. */
public enum CharacterType {
    /** Bare hands, blue strikes, his own ultimate. */
    AKAZA("Akaza"),
    /** 0.83: the second character: for now his own parry, his forward dash ending in a punch, his ultimate (THE HONORED ONE: full health at once). */
    GOJO("Gojo"),
    /** 0.85: nobody: the player as Minecraft has him - hotbar, items, vanilla blows. Whoever has not chosen yet is this. */
    DEFAULT("Default"),
    /** 0.144: the red knight: for now only his looks (armour, cape, plume; 0.145: his greatsword and his own way of standing, walking and running): he walks, jumps and dashes; 0.147: his four M1s, nothing else yet. */
    IGRIS("Igris"),
    /** 0.169: the swordsman of the mist: his looks (haori and long hair that move; 0.171: his katana, sheathed at his hip), since 0.173 his four M1s, since 0.174 his parry and the cut at the end of his dash; nothing else yet. */
    MUICHIRO("Muichiro"),
    /** 0.203: the cyborg: his looks; since 0.223 his four M1s, thrown by his thrusters, his arms alight (client/fx/GenosFx); nothing else yet. */
    GENOS("Genos");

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

    /** 0.174: has a parry and a blow at the end of the forward dash (Muichiro, 0.228 Genos: these, without the rest). */
    public boolean parries() {
        return moves() || this == MUICHIRO || this == GENOS;
    }

    /** Has a parry, a blow at the end of the dash, abilities and an ultimate of his own. */
    public boolean moves() {
        return this == AKAZA || this == GOJO;
    }

    /** 0.234: has an ultimate of his own (Genos: called up, it runs; its moves are still to come). */
    public boolean ultimate() {
        return moves() || this == GENOS;
    }

    /** 0.224: how many of the four abilities (Z, X, C, G) it has so far. */
    public int abilities() {
        return moves() ? 4 : this == GENOS ? 4 : 0;
    }

    public static CharacterType byId(int id) {
        CharacterType[] v = values();
        return id >= 0 && id < v.length ? v[id] : DEFAULT;
    }

    /** By the name players see, or by the one in the code (saved data; what was typed before 0.157). */
    public static CharacterType byName(String name) {
        if ("seiran".equalsIgnoreCase(name)) return AKAZA;
        if ("null".equalsIgnoreCase(name)) return GOJO;
        for (CharacterType c : values()) if (c.displayName.equalsIgnoreCase(name) || c.name().equalsIgnoreCase(name)) return c;
        return null;
    }

}
