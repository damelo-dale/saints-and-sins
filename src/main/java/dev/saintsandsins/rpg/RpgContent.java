package dev.saintsandsins.rpg;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import dev.saintsandsins.SaintsAndSins;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.minecraft.component.ComponentType;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.AttributeModifiersComponent;
import net.minecraft.component.type.UnbreakableComponent;
import net.minecraft.item.ItemStack;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.resource.Resource;
import net.minecraft.resource.ResourceManager;
import net.minecraft.resource.ResourceType;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import java.io.Reader;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Items, abilities and vendors from data packs: corinthio/items/*.json, corinthio/abilities/*.json, and the
 * "vendor" lists in corinthio/npcs/*.json. A Corinthio item is a vanilla item (its look) carrying the
 * {@link #ITEM_ID} component; everything else about it comes from its {@link ItemDef}.
 */
public final class RpgContent {
    private RpgContent() {}

    public static final ComponentType<String> ITEM_ID = Registry.register(Registries.DATA_COMPONENT_TYPE, SaintsAndSins.id("item"),
            ComponentType.<String>builder().codec(Codec.STRING).packetCodec(PacketCodecs.STRING).build());
    public static final ComponentType<Boolean> SOULBOUND = Registry.register(Registries.DATA_COMPONENT_TYPE, SaintsAndSins.id("soulbound"),
            ComponentType.<Boolean>builder().codec(Codec.BOOL).packetCodec(PacketCodecs.BOOL).build());

    /** Durability left on a piece of gear; absent means undamaged (see {@link ItemDef#maxDurability()}). */
    public static final ComponentType<Integer> DURABILITY = Registry.register(Registries.DATA_COMPONENT_TYPE, SaintsAndSins.id("durability"),
            ComponentType.<Integer>builder().codec(Codec.INT).packetCodec(PacketCodecs.VAR_INT).build());

    public static volatile Map<String, ItemDef> ITEMS = Map.of();
    public static volatile Map<String, AbilityDef> ABILITIES = Map.of();
    public static volatile Map<String, List<String>> VENDORS = Map.of();
    /** The raw JSON sent to clients so they can draw tooltips and spellbooks. */
    public static volatile JsonObject CLIENT_DEFS = new JsonObject();

    public static void init() {
        ResourceManagerHelper.get(ResourceType.SERVER_DATA).registerReloadListener(new SimpleSynchronousResourceReloadListener() {
            @Override public Identifier getFabricId() { return SaintsAndSins.id("rpg_content"); }
            @Override public void reload(ResourceManager m) { load(m); }
        });
    }

    static void load(ResourceManager m) {
        Map<String, ItemDef> items = new LinkedHashMap<>();
        Map<String, AbilityDef> abilities = new LinkedHashMap<>();
        Map<String, List<String>> vendors = new LinkedHashMap<>();
        JsonArray itemJson = new JsonArray(), abilityJson = new JsonArray();
        // clients get the items as written and expand the "of the Ox" variants themselves, to keep the packet small
        for (JsonObject raw : read(m, "corinthio/items")) {
            itemJson.add(raw);
            for (JsonObject o : ItemDef.expand(raw)) { ItemDef d = ItemDef.parse(o); items.put(d.id(), d); }
        }
        Map<String, ItemDef.SetDef> sets = new LinkedHashMap<>();
        JsonArray setJson = new JsonArray();
        for (JsonObject o : read(m, "corinthio/item_sets")) { ItemDef.SetDef s = ItemDef.SetDef.parse(o, items); sets.put(s.id(), s); setJson.add(o); }
        ItemDef.SETS = Map.copyOf(sets);
        List<JsonObject> talentFiles = read(m, "corinthio/talents");
        Talents.load(talentFiles);
        JsonArray talentJson = new JsonArray();
        talentFiles.forEach(talentJson::add);
        for (JsonObject o : read(m, "corinthio/abilities")) { AbilityDef d = AbilityDef.parse(o); abilities.put(d.id(), d); }
        abilities.values().forEach(d -> abilityJson.add(d.json()));
        for (JsonObject o : read(m, "corinthio/npcs")) {
            if (!o.has("vendor") || !o.has("id")) continue;
            List<String> l = new ArrayList<>();
            for (JsonElement e : o.getAsJsonArray("vendor")) l.add(e.getAsString());
            vendors.put(o.get("id").getAsString(), List.copyOf(l));
        }
        List<JsonObject> rec = new ArrayList<>(), gat = new ArrayList<>();
        for (JsonObject o : read(m, "corinthio/professions")) (o.has("product") ? rec : gat).add(o);
        dev.saintsandsins.prof.Professions.load(rec, gat);
        Wilds.load(read(m, "corinthio/mobs"));
        Instances.load(read(m, "corinthio/instances"));
        ITEMS = Map.copyOf(items);
        ABILITIES = java.util.Collections.unmodifiableMap(abilities);
        VENDORS = Map.copyOf(vendors);
        JsonObject defs = new JsonObject();
        defs.add("items", itemJson);
        defs.add("abilities", abilityJson);
        defs.add("sets", setJson);
        defs.add("talents", talentJson);
        CLIENT_DEFS = defs;
        SaintsAndSins.LOG.info("Corinthio RPG content: {} items, {} sets, {} abilities, {} vendors", items.size(), sets.size(), abilities.size(), vendors.size());
    }

    public static List<JsonObject> read(ResourceManager m, String dir) {
        List<JsonObject> out = new ArrayList<>();
        for (Map.Entry<Identifier, Resource> e : new TreeMap<>(m.findResources(dir, i -> i.getPath().endsWith(".json"))).entrySet()) {
            try (Reader r = e.getValue().getReader()) {
                JsonElement root = JsonParser.parseReader(r);
                if (root.isJsonArray()) root.getAsJsonArray().forEach(x -> out.add(x.getAsJsonObject()));
                else out.add(root.getAsJsonObject());
            } catch (Exception ex) {
                SaintsAndSins.LOG.error("Bad Corinthio file {}: {}", e.getKey(), ex.toString());
            }
        }
        return out;
    }

    // ------------------------------------------------------------------ stacks

    public static ItemDef def(ItemStack s) {
        if (s == null || s.isEmpty()) return null;
        String id = s.get(ITEM_ID);
        return id == null ? null : ITEMS.get(id);
    }

    public static boolean soulbound(ItemStack s) { return Boolean.TRUE.equals(s.get(SOULBOUND)); }

    /** A new stack of a Corinthio item, or EMPTY if there is no such item. */
    public static ItemStack create(String id, int count) {
        ItemDef d = ITEMS.get(id);
        if (d == null) return ItemStack.EMPTY;
        var base = Registries.ITEM.get(Identifier.of(d.base()));
        ItemStack s = new ItemStack(base, 1);
        s.set(ITEM_ID, d.id());
        s.set(DataComponentTypes.ITEM_NAME, Text.literal(d.name()).withColor(d.quality().color & 0xFFFFFF));
        // the item's own stats replace the base item's: no vanilla damage, armour or durability
        s.set(DataComponentTypes.ATTRIBUTE_MODIFIERS, new AttributeModifiersComponent(List.of(), false));
        s.set(DataComponentTypes.HIDE_ADDITIONAL_TOOLTIP, net.minecraft.util.Unit.INSTANCE);
        s.remove(DataComponentTypes.FOOD);
        s.remove(DataComponentTypes.TOOL);   // no vanilla mining speed or harvest tiers from a weapon's base
        if (s.contains(DataComponentTypes.MAX_DAMAGE)) s.set(DataComponentTypes.UNBREAKABLE, new UnbreakableComponent(false));
        else if (d.stack() > 1) s.set(DataComponentTypes.MAX_STACK_SIZE, Math.min(99, d.stack()));
        else s.set(DataComponentTypes.MAX_STACK_SIZE, 1);
        if (d.json().has("dye")) s.set(DataComponentTypes.DYED_COLOR, new net.minecraft.component.type.DyedColorComponent(d.json().get("dye").getAsInt(), false));
        if (d.quality().ordinal() >= Quality.EPIC.ordinal()) s.set(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, true);
        if (d.bind().equals("pickup")) s.set(SOULBOUND, true);
        s.setCount(Math.min(count, s.getMaxCount()));
        return s;
    }
}
