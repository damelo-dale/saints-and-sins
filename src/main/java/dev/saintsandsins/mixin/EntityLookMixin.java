package dev.saintsandsins.mixin;

import dev.saintsandsins.client.ClientState;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** While left-dragging, mouse movement swings the camera around the character instead of turning them. */
@Mixin(Entity.class)
public abstract class EntityLookMixin {
    @Inject(method = "changeLookDirection", at = @At("HEAD"), cancellable = true)
    private void saintsandsins$orbit(double dx, double dy, CallbackInfo ci) {
        if (!((Object) this instanceof ClientPlayerEntity) || !ClientState.orbiting()) return;
        ClientState.freeYaw += (float) dx * 0.15f;
        float base = ((Entity) (Object) this).getPitch();          // keep the camera's total pitch inside -89..89
        ClientState.freePitch = Math.max(-89f - base, Math.min(89f - base, ClientState.freePitch + (float) dy * 0.15f));
        ci.cancel();
    }
}
