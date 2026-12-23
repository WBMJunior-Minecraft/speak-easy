package io.github.wbmjunior.speakeasy.compat;

import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import java.util.concurrent.CompletableFuture;
import java.util.function.Predicate;
import java.util.stream.Stream;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.commands.suggestions.SuggestionProviders;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.Entity;

/** Server-side game calls whose names changed between 26.x versions. This copy is for 26.4 and later. */
public final class Mc {
    private Mc() {}

    public static ArgumentType<String> word() { return StringArgument.word(); }

    public static ArgumentType<String> greedy() { return StringArgument.greedyString(); }

    public static String string(CommandContext<?> c, String name) { return StringArgument.getString(c, name); }

    /** The lowest vanilla staff level; commands check the configured staff level themselves. */
    public static Predicate<CommandSourceStack> moderators() {
        return Commands.hasPermission(CommandPermissionLevels.LEVEL_MODERATORS);
    }

    /** Suggestions that only the server can work out, given who is typing (null for the console). */
    public interface ServerSuggester {
        CompletableFuture<Suggestions> suggest(MinecraftServer server, Entity who, SuggestionsBuilder b);
    }

    // Minecraft 26.4 only sends the client suggestion types it knows; serverOnly() makes the client ask the
    // server, which runs these.
    public static SuggestionProvider<CommandSourceStack> serverOnly(ServerSuggester s) {
        return SuggestionProviders.serverOnly((server, ctx, b) -> s.suggest(server, ctx.getSource().entity(), b));
    }

    public static CompletableFuture<Suggestions> suggest(Iterable<String> names, SuggestionsBuilder b) {
        return SuggestionContext.suggest(names, b);
    }

    public static CompletableFuture<Suggestions> suggest(Stream<String> names, SuggestionsBuilder b) {
        return SuggestionContext.suggest(names, b);
    }
}
