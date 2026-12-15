package io.github.wbmjunior.speakeasy.client;

import io.github.wbmjunior.speakeasy.SpeakEasy;
import io.github.wbmjunior.speakeasy.core.emoji.Emoji;
import io.github.wbmjunior.speakeasy.core.emoji.EmojiIndex;
import io.github.wbmjunior.speakeasy.core.emoji.EmojiText;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.data.AtlasIds;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.contents.PlainTextContents;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.chat.contents.objects.AtlasSprite;
import net.minecraft.resources.Identifier;

/**
 * Turns emoji in chat into Twemoji pictures: both {@code :shortcodes:} and emoji typed as text.
 * Only changes how a message looks on this screen; the message itself, and its signature, stay
 * as they were.
 */
public final class EmojiChat {
    private EmojiChat() {}

    public static Identifier sprite(Emoji e) {
        return SpeakEasy.id("emoji/" + e.sprite());
    }

    public static MutableComponent icon(Emoji e) {
        return Component.object(new AtlasSprite(AtlasIds.GUI, sprite(e)), Component.literal(e.chars().isEmpty() ? e.code() : e.chars()));
    }

    /** The message with emoji drawn as pictures, or the same object when it has none. */
    public static Component decorate(Component message) {
        if (!SpeakEasyClient.emoji()) return message;
        EmojiIndex index = SpeakEasyClient.index();
        if (index.size() == 0 || !EmojiText.hasEmoji(message.getString(), index)) return message;
        return walk(message, index, 0);
    }

    private static Component walk(Component c, EmojiIndex index, int depth) {
        if (depth > 32) return c;
        MutableComponent out;
        Style style = c.getStyle();
        if (c.getContents() instanceof PlainTextContents.LiteralContents lit) {
            out = Component.empty().withStyle(style);
            appendText(out, lit.text(), index);
        } else if (c.getContents() instanceof TranslatableContents tc && tc.getArgs().length > 0) {
            Object[] args = tc.getArgs().clone();
            for (int i = 0; i < args.length; i++) {
                if (args[i] instanceof Component a) args[i] = walk(a, index, depth + 1);
                else if (args[i] instanceof String s && EmojiText.hasEmoji(s, index)) {
                    MutableComponent m = Component.empty();
                    appendText(m, s, index);
                    args[i] = m;
                }
            }
            out = Component.translatableWithFallback(tc.getKey(), tc.getFallback(), args).withStyle(style);
        } else {
            out = c.plainCopy().withStyle(style);
        }
        for (Component sib : c.getSiblings()) out.append(walk(sib, index, depth + 1));
        return out;
    }

    private static void appendText(MutableComponent into, String text, EmojiIndex index) {
        List<EmojiText.Part> parts = EmojiText.split(text, index);
        if (parts.size() == 1 && parts.getFirst() instanceof EmojiText.Text t) {
            into.append(Component.literal(t.text()));
            return;
        }
        List<Component> pieces = new ArrayList<>();
        for (EmojiText.Part p : parts) {
            switch (p) {
                case EmojiText.Text t -> pieces.add(Component.literal(t.text()));
                case EmojiText.Icon icon -> pieces.add(icon(icon.emoji()).withStyle(Style.EMPTY
                        .withHoverEvent(new HoverEvent.ShowText(Component.literal(icon.emoji().code())))));
            }
        }
        for (Component piece : pieces) into.append(piece);
    }
}
