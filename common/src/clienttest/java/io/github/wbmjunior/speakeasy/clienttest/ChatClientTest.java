package io.github.wbmjunior.speakeasy.clienttest;

import static io.github.wbmjunior.speakeasy.clienttest.TestGame.*;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.wbmjunior.speakeasy.client.EmojiChat;
import io.github.wbmjunior.speakeasy.client.MentionChat;
import io.github.wbmjunior.speakeasy.client.PictureScreen;
import io.github.wbmjunior.speakeasy.client.Pictures;
import io.github.wbmjunior.speakeasy.client.SpeakEasyClient;
import io.github.wbmjunior.speakeasy.compat.Screens;
import io.github.wbmjunior.speakeasy.core.emoji.Emoji;
import java.nio.file.Path;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.network.chat.Component;

/**
 * Speak Easy in a real game: emoji in chat, :shortcode suggestions, the picker, channel tabs, and
 * a picture going from a file to the chat box and the viewer.
 */
final class ChatClientTest {
    private ChatClientTest() {}

    static void run() {
        createWorld(true);
        check(SpeakEasyClient.pictures(), "pictures should be on in the default (friends) preset");

        // Every emoji has its letter in Speak Easy's font, all the same width, and still reads as text.
        client(mc -> {
            for (Emoji e : SpeakEasyClient.index().all()) {
                Component icon = EmojiChat.icon(e);
                check(mc.font.width(icon) == 9, "the emoji " + e.code() + " is " + mc.font.width(icon) + " wide");
                check(icon.getString().equals(e.chars().isEmpty() ? e.code() : e.chars()), e.code() + " reads as " + icon.getString());
            }
            String text = "Hi :wave: @you :not_an_emoji: \uD83C\uDF89";
            check(EmojiChat.decorate(Component.literal(text)).getString().equals("Hi \uD83D\uDC4B @you :not_an_emoji: \uD83C\uDF89"),
                    "chat with emoji reads as " + EmojiChat.decorate(Component.literal(text)).getString());
        });

        // Emoji in chat, from a player and from the server.
        chat("Good morning :sunny: who wants to go mining? :pick: :gem:");
        serverCommand("say The server can use them too :tada: :heart:");
        waitTicks(10);
        shot("speakeasy-emoji-chat-closed");

        // Someone mentioning you gets a gold bar and a ping; your own message doesn't.
        String me = myName();
        int before = MentionChat.mentionsSeen();
        chat("Talking to myself, @" + me);
        serverCommand("tellraw @a \"<Alex> hey @" + me + " come see the base :house:\"");
        waitTicks(10);
        int after = MentionChat.mentionsSeen();
        check(after == before + 1, "one message should mention you, counted " + (after - before));
        screen(() -> new ChatScreen(""));
        shot("speakeasy-mention");
        screen(() -> null);

        // Typing :hea shows suggestions.
        screen(() -> new ChatScreen(""));
        type("I :hea");
        shot("speakeasy-suggestions");
        // Like commands: the first Tab fills in the top suggestion and keeps the list open,
        // each Tab after fills in the next, and the list scrolls past the six on screen.
        key(InputConstants.KEY_TAB);
        check(boxText().equals("I :heart:"), "first Tab should fill in :heart:, got " + boxText());
        for (int i = 0; i < 7; i++) key(InputConstants.KEY_TAB);
        shot("speakeasy-suggestions-scrolled");
        String eighth = boxText();
        check(!eighth.equals("I :heart:") && eighth.startsWith("I :he") && eighth.endsWith(":"), "Tab should fill in each one it moves to, got " + eighth);
        for (int i = 0; i < 7; i++) key(InputConstants.KEY_UP);
        check(boxText().equals("I :heart:"), "Up should fill in as it moves back, got " + boxText());
        key(InputConstants.KEY_RETURN);
        check(boxText().startsWith("I :heart: "), "Enter should finish the shortcode with :heart:, got " + boxText());
        type("this mod");
        key(InputConstants.KEY_RETURN);
        waitTicks(10);
        check(onClient(mc -> mc.screen == null), "Enter should send the message and close chat");

        // The picker, behind the smiley button at the right end of the chat box.
        screen(() -> new ChatScreen(""));
        int[] smiley = onClient(mc -> new int[] {box().getX() + box().getWidth() + 9, box().getY() + 5});
        mouse(smiley[0], smiley[1]);
        click(smiley[0], smiley[1]);
        shot("speakeasy-picker");
        // Pick the first emoji in it.
        int[] first = onClient(mc -> new int[] {mc.screen.width - 144 - 2 + 9, box().getY() - 3 - 118 + 18 + 7});
        mouse(first[0], first[1]);
        shot("speakeasy-picker-hover");
        click(first[0], first[1]);
        check(boxText().equals(onClient(mc -> SpeakEasyClient.index().all().getFirst().code()) + " "), "the picker put in " + boxText());
        key(InputConstants.KEY_ESCAPE);
        check(onClient(mc -> mc.screen instanceof ChatScreen), "Esc should close the picker and leave chat open");
        screen(() -> null);

        // Channels: make one and talk in it.
        command("ch create builders");
        waitFor("the new channel", 100, mc -> SpeakEasyClient.channels().contains("builders"));
        command("ch talk builders");
        waitFor("talking in the channel", 100, mc -> "builders".equals(SpeakEasyClient.focus()));
        chat("Only builders see this :hammer:");
        waitTicks(10);
        screen(() -> new ChatScreen(""));
        shot("speakeasy-channel-tabs");
        screen(() -> null);
        command("ch talk all");
        waitFor("talking to everyone", 100, mc -> "".equals(SpeakEasyClient.focus()));

        // A picture: from a file, cleaned by the server, back into chat.
        Path file = picture(96, 64, 0x3A7BD5);
        client(mc -> Pictures.send(file));
        waitFor("the picture", 400, mc -> Pictures.readyCount() > 0);
        waitTicks(5);
        shot("speakeasy-picture-chat-closed");

        screen(() -> new ChatScreen(""));
        int[] pic = onClient(mc -> new int[] {30, mc.getWindow().getGuiScaledHeight() - 75});
        mouse(pic[0], pic[1]);
        shot("speakeasy-picture-hover");
        click(pic[0], pic[1]);
        check(onClient(mc -> mc.screen instanceof PictureScreen), "clicking a picture should open it");
        shot("speakeasy-picture-viewer");
        key(InputConstants.KEY_ESCAPE);
        check(onClient(mc -> mc.screen instanceof ChatScreen), "Esc should go from the picture back to chat");
        // Scrolled up, away from the picture, a click there does nothing.
        mouse(pic[0], 20);
        click(pic[0], pic[1]);
        check(onClient(mc -> mc.screen instanceof ChatScreen), "a click away from the mouse opened a picture");
        // Changing the chat's size lays its lines out again; the picture must come back with them.
        client(mc -> {
            mc.options.chatScale().set(0.6);
            Screens.chat().rescaleChat();
        });
        shot("speakeasy-small-chat");
        client(mc -> mc.options.chatScale().set(1.0));
        client(mc -> Screens.chat().rescaleChat());
        screen(() -> null);
        leaveWorld();
        check(!SpeakEasyClient.serverHasMod() && !SpeakEasyClient.pictures(), "leaving the world should turn its features off");
    }

    /** The chat box; client thread only. */
    private static EditBox box() {
        return (EditBox) Screens.screen().getFocused();
    }

    private static String boxText() {
        return onClient(mc -> Screens.screen() != null && Screens.screen().getFocused() instanceof EditBox b ? b.getValue() : "");
    }
}
