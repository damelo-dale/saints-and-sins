package dev.saintsandsins.mixin;

import dev.saintsandsins.client.ClientState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.client.render.RenderTickCounter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * No crosshair in third person (you aim with the mouse cursor), and in Corinthio Minecraft's hotbar, hearts,
 * hunger, XP bar, held-item name and effect icons give way to the Corinthio unit frames and action bar.
 */
@Mixin(InGameHud.class)
public abstract class InGameHudMixin {
    @Inject(method = "renderCrosshair", at = @At("HEAD"), cancellable = true)
    private void saintsandsins$noCrosshair(DrawContext ctx, RenderTickCounter tc, CallbackInfo ci) {
        if (ClientState.active && !MinecraftClient.getInstance().options.getPerspective().isFirstPerson()) ci.cancel();
    }

    @Inject(method = {"renderHotbar", "renderStatusBars", "renderExperienceBar", "renderExperienceLevel",
            "renderHeldItemTooltip", "renderStatusEffectOverlay", "renderMountHealth"}, at = @At("HEAD"), cancellable = true)
    private void saintsandsins$hideVanilla(CallbackInfo ci) {
        if (ClientState.active) ci.cancel();
    }
}
