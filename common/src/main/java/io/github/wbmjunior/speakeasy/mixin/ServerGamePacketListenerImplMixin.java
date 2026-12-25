package io.github.wbmjunior.speakeasy.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.github.wbmjunior.speakeasy.server.ChatRouter;
import net.minecraft.network.chat.ChatType;
import net.minecraft.network.chat.PlayerChatMessage;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.server.players.PlayerList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Lets Speak Easy route plain chat to a channel, or stop it for the rate limit and word filter. */
@Mixin(ServerGamePacketListenerImpl.class)
abstract class ServerGamePacketListenerImplMixin {
    // Only the sending is replaced: right after it, vanilla counts the message toward its kick for spamming.
    @WrapOperation(method = "broadcastChatMessage", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/players/PlayerList;broadcastChatMessage(Lnet/minecraft/network/chat/PlayerChatMessage;Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/network/chat/ChatType$Bound;)V"))
    private void speakeasy$route(PlayerList players, PlayerChatMessage message, ServerPlayer sender, ChatType.Bound type, Operation<Void> original) {
        if (!ChatRouter.onPlainChat(sender, message)) original.call(players, message, sender, type);
    }
}
