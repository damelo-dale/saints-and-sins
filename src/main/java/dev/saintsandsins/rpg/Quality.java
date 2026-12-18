package dev.saintsandsins.rpg;

/** Item quality: the colour of an item's name, from vendor junk to legend. */
public enum Quality {
    POOR("poor", "Poor", 0xFF9D9D9D),
    COMMON("common", "Common", 0xFFFFFFFF),
    UNCOMMON("uncommon", "Uncommon", 0xFF1EFF00),
    RARE("rare", "Rare", 0xFF0070DD),
    EPIC("epic", "Epic", 0xFFA335EE),
    LEGENDARY("legendary", "Legendary", 0xFFFF8000);

    public final String id, displayName;
    public final int color;

    Quality(String id, String displayName, int color) { this.id = id; this.displayName = displayName; this.color = color; }

    public static Quality byId(String s) {
        for (Quality q : values()) if (q.id.equalsIgnoreCase(s)) return q;
        return COMMON;
    }
}
