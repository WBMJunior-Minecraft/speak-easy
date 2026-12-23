package io.github.wbmjunior.speakeasy.mixin.client;

import io.github.wbmjunior.speakeasy.client.ChatExtras;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Draws the chat box extras over the chat screen. The drawing method's arguments differ by version; this is for 26.1 to 26.3. */
@Mixin(ChatScreen.class)
abstract class ChatScreenRenderMixin extends Screen {
    protected ChatScreenRenderMixin(Component title) {
        super(title);
    }

    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void speakeasy$render(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        ChatExtras extras = ((ChatExtras.Holder) this).speakeasy$extras();
        if (extras == null) return;
        int mx = (int) minecraft.mouseHandler.getScaledXPos(minecraft.getWindow());
        int my = (int) minecraft.mouseHandler.getScaledYPos(minecraft.getWindow());
        extras.render(graphics, mx, my);
    }
}
