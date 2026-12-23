package io.github.wbmjunior.speakeasy.fabric.gametest;

import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.minecraft.server.MinecraftServer;

/** Waits for something on the server, one client tick at a time; Fabric's own waitFor is newer than 26.1. */
final class ServerWait {
    private ServerWait() {}

    static void until(ClientGameTestContext context, TestServerContext server, Predicate<MinecraftServer> done, int ticks) {
        for (int i = 0; i < ticks; i++) {
            if (server.computeOnServer(done::test)) return;
            context.waitTick();
        }
        if (!server.computeOnServer(done::test)) throw new AssertionError("Timed out after " + ticks + " ticks waiting on the server");
    }
}
