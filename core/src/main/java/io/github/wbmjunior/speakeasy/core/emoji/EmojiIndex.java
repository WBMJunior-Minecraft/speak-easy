package io.github.wbmjunior.speakeasy.core.emoji;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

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
     * Shortcodes for the autocomplete list. An exact match comes first, then shortcodes that start
     * with what was typed, then ones with a word inside that starts with it, then ones whose label
     * has it. Within each kind, the shortest matching shortcode comes first, so {@code :hea} offers
     * {@code :heart:} before {@code :heart_eyes:}; ties keep picker order.
     */
    public List<Emoji> suggest(String typed, int limit) {
        String q = typed.toLowerCase(Locale.ROOT);
        if (q.isEmpty() || limit <= 0) return List.of();
        record Hit(Emoji emoji, int kind, int length, int order) {}
        List<Hit> hits = new ArrayList<>();
        for (int i = 0; i < all.size(); i++) {
            Emoji e = all.get(i);
            int kind = 4, length = Integer.MAX_VALUE;
            for (String c : e.shortcodes()) {
                int k;
                if (c.equals(q)) k = 0;
                else if (c.startsWith(q)) k = 1;
                else if (c.contains("_" + q)) k = 2;
                else continue;
                if (k < kind || (k == kind && c.length() < length)) {
                    kind = k;
                    length = c.length();
                }
            }
            if (kind == 4 && e.label().toLowerCase(Locale.ROOT).contains(q)) {
                kind = 3;
                length = e.label().length();
            }
            if (kind < 4) hits.add(new Hit(e, kind, length, i));
        }
        hits.sort(Comparator.comparingInt(Hit::kind).thenComparingInt(Hit::length).thenComparingInt(Hit::order));
        List<Emoji> out = new ArrayList<>(Math.min(limit, hits.size()));
        for (Hit h : hits) {
            if (out.size() == limit) break;
            out.add(h.emoji());
        }
        return Collections.unmodifiableList(out);
    }

    /** The shortcode that best matches what was typed, for showing next to a suggestion. */
    public static String bestCode(Emoji e, String typed) {
        String q = typed.toLowerCase(Locale.ROOT);
        String best = null;
        for (String c : e.shortcodes()) if (c.startsWith(q) && (best == null || c.length() < best.length())) best = c;
        if (best != null) return best;
        for (String c : e.shortcodes()) if (c.contains("_" + q) && (best == null || c.length() < best.length())) best = c;
        return best != null ? best : e.primary();
    }
}
