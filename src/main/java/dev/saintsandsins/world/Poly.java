package dev.saintsandsins.world;

import java.util.Arrays;
import java.util.List;

/**
 * A set of closed rings filled with the even-odd rule, in block units (+x east, +z south).
 * Rasterises by scanline at column centres (x + 0.5, z + 0.5). Large polygons get a
 * 16-row band index so a chunk only looks at the edges that cross it.
 */
public final class Poly {
    public final double[] ex1, ez1, ex2, ez2;
    public final double minX, minZ, maxX, maxZ;
    private final int bandZ0;
    private final int[][] bands; // band -> edge indices, null for small polys

    public Poly(List<double[]> rings) {
        int n = 0;
        for (double[] r : rings) n += r.length / 2 - 1;
        ex1 = new double[n]; ez1 = new double[n]; ex2 = new double[n]; ez2 = new double[n];
        double a = Double.MAX_VALUE, b = Double.MAX_VALUE, c = -Double.MAX_VALUE, d = -Double.MAX_VALUE;
        int k = 0;
        for (double[] r : rings) {
            for (int i = 0; i + 3 < r.length; i += 2) {
                ex1[k] = r[i]; ez1[k] = r[i + 1]; ex2[k] = r[i + 2]; ez2[k] = r[i + 3];
                k++;
            }
            for (int i = 0; i < r.length; i += 2) {
                a = Math.min(a, r[i]); c = Math.max(c, r[i]);
                b = Math.min(b, r[i + 1]); d = Math.max(d, r[i + 1]);
            }
        }
        minX = a; minZ = b; maxX = c; maxZ = d;
        if (n > 48) {
            bandZ0 = (int) Math.floor(minZ / 16);
            int nb = (int) Math.floor(maxZ / 16) - bandZ0 + 1;
            int[] counts = new int[nb];
            for (int e = 0; e < n; e++) {
                int b0 = (int) Math.floor(Math.min(ez1[e], ez2[e]) / 16) - bandZ0;
                int b1 = (int) Math.floor(Math.max(ez1[e], ez2[e]) / 16) - bandZ0;
                for (int q = b0; q <= b1; q++) counts[q]++;
            }
            bands = new int[nb][];
            for (int q = 0; q < nb; q++) bands[q] = new int[counts[q]];
            Arrays.fill(counts, 0);
            for (int e = 0; e < n; e++) {
                int b0 = (int) Math.floor(Math.min(ez1[e], ez2[e]) / 16) - bandZ0;
                int b1 = (int) Math.floor(Math.max(ez1[e], ez2[e]) / 16) - bandZ0;
                for (int q = b0; q <= b1; q++) bands[q][counts[q]++] = e;
            }
        } else {
            bandZ0 = 0;
            bands = null;
        }
    }

    public interface Cell { void accept(int x, int z); }

    /** Calls cell(x,z) for every block column inside the polygon within [x0,x0+w) x [z0,z0+h). */
    public void raster(int x0, int z0, int w, int h, Cell cell) {
        if (maxX < x0 || minX > x0 + w || maxZ < z0 || minZ > z0 + h) return;
        double[] xs = new double[16];
        for (int row = 0; row < h; row++) {
            int z = z0 + row;
            double zc = z + 0.5;
            if (zc < minZ || zc > maxZ) continue;
            int cnt = 0;
            if (bands == null) {
                for (int e = 0; e < ex1.length; e++) {
                    double za = ez1[e], zb = ez2[e];
                    if ((za <= zc) != (zb <= zc)) {
                        if (cnt == xs.length) xs = Arrays.copyOf(xs, cnt * 2);
                        xs[cnt++] = ex1[e] + (zc - za) * (ex2[e] - ex1[e]) / (zb - za);
                    }
                }
            } else {
                int bq = (int) Math.floor(zc / 16) - bandZ0;
                if (bq < 0 || bq >= bands.length) continue;
                for (int e : bands[bq]) {
                    double za = ez1[e], zb = ez2[e];
                    if ((za <= zc) != (zb <= zc)) {
                        if (cnt == xs.length) xs = Arrays.copyOf(xs, cnt * 2);
                        xs[cnt++] = ex1[e] + (zc - za) * (ex2[e] - ex1[e]) / (zb - za);
                    }
                }
            }
            if (cnt < 2) continue;
            Arrays.sort(xs, 0, cnt);
            for (int i = 0; i + 1 < cnt; i += 2) {
                int xa = (int) Math.ceil(xs[i] - 0.5), xb = (int) Math.ceil(xs[i + 1] - 0.5) - 1;
                xa = Math.max(xa, x0);
                xb = Math.min(xb, x0 + w - 1);
                for (int x = xa; x <= xb; x++) cell.accept(x, z);
            }
        }
    }

    public boolean contains(double x, double z) {
        if (x < minX || x > maxX || z < minZ || z > maxZ) return false;
        boolean in = false;
        if (bands == null) {
            for (int e = 0; e < ex1.length; e++) in ^= crosses(e, x, z);
        } else {
            int bq = (int) Math.floor(z / 16) - bandZ0;
            if (bq < 0 || bq >= bands.length) return false;
            for (int e : bands[bq]) in ^= crosses(e, x, z);
        }
        return in;
    }

    private boolean crosses(int e, double x, double z) {
        double za = ez1[e], zb = ez2[e];
        return (za <= z) != (zb <= z) && x < ex1[e] + (z - za) * (ex2[e] - ex1[e]) / (zb - za);
    }

    public double area() {
        double a = 0;
        for (int e = 0; e < ex1.length; e++) a += ex1[e] * ez2[e] - ex2[e] * ez1[e];
        return Math.abs(a) / 2;
    }

    public double[] centroid() {
        double a = 0, cx = 0, cz = 0;
        for (int e = 0; e < ex1.length; e++) {
            double f = ex1[e] * ez2[e] - ex2[e] * ez1[e];
            a += f; cx += (ex1[e] + ex2[e]) * f; cz += (ez1[e] + ez2[e]) * f;
        }
        if (Math.abs(a) < 1e-6) return new double[]{(minX + maxX) / 2, (minZ + maxZ) / 2};
        return new double[]{cx / (3 * a), cz / (3 * a)};
    }
}
