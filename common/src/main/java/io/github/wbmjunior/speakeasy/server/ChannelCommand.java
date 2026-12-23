package io.github.wbmjunior.speakeasy.server;

import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.arguments.StringArgument;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.mojang.brigadier.tree.LiteralCommandNode;
import io.github.wbmjunior.speakeasy.core.chat.ChannelBook;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.commands.suggestions.SuggestionProviders;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.MessageArgument;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.server.level.ServerPlayer;

/**
 * /channel (also /ch): make, join and talk in chat channels.
 * <pre>
 * /ch                       your channels, and where your chat goes
 * /ch list                  channels you can join
 * /ch create NAME [invite]  make a channel (invite = invite-only)
 * /ch join NAME             join a channel
 * /ch leave NAME            leave a channel
 * /ch talk NAME|all         send your plain chat to a channel, or to everyone again
 * /ch say NAME MESSAGE      send one message to a channel
 * /ch invite NAME PLAYER    invite someone (owner or staff)
 * /ch kick NAME PLAYER      remove someone (owner or staff)
 * /ch members NAME          who is in a channel
 * /ch delete NAME           close a channel (owner or staff)
 * </pre>
 */
public final class ChannelCommand {
    private ChannelCommand() {}

    private static SpeakEasyServer s(CommandSourceStack source) {
        return SpeakEasyServer.get(source.getServer());
    }

    // Minecraft 26.4 only sends the client suggestion types it knows; serverOnly() makes the
    // client ask the server, which runs these.

    private static UUID who(CommandContext<? extends SuggestionContext> ctx) {
        return ctx.getSource().entity() instanceof ServerPlayer p ? p.getUUID() : null;
    }

    /** Channels the player is in. */
    private static final SuggestionProvider<CommandSourceStack> MINE = SuggestionProviders.serverOnly((server, ctx, b) -> {
        UUID id = who(ctx);
        if (id == null) return b.buildFuture();
        return SuggestionContext.suggest(SpeakEasyServer.get(server).book().channelsOf(id).stream().map(ChannelBook.Channel::name), b);
    });

    /** Channels the player could join. */
    private static final SuggestionProvider<CommandSourceStack> VISIBLE = SuggestionProviders.serverOnly((server, ctx, b) -> {
        SpeakEasyServer s = SpeakEasyServer.get(server);
        boolean staff = ctx.getSource().entity() instanceof ServerPlayer p && s.isStaff(p);
        UUID found = who(ctx);
        UUID id = found == null ? new UUID(0, 0) : found;
        return SuggestionContext.suggest(s.book().visibleTo(id, staff).stream()
                .filter(c -> !c.has(id)).map(ChannelBook.Channel::name), b);
    });

    private static final SuggestionProvider<CommandSourceStack> MINE_OR_ALL = SuggestionProviders.serverOnly((server, ctx, b) -> {
        UUID id = who(ctx);
        List<String> names = new ArrayList<>();
        names.add("all");
        if (id != null) for (ChannelBook.Channel c : SpeakEasyServer.get(server).book().channelsOf(id)) names.add(c.name());
        return SuggestionContext.suggest(names, b);
    });

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal("channel")
                .executes(ChannelCommand::mine)
                .then(Commands.literal("list").executes(ChannelCommand::list))
                .then(Commands.literal("create")
                        .then(Commands.argument("name", StringArgument.word())
                                .executes(c -> create(c, false))
                                .then(Commands.literal("invite").executes(c -> create(c, true)))))
                .then(Commands.literal("join")
                        .then(Commands.argument("name", StringArgument.word()).suggests(VISIBLE).executes(ChannelCommand::join)))
                .then(Commands.literal("leave")
                        .then(Commands.argument("name", StringArgument.word()).suggests(MINE).executes(ChannelCommand::leave)))
                .then(Commands.literal("talk")
                        .then(Commands.argument("name", StringArgument.word()).suggests(MINE_OR_ALL).executes(ChannelCommand::talk)))
                .then(Commands.literal("say")
                        .then(Commands.argument("name", StringArgument.word()).suggests(MINE)
                                .then(Commands.argument("message", MessageArgument.message()).executes(ChannelCommand::say))))
                .then(Commands.literal("invite")
                        .then(Commands.argument("name", StringArgument.word()).suggests(MINE)
                                .then(Commands.argument("player", EntityArgument.player()).executes(ChannelCommand::invite))))
                .then(Commands.literal("kick")
                        .then(Commands.argument("name", StringArgument.word()).suggests(MINE)
                                .then(Commands.argument("player", EntityArgument.player()).executes(ChannelCommand::kick))))
                .then(Commands.literal("members")
                        .then(Commands.argument("name", StringArgument.word()).suggests(MINE).executes(ChannelCommand::members)))
                .then(Commands.literal("delete")
                        .then(Commands.argument("name", StringArgument.word()).suggests(MINE).executes(ChannelCommand::delete)));
        LiteralCommandNode<CommandSourceStack> node = dispatcher.register(root);
        dispatcher.register(Commands.literal("ch").executes(ChannelCommand::mine).redirect(node));
    }

    private static String name(CommandContext<CommandSourceStack> c) {
        return StringArgument.getString(c, "name").toLowerCase(Locale.ROOT);
    }

    private static int fail(CommandSourceStack source, ChannelBook.Result r, String channel) {
        source.sendFailure(Msg.t("speakeasy.channel.result." + r.name().toLowerCase(Locale.ROOT), channel));
        return 0;
    }

    private static int mine(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        SpeakEasyServer s = s(c.getSource());
        List<ChannelBook.Channel> chans = s.book().channelsOf(p.getUUID());
        String focus = s.book().focusOf(p.getUUID()).map(ChannelBook.Channel::name).orElse(null);
        if (chans.isEmpty()) {
            c.getSource().sendSystemMessage(Msg.t("speakeasy.channel.none_yet"));
        } else {
            MutableComponent line = Msg.t("speakeasy.channel.yours");
            for (ChannelBook.Channel ch : chans) {
                line.append(" ").append(ChatRouter.tag(ch.name()).withStyle(ch.name().equals(focus) ? ChatFormatting.BOLD : ChatFormatting.RESET));
            }
            c.getSource().sendSystemMessage(line);
        }
        c.getSource().sendSystemMessage(focus == null
                ? Msg.t("speakeasy.channel.talking_all").withStyle(ChatFormatting.GRAY)
                : Msg.t("speakeasy.channel.talking_in", ChatRouter.tag(focus)).withStyle(ChatFormatting.GRAY));
        return chans.size();
    }

    private static int list(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        SpeakEasyServer s = s(c.getSource());
        List<ChannelBook.Channel> chans = s.book().visibleTo(p.getUUID(), s.isStaff(c.getSource()));
        if (chans.isEmpty()) {
            c.getSource().sendSystemMessage(Msg.t("speakeasy.channel.none_on_server"));
            return 0;
        }
        c.getSource().sendSystemMessage(Msg.t("speakeasy.channel.list_header", chans.size()));
        for (ChannelBook.Channel ch : chans) {
            boolean in = ch.has(p.getUUID());
            MutableComponent line = Component.literal(" ").append(ChatRouter.tag(ch.name()))
                    .append(Msg.t("speakeasy.channel.list_line", ch.size(), owner(s, ch.owner())).withStyle(ChatFormatting.GRAY));
            if (ch.inviteOnly()) line.append(Msg.t("speakeasy.channel.invite_only").withStyle(ChatFormatting.GOLD));
            if (!in) {
                line.append(" ").append(Msg.t("speakeasy.channel.join_button").withStyle(Style.EMPTY
                        .withColor(ChatFormatting.GREEN)
                        .withClickEvent(new ClickEvent.RunCommand("/ch join " + ch.name()))
                        .withHoverEvent(new HoverEvent.ShowText(Component.literal("/ch join " + ch.name())))));
            }
            c.getSource().sendSystemMessage(line);
        }
        return chans.size();
    }

    private static String owner(SpeakEasyServer s, UUID id) {
        ServerPlayer p = s.server().getPlayerList().getPlayer(id);
        if (p != null) return p.getPlainTextName();
        return s.server().services().nameToIdCache().get(id).map(n -> n.name()).orElse("?");
    }

    private static int create(CommandContext<CommandSourceStack> c, boolean invite) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        SpeakEasyServer s = s(c.getSource());
        String name = name(c);
        ChannelBook.Result r = s.book().create(p.getUUID(), name, invite, s.isStaff(c.getSource()), s.rules(), System.currentTimeMillis());
        if (!r.ok()) {
            if (r == ChannelBook.Result.LIMIT) {
                c.getSource().sendFailure(Msg.t(s.settings().channelsPerPlayer() == 0
                        ? "speakeasy.channel.result.staff_only" : "speakeasy.channel.result.limit", s.settings().channelsPerPlayer()));
                return 0;
            }
            return fail(c.getSource(), r, name);
        }
        s.log().write(p.getPlainTextName() + " made " + (invite ? "invite-only " : "") + "channel #" + name);
        c.getSource().sendSuccess(() -> Msg.t("speakeasy.channel.created", ChatRouter.tag(name)), false);
        s.sendChannels(p);
        return 1;
    }

    private static int join(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        SpeakEasyServer s = s(c.getSource());
        String name = name(c);
        ChannelBook.Result r = s.book().join(p.getUUID(), name, s.isStaff(c.getSource()), s.rules());
        if (!r.ok()) return fail(c.getSource(), r, name);
        announce(s, name, Msg.t("speakeasy.channel.joined_note", p.getDisplayName(), ChatRouter.tag(name)), p.getUUID());
        c.getSource().sendSuccess(() -> Msg.t("speakeasy.channel.joined", ChatRouter.tag(name), name), false);
        s.sendChannels(p);
        return 1;
    }

    private static int leave(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        SpeakEasyServer s = s(c.getSource());
        String name = name(c);
        ChannelBook.Result r = s.book().leave(p.getUUID(), name);
        if (!r.ok()) return fail(c.getSource(), r, name);
        announce(s, name, Msg.t("speakeasy.channel.left_note", p.getDisplayName(), ChatRouter.tag(name)), null);
        c.getSource().sendSuccess(() -> Msg.t("speakeasy.channel.left", ChatRouter.tag(name)), false);
        s.sendChannels(p);
        return 1;
    }

    private static int talk(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        SpeakEasyServer s = s(c.getSource());
        String name = name(c);
        if (name.equals("all")) {
            s.book().focus(p.getUUID(), null);
            c.getSource().sendSuccess(() -> Msg.t("speakeasy.channel.talking_all"), false);
        } else {
            ChannelBook.Result r = s.book().focus(p.getUUID(), name);
            if (!r.ok()) return fail(c.getSource(), r, name);
            c.getSource().sendSuccess(() -> Msg.t("speakeasy.channel.talking_in", ChatRouter.tag(name)), false);
        }
        s.sendChannels(p);
        return 1;
    }

    private static int say(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        SpeakEasyServer s = s(c.getSource());
        String name = name(c);
        Optional<ChannelBook.Channel> ch = s.book().get(name);
        if (ch.isEmpty()) return fail(c.getSource(), ChannelBook.Result.NO_SUCH_CHANNEL, name);
        if (!ch.get().has(p.getUUID())) return fail(c.getSource(), ChannelBook.Result.NOT_IN, name);
        // The rate limit and word filter are applied as the message is resolved (MessageArgumentMixin).
        MessageArgument.resolveChatMessage(c, "message", message -> ChatRouter.sendToChannel(s, p, ch.get(), message));
        return 1;
    }

    private static int invite(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        ServerPlayer target = EntityArgument.getPlayer(c, "player");
        SpeakEasyServer s = s(c.getSource());
        String name = name(c);
        ChannelBook.Result r = s.book().invite(p.getUUID(), target.getUUID(), name, s.isStaff(c.getSource()));
        if (!r.ok()) return fail(c.getSource(), r, name);
        target.sendSystemMessage(Msg.t("speakeasy.channel.invited_you", p.getDisplayName(), ChatRouter.tag(name))
                .append(" ").append(Msg.t("speakeasy.channel.join_button").withStyle(Style.EMPTY
                        .withColor(ChatFormatting.GREEN)
                        .withClickEvent(new ClickEvent.RunCommand("/ch join " + name)))));
        c.getSource().sendSuccess(() -> Msg.t("speakeasy.channel.invited", target.getDisplayName(), ChatRouter.tag(name)), false);
        return 1;
    }

    private static int kick(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        ServerPlayer target = EntityArgument.getPlayer(c, "player");
        SpeakEasyServer s = s(c.getSource());
        String name = name(c);
        ChannelBook.Result r = s.book().kick(p.getUUID(), target.getUUID(), name, s.isStaff(c.getSource()));
        if (!r.ok()) return fail(c.getSource(), r, name);
        s.log().write(p.getPlainTextName() + " removed " + target.getPlainTextName() + " from #" + name);
        target.sendSystemMessage(Msg.t("speakeasy.channel.kicked_you", ChatRouter.tag(name)).withStyle(ChatFormatting.GRAY));
        c.getSource().sendSuccess(() -> Msg.t("speakeasy.channel.kicked", target.getDisplayName(), ChatRouter.tag(name)), false);
        s.sendChannels(target);
        return 1;
    }

    private static int members(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        SpeakEasyServer s = s(c.getSource());
        String name = name(c);
        Optional<ChannelBook.Channel> ch = s.book().get(name);
        if (ch.isEmpty()) return fail(c.getSource(), ChannelBook.Result.NO_SUCH_CHANNEL, name);
        if (!ch.get().has(p.getUUID()) && !s.isStaff(c.getSource())) return fail(c.getSource(), ChannelBook.Result.NOT_IN, name);
        MutableComponent line = Msg.t("speakeasy.channel.members", ChatRouter.tag(name));
        boolean first = true;
        for (UUID id : ch.get().members()) {
            line.append(first ? " " : ", ");
            first = false;
            ServerPlayer m = s.server().getPlayerList().getPlayer(id);
            MutableComponent n = Component.literal(owner(s, id)).withStyle(m != null ? ChatFormatting.WHITE : ChatFormatting.DARK_GRAY);
            if (id.equals(ch.get().owner())) n.append(Msg.t("speakeasy.channel.owner_mark").withStyle(ChatFormatting.GOLD));
            line.append(n);
        }
        c.getSource().sendSystemMessage(line);
        return ch.get().size();
    }

    private static int delete(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        SpeakEasyServer s = s(c.getSource());
        String name = name(c);
        Optional<ChannelBook.Channel> ch = s.book().get(name);
        List<UUID> members = ch.map(x -> List.copyOf(x.members())).orElse(List.of());
        ChannelBook.Result r = s.book().delete(p.getUUID(), name, s.isStaff(c.getSource()));
        if (!r.ok()) return fail(c.getSource(), r, name);
        s.log().write(p.getPlainTextName() + " closed channel #" + name);
        for (UUID id : members) {
            ServerPlayer m = s.server().getPlayerList().getPlayer(id);
            if (m != null && m != p) m.sendSystemMessage(Msg.t("speakeasy.channel.closed_note", ChatRouter.tag(name)).withStyle(ChatFormatting.GRAY));
        }
        s.sendChannels(members);
        c.getSource().sendSuccess(() -> Msg.t("speakeasy.channel.closed", name), false);
        return 1;
    }

    /** A gray note to everyone online in the channel except {@code skip}. */
    private static void announce(SpeakEasyServer s, String channel, Component note, UUID skip) {
        s.book().get(channel).ifPresent(ch -> {
            for (UUID id : ch.members()) {
                if (id.equals(skip)) continue;
                ServerPlayer m = s.server().getPlayerList().getPlayer(id);
                if (m != null) m.sendSystemMessage(note.copy().withStyle(ChatFormatting.GRAY));
            }
        });
    }
}
