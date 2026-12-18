package dev.saintsandsins.rpg;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Lays out and builds an instance: a chain of rooms joined by corridors, eastward from the instance's origin, with the
 * way out in the first room and the last boss in the last. The plan depends only on the instance's definition, so a
 * slot is built once and every later run of the same dungeon in that slot finds it standing.
 */
final class InstanceBuild {
    private InstanceBuild() {}

    record Box(int x0, int y0, int z0, int x1, int y1, int z1) {
        boolean has(int x, int y, int z) { return x >= x0 && x <= x1 && y >= y0 && y <= y1 && z >= z0 && z <= z1; }
        int cx() { return (x0 + x1) / 2; }
        int cz() { return (z0 + z1) / 2; }
    }

    /** One room of the plan: its open space, an optional water basin, and what the def says goes in it. */
    record RoomPlan(int index, Box box, Box basin, Instances.Room def) {}

    record Plan(List<RoomPlan> rooms, List<Box> air, BlockPos start, Box exit, int hash) {}

    static final int WALL = 2, CORRIDOR_W = 5, CORRIDOR_H = 6;

    static Plan plan(Instances.Def d, BlockPos origin) {
        Random r = new Random(d.id().hashCode() * 31L + 7);
        List<RoomPlan> rooms = new ArrayList<>();
        List<Box> air = new ArrayList<>();
        int x = origin.getX(), y = origin.getY(), zc = origin.getZ();
        Box prev = null;
        int prevZ = zc;
        for (int i = 0; i < d.rooms().size(); i++) {
            Instances.Room rd = d.rooms().get(i);
            int cz = i == 0 ? zc : Math.max(origin.getZ() - 160, Math.min(origin.getZ() + 160, prevZ + r.nextInt(31) - 15));
            if (prev != null) {
                int gap = 8 + r.nextInt(7);
                int a = prev.x1() + 1, b = a + gap - 1, mid = (a + b) / 2;
                int h = CORRIDOR_W / 2;
                air.add(new Box(a, y, prevZ - h, mid + h, y + CORRIDOR_H - 1, prevZ + h));
                air.add(new Box(mid - h, y, Math.min(prevZ, cz) - h, mid + h, y + CORRIDOR_H - 1, Math.max(prevZ, cz) + h));
                air.add(new Box(mid - h, y, cz - h, b, y + CORRIDOR_H - 1, cz + h));
                x = b + 1;
            }
            Box box = new Box(x, y, cz - rd.d() / 2, x + rd.w() - 1, y + rd.h() - 1, cz - rd.d() / 2 + rd.d() - 1);
            Box basin = null;
            air.add(box);
            if (rd.water() > 0) {
                basin = new Box(box.x0() + 3, y - rd.water(), box.z0() + 3, box.x1() - 3, y - 1, box.z1() - 3);
                air.add(basin);
            }
            rooms.add(new RoomPlan(i, box, basin, rd));
            prev = box;
            prevZ = cz;
        }
        Box first = rooms.get(0).box();
        BlockPos start = new BlockPos(first.x0() + 5, y, first.cz());
        Box exit = new Box(first.x0(), y, first.cz() - 1, first.x0() + 1, y + 3, first.cz() + 1);
        return new Plan(rooms, air, start, exit, d.layoutHash());
    }

    static boolean inAir(List<Box> air, int x, int y, int z) {
        for (Box b : air) if (b.has(x, y, z)) return true;
        return false;
    }

    /** Cheap repeatable noise in [0, 1) for rough cave walls. */
    static double noise(long seed, int x, int y, int z) {
        long h = seed ^ (x * 73856093L) ^ (y * 19349663L) ^ (z * 83492791L);
        h ^= h >>> 33; h *= 0xff51afd7ed558ccdL; h ^= h >>> 33;
        return (h >>> 11) * 0x1.0p-53;
    }

    static int set(ServerWorld w, BlockPos.Mutable m, BlockState s) {
        if (w.getBlockState(m) == s) return 0;
        w.setBlockState(m, s, Block.NOTIFY_LISTENERS | Block.FORCE_STATE);
        return 1;
    }

    /** Bump to rebuild every instance after a change to how they are built. */
    public static final int VERSION = 2;

    static BlockState solid(List<BlockState> l) {
        for (BlockState s : l) if (!(s.getBlock() instanceof net.minecraft.block.FallingBlock)) return s;
        return Blocks.STONE.getDefaultState();
    }

    /** Builds (or repairs) the whole instance. Returns the number of blocks changed. */
    static int build(ServerWorld w, Instances.Def d, Plan p) {
        Instances.Palette pal = d.palette();
        Random r = new Random(d.id().hashCode());
        long seed = d.id().hashCode();
        boolean cave = d.style().equals("cave");
        BlockPos.Mutable m = new BlockPos.Mutable();
        BlockState air = Blocks.AIR.getDefaultState();
        int n = 0;
        // the shell: everything within two blocks of open space that is not itself open
        for (Box b : p.air()) {
            for (int x = b.x0() - WALL; x <= b.x1() + WALL; x++)
                for (int y = b.y0() - WALL; y <= b.y1() + WALL; y++)
                    for (int z = b.z0() - WALL; z <= b.z1() + WALL; z++) {
                        if (inAir(p.air(), x, y, z)) continue;
                        m.set(x, y, z);
                        boolean below = y < b.y0(), above = y > b.y1();
                        List<BlockState> l = below ? pal.floor() : above ? pal.ceiling() : pal.wall();
                        BlockState st = l.get((int) (noise(seed, x, y, z) * l.size()));
                        // sand and gravel only on the top of the floor, where there is solid ground under them
                        if (st.getBlock() instanceof net.minecraft.block.FallingBlock && !(below && y == b.y0() - 1 && !inAir(p.air(), x, y - 1, z)))
                            st = solid(l);
                        n += set(w, m, st);
                    }
        }
        // open space, roughened in caves
        for (Box b : p.air()) {
            for (int x = b.x0(); x <= b.x1(); x++)
                for (int y = b.y0(); y <= b.y1(); y++)
                    for (int z = b.z0(); z <= b.z1(); z++) {
                        m.set(x, y, z);
                        BlockState s = air;
                        if (cave && !inExit(p, x, y, z)) {
                            boolean edgeX = !inAir(p.air(), x - 1, y, z) || !inAir(p.air(), x + 1, y, z);
                            boolean edgeZ = !inAir(p.air(), x, y, z - 1) || !inAir(p.air(), x, y, z + 1);
                            boolean top = !inAir(p.air(), x, y + 1, z);
                            double v = noise(seed + 1, x, y, z);
                            if ((edgeX || edgeZ) && v < 0.35 && y > b.y0()) s = pal.wall().get(0);
                            else if (top && v < 0.25) s = pal.ceiling().get(0);
                        }
                        n += set(w, m, s);
                    }
        }
        // water basins
        for (RoomPlan rp : p.rooms()) {
            if (rp.basin() == null || pal.liquid() == null) continue;
            Box b = rp.basin();
            for (int x = b.x0(); x <= b.x1(); x++) for (int y = b.y0(); y <= b.y1(); y++) for (int z = b.z0(); z <= b.z1(); z++) {
                m.set(x, y, z);
                n += set(w, m, pal.liquid());
            }
        }
        // lights set into the walls and ceilings, pillars in the big built halls, a scatter of floor clutter
        for (RoomPlan rp : p.rooms()) {
            Box b = rp.box();
            int ly = b.y0() + Math.min(3, b.y1() - b.y0());
            for (int x = b.x0() + 3; x < b.x1(); x += 6) {
                m.set(x, ly, b.z0() - 1); if (!w.getBlockState(m).isAir()) n += set(w, m, pal.light());
                m.set(x, ly, b.z1() + 1); if (!w.getBlockState(m).isAir()) n += set(w, m, pal.light());
            }
            for (int z = b.z0() + 3; z < b.z1(); z += 6) {
                m.set(b.x0() - 1, ly, z); if (!w.getBlockState(m).isAir()) n += set(w, m, pal.light());
                m.set(b.x1() + 1, ly, z); if (!w.getBlockState(m).isAir()) n += set(w, m, pal.light());
            }
            for (int x = b.x0() + 4; x < b.x1() - 2; x += 8) for (int z = b.z0() + 4; z < b.z1() - 2; z += 8) {
                m.set(x, b.y1() + 1, z); n += set(w, m, pal.light());
            }
            if (!cave && rp.def().pillars() && b.x1() - b.x0() >= 18 && b.z1() - b.z0() >= 18)
                for (int x = b.x0() + 4; x <= b.x1() - 4; x += 8) for (int z = b.z0() + 4; z <= b.z1() - 4; z += 8) {
                    if (Math.abs(x - b.cx()) < 5 && Math.abs(z - b.cz()) < 5) continue;
                    if (rp.basin() != null && rp.basin().has(x, rp.basin().y1(), z)) continue;
                    for (int y = b.y0(); y <= b.y1(); y++) { m.set(x, y, z); n += set(w, m, pal.accent()); }
                }
            if (!pal.deco().isEmpty() && rp.index() > 0)
                for (int k = 0; k < (b.x1() - b.x0()) * (b.z1() - b.z0()) / 60; k++) {
                    int x = b.x0() + 1 + r.nextInt(b.x1() - b.x0() - 1), z = b.z0() + 1 + r.nextInt(b.z1() - b.z0() - 1);
                    if (Math.abs(z - b.cz()) < 3) continue;   // keep the middle clear
                    if (rp.basin() != null && rp.basin().has(x, rp.basin().y1(), z)) continue;
                    m.set(x, b.y0(), z);
                    if (w.getBlockState(m).isAir()) n += set(w, m, pal.deco().get(r.nextInt(pal.deco().size())));
                }
        }
        // the way out: a framed arch in the first room's back wall
        Box e = p.exit();
        int ex = e.x0(), ez = e.cz(), ey = e.y0();
        for (int y = ey; y <= ey + 4; y++) for (int dz = -2; dz <= 2; dz++) {
            m.set(ex, y, ez + dz);
            boolean frame = Math.abs(dz) == 2 || y == ey + 4;
            n += set(w, m, frame ? pal.accent() : air);
        }
        return n;
    }

    static boolean inExit(Plan p, int x, int y, int z) {
        Box e = p.exit();
        return x <= e.x0() + 3 && Math.abs(z - e.cz()) <= 3 && y <= e.y1() + 2;
    }
}
