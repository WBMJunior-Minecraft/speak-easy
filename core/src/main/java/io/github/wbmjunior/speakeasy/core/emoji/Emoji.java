package io.github.wbmjunior.speakeasy.core.emoji;

import java.util.List;

/**
 * One emoji Speak Easy can draw.
 *
 * @param sprite     the picture's name under {@code textures/gui/sprites/emoji/}
 * @param chars      the emoji as text, or empty when it is only reachable by shortcode
 * @param shortcodes names typed between colons, best first
 * @param group      the picker tab it belongs on (Emojibase group number)
 * @param label      a plain description, for tooltips and search
 */
public record Emoji(String sprite, String chars, List<String> shortcodes, int group, String label) {
    public Emoji {
        shortcodes = List.copyOf(shortcodes);
    }

    /** The shortcode to type, like {@code smile}. */
    public String primary() {
        return shortcodes.getFirst();
    }

    /** The shortcode wrapped in colons, like {@code :smile:}. */
    public String code() {
        return ":" + primary() + ":";
    }
}
