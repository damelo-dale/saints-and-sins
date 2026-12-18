package dev.saintsandsins.mixin;

import dev.saintsandsins.client.ClientState;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The field of view never zooms with running or speed effects (characters always run here, as in WoW). */
@Mixin(AbstractClientPlayerEntity.class)
public abstract class FovMixin {
    @Inject(method = "getFovMultiplier", at = @At("HEAD"), cancellable = true)
    private void saintsandsins$steadyFov(CallbackInfoReturnable<Float> cir) {
        if (ClientState.active) cir.setReturnValue(1f);
    }
}
