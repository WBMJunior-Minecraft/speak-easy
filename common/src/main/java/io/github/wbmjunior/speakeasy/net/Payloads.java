package io.github.wbmjunior.speakeasy.net;

import io.github.wbmjunior.speakeasy.SpeakEasy;
import io.github.wbmjunior.speakeasy.core.media.Upload;
import io.netty.buffer.ByteBuf;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Everything Speak Easy sends between a game that has it and a server that has it. */
public final class Payloads {
    private Payloads() {}

    /** Largest piece of a picture the server sends at once; clientbound packets can be up to 1 MiB. */
    public static final int DOWNLOAD_CHUNK = 512 * 1024;

    /**
     * Server to client, on joining and when settings change: what this server lets this player do.
     *
     * @param emoji         whether to draw emoji and offer the picker
     * @param pictures      whether this player can post pictures
     * @param maxUploadBytes the largest file the server takes
     */
    public record Hello(boolean emoji, boolean pictures, int maxUploadBytes) implements CustomPacketPayload {
        public static final Type<Hello> TYPE = new Type<>(SpeakEasy.id("hello"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Hello> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.BOOL, Hello::emoji,
                ByteBufCodecs.BOOL, Hello::pictures,
                ByteBufCodecs.VAR_INT, Hello::maxUploadBytes,
                Hello::new);

        @Override public Type<Hello> type() { return TYPE; }
    }

    /** Most channels one {@link Channels} packet lists. */
    public static final int CHANNEL_TABS = 256;

    /** Server to client: the channels this player is in and which one their chat goes to ("" for everyone). */
    public record Channels(List<String> names, String focus) implements CustomPacketPayload {
        public static final Type<Channels> TYPE = new Type<>(SpeakEasy.id("channels"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Channels> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.stringUtf8(16).apply(ByteBufCodecs.list(CHANNEL_TABS)), Channels::names,
                ByteBufCodecs.stringUtf8(16), Channels::focus,
                Channels::new);

        @Override public Type<Channels> type() { return TYPE; }
    }

    /** Client to server: a picture upload is starting. */
    public record UploadStart(int id, int size) implements CustomPacketPayload {
        public static final Type<UploadStart> TYPE = new Type<>(SpeakEasy.id("upload_start"));
        public static final StreamCodec<RegistryFriendlyByteBuf, UploadStart> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, UploadStart::id,
                ByteBufCodecs.VAR_INT, UploadStart::size,
                UploadStart::new);

        @Override public Type<UploadStart> type() { return TYPE; }
    }

    /** Client to server: one piece of an upload. */
    public record UploadChunk(int id, int index, byte[] data) implements CustomPacketPayload {
        public static final Type<UploadChunk> TYPE = new Type<>(SpeakEasy.id("upload_chunk"));
        public static final StreamCodec<RegistryFriendlyByteBuf, UploadChunk> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, UploadChunk::id,
                ByteBufCodecs.VAR_INT, UploadChunk::index,
                ByteBufCodecs.byteArray(Upload.CHUNK), UploadChunk::data,
                UploadChunk::new);

        @Override public Type<UploadChunk> type() { return TYPE; }
    }

    /** Server to client: how an upload went, with a message to show if it didn't. */
    public record UploadReply(int id, boolean ok, Component message) implements CustomPacketPayload {
        public static final Type<UploadReply> TYPE = new Type<>(SpeakEasy.id("upload_reply"));
        public static final StreamCodec<RegistryFriendlyByteBuf, UploadReply> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, UploadReply::id,
                ByteBufCodecs.BOOL, UploadReply::ok,
                ComponentSerialization.STREAM_CODEC, UploadReply::message,
                UploadReply::new);

        @Override public Type<UploadReply> type() { return TYPE; }
    }

    /**
     * Server to client: someone posted a picture; show it in chat.
     *
     * @param picture the picture's id, used to ask for its pixels when it scrolls into view
     * @param prefix  what goes before it in chat, like "[#build] <Wes>"
     * @param width   one frame's width
     * @param height  one frame's height
     * @param pending true when it is only shown to its poster and staff until staff approve it
     */
    public record PicturePost(String picture, Component prefix, int width, int height, boolean pending) implements CustomPacketPayload {
        public static final Type<PicturePost> TYPE = new Type<>(SpeakEasy.id("picture_post"));
        public static final StreamCodec<RegistryFriendlyByteBuf, PicturePost> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.stringUtf8(64), PicturePost::picture,
                ComponentSerialization.STREAM_CODEC, PicturePost::prefix,
                ByteBufCodecs.VAR_INT, PicturePost::width,
                ByteBufCodecs.VAR_INT, PicturePost::height,
                ByteBufCodecs.BOOL, PicturePost::pending,
                PicturePost::new);

        @Override public Type<PicturePost> type() { return TYPE; }
    }

    /** Client to server: send me this picture's pixels. */
    public record PictureRequest(String picture) implements CustomPacketPayload {
        public static final Type<PictureRequest> TYPE = new Type<>(SpeakEasy.id("picture_request"));
        public static final StreamCodec<RegistryFriendlyByteBuf, PictureRequest> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.stringUtf8(64), PictureRequest::picture,
                PictureRequest::new);

        @Override public Type<PictureRequest> type() { return TYPE; }
    }

    /**
     * Server to client: one piece of a picture's PNG. The first piece also says how its frames are laid out.
     * A piece with {@code total == 0} means the picture is gone (deleted, expired, or not allowed).
     */
    public record PictureChunk(String picture, int index, int total, int width, int height, List<Integer> delays, byte[] data)
            implements CustomPacketPayload {
        public static final Type<PictureChunk> TYPE = new Type<>(SpeakEasy.id("picture_chunk"));
        private static final StreamCodec<ByteBuf, String> PICTURE = ByteBufCodecs.stringUtf8(64);
        private static final StreamCodec<ByteBuf, List<Integer>> DELAYS = ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(1000));
        private static final StreamCodec<ByteBuf, byte[]> DATA = ByteBufCodecs.byteArray(DOWNLOAD_CHUNK);
        // Written out by hand because StreamCodec.composite takes at most 6 parts in 1.21.1.
        public static final StreamCodec<RegistryFriendlyByteBuf, PictureChunk> STREAM_CODEC = StreamCodec.of((buf, c) -> {
            PICTURE.encode(buf, c.picture);
            buf.writeVarInt(c.index);
            buf.writeVarInt(c.total);
            buf.writeVarInt(c.width);
            buf.writeVarInt(c.height);
            DELAYS.encode(buf, c.delays);
            DATA.encode(buf, c.data);
        }, buf -> new PictureChunk(PICTURE.decode(buf), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(),
                DELAYS.decode(buf), DATA.decode(buf)));

        @Override public Type<PictureChunk> type() { return TYPE; }
    }

    /** Server to client: staff removed a picture; stop showing it. */
    public record PictureRemoved(String picture) implements CustomPacketPayload {
        public static final Type<PictureRemoved> TYPE = new Type<>(SpeakEasy.id("picture_removed"));
        public static final StreamCodec<RegistryFriendlyByteBuf, PictureRemoved> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.stringUtf8(64), PictureRemoved::picture,
                PictureRemoved::new);

        @Override public Type<PictureRemoved> type() { return TYPE; }
    }
}
