package dev.bgblades.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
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

    // ---------------------------------------------------------------- the blade demon (key V)
    /** Ticks of the transformation (the blades burst out); nothing else can be done meanwhile. */
    public int transformTicks = 30;
    /** Ticks for the blades to sink back in. */
    public int retractTicks = 26;

    /** Bumped when the default frame data changes with new animations: older files get the new M1 timings. */
    public int configVersion = 0;

    // general
    public boolean requireEmptyHand = true;
    /** Epic Fight's own idle / walk / run (true) or the Battlegrounds ones (false). Client-side visual. */
    public boolean useEpicFightLocomotion = true;
    /** Hit reactions, knockback, landing and guard break use Epic Fight's animations. */
    public boolean useEpicFightReactions = true;
    public boolean combatModeDefaultOn = false;

    // M1 (blade demon): right blade slash, left blade slash, cross slash (two cuts: t5 and t8), execution slash
    // (index 0..3). The animations are timed on these defaults: each cut lands on the first tick of its window.
    // The windows open one tick after the blade reaches the target in the clip: Epic Fight's cross-fade into the
    // clip and the forearm lagging behind the shoulder put the visible impact there.
    public int[] m1Startup = {5, 5, 6, 12};
    public int[] m1Active = {3, 3, 2, 4};
    public int[] m1Recovery = {4, 4, 5, 12};
    public float[] m1Damage = {0.6f, 0.6f, 0.3f, 0.6f};
    /** 3rd M1 (cross slash): tick of the second cut (the left blade) and its damage (0 = single hit). */
    public int m1DoubleSecondHitTick = 9;
    public float m1DoubleSecondDamage = 0.3f;
    public int m1Hitstun = 16;
    public int comboResetTicks = 20;
    public int comboEndlagTicks = 12;
    public float m1StepForward = 0.12f;
    public float m1SmallPush = 0.18f;
    /** 4th M1 (execution slash): the target is thrown several blocks away, out of control. */
    public float blastKnockbackHorizontal = 1.45f;
    public float blastKnockbackVertical = 0.45f;
    public int blastHitstun = 20;
    /** ...and it falls to the ground where it lands, lies there and gets up (Epic Fight knockdown, 2.3 s). */
    public int blastKnockdownTicks = 46;
    /** Jump + 4th M1: front flip heel drop. The target drops where it is hit and stays down (Epic Fight knockdown, 2.3 s). */
    public int airKickStartup = 9;
    public int airKickActive = 3;
    public int airKickRecovery = 9;
    public float airKickDamage = 0.6f;
    public int airKickKnockdownTicks = 46;
    public float airKickSlamSpeed = -1.0f;
    public int knockdownTicks = 16;
    public int airHoverTicks = 10;
    public float hitboxWidth = 1.5f;
    public float hitboxHeight = 1.6f;
    public float hitboxDepth = 2.6f;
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
    /** Chance that a hit cuts the limb it lands on (from the elbow / knee down, or the rest of it if already cut). */
    public float limbCutChance = 0.04f;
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

    // Ability 1 - Impale (Z): thrust with the right blade, the target run through and lifted half a block, held
    // stunned on the blade, then flung off to the right.
    public int impaleCooldownTicks = 240;
    /** Tick of the thrust (the blade reaches the target) and how far it reaches (blocks). */
    public int impaleStartup = 6;
    public float impaleRange = 2.6f;
    public float impaleDamage = 2.0f;
    /** Held on the blade: how long, how high it is lifted, how far in front of the attacker. */
    public int impaleHoldTicks = 40;
    public float impaleLift = 0.5f;
    public float impaleHoldDistance = 1.35f;
    /** Bleeding while it hangs there. */
    public float impaleBleedDamage = 0.25f;
    public int impaleBleedInterval = 10;
    /** The throw: tick the target leaves the blade, length of the throw, damage and speed (to the right). */
    public int impaleThrowRelease = 5;
    public int impaleThrowTicks = 16;
    public float impaleThrowDamage = 1.5f;
    public float impaleThrowHorizontal = 1.25f;
    public float impaleThrowVertical = 0.45f;
    /** Missed thrust: recovery ticks. Blocked: guard lost. */
    public int impaleMissRecovery = 10;
    public float impaleGuardDamage = 40f;
    /**
     * The final: when the whole impale would kill the target, it hangs only this long, the left blade goes in
     * (impale_final), and at impaleFinalTear the arms fling apart and tear it in two; the move ends at
     * impaleFinalTicks.
     */
    public boolean impaleFinalEnabled = true;
    public int impaleFinalHoldTicks = 10;
    public int impaleFinalTear = 10;
    public int impaleFinalTicks = 28;

    /**
     * Ability 2 - Tendrils (key X): black filaments shot out of both forearms along the look, tendrilSpeed blocks a
     * tick, up to tendrilRange. A body they reach is pierced (tendrilDamage) and stunned; if it is nearer than the
     * range it is pushed out to it (tendrilPushSpeed blocks a tick); held there tendrilHoldTicks; then the attacker
     * turns round and swings it over its head, along a half circle of radius tendrilRange round itself, in
     * tendrilSlamTicks, and slams it into the ground in front of it (tendrilSlamDamage, knocked down).
     */
    public int tendrilCooldownTicks = 300;
    public int tendrilStartup = 5;
    public double tendrilRange = 10.0;
    public double tendrilSpeed = 2.2;
    public float tendrilDamage = 3.0f;
    public double tendrilPushSpeed = 1.3;
    public int tendrilHoldTicks = 15;
    public int tendrilSlamTicks = 16;
    public float tendrilSlamDamage = 8.0f;
    public int tendrilKnockdownTicks = 40;
    public int tendrilRetractTicks = 8;
    public int tendrilRecovery = 6;
    public float tendrilGuardDamage = 30f;
    /** A wall or a building in the way of the swing is smashed through (blocks up to that hardness; obsidian is 50). */
    public boolean tendrilBreakBlocks = true;
    public float tendrilBreakMaxHardness = 10f;
    public int tendrilBreakBudget = 60;
    /**
     * The tendrils' final: when the move would kill (tendrilDamage + tendrilSlamDamage >= its health), after the
     * pierce (tendrilFinalStun ticks) the arms are jerked back pulling the body in (tendrilYankTicks), then a
     * kick in slow motion seen from a camera on the right (tendrilKickTicks long, the foot lands at
     * tendrilKickContact): the filaments rip its arms off, one each way, and it is sent flying, dead when it lands.
     * tendrilFinalSlow is how slow the slow motion is (0.25 = four times slower).
     */
    public boolean tendrilFinalEnabled = true;

    /**
     * Ability 3 - impale rush (key C, the blade demon): the stance (rushStanceTicks), then a rush along the look for
     * rushRunTicks (5 s) at rushSpeed blocks a tick, leaving a black trail. The forehead blade that runs into a body
     * within rushReach catches it (rushCatchDamage, rushCatchStun ticks of stun): it stays on the blade, held
     * rushHoldForward ahead of the face, hurt rushHoldDamage every rushHoldEvery ticks, until the rush ends. Then
     * the head is whipped (rushShakeTicks) and the body is thrown forward (rushThrowDamage).
     */
    public int rushCooldownTicks = 240;
    public int rushStanceTicks = 8;
    public int rushRunTicks = 100;
    public double rushSpeed = 0.9;
    public double rushReach = 1.6;
    public float rushCatchDamage = 1.0f;
    public int rushCatchStun = 6;
    public double rushHoldForward = 1.5;
    public double rushHoldLift = 0.35;
    public float rushHoldDamage = 0.3f;
    public int rushHoldEvery = 20;
    public int rushShakeTicks = 12;
    public int rushThrowTick = 5;
    public float rushThrowDamage = 0.5f;
    public double rushThrowForward = 1.0;
    public double rushThrowUp = 0.4;
    /**
     * The final, when the rush would kill: thrown rushFinalThrowForward, the left blade drawn in (rushFinalSheatheTicks),
     * the dash to the body at rushFinalDashSpeed blocks a tick (grabbed within rushFinalGrabReach, or after
     * rushFinalDashMax ticks), held up by the throat rushFinalHoldForward ahead and rushFinalHoldLift up for
     * rushFinalHoldTicks, the rising cut (through it at rushFinalCutTick of rushFinalSlashTicks), the blade out again.
     */
    public boolean rushFinalEnabled = true;
    public double rushFinalThrowForward = 0.75;
    public int rushFinalSheatheTicks = 8;
    public double rushFinalDashSpeed = 1.6;
    public double rushFinalGrabReach = 1.7;
    public int rushFinalDashMax = 12;
    public double rushFinalHoldForward = 0.95;
    public double rushFinalHoldLift = 0.5;
    public int rushFinalHoldTicks = 14;
    public int rushFinalCutTick = 5;
    public int rushFinalSlashTicks = 18;
    public int rushFinalRearmTicks = 16;

    /**
     * Ability 4 - counter attack: cooldown; the right blade drawn in (counterSheatheTicks); a blow within
     * counterWindowTicks of the press from up to counterMaxRange away is countered: the attacker held by the face
     * counterHoldForward ahead, counterHoldRight to the right, counterHoldLift up for counterHoldTicks, then the
     * blade out (counterBurstTick of counterBurstTicks) and the throw; nobody struck: the blade back (counterRearmTicks).
     */
    public int counterCooldownTicks = 240;
    public int counterSheatheTicks = 8;
    public int counterWindowTicks = 25;
    public double counterMaxRange = 16.0;
    public double counterHoldForward = 0.7;
    public double counterHoldRight = 0.22;
    public double counterHoldLift = 0.5;
    public int counterHoldTicks = 34;
    public float counterGrabDamage = 1.0f;
    public int counterBurstTick = 4;
    public int counterBurstTicks = 16;
    public float counterBurstDamage = 7.0f;
    public double counterPushForward = 1.9;
    public double counterPushUp = 0.45;
    public int counterRearmTicks = 14;
    /**
     * The counter's final, when the burst would kill: a cinematic for the one who countered (a white flash, a low
     * shot from the left, close on both faces, close on the held face, the blade bursting out through the skull in
     * slow motion seen as an x-ray), the head flies off at counterFinalCutTick after the grab and the body drops;
     * counterFinalEndTicks more to finish.
     */
    public boolean counterFinalEnabled = true;
    public int counterFinalCutTick = 84;
    public int counterFinalEndTicks = 30;

    /**
     * Ability 1 - shadow slash: cooldown; the stance held at least slashMinAimTicks (at most slashMaxAimTicks, then
     * it goes by itself); the dash at slashDashSpeed blocks a tick for slashDashTicks, cutting the first body within
     * slashReach ahead; set down slashDashBehind blocks behind it; it is stunned slashStunTicks and hurt slashDamage;
     * slashAfterTicks of the arm held out.
     */
    public int slashCooldownTicks = 160;
    public int slashMinAimTicks = 6;
    public int slashMaxAimTicks = 200;
    public double slashDashSpeed = 2.4;
    public int slashDashTicks = 8;
    public double slashReach = 1.4;
    public double slashDashBehind = 5.0;
    public int slashStunTicks = 40;
    public float slashDamage = 2.0f;
    public int slashAfterTicks = 30;
    /** The final (the cut would kill): the film for slashFinalCutTick ticks, then the body falls in two. */
    public boolean slashFinal = true;
    public int slashFinalCutTick = 62;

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

    /**
     * Ability 2 - sky skewer: cooldown; the kick (skyKickTicks, landing at skyKickHitTick on the nearest body within
     * skyKickRange in front); up skyBlocksUp in skyLaunchTicks, hanging skyHangTicks; the leap (reach skyReach, at most
     * skyLeapMaxTicks, at skyLeapSpeed blocks a tick); up skyRiseBlocks more in skyRiseTicks on the blade (skyHoldForward
     * ahead, skyHoldRight to the right, skyHoldLift up of him); the spin (a turn every skySpinTurnTicks, for skySpinTicks,
     * skySpinDamage every skySpinHurtEvery); flung skyThrowForward ahead and skyThrowDown down a tick; the slam.
     */
    public int skyCooldownTicks = 300;
    public int skyKickTicks = 16;
    public int skyKickHitTick = 7;
    public double skyKickRange = 3.0;
    public float skyKickDamage = 1.0f;
    public double skyBlocksUp = 10.0;
    public int skyLaunchTicks = 14;
    public int skyHangTicks = 14;
    public double skyReach = 2.4;
    /** After the kick lands: into position at skyReadyTick, the leap at skyLeapDelay (0.40 s of the pose). */
    public int skyReadyTick = 2;
    public int skyLeapDelay = 11;
    public int skyLeapMaxTicks = 14;
    public double skyLeapSpeed = 1.6;
    /** The final (the slam would kill): filaments haul it back up skyFinalPullDelay ticks after the throw. */
    public boolean skyFinal = true;
    public int skyFinalPullDelay = 3;
    public int skyFinalPullTicks = 8;
    /** The film's slow motion: the knees drawn up over skyFinalChargeTicks, the feet going in over skyFinalContactTicks. */
    public int skyFinalChargeTicks = 22;
    public int skyFinalContactTicks = 8;
    public double skyFinalStompSpeed = 3.6;
    public float skySkewerDamage = 1.0f;
    public double skyRiseBlocks = 5.0;
    public int skyRiseTicks = 8;
    public double skyHoldForward = 1.35;
    public double skyHoldRight = 0.3;
    public double skyHoldLift = 0.3;
    public int skySpinTicks = 40;
    public float skySpinTurnTicks = 4f;
    public int skySpinHurtEvery = 10;
    public float skySpinDamage = 0.25f;
    public double skyThrowForward = 1.0;
    public double skyThrowDown = 2.4;
    public float skySlamDamage = 1.0f;
    public int skyLandTicks = 10;

    /** The effects made with Photon (bloom flashes, shockwaves, impacts, sparks, blood); false: the old particles. */
    public boolean photonFx = true;

    // Malakor ability 1 - the eye gouge (key Z): the slanted cut, teleport behind and the flat cut, teleport onto its
    // shoulders, kama in its eyes, a half turn, thrown over backward together; it bounces off the ground
    public int mkS1CooldownTicks = 300;
    /** Malakor's ability 2 - the storm of cuts: the wind-up (back arched), how long the storm lasts, its reach
     *  (a ball round him), a cut every mkStormHitEvery ticks for whoever is inside, then the push out and how long
     *  they stay down. */
    public int mkStormWindup = 5;
    public int mkStormTicks = 60;
    public double mkStormRadius = 3.0;
    public int mkStormHitEvery = 5;
    public float mkStormDamage = 0.6f;
    public double mkStormPushAway = 0.85;
    public double mkStormPushUp = 0.32;
    public int mkStormDownTicks = 60;
    public int mkStormCooldownTicks = 320;

    /** Malakor's ability 3 - the reaping: the first cut (in front), the big cut at the end of the slow turn (all
     *  round), the spin (a hit every mkReaperSpinHitEvery ticks to all round within mkReaperSpinRadius, dragged along
     *  as he advances mkReaperAdvance blocks a tick), the stab into the ground (all round within mkReaperStabRadius,
     *  thrown out ~6 blocks and down). */
    public float mkReaperCut1Damage = 2.5f;
    public float mkReaperCut2Damage = 3.0f;
    public float mkReaperSpinDamage = 3.2f;
    public float mkReaperStabDamage = 4.0f;
    public double mkReaperReach = 3.3;
    public double mkReaperSpinRadius = 2.8;
    public int mkReaperSpinHitEvery = 4;
    public double mkReaperAdvance = 0.11;
    public double mkReaperStabRadius = 3.4;
    public double mkReaperPushAway = 0.8;
    public double mkReaperPushUp = 0.34;
    public int mkReaperDownTicks = 50;
    public int mkReaperCooldownTicks = 360;

    /** Malakor's ability 4 - the counter: the cuts in the air (3), the blast, the throw (blocks a tick, up). */
    public float mkCounterCutDamage = 2.0f;
    public float mkCounterBlastDamage = 4.0f;
    public double mkCounterLift = 2.2;
    public double mkCounterThrow = 0.95;
    public double mkCounterThrowUp = 0.25;
    /** The counter remade (0.36): how high the one who struck is thrown when the cut opens on it (over him). */
    public double mkCounterBoomUp = 0.7;
    /** The counter (0.37): each of the quick cuts that run through it after the hit-lag (the last one is mkCounterBlastDamage). */
    public double mkCounterSeqDamage = 1.0;
    /** The counter (0.38): how long the one countered stays stunned after it (ticks). */
    public int mkCounterAfterStun = 30;
    public int mkCounterDownTicks = 50;
    public int mkCounterCooldownTicks = 300;
    /** The first cut: reach (blocks) and how wide the front (dot of the look). */
    public double mkS1Reach = 3.4;
    public double mkS1AimDot = 0.35;
    /** Each cut pushes it this far (blocks), over mkS1PushTicks. */
    public double mkS1Push = 2.5;
    public int mkS1PushTicks = 5;
    /** Ticks between a cut landing and the teleport after it. */
    public int mkS1TeleportAfter = 7;
    /** Behind it, this far from it (blocks). */
    public double mkS1BehindDistance = 1.3;
    /** Missed: the recovery, and the cooldown is cut to a third. */
    public int mkS1MissTicks = 10;
    /** Damage (a player has 20): cuts, the gouge, the fall. 3.0 in all = 15 %. */
    public float mkS1Cut1Damage = 0.6f;
    public float mkS1Cut2Damage = 0.6f;
    public float mkS1GougeDamage = 0.4f;
    public float mkS1SlamDamage = 1.4f;
    /** The bounce off the ground (blocks/tick away, up). */
    public double mkS1BounceAway = 0.34;
    public double mkS1BounceUp = 0.42;
    /** 0.39: the kick from behind that ends the move (it goes down about 4 blocks away). */
    public float mkS1KickDamage = 1.8f;
    public double mkS1KickPush = 0.78;
    public double mkS1KickUp = 0.3;
    /** 0.39: the final's kick sends it rolling this far (blocks). */
    public double mkS1RollDistance = 2.0;

    // ability 2 - the black whirl (key X): one turn on the spot, both blades flung out: everything around is cut,
    // hurt and blown away, darkness all round
    public int spinCooldownTicks = 280;
    /** The blow lands this many ticks into the turn; the whole move lasts spinTicks (shared with the clip). */
    public int spinHitTick = 22;
    public int spinTicks = 40;
    /** Reach (blocks), damage (a player has 20: 3 = 15 %), blown away / up. */
    public double spinRadius = 5.0;
    public float spinDamage = 3.0f;
    public double spinPushAway = 1.25;
    public double spinPushUp = 0.45;

    // ability 3 - the dark leap (key C): a high jump ahead, the blow charged in the air, both blades slammed into the
    // ground where he lands: the ground breaks, what is around is thrown up
    public int leapCooldownTicks = 300;
    /** The crouch before the jump; the jump itself (shared with the clips, anims_leap.py). */
    public int leapCrouchTicks = 5;
    public int leapAirTicks = 24;
    /** How far ahead and how high the jump goes (blocks). */
    public double leapDistance = 10.0;
    public double leapHeight = 10.0;
    /** Where he lands: radius (blocks), damage (a player has 20: 3 = 15 %), thrown up / away. */
    public double leapImpactRadius = 4.2;
    public float leapImpactDamage = 3.0f;
    public double leapImpactUp = 1.05;
    public double leapImpactAway = 0.35;
    /** The slam, then up again. */
    public int leapSlamTicks = 16;

    // ability 4 - the dark wings (key G): sprout, the beat that throws him up, free flight, the dive (G again)
    public int wingsCooldownTicks = 360;
    /** Ticks of the sprouting, of the pose before the beat, of the rise. Shared with the clips (anims_wings.py). */
    public int wingsSproutTicks = 16;
    public int wingsPoseTicks = 6;
    public int wingsLaunchTicks = 10;
    /** How high the beat throws him (blocks). */
    public double wingsRise = 15.0;
    /** Longest flight (ticks): then he dives by himself. */
    public int wingsMaxFlyTicks = 300;
    /** Flying speed in the air (vanilla's creative flight is 0.05). */
    public float wingsFlySpeed = 0.075f;
    /** The dive: blocks/tick, and the longest it can last. */
    public double wingsDiveSpeed = 2.4;
    public int wingsDiveMaxTicks = 60;
    /** Where it hits the ground: radius (blocks), damage (a player has 20: 3 = 15 %), thrown up / away. */
    public double wingsImpactRadius = 4.5;
    public float wingsImpactDamage = 3.0f;
    public double wingsImpactUp = 0.65;
    public double wingsImpactAway = 0.9;
    /** The landing, then the wings fold away. */
    public int wingsLandTicks = 16;

    // ability 4 - blade flurry (kept, no key starts it any more)
    public int flurryCooldownTicks = 300;
    /** The filaments go out at this tick of fl_shoot, this fast (blocks a tick), this far, this close to the aim. */
    public int flurryShootTick = 3;
    public double flurryShootSpeed = 2.5;
    public double flurryRange = 12.0;
    public double flurryAimDot = 0.8;
    public int flurryMissTicks = 10;
    /** Hauled in over this many ticks, to this far in front of him. */
    public int flurryPullTicks = 6;
    public double flurryHoldForward = 1.6;
    public float flurryLatchDamage = 0.3f;
    /** Each of the six cuts. */
    public float flurryCutDamage = 0.3f;
    /** The rising cut (a kill splits it in two), at this tick of fl_finish; it throws it up and away. */
    public float flurryFinishDamage = 0.9f;
    public int flurryFinishHitTick = 6;
    public double flurryLaunchUp = 1.1;
    public double flurryLaunchBack = 0.9;

    // ability 4 (old) - garden of blades (no key starts it now)
    public int forestCooldownTicks = 360;
    /** The blades go into the ground at this tick of forest_plunge. */
    public int forestPlungeHitTick = 8;
    /** The ring of cracks reaches out this far (blocks) over forestSpreadTicks; what it passes under is run through. */
    public double forestRadius = 8.0;
    public int forestSpreadTicks = 10;
    /** Held up on the blades this long after the ring is out, then he rips them out. */
    public int forestHoldTicks = 30;
    public double forestLift = 1.6;
    public float forestImpaleDamage = 5.0f;
    /** Every half second while on the blades. */
    public float forestBleedDamage = 1.0f;
    /** The rip; a body it would kill is torn in two. */
    public float forestRipDamage = 5.0f;
    public int forestRipHitTick = 3;
    public int forestRipTicks = 12;
    public int forestKnockdownTicks = 30;

    // ------------------------------------------------------------------ Malakor (poison kama)
    /** The transformation: 0.9 s pulling the kama off the back + 1.5 s spinning them while the poison runs over. */
    public int mkTransformTicks = 38;
    public int mkSheatheTicks = 24;
    /** Kryos (0.41): the transformation (kr_transform) and the cleavers shattered (kr_sheathe). */
    public int krTransformTicks = 22;
    public int krSheatheTicks = 16;
    /** Seiran: into his stance / out of it (ticks; the clips sr_transform / sr_sheathe). */
    public int srTransformTicks = 18;
    public int srSheatheTicks = 12;
    /** Seiran's ability 1 - the barrage: % of the target's life bar for all of it, cooldowns (ticks), the kick's throw. */
    public float srS1DamagePercent = 25f;
    public int srS1CooldownTicks = 240;
    public int srS1MissCooldownTicks = 60;
    public double srS1KickPush = 1.6;
    public double srS1KickUp = 0.42;
    /** 0.63: ability 2 (X), the 0.59 barrage. */
    public float srS2DamagePercent = 25f;
    public int srS2CooldownTicks = 300;
    public int srS2MissCooldownTicks = 60;
    public double srS2KickPush = 1.6;
    public double srS2KickUp = 0.42;
    /** The 4 kama M1s: each cut lands one tick after the kama reaches its target in the animation. */
    public int[] mkM1Startup = {5, 5, 4, 6};
    public int[] mkM1Active = {2, 2, 2, 3};
    public int[] mkM1Recovery = {6, 6, 6, 10};
    public float[] mkM1Damage = {2.5f, 2.5f, 3.0f, 4.0f};
    /** 0.40: Malakor's damage as a percentage of the target's whole life bar (max health). Each M1 (also the flying
     *  kick in the air); each move in all (its parts keep the proportions of the mk* damages above). */
    public float mkM1DamagePercent = 3f;
    public float mkS1DamagePercent = 20f;
    public float mkS2DamagePercent = 12f;
    public float mkS3DamagePercent = 15f;
    public float mkS4DamagePercent = 15f;
    /** Every Malakor cut that lands poisons: Poison I for this long (ticks). */
    public int mkPoisonTicks = 50;
    public int mkPoisonAmplifier = 0;
    /** The forward dash turns into the X cut after this many ticks (or as soon as it reaches somebody). */
    public int mkDashCutAt = 9;
    public int mkDashXStartup = 4;
    public int mkDashXActive = 3;
    public int mkDashXRecovery = 5;
    public float mkDashXDamage = 4.0f;
    public float mkDashXHitboxScale = 1.5f;
    public int tendrilFinalStun = 4;
    public int tendrilYankTicks = 7;
    public int tendrilKickTicks = 31;
    public int tendrilKickContact = 7;
    public float tendrilFinalSlow = 0.25f;
    public double tendrilKickHorizontal = 1.3;
    public double tendrilKickVertical = 0.35;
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

    private static final int CURRENT_VERSION = 22;

    private void sanitize() {
        CombatConfig d = new CombatConfig();
        if (configVersion < 22) {
            // the counter remade: the one who struck is held lower, within reach of his cuts from the ground
            mkCounterLift = d.mkCounterLift;
        }
        if (configVersion < 21) {
            // the reaping's spin is now short (2 hits instead of 8): each hit does what four did
            mkReaperSpinDamage = d.mkReaperSpinDamage;
        }
        if (configVersion < 20) {
            // the black whirl remade: the charge, the turning faster and faster, the blow at 1.1 s
            spinHitTick = d.spinHitTick;
            spinTicks = d.spinTicks;
        }
        if (configVersion < 19) {
            // the black whirl: charged 0.2 s, then the turn and the blow
            spinHitTick = d.spinHitTick;
        }
        if (configVersion < 18) {
            // Malakor's transformation: the grab in 0.4 s (was 0.9 s), the spin as long as before
            mkTransformTicks = d.mkTransformTicks;
        }
        if (configVersion < 17) {
            // totals on a player's bar: shadow slash 10 %, sky skewer 20 %, impale rush 15 % at most, blade flurry 15 %
            slashDamage = d.slashDamage;
            skyKickDamage = d.skyKickDamage;
            skySkewerDamage = d.skySkewerDamage;
            skySpinDamage = d.skySpinDamage;
            skySlamDamage = d.skySlamDamage;
            rushCatchDamage = d.rushCatchDamage;
            rushHoldDamage = d.rushHoldDamage;
            rushThrowDamage = d.rushThrowDamage;
            flurryLatchDamage = d.flurryLatchDamage;
            flurryCutDamage = d.flurryCutDamage;
            flurryFinishDamage = d.flurryFinishDamage;
        }
        if (configVersion < 16) {
            // balance: M1 3% of a player's bar each, regeneration 1% a second, every Blades move about half as strong
            m1Damage = d.m1Damage;
            m1DoubleSecondDamage = d.m1DoubleSecondDamage;
            airKickDamage = d.airKickDamage;
            dashSlashDamage = d.dashSlashDamage;
            healthRegenPercent = d.healthRegenPercent;
            slashDamage = d.slashDamage;
            skyKickDamage = d.skyKickDamage;
            skySkewerDamage = d.skySkewerDamage;
            skySpinDamage = d.skySpinDamage;
            skySlamDamage = d.skySlamDamage;
            rushCatchDamage = d.rushCatchDamage;
            rushHoldDamage = d.rushHoldDamage;
            rushThrowDamage = d.rushThrowDamage;
            impaleDamage = d.impaleDamage;
            impaleBleedDamage = d.impaleBleedDamage;
            impaleThrowDamage = d.impaleThrowDamage;
            flurryLatchDamage = d.flurryLatchDamage;
            flurryCutDamage = d.flurryCutDamage;
            flurryFinishDamage = d.flurryFinishDamage;
        }
        if (configVersion < 15) {
            // the final's film: the charge in slow motion
            skyFinalChargeTicks = d.skyFinalChargeTicks;
        }
        if (configVersion < 14) {
            // sky skewer: a pose and 0.40 s after the kick, then the leap at a normal speed
            skyLeapDelay = d.skyLeapDelay;
            skyLeapMaxTicks = d.skyLeapMaxTicks;
            skyLeapSpeed = d.skyLeapSpeed;
        }
        if (configVersion < 13) {
            // sky skewer: the leap almost at once after the kick, and fast
            skyLeapDelay = d.skyLeapDelay;
            skyLeapMaxTicks = d.skyLeapMaxTicks;
            skyLeapSpeed = d.skyLeapSpeed;
        }
        if (configVersion < 12) {
            // sky skewer: a longer hang at the top, the stance before the leap
            skyHangTicks = d.skyHangTicks;
        }
        if (configVersion < 10) {
            // the counter final's slow motion is longer
            counterFinalCutTick = d.counterFinalCutTick;
        }
        if (configVersion < 9) {
            // the counter holds the body up by the face longer before the throw
            counterHoldTicks = d.counterHoldTicks;
        }
        if (configVersion < 8) {
            // the rush's body held lower and further out: the forehead blade points ahead in the goring sprint
            rushHoldForward = d.rushHoldForward;
            rushHoldLift = d.rushHoldLift;
        }
        if (configVersion < 4) {
            // a faster kick in the tendrils' final: the foot lands earlier in the animation
            tendrilKickTicks = d.tendrilKickTicks;
            tendrilKickContact = d.tendrilKickContact;
        }
        if (configVersion < 3) {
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
            retractTicks = d.retractTicks; // the sheathing animation
        }
        configVersion = CURRENT_VERSION;
        if (mkM1Startup == null || mkM1Startup.length != 4) mkM1Startup = d.mkM1Startup;
        if (mkM1Active == null || mkM1Active.length != 4) mkM1Active = d.mkM1Active;
        if (mkM1Recovery == null || mkM1Recovery.length != 4) mkM1Recovery = d.mkM1Recovery;
        if (mkM1Damage == null || mkM1Damage.length != 4) mkM1Damage = d.mkM1Damage;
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
        transformTicks = Math.max(4, transformTicks);
        retractTicks = Math.max(2, retractTicks);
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
