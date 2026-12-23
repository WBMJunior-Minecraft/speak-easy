package io.github.wbmjunior.speakeasy.compat;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Predicate;
import java.util.stream.Stream;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.players.GameProfileCache;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

/** Server-side game calls whose names or shapes differ from 26.x. This copy is for 1.21.1. */
public final class Mc {
    private Mc() {}

    public static ArgumentType<String> word() { return StringArgumentType.word(); }

    public static ArgumentType<String> greedy() { return StringArgumentType.greedyString(); }

    public static String string(CommandContext<?> c, String name) { return StringArgumentType.getString(c, name); }

    /** The lowest vanilla staff level; commands check the configured staff level themselves. */
    public static Predicate<CommandSourceStack> moderators() {
        return source -> source.hasPermission(Commands.LEVEL_MODERATORS);
    }

    /** Suggestions that only the server can work out, given who is typing (null for the console). */
    public interface ServerSuggester {
        CompletableFuture<Suggestions> suggest(MinecraftServer server, Entity who, SuggestionsBuilder b);
    }

    // The client asks the server for any suggestions it doesn't know how to make itself.
    public static SuggestionProvider<CommandSourceStack> serverOnly(ServerSuggester s) {
        return (ctx, b) -> s.suggest(ctx.getSource().getServer(), ctx.getSource().getEntity(), b);
    }

    public static CompletableFuture<Suggestions> suggest(Iterable<String> names, SuggestionsBuilder b) {
        return SharedSuggestionProvider.suggest(names, b);
    }

    public static CompletableFuture<Suggestions> suggest(Stream<String> names, SuggestionsBuilder b) {
        return SharedSuggestionProvider.suggest(names, b);
    }

    /** The player's name without colors or team tags. */
    public static String name(Player player) { return player.getGameProfile().getName(); }

    /** The last known name of a player who may be offline. */
    public static Optional<String> knownName(MinecraftServer server, UUID id) {
        GameProfileCache cache = server.getProfileCache();
        return cache == null ? Optional.empty() : cache.get(id).map(GameProfile::getName);
    }

    public static HoverEvent showText(Component text) { return new HoverEvent(HoverEvent.Action.SHOW_TEXT, text); }

    public static ClickEvent runCommand(String command) { return new ClickEvent(ClickEvent.Action.RUN_COMMAND, command); }

    public static ClickEvent suggestCommand(String command) { return new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, command); }
}
