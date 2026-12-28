package io.github.wbmjunior.speakeasy.fabric.gametest;

import io.github.wbmjunior.speakeasy.client.Pictures;
import io.github.wbmjunior.speakeasy.client.SpeakEasyClient;
import io.github.wbmjunior.speakeasy.core.Settings;
import io.github.wbmjunior.speakeasy.core.chat.ChannelBook;
import io.github.wbmjunior.speakeasy.net.Payloads;
import io.github.wbmjunior.speakeasy.net.SpeakNet;
import io.github.wbmjunior.speakeasy.server.PictureService;
import io.github.wbmjunior.speakeasy.server.ServerConfig;
import io.github.wbmjunior.speakeasy.server.SpeakEasyServer;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import javax.imageio.ImageIO;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * Regression tests from the bug hunts, on a dedicated server where the player isn't an
 * operator, so the moderation rules apply to them like any other player.
 */
public class BugHuntClientTest implements FabricClientGameTest {
    private static final String BAD = "zorbleflax";

    @Override
    public void runTest(ClientGameTestContext context) {
        if (System.getenv("SE_TEST_ONLY_MIXED") != null) return;
        try {
            run(context);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private void run(ClientGameTestContext context) throws Exception {
        secondHunt(context);
        // SE_TEST_ONLY=hunt skips the rest while working on a bug.
        if (!"hunt".equals(System.getenv("SE_TEST_ONLY"))) firstHunt(context);
        if (!FAILED.isEmpty()) throw new AssertionError("Bug hunt checks failed: " + FAILED);
        ChatClientTest.LOG.info("Speak Easy bug hunt tests passed");
    }

    /** Bugs found while hunting on 1.21.1 that were on 26.x too. */
    private static void secondHunt(ClientGameTestContext context) throws Exception {
        try (TestDedicatedServerContext server = context.worldBuilder().createServer()) {
            server.runOnServer(s -> SpeakEasyServer.override(Settings.Preset.FRIENDS.defaults()));
            try (var conn = server.connect()) {
                TestCompat.waitForChunks(conn);
                context.waitFor(c -> SpeakEasyClient.pictures(), 200);

                // Vanilla kicks a player who floods the chat. Talking in a channel has to count as chatting too.
                context.runOnClient(c -> c.getConnection().sendCommand("ch create flood"));
                context.waitFor(c -> "flood".equals(SpeakEasyClient.focus()), 100);
                context.waitTicks(40);
                int before = server.computeOnServer(BugHuntClientTest::spam);
                context.runOnClient(c -> {
                    for (int i = 0; i < 5; i++) c.getConnection().sendChat("in the channel " + i);
                });
                context.waitTicks(10);
                int after = server.computeOnServer(BugHuntClientTest::spam);
                soft(after - before >= 60, "five messages to a channel didn't count toward vanilla's spam limit (" + before + " to " + after + ")");

                // Every channel name in the /ch line can be clicked, not only the one you talk in.
                context.runOnClient(c -> c.getConnection().sendCommand("ch create other"));
                context.waitFor(c -> "other".equals(SpeakEasyClient.focus()), 100);
                context.runOnClient(c -> c.getConnection().sendCommand("ch"));
                context.waitTicks(10);
                for (String name : List.of("[#flood]", "[#other]")) {
                    soft(context.computeOnClient(c -> clickable(name)), name + " can't be clicked in the /ch line");
                }

                // Turning channels off sends plain chat to everyone again, and takes the tabs away.
                context.waitTicks(200); // out of the chat rate limit
                server.runOnServer(s -> SpeakEasyServer.override(settings("channels.enabled", "false")));
                context.waitTicks(10);
                context.runOnClient(c -> c.getConnection().sendChat("after channels were turned off"));
                context.runOnClient(c -> c.getConnection().sendCommand("ch say flood through the command"));
                context.waitTicks(20);
                List<String> said = server.computeOnServer(s -> SpeakEasyServer.get(s).recentMessages(first(s).getUUID()));
                soft(said.contains("chat: after channels were turned off"), "plain chat still went to a channel: " + said);
                soft(!said.contains("#flood: through the command"), "/ch say still worked with channels off");
                soft(context.computeOnClient(c -> SpeakEasyClient.channels().isEmpty() && SpeakEasyClient.focus().isEmpty()),
                        "the channel tabs are still there with channels off");
                server.runOnServer(s -> SpeakEasyServer.override(Settings.Preset.FRIENDS.defaults()));
                context.waitTicks(10);
                soft(context.computeOnClient(c -> "other".equals(SpeakEasyClient.focus())), "the channel tabs didn't come back");

                // A player muted by Server Utility Commands can't talk in a channel or post pictures either.
                var muted = net.wbmjunior.serverutilitycommands.moderation.Mutes.MUTED;
                context.runOnClient(c -> c.getConnection().sendCommand("ch talk flood"));
                context.waitFor(c -> "flood".equals(SpeakEasyClient.focus()), 100);
                context.waitTicks(200); // out of the chat rate limit
                server.runOnServer(s -> muted.add(first(s).getUUID()));
                context.runOnClient(c -> c.getConnection().sendChat("typed while muted"));
                context.runOnClient(c -> c.getConnection().sendCommand("ch say flood said while muted"));
                context.waitTicks(30);
                List<String> whileMuted = server.computeOnServer(s -> SpeakEasyServer.get(s).recentMessages(first(s).getUUID()));
                soft(whileMuted.stream().noneMatch(m -> m.contains("while muted")), "a muted player still talked in a channel: " + whileMuted);
                soft(context.computeOnClient(c -> line("You're muted (test)") != null), "the muted player wasn't told why");
                soft(!context.computeOnClient(c -> SpeakEasyClient.pictures()), "a muted player could still post pictures");
                server.runOnServer(s -> muted.clear());
                context.waitTicks(30);
                context.runOnClient(c -> c.getConnection().sendChat("typed after the mute"));
                context.waitTicks(20);
                soft(server.computeOnServer(s -> SpeakEasyServer.get(s).recentMessages(first(s).getUUID())).contains("#flood: typed after the mute"),
                        "chat didn't come back after the mute");
                soft(context.computeOnClient(c -> SpeakEasyClient.pictures()), "the picture button didn't come back after the mute");

                // A picture sent to a channel must not go to everyone when its sender leaves the channel before it's ready.
                PictureService.slowCleaningForTest(1500);
                Path early = picture();
                context.runOnClient(c -> Pictures.send(early));
                ServerWait.until(context, server, s -> PictureService.cleaningForTest() > 0, 200);
                context.runOnClient(c -> c.getConnection().sendCommand("ch leave flood"));
                ServerWait.until(context, server, s -> PictureService.cleaningForTest() == 0, 200);
                context.waitTicks(10);
                PictureService.slowCleaningForTest(0);
                List<String> afterLeaving = server.computeOnServer(s -> SpeakEasyServer.get(s).recentMessages(first(s).getUUID()));
                soft(afterLeaving.stream().noneMatch(m -> m.startsWith("chat: [picture")), "a picture meant for a channel went to everyone: " + afterLeaving);

                // Becoming (or no longer being) staff changes what you can post without rejoining.
                server.runOnServer(s -> SpeakEasyServer.override(settings("images.who_can_post", "staff")));
                context.waitFor(c -> !SpeakEasyClient.pictures(), 100);
                server.runOnServer(s -> s.getPlayerList().op(first(s).nameAndId()));
                context.waitTicks(30);
                soft(context.computeOnClient(c -> SpeakEasyClient.pictures()), "a new operator couldn't post pictures before rejoining");
                server.runOnServer(s -> s.getPlayerList().deop(first(s).nameAndId()));
                context.waitTicks(30);
                soft(!context.computeOnClient(c -> SpeakEasyClient.pictures()), "a former operator could still post pictures");
            }
            server.runOnServer(s -> SpeakEasyServer.override(null));
        }
    }

    private static ServerPlayer first(MinecraftServer s) {
        return s.getPlayerList().getPlayers().getFirst();
    }

    private static Settings settings(String key, String value) {
        java.util.Properties p = new java.util.Properties();
        p.setProperty(key, value);
        return Settings.read(p).settings();
    }

    /** Vanilla's count toward its spam kick, which goes up by 20 for each message and down by one each tick. */
    private static int spam(MinecraftServer s) throws ReflectiveOperationException {
        var f = net.minecraft.server.network.ServerGamePacketListenerImpl.class.getDeclaredField("chatSpamThrottler");
        f.setAccessible(true);
        Object throttler = f.get(first(s).connection);
        for (var count : throttler.getClass().getDeclaredFields()) {
            if (count.getType() != int.class || java.lang.reflect.Modifier.isFinal(count.getModifiers())) continue;
            count.setAccessible(true);
            return count.getInt(throttler);
        }
        throw new AssertionError("no count in " + throttler.getClass());
    }

    /** The newest line in the player's chat that starts like this, or null. */
    private static net.minecraft.network.chat.Component line(String start) throws ReflectiveOperationException {
        var chat = io.github.wbmjunior.speakeasy.compat.Screens.chat();
        var messages = net.minecraft.client.gui.components.ChatComponent.class.getDeclaredField("allMessages");
        messages.setAccessible(true);
        for (Object message : (List<?>) messages.get(chat)) {
            var content = message.getClass().getMethod("content");
            if (content.invoke(message) instanceof net.minecraft.network.chat.Component line && line.getString().startsWith(start)) return line;
        }
        return null;
    }

    /** Whether the player's /ch line has something to click on this channel's name. */
    private static boolean clickable(String name) throws ReflectiveOperationException {
        var line = line("Your channels");
        return line != null && clickable(line, name);
    }

    /** Walks the parts by hand, as the ready-made ways to do that differ between 26.x versions. */
    private static boolean clickable(net.minecraft.network.chat.Component line, String name) {
        if (line.getStyle().getClickEvent() != null && line.getString().contains(name)) return true;
        return line.getSiblings().stream().anyMatch(part -> clickable(part, name));
    }

    /** Bugs from the round 7 hunt. */
    private static void firstHunt(ClientGameTestContext context) throws Exception {
        try (TestDedicatedServerContext server = context.worldBuilder().createServer()) {
            server.runOnServer(s -> {
                SpeakEasyServer.override(Settings.Preset.OPEN.defaults());
                Path words = s.getServerDirectory().resolve("config").resolve(ServerConfig.WORDS);
                SpeakEasyServer.get(s).reload(); // writes the default word list if it isn't there yet
                Files.writeString(words, System.lineSeparator() + BAD + System.lineSeparator(), StandardCharsets.UTF_8,
                        StandardOpenOption.CREATE, StandardOpenOption.APPEND);
                SpeakEasyServer.get(s).reload();
            });
            try (var conn = server.connect()) {
                TestCompat.waitForChunks(conn);
                context.waitFor(c -> SpeakEasyClient.serverHasMod(), 200);
                String me = context.computeOnClient(c -> c.getUser().getName());

                // 1. The word filter covers /msg and /me, not only plain chat.
                int before = blocked(server);
                context.runOnClient(c -> c.getConnection().sendChat("plain " + BAD));
                context.runOnClient(c -> c.getConnection().sendCommand("msg " + me + " whispered " + BAD));
                context.runOnClient(c -> c.getConnection().sendCommand("me says " + BAD));
                context.waitTicks(20);
                int caught = blocked(server) - before;
                ChatClientTest.LOG.info("Word filter blocked {} of 3 messages", caught);
                soft(caught == 3, "the word filter should stop plain chat, /msg and /me; it stopped " + caught);

                // 2. Being in more channels than one packet lists doesn't disconnect you.
                server.runOnServer(s -> {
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
                context.waitTicks(40);
                boolean connected = context.computeOnClient(c -> c.getConnection() != null && c.level != null);
                check(connected, "a long channel list disconnected the player");
                int listed = context.computeOnClient(c -> SpeakEasyClient.channels().size());
                check(listed > 0, "the channel list should still arrive, got " + listed);

                // 3. A picture asked for while downloads are rate limited still loads, a little later.
                server.runOnServer(s -> SpeakEasyServer.override(Settings.Preset.FRIENDS.defaults()));
                context.waitFor(c -> SpeakEasyClient.pictures(), 100);
                Path file = picture();
                context.runOnClient(c -> Pictures.send(file));
                ServerWait.until(context, server, s -> hasPng(SpeakEasyServer.get(s).media().dir()), 400);
                String id = server.computeOnServer(BugHuntClientTest::onlyPicture);
                context.waitFor(c -> Pictures.showForTest(id), 400);
                context.runOnClient(c -> {
                    // Use up the download allowance on other pictures, as scrolling through a lot of
                    // them would, then ask for this one again as a fresh look would.
                    String other = "0".repeat(64);
                    for (int i = 0; i < 70; i++) SpeakNet.sendToServer(new Payloads.PictureRequest(other));
                    Pictures.forgetForTest(id);
                    Pictures.showForTest(id);
                });
                try {
                    context.waitFor(c -> Pictures.showForTest(id), 600);
                    ChatClientTest.LOG.info("Picture loaded again after the rate limit");
                } catch (AssertionError e) {
                    soft(false, "a picture asked for during the download rate limit never loaded");
                }
            }
            server.runOnServer(s -> SpeakEasyServer.override(null));
        }

        // 4. Leaving a world while a picture is still being cleaned doesn't block pictures in the
        // next world. Cleaning is held up for 3 seconds so the world is sure to close first.
        PictureService.slowCleaningForTest(3000);
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            TestCompat.waitForChunks(world);
            context.waitFor(c -> SpeakEasyClient.pictures(), 200);
            Path first = picture();
            context.runOnClient(c -> Pictures.send(first));
            ServerWait.until(context, world.getServer(), s -> PictureService.cleaningForTest() > 0, 200);
        }
        PictureService.slowCleaningForTest(0);
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            TestCompat.waitForChunks(world);
            context.waitFor(c -> SpeakEasyClient.pictures(), 200);
            context.waitTicks(80); // the first world's cleaning has finished by now
            Path second = picture();
            context.runOnClient(c -> Pictures.send(second));
            try {
                ServerWait.until(context, world.getServer(), s -> hasPng(SpeakEasyServer.get(s).media().dir()), 300);
                ChatClientTest.LOG.info("Pictures work in the next world after leaving one mid-clean");
            } catch (AssertionError e) {
                soft(false, "leaving a world while a picture was being cleaned blocked pictures in the next world");
            }
            // 5. The last world's "left" signal can arrive late; it mustn't wipe this world's Speak Easy.
            context.waitTicks(400);
            soft(context.computeOnClient(c -> SpeakEasyClient.serverHasMod() && SpeakEasyClient.pictures()),
                    "a late signal from leaving the last world turned Speak Easy off in this one");
        }
    }

    private static int blocked(TestDedicatedServerContext server) throws Exception {
        return server.computeOnServer(s -> {
            Path log = SpeakEasyServer.get(s).log().file();
            if (!Files.isRegularFile(log)) return 0;
            return (int) Files.readAllLines(log, StandardCharsets.UTF_8).stream().filter(l -> l.contains("Blocked from")).count();
        });
    }

    private static String onlyPicture(MinecraftServer s) throws Exception {
        Path dir = SpeakEasyServer.get(s).media().dir();
        try (Stream<Path> files = Files.list(dir)) {
            List<String> ids = files.map(f -> f.getFileName().toString()).filter(n -> n.endsWith(".png"))
                    .map(n -> n.substring(0, n.length() - 4)).toList();
            check(ids.size() == 1, "expected one stored picture, found " + ids);
            return ids.getFirst();
        }
    }

    private static boolean hasPng(Path dir) {
        if (!Files.isDirectory(dir)) return false;
        try (Stream<Path> files = Files.list(dir)) {
            return files.anyMatch(f -> f.getFileName().toString().endsWith(".png"));
        } catch (java.io.IOException e) {
            return false;
        }
    }

    private static Path picture() {
        try {
            BufferedImage img = new BufferedImage(40, 30, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = img.createGraphics();
            g.setColor(new Color(0xD53A7B));
            g.fillRect(0, 0, 40, 30);
            g.dispose();
            Path out = Files.createTempFile("speakeasy-bughunt", ".png");
            ImageIO.write(img, "png", out.toFile());
            return out;
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private static final List<String> FAILED = new java.util.ArrayList<>();

    /** Notes a failed check and carries on, so one run shows every bug. */
    private static void soft(boolean ok, String what) {
        if (!ok) {
            ChatClientTest.LOG.error("CHECK FAILED: {}", what);
            FAILED.add(what);
        }
    }

    private static void check(boolean ok, String what) {
        if (!ok) throw new AssertionError(what);
    }
}
