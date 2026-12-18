package dev.saintsandsins.mixin;

import dev.saintsandsins.Corinthio;
import dev.saintsandsins.rpg.Combat;
import dev.saintsandsins.rpg.RpgContent;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Soulbound items can't be thrown on the ground for someone else to pick up; they go back in your bags. */
@Mixin(PlayerEntity.class)
public abstract class PlayerDropMixin {
    @Inject(method = "dropItem(Lnet/minecraft/item/ItemStack;ZZ)Lnet/minecraft/entity/ItemEntity;", at = @At("HEAD"), cancellable = true)
    private void saintsandsins$keepSoulbound(ItemStack stack, boolean throwRandomly, boolean retainOwnership, CallbackInfoReturnable<ItemEntity> cir) {
        PlayerEntity self = (PlayerEntity) (Object) this;
        if (!(self instanceof ServerPlayerEntity sp) || stack.isEmpty() || !RpgContent.soulbound(stack) || !Corinthio.isActive(sp.getServer())) return;
        if (sp.isDead()) return;   // dying still drops, as in vanilla
        if (dev.saintsandsins.rpg.Rpg.giveNoDrop(sp, stack)) {
            Combat.err(sp, "That item is soulbound.");
            cir.setReturnValue(null);
        }
    }
}
