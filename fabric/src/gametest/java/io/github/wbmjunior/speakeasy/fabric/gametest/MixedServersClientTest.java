package io.github.wbmjunior.speakeasy.fabric.gametest;

import io.github.wbmjunior.speakeasy.client.MentionChat;
import io.github.wbmjunior.speakeasy.client.Pictures;
import io.github.wbmjunior.speakeasy.client.SpeakEasyClient;
import io.github.wbmjunior.speakeasy.core.Settings;
import io.github.wbmjunior.speakeasy.server.ServerConfig;
import io.github.wbmjunior.speakeasy.server.SpeakEasyServer;
import java.nio.charset.StandardCharsets;
import java.nio.file.StandardOpenOption;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;

/**
 * Speak Easy against servers it doesn't control: a plain 26.4 server without the mod, and a
 * Speak Easy server with a plain 26.4 player on it. Both servers run outside the test, so it only
 * runs when scripts/run-mixed-servers.sh sets SE_TEST_VANILLA_SERVER and SE_TEST_VANILLA_PLAYER.
 */
public class MixedServersClientTest implements FabricClientGameTest {
    private static final String BAD = "zorbleflax";

    @Override
    public void runTest(ClientGameTestContext context) {
        String vanilla = System.getenv("SE_TEST_VANILLA_SERVER");
        boolean bob = System.getenv("SE_TEST_VANILLA_PLAYER") != null;
        if (vanilla == null && !bob) return;
        if (vanilla != null) onVanillaServer(context, vanilla);
        try {
            if (bob) besideVanillaPlayer(context);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
        ChatClientTest.LOG.info("Speak Easy mixed servers test passed");
    }

    /** A player with Speak Easy on a server without it. */
    private static void onVanillaServer(ClientGameTestContext context, String address) {
        // Come from a Speak Easy world, as a player would after singleplayer or another server.
        try (var world = context.worldBuilder().create()) {
            TestCompat.waitForChunks(world);
            context.waitFor(c -> SpeakEasyClient.serverHasMod(), 200);
        }
        context.waitTicks(20);
        ChatClientTest.LOG.info("MIXED: after leaving a Speak Easy world, serverHasMod={} pictures={}",
                context.computeOnClient(c -> SpeakEasyClient.serverHasMod()), context.computeOnClient(c -> SpeakEasyClient.pictures()));
        join(context, address);
        context.waitTicks(40);
        check(!SpeakEasyClient.serverHasMod(), "a plain server shouldn't look like it has Speak Easy");
        check(!SpeakEasyClient.pictures(), "pictures should be off on a plain server");
        String me = context.computeOnClient(c -> c.getUser().getName());
        context.runOnClient(c -> c.getConnection().sendChat("Hello plain server :heart: :tada: @" + me));
        context.runOnClient(c -> c.getConnection().sendCommand("msg " + me + " whisper :wave:"));
        context.runOnClient(c -> c.getConnection().sendCommand("me waves :wave:"));
        Path file = picture();
        context.runOnClient(c -> Pictures.send(file)); // should only say it can't
        context.waitTicks(20);
        context.setScreen(() -> new ChatScreen("", false));
        context.waitTicks(3);
        context.takeScreenshot("mixed-plain-server-chat");
        context.setScreen(() -> null);
        check(context.computeOnClient(c -> c.level != null), "still connected to the plain server");
        leave(context);
    }

    /**
     * A player with Speak Easy on a Speak Easy server, next to a plain 26.4 player called Bob that
     * the script starts and types for. The script watches this log for the MIXED lines.
     */
    private static void besideVanillaPlayer(ClientGameTestContext context) throws Exception {
        java.util.Properties props = new java.util.Properties();
        props.setProperty("max-players", "10");
        props.setProperty("white-list", "false");
        try (TestDedicatedServerContext server = context.worldBuilder().createServer(props)) {
            server.runOnServer(s -> {
                Settings f = Settings.Preset.FRIENDS.defaults();
                // Friends, with the word filter on so Bob's messages can be checked against it.
                SpeakEasyServer.override(new Settings(f.preset(), f.channelsEnabled(), f.channelsPerPlayer(), f.privateChannels(),
                        f.maxMembers(), f.emoji(), f.images(), f.maxImageKb(), f.maxGifFrames(), f.imagesPerMinute(),
                        f.imageExpiryDays(), f.chatPerTenSeconds(), true, f.reports(), f.staffLevel()));
                Path words = s.getServerDirectory().resolve("config").resolve(ServerConfig.WORDS);
                SpeakEasyServer.get(s).reload();
                Files.writeString(words, System.lineSeparator() + BAD + System.lineSeparator(), StandardCharsets.UTF_8,
                        StandardOpenOption.CREATE, StandardOpenOption.APPEND);
                SpeakEasyServer.get(s).reload();
            });
            try (var conn = server.connect()) {
                TestCompat.waitForChunks(conn);
                context.waitFor(c -> SpeakEasyClient.serverHasMod(), 200);
                ChatClientTest.LOG.info("MIXED: ready for Bob");
                ServerWait.until(context, server, s -> s.getPlayerList().getPlayerByName("Bob") != null, 20 * 180);
                ServerPlayer bob = server.computeOnServer(s -> s.getPlayerList().getPlayerByName("Bob"));
                check(!server.computeOnServer(s -> io.github.wbmjunior.speakeasy.net.SpeakNet.hasMod(bob)), "Bob shouldn't look like he has the mod");
                int before = context.computeOnClient(c -> MentionChat.mentionsSeen());
                ChatClientTest.LOG.info("MIXED: Bob can talk");
                // Bob says hello with an emoji and a mention of us.
                context.waitFor(c -> MentionChat.mentionsSeen() > before, 20 * 60);
                ChatClientTest.LOG.info("MIXED: Bob's mention arrived and pinged");
                context.runOnClient(c -> c.getConnection().sendChat("hey @Bob :wave: welcome"));
                context.waitTicks(10);
                Path file = picture();
                context.waitFor(c -> SpeakEasyClient.pictures(), 100);
                context.runOnClient(c -> Pictures.send(file));
                context.runOnClient(c -> c.getConnection().sendCommand("ch create mixed"));
                context.waitFor(c -> SpeakEasyClient.channels().contains("mixed"), 100);
                context.runOnClient(c -> c.getConnection().sendCommand("ch invite mixed Bob"));
                context.runOnClient(c -> c.getConnection().sendCommand("ch talk mixed"));
                context.waitFor(c -> "mixed".equals(SpeakEasyClient.focus()), 100);
                context.runOnClient(c -> c.getConnection().sendChat("only channel members see this"));
                context.waitTicks(10);
                context.runOnClient(c -> c.getConnection().sendCommand("ch talk all"));
                context.waitFor(c -> SpeakEasyClient.focus().isEmpty(), 100);
                context.runOnClient(c -> c.getConnection().sendCommand("msg Bob a private hello :tada:"));
                ChatClientTest.LOG.info("MIXED: Bob can join the channel");
                // Bob joins the channel and talks there, then tries a blocked word in /msg.
                ServerWait.until(context, server, s -> SpeakEasyServer.get(s).book().get("mixed").map(c -> c.has(bob.getUUID())).orElse(false), 20 * 90);
                ChatClientTest.LOG.info("MIXED: Bob joined the channel");
                ServerWait.until(context, server, s -> blockedFromBob(s), 20 * 90);
                ChatClientTest.LOG.info("MIXED: Bob's blocked /msg was stopped");
                context.waitTicks(300); // the script takes Bob's screenshot now
                context.setScreen(() -> new ChatScreen("", false));
                context.waitTicks(3);
                context.takeScreenshot("mixed-beside-plain-player");
                context.setScreen(() -> null);
                ChatClientTest.LOG.info("MIXED: done");
            }
            server.runOnServer(s -> SpeakEasyServer.override(null));
        }
    }

    private static boolean blockedFromBob(MinecraftServer s) {
        try {
            Path log = SpeakEasyServer.get(s).log().file();
            return Files.isRegularFile(log) && Files.readAllLines(log, StandardCharsets.UTF_8).stream()
                    .anyMatch(l -> l.contains("Blocked from Bob"));
        } catch (java.io.IOException e) {
            return false;
        }
    }

    private static void join(ClientGameTestContext context, String address) {
        context.runOnClient(c -> ConnectScreen.startConnecting(new TitleScreen(), c, ServerAddress.parseString(address),
                new ServerData("test", address, ServerData.Type.OTHER), false, null));
        context.waitFor(c -> c.level != null && c.player != null, 1200);
        context.waitTicks(20);
    }

    private static void leave(ClientGameTestContext context) {
        context.runOnClient(c -> c.disconnect(new TitleScreen(), false));
        context.waitFor(c -> c.level == null, 600);
        context.waitTicks(20);
    }

    private static Path picture() {
        try {
            BufferedImage img = new BufferedImage(48, 32, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = img.createGraphics();
            g.setColor(new Color(0x7B3AD5));
            g.fillRect(0, 0, 48, 32);
            g.dispose();
            Path out = Files.createTempFile("speakeasy-mixed", ".png");
            ImageIO.write(img, "png", out.toFile());
            return out;
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private static void check(boolean ok, String what) {
        if (!ok) throw new AssertionError(what);
    }
}
