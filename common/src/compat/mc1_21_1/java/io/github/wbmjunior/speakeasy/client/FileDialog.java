package io.github.wbmjunior.speakeasy.client;

import io.github.wbmjunior.speakeasy.SpeakEasy;
import java.nio.file.Path;
import java.util.function.Consumer;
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
}
