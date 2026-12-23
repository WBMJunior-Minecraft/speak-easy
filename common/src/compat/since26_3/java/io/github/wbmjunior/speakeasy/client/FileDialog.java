package io.github.wbmjunior.speakeasy.client;

import io.github.wbmjunior.speakeasy.SpeakEasy;
import java.nio.file.Path;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import org.lwjgl.sdl.SDLDialog;
import org.lwjgl.sdl.SDL_DialogFileCallback;
import org.lwjgl.sdl.SDL_DialogFileFilter;
import org.lwjgl.system.MemoryUtil;

/** Opens the system's own file picker (through SDL, which the game already uses for its window). */
final class FileDialog {
    private FileDialog() {}

    private static boolean open;

    static void openPicture(Consumer<Path> chosen) {
        if (open) return;
        open = true;
        // SDL keeps using the filter list until the callback runs, so it lives off the stack.
        java.nio.ByteBuffer name = MemoryUtil.memUTF8("Pictures");
        java.nio.ByteBuffer pattern = MemoryUtil.memUTF8("png;jpg;jpeg;gif");
        SDL_DialogFileFilter.Buffer filters = SDL_DialogFileFilter.malloc(1);
        filters.get(0).name(name).pattern(pattern);
        Runnable cleanup = () -> {
            filters.free();
            MemoryUtil.memFree(name);
            MemoryUtil.memFree(pattern);
        };
        SDL_DialogFileCallback[] holder = new SDL_DialogFileCallback[1];
        holder[0] = SDL_DialogFileCallback.create((userdata, filelist, filter) -> {
            try {
                if (filelist != 0L) {
                    long first = MemoryUtil.memGetAddress(filelist);
                    if (first != 0L) {
                        String path = MemoryUtil.memUTF8(first);
                        chosen.accept(Path.of(path));
                    }
                }
            } catch (Exception e) {
                SpeakEasy.LOG.warn("File picker failed", e);
            } finally {
                Minecraft.getInstance().execute(() -> {
                    open = false;
                    holder[0].free();
                    cleanup.run();
                });
            }
        });
        try {
            SDLDialog.SDL_ShowOpenFileDialog(holder[0], 0L, Minecraft.getInstance().getWindow().handle(), filters, (CharSequence) null, false);
        } catch (Throwable t) {
            SpeakEasy.LOG.warn("Couldn't open the file picker", t);
            open = false;
            holder[0].free();
            cleanup.run();
        }
    }
}
