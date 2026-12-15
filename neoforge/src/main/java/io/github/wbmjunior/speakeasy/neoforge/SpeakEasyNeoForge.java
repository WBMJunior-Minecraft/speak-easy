package io.github.wbmjunior.speakeasy.neoforge;

import io.github.wbmjunior.speakeasy.SpeakEasy;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;

@Mod(SpeakEasy.MOD_ID)
public class SpeakEasyNeoForge {
    public SpeakEasyNeoForge(IEventBus modBus) {
        SpeakEasy.init();
    }
}
