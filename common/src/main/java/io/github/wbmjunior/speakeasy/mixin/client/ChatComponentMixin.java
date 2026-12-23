package io.github.wbmjunior.speakeasy.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import io.github.wbmjunior.speakeasy.client.EmojiChat;
import io.github.wbmjunior.speakeasy.client.MentionChat;
import io.github.wbmjunior.speakeasy.client.PictureRow;
import io.github.wbmjunior.speakeasy.client.Pictures;
import java.util.List;
import net.minecraft.client.GuiMessage;
import net.minecraft.client.GuiMessageTag;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Turns :shortcodes: into emoji and colors @mentions as chat arrives, ties picture posts to their chat line,
 * and gives those posts extra lines with the picture drawn across them.
 */
@Mixin(ChatComponent.class)
abstract class ChatComponentMixin {
    @Shadow
    public abstract double getScale();

    @ModifyVariable(method = "addMessage(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;Lnet/minecraft/client/GuiMessageTag;)V",
            at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private Component speakeasy$emoji(Component message) {
        try {
            return MentionChat.decorate(EmojiChat.decorate(message));
        } catch (RuntimeException e) {
            return message; // never lose a chat message over a decoration
        }
    }

    // Runs after the one above, which works out whether the message mentions you.
    @ModifyVariable(method = "addMessage(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;Lnet/minecraft/client/GuiMessageTag;)V",
            at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private @Nullable GuiMessageTag speakeasy$mentionTag(@Nullable GuiMessageTag tag) {
        return MentionChat.tag(tag);
    }

    @Inject(method = "addMessageToDisplayQueue", at = @At("HEAD"))
    private void speakeasy$linkPicture(GuiMessage message, CallbackInfo ci) {
        Pictures.link(message);
    }

    /** Gives a picture post extra chat lines, which the picture is drawn across. */
    @WrapOperation(method = "addMessageToDisplayQueue", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/components/ComponentRenderUtils;wrapComponents(Lnet/minecraft/network/chat/FormattedText;ILnet/minecraft/client/gui/Font;)Ljava/util/List;"))
    private List<FormattedCharSequence> speakeasy$pictureRows(FormattedText text, int maxWidth, Font font,
                                                              Operation<List<FormattedCharSequence>> original,
                                                              @Local(argsOnly = true) GuiMessage message) {
        return Pictures.addRows(message, original.call(text, maxWidth, font), maxWidth);
    }

    /** Draws a picture's rows, and notices the mouse over them while chat is open. */
    @WrapOperation(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphics;drawString(Lnet/minecraft/client/gui/Font;Lnet/minecraft/util/FormattedCharSequence;III)I"))
    private int speakeasy$drawPicture(GuiGraphics graphics, Font font, FormattedCharSequence line, int x, int y, int color,
                                      Operation<Integer> original, @Local(argsOnly = true, ordinal = 1) int mouseX,
                                      @Local(argsOnly = true, ordinal = 2) int mouseY, @Local(argsOnly = true) boolean focused) {
        if (!(line instanceof PictureRow row)) return original.call(graphics, font, line, x, y, color);
        // The mouse, moved into the space the chat is drawn in: scaled, and 4 pixels in from the left.
        double mx = mouseX / getScale() - 4, my = mouseY / getScale();
        Pictures.Hover hover = focused ? (left, top, right, bottom) -> mx >= left && mx < right && my >= top && my < bottom : null;
        Pictures.drawRow(graphics, row, y, (color >>> 24) / 255F, hover);
        return x;
    }
}
