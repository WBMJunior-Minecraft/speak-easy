package io.github.wbmjunior.speakeasy.core.emoji;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

class EmojiIndexTest {
    static final EmojiIndex INDEX = EmojiIndex.parse(List.of(
            "# header",
            "1f600\t😀\tgrinning,grinning_face\t0\tgrinning face",
            "1f44d\t👍\t+1,thumbsup\t1\tthumbs up",
            "2764\t❤️\theart,red_heart\t8\tred heart",
            "a9\t©️\tcopyright\t8\tcopyright",
            "broken line"));

    @Test
    void shortcodesBecomeIcons() {
        var parts = EmojiText.split("hi :grinning: and :+1:!", INDEX);
        assertEquals(5, parts.size());
        assertEquals(new EmojiText.Text("hi "), parts.get(0));
        assertEquals("1f600", ((EmojiText.Icon) parts.get(1)).emoji().sprite());
        assertEquals(":+1:", ((EmojiText.Icon) parts.get(3)).source());
    }

    @Test
    void unknownCodesAndTimesStayText() {
        var parts = EmojiText.split("meet at 12:30:45 :notreal: ok", INDEX);
        assertEquals(List.of(new EmojiText.Text("meet at 12:30:45 :notreal: ok")), parts);
    }

    @Test
    void emojiTextIsDrawnToo() {
        var parts = EmojiText.split("love ❤️ and ❤ and © 2026", INDEX);
        assertTrue(parts.get(1) instanceof EmojiText.Icon);
        // A bare heart with no variation selector is a one-codepoint text symbol; leave it.
        assertEquals(3, parts.size());
        assertTrue(EmojiText.hasEmoji("👍", INDEX));
    }

    @Test
    void suggestionsPutPrefixMatchesFirst() {
        assertEquals("1f600", INDEX.suggest("gri", 5).getFirst().sprite());
        assertEquals("1f600", INDEX.suggest("face", 5).getFirst().sprite());
        assertEquals("grinning_face", EmojiIndex.bestCode(INDEX.suggest("face", 5).getFirst(), "face"));
        assertEquals("thumbsup", EmojiIndex.bestCode(INDEX.byShortcode("+1").orElseThrow(), "thu"));
        assertTrue(INDEX.suggest("", 5).isEmpty());
    }

    @Test
    void findsTheShortcodeBeingTyped() {
        assertEquals("gri", EmojiText.typingShortcode("hello :gri", 10));
        assertNull(EmojiText.typingShortcode("hello :g", 8), "one letter is too few");
        assertNull(EmojiText.typingShortcode("http://x", 7));
        assertNull(EmojiText.typingShortcode("hello :) yes", 12));
        assertEquals("he", EmojiText.typingShortcode(":smile::he", 10), "right after another emoji");
    }

    @Test
    void realTableLoads() throws IOException {
        Path tsv = Path.of("../common/src/main/resources/assets/speakeasy/emoji/emoji.tsv");
        if (!Files.exists(tsv)) return;
        EmojiIndex real = EmojiIndex.parse(Files.readAllLines(tsv));
        assertTrue(real.size() > 1500);
        assertTrue(real.byShortcode("smile").isPresent());
        assertTrue(real.byShortcode("thumbsup").isPresent());
        assertTrue(real.byShortcode("heart").isPresent());
        // Every sprite name has to be a valid Minecraft resource path.
        for (Emoji e : real.all()) assertTrue(e.sprite().matches("[a-z0-9-]+"), e.sprite());
    }

    @Test
    void shortAndExactMatchesComeFirst() throws IOException {
        Path tsv = Path.of("../common/src/main/resources/assets/speakeasy/emoji/emoji.tsv");
        if (!Files.exists(tsv)) return;
        EmojiIndex real = EmojiIndex.parse(Files.readAllLines(tsv));
        List<Emoji> hea = real.suggest("hea", 50);
        assertEquals(real.byShortcode("heart").orElseThrow(), hea.getFirst());
        assertTrue(hea.size() > 6, "more than one screen of suggestions to scroll through");
        assertEquals(real.byShortcode("smile").orElseThrow(), real.suggest("smile", 50).getFirst());
        assertEquals(real.byShortcode("fire").orElseThrow(), real.suggest("fir", 50).getFirst());
    }
}
