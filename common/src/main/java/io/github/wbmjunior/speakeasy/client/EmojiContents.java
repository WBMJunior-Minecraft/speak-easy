package io.github.wbmjunior.speakeasy.client;

import java.util.Optional;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.contents.PlainTextContents;
import net.minecraft.network.chat.TextColor;

/**
 * One emoji inside a chat message. Read as plain text (the log, the narrator, copying) it is the emoji itself or its
 * :code:; drawn, it is the letter for that emoji in {@link EmojiFont}, in its own colors.
 */
record EmojiContents(String text, char letter) implements PlainTextContents {
    private static final TextColor WHITE = TextColor.fromRgb(0xFFFFFF);

    @Override
    public <T> Optional<T> visit(FormattedText.ContentConsumer<T> consumer) {
        return consumer.accept(text);
    }

    @Override
    public <T> Optional<T> visit(FormattedText.StyledContentConsumer<T> consumer, Style style) {
        Style drawn = style.withFont(EmojiFont.ID).withColor(WHITE).withBold(false).withItalic(false).withObfuscated(false);
        return consumer.accept(drawn, String.valueOf(letter));
    }
}
