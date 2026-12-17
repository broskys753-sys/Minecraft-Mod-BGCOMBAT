package dev.bgblades.combat;

/** The playable characters of the mod. The ordinal goes over the network and into the player's saved data. */
public enum CharacterType {
    /** The blade demon: forearm blades and horns, impale (Z) and tendrils (X). */
    BLADES("Blade Demon"),
    /** Malakor: two kama carried on the back, coated in poison when transformed. */
    MALAKOR("Malakor"),
    /** Kryos: two cleavers of ice on chains wound round his forearms (no abilities yet). */
    KRYOS("Kryos"),
    /** Seiran: bare hands, blue strikes (no abilities yet). */
    SEIRAN("Seiran");

    public final String displayName;

    CharacterType(String displayName) {
        this.displayName = displayName;
    }

    public static CharacterType byId(int id) {
        CharacterType[] v = values();
        return id >= 0 && id < v.length ? v[id] : BLADES;
    }

    public static CharacterType byName(String name) {
        for (CharacterType c : values()) if (c.name().equalsIgnoreCase(name)) return c;
        return null;
    }

    public CharacterType next() {
        CharacterType[] v = values();
        return v[(ordinal() + 1) % v.length];
    }
}
