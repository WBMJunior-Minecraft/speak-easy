package io.github.wbmjunior.speakeasy.core.chat;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

/** Finds {@code @name} mentions in chat text, and the one being typed in the chat box. */
public final class Mentions {
    private Mentions() {}

    /** Longest player name Minecraft allows. */
    public static final int MAX_NAME = 16;

    /** A mention found in text: where it starts (the @) and ends, and the name without the @. */
    public record Span(int start, int end, String name) {}

    private static boolean nameChar(char c) {
        return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9') || c == '_';
    }

    /**
     * The part of a name typed after an {@code @} that ends at the cursor, or null when the cursor
     * isn't in one. The @ has to start a word, so "me@mail" isn't a mention. May be empty, right
     * after typing the @.
     */
    public static String typing(String text, int cursor) {
        int i = cursor - 1;
        while (i >= 0 && cursor - i - 1 <= MAX_NAME) {
            char c = text.charAt(i);
            if (c == '@') {
                if (i > 0 && !Character.isWhitespace(text.charAt(i - 1))) return null;
                return text.substring(i + 1, cursor);
            }
            if (!nameChar(c)) return null;
            i--;
        }
        return null;
    }

    /** Every {@code @name} in the text, whether or not anyone has that name. */
    public static List<Span> find(String text) {
        List<Span> out = new ArrayList<>();
        int n = text.length();
        for (int i = 0; i < n; i++) {
            if (text.charAt(i) != '@') continue;
            if (i > 0 && nameChar(text.charAt(i - 1))) continue;
            int j = i + 1;
            while (j < n && nameChar(text.charAt(j))) j++;
            int len = j - i - 1;
            if (len >= 1 && len <= MAX_NAME) out.add(new Span(i, j, text.substring(i + 1, j)));
            i = j - 1;
        }
        return out;
    }

    /** Whether the text mentions this name, ignoring case. */
    public static boolean mentions(String text, String name) {
        for (Span s : find(text)) if (s.name().equalsIgnoreCase(name)) return true;
        return false;
    }

    /**
     * Names that start with what was typed, ignoring case: names that match exactly first, then
     * the rest in alphabetical order.
     */
    public static List<String> suggest(String typed, Collection<String> names, int max) {
        String t = typed.toLowerCase(Locale.ROOT);
        List<String> out = new ArrayList<>();
        for (String name : names) if (name.toLowerCase(Locale.ROOT).startsWith(t)) out.add(name);
        out.sort((a, b) -> {
            boolean ea = a.equalsIgnoreCase(typed), eb = b.equalsIgnoreCase(typed);
            if (ea != eb) return ea ? -1 : 1;
            return a.compareToIgnoreCase(b);
        });
        return out.size() > max ? List.copyOf(out.subList(0, max)) : out;
    }
}
