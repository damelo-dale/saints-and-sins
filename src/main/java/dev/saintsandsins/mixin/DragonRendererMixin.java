package dev.saintsandsins.mixin;

import dev.saintsandsins.client.Cine;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EnderDragonEntityRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.boss.dragon.EnderDragonEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A wyrm whose head or claw has been carved away in a cutscene is drawn without them. */
@Mixin(EnderDragonEntityRenderer.class)
public abstract class DragonRendererMixin {
    @Shadow @Final private EnderDragonEntityRenderer.DragonEntityModel model;

    @Inject(method = "render(Lnet/minecraft/entity/boss/dragon/EnderDragonEntity;FFLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;I)V", at = @At("HEAD"))
    private void saintsandsins$cut(EnderDragonEntity dragon, float yaw, float tickDelta, MatrixStack m, VertexConsumerProvider v, int light, CallbackInfo ci) {
        int cut = Cine.dragonCut(dragon.getId());
        DragonModelAccess a = (DragonModelAccess) (Object) model;
        a.saintsandsins$head().visible = (cut & 1) == 0;
        a.saintsandsins$leftFrontLeg().visible = (cut & 2) == 0;
    }
}
