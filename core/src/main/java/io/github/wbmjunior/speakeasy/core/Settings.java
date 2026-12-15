package io.github.wbmjunior.speakeasy.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Properties;

/**
 * Everything a server owner can set for Speak Easy. A preset fills in sensible values for the
 * kind of server it is, and any key in the file overrides the preset.
 *
 * @param preset              which preset the values started from
 * @param channelsEnabled     whether players can use channels at all
 * @param channelsPerPlayer   how many channels one player can own (staff are not limited)
 * @param privateChannels     whether players can make invite-only channels
 * @param maxMembers          how many players one channel can hold
 * @param emoji               whether :shortcode: emoji are offered and drawn
 * @param images              who can post images and GIFs
 * @param maxImageKb          largest upload a player can send, before cleaning
 * @param maxGifFrames        most frames kept from a GIF
 * @param imagesPerMinute     most images one player can post in a minute
 * @param imageExpiryDays     days a posted image is kept on the server (0 keeps them forever)
 * @param chatPerTenSeconds   most chat messages one player can send in ten seconds (0 = no limit)
 * @param wordFilter          whether the word list blocks messages that use a listed word
 * @param reports             whether players can report messages to staff
 * @param staffLevel          the vanilla permission level that counts as staff (2 = ops by default)
 */
public record Settings(
        Preset preset,
        boolean channelsEnabled,
        int channelsPerPlayer,
        boolean privateChannels,
        int maxMembers,
        boolean emoji,
        ImageMode images,
        int maxImageKb,
        int maxGifFrames,
        int imagesPerMinute,
        int imageExpiryDays,
        int chatPerTenSeconds,
        boolean wordFilter,
        boolean reports,
        int staffLevel) {

    /** Who can post images. */
    public enum ImageMode {
        /** Nobody can post images. */
        OFF,
        /** Only staff can post images. */
        STAFF,
        /** Players can post, and staff approve each image before others see it. */
        APPROVAL,
        /** Players can post, and everyone sees them at once. */
        ON;

        static ImageMode parse(String value) {
            return valueOf(value.trim().toUpperCase(Locale.ROOT).replace('-', '_'));
        }
    }

    /** Starting points for the kinds of server Speak Easy expects. */
    public enum Preset {
        /** A server with young players: no player images, no private channels, filter on. */
        CAMP,
        /** A small server among people who know each other. */
        FRIENDS,
        /** A public server: everything on, with the usual limits. */
        OPEN;

        public Settings defaults() {
            return switch (this) {
                case CAMP -> new Settings(this, true, 0, false, 64, true, ImageMode.OFF, 2048, 60, 2, 7, 6, true, true, 2);
                case FRIENDS -> new Settings(this, true, 3, true, 32, true, ImageMode.ON, 4096, 120, 6, 30, 0, false, true, 2);
                case OPEN -> new Settings(this, true, 2, true, 64, true, ImageMode.APPROVAL, 2048, 60, 3, 14, 8, true, true, 2);
            };
        }

        static Preset parse(String value) {
            return valueOf(value.trim().toUpperCase(Locale.ROOT));
        }
    }

    public static final Settings DEFAULTS = Preset.FRIENDS.defaults();

    /** Whether a player who isn't staff can post an image right now. */
    public boolean playersCanPostImages() {
        return images == ImageMode.ON || images == ImageMode.APPROVAL;
    }

    /** What reading a settings file turned up: the settings and anything that had to be skipped. */
    public record Read(Settings settings, List<String> warnings) {}

    /**
     * Reads settings from a properties file's values. A key that is missing takes its value
     * from the preset; a bad value takes it from the preset too and adds a warning.
     */
    public static Read read(Properties props) {
        List<String> warnings = new ArrayList<>();
        Preset preset = Preset.FRIENDS;
        String presetText = props.getProperty("preset");
        if (presetText != null) {
            try {
                preset = Preset.parse(presetText);
            } catch (IllegalArgumentException e) {
                warnings.add("preset=" + presetText + " isn't camp, friends or open, so friends is used");
            }
        }
        Settings base = preset.defaults();
        Reader r = new Reader(props, warnings);
        ImageMode images = base.images();
        String imageText = props.getProperty("images.who_can_post");
        if (imageText != null) {
            try {
                images = ImageMode.parse(imageText);
            } catch (IllegalArgumentException e) {
                warnings.add("images.who_can_post=" + imageText + " isn't off, staff, approval or on");
            }
        }
        Settings settings = new Settings(
                preset,
                r.bool("channels.enabled", base.channelsEnabled()),
                r.integer("channels.per_player", base.channelsPerPlayer(), 0, 100),
                r.bool("channels.private_allowed", base.privateChannels()),
                r.integer("channels.max_members", base.maxMembers(), 2, 1000),
                r.bool("emoji.enabled", base.emoji()),
                images,
                r.integer("images.max_upload_kb", base.maxImageKb(), 16, 8192),
                r.integer("images.max_gif_frames", base.maxGifFrames(), 1, 500),
                r.integer("images.per_minute", base.imagesPerMinute(), 1, 120),
                r.integer("images.keep_days", base.imageExpiryDays(), 0, 3650),
                r.integer("chat.messages_per_10_seconds", base.chatPerTenSeconds(), 0, 1000),
                r.bool("filter.enabled", base.wordFilter()),
                r.bool("reports.enabled", base.reports()),
                r.integer("staff.permission_level", base.staffLevel(), 0, 4));
        return new Read(settings, List.copyOf(warnings));
    }

    private record Reader(Properties props, List<String> warnings) {
        boolean bool(String key, boolean fallback) {
            String value = props.getProperty(key);
            if (value == null) return fallback;
            String v = value.trim().toLowerCase(Locale.ROOT);
            if (v.equals("true") || v.equals("yes") || v.equals("on")) return true;
            if (v.equals("false") || v.equals("no") || v.equals("off")) return false;
            warnings.add(key + "=" + value + " isn't true or false");
            return fallback;
        }

        int integer(String key, int fallback, int min, int max) {
            String value = props.getProperty(key);
            if (value == null) return fallback;
            try {
                int n = Integer.parseInt(value.trim());
                if (n < min || n > max) {
                    warnings.add(key + "=" + value + " is outside " + min + " to " + max);
                    return fallback;
                }
                return n;
            } catch (NumberFormatException e) {
                warnings.add(key + "=" + value + " isn't a whole number");
                return fallback;
            }
        }
    }
}
