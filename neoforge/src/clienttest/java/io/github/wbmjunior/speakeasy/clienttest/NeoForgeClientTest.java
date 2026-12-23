package io.github.wbmjunior.speakeasy.clienttest;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

/** Runs the client tests on NeoForge: ./gradlew :neoforge:runClientTest (needs a display; see scripts/run-client-xvfb.sh). */
@Mod(value = "speakeasy_clienttest", dist = Dist.CLIENT)
public final class NeoForgeClientTest {
    public NeoForgeClientTest() {
        if (TestGame.wanted()) NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> TestGame.tick());
    }
}
