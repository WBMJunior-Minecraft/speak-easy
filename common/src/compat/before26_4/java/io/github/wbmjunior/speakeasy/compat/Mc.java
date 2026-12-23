package io.github.wbmjunior.speakeasy.compat;

import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import java.util.concurrent.CompletableFuture;
import java.util.function.Predicate;
import java.util.stream.Stream;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.Entity;

/** Server-side game calls whose names changed between 26.x versions. This copy is for 26.1 to 26.3. */
public final class Mc {
    private Mc() {}

    public static ArgumentType<String> word() { return StringArgumentType.word(); }

    public static ArgumentType<String> greedy() { return StringArgumentType.greedyString(); }

    public static String string(CommandContext<?> c, String name) { return StringArgumentType.getString(c, name); }

    /** The lowest vanilla staff level; commands check the configured staff level themselves. */
    public static Predicate<CommandSourceStack> moderators() {
        return Commands.hasPermission(Commands.LEVEL_MODERATORS);
    }

    /** Suggestions that only the server can work out, given who is typing (null for the console). */
    public interface ServerSuggester {
        CompletableFuture<Suggestions> suggest(MinecraftServer server, Entity who, SuggestionsBuilder b);
    }

    // Before 26.4 the client asks the server for any suggestions it doesn't know how to make itself.
    public static SuggestionProvider<CommandSourceStack> serverOnly(ServerSuggester s) {
        return (ctx, b) -> s.suggest(ctx.getSource().getServer(), ctx.getSource().getEntity(), b);
    }

    public static CompletableFuture<Suggestions> suggest(Iterable<String> names, SuggestionsBuilder b) {
        return SharedSuggestionProvider.suggest(names, b);
    }

    public static CompletableFuture<Suggestions> suggest(Stream<String> names, SuggestionsBuilder b) {
        return SharedSuggestionProvider.suggest(names, b);
    }
}
