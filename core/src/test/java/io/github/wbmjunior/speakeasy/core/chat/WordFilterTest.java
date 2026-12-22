package io.github.wbmjunior.speakeasy.core.chat;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class WordFilterTest {
    final WordFilter f = WordFilter.of(List.of("# comment", "", "darn", "heck*", "ass"));

    @Test
    void wholeWordsOnly() {
        assertEquals(Optional.of("darn"), f.check("oh DARN it"));
        assertTrue(f.check("darnell is here").isEmpty());
        assertTrue(f.check("class pass grass as").isEmpty());
        assertEquals(Optional.of("ass"), f.check("you ass"));
    }

    @Test
    void prefixesMatchLongerWords() {
        assertEquals(Optional.of("heck*"), f.check("what the heckin"));
    }

    @Test
    void commonDodgesAreCaught() {
        assertTrue(f.check("d4rn").isPresent());
        assertTrue(f.check("daaaarn").isPresent());
        assertTrue(f.check("d a r n").isPresent());
        assertTrue(f.check("d.a.r.n!").isPresent());
        assertTrue(f.check("asssss").isPresent());
        assertTrue(f.check("@$$").isPresent());
    }

    @Test
    void unicodeDodgesAreCaught() {
        // Invisible characters inside a word.
        assertTrue(f.check("d\u200Barn").isPresent(), "zero-width space");
        assertTrue(f.check("da\u00ADrn").isPresent(), "soft hyphen");
        assertTrue(f.check("d\u200Darn").isPresent(), "zero-width joiner");
        // Accents and fullwidth letters.
        assertTrue(f.check("d\u00E0rn").isPresent(), "accented a");
        assertTrue(f.check("da\u0301rn").isPresent(), "combining accent");
        assertTrue(f.check("\uFF44\uFF41\uFF52\uFF4E").isPresent(), "fullwidth letters");
        // Real words with accents still pass.
        assertTrue(f.check("caf\u00E9 na\u00EFve").isEmpty());
    }

    @Test
    void emptyListPassesEverything() {
        assertTrue(WordFilter.of(List.of()).check("darn").isEmpty());
    }
}
