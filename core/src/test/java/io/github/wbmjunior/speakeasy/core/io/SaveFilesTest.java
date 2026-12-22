package io.github.wbmjunior.speakeasy.core.io;

import static org.junit.jupiter.api.Assertions.*;

import io.github.wbmjunior.speakeasy.core.Settings;
import io.github.wbmjunior.speakeasy.core.chat.ChannelBook;
import java.io.ByteArrayOutputStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Properties;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SaveFilesTest {
    @TempDir Path dir;

    /** Text as a Windows editor saves it: an accented letter written as one Latin-1 byte, not UTF-8. */
    private static byte[] withLatin1Byte(String before, String after) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.writeBytes(before.getBytes(StandardCharsets.UTF_8));
        out.write(0xE9); // é in Latin-1, not valid UTF-8 on its own
        out.writeBytes(after.getBytes(StandardCharsets.UTF_8));
        return out.toByteArray();
    }

    @Test
    void oneBadByteDoesNotLoseTheChannels() throws Exception {
        UUID owner = UUID.randomUUID();
        String good = "channel\tbuilders\t" + owner + "\topen\t1\nmember\tbuilders\t" + owner + "\n";
        Path f = dir.resolve("channels.tsv");
        Files.write(f, withLatin1Byte("# notes by Ren", "e\n" + good));
        ChannelBook book = ChannelBook.load(SaveFiles.readLines(f));
        assertTrue(book.get("builders").isPresent(), "the channel after the bad byte should still load");
    }

    @Test
    void oneBadByteDoesNotResetTheSettings() throws Exception {
        Path f = dir.resolve("speakeasy.properties");
        Files.write(f, withLatin1Byte("# camp for the caf", " kids\npreset=camp\n"));
        Properties p = new Properties();
        p.load(new StringReader(SaveFiles.readText(f)));
        assertEquals(Settings.Preset.CAMP, Settings.read(p).settings().preset(), "a bad byte in a comment shouldn't drop the camp preset");
    }

    @Test
    void writesReplaceTheWholeFileOrNothing() throws Exception {
        Path f = dir.resolve("picture-muted.txt");
        SaveFiles.writeAtomically(f, List.of("# muted", "a"));
        SaveFiles.writeAtomically(f, List.of("# muted", "b"));
        assertEquals(List.of("# muted", "b"), Files.readAllLines(f));
        try (var files = Files.list(dir)) {
            assertEquals(1, files.count(), "no temporary file is left behind");
        }
    }

    @Test
    void anUnreadableFileIsCopiedAsideBeforeItCanBeSavedOver() throws Exception {
        Path f = dir.resolve("pending.tsv");
        Files.writeString(f, "something we couldn't use");
        Path aside = SaveFiles.setAside(f);
        assertNotNull(aside);
        assertEquals("something we couldn't use", Files.readString(aside));
        assertTrue(aside.getFileName().toString().startsWith("pending.tsv.unreadable-"));
    }
}
