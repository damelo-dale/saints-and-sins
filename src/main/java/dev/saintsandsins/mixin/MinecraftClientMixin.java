package dev.saintsandsins.mixin;

import dev.saintsandsins.client.ClientState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Your current target is outlined. */
@Mixin(MinecraftClient.class)
public abstract class MinecraftClientMixin {
    @Inject(method = "hasOutline", at = @At("HEAD"), cancellable = true)
    private void saintsandsins$targetOutline(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        if (ClientState.active && entity.getId() == ClientState.targetId) cir.setReturnValue(true);
    }
}
