package dev.saintsandsins;

/** The Seven, the pantheon of the Mishi. A Mishi follower pledges to one of them as patron. */
public enum Sin {
    LUST("Lust", 0xFFE05A9A, "A leering, greasy, skinny-fat man who sees everyone as an object and keeps whispering "
            + "\"but what if...\" until you do too."),
    WRATH("Wrath", 0xFFE04A2A, "A quiet, blind young man in a light gray suit, with a cane and dark glasses. "
            + "His eyes are fire. Few see them flare above the lenses and live."),
    SLOTH("Sloth", 0xFF8A9AE0, "A soft, beautiful, welcoming woman whose voice asks only that you lie down and rest. "
            + "Her heaven is a bed you will never want to leave."),
    GREED("Greed", 0xFFE0C04A, "An old woman nobody has ever seen. She trusts no one, shares nothing, and only takes "
            + "wagers she cannot lose. The souls she wins do as she says."),
    GLUTTONY("Gluttony", 0xFFC0783A, "A hulking, drunken, iron-pumping bro who eats, beds and breaks whatever is in "
            + "reach. Strength exists so he can take."),
    ENVY("Envy", 0xFF4AC07A, "A vast amalgam of a million bodies and faces, stealing every look, likeness and gift "
            + "it covets so it can be everyone at once."),
    PRIDE("Pride", 0xFFF0F0F0, "A neurotic paragon who never breaks a law or slips where anyone can see. Pride is good "
            + "only to be worshipped and wicked whenever he thinks no one is looking. Half the realm already knows.");

    public final String displayName, blurb;
    public final int color;

    Sin(String displayName, int color, String blurb) { this.displayName = displayName; this.color = color; this.blurb = blurb; }

    public static Sin byId(String id) {
        if (id == null) return null;
        for (Sin s : values()) if (s.name().equalsIgnoreCase(id)) return s;
        return null;
    }
}
