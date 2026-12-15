package io.github.wbmjunior.speakeasy.mixin.client;

import io.github.wbmjunior.speakeasy.SpeakEasy;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/**
 * Sits emoji on the same line as the letters around them. Vanilla draws an atlas sprite in text one
 * pixel above the tops of the letters, which looks high; a whole pixel down looks low. Speak Easy's
 * emoji go half a pixel down, centred on the line. Other sprites are left where vanilla puts them.
 */
@Mixin(targets = "net.minecraft.client.gui.font.AtlasGlyphProvider$Instance")
abstract class AtlasGlyphInstanceMixin {
    @Shadow @Final private TextureAtlasSprite sprite;
    @Shadow @Final private float y;

    // Overrides PlainTextRenderable.top(), which vanilla works out as y + 7 - 8.
    public float top() {
        return SpeakEasy.MOD_ID.equals(sprite.contents().name().getNamespace()) ? y - 0.5F : y - 1.0F;
    }
}
