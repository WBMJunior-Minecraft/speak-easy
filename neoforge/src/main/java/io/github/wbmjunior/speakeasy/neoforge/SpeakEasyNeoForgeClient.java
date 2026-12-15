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
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> SpeakEasyClient.reset());
    }
}
