package io.github.wbmjunior.speakeasy.clienttest;

import static io.github.wbmjunior.speakeasy.clienttest.TestGame.*;

import io.github.wbmjunior.speakeasy.client.MentionChat;
import io.github.wbmjunior.speakeasy.client.Pictures;
import io.github.wbmjunior.speakeasy.client.SpeakEasyClient;
import java.nio.file.Path;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;

/**
 * Speak Easy on a dedicated server that is already running, instead of the other tests: set SE_TEST_SERVER to its
 * address, and SE_TEST_PLAIN=1 if that server doesn't have Speak Easy. With SE_TEST_BOB=1 it also waits for a player
 * called Bob, whose game can be without Speak Easy, to mention it in chat.
 */
final class JoinClientTest {
    private JoinClientTest() {}

    static String server() {
        return System.getenv("SE_TEST_SERVER");
    }

    static void run() {
        if (System.getenv("SE_TEST_PLAIN") != null) plain();
        else speakEasy();
    }

    private static void plain() {
        // Come from a Speak Easy world, as a player would after singleplayer or another server.
        createWorld(true);
        leaveWorld();
        join();
        check(!SpeakEasyClient.serverHasMod(), "a plain server shouldn't look like it has Speak Easy");
        check(!SpeakEasyClient.pictures(), "pictures should be off on a plain server");
        chat("Hello plain server :heart: :tada: @" + myName());
        command("me waves :wave:");
        client(mc -> Pictures.send(picture(48, 32, 0x7B3AD5))); // should only say it can't
        waitTicks(20);
        // A picture still in the chat when a proxy moves the player here: drawing it asks this server for it.
        client(mc -> Pictures.showForTest("0".repeat(64)));
        screen(() -> new ChatScreen(""));
        shot("plain-server-chat");
        screen(() -> null);
        check(onClient(mc -> mc.level != null), "still connected to the plain server");
        leave();
    }

    private static void speakEasy() {
        join();
        waitFor("Speak Easy's hello", 200, mc -> SpeakEasyClient.serverHasMod());
        check(SpeakEasyClient.pictures(), "pictures should be on in the default (friends) preset");
        int before = MentionChat.mentionsSeen();
        chat("Hello server :wave: :tada:");
        Path file = picture(96, 64, 0x3A7BD5);
        client(mc -> Pictures.send(file));
        waitFor("the picture", 400, mc -> Pictures.readyCount() > 0);
        command("ch create mixed");
        waitFor("the new channel", 100, mc -> SpeakEasyClient.channels().contains("mixed"));
        command("ch talk mixed");
        waitFor("talking in the channel", 100, mc -> "mixed".equals(SpeakEasyClient.focus()));
        chat("only channel members see this :zipper_mouth:");
        waitTicks(10);
        command("ch talk all");
        waitFor("talking to everyone", 100, mc -> SpeakEasyClient.focus().isEmpty());
        if (System.getenv("SE_TEST_BOB") != null) {
            LOG.info("SE CLIENTTEST ready for Bob");
            waitFor("Bob to join", 20 * 120, mc -> MentionChat.online().stream().anyMatch(p -> p.getProfile().getName().equals("Bob")));
            command("ch invite mixed Bob");
            command("msg Bob a private hello :tada:");
            chat("hey @Bob :wave: welcome");
            Path second = picture(48, 32, 0x7B3AD5);
            client(mc -> Pictures.send(second));
            waitFor("Bob's mention", 20 * 120, mc -> MentionChat.mentionsSeen() > before);
            waitTicks(60);
        }
        screen(() -> new ChatScreen(""));
        shot("server-chat");
        screen(() -> null);
        leave();
        check(!SpeakEasyClient.serverHasMod() && SpeakEasyClient.channels().isEmpty(), "leaving the server should turn its features off");
        join();
        waitFor("the channel after coming back", 200, mc -> SpeakEasyClient.channels().contains("mixed"));
        command("ch delete mixed");
        waitFor("the channel to close", 100, mc -> !SpeakEasyClient.channels().contains("mixed"));
        leave();
    }

    private static void join() {
        String address = server();
        client(mc -> ConnectScreen.startConnecting(new TitleScreen(), mc, ServerAddress.parseString(address),
                new ServerData("test", address, ServerData.Type.OTHER), false, null));
        waitFor("joining " + address, 1200, mc -> mc.level != null && mc.player != null && mc.screen == null);
        waitTicks(40);
    }

    private static void leave() {
        client(mc -> {
            mc.level.disconnect();
            mc.disconnect();
            mc.setScreen(new TitleScreen());
        });
        waitTicks(40);
    }
}
