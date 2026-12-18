package dev.saintsandsins;

import dev.saintsandsins.world.CorinthioWorld;
import dev.saintsandsins.world.MapEdits;
import dev.saintsandsins.world.RegionData;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.text.Text;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Checks every place the mod puts something (towns, castles, outposts, camps, shrines, dungeon mouths, story NPCs,
 * faction starts, the editor's roads) against the real ground it stands on, the way the generator builds it: is it
 * in a lake or a creek, on a slope too steep to build on, in a hollow where a fort should stand on a height? For
 * each bad site it suggests the nearest spot within the place's own bounds that suits that kind of place.
 * Run with /corinthio sitecheck; the report goes to sitecheck.txt in the game folder.
 */
public final class SiteCheck {
    private SiteCheck() {}

    public record Site(String kind, String name, int x, int z, int bound) {}

    /** Places that break the general rule on purpose. Tower Hernspear is a city tower built around the Lady's lake in the Three Forks bottom, not a hill fort. */
    static final java.util.Set<String> ACCEPTED = java.util.Set.of("Tower Hernspear");

    static int run(ServerCommandSource src) {
        String out = audit(true);
        try { Files.writeString(Path.of("sitecheck.txt"), out); } catch (Exception e) { /* the log still has it */ }
        SaintsAndSins.LOG.info("Site check:\n{}", out);
        src.sendFeedback(() -> Text.literal(out.lines().filter(l -> l.contains("sites checked")).findFirst().orElse("") + " See sitecheck.txt"), false);
        return 1;
    }

    /** Run at server start: warns in the log about any place that stands in water or on ground its kind would never be built on. */
    public static void startupCheck() {
        try {
            String out = audit(false);
            if (out.contains("BAD")) SaintsAndSins.LOG.warn("Badly sited places (run /corinthio sitecheck for suggested moves):\n{}", out);
            else SaintsAndSins.LOG.info("Site check: every place stands on suitable ground.");
        } catch (Exception e) { SaintsAndSins.LOG.warn("Site check failed: {}", e.toString()); }
    }

    static String audit(boolean withSuggestions) {
        RegionData d = CorinthioWorld.get().data;
        List<Site> sites = new ArrayList<>();
        for (MapEdits.Feature f : MapEdits.FEATURES)
            sites.add(new Site(f.type(), f.name(), f.centerX(), f.centerZ(), (int) Math.min(400, radius(f))));
        for (Content.Npc n : Content.NPCS.values()) {
            if (n.at() == null) continue;
            double[] b = Landmarks.parse(n.at());
            if (b != null) sites.add(new Site("npc", n.name(), (int) Math.floor(b[0]), (int) Math.floor(b[1]), 40));
        }
        for (Faction f : Faction.values()) {
            if (f == Faction.MISHI) for (Sin s : Sin.values()) { int[] a = Prologue.startOf(f, s); sites.add(new Site("start", "start " + s.displayName, a[0], a[1], 40)); }
            int[] a = Prologue.startOf(f, null);
            sites.add(new Site("start", "start " + f.id, a[0], a[1], 40));
        }
        for (Site s : dev.saintsandsins.rpg.Instances.entranceSites()) sites.add(s);

        StringBuilder out = new StringBuilder();
        int bad = 0;
        for (Site s : sites) {
            if (ACCEPTED.contains(s.name())) continue;
            Rule r = rule(s.kind());
            Score sc = score(d, s.x(), s.z(), r);
            String why = sc.problem(r);
            if (why == null) continue;
            bad++;
            out.append(String.format("BAD  %-10s %-48s at %d,%d  %s", s.kind(), s.name(), s.x(), s.z(), why));
            int[] best = withSuggestions ? suggest(d, s, r) : null;
            if (!withSuggestions) {
            } else if (best != null) {
                Score bs = score(d, best[0], best[1], r);
                out.append(String.format("  -> try %d,%d (%s)", best[0], best[1], bs.describe()));
            } else out.append("  -> nothing suitable within its bounds");
            out.append('\n');
        }
        out.append(String.format("%d sites checked, %d need moving.%n", sites.size(), bad));
        // roads drawn in the editor (map lines only; the built roads are the real mapped ones, bridged where they cross water)
        if (withSuggestions) for (MapEdits.Feature rd : MapEdits.ROADS) {
            int run = 0, worst = 0, wx = 0, wz = 0;
            for (int i = 0; i + 1 < rd.xs().length; i++) {
                double len = Math.hypot(rd.xs()[i + 1] - rd.xs()[i], rd.zs()[i + 1] - rd.zs()[i]);
                for (double t = 0; t < len; t += 4) {
                    int x = (int) (rd.xs()[i] + (rd.xs()[i + 1] - rd.xs()[i]) * t / len), z = (int) (rd.zs()[i] + (rd.zs()[i + 1] - rd.zs()[i]) * t / len);
                    if (wet(d, x, z)) { if (++run > worst) { worst = run; wx = x; wz = z; } } else run = 0;
                }
            }
            if (worst * 4 > 16) out.append(String.format("ROAD %-48s map line runs %d blocks over water near %d,%d%n", rd.name(), worst * 4, wx, wz));
        }
        return out.toString();
    }

    static double radius(MapEdits.Feature f) {
        double r = 0;
        for (int i = 0; i < f.xs().length; i++) r = Math.max(r, Math.hypot(f.xs()[i] - f.centerX(), f.zs()[i] - f.centerZ()));
        return r;
    }

    // ------------------------------------------------------------------ what each kind of place wants
    /** core: radius that must be dry; maxSlope: average rise per block; high: wants to stand above its surroundings. */
    record Rule(int core, double maxSlope, boolean high, boolean nearWater) {}

    static Rule rule(String kind) {
        return switch (kind) {
            case "capital", "town" -> new Rule(40, 0.28, false, true);
            case "village", "settlement" -> new Rule(28, 0.32, false, true);
            case "camp" -> new Rule(18, 0.4, false, true);
            case "castle", "outpost" -> new Rule(14, 0.6, true, false);
            case "temple", "ruin", "landmark" -> new Rule(10, 0.7, false, false);
            case "dungeon" -> new Rule(6, 2.0, false, false);
            default -> new Rule(5, 0.6, false, false);   // a person, a start point, a door
        };
    }

    record Score(double wet, double slope, double relief, double water) {
        String problem(Rule r) {
            List<String> p = new ArrayList<>();
            if (wet > 0.02) p.add(String.format("%.0f%% of it under water", wet * 100));
            if (slope > r.maxSlope()) p.add(String.format("too steep (%.2f)", slope));
            if (r.high() && relief < 4) p.add(String.format("in low ground (%.0f vs. around it)", relief));
            return p.isEmpty() ? null : String.join(", ", p);
        }
        String describe() { return String.format("dry %.0f%%, slope %.2f, %+.0f above around, water %.0f away", (1 - wet) * 100, slope, relief, water); }
    }

    static Score score(RegionData d, int x, int z, Rule r) {
        int n = 0, w = 0; double sl = 0;
        int step = Math.max(2, r.core() / 8);
        for (int dx = -r.core(); dx <= r.core(); dx += step) for (int dz = -r.core(); dz <= r.core(); dz += step) {
            if (dx * dx + dz * dz > r.core() * r.core()) continue;
            int px = x + dx, pz = z + dz;
            n++;
            if (wet(d, px, pz)) w++;
            sl += Math.max(Math.abs(d.groundY(px + 2, pz) - d.groundY(px - 2, pz)), Math.abs(d.groundY(px, pz + 2) - d.groundY(px, pz - 2))) / 4.0;
        }
        double ring = 0;
        for (int k = 0; k < 16; k++) ring += d.groundY(x + (int) (120 * Math.cos(k * Math.PI / 8)), z + (int) (120 * Math.sin(k * Math.PI / 8)));
        double relief = d.groundY(x, z) - ring / 16;
        double water = 999;
        if (r.nearWater()) for (int rad = 8; rad <= 240 && water == 999; rad += 8)
            for (int k = 0; k < 24; k++) if (wet(d, x + (int) (rad * Math.cos(k * Math.PI / 12)), z + (int) (rad * Math.sin(k * Math.PI / 12)))) { water = rad; break; }
        return new Score(n == 0 ? 0 : w / (double) n, n == 0 ? 0 : sl / n, relief, water);
    }

    /** The best spot within the site's bounds: dry, gentle enough, high if it should be, near water if a town. */
    static int[] suggest(RegionData d, Site s, Rule r) {
        int[] best = null; double bestV = Double.MAX_VALUE;
        int step = Math.max(6, s.bound() / 24);
        for (int dx = -s.bound(); dx <= s.bound(); dx += step) for (int dz = -s.bound(); dz <= s.bound(); dz += step) {
            if (dx * dx + dz * dz > s.bound() * s.bound()) continue;
            int x = s.x() + dx, z = s.z() + dz;
            if (wet(d, x, z)) continue;
            Score sc = score(d, x, z, r);
            if (sc.problem(r) != null) continue;
            double v = Math.hypot(dx, dz) / Math.max(1, s.bound()) + sc.slope() * 2 - (r.high() ? Math.min(sc.relief(), 60) / 60.0 : 0)
                    + (r.nearWater() ? Math.min(sc.water(), 240) / 480.0 : 0);
            if (v < bestV) { bestV = v; best = new int[]{x, z}; }
        }
        return best;
    }

    /** True where the generator puts water: a mapped lake or pond, or within a creek or river's channel. */
    public static boolean wet(RegionData d, int x, int z) {
        boolean[] h = {false};
        d.areas(x, z, x, z, id -> { RegionData.Area a = d.areas.get(id); if (!h[0] && a.water && a.poly.contains(x + 0.5, z + 0.5)) h[0] = true; });
        if (h[0]) return true;
        d.lines(x - 16, z - 16, x + 16, z + 16, id -> {
            RegionData.Line l = d.lines.get(id);
            if (h[0] || !l.type.startsWith("waterway:")) return;
            for (int k = 0; k + 1 < l.xs.length; k++)
                if (seg(x + 0.5, z + 0.5, l.xs[k], l.zs[k], l.xs[k + 1], l.zs[k + 1]) <= l.hw) { h[0] = true; return; }
        });
        return h[0];
    }

    static double seg(double px, double pz, double ax, double az, double bx, double bz) {
        double vx = bx - ax, vz = bz - az, l2 = vx * vx + vz * vz;
        double t = l2 == 0 ? 0 : Math.max(0, Math.min(1, ((px - ax) * vx + (pz - az) * vz) / l2));
        return Math.hypot(px - ax - t * vx, pz - az - t * vz);
    }
}
