package dev.saintsandsins.world;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.LeavesBlock;
import net.minecraft.block.FlowerbedBlock;
import net.minecraft.block.TallPlantBlock;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.util.math.Direction;

import java.util.HashMap;
import java.util.Map;

/**
 * The plant life of the High Country, by natural community. The communities, their sites and their species follow
 * Schafale and Weakley, <i>Classification of the Natural Communities of North Carolina, Third Approximation</i>
 * (NC Natural Heritage Program, 1990), and the NC Wildlife Resources Commission's spruce-fir account.
 * <p>
 * Corinthio is set before the chestnut blight and the woolly adelgids, so American chestnut still shares the canopy
 * of every oak forest, and the hemlocks and Fraser firs are whole. There is no Japanese cherry blossom, no tulip and
 * no cornflower here: the vanilla flowers used stand for native plants of the same look (azure bluet for bluets,
 * pink petals for spring beauty, lily of the valley for the mountain lily of the valley, poppy for bee balm and fire
 * pink, oxeye daisy for the white wood asters, dandelion for golden ragwort and goldenrod).
 */
final class Flora {
    private Flora() {}

    /** Mountain natural communities, from the highest peaks down to the valley bogs. */
    enum C {
        FRASER_FIR(100), SPRUCE_FIR(100), NORTHERN_HARDWOOD(90), BEECH_GAP(55), BOULDERFIELD(70),
        RED_OAK(85), MONTANE_OAK(85), CHESTNUT_OAK(80), PINE_OAK_HEATH(60),
        RICH_COVE(95), ACIDIC_COVE(95), HEMLOCK(100), ALLUVIAL(70),
        HEATH_BALD(4), GRASSY_BALD(2), ROCKY_SUMMIT(25), BOG(18);

        /** Percent of the forest grid's points that hold a canopy tree. */
        final int density;
        C(int density) { this.density = density; }
    }

    // ------------------------------------------------------------------ canopy and understory trees

    private record Pick(String[] kinds, int[] weights) {
        String get(int r) {
            int total = 0;
            for (int w : weights) total += w;
            r = Math.floorMod(r, total);
            for (int i = 0; i < kinds.length; i++) { r -= weights[i]; if (r < 0) return kinds[i]; }
            return kinds[kinds.length - 1];
        }
    }

    private static Pick p(Object... kv) {
        String[] k = new String[kv.length / 2];
        int[] w = new int[kv.length / 2];
        for (int i = 0; i < k.length; i++) { k[i] = (String) kv[2 * i]; w[i] = (Integer) kv[2 * i + 1]; }
        return new Pick(k, w);
    }

    private static final Map<C, Pick> CANOPY = new HashMap<>(), UNDER = new HashMap<>();
    static {
        CANOPY.put(C.FRASER_FIR, p("fraserfir", 70, "redspruce", 18, "yellowbirch", 6, "mountainash", 6));
        CANOPY.put(C.SPRUCE_FIR, p("redspruce", 64, "fraserfir", 14, "yellowbirch", 14, "mountainash", 4, "firecherry", 4));
        CANOPY.put(C.NORTHERN_HARDWOOD, p("beech", 30, "yellowbirch", 28, "buckeye", 15, "sugarmaple", 15, "blackcherry", 5, "redspruce", 4, "basswood", 3));
        CANOPY.put(C.BEECH_GAP, p("gapbeech", 80, "buckeye", 10, "yellowbirch", 10));
        CANOPY.put(C.BOULDERFIELD, p("yellowbirch", 85, "buckeye", 10, "redspruce", 5));
        CANOPY.put(C.RED_OAK, p("redoak", 44, "chestnut", 26, "redmaple", 10, "chestnutoak", 8, "yellowbirch", 5, "serviceberry", 4, "hemlock", 3));
        CANOPY.put(C.MONTANE_OAK, p("whiteoak", 24, "chestnut", 30, "redoak", 15, "chestnutoak", 9, "hickory", 10, "tuliptree", 5, "redmaple", 4, "whitepine", 3));
        CANOPY.put(C.CHESTNUT_OAK, p("chestnutoak", 40, "chestnut", 34, "redoak", 10, "pitchpine", 6, "redmaple", 5, "whitepine", 5));
        CANOPY.put(C.PINE_OAK_HEATH, p("pitchpine", 46, "chestnutoak", 24, "chestnut", 10, "carolinahemlock", 12, "redoak", 8));
        CANOPY.put(C.RICH_COVE, p("tuliptree", 24, "basswood", 10, "sugarmaple", 12, "buckeye", 12, "blackbirch", 8, "cucumbertree", 6, "hemlock", 10, "whiteash", 6, "beech", 6, "blackcherry", 6));
        CANOPY.put(C.ACIDIC_COVE, p("hemlock", 36, "tuliptree", 24, "blackbirch", 14, "yellowbirch", 10, "redmaple", 10, "redoak", 6));
        CANOPY.put(C.HEMLOCK, p("hemlock", 76, "whitepine", 10, "blackbirch", 9, "tuliptree", 5));
        CANOPY.put(C.ALLUVIAL, p("sycamore", 24, "hemlock", 26, "tuliptree", 14, "riverbirch", 12, "redmaple", 10, "yellowbirch", 8, "whitepine", 6));
        CANOPY.put(C.HEATH_BALD, p("stuntspruce", 70, "mountainash", 30));
        CANOPY.put(C.GRASSY_BALD, p("gapbeech", 60, "hawthorn", 40));
        CANOPY.put(C.ROCKY_SUMMIT, p("stuntspruce", 50, "stuntfir", 30, "mountainash", 20));
        CANOPY.put(C.BOG, p("redmaple", 40, "whitepine", 30, "hemlock", 20, "redspruce", 10));

        UNDER.put(C.FRASER_FIR, p("mountainash", 50, "firecherry", 30, "mountainmaple", 20));
        UNDER.put(C.SPRUCE_FIR, p("mountainmaple", 40, "mountainash", 35, "firecherry", 25));
        UNDER.put(C.NORTHERN_HARDWOOD, p("stripedmaple", 45, "mountainmaple", 25, "serviceberry", 20, "hophornbeam", 10));
        UNDER.put(C.BOULDERFIELD, p("mountainmaple", 70, "stripedmaple", 30));
        UNDER.put(C.RED_OAK, p("serviceberry", 40, "stripedmaple", 30, "witchhazel", 30));
        UNDER.put(C.MONTANE_OAK, p("sourwood", 40, "dogwood", 35, "serviceberry", 25));
        UNDER.put(C.CHESTNUT_OAK, p("sourwood", 60, "serviceberry", 20, "blackgum", 20));
        UNDER.put(C.PINE_OAK_HEATH, p("sourwood", 60, "blackgum", 40));
        UNDER.put(C.RICH_COVE, p("dogwood", 30, "silverbell", 25, "stripedmaple", 20, "fraser_magnolia", 15, "hophornbeam", 10));
        UNDER.put(C.ACIDIC_COVE, p("fraser_magnolia", 50, "silverbell", 50));
        UNDER.put(C.HEMLOCK, p("witchhazel", 100));
        UNDER.put(C.ALLUVIAL, p("ironwood", 50, "witchhazel", 30, "blackwillow", 20));
        UNDER.put(C.BOG, p("blackwillow", 100));
    }

    static String canopy(C c, int r) { return CANOPY.get(c).get(r); }
    static String under(C c, int r) { Pick p = UNDER.get(c); return p == null ? null : p.get(r); }

    /** Tree shapes: a round crown, a spire, whorled tiers (white pine), a clear tall bole, a giant with a 2x2 trunk. */
    enum Shape { ROUND, CONE, TIERS, BOLE, GIANT, SPREAD }

    record Tree(Block log, Block leaf, int trunk, int trunkVar, double r, double ry, Shape shape) {}

    private static final Map<String, Tree> TREES = new HashMap<>();
    private static void t(String k, Block log, Block leaf, int trunk, int var, double r, double ry, Shape s) { TREES.put(k, new Tree(log, leaf, trunk, var, r, ry, s)); }
    static {
        Block OAK = Blocks.OAK_LOG, BIRCH = Blocks.BIRCH_LOG, SPRUCE = Blocks.SPRUCE_LOG, DARK = Blocks.DARK_OAK_LOG,
                CHERRY = Blocks.CHERRY_LOG, YBIRCH = Blocks.STRIPPED_BIRCH_LOG, JUNGLE = Blocks.JUNGLE_LOG;
        Block OL = Blocks.OAK_LEAVES, BL = Blocks.BIRCH_LEAVES, SL = Blocks.SPRUCE_LEAVES, JL = Blocks.JUNGLE_LEAVES,
                DL = Blocks.DARK_OAK_LEAVES;
        // conifers
        t("redspruce", SPRUCE, SL, 11, 6, 2.4, 6.5, Shape.CONE);
        t("fraserfir", SPRUCE, SL, 7, 4, 1.9, 4.8, Shape.CONE);
        t("stuntspruce", SPRUCE, SL, 2, 3, 1.4, 2.6, Shape.CONE);
        t("stuntfir", SPRUCE, SL, 1, 2, 1.2, 2.2, Shape.CONE);
        t("hemlock", SPRUCE, SL, 10, 5, 3.4, 5.5, Shape.CONE);
        t("carolinahemlock", SPRUCE, SL, 6, 3, 2.6, 4.0, Shape.CONE);
        t("whitepine", SPRUCE, SL, 14, 5, 3.6, 7.0, Shape.TIERS);
        t("pitchpine", SPRUCE, SL, 7, 3, 2.6, 2.0, Shape.ROUND);
        // the high hardwoods
        t("yellowbirch", YBIRCH, BL, 6, 4, 3.2, 2.8, Shape.ROUND);
        t("beech", BIRCH, OL, 5, 3, 3.6, 2.8, Shape.SPREAD);
        t("gapbeech", BIRCH, OL, 2, 2, 2.6, 1.8, Shape.SPREAD);
        t("buckeye", OAK, JL, 9, 4, 3.0, 3.0, Shape.BOLE);
        t("sugarmaple", DARK, OL, 7, 3, 3.2, 3.0, Shape.ROUND);
        t("redmaple", OAK, DL, 5, 3, 2.8, 2.6, Shape.ROUND);
        t("blackcherry", CHERRY, OL, 8, 3, 2.6, 2.6, Shape.BOLE);
        t("basswood", OAK, BL, 9, 4, 3.0, 3.2, Shape.BOLE);
        // oaks, hickory and chestnut
        t("redoak", OAK, OL, 6, 4, 3.8, 2.8, Shape.SPREAD);
        t("whiteoak", OAK, DL, 6, 3, 4.2, 2.8, Shape.SPREAD);
        t("chestnutoak", DARK, OL, 6, 3, 3.4, 2.6, Shape.ROUND);
        t("chestnut", DARK, OL, 9, 5, 5.2, 3.4, Shape.GIANT);
        t("hickory", OAK, OL, 9, 4, 2.8, 3.0, Shape.BOLE);
        // cove and creek trees
        t("tuliptree", OAK, JL, 13, 6, 2.8, 3.6, Shape.BOLE);
        t("blackbirch", CHERRY, BL, 7, 3, 2.8, 2.6, Shape.ROUND);
        t("cucumbertree", OAK, JL, 10, 4, 2.8, 3.0, Shape.BOLE);
        t("whiteash", OAK, BL, 10, 4, 2.6, 3.0, Shape.BOLE);
        t("sycamore", BIRCH, OL, 8, 4, 4.0, 3.0, Shape.SPREAD);
        t("riverbirch", JUNGLE, BL, 5, 3, 2.8, 2.4, Shape.ROUND);
        // understory
        t("mountainash", OAK, OL, 2, 2, 1.8, 1.6, Shape.ROUND);
        t("firecherry", CHERRY, OL, 3, 2, 1.8, 1.8, Shape.ROUND);
        t("mountainmaple", OAK, OL, 1, 2, 1.6, 1.4, Shape.ROUND);
        t("stripedmaple", OAK, JL, 2, 2, 1.8, 1.4, Shape.ROUND);
        t("serviceberry", BIRCH, BL, 2, 3, 1.8, 1.6, Shape.ROUND);
        t("hophornbeam", OAK, OL, 3, 2, 2.0, 1.6, Shape.ROUND);
        t("witchhazel", OAK, OL, 1, 2, 1.8, 1.2, Shape.SPREAD);
        t("sourwood", DARK, DL, 3, 3, 1.8, 2.0, Shape.ROUND);
        t("dogwood", DARK, BL, 2, 2, 2.2, 1.2, Shape.SPREAD);
        t("silverbell", OAK, BL, 3, 2, 2.0, 1.6, Shape.ROUND);
        t("fraser_magnolia", OAK, JL, 3, 2, 2.0, 1.6, Shape.ROUND);
        t("blackgum", DARK, DL, 4, 3, 1.8, 2.2, Shape.ROUND);
        t("ironwood", OAK, OL, 2, 2, 1.8, 1.4, Shape.ROUND);
        t("blackwillow", OAK, BL, 2, 2, 2.2, 1.4, Shape.SPREAD);
        t("hawthorn", OAK, OL, 1, 2, 1.6, 1.2, Shape.SPREAD);
    }

    static Tree tree(String kind) { return TREES.get(kind); }

    // ------------------------------------------------------------------ shrubs

    static final BlockState ROSEBAY = leaves(Blocks.AZALEA_LEAVES), CATAWBA = leaves(Blocks.FLOWERING_AZALEA_LEAVES),
            HOBBLE = leaves(Blocks.OAK_LEAVES), ALDER = leaves(Blocks.BIRCH_LEAVES);

    static BlockState leaves(Block b) { return b.getDefaultState().with(LeavesBlock.PERSISTENT, true); }

    /** Fraction (0..1) of the ground a community's shrub thickets cover, and the thicket's height range. */
    static double thicket(C c) {
        return switch (c) {
            case ACIDIC_COVE -> 0.62; case HEMLOCK -> 0.58; case ALLUVIAL -> 0.30; case RICH_COVE -> 0.04;
            case CHESTNUT_OAK -> 0.42; case PINE_OAK_HEATH -> 0.66; case RED_OAK -> 0.16; case MONTANE_OAK -> 0.14;
            case HEATH_BALD -> 0.86; case ROCKY_SUMMIT -> 0.22; case SPRUCE_FIR -> 0.10; case FRASER_FIR -> 0.08;
            case NORTHERN_HARDWOOD -> 0.07; case BOULDERFIELD -> 0.06; case BOG -> 0.30; case GRASSY_BALD -> 0.05;
            default -> 0;
        };
    }

    /** One block of a thicket: rosebay rhododendron in the coves and creeks, mountain laurel on the dry ridges,
     *  Catawba rhododendron on the balds and summits, hobblebush under the high hardwoods, tag alder in the bogs. */
    static BlockState shrub(C c, int h) {
        int r = h % 100;
        return switch (c) {
            case ACIDIC_COVE, HEMLOCK, ALLUVIAL, RICH_COVE -> r < 88 ? ROSEBAY : CATAWBA;
            case CHESTNUT_OAK, PINE_OAK_HEATH, MONTANE_OAK -> r < 78 ? ROSEBAY : CATAWBA;   // mountain laurel, pink-white in June
            case RED_OAK -> r < 60 ? ROSEBAY : CATAWBA;
            case HEATH_BALD, ROCKY_SUMMIT -> r < 64 ? CATAWBA : ROSEBAY;
            case SPRUCE_FIR, FRASER_FIR -> r < 50 ? CATAWBA : HOBBLE;
            case BOG -> ALDER;
            default -> HOBBLE;
        };
    }

    static int shrubHeight(C c, int h) {
        return switch (c) {
            case ACIDIC_COVE, HEMLOCK -> 2 + h % 3;
            case ALLUVIAL, CHESTNUT_OAK, PINE_OAK_HEATH, HEATH_BALD -> 1 + h % 3;
            default -> 1 + h % 2;
        };
    }

    // ------------------------------------------------------------------ herbs and ground cover

    private static BlockState b(Block b) { return b.getDefaultState(); }

    static final BlockState SHORT = b(Blocks.SHORT_GRASS), FERN = b(Blocks.FERN), MOSSC = b(Blocks.MOSS_CARPET),
            BLUET = b(Blocks.AZURE_BLUET), RAGWORT = b(Blocks.DANDELION), BEEBALM = b(Blocks.POPPY), ASTER = b(Blocks.OXEYE_DAISY),
            LILY = b(Blocks.LILY_OF_THE_VALLEY), RED_SHROOM = b(Blocks.RED_MUSHROOM), BROWN_SHROOM = b(Blocks.BROWN_MUSHROOM),
            HUCKLEBERRY = b(Blocks.AZALEA), SANDMYRTLE = b(Blocks.FLOWERING_AZALEA),
            LARGE_FERN = b(Blocks.LARGE_FERN), TALL_GRASS = b(Blocks.TALL_GRASS), PITCHER = b(Blocks.PITCHER_PLANT),
            SPRING_BEAUTY = b(Blocks.PINK_PETALS);

    private static final Map<C, Object[]> HERBS = new HashMap<>();
    private static final Map<C, Integer> HERB_COVER = new HashMap<>();
    private static void herbs(C c, int cover, Object... kv) { HERBS.put(c, kv); HERB_COVER.put(c, cover); }
    static {
        // mountain wood sorrel and fern carpets over moss under the spruce and fir
        herbs(C.FRASER_FIR, 48, FERN, 42, LARGE_FERN, 10, MOSSC, 34, SHORT, 10, LILY, 4);
        herbs(C.SPRUCE_FIR, 46, FERN, 40, LARGE_FERN, 10, MOSSC, 30, SHORT, 12, LILY, 4, RED_SHROOM, 2, ASTER, 2);
        // the lush herb layer of the northern hardwoods: ferns, wood asters, trilliums, spring beauty, sedges
        herbs(C.NORTHERN_HARDWOOD, 56, FERN, 30, LARGE_FERN, 8, SHORT, 24, ASTER, 8, LILY, 4, BEEBALM, 3, SPRING_BEAUTY, 7, RAGWORT, 3, BLUET, 3);
        herbs(C.BEECH_GAP, 72, SHORT, 56, FERN, 24, SPRING_BEAUTY, 9, LILY, 4, BEEBALM, 3, ASTER, 4);
        herbs(C.BOULDERFIELD, 22, FERN, 46, MOSSC, 40, BEEBALM, 8, ASTER, 6);
        herbs(C.RED_OAK, 34, FERN, 34, SHORT, 34, LILY, 10, ASTER, 8, RAGWORT, 4, HUCKLEBERRY, 10);
        herbs(C.MONTANE_OAK, 22, FERN, 38, SHORT, 38, LILY, 5, ASTER, 5, HUCKLEBERRY, 14);
        herbs(C.CHESTNUT_OAK, 16, FERN, 30, SHORT, 30, HUCKLEBERRY, 34, LILY, 6);
        // little bluestem, bracken and coreopsis among the heath on the dry pine ridges
        herbs(C.PINE_OAK_HEATH, 14, SHORT, 50, FERN, 26, RAGWORT, 8, HUCKLEBERRY, 16);
        // the richest herb layer in the mountains
        herbs(C.RICH_COVE, 66, FERN, 24, LARGE_FERN, 10, SHORT, 14, SPRING_BEAUTY, 12, BEEBALM, 6, ASTER, 8, LILY, 6, BLUET, 6, BROWN_SHROOM, 2, RED_SHROOM, 1, RAGWORT, 3);
        herbs(C.ACIDIC_COVE, 16, FERN, 60, MOSSC, 26, LILY, 6, BROWN_SHROOM, 2);
        herbs(C.HEMLOCK, 14, FERN, 56, MOSSC, 34, LILY, 4, BROWN_SHROOM, 2);
        herbs(C.ALLUVIAL, 42, TALL_GRASS, 18, SHORT, 30, FERN, 22, LARGE_FERN, 10, RAGWORT, 10, BEEBALM, 5);
        herbs(C.HEATH_BALD, 10, SHORT, 40, FERN, 40, SANDMYRTLE, 20);
        // mountain oat grass, three-toothed cinquefoil and bluets on the grassy balds
        herbs(C.GRASSY_BALD, 82, SHORT, 60, TALL_GRASS, 14, BLUET, 11, RAGWORT, 5, ASTER, 5, FERN, 5);
        herbs(C.ROCKY_SUMMIT, 18, SHORT, 44, MOSSC, 30, BLUET, 10, SANDMYRTLE, 16);
        // sphagnum, cinnamon fern, sedges and purple pitcher plant in the bogs
        herbs(C.BOG, 64, LARGE_FERN, 24, TALL_GRASS, 22, SHORT, 18, PITCHER, 10, MOSSC, 16, RAGWORT, 4);
    }

    /** The herb at one spot, or null for bare ground. */
    static BlockState herb(C c, int h) {
        if (h % 100 >= HERB_COVER.get(c)) return null;
        Object[] kv = HERBS.get(c);
        int total = 0;
        for (int i = 1; i < kv.length; i += 2) total += (Integer) kv[i];
        int r = (h >>> 8) % total;
        for (int i = 0; i < kv.length; i += 2) { r -= (Integer) kv[i + 1]; if (r < 0) return (BlockState) kv[i]; }
        return null;
    }

    static final BlockState BLACKBERRY = b(Blocks.SWEET_BERRY_BUSH).with(net.minecraft.block.SweetBerryBushBlock.AGE, 2),
            FIELD_STONE = b(Blocks.MOSSY_COBBLESTONE);

    /**
     * Cover for open ground outside the woods. The High Country's hayfields and cattle pasture are thick fescue and
     * orchardgrass, uneven where one strip went uncut, with ox-eye daisies, buttercups and bluets through it, blackberry
     * along the old fencerows and a grey field stone where the plough never reached. Meadows and parks are the same but
     * lighter. Town lawns, ball fields, golf courses and churchyards are mown. Returns null for bare grass.
     */
    static BlockState open(String area, int x, int z, int h) {
        int r = h % 1000;
        switch (area) {
            case "farm", "grass" -> {
                boolean hay = area.equals("farm");
                if (hay && r < 2) return FIELD_STONE;
                if (noise(x, z, 9, 0xB1AC) > (hay ? 0.84 : 0.88)) return (h >>> 5) % 3 == 0 ? null : BLACKBERRY;
                double uncut = noise(x, z, 11, 0xFE5C);     // 0..1: patches of long grass between mown or grazed ground
                int cover = (int) ((hay ? 55 : 40) + uncut * 40);
                if ((h >>> 3) % 100 >= cover) return null;
                int k = (h >>> 10) % 100;
                int tall = 4 + (int) (uncut * uncut * 60);
                if (k < tall) return TALL_GRASS;
                if (k < tall + 4) return ASTER;
                if (k < tall + 10) return RAGWORT;
                if (k < tall + (hay ? 12 : 15)) return BLUET;
                return SHORT;
            }
            case "developed", "pitch", "golf", "cemetery" -> {
                if (r < 15) return (h >>> 12) % 4 == 0 ? RAGWORT : SHORT;
                return null;
            }
            default -> { return r < 80 ? SHORT : null; }
        }
    }

    private static final BlockState GRASS_B = b(Blocks.GRASS_BLOCK), PODZOL_B = b(Blocks.PODZOL), COARSE_B = b(Blocks.COARSE_DIRT), MOSS_B = b(Blocks.MOSS_BLOCK);

    /**
     * The woods floor at one spot. Under the crowns it is a continuous litter layer that suits the community: needle
     * duff and moss under spruce and fir and hemlock, oak leaves on the dry slopes, a green herb layer mixed with litter
     * in the rich hardwoods and coves. In the gaps where sun reaches the ground it is grass. Patches come from smooth
     * noise so the floor reads as drifts, not single speckled blocks. Bogs, boulderfields and summits keep their ground.
     */
    static BlockState floor(C c, int x, int z, boolean shaded, BlockState now) {
        double n = noise(x, z, 4, 0xF100 + c.ordinal()), m = noise(x, z, 7, 0xD0FF);
        switch (c) {
            case BOG, BOULDERFIELD, ROCKY_SUMMIT, GRASSY_BALD, HEATH_BALD -> { return now; }
            default -> {}
        }
        if (!shaded) return m > 0.8 && c != C.ALLUVIAL ? PODZOL_B : GRASS_B;   // a drift of blown leaves at the edge of a gap
        return switch (c) {
            case FRASER_FIR, SPRUCE_FIR -> n < 0.45 ? MOSS_B : PODZOL_B;
            case HEMLOCK, ACIDIC_COVE -> n < 0.3 ? MOSS_B : PODZOL_B;
            case RED_OAK, MONTANE_OAK, CHESTNUT_OAK, PINE_OAK_HEATH -> n < 0.15 ? COARSE_B : n > 0.85 ? GRASS_B : PODZOL_B;
            default -> n < 0.5 ? PODZOL_B : GRASS_B;   // northern hardwoods, beech gaps, rich coves, bottomland
        };
    }

    static boolean tall(BlockState s) { return s.getBlock() instanceof TallPlantBlock; }

    static BlockState upper(BlockState s) { return s.with(TallPlantBlock.HALF, DoubleBlockHalf.UPPER); }

    static BlockState petals(int h) {
        return SPRING_BEAUTY.with(FlowerbedBlock.FLOWER_AMOUNT, 1 + h % 4).with(FlowerbedBlock.FACING, Direction.fromHorizontal(h >>> 4 & 3));
    }

    /** Smooth 0..1 noise on a grid of the given cell size, for thickets and patches that hang together. */
    static double noise(int x, int z, int cell, int seed) {
        int cx = Math.floorDiv(x, cell), cz = Math.floorDiv(z, cell);
        double fx = (x - cx * cell) / (double) cell, fz = (z - cz * cell) / (double) cell;
        fx = fx * fx * (3 - 2 * fx);
        fz = fz * fz * (3 - 2 * fz);
        double a = v(cx, cz, seed), b = v(cx + 1, cz, seed), c = v(cx, cz + 1, seed), d = v(cx + 1, cz + 1, seed);
        return (a * (1 - fx) + b * fx) * (1 - fz) + (c * (1 - fx) + d * fx) * fz;
    }

    private static double v(int cx, int cz, int seed) {
        return (CorinthioWorld.hash(cx * 73856093 ^ cz * 19349663 ^ seed) & 0xffff) / 65535.0;
    }
}
