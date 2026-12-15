package io.github.wbmjunior.speakeasy.fabric;

import io.github.wbmjunior.speakeasy.SpeakEasy;
import net.fabricmc.api.ModInitializer;

public class SpeakEasyFabric implements ModInitializer {
    @Override
    public void onInitialize() {
        SpeakEasy.init();
    }
}
