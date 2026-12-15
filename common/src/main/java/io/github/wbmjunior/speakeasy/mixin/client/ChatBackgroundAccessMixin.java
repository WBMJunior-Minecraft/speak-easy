package io.github.wbmjunior.speakeasy.mixin.client;

import io.github.wbmjunior.speakeasy.client.PictureRow;
import io.github.wbmjunior.speakeasy.client.Pictures;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Draws picture rows while chat is closed. */
@Mixin(targets = "net.minecraft.client.gui.components.ChatComponent$DrawingBackgroundGraphicsAccess")
abstract class ChatBackgroundAccessMixin {
    @Shadow @Final private GuiGraphicsExtractor graphics;

    @Inject(method = "handleMessage", at = @At("HEAD"), cancellable = true)
    private void speakeasy$picture(int textTop, float opacity, FormattedCharSequence message, CallbackInfoReturnable<Boolean> cir) {
        if (message instanceof PictureRow row) {
            Pictures.drawRow(graphics, row, textTop, opacity, null);
            cir.setReturnValue(false);
        }
    }
}
