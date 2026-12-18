package dev.saintsandsins.mixin;

import dev.saintsandsins.client.Cine;
import net.minecraft.client.render.Frustum;
import net.minecraft.client.render.entity.EntityRenderDispatcher;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** In a scene, a body the camera is inside of, or pressed right up against, is not drawn: it would fill the screen. */
@Mixin(EntityRenderDispatcher.class)
public class CineEntityCullMixin {
    @Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
    private <E extends Entity> void sas$cull(E e, Frustum f, double x, double y, double z, CallbackInfoReturnable<Boolean> cir) {
        if (!Cine.active) return;
        var cam = net.minecraft.client.MinecraftClient.getInstance().gameRenderer.getCamera();
        if (cam == null || !cam.isReady()) return;
        var box = e.getBoundingBox().expand(0.35);
        if (box.contains(cam.getPos())) cir.setReturnValue(false);
    }
}