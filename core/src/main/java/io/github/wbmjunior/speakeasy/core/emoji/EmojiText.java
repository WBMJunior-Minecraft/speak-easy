package io.github.wbmjunior.speakeasy.core.emoji;

import java.util.ArrayList;
import java.util.List;

/** Splits chat text into plain runs and emoji, for drawing. */
public final class EmojiText {
    private EmojiText() {}

    /** A piece of a message. */
    public sealed interface Part permits Text, Icon {}

    /** Plain text, drawn as it is. */
    public record Text(String text) implements Part {}

    /** An emoji, with the text it stood for so copying and tooltips can show it. */
    public record Icon(Emoji emoji, String source) implements Part {}

    /**
     * Finds {@code :shortcodes:} the index knows and emoji written as text. Anything that isn't a
     * known emoji stays text, so times like 12:30:45 and words between colons are left alone.
     */
    public static List<Part> split(String text, EmojiIndex index) {
        List<Part> parts = new ArrayList<>();
        StringBuilder plain = new StringBuilder();
        int i = 0;
        while (i < text.length()) {
            char c = text.charAt(i);
            if (c == ':') {
                int end = shortcodeEnd(text, i);
                if (end > 0) {
                    var e = index.byShortcode(text.substring(i + 1, end));
                    if (e.isPresent()) {
                        flush(plain, parts);
                        parts.add(new Icon(e.get(), text.substring(i, end + 1)));
                        i = end + 1;
                        continue;
                    }
                }
            } else if (c >= 0x80 || c == '#' || c == '*' || (c >= '0' && c <= '9')) {
                var m = index.charsAt(text, i);
                if (m.isPresent()) {
                    flush(plain, parts);
                    parts.add(new Icon(m.get().emoji(), text.substring(i, i + m.get().length())));
                    i += m.get().length();
                    continue;
                }
            }
            plain.append(c);
            i++;
        }
        flush(plain, parts);
        return parts;
    }

    /** Whether the text has any emoji in it, without building the parts. */
    public static boolean hasEmoji(String text, EmojiIndex index) {
        for (Part p : split(text, index)) if (p instanceof Icon) return true;
        return false;
    }

    /** Where the closing colon of a shortcode starting at {@code start} is, or -1. */
    private static int shortcodeEnd(String text, int start) {
        int limit = Math.min(text.length(), start + 42);
        for (int j = start + 1; j < limit; j++) {
            char c = text.charAt(j);
            if (c == ':') return j > start + 1 ? j : -1;
            boolean ok = (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9') || c == '_' || c == '+' || c == '-';
            if (!ok) return -1;
        }
        return -1;
    }

    private static void flush(StringBuilder plain, List<Part> parts) {
        if (plain.length() > 0) {
            parts.add(new Text(plain.toString()));
            plain.setLength(0);
        }
    }

    /**
     * The shortcode being typed just before the cursor, without its colon, or null. It needs at
     * least two letters after the colon so a plain ":" or ":)" doesn't open suggestions.
     */
    public static String typingShortcode(String text, int cursor) {
        int i = cursor - 1;
        while (i >= 0) {
            char c = text.charAt(i);
            if (c == ':') {
                if (cursor - i - 1 < 2) return null;
                if (i > 0 && !Character.isWhitespace(text.charAt(i - 1)) && text.charAt(i - 1) != ':') {
                    // "word:abc" is usually not an emoji, but a finished emoji right before is fine.
                    return null;
                }
                return text.substring(i + 1, cursor);
            }
            boolean ok = (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9') || c == '_' || c == '+' || c == '-';
            if (!ok) return null;
            i--;
        }
        return null;
    }
}
