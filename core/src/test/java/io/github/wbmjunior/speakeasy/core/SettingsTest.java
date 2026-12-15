package io.github.wbmjunior.speakeasy.core;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Properties;
import org.junit.jupiter.api.Test;

class SettingsTest {
    private static Properties props(String... kv) {
        Properties p = new Properties();
        for (int i = 0; i < kv.length; i += 2) p.setProperty(kv[i], kv[i + 1]);
        return p;
    }

    @Test
    void emptyFileIsFriendsPreset() {
        Settings.Read r = Settings.read(new Properties());
        assertEquals(Settings.Preset.FRIENDS.defaults(), r.settings());
        assertTrue(r.warnings().isEmpty());
    }

    @Test
    void campPresetIsStrict() {
        Settings s = Settings.read(props("preset", "camp")).settings();
        assertEquals(Settings.ImageMode.OFF, s.images());
        assertFalse(s.privateChannels());
        assertEquals(0, s.channelsPerPlayer());
        assertTrue(s.wordFilter());
        assertFalse(s.playersCanPostImages());
    }

    @Test
    void keysOverrideThePreset() {
        Settings s = Settings.read(props("preset", "Camp", "images.who_can_post", "staff", "channels.per_player", "1")).settings();
        assertEquals(Settings.Preset.CAMP, s.preset());
        assertEquals(Settings.ImageMode.STAFF, s.images());
        assertEquals(1, s.channelsPerPlayer());
    }

    @Test
    void badValuesFallBackWithWarnings() {
        Settings.Read r = Settings.read(props("preset", "huge", "channels.per_player", "-3", "emoji.enabled", "maybe", "images.who_can_post", "everyone"));
        assertEquals(Settings.DEFAULTS, r.settings());
        assertEquals(4, r.warnings().size());
    }
}
