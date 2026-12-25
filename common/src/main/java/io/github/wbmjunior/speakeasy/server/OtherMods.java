package io.github.wbmjunior.speakeasy.server;

import io.github.wbmjunior.speakeasy.SpeakEasy;
import java.lang.reflect.Method;
import java.util.UUID;
import net.minecraft.network.chat.ChatType;
import net.minecraft.network.chat.PlayerChatMessage;
import net.minecraft.server.level.ServerPlayer;

/**
 * What the server's other mods say about a player: who is muted, and who is hidden from whom. Speak Easy delivers
 * channel chat and pictures itself, so mods that stop or hide players in vanilla's own chat and lists never see them.
 * Server Utility Commands is asked by name, and nothing here needs it to be installed.
 */
public final class OtherMods {
    /** Asks the loader's own chat event, which many mute mods use. */
    public interface ChatEvent {
        boolean allows(PlayerChatMessage message, ServerPlayer sender, ChatType.Bound type);
    }

    private static final String SUC = "net.wbmjunior.serverutilitycommands.moderation.";
    private static final Method MUTED = find("Mutes", "isMuted", UUID.class);
    /** Also tells the player why, in that mod's own words. */
    private static final Method BLOCK_IF_MUTED = find("Mutes", "blockIfMuted", ServerPlayer.class);
    private static final Method HIDDEN = find("Vanish", "isHiddenFrom", ServerPlayer.class, ServerPlayer.class);
    private static ChatEvent chatEvent = (message, sender, type) -> true;

    private OtherMods() {}

    public static void setChatEvent(ChatEvent event) {
        chatEvent = event;
    }

    static boolean isMuted(ServerPlayer player) {
        return ask(MUTED, player.getUUID());
    }

    /** Whether another mod stops this message. The player has been told why when it does. */
    static boolean stopsChat(PlayerChatMessage message, ServerPlayer sender, ChatType.Bound type) {
        return ask(BLOCK_IF_MUTED, sender) || !chatEvent.allows(message, sender, type);
    }

    /** Whether the target is vanished for the viewer, who should then see them as if they had logged out. */
    static boolean hides(ServerPlayer target, ServerPlayer viewer) {
        if (target == viewer) return false;
        if (ask(HIDDEN, target, viewer)) return true;
        // Vanish mods keep the player's body from being sent, and this is where the game decides that. Vanilla only
        // says no for spectators, who are still in the player list.
        return !target.isSpectator() && !viewer.isSpectator() && !target.broadcastToPlayer(viewer);
    }

    private static Method find(String type, String name, Class<?>... parameters) {
        try {
            return Class.forName(SUC + type).getMethod(name, parameters);
        } catch (ClassNotFoundException e) {
            return null; // not installed
        } catch (ReflectiveOperationException | LinkageError e) {
            SpeakEasy.LOG.warn("This version of Server Utility Commands has no {}.{}, so Speak Easy can't follow it", type, name);
            return null;
        }
    }

    private static boolean ask(Method method, Object... arguments) {
        if (method == null) return false;
        try {
            return (boolean) method.invoke(null, arguments);
        } catch (ReflectiveOperationException | RuntimeException e) {
            SpeakEasy.LOG.warn("Server Utility Commands couldn't answer {}", method.getName(), e);
            return false;
        }
    }
}
