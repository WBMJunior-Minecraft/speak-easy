package io.github.wbmjunior.speakeasy.core.media;

import java.util.List;

/**
 * A picture after the server cleaned it: always a PNG holding every frame stacked top to bottom,
 * with nothing from the original file kept but its pixels (no location, camera or other data).
 *
 * @param png     the frames, each {@code width} wide and {@code height} tall, stacked in one PNG
 * @param width   one frame's width
 * @param height  one frame's height
 * @param delays  how long each frame shows, in milliseconds; one entry for a still picture
 */
public record CleanImage(byte[] png, int width, int height, List<Integer> delays) {
    public CleanImage {
        delays = List.copyOf(delays);
    }

    public int frames() {
        return delays.size();
    }

    public boolean animated() {
        return delays.size() > 1;
    }
}
