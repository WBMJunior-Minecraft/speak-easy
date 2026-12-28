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
        // A picture can still be in the chat after a proxy moved the player to a server without Speak Easy.
        SpeakNet.setClient(payload -> {
            if (ClientPlayNetworking.canSend(payload.type())) ClientPlayNetworking.send(payload);
        });
        SpeakEasyClient.init();
        // Forget the last server on joining the next one, before any of its packets are handled.
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> SpeakEasyClient.reset());
        // Leaving can be reported late, from the network thread, after the next server has been
        // joined; only forget if that next server hasn't taken over, or it would lose Speak Easy.
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> {
            if (client.getConnection() == null || client.getConnection() == handler) SpeakEasyClient.reset();
        }));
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
