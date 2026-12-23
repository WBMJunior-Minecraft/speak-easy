package io.github.wbmjunior.speakeasy.compat;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** A screen that draws through {@link #draw}, whatever the game version calls its drawing method. This copy is for 1.21.1. */
public abstract class CompatScreen extends Screen {
    protected CompatScreen(Component title) { super(title); }

    protected abstract void draw(GuiGraphics g);

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        draw(g);
    }
}
