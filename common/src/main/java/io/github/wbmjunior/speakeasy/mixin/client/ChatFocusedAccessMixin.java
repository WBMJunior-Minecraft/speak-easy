package io.github.wbmjunior.speakeasy.mixin.client;

import io.github.wbmjunior.speakeasy.client.PictureRow;
import io.github.wbmjunior.speakeasy.client.Pictures;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Draws picture rows while chat is open, and notices the mouse over them. */
@Mixin(targets = "net.minecraft.client.gui.components.ChatComponent$DrawingFocusedGraphicsAccess")
abstract class ChatFocusedAccessMixin {
    @Shadow @Final private GuiGraphicsExtractor graphics;
    @Shadow @Final private Font font;
    @Shadow @Final private int globalMouseX;
    @Shadow @Final private int globalMouseY;

    @Shadow
    private boolean isMouseOver(int left, int top, int right, int bottom) {
        throw new AssertionError();
    }

    @Inject(method = "handleMessage", at = @At("HEAD"), cancellable = true)
    private void speakeasy$picture(int textTop, float opacity, FormattedCharSequence message, CallbackInfoReturnable<Boolean> cir) {
        if (message instanceof PictureRow row) {
            boolean over = Pictures.drawRow(graphics, row, textTop, opacity, this::isMouseOver);
            if (over) graphics.setTooltipForNextFrame(font, Component.translatable("speakeasy.client.picture_click"), globalMouseX, globalMouseY);
            cir.setReturnValue(over);
        }
    }
}
