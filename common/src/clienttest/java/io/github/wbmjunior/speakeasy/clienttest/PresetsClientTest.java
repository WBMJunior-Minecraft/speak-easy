package io.github.wbmjunior.speakeasy.clienttest;

import static io.github.wbmjunior.speakeasy.clienttest.TestGame.*;

import io.github.wbmjunior.speakeasy.client.Pictures;
import io.github.wbmjunior.speakeasy.client.SpeakEasyClient;
import io.github.wbmjunior.speakeasy.core.Settings;
import io.github.wbmjunior.speakeasy.core.media.MediaStore;
import io.github.wbmjunior.speakeasy.core.media.Upload;
import io.github.wbmjunior.speakeasy.net.Payloads;
import io.github.wbmjunior.speakeasy.net.SpeakNet;
import io.github.wbmjunior.speakeasy.server.ServerConfig;
import io.github.wbmjunior.speakeasy.server.SpeakEasyServer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import net.minecraft.server.MinecraftServer;

/** What each preset lets a player who isn't staff do, above all the camp preset for young players. */
final class PresetsClientTest {
    private PresetsClientTest() {}

    static final String BAD = "zorbleflax";

    /** Puts the test's blocked word in the word list and uses this preset's settings. */
    static void preset(Settings.Preset preset) {
        server(s -> {
            Path words = s.getServerDirectory().resolve("config").resolve(ServerConfig.WORDS);
            SpeakEasyServer.override(preset.defaults());
            SpeakEasyServer.get(s).reload(); // writes the default word list if it isn't there yet
            try {
                List<String> lines = new java.util.ArrayList<>(Files.readAllLines(words, StandardCharsets.UTF_8));
                if (!lines.contains(BAD)) {
                    lines.add(BAD);
                    Files.write(words, lines, StandardCharsets.UTF_8);
                }
            } catch (java.io.IOException e) {
                throw new AssertionError(e);
            }
            SpeakEasyServer.get(s).reload();
        });
        waitTicks(5);
    }

    static void run() {
        createWorld(false);
        check(!onServer(s -> SpeakEasyServer.get(s).isStaff(s.getPlayerList().getPlayers().getFirst())), "the player shouldn't be staff in a world without cheats");
        camp();
        approval();
        server(s -> SpeakEasyServer.override(null));
        leaveWorld();
    }

    private static void camp() {
        preset(Settings.Preset.CAMP);
        check(SpeakEasyClient.emoji(), "camp has emoji");
        check(!SpeakEasyClient.pictures(), "camp shouldn't offer players pictures");
        // A changed game that sends a picture anyway is turned down by the server.
        Path file = picture(40, 30, 0xD53A7B);
        client(mc -> {
            try {
                byte[] bytes = Files.readAllBytes(file);
                SpeakNet.sendToServer(new Payloads.UploadStart(900, bytes.length));
                for (int i = 0; i < Upload.chunks(bytes.length); i++) {
                    SpeakNet.sendToServer(new Payloads.UploadChunk(900, i, Arrays.copyOfRange(bytes, i * Upload.CHUNK, Math.min(bytes.length, (i + 1) * Upload.CHUNK))));
                }
            } catch (java.io.IOException e) {
                throw new AssertionError(e);
            }
        });
        waitTicks(40);
        check(onServer(TestGame::storedPictures).isEmpty(), "camp stored a picture from a player");
        // Only staff make channels; players join and talk in them, and none are invite-only.
        command("ch create kids");
        waitTicks(10);
        check(onServer(s -> SpeakEasyServer.get(s).book().get("kids").isEmpty()), "camp let a player make a channel");
        // The word filter covers plain chat, /msg and /me, and sees through disguises.
        int before = blocked();
        chat("plain " + BAD);
        command("msg " + myName() + " Z0RBLEFL4X");
        command("me says z.o.r.b.l.e.f.l.a.x");
        waitTicks(20);
        check(blocked() - before == 3, "camp's word filter stopped " + (blocked() - before) + " of 3 messages");
        // Six messages in ten seconds; the ones above counted, so wait those out first.
        waitTicks(210);
        for (int i = 1; i <= 9; i++) chat("message " + i);
        waitTicks(20);
        long sent = onServer(s -> SpeakEasyServer.get(s).recentMessages(s.getPlayerList().getPlayers().getFirst().getUUID()).stream()
                .filter(m -> m.startsWith("chat: message ")).count());
        check(sent == 6, "camp's rate limit let " + sent + " messages of 9 through, not 6");
        // Staff commands stay out of reach.
        command("speakeasy reload");
        waitTicks(5);
        check(!onClient(mc -> mc.getConnection().getCommands().getRoot().getChildren().stream().anyMatch(c -> c.getName().equals("speakeasy"))),
                "a player can see /speakeasy");
        shot("speakeasy-camp");
        waitTicks(200);
    }

    /** Open: pictures wait for staff, who see them first. */
    private static void approval() {
        preset(Settings.Preset.OPEN);
        waitFor("pictures to turn on", 100, mc -> SpeakEasyClient.pictures());
        Path file = picture(48, 32, 0x7B3AD5);
        client(mc -> Pictures.send(file));
        waitForServer("the picture to be stored", 400, s -> !storedPictures(s).isEmpty());
        waitTicks(10);
        String id = onServer(s -> storedPictures(s).getFirst());
        check(!approved(id), "a player's picture shouldn't be approved by itself");
        shot("speakeasy-picture-waiting");
        serverCommand("speakeasy pictures approve " + id.substring(0, 12));
        waitTicks(10);
        check(approved(id), "staff couldn't approve the picture");
        serverCommand("speakeasy pictures delete " + id);
        waitTicks(10);
        check(onServer(TestGame::storedPictures).isEmpty(), "staff couldn't delete the picture");
        shot("speakeasy-picture-deleted");
        // A muted player's game no longer offers pictures.
        serverCommand("speakeasy pictures mute " + myName());
        waitFor("the picture mute", 100, mc -> !SpeakEasyClient.pictures());
        serverCommand("speakeasy pictures unmute " + myName());
        waitFor("the picture unmute", 100, mc -> SpeakEasyClient.pictures());
    }

    private static boolean approved(String id) {
        return onServer(s -> SpeakEasyServer.get(s).media().get(id).map(MediaStore.Entry::approved).orElse(false));
    }

    /** How many messages the word filter has stopped, from the moderation log. */
    static int blocked() {
        return onServer((MinecraftServer s) -> {
            Path log = SpeakEasyServer.get(s).log().file();
            if (!Files.isRegularFile(log)) return 0;
            try {
                return (int) Files.readAllLines(log, StandardCharsets.UTF_8).stream().filter(l -> l.contains("Blocked from")).count();
            } catch (java.io.IOException e) {
                throw new AssertionError(e);
            }
        });
    }
}
