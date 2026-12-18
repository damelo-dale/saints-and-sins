package dev.saintsandsins;

import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.state.property.Properties;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

/**
 * Holy Cross camp in Valle Crucis: the walled field camp the Sons keep for the Aquillar crown on crown land, where
 * every new Son arrives after the opening. A palisade with a gate to the south, watch platforms at the corners,
 * rows of tents, a drill yard with straw men, horse lines, and the flags of the crown and the Order over the gate.
 */
final class SonsCamp {
    private SonsCamp() {}

    static final int CX = -1900, CZ = -4306, R = 18, SLOPE = 8;

    static void build(ServerWorld w) {
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) w.getChunk((CX >> 4) + dx, (CZ >> 4) + dz);
        // the ground level is the median round the yard, so one tree or knoll does not set it
        int[] ys = new int[16];
        for (int k = 0; k < 16; k++) ys[k] = Landmarks.top(w, CX + (int) Math.round(12 * Math.cos(k * Math.PI / 8)), CZ + (int) Math.round(12 * Math.sin(k * Math.PI / 8)));
        java.util.Arrays.sort(ys);
        int y = Math.max(w.getSeaLevel() + 1, ys[7]);
        BlockPos.Mutable m = new BlockPos.Mutable();
        int wet = 0;
        for (int dx = -R; dx <= R; dx += 3) for (int dz = -R; dz <= R; dz += 3) if (!w.getFluidState(m.set(CX + dx, Landmarks.top(w, CX + dx, CZ + dz) - 1, CZ + dz)).isEmpty()) wet++;
        if (wet > 0) SaintsAndSins.LOG.warn("Holy Cross camp: {} wet spots under the yard; the yard is raised over them", wet);

        BlockState air = Blocks.AIR.getDefaultState(), grass = Blocks.GRASS_BLOCK.getDefaultState(), dirt = Blocks.DIRT.getDefaultState(),
                trod = Blocks.COARSE_DIRT.getDefaultState(), path = Blocks.DIRT_PATH.getDefaultState();
        // a level yard and a bank sloping away from it, so a cut into a hill leaves no sheer wall
        for (int dx = -R - SLOPE; dx <= R + SLOPE; dx++) for (int dz = -R - SLOPE; dz <= R + SLOPE; dz++) {
            int d = Math.max(Math.abs(dx), Math.abs(dz)) - R - 1, x = CX + dx, z = CZ + dz;
            if (d <= 0) {
                for (int yy = y; yy < y + 30; yy++) w.setBlockState(m.set(x, yy, z), air);
                boolean road = Math.abs(dx) <= 1 && dz >= -2, yard = Math.abs(dx) <= 7 && Math.abs(dz) <= 7;
                w.setBlockState(m.set(x, y - 1, z), road ? path : yard ? trod : grass);
                for (int yy = y - 2; yy > y - 14 && !w.getBlockState(m.set(x, yy, z)).isOpaqueFullCube(w, m); yy--) w.setBlockState(m, dirt);
            } else {
                int top = Landmarks.top(w, x, z), lo = y - d, hi = y + d - 1;
                if (top > hi) for (int yy = hi + 1; yy <= top + 1; yy++) w.setBlockState(m.set(x, yy, z), air);
                if (top > hi) w.setBlockState(m.set(x, hi, z), grass);
                if (top < lo) { for (int yy = top; yy < lo - 1; yy++) w.setBlockState(m.set(x, yy, z), dirt); w.setBlockState(m.set(x, lo - 1, z), grass); }
            }
        }
        // the road out of the south gate, down the bank
        for (int dz = R; dz <= R + SLOPE + 2; dz++) for (int dx = -1; dx <= 1; dx++) {
            int x = CX + dx, z = CZ + dz, top = Landmarks.top(w, x, z);
            w.setBlockState(m.set(x, top - 1, z), path);
        }

        // the palisade: sharpened logs, a south gate, and a walk behind with platforms at the corners
        BlockState log = Blocks.STRIPPED_SPRUCE_LOG.getDefaultState(), fence = Blocks.SPRUCE_FENCE.getDefaultState(),
                plank = Blocks.SPRUCE_PLANKS.getDefaultState();
        for (int i = -R; i <= R; i++) for (int[] c : new int[][]{{i, -R}, {i, R}, {-R, i}, {R, i}}) {
            if (c[1] == R && Math.abs(c[0]) <= 2) continue;   // the gate
            for (int yy = y; yy <= y + 3; yy++) w.setBlockState(m.set(CX + c[0], yy, CZ + c[1]), log);
            w.setBlockState(m.set(CX + c[0], y + 4, CZ + c[1]), (c[0] + c[1]) % 2 == 0 ? fence : log);
        }
        for (int s : new int[]{-3, 3}) for (int yy = y; yy <= y + 6; yy++) w.setBlockState(m.set(CX + s, yy, CZ + R), log);   // gateposts
        for (int dx = -3; dx <= 3; dx++) w.setBlockState(m.set(CX + dx, y + 6, CZ + R), Blocks.SPRUCE_LOG.getDefaultState().with(Properties.AXIS, Direction.Axis.X));
        for (int sx : new int[]{-1, 1}) for (int sz : new int[]{-1, 1}) {
            int px = CX + sx * (R - 2), pz = CZ + sz * (R - 2);
            for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) {
                boolean post = Math.abs(a) == 1 && Math.abs(b) == 1;
                if (post) for (int yy = y; yy <= y + 3; yy++) w.setBlockState(m.set(px + a, yy, pz + b), log);
                w.setBlockState(m.set(px + a, y + 4, pz + b), plank);
                if (a == -sx || b == -sz) w.setBlockState(m.set(px + a, y + 5, pz + b), fence);
            }
            for (int yy = y; yy <= y + 3; yy++) w.setBlockState(m.set(px - sx, yy, pz), log);   // the ladder's post
            for (int yy = y; yy <= y + 4; yy++) w.setBlockState(m.set(px - sx * 2, yy, pz), Blocks.LADDER.getDefaultState().with(Properties.HORIZONTAL_FACING, sx > 0 ? Direction.WEST : Direction.EAST));
        }

        // flags over the gate: the crown's blue and gold to the west, the Order's red cross on white to the east
        flag(w, CX - 3, y + 7, CZ + R, Blocks.BLUE_WOOL.getDefaultState(), Blocks.YELLOW_WOOL.getDefaultState(), false);
        flag(w, CX + 3, y + 7, CZ + R, Blocks.WHITE_WOOL.getDefaultState(), Blocks.RED_WOOL.getDefaultState(), true);
        flag(w, CX + 7, y, CZ - 5, Blocks.BLUE_WOOL.getDefaultState(), Blocks.YELLOW_WOOL.getDefaultState(), false);   // over the General's tent

        // tents: the General's along the north wall, the men's in two rows east and west of the yard
        tent(w, CX, y, CZ - 10, 4, 4, Blocks.WHITE_WOOL.getDefaultState(), Blocks.RED_WOOL.getDefaultState());
        for (int k = 0; k < 3; k++) {
            tent(w, CX - 13, y, CZ - 10 + k * 8, 2, 2, Blocks.WHITE_WOOL.getDefaultState(), Blocks.WHITE_WOOL.getDefaultState());
            tent(w, CX + 13, y, CZ - 10 + k * 8, 2, 2, Blocks.WHITE_WOOL.getDefaultState(), Blocks.WHITE_WOOL.getDefaultState());
        }
        // the drill yard: straw men on posts, for Corporal Allen's recruits
        for (int k = 0; k < 4; k++) {
            int x = CX - 7 + k * 2, z = CZ + 9;
            w.setBlockState(m.set(x, y, z), fence);
            w.setBlockState(m.set(x, y + 1, z), Blocks.HAY_BLOCK.getDefaultState());
            w.setBlockState(m.set(x, y + 2, z), Blocks.CARVED_PUMPKIN.getDefaultState().with(Properties.HORIZONTAL_FACING, Direction.NORTH));
        }
        // the horse lines along the east of the gate, and the stores along the west
        for (int dz = 8; dz <= 14; dz++) { w.setBlockState(m.set(CX + 10, y, CZ + dz), fence); if (dz % 3 == 0) w.setBlockState(m.set(CX + 12, y, CZ + dz), Blocks.HAY_BLOCK.getDefaultState()); }
        w.setBlockState(m.set(CX + 12, y, CZ + 14), Blocks.WATER_CAULDRON.getDefaultState().with(Properties.LEVEL_3, 3));
        for (int dz = 9; dz <= 14; dz++) w.setBlockState(m.set(CX - 13, y, CZ + dz), dz % 2 == 0 ? Blocks.BARREL.getDefaultState() : Blocks.HAY_BLOCK.getDefaultState());
        w.setBlockState(m.set(CX - 11, y, CZ + 14), Blocks.ANVIL.getDefaultState());
        w.setBlockState(m.set(CX - 10, y, CZ + 14), Blocks.GRINDSTONE.getDefaultState());
        w.setBlockState(m.set(CX - 6, y, CZ + 3), Blocks.CAMPFIRE.getDefaultState());
        w.setBlockState(m.set(CX + 6, y, CZ + 3), Blocks.CAMPFIRE.getDefaultState());
        SaintsAndSins.LOG.info("Built Holy Cross camp at {} {} {}", CX, y, CZ);
    }

    /** An A-frame tent running north and south, `half` blocks either side of its ridge and `len` blocks either way, open to the south. */
    private static void tent(ServerWorld w, int cx, int y, int cz, int half, int len, BlockState cloth, BlockState stripe) {
        BlockPos.Mutable m = new BlockPos.Mutable();
        for (int dz = -len; dz <= len; dz++) for (int dx = -half - 1; dx <= half + 1; dx++) {
            int h = half + 1 - Math.abs(dx);   // height of the cloth over this column
            BlockState c = dz % 3 == 0 ? stripe : cloth;
            if (dz == -len) for (int yy = 0; yy <= h; yy++) w.setBlockState(m.set(cx + dx, y + yy, cz + dz), c);   // closed back
            else w.setBlockState(m.set(cx + dx, y + h, cz + dz), c);
        }
        for (int dz = -len; dz <= len; dz += 2 * len) w.setBlockState(m.set(cx, y + half + 2, cz + dz), Blocks.SPRUCE_FENCE.getDefaultState());   // poles
    }

    /** A flag on a pole: a pole of fences from y, and a 3 by 2 cloth at its head; `cross` puts a cross on it. */
    private static void flag(ServerWorld w, int x, int y, int z, BlockState field, BlockState mark, boolean cross) {
        BlockPos.Mutable m = new BlockPos.Mutable();
        for (int yy = y; yy <= y + 5; yy++) w.setBlockState(m.set(x, yy, z), Blocks.SPRUCE_FENCE.getDefaultState());
        for (int a = 1; a <= 3; a++) for (int b = 0; b < 2; b++) {
            boolean onMark = cross ? a == 2 : b == 1 && a == 3;
            w.setBlockState(m.set(x + a, y + 4 + b, z), onMark ? mark : field);
        }
    }
}
