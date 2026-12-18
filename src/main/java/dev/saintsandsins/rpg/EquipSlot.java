package dev.saintsandsins.rpg;

import net.minecraft.entity.EquipmentSlot;

/**
 * The paper doll. Head, chest, legs and feet live in Minecraft's own armour slots (so they show on the character),
 * the main hand is hotbar slot 0 (always the held item in Corinthio), the off hand is Minecraft's off hand, and the
 * rest are kept in the player's Corinthio data.
 */
public enum EquipSlot {
    HEAD("Head", EquipmentSlot.HEAD), NECK("Neck", null), SHOULDER("Shoulder", null), BACK("Back", null),
    CHEST("Chest", EquipmentSlot.CHEST), TABARD("Tabard", null), WRIST("Wrist", null),
    HANDS("Hands", null), WAIST("Waist", null), LEGS("Legs", EquipmentSlot.LEGS), FEET("Feet", EquipmentSlot.FEET),
    FINGER1("Finger", null), FINGER2("Finger", null), TRINKET1("Trinket", null), TRINKET2("Trinket", null),
    MAIN_HAND("Main Hand", EquipmentSlot.MAINHAND), OFF_HAND("Off Hand", EquipmentSlot.OFFHAND), RANGED("Ranged", null);

    public final String displayName;
    /** The vanilla slot that holds this one, or null if the mod stores it. */
    public final EquipmentSlot vanilla;

    EquipSlot(String displayName, EquipmentSlot vanilla) { this.displayName = displayName; this.vanilla = vanilla; }

    public static EquipSlot byName(String s) {
        try { return valueOf(s); } catch (Exception e) { return null; }
    }
}
