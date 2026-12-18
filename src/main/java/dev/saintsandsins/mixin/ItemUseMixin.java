package dev.saintsandsins.mixin;

import dev.saintsandsins.rpg.RpgContent;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A Corinthio item is only its look on a vanilla base: it never does the base item's own thing. Tridents are not
 * thrown, shields are not raised, lanterns and bamboo are not placed, leads and horse armour do nothing to mobs,
 * and maces get no smash. Corinthio items are used through their own "use" (food, potions, scrolls...).
 * Both sides check, so the client does not predict a use the server refuses.
 */
@Mixin(ItemStack.class)
public abstract class ItemUseMixin {
    private boolean sas$rpg() { return ((ItemStack) (Object) this).contains(RpgContent.ITEM_ID); }

    @Inject(method = "use", at = @At("HEAD"), cancellable = true)
    private void sas$use(World world, PlayerEntity user, Hand hand, CallbackInfoReturnable<TypedActionResult<ItemStack>> cir) {
        if (sas$rpg() && !user.isCreative()) cir.setReturnValue(TypedActionResult.pass((ItemStack) (Object) this));
    }

    @Inject(method = "useOnBlock", at = @At("HEAD"), cancellable = true)
    private void sas$useOnBlock(ItemUsageContext ctx, CallbackInfoReturnable<ActionResult> cir) {
        if (sas$rpg() && (ctx.getPlayer() == null || !ctx.getPlayer().isCreative())) cir.setReturnValue(ActionResult.PASS);
    }

    @Inject(method = "useOnEntity", at = @At("HEAD"), cancellable = true)
    private void sas$useOnEntity(PlayerEntity user, LivingEntity target, Hand hand, CallbackInfoReturnable<ActionResult> cir) {
        if (sas$rpg() && !user.isCreative()) cir.setReturnValue(ActionResult.PASS);
    }

    @Inject(method = "postHit", at = @At("HEAD"), cancellable = true)
    private void sas$postHit(LivingEntity target, PlayerEntity attacker, CallbackInfoReturnable<Boolean> cir) {
        if (sas$rpg()) cir.setReturnValue(false);
    }

    @Inject(method = "postDamageEntity", at = @At("HEAD"), cancellable = true)
    private void sas$postDamage(LivingEntity target, PlayerEntity attacker, CallbackInfo ci) {
        if (sas$rpg()) ci.cancel();
    }
}
