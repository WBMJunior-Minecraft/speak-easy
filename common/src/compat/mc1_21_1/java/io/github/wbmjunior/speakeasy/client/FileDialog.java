package io.github.wbmjunior.speakeasy.client;

import io.github.wbmjunior.speakeasy.SpeakEasy;
import io.github.wbmjunior.speakeasy.compat.Screens;
import java.nio.file.Path;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.tinyfd.TinyFileDialogs;

/**
 * Opens the system's own file picker. Minecraft 1.21.1 has no picker of its own, so this uses the tiny file
 * dialogs library that ships with the game. It waits for the player, so it runs off the game's thread.
 */
final class FileDialog {
    private FileDialog() {}

    private static volatile boolean open;

    static void openPicture(Consumer<Path> chosen) {
        if (open) return;
        open = true;
        Thread t = new Thread(() -> {
            if (!available()) {
                open = false;
                Minecraft.getInstance().execute(() -> Screens.chat().addMessage(
                        Component.translatable("speakeasy.client.no_picker").withStyle(ChatFormatting.RED)));
                return;
            }
            try (MemoryStack stack = MemoryStack.stackPush()) {
                PointerBuffer patterns = stack.mallocPointer(4);
                for (String p : new String[] {"*.png", "*.jpg", "*.jpeg", "*.gif"}) patterns.put(stack.UTF8(p));
                patterns.flip();
                String path = TinyFileDialogs.tinyfd_openFileDialog("Pick a picture", null, patterns, "Pictures", false);
                if (path != null) chosen.accept(Path.of(path));
            } catch (Throwable e) {
                SpeakEasy.LOG.warn("Couldn't open the file picker", e);
            } finally {
                open = false;
            }
        }, "Speak Easy file picker");
        t.setDaemon(true);
        t.start();
    }

    /**
     * Linux has no file picker of its own; the library borrows one from zenity, kdialog or the like. Without any, it
     * would ask for a file name in the terminal the game was started from, where nobody looks.
     */
    private static boolean available() {
        try {
            // Asks which program would show a question, without showing one. These few can't pick files.
            if (!TinyFileDialogs.tinyfd_messageBox("tinyfd_query", "", "yesno", "question", false)) return false;
            String with = TinyFileDialogs.tinyfd_getGlobalChar("tinyfd_response");
            return with == null || !with.contains("message") && !with.contains("notifysend");
        } catch (Throwable e) {
            SpeakEasy.LOG.warn("Couldn't look for a file picker", e);
            return false;
        }
    }
}
