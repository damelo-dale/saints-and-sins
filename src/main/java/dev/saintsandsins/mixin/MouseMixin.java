package dev.saintsandsins.mixin;

import dev.saintsandsins.client.ClientState;
import dev.saintsandsins.client.Controls;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.Mouse;
import net.minecraft.client.gui.screen.Screen;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * In Corinthio worlds the cursor stays free like an MMO: buttons go to {@link Controls}, the cursor is only captured
 * while a button is held (to drag the camera or steer), and the wheel zooms (Ctrl + wheel still scrolls the hotbar).
 */
@Mixin(Mouse.class)
public abstract class MouseMixin {
    @Shadow @Final private MinecraftClient client;
    @Shadow private double cursorDeltaX;
    @Shadow private double cursorDeltaY;

    private boolean saintsandsins$inWorld(long window) {
        return ClientState.active && client.currentScreen == null && client.player != null && client.getOverlay() == null
                && window == client.getWindow().getHandle();
    }

    @Inject(method = "onMouseButton", at = @At("HEAD"), cancellable = true)
    private void saintsandsins$button(long window, int button, int action, int mods, CallbackInfo ci) {
        if (dev.saintsandsins.client.Cine.active && client.currentScreen == null && window == client.getWindow().getHandle()) { ci.cancel(); return; }
        if (!saintsandsins$inWorld(window)) return;
        Controls.onButton(client, button, action);
        ci.cancel();
    }

    @Inject(method = "onMouseScroll", at = @At("HEAD"), cancellable = true)
    private void saintsandsins$zoom(long window, double horizontal, double vertical, CallbackInfo ci) {
        if (!saintsandsins$inWorld(window) || client.player.isSpectator()) return;
        if (Screen.hasControlDown()) return;
        if (Screen.hasShiftDown()) {   // Shift + wheel turns the bar page (Windows sends Shift + wheel as a sideways scroll)
            double v = vertical != 0 ? vertical : horizontal;
            if (v != 0) dev.saintsandsins.client.RpgClient.turnPage(v > 0 ? -1 : 1);
            ci.cancel();
            return;
        }
        if (vertical == 0) return;
        ClientState.zoom(vertical);
        ci.cancel();
    }

    /** Keep the cursor free unless we are mid-drag. */
    @Inject(method = "lockCursor", at = @At("HEAD"), cancellable = true)
    private void saintsandsins$keepFree(CallbackInfo ci) {
        if (ClientState.active && client.currentScreen == null && !Controls.allowLock) ci.cancel();
    }

    @Inject(method = "updateMouse", at = @At("HEAD"))
    private void saintsandsins$drag(double timeDelta, CallbackInfo ci) {
        if (!ClientState.active || client.currentScreen != null) return;
        if (Controls.skipDeltaFrames > 0) {            // the jump to the window centre when the cursor is captured is not a drag
            Controls.skipDeltaFrames--;
            cursorDeltaX = 0;
            cursorDeltaY = 0;
            return;
        }
        if (Controls.leftDown || Controls.rightDown) Controls.onDrag(client, cursorDeltaX, cursorDeltaY);
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void saintsandsins$frame(CallbackInfo ci) {
        if (ClientState.active) Controls.frame(client);
    }
}
