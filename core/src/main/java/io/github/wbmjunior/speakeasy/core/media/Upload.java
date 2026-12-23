package io.github.wbmjunior.speakeasy.core.media;

import java.io.ByteArrayOutputStream;

/**
 * One file a player is sending to the server in pieces. Pieces must arrive in order and the total
 * can't go past the size the player announced, which can't go past the server's limit.
 */
public final class Upload {
    /** Largest piece a client sends; game packets from players top out a little under 32 KiB. */
    public static final int CHUNK = 30_000;

    private final int id;
    private final int expected;
    private final long started;
    /** Grows as pieces arrive; announcing a size reserves nothing, so a size alone costs no memory. */
    private final ByteArrayOutputStream data = new ByteArrayOutputStream();
    private long lastActivity;
    private int nextChunk;

    private Upload(int id, int expected, long started) {
        this.id = id;
        this.expected = expected;
        this.started = started;
        this.lastActivity = started;
    }

    /** Starts an upload, or returns null when the size is zero or over {@code maxBytes}. */
    public static Upload begin(int id, int size, int maxBytes, long now) {
        if (size <= 0 || size > maxBytes) return null;
        return new Upload(id, size, now);
    }

    public int id() { return id; }
    public long started() { return started; }

    /** What adding a piece did. */
    public enum Step { MORE, DONE, BROKEN }

    /** Adds the next piece. A piece out of order, too big, or past the end breaks the upload. */
    public Step add(int index, byte[] piece, long now) {
        if (index != nextChunk || piece.length == 0 || piece.length > CHUNK) return Step.BROKEN;
        if (data.size() + piece.length > expected) return Step.BROKEN;
        data.writeBytes(piece);
        nextChunk++;
        lastActivity = now;
        return data.size() == expected ? Step.DONE : Step.MORE;
    }

    /** True when no piece has come for {@code idleMillis}; a slow upload that keeps sending isn't stalled. */
    public boolean stalled(long now, long idleMillis) {
        return now - lastActivity > idleMillis;
    }

    public byte[] bytes() {
        return data.toByteArray();
    }

    /** How many pieces a file of this size is sent in. */
    public static int chunks(int size) {
        return (size + CHUNK - 1) / CHUNK;
    }
}
