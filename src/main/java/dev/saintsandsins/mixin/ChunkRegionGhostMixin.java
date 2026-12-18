package dev.saintsandsins.mixin;

import dev.saintsandsins.client.Ghosts;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.render.chunk.ChunkRendererRegion;
import net.minecraft.util.math.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Blocks the cutscene camera sees through are left out of the chunk meshes (and drawn see-through by {@link Ghosts}). */
@Mixin(ChunkRendererRegion.class)
public abstract class ChunkRegionGhostMixin {
    @Inject(method = "getBlockState", at = @At("HEAD"), cancellable = true)
    private void saintsandsins$ghost(BlockPos pos, CallbackInfoReturnable<BlockState> cir) {
        if (Ghosts.any && Ghosts.has(pos)) cir.setReturnValue(Blocks.AIR.getDefaultState());
    }
}
