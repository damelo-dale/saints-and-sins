package dev.saintsandsins.world;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.block.BlockState;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;
import java.util.zip.GZIPInputStream;

/** The pre-processed region (see tools/RegionDataTool), loaded from inside the mod jar. Ported from the D.C. recreation mod. */
public final class RegionData {
    private static final Logger LOG = LoggerFactory.getLogger("saintsandsins");
    public static final int SEA = 63;
    static final int CELL_SHIFT = 6; // 64-block index cells

    public boolean present;
    public double lat0 = 38.889484, lon0 = -77.035279;
    public int minX = -12000, minZ = -12000, maxX = 12000, maxZ = 12000;
    String[] strings = {""};

    int eStep = 8, eW, eH, eOx, eOz;
    short[] elev;

    public final List<Building> buildings = new ArrayList<>();
    public final List<Area> areas = new ArrayList<>();
    public final List<Line> lines = new ArrayList<>();
    public int[] treeX = new int[0], treeZ = new int[0];
    public String[] treeKind = new String[0];
    public final List<Named> named = new ArrayList<>();

    final Long2ObjectOpenHashMap<IntArrayList> bIdx = new Long2ObjectOpenHashMap<>();
    final Long2ObjectOpenHashMap<IntArrayList> aIdx = new Long2ObjectOpenHashMap<>();
    final Long2ObjectOpenHashMap<IntArrayList> lIdx = new Long2ObjectOpenHashMap<>();
    final Long2ObjectOpenHashMap<IntArrayList> tIdx = new Long2ObjectOpenHashMap<>();

    public static final class Building {
        public int id;
        public Poly poly;
        public String kind, material, colour, roofColour, roofShape, name, addr = "", roofLevels = "", facts = "";
        public double levels;
        public double height, minHeight;
        public boolean part;
        // resolved at load
        public int base, lo, top;
        public BlockState wall, roof, window, floor;
        public boolean skip;
        // detached houses (see world.Houses)
        public boolean house, surveyed, gable, porch, chimney, church, flats, steeple;
        public int townStyle;
        // Manhattan facades (see world.NycFacades)
        public int nycStyle, floorH = 4, wtX, wtZ;
        public boolean shopfront, stoop, fireEscape, waterTower;
        /** Washington row houses: a projecting bay up the front, and window lintels in {@link #trim}. */
        public boolean bay;
        /** Havana: iron-railed balconies on each upper storey. */
        public boolean balcony;
        public BlockState accent;
        public int stories = 1, wallTop, doorX = Integer.MIN_VALUE, doorZ, chimX, chimZ;
        public double pitch = 0.5, rcx, rcz, rang, rhw, rhd;
        public net.minecraft.util.math.Direction doorFacing = net.minecraft.util.math.Direction.SOUTH;
        public dev.saintsandsins.world.Houses.Roof roofStyle;
        public BlockState trim;
        /** Local styles (see world.Regions): timber posts and storey beams; the ground storey's wall; the foundation course and chimney; the spire. */
        public BlockState frame, ground, plinth, spire;
        /** A tall stone hall or keep: battlements round the roof. */
        public boolean crenel;
        /** Medieval windows: one narrow light per bay instead of two. */
        public boolean narrow;
    }

    public static final class Area {
        public Poly poly;
        public String type, name;
        public int level;
        public boolean water, land;
        public int depth;
        public int prio;
    }

    public static final class Line {
        public String type, surface, name = "";
        public double[] xs, zs;
        public double width;
        public boolean bridge;
        public int deckY;
        // resolved
        public double hw;
        public int prio;
        public BlockState block;
        public boolean sidewalk;
    }

    public record Named(String name, int x, int z) {}

    public static RegionData load() { return load("/corinthio/corinthio.bin"); }

    public static RegionData load(String resource) {
        RegionData d = new RegionData();
        try (InputStream raw = RegionData.class.getResourceAsStream(resource)) {
            if (raw == null) {
                LOG.warn("[Corinthio] {} not found in the jar: generating flat ground.", resource);
                return d;
            }
            long t0 = System.currentTimeMillis();
            d.read(new DataInputStream(new BufferedInputStream(new GZIPInputStream(raw, 1 << 16), 1 << 16)));
            d.present = true;
            MapEdits.apply(d);
            LOG.info("[Corinthio] loaded {} buildings, {} areas, {} lines, {} trees in {} ms", d.buildings.size(), d.areas.size(), d.lines.size(), d.treeX.length, System.currentTimeMillis() - t0);
        } catch (IOException e) {
            LOG.error("[Corinthio] failed to read region data", e);
        }
        return d;
    }

    private void read(DataInputStream in) throws IOException {
        int magic = in.readInt();
        if (magic != 0x44433032 && magic != 0x44433033 && magic != 0x44433034) throw new IOException("bad dc.bin magic " + Integer.toHexString(magic));
        boolean v3 = magic >= 0x44433033, v4 = magic >= 0x44433034; // v3 adds building address/levels/roof levels and street names
        lat0 = in.readDouble();
        lon0 = in.readDouble();
        minX = in.readInt(); minZ = in.readInt(); maxX = in.readInt(); maxZ = in.readInt();
        strings = new String[in.readInt()];
        for (int i = 0; i < strings.length; i++) strings[i] = in.readUTF();

        eStep = in.readInt(); eW = in.readInt(); eH = in.readInt(); eOx = in.readInt(); eOz = in.readInt();
        elev = new short[eW * eH];
        for (int i = 0; i < elev.length; i++) elev[i] = in.readShort();

        int nb = in.readInt();
        for (int i = 0; i < nb; i++) {
            Building b = new Building();
            b.kind = strings[in.readInt()]; b.material = strings[in.readInt()]; b.colour = strings[in.readInt()];
            b.roofColour = strings[in.readInt()]; b.roofShape = strings[in.readInt()]; b.name = strings[in.readInt()];
            if (v3) { b.addr = strings[in.readInt()]; b.roofLevels = strings[in.readInt()]; b.levels = in.readShort() / 10.0; }
            if (v4) b.facts = strings[in.readInt()];
            b.height = in.readInt() / 10.0; b.minHeight = in.readInt() / 10.0;
            b.part = in.readByte() != 0;
            b.poly = new Poly(readRings(in));
            b.id = buildings.size();
            buildings.add(b);
        }
        int na = in.readInt();
        for (int i = 0; i < na; i++) {
            Area a = new Area();
            a.type = strings[in.readInt()]; a.name = strings[in.readInt()];
            a.level = SEA + (int) Math.round(in.readInt() / 10.0);
            a.poly = new Poly(readRings(in));
            areas.add(a);
        }
        int nl = in.readInt();
        for (int i = 0; i < nl; i++) {
            Line l = new Line();
            l.type = strings[in.readInt()]; l.surface = strings[in.readInt()];
            if (v3) l.name = strings[in.readInt()];
            l.width = in.readInt() / 10.0;
            l.bridge = in.readByte() != 0;
            l.deckY = SEA + 1 + (int) Math.round(in.readInt() / 10.0);
            int np = in.readInt();
            l.xs = new double[np]; l.zs = new double[np];
            for (int k = 0; k < np; k++) { l.xs[k] = in.readInt() / 10.0; l.zs[k] = in.readInt() / 10.0; }
            lines.add(l);
        }
        int nt = in.readInt();
        treeX = new int[nt]; treeZ = new int[nt]; treeKind = new String[nt];
        for (int i = 0; i < nt; i++) { treeX[i] = in.readInt(); treeZ[i] = in.readInt(); treeKind[i] = strings[in.readInt()]; }
        int nn = in.readInt();
        for (int i = 0; i < nn; i++) named.add(new Named(strings[in.readInt()], in.readInt(), in.readInt()));
    }

    private static List<double[]> readRings(DataInputStream in) throws IOException {
        int nr = in.readShort() & 0xffff;
        List<double[]> rings = new ArrayList<>(nr);
        for (int r = 0; r < nr; r++) {
            int np = in.readInt();
            double[] pts = new double[np * 2];
            for (int k = 0; k < pts.length; k++) pts[k] = in.readInt() / 10.0;
            rings.add(pts);
        }
        return rings;
    }

    // ------------------------------------------------------------------ terrain

    /**
     * Elevation in metres above the region's base (bilinear between 8 m samples). Outside the surveyed box the edge
     * values carry on, so the land runs out to the world border instead of dropping off.
     */
    public double elevation(double x, double z) {
        if (elev == null) return 1;
        double gx = (x - eOx) / eStep, gz = (z - eOz) / eStep;
        gx = Math.max(0, Math.min(eW - 1.001, gx));
        gz = Math.max(0, Math.min(eH - 1.001, gz));
        int ix = (int) Math.floor(gx), iz = (int) Math.floor(gz);
        double fx = gx - ix, fz = gz - iz;
        int i = iz * eW + ix;
        double a = elev[i], b = elev[i + 1], c = elev[i + eW], d = elev[i + eW + 1];
        return ((a * (1 - fx) + b * fx) * (1 - fz) + (c * (1 - fx) + d * fx) * fz) / 10.0;
    }

    /** Highest ground the world type has room for (see the corinthio dimension type). */
    public static int maxGround = 1500;

    /** Y of the top solid ground block: 1 block per metre, the region's base elevation at y 63. */
    public int groundY(int x, int z) {
        int y = SEA + (int) Math.round(elevation(x + 0.5, z + 0.5));
        return Math.max(-40, Math.min(maxGround, y));
    }

    // ------------------------------------------------------------------ index

    static long key(int cx, int cz) { return ((long) cx << 32) ^ (cz & 0xffffffffL); }

    static void add(Long2ObjectOpenHashMap<IntArrayList> idx, double x0, double z0, double x1, double z1, int id) {
        int cx0 = (int) Math.floor(x0) >> CELL_SHIFT, cx1 = (int) Math.floor(x1) >> CELL_SHIFT;
        int cz0 = (int) Math.floor(z0) >> CELL_SHIFT, cz1 = (int) Math.floor(z1) >> CELL_SHIFT;
        for (int cx = cx0; cx <= cx1; cx++)
            for (int cz = cz0; cz <= cz1; cz++)
                idx.computeIfAbsent(key(cx, cz), k -> new IntArrayList(4)).add(id);
    }

    static void query(Long2ObjectOpenHashMap<IntArrayList> idx, int x0, int z0, int x1, int z1, IntConsumer out) {
        int cx0 = x0 >> CELL_SHIFT, cx1 = x1 >> CELL_SHIFT, cz0 = z0 >> CELL_SHIFT, cz1 = z1 >> CELL_SHIFT;
        if (cx0 == cx1 && cz0 == cz1) {
            IntArrayList l = idx.get(key(cx0, cz0));
            if (l != null) l.forEach(out);
            return;
        }
        IntOpenHashSet seen = new IntOpenHashSet();
        for (int cx = cx0; cx <= cx1; cx++)
            for (int cz = cz0; cz <= cz1; cz++) {
                IntArrayList l = idx.get(key(cx, cz));
                if (l == null) continue;
                for (int i = 0; i < l.size(); i++) {
                    int v = l.getInt(i);
                    if (seen.add(v)) out.accept(v);
                }
            }
    }

    public void buildIndex() {
        for (Building b : buildings) if (!b.skip) add(bIdx, b.poly.minX, b.poly.minZ, b.poly.maxX, b.poly.maxZ, b.id);
        for (int i = 0; i < areas.size(); i++) { Poly p = areas.get(i).poly; add(aIdx, p.minX, p.minZ, p.maxX, p.maxZ, i); }
        for (int i = 0; i < lines.size(); i++) {
            Line l = lines.get(i);
            double pad = l.hw + 3;
            for (int k = 0; k + 1 < l.xs.length; k++)
                add(lIdx, Math.min(l.xs[k], l.xs[k + 1]) - pad, Math.min(l.zs[k], l.zs[k + 1]) - pad,
                        Math.max(l.xs[k], l.xs[k + 1]) + pad, Math.max(l.zs[k], l.zs[k + 1]) + pad, i);
        }
    }

    public void buildTreeIndex() {
        tIdx.clear();
        for (int i = 0; i < treeX.length; i++) add(tIdx, treeX[i] - 6, treeZ[i] - 6, treeX[i] + 6, treeZ[i] + 6, i);
    }

    public void buildings(int x0, int z0, int x1, int z1, IntConsumer c) { query(bIdx, x0, z0, x1, z1, c); }
    public void areas(int x0, int z0, int x1, int z1, IntConsumer c) { query(aIdx, x0, z0, x1, z1, c); }
    public void lines(int x0, int z0, int x1, int z1, IntConsumer c) { query(lIdx, x0, z0, x1, z1, c); }
    public void trees(int x0, int z0, int x1, int z1, IntConsumer c) { query(tIdx, x0, z0, x1, z1, c); }

    public void setTrees(int[] xs, int[] zs, String[] kinds) { treeX = xs; treeZ = zs; treeKind = kinds; }
}
