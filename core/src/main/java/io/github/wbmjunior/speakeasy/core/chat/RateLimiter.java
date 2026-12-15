package io.github.wbmjunior.speakeasy.core.chat;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Lets each player do something at most {@code limit} times in any window of {@code windowMillis},
 * refilling smoothly (a token bucket). A limit of 0 means no limit.
 */
public final class RateLimiter {
    private final int limit;
    private final long windowMillis;
    private final Map<UUID, double[]> buckets = new HashMap<>();

    public RateLimiter(int limit, long windowMillis) {
        this.limit = limit;
        this.windowMillis = windowMillis;
    }

    /** Uses one go for this player if they have one left, and says whether they did. */
    public boolean tryAcquire(UUID player, long now) {
        if (limit <= 0) return true;
        double[] b = buckets.computeIfAbsent(player, p -> new double[] {limit, now});
        double refill = (now - b[1]) * (double) limit / windowMillis;
        b[0] = Math.min(limit, b[0] + Math.max(0, refill));
        b[1] = now;
        if (b[0] < 1) return false;
        b[0] -= 1;
        return true;
    }

    /** How many whole seconds until this player can go again (0 if they can now). */
    public int secondsUntilNext(UUID player, long now) {
        if (limit <= 0) return 0;
        double[] b = buckets.get(player);
        if (b == null) return 0;
        double tokens = Math.min(limit, b[0] + (now - b[1]) * (double) limit / windowMillis);
        if (tokens >= 1) return 0;
        double millis = (1 - tokens) * windowMillis / limit;
        return (int) Math.ceil(millis / 1000.0);
    }

    /** Forgets a player, for when they leave. */
    public void forget(UUID player) {
        buckets.remove(player);
    }
}
