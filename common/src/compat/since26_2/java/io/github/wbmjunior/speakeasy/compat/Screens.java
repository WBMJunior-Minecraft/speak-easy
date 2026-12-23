package io.github.wbmjunior.speakeasy.compat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.screens.Screen;

/** Where the open screen and the chat live; 26.2 moved them into the game's GUI. This copy is for 26.2 and later. */
public final class Screens {
    private Screens() {}

    public static Screen screen() { return Minecraft.getInstance().gui.screen(); }

    public static void setScreen(Screen screen) { Minecraft.getInstance().gui.setScreen(screen); }

    public static ChatComponent chat() { return Minecraft.getInstance().gui.hud.getChat(); }
}
