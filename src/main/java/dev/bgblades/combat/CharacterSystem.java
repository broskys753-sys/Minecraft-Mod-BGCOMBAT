package dev.bgblades.combat;

import com.mojang.brigadier.arguments.StringArgumentType;
import dev.bgblades.BGBlades;
import dev.bgblades.combat.state.CombatState;
import dev.bgblades.combat.state.CombatStateType;
import dev.bgblades.combat.state.CombatStates;
import dev.bgblades.config.CombatConfig;
import dev.bgblades.network.NetworkManager;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Which character each player plays, on the server: kept in the player's saved data (it survives relogs and
 * deaths), told to the player and to everybody who sees it. Changed with the wheel (V) or /bgblades character.
 * 0.85: there is no transformation any more: a character always fights, Default (the player of Minecraft) never does.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID)
public final class CharacterSystem {
    private static final String KEY = "bgblades_character";

    /** 0.91: when each player last hit or was hit by somebody, and last had the ultimate running (game time): for
     *  characterLockTicks from then he keeps his character. In a fight he may still become Default, after an ultimate not. */
    private static final Map<UUID, Long> FOUGHT = new HashMap<>(), ULTIMATE = new HashMap<>();

    private CharacterSystem() {}

    /** a has gone for v (a parried blow counts too). */
    static void fought(Entity a, Entity v) {
        if (!(a instanceof LivingEntity) || !(v instanceof LivingEntity) || a == v || v instanceof ArmorStand || v.level().isClientSide) return;
        long now = v.level().getGameTime();
        if (a instanceof ServerPlayer) FOUGHT.put(a.getUUID(), now);
        if (v instanceof ServerPlayer) FOUGHT.put(v.getUUID(), now);
    }

    static void inUltimate(ServerPlayer p) {
        ULTIMATE.put(p.getUUID(), p.level().getGameTime());
    }

    /** Ticks still to wait before he can change character. */
    private static long wait(Map<UUID, Long> since, ServerPlayer p) {
        Long t = since.get(p.getUUID());
        return t == null ? 0 : Math.max(0, t + CombatConfig.get().characterLockTicks - p.level().getGameTime());
    }

    /** The automatic test: as if he had not fought at all. */
    public static void calm(ServerPlayer p) {
        FOUGHT.remove(p.getUUID());
        ULTIMATE.remove(p.getUUID());
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST, receiveCanceled = true)
    public static void onAttack(LivingAttackEvent event) {
        fought(event.getSource().getEntity(), event.getEntity());
    }

    @SubscribeEvent
    public static void onStop(ServerStoppedEvent event) {
        FOUGHT.clear();
        ULTIMATE.clear();
    }

    private static boolean refuse(ServerPlayer player, CharacterType stays, Component why) {
        player.displayClientMessage(why, true);
        NetworkManager.sendCharacterTo(player, player, stays);
        return false;
    }

    public static CharacterType of(Entity e) {
        if (!(e instanceof LivingEntity le)) return CharacterType.DEFAULT;
        CombatState s = CombatStates.getOrNull(le);
        return s == null ? CharacterType.DEFAULT : s.character;
    }

    /** Asks to play this character: refused in the middle of a move, of the ultimate, while stunned, and (0.91) for a while
     *  after a fight (not to become Default) or an ultimate. */
    public static boolean select(ServerPlayer player, CharacterType c) {
        CombatState s = CombatStates.get(player);
        if (c == s.character && s.combatMode == c.fights()) return true;
        if (SrUltimateSystem.isActive(player) || SrUltimateSystem.busyWithMove(player) || s.type().isIncapacitated() || !player.isAlive() || player.isSpectator()) {
            return refuse(player, s.character, Component.translatable("message.bgblades.character_ultimate"));
        }
        long ult = wait(ULTIMATE, player), fight = c.fights() ? wait(FOUGHT, player) : 0;
        if (ult > 0 || fight > 0) return refuse(player, s.character, Component.translatable(ult >= fight ? "message.bgblades.character_after_ultimate"
                : "message.bgblades.character_fight", (Math.max(ult, fight) + 19) / 20));
        s.blockHeld = false;
        s.bufferedM1 = false;
        s.setType(CombatStateType.IDLE, -1);
        s.character = c;
        SrUltimateSystem.changed(player, c);
        CombatSystem.setCombatMode(player, c.fights());
        player.getPersistentData().putString(KEY, c.name());
        NetworkManager.sendCharacter(player, c, true);
        player.displayClientMessage(Component.translatable("message.bgblades.character", c.displayName), true);
        return true;
    }

    private static CharacterType saved(Player p) {
        CharacterType c = CharacterType.byName(p.getPersistentData().getString(KEY));
        return c == null ? CharacterType.DEFAULT : c;
    }

    /** What he was, without its first animation. */
    private static void restore(ServerPlayer p) {
        CombatState s = CombatStates.get(p);
        s.character = saved(p);
        s.combatMode = s.character.fights();
        s.flagsDirty = true;
        s.selfDirty = true;
        NetworkManager.sendCharacter(p, s.character, false);
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) {
            restore(p);
        }
    }

    /** Respawned or back from the End: the saved data is copied over, the character too. */
    @SubscribeEvent
    public static void onClone(PlayerEvent.Clone event) {
        String c = event.getOriginal().getPersistentData().getString(KEY);
        if (!c.isEmpty()) event.getEntity().getPersistentData().putString(KEY, c);
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) {
            restore(p);
        }
    }

    @SubscribeEvent
    public static void onDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) restore(p);
    }

    @SubscribeEvent
    public static void onStartTracking(PlayerEvent.StartTracking event) {
        if (event.getTarget() instanceof Player target && event.getEntity() instanceof ServerPlayer viewer) {
            NetworkManager.sendCharacterTo(viewer, target, of(target));
        }
    }

    @SubscribeEvent
    public static void onCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("bgblades")
                // (to try it out: fills the bar of the ultimate)
                .then(Commands.literal("ultimate").requires(src -> src.hasPermission(2))
                        .then(Commands.argument("percent", com.mojang.brigadier.arguments.FloatArgumentType.floatArg(0, 100))
                                .executes(ctx -> {
                                    SrUltimateSystem.setCharge(ctx.getSource().getPlayerOrException(), com.mojang.brigadier.arguments.FloatArgumentType.getFloat(ctx, "percent"));
                                    return 1;
                                })))
                .then(Commands.literal("character")
                        .then(Commands.argument("name", StringArgumentType.word())
                                .suggests((ctx, b) -> SharedSuggestionProvider.suggest(
                                        Arrays.stream(CharacterType.values()).map(c -> c.name().toLowerCase(java.util.Locale.ROOT)), b))
                                .executes(ctx -> {
                                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                                    CharacterType c = CharacterType.byName(StringArgumentType.getString(ctx, "name"));
                                    if (c == null) {
                                        ctx.getSource().sendFailure(Component.translatable("message.bgblades.character_unknown"));
                                        return 0;
                                    }
                                    return select(p, c) ? 1 : 0;
                                }))));
    }
}
