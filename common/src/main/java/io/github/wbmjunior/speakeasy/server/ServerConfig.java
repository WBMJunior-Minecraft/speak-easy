package io.github.wbmjunior.speakeasy.server;

import io.github.wbmjunior.speakeasy.SpeakEasy;
import io.github.wbmjunior.speakeasy.core.Settings;
import io.github.wbmjunior.speakeasy.core.chat.WordFilter;
import io.github.wbmjunior.speakeasy.core.io.SaveFiles;
import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Properties;

/**
 * Reads {@code config/speakeasy.properties} and the word list {@code config/speakeasy-words.txt}
 * from the server folder, writing both with defaults the first time.
 */
public final class ServerConfig {
    public static final String FILE = "speakeasy.properties";
    public static final String WORDS = "speakeasy-words.txt";

    private ServerConfig() {}

    public record Loaded(Settings settings, WordFilter filter) {}

    public static Loaded load(Path configDir) {
        Path file = configDir.resolve(FILE);
        Properties props = new Properties();
        if (Files.isRegularFile(file)) {
            // Forgiving about bytes that aren't UTF-8, so one accented letter saved by a Windows
            // editor doesn't throw away every setting (and fall back to the friends preset).
            try (Reader reader = new java.io.StringReader(SaveFiles.readText(file))) {
                props.load(reader);
            } catch (IOException e) {
                SpeakEasy.LOG.warn("Couldn't read {}, using the defaults", file, e);
            }
        } else {
            write(file, DEFAULT_FILE);
        }
        Settings.Read read = Settings.read(props);
        for (String w : read.warnings()) SpeakEasy.LOG.warn("{}: {}", FILE, w);

        Path words = configDir.resolve(WORDS);
        if (!Files.isRegularFile(words)) write(words, DEFAULT_WORDS);
        WordFilter filter = WordFilter.of(List.of());
        try {
            filter = WordFilter.of(SaveFiles.readLines(words));
        } catch (IOException e) {
            SpeakEasy.LOG.warn("Couldn't read {}, so no words are blocked", words, e);
        }
        return new Loaded(read.settings(), filter);
    }

    private static void write(Path file, String text) {
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, text, StandardCharsets.UTF_8);
        } catch (IOException e) {
            SpeakEasy.LOG.warn("Couldn't write {}", file, e);
        }
    }

    static final String DEFAULT_FILE = """
            # Speak Easy server settings. Run /speakeasy reload after editing.
            #
            # Start from a preset, then change any setting below by removing the # in front of it.
            #   camp    - young players: no player pictures, no private channels, word filter on,
            #             only staff make channels, chat rate limit
            #   friends - people who know each other: pictures on, private channels, no filter
            #   open    - public server: pictures wait for staff approval, filter and limits on
            preset=friends

            # Channels: /channel (or /ch) create, join, leave, talk, say, invite, kick, list.
            #channels.enabled=true
            # How many channels each player can own. Staff aren't limited. 0 = only staff make channels.
            #channels.per_player=3
            # Whether players can make invite-only channels.
            #channels.private_allowed=true
            #channels.max_members=32

            # Emoji: :shortcode: emoji drawn with Twemoji, a picker, and suggestions while typing.
            #emoji.enabled=true

            # Pictures and GIFs. Who can post: off, staff, approval (staff approve each one), on.
            #images.who_can_post=on
            # Largest file a player can send, before the server shrinks it.
            #images.max_upload_kb=4096
            #images.max_gif_frames=120
            #images.per_minute=6
            # Days pictures are kept in the world folder (0 keeps them forever).
            #images.keep_days=30

            # Most chat messages one player can send in 10 seconds. 0 = no limit.
            #chat.messages_per_10_seconds=0
            # Block messages that use a word from speakeasy-words.txt.
            #filter.enabled=false
            # Let players use /report to send staff a player's recent messages.
            #reports.enabled=true
            # The vanilla permission level that counts as staff (2 = ops with the default op level).
            #staff.permission_level=2
            """;

    static final String DEFAULT_WORDS = """
            # Words Speak Easy blocks when filter.enabled=true in speakeasy.properties.
            # One word per line. Matching is whole words, ignoring case, look-alike numbers
            # (like 4 for a), stretched letters, and letters spaced out with spaces or dots.
            # End a word with * to also block longer words that start with it.
            # Blocked messages aren't sent at all; the sender is told, and staff can see it in the log.
            # Run /speakeasy reload after editing.
            damn
            hell
            crap
            shit*
            fuck*
            bitch*
            bastard*
            asshole*
            dick
            piss*
            """;
}
