package dev.saintsandsins.mixin;

import dev.saintsandsins.rpg.WowDamage;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.mob.WitchEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Minecraft's witches shrug off 85% of magic; Corinthio's witch-type creatures take spells like anything else. */
@Mixin(WitchEntity.class)
public abstract class WitchDamageMixin {
    @Inject(method = "modifyAppliedDamage", at = @At("HEAD"), cancellable = true)
    private void saintsandsins$noWitchResistance(DamageSource source, float amount, CallbackInfoReturnable<Float> cir) {
        if (WowDamage.ours((LivingEntity) (Object) this)) cir.setReturnValue(amount);
    }
}