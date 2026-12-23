package io.github.wbmjunior.speakeasy.clienttest;

import static io.github.wbmjunior.speakeasy.clienttest.TestGame.*;

import io.github.wbmjunior.speakeasy.client.Pictures;
import io.github.wbmjunior.speakeasy.client.SpeakEasyClient;
import io.github.wbmjunior.speakeasy.core.Settings;
import io.github.wbmjunior.speakeasy.core.chat.ChannelBook;
import io.github.wbmjunior.speakeasy.net.Payloads;
import io.github.wbmjunior.speakeasy.net.SpeakNet;
import io.github.wbmjunior.speakeasy.server.PictureService;
import io.github.wbmjunior.speakeasy.server.SpeakEasyServer;
import java.nio.file.Path;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;

/**
 * Regression tests from the bug hunt on the main branch, in a world without cheats, where the player isn't an
 * operator, so the moderation rules apply to them like any other player.
 */
final class BugHuntClientTest {
    private BugHuntClientTest() {}

    static void run() {
        createWorld(false);
        PresetsClientTest.preset(Settings.Preset.OPEN);

        // 1. The word filter covers /msg and /me, not only plain chat.
        int before = PresetsClientTest.blocked();
        chat("plain " + PresetsClientTest.BAD);
        command("msg " + myName() + " whispered " + PresetsClientTest.BAD);
        command("me says " + PresetsClientTest.BAD);
        waitTicks(20);
        int caught = PresetsClientTest.blocked() - before;
        check(caught == 3, "the word filter should stop plain chat, /msg and /me; it stopped " + caught);

        // 2. Being in more channels than one packet lists doesn't disconnect you.
        server(s -> {
            SpeakEasyServer se = SpeakEasyServer.get(s);
            ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
            ChannelBook.Rules rules = se.rules();
            for (int i = 0; i < 300; i++) {
                String name = "room" + i;
                se.book().create(UUID.randomUUID(), name, false, true, rules, System.currentTimeMillis());
                se.book().join(p.getUUID(), name, true, rules);
            }
            se.sendChannels(p);
        });
        waitTicks(40);
        check(onClient(mc -> mc.getConnection() != null && mc.level != null), "a long channel list disconnected the player");
        check(!SpeakEasyClient.channels().isEmpty(), "the channel list should still arrive");

        // 3. A picture asked for while downloads are rate limited still loads, a little later.
        server(s -> SpeakEasyServer.override(Settings.Preset.FRIENDS.defaults()));
        waitFor("pictures to turn on", 100, mc -> SpeakEasyClient.pictures());
        Path file = picture(40, 30, 0xD53A7B);
        client(mc -> Pictures.send(file));
        waitForServer("the picture to be stored", 400, s -> storedPictures(s).size() == 1);
        String id = onServer(s -> storedPictures(s).getFirst());
        waitFor("the picture to show", 400, mc -> Pictures.showForTest(id));
        client(mc -> {
            // Use up the download allowance on other pictures, as scrolling through a lot of
            // them would, then ask for this one again as a fresh look would.
            String other = "0".repeat(64);
            for (int i = 0; i < 70; i++) SpeakNet.sendToServer(new Payloads.PictureRequest(other));
            Pictures.forgetForTest(id);
            Pictures.showForTest(id);
        });
        // The limit is per minute, and a silent request is sent again after 10 seconds.
        waitFor("a picture asked for during the download rate limit", 1600, mc -> Pictures.showForTest(id));
        server(s -> SpeakEasyServer.override(null));
        leaveWorld();

        // 4. Leaving a world while a picture is still being cleaned doesn't block pictures in the
        // next world. Cleaning is held up for 3 seconds so the world is sure to close first.
        PictureService.slowCleaningForTest(3000);
        createWorld(false);
        waitFor("pictures to turn on", 200, mc -> SpeakEasyClient.pictures());
        Path first = picture(40, 30, 0xD53A7B);
        client(mc -> Pictures.send(first));
        waitForServer("the picture to be cleaned", 200, s -> PictureService.cleaningForTest() > 0);
        leaveWorld();
        PictureService.slowCleaningForTest(0);
        createWorld(false);
        waitFor("pictures to turn on", 200, mc -> SpeakEasyClient.pictures());
        waitTicks(80); // the first world's cleaning has finished by now
        Path second = picture(40, 30, 0xD53A7B);
        client(mc -> Pictures.send(second));
        waitForServer("a picture in the next world after leaving one mid-clean", 300, s -> !storedPictures(s).isEmpty());

        // 5. The last world's "left" signal can arrive late; it mustn't wipe this world's Speak Easy.
        waitTicks(400);
        check(onClient(mc -> SpeakEasyClient.serverHasMod() && SpeakEasyClient.pictures()),
                "a late signal from leaving the last world turned Speak Easy off in this one");
        leaveWorld();
    }
}
