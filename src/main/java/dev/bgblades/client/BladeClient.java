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

    public static boolean isTransformed(Entity e) {
        State s = STATES.get(e.getId());
        return s != null && s.on;
    }

    /** How far the blades are out (0..1) at this frame. */
    public static float blades(Entity e, float partial) {
        return extent(e, partial, T_BLADES, GROW_BLADES);
    }

    /** How far the horns are out (0..1) at this frame. */
    public static float horns(Entity e, float partial) {
        return extent(e, partial, T_HORNS, GROW_HORNS);
    }

    private static float extent(Entity e, float partial, int at, int grow) {
        State s = STATES.get(e.getId());
        if (s == null) return 0f;
        float t = (ticks - s.since) + partial;
        if (s.on) return Mth.clamp((t - at) / grow, 0f, 1f);
        int back = Math.max(2, CombatConfig.get().retractTicks);
        return 1f - Mth.clamp(t / back, 0f, 1f);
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
            if (!s.on) {
                if (t > CombatConfig.get().retractTicks + 2) it.remove();
                continue;
            }
            if (s.animated) {
                if (t == T_BLADES) {
                    BladeFx.bladeBurst(level, e, true);
                    BladeFx.bladeBurst(level, e, false);
                } else if (t == T_HORNS) {
                    BladeFx.hornBurst(level, e);
                } else if (t == T_BURST) {
                    BladeFx.transformBurst(level, e);
                } else if (t > T_BLADES && t < T_BLADES + 14 && t % 2 == 0) {
                    // blood still running down the fresh blades
                    Vec3 tip = BladeRenderer.bladeTip(e, level.random.nextBoolean());
                    if (tip != null) BladeFx.bleed(level, tip, 1);
                }
            }
            if (t > T_BLADES + 20 && level.random.nextInt(30) == 0) {
                Vec3 tip = BladeRenderer.bladeTip(e, level.random.nextBoolean());
                if (tip != null) BladeFx.drip(level, tip);
            }
        }
    }

    public static void clear() {
        STATES.clear();
    }
}
