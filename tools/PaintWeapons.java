import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;

/**
 * Paints the 16x16 item sprites for flails, slings and sling stones.
 * Run from the repo root:  java tools/PaintWeapons.java src/main/resources/assets/saintsandsins/textures/item
 */
public class PaintWeapons {
    static BufferedImage img;

    public static void main(String[] a) throws Exception {
        File out = new File(a[0]);
        flail(false); save(out, "flail");
        flail(true); save(out, "war_flail");
        sling(); save(out, "sling");
        halberd(0x9A9AA4, 0xD0D0D8, 0x5A5A64, 0x8E5E34, 0x5C3A1E, false); save(out, "halberd");
        halberd(0xB8C4CC, 0xF0F6FA, 0x6E7C88, 0xC8B48A, 0x8A7450, false); save(out, "pale_halberd");
        halberd(0x3A3A42, 0x7A7A88, 0x1C1C22, 0x3A2418, 0x22140C, false); save(out, "black_halberd");
        halberd(0xA8A8B2, 0xE0E0E8, 0x5E5E68, 0x6A2A1E, 0x40180E, true); save(out, "ornate_halberd");
        lance(); save(out, "border_lance");
        wyrmFang(); save(out, "wyrm_fang_spear");
        trident(); save(out, "gorge_trident");
        stone(0x8C8A84, 0xB8B6AE, 0x5A5852, false, 0); save(out, "river_stone");
        stone(0xB0603A, 0xD8885A, 0x703820, true, 0); save(out, "fired_clay_glans");
        stone(0x6E7480, 0x9AA2AE, 0x40444E, true, 0); save(out, "cast_lead_glans");
        stone(0x6E7480, 0x9AA2AE, 0x40444E, true, 0xD8B040); save(out, "inscribed_glans");
        stone(0x2E3440, 0x58627A, 0x161A22, true, 0x60D8F0); save(out, "thunderstone_glans");
    }

    static void save(File dir, String name) throws Exception { ImageIO.write(img, "png", new File(dir, name + ".png")); }

    static void clear() { img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB); }
    static void px(int x, int y, int rgb) { if (x >= 0 && y >= 0 && x < 16 && y < 16) img.setRGB(x, y, 0xFF000000 | rgb); }
    static boolean on(int x, int y) { return x >= 0 && y >= 0 && x < 16 && y < 16 && (img.getRGB(x, y) >>> 24) != 0; }

    static int shade(int c, int d) {
        int r = Math.max(0, Math.min(255, ((c >> 16) & 255) + d)), g = Math.max(0, Math.min(255, ((c >> 8) & 255) + d)), b = Math.max(0, Math.min(255, (c & 255) + d));
        return (r << 16) | (g << 8) | b;
    }

    /** A spiked iron ball, lit from the upper left, with an outline. */
    static void ball(double cx, double cy, double r) {
        int[][] spikes = {{0, -1}, {1, 0}, {0, 1}, {-1, 0}, {1, -1}, {-1, 1}};
        for (int[] s : spikes) {
            double n = Math.hypot(s[0], s[1]);
            for (double len = r - 0.3; len <= r + 1.2; len += 0.5) {   // from the rim out to a bright point
                int x = (int) Math.floor(cx + s[0] / n * len), y = (int) Math.floor(cy + s[1] / n * len);
                px(x, y, len > r + 0.6 ? 0xD8D8E0 : 0x8A8A94);
            }
        }
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
            double dx = x + 0.5 - cx, dy = y + 0.5 - cy, d = Math.hypot(dx, dy);
            if (d > r) continue;
            if (d > r - 0.95) { px(x, y, 0x2A2A32); continue; }
            double light = (-dx - dy) / (r * 1.4);           // upper left is bright
            int c = shade(0x6A6A74, (int) (light * 46));
            if (dx < -r * 0.15 && dy < -r * 0.15 && d < r * 0.55) c = 0xD0D0D8;   // the glint
            px(x, y, c);
        }
    }

    /** A line of chain links from (x0,y0) to (x1,y1), alternating light and dark. */
    static void chain(int x0, int y0, int x1, int y1) {
        int n = Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0));
        for (int i = 0; i <= n; i++) {
            int x = x0 + Math.round((x1 - x0) * i / (float) n), y = y0 + Math.round((y1 - y0) * i / (float) n);
            px(x, y, i % 2 == 0 ? 0xA8A8B0 : 0x585862);
        }
    }

    /** A wooden haft running down-left from the top, two pixels wide, with a leather grip and an iron butt cap. */
    static void haft(int x0, int y0, int len, int grip) {
        for (int i = 0; i < len; i++) {
            int x = x0 - i, y = y0 + i;
            boolean wrap = i >= len - grip - 1 && i < len - 1;
            int a = wrap ? (i % 2 == 0 ? 0x4A3020 : 0x2E1E14) : 0x8E5E34, b = wrap ? 0x241810 : 0x5C3A1E;
            if (i == len - 1) { a = 0x8A8A94; b = 0x4A4A54; }
            if (i == 0) { a = 0x9A9AA4; b = 0x55555F; }      // the iron ring the chain hangs from
            px(x, y, a); px(x + 1, y, b);
        }
    }

    static void flail(boolean war) {
        clear();
        if (!war) {
            haft(7, 8, 8, 3);                 // haft from (7,8) down to (0,15)
            chain(8, 7, 10, 5);
            ball(11.8, 3.8, 3.0);
        } else {
            haft(8, 7, 9, 4);                 // a longer haft
            chain(9, 6, 10, 5);
            ball(11.9, 3.6, 3.4);
            // a second, smaller head on its own chain
            chain(9, 7, 11, 9);
            ball(12.6, 10.6, 2.2);
        }
    }

    /**
     * A halberd lying corner to corner: the haft runs from the butt (bottom left) to the head (top right). The head
     * has a spike along the haft, a crescent axe blade on the upper-left side and a back hook on the lower-right.
     * Pixels are placed by s = x + y (across the haft) and t = x - y (along it); the haft is the line s = 15.
     */
    static void halberd(int steel, int edge, int dark, int wood, int woodD, boolean ornate) {
        clear();
        // the haft
        for (int i = 1; i <= 9; i++) { int x = i, y = 15 - i; px(x - 1, y, wood); px(x, y, woodD); }
        px(0, 15, 0x8A8A94);                                         // iron butt cap
        if (ornate) { px(1, 14, 0xD8B040); px(2, 13, 0x8A6A20); }      // a gilt ferrule
        // the axe blade: a crescent on the upper-left of the head
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
            int s = x + y, t = x - y;
            int out = 15 - s;                                         // how far from the haft line
            if (out < 1 || out > 5) continue;
            int lo = 2 - (out + 1) / 2, hi = 6 + out / 2;              // widens toward the cutting edge
            if (t < lo || t > hi) continue;
            int c = out >= 5 ? edge : (t == lo || t == hi || out == 1) ? dark : out == 4 ? shade(steel, 18) : steel;
            if (ornate && out == 3 && t >= 3 && t <= 6) c = 0xD8B040;   // an etched gold band
            px(x, y, c);
        }
        // the back hook: below-right of the haft, curving toward the point
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
            int s = x + y, t = x - y;
            if (s < 16 || s > 19) continue;
            if (t < 3 + (s - 16) || t > 5 + (s - 16) / 2) continue;
            px(x, y, s >= 18 ? edge : t == 3 + (s - 16) ? dark : steel);
        }
        // the socket and the spike along the haft
        px(9, 6, dark); px(10, 5, dark);
        for (int i = 0; i < 5; i++) { int x = 11 + i, y = 4 - i; px(x, y, i >= 3 ? edge : steel); if (i < 3) px(x, y + 1, dark); }
        if (ornate) { px(9, 7, 0xB02020); px(8, 8, 0x801414); px(10, 7, 0xB02020); }   // a red tassel at the socket
    }

    /** The haft every polearm shares, butt at the bottom left, running up to (top, 15 - top). */
    static void pole(int top, int wood, int woodD, int cap) {
        for (int i = 1; i <= top; i++) { int y = 15 - i; px(i - 1, y, wood); px(i, y, woodD); }
        px(0, 15, cap);
    }

    /** A spear head along the diagonal: a leaf blade from (x0,y0) to the point, lit on its upper edge. */
    static void leaf(int x0, int y0, int len, int width, int steel, int edge, int dark) {
        for (int i = 0; i < len; i++) {
            int x = x0 + i, y = y0 - i;
            double f = i / (double) (len - 1);
            int w = (int) Math.round(width * Math.sin(Math.PI * Math.min(1, f * 1.25)));   // widest a third of the way up
            px(x, y, i == len - 1 ? edge : steel);
            for (int k = 1; k <= w; k++) { px(x - 1, y - k + 1 - 1, edge); px(x + k, y + 1, dark); }   // lit upper side, shaded lower side
        }
    }

    static void lance() {   // the Border Lance: a long ash shaft, a round iron guard over the grip, a narrow steel head
        clear();
        pole(11, 0x9A6A3C, 0x64421E, 0x8A8A94);
        int[][] guard = {{3, 10}, {4, 11}, {2, 11}, {3, 12}, {4, 12}, {5, 11}, {2, 10}, {3, 9}, {5, 12}, {4, 13}};
        for (int[] g : guard) px(g[0], g[1], 0x7A7A84);
        px(3, 10, 0xB0B0BA); px(2, 10, 0xB0B0BA);
        leaf(11, 4, 5, 2, 0x9A9AA4, 0xD8D8E0, 0x55555F);
        px(10, 5, 0x55555F);
    }

    static void wyrmFang() {   // the Gilded Wyrm-Fang: a curved ivory fang lashed to a gilded haft
        clear();
        pole(9, 0xC89A3A, 0x8A6420, 0xD8B040);
        px(3, 12, 0x6A2A1E); px(5, 10, 0x6A2A1E);                          // red wrappings
        px(9, 6, 0x5A3A1E); px(10, 5, 0x5A3A1E); px(9, 5, 0x8A6420);        // the lashing
        int[][] fang = {{10, 4}, {11, 3}, {11, 4}, {12, 3}, {12, 2}, {13, 2}, {13, 1}, {14, 1}, {14, 0}, {12, 4}, {13, 3}};
        for (int[] p : fang) px(p[0], p[1], 0xE8E0C8);
        px(10, 4, 0xB8AC90); px(11, 4, 0xB8AC90); px(12, 4, 0x9C9078); px(13, 3, 0xB8AC90); px(15, 0, 0xFFFFFF);
    }

    static void trident() {   // the Watauga Gorge Trident: three barbed tines of river-dark steel
        clear();
        pole(9, 0x4A5A5A, 0x2A3636, 0x6A7A80);
        int s = 0x6A8A94, e = 0xB8E0EC, d = 0x2E4048;
        // the crossbar, square across the haft
        for (int k = -3; k <= 3; k++) px(10 + k, 5 + k, k == 0 ? s : d);
        // three tines running on from the crossbar, parallel to the haft
        for (int i = 1; i <= 5; i++) px(10 + i, 5 - i, i >= 4 ? e : s);
        for (int i = 1; i <= 2; i++) { px(7 + i, 2 - i, i == 2 ? e : s); px(13 + i, 8 - i, i == 2 ? e : s); }                                        // barbs on the outer tines
        px(15, 0, 0xE0F8FF);
    }

    static void sling() {
        clear();
        int cord = 0xC8B48A, cordD = 0x8A7450;
        // the finger loop, top left
        int[][] loop = {{1, 1}, {2, 0}, {3, 0}, {4, 1}, {4, 2}, {3, 3}, {2, 3}, {1, 2}};
        for (int[] p : loop) px(p[0], p[1], cordD);
        // two braided cords down to the pouch
        braid(3, 3, 6, 10, cord, cordD);
        braid(13, 2, 10, 10, cord, cordD);
        px(13, 1, cordD); px(14, 1, cord); px(13, 0, cord);   // the release knot
        // the leather pouch, cupped, with a stone in it
        int[] rows = {6, 11, 5, 12, 5, 12, 6, 11, 7, 10};
        for (int r = 0; r < 5; r++) for (int x = rows[r * 2]; x <= rows[r * 2 + 1]; x++) {
            int y = 10 + r;
            boolean edge = x == rows[r * 2] || x == rows[r * 2 + 1] || r == 4;
            px(x, y, edge ? 0x3E2614 : shade(0x7A4A28, (x - 8) * -4 + (r == 0 ? 12 : 0)));
        }
        px(8, 10, 0x9A9890); px(9, 10, 0x7A7870); px(8, 11, 0x8A8880); px(9, 11, 0x5A5850);   // the stone in the pouch
        px(8, 9, 0xB0AEA6);
    }

    static void braid(int x0, int y0, int x1, int y1, int a, int b) {
        int n = Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0));
        for (int i = 0; i <= n; i++) {
            int x = x0 + Math.round((x1 - x0) * i / (float) n), y = y0 + Math.round((y1 - y0) * i / (float) n);
            px(x, y, i % 2 == 0 ? a : b);
        }
    }

    /** A pebble (round) or a glans (almond-shaped sling bullet), with an optional mark or glow. */
    static void stone(int base, int light, int dark, boolean almond, int mark) {
        clear();
        double cx = 8, cy = almond ? 8.0 : 8.5, rx = almond ? 6.0 : 5.0, ry = almond ? 3.0 : 3.8;
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
            double dx = (x + 0.5 - cx) / rx, dy = (y + 0.5 - cy) / ry;
            double d;
            if (almond) {   // pointed at both ends, full in the middle
                double half = Math.abs(dx) >= 1 ? 0 : Math.pow(1 - Math.pow(Math.abs(dx), 1.7), 0.75);
                if (Math.abs(dy) > half) continue;
                d = Math.max(Math.abs(dx), half == 0 ? 1 : Math.abs(dy) / half);
                d = d * d;
            } else d = dx * dx + dy * dy;
            if (d > 1) continue;
            int c = d > 0.72 ? dark : (dx + dy < -0.5 ? light : base);
            if (!almond && (x * 7 + y * 3) % 11 == 0 && d < 0.72) c = shade(base, -10);   // a little grain
            px(x, y, c);
        }
        if (mark != 0) {
            if (mark == 0xD8B040) { for (int x = 5; x <= 10; x++) if (x % 2 == 1) px(x, 8, mark); }   // a stamped inscription
            else { px(5, 7, mark); px(7, 9, mark); px(9, 7, mark); px(11, 8, mark); px(8, 8, 0xC8F4FF); }   // sparks of light
        }
    }
}
