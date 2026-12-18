package dev.saintsandsins.mixin;

import dev.saintsandsins.client.ClientState;
import dev.saintsandsins.client.Controls;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.GameRenderer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** What you are "pointing at" is whatever is under the mouse cursor, not the centre of the screen. */
@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
    @Shadow @Final MinecraftClient client;
    @Shadow public abstract Camera getCamera();

    @Inject(method = "updateCrosshairTarget", at = @At("TAIL"))
    private void saintsandsins$cursorPick(float tickDelta, CallbackInfo ci) {
        if (ClientState.active && client.currentScreen == null && !client.options.getPerspective().isFirstPerson())
            Controls.pick(client, getCamera());
        else Controls.hovered = client.targetedEntity;
    }

    /** No view bob: the WoW camera glides, it does not bounce with each step. */
    @Inject(method = "bobView", at = @At("HEAD"), cancellable = true)
    private void saintsandsins$noBob(net.minecraft.client.util.math.MatrixStack matrices, float tickDelta, CallbackInfo ci) {
        if (ClientState.active) ci.cancel();
    }
}
