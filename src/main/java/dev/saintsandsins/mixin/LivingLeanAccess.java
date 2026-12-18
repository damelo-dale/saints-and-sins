package dev.saintsandsins.mixin;

import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Lets the looks page draw a swimming body upright. */
@Mixin(LivingEntity.class)
public interface LivingLeanAccess {
    @Accessor("leaningPitch") float sas$lean();
    @Accessor("leaningPitch") void sas$setLean(float v);
    @Accessor("lastLeaningPitch") float sas$lastLean();
    @Accessor("lastLeaningPitch") void sas$setLastLean(float v);
}
