package dev.saintsandsins.world;

import net.minecraft.block.BlockState;

/** 16 x height x 16 column buffer for one chunk; null = air. */
public final class ChunkBuf {
    public final int minY, height, maxY;
    public final BlockState[] s;

    public ChunkBuf(int minY, int height) {
        this.minY = minY;
        this.height = height;
        this.maxY = minY + height - 1;
        this.s = new BlockState[16 * 16 * height];
    }

    int idx(int lx, int y, int lz) { return ((y - minY) << 8) | (lz << 4) | lx; }

    public void set(int lx, int y, int lz, BlockState st) {
        if (y < minY || y > maxY) return;
        s[idx(lx, y, lz)] = st;
    }

    public BlockState get(int lx, int y, int lz) {
        if (y < minY || y > maxY) return null;
        return s[idx(lx, y, lz)];
    }

    public boolean empty(int lx, int y, int lz) {
        BlockState b = get(lx, y, lz);
        return b == null || b.isAir();
    }

    public void fill(int lx, int lz, int ya, int yb, BlockState st) {
        for (int y = Math.max(ya, minY); y <= Math.min(yb, maxY); y++) s[idx(lx, y, lz)] = st;
    }

    /** Highest non-air y in the column, or minY - 1. */
    public int top(int lx, int lz) {
        for (int y = maxY; y >= minY; y--) {
            BlockState b = s[idx(lx, y, lz)];
            if (b != null && !b.isAir()) return y;
        }
        return minY - 1;
    }
}
