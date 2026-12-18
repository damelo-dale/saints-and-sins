package dev.saintsandsins.npc;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.saintsandsins.Content;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.Heightmap;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Daily routines for townsfolk who matter to no quest and keep no shop (Skyrim's schedules): they work at their spot,
 * wander the square, spend the evening at the inn and go indoors at night. The watch patrol the town in shifts.
 * Quest givers, quest targets and service staff never move, so they are always where the player expects them.
 *
 * An NPC's "routine" is a template name or a list of {"from": hour, "do": activity, "place": place}:
 *   activities: work (stand at the place), wander (drift within 8 blocks), roam (within 24), patrol (circle the square),
 *               home (walk to the place, then go indoors until the next step);
 *   places: post (where the NPC was set down), square (the town's busiest street), inn (beside the innkeeper).
 * Optional "lines": {"work": "...", "wander": "...", "inn": "...", "patrol": "..."} replace the greeting during that step.
 */
public final class Routine {
    public record Step(int from, String act, String place) {}

    static final Map<String, List<Step>> TEMPLATES = Map.of(
            "worker", List.of(new Step(6, "wander", "square"), new Step(8, "work", "post"), new Step(18, "wander", "inn"), new Step(21, "home", "post")),
            "elder", List.of(new Step(8, "work", "post"), new Step(11, "wander", "square"), new Step(17, "wander", "inn"), new Step(20, "home", "post")),
            "child", List.of(new Step(7, "roam", "square"), new Step(12, "work", "post"), new Step(13, "roam", "square"), new Step(19, "home", "post")),
            "idler", List.of(new Step(2, "home", "post"), new Step(10, "wander", "square"), new Step(14, "wander", "inn")),
            "watch_day", List.of(new Step(6, "patrol", "square"), new Step(18, "home", "post")),
            "watch_night", List.of(new Step(6, "home", "post"), new Step(18, "patrol", "square")));

    static final Set<String> SERVICE = Set.of("innkeeper", "banker", "auctioneer", "general", "armorer", "weaponsmith", "trainer",
            "profession", "mounts", "riding", "flightmaster", "quartermaster");

    private static Map<String, Content.Quest> questsFor;
    private static Set<String> important = Set.of();

    /** Anyone who gives, takes or is spoken to for a quest. */
    static boolean questImportant(String id) {
        if (questsFor != Content.QUESTS) {
            Set<String> s = new HashSet<>();
            for (Content.Quest q : Content.QUESTS.values()) {
                if (q.giver() != null) s.add(q.giver());
                if (q.turnIn() != null) s.add(q.turnIn());
                for (Content.Objective o : q.objectives()) if (o.type().equals("talk")) s.add(o.target());
            }
            important = s;
            questsFor = Content.QUESTS;
        }
        return important.contains(id);
    }

    /** The schedule for this NPC, or null if it stays put. */
    public static List<Step> of(Content.Npc def) {
        if (def == null || def.hub() != null || SERVICE.contains(def.role()) || questImportant(def.id())) return null;
        JsonObject o = def.json();
        JsonElement r = o.get("routine");
        if (r == null) return def.role().equals("guard") ? TEMPLATES.get("watch_day") : null;
        if (r.isJsonPrimitive()) return TEMPLATES.get(r.getAsString());
        List<Step> steps = new ArrayList<>();
        for (JsonElement e : r.getAsJsonArray()) {
            JsonObject s = e.getAsJsonObject();
            steps.add(new Step(s.get("from").getAsInt(), s.get("do").getAsString(), s.has("place") ? s.get("place").getAsString() : "post"));
        }
        steps.sort(Comparator.comparingInt(Step::from));
        return steps.isEmpty() ? null : steps;
    }

    /** The hour of the day, 0 to 23 (Minecraft's day starts at 6 in the morning). */
    public static int hour(long timeOfDay) { return (int) ((timeOfDay % 24000 / 1000 + 6) % 24); }

    public static Step current(List<Step> steps, int hour) {
        Step cur = steps.get(steps.size() - 1);   // before the first step, the last one still runs from the night before
        for (Step s : steps) if (s.from() <= hour) cur = s;
        return cur;
    }

    /** What the NPC says now: a line for the current step if it has one, else its greeting. */
    public static String greeting(CorinthioNpcEntity e, Content.Npc def, String fallback) {
        List<Step> steps = of(def);
        if (steps == null || !def.json().has("lines")) return fallback;
        Step s = current(steps, hour(e.getWorld().getTimeOfDay()));
        JsonObject lines = def.json().getAsJsonObject("lines");
        String key = s.place().equals("inn") ? "inn" : s.act();
        return lines.has(key) ? lines.get(key).getAsString() : fallback;
    }

    // ------------------------------------------------------------------ moving about

    static final double SPEED = 0.2;

    /** Runs once a second on the server for an NPC with a routine. */
    static void tick(CorinthioNpcEntity e, List<Step> steps) {
        var w = e.getWorld();
        if (e.home == null) e.home = e.getBlockPos();
        var speed = e.getAttributeInstance(EntityAttributes.GENERIC_MOVEMENT_SPEED);
        if (speed != null && speed.getBaseValue() != SPEED) speed.setBaseValue(SPEED);
        long now = w.getTime();
        if (now < e.pauseUntil) { e.getNavigation().stop(); return; }

        Step s = current(steps, hour(w.getTimeOfDay()));
        String key = s.act() + "@" + s.place();
        if (!key.equals(e.stepKey)) { e.stepKey = key; e.target = null; e.nextPick = 0; e.setInvisible(false); }
        if (e.isInvisible()) return;   // indoors for the night

        BlockPos place = place(e, s.place());
        BlockPos goal = switch (s.act()) {
            case "wander", "roam" -> {
                if (e.target == null || now >= e.nextPick) {
                    int r = s.act().equals("roam") ? 24 : 8;
                    e.target = ground(e, place.getX() + e.getRandom().nextInt(2 * r + 1) - r, place.getZ() + e.getRandom().nextInt(2 * r + 1) - r);
                    e.nextPick = now + 300 + e.getRandom().nextInt(400);
                }
                yield e.target;
            }
            case "patrol" -> {
                if (e.target == null || e.squaredDistanceTo(e.target.toCenterPos()) < 4) {
                    e.patrol = (e.patrol + 1) % 6;
                    double a = (e.patrol + (e.getId() % 6)) * Math.PI / 3;
                    e.target = ground(e, place.getX() + (int) Math.round(Math.cos(a) * 28), place.getZ() + (int) Math.round(Math.sin(a) * 28));
                }
                yield e.target;
            }
            default -> place;   // work, home
        };

        double d2 = e.squaredDistanceTo(goal.toCenterPos());
        if (d2 > 40 * 40 && w.getClosestPlayer(e, 48) == null) {   // nobody watching: they got there off-screen
            e.refreshPositionAndAngles(goal.getX() + 0.5, goal.getY(), goal.getZ() + 0.5, e.getYaw(), 0f);
            e.getNavigation().stop();
            d2 = 0;
        }
        if (d2 < 2.5 * 2.5) {
            e.getNavigation().stop();
            if (s.act().equals("home") && w.getClosestPlayer(e, 6) == null) e.setInvisible(true);   // gone in for the night
            return;
        }
        if (e.getNavigation().isIdle()) e.getNavigation().startMovingTo(goal.getX() + 0.5, goal.getY(), goal.getZ() + 0.5, 1.0);
    }

    static BlockPos place(CorinthioNpcEntity e, String place) {
        if (place.equals("post") || e.def() == null || !e.def().json().has("site")) return e.home;
        String site = e.def().json().get("site").getAsString();
        if (place.equals("inn")) {
            String town = e.def().json().has("town") ? e.def().json().get("town").getAsString() : "";
            for (CorinthioNpcEntity o : e.getWorld().getEntitiesByClass(CorinthioNpcEntity.class, e.getBoundingBox().expand(200), x -> x != e)) {
                Content.Npc d = o.def();
                if (d != null && d.role().equals("innkeeper") && d.json().has("town") && town.equals(d.json().get("town").getAsString()))
                    return o.getBlockPos();
            }
        }
        int[] sq = dev.saintsandsins.econ.Towns.square(site);
        return sq != null ? ground(e, sq[0], sq[1]) : e.home;
    }

    static BlockPos ground(CorinthioNpcEntity e, int x, int z) {
        return new BlockPos(x, e.getWorld().getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z), z);
    }
}
