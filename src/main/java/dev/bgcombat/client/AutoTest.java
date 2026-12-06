package dev.bgcombat.client;

import com.mojang.authlib.GameProfile;
import dev.bgcombat.BGCombat;
import dev.bgcombat.client.animation.AnimationSystem;
import dev.bgcombat.combat.CombatAction;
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
            if (ticksInWorld == 0) {
                buildScript(mc);
                steps.sort(java.util.Comparator.comparingInt(Step::at)); // stable: same-tick steps keep their order
            }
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
        base = mc.player.position();
        int t = 60; // let chunks load
        at(t, () -> {
            mc.player.connection.sendCommand("time set 6000");
            mc.player.connection.sendCommand("gamerule doDaylightCycle false");
            mc.player.connection.sendCommand("weather clear");
            mc.options.hideGui = true;
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            dummy = new RemotePlayer(mc.level, new GameProfile(UUID.fromString("00000000-0000-4000-8000-00000000b6c0"), "BG"));
            mc.level.addPlayer(-7777, dummy);
            ClientNetworkHandler.setFlags(dummy.getId(), true, false);
            BGCombat.LOGGER.info("[autotest] camera at {}", base);
        });
        t += 20;
        // camera = the local player standing still; the dummy is placed 3.5 blocks in front of it
        String[][] views = {{"side", "90"}, {"front34", "135"}};
        CombatAction[] actions = {
                CombatAction.DASH_FORWARD, CombatAction.DASH_BACK, CombatAction.DASH_RIGHT, CombatAction.DASH_LEFT,
                CombatAction.M1_1, CombatAction.M1_2, CombatAction.M1_3, CombatAction.M1_4, CombatAction.M1_4_AIR_KICK,
                CombatAction.BLOCK_START, CombatAction.BLOCK_IMPACT, CombatAction.HIT_REACT_1, CombatAction.KNOCKBACK,
                CombatAction.GUARD_BREAK, CombatAction.KNOCKDOWN_FALL};
        for (String[] v : views) {
            final float yaw = Float.parseFloat(v[1]);
            final String view = v[0];
            final Vec3 spot = base.add(forward(yaw).scale(3.5));
            at(t, () -> {
                mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f %.1f 12", base.x, base.y, base.z, yaw));
                placeDummy(spot);
            });
            t += 40;
            final int idleT = t;
            at(idleT, () -> shot(mc, view + "_idle_a"));
            at(idleT + 30, () -> shot(mc, view + "_idle_b"));
            t += 40;
            for (CombatAction a : actions) {
                final int start = t;
                at(start, () -> {
                    AnimationSystem.playAction(dummy, a);
                    if (a.isAttack()) dev.bgcombat.client.fx.EffectsManager.onAction(dummy, a);
                });
                String label = a.animation != null ? a.animation : a.name().toLowerCase(java.util.Locale.ROOT);
                int[] ks = a == CombatAction.KNOCKDOWN_FALL ? new int[]{4, 10, 18, 28, 38, 46}
                        : a == CombatAction.M1_4 || a == CombatAction.M1_4_AIR_KICK ? new int[]{3, 6, 8, 9, 10, 12, 16}
                        : a.isAttack() ? new int[]{2, 3, 4, 5, 8, 11} : new int[]{2, 4, 7, 11};
                for (int k : ks) {
                    at(start + k, () -> shot(mc, view + "_" + label + "_t" + k));
                }
                t += a == CombatAction.KNOCKDOWN_FALL ? 55 : 30;
            }
            // walk and run: the dummy crosses the view along +Z, passing in front of the camera
            for (String gait : new String[]{"walk", "run"}) {
                final double speed = gait.equals("walk") ? 0.12 : 0.28;
                final int ticks = (int) (6.0 / speed);
                final int start = t;
                at(start, () -> {
                    placeDummy(spot.add(0, 0, -3.0));
                    dummy.setSprinting(speed > 0.2);
                    moveSpeed = speed;
                    moveTicks = ticks;
                });
                int mid = ticks / 2;
                for (int k : new int[]{mid - 6, mid - 3, mid, mid + 3, mid + 6}) {
                    at(start + k, () -> shot(mc, view + "_" + gait + "_t" + k));
                }
                t += ticks + 30;
                at(t - 5, () -> {
                    dummy.setSprinting(false);
                    placeDummy(spot);
                });
            }
        }
        // the real input path on the local player: third person, M1 then dash
        at(t, () -> {
            mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f 0 10", base.x + 8, base.y, base.z));
            placeDummy(base.add(0, 0, -30));
            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
        });
        t += 40;
        at(t, () -> {
            logLocal(mc, "before");
            shot(mc, "local_idle");
            ClientCombatController.INSTANCE.interceptAttack();
        });
        for (int k : new int[]{3, 5, 8}) {
            final int kk = k;
            at(t + k, () -> shot(mc, "local_m1_t" + kk));
        }
        t += 30;
        at(t, () -> {
            logLocal(mc, "before dash");
            KeyMapping.click(KeybindManager.DASH.getKey());
        });
        for (int k : new int[]{2, 4, 7, 12, 18}) {
            final int kk = k;
            at(t + k, () -> {
                logLocal(mc, "dash t" + kk);
                shot(mc, "local_dash_t" + kk);
            });
        }
        // steering: look 40 degrees to the side halfway through the forward dash
        at(t + 8, () -> {
            mc.player.setYRot(mc.player.getYRot() + 40f);
            logLocal(mc, "dash t8 turned camera +40");
        });
        at(t + 24, () -> logLocal(mc, "dash t24 end"));
        at(t + 26, () -> mc.player.setYRot(mc.player.getYRot() - 40f));
        t += 50;
        // side dash (hold A) and back dash (hold S)
        for (String[] d : new String[][]{{"left", "A"}, {"back", "S"}}) {
            final String name = d[0];
            final KeyMapping hold = d[1].equals("A") ? mc.options.keyLeft : mc.options.keyDown;
            at(t, () -> {
                hold.setDown(true);
                logLocal(mc, "before dash " + name);
            });
            at(t + 1, () -> KeyMapping.click(KeybindManager.DASH.getKey()));
            for (int k : new int[]{3, 5, 7, 9}) {
                final int kk = k;
                at(t + k, () -> {
                    logLocal(mc, "dash " + name + " t" + kk);
                    shot(mc, "local_dash_" + name + "_t" + kk);
                });
            }
            at(t + 8, () -> hold.setDown(false));
            t += 50;
        }
        // the HUD: dash cooldowns at the bottom centre (forward dash first, then the left / back ones still recharging)
        at(t, () -> {
            mc.options.hideGui = false;
            KeyMapping.click(KeybindManager.DASH.getKey());
        });
        at(t + 8, () -> shot(mc, "hud_cooldowns_t8"));
        at(t + 30, () -> shot(mc, "hud_cooldowns_t30"));
        at(t + 31, () -> mc.options.hideGui = true);
        t += 70;
        // the full M1 combo on a real target (husk that cannot walk): ground combo, then jump on the 4th hit
        final Vec3 arena = base.add(16, 0, 0);
        final Vec3 huskAt = arena.add(0, 0, 2.2);
        at(t, () -> {
            mc.player.connection.sendCommand("difficulty normal");
            mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f 0 15", arena.x, arena.y, arena.z));
            mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT,
                    "summon minecraft:husk %.3f %.3f %.3f {PersistenceRequired:1b,Rotation:[180f,0f],Attributes:[{Name:\"generic.movement_speed\",Base:0.0d},{Name:\"generic.max_health\",Base:200.0d}],Health:200f}",
                    huskAt.x, huskAt.y, huskAt.z));
            placeDummy(base.add(0, 0, -30));
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        });
        t += 40;
        for (String run : new String[]{"ground", "jump"}) {
            final String r = run;
            at(t, () -> mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT,
                    "tp @e[type=minecraft:husk] %.3f %.3f %.3f 180 0", huskAt.x, huskAt.y, huskAt.z)));
            at(t + 2, () -> mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f 0 15", arena.x, arena.y, arena.z)));
            t += 30;
            int[] presses = {0, 9, 18, 32};
            String[] names = {"m1_1", "m1_2", "m1_3", r.equals("jump") ? "air_kick" : "kick"};
            for (int i = 0; i < 4; i++) {
                final int at0 = t + presses[i];
                final String nm = names[i];
                final boolean last = i == 3;
                if (last && r.equals("jump")) at(at0 - 1, () -> mc.options.keyJump.setDown(true));
                at(at0, () -> {
                    logHusk(mc, r + " press " + nm);
                    ClientCombatController.INSTANCE.interceptAttack();
                });
                int[] shotsAt = nm.equals("m1_3") ? new int[]{3, 4, 5, 8, 9, 11} : last ? new int[]{3, 6, 8, 9, 10, 11, 13, 16} : new int[]{3, 4, 5, 7};
                for (int k : shotsAt) {
                    final int kk = k;
                    at(at0 + k, () -> shot(mc, "combo_" + r + "_" + nm + "_t" + kk));
                }
                if (last && r.equals("jump")) at(at0 + 4, () -> mc.options.keyJump.setDown(false));
            }
            for (int k : new int[]{34, 40, 48, 60, 75}) {
                final int kk = k;
                at(t + k, () -> logHusk(mc, r + " after t" + kk));
            }
            if (r.equals("jump")) {
                // look at the downed husk from the side
                at(t + 46, () -> { // after the heel drop has landed (impact at press + 8)
                    mc.options.setCameraType(CameraType.FIRST_PERSON);
                    Vec3 h = huskAt;
                    for (net.minecraft.world.entity.Entity e : mc.level.entitiesForRendering()) {
                        if (e.getType() == net.minecraft.world.entity.EntityType.HUSK) h = e.position();
                    }
                    mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f 90 38", h.x + 4.6, h.y + 1.2, h.z));
                });
            }
            for (int k : new int[]{48, 56, 66, 76, 90}) {
                final int kk = k;
                at(t + k, () -> shot(mc, "combo_" + r + "_after_t" + kk));
            }
            t += r.equals("ground") ? 150 : 100; // after the 4th M1 the husk lies down ~2.3 s
        }
        // ability 1: Explosive Punch on the husk, first into a stone wall (breaks), then into an obsidian wall (holds)
        for (String wall : new String[]{"stone", "obsidian"}) {
            final String w = wall;
            final int wallZ = w.equals("stone") ? 8 : 6;
            at(t, () -> {
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "fill %d %d %d %d %d %d minecraft:%s",
                        Mth.floor(arena.x) - 1, Mth.floor(arena.y), Mth.floor(arena.z) + wallZ,
                        Mth.floor(arena.x) + 1, Mth.floor(arena.y) + 2, Mth.floor(arena.z) + wallZ, w));
                mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @e[type=minecraft:husk] %.3f %.3f %.3f 180 0", huskAt.x, huskAt.y, huskAt.z));
                mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f 0 15", arena.x, arena.y, arena.z));
            });
            at(t + 4, () -> {
                logHusk(mc, "ability " + w + " press");
                KeyMapping.click(KeybindManager.ABILITY_1.getKey());
            });
            for (int k : new int[]{8, 11, 13, 15, 18, 22, 28, 40, 60, 75}) {
                final int kk = k;
                at(t + 4 + k, () -> shot(mc, "ability_" + w + "_t" + kk));
            }
            for (int k : new int[]{12, 16, 20, 26, 34, 50, 70}) {
                final int kk = k;
                at(t + 4 + k, () -> logHusk(mc, "ability " + w + " t" + kk));
            }
            at(t + 80, () -> {
                int left = 0;
                for (int dx = -1; dx <= 1; dx++) for (int dy = 0; dy <= 2; dy++) {
                    if (!mc.level.getBlockState(net.minecraft.core.BlockPos.containing(arena.x + dx, arena.y + dy, arena.z + wallZ)).isAir()) left++;
                }
                BGCombat.LOGGER.info("[autotest] ability {} wall: {} of 9 blocks left", w, left);
            });
            t += 270; // cooldown 12 s
        }
        // forward dash into the husk: the dash ends in the dash punch, the husk is stunned (dizzy)
        at(t, () -> {
            mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "fill %d %d %d %d %d %d minecraft:air",
                    Mth.floor(arena.x) - 2, Mth.floor(arena.y), Mth.floor(arena.z) + 5, Mth.floor(arena.x) + 2, Mth.floor(arena.y) + 3, Mth.floor(arena.z) + 9));
            mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @e[type=minecraft:husk] %.3f %.3f %.3f 180 0", arena.x, arena.y, arena.z + 7));
            mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f 0 15", arena.x, arena.y, arena.z));
        });
        at(t + 6, () -> {
            logHusk(mc, "dashpunch press");
            KeyMapping.click(KeybindManager.DASH.getKey());
        });
        for (int k : new int[]{3, 5, 6, 7, 8, 10, 13, 18, 26, 36}) {
            final int kk = k;
            at(t + 6 + k, () -> {
                logLocal(mc, "dashpunch t" + kk);
                logHusk(mc, "dashpunch t" + kk);
                shot(mc, "dashpunch_t" + kk);
            });
        }
        t += 70;
        // Explosive Punch blast: two more husks beside the target are hit by the splash (stunned, pushed away)
        at(t, () -> {
            mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @e[type=minecraft:husk] %.3f %.3f %.3f 180 0", huskAt.x, huskAt.y, huskAt.z));
            for (int side = -1; side <= 1; side += 2) {
                mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT,
                        "summon minecraft:husk %.3f %.3f %.3f {PersistenceRequired:1b,Tags:[\"splash\"],Rotation:[180f,0f],Attributes:[{Name:\"generic.movement_speed\",Base:0.0d},{Name:\"generic.max_health\",Base:200.0d}],Health:200f}",
                        arena.x + 2.2 * side, arena.y, arena.z + 2.6));
            }
            mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f 0 15", arena.x, arena.y, arena.z));
        });
        at(t + 8, () -> {
            logHusk(mc, "splash press");
            KeyMapping.click(KeybindManager.ABILITY_1.getKey());
        });
        for (int k : new int[]{11, 13, 16, 20, 28}) {
            final int kk = k;
            at(t + 8 + k, () -> shot(mc, "splash_t" + kk));
        }
        at(t + 60, () -> mc.player.connection.sendCommand("kill @e[type=minecraft:husk,tag=splash]"));
        t += 230; // ability cooldown (10 s from the splash press)
        // the rock banks on open ground (punch into the air), seen from behind and above
        at(t, () -> {
            mc.player.connection.sendCommand("clear @s"); // the broken wall's drops may have landed in the hand
            mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f 0 30", arena.x - 12, arena.y, arena.z));
            // a stone block 3x3x2 in front: the blast breaks it (but never the ground under the player)
            mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "fill %d %d %d %d %d %d minecraft:stone",
                    Mth.floor(arena.x - 12) - 1, Mth.floor(arena.y), Mth.floor(arena.z) + 4, Mth.floor(arena.x - 12) + 1, Mth.floor(arena.y) + 2, Mth.floor(arena.z) + 5));
        });
        at(t + 100, () -> {
            int left = 0, floor = 0;
            for (int dx = -1; dx <= 1; dx++) for (int dz = 4; dz <= 5; dz++) {
                for (int dy = 0; dy <= 2; dy++) {
                    if (!mc.level.getBlockState(net.minecraft.core.BlockPos.containing(arena.x - 12 + dx, arena.y + dy, arena.z + dz)).isAir()) left++;
                }
            }
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 6; dz++) {
                if (!mc.level.getBlockState(net.minecraft.core.BlockPos.containing(arena.x - 12 + dx, arena.y - 1, arena.z + dz)).isAir()) floor++;
            }
            BGCombat.LOGGER.info("[autotest] blast block: {} of 18 left in front, floor {} of 24 intact", left, floor);
        });
        at(t + 6, () -> KeyMapping.click(KeybindManager.ABILITY_1.getKey()));
        for (int k : new int[]{14, 20, 30, 45, 60, 90}) {
            final int kk = k;
            at(t + 6 + k, () -> {
                int rocks = 0;
                for (net.minecraft.world.entity.Entity e : mc.level.entitiesForRendering()) {
                    if (e instanceof dev.bgcombat.entity.RockDebrisEntity) rocks++;
                }
                BGCombat.LOGGER.info("[autotest] rocks t{}: {}", kk, rocks);
                shot(mc, "rocks_t" + kk);
            });
        }
        t += 110;
        // ---- ability 2: Explosive Pursuit & Grab - pose, explosion behind (8 blocks), big explosion (the husk hangs
        // in the air), X again: pursuit, grab by the foot, 3 s spin advancing, throw toward the look into a wall
        final Vec3 pg = arena.add(14, 0, -6);
        at(t, () -> {
            mc.player.connection.sendCommand("clear @s");
            mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "fill %d %d %d %d %d %d minecraft:air",
                    Mth.floor(pg.x) - 6, Mth.floor(pg.y), Mth.floor(pg.z) - 3, Mth.floor(pg.x) + 6, Mth.floor(pg.y) + 12, Mth.floor(pg.z) + 34));
            mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "fill %d %d %d %d %d %d minecraft:stone",
                    Mth.floor(pg.x) - 3, Mth.floor(pg.y), Mth.floor(pg.z) + 33, Mth.floor(pg.x) + 3, Mth.floor(pg.y) + 6, Mth.floor(pg.z) + 33));
            mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @e[type=minecraft:husk] %.3f %.3f %.3f 180 0", pg.x, pg.y, pg.z + 11.0));
            mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f 0 10", pg.x, pg.y, pg.z));
        });
        at(t + 8, () -> {
            logHusk(mc, "pg press");
            KeyMapping.click(KeybindManager.ABILITY_2.getKey());
        });
        at(t + 8 + 44, () -> {
            logHusk(mc, "pg second press");
            KeyMapping.click(KeybindManager.ABILITY_2.getKey());
        });
        // while spinning: move left, then forward-right (the movement keys steer)
        at(t + 8 + 64, () -> KeyMapping.set(mc.options.keyLeft.getKey(), true));
        at(t + 8 + 88, () -> {
            KeyMapping.set(mc.options.keyLeft.getKey(), false);
            KeyMapping.set(mc.options.keyRight.getKey(), true);
            KeyMapping.set(mc.options.keyUp.getKey(), true);
        });
        at(t + 8 + 112, () -> {
            KeyMapping.set(mc.options.keyRight.getKey(), false);
            KeyMapping.set(mc.options.keyUp.getKey(), false);
        });
        for (int k = 4; k <= 150; k += 4) {
            final int kk = k;
            at(t + 8 + k, () -> {
                logHusk(mc, "pg t" + kk);
                logLocal(mc, "pg t" + kk + " step=" + dev.bgcombat.client.ClientPursuitGrab.ownStep);
            });
        }
        for (int k : new int[]{6, 12, 16, 20, 24, 28, 31, 34, 40, 46, 48, 52, 56, 60, 70, 85, 100, 115, 122, 125, 128, 132, 140}) {
            final int kk = k;
            at(t + 8 + k, () -> shot(mc, "pg_t" + kk));
        }
        at(t + 8 + 165, () -> {
            int left = 0;
            for (int dx = -3; dx <= 3; dx++) for (int dy = 0; dy <= 6; dy++) {
                if (!mc.level.getBlockState(net.minecraft.core.BlockPos.containing(pg.x + dx, pg.y + dy, pg.z + 33)).isAir()) left++;
            }
            BGCombat.LOGGER.info("[autotest] pg wall: {} of 49 blocks left", left);
            logHusk(mc, "pg end");
        });
        t += 185;
        // ---- ability 3: Explosive Descent (cinematic): pulled into the sky, rock sphere, caught, blast, sprint, punch,
        // cutscene, final blast;
        // a second husk stands near the crater (the blast around it)
        at(t, () -> {
            mc.player.connection.sendCommand("clear @s");
            mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @e[type=minecraft:husk] %.3f %.3f %.3f 180 0", pg.x, pg.y, pg.z + 9.0));
            mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f 0 10", pg.x, pg.y, pg.z));
        });
        at(t + 3, () -> mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT,
                "summon minecraft:husk %.3f %.3f %.3f {PersistenceRequired:1b,Rotation:[180f,0f],Attributes:[{Name:\"generic.movement_speed\",Base:0.0d},{Name:\"generic.max_health\",Base:200.0d}],Health:200f}",
                pg.x + 7.0, pg.y, pg.z + 2.0)));
        at(t + 12, () -> {
            mc.options.hideGui = false; // the cinematic's bars, flashes and cutscene (the HUD hides itself then)
            logHusk(mc, "slam press");
            KeyMapping.click(KeybindManager.ABILITY_3.getKey());
        });
        for (int k = 2; k <= 262; k += 4) {
            final int kk = k;
            at(t + 12 + k, () -> {
                logHusk(mc, "slam t" + kk);
                logLocal(mc, "slam t" + kk + " step=" + dev.bgcombat.client.ClientSlam.ownStep);
            });
        }
        for (int k : new int[]{10, 20, 28, 33, 38, 44, 50, 55, 60, 65, 68, 72, 80, 92, 104, 112, 118, 126, 140, 148, 160, 180, 194, 200, 208, 212, 220, 234, 250}) {
            final int kk = k;
            at(t + 12 + k, () -> shot(mc, "slam_t" + kk));
        }
        t += 290;
        at(t - 2, () -> mc.options.hideGui = true);
        at(t, () -> {
            mc.player.connection.sendCommand("kill @e[type=minecraft:husk]");
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        });
        t += 5;
        // real locomotion on the local player: walk, then sprint (camera in front of the player)
        at(t, () -> mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f 180 10", base.x + 8, base.y, base.z + 20)));
        t += 30;
        at(t, () -> mc.options.keyUp.setDown(true));
        for (int k : new int[]{20, 23, 26, 29}) {
            final int kk = k;
            at(t + k, () -> shot(mc, "local_walk_t" + kk));
        }
        t += 35;
        at(t, () -> mc.options.keySprint.setDown(true));
        for (int k : new int[]{15, 17, 19, 21}) {
            final int kk = k;
            at(t + k, () -> shot(mc, "local_run_t" + kk));
        }
        t += 25;
        at(t, () -> {
            mc.options.keyUp.setDown(false);
            mc.options.keySprint.setDown(false);
        });
        t += 40;
        at(t, () -> shot(mc, "local_idle_end"));
        t += 5;
        at(t, () -> {
            BGCombat.LOGGER.info("[autotest] done, closing");
            mc.stop();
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
        BGCombat.LOGGER.info("[autotest] {}: active={} state={} pos={} epicfightBattle={}", label,
                ClientCombatController.INSTANCE.isActive(), ClientCombatController.INSTANCE.type(), mc.player.position(),
                dev.bgcombat.CombatHooks.isEpicFightBattleMode(mc.player));
    }

    private void logHusk(Minecraft mc, String label) {
        for (net.minecraft.world.entity.Entity e : mc.level.entitiesForRendering()) {
            if (e.getType() == net.minecraft.world.entity.EntityType.HUSK) {
                BGCombat.LOGGER.info("[autotest] {}: husk pos={} onGround={} player={} state={}", label, e.position(), e.onGround(),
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

    private void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "bg_" + name + ".png", mc.getMainRenderTarget(), msg -> {});
    }
}
