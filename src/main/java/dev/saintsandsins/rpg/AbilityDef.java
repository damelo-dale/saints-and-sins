package dev.saintsandsins.rpg;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;

/**
 * One ability, from data/&lt;ns&gt;/corinthio/abilities/*.json; parsed the same way on both sides.
 * target: enemy, friendly (falls back to yourself), self, or none (around you).
 * Times are in seconds; cost is in the calling's resource.
 */
public record AbilityDef(String id, String name, String calling, int level, String icon, int cost, float cooldown,
                         float cast, float range, String target, boolean gcd, boolean melee, String school,
                         String desc, List<JsonObject> effects, JsonObject json) {

    public static AbilityDef parse(JsonObject o) {
        List<JsonObject> fx = new ArrayList<>();
        if (o.has("effects")) for (JsonElement e : o.getAsJsonArray("effects")) fx.add(e.getAsJsonObject());
        float range = f(o, "range", 0);
        return new AbilityDef(s(o, "id", "?"), s(o, "name", "?"), s(o, "calling", ""), (int) f(o, "level", 1),
                s(o, "icon", "minecraft:book"), (int) f(o, "cost", 0), f(o, "cooldown", 0), f(o, "cast", 0), range,
                s(o, "target", "enemy"), !o.has("gcd") || o.get("gcd").getAsBoolean(),
                o.has("melee") ? o.get("melee").getAsBoolean() : range > 0 && range <= 5, s(o, "school", "physical"),
                s(o, "desc", ""), List.copyOf(fx), o);
    }

    /**
     * Patron magic: power granted by a saint, God or a patron spirit, which scales with Conviction. Prayers and the holy
     * works of the sworn callings,. "Spell." abilities are spoken persuasion (Charisma in
     * the lore) and stay on Intellect, as do rituals, draughts and runes. A "patron": true/false field overrides this.
     */
    public boolean patron() {
        if (json.has("patron")) return json.get("patron").getAsBoolean();
        if (desc.startsWith("Spell.")) return false;
        if (desc.startsWith("Prayer.")) return true;
        return school.equals("holy") && java.util.Set.of("templar", "hospitaller", "anchorite", "missionary").contains(calling);
    }

    /** Known by this calling ("any" abilities, like Shoot, are known by all). */
    public boolean knownBy(Calling c) { return c != null && (calling.equals("any") || calling.equals(c.id)); }
    /** A racial power, known by every member of the race. */
    public boolean knownBy(Calling c, Race r) { return knownBy(c) || (c != null && r != null && calling.equals("race:" + r.id)); }

    /**
     * Abilities gain a rank every 6 levels after they are learned (up to rank 10, the classic way), and each rank's
     * base numbers grow as mob health does (1 + 0.12 per level).
     */
    public int rank(int playerLevel) { return playerLevel < level ? 1 : Math.min(10, 1 + (Math.min(playerLevel, 60) - level) / 6); }
    public double rankMult(int playerLevel) { return rankMultAt(rank(playerLevel)); }
    public double rankMultAt(int rank) {
        int rl = level + 6 * (rank - 1);
        return (1 + 0.12 * (rl - 1)) / (1 + 0.12 * (level - 1));
    }
    /** The level a rank becomes available at. */
    public int rankLevel(int rank) { return level + 6 * (rank - 1); }

    public boolean has(String effectType) {
        for (JsonObject e : effects) if (s(e, "type", "").equals(effectType)) return true;
        return false;
    }

    public String costText(Calling c) {
        if (cost <= 0 || c == null) return "";
        return cost + " " + c.resource.displayName;
    }

    static String s(JsonObject o, String k, String d) { JsonElement e = o.get(k); return e == null || e.isJsonNull() ? d : e.getAsString(); }
    static float f(JsonObject o, String k, float d) { JsonElement e = o.get(k); return e == null || e.isJsonNull() ? d : e.getAsFloat(); }

    public static JsonArray toArray(Iterable<AbilityDef> defs) {
        JsonArray a = new JsonArray();
        for (AbilityDef d : defs) a.add(d.json());
        return a;
    }
}
