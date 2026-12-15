package io.github.wbmjunior.speakeasy.core.media;

import static org.junit.jupiter.api.Assertions.*;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Path;
import java.util.UUID;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageTypeSpecifier;
import javax.imageio.ImageWriter;
import javax.imageio.metadata.IIOMetadata;
import javax.imageio.metadata.IIOMetadataNode;
import javax.imageio.stream.ImageOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ImageCleanerTest {
    static byte[] encode(BufferedImage img, String format) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        assertTrue(ImageIO.write(img, format, out));
        return out.toByteArray();
    }

    static BufferedImage solid(int w, int h, Color c, int type) {
        BufferedImage img = new BufferedImage(w, h, type);
        Graphics2D g = img.createGraphics();
        g.setColor(c);
        g.fillRect(0, 0, w, h);
        g.dispose();
        return img;
    }

    @Test
    void stillPicturesAreScaledToFit() throws Exception {
        byte[] jpeg = encode(solid(2000, 1000, Color.RED, BufferedImage.TYPE_INT_RGB), "jpeg");
        assertEquals(ImageCleaner.Kind.JPEG, ImageCleaner.sniff(jpeg));
        CleanImage clean = ImageCleaner.clean(jpeg, ImageCleaner.Limits.DEFAULT);
        assertEquals(512, clean.width());
        assertEquals(256, clean.height());
        assertFalse(clean.animated());
        BufferedImage back = ImageIO.read(new ByteArrayInputStream(clean.png()));
        assertEquals(512, back.getWidth());
        assertEquals(ImageCleaner.Kind.PNG, ImageCleaner.sniff(clean.png()));
    }

    @Test
    void smallPicturesKeepTheirSize() throws Exception {
        CleanImage clean = ImageCleaner.clean(encode(solid(40, 30, Color.BLUE, BufferedImage.TYPE_INT_ARGB), "png"), ImageCleaner.Limits.DEFAULT);
        assertEquals(40, clean.width());
        assertEquals(30, clean.height());
    }

    @Test
    void otherFilesAreTurnedAway() {
        assertThrows(ImageCleaner.Rejected.class, () -> ImageCleaner.clean("<html>hi</html>".getBytes(), ImageCleaner.Limits.DEFAULT));
        byte[] fakePng = new byte[] {(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10, 0, 0, 0};
        assertThrows(ImageCleaner.Rejected.class, () -> ImageCleaner.clean(fakePng, ImageCleaner.Limits.DEFAULT));
    }

    @Test
    void hugeClaimedSizesAreTurnedAwayBeforeReading() throws Exception {
        // A PNG header that claims 30000 x 30000 pixels.
        byte[] png = encode(solid(1, 1, Color.WHITE, BufferedImage.TYPE_INT_RGB), "png");
        png[16] = 0; png[17] = 0; png[18] = 0x75; png[19] = 0x30;
        png[20] = 0; png[21] = 0; png[22] = 0x75; png[23] = 0x30;
        var e = assertThrows(ImageCleaner.Rejected.class, () -> ImageCleaner.clean(png, ImageCleaner.Limits.DEFAULT));
        assertTrue(e.getMessage().contains("too large"));
    }

    static byte[] gif(int frames, int delayCs) throws IOException {
        ImageWriter writer = ImageIO.getImageWritersByFormatName("gif").next();
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ImageOutputStream out = ImageIO.createImageOutputStream(bytes)) {
            writer.setOutput(out);
            writer.prepareWriteSequence(null);
            for (int i = 0; i < frames; i++) {
                BufferedImage img = solid(64, 32, i % 2 == 0 ? Color.GREEN : Color.MAGENTA, BufferedImage.TYPE_INT_RGB);
                IIOMetadata meta = writer.getDefaultImageMetadata(ImageTypeSpecifier.createFromRenderedImage(img), null);
                String format = meta.getNativeMetadataFormatName();
                IIOMetadataNode root = (IIOMetadataNode) meta.getAsTree(format);
                IIOMetadataNode gce = new IIOMetadataNode("GraphicControlExtension");
                gce.setAttribute("disposalMethod", "none");
                gce.setAttribute("userInputFlag", "FALSE");
                gce.setAttribute("transparentColorFlag", "FALSE");
                gce.setAttribute("delayTime", Integer.toString(delayCs));
                gce.setAttribute("transparentColorIndex", "0");
                root.appendChild(gce);
                meta.setFromTree(format, root);
                writer.writeToSequence(new IIOImage(img, null, meta), null);
            }
            writer.endWriteSequence();
        }
        writer.dispose();
        return bytes.toByteArray();
    }

    @Test
    void gifFramesAreStackedWithTheirDelays() throws Exception {
        CleanImage clean = ImageCleaner.clean(gif(4, 5), ImageCleaner.Limits.DEFAULT);
        assertEquals(4, clean.frames());
        assertEquals(500 / 10, clean.delays().getFirst());
        BufferedImage sheet = ImageIO.read(new ByteArrayInputStream(clean.png()));
        assertEquals(64, sheet.getWidth());
        assertEquals(32 * 4, sheet.getHeight());
        assertNotEquals(sheet.getRGB(10, 10), sheet.getRGB(10, 32 + 10), "frames differ");
    }

    @Test
    void gifFramesStopAtTheLimit() throws Exception {
        CleanImage clean = ImageCleaner.clean(gif(10, 0), new ImageCleaner.Limits(512, 3, 4_000_000));
        assertEquals(3, clean.frames());
        assertEquals(100, clean.delays().getFirst(), "zero delay is treated like browsers do");
    }

    @Test
    void gifStripNeverGetsTallerThanATexture() throws Exception {
        CleanImage clean = ImageCleaner.clean(gif(300, 2), new ImageCleaner.Limits(512, 1000, Long.MAX_VALUE));
        assertEquals(ImageCleaner.MAX_SHEET_HEIGHT / 32, clean.frames());
        assertTrue(clean.height() * clean.frames() <= ImageCleaner.MAX_SHEET_HEIGHT);
    }

    @Test
    void storeKeepsOneCopyAndExpires(@TempDir Path dir) throws Exception {
        MediaStore store = new MediaStore(dir);
        CleanImage img = ImageCleaner.clean(encode(solid(8, 8, Color.BLACK, BufferedImage.TYPE_INT_RGB), "png"), ImageCleaner.Limits.DEFAULT);
        UUID who = UUID.randomUUID();
        var a = store.put(img, who, "Wes", 100, false);
        var b = store.put(img, UUID.randomUUID(), "Other", 200, false);
        assertEquals(a, b);
        assertEquals("Wes", store.get(a.id()).orElseThrow().posterName());
        assertTrue(store.setApproved(a.id(), true).orElseThrow().approved());
        assertArrayEquals(img.png(), store.png(a.id()).orElseThrow());
        assertTrue(store.get("../../etc/passwd").isEmpty());
        assertEquals(0, store.deleteOlderThan(50));
        assertEquals(1, store.deleteOlderThan(150));
        assertTrue(store.get(a.id()).isEmpty());
    }

    @Test
    void uploadsArriveInOrder() {
        Upload u = Upload.begin(1, 10, 100, 0);
        assertNotNull(u);
        assertNull(Upload.begin(2, 1000, 100, 0));
        assertEquals(Upload.Step.BROKEN, u.add(1, new byte[3]));
        Upload v = Upload.begin(1, 10, 100, 0);
        assertEquals(Upload.Step.MORE, v.add(0, new byte[6]));
        assertEquals(Upload.Step.BROKEN, v.add(1, new byte[6]), "past the announced size");
        Upload w = Upload.begin(1, 10, 100, 0);
        w.add(0, new byte[6]);
        assertEquals(Upload.Step.DONE, w.add(1, new byte[4]));
        assertEquals(10, w.bytes().length);
        assertEquals(2, Upload.chunks(Upload.CHUNK + 1));
    }
}
