package dev.saintsandsins.mixin;

import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.entity.EnderDragonEntityRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Reaches the dragon model's head and left foreleg, so a slain wyrm can be drawn without them. */
@Mixin(EnderDragonEntityRenderer.DragonEntityModel.class)
public interface DragonModelAccess {
    @Accessor("head") ModelPart saintsandsins$head();
    @Accessor("leftFrontLeg") ModelPart saintsandsins$leftFrontLeg();
}
