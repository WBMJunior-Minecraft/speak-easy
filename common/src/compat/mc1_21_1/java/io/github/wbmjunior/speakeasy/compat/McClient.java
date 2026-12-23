package io.github.wbmjunior.speakeasy.compat;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;

/** Client-side game calls whose names or shapes differ from 26.x. This copy is for 1.21.1. */
public final class McClient {
    private McClient() {}

    public static void sprite(GuiGraphics g, ResourceLocation sprite, int x, int y, int w, int h) {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        g.blitSprite(sprite, x, y, w, h);
        RenderSystem.disableBlend();
    }

    public static void blit(GuiGraphics g, ResourceLocation texture, int x, int y, float u, float v, int w, int h,
                            int srcW, int srcH, int texW, int texH, int color) {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        g.setColor((color >> 16 & 255) / 255F, (color >> 8 & 255) / 255F, (color & 255) / 255F, (color >>> 24) / 255F);
        g.blit(texture, x, y, w, h, u, v, srcW, srcH, texW, texH);
        g.setColor(1, 1, 1, 1);
        RenderSystem.disableBlend();
    }

    /** Where the mouse is, in the open screen's own pixels. */
    public static double mouseX() {
        Minecraft mc = Minecraft.getInstance();
        return mc.mouseHandler.xpos() * mc.getWindow().getGuiScaledWidth() / mc.getWindow().getScreenWidth();
    }

    public static double mouseY() {
        Minecraft mc = Minecraft.getInstance();
        return mc.mouseHandler.ypos() * mc.getWindow().getGuiScaledHeight() / mc.getWindow().getScreenHeight();
    }

    /** Shows a tooltip at the mouse once the open screen has finished drawing. */
    public static void tooltip(Component text) {
        Screen screen = Minecraft.getInstance().screen;
        if (screen != null) screen.setTooltipForNextRenderPass(text);
    }

    /** Uploads a picture as a texture. Doesn't keep the image; the caller still closes it. Returns what to forget later. */
    public static AutoCloseable showPicture(ResourceLocation id, NativeImage image, String label) {
        // The texture owns the image it's given, so it gets its own copy.
        NativeImage copy = new NativeImage(image.getWidth(), image.getHeight(), false);
        copy.copyFrom(image);
        Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(copy));
        return () -> {};
    }

    public static void forgetPicture(ResourceLocation id, AutoCloseable handle) {
        // Releasing the texture closes it, and its image with it.
        Minecraft.getInstance().getTextureManager().release(id);
    }

    /** The bell a mention rings. */
    public static void bell(float pitch, float volume) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_BELL.value(), pitch, volume));
    }
}
