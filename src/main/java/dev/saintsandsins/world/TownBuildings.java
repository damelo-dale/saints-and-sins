package dev.saintsandsins.world;

import net.minecraft.block.Block;
import net.minecraft.block.Blocks;

import java.util.Locale;
import java.util.Set;

/**
 * Gives the non-house buildings of a suburban town the look of their type when the map has no height or
 * material for them (most of High Point's buildings): churches in red brick under a steep roof with a white
 * steeple over the door; shops one tall storey behind glass storefronts; warehouses and mills in metal
 * panels; schools in two storeys of brick; apartments under pitched roofs like the houses around them.
 */
public final class TownBuildings {
    private TownBuildings() {}

    public static final int PLAIN = 0, RETAIL = 1, INDUSTRIAL = 2, SCHOOL = 3;

    static final Set<String> CHURCH = Set.of("church", "chapel", "cathedral", "religious", "temple", "mosque", "synagogue");
    static final Set<String> SHOP = Set.of("retail", "commercial", "supermarket", "kiosk", "shop", "store", "restaurant", "fast_food");
    static final Set<String> WORKS = Set.of("industrial", "warehouse", "manufacture", "factory", "storage_tank", "hangar", "transportation");
    static final Set<String> SCHOOLS = Set.of("school", "university", "college", "kindergarten");
    static final Set<String> FLATS = Set.of("apartments", "dormitory");

    public static void resolve(RegionData data) {
        for (RegionData.Building b : data.buildings) {
            if (b.part || b.surveyed) continue;
            String kind = b.kind == null ? "" : b.kind.toLowerCase(Locale.ROOT), name = b.name.toLowerCase(Locale.ROOT);
            double area = b.poly.area();
            boolean untagged = b.levels <= 0 && Math.abs(b.height - 10.0) < 0.05; // the data tool's default height
            int h = Houses.hash(b.id * 131 + 17);
            if (CHURCH.contains(kind) || name.contains("church") || name.contains("chapel") || name.contains("meeting house")) {
                b.church = true;
                continue;
            }
            if (FLATS.contains(kind)) { b.flats = true; continue; }
            if (SCHOOLS.contains(kind) || name.contains("school") || name.contains("academy")) {
                b.townStyle = SCHOOL;
                if (untagged) b.height = 8.5;
                b.wall = Blocks.BRICKS.getDefaultState();
                continue;
            }
            boolean works = WORKS.contains(kind) || (kind.equals("yes") && area > 5000);
            boolean shop = SHOP.contains(kind) || (kind.equals("yes") && area >= 350 && area <= 5000);
            if (works) {
                b.townStyle = INDUSTRIAL;
                if (untagged) b.height = 8 + (h % 4);
                Block[] metal = {Blocks.LIGHT_GRAY_CONCRETE, Blocks.WHITE_CONCRETE, Blocks.SMOOTH_STONE, Blocks.BRICKS};
                b.wall = metal[h % metal.length].getDefaultState();
                b.roof = Blocks.LIGHT_GRAY_CONCRETE.getDefaultState();
            } else if (shop && untagged) {
                b.townStyle = RETAIL;
                b.height = 6;
                Block[] fronts = {Blocks.BRICKS, Blocks.SMOOTH_SANDSTONE, Blocks.WHITE_TERRACOTTA, Blocks.LIGHT_GRAY_CONCRETE, Blocks.BRICKS, Blocks.TERRACOTTA};
                b.wall = fronts[h % fronts.length].getDefaultState();
                b.window = Blocks.GLASS.getDefaultState();
            }
        }
    }
}
