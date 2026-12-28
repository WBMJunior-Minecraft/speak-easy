package io.github.wbmjunior.speakeasy.server;

import io.github.wbmjunior.speakeasy.SpeakEasy;
import io.github.wbmjunior.speakeasy.core.chat.ChannelBook;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.MessageArgument;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.ChatType;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.OutgoingChatMessage;
import net.minecraft.network.chat.PlayerChatMessage;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;

/**
 * Decides where a player's chat goes. Plain chat goes to everyone, or to the channel the player
 * is talking in. Messages are always passed along whole and signed; one that breaks the server's
 * rules (too fast, or a blocked word) isn't sent at all.
 */
public final class ChatRouter {
    public static final ResourceKey<ChatType> CHANNEL = ResourceKey.create(Registries.CHAT_TYPE, SpeakEasy.id("channel"));

    private ChatRouter() {}

    /**
     * Called for plain chat before vanilla sends it to everyone.
     *
     * @return true when Speak Easy handled the message and vanilla should not send it
     */
    public static boolean onPlainChat(ServerPlayer player, PlayerChatMessage message) {
        SpeakEasyServer s = SpeakEasyServer.get(player.level().getServer());
        Optional<ChannelBook.Channel> focus = s.focusOf(player.getUUID());
        String text = message.signedContent();
        if (!check(s, player, text)) return true;
        if (focus.isEmpty()) {
            s.remember(player, "chat", text);
            return false;
        }
        sendToChannel(s, player, focus.get(), message);
        return true;
    }

    /**
     * For chat sent through a command (/msg, /me, /teammsg, /ch say...): whether the rate limit or
     * word filter stops it. Only players are checked; the console and command blocks aren't.
     */
    public static boolean stopsCommandMessage(CommandContext<CommandSourceStack> context, String argument) {
        ServerPlayer player = context.getSource().getPlayer();
        if (player == null) return false;
        String text;
        try {
            text = context.getArgument(argument, MessageArgument.Message.class).text();
        } catch (IllegalArgumentException e) {
            return false;
        }
        return !check(SpeakEasyServer.get(player.level().getServer()), player, text);
    }

    /** Applies the rate limit and word filter, telling the player why when a message is stopped. */
    public static boolean check(SpeakEasyServer s, ServerPlayer player, String text) {
        if (!s.chatAllowed(player)) {
            int wait = Math.max(1, s.chatWait(player));
            player.sendSystemMessage(Msg.t("speakeasy.chat.too_fast", wait).withStyle(ChatFormatting.RED));
            return false;
        }
        if (s.settings().wordFilter() && !s.isStaff(player)) {
            Optional<String> hit = s.filter().check(text);
            if (hit.isPresent()) {
                player.sendSystemMessage(Msg.t("speakeasy.chat.blocked").withStyle(ChatFormatting.RED));
                s.log().write("Blocked from " + player.getPlainTextName() + " (" + player.getUUID() + ") for \"" + hit.get() + "\": " + text);
                return false;
            }
        }
        return true;
    }

    /** The channel's name as shown in chat: [#name], clickable to talk there. */
    public static MutableComponent tag(String channel) {
        return Component.literal("[#" + channel + "]").withStyle(Style.EMPTY
                .withColor(ChatFormatting.AQUA)
                .withHoverEvent(new HoverEvent.ShowText(Msg.t("speakeasy.channel.tag_hover", channel)))
                .withClickEvent(new ClickEvent.SuggestCommand("/ch say " + channel + " ")));
    }

    /** Sends a signed message to everyone in a channel who is online. */
    public static void sendToChannel(SpeakEasyServer s, ServerPlayer sender, ChannelBook.Channel channel, PlayerChatMessage message) {
        ChatType.Bound type = ChatType.bind(CHANNEL, sender).withTargetName(tag(channel.name()));
        if (OtherMods.stopsChat(message, sender, type)) return;
        OutgoingChatMessage tracked = OutgoingChatMessage.create(message);
        PlayerList players = s.server().getPlayerList();
        List<ServerPlayer> receivers = new ArrayList<>();
        for (UUID id : channel.members()) {
            ServerPlayer p = players.getPlayer(id);
            if (p != null) receivers.add(p);
        }
        boolean fullyFiltered = false;
        for (ServerPlayer p : receivers) {
            boolean filtered = sender.shouldFilterMessageTo(p);
            p.sendChatMessage(tracked, filtered, type);
            fullyFiltered |= filtered && message.isFullyFiltered();
        }
        if (fullyFiltered) sender.sendSystemMessage(PlayerList.CHAT_FILTERED_FULL);
        s.server().logChatMessage(message.decoratedContent(), type, message.hasSignature() ? null : "Not Secure");
        s.remember(sender, "#" + channel.name(), message.signedContent());
    }
}
