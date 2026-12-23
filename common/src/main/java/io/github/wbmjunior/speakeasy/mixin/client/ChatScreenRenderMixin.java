package io.github.wbmjunior.speakeasy.mixin.client;

import io.github.wbmjunior.speakeasy.client.ChatExtras;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Draws the chat box extras over the chat screen. */
@Mixin(ChatScreen.class)
abstract class ChatScreenRenderMixin extends Screen {
    protected ChatScreenRenderMixin(Component title) {
        super(title);
    }

    @Inject(method = "render", at = @At("TAIL"))
    private void speakeasy$render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        ChatExtras extras = ((ChatExtras.Holder) this).speakeasy$extras();
        if (extras == null) return;
        // In front of the chat lines, whose text the game draws at depth 50, and behind tooltips, at 400.
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 150);
        extras.render(graphics, mouseX, mouseY);
        graphics.pose().popPose();
    }
}
