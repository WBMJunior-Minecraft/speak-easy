package io.github.wbmjunior.speakeasy.fabric;

import io.github.wbmjunior.speakeasy.client.SpeakEasyClient;
import io.github.wbmjunior.speakeasy.net.Payloads;
import io.github.wbmjunior.speakeasy.net.SpeakNet;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public class SpeakEasyFabricClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        SpeakNet.setClient(ClientPlayNetworking::send);
        SpeakEasyClient.init();
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(SpeakEasyClient::reset));
        receive(Payloads.Hello.TYPE);
        receive(Payloads.Channels.TYPE);
        receive(Payloads.UploadReply.TYPE);
        receive(Payloads.PicturePost.TYPE);
        receive(Payloads.PictureChunk.TYPE);
        receive(Payloads.PictureRemoved.TYPE);
    }

    private static <T extends CustomPacketPayload> void receive(CustomPacketPayload.Type<T> type) {
        ClientPlayNetworking.registerGlobalReceiver(type, (payload, context) -> SpeakNet.receiveOnClient(payload));
    }
}
