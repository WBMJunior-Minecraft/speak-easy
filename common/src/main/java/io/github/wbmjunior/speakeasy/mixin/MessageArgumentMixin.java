package io.github.wbmjunior.speakeasy.mixin;

import com.mojang.brigadier.context.CommandContext;
import io.github.wbmjunior.speakeasy.server.ChatRouter;
import java.util.function.Consumer;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.MessageArgument;
import net.minecraft.network.chat.PlayerChatMessage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Applies the rate limit and word filter to chat sent through commands too: /msg, /tell, /w, /me,
 * /teammsg, /say and /ch say all hand their message to this method.
 */
@Mixin(MessageArgument.class)
abstract class MessageArgumentMixin {
    @Inject(method = "resolveChatMessage", at = @At("HEAD"), cancellable = true)
    private static void speakeasy$check(CommandContext<CommandSourceStack> context, String name, Consumer<PlayerChatMessage> action,
                                        CallbackInfo ci) {
        if (ChatRouter.stopsCommandMessage(context, name)) ci.cancel();
    }
}
