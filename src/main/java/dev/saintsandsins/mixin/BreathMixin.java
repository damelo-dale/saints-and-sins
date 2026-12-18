package dev.saintsandsins.mixin;

import dev.saintsandsins.Corinthio;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A minute of breath under water, as in the classic game (Minecraft gives fifteen seconds). */
@Mixin(Entity.class)
public abstract class BreathMixin {
    @Inject(method = "getMaxAir", at = @At("HEAD"), cancellable = true)
    private void saintsandsins$breath(CallbackInfoReturnable<Integer> cir) {
        Entity self = (Entity) (Object) this;
        if (self instanceof PlayerEntity && !self.getWorld().isClient() && Corinthio.isActive(self.getServer())) cir.setReturnValue(1200);
    }
}