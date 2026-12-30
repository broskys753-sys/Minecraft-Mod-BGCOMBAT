package dev.bgblades.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.annotations.SerializedName;
import dev.bgblades.BGBlades;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.fml.loading.FMLPaths;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * All tunable combat values, stored in config/bgblades.json. The SERVER's copy is authoritative and is sent
 * to clients on login so their prediction uses the same timings. Times in ticks (20 = 1 s).
 */
public final class CombatConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static CombatConfig active = new CombatConfig();
    private static CombatConfig local = active;

    /** Bumped when the default frame data changes with new animations: older files get the new M1 timings. */
    public int configVersion = 0;

    // general
    public boolean requireEmptyHand = true;
    /** Epic Fight's own idle / walk / run (true) or the Battlegrounds ones (false). Client-side visual. */
    public boolean useEpicFightLocomotion = true;
    /** Hit reactions, knockback, landing and guard break use Epic Fight's animations. */
    public boolean useEpicFightReactions = true;

    public float[] m1Damage = {0.6f, 0.6f, 0.3f, 0.6f};
    public int m1Hitstun = 16;
    public int comboResetTicks = 20;
    public int comboEndlagTicks = 12;
    public float m1StepForward = 0.12f;
    public float m1SmallPush = 0.18f;
    /** ...and it falls to the ground where it lands, lies there and gets up (Epic Fight knockdown, 2.3 s). */
    public int blastKnockdownTicks = 46;
    public int knockdownTicks = 16;
    public int airHoverTicks = 10;
    public float hitboxWidth = 1.5f;
    public float hitboxHeight = 1.6f;
    public float hitboxDepth = 2.6f;
    public int lagCompensationMaxTicks = 5;

    // dash
    /** Movement time of the side and back dashes. */
    public int dashDurationTicks = 6;
    /** Forward dash: a long sprint of this many blocks over this many ticks, steered by the camera while it lasts. */
    public float dashForwardDistance = 12.0f;
    public int dashForwardDurationTicks = 14;
    public float dashSpeedBack = 0.85f;
    public float dashSpeedSide = 0.95f;
    public int dashCooldownForward = 100;
    public int dashCooldownBack = 100;
    public int dashCooldownSide = 30;
    public boolean dashSharedCooldown = false;
    /** Running into a target during the forward dash ends the dash with a lunging blade slash that leaves it dizzy. */
    public boolean dashSlashEnabled = true;
    public float dashSlashDamage = 1.0f;
    public int dashSlashStunTicks = 30;
    public int dashSlashStartup = 4;
    public int dashSlashActive = 3;
    public int dashSlashRecovery = 9;
    public float dashSlashHitboxScale = 1.3f;
    /** A target this close in front (blocks) during the forward dash triggers the slash. */
    public float dashSlashTriggerRange = 1.6f;

    // Limbs: every arm and leg of players and humanoid mobs has its own health. A limb at 0 is cut - from the
    // elbow / knee down first, the rest later (a heavy hit can take it all at once). Which limb a hit goes to
    // depends on where the attacker aims: to the right or left of the target's middle, high (arms) or low (legs).
    public boolean limbsEnabled = true;
    public float limbHpArm = 10.0f;
    public float limbHpLeg = 12.0f;
    /** Share of a combat hit's damage that goes to the limb (1 = all of it); finishers count more. */
    public float limbDamageFactor = 1.0f;
    public float limbFinisherFactor = 1.8f;
    /** Share for vanilla melee hits (mobs, swords...). */
    public float limbVanillaFactor = 0.6f;
    /** Chance that a heavy hit takes a whole limb at once (otherwise from the elbow / knee down). */
    public float limbHeavyWholeChance = 0.5f;
    /** Movement lost per leg cut from the knee down / whole (multiplier, summed). */
    public float legSlowHalf = 0.2f;
    public float legSlowGone = 0.33f;
    /** Both legs cut: down on the ground, bleeding this much every bleedInterval ticks until death. */
    public float bleedDamageMob = 1.0f;
    public float bleedDamagePlayer = 0.5f;
    public int bleedInterval = 20;
    /** Regeneration (key R, not while transformed): ticks to grow the limbs back, then to get up if down. */
    public int regenTicks = 50;
    public int regenGetupTicks = 24;

    /**
     * PvP health: hunger off (hungerDisabled), our regeneration: after healthRegenDelayTicks without being attacked
     * or hurt, healthRegenPercent of the maximum health a second. Cut limbs grow back by themselves
     * limbRegenDelayTicks after they were lost (regenTicks to grow), transformed or not.
     */
    public boolean hungerDisabled = true;
    public boolean healthRegenEnabled = true;
    public int healthRegenDelayTicks = 60;
    public double healthRegenPercent = 1.0;
    public int limbRegenDelayTicks = 300;

    /** 0.65: the direction of the moves (CineCam): zoom, tilt, the camera going round Akaza's abilities, the lines of
     *  speed; how strong (0..2, 1 = as made); the black bars during the abilities. */
    public boolean cinematicCamera = true;
    public float cinematicStrength = 1.0f;
    public boolean cinematicBars = true;

    /** The effects made with Photon (bloom flashes, shockwaves, impacts, sparks, blood); false: the old particles. */
    public boolean photonFx = true;

    /** Akaza: into his stance / out of it (ticks; the clips sr_transform / sr_sheathe). */
    public int srTransformTicks = 18;
    /** 0.224: Genos' first ability: percent of the target's life bar (with genosS1MorePercent: all of it, from the flurry to the flame), cooldowns. */
    public float genosS1DamagePercent = 17f;
    /** 0.229: added to that (0.226: it was the kick of the key pressed again, which now belongs to the move). */
    public float genosS1MorePercent = 0f;
    /** 0.232: the arm after the flame (GenosHurl): so much more. */
    public float genosS1ArmPercent = 12f;
    public int genosS1CooldownTicks = 300;
    public int genosS1MissCooldownTicks = 80;
    /** 0.227: his second: percent of the life bar (half of it the ground), cooldowns. */
    public float genosS2DamagePercent = 12f;
    /** 0.233: pressed in the air (GenosFlySystem): what the blast takes, percent of the life bar; the cooldowns are the same. */
    public float genosS2FlyPercent = 12f;
    public int genosS2CooldownTicks = 360;
    public int genosS2MissCooldownTicks = 80;
    /** 0.228: his third: percent of the life bar (those next to the blast: half), cooldown; struck out of it. */
    public float genosS3DamagePercent = 15f;
    public int genosS3CooldownTicks = 240;
    public int genosS3MissCooldownTicks = 60;
    /** 0.230: his fourth: percent of the life bar of the one he lands on (those round it: six tenths of it), cooldown; struck out of it before he is off the ground. */
    public float genosS4DamagePercent = 20f;
    public int genosS4CooldownTicks = 400;
    public int genosS4MissCooldownTicks = 80;
    /** 0.240: the third of his ultimate: percent of the life bar for one who is in the beam all the time, cooldown (from its beginning); broken off before the beam. */
    public float genosU3DamagePercent = 50f;
    public int genosU3CooldownTicks = 500;
    public int genosU3MissCooldownTicks = 80;
    /** 0.242: the fourth of his ultimate: percent of the life bar for one who is in the fire all the time, cooldown (from its beginning); broken off before the fire. */
    public float genosU4DamagePercent = 70f;
    public int genosU4CooldownTicks = 700;
    public int genosU4MissCooldownTicks = 100;
    /** 0.243: the second of his ultimate: percent of the life bar for all of it, cooldown (from its beginning); nobody there, or broken off. */
    public float genosU2DamagePercent = 60f;
    public int genosU2CooldownTicks = 600;
    public int genosU2MissCooldownTicks = 100;
    /** 0.85: Gojo's ability 1: % of the target's life bar for all of it, cooldowns (ticks). */
    @SerializedName(value = "gojoS1DamagePercent", alternate = "nullS1DamagePercent") public float gojoS1DamagePercent = 30f;
    @SerializedName(value = "gojoS1CooldownTicks", alternate = "nullS1CooldownTicks") public int gojoS1CooldownTicks = 300;
    @SerializedName(value = "gojoS1MissCooldownTicks", alternate = "nullS1MissCooldownTicks") public int gojoS1MissCooldownTicks = 60;
    /** 0.88: Gojo's ability 2, the same. */
    @SerializedName(value = "gojoS2DamagePercent", alternate = "nullS2DamagePercent") public float gojoS2DamagePercent = 35f;
    @SerializedName(value = "gojoS2CooldownTicks", alternate = "nullS2CooldownTicks") public int gojoS2CooldownTicks = 360;
    @SerializedName(value = "gojoS2MissCooldownTicks", alternate = "nullS2MissCooldownTicks") public int gojoS2MissCooldownTicks = 60;
    /** 0.98: Gojo's ability 3, the same. */
    @SerializedName(value = "gojoS3DamagePercent", alternate = "nullS3DamagePercent") public float gojoS3DamagePercent = 35f;
    @SerializedName(value = "gojoS3CooldownTicks", alternate = "nullS3CooldownTicks") public int gojoS3CooldownTicks = 360;
    @SerializedName(value = "gojoS3MissCooldownTicks", alternate = "nullS3MissCooldownTicks") public int gojoS3MissCooldownTicks = 60;
    /** 0.162: the same ability in his ultimate (its cooldown is the same one). */
    public float gojoU3DamagePercent = 50f;
    /** 0.188: the blue sphere, the second ability of his ultimate: % of the life bar a second in its white heart, a second while it draws them in; what its burst takes; its cooldown, from its end on. */
    public float gojoU2CorePercent = 5f;
    public float gojoU2PullPercent = 1f;
    public float gojoU2BurstPercent = 10f;
    public int gojoU2CooldownTicks = 300;
    /** 0.190: the purple sphere, the last ability of his ultimate: % of the life bar (beyond 35 blocks a sixteenth of it less with every block); its cooldown, from the shot on. */
    public float gojoU4DamagePercent = 80f;
    public int gojoU4CooldownTicks = 700;
    /** 0.92: Gojo's ability 4, the counter: the same (nobody struck him: the second cooldown). */
    @SerializedName(value = "gojoS4DamagePercent", alternate = "nullS4DamagePercent") public float gojoS4DamagePercent = 35f;
    @SerializedName(value = "gojoS4CooldownTicks", alternate = "nullS4CooldownTicks") public int gojoS4CooldownTicks = 400;
    @SerializedName(value = "gojoS4MissCooldownTicks", alternate = "nullS4MissCooldownTicks") public int gojoS4MissCooldownTicks = 100;
    /** Akaza's ability 1 - the barrage: % of the target's life bar for all of it, cooldowns (ticks), the kick's throw. */
    public float srS1DamagePercent = 17f;
    /** 0.142: on top of it when the key is pressed again at the end (SrAfterSystem). */
    public float srS1MorePercent = 8f;
    public int srS1CooldownTicks = 240;
    public int srS1MissCooldownTicks = 60;
    /** 0.63: ability 2 (X), the 0.59 barrage. */
    public float srS2DamagePercent = 10f;
    public int srS2CooldownTicks = 300;
    public int srS2MissCooldownTicks = 60;
    /** 0.69: ability 3 (C), the circle and the fist into the ground. */
    public float srS3DamagePercent = 12f;
    public int srS3CooldownTicks = 360;
    public int srS3MissCooldownTicks = 80;
    /** 0.71: ability 4 (G), the twelve blows, the dragons and the uppercut. */
    public float srS4DamagePercent = 45f;
    public int srS4CooldownTicks = 600;
    public int srS4MissCooldownTicks = 80;
    /** 0.76: ability 4 (G), the spheres, five from the ground and ten from the air: % of the target's life bar for EACH (0.140). srDragonsOnG: the key does the move it did before (0.71, the dragons) instead. */
    public float srS5OrbPercent = 2f;
    public int srS5CooldownTicks = 400;
    public boolean srDragonsOnG = false;
    /** 0.72: the ultimate. What fills its bar (percent): M1 1-3, the 4th, the four abilities (Z, X, C, G); how long it
     *  lasts; whom the stamp throws away (blocks round him) and how hard. */
    public float ultM1Percent = 1f, ultM1FinisherPercent = 2f;
    public float[] ultAbilityPercent = {4f, 4f, 5f, 5f};
    public int ultDurationTicks = 1500;
    /** 0.91: how long after a blow given or taken, or after the ultimate, the character cannot be changed. */
    public int characterLockTicks = 200;
    public double ultRepelRadius = 14, ultRepelPush = 2.1;
    /** 0.135: Gojo's: whom the key itself pushes away (blocks round him), how hard; it hurts nobody. */
    @SerializedName(value = "gojoUltPushRadius", alternate = "nullUltPushRadius") public double gojoUltPushRadius = 3;
    @SerializedName(value = "gojoUltPush", alternate = "nullUltPush") public double gojoUltPush = 1.1;
    /** 0.73: the first ability of the ultimate (Z while it runs): the whole film. */
    public float srU1DamagePercent = 35f;
    public int srU1CooldownTicks = 600;
    public int srU1MissCooldownTicks = 40;
    /** 0.77: the key does the claws (0.74) instead of the series and the two fists. Both use the three numbers above. */
    public boolean srClawsInUlt = false;
    /** 0.78: the second ability of the ultimate (X): percent of the target's life bar, cooldown, the one after an empty swing. */
    public float srU2DamagePercent = 25f;
    public int srU2CooldownTicks = 400;
    public int srU2MissCooldownTicks = 40;
    /** 0.80: the third ability of the ultimate (C): the dark room and the star: % of the target's life bar, cooldown, after
     *  an empty swing. */
    public float srU3DamagePercent = 60f;
    public int srU3CooldownTicks = 400;
    public int srU3MissCooldownTicks = 40;
    /** 0.79: the fourth ability of the ultimate (G): the spheres, red, bigger and more of them: % of the target's life bar
     *  for EACH (0.140), nine from the ground and twenty from the air. */
    public float srU4OrbPercent = 5f;
    /** 0.141: the most one use of it may take from the same target (% of its life bar). */
    public float srU4MaxPercent = 60f;
    public int srU4CooldownTicks = 400;
    public int dashInvulnerableTicks = 0;
    public int dashAttackCancelTick = 3;

    // block
    public float blockConeDegrees = 120f;
    public int guardMax = 6;
    public float guardRegenPerSecond = 1.5f;
    public int guardBreakStunTicks = 30;
    public int guardBreakBlockCooldown = 40;
    public int blockStaggerTicks = 4;
    public float blockChipDamage = 0.0f;
    public boolean blockVanillaDamage = true;

    // movement penalties
    public float blockingSpeedPenalty = 0.65f;
    public float stunSpeedPenalty = 0.85f;
    public float attackSpeedPenalty = 0.45f;

    public static CombatConfig get() {
        return active;
    }

    public static void applyServerConfig(CombatConfig cfg) {
        active = cfg;
    }

    public static void restoreLocal() {
        active = local;
    }

    public static void load() {
        Path path = FMLPaths.CONFIGDIR.get().resolve(BGBlades.MOD_ID + ".json");
        CombatConfig cfg = null;
        if (Files.exists(path)) {
            try (Reader r = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
                cfg = GSON.fromJson(r, CombatConfig.class);
            } catch (Exception e) {
                BGBlades.LOGGER.error("Invalid {}, using defaults", path, e);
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
            BGBlades.LOGGER.warn("Could not write {}", path, e);
        }
        local = cfg;
        active = cfg;
    }

    private static final int CURRENT_VERSION = 25;

    private void sanitize() {
        CombatConfig d = new CombatConfig();
        if (configVersion < 16) {
            // balance: M1 3% of a player's bar each, regeneration 1% a second
            m1Damage = d.m1Damage;
            dashSlashDamage = d.dashSlashDamage;
            healthRegenPercent = d.healthRegenPercent;
        }
        if (configVersion < 23) {
            // 0.140: Akaza's moves hurt less (the user's numbers)
            srS1DamagePercent = d.srS1DamagePercent;
            srS2DamagePercent = d.srS2DamagePercent;
            srS3DamagePercent = d.srS3DamagePercent;
            srU1DamagePercent = d.srU1DamagePercent;
            srU2DamagePercent = d.srU2DamagePercent;
            srU3DamagePercent = d.srU3DamagePercent;
        }
        // 0.196: the purple sphere again after 35 seconds (the user's number)
        if (configVersion < 24) gojoU4CooldownTicks = d.gojoU4CooldownTicks;
        // 0.246: Genos' four abilities: 17, 12, 15, 20 % (the user's numbers)
        if (configVersion < 25) {
            genosS1DamagePercent = d.genosS1DamagePercent;
            genosS1MorePercent = d.genosS1MorePercent;
            genosS2DamagePercent = d.genosS2DamagePercent;
            genosS2FlyPercent = d.genosS2FlyPercent;
            genosS3DamagePercent = d.genosS3DamagePercent;
            genosS4DamagePercent = d.genosS4DamagePercent;
        }
        configVersion = CURRENT_VERSION;
        if (m1Damage == null || m1Damage.length != 4) m1Damage = d.m1Damage;
        dashDurationTicks = Math.max(1, dashDurationTicks);
        dashForwardDurationTicks = Math.max(3, dashForwardDurationTicks);
        dashForwardDistance = Math.max(0.5f, dashForwardDistance);
        guardMax = Math.max(1, guardMax);
        lagCompensationMaxTicks = Math.max(0, Math.min(10, lagCompensationMaxTicks));
        blockConeDegrees = Math.max(10f, Math.min(360f, blockConeDegrees));
    }

    public void write(FriendlyByteBuf buf) {
        buf.writeUtf(GSON.toJson(this));
    }

    public static CombatConfig read(FriendlyByteBuf buf) {
        CombatConfig cfg = GSON.fromJson(buf.readUtf(), CombatConfig.class);
        if (cfg == null) cfg = new CombatConfig();
        cfg.sanitize();
        return cfg;
    }
}
