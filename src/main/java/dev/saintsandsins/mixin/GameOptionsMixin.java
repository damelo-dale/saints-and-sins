package dev.saintsandsins.mixin;

import dev.saintsandsins.client.KeyProfile;
import net.minecraft.client.option.GameOptions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Saves the player's own keybinds, never the temporary Corinthio (WoW) layout. */
@Mixin(GameOptions.class)
public abstract class GameOptionsMixin {
    @Inject(method = "write", at = @At("HEAD"))
    private void saintsandsins$before(CallbackInfo ci) { KeyProfile.beforeSave(); }

    @Inject(method = "write", at = @At("RETURN"))
    private void saintsandsins$after(CallbackInfo ci) { KeyProfile.afterSave(); }
}
