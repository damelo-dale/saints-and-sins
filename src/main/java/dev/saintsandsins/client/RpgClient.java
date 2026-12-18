package dev.saintsandsins.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import dev.saintsandsins.rpg.AbilityDef;
import dev.saintsandsins.rpg.Calling;
import dev.saintsandsins.rpg.EquipSlot;
import dev.saintsandsins.rpg.ItemDef;
import dev.saintsandsins.rpg.RpgContent;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The client's copy of the character: item and ability definitions, and the server's latest "rpg" update. */
public final class RpgClient {
    private RpgClient() {}

    public static Map<String, ItemDef> items = Map.of();
    public static Map<String, AbilityDef> abilities = Map.of();
    public static JsonObject rpg = new JsonObject();
    private static long rpgAt;                      // when the last update arrived (ms)
    public static final EnumMap<EquipSlot, ItemStack> gear = new EnumMap<>(EquipSlot.class);

    /** A message in red at the top of the screen ("Out of range."). */
    public record Msg(String text, long at) {}
    public static final List<Msg> errors = new ArrayList<>();
    /** Floating combat text. */
    public record Fct(int entity, String text, int color, boolean crit, long at, float jitter) {}
    public static final List<Fct> fct = new ArrayList<>();
    public static long levelUpAt;
    public static int levelUpTo;
    private static int sentTarget = -2;

    static void reset() {
        PartyHud.reset();
        rpg = new JsonObject();
        gear.clear();
        errors.clear();
        fct.clear();
        sentTarget = -2;
    }

    static void onUi(String kind, JsonObject o) {
        MinecraftClient c = MinecraftClient.getInstance();
        switch (kind) {
            case "defs" -> {
                Map<String, ItemDef> it = new LinkedHashMap<>();
                for (JsonElement e : o.getAsJsonArray("items")) for (JsonObject x : ItemDef.expand(e.getAsJsonObject())) { ItemDef d = ItemDef.parse(x); it.put(d.id(), d); }
                Map<String, AbilityDef> ab = new LinkedHashMap<>();
                for (JsonElement e : o.getAsJsonArray("abilities")) { AbilityDef d = AbilityDef.parse(e.getAsJsonObject()); ab.put(d.id(), d); }
                items = it; abilities = ab;
                Map<String, ItemDef.SetDef> sets = new LinkedHashMap<>();
                if (o.has("sets")) for (JsonElement e : o.getAsJsonArray("sets")) { ItemDef.SetDef s = ItemDef.SetDef.parse(e.getAsJsonObject(), it); sets.put(s.id(), s); }
                ItemDef.SETS = sets;
                List<JsonObject> tf = new ArrayList<>();
                if (o.has("talents")) for (JsonElement e : o.getAsJsonArray("talents")) tf.add(e.getAsJsonObject());
                dev.saintsandsins.rpg.Talents.load(tf);
                dev.saintsandsins.rpg.Bags.clientDefs = RpgClient::def;
                ItemDef.EQUIPPED = id -> { for (EquipSlot sl : EquipSlot.values()) if (id.equals(gear(sl).get(RpgContent.ITEM_ID))) return true; return false; };
            }
            case "roll", "roll_end", "invite" -> PartyHud.onUi(kind, o);
            case "rpg" -> {
                rpg = o; rpgAt = System.currentTimeMillis();
                gear.clear();
                if (c.world != null && o.has("gear")) {
                    var ops = c.world.getRegistryManager().getOps(JsonOps.INSTANCE);
                    for (var e : o.getAsJsonObject("gear").entrySet()) {
                        EquipSlot slot = EquipSlot.byName(e.getKey());
                        if (slot != null) ItemStack.CODEC.parse(ops, e.getValue()).result().ifPresent(s -> gear.put(slot, s));
                    }
                }
            }
            case "err" -> {
                errors.add(new Msg(ClientState.str(o, "t"), System.currentTimeMillis()));
                while (errors.size() > 3) errors.remove(0);
            }
            case "fct" -> {
                fct.add(new Fct(o.get("e").getAsInt(), ClientState.str(o, "t"), o.get("c").getAsInt(), o.get("crit").getAsBoolean(),
                        System.currentTimeMillis(), (float) (Math.random() * 30 - 15)));
                while (fct.size() > 40) fct.remove(0);
            }
            case "levelup" -> { levelUpAt = System.currentTimeMillis(); levelUpTo = o.get("lv").getAsInt(); }
            case "calling" -> c.setScreen(new CallingScreen());
            case "vendor" -> WindowsScreen.openVendor(o);
            case "bank" -> ServiceScreen.show(ServiceScreen.Mode.BANK, o);
            case "mail" -> ServiceScreen.show(ServiceScreen.Mode.MAIL, o);
            case "auction" -> ServiceScreen.show(ServiceScreen.Mode.AUCTION, o);
            case "flights" -> ServiceScreen.show(ServiceScreen.Mode.FLIGHTS, o);
            case "trainer" -> ServiceScreen.show(ServiceScreen.Mode.TRAINER, o);
            case "ptrain" -> ServiceScreen.show(ServiceScreen.Mode.PTRAIN, o);
            case "craft" -> ServiceScreen.show(ServiceScreen.Mode.CRAFT, o);
            default -> {}
        }
    }

    // ------------------------------------------------------------------ reading the update

    public static int level() { return rpg.has("lv") ? rpg.get("lv").getAsInt() : 1; }
    public static Calling calling() { return Calling.byId(ClientState.str(rpg, "cl")); }
    public static dev.saintsandsins.rpg.Race race() { return dev.saintsandsins.rpg.Race.byId(ClientState.str(rpg, "race")); }
    public static long money() { return rpg.has("money") ? rpg.get("money").getAsLong() : 0; }
    public static JsonObject stats() { return rpg.has("st") ? rpg.getAsJsonObject("st") : new JsonObject(); }
    public static boolean inCombat() { return rpg.has("combat") && rpg.get("combat").getAsBoolean(); }

    /** Ticks since the update arrived, so timers keep counting down between updates. */
    private static double elapsedTicks() { return (System.currentTimeMillis() - rpgAt) / 50.0; }

    public static double ticksLeft(JsonObject o, String key) {
        if (o == null || !o.has(key)) return 0;
        return Math.max(0, o.get(key).getAsDouble() - elapsedTicks());
    }

    public static double cooldownLeft(String abilityId) {
        JsonObject cds = rpg.has("cds") ? rpg.getAsJsonObject("cds") : null;
        return ticksLeft(cds, abilityId);
    }

    public static double gcdLeft() { return ticksLeft(rpg, "gcd"); }

    public static String bar(int i) {
        if (!rpg.has("bar")) return "";
        JsonArray b = rpg.getAsJsonArray("bar");
        return i < b.size() ? b.get(i).getAsString() : "";
    }

    /** The local player's talent ranks. */
    public static Map<String, Integer> talents() {
        Map<String, Integer> m = new java.util.HashMap<>();
        if (rpg.has("tal")) for (var e : rpg.getAsJsonObject("tal").entrySet()) m.put(e.getKey(), e.getValue().getAsInt());
        return m;
    }

    /** Ability ranks bought from trainers. */
    public static Map<String, Integer> trained() {
        Map<String, Integer> m = new java.util.HashMap<>();
        if (rpg.has("trn")) for (var e : rpg.getAsJsonObject("trn").entrySet()) m.put(e.getKey(), e.getValue().getAsInt());
        return m;
    }

    public static ItemStack gear(EquipSlot slot) {
        MinecraftClient c = MinecraftClient.getInstance();
        if (c.player == null) return ItemStack.EMPTY;
        var inv = c.player.getInventory();
        if (slot == EquipSlot.MAIN_HAND) return inv.main.get(0);
        if (slot == EquipSlot.OFF_HAND) return inv.offHand.get(0);
        if (slot.vanilla != null) return inv.armor.get(slot.vanilla.getEntitySlotId());
        return gear.getOrDefault(slot, ItemStack.EMPTY);
    }

    public static ItemDef def(ItemStack s) {
        if (s == null || s.isEmpty()) return null;
        String id = s.get(RpgContent.ITEM_ID);
        return id == null ? null : items.get(id);
    }

    /** The stack to draw for an action-bar entry. */
    public static ItemStack icon(String entry) {
        if (entry.startsWith("a:")) {
            AbilityDef a = abilities.get(entry.substring(2));
            return a == null ? ItemStack.EMPTY : stackOf(a.icon());
        }
        if (entry.startsWith("i:")) {
            ItemDef d = items.get(entry.substring(2));
            return d == null ? ItemStack.EMPTY : stackOf(d.base());
        }
        if (entry.startsWith("v:")) return stackOf(entry.substring(2));
        return ItemStack.EMPTY;
    }

    public static ItemStack stackOf(String id) {
        Identifier i = Identifier.tryParse(id);
        return i == null || !Registries.ITEM.containsId(i) ? ItemStack.EMPTY : new ItemStack(Registries.ITEM.get(i));
    }

    /** How many of an action-bar item are in the bags (-1 for abilities). */
    public static int count(String entry) {
        MinecraftClient c = MinecraftClient.getInstance();
        if (c.player == null || entry.startsWith("a:") || entry.isEmpty()) return -1;
        int n = 0;
        for (int i : dev.saintsandsins.rpg.Bags.order(c.player)) {
            ItemStack s = dev.saintsandsins.rpg.Bags.get(c.player, i);
            if (s.isEmpty()) continue;
            String id = s.get(RpgContent.ITEM_ID);
            if (entry.startsWith("i:") ? entry.substring(2).equals(id) : id == null && Registries.ITEM.getId(s.getItem()).toString().equals(entry.substring(2))) n += s.getCount();
        }
        return n;
    }

    // ------------------------------------------------------------------ actions

    /** An action button was pressed (key 1..= or a click). */
    public static void barPress(int i) {
        MinecraftClient c = MinecraftClient.getInstance();
        String e = bar(i);
        if (e.isEmpty()) return;
        if (e.equals("a:attack")) {   // Attack toggles auto-attack on the target, as in the classic game
            if (ClientState.targetId != -1) Controls.autoAttack = !Controls.autoAttack;
            else errors.add(new Msg("You have no target.", System.currentTimeMillis()));
            return;
        }
        String hit = "";
        if (c.crosshairTarget instanceof BlockHitResult bh && bh.getType() == HitResult.Type.BLOCK) {
            var p = bh.getBlockPos(); var v = bh.getPos();
            hit = p.getX() + "," + p.getY() + "," + p.getZ() + "," + bh.getSide().getId() + "," + v.x + "," + v.y + "," + v.z;
        }
        ClientState.send("bar_press", Integer.toString(i), hit, ClientState.targetId);
    }

    /** The main bar's page (0-5), as in the classic game: Shift+1..6 or Shift+wheel turns it. */
    public static int page;

    public static boolean stealthed() { return rpg.has("stealthed") && rpg.get("stealthed").getAsBoolean(); }

    /** The action slot under main-bar button i: the stealth bar replaces page 1 while you are stealthed. */
    public static int mainSlot(int i) {
        if (page == 0 && stealthed()) return dev.saintsandsins.rpg.RpgData.STEALTH_BAR + i;
        return page * 12 + i;
    }

    public static void turnPage(int d) { page = Math.floorMod(page + d, dev.saintsandsins.rpg.RpgData.PAGES); }

    /** The action slot a key presses (its bound Action Button, Bottom Left or Bottom Right button), or -1. */
    public static int barIndex(int key, int scan) {
        for (int i = 0; i < 12; i++) {
            if (dev.saintsandsins.client.ClientMod.actionButton[i].matchesKey(key, scan)) return mainSlot(i);
            if (dev.saintsandsins.client.ClientMod.bottomLeft[i].matchesKey(key, scan)) return 60 + i;
            if (dev.saintsandsins.client.ClientMod.bottomRight[i].matchesKey(key, scan)) return 48 + i;
        }
        return -1;
    }

    /** Shift + 1..6 picks a bar page, and the Next/Previous Action Bar keys turn it. Returns true if the key did. */
    public static boolean pageKey(int key, int scan, int mods) {
        if ((mods & org.lwjgl.glfw.GLFW.GLFW_MOD_SHIFT) != 0 && key >= org.lwjgl.glfw.GLFW.GLFW_KEY_1 && key <= org.lwjgl.glfw.GLFW.GLFW_KEY_6) { page = key - org.lwjgl.glfw.GLFW.GLFW_KEY_1; return true; }
        if (dev.saintsandsins.client.ClientMod.nextPage.matchesKey(key, scan)) { turnPage(1); return true; }
        if (dev.saintsandsins.client.ClientMod.prevPage.matchesKey(key, scan)) { turnPage(-1); return true; }
        return false;
    }

    /** Alt + key casts a helpful ability on yourself without losing your target. */
    public static void barPressSelf(int i) {
        if (bar(i).isEmpty()) return;
        ClientState.send("bar_press_self", Integer.toString(i), "", -1);
    }

    /** Keeps the server told which entity you have targeted. */
    static void tick(MinecraftClient c) {
        if (ClientState.targetId != sentTarget) {
            sentTarget = ClientState.targetId;
            ClientState.send("target", "", "", sentTarget);
        }
        if (c.player != null && c.player.getInventory().selectedSlot != 0) c.player.getInventory().selectedSlot = 0;
        long now = System.currentTimeMillis();
        errors.removeIf(m -> now - m.at() > 3000);
        fct.removeIf(f -> now - f.at() > 1400);
    }

    /** Whether an enemy ability's target is out of range (for the red tint on its button). */
    public static boolean outOfRange(AbilityDef a) {
        MinecraftClient c = MinecraftClient.getInstance();
        if (!a.target().equals("enemy") || a.range() <= 0 || c.player == null || ClientState.targetId == -1) return false;
        Entity t = c.world.getEntityById(ClientState.targetId);
        if (t == null) return true;
        double r = a.range() + t.getWidth() / 2 + 0.5;
        return c.player.squaredDistanceTo(t) > r * r;
    }

    public static double resource() {
        return rpg.has("res") ? rpg.getAsJsonObject("res").get("v").getAsDouble() : 0;
    }
}
