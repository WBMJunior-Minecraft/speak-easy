package io.github.wbmjunior.speakeasy.fabric.gametest;

import io.github.wbmjunior.speakeasy.compat.Screens;
import io.github.wbmjunior.speakeasy.client.MentionChat;
import io.github.wbmjunior.speakeasy.client.PictureScreen;
import io.github.wbmjunior.speakeasy.client.Pictures;
import io.github.wbmjunior.speakeasy.client.SpeakEasyClient;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.screens.ChatScreen;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Speak Easy in a real game: emoji in chat, :shortcode suggestions, the picker, channel tabs, and
 * a picture going from a file to the chat box and the viewer. Screenshots land in
 * build/run/clientGameTest/screenshots/.
 */
public class ChatClientTest implements FabricClientGameTest {
    static final Logger LOG = LoggerFactory.getLogger("SpeakEasyClientTest");

    @Override
    public void runTest(ClientGameTestContext context) {
        if (System.getenv("SE_TEST_ONLY_MIXED") != null || "hunt".equals(System.getenv("SE_TEST_ONLY"))) return;
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            TestCompat.waitForChunks(world);
            world.getServer().runCommand("time set noon");
            context.waitFor(c -> SpeakEasyClient.serverHasMod(), 100);
            check(SpeakEasyClient.pictures(), "pictures should be on in the default (friends) preset");

            // Emoji in chat, from a player and from the server.
            context.runOnClient(c -> c.getConnection().sendChat("Good morning :sunny: who wants to go mining? :pick: :gem:"));
            world.getServer().runCommand("say The server can use them too :tada: :heart:");
            context.waitTicks(10);
            context.takeScreenshot("speakeasy-emoji-chat-closed");

            // Someone mentioning you gets a gold bar and a ping; your own message doesn't.
            String me = context.computeOnClient(c -> c.getUser().getName());
            int before = context.computeOnClient(c -> MentionChat.mentionsSeen());
            context.runOnClient(c -> c.getConnection().sendChat("Talking to myself, @" + me));
            world.getServer().runCommand("tellraw @a \"<Alex> hey @" + me + " come see the base :house:\"");
            context.waitTicks(10);
            int after = context.computeOnClient(c -> MentionChat.mentionsSeen());
            check(after == before + 1, "one message should mention you, counted " + (after - before));
            context.setScreen(() -> new ChatScreen("", false));
            context.waitTicks(2);
            context.takeScreenshot("speakeasy-mention");
            context.setScreen(() -> null);

            // Typing :hea shows suggestions.
            context.setScreen(() -> new ChatScreen("", false));
            context.waitTicks(2);
            context.getInput().typeChars("I :hea");
            context.waitTicks(2);
            context.takeScreenshot("speakeasy-suggestions");
            // Like commands: the first Tab fills in the top suggestion and keeps the list open,
            // each Tab after fills in the next, and the list scrolls past the six on screen.
            context.getInput().pressKey(InputConstants.KEY_TAB);
            context.waitTicks(2);
            String first = boxText(context);
            check(first.equals("I :heart:"), "first Tab should fill in :heart:, got " + first);
            for (int i = 0; i < 7; i++) context.getInput().pressKey(InputConstants.KEY_TAB);
            context.waitTicks(2);
            context.takeScreenshot("speakeasy-suggestions-scrolled");
            String eighth = boxText(context);
            check(!eighth.equals("I :heart:") && eighth.startsWith("I :he") && eighth.endsWith(":"), "Tab should fill in each one it moves to, got " + eighth);
            for (int i = 0; i < 7; i++) context.getInput().pressKey(InputConstants.KEY_UP);
            context.waitTicks(1);
            check(boxText(context).equals("I :heart:"), "Up should fill in as it moves back, got " + boxText(context));
            context.getInput().pressKey(InputConstants.KEY_RETURN);
            context.waitTicks(2);
            String typed = context.computeOnClient(c -> ((ChatScreen) Screens.screen()).getFocused() instanceof net.minecraft.client.gui.components.EditBox b ? b.getValue() : "");
            check(typed.startsWith("I :heart: "), "Enter should finish the shortcode with :heart:, got " + typed);
            context.getInput().typeChars("this mod");
            context.getInput().pressKey(InputConstants.KEY_RETURN);
            context.waitTicks(10);

            // The picker, behind the smiley button at the right end of the chat box.
            context.setScreen(() -> new ChatScreen("", false));
            context.waitTicks(2);
            double scale = context.computeOnClient(c -> (double) c.getWindow().getGuiScale());
            int[] smiley = context.computeOnClient(c -> {
                var input = (net.minecraft.client.gui.components.EditBox) ((ChatScreen) Screens.screen()).getFocused();
                return new int[] {input.getX() + input.getWidth() + 9, input.getY() + 5};
            });
            context.getInput().setCursorPos(smiley[0] * scale, smiley[1] * scale);
            context.waitTicks(1);
            context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
            context.waitTicks(2);
            context.takeScreenshot("speakeasy-picker");
            context.getInput().pressKey(InputConstants.KEY_ESCAPE);
            context.waitTicks(2);
            context.setScreen(() -> null);

            // Channels: make one and talk in it.
            context.runOnClient(c -> c.getConnection().sendCommand("ch create builders"));
            context.waitFor(c -> SpeakEasyClient.channels().contains("builders"), 100);
            context.runOnClient(c -> c.getConnection().sendCommand("ch talk builders"));
            context.waitFor(c -> "builders".equals(SpeakEasyClient.focus()), 100);
            context.runOnClient(c -> c.getConnection().sendChat("Only builders see this :hammer:"));
            context.waitTicks(10);
            context.setScreen(() -> new ChatScreen("", false));
            context.waitTicks(2);
            context.takeScreenshot("speakeasy-channel-tabs");
            context.setScreen(() -> null);
            context.runOnClient(c -> c.getConnection().sendCommand("ch talk all"));
            context.waitFor(c -> "".equals(SpeakEasyClient.focus()), 100);

            // A picture: from a file, cleaned by the server, back into chat.
            Path file = picture();
            context.runOnClient(c -> Pictures.send(file));
            context.waitFor(c -> Pictures.readyCount() > 0, 400);
            context.waitTicks(5);
            context.takeScreenshot("speakeasy-picture-chat-closed");

            context.setScreen(() -> new ChatScreen("", false));
            context.waitTicks(2);
            int[] pic = context.computeOnClient(c -> new int[] {30, c.getWindow().getGuiScaledHeight() - 75});
            context.getInput().setCursorPos(pic[0] * scale, pic[1] * scale);
            context.waitTicks(2);
            context.takeScreenshot("speakeasy-picture-hover");
            context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
            context.waitForScreen(PictureScreen.class);
            context.waitTicks(2);
            context.takeScreenshot("speakeasy-picture-viewer");
            context.getInput().pressKey(InputConstants.KEY_ESCAPE);
            context.waitFor(c -> Screens.screen() instanceof ChatScreen);
            context.setScreen(() -> null);
            LOG.info("Speak Easy client test passed");
        }
    }

    private static Path picture() {
        try {
            BufferedImage img = new BufferedImage(96, 64, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = img.createGraphics();
            g.setColor(new Color(0x3A7BD5));
            g.fillRect(0, 0, 96, 64);
            g.setColor(new Color(0x7EC850));
            g.fillRect(0, 40, 96, 24);
            g.setColor(new Color(0xFFD23F));
            g.fillOval(64, 6, 22, 22);
            g.setColor(Color.WHITE);
            g.fillRect(10, 22, 30, 18);
            g.setColor(new Color(0xB5651D));
            g.fillRect(20, 30, 8, 10);
            g.dispose();
            Path out = Files.createTempFile("speakeasy-test", ".png");
            ImageIO.write(img, "png", out.toFile());
            return out;
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private static void check(boolean ok, String what) {
        if (!ok) throw new AssertionError(what);
    }

    private static String boxText(ClientGameTestContext context) {
        return context.computeOnClient(c -> ((ChatScreen) Screens.screen()).getFocused() instanceof net.minecraft.client.gui.components.EditBox b ? b.getValue() : "");
    }
}
