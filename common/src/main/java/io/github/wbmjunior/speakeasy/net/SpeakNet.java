package io.github.wbmjunior.speakeasy.net;

import java.util.function.Consumer;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

/**
 * The few networking calls Speak Easy needs, filled in by each loader at startup so the shared
 * code never touches Fabric or NeoForge classes.
 */
public final class SpeakNet {
    /** Server side of the loader's networking. */
    public interface Server {
        /** True when this player's game has Speak Easy. */
        boolean hasMod(ServerPlayer player);

        void send(ServerPlayer player, CustomPacketPayload payload);
    }

    private static Server server = new Server() {
        @Override public boolean hasMod(ServerPlayer player) { return false; }
        @Override public void send(ServerPlayer player, CustomPacketPayload payload) {}
    };
    private static Consumer<CustomPacketPayload> toServer = p -> {};
    private static Consumer<CustomPacketPayload> clientReceiver = p -> {};

    private SpeakNet() {}

    public static void setServer(Server networking) { server = networking; }

    public static void setClient(Consumer<CustomPacketPayload> sender) { toServer = sender; }

    public static boolean hasMod(ServerPlayer player) { return server.hasMod(player); }

    public static void send(ServerPlayer player, CustomPacketPayload payload) {
        if (server.hasMod(player)) server.send(player, payload);
    }

    /** Client: who handles what the server sends; set by the client code once it starts. */
    public static void setClientReceiver(Consumer<CustomPacketPayload> receiver) { clientReceiver = receiver; }

    /** Called by the loader on the client's game thread. */
    public static void receiveOnClient(CustomPacketPayload payload) { clientReceiver.accept(payload); }

    /** Called by the loader on the server thread for anything a player's game sends. */
    public static void receiveOnServer(ServerPlayer player, CustomPacketPayload payload) {
        switch (payload) {
            case Payloads.UploadStart p -> io.github.wbmjunior.speakeasy.server.PictureService.onUploadStart(player, p);
            case Payloads.UploadChunk p -> io.github.wbmjunior.speakeasy.server.PictureService.onUploadChunk(player, p);
            case Payloads.PictureRequest p -> io.github.wbmjunior.speakeasy.server.PictureService.onRequest(player, p);
            default -> {}
        }
    }

    /** Client: send to the server. */
    public static void sendToServer(CustomPacketPayload payload) { toServer.accept(payload); }
}
