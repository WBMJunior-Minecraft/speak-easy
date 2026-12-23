package io.github.wbmjunior.speakeasy.core.media;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.Properties;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Cleaned pictures kept in the world folder, named by the SHA-256 of their PNG so the same
 * picture posted twice is stored once. Each picture has a small .properties file beside it saying
 * who posted it, when, its frame size and delays, and whether staff have approved it.
 */
public final class MediaStore {
    private static final Pattern ID = Pattern.compile("[0-9a-f]{64}");

    /** What the server knows about one stored picture. */
    public record Entry(String id, UUID poster, String posterName, long posted, int width, int height,
                        List<Integer> delays, boolean approved, int bytes) {
        public Entry {
            delays = List.copyOf(delays);
        }
    }

    private final Path dir;

    public MediaStore(Path dir) {
        this.dir = dir;
    }

    public Path dir() {
        return dir;
    }

    public static boolean validId(String id) {
        return ID.matcher(id).matches();
    }

    public static String idOf(byte[] png) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(png));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Saves a cleaned picture and returns its entry. Saving one that is already there keeps the first poster. */
    public Entry put(CleanImage image, UUID poster, String posterName, long now, boolean approved) throws IOException {
        String id = idOf(image.png());
        Optional<Entry> existing = get(id);
        if (existing.isPresent()) {
            if (approved && !existing.get().approved()) return setApproved(id, true).orElseThrow();
            return existing.get();
        }
        Files.createDirectories(dir);
        Path png = dir.resolve(id + ".png");
        Path tmp = dir.resolve(id + ".png.tmp");
        Files.write(tmp, image.png());
        Files.move(tmp, png, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        Entry e = new Entry(id, poster, posterName, now, image.width(), image.height(), image.delays(), approved, image.png().length);
        writeMeta(e);
        return e;
    }

    public Optional<Entry> get(String id) {
        if (!validId(id)) return Optional.empty();
        Path meta = dir.resolve(id + ".properties");
        if (!Files.isRegularFile(meta) || !Files.isRegularFile(dir.resolve(id + ".png"))) return Optional.empty();
        Properties p = new Properties();
        try (Reader r = new java.io.StringReader(io.github.wbmjunior.speakeasy.core.io.SaveFiles.readText(meta))) {
            p.load(r);
            List<Integer> delays = new ArrayList<>();
            for (String d : p.getProperty("delays", "0").split(",")) delays.add(Integer.parseInt(d.trim()));
            return Optional.of(new Entry(id, UUID.fromString(p.getProperty("poster")), p.getProperty("poster_name", "?"),
                    Long.parseLong(p.getProperty("posted")), Integer.parseInt(p.getProperty("width")),
                    Integer.parseInt(p.getProperty("height")), delays, Boolean.parseBoolean(p.getProperty("approved")),
                    Integer.parseInt(p.getProperty("bytes", "0"))));
        } catch (IOException | RuntimeException e) {
            return Optional.empty();
        }
    }

    public Optional<byte[]> png(String id) {
        if (!validId(id)) return Optional.empty();
        try {
            return Optional.of(Files.readAllBytes(dir.resolve(id + ".png")));
        } catch (IOException e) {
            return Optional.empty();
        }
    }

    public Optional<Entry> setApproved(String id, boolean approved) throws IOException {
        Optional<Entry> e = get(id);
        if (e.isEmpty()) return e;
        Entry old = e.get();
        Entry now = new Entry(old.id(), old.poster(), old.posterName(), old.posted(), old.width(), old.height(), old.delays(), approved, old.bytes());
        writeMeta(now);
        return Optional.of(now);
    }

    /** Deletes a picture and its details. */
    public boolean delete(String id) throws IOException {
        if (!validId(id)) return false;
        boolean a = Files.deleteIfExists(dir.resolve(id + ".png"));
        boolean b = Files.deleteIfExists(dir.resolve(id + ".properties"));
        return a || b;
    }

    /** Deletes pictures posted before {@code cutoff} and returns how many went. */
    public int deleteOlderThan(long cutoff) throws IOException {
        if (!Files.isDirectory(dir)) return 0;
        List<String> old = new ArrayList<>();
        try (DirectoryStream<Path> files = Files.newDirectoryStream(dir, "*.properties")) {
            for (Path f : files) {
                String name = f.getFileName().toString();
                String id = name.substring(0, name.length() - ".properties".length());
                get(id).filter(e -> e.posted() < cutoff).ifPresent(e -> old.add(id));
            }
        }
        for (String id : old) delete(id);
        return old.size();
    }

    private void writeMeta(Entry e) throws IOException {
        Properties p = new Properties();
        p.setProperty("poster", e.poster().toString());
        p.setProperty("poster_name", e.posterName());
        p.setProperty("posted", Long.toString(e.posted()));
        p.setProperty("width", Integer.toString(e.width()));
        p.setProperty("height", Integer.toString(e.height()));
        StringBuilder d = new StringBuilder();
        for (int x : e.delays()) {
            if (d.length() > 0) d.append(',');
            d.append(x);
        }
        p.setProperty("delays", d.toString());
        p.setProperty("approved", Boolean.toString(e.approved()));
        p.setProperty("bytes", Integer.toString(e.bytes()));
        // Written whole or not at all, so a crash mid-write can't leave a picture without its details.
        java.io.StringWriter w = new java.io.StringWriter();
        p.store(w, "Speak Easy picture details");
        io.github.wbmjunior.speakeasy.core.io.SaveFiles.writeAtomically(dir.resolve(e.id() + ".properties"), w.toString());
    }
}
