package dev.saintsandsins.rpg;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * One Corinthio item, from data/&lt;ns&gt;/corinthio/items/*.json. The same JSON is sent to clients, which build the
 * tooltip from it, so both sides read items with this one class.
 *
 * <p>Every equippable item fits the classic MMO item budget, whatever its JSON says:
 * <pre>
 *  stat budget = item level × quality (uncommon .45, rare .55, epic .65, legendary .8) × slot (head/chest/legs/2H 1,
 *                shoulder/hands/waist/feet .75, wrist/neck/back/finger/trinket/off-hand .56, one-hand .42, ranged .32)
 *  the stats and "bonus" ratings written in the JSON are scaled to cost exactly that much (one stat point = 1,
 *  1% crit/hit/haste = 10, dodge/parry 12, attack power .5, spell power .86, mp5 2.5 ...);
 *  armour = item level × type (cloth .08, leather .16, mail .34, plate .62) × slot (chest 1 ... wrist .44) × quality;
 *  weapon DPS = (item level × .26 + .6) × quality (poor .8 ... legendary 1.35) × (two-hand 1.3, ranged .85, wand 1.1).
 * </pre>
 * Write {@code "budget": false} to keep an item's numbers exactly as written.
 */
public record ItemDef(String id, String name, String base, Quality quality, int ilvl, int req, String slot,
                      String weapon, String armorType, int armor, float dmgMin, float dmgMax, float speed,
                      Map<String, Integer> stats, Map<String, Integer> bonus, String bind, String flavor,
                      int sell, int buy, int stack, JsonObject use, boolean drop, String useText, JsonObject json) {

    public static final String[] STATS = {"strength", "agility", "stamina", "intellect", "spirit", "conviction"};
    public static final String[] STAT_NAMES = {"Strength", "Agility", "Stamina", "Intellect", "Spirit", "Conviction"};

    /** Item sets, filled on both sides when content arrives. */
    public static volatile Map<String, SetDef> SETS = Map.of();
    /** Is an item with this id equipped by the local player? (client tooltips; the server never asks) */
    public static java.util.function.Predicate<String> EQUIPPED = id -> false;

    public static ItemDef parse(JsonObject o) {
        Map<String, Integer> stats = new LinkedHashMap<>(), bonus = new LinkedHashMap<>();
        if (o.has("stats")) for (var e : o.getAsJsonObject("stats").entrySet()) stats.put(e.getKey(), e.getValue().getAsInt());
        if (o.has("bonus")) for (var e : o.getAsJsonObject("bonus").entrySet()) bonus.put(e.getKey(), e.getValue().getAsInt());
        Quality q = Quality.byId(s(o, "quality", "common"));
        int ilvl = i(o, "ilvl", 1);
        String slot = s(o, "slot", ""), weapon = s(o, "weapon", ""), armorType = s(o, "armor_type", "");
        boolean budget = !o.has("budget") || o.get("budget").getAsBoolean();
        boolean twoHand = slot.equals("two_hand"), ranged = slot.equals("ranged");
        boolean isWeapon = twoHand || ranged || slot.equals("one_hand") || slot.equals("main_hand");
        float speed = o.has("speed") ? o.get("speed").getAsFloat() : defaultSpeed(weapon, twoHand);
        float dMin = 0, dMax = 0;
        int armor = i(o, "armor", 0);
        if (budget && !slot.isEmpty()) {
            // armour
            double aq = switch (q) { case POOR -> .8; case COMMON -> .9; case UNCOMMON -> 1; case RARE -> 1.1; case EPIC -> 1.2; case LEGENDARY -> 1.3; };
            if (!armorType.isEmpty()) armor = (int) Math.max(1, Math.round(ilvl * typeArmor(armorType) * slotArmor(slot) * aq));
            else if (slot.equals("back")) armor = (int) Math.max(1, Math.round(ilvl * .12 * aq));
            else if (slot.equals("shield")) {
                armor = (int) Math.max(2, Math.round(ilvl * 2.0 * aq));
            }
            // weapon damage
            if (isWeapon && !weapon.isEmpty() && !weapon.equals("held")) {
                double qd = switch (q) { case POOR -> .8; case COMMON -> .9; case UNCOMMON -> 1; case RARE -> 1.1; case EPIC -> 1.2; case LEGENDARY -> 1.35; };
                double dps = (ilvl * .26 + .6) * qd * (twoHand ? 1.3 : ranged ? (weapon.equals("wand") ? 1.1 : .85) : 1);
                double avg = dps * speed;
                dMin = (float) Math.max(1, Math.round(avg * .75 * 10) / 10.0);
                dMax = (float) Math.max(dMin + 1, Math.round(avg * 1.25 * 10) / 10.0);
            }
            // stats and ratings scaled to the budget
            double pts = ilvl * qualityBudget(q) * slotBudget(slot);
            double cost = 0;
            for (var e : stats.entrySet()) cost += Math.max(0, e.getValue());
            for (var e : bonus.entrySet()) cost += Math.max(0, e.getValue()) * weight(e.getKey());
            if (cost > 0 && pts > 0) {
                double k = pts / cost;
                stats.replaceAll((key, v) -> v <= 0 ? v : (int) Math.max(1, Math.round(v * k)));
                bonus.replaceAll((key, v) -> v <= 0 || weight(key) == 0 ? v : (int) Math.max(1, Math.round(v * k)));
            } else if (pts <= 0) {
                stats.replaceAll((key, v) -> Math.min(v, 0));
            }
            if (slot.equals("shield")) bonus.putIfAbsent("block_value", (int) Math.max(1, Math.round(ilvl * aq)));
        } else if (o.has("dmg")) {
            JsonArray d = o.getAsJsonArray("dmg"); dMin = d.get(0).getAsFloat(); dMax = d.get(1).getAsFloat();
        }
        int sell = i(o, "sell", defaultSell(q, ilvl, slot));
        return new ItemDef(s(o, "id", "unknown"), s(o, "name", "Unknown Item"), s(o, "base", "minecraft:paper"),
                q, ilvl, i(o, "req", 1), slot, weapon, armorType, armor, dMin, dMax, speed, stats, bonus,
                s(o, "bind", "none"), s(o, "flavor", ""), sell, i(o, "buy", sell * 4), Math.max(1, i(o, "stack", 1)),
                o.has("use") ? o.getAsJsonObject("use") : null, !o.has("drop") || o.get("drop").getAsBoolean(), s(o, "use_text", ""), o);
    }

    static double qualityBudget(Quality q) {
        return switch (q) { case POOR -> 0; case COMMON -> .2; case UNCOMMON -> .45; case RARE -> .55; case EPIC -> .65; case LEGENDARY -> .8; };
    }

    static double slotBudget(String slot) {
        return switch (slot) {
            case "head", "chest", "legs", "two_hand" -> 1;
            case "shoulder", "hands", "waist", "feet" -> .75;
            case "wrist", "neck", "back", "finger", "trinket", "off_hand", "shield" -> .56;
            case "one_hand", "main_hand" -> .42;
            case "ranged" -> .32;
            default -> 0;
        };
    }

    static double typeArmor(String t) {
        return switch (t) { case "cloth" -> .08; case "leather" -> .16; case "mail" -> .34; case "plate" -> .62; default -> 0; };
    }

    static double slotArmor(String slot) {
        return switch (slot) {
            case "chest" -> 1; case "legs" -> .875; case "head" -> .8125; case "shoulder" -> .75; case "feet" -> .6875;
            case "hands" -> .625; case "waist" -> .5625; case "wrist" -> .4375; default -> 0;
        };
    }

    /** What one point of a rating costs from the stat budget. */
    static double weight(String k) {
        if (k.startsWith("skill_")) return 1.5;
        return switch (k) {
            case "attack_power" -> .5; case "ranged_attack_power" -> .4; case "spell_power" -> .86;
            case "undead_ap" -> .2; case "undead_sp" -> .35;
            case "crit", "spell_crit", "hit", "haste" -> 10; case "spell_hit" -> 8;
            case "dodge", "parry" -> 12; case "block" -> 5; case "block_value" -> .65; case "defense" -> 1.2;
            case "mp5", "health_regen" -> 2.5;
            case "fire_res", "frost_res", "nature_res", "shadow_res", "arcane_res" -> 1;
            case "all_res" -> 4; case "armor" -> .1;
            default -> 0;   // run speed and the like are not part of the budget
        };
    }

    public static float defaultSpeed(String weapon, boolean twoHand) {
        return switch (weapon) {
            case "dagger" -> 1.8f; case "fist" -> 2.0f; case "sword" -> twoHand ? 3.3f : 2.5f; case "axe" -> twoHand ? 3.5f : 2.6f;
            case "mace" -> twoHand ? 3.5f : 2.7f; case "staff" -> 3.0f; case "polearm" -> 3.4f; case "halberd" -> 3.7f; case "flail" -> twoHand ? 3.6f : 2.8f;
            case "bow" -> 2.8f; case "crossbow" -> 3.2f; case "gun" -> 2.9f; case "thrown" -> 2.0f; case "wand" -> 1.7f; case "sling" -> 2.4f;
            default -> 2.0f;
        };
    }

    static int defaultSell(Quality q, int ilvl, String slot) {
        if (slot.isEmpty()) return 0;
        double qm = switch (q) { case POOR -> .6; case COMMON -> 1; case UNCOMMON -> 2; case RARE -> 4; case EPIC -> 8; case LEGENDARY -> 20; };
        return (int) Math.max(1, Math.round(ilvl * ilvl * .4 * qm * Math.max(.4, slotBudget(slot) + .3)));
    }

    // ------------------------------------------------------------------ "of the Ox" random suffixes

    /** Suffix id, name, and the stats it gives (split evenly). */
    record Suffix(String id, String name, String... stats) {}

    static final Suffix[] SUFFIXES = {
            new Suffix("ox", "of the Ox", "strength", "stamina"), new Suffix("fox", "of the Fox", "agility", "stamina"),
            new Suffix("lion", "of the Lion", "strength", "agility"), new Suffix("raven", "of the Raven", "stamina", "intellect"),
            new Suffix("owl", "of the Owl", "intellect", "spirit"), new Suffix("badger", "of the Badger", "stamina", "spirit"),
            new Suffix("hawk", "of the Hawk", "agility", "intellect"), new Suffix("hare", "of the Hare", "agility", "spirit"),
            new Suffix("boar", "of the Boar", "strength", "spirit"), new Suffix("stag", "of the Stag", "strength", "intellect"),
            new Suffix("might", "of Might", "strength"), new Suffix("grace", "of Grace", "agility"),
            new Suffix("endurance", "of Endurance", "stamina"), new Suffix("wit", "of Wit", "intellect"), new Suffix("faith", "of the Spirit", "spirit"),
            new Suffix("zeal", "of Zeal", "conviction"), new Suffix("crusader", "of the Crusader", "strength", "conviction"),
            new Suffix("pilgrim", "of the Pilgrim", "stamina", "conviction"), new Suffix("vigil", "of the Vigil", "intellect", "conviction")};

    static List<String> suffixGroup(String g) {
        return switch (g) {
            case "caster" -> List.of("owl", "raven", "badger", "wit", "faith", "stag", "vigil", "zeal");
            case "agile" -> List.of("fox", "hare", "hawk", "lion", "grace", "endurance");
            case "strength" -> List.of("ox", "lion", "boar", "stag", "might", "endurance", "crusader", "pilgrim");
            case "hybrid" -> List.of("hawk", "raven", "ox", "fox", "stag", "endurance");
            case "leather" -> List.of("fox", "hawk", "hare", "owl", "raven", "grace");
            case "mail" -> List.of("ox", "lion", "hawk", "raven", "owl", "endurance");
            default -> List.of("ox", "fox", "owl", "raven", "lion", "endurance", "hawk");
        };
    }

    /**
     * An item with {@code "suffix": "caster|agile|strength|hybrid|any"} becomes one item per suffix ("Ridgehide Boots
     * of the Fox"), which are what drop; the plain item no longer drops. Both sides expand items the same way.
     */
    public static List<JsonObject> expand(JsonObject o) {
        if (!o.has("suffix")) return List.of(o);
        List<JsonObject> out = new ArrayList<>();
        JsonObject base = o.deepCopy();
        base.remove("suffix");
        base.addProperty("drop", false);
        out.add(base);
        for (String sid : suffixGroup(o.get("suffix").getAsString())) {
            for (Suffix sf : SUFFIXES) {
                if (!sf.id().equals(sid)) continue;
                JsonObject v = o.deepCopy();
                v.remove("suffix");
                v.addProperty("id", s(o, "id", "?") + "_" + sf.id());
                v.addProperty("name", s(o, "name", "?") + " " + sf.name());
                JsonObject st = new JsonObject();
                for (String stat : sf.stats()) st.addProperty(stat, 1);
                v.add("stats", st);
                out.add(v);
            }
        }
        return out;
    }

    // ------------------------------------------------------------------ item sets

    public record SetBonus(int count, Map<String, Integer> stats, Map<String, Integer> bonus, String text) {}

    public record SetDef(String id, String name, List<String> items, List<String> names, List<SetBonus> bonuses) {
        public static SetDef parse(JsonObject o, Map<String, ItemDef> known) {
            List<String> items = new ArrayList<>(), names = new ArrayList<>();
            for (JsonElement e : o.getAsJsonArray("items")) {
                items.add(e.getAsString());
                ItemDef d = known.get(e.getAsString());
                names.add(d != null ? d.name() : e.getAsString());
            }
            List<SetBonus> bs = new ArrayList<>();
            for (JsonElement e : o.getAsJsonArray("bonuses")) {
                JsonObject b = e.getAsJsonObject();
                Map<String, Integer> st = new LinkedHashMap<>(), bo = new LinkedHashMap<>();
                if (b.has("stats")) for (var x : b.getAsJsonObject("stats").entrySet()) st.put(x.getKey(), x.getValue().getAsInt());
                if (b.has("bonus")) for (var x : b.getAsJsonObject("bonus").entrySet()) bo.put(x.getKey(), x.getValue().getAsInt());
                String text = s(b, "text", "");
                if (text.isEmpty()) {
                    List<String> parts = new ArrayList<>();
                    st.forEach((k, v) -> parts.add("+" + v + " " + cap(k)));
                    bo.forEach((k, v) -> { String t = bonusText(k, v); parts.add(t.endsWith(".") ? t : t + "."); });
                    text = String.join(" ", parts);
                }
                bs.add(new SetBonus(i(b, "count", 2), st, bo, text));
            }
            return new SetDef(s(o, "id", "?"), s(o, "name", "?"), items, names, bs);
        }
    }

    public boolean equippable() { return !slot.isEmpty(); }

    /**
     * Classic durability: armour and weapons wear down (jewellery, cloaks, tabards and held items do not).
     * By slot (chest 100 ... wrist 35), more for rare and better gear; {@code "durability"} in the JSON overrides.
     */
    public int maxDurability() {
        if (json.has("durability")) return json.get("durability").getAsInt();
        int b = switch (slot) {
            case "chest" -> 100; case "legs" -> 75; case "head", "shoulder" -> 60; case "feet" -> 50;
            case "hands", "wrist", "waist" -> 35; case "two_hand" -> 100; case "one_hand", "main_hand", "ranged" -> 75; case "shield" -> 85;
            default -> 0;
        };
        if (b == 0 || (armorType.isEmpty() && weapon.isEmpty() && !slot.equals("shield"))) return 0;
        if (weapon.equals("thrown")) return 0;
        double q = switch (quality) { case POOR -> .5; case COMMON, UNCOMMON -> 1; case RARE -> 1.2; default -> 1.4; };
        return (int) Math.round(b * q);
    }
    public boolean isWeapon() { return slot.equals("one_hand") || slot.equals("main_hand") || slot.equals("two_hand"); }
    public boolean isRanged() { return slot.equals("ranged"); }
    public int stat(String k) { return stats.getOrDefault(k, 0); }
    public String set() { return s(json, "set", ""); }

    /** The weapon skill this weapon trains: "sword", "2h_sword", "bow"..., or null. */
    public String skill() {
        if (weapon.isEmpty() || weapon.equals("held") || weapon.equals("shield")) return null;
        if (slot.equals("two_hand") && (weapon.equals("sword") || weapon.equals("axe") || weapon.equals("mace"))) return "2h_" + weapon;
        return weapon;
    }

    public static String skillName(String key) {
        return switch (key) {
            case "2h_sword" -> "Two-Handed Swords"; case "2h_axe" -> "Two-Handed Axes"; case "2h_mace" -> "Two-Handed Maces";
            case "sword" -> "Swords"; case "axe" -> "Axes"; case "mace" -> "Maces"; case "dagger" -> "Daggers";
            case "fist" -> "Fist Weapons"; case "staff" -> "Staves"; case "polearm" -> "Polearms"; case "bow" -> "Bows";
            case "crossbow" -> "Crossbows"; case "gun" -> "Guns"; case "thrown" -> "Thrown"; case "wand" -> "Wands";
            case "halberd" -> "Halberds"; case "flail" -> "Flails"; case "sling" -> "Slings";
            case "unarmed" -> "Unarmed"; case "defense" -> "Defense";
            default -> cap(key);
        };
    }

    /** The paper-doll slots this item may go in. */
    public List<EquipSlot> slots() {
        return switch (slot) {
            case "head" -> List.of(EquipSlot.HEAD); case "neck" -> List.of(EquipSlot.NECK);
            case "shoulder" -> List.of(EquipSlot.SHOULDER); case "back" -> List.of(EquipSlot.BACK);
            case "chest" -> List.of(EquipSlot.CHEST); case "tabard" -> List.of(EquipSlot.TABARD);
            case "wrist" -> List.of(EquipSlot.WRIST); case "hands" -> List.of(EquipSlot.HANDS);
            case "waist" -> List.of(EquipSlot.WAIST); case "legs" -> List.of(EquipSlot.LEGS);
            case "feet" -> List.of(EquipSlot.FEET); case "finger" -> List.of(EquipSlot.FINGER1, EquipSlot.FINGER2);
            case "trinket" -> List.of(EquipSlot.TRINKET1, EquipSlot.TRINKET2);
            case "one_hand", "main_hand", "two_hand" -> List.of(EquipSlot.MAIN_HAND);
            case "off_hand", "shield" -> List.of(EquipSlot.OFF_HAND);
            case "ranged" -> List.of(EquipSlot.RANGED);
            default -> List.of();
        };
    }

    // ------------------------------------------------------------------ tooltip

    /** One tooltip row: text on the left and, optionally, on the right (like "Head ... Plate"). */
    public record Line(Text left, Text right) {
        static Line of(Text t) { return new Line(t, null); }
    }

    private static final int WHITE = 0xFFFFFF, GREEN = 0x1EFF00, YELLOW = 0xFFD100, RED = 0xFF2020, GRAY = 0x9D9D9D;

    /** The tooltip rows. {@code playerLevel} 0 = unknown; {@code soulbound} is this stack's binding. */
    public List<Line> tooltip(int playerLevel, boolean soulbound, Calling calling, int count) {
        List<Line> l = new ArrayList<>();
        l.add(Line.of(Text.literal(name).withColor(quality.color & 0xFFFFFF)));
        if (equippable() && quality != Quality.POOR) l.add(Line.of(c("Item Level " + ilvl, 0xFFD100)));
        if (json.has("quest") && json.get("quest").getAsBoolean()) l.add(Line.of(c("Quest Item", WHITE)));
        if (soulbound) l.add(Line.of(c("Soulbound", WHITE)));
        else if (bind.equals("pickup")) l.add(Line.of(c("Binds when picked up", WHITE)));
        else if (bind.equals("equip")) l.add(Line.of(c("Binds when equipped", WHITE)));
        if (json.has("unique") && json.get("unique").getAsBoolean()) l.add(Line.of(c("Unique", WHITE)));
        if (json.has("bag_slots")) l.add(Line.of(c(json.get("bag_slots").getAsInt() + " Slot Bag", WHITE)));
        if (equippable()) {
            String slotName = switch (slot) {
                case "one_hand" -> "One-Hand"; case "main_hand" -> "Main Hand"; case "two_hand" -> "Two-Hand";
                case "off_hand" -> "Held In Off-hand"; case "shield" -> "Off Hand"; case "ranged" -> weapon.equals("thrown") ? "Thrown" : "Ranged";
                default -> cap(slot);
            };
            String type = !weapon.isEmpty() ? (weapon.equals("held") ? "" : weapon.equals("fist") ? "Fist Weapon" : cap(weapon)) : cap(armorType);
            boolean can = calling == null || canUse(calling, playerLevel <= 0 ? RpgData.MAX_LEVEL : playerLevel);
            l.add(new Line(c(slotName, WHITE), type.isEmpty() ? null : c(type, can ? WHITE : RED)));
        }
        if (json.has("ammo")) {
            l.add(new Line(c("Projectile", WHITE), c(json.get("ammo").getAsString().equals("bullet") ? "Shot" : "Arrow", WHITE)));
            l.add(Line.of(c("Adds " + String.format("%.1f", json.get("ammo_dps").getAsDouble()) + " damage per second", WHITE)));
        }
        if ((isWeapon() || isRanged()) && dmgMax > 0) {
            l.add(new Line(c(fmt(dmgMin) + " - " + fmt(dmgMax) + (weapon.equals("wand") ? " Arcane Damage" : " Damage"), WHITE), c("Speed " + String.format("%.2f", speed), WHITE)));
            l.add(Line.of(c("(" + String.format("%.1f", (dmgMin + dmgMax) / 2f / speed) + " damage per second)", WHITE)));
        }
        if (armor > 0) l.add(Line.of(c(armor + " Armor", WHITE)));
        if (bonus.containsKey("block_value") && slot.equals("shield")) l.add(Line.of(c(bonus.get("block_value") + " Block", WHITE)));
        for (int k = 0; k < STATS.length; k++) {
            int v = stat(STATS[k]);
            if (v != 0) l.add(Line.of(c((v > 0 ? "+" : "") + v + " " + STAT_NAMES[k], WHITE)));
        }
        if (req > 1) l.add(Line.of(c("Requires Level " + req, playerLevel > 0 && playerLevel < req ? RED : WHITE)));
        for (var e : bonus.entrySet()) {
            if (e.getKey().equals("block_value") && slot.equals("shield")) continue;
            l.add(Line.of(c("Equip: " + bonusText(e.getKey(), e.getValue()), GREEN)));
        }
        if (json.has("proc")) l.add(Line.of(c("Chance on hit: " + s(json.getAsJsonObject("proc"), "text", "?"), GREEN)));
        if (!useText.isEmpty()) l.add(Line.of(c("Use: " + useText, GREEN)));
        SetDef set = SETS.get(set());
        if (set != null) {
            int have = 0;
            for (String it : set.items()) if (EQUIPPED.test(it)) have++;
            l.add(Line.of(Text.empty()));
            l.add(Line.of(c(set.name() + " (" + have + "/" + set.items().size() + ")", YELLOW)));
            for (int k = 0; k < set.items().size(); k++)
                l.add(Line.of(c("  " + set.names().get(k), EQUIPPED.test(set.items().get(k)) ? 0xFFFFE080 : GRAY)));
            l.add(Line.of(Text.empty()));
            for (SetBonus b : set.bonuses()) l.add(Line.of(c("(" + b.count() + ") Set: " + b.text(), have >= b.count() ? GREEN : GRAY)));
        }
        if (!flavor.isEmpty()) l.add(Line.of(c("\"" + flavor + "\"", YELLOW)));
        if (stack > 1 && count > 1) l.add(Line.of(c("Stack: " + count + " / " + stack, GRAY)));
        if (sell > 0) l.add(Line.of(c("Sell Price: ", WHITE).append(Money.text(sell * Math.max(1, count)))));
        else l.add(Line.of(c("No sell price", GRAY)));
        return l;
    }

    public boolean canUse(Calling c, int level) {
        if (!armorType.isEmpty() && Calling.armorTier(armorType) > c.armorTierAt(level)) return false;
        return weapon.isEmpty() || c.weapons.contains(weapon);
    }

    static String bonusText(String k, int v) {
        if (k.startsWith("skill_")) return "Increased " + skillName(k.substring(6)) + " +" + v + ".";
        return switch (k) {
            case "spell_power" -> "Increases the power of your Rituals and Spells by " + v + ".";
            case "attack_power" -> "+" + v + " Attack Power.";
            case "ranged_attack_power" -> "+" + v + " ranged Attack Power.";
            case "undead_ap" -> "+" + v + " Attack Power when fighting the undead.";
            case "undead_sp" -> "Increases damage done to the undead by Rituals and Spells by up to " + v + ".";
            case "crit" -> "Improves your chance to get a critical strike by " + v + "%.";
            case "spell_crit" -> "Improves your chance to get a critical strike with Rituals and Spells by " + v + "%.";
            case "hit" -> "Improves your chance to hit by " + v + "%.";
            case "spell_hit" -> "Improves your chance to hit with Rituals and Spells by " + v + "%.";
            case "haste" -> "Increases your attack and casting speed by " + v + "%.";
            case "mp5" -> "Restores " + v + " mana per 5 sec.";
            case "health_regen" -> "Restores " + v + " health per 5 sec.";
            case "speed" -> "Increases run speed by " + v + "%.";
            case "dodge" -> "Increases your chance to dodge an attack by " + v + "%.";
            case "parry" -> "Increases your chance to parry an attack by " + v + "%.";
            case "block" -> "Increases your chance to block attacks with a shield by " + v + "%.";
            case "block_value" -> "Increases the block value of your shield by " + v + ".";
            case "defense" -> "Increased Defense +" + v + ".";
            case "armor" -> "+" + v + " Armor.";
            case "all_res" -> "+" + v + " All Resistances.";
            case "fire_res", "frost_res", "nature_res", "shadow_res", "arcane_res" -> "+" + v + " " + cap(k.substring(0, k.length() - 4)) + " Resistance";
            default -> "+" + v + " " + cap(k.replace('_', ' '));
        };
    }

    private static MutableText c(String s, int color) { return Text.literal(s).withColor(color); }
    private static String fmt(float f) { return f == (int) f ? Integer.toString((int) f) : String.format("%.1f", f); }
    static String cap(String s) { return s == null || s.isEmpty() ? "" : Character.toUpperCase(s.charAt(0)) + s.substring(1); }
    private static String s(JsonObject o, String k, String d) { JsonElement e = o.get(k); return e == null || e.isJsonNull() ? d : e.getAsString(); }
    private static int i(JsonObject o, String k, int d) { JsonElement e = o.get(k); return e == null || e.isJsonNull() ? d : e.getAsInt(); }
}
