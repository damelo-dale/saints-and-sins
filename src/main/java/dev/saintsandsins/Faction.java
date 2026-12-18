package dev.saintsandsins;

public enum Faction {
    SONS_OF_ST_GEORGE("sons_of_st_george", "Sons of St. George", 0xFFE8DCB0,
            "A holy order of knights sworn to slay every demon and dragon that walks Corinthio. Zealous, stern and incorruptible. "
                    + "They pray at dawn, ride at noon, and do not rest while a wyrm still breathes."),
    ASHEN("ashen", "The Ashen", 0xFFD0703A,
            "Radical anarchists who hold that every crown, council and law is an affront to the natural world. "
                    + "Free-marketeers and commune-folk feud around the same bonfires; their gods are many and their feasts are long."),
    MISHI("mishi", "Mishi", 0xFFA45AD0,
            "A cult that worships the Seven: Lust, Wrath, Sloth, Greed, Gluttony, Envy and Pride. "
                    + "Each follower pledges their soul to one patron sin, and every patron wants more souls."),
    AQUILLAR("aquillar", "Aquillar", 0xFF4F8FE8,
            "The hereditary crown of Corinthio, ruled by House Hern, who trace their line to St. Peter. "
                    + "Wise, gracious and endlessly scheming, so many schemes run at once that the realm itself stands still."),
    WHEEL("wheel", "The Wheel", 0xFF4FC27A,
            "A new movement led by the High Draconic Elders, priests who claim Merlin's blood and speak with spirits "
                    + "through potions and herbs. Unelected and unashamed, they mean to break the reign of Aquillar.");

    public final String id, displayName, blurb;
    public final int color;

    Faction(String id, String displayName, int color, String blurb) {
        this.id = id; this.displayName = displayName; this.color = color; this.blurb = blurb;
    }

    /** Starting reputation, row = your faction, column = theirs (order of {@link #values()}). */
    private static final int[][] START = {
            //  Sons    Ashen  Mishi  Aquil  Wheel
            {  3000, -1000, -6000,  1000, -1000 },  // Sons of St. George
            { -1000,  3000,     0, -3500, -1000 },  // Ashen
            { -6000,   500,  3000, -1000,     0 },  // Mishi
            {  1000, -3500, -1000,  3000, -3500 },  // Aquillar
            { -1000,     0,     0, -3500,  3000 },  // Wheel
    };

    public int startingRepWith(Faction other) { return START[ordinal()][other.ordinal()]; }

    public static final int MIN_REP = -42000, MAX_REP = 42999;

    public static String standing(int rep) {
        if (rep < -6000) return "Hated";
        if (rep < -3000) return "Hostile";
        if (rep < 0) return "Unfriendly";
        if (rep < 3000) return "Neutral";
        if (rep < 9000) return "Friendly";
        if (rep < 21000) return "Honored";
        if (rep < 42000) return "Revered";
        return "Exalted";
    }

    public static Faction byId(String id) {
        if (id == null) return null;
        for (Faction f : values()) if (f.id.equalsIgnoreCase(id) || f.name().equalsIgnoreCase(id)) return f;
        return null;
    }
}
