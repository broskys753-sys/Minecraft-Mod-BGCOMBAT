package dev.bgblades.client;

import com.mojang.authlib.GameProfile;
import dev.bgblades.BGBlades;
import dev.bgblades.client.animation.AnimationSystem;
import dev.bgblades.combat.CombatAction;
import net.minecraft.core.BlockPos;
import net.minecraft.client.CameraType;
import net.minecraft.util.Mth;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * DEVELOPMENT ONLY. Runs only when the JVM property {@code bgblades.autotest=true} is set (the CI client run):
 * creates a flat world, spawns a client-side dummy player in Battlegrounds mode, plays every animation on it
 * from fixed camera angles, takes screenshots (run/screenshots) and closes the game. In a normal game this
 * class does nothing.
 */
public final class AutoTest {
    private static final AutoTest INSTANCE = new AutoTest();

    private record Step(int at, Runnable run) {}

    private final List<Step> steps = new ArrayList<>();
    private boolean worldRequested;
    private int ticksInWorld = -1;
    private int stepIndex;
    private RemotePlayer dummy;
    private Vec3 base;
    private int moveTicks;
    private double moveSpeed;
    /** A camera that follows the local player at this world offset (null = none), still sending his position. */
    private Vec3 followOffset;
    private net.minecraft.world.entity.decoration.ArmorStand followCam;

    private AutoTest() {}

    public static void initIfEnabled() {
        if (Boolean.getBoolean("bgblades.autotest")) {
            BGBlades.LOGGER.info("[autotest] enabled");
            MinecraftForge.EVENT_BUS.register(INSTANCE);
        }
    }

    /** =u3, =u1: every sound that is really heard (0.123). */
    @SubscribeEvent(priority = net.minecraftforge.eventbus.api.EventPriority.LOWEST)
    public void onSound(net.minecraftforge.client.event.sound.PlaySoundEvent event) {
        if ((U3_ONLY || U1_ONLY || GOJOULT_ONLY) && event.getSound() != null) BGBlades.LOGGER.info("film heard: {} {}", event.getSound().getLocation(), event.getSound().getSource());
    }

    @SubscribeEvent
    public void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        try {
            if (mc.level == null || mc.player == null) {
                if (!worldRequested && mc.screen instanceof TitleScreen) {
                    worldRequested = true;
                    BGBlades.LOGGER.info("[autotest] creating flat world");
                    mc.createWorldOpenFlows().createFreshLevel("bgautotest",
                            new LevelSettings("bgautotest", GameType.CREATIVE, false, Difficulty.PEACEFUL, true, new GameRules(), WorldDataConfiguration.DEFAULT),
                            new WorldOptions(12345L, false, false),
                            access -> access.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions());
                }
                return;
            }
            if (mc.screen != null && !(mc.screen instanceof dev.bgblades.client.hud.CharacterWheel) && !((MUICHIRO || GENOS) && mc.screen instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen)) mc.setScreen(null);
            ticksInWorld++;
            if (ticksInWorld == 0) {
                buildScript(mc);
                if (SKIN_ONLY || FLAKE_ONLY || ULT_ONLY || SRZ_ONLY || SRMORE_ONLY || SRDMG_ONLY || SRBASE_ONLY || U1_ONLY || U2_ONLY || U3_ONLY || U4_ONLY || G4_ONLY || GOJO_ONLY || GOJOZ_ONLY || GOJOAIR_ONLY || GOJOX_ONLY || GOJOC_ONLY || SWAP_ONLY || GOJOG_ONLY || GOJOULT_ONLY || GOJOVOID || GOJOHEAD || GOJOBLUE || GOJOPURPLE || RULES) onlyAkaza();
                steps.sort(java.util.Comparator.comparingInt(Step::at)); // stable: same-tick steps keep their order
            }
            tickDummyMovement(mc);
            tickFollow(mc);
            while (stepIndex < steps.size() && steps.get(stepIndex).at <= ticksInWorld) {
                steps.get(stepIndex++).run.run();
            }
        } catch (Throwable t) {
            BGBlades.LOGGER.error("[autotest] failure", t);
            mc.stop();
        }
    }

    private void at(int tick, Runnable r) {
        steps.add(new Step(tick, r));
    }

    private int akazaFrom, akazaTo;
    /** =ult: only the ultimate. */
    private static final boolean ULT_ONLY = "ult".equals(System.getenv("BGCOMBAT_AUTOTEST_ONLY"));
    /** =g4: only the spheres (ability 4). */
    private static final boolean G4_ONLY = "g4".equals(System.getenv("BGCOMBAT_AUTOTEST_ONLY"));
    /** =u1: only the first ability of the ultimate. */
    private static final boolean U4_ONLY = "u4".equals(System.getenv("BGCOMBAT_AUTOTEST_ONLY")); // (=u4: the red spheres)
    /** =flake: the snow crystal in the four moves that open it (0.113); BGCOMBAT_AUTOTEST_CASES = only some of them. */
    /** =skin: Akaza's looks (0.114): from every side, fighting, in the inventory, in first person, and off again. */
    /** =skin: how Akaza looks (0.114); =gojoskin: how Gojo does (0.125). */
    private static final boolean GOJOSKIN = "gojoskin".equals(System.getenv("BGCOMBAT_AUTOTEST_ONLY")), IGRIS = "igris".equals(System.getenv("BGCOMBAT_AUTOTEST_ONLY")), MUICHIRO = "muichiro".equals(System.getenv("BGCOMBAT_AUTOTEST_ONLY")), GENOS = "genos".equals(System.getenv("BGCOMBAT_AUTOTEST_ONLY")), SKIN_ONLY = GENOS || IGRIS || MUICHIRO || GOJOSKIN || "skin".equals(System.getenv("BGCOMBAT_AUTOTEST_ONLY"));
    private static final boolean FLAKE_ONLY = "flake".equals(System.getenv("BGCOMBAT_AUTOTEST_ONLY"));
    private static final boolean U3_ONLY = "u3".equals(System.getenv("BGCOMBAT_AUTOTEST_ONLY")); // (=u3: the third)
    private static final boolean U2_ONLY = "u2".equals(System.getenv("BGCOMBAT_AUTOTEST_ONLY")); // (=u2: the second)
    private static final boolean U1_ONLY = "u1".equals(System.getenv("BGCOMBAT_AUTOTEST_ONLY"));
    /** =srz: only his first move (Z), in a minute; =srbase: his M1s, his first three abilities, the dash, seen from the side (0.102). */
    private static final boolean SRZ_ONLY = "srz".equals(System.getenv("BGCOMBAT_AUTOTEST_ONLY"));
    /** =srdmg: what each of his moves takes from a full life bar, and where his fourth M1 leaves the target (0.140). */
    private static final boolean SRDMG_ONLY = "srdmg".equals(System.getenv("BGCOMBAT_AUTOTEST_ONLY"));
    /** =srmore: the key of his first move again at its end (0.142): BGCOMBAT_AUTOTEST_CASES = film,side,first,late,once,struck,wall,kill. */
    private static final boolean SRMORE_ONLY = "srmore".equals(System.getenv("BGCOMBAT_AUTOTEST_ONLY"));
    private static final boolean SRBASE_ONLY = "srbase".equals(System.getenv("BGCOMBAT_AUTOTEST_ONLY"));
    /** =gojo: only Gojo (0.83). */
    private static final boolean GOJO_ONLY = "gojo".equals(System.getenv("BGCOMBAT_AUTOTEST_ONLY"));

    /** =gojoult: only his ultimate (0.131). */
    private static final boolean GOJOPUSH = "gojopush".equals(System.getenv("BGCOMBAT_AUTOTEST_ONLY")), GOJOULT_ONLY = GOJOPUSH || "gojoult".equals(System.getenv("BGCOMBAT_AUTOTEST_ONLY"));
    /** =gojovoid: only the domain of his ultimate (0.146): BGCOMBAT_AUTOTEST_CASES = film,struck,outside,escape. */
    private static final boolean GOJOHEAD = "gojohead".equals(System.getenv("BGCOMBAT_AUTOTEST_ONLY")); // (0.185: his head, wherever he was looking)
    private static final boolean GOJOBLUE = "gojoblue".equals(System.getenv("BGCOMBAT_AUTOTEST_ONLY")); // (0.188: the X of his ultimate)
    private static final boolean GOJOPURPLE = "gojopurple".equals(System.getenv("BGCOMBAT_AUTOTEST_ONLY")); // (0.190: the G of his ultimate)
    private static final boolean GOJOVOID = "gojovoid".equals(System.getenv("BGCOMBAT_AUTOTEST_ONLY"));
    /** =gojog: only his counter (0.92). */
    private static final boolean GOJOG_ONLY = "gojog".equals(System.getenv("BGCOMBAT_AUTOTEST_ONLY"));
    /** =gojoc: only his third ability (0.98). */
    private static final boolean GOJOC_ONLY = "gojoc".equals(System.getenv("BGCOMBAT_AUTOTEST_ONLY"));
    /** =gojox: only his second ability (0.88). */
    private static final boolean GOJOX_LINE = "true".equals(System.getenv("BGCOMBAT_AUTOTEST_LINE"));
    private static final boolean GOJOX_ONLY = "gojox".equals(System.getenv("BGCOMBAT_AUTOTEST_ONLY"));
    /** =gojoz: only his first ability (0.85). */
    private static final boolean GOJOZ_ONLY = "gojoz".equals(System.getenv("BGCOMBAT_AUTOTEST_ONLY"));

    /** BGCOMBAT_AUTOTEST_ONLY=akaza: the set-up, then straight to Akaza's part, then the end. */
    private void onlyAkaza() {
        int end = steps.stream().mapToInt(Step::at).max().orElse(0);
        List<Step> kept = new ArrayList<>();
        for (Step s : steps) {
            if (s.at <= 60) kept.add(s);
            else if (SRZ_ONLY && s.at > akazaFrom + 56 && s.at < akazaFrom + 160) continue; // (his M1s)
            else if (SRZ_ONLY && s.at >= akazaFrom + 160 && s.at < akazaTo) kept.add(new Step(s.at - akazaFrom - 20, s.run));
            else if (s.at >= akazaFrom && s.at < akazaTo) kept.add(new Step(s.at - akazaFrom + 80, s.run));
            else if (s.at == end) kept.add(new Step(akazaTo - akazaFrom + 90, s.run));
        }
        steps.clear();
        steps.addAll(kept);
        steps.add(0, new Step(61, () -> {
            for (String c : new String[]{"difficulty easy", "gamerule doMobLoot false", "kill @e[type=minecraft:item]", "clear @s"})
                Minecraft.getInstance().player.connection.sendCommand(c);
        }));
    }

    private void buildScript(Minecraft mc) {
        base = mc.player.position();
        mc.options.pauseOnLostFocus = false; // (somebody may be using the computer meanwhile)
        int t = 60; // let chunks load
        at(t, () -> {
            mc.player.connection.sendCommand("time set 6000");
            mc.player.connection.sendCommand("gamerule doDaylightCycle false");
            mc.player.connection.sendCommand("gamerule doMobSpawning false"); // no wild slimes in the flat test world
            mc.player.connection.sendCommand("weather clear");
            mc.options.hideGui = true;
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            dummy = new RemotePlayer(mc.level, new GameProfile(UUID.fromString("00000000-0000-4000-8000-00000000b6c0"), "BG"));
            mc.level.addPlayer(-7777, dummy);
            ClientNetworkHandler.setFlags(dummy.getId(), true, false);
            BladeClient.onRemoteTransform(dummy.getId(), true);
            BGBlades.LOGGER.info("[autotest] camera at {}", base);
        });
        t += 20;
        // ---------------------------------------------------------------- Akaza: the stance, the four M1s with their blue strikes
        final Vec3 sr = new Vec3(base.x + 12, base.y, base.z + 20);
        at(t, () -> {
            for (String c : new String[]{"difficulty easy", "gamerule doMobLoot false", "kill @e[type=minecraft:item]", "clear @s"})
                mc.player.connection.sendCommand(c);
        });
        akazaFrom = t;
        at(t, () -> {
            character(mc, "default");
        });
        at(t + 20, () -> {
            mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f 0 0", sr.x, sr.y, sr.z));
            mc.player.connection.sendCommand("effect give @s minecraft:resistance 600 255 true");
            serverRun(mc, server -> dev.bgblades.combat.LimbSystem.forceRestore(server.getPlayerList().getPlayer(mc.player.getUUID())));
            mc.player.connection.sendCommand("kill @e[type=minecraft:husk]");
        });
        at(t + 30, () -> {
            logLocal(mc, "sr character=" + ClientCharacters.of(mc.player) + " transformed=" + ClientCombatController.INSTANCE.isTransformed());
            camAt(mc, sr.add(2.4, 0.9, 3.2), sr.add(0, 1.0, 0));
            character(mc, "akaza");
        });
        for (int k : new int[]{5, 9, 10, 12, 16}) {
            final int kk = k;
            at(t + 30 + k, () -> shot(mc, "sr_tr_t" + kk));
        }
        at(t + 56, () -> {
            mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f 0 0", sr.x, sr.y, sr.z));
            mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "summon minecraft:husk %.3f %.3f %.3f {PersistenceRequired:1b,NoAI:1b,Rotation:[180f,0f],"
                    + "Attributes:[{Name:\"generic.max_health\",Base:200}],Health:200f}", sr.x, sr.y, sr.z + 2.2));
            camAt(mc, sr.add(-4.8, -0.1, 3.0), sr.add(0, 1.2, 3.0)); // from his right, as in the video
        });
        int[] srM1 = {64, 73, 82, 94}; // at the pace of the chain
        at(t + 91, () -> camAt(mc, sr.add(-5.2, -0.1, 5.0), sr.add(0, 1.2, 5.0)));
        int[][] srShots = {{1, 2, 3, 4, 5, 6, 7, 8}, {1, 2, 3, 4, 5, 6, 7, 8}, {1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11}, {1, 2, 3, 4, 5, 6, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20, 21, 23, 25, 28, 32}};
        for (int i = 0; i < 4; i++) {
            final int ii = i + 1;
            at(t + srM1[i], () -> ClientCombatController.INSTANCE.interceptAttack());
            for (int k : srShots[i]) {
                final int kk = k;
                at(t + srM1[i] + k, () -> shot(mc, "sr_m1_" + ii + "_t" + kk));
            }
        }
        for (int kk = 64; kk < 132; kk++) {
            final int k = kk;
            at(t + k, () -> mc.level.getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, mc.player.getBoundingBox().inflate(12))
                    .forEach(h -> logLocal(mc, String.format(java.util.Locale.ROOT, "sr m1 husk k=%d hp=%.1f distance=%.2f player=%.2f", k, h.getHealth(), h.getZ() - mc.player.getZ(), mc.player.getZ() - sr.z))));
        }
        t += 160;
        // ---------------------------------------------------------------- Akaza's ability 1: the barrage
        at(t, () -> {
            mc.player.connection.sendCommand("tp @e[type=minecraft:husk] ~ -40 ~-60"); // (out of the picture, its smoke too)
            mc.player.connection.sendCommand("kill @e[type=minecraft:husk]");
            mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f 0 0", sr.x, sr.y, sr.z));
        });
        at(t + 6, () -> {
            mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "summon minecraft:husk %.3f %.3f %.3f {PersistenceRequired:1b,NoAI:1b,Rotation:[180f,0f],"
                    + "Attributes:[{Name:\"generic.max_health\",Base:200}],Health:200f}", sr.x, sr.y, sr.z + 2.0));
            if ("back".equals(System.getenv("BGCOMBAT_AUTOTEST_VIEW"))) camAt(mc, sr.add(-0.6, 0.9, -4.0), sr.add(0, 1.2, 3.0)); // over his shoulder, as he who plays sees it
            else camAt(mc, sr.add(-4.6, -0.1, 3.0), sr.add(0, 1.2, 3.0)); // from his right, as in the video
        });
        at(t + 14, () -> KeyMapping.click(KeybindManager.ABILITY_1.getKey()));
        if (SRZ_ONLY) { // 0.103: every frame as it is drawn, to see that nothing jumps
            at(t + 14 + 30, () -> frames = 1);
            at(t + 14 + 34, () -> frames = 0);
        }
        for (int k : new int[]{4, 5, 6, 7, 8, 9, 10, 11, 13, 16, 17, 18, 19, 20, 21, 22, 23, 24, 26, 28, 29, 30, 32, 34, 35, 36, 37, 39, 40, 41, 42, 44, 45, 46, 48, 49, 50, 51, 53, 54, 57, 59, 60, 61, 62, 64, 66, 70, 76}) {
            final int kk = k;
            at(t + 14 + k, () -> shot(mc, "sr_s1_t" + kk));
        }
        at(t + 14 + 90, () -> mc.level.getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, mc.player.getBoundingBox().inflate(12))
                .forEach(h -> logLocal(mc, String.format(java.util.Locale.ROOT, "sr s1 husk hp=%.1f pos=%.2f,%.2f,%.2f", h.getHealth(), h.getX(), h.getY(), h.getZ()))));
        at(t + 14 + 115, () -> mc.level.getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, mc.player.getBoundingBox().inflate(16))
                .forEach(h -> logLocal(mc, String.format(java.util.Locale.ROOT, "sr s1 after kick husk hp=%.1f pos=%.2f,%.2f,%.2f", h.getHealth(), h.getX(), h.getY(), h.getZ()))));
        t += 140;
        // ---------------------------------------------------------------- 0.63: Akaza's ability 2 (X): the 0.59 barrage
        at(t, () -> {
            mc.player.connection.sendCommand("kill @e[type=minecraft:husk]");
            mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f 0 0", sr.x, sr.y, sr.z));
        });
        at(t + 6, () -> {
            mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "summon minecraft:husk %.3f %.3f %.3f {PersistenceRequired:1b,NoAI:1b,Rotation:[180f,0f],"
                    + "Attributes:[{Name:\"generic.max_health\",Base:200}],Health:200f}", sr.x, sr.y, sr.z + 2.0));
            camAt(mc, sr.add(-4.4, -0.1, 0.6), sr.add(0, 1.2, 2.2)); // from his right, a little behind, as in the video
        });
        at(t + 14, () -> KeyMapping.click(KeybindManager.ABILITY_2.getKey()));
        for (int kk = 1; kk < 76; kk++) {
            final int k = kk;
            at(t + 14 + k, () -> mc.level.getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, mc.player.getBoundingBox().inflate(16))
                    .forEach(h -> logLocal(mc, String.format(java.util.Locale.ROOT, "sr x husk k=%d hp=%.1f distance=%.2f y=%.2f player=%.2f", k, h.getHealth(), h.getZ() - mc.player.getZ(), h.getY() - sr.y, mc.player.getZ() - sr.z))));
        }
        for (int k : new int[]{16, 17, 18, 19, 20, 22, 24, 26, 28, 30, 33, 36, 38, 40, 42, 44, 45, 46, 47, 48, 49, 50, 52, 54, 57, 60, 62, 64, 67, 70}) {
            final int kk = k;
            at(t + 14 + k, () -> shot(mc, "sr_s2_t" + kk));
        }
        at(t + 14 + 115, () -> mc.level.getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, mc.player.getBoundingBox().inflate(16))
                .forEach(h -> logLocal(mc, String.format(java.util.Locale.ROOT, "sr s2 after kick husk hp=%.1f pos=%.2f,%.2f,%.2f", h.getHealth(), h.getX(), h.getY(), h.getZ()))));
        t += 140;
        // ---------------------------------------------------------------- 0.69: Akaza's ability 3 (C): the circle, the fist
        at(t, () -> {
            mc.player.connection.sendCommand("kill @e[type=minecraft:husk]");
            mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f 0 0", sr.x, sr.y, sr.z));
        });
        at(t + 6, () -> {
            mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "summon minecraft:husk %.3f %.3f %.3f {PersistenceRequired:1b,NoAI:1b,Rotation:[180f,0f],"
                    + "Attributes:[{Name:\"generic.max_health\",Base:200}],Health:200f}", sr.x, sr.y, sr.z + 2.4));
            camAt(mc, sr.add(-5.6, 0.4, 1.0), sr.add(0, 0.9, 1.6));
        });
        at(t + 14, () -> KeyMapping.click(KeybindManager.ABILITY_3.getKey()));
        for (int kk = 1; kk < 124; kk++) {
            final int k = kk;
            at(t + 14 + k, () -> mc.level.getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, mc.player.getBoundingBox().inflate(16))
                    .forEach(h -> logLocal(mc, String.format(java.util.Locale.ROOT, "sr c husk k=%d hp=%.1f z=%.2f y=%.2f player=%.2f", k, h.getHealth(), h.getZ() - sr.z, h.getY() - sr.y, mc.player.getZ() - sr.z))));
        }
        for (int k : new int[]{4, 6, 7, 8, 10, 13, 17, 20, 22, 23, 26, 35, 37, 38, 39, 40, 41, 42, 43, 45, 48, 51, 53, 55, 58, 61, 63, 66, 70, 80, 100, 106, 112, 120}) {
            final int kk = k;
            at(t + 14 + k, () -> shot(mc, "sr_s3_t" + kk));
        }
        t += 160;
        // ---------------------------------------------------------------- 0.102: the forward dash into a target, and its punch
        at(t, () -> {
            mc.player.connection.sendCommand("kill @e[type=minecraft:husk]");
            mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f 0 0", sr.x, sr.y, sr.z));
        });
        at(t + 6, () -> {
            mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "summon minecraft:husk %.3f %.3f %.3f {PersistenceRequired:1b,NoAI:1b,Rotation:[180f,0f],"
                    + "Attributes:[{Name:\"generic.max_health\",Base:200}],Health:200f}", sr.x, sr.y, sr.z + 4.0));
            camAt(mc, sr.add(-5.0, 0.2, 3.0), sr.add(0, 1.1, 3.0));
        });
        at(t + 14, () -> KeyMapping.click(KeybindManager.DASH.getKey()));
        for (int kk = 2; kk < 26; kk += 2) {
            final int k = kk;
            at(t + 14 + k, () -> shot(mc, "sr_dash_t" + k));
        }
        t += 60;
        final int srBaseTo = t;
        // ---------------------------------------------------------------- 0.71: Akaza's ability 4 (G): the blows, the dragons
        at(t, () -> dev.bgblades.config.CombatConfig.get().srDragonsOnG = true); // (0.76: put by, still tried here)
        at(t, () -> {
            mc.player.connection.sendCommand("kill @e[type=minecraft:husk]");
            mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f 0 0", sr.x, sr.y, sr.z));
        });
        at(t + 6, () -> mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "summon minecraft:husk %.3f %.3f %.3f {PersistenceRequired:1b,NoAI:1b,Rotation:[180f,0f],"
                + "Attributes:[{Name:\"generic.max_health\",Base:200}],Health:200f}", sr.x, sr.y, sr.z + 2.0)));
        at(t + 14, () -> KeyMapping.click(KeybindManager.ABILITY_4.getKey()));
        for (int kk = 1; kk < 200; kk++) {
            final int k = kk;
            at(t + 14 + k, () -> {
                // the camera walks with them, further off for the dragons and the blast
                double far = k < 88 ? 4.6 : k < 109 ? 7.5 : 10;
                if (k < 160 || k % 10 == 0) camAt(mc, mc.player.position().add(-far, 0.4 + (far - 4.6) * 0.3, 1.0), mc.player.position().add(0, k < 109 ? 1.0 : 2.4, 0.7));
                if (k % 2 == 0) mc.level.getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, mc.player.getBoundingBox().inflate(24))
                        .forEach(h -> logLocal(mc, String.format(java.util.Locale.ROOT, "sr g husk k=%d hp=%.1f z=%.2f y=%.2f player=%.2f,%.2f", k, h.getHealth(), h.getZ() - sr.z, h.getY() - sr.y, mc.player.getZ() - sr.z, mc.player.getY() - sr.y)));
            });
        }
        for (int k : new int[]{6, 9, 10, 12, 17, 18, 22, 23, 26, 27, 30, 36, 39, 44, 49, 53, 57, 61, 67, 68, 70, 74, 80, 86, 91, 93, 94, 96, 98, 100, 102, 104, 106, 108, 110, 111, 112, 113, 114, 115, 116, 118, 121, 126, 132, 138, 141, 144, 150, 170, 180, 184, 190}) {
            final int kk = k;
            at(t + 14 + k, () -> shot(mc, "sr_s4_t" + kk));
        }
        t += 230;
        // ---------------------------------------------------------------- 0.72: the bar of the ultimate, the film, the 75 seconds
        if (ULT_ONLY) akazaFrom = t + 200;
        at(t + 300, () -> mc.player.connection.sendCommand("bgblades ultimate 0"));
        at(t + 305, () -> mc.player.connection.sendCommand("gamemode survival"));
        t = cineScene(mc, t + 300, sr, "akaza", "ultm1", null, true, 70, new int[]{1, 20, 48, 60});
        at(t, () -> mc.player.connection.sendCommand("bgblades ultimate 100"));
        at(t + 100, () -> {
            for (int[] d : new int[][]{{3, 3}, {-4, 2}, {0, -5}}) mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT,
                    "summon minecraft:husk %.3f %.3f %.3f {PersistenceRequired:1b,Tags:[\"ult\"],Attributes:[{Name:\"generic.max_health\",Base:200}],Health:200f}", sr.x + d[0], sr.y, sr.z + d[1]));
        });
        at(t + 118, () -> shot(mc, "cine_ult_bar"));
        at(t + 560, () -> mc.player.connection.sendCommand("gamemode creative"));
        for (int k = 1; k < 440; k += k < 40 ? 4 : 40) {
            final int kk = k;
            at(t + 120 + k, () -> logLocal(mc, "sr g ult t" + kk + " hp=" + mc.player.getHealth() + " husks=" + mc.level.getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class,
                    mc.player.getBoundingBox().inflate(60)).stream().map(h -> String.format(java.util.Locale.ROOT, "%.1f", h.distanceTo(mc.player))).toList()));
        }
        t = cineScene(mc, t, sr, "akaza", "ult", KeybindManager.ULTIMATE, true, 470, new int[]{2, 3, 5, 8, 9, 10, 12, 16, 19, 21, 24, 25, 26, 27, 28, 29, 31, 33, 35, 36, 37, 38, 39, 40, 42, 44, 47, 51, 54, 56, 59, 62, 65, 68, 75, 92,
                96, 97, 98, 99, 100, 101, 102, 103, 104, 106, 109, 114, 125, 146, 150, 160, 170, 178, 182, 190, 198, 212, 224, 228, 238, 244, 255, 265, 275, 280, 284, 288, 296, 303, 308, 315, 322, 328, 331, 365, 400, 403, 405, 409, 414, 422, 440, 465});
        // the same without the film: what everybody else sees
        at(t, () -> {
            mc.player.connection.sendCommand("bgblades ultimate 100");
            dev.bgblades.config.CombatConfig.get().cinematicCamera = false;
        });
        at(t + 1560, () -> mc.player.connection.sendCommand("bgblades ultimate 100"));
        t = cineScene(mc, t + 1480, sr, "akaza", "ultw", KeybindManager.ULTIMATE, true, 450, new int[]{9, 26, 40, 60, 90, 100, 104, 130, 300, 410, 420});
        at(t, () -> dev.bgblades.config.CombatConfig.get().cinematicCamera = true);
        final int ultTo = t + 5;
        // ---------------------------------------------------------------- 0.73: the first ability of the ultimate
        if (U1_ONLY) akazaFrom = t;
        at(t, () -> dev.bgblades.config.CombatConfig.get().srU1CooldownTicks = 0);
        final boolean u1Film = "film".equals(System.getenv("BGCOMBAT_AUTOTEST_CASES")); // (only the film itself, ~1 min)
        if (U1_ONLY && !u1Film) t = cineScene(mc, t, sr, "akaza", "z", KeybindManager.ABILITY_1, true, 100, new int[]{6, 20, 36, 46, 60, 72});
        t = u1Scene(mc, t, sr, "u1", true, 0, 225, new int[]{2, 5, 8, 12, 16, 21, 25, 29, 35, 38, 43, 48, 52, 56, 60, 64, 66, 67, 68, 70, 72, 74, 75, 76, 77, 78, 79, 80, 82, 84, 86, 88, 90, 92, 93, 94, 95, 96, 97, 98, 99, 100, 101, 103, 106, 110, 114, 118, 122, 124, 125, 126, 127, 128, 130, 131, 132, 133, 134, 135, 136, 137, 138, 139, 140, 141, 142, 143, 144, 145, 146, 148, 150, 152, 154, 156, 158, 159, 161, 163, 166, 170, 175, 182, 190, 196});
        if (!u1Film) t = u1Scene(mc, t, sr, "u1miss", false, 0, 60, new int[]{8, 16, 22});
        final int killing = t;
        for (int k : new int[]{340, 375, 387, 400, 425}) at(killing + 120 + k, () -> logLocal(mc, "sr u1 kill t" + k + " husks=" + mc.level.getEntitiesOfClass(
                net.minecraft.world.entity.monster.Husk.class, mc.player.getBoundingBox().inflate(24)).stream().map(h -> h.getHealth() + "/" + h.isAlive()).toList()));
        if (!u1Film) t = u1Scene(mc, t, sr, "u1kill", true, 130, 225, new int[]{158, 164, 172, 190, 205});
        at(t, () -> dev.bgblades.config.CombatConfig.get().cinematicCamera = false);
        if (!u1Film) t = u1Scene(mc, t, sr, "u1w", true, 0, 225, new int[]{8, 21, 43, 60, 68, 73, 76, 80, 88, 96, 98, 99, 101, 106, 115, 127, 132, 138, 141, 142, 144, 147, 152, 158, 163, 175, 190, 205});
        // the other moves while it runs: the red outline
        if (!u1Film) t = u1Scene(mc, t, sr, "hotm1", null, true, 0, 70, new int[]{5, 15, 24, 28, 44, 48});
        if (!u1Film) t = u1Scene(mc, t, sr, "hotc", KeybindManager.ABILITY_3, true, 0, 112, new int[]{8, 24, 40, 42});
        at(t, () -> {
            dev.bgblades.config.CombatConfig.get().cinematicCamera = true;
            dev.bgblades.config.CombatConfig.get().srU1CooldownTicks = 600;
        });
        final int u1To = t + 5;
        // ---------------------------------------------------------------- 0.78: the second: the nine kicks and the heel
        if (U2_ONLY) akazaFrom = t;
        at(t, () -> dev.bgblades.config.CombatConfig.get().srU2CooldownTicks = 0);
        t = u1Scene(mc, t, sr, "u2", KeybindManager.ABILITY_2, true, 0, 110, java.util.stream.IntStream.rangeClosed(1, 66).toArray());
        t = u1Scene(mc, t, sr, "u2b", KeybindManager.ABILITY_2, true, 0, 110, java.util.stream.IntStream.rangeClosed(1, 66).toArray());
        t = u1Scene(mc, t, sr, "u2miss", KeybindManager.ABILITY_2, false, 0, 60, new int[]{3, 6, 8, 12, 20});
        t = u1Scene(mc, t, sr, "u2kill", KeybindManager.ABILITY_2, true, 150, 110, new int[]{36, 46, 54, 60, 80});
        at(t, () -> dev.bgblades.config.CombatConfig.get().cinematicCamera = false);
        t = u1Scene(mc, t, sr, "u2w", KeybindManager.ABILITY_2, true, 0, 110, new int[]{3, 8, 12, 18, 24, 31, 33, 36, 40, 46, 52, 60, 90, 100});
        at(t, () -> {
            dev.bgblades.config.CombatConfig.get().cinematicCamera = true;
            dev.bgblades.config.CombatConfig.get().srU2CooldownTicks = 400;
        });
        final int u2To = t + 5;
        // ---------------------------------------------------------------- 0.113: the snow crystal, wherever he opens it
        if (SKIN_ONLY || FLAKE_ONLY) {
            akazaFrom = t;
            t = IGRIS ? igrisScenes(mc, t, sr) : MUICHIRO ? muichiroScenes(mc, t, sr) : GENOS ? genosScenes(mc, t, sr) : SKIN_ONLY ? skinScenes(mc, t, sr) : flakeScenes(mc, t, sr);
        }
        final int flakeTo = t;
        // ---------------------------------------------------------------- 0.80: the third: the dark room and the star
        if (U3_ONLY) akazaFrom = t;
        at(t, () -> dev.bgblades.config.CombatConfig.get().srU3CooldownTicks = 0);
        // (0.104: tick = 2 + frame / 1.5 of "Video Project 19"; BGCOMBAT_AUTOTEST_CASES=film = only the film itself)
        final boolean u3Film = "film".equals(System.getenv("BGCOMBAT_AUTOTEST_CASES")), u3Struck = "struck".equals(System.getenv("BGCOMBAT_AUTOTEST_CASES"));
        if (!u3Film) t = novaStruck(mc, t, sr);
        if (!u3Struck) {
        t = u1Scene(mc, t, sr, "u3", KeybindManager.ABILITY_3, true, 0, 270, java.util.stream.IntStream.rangeClosed(1, 118).map(k -> 2 * k).toArray());
        if (!u3Film) {
            t = u1Scene(mc, t, sr, "u3miss", KeybindManager.ABILITY_3, false, 0, 60, new int[]{2, 6, 12, 18, 24});
            t = u1Scene(mc, t, sr, "u3kill", KeybindManager.ABILITY_3, true, 150, 280, new int[]{100, 200, 220, 230, 250});
        }
        at(t, () -> dev.bgblades.config.CombatConfig.get().cinematicCamera = false);
        if (!u3Film) t = u1Scene(mc, t, sr, "u3w", KeybindManager.ABILITY_3, true, 0, 270, new int[]{6, 20, 40, 66, 80, 89, 100, 110, 122, 140, 152, 176, 200, 215, 222, 240});
        at(t, () -> {
            dev.bgblades.config.CombatConfig.get().cinematicCamera = true;
            dev.bgblades.config.CombatConfig.get().srU3CooldownTicks = 400;
        });
        }
        final int u3To = t + 5;
        // (0.123: its sound: played from the first frame to the last, and nothing else heard)
        if (U3_ONLY || U1_ONLY) for (int k = akazaFrom; k < (U1_ONLY ? u1To : u3To); k += 5) at(k, () -> {
            String on = dev.bgblades.client.fx.SrFilmSound.state();
            if (!on.isEmpty()) BGBlades.LOGGER.info("film sound: {}", on);
        });
        // ---------------------------------------------------------------- 0.79: the fourth: the red spheres
        if (U4_ONLY) akazaFrom = t;
        at(t, () -> dev.bgblades.config.CombatConfig.get().srU4CooldownTicks = 0);
        sphereLen = 100;
        int[] u4 = {1, 3, 6, 8, 9, 10, 11, 13, 15, 16, 18, 21, 22, 27, 28, 33, 39, 45, 51, 55, 57, 58, 59, 60, 62, 66, 80}, u4a = {1, 3, 4, 6, 10, 11, 12, 13, 14, 16, 18, 20, 22, 24, 27, 30, 33, 36, 38, 40, 42, 45, 48, 51, 55, 60};
        Object[][] red = {{"u4", false, 7.0, 0.0, 8f, false, u4}, {"u4side", false, 4.5, 0.0, 3f, true, u4}, {"u4air", true, 8.0, 0.0, 36f, false, u4a}, {"u4airside", true, 7.0, 0.0, 38f, true, u4a},
                {"u4rain", true, -6.0, 0.0, 40f, false, new int[]{12, 18, 24, 30, 36}}};
        for (Object[] q : red) {
            at(t + 112, () -> {
                var server = mc.getSingleplayerServer();
                var id = mc.player.getUUID();
                server.execute(() -> dev.bgblades.combat.SrUltimateSystem.run(server.getPlayerList().getPlayer(id)));
            });
            t = sphereScene(mc, t, sr, (String) q[0], (boolean) q[1], (double) q[2], (double) q[3], (float) q[4], (boolean) q[5], (int[]) q[6]);
        }
        at(t, () -> dev.bgblades.config.CombatConfig.get().srU4CooldownTicks = 400);
        sphereLen = 75;
        final int u4To = t + 5;
        t += 1200; // (the ultimate runs out: Z is the usual combo again)
        // ---------------------------------------------------------------- 0.76: the spheres, from the ground and from the air
        if (G4_ONLY) akazaFrom = t;
        at(t, () -> {
            dev.bgblades.config.CombatConfig.get().srDragonsOnG = false;
            dev.bgblades.config.CombatConfig.get().srS5CooldownTicks = 0;
        });
        int[] g4 = {1, 2, 3, 4, 6, 8, 9, 10, 11, 13, 15, 16, 17, 18, 20, 22, 23, 25, 29, 31, 36, 37, 38, 40, 43, 48, 55}, g4a = {1, 2, 3, 4, 5, 7, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20, 21, 22, 23, 24, 25, 27, 29, 31, 33, 36, 40, 44};
        t = sphereScene(mc, t, sr, "s5", false, 7, 0, 8, false, g4);
        t = sphereScene(mc, t, sr, "s5side", false, 4.5, 0, 3, true, g4);
        t = sphereScene(mc, t, sr, "s5air", true, 8, 0, 36, false, g4a);
        t = sphereScene(mc, t, sr, "s5airside", true, 7, 0, 38, true, g4a);
        t = sphereScene(mc, t, sr, "s5rain", true, -6, 0, 40, false, new int[]{12, 16, 18, 20, 22, 24, 27, 31, 36});
        t = sphereScene(mc, t, sr, "s5rainside", true, -6, 0, 40, true, g4a);
        t = sphereScene(mc, t, sr, "s5seek", false, 14, 2.6, 3, false, new int[]{10, 14, 18});
        t = sphereScene(mc, t, sr, "s5in", false, 23.5, 0, 2, false, new int[]{22});
        t = sphereScene(mc, t, sr, "s5out", false, 27.5, 0, 2, false, new int[]{24});
        // looking round while he throws
        for (int k = 0; k < 40; k++) at(t + 120 + k, () -> mc.player.turn(12, -1));
        t = sphereScene(mc, t, sr, "s5turn", false, 7, 0, 3, false, new int[]{9, 23, 37});
        at(t, () -> dev.bgblades.config.CombatConfig.get().srS5CooldownTicks = 400);
        final int g4To = t + 5;
        at(t + 5, () -> dev.bgblades.config.CombatConfig.get().srDragonsOnG = true);
        t += 10;
        // ---------------------------------------------------------------- 0.65: the direction, seen as the player sees it
        t = cineScene(mc, t, sr, "akaza", "m1", null, true, 70, new int[]{3, 5, 7, 12, 15, 24, 26, 28, 33, 40, 44, 47, 48, 50, 56});
        t = cineScene(mc, t, sr, "akaza", "z", KeybindManager.ABILITY_1, true, 100, new int[]{3, 6, 10, 17, 20, 23, 29, 36, 41, 46, 50, 52, 58, 60, 62, 66, 72});
        t = cineScene(mc, t, sr, "akaza", "x", KeybindManager.ABILITY_2, true, 80, new int[]{2, 4, 6, 8, 10, 11, 12, 13, 14, 15, 16, 18, 21, 25, 30, 35, 38, 41, 43, 45, 46, 47, 48, 50, 52, 55, 58, 60, 63, 67, 70});
        t = cineScene(mc, t, sr, "akaza", "c", KeybindManager.ABILITY_3, true, 112, new int[]{3, 6, 7, 8, 9, 10, 12, 14, 17, 19, 21, 23, 24, 25, 27, 29, 31, 33, 35, 36, 37, 38, 39, 40, 41, 42, 43, 45, 48, 51, 54, 57, 61, 64, 68, 72, 84});
        t += 420; // (the cooldown)
        t = cineScene(mc, t, sr, "akaza", "g", KeybindManager.ABILITY_4, true, 160, new int[]{4, 8, 9, 10, 17, 22, 26, 36, 39, 44, 53, 61, 67, 68, 72, 80, 88, 92, 94, 96, 98, 100, 103, 106, 109, 111, 112, 113, 114, 115, 117, 120, 126, 132, 138, 141, 146, 156});
        // the same on a target it kills: dead only where it lands
        t += 320; // (the cooldown)
        at(t + 111, () -> mc.player.connection.sendCommand("damage @e[type=minecraft:husk,limit=1] 170"));
        for (int k : new int[]{44, 50, 57, 60, 66, 76}) at(t + 120 + k, () -> logLocal(mc, "sr x kill t" + k + " husks=" + mc.level.getEntitiesOfClass(
                net.minecraft.world.entity.monster.Husk.class, mc.player.getBoundingBox().inflate(16)).stream().map(h -> h.getHealth() + "/" + h.isAlive()).toList()));
        t = cineScene(mc, t, sr, "akaza", "xkill", KeybindManager.ABILITY_2, true, 80, new int[]{58, 64});
        t += 120;
        at(t + 111, () -> mc.player.connection.sendCommand("damage @e[type=minecraft:husk,limit=1] 170"));
        t = cineScene(mc, t, sr, "akaza", "ckill", KeybindManager.ABILITY_3, true, 80, new int[]{42, 46, 50, 53, 56, 59, 62, 70});
        t += 320;
        t = cineScene(mc, t, sr, "akaza", "cmiss", KeybindManager.ABILITY_3, false, 60, new int[]{4, 8, 14, 24});
        t = cineScene(mc, t, sr, "akaza", "miss", KeybindManager.ABILITY_1, false, 60, new int[]{10, 24});
        at(t + 111, () -> mc.player.connection.sendCommand("damage @e[type=minecraft:husk,limit=1] 150"));
        for (int k : new int[]{66, 112, 136, 141, 150}) at(t + 120 + k, () -> logLocal(mc, "sr g kill t" + k + " husks=" + mc.level.getEntitiesOfClass(
                net.minecraft.world.entity.monster.Husk.class, mc.player.getBoundingBox().inflate(24)).stream().map(h -> h.getHealth() + "/" + h.isAlive()).toList()));
        t = cineScene(mc, t, sr, "akaza", "gkill", KeybindManager.ABILITY_4, true, 160, new int[]{130, 140, 146});
        t += 460;
        t = cineScene(mc, t, sr, "akaza", "gmiss", KeybindManager.ABILITY_4, false, 60, new int[]{9, 17, 28});
        // ---------------------------------------------------------------- 0.83: Gojo - the parry, the dash and its punch, THE HONORED ONE
        final int gojoFrom = t;
        t = gojoScene(mc, t, sr);
        final int gojoTo = t;
        t = gojoZScene(mc, t, sr);
        final int airFrom = t;
        t = gojoAirScene(mc, t, sr);
        final int pullFrom = t;
        t = GOJOX_LINE ? gojoXLineScene(mc, t, sr) : gojoXScene(mc, t, sr);
        final int shotFrom = t;
        t = gojoCScene(mc, t, sr);
        final int swapFrom = t;
        t = swapScene(mc, t, sr);
        final int counterFrom = t;
        t = gojoGScene(mc, t, sr);
        final int honoredFrom = t;
        t = GOJOPUSH ? gojoPushScene(mc, t, sr) : gojoUltScene(mc, t, sr);
        if (GOJOULT_ONLY) akazaFrom = honoredFrom;
        if (GOJOG_ONLY) akazaFrom = counterFrom;
        if (GOJOX_ONLY) akazaFrom = pullFrom;
        if (GOJOC_ONLY) akazaFrom = shotFrom;
        if (SWAP_ONLY) akazaFrom = swapFrom;
        if (GOJO_ONLY) akazaFrom = gojoFrom;
        if (GOJOZ_ONLY) akazaFrom = gojoTo;
        if (GOJOAIR_ONLY) akazaFrom = airFrom;
        if (SRMORE_ONLY) {
            akazaFrom = t;
            t = moreScenes(mc, t, sr);
        }
        if (GOJOVOID) {
            akazaFrom = t;
            t = gojoVoidScene(mc, t, sr);
        }
        if (GOJOBLUE) {
            akazaFrom = t;
            t = gojoBlueScene(mc, t, sr);
        }
        if (GOJOPURPLE) {
            akazaFrom = t;
            t = gojoPurpleScene(mc, t, sr);
        }
        if (RULES) {
            akazaFrom = t;
            t = rulesScene(mc, t, sr);
        }
        if (GOJOHEAD) {
            akazaFrom = t;
            t = gojoHeadScene(mc, t, sr);
        }
        if (SRDMG_ONLY) {
            akazaFrom = t;
            t = damageScenes(mc, t, sr);
        }
        akazaTo = SKIN_ONLY || FLAKE_ONLY ? flakeTo : SRZ_ONLY ? akazaFrom + 300 : SRBASE_ONLY ? srBaseTo : ULT_ONLY ? ultTo : G4_ONLY ? g4To : U1_ONLY ? u1To : U2_ONLY ? u2To : U3_ONLY ? u3To : U4_ONLY ? u4To : GOJO_ONLY ? gojoTo : GOJOZ_ONLY ? airFrom : GOJOAIR_ONLY ? pullFrom : GOJOX_ONLY ? shotFrom : GOJOC_ONLY ? swapFrom : SWAP_ONLY ? counterFrom : GOJOG_ONLY ? honoredFrom : t;
        at(t, () -> {
            BGBlades.LOGGER.info("[autotest] done, closing");
            mc.stop();
        });
    }

    /** 0.131: Gojo's ultimate: the film from each of the three views (the camera must end where it was), by night, as the others see it from near and
     *  from afar, under a ceiling; the seconds must run and nothing heal him. */
    private int gojoUltScene(Minecraft mc, int t, Vec3 at) {
        at(t, () -> {
            camReset(mc);
            character(mc, "gojo");
        });
        String[] names = {"back", "first", "front", "night", "outside", "far", "low", "end", "watch", "column", "tour", "film"}; // (watch: as another player sees it, for a film; column: all of it, the camera still; tour: from every side; film: the column in his own film, every tick, 0.235)
        final String some = System.getenv("BGCOMBAT_AUTOTEST_CASES");
        for (int i = 0; i < names.length; i++) {
            final int n = i;
            if (some == null ? i >= 7 : !java.util.Arrays.asList(some.split(",")).contains(names[i])) continue;
            final double[] was = new double[5];
            final int bx = Mth.floor(at.x), by = Mth.floor(at.y), bz = Mth.floor(at.z);
            at(t + 2, () -> {
                camReset(mc);
                mc.options.hideGui = n >= 8;
                mc.options.setCameraType(n == 1 ? CameraType.FIRST_PERSON : n == 2 ? CameraType.THIRD_PERSON_FRONT : CameraType.THIRD_PERSON_BACK);
                mc.player.connection.sendCommand("kill @e[type=minecraft:husk]");
                mc.player.connection.sendCommand("gamemode survival");
                mc.player.connection.sendCommand("time set " + (n == 3 ? "18000" : "4000"));
                mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f 12 8", at.x, at.y, at.z));
                if (n == 6) mc.player.connection.sendCommand(String.format("fill %d %d %d %d %d %d minecraft:glass", bx - 4, by + 6, bz - 4, bx + 4, by + 6, bz + 4));
                serverRun(mc, server -> {
                    dev.bgblades.combat.SrUltimateSystem.stop(server.getPlayerList().getPlayer(mc.player.getUUID()));
                    server.getPlayerList().getPlayer(mc.player.getUUID()).setHealth(11f);
                });
            });
            at(t + 10, () -> mc.player.connection.sendCommand("bgblades ultimate 100"));
            at(t + 24, () -> {
                mc.gui.getChat().clearMessages(false);
                if (n == 4) camAt(mc, at.add(-12.0, 1.0, 7.0), at.add(0, 13, 0));
                if (n == 5) camAt(mc, at.add(-52.0, 3.0, 14.0), at.add(0, 21, 0));
                if (n == 8) camAt(mc, at.add(-0.58 * 8, 0, 0.814 * 8), at.add(0, 1.2, 0));
                if (n == 9 || n == 10) camAt(mc, at.add(-27.0, 12.0, 7.0), at.add(0, 19, 0));
            });
            at(t + 33, () -> {
                net.minecraft.client.Camera c = mc.gameRenderer.getMainCamera();
                was[0] = c.getPosition().x - mc.player.getX();
                was[1] = c.getPosition().y - mc.player.getY();
                was[2] = c.getPosition().z - mc.player.getZ();
                was[3] = c.getYRot();
                was[4] = c.getXRot();
                if (n == 4 || n == 5 || n >= 8 && n < 11) dev.bgblades.config.CombatConfig.get().cinematicCamera = false;
                // (with a free camera the key is not heard: asked for straight away)
                if (n == 4 || n == 5 || n >= 8 && n < 11) dev.bgblades.network.NetworkManager.sendToServer(new dev.bgblades.network.NetworkManager.AbilityMsg(4, 9000 + n));
                else KeyMapping.click(KeybindManager.ULTIMATE.getKey());
            });
            int len = n == 7 ? 2000 : 462; // (end: till the 75 seconds are over)
            for (int k = 0; k < len; k++) {
                final int kk = k;
                at(t + 34 + k, () -> {
                    if (n == 8) watch(mc, at, kk);
                    if (n == 10 && kk >= 176 && (kk - 176) % 7 == 0) columnView(mc, at, (kk - 176) / 7);
                    boolean cut = kk % 6 == 0;
                    for (int x : new int[]{28, 58, 104, 126, 158, 178, 180, 184, 247, 253, 263, 300, 372, 408, 413}) cut |= kk >= x - 1 && kk <= x + 3;
                    boolean all = n == 0 && (cut || kk > 104 && kk < 252 && kk % 2 == 0) || n == 1 && kk > 382 && kk < 442 && kk % 3 == 0 || n == 2 && kk > 382 && kk < 442 && kk % 4 == 0 || n == 3 && kk % 14 == 5 && kk < 280 || n > 3 && n < 7 && kk % 14 == 0 || n > 3 && n < 6 && (kk > 154 && kk < 176 && kk % 3 == 0 || kk >= 176 && kk < 190 || kk >= 190 && kk < 322 && kk % 4 == 0);
                    if (n == 8) all = kk % 2 == 0 || kk > 150 && kk < 312;
                    if (n == 9 || n == 11) all = kk >= 170 && kk < 272;
                    if (n == 10) all = kk >= 182 && (kk - 176) % 7 >= 4;
                    if (all) shot(mc, String.format("honored_%s_%03d", names[n], kk));
                    if (n == 11 && kk >= 180 && kk < 270) {
                        net.minecraft.world.phys.Vec3 eye = mc.gameRenderer.getMainCamera().getPosition();
                        BGBlades.LOGGER.info("[autotest] column camera k={} x={} y={} z={} away={}", kk, eye.x - at.x, eye.y - at.y, eye.z - at.z, eye.distanceTo(at.add(0, 15.95, 0)));
                    }
                    if (kk % 12 != 0 || n == 7 && kk % 60 != 0) return;
                    net.minecraft.client.Camera c = mc.gameRenderer.getMainCamera();
                    logLocal(mc, String.format(java.util.Locale.ROOT, "honored %s k=%d action=%s film=%s busy=%s hud=%s hp=%.1f off=(%.2f,%.2f,%.2f yaw %.1f pitch %.1f) him=%.2f,%.2f,%.2f sound=%s [%s]", names[n], kk, AnimationSystem.current(mc.player), CamLock.filming(),
                            dev.bgblades.client.fx.AkazaFx.isBusy(mc.player), dev.bgblades.client.hud.UltimateHud.running(), mc.player.getHealth(),
                            c.getPosition().x - mc.player.getX() - was[0], c.getPosition().y - mc.player.getY() - was[1], c.getPosition().z - mc.player.getZ() - was[2], Mth.wrapDegrees(c.getYRot() - was[3]), c.getXRot() - was[4],
                            mc.player.getX() - at.x, mc.player.getY() - at.y, mc.player.getZ() - at.z, dev.bgblades.client.fx.SrFilmSound.state(), dev.bgblades.client.fx.GojoHonoredFx.debug()));
                });
            }
            at(t + 34 + len, () -> {
                dev.bgblades.config.CombatConfig.get().cinematicCamera = true;
                if (n == 6) mc.player.connection.sendCommand(String.format("fill %d %d %d %d %d %d minecraft:air", bx - 4, by + 6, bz - 4, bx + 4, by + 6, bz + 4));
            });
            t += 38 + len;
        }
        return t;
    }

    /** 0.235: the column from near its foot, straight up at it, from above, from within, from beside, by its foot, over its top. */
    private static void columnView(Minecraft mc, Vec3 at, int i) {
        double[][] v = {{-24, 1, 8, 0, 14, 0}, {-13, 0, 4, 0, 30, 0}, {-22, 40, 16, 0, 14, 0}, {-3, 6, 2, 0, 9, 0}, {-15, 3, 0, 0, 7, 2}, {-20, 3, 6, 0, 1.5, 0}, {-34, 34, 10, 0, 37, 0}};
        double[] k = v[Math.min(i, v.length - 1)];
        camAt(mc, at.add(k[0], k[1], k[2]), at.add(k[3], k[4], k[5]));
    }

    private static org.joml.Quaternionf headOf(yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch<?> patch, yesman.epicfight.api.animation.Pose pose) {
        var am = patch.getArmature();
        return yesman.epicfight.api.utils.math.OpenMatrix4f.exportToMojangMatrix(am.getBoundTransformFor(pose, am.searchJointByName("Head"))).getNormalizedRotation(new org.joml.Quaternionf());
    }

    private static double apart(org.joml.Quaternionf a, org.joml.Quaternionf b) {
        return Math.toDegrees(2 * Math.acos(Math.min(1, Math.abs(a.dot(b)))));
    }

    /** 0.185: Gojo's head must not lean with the way he was looking: every clip of his posed looking level, up and down (rows "head clip", degrees
     *  away from the level one; COMBAT_STANCE as a control: that one does follow), then M1, G, Z and C really played looking each way, and the ultimate looking down (rows "head play"). */
    private int gojoHeadScene(Minecraft mc, int t, Vec3 at) {
        at(t, () -> {
            camReset(mc);
            character(mc, "gojo");
            mc.player.connection.sendCommand("kill @e[type=minecraft:husk]");
            var cfg = dev.bgblades.config.CombatConfig.get();
            cfg.gojoS1CooldownTicks = 20;
            cfg.gojoS3CooldownTicks = 20;
            cfg.gojoS4CooldownTicks = 20;
        });
        at(t + 40, () -> {
            var patch = yesman.epicfight.world.capabilities.EpicFightCapabilities.getEntityPatch(mc.player, yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch.class);
            float was = mc.player.getXRot(), wasO = mc.player.xRotO;
            for (CombatAction a : CombatAction.values()) {
                if (!a.isGojoClip() && a != CombatAction.COMBAT_STANCE) continue;
                var clip = dev.bgblades.animation.BGAnimations.get(a).get();
                double up = 0, down = 0;
                for (int k = 0; k <= 10; k++) {
                    float time = clip.getTotalTime() * k / 10f;
                    org.joml.Quaternionf[] q = new org.joml.Quaternionf[3];
                    for (int i = 0; i < 3; i++) {
                        mc.player.setXRot(new float[]{0, -60, 60}[i]);
                        mc.player.xRotO = mc.player.getXRot();
                        var pose = clip.getRawPose(time);
                        clip.modifyPose(clip, pose, patch, time, 1f);
                        q[i] = headOf(patch, pose);
                    }
                    up = Math.max(up, apart(q[0], q[1]));
                    down = Math.max(down, apart(q[0], q[2]));
                }
                BGBlades.LOGGER.info("[autotest] head clip {}: up={} down={}", a, Math.round(up * 10) / 10.0, Math.round(down * 10) / 10.0);
            }
            mc.player.setXRot(was);
            mc.player.xRotO = wasO;
        });
        t += 45;
        String[] moves = {"m1", "g", "z", "c", "ult", "block"}; // (block: the head does follow, 0.186)
        int[] lens = {14, 26, 40, 50, 110, 16};
        final String some = System.getenv("BGCOMBAT_AUTOTEST_CASES");
        for (int pitch : new int[]{0, -60, 60}) for (int m = 0; m < moves.length; m++) {
            final int n = m;
            if (some != null && !java.util.Arrays.asList(some.split(",")).contains(moves[n])) continue;
            if (n == 5 && some == null) continue; // (after the film of the ultimate: only by itself)
            if (n == 4 && pitch != 60) continue; // (its film goes on for 20 seconds, whatever stops the ultimate: once, at the end)
            at(t, () -> {
                camReset(mc);
                mc.options.hideGui = true;
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f 0 %d", at.x, at.y, at.z, pitch));
                if (n == 4) mc.player.connection.sendCommand("bgblades ultimate 100");
            });
            at(t + 14, () -> {
                if (n == 0) ClientCombatController.INSTANCE.interceptAttack();
                else if (n == 5) KeyMapping.set(KeybindManager.BLOCK.getKey(), true);
                else KeyMapping.click((n == 1 ? KeybindManager.ABILITY_4 : n == 2 ? KeybindManager.ABILITY_1 : n == 3 ? KeybindManager.ABILITY_3 : KeybindManager.ULTIMATE).getKey());
            });
            for (int k = 0; k < lens[n]; k++) {
                final int kk = k;
                at(t + 15 + k, () -> {
                    var patch = yesman.epicfight.world.capabilities.EpicFightCapabilities.getEntityPatch(mc.player, yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch.class);
                    var q = headOf(patch, patch.getClientAnimator().getPose(1f));
                    BGBlades.LOGGER.info("[autotest] head play {} {} {} {} {} look={} q={},{},{},{}", moves[n], pitch, kk, AnimationSystem.current(mc.player), AnimationSystem.age(mc.player), Math.round(mc.player.getXRot()), q.x, q.y, q.z, q.w);
                    if (kk == lens[n] / 2 - 6 && n != 4) camAt(mc, at.add(-3.2, 0.2, 1.2), at.add(0, 1.2, 0.3));
                    if (kk == lens[n] / 2) shot(mc, "head_" + moves[n] + "_" + pitch);
                });
            }
            if (n == 5) at(t + 15 + lens[n], () -> KeyMapping.set(KeybindManager.BLOCK.getKey(), false));
            t += 18 + lens[n] + 8;
        }
        return t + 5;
    }

    private static long voidHash(net.minecraft.server.level.ServerLevel level, BlockPos o) {
        long h = 7;
        for (BlockPos p : BlockPos.betweenClosed(o.offset(-24, -4, -24), o.offset(24, 24, 24))) {
            var s = level.getBlockState(p); // (under a wall grass turns to earth by itself)
            h = h * 31 + net.minecraft.world.level.block.Block.getId(s.is(net.minecraft.world.level.block.Blocks.DIRT) ? net.minecraft.world.level.block.Blocks.GRASS_BLOCK.defaultBlockState() : s);
            var b = level.getBlockEntity(p);
            if (b != null) h = h * 31 + b.saveWithFullMetadata().hashCode();
        }
        return h;
    }

    /** 0.146: the domain: the whole of it by him (a house with a chest, three husks), one who suffers it, one who looks on and strikes the wall, and
     *  whether somebody a block away gets out before the wall is over them. */
    private int gojoVoidScene(Minecraft mc, int t, Vec3 at) {
        at(t, () -> {
            // (as large as somebody plays: BGCOMBAT_AUTOTEST_SIZE=1600x900)
            String size = System.getenv("BGCOMBAT_AUTOTEST_SIZE");
            if (size != null) mc.getWindow().setWindowed(Integer.parseInt(size.split("x")[0]), Integer.parseInt(size.split("x")[1]));
            camReset(mc);
            character(mc, "gojo");
        });
        final String some = System.getenv("BGCOMBAT_AUTOTEST_CASES");
        final List<String> want = java.util.Arrays.asList((some == null ? "film,struck,outside,escape" : some).split(","));
        final int bx = Mth.floor(at.x), by = Mth.floor(at.y), bz = Mth.floor(at.z);
        final BlockPos mid = new BlockPos(bx, by, bz);
        final long[] was = new long[1];
        final Runnable clean = () -> {
            camReset(mc);
            mc.options.hideGui = false;
            for (KeyMapping k : new KeyMapping[]{mc.options.keyUp, mc.options.keySprint, mc.options.keyJump}) k.setDown(false);
            mc.player.connection.sendCommand("kill @e[type=minecraft:husk]");
            mc.player.connection.sendCommand("gamemode survival");
            mc.player.connection.sendCommand("effect give @s minecraft:resistance infinite 4 true");
            mc.player.connection.sendCommand("time set 4000");
            mc.player.connection.sendCommand(String.format("fill %d %d %d %d %d %d minecraft:air", bx + 6, by, bz + 4, bx + 11, by + 5, bz + 10));
            mc.player.connection.sendCommand(String.format("fill %d %d %d %d %d %d minecraft:air", bx - 22, by, bz - 3, bx - 14, by + 8, bz + 3));
            mc.player.connection.sendCommand(String.format("fill %d %d %d %d %d %d minecraft:air", bx - 6, by, bz - 13, bx + 8, by + 6, bz + 3));
            serverRun(mc, server -> {
                dev.bgblades.combat.GojoVoidSystem.breakAll();
                dev.bgblades.combat.SrUltimateSystem.stop(server.getPlayerList().getPlayer(mc.player.getUUID()));
            });
        };
        if (want.contains("wheel")) { // (0.156: its icons, one after the other under the mouse)
            at(t + 2, () -> {
                clean.run();
                KeyMapping.click(KeybindManager.TRANSFORM.getKey());
                KeyMapping.set(KeybindManager.TRANSFORM.getKey(), true);
            });
            int[][] slices = {{-40, -55}, {40, -55}, {60, 20}, {-30, 52}};
            for (int i = 0; i < slices.length; i++) {
                final int[] p = slices[i];
                final int s = i;
                at(t + 8 + i * 20, () -> {
                    KeyMapping.set(KeybindManager.TRANSFORM.getKey(), false);
                    if (mc.screen instanceof dev.bgblades.client.hud.CharacterWheel w) w.point(p[0], p[1]);
                });
                at(t + 24 + i * 20, () -> shot(mc, "void_wheel_" + s));
            }
            at(t + 92, () -> mc.setScreen(null));
            // (0.157: the command, by the new names and by the old ones)
            String[] names = {"akaza", "gojo", "seiran", "null", "nobody"};
            for (int i = 0; i < names.length; i++) {
                final String n = names[i];
                at(t + 100 + i * 45, () -> character(mc, n));
                at(t + 115 + i * 45, () -> {
                    shot(mc, "void_name_" + n);
                    BGBlades.LOGGER.info("name {} -> {} ({})", n, ClientCharacters.of(mc.player), ClientCharacters.of(mc.player).displayName);
                });
            }
            t += 100 + names.length * 45;
        }
        if (want.contains("bar")) { // (0.155: the bar of the ultimate: filling, full, running)
            int[] fill = {12, 60, 97, 100};
            // (BGCOMBAT_AUTOTEST_SLOW=true: for somebody who watches: the window in the middle of the screen, five seconds for each)
            final int each = "true".equals(System.getenv("BGCOMBAT_AUTOTEST_SLOW")) ? 100 : 40;
            at(t + 2, () -> {
                clean.run();
                var screen = mc.getWindow().findBestMonitor();
                if (each == 40 || screen == null) return;
                var mode = screen.getCurrentMode();
                org.lwjgl.glfw.GLFW.glfwSetWindowPos(mc.getWindow().getWindow(), screen.getX() + (mode.getWidth() - mc.getWindow().getScreenWidth()) / 2, screen.getY() + (mode.getHeight() - mc.getWindow().getScreenHeight()) / 2);
                org.lwjgl.glfw.GLFW.glfwFocusWindow(mc.getWindow().getWindow());
            });
            for (int i = 0; i < fill.length; i++) {
                final int per = fill[i];
                at(t + 10 + i * each, () -> mc.player.connection.sendCommand("bgblades ultimate " + per));
                at(t + 5 + (i + 1) * each, () -> shot(mc, "void_bar_" + per));
            }
            t += 12 + fill.length * each;
            at(t, () -> serverRun(mc, server -> dev.bgblades.combat.SrUltimateSystem.run(server.getPlayerList().getPlayer(mc.player.getUUID()))));
            at(t + each - 22, () -> shot(mc, "void_bar_on"));
            at(t + each - 2, clean);
            t += each + 18;
        }
        for (String name : new String[]{"strip", "hit", "film", "alone", "first", "wake", "struck", "fly", "outside", "late", "shots"}) {
            if (!want.contains(name)) continue;
            final boolean film = name.equals("film"), first = name.equals("first"), fly = name.equals("fly"), struck = fly || name.equals("struck"), alone = name.equals("alone"), wake = name.equals("wake"), late = name.equals("late"), shots = name.equals("shots"), his = shots || late || film || alone || wake || first || name.equals("strip") || name.equals("hit");
            at(t + 2, clean);
            at(t + 4, () -> {
                mc.options.setCameraType(first || struck ? CameraType.FIRST_PERSON : CameraType.THIRD_PERSON_BACK);
                if (film) {
                    mc.player.connection.sendCommand(String.format("fill %d %d %d %d %d %d minecraft:oak_planks hollow", bx + 6, by, bz + 4, bx + 11, by + 5, bz + 10));
                    mc.player.connection.sendCommand(String.format("setblock %d %d %d minecraft:chest{Items:[{Slot:0b,id:\"minecraft:diamond\",Count:5b}]}", bx + 8, by + 1, bz + 7));
                    mc.player.connection.sendCommand(String.format("setblock %d %d %d minecraft:torch", bx - 5, by, bz + 5));
                    // (0.151: behind him in the film: a wall with a window and a chest; one block right before his face)
                    mc.player.connection.sendCommand(String.format("fill %d %d %d %d %d %d minecraft:bricks", bx - 5, by, bz - 12, bx + 7, by + 5, bz - 11));
                    mc.player.connection.sendCommand(String.format("fill %d %d %d %d %d %d minecraft:glass", bx - 3, by + 1, bz - 12, bx - 1, by + 3, bz - 11));
                    mc.player.connection.sendCommand(String.format("setblock %d %d %d minecraft:chest", bx + 2, by, bz - 6));
                    mc.player.connection.sendCommand(String.format("fill %d %d %d %d %d %d minecraft:oak_log", bx - 4, by, bz - 5, bx - 4, by + 3, bz - 5));
                    mc.player.connection.sendCommand(String.format("fill %d %d %d %d %d %d minecraft:stone", bx - 1, by, bz + 2, bx, by + 2, bz + 2));
                    mc.player.connection.sendCommand(String.format("fill %d %d %d %d %d %d minecraft:stone", bx - 22, by, bz - 3, bx - 14, by + 8, bz + 3));
                }
                mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f %s", at.x + (struck ? 3 : name.equals("outside") ? -23.6 : 0), at.y, at.z + (struck ? 4 : 0), struck ? "140 60" : name.equals("outside") ? "-90 0" : alone ? "12 70" : "12 8")); // (0.154: looking down before it: the head must hang no lower for it)
                if (alone) mc.player.connection.sendCommand("kill @e[type=!minecraft:player,distance=..80]"); // (0.152: nobody in there)
                else if (wake) {
                    // (0.159: the light of the void on armour and on what Epic Fight does not draw)
                    mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "summon minecraft:husk %.2f %.2f %.2f {PersistenceRequired:1b,HandItems:[{id:\"minecraft:iron_sword\",Count:1b},{}],ArmorItems:[{id:\"minecraft:iron_boots\",Count:1b},{id:\"minecraft:iron_leggings\",Count:1b},{id:\"minecraft:diamond_chestplate\",Count:1b},{}]}", at.x + 3, at.y, at.z + 6));
                    mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "summon minecraft:cow %.2f %.2f %.2f {PersistenceRequired:1b}", at.x - 3, at.y, at.z + 6));
                    for (int x : new int[]{-1, 1}) mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "summon minecraft:husk %.2f %.2f %.2f {PersistenceRequired:1b}", at.x + x, at.y, at.z + 6)); // (0.154: how those held come to themselves)
                }
                else if (his) for (int[] o : late ? new int[][]{{0, 3}} : new int[][]{{3, 5}, {-4, 6}, {0, -8}}) mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "summon minecraft:husk %.2f %.2f %.2f {PersistenceRequired:1b,NoAI:1b}", at.x + o[0], at.y, at.z + o[1]));
                else mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "summon minecraft:husk %.2f %.2f %.2f {PersistenceRequired:1b}", at.x, at.y, at.z));
                if (name.equals("outside")) mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "summon minecraft:husk %.2f %.2f %.2f {PersistenceRequired:1b}", at.x + 5, at.y, at.z));
                mc.player.connection.sendCommand("difficulty easy");
            });
            at(t + 20, () -> {
                serverRun(mc, server -> was[0] = voidHash(server.overworld(), mid));
                if (his) serverRun(mc, server -> dev.bgblades.combat.SrUltimateSystem.run(server.getPlayerList().getPlayer(mc.player.getUUID())));
            });
            at(t + 30, () -> {
                mc.gui.getChat().clearMessages(false);
                if (his) KeyMapping.click(KeybindManager.ABILITY_1.getKey());
                else serverRun(mc, server -> server.overworld().getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, new net.minecraft.world.phys.AABB(at, at).inflate(6), net.minecraft.world.entity.LivingEntity::isAlive).stream().findFirst().ifPresent(dev.bgblades.combat.GojoVoidSystem::act));
            });
            final int len = film ? 1010 : name.equals("strip") ? 38 : name.equals("hit") ? 100 : late ? 920 : shots ? 360 : 470;
            for (int k = 0; k < len; k++) {
                final int kk = k;
                at(t + 31 + k, () -> {
                    if (film && kk == 337) frames = 1; // (0.153: every picture about the cut to the last shot)
                    if (film) {
                        mc.options.keyUp.setDown(kk >= 430 && kk < 470 || kk >= 560 && kk < 590);
                        mc.options.keyJump.setDown(kk == 445);
                        if (kk == 480) mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f 0 0", at.x, at.y, at.z));
                        if (kk == 520) mc.player.setYRot(mc.player.getYRot() + 120);
                        if (kk == 540) mc.player.setXRot(-30);
                        if (kk == 555) mc.player.setXRot(10);
                        // (0.151: a real slam inside: the four M1 on the one held behind him. No bits of the grass under the water)
                        if (kk == 640) mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f 180 15", at.x, at.y, at.z - 6.2));
                        if (kk == 655 || kk == 665 || kk == 675 || kk == 687) KeyMapping.click(mc.options.keyAttack.getKey());
                        if (kk == 600) KeyMapping.click(KeybindManager.ABILITY_1.getKey());
                    }
                    if (name.equals("hit") && kk == 16) serverRun(mc, server -> {
                        var p = server.getPlayerList().getPlayer(mc.player.getUUID());
                        BGBlades.LOGGER.info("void hit: {}", p.hurt(p.damageSources().mobAttack(server.overworld().getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, p.getBoundingBox().inflate(12), net.minecraft.world.entity.LivingEntity::isAlive).get(0)), 2));
                    });
                    if (name.equals("hit") && kk == 60) KeyMapping.click(KeybindManager.ABILITY_1.getKey()); // (never again in this ultimate)
                    if (wake && kk == 420) mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f 0 10", at.x, at.y, at.z - 2.2));
                    if (wake && kk == 422) mc.options.setCameraType(CameraType.FIRST_PERSON);
                    if (fly && kk == 80) mc.player.connection.sendCommand("gamemode creative");
                    if (fly && kk == 84) mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f", at.x + 3, at.y + 5, at.z + 4));
                    if (fly && kk == 86) { // (0.154: nor do those who fly in creative get about in there)
                        serverRun(mc, server -> {
                            var p = server.getPlayerList().getPlayer(mc.player.getUUID());
                            p.getAbilities().mayfly = p.getAbilities().flying = true;
                            p.onUpdateAbilities();
                        });
                    }
                    if (fly && (kk % 40 == 15 || kk > 84 && kk < 125 && kk % 4 == 0)) BGBlades.LOGGER.info("void fly k={} flying={} y={}", kk, mc.player.getAbilities().flying, mc.player.getY() - at.y);
                    if (struck && kk >= 400) { // (none of it may do anything)
                        mc.options.keyUp.setDown(true);
                        if (kk == 400) mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                        if (kk == 410) mc.player.turn(900, 60); // (0.154: the camera goes round, they do not)
                        if (kk == 425) KeyMapping.click(mc.options.keyAttack.getKey());
                        if (kk == 412) KeyMapping.click(KeybindManager.DASH.getKey());
                        if (kk == 414) KeyMapping.click(mc.options.keyInventory.getKey());
                    }
                    if (name.equals("outside") && kk > 130 && kk % 40 == 0) KeyMapping.click(mc.options.keyAttack.getKey());
                    if (name.equals("outside") && kk == 200) mc.options.keyUp.setDown(true);
                    if (late) { // (0.164: the time of his ultimate runs out in there: C, X and C again, all black behind; then it breaks)
                        if (kk == 400) serverRun(mc, server -> dev.bgblades.combat.SrUltimateSystem.left(server.getPlayerList().getPlayer(mc.player.getUUID()), 20));
                        if (kk == 402) mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f 0 5", at.x, at.y, at.z));
                        if (kk == 430) KeyMapping.click(KeybindManager.ABILITY_2.getKey());
                        if (kk == 660) KeyMapping.click(KeybindManager.ABILITY_3.getKey());
                        KeyMapping.set(KeybindManager.ABILITY_3.getKey(), kk >= 660 && kk < 735);
                        if (kk == 892) serverRun(mc, server -> { // (outside of it the time simply ends)
                            dev.bgblades.combat.SrUltimateSystem.run(server.getPlayerList().getPlayer(mc.player.getUUID()));
                            dev.bgblades.combat.SrUltimateSystem.left(server.getPlayerList().getPlayer(mc.player.getUUID()), 12);
                        });
                        if (kk > 395 && kk % 10 == 0) BGBlades.LOGGER.info("void late k={} running={} bar={} action={} red={}", kk, dev.bgblades.client.hud.UltimateHud.running(), dev.bgblades.client.hud.UltimateHud.debug(), AnimationSystem.current(mc.player), dev.bgblades.client.fx.AkazaFx.cooldown(2));
                    }
                    boolean cut = false;
                    for (int x : new int[]{1, 2, 4, 6, 10, 20, 34, 37, 45, 60, 80, 100, 117, 119, 126, 134, 142, 143, 144, 160, 184, 194, 197, 200, 206, 212, 222, 226, 230, 235, 240, 250, 262, 271, 276, 285, 293, 296, 298, 301, 305, 320, 334, 340, 346, 352, 354, 362, 379, 382, 396, 400, 420}) cut |= kk == x;
                    if (film || struck || alone || wake) cut |= kk >= 176 && kk <= 194 || kk >= 96 && kk <= 160 && kk % 4 == 0 || kk >= 118 && kk <= 128 || kk >= 326 && kk < 396 && kk % 6 == 0 || kk >= 180 && kk <= 290 && kk % 2 == 0 || kk >= 326 && kk <= 344;
                    if (film) cut |= kk > 652 && kk < 740 && kk % 3 == 0 || kk > 432 && kk < 470 && kk % 2 == 0 || kk >= 190 && kk <= 300 && kk % 4 == 0 || kk > 430 && kk % 15 == 0 && kk < 620 || kk > 835 && kk < 1000 && (kk < 880 ? kk % 4 == 0 : kk % 20 == 0);
                    else if (name.equals("strip") || name.equals("hit")) cut = kk % 3 == 2;
                    else if (shots) cut = kk >= 155 && kk < 350; // (the fourth part, a picture a tick: to set two versions side by side)
                    else if (late) cut = kk > 395 && (kk % 10 == 0 || kk >= 660 && kk < 760 && kk % 3 == 0);
                    else if (first) cut &= kk < 50 || kk > 390;
                    else if (struck || alone) cut &= kk < 40 || kk > 110;
                    else cut = kk % 20 == 0 || kk > 160 && kk < 166 || kk > 40 && kk < 70 && kk % 8 == 0;
                    if (cut) shot(mc, String.format("void_%s_%03d", name, kk));
                    if (kk % 20 != 0 && (kk < 340 || kk > 396 || kk % 4 != 0)) return;
                    logLocal(mc, String.format(java.util.Locale.ROOT, "void %s k=%d him=%.2f,%.2f,%.2f yaw=%.0f body=%.0f stuck=%s cooldown=%d screen=%s [%s]", name, kk, mc.player.getX() - at.x, mc.player.getY() - at.y, mc.player.getZ() - at.z, mc.player.getYRot(), mc.player.yBodyRot,
                            dev.bgblades.client.fx.GojoVoidFx.stuck(mc.player), dev.bgblades.client.fx.AkazaFx.cooldown(0), mc.screen, dev.bgblades.client.fx.GojoVoidFx.debug() + " fps=" + mc.getFps() + " " + mc.getWindow().getWidth() + "x" + mc.getWindow().getHeight()));
                    serverRun(mc, server -> BGBlades.LOGGER.info("void {} server k={} [{}] same={}", name, kk, dev.bgblades.combat.GojoVoidSystem.debug(), voidHash(server.overworld(), mid) == was[0]));
                });
            }
            if (!film) {
                at(t + 32 + len, () -> serverRun(mc, server -> dev.bgblades.combat.GojoVoidSystem.breakAll()));
                for (int k : new int[]{36, 40, 46, 52, 58, 64, 70, 74, 80, 90}) at(t + k + len, () -> {
                    shot(mc, "void_" + name + "_x" + k);
                    logLocal(mc, String.format(java.util.Locale.ROOT, "void %s broken+%d him=%.2f,%.2f,%.2f look=%.0f body=%.0f stuck=%s", name, k - 32, mc.player.getX() - at.x, mc.player.getY() - at.y, mc.player.getZ() - at.z, mc.player.getYRot(), mc.player.yBodyRot, dev.bgblades.client.fx.GojoVoidFx.stuck(mc.player)));
                    if (wake) serverRun(mc, server -> server.overworld().getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, new net.minecraft.world.phys.AABB(at, at).inflate(20)).forEach(h -> BGBlades.LOGGER.info("void husk broken+{} {} {} noai={}", k - 32, String.format(java.util.Locale.ROOT, "%.2f", h.getX() - at.x), String.format(java.util.Locale.ROOT, "%.2f", h.getZ() - at.z), h.isNoAi())));
                });
                at(t + 150 + len, () -> serverRun(mc, server -> BGBlades.LOGGER.info("void {} server END [{}] same={}", name, dev.bgblades.combat.GojoVoidSystem.debug(), voidHash(server.overworld(), mid) == was[0])));
            }
            t += len + (film ? 40 : 156);
        }
        if (want.contains("escape")) {
            // how, and how many ticks after the wall has begun to grow (less than 0: while the strip is still on the screens)
            Object[][] ways = {{"walk", 0}, {"sprint", 0}, {"sprint", 5}, {"sprint", 10}, {"jumpsprint", 0}, {"jumpsprint", 8}, {"dash", 0}, {"dash", 5}, {"dash", 10}, {"dash", 20}, {"sprint", -20}, {"dash", -20}};
            for (Object[] w : ways) {
                final String how = (String) w[0];
                final int late = (Integer) w[1];
                at(t + 2, clean);
                at(t + 4, () -> {
                    mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                    mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f 90 0", at.x - 1, at.y, at.z));
                    mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "summon minecraft:husk %.2f %.2f %.2f {PersistenceRequired:1b,NoAI:1b}", at.x, at.y, at.z));
                });
                at(t + 12, () -> serverRun(mc, server -> server.overworld().getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, new net.minecraft.world.phys.AABB(at, at).inflate(3)).stream().findFirst().ifPresent(dev.bgblades.combat.GojoVoidSystem::act)));
                at(t + 12 + 39 + late, () -> {
                    mc.options.keyUp.setDown(true);
                    mc.options.keySprint.setDown(!how.equals("walk"));
                    mc.options.keyJump.setDown(how.equals("jumpsprint"));
                    if (how.equals("dash")) KeyMapping.click(KeybindManager.DASH.getKey());
                });
                // (as often as it answers)
                if (how.equals("dash")) for (int k = 6; 39 + late + k < 118; k += 6) at(t + 12 + 39 + late + k, () -> KeyMapping.click(KeybindManager.DASH.getKey()));
                at(t + 12 + 128, () -> BGBlades.LOGGER.info(String.format(java.util.Locale.ROOT, "ESCAPE %s after %d ticks: %.1f blocks away, %s [%s]", how, late, mc.player.position().distanceTo(at), dev.bgblades.client.fx.GojoVoidFx.stuck(mc.player) ? "CAUGHT" : "FREE", dev.bgblades.client.fx.GojoVoidFx.debug())));
                at(t + 12 + 130, clean);
                t += 245; // (all of it back, the dash ready again)
            }
        }
        return t;
    }

    /** 0.135 (=gojopush): the key pushes away whoever is within three blocks, without harm: on the flat (one stands farther off: he stays), off a
     *  platform twelve blocks high, and the player himself pushed off it (by a husk, as another player would). */
    private int gojoPushScene(Minecraft mc, int t, Vec3 at) {
        at(t, () -> {
            camReset(mc);
            character(mc, "gojo");
        });
        final int bx = Mth.floor(at.x), by = Mth.floor(at.y), bz = Mth.floor(at.z);
        for (int i = 0; i < 3; i++) {
            final int n = i;
            final double up = n == 0 ? 0 : 12;
            at(t + 4, () -> {
                mc.player.connection.sendCommand("kill @e[type=minecraft:husk]");
                mc.player.connection.sendCommand("gamemode survival");
                mc.player.connection.sendCommand("time set 18000");
                if (n == 1) mc.player.connection.sendCommand(String.format("fill %d %d %d %d %d %d minecraft:stone", bx - 3, by + 11, bz - 3, bx + 3, by + 11, bz + 3));
                mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f 12 8", at.x + (n == 2 ? 2 : 0), at.y + up, at.z));
                serverRun(mc, server -> dev.bgblades.combat.SrUltimateSystem.stop(server.getPlayerList().getPlayer(mc.player.getUUID())));
            });
            at(t + 14, () -> {
                double[][] who = n == 0 ? new double[][]{{1.0, 0}, {0, 2.0}, {-2.8, 0}, {0, -3.8}} : n == 1 ? new double[][]{{2.0, 0}, {0, -2.5}} : new double[][]{{0, 0}};
                for (double[] w : who) mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "summon minecraft:husk %.3f %.3f %.3f {PersistenceRequired:1b,NoAI:1b}", at.x + w[0], at.y + up, at.z + w[1]));
                if (n < 2) mc.player.connection.sendCommand("bgblades ultimate 100");
            });
            for (int k = 0; k <= 60; k += 6) {
                final int kk = k;
                at(t + 28 + k, () -> logLocal(mc, String.format(java.util.Locale.ROOT, "push %s k=%d player hp=%.1f at %.2f,%.2f,%.2f husks=%s", new String[]{"flat", "cliff", "player"}[n], kk, mc.player.getHealth(), mc.player.getX() - at.x, mc.player.getY() - at.y, mc.player.getZ() - at.z,
                        mc.level.getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, mc.player.getBoundingBox().inflate(30)).stream().map(h -> String.format(java.util.Locale.ROOT, "%.1f %.2f,%.2f,%.2f", h.getHealth(), h.getX() - at.x, h.getY() - at.y, h.getZ() - at.z)).toList())));
            }
            at(t + 29, () -> {
                if (n < 2) KeyMapping.click(KeybindManager.ULTIMATE.getKey());
                else serverRun(mc, server -> {
                    var p = server.getPlayerList().getPlayer(mc.player.getUUID());
                    for (var h : p.level().getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, p.getBoundingBox().inflate(4))) dev.bgblades.combat.SrUltimateSystem.push(h);
                });
            });
            // (the film runs to its end before the next one)
            t += n < 2 ? 470 : 100;
        }
        at(t, () -> mc.player.connection.sendCommand(String.format("fill %d %d %d %d %d %d minecraft:air", bx - 3, by + 11, bz - 3, bx + 3, by + 11, bz + 3)));
        return t + 4;
    }

    /** Another player's head during it: up after him, to the ball in the sky, down the column, after him again. {tick, height he looks at (99 = Gojo)}. */
    private static final double[][] LOOKS = {{0, 99}, {154, 99}, {166, 27}, {180, 27}, {192, 15}, {226, 13}, {250, 11}, {264, 99}, {440, 99}};

    private static void watch(Minecraft mc, Vec3 at, int k) {
        if (!(mc.getCameraEntity() instanceof net.minecraft.world.entity.decoration.ArmorStand cam)) return;
        int i = 0;
        while (i < LOOKS.length - 2 && k >= LOOKS[i + 1][0]) i++;
        double him = mc.player.getY() - at.y + 1.2, a = LOOKS[i][1] == 99 ? him : LOOKS[i][1], b = LOOKS[i + 1][1] == 99 ? him : LOOKS[i + 1][1], u = Mth.clamp((k - LOOKS[i][0]) / (LOOKS[i + 1][0] - LOOKS[i][0]), 0, 1);
        double y = Mth.lerp(u * u * (3 - 2 * u), a, b);
        // (he walks back while Gojo rises, and comes nearer again at the end)
        double go = Mth.clamp((k - 85) / 65.0, 0, 1) - Mth.clamp((k - 285) / 85.0, 0, 1), far = Mth.lerp(go * go * (3 - 2 * go), 8, 26);
        cam.xo = cam.xOld = cam.getX();
        cam.yo = cam.yOld = cam.getY();
        cam.zo = cam.zOld = cam.getZ();
        cam.setPos(at.x - 0.58 * far, at.y, at.z + 0.814 * far);
        Vec3 d = at.add(0, y, 0).subtract(cam.getEyePosition());
        float pitch = (float) -(Mth.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)) * Mth.RAD_TO_DEG);
        cam.xRotO = cam.getXRot();
        cam.setXRot(cam.getXRot() + 0.45f * (pitch - cam.getXRot()));
    }

    /** 0.92: Gojo's counter: nobody strikes; struck, from behind, in first person, from the front; seen from outside, the one who struck dying of it; a low
     *  ceiling and a wall; struck after the window. */
    private int gojoGScene(Minecraft mc, int t, Vec3 at) {
        at(t, () -> {
            dev.bgblades.config.CombatConfig.get().gojoS4CooldownTicks = 20;
            dev.bgblades.config.CombatConfig.get().gojoS4MissCooldownTicks = 20;
            camReset(mc);
            character(mc, "gojo");
        });
        String[] names = {"none", "back", "first", "front", "outside", "low", "late", "struck", "struck1", "film"}; // (0.214: film = every tick, for a comparison)
        final String some = System.getenv("BGCOMBAT_AUTOTEST_CASES"); // (e.g. "none,back": only those)
        for (int i = 0; i < names.length; i++) {
            final int n = i;
            if (some == null ? i == 7 || i == 9 : !java.util.Arrays.asList(some.split(",")).contains(names[i])) continue;
            final double[] was = new double[5];
            final int bx = Mth.floor(at.x), by = Mth.floor(at.y), bz = Mth.floor(at.z);
            at(t + 2, () -> {
                camReset(mc);
                mc.options.hideGui = false;
                mc.options.setCameraType(n == 2 || n == 8 ? CameraType.FIRST_PERSON : n == 3 ? CameraType.THIRD_PERSON_FRONT : CameraType.THIRD_PERSON_BACK);
                mc.player.connection.sendCommand("kill @e[type=minecraft:husk]");
                mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f 12 8", at.x, at.y, at.z));
                if (n == 5 || n == 6) {
                    mc.player.connection.sendCommand(String.format("fill %d %d %d %d %d %d minecraft:%s", bx - 3, by + 3, bz - 3, bx + 3, by + 3, bz + 6, n == 5 ? "glass" : "air"));
                    mc.player.connection.sendCommand(String.format("fill %d %d %d %d %d %d minecraft:%s", bx - 3, by, bz - 4, bx + 3, by + 3, bz - 4, n == 5 ? "stone" : "air"));
                }
            });
            at(t + 24, () -> {
                mc.gui.getChat().clearMessages(false);
                mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "summon minecraft:husk %.3f %.3f %.3f {PersistenceRequired:1b,NoAI:%db,Rotation:[180f,0f],"
                        + "Attributes:[{Name:\"generic.max_health\",Base:200},{Name:\"generic.movement_speed\",Base:0}],Health:%df}", at.x, at.y, at.z + 2.2, 1, n == 4 ? 40 : 200));
                if (n == 4) camFollow(mc, new Vec3(-8.0, 2.2, 2.0));
            });
            at(t + 30, () -> mc.gui.getChat().clearMessages(false));
            at(t + 33, () -> {
                net.minecraft.client.Camera c = mc.gameRenderer.getMainCamera();
                was[0] = c.getPosition().x - mc.player.getX();
                was[1] = c.getPosition().y - mc.player.getY();
                was[2] = c.getPosition().z - mc.player.getZ();
                was[3] = c.getYRot();
                was[4] = c.getXRot();
                if (n == 4) dev.bgblades.config.CombatConfig.get().cinematicCamera = false;
                if (n < 7 || n == 9) KeyMapping.click(KeybindManager.ABILITY_4.getKey());
                else serverRun(mc, server -> { // 0.96: he is the one it is done to: the husk counters him
                    var p = server.getPlayerList().getPlayer(mc.player.getUUID());
                    for (var h : p.level().getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, p.getBoundingBox().inflate(8))) dev.bgblades.combat.GojoCounterSystem.act(h, p);
                });
            });
            if (n == 6) at(t + 26, () -> mc.player.connection.sendCommand("gamemode survival"));
            if (n == 6) at(t + 66, () -> mc.player.connection.sendCommand("gamemode creative"));
            if (n > 0 && n < 7 || n == 9) at(t + 34 + (n == 6 ? 19 : 9), () -> mc.player.connection.sendCommand("damage @s 3 minecraft:mob_attack by @e[type=minecraft:husk,limit=1]"));
            int len = n == 0 || n == 6 ? 34 : 160;
            for (int k = 0; k < len; k++) {
                final int kk = k;
                at(t + 34 + k, () -> {
                    if (kk == 2) mc.gui.getChat().clearMessages(false);
                    boolean all = n == 9 || n == 1 && (kk < 38 || kk < 78 && kk % 4 == 0 || kk >= 78 && kk < 120 || kk % 3 == 0) || n == 0 && kk % 3 == 0;
                    if (all || (n == 2 || n == 3) && kk > 122 && kk % 3 == 0 || n == 5 && kk % 12 == 0 || n == 7 && kk % 4 == 0 || n == 7 && kk > 76 && kk < 104 || n == 8 && kk > 112 && kk % 3 == 0 || n > 1 && kk % 10 == 5) shot(mc, "gojog_" + names[n] + "_t" + kk);
                    if (kk % 6 != 0) return;
                    net.minecraft.client.Camera c = mc.gameRenderer.getMainCamera();
                    logLocal(mc, String.format(java.util.Locale.ROOT, "gojog %s k=%d action=%s film=%s contour=%.2f busy=%s hp=%.1f off=(%.2f,%.2f,%.2f yaw %.1f pitch %.1f) him=%.2f,%.2f,%.2f husk=%s", names[n], kk, AnimationSystem.current(mc.player), CamLock.filming(),
                            dev.bgblades.client.fx.GuardFx.shown(mc.player), dev.bgblades.client.fx.AkazaFx.isBusy(mc.player), mc.player.getHealth(),
                            c.getPosition().x - mc.player.getX() - was[0], c.getPosition().y - mc.player.getY() - was[1], c.getPosition().z - mc.player.getZ() - was[2], Mth.wrapDegrees(c.getYRot() - was[3]), c.getXRot() - was[4],
                            mc.player.getX() - at.x, mc.player.getY() - at.y, mc.player.getZ() - at.z,
                            mc.level.getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, mc.player.getBoundingBox().inflate(16)).stream()
                                    .map(h -> String.format(java.util.Locale.ROOT, "%.1f %.2f,%.2f,%.2f", h.getHealth(), h.getX() - at.x, h.getY() - at.y, h.getZ() - at.z)).toList()));
                });
            }
            at(t + 34 + len, () -> dev.bgblades.config.CombatConfig.get().cinematicCamera = true);
            t += 38 + len;
        }
        return t;
    }

    /** 0.85: Gojo's Z, from each of the three views (the camera must end where it was), seen by somebody else, one that kills, one at nobody. */
    /** 0.88: Gojo's second ability: the film from behind, in first person; from outside, the target dying of it; a wall behind the target; nobody there. */
    private int gojoXScene(Minecraft mc, int t, Vec3 at) {
        at(t, () -> {
            dev.bgblades.config.CombatConfig.get().gojoS2CooldownTicks = 20;
            dev.bgblades.config.CombatConfig.get().gojoS3CooldownTicks = 24;
            // 0.216: BGCOMBAT_AUTOTEST_FLASH=true: every one ends in black lightning
            dev.bgblades.combat.BlackFlash.forced = "true".equals(System.getenv("BGCOMBAT_AUTOTEST_FLASH"));
            BGBlades.LOGGER.info("black flash tried: {}", dev.bgblades.combat.BlackFlash.tried(400000));
            camReset(mc);
            character(mc, "gojo");
        });
        String[] names = {"back", "first", "outside", "wall", "miss", "struck", "red", "redfirst", "redfront", "redoutside", "redwall", "redkill", "redstruck", "redno", "watch", "redwatch", "film"}; // (0.201: film = every tick, for a comparison)
        final String some = System.getenv("BGCOMBAT_AUTOTEST_CASES");
        for (int i = 0; i < names.length; i++) {
            if (some != null && !java.util.Arrays.asList(some.split(",")).contains(names[i])) continue;
            if (i >= 6 && i < 16) { // 0.136: the red variant
                t = redScene(mc, t, at, names[i]);
                continue;
            }
            final int n = i;
            final double[] was = new double[5];
            at(t + 2, () -> {
                camReset(mc);
                mc.options.hideGui = false;
                mc.options.setCameraType(n == 1 ? CameraType.FIRST_PERSON : CameraType.THIRD_PERSON_BACK);
                mc.player.connection.sendCommand("kill @e[type=minecraft:husk]");
                mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f 0 8", at.x, at.y, at.z));
                if (n == 3 || n == 4) mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "fill %d %d %d %d %d %d minecraft:%s", Mth.floor(at.x) - 2, Mth.floor(at.y), Mth.floor(at.z) + 5, Mth.floor(at.x) + 2,
                        Mth.floor(at.y) + 3, Mth.floor(at.z) + 5, n == 3 ? "stone" : "air"));
            });
            at(t + 24, () -> {
                mc.gui.getChat().clearMessages(false);
                if (n != 4) mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "summon minecraft:husk %.3f %.3f %.3f {PersistenceRequired:1b,NoAI:1b,Rotation:[180f,0f],"
                        + "Attributes:[{Name:\"generic.max_health\",Base:200},{Name:\"generic.movement_speed\",Base:0}],Health:%df}", at.x, at.y, at.z + 2.4, n == 2 ? 40 : 200));
                if (n == 2) camFollow(mc, new Vec3(-7.0, 1.4, 4.0));
            });
            at(t + 30, () -> mc.gui.getChat().clearMessages(false));
            at(t + 33, () -> {
                net.minecraft.client.Camera c = mc.gameRenderer.getMainCamera();
                was[0] = c.getPosition().x - mc.player.getX();
                was[1] = c.getPosition().y - mc.player.getY();
                was[2] = c.getPosition().z - mc.player.getZ();
                was[3] = c.getYRot();
                was[4] = c.getXRot();
                if (n == 2) dev.bgblades.config.CombatConfig.get().cinematicCamera = false;
                if (n < 5 || n == 16) KeyMapping.click(KeybindManager.ABILITY_2.getKey());
                else serverRun(mc, server -> { // 0.97: he is the one it is done to, by the husk
                    var p = server.getPlayerList().getPlayer(mc.player.getUUID());
                    for (var h : p.level().getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, p.getBoundingBox().inflate(8))) dev.bgblades.combat.GojoPullSystem.act(h, p);
                });
            });
            int len = n == 4 ? 34 : 222;
            for (int k = 0; k < len; k++) {
                final int kk = k;
                at(t + 34 + k, () -> {
                    boolean all = n == 0 && (kk < 58 ? kk % 2 == 0 : kk < 124 ? kk % 2 == 0 : kk < 152 ? kk % 4 == 0 : kk < 200);
                    if (all || n == 16 && kk < 206 || n == 1 && kk > 168 && kk < 200 && kk % 3 == 0 || n > 0 && n < 16 && kk % 10 == 5) shot(mc, "gojox_" + names[n] + "_t" + kk);
                    if ((n == 0 || n == 5 || n == 16) && kk > 70 && kk < 160) mc.level.getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, mc.player.getBoundingBox().inflate(16)).stream().findFirst()
                            .ifPresent(h -> BGBlades.LOGGER.info(String.format(java.util.Locale.ROOT, "pull %s k=%d d=%.3f", names[n], kk, h.distanceTo(mc.player))));
                    if (kk > 156 && kk % 6 == 0) BGBlades.LOGGER.info("black flash {} k={} sound: {}", names[n], kk, dev.bgblades.client.fx.SrFilmSound.state());
                    if (kk == 0 || kk == 200) serverRun(mc, server -> BGBlades.LOGGER.info("black flash {} k={} chance of the last: {} for the next: {}", names[n], kk, dev.bgblades.combat.BlackFlash.last, dev.bgblades.combat.BlackFlash.chance(server.getPlayerList().getPlayer(mc.player.getUUID()))));
                    if (kk % 6 != 0) return;
                    net.minecraft.client.Camera c = mc.gameRenderer.getMainCamera();
                    logLocal(mc, String.format(java.util.Locale.ROOT, "gojox %s k=%d action=%s film=%s off=(%.2f,%.2f,%.2f yaw %.1f pitch %.1f) z=%.2f husk=%s", names[n], kk, AnimationSystem.current(mc.player), CamLock.filming(),
                            c.getPosition().x - mc.player.getX() - was[0], c.getPosition().y - mc.player.getY() - was[1], c.getPosition().z - mc.player.getZ() - was[2], Mth.wrapDegrees(c.getYRot() - was[3]), c.getXRot() - was[4], mc.player.getZ() - at.z,
                            mc.level.getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, mc.player.getBoundingBox().inflate(16)).stream()
                                    .map(h -> String.format(java.util.Locale.ROOT, "%.1f %.2f,%.2f,%.2f", h.getHealth(), h.getX() - at.x, h.getY() - at.y, h.getZ() - at.z)).toList()));
                });
            }
            at(t + 34 + len, () -> dev.bgblades.config.CombatConfig.get().cinematicCamera = true);
            t += 38 + len;
        }
        return t;
    }

    /** 0.218: BGCOMBAT_AUTOTEST_LINE=true with gojox: used on the move, from the side, body to body, after M1s, over steps: does the target
     *  stay in the line of the film and turned to him? (lines "line ...": every tick, where it is on this client and on the server) */
    private int gojoXLineScene(Minecraft mc, int t, Vec3 at) {
        at(t, () -> {
            dev.bgblades.config.CombatConfig.get().gojoS2CooldownTicks = 20;
            dev.bgblades.combat.BlackFlash.forced = false;
            camReset(mc);
            character(mc, "gojo");
        });
        String[] names = {"run", "strafe", "near", "side", "m1", "up", "down", "wall", "back"};
        double[][] husk = {{0.4, 4.2}, {0.5, 1.3}, {0.25, 0.5}, {2.0, 1.2}, {0, 1.6}, {0, 2.4}, {0, 2.0}, {0.8, 2.0}, {-0.3, 1.8}};
        final String some = System.getenv("BGCOMBAT_AUTOTEST_CASES");
        for (int i = 0; i < names.length; i++) {
            final String name = names[i];
            if (some != null && !java.util.Arrays.asList(some.split(",")).contains(name)) continue;
            final double hx = husk[i][0], hz = husk[i][1];
            final boolean awake = name.equals("run") || name.equals("near") || name.equals("m1") || name.equals("back");
            final int x = Mth.floor(at.x), y = Mth.floor(at.y), z = Mth.floor(at.z);
            final double up = name.equals("down") ? 2 : 0;
            at(t + 2, () -> {
                camReset(mc);
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                mc.player.connection.sendCommand("time set midnight"); // (a husk does not burn, but let it be the same for all)
                mc.player.connection.sendCommand("time set noon");
                mc.player.connection.sendCommand("kill @e[type=minecraft:husk]");
                mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "fill %d %d %d %d %d %d minecraft:air", x - 6, y, z - 4, x + 6, y + 4, z + 14));
                if (name.equals("up")) for (int q = 0; q < 3; q++)
                    mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "fill %d %d %d %d %d %d minecraft:stone", x - 4, y + q, z + 4 + q * 2, x + 4, y + q, z + 13));
                if (name.equals("down")) mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "fill %d %d %d %d %d %d minecraft:stone", x - 4, y, z - 3, x + 4, y + 1, z + 3));
                if (name.equals("wall")) mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "fill %d %d %d %d %d %d minecraft:stone", x - 4, y, z + 7, x + 4, y + 3, z + 7));
                mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f 0 8", at.x, at.y + up, at.z));
            });
            at(t + 20, () -> mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "summon minecraft:husk %.3f %.3f %.3f {PersistenceRequired:1b,%sRotation:[180f,0f],"
                    + "Attributes:[{Name:\"generic.max_health\",Base:200}],Health:200f}", at.x + hx, at.y + up, at.z + hz, awake ? "" : "NoAI:1b,")));
            at(t + 27, () -> {
                mc.gui.getChat().clearMessages(false);
                if (name.equals("run")) mc.options.keyUp.setDown(true);
                if (name.equals("run")) mc.options.keyLeft.setDown(true);
                if (name.equals("strafe")) mc.options.keyRight.setDown(true);
                if (name.equals("back")) mc.options.keyDown.setDown(true);
                if (name.equals("m1")) KeyMapping.click(mc.options.keyAttack.getKey());
            });
            int press = name.equals("m1") ? 41 : 32;
            at(t + press, () -> KeyMapping.click(KeybindManager.ABILITY_2.getKey()));
            at(t + press + 6, () -> {
                for (KeyMapping k : new KeyMapping[]{mc.options.keyUp, mc.options.keyLeft, mc.options.keyRight, mc.options.keyDown}) k.setDown(false);
            });
            final int far = up > 0 || name.equals("up") || name.equals("wall") ? 190 : 112; // (the others are over once it has been drawn to him)
            for (int k = 0; k < far; k++) {
                at(t + press + 1 + k, () -> {
                    double[] line = dev.bgblades.client.fx.GojoPullFx.line(mc.player.getId());
                    var h = mc.level.getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, mc.player.getBoundingBox().inflate(24)).stream().findFirst().orElse(null);
                    if (line == null || h == null) return;
                    int tick = (int) line[3];
                    if (tick == 1 || tick == 30 || tick == 44 || tick == 64 || tick >= 69 && tick < 86 && tick % 5 == 0 || tick == 97 || tick == 150) shot(mc, "line_" + name + "_t" + tick);
                    float face = (float) (Mth.atan2(-line[1], -line[0]) * Mth.RAD_TO_DEG) - 90f;
                    Vec3 d = h.position().subtract(mc.player.position());
                    final String here = String.format(java.util.Locale.ROOT, "t=%d away=%.2f want=%.2f lat=%.2f dy=%.2f body=%.1f bodyO=%.1f head=%.1f his=%.1f", tick, d.x * line[0] + d.z * line[1], line[2], -d.x * line[1] + d.z * line[0], d.y,
                            Mth.wrapDegrees(h.yBodyRot - face), Mth.wrapDegrees(h.yBodyRotO - face), Mth.wrapDegrees(h.yHeadRot - face), Mth.wrapDegrees(mc.player.yBodyRot - face - 180));
                    final int id = h.getId();
                    serverRun(mc, server -> {
                        var p = server.getPlayerList().getPlayer(mc.player.getUUID());
                        if (!(p.level().getEntity(id) instanceof net.minecraft.world.entity.LivingEntity s)) return;
                        Vec3 q = s.position().subtract(p.position());
                        BGBlades.LOGGER.info(String.format(java.util.Locale.ROOT, "line %s %s | server away=%.2f lat=%.2f dy=%.2f body=%.1f", name, here, q.x * line[0] + q.z * line[1], -q.x * line[1] + q.z * line[0], q.y, Mth.wrapDegrees(s.yBodyRot - face)));
                    });
                });
            }
            t += press + far + 6;
        }
        return t;
    }

    /** 0.136: the red variant of the X: from the three views (the camera must end behind him again), from outside, a wall behind the target, one that dies of it,
     *  done to the player; "redno" = the key too early: nothing more must come of it. */
    private int redScene(Minecraft mc, int t, Vec3 at, String name) {
        final double[] was = new double[5];
        final int cut = dev.bgblades.combat.GojoRedSystem.CUT, len = cut + dev.bgblades.combat.GojoRedSystem.FREE + 20;
        final boolean outside = name.equals("redoutside"), struck = name.equals("redstruck"), wall = name.equals("redwall"), watch = name.endsWith("watch"); // (watch: a husk does it to another one, he looks on)
        at(t + 2, () -> {
            camReset(mc);
            mc.options.hideGui = false;
            mc.options.setCameraType(name.equals("redfirst") ? CameraType.FIRST_PERSON : name.equals("redfront") ? CameraType.THIRD_PERSON_FRONT : CameraType.THIRD_PERSON_BACK);
            mc.player.connection.sendCommand("kill @e[type=minecraft:husk]");
            mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f 0 8", at.x, at.y, at.z));
            mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "fill %d %d %d %d %d %d minecraft:%s", Mth.floor(at.x) - 2, Mth.floor(at.y), Mth.floor(at.z) + 5, Mth.floor(at.x) + 2,
                    Mth.floor(at.y) + 3, Mth.floor(at.z) + 5, wall ? "stone" : "air"));
        });
        at(t + 24, () -> {
            mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "summon minecraft:husk %.3f %.3f %.3f {PersistenceRequired:1b,NoAI:1b,Rotation:[180f,0f],"
                    + "Attributes:[{Name:\"generic.max_health\",Base:200},{Name:\"generic.movement_speed\",Base:0}],Health:%df}", at.x, at.y, at.z + 2.4, name.equals("redkill") ? 110 : 200));
            if (outside) camAt(mc, at.add(-9.0, 1.4, 8.0), at.add(0, 1, 7));
            if (watch) {
                mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "summon minecraft:husk %.3f %.3f %.3f {PersistenceRequired:1b,NoAI:1b,Rotation:[0f,0f]}", at.x, at.y, at.z));
                mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f -90 5", at.x - 9, at.y, at.z + 6));
                camAt(mc, at.add(-9.0, 1.4, 6.0), at.add(0, 1, 6));
            }
        });
        at(t + 30, () -> mc.gui.getChat().clearMessages(false));
        at(t + 33, () -> {
            net.minecraft.client.Camera c = mc.gameRenderer.getMainCamera();
            was[0] = c.getPosition().distanceTo(mc.player.getEyePosition());
            was[1] = c.getXRot();
            if (outside) dev.bgblades.config.CombatConfig.get().cinematicCamera = false;
            if (watch) serverRun(mc, server -> {
                var p = server.getPlayerList().getPlayer(mc.player.getUUID());
                var two = p.level().getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, p.getBoundingBox().inflate(16));
                two.sort(java.util.Comparator.comparingDouble(net.minecraft.world.entity.Entity::getZ));
                if (two.size() == 2) dev.bgblades.combat.GojoPullSystem.act(two.get(0), two.get(1));
            });
            else if (struck) serverRun(mc, server -> {
                var p = server.getPlayerList().getPlayer(mc.player.getUUID());
                for (var h : p.level().getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, p.getBoundingBox().inflate(8))) dev.bgblades.combat.GojoPullSystem.act(h, p);
            });
            else if (outside) dev.bgblades.network.NetworkManager.sendToServer(new dev.bgblades.network.NetworkManager.AbilityMsg(1, 9100));
            else KeyMapping.click(KeybindManager.ABILITY_2.getKey());
        });
        at(t + 33 + dev.bgblades.combat.GojoPullSystem.PUNCH + (name.equals("redno") ? -33 : 7), () -> {
            if (name.equals("watch")) return;
            if (struck || watch) serverRun(mc, server -> server.getAllLevels().forEach(l -> l.getEntities(net.minecraft.world.entity.EntityType.HUSK, h -> true).forEach(dev.bgblades.combat.GojoRedSystem::act)));
            else if (outside) dev.bgblades.network.NetworkManager.sendToServer(new dev.bgblades.network.NetworkManager.AbilityMsg(dev.bgblades.combat.GojoRedSystem.ASK, 9101));
            else KeyMapping.click(KeybindManager.ABILITY_3.getKey());
        });
        // (he tries to walk off: he must not get anywhere before FREE)
        if (struck) at(t + 34 + cut + 60, () -> mc.options.keyUp.setDown(true));
        if (struck) at(t + 34 + len, () -> mc.options.keyUp.setDown(false));
        for (int k = watch || struck ? 70 : 150; k < len; k++) {
            final int kk = k, e = k - cut;
            at(t + 34 + k, () -> {
                boolean film = e >= 30 && e < 85, all = name.equals("red") ? e >= -4 && (film || e >= 0 && e < 15 || e % 2 == 0 || e > 82 && e < 100) : e % 9 == 0 || (outside || wall) && e > 0 && e % 4 == 0 || (watch || struck) && e % 3 == 0;
                if (e >= -6 && e < 80 && e % 5 == 0) BGBlades.LOGGER.info("black flash {} e={} sound: {}", name, e, dev.bgblades.client.fx.SrFilmSound.state());
                if (all) shot(mc, String.format("%s_e%03d", name, e));
                if (watch && kk < 130) { // (0.213: how far apart the two are, every tick)
                    var two = mc.level.getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, mc.player.getBoundingBox().inflate(24));
                    if (two.size() == 2) BGBlades.LOGGER.info(String.format(java.util.Locale.ROOT, "pull %s k=%d d=%.3f", name, kk, two.get(0).distanceTo(two.get(1))));
                }
                if (kk % 5 != 0) return;
                net.minecraft.client.Camera c = mc.gameRenderer.getMainCamera();
                logLocal(mc, String.format(java.util.Locale.ROOT, "%s e=%d action=%s film=%s cam=%.2f/%.2f pitch %.1f/%.1f yaw=%.1f him=%.2f,%.2f,%.2f cdX=%d cdC=%d [%s] husk=%s", name, e, AnimationSystem.current(mc.player), CamLock.filming(),
                        c.getPosition().distanceTo(mc.player.getEyePosition()), was[0], c.getXRot(), was[1], Mth.wrapDegrees(mc.player.getYRot()), mc.player.getX() - at.x, mc.player.getY() - at.y, mc.player.getZ() - at.z,
                        dev.bgblades.client.fx.AkazaFx.cooldown(1), dev.bgblades.client.fx.AkazaFx.cooldown(2), dev.bgblades.client.fx.GojoRedFx.debug(),
                        mc.level.getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, mc.player.getBoundingBox().inflate(24)).stream()
                                .map(h -> String.format(java.util.Locale.ROOT, "%.1f %.2f,%.2f,%.2f", h.getHealth(), h.getX() - at.x, h.getY() - at.y, h.getZ() - at.z)).toList()));
            });
        }
        at(t + 34 + len, () -> dev.bgblades.config.CombatConfig.get().cinematicCamera = true);
        // (both have to be ready again before the next one: they are short here)
        return t + 60 + len;
    }

    /** 0.126: Gojo's third ability: held and let go from behind, in first person, from outside (the target dying of it); against a wall; into
     *  the sky; a mere tap of the key; struck out of it; done to the player by a husk. 0.162: without the ultimate it goes off by itself;
     *  BGCOMBAT_AUTOTEST_ULT=true = the one of the ultimate. aside / wide = the husk beside the line, as far as it still bends to / too far;
     *  near / apart = a husk holds it 2.5 / 4.5 blocks from the player (does the view tremble). */
    private int gojoCScene(Minecraft mc, int t, Vec3 at) {
        final boolean ult = "true".equals(System.getenv("BGCOMBAT_AUTOTEST_ULT"));
        at(t, () -> {
            String size = System.getenv("BGCOMBAT_AUTOTEST_SIZE");
            if (size != null) mc.getWindow().setWindowed(Integer.parseInt(size.split("x")[0]), Integer.parseInt(size.split("x")[1]));
            dev.bgblades.config.CombatConfig.get().gojoS3CooldownTicks = 20;
            dev.bgblades.config.CombatConfig.get().gojoS3MissCooldownTicks = 10;
            camReset(mc);
            character(mc, "gojo");
        });
        final int[] fov = {70};
        String[] names = {"back", "first", "outside", "wall", "sky", "tap", "broken", "struck", "turn", "up", "down", "close", "aside", "wide", "near", "apart", "front", "night", "hurt", "film"}; // (close: held for six seconds, seen from near the sphere; 0.219: film = from behind, every tick of it, for a comparison)
        for (int i = 0; i < names.length; i++) {
            final int n = i, up = n == 5 ? 2 : ult ? n == 11 ? 150 : 90 : 34;
            if (System.getenv("BGCOMBAT_AUTOTEST_CASES") != null && !java.util.Arrays.asList(System.getenv("BGCOMBAT_AUTOTEST_CASES").split(",")).contains(names[i])) continue;
            at(t + 2, () -> {
                camReset(mc);
                mc.options.hideGui = false;
                mc.options.setCameraType(n == 1 ? CameraType.FIRST_PERSON : n == 16 ? CameraType.THIRD_PERSON_FRONT : CameraType.THIRD_PERSON_BACK);
                if (n >= 17) mc.player.connection.sendCommand(n == 17 ? "time set midnight" : "time set noon");
                mc.player.connection.sendCommand("kill @e[type=minecraft:husk]");
                mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f 0 %d", at.x, at.y, at.z, n == 4 || n == 9 ? -40 : n == 10 ? 25 : 2));
                if (n == 3 || n == 4) mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "fill %d %d %d %d %d %d minecraft:%s", Mth.floor(at.x) - 2, Mth.floor(at.y), Mth.floor(at.z) + 10, Mth.floor(at.x) + 2,
                        Mth.floor(at.y) + 3, Mth.floor(at.z) + 10, n == 3 ? "stone" : "air"));
            });
            at(t + 24, () -> {
                if (n != 3 && n != 4) mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "summon minecraft:husk %.3f %.3f %.3f {PersistenceRequired:1b,NoAI:1b,Rotation:[180f,0f],"
                        + "Attributes:[{Name:\"generic.max_health\",Base:200},{Name:\"generic.movement_speed\",Base:0}],Health:%df}", at.x - (n == 8 ? 11 : n == 12 ? ult ? 3.4 : 1.1 : n == 13 ? ult ? 6 : 3.4 : 0), at.y, at.z + (n == 2 ? 6 : n == 8 ? 0 : n == 14 ? 2.5 : n == 15 ? 4.5 : 12), n == 2 ? 40 : 200));
                if (n == 11) {
                    camAt(mc, at.add(-0.95, -0.38, 1.61), at.add(-0.30, 1.35, 1.0));
                    mc.options.hideGui = true;
                    fov[0] = mc.options.fov().get();
                    mc.options.fov().set(42);
                }
                else if (n == 2 || n > 8 && n < 12) camFollow(mc, new Vec3(4.6, 0.9, 1.6));
            });
            final boolean husks = n == 7 || n == 14 || n == 15;
            // struck by a husk and pushed: in the film, in the second after it, after that (then it must end)
            if (n == 18) {
                at(t + 28, () -> {
                    mc.player.connection.sendCommand("gamemode survival");
                    mc.player.connection.sendCommand("effect clear @s minecraft:resistance");
                });
                for (int k : new int[]{10, 25, 45, 64, 76}) at(t + 33 + k, () -> serverRun(mc, server -> {
                    var p = server.getPlayerList().getPlayer(mc.player.getUUID());
                    var by = p.level().getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, p.getBoundingBox().inflate(40)).stream().findFirst().orElse(null);
                    p.invulnerableTime = 0;
                    boolean hurt = p.hurt(p.damageSources().mobAttack(by), 3);
                    p.knockback(1.5, 1, 0);
                    p.hurtMarked = true;
                    dev.bgblades.BGBlades.LOGGER.info("[autotest] gojoc hurt k={} got through={} busy={} cooldown={}", k, hurt, dev.bgblades.combat.GojoShotSystem.isBusy(p), dev.bgblades.combat.GojoShotSystem.cooldownLeft(p));
                }));
                at(t + 33 + up + 10, () -> mc.player.connection.sendCommand("gamemode creative"));
            }
            at(t + 4, () -> serverRun(mc, server -> {
                var p = server.getPlayerList().getPlayer(mc.player.getUUID());
                if (ult) dev.bgblades.combat.SrUltimateSystem.run(p);
                else dev.bgblades.combat.SrUltimateSystem.stop(p);
            }));
            at(t + 30, () -> mc.gui.getChat().clearMessages(false));
            at(t + 33, () -> {
                if (!husks) {
                    KeyMapping.click(KeybindManager.ABILITY_3.getKey());
                    KeyMapping.set(KeybindManager.ABILITY_3.getKey(), true);
                } else serverRun(mc, server -> {
                    var p = server.getPlayerList().getPlayer(mc.player.getUUID());
                    for (var h : p.level().getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, p.getBoundingBox().inflate(16))) dev.bgblades.combat.GojoShotSystem.act(h, p, ult);
                });
            });
            if (n == 7) {
                at(t + 28, () -> mc.player.connection.sendCommand("gamemode survival"));
                at(t + 34 + up + 42, () -> mc.player.connection.sendCommand("gamemode creative"));
            }
            // turned by a quarter while he holds it: the one beside him must be hit
            if (n == 8) for (int k = 0; k < 18; k++) at(t + 33 + 10 + k, () -> mc.player.setYRot(mc.player.getYRot() + 5));
            if (n == 6) at(t + 33 + (ult ? 80 : 10), () -> serverRun(mc, server -> {
                var p = server.getPlayerList().getPlayer(mc.player.getUUID());
                var s = dev.bgblades.combat.state.CombatStates.get(p);
                s.setType(dev.bgblades.combat.state.CombatStateType.HITSTUN, 12);
                s.selfDirty = true;
            }));
            at(t + 33 + up, () -> {
                if (!husks) KeyMapping.set(KeybindManager.ABILITY_3.getKey(), false);
                else serverRun(mc, server -> {
                    var p = server.getPlayerList().getPlayer(mc.player.getUUID());
                    for (var h : p.level().getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, p.getBoundingBox().inflate(16))) dev.bgblades.combat.GojoShotSystem.release(h);
                });
            });
            final int from = !ult ? 18 : n == 5 ? dev.bgblades.combat.GojoShotSystem.FULL : up, len = from + 44;
            for (int k = 0; k < len; k++) {
                final int kk = k;
                at(t + 34 + k, () -> {
                    boolean shot = kk >= from && kk < from + 20, film = n == 19 || ult && kk < 60 && (n < 2 || n == 16 || n == 17);
                    if (film) shot(mc, "gojoc_" + names[n] + "_t" + kk);
                    else
                    if (n == 11 ? shot || kk % 8 == 0 || kk >= 60 && kk < 100 : n < 3 ? shot || kk % (n == 1 ? 2 : 4) == 0 || n == 1 && kk > 60 && kk < 70 : shot && kk % 2 == 0 || kk % 10 == 5) shot(mc, "gojoc_" + names[n] + "_t" + kk);
                    if (kk % 6 != 0 && !shot) return;
                    logLocal(mc, String.format(java.util.Locale.ROOT, "gojoc %s k=%d at=%.2f,%.2f action=%s busy=%s fx=%s hp=%.1f husk=%s", names[n], kk, mc.player.getX() - at.x, mc.player.getZ() - at.z, AnimationSystem.current(mc.player), dev.bgblades.client.fx.AkazaFx.isBusy(mc.player),
                            dev.bgblades.client.fx.GojoShotFx.debug(), mc.player.getHealth(),
                            mc.level.getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, mc.player.getBoundingBox().inflate(40)).stream()
                                    .map(h -> String.format(java.util.Locale.ROOT, "%.1f %.2f,%.2f,%.2f", h.getHealth(), h.getX() - at.x, h.getY() - at.y, h.getZ() - at.z)).toList()));
                });
            }
            if (n == 11) at(t + 35 + len, () -> mc.options.fov().set(fov[0]));
            t += 40 + len;
        }
        return t;
    }

    /** 0.197: the domain of somebody else (the first husk): the player stands before its wall, outside. */
    private void othersDomain(Minecraft mc, int t, Vec3 to) {
        at(t + 24, () -> mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f 180 2", to.x, to.y, to.z)));
        at(t + 32, () -> serverRun(mc, server -> {
            var p = server.getPlayerList().getPlayer(mc.player.getUUID());
            p.level().getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, p.getBoundingBox().inflate(50)).stream().min(java.util.Comparator.comparingDouble(net.minecraft.world.entity.Entity::getZ)).ifPresent(dev.bgblades.combat.GojoVoidSystem::act);
        }));
        at(t + 440, () -> serverRun(mc, server -> BGBlades.LOGGER.info("[autotest] others domain: {}", dev.bgblades.combat.GojoVoidSystem.debug())));
    }

    /** 0.197: a wall of stone for the spheres to go through (far = 0: none). */
    private static void wall(Minecraft mc, Vec3 at, int far) {
        String box = String.format(java.util.Locale.ROOT, "%d %d %d %d %d %d", (int) Math.floor(at.x) - 7, (int) Math.round(at.y), (int) Math.floor(at.z) + 8, (int) Math.floor(at.x) + 7, (int) Math.round(at.y) + 8, (int) Math.floor(at.z) + 11);
        mc.player.connection.sendCommand("fill " + box + " air replace stone_bricks");
        if (far > 0) mc.player.connection.sendCommand("fill " + box + " stone_bricks");
    }

    /** 0.197: ... and how many of its blocks (540) and of the ground round it (0 missing) are left. */
    private static void stones(Minecraft mc, Vec3 at, String who) {
        serverRun(mc, server -> {
            var level = server.getPlayerList().getPlayer(mc.player.getUUID()).level();
            int n = 0, holes = 0;
            for (int x = -7; x <= 7; x++) for (int z = 0; z <= 25; z++) for (int y = -1; y <= 8; y++) {
                var s = level.getBlockState(new net.minecraft.core.BlockPos((int) Math.floor(at.x) + x, (int) Math.round(at.y) + y, (int) Math.floor(at.z) + z));
                if (s.is(net.minecraft.world.level.block.Blocks.STONE_BRICKS)) n++;
                if (y < 0 && s.isAir()) holes++;
            }
            BGBlades.LOGGER.info("[autotest] {} through: wall {} of 540, holes {}", who, n, holes);
        });
    }

    /** 0.188: the blue sphere. back: all its eight seconds, turned by a quarter, then up, then to the ground; front: his hands from before him, the key again;
     *  first: his own eyes; outside: from the side; struck: a husk does it to the player; broken: stunned in the middle of it; hit: struck early and late. */
    private int gojoBlueScene(Minecraft mc, int t, Vec3 at) {
        at(t, () -> {
            camReset(mc);
            character(mc, "gojo");
            dev.bgblades.config.CombatConfig.get().gojoU2CooldownTicks = 20;
        });
        String[] names = {"back", "front", "first", "outside", "struck", "broken", "hit", "domain", "look", "through", "inwall", "outwall"}; // (look: the sphere alone from close by, to set two of them side by side)
        for (int i = 0; i < names.length; i++) {
            final int n = i;
            if (System.getenv("BGCOMBAT_AUTOTEST_CASES") != null && !java.util.Arrays.asList(System.getenv("BGCOMBAT_AUTOTEST_CASES").split(",")).contains(names[i])) continue;
            at(t + 2, () -> {
                camReset(mc);
                mc.options.hideGui = n == 1 || n == 3 || n == 8;
                wall(mc, at, n == 9 ? 8 : 0);
                mc.options.setCameraType(n == 2 || n == 4 ? CameraType.FIRST_PERSON : CameraType.THIRD_PERSON_BACK);
                mc.player.connection.sendCommand("time set noon");
                mc.player.connection.sendCommand("kill @e[type=minecraft:husk]");
                mc.player.connection.sendCommand(n >= 4 && n < 7 ? "gamemode survival" : "gamemode creative");
                mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f 0 2", at.x, at.y, at.z));
            });
            at(t + 6, () -> serverRun(mc, server -> dev.bgblades.combat.SrUltimateSystem.run(server.getPlayerList().getPlayer(mc.player.getUUID()))));
            at(t + 20, () -> {
                double[][] who = n == 8 ? new double[0][] : n == 4 ? new double[][]{{0, 6}} : n == 1 ? new double[][]{{2, 9}} : n == 7 ? new double[][]{{0, 6}, {3, 15}, {0, -5}} : new double[][]{{0, 1.5}, {3, 18}, {-2, 21.5}}; // (the last one is out of its reach)
                for (double[] w : who) mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "summon minecraft:husk %.3f %.3f %.3f {PersistenceRequired:1b,NoAI:%db,Rotation:[180f,0f],"
                        + "Attributes:[{Name:\"generic.max_health\",Base:200},{Name:\"generic.movement_speed\",Base:0}],Health:200f}", at.x + w[0], at.y, at.z + w[1], n == 4 ? 1 : 0));
                if (n == 1) camAt(mc, at.add(-0.5, -0.35, 2.7), at.add(0, 1.15, 0));
                if (n == 3) camAt(mc, at.add(-10, 1.2, 3), at.add(0, 1.9, 6));
                if (n == 8) camAt(mc, at.add(-6.5, 1.2, 4.4), at.add(0, 2.6, 10));
            });
            if (n == 7 || n > 9) { // (0.189: inside his domain: ten blocks, no stones)
                if (n == 11) othersDomain(mc, t, at.add(0, 0, 31));
                else at(t + 30, () -> KeyMapping.click(KeybindManager.ABILITY_1.getKey()));
                t += 420;
                if (n == 10) // (0.197: right before the wall, from inside and from outside)
                    at(t + 24, () -> mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f %d 2", at.x, at.y, at.z + 13, 0)));
            }
            at(t + 30, () -> mc.gui.getChat().clearMessages(false));
            at(t + 33, () -> {
                if (n == 4) serverRun(mc, server -> {
                    var p = server.getPlayerList().getPlayer(mc.player.getUUID());
                    for (var h : p.level().getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, p.getBoundingBox().inflate(16))) dev.bgblades.combat.GojoBlueSystem.act(h);
                });
                else if (n == 1 || n == 3 || n == 8) dev.bgblades.network.NetworkManager.sendToServer(new dev.bgblades.network.NetworkManager.AbilityMsg(1, 9100 + n)); // (with a free camera the key is not heard)
                else KeyMapping.click(KeybindManager.ABILITY_2.getKey());
            });
            if (n == 0) {
                for (int k = 0; k < 18; k++) at(t + 33 + 90 + k, () -> mc.player.setYRot(mc.player.getYRot() + 5));
                for (int k = 0; k < 15; k++) at(t + 33 + 125 + k, () -> mc.player.setXRot(mc.player.getXRot() - 4));
                for (int k = 0; k < 15; k++) at(t + 33 + 160 + k, () -> mc.player.setXRot(mc.player.getXRot() + 8));
            }
            if (n == 9) at(t + 33 + 120, () -> stones(mc, at, "blue"));
            final int again = n == 7 || n >= 9 ? 90 : n == 2 ? 120 : n == 1 ? 80 : n == 3 ? 110 : -1;
            if (again > 0) at(t + 33 + again, () -> {
                if (n == 2 || n == 7 || n >= 9) KeyMapping.click(KeybindManager.ABILITY_2.getKey());
                else dev.bgblades.network.NetworkManager.sendToServer(new dev.bgblades.network.NetworkManager.AbilityMsg(dev.bgblades.combat.GojoBlueSystem.AGAIN, 9200 + n));
            });
            if (n == 5) at(t + 33 + 90, () -> serverRun(mc, server -> {
                var s = dev.bgblades.combat.state.CombatStates.get(server.getPlayerList().getPlayer(mc.player.getUUID()));
                s.setType(dev.bgblades.combat.state.CombatStateType.HITSTUN, 12);
                s.selfDirty = true;
            }));
            if (n == 6) for (int k : new int[]{15, 80}) at(t + 33 + k, () -> serverRun(mc, server -> {
                var p = server.getPlayerList().getPlayer(mc.player.getUUID());
                p.removeAllEffects();
                p.invulnerableTime = 0;
                boolean hurt = p.hurt(p.damageSources().generic(), 1);
                boolean blow = p.hurt(p.damageSources().mobAttack(p.level().getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, p.getBoundingBox().inflate(40)).get(0)), 4);
                BGBlades.LOGGER.info("[autotest] gojoblue hit k={} got through={} {} busy={}", k, hurt, blow, dev.bgblades.combat.GojoBlueSystem.isBusy(p));
            }));
            final int len = again > 0 ? again + 45 : n >= 5 ? 125 : 255;
            for (int k = 0; k < len; k++) {
                final int kk = k;
                at(t + 34 + k, () -> {
                    boolean end = again > 0 ? kk >= again : n >= 5 ? kk >= 90 && kk < 100 : kk >= 208 && kk < 240;
                    if (n == 8 && kk >= 60 && kk < 100 || n == 1 ? kk >= 60 && n == 8 || kk < 62 || end && kk % 2 == 0 : end && kk % 2 == 0 || kk < 60 && kk % 3 == 0 || kk % 10 == 0) shot(mc, "blue_" + names[n] + "_" + String.format("%03d", kk));
                    if (kk % 10 != 0 && !end) return;
                    serverRun(mc, server -> {
                        var p = server.getPlayerList().getPlayer(mc.player.getUUID());
                        BGBlades.LOGGER.info(String.format(java.util.Locale.ROOT, "[autotest] gojoblue %s k=%d server %s hp=%.1f state=%s at=%.2f,%.2f,%.2f husks=%s", names[n], kk, dev.bgblades.combat.GojoBlueSystem.debug(p), p.getHealth(),
                                dev.bgblades.combat.state.CombatStates.get(p).type(), p.getX() - at.x, p.getY() - at.y, p.getZ() - at.z,
                                p.level().getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, p.getBoundingBox().inflate(40)).stream()
                                        .map(h -> String.format(java.util.Locale.ROOT, "%.1f(%.1f,%.1f,%.1f)", h.getHealth(), h.getX() - at.x, h.getY() - at.y, h.getZ() - at.z)).toList()));
                    });
                    BGBlades.LOGGER.info(String.format(java.util.Locale.ROOT, "[autotest] gojoblue %s k=%d client %s action=%s at=%.2f,%.2f,%.2f fps=%s", names[n], kk, dev.bgblades.client.fx.GojoBlueFx.debug(), AnimationSystem.current(mc.player),
                            mc.player.getX() - at.x, mc.player.getY() - at.y, mc.player.getZ() - at.z, mc.fpsString.split(" ")[0]));
                });
            }
            t += 40 + len;
        }
        return t;
    }

    /** 0.190: the purple sphere. back, front, first: from each view (first: the key again at 80); outside: from the side; turn: he looks round, down, up;
     *  kill: from near those it leaves the legs of (a husk, a cow, an iron golem), and one that is thrown aside; far: what it takes from 28 blocks on; struck, strucklow: a husk does it to the player; broken: stunned. */
    private int gojoPurpleScene(Minecraft mc, int t, Vec3 at) {
        at(t, () -> {
            camReset(mc);
            character(mc, "gojo");
            dev.bgblades.config.CombatConfig.get().gojoU4CooldownTicks = 20;
        });
        String[] names = {"back", "front", "first", "outside", "turn", "kill", "far", "struck", "strucklow", "broken", "pose", "side", "through", "inwall", "outwall"};
        for (int i = 0; i < names.length; i++) {
            final int n = i;
            if (System.getenv("BGCOMBAT_AUTOTEST_CASES") != null && !java.util.Arrays.asList(System.getenv("BGCOMBAT_AUTOTEST_CASES").split(",")).contains(names[i])) continue;
            final boolean free = n == 1 || n == 3 || n == 5 || n / 2 == 5, by = n == 7 || n == 8;
            at(t + 2, () -> {
                camReset(mc);
                mc.options.hideGui = free;
                wall(mc, at, n == 12 ? 9 : 0);
                mc.options.setCameraType(n == 2 ? CameraType.FIRST_PERSON : CameraType.THIRD_PERSON_BACK);
                mc.player.connection.sendCommand("time set noon");
                mc.player.connection.sendCommand("kill @e[type=!minecraft:player]");
                mc.player.connection.sendCommand(by ? "gamemode survival" : "gamemode creative");
                mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f 0 2", at.x, at.y, at.z));
            });
            at(t + 6, () -> serverRun(mc, server -> dev.bgblades.combat.SrUltimateSystem.run(server.getPlayerList().getPlayer(mc.player.getUUID()))));
            at(t + 20, () -> {
                // {x, z, life of 200}
                double[][] who = n == 6 ? new double[][]{{0.4, 40, 200}, {-0.4, 68, 200}, {0.4, 75, 200}, {0, 80, 200}, {0, 84, 200}, {0, 91, 200}} : by ? new double[][]{{0, 14, 200}} : n == 5 ? new double[][]{{0.5, 15, 60}, {-1.6, 20, 200}} : new double[][]{{0.5, 16, 60}, {-1, 21, 200}, {1.5, 27, 200}};
                for (double[] w : who) mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "summon minecraft:husk %.3f %.3f %.3f {PersistenceRequired:1b,NoAI:%db,Rotation:[180f,0f],"
                        + "Attributes:[{Name:\"generic.max_health\",Base:200},{Name:\"generic.movement_speed\",Base:0}],Health:%.0ff}", at.x + w[0], at.y, at.z + w[1], by ? 1 : 0, w[2]));
                if (n == 5) for (String o : new String[]{"cow 2.4", "iron_golem -2.2"}) mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "summon minecraft:%s %.3f %.3f {PersistenceRequired:1b,NoAI:1b,Rotation:[180f,0f],Health:%s}",
                        o.split(" ")[0] + " " + String.format(java.util.Locale.ROOT, "%.3f", at.x + Double.parseDouble(o.split(" ")[1])), at.y, at.z + 15, o.startsWith("cow") ? "5f" : "20f"));
                if (n == 1) camAt(mc, at.add(-5, 0.8, 13), at.add(0, 1.9, 3));
                dev.bgblades.client.fx.GojoPurpleFx.hidden = n / 2 == 5;
                if (n / 2 == 5) mc.options.fov().set(30);
                if (n == 10) camAt(mc, at.add(-1.2, -0.1, 3.1), at.add(0, 1.2, 0));
                if (n == 11) camAt(mc, at.add(3.4, -0.1, 1.2), at.add(0, 1.2, 0.2));
                if (n == 3) camAt(mc, at.add(-11, 1.6, 4), at.add(0, 1.6, 5));
                if (n == 5) camAt(mc, at.add(-3.4, 0.1, 13.4), at.add(0.3, 0.5, 15));
            });
            if (n > 12) { // (0.197: right before the wall of his domain, from inside and from outside)
                if (n == 14) othersDomain(mc, t, at.add(0, 0, 45));
                else at(t + 30, () -> KeyMapping.click(KeybindManager.ABILITY_1.getKey()));
                t += 420;
                if (n == 13) at(t + 24, () -> mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f %d 2", at.x, at.y, at.z + 13, 0)));
            }
            at(t + 30, () -> mc.gui.getChat().clearMessages(false));
            at(t + 33, () -> {
                if (by) serverRun(mc, server -> {
                    var p = server.getPlayerList().getPlayer(mc.player.getUUID());
                    if (n == 8) p.setHealth(4);
                    for (var h : p.level().getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, p.getBoundingBox().inflate(20))) dev.bgblades.combat.GojoPurpleSystem.act(h);
                });
                else if (free) dev.bgblades.network.NetworkManager.sendToServer(new dev.bgblades.network.NetworkManager.AbilityMsg(3, 9100 + n)); // (with a free camera the key is not heard)
                else KeyMapping.click(KeybindManager.ABILITY_4.getKey());
            });
            if (n == 4) {
                for (int k = 0; k < 6; k++) at(t + 33 + 34 + k, () -> mc.player.setYRot(mc.player.getYRot() + 15));
                for (int k = 0; k < 6; k++) at(t + 33 + 41 + k, () -> mc.player.setXRot(mc.player.getXRot() + 12));
                for (int k = 0; k < 6; k++) at(t + 33 + 50 + k, () -> mc.player.setXRot(mc.player.getXRot() - 18));
            }
            if (n == 12) at(t + 33 + 100, () -> stones(mc, at, "purple"));
            final int again = n == 2 ? 48 : n == 5 || n == 6 || n / 2 == 5 ? 42 : -1, fired = again > 0 ? again : 61;
            if (again > 0) at(t + 33 + again, () -> {
                if (!free) KeyMapping.click(KeybindManager.ABILITY_4.getKey());
                else dev.bgblades.network.NetworkManager.sendToServer(new dev.bgblades.network.NetworkManager.AbilityMsg(dev.bgblades.combat.GojoPurpleSystem.AGAIN, 9200 + n));
            });
            if (n == 9) at(t + 33 + 46, () -> serverRun(mc, server -> {
                var s = dev.bgblades.combat.state.CombatStates.get(server.getPlayerList().getPlayer(mc.player.getUUID()));
                s.setType(dev.bgblades.combat.state.CombatStateType.HITSTUN, 12);
                s.selfDirty = true;
            }));
            final int len = n / 2 == 5 ? 68 : n == 9 ? 70 : n == 5 || n == 8 ? fired + 85 : fired + 66;
            for (int k = 0; k < len; k++) {
                final int kk = k;
                at(t + 34 + k, () -> {
                    boolean end = kk >= fired;
                    if (kk < 30 || n / 2 == 5 || end && kk % 3 == 0 || kk % 8 == 0) shot(mc, "purple_" + names[n] + "_" + String.format("%03d", kk));
                    if (kk % 8 != 0 && !(end && kk % 2 == 0)) return;
                    serverRun(mc, server -> {
                        var p = server.getPlayerList().getPlayer(mc.player.getUUID());
                        BGBlades.LOGGER.info(String.format(java.util.Locale.ROOT, "[autotest] purple %s k=%d server %s hp=%.1f state=%s at=%.2f,%.2f,%.2f others=%s", names[n], kk, dev.bgblades.combat.GojoPurpleSystem.debug(p), p.getHealth(),
                                dev.bgblades.combat.state.CombatStates.get(p).type(), p.getX() - at.x, p.getY() - at.y, p.getZ() - at.z,
                                p.level().getEntitiesOfClass(net.minecraft.world.entity.Mob.class, p.getBoundingBox().inflate(110)).stream()
                                        .map(h -> String.format(java.util.Locale.ROOT, "%.1f(%.1f,%.1f,%.1f)", h.getHealth(), h.getX() - at.x, h.getY() - at.y, h.getZ() - at.z)).toList()));
                    });
                    BGBlades.LOGGER.info(String.format(java.util.Locale.ROOT, "[autotest] purple %s k=%d client %s %s action=%s fps=%s", names[n], kk, dev.bgblades.client.fx.GojoPurpleFx.debug(), dev.bgblades.client.fx.LegsOnly.debug(),
                            AnimationSystem.current(mc.player), mc.fpsString.split(" ")[0]));
                });
            }
            if (n / 2 == 5) at(t + 35 + len, () -> {
                mc.options.fov().set(70);
                dev.bgblades.client.fx.GojoPurpleFx.hidden = false;
            });
            if (n == 8) {
                at(t + 36 + len, () -> { if (mc.player.isDeadOrDying()) mc.player.respawn(); });
                t += 15;
            }
            t += 40 + len;
        }
        return t;
    }

    private int gojoZScene(Minecraft mc, int t, Vec3 at) {
        at(t, () -> {
            dev.bgblades.config.CombatConfig.get().gojoS1CooldownTicks = 20;
            camReset(mc);
            character(mc, "gojo");
        });
        String[] names = {"back", "front", "first", "outside", "miss", "film"}; // (0.199: film = every tick of it, for a comparison)
        CameraType[] views = {CameraType.THIRD_PERSON_BACK, CameraType.THIRD_PERSON_FRONT, CameraType.FIRST_PERSON, CameraType.THIRD_PERSON_BACK, CameraType.THIRD_PERSON_BACK, CameraType.THIRD_PERSON_BACK};
        final String some = System.getenv("BGCOMBAT_AUTOTEST_CASES");
        final int fin = dev.bgblades.combat.GojoComboSystem.FIN, last = dev.bgblades.combat.GojoComboSystem.LEN;
        for (int i = 0; i < names.length; i++) {
            if (some == null ? i == 5 : !java.util.Arrays.asList(some.split(",")).contains(names[i])) continue;
            final int n = i;
            final double[] was = new double[5];
            at(t + 2, () -> {
                camReset(mc);
                mc.options.hideGui = false;
                mc.options.setCameraType(views[n]);
                mc.player.connection.sendCommand("kill @e[type=minecraft:husk]");
                mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f 12 8", at.x, at.y, at.z));
            });
            at(t + 28, () -> {
                mc.gui.getChat().clearMessages(false);
                if (n != 4) mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "summon minecraft:husk %.3f %.3f %.3f {PersistenceRequired:1b,NoAI:%db,Rotation:[180f,0f],"
                        + "Attributes:[{Name:\"generic.max_health\",Base:200},{Name:\"generic.movement_speed\",Base:0}],Health:%df}", at.x, at.y, at.z + 2.4, n == 3 ? 0 : 1, n == 3 ? 40 : 200));
                if (n == 3) camFollow(mc, new Vec3(-4.4, 0.3, 1.0));
            });
            at(t + 34, () -> mc.gui.getChat().clearMessages(false));
            at(t + 39, () -> {
                net.minecraft.client.Camera c = mc.gameRenderer.getMainCamera();
                was[0] = c.getPosition().x - mc.player.getX();
                was[1] = c.getPosition().y - mc.player.getY();
                was[2] = c.getPosition().z - mc.player.getZ();
                was[3] = c.getYRot();
                was[4] = c.getXRot();
                if (n == 3) dev.bgblades.config.CombatConfig.get().cinematicCamera = false;
                KeyMapping.click(KeybindManager.ABILITY_1.getKey());
            });
            int len = n == 4 ? 40 : last + 28;
            for (int k = 0; k < len; k++) {
                final int kk = k;
                at(t + 40 + k, () -> {
                    boolean all = n == 5 && kk < last + 6 || n == 0 && (kk < 30 && kk % 3 == 0 || kk >= 30 && kk < fin - 1 && kk % 2 == 1 || kk >= fin - 1 && kk < last + 4);
                    if (all || n > 0 && n < 3 && kk > fin + 5 && kk < last + 8 && kk % 3 == 0 || n > 0 && kk % 12 == 6) shot(mc, "gojoz_" + names[n] + "_t" + kk);
                    if (kk % 6 != 0 && kk < fin + 5) return;
                    net.minecraft.client.Camera c = mc.gameRenderer.getMainCamera();
                    logLocal(mc, String.format(java.util.Locale.ROOT, "gojoz %s k=%d action=%s film=%s off=(%.2f,%.2f,%.2f yaw %.1f pitch %.1f) yaw=%.1f husk=%s", names[n], kk, AnimationSystem.current(mc.player), CamLock.filming(),
                            c.getPosition().x - mc.player.getX() - was[0], c.getPosition().y - mc.player.getY() - was[1], c.getPosition().z - mc.player.getZ() - was[2], Mth.wrapDegrees(c.getYRot() - was[3]), c.getXRot() - was[4], mc.player.getYRot(),
                            mc.level.getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, mc.player.getBoundingBox().inflate(12)).stream()
                                    .map(h -> String.format(java.util.Locale.ROOT, "%.1f %.2f,%.2f,%.2f", h.getHealth(), h.getX() - at.x, h.getY() - at.y, h.getZ() - at.z)).toList()));
                });
            }
            at(t + 40 + len, () -> dev.bgblades.config.CombatConfig.get().cinematicCamera = true);
            t += 45 + len;
        }
        return t;
    }

    /** 0.83: Gojo. His parry (seen from the front and from the side), his forward dash into nothing (the punch at its end), into a
     *  husk (the punch on reaching it), the bar and THE HONORED ONE (hurt, then full health at once). */
    private int gojoScene(Minecraft mc, int t, Vec3 at) {
        at(t, () -> {
            character(mc, "default");
            mc.player.connection.sendCommand("kill @e[type=minecraft:husk]");
        });
        at(t + 20, () -> {
            camReset(mc);
            mc.options.hideGui = true;
            mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f 0 0", at.x, at.y, at.z));
        });
        gojoPick(mc, t, at);
        // ---- the parry
        at(t + 64, () -> {
            logLocal(mc, "gojo character=" + ClientCharacters.of(mc.player) + " transformed=" + ClientCombatController.INSTANCE.isTransformed());
            camAt(mc, at.add(0.4, -0.2, 3.2), at.add(0, 1.1, 0));
            KeyMapping.set(KeybindManager.BLOCK.getKey(), true);
        });
        for (int k : new int[]{2, 6, 12}) at(t + 64 + k, () -> {
            shot(mc, "gojo_block_front_t" + k);
            logLocal(mc, "gojo block t" + k + " action=" + AnimationSystem.current(mc.player) + " blocking=" + ClientCombatController.INSTANCE.isBlockingVisual());
        });
        at(t + 77, () -> camAt(mc, at.add(-3.2, -0.2, 0.6), at.add(0, 1.1, 0.2)));
        at(t + 80, () -> shot(mc, "gojo_block_side"));
        at(t + 84, () -> camAt(mc, at.add(1.6, -0.2, 2.6), at.add(0, 1.1, 0.2)));
        at(t + 88, () -> {
            shot(mc, "gojo_block_3q");
            AnimationSystem.playAction(mc.player, CombatAction.BLOCK_IMPACT); // (only the picture of a blow taken)
        });
        for (int k : new int[]{1, 2, 4}) at(t + 88 + k, () -> shot(mc, "gojo_block_impact_t" + k));
        at(t + 93, () -> {
            camReset(mc);
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        });
        at(t + 97, () -> shot(mc, "gojo_block_back"));
        at(t + 98, () -> KeyMapping.set(KeybindManager.BLOCK.getKey(), false));
        at(t + 105, () -> logLocal(mc, "gojo block over: contour=" + dev.bgblades.client.fx.GuardFx.shown(mc.player)));
        // ---- the dash into nothing: the punch when it is over
        at(t + 110, () -> {
            mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f 0 0", at.x, at.y, at.z));
            camFollow(mc, new Vec3(-3.6, 0.3, 0.8));
        });
        at(t + 120, () -> KeyMapping.click(KeybindManager.DASH.getKey()));
        for (int k = 1; k < 36; k++) {
            final int kk = k;
            at(t + 120 + k, () -> {
                logLocal(mc, String.format(java.util.Locale.ROOT, "gojo dash k=%d action=%s age=%d z=%.2f state=%s", kk, AnimationSystem.current(mc.player), AnimationSystem.age(mc.player),
                        mc.player.getZ() - at.z, ClientCombatController.INSTANCE.type()));
                if (kk % 3 == 0 || kk >= 14 && kk <= 22) shot(mc, "gojo_dash_t" + kk);
            });
        }
        // ---- the dash into a husk: the punch on reaching it
        at(t + 230, () -> {
            mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f 0 0", at.x, at.y, at.z));
            mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "summon minecraft:husk %.3f %.3f %.3f {PersistenceRequired:1b,NoAI:1b,Rotation:[180f,0f],"
                    + "Attributes:[{Name:\"generic.max_health\",Base:200}],Health:200f}", at.x, at.y, at.z + 6));
            camFollow(mc, new Vec3(-3.6, 0.3, 0.8));
        });
        at(t + 260, () -> KeyMapping.click(KeybindManager.DASH.getKey()));
        for (int k = 1; k < 30; k++) {
            final int kk = k;
            at(t + 260 + k, () -> {
                logLocal(mc, String.format(java.util.Locale.ROOT, "gojo dashhit k=%d action=%s z=%.2f husk=%s", kk, AnimationSystem.current(mc.player), mc.player.getZ() - at.z,
                        mc.level.getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, mc.player.getBoundingBox().inflate(12)).stream()
                                .map(h -> String.format(java.util.Locale.ROOT, "%.0f@%.2f", h.getHealth(), h.getZ() - at.z)).toList()));
                if (kk % 2 == 0) shot(mc, "gojo_dashhit_t" + kk);
            });
        }
        // ---- THE HONORED ONE: hurt, the bar full, the key: full health at once
        at(t + 300, () -> {
            mc.player.connection.sendCommand("kill @e[type=minecraft:husk]");
            camReset(mc);
            mc.options.hideGui = false;
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            mc.player.connection.sendCommand("effect clear @s");
            mc.player.connection.sendCommand("gamemode survival");
            mc.player.connection.sendCommand("bgblades ultimate 40");
        });
        at(t + 306, () -> mc.player.connection.sendCommand("damage @s 12"));
        at(t + 316, () -> shot(mc, "gojo_bar_40"));
        at(t + 318, () -> mc.player.connection.sendCommand("bgblades ultimate 100"));
        at(t + 326, () -> {
            shot(mc, "gojo_bar_full");
            logLocal(mc, "gojo ult before hp=" + mc.player.getHealth() + "/" + mc.player.getMaxHealth() + " ready=" + dev.bgblades.client.hud.UltimateHud.ready());
            mc.player.connection.sendCommand("bgblades ultimate 0"); // (0.131: called up in =gojoult)
        });
        at(t + 345, () -> {
            mc.player.connection.sendCommand("gamemode creative");
            mc.options.hideGui = true;
        });
        // ---- 0.84: the four M1s in a row on a husk, seen from behind like the video, then from the side
        t = gojoDashes(mc, t + 350, at);
        t = gojoCombo(mc, t, at, "combo", new Vec3(0.9, 0.5, -3.6));
        t = gojoCombo(mc, t, at, "side", new Vec3(-4.6, 0.2, 1.6));
        // ---- 0.87: the fourth in the air: he jumps during the third; seen from the side, then with nobody there
        t = gojoAir(mc, t, at, "air", true);
        t = gojoAir(mc, t, at, "airmiss", false);
        // ---- 0.86: out of the third M1 into everything but the kick, asked for before its blow is over
        t = gojoAfter(mc, t, at, "dash", KeybindManager.DASH);
        t = gojoAfter(mc, t, at, "block", KeybindManager.BLOCK);
        t = gojoAfter(mc, t, at, "z", KeybindManager.ABILITY_1);
        // ---- 0.85: the wheel, held open: Default at the bottom (an item and an arrow at his feet are taken), then Gojo (they are not)
        at(t, () -> {
            camReset(mc);
            mc.options.hideGui = false;
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            mc.player.connection.sendCommand("clear @s");
        });
        int[][] slices = {{-30, 52}, {30, -52}, {-30, -52}, {30, -52}};
        for (int side = 0; side < slices.length; side++) {
            final int s = side, t0 = t + 5 + side * 70;
            at(t0, () -> {
                serverRun(mc, server -> dev.bgblades.combat.CharacterSystem.calm(server.getPlayerList().getPlayer(mc.player.getUUID())));
                KeyMapping.click(KeybindManager.TRANSFORM.getKey());
                KeyMapping.set(KeybindManager.TRANSFORM.getKey(), true);
            });
            at(t0 + 4, () -> {
                logLocal(mc, "gojo wheel open screen=" + mc.screen + " character=" + ClientCharacters.of(mc.player));
                KeyMapping.set(KeybindManager.TRANSFORM.getKey(), false);
                if (mc.screen instanceof dev.bgblades.client.hud.CharacterWheel w) w.point(slices[s][0], slices[s][1]);
            });
            at(t0 + 11, () -> shot(mc, "gojo_wheel_" + s));
            at(t0 + 13, () -> {
                if (mc.screen != null) mc.screen.keyReleased(KeybindManager.TRANSFORM.getKey().getValue(), 0, 0);
            });
            at(t0 + 16, () -> logLocal(mc, "gojo wheel picked character=" + ClientCharacters.of(mc.player) + " fights=" + ClientCombatController.INSTANCE.isTransformed()
                    + " action=" + AnimationSystem.current(mc.player) + " screen=" + mc.screen));
            if (s < 2) {
                at(t0 + 30, () -> {
                    mc.player.connection.sendCommand("gamemode survival");
                    mc.player.connection.sendCommand("execute at @s run summon minecraft:item ~ ~0.2 ~ {Item:{id:\"minecraft:diamond\",Count:3b},PickupDelay:0s}");
                    mc.player.connection.sendCommand("execute at @s run summon minecraft:arrow ~0.4 ~0.3 ~ {pickup:1b}");
                });
                at(t0 + 60, () -> {
                    shot(mc, "gojo_pickup_" + s);
                    logLocal(mc, "gojo pickup as " + ClientCharacters.of(mc.player) + " inventory=" + mc.player.getInventory().items.stream().filter(q -> !q.isEmpty()).toList());
                    mc.player.connection.sendCommand("kill @e[type=minecraft:item]");
                    mc.player.connection.sendCommand("kill @e[type=minecraft:arrow]");
                    mc.player.connection.sendCommand("clear @s");
                    mc.player.connection.sendCommand("gamemode creative");
                });
            }
        }
        return t + 5 + slices.length * 70;
    }

    /** Three M1s, then another key 2 ticks into the third: which tick of it the next action starts at. */
    private int gojoAfter(Minecraft mc, int t, Vec3 at, String name, KeyMapping key) {
        at(t, () -> {
            camReset(mc);
            mc.options.hideGui = true;
            mc.player.connection.sendCommand("kill @e[type=minecraft:husk]");
            mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f 0 0", at.x, at.y, at.z));
        });
        at(t + 25, () -> {
            mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "summon minecraft:husk %.3f %.3f %.3f {PersistenceRequired:1b,Rotation:[180f,0f],Silent:1b,"
                    + "Attributes:[{Name:\"generic.max_health\",Base:200},{Name:\"generic.movement_speed\",Base:0}],Health:200f}", at.x, at.y, at.z + 2));
            camFollow(mc, new Vec3(-4.6, 0.2, 1.6));
        });
        int[] third = {-1};
        for (int k = 40; k < 85; k++) {
            final int kk = k - 40;
            at(t + k, () -> {
                CombatAction now = AnimationSystem.current(mc.player);
                if (now == CombatAction.GOJO_M1_3 && third[0] < 0) third[0] = kk;
                if (third[0] < 0) ClientCombatController.INSTANCE.interceptAttack();
                else if (kk == third[0] + 2) {
                    if (key == KeybindManager.BLOCK) KeyMapping.set(key.getKey(), true);
                    else KeyMapping.click(key.getKey());
                }
                if (third[0] >= 0 && kk - third[0] <= 16) {
                    logLocal(mc, "gojo after " + name + " t=" + (kk - third[0]) + " action=" + now + " state=" + ClientCombatController.INSTANCE.type());
                    shot(mc, "gojo_after_" + name + "_t" + (kk - third[0]));
                }
            });
        }
        at(t + 85, () -> KeyMapping.set(KeybindManager.BLOCK.getKey(), false));
        int end = name.equals("z") ? 250 : 100; // (his first ability runs on)
        at(t + end - 1, () -> mc.player.connection.sendCommand("kill @e[type=minecraft:husk]"));
        return t + end;
    }

    /** =gojoair: only how he looks when he is chosen and his fourth M1 in the air (0.87). */
    private static final boolean GOJOAIR_ONLY = "gojoair".equals(System.getenv("BGCOMBAT_AUTOTEST_ONLY"));

    private int gojoAirScene(Minecraft mc, int t, Vec3 at) {
        at(t, () -> {
            character(mc, "default");
            mc.player.connection.sendCommand("kill @e[type=minecraft:husk]");
        });
        at(t + 20, () -> {
            camReset(mc);
            mc.options.hideGui = true;
            mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f 0 0", at.x, at.y, at.z));
        });
        gojoPick(mc, t, at);
        t = gojoDashes(mc, t + 65, at);
        t = gojoAir(mc, t, at, "air", true);
        return gojoAir(mc, t, at, "airmiss", false);
    }

    /** 0.90: his dashes, one way after the other: the small wave only on the fist of the forward one. */
    private int gojoDashes(Minecraft mc, int t, Vec3 at) {
        String[] names = {"fwd", "left", "back", "right"};
        KeyMapping[] keys = {null, mc.options.keyLeft, mc.options.keyDown, mc.options.keyRight};
        for (int i = 0; i < names.length; i++) {
            final int n = i, t0 = t + 60 * i;
            at(t0, () -> {
                camReset(mc);
                mc.options.hideGui = true;
                mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f 0 0", at.x, at.y, at.z));
                camFollow(mc, n == 0 ? new Vec3(-1.9, 0.6, -2.4) : n == 2 ? new Vec3(-4.2, 0.4, 0.8) : new Vec3(0.8, 0.4, 4.6));
            });
            at(t0 + 12, () -> { if (keys[n] != null) KeyMapping.set(keys[n].getKey(), true); });
            at(t0 + 14, () -> KeyMapping.click(KeybindManager.DASH.getKey()));
            at(t0 + 17, () -> { if (keys[n] != null) KeyMapping.set(keys[n].getKey(), false); });
            for (int k = 2; k < 40; k++) {
                final int kk = k;
                at(t0 + 14 + k, () -> {
                    logLocal(mc, "gojo dash " + names[n] + " k=" + kk + " action=" + AnimationSystem.current(mc.player) + " age=" + AnimationSystem.age(mc.player) + " " + dev.bgblades.client.fx.GojoFx.debug());
                    shot(mc, "gojo_way_" + names[n] + "_t" + kk);
                });
            }
        }
        at(t + 239, () -> camReset(mc));
        return t + 240;
    }

    /** =swap: when the character can be changed and what becomes of the bar of the ultimate (0.91). */
    private static final boolean SWAP_ONLY = "swap".equals(System.getenv("BGCOMBAT_AUTOTEST_ONLY"));

    /** Changes character by command, as if he had not fought before (0.91: he would be refused). */
    private void character(Minecraft mc, String name) {
        serverRun(mc, server -> dev.bgblades.combat.CharacterSystem.calm(server.getPlayerList().getPlayer(mc.player.getUUID())));
        mc.player.connection.sendCommand("bgblades character " + name);
    }

    private void pick(Minecraft mc, int t, String what, dev.bgblades.combat.CharacterType c, boolean goes) {
        at(t, () -> ClientCombatController.INSTANCE.pick(mc.player, c));
        at(t + 5, () -> {
            boolean gone = ClientCharacters.of(mc.player) == c;
            BGBlades.LOGGER.info("[autotest] swap {} {}: -> {} is {} bar={}", gone == goes ? "OK" : "WRONG", what, c, ClientCharacters.of(mc.player), dev.bgblades.client.hud.UltimateHud.debug());
            shot(mc, "swap_" + what);
        });
    }

    /** =rules: the game rules shortCooldowns, noUltimateAnimation, ultimateType (0.198): lines "rules OK/WRONG". */
    private static final boolean RULES = "rules".equals(System.getenv("BGCOMBAT_AUTOTEST_ONLY"));

    /** What must be true at tick t, read on the server's thread. */
    private void rule(Minecraft mc, int t, String what, java.util.function.Predicate<net.minecraft.server.level.ServerPlayer> is) {
        at(t, () -> serverRun(mc, server -> {
            var p = server.getPlayerList().getPlayer(mc.player.getUUID());
            BGBlades.LOGGER.info("[autotest] rules {} {}: rule={} hp={} active={} charge={} client: {} running={} endless={} cd={},{},{},{} dash={}", is.test(p) ? "OK" : "WRONG", what,
                    server.getGameRules().getRule(dev.bgblades.registry.ModGameRules.ULTIMATE_TYPE).serialize(), p.getHealth(), dev.bgblades.combat.SrUltimateSystem.isActive(p), dev.bgblades.combat.SrUltimateSystem.charge(p),
                    dev.bgblades.client.hud.UltimateHud.debug(), dev.bgblades.client.hud.UltimateHud.running(), dev.bgblades.client.hud.UltimateHud.endless(),
                    dev.bgblades.client.fx.AkazaFx.cooldown(0), dev.bgblades.client.fx.AkazaFx.cooldown(1), dev.bgblades.client.fx.AkazaFx.cooldown(2), dev.bgblades.client.fx.AkazaFx.cooldown(3),
                    ClientCombatController.INSTANCE.dashCooldownSeconds(dev.bgblades.combat.DashDirection.FORWARD));
        }));
    }

    private void say(Minecraft mc, int t, String command) {
        at(t, () -> mc.player.connection.sendCommand(command));
    }

    private void press(int t, KeyMapping key) {
        at(t, () -> KeyMapping.click(key.getKey()));
    }

    private int rulesScene(Minecraft mc, int t, Vec3 at) {
        at(t, () -> {
            camReset(mc);
            mc.options.hideGui = false;
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            mc.player.connection.sendCommand("kill @e[type=minecraft:husk]");
            mc.player.connection.sendCommand("gamemode survival");
            mc.player.connection.sendCommand("gamerule naturalRegeneration false");
            mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f 0 0", at.x, at.y, at.z));
            character(mc, "gojo");
        });
        // ---- cooldowns: his counter, nobody strikes him (5 s normally), and the dash (5 s)
        press(t + 45, KeybindManager.ABILITY_4);
        rule(mc, t + 52, "normal cooldown", p -> dev.bgblades.combat.GojoCounterSystem.cooldownLeft(p) > 80);
        say(mc, t + 54, "gamerule shortCooldowns true");
        rule(mc, t + 57, "running one shortened", p -> dev.bgblades.combat.GojoCounterSystem.cooldownLeft(p) <= 20);
        press(t + 105, KeybindManager.ABILITY_4);
        for (int k = 0; k < 5; k++) rule(mc, t + 110 + k * 10, "short cooldown k=" + k, p -> dev.bgblades.combat.GojoCounterSystem.cooldownLeft(p) <= 20);
        press(t + 160, KeybindManager.ABILITY_4);
        rule(mc, t + 164, "again", p -> dev.bgblades.combat.GojoCounterSystem.isBusy(p));
        press(t + 210, KeybindManager.DASH);
        at(t + 214, () -> BGBlades.LOGGER.info("[autotest] rules {} dash: {} s", ClientCombatController.INSTANCE.dashCooldownSeconds(dev.bgblades.combat.DashDirection.FORWARD) > 0 && ClientCombatController.INSTANCE.dashCooldownSeconds(dev.bgblades.combat.DashDirection.FORWARD) <= 1 ? "OK" : "WRONG",
                ClientCombatController.INSTANCE.dashCooldownSeconds(dev.bgblades.combat.DashDirection.FORWARD)));
        // ---- none
        t += 245;
        say(mc, t, "bgblades ultimate 60");
        say(mc, t + 4, "gamerule ultimateType none");
        rule(mc, t + 10, "none empties the bar", p -> dev.bgblades.combat.SrUltimateSystem.charge(p) == 0);
        say(mc, t + 11, "bgblades ultimate 100");
        press(t + 12, KeybindManager.ULTIMATE);
        rule(mc, t + 20, "none: nothing to call up", p -> !dev.bgblades.combat.SrUltimateSystem.isActive(p) && !dev.bgblades.combat.SrUltimateSystem.isBusy(p) && dev.bgblades.combat.SrUltimateSystem.charge(p) == 0);
        at(t + 21, () -> mc.gui.getChat().clearMessages(false));
        at(t + 23, () -> shot(mc, "rules_none"));
        // ---- wrong values change nothing
        say(mc, t + 25, "gamerule ultimateType normal 101");
        say(mc, t + 26, "gamerule ultimateType none 70");
        rule(mc, t + 29, "wrong value refused", p -> dev.bgblades.combat.MoveRules.ultimate == dev.bgblades.registry.UltimateRule.Kind.NONE);
        at(t + 30, () -> shot(mc, "rules_wrong"));
        // ---- onlyHeal
        say(mc, t + 32, "gamerule ultimateType onlyHeal");
        at(t + 33, () -> serverRun(mc, server -> server.getPlayerList().getPlayer(mc.player.getUUID()).setHealth(5)));
        say(mc, t + 34, "bgblades ultimate 100");
        at(t + 41, () -> shot(mc, "rules_heal_full"));
        press(t + 42, KeybindManager.ULTIMATE);
        rule(mc, t + 48, "onlyHeal", p -> p.getHealth() == p.getMaxHealth() && !dev.bgblades.combat.SrUltimateSystem.isActive(p) && !dev.bgblades.combat.SrUltimateSystem.isBusy(p) && dev.bgblades.combat.SrUltimateSystem.charge(p) == 0);
        // ---- normal, without the film, 80 seconds
        say(mc, t + 50, "gamerule noUltimateAnimation true");
        say(mc, t + 51, "gamerule ultimateType normal 80");
        say(mc, t + 52, "bgblades ultimate 100");
        press(t + 60, KeybindManager.ULTIMATE);
        rule(mc, t + 66, "no film, 80 s", p -> dev.bgblades.combat.SrUltimateSystem.isActive(p) && !dev.bgblades.combat.SrUltimateSystem.isBusy(p) && dev.bgblades.combat.MoveRules.ultimateTicks() == 1600);
        at(t + 67, () -> shot(mc, "rules_80"));
        at(t + 68, () -> serverRun(mc, server -> dev.bgblades.combat.SrUltimateSystem.stop(server.getPlayerList().getPlayer(mc.player.getUUID()))));
        // ---- infinite: past the time it was given, then called off
        say(mc, t + 70, "gamerule ultimateType normal infinite");
        say(mc, t + 71, "bgblades ultimate 100");
        press(t + 78, KeybindManager.ULTIMATE);
        press(t + 84, KeybindManager.ULTIMATE);
        rule(mc, t + 90, "infinite (a second press at once is nothing)", p -> dev.bgblades.combat.SrUltimateSystem.isActive(p));
        at(t + 92, () -> serverRun(mc, server -> dev.bgblades.combat.SrUltimateSystem.left(server.getPlayerList().getPlayer(mc.player.getUUID()), 5)));
        rule(mc, t + 112, "infinite goes on", p -> dev.bgblades.combat.SrUltimateSystem.isActive(p));
        at(t + 113, () -> mc.gui.getChat().clearMessages(false));
        at(t + 115, () -> shot(mc, "rules_infinite"));
        // (a move of the ultimate meanwhile: the blue sphere; not called off in the middle of it)
        press(t + 116, KeybindManager.ABILITY_2);
        press(t + 130, KeybindManager.ULTIMATE);
        rule(mc, t + 136, "not during a move", p -> dev.bgblades.combat.SrUltimateSystem.isActive(p) && dev.bgblades.combat.GojoBlueSystem.isBusy(p));
        press(t + 190, KeybindManager.ABILITY_2);
        rule(mc, t + 224, "short cooldown of the ultimate's X", p -> !dev.bgblades.combat.GojoBlueSystem.isBusy(p) && dev.bgblades.combat.GojoBlueSystem.cooldownLeft(p) <= 20);
        press(t + 250, KeybindManager.ULTIMATE);
        rule(mc, t + 256, "called off", p -> !dev.bgblades.combat.SrUltimateSystem.isActive(p));
        at(t + 257, () -> BGBlades.LOGGER.info("[autotest] rules {} the client knows", dev.bgblades.client.hud.UltimateHud.running() || dev.bgblades.client.hud.UltimateHud.endless() ? "WRONG" : "OK"));
        // ---- Akaza: no film, off with the rule
        at(t + 260, () -> character(mc, "akaza"));
        say(mc, t + 300, "bgblades ultimate 100");
        press(t + 308, KeybindManager.ULTIMATE);
        rule(mc, t + 316, "Akaza, no film", p -> dev.bgblades.combat.SrUltimateSystem.isActive(p) && !dev.bgblades.combat.SrUltimateSystem.isBusy(p));
        at(t + 317, () -> shot(mc, "rules_akaza"));
        say(mc, t + 318, "gamerule ultimateType none");
        rule(mc, t + 325, "none ends the one that runs", p -> !dev.bgblades.combat.SrUltimateSystem.isActive(p));
        press(t + 330, KeybindManager.ABILITY_1);
        rule(mc, t + 338, "Akaza's Z", p -> dev.bgblades.combat.SrBarrageSystem.cooldownLeft(p) <= 20);
        // ---- what is saved with the world is read again; the film with the rules back
        rule(mc, t + 340, "saved", p -> {
            var g = p.server.getGameRules();
            g.getRule(dev.bgblades.registry.ModGameRules.ULTIMATE_TYPE).setFrom(new GameRules(new com.mojang.serialization.Dynamic<>(net.minecraft.nbt.NbtOps.INSTANCE,
                    net.minecraft.Util.make(new net.minecraft.nbt.CompoundTag(), n -> n.putString("ultimateType", "normal infinite")))).getRule(dev.bgblades.registry.ModGameRules.ULTIMATE_TYPE), p.server);
            return g.createTag().getString("ultimateType").equals("normal infinite") && g.copy().getRule(dev.bgblades.registry.ModGameRules.ULTIMATE_TYPE).seconds() == -1;
        });
        say(mc, t + 342, "gamerule ultimateType normal");
        say(mc, t + 343, "gamerule noUltimateAnimation false");
        say(mc, t + 344, "gamerule shortCooldowns false");
        say(mc, t + 385, "bgblades ultimate 100");
        press(t + 392, KeybindManager.ULTIMATE);
        rule(mc, t + 400, "the film again", p -> dev.bgblades.combat.SrUltimateSystem.isBusy(p) && dev.bgblades.combat.MoveRules.ultimateTicks() == 1500);
        return t + 405;
    }

    private int swapScene(Minecraft mc, int t, Vec3 at) {
        final var nul = dev.bgblades.combat.CharacterType.GOJO;
        final var sei = dev.bgblades.combat.CharacterType.AKAZA;
        final var def = dev.bgblades.combat.CharacterType.DEFAULT;
        at(t, () -> {
            camReset(mc);
            mc.options.hideGui = false;
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            mc.player.connection.sendCommand("kill @e[type=minecraft:husk]");
            mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f 0 0", at.x, at.y, at.z));
            character(mc, "gojo");
            mc.player.connection.sendCommand("bgblades ultimate 60");
        });
        at(t + 40, () -> mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "summon minecraft:husk %.3f %.3f %.3f {PersistenceRequired:1b,NoAI:1b,Silent:1b,Rotation:[180f,0f],"
                + "Attributes:[{Name:\"generic.max_health\",Base:200}],Health:200f}", at.x, at.y, at.z + 1.8)));
        // ---- he hits: no other character, not even Default (0.95); ten seconds later he can: his own bar as it was
        at(t + 60, () -> ClientCombatController.INSTANCE.interceptAttack());
        pick(mc, t + 85, "hit_other", sei, false);
        pick(mc, t + 100, "hit_default", def, false);
        pick(mc, t + 240, "hit_default_still", def, false);
        pick(mc, t + 275, "later_default", def, true);
        pick(mc, t + 305, "again_gojo", nul, true);
        // ---- another character: the bar runs down
        at(t + 320, () -> mc.player.connection.sendCommand("bgblades ultimate 80"));
        pick(mc, t + 350, "other", sei, true);
        for (int k = 1; k < 40; k++) {
            final int kk = k;
            at(t + 350 + k, () -> {
                logLocal(mc, "swap bar k=" + kk + " " + dev.bgblades.client.hud.UltimateHud.debug());
                if (kk % 3 == 0) shot(mc, "swap_bar_t" + kk);
            });
        }
        // ---- he is hit
        at(t + 400, () -> mc.player.connection.sendCommand("gamemode survival"));
        at(t + 405, () -> mc.player.connection.sendCommand("damage @s 1 minecraft:mob_attack by @e[type=minecraft:husk,limit=1]"));
        pick(mc, t + 425, "struck_default", def, false);
        pick(mc, t + 440, "struck_other", nul, false);
        pick(mc, t + 612, "struck_later", nul, true);
        // ---- the ultimate (three seconds of it): not even Default, during it and for ten seconds after
        at(t + 650, () -> {
            dev.bgblades.config.CombatConfig.get().ultDurationTicks = 60;
            serverRun(mc, server -> dev.bgblades.combat.SrUltimateSystem.run(server.getPlayerList().getPlayer(mc.player.getUUID())));
        });
        pick(mc, t + 670, "ult_default", def, false);
        pick(mc, t + 730, "ult_after_default", def, false);
        pick(mc, t + 745, "ult_after_other", sei, false);
        pick(mc, t + 920, "ult_later", def, true);
        at(t + 930, () -> {
            dev.bgblades.config.CombatConfig.get().ultDurationTicks = 1500;
            mc.player.connection.sendCommand("gamemode creative");
            mc.player.connection.sendCommand("kill @e[type=minecraft:husk]");
        });
        return t + 940;
    }

    private void gojoPick(Minecraft mc, int t, Vec3 at) {
        // ---- 0.84: the transformation, from the front and from the side
        at(t + 29, () -> camAt(mc, at.add(0.3, -0.2, 3.4), at.add(0, 1.0, 0)));
        at(t + 30, () -> character(mc, "gojo"));
        for (int k : new int[]{1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 15, 19, 23, 26, 29}) at(t + 30 + k, () -> {
            shot(mc, "gojo_transform_t" + k);
            logLocal(mc, "gojo transform t" + k + " action=" + AnimationSystem.current(mc.player) + " " + dev.bgblades.client.fx.GojoFx.debug());
        });
    }

    /** Three M1s, a jump 4 ticks into the third, the fourth as soon as it chains. */
    private int gojoAir(Minecraft mc, int t, Vec3 at, String name, boolean target) {
        at(t, () -> {
            camReset(mc);
            mc.options.hideGui = true;
            mc.player.connection.sendCommand("kill @e[type=minecraft:husk]");
            mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f 0 0", at.x, at.y, at.z));
        });
        at(t + 25, () -> {
            if (target) mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "summon minecraft:husk %.3f %.3f %.3f {PersistenceRequired:1b,Rotation:[180f,0f],Silent:1b,"
                    + "Attributes:[{Name:\"generic.max_health\",Base:200},{Name:\"generic.movement_speed\",Base:0}],Health:200f}", at.x, at.y, at.z + 2));
            camAt(mc, at.add(-4.2, 0.0, 1.6), at.add(0, 1.2, 1.3));
        });
        int[] fourth = {-1};
        for (int k = 40; k < 135; k++) {
            final int kk = k - 40;
            at(t + k, () -> {
                CombatAction now = AnimationSystem.current(mc.player);
                if (fourth[0] < 0) {
                    ClientCombatController.INSTANCE.interceptAttack();
                    if (now == CombatAction.GOJO_M1_3 && AnimationSystem.age(mc.player) == 4) mc.player.jumpFromGround();
                    if (kk > 8 && (now == CombatAction.GOJO_M1_4 || now == CombatAction.GOJO_M1_4_AIR) && AnimationSystem.age(mc.player) < 3) fourth[0] = kk;
                }
                int f = fourth[0] < 0 ? -1 : kk - fourth[0];
                if (f < 0 || f > 24 && f % 6 != 0 || f > 62) return;
                logLocal(mc, String.format(java.util.Locale.ROOT, "gojo %s t=%d action=%s state=%s y=%.2f husk=%s fx=%s", name, f, now, ClientCombatController.INSTANCE.type(), mc.player.getY() - at.y,
                        mc.level.getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, mc.player.getBoundingBox().inflate(12)).stream()
                                .map(h -> String.format(java.util.Locale.ROOT, "%.1f d=%.2f y=%.2f", h.getHealth(), h.getZ() - mc.player.getZ(), h.getY() - at.y)).toList(), dev.bgblades.client.fx.GojoFx.debug()));
                shot(mc, "gojo_" + name + "_t" + f);
            });
        }
        at(t + 136, () -> mc.player.connection.sendCommand("kill @e[type=minecraft:husk]"));
        return t + 140;
    }

    /** Gojo's four M1s as fast as they chain. */
    private int gojoCombo(Minecraft mc, int t, Vec3 at, String name, Vec3 from) {
        at(t, () -> {
            camReset(mc);
            mc.options.hideGui = true;
            mc.player.connection.sendCommand("kill @e[type=minecraft:husk]");
            character(mc, "gojo");
            mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f 0 0", at.x, at.y, at.z));
        });
        at(t + 25, () -> {
            mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "summon minecraft:husk %.3f %.3f %.3f {PersistenceRequired:1b,Rotation:[180f,0f],Silent:1b,"
                    + "Attributes:[{Name:\"generic.max_health\",Base:200},{Name:\"generic.movement_speed\",Base:0}],Health:200f}", at.x, at.y, at.z + 2));
            camFollow(mc, from);
        });
        for (int k = 40; k < 86; k++) at(t + k, () -> ClientCombatController.INSTANCE.interceptAttack());
        for (int k = 40; k < 130; k++) {
            final int kk = k - 40;
            at(t + k, () -> {
                logLocal(mc, String.format(java.util.Locale.ROOT, "gojo %s k=%d action=%s age=%d state=%s husk=%s fx=%s", name, kk, AnimationSystem.current(mc.player), AnimationSystem.age(mc.player),
                        ClientCombatController.INSTANCE.type(), mc.level.getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, mc.player.getBoundingBox().inflate(12)).stream()
                                .map(h -> String.format(java.util.Locale.ROOT, "%.1f z=%.2f y=%.2f", h.getHealth(), h.getZ() - mc.player.getZ(), h.getY() - at.y)).toList(), dev.bgblades.client.fx.GojoFx.debug()));
                if (kk < 52 || kk % 5 == 0) shot(mc, "gojo_" + name + "_t" + kk);
            });
        }
        at(t + 131, () -> mc.player.connection.sendCommand("kill @e[type=minecraft:husk]"));
        return t + 135;
    }

    /** One ability in plain third person, HUD on: pictures at the given ticks, then the camera must be back to him. */
    /** 0.106: the Supernova done to the player, by a husk: he sees the film too, his own client moves him, he ends far away. */
    private int novaStruck(Minecraft mc, int t, Vec3 at) {
        at(t, () -> {
            character(mc, "default");
            mc.player.connection.sendCommand("kill @e[type=minecraft:husk]");
        });
        at(t + 20, () -> {
            camReset(mc);
            mc.options.hideGui = false;
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f 0 8", at.x, at.y, at.z));
            mc.player.connection.sendCommand("bgblades character akaza");
            mc.player.connection.sendCommand("gamemode survival"); // (hurt for real, and not allowed to fly)
        });
        at(t + 60, () -> mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "summon minecraft:husk %.3f %.3f %.3f {PersistenceRequired:1b,NoAI:1b,Rotation:[180f,0f]}", at.x, at.y, at.z + 3.0)));
        final int go = t + 75;
        at(go, () -> serverRun(mc, server -> {
            var p = server.getPlayerList().getPlayer(mc.player.getUUID());
            for (var h : p.level().getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, p.getBoundingBox().inflate(8))) dev.bgblades.combat.SrNovaSystem.act(h, p);
        }));
        for (int k = 2; k < 280; k += 2) {
            final int kk = k;
            at(go + k, () -> {
                if (kk < 30 || kk % 6 == 0 || kk > 210 && kk < 236) shot(mc, "cine_u3struck_t" + kk);
                if (kk % 6 != 0) return;
                net.minecraft.client.Camera c = mc.gameRenderer.getMainCamera();
                double ax = mc.player.getX(), ay = mc.player.getY(), az = mc.player.getZ();
                serverRun(mc, server -> {
                    var p = server.getPlayerList().getPlayer(mc.player.getUUID());
                    BGBlades.LOGGER.info(String.format(java.util.Locale.ROOT, "nova struck k=%d hp=%.1f z=%.2f y=%.2f server off=%.2f fly=%s", kk, p.getHealth(), az - at.z, ay - at.y, p.position().distanceTo(new Vec3(ax, ay, az)), p.getAbilities().mayfly));
                });
                logLocal(mc, String.format(java.util.Locale.ROOT, "nova struck k=%d film=%s action=%s view=%s cam=(%.2f,%.2f,%.2f)", kk, CamLock.filming(), AnimationSystem.current(mc.player), mc.options.getCameraType(),
                        c.getPosition().x - ax, c.getPosition().y - ay, c.getPosition().z - az));
            });
        }
        at(go + 282, () -> mc.player.connection.sendCommand("gamemode creative"));
        return go + 285;
    }

    private int cineScene(Minecraft mc, int t, Vec3 at, String who, String name, KeyMapping key, boolean target, int len, int[] ticks) {
        at(t, () -> {
            character(mc, "default");
            mc.player.connection.sendCommand("kill @e[type=minecraft:husk]");
        });
        at(t + 45, () -> {
            camReset(mc);
            mc.options.hideGui = false;
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f 0 8", at.x, at.y, at.z));
        });
        at(t + 55, () -> mc.player.connection.sendCommand("bgblades character " + who));
        at(t + 110, () -> {
            if (target) mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "summon minecraft:husk %.3f %.3f %.3f {PersistenceRequired:1b,NoAI:1b,Rotation:[180f,0f],"
                    + "Attributes:[{Name:\"generic.max_health\",Base:200}],Health:200f}", at.x, at.y, at.z + 2.0));
        });
        final int go = t + 120;
        if (key == null) for (int k : new int[]{0, 9, 18, 30}) at(go + k, () -> ClientCombatController.INSTANCE.interceptAttack()); // the chain of M1s
        else at(go, () -> KeyMapping.click(key.getKey()));
        for (int k : ticks) {
            at(go + k, () -> {
                shot(mc, "cine_" + name + "_t" + k);
                net.minecraft.client.Camera c = mc.gameRenderer.getMainCamera();
                logLocal(mc, String.format(java.util.Locale.ROOT, "cine %s t%d action=%s age=%d %s cam=(%.2f,%.2f,%.2f) yaw=%.1f", name, k,
                        AnimationSystem.current(mc.player), AnimationSystem.age(mc.player), CineCam.debug(),
                        c.getPosition().x - mc.player.getX(), c.getPosition().y - mc.player.getY(), c.getPosition().z - mc.player.getZ(), c.getYRot()));
            });
        }
        at(go + len + 20, () -> logLocal(mc, "cine " + name + " END camera back=" + (mc.getCameraEntity() == mc.player)
                + " type=" + mc.options.getCameraType() + " locked=" + CamLock.active() + " " + CineCam.debug()));
        return go + len + 30;
    }

    private int damageScenes(Minecraft mc, int t, Vec3 at) {
        var cfg = dev.bgblades.config.CombatConfig.get();
        at(t, () -> {
            cfg.srS1CooldownTicks = cfg.srS2CooldownTicks = cfg.srS3CooldownTicks = cfg.srS5CooldownTicks = 0;
            cfg.srU1CooldownTicks = cfg.srU2CooldownTicks = cfg.srU3CooldownTicks = cfg.srU4CooldownTicks = 0;
            cfg.srDragonsOnG = false;
            character(mc, "default");
        });
        at(t + 10, () -> character(mc, "akaza"));
        t += 60;
        // {name, key (null: the four M1s), ultimate, off the ground, how far the target is, length}
        Object[][] all = {{"m1", null, false, false, 2.0, 130}, {"z", KeybindManager.ABILITY_1, false, false, 2.0, 95}, {"x", KeybindManager.ABILITY_2, false, false, 2.0, 95},
                {"c", KeybindManager.ABILITY_3, false, false, 2.4, 90}, {"g", KeybindManager.ABILITY_4, false, false, 7.0, 75}, {"gair", KeybindManager.ABILITY_4, false, true, 8.0, 80},
                {"uz", KeybindManager.ABILITY_1, true, false, 2.0, 215}, {"ux", KeybindManager.ABILITY_2, true, false, 2.0, 110}, {"uc", KeybindManager.ABILITY_3, true, false, 2.0, 250},
                {"ug", KeybindManager.ABILITY_4, true, false, 7.0, 100}, {"ugair", KeybindManager.ABILITY_4, true, true, 8.0, 100}};
        String only = System.getenv("BGCOMBAT_AUTOTEST_CASES");
        boolean ran = false;
        at(t - 40, () -> mc.player.connection.sendCommand("gamerule limbLossPercentage 0"));
        for (Object[] q : all) {
            if (only != null && !java.util.List.of(only.split(",")).contains((String) q[0])) continue;
            String name = (String) q[0];
            KeyMapping key = (KeyMapping) q[1];
            boolean air = (boolean) q[3], first = (boolean) q[2] && !ran;
            ran |= first;
            int len = (int) q[5], go = t + 20;
            at(t, () -> {
                camReset(mc);
                mc.player.connection.sendCommand("kill @e[type=minecraft:husk]");
                mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f 0 %d", at.x, at.y, at.z, air ? 36 : key == KeybindManager.ABILITY_4 ? 8 : 0));
                if (first) {
                    var server = mc.getSingleplayerServer();
                    var id = mc.player.getUUID();
                    server.execute(() -> dev.bgblades.combat.SrUltimateSystem.run(server.getPlayerList().getPlayer(id)));
                }
            });
            at(t + 8, () -> {
                mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "summon minecraft:husk %.3f %.3f %.3f {PersistenceRequired:1b,NoAI:1b,Rotation:[180f,0f],"
                        + "Attributes:[{Name:\"generic.max_health\",Base:1000},{Name:\"generic.armor\",Base:0}],Health:1000f}", at.x, at.y, at.z + (double) q[4]));
                if (key == null) camAt(mc, at.add(-6.5, 0.2, 3.6), at.add(0, 1.0, 3.6));
            });
            if (air) at(go - 4, () -> mc.player.jumpFromGround());
            if (key == null) for (int k : new int[]{0, 9, 18, 30}) at(go + k, () -> ClientCombatController.INSTANCE.interceptAttack());
            else at(go, () -> KeyMapping.click(key.getKey()));
            if (key == null) for (int k = 28; k < len; k++) {
                final int kk = k;
                if (k >= 44 && k < 66 || k % 10 == 0) at(go + k, () -> shot(mc, "srdmg_m1_t" + kk));
                at(go + k, () -> husks(mc, "m1 k=" + kk));
            }
            else at(go + len / 2, () -> husks(mc, name + " half way"));
            at(go + len, () -> husks(mc, name + " END"));
            t = go + len + 5;
        }
        return t;
    }

    /** Z, and Z again: seen by him, from the side, in the first person; pressed after the end; not pressed; a wall behind; a target with little life left. */
    private int moreScenes(Minecraft mc, int t, Vec3 at) {
        var cfg = dev.bgblades.config.CombatConfig.get();
        at(t, () -> {
            cfg.srS1CooldownTicks = 0;
            character(mc, "default");
            mc.player.connection.sendCommand("gamerule limbLossPercentage 0");
        });
        at(t + 10, () -> character(mc, "akaza"));
        t += 60;
        String only = System.getenv("BGCOMBAT_AUTOTEST_CASES");
        for (String name : new String[]{"film", "side", "first", "once", "struck", "wall", "kill", "late"}) {
            if (only != null && !java.util.List.of(only.split(",")).contains(name)) continue;
            int go = t + 20, ask = name.equals("late") ? 81 : 62, len = 72 + 90;
            at(t, () -> {
                camReset(mc);
                mc.options.setCameraType(name.equals("first") ? CameraType.FIRST_PERSON : CameraType.THIRD_PERSON_BACK);
                mc.options.hideGui = name.equals("side");
                cfg.srS1CooldownTicks = name.equals("late") ? 240 : 0;
                mc.player.connection.sendCommand("kill @e[type=minecraft:husk]");
                mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f 0 8", at.x, at.y, at.z));
                String wall = String.format(java.util.Locale.ROOT, "fill %d %d %d %d %d %d ", Mth.floor(at.x) - 4, Mth.floor(at.y), Mth.floor(at.z) + 14, Mth.floor(at.x) + 4, Mth.floor(at.y) + 5, Mth.floor(at.z) + 14);
                if (name.equals("wall")) mc.player.connection.sendCommand(wall + "minecraft:stone");
                if (name.equals("kill")) mc.player.connection.sendCommand(wall + "minecraft:air");
            });
            at(t + 8, () -> {
                mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "summon minecraft:husk %.3f %.3f %.3f {PersistenceRequired:1b,NoAI:1b,Rotation:[180f,0f],"
                        + "Attributes:[{Name:\"generic.max_health\",Base:1000},{Name:\"generic.armor\",Base:0}],Health:%df}", at.x, at.y, at.z + 2.0, name.equals("kill") ? 200 : 1000));
                if (name.equals("side")) camAt(mc, at.add(-9, 1.2, 8.0), at.add(0, 1.2, 8.0));
            });
            if (name.equals("struck")) at(go + 72, () -> {
                // the husk does it to him
                var server = mc.getSingleplayerServer();
                var id = mc.player.getUUID();
                server.execute(() -> {
                    var me = server.getPlayerList().getPlayer(id);
                    me.level().getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, me.getBoundingBox().inflate(8)).forEach(h -> dev.bgblades.combat.SrAfterSystem.act(h, me));
                });
            });
            else at(go, () -> KeyMapping.click(KeybindManager.ABILITY_1.getKey()));
            if (!name.equals("once") && !name.equals("struck")) at(go + ask, () -> KeyMapping.click(KeybindManager.ABILITY_1.getKey()));
            for (int k = 60; k < len; k++) {
                final int kk = k;
                boolean shots = name.equals("film") || name.equals("side");
                if (shots && k >= 72 && k < 140 || !shots && k % 8 == 0) at(go + k, () -> shot(mc, "more_" + name + "_t" + kk));
                if (k == 70) at(go + k, () -> mc.gui.getChat().clearMessages(false));
                if (k % 3 == 0) at(go + k, () -> husks(mc, "more " + name + " k=" + kk + String.format(java.util.Locale.ROOT, " me=(%.2f,%.2f) health=%.1f", mc.player.getZ() - at.z, mc.player.getY() - at.y, mc.player.getHealth())));
            }
            at(go + len, () -> logLocal(mc, "more " + name + " END camera back=" + (mc.getCameraEntity() == mc.player) + " type=" + mc.options.getCameraType() + " locked=" + CamLock.active()));
            t = go + len + 5;
        }
        return t;
    }

    private void husks(Minecraft mc, String what) {
        mc.level.getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, mc.player.getBoundingBox().inflate(40)).forEach(h -> BGBlades.LOGGER.info(String.format(java.util.Locale.ROOT,
                "[autotest] srdmg %s: taken=%.2f%% ahead=%.2f up=%.2f age=%s", what, 100 - h.getHealth() * 100 / h.getMaxHealth(), h.getZ() - mc.player.getZ(), h.getY() - mc.player.getY(), AnimationSystem.current(mc.player))));
    }

    /** =igris (0.144): the red knight standing, from every side; then his cape and plume while he walks, runs, stops, turns, jumps, dashes, crouches, leans on a wall, swims; BGCOMBAT_AUTOTEST_CASES = still,sword,move,world,m1 (0.147),rest. */
    private int igrisScenes(Minecraft mc, int t, Vec3 at) {
        String cases = System.getenv("BGCOMBAT_AUTOTEST_CASES");
        java.util.function.Predicate<String> on = n -> cases == null || java.util.Arrays.asList(cases.split(",")).contains(n);
        java.util.function.BiConsumer<KeyMapping, Boolean> key = (k, down) -> KeyMapping.set(k.getKey(), down);
        Runnable home = () -> {
            for (KeyMapping k : new KeyMapping[]{mc.options.keyUp, mc.options.keyDown, mc.options.keySprint, mc.options.keyJump, mc.options.keyShift, mc.options.keyLeft}) key.accept(k, false);
            mc.player.getAbilities().flying = false;
            mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f 0 0", at.x, at.y, at.z));
        };
        java.util.function.Consumer<String> say = n -> BGBlades.LOGGER.info("[autotest] igris {}: {} fps={}", n, IgrisCloth.report(mc.player), mc.getFps());
        at(t, () -> {
            camReset(mc);
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            mc.player.connection.sendCommand("kill @e[type=minecraft:husk]");
            home.run();
        });
        at(t + 5, () -> character(mc, "igris"));
        t += 30;
        if (on.test("still")) {
            Object[][] views = {{"front", 0.0, 1.3, 2.7}, {"front2", -1.6, 1.5, 2.1}, {"right", -2.6, 1.4, 0.2}, {"back", 0.4, 1.6, -2.8}, {"back2", 1.9, 1.7, -2.0}, {"face", 0.45, 1.75, 1.25}, {"plume", 1.5, 2.2, -0.9}, {"feet", 0.8, 0.8, 1.4}};
            for (Object[] v : views) {
                double y = v[0].equals("face") || v[0].equals("plume") ? 1.65 : v[0].equals("feet") ? 0.4 : 1.05;
                at(t, () -> camAt(mc, at.add((double) v[1], (double) v[2] - 1.78, (double) v[3]), at.add(0, y, 0)));
                at(t + 4, () -> shot(mc, "igris_" + v[0]));
                t += 6;
            }
            at(t, () -> say.accept("still"));
            // (0.145: with him standing still the plume must hang still too: the place of its tip, over three seconds)
            at(t + 1, () -> camAt(mc, at.add(1.9, -0.08, -2.0), at.add(0, 1.05, 0)));
            for (int k = 0; k < 6; k++) {
                final int kk = k;
                at(t + 20 + k * 10, () -> {
                    shot(mc, "igris_calm_" + kk);
                    say.accept("calm " + kk);
                });
            }
            t += 72;
        }
        at(t + 1, () -> {
            camReset(mc);
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        });
        t += 6;
        if (on.test("sword")) {
            // 0.145: the greatsword: standing from every side, then walking, running, jumping, dashing, crouching seen from his right and from behind
            Object[][] views = {{"front", 0.0, 0.2, 4.6}, {"right", -4.6, 0.3, 1.2}, {"left", 4.2, 0.3, 1.2}, {"back", -0.6, 0.6, -4.4}, {"top", -0.8, 4.2, 0.9}, {"near", -2.3, -0.2, 1.9}, {"fist", -1.7, -0.5, 0.7}};
            at(t, () -> home.run());
            t += 12;
            for (Object[] v : views) {
                boolean close = v[0].equals("near") || v[0].equals("fist");
                at(t, () -> camAt(mc, at.add((double) v[1], (double) v[2], (double) v[3]), at.add(close ? -0.6 : -0.4, close ? 0.75 : 0.9, close ? 0.5 : 0.4)));
                at(t + 3, () -> shot(mc, "igris_sword_" + v[0]));
                t += 5;
            }
            at(t, () -> say.accept("sword"));
            for (String view : new String[]{"right", "back"}) {
                boolean back = view.equals("back");
                at(t + 1, () -> {
                    camReset(mc);
                    mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                    home.run();
                    if (!back) camFollow(mc, new Vec3(-5.0, -0.2, -0.6));
                });
                int s = t + 8;
                for (int k = 0; k < 96; k++) {
                    final int kk = k;
                    double v = k < 24 ? 0.216 : k < 60 ? 0.281 : 0;
                    at(s + k, () -> {
                        mc.player.setSprinting(kk >= 24 && kk < 60);
                        key.accept(mc.options.keyUp, kk < 60); // (Epic Fight looks at the keys, not at how he moves)
                        if (kk < 60 && !back) mc.player.setDeltaMovement(0, kk == 50 ? 0.42 : mc.player.getDeltaMovement().y, v);
                    });
                    if (k < 90 && (k < 60 ? k % 3 == 0 : k % 4 == 0)) at(s + k, () -> {
                        shot(mc, String.format("igris_sword_%s_%03d", view, kk));
                        if (kk % 12 == 0) {
                            say.accept("sword " + view + " " + kk);
                            yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch<?> patch = yesman.epicfight.world.capabilities.EpicFightCapabilities.getEntityPatch(mc.player, yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch.class);
                            logLocal(mc, "igris clip " + view + " " + kk + ": " + patch.getClientAnimator().currentMotion() + " " + patch.getClientAnimator().baseLayer.animationPlayer.getRealAnimation());
                        }
                    });
                }
                if (back) {
                    at(s + 50, () -> key.accept(mc.options.keyJump, true));
                    at(s + 52, () -> key.accept(mc.options.keyJump, false));
                }
                at(s + 68, () -> key.accept(mc.options.keyShift, true));
                at(s + 77, () -> key.accept(mc.options.keyShift, false));
                at(s + 80, () -> KeyMapping.click(KeybindManager.DASH.getKey()));
                t = s + 100;
            }
            at(t, () -> {
                camReset(mc);
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                mc.options.hideGui = false;
            });
            at(t + 6, () -> shot(mc, "igris_sword_first"));
            at(t + 7, () -> mc.player.swing(net.minecraft.world.InteractionHand.MAIN_HAND));
            at(t + 10, () -> shot(mc, "igris_sword_first_swing"));
            at(t + 14, () -> mc.player.connection.sendCommand("gamemode survival"));
            at(t + 30, () -> mc.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player)));
            at(t + 36, () -> shot(mc, "igris_sword_inventory"));
            at(t + 37, () -> {
                mc.setScreen(null);
                mc.options.hideGui = true;
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                mc.player.connection.sendCommand("gamemode creative");
            });
            t += 42;
        }
        if (on.test("move")) for (String view : new String[]{"back", "side"}) {
            boolean side = view.equals("side");
            // walk, run, stop, turn round, jump on the run, dash (from the side: moved by hand, the camera going along)
            at(t, () -> {
                home.run();
                if (side) camFollow(mc, new Vec3(-3.3, -0.3, -0.9));
            });
            int s = t + 6;
            if (!side) {
                at(s, () -> key.accept(mc.options.keyUp, true));
                at(s + 20, () -> key.accept(mc.options.keySprint, true));
                at(s + 45, () -> {
                    key.accept(mc.options.keyUp, false);
                    key.accept(mc.options.keySprint, false);
                });
                for (int k = 60; k < 70; k++) at(s + k, () -> mc.player.setYRot(mc.player.getYRot() + 27));
                at(s + 80, () -> key.accept(mc.options.keyJump, true));
                at(s + 82, () -> key.accept(mc.options.keyJump, false));
                at(s + 100, () -> KeyMapping.click(KeybindManager.DASH.getKey()));
                at(s + 118, () -> key.accept(mc.options.keyDown, true));
                at(s + 135, () -> key.accept(mc.options.keyDown, false));
            } else for (int k = 0; k < 60; k++) {
                double v = k < 20 ? 0.216 : k < 42 ? 0.281 : 0;
                at(s + k, () -> mc.player.setDeltaMovement(0, mc.player.getDeltaMovement().y, v));
                if (k == 30) at(s + k, () -> mc.player.setDeltaMovement(0, 0.42, v));
            }
            for (int k = 0; k < (side ? 80 : 140); k += side ? 3 : 4) {
                final int kk = k;
                at(s + k, () -> shot(mc, String.format("igris_%s_%03d", view, kk)));
                if (k % 12 == 0) at(s + k, () -> say.accept(view + " " + kk));
            }
            t = s + (side ? 85 : 145);
            at(t, () -> {
                camReset(mc);
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            });
        }
        if (on.test("world")) {
            // his back against a wall, crouching, in water, a storm, carried far away at once
            at(t, () -> {
                home.run();
                mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "fill %d %d %d %d %d %d minecraft:stone", Mth.floor(at.x) - 2, Mth.floor(at.y), Mth.floor(at.z) - 2, Mth.floor(at.x) + 2, Mth.floor(at.y) + 2, Mth.floor(at.z) - 2));
            });
            at(t + 4, () -> key.accept(mc.options.keyDown, true));
            at(t + 16, () -> key.accept(mc.options.keyDown, false));
            at(t + 20, () -> camAt(mc, at.add(-2.6, -0.3, 0.6), at.add(0, 1, -0.4)));
            at(t + 24, () -> {
                shot(mc, "igris_wall");
                say.accept("wall");
                camReset(mc);
                key.accept(mc.options.keyShift, true);
                camAt(mc, at.add(-2.2, 0.3, -0.2), at.add(0, 0.8, 0));
            });
            at(t + 25, () -> mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "fill %d %d %d %d %d %d minecraft:air", Mth.floor(at.x) - 2, Mth.floor(at.y), Mth.floor(at.z) - 2, Mth.floor(at.x) + 2, Mth.floor(at.y) + 2, Mth.floor(at.z) - 2)));
            at(t + 40, () -> {
                shot(mc, "igris_crouch");
                say.accept("crouch");
                camReset(mc);
                home.run();
                mc.player.connection.sendCommand("weather thunder");
            });
            at(t + 46, () -> camAt(mc, at.add(-2.4, 0.2, -2.2), at.add(0, 1, 0)));
            for (int k : new int[]{90, 100, 110}) at(t + k, () -> {
                shot(mc, "igris_storm" + k);
                say.accept("storm");
            });
            at(t + 112, () -> {
                camReset(mc);
                mc.player.connection.sendCommand("weather clear");
                mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f 180 0", at.x + 30, at.y, at.z));
            });
            at(t + 116, () -> {
                shot(mc, "igris_carried");
                say.accept("carried");
                home.run();
            });
            t += 125;
        }
        // 0.147: the four M1s with the greatsword, on a target: from his right, from behind, from the front left, before his own eyes; then with nobody there
        if (on.test("m1")) for (String view : System.getenv("BGCOMBAT_AUTOTEST_VIEW") != null ? System.getenv("BGCOMBAT_AUTOTEST_VIEW").split(",") : new String[]{"side", "back", "front", "first", "air", "one", "three"}) { // (one, three: he stops after so many)
            boolean few = view.equals("one") || view.equals("three");
            at(t, () -> {
                camReset(mc);
                mc.options.setCameraType(view.equals("first") ? CameraType.FIRST_PERSON : CameraType.THIRD_PERSON_BACK);
                mc.options.hideGui = !view.equals("first");
                mc.gui.getChat().clearMessages(true); // (without the HUD vanilla does not draw the hand)
                mc.player.connection.sendCommand("kill @e[type=minecraft:husk]");
                home.run();
            });
            int s = t + 25;
            if (!view.equals("air")) at(t + 18, () -> mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT,
                    "summon minecraft:husk %.3f %.3f %.3f {PersistenceRequired:1b,NoAI:1b,Rotation:[180f,0f],Attributes:[{Name:\"generic.max_health\",Base:400}],Health:400f}", at.x, at.y, at.z + 2.6)));
            at(s - 3, () -> {
                if (view.equals("side") || view.equals("air") || few) camAt(mc, at.add(-5.6, -0.1, 1.6), at.add(0, 1.0, 1.6));
                if (view.equals("front")) camAt(mc, at.add(3.6, 0.6, 5.2), at.add(0, 0.9, 1.2));
            });
            for (int k = 0; k < (view.equals("one") ? 2 : view.equals("three") ? 21 : 44); k += 2) at(s + k, () -> ClientCombatController.INSTANCE.interceptAttack());
            for (int k = 1; k < 84; k++) {
                final int kk = k;
                if (k < 58 || k % 5 == 0) at(s + k, () -> {
                    shot(mc, String.format("igris_m1_%s_%02d", view, kk));
                    if (!view.equals("side") && !view.equals("air") && !few) return;
                    if (IgrisSword.own(mc.player) < 0.99) BGBlades.LOGGER.info("[autotest] igris SWORD ASTRAY {} {}: {}", view, kk, IgrisSword.own(mc.player));
                    var h = mc.level.getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, mc.player.getBoundingBox().inflate(20)).stream().findFirst().orElse(null);
                    BGBlades.LOGGER.info(String.format(java.util.Locale.ROOT, "[autotest] igris m1 %s %d: %s %s his=%.2f target=%s %s", view, kk, AnimationSystem.current(mc.player), AnimationSystem.age(mc.player), mc.player.getZ() - at.z,
                            h == null ? "-" : String.format(java.util.Locale.ROOT, "%.2f life=%.1f %s", h.getZ() - at.z, h.getHealth(), AnimationSystem.current(h)), dev.bgblades.client.fx.IgrisFx.debug()));
                });
            }
            t = s + 88;
        }
        if (on.test("m1")) at(t, () -> {
            camReset(mc);
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            mc.player.connection.sendCommand("kill @e[type=minecraft:husk]");
            home.run();
        });
        if (on.test("m1")) t += 5;
        if (on.test("rest")) {
            at(t, () -> mc.options.setCameraType(CameraType.FIRST_PERSON));
            at(t + 6, () -> shot(mc, "igris_first"));
            at(t + 7, () -> {
                mc.options.hideGui = false;
                KeyMapping.click(KeybindManager.TRANSFORM.getKey());
                KeyMapping.set(KeybindManager.TRANSFORM.getKey(), true);
            });
            at(t + 12, () -> {
                KeyMapping.set(KeybindManager.TRANSFORM.getKey(), false);
                if (mc.screen instanceof dev.bgblades.client.hud.CharacterWheel w) w.point(60, 0);
            });
            at(t + 18, () -> shot(mc, "igris_wheel"));
            at(t + 13, () -> mc.player.connection.sendCommand("gamemode survival"));
            at(t + 19, () -> mc.setScreen(null));
            at(t + 23, () -> mc.player.connection.sendCommand("gamemode creative"));
            at(t + 20, () -> mc.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player)));
            at(t + 21, () -> shot(mc, "igris_inventory"));
            at(t + 22, () -> {
                mc.setScreen(null);
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                mc.options.hideGui = false;
                KeyMapping.click(KeybindManager.ABILITY_1.getKey());
                KeyMapping.click(KeybindManager.ULTIMATE.getKey());
            });
            at(t + 24, () -> logLocal(mc, "igris has no abilities: character=" + ClientCharacters.of(mc.player) + " action=" + AnimationSystem.current(mc.player)));
            at(t + 26, () -> shot(mc, "igris_hud"));
            at(t + 27, () -> character(mc, "gojo"));
            at(t + 70, () -> shot(mc, "igris_to_gojo"));
            at(t + 71, () -> character(mc, "igris"));
            at(t + 80, () -> {
                shot(mc, "igris_again");
                say.accept("again");
            });
            t += 85;
        }
        return t;
    }

    /** =muichiro (0.169): his looks from every side, then haori and hair while he walks, runs, jumps, turns, dashes, leans on a wall, in a storm; BGCOMBAT_AUTOTEST_CASES = still,move,world,rest. */
    private int muichiroScenes(Minecraft mc, int t, Vec3 at) {
        String cases = System.getenv("BGCOMBAT_AUTOTEST_CASES");
        java.util.function.Predicate<String> on = n -> cases == null || java.util.Arrays.asList(cases.split(",")).contains(n);
        java.util.function.BiConsumer<KeyMapping, Boolean> key = (k, down) -> KeyMapping.set(k.getKey(), down);
        java.util.function.Consumer<String> say = n -> BGBlades.LOGGER.info("[autotest] muichiro {}: {} fps={}", n, MuichiroCloth.report(mc.player), mc.getFps());
        Runnable home = () -> {
            for (KeyMapping k : new KeyMapping[]{mc.options.keyUp, mc.options.keyDown, mc.options.keySprint, mc.options.keyJump, mc.options.keyShift, mc.options.keyLeft}) key.accept(k, false);
            mc.player.getAbilities().flying = false;
            mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f 0 0", at.x, at.y, at.z));
        };
        at(t, () -> {
            camReset(mc);
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            mc.player.connection.sendCommand("kill @e[type=minecraft:husk]");
            home.run();
        });
        at(t + 5, () -> character(mc, "muichiro"));
        t += 30;
        if (on.test("still")) {
            Object[][] views = {{"front", 0.0, 1.2, 2.9, 1.0}, {"front2", -1.6, 1.5, 2.2, 1.0}, {"left", 2.7, 1.3, 0.4, 1.0}, {"right", -2.7, 1.3, 0.2, 1.0}, {"back", 0.4, 1.6, -2.9, 1.0}, {"back2", 1.9, 1.9, -1.9, 1.1}, {"face", 0.0, 1.75, 1.35, 1.65},
                    {"face2", -0.8, 1.75, 1.1, 1.65}, {"tuft", 1.0, 1.95, 0.9, 1.7}, {"chest", 0.0, 1.35, 1.3, 1.2}, {"feet", 0.7, 0.8, 1.6, 0.35}, {"crown", -0.5, 2.7, 0.9, 1.75}, {"top", -0.6, 3.4, -1.2, 1.4}};
            for (Object[] v : views) {
                at(t, () -> camAt(mc, at.add((double) v[1], (double) v[2] - 1.78, (double) v[3]), at.add(0, (double) v[4], 0)));
                at(t + 4, () -> shot(mc, "mu_" + v[0]));
                t += 6;
            }
            for (int k = 0; k < 4; k++) {
                final int kk = k;
                at(t + 10 + k * 12, () -> say.accept("still " + kk));
            }
            t += 52;
        }
        // 0.173: the four M1s with the katana, on a target: from his right, from behind, from the front left, before his own eyes; then with nobody there
        if (on.test("m1")) for (String view : System.getenv("BGCOMBAT_AUTOTEST_VIEW") != null ? System.getenv("BGCOMBAT_AUTOTEST_VIEW").split(",") : new String[]{"side", "back", "front", "first", "air", "one", "three"}) { // (one, three: he stops after so many)
            boolean few = view.equals("one") || view.equals("three");
            at(t, () -> {
                camReset(mc);
                mc.options.setCameraType(view.equals("first") ? CameraType.FIRST_PERSON : CameraType.THIRD_PERSON_BACK);
                mc.options.hideGui = !view.equals("first");
                mc.gui.getChat().clearMessages(true); // (without the HUD vanilla does not draw the hand)
                mc.player.connection.sendCommand("kill @e[type=minecraft:husk]");
                home.run();
            });
            int s = t + 25;
            if (!view.equals("air")) at(t + 18, () -> mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT,
                    "summon minecraft:husk %.3f %.3f %.3f {PersistenceRequired:1b,NoAI:1b,Rotation:[180f,0f],Attributes:[{Name:\"generic.max_health\",Base:400}],Health:400f}", at.x, at.y, at.z + 2.6)));
            at(s - 3, () -> {
                if (view.equals("side") || view.equals("air") || few) camAt(mc, at.add(-5.6, -0.1, 1.6), at.add(0, 1.0, 1.6));
                if (view.equals("front")) camAt(mc, at.add(3.6, 0.6, 5.2), at.add(0, 0.9, 1.2));
            });
            for (int k = 0; k < (view.equals("one") ? 2 : view.equals("three") ? 18 : 40); k += 2) at(s + k, () -> ClientCombatController.INSTANCE.interceptAttack());
            for (int k = 1; k < 112; k++) {
                final int kk = k;
                if (k < 72 || k % 4 == 0) at(s + k, () -> {
                    shot(mc, String.format("mu_m1_%s_%02d", view, kk));
                    if (!view.equals("side") && !view.equals("air") && !few) return;
                    BGBlades.LOGGER.info("[autotest] mu katana {} {}: {}", view, kk, MuichiroKatana.report(mc.player));
                    var h = mc.level.getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, mc.player.getBoundingBox().inflate(20)).stream().findFirst().orElse(null);
                    BGBlades.LOGGER.info(String.format(java.util.Locale.ROOT, "[autotest] mu m1 %s %d: %s %s his=%.2f target=%s %s", view, kk, AnimationSystem.current(mc.player), AnimationSystem.age(mc.player), mc.player.getZ() - at.z,
                            h == null ? "-" : String.format(java.util.Locale.ROOT, "%.2f life=%.1f %s", h.getZ() - at.z, h.getHealth(), AnimationSystem.current(h)), dev.bgblades.client.fx.MuichiroFx.debug()));
                });
            }
            t = s + 116;
        }
        // 0.174: the parry (from the front left, from his right with a blow taken from the husk, before his own eyes, let go), the forward dash into somebody and into nothing
        if (on.test("guard")) {
            String husk = "summon minecraft:husk %.3f %.3f %.3f {PersistenceRequired:1b,NoAI:1b,Rotation:[180f,0f],Attributes:[{Name:\"generic.max_health\",Base:400}],Health:400f}";
            at(t, () -> {
                camReset(mc);
                mc.options.hideGui = true; // (no first person hand and sword in the pictures from outside)
                mc.player.connection.sendCommand("kill @e[type=minecraft:husk]");
                mc.player.connection.sendCommand("gamemode survival");
                home.run();
            });
            int s = t + 24;
            at(s - 4, () -> mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, husk, at.x, at.y, at.z + 4.5)));
            at(s - 1, () -> camAt(mc, at.add(0.9, -0.1, 3.4), at.add(0, 1.0, 0)));
            at(s, () -> key.accept(KeybindManager.BLOCK, true));
            for (int k : new int[]{1, 2, 3, 4, 5, 6, 8, 10, 12, 18, 24, 27, 28, 29, 30, 31, 33, 36, 40, 46, 52, 53, 54, 55, 56, 58, 62}) at(s + k, () -> {
                shot(mc, String.format("mu_m1_guard_%02d", k));
                BGBlades.LOGGER.info("[autotest] mu guard {}: {} {} blocking={} life={} {}", k, AnimationSystem.current(mc.player), AnimationSystem.age(mc.player), ClientCombatController.INSTANCE.isBlockingVisual(), mc.player.getHealth(), MuichiroKatana.report(mc.player));
            });
            at(s + 9, () -> camAt(mc, at.add(-3.0, -0.2, 0.7), at.add(0, 1.0, 0.4)));
            at(s + 26, () -> {
                var server = mc.getSingleplayerServer();
                server.execute(() -> {
                    var p = server.getPlayerList().getPlayer(mc.player.getUUID());
                    var h = p.level().getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, p.getBoundingBox().inflate(6)).stream().findFirst().orElse(null);
                    if (h != null) dev.bgblades.combat.CombatSystem.stunHit(h, p, 4, 10, new Vec3(0, 0, -1), 0.3, 0, CombatAction.STUN_BODY);
                });
            });
            at(s + 38, () -> {
                camReset(mc);
                mc.options.hideGui = false;
                mc.options.setCameraType(CameraType.FIRST_PERSON);
            });
            at(s + 51, () -> {
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                camAt(mc, at.add(-3.0, -0.2, 0.7), at.add(0, 1.0, 0.4));
                key.accept(KeybindManager.BLOCK, false);
            });
            t = s + 66;
            for (String view : new String[]{"dash", "dashfirst", "dashmiss"}) {
                boolean first = view.equals("dashfirst"), miss = view.equals("dashmiss");
                at(t, () -> {
                    camReset(mc);
                    mc.options.setCameraType(first ? CameraType.FIRST_PERSON : CameraType.THIRD_PERSON_BACK);
                    mc.player.connection.sendCommand("gamemode creative");
                    mc.player.connection.sendCommand("gamerule limbLossPercentage 0");
                    mc.player.connection.sendCommand("kill @e[type=minecraft:husk]");
                    mc.gui.getChat().clearMessages(true);
                    home.run();
                });
                int d = t + (view.equals("dash") ? 30 : 70); // (the dash has five seconds to come back)
                if (!miss) at(d - 6, () -> mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, husk, at.x, at.y, at.z + 6)));
                // (his own camera: with another the client does not tell the server where he is, and the blow finds nobody)
                // (unless it is told: from the side)
                if (view.equals("dash")) {
                    at(d - 2, () -> {
                        mc.options.hideGui = true;
                        camAt(mc, at.add(-5.2, 0.1, 4.6), at.add(0, 1.0, 4.6));
                    });
                    for (int k = 0; k < 40; k++) at(d + k, () -> mc.player.connection.send(new net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.PosRot(mc.player.getX(), mc.player.getY(), mc.player.getZ(), mc.player.getYRot(), mc.player.getXRot(), mc.player.onGround())));
                    at(d + 40, () -> mc.options.hideGui = false);
                }
                at(d, () -> {
                    key.accept(mc.options.keyUp, true);
                    KeyMapping.click(KeybindManager.DASH.getKey());
                });
                at(d + 2, () -> key.accept(mc.options.keyUp, false));
                for (int k = 1; k < 40; k++) {
                    final int kk = k;
                    at(d + k, () -> {
                        shot(mc, String.format("mu_m1_%s_%02d", view, kk));
                        var h = mc.level.getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, mc.player.getBoundingBox().inflate(20)).stream().findFirst().orElse(null);
                        BGBlades.LOGGER.info(String.format(java.util.Locale.ROOT, "[autotest] mu %s %d: %s %d his=%.2f target=%s %s", view, kk, AnimationSystem.current(mc.player), AnimationSystem.age(mc.player), mc.player.getZ() - at.z,
                                h == null ? "-" : String.format(java.util.Locale.ROOT, "%.2f life=%.1f", h.getZ() - at.z, h.getHealth()), MuichiroKatana.report(mc.player)));
                    });
                }
                t = d + 44;
            }
        }
        if (on.test("m1") || on.test("guard")) at(t, () -> {
            camReset(mc);
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            mc.player.connection.sendCommand("kill @e[type=minecraft:husk]");
            home.run();
        });
        if (on.test("m1") || on.test("guard")) t += 5;
        if (on.test("move")) for (String view : new String[]{"back", "side", "front"}) {
            boolean back = view.equals("back"), side = view.equals("side");
            at(t, () -> {
                camReset(mc);
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                home.run();
                if (!back) camFollow(mc, side ? new Vec3(-3.2, -0.4, -0.6) : new Vec3(1.4, -0.2, 3.0));
            });
            int s = t + 8;
            for (int k = 0; k < 60; k++) {
                final int kk = k;
                double v = k < 20 ? 0.216 : k < 42 ? 0.281 : 0;
                at(s + k, () -> {
                    mc.player.setSprinting(kk >= 20 && kk < 42);
                    key.accept(mc.options.keyUp, kk < 42); // (Epic Fight looks at the keys, not at how he moves)
                    if (kk < 42 && !back) mc.player.setDeltaMovement(0, kk == 32 ? 0.42 : mc.player.getDeltaMovement().y, v);
                });
            }
            if (back) {
                at(s + 32, () -> key.accept(mc.options.keyJump, true));
                at(s + 34, () -> key.accept(mc.options.keyJump, false));
                for (int k = 60; k < 70; k++) at(s + k, () -> mc.player.setYRot(mc.player.getYRot() + 27));
                at(s + 82, () -> KeyMapping.click(KeybindManager.DASH.getKey()));
            }
            for (int k = 0; k < (back ? 104 : 64); k += 4) {
                final int kk = k;
                at(s + k, () -> {
                    shot(mc, String.format("mu_%s_%03d", view, kk));
                    if (kk % 12 == 0) say.accept(view + " " + kk);
                });
            }
            t = s + (back ? 108 : 68);
        }
        if (on.test("world")) {
            String wall = String.format(java.util.Locale.ROOT, "fill %d %d %d %d %d %d minecraft:", Mth.floor(at.x) - 2, Mth.floor(at.y), Mth.floor(at.z) - 2, Mth.floor(at.x) + 2, Mth.floor(at.y) + 2, Mth.floor(at.z) - 2);
            at(t, () -> {
                camReset(mc);
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                home.run();
                mc.player.connection.sendCommand(wall + "stone");
            });
            at(t + 4, () -> key.accept(mc.options.keyDown, true));
            at(t + 16, () -> key.accept(mc.options.keyDown, false));
            at(t + 20, () -> camAt(mc, at.add(-2.6, -0.3, 0.6), at.add(0, 1, -0.4)));
            at(t + 24, () -> {
                shot(mc, "mu_wall");
                say.accept("wall");
                mc.player.connection.sendCommand(wall + "air");
                key.accept(mc.options.keyShift, true);
            });
            at(t + 38, () -> {
                shot(mc, "mu_crouch");
                say.accept("crouch");
                home.run();
                mc.player.connection.sendCommand("weather thunder");
                camAt(mc, at.add(-2.2, 0.2, -2.2), at.add(0, 1, 0));
            });
            for (int k : new int[]{84, 94, 104}) at(t + k, () -> {
                shot(mc, "mu_storm" + k);
                say.accept("storm");
            });
            at(t + 106, () -> {
                camReset(mc);
                mc.player.connection.sendCommand("weather clear");
                mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f 180 0", at.x + 30, at.y, at.z));
            });
            at(t + 110, () -> {
                shot(mc, "mu_carried");
                say.accept("carried");
                home.run();
            });
            t += 116;
        }
        if (on.test("rest")) {
            at(t, () -> {
                camReset(mc);
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                mc.options.hideGui = false;
            });
            at(t + 6, () -> shot(mc, "mu_first"));
            at(t + 7, () -> {
                KeyMapping.click(KeybindManager.TRANSFORM.getKey());
                KeyMapping.set(KeybindManager.TRANSFORM.getKey(), true);
            });
            at(t + 12, () -> {
                KeyMapping.set(KeybindManager.TRANSFORM.getKey(), false);
                if (mc.screen instanceof dev.bgblades.client.hud.CharacterWheel w) w.point(-60, 20);
            });
            at(t + 13, () -> mc.player.connection.sendCommand("gamemode survival"));
            at(t + 18, () -> shot(mc, "mu_wheel"));
            at(t + 19, () -> mc.setScreen(null));
            at(t + 20, () -> mc.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player)));
            at(t + 22, () -> {
                BGBlades.LOGGER.info("[autotest] muichiro inventory screen={}", mc.screen);
                shot(mc, "mu_inventory");
            });
            at(t + 25, () -> {
                mc.setScreen(null);
                mc.player.connection.sendCommand("gamemode creative");
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                ClientCombatController.INSTANCE.interceptAttack();
                KeyMapping.click(KeybindManager.ABILITY_1.getKey());
                KeyMapping.click(KeybindManager.ULTIMATE.getKey());
            });
            at(t + 28, () -> {
                logLocal(mc, "muichiro has only his M1s: character=" + ClientCharacters.of(mc.player) + " action=" + AnimationSystem.current(mc.player));
                shot(mc, "mu_hud");
                mc.options.hideGui = true;
                character(mc, "igris");
            });
            at(t + 50, () -> shot(mc, "mu_to_igris"));
            at(t + 51, () -> character(mc, "muichiro"));
            at(t + 66, () -> {
                shot(mc, "mu_again");
                say.accept("again");
            });
            at(t + 67, () -> mc.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player)));
            at(t + 71, () -> {
                BGBlades.LOGGER.info("[autotest] muichiro second inventory screen={}", mc.screen);
                shot(mc, "mu_inventory2");
                mc.setScreen(null);
            });
            t += 74;
        }
        return t;
    }

    /** 0.203: Genos: his looks from all round, the closed fists with their talons, the arms black and alight, walking and running, first person, inventory, wheel (case look); 0.223: his M1s (m1; BGCOMBAT_AUTOTEST_VIEW), the arms burning on and cooling down (cool). */
    private int genosScenes(Minecraft mc, int t, Vec3 at) {
        java.util.function.BiConsumer<KeyMapping, Boolean> key = (k, down) -> KeyMapping.set(k.getKey(), down);
        Runnable home = () -> mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f 0 0", at.x, at.y, at.z));
        at(t, () -> {
            camReset(mc);
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            mc.player.connection.sendCommand("kill @e[type=minecraft:husk]");
            home.run();
        });
        at(t + 5, () -> character(mc, "genos"));
        t += 30;
        String cases = System.getenv("BGCOMBAT_AUTOTEST_CASES");
        java.util.function.Predicate<String> on = c -> cases == null || java.util.List.of(cases.split(",")).contains(c);
        if (on.test("m1")) for (String view : System.getenv("BGCOMBAT_AUTOTEST_VIEW") != null ? System.getenv("BGCOMBAT_AUTOTEST_VIEW").split(",") : new String[]{"side", "back", "front", "first", "air", "close"}) {
            boolean outside = java.util.List.of("side", "air", "close").contains(view);
            at(t, () -> {
                camReset(mc);
                mc.options.setCameraType(view.equals("first") ? CameraType.FIRST_PERSON : CameraType.THIRD_PERSON_BACK);
                mc.options.hideGui = !view.equals("first");
                mc.gui.getChat().clearMessages(true);
                mc.player.connection.sendCommand("kill @e[type=minecraft:husk]");
                home.run();
            });
            int s = t + 25;
            if (!view.equals("air")) at(t + 18, () -> mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT,
                    "summon minecraft:husk %.3f %.3f %.3f {PersistenceRequired:1b,NoAI:1b,Rotation:[180f,0f],Attributes:[{Name:\"generic.max_health\",Base:400}],Health:400f}", at.x, at.y, at.z + 2.6)));
            at(s - 3, () -> {
                if (view.equals("side") || view.equals("air")) camAt(mc, at.add(-5.2, -0.1, 1.8), at.add(0, 1.0, 1.8));
                if (view.equals("close")) camAt(mc, at.add(-2.6, -0.1, 1.0), at.add(0, 1.15, 1.3));
                if (view.equals("front")) camAt(mc, at.add(3.6, 0.4, 5.4), at.add(0, 0.9, 1.4));
            });
            for (int k = 0; k < 44; k += 2) at(s + k, () -> ClientCombatController.INSTANCE.interceptAttack());
            for (int k = 1; k < 80; k++) {
                final int kk = k;
                if (k < 62 || k % 4 == 0) at(s + k, () -> {
                    shot(mc, String.format("ge_m1_%s_%02d", view, kk));
                    if (!outside) return;
                    var h = mc.level.getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, mc.player.getBoundingBox().inflate(20)).stream().findFirst().orElse(null);
                    BGBlades.LOGGER.info(String.format(java.util.Locale.ROOT, "[autotest] ge m1 %s %d: %s %s his=%.2f target=%s %s", view, kk, AnimationSystem.current(mc.player), AnimationSystem.age(mc.player), mc.player.getZ() - at.z,
                            h == null ? "-" : String.format(java.util.Locale.ROOT, "%.2f y=%.2f life=%.1f %s", h.getZ() - at.z, h.getY() - at.y, h.getHealth(), AnimationSystem.current(h)), dev.bgblades.client.fx.GenosFx.debug(mc.player)));
                });
            }
            t = s + 84;
        }
        if (on.test("cool")) {
            at(t, () -> {
                camReset(mc);
                mc.options.hideGui = true;
                mc.player.connection.sendCommand("kill @e[type=minecraft:husk]");
                home.run();
            });
            at(t + 22, () -> camAt(mc, at.add(-1.7, -0.2, 2.6), at.add(0, 1.1, 0.4)));
            at(t + 25, () -> ClientCombatController.INSTANCE.interceptAttack());
            for (int k = 15; k < 225; k += k < 105 ? 15 : 6) {
                final int kk = k;
                at(t + 25 + k, () -> {
                    shot(mc, String.format("ge_cool_%03d", kk));
                    BGBlades.LOGGER.info("[autotest] ge cool {}: {}", kk, dev.bgblades.client.fx.GenosFx.debug(mc.player));
                });
            }
            t += 255;
        }
        if (on.test("c")) t = genosC(mc, t, at);
        if (on.test("u")) t = genosU(mc, t, at);
        if (on.test("uc")) t = genosUC(mc, t, at);
        if (on.test("ug")) t = genosUG(mc, t, at);
        if (on.test("ux")) t = genosUX(mc, t, at);
        if (on.test("bar")) t = genosBar(mc, t, at);
        if (on.test("g")) t = genosG(mc, t, at);
        if (on.test("f")) t = genosF(mc, t, at);
        if (on.test("dash")) t = genosDash(mc, t, at);
        if (on.test("x")) t = genosX(mc, t, at);
        if (on.test("z")) t = genosZ(mc, t, at);
        if (!on.test("look")) return t + 4;
        Object[][] views = {{"front", 0.0, 1.2, 2.9, 1.0}, {"front2", -1.6, 1.5, 2.2, 1.0}, {"left", 2.7, 1.3, 0.4, 1.0}, {"right", -2.7, 1.3, 0.2, 1.0}, {"back", 0.4, 1.6, -2.9, 1.0}, {"face", 0.0, 1.75, 1.35, 1.65}, {"face2", -0.8, 1.75, 1.1, 1.65}, {"crown", -0.5, 2.7, 0.9, 1.75},
                {"fist", -1.25, 0.95, 0.75, 0.75}, {"fist2", -0.35, 0.65, 1.15, 0.75}, {"shoulder", -1.5, 1.6, 0.5, 1.35}, {"feet", 0.7, 0.8, 1.6, 0.35}};
        for (boolean lit : new boolean[]{false, true}) for (Object[] v : views) {
            if (lit && !java.util.List.of("front2", "right", "fist", "shoulder").contains((String) v[0])) continue;
            at(t, () -> {
                dev.bgblades.client.FighterSkin.kindle(mc.player.getId(), lit ? 1 : 0);
                double x = ((String) v[0]).startsWith("fist") || v[0].equals("shoulder") ? -0.33 : 0;
                camAt(mc, at.add((double) v[1], (double) v[2] - 1.78, (double) v[3]), at.add(x, (double) v[4], 0));
            });
            at(t + 4, () -> shot(mc, "ge_" + v[0] + (lit ? "_lit" : "")));
            t += 6;
        }
        at(t, () -> dev.bgblades.client.FighterSkin.kindle(mc.player.getId(), 0));
        for (String view : new String[]{"side", "front"}) {
            at(t, () -> {
                camReset(mc);
                home.run();
                camFollow(mc, view.equals("side") ? new Vec3(-3.2, -0.4, -0.6) : new Vec3(1.4, -0.2, 3.0));
            });
            for (int k = 0; k < 48; k++) {
                final int kk = k;
                at(t + 8 + k, () -> {
                    mc.player.setSprinting(kk >= 20 && kk < 42);
                    key.accept(mc.options.keyUp, kk < 42);
                    if (kk < 42) mc.player.setDeltaMovement(0, kk == 32 ? 0.42 : mc.player.getDeltaMovement().y, kk < 20 ? 0.216 : 0.281);
                    if (kk % 5 == 0) shot(mc, String.format("ge_%s_%02d", view, kk));
                });
            }
            t += 60;
        }
        at(t, () -> {
            camReset(mc);
            home.run();
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.options.hideGui = false;
        });
        at(t + 8, () -> shot(mc, "ge_first"));
        at(t + 9, () -> {
            KeyMapping.click(KeybindManager.TRANSFORM.getKey());
            KeyMapping.set(KeybindManager.TRANSFORM.getKey(), true);
        });
        at(t + 13, () -> {
            KeyMapping.set(KeybindManager.TRANSFORM.getKey(), false);
            if (mc.screen instanceof dev.bgblades.client.hud.CharacterWheel w) w.point(30, 52);
        });
        at(t + 20, () -> {
            shot(mc, "ge_wheel");
            mc.setScreen(null);
            mc.player.connection.sendCommand("gamemode survival");
        });
        at(t + 26, () -> mc.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player)));
        at(t + 29, () -> {
            shot(mc, "ge_inventory");
            mc.setScreen(null);
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            KeyMapping.click(KeybindManager.ABILITY_4.getKey()); // (0.228: he has the first three; the last not yet)
            KeyMapping.click(KeybindManager.ULTIMATE.getKey());
        });
        at(t + 33, () -> {
            logLocal(mc, "genos has no fourth and no ultimate: character=" + ClientCharacters.of(mc.player) + " action=" + AnimationSystem.current(mc.player));
            mc.player.connection.sendCommand("gamemode creative");
            character(mc, "gojo"); // (from one to the other, and back)
        });
        at(t + 75, () -> shot(mc, "ge_to_gojo"));
        at(t + 76, () -> character(mc, "genos"));
        at(t + 92, () -> shot(mc, "ge_again"));
        return t + 96;
    }

    /** 0.228: his third (case c; BGCOMBAT_AUTOTEST_VIEW): held for a while, then let go: at a target, at the ground, at a wall, up a stair of blocks, tapped, struck out of it, done to the player. */
    private int genosC(Minecraft mc, int t, Vec3 from) {
        final Vec3 at = new Vec3(from.x, -60, from.z);
        final String some = System.getenv("BGCOMBAT_AUTOTEST_VIEW");
        final int x = Mth.floor(at.x), y = Mth.floor(at.y), z = Mth.floor(at.z);
        for (String view : new String[]{"back", "side", "palm", "hand", "first", "ground", "groundfirst", "wall", "stairs", "up", "down", "tap", "hurt", "struck", "run", "sky", "splash", "air", "airfront", "airback", "airfirst", "airlook", "airroof", "airhigh", "airhurt", "airstruck"}) {
            if (some != null && !java.util.List.of(some.split(",")).contains(view)) continue;
            final boolean first = view.endsWith("first"), ground = view.startsWith("ground") || view.equals("stairs") || view.equals("splash"), struck = view.endsWith("struck"), air = view.startsWith("air"), airCam = air && !view.equals("airback") && !view.equals("airfirst") && !view.equals("airlook");
            final boolean target = !ground && !view.equals("wall") && !view.equals("sky") || view.equals("splash");
            final int held = view.equals("tap") ? 2 : view.endsWith("hurt") ? 60 : 44;
            final float pitch = ground ? view.equals("stairs") ? 22 : 24 : view.equals("up") ? -42 : view.equals("down") ? 48 : view.equals("sky") ? -70 : 2;
            at(t, () -> {
                camReset(mc);
                dev.bgblades.config.CombatConfig.get().genosS3CooldownTicks = dev.bgblades.config.CombatConfig.get().genosS3MissCooldownTicks = 20;
                mc.options.setCameraType(first ? CameraType.FIRST_PERSON : CameraType.THIRD_PERSON_BACK);
                mc.options.hideGui = !first && !view.endsWith("back");
                mc.gui.getChat().clearMessages(true);
                mc.player.connection.sendCommand("kill @e[type=minecraft:husk]");
                mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "fill %d %d %d %d %d %d minecraft:air", x - 5, y, z - 3, x + 5, y + 9, z + 26));
                if (view.equals("wall")) mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "fill %d %d %d %d %d %d minecraft:stone_bricks", x - 5, y, z + 9, x + 5, y + 6, z + 9));
                if (view.equals("stairs")) {
                    mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "fill %d %d %d %d %d %d minecraft:stone", x - 5, y, z + 4, x, y, z + 8));
                    mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "fill %d %d %d %d %d %d minecraft:stone_slab", x + 2, y, z + 2, x + 2, y, z + 8));
                }
                mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f 0 %.1f", at.x, at.y, at.z, pitch));
            });
            if (target) at(t + 18, () -> mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT,
                    "summon minecraft:husk %.3f %.3f %.3f {PersistenceRequired:1b,NoAI:1b,NoGravity:%db,Rotation:[180f,0f],Attributes:[{Name:\"generic.max_health\",Base:400}],Health:400f}", at.x + (view.equals("splash") ? 1.6 : 0), at.y + (view.equals("up") ? 6 : 0), at.z + (view.equals("up") ? 6.5 : view.equals("splash") ? 4 : struck ? 6 : 9), view.equals("up") ? 1 : 0)));
            at(t + 24, () -> {
                if (view.equals("side") || view.equals("up") || view.equals("down") || view.equals("tap") || view.equals("hurt") || view.equals("sky")) camAt(mc, at.add(-4.6, -0.2, 2.4), at.add(0, 1.2, 1.8));
                if (view.equals("palm")) camAt(mc, at.add(-1.3, 0.1, 3.3), at.add(-0.2, 1.35, 0.6));
                if (view.equals("hand")) camAt(mc, at.add(-1.5, 0.35, -0.1), at.add(-0.25, 1.4, 1.0));
                if (view.equals("ground") || view.equals("stairs") || view.equals("splash")) camAt(mc, at.add(-4.5, 2.2, 1.0), at.add(0, 0.3, 4.0));
                if (view.equals("wall")) camAt(mc, at.add(-3.5, 0.6, 3.0), at.add(0, 1.5, 9.0));
                if (view.equals("run")) mc.options.keyUp.setDown(true);
            });
            int s = t + 30;
            // 0.246: jumped into it
            if (air) {
                if (view.equals("airroof")) at(t + 10, () -> mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "fill %d %d %d %d %d %d minecraft:stone_bricks", x - 2, y + 3, z - 2, x + 2, y + 3, z + 2)));
                at(t + 24, () -> {
                    if (airCam && !view.equals("airfront")) camAt(mc, at.add(-5.6, 0.6, 2.0), at.add(0, 2.4, 1.0));
                    if (view.equals("airfront")) camAt(mc, at.add(-2.6, 0.8, 3.8), at.add(0, 2.6, 0));
                });
                at(s - 4, () -> {
                    if (airCam) mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f 0 2", at.x, at.y + (view.equals("airhigh") ? 5 : 1.1), at.z));
                    else mc.options.keyJump.setDown(true);
                });
                at(s - 2, () -> mc.options.keyJump.setDown(false));
                // (his keys must not move him)
                if (view.equals("airlook")) at(s + 6, () -> mc.options.keyUp.setDown(true));
                if (view.equals("airlook")) at(s + 60, () -> mc.options.keyUp.setDown(false));
            }
            at(s, () -> {
                if (!struck) {
                    KeyMapping.click(KeybindManager.ABILITY_3.getKey());
                    KeyMapping.set(KeybindManager.ABILITY_3.getKey(), true);
                } else serverRun(mc, server -> {
                    var p = server.getPlayerList().getPlayer(mc.player.getUUID());
                    p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                    for (var h : p.level().getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, p.getBoundingBox().inflate(12))) dev.bgblades.combat.GenosShotSystem.act(h, p);
                });
            });
            if (view.equals("run")) at(s + 10, () -> mc.options.keyUp.setDown(false));
            if (view.endsWith("hurt")) at(s + 30, () -> serverRun(mc, server -> dev.bgblades.combat.state.CombatStates.get(server.getPlayerList().getPlayer(mc.player.getUUID())).setType(dev.bgblades.combat.state.CombatStateType.HITSTUN, 12)));
            at(s + held, () -> {
                KeyMapping.set(KeybindManager.ABILITY_3.getKey(), false);
                if (struck) serverRun(mc, server -> {
                    var p = server.getPlayerList().getPlayer(mc.player.getUUID());
                    for (var h : p.level().getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, p.getBoundingBox().inflate(12))) dev.bgblades.combat.GenosShotSystem.release(h);
                });
            });
            if (view.equals("ground") || view.equals("stairs")) at(s + 66, () -> camAt(mc, at.add(-0.2, 3.0, 1.6), at.add(0, 0, 3.6)));
            for (int k = 1; k < 100; k++) {
                final int kk = k;
                at(s + k, () -> {
                    if (airCam) mc.player.connection.send(new net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.PosRot(mc.player.getX(), mc.player.getY(), mc.player.getZ(), mc.player.getYRot(), mc.player.getXRot(), mc.player.onGround()));
                    if (view.equals("airlook") && kk < 70) mc.player.turn(8 / 0.15, 2.5 * Math.cos(kk * 0.2) / 0.15);
                    if (air || kk < 26 || kk % 8 == 0 || kk > held - 2 && kk < held + 26) shot(mc, String.format("ge_c_%s_%02d", view, kk));
                    var h = mc.level.getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, mc.player.getBoundingBox().inflate(40)).stream().findFirst().orElse(null);
                    if (kk % 3 == 0) BGBlades.LOGGER.info(String.format(java.util.Locale.ROOT, "[autotest] ge c %s %d: %s %s his=%.2f,%.2f life=%.1f target=%s cd=%d %s", view, kk, AnimationSystem.current(mc.player), AnimationSystem.age(mc.player), mc.player.getZ() - at.z, mc.player.getY() - at.y, mc.player.getHealth(),
                            h == null ? "-" : String.format(java.util.Locale.ROOT, "%.2f,%.2f life=%.1f %s", h.getZ() - at.z, h.getY() - at.y, h.getHealth(), AnimationSystem.current(h)), dev.bgblades.client.fx.AkazaFx.cooldown(2), dev.bgblades.client.fx.GenosShotFx.debug(struck && h != null ? h : mc.player)));
                });
            }
            t = s + 102;
            if (struck) at(t, () -> mc.player.connection.sendCommand("gamemode creative"));
        }
        at(t, () -> {
            camReset(mc);
            mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "fill %d %d %d %d %d %d minecraft:air", x - 5, y, z - 3, x + 5, y + 9, z + 26));
        });
        return t + 2;
    }

    /** 0.228: the punch at the end of his forward dash, with somebody there and without, and the parry (case dash). */
    private int genosDash(Minecraft mc, int t, Vec3 at) {
        final String some = System.getenv("BGCOMBAT_AUTOTEST_VIEW");
        for (String view : new String[]{"dash", "dashfirst", "dashmiss", "parry", "parryfirst"}) {
            if (some != null && !java.util.List.of(some.split(",")).contains(view)) continue;
            final boolean parry = view.startsWith("parry");
            at(t, () -> {
                camReset(mc);
                mc.options.setCameraType(view.endsWith("first") ? CameraType.FIRST_PERSON : CameraType.THIRD_PERSON_BACK);
                mc.options.hideGui = !view.endsWith("first");
                mc.player.connection.sendCommand("kill @e[type=minecraft:husk]");
                mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f 0 0", at.x, at.y, at.z));
            });
            if (!view.equals("dashmiss")) at(t + 18, () -> mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT,
                    "summon minecraft:husk %.3f %.3f %.3f {PersistenceRequired:1b,NoAI:1b,Rotation:[180f,0f],Attributes:[{Name:\"generic.max_health\",Base:400}],Health:400f}", at.x, at.y, at.z + (parry ? 1.6 : 4.5))));
            int s = t + 90; // (the dash needs time to come back)
            at(s - 4, () -> {
                if (view.equals("dash") || view.equals("dashmiss")) camAt(mc, at.add(-4.4, -0.2, 3.0), at.add(0, 1.0, 3.2));
                if (view.equals("parry")) camAt(mc, at.add(-1.4, 0.0, 2.6), at.add(0, 1.2, 0));
            });
            at(s, () -> {
                if (!parry) KeyMapping.click(KeybindManager.DASH.getKey());
                else KeyMapping.set(KeybindManager.BLOCK.getKey(), true);
            });
            if (parry) at(s + 14, () -> serverRun(mc, server -> {
                var p = server.getPlayerList().getPlayer(mc.player.getUUID());
                for (var h : p.level().getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, p.getBoundingBox().inflate(5))) dev.bgblades.combat.CombatSystem.stunHit(h, p, 2, 10, new Vec3(0, 0, -1), 0.2, 0, dev.bgblades.combat.CombatAction.STUN_BODY);
            }));
            if (parry) at(s + 28, () -> KeyMapping.set(KeybindManager.BLOCK.getKey(), false));
            for (int k = 1; k < 36; k++) {
                final int kk = k;
                at(s + k, () -> {
                    // (with the camera off him the game no longer tells the server where he is)
                    if (view.equals("dash")) mc.player.connection.send(new net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.Pos(mc.player.getX(), mc.player.getY(), mc.player.getZ(), true));
                    shot(mc, String.format("ge_%s_%02d", view, kk));
                    var h = mc.level.getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, mc.player.getBoundingBox().inflate(20)).stream().findFirst().orElse(null);
                    BGBlades.LOGGER.info(String.format(java.util.Locale.ROOT, "[autotest] ge c %s %d: %s %s his=%.2f life=%.1f target=%s %s", view, kk, AnimationSystem.current(mc.player), AnimationSystem.age(mc.player), mc.player.getZ() - at.z, mc.player.getHealth(),
                            h == null ? "-" : String.format(java.util.Locale.ROOT, "%.2f life=%.1f %s", h.getZ() - at.z, h.getHealth(), AnimationSystem.current(h)), dev.bgblades.client.fx.GenosFx.debug(mc.player)));
                });
            }
            t = s + 38;
        }
        return t;
    }

    /** 0.224: his first ability (BGCOMBAT_AUTOTEST_CASES=z; BGCOMBAT_AUTOTEST_VIEW = which): from all round, nobody there, on the move, a wall, a step, one that dies of it, done to the player, stopped by a blow. */
    private int genosZ(Minecraft mc, int t, Vec3 at) {
        final String some = System.getenv("BGCOMBAT_AUTOTEST_VIEW");
        final int x = Mth.floor(at.x), y = Mth.floor(at.y), z = Mth.floor(at.z);
        for (String name : new String[]{"side", "back", "front", "first", "miss", "run", "strafe", "far", "wall", "up", "kill", "struck", "hurt", "video", "film", "spin", "flame", "flamefront", "hurtlate", "hole", "tight", "viewfirst", "viewtight",
                "armfilm", "armside", "armback", "armfront", "armfirst", "armwall", "armup", "armhole", "armkill", "armstruck", "armrun", "armstrafe", "armtight", "armviewtight", "armlate", "armearly", "armhurt", "armtoolate"}) {
            if (some != null && !java.util.List.of(some.split(",")).contains(name)) continue;
            // (0.232: arm... = the key of his second pressed after the blast)
            final boolean arm = name.startsWith("arm");
            final String view = arm ? name.substring(3) : name;
            final boolean struck = view.endsWith("struck"), first = view.endsWith("first"), film = view.equals("film") || view.startsWith("view"), awake = view.equals("run");
            final boolean cam = java.util.List.of("side", "miss", "wall", "up", "kill", "video", "spin", "flame", "flamefront", "hole", "tight", "late", "early", "toolate").contains(view) && !(arm && java.util.List.of("up", "hole").contains(view)), every = true;
            final double hx = view.equals("strafe") ? 1.0 : 0, hz = view.equals("far") ? 7.0 : view.equals("strafe") ? 3.5 : struck ? 3.5 : 4.5;
            at(t, () -> {
                camReset(mc);
                dev.bgblades.config.CombatConfig.get().cinematicCamera = film || view.equals("back");
                dev.bgblades.config.CombatConfig.get().genosS1CooldownTicks = dev.bgblades.config.CombatConfig.get().genosS1MissCooldownTicks = 20;
                mc.options.setCameraType(first ? CameraType.FIRST_PERSON : CameraType.THIRD_PERSON_BACK);
                mc.options.hideGui = !first && !view.endsWith("back");
                mc.gui.getChat().clearMessages(true);
                mc.player.connection.sendCommand("kill @e[type=minecraft:husk]");
                mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "fill %d %d %d %d %d %d minecraft:air", x - 9, y, z - 14, x + 9, y + 6, z + 22));
                if (view.endsWith("tight")) for (int w : new int[]{-3, 3}) mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "fill %d %d %d %d %d %d minecraft:stone", x + w, y, z - 12, x + w, y + 3, z + 20));
                mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "fill %d %d %d %d %d %d minecraft:grass_block", x - 9, y - 1, z - 14, x + 9, y - 1, z + 22));
                // (for the arm: where it dashes and where it is thrown)
                mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "fill %d %d %d %d %d %d minecraft:air", x - 9, y, z + 23, x + 9, y + 6, z + 52));
                mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "fill %d %d %d %d %d %d minecraft:grass_block", x - 9, y - 1, z + 23, x + 9, y - 1, z + 52));
                mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "fill %d %d %d %d %d %d minecraft:dirt", x - 9, y - 2, z - 14, x + 9, y - 2, z + 52));
                if (view.equals("hole")) mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "fill %d %d %d %d %d %d minecraft:air", x - 9, y - 2, z + (arm ? 36 : -3), x + 9, y - 1, z + (arm ? 46 : -1)));
                if (view.equals("wall")) mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "fill %d %d %d %d %d %d minecraft:stone", x - 3, y, z + 6, x + 3, y + 3, z + 6));
                if (view.equals("up")) mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "fill %d %d %d %d %d %d minecraft:stone", x - 3, y, z + (arm ? 16 : 3), x + 3, y, z + (arm ? 33 : 9)));
                mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f 0 8", at.x, at.y, at.z));
            });
            if (!view.equals("miss")) at(t + 18, () -> mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT,
                    "summon minecraft:husk %.3f %.3f %.3f {PersistenceRequired:1b,%sRotation:[180f,0f],Attributes:[{Name:\"generic.max_health\",Base:%d}],Health:%df}", at.x + hx, at.y + (view.equals("up") && !arm ? 1 : 0), at.z + hz, awake ? "" : "NoAI:1b,",
                    view.equals("kill") ? 40 : 400, view.equals("kill") ? arm ? 15 : 10 : 400)));
            at(t + 24, () -> {
                if (cam) camAt(mc, at.add(view.equals("miss") ? -7.0 : -13.5, 3.4, 4.5), at.add(0, 1.4, 4.5));
                if (view.equals("spin")) camAt(mc, at.add(6.5, 3.2, 3.0), at.add(-1.5, 0.6, 10.0));
                if (view.equals("flame")) camAt(mc, at.add(-8.5, 2.6, 5.0), at.add(0.5, 1.4, -1.0));
                if (view.equals("flamefront")) camAt(mc, at.add(3.6, 2.4, -9.0), at.add(0, 1.2, 4.0));
                if (view.equals("video")) camAt(mc, at.add(-3.6, 1.9, 1.6), at.add(0.3, 0.9, 4.9)); // (as in the user's clip of 0.225)
                if (view.equals("front")) camAt(mc, at.add(3.4, 0.5, 9.0), at.add(0, 0.9, 3.0));
                if (view.equals("run")) mc.options.keyUp.setDown(true);
                if (view.equals("run") || view.equals("strafe")) mc.options.keyLeft.setDown(true);
            });
            int s = t + 28;
            at(s, () -> {
                if (!struck) KeyMapping.click(KeybindManager.ABILITY_1.getKey());
                else serverRun(mc, server -> {
                    var p = server.getPlayerList().getPlayer(mc.player.getUUID());
                    for (var h : p.level().getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, p.getBoundingBox().inflate(9))) {
                        h.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.FEET, p.position());
                        dev.bgblades.combat.GenosRushSystem.act(h);
                    }
                });
            });
            if (arm) at(s + (view.equals("late") ? 124 : view.equals("early") ? 70 : view.equals("toolate") ? 134 : 99), () -> {
                if (!struck) KeyMapping.click(KeybindManager.ABILITY_2.getKey());
                else serverRun(mc, server -> {
                    var p = server.getPlayerList().getPlayer(mc.player.getUUID());
                    for (var h : p.level().getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, p.getBoundingBox().inflate(20))) dev.bgblades.combat.GenosBlazeSystem.ask(h);
                });
            });
            if (view.startsWith("hurt")) at(s + (arm ? 124 : view.equals("hurt") ? 5 : 74), () -> serverRun(mc, server -> {
                var p = server.getPlayerList().getPlayer(mc.player.getUUID());
                dev.bgblades.combat.state.CombatStates.get(p).setType(dev.bgblades.combat.state.CombatStateType.HITSTUN, 12);
            }));
            at(s + 12, () -> {
                mc.options.keyUp.setDown(false);
                mc.options.keyLeft.setDown(false);
            });
            for (int k = 1; k < (arm ? 236 : 180); k++) {
                final int kk = k;
                at(s + k, () -> {
                    if (kk > (arm ? 92 : 50) && kk < (arm ? 214 : 162) && kk % 2 == 0 || kk % 6 == 0 || !arm && kk > 9 && kk < 58) shot(mc, String.format("ge_z_%s_%02d", name, kk));
                    var h = mc.level.getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, mc.player.getBoundingBox().inflate(40)).stream().findFirst().orElse(null);
                    final String here = String.format(java.util.Locale.ROOT, "[autotest] ge z %s %d: %s %s his=%.2f,%.2f,%.2f yaw=%.0f life=%.1f target=%s cd=%d %s", name, kk, AnimationSystem.current(mc.player), AnimationSystem.age(mc.player),
                            mc.player.getX() - at.x, mc.player.getY() - at.y, mc.player.getZ() - at.z, mc.player.getYRot(), mc.player.getHealth(),
                            h == null ? "-" : String.format(java.util.Locale.ROOT, "%.2f,%.2f,%.2f d=%.2f life=%.1f %s", h.getX() - at.x, h.getY() - at.y, h.getZ() - at.z, h.position().subtract(mc.player.position()).horizontalDistance(), h.getHealth(), AnimationSystem.current(h)),
                            dev.bgblades.client.fx.AkazaFx.cooldown(0), dev.bgblades.client.fx.GenosRushFx.debug(struck && h != null ? h : mc.player));
                    final int id = h == null ? -1 : h.getId();
                    serverRun(mc, server -> {
                        var p = server.getPlayerList().getPlayer(mc.player.getUUID());
                        var e = p.level().getEntity(id);
                        BGBlades.LOGGER.info(here + (e == null ? " | server his z=" + String.format(java.util.Locale.ROOT, "%.2f", p.getZ() - at.z) : String.format(java.util.Locale.ROOT, " | server his z=%.2f d=%.2f y=%.2f", p.getZ() - at.z, e.position().subtract(p.position()).horizontalDistance(), e.getY() - at.y)));
                    });
                });
            }
            t = s + (arm ? 240 : struck ? 200 : 182);
        }
        at(t, () -> {
            camReset(mc);
            mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "fill %d %d %d %d %d %d minecraft:air", x - 9, y, z - 14, x + 9, y + 6, z + 22));
        });
        return t + 2;
    }

    /** 0.230: his fourth ability (BGCOMBAT_AUTOTEST_CASES=g; BGCOMBAT_AUTOTEST_VIEW = which): film = as he sees it himself; the others from a camera that stands still. */
    private int genosU(Minecraft mc, int t, Vec3 from) {
        final Vec3 at = new Vec3(from.x, -60, from.z);
        final String some = System.getenv("BGCOMBAT_AUTOTEST_VIEW");
        final int x = Mth.floor(at.x), y = Mth.floor(at.y), z = Mth.floor(at.z);
        for (String view : new String[]{"film", "side", "front", "first", "walls", "near", "aura", "aurafront", "aurafirst", "aurarun", "aurafar"}) {
            if (some != null && !java.util.List.of(some.split(",")).contains(view)) continue;
            final boolean aura = view.startsWith("aura"), first = view.endsWith("first"), film = view.equals("film") || view.equals("walls");
            at(t, () -> {
                camReset(mc);
                dev.bgblades.config.CombatConfig.get().cinematicCamera = film;
                mc.options.setCameraType(first ? CameraType.FIRST_PERSON : CameraType.THIRD_PERSON_BACK);
                mc.options.hideGui = !first && !film && !view.equals("aurarun");
                mc.gui.getChat().clearMessages(true);
                mc.player.connection.sendCommand("kill @e[type=minecraft:husk]");
                mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "fill %d %d %d %d %d %d minecraft:air", x - 9, y, z - 9, x + 9, y + 8, z + 9));
                if (view.equals("walls")) for (int q : new int[]{-2, 2}) mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "fill %d %d %d %d %d %d minecraft:stone_bricks", x + q, y, z - 7, x + q, y + 4, z + 9));
                mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f 0 8", at.x, at.y, at.z));
                serverRun(mc, server -> {
                    var p = server.getPlayerList().getPlayer(mc.player.getUUID());
                    dev.bgblades.combat.SrUltimateSystem.stop(p);
                    if (aura) dev.bgblades.combat.SrUltimateSystem.run(p);
                    else dev.bgblades.combat.SrUltimateSystem.setCharge(p, 100);
                });
            });
            if (view.equals("near")) at(t + 18, () -> mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "summon minecraft:husk %.3f %.3f %.3f {PersistenceRequired:1b,Rotation:[180f,0f],Attributes:[{Name:\"generic.max_health\",Base:400}],Health:400f}", at.x + 0.5, at.y, at.z + 2)));
            at(t + 26, () -> {
                if (view.equals("side") || view.equals("near")) camAt(mc, at.add(-6.0, 0.2, 1.5), at.add(0, 1.2, 0));
                if (view.equals("front") || view.equals("aurafront")) camAt(mc, at.add(1.0, 0.2, aura ? 3.4 : 6.0), at.add(0, aura ? 1.0 : 1.5, 0));
                if (view.equals("aura")) camAt(mc, at.add(-2.6, 0.2, 1.6), at.add(0, 1.0, 0));
                if (view.equals("aurafar")) camAt(mc, at.add(-9, 2.2, 7), at.add(0, 1.0, 0));
                if (view.equals("aurarun")) mc.options.keyUp.setDown(true);
            });
            final int s = t + 34, most = aura ? 24 : 200;
            if (!aura) at(s, () -> KeyMapping.click(KeybindManager.ULTIMATE.getKey()));
            if (view.equals("near")) for (int k : new int[]{20, 90, 130}) at(s + k, () -> serverRun(mc, server -> {
                var p = server.getPlayerList().getPlayer(mc.player.getUUID());
                p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                BGBlades.LOGGER.info("[autotest] ge u hit through={} life={}", p.hurt(p.damageSources().generic(), 3), p.getHealth());
                p.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
            }));
            at(s + 26, () -> mc.options.keyUp.setDown(false));
            for (int k = 1; k < most; k++) {
                final int kk = k;
                at(s + k, () -> {
                    if (aura ? kk % 4 == 0 : kk % (film ? 2 : 4) == 0 || kk > 144 && kk < 160) shot(mc, String.format("ge_u_%s_%03d", view, kk));
                    if (kk % 4 != 0 && (kk < 146 || kk > 154)) return;
                    var h = mc.level.getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, mc.player.getBoundingBox().inflate(40)).stream().findFirst().orElse(null);
                    BGBlades.LOGGER.info(String.format(java.util.Locale.ROOT, "[autotest] ge u %s %d: %s %s his=%.2f,%.2f,%.2f fps=%d husk=%s %s | %s", view, kk, AnimationSystem.current(mc.player), AnimationSystem.age(mc.player), mc.player.getX() - at.x, mc.player.getY() - at.y, mc.player.getZ() - at.z, mc.getFps(),
                            h == null ? "-" : String.format(java.util.Locale.ROOT, "%.1f life=%.0f", h.position().distanceTo(mc.player.position()), h.getHealth()), dev.bgblades.client.fx.GenosUltFx.debug(mc.player), dev.bgblades.client.hud.UltimateHud.running()));
                });
            }
            t = s + most + 2;
        }
        at(t, () -> {
            camReset(mc);
            mc.options.hideGui = false;
            dev.bgblades.config.CombatConfig.get().cinematicCamera = true;
            serverRun(mc, server -> dev.bgblades.combat.SrUltimateSystem.stop(server.getPlayerList().getPlayer(mc.player.getUUID())));
        });
        return t + 4;
    }

    /** 0.240: the cannon of his ultimate (case uc; BGCOMBAT_AUTOTEST_VIEW): as in the user's video, from every side, at a target, at a wall, out of reach, struck out of it, done to the player. */
    private int genosUC(Minecraft mc, int t, Vec3 from) {
        final Vec3 at = new Vec3(from.x, -60, from.z);
        final String some = System.getenv("BGCOMBAT_AUTOTEST_VIEW");
        final int x = Mth.floor(at.x), y = Mth.floor(at.y), z = Mth.floor(at.z);
        for (String view : new String[]{"video", "close", "blades", "front", "film", "first", "wall", "down", "low", "lowfirst", "up", "upfilm", "near", "far", "turn", "trail", "kill", "hurt", "struck"}) {
            if (some != null && !java.util.List.of(some.split(",")).contains(view)) continue;
            final boolean first = view.equals("first") || view.equals("lowfirst") || view.equals("struck"), struck = view.equals("struck"), short_ = view.equals("blades") || view.equals("hurt");
            at(t, () -> {
                camReset(mc);
                dev.bgblades.config.CombatConfig.get().genosU3CooldownTicks = dev.bgblades.config.CombatConfig.get().genosU3MissCooldownTicks = 20;
                mc.options.setCameraType(first ? CameraType.FIRST_PERSON : CameraType.THIRD_PERSON_BACK);
                mc.options.hideGui = !first && !view.equals("film");
                mc.gui.getChat().clearMessages(true);
                mc.player.connection.sendCommand("kill @e[type=minecraft:husk]");
                mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "fill %d %d %d %d %d %d minecraft:air", x - 5, y, z - 3, x + 5, y + 9, z + 26));
                if (view.equals("near")) mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "fill %d %d %d %d %d %d minecraft:stone_bricks", x - 5, y, z + 1, x + 5, y + 6, z + 1));
                if (view.equals("wall")) mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "fill %d %d %d %d %d %d minecraft:stone_bricks", x - 5, y, z + 12, x + 5, y + 6, z + 12));
                mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f 0 1", at.x, at.y, at.z));
                serverRun(mc, server -> {
                    var p = server.getPlayerList().getPlayer(mc.player.getUUID());
                    dev.bgblades.combat.SrUltimateSystem.stop(p);
                    dev.bgblades.combat.SrUltimateSystem.run(p);
                });
            });
            double[] husks = view.equals("video") || view.equals("close") || view.equals("front") || short_ ? new double[]{} : view.equals("far") ? new double[]{47, 53} : struck ? new double[]{9} : view.equals("wall") ? new double[]{6, 15} : new double[]{8};
            for (double d : husks) at(t + 18, () -> mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT,
                    "summon minecraft:husk %.3f %.3f %.3f {PersistenceRequired:1b,NoAI:%db,Rotation:[180f,0f],Attributes:[{Name:\"generic.max_health\",Base:400},{Name:\"generic.movement_speed\",Base:0}],Health:%df}", at.x, at.y, at.z + d, struck ? 1 : 0, view.equals("kill") ? 60 : 400)));
            at(t + 24, () -> {
                if (view.equals("video") || view.equals("hurt") || view.equals("kill")) camAt(mc, at.add(7.5, 0.6, -2.2), at.add(0, 1.2, 0.8));
                if (view.equals("close")) camAt(mc, at.add(3.6, 0.2, 2.6), at.add(0, 1.3, 0.7));
                if (view.equals("blades")) camAt(mc, at.add(1.9, 0.3, 0.0), at.add(0.1, 1.35, 0.9));
                if (view.equals("front")) camAt(mc, at.add(-2.4, 0.2, 5.0), at.add(0, 1.2, 0));
                if (view.equals("wall")) camAt(mc, at.add(6.5, 2.4, 3.0), at.add(0, 1.2, 8.0));
                if (view.equals("down") || view.equals("up")) camAt(mc, at.add(9.5, 3.4, 3.0), at.add(0, 0.8, 6.5));
            });
            int s = t + 30;
            at(s, () -> {
                if (!struck) KeyMapping.click(KeybindManager.ABILITY_3.getKey());
                else serverRun(mc, server -> {
                    var p = server.getPlayerList().getPlayer(mc.player.getUUID());
                    p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                    for (var h : p.level().getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, p.getBoundingBox().inflate(12))) dev.bgblades.combat.GenosCannonSystem.act(h, p);
                });
            });
            if (view.equals("hurt")) at(s + 40, () -> serverRun(mc, server -> dev.bgblades.combat.state.CombatStates.get(server.getPlayerList().getPlayer(mc.player.getUUID())).setType(dev.bgblades.combat.state.CombatStateType.HITSTUN, 12)));
            if (view.startsWith("low")) at(s - 1, () -> mc.player.setXRot(60)); // (0.241: he looks down and goes on pulling down: it must stay level)
            if (view.startsWith("low")) for (int k = 26; k < 90; k += 3) at(s + k, () -> mc.player.turn(0, 60));
            if (view.startsWith("up")) at(s + 1, () -> mc.player.setXRot(-30));
            if (view.equals("down")) at(s + 1, () -> mc.player.setXRot(11));
            if (view.equals("trail")) at(s + 104, () -> camAt(mc, at.add(-6.5, 5.5, -3.0), at.add(0, 0, 9.0)));
            if (view.equals("turn")) at(s + 104, () -> camAt(mc, at.add(-5.5, 9.0, -5.0), at.add(-4, 0, 9.0)));
            if (view.equals("turn")) for (int k = 26; k < 80; k++) at(s + k, () -> mc.player.turn(4, 0));
            final int most = view.equals("hurt") ? 60 : view.equals("blades") ? 23 : 134;
            for (int k = 1; k < most; k++) {
                final int kk = k;
                at(s + k, () -> {
                    if (kk < 30 || kk > 50 && kk < 58 || kk % 6 == 0) shot(mc, String.format("ge_uc_%s_%03d", view, kk));
                    if (view.startsWith("low")) BGBlades.LOGGER.info("[autotest] look {} {}: yaw={} pitch={} grabbed={} active={}", view, kk, mc.player.getYRot(), mc.player.getXRot(), mc.mouseHandler.isMouseGrabbed(), mc.isWindowActive());
                    if (kk % 5 != 1 && kk != 22) return;
                    StringBuilder all = new StringBuilder();
                    for (var h : mc.level.getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, mc.player.getBoundingBox().inflate(70)))
                        all.append(String.format(java.util.Locale.ROOT, " [%.1f,%.1f,%.1f life=%.1f %s]", h.getX() - at.x, h.getY() - at.y, h.getZ() - at.z, h.getHealth(), AnimationSystem.current(h)));
                    BGBlades.LOGGER.info(String.format(java.util.Locale.ROOT, "[autotest] ge uc %s %d: %s %s his=%.2f,%.2f,%.2f life=%.1f fps=%d %s | %s | sound %s cd=%d", view, kk, AnimationSystem.current(mc.player), AnimationSystem.age(mc.player), mc.player.getX() - at.x, mc.player.getY() - at.y, mc.player.getZ() - at.z, mc.player.getHealth(), mc.getFps(),
                            all, dev.bgblades.client.fx.GenosCannonFx.debug(mc.player), dev.bgblades.client.fx.SrFilmSound.state(), dev.bgblades.client.fx.AkazaFx.cooldown(2)));
                });
            }
            t = s + most + (view.equals("hurt") ? 30 : view.equals("blades") ? 110 : 6);
            if (struck) at(t - 1, () -> serverRun(mc, server -> server.getPlayerList().getPlayer(mc.player.getUUID()).setGameMode(net.minecraft.world.level.GameType.CREATIVE)));
        }
        at(t, () -> {
            camReset(mc);
            mc.options.hideGui = false;
            serverRun(mc, server -> dev.bgblades.combat.SrUltimateSystem.stop(server.getPlayerList().getPlayer(mc.player.getUUID())));
        });
        return t + 4;
    }

    /** 0.242: the furnace of his ultimate (case ug; BGCOMBAT_AUTOTEST_VIEW): the film as he sees it, close, from the side, from above, first person, a wall, a hill, the edges of the cone, turning, deadly, struck out of it, done to the player. */
    private int genosUG(Minecraft mc, int t, Vec3 from) {
        final Vec3 at = new Vec3(from.x, -60, from.z);
        final String some = System.getenv("BGCOMBAT_AUTOTEST_VIEW");
        final int x = Mth.floor(at.x), y = Mth.floor(at.y), z = Mth.floor(at.z);
        for (String view : new String[]{"film", "close", "side", "high", "first", "wall", "steps", "edge", "turn", "kill", "hurt", "struck"}) {
            if (some != null && !java.util.List.of(some.split(",")).contains(view)) continue;
            final boolean struck = view.equals("struck"), first = view.equals("first") || struck, close = view.equals("close");
            at(t, () -> {
                camReset(mc);
                dev.bgblades.config.CombatConfig.get().genosU4CooldownTicks = dev.bgblades.config.CombatConfig.get().genosU4MissCooldownTicks = 20;
                dev.bgblades.config.CombatConfig.get().cinematicCamera = !first && !view.equals("side") && !close && !view.equals("high");
                mc.options.setCameraType(first ? CameraType.FIRST_PERSON : CameraType.THIRD_PERSON_BACK);
                mc.options.hideGui = !first;
                mc.gui.getChat().clearMessages(true);
                mc.player.connection.sendCommand("kill @e[type=minecraft:husk]");
                mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "fill %d %d %d %d %d %d minecraft:air", x - 14, y, z - 3, x + 14, y + 9, z + 26));
                if (view.equals("wall")) mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "fill %d %d %d %d %d %d minecraft:stone_bricks", x - 2, y, z + 12, x + 12, y + 7, z + 12));
                if (view.equals("steps")) for (int k = 0; k < 5; k++) mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "fill %d %d %d %d %d %d minecraft:grass_block", x - 12, y, z + 8 + 2 * k, x + 12, y + k, z + 24));
                mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f 0 1", at.x, at.y, at.z));
                serverRun(mc, server -> {
                    var p = server.getPlayerList().getPlayer(mc.player.getUUID());
                    dev.bgblades.combat.SrUltimateSystem.stop(p);
                    dev.bgblades.combat.SrUltimateSystem.run(p);
                });
            });
            double[][] husks = switch (view) { // (x, up, z)
                case "film", "close", "side", "high", "hurt" -> new double[][]{};
                case "struck" -> new double[][]{{0, 0, 9}};
                case "wall" -> new double[][]{{4, 0, 9}, {4, 0, 17}, {-5, 0, 17}};
                case "steps" -> new double[][]{{0, 5, 20}};
                case "edge" -> new double[][]{{0, 0, 67}, {0, 0, 74}, {39, 0, 66}, {46, 0, 66}, {24, 0, 30}, {31, 0, 30}, {6, 0, 2}, {11, 0, 2}};
                case "turn" -> new double[][]{{-12, 0, 0}, {0, 0, 14}};
                default -> new double[][]{{1, 0, 8}, {0, 0, 25}};
            };
            for (double[] d : husks) at(t + 18, () -> mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT,
                    "summon minecraft:husk %.3f %.3f %.3f {PersistenceRequired:1b,NoAI:%db,Rotation:[180f,0f],Attributes:[{Name:\"generic.max_health\",Base:400},{Name:\"generic.movement_speed\",Base:0}],Health:%df}", at.x + d[0], at.y + d[1], at.z + d[2], struck ? 1 : 0, view.equals("kill") ? 60 : 400)));
            at(t + 24, () -> {
                if (close) camAt(mc, at.add(-1.2, 0.0, 3.0), at.add(0, 1.3, 0));
                if (view.equals("side")) camAt(mc, at.add(-62, 16, 0), at.add(0, 8.0, 30));
                if (view.equals("high")) camAt(mc, at.add(-30, 75, -35), at.add(0, 0, 30));
            });
            int s = t + 30;
            at(s, () -> {
                if (!struck) KeyMapping.click(KeybindManager.ABILITY_4.getKey());
                else serverRun(mc, server -> {
                    var p = server.getPlayerList().getPlayer(mc.player.getUUID());
                    p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                    for (var h : p.level().getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, p.getBoundingBox().inflate(12))) dev.bgblades.combat.GenosFurnaceSystem.act(h, p);
                });
            });
            if (view.equals("hurt")) at(s + 60, () -> serverRun(mc, server -> dev.bgblades.combat.state.CombatStates.get(server.getPlayerList().getPlayer(mc.player.getUUID())).setType(dev.bgblades.combat.state.CombatStateType.HITSTUN, 12)));
            if (view.equals("turn")) for (int k = 30; k < 60; k++) at(s + k, () -> mc.player.turn(20, 0)); // (90 degrees to the right)
            if (view.equals("turn")) for (int k = 100; k < 130; k++) at(s + k, () -> mc.player.turn(-30, 0)); // (too late: it stays)
            final int most = view.equals("hurt") ? 80 : close ? 100 : 250;
            for (int k = 1; k < most; k++) {
                final int kk = k;
                at(s + k, () -> {
                    if (kk % 8 == 0 || kk > 91 && kk < 100 || close && kk > 16 && kk < 60) shot(mc, String.format("ge_ug_%s_%03d", view, kk));
                    if (kk % 10 != 1) return;
                    StringBuilder all = new StringBuilder();
                    for (var h : mc.level.getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, mc.player.getBoundingBox().inflate(110)))
                        all.append(String.format(java.util.Locale.ROOT, " [%.1f,%.1f,%.1f life=%.1f %s]", h.getX() - at.x, h.getY() - at.y, h.getZ() - at.z, h.getHealth(), AnimationSystem.current(h)));
                    BGBlades.LOGGER.info(String.format(java.util.Locale.ROOT, "[autotest] ge ug %s %d: %s %s his=%.2f,%.2f,%.2f yaw=%.0f life=%.1f fps=%d %s | %s | sound %s cd=%d", view, kk, AnimationSystem.current(mc.player), AnimationSystem.age(mc.player), mc.player.getX() - at.x, mc.player.getY() - at.y, mc.player.getZ() - at.z, mc.player.getYRot(), mc.player.getHealth(), mc.getFps(),
                            all, dev.bgblades.client.fx.GenosFurnaceFx.debug(mc.player), dev.bgblades.client.fx.SrFilmSound.state(), dev.bgblades.client.fx.AkazaFx.cooldown(3)));
                });
            }
            t = s + most + (view.equals("hurt") ? 30 : close ? 140 : 40);
            if (struck) at(t - 1, () -> serverRun(mc, server -> server.getPlayerList().getPlayer(mc.player.getUUID()).setGameMode(net.minecraft.world.level.GameType.CREATIVE)));
        }
        at(t, () -> {
            camReset(mc);
            mc.options.hideGui = false;
            dev.bgblades.config.CombatConfig.get().cinematicCamera = true;
            serverRun(mc, server -> dev.bgblades.combat.SrUltimateSystem.stop(server.getPlayerList().getPlayer(mc.player.getUUID())));
        });
        return t + 4;
    }

    /** 0.243: the second of his ultimate (GenosKickSystem). film = as it is played; the others: the film off, a camera of its own or his own eyes. */
    private int genosUX(Minecraft mc, int t, Vec3 from) {
        final Vec3 at = new Vec3(from.x, -60, from.z);
        final String some = System.getenv("BGCOMBAT_AUTOTEST_VIEW");
        final int x = Mth.floor(at.x), y = Mth.floor(at.y), z = Mth.floor(at.z);
        // (0.245: a run before this one may have left him dead)
        at(t, () -> {
            if (mc.player.isDeadOrDying()) mc.player.respawn();
        });
        t += 20;
        for (String view : new String[]{"film", "side", "close", "first", "miss", "missfirst", "missside", "misswall", "misshill", "missfar", "missfarside", "missnight", "run", "strafe", "near", "wall", "house", "roof", "step", "hole", "tall", "kill", "hurt", "struck", "struckfilm", "struckback", "struckwall", "night"}) {
            if (some != null && !java.util.List.of(some.split(",")).contains(view)) continue;
            final boolean struck = view.startsWith("struck"), first = view.equals("first") || view.equals("missfirst") || struck && !view.equals("struckback"), cam = view.equals("side") || view.equals("close") || view.equals("missside") || view.equals("missfarside"), miss = view.startsWith("miss") && !view.startsWith("missfar"), film = !first && !cam || struck && !view.equals("struck");
            final double far = view.equals("near") || view.equals("roof") ? 3 : view.equals("house") ? 6 : struck ? 9 : view.startsWith("missfar") ? 32 : 12;
            at(t, () -> {
                camReset(mc);
                dev.bgblades.config.CombatConfig.get().genosU2CooldownTicks = dev.bgblades.config.CombatConfig.get().genosU2MissCooldownTicks = 20;
                dev.bgblades.config.CombatConfig.get().cinematicCamera = film;
                mc.options.setCameraType(first ? CameraType.FIRST_PERSON : CameraType.THIRD_PERSON_BACK);
                mc.options.hideGui = false;
                mc.gui.getChat().clearMessages(true);
                mc.player.connection.sendCommand("kill @e[type=minecraft:husk]");
                mc.player.connection.sendCommand("kill @e[type=minecraft:enderman]");
                mc.player.connection.sendCommand("time set " + (view.endsWith("night") ? "midnight" : "noon"));
                mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "fill %d %d %d %d %d %d minecraft:air", x - 10, y, z - 8, x + 10, y + 19, z + 30));
                mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "fill %d %d %d %d %d %d minecraft:grass_block", x - 10, y - 1, z - 8, x + 10, y - 1, z + 30));
                mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "fill %d %d %d %d %d %d minecraft:air", x - 10, y, z + 31, x + 10, y + 12, z + 62));
                mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "fill %d %d %d %d %d %d minecraft:grass_block", x - 10, y - 1, z + 31, x + 10, y - 1, z + 62));
                if (view.equals("misshill")) for (int[] h : new int[][]{{10, 34, 0}, {13, 31, 1}, {14, 24, 2}}) mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "fill %d %d %d %d %d %d minecraft:grass_block", x - 5, y + h[2], z + h[0], x + 5, y + h[2], z + h[1]));
                String b = switch (view) {
                    case "wall", "misswall", "struckwall" -> "fill %1$d %3$d %6$d %2$d %4$d %6$d minecraft:stone_bricks"; // (just behind the target)
                    case "house" -> "fill %1$d %8$d %5$d %2$d %4$d %7$d minecraft:stone_bricks hollow";
                    case "roof" -> "fill %1$d %4$d %5$d %2$d %4$d %7$d minecraft:stone_bricks";
                    case "step" -> "fill %1$d %3$d %6$d %2$d %3$d %7$d minecraft:grass_block";
                    default -> null;
                };
                if (b != null) mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, b, x - 5, x + 5, y, y + (view.endsWith("wall") ? 6 : 4), z - 5, view.equals("step") ? z + 8 : z + 14, z + 16, y - 1));
                mc.player.connection.sendCommand(view.equals("house") ? "effect give @s minecraft:night_vision 20 0 true" : "effect clear @s minecraft:night_vision");
                if (view.equals("hole")) mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "fill %d %d %d %d %d %d minecraft:air", x - 5, y - 3, z + 15, x + 5, y - 1, z + 26));
                mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f 0 4", at.x, at.y, at.z));
                serverRun(mc, server -> {
                    var p = server.getPlayerList().getPlayer(mc.player.getUUID());
                    dev.bgblades.combat.SrUltimateSystem.stop(p);
                    dev.bgblades.combat.SrUltimateSystem.run(p);
                });
            });
            if (!miss) at(t + 18, () -> mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT,
                    "summon minecraft:%s %.3f %.3f %.3f {PersistenceRequired:1b,NoAI:%db,Rotation:[180f,0f],Attributes:[{Name:\"generic.max_health\",Base:400},{Name:\"generic.movement_speed\",Base:0}],Health:%df}", view.equals("tall") ? "enderman" : "husk",
                    at.x + (view.equals("strafe") ? 2 : 0), at.y + (view.equals("step") ? 1 : 0), at.z + far, struck ? 1 : 0, view.equals("kill") ? 60 : 400)));
            at(t + 24, () -> {
                if (view.equals("side")) camAt(mc, at.add(-15, 4, 13), at.add(0, 3.5, 14));
                if (view.equals("close")) camAt(mc, at.add(-4.2, 1.7, far - 1.5), at.add(0, 1.2, far + 0.3));
                if (view.equals("run")) mc.options.keyUp.setDown(true);
                if (view.equals("strafe")) mc.options.keyLeft.setDown(true);
            });
            int s = t + 30;
            at(s, () -> {
                mc.gui.getChat().clearMessages(true);
                if (!struck) KeyMapping.click(KeybindManager.ABILITY_2.getKey());
                else serverRun(mc, server -> {
                    var p = server.getPlayerList().getPlayer(mc.player.getUUID());
                    p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                    p.setHealth(p.getMaxHealth());
                    for (var h : p.level().getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, p.getBoundingBox().inflate(14))) {
                        h.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.FEET, p.position());
                        dev.bgblades.combat.GenosKickSystem.act(h);
                    }
                });
            });
            if (view.equals("hurt")) at(s + 4, () -> serverRun(mc, server -> dev.bgblades.combat.state.CombatStates.get(server.getPlayerList().getPlayer(mc.player.getUUID())).setType(dev.bgblades.combat.state.CombatStateType.HITSTUN, 12)));
            final int most = miss ? 66 : view.equals("hurt") ? 45 : view.equals("film") || struck || view.equals("first") ? 135 : 118;
            for (int k = 1; k < most; k++) {
                final int kk = k;
                at(s + k, () -> {
                    if (kk == 14) {
                        mc.options.keyUp.setDown(false);
                        mc.options.keyLeft.setDown(false);
                    }
                    if (view.equals("missside") || view.equals("missfarside")) camAt(mc, new Vec3(at.x - 7, at.y + 2.6, mc.player.getZ() - 0.5), new Vec3(at.x, at.y + 1, mc.player.getZ() + 0.8));
                    boolean all = (view.equals("film") || view.equals("struckfilm") && kk < 40) && (kk < 48 || kk > 55 && kk < 75);
                    if (all || kk % (kk < 75 ? 3 : 8) == 0 || kk > 62 && kk < 68) shot(mc, String.format("ge_ux_%s_%03d", view, kk));
                    if (kk % 4 != 1 && !(kk > 5 && kk < 12)) return;
                    StringBuilder sb = new StringBuilder();
                    for (var h : mc.level.getEntitiesOfClass(net.minecraft.world.entity.monster.Monster.class, mc.player.getBoundingBox().inflate(40)))
                        sb.append(String.format(java.util.Locale.ROOT, " [%.2f,%.2f,%.2f yaw=%.0f life=%.1f %s %d]", h.getX() - at.x, h.getY() - at.y, h.getZ() - at.z, h.getYRot(), h.getHealth(), AnimationSystem.current(h), AnimationSystem.age(h)));
                    BGBlades.LOGGER.info(String.format(java.util.Locale.ROOT, "[autotest] ge ux %s %d: %s %s his=%.2f,%.2f,%.2f yaw=%.0f life=%.1f fps=%d %s | %s | sound %s cd=%d", view, kk, AnimationSystem.current(mc.player), AnimationSystem.age(mc.player), mc.player.getX() - at.x, mc.player.getY() - at.y, mc.player.getZ() - at.z, mc.player.getYRot(), mc.player.getHealth(), mc.getFps(),
                            sb, dev.bgblades.client.fx.GenosKickFx.debug(mc.player), dev.bgblades.client.fx.SrFilmSound.state(), dev.bgblades.client.fx.AkazaFx.cooldown(1)));
                    serverRun(mc, server -> {
                        var p = server.getPlayerList().getPlayer(mc.player.getUUID());
                        if (miss) BGBlades.LOGGER.info(String.format(java.util.Locale.ROOT, "[autotest] ge ux %s %d SERVER his=%.2f,%.2f,%.2f", view, kk, p.getX() - at.x, p.getY() - at.y, p.getZ() - at.z));
                        for (var h : p.level().getEntitiesOfClass(net.minecraft.world.entity.monster.Monster.class, p.getBoundingBox().inflate(40)))
                            BGBlades.LOGGER.info(String.format(java.util.Locale.ROOT, "[autotest] ge ux %s %d SERVER his=%.2f,%.2f,%.2f its=%.2f,%.2f,%.2f life=%.1f", view, kk, p.getX() - at.x, p.getY() - at.y, p.getZ() - at.z, h.getX() - at.x, h.getY() - at.y, h.getZ() - at.z, h.getHealth()));
                    });
                });
            }
            t = s + most + 24;
            if (struck) at(t - 1, () -> serverRun(mc, server -> server.getPlayerList().getPlayer(mc.player.getUUID()).setGameMode(net.minecraft.world.level.GameType.CREATIVE)));
        }
        at(t, () -> {
            camReset(mc);
            dev.bgblades.config.CombatConfig.get().cinematicCamera = true;
            serverRun(mc, server -> dev.bgblades.combat.SrUltimateSystem.stop(server.getPlayerList().getPlayer(mc.player.getUUID())));
        });
        return t + 4;
    }

    /** 0.234: what each of his moves gives the bar. */
    private int genosBar(Minecraft mc, int t, Vec3 from) {
        final Vec3 at = new Vec3(from.x, -60, from.z);
        int[] len = {60, 160, 130, 70, 100};
        // (then the four abilities again with the ultimate running: the harm they do)
        for (int n = System.getenv("BGCOMBAT_AUTOTEST_ULT") != null ? 5 : 0; n < (System.getenv("BGCOMBAT_AUTOTEST_ULT") != null ? 9 : 5); n++) {
            final boolean ult = n >= 5;
            final int m = ult ? n - 4 : n, mm = m;
            at(t, () -> {
                camReset(mc);
                mc.player.connection.sendCommand("kill @e[type=minecraft:husk]");
                mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f 0 4", at.x, at.y, at.z));
                serverRun(mc, server -> {
                    var p = server.getPlayerList().getPlayer(mc.player.getUUID());
                    dev.bgblades.combat.SrUltimateSystem.setCharge(p, 0);
                    if (ult) dev.bgblades.combat.SrUltimateSystem.run(p);
                });
            });
            at(t + 14, () -> mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "summon minecraft:husk %.3f %.3f %.3f {PersistenceRequired:1b,NoAI:1b,Rotation:[180f,0f],Attributes:[{Name:\"generic.max_health\",Base:4000}],Health:4000f}", at.x, at.y, at.z + 2.6)));
            if (m == 0) for (int k = 0; k < 44; k += 2) at(t + 24 + k, () -> ClientCombatController.INSTANCE.interceptAttack());
            else at(t + 24, () -> KeyMapping.click((mm == 1 ? KeybindManager.ABILITY_1 : mm == 2 ? KeybindManager.ABILITY_2 : mm == 3 ? KeybindManager.ABILITY_3 : KeybindManager.ABILITY_4).getKey()));
            t += 24 + len[m];
            at(t - 1, () -> serverRun(mc, server -> {
                var p = server.getPlayerList().getPlayer(mc.player.getUUID());
                var h = p.level().getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, p.getBoundingBox().inflate(40)).stream().findFirst().orElse(null);
                BGBlades.LOGGER.info("[autotest] ge bar {} ult={} = {} husk={}", mm, dev.bgblades.combat.SrUltimateSystem.isActive(p), dev.bgblades.combat.SrUltimateSystem.charge(p), h == null ? "-" : h.getHealth());
            }));
        }
        return t + 2;
    }

    private int genosG(Minecraft mc, int t, Vec3 from) {
        final Vec3 at = new Vec3(from.x, -60, from.z);
        final String some = System.getenv("BGCOMBAT_AUTOTEST_VIEW");
        final int x = Mth.floor(at.x), y = Mth.floor(at.y), z = Mth.floor(at.z);
        for (String view : new String[]{"film", "side", "first", "slam", "off", "miss", "run", "strafe", "wall", "house", "roof", "step", "two", "kill", "hurt", "struck", "away", "left", "right", "near", "far", "behind", "level", "backwall", "firstleft"}) {
            if (some != null && !java.util.List.of(some.split(",")).contains(view)) continue;
            // (0.231: where he looks once he is up there: turned by, tilted by)
            final float[] turn = view.endsWith("left") ? new float[]{-50, 0} : view.equals("right") ? new float[]{50, 0} : view.equals("near") ? new float[]{0, 22} : view.equals("far") ? new float[]{0, -14} : view.equals("behind") ? new float[]{170, 0} : view.equals("level") ? new float[]{30, -60} : null;
            final boolean first = view.startsWith("first") || view.equals("struck"), film = view.equals("film") || view.equals("house") || turn != null && !view.startsWith("first") || view.equals("backwall"), struck = view.equals("struck"), up = view.equals("step");
            final boolean cam = !first && !film && !view.equals("run") && !view.equals("strafe");
            at(t, () -> {
                camReset(mc);
                var cfg = dev.bgblades.config.CombatConfig.get();
                cfg.cinematicCamera = film || view.equals("run") || view.equals("strafe");
                cfg.genosS4CooldownTicks = cfg.genosS4MissCooldownTicks = 20;
                mc.options.setCameraType(first ? CameraType.FIRST_PERSON : CameraType.THIRD_PERSON_BACK);
                mc.options.hideGui = !first && !film;
                mc.gui.getChat().clearMessages(true);
                mc.player.connection.sendCommand("kill @e[type=minecraft:husk]");
                mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "fill %d %d %d %d %d %d minecraft:air", x - 9, y, z - 6, x + 9, y + 16, z + 18));
                if (view.equals("wall")) mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "fill %d %d %d %d %d %d minecraft:stone_bricks", x - 4, y, z + 3, x + 4, y + 9, z + 3));
                if (view.equals("house")) for (int q : new int[]{-3, 3}) mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "fill %d %d %d %d %d %d minecraft:stone_bricks", x + q, y, z - 5, x + q, y + 5, z + 12));
                if (view.equals("backwall")) mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "fill %d %d %d %d %d %d minecraft:stone_bricks", x - 4, y, z - 2, x + 4, y + 16, z - 2));
                if (view.equals("roof")) mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "fill %d %d %d %d %d %d minecraft:stone_bricks", x - 9, y + 6, z - 6, x + 9, y + 6, z + 18));
                if (up) mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "fill %d %d %d %d %d %d minecraft:stone", x - 4, y, z + 4, x + 4, y + 1, z + 12));
                mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f 0 8", at.x, at.y, at.z));
            });
            if (!view.equals("miss")) at(t + 18, () -> {
                for (int i = 0; i < (view.equals("two") ? 2 : 1); i++) mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "summon minecraft:husk %.3f %.3f %.3f {PersistenceRequired:1b,NoAI:1b,Rotation:[180f,0f],Attributes:[{Name:\"generic.max_health\",Base:%d}],Health:%df}",
                        at.x + (view.equals("strafe") ? 1.5 : 2.4 * i), at.y + (up ? 2 : 0), at.z + 6.5, view.equals("kill") ? 40 : 400, view.equals("kill") ? 10 : 400));
            });
            at(t + 24, () -> {
                if (cam) camAt(mc, at.add(-13, 4.5, 3.0), at.add(0, 5.6, 3.0));
                if (view.equals("slam") || view.equals("two") || view.equals("kill")) camAt(mc, at.add(-7.5, 1.0, 3.0), at.add(0, 1.0, 6.0));
                if (view.equals("off") || view.equals("hurt")) camAt(mc, at.add(-4.5, 0.2, 4.0), at.add(0, 1.6, 0));
                if (view.equals("run")) mc.options.keyUp.setDown(true);
                if (view.equals("run") || view.equals("strafe")) mc.options.keyLeft.setDown(true);
            });
            int s = t + 28;
            at(s, () -> {
                if (!struck) KeyMapping.click(KeybindManager.ABILITY_4.getKey());
                else serverRun(mc, server -> {
                    var p = server.getPlayerList().getPlayer(mc.player.getUUID());
                    p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                    for (var h : p.level().getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, p.getBoundingBox().inflate(9))) {
                        h.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.FEET, p.position());
                        dev.bgblades.combat.GenosDropSystem.act(h);
                    }
                });
            });
            if (view.equals("hurt")) at(s + 5, () -> serverRun(mc, server -> dev.bgblades.combat.state.CombatStates.get(server.getPlayerList().getPlayer(mc.player.getUUID())).setType(dev.bgblades.combat.state.CombatStateType.HITSTUN, 12)));
            if (turn != null) for (int k = 0; k < 8; k++) at(s + 21 + k, () -> mc.player.turn(turn[0] / 8 / 0.15, turn[1] / 8 / 0.15));
            if (view.equals("away")) at(s + 14, () -> mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @e[type=minecraft:husk] %.3f %.3f %.3f", at.x + 5, at.y, at.z + 4)));
            at(s + 12, () -> {
                mc.options.keyUp.setDown(false);
                mc.options.keyLeft.setDown(false);
            });
            for (int k = 1; k < 110; k++) {
                final int kk = k;
                at(s + k, () -> {
                    if (kk < 72 || kk % 8 == 0) shot(mc, String.format("ge_g_%s_%02d", view, kk));
                    var h = mc.level.getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, mc.player.getBoundingBox().inflate(40)).stream().findFirst().orElse(null);
                    final String here = String.format(java.util.Locale.ROOT, "[autotest] ge g %s %d: %s %s his=%.2f,%.2f,%.2f yaw=%.0f life=%.1f target=%s cd=%d %s", view, kk, AnimationSystem.current(mc.player), AnimationSystem.age(mc.player),
                            mc.player.getX() - at.x, mc.player.getY() - at.y, mc.player.getZ() - at.z, mc.player.getYRot(), mc.player.getHealth(),
                            h == null ? "-" : String.format(java.util.Locale.ROOT, "%.2f,%.2f,%.2f life=%.1f %s", h.getX() - at.x, h.getY() - at.y, h.getZ() - at.z, h.getHealth(), AnimationSystem.current(h)),
                            dev.bgblades.client.fx.AkazaFx.cooldown(3), dev.bgblades.client.fx.GenosDropFx.debug(struck && h != null ? h : mc.player));
                    serverRun(mc, server -> {
                        var p = server.getPlayerList().getPlayer(mc.player.getUUID());
                        BGBlades.LOGGER.info(here + String.format(java.util.Locale.ROOT, " | server his=%.2f,%.2f,%.2f", p.getX() - at.x, p.getY() - at.y, p.getZ() - at.z));
                    });
                });
            }
            t = s + 112;
            if (struck) at(t, () -> mc.player.connection.sendCommand("gamemode creative"));
        }
        at(t, () -> {
            camReset(mc);
            mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "fill %d %d %d %d %d %d minecraft:air", x - 9, y, z - 6, x + 9, y + 16, z + 18));
        });
        return t + 2;
    }

    /** 0.233: his second in the air (BGCOMBAT_AUTOTEST_CASES=f; BGCOMBAT_AUTOTEST_VIEW = which). */
    private int genosF(Minecraft mc, int t, Vec3 from) {
        final Vec3 at = new Vec3(from.x, -60, from.z);
        final String some = System.getenv("BGCOMBAT_AUTOTEST_VIEW");
        final int x = Mth.floor(at.x), y = Mth.floor(at.y), z = Mth.floor(at.z);
        for (String view : new String[]{"modes", "modesside", "modesfront", "modesfirst", "aside", "film", "side", "front", "first", "timeout", "wall", "roof", "low", "step", "up", "down", "shield", "kill", "hurt", "struck", "early", "xground"}) {
            if (some != null && !java.util.List.of(some.split(",")).contains(view)) continue;
            final boolean modes = view.startsWith("modes") || view.equals("aside"), beside = view.equals("modesside") || view.equals("modesfront");
            final boolean first = view.endsWith("first") || view.equals("struck"), struck = view.equals("struck"), cam = view.equals("side") || view.equals("front") || beside;
            // the key again, so many ticks after the first; how long it is watched
            final int again = view.equals("timeout") || view.equals("low") ? 999 : modes ? 150 : view.equals("early") ? 3 : view.equals("side") || view.equals("front") ? 26 : 56, len = modes ? 196 : view.equals("timeout") ? 215 : view.equals("low") ? 30 : again + 66;
            final double far = view.equals("side") || view.equals("front") ? 14 : view.equals("early") ? 9 : 52;
            at(t, () -> {
                camReset(mc);
                var cfg = dev.bgblades.config.CombatConfig.get();
                cfg.cinematicCamera = !cam;
                cfg.genosS2CooldownTicks = cfg.genosS2MissCooldownTicks = 20;
                mc.options.setCameraType(first ? CameraType.FIRST_PERSON : CameraType.THIRD_PERSON_BACK);
                mc.options.hideGui = cam;
                mc.gui.getChat().clearMessages(true);
                mc.player.connection.sendCommand("kill @e[type=minecraft:husk]");
                for (int q = 0; q < 2; q++) mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "fill %d %d %d %d %d %d minecraft:air", x - 14, y, z - 6 + 28 * q, x + 14, y + 16, z + 21 + 28 * q));
                if (view.equals("wall")) mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "fill %d %d %d %d %d %d minecraft:stone_bricks", x - 6, y, z + 15, x + 6, y + 14, z + 15));
                if (view.equals("shield")) mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "fill %d %d %d %d %d %d minecraft:stone_bricks", x - 1, y, z + 55, x + 1, y + 3, z + 55));
                if (view.equals("roof") || view.equals("low")) mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "fill %d %d %d %d %d %d minecraft:stone_bricks", x - 6, y + (view.equals("low") ? 3 : 5), z - 6, x + 6, y + (view.equals("low") ? 3 : 5), z + 21));
                if (view.equals("step")) mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "fill %d %d %d %d %d %d minecraft:stone", x - 6, y, z + 14, x + 6, y + 4, z + 62));
                mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f 0 8", at.x, at.y, at.z));
            });
            at(t + 18, () -> {
                double hy = at.y + (view.equals("step") ? 5 : 0), hz = view.equals("xground") ? 6.5 : struck ? 12 : far;
                double[][] where = view.equals("film") || view.equals("down") ? new double[][]{{0, 0}, {-2.5, 1}, {2.5, 2.5}, {0, 4}} : new double[][]{{0, 0}};
                for (double[] w : where) mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "summon minecraft:husk %.3f %.3f %.3f {PersistenceRequired:1b,NoAI:1b,Rotation:[180f,0f],Attributes:[{Name:\"generic.max_health\",Base:%d}],Health:%df}",
                        at.x + w[0], hy, at.z + hz + w[1], view.equals("kill") ? 40 : 400, view.equals("kill") ? 8 : 400));
            });
            if (cam) at(t + 24, () -> {
                if (beside) return;
                if (view.equals("side")) camAt(mc, at.add(-11, 4.5, 8.0), at.add(0, 4.6, 8.0));
                else camAt(mc, at.add(3.5, 5.5, 14.0), at.add(0, 6.6, 5.0));
            });
            int s = t + 30;
            at(s - 1, () -> mc.gui.getChat().clearMessages(true));
            if (!view.equals("xground")) {
                // (with the view somewhere else his keys do not move him, and the server is not told where he is)
                at(s - 4, () -> {
                    if (cam) mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f 0 8", at.x, at.y + 1.6, at.z));
                    else mc.options.keyJump.setDown(true);
                });
                at(s - 2, () -> mc.options.keyJump.setDown(false));
            }
            at(s, () -> {
                if (!struck) KeyMapping.click(KeybindManager.ABILITY_2.getKey());
                else serverRun(mc, server -> {
                    var p = server.getPlayerList().getPlayer(mc.player.getUUID());
                    p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                    for (var h : p.level().getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, p.getBoundingBox().inflate(16))) dev.bgblades.combat.GenosFlySystem.act(h, p);
                });
            });
            if (again < 999) at(s + again, () -> {
                if (!struck) KeyMapping.click(KeybindManager.ABILITY_2.getKey());
                else serverRun(mc, server -> {
                    var p = server.getPlayerList().getPlayer(mc.player.getUUID());
                    for (var h : p.level().getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, p.getBoundingBox().inflate(40))) dev.bgblades.combat.GenosFlySystem.again(h);
                });
            });
            if (view.equals("hurt")) at(s + 34, () -> serverRun(mc, server -> dev.bgblades.combat.state.CombatStates.get(server.getPlayerList().getPlayer(mc.player.getUUID())).setType(dev.bgblades.combat.state.CombatStateType.HITSTUN, 12)));
            for (int k = 1; k < len; k++) {
                final int kk = k;
                // the mouse: about to the left and to the right, then at the one he means
                at(s + k, () -> {
                    // 0.246: nothing pressed; forwards; sprinting; nothing (aside: to the right, back)
                    boolean asides = view.equals("aside"), over = kk > again;
                    mc.options.keyUp.setDown(!over && !view.equals("early") && !struck && (!modes || !asides && kk >= 40 && kk < 110));
                    mc.options.keySprint.setDown(modes && !asides && kk >= 66 && kk < 72);
                    mc.options.keyRight.setDown(asides && kk >= 30 && kk < 65);
                    mc.options.keyDown.setDown(asides && kk >= 80 && kk < 115);
                    if (beside) camAt(mc, mc.player.position().add(view.equals("modesside") ? -4.6 : -1.6, -0.4, view.equals("modesside") ? 0.6 : 4.2), mc.player.position().add(0, 1.0, 0));
                    var h = mc.level.getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, mc.player.getBoundingBox().inflate(70)).stream().min(java.util.Comparator.comparingInt(net.minecraft.world.entity.Entity::getId)).orElse(null);
                    int aim = again == 999 ? 118 : again - 12;
                    if (cam) mc.player.connection.send(new net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.PosRot(mc.player.getX(), mc.player.getY(), mc.player.getZ(), mc.player.getYRot(), mc.player.getXRot(), mc.player.onGround()));
                    if (!struck && !view.equals("xground")) {
                        if (view.equals("up") && kk > aim) mc.player.turn(0, -8 / 0.15 * (mc.player.getXRot() > -55 ? 1 : 0));
                        else if (view.equals("down") && kk > aim) mc.player.turn(0, 10 / 0.15 * (mc.player.getXRot() < 80 ? 1 : 0));
                        else if (kk >= aim && h != null && kk < again + 14) {
                            Vec3 d = h.position().add(0, 1, 0).subtract(mc.player.getEyePosition());
                            float yaw = (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90f, pitch = (float) -(Mth.atan2(d.y, d.horizontalDistance()) * Mth.RAD_TO_DEG);
                            mc.player.turn(Mth.wrapDegrees(yaw - mc.player.getYRot()) * 0.4 / 0.15, (pitch - mc.player.getXRot()) * 0.4 / 0.15);
                        } else if (kk < aim && (view.equals("film") || view.equals("first") || view.equals("timeout"))) mc.player.turn((view.equals("timeout") ? 7 : 5 * Math.cos(kk * Math.PI / 22)) / 0.15, 0);
                    }
                    if (len < 150 || kk % 3 == 0 || modes && (kk > 38 && kk < 52 || kk > 64 && kk < 82 || kk > 108 && kk < 126)) shot(mc, String.format("ge_f_%s_%03d", view, kk));
                    final String here = String.format(java.util.Locale.ROOT, "[autotest] ge f %s %d: %s %s his=%.2f,%.2f,%.2f look=%.0f,%.0f life=%.1f target=%s cd=%d %s", view, kk, AnimationSystem.current(mc.player), AnimationSystem.age(mc.player),
                            mc.player.getX() - at.x, mc.player.getY() - at.y, mc.player.getZ() - at.z, Mth.wrapDegrees(mc.player.getYRot()), mc.player.getXRot(), mc.player.getHealth(),
                            h == null ? "-" : String.format(java.util.Locale.ROOT, "%.2f,%.2f,%.2f life=%.1f %s", h.getX() - at.x, h.getY() - at.y, h.getZ() - at.z, h.getHealth(), AnimationSystem.current(h)),
                            dev.bgblades.client.fx.AkazaFx.cooldown(1), dev.bgblades.client.fx.GenosFlyFx.debug(struck && h != null ? h : mc.player));
                    serverRun(mc, server -> {
                        var p = server.getPlayerList().getPlayer(mc.player.getUUID());
                        BGBlades.LOGGER.info(here + String.format(java.util.Locale.ROOT, " | server his=%.2f,%.2f,%.2f", p.getX() - at.x, p.getY() - at.y, p.getZ() - at.z));
                    });
                });
            }
            t = s + len + 2;
            at(t - 1, () -> {
                for (var key : new KeyMapping[]{mc.options.keyUp, mc.options.keyRight, mc.options.keyDown, mc.options.keySprint}) key.setDown(false);
            });
            if (struck) at(t, () -> mc.player.connection.sendCommand("gamemode creative"));
        }
        at(t, () -> {
            camReset(mc);
            for (int q = 0; q < 2; q++) mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "fill %d %d %d %d %d %d minecraft:air", x - 14, y, z - 6 + 28 * q, x + 14, y + 16, z + 21 + 28 * q));
        });
        return t + 2;
    }

    /** 0.227: his second ability (BGCOMBAT_AUTOTEST_CASES=x; BGCOMBAT_AUTOTEST_VIEW = which): close = the punches, chase = beside the arm on its way, meet = where they come together. */
    private int genosX(Minecraft mc, int t, Vec3 from) {
        final Vec3 at = new Vec3(from.x, -60, from.z); // (the flat world's ground: once in a while the player starts inside it)
        final String some = System.getenv("BGCOMBAT_AUTOTEST_VIEW");
        final int x = Mth.floor(at.x), y = Mth.floor(at.y), z = Mth.floor(at.z);
        for (String view : new String[]{"side", "close", "chase", "meet", "back", "front", "first", "miss", "run", "strafe", "wall", "near", "roof", "up", "hole", "kill", "struck", "hurt", "hurtlate", "view", "viewfirst", "viewwall", "viewhouse"}) {
            if (some != null && !java.util.List.of(some.split(",")).contains(view)) continue;
            final boolean struck = view.equals("struck"), first = view.endsWith("first"), awake = view.equals("run");
            final boolean cam = java.util.List.of("side", "miss", "wall", "near", "roof", "up", "hole", "kill").contains(view), every = view.equals("side") || view.equals("close") || view.equals("chase") || view.equals("meet") || view.equals("back") || view.equals("front") || first || struck || view.startsWith("view");
            final double hx = view.equals("strafe") ? 0.8 : 0, hz = view.equals("strafe") ? 2.8 : 3.2;
            at(t, () -> {
                camReset(mc);
                dev.bgblades.config.CombatConfig.get().genosS2CooldownTicks = dev.bgblades.config.CombatConfig.get().genosS2MissCooldownTicks = 20;
                mc.options.setCameraType(first ? CameraType.FIRST_PERSON : CameraType.THIRD_PERSON_BACK);
                mc.options.hideGui = !first && !view.equals("back");
                mc.gui.getChat().clearMessages(true);
                mc.player.connection.sendCommand("kill @e[type=minecraft:husk]");
                mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "fill %d %d %d %d %d %d minecraft:air", x - 4, y, z - 3, x + 4, y + 9, z + 26));
                int[] b = view.equals("wall") ? new int[]{y, z + 11, y + 4, z + 11} : view.equals("near") ? new int[]{y, z + 5, y + 4, z + 5} : view.equals("roof") ? new int[]{y + 3, z - 1, y + 3, z + 24} : view.equals("up") ? new int[]{y, z + 7, y, z + 26} : null;
                if (b != null) mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "fill %d %d %d %d %d %d minecraft:stone", x - 3, b[0], b[1], x + 3, b[2], b[3]));
                if (view.equals("viewwall") || view.equals("viewhouse")) for (int q : view.equals("viewwall") ? new int[]{-3} : new int[]{-3, 3}) mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "fill %d %d %d %d %d %d minecraft:stone", x + q, y, z - 1, x + q, y + 8, z + 24));
                if (view.equals("kill")) for (int d = 1; d < 4; d++) mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "fill %d %d %d %d %d %d minecraft:%s", x - 3, y - d, z + 7, x + 3, y - d, z + 14, d == 1 ? "grass_block" : "dirt"));
                if (view.equals("hole")) mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "fill %d %d %d %d %d %d minecraft:air", x - 3, y - 3, z + 7, x + 3, y - 1, z + 14));
                mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f 0 8", at.x, at.y, at.z));
            });
            if (!view.equals("miss")) at(t + 18, () -> mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT,
                    "summon minecraft:husk %.3f %.3f %.3f {PersistenceRequired:1b,%sRotation:[180f,0f],Attributes:[{Name:\"generic.max_health\",Base:%d}],Health:%df}", at.x + hx, at.y, at.z + hz, awake ? "" : "NoAI:1b,",
                    view.equals("kill") ? 40 : 400, view.equals("kill") ? 6 : 400)));
            at(t + 24, () -> {
                if (cam) camAt(mc, at.add(-15.5, 3.0, 10.0), at.add(0, 2.6, 10.0));
                if (view.equals("miss") || view.equals("near")) camAt(mc, at.add(-6.0, 0.8, 3.5), at.add(0, 1.4, 3.5));
                if (view.equals("close")) camAt(mc, at.add(3.6, 0.0, 3.4), at.add(0, 1.2, 2.9));
                if (view.equals("meet")) camAt(mc, at.add(4.8, 3.2, 10.6), at.add(0, 4.4, 10.9));
                if (view.equals("front")) camAt(mc, at.add(3.6, 1.2, 15.5), at.add(0, 2.6, 6.0));
                if (view.equals("run")) mc.options.keyUp.setDown(true);
                if (view.equals("run") || view.equals("strafe")) mc.options.keyLeft.setDown(true);
            });
            int s = t + 28;
            at(s, () -> {
                if (!struck) KeyMapping.click(KeybindManager.ABILITY_2.getKey());
                else serverRun(mc, server -> {
                    var p = server.getPlayerList().getPlayer(mc.player.getUUID());
                    for (var h : p.level().getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, p.getBoundingBox().inflate(9))) {
                        h.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.FEET, p.position());
                        dev.bgblades.combat.GenosGrabSystem.act(h);
                    }
                });
            });
            if (view.startsWith("hurt")) at(s + (view.equals("hurt") ? 4 : 50), () -> serverRun(mc, server -> {
                var p = server.getPlayerList().getPlayer(mc.player.getUUID());
                if (view.equals("hurt")) dev.bgblades.combat.state.CombatStates.get(p).setType(dev.bgblades.combat.state.CombatStateType.HITSTUN, 12);
                else for (var h : p.level().getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, p.getBoundingBox().inflate(40))) h.discard(); // (gone out of his hand)
            }));
            at(s + 12, () -> {
                mc.options.keyUp.setDown(false);
                mc.options.keyLeft.setDown(false);
            });
            for (int k = 1; k < 124; k++) {
                final int kk = k;
                at(s + k, () -> {
                    var h = mc.level.getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, mc.player.getBoundingBox().inflate(40)).stream().findFirst().orElse(null);
                    if (view.equals("chase") && h != null && kk > 24) camAt(mc, h.position().add(3.4, -0.6, 0.6), h.position().add(0, 1.1, -0.5));
                    if ((view.equals("close") ? kk < 38 : view.equals("chase") ? kk > 25 && kk < 60 : view.equals("meet") ? kk > 46 && kk < 80 : kk < 90) && (every || kk % 4 == 0) || kk % 12 == 0) shot(mc, String.format("ge_x_%s_%02d", view, kk));
                    final String here = String.format(java.util.Locale.ROOT, "[autotest] ge x %s %d: %s %s his=%.2f,%.2f,%.2f yaw=%.0f life=%.1f target=%s cd=%d%s", view, kk, AnimationSystem.current(mc.player), AnimationSystem.age(mc.player),
                            mc.player.getX() - at.x, mc.player.getY() - at.y, mc.player.getZ() - at.z, mc.player.getYRot(), mc.player.getHealth(),
                            h == null ? "-" : String.format(java.util.Locale.ROOT, "%.2f,%.2f,%.2f d=%.2f life=%.1f %s", h.getX() - at.x, h.getY() - at.y, h.getZ() - at.z, h.position().subtract(mc.player.position()).horizontalDistance(), h.getHealth(), AnimationSystem.current(h)),
                            dev.bgblades.client.fx.AkazaFx.cooldown(1), dev.bgblades.client.fx.GenosGrabFx.debug(struck && h != null ? h : mc.player));
                    final int id = h == null ? -1 : h.getId();
                    serverRun(mc, server -> {
                        var p = server.getPlayerList().getPlayer(mc.player.getUUID());
                        var e = p.level().getEntity(id);
                        BGBlades.LOGGER.info(here + String.format(java.util.Locale.ROOT, " | server his %.2f,%.2f fly=%s", p.getY() - at.y, p.getZ() - at.z, p.getAbilities().mayfly) + (e == null ? "" : String.format(java.util.Locale.ROOT, " its %.2f,%.2f", e.getY() - at.y, e.getZ() - at.z)));
                    });
                });
            }
            t = s + 126;
        }
        at(t, () -> {
            camReset(mc);
            mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "fill %d %d %d %d %d %d minecraft:air", x - 4, y, z - 3, x + 4, y + 9, z + 26));
        });
        return t + 2;
    }

    private int skinScenes(Minecraft mc, int t, Vec3 at) {
        java.util.function.BiConsumer<Integer, String> wear = (when, who) -> at(when, () -> character(mc, who));
        at(t, () -> {
            camReset(mc);
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            mc.player.connection.sendCommand("kill @e[type=minecraft:husk]");
            mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f 0 0", at.x, at.y, at.z));
        });
        wear.accept(t + 10, "default");
        at(t + 30, () -> camAt(mc, at.add(0.5, -0.2, 2.6), at.add(0, 1.0, 0)));
        at(t + 34, () -> shot(mc, "skin_default"));
        wear.accept(t + 36, GOJOSKIN ? "gojo" : "akaza");
        for (int k : new int[]{4, 10, 16, 24}) at(t + 36 + k, () -> shot(mc, "skin_intro" + k));
        Object[][] views = {{"front", 0.0, 1.5, 2.2}, {"right", -2.2, 1.5, 0.3}, {"back", 0.6, 1.7, -2.2}, {"left", 1.6, 1.4, 1.5}, {"top", 0.8, 3.0, 1.2}, {"face", 0.25, 1.7, 1.25}, {"feet", 0.7, 0.8, 1.3}};
        int s = t + 90;
        for (Object[] v : views) {
            double y = v[0].equals("face") ? 1.6 : v[0].equals("feet") ? 0.35 : 1.0;
            at(s, () -> camAt(mc, at.add((double) v[1], (double) v[2] - 1.78, (double) v[3]), at.add(0, y, 0)));
            at(s + 4, () -> shot(mc, "skin_" + v[0]));
            s += 6;
        }
        at(s, () -> {
            camReset(mc);
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            mc.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player));
        });
        at(s + 5, () -> shot(mc, "skin_inventory"));
        at(s + 6, () -> {
            mc.setScreen(null);
            mc.options.setCameraType(CameraType.FIRST_PERSON);
        });
        at(s + 14, () -> ClientCombatController.INSTANCE.interceptAttack());
        for (int k = 1; k < 6; k += 2) {
            final int kk = k;
            at(s + 14 + k, () -> shot(mc, "skin_first" + kk));
        }
        s += 30;
        at(s + 15, () -> {
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            camAt(mc, at.add(2.4, -0.4, 2.4), at.add(0, 0.9, 1.0));
        });
        for (int m = 0; m < 4; m++) at(s + 20 + new int[]{0, 9, 18, 30}[m], () -> ClientCombatController.INSTANCE.interceptAttack());
        for (int k = 2; k < 60; k += 4) {
            final int kk = k;
            at(s + 20 + k, () -> shot(mc, "skin_m1_" + kk));
        }
        wear.accept(s + 90, GOJOSKIN ? "akaza" : "gojo"); // (from one to the other)
        at(s + 135, () -> shot(mc, "skin_other"));
        wear.accept(s + 136, "default");
        at(s + 150, () -> {
            shot(mc, "skin_off");
            camReset(mc);
        });
        return s + 160;
    }

    /** 0.113: the birth of the crystal, a picture a tick: C (the film; from above; into the air), G (from the ground, from above, from the air), the ultimate's G and C. */
    private int flakeScenes(Minecraft mc, int t, Vec3 at) {
        String cases = System.getenv("BGCOMBAT_AUTOTEST_CASES");
        java.util.function.Predicate<String> on = n -> cases == null || java.util.Arrays.asList(cases.split(",")).contains(n);
        java.util.function.IntFunction<int[]> all = n -> java.util.stream.IntStream.rangeClosed(1, n).toArray();
        at(t, () -> {
            var c = dev.bgblades.config.CombatConfig.get();
            c.srDragonsOnG = false;
            c.srS3CooldownTicks = c.srS3MissCooldownTicks = c.srS5CooldownTicks = c.srU3CooldownTicks = c.srU4CooldownTicks = 0;
        });
        Vec3 above = at.add(0, 12, -5), side = at.add(-7, 3.2, 4);
        if (on.test("fc")) t = cineScene(mc, t, at, "akaza", "fc", KeybindManager.ABILITY_3, true, 60, all.apply(46));
        if (on.test("fctop")) {
            at(t + 112, () -> {
                dev.bgblades.config.CombatConfig.get().cinematicCamera = false;
                camAt(mc, above, at.add(0, 0, 0.5));
            });
            t = cineScene(mc, t, at, "akaza", "fctop", KeybindManager.ABILITY_3, true, 60, all.apply(44));
            at(t, () -> dev.bgblades.config.CombatConfig.get().cinematicCamera = true);
        }
        if (on.test("fcmiss")) t = cineScene(mc, t, at, "akaza", "fcmiss", KeybindManager.ABILITY_3, false, 45, new int[]{4, 12, 20, 24, 26, 30, 34, 38});
        int was = sphereLen;
        sphereLen = 75;
        int[] g = {1, 2, 3, 5, 7, 9, 12, 15, 17, 18, 20, 22, 26, 32, 40, 50, 57, 62, 70};
        if (on.test("fg")) t = sphereScene(mc, t, at, "fg", false, 7, 0, 12, false, g);
        if (on.test("fgside")) {
            at(t + 113, () -> camAt(mc, side, at.add(0, 0.8, 0)));
            t = sphereScene(mc, t, at, "fgside", false, 7, 0, 3, false, g);
        }
        if (on.test("fgair")) t = sphereScene(mc, t, at, "fgair", true, 8, 0, 36, false, g);
        for (String n : new String[]{"fu4", "fu4air"}) if (on.test(n)) {
            sphereLen = 100;
            at(t + 112, () -> {
                var server = mc.getSingleplayerServer();
                var id = mc.player.getUUID();
                server.execute(() -> dev.bgblades.combat.SrUltimateSystem.run(server.getPlayerList().getPlayer(id)));
            });
            t = sphereScene(mc, t, at, n, n.endsWith("air"), 7, 0, n.endsWith("air") ? 36 : 12, false, g);
        }
        sphereLen = was;
        if (on.test("fu3")) t = u1Scene(mc, t, at, "fu3", KeybindManager.ABILITY_3, true, 0, 240, java.util.stream.IntStream.concat(java.util.stream.IntStream.rangeClosed(4, 46), java.util.stream.IntStream.of(60, 78, 90, 130, 160, 200, 218, 226)).toArray());
        if (on.test("fu3miss")) t = u1Scene(mc, t, at, "fu3miss", KeybindManager.ABILITY_3, false, 0, 50, new int[]{4, 10, 16, 20, 24, 30, 36});
        return t;
    }

    /** The spheres: a husk 'ahead' blocks off and 'aside'; air = he jumps first; side = seen from his right. */
    private int sphereLen = 75;

    private int sphereScene(Minecraft mc, int t, Vec3 at, String name, boolean air, double ahead, double aside, float pitch, boolean side, int[] ticks) {
        at(t + 108, () -> {
            mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f 0 %.1f", at.x, at.y, at.z, pitch));
            mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "summon minecraft:husk %.3f %.3f %.3f {PersistenceRequired:1b,NoAI:1b,Rotation:[180f,0f],"
                    + "Attributes:[{Name:\"generic.max_health\",Base:200}],Health:200f}", at.x + aside, at.y, at.z + ahead));
        });
        if (air) at(t + 116, () -> mc.player.jumpFromGround());
        at(t + 119, () -> mc.gui.getChat().clearMessages(false));
        if (side) at(t + (air ? 125 : 112), () -> camAt(mc, at.add(air ? -10 : -5.5, air ? 2.4 : 0.6, 1.5), at.add(0, air ? 3.0 : 1.0, air ? 3.6 : 2.2)));
        for (int k = 0; k < sphereLen - 5; k += 2) {
            final int kk = k;
            at(t + 120 + k, () -> {
                logLocal(mc, String.format(java.util.Locale.ROOT, "sr g %s k=%d him=%.2f,%.2f,%.2f yaw=%.0f husks=%s", name, kk, mc.player.getX() - at.x, mc.player.getY() - at.y, mc.player.getZ() - at.z, mc.player.getYRot(),
                        mc.level.getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, mc.player.getBoundingBox().inflate(40)).stream()
                                .map(h -> String.format(java.util.Locale.ROOT, "%.0f@%.1f,%.1f", h.getHealth(), h.getY() - at.y, h.getZ() - at.z)).toList()));
            });
        }
        return cineScene(mc, t, at, "akaza", name, KeybindManager.ABILITY_4, false, sphereLen, ticks);
    }

    /** The same with the ultimate running; hurt = damage done to the target just before. */
    private int u1Scene(Minecraft mc, int t, Vec3 at, String name, boolean target, int hurt, int len, int[] ticks) {
        return u1Scene(mc, t, at, name, KeybindManager.ABILITY_1, target, hurt, len, ticks);
    }

    private int u1Scene(Minecraft mc, int t, Vec3 at, String name, KeyMapping key, boolean target, int hurt, int len, int[] ticks) {
        at(t + 119, () -> mc.gui.getChat().clearMessages(false));
        at(t + 112, () -> {
            var server = mc.getSingleplayerServer();
            var id = mc.player.getUUID();
            server.execute(() -> dev.bgblades.combat.SrUltimateSystem.run(server.getPlayerList().getPlayer(id)));
            if (hurt > 0) mc.player.connection.sendCommand("damage @e[type=minecraft:husk,limit=1] " + hurt);
        });
        for (int k = 0; k < len; k += 8) {
            final int kk = k;
            at(t + 120 + k, () -> mc.level.getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, mc.player.getBoundingBox().inflate(24)).forEach(h -> logLocal(mc,
                    String.format(java.util.Locale.ROOT, "sr g u1 k=%d hp=%.1f ahead=%.2f up=%.2f him=%.2f,%.2f", kk, h.getHealth(), h.getZ() - mc.player.getZ(), h.getY() - mc.player.getY(), mc.player.getZ() - at.z, mc.player.getY() - at.y))));
        }
        return cineScene(mc, t, at, "akaza", name, key, target, len, ticks);
    }

    /** A free camera for the shots: looks from 'from' at 'at' (the player is drawn like any other entity). */
    private static void camAt(Minecraft mc, Vec3 from, Vec3 at) {
        net.minecraft.world.entity.decoration.ArmorStand cam = new net.minecraft.world.entity.decoration.ArmorStand(mc.level, from.x, from.y, from.z);
        Vec3 d = at.subtract(from.add(0, cam.getEyeHeight(), 0));
        float yaw = (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90f;
        float pitch = (float) -(Mth.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)) * Mth.RAD_TO_DEG);
        cam.setYRot(yaw);
        cam.setXRot(pitch);
        cam.yRotO = yaw;
        cam.xRotO = pitch;
        cam.setYHeadRot(yaw);
        cam.yHeadRotO = yaw;
        cam.setInvisible(true);
        cam.setOldPosAndRot(); // the camera interpolates from the previous position: no jump from 0,0,0
        cam.xOld = from.x;
        cam.yOld = from.y;
        cam.zOld = from.z;
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        mc.setCameraEntity(cam);
    }

    private static void camReset(Minecraft mc) {
        INSTANCE.followOffset = null;
        INSTANCE.followCam = null;
        mc.setCameraEntity(mc.player);
    }

    /**
     * A camera beside the local player that keeps up with him (for the moves that run far). A camera entity stops the
     * player's own movement packets, so they are sent here: the server keeps seeing him move.
     */
    private void camFollow(Minecraft mc, Vec3 offset) {
        Vec3 p = mc.player.position();
        camAt(mc, p.add(offset), p.add(0, 1.0, 0));
        followCam = mc.getCameraEntity() instanceof net.minecraft.world.entity.decoration.ArmorStand as ? as : null;
        followOffset = offset;
    }

    private void tickFollow(Minecraft mc) {
        if (followOffset == null || followCam == null || mc.getCameraEntity() != followCam) return;
        net.minecraft.client.player.LocalPlayer pl = mc.player;
        pl.connection.send(new net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.PosRot(
                pl.getX(), pl.getY(), pl.getZ(), pl.getYRot(), pl.getXRot(), pl.onGround()));
        float yr = pl.getYRot() * Mth.DEG_TO_RAD;
        Vec3 look = pl.position().add(-Mth.sin(yr) * 0.6, 1.0, Mth.cos(yr) * 0.6);
        Vec3 from = pl.position().add(followOffset);
        followCam.setOldPosAndRot();
        followCam.setPos(from.x, from.y, from.z);
        Vec3 d = look.subtract(from.add(0, followCam.getEyeHeight(), 0));
        float yaw = (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90f;
        float pitch = (float) -(Mth.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)) * Mth.RAD_TO_DEG);
        followCam.setYRot(yaw);
        followCam.setXRot(pitch);
        followCam.setYHeadRot(yaw);
    }

    /** Runs on the integrated server's thread. */
    private static void serverRun(Minecraft mc, java.util.function.Consumer<net.minecraft.server.MinecraftServer> run) {
        var server = mc.getSingleplayerServer();
        if (server != null) server.execute(() -> {
            try {
                run.accept(server);
            } catch (Throwable e) {
                BGBlades.LOGGER.error("[autotest] server task failed", e);
            }
        });
    }

    private static Vec3 forward(float yaw) {
        double rad = Math.toRadians(yaw);
        return new Vec3(-Math.sin(rad), 0, Math.cos(rad));
    }

    private void placeDummy(Vec3 pos) {
        dummy.moveTo(pos.x, pos.y, pos.z, 0f, 0f);
        dummy.xo = pos.x;
        dummy.yo = pos.y;
        dummy.zo = pos.z;
        dummy.setYHeadRot(0f);
        dummy.yBodyRot = 0f;
        dummy.yBodyRotO = 0f;
        moveTicks = 0;
    }

    private void logLocal(Minecraft mc, String label) {
        BGBlades.LOGGER.info("[autotest] {}: active={} state={} pos={} epicfightBattle={}", label,
                ClientCombatController.INSTANCE.isActive(), ClientCombatController.INSTANCE.type(), mc.player.position(),
                dev.bgblades.CombatHooks.isEpicFightBattleMode(mc.player));
    }

    private void logHusk(Minecraft mc, String label) {
        for (net.minecraft.world.entity.Entity e : mc.level.entitiesForRendering()) {
            if (e.getType() == net.minecraft.world.entity.EntityType.HUSK) {
                BGBlades.LOGGER.info("[autotest] {}: husk pos={} onGround={} player={} state={}", label, e.position(), e.onGround(),
                        mc.player.position(), ClientCombatController.INSTANCE.type());
            }
        }
    }

    private void tickDummyMovement(Minecraft mc) {
        if (dummy == null || moveTicks <= 0) return;
        moveTicks--;
        dummy.setPos(dummy.getX(), dummy.getY(), dummy.getZ() + moveSpeed);
        dummy.setYRot(0f);
        dummy.setYHeadRot(0f);
        dummy.yBodyRot = 0f;
    }

    private int frames;

    @SubscribeEvent
    public void onFrame(TickEvent.RenderTickEvent event) {
        Minecraft m = Minecraft.getInstance();
        if (MUICHIRO && event.phase == TickEvent.Phase.END && m.level != null && m.player != null)
            m.level.getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, m.player.getBoundingBox().inflate(20)).stream().findFirst().ifPresent(h -> {
                String s = dev.bgblades.client.fx.MuichiroFx.sync(m.player, h, event.renderTickTime);
                if (s != null) BGBlades.LOGGER.info("[autotest] SYNC {}", s);
            });
        if (event.phase == TickEvent.Phase.END && frames > 0 && frames < 60)
            shot(Minecraft.getInstance(), String.format(java.util.Locale.ROOT, "frame_%02d_%02d", frames++, (int) (event.renderTickTime * 100)));
    }

    private void shot(Minecraft mc, String name) {
        if ("true".equals(System.getenv("BGCOMBAT_AUTOTEST_TRACE"))) return; // (0.168: nothing that holds the frames up)
        Screenshot.grab(mc.gameDirectory, "bg_" + name + ".png", mc.getMainRenderTarget(), msg -> {});
    }
}
