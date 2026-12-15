package io.github.wbmjunior.speakeasy.mixin;

import io.github.wbmjunior.speakeasy.server.ChatRouter;
import net.minecraft.network.chat.PlayerChatMessage;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Lets Speak Easy route plain chat to a channel, or stop it for the rate limit and word filter. */
@Mixin(ServerGamePacketListenerImpl.class)
abstract class ServerGamePacketListenerImplMixin {
    @Shadow public ServerPlayer player;

    @Inject(method = "broadcastChatMessage", at = @At("HEAD"), cancellable = true)
    private void speakeasy$route(PlayerChatMessage message, CallbackInfo ci) {
        if (ChatRouter.onPlainChat(player, message)) ci.cancel();
    }
}
