package dev.saintsandsins;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.StairsBlock;
import net.minecraft.block.enums.BlockHalf;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.state.property.Properties;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

/**
 * The starting camps of the other four factions, built once per world where each faction's new characters arrive
 * (the Sons' camp is {@link SonsCamp}). Every camp keeps the arrival spot and its two greeters' spots clear.
 * <ul>
 *   <li>Eastwatch: the crown's toll fort on the Wilkes road, a stone curtain wall with gates east and west, a keep,
 *   barracks and a toll bar.</li>
 *   <li>Free Fork: the Ashen's untaxed market, no wall, a ring of patched shacks, awninged stalls, a forge and a powder
 *   store.</li>
 *   <li>The Wheel's waystation at Banner Elk: a ring of standing stones laid out as a wheel, a fieldstone herb-house
 *   under slate, and a brewing yard.</li>
 *   <li>The Mishi: a shrine on each Sin's knob of the Seven Devils, and the gate of the temple town in the bowl.</li>
 * </ul>
 */
final class Camps {
    private Camps() {}

    static void buildAll(ServerWorld w) {
        eastwatch(w, 12151, -5101);
        int[] ff = Prologue.startOf(Faction.ASHEN, null), wh = Prologue.startOf(Faction.WHEEL, null);
        freeFork(w, ff[0], ff[1]);
        wheel(w, wh[0], wh[1]);
        sevenDevils(w, -5500, 2994);
        for (Sin s : Sin.values()) {
            int[] at = Prologue.startOf(Faction.MISHI, s);
            shrine(w, at[0], at[1], s);
        }
    }

    // ------------------------------------------------------------------ siting

    private static final java.util.Map<String, int[]> SITED = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * The nearest spot to (x, z), within 80 blocks, where a camp of the given reach (yard plus bank) touches no mapped
     * building and no water and the ground is gentle. Returns {x, z, 0}; keeps (x, z) if nothing better is found.
     */
    static int[] sited(String name, int x, int z, int reach) {
        return SITED.computeIfAbsent(name, k -> {
            dev.saintsandsins.world.RegionData d = dev.saintsandsins.world.CorinthioWorld.get().data;
            SiteCheck.Rule rule = new SiteCheck.Rule(reach, 0.4, false, false);
            for (int rad = 0; rad <= 80; rad += 2)
                for (int a = 0, n = Math.max(1, rad * 3); a < n; a++) {
                    int px = x + (int) Math.round(rad * Math.cos(a * 2 * Math.PI / n)), pz = z + (int) Math.round(rad * Math.sin(a * 2 * Math.PI / n));
                    if (!clear(d, px, pz, reach) || SiteCheck.score(d, px, pz, rule).problem(rule) != null) continue;
                    if (rad > 0) SaintsAndSins.LOG.info("{}: moved {} blocks to {} {} to keep clear of buildings and water", name, rad, px, pz);
                    return new int[]{px, pz, 0};
                }
            SaintsAndSins.LOG.warn("{}: no clear ground within 80 blocks of {} {}", name, x, z);
            return new int[]{x, z, 0};
        });
    }

    /** No mapped building's box and no water within `reach` (a square) of (x, z). */
    static boolean clear(dev.saintsandsins.world.RegionData d, int x, int z, int reach) {
        boolean[] hit = {false};
        d.buildings(x - reach, z - reach, x + reach, z + reach, id -> {
            dev.saintsandsins.world.RegionData.Building b = d.buildings.get(id);
            if (!b.skip && b.poly.maxX >= x - reach && b.poly.minX <= x + reach && b.poly.maxZ >= z - reach && b.poly.minZ <= z + reach) hit[0] = true;
        });
        if (hit[0]) return false;
        for (int dx = -reach; dx <= reach; dx += 3) for (int dz = -reach; dz <= reach; dz += 3) if (SiteCheck.wet(d, x + dx, z + dz)) return false;
        return true;
    }

    // ------------------------------------------------------------------ helpers

    static BlockState B(Block b) { return b.getDefaultState(); }
    static BlockState stair(Block b, Direction facing) { return b.getDefaultState().with(StairsBlock.FACING, facing); }
    static BlockState stairTop(Block b, Direction facing) { return stair(b, facing).with(StairsBlock.HALF, BlockHalf.TOP); }

    static void set(ServerWorld w, int x, int y, int z, BlockState s) { w.setBlockState(new BlockPos(x, y, z), s); }
    static void fill(ServerWorld w, int x0, int y0, int z0, int x1, int y1, int z1, BlockState s) {
        for (int x = Math.min(x0, x1); x <= Math.max(x0, x1); x++)
            for (int y = Math.min(y0, y1); y <= Math.max(y0, y1); y++)
                for (int z = Math.min(z0, z1); z <= Math.max(z0, z1); z++) set(w, x, y, z, s);
    }

    /**
     * Levels a yard of radius r round (cx, cz) at the median ground height, with a bank sloping away from it so a cut
     * into a hill leaves no cliff; returns the yard's height (the first block above the ground). Warns when the yard
     * lies over water.
     */
    static int yard(ServerWorld w, String name, int cx, int cz, int r, int slope, BlockState floor) {
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) w.getChunk((cx >> 4) + dx, (cz >> 4) + dz);
        int[] ys = new int[16];
        for (int k = 0; k < 16; k++) ys[k] = Landmarks.top(w, cx + (int) Math.round(r * 0.7 * Math.cos(k * Math.PI / 8)), cz + (int) Math.round(r * 0.7 * Math.sin(k * Math.PI / 8)));
        java.util.Arrays.sort(ys);
        int y = Math.max(w.getSeaLevel() + 1, ys[7]);
        BlockPos.Mutable m = new BlockPos.Mutable();
        int wet = 0, steep = ys[15] - ys[0];
        for (int dx = -r; dx <= r; dx += 3) for (int dz = -r; dz <= r; dz += 3)
            if (!w.getFluidState(m.set(cx + dx, Landmarks.top(w, cx + dx, cz + dz) - 1, cz + dz)).isEmpty()) wet++;
        if (wet > 0 || steep > 10) SaintsAndSins.LOG.warn("{}: {} wet spots and {} blocks of rise under the yard; levelled over them", name, wet, steep);
        BlockState air = B(Blocks.AIR), grass = B(Blocks.GRASS_BLOCK), dirt = B(Blocks.DIRT);
        // fell the trees on the bank and their crowns over it, so no wall of leaves hangs over the yard's edge
        for (int dx = -r - slope; dx <= r + slope; dx++) for (int dz = -r - slope; dz <= r + slope; dz++)
            for (int yy = y + 30; yy >= y - slope - 2; yy--) {
                BlockState s = w.getBlockState(m.set(cx + dx, yy, cz + dz));
                if (s.isIn(net.minecraft.registry.tag.BlockTags.LOGS) || s.isIn(net.minecraft.registry.tag.BlockTags.LEAVES)) w.setBlockState(m, air);
            }
        for (int dx = -r - slope; dx <= r + slope; dx++) for (int dz = -r - slope; dz <= r + slope; dz++) {
            int d = Math.max(Math.abs(dx), Math.abs(dz)) - r, x = cx + dx, z = cz + dz;
            if (d <= 0) {
                for (int yy = y; yy < y + 30; yy++) w.setBlockState(m.set(x, yy, z), air);
                w.setBlockState(m.set(x, y - 1, z), floor);
                for (int yy = y - 2; yy > y - 16 && !w.getBlockState(m.set(x, yy, z)).isOpaqueFullCube(w, m); yy--) w.setBlockState(m, dirt);
            } else {
                int top = Landmarks.top(w, x, z), lo = y - d, hi = y + d - 1;
                if (top > hi) { for (int yy = hi + 1; yy <= top + 1; yy++) w.setBlockState(m.set(x, yy, z), air); w.setBlockState(m.set(x, hi, z), grass); }
                if (top < lo) { for (int yy = top; yy < lo - 1; yy++) w.setBlockState(m.set(x, yy, z), dirt); w.setBlockState(m.set(x, lo - 1, z), grass); }
            }
        }
        return y;
    }

    /** A path of the given block on the yard floor, from (x0, z0) to (x1, z1), `half` blocks either side of its line. */
    static void path(ServerWorld w, int y, int x0, int z0, int x1, int z1, int half, BlockState s) {
        for (int x = Math.min(x0, x1) - (x0 == x1 ? half : 0); x <= Math.max(x0, x1) + (x0 == x1 ? half : 0); x++)
            for (int z = Math.min(z0, z1) - (z0 == z1 ? half : 0); z <= Math.max(z0, z1) + (z0 == z1 ? half : 0); z++) set(w, x, y - 1, z, s);
    }

    /**
     * A framed house: logs at the corners and along the eaves, infill walls with recessed windows behind trapdoor
     * shutters, a door in the middle of one long side, and a gable roof of stairs that overhangs the walls by one block,
     * with a slab ridge and a top-half stair under each eave for depth. Its ridge runs along x when alongX.
     */
    static void house(ServerWorld w, int x0, int z0, int x1, int z1, int y, int wallH, Block frame, Block infill, Block roof, Block roofSlab, Block trapdoor, Direction door) {
        boolean alongX = (x1 - x0) >= (z1 - z0);
        BlockState log = B(frame), wall = B(infill), air = B(Blocks.AIR);
        fill(w, x0, y - 1, z0, x1, y - 1, z1, B(Blocks.SPRUCE_PLANKS));   // a board floor
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) {
            boolean edgeX = x == x0 || x == x1, edgeZ = z == z0 || z == z1;
            if (!edgeX && !edgeZ) { fill(w, x, y, z, x, y + wallH + 6, z, air); continue; }
            boolean corner = edgeX && edgeZ;
            for (int k = 0; k < wallH; k++) {
                boolean eave = k == wallH - 1, sill = k == 0;
                int along = edgeX ? z - z0 : x - x0, len = edgeX ? z1 - z0 : x1 - x0;
                boolean window = !corner && !eave && !sill && k <= 2 && along % 3 == 2 && along < len;
                set(w, x, y + k, z, corner || eave || sill ? log : window ? B(Blocks.GLASS_PANE) : wall);
            }
        }
        // shutters either side of each window
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) {
            for (int k = 1; k <= 2; k++) {
                if (!w.getBlockState(new BlockPos(x, y + k, z)).isOf(Blocks.GLASS_PANE)) continue;
                Direction out = x == x0 ? Direction.WEST : x == x1 ? Direction.EAST : z == z0 ? Direction.NORTH : Direction.SOUTH;
                BlockPos o = new BlockPos(x, y + k, z).offset(out);
                if (w.getBlockState(o).isAir()) w.setBlockState(o, B(trapdoor).with(Properties.HORIZONTAL_FACING, out).with(Properties.OPEN, true).with(Properties.BLOCK_HALF, BlockHalf.TOP));
            }
        }
        // the door, in the middle of its side
        int dx = door == Direction.EAST ? x1 : door == Direction.WEST ? x0 : (x0 + x1) / 2;
        int dz = door == Direction.SOUTH ? z1 : door == Direction.NORTH ? z0 : (z0 + z1) / 2;
        set(w, dx, y, dz, air); set(w, dx, y + 1, dz, air);
        BlockPos lamp = new BlockPos(dx, y + 2, dz).offset(door);
        w.setBlockState(lamp, B(Blocks.LANTERN).with(Properties.HANGING, false));
        // the roof: rows of stairs climbing from both eaves to a slab ridge, one block out past the walls
        int top = y + wallH;
        if (alongX) {
            int lo = z0 - 1, hi = z1 + 1;
            for (int k = 0; lo + k <= hi - k; k++) {
                int a = lo + k, b = hi - k;
                for (int x = x0 - 1; x <= x1 + 1; x++) {
                    if (a == b) { set(w, x, top + k, a, B(roofSlab)); continue; }
                    set(w, x, top + k, a, stair(roof, Direction.SOUTH));
                    set(w, x, top + k, b, stair(roof, Direction.NORTH));
                    if (k == 0) { set(w, x, top - 1, a, stairTop(roof, Direction.NORTH)); set(w, x, top - 1, b, stairTop(roof, Direction.SOUTH)); }
                }
                for (int x : new int[]{x0, x1}) for (int z = a + 1; z < b; z++) set(w, x, top + k, z, wall);   // the gable ends
            }
        } else {
            int lo = x0 - 1, hi = x1 + 1;
            for (int k = 0; lo + k <= hi - k; k++) {
                int a = lo + k, b = hi - k;
                for (int z = z0 - 1; z <= z1 + 1; z++) {
                    if (a == b) { set(w, a, top + k, z, B(roofSlab)); continue; }
                    set(w, a, top + k, z, stair(roof, Direction.EAST));
                    set(w, b, top + k, z, stair(roof, Direction.WEST));
                    if (k == 0) { set(w, a, top - 1, z, stairTop(roof, Direction.WEST)); set(w, b, top - 1, z, stairTop(roof, Direction.EAST)); }
                }
                for (int z : new int[]{z0, z1}) for (int x = a + 1; x < b; x++) set(w, x, top + k, z, wall);
            }
        }
    }

    /** A flag on a pole: fences up from y, and a 3 by 2 cloth at the head with a mark on the fly end. */
    static void flag(ServerWorld w, int x, int y, int z, Block field, Block mark) {
        for (int yy = y; yy <= y + 5; yy++) set(w, x, yy, z, B(Blocks.SPRUCE_FENCE));
        for (int a = 1; a <= 3; a++) for (int b = 0; b < 2; b++) set(w, x + a, y + 4 + b, z, B(a == 3 ? mark : field));
    }

    /**
     * A square stone tower, hollow: chamfered corners with a wall-post pilaster in each notch, a string course of
     * upside-down stairs round the faces every fifth layer, arrow slits, a parapet carried out on a ring of corbels,
     * crenels, and a ladder up the inside.
     */
    static void tower(ServerWorld w, int cx, int cz, int y, int half, int h, Block wallB, Block stairB, Block postB, Direction door) {
        BlockState wall = B(wallB), air = B(Blocks.AIR);
        for (int dx = -half; dx <= half; dx++) for (int dz = -half; dz <= half; dz++) {
            boolean edge = Math.abs(dx) == half || Math.abs(dz) == half, corner = Math.abs(dx) == half && Math.abs(dz) == half;
            for (int k = 0; k < h; k++) {
                boolean slit = edge && !corner && (dx == 0 || dz == 0) && k % 5 == 3;
                set(w, cx + dx, y + k, cz + dz, !edge ? air : corner ? B(postB) : slit ? air : wall);
            }
            if (!edge) set(w, cx + dx, y - 1, cz + dz, B(Blocks.COBBLESTONE));
        }
        // the string courses: a lip of upside-down stairs on every face, stopping short of the corner notches
        for (int k = 5; k < h - 3; k += 5)
            for (int i = -half + 1; i <= half - 1; i++) {
                set(w, cx + i, y + k, cz - half - 1, stairTop(stairB, Direction.SOUTH));
                set(w, cx + i, y + k, cz + half + 1, stairTop(stairB, Direction.NORTH));
                set(w, cx - half - 1, y + k, cz + i, stairTop(stairB, Direction.EAST));
                set(w, cx + half + 1, y + k, cz + i, stairTop(stairB, Direction.WEST));
            }
        fill(w, cx - half + 1, y + h - 1, cz - half + 1, cx + half - 1, y + h - 1, cz + half - 1, B(Blocks.SPRUCE_PLANKS));   // the roof floor
        for (int dx = -half - 1; dx <= half + 1; dx++) for (int dz = -half - 1; dz <= half + 1; dz++) {
            boolean ring = Math.abs(dx) == half + 1 || Math.abs(dz) == half + 1;
            if (!ring) continue;
            boolean corner = Math.abs(dx) == half + 1 && Math.abs(dz) == half + 1;
            Direction in = Math.abs(dx) == half + 1 ? (dx > 0 ? Direction.WEST : Direction.EAST) : (dz > 0 ? Direction.NORTH : Direction.SOUTH);
            set(w, cx + dx, y + h - 2, cz + dz, corner ? wall : stairTop(stairB, in));   // corbels
            set(w, cx + dx, y + h - 1, cz + dz, wall);
            if ((dx + dz) % 2 == 0) set(w, cx + dx, y + h, cz + dz, wall); else set(w, cx + dx, y + h, cz + dz, air);   // crenels
        }
        for (int dx = -half; dx <= half; dx++) for (int dz = -half; dz <= half; dz++)
            if (Math.abs(dx) == half || Math.abs(dz) == half) set(w, cx + dx, y + h - 1, cz + dz, wall);
        int sx = door == Direction.EAST ? 1 : door == Direction.WEST ? -1 : 0, sz = door == Direction.SOUTH ? 1 : door == Direction.NORTH ? -1 : 0;
        fill(w, cx + sx * half, y, cz + sz * half, cx + sx * half, y + 1, cz + sz * half, air);
        set(w, cx + sx * half, y + 2, cz + sz * half, stairTop(stairB, door.getOpposite()));   // a lintel
        for (int k = 0; k < h - 1; k++) set(w, cx - sx * (half - 1), y + k, cz - sz * (half - 1), B(Blocks.LADDER).with(Properties.HORIZONTAL_FACING, door));
        set(w, cx - sx * (half - 1), y + h - 1, cz - sz * (half - 1), air);   // the hatch through the roof floor
    }

    /**
     * A round tower of radius r: a hollow drum, a ring of upside-down stairs a block out at the top carrying a parapet,
     * and a cone of slabs and planks above, stepping in a block for every block it rises.
     */
    static void roundTower(ServerWorld w, int cx, int cz, int y, int r, int h, Block wallB, Block stairB, Block roofB, Block roofSlab) {
        BlockState wall = B(wallB), air = B(Blocks.AIR);
        double lo = (r - 0.5) * (r - 0.5), hi = (r + 0.5) * (r + 0.5), lo1 = (r + 0.5) * (r + 0.5), hi1 = (r + 1.5) * (r + 1.5);
        for (int dx = -r - 1; dx <= r + 1; dx++) for (int dz = -r - 1; dz <= r + 1; dz++) {
            double d2 = dx * dx + dz * dz;
            if (d2 < lo) { for (int k = 0; k < h; k++) set(w, cx + dx, y + k, cz + dz, air); set(w, cx + dx, y - 1, cz + dz, B(Blocks.COBBLESTONE)); }
            else if (d2 < hi) for (int k = 0; k < h; k++) set(w, cx + dx, y + k, cz + dz, k % 6 == 4 && (dx == 0 || dz == 0) ? air : wall);
            else if (d2 < hi1 && d2 >= lo1) {
                Direction in = Math.abs(dx) >= Math.abs(dz) ? (dx > 0 ? Direction.WEST : Direction.EAST) : (dz > 0 ? Direction.NORTH : Direction.SOUTH);
                set(w, cx + dx, y + h - 1, cz + dz, stairTop(stairB, in));
                set(w, cx + dx, y + h, cz + dz, wall);
                if (Math.floorMod(dx + dz, 2) == 0) set(w, cx + dx, y + h + 1, cz + dz, wall);
            }
        }
        for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) if (dx * dx + dz * dz < hi) set(w, cx + dx, y + h, cz + dz, B(Blocks.SPRUCE_PLANKS));
        for (int k = 0; k <= r; k++) {   // the cone, set back inside the parapet
            int rr = r - k;
            for (int dx = -rr; dx <= rr; dx++) for (int dz = -rr; dz <= rr; dz++) {
                double d2 = dx * dx + dz * dz;
                if (d2 <= (rr + 0.5) * (rr + 0.5) && d2 >= (rr - 0.5) * (rr - 0.5)) set(w, cx + dx, y + h + 2 + k, cz + dz, B(k == r ? roofSlab : roofB));
            }
        }
    }

    // ------------------------------------------------------------------ Eastwatch, the crown's toll fort

    static void eastwatch(ServerWorld w, int cx, int cz) {
        int r = 15, y = yard(w, "Eastwatch", cx, cz, r, 8, B(Blocks.GRAVEL));
        path(w, y, cx - r - 6, cz, cx + r + 6, cz, 1, B(Blocks.COBBLESTONE));   // the Wilkes road runs through, east to west
        BlockState wall = B(Blocks.STONE_BRICKS), mossy = B(Blocks.MOSSY_STONE_BRICKS), cap = B(Blocks.STONE_BRICK_SLAB);
        // the curtain wall: five high with a parapet, buttressed every fourth block, gates east and west
        for (int i = -r; i <= r; i++) for (int[] c : new int[][]{{i, -r}, {i, r}, {-r, i}, {r, i}}) {
            if (Math.abs(c[0]) == r && Math.abs(c[1]) <= 2) continue;
            int x = cx + c[0], z = cz + c[1];
            boolean worn = Math.floorMod(c[0] * 7 + c[1] * 13, 5) == 0;
            for (int k = 0; k < 5; k++) set(w, x, y + k, z, worn ? mossy : wall);
            if (Math.floorMod(c[0] + c[1], 2) == 0) set(w, x, y + 5, z, wall); else set(w, x, y + 5, z, cap);
        }
        for (int i = -r + 4; i <= r - 4; i += 4) for (int[] c : new int[][]{{i, -r - 1}, {i, r + 1}, {-r - 1, i}, {r + 1, i}}) {
            if (Math.abs(c[1]) <= 2 && Math.abs(c[0]) > r) continue;
            Direction in = Math.abs(c[0]) > r ? (c[0] > 0 ? Direction.WEST : Direction.EAST) : (c[1] > 0 ? Direction.NORTH : Direction.SOUTH);
            set(w, cx + c[0], y, cz + c[1], wall); set(w, cx + c[0], y + 1, cz + c[1], stair(Blocks.STONE_BRICK_STAIRS, in));
        }
        // gatehouses: an arch of stairs over each gate, a walk over it, and a toll bar of fence gates across the road
        for (int s : new int[]{-1, 1}) {
            int gx = cx + s * r;
            for (int dz = -3; dz <= 3; dz++) for (int k = 0; k <= 7; k++) {
                boolean opening = Math.abs(dz) <= 2 && k <= 3;
                if (!opening) set(w, gx, y + k, cz + dz, k == 7 && dz % 2 != 0 ? cap : wall);
            }
            for (int dz : new int[]{-2, 2}) set(w, gx, y + 3, cz + dz, stairTop(Blocks.STONE_BRICK_STAIRS, dz < 0 ? Direction.NORTH : Direction.SOUTH));
            for (int dz = -2; dz <= 2; dz++) set(w, gx - s * 3, y, cz + dz, B(Blocks.SPRUCE_FENCE_GATE).with(Properties.HORIZONTAL_FACING, Direction.EAST));
            set(w, gx - s * 3, y, cz - 3, B(Blocks.SPRUCE_LOG)); set(w, gx - s * 3, y + 1, cz - 3, B(Blocks.LANTERN));
        }
        // the toll booth by the east gate
        house(w, cx + 7, cz - 7, cx + 10, cz - 4, y, 4, Blocks.SPRUCE_LOG, Blocks.STONE_BRICKS, Blocks.DEEPSLATE_TILE_STAIRS, Blocks.DEEPSLATE_TILE_SLAB, Blocks.SPRUCE_TRAPDOOR, Direction.SOUTH);
        // the keep in the north-west corner, and the barracks along the north wall
        tower(w, cx - 9, cz - 9, y, 3, 17, Blocks.STONE_BRICKS, Blocks.STONE_BRICK_STAIRS, Blocks.COBBLESTONE_WALL, Direction.SOUTH);
        // round towers on the four corners of the curtain, their parapets on corbels and their cones in dark slate
        for (int sx : new int[]{-1, 1}) for (int sz : new int[]{-1, 1}) if (!(sx < 0 && sz < 0)) roundTower(w, cx + sx * r, cz + sz * r, y, 3, 8, Blocks.STONE_BRICKS, Blocks.STONE_BRICK_STAIRS, Blocks.DEEPSLATE_TILES, Blocks.DEEPSLATE_TILE_SLAB);
        house(w, cx - 3, cz - 13, cx + 12, cz - 9, y, 5, Blocks.DARK_OAK_LOG, Blocks.STONE_BRICKS, Blocks.DEEPSLATE_TILE_STAIRS, Blocks.DEEPSLATE_TILE_SLAB, Blocks.DARK_OAK_TRAPDOOR, Direction.SOUTH);
        // the yard: a well, a stable along the south wall, a smithy corner, crown flags on the keep and gates
        fill(w, cx - 7, y, cz + 6, cx - 5, y, cz + 8, B(Blocks.COBBLESTONE_WALL)); set(w, cx - 6, y, cz + 7, B(Blocks.WATER_CAULDRON).with(Properties.LEVEL_3, 3));
        for (int x = 2; x <= 12; x++) { set(w, cx + x, y, cz + 9, B(Blocks.OAK_FENCE)); if (x % 3 == 0) set(w, cx + x, y, cz + 12, B(Blocks.HAY_BLOCK)); }
        for (int x = 2; x <= 12; x++) set(w, cx + x, y + 3, cz + 12, stair(Blocks.SPRUCE_STAIRS, Direction.NORTH));
        for (int x : new int[]{2, 7, 12}) fill(w, cx + x, y, cz + 11, cx + x, y + 2, cz + 11, B(Blocks.SPRUCE_FENCE));   // posts under the stable roof
        for (int x = 2; x <= 12; x++) set(w, cx + x, y + 3, cz + 11, B(Blocks.SPRUCE_SLAB));
        set(w, cx - 12, y, cz + 12, B(Blocks.ANVIL)); set(w, cx - 11, y, cz + 12, B(Blocks.BLAST_FURNACE)); set(w, cx - 10, y, cz + 12, B(Blocks.GRINDSTONE));
        flag(w, cx - 9, y + 17, cz - 9, Blocks.BLUE_WOOL, Blocks.YELLOW_WOOL);
        for (int s : new int[]{-1, 1}) flag(w, cx + s * r, y + 8, cz - 3, Blocks.BLUE_WOOL, Blocks.YELLOW_WOOL);
        SaintsAndSins.LOG.info("Built Eastwatch at {} {} {}", cx, y, cz);
    }

    // ------------------------------------------------------------------ Free Fork, the Ashen market

    static void freeFork(ServerWorld w, int cx, int cz) {
        int r = 14, y = yard(w, "Free Fork", cx, cz, r, 7, B(Blocks.COARSE_DIRT));
        java.util.Random rng = new java.util.Random(cx * 31L + cz);
        path(w, y, cx, cz - r - 4, cx, cz + r + 4, 1, B(Blocks.DIRT_PATH));
        // shacks of whatever boards came to hand, in a loose ring, each with a lean-to roof of slabs
        Block[][] boards = {{Blocks.SPRUCE_PLANKS, Blocks.SPRUCE_SLAB}, {Blocks.OAK_PLANKS, Blocks.OAK_SLAB}, {Blocks.BIRCH_PLANKS, Blocks.BIRCH_SLAB}, {Blocks.DARK_OAK_PLANKS, Blocks.DARK_OAK_SLAB}};
        int[][] shacks = {{-12, -12}, {-7, -13}, {6, -12}, {-13, -2}, {9, 4}, {-12, 8}, {4, 10}};
        for (int[] s : shacks) {
            int x0 = cx + s[0], z0 = cz + s[1], wd = 4 + rng.nextInt(2), dp = 3 + rng.nextInt(2);
            for (int x = x0; x <= x0 + wd; x++) for (int z = z0; z <= z0 + dp; z++) {
                boolean edge = x == x0 || x == x0 + wd || z == z0 || z == z0 + dp;
                for (int k = 0; k < 3; k++) {
                    if (!edge) { set(w, x, y + k, z, B(Blocks.AIR)); continue; }
                    Block[] b = boards[rng.nextInt(boards.length)];
                    boolean post = (x == x0 || x == x0 + wd) && (z == z0 || z == z0 + dp);
                    set(w, x, y + k, z, post ? B(Blocks.STRIPPED_SPRUCE_LOG) : B(b[0]));
                }
                Block[] b = boards[rng.nextInt(boards.length)];
                set(w, x, y + 3, z, B(b[1]));   // the lean-to: flat slabs patched from four woods
            }
            int dx = x0 + wd / 2, dz = s[1] < 0 ? z0 + dp : z0;
            set(w, dx, y, dz, B(Blocks.AIR)); set(w, dx, y + 1, dz, B(Blocks.AIR));
            set(w, x0 + 1, y + 1, s[1] < 0 ? z0 + dp : z0, B(Blocks.IRON_BARS));   // a barred window
            set(w, x0, y + 4, z0, B(Blocks.COBBLESTONE)); set(w, x0, y + 5, z0, B(Blocks.CAMPFIRE));   // a stovepipe, smoking
        }
        // the stalls round the middle: fence posts with striped wool awnings in the Ashen's rust and black
        int[][] stalls = {{-6, -4}, {4, -5}, {-7, 3}, {5, 2}};
        for (int[] s : stalls) {
            int x0 = cx + s[0], z0 = cz + s[1];
            for (int[] p : new int[][]{{0, 0}, {2, 0}, {0, 2}, {2, 2}}) fill(w, x0 + p[0], y, z0 + p[1], x0 + p[0], y + 2, z0 + p[1], B(Blocks.SPRUCE_FENCE));
            for (int a = -1; a <= 3; a++) for (int b = 0; b <= 2; b++) set(w, x0 + a, y + 3, z0 + b, B((a + 1) % 2 == 0 ? Blocks.ORANGE_WOOL : Blocks.BLACK_WOOL));
            set(w, x0 + 1, y, z0 + 1, B(Blocks.BARREL)); set(w, x0 + 1, y + 1, z0 + 1, B(Blocks.SPRUCE_TRAPDOOR));
        }
        // the forge: a stone hearth with a tall chimney, an anvil and a quench trough
        fill(w, cx + 10, y, cz - 4, cx + 12, y, cz - 2, B(Blocks.COBBLESTONE));
        set(w, cx + 11, y + 1, cz - 3, B(Blocks.BLAST_FURNACE)); fill(w, cx + 12, y + 1, cz - 4, cx + 12, y + 6, cz - 4, B(Blocks.BRICKS));
        set(w, cx + 12, y + 7, cz - 4, B(Blocks.CAMPFIRE));
        set(w, cx + 9, y, cz - 3, B(Blocks.ANVIL)); set(w, cx + 9, y, cz - 1, B(Blocks.WATER_CAULDRON).with(Properties.LEVEL_3, 3));
        // the powder store, set apart behind a wall of sandbags, and a scrap heap of old copper and iron
        fill(w, cx - 6, y, cz + 10, cx - 2, y, cz + 10, B(Blocks.MUD_BRICK_WALL));
        for (int x = -6; x <= -2; x++) set(w, cx + x, y, cz + 12, B(x % 2 == 0 ? Blocks.BARREL : Blocks.TNT));
        int[][] scrap = {{11, 10}, {12, 10}, {11, 11}, {12, 9}, {13, 11}};
        for (int[] s : scrap) set(w, cx + s[0], y, cz + s[1], B(rng.nextBoolean() ? Blocks.OXIDIZED_COPPER : Blocks.IRON_BLOCK));
        set(w, cx + 12, y + 1, cz + 10, B(Blocks.WEATHERED_COPPER)); set(w, cx + 11, y + 1, cz + 10, B(Blocks.IRON_BARS));
        flag(w, cx - 2, y, cz - 8, Blocks.ORANGE_WOOL, Blocks.BLACK_WOOL);
        SaintsAndSins.LOG.info("Built Free Fork at {} {} {}", cx, y, cz);
    }

    // ------------------------------------------------------------------ the Wheel's waystation at Banner Elk

    static void wheel(ServerWorld w, int cx, int cz) {
        int r = 13, y = yard(w, "the Wheel's waystation", cx, cz, r, 7, B(Blocks.GRASS_BLOCK));
        // the wheel: a rim of standing stones, spokes of gravel and a hub stone
        for (int k = 0; k < 12; k++) {
            double a = k * Math.PI / 6;
            int x = cx + (int) Math.round(Math.cos(a) * 8), z = cz + (int) Math.round(Math.sin(a) * 8);
            int h = 3 + (k % 3 == 0 ? 1 : 0);
            for (int j = 0; j < h; j++) set(w, x, y + j, z, B(j == h - 1 ? Blocks.MOSSY_COBBLESTONE : (j + k) % 2 == 0 ? Blocks.COBBLESTONE : Blocks.MOSSY_COBBLESTONE));
            if (k % 2 == 0) for (int s = 2; s < 8; s++) set(w, cx + (int) Math.round(Math.cos(a) * s), y - 1, cz + (int) Math.round(Math.sin(a) * s), B(Blocks.GRAVEL));
        }
        for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) set(w, cx + a, y - 1, cz + b, B(Blocks.MOSSY_STONE_BRICKS));
        // the herb-house: fieldstone walls under slate, outside the wheel to the north
        house(w, cx - 5, cz - 13, cx + 5, cz - 10, y, 4, Blocks.STRIPPED_DARK_OAK_LOG, Blocks.MOSSY_COBBLESTONE, Blocks.DEEPSLATE_TILE_STAIRS, Blocks.DEEPSLATE_TILE_SLAB, Blocks.DARK_OAK_TRAPDOOR, Direction.SOUTH);
        // the brewing yard to the east: cauldrons, a brewing stand and beds of the Elders' herbs
        for (int z = -3; z <= 3; z += 2) set(w, cx + 12, y, cz + z, B(z == 1 ? Blocks.BREWING_STAND : Blocks.WATER_CAULDRON));
        for (int x = -12; x <= -8; x++) for (int z = 4; z <= 8; z++) {
            set(w, cx + x, y - 1, cz + z, B(Blocks.ROOTED_DIRT));
            Block herb = new Block[]{Blocks.FERN, Blocks.AZALEA, Blocks.LILY_OF_THE_VALLEY, Blocks.BLUE_ORCHID, Blocks.ALLIUM}[Math.floorMod(x * 3 + z, 5)];
            if ((x + z) % 2 == 0) set(w, cx + x, y, cz + z, B(herb));
        }
        set(w, cx - 11, y, cz - 6, B(Blocks.CAMPFIRE)); set(w, cx - 10, y, cz - 6, B(Blocks.CAULDRON));
        flag(w, cx + 7, y, cz - 12, Blocks.GREEN_WOOL, Blocks.PURPLE_WOOL);
        flag(w, cx - 9, y, cz - 12, Blocks.PURPLE_WOOL, Blocks.GREEN_WOOL);
        SaintsAndSins.LOG.info("Built the Wheel's waystation at {} {} {}", cx, y, cz);
    }

    // ------------------------------------------------------------------ the Mishi: the temple gate and the seven shrines

    static Block sinBlock(Sin s) {
        return switch (s) {
            case PRIDE -> Blocks.WHITE_CONCRETE; case GREED -> Blocks.GOLD_BLOCK; case WRATH -> Blocks.RED_CONCRETE;
            case GLUTTONY -> Blocks.ORANGE_TERRACOTTA; case ENVY -> Blocks.LIME_CONCRETE; case SLOTH -> Blocks.LIGHT_BLUE_CONCRETE;
            case LUST -> Blocks.PINK_CONCRETE;
        };
    }
    static Block sinWool(Sin s) {
        return switch (s) {
            case PRIDE -> Blocks.WHITE_WOOL; case GREED -> Blocks.YELLOW_WOOL; case WRATH -> Blocks.RED_WOOL;
            case GLUTTONY -> Blocks.ORANGE_WOOL; case ENVY -> Blocks.LIME_WOOL; case SLOTH -> Blocks.LIGHT_BLUE_WOOL;
            case LUST -> Blocks.PINK_WOOL;
        };
    }

    /** The gate of the temple town in the bowl: a blackstone arch and seven pillars, one in each Sin's colour. */
    static void sevenDevils(ServerWorld w, int cx, int cz) {
        int r = 12, y = yard(w, "the Seven Devils gate", cx, cz, r, 7, B(Blocks.POLISHED_BLACKSTONE_BRICKS));
        for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) if (Math.floorMod(dx * 5 + dz * 3, 7) == 0) set(w, cx + dx, y - 1, cz + dz, B(Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS));
        Sin[] sins = Sin.values();
        for (int k = 0; k < sins.length; k++) {
            double a = Math.PI + k * Math.PI / (sins.length - 1);   // a half ring round the north of the court
            int x = cx + (int) Math.round(Math.cos(a) * 9), z = cz + (int) Math.round(Math.sin(a) * 9);
            fill(w, x, y, z, x, y + 5, z, B(Blocks.POLISHED_BLACKSTONE));
            for (Direction d : Direction.Type.HORIZONTAL) { BlockPos q = new BlockPos(x, y + 5, z).offset(d); w.setBlockState(q, stairTop(Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS, d.getOpposite())); }   // a corbelled capital
            set(w, x, y + 6, z, B(sinBlock(sins[k])));
            set(w, x, y + 7, z, B(Blocks.SOUL_LANTERN));
        }
        // the arch over the south road into the town
        for (int dx = -3; dx <= 3; dx++) for (int k = 0; k <= 6; k++) {
            boolean opening = Math.abs(dx) <= 2 && k <= 4;
            if (!opening) set(w, cx + dx, y + k, cz + r, B(Blocks.POLISHED_BLACKSTONE_BRICKS));
        }
        for (int dx : new int[]{-2, 2}) set(w, cx + dx, y + 4, cz + r, stairTop(Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS, dx < 0 ? Direction.WEST : Direction.EAST));
        for (int dx = -3; dx <= 3; dx++) set(w, cx + dx, y + 7, cz + r, B(sinBlock(sins[Math.floorMod(dx + 3, sins.length)])));
        SaintsAndSins.LOG.info("Built the Seven Devils gate at {} {} {}", cx, y, cz);
    }

    /** A Sin's shrine on its knob: a raised dais, four blackstone pillars under a lintel, an altar in the Sin's colour, its flag. */
    static void shrine(ServerWorld w, int cx, int cz, Sin s) {
        int r = 9, y = yard(w, "The shrine of " + s.displayName, cx, cz, r, 6, B(Blocks.STONE));
        Block col = sinBlock(s);
        // the dais, a step up, north of the arrival spot so the priest's spot to the south stays clear
        int dz0 = cz - 8, dz1 = cz - 2;
        fill(w, cx - 3, y, dz0, cx + 3, y, dz1, B(Blocks.POLISHED_BLACKSTONE_BRICKS));
        for (int x = -3; x <= 3; x++) set(w, cx + x, y, dz1 + 1, stair(Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS, Direction.NORTH));
        for (int[] p : new int[][]{{-3, dz0}, {3, dz0}, {-3, dz1}, {3, dz1}}) fill(w, cx + p[0], y + 1, p[1], cx + p[0], y + 5, p[1], B(Blocks.POLISHED_BLACKSTONE));
        for (int x = -3; x <= 3; x++) { set(w, cx + x, y + 6, dz0, B(Blocks.POLISHED_BLACKSTONE_BRICKS)); set(w, cx + x, y + 6, dz1, B(Blocks.POLISHED_BLACKSTONE_BRICKS)); }
        for (int z = dz0; z <= dz1; z++) { set(w, cx - 3, y + 6, z, B(Blocks.POLISHED_BLACKSTONE_BRICKS)); set(w, cx + 3, y + 6, z, B(Blocks.POLISHED_BLACKSTONE_BRICKS)); }
        set(w, cx, y + 1, dz0 + 2, B(col)); set(w, cx, y + 2, dz0 + 2, B(Blocks.SOUL_CAMPFIRE));
        set(w, cx - 1, y + 1, dz0 + 2, B(Blocks.CANDLE).with(Properties.CANDLES, 3).with(Properties.LIT, true));
        set(w, cx + 1, y + 1, dz0 + 2, B(Blocks.CANDLE).with(Properties.CANDLES, 2).with(Properties.LIT, true));
        for (int[] p : new int[][]{{-3, dz1 + 2}, {3, dz1 + 2}}) { set(w, cx + p[0], y, p[1], B(Blocks.POLISHED_BLACKSTONE_WALL)); set(w, cx + p[0], y + 1, p[1], B(Blocks.SOUL_LANTERN)); }
        flag(w, cx + 5, y, cz - 6, Blocks.BLACK_WOOL, sinWool(s));
        SaintsAndSins.LOG.info("Built the shrine of {} at {} {} {}", s.displayName, cx, y, cz);
    }
}
