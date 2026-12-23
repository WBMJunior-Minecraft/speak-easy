package io.github.wbmjunior.speakeasy.client;

import io.github.wbmjunior.speakeasy.SpeakEasy;
import io.github.wbmjunior.speakeasy.core.emoji.Emoji;
import io.github.wbmjunior.speakeasy.core.emoji.EmojiIndex;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;

/**
 * Speak Easy's emoji as letters of a font, because Minecraft 1.21.1 can't put a sprite in a line of text.
 * The build makes the font (EmojiFontTask in build-logic): the emoji on line n of emoji.tsv is the
 * private-use letter U+E000 + n.
 */
final class EmojiFont {
    static final ResourceLocation ID = SpeakEasy.id("emoji");
    private static final char FIRST = '\uE000';

    private static EmojiIndex from;
    private static Map<Emoji, Character> letters = Map.of();

    private EmojiFont() {}

    /** The letter that draws this emoji. */
    static char letter(Emoji e) {
        EmojiIndex index = SpeakEasyClient.index();
        if (from != index) {
            Map<Emoji, Character> map = new IdentityHashMap<>();
            List<Emoji> all = index.all();
            for (int i = 0; i < all.size(); i++) map.put(all.get(i), (char) (FIRST + i));
            letters = map;
            from = index;
        }
        return letters.getOrDefault(e, ' ');
    }
}
