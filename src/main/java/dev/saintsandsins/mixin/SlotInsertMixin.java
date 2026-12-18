package dev.saintsandsins.mixin;

import dev.saintsandsins.rpg.RpgContent;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.inventory.EnderChestInventory;
import net.minecraft.inventory.Inventory;
import net.minecraft.inventory.RecipeInputInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.slot.Slot;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Corinthio items in vanilla containers: they are never crafting materials, and a soulbound item only goes in your
 * own bags or your own ender chest (the classic bank), never a chest someone else can open.
 */
@Mixin(Slot.class)
public abstract class SlotInsertMixin {
    @Shadow @Final public Inventory inventory;

    @Inject(method = "canInsert", at = @At("HEAD"), cancellable = true)
    private void sas$canInsert(ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        if (!stack.contains(RpgContent.ITEM_ID) || inventory instanceof PlayerInventory) return;
        if (inventory instanceof RecipeInputInventory) { cir.setReturnValue(false); return; }
        if (RpgContent.soulbound(stack) && !(inventory instanceof EnderChestInventory)) cir.setReturnValue(false);
    }
}
