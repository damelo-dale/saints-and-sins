package dev.saintsandsins.mixin;

import dev.saintsandsins.client.ClientMod;
import dev.saintsandsins.client.ClientState;
import dev.saintsandsins.client.Controls;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.input.Input;
import net.minecraft.client.input.KeyboardInput;
import net.minecraft.client.option.GameOptions;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * MMO movement: A/D turn (and strafe only while steering with the right mouse button), Q/E always strafe,
 * both mouse buttons or autorun move forward, backpedalling is slower.
 */
@Mixin(KeyboardInput.class)
public abstract class KeyboardInputMixin extends Input {
    @Shadow @Final private GameOptions settings;

    @Inject(method = "tick", at = @At("TAIL"))
    private void saintsandsins$wow(boolean slowDown, float slowDownFactor, CallbackInfo ci) {
        if (dev.saintsandsins.client.Cine.active) {
            Controls.turn = 0; Controls.autorun = false;
            pressingForward = pressingBack = pressingLeft = pressingRight = jumping = sneaking = false;
            movementSideways = movementForward = 0;
            return;
        }
        if (!ClientState.active || MinecraftClient.getInstance().currentScreen != null) { Controls.turn = 0; return; }
        boolean a = settings.leftKey.isPressed(), d = settings.rightKey.isPressed();
        boolean q = ClientMod.strafeLeft.isPressed(), e = ClientMod.strafeRight.isPressed();
        boolean steering = Controls.rightDown;

        float side = (q ? 1 : 0) - (e ? 1 : 0);
        if (steering) side += (a ? 1 : 0) - (d ? 1 : 0);
        side = Math.max(-1, Math.min(1, side));
        Controls.turn = steering ? 0 : (a ? 1 : 0) - (d ? 1 : 0);

        boolean fwd = settings.forwardKey.isPressed(), back = settings.backKey.isPressed();
        if (back || (fwd && Controls.autorun)) Controls.autorun = false;      // S (or W) cancels autorun
        if (Controls.autorun || (Controls.leftDown && Controls.rightDown)) fwd = true;
        float forward = (fwd ? 1 : 0) - (back ? 1 : 0);
        if (forward < 0) forward *= 0.65f;                                     // backpedal

        pressingForward = fwd;
        pressingBack = back;
        pressingLeft = side > 0;
        pressingRight = side < 0;
        movementSideways = side;
        movementForward = forward;
        if (slowDown) { movementSideways *= slowDownFactor; movementForward *= slowDownFactor; }
    }
}
