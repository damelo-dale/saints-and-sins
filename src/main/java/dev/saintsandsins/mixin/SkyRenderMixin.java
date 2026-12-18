package dev.saintsandsins.mixin;

import dev.saintsandsins.client.Sky;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.util.math.MatrixStack;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The high-country sky is laid over the vanilla one, and its soft clouds stand in for the block clouds. */
@Mixin(WorldRenderer.class)
public class SkyRenderMixin {
    @Inject(method = "renderSky", at = @At("RETURN"))
    private void sas$sky(Matrix4f view, Matrix4f proj, float tickDelta, Camera camera, boolean thickFog, Runnable fogCallback, CallbackInfo ci) {
        Sky.render(view, tickDelta, camera, thickFog);
    }

    @Inject(method = "renderClouds", at = @At("HEAD"), cancellable = true)
    private void sas$clouds(MatrixStack matrices, Matrix4f view, Matrix4f proj, float tickDelta, double x, double y, double z, CallbackInfo ci) {
        if (Sky.replacesClouds()) ci.cancel();
    }
}