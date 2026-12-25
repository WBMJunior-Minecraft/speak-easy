package io.github.wbmjunior.speakeasy.clienttest;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.wbmjunior.speakeasy.client.SpeakEasyClient;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import javax.imageio.ImageIO;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.GenericMessageScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Runs Speak Easy's client tests in a real game, on both loaders, since neither has a client game test API on 1.21.1.
 * The tests run on a thread of their own, like Fabric's do on 26.x, and reach the game through the methods here.
 * Only with -Dspeakeasy.clienttest=true; it quits the game when done. Screenshots land in screenshots/.
 */
public final class TestGame {
    static final Logger LOG = LoggerFactory.getLogger("Speak Easy client test");
    private static final Object TICK = new Object();
    private static long ticks;
    private static Thread runner;
    private static int worlds;

    private TestGame() {}

    public static boolean wanted() {
        return Boolean.getBoolean("speakeasy.clienttest");
    }

    /** Call at the end of every client tick. The first one on the title screen starts the tests. */
    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (runner == null && mc.getOverlay() == null && mc.screen instanceof TitleScreen) {
            runner = new Thread(TestGame::runAll, "Speak Easy client tests");
            runner.setDaemon(true);
            runner.start();
        }
        synchronized (TICK) {
            ticks++;
            TICK.notifyAll();
        }
    }

    private static void runAll() {
        try {
            if (JoinClientTest.server() != null) {
                JoinClientTest.run();
                LOG.info("SE CLIENTTEST PASSED");
                Minecraft.getInstance().stop();
                return;
            }
            // SE_TEST_ONLY=hunt skips the first two while working on a bug.
            if (!"hunt".equals(System.getenv("SE_TEST_ONLY"))) {
                ChatClientTest.run();
                LOG.info("SE CLIENTTEST chat passed");
                PresetsClientTest.run();
                LOG.info("SE CLIENTTEST presets passed");
            }
            BugHuntClientTest.run();
            LOG.info("SE CLIENTTEST bug hunt passed");
            LOG.info("SE CLIENTTEST PASSED");
        } catch (Throwable t) {
            LOG.error("SE CLIENTTEST FAILED", t);
        }
        Minecraft.getInstance().stop();
    }

    // ---- the client ----

    static <T> T onClient(Function<Minecraft, T> what) {
        Minecraft mc = Minecraft.getInstance();
        try {
            return mc.submit(() -> what.apply(mc)).get(120, TimeUnit.SECONDS);
        } catch (Exception e) {
            throw new AssertionError("The client didn't do what the test asked", e);
        }
    }

    static void client(Consumer<Minecraft> what) {
        onClient(mc -> {
            what.accept(mc);
            return null;
        });
    }

    static void waitTicks(int n) {
        synchronized (TICK) {
            long until = ticks + n, giveUp = System.currentTimeMillis() + 120_000;
            while (ticks < until) {
                if (System.currentTimeMillis() > giveUp) throw new AssertionError("The game stopped ticking");
                try {
                    TICK.wait(1000);
                } catch (InterruptedException e) {
                    throw new AssertionError(e);
                }
            }
        }
    }

    static void waitFor(String what, int maxTicks, Predicate<Minecraft> done) {
        for (int i = 0; i < maxTicks; i++) {
            if (onClient(done::test)) return;
            waitTicks(1);
        }
        throw new AssertionError("Timed out after " + maxTicks + " ticks waiting for " + what);
    }

    static void screen(Supplier<Screen> screen) {
        client(mc -> mc.setScreen(screen.get()));
        waitTicks(2);
    }

    static void chat(String message) {
        client(mc -> mc.getConnection().sendChat(message));
    }

    static void command(String withoutSlash) {
        client(mc -> mc.getConnection().sendCommand(withoutSlash));
    }

    static String myName() {
        return onClient(mc -> mc.getUser().getName());
    }

    static void shot(String name) {
        waitTicks(2); // let a frame with the latest state draw
        client(mc -> Screenshot.grab(mc.gameDirectory, name + ".png", mc.getMainRenderTarget(), message -> {}));
    }

    // ---- keyboard and mouse ----

    static void key(int key) {
        client(mc -> {
            long window = mc.getWindow().getWindow();
            mc.keyboardHandler.keyPress(window, key, 0, InputConstants.PRESS, 0);
            mc.keyboardHandler.keyPress(window, key, 0, InputConstants.RELEASE, 0);
        });
        waitTicks(1);
    }

    static void type(String text) {
        client(mc -> {
            for (char c : text.toCharArray()) mc.screen.charTyped(c, 0);
        });
        waitTicks(1);
    }

    /** Puts the mouse at a place given in the screen's own pixels. */
    static void mouse(double x, double y) {
        client(mc -> {
            try {
                // The real window's mouse can't be moved from here in a way the game notices.
                for (String name : new String[] {"xpos", "ypos"}) {
                    var field = MouseHandler.class.getDeclaredField(name);
                    field.setAccessible(true);
                    field.setDouble(mc.mouseHandler, name.equals("xpos")
                            ? x * mc.getWindow().getScreenWidth() / mc.getWindow().getGuiScaledWidth()
                            : y * mc.getWindow().getScreenHeight() / mc.getWindow().getGuiScaledHeight());
                }
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
        waitTicks(2);
    }

    static void click(double x, double y) {
        client(mc -> mc.screen.mouseClicked(x, y, InputConstants.MOUSE_BUTTON_LEFT));
        waitTicks(2);
    }

    // ---- worlds and their server ----

    /** Opens a new flat world. Without cheats the player is no operator, so the moderation rules apply to them. */
    static void createWorld(boolean cheats) {
        String name = "se-clienttest-" + System.currentTimeMillis() + "-" + worlds++;
        client(mc -> mc.createWorldOpenFlows().createFreshLevel(name,
                new LevelSettings(name, GameType.CREATIVE, false, Difficulty.PEACEFUL, cheats, new GameRules(), WorldDataConfiguration.DEFAULT),
                new WorldOptions(1L, false, false),
                r -> r.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(), mc.screen));
        waitFor("the world to open", 1200, mc -> mc.player != null && mc.level != null && mc.screen == null && mc.getSingleplayerServer() != null
                && !mc.getSingleplayerServer().getPlayerList().getPlayers().isEmpty());
        waitFor("Speak Easy's hello", 200, mc -> SpeakEasyClient.serverHasMod());
        serverCommand("time set noon");
        waitTicks(40);
    }

    static void leaveWorld() {
        client(mc -> {
            mc.level.disconnect();
            mc.disconnect(new GenericMessageScreen(Component.literal("Saving")));
            mc.setScreen(new TitleScreen());
        });
        waitTicks(20);
    }

    static <T> T onServer(Function<MinecraftServer, T> what) {
        MinecraftServer s = Minecraft.getInstance().getSingleplayerServer();
        try {
            return s.submit(() -> what.apply(s)).get(120, TimeUnit.SECONDS);
        } catch (Exception e) {
            throw new AssertionError("The server didn't do what the test asked", e);
        }
    }

    static void server(Consumer<MinecraftServer> what) {
        onServer(s -> {
            what.accept(s);
            return null;
        });
    }

    /** Runs a command as the server's console. */
    static void serverCommand(String command) {
        server(s -> s.getCommands().performPrefixedCommand(s.createCommandSourceStack(), command));
    }

    static void waitForServer(String what, int maxTicks, Predicate<MinecraftServer> done) {
        for (int i = 0; i < maxTicks; i++) {
            if (onServer(done::test)) return;
            waitTicks(1);
        }
        throw new AssertionError("Timed out after " + maxTicks + " ticks waiting for " + what);
    }

    // ---- shared by the tests ----

    static void check(boolean ok, String what) {
        if (!ok) throw new AssertionError(what);
    }

    /** A small picture file to send. */
    static Path picture(int width, int height, int color) {
        try {
            BufferedImage img = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = img.createGraphics();
            g.setColor(new Color(color));
            g.fillRect(0, 0, width, height);
            g.setColor(new Color(0x7EC850));
            g.fillRect(0, height * 5 / 8, width, height * 3 / 8);
            g.setColor(new Color(0xFFD23F));
            g.fillOval(width * 2 / 3, height / 10, height / 3, height / 3);
            g.setColor(Color.WHITE);
            g.fillRect(width / 10, height / 3, width * 3 / 10, height * 7 / 24);
            g.dispose();
            Path out = Files.createTempFile("speakeasy-test", ".png");
            ImageIO.write(img, "png", out.toFile());
            return out;
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

    /** The ids of the pictures the server has stored. */
    static List<String> storedPictures(MinecraftServer s) {
        Path dir = io.github.wbmjunior.speakeasy.server.SpeakEasyServer.get(s).media().dir();
        if (!Files.isDirectory(dir)) return List.of();
        try (var files = Files.list(dir)) {
            return files.map(f -> f.getFileName().toString()).filter(n -> n.endsWith(".png")).map(n -> n.substring(0, n.length() - 4)).toList();
        } catch (java.io.IOException e) {
            return List.of();
        }
    }
}
