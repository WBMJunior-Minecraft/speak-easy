package io.github.wbmjunior.speakeasy.mixin.client;

import io.github.wbmjunior.speakeasy.client.Pictures;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Gives a picture post extra chat lines, which the picture is drawn across. */
@Mixin(GuiMessage.class)
abstract class GuiMessageMixin {
    @Inject(method = "splitLines", at = @At("RETURN"), cancellable = true)
    private void speakeasy$pictureRows(Font font, int maxWidth, CallbackInfoReturnable<List<FormattedCharSequence>> cir) {
        List<FormattedCharSequence> lines = cir.getReturnValue();
        List<FormattedCharSequence> withRows = Pictures.addRows((GuiMessage) (Object) this, lines, maxWidth);
        if (withRows != lines) cir.setReturnValue(withRows);
    }
}
