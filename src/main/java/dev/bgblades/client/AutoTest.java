package dev.bgblades.client;

import com.mojang.authlib.GameProfile;
import dev.bgblades.BGBlades;
import dev.bgblades.client.animation.AnimationSystem;
import dev.bgblades.combat.CombatAction;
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
            if (mc.screen != null) mc.setScreen(null);
            ticksInWorld++;
            if (ticksInWorld == 0) {
                buildScript(mc);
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

    private void buildScript(Minecraft mc) {
        base = mc.player.position();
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
            BladeClient.onRemoteTransform(dummy.getId(), true, false); // the dummy shows the blades and horns
            BGBlades.LOGGER.info("[autotest] camera at {}", base);
        });
        t += 20;
        // the Photon effects, one by one, in front of a still camera: flash, shockwave, impact, sparks, blood, dark burst
        {
            Vec3 c = base.add(0, 0, 6);
            at(t, () -> camAt(mc, c.add(-4.5, 2.2, -2.5), c.add(0, 0.8, 0)));
            String[] names = {"flash", "shockwave", "impact", "sparks", "blood", "dark", "arc", "split"};
            for (int i = 0; i < names.length; i++) {
                final int k = i;
                int t0 = t + 6 + i * 34;
                at(t0, () -> {
                    Vec3 chest = c.add(0, 1.2, 0);
                    switch (k) {
                        case 0 -> dev.bgblades.client.fx.PhotonFx.flash(chest, 1.0f);
                        case 1 -> dev.bgblades.client.fx.PhotonFx.shockwave(c.add(0, 0.1, 0), new Vec3(0, 1, 0), 3.0);
                        case 2 -> dev.bgblades.client.fx.PhotonFx.impact(c, 3.5);
                        case 3 -> dev.bgblades.client.fx.PhotonFx.sparks(chest, new Vec3(1, 0.4, 0), true);
                        case 4 -> dev.bgblades.client.fx.PhotonFx.blood(chest, new Vec3(1, 0, 0), 24, 0.3);
                        case 5 -> dev.bgblades.client.fx.PhotonFx.dark(chest, 1.2f);
                        case 6 -> {
                            dev.bgblades.client.fx.PhotonFx.arc(chest, new Vec3(-1, 0, 0.4), new Vec3(0, 0.8, 1), 1.3f);
                            dev.bgblades.client.fx.PhotonFx.arc(chest, new Vec3(0, 1, 0), new Vec3(1, 0, 0), 1.6f);
                        }
                        default -> dev.bgblades.client.fx.PhotonFx.splitLine(c, 1.9, new Vec3(1, 0, 0));
                    }
                    BGBlades.LOGGER.info("[autotest] photon {} played, on={}", names[k], dev.bgblades.client.fx.PhotonFx.on());
                });
                for (int d : new int[]{1, 3, 6, 12, 22}) at(t0 + d, () -> shot(mc, "photon_" + names[k] + "_t" + d));
            }
            t += 6 + names.length * 34 + 4;
            at(t, () -> camReset(mc));
            t += 4;
        }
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
                    if (a.isAttack()) dev.bgblades.client.fx.EffectsManager.onAction(dummy, a);
                });
                String label = a.animation != null ? a.animation : a.name().toLowerCase(java.util.Locale.ROOT);
                int[] ks = a == CombatAction.KNOCKDOWN_FALL ? new int[]{4, 10, 18, 28, 38, 46}
                        : a == CombatAction.M1_4 || a == CombatAction.M1_4_AIR_KICK ? new int[]{3, 7, 9, 10, 11, 13, 17, 23}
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
        // the transformation (V), seen from the front then from behind
        for (String cam : new String[]{"front", "back"}) {
            final String c = cam;
            at(t, () -> mc.options.setCameraType(c.equals("front") ? CameraType.THIRD_PERSON_FRONT : CameraType.THIRD_PERSON_BACK));
            at(t + 6, () -> {
                logLocal(mc, "transform press " + c);
                KeyMapping.click(KeybindManager.TRANSFORM.getKey());
            });
            for (int k : new int[]{3, 7, 10, 12, 14, 17, 19, 22, 26, 32, 50}) {
                final int kk = k;
                at(t + 6 + k, () -> shot(mc, "transform_" + c + "_t" + kk));
            }
            at(t + 6 + 52, () -> logLocal(mc, "transformed=" + ClientCombatController.INSTANCE.isTransformed()));
            if (c.equals("back")) {
                at(t + 6 + 40, () -> shot(mc, "stains_after_transform"));
                // the blood on the screen (a GUI overlay: shown only with the GUI on)
                at(t + 6 + 11, () -> mc.options.hideGui = false);
                at(t + 6 + 14, () -> shot(mc, "bloodscreen_t14"));
                at(t + 6 + 30, () -> shot(mc, "bloodscreen_t30"));
                at(t + 6 + 31, () -> mc.options.hideGui = true);
            }
            if (c.equals("front")) {
                at(t + 6 + 60, () -> KeyMapping.click(KeybindManager.TRANSFORM.getKey())); // back to normal, then again from behind
                t += 90;
            } else {
                at(t + 6 + 54, () -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
                t += 70;
            }
        }
        at(t, () -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
        t += 5;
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
            // survival: the husk really fights back (in creative it would not attack at all)
            mc.player.connection.sendCommand("gamemode survival");
            mc.player.connection.sendCommand("clear @s");
            mc.player.connection.sendCommand("kill @e[type=minecraft:item]");
            mc.player.connection.sendCommand("effect give @s minecraft:resistance 600 4 true");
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
            if (r.equals("jump")) {
                // a wall right behind the target: the blood of the cuts splashes on it
                at(t + 3, () -> mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "fill %d %d %d %d %d %d minecraft:smooth_stone",
                        Mth.floor(huskAt.x) - 2, Mth.floor(huskAt.y), Mth.floor(huskAt.z) + 2, Mth.floor(huskAt.x) + 2, Mth.floor(huskAt.y) + 2, Mth.floor(huskAt.z) + 2)));
            }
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
                int[] shotsAt = nm.equals("m1_3") ? new int[]{4, 6, 7, 9, 10, 12} : last ? new int[]{3, 8, 10, 11, 12, 13, 15, 19} : new int[]{3, 4, 5, 7};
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
            if (r.equals("jump")) {
                final int tw = t + 95;
                at(tw, () -> {
                    mc.options.setCameraType(CameraType.FIRST_PERSON);
                    mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f 0 25", huskAt.x + 0.5, huskAt.y, huskAt.z - 2.5));
                });
                at(tw + 4, () -> shot(mc, "stains_wall"));
                at(tw + 6, () -> {
                    mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                    mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "fill %d %d %d %d %d %d minecraft:air",
                            Mth.floor(huskAt.x) - 2, Mth.floor(huskAt.y), Mth.floor(huskAt.z) + 2, Mth.floor(huskAt.x) + 2, Mth.floor(huskAt.y) + 2, Mth.floor(huskAt.z) + 2));
                });
            }
            t += r.equals("ground") ? 150 : 110; // after the 4th M1 the husk lies down ~2.3 s
        }
        // forward dash into the husk: the dash ends in the dash slash, the husk is stunned (dizzy)
        at(t, () -> {
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "fill %d %d %d %d %d %d minecraft:air",
                    Mth.floor(arena.x) - 2, Mth.floor(arena.y), Mth.floor(arena.z) + 5, Mth.floor(arena.x) + 2, Mth.floor(arena.y) + 3, Mth.floor(arena.z) + 9));
            mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @e[type=minecraft:husk] %.3f %.3f %.3f 180 0", arena.x, arena.y, arena.z + 7));
            mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f 0 15", arena.x, arena.y, arena.z));
        });
        at(t + 6, () -> {
            logHusk(mc, "dashslash press");
            KeyMapping.click(KeybindManager.DASH.getKey());
        });
        for (int k : new int[]{3, 5, 6, 7, 8, 10, 13, 18, 26, 36}) {
            final int kk = k;
            at(t + 6 + k, () -> {
                logLocal(mc, "dashslash t" + kk);
                logHusk(mc, "dashslash t" + kk);
                shot(mc, "dashslash_t" + kk);
            });
        }
        t += 70;
        // ability 1 - shadow slash (Z held): the stance while it is held (1 s), let go -> the dash, unseen, only the
        // black trail; the husk 8 blocks ahead is cut in passing: he is set down 5 blocks behind it, back to back,
        // it stunned; then a dash that meets nobody
        at(t, () -> {
            mc.player.connection.sendCommand("kill @e[type=minecraft:husk]");
            mc.player.connection.sendCommand("kill @e[type=minecraft:item]");
            mc.player.connection.sendCommand("clear @s");
            mc.player.connection.sendCommand("gamemode survival");
            mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f 0 0", arena.x, arena.y, arena.z));
            mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "summon minecraft:husk %.3f %.3f %.3f {PersistenceRequired:1b,NoAI:1b,Rotation:[180f,0f],"
                    + "Attributes:[{Name:\"generic.max_health\",Base:200.0d}],Health:200f}", arena.x, arena.y, arena.z + 8));
            serverRun(mc, srv -> dev.bgblades.combat.ShadowSlashSystem.resetCooldown(srv.getPlayerList().getPlayers().get(0)));
            ClientSlash.resetCooldown();
        });
        at(t + 10, () -> camFollow(mc, new Vec3(5.5, 1.6, 2.0)));
        at(t + 16, () -> {
            KeyMapping.click(KeybindManager.ABILITY_1.getKey());
            KeyMapping.set(KeybindManager.ABILITY_1.getKey(), true);
        });
        at(t + 16 + 20, () -> {
            logLocal(mc, "slash release");
            KeyMapping.set(KeybindManager.ABILITY_1.getKey(), false);
        });
        for (int k : new int[]{4, 12, 19, 21, 22, 23, 24, 25, 27, 30, 36, 44, 56}) {
            final int kk = k;
            at(t + 16 + k, () -> {
                logLocal(mc, "slash t" + kk + " phase=" + ClientSlash.phaseOf(mc.player) + " hidden=" + ClientSlash.isHidden(mc.player)
                        + " yaw=" + mc.player.getYRot());
                logHusk(mc, "slash t" + kk);
                serverRun(mc, srv -> {
                    net.minecraft.server.level.ServerPlayer sp = srv.getPlayerList().getPlayers().get(0);
                    for (net.minecraft.world.entity.Entity h : sp.serverLevel().getEntities(net.minecraft.world.entity.EntityType.HUSK, e -> true)) {
                        net.minecraft.world.entity.LivingEntity le = (net.minecraft.world.entity.LivingEntity) h;
                        BGBlades.LOGGER.info("[autotest] slash t{} server: player={} yaw={} husk={} yaw={} hp={} state={} dist={}", kk, sp.position(),
                                sp.getYRot(), h.position(), h.getYRot(), le.getHealth(),
                                dev.bgblades.combat.state.CombatStates.get(le).type(), String.format(java.util.Locale.ROOT, "%.2f", h.distanceTo(sp)));
                    }
                });
                shot(mc, "slash_t" + kk);
            });
        }
        // a dash that meets nobody: out of the shadow where it ends
        at(t + 16 + 62, () -> {
            mc.player.connection.sendCommand("kill @e[type=minecraft:husk]");
            serverRun(mc, srv -> dev.bgblades.combat.ShadowSlashSystem.resetCooldown(srv.getPlayerList().getPlayers().get(0)));
            ClientSlash.resetCooldown();
        });
        at(t + 16 + 66, () -> {
            KeyMapping.click(KeybindManager.ABILITY_1.getKey());
            KeyMapping.set(KeybindManager.ABILITY_1.getKey(), true);
        });
        at(t + 16 + 76, () -> KeyMapping.set(KeybindManager.ABILITY_1.getKey(), false));
        for (int k : new int[]{80, 84, 90, 104, 120}) {
            final int kk = k;
            at(t + 16 + k, () -> {
                logLocal(mc, "slash miss t" + kk + " phase=" + ClientSlash.phaseOf(mc.player) + " hidden=" + ClientSlash.isHidden(mc.player));
                shot(mc, "slash_miss_t" + kk);
            });
        }
        at(t + 16 + 126, () -> {
            camReset(mc);
            mc.player.connection.sendCommand("gamemode creative");
        });
        t += 16 + 130;
        // ability 1's final: a husk the cut would kill - the film (red ground, the body black in profile, the white cut
        // coming slowly, through it at full speed, the body coming apart at the waist), then in two in the world
        at(t, () -> {
            mc.player.connection.sendCommand("kill @e[type=minecraft:husk]");
            mc.player.connection.sendCommand("kill @e[type=minecraft:item]");
            mc.player.connection.sendCommand("clear @s");
            mc.player.connection.sendCommand("effect clear @s");
            mc.player.connection.sendCommand("gamemode survival");
            mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f 0 0", arena.x, arena.y, arena.z));
            mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "summon minecraft:husk %.3f %.3f %.3f {PersistenceRequired:1b,NoAI:1b,Rotation:[180f,0f],"
                    + "Health:1.5f}", arena.x, arena.y, arena.z + 8));
            serverRun(mc, srv -> dev.bgblades.combat.ShadowSlashSystem.resetCooldown(srv.getPlayerList().getPlayers().get(0)));
            ClientSlash.resetCooldown();
        });
        at(t + 10, () -> {
            camFollow(mc, new Vec3(5.5, 1.6, 2.0));
            mc.options.hideGui = false;
        });
        at(t + 16, () -> {
            KeyMapping.click(KeybindManager.ABILITY_1.getKey());
            KeyMapping.set(KeybindManager.ABILITY_1.getKey(), true);
        });
        at(t + 16 + 20, () -> KeyMapping.set(KeybindManager.ABILITY_1.getKey(), false));
        for (int k : new int[]{22, 24, 26, 34, 46, 56, 61, 62, 63, 64, 66, 70, 76, 84, 90, 96, 100, 104, 110, 120}) {
            final int kk = k;
            at(t + 16 + k, () -> {
                logLocal(mc, "slashfinal t" + kk + " phase=" + ClientSlash.phaseOf(mc.player) + " " + SlashCinema.debug());
                logHusk(mc, "slashfinal t" + kk);
                shot(mc, "slashfinal_t" + kk);
            });
        }
        at(t + 16 + 124, () -> {
            mc.options.hideGui = true;
            camReset(mc);
            mc.player.connection.sendCommand("kill @e[type=minecraft:husk]");
            mc.player.connection.sendCommand("gamemode creative");
        });
        t += 16 + 128;
        // ability 2 - sky skewer: the rising kick sends a husk 10 blocks up (tumbling), the leap at it, run through on the
        // right blade and 5 more up, the whirl in the black storm, flung at the ground the way he looks: broken ground
        at(t, () -> {
            mc.player.connection.sendCommand("kill @e[type=minecraft:husk]");
            mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT,
                    "summon minecraft:husk %.3f %.3f %.3f {PersistenceRequired:1b,NoAI:1b,Rotation:[180f,0f],"
                            + "Attributes:[{Name:\"generic.max_health\",Base:200}],Health:200f}", arena.x, arena.y, arena.z + 2.5));
            mc.player.connection.sendCommand("gamemode survival");
            mc.player.connection.sendCommand("clear @s");
            mc.player.connection.sendCommand("effect clear @s");
            mc.player.connection.sendCommand("kill @e[type=minecraft:item]");
            mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f 0 0", arena.x, arena.y, arena.z));
            serverRun(mc, srv -> dev.bgblades.combat.SkySystem.resetCooldown(srv.getPlayerList().getPlayers().get(0)));
            ClientSky.resetCooldown();
        });
        at(t + 10, () -> camFollow(mc, new Vec3(7.0, 3.0, 1.5)));
        at(t + 16, () -> {
            logHusk(mc, "sky press");
            KeyMapping.click(KeybindManager.ABILITY_2.getKey());
        });
        for (int k : new int[]{3, 6, 8, 11, 15, 20, 24, 28, 32, 37, 41, 45, 50, 55, 57, 59, 61, 66, 72, 78, 84, 90, 112, 120}) {
            final int kk = k;
            at(t + 16 + k, () -> {
                logLocal(mc, "sky t" + kk + " phase=" + ClientSky.phaseOf(mc.player) + " busy=" + ClientSky.isBusy(mc.player)
                        + " pos=" + mc.player.position() + " cd=" + ClientSky.cooldownLeft());
                logHusk(mc, "sky t" + kk);
                serverRun(mc, srv -> {
                    var sp = srv.getPlayerList().getPlayers().get(0);
                    for (var h : sp.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, sp.getBoundingBox().inflate(40)))
                        BGBlades.LOGGER.info("[autotest] sky t{} server: player={} husk={} hp={} phase={}", kk, sp.position(), h.position(),
                                h.getHealth(), dev.bgblades.combat.SkySystem.phaseOf(sp));
                });
                shot(mc, "sky_t" + kk);
            });
        }
        // the landing spot from the side, to see the ground break
        at(t + 16 + 92, () -> camAt(mc, arena.add(-7.0, 2.5, 7.0), arena.add(0, -0.5, 9.5)));
        for (int k : new int[]{95, 97, 99, 101, 104}) {
            final int kk = k;
            at(t + 16 + k, () -> shot(mc, "sky_ground_t" + kk));
        }
        at(t + 16 + 107, () -> camFollow(mc, new Vec3(7.0, 3.0, 1.5)));
        at(t + 16 + 130, () -> {
            camReset(mc);
            mc.player.connection.sendCommand("kill @e[type=minecraft:husk]");
            mc.player.connection.sendCommand("gamemode creative");
        });
        t += 16 + 134;
        // ability 2's final: a husk the slam would kill - after the throw two filaments haul it back up to his feet
        // (twisted like a puppet), the knees drawn up, both feet driven down into it, the crater
        at(t, () -> {
            mc.player.connection.sendCommand("kill @e[type=minecraft:husk]");
            mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT,
                    "summon minecraft:husk %.3f %.3f %.3f {PersistenceRequired:1b,NoAI:1b,Rotation:[180f,0f],"
                            + "Attributes:[{Name:\"generic.max_health\",Base:200}],Health:2.5f}", arena.x, arena.y, arena.z + 2.5));
            mc.player.connection.sendCommand("gamemode survival");
            mc.player.connection.sendCommand("clear @s");
            mc.player.connection.sendCommand("effect clear @s");
            mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f 0 0", arena.x, arena.y, arena.z));
            serverRun(mc, srv -> dev.bgblades.combat.SkySystem.resetCooldown(srv.getPlayerList().getPlayers().get(0)));
            ClientSky.resetCooldown();
        });
        at(t + 10, () -> camFollow(mc, new Vec3(9.0, -1.5, 2.5)));
        at(t + 16, () -> KeyMapping.click(KeybindManager.ABILITY_2.getKey()));
        // the film takes the camera from the charge on (the hud on: its black bars and flash)
        at(t + 16 + 74, () -> {
            camReset(mc);
            mc.options.hideGui = false;
        });
        for (int k : new int[]{12, 20, 30, 80, 84, 88, 92, 98, 104, 110, 114, 117, 120, 122, 124, 126, 129, 134, 142}) {
            final int kk = k;
            at(t + 16 + k, () -> {
                logLocal(mc, "skyfin t" + kk + " phase=" + ClientSky.phaseOf(mc.player) + " pos=" + mc.player.position());
                serverRun(mc, srv -> {
                    var sp = srv.getPlayerList().getPlayers().get(0);
                    for (var h : sp.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, sp.getBoundingBox().inflate(40)))
                        BGBlades.LOGGER.info("[autotest] skyfin t{} server: player={} husk={} hp={} alive={} phase={}", kk, sp.position(), h.position(),
                                h.getHealth(), h.isAlive(), dev.bgblades.combat.SkySystem.phaseOf(sp));
                });
                shot(mc, "skyfin_t" + kk);
            });
        }
        at(t + 16 + 156, () -> {
            camReset(mc);
            mc.options.hideGui = true;
            mc.player.connection.sendCommand("kill @e[type=minecraft:husk]");
            mc.player.connection.sendCommand("gamemode creative");
        });
        t += 16 + 160;
        // ability 3 - the impale rush: the stance, the run along the look, the husk caught on the forehead blade,
        // the run on, the head whipped and the body thrown off
        at(t, () -> {
            mc.player.connection.sendCommand("kill @e[type=minecraft:husk]");
            mc.player.connection.sendCommand("kill @e[type=minecraft:item]");
            mc.player.connection.sendCommand("gamemode survival");
            mc.player.connection.sendCommand("clear @s");
            mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f 0 0", arena.x, arena.y, arena.z));
            // seven blocks ahead, on the way the player will run (the tp above has not moved him yet: absolute spot)
            mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "summon minecraft:husk %.3f %.3f %.3f {PersistenceRequired:1b,Rotation:[180f,0f],"
                    + "Attributes:[{Name:\"generic.max_health\",Base:200.0d}],Health:200f}", arena.x, arena.y, arena.z + 7));
            serverRun(mc, srv -> dev.bgblades.combat.RushSystem.resetCooldown(srv.getPlayerList().getPlayers().get(0)));
            ClientRush.resetCooldown();
        });
        // a camera that runs beside the player (and sends his movement: a free camera alone would hide the run from the server)
        at(t + 8, () -> camFollow(mc, new Vec3(4.2, 0.9, 1.0)));
        at(t + 14, () -> {
            logHusk(mc, "rush press");
            KeyMapping.click(KeybindManager.ABILITY_3.getKey());
        });
        // steering: the look turned 35 degrees, the run and the body on the blade follow it
        at(t + 14 + 50, () -> {
            mc.player.setYRot(mc.player.getYRot() + 35f);
            logLocal(mc, "rush t50 turned +35");
        });
        for (int k : new int[]{4, 9, 14, 18, 22, 28, 34, 40, 48, 56, 70, 90, 104, 109, 111, 113, 115, 118, 124, 132}) {
            final int kk = k;
            at(t + 14 + k, () -> {
                logLocal(mc, "rush t" + kk + " busy=" + ClientRush.isBusy(mc.player) + " running=" + ClientRush.isRunning(mc.player));
                logHusk(mc, "rush t" + kk);
                serverRun(mc, srv -> {
                    net.minecraft.server.level.ServerPlayer sp = srv.getPlayerList().getPlayers().get(0);
                    for (net.minecraft.world.entity.Entity h : sp.serverLevel().getEntities(net.minecraft.world.entity.EntityType.HUSK, e -> true))
                            BGBlades.LOGGER.info("[autotest] rush t{} server: player={} husk={} held={}", kk, sp.position(), h.position(),
                                    dev.bgblades.combat.RushSystem.isHeld((net.minecraft.world.entity.LivingEntity) h));
                });
                shot(mc, "rush_t" + kk);
            });
        }
        at(t + 14 + 140, () -> {
            camReset(mc);
            mc.player.connection.sendCommand("kill @e[type=minecraft:husk]");
            mc.player.connection.sendCommand("gamemode creative");
        });
        t += 14 + 144;
        // the rush's final: a husk the rush would kill (4 HP): thrown off, the left blade drawn in, the dash, held by
        // the throat, the rising cut in two, the blade out again (the run cut to 2 s for the test)
        at(t, () -> {
            mc.player.connection.sendCommand("kill @e[type=minecraft:husk]");
            mc.player.connection.sendCommand("kill @e[type=minecraft:item]");
            mc.player.connection.sendCommand("gamemode survival");
            mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f 0 0", arena.x, arena.y, arena.z));
            mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "summon minecraft:husk %.3f %.3f %.3f {PersistenceRequired:1b,Rotation:[180f,0f],"
                    + "Attributes:[{Name:\"generic.max_health\",Base:4.0d}],Health:4f}", arena.x, arena.y, arena.z + 7));
            serverRun(mc, srv -> {
                dev.bgblades.combat.RushSystem.resetCooldown(srv.getPlayerList().getPlayers().get(0));
                dev.bgblades.config.CombatConfig.get().rushRunTicks = 40;
            });
            ClientRush.resetCooldown();
        });
        at(t + 8, () -> camFollow(mc, new Vec3(4.2, 0.9, 1.0)));
        // the final from in front on the right: the held body on the left, the right blade's rising cut towards us
        at(t + 14 + 60, () -> camFollow(mc, new Vec3(-3.0, 0.8, 3.4)));
        at(t + 14, () -> {
            logHusk(mc, "rushfinal press");
            KeyMapping.click(KeybindManager.ABILITY_3.getKey());
        });
        for (int k : new int[]{30, 50, 53, 56, 62, 66, 70, 74, 78, 86, 92, 98, 100, 102, 103, 104, 106, 110, 116, 125}) {
            final int kk = k;
            at(t + 14 + k, () -> {
                logLocal(mc, "rushfinal t" + kk + " phase=" + ClientRush.phaseOf(mc.player) + " leftBlade=" + ClientRush.leftBlade(mc.player, 0f));
                logHusk(mc, "rushfinal t" + kk);
                if (kk >= 91) dev.bgblades.client.fx.TornHalves.log();
                shot(mc, "rushfinal_t" + kk);
            });
        }
        at(t + 14 + 132, () -> {
            camReset(mc);
            serverRun(mc, srv -> dev.bgblades.config.CombatConfig.get().rushRunTicks = 100);
            mc.player.connection.sendCommand("kill @e[type=minecraft:husk]");
            mc.player.connection.sendCommand("gamemode creative");
        });
        t += 14 + 136;
        // ability 4 - the dark wings: they sprout, the beat throws him 15 up, he flies forward a while, then G again:
        // the dive at three husks ahead, the ground broken under them (the game camera: his client must send his moves)
        at(t, () -> {
            mc.player.connection.sendCommand("kill @e[type=minecraft:husk]");
            mc.player.connection.sendCommand("kill @e[type=minecraft:item]");
            mc.player.connection.sendCommand("clear @s");
            mc.player.connection.sendCommand("effect clear @s");
            mc.player.connection.sendCommand("gamemode survival");
            mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f 0 0", arena.x, arena.y, arena.z));
            for (double[] o : new double[][]{{0, 16}, {1.6, 17}, {-1.6, 17.5}})
                mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "summon minecraft:husk %.3f %.3f %.3f {PersistenceRequired:1b,NoAI:1b,Rotation:[180f,0f],"
                        + "Attributes:[{Name:\"generic.max_health\",Base:200}],Health:200f}", arena.x + o[0], arena.y, arena.z + o[1]));
            serverRun(mc, srv -> dev.bgblades.combat.WingsSystem.resetCooldown(srv.getPlayerList().getPlayers().get(0)));
            ClientWings.resetCooldown();
            camReset(mc);
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        });
        at(t + 16, () -> KeyMapping.click(KeybindManager.ABILITY_4.getKey()));
        // the wings up close while they sprout and he takes the pose (on the ground: a free camera is harmless here)
        at(t + 16 + 7, () -> camAt(mc, arena.add(2.6, 0.9, -3.4), arena.add(0, 1.7, 0)));
        for (int k : new int[]{11, 14, 17, 20, 23, 26, 29}) {
            final int kk = k;
            at(t + 16 + k, () -> shot(mc, "wings_close_t" + kk));
        }
        at(t + 16 + 30, () -> {
            camReset(mc);
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        });
        // flying: forward for a second, then a moment hovering, looking down at the husks
        at(t + 16 + 40, () -> mc.options.keyUp.setDown(true));
        at(t + 16 + 58, () -> mc.options.keyUp.setDown(false));
        at(t + 16 + 66, () -> mc.player.setXRot(78f));
        at(t + 16 + 72, () -> KeyMapping.click(KeybindManager.ABILITY_4.getKey()));
        for (int k = 2; k <= 104; k += 2) {
            final int kk = k;
            at(t + 16 + k, () -> {
                serverRun(mc, srv -> {
                    var sp = srv.getPlayerList().getPlayers().get(0);
                    StringBuilder b = new StringBuilder();
                    for (var h : sp.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, sp.getBoundingBox().inflate(40)))
                        b.append(String.format(java.util.Locale.ROOT, " [%.1f,%.1f,%.1f hp=%.1f]", h.getX(), h.getY(), h.getZ(), h.getHealth()));
                    BGBlades.LOGGER.info("[autotest] wings t{} server: phase={} player=[{}] flying={} mayfly={}{}", kk, dev.bgblades.combat.WingsSystem.phaseOf(sp),
                            String.format(java.util.Locale.ROOT, "%.2f,%.2f,%.2f", sp.getX(), sp.getY(), sp.getZ()),
                            sp.getAbilities().flying, sp.getAbilities().mayfly, b);
                });
                if (kk % 4 == 0) logLocal(mc, "wings t" + kk + " phase=" + ClientWings.phaseOf(mc.player) + " cd=" + ClientWings.cooldownLeft());
                shot(mc, "wings_t" + kk);
            });
        }
        at(t + 16 + 110, () -> {
            mc.player.connection.sendCommand("kill @e[type=minecraft:husk]");
            mc.player.connection.sendCommand("gamemode creative");
        });
        t += 16 + 114;
        // back to normal (V): the blades and horns sink back in, seen from the front
        at(t, () -> {
            mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f 0 10", arena.x, arena.y, arena.z));
            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
        });
        at(t + 10, () -> KeyMapping.click(KeybindManager.TRANSFORM.getKey()));
        for (int k : new int[]{2, 5, 8, 11, 14, 17, 20, 26}) {
            final int kk = k;
            at(t + 10 + k, () -> shot(mc, "retract_t" + kk));
        }
        t += 40;
        // ---------------------------------------------------------------- limbs
        // a husk loses its right forearm, then its whole left arm, then a leg from the knee down (seen from the front)
        final Vec3 victimAt = arena.add(4, 0, 3);
        at(t, () -> {
            mc.player.connection.sendCommand("kill @e[type=minecraft:husk]");
            mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT,
                    "summon minecraft:husk %.3f %.3f %.3f {PersistenceRequired:1b,NoAI:1b,Rotation:[180f,0f],Attributes:[{Name:\"generic.max_health\",Base:200.0d}],Health:200f}",
                    victimAt.x, victimAt.y, victimAt.z));
            mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f 0 10", victimAt.x, victimAt.y, victimAt.z - 3.5));
        });
        at(t + 10, () -> camAt(mc, victimAt.add(2.6, 0, -2.2), victimAt.add(0, 1.0, 0)));
        int[][] huskCuts = {{0, 1}, {1, 2}, {2, 1}, {3, 2}};
        for (int i = 0; i < huskCuts.length; i++) {
            final int limb = huskCuts[i][0], to = huskCuts[i][1], ti = i;
            at(t + 20 + i * 30, () -> serverRun(mc, server -> server.overworld().getEntities(net.minecraft.world.entity.EntityType.HUSK, e -> true)
                    .forEach(h -> dev.bgblades.combat.LimbSystem.forceCut(h, limb, (byte) to))));
            for (int k : new int[]{2, 6, 14, 26}) {
                final int kk = k;
                at(t + 20 + i * 30 + k, () -> shot(mc, "limb_husk" + ti + "_t" + kk));
            }
        }
        t += 20 + 4 * 30 + 20;
        // the player loses the left arm (blood on the screen), transforms, and fights with one arm
        at(t - 4, () -> {
            camReset(mc);
            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
        });
        at(t, () -> {
            mc.options.hideGui = false;
            serverRun(mc, server -> dev.bgblades.combat.LimbSystem.forceCut(server.getPlayerList().getPlayer(mc.player.getUUID()), 1, (byte) 2));
        });
        at(t + 3, () -> shot(mc, "limb_player_arm_t3"));
        at(t + 12, () -> {
            shot(mc, "limb_player_arm_t12");
            mc.options.hideGui = true;
            logLocal(mc, "limbs oneArmRight=" + ClientLimbs.oneArmRight(mc.player));
        });
        at(t + 16, () -> KeyMapping.click(KeybindManager.TRANSFORM.getKey()));
        at(t + 40, () -> camAt(mc, mc.player.position().add(-2.4, 0, 1.6), mc.player.position().add(0, 1.1, 0)));
        at(t + 44, () -> shot(mc, "limb_player_onearm_transformed"));
        t += 16 + 50;
        at(t, () -> {
            mc.player.connection.sendCommand("kill @e[type=minecraft:husk]");
            mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT,
                    "summon minecraft:husk %.3f %.3f %.3f {PersistenceRequired:1b,NoAI:1b,Rotation:[180f,0f],Attributes:[{Name:\"generic.max_health\",Base:200.0d}],Health:200f}",
                    victimAt.x, victimAt.y, victimAt.z));
            mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f 0 15", victimAt.x, victimAt.y, victimAt.z - 2.2));
        });
        at(t + 3, () -> camAt(mc, victimAt.add(4.2, 0, -1.1), victimAt.add(0, 1.0, -1.1)));
        t += 10;
        int[] oaPresses = {0, 9, 18, 34};
        String[] oaNames = {"oa_m1_1", "oa_m1_2", "oa_m1_3", "oa_m1_4"};
        for (int i = 0; i < 4; i++) {
            final int p0 = t + oaPresses[i];
            final String nm = oaNames[i];
            at(p0, () -> {
                logHusk(mc, "onearm press " + nm);
                ClientCombatController.INSTANCE.interceptAttack();
            });
            for (int k : i == 3 ? new int[]{5, 9, 11, 12, 14} : new int[]{2, 4, 5, 7}) {
                final int kk = k;
                at(p0 + k, () -> shot(mc, "limb_" + nm + "_t" + kk));
            }
        }
        t += 34 + 40;
        at(t, () -> KeyMapping.click(KeybindManager.TRANSFORM.getKey())); // back to normal
        t += 40;
        // then both legs: down on the ground, bleeding (the husk out of the way, a camera on the side)
        at(t - 8, () -> {
            mc.player.connection.sendCommand("kill @e[type=minecraft:husk]");
            mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f 0 10", arena.x - 6, arena.y, arena.z - 6));
        });
        at(t - 3, () -> camAt(mc, mc.player.position().add(2.6, 0.4, 2.4), mc.player.position().add(0, 0.6, 0)));
        at(t, () -> {
            serverRun(mc, server -> dev.bgblades.combat.LimbSystem.forceCut(server.getPlayerList().getPlayer(mc.player.getUUID()), 2, (byte) 1));
        });
        at(t + 15, () -> serverRun(mc, server -> dev.bgblades.combat.LimbSystem.forceCut(server.getPlayerList().getPlayer(mc.player.getUUID()), 3, (byte) 2)));
        for (int k : new int[]{4, 17, 21, 25, 30, 45}) {
            final int kk = k;
            at(t + k, () -> shot(mc, "limb_legs_t" + kk));
        }
        at(t + 46, () -> logLocal(mc, "limbs downed=" + ClientLimbs.isDowned(mc.player) + " height=" + mc.player.getBbHeight()
                + " health=" + mc.player.getHealth()));
        t += 50;
        // regeneration: by itself, each limb on its own (the wait cut to 1.5 s here instead of 15): red muscle, the
        // pale steaming limb, whole; up from the ground as soon as a leg is back. The hud on: the health bar.
        at(t - 46, () -> serverRun(mc, srv -> dev.bgblades.config.CombatConfig.get().limbRegenDelayTicks = 30));
        at(t - 46, () -> mc.options.hideGui = false);
        for (int k : new int[]{-30, -20, -14, -8, -2, 4, 10, 18, 24, 30, 36, 44}) {
            final int kk = k;
            at(t + k, () -> {
                logLocal(mc, "limb regen t" + kk + " downed=" + ClientLimbs.isDowned(mc.player) + " cut=" + java.util.Arrays.toString(
                        ClientLimbs.view(mc.player) == null ? new byte[0] : ClientLimbs.view(mc.player).cut) + " p(legR)="
                        + ClientLimbs.regenProgress(mc.player, 2, 0f) + " p(legL)=" + ClientLimbs.regenProgress(mc.player, 3, 0f)
                        + " health=" + mc.player.getHealth() + " food=" + mc.player.getFoodData().getFoodLevel());
                shot(mc, "limb_regen_t" + kk);
            });
        }
        at(t + 50, () -> logLocal(mc, "limbs after regen downed=" + ClientLimbs.isDowned(mc.player) + " anyCut=" + ClientLimbs.anyCut(mc.player)
                + " height=" + mc.player.getBbHeight()));
        // the health (survival, the game camera, the hud on): 8 damage -> the bar drops (the pale strip of what was
        // lost); 3 s with no attack -> back at 2 % a second; the food held at 17 on the server, no food bar
        at(t + 52, () -> {
            camReset(mc);
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            mc.player.connection.sendCommand("gamemode survival");
            mc.player.connection.sendCommand("effect clear @s"); // the tests' resistance would take the damage away
            serverRun(mc, srv -> dev.bgblades.config.CombatConfig.get().limbRegenDelayTicks = 300);
        });
        at(t + 56, () -> serverRun(mc, srv -> {
            net.minecraft.server.level.ServerPlayer sp = srv.getPlayerList().getPlayers().get(0);
            sp.invulnerableTime = 0;
            sp.hurt(sp.damageSources().generic(), 8f);
        }));
        for (int k : new int[]{55, 57, 60, 70, 80, 90, 100, 110, 120, 130, 140}) {
            final int kk = k;
            at(t + k, () -> {
                logLocal(mc, "health t" + kk + " client=" + mc.player.getHealth() + "/" + mc.player.getMaxHealth()
                        + " food=" + mc.player.getFoodData().getFoodLevel());
                serverRun(mc, srv -> {
                    net.minecraft.server.level.ServerPlayer sp = srv.getPlayerList().getPlayers().get(0);
                    BGBlades.LOGGER.info("[autotest] health t{} server={} food={} sat={} mode={}", kk, sp.getHealth(),
                            sp.getFoodData().getFoodLevel(), sp.getFoodData().getSaturationLevel(), sp.gameMode.getGameModeForPlayer());
                });
                shot(mc, "health_t" + kk);
            });
        }
        at(t + 142, () -> mc.player.connection.sendCommand("gamemode creative"));
        t += 146;
        at(t - 3, () -> {
            camReset(mc);
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        });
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
        // ---------------------------------------------------------------- Malakor
        final Vec3 mk = new Vec3(base.x + 8, base.y, base.z + 20);
        at(t, () -> {
            if (ClientCombatController.INSTANCE.isTransformed()) KeyMapping.click(KeybindManager.TRANSFORM.getKey());
            mc.options.hideGui = true;
        });
        t += 40;
        at(t, () -> {
            mc.player.connection.sendCommand("bgblades character malakor");
            mc.player.connection.sendCommand("clear @s");
            mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f 0 0", mk.x, mk.y, mk.z));
            mc.player.connection.sendCommand("gamemode creative");
        });
        // the kama on the back, from behind and from the side
        at(t + 8, () -> {
            logLocal(mc, "mk character=" + ClientCharacters.of(mc.player) + " transformed=" + ClientCombatController.INSTANCE.isTransformed());
            camAt(mc, mk.add(1.2, 0.6, -2.6), mk.add(0, 1.3, 0));
        });
        at(t + 11, () -> shot(mc, "mk_back"));
        at(t + 12, () -> camAt(mc, mk.add(2.8, 0.4, 0.3), mk.add(0, 1.1, 0)));
        at(t + 15, () -> shot(mc, "mk_side"));
        // the transformation, three quarters front
        at(t + 16, () -> camAt(mc, mk.add(2.4, 0.5, 2.6), mk.add(0, 1.1, 0)));
        at(t + 20, () -> KeyMapping.click(KeybindManager.TRANSFORM.getKey()));
        for (int k : new int[]{2, 4, 6, 8, 10, 12, 15, 18, 21, 24, 33, 36, 38, 42, 50, 60, 70, 80}) {
            final int kk = k;
            at(t + 20 + k, () -> shot(mc, "mk_tr_t" + kk));
        }
        // the end of the spin from right behind him (which way each kama turns), then back to three quarters front
        at(t + 20 + 25, () -> camAt(mc, mk.add(0, 1.2, -3.0), mk.add(0, 1.2, 0)));
        for (int k = 26; k <= 32; k++) {
            final int kk = k;
            at(t + 20 + k, () -> shot(mc, "mk_trback_t" + kk));
        }
        at(t + 20 + 32, () -> camAt(mc, mk.add(2.4, 0.5, 2.6), mk.add(0, 1.1, 0)));
        at(t + 20 + 85, () -> camAt(mc, mk.add(1.2, 0.6, -2.6), mk.add(0, 1.3, 0)));
        at(t + 20 + 88, () -> shot(mc, "mk_idle_back"));
        // the demon kama up close, from the front and from the side
        at(t + 20 + 89, () -> camAt(mc, mk.add(0.5, 1.3, 1.5), mk.add(0, 1.0, 0)));
        at(t + 20 + 92, () -> shot(mc, "mk_kama_close"));
        at(t + 20 + 93, () -> camAt(mc, mk.add(1.6, 1.1, 0.2), mk.add(0, 1.0, 0.2)));
        at(t + 20 + 96, () -> shot(mc, "mk_kama_side"));
        t += 20 + 100;
        // the 4 kama M1s on a vindicator (not undead: poison works on it), each one poisons
        at(t, () -> {
            mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT,
                    "summon minecraft:vindicator %.3f %.3f %.3f {PersistenceRequired:1b,NoAI:1b,Rotation:[180f,0f],Attributes:[{Name:\"generic.max_health\",Base:200.0d}],Health:200f}",
                    mk.x, mk.y, mk.z + 2.0));
            camAt(mc, mk.add(3.4, 0.6, 1.0), mk.add(0, 1.1, 1.0));
        });
        int[] m1At = {10, 30, 50, 70};
        for (int i = 0; i < 4; i++) {
            final int ii = i;
            if (i == 3) at(t + m1At[i] - 2, () -> camAt(mc, mk.add(0.4, 0.9, -3.0), mk.add(0, 1.2, 1.0))); // the 4th from behind
            at(t + m1At[i], () -> {
                serverRun(mc, srv -> srv.overworld().getEntities(net.minecraft.world.entity.EntityType.VINDICATOR, e -> true)
                        .forEach(v -> ((net.minecraft.world.entity.LivingEntity) v).removeAllEffects()));
                ClientCombatController.INSTANCE.interceptAttack();
            });
            at(t + m1At[i] + 1, () -> logLocal(mc, "mk m1 press " + (ii + 1) + " yaw=" + mc.player.getYRot() + " transformed=" + ClientCombatController.INSTANCE.isTransformed()
                    + " cannotFight=" + ClientLimbs.cannotFight(mc.player) + " hand=" + mc.player.getMainHandItem()));
            for (int k : new int[]{2, 3, 4, 5, 7}) {
                final int kk = k;
                at(t + m1At[i] + k, () -> shot(mc, "mk_m1_" + (ii + 1) + "_t" + kk));
                if (i == 3) at(t + m1At[i] + k + 7, () -> shot(mc, "mk_m1_4_t" + (kk + 7)));
            }
            at(t + m1At[i] + 12, () -> serverRun(mc, srv -> srv.overworld().getEntities(net.minecraft.world.entity.EntityType.VINDICATOR, e -> true)
                    .forEach(v -> BGBlades.LOGGER.info("[autotest] mk m1 {} vindicator poisoned={} health={}", ii + 1,
                            ((net.minecraft.world.entity.LivingEntity) v).hasEffect(net.minecraft.world.effect.MobEffects.POISON),
                            ((net.minecraft.world.entity.LivingEntity) v).getHealth()))));
        }
        t += 120;
        // the forward dash: the run with arms crossed, the X cut and its green X
        at(t, () -> {
            serverRun(mc, srv -> srv.overworld().getEntities(net.minecraft.world.entity.EntityType.VINDICATOR, e -> true)
                    .forEach(v -> ((net.minecraft.world.entity.LivingEntity) v).removeAllEffects()));
            mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @e[type=minecraft:vindicator] %.3f %.3f %.3f 180 0", mk.x, mk.y, mk.z + 7.5));
            mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f 0 10", mk.x, mk.y, mk.z));
            // the game camera (with a free camera the client does not send its moves: the server would not see the dash)
            camReset(mc);
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        });
        at(t + 10, () -> KeyMapping.click(KeybindManager.DASH.getKey()));
        for (int k : new int[]{2, 5, 8, 10, 11, 12, 13, 14, 16, 18, 22}) {
            final int kk = k;
            at(t + 10 + k, () -> {
                logLocal(mc, "mk dash t" + kk);
                shot(mc, "mk_dash_t" + kk);
            });
        }
        at(t + 10 + 26, () -> serverRun(mc, srv -> srv.overworld().getEntities(net.minecraft.world.entity.EntityType.VINDICATOR, e -> true)
                .forEach(v -> BGBlades.LOGGER.info("[autotest] mk dash vindicator poisoned={} health={} pos={}",
                        ((net.minecraft.world.entity.LivingEntity) v).hasEffect(net.minecraft.world.effect.MobEffects.POISON),
                        ((net.minecraft.world.entity.LivingEntity) v).getHealth(), v.position()))));
        t += 45;
        // Malakor's parry: the forearms crossed, the right in front (from the front, then the side)
        at(t, () -> {
            mc.player.connection.sendCommand("kill @e[type=minecraft:vindicator]");
            mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f 0 0", mk.x, mk.y, mk.z));
            camAt(mc, mk.add(0.6, 0.3, 2.6), mk.add(0, 1.2, 0));
        });
        at(t + 4, () -> KeybindManager.BLOCK.setDown(true));
        at(t + 14, () -> shot(mc, "mk_block_front"));
        at(t + 15, () -> camAt(mc, mk.add(2.6, 0.4, 0.6), mk.add(0, 1.2, 0)));
        at(t + 18, () -> shot(mc, "mk_block_side"));
        at(t + 20, () -> KeybindManager.BLOCK.setDown(false));
        t += 26;
        // ability 1 - the eye gouge, twice: on a husk with plenty of life, then on one that the move kills (it must
        // stay alive, at 1, until it hits the ground)
        for (int run = 0; run < 2; run++) {
            final int rr = run;
            final String tag = run == 0 ? "mks1" : "mks1k";
            at(t, () -> {
                mc.player.connection.sendCommand("kill @e[type=minecraft:husk]");
                mc.player.connection.sendCommand("kill @e[type=minecraft:item]");
                mc.player.connection.sendCommand("clear @s");
                mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f 0 0", mk.x, mk.y, mk.z));
                mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "summon minecraft:husk %.3f %.3f %.3f {PersistenceRequired:1b,NoAI:1b,Rotation:[180f,0f],"
                        + "Attributes:[{Name:\"generic.max_health\",Base:200}],Health:%s}", mk.x, mk.y, mk.z + 2.4, rr == 0 ? "200f" : "2.0f"));
                serverRun(mc, srv -> dev.bgblades.combat.MkStrikeSystem.resetCooldown(srv.getPlayerList().getPlayers().get(0)));
                ClientMkStrike.resetCooldown();
                camAt(mc, mk.add(5.5, 2.2, 3.4), mk.add(0, 1.2, 3.4));
            });
            at(t + 16, () -> KeyMapping.click(KeybindManager.ABILITY_1.getKey()));
            for (int k = 1; k <= 72; k++) {
                final int kk = k;
                boolean pic = rr == 0 && (k <= 30 || k % 2 == 0);
                at(t + 16 + k, () -> {
                    serverRun(mc, srv -> {
                        var sp = srv.getPlayerList().getPlayers().get(0);
                        StringBuilder b = new StringBuilder();
                        for (var h : sp.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, sp.getBoundingBox().inflate(20)))
                            b.append(String.format(java.util.Locale.ROOT, " husk=[%.2f,%.2f,%.2f yaw=%.0f hp=%.1f alive=%s]", h.getX(), h.getY(), h.getZ(), h.getYRot(), h.getHealth(), h.isAlive()));
                        BGBlades.LOGGER.info("[autotest] {} t{} server: busy={} player=[{},{},{} yaw={}]{}", tag, kk, dev.bgblades.combat.MkStrikeSystem.isBusy(sp),
                                String.format(java.util.Locale.ROOT, "%.2f", sp.getX()), String.format(java.util.Locale.ROOT, "%.2f", sp.getY()),
                                String.format(java.util.Locale.ROOT, "%.2f", sp.getZ()), String.format(java.util.Locale.ROOT, "%.0f", sp.getYRot()), b);
                    });
                    if (kk % 4 == 0) logLocal(mc, tag + " t" + kk + " phase=" + ClientMkStrike.phaseOf(mc.player) + " cd=" + ClientMkStrike.cooldownLeft());
                    if (pic) shot(mc, tag + "_t" + kk);
                });
            }
            t += 16 + 80;
        }
        at(t, () -> mc.player.connection.sendCommand("kill @e[type=minecraft:husk]"));
        t += 4;
        // running with the kama, then back to normal (the kama go back on the back)
        at(t, () -> {
            camReset(mc);
            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            mc.player.connection.sendCommand("kill @e[type=minecraft:vindicator]");
        });
        at(t + 2, () -> {
            mc.options.keyUp.setDown(true);
            mc.options.keySprint.setDown(true);
        });
        for (int k : new int[]{14, 16, 18}) {
            final int kk = k;
            at(t + k, () -> shot(mc, "mk_run_t" + kk));
        }
        at(t + 22, () -> {
            mc.options.keyUp.setDown(false);
            mc.options.keySprint.setDown(false);
        });
        at(t + 40, () -> KeyMapping.click(KeybindManager.TRANSFORM.getKey()));
        for (int k : new int[]{4, 10, 14, 20, 30}) {
            final int kk = k;
            at(t + 40 + k, () -> shot(mc, "mk_sheathe_t" + kk));
        }
        t += 80;
        at(t, () -> {
            BGBlades.LOGGER.info("[autotest] done, closing");
            mc.stop();
        });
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

    private void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "bg_" + name + ".png", mc.getMainRenderTarget(), msg -> {});
    }
}
