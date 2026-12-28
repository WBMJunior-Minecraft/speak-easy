package io.github.wbmjunior.speakeasy.fabric;

import io.github.wbmjunior.speakeasy.SpeakEasy;
import io.github.wbmjunior.speakeasy.net.Payloads;
import io.github.wbmjunior.speakeasy.net.SpeakNet;
import io.github.wbmjunior.speakeasy.server.ChannelCommand;
import io.github.wbmjunior.speakeasy.server.OtherMods;
import io.github.wbmjunior.speakeasy.server.SpeakEasyServer;
import io.github.wbmjunior.speakeasy.server.StaffCommands;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

public class SpeakEasyFabric implements ModInitializer {
    @Override
    public void onInitialize() {
        SpeakEasy.init();
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
            ChannelCommand.register(dispatcher);
            StaffCommands.register(dispatcher);
        });

        toClient(Payloads.Hello.TYPE, Payloads.Hello.STREAM_CODEC);
        toClient(Payloads.Channels.TYPE, Payloads.Channels.STREAM_CODEC);
        toClient(Payloads.UploadReply.TYPE, Payloads.UploadReply.STREAM_CODEC);
        toClient(Payloads.PicturePost.TYPE, Payloads.PicturePost.STREAM_CODEC);
        toClient(Payloads.PictureChunk.TYPE, Payloads.PictureChunk.STREAM_CODEC);
        toClient(Payloads.PictureRemoved.TYPE, Payloads.PictureRemoved.STREAM_CODEC);
        toServer(Payloads.UploadStart.TYPE, Payloads.UploadStart.STREAM_CODEC);
        toServer(Payloads.UploadChunk.TYPE, Payloads.UploadChunk.STREAM_CODEC);
        toServer(Payloads.PictureRequest.TYPE, Payloads.PictureRequest.STREAM_CODEC);

        SpeakNet.setServer(new SpeakNet.Server() {
            @Override
            public boolean hasMod(ServerPlayer player) {
                return ServerPlayNetworking.canSend(player, Payloads.Hello.TYPE);
            }

            @Override
            public void send(ServerPlayer player, CustomPacketPayload payload) {
                ServerPlayNetworking.send(player, payload);
            }
        });

        OtherMods.setChatEvent((message, sender, type) -> ServerMessageEvents.ALLOW_CHAT_MESSAGE.invoker().allowChatMessage(message, sender, type));
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> SpeakEasyServer.onJoin(handler.player));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> SpeakEasyServer.onLeave(handler.player));
        ServerTickEvents.END_SERVER_TICK.register(SpeakEasyServer::onTick);
        ServerLifecycleEvents.SERVER_STOPPING.register(SpeakEasyServer::onStop);
    }

    private static <T extends CustomPacketPayload> void toClient(CustomPacketPayload.Type<T> type, StreamCodec<RegistryFriendlyByteBuf, T> codec) {
        PayloadTypeRegistry.clientboundPlay().register(type, codec);
    }

    private static <T extends CustomPacketPayload> void toServer(CustomPacketPayload.Type<T> type, StreamCodec<RegistryFriendlyByteBuf, T> codec) {
        PayloadTypeRegistry.serverboundPlay().register(type, codec);
        ServerPlayNetworking.registerGlobalReceiver(type, (payload, context) -> SpeakNet.receiveOnServer(context.player(), payload));
    }
}
