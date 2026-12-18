package dev.saintsandsins.mixin;

import dev.saintsandsins.client.Music;
import net.minecraft.client.sound.MusicTracker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Minecraft's own music waits while Corinthio music is playing. */
@Mixin(MusicTracker.class)
public abstract class MusicTrackerMixin {
    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void saintsandsins$quiet(CallbackInfo ci) {
        if (Music.replacingVanilla()) ci.cancel();
    }
}
