package dev.saintsandsins.rpg;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Talents, the classic way: from level 10 a point a level (51 at 60), three trees per calling, a new tier every
 * 5 points spent in a tree, and a 31-point talent at the bottom that teaches an ability. Data lives in
 * {@code corinthio/talents/<calling>.json}; the same JSON is parsed on both sides.
 *
 * <p>Each talent's {@code per_rank} effects are multiplied by its rank:
 * <pre>
 *  "bonus":    { any item bonus key or stat: 1 }          (crit, hit, parry, spell_power, stamina ...)
 *  "stat_pct": { "stamina": 2 }                            (% of the stat)
 *  "ability":  { "ids": ["x", ...] or "school": "fire" or "all": true,
 *                "damage": %, "heal": %, "crit": %, "cost": flat, "cast": sec, "cooldown": sec }
 * </pre>
 * {@code "grants": "<ability id>"} teaches an ability marked {@code "talent": true}.
 */
public final class Talents {
    private Talents() {}

    public record TalentDef(String id, String name, String icon, String tree, int tier, int col, int max, String requires,
                            String desc, double v, JsonObject perRank, String grants) {}

    public record TreeDef(String id, String name, String icon, String calling, List<TalentDef> talents) {}

    public static volatile Map<String, List<TreeDef>> BY_CALLING = Map.of();
    public static volatile Map<String, TalentDef> ALL = Map.of();

    public static final int FIRST_LEVEL = 10, PER_TIER = 5, TIERS = 7;

    public static void load(List<JsonObject> files) {
        Map<String, List<TreeDef>> by = new LinkedHashMap<>();
        Map<String, TalentDef> all = new LinkedHashMap<>();
        for (JsonObject f : files) {
            String calling = f.get("calling").getAsString();
            List<TreeDef> trees = new ArrayList<>();
            for (JsonElement te : f.getAsJsonArray("trees")) {
                JsonObject t = te.getAsJsonObject();
                List<TalentDef> ts = new ArrayList<>();
                for (JsonElement e : t.getAsJsonArray("talents")) {
                    JsonObject o = e.getAsJsonObject();
                    TalentDef d = new TalentDef(s(o, "id"), s(o, "name"), o.has("icon") ? s(o, "icon") : "minecraft:book",
                            s(t, "id"), o.get("tier").getAsInt(), o.get("col").getAsInt(), o.has("max") ? o.get("max").getAsInt() : 1,
                            o.has("requires") ? s(o, "requires") : null, s(o, "desc"), o.has("v") ? o.get("v").getAsDouble() : 0,
                            o.has("per_rank") ? o.getAsJsonObject("per_rank") : new JsonObject(), o.has("grants") ? s(o, "grants") : null);
                    ts.add(d); all.put(d.id(), d);
                }
                trees.add(new TreeDef(s(t, "id"), s(t, "name"), t.has("icon") ? s(t, "icon") : "minecraft:book", calling, List.copyOf(ts)));
            }
            by.put(calling, List.copyOf(trees));
        }
        BY_CALLING = Map.copyOf(by);
        ALL = Map.copyOf(all);
    }

    // ------------------------------------------------------------------ points

    public static int points(int level) { return Math.max(0, level - FIRST_LEVEL + 1); }

    public static int spent(Map<String, Integer> ranks) { int n = 0; for (int r : ranks.values()) n += r; return n; }

    public static int spentIn(Map<String, Integer> ranks, String tree) {
        int n = 0;
        for (var e : ranks.entrySet()) { TalentDef t = ALL.get(e.getKey()); if (t != null && t.tree().equals(tree)) n += e.getValue(); }
        return n;
    }

    /** Why a talent can't be learned now, or null if it can. */
    public static String whyNot(Calling c, int level, Map<String, Integer> ranks, TalentDef t) {
        if (c == null || BY_CALLING.getOrDefault(c.id, List.of()).stream().noneMatch(tr -> tr.id().equals(t.tree()))) return "That is not your calling's talent.";
        int r = ranks.getOrDefault(t.id(), 0);
        if (r >= t.max()) return "You have mastered that talent.";
        if (spent(ranks) >= points(level)) return "You have no talent points to spend.";
        int need = PER_TIER * (t.tier() - 1);
        if (spentIn(ranks, t.tree()) < need) return "Requires " + need + " points in this tree.";
        if (t.requires() != null) {
            TalentDef q = ALL.get(t.requires());
            if (q != null && ranks.getOrDefault(q.id(), 0) < q.max()) return "Requires " + q.max() + " points in " + q.name() + ".";
        }
        return null;
    }

    /** The description at a rank: {v} becomes the per-rank value × rank. */
    public static String describe(TalentDef t, int rank) {
        double v = t.v() * Math.max(1, rank);
        String num = v == Math.rint(v) ? Long.toString((long) v) : String.format("%.1f", v);
        return t.desc().replace("{v}", num);
    }

    // ------------------------------------------------------------------ effects

    /** Adds the talents' stat bonuses into a stats-key map. */
    static void addBonuses(Map<String, Integer> ranks, Map<String, Double> g) {
        forEach(ranks, (t, r) -> {
            if (t.perRank().has("bonus"))
                for (var e : t.perRank().getAsJsonObject("bonus").entrySet()) g.merge(e.getKey(), e.getValue().getAsDouble() * r, Double::sum);
        });
    }

    /** Total % bonus to a primary stat. */
    static double statPct(Map<String, Integer> ranks, String stat) {
        double[] v = {0};
        forEach(ranks, (t, r) -> {
            if (t.perRank().has("stat_pct") && t.perRank().getAsJsonObject("stat_pct").has(stat))
                v[0] += t.perRank().getAsJsonObject("stat_pct").get(stat).getAsDouble() * r;
        });
        return v[0];
    }

    /** The sum of one ability modifier ("damage", "heal", "crit", "cost", "cast", "cooldown") that applies to an ability. */
    public static double mod(Map<String, Integer> ranks, AbilityDef a, String key) {
        double[] v = {0};
        forEach(ranks, (t, r) -> {
            if (!t.perRank().has("ability")) return;
            JsonObject m = t.perRank().getAsJsonObject("ability");
            if (!m.has(key) || !applies(m, a)) return;
            v[0] += m.get(key).getAsDouble() * r;
        });
        return v[0];
    }

    private static boolean applies(JsonObject m, AbilityDef a) {
        if (m.has("all") && m.get("all").getAsBoolean()) return true;
        if (m.has("school") && m.get("school").getAsString().equals(a.school())) return true;
        if (m.has("ids")) for (JsonElement e : m.getAsJsonArray("ids")) if (e.getAsString().equals(a.id())) return true;
        return false;
    }

    /** Is this talent-taught ability known? Abilities not marked "talent" are always allowed here. */
    public static boolean granted(Map<String, Integer> ranks, AbilityDef a) {
        if (!a.json().has("talent")) return true;
        for (var e : ranks.entrySet()) {
            TalentDef t = ALL.get(e.getKey());
            if (t != null && e.getValue() > 0 && a.id().equals(t.grants())) return true;
        }
        return false;
    }

    /** Does a character know an ability (calling, level, talent)? */
    public static boolean knows(RpgData d, AbilityDef a) {
        return a.knownBy(d.calling, d.race) && a.level() <= d.level && granted(d.talents, a) && trained(d.trained, a);
    }

    /** Level-1 and talent abilities need no trainer; the rest must be bought (rank 1) before use. */
    public static boolean trained(Map<String, Integer> trained, AbilityDef a) {
        return a.json().has("talent") || a.level() <= 1 || trained.containsKey(a.id());
    }

    /** The rank a character casts at: what their level allows, capped by what a trainer taught them. */
    public static int rank(RpgData d, AbilityDef a) { return rank(d.trained, d.level, a); }

    public static int rank(Map<String, Integer> trained, int level, AbilityDef a) {
        int byLevel = a.rank(level);
        if (a.json().has("talent")) return byLevel;
        return Math.max(1, Math.min(byLevel, trained.getOrDefault(a.id(), 1)));
    }

    /** A trainer's fee for a rank: three times the square of the level it unlocks at, in copper (rank 1 of a level-1 ability is free). */
    public static long trainCost(AbilityDef a, int rank) {
        int lv = a.level() + 6 * (rank - 1);
        return lv <= 1 ? 0 : Math.max(10, 3L * lv * lv);
    }

    private static void forEach(Map<String, Integer> ranks, java.util.function.BiConsumer<TalentDef, Integer> f) {
        for (var e : ranks.entrySet()) { TalentDef t = ALL.get(e.getKey()); if (t != null && e.getValue() > 0) f.accept(t, Math.min(e.getValue(), t.max())); }
    }

    /** The respec ("confession") price in copper: 1s, then 5s, then 5s more each time, to 50s. */
    public static long resetCost(int resets) { return 100L * Math.min(50, resets == 0 ? 1 : 5 * resets); }

    public static JsonObject ranksJson(Map<String, Integer> ranks) {
        JsonObject o = new JsonObject();
        ranks.forEach((k, v) -> { if (v > 0) o.addProperty(k, v); });
        return o;
    }

    static JsonArray unused() { return null; }

    private static String s(JsonObject o, String k) { return o.has(k) ? o.get(k).getAsString() : ""; }
}
