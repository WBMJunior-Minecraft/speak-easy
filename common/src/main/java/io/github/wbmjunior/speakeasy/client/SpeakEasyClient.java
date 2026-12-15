package io.github.wbmjunior.speakeasy.client;

import io.github.wbmjunior.speakeasy.SpeakEasy;
import io.github.wbmjunior.speakeasy.core.emoji.EmojiIndex;
import io.github.wbmjunior.speakeasy.net.Payloads;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** What the game knows about the server it's on, and the emoji table. Client only. */
public final class SpeakEasyClient {
    private SpeakEasyClient() {}

    private static EmojiIndex index;

    /** True once the server said it has Speak Easy. */
    private static boolean serverHasMod;
    private static boolean emoji = true;
    private static boolean pictures;
    private static int maxUploadBytes;
    private static List<String> channels = List.of();
    private static String focus = "";

    public static void init() {
        io.github.wbmjunior.speakeasy.net.SpeakNet.setClientReceiver(SpeakEasyClient::receive);
    }

    public static EmojiIndex index() {
        if (index == null) {
            try (InputStream in = SpeakEasyClient.class.getResourceAsStream("/assets/speakeasy/emoji/emoji.tsv")) {
                index = in == null ? EmojiIndex.EMPTY
                        : EmojiIndex.parse(new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8)).lines().toList());
            } catch (Exception e) {
                SpeakEasy.LOG.warn("Couldn't read the emoji table", e);
                index = EmojiIndex.EMPTY;
            }
        }
        return index;
    }

    public static void receive(CustomPacketPayload payload) {
        switch (payload) {
            case Payloads.Hello h -> {
                serverHasMod = true;
                emoji = h.emoji();
                pictures = h.pictures();
                maxUploadBytes = h.maxUploadBytes();
            }
            case Payloads.Channels c -> {
                channels = List.copyOf(c.names());
                focus = c.focus();
            }
            default -> Pictures.receive(payload);
        }
    }

    /** Back to how things are on a server without Speak Easy. */
    public static void reset() {
        serverHasMod = false;
        emoji = true;
        pictures = false;
        maxUploadBytes = 0;
        channels = List.of();
        focus = "";
        Pictures.reset();
    }

    public static boolean serverHasMod() { return serverHasMod; }
    /** Emoji show unless a Speak Easy server turned them off. */
    public static boolean emoji() { return emoji; }
    public static boolean pictures() { return serverHasMod && pictures; }
    public static int maxUploadBytes() { return maxUploadBytes; }
    public static List<String> channels() { return channels; }
    public static String focus() { return focus; }

    /** Runs a command as if the player typed it. */
    public static void command(String withoutSlash) {
        var conn = Minecraft.getInstance().getConnection();
        if (conn != null) conn.sendCommand(withoutSlash);
    }
}
