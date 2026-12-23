package io.github.wbmjunior.speakeasy.compat;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** A screen that draws through {@link #draw}, whatever the game version calls its drawing method. 26.1 to 26.3. */
public abstract class CompatScreen extends Screen {
    protected CompatScreen(Component title) { super(title); }

    protected abstract void draw(GuiGraphicsExtractor g);

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(g, mouseX, mouseY, partialTick);
        draw(g);
    }
}
