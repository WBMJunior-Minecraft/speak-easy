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
 * Regression tests from the round 7 bug hunt, on a dedicated server where the player isn't an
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

        if (!FAILED.isEmpty()) throw new AssertionError("Bug hunt checks failed: " + FAILED);
        ChatClientTest.LOG.info("Speak Easy bug hunt tests passed");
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
