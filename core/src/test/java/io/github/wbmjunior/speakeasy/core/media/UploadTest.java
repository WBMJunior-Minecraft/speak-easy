package io.github.wbmjunior.speakeasy.core.media;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.management.ManagementFactory;
import org.junit.jupiter.api.Test;

class UploadTest {
    private static final int EIGHT_MB = 8 * 1024 * 1024;

    @Test
    void announcingASizeDoesNotReserveIt() {
        // A client can announce the largest size over and over without sending a byte; the
        // server shouldn't set aside that much memory each time.
        var bean = (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
        long tid = Thread.currentThread().threadId();
        long before = bean.getThreadAllocatedBytes(tid);
        for (int i = 0; i < 50; i++) assertNotNull(Upload.begin(i, EIGHT_MB, EIGHT_MB, 0));
        long used = bean.getThreadAllocatedBytes(tid) - before;
        assertTrue(used < EIGHT_MB, "50 announced uploads allocated " + used + " bytes");
    }

    @Test
    void anUploadThatKeepsSendingIsNotStalled() {
        Upload u = Upload.begin(1, Upload.CHUNK * 4, EIGHT_MB, 0);
        assertEquals(Upload.Step.MORE, u.add(0, new byte[Upload.CHUNK], 30_000));
        assertEquals(Upload.Step.MORE, u.add(1, new byte[Upload.CHUNK], 55_000));
        // 70 seconds after it started, but only 15 since the last piece: a slow connection, not a stall.
        assertFalse(u.stalled(70_000, 60_000));
        assertEquals(Upload.Step.MORE, u.add(2, new byte[Upload.CHUNK], 70_000));
        assertTrue(u.stalled(130_001, 60_000), "nothing for over a minute");
    }

    @Test
    void piecesStillAddUp() {
        Upload u = Upload.begin(1, 10, 100, 0);
        assertEquals(Upload.Step.MORE, u.add(0, new byte[6], 1));
        assertEquals(Upload.Step.DONE, u.add(1, new byte[4], 2));
        assertEquals(10, u.bytes().length);
    }
}
