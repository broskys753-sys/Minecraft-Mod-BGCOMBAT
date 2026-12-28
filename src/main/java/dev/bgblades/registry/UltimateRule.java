package dev.bgblades.registry;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.GameRules;

import java.util.Locale;

/**
 * 0.198 (the user's wish): /gamerule ultimateType none | onlyHeal | normal [60..100 | infinite]. "normal" alone lasts as long as
 * the config says (ultDurationTicks, 75 s).
 */
public final class UltimateRule extends GameRules.Value<UltimateRule> {
    public enum Kind { NONE, ONLY_HEAL, NORMAL }

    public static final int MIN = 60, MAX = 100, INFINITE = -1;

    private static final SimpleCommandExceptionType WRONG = new SimpleCommandExceptionType(Component.translatable("message.bgblades.ultimate_type"));

    private Kind kind = Kind.NORMAL;
    /** How long it lasts: seconds, 0 = what the config says, INFINITE. */
    private int seconds;

    private UltimateRule(GameRules.Type<UltimateRule> type) {
        super(type);
    }

    static GameRules.Type<UltimateRule> create() {
        return new Type();
    }

    public Kind kind() { return kind; }

    public int seconds() { return seconds; }

    private boolean read(String text) {
        String[] w = text.trim().toLowerCase(Locale.ROOT).split("\\s+");
        Kind k = switch (w[0]) {
            case "none" -> Kind.NONE;
            case "onlyheal" -> Kind.ONLY_HEAL;
            case "normal" -> Kind.NORMAL;
            default -> null;
        };
        int s = 0;
        if (k == null || w.length > (k == Kind.NORMAL ? 2 : 1)) return false;
        if (w.length == 2) {
            if (w[1].equals("infinite")) s = INFINITE;
            else {
                if (!w[1].matches("\\d{1,3}")) return false;
                s = Integer.parseInt(w[1]);
                if (s < MIN || s > MAX) return false;
            }
        }
        kind = k;
        seconds = s;
        return true;
    }

    @Override
    protected void updateFromArgument(CommandContext<CommandSourceStack> ctx, String name) {
        // (the command itself catches it and tells him what can be written)
        if (!read(StringArgumentType.getString(ctx, name))) UltimateRule.<RuntimeException>refuse(WRONG.create());
    }

    @SuppressWarnings("unchecked")
    private static <E extends Throwable> void refuse(CommandSyntaxException e) throws E {
        throw (E) e;
    }

    @Override
    protected void deserialize(String text) {
        read(text);
    }

    @Override
    public String serialize() {
        return switch (kind) {
            case NONE -> "none";
            case ONLY_HEAL -> "onlyHeal";
            case NORMAL -> seconds == 0 ? "normal" : seconds == INFINITE ? "normal infinite" : "normal " + seconds;
        };
    }

    @Override
    public int getCommandResult() { return kind.ordinal(); }

    @Override
    protected UltimateRule getSelf() { return this; }

    @Override
    protected UltimateRule copy() {
        UltimateRule r = new UltimateRule(type);
        r.kind = kind;
        r.seconds = seconds;
        return r;
    }

    @Override
    public void setFrom(UltimateRule other, MinecraftServer server) {
        kind = other.kind;
        seconds = other.seconds;
        onChanged(server);
    }

    /** (A text to the end of the line for the game, with what can be written suggested while typing.) */
    private static final class Type extends GameRules.Type<UltimateRule> {
        Type() {
            super(StringArgumentType::greedyString, UltimateRule::new, (server, rule) -> { }, (visitor, key, type) -> { });
        }

        @Override
        @SuppressWarnings("unchecked")
        public RequiredArgumentBuilder<CommandSourceStack, ?> createArgument(String name) {
            return ((RequiredArgumentBuilder<CommandSourceStack, String>) super.createArgument(name)).suggests((ctx, b) ->
                    SharedSuggestionProvider.suggest(new String[]{"none", "onlyHeal", "normal", "normal 60", "normal 70", "normal 80", "normal 90", "normal 100", "normal infinite"}, b));
        }
    }
}
