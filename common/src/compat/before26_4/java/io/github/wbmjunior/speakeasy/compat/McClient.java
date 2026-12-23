package io.github.wbmjunior.speakeasy.compat;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

/** Client-side game calls whose names changed between 26.x versions. This copy is for 26.1 to 26.3. */
public final class McClient {
    private McClient() {}

    public static void sprite(GuiGraphicsExtractor g, Identifier sprite, int x, int y, int w, int h) {
        g.blitSprite(RenderPipelines.GUI_TEXTURED, sprite, x, y, w, h);
    }

    public static void blit(GuiGraphicsExtractor g, Identifier texture, int x, int y, float u, float v, int w, int h,
                            int srcW, int srcH, int texW, int texH, int color) {
        g.blit(RenderPipelines.GUI_TEXTURED, texture, x, y, u, v, w, h, srcW, srcH, texW, texH, color);
    }

    /** Uploads a picture as a texture. Doesn't keep the image; the caller still closes it. Returns what to forget later. */
    public static AutoCloseable showPicture(Identifier id, NativeImage image, String label) {
        // The texture owns the image it's given, so it gets its own copy.
        NativeImage copy = new NativeImage(image.getWidth(), image.getHeight(), false);
        copy.copyFrom(image);
        Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(() -> label, copy));
        return () -> {};
    }

    public static void forgetPicture(Identifier id, AutoCloseable handle) {
        // Releasing the texture closes it, and its image with it.
        Minecraft.getInstance().getTextureManager().release(id);
    }

    /** The bell a mention rings. */
    public static void bell(float pitch, float volume) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_BELL.value(), pitch, volume));
    }
}
