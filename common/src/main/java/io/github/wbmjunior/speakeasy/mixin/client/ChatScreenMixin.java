package io.github.wbmjunior.speakeasy.mixin.client;

import io.github.wbmjunior.speakeasy.client.ChatExtras;
import io.github.wbmjunior.speakeasy.client.Pictures;
import io.github.wbmjunior.speakeasy.client.SpeakEasyClient;
import java.nio.file.Path;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Adds the emoji picker, :shortcode suggestions, channel tabs and picture sending to the chat box. */
@Mixin(ChatScreen.class)
abstract class ChatScreenMixin extends Screen {
    @Shadow protected EditBox input;
    @Unique private ChatExtras speakeasy$extras;

    protected ChatScreenMixin(Component title) {
        super(title);
    }

    @Inject(method = "init", at = @At("TAIL"))
    private void speakeasy$init(CallbackInfo ci) {
        speakeasy$extras = new ChatExtras(input, font, width);
    }

    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
    private void speakeasy$key(KeyEvent event, CallbackInfoReturnable<Boolean> cir) {
        if (speakeasy$extras != null && speakeasy$extras.keyPressed(event.key(), event.hasShiftDown())) cir.setReturnValue(true);
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void speakeasy$click(MouseButtonEvent event, boolean doubleClick, CallbackInfoReturnable<Boolean> cir) {
        if (speakeasy$extras != null && event.isLeftMouse() && speakeasy$extras.mouseClicked(event.x(), event.y())) cir.setReturnValue(true);
    }

    @Inject(method = "mouseScrolled", at = @At("HEAD"), cancellable = true)
    private void speakeasy$scroll(double x, double y, double scrollX, double scrollY, CallbackInfoReturnable<Boolean> cir) {
        if (speakeasy$extras != null && speakeasy$extras.mouseScrolled(x, y, scrollY)) cir.setReturnValue(true);
    }

    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void speakeasy$render(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        if (speakeasy$extras == null) return;
        int mx = (int) minecraft.mouseHandler.getScaledXPos(minecraft.getWindow());
        int my = (int) minecraft.mouseHandler.getScaledYPos(minecraft.getWindow());
        speakeasy$extras.render(graphics, mx, my);
    }

    @Override
    public void onFilesDrop(List<Path> paths) {
        if (SpeakEasyClient.pictures() && !paths.isEmpty()) {
            Pictures.send(paths.getFirst());
        } else {
            super.onFilesDrop(paths);
        }
    }
}
