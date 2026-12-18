package dev.saintsandsins.client;

import dev.saintsandsins.SaintsAndSins;
import dev.saintsandsins.rpg.Race;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Paints a player skin from the choices made at character creation (skin tone, face, eyes, hair, beard and clothes)
 * and keeps one texture per player. Every player's looks are sent to every client, so everyone sees the same thing.
 */
public final class Skins {
    private Skins() {}

    /** Looks indices. */
    public static final int TONE = 0, FACE = 1, EYES = 2, HAIR = 3, HAIR_COLOR = 4, BEARD = 5, SHIRT = 6, TROUSERS = 7, SLIM = 8, OUTFIT = 9, SIZE = 10;
    public static final String[] FACES = {"Plain", "Stern", "Gentle", "Weathered"};
    public static final String[] HAIRS = {"Bald", "Cropped", "Shoulder", "Long", "Braided", "Tonsure", "Hood"};
    public static final String[] BEARDS = {"None", "Stubble", "Short beard", "Long beard"};
    public static final String[] OUTFITS = {"Tunic", "Robe", "Jerkin", "Tabard", "Crusader"};
    public static final String[] EYE_NAMES = {"Brown", "Hazel", "Green", "Blue", "Grey", "Amber"};
    public static final int[] EYE = {0x5A3A1E, 0x8A6A2A, 0x3E7A3A, 0x3A6AB0, 0x7A8A96, 0xC08A20};
    public static final String[] HAIR_NAMES = {"Black", "Dark brown", "Brown", "Auburn", "Blond", "Ginger", "Grey", "White"};
    public static final int[] HAIR_C = {0x1E1A18, 0x3A2616, 0x6A4426, 0x8A3A1E, 0xC8A85A, 0xB0582A, 0x8A8A8A, 0xE0E0E0};
    public static final String[] CLOTH_NAMES = {"Undyed", "Brown", "Grey", "Black", "Red", "Blue", "Green", "Ochre", "Purple", "White"};
    public static final int[] CLOTH = {0xB8A888, 0x6A4A2E, 0x6A6A6A, 0x2A2A2A, 0x8A2A2A, 0x2E4A8A, 0x3A6A3A, 0xB08A3A, 0x5A3A7A, 0xE0DCD0};
    /** How many choices each look has. */
    public static int options(int i, Race r) {
        return switch (i) {
            case TONE -> r != null ? r.tones.length : 5;
            case FACE -> FACES.length; case EYES -> EYE.length; case HAIR -> HAIRS.length; case HAIR_COLOR -> HAIR_C.length;
            case BEARD -> BEARDS.length; case SHIRT, TROUSERS -> CLOTH.length; case SLIM -> 2; case OUTFIT -> OUTFITS.length;
            default -> 1;
        };
    }

    private record Entry(String key, Identifier id, boolean slim) {}
    private static final Map<UUID, Entry> TEX = new HashMap<>();
    private static final Map<UUID, int[]> LOOKS = new HashMap<>();
    private static final Map<UUID, Race> RACES = new HashMap<>();
    private static int serial;
    /** Skins painted with blacked-out spectacles (a spec ending ":shades"). */
    private static final java.util.Set<UUID> SHADES = new java.util.HashSet<>();
    private static boolean shades;

    public static void set(UUID who, Race race, int[] looks) {
        if (looks == null || looks.length < SIZE) { LOOKS.remove(who); RACES.remove(who); return; }
        LOOKS.put(who, looks.clone());
        if (race != null) RACES.put(who, race); else RACES.remove(who);
    }

    public static void clear() {
        for (Entry e : TEX.values()) MinecraftClient.getInstance().getTextureManager().destroyTexture(e.id);
        TEX.clear(); LOOKS.clear(); RACES.clear();
    }

    public static boolean has(UUID who) { return LOOKS.containsKey(who); }
    public static boolean slim(UUID who) { int[] l = LOOKS.get(who); return l != null && l[SLIM] == 1; }

    /** The painted skin for this player, or null if they have no looks yet. */
    public static Identifier texture(UUID who) {
        int[] l = LOOKS.get(who);
        if (l == null) return null;
        Race r = RACES.get(who);
        String key = (r != null ? r.id : "") + Arrays.toString(l);
        Entry e = TEX.get(who);
        if (e != null && e.key.equals(key)) return e.id;
        if (e != null) MinecraftClient.getInstance().getTextureManager().destroyTexture(e.id);
        Identifier id = SaintsAndSins.id("skins/" + who.toString().replace("-", "") + "_" + (serial++));
        shades = SHADES.contains(who);
        MinecraftClient.getInstance().getTextureManager().registerTexture(id, new NativeImageBackedTexture(paint(r, l)));
        shades = false;
        TEX.put(who, new Entry(key, id, l[SLIM] == 1));
        return id;
    }

    /** The texture for an NPC skin spec: "player:<uuid>" or "looks:<race>:<ten numbers>"; null if it is neither. */
    public static Identifier forSpec(String spec) {
        if (spec.startsWith("player:")) {
            try { return texture(UUID.fromString(spec.substring(7))); } catch (IllegalArgumentException e) { return null; }
        }
        if (!spec.startsWith("looks:")) return null;
        UUID key = UUID.nameUUIDFromBytes(spec.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        if (!LOOKS.containsKey(key)) {
            String[] p = spec.split(":");
            if (p.length < 3) return null;
            String[] n = p[2].split(",");
            int[] l = new int[SIZE];
            for (int i = 0; i < SIZE && i < n.length; i++) try { l[i] = Integer.parseInt(n[i].trim()); } catch (NumberFormatException ignored) {}
            set(key, Race.byId(p[1]), l);
            if (p.length > 3 && p[3].equals("shades")) SHADES.add(key);
        }
        return texture(key);
    }

    // ------------------------------------------------------------------ painting

    private static NativeImage img;
    private static long seed;

    static NativeImage paint(Race race, int[] l) {
        img = new NativeImage(64, 64, true);
        seed = Arrays.hashCode(l) * 31L + (race != null ? race.ordinal() : 0);
        int tone = race != null ? race.tones[Math.floorMod(l[TONE], race.tones.length)] : 0xD8B090;
        int hair = HAIR_C[Math.floorMod(l[HAIR_COLOR], HAIR_C.length)];
        int shirt = CLOTH[Math.floorMod(l[SHIRT], CLOTH.length)], trousers = CLOTH[Math.floorMod(l[TROUSERS], CLOTH.length)];
        boolean slim = l[SLIM] == 1, fur = race != null && race.furred(), scales = race != null && race.scaled();
        int outfit = Math.floorMod(l[OUTFIT], OUTFITS.length);
        int skinGrain = fur ? 18 : scales ? 14 : 5;

        // head (all six faces), then the body parts
        box(0, 0, 8, 8, 8, tone, skinGrain);
        box(16, 16, 8, 12, 4, shirt, 6);                           // body
        int aw = slim ? 3 : 4;
        box(40, 16, aw, 12, 4, shirt, 6);                          // right arm
        box(32, 48, aw, 12, 4, shirt, 6);                          // left arm
        box(0, 16, 4, 12, 4, trousers, 6);                         // right leg
        box(16, 48, 4, 12, 4, trousers, 6);                        // left leg
        // hands: the bottom of each arm is bare (or furred, or scaled)
        int handRows = outfit == 1 ? 2 : 4;
        armEnd(40, 16, aw, tone, handRows, skinGrain);
        armEnd(32, 48, aw, tone, handRows, skinGrain);
        // boots, belt and outfit details
        legEnd(0, 16, 0x3A2A1C); legEnd(16, 48, 0x3A2A1C);
        if (outfit == 1) {   // a robe falls over the legs
            box(0, 16, 4, 12, 4, shade(shirt, -8), 6); box(16, 48, 4, 12, 4, shade(shirt, -8), 6);
            legEnd(0, 16, 0x3A2A1C); legEnd(16, 48, 0x3A2A1C);
            rect(16, 30, 24, 1, 0x5A4026);                         // rope belt, lower
        } else {
            rect(16, 29, 24, 1, 0x4A3220);                         // belt
            rect(23, 29, 2, 1, 0xB09040);                          // buckle
            if (outfit == 2) {                                      // a leather jerkin over the shirt
                int lea = 0x6A4A2C;
                for (int y = 20; y < 29; y++) for (int x = 20; x < 28; x++) if (x < 22 || x > 25 || y > 24) px(x, y, grain(lea, 8));
                for (int y = 20; y < 29; y++) for (int x = 32; x < 40; x++) px(x, y, grain(lea, 8));
                for (int y = 20; y < 29; y++) { px(16, y, grain(lea, 8)); px(17, y, grain(lea, 8)); px(18, y, grain(lea, 8)); px(19, y, grain(lea, 8));
                    px(28, y, grain(lea, 8)); px(29, y, grain(lea, 8)); px(30, y, grain(lea, 8)); px(31, y, grain(lea, 8)); }
            } else if (outfit == 3) {                               // a tabard with a red cross, front and back
                for (int y = 20; y < 29; y++) { px(23, y, 0xA02020); px(24, y, 0xA02020); px(35, y, 0xA02020); px(36, y, 0xA02020); }
                for (int x = 20; x < 28; x++) { px(x, 23, 0xA02020); }
                for (int x = 32; x < 40; x++) { px(x, 23, 0xA02020); }
            } else {
                rect(22, 20, 4, 1, shade(shirt, -25));                 // collar
            }
        }
        if (scales) scaleShade();
        face(race, l, tone, hair);
        if (outfit == 4) crusader(aw); else hair(l, hair, race);
        if (race == Race.CAIN) shaggy(hair);
        if (shades) spectacles();
        NativeImage out = img; img = null;
        return out;
    }

    /** Mail from coif to toe under a white surcoat with a red cross, front and back, falling to the knee. */
    private static void crusader(int aw) {
        mail(40, 16, aw, 12, 4); mail(32, 48, aw, 12, 4);          // hauberk sleeves and mittens
        mail(0, 16, 4, 12, 4); mail(16, 48, 4, 12, 4);             // chausses
        mail(16, 16, 8, 12, 4);                                     // hauberk
        int w = 0xE8E4DA, red = 0xA01818;
        for (int y = 20; y < 32; y++) for (int x = 16; x < 40; x++) px(x, y, grain(w, 5));   // the surcoat over the body, all round
        rect(4, 20, 4, 5, w, 5); rect(12, 20, 4, 5, w, 5); rect(0, 20, 4, 5, w, 5); rect(8, 20, 4, 5, w, 5);         // its skirt over the right thigh
        rect(20, 52, 4, 5, w, 5); rect(28, 52, 4, 5, w, 5); rect(16, 52, 4, 5, w, 5); rect(24, 52, 4, 5, w, 5);     // and the left
        for (int y = 20; y < 32; y++) { px(23, y, red); px(24, y, red); px(35, y, red); px(36, y, red); }
        for (int x = 20; x < 28; x++) { px(x, 23, red); px(x, 24, red); }
        for (int x = 32; x < 40; x++) { px(x, 23, red); px(x, 24, red); }
        rect(16, 29, 24, 1, 0x4A3220);                              // sword belt
        legEnd(0, 16, 0x7A7A80); legEnd(16, 48, 0x7A7A80);          // mail feet
        // the coif: over the crown, the sides and back of the head, round the face and under the chin
        for (int y = 0; y < 8; y++) for (int x = 8; x < 24; x++) mailPx(x, y);
        for (int y = 8; y < 16; y++) { for (int x = 0; x < 8; x++) mailPx(x, y); for (int x = 16; x < 32; x++) mailPx(x, y); }
        for (int x = 8; x < 16; x++) { mailPx(x, 8); mailPx(x, 9); mailPx(x, 15); }
        for (int y = 10; y < 15; y++) { mailPx(8, y); mailPx(15, y); }
    }
    private static void mail(int u, int v, int w, int h, int d) {
        for (int y = v; y < v + d; y++) for (int x = u + d; x < u + d + 2 * w; x++) mailPx(x, y);
        for (int y = v + d; y < v + d + h; y++) for (int x = u; x < u + 2 * (d + w); x++) mailPx(x, y);
    }
    private static void mailPx(int x, int y) { px(x, y, ((x + y) & 1) == 0 ? grain(0x9A9AA2, 6) : grain(0x6A6A74, 6)); }

    /** A box's six faces in the standard skin layout: u,v at the top-left of the strip, w wide, h tall, d deep. */
    private static void box(int u, int v, int w, int h, int d, int c, int g) {
        rect(u + d, v, w, d, shade(c, 10), g);                   // top
        rect(u + d + w, v, w, d, shade(c, -12), g);              // bottom
        for (int y = 0; y < h; y++) {
            int row = shade(c, -y * 14 / Math.max(1, h));
            rect(u, v + d + y, d, 1, row, g);                    // right
            rect(u + d, v + d + y, w, 1, row, g);                // front
            rect(u + d + w, v + d + y, d, 1, row, g);            // left
            rect(u + 2 * d + w, v + d + y, w, 1, shade(row, -6), g);  // back
        }
    }

    private static void armEnd(int u, int v, int w, int tone, int rows, int g) {
        int d = 4, h = 12;
        for (int y = h - rows; y < h; y++) {
            rect(u, v + d + y, d, 1, tone, g); rect(u + d, v + d + y, w, 1, tone, g);
            rect(u + d + w, v + d + y, d, 1, tone, g); rect(u + 2 * d + w, v + d + y, w, 1, shade(tone, -6), g);
        }
        rect(u + d + w, v, w, d, shade(tone, -10), g);           // palm
    }

    private static void legEnd(int u, int v, int boot) {
        int d = 4, w = 4, h = 12;
        for (int y = h - 3; y < h; y++) {
            rect(u, v + d + y, d, 1, boot, 6); rect(u + d, v + d + y, w, 1, boot, 6);
            rect(u + d + w, v + d + y, d, 1, boot, 6); rect(u + 2 * d + w, v + d + y, w, 1, boot, 6);
        }
        rect(u + d + w, v, w, d, shade(boot, -10), 4);
    }

    private static void face(Race race, int[] l, int tone, int hair) {
        int fx = 8, fy = 8;
        int eye = race == Race.LEONINE || race == Race.NEHUSHTANI ? 0xD8B020 : EYE[Math.floorMod(l[EYES], EYE.length)];
        int faceType = Math.floorMod(l[FACE], FACES.length);
        int brow = shade(hair, -10);
        // eyes
        boolean slit = race == Race.LEONINE || race == Race.NEHUSHTANI;
        px(fx + 1, fy + 4, slit ? eye : 0xEEEEE8); px(fx + 2, fy + 4, slit ? 0x101010 : eye);
        px(fx + 5, fy + 4, slit ? 0x101010 : eye); px(fx + 6, fy + 4, slit ? eye : 0xEEEEE8);
        if (faceType == 1) { rect(fx + 1, fy + 3, 2, 1, brow); rect(fx + 5, fy + 3, 2, 1, brow); }          // stern: heavy brows
        else if (faceType == 2) { px(fx + 1, fy + 3, shade(brow, 30)); px(fx + 6, fy + 3, shade(brow, 30)); } // gentle: light brows
        else if (faceType == 3) { rect(fx + 1, fy + 3, 2, 1, brow); rect(fx + 5, fy + 3, 2, 1, brow);
            px(fx, fy + 5, shade(tone, -22)); px(fx + 7, fy + 5, shade(tone, -22)); }                          // weathered: lines
        else { px(fx + 2, fy + 3, brow); px(fx + 5, fy + 3, brow); }
        // nose and mouth
        if (race == Race.LEONINE) {
            int muzzle = shade(tone, 35);
            rect(fx + 2, fy + 5, 4, 3, muzzle);
            rect(fx + 3, fy + 5, 2, 1, 0x3A2420);
            rect(fx + 3, fy + 7, 2, 1, 0x5A3028);
        } else {
            rect(fx + 3, fy + 5, 2, 1, shade(tone, -18));
            int mouth = mix(shade(tone, -30), 0x8A3A30, 0.35f);
            rect(fx + 3, fy + 6, 2, 1, mouth);
            if (faceType == 2) { px(fx + 2, fy + 6, shade(mouth, 15)); px(fx + 5, fy + 6, shade(mouth, 15)); }
        }
        // beard
        int beard = Math.floorMod(l[BEARD], BEARDS.length);
        if (race == Race.LEONINE || race == Race.NEHUSHTANI) beard = 0;
        int bc = grainSeed(hair);
        switch (beard) {
            case 1 -> { for (int x = 1; x < 7; x++) for (int y = 6; y < 8; y++) if (((x + y) & 1) == 0 && !(y == 6 && (x == 3 || x == 4))) px(fx + x, fy + y, mix(tone, hair, 0.55f)); }
            case 2 -> { rect(fx + 1, fy + 6, 2, 1, bc); rect(fx + 5, fy + 6, 2, 1, bc); rect(fx + 1, fy + 7, 6, 1, bc);
                rect(0, fy + 6, 8, 2, bc); rect(16, fy + 6, 8, 2, bc); }
            case 3 -> { rect(fx + 1, fy + 5, 1, 1, bc); rect(fx + 6, fy + 5, 1, 1, bc); rect(fx + 1, fy + 6, 2, 1, bc); rect(fx + 5, fy + 6, 2, 1, bc);
                rect(fx + 1, fy + 7, 6, 1, bc); rect(0, fy + 5, 8, 3, bc); rect(16, fy + 5, 8, 3, bc);
                rect(fx + 2 + 32, fy + 7, 4, 1, bc); rect(fx + 1 + 32, fy + 6, 1, 1, bc); rect(fx + 6 + 32, fy + 6, 1, 1, bc); }   // the hat layer holds the beard below the chin
            default -> {}
        }
    }

    /** Round black lenses on a thin frame, painted on the face and again on the hat layer so they stand off it. */
    private static void spectacles() {
        int lens = 0x0C0C10, rim = 0x2A2A30, glint = 0x5A5A68;
        for (int[] o : new int[][]{{8, 8}, {40, 8}}) {
            int fx = o[0], fy = o[1];
            rect(fx + 1, fy + 3, 2, 2, lens); rect(fx + 5, fy + 3, 2, 2, lens);
            rect(fx + 3, fy + 3, 2, 1, rim);
            px(fx, fy + 3, rim); px(fx + 7, fy + 3, rim);
            px(fx + 1, fy + 3, glint); px(fx + 5, fy + 3, glint);
        }
        // the arms back along each side of the head
        for (int x = 0; x < 8; x++) { px(x, 11, rim); px(16 + x, 11, rim); }
    }

    private static void hair(int[] l, int hair, Race race) {
        int style = Math.floorMod(l[HAIR], HAIRS.length);
        if (race == Race.NEHUSHTANI) {   // a crest of horn-scales instead of hair
            rect(8, 0, 8, 8, shade(hair, -5), 10);
            for (int x = 10; x < 14; x += 2) { px(x, 8, shade(hair, 10)); }
            return;
        }
        if (style == 0) return;
        if (style == 6) {   // a hood in the shirt's colour, the face in its shadow
            int hood = grainSeed(CLOTH[Math.floorMod(l[SHIRT], CLOTH.length)]);
            int hc = CLOTH[Math.floorMod(l[SHIRT], CLOTH.length)];
            for (int x = 32; x < 64; x++) for (int y = 0; y < 16; y++) {
                boolean frontFace = x >= 40 && x < 48 && y >= 8;
                if (frontFace && y > 9 && x > 40 && x < 47) continue;
                px(x, y, grain(shade(hc, -10), 10));
            }
            for (int x = 9; x < 15; x++) for (int y = 9; y < 16; y++) {
                int c = img.getColor(x, y);
                img.setColor(x, y, abgr(shade(rgb(c), -45)));
            }
            return;
        }
        if (style == 5) {   // tonsure: a ring of hair round a shaved crown
            for (int y = 0; y < 8; y++) for (int x = 8; x < 16; x++) if (x < 10 || x > 13 || y < 2 || y > 5) px(x, y, grainSeed(hair));
            for (int x = 0; x < 32; x++) px(x, 8, grainSeed(hair));
            for (int x = 24; x < 32; x++) for (int y = 9; y < 12; y++) px(x, y, grainSeed(hair));
            return;
        }
        rect(8, 0, 8, 8, hair, 12);                                // crown
        int sideRows = switch (style) { case 1 -> 2; case 2 -> 5; case 3 -> 8; case 4 -> 3; default -> 2; };
        int backRows = switch (style) { case 1 -> 3; case 2 -> 6; case 3 -> 8; case 4 -> 8; default -> 3; };
        for (int x = 8; x < 16; x++) px(x, 8, grainSeed(hair));    // fringe
        if (style >= 2) { px(8, 9, grainSeed(hair)); px(15, 9, grainSeed(hair)); }
        for (int y = 0; y < sideRows; y++) for (int x = 0; x < 8; x++) {
            if (y > 2 && (x == 7 || x == 6) && style != 3) continue;      // keep the cheeks clear near the face
            px(x, 8 + y, grainSeed(hair)); px(16 + x, 8 + y, grainSeed(hair));
        }
        for (int y = 0; y < backRows; y++) for (int x = 24; x < 32; x++) px(x, 8 + y, grainSeed(hair));
        if (style == 4) {   // a braid down the back, on the jacket layer
            for (int y = 32 + 4; y < 32 + 12; y++) { px(35, y, grainSeed(hair)); px(36, y, grainSeed(hair)); }
        }
        if (style == 3) {   // long hair over the shoulders, on the jacket layer
            for (int y = 36; y < 41; y++) for (int x = 32; x < 40; x++) px(x, y, grainSeed(hair));
        }
    }

    private static void shaggy(int hair) {
        // the Half-Squatch: tufts of hair on the shoulders and forearms
        for (int x = 16; x < 40; x++) if (rand(x, 3) < 0.6) px(x, 20, grainSeed(shade(hair, 10)));
        for (int y = 28; y < 32; y++) for (int x = 40; x < 56; x++) if (rand(x, y) < 0.4) px(x, y, grainSeed(hair));
        for (int y = 60; y < 64; y++) for (int x = 32; x < 48; x++) if (rand(x, y) < 0.4) px(x, y, grainSeed(hair));
    }

    private static void scaleShade() {
        for (int y = 0; y < 64; y++) for (int x = 0; x < 64; x++) {
            int c = img.getColor(x, y);
            if ((c >>> 24) == 0) continue;
            if (((x + (y / 2) * 2) % 4) == 0 && y % 2 == 0) img.setColor(x, y, abgr(shade(rgb(c), -14)));
        }
    }

    // ------------------------------------------------------------------ pixel helpers (NativeImage is ABGR)

    private static void rect(int x, int y, int w, int h, int c) { rect(x, y, w, h, c, 0); }
    private static void rect(int x, int y, int w, int h, int c, int g) {
        for (int j = y; j < y + h; j++) for (int i = x; i < x + w; i++) px(i, j, g > 0 ? grain(c, g, i, j) : c);
    }
    private static void px(int x, int y, int rgb) { if (x >= 0 && y >= 0 && x < 64 && y < 64) img.setColor(x, y, abgr(rgb)); }
    private static int abgr(int rgb) { return 0xFF000000 | (rgb & 0xFF) << 16 | (rgb & 0xFF00) | (rgb >> 16 & 0xFF); }
    private static int rgb(int abgr) { return (abgr & 0xFF) << 16 | (abgr & 0xFF00) | (abgr >> 16 & 0xFF); }
    private static int grainCounter;
    private static int grain(int c, int g) { grainCounter++; return grain(c, g, grainCounter, grainCounter * 7); }
    private static int grainSeed(int c) { return grain(c, 14); }
    private static int grain(int c, int g, int x, int y) { return shade(c, (int) ((rand(x, y) - 0.5) * 2 * g)); }
    private static double rand(int x, int y) {
        long h = seed ^ (x * 73856093L) ^ (y * 19349663L);
        h = (h ^ (h >>> 13)) * 0x5bd1e995L;
        return ((h ^ (h >>> 15)) & 0xFFFF) / 65535.0;
    }
    static int shade(int c, int d) {
        int r = clamp((c >> 16 & 0xFF) + d), g = clamp((c >> 8 & 0xFF) + d), b = clamp((c & 0xFF) + d);
        return r << 16 | g << 8 | b;
    }
    private static int mix(int a, int b, float t) {
        int r = (int) ((a >> 16 & 0xFF) * (1 - t) + (b >> 16 & 0xFF) * t), g = (int) ((a >> 8 & 0xFF) * (1 - t) + (b >> 8 & 0xFF) * t),
                bl = (int) ((a & 0xFF) * (1 - t) + (b & 0xFF) * t);
        return r << 16 | g << 8 | bl;
    }
    private static int clamp(int v) { return Math.max(0, Math.min(255, v)); }
}
