package io.github.wbmjunior.speakeasy.core.chat;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Every chat channel on a server, who is in each one, and which channel each player is talking
 * in. Nothing here knows about Minecraft; the server code asks it questions and acts on the answers.
 */
public final class ChannelBook {
    /** Channel names: lowercase letters, digits, - and _, 2 to 16 long, starting with a letter or digit. */
    public static final Pattern NAME = Pattern.compile("[a-z0-9][a-z0-9_-]{1,15}");
    private static final Set<String> RESERVED = Set.of("all", "global", "here", "everyone", "off", "none");

    /** One channel. Members are kept in the order they joined; the first is the owner. */
    public static final class Channel {
        private final String name;
        private UUID owner;
        private final boolean inviteOnly;
        private final long created;
        private final LinkedHashSet<UUID> members = new LinkedHashSet<>();
        private final LinkedHashSet<UUID> invited = new LinkedHashSet<>();

        Channel(String name, UUID owner, boolean inviteOnly, long created) {
            this.name = name;
            this.owner = owner;
            this.inviteOnly = inviteOnly;
            this.created = created;
        }

        public String name() { return name; }
        public UUID owner() { return owner; }
        public boolean inviteOnly() { return inviteOnly; }
        public long created() { return created; }
        public Set<UUID> members() { return Set.copyOf(members); }
        public boolean has(UUID player) { return members.contains(player); }
        public boolean isInvited(UUID player) { return invited.contains(player); }
        public int size() { return members.size(); }
    }

    /** What happened when someone asked for a change. */
    public enum Result {
        OK, DISABLED, BAD_NAME, TAKEN, LIMIT, PRIVATE_OFF, NO_SUCH_CHANNEL, NOT_INVITED, ALREADY_IN,
        NOT_IN, FULL, NOT_OWNER, NOT_A_MEMBER, SELF;

        public boolean ok() { return this == OK; }
    }

    /** The rules a change is checked against; built from the server's settings each time. */
    public record Rules(boolean enabled, int perPlayer, boolean privateAllowed, int maxMembers) {}

    private final Map<String, Channel> channels = new HashMap<>();
    private final Map<UUID, String> focus = new HashMap<>();
    private boolean dirty;

    public Optional<Channel> get(String name) {
        return Optional.ofNullable(channels.get(name));
    }

    public Collection<Channel> all() {
        return List.copyOf(channels.values());
    }

    /** Checks a name a player typed, without saying whether it is free. */
    public static boolean validName(String name) {
        return NAME.matcher(name).matches() && !RESERVED.contains(name);
    }

    /** How many channels this player owns. */
    public int ownedBy(UUID player) {
        int n = 0;
        for (Channel c : channels.values()) if (c.owner.equals(player)) n++;
        return n;
    }

    /** Makes a channel with the player as its owner and only member. Staff skip the per-player limit. */
    public Result create(UUID owner, String name, boolean inviteOnly, boolean staff, Rules rules, long now) {
        if (!rules.enabled()) return Result.DISABLED;
        if (!validName(name)) return Result.BAD_NAME;
        if (channels.containsKey(name)) return Result.TAKEN;
        if (inviteOnly && !rules.privateAllowed() && !staff) return Result.PRIVATE_OFF;
        if (!staff && ownedBy(owner) >= rules.perPlayer()) return Result.LIMIT;
        Channel c = new Channel(name, owner, inviteOnly, now);
        c.members.add(owner);
        channels.put(name, c);
        focus.put(owner, name);
        dirty = true;
        return Result.OK;
    }

    /** Joins a channel. Invite-only channels need an invite, unless the player is staff. */
    public Result join(UUID player, String name, boolean staff, Rules rules) {
        if (!rules.enabled()) return Result.DISABLED;
        Channel c = channels.get(name);
        if (c == null) return Result.NO_SUCH_CHANNEL;
        if (c.members.contains(player)) return Result.ALREADY_IN;
        if (c.inviteOnly && !c.invited.contains(player) && !staff) return Result.NOT_INVITED;
        if (c.members.size() >= rules.maxMembers() && !staff) return Result.FULL;
        c.invited.remove(player);
        c.members.add(player);
        dirty = true;
        return Result.OK;
    }

    /**
     * Leaves a channel. When the owner leaves, the member who joined next becomes the owner;
     * a channel nobody is left in is closed.
     */
    public Result leave(UUID player, String name) {
        Channel c = channels.get(name);
        if (c == null) return Result.NO_SUCH_CHANNEL;
        if (!c.members.remove(player)) return Result.NOT_IN;
        if (name.equals(focus.get(player))) focus.remove(player);
        if (c.members.isEmpty()) {
            close(name);
        } else if (c.owner.equals(player)) {
            c.owner = c.members.iterator().next();
        }
        dirty = true;
        return Result.OK;
    }

    /** Invites a player to an invite-only channel; only its owner or staff can. */
    public Result invite(UUID by, UUID target, String name, boolean staff) {
        Channel c = channels.get(name);
        if (c == null) return Result.NO_SUCH_CHANNEL;
        if (!staff && !c.owner.equals(by)) return Result.NOT_OWNER;
        if (c.members.contains(target)) return Result.ALREADY_IN;
        c.invited.add(target);
        dirty = true;
        return Result.OK;
    }

    /** Removes a player from a channel and takes back any invite; only its owner or staff can. */
    public Result kick(UUID by, UUID target, String name, boolean staff) {
        Channel c = channels.get(name);
        if (c == null) return Result.NO_SUCH_CHANNEL;
        if (!staff && !c.owner.equals(by)) return Result.NOT_OWNER;
        if (by.equals(target)) return Result.SELF;
        boolean wasInvited = c.invited.remove(target);
        if (!c.members.contains(target)) {
            if (wasInvited) dirty = true;
            return wasInvited ? Result.OK : Result.NOT_A_MEMBER;
        }
        return leave(target, name);
    }

    /** Closes a channel for everyone; only its owner or staff can. */
    public Result delete(UUID by, String name, boolean staff) {
        Channel c = channels.get(name);
        if (c == null) return Result.NO_SUCH_CHANNEL;
        if (!staff && !c.owner.equals(by)) return Result.NOT_OWNER;
        close(name);
        return Result.OK;
    }

    private void close(String name) {
        channels.remove(name);
        focus.values().removeIf(name::equals);
        dirty = true;
    }

    /**
     * Sets which channel a player's plain chat goes to, or clears it with {@code null} so plain chat
     * goes to everyone again. The player has to be in the channel.
     */
    public Result focus(UUID player, String name) {
        if (name == null) {
            if (focus.remove(player) != null) dirty = true;
            return Result.OK;
        }
        Channel c = channels.get(name);
        if (c == null) return Result.NO_SUCH_CHANNEL;
        if (!c.members.contains(player)) return Result.NOT_IN;
        focus.put(player, name);
        dirty = true;
        return Result.OK;
    }

    /** The channel a player's plain chat goes to, if they picked one and are still in it. */
    public Optional<Channel> focusOf(UUID player) {
        String name = focus.get(player);
        if (name == null) return Optional.empty();
        Channel c = channels.get(name);
        if (c == null || !c.members.contains(player)) return Optional.empty();
        return Optional.of(c);
    }

    /** The channels a player is in, by name. */
    public List<Channel> channelsOf(UUID player) {
        List<Channel> out = new ArrayList<>();
        for (Channel c : channels.values()) if (c.members.contains(player)) out.add(c);
        out.sort(Comparator.comparing(Channel::name));
        return out;
    }

    /** The channels a player can see in a list: open ones, and ones they are in or invited to. Staff see all. */
    public List<Channel> visibleTo(UUID player, boolean staff) {
        List<Channel> out = new ArrayList<>();
        for (Channel c : channels.values()) {
            if (staff || !c.inviteOnly || c.members.contains(player) || c.invited.contains(player)) out.add(c);
        }
        out.sort(Comparator.comparing(Channel::name));
        return out;
    }

    /** Whether something changed since the last save. */
    public boolean dirty() {
        return dirty;
    }

    /** Writes the book as tab-separated lines, one fact per line. */
    public List<String> save() {
        List<String> lines = new ArrayList<>();
        lines.add("# Speak Easy channels. Edit only while the server is stopped.");
        List<Channel> sorted = new ArrayList<>(channels.values());
        sorted.sort(Comparator.comparing(Channel::name));
        for (Channel c : sorted) {
            lines.add(String.join("\t", "channel", c.name, c.owner.toString(), c.inviteOnly ? "invite" : "open", Long.toString(c.created)));
            for (UUID m : c.members) lines.add(String.join("\t", "member", c.name, m.toString()));
            for (UUID i : c.invited) lines.add(String.join("\t", "invited", c.name, i.toString()));
        }
        List<Map.Entry<UUID, String>> foci = new ArrayList<>(focus.entrySet());
        foci.sort(Map.Entry.comparingByKey());
        for (Map.Entry<UUID, String> e : foci) lines.add(String.join("\t", "focus", e.getKey().toString(), e.getValue()));
        dirty = false;
        return lines;
    }

    /** Reads lines written by {@link #save()}, skipping any line it can't make sense of. */
    public static ChannelBook load(List<String> lines) {
        ChannelBook book = new ChannelBook();
        for (String line : lines) {
            if (line.isBlank() || line.startsWith("#")) continue;
            String[] p = line.split("\t");
            try {
                switch (p[0]) {
                    case "channel" -> {
                        if (p.length < 5 || !validName(p[1])) continue;
                        book.channels.put(p[1], new Channel(p[1], UUID.fromString(p[2]), p[3].equals("invite"), Long.parseLong(p[4])));
                    }
                    case "member" -> {
                        Channel c = book.channels.get(p[1]);
                        if (c != null) c.members.add(UUID.fromString(p[2]));
                    }
                    case "invited" -> {
                        Channel c = book.channels.get(p[1]);
                        if (c != null) c.invited.add(UUID.fromString(p[2]));
                    }
                    case "focus" -> book.focus.put(UUID.fromString(p[1]), p[2]);
                    default -> { }
                }
            } catch (IllegalArgumentException | ArrayIndexOutOfBoundsException e) {
                // A damaged line is skipped; the rest of the book still loads.
            }
        }
        book.channels.values().removeIf(c -> c.members.isEmpty());
        for (Channel c : book.channels.values()) {
            if (!c.members.contains(c.owner)) c.owner = c.members.iterator().next();
        }
        book.focus.entrySet().removeIf(e -> !book.channels.containsKey(e.getValue()));
        return book;
    }
}
