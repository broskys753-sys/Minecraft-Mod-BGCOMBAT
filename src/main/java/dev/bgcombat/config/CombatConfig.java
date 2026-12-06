package dev.bgcombat.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import dev.bgcombat.BGCombat;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.fml.loading.FMLPaths;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * All tunable combat values, stored in config/bgcombat.json. The SERVER's copy is authoritative and is sent
 * to clients on login so their prediction uses the same timings. Times in ticks (20 = 1 s).
 */
public final class CombatConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static CombatConfig active = new CombatConfig();
    private static CombatConfig local = active;

    // ---------------------------------------------------------------- ability 1: Explosive Punch
    /** Cooldown of the Explosive Punch (ticks, 20 = 1 s). */
    public int explosivePunchCooldownTicks = 200;
    /** Frame data: the fist lands on tick 10 of the animation (0.5 s). */
    public int explosivePunchStartup = 10;
    public int explosivePunchActive = 3;
    public int explosivePunchRecovery = 14;
    public float explosivePunchDamage = 10.0f;
    public float explosivePunchHitboxScale = 1.7f;
    /** Launch: about this many blocks forward, at this speed (blocks per tick), with this initial lift. */
    public float explosivePunchLaunchDistance = 14.0f;
    public float explosivePunchLaunchSpeed = 1.2f;
    public float explosivePunchLaunchLift = 0.36f;
    /** Ticks on the ground after landing (fall + lying + getting up: Epic Fight's knockdown lasts ~2.3 s). */
    public int explosivePunchGroundTicks = 40;
    /** Walls on the way of the launched target break (false = the target always stops against them). */
    public boolean explosivePunchBreaksWalls = true;
    /** Only blocks with hardness up to this break (stone 1.5, deepslate 3, iron block 5; obsidian 50 never). */
    public float wallBreakMaxHardness = 10.0f;
    /** Blocks broken in one impact at most, and walls broken in one launch at most. */
    public int wallBreakMaxBlocksPerImpact = 16;
    public int wallBreakMaxImpacts = 4;
    /** Broken blocks drop as items (like being mined). */
    public boolean wallBreakDropsItems = true;
    /** Speed kept after breaking through a wall (the launch stops below 0.35 blocks per tick). */
    public float wallBreakSpeedKept = 0.8f;
    /** Extra damage when the target is slammed against a wall it cannot break. */
    public float wallSlamDamage = 3.0f;

    /** The blast of the punch also hits everybody else around the fist (radius in blocks): damage, pushed away, stunned. */
    public float explosivePunchSplashRadius = 3.5f;
    public float explosivePunchSplashDamage = 4.0f;
    public float explosivePunchSplashKnockback = 0.9f;
    public int explosivePunchSplashStunTicks = 20;
    /** The blast also breaks the blocks in front of the player (3 wide, 3 high from the feet up, this deep), never below. */
    public boolean explosivePunchBlastBreaksBlocks = true;
    public int explosivePunchBlastDepth = 4;
    public int explosivePunchBlastMaxBlocks = 30;
    /** Whoever the launched body crashes into on its way is bowled over too. */
    public float explosivePunchCollateralDamage = 4.0f;

    // ---------------------------------------------------------------- ability 2: Explosive Pursuit & Grab (key X)
    public int pgCooldownTicks = 400;
    /** Cooldown when the big explosion hits nobody (no second press). */
    public int pgMissCooldownTicks = 160;
    /** First press: the explosion behind pushes the player this far (blocks) in this many ticks. */
    public float pgPropelDistance = 8.0f;
    public int pgPropelTicks = 9;
    /** The big explosion: reach (blocks), cone half-angle (deg), damage. */
    public float pgBlastRange = 5.5f;
    public float pgBlastAngle = 50.0f;
    public float pgBlastDamage = 7.0f;
    /** The blasted target is thrown this far (blocks), then hangs stunned in the air this high above the ground. */
    public float pgBlastThrowDistance = 6.0f;
    public float pgBlastThrowSpeed = 1.1f;
    public float pgSuspendHeight = 1.0f;
    /** Ticks after the big explosion in which the second press starts the pursuit (the target hangs meanwhile). */
    public int pgWindowTicks = 50;
    /** Pursuit: speed (blocks/tick), longest flight (ticks), hand-to-foot distance that counts as reached / that
     *  the server still accepts. */
    public float pgPursuitSpeed = 1.5f;
    public int pgPursuitMaxTicks = 16;
    public float pgGrabReach = 1.4f;
    public float pgServerReach = 4.5f;
    /** Speed while spinning (blocks/tick), in any direction the movement keys ask (0.34 = faster than sprinting). */
    public float pgSpinMoveSpeed = 0.34f;
    /** Throw: damage, distance along the look direction, speed, extra upward speed; ground time after landing. */
    public float pgThrowDamage = 6.0f;
    public float pgThrowDistance = 18.0f;
    public float pgThrowSpeed = 1.5f;
    public float pgThrowLift = 0.25f;
    public int pgGroundTicks = 40;

    // ---------------------------------------------------------------- ability 3: Explosive Descent (key C, cinematic)
    public int slamCooldownTicks = 600;
    /** How far the target may be (blocks), in front (within ~30 degrees of the facing). */
    public float slamRange = 14.0f;
    /** The point-blank blast on top of the sphere: damage, how fast and far the body flies. */
    public float slamBurstDamage = 6.0f;
    public float slamBurstSpeed = 1.3f;
    public float slamBurstDistance = 11.0f;
    /** The punch in the face (the player must have reached it) and the final blast. */
    public float slamPunchDamage = 4.0f;
    public float slamPunchReach = 4.5f;
    public float slamDamage = 12.0f;
    public float slamFinalSpeed = 2.0f;
    public float slamFinalDistance = 22.0f;
    /** The final blast also hits everybody near the fist: radius, damage, push. */
    public float slamSplashRadius = 4.0f;
    public float slamSplashDamage = 5.0f;
    public float slamSplashKnockback = 1.2f;
    /** Ground time of the target after the final blast. */
    public int slamGroundTicks = 50;
    /** The attacker's cinematic camera (letterbox, shots, cutscene); false = the normal camera. */
    public boolean slamCinematicCamera = true;

    // ---------------------------------------------------------------- forward dash punch
    /** Running into a target during the forward dash ends the dash with a quick explosive punch that stuns. */
    public boolean dashPunchEnabled = true;
    public float dashPunchDamage = 3.0f;
    /** How long the dash punch stuns (dizzy animation). */
    public int dashPunchStunTicks = 30;
    public int dashPunchStartup = 3;
    public int dashPunchActive = 3;
    public int dashPunchRecovery = 9;
    public float dashPunchHitboxScale = 1.3f;
    /** A target this close in front (blocks) during the forward dash triggers the punch. */
    public float dashPunchTriggerRange = 1.6f;

    /** Bumped when the default frame data changes with new animations: older files get the new M1 timings. */
    public int configVersion = 0;

    // general
    public boolean requireEmptyHand = true;
    /** Epic Fight's own idle / walk / run (true) or the Battlegrounds ones (false). Client-side visual. */
    public boolean useEpicFightLocomotion = true;
    /** Hit reactions, knockback, landing and guard break use Epic Fight's animations. */
    public boolean useEpicFightReactions = true;
    public boolean combatModeDefaultOn = true;

    // M1 (v0.5.0 test combo): right hook with a side lean, left hook, crossed arms into a left roundhouse kick,
    // charged lunging straight with the big explosion (index 0..3). The animations are timed on these defaults: each hit lands on the first tick of
    // its window.
    public int[] m1Startup = {4, 4, 5, 9};
    public int[] m1Active = {2, 2, 3, 3};
    public int[] m1Recovery = {5, 4, 3, 10};
    public float[] m1Damage = {2.0f, 2.0f, 2.5f, 4.0f};
    /** 3rd M1: tick of a second hit (0 = single hit; 8 = the hook + knee of v0.4.4), and its damage. */
    public int m1DoubleSecondHitTick = 0;
    public float m1DoubleSecondDamage = 2.0f;
    public int m1Hitstun = 16;
    public int comboResetTicks = 20;
    public int comboEndlagTicks = 12;
    public float m1StepForward = 0.12f;
    public float m1SmallPush = 0.18f;
    /** 4th M1: the explosion blows the target away (no block is broken). */
    public float blastKnockbackHorizontal = 1.3f;
    public float blastKnockbackVertical = 0.45f;
    public int blastHitstun = 20;
    /** ...and it falls to the ground where it lands, lies there and gets up (Epic Fight knockdown, 2.3 s). */
    public int blastKnockdownTicks = 46;
    /** Jump + 4th M1: front flip heel drop. The target drops where it is hit and stays down (Epic Fight knockdown, 2.3 s). */
    public int airKickStartup = 8;
    public int airKickActive = 3;
    public int airKickRecovery = 10;
    public float airKickDamage = 3.0f;
    public int airKickKnockdownTicks = 46;
    public float airKickSlamSpeed = -1.0f;
    public int knockdownTicks = 16;
    public int airHoverTicks = 10;
    public float hitboxWidth = 1.5f;
    public float hitboxHeight = 1.6f;
    public float hitboxDepth = 2.2f;
    public float finisherHitboxScale = 1.25f;
    public int lagCompensationMaxTicks = 5;

    // dash
    /** Movement time of the side and back dashes. */
    public int dashDurationTicks = 6;
    /** Forward dash: a long sprint of this many blocks over this many ticks, steered by the camera while it lasts. */
    public float dashForwardDistance = 12.0f;
    public int dashForwardDurationTicks = 14;
    public float dashSpeedForward = 1.10f; // unused since v0.4.2 (see dashForwardDistance)
    public float dashSpeedBack = 0.85f;
    public float dashSpeedSide = 0.95f;
    public int dashCooldownForward = 100;
    public int dashCooldownBack = 100;
    public int dashCooldownSide = 30;
    public boolean dashSharedCooldown = false;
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
        Path path = FMLPaths.CONFIGDIR.get().resolve(BGCombat.MOD_ID + ".json");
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

    private static final int CURRENT_VERSION = 18;

    private void sanitize() {
        CombatConfig d = new CombatConfig();
        if (configVersion < CURRENT_VERSION) {
            // new M1 animations: their impact frames only match the new default timings
            m1Startup = d.m1Startup;
            m1Active = d.m1Active;
            m1Recovery = d.m1Recovery;
            m1Damage = d.m1Damage;
            m1DoubleSecondHitTick = d.m1DoubleSecondHitTick;
            m1DoubleSecondDamage = d.m1DoubleSecondDamage;
            airKickStartup = d.airKickStartup;
            airKickActive = d.airKickActive;
            airKickRecovery = d.airKickRecovery;
            if (configVersion < 9) {
                // v0.7: stronger Explosive Punch, longer M1 stun
                m1Hitstun = d.m1Hitstun;
                explosivePunchCooldownTicks = d.explosivePunchCooldownTicks;
                explosivePunchDamage = d.explosivePunchDamage;
                explosivePunchHitboxScale = d.explosivePunchHitboxScale;
                explosivePunchLaunchDistance = d.explosivePunchLaunchDistance;
                explosivePunchLaunchSpeed = d.explosivePunchLaunchSpeed;
                explosivePunchLaunchLift = d.explosivePunchLaunchLift;
                wallBreakMaxBlocksPerImpact = d.wallBreakMaxBlocksPerImpact;
                wallBreakMaxImpacts = d.wallBreakMaxImpacts;
                wallBreakSpeedKept = d.wallBreakSpeedKept;
                wallSlamDamage = d.wallSlamDamage;
            }
            if (configVersion < 6) {
                dashForwardDistance = d.dashForwardDistance;
                dashForwardDurationTicks = d.dashForwardDurationTicks;
            }
            if (configVersion < 5) {
                dashCooldownForward = d.dashCooldownForward;
                dashCooldownBack = d.dashCooldownBack;
            }
            configVersion = CURRENT_VERSION;
        }
        if (m1Startup == null || m1Startup.length != 4) m1Startup = d.m1Startup;
        if (m1Active == null || m1Active.length != 4) m1Active = d.m1Active;
        if (m1Recovery == null || m1Recovery.length != 4) m1Recovery = d.m1Recovery;
        if (m1Damage == null || m1Damage.length != 4) m1Damage = d.m1Damage;
        for (int i = 0; i < 4; i++) {
            m1Startup[i] = Math.max(1, m1Startup[i]);
            m1Active[i] = Math.max(1, m1Active[i]);
            m1Recovery[i] = Math.max(0, m1Recovery[i]);
        }
        airKickStartup = Math.max(1, airKickStartup);
        airKickActive = Math.max(1, airKickActive);
        airKickRecovery = Math.max(0, airKickRecovery);
        airKickKnockdownTicks = Math.max(1, airKickKnockdownTicks);
        dashDurationTicks = Math.max(1, dashDurationTicks);
        dashForwardDurationTicks = Math.max(3, dashForwardDurationTicks);
        dashForwardDistance = Math.max(0.5f, dashForwardDistance);
        guardMax = Math.max(1, guardMax);
        dashPunchStartup = Math.max(1, dashPunchStartup);
        dashPunchActive = Math.max(1, dashPunchActive);
        dashPunchRecovery = Math.max(0, dashPunchRecovery);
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
