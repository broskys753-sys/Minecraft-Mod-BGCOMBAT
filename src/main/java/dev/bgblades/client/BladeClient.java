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

/** Who is in his fighting stance (key V) on this client, and since when; runs his effects from it. */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class BladeClient {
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
            boolean nul = ClientCharacters.of(e) == dev.bgblades.combat.CharacterType.NULL;
            if (nul && !on) AnimationSystem.stopAction(e);
            else AnimationSystem.playAction(e, nul ? CombatAction.NULL_TRANSFORM : on ? CombatAction.SR_TRANSFORM : CombatAction.SR_SHEATHE);
        }
    }

    /** Ticks since this entity transformed (on) or went back (off), -1 if neither is known; on = which. */
    public static float age(Entity e, float partial) {
        State s = STATES.get(e.getId());
        return s == null ? -1f : (ticks - s.since) + partial;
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
            if (ClientCharacters.isSeiran(e)) dev.bgblades.client.fx.SeiranFx.tickFx(level, e, s.on, (int) t);
            if (!s.on && t > CombatConfig.get().srSheatheTicks + 2) it.remove();
        }
    }

    public static void clear() {
        STATES.clear();
    }
}
