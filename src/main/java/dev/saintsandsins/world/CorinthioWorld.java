package dev.saintsandsins.world;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.LeavesBlock;
import net.minecraft.block.PillarBlock;
import net.minecraft.util.math.Direction;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Corinthio's land, one chunk at a time: the High Country of North Carolina at 1:1 in all three directions
 * (Banner Elk, Sugar Mountain, Grandfather Mountain, Blowing Rock, Boone and Appalachian State's campus), built from
 * OpenStreetMap and elevation data (see tools/RegionDataTool). Ported from the D.C. recreation mod's CityWorld, with
 * mountain ground, creeks, and Southern Appalachian forest that changes with elevation. Immutable after init, so
 * thread-safe.
 */
public final class CorinthioWorld {
    private static final Logger LOG = LoggerFactory.getLogger("saintsandsins");
    private static volatile CorinthioWorld INSTANCE;

    public static CorinthioWorld get() {
        CorinthioWorld w = INSTANCE;
        if (w == null) {
            synchronized (CorinthioWorld.class) {
                w = INSTANCE;
                if (w == null) INSTANCE = w = new CorinthioWorld(RegionData.load());
            }
        }
        return w;
    }

    /** Real elevation (metres above sea level) of y 63; must match the elevation base the data tool printed. */
    public static final int BASE_ELEVATION = 424;
    /** Above this the woods turn to red spruce and Fraser fir; between it and HARDWOOD_LINE, birch, beech and maple. */
    static final int SPRUCE_LINE = 1550 - BASE_ELEVATION + RegionData.SEA, HARDWOOD_LINE = 1200 - BASE_ELEVATION + RegionData.SEA;

    public final RegionData data;

    static final BlockState BEDROCK = Blocks.BEDROCK.getDefaultState(), STONE = Blocks.STONE.getDefaultState(),
            DIRT = Blocks.DIRT.getDefaultState(), GRASS = Blocks.GRASS_BLOCK.getDefaultState(),
            WATER = Blocks.WATER.getDefaultState(), SAND = Blocks.SAND.getDefaultState(), GRAVEL = Blocks.GRAVEL.getDefaultState(),
            CLAY = Blocks.CLAY.getDefaultState(), SIDEWALK = Blocks.SMOOTH_STONE.getDefaultState(),
            FOUNDATION = Blocks.STONE_BRICKS.getDefaultState(), BEAM = Blocks.STONE_BRICKS.getDefaultState(),
            PARAPET = Blocks.STONE_BRICK_WALL.getDefaultState(), PODZOL = Blocks.PODZOL.getDefaultState(),
            MOSS = Blocks.MOSS_BLOCK.getDefaultState(), MUD = Blocks.MUD.getDefaultState(), MOSSY = Blocks.MOSSY_COBBLESTONE.getDefaultState(), COARSE = Blocks.COARSE_DIRT.getDefaultState(),
            SHORT_GRASS = Blocks.SHORT_GRASS.getDefaultState(), FERN = Blocks.FERN.getDefaultState();
    private static final BlockState[] CLIFF = {Blocks.STONE.getDefaultState(), Blocks.ANDESITE.getDefaultState(),
            Blocks.STONE.getDefaultState(), Blocks.TUFF.getDefaultState(), Blocks.COBBLESTONE.getDefaultState(), Blocks.STONE.getDefaultState()};

    public CorinthioWorld(RegionData data) {
        long t0 = System.currentTimeMillis();
        this.data = data;
        for (RegionData.Building b : data.buildings) {
            Palette.resolve(b);
            double[] c = b.poly.centroid();
            b.base = data.groundY((int) Math.floor(c[0]), (int) Math.floor(c[1])) + 1;
            int h = Math.max(2, (int) Math.round(b.height));
            b.lo = b.base + (int) Math.round(b.minHeight);
            b.top = b.base + h - 1;
            if (b.lo > b.top) b.lo = b.top;
        }
        // a mountain town of detached houses, shops and campus halls: pitched roofs and siding as in the Piedmont towns
        TownBuildings.resolve(data);
        for (RegionData.Building b : data.buildings) {
            if (b.townStyle == TownBuildings.PLAIN) continue;
            b.top = b.base + Math.max(2, (int) Math.round(b.height)) - 1;
            b.lo = Math.min(b.lo, b.top);
        }
        Houses.resolve(data);
        Regions.resolve(data);   // Valle Crucis, Blowing Rock, Banner Elk, Sugar Mountain: their own materials, medieval
        for (RegionData.Area a : data.areas) Palette.resolve(a);
        data.areas.sort((p, q) -> Integer.compare(p.prio, q.prio));
        for (RegionData.Line l : data.lines) Palette.resolve(l);
        data.lines.removeIf(l -> l.hw <= 0);
        data.buildIndex();
        Houses.doors(data);
        buildTrees();
        LOG.info("[Corinthio] world ready in {} ms: {} buildings, {} areas, {} roads and creeks", System.currentTimeMillis() - t0,
                data.buildings.size(), data.areas.size(), data.lines.size());
    }

    // ------------------------------------------------------------------ trees kept in memory (the rest are procedural)

    /** Mapped single trees, and shade trees and shrubs around each house. Woods are planted per chunk, see {@link #forest}. */
    private void buildTrees() {
        IntArrayList xs = new IntArrayList(), zs = new IntArrayList();
        List<String> kinds = new ArrayList<>();
        for (int i = 0; i < data.treeX.length; i++) {
            int x = data.treeX[i], z = data.treeZ[i];
            if (blocked(x, z)) continue;
            xs.add(x); zs.add(z); kinds.add(data.treeKind[i]);
        }
        int osm = xs.size();
        for (RegionData.Building b : data.buildings) {
            if (!b.house || b.skip || b.porch || b.shopfront) continue;   // no yard trees round shops on a main street
            double[] c = b.poly.centroid();
            double r0 = Math.max(b.poly.maxX - b.poly.minX, b.poly.maxZ - b.poly.minZ) / 2;
            int h = hash(b.id * 7919 + 11);
            int n = 3 + h % 4;
            for (int k = 0; k < n; k++) {
                int hk = hash(h + k * 977);
                double a = (hk % 360) * Math.PI / 180, d = r0 + 5 + (hk >>> 9) % 12;
                int x = (int) Math.round(c[0] + d * Math.cos(a)), z = (int) Math.round(c[1] + d * Math.sin(a));
                if (blocked(x, z)) continue;
                xs.add(x); zs.add(z);
                kinds.add(Flora.canopy(community(x, z), hk >>> 4));   // settlers left the native trees standing for shade
            }
            for (int k = 0; k < 3; k++) {    // rhododendron and laurel along the foundations
                int hk = hash(h + 31 * k + 5);
                double a = (hk % 360) * Math.PI / 180;
                int x = (int) Math.round(c[0] + (r0 + 1.2) * Math.cos(a)), z = (int) Math.round(c[1] + (r0 + 1.2) * Math.sin(a));
                if (blocked(x, z)) continue;
                xs.add(x); zs.add(z);
                kinds.add((hk & 1) == 0 ? "rhododendron" : "azalea");
            }
        }
        data.setTrees(xs.toIntArray(), zs.toIntArray(), kinds.toArray(new String[0]));
        data.buildTreeIndex();
        LOG.info("[Corinthio] {} mapped trees, {} around houses", osm, xs.size() - osm);
    }

    /**
     * The natural community at one spot, read from the land the way a botanist would: elevation (north slopes run
     * about 90 m "higher", being cooler), steepness, which way the slope faces, whether the spot sits in a hollow or
     * on a ridge, and whether a creek runs by. Sites and thresholds follow Schafale and Weakley (1990), see {@link Flora}.
     */
    Flora.C community(int x, int z) {
        int g = data.groundY(x, z);
        int m = g - RegionData.SEA + BASE_ELEVATION;
        int gx = data.groundY(x + 4, z) - data.groundY(x - 4, z), gz = data.groundY(x, z + 4) - data.groundY(x, z - 4);
        double steep = Math.sqrt(gx * gx + gz * gz) / 8.0;
        double north = steep < 0.05 ? 0 : gz / 8.0 / steep;     // +1 where the ground falls away to the north
        int ring = 0;
        for (int k = 0; k < 8; k++) {
            double a = k * Math.PI / 4;
            ring += data.groundY(x + (int) Math.round(Math.cos(a) * 50), z + (int) Math.round(Math.sin(a) * 50));
        }
        double hollow = ring / 8.0 - g;                         // + in a cove or valley, - on a ridge or peak
        int cell = hash(Math.floorDiv(x, 48) * 7919 ^ Math.floorDiv(z, 48) * 104729 ^ 0xB06);
        double me = m + 90 * north;
        if (steep > 0.9 && me > 1450 && hollow < -3) return Flora.C.ROCKY_SUMMIT;
        if (me > 1500 && hollow < -6 && steep < 0.25 && cell % 100 < 25) return Flora.C.GRASSY_BALD;
        if (me > 1400 && hollow < -5 && steep > 0.45 && cell % 100 < 45) return Flora.C.HEATH_BALD;
        if (me > 1760) return Flora.C.FRASER_FIR;
        if (me > 1620) return north < -0.3 && steep < 0.35 && cell % 3 == 0 ? Flora.C.BEECH_GAP : Flora.C.SPRUCE_FIR;
        if (me > 1420) {
            if (north < -0.3 && steep < 0.35 && cell % 2 == 0) return Flora.C.BEECH_GAP;
            if (steep > 0.7 && north > 0.3 && cell % 4 == 0) return Flora.C.BOULDERFIELD;
            if (north < -0.2 || hollow < -6) return Flora.C.RED_OAK;
            return me > 1520 && north > 0.3 ? Flora.C.SPRUCE_FIR : Flora.C.NORTHERN_HARDWOOD;
        }
        if (me > 1250) {
            if (steep > 0.7 && north > 0.3 && cell % 5 == 0) return Flora.C.BOULDERFIELD;
            if (north > 0.2 || hollow > 3) return Flora.C.NORTHERN_HARDWOOD;
            return Flora.C.RED_OAK;
        }
        boolean creek = nearCreek(x, z, 7);
        if (creek && steep < 0.15) return Flora.C.ALLUVIAL;
        if (steep < 0.06 && hollow > 1.5 && cell % 100 < 22 && nearCreek(x, z, 40)) return Flora.C.BOG;
        if (hollow > 3 || creek)       // coves and stream sides: rich where the soil is deep, rhododendron-choked where steep and acid
            return steep > 0.45 || creek && steep > 0.3 || north > 0.4 && hollow > 6 ? Flora.C.ACIDIC_COVE : Flora.C.RICH_COVE;
        if (north > 0.45 && hollow > -1) return Flora.C.HEMLOCK;
        if (hollow < -3) return steep > 0.5 && north < -0.3 && m < 1100 && hollow < -6 ? Flora.C.PINE_OAK_HEATH : Flora.C.CHESTNUT_OAK;
        return Flora.C.MONTANE_OAK;
    }

    boolean nearCreek(int x, int z, int r) {
        boolean[] hit = {false};
        data.lines(x - r, z - r, x + r, z + r, id -> {
            if (hit[0]) return;
            RegionData.Line l = data.lines.get(id);
            if (!l.type.startsWith("waterway:")) return;
            for (int k = 0; k + 1 < l.xs.length; k++)
                if (segDist(x + 0.5, z + 0.5, l.xs[k], l.zs[k], l.xs[k + 1], l.zs[k + 1]) < l.hw + r) { hit[0] = true; return; }
        });
        if (hit[0]) return true;
        data.areas(x - r, z - r, x + r, z + r, id -> {
            RegionData.Area a = data.areas.get(id);
            if (!a.water || hit[0]) return;
            for (int k = 0; k < 9 && !hit[0]; k++)
                if (a.poly.contains(x + 0.5 + (k % 3 - 1) * r, z + 0.5 + (k / 3 - 1) * r)) hit[0] = true;
        });
        return hit[0];
    }

    private boolean blocked(int x, int z) {
        boolean[] hit = {false};
        data.buildings(x, z, x, z, id -> { if (!hit[0] && data.buildings.get(id).poly.contains(x + 0.5, z + 0.5)) hit[0] = true; });
        if (hit[0]) return true;
        data.areas(x, z, x, z, id -> { RegionData.Area a = data.areas.get(id); if (!hit[0] && a.water && a.poly.contains(x + 0.5, z + 0.5)) hit[0] = true; });
        if (hit[0]) return true;
        data.lines(x, z, x, z, id -> {
            if (hit[0]) return;
            RegionData.Line l = data.lines.get(id);
            boolean creek = l.type.startsWith("waterway:");
            if (l.prio < 3 && !creek) return;
            for (int k = 0; k + 1 < l.xs.length; k++)
                if (segDist(x + 0.5, z + 0.5, l.xs[k], l.zs[k], l.xs[k + 1], l.zs[k + 1]) < l.hw + (creek ? 0.5 : 1)) { hit[0] = true; return; }
        });
        return hit[0];
    }

    /** The land cover at one spot: the highest-priority mapped area containing it, or null. */
    private String areaAt(int x, int z) {
        String[] best = {null};
        int[] prio = {Integer.MIN_VALUE};
        data.areas(x, z, x, z, id -> {
            RegionData.Area a = data.areas.get(id);
            if (a.prio >= prio[0] && a.poly.contains(x + 0.5, z + 0.5)) { prio[0] = a.prio; best[0] = a.water ? "water" : a.type; }
        });
        return best[0];
    }

    static int hash(int v) {
        int h = v * 0x9E3779B9;
        h ^= h >>> 15;
        h *= 0x85EBCA6B;
        h ^= h >>> 13;
        return h & 0x7fffffff;
    }

    static double segDist(double px, double pz, double ax, double az, double bx, double bz) {
        double dx = bx - ax, dz = bz - az;
        double l2 = dx * dx + dz * dz;
        double t = l2 < 1e-9 ? 0 : Math.max(0, Math.min(1, ((px - ax) * dx + (pz - az) * dz) / l2));
        double qx = ax + t * dx - px, qz = az + t * dz - pz;
        return Math.sqrt(qx * qx + qz * qz);
    }

    // ------------------------------------------------------------------ chunk generation

    public int surfaceY(int x, int z) { return data.groundY(x, z); }

    /**
     * Builds one chunk's blocks near the surface. The buffer starts 70 blocks under the lowest ground; everything
     * below its minY is plain stone, which the chunk generator lays by whole sections (mountains are over a thousand
     * blocks of solid rock, and a full-height buffer per chunk would be wasteful).
     */
    public ChunkBuf generate(int x0, int z0, int worldMin, int worldMax) {
        int[] g = new int[256], g18 = new int[18 * 18];
        boolean[] water = new boolean[256];
        String[] at = new String[256];
        int[] wl = new int[256], wd = new int[256];
        Arrays.fill(wl, Integer.MIN_VALUE);
        for (int lz = -1; lz <= 16; lz++)
            for (int lx = -1; lx <= 16; lx++) g18[(lz + 1) * 18 + lx + 1] = data.groundY(x0 + lx, z0 + lz);
        int minG = Integer.MAX_VALUE, maxG = Integer.MIN_VALUE;
        for (int lz = 0; lz < 16; lz++)
            for (int lx = 0; lx < 16; lx++) {
                int v = g18[(lz + 1) * 18 + lx + 1];
                g[lz * 16 + lx] = v;
                minG = Math.min(minG, v);
                maxG = Math.max(maxG, v);
            }
        int[] maxTop = {maxG};
        data.buildings(x0 - 1, z0 - 1, x0 + 16, z0 + 16, id -> maxTop[0] = Math.max(maxTop[0], data.buildings.get(id).top + 2));
        data.lines(x0 - 2, z0 - 2, x0 + 17, z0 + 17, id -> { RegionData.Line l = data.lines.get(id); if (l.bridge) maxTop[0] = Math.max(maxTop[0], l.deckY + 2); });
        int bufMin = Math.max(worldMin + 1, minG - 70);
        int bufMax = Math.min(worldMax, maxTop[0] + 40);   // tall spruce reach about 25 above the ground
        ChunkBuf buf = new ChunkBuf(bufMin, bufMax - bufMin + 1);

        // --- natural communities, one per 4x4 block patch
        Flora.C[] comm = new Flora.C[16];
        for (int k = 0; k < 16; k++) comm[k] = community(x0 + (k & 3) * 4 + 2, z0 + (k >> 2) * 4 + 2);

        // --- land cover & lakes
        List<RegionData.Area> areas = new ArrayList<>();
        data.areas(x0, z0, x0 + 15, z0 + 15, id -> areas.add(data.areas.get(id)));
        areas.sort((p, q) -> Integer.compare(p.prio, q.prio));
        for (RegionData.Area a : areas) {
            a.poly.raster(x0, z0, 16, 16, (x, z) -> {
                int i = (z - z0) * 16 + (x - x0);
                if (a.water) {
                    if (wl[i] == Integer.MIN_VALUE || a.level < wl[i]) { wl[i] = a.level; wd[i] = a.depth; }
                } else at[i] = a.type;
            });
        }

        // --- creeks and rivers: a channel a block or two into the ground, wherever the land is
        RegionData.Line[] creek = new RegionData.Line[256];
        double[] creekD = new double[256];
        Arrays.fill(creekD, Double.MAX_VALUE);
        data.lines(x0 - 2, z0 - 2, x0 + 17, z0 + 17, id -> {
            RegionData.Line l = data.lines.get(id);
            if (!l.type.startsWith("waterway:")) return;
            forEachNear(l, x0, z0, (i, d) -> { if (d <= l.hw && d < creekD[i]) { creek[i] = l; creekD[i] = d; } });
        });

        // --- terrain columns
        for (int lz = 0; lz < 16; lz++)
            for (int lx = 0; lx < 16; lx++) {
                int i = lz * 16 + lx, x = x0 + lx, z = z0 + lz;
                int gy = g[i];
                ores(buf, lx, lz, x, z, bufMin, gy - 4);
                if (wl[i] != Integer.MIN_VALUE) {
                    int level = Math.max(wl[i], gy - wd[i] - 1);      // mapped lakes and river banks
                    level = Math.min(level, gy);
                    int floor = Math.min(gy, level - wd[i]);
                    buf.fill(lx, lz, floor - 2, floor - 1, CLAY);
                    buf.set(lx, floor, lz, wd[i] >= 3 ? GRAVEL : SAND);
                    buf.fill(lx, lz, floor + 1, level, WATER);
                    buf.fill(lx, lz, level + 1, gy, null);
                    g[i] = level;
                    water[i] = true;
                    continue;
                }
                if (creek[i] != null) {
                    boolean river = creek[i].type.equals("waterway:river");
                    int depth = river ? 2 : 1;
                    buf.fill(lx, lz, gy - depth - 2, gy - depth - 1, GRAVEL);
                    buf.fill(lx, lz, gy - depth, gy - 1, WATER);
                    g[i] = gy - 1;
                    water[i] = true;
                    continue;
                }
                buf.fill(lx, lz, gy - 3, gy - 1, DIRT);
                int slope = Math.max(Math.abs(g18[(lz + 1) * 18 + lx + 2] - g18[(lz + 1) * 18 + lx]),
                        Math.abs(g18[(lz + 2) * 18 + lx + 1] - g18[lz * 18 + lx + 1]));
                buf.set(lx, gy, lz, surface(at[i], x, z, gy, slope, comm[(lz >> 2) * 4 + (lx >> 2)]));
                if (slope >= 4) buf.fill(lx, lz, gy - 3, gy - 1, STONE);   // a cliff face shows rock, not dirt
            }

        // --- roads, paths, rail (creeks pass under them)
        RegionData.Line[] best = new RegionData.Line[256];
        double[] bestD = new double[256];
        boolean[] side = new boolean[256];
        data.lines(x0 - 2, z0 - 2, x0 + 17, z0 + 17, id -> {
            RegionData.Line l = data.lines.get(id);
            if (l.type.startsWith("waterway:")) return;
            forEachNear(l, x0, z0, (i, d) -> {
                if (d <= l.hw) {
                    RegionData.Line cur = best[i];
                    if (cur == null || l.prio > cur.prio || (l.prio == cur.prio && d < bestD[i])) { best[i] = l; bestD[i] = d; }
                } else if (l.sidewalk && d <= l.hw + 2.2) side[i] = true;
            });
        });
        for (int lz = 0; lz < 16; lz++)
            for (int lx = 0; lx < 16; lx++) {
                int i = lz * 16 + lx;
                RegionData.Line l = best[i];
                int gy = g18[(lz + 1) * 18 + lx + 1];
                if (l != null) {
                    BlockState rb = Regions.road(l, x0 + lx, z0 + lz);
                    if (l.bridge && l.deckY > gy + 2) {
                        buf.set(lx, l.deckY, lz, rb);
                        if (buf.empty(lx, l.deckY - 1, lz)) buf.set(lx, l.deckY - 1, lz, BEAM);
                        if (bestD[i] > l.hw - 1 && l.prio >= 4) buf.set(lx, l.deckY + 1, lz, PARAPET);
                        if (((x0 + lx) * 7 + (z0 + lz) * 13) % 31 == 0 && bestD[i] < 1) buf.fill(lx, lz, g[i] - 2, l.deckY - 2, BEAM);
                    } else if (water[i] && creek[i] != null) {
                        buf.set(lx, gy, lz, rb);        // a culvert: the road carries on over the creek
                        g[i] = gy;
                    } else if (!water[i]) {
                        buf.set(lx, g[i], lz, rb);
                        buf.fill(lx, lz, g[i] + 1, g[i] + 3, null);
                    } else if (l.bridge) {
                        int y = Math.max(g[i] + 2, l.deckY);
                        buf.set(lx, y, lz, rb);
                        buf.set(lx, y - 1, lz, BEAM);
                    }
                } else if (side[i] && !water[i]) {
                    buf.set(lx, g[i], lz, Regions.sidewalk(x0 + lx, z0 + lz, SIDEWALK));
                }
            }

        // --- buildings
        final int P = 18;
        int[] bi = new int[P * P];
        Arrays.fill(bi, -1);
        data.buildings(x0 - 1, z0 - 1, x0 + 16, z0 + 16, id -> {
            RegionData.Building b = data.buildings.get(id);
            b.poly.raster(x0 - 1, z0 - 1, P, P, (x, z) -> {
                int j = (z - z0 + 1) * P + (x - x0 + 1);
                int cur = bi[j];
                if (cur < 0 || data.buildings.get(cur).top < b.top) bi[j] = id;
            });
        });
        for (int lz = 0; lz < 16; lz++)
            for (int lx = 0; lx < 16; lx++) {
                int j = (lz + 1) * P + (lx + 1);
                if (bi[j] < 0) continue;
                RegionData.Building b = data.buildings.get(bi[j]);
                int i = lz * 16 + lx;
                if (b.lo == b.base) {
                    // hillside lots: dig the ground floor into the slope, or build a foundation up to it
                    if (g[i] >= b.base) buf.fill(lx, lz, b.base, g[i] + 1, null);
                    else buf.fill(lx, lz, g[i] + 1, b.base - 2, FOUNDATION);
                    buf.set(lx, b.base - 1, lz, FOUNDATION);
                }
                int[] nb = {bi[j - 1], bi[j + 1], bi[j - P], bi[j + P]}; // west, east, north, south
                boolean runsAlongZ = nb[0] < 0 || nb[1] < 0;
                if (b.house) {
                    int own = bi[j];
                    boolean edge = nb[0] != own || nb[1] != own || nb[2] != own || nb[3] != own;
                    Houses.column(buf, lx, lz, x0 + lx, z0 + lz, b, edge, nb[0] != own || nb[1] != own);
                    continue;
                }
                int along = runsAlongZ ? z0 + lz : x0 + lx;
                boolean tall = b.top - b.base >= 5;
                for (int y = b.lo; y <= b.top; y++) {
                    boolean edge = false;
                    for (int n : nb) {
                        if (n < 0) { edge = true; break; }
                        RegionData.Building o = data.buildings.get(n);
                        if (o.top < y || o.lo > y) { edge = true; break; }
                    }
                    int r = y - b.base;
                    BlockState st;
                    if (edge) {
                        int fr = Math.floorMod(r, 4);
                        boolean window = r >= 1 && y < b.top && (fr == 1 || fr == 2) && Math.floorMod(along, 3) != 0;
                        if (b.townStyle == TownBuildings.RETAIL) window = r >= 1 && r <= 3 && Math.floorMod(along, 6) != 0;
                        else if (b.townStyle == TownBuildings.INDUSTRIAL) window = r == b.top - b.base - 2 && Math.floorMod(along, 8) < 3;
                        if (b.crenel) window = r >= 1 && fr == 2 && Math.floorMod(along, 4) == 0;   // a keep: arrow slits
                        st = window ? b.window : b.wall;
                        if (b.townStyle == TownBuildings.INDUSTRIAL && !window && b.wall.isOf(Blocks.LIGHT_GRAY_CONCRETE) && (along & 1) == 0) st = Blocks.SMOOTH_STONE.getDefaultState();
                        if (b.townStyle == TownBuildings.RETAIL && r == 4) st = Blocks.WHITE_CONCRETE.getDefaultState();
                    } else if (y == b.top) st = b.roof;
                    else if (Math.floorMod(r, 4) == 0) st = b.floor;
                    else continue;
                    buf.set(lx, y, lz, st);
                }
                boolean outerEdge = nb[0] < 0 || nb[1] < 0 || nb[2] < 0 || nb[3] < 0;
                if (b.crenel && outerEdge) {   // battlements: a parapet with merlons every other block
                    buf.set(lx, b.top + 1, lz, b.wall);
                    if ((along & 1) == 0) buf.set(lx, b.top + 2, lz, b.wall);
                } else if (tall && outerEdge && !b.roofShape.equals("gabled") && !b.roofShape.equals("hipped")) buf.set(lx, b.top + 1, lz, b.wall);
            }

        // --- trees: mapped and yard trees, then the wild forest and the tree farms
        data.trees(x0 - 6, z0 - 6, x0 + 21, z0 + 21, id -> drawTree(buf, x0, z0, g, data.treeX[id], data.treeZ[id], data.treeKind[id]));
        forest(buf, x0, z0, g);

        // --- undergrowth
        for (int lz = 0; lz < 16; lz++)
            for (int lx = 0; lx < 16; lx++) {
                int i = lz * 16 + lx;
                if (water[i] || best[i] != null || side[i] || bi[(lz + 1) * P + lx + 1] >= 0) continue;
                int gy = g[i];
                BlockState top = buf.get(lx, gy, lz);
                if (top != GRASS && top != PODZOL && top != MOSS && top != COARSE && top != MUD && top != MOSSY) continue;
                if (!buf.empty(lx, gy + 1, lz)) continue;
                int x = x0 + lx, z = z0 + lz;
                int h = hash(x * 92837111 ^ z * 689287499);
                boolean woods = at[i] == null || at[i].equals("wood") || at[i].equals("scrub");
                if (!woods) {
                    if (top != GRASS) continue;
                    BlockState p = Flora.open(at[i], x, z, h);
                    if (p == null) continue;
                    if (Flora.tall(p)) {
                        if (!buf.empty(lx, gy + 2, lz)) continue;
                        buf.set(lx, gy + 2, lz, Flora.upper(p));
                    }
                    buf.set(lx, gy + 1, lz, p);
                    continue;
                }
                Flora.C c = comm[(lz >> 2) * 4 + (lx >> 2)];
                if (top == GRASS || top == PODZOL || top == COARSE || top == MOSS) {
                    // leaf litter and needle duff where the crowns shade the ground, grass where the sun gets in
                    boolean shaded = false;
                    for (int y = gy + 2; y <= gy + 16 && !shaded; y++) shaded = !buf.empty(lx, y, lz);
                    BlockState floor = Flora.floor(c, x, z, shaded, top);
                    if (floor != top) { buf.set(lx, gy, lz, floor); top = floor; }
                }
                if (c == Flora.C.BOG && h % 100 < 9) {           // open pools in the sphagnum, where no water can run off
                    int n = (lz + 1) * 18 + lx + 1;
                    if (g18[n - 1] >= gy && g18[n + 1] >= gy && g18[n - 18] >= gy && g18[n + 18] >= gy) { buf.set(lx, gy, lz, WATER); continue; }
                }
                if (c == Flora.C.BOULDERFIELD && h % 100 < 20) { // mossy boulders heaped in the cold north coves
                    buf.set(lx, gy + 1, lz, MOSSY);
                    if ((h >>> 3) % 3 == 0 && buf.empty(lx, gy + 2, lz)) buf.set(lx, gy + 2, lz, MOSSY);
                    continue;
                }
                if (Flora.noise(x, z, 6, 0x5B00 + c.ordinal()) < Flora.thicket(c) && (h >>> 20) % 10 != 0) {
                    int tall = Flora.shrubHeight(c, h >>> 4);
                    for (int y = 1; y <= tall; y++) if (buf.empty(lx, gy + y, lz)) buf.set(lx, gy + y, lz, Flora.shrub(c, hash(h + y)));
                    continue;
                }
                BlockState herb = Flora.herb(c, h >>> 2);
                if (herb == null) continue;
                if (herb == Flora.SPRING_BEAUTY) herb = Flora.petals(h >>> 6);
                if ((herb == Flora.RED_SHROOM || herb == Flora.BROWN_SHROOM) && top != PODZOL && top != MOSS) continue;
                if (Flora.tall(herb)) {
                    if (!buf.empty(lx, gy + 2, lz)) continue;
                    buf.set(lx, gy + 1, lz, herb);
                    buf.set(lx, gy + 2, lz, Flora.upper(herb));
                } else buf.set(lx, gy + 1, lz, herb);
            }
        return buf;
    }

    private interface NearFn { void accept(int i, double d); }

    /** Distance from each column of the chunk to the line, for the columns within reach of it. */
    private static void forEachNear(RegionData.Line l, int x0, int z0, NearFn fn) {
        for (int k = 0; k + 1 < l.xs.length; k++) {
            double ax = l.xs[k], az = l.zs[k], bx = l.xs[k + 1], bz = l.zs[k + 1];
            double pad = l.hw + 2.5;
            if (Math.max(ax, bx) + pad < x0 || Math.min(ax, bx) - pad > x0 + 16
                    || Math.max(az, bz) + pad < z0 || Math.min(az, bz) - pad > z0 + 16) continue;
            for (int lz = 0; lz < 16; lz++)
                for (int lx = 0; lx < 16; lx++)
                    fn.accept(lz * 16 + lx, segDist(x0 + lx + 0.5, z0 + lz + 0.5, ax, az, bx, bz));
        }
    }

    /** Top block of open ground: rock on cliffs, mossy podzol under the spruce, lawn and pasture lower down. */
    private static BlockState surface(String area, int x, int z, int gy, int slope, Flora.C c) {
        int h = hash(x * 73428767 ^ z * 912931);
        if (slope >= 4 || "rock".equals(area)) return CLIFF[h % CLIFF.length];
        if (slope == 3 && h % 3 == 0) return h % 2 == 0 ? STONE : COARSE;
        if (area != null && !area.equals("wood") && !area.equals("scrub")) return Palette.groundFor(area, x, z);
        int r = h % 20;
        return switch (c) {
            case FRASER_FIR, SPRUCE_FIR -> r < 6 ? MOSS : r < 12 ? PODZOL : GRASS;           // moss and needle duff
            case HEMLOCK, ACIDIC_COVE -> r < 8 ? PODZOL : r < 10 ? MOSS : GRASS;
            case RED_OAK, MONTANE_OAK, CHESTNUT_OAK, PINE_OAK_HEATH -> r < 6 ? PODZOL : r == 6 ? COARSE : GRASS;   // leaf litter
            case NORTHERN_HARDWOOD -> r < 2 ? PODZOL : GRASS;
            case BOULDERFIELD -> r < 8 ? MOSS : r < 12 ? MOSSY : GRASS;
            case ROCKY_SUMMIT -> r < 10 ? CLIFF[h % CLIFF.length] : r < 13 ? MOSS : GRASS;
            case BOG -> r < 11 ? MOSS : r < 14 ? MUD : GRASS;                                // sphagnum
            default -> GRASS;
        };
    }

    /** Coal, iron and copper in the gneiss, and the odd emerald (North Carolina has the continent's best). */
    private static void ores(ChunkBuf buf, int lx, int lz, int x, int z, int from, int to) {
        for (int y = from; y <= to; y++) {
            int h = hash(x * 73856093 ^ y * 19349663 ^ z * 83492791);
            int r = h % 1000;
            BlockState s;
            if (r < 9) s = Blocks.COAL_ORE.getDefaultState();
            else if (r < 14) s = Blocks.IRON_ORE.getDefaultState();
            else if (r < 18) s = Blocks.COPPER_ORE.getDefaultState();
            else if (r < 30) s = Blocks.GRANITE.getDefaultState();
            else if (r < 38) s = Blocks.DIORITE.getDefaultState();
            else if (r == 999 && (h >>> 12) % 8 == 0) s = Blocks.EMERALD_ORE.getDefaultState();
            else if (r >= 990 && to - y > 30 && (h >>> 12) % 4 == 0) s = Blocks.GOLD_ORE.getDefaultState();
            else s = STONE;
            buf.set(lx, y, lz, s);
        }
    }

    /**
     * The woods that cover most of the High Country, planted per chunk on a jittered grid so neighbouring chunks agree:
     * dense where OSM maps forest or maps nothing, thin in town, none on lawns, fields and pastures, and rows of
     * Fraser firs on the Christmas-tree farms.
     */
    private void forest(ChunkBuf buf, int x0, int z0, int[] g) {
        final int S = 7;
        for (int cz = Math.floorDiv(z0 - 6, S); cz <= Math.floorDiv(z0 + 21, S); cz++)
            for (int cx = Math.floorDiv(x0 - 6, S); cx <= Math.floorDiv(x0 + 21, S); cx++) {
                int h = hash(cx * 73856093 ^ cz * 19349663 ^ 0x5A17);
                int x = cx * S + h % S, z = cz * S + (h >>> 8) % S;
                if (x < x0 - 6 || x > x0 + 21 || z < z0 - 6 || z > z0 + 21) continue;
                String a = areaAt(x, z);
                int keep = a == null || a.equals("wood") ? 100 : a.equals("scrub") ? 45 : a.equals("developed") ? 20 : 0;
                if (a == null) {   // the valley floors at Valle Crucis and Banner Elk are pasture, not woods
                    Regions.Zone zn = Regions.at(x, z);
                    if ((zn == Regions.Zone.VALLE_CRUCIS || zn == Regions.Zone.BANNER_ELK)
                            && Math.max(Math.abs(data.groundY(x + 3, z) - data.groundY(x - 3, z)), Math.abs(data.groundY(x, z + 3) - data.groundY(x, z - 3))) <= 2) keep = 8;
                }
                if ((h >>> 16) % 100 >= keep) continue;
                Flora.C c = community(x, z);
                if (keep == 100 && (h >>> 9) % 100 >= c.density) continue;
                if (blocked(x, z)) continue;
                drawTree(buf, x0, z0, g, x, z, Flora.canopy(c, h >>> 20));
            }
        // the understory: dogwood, sourwood, striped maple, silverbell and the like between the big trees
        final int U = 5;
        for (int cz = Math.floorDiv(z0 - 3, U); cz <= Math.floorDiv(z0 + 18, U); cz++)
            for (int cx = Math.floorDiv(x0 - 3, U); cx <= Math.floorDiv(x0 + 18, U); cx++) {
                int h = hash(cx * 50331653 ^ cz * 12582917 ^ 0x77E5);
                if (h % 100 >= 30) continue;
                int x = cx * U + (h >>> 7) % U, z = cz * U + (h >>> 11) % U;
                if (x < x0 - 3 || x > x0 + 18 || z < z0 - 3 || z > z0 + 18) continue;
                String a = areaAt(x, z);
                if (a != null && !a.equals("wood") && !a.equals("scrub")) continue;
                String kind = Flora.under(community(x, z), h >>> 16);
                if (kind == null || blocked(x, z)) continue;
                drawTree(buf, x0, z0, g, x, z, kind);
            }
        for (int z = z0 - 2; z <= z0 + 17; z++) {
            if (Math.floorMod(z, 3) != 1) continue;
            for (int x = x0 - 2; x <= x0 + 17; x++) {
                if (Math.floorMod(x, 3) != 1) continue;
                if (!"treefarm".equals(areaAt(x, z)) || blocked(x, z)) continue;
                drawTree(buf, x0, z0, g, x, z, "farmfir");
            }
        }
    }

    private void drawTree(ChunkBuf buf, int x0, int z0, int[] g, int tx, int tz, String kind) {
        int h = hash(tx * 31 + tz * 17);
        int lx0 = tx - x0, lz0 = tz - z0;
        boolean trunkHere = lx0 >= 0 && lx0 < 16 && lz0 >= 0 && lz0 < 16;
        int gy = trunkHere ? g[lz0 * 16 + lx0] : data.groundY(tx, tz);

        if (kind.equals("rhododendron") || kind.equals("azalea") || kind.equals("buxus")) {
            // rhododendron hells and mountain laurel: a dense evergreen mound, two or three blocks high
            BlockState sh = (kind.equals("azalea") ? Blocks.FLOWERING_AZALEA_LEAVES : Blocks.AZALEA_LEAVES).getDefaultState().with(LeavesBlock.PERSISTENT, true);
            int r = kind.equals("rhododendron") ? 2 : 1;
            for (int dx = -r; dx <= r; dx++)
                for (int dz = -r; dz <= r; dz++) {
                    int lx = lx0 + dx, lz = lz0 + dz;
                    if (lx < 0 || lz < 0 || lx > 15 || lz > 15) continue;
                    if (dx * dx + dz * dz > r * r + 1) continue;
                    int base = g[lz * 16 + lx];
                    int tall = (dx == 0 && dz == 0) ? 2 + (h & 1) : 1 + ((hash(h + dx * 7 + dz * 13) & 3) == 0 ? 1 : 0);
                    for (int y = base + 1; y <= base + tall; y++) if (buf.empty(lx, y, lz)) buf.set(lx, y, lz, sh);
                }
            return;
        }

        Flora.Tree spec = Flora.tree(kind);
        if (spec != null) { drawSpecies(buf, x0, z0, g, tx, tz, gy, h, trunkHere, spec); return; }

        Block log = Blocks.OAK_LOG, leaf = Blocks.OAK_LEAVES;
        double r = 2.6, ry = 2.0;
        int trunk = 4 + h % 3;
        boolean cone = false;
        switch (kind) {
            case "redspruce" -> { log = Blocks.SPRUCE_LOG; leaf = Blocks.SPRUCE_LEAVES; trunk = 10 + h % 6; r = 2.4; ry = 6; cone = true; }
            case "fraserfir" -> { log = Blocks.SPRUCE_LOG; leaf = Blocks.SPRUCE_LEAVES; trunk = 7 + h % 4; r = 1.8; ry = 4.5; cone = true; }
            case "farmfir" -> { log = Blocks.SPRUCE_LOG; leaf = Blocks.SPRUCE_LEAVES; trunk = 2 + h % 3; r = 1.2; ry = 2.5; cone = true; }
            case "hemlock" -> { log = Blocks.SPRUCE_LOG; leaf = Blocks.SPRUCE_LEAVES; trunk = 9 + h % 5; r = 3.2; ry = 5; cone = true; }
            case "liriodendron" -> { leaf = Blocks.JUNGLE_LEAVES; trunk = 11 + h % 5; r = 2.6; ry = 3.4; }   // tulip poplar: tall and straight
            case "acer" -> { log = Blocks.DARK_OAK_LOG; trunk = 6 + h % 3; r = 3.0; ry = 2.6; }               // sugar and red maple
            case "fagus" -> { log = Blocks.BIRCH_LOG; leaf = Blocks.OAK_LEAVES; trunk = 5 + h % 3; r = 3.4; ry = 2.6; }  // American beech, smooth grey bark
            case "quercus" -> { trunk = 6 + h % 4; r = 3.6 + (h % 3) * 0.4; ry = 2.8; }                     // white, red and chestnut oak
            default -> {
                if (kind.contains("betula") || kind.contains("birch")) { log = Blocks.BIRCH_LOG; leaf = Blocks.BIRCH_LEAVES; trunk = 6 + h % 3; r = 2.4; ry = 2.6; }
                else if (kind.contains("pinus") || kind.contains("picea") || kind.contains("abies") || kind.contains("tsuga") || kind.contains("needle")) {
                    log = Blocks.SPRUCE_LOG; leaf = Blocks.SPRUCE_LEAVES; trunk = 8 + h % 4; r = 2.2; ry = 4.5; cone = true;
                } else if (kind.contains("prunus") || kind.contains("cherry")) { log = Blocks.CHERRY_LOG; trunk = 3 + h % 2; r = 2.8; ry = 1.7; }   // native cherries: no pink blossom
                else if (kind.contains("cornus")) { log = Blocks.DARK_OAK_LOG; leaf = Blocks.BIRCH_LEAVES; trunk = 2 + h % 2; r = 2.2; ry = 1.4; }
                else if (kind.contains("acer") || kind.contains("maple")) { log = Blocks.DARK_OAK_LOG; trunk = 6 + h % 3; r = 3.0; ry = 2.6; }
                else { trunk = 5 + h % 3; r = 3.2; ry = 2.5; }
            }
        }
        BlockState logS = log.getDefaultState().with(PillarBlock.AXIS, Direction.Axis.Y);
        BlockState leafS = leaf.getDefaultState().with(LeavesBlock.PERSISTENT, true);
        int topY = gy + trunk;
        if (trunkHere) for (int y = gy + 1; y <= topY; y++) if (buf.empty(lx0, y, lz0)) buf.set(lx0, y, lz0, logS);
        int rc = (int) Math.ceil(r), ryc = (int) Math.ceil(ry);
        for (int dx = -rc; dx <= rc; dx++)
            for (int dz = -rc; dz <= rc; dz++) {
                int lx = lx0 + dx, lz = lz0 + dz;
                if (lx < 0 || lz < 0 || lx > 15 || lz > 15) continue;
                double hd = Math.sqrt(dx * dx + dz * dz);
                for (int dy = -ryc; dy <= ryc + (cone ? 1 : 0); dy++) {
                    boolean in;
                    if (cone) {
                        // a spire: widest near the bottom of the crown, a point at the top
                        double t = (dy + ry) / (2 * ry + 1);        // 0 at the bottom of the crown, 1 at the tip
                        in = t >= 0 && t <= 1 && hd <= r * (1 - t) + 0.35;
                    } else {
                        double d = (dx * dx + dz * dz) / (r * r) + (dy * dy) / (ry * ry);
                        in = d <= 1.0 && !(d > 0.75 && ((hash(tx + dx * 7 + dy * 131 + dz * 911) & 3) == 0));
                    }
                    if (!in) continue;
                    int y = topY + dy;
                    if (buf.empty(lx, y, lz)) buf.set(lx, y, lz, leafS);
                }
            }
    }

    /** One tree of a native species, shaped by its {@link Flora.Tree} record. */
    private void drawSpecies(ChunkBuf buf, int x0, int z0, int[] g, int tx, int tz, int gy, int h, boolean trunkHere, Flora.Tree s) {
        BlockState logY = s.log().getDefaultState().with(PillarBlock.AXIS, Direction.Axis.Y);
        BlockState leafS = s.leaf().getDefaultState().with(LeavesBlock.PERSISTENT, true);
        Flora.Shape shape = s.shape();
        int trunk = s.trunk() + h % (s.trunkVar() + 1);
        int topY = gy + trunk;
        int lx0 = tx - x0, lz0 = tz - z0;
        double r = s.r() * (0.85 + (h >>> 5) % 4 * 0.1), ry = s.ry();
        double ox = 0, oz = 0;                          // crown centre offset (a 2x2 trunk centres on a block corner)
        int leader = switch (shape) { case CONE -> (int) (ry - 1); case TIERS -> (int) ry; case BOLE -> (int) (ry * 0.6); default -> 0; };

        if (shape == Flora.Shape.GIANT) {
            // the American chestnut: a trunk two blocks wide under a vast crown, with heavy limbs
            ox = oz = 0.5;
            for (int dx = 0; dx <= 1; dx++)
                for (int dz = 0; dz <= 1; dz++) {
                    int lx = lx0 + dx, lz = lz0 + dz;
                    if (lx < 0 || lz < 0 || lx > 15 || lz > 15) continue;
                    for (int y = Math.min(g[lz * 16 + lx], gy) + 1; y <= topY; y++) if (buf.empty(lx, y, lz)) buf.set(lx, y, lz, logY);
                }
            for (int k = 0; k < 3; k++) {
                int dir = (h >>> (6 + 2 * k)) & 3;
                int sx = dir == 0 ? 1 : dir == 1 ? -1 : 0, sz = dir == 2 ? 1 : dir == 3 ? -1 : 0;
                BlockState limb = s.log().getDefaultState().with(PillarBlock.AXIS, sx != 0 ? Direction.Axis.X : Direction.Axis.Z);
                for (int i = 1; i <= 3; i++) {
                    int lx = lx0 + (sx > 0 ? 1 : 0) + sx * i, lz = lz0 + (sz > 0 ? 1 : 0) + sz * i;
                    if (lx < 0 || lz < 0 || lx > 15 || lz > 15) continue;
                    int y = topY - 2 + k + i / 2;
                    if (buf.empty(lx, y, lz)) buf.set(lx, y, lz, limb);
                }
            }
        } else if (trunkHere) {
            for (int y = gy + 1; y <= topY + leader; y++) if (buf.empty(lx0, y, lz0)) buf.set(lx0, y, lz0, logY);
        }

        int rc = (int) Math.ceil(r + ox), lo = (int) -Math.ceil(ry), hi = (int) Math.ceil(shape == Flora.Shape.BOLE ? ry * 1.4 : ry) + 1;
        for (int dx = -rc; dx <= rc + (ox > 0 ? 1 : 0); dx++)
            for (int dz = -rc; dz <= rc + (oz > 0 ? 1 : 0); dz++) {
                int lx = lx0 + dx, lz = lz0 + dz;
                if (lx < 0 || lz < 0 || lx > 15 || lz > 15) continue;
                double fx = dx - ox, fz = dz - oz;
                double hd = Math.sqrt(fx * fx + fz * fz);
                for (int dy = lo; dy <= hi; dy++) {
                    int rag = hash(tx + dx * 7 + dy * 131 + dz * 911);
                    boolean in;
                    switch (shape) {
                        case CONE -> {                  // a spire, widest at the bottom of the crown
                            double t = (dy + ry) / (2 * ry + 1);
                            in = t >= 0 && t <= 1 && hd <= r * (1 - t) + 0.35 && !(hd > 1 && (rag & 7) == 0);
                        }
                        case TIERS -> {                 // white pine: flat whorls of branches every third block
                            double t = (dy + ry) / (2 * ry + 1);
                            boolean whorl = Math.floorMod(dy + (h & 1), 3) == 0 || hd < 1.2;
                            in = t >= 0 && t <= 1 && whorl && hd <= r * (1 - 0.6 * t) + 0.4 && (rag & 3) != 0;
                        }
                        case SPREAD -> {                // broad and flat-bottomed, the open-grown oaks, beeches and sycamores
                            double d = fx * fx / (r * r) + fz * fz / (r * r) + (dy - 0.5) * (dy - 0.5) / (ry * ry);
                            in = dy >= -ry * 0.6 && d <= 1.0 && !(d > 0.7 && (rag & 3) == 0);
                        }
                        case BOLE -> {                  // a crown held high on a long clear trunk: tulip poplar, buckeye, ash
                            double cy = dy - ry * 0.4;
                            double d = (fx * fx + fz * fz) / (r * r) + cy * cy / (ry * ry);
                            in = d <= 1.0 && !(d > 0.72 && (rag & 3) == 0);
                        }
                        default -> {                    // ROUND and GIANT
                            double d = (fx * fx + fz * fz) / (r * r) + (dy * dy) / (ry * ry);
                            in = d <= 1.0 && !(d > 0.75 && (rag & 3) == 0);
                        }
                    }
                    if (!in) continue;
                    int y = topY + dy + (shape == Flora.Shape.GIANT ? 1 : 0);
                    if (y > gy + 1 && buf.empty(lx, y, lz)) buf.set(lx, y, lz, leafS);
                }
            }
    }
}
