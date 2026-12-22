package io.github.wbmjunior.speakeasy.core.chat;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * Checks messages against a server's word list. A message that uses a listed word is blocked, not
 * starred out, because changing a signed chat message would break its signature.
 *
 * <p>Words are matched whole, after common dodges are undone: case, letters swapped for look-alike
 * digits or symbols, a letter stretched out ("baaad"), and a word spelled with spaces or dots
 * between its letters ("b a d"). A list entry ending in {@code *} also matches longer words that
 * start with it.
 */
public final class WordFilter {
    private final Set<String> exact = new HashSet<>();
    private final List<String> prefixes = new ArrayList<>();
    /** The same words with each run of a letter made single, tried only for stretched-out words. */
    private final Set<String> exactSingle = new HashSet<>();
    private final List<String> prefixesSingle = new ArrayList<>();

    /** A word from a message: lowercased, look-alikes undone, and whether a letter was repeated 3+ times. */
    record Word(String text, boolean stretched) {}

    /** Builds a filter from the lines of a word list; blank lines and lines starting with # are skipped. */
    public static WordFilter of(List<String> lines) {
        WordFilter f = new WordFilter();
        for (String raw : lines) {
            String line = raw.strip();
            if (line.isEmpty() || line.startsWith("#")) continue;
            boolean prefix = line.endsWith("*");
            String word = letters(prefix ? line.substring(0, line.length() - 1) : line);
            if (word.isEmpty()) continue;
            if (prefix) {
                f.prefixes.add(word);
                f.prefixesSingle.add(single(word));
            } else {
                f.exact.add(word);
                f.exactSingle.add(single(word));
            }
        }
        return f;
    }

    public boolean isEmpty() {
        return exact.isEmpty() && prefixes.isEmpty();
    }

    /** The listed word the message uses, or empty if it is clean. */
    public Optional<String> check(String message) {
        if (isEmpty()) return Optional.empty();
        List<Word> words = words(message);
        for (Word w : words) {
            Optional<String> hit = match(w);
            if (hit.isPresent()) return hit;
        }
        // Letters spelled out one at a time: "b a d" or "b.a.d" reads as "bad".
        StringBuilder run = new StringBuilder();
        for (Word w : words) {
            if (w.text().length() == 1) {
                run.append(w.text());
                continue;
            }
            Optional<String> hit = runMatch(run);
            if (hit.isPresent()) return hit;
            run.setLength(0);
        }
        return runMatch(run);
    }

    private Optional<String> runMatch(StringBuilder run) {
        if (run.length() < 2) return Optional.empty();
        return match(word(run.toString()));
    }

    private Optional<String> match(Word word) {
        String w = word.text();
        if (exact.contains(w)) return Optional.of(w);
        for (String p : prefixes) if (w.startsWith(p)) return Optional.of(p + "*");
        // Only a word that was visibly stretched is tried with each run made single, so short real
        // words like "as" aren't caught by a listed "ass".
        if (!word.stretched()) return Optional.empty();
        String s = single(w);
        for (String e : exact) if (single(e).equals(s)) return Optional.of(e);
        for (int i = 0; i < prefixesSingle.size(); i++) {
            if (s.startsWith(prefixesSingle.get(i))) return Optional.of(prefixes.get(i) + "*");
        }
        return Optional.empty();
    }

    /**
     * Undoes Unicode dodges: fullwidth and other compatibility letters become plain ones, accents
     * come off, and invisible characters (zero-width spaces, soft hyphens and the like) are dropped,
     * so "d\u200Barn" or "\uFF44\uFF41\uFF52\uFF4E" read as "darn".
     */
    static String fold(String text) {
        String n = Normalizer.normalize(text, Normalizer.Form.NFKD);
        StringBuilder out = new StringBuilder(n.length());
        for (int i = 0; i < n.length(); i++) {
            char c = n.charAt(i);
            int type = Character.getType(c);
            if (type == Character.NON_SPACING_MARK || type == Character.ENCLOSING_MARK
                    || type == Character.COMBINING_SPACING_MARK || type == Character.FORMAT) continue;
            out.append(c);
        }
        return out.toString();
    }

    /** Splits a message into words. */
    static List<Word> words(String message) {
        List<Word> out = new ArrayList<>();
        StringBuilder w = new StringBuilder();
        String lower = fold(message).toLowerCase(Locale.ROOT);
        for (int i = 0; i < lower.length(); i++) {
            char c = unleet(lower.charAt(i));
            if (Character.isLetter(c)) {
                w.append(c);
            } else if (w.length() > 0) {
                out.add(word(w.toString()));
                w.setLength(0);
            }
        }
        if (w.length() > 0) out.add(word(w.toString()));
        return out;
    }

    private static Word word(String letters) {
        boolean stretched = false;
        for (int i = 2; i < letters.length(); i++) {
            if (letters.charAt(i) == letters.charAt(i - 1) && letters.charAt(i) == letters.charAt(i - 2)) {
                stretched = true;
                break;
            }
        }
        return new Word(letters, stretched);
    }

    private static String letters(String word) {
        StringBuilder w = new StringBuilder();
        for (char c : fold(word).toLowerCase(Locale.ROOT).toCharArray()) {
            char u = unleet(c);
            if (Character.isLetter(u)) w.append(u);
        }
        return w.toString();
    }

    private static char unleet(char c) {
        return switch (c) {
            case '0' -> 'o';
            case '1' -> 'i';
            case '3' -> 'e';
            case '4', '@' -> 'a';
            case '5', '$' -> 's';
            case '7' -> 't';
            case '8' -> 'b';
            case '9' -> 'g';
            default -> c;
        };
    }

    /** Makes every run of a letter a single letter: "baaad" becomes "bad". */
    static String single(String word) {
        StringBuilder out = new StringBuilder(word.length());
        for (int i = 0; i < word.length(); i++) {
            char c = word.charAt(i);
            if (out.length() > 0 && out.charAt(out.length() - 1) == c) continue;
            out.append(c);
        }
        return out.toString();
    }
}
