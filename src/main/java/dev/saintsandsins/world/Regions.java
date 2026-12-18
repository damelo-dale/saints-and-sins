package dev.saintsandsins.world;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * Local building styles for four places studied on the ground (Street View, December 2026): Valle Crucis, Blowing
 * Rock, Banner Elk and Sugar Mountain. Each keeps its real footprints, storeys and street layout and its real
 * materials, recast as a medieval town would build them:
 * <ul>
 * <li>Valle Crucis: white clapboard and grey tin roofs become limewashed timber under dark slate; weathered plank
 * stores; red board barns; the fieldstone church; packed-earth lanes.</li>
 * <li>Blowing Rock: the Tudor-revival main street (timber gables over fieldstone) becomes true timber framing over
 * river-rock ground storeys; chestnut-bark-shingle cottages in bark; granite churches with bell towers; cobbled
 * streets and brick walks.</li>
 * <li>Banner Elk: Lees-McRae's native-stone halls become the Collegium of the Elders in fieldstone under slate; the
 * crossroads' board shops on brick piers keep their green roofs (weathered copper); cobbled streets, brick walks.</li>
 * <li>Sugar Mountain: steep-roofed chalets among the hemlocks become timber lodges on mossy stone; the ten-storey
 * condominium on the summit becomes a crenellated stone keep; gravel roads.</li>
 * </ul>
 * Buildings the map lacks (the Mast store, its barn, the stone churches, the Mast farmhouse) are added at their
 * real positions with footprints measured from the imagery.
 */
public final class Regions {
    private Regions() {}

    public enum Zone {
        VALLE_CRUCIS("Valle Crucis", 36.2040, -81.7830, 1700),
        BLOWING_ROCK("Blowing Rock", 36.1330, -81.6760, 2100),
        BANNER_ELK("Banner Elk", 36.1635, -81.8740, 1300),
        SUGAR_MOUNTAIN("Sugar Mountain", 36.1270, -81.8640, 1600);

        public final String title;
        final double lat, lon;
        public final int r;
        public int x, z;
        Zone(String title, double lat, double lon, int r) { this.title = title; this.lat = lat; this.lon = lon; this.r = r; }
    }

    private static volatile boolean ready;
    private static double lat0, lon0;

    /** Block x and z for a latitude and longitude, in the terrain's projection (as Landmarks.toBlock). */
    static double[] toBlock(double lat, double lon) {
        double phi = Math.toRadians(lat0);
        double mz = 111132.92 - 559.82 * Math.cos(2 * phi) + 1.175 * Math.cos(4 * phi);
        double mx = 111412.84 * Math.cos(phi) - 93.5 * Math.cos(3 * phi);
        return new double[]{(lon - lon0) * mx, (lat0 - lat) * mz};
    }

    /** The zone a spot lies in (the nearest centre within its radius), or null. */
    public static Zone at(double x, double z) {
        if (!ready) return null;
        Zone best = null;
        double bd = Double.MAX_VALUE;
        for (Zone zn : Zone.values()) {
            double dx = x - zn.x, dz = z - zn.z;
            if (Math.abs(dx) > zn.r || Math.abs(dz) > zn.r) continue;
            double d = Math.hypot(dx, dz);
            if (d <= zn.r && d < bd) { bd = d; best = zn; }
        }
        return best;
    }

    // ------------------------------------------------------------------ streets

    static final BlockState COBBLE = Blocks.COBBLESTONE.getDefaultState(), MOSSY = Blocks.MOSSY_COBBLESTONE.getDefaultState(),
            ANDESITE = Blocks.ANDESITE.getDefaultState(), PATH = Blocks.DIRT_PATH.getDefaultState(),
            COARSE = Blocks.COARSE_DIRT.getDefaultState(), GRAVEL = Blocks.GRAVEL.getDefaultState(),
            BRICK = Blocks.BRICKS.getDefaultState(), PACKED = Blocks.PACKED_MUD.getDefaultState();

    static int noise(int x, int z) { return Houses.hash(x * 73856093 ^ z * 19349663) % 100; }

    /** The surface of a paved road at a spot: concrete becomes cobbles, earth or gravel in the four places. */
    public static BlockState road(RegionData.Line l, int x, int z) {
        if (!l.block.isOf(Blocks.GRAY_CONCRETE) && !l.block.isOf(Blocks.SMOOTH_STONE)) return l.block;
        Zone zn = at(x, z);
        if (zn == null) return l.block;
        int n = noise(x, z);
        return switch (zn) {
            case VALLE_CRUCIS -> n < 70 ? PATH : n < 90 ? COARSE : GRAVEL;                  // packed-earth lanes
            case BLOWING_ROCK, BANNER_ELK -> n < 72 ? COBBLE : n < 88 ? ANDESITE : MOSSY;     // cobbled streets
            case SUGAR_MOUNTAIN -> n < 80 ? GRAVEL : COARSE;                                  // mountain gravel
        };
    }

    /** The walk beside a street: brick in the two towns, a grass-worn verge in the valley. */
    public static BlockState sidewalk(int x, int z, BlockState dflt) {
        Zone zn = at(x, z);
        if (zn == null) return dflt;
        return switch (zn) {
            case BLOWING_ROCK, BANNER_ELK -> BRICK;
            case VALLE_CRUCIS -> COARSE;
            case SUGAR_MOUNTAIN -> PACKED;
        };
    }

    /** Car parks become stable yards and squares: earth and gravel in the valley and the hills, cobbles and brick in the towns. */
    public static BlockState yard(String type, int x, int z) {
        Zone zn = at(x, z);
        if (zn == null) return null;
        int n = noise(x, z);
        return switch (zn) {
            case VALLE_CRUCIS -> n < 55 ? COARSE : n < 85 ? GRAVEL : PATH;
            case SUGAR_MOUNTAIN -> n < 70 ? GRAVEL : COARSE;
            case BLOWING_ROCK, BANNER_ELK -> type.equals("plaza") ? (n < 60 ? BRICK : COBBLE) : (n < 65 ? COBBLE : n < 85 ? GRAVEL : MOSSY);
        };
    }

    // ------------------------------------------------------------------ buildings

    static BlockState st(Block b) { return b.getDefaultState(); }

    /** A building the map lacks: centre, length along the angle, width across it, metres; role picks the style. */
    record Added(String name, String role, double lat, double lon, double len, double wid, double angle) {}

    static final List<Added> ADDED = List.of(
            // Valle Crucis, along NC 194: the store (gable front to the road), the red barn across from it, the farm inn
            new Added("The Old Store", "store", 36.21033, -81.78157, 26, 12, 0),
            new Added("", "barn", 36.21000, -81.78050, 16, 10, 90),
            new Added("The Mast farmhouse", "farmhouse", 36.20708, -81.77161, 16, 11, 0),
            new Added("", "barn", 36.20690, -81.77100, 18, 11, 90),
            // the stone church of the Mission, south of the village
            new Added("Holy Cross Church", "church", 36.19716, -81.78920, 22, 10, 90),
            // Blowing Rock's two stone churches on Main Street
            new Added("Rumple Church", "church", 36.13071, -81.67922, 26, 12, 90),
            new Added("St. Mary of the Hills", "church", 36.13038, -81.67805, 22, 10, 90));

    static final java.util.Set<String> CHURCH = java.util.Set.of("church", "chapel", "cathedral", "religious");

    /** Restyles every building in the four zones and adds the missing ones. Runs after Houses.resolve, before the index. */
    public static void resolve(RegionData data) {
        lat0 = data.lat0; lon0 = data.lon0;
        for (Zone zn : Zone.values()) { double[] c = toBlock(zn.lat, zn.lon); zn.x = (int) c[0]; zn.z = (int) c[1]; }
        ready = true;
        int added = 0;
        for (Added a : ADDED) {
            double[] c = toBlock(a.lat(), a.lon());
            RegionData.Building have = null;
            for (RegionData.Building o : data.buildings)
                if (!o.part && Math.abs(o.poly.minX - c[0]) < 200 && Math.abs(o.poly.minZ - c[1]) < 200 && o.poly.contains(c[0], c[1])) { have = o; break; }
            if (have != null) {   // the map has the outline but not what it is: give it its role
                have.kind = a.role();
                if (have.name.isEmpty()) have.name = a.name();
                if (a.role().equals("church")) have.church = true;
                continue;
            }
            double t = Math.toRadians(a.angle()), ux = Math.cos(t), uz = Math.sin(t), hl = a.len() / 2, hw = a.wid() / 2;
            double[] ring = new double[10];
            double[][] k = {{-1, -1}, {1, -1}, {1, 1}, {-1, 1}, {-1, -1}};
            for (int i = 0; i < 5; i++) {
                ring[2 * i] = c[0] + k[i][0] * hl * ux - k[i][1] * hw * uz;
                ring[2 * i + 1] = c[1] + k[i][0] * hl * uz + k[i][1] * hw * ux;
            }
            RegionData.Building b = new RegionData.Building();
            b.id = data.buildings.size();
            b.poly = new Poly(List.of(ring));
            b.kind = a.role(); b.name = a.name(); b.material = ""; b.colour = ""; b.roofColour = ""; b.roofShape = "";
            b.height = 8; b.levels = a.role().equals("farmhouse") ? 3 : 2;
            b.base = data.groundY((int) Math.floor(c[0]), (int) Math.floor(c[1])) + 1;
            b.lo = b.base; b.top = b.base + 7;
            if (a.role().equals("church")) b.church = true;
            data.buildings.add(b);
            added++;
        }
        int styled = 0;
        for (RegionData.Building b : data.buildings) {
            if (b.part || b.skip) continue;
            double[] c = b.poly.centroid();
            Zone zn = at(c[0], c[1]);
            if (zn == null) continue;
            String kind = b.kind == null ? "" : b.kind.toLowerCase(Locale.ROOT);
            if (kind.equals("roof") || kind.equals("service") || kind.equals("static_caravan")) continue;
            style(data, b, zn, kind, c);
            styled++;
        }
        org.slf4j.LoggerFactory.getLogger("saintsandsins").info("[Corinthio] local styles: {} buildings restyled, {} added", styled, added);
    }

    /** Storeys from the map: tagged levels, else from the height (the data tool's defaults read as one or two). */
    static int stories(RegionData.Building b, double area) {
        if (b.levels > 0) return (int) Math.max(1, Math.min(4, Math.round(b.levels)));
        double h = b.height;
        if (h >= 20) return b.kind != null && b.kind.equals("hotel") ? (area > 500 ? 3 : 2) : area < 200 ? 1 : 2;
        if (Math.abs(h - 10) < 0.05) return area < 120 ? 1 : 2;
        if (h <= 5) return 1;
        if (h <= 6.5) return area > 600 ? 2 : 1;
        return (int) Math.max(1, Math.min(4, Math.round(h / 3.6)));
    }

    static final java.util.regex.Pattern COLLEGE = java.util.regex.Pattern.compile(
            "Hall|Building|Center|Commons|Auditorium|Cottage|Tower|Office|Complex|Studio|Shop|Village|Nursing|Alumni|Rock House");

    static void style(RegionData data, RegionData.Building b, Zone zn, String kind, double[] c) {
        double area = b.poly.area();
        int h = Houses.hash(b.id * 977 + 31);
        int pick = h % 100;
        boolean church = b.church || CHURCH.contains(kind) || b.name.toLowerCase(Locale.ROOT).contains("church");
        boolean barn = kind.equals("barn") || kind.equals("farm_auxiliary") || kind.equals("cowshed") || kind.equals("stable");
        boolean shop = kind.equals("retail") || kind.equals("commercial") || kind.equals("hotel") || kind.equals("store") || !b.name.isEmpty();
        boolean keep = b.name.equals("The Citadel");
        BlockState glass = st(Blocks.GLASS);

        if (keep || area > 3000 || (b.levels >= 5)) {   // too big for a pitched roof: a stone hall, battlemented when tall
            b.house = false;
            b.townStyle = TownBuildings.PLAIN;
            if (b.levels <= 0 && b.height >= 20) b.height = 9;
            b.top = b.base + Math.max(2, (int) Math.round(b.height)) - 1;
            b.lo = Math.min(b.lo, b.top);
            Block w = switch (zn) {
                case VALLE_CRUCIS, BANNER_ELK -> pick < 50 ? Blocks.COBBLESTONE : Blocks.STONE_BRICKS;
                case BLOWING_ROCK -> Blocks.STONE_BRICKS;
                case SUGAR_MOUNTAIN -> keep ? Blocks.STONE_BRICKS : Blocks.SPRUCE_PLANKS;
            };
            b.wall = st(w);
            b.roof = st(Blocks.DEEPSLATE_TILES);
            b.window = glass;
            b.floor = st(Blocks.SPRUCE_PLANKS);
            b.crenel = keep || b.top - b.base >= 8;
            return;
        }

        b.house = true;
        b.townStyle = TownBuildings.PLAIN;
        b.shopfront = shop && zn != Zone.SUGAR_MOUNTAIN;
        b.narrow = true;
        b.gable = false;
        b.porch = false;
        b.flats = false;
        b.stories = stories(b, area);
        b.window = glass;
        b.floor = st(Blocks.SPRUCE_PLANKS);
        b.frame = null; b.ground = null; b.spire = null; b.trim = null;
        b.plinth = COBBLE;
        b.steeple = false;
        b.pitch = 0.55;

        if (church) {
            b.church = true;
            b.stories = 3;
            b.pitch = 0.8;
            b.wall = st(zn == Zone.BLOWING_ROCK ? Blocks.STONE_BRICKS : Blocks.COBBLESTONE);
            b.trim = st(Blocks.STONE_BRICKS);
            b.roofStyle = Houses.SHINGLE_DARK;
            b.spire = st(Blocks.DEEPSLATE_TILES);
            b.steeple = area > 120;
            b.plinth = st(Blocks.STONE_BRICKS);
        } else if (barn || kind.equals("barn")) {
            b.stories = 2;
            b.pitch = 0.6;
            b.wall = st(zn == Zone.VALLE_CRUCIS ? Blocks.MANGROVE_PLANKS : Blocks.SPRUCE_PLANKS);   // ox-blood boards
            b.frame = st(Blocks.DARK_OAK_LOG);
            b.window = b.wall;                                                                   // a barn has no glass
            b.roofStyle = Houses.SHINGLE_DARK;
        } else switch (zn) {
            case VALLE_CRUCIS -> {
                if (kind.equals("store") || kind.equals("farmhouse") || pick < 60) {   // limewashed timber
                    b.wall = st(Blocks.CALCITE);
                    b.frame = st(Blocks.SPRUCE_LOG);
                } else if (shop || pick < 85) b.wall = st(Blocks.SPRUCE_PLANKS);       // weathered boards
                else b.wall = COBBLE;                                                   // a fieldstone cottage
                b.roofStyle = Houses.SHINGLE_DARK;
                b.pitch = kind.equals("store") || shop ? 0.35 : 0.5;                    // the low tin-roof pitch of the stores
            }
            case BLOWING_ROCK -> {
                b.pitch = 0.7;
                if (shop || kind.equals("apartments") || kind.equals("terrace")) {      // the Tudor main street
                    b.ground = pick < 70 ? COBBLE : st(Blocks.STONE_BRICKS);
                    b.wall = st(pick % 2 == 0 ? Blocks.SMOOTH_SANDSTONE : Blocks.WHITE_TERRACOTTA);
                    b.frame = st(Blocks.DARK_OAK_LOG);
                    b.roofStyle = pick < 50 ? Houses.SLATE : Houses.SHINGLE_DARK;
                } else if (pick < 35) {
                    b.wall = st(Blocks.SMOOTH_SANDSTONE);
                    b.frame = st(Blocks.DARK_OAK_LOG);
                    b.roofStyle = Houses.SHINGLE_DARK;
                } else if (pick < 65) {                                                  // chestnut-bark shingle
                    b.wall = st(Blocks.SPRUCE_WOOD);
                    b.roofStyle = Houses.SHINGLE_DARK;
                } else if (pick < 85) {
                    b.wall = COBBLE;                                                    // river-rock cottage
                    b.roofStyle = Houses.SHINGLE_BROWN;
                } else {
                    b.wall = st(Blocks.SPRUCE_PLANKS);
                    b.frame = st(Blocks.DARK_OAK_LOG);
                    b.roofStyle = Houses.SLATE;
                }
            }
            case BANNER_ELK -> {
                boolean college = COLLEGE.matcher(b.name).find() || (c[0] < -10090 && c[1] > 1300 && c[1] < 1850);
                if (college) {                                                          // the Collegium's native-stone halls
                    b.wall = (pick < 60 ? COBBLE : MOSSY);
                    b.roofStyle = Houses.SLATE;
                    b.plinth = st(Blocks.STONE_BRICKS);
                    b.trim = st(Blocks.STONE_BRICKS);
                    b.pitch = 0.6;
                    if (b.name.contains("Tower")) { b.stories = 5; b.pitch = 1.2; }
                } else if (shop || area > 250) {                                        // board shops on brick piers
                    b.wall = st(Blocks.SPRUCE_PLANKS);
                    b.frame = BRICK;
                    b.roofStyle = pick < 55 ? Houses.METAL_GREEN : Houses.SHINGLE_DARK;
                    b.pitch = 0.45;
                } else {
                    b.wall = st(pick < 50 ? Blocks.SPRUCE_PLANKS : Blocks.DARK_OAK_PLANKS);
                    if (pick % 2 == 0) b.frame = st(Blocks.SPRUCE_LOG);
                    b.roofStyle = pick < 30 ? Houses.METAL_GREEN : pick < 70 ? Houses.SHINGLE_DARK : Houses.SHINGLE_BROWN;
                }
            }
            case SUGAR_MOUNTAIN -> {                                                    // chalets: steep roofs, timber on mossy stone
                b.wall = st(pick < 55 ? Blocks.SPRUCE_PLANKS : Blocks.DARK_OAK_PLANKS);
                b.frame = st(Blocks.SPRUCE_LOG);
                b.plinth = MOSSY;
                if (b.stories >= 2 && pick % 3 == 0) b.ground = MOSSY;
                b.roofStyle = pick < 50 ? Houses.SHINGLE_BROWN : Houses.SHINGLE_DARK;
                b.pitch = area > 1200 ? 0.6 : 0.95;
            }
        }
        if (b.trim == null) b.trim = b.frame != null ? b.frame : b.wall;
        b.wallTop = b.base + 3 * b.stories - 1;
        b.top = b.wallTop + Houses.roofRise(b) + 1;
        b.lo = b.base;
        // a stone chimney on small dwellings, set in from the outline
        if (!church && !barn && !shop && area > 60 && area < 500 && (h & 3) != 0) {
            double[] v = {b.poly.ex1[0], b.poly.ez1[0]};
            int cx = (int) Math.floor(c[0] + (v[0] - c[0]) * 0.6), cz = (int) Math.floor(c[1] + (v[1] - c[1]) * 0.6);
            if (b.poly.contains(cx + 0.5, cz + 0.5)) { b.chimney = true; b.chimX = cx; b.chimZ = cz; }
        }
    }

    /** A survey of each zone's buildings: counts by kind and size, and every named one. */
    public static String survey(RegionData data) {
        StringBuilder out = new StringBuilder();
        for (Zone zn : Zone.values()) {
            Map<String, int[]> kinds = new TreeMap<>();
            List<String> named = new ArrayList<>();
            int n = 0;
            for (RegionData.Building b : data.buildings) {
                if (b.part) continue;
                double[] c = b.poly.centroid();
                if (at(c[0], c[1]) != zn) continue;
                n++;
                double a = b.poly.area();
                int[] k = kinds.computeIfAbsent(b.kind == null ? "?" : b.kind, s -> new int[4]);
                k[a < 80 ? 0 : a < 250 ? 1 : a < 800 ? 2 : 3]++;
                if (!b.name.isEmpty() || a > 1500)
                    named.add(String.format(Locale.ROOT, "  %-40s %-14s area %5.0f st %d top+%d at %d,%d", b.name, b.kind, a, b.stories, b.top - b.base, (int) c[0], (int) c[1]));
            }
            out.append(zn.title).append(" (").append(zn.x).append(',').append(zn.z).append("): ").append(n).append(" buildings\n");
            kinds.forEach((k, v) -> out.append(String.format(Locale.ROOT, "  %-20s <80:%d <250:%d <800:%d big:%d%n", k, v[0], v[1], v[2], v[3])));
            named.forEach(s -> out.append(s).append('\n'));
        }
        return out.toString();
    }
}
