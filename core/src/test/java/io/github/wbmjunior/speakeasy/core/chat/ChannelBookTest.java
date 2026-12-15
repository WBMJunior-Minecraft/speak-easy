package io.github.wbmjunior.speakeasy.core.chat;

import static io.github.wbmjunior.speakeasy.core.chat.ChannelBook.Result.*;
import static org.junit.jupiter.api.Assertions.*;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class ChannelBookTest {
    static final UUID A = UUID.fromString("00000000-0000-0000-0000-00000000000a");
    static final UUID B = UUID.fromString("00000000-0000-0000-0000-00000000000b");
    static final UUID C = UUID.fromString("00000000-0000-0000-0000-00000000000c");
    static final ChannelBook.Rules RULES = new ChannelBook.Rules(true, 2, true, 3);

    @Test
    void namesAreChecked() {
        ChannelBook book = new ChannelBook();
        assertEquals(BAD_NAME, book.create(A, "X", false, false, RULES, 0));
        assertEquals(BAD_NAME, book.create(A, "a", false, false, RULES, 0));
        assertEquals(BAD_NAME, book.create(A, "all", false, false, RULES, 0));
        assertEquals(BAD_NAME, book.create(A, "way-too-long-name-here", false, false, RULES, 0));
        assertEquals(OK, book.create(A, "build-crew", false, false, RULES, 0));
        assertEquals(TAKEN, book.create(B, "build-crew", false, false, RULES, 0));
    }

    @Test
    void playersHaveALimitButStaffDoNot() {
        ChannelBook book = new ChannelBook();
        assertEquals(OK, book.create(A, "one", false, false, RULES, 0));
        assertEquals(OK, book.create(A, "two", false, false, RULES, 0));
        assertEquals(LIMIT, book.create(A, "three", false, false, RULES, 0));
        assertEquals(OK, book.create(A, "three", false, true, RULES, 0));
        assertEquals(DISABLED, book.create(B, "four", false, false, new ChannelBook.Rules(false, 2, true, 3), 0));
    }

    @Test
    void inviteOnlyNeedsAnInvite() {
        ChannelBook book = new ChannelBook();
        assertEquals(PRIVATE_OFF, book.create(A, "secret", true, false, new ChannelBook.Rules(true, 2, false, 3), 0));
        assertEquals(OK, book.create(A, "secret", true, false, RULES, 0));
        assertEquals(NOT_INVITED, book.join(B, "secret", false, RULES));
        assertEquals(NOT_OWNER, book.invite(C, B, "secret", false));
        assertEquals(OK, book.invite(A, B, "secret", false));
        assertEquals(OK, book.join(B, "secret", false, RULES));
        assertEquals(ALREADY_IN, book.join(B, "secret", false, RULES));
        assertEquals(OK, book.join(C, "secret", true, RULES), "staff can always join");
        assertTrue(book.visibleTo(C, false).stream().anyMatch(c -> c.name().equals("secret")));
        assertTrue(book.visibleTo(UUID.randomUUID(), false).isEmpty());
    }

    @Test
    void channelsFillUp() {
        ChannelBook book = new ChannelBook();
        book.create(A, "small", false, false, RULES, 0);
        assertEquals(OK, book.join(B, "small", false, RULES));
        assertEquals(OK, book.join(C, "small", false, RULES));
        assertEquals(FULL, book.join(UUID.randomUUID(), "small", false, RULES));
    }

    @Test
    void ownerLeavingHandsOverAndEmptyChannelsClose() {
        ChannelBook book = new ChannelBook();
        book.create(A, "club", false, false, RULES, 0);
        book.join(B, "club", false, RULES);
        assertEquals(OK, book.leave(A, "club"));
        assertEquals(B, book.get("club").orElseThrow().owner());
        assertEquals(OK, book.leave(B, "club"));
        assertTrue(book.get("club").isEmpty());
        assertEquals(NO_SUCH_CHANNEL, book.leave(B, "club"));
    }

    @Test
    void kickAndDeleteNeedTheOwner() {
        ChannelBook book = new ChannelBook();
        book.create(A, "club", false, false, RULES, 0);
        book.join(B, "club", false, RULES);
        book.join(C, "club", false, RULES);
        assertEquals(NOT_OWNER, book.kick(B, C, "club", false));
        assertEquals(SELF, book.kick(A, A, "club", false));
        assertEquals(OK, book.kick(A, C, "club", false));
        assertFalse(book.get("club").orElseThrow().has(C));
        assertEquals(NOT_OWNER, book.delete(B, "club", false));
        assertEquals(OK, book.delete(B, "club", true));
        assertTrue(book.all().isEmpty());
    }

    @Test
    void focusFollowsMembership() {
        ChannelBook book = new ChannelBook();
        book.create(A, "club", false, false, RULES, 0);
        assertEquals("club", book.focusOf(A).orElseThrow().name(), "making a channel talks in it");
        assertEquals(NOT_IN, book.focus(B, "club"));
        book.join(B, "club", false, RULES);
        assertEquals(OK, book.focus(B, "club"));
        book.leave(B, "club");
        assertTrue(book.focusOf(B).isEmpty());
        book.focus(A, null);
        assertTrue(book.focusOf(A).isEmpty());
    }

    @Test
    void saveAndLoadRoundTrip() {
        ChannelBook book = new ChannelBook();
        book.create(A, "club", true, false, RULES, 1234);
        book.invite(A, C, "club", false);
        book.join(B, "club", true, RULES);
        book.focus(B, "club");
        assertTrue(book.dirty());
        var lines = book.save();
        assertFalse(book.dirty());
        ChannelBook back = ChannelBook.load(lines);
        var club = back.get("club").orElseThrow();
        assertTrue(club.inviteOnly());
        assertEquals(1234, club.created());
        assertEquals(A, club.owner());
        assertTrue(club.has(B));
        assertTrue(club.isInvited(C));
        assertEquals("club", back.focusOf(B).orElseThrow().name());
        assertEquals(lines, back.save());
    }

    @Test
    void loadSkipsDamage() {
        ChannelBook back = ChannelBook.load(java.util.List.of(
                "channel\tok\t" + A + "\topen\t5", "member\tok\t" + A, "member\tok\tnot-a-uuid",
                "channel\tempty\t" + A + "\topen\t5", "focus\t" + B + "\tgone", "garbage"));
        assertEquals(1, back.all().size());
        assertTrue(back.focusOf(B).isEmpty());
    }
}
