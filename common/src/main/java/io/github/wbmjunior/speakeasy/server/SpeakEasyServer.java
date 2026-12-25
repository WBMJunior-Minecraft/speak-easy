package io.github.wbmjunior.speakeasy.server;

import io.github.wbmjunior.speakeasy.SpeakEasy;
import io.github.wbmjunior.speakeasy.core.Settings;
import io.github.wbmjunior.speakeasy.core.chat.ChannelBook;
import io.github.wbmjunior.speakeasy.core.chat.RateLimiter;
import io.github.wbmjunior.speakeasy.core.chat.WordFilter;
import io.github.wbmjunior.speakeasy.core.io.SaveFiles;
import io.github.wbmjunior.speakeasy.core.media.MediaStore;
import io.github.wbmjunior.speakeasy.core.media.Upload;
import io.github.wbmjunior.speakeasy.net.Payloads;
import io.github.wbmjunior.speakeasy.net.SpeakNet;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permission;
import net.minecraft.server.permissions.PermissionLevel;
import net.minecraft.server.permissions.PermissionSet;
import net.minecraft.world.level.storage.LevelResource;
import org.jspecify.annotations.Nullable;

/**
 * Speak Easy's state for one running server: settings, channels, limits, stored pictures and the
 * moderation log. Made the first time something asks for it and dropped when the server stops.
 */
public final class SpeakEasyServer {
    private static @Nullable SpeakEasyServer current;
    /** For GameTests: settings to use instead of the file. */
    private static @Nullable Settings override;

    private final MinecraftServer server;
    private final Path dataDir;
    private Settings settings;
    private WordFilter filter;
    private final ChannelBook book;
    private RateLimiter chatLimit;
    private RateLimiter pictureLimit;
    /** Picture downloads; generous, only there to stop a broken or hostile client asking nonstop. */
    private final RateLimiter downloadLimit = new RateLimiter(60, 60_000);
    private final MediaStore media;
    private final ModLog log;
    private final ModLog reportLog;
    /** The latest reports this session, newest last, for /speakeasy reports. */
    private final Deque<Report> reports = new ArrayDeque<>();
    /** What each player's game was last told, to tell it again when that changes (they became an operator, say). */
    private final Map<UUID, Payloads.Hello> told = new HashMap<>();
    final Map<UUID, Upload> uploads = new HashMap<>();
    private final Map<UUID, Deque<String>> recent = new HashMap<>();
    private final Set<UUID> pictureMuted = new HashSet<>();
    /**
     * Pictures waiting for staff approval: who posted, and the channel it goes to ("" for everyone).
     * Kept in pending.tsv so a restart doesn't lose them; change it only through the methods below.
     */
    private final Map<String, Pending> pending = new java.util.LinkedHashMap<>();
    private long lastSave;
    private long lastPurge;

    record Pending(UUID poster, String channel) {}

    /** A player's report about another player. */
    public record Report(long time, String by, String about, String reason, List<String> messages) {}

    private SpeakEasyServer(MinecraftServer server) {
        this.server = server;
        this.dataDir = server.getWorldPath(LevelResource.ROOT).resolve("speakeasy");
        this.book = loadBook();
        this.media = new MediaStore(dataDir.resolve("pictures"));
        this.log = new ModLog(dataDir.resolve("moderation.log"));
        this.reportLog = new ModLog(dataDir.resolve("reports.log"));
        loadMuted();
        loadPending();
        reload();
    }

    /** The state for this server, made on first use. */
    public static SpeakEasyServer get(MinecraftServer server) {
        if (current == null || current.server != server) current = new SpeakEasyServer(server);
        return current;
    }

    public static @Nullable SpeakEasyServer peek() {
        return current;
    }

    /** For GameTests: use these settings until set back to null. */
    public static void override(@Nullable Settings settings) {
        override = settings;
        if (current != null) current.reload();
    }

    /** Reads the settings and word list again and tells every player what changed. */
    public void reload() {
        ServerConfig.Loaded loaded = ServerConfig.load(server.getServerDirectory().resolve("config"));
        settings = override != null ? override : loaded.settings();
        filter = loaded.filter();
        chatLimit = new RateLimiter(settings.chatPerTenSeconds(), 10_000);
        pictureLimit = new RateLimiter(settings.imagesPerMinute(), 60_000);
        for (ServerPlayer p : server.getPlayerList().getPlayers()) hello(p);
    }

    public MinecraftServer server() { return server; }
    public Settings settings() { return settings; }
    public WordFilter filter() { return filter; }
    public ChannelBook book() { return book; }
    public MediaStore media() { return media; }
    public ModLog log() { return log; }
    public Path dataDir() { return dataDir; }

    public ChannelBook.Rules rules() {
        return new ChannelBook.Rules(settings.channelsEnabled(), settings.channelsPerPlayer(), settings.privateChannels(), settings.maxMembers());
    }

    /** The channel a player's plain chat goes to. None while channels are turned off; the choice is kept for when they're back on. */
    public Optional<ChannelBook.Channel> focusOf(UUID player) {
        return settings.channelsEnabled() ? book.focusOf(player) : Optional.empty();
    }

    public boolean isStaff(PermissionSet permissions) {
        return permissions.hasPermission(new Permission.HasCommandLevel(PermissionLevel.byId(settings.staffLevel())));
    }

    public boolean isStaff(ServerPlayer player) {
        return isStaff(player.permissions());
    }

    public boolean isStaff(CommandSourceStack source) {
        return isStaff(source.permissions());
    }

    public boolean canPostPictures(ServerPlayer player) {
        if (isPictureMuted(player)) return false;
        return switch (settings.images()) {
            case OFF -> false;
            case STAFF -> isStaff(player);
            case APPROVAL, ON -> true;
        };
    }

    /** Tells a player's game what this server allows, and which channels they're in. */
    public void hello(ServerPlayer player) {
        if (!SpeakNet.hasMod(player)) return;
        Payloads.Hello hello = new Payloads.Hello(settings.emoji(), canPostPictures(player), settings.maxImageKb() * 1024);
        told.put(player.getUUID(), hello);
        SpeakNet.send(player, hello);
        sendChannels(player);
    }

    public void sendChannels(ServerPlayer player) {
        if (!SpeakNet.hasMod(player)) return;
        List<String> names = new ArrayList<>();
        String focus = focusOf(player.getUUID()).map(ChannelBook.Channel::name).orElse("");
        // One packet lists at most CHANNEL_TABS channels; a longer list can't be sent and would
        // disconnect the player. The one they talk in always makes the list.
        if (!focus.isEmpty()) names.add(focus);
        for (ChannelBook.Channel c : settings.channelsEnabled() ? book.channelsOf(player.getUUID()) : List.<ChannelBook.Channel>of()) {
            if (names.size() >= Payloads.CHANNEL_TABS) break;
            if (!c.name().equals(focus)) names.add(c.name());
        }
        names.sort(null);
        SpeakNet.send(player, new Payloads.Channels(names, focus));
    }

    /** Sends the channel list again to everyone in a channel, after it changed. */
    public void sendChannels(Iterable<UUID> players) {
        for (UUID id : players) {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p != null) sendChannels(p);
        }
    }

    /** Whether a player may send one more chat message now. */
    public boolean chatAllowed(ServerPlayer player) {
        return isStaff(player) || chatLimit.tryAcquire(player.getUUID(), System.currentTimeMillis());
    }

    public int chatWait(ServerPlayer player) {
        return chatLimit.secondsUntilNext(player.getUUID(), System.currentTimeMillis());
    }

    public boolean pictureAllowed(ServerPlayer player) {
        return isStaff(player) || pictureLimit.tryAcquire(player.getUUID(), System.currentTimeMillis());
    }

    public boolean downloadAllowed(ServerPlayer player) {
        return downloadLimit.tryAcquire(player.getUUID(), System.currentTimeMillis());
    }

    /** Remembers a player's recent messages, so a report can include them. */
    public void remember(ServerPlayer player, String where, String text) {
        Deque<String> d = recent.computeIfAbsent(player.getUUID(), k -> new ArrayDeque<>());
        d.addLast(where + ": " + text);
        while (d.size() > 20) d.removeFirst();
    }

    public List<String> recentMessages(UUID player) {
        Deque<String> d = recent.get(player);
        return d == null ? List.of() : List.copyOf(d);
    }

    /** Saves a report to reports.log and keeps it for /speakeasy reports. */
    public void addReport(Report r) {
        StringBuilder b = new StringBuilder(r.by() + " reported " + r.about() + ": " + (r.reason().isEmpty() ? "(no reason given)" : r.reason()));
        for (String m : r.messages()) b.append(" | ").append(m);
        reportLog.write(b.toString());
        reports.addLast(r);
        while (reports.size() > 50) reports.removeFirst();
    }

    public List<Report> reports() {
        return List.copyOf(reports);
    }

    public ModLog reportLog() {
        return reportLog;
    }

    /** Muted in Speak Easy, or muted altogether by a mod that does that. */
    public boolean isPictureMuted(ServerPlayer player) {
        return pictureMuted.contains(player.getUUID()) || OtherMods.isMuted(player);
    }

    public void setPictureMuted(UUID player, boolean muted) {
        if (muted) pictureMuted.add(player);
        else pictureMuted.remove(player);
        saveMuted();
        ServerPlayer p = server.getPlayerList().getPlayer(player);
        if (p != null) hello(p);
    }

    // ---- lifecycle, called by each loader ----

    public static void onJoin(ServerPlayer player) {
        SpeakEasyServer s = get(player.level().getServer());
        s.hello(player);
    }

    public static void onLeave(ServerPlayer player) {
        SpeakEasyServer s = current;
        if (s == null) return;
        s.uploads.remove(player.getUUID());
        s.told.remove(player.getUUID());
    }

    public static void onTick(MinecraftServer server) {
        SpeakEasyServer s = current;
        if (s == null || s.server != server) return;
        long now = System.currentTimeMillis();
        if (s.book.dirty() && now - s.lastSave > 30_000) s.saveBook();
        if (now - s.lastPurge > 60 * 60_000L) s.purge(now);
        if (server.getTickCount() % 20 == 0) {
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                Payloads.Hello last = s.told.get(p.getUUID());
                if (last != null && last.pictures() != s.canPostPictures(p)) s.hello(p);
            }
        }
        // Drop uploads that sent nothing for a minute, and say so; one that is slow but still
        // sending carries on.
        s.uploads.entrySet().removeIf(e -> {
            if (!e.getValue().stalled(now, 60_000)) return false;
            ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
            if (p != null) PictureService.stalled(p, e.getValue().id());
            return true;
        });
    }

    public static void onStop(MinecraftServer server) {
        SpeakEasyServer s = current;
        if (s == null || s.server != server) return;
        s.saveBook();
        current = null;
    }

    private void purge(long now) {
        lastPurge = now;
        int days = settings.imageExpiryDays();
        if (days <= 0) return;
        try {
            int n = media.deleteOlderThan(now - days * 24L * 60 * 60 * 1000);
            if (n > 0) log.write("Deleted " + n + " pictures older than " + days + " days");
        } catch (IOException e) {
            SpeakEasy.LOG.warn("Couldn't clear old pictures", e);
        }
    }

    private Path bookFile() {
        return dataDir.resolve("channels.tsv");
    }

    private ChannelBook loadBook() {
        Path f = bookFile();
        if (!Files.isRegularFile(f)) return new ChannelBook();
        try {
            return ChannelBook.load(SaveFiles.readLines(f));
        } catch (IOException e) {
            SpeakEasy.LOG.warn("Couldn't read {}, starting with no channels; the old file is kept as {}", f, SaveFiles.setAside(f), e);
            return new ChannelBook();
        }
    }

    public void saveBook() {
        lastSave = System.currentTimeMillis();
        try {
            SaveFiles.writeAtomically(bookFile(), book.save());
        } catch (IOException e) {
            SpeakEasy.LOG.warn("Couldn't save channels", e);
        }
    }

    /** Pictures waiting for approval, oldest first. */
    Map<String, Pending> pending() {
        return java.util.Collections.unmodifiableMap(pending);
    }

    void addPending(String id, Pending p) {
        pending.put(id, p);
        savePending();
    }

    /** Takes a picture off the waiting list, returning what it was waiting with, or null. */
    @Nullable Pending takePending(String id) {
        Pending p = pending.remove(id);
        if (p != null) savePending();
        return p;
    }

    private Path pendingFile() {
        return dataDir.resolve("pending.tsv");
    }

    private void loadPending() {
        Path f = pendingFile();
        if (!Files.isRegularFile(f)) return;
        try {
            for (String line : SaveFiles.readLines(f)) {
                if (line.isBlank() || line.startsWith("#")) continue;
                String[] parts = line.split("\t", -1);
                if (parts.length < 2) continue;
                try {
                    String id = parts[0];
                    // Skip pictures that were deleted or approved while the server was off.
                    if (media.get(id).map(MediaStore.Entry::approved).orElse(true)) continue;
                    pending.put(id, new Pending(UUID.fromString(parts[1]), parts.length > 2 ? parts[2] : ""));
                } catch (IllegalArgumentException e) {
                    // skip a damaged line
                }
            }
        } catch (IOException e) {
            SpeakEasy.LOG.warn("Couldn't read {}; the old file is kept as {}", f, SaveFiles.setAside(f), e);
        }
    }

    private void savePending() {
        List<String> lines = new ArrayList<>();
        lines.add("# Pictures waiting for staff approval: picture, poster, channel (empty for everyone).");
        for (Map.Entry<String, Pending> e : pending.entrySet()) {
            lines.add(e.getKey() + "\t" + e.getValue().poster() + "\t" + e.getValue().channel());
        }
        try {
            SaveFiles.writeAtomically(pendingFile(), lines);
        } catch (IOException e) {
            SpeakEasy.LOG.warn("Couldn't save pictures waiting for approval", e);
        }
    }

    private void loadMuted() {
        Path f = dataDir.resolve("picture-muted.txt");
        if (!Files.isRegularFile(f)) return;
        try {
            for (String line : SaveFiles.readLines(f)) {
                try {
                    if (!line.isBlank() && !line.startsWith("#")) pictureMuted.add(UUID.fromString(line.split("\\s")[0]));
                } catch (IllegalArgumentException e) {
                    // skip a damaged line
                }
            }
        } catch (IOException e) {
            SpeakEasy.LOG.warn("Couldn't read {}; the old file is kept as {}", f, SaveFiles.setAside(f), e);
        }
    }

    private void saveMuted() {
        List<String> lines = new ArrayList<>();
        lines.add("# Players who can't post pictures. Change with /speakeasy pictures mute|unmute.");
        for (UUID id : pictureMuted) lines.add(id.toString());
        try {
            SaveFiles.writeAtomically(dataDir.resolve("picture-muted.txt"), lines);
        } catch (IOException e) {
            SpeakEasy.LOG.warn("Couldn't save picture mutes", e);
        }
    }
}
