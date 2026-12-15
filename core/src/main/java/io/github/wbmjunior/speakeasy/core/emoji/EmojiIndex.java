package io.github.wbmjunior.speakeasy.core.emoji;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** Looks emoji up by shortcode or by the emoji text itself, and suggests shortcodes while typing. */
public final class EmojiIndex {
    /** Picker tabs, by Emojibase group number. */
    public static final List<String> GROUPS = List.of(
            "Smileys", "People", "Components", "Animals", "Food", "Travel", "Activities", "Objects", "Symbols", "Flags");

    private final List<Emoji> all;
    private final Map<String, Emoji> byCode = new HashMap<>();
    private final Map<String, Emoji> byChars = new HashMap<>();
    private final Map<String, Emoji> bySprite = new HashMap<>();
    private final int longestChars;

    private EmojiIndex(List<Emoji> all) {
        this.all = List.copyOf(all);
        int longest = 0;
        for (Emoji e : all) {
            bySprite.put(e.sprite(), e);
            for (String c : e.shortcodes()) byCode.putIfAbsent(c, e);
            if (!e.chars().isEmpty()) {
                byChars.putIfAbsent(e.chars(), e);
                longest = Math.max(longest, e.chars().length());
                // People often type the emoji form without its variation selector.
                String bare = e.chars().replace("️", "");
                if (!bare.equals(e.chars()) && bare.codePointCount(0, bare.length()) > 1) byChars.putIfAbsent(bare, e);
            }
        }
        this.longestChars = longest;
    }

    public static final EmojiIndex EMPTY = new EmojiIndex(List.of());

    /** Reads the lines of {@code emoji.tsv}. Lines starting with # and broken lines are skipped. */
    public static EmojiIndex parse(List<String> lines) {
        List<Emoji> list = new ArrayList<>();
        for (String line : lines) {
            if (line.isBlank() || line.startsWith("#")) continue;
            String[] p = line.split("\t", -1);
            if (p.length < 5 || p[0].isEmpty() || p[2].isEmpty()) continue;
            int group;
            try {
                group = Integer.parseInt(p[3]);
            } catch (NumberFormatException e) {
                continue;
            }
            list.add(new Emoji(p[0], p[1], Arrays.asList(p[2].split(",")), group, p[4]));
        }
        return new EmojiIndex(list);
    }

    public List<Emoji> all() {
        return all;
    }

    public int size() {
        return all.size();
    }

    public Optional<Emoji> byShortcode(String code) {
        return Optional.ofNullable(byCode.get(code.toLowerCase(Locale.ROOT)));
    }

    public Optional<Emoji> bySprite(String sprite) {
        return Optional.ofNullable(bySprite.get(sprite));
    }

    /** The emoji in this group, in picker order. */
    public List<Emoji> group(int group) {
        List<Emoji> out = new ArrayList<>();
        for (Emoji e : all) if (e.group() == group) out.add(e);
        return out;
    }

    /** A match of emoji text at a place in a string: the emoji and how many chars it covers. */
    public record CharsMatch(Emoji emoji, int length) {}

    /** The longest emoji written as text that starts at {@code at}, if there is one. */
    public Optional<CharsMatch> charsAt(String text, int at) {
        int max = Math.min(longestChars, text.length() - at);
        for (int len = max; len >= 1; len--) {
            Emoji e = byChars.get(text.substring(at, at + len));
            if (e != null) {
                int end = at + len;
                // Swallow a trailing variation selector that the table's form left off.
                if (end < text.length() && text.charAt(end) == '️') len++;
                return Optional.of(new CharsMatch(e, len));
            }
        }
        return Optional.empty();
    }

    /**
     * Shortcodes for the autocomplete list: ones that start with what was typed come first, then
     * ones with a word inside that starts with it, then ones whose label does; each in picker order.
     */
    public List<Emoji> suggest(String typed, int limit) {
        String q = typed.toLowerCase(Locale.ROOT);
        if (q.isEmpty()) return List.of();
        Set<Emoji> starts = new LinkedHashSet<>();
        Set<Emoji> inner = new LinkedHashSet<>();
        Set<Emoji> labels = new LinkedHashSet<>();
        for (Emoji e : all) {
            for (String c : e.shortcodes()) {
                if (c.startsWith(q)) starts.add(e);
                else if (c.contains("_" + q)) inner.add(e);
            }
            if (e.label().toLowerCase(Locale.ROOT).contains(q)) labels.add(e);
        }
        LinkedHashSet<Emoji> out = new LinkedHashSet<>(starts);
        out.addAll(inner);
        out.addAll(labels);
        List<Emoji> list = new ArrayList<>(out);
        return Collections.unmodifiableList(list.subList(0, Math.min(limit, list.size())));
    }

    /** The shortcode that best matches what was typed, for showing next to a suggestion. */
    public static String bestCode(Emoji e, String typed) {
        String q = typed.toLowerCase(Locale.ROOT);
        for (String c : e.shortcodes()) if (c.startsWith(q)) return c;
        for (String c : e.shortcodes()) if (c.contains("_" + q)) return c;
        return e.primary();
    }
}
