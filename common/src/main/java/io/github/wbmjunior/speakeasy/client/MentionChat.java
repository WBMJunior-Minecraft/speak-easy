package io.github.wbmjunior.speakeasy.client;

import io.github.wbmjunior.speakeasy.core.chat.Mentions;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.multiplayer.chat.GuiMessageTag;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.contents.PlainTextContents;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.sounds.SoundEvents;
import org.jspecify.annotations.Nullable;

/**
 * {@code @name} mentions in chat: names of players who are online get colored, and a message
 * that mentions you is marked with a gold bar and plays a ping. Like emoji, this only changes
 * how the message looks on this screen.
 */
public final class MentionChat {
    private MentionChat() {}

    /** Gold, for the bar beside a message that mentions you. */
    private static final int MENTION_COLOR = 0xFFFFAA00;
    private static final GuiMessageTag TAG = new GuiMessageTag(MENTION_COLOR, null,
            Component.translatable("speakeasy.client.mentions_you"), "Mention");

    /** Set by {@link #decorate} for the message being added, read by {@link #tag}. */
    private static boolean lastMentionsMe;
    private static long lastPing;
    private static int mentionsSeen;

    /** How many messages have mentioned you since the game started; for tests. */
    public static int mentionsSeen() {
        return mentionsSeen;
    }

    /** The players online now, as the server lists them. */
    public static List<PlayerInfo> online() {
        ClientPacketListener conn = Minecraft.getInstance().getConnection();
        return conn == null ? List.of() : List.copyOf(conn.getOnlinePlayers());
    }

    public static String myName() {
        return Minecraft.getInstance().getUser().getName();
    }

    /** The message with mentions colored; plays the ping when it mentions you. */
    public static Component decorate(Component message) {
        lastMentionsMe = false;
        String plain = message.getString();
        if (plain.indexOf('@') < 0) return message;
        String me = myName();
        Set<String> online = new HashSet<>();
        for (PlayerInfo info : online()) online.add(info.getProfile().name().toLowerCase(Locale.ROOT));
        online.add(me.toLowerCase(Locale.ROOT));
        boolean any = false;
        for (Mentions.Span s : Mentions.find(plain)) {
            if (online.contains(s.name().toLowerCase(Locale.ROOT))) {
                any = true;
                break;
            }
        }
        if (!any) return message;
        // Your own message mentioning yourself, or someone else, shouldn't ping you.
        boolean mine = plain.contains("<" + me + ">");
        lastMentionsMe = !mine && Mentions.mentions(plain, me);
        if (lastMentionsMe) {
            mentionsSeen++;
            ping();
        }
        return walk(message, online, me, 0);
    }

    /** The tag for the message just decorated: the gold mention bar, or the one it came with. */
    public static @Nullable GuiMessageTag tag(@Nullable GuiMessageTag original) {
        if (!lastMentionsMe) return original;
        lastMentionsMe = false;
        return TAG;
    }

    private static void ping() {
        long now = System.currentTimeMillis();
        if (now - lastPing < 1000) return;
        lastPing = now;
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_BELL, 1.4F, 0.7F));
    }

    private static Component walk(Component c, Set<String> online, String me, int depth) {
        if (depth > 32) return c;
        MutableComponent out;
        Style style = c.getStyle();
        if (c.getContents() instanceof PlainTextContents.LiteralContents lit) {
            out = Component.empty().withStyle(style);
            appendText(out, lit.text(), online, me);
        } else if (c.getContents() instanceof TranslatableContents tc && tc.getArgs().length > 0) {
            Object[] args = tc.getArgs().clone();
            for (int i = 0; i < args.length; i++) {
                if (args[i] instanceof Component a) args[i] = walk(a, online, me, depth + 1);
                else if (args[i] instanceof String s && s.indexOf('@') >= 0) {
                    MutableComponent m = Component.empty();
                    appendText(m, s, online, me);
                    args[i] = m;
                }
            }
            out = Component.translatableWithFallback(tc.getKey(), tc.getFallback(), args).withStyle(style);
        } else {
            out = c.plainCopy().withStyle(style);
        }
        for (Component sib : c.getSiblings()) out.append(walk(sib, online, me, depth + 1));
        return out;
    }

    private static void appendText(MutableComponent into, String text, Set<String> online, String me) {
        int at = 0;
        for (Mentions.Span s : Mentions.find(text)) {
            if (!online.contains(s.name().toLowerCase(Locale.ROOT))) continue;
            if (s.start() > at) into.append(Component.literal(text.substring(at, s.start())));
            boolean isMe = s.name().equalsIgnoreCase(me);
            into.append(Component.literal(text.substring(s.start(), s.end()))
                    .withStyle(isMe ? Style.EMPTY.withColor(ChatFormatting.GOLD).withBold(true) : Style.EMPTY.withColor(ChatFormatting.AQUA)));
            at = s.end();
        }
        if (at < text.length()) into.append(Component.literal(text.substring(at)));
    }
}
