package io.github.wbmjunior.speakeasy.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import io.github.wbmjunior.speakeasy.compat.CompatScreen;
import io.github.wbmjunior.speakeasy.compat.McClient;
import io.github.wbmjunior.speakeasy.compat.Screens;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Shows one chat picture large. Any click or Esc goes back to chat. */
public final class PictureScreen extends CompatScreen {
    private final Screen back;
    private final Pictures.Post post;

    PictureScreen(Screen back, Pictures.Post post) {
        super(Component.translatable("speakeasy.client.viewer"));
        this.back = back;
        this.post = post;
    }

    @Override
    protected void draw(GuiGraphicsExtractor g) {
        Pictures.Pic pic = Pictures.pic(post.id);
        int maxW = width - 40, maxH = height - 50;
        double s = Math.min((double) maxW / post.width, (double) maxH / post.height);
        if (s > 1) s = Math.floor(s); // whole-number zoom keeps pixel art sharp
        int w = Math.max(1, (int) (post.width * s)), h = Math.max(1, (int) (post.height * s));
        int x = (width - w) / 2, y = 30 + (maxH - h) / 2;
        g.text(font, post.prefix, (width - font.width(post.prefix)) / 2, 12, 0xFFFFFFFF, true);
        switch (pic.state) {
            case READY -> McClient.blit(g, pic.texture, x, y, 0, Pictures.frame(pic) * pic.height, w, h,
                    pic.width, pic.height, pic.width, pic.height * pic.frames, 0xFFFFFFFF);
            case GONE -> centered(g, Component.translatable("speakeasy.client.picture_gone"), y + h / 2);
            default -> centered(g, Component.translatable("speakeasy.client.picture_loading"), y + h / 2);
        }
        if (post.pending) centered(g, Component.translatable("speakeasy.client.picture_pending"), height - 14);
    }

    private void centered(GuiGraphicsExtractor g, Component c, int y) {
        g.text(font, c, (width - font.width(c)) / 2, y, 0xFFDDDDDD, true);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        onClose();
        return true;
    }

    @Override
    public void onClose() {
        Screens.setScreen(back);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
