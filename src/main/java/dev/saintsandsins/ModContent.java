package dev.saintsandsins;

import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.UseAction;

/**
 * The mod's own blocks and items: building stone for the eastern domes and the Wheel's walls, and the props the
 * opening scenes need (a spear, a white cane, tower shields, a siege bomb, a wyrm's claw, a grave cross, a horn).
 */
public final class ModContent {
    private ModContent() {}

    public static final Block DOME_GOLD = block("dome_gold", Blocks.GOLD_BLOCK);
    public static final Block DOME_GREEN = block("dome_green", Blocks.TERRACOTTA);
    public static final Block DOME_BLUE = block("dome_blue", Blocks.TERRACOTTA);
    public static final Block DOME_RED = block("dome_red", Blocks.TERRACOTTA);
    public static final Block DOME_AZURE = block("dome_azure", Blocks.TERRACOTTA);
    public static final Block PLASTER_WHITE = block("plaster_white", Blocks.WHITE_TERRACOTTA);
    public static final Block PLASTER_OCHRE = block("plaster_ochre", Blocks.WHITE_TERRACOTTA);
    public static final Block PLASTER_ROSE = block("plaster_rose", Blocks.WHITE_TERRACOTTA);
    public static final Block CARVED_TRIM = block("carved_trim", Blocks.CALCITE);
    public static final Block FIELDSTONE_BRICKS = block("fieldstone_bricks", Blocks.STONE_BRICKS);
    public static final Block MOSSY_FIELDSTONE_BRICKS = block("mossy_fieldstone_bricks", Blocks.MOSSY_STONE_BRICKS);

    public static final Item SPEAR = item("spear", new PropItem(new Item.Settings().maxCount(1), UseAction.SPEAR));
    public static final Item HEADSMAN_AXE = item("headsman_axe", new PropItem(new Item.Settings().maxCount(1), UseAction.SPEAR));
    public static final Item WHITE_CANE = item("white_cane", new Item(new Item.Settings().maxCount(1)));
    public static final Item TOWER_SHIELD = item("tower_shield", new Item(new Item.Settings().maxCount(1)));
    public static final Item TOWER_SHIELD_HOT = item("tower_shield_hot", new Item(new Item.Settings().maxCount(1)));
    public static final Item TOWER_SHIELD_WHITE_HOT = item("tower_shield_white_hot", new Item(new Item.Settings().maxCount(1)));
    public static final Item SIEGE_BOMB = item("siege_bomb", new Item(new Item.Settings()));
    public static final Item WYRM_CLAW = item("wyrm_claw", new Item(new Item.Settings()));
    // art for the flails, slings and sling stones (the RPG items use these as their base)
    public static final Item FLAIL = item("flail", new Item(new Item.Settings().maxCount(1)));
    public static final Item WAR_FLAIL = item("war_flail", new Item(new Item.Settings().maxCount(1)));
    public static final Item SLING = item("sling", new Item(new Item.Settings().maxCount(1)));
    public static final Item HALBERD = item("halberd", new Item(new Item.Settings().maxCount(1)));
    public static final Item PALE_HALBERD = item("pale_halberd", new Item(new Item.Settings().maxCount(1)));
    public static final Item BLACK_HALBERD = item("black_halberd", new Item(new Item.Settings().maxCount(1)));
    public static final Item ORNATE_HALBERD = item("ornate_halberd", new Item(new Item.Settings().maxCount(1)));
    public static final Item BORDER_LANCE = item("border_lance", new Item(new Item.Settings().maxCount(1)));
    public static final Item WYRM_FANG_SPEAR = item("wyrm_fang_spear", new Item(new Item.Settings().maxCount(1)));
    public static final Item GORGE_TRIDENT = item("gorge_trident", new Item(new Item.Settings().maxCount(1)));
    public static final Item RIVER_STONE = item("river_stone", new Item(new Item.Settings()));
    public static final Item FIRED_CLAY_GLANS = item("fired_clay_glans", new Item(new Item.Settings()));
    public static final Item CAST_LEAD_GLANS = item("cast_lead_glans", new Item(new Item.Settings()));
    public static final Item INSCRIBED_GLANS = item("inscribed_glans", new Item(new Item.Settings()));
    public static final Item THUNDERSTONE_GLANS = item("thunderstone_glans", new Item(new Item.Settings()));
    public static final Item GRAVE_CROSS = item("grave_cross", new Item(new Item.Settings()));
    public static final Item BRASS_HORN = item("brass_horn", new PropItem(new Item.Settings().maxCount(1), UseAction.TOOT_HORN));

    public static void init() {}

    private static Block block(String id, Block like) {
        Block b = Registry.register(Registries.BLOCK, SaintsAndSins.id(id), new Block(AbstractBlock.Settings.copy(like)));
        Registry.register(Registries.ITEM, SaintsAndSins.id(id), new BlockItem(b, new Item.Settings()));
        return b;
    }

    private static Item item(String id, Item it) { return Registry.register(Registries.ITEM, SaintsAndSins.id(id), it); }

    /** A prop an actor can raise (a spear overhead, a horn to the lips) by "using" it. */
    public static final class PropItem extends Item {
        private final UseAction action;
        PropItem(Settings s, UseAction action) { super(s); this.action = action; }
        @Override public UseAction getUseAction(ItemStack stack) { return action; }
        @Override public int getMaxUseTime(ItemStack stack, LivingEntity user) { return 72000; }
    }
}
