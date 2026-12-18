package dev.saintsandsins.mixin;

import dev.saintsandsins.client.Skins;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.util.SkinTextures;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Players wear the skin painted from their character's looks, when they have one. */
@Mixin(AbstractClientPlayerEntity.class)
public abstract class PlayerSkinMixin {
    @Inject(method = "getSkinTextures", at = @At("RETURN"), cancellable = true)
    private void saintsandsins$looks(CallbackInfoReturnable<SkinTextures> cir) {
        AbstractClientPlayerEntity self = (AbstractClientPlayerEntity) (Object) this;
        Identifier id = Skins.texture(self.getUuid());
        if (id == null) return;
        SkinTextures s = cir.getReturnValue();
        cir.setReturnValue(new SkinTextures(id, null, s.capeTexture(), s.elytraTexture(),
                Skins.slim(self.getUuid()) ? SkinTextures.Model.SLIM : SkinTextures.Model.WIDE, false));
    }
}