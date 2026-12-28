package io.github.wbmjunior.speakeasy.server;

import io.github.wbmjunior.speakeasy.SpeakEasy;
import io.github.wbmjunior.speakeasy.core.Settings;
import io.github.wbmjunior.speakeasy.core.chat.ChannelBook;
import io.github.wbmjunior.speakeasy.core.media.CleanImage;
import io.github.wbmjunior.speakeasy.core.media.ImageCleaner;
import io.github.wbmjunior.speakeasy.core.media.MediaStore;
import io.github.wbmjunior.speakeasy.core.media.Upload;
import io.github.wbmjunior.speakeasy.net.Payloads;
import io.github.wbmjunior.speakeasy.net.SpeakNet;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.ChatType;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.PlayerChatMessage;
import net.minecraft.network.chat.Style;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Util;

/**
 * Pictures: receiving uploads, cleaning them away from the game thread, holding them for staff
 * when the server asks for approval, posting them to chat, and sending them to players who look.
 */
public final class PictureService {
    private PictureService() {}

    /** Players whose last upload is still being cleaned. One at a time each. */
    private static final Set<UUID> CLEANING = new HashSet<>();
    /** For tests: how long cleaning waits before it starts, to stand in for a slow picture. */
    private static volatile long cleaningDelayForTest;

    /** For tests: how many players have a picture being cleaned. */
    public static int cleaningForTest() {
        return CLEANING.size();
    }

    /** For tests: makes every picture take this long to clean. */
    public static void slowCleaningForTest(long millis) {
        cleaningDelayForTest = millis;
    }

    // ---- uploads ----

    public static void onUploadStart(ServerPlayer player, Payloads.UploadStart start) {
        SpeakEasyServer s = SpeakEasyServer.get(player.level().getServer());
        if (!s.canPostPictures(player)) {
            reply(player, start.id(), false, Msg.t(s.isPictureMuted(player) ? "speakeasy.picture.muted" : "speakeasy.picture.not_allowed"));
            return;
        }
        if (CLEANING.contains(player.getUUID())) {
            reply(player, start.id(), false, Msg.t("speakeasy.picture.busy"));
            return;
        }
        int max = s.settings().maxImageKb() * 1024;
        Upload u = Upload.begin(start.id(), start.size(), max, System.currentTimeMillis());
        if (u == null) {
            reply(player, start.id(), false, Msg.t("speakeasy.picture.too_big", s.settings().maxImageKb() / 1024.0 >= 1
                    ? String.format("%.1f MB", s.settings().maxImageKb() / 1024.0) : s.settings().maxImageKb() + " KB"));
            return;
        }
        s.uploads.put(player.getUUID(), u);
    }

    public static void onUploadChunk(ServerPlayer player, Payloads.UploadChunk chunk) {
        MinecraftServer server = player.level().getServer();
        SpeakEasyServer s = SpeakEasyServer.get(server);
        Upload u = s.uploads.get(player.getUUID());
        if (u == null || u.id() != chunk.id()) return;
        switch (u.add(chunk.index(), chunk.data(), System.currentTimeMillis())) {
            case MORE -> {}
            case BROKEN -> {
                s.uploads.remove(player.getUUID());
                reply(player, chunk.id(), false, Msg.t("speakeasy.picture.broken"));
            }
            case DONE -> {
                s.uploads.remove(player.getUUID());
                if (!s.pictureAllowed(player)) {
                    reply(player, chunk.id(), false, Msg.t("speakeasy.picture.too_fast"));
                    return;
                }
                String channel = s.focusOf(player.getUUID()).map(ChannelBook.Channel::name).orElse("");
                byte[] bytes = u.bytes();
                Settings set = s.settings();
                ImageCleaner.Limits limits = new ImageCleaner.Limits(512, set.maxGifFrames(), 4_000_000L);
                UUID who = player.getUUID();
                CLEANING.add(who);
                Util.backgroundExecutor().execute(() -> {
                    CleanImage clean = null;
                    String error = null;
                    try {
                        if (cleaningDelayForTest > 0) Thread.sleep(cleaningDelayForTest);
                        clean = ImageCleaner.clean(bytes, limits);
                    } catch (ImageCleaner.Rejected e) {
                        error = e.getMessage();
                    } catch (Throwable t) {
                        SpeakEasy.LOG.warn("Couldn't clean a picture", t);
                        error = "That picture couldn't be read.";
                    }
                    CleanImage done = clean;
                    String err = error;
                    server.execute(() -> {
                        CLEANING.remove(who);
                        ServerPlayer p = server.getPlayerList().getPlayer(who);
                        if (p == null) return;
                        if (done == null) reply(p, chunk.id(), false, Component.literal(err));
                        else finish(SpeakEasyServer.get(server), p, chunk.id(), done, channel);
                    });
                });
            }
        }
    }

    /** Tells a player their upload stopped arriving and was given up on. */
    static void stalled(ServerPlayer player, int id) {
        reply(player, id, false, Msg.t("speakeasy.picture.stalled"));
    }

    private static void reply(ServerPlayer player, int id, boolean ok, Component message) {
        SpeakNet.send(player, new Payloads.UploadReply(id, ok, message));
    }

    private static void finish(SpeakEasyServer s, ServerPlayer player, int uploadId, CleanImage image, String channel) {
        // They left the channel, or were muted, while the picture was being cleaned. It was meant for that channel, so not for everyone.
        if (!channel.isEmpty() && s.book().get(channel).map(c -> !c.has(player.getUUID())).orElse(true)) {
            reply(player, uploadId, false, Msg.t("speakeasy.channel.result.not_in", channel));
            return;
        }
        if (!s.canPostPictures(player)) {
            reply(player, uploadId, false, Msg.t(s.isPictureMuted(player) ? "speakeasy.picture.muted" : "speakeasy.picture.not_allowed"));
            return;
        }
        if (OtherMods.stopsChat(PlayerChatMessage.unsigned(player.getUUID(), "[picture]"), player, ChatType.bind(ChatType.CHAT, player))) {
            reply(player, uploadId, false, Msg.t("speakeasy.picture.not_allowed"));
            return;
        }
        boolean approved = s.settings().images() != Settings.ImageMode.APPROVAL || s.isStaff(player);
        MediaStore.Entry e;
        try {
            e = s.media().put(image, player.getUUID(), player.getPlainTextName(), System.currentTimeMillis(), approved);
        } catch (IOException ex) {
            SpeakEasy.LOG.warn("Couldn't save a picture", ex);
            reply(player, uploadId, false, Msg.t("speakeasy.picture.save_failed"));
            return;
        }
        reply(player, uploadId, true, Component.empty());
        if (e.approved()) {
            post(s, e, player.getUUID(), channel);
            return;
        }
        s.addPending(e.id(), new SpeakEasyServer.Pending(player.getUUID(), channel));
        s.log().write(player.getPlainTextName() + " sent picture " + e.id() + " for approval" + where(channel));
        // The poster sees their own picture marked as waiting; staff see it with buttons.
        if (SpeakNet.hasMod(player)) {
            SpeakNet.send(player, new Payloads.PicturePost(e.id(), prefix(player.getDisplayName(), channel), e.width(), e.height(), true));
        }
        player.sendSystemMessage(Msg.t("speakeasy.picture.waiting").withStyle(ChatFormatting.GRAY));
        for (ServerPlayer staff : s.server().getPlayerList().getPlayers()) {
            if (staff == player || !s.isStaff(staff)) continue;
            if (SpeakNet.hasMod(staff)) {
                SpeakNet.send(staff, new Payloads.PicturePost(e.id(), prefix(player.getDisplayName(), channel), e.width(), e.height(), true));
            }
            staff.sendSystemMessage(approvalLine(player.getDisplayName(), e.id(), channel));
        }
    }

    private static String where(String channel) {
        return channel.isEmpty() ? "" : " in #" + channel;
    }

    private static MutableComponent prefix(Component name, String channel) {
        MutableComponent p = Component.empty();
        if (!channel.isEmpty()) p.append(ChatRouter.tag(channel)).append(" ");
        return p.append("<").append(name).append(">");
    }

    private static Component approvalLine(Component poster, String id, String channel) {
        return Msg.t("speakeasy.picture.approval", poster, channel.isEmpty() ? Msg.t("speakeasy.picture.everyone") : ChatRouter.tag(channel))
                .withStyle(ChatFormatting.GOLD)
                .append(" ").append(button("speakeasy.picture.approve_button", ChatFormatting.GREEN, "/speakeasy pictures approve " + id))
                .append(" ").append(button("speakeasy.picture.deny_button", ChatFormatting.RED, "/speakeasy pictures deny " + id));
    }

    private static MutableComponent button(String key, ChatFormatting color, String command) {
        return Msg.t(key).withStyle(Style.EMPTY.withColor(color)
                .withClickEvent(new ClickEvent.RunCommand(command))
                .withHoverEvent(new HoverEvent.ShowText(Component.literal(command))));
    }

    /** Posts an approved picture to everyone, or to a channel's members. */
    static void post(SpeakEasyServer s, MediaStore.Entry e, UUID poster, String channel) {
        ServerPlayer p = s.server().getPlayerList().getPlayer(poster);
        Component name = p != null ? p.getDisplayName() : Component.literal(e.posterName());
        Component prefix = prefix(name, channel);
        List<ServerPlayer> to = new ArrayList<>();
        if (channel.isEmpty()) {
            to.addAll(s.server().getPlayerList().getPlayers());
        } else {
            s.book().get(channel).ifPresent(c -> {
                for (UUID id : c.members()) {
                    ServerPlayer m = s.server().getPlayerList().getPlayer(id);
                    if (m != null) to.add(m);
                }
            });
        }
        Component fallback = prefix.copy().append(" ").append(Msg.t("speakeasy.picture.fallback").withStyle(Style.EMPTY
                .withColor(ChatFormatting.GRAY).withItalic(true)
                .withHoverEvent(new HoverEvent.ShowText(Msg.t("speakeasy.picture.fallback_hover")))));
        for (ServerPlayer r : to) {
            if (SpeakNet.hasMod(r)) SpeakNet.send(r, new Payloads.PicturePost(e.id(), prefix, e.width(), e.height(), false));
            else r.sendSystemMessage(fallback);
        }
        s.log().write(e.posterName() + " posted picture " + e.id() + where(channel));
        if (p != null) s.remember(p, channel.isEmpty() ? "chat" : "#" + channel, "[picture " + e.id().substring(0, 10) + "]");
    }

    // ---- downloads ----

    public static void onRequest(ServerPlayer player, Payloads.PictureRequest req) {
        SpeakEasyServer s = SpeakEasyServer.get(player.level().getServer());
        if (!s.downloadAllowed(player)) return;
        Optional<MediaStore.Entry> e = s.media().get(req.picture());
        boolean may = e.isPresent() && (e.get().approved() || s.isStaff(player) || e.get().poster().equals(player.getUUID()));
        Optional<byte[]> png = may ? s.media().png(req.picture()) : Optional.empty();
        if (png.isEmpty()) {
            SpeakNet.send(player, new Payloads.PictureChunk(req.picture(), 0, 0, 0, 0, List.of(), new byte[0]));
            return;
        }
        byte[] b = png.get();
        int total = Math.max(1, (b.length + Payloads.DOWNLOAD_CHUNK - 1) / Payloads.DOWNLOAD_CHUNK);
        for (int i = 0; i < total; i++) {
            byte[] part = Arrays.copyOfRange(b, i * Payloads.DOWNLOAD_CHUNK, Math.min(b.length, (i + 1) * Payloads.DOWNLOAD_CHUNK));
            SpeakNet.send(player, new Payloads.PictureChunk(req.picture(), i, total, e.get().width(), e.get().height(),
                    i == 0 ? e.get().delays() : List.of(), part));
        }
    }

    // ---- staff ----

    /** Finds a picture by its id or the start of it (at least 6 characters). */
    private static Optional<String> resolve(SpeakEasyServer s, String id) {
        id = id.toLowerCase(java.util.Locale.ROOT);
        if (MediaStore.validId(id)) return s.media().get(id).isPresent() ? Optional.of(id) : Optional.empty();
        if (id.length() < 6 || !id.matches("[0-9a-f]+")) return Optional.empty();
        String start = id;
        try (Stream<java.nio.file.Path> files = Files.list(s.media().dir())) {
            List<String> hits = files.map(f -> f.getFileName().toString())
                    .filter(n -> n.endsWith(".png") && n.startsWith(start))
                    .map(n -> n.substring(0, n.length() - 4)).toList();
            return hits.size() == 1 ? Optional.of(hits.getFirst()) : Optional.empty();
        } catch (IOException e) {
            return Optional.empty();
        }
    }

    public static int staffAction(CommandSourceStack source, String what, String rawId) {
        SpeakEasyServer s = SpeakEasyServer.get(source.getServer());
        Optional<String> found = resolve(s, rawId);
        if (found.isEmpty()) {
            source.sendFailure(Msg.t("speakeasy.staff.no_picture", rawId));
            return 0;
        }
        String id = found.get();
        String who = source.getTextName();
        try {
            switch (what) {
                case "approve" -> {
                    SpeakEasyServer.Pending p = s.takePending(id);
                    Optional<MediaStore.Entry> e = s.media().setApproved(id, true);
                    if (e.isEmpty()) break;
                    s.log().write(who + " approved picture " + id);
                    if (p != null) post(s, e.get(), p.poster(), p.channel());
                    source.sendSuccess(() -> Msg.t("speakeasy.staff.approved"), false);
                }
                case "deny" -> {
                    SpeakEasyServer.Pending p = s.takePending(id);
                    Optional<MediaStore.Entry> e = s.media().get(id);
                    s.media().delete(id);
                    s.log().write(who + " turned down picture " + id);
                    removeEverywhere(s, id);
                    UUID poster = p != null ? p.poster() : e.map(MediaStore.Entry::poster).orElse(null);
                    ServerPlayer pp = poster == null ? null : s.server().getPlayerList().getPlayer(poster);
                    if (pp != null) pp.sendSystemMessage(Msg.t("speakeasy.picture.denied").withStyle(ChatFormatting.GRAY));
                    source.sendSuccess(() -> Msg.t("speakeasy.staff.denied"), false);
                }
                case "delete" -> {
                    s.takePending(id);
                    s.media().delete(id);
                    s.log().write(who + " deleted picture " + id);
                    removeEverywhere(s, id);
                    source.sendSuccess(() -> Msg.t("speakeasy.staff.deleted"), true);
                }
                default -> { return 0; }
            }
        } catch (IOException e) {
            source.sendFailure(Component.literal(e.getMessage()));
            return 0;
        }
        return 1;
    }

    private static void removeEverywhere(SpeakEasyServer s, String id) {
        for (ServerPlayer p : s.server().getPlayerList().getPlayers()) {
            if (SpeakNet.hasMod(p)) SpeakNet.send(p, new Payloads.PictureRemoved(id));
        }
    }

    public static int listWaiting(CommandSourceStack source) {
        SpeakEasyServer s = SpeakEasyServer.get(source.getServer());
        if (s.pending().isEmpty()) {
            source.sendSystemMessage(Msg.t("speakeasy.staff.none_waiting"));
            return 0;
        }
        for (Map.Entry<String, SpeakEasyServer.Pending> e : s.pending().entrySet()) {
            String name = s.media().get(e.getKey()).map(MediaStore.Entry::posterName).orElse("?");
            source.sendSystemMessage(approvalLine(Component.literal(name), e.getKey(), e.getValue().channel()));
        }
        return s.pending().size();
    }
}
