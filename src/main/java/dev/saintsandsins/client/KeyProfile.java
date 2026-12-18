package dev.saintsandsins.client;

import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.GameOptions;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * WoW's default keys for the vanilla actions, applied only while you are in a Corinthio world. Your own
 * Minecraft keybinds are put back when you leave, and are what gets saved to options.txt.
 *
 * <pre>
 *  W / S        forward / back (backpedal is slower)      A / D   turn (strafe while holding right mouse)
 *  Q / E        strafe                                    Space   jump
 *  X            sit / crouch                              Num Lock  autorun     Numpad /  walk / run
 *  Tab          target nearest enemy                      Esc     clear target, then game menu
 *  B / C / P    bags / character / spellbook              L       quest log
 *  Enter        chat                                      Y       achievements (advancements)
 *  O            social (player list, hold)                1-0 - =  action bar (12 buttons)
 * </pre>
 */
public final class KeyProfile {
    private KeyProfile() {}

    private static final Map<KeyBinding, InputUtil.Key> saved = new LinkedHashMap<>();
    private static boolean applied;

    private static Map<KeyBinding, InputUtil.Key> wow(GameOptions o) {
        Map<KeyBinding, InputUtil.Key> m = new LinkedHashMap<>();
        m.put(o.inventoryKey, InputUtil.UNKNOWN_KEY);   // B opens the Corinthio bags instead
        m.put(o.dropKey, InputUtil.UNKNOWN_KEY);         // items are destroyed from the bags
        m.put(o.swapHandsKey, InputUtil.UNKNOWN_KEY);
        m.put(o.pickItemKey, InputUtil.UNKNOWN_KEY);
        m.put(o.playerListKey, key(GLFW.GLFW_KEY_O));
        m.put(o.advancementsKey, key(GLFW.GLFW_KEY_Y));
        m.put(o.chatKey, key(GLFW.GLFW_KEY_ENTER));
        m.put(o.sneakKey, key(GLFW.GLFW_KEY_X));
        m.put(o.sprintKey, InputUtil.UNKNOWN_KEY);
        m.put(o.saveToolbarActivatorKey, InputUtil.UNKNOWN_KEY);
        m.put(o.loadToolbarActivatorKey, InputUtil.UNKNOWN_KEY);
        m.put(o.forwardKey, key(GLFW.GLFW_KEY_W));
        m.put(o.backKey, key(GLFW.GLFW_KEY_S));
        m.put(o.leftKey, key(GLFW.GLFW_KEY_A));
        m.put(o.rightKey, key(GLFW.GLFW_KEY_D));
        m.put(o.jumpKey, key(GLFW.GLFW_KEY_SPACE));
        for (int i = 0; i < 9; i++) m.put(o.hotbarKeys[i], InputUtil.UNKNOWN_KEY);   // 1..= are the action bar
        return m;
    }

    private static InputUtil.Key key(int code) { return InputUtil.Type.KEYSYM.createFromCode(code); }

    public static void apply() {
        if (applied) return;
        GameOptions o = MinecraftClient.getInstance().options;
        wow(o).forEach((kb, k) -> {
            saved.put(kb, KeyBindingHelper.getBoundKeyOf(kb));
            kb.setBoundKey(k);
        });
        applied = true;
        KeyBinding.updateKeysByCode();
    }

    public static void restore() {
        if (!applied) return;
        saved.forEach(KeyBinding::setBoundKey);
        saved.clear();
        applied = false;
        KeyBinding.updateKeysByCode();
    }

    /** options.txt must only ever hold the player's own keys: swap them back while saving. */
    private static boolean suspended;
    public static void beforeSave() { if (applied) { suspended = true; restore(); } }
    public static void afterSave() { if (suspended) { suspended = false; apply(); } }
}
