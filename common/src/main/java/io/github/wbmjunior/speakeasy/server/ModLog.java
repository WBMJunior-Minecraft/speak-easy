package io.github.wbmjunior.speakeasy.server;

import io.github.wbmjunior.speakeasy.SpeakEasy;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/** Appends lines to the world's {@code speakeasy/moderation.log} for staff to read later. */
public final class ModLog {
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private final Path file;

    public ModLog(Path file) {
        this.file = file;
    }

    public Path file() {
        return file;
    }

    public void write(String what) {
        String line = "[" + LocalDateTime.now().format(TIME) + "] " + what.replace('\n', ' ') + System.lineSeparator();
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, line, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            SpeakEasy.LOG.warn("Couldn't write to {}", file, e);
        }
    }
}
