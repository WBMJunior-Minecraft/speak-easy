package io.github.wbmjunior.speakeasy.core.chat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class MentionsTest {
    @Test
    void typingFindsTheNameAtTheCursor() {
        assertEquals("", Mentions.typing("hi @", 4));
        assertEquals("Ste", Mentions.typing("hi @Ste", 7));
        assertEquals("Ste", Mentions.typing("@Ste", 4));
        assertNull(Mentions.typing("me@mail", 7));
        assertNull(Mentions.typing("hi @Ste ", 8));
        assertNull(Mentions.typing("no at here", 10));
        assertNull(Mentions.typing("@" + "a".repeat(17), 18));
    }

    @Test
    void findsMentionsButNotEmails() {
        List<Mentions.Span> spans = Mentions.find("@Steve and @alex_2, mail me@home.com or @");
        assertEquals(2, spans.size());
        assertEquals("Steve", spans.get(0).name());
        assertEquals(0, spans.get(0).start());
        assertEquals(6, spans.get(0).end());
        assertEquals("alex_2", spans.get(1).name());
    }

    @Test
    void mentionsIgnoresCase() {
        assertTrue(Mentions.mentions("hey @STEVE!", "Steve"));
        assertFalse(Mentions.mentions("hey @Steven", "Steve"));
        assertFalse(Mentions.mentions("hey Steve", "Steve"));
    }

    @Test
    void suggestsExactThenAlphabetical() {
        List<String> names = List.of("Stevenson", "alex", "Steve", "stella", "Bob");
        assertEquals(List.of("Steve", "Stevenson"), Mentions.suggest("steve", names, 10));
        assertEquals(List.of("stella", "Steve", "Stevenson"), Mentions.suggest("st", names, 10));
        assertEquals(List.of("alex", "Bob"), Mentions.suggest("", names, 2));
    }
}
