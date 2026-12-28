package net.wbmjunior.serverutilitycommands.moderation;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/** Stands in for Server Utility Commands in the tests: the two questions Speak Easy asks it by name. */
public final class Mutes {
    public static final Set<UUID> MUTED = new HashSet<>();

    private Mutes() {}

    public static boolean isMuted(UUID player) {
        return MUTED.contains(player);
    }

    public static boolean blockIfMuted(ServerPlayer player) {
        if (!isMuted(player.getUUID())) return false;
        player.sendSystemMessage(Component.literal("You're muted (test)"));
        return true;
    }
}
