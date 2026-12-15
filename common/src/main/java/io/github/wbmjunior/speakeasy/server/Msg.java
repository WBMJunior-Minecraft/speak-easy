package io.github.wbmjunior.speakeasy.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.wbmjunior.speakeasy.SpeakEasy;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/**
 * Server messages. Each one is sent as a translation key with the English text alongside, so
 * players without Speak Easy installed still read proper sentences instead of raw keys.
 */
public final class Msg {
    private static final Map<String, String> ENGLISH = load();

    private Msg() {}

    private static Map<String, String> load() {
        Map<String, String> out = new HashMap<>();
        try (InputStream in = Msg.class.getResourceAsStream("/assets/speakeasy/lang/en_us.json")) {
            if (in == null) return out;
            JsonObject o = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            for (var e : o.entrySet()) out.put(e.getKey(), e.getValue().getAsString());
        } catch (Exception e) {
            SpeakEasy.LOG.warn("Couldn't read Speak Easy's English text", e);
        }
        return out;
    }

    public static MutableComponent t(String key, Object... args) {
        String english = ENGLISH.get(key);
        return english == null ? Component.translatable(key, args) : Component.translatableWithFallback(key, english, args);
    }

    /** Whether a key has English text, for the self-test. */
    public static boolean has(String key) {
        return ENGLISH.containsKey(key);
    }
}
