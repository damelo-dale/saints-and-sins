package dev.saintsandsins.mixin;

import dev.saintsandsins.client.ClientState;
import dev.saintsandsins.client.Controls;
import dev.saintsandsins.client.RpgClient;
import net.minecraft.client.Keyboard;
import net.minecraft.client.MinecraftClient;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Esc clears your target first; 1..0, - and = press the action bar buttons. */
@Mixin(Keyboard.class)
public abstract class KeyboardMixin {
    @Inject(method = "onKey", at = @At("HEAD"), cancellable = true)
    private void saintsandsins$keys(long window, int key, int scancode, int action, int mods, CallbackInfo ci) {
        MinecraftClient c = MinecraftClient.getInstance();
        if (!ClientState.active || c.currentScreen != null || action != GLFW.GLFW_PRESS) return;
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            if (RpgClient.rpg.has("cast") && RpgClient.ticksLeft(RpgClient.rpg.getAsJsonObject("cast"), "l") > 0) {
                ClientState.send("stop_cast", "", "", -1);
                ci.cancel();
            } else if (ClientState.targetId != -1) {
                ClientState.targetId = -1;
                Controls.autoAttack = false;
                ci.cancel();
            }
            return;
        }
        if ((mods & GLFW.GLFW_MOD_CONTROL) != 0) return;
        if (RpgClient.pageKey(key, scancode, mods)) { ci.cancel(); return; }
        int bar = RpgClient.barIndex(key, scancode);
        if (bar < 0) return;
        if ((mods & GLFW.GLFW_MOD_ALT) != 0) RpgClient.barPressSelf(bar); else RpgClient.barPress(bar);
        ci.cancel();
    }
}
