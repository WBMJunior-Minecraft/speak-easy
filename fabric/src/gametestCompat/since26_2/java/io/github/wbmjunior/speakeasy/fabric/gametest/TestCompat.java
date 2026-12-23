package io.github.wbmjunior.speakeasy.fabric.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

/** Test calls that Fabric's client gametest API renamed in 26.2. This copy is for 26.2 and later. */
final class TestCompat {
    private TestCompat() {}

    static void waitForChunks(TestSingleplayerContext world) { world.getConnection().waitForChunksRender(); }

    static void waitForChunks(TestServerConnection conn) { conn.waitForChunksRender(); }
}
