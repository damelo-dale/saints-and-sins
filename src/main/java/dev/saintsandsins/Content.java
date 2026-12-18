package dev.saintsandsins;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.minecraft.resource.Resource;
import net.minecraft.resource.ResourceManager;
import net.minecraft.resource.ResourceType;
import net.minecraft.util.Identifier;

import java.io.Reader;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * NPCs and quests, loaded from data packs: data/&lt;namespace&gt;/corinthio/npcs/*.json and corinthio/quests/*.json.
 * What they say comes from the editable dialogue folder (see {@link Dialogue}). Reloads with /reload.
 */
public final class Content {
    private Content() {}

    /** role/town/calling (town staff: innkeeper, banker, auctioneer, flightmaster, armorer, weaponsmith, general, trainer) live in {@code json}. */
    public record Npc(String id, String name, String title, Faction faction, String skin, int[] hub, String at, String greeting, JsonObject json) {
        public String role() { return json.has("role") ? json.get("role").getAsString() : ""; }
        public String town() { return json.has("town") ? json.get("town").getAsString() : ""; }
    }

    /**
     * type: kill (target = entity ids joined by |), collect (target = item id, or corinthio:&lt;item&gt;), talk (target = npc id),
     * explore (target = "lat,lon", reached within radius blocks).
     * from/chance: a collect objective whose item drops from these mobs while the quest needs it.
     * spawn: a kill objective whose named mobs appear when the player comes near; only those count.
     * use: use the quest item {@code item} (handed over on accept) at a place (target = "lat,lon" or "xz:x,z", within radius)
     *      or on a living mob (target = entity ids joined by |, within radius blocks).
     * escort: spawn is the one escorted (entity "corinthio:npc" for a person, with a skin); it walks from spawn.at to target,
     *      and waves ambush it on the way. If it dies, the escort starts over.
     * defend: stand within radius of target for count seconds while waves attack every {@code every} seconds. Leaving starts it over.
     * progress: a bar to 100. Each kill of a mob named in parts adds that part's value (within radius of target, if a target is given).
     */
    public record Objective(String type, String target, int count, String label, String from, double chance, int radius, Spawn spawn,
                            String item, List<Part> parts, List<Spawn> waves, int every) {}

    /** One way to fill a progress bar: a kill of any of these mobs adds this much. */
    public record Part(String target, int value) {}

    /** Named quest mobs: entity type, name, where ("lat,lon"), level, max health (0 = by level), size, an item worn on the head (also keeps undead from burning by day), extra entity NBT such as {variant:"minecraft:black"}, how many (waves), and a skin (escorted people). */
    public record Spawn(String entity, String name, String at, int level, float health, float scale, String head, String nbt, int count, String skin) {}

    public record ItemReward(Identifier item, int count) {}

    public record Quest(String id, String title, String giver, String turnIn, Faction faction,
                        List<String> requires, List<String> excludes,
                        String text, String progress, String complete,
                        List<Objective> objectives, int xp, List<ItemReward> items, Map<Faction, Integer> rep, int minLevel,
                        List<String> choice, Extra extra) {
        public String repeat() { return extra.repeat(); }
        public boolean breadcrumb() { return extra.breadcrumb(); }
        /** The title with (Daily) or (Weekly) after it. */
        public String shownTitle() { return repeat() == null ? title : title + (repeat().equals("weekly") ? " (Weekly)" : " (Daily)"); }
    }

    /**
     * repeat: "daily" or "weekly", or null. breadcrumb: a quest that only sends you on to its turn-in NPC; it goes away once
     * you have started any of that NPC's own quests. starter: a Corinthio item that starts the quest when used; it drops from
     * starterFrom mobs at starterChance while the quest is open to you.
     */
    public record Extra(String repeat, boolean breadcrumb, String starter, String starterFrom, double starterChance) {}

    public static volatile Map<String, Npc> NPCS = Map.of();
    public static volatile Map<String, Quest> QUESTS = Map.of();

    static void init() {
        ResourceManagerHelper.get(ResourceType.SERVER_DATA).registerReloadListener(new SimpleSynchronousResourceReloadListener() {
            @Override public Identifier getFabricId() { return SaintsAndSins.id("content"); }
            @Override public void reload(ResourceManager manager) { load(manager); }
        });
    }

    static void load(ResourceManager m) {
        Map<String, Npc> npcs = new LinkedHashMap<>();
        for (Map.Entry<Identifier, Resource> e : new TreeMap<>(m.findResources("corinthio/npcs", i -> i.getPath().endsWith(".json"))).entrySet()) {
            try (Reader r = e.getValue().getReader()) {
                JsonElement root = JsonParser.parseReader(r);
                List<JsonObject> list = new ArrayList<>();
                if (root.isJsonArray()) root.getAsJsonArray().forEach(x -> list.add(x.getAsJsonObject()));
                else list.add(root.getAsJsonObject());
                for (JsonObject o : list) {
                    int[] hub = null;
                    if (o.has("hub")) { JsonArray h = o.getAsJsonArray("hub"); hub = new int[]{h.get(0).getAsInt(), h.get(1).getAsInt()}; }
                    Npc n = new Npc(str(o, "id", fileId(e.getKey())), str(o, "name", "Stranger"), str(o, "title", ""),
                            Faction.byId(str(o, "faction", null)), str(o, "skin", "steve"), hub, str(o, "at", null), str(o, "greeting", "Well met, $N."), o);
                    npcs.put(n.id(), n);
                }
            } catch (Exception ex) {
                SaintsAndSins.LOG.error("Bad Corinthio NPC file {}: {}", e.getKey(), ex.toString());
            }
        }
        Map<String, Quest> quests = new LinkedHashMap<>();
        for (Map.Entry<Identifier, Resource> e : new TreeMap<>(m.findResources("corinthio/quests", i -> i.getPath().endsWith(".json"))).entrySet()) {
            try (Reader r = e.getValue().getReader()) {
                JsonElement root = JsonParser.parseReader(r);
                // a file may hold one quest or an array of them
                List<JsonObject> list = new ArrayList<>();
                if (root.isJsonArray()) root.getAsJsonArray().forEach(x -> list.add(x.getAsJsonObject()));
                else list.add(root.getAsJsonObject());
                for (JsonObject o : list) {
                    Quest q = parseQuest(o, fileId(e.getKey()));
                    quests.put(q.id(), q);
                }
            } catch (Exception ex) {
                SaintsAndSins.LOG.error("Bad Corinthio quest file {}: {}", e.getKey(), ex.toString());
            }
        }
        // the words themselves come from the editable dialogue folder
        Map<String, Map<String, String>> lines = Dialogue.load(m);
        npcs.replaceAll((id, n) -> {
            Map<String, String> d = lines.getOrDefault("npcs/" + id, Map.of());
            return new Npc(n.id(), n.name(), n.title(), n.faction(), n.skin(), n.hub(), n.at(), d.getOrDefault("greeting", n.greeting()), n.json());
        });
        quests.replaceAll((id, q) -> {
            Map<String, String> d = lines.getOrDefault("quests/" + id, Map.of());
            return new Quest(q.id(), q.title(), q.giver(), q.turnIn(), q.faction(), q.requires(), q.excludes(),
                    d.getOrDefault("offer", q.text()), d.getOrDefault("progress", q.progress()), d.getOrDefault("complete", q.complete()),
                    q.objectives(), q.xp(), q.items(), q.rep(), q.minLevel(), q.choice(), q.extra());
        });
        NPCS = Map.copyOf(npcs);
        QUESTS = java.util.Collections.unmodifiableMap(quests);
        SaintsAndSins.LOG.info("Corinthio content: {} NPCs, {} quests", npcs.size(), quests.size());
    }

    private static Quest parseQuest(JsonObject o, String fallbackId) {
        List<Objective> obj = new ArrayList<>();
        if (o.has("objectives")) for (JsonElement x : o.getAsJsonArray("objectives")) {
            JsonObject j = x.getAsJsonObject();
            Spawn sp = j.has("spawn") ? spawn(j.getAsJsonObject("spawn")) : null;
            List<Part> parts = new ArrayList<>();
            if (j.has("parts")) for (JsonElement pe : j.getAsJsonArray("parts")) {
                JsonObject pj = pe.getAsJsonObject();
                parts.add(new Part(str(pj, "target", ""), pj.has("value") ? pj.get("value").getAsInt() : 1));
            }
            List<Spawn> waves = new ArrayList<>();
            if (j.has("waves")) for (JsonElement we : j.getAsJsonArray("waves")) waves.add(spawn(we.getAsJsonObject()));
            String type = str(j, "type", "kill");
            int defCount = type.equals("progress") ? 100 : type.equals("defend") ? 60 : 1;
            int defRadius = type.equals("use") || type.equals("escort") ? 6 : 30;
            obj.add(new Objective(type, str(j, "target", sp != null && type.equals("kill") ? sp.entity() : ""),
                    j.has("count") ? j.get("count").getAsInt() : defCount,
                    str(j, "label", ""), str(j, "from", null), j.has("chance") ? j.get("chance").getAsDouble() : 1,
                    j.has("radius") ? j.get("radius").getAsInt() : defRadius, sp,
                    str(j, "item", null), List.copyOf(parts), List.copyOf(waves), j.has("every") ? j.get("every").getAsInt() : 20));
        }
        int xp = 0;
        List<ItemReward> items = new ArrayList<>();
        Map<Faction, Integer> rep = new EnumMap<>(Faction.class);
        if (o.has("rewards")) {
            JsonObject rw = o.getAsJsonObject("rewards");
            if (rw.has("xp")) xp = rw.get("xp").getAsInt();
            if (rw.has("items")) for (JsonElement x : rw.getAsJsonArray("items")) {
                JsonObject j = x.getAsJsonObject();
                items.add(new ItemReward(Identifier.of(str(j, "id", "minecraft:bread")), j.has("count") ? j.get("count").getAsInt() : 1));
            }
            if (rw.has("rep")) for (Map.Entry<String, JsonElement> x : rw.getAsJsonObject("rep").entrySet()) {
                Faction f = Faction.byId(x.getKey());
                if (f != null) rep.put(f, x.getValue().getAsInt());
            }
        }
        String giver = str(o, "giver", "");
        return new Quest(str(o, "id", fallbackId), str(o, "title", "Untitled"), giver, str(o, "turn_in", giver),
                Faction.byId(str(o, "faction", null)), strList(o, "requires"), strList(o, "excludes"),
                str(o, "text", ""), str(o, "progress", "Is it done?"), str(o, "complete", "Well done, $N."),
                List.copyOf(obj), xp, List.copyOf(items), rep, o.has("min_level") ? o.get("min_level").getAsInt() : 1,
                o.has("rewards") ? strList(o.getAsJsonObject("rewards"), "choice") : List.of(),
                new Extra(str(o, "repeat", null), o.has("breadcrumb") && o.get("breadcrumb").getAsBoolean(), str(o, "starter", null),
                        str(o, "starter_from", null), o.has("starter_chance") ? o.get("starter_chance").getAsDouble() : 0.05));
    }

    private static Spawn spawn(JsonObject s) {
        return new Spawn(str(s, "entity", "minecraft:zombie"), str(s, "name", "Foe"), str(s, "at", ""),
                s.has("level") ? s.get("level").getAsInt() : 0, s.has("health") ? s.get("health").getAsFloat() : 0,
                s.has("scale") ? s.get("scale").getAsFloat() : 1, str(s, "head", null), str(s, "nbt", null),
                s.has("count") ? s.get("count").getAsInt() : 1, str(s, "skin", "steve"));
    }

    private static String fileId(Identifier id) {
        String p = id.getPath();
        return p.substring(p.lastIndexOf('/') + 1).replace(".json", "");
    }

    private static String str(JsonObject o, String k, String def) {
        return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString() : def;
    }

    private static List<String> strList(JsonObject o, String k) {
        List<String> l = new ArrayList<>();
        if (o.has(k)) for (JsonElement x : o.getAsJsonArray(k)) l.add(x.getAsString());
        return List.copyOf(l);
    }
}
