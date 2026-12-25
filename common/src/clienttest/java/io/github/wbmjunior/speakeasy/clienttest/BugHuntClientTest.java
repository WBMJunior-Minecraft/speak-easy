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
        secondHunt();
    }

    private static final java.util.List<String> FAILED = new java.util.ArrayList<>();

    /** Runs one part; a failure is noted and the next part still runs. */
    private static void part(String name, Runnable test) {
        try {
            test.run();
        } catch (AssertionError e) {
            LOG.error("SE CLIENTTEST failed: {}", name, e);
            FAILED.add(name + ": " + e.getMessage());
        } finally {
            server(s -> SpeakEasyServer.override(null));
            waitTicks(5);
        }
    }

    /** Bugs found on 1.21.1 itself. */
    private static void secondHunt() {
        createWorld(false);
        part("spam", BugHuntClientTest::channelChatCountsAsChat);
        part("channels off", BugHuntClientTest::channelsTurnedOff);
        part("channel line", BugHuntClientTest::channelNamesCanBeClicked);
        part("new operator", BugHuntClientTest::operatorsGetPicturesAtOnce);
        part("muted elsewhere", BugHuntClientTest::mutedByAnotherMod);
        part("picture for a channel you left", BugHuntClientTest::channelPictureStaysThere);
        if (noFilePicker()) part("file picker", BugHuntClientTest::missingFilePickerIsExplained);
        leaveWorld();
        check(FAILED.isEmpty(), String.join("; ", FAILED));
    }

    /** Vanilla kicks a player who floods the chat. Talking in a channel has to count as chatting too. */
    private static void channelChatCountsAsChat() {
        command("ch create flood");
        waitFor("the channel", 100, mc -> "flood".equals(SpeakEasyClient.focus()));
        int before = spam();
        for (int i = 0; i < 5; i++) chat("in the channel " + i);
        waitTicks(5);
        check(spam() - before >= 60, "five messages to a channel didn't count toward vanilla's spam limit (" + before + " to " + spam() + ")");
    }

    /** Turning channels off sends plain chat to everyone again, and takes the tabs away. */
    private static void channelsTurnedOff() {
        server(s -> SpeakEasyServer.override(settings("channels.enabled", "false")));
        waitTicks(10);
        chat("after channels were turned off");
        command("ch say flood through the command");
        waitTicks(20);
        java.util.List<String> said = onServer(s -> SpeakEasyServer.get(s).recentMessages(s.getPlayerList().getPlayers().getFirst().getUUID()));
        check(said.contains("chat: after channels were turned off"), "plain chat still went to a channel: " + said);
        check(!said.contains("#flood: through the command"), "/ch say still worked");
        check(onClient(mc -> SpeakEasyClient.channels().isEmpty() && SpeakEasyClient.focus().isEmpty()), "the channel tabs are still there");
        server(s -> SpeakEasyServer.override(null));
        waitFor("the channel tabs to come back", 100, mc -> "flood".equals(SpeakEasyClient.focus()));
    }

    /** Every channel name in the /ch line can be clicked, not only the one you talk in. */
    private static void channelNamesCanBeClicked() {
        command("ch create other");
        waitFor("the second channel", 100, mc -> "other".equals(SpeakEasyClient.focus()));
        command("ch");
        waitTicks(10);
        for (String name : new String[] {"[#flood]", "[#other]"}) {
            check(onClient(mc -> clickable(mc, "Your channels", name)), name + " can't be clicked");
        }
    }

    /** Becoming (or no longer being) staff changes what you can post without rejoining. */
    private static void operatorsGetPicturesAtOnce() {
        server(s -> SpeakEasyServer.override(settings("images.who_can_post", "staff")));
        waitFor("pictures to turn off", 100, mc -> !SpeakEasyClient.pictures());
        server(s -> s.getPlayerList().op(s.getPlayerList().getPlayers().getFirst().getGameProfile()));
        try {
            waitFor("pictures to turn on for a new operator", 100, mc -> SpeakEasyClient.pictures());
        } finally {
            server(s -> s.getPlayerList().deop(s.getPlayerList().getPlayers().getFirst().getGameProfile()));
        }
        waitFor("pictures to turn off for a former operator", 100, mc -> !SpeakEasyClient.pictures());
    }

    /** A player muted by Server Utility Commands can't talk in a channel or post pictures either. */
    private static void mutedByAnotherMod() {
        command("ch talk flood");
        waitFor("the channel", 100, mc -> "flood".equals(SpeakEasyClient.focus()));
        waitFor("pictures to turn on", 100, mc -> SpeakEasyClient.pictures());
        var muted = net.wbmjunior.serverutilitycommands.moderation.Mutes.MUTED;
        java.util.UUID me = onServer(s -> s.getPlayerList().getPlayers().getFirst().getUUID());
        server(s -> muted.add(me));
        try {
            chat("typed while muted");
            command("ch say flood said while muted");
            waitTicks(20);
            java.util.List<String> said = onServer(s -> SpeakEasyServer.get(s).recentMessages(me));
            check(said.stream().noneMatch(m -> m.contains("while muted")), "a muted player still talked in a channel: " + said);
            check(onClient(mc -> said(mc, "You're muted (test)")), "the muted player wasn't told why");
            waitFor("the picture button to go away", 100, mc -> !SpeakEasyClient.pictures());
        } finally {
            server(s -> muted.remove(me));
        }
        chat("typed after the mute");
        waitTicks(20);
        check(onServer(s -> SpeakEasyServer.get(s).recentMessages(me)).contains("#flood: typed after the mute"), "chat didn't come back after the mute");
        waitFor("the picture button to come back", 100, mc -> SpeakEasyClient.pictures());
    }

    /** A picture sent to a channel must not go to everyone when its sender leaves the channel before it's ready. */
    private static void channelPictureStaysThere() {
        command("ch talk flood");
        waitFor("the channel", 100, mc -> "flood".equals(SpeakEasyClient.focus()));
        waitFor("pictures to turn on", 100, mc -> SpeakEasyClient.pictures());
        PictureService.slowCleaningForTest(1500);
        try {
            Path file = picture(40, 30, 0x24A148);
            client(mc -> Pictures.send(file));
            waitForServer("the picture to arrive", 200, s -> PictureService.cleaningForTest() > 0);
            command("ch leave flood");
            waitForServer("the picture to be ready", 200, s -> PictureService.cleaningForTest() == 0);
            waitTicks(10);
            java.util.List<String> said = onServer(s -> SpeakEasyServer.get(s).recentMessages(s.getPlayerList().getPlayers().getFirst().getUUID()));
            check(said.stream().noneMatch(m -> m.startsWith("chat: [picture")), "a picture meant for a channel went to everyone: " + said);
        } finally {
            PictureService.slowCleaningForTest(0);
        }
    }

    /** On a computer without a file picker (some Linux setups), the picture button says so instead of doing nothing. */
    private static void missingFilePickerIsExplained() {
        waitFor("pictures to turn on", 100, mc -> SpeakEasyClient.pictures());
        client(mc -> Pictures.chooseAndSend());
        waitFor("word that there is no file picker", 200, mc -> said(mc, "file picker"));
    }

    private static Settings settings(String key, String value) {
        java.util.Properties p = new java.util.Properties();
        p.setProperty(key, value);
        return Settings.read(p).settings();
    }

    private static boolean noFilePicker() {
        if (!System.getProperty("os.name").equals("Linux")) return false;
        try {
            Process which = new ProcessBuilder("sh", "-c", "command -v zenity || command -v kdialog || command -v yad || command -v qarma || command -v matedialog || command -v shellementary || python3 -c 'import tkinter' || python2 -c 'import tkinter'").start();
            return which.waitFor() != 0;
        } catch (java.io.IOException | InterruptedException e) {
            return false;
        }
    }

    /** Vanilla's count toward its spam kick, which goes up by 20 for each message and down by one each tick. */
    private static int spam() {
        return onServer(s -> {
            try {
                var f = net.minecraft.server.network.ServerGamePacketListenerImpl.class.getDeclaredField("chatSpamTickCount");
                f.setAccessible(true);
                return f.getInt(s.getPlayerList().getPlayers().getFirst().connection);
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
    }

    @SuppressWarnings("unchecked")
    private static java.util.List<net.minecraft.network.chat.Component> messages(net.minecraft.client.Minecraft mc) {
        try {
            var f = net.minecraft.client.gui.components.ChatComponent.class.getDeclaredField("allMessages");
            f.setAccessible(true);
            return ((java.util.List<net.minecraft.client.GuiMessage>) f.get(mc.gui.getChat())).stream().map(net.minecraft.client.GuiMessage::content).toList();
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private static boolean said(net.minecraft.client.Minecraft mc, String part) {
        return messages(mc).stream().anyMatch(m -> m.getString().contains(part));
    }

    private static boolean clickable(net.minecraft.client.Minecraft mc, String line, String part) {
        for (var m : messages(mc)) {
            if (!m.getString().startsWith(line)) continue;
            return m.visit((style, text) -> text.contains(part) && style.getClickEvent() != null ? java.util.Optional.of(true) : java.util.Optional.<Boolean>empty(),
                    net.minecraft.network.chat.Style.EMPTY).isPresent();
        }
        return false;
    }
}
