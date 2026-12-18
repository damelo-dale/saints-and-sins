package dev.saintsandsins.world;

import net.minecraft.block.BlockState;
import net.minecraft.registry.Registries;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.EnumMap;
import java.util.Map;

/** Offline check of the forest: a map of natural communities, and side views of real generated chunks in each. */
public final class FloraPreview {
    static final Map<Flora.C, Integer> COL = new EnumMap<>(Flora.C.class);
    static {
        int[] c = {0x0B3D2E, 0x1E5E3A, 0x6FAF4A, 0xB8D86B, 0x8A9A80, 0xA0702A, 0xC8A050, 0x8B5A2B, 0xD8C070,
                0x2FA060, 0x2E7D6B, 0x205848, 0x40A0C0, 0xC040A0, 0xE8E890, 0x909090, 0x7050C0};
        for (Flora.C k : Flora.C.values()) COL.put(k, c[k.ordinal()]);
    }

    /** Run by the floraPreview run config (system property sas.floraPreview = output folder), then the JVM exits. */
    public static void run(String dir) throws Exception {
        String probe = System.getProperty("sas.probe");
        if (probe != null) { probe(CorinthioWorld.get(), probe); return; }
        File out = new File(dir);
        out.mkdirs();
        CorinthioWorld w = CorinthioWorld.get();
        RegionData d = w.data;
        int step = 24, W = (d.maxX - d.minX) / step, H = (d.maxZ - d.minZ) / step;
        BufferedImage map = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
        Map<Flora.C, int[]> sample = new EnumMap<>(Flora.C.class);
        Map<Flora.C, Integer> count = new EnumMap<>(Flora.C.class);
        long t0 = System.currentTimeMillis();
        for (int j = 0; j < H; j++)
            for (int i = 0; i < W; i++) {
                int x = d.minX + i * step, z = d.minZ + j * step;
                Flora.C c = w.community(x, z);
                int shade = Math.max(0, Math.min(255, (d.groundY(x, z) - 400) / 5));
                int col = COL.get(c);
                map.setRGB(i, j, mix(col, shade));
                count.merge(c, 1, Integer::sum);
                if (Math.abs(x) < 9000 && Math.abs(z) < 9000 && (!sample.containsKey(c) || (i * 31 + j * 17) % 97 == 0 && count.get(c) % 50 == 0))
                    sample.put(c, new int[]{x, z});
            }
        stats(w);
        System.out.println("community map " + (System.currentTimeMillis() - t0) + " ms");
        ImageIO.write(map, "png", new File(out, "communities.png"));
        count.forEach((k, v) -> System.out.printf("%-18s %5.1f%%%n", k, 100.0 * v / (W * H)));
        for (var e : sample.entrySet()) {
            long t1 = System.currentTimeMillis();
            side(w, e.getValue()[0], e.getValue()[1], new File(out, "side_" + e.getKey().name().toLowerCase() + ".png"));
            System.out.println(e.getKey() + " at " + e.getValue()[0] + "," + e.getValue()[1] + " " + (System.currentTimeMillis() - t1) + " ms");
        }
    }

    /** For each "name@x,z" in the list: the ground there, and the flattest dry open spot within 120 blocks. */
    static void probe(CorinthioWorld w, String spec) {
        RegionData d = w.data;
        for (String item : spec.split(";")) {
            String[] nv = item.split("@"); String[] xz = nv[1].split(",");
            int x0 = Integer.parseInt(xz[0].trim()), z0 = Integer.parseInt(xz[1].trim());
            System.out.println("PROBE " + nv[0] + " " + describe(w, x0, z0));
            double best = 1e9; int bx = x0, bz = z0;
            for (int dx = -120; dx <= 120; dx += 6) for (int dz = -120; dz <= 120; dz += 6) {
                int x = x0 + dx, z = z0 + dz;
                double sl = slope(d, x, z);
                if (w.nearCreek(x, z, 8)) continue;
                int[] nb = {0}; d.buildings(x - 12, z - 12, x + 12, z + 12, id -> nb[0]++);
                if (nb[0] > 0) continue;
                double score = sl * 100 + Math.hypot(dx, dz) * 0.05 + (w.nearCreek(x, z, 60) ? 0 : 3);
                if (score < best) { best = score; bx = x; bz = z; }
            }
            System.out.println("PROBE   best " + bx + "," + bz + " " + describe(w, bx, bz));
        }
    }

    static double slope(RegionData d, int x, int z) {
        int gx = d.groundY(x + 4, z) - d.groundY(x - 4, z), gz = d.groundY(x, z + 4) - d.groundY(x, z - 4);
        return Math.hypot(gx, gz) / 8.0;
    }

    static String describe(CorinthioWorld w, int x, int z) {
        RegionData d = w.data;
        int[] nb = {0}; d.buildings(x - 30, z - 30, x + 30, z + 30, id -> nb[0]++);
        return String.format("elev %dm slope %.2f creek<8:%s creek<60:%s buildings<30:%d %s", d.groundY(x, z) - 63 + 424, slope(d, x, z), w.nearCreek(x, z, 8), w.nearCreek(x, z, 60), nb[0], w.community(x, z));
    }

    static void stats(CorinthioWorld w) {
        RegionData d = w.data;
        java.util.List<Double> ho = new java.util.ArrayList<>(), st = new java.util.ArrayList<>(), el = new java.util.ArrayList<>();
        java.util.Random r = new java.util.Random(1);
        for (int n = 0; n < 20000; n++) {
            int x = d.minX + r.nextInt(d.maxX - d.minX), z = d.minZ + r.nextInt(d.maxZ - d.minZ);
            int g = d.groundY(x, z);
            int gx = d.groundY(x + 4, z) - d.groundY(x - 4, z), gz = d.groundY(x, z + 4) - d.groundY(x, z - 4);
            int ring = 0;
            for (int k = 0; k < 8; k++) { double an = k * Math.PI / 4; ring += d.groundY(x + (int) Math.round(Math.cos(an) * 50), z + (int) Math.round(Math.sin(an) * 50)); }
            ho.add(ring / 8.0 - g); st.add(Math.sqrt(gx * gx + gz * gz) / 8.0); el.add((double) (g - 63 + 424));
        }
        for (var l : java.util.List.of(ho, st, el)) { java.util.Collections.sort(l); System.out.printf("p5 %.2f p25 %.2f p50 %.2f p75 %.2f p95 %.2f%n", l.get(1000), l.get(5000), l.get(10000), l.get(15000), l.get(19000)); }
        System.out.println("bounds " + d.minX + "," + d.minZ + " .. " + d.maxX + "," + d.maxZ);
    }

    static int mix(int rgb, int shade) {
        int r = (rgb >> 16 & 255), g = (rgb >> 8 & 255), b = rgb & 255;
        double f = 0.7 + 0.3 * shade / 255.0;
        return (int) (r * f) << 16 | (int) (g * f) << 8 | (int) (b * f);
    }

    /** Looking north at a band 48 wide and 32 deep: the first block met along each line of sight, shaded by depth. */
    static void side(CorinthioWorld w, int cx, int cz, File f) throws Exception {
        int x0 = Math.floorDiv(cx - 24, 16) * 16, z0 = Math.floorDiv(cz, 16) * 16;
        ChunkBuf[][] bufs = new ChunkBuf[4][2];
        int minY = Integer.MAX_VALUE, maxY = Integer.MIN_VALUE;
        for (int i = 0; i < 4; i++)
            for (int k = 0; k < 2; k++) {
                bufs[i][k] = w.generate(x0 + i * 16, z0 + k * 16, -64, 2000);
                maxY = Math.max(maxY, bufs[i][k].maxY);
            }
        int gyMin = Integer.MAX_VALUE;
        for (int x = 0; x < 64; x++) gyMin = Math.min(gyMin, w.data.groundY(x0 + x, z0 + 31));
        minY = gyMin - 4;
        int top = Math.min(maxY, gyMin + 70);
        int S = 8, Wd = 64, Ht = top - minY + 1;
        BufferedImage img = new BufferedImage(Wd * S, Ht * S, BufferedImage.TYPE_INT_RGB);
        for (int x = 0; x < Wd; x++)
            for (int y = minY; y <= top; y++) {
                int rgb = 0x9CC4E8;   // sky
                for (int z = 31; z >= 0; z--) {   // nearest row is the south edge, z0+31
                    ChunkBuf b = bufs[x >> 4][z >> 4];
                    BlockState s = b.get(x & 15, y, z & 15);
                    if (s == null || s.isAir()) continue;
                    rgb = darken(color(s), 1 - (31 - z) * 0.018);
                    break;
                }
                for (int px = 0; px < S; px++) for (int py = 0; py < S; py++) img.setRGB(x * S + px, (top - y) * S + py, rgb);
            }
        ImageIO.write(img, "png", f);
    }

    static int darken(int rgb, double f) { return mix(rgb, 255) == rgb ? rgb : (int) ((rgb >> 16 & 255) * f) << 16 | (int) ((rgb >> 8 & 255) * f) << 8 | (int) ((rgb & 255) * f); }

    static int color(BlockState s) {
        String id = Registries.BLOCK.getId(s.getBlock()).getPath();
        return switch (id) {
            case "spruce_leaves" -> 0x2F4A2C; case "oak_leaves" -> 0x4E8A2E; case "birch_leaves" -> 0x7FA850; case "jungle_leaves" -> 0x3E9A28;
            case "dark_oak_leaves" -> 0x3D6E22; case "azalea_leaves" -> 0x3F6B30; case "flowering_azalea_leaves" -> 0xA65A9A;
            case "spruce_log" -> 0x4A3520; case "oak_log" -> 0x6B5434; case "birch_log" -> 0xD8D4C8; case "dark_oak_log" -> 0x3C2A16;
            case "stripped_birch_log" -> 0xC4A870; case "cherry_log" -> 0x5A2E2A; case "jungle_log" -> 0x8A6A3A;
            case "grass_block" -> 0x5E9A3A; case "podzol" -> 0x6A4A22; case "moss_block", "moss_carpet" -> 0x5A7A2A; case "coarse_dirt", "dirt" -> 0x7A5A3A;
            case "mud" -> 0x3A3030; case "water" -> 0x3060C0; case "mossy_cobblestone" -> 0x6A7A5A;
            case "short_grass", "tall_grass" -> 0x6AAA40; case "fern", "large_fern" -> 0x4A8A38; case "azure_bluet" -> 0xC8D8F0;
            case "dandelion" -> 0xF0D020; case "poppy" -> 0xD02020; case "oxeye_daisy" -> 0xF0F0F0; case "lily_of_the_valley" -> 0xE8F0E8;
            case "pink_petals" -> 0xF0A0C0; case "pitcher_plant" -> 0x8A4AA0; case "azalea" -> 0x4E7A30; case "flowering_azalea" -> 0x9A6AA0;
            default -> 0x808080;
        };
    }
}
