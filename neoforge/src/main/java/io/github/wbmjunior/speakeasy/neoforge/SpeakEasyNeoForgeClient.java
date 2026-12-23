package io.github.wbmjunior.speakeasy.neoforge;

import io.github.wbmjunior.speakeasy.SpeakEasy;
import io.github.wbmjunior.speakeasy.client.SpeakEasyClient;
import io.github.wbmjunior.speakeasy.net.SpeakNet;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.common.NeoForge;

@Mod(value = SpeakEasy.MOD_ID, dist = Dist.CLIENT)
public class SpeakEasyNeoForgeClient {
    public SpeakEasyNeoForgeClient() {
        SpeakNet.setClient(payload -> ClientPacketDistributor.sendToServer(payload));
        SpeakEasyClient.init();
        // Leaving can be reported after the next server has been joined; only forget if that next
        // server hasn't taken over.
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> {
            var now = net.minecraft.client.Minecraft.getInstance().getConnection();
            if (now == null || now.getConnection() == e.getConnection()) SpeakEasyClient.reset();
        });
        // Also forget the last server on joining the next one, before its packets are handled.
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingIn e) -> SpeakEasyClient.reset());
    }
}
