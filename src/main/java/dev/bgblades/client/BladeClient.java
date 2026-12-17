package dev.bgblades.client;

import dev.bgblades.BGBlades;
import dev.bgblades.client.animation.AnimationSystem;
import dev.bgblades.client.fx.BladeFx;
import dev.bgblades.combat.CombatAction;
import dev.bgblades.config.CombatConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * Who is transformed (the blade demon) on this client, and since when: the blades and horns grow out during the
 * transformation and sink back in when it ends (BladeRenderer draws them from this), with the effects of the
 * transformation at the right moments of its animation (bl_transform).
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class BladeClient {
    /** Ticks into bl_transform when the blades burst out of the forearms, and when the horns tear out. */
    public static final int T_BLADES = 11, T_HORNS = 17, T_BURST = 19;
    /** Ticks the blades take to slide out, the horns to grow. */
    public static final int GROW_BLADES = 4, GROW_HORNS = 5;
    /** bl_retract: the blades slide back into the forearms over [5, 14], the horns sink back over [13, 20]. */
    public static final int R_BLADES_FROM = 5, R_BLADES_TO = 14, R_HORNS_FROM = 13, R_HORNS_TO = 20;

    private static final class State {
        boolean on;
        long since;
        boolean animated;

        State(boolean on, long since, boolean animated) {
            this.on = on;
            this.since = since;
            this.animated = animated;
        }
    }

    private static final Map<Integer, State> STATES = new HashMap<>();
    private static long ticks;

    private BladeClient() {}

    public static long ticks() {
        return ticks;
    }

    /** The local player pressed V. */
    public static void onLocalTransform(Player player, boolean on) {
        STATES.put(player.getId(), new State(on, ticks, true));
    }

    /** Another player transformed or went back (flags from the server); known = it was tracked before. */
    public static void onRemoteTransform(int entityId, boolean on, boolean known) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && mc.player.getId() == entityId) return; // ours is handled on the key press
        if (!known) {
            // just came into view: already transformed (or not), no animation
            if (on) STATES.put(entityId, new State(true, ticks - 1000, false));
            else STATES.remove(entityId);
            return;
        }
        STATES.put(entityId, new State(on, ticks, true));
        if (mc.level != null && mc.level.getEntity(entityId) instanceof LivingEntity e) {
            AnimationSystem.playAction(e, on ? CombatAction.TRANSFORM : CombatAction.RETRACT);
        }
    }

    /** Ticks since this entity transformed (on) or went back (off), -1 if neither is known; on = which. */
    public static float age(Entity e, float partial) {
        State s = STATES.get(e.getId());
        return s == null ? -1f : (ticks - s.since) + partial;
    }

    public static boolean stateOn(Entity e) {
        State s = STATES.get(e.getId());
        return s != null && s.on;
    }

    /** Was the change seen happening (an animation), or was it already so when it came into view? */
    public static boolean animated(Entity e) {
        State s = STATES.get(e.getId());
        return s != null && s.animated;
    }

    public static boolean isTransformed(Entity e) {
        State s = STATES.get(e.getId());
        return s != null && s.on;
    }

    /** How far the blades are out (0..1) at this frame. */
    public static float blades(Entity e, float partial) {
        return extent(e, partial, T_BLADES, GROW_BLADES, R_BLADES_FROM, R_BLADES_TO);
    }

    /** How far the horns are out (0..1) at this frame. */
    public static float horns(Entity e, float partial) {
        return extent(e, partial, T_HORNS, GROW_HORNS, R_HORNS_FROM, R_HORNS_TO);
    }

    private static float extent(Entity e, float partial, int at, int grow, int backFrom, int backTo) {
        State s = STATES.get(e.getId());
        if (s == null) return 0f;
        float t = (ticks - s.since) + partial;
        if (s.on) return Mth.clamp((t - at) / grow, 0f, 1f);
        if (!s.animated) return 0f;
        // sinking back in, slowly at first and then sucked in
        float k = Mth.clamp((t - backFrom) / (float) (backTo - backFrom), 0f, 1f);
        return 1f - k * k * (3 - 2 * k);
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            STATES.clear();
            return;
        }
        if (mc.isPaused()) return;
        ticks++;
        Iterator<Map.Entry<Integer, State>> it = STATES.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Integer, State> en = it.next();
            State s = en.getValue();
            Entity ent = level.getEntity(en.getKey());
            if (!(ent instanceof LivingEntity e) || !e.isAlive()) {
                if (ent == null || !ent.isAlive()) it.remove();
                continue;
            }
            long t = ticks - s.since;
            if (ClientCharacters.isSeiran(e)) {
                dev.bgblades.client.fx.SeiranFx.tickFx(level, e, s.on, (int) t);
                if (!s.on && t > CombatConfig.get().srSheatheTicks + 2) it.remove();
                continue;
            }
            if (ClientCharacters.isKryos(e)) {
                CleaverRenderer.tickFx(level, e, s.on, s.animated, (int) t);
                if (!s.on && t > Math.max(CombatConfig.get().retractTicks, CombatConfig.get().krSheatheTicks) + 2) it.remove();
                continue;
            }
            if (ClientCharacters.isMalakor(e)) {
                // Malakor: his own effects (the poison), no blood bursts
                KamaRenderer.tickFx(level, e, s.on, s.animated, (int) t);
                if (!s.on && t > Math.max(CombatConfig.get().retractTicks, CombatConfig.get().mkSheatheTicks) + 2) it.remove();
                continue;
            }
            if (!s.on) {
                if (s.animated) retractFx(level, e, (int) t);
                if (t > CombatConfig.get().retractTicks + 2) it.remove();
                continue;
            }
            if (s.animated) {
                boolean local = e == mc.player;
                if (t == T_BLADES) {
                    BladeFx.bladeBurst(level, e, true);
                    BladeFx.bladeBurst(level, e, false);
                    if (local) dev.bgblades.client.fx.BloodScreen.splash(1.0f);
                } else if (t == T_HORNS) {
                    BladeFx.hornBurst(level, e);
                    if (local) dev.bgblades.client.fx.BloodScreen.splash(0.7f);
                } else if (t == T_BURST) {
                    BladeFx.transformBurst(level, e);
                } else if (t > T_BLADES && t < T_BLADES + 24) {
                    // blood pouring out of the torn forearms and down the fresh blades, onto the ground
                    boolean right = level.random.nextBoolean();
                    Vec3 tip = BladeRenderer.bladeTip(e, right);
                    if (tip != null) BladeFx.bleed(level, tip, t < T_BLADES + 10 ? 3 : 1);
                    Vec3 elbow = ClientFxJoints.joint(e, right ? "Hand_R" : "Hand_L");
                    if (elbow != null && t % 2 == 0) BladeFx.spray(level, elbow, BladeFx.sphere(level.random, 1.0).normalize(), 3, 0.12);
                }
            }
            if (t > T_BLADES + 20 && level.random.nextInt(30) == 0) {
                Vec3 tip = BladeRenderer.bladeTip(e, level.random.nextBoolean());
                if (tip != null) BladeFx.drip(level, tip);
            }
        }
    }

    /** The blades and horns sinking back in: blood squeezed out of the forearms and the forehead. */
    private static void retractFx(ClientLevel level, LivingEntity e, int t) {
        if (t >= R_BLADES_FROM && t <= R_BLADES_TO) {
            for (boolean right : new boolean[]{true, false}) {
                Vec3 elbow = ClientFxJoints.joint(e, right ? "Hand_R" : "Hand_L");
                Vec3 hand = ClientFxJoints.joint(e, right ? "Tool_R" : "Tool_L");
                if (elbow == null || hand == null) continue;
                Vec3 p = elbow.add(hand.subtract(elbow).scale(level.random.nextDouble()));
                BladeFx.bleed(level, p, 2);
            }
            if (t == R_BLADES_FROM) BladeFx.sheatheSound(level, e, false);
        }
        if (t >= R_HORNS_FROM && t <= R_HORNS_TO && t % 2 == 1) {
            Vec3 head = ClientFxJoints.joint(e, "Head");
            if (head != null) BladeFx.bleed(level, head.add(0, 0.42, 0), 2);
            if (t == R_HORNS_FROM) BladeFx.sheatheSound(level, e, true);
        }
    }

    public static void clear() {
        STATES.clear();
    }
}
