package dev.saintsandsins.mixin;

import dev.saintsandsins.client.Music;
import net.minecraft.client.sound.SoundLoader;
import net.minecraft.resource.Resource;
import net.minecraft.resource.ResourceFactory;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

/** Lets the sound engine stream Corinthio music straight from the player's music folder. */
@Mixin(SoundLoader.class)
public abstract class SoundLoaderMixin {
    @Shadow @Final @Mutable private ResourceFactory resourceFactory;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void saintsandsins$musicFolder(ResourceFactory original, CallbackInfo ci) {
        ResourceFactory base = resourceFactory;
        resourceFactory = id -> {
            Path file = Music.file(id);
            if (file != null && Files.isRegularFile(file)) return Optional.of(new Resource(null, () -> Files.newInputStream(file)));
            return base.getResource(id);
        };
    }
}
