package io.github.wbmjunior.speakeasy.core.io;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Reading and writing Speak Easy's own files so a damaged file never costs more than its damaged
 * part. Reading forgives bytes that aren't UTF-8, like an accented letter saved by a Windows
 * editor, instead of giving up on the whole file. Writing goes through a temporary file, so a
 * crash mid-write leaves the old file, not half a new one. A file that can't be read at all is
 * copied aside before anything can save over it.
 */
public final class SaveFiles {
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

    private SaveFiles() {}

    /** The file as text; a byte that isn't UTF-8 becomes \uFFFD and the rest reads normally. */
    public static String readText(Path file) throws IOException {
        byte[] bytes = Files.readAllBytes(file);
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPLACE)
                    .onUnmappableCharacter(CodingErrorAction.REPLACE)
                    .decode(ByteBuffer.wrap(bytes)).toString();
        } catch (java.nio.charset.CharacterCodingException e) {
            throw new IOException(e); // can't happen with REPLACE
        }
    }

    /** The file's lines, read as {@link #readText} does. */
    public static List<String> readLines(Path file) throws IOException {
        return readText(file).lines().toList();
    }

    /** Replaces the file with these lines all at once. */
    public static void writeAtomically(Path file, List<String> lines) throws IOException {
        writeAtomically(file, String.join(System.lineSeparator(), lines) + System.lineSeparator());
    }

    /** Replaces the file with this text all at once. */
    public static void writeAtomically(Path file, String text) throws IOException {
        Path parent = file.toAbsolutePath().getParent();
        Files.createDirectories(parent);
        Path tmp = parent.resolve(file.getFileName() + ".tmp");
        Files.writeString(tmp, text, StandardCharsets.UTF_8);
        try {
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (java.nio.file.AtomicMoveNotSupportedException e) {
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    /**
     * Copies a file that couldn't be read to {@code name.unreadable-<time>} beside it, so saving
     * over it later can't lose what was in it. Returns the copy, or null if even that failed.
     */
    public static Path setAside(Path file) {
        Path copy = file.resolveSibling(file.getFileName() + ".unreadable-" + LocalDateTime.now().format(STAMP));
        try {
            return Files.copy(file, copy, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }
}
