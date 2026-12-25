package dev.bgblades.client;

import dev.bgblades.BGBlades;
import dev.bgblades.client.animation.AnimationSystem;
import dev.bgblades.client.fx.BladeFx;
import dev.bgblades.combat.CharacterType;
import dev.bgblades.combat.CombatAction;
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

/** Who plays a character of the mod on this client, and since when; plays its first animation and runs its effects. */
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

    /** Another player is this character from now on. */
    static void onCharacter(int entityId, CharacterType c, boolean intro) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null && mc.level.getEntity(entityId) instanceof LivingEntity e) show(e, c, intro);
        else if (c.fights()) STATES.put(entityId, new State(true, ticks - 1000, false));
        else STATES.remove(entityId);
    }

    /** He is this character now; intro = he has just become it: its first animation (0.85: what was the transformation). */
    static void show(LivingEntity e, CharacterType c, boolean intro) {
        if (!c.fights()) {
            if (STATES.remove(e.getId()) != null && intro) AnimationSystem.stopAction(e);
            return;
        }
        STATES.put(e.getId(), new State(true, intro ? ticks : ticks - 1000, intro));
        if (intro && intro(c) != null) AnimationSystem.playAction(e, intro(c));
    }

    /** null = none yet (Igris). */
    static CombatAction intro(CharacterType c) {
        if (!c.moves()) return null;
        return c == CharacterType.NULL ? CombatAction.NULL_TRANSFORM : CombatAction.SR_TRANSFORM;
    }

    /** Another player fights or not (flags from the server). */
    public static void onRemoteTransform(int entityId, boolean on) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && mc.player.getId() == entityId) return;
        if (!on) STATES.remove(entityId);
        else STATES.computeIfAbsent(entityId, k -> new State(true, ticks - 1000, false));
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
        }
    }

    public static void clear() {
        STATES.clear();
    }
}
