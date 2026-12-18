package dev.saintsandsins.tools;

import com.wolt.osm.parallelpbf.ParallelBinaryParser;
import com.wolt.osm.parallelpbf.entity.Node;
import com.wolt.osm.parallelpbf.entity.Relation;
import com.wolt.osm.parallelpbf.entity.RelationMember;
import com.wolt.osm.parallelpbf.entity.Way;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.*;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.*;
import java.time.Duration;
import java.util.*;
import java.util.zip.GZIPOutputStream;

/**
 * Builds src/main/resources/dcdata/dc.bin from the Geofabrik District of Columbia
 * OpenStreetMap extract and AWS/Mapzen terrarium elevation tiles. Everything is projected
 * to a local metric grid: 1 unit = 1 metre = 1 Minecraft block, origin at the Washington
 * Monument, +x east, +z south.
 *
 * Usage: RegionDataTool <outDir> <cacheDir>
 */
public final class RegionDataTool {
    /** One city to extract. {@code islands}: if non-empty, only these named islands are land and everything else is dropped. */
    record City(String id, String[] pbfUrls, String pbfName, double s, double w, double n, double e,
                double lat0, double lon0, String outName, Set<String> islands, boolean clipNodes, double elevBase) {}

    static final City DC = new City("dc",
            new String[]{"https://download.geofabrik.de/north-america/us/district-of-columbia-latest.osm.pbf"},
            "district-of-columbia-latest.osm.pbf",
            38.790, -77.125, 38.998, -76.905, 38.889484, -77.035279, "dc.bin", Set.of(), false, 0);
    // Manhattan (plus the small islands of New York County, so the Statue of Liberty has its island).
    static final City NYC = new City("nyc",
            new String[]{"https://download.bbbike.org/osm/bbbike/NewYork/NewYork.osm.pbf",
                    "https://download.geofabrik.de/north-america/us/new-york-latest.osm.pbf"},
            "NewYork.osm.pbf",
            40.684, -74.050, 40.882, -73.905, 40.748440, -73.985664, "nyc.bin",
            Set.of("Manhattan", "Manhattan Island", "Liberty Island", "Ellis Island", "Governors Island", "Roosevelt Island",
                    "Randalls Island", "Randall's Island", "Wards Island", "Randalls and Wards Islands", "U Thant Island", "Mill Rock"), true, 0);
    // High Point and Jamestown, North Carolina. The Piedmont here is 230-300 m above sea level, which would put the
    // ground near the build limit, so elevations are lowered by elevBase (the lowest valleys end up near y 70).
    static final City HP = new City("hp",
            new String[]{"https://download.geofabrik.de/north-america/us/north-carolina-latest.osm.pbf"},
            "north-carolina-latest.osm.pbf",
            35.870, -80.120, 36.070, -79.870, 35.955700, -80.005300, "hp.bin", Set.of(), true, 215);

    // Havana, Cuba: the region Carl and Donut start in on the eighth floor of Dungeon Crawler Carl ("The Eye of the
    // Bedlam Bride"). Old Havana, Centro, Vedado, Miramar and the Morro-Cabana side of the harbour. Only the island of
    // Cuba is land; the Straits of Florida and the harbour are open water.
    static final City HAVANA = new City("havana",
            new String[]{"https://download.geofabrik.de/central-america/cuba-latest.osm.pbf"},
            "cuba-latest.osm.pbf",
            23.070, -82.450, 23.160, -82.300, 23.135200, -82.359700, "havana.bin",
            Set.of("Cuba", "Isla de Cuba"), false, 0);

    // Corinthio (Saints & Sins): the High Country of North Carolina, 1:1 in all three directions. Banner Elk, Sugar
    // Mountain and Grandfather Mountain in the south-west, Blowing Rock in the south-east, and the whole town of Boone
    // with Appalachian State University's campus in the north-east. elevBase NaN = picked automatically, so the lowest
    // valley in the box sits just under y 63.
    static final City CORINTHIO = new City("corinthio",
            new String[]{"https://download.geofabrik.de/north-america/us/north-carolina-latest.osm.pbf"},
            "north-carolina-latest.osm.pbf",
            36.065, -81.905, 36.285, -81.615, 36.175, -81.760, "corinthio.bin", Set.of(), true, Double.NaN);

    static City CITY = CORINTHIO;
    static double elevBase;
    static final List<Object[]> addrPoints = new ArrayList<>();
    static double S, W, N, E, LAT0, LON0;
    static final List<List<double[]>> islandRings = new ArrayList<>();
    static final int TERRAIN_ZOOM = 14;
    static final int ELEV_STEP = 8;
    static final int MAGIC = 0x44433034; // "DC04": DC03 plus per-building facts from city records (NYC PLUTO: class|year|floors|district)

    static double mx, mz;
    static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(30))
            .followRedirects(HttpClient.Redirect.NORMAL).build();

    // node store (PBF nodes arrive sorted by id)
    static long[] nodeId = new long[1 << 20];
    static double[] nodeX = new double[1 << 20], nodeZ = new double[1 << 20];
    static int nodeCount = 0;
    static boolean nodesSorted = true;

    public static void main(String[] args) throws Exception {
        int a0 = 0;
        if (args.length > 2) { CITY = switch (args[0]) { case "nyc" -> NYC; case "hp" -> HP; case "havana" -> HAVANA; case "dc" -> DC; default -> CORINTHIO; }; a0 = 1; }
        S = CITY.s(); W = CITY.w(); N = CITY.n(); E = CITY.e(); LAT0 = CITY.lat0(); LON0 = CITY.lon0();
        Path out = Paths.get(args[a0]);
        Path cache = Paths.get(args[a0 + 1]);
        Files.createDirectories(out);
        Files.createDirectories(cache);
        double phi = Math.toRadians(LAT0);
        mz = 111132.92 - 559.82 * Math.cos(2 * phi) + 1.175 * Math.cos(4 * phi);
        mx = 111412.84 * Math.cos(phi) - 93.5 * Math.cos(3 * phi);

        Path pbf = cache.resolve(CITY.pbfName());
        if (!Files.exists(pbf) || Files.size(pbf) < 1_000_000) {
            IOException last = null;
            for (String url : CITY.pbfUrls()) {
                System.out.println("Downloading " + url);
                HttpRequest req = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofMinutes(30))
                        .header("User-Agent", "minecraft-city-recreation-datatool/0.2").build();
                Path tmp = cache.resolve(CITY.id() + ".pbf.part");
                HttpResponse<Path> r = HTTP.send(req, HttpResponse.BodyHandlers.ofFile(tmp));
                if (r.statusCode() == 200 && Files.size(tmp) > 1_000_000) { Files.move(tmp, pbf, StandardCopyOption.REPLACE_EXISTING); last = null; break; }
                last = new IOException("HTTP " + r.statusCode() + " for " + url);
                System.out.println(last.getMessage());
            }
            if (last != null) throw last;
        }
        System.out.println("OSM extract: " + Files.size(pbf) / 1024 + " KiB");
        Elevation elev = new Elevation(cache.resolve("terrain"));
        elevBase = CITY.elevBase();
        {   // survey the box: report the relief, and pick the base so the lowest ground sits just under y 63
            double[] lo = proj(N, W), hi = proj(S, E);
            double min = 1e9, max = -1e9;
            elevBase = 0;
            for (double z = lo[1]; z <= hi[1]; z += 48)
                for (double x = lo[0]; x <= hi[0]; x += 48) { double v = elev.at(x, z); min = Math.min(min, v); max = Math.max(max, v); }
            if (Double.isNaN(CITY.elevBase())) elevBase = Math.floor(min) - 4;
            else elevBase = CITY.elevBase();
            System.out.printf("elevation %.0f-%.0f m; base %.0f m, so ground spans y %.0f-%.0f%n", min, max, elevBase, 63 + min - elevBase, 63 + max - elevBase);
        }

        Map<String, Integer> strings = new LinkedHashMap<>();
        strings.put("", 0);
        List<Bld> buildings = new ArrayList<>();
        List<Ar> areas = new ArrayList<>();
        List<Ln> lines = new ArrayList<>();
        List<int[]> trees = new ArrayList<>();
        List<Object[]> named = new ArrayList<>();

        // ---- 1. pass one: which ways are members of multipolygon relations? ----
        long[][] mw = {new long[1 << 16]};
        int[] mwn = {0};
        try (InputStream in = new BufferedInputStream(Files.newInputStream(pbf), 1 << 16)) {
            new ParallelBinaryParser(in, 1)
                    .onRelation(r -> {
                        String t = r.getTags().get("type");
                        if (!"multipolygon".equals(t) && !"building".equals(t)) return;
                        for (RelationMember m : r.getMembers()) if (m.getType() == RelationMember.Type.WAY) {
                            if (mwn[0] == mw[0].length) mw[0] = Arrays.copyOf(mw[0], mw[0].length * 2);
                            mw[0][mwn[0]++] = m.getId();
                        }
                    })
                    .parse();
        }
        long[] memberWays = Arrays.copyOf(mw[0], mwn[0]);
        mw[0] = null;
        Arrays.sort(memberWays);
        System.out.println("multipolygon member ways: " + memberWays.length);
        double clipS = S - 0.01, clipN = N + 0.01, clipW = W - 0.01, clipE = E + 0.01;
        // ---- 2. pass two: stream nodes, ways and relations (PBF order: nodes, ways, relations) ----
        Map<Long, double[]> memberGeom = new HashMap<>();
        int[] counts = new int[3];
        try (InputStream in = new BufferedInputStream(Files.newInputStream(pbf), 1 << 16)) {
            new ParallelBinaryParser(in, 1)
                    .onNode(n -> {
                        if (CITY.clipNodes() && (n.getLat() < clipS || n.getLat() > clipN || n.getLon() < clipW || n.getLon() > clipE)) return;
                        addNode(n.getId(), n.getLat(), n.getLon());
                        String hn = n.getTags().get("addr:housenumber"), st = n.getTags().get("addr:street");
                        if (hn != null && st != null) { double[] p = proj(n.getLat(), n.getLon()); addrPoints.add(new Object[]{p[0], p[1], hn + " " + st}); }
                        if ("tree".equals(n.getTags().get("natural"))) {
                            double[] p = proj(n.getLat(), n.getLon());
                            Map<String, String> t = n.getTags();
                            String genus = t.getOrDefault("genus", t.getOrDefault("species", t.getOrDefault("leaf_type", "")));
                            trees.add(new int[]{(int) Math.round(p[0]), (int) Math.round(p[1]), str(strings, genus.toLowerCase(Locale.ROOT))});
                        }
                    })
                    .onWay(w -> {
                        if (counts[1]++ == 0 && !nodesSorted) sortNodes();
                        double[] g = null;
                        if (Arrays.binarySearch(memberWays, w.getId()) >= 0) { g = wayGeom(w); if (g.length >= 4) memberGeom.put(w.getId(), g); }
                        Map<String, String> tags = w.getTags();
                        if (tags.isEmpty()) return;
                        if (g == null) g = wayGeom(w);
                        if (g.length < 4) return;
                        boolean closed = g.length >= 8 && g[0] == g[g.length - 2] && g[1] == g[g.length - 1];
                        handle(tags, closed ? List.of(g) : List.of(), g, elev, buildings, areas, lines, named);
                    })
                    .onRelation(r -> {
                        counts[2]++;
                        Map<String, String> tags = r.getTags();
                        String t = tags.get("type");
                        if (!"multipolygon".equals(t) && !"building".equals(t)) return;
                        List<double[]> parts = new ArrayList<>();
                        for (RelationMember m : r.getMembers()) {
                            if (m.getType() != RelationMember.Type.WAY) continue;
                            double[] g = memberGeom.get(m.getId());
                            if (g != null && g.length >= 4) parts.add(g);
                        }
                        List<double[]> rings = assembleRings(parts);
                        if (!rings.isEmpty()) handle(tags, rings, null, elev, buildings, areas, lines, named);
                    })
                    .parse();
        }
        System.out.printf("nodes=%d ways=%d relations=%d%n", nodeCount, counts[1], counts[2]);
        memberGeom.clear();
        nodeId = null; nodeX = null; nodeZ = null;
        System.out.printf("buildings=%d areas=%d lines=%d trees=%d named=%d%n", buildings.size(), areas.size(), lines.size(), trees.size(), named.size());
        dropOutlinesWithParts(buildings);
        assignAddresses(buildings);
        Path lots = cache.resolve("pluto_mn.csv");
        if (CITY == NYC && Files.exists(lots)) assignLots(buildings, lots);
        Path cama = cache.resolve("dc_cama_res.csv"), points = cache.resolve("dc_address_points.csv");
        if (CITY == DC && Files.exists(cama) && Files.exists(points)) assignCama(buildings, cama, points);
        if (!CITY.islands().isEmpty()) clipToIslands(buildings, areas, lines, trees, named);

        // ---- 3. write ----
        int minX = (int) Math.floor(proj(N, W)[0]), minZ = (int) Math.floor(proj(N, W)[1]);
        int maxX = (int) Math.ceil(proj(S, E)[0]), maxZ = (int) Math.ceil(proj(S, E)[1]);
        for (Bld b : buildings) { str(strings, b.kind); str(strings, b.material); str(strings, b.colour); str(strings, b.roofColour); str(strings, b.roofShape); str(strings, b.name); str(strings, b.addr); str(strings, b.roofLevels); str(strings, b.facts); }
        for (Ar a : areas) { str(strings, a.type); str(strings, a.name); }
        for (Ln l : lines) { str(strings, l.type); str(strings, l.surface); str(strings, l.name); }
        for (Object[] n : named) str(strings, (String) n[0]);

        Path tmp = out.resolve(CITY.outName() + ".tmp");
        try (DataOutputStream d = new DataOutputStream(new BufferedOutputStream(new GZIPOutputStream(Files.newOutputStream(tmp), 1 << 16), 1 << 16))) {
            d.writeInt(MAGIC);
            d.writeDouble(LAT0);
            d.writeDouble(LON0);
            d.writeInt(minX); d.writeInt(minZ); d.writeInt(maxX); d.writeInt(maxZ);
            d.writeInt(strings.size());
            for (String s : strings.keySet()) d.writeUTF(s.length() > 10000 ? s.substring(0, 10000) : s);

            int ew = (maxX - minX) / ELEV_STEP + 2, eh = (maxZ - minZ) / ELEV_STEP + 2;
            d.writeInt(ELEV_STEP); d.writeInt(ew); d.writeInt(eh); d.writeInt(minX); d.writeInt(minZ);
            System.out.println("Sampling elevation " + ew + "x" + eh);
            for (int j = 0; j < eh; j++)
                for (int i = 0; i < ew; i++) {
                    double v = elev.at(minX + i * ELEV_STEP, minZ + j * ELEV_STEP);
                    d.writeShort((short) Math.max(-3000, Math.min(32000, Math.round(v * 10))));
                }

            d.writeInt(buildings.size());
            for (Bld b : buildings) {
                d.writeInt(strings.get(b.kind)); d.writeInt(strings.get(b.material)); d.writeInt(strings.get(b.colour));
                d.writeInt(strings.get(b.roofColour)); d.writeInt(strings.get(b.roofShape)); d.writeInt(strings.get(b.name));
                d.writeInt(strings.get(b.addr)); d.writeInt(strings.get(b.roofLevels)); d.writeShort((int) Math.round(b.levels * 10));
                d.writeInt(strings.get(b.facts));
                d.writeInt((int) Math.round(b.h * 10)); d.writeInt((int) Math.round(b.minH * 10));
                d.writeByte(b.part ? 1 : 0);
                writeRings(d, b.rings);
            }
            d.writeInt(areas.size());
            for (Ar a : areas) {
                d.writeInt(strings.get(a.type)); d.writeInt(strings.get(a.name));
                d.writeInt((int) Math.round(a.level * 10));
                writeRings(d, a.rings);
            }
            d.writeInt(lines.size());
            for (Ln l : lines) {
                d.writeInt(strings.get(l.type)); d.writeInt(strings.get(l.surface)); d.writeInt(strings.get(l.name));
                d.writeInt((int) Math.round(l.width * 10));
                d.writeByte(l.bridge ? 1 : 0);
                d.writeInt((int) Math.round(l.deck * 10));
                writeRing(d, l.pts);
            }
            d.writeInt(trees.size());
            for (int[] t : trees) { d.writeInt(t[0]); d.writeInt(t[1]); d.writeInt(t[2]); }
            d.writeInt(named.size());
            for (Object[] n : named) {
                d.writeInt(strings.get((String) n[0]));
                d.writeInt((int) Math.round((double) n[1]));
                d.writeInt((int) Math.round((double) n[2]));
            }
        }
        Files.move(tmp, out.resolve(CITY.outName()), StandardCopyOption.REPLACE_EXISTING);
        System.out.println("Wrote " + out.resolve(CITY.outName()) + " (" + Files.size(out.resolve(CITY.outName())) / 1024 + " KiB)");
    }

    /** Keeps only what stands on the listed islands; the islands themselves are written as "land" areas. */
    static void clipToIslands(List<Bld> buildings, List<Ar> areas, List<Ln> lines, List<int[]> trees, List<Object[]> named) {
        if (islandRings.isEmpty()) throw new IllegalStateException("none of the islands " + CITY.islands() + " were found in the extract");
        if (!CITY.clipNodes()) {
            // a whole country's coastline: cut each ring down to the city's box first, so land tests stay fast
            double[] lo = proj(N + 0.02, W - 0.02), hi = proj(S - 0.02, E + 0.02);
            for (int i = 0; i < islandRings.size(); i++) {
                List<double[]> cut = new ArrayList<>();
                for (double[] r : islandRings.get(i)) {
                    double[] c = clipRect(r, lo[0], lo[1], hi[0], hi[1]);
                    if (c.length >= 8) cut.add(c);
                }
                islandRings.set(i, cut);
            }
            islandRings.removeIf(List::isEmpty);
            System.out.println("island rings cut to the city: " + islandRings.size());
        }
        List<double[]> bbs = new ArrayList<>();
        for (List<double[]> rs : islandRings) {
            double[] bb = {1e18, 1e18, -1e18, -1e18};
            for (double[] r : rs) { double[] b = bbox(r); bb[0] = Math.min(bb[0], b[0]); bb[1] = Math.min(bb[1], b[1]); bb[2] = Math.max(bb[2], b[2]); bb[3] = Math.max(bb[3], b[3]); }
            bbs.add(bb);
        }
        java.util.function.BiPredicate<Double, Double> onLand = (x, z) -> {
            for (int i = 0; i < islandRings.size(); i++) {
                double[] bb = bbs.get(i);
                if (x < bb[0] - 30 || x > bb[2] + 30 || z < bb[1] - 30 || z > bb[3] + 30) continue;
                if (inside(islandRings.get(i), x, z)) return true;
            }
            return false;
        };
        int b0 = buildings.size(), a0 = areas.size(), l0 = lines.size(), t0 = trees.size();
        // piers and buildings on the waterfront edge sit just off the coastline: test the centroid and a 15 m neighbourhood
        buildings.removeIf(b -> !nearLand(onLand, b.centroid[0], b.centroid[1], 15));
        areas.removeIf(a -> { double[] c = centroid(a.rings.get(0)); return !onLand.test(c[0], c[1]); });
        lines.removeIf(l -> {
            for (int k = 0; k < l.pts.length; k += 2) if (onLand.test(l.pts[k], l.pts[k + 1])) return false;
            return true;
        });
        trees.removeIf(t -> !onLand.test((double) t[0], (double) t[1]));
        named.removeIf(n -> !nearLand(onLand, (double) n[1], (double) n[2], 15));
        for (List<double[]> rs : islandRings) {
            Ar a = new Ar();
            a.type = "land"; a.name = ""; a.level = 0; a.rings = rs;
            areas.add(0, a);
        }
        System.out.printf("Clipped to %d island polygons: buildings %d->%d, areas %d->%d, lines %d->%d, trees %d->%d%n",
                islandRings.size(), b0, buildings.size(), a0, areas.size() - islandRings.size(), l0, lines.size(), t0, trees.size());
    }

    /** Sutherland-Hodgman: a ring (flat x,z pairs) clipped to an axis-aligned box, closed again. */
    static double[] clipRect(double[] ring, double x0, double z0, double x1, double z1) {
        List<double[]> pts = new ArrayList<>();
        int n = ring.length / 2;
        if (n > 1 && ring[0] == ring[2 * n - 2] && ring[1] == ring[2 * n - 1]) n--;
        for (int k = 0; k < n; k++) pts.add(new double[]{ring[2 * k], ring[2 * k + 1]});
        for (int edge = 0; edge < 4 && !pts.isEmpty(); edge++) {
            List<double[]> out = new ArrayList<>();
            for (int k = 0; k < pts.size(); k++) {
                double[] p = pts.get(k), q = pts.get((k + 1) % pts.size());
                boolean pin = insideEdge(p, edge, x0, z0, x1, z1), qin = insideEdge(q, edge, x0, z0, x1, z1);
                if (pin) out.add(p);
                if (pin != qin) out.add(cross(p, q, edge, x0, z0, x1, z1));
            }
            pts = out;
        }
        if (pts.size() < 3) return new double[0];
        double[] r = new double[pts.size() * 2 + 2];
        for (int k = 0; k < pts.size(); k++) { r[2 * k] = pts.get(k)[0]; r[2 * k + 1] = pts.get(k)[1]; }
        r[r.length - 2] = r[0]; r[r.length - 1] = r[1];
        return r;
    }

    static boolean insideEdge(double[] p, int e, double x0, double z0, double x1, double z1) {
        return switch (e) { case 0 -> p[0] >= x0; case 1 -> p[0] <= x1; case 2 -> p[1] >= z0; default -> p[1] <= z1; };
    }

    static double[] cross(double[] p, double[] q, int e, double x0, double z0, double x1, double z1) {
        double v = switch (e) { case 0 -> x0; case 1 -> x1; case 2 -> z0; default -> z1; };
        if (e < 2) { double t = (v - p[0]) / (q[0] - p[0]); return new double[]{v, p[1] + t * (q[1] - p[1])}; }
        double t = (v - p[1]) / (q[1] - p[1]);
        return new double[]{p[0] + t * (q[0] - p[0]), v};
    }

    /** Address points (nodes with addr:housenumber + addr:street) give their address to the building they stand in. */
    static void assignAddresses(List<Bld> buildings) {
        int cell = 50, n = 0;
        Map<Long, List<Bld>> grid = new HashMap<>();
        for (Bld b : buildings) {
            if (b.part) continue;
            double[] bb = bbox(b.rings.get(0));
            for (int cx = (int) Math.floor(bb[0] / cell); cx <= (int) Math.floor(bb[2] / cell); cx++)
                for (int cz = (int) Math.floor(bb[1] / cell); cz <= (int) Math.floor(bb[3] / cell); cz++)
                    grid.computeIfAbsent(((long) cx << 32) ^ (cz & 0xffffffffL), k -> new ArrayList<>()).add(b);
        }
        for (Object[] p : addrPoints) {
            double x = (double) p[0], z = (double) p[1];
            List<Bld> cand = grid.get(((long) (int) Math.floor(x / cell) << 32) ^ ((int) Math.floor(z / cell) & 0xffffffffL));
            if (cand == null) continue;
            for (Bld b : cand) if (b.addr.isEmpty() && inside(b.rings, x, z)) { b.addr = (String) p[2]; n++; break; }
        }
        System.out.println("Address points: " + addrPoints.size() + ", given to " + n + " buildings");
    }

    /**
     * NYC PLUTO tax lots (one row per lot: class, year built, floors, historic district, lat/lon) give their
     * facts to the buildings standing on them: every building outline containing the lot point, or else the
     * nearest building within 12 m of it.
     */
    static void assignLots(List<Bld> buildings, Path csv) throws IOException {
        int cell = 50, n = 0, rows = 0;
        Map<Long, List<Bld>> grid = new HashMap<>();
        for (Bld b : buildings) {
            double[] bb = bbox(b.rings.get(0));
            for (int cx = (int) Math.floor(bb[0] / cell); cx <= (int) Math.floor(bb[2] / cell); cx++)
                for (int cz = (int) Math.floor(bb[1] / cell); cz <= (int) Math.floor(bb[3] / cell); cz++)
                    grid.computeIfAbsent(((long) cx << 32) ^ (cz & 0xffffffffL), k -> new ArrayList<>()).add(b);
        }
        List<String> lines = Files.readAllLines(csv);
        for (int i = 1; i < lines.size(); i++) {
            String[] c = lines.get(i).replace("\"", "").split(",", -1);
            if (c.length < 9 || c[7].isEmpty() || c[8].isEmpty()) continue;
            rows++;
            String cls = c[2], year = c[5].isEmpty() ? "0" : c[5].replaceAll("\\..*", ""), floors = c[4].isEmpty() ? "0" : c[4].replaceAll("\\..*", "");
            String facts = cls + "|" + year + "|" + floors + "|" + (c[6].isEmpty() ? "" : "h");
            double[] p = proj(Double.parseDouble(c[7]), Double.parseDouble(c[8]));
            boolean hit = false;
            Bld nearest = null;
            double nd = 12;
            for (int dx = -1; dx <= 1; dx++)
                for (int dz = -1; dz <= 1; dz++) {
                    List<Bld> cand = grid.get(((long) ((int) Math.floor(p[0] / cell) + dx) << 32) ^ (((int) Math.floor(p[1] / cell) + dz) & 0xffffffffL));
                    if (cand == null) continue;
                    for (Bld b : cand) {
                        if (inside(b.rings, p[0], p[1])) { if (b.facts.isEmpty()) { b.facts = facts; n++; } hit = true; }
                        double d = Math.hypot(b.centroid[0] - p[0], b.centroid[1] - p[1]);
                        if (d < nd && b.facts.isEmpty()) { nd = d; nearest = b; }
                    }
                }
            if (!hit && nearest != null) { nearest.facts = facts; n++; }
        }
        System.out.println("PLUTO lots: " + rows + ", facts given to " + n + " buildings");
    }

    /**
     * D.C. residential assessment records (CAMA: year built, stories, structure, exterior wall, roof, style),
     * keyed by Square-Suffix-Lot, placed through the city's address points (SSL -> lat/lon) and given to the
     * building standing at that point (or the nearest within 10 m). Facts: "DC|year|stories|struct|wall|roof|style".
     */
    static void assignCama(List<Bld> buildings, Path cama, Path points) throws IOException {
        Map<String, List<double[]>> where = new HashMap<>();
        List<String> pl = Files.readAllLines(points);
        for (int i = 1; i < pl.size(); i++) {
            String[] c = pl.get(i).replace("\"", "").split(",", -1);
            if (c.length < 3 || c[1].isEmpty() || c[2].isEmpty()) continue;
            try { where.computeIfAbsent(c[0].trim(), k -> new ArrayList<>()).add(proj(Double.parseDouble(c[1]), Double.parseDouble(c[2]))); } catch (NumberFormatException ignored) { }
        }
        int cell = 50, n = 0, rows = 0, placed = 0;
        Map<Long, List<Bld>> grid = new HashMap<>();
        for (Bld b : buildings) {
            double[] bb = bbox(b.rings.get(0));
            for (int cx = (int) Math.floor(bb[0] / cell); cx <= (int) Math.floor(bb[2] / cell); cx++)
                for (int cz = (int) Math.floor(bb[1] / cell); cz <= (int) Math.floor(bb[3] / cell); cz++)
                    grid.computeIfAbsent(((long) cx << 32) ^ (cz & 0xffffffffL), k -> new ArrayList<>()).add(b);
        }
        List<String> cl = Files.readAllLines(cama);
        for (int i = 1; i < cl.size(); i++) {
            String[] c = cl.get(i).split(",(?=(?:[^\"]*\"[^\"]*\")*[^\"]*$)", -1);
            if (c.length < 7) continue;
            for (int k = 0; k < c.length; k++) c[k] = c[k].replace("\"", "").trim();
            rows++;
            List<double[]> pts = where.get(c[0]);
            if (pts == null) continue;
            placed++;
            String facts = "DC|" + c[1] + "|" + c[2] + "|" + c[4] + "|" + c[5] + "|" + c[6] + "|" + c[3];
            for (double[] p : pts) {
                Bld nearest = null; double nd = 10; boolean hit = false;
                for (int dx = -1; dx <= 1 && !hit; dx++)
                    for (int dz = -1; dz <= 1 && !hit; dz++) {
                        List<Bld> cand = grid.get(((long) ((int) Math.floor(p[0] / cell) + dx) << 32) ^ (((int) Math.floor(p[1] / cell) + dz) & 0xffffffffL));
                        if (cand == null) continue;
                        for (Bld b : cand) {
                            if (b.part) continue;
                            if (inside(b.rings, p[0], p[1])) { if (b.facts.isEmpty()) { b.facts = facts; n++; } hit = true; break; }
                            double d = Math.hypot(b.centroid[0] - p[0], b.centroid[1] - p[1]);
                            if (d < nd && b.facts.isEmpty()) { nd = d; nearest = b; }
                        }
                    }
                if (!hit && nearest != null) { nearest.facts = facts; n++; }
            }
        }
        System.out.println("CAMA records: " + rows + ", located " + placed + ", facts given to " + n + " buildings");
    }

    static boolean nearLand(java.util.function.BiPredicate<Double, Double> onLand, double x, double z, double r) {
        if (onLand.test(x, z)) return true;
        for (int k = 0; k < 8; k++) {
            double ang = k * Math.PI / 4;
            if (onLand.test(x + Math.cos(ang) * r, z + Math.sin(ang) * r)) return true;
        }
        return false;
    }

    static void handle(Map<String, String> tags, List<double[]> rings, double[] polyline, Elevation elev,
                       List<Bld> buildings, List<Ar> areas, List<Ln> lines, List<Object[]> named) {
        String place = tags.get("place");
        if (!rings.isEmpty() && ("island".equals(place) || "islet".equals(place)) && CITY.islands().contains(tags.getOrDefault("name", ""))) {
            islandRings.add(rings);
            System.out.println("island: " + tags.get("name") + " (" + rings.size() + " rings)");
        }
        // with every node kept (so a whole island's outline survives), drop everything else outside the city
        if (!CITY.clipNodes() && !CITY.islands().isEmpty()) {
            double[] lo = proj(N + 0.01, W - 0.01), hi = proj(S - 0.01, E + 0.01);
            boolean inside = false;
            for (double[] r : polyline != null ? List.of(polyline) : rings) {
                for (int k = 0; k + 1 < r.length && !inside; k += 2)
                    inside = r[k] >= lo[0] && r[k] <= hi[0] && r[k + 1] >= lo[1] && r[k + 1] <= hi[1];
                if (inside) break;
            }
            if (!inside) return;
        }
        boolean isBuilding = (tags.containsKey("building") && !"no".equals(tags.get("building")))
                || (tags.containsKey("building:part") && !"no".equals(tags.get("building:part")));
        if (isBuilding && !rings.isEmpty()) {
            String loc = tags.getOrDefault("location", "");
            if (loc.equals("underground") || tags.getOrDefault("layer", "0").startsWith("-")) return;
            Bld b = new Bld();
            b.part = !tags.containsKey("building") || "no".equals(tags.get("building"));
            String kind = b.part ? tags.get("building:part") : tags.get("building");
            b.kind = kind;
            double h = parseLen(tags.get("height"));
            double minH = parseLen(tags.get("min_height"));
            double levels = parseLen(tags.get("building:levels"));
            double minLevel = parseLen(tags.get("building:min_level"));
            if (Double.isNaN(h) && !Double.isNaN(levels)) h = levels * 3.3 + (b.part ? 0 : 1.0);
            if (Double.isNaN(h)) h = defaultHeight(kind);
            if (Double.isNaN(minH) && !Double.isNaN(minLevel)) minH = minLevel * 3.3;
            if (Double.isNaN(minH)) minH = 0;
            if ("roof".equals(kind) && minH == 0) minH = Math.max(0, h - 1.5);
            if (h > 560) h = 560;
            b.h = h;
            b.minH = Math.max(0, Math.min(minH, h - 1));
            b.material = nz(tags.get("building:material"));
            b.colour = nz(tags.get("building:colour"));
            b.roofColour = nz(tags.get("roof:colour"));
            b.roofShape = nz(tags.get("roof:shape"));
            b.name = nz(tags.get("name"));
            String hn = tags.get("addr:housenumber"), st = tags.get("addr:street");
            b.addr = hn != null && st != null ? hn + " " + st : "";
            b.levels = Double.isNaN(levels) ? 0 : levels;
            b.roofLevels = nz(tags.get("roof:levels"));
            b.rings = rings;
            b.centroid = centroid(rings.get(0));
            buildings.add(b);
            if (!b.name.isEmpty()) named.add(new Object[]{b.name, b.centroid[0], b.centroid[1]});
            return;
        }

        // mountain rivers and creeks: channels at the height of the land they run through
        String ww = tags.get("waterway");
        if (polyline != null && ww != null && Set.of("river", "stream", "canal").contains(ww)
                && tags.getOrDefault("tunnel", "no").equals("no") && !"yes".equals(tags.get("intermittent"))) {
            Ln l = new Ln();
            l.type = "waterway:" + ww;
            l.surface = "";
            l.name = nz(tags.get("name"));
            double wd = parseLen(tags.get("width"));
            l.width = Double.isNaN(wd) ? 0 : wd;
            l.pts = polyline;
            lines.add(l);
            return;
        }

        String hw = tags.get("highway");
        String rw = tags.get("railway");
        if (polyline != null && (hw != null || rw != null) && !"yes".equals(tags.get("area"))) {
            if (hw != null && Set.of("proposed", "construction", "platform", "corridor", "elevator", "bus_stop", "abandoned", "raceway", "razed").contains(hw)) return;
            if (rw != null && hw == null && !Set.of("rail", "light_rail", "tram", "subway", "narrow_gauge").contains(rw)) return;
            String tun = tags.getOrDefault("tunnel", "no");
            if (!tun.equals("no") || "yes".equals(tags.get("indoor")) || "yes".equals(tags.get("covered"))) return;
            if (tags.getOrDefault("layer", "0").startsWith("-")) return;
            Ln l = new Ln();
            l.type = hw != null ? "highway:" + hw : "railway:" + rw;
            l.surface = nz(tags.get("surface"));
            l.name = nz(tags.get("name"));
            double wd = parseLen(tags.get("width"));
            if (Double.isNaN(wd)) {
                double lanes = parseLen(tags.get("lanes"));
                if (!Double.isNaN(lanes) && hw != null) wd = lanes * 3.4;
            }
            l.width = Double.isNaN(wd) ? 0 : wd;
            l.bridge = !tags.getOrDefault("bridge", "no").equals("no");
            if (l.bridge) {
                double e1 = elev.at(polyline[0], polyline[1]);
                double e2 = elev.at(polyline[polyline.length - 2], polyline[polyline.length - 1]);
                double layer = parseLen(tags.get("layer"));
                l.deck = Math.max(e1, e2) + (Double.isNaN(layer) ? 0 : Math.max(0, layer - 1) * 5);
            }
            l.pts = polyline;
            lines.add(l);
            return;
        }

        String at = areaType(tags);
        if (at != null && !rings.isEmpty()) {
            Ar a = new Ar();
            a.type = at;
            a.rings = rings;
            double lvl = Double.POSITIVE_INFINITY;
            for (double[] r : rings) for (int k = 0; k < r.length; k += 2) lvl = Math.min(lvl, elev.at(r[k], r[k + 1]));
            if (Double.isInfinite(lvl)) lvl = 0;   // rivers too sit at the lowest ground along their banks
            a.level = lvl;
            a.name = nz(tags.get("name"));
            areas.add(a);
            if (!a.name.isEmpty()) {
                double[] c = centroid(rings.get(0));
                named.add(new Object[]{a.name, c[0], c[1]});
            }
        }
    }

    // ------------------------------------------------------------------ nodes

    static void addNode(long id, double lat, double lon) {
        if (nodeCount == nodeId.length) {
            int n = nodeId.length * 2;
            nodeId = Arrays.copyOf(nodeId, n); nodeX = Arrays.copyOf(nodeX, n); nodeZ = Arrays.copyOf(nodeZ, n);
        }
        if (nodeCount > 0 && id < nodeId[nodeCount - 1]) nodesSorted = false;
        double[] p = proj(lat, lon);
        nodeId[nodeCount] = id; nodeX[nodeCount] = p[0]; nodeZ[nodeCount] = p[1];
        nodeCount++;
    }

    static void sortNodes() {
        Integer[] idx = new Integer[nodeCount];
        for (int i = 0; i < nodeCount; i++) idx[i] = i;
        Arrays.sort(idx, Comparator.comparingLong(i -> nodeId[i]));
        long[] a = new long[nodeCount]; double[] b = new double[nodeCount], c = new double[nodeCount];
        for (int i = 0; i < nodeCount; i++) { a[i] = nodeId[idx[i]]; b[i] = nodeX[idx[i]]; c[i] = nodeZ[idx[i]]; }
        nodeId = a; nodeX = b; nodeZ = c;
    }

    static double[] wayGeom(Way w) {
        List<Long> ids = w.getNodes();
        double[] out = new double[ids.size() * 2];
        int n = 0;
        for (long id : ids) {
            int i = Arrays.binarySearch(nodeId, 0, nodeCount, id);
            if (i < 0) continue; // node outside the extract
            out[n++] = nodeX[i];
            out[n++] = nodeZ[i];
        }
        return n == out.length ? out : Arrays.copyOf(out, n);
    }

    /** Joins multipolygon member ways into closed rings (role is ignored: even-odd fill handles holes). */
    static List<double[]> assembleRings(List<double[]> parts) {
        List<double[]> closed = new ArrayList<>();
        List<double[]> open = new ArrayList<>();
        for (double[] g : parts) {
            if (g.length >= 8 && g[0] == g[g.length - 2] && g[1] == g[g.length - 1]) closed.add(g);
            else open.add(g);
        }
        while (!open.isEmpty()) {
            double[] cur = open.remove(open.size() - 1);
            boolean grew = true;
            while (grew && !(cur[0] == cur[cur.length - 2] && cur[1] == cur[cur.length - 1])) {
                grew = false;
                for (int i = 0; i < open.size(); i++) {
                    double[] o = open.get(i);
                    double ex = cur[cur.length - 2], ez = cur[cur.length - 1];
                    if (o[0] == ex && o[1] == ez) cur = concat(cur, o);
                    else if (o[o.length - 2] == ex && o[o.length - 1] == ez) cur = concat(cur, reverse(o));
                    else continue;
                    open.remove(i);
                    grew = true;
                    break;
                }
            }
            // a chain that never closes lost member ways outside the extract: closing it with a straight line would cut a
            // false edge across the land (a 15 km band of "river" over the hills, for one), so it is dropped
            if (cur.length >= 8 && cur[0] == cur[cur.length - 2] && cur[1] == cur[cur.length - 1]) closed.add(cur);
        }
        return closed;
    }

    static double[] concat(double[] a, double[] b) {
        double[] r = Arrays.copyOf(a, a.length + b.length - 2);
        System.arraycopy(b, 2, r, a.length, b.length - 2);
        return r;
    }

    static double[] reverse(double[] a) {
        double[] r = new double[a.length];
        for (int i = 0; i < a.length; i += 2) { r[a.length - 2 - i] = a[i]; r[a.length - 1 - i] = a[i + 1]; }
        return r;
    }

    static String areaType(Map<String, String> t) {
        String nat = t.getOrDefault("natural", ""), lu = t.getOrDefault("landuse", ""), le = t.getOrDefault("leisure", "");
        String water = t.getOrDefault("water", "");
        if ("riverbank".equals(t.get("waterway"))) return "river";
        if (nat.equals("water") || (!water.isEmpty() && !nat.isEmpty()) || lu.equals("reservoir") || lu.equals("basin") || le.equals("swimming_pool")) {
            if (water.equals("river") || water.equals("canal")) return "river";
            String name = t.getOrDefault("name", "");
            if (name.contains("Potomac") || name.contains("Anacostia") || name.contains("Washington Channel") || name.contains("Tidal Basin")
                    || name.contains("Hudson") || name.contains("East River") || name.contains("Harlem River") || name.contains("Upper New York Bay")) return "river";
            if (le.equals("swimming_pool")) return "pool";
            return "water";
        }
        if (nat.equals("wood") || lu.equals("forest")) return "wood";
        if (nat.equals("scrub")) return "scrub";
        if (nat.equals("sand") || nat.equals("beach")) return "sand";
        if (nat.equals("wetland")) return "wetland";
        if (nat.equals("bare_rock")) return "rock";
        if (le.equals("pitch") || le.equals("track")) return "pitch";
        if (le.equals("golf_course")) return "golf";
        if (lu.equals("cemetery")) return "cemetery";
        if (le.equals("park") || le.equals("garden") || le.equals("playground") || le.equals("nature_reserve") || le.equals("common") || le.equals("dog_park")
                || lu.equals("grass") || lu.equals("meadow") || lu.equals("recreation_ground") || lu.equals("village_green") || nat.equals("grassland")) return "grass";
        if (lu.equals("flowerbed")) return "flowerbed";
        if ("parking".equals(t.get("amenity"))) return "parking";
        if (t.containsKey("area:highway") || "pedestrian".equals(t.get("highway")) || "square".equals(t.get("place"))) return "plaza";
        if ("bridge".equals(t.get("man_made"))) return "bridge";
        // the High Country: Fraser fir Christmas-tree farms, hay fields, and the built-up parts of town
        if (lu.equals("orchard") || lu.equals("plant_nursery")) return "treefarm";
        if (lu.equals("farmland") || lu.equals("farmyard") || lu.equals("allotments")) return "farm";
        if (Set.of("residential", "commercial", "retail", "industrial", "education", "institutional", "religious", "construction", "railway", "garages")
                .contains(lu) || "university".equals(t.get("amenity")) || "college".equals(t.get("amenity")) || "school".equals(t.get("amenity"))) return "developed";
        return null;
    }

    static double defaultHeight(String kind) {
        if (kind == null) return 10;
        switch (kind) {
            case "house": case "detached": case "semidetached_house": case "terrace": case "residential": return 10;
            case "garage": case "garages": case "shed": case "hut": case "carport": case "kiosk": case "cabin": case "toilets": return 3.5;
            case "roof": return 5;
            case "apartments": case "dormitory": return 20;
            case "commercial": case "office": case "retail": case "hotel": case "government": case "civic": return 22;
            case "church": case "cathedral": case "chapel": return 15;
            case "school": case "university": case "college": return 14;
            case "industrial": case "warehouse": return 9;
            case "service": case "transformer_tower": return 4;
            default: return 10;
        }
    }

    static double parseLen(String s) {
        if (s == null) return Double.NaN;
        s = s.trim().toLowerCase(Locale.ROOT).replace(',', '.');
        try {
            if (s.contains("'") || s.endsWith("ft")) {
                String[] p = s.replace("ft", "'").replace("\"", "").split("'");
                double feet = Double.parseDouble(p[0].trim());
                double inch = p.length > 1 && !p[1].isBlank() ? Double.parseDouble(p[1].trim()) : 0;
                return (feet + inch / 12.0) * 0.3048;
            }
            s = s.replace("m", "").trim();
            int semi = s.indexOf(';');
            if (semi > 0) s = s.substring(0, semi);
            return Double.parseDouble(s);
        } catch (Exception e) {
            return Double.NaN;
        }
    }

    static void dropOutlinesWithParts(List<Bld> buildings) {
        int cell = 100;
        Map<Long, List<Bld>> grid = new HashMap<>();
        for (Bld b : buildings) {
            if (b.part) continue;
            double[] bb = bbox(b.rings.get(0));
            for (int cx = (int) Math.floor(bb[0] / cell); cx <= (int) Math.floor(bb[2] / cell); cx++)
                for (int cz = (int) Math.floor(bb[1] / cell); cz <= (int) Math.floor(bb[3] / cell); cz++)
                    grid.computeIfAbsent(((long) cx << 32) ^ (cz & 0xffffffffL), k -> new ArrayList<>()).add(b);
        }
        int dropped = 0;
        for (Bld p : buildings) {
            if (!p.part) continue;
            double[] c = p.centroid;
            List<Bld> cand = grid.get(((long) (int) Math.floor(c[0] / cell) << 32) ^ ((int) Math.floor(c[1] / cell) & 0xffffffffL));
            if (cand == null) continue;
            for (Bld o : cand) if (!o.hasParts && inside(o.rings, c[0], c[1])) { o.hasParts = true; dropped++; }
        }
        buildings.removeIf(b -> b.hasParts);
        System.out.println("Dropped " + dropped + " outlines that have building:part pieces");
    }

    static boolean inside(List<double[]> rings, double x, double z) {
        boolean in = false;
        for (double[] r : rings)
            for (int i = 0, j = r.length - 2; i < r.length; j = i, i += 2) {
                double xi = r[i], zi = r[i + 1], xj = r[j], zj = r[j + 1];
                if ((zi > z) != (zj > z) && x < (xj - xi) * (z - zi) / (zj - zi) + xi) in = !in;
            }
        return in;
    }

    static double[] bbox(double[] r) {
        double a = 1e18, b = 1e18, c = -1e18, d = -1e18;
        for (int i = 0; i < r.length; i += 2) { a = Math.min(a, r[i]); b = Math.min(b, r[i + 1]); c = Math.max(c, r[i]); d = Math.max(d, r[i + 1]); }
        return new double[]{a, b, c, d};
    }

    static double[] centroid(double[] r) {
        double a = 0, cx = 0, cz = 0;
        for (int i = 0, j = r.length - 2; i < r.length; j = i, i += 2) {
            double f = r[j] * r[i + 1] - r[i] * r[j + 1];
            a += f; cx += (r[j] + r[i]) * f; cz += (r[j + 1] + r[i + 1]) * f;
        }
        if (Math.abs(a) < 1e-6) {
            double[] bb = bbox(r);
            return new double[]{(bb[0] + bb[2]) / 2, (bb[1] + bb[3]) / 2};
        }
        return new double[]{cx / (3 * a), cz / (3 * a)};
    }

    static void writeRings(DataOutputStream d, List<double[]> rings) throws IOException {
        d.writeShort(rings.size());
        for (double[] r : rings) writeRing(d, r);
    }

    /** Points stored as decimetre ints. */
    static void writeRing(DataOutputStream d, double[] r) throws IOException {
        d.writeInt(r.length / 2);
        for (double v : r) d.writeInt((int) Math.round(v * 10));
    }

    static double[] proj(double lat, double lon) {
        return new double[]{(lon - LON0) * mx, (LAT0 - lat) * mz};
    }

    static int str(Map<String, Integer> m, String s) {
        if (s == null) s = "";
        Integer i = m.get(s);
        if (i == null) { i = m.size(); m.put(s, i); }
        return i;
    }

    static String nz(String s) { return s == null ? "" : s; }

    static final class Bld {
        String kind, material, colour, roofColour, roofShape, name, addr = "", roofLevels = "", facts = "";
        double h, minH, levels;
        boolean part, hasParts;
        List<double[]> rings;
        double[] centroid;
    }

    static final class Ar { String type, name; double level; List<double[]> rings; }

    static final class Ln { String type, surface, name; double width, deck; boolean bridge; double[] pts; }

    // ------------------------------------------------------------------ elevation

    /** Terrarium tiles: elevation = (R*256 + G + B/256) - 32768 metres. */
    static final class Elevation {
        final Path dir;
        final Map<Long, int[]> tiles = new HashMap<>();
        final double n = 1 << TERRAIN_ZOOM;

        Elevation(Path dir) throws IOException {
            this.dir = dir;
            Files.createDirectories(dir);
        }

        double at(double x, double z) {
            double lat = LAT0 - z / mz, lon = LON0 + x / mx;
            double px = (lon + 180) / 360 * n * 256;
            double latR = Math.toRadians(lat);
            double py = (1 - Math.log(Math.tan(latR) + 1 / Math.cos(latR)) / Math.PI) / 2 * n * 256;
            int x0 = (int) Math.floor(px - 0.5), y0 = (int) Math.floor(py - 0.5);
            double fx = px - 0.5 - x0, fy = py - 0.5 - y0;
            double a = pix(x0, y0), b = pix(x0 + 1, y0), c = pix(x0, y0 + 1), d = pix(x0 + 1, y0 + 1);
            double v = (a * (1 - fx) + b * fx) * (1 - fy) + (c * (1 - fx) + d * fx) * fy;
            return Double.isNaN(v) ? 0 : v - elevBase;
        }

        double pix(int gx, int gy) {
            int tx = Math.floorDiv(gx, 256), ty = Math.floorDiv(gy, 256);
            int[] t = tile(tx, ty);
            if (t == null) return 0;
            int rgb = t[Math.floorMod(gy, 256) * 256 + Math.floorMod(gx, 256)];
            int r = (rgb >> 16) & 255, g = (rgb >> 8) & 255, b = rgb & 255;
            return (r * 256 + g + b / 256.0) - 32768;
        }

        int[] tile(int tx, int ty) {
            long key = ((long) tx << 32) ^ (ty & 0xffffffffL);
            if (tiles.containsKey(key)) return tiles.get(key);
            int[] data = null;
            try {
                Path f = dir.resolve(TERRAIN_ZOOM + "_" + tx + "_" + ty + ".png");
                if (!Files.exists(f)) {
                    String url = "https://s3.amazonaws.com/elevation-tiles-prod/terrarium/" + TERRAIN_ZOOM + "/" + tx + "/" + ty + ".png";
                    HttpRequest req = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofMinutes(2))
                            .header("User-Agent", "dc-minecraft-recreation-datatool/0.1").build();
                    HttpResponse<byte[]> resp = HTTP.send(req, HttpResponse.BodyHandlers.ofByteArray());
                    if (resp.statusCode() != 200) throw new IOException("HTTP " + resp.statusCode() + " " + url);
                    Files.write(f, resp.body());
                    System.out.println("terrain tile " + tx + "," + ty);
                }
                BufferedImage img = ImageIO.read(f.toFile());
                data = img.getRGB(0, 0, 256, 256, null, 0, 256);
            } catch (Exception e) {
                System.out.println("terrain tile " + tx + "," + ty + " unavailable: " + e.getMessage());
            }
            tiles.put(key, data);
            return data;
        }
    }
}
