package io.github.wbmjunior.speakeasy;

import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Shared entry point. The loader classes call {@link #init()} once at startup. */
public final class SpeakEasy {
    public static final String MOD_ID = "speakeasy";
    public static final Logger LOG = LoggerFactory.getLogger("Speak Easy");

    private SpeakEasy() {}

    public static void init() {
        LOG.info("Speak Easy is ready to talk");
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }
}
