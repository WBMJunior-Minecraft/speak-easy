package io.github.wbmjunior.speakeasy.neoforge;

import io.github.wbmjunior.speakeasy.SpeakEasy;
import io.github.wbmjunior.speakeasy.net.Payloads;
import io.github.wbmjunior.speakeasy.net.SpeakNet;
import io.github.wbmjunior.speakeasy.server.ChannelCommand;
import io.github.wbmjunior.speakeasy.server.SpeakEasyServer;
import io.github.wbmjunior.speakeasy.server.StaffCommands;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

@Mod(SpeakEasy.MOD_ID)
public class SpeakEasyNeoForge {
    public SpeakEasyNeoForge(IEventBus modBus) {
        SpeakEasy.init();
        modBus.addListener(SpeakEasyNeoForge::registerPayloads);
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent e) -> {
            ChannelCommand.register(e.getDispatcher());
            StaffCommands.register(e.getDispatcher());
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p) SpeakEasyServer.onJoin(p);
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p) SpeakEasyServer.onLeave(p);
        });
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e) -> SpeakEasyServer.onTick(e.getServer()));
        NeoForge.EVENT_BUS.addListener((ServerStoppingEvent e) -> SpeakEasyServer.onStop(e.getServer()));
        SpeakNet.setServer(new SpeakNet.Server() {
            @Override
            public boolean hasMod(ServerPlayer player) {
                return player.connection.hasChannel(Payloads.Hello.TYPE);
            }

            @Override
            public void send(ServerPlayer player, CustomPacketPayload payload) {
                PacketDistributor.sendToPlayer(player, payload);
            }
        });
    }

    private static void registerPayloads(RegisterPayloadHandlersEvent event) {
        // Optional, so players without Speak Easy can still join a server that has it, and the other way round.
        PayloadRegistrar r = event.registrar("1").optional();
        toClient(r, Payloads.Hello.TYPE, Payloads.Hello.STREAM_CODEC);
        toClient(r, Payloads.Channels.TYPE, Payloads.Channels.STREAM_CODEC);
        toClient(r, Payloads.UploadReply.TYPE, Payloads.UploadReply.STREAM_CODEC);
        toClient(r, Payloads.PicturePost.TYPE, Payloads.PicturePost.STREAM_CODEC);
        toClient(r, Payloads.PictureChunk.TYPE, Payloads.PictureChunk.STREAM_CODEC);
        toClient(r, Payloads.PictureRemoved.TYPE, Payloads.PictureRemoved.STREAM_CODEC);
        toServer(r, Payloads.UploadStart.TYPE, Payloads.UploadStart.STREAM_CODEC);
        toServer(r, Payloads.UploadChunk.TYPE, Payloads.UploadChunk.STREAM_CODEC);
        toServer(r, Payloads.PictureRequest.TYPE, Payloads.PictureRequest.STREAM_CODEC);
    }

    private static <T extends CustomPacketPayload> void toClient(PayloadRegistrar r, CustomPacketPayload.Type<T> type, StreamCodec<RegistryFriendlyByteBuf, T> codec) {
        r.playToClient(type, codec, (payload, context) -> SpeakNet.receiveOnClient(payload));
    }

    private static <T extends CustomPacketPayload> void toServer(PayloadRegistrar r, CustomPacketPayload.Type<T> type, StreamCodec<RegistryFriendlyByteBuf, T> codec) {
        r.playToServer(type, codec, (payload, context) -> {
            if (context.player() instanceof ServerPlayer p) SpeakNet.receiveOnServer(p, payload);
        });
    }
}
