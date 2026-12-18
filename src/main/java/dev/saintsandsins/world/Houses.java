package dev.saintsandsins.world;

import net.minecraft.block.*;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.block.enums.SlabType;
import net.minecraft.util.math.Direction;

import java.util.Set;

/**
 * Detached houses for suburban cities (High Point / Jamestown): one or two storeys under a pitched roof that
 * follows the footprint (hipped for mapped outlines, gabled for surveyed houses), brick or painted siding with
 * a brick foundation, windows on every storey and the front door on the side facing the street.
 */
public final class Houses {
    private Houses() {}

    static final Set<String> RESIDENTIAL = Set.of("house", "detached", "residential", "semidetached_house", "bungalow", "terrace", "farm", "cabin");
    static final Set<String> SMALL = Set.of("yes", "garage", "garages", "shed", "carport", "hut");

    /** Roof covering and the matching half slab. */
    public record Roof(Block full, Block slab) {}

    public static final Roof SHINGLE_DARK = new Roof(Blocks.DEEPSLATE_TILES, Blocks.DEEPSLATE_TILE_SLAB);
    public static final Roof SHINGLE_BLACK = new Roof(Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.POLISHED_BLACKSTONE_BRICK_SLAB);
    public static final Roof SHINGLE_GRAY = new Roof(Blocks.STONE_BRICKS, Blocks.STONE_BRICK_SLAB);
    public static final Roof SHINGLE_BROWN = new Roof(Blocks.SPRUCE_PLANKS, Blocks.SPRUCE_SLAB);
    public static final Roof METAL_GREEN = new Roof(Blocks.WAXED_OXIDIZED_CUT_COPPER, Blocks.WAXED_OXIDIZED_CUT_COPPER_SLAB);
    public static final Roof SLATE = new Roof(Blocks.DEEPSLATE_BRICKS, Blocks.DEEPSLATE_BRICK_SLAB);
    static final Roof[] ROOFS = {SHINGLE_DARK, SHINGLE_DARK, SHINGLE_BLACK, SHINGLE_GRAY, SHINGLE_BROWN};

    static final Block[] SIDING = {Blocks.WHITE_CONCRETE, Blocks.WHITE_CONCRETE, Blocks.SMOOTH_SANDSTONE, Blocks.WHITE_TERRACOTTA,
            Blocks.BIRCH_PLANKS, Blocks.LIGHT_GRAY_CONCRETE, Blocks.CALCITE};

    static int hash(int v) {
        int h = v * 0x9E3779B9;
        h ^= h >>> 15;
        h *= 0x85EBCA6B;
        return (h ^ h >>> 13) & 0x7fffffff;
    }

    /** Marks and styles the houses. Surveyed houses (b.surveyed) keep the style they were given. */
    public static void resolve(RegionData data) { resolve(data, false); }

    /** onlySurveyed: style just the houses already given a survey or record (D.C.), not every residential outline. */
    public static void resolve(RegionData data, boolean onlySurveyed) {
        for (RegionData.Building b : data.buildings) {
            if (b.part || (onlySurveyed && !b.surveyed)) continue;
            String kind = b.kind == null ? "" : b.kind;
            double area = b.poly.area();
            boolean res = RESIDENTIAL.contains(kind) || (SMALL.contains(kind) && area < 350 && b.name.isEmpty());
            if (!b.surveyed && !b.church && !b.flats && (!res || area > 600)) continue;
            b.house = true;
            int h = hash(b.id * 31 + 7);
            if (b.church) { // red brick, tall walls, a steep roof, a steeple over the door
                b.stories = 3;
                b.pitch = 0.75;
                b.wall = Blocks.BRICKS.getDefaultState();
                b.roofStyle = (h & 1) == 0 ? SHINGLE_DARK : SHINGLE_GRAY;
                b.steeple = area > 150;
                b.trim = Blocks.WHITE_CONCRETE.getDefaultState();
            } else if (b.flats) { // garden apartments: two or three storeys under a low hipped roof
                b.stories = b.levels > 0 ? (int) Math.max(2, Math.min(5, Math.round(b.levels))) : 2 + (h % 2);
                b.pitch = 0.35;
                b.wall = ((h % 100) < 55 ? Blocks.BRICKS : SIDING[(h >>> 8) % SIDING.length]).getDefaultState();
                b.roofStyle = ROOFS[(h >>> 12) % ROOFS.length];
                b.trim = Blocks.WHITE_CONCRETE.getDefaultState();
            } else if (!b.surveyed) {
                boolean shed = area < 45 || kind.equals("garage") || kind.equals("shed") || kind.equals("carport");
                b.stories = shed ? 1 : b.levels > 0 ? (int) Math.max(1, Math.min(3, Math.round(b.levels))) : area < 140 ? 1 : (h % 10 < 4 ? 2 : 1);
                b.pitch = shed ? 0.35 : 0.5;
                boolean brick = h % 100 < 45;
                b.wall = (brick ? Blocks.BRICKS : SIDING[(h >>> 8) % SIDING.length]).getDefaultState();
                b.roofStyle = ROOFS[(h >>> 12) % ROOFS.length];
                b.trim = Blocks.WHITE_CONCRETE.getDefaultState();
            }
            b.window = Blocks.GLASS.getDefaultState();
            b.floor = Blocks.OAK_PLANKS.getDefaultState();
            b.wallTop = b.base + 3 * b.stories - 1;
            b.top = b.wallTop + roofRise(b) + 1;
            b.lo = b.base;
        }
    }

    static int roofRise(RegionData.Building b) {
        double half = b.gable ? b.rhw : Math.min(b.poly.maxX - b.poly.minX, b.poly.maxZ - b.poly.minZ) / 2;
        return (int) Math.ceil(Math.min(7, half * b.pitch));
    }

    /** Puts each house's front door on the wall facing the nearest street. Needs the line index. */
    public static void doors(RegionData data) {
        for (RegionData.Building b : data.buildings) {
            if (!b.house || b.doorX != Integer.MIN_VALUE) continue;
            double[] c = b.poly.centroid();
            double[] best = {1e9, 0, 0};
            int cx = (int) Math.floor(c[0]), cz = (int) Math.floor(c[1]);
            data.lines(cx - 50, cz - 50, cx + 50, cz + 50, id -> {
                RegionData.Line l = data.lines.get(id);
                if (l.prio < 5 || l.bridge) return;
                for (int k = 0; k + 1 < l.xs.length; k++) {
                    double[] q = nearest(c[0], c[1], l.xs[k], l.zs[k], l.xs[k + 1], l.zs[k + 1]);
                    double d = Math.hypot(q[0] - c[0], q[1] - c[1]);
                    if (d < best[0]) { best[0] = d; best[1] = q[0]; best[2] = q[1]; }
                }
            });
            if (best[0] > 1e8) continue;
            // the point on the outline nearest that street point, nudged just inside
            Poly p = b.poly;
            double bd = 1e9, px = 0, pz = 0;
            for (int e = 0; e < p.ex1.length; e++) {
                double[] q = nearest(best[1], best[2], p.ex1[e], p.ez1[e], p.ex2[e], p.ez2[e]);
                double d = Math.hypot(q[0] - best[1], q[1] - best[2]);
                if (d < bd) { bd = d; px = q[0]; pz = q[1]; }
            }
            double ix = c[0] - px, iz = c[1] - pz, il = Math.hypot(ix, iz);
            if (il < 1e-6) continue;
            int dx = (int) Math.floor(px + ix / il * 0.6), dz = (int) Math.floor(pz + iz / il * 0.6);
            if (!p.contains(dx + 0.5, dz + 0.5)) continue;
            b.doorX = dx; b.doorZ = dz;
            double ox = best[1] - c[0], oz = best[2] - c[1];
            b.doorFacing = Math.abs(ox) > Math.abs(oz) ? (ox > 0 ? Direction.EAST : Direction.WEST) : (oz > 0 ? Direction.SOUTH : Direction.NORTH);
        }
    }

    static double[] nearest(double px, double pz, double ax, double az, double bx, double bz) {
        double dx = bx - ax, dz = bz - az, l2 = dx * dx + dz * dz;
        double t = l2 < 1e-9 ? 0 : Math.max(0, Math.min(1, ((px - ax) * dx + (pz - az) * dz) / l2));
        return new double[]{ax + t * dx, az + t * dz};
    }

    /** Distance from the column centre to the outline (hipped roofs) or to the eaves (gabled). */
    static double inset(RegionData.Building b, double x, double z) {
        if (b.gable) {
            double dx = x - b.rcx, dz = z - b.rcz, a = Math.toRadians(b.rang);
            double v = -dx * Math.sin(a) + dz * Math.cos(a);
            return b.rhw - Math.abs(v);
        }
        Poly p = b.poly;
        double best = 1e9;
        for (int e = 0; e < p.ex1.length; e++) {
            double[] q = nearest(x, z, p.ex1[e], p.ez1[e], p.ex2[e], p.ez2[e]);
            best = Math.min(best, Math.hypot(q[0] - x, q[1] - z));
        }
        return best;
    }

    /** Is the column on a gable end wall (the short walls of a gabled house)? */
    static boolean gableEnd(RegionData.Building b, double x, double z) {
        if (!b.gable) return false;
        double dx = x - b.rcx, dz = z - b.rcz, a = Math.toRadians(b.rang);
        double u = dx * Math.cos(a) + dz * Math.sin(a);
        return Math.abs(u) > b.rhd - 1.0;
    }

    /** Draws one column of a house. {@code edge}: this column is on the outside wall. */
    static void column(ChunkBuf buf, int lx, int lz, int x, int z, RegionData.Building b, boolean edge, boolean runsAlongZ) {
        int base = b.base, wt = b.wallTop;
        int along = runsAlongZ ? z : x;
        if (b.porch) { // an open porch: deck, posts and rail on the edge, a low roof
            buf.set(lx, base - 1, lz, Blocks.SPRUCE_PLANKS.getDefaultState());
            for (int y = base; y <= wt; y++) buf.set(lx, y, lz, null);
            if (edge && Math.floorMod(along, 3) == 0) buf.fill(lx, lz, base, wt, b.frame != null ? b.frame : Blocks.WHITE_CONCRETE.getDefaultState());
            else if (edge) buf.set(lx, base, lz, Blocks.SPRUCE_FENCE.getDefaultState());
            if (x == b.doorX && z == b.doorZ) buf.set(lx, base, lz, null);
            buf.set(lx, wt + 1, lz, b.roofStyle.slab().getDefaultState().with(SlabBlock.TYPE, SlabType.BOTTOM));
            return;
        }
        boolean door = x == b.doorX && z == b.doorZ;
        BlockState plinth = b.plinth != null ? b.plinth : Blocks.BRICKS.getDefaultState();
        for (int y = base; y <= wt; y++) {
            int r = (y - base) % 3;
            BlockState s;
            if (edge) {
                int m = Math.floorMod(along, 4);
                boolean low = b.ground != null && y < base + 3;           // a stone ground storey under timber
                BlockState wall = low ? b.ground : b.wall;
                if (y == base && !wall.equals(plinth) && b.ground == null) s = plinth; // the foundation course
                else if (b.church && b.spire != null ? (m == 1 && y >= base + 2 && y <= wt - 1)          // tall nave lights
                        : r >= 1 && (m == 1 || (m == 2 && !b.narrow)) && y > base) s = b.window;
                else if (b.frame != null && !low && (m == 0 || r == 0)) s = b.frame; // posts and storey beams
                else s = wall;
            } else s = r == 0 && y > base && !(b.church && b.spire != null) ? b.floor : null;   // a stone church is open to the roof
            buf.set(lx, y, lz, s);
        }
        buf.set(lx, base - 1, lz, edge ? plinth : b.floor);
        if (door) {
            BlockState d = Blocks.DARK_OAK_DOOR.getDefaultState().with(DoorBlock.FACING, b.doorFacing);
            buf.set(lx, base, lz, d.with(DoorBlock.HALF, DoubleBlockHalf.LOWER));
            buf.set(lx, base + 1, lz, d.with(DoorBlock.HALF, DoubleBlockHalf.UPPER));
        }
        if (!edge && (x + z) % 5 == 0) buf.set(lx, base + 2, lz, Blocks.LIGHT.getDefaultState());
        // the roof
        double e = inset(b, x + 0.5, z + 0.5);
        double rise = Math.max(0, Math.min(7, e * b.pitch));
        int whole = (int) Math.floor(rise);
        boolean end = gableEnd(b, x + 0.5, z + 0.5);
        BlockState full = end && edge ? b.wall : b.roofStyle.full().getDefaultState();
        for (int y = wt + 1; y <= wt + 1 + whole; y++) buf.set(lx, y, lz, (end && edge && y < wt + 1 + whole) ? b.wall : (y == wt + 1 + whole ? b.roofStyle.full().getDefaultState() : full));
        if (rise - whole >= 0.5) buf.set(lx, wt + 2 + whole, lz, b.roofStyle.slab().getDefaultState().with(SlabBlock.TYPE, SlabType.BOTTOM));
        int tx = b.doorX - b.doorFacing.getOffsetX(), tz = b.doorZ - b.doorFacing.getOffsetZ();   // one block in from the door
        if (b.steeple && b.spire != null && b.doorX != Integer.MIN_VALUE && Math.abs(x - tx) <= 1 && Math.abs(z - tz) <= 1) {
            // a square stone bell tower over the door, open at the belfry, under a short pyramid cap
            int top = b.top;
            boolean mid = x == tx && z == tz;
            buf.fill(lx, lz, wt + 1, top + 6, b.wall);
            if (!mid) { buf.set(lx, top + 4, lz, null); buf.set(lx, top + 5, lz, null); }
            else { buf.fill(lx, lz, wt + 1, top + 3, null); buf.set(lx, top + 4, lz, null); buf.set(lx, top + 5, lz, Blocks.BELL.getDefaultState()); }
            buf.set(lx, top + 7, lz, b.spire);
            if (mid) buf.fill(lx, lz, top + 8, top + 10, b.spire);
        } else if (b.steeple && b.doorX != Integer.MIN_VALUE && Math.abs(x - b.doorX) <= 1 && Math.abs(z - b.doorZ) <= 1) {
            int top = wt + 2 + whole;
            buf.fill(lx, lz, wt + 1, top + 4, b.wall);                                            // the brick tower
            buf.fill(lx, lz, top + 5, top + 8, Blocks.WHITE_CONCRETE.getDefaultState());           // the white belfry
            if (x == b.doorX && z == b.doorZ) {
                buf.fill(lx, lz, top + 9, top + 18, Blocks.WHITE_CONCRETE.getDefaultState());      // the spire
                buf.set(lx, top + 19, lz, Blocks.LIGHTNING_ROD.getDefaultState());
                buf.set(lx, top + 6, lz, Blocks.BELL.getDefaultState());
            } else buf.set(lx, top + 6, lz, null);
        }
        if (b.chimney && Math.abs(x - b.chimX) <= 0 && Math.abs(z - b.chimZ) <= 0)
            buf.fill(lx, lz, base, wt + 3 + whole, plinth);
    }
}
