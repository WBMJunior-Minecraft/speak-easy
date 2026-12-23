package io.github.wbmjunior.speakeasy.core.media;

import java.awt.AlphaComposite;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.metadata.IIOMetadata;
import javax.imageio.stream.ImageInputStream;
import org.w3c.dom.Node;

/**
 * Turns a PNG, JPEG or GIF a player sent into a clean PNG the game can draw. The file's kind is
 * read from its first bytes, never trusted from its name. Sizes are checked before any pixels are
 * read, so a small file that claims to be enormous is turned away cheaply. Pictures are scaled
 * down to fit {@code maxSide}. GIF frames are put together the way browsers show them.
 */
public final class ImageCleaner {
    /** Largest width or height accepted in the original file. */
    public static final int MAX_SOURCE_SIDE = 8192;
    /** Most pixels accepted in one original frame. */
    public static final long MAX_SOURCE_PIXELS = 40_000_000L;

    /** Why a picture was turned away, in words a player can read. */
    public static final class Rejected extends Exception {
        public Rejected(String message) {
            super(message);
        }
    }

    /**
     * @param maxSide      the longest side a cleaned frame can have
     * @param maxFrames    most GIF frames kept; later frames are dropped
     * @param maxSheetPixels most pixels in all kept frames together
     */
    public record Limits(int maxSide, int maxFrames, long maxSheetPixels) {
        public static final Limits DEFAULT = new Limits(512, 60, 4_000_000L);
    }

    /** Tallest frame strip kept; game textures can't be taller than this on most graphics cards. */
    public static final int MAX_SHEET_HEIGHT = 8192;

    private ImageCleaner() {}

    /** What the first bytes of a file say it is. */
    public enum Kind { PNG, JPEG, GIF, UNKNOWN }

    public static Kind sniff(byte[] b) {
        if (b.length >= 8 && (b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G') return Kind.PNG;
        if (b.length >= 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF) return Kind.JPEG;
        if (b.length >= 6 && b[0] == 'G' && b[1] == 'I' && b[2] == 'F' && b[3] == '8') return Kind.GIF;
        return Kind.UNKNOWN;
    }

    public static CleanImage clean(byte[] input, Limits limits) throws Rejected {
        Kind kind = sniff(input);
        if (kind == Kind.UNKNOWN) throw new Rejected("Only PNG, JPEG and GIF pictures can be sent.");
        try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(input))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(in);
            if (!readers.hasNext()) throw new Rejected("That picture couldn't be read.");
            ImageReader reader = readers.next();
            try {
                reader.setInput(in, false, kind != Kind.GIF);
                return kind == Kind.GIF ? gif(reader, limits) : still(reader, limits, kind == Kind.JPEG ? exifOrientation(input) : 1);
            } finally {
                reader.dispose();
            }
        } catch (IOException | RuntimeException e) {
            throw new Rejected("That picture couldn't be read.");
        } catch (OutOfMemoryError e) {
            throw new Rejected("That picture is too big to open.");
        }
    }

    private static void checkSize(int w, int h) throws Rejected {
        if (w <= 0 || h <= 0 || w > MAX_SOURCE_SIDE || h > MAX_SOURCE_SIDE || (long) w * h > MAX_SOURCE_PIXELS) {
            throw new Rejected("That picture is too large (most is " + MAX_SOURCE_SIDE + " pixels a side).");
        }
    }

    private static CleanImage still(ImageReader reader, Limits limits, int orientation) throws IOException, Rejected {
        checkSize(reader.getWidth(0), reader.getHeight(0));
        BufferedImage img = reader.read(0);
        int[] size = fit(img.getWidth(), img.getHeight(), limits.maxSide());
        BufferedImage out = orient(scale(img, size[0], size[1]), orientation);
        return new CleanImage(png(List.of(out), out.getWidth(), out.getHeight()), out.getWidth(), out.getHeight(), List.of(0));
    }

    /**
     * The EXIF orientation of a JPEG (1 to 8), or 1 when it has none. Phones save photos as the
     * sensor read them and note here how to turn them; cleaning drops that note, so the turn has
     * to be made in the pixels or the photo shows sideways.
     */
    static int exifOrientation(byte[] jpeg) {
        try {
            int i = 2;
            while (i + 4 <= jpeg.length && (jpeg[i] & 0xFF) == 0xFF) {
                int marker = jpeg[i + 1] & 0xFF;
                if (marker == 0xD9 || marker == 0xDA) break; // end of image, or the pixels start
                int len = ((jpeg[i + 2] & 0xFF) << 8) | (jpeg[i + 3] & 0xFF);
                if (len < 2) break;
                int data = i + 4, end = i + 2 + len;
                if (end > jpeg.length) break;
                if (marker == 0xE1 && end - data >= 14 && jpeg[data] == 'E' && jpeg[data + 1] == 'x'
                        && jpeg[data + 2] == 'i' && jpeg[data + 3] == 'f' && jpeg[data + 4] == 0 && jpeg[data + 5] == 0) {
                    return tiffOrientation(jpeg, data + 6, end);
                }
                i = end;
            }
        } catch (RuntimeException e) {
            // A broken EXIF block just means no turn.
        }
        return 1;
    }

    private static int tiffOrientation(byte[] b, int tiff, int end) {
        boolean intel = b[tiff] == 'I' && b[tiff + 1] == 'I';
        if (!intel && !(b[tiff] == 'M' && b[tiff + 1] == 'M')) return 1;
        long ifd = tiff + u32(b, tiff + 4, intel);
        if (ifd + 2 > end) return 1;
        int count = u16(b, (int) ifd, intel);
        for (int e = 0; e < count; e++) {
            int at = (int) ifd + 2 + e * 12;
            if (at + 12 > end) return 1;
            if (u16(b, at, intel) == 0x0112 && u16(b, at + 2, intel) == 3) {
                int value = u16(b, at + 8, intel);
                return value >= 1 && value <= 8 ? value : 1;
            }
        }
        return 1;
    }

    private static int u16(byte[] b, int at, boolean intel) {
        int x = b[at] & 0xFF, y = b[at + 1] & 0xFF;
        return intel ? x | (y << 8) : (x << 8) | y;
    }

    private static long u32(byte[] b, int at, boolean intel) {
        long hi = u16(b, intel ? at + 2 : at, intel), lo = u16(b, intel ? at : at + 2, intel);
        return (hi << 16) | lo;
    }

    /** Turns or flips a picture the way an EXIF orientation says. */
    static BufferedImage orient(BufferedImage src, int orientation) {
        if (orientation <= 1 || orientation > 8) return src;
        int w = src.getWidth(), h = src.getHeight();
        boolean swap = orientation >= 5;
        BufferedImage out = new BufferedImage(swap ? h : w, swap ? w : h, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < out.getHeight(); y++) {
            for (int x = 0; x < out.getWidth(); x++) {
                int sx, sy;
                switch (orientation) {
                    case 2 -> { sx = w - 1 - x; sy = y; }
                    case 3 -> { sx = w - 1 - x; sy = h - 1 - y; }
                    case 4 -> { sx = x; sy = h - 1 - y; }
                    case 5 -> { sx = y; sy = x; }
                    case 6 -> { sx = y; sy = h - 1 - x; }
                    case 7 -> { sx = w - 1 - y; sy = h - 1 - x; }
                    default -> { sx = w - 1 - y; sy = x; } // 8
                }
                out.setRGB(x, y, src.getRGB(sx, sy));
            }
        }
        return out;
    }

    private static CleanImage gif(ImageReader reader, Limits limits) throws IOException, Rejected {
        IIOMetadata streamMeta = reader.getStreamMetadata();
        int screenW = 0, screenH = 0;
        if (streamMeta != null) {
            Node lsd = child(streamMeta.getAsTree("javax_imageio_gif_stream_1.0"), "LogicalScreenDescriptor");
            if (lsd != null) {
                screenW = intAttr(lsd, "logicalScreenWidth", 0);
                screenH = intAttr(lsd, "logicalScreenHeight", 0);
            }
        }
        if (screenW <= 0 || screenH <= 0) {
            screenW = reader.getWidth(0);
            screenH = reader.getHeight(0);
        }
        checkSize(screenW, screenH);
        int[] size = fit(screenW, screenH, limits.maxSide());
        long perFrame = (long) size[0] * size[1];
        int maxFrames = (int) Math.max(1, Math.min(Math.min(limits.maxFrames(), limits.maxSheetPixels() / perFrame),
                MAX_SHEET_HEIGHT / size[1]));

        BufferedImage canvas = new BufferedImage(screenW, screenH, BufferedImage.TYPE_INT_ARGB);
        List<BufferedImage> frames = new ArrayList<>();
        List<Integer> delays = new ArrayList<>();
        for (int i = 0; frames.size() < maxFrames; i++) {
            BufferedImage frame;
            IIOMetadata meta;
            try {
                checkSize(reader.getWidth(i), reader.getHeight(i));
                frame = reader.read(i);
                meta = reader.getImageMetadata(i);
            } catch (IndexOutOfBoundsException e) {
                break;
            }
            Node tree = meta.getAsTree("javax_imageio_gif_image_1.0");
            Node desc = child(tree, "ImageDescriptor");
            Node gce = child(tree, "GraphicControlExtension");
            int x = desc == null ? 0 : intAttr(desc, "imageLeftPosition", 0);
            int y = desc == null ? 0 : intAttr(desc, "imageTopPosition", 0);
            String disposal = gce == null ? "none" : attr(gce, "disposalMethod", "none");
            int delay = gce == null ? 10 : intAttr(gce, "delayTime", 10);

            BufferedImage before = disposal.equals("restoreToPrevious") ? copy(canvas) : null;
            Graphics2D g = canvas.createGraphics();
            g.drawImage(frame, x, y, null);
            g.dispose();
            frames.add(scale(canvas, size[0], size[1]));
            // Browsers treat very short delays as 100 ms; doing the same keeps GIFs looking as expected.
            delays.add(delay <= 1 ? 100 : delay * 10);

            if (disposal.equals("restoreToBackgroundColor")) {
                Graphics2D clear = canvas.createGraphics();
                clear.setComposite(AlphaComposite.Clear);
                clear.fillRect(x, y, frame.getWidth(), frame.getHeight());
                clear.dispose();
            } else if (before != null) {
                canvas = before;
            }
        }
        if (frames.isEmpty()) throw new Rejected("That GIF has no frames.");
        if (frames.size() == 1) delays.set(0, 0);
        return new CleanImage(png(frames, size[0], size[1]), size[0], size[1], delays);
    }

    /** Fits a picture inside a square of {@code max} a side, keeping its shape and never enlarging it. */
    static int[] fit(int w, int h, int max) {
        if (w <= max && h <= max) return new int[] {w, h};
        double s = (double) max / Math.max(w, h);
        return new int[] {Math.max(1, (int) Math.round(w * s)), Math.max(1, (int) Math.round(h * s))};
    }

    private static BufferedImage scale(BufferedImage src, int w, int h) {
        BufferedImage cur = src;
        // Big reductions in one step look grainy; halving first keeps detail.
        while (cur.getWidth() / 2 >= w && cur.getHeight() / 2 >= h) {
            cur = draw(cur, cur.getWidth() / 2, cur.getHeight() / 2);
        }
        return draw(cur, w, h);
    }

    private static BufferedImage draw(BufferedImage src, int w, int h) {
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.drawImage(src, 0, 0, w, h, null);
        g.dispose();
        return out;
    }

    private static BufferedImage copy(BufferedImage src) {
        BufferedImage out = new BufferedImage(src.getWidth(), src.getHeight(), BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.drawImage(src, 0, 0, null);
        g.dispose();
        return out;
    }

    private static byte[] png(List<BufferedImage> frames, int w, int h) throws IOException {
        BufferedImage sheet = new BufferedImage(w, h * frames.size(), BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = sheet.createGraphics();
        for (int i = 0; i < frames.size(); i++) g.drawImage(frames.get(i), 0, i * h, null);
        g.dispose();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(sheet, "png", out);
        return out.toByteArray();
    }

    private static Node child(Node node, String name) {
        for (Node n = node.getFirstChild(); n != null; n = n.getNextSibling()) {
            if (n.getNodeName().equals(name)) return n;
        }
        return null;
    }

    private static String attr(Node node, String name, String fallback) {
        Node a = node.getAttributes().getNamedItem(name);
        return a == null ? fallback : a.getNodeValue();
    }

    private static int intAttr(Node node, String name, int fallback) {
        try {
            return Integer.parseInt(attr(node, name, Integer.toString(fallback)));
        } catch (NumberFormatException e) {
            return fallback;
        }
    }
}
