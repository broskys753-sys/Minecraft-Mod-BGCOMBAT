package dev.bgcombat.client;

import com.mojang.authlib.GameProfile;
import dev.bgcombat.BGCombat;
import dev.bgcombat.client.animation.AnimationSystem;
import dev.bgcombat.combat.CombatAction;
import net.minecraft.client.CameraType;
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
 * DEVELOPMENT ONLY. Runs only when the JVM property {@code bgcombat.autotest=true} is set (the CI client run):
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

    private AutoTest() {}

    public static void initIfEnabled() {
        if (Boolean.getBoolean("bgcombat.autotest")) {
            BGCombat.LOGGER.info("[autotest] enabled");
            MinecraftForge.EVENT_BUS.register(INSTANCE);
        }
    }

    @SubscribeEvent
    public void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        try {
            if (mc.level == null || mc.player == null) {
                if (!worldRequested && mc.screen instanceof TitleScreen) {
                    worldRequested = true;
                    BGCombat.LOGGER.info("[autotest] creating flat world");
                    mc.createWorldOpenFlows().createFreshLevel("bgautotest",
                            new LevelSettings("bgautotest", GameType.CREATIVE, false, Difficulty.PEACEFUL, true, new GameRules(), WorldDataConfiguration.DEFAULT),
                            new WorldOptions(12345L, false, false),
                            access -> access.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions());
                }
                return;
            }
            if (mc.screen != null) mc.setScreen(null);
            ticksInWorld++;
            if (ticksInWorld == 0) buildScript(mc);
            tickDummyMovement(mc);
            while (stepIndex < steps.size() && steps.get(stepIndex).at <= ticksInWorld) {
                steps.get(stepIndex++).run.run();
            }
        } catch (Throwable t) {
            BGCombat.LOGGER.error("[autotest] failure", t);
            mc.stop();
        }
    }

    private void at(int tick, Runnable r) {
        steps.add(new Step(tick, r));
    }

    private void buildScript(Minecraft mc) {
        int t = 60; // let chunks load
        at(t, () -> {
            mc.player.connection.sendCommand("time set 6000");
            mc.player.connection.sendCommand("gamerule doDaylightCycle false");
            mc.player.connection.sendCommand("weather clear");
            mc.options.hideGui = true;
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.player.getAbilities().flying = true;
            base = mc.player.position().add(0, 0, 6);
            dummy = new RemotePlayer(mc.level, new GameProfile(UUID.fromString("00000000-0000-4000-8000-00000000b6c0"), "BG"));
            dummy.moveTo(base.x, base.y, base.z, 0f, 0f);
            dummy.setYHeadRot(0f);
            dummy.yBodyRot = 0f;
            mc.level.addPlayer(-7777, dummy);
            ClientNetworkHandler.setFlags(dummy.getId(), true, false);
            BGCombat.LOGGER.info("[autotest] dummy spawned at {}", base);
        });
        t += 40;
        String[][] views = {{"side", "3.3", "0", "90"}, {"front34", "2.4", "2.4", "135"}};
        CombatAction[] actions = {
                CombatAction.DASH_FORWARD, CombatAction.DASH_BACK, CombatAction.DASH_RIGHT, CombatAction.DASH_LEFT,
                CombatAction.M1_1, CombatAction.M1_2, CombatAction.M1_3, CombatAction.M1_4, CombatAction.M1_4_UPPERCUT,
                CombatAction.BLOCK_START, CombatAction.BLOCK_IMPACT, CombatAction.HIT_REACT_1, CombatAction.KNOCKBACK,
                CombatAction.GUARD_BREAK};
        for (String[] v : views) {
            final double dx = Double.parseDouble(v[1]), dz = Double.parseDouble(v[2]);
            final float yaw = Float.parseFloat(v[3]);
            final String view = v[0];
            at(t, () -> placeCamera(mc, dx, dz, yaw));
            t += 30;
            final int idleT = t;
            at(idleT, () -> shot(mc, view + "_idle_a"));
            at(idleT + 30, () -> shot(mc, view + "_idle_b"));
            t += 40;
            for (CombatAction a : actions) {
                final int start = t;
                at(start, () -> AnimationSystem.playAction(dummy, a));
                for (int k : new int[]{2, 4, 7, 11}) {
                    at(start + k, () -> shot(mc, view + "_" + a.animation + "_t" + k));
                }
                t += 30;
            }
            // walk and run: the dummy moves along +Z, the camera follows
            for (String gait : new String[]{"walk", "run"}) {
                final double speed = gait.equals("walk") ? 0.1 : 0.28;
                final int start = t;
                at(start, () -> {
                    dummy.setSprinting(speed > 0.2);
                    moveSpeed = speed;
                    moveTicks = 60;
                });
                for (int k : new int[]{30, 33, 36, 39, 42}) {
                    at(start + k, () -> shot(mc, view + "_" + gait + "_t" + k));
                }
                t += 70;
                at(t, () -> {
                    dummy.setSprinting(false);
                    dummy.moveTo(base.x, base.y, base.z, 0f, 0f);
                    placeCamera(mc, dx, dz, yaw);
                });
                t += 30;
            }
        }
        // the real input path: local player dashes in third person (back view)
        at(t, () -> {
            mc.player.getAbilities().flying = false;
            mc.player.moveTo(base.x + 6, base.y, base.z, 0f, 0f);
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        });
        t += 40;
        at(t, () -> shot(mc, "local_before_dash"));
        at(t + 1, () -> KeyMapping.click(InputConstants.getKey(KeybindManager.DASH.getKey().getName())));
        for (int k : new int[]{3, 5, 8}) {
            final int kk = k;
            at(t + 1 + k, () -> shot(mc, "local_dash_t" + kk));
        }
        t += 40;
        at(t, () -> {
            BGCombat.LOGGER.info("[autotest] done, closing");
            mc.stop();
        });
    }

    private void placeCamera(Minecraft mc, double dx, double dz, float yaw) {
        Vec3 target = dummy.position();
        mc.player.getAbilities().flying = true;
        mc.player.setDeltaMovement(Vec3.ZERO);
        mc.player.moveTo(target.x + dx, target.y - 0.62, target.z + dz, yaw, 4f);
        mc.player.setYHeadRot(yaw);
    }

    private void tickDummyMovement(Minecraft mc) {
        if (dummy == null || moveTicks <= 0) return;
        moveTicks--;
        dummy.xo = dummy.getX();
        dummy.zo = dummy.getZ();
        dummy.setPos(dummy.getX(), dummy.getY(), dummy.getZ() + moveSpeed);
        dummy.setYRot(0f);
        dummy.setYHeadRot(0f);
        mc.player.setPos(mc.player.getX(), mc.player.getY(), mc.player.getZ() + moveSpeed);
        mc.player.setDeltaMovement(Vec3.ZERO);
    }

    private void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "bg_" + name + ".png", mc.getMainRenderTarget(), msg -> {});
    }
}
