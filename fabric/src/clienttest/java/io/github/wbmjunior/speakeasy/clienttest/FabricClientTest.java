package io.github.wbmjunior.speakeasy.clienttest;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

/** Runs the client tests on Fabric: ./gradlew :fabric:runClientTest (needs a display; see scripts/run-client-xvfb.sh). */
public final class FabricClientTest implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        if (TestGame.wanted()) ClientTickEvents.END_CLIENT_TICK.register(mc -> TestGame.tick());
    }
}
