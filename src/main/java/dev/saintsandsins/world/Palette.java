package dev.saintsandsins.world;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;

import java.util.Locale;
import java.util.Map;

/** Maps OSM building colour / material / type tags to Minecraft blocks. */
public final class Palette {
    private Palette() {}

    private record Swatch(Block block, int rgb) {}

    private static final Swatch[] WALL_SWATCHES = {
            new Swatch(Blocks.WHITE_CONCRETE, 0xCFD5D6), new Swatch(Blocks.SMOOTH_QUARTZ, 0xEBE5DE),
            new Swatch(Blocks.CALCITE, 0xDFE0DC), new Swatch(Blocks.LIGHT_GRAY_CONCRETE, 0x7D7D73),
            new Swatch(Blocks.GRAY_CONCRETE, 0x36393D), new Swatch(Blocks.BLACK_CONCRETE, 0x080A0F),
            new Swatch(Blocks.BRICKS, 0x966153), new Swatch(Blocks.RED_TERRACOTTA, 0x8F3D2E),
            new Swatch(Blocks.BROWN_TERRACOTTA, 0x4D3323), new Swatch(Blocks.WHITE_TERRACOTTA, 0xD1B2A1),
            new Swatch(Blocks.LIGHT_GRAY_TERRACOTTA, 0x876B62), new Swatch(Blocks.ORANGE_TERRACOTTA, 0xA15325),
            new Swatch(Blocks.YELLOW_TERRACOTTA, 0xBA8523), new Swatch(Blocks.TERRACOTTA, 0x985E43),
            new Swatch(Blocks.SMOOTH_SANDSTONE, 0xDFD6AA), new Swatch(Blocks.STONE_BRICKS, 0x7A797A),
            new Swatch(Blocks.POLISHED_ANDESITE, 0x848685), new Swatch(Blocks.POLISHED_DIORITE, 0xBEBEBE),
            new Swatch(Blocks.BLUE_TERRACOTTA, 0x4A3B5B), new Swatch(Blocks.GREEN_TERRACOTTA, 0x4C532A),
            new Swatch(Blocks.CYAN_TERRACOTTA, 0x575B5B), new Swatch(Blocks.LIGHT_BLUE_CONCRETE, 0x2389C7),
            new Swatch(Blocks.YELLOW_CONCRETE, 0xF1AF15), new Swatch(Blocks.RED_CONCRETE, 0x8E2121),
            new Swatch(Blocks.GREEN_CONCRETE, 0x495B24), new Swatch(Blocks.BLUE_CONCRETE, 0x2D2F8F),
            new Swatch(Blocks.BROWN_CONCRETE, 0x603C20), new Swatch(Blocks.PINK_TERRACOTTA, 0xA14E4E),
    };

    private static final Map<String, Integer> NAMED = Map.ofEntries(
            Map.entry("white", 0xF0F0F0), Map.entry("black", 0x101010), Map.entry("grey", 0x808080), Map.entry("gray", 0x808080),
            Map.entry("lightgrey", 0xC0C0C0), Map.entry("lightgray", 0xC0C0C0), Map.entry("darkgrey", 0x505050), Map.entry("darkgray", 0x505050),
            Map.entry("silver", 0xC0C0C0), Map.entry("red", 0xA03020), Map.entry("darkred", 0x701810), Map.entry("maroon", 0x702020),
            Map.entry("brown", 0x7A4A30), Map.entry("tan", 0xD2B48C), Map.entry("beige", 0xE0D5B0), Map.entry("cream", 0xF0E8C8),
            Map.entry("yellow", 0xE0C040), Map.entry("orange", 0xD07030), Map.entry("pink", 0xE0A0A0), Map.entry("green", 0x507040),
            Map.entry("darkgreen", 0x305020), Map.entry("blue", 0x3050A0), Map.entry("lightblue", 0x80B0E0), Map.entry("navy", 0x202060),
            Map.entry("sandybrown", 0xF4A460), Map.entry("wheat", 0xF5DEB3), Map.entry("ivory", 0xFFFFF0), Map.entry("khaki", 0xC3B091),
            Map.entry("salmon", 0xE09070), Map.entry("teal", 0x308080), Map.entry("purple", 0x704080), Map.entry("gold", 0xD4AF37),
            Map.entry("bronze", 0x8C6A3C), Map.entry("copper", 0xB06A40), Map.entry("terracotta", 0xC06040)
    );

    static int parseColour(String c) {
        if (c == null || c.isEmpty()) return -1;
        c = c.trim().toLowerCase(Locale.ROOT).replace(" ", "").replace("_", "");
        if (c.startsWith("#")) {
            try {
                String h = c.substring(1);
                if (h.length() == 3) h = "" + h.charAt(0) + h.charAt(0) + h.charAt(1) + h.charAt(1) + h.charAt(2) + h.charAt(2);
                return Integer.parseInt(h.substring(0, 6), 16);
            } catch (Exception e) {
                return -1;
            }
        }
        Integer v = NAMED.get(c);
        return v == null ? -1 : v;
    }

    static Block nearest(int rgb) {
        int r = rgb >> 16 & 255, g = rgb >> 8 & 255, b = rgb & 255;
        Block best = Blocks.WHITE_CONCRETE;
        long bestD = Long.MAX_VALUE;
        for (Swatch s : WALL_SWATCHES) {
            int dr = r - (s.rgb >> 16 & 255), dg = g - (s.rgb >> 8 & 255), db = b - (s.rgb & 255);
            long d = 3L * dr * dr + 4L * dg * dg + 2L * db * db;
            if (d < bestD) { bestD = d; best = s.block; }
        }
        return best;
    }

    static int hash(int id) {
        int h = id * 0x9E3779B9;
        h ^= h >>> 15;
        h *= 0x85EBCA6B;
        return (h ^ h >>> 13) & 0x7fffffff;
    }

    static Block pick(int h, Block... options) { return options[h % options.length]; }

    public static void resolve(RegionData.Building b) {
        int h = hash(b.id);
        String kind = b.kind == null ? "" : b.kind;
        String mat = b.material.toLowerCase(Locale.ROOT);
        int col = parseColour(b.colour);
        boolean residential = switch (kind) {
            case "house", "detached", "semidetached_house", "terrace", "residential" -> true;
            default -> false;
        };
        Block wall;
        boolean glassy = false;
        if (col >= 0) wall = nearest(col);
        else if (mat.contains("glass")) { wall = Blocks.LIGHT_BLUE_STAINED_GLASS; glassy = true; }
        else if (mat.contains("brick")) wall = pick(h, Blocks.BRICKS, Blocks.BRICKS, Blocks.RED_TERRACOTTA, Blocks.TERRACOTTA);
        else if (mat.contains("marble")) wall = Blocks.SMOOTH_QUARTZ;
        else if (mat.contains("limestone") || mat.contains("sandstone")) wall = pick(h, Blocks.SMOOTH_SANDSTONE, Blocks.POLISHED_DIORITE);
        else if (mat.contains("granite")) wall = Blocks.POLISHED_ANDESITE;
        else if (mat.contains("stone")) wall = pick(h, Blocks.STONE_BRICKS, Blocks.POLISHED_DIORITE, Blocks.SMOOTH_SANDSTONE);
        else if (mat.contains("concrete") || mat.contains("cement")) wall = pick(h, Blocks.LIGHT_GRAY_CONCRETE, Blocks.WHITE_CONCRETE, Blocks.POLISHED_ANDESITE);
        else if (mat.contains("wood")) wall = Blocks.SPRUCE_PLANKS;
        else if (mat.contains("metal") || mat.contains("steel")) wall = Blocks.LIGHT_GRAY_CONCRETE;
        else if (mat.contains("plaster") || mat.contains("stucco")) wall = pick(h, Blocks.WHITE_TERRACOTTA, Blocks.WHITE_CONCRETE);
        else if (residential) {
            // D.C. rowhouses: mostly red brick, with painted brick in many colours.
            wall = pick(h, Blocks.BRICKS, Blocks.BRICKS, Blocks.BRICKS, Blocks.RED_TERRACOTTA, Blocks.TERRACOTTA,
                    Blocks.WHITE_TERRACOTTA, Blocks.LIGHT_GRAY_TERRACOTTA, Blocks.YELLOW_TERRACOTTA, Blocks.WHITE_CONCRETE,
                    Blocks.CYAN_TERRACOTTA, Blocks.SMOOTH_SANDSTONE, Blocks.BROWN_TERRACOTTA, Blocks.PINK_TERRACOTTA);
        } else switch (kind) {
            case "garage", "garages", "shed", "carport", "hut", "roof", "service" -> wall = pick(h, Blocks.LIGHT_GRAY_CONCRETE, Blocks.STONE_BRICKS, Blocks.SPRUCE_PLANKS);
            case "church", "cathedral", "chapel" -> wall = pick(h, Blocks.STONE_BRICKS, Blocks.BRICKS, Blocks.SMOOTH_SANDSTONE);
            case "government", "civic", "public", "museum" -> wall = pick(h, Blocks.SMOOTH_SANDSTONE, Blocks.POLISHED_DIORITE, Blocks.SMOOTH_QUARTZ, Blocks.WHITE_CONCRETE);
            case "industrial", "warehouse" -> wall = pick(h, Blocks.LIGHT_GRAY_CONCRETE, Blocks.BRICKS, Blocks.POLISHED_ANDESITE);
            default -> wall = pick(h, Blocks.SMOOTH_SANDSTONE, Blocks.LIGHT_GRAY_CONCRETE, Blocks.POLISHED_DIORITE, Blocks.WHITE_CONCRETE,
                    Blocks.BRICKS, Blocks.STONE_BRICKS, Blocks.POLISHED_ANDESITE, Blocks.WHITE_TERRACOTTA);
        }
        int rcol = parseColour(b.roofColour);
        Block roof = rcol >= 0 ? nearest(rcol) : pick(h >>> 4, Blocks.GRAY_CONCRETE, Blocks.LIGHT_GRAY_CONCRETE, Blocks.WHITE_CONCRETE, Blocks.GRAY_CONCRETE);
        b.wall = wall.getDefaultState();
        b.roof = roof.getDefaultState();
        b.window = glassy ? Blocks.LIGHT_BLUE_STAINED_GLASS.getDefaultState()
                : residential ? Blocks.GLASS.getDefaultState() : Blocks.GRAY_STAINED_GLASS.getDefaultState();
        b.floor = Blocks.SMOOTH_STONE.getDefaultState();
    }

    public static void resolve(RegionData.Line l) {
        String t = l.type;
        String s = l.surface;
        boolean unpaved = s.contains("gravel") || s.equals("compacted") || s.equals("unpaved") || s.equals("dirt") || s.equals("ground") || s.equals("earth") || s.equals("grass") || s.equals("sand") || s.equals("woodchips");
        Block block = Blocks.GRAY_CONCRETE;
        double w;
        int prio;
        boolean sidewalk = false;
        switch (t) {
            case "highway:motorway", "highway:trunk" -> { w = 11; prio = 10; }
            case "highway:motorway_link", "highway:trunk_link", "highway:primary_link", "highway:secondary_link", "highway:tertiary_link" -> { w = 6; prio = 8; }
            case "highway:primary" -> { w = 13; prio = 9; sidewalk = true; }
            case "highway:secondary" -> { w = 11; prio = 8; sidewalk = true; }
            case "highway:tertiary" -> { w = 10; prio = 7; sidewalk = true; }
            case "highway:residential", "highway:unclassified", "highway:living_street" -> { w = 8; prio = 6; sidewalk = true; }
            case "highway:service", "highway:busway" -> { w = 4.5; prio = 5; }
            case "highway:track" -> { w = 3; prio = 3; block = Blocks.DIRT_PATH; }
            case "highway:pedestrian" -> { w = 6; prio = 4; block = Blocks.SMOOTH_STONE; }
            case "highway:footway", "highway:path", "highway:cycleway", "highway:bridleway", "highway:steps" -> {
                w = 2; prio = 2;
                block = unpaved ? (s.contains("gravel") || s.equals("compacted") ? Blocks.GRAVEL : Blocks.DIRT_PATH)
                        : s.equals("brick") || s.equals("paving_stones") || s.equals("sett") ? Blocks.STONE_BRICKS
                        : Blocks.SMOOTH_STONE;
            }
            case "railway:rail", "railway:narrow_gauge" -> { w = 4; prio = 4; block = Blocks.GRAVEL; }
            case "railway:light_rail", "railway:tram", "railway:subway" -> { w = 3.5; prio = 4; block = Blocks.GRAVEL; }
            // water lines are carved as channels by CorinthioWorld; prio 1 so any road crossing them wins (a bridge or culvert)
            case "waterway:river" -> { w = 14; prio = 1; block = Blocks.WATER; }
            case "waterway:canal" -> { w = 6; prio = 1; block = Blocks.WATER; }
            case "waterway:stream" -> { w = 2.5; prio = 1; block = Blocks.WATER; }
            default -> { w = 0; prio = 0; }
        }
        if (l.width > 0.5) w = l.width;
        if (block == Blocks.GRAY_CONCRETE && unpaved) block = Blocks.GRAVEL;
        l.hw = w / 2.0;
        l.prio = prio;
        l.block = block.getDefaultState();
        l.sidewalk = sidewalk;
    }

    public static void resolve(RegionData.Area a) {
        switch (a.type) {
            case "river" -> { a.water = true; a.depth = 3; }      // mountain rivers: wide and shallow, at their own height
            case "water" -> { a.water = true; a.depth = a.poly.area() > 40000 ? 4 : 2; }
            case "pool" -> { a.water = true; a.depth = 2; }
            case "land" -> { a.water = false; a.land = true; }
            default -> a.water = false;
        }
        a.prio = switch (a.type) {
            case "wood", "scrub", "wetland" -> 1;
            case "grass", "cemetery", "golf", "flowerbed" -> 2;
            case "pitch", "sand", "rock" -> 3;
            case "parking" -> 4;
            case "plaza", "bridge" -> 5;
            default -> 0;
        };
    }

    public static BlockState groundFor(String areaType, int x, int z) {
        if (areaType == null) return Blocks.GRASS_BLOCK.getDefaultState();
        if (areaType.equals("parking") || areaType.equals("plaza") || areaType.equals("bridge")) {
            BlockState yard = Regions.yard(areaType, x, z);   // yards and squares in the four restyled places
            if (yard != null) return yard;
        }
        return switch (areaType) {
            case "wood" -> ((x * 31 + z * 17) & 7) == 0 ? Blocks.PODZOL.getDefaultState() : Blocks.GRASS_BLOCK.getDefaultState();
            case "scrub" -> ((x * 13 + z * 7) & 3) == 0 ? Blocks.COARSE_DIRT.getDefaultState() : Blocks.GRASS_BLOCK.getDefaultState();
            case "wetland" -> ((x * 13 + z * 7) & 3) == 0 ? Blocks.MUD.getDefaultState() : Blocks.MOSS_BLOCK.getDefaultState();
            case "sand" -> Blocks.SAND.getDefaultState();
            case "rock" -> Blocks.STONE.getDefaultState();
            case "pitch" -> Blocks.GRASS_BLOCK.getDefaultState();
            case "parking" -> Blocks.GRAY_CONCRETE.getDefaultState();
            case "plaza" -> Blocks.SMOOTH_STONE.getDefaultState();
            case "bridge" -> Blocks.GRAY_CONCRETE.getDefaultState();
            case "flowerbed" -> Blocks.ROOTED_DIRT.getDefaultState();
            case "farm" -> Flora.noise(x, z, 5, 0xC0A5) > 0.9 ? Blocks.COARSE_DIRT.getDefaultState() : Blocks.GRASS_BLOCK.getDefaultState();   // trodden ground at gates and troughs
            case "treefarm" -> Math.floorMod(z, 3) == 0 ? Blocks.COARSE_DIRT.getDefaultState() : Blocks.GRASS_BLOCK.getDefaultState();
            default -> Blocks.GRASS_BLOCK.getDefaultState();
        };
    }
}
