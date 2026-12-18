package dev.saintsandsins.mixin;

import dev.saintsandsins.Corinthio;
import dev.saintsandsins.rpg.WowDamage;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A melee swing follows the weapon's swing timer: before it is ready there is no swing at all (Minecraft would land a
 * weaker one). While the swing is made, its target is remembered so a sword's sweep cannot hurt anything else.
 */
@Mixin(PlayerEntity.class)
public abstract class PlayerSwingMixin {
    @Inject(method = "attack", at = @At("HEAD"), cancellable = true)
    private void saintsandsins$swingTimer(Entity target, CallbackInfo ci) {
        PlayerEntity self = (PlayerEntity) (Object) this;
        if (self.getWorld().isClient() || !Corinthio.isActive(self.getServer())) return;
        if (self.getAttackCooldownProgress(0.5f) < 0.9f) { ci.cancel(); return; }
        WowDamage.swingTarget = target;
    }

    @Inject(method = "attack", at = @At("RETURN"))
    private void saintsandsins$swingDone(Entity target, CallbackInfo ci) {
        WowDamage.swingTarget = null;
    }
}