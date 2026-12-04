package dev.bgcombat.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import dev.bgcombat.BGCombat;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.PacketByteBuf;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * All tunable combat values. Stored in config/bgcombat.json.
 * <p>
 * The SERVER's copy is authoritative: on join it is sent to the client (see {@link #write}/{@link #read})
 * so client-side prediction uses exactly the same timings as the server.
 * <p>
 * Time values are in ticks (20 ticks = 1 second). Distances in blocks.
 */
public final class CombatConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    /** The active config (server values once connected to a server). */
    private static CombatConfig active = new CombatConfig();
    /** The local file config, restored when leaving a server. */
    private static CombatConfig local = active;

    // ---------------------------------------------------------------- general
    /** Combat mode only works with an empty main hand. */
    public boolean requireEmptyHand = true;
    /** Combat mode is enabled by default when joining. */
    public boolean combatModeDefaultOn = true;

    // ---------------------------------------------------------------- M1
    public int[] m1Startup = {3, 3, 4, 5};
    public int[] m1Active = {2, 2, 2, 3};
    public int[] m1Recovery = {4, 4, 6, 8};
    public float[] m1Damage = {2.0f, 2.0f, 2.5f, 3.0f};
    /** Hitstun applied to the target by M1 1..3 (must exceed the attacker's time-to-next-hit to combo). */
    public int m1Hitstun = 8;
    /** Ticks without a new M1 before the combo returns to the first hit. */
    public int comboResetTicks = 20;
    /** Lockout after the 4th hit (cannot attack or dash). */
    public int comboEndlagTicks = 12;
    /** Small forward step of the attacker on each hit (blocks/tick for 2 ticks). */
    public float m1StepForward = 0.12f;
    /** Small push on the target for M1 1..3. */
    public float m1SmallPush = 0.18f;

    // finisher (M1-4)
    public float finisherKnockbackHorizontal = 1.35f;
    public float finisherKnockbackVertical = 0.38f;
    public float uppercutVertical = 0.95f;
    public float downslamVertical = -1.2f;
    public int knockdownTicks = 16;

    // aerial
    /** Ticks during which a target hit in the air (and the attacker) float, enabling air combos. */
    public int airHoverTicks = 10;

    // hitbox (blocks): width, height, depth (forward reach) and forward offset from the body
    public float hitboxWidth = 1.5f;
    public float hitboxHeight = 1.6f;
    public float hitboxDepth = 2.2f;
    public float finisherHitboxScale = 1.25f;
    /** Max ticks of server-side position rewind for targets that are players (0 disables). */
    public int lagCompensationMaxTicks = 5;

    // ---------------------------------------------------------------- dash
    public int dashDurationTicks = 6;
    public float dashSpeedForward = 1.10f;
    public float dashSpeedBack = 0.85f;
    public float dashSpeedSide = 0.95f;
    public int dashCooldownForward = 40;
    public int dashCooldownBack = 30;
    public int dashCooldownSide = 30;
    /** If true all dashes share one cooldown (the one of the dash used). */
    public boolean dashSharedCooldown = false;
    /** Invulnerable ticks at the start of a dash (0 = none). */
    public int dashInvulnerableTicks = 0;
    /** From this dash tick on, an M1 may cancel the dash. */
    public int dashAttackCancelTick = 3;

    // ---------------------------------------------------------------- block
    /** Total frontal cone angle (degrees) inside which attacks are blocked. */
    public float blockConeDegrees = 120f;
    public int guardMax = 6;
    /** Guard points regenerated per second while not blocking. */
    public float guardRegenPerSecond = 1.5f;
    public int guardBreakStunTicks = 30;
    public int guardBreakBlockCooldown = 40;
    public int blockStaggerTicks = 4;
    /** Fraction of damage that still goes through a block (0 = full block). */
    public float blockChipDamage = 0.0f;
    /** Also block frontal vanilla damage (mob melee, arrows...). */
    public boolean blockVanillaDamage = true;

    // ---------------------------------------------------------------- movement penalties (attribute multipliers)
    public float blockingSpeedPenalty = 0.65f;
    public float stunSpeedPenalty = 0.85f;
    public float attackSpeedPenalty = 0.45f;

    // ================================================================ access
    public static CombatConfig get() {
        return active;
    }

    /** Called on the client when the server sends its config. */
    public static void applyServerConfig(CombatConfig cfg) {
        active = cfg;
    }

    /** Called on the client when disconnecting. */
    public static void restoreLocal() {
        active = local;
    }

    public static void load() {
        Path path = FabricLoader.getInstance().getConfigDir().resolve(BGCombat.MOD_ID + ".json");
        CombatConfig cfg = null;
        if (Files.exists(path)) {
            try (Reader r = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
                cfg = GSON.fromJson(r, CombatConfig.class);
            } catch (Exception e) {
                BGCombat.LOGGER.error("Invalid {}, using defaults", path, e);
            }
        }
        if (cfg == null) cfg = new CombatConfig();
        cfg.sanitize();
        try {
            Files.createDirectories(path.getParent());
            try (Writer w = Files.newBufferedWriter(path, StandardCharsets.UTF_8)) {
                GSON.toJson(cfg, w);
            }
        } catch (IOException e) {
            BGCombat.LOGGER.warn("Could not write {}", path, e);
        }
        local = cfg;
        active = cfg;
    }

    /** Repairs arrays of the wrong size / nonsense values after a hand edit. */
    private void sanitize() {
        CombatConfig d = new CombatConfig();
        if (m1Startup == null || m1Startup.length != 4) m1Startup = d.m1Startup;
        if (m1Active == null || m1Active.length != 4) m1Active = d.m1Active;
        if (m1Recovery == null || m1Recovery.length != 4) m1Recovery = d.m1Recovery;
        if (m1Damage == null || m1Damage.length != 4) m1Damage = d.m1Damage;
        for (int i = 0; i < 4; i++) {
            m1Startup[i] = Math.max(1, m1Startup[i]);
            m1Active[i] = Math.max(1, m1Active[i]);
            m1Recovery[i] = Math.max(0, m1Recovery[i]);
        }
        dashDurationTicks = Math.max(1, dashDurationTicks);
        guardMax = Math.max(1, guardMax);
        lagCompensationMaxTicks = Math.max(0, Math.min(10, lagCompensationMaxTicks));
        blockConeDegrees = Math.max(10f, Math.min(360f, blockConeDegrees));
    }

    // ================================================================ network
    public void write(PacketByteBuf buf) {
        buf.writeString(GSON.toJson(this));
    }

    public static CombatConfig read(PacketByteBuf buf) {
        CombatConfig cfg = GSON.fromJson(buf.readString(), CombatConfig.class);
        if (cfg == null) cfg = new CombatConfig();
        cfg.sanitize();
        return cfg;
    }
}
