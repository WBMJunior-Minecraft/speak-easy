package io.github.wbmjunior.speakeasy.core.chat;

import static org.junit.jupiter.api.Assertions.*;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class RateLimiterTest {
    @Test
    void allowsABurstThenRefills() {
        RateLimiter r = new RateLimiter(3, 3000);
        UUID p = UUID.randomUUID();
        assertTrue(r.tryAcquire(p, 0));
        assertTrue(r.tryAcquire(p, 0));
        assertTrue(r.tryAcquire(p, 0));
        assertFalse(r.tryAcquire(p, 10));
        assertEquals(1, r.secondsUntilNext(p, 10));
        assertTrue(r.tryAcquire(p, 1010), "one go back after a third of the window");
        assertFalse(r.tryAcquire(p, 1020));
        assertTrue(r.tryAcquire(UUID.randomUUID(), 1020), "players are counted apart");
    }

    @Test
    void zeroMeansNoLimit() {
        RateLimiter r = new RateLimiter(0, 1000);
        UUID p = UUID.randomUUID();
        for (int i = 0; i < 100; i++) assertTrue(r.tryAcquire(p, 0));
    }
}
