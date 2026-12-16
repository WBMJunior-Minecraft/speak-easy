package io.github.wbmjunior.speakeasy.mixin.client;

import io.github.wbmjunior.speakeasy.client.EmojiChat;
import io.github.wbmjunior.speakeasy.client.MentionChat;
import io.github.wbmjunior.speakeasy.client.Pictures;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.client.multiplayer.chat.GuiMessageTag;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Turns :shortcodes: into emoji and colors @mentions as chat arrives, and ties picture posts to their chat line. */
@Mixin(ChatComponent.class)
abstract class ChatComponentMixin {
    @ModifyVariable(method = "addMessage", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private Component speakeasy$emoji(Component message) {
        try {
            return MentionChat.decorate(EmojiChat.decorate(message));
        } catch (RuntimeException e) {
            return message; // never lose a chat message over a decoration
        }
    }

    // Runs after the one above, which works out whether the message mentions you.
    @ModifyVariable(method = "addMessage", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private @Nullable GuiMessageTag speakeasy$mentionTag(@Nullable GuiMessageTag tag) {
        return MentionChat.tag(tag);
    }

    @Inject(method = "addMessageToDisplayQueue", at = @At("HEAD"))
    private void speakeasy$linkPicture(GuiMessage message, CallbackInfo ci) {
        Pictures.link(message);
    }
}
