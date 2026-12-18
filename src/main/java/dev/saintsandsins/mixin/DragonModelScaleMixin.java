package dev.saintsandsins.mixin;

import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.entity.EnderDragonEntityRenderer;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Corinthio's wyrms are heavier built than the vanilla dragon: half again as wide and as thick, the same length. */
@Mixin(EnderDragonEntityRenderer.DragonEntityModel.class)
public abstract class DragonModelScaleMixin {
    private static final float WIDE = 1.5f;

    @Inject(method = "render", at = @At("HEAD"))
    private void saintsandsins$widen(MatrixStack m, VertexConsumer v, int light, int overlay, int color, CallbackInfo ci) {
        m.push();
        m.scale(WIDE, WIDE, 1f);
    }

    @Inject(method = "render", at = @At("RETURN"))
    private void saintsandsins$restore(MatrixStack m, VertexConsumer v, int light, int overlay, int color, CallbackInfo ci) {
        m.pop();
    }
}
