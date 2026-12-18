package dev.saintsandsins.world;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Notes and terrain edits made in the Corinthio map editor (gradlew corinthioMap), from map-edits.json. A server's own
 * {@code <game dir>/corinthio/map-edits.json} wins over the copy built into the mod. Terrain brush strokes are replayed
 * on the elevation grid exactly as the editor does (map.js applyOp), so the game's ground matches the map.
 */
public final class MapEdits {
    private MapEdits() {}

    private static final Logger LOG = LoggerFactory.getLogger("saintsandsins");

    public record Marker(String name, String kind, String note, int x, int z) {}

    /** The editor's markers, for features that want them (waypoints, quest locations). */
    public static final List<Marker> MARKERS = new ArrayList<>();

    /**
     * A world feature drawn in the editor: a castle, village, dungeon... held by a faction.
     * {@code type} is a feature-type id from the editor's legend.js; {@code faction} is a
     * {@link dev.saintsandsins.Faction} id, or "none" / "contested". The outline is {@code xs}/{@code zs}.
     */
    public record Feature(String name, String type, String faction, String note, int[] xs, int[] zs) {
        public boolean contains(double x, double z) {
            boolean c = false;
            for (int i = 0, j = xs.length - 1; i < xs.length; j = i++)
                if ((zs[i] > z) != (zs[j] > z) && x < (double) (xs[j] - xs[i]) * (z - zs[i]) / (zs[j] - zs[i]) + xs[i]) c = !c;
            return c;
        }
        /** Area in square blocks (shoelace), so the smallest feature under a spot can win. */
        public double area() { double s = 0; for (int i = 0, j = xs.length - 1; i < xs.length; j = i++) s += (double) xs[j] * zs[i] - (double) xs[i] * zs[j]; return Math.abs(s) / 2; }
        public int centerX() { long s = 0; for (int v : xs) s += v; return (int) (s / xs.length); }
        public int centerZ() { long s = 0; for (int v : zs) s += v; return (int) (s / zs.length); }
    }

    /** The editor's world features (territories, settlements, dungeons) with their allegiance. */
    public static final List<Feature> FEATURES = new ArrayList<>();

    /** Realms: editor areas whose kind is "realm:<faction id>" (type "realm"). They are the zones; features are subzones. */
    public static final List<Feature> REALMS = new ArrayList<>();
    public static final List<Feature> ROADS = new ArrayList<>();

    /** The smallest world feature at this block column, if any, so a castle inside a town wins over the town. */
    public static Feature featureAt(double x, double z) { return smallest(FEATURES, x, z); }

    /** The realm at this block column, if any. */
    public static Feature realmAt(double x, double z) { return smallest(REALMS, x, z); }

    private static Feature smallest(List<Feature> l, double x, double z) {
        Feature best = null;
        for (Feature f : l) if (f.contains(x, z) && (best == null || f.area() < best.area())) best = f;
        return best;
    }

    static void apply(RegionData d) {
        JsonObject o = read();
        if (o == null) return;
        MARKERS.clear();
        FEATURES.clear();
        REALMS.clear();
        ROADS.clear();
        if (o.get("shapes") instanceof JsonArray ss)
            for (JsonElement e : ss) {
                JsonObject s = e.getAsJsonObject();
                String kind = str(s, "kind");
                if (kind.equals("road") && s.get("pts") instanceof JsonArray rp && rp.size() >= 2) {
                    int[] xs = new int[rp.size()], zs = new int[rp.size()];
                    for (int k = 0; k < xs.length; k++) { JsonArray p = rp.get(k).getAsJsonArray(); xs[k] = p.get(0).getAsInt(); zs[k] = p.get(1).getAsInt(); }
                    ROADS.add(new Feature(str(s, "name"), "road", "none", str(s, "note"), xs, zs));
                    continue;
                }
                if (!kind.startsWith("realm:") || !(s.get("pts") instanceof JsonArray pts) || pts.size() < 3) continue;
                int[] xs = new int[pts.size()], zs = new int[pts.size()];
                for (int k = 0; k < xs.length; k++) { JsonArray p = pts.get(k).getAsJsonArray(); xs[k] = p.get(0).getAsInt(); zs[k] = p.get(1).getAsInt(); }
                REALMS.add(new Feature(str(s, "name"), "realm", kind.substring(6), str(s, "note"), xs, zs));
            }
        if (o.get("markers") instanceof JsonArray ms)
            for (JsonElement e : ms) {
                JsonObject m = e.getAsJsonObject();
                MARKERS.add(new Marker(str(m, "name"), str(m, "kind"), str(m, "note"), m.get("x").getAsInt(), m.get("z").getAsInt()));
            }
        if (o.get("features") instanceof JsonArray fs)
            for (JsonElement e : fs) {
                JsonObject f = e.getAsJsonObject();
                if (!(f.get("pts") instanceof JsonArray pts) || pts.size() < 3) continue;
                int[] xs = new int[pts.size()], zs = new int[pts.size()];
                for (int k = 0; k < xs.length; k++) {
                    JsonArray p = pts.get(k).getAsJsonArray();
                    xs[k] = p.get(0).getAsInt(); zs[k] = p.get(1).getAsInt();
                }
                String fac = str(f, "faction");
                FEATURES.add(new Feature(str(f, "name"), str(f, "type"), fac.isEmpty() ? "none" : fac, str(f, "note"), xs, zs));
            }
        int n = 0;
        if (d.elev != null && o.get("terrain") instanceof JsonArray ops && !ops.isEmpty()) {
            // work in doubles over the edited box only, then round back to decimetres
            int i0 = Integer.MAX_VALUE, j0 = Integer.MAX_VALUE, i1 = Integer.MIN_VALUE, j1 = Integer.MIN_VALUE;
            List<double[]> list = new ArrayList<>(ops.size());
            for (JsonElement e : ops) {
                JsonObject op = e.getAsJsonObject();
                String t = str(op, "t");
                int type = "rlfs".indexOf(t.isEmpty() ? '?' : t.charAt(0));
                if (type < 0) continue;
                double x = op.get("x").getAsDouble(), z = op.get("z").getAsDouble(), r = op.get("r").getAsDouble(), a = op.get("a").getAsDouble();
                double y = op.has("y") ? op.get("y").getAsDouble() : 0;
                list.add(new double[]{type, x, z, r, a, y});
                i0 = Math.min(i0, (int) Math.floor((x - r - d.eOx) / d.eStep) - 1);
                i1 = Math.max(i1, (int) Math.ceil((x + r - d.eOx) / d.eStep) + 1);
                j0 = Math.min(j0, (int) Math.floor((z - r - d.eOz) / d.eStep) - 1);
                j1 = Math.max(j1, (int) Math.ceil((z + r - d.eOz) / d.eStep) + 1);
            }
            i0 = Math.max(0, i0); j0 = Math.max(0, j0); i1 = Math.min(d.eW - 1, i1); j1 = Math.min(d.eH - 1, j1);
            if (i0 <= i1 && j0 <= j1) {
                Grid g = new Grid(d, i0, j0, i1, j1);
                for (double[] op : list) { g.apply(op); n++; }
                g.writeBack();
            }
        }
        LOG.info("[Corinthio] map edits: {} markers, {} shapes ({} realms), {} world features, {} terrain strokes", MARKERS.size(),
                o.get("shapes") instanceof JsonArray s ? s.size() : 0, REALMS.size(), FEATURES.size(), n);
    }

    private static String str(JsonObject o, String k) {
        JsonElement e = o.get(k);
        return e == null || e.isJsonNull() ? "" : e.getAsString();
    }

    private static JsonObject read() {
        try {
            Path own = FabricLoader.getInstance().getGameDir().resolve("corinthio").resolve("map-edits.json");
            if (Files.isRegularFile(own)) {
                try (Reader r = Files.newBufferedReader(own, StandardCharsets.UTF_8)) { return JsonParser.parseReader(r).getAsJsonObject(); }
            }
            try (InputStream in = MapEdits.class.getResourceAsStream("/corinthio/map-edits.json")) {
                if (in == null) return null;
                return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            }
        } catch (Exception e) {
            LOG.error("[Corinthio] could not read map-edits.json; ignoring it", e);
            return null;
        }
    }

    /** The edited part of the elevation grid, in double precision (decimetres), as the editor keeps it. */
    private static final class Grid {
        final RegionData d;
        final int i0, j0, w, h;
        final double[] v;

        Grid(RegionData d, int i0, int j0, int i1, int j1) {
            this.d = d; this.i0 = i0; this.j0 = j0; this.w = i1 - i0 + 1; this.h = j1 - j0 + 1;
            v = new double[w * h];
            for (int j = 0; j < h; j++) for (int i = 0; i < w; i++) v[j * w + i] = d.elev[(j + j0) * d.eW + i + i0];
        }

        void apply(double[] op) {
            int type = (int) op[0];
            double ox = op[1], oz = op[2], r = op[3], a = op[4];
            int a0 = Math.max(0, (int) Math.floor((ox - r - d.eOx) / d.eStep)), a1 = Math.min(d.eW - 1, (int) Math.ceil((ox + r - d.eOx) / d.eStep));
            int b0 = Math.max(0, (int) Math.floor((oz - r - d.eOz) / d.eStep)), b1 = Math.min(d.eH - 1, (int) Math.ceil((oz + r - d.eOz) / d.eStep));
            if (a0 > a1 || b0 > b1) return;
            double[] snap = null;
            int sa0 = 0, sb0 = 0, sw = 0;
            if (type == 3) {
                sa0 = Math.max(0, a0 - 1); sb0 = Math.max(0, b0 - 1);
                int sa1 = Math.min(d.eW - 1, a1 + 1), sb1 = Math.min(d.eH - 1, b1 + 1);
                sw = sa1 - sa0 + 1;
                snap = new double[sw * (sb1 - sb0 + 1)];
                for (int j = sb0; j <= sb1; j++) for (int i = sa0; i <= sa1; i++) snap[(j - sb0) * sw + (i - sa0)] = get(i, j);
            }
            double target = (op[5] - RegionData.SEA) * 10;
            for (int j = b0; j <= b1; j++)
                for (int i = a0; i <= a1; i++) {
                    double dist = Math.hypot(d.eOx + (double) i * d.eStep - ox, d.eOz + (double) j * d.eStep - oz);
                    if (dist >= r) continue;
                    double t = 1 - dist / r, wt = t * t * (3 - 2 * t), cur = get(i, j);
                    switch (type) {
                        case 0 -> set(i, j, cur + a * 10 * wt);
                        case 1 -> set(i, j, cur - a * 10 * wt);
                        case 2 -> set(i, j, cur + (target - cur) * wt * a);
                        default -> {
                            double s = 0;
                            int n = 0;
                            for (int dj = -1; dj <= 1; dj++)
                                for (int di = -1; di <= 1; di++) {
                                    int ii = i + di, jj = j + dj;
                                    if (ii < 0 || jj < 0 || ii >= d.eW || jj >= d.eH) continue;
                                    s += snap[(jj - sb0) * sw + (ii - sa0)];
                                    n++;
                                }
                            set(i, j, cur + (s / n - cur) * wt * a);
                        }
                    }
                }
        }

        double get(int i, int j) {
            int x = i - i0, z = j - j0;
            if (x < 0 || z < 0 || x >= w || z >= h) return d.elev[j * d.eW + i];   // outside the edited box: untouched
            return v[z * w + x];
        }

        void set(int i, int j, double val) {
            int x = i - i0, z = j - j0;
            if (x >= 0 && z >= 0 && x < w && z < h) v[z * w + x] = val;
        }

        void writeBack() {
            for (int j = 0; j < h; j++)
                for (int i = 0; i < w; i++)
                    d.elev[(j + j0) * d.eW + i + i0] = (short) Math.max(-3000, Math.min(32000, Math.round(v[j * w + i])));
        }
    }
}
