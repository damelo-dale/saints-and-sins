package dev.saintsandsins.client;

import dev.saintsandsins.Net;
import dev.saintsandsins.SaintsAndSins;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;

public final class ClientMod implements ClientModInitializer {
    public static KeyBinding journal, character, strafeLeft, strafeRight, autorun, walk, targetNearest, bags, spellbook, talents, professions;
    /** Action Button 1..12 (1..9, 0, -, =), Bottom Left and Bottom Right Bar buttons (unbound), and paging, as in the classic game. */
    public static final KeyBinding[] actionButton = new KeyBinding[12], bottomLeft = new KeyBinding[12], bottomRight = new KeyBinding[12];
    public static KeyBinding nextPage, prevPage;

    @Override
    public void onInitializeClient() {
        EntityRendererRegistry.register(SaintsAndSins.NPC, NpcRenderer::new);
        Music.init();
        journal = key("journal", GLFW.GLFW_KEY_L);
        character = key("character", GLFW.GLFW_KEY_C);
        strafeLeft = key("strafe_left", GLFW.GLFW_KEY_Q);
        strafeRight = key("strafe_right", GLFW.GLFW_KEY_E);
        autorun = key("autorun", GLFW.GLFW_KEY_NUM_LOCK);
        walk = key("walk", GLFW.GLFW_KEY_KP_DIVIDE);
        targetNearest = key("target_nearest", GLFW.GLFW_KEY_TAB);
        bags = key("bags", GLFW.GLFW_KEY_B);
        spellbook = key("spellbook", GLFW.GLFW_KEY_P);
        professions = key("professions", GLFW.GLFW_KEY_K);
        talents = key("talents", GLFW.GLFW_KEY_N);
        int[] keys = {GLFW.GLFW_KEY_1, GLFW.GLFW_KEY_2, GLFW.GLFW_KEY_3, GLFW.GLFW_KEY_4, GLFW.GLFW_KEY_5, GLFW.GLFW_KEY_6, GLFW.GLFW_KEY_7,
                GLFW.GLFW_KEY_8, GLFW.GLFW_KEY_9, GLFW.GLFW_KEY_0, GLFW.GLFW_KEY_MINUS, GLFW.GLFW_KEY_EQUAL};
        for (int i = 0; i < 12; i++) actionButton[i] = bar("action_button_" + (i + 1), keys[i]);
        for (int i = 0; i < 12; i++) bottomLeft[i] = bar("bottom_left_" + (i + 1), GLFW.GLFW_KEY_UNKNOWN);
        for (int i = 0; i < 12; i++) bottomRight[i] = bar("bottom_right_" + (i + 1), GLFW.GLFW_KEY_UNKNOWN);
        nextPage = bar("next_page", GLFW.GLFW_KEY_UNKNOWN);
        prevPage = bar("prev_page", GLFW.GLFW_KEY_UNKNOWN);
        ClientPlayNetworking.registerGlobalReceiver(Net.Ui.ID, (p, ctx) -> ctx.client().execute(() -> ClientState.onUi(p.kind(), p.json())));
        ClientPlayConnectionEvents.DISCONNECT.register((h, c) -> c.execute(ClientState::reset));
        ClientTickEvents.END_CLIENT_TICK.register(ClientState::tick);
        HudRenderCallback.EVENT.register(Hud::render);
        net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents.END.register(Hud::captureCamera);
        net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents.AFTER_TRANSLUCENT.register(Ghosts::render);
    }

    private static KeyBinding bar(String name, int code) {
        return KeyBindingHelper.registerKeyBinding(new KeyBinding("key.saintsandsins." + name, InputUtil.Type.KEYSYM, code, "category.saintsandsins.actionbar"));
    }

    private static KeyBinding key(String name, int code) {
        return KeyBindingHelper.registerKeyBinding(new KeyBinding("key.saintsandsins." + name, InputUtil.Type.KEYSYM, code, "category.saintsandsins"));
    }
}
