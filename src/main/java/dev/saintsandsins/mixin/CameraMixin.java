package dev.saintsandsins.mixin;

import dev.saintsandsins.client.ClientState;
import net.minecraft.client.render.Camera;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.BlockView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * WoW-style chase camera in Corinthio worlds:
 * <ul>
 *   <li>It pivots on a point above the character's head, so the character sits below the middle of the screen.</li>
 *   <li>It sits further back (mouse wheel zooms 0-30 blocks) and can be orbited with a left-drag.</li>
 *   <li>When something comes between it and the character it jumps in at once (never looking through walls),
 *       then glides back out to the chosen distance once the way is clear, instead of snapping.</li>
 * </ul>
 */
@Mixin(Camera.class)
public abstract class CameraMixin {
    @Shadow protected abstract void setRotation(float yaw, float pitch);
    @Shadow protected abstract void setPos(Vec3d pos);
    @Shadow public abstract Vec3d getPos();
    @Shadow public abstract float getYaw();
    @Shadow public abstract float getPitch();

    @Unique private static final double PIVOT_RAISE = 0.55;
    /** Blocks per second the camera glides back out after an obstruction clears. */
    @Unique private static final float RECOVER_SPEED = 10f;
    @Unique private static float shownDistance = -1;
    @Unique private static long lastClip;

    @ModifyArg(method = "update", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/Camera;clipToSpace(F)F"))
    private float saintsandsins$zoom(float distance) {
        return ClientState.active ? distance * Math.max(ClientState.zoom, 1f) / 4f : distance;
    }

    // before clipToSpace, so wall collision is tested from the raised, orbited pivot
    @Inject(method = "update", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/Camera;clipToSpace(F)F"))
    private void saintsandsins$orbitAndPivot(BlockView area, Entity focused, boolean thirdPerson, boolean inverseView, float tickDelta, CallbackInfo ci) {
        if (!ClientState.active || !thirdPerson || inverseView) return;
        if (ClientState.freeYaw != 0 || ClientState.freePitch != 0)
            setRotation(getYaw() + ClientState.freeYaw, MathHelper.clamp(getPitch() + ClientState.freePitch, -89.9f, 89.9f));
        Vec3d raised = getPos().add(0, PIVOT_RAISE, 0);
        BlockPos bp = BlockPos.ofFloored(raised);
        if (area.getBlockState(bp).getCollisionShape(area, bp).isEmpty()) setPos(raised);
    }

    @Inject(method = "update", at = @At("TAIL"))
    private void saintsandsins$cinematic(BlockView area, Entity focused, boolean thirdPerson, boolean inverseView, float tickDelta, CallbackInfo ci) {
        Vec3d p = dev.saintsandsins.client.Cine.cameraPos();
        if (p == null) return;
        setRotation(dev.saintsandsins.client.Cine.cameraYaw(), dev.saintsandsins.client.Cine.cameraPitch());
        setPos(p);
    }

    @Inject(method = "clipToSpace", at = @At("RETURN"), cancellable = true)
    private void saintsandsins$smoothCollision(float wanted, CallbackInfoReturnable<Float> cir) {
        if (!ClientState.active) return;
        float clear = cir.getReturnValueF();
        long now = System.nanoTime();
        float dt = (now - lastClip) / 1e9f;
        lastClip = now;
        if (shownDistance < 0 || dt > 0.5f || clear <= shownDistance) shownDistance = clear;      // in at once
        else shownDistance = Math.min(clear, shownDistance + Math.max(RECOVER_SPEED, (clear - shownDistance) * 3f) * dt);
        cir.setReturnValue(shownDistance);
    }
}
