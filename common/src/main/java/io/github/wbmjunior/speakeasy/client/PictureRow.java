package io.github.wbmjunior.speakeasy.client;

import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.FormattedCharSink;

/**
 * One chat line's slice of a picture. It holds no text; Speak Easy draws the slice where the
 * text would go.
 */
public record PictureRow(Pictures.Post post, int row, int rows, int width, int height, int lineHeight) implements FormattedCharSequence {
    @Override
    public boolean accept(FormattedCharSink sink) {
        return true;
    }
}
