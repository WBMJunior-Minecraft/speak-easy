package io.github.wbmjunior.speakeasy.client;

import com.mojang.blaze3d.platform.NativeImage;
import io.github.wbmjunior.speakeasy.SpeakEasy;
import io.github.wbmjunior.speakeasy.core.media.ImageCleaner;
import io.github.wbmjunior.speakeasy.core.media.Upload;
import io.github.wbmjunior.speakeasy.net.Payloads;
import io.github.wbmjunior.speakeasy.net.SpeakNet;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;

/** Pictures on the client: posts in chat, downloading and showing them, and sending your own. */
public final class Pictures {
    private Pictures() {}

    /** Largest a picture is drawn in the chat box, in chat pixels. */
    static final int CHAT_MAX_W = 160, CHAT_MAX_H = 90;
    private static final int KEEP_TEXTURES = 48;
    /**
     * How long a download can go without a piece before it is asked for again. The server doesn't
     * answer requests over its download rate limit, so without this a picture asked for then would
     * show "loading" for good.
     */
    static final long RETRY_MILLIS = 10_000;

    /** One picture posted in chat. */
    public static final class Post {
        final String id;
        final int width, height;
        final Component prefix;
        boolean pending;

        Post(String id, int width, int height, Component prefix, boolean pending) {
            this.id = id;
            this.width = width;
            this.height = height;
            this.prefix = prefix;
            this.pending = pending;
        }

        public String id() { return id; }
        public Component prefix() { return prefix; }
    }

    enum State { NONE, LOADING, READY, GONE }

    /** A downloaded picture and its texture. */
    static final class Pic {
        final String id;
        State state = State.NONE;
        int width, height, total;
        List<Integer> delays = List.of();
        ByteArrayOutputStream buf;
        Identifier texture;
        TextureResources resources;
        int frames = 1, loopMs;
        /** When the request went out or the last piece came in, to ask again if the server went quiet. */
        long lastProgress;

        Pic(String id) { this.id = id; }
    }

    private static final Map<String, Pic> CACHE = new LinkedHashMap<>(16, 0.75f, true);
    private static final Map<String, List<Post>> POSTS = new java.util.HashMap<>();
    private static final Map<GuiMessage, Post> MESSAGES = Collections.synchronizedMap(new WeakHashMap<>());
    private static Post adding;
    private static Post hovered;
    private static long hoveredAt;
    private static double hoveredX, hoveredY;
    private static int nextUpload = 1;

    // ---- from the server ----

    static void receive(CustomPacketPayload payload) {
        switch (payload) {
            case Payloads.PicturePost p -> post(p);
            case Payloads.PictureChunk c -> chunk(c);
            case Payloads.PictureRemoved r -> removed(r.picture());
            case Payloads.UploadReply r -> {
                if (!r.ok()) chat(Component.empty().append(r.message()).withStyle(ChatFormatting.RED));
            }
            default -> {}
        }
    }

    private static void post(Payloads.PicturePost p) {
        if (p.width() <= 0 || p.height() <= 0) return;
        if (!p.pending()) {
            for (Post old : POSTS.getOrDefault(p.picture(), List.of())) old.pending = false;
        }
        Post post = new Post(p.picture(), p.width(), p.height(), p.prefix(), p.pending());
        POSTS.computeIfAbsent(p.picture(), k -> new ArrayList<>()).add(post);
        MutableComponent label = Component.translatable("speakeasy.client.picture").withStyle(Style.EMPTY
                .withColor(ChatFormatting.GRAY).withItalic(true)
                .withHoverEvent(new HoverEvent.ShowText(Component.translatable("speakeasy.client.picture_hover"))));
        adding = post;
        try {
            Minecraft.getInstance().gui.hud.getChat().addServerSystemMessage(Component.empty().append(p.prefix()).append(" ").append(label));
        } finally {
            adding = null;
        }
    }

    /** Called as a chat message is added: links it to the picture being posted, if any. */
    public static void link(GuiMessage message) {
        if (adding != null) MESSAGES.put(message, adding);
    }

    /** Called after a chat message is split into lines: adds the picture's rows under it. */
    public static List<FormattedCharSequence> addRows(GuiMessage message, List<FormattedCharSequence> lines, int maxWidth) {
        Post post = MESSAGES.get(message);
        if (post == null) return lines;
        int maxW = Math.min(CHAT_MAX_W, maxWidth);
        double s = Math.min(1.0, Math.min((double) maxW / post.width, (double) CHAT_MAX_H / post.height));
        int w = Math.max(1, (int) Math.round(post.width * s)), h = Math.max(1, (int) Math.round(post.height * s));
        int lineHeight = lineHeight();
        int rows = Math.max(1, Mth.ceil((double) h / lineHeight));
        List<FormattedCharSequence> out = new ArrayList<>(lines);
        for (int i = 0; i < rows; i++) out.add(new PictureRow(post, i, rows, w, h, lineHeight));
        return out;
    }

    static int lineHeight() {
        double spacing = Minecraft.getInstance().options.chatLineSpacing().get();
        return (int) (9 * (spacing + 1.0));
    }

    private static int entryBottomToMessageY() {
        double spacing = Minecraft.getInstance().options.chatLineSpacing().get();
        return (int) Math.round(8.0 * (spacing + 1.0) - 4.0 * spacing);
    }

    private static void chunk(Payloads.PictureChunk c) {
        Pic pic = CACHE.get(c.picture());
        if (pic == null || pic.state != State.LOADING) return;
        if (c.total() == 0) {
            pic.state = State.GONE;
            return;
        }
        if (c.index() == 0) {
            if (c.width() <= 0 || c.width() > 512 || c.height() <= 0 || c.total() > 64) {
                pic.state = State.GONE;
                return;
            }
            pic.width = c.width();
            pic.height = c.height();
            pic.delays = List.copyOf(c.delays());
            pic.total = c.total();
            pic.buf = new ByteArrayOutputStream();
        }
        if (pic.buf == null) return;
        pic.lastProgress = Util.getMillis();
        pic.buf.writeBytes(c.data());
        if (pic.buf.size() > 16 * 1024 * 1024) {
            pic.state = State.GONE;
            pic.buf = null;
            return;
        }
        if (c.index() == pic.total - 1) {
            byte[] png = pic.buf.toByteArray();
            pic.buf = null;
            upload(pic, png);
        }
    }

    private static void upload(Pic pic, byte[] png) {
        try {
            NativeImage image = NativeImage.read(png);
            if (image.getWidth() != pic.width || image.getHeight() % pic.height != 0 || image.getHeight() > ImageCleaner.MAX_SHEET_HEIGHT) {
                image.close();
                pic.state = State.GONE;
                return;
            }
            pic.frames = image.getHeight() / pic.height;
            int loop = 0;
            for (int i = 0; i < pic.frames; i++) loop += Math.max(20, i < pic.delays.size() ? pic.delays.get(i) : 100);
            pic.loopMs = loop;
            pic.texture = SpeakEasy.id("picture/" + pic.id);
            pic.resources = TextureResources.from2dImage(() -> "Speak Easy picture " + pic.id, image);
            image.close();
            Minecraft.getInstance().getTextureManager().registerProvider(pic.texture, new ExternalTextureProvider(pic.resources));
            pic.state = State.READY;
            trim();
        } catch (Exception e) {
            SpeakEasy.LOG.warn("Couldn't show picture {}", pic.id, e);
            pic.state = State.GONE;
        }
    }

    private static void free(Pic pic) {
        if (pic.resources != null) {
            Minecraft.getInstance().getTextureManager().release(pic.texture);
            pic.resources.close();
            pic.resources = null;
        }
    }

    private static void trim() {
        int ready = 0;
        for (Pic p : CACHE.values()) if (p.state == State.READY) ready++;
        Iterator<Pic> it = CACHE.values().iterator();
        while (ready > KEEP_TEXTURES && it.hasNext()) {
            Pic p = it.next();
            if (p.state != State.READY) continue;
            free(p);
            it.remove();
            ready--;
        }
    }

    private static void removed(String id) {
        Pic pic = CACHE.computeIfAbsent(id, Pic::new);
        free(pic);
        pic.state = State.GONE;
    }

    static void reset() {
        for (Pic p : CACHE.values()) free(p);
        CACHE.clear();
        POSTS.clear();
        hovered = null;
    }

    /** For tests: asks for a picture as drawing it would, and says whether it is showing. */
    public static boolean showForTest(String id) {
        return pic(id).state == State.READY;
    }

    /** For tests: forgets a downloaded picture, as the texture limit does. */
    public static void forgetForTest(String id) {
        Pic p = CACHE.remove(id);
        if (p != null) free(p);
    }

    /** How many pictures are downloaded and showing (for tests). */
    public static int readyCount() {
        int n = 0;
        for (Pic p : CACHE.values()) if (p.state == State.READY) n++;
        return n;
    }

    static Pic pic(String id) {
        Pic pic = CACHE.computeIfAbsent(id, Pic::new);
        long now = Util.getMillis();
        if (pic.state == State.NONE || (pic.state == State.LOADING && now - pic.lastProgress > RETRY_MILLIS)) {
            pic.state = State.LOADING;
            pic.buf = null;
            pic.lastProgress = now;
            SpeakNet.sendToServer(new Payloads.PictureRequest(id));
        }
        return pic;
    }

    // ---- drawing ----

    /** Asks whether the mouse is over a box, in the chat's own coordinates. */
    public interface Hover {
        boolean over(int left, int top, int right, int bottom);
    }

    /** Draws one row of a picture in the chat box. Returns true when the mouse is over it. */
    public static boolean drawRow(GuiGraphicsExtractor g, PictureRow r, int textTop, float opacity, Hover hover) {
        int entryTop = textTop + entryBottomToMessageY() - r.lineHeight();
        int top = entryTop - r.row() * r.lineHeight();
        int y0 = entryTop, y1 = Math.min(entryTop + r.lineHeight(), top + r.height());
        if (y1 <= y0) return false;
        Pic pic = pic(r.post().id);
        int alpha = Math.clamp((int) (opacity * 255), 0, 255);
        if (pic.state == State.READY) {
            int frame = frame(pic);
            // The part of the picture this row covers, in the picture's own pixels.
            float scale = (float) pic.height / r.height();
            float v = frame * pic.height + (y0 - top) * scale;
            int srcH = Math.max(1, Math.round((y1 - y0) * scale));
            g.blit(GuiPipeline.TEXTURED, pic.texture, 0, y0, 0, v, r.width(), y1 - y0, pic.width, srcH, pic.width, pic.height * pic.frames,
                    ARGB.color(alpha, 0xFFFFFF));
            if (r.post().pending) g.fill(0, y0, r.width(), y1, ARGB.color(alpha / 2, 0x000000));
        } else {
            g.fill(0, y0, r.width(), y1, ARGB.color(alpha / 3, 0x808080));
        }
        if (r.row() == 0) {
            Font font = Minecraft.getInstance().font;
            Component note = pic.state == State.GONE ? Component.translatable("speakeasy.client.picture_gone")
                    : r.post().pending ? Component.translatable("speakeasy.client.picture_pending")
                    : pic.state != State.READY ? Component.translatable("speakeasy.client.picture_loading") : null;
            if (note != null) g.text(font, note, 3, y0 + 1, ARGB.color(alpha, 0xFFFFFF), true);
        }
        boolean mouseOver = hover != null && hover.over(0, y0, r.width(), y1);
        if (mouseOver) {
            Minecraft mc = Minecraft.getInstance();
            hovered = r.post();
            hoveredAt = Util.getMillis();
            hoveredX = mc.mouseHandler.getScaledXPos(mc.getWindow());
            hoveredY = mc.mouseHandler.getScaledYPos(mc.getWindow());
        }
        return mouseOver;
    }

    static int frame(Pic pic) {
        if (pic.frames <= 1 || pic.loopMs <= 0) return 0;
        long t = Util.getMillis() % pic.loopMs;
        for (int i = 0; i < pic.frames; i++) {
            t -= Math.max(20, i < pic.delays.size() ? pic.delays.get(i) : 100);
            if (t < 0) return i;
        }
        return 0;
    }

    /**
     * The picture under the mouse in the open chat: it was under the mouse when last drawn, and
     * the mouse hasn't moved since. Not a short time limit, so a click still works at low fps.
     */
    static Post hovered() {
        if (hovered == null || Util.getMillis() - hoveredAt > 2000) return null;
        Minecraft mc = Minecraft.getInstance();
        double x = mc.mouseHandler.getScaledXPos(mc.getWindow()), y = mc.mouseHandler.getScaledYPos(mc.getWindow());
        return Math.abs(x - hoveredX) < 0.5 && Math.abs(y - hoveredY) < 0.5 ? hovered : null;
    }

    /** Chat scrolled, so whatever was under the mouse may have moved away. */
    static void forgetHover() {
        hovered = null;
    }

    public static void openHovered() {
        Post p = hovered();
        if (p != null) Minecraft.getInstance().gui.setScreen(new PictureScreen(Minecraft.getInstance().gui.screen(), p));
    }

    // ---- sending ----

    private static void chat(Component c) {
        Minecraft.getInstance().gui.hud.getChat().addClientSystemMessage(c);
    }

    /** Opens the system file picker, then sends the chosen picture. */
    public static void chooseAndSend() {
        FileDialog.openPicture(path -> Minecraft.getInstance().execute(() -> send(path)));
    }

    public static void send(Path path) {
        if (!SpeakEasyClient.pictures()) {
            chat(Component.translatable("speakeasy.client.cant_send").withStyle(ChatFormatting.RED));
            return;
        }
        try {
            long size = Files.size(path);
            if (size > SpeakEasyClient.maxUploadBytes()) {
                chat(Component.translatable("speakeasy.client.too_big", (SpeakEasyClient.maxUploadBytes() + 1023) / 1024).withStyle(ChatFormatting.RED));
                return;
            }
            byte[] bytes = Files.readAllBytes(path);
            if (ImageCleaner.sniff(bytes) == ImageCleaner.Kind.UNKNOWN) {
                chat(Component.translatable("speakeasy.client.not_picture").withStyle(ChatFormatting.RED));
                return;
            }
            int id = nextUpload++;
            SpeakNet.sendToServer(new Payloads.UploadStart(id, bytes.length));
            for (int i = 0, n = Upload.chunks(bytes.length); i < n; i++) {
                int from = i * Upload.CHUNK;
                SpeakNet.sendToServer(new Payloads.UploadChunk(id, i, java.util.Arrays.copyOfRange(bytes, from, Math.min(bytes.length, from + Upload.CHUNK))));
            }
            chat(Component.translatable("speakeasy.client.sending", path.getFileName().toString()).withStyle(ChatFormatting.GRAY));
        } catch (Exception e) {
            chat(Component.translatable("speakeasy.client.read_failed").withStyle(ChatFormatting.RED));
        }
    }
}
