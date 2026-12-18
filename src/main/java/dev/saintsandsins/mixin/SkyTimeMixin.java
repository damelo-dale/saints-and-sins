package dev.saintsandsins.mixin;

import dev.saintsandsins.client.Sky;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.dimension.DimensionType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A scene sets the hour on the screen only: sun, sky colour and daylight follow its mood; the server is untouched. */
@Mixin(DimensionType.class)
public class SkyTimeMixin {
    @Inject(method = "getSkyAngle", at = @At("HEAD"), cancellable = true)
    private void sas$hour(long time, CallbackInfoReturnable<Float> cir) {
        float t = Sky.timeOverride();
        if (t < 0) return;
        double d = MathHelper.fractionalPart(t / 24000.0 - 0.25);
        double e = 0.5 - Math.cos(d * Math.PI) / 2.0;
        cir.setReturnValue((float) (d * 2.0 + e) / 3.0F);
    }
}