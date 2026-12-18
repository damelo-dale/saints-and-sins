package dev.saintsandsins.rpg;

/**
 * The peoples of Corinthio, drawn from Scripture and Christian legend, ten of them as in the classic open-world games.
 * Each leans its base stats a little (strength, agility, stamina, intellect, spirit), resists one school of magic,
 * may be bigger or smaller than most, and has one racial power (an ability with {@code "calling": "race:<id>"}).
 */
public enum Race {
    ABRAHAM("abraham", "Jewish", new int[]{0, 0, 1, 1, 2}, "shadow_res", 1.0f, F(Calling.HERALD, Calling.HOSPITALLER),
            "The covenant people, sons and daughters of Abraham, to whom it was said: \"I am thy shield.\" They "
                    + "keep the Law and the feasts, and they forget nothing. Kings send for their physicians when the "
                    + "court's own have given up. They resist shadow.",
            new int[]{0xF2D2B0, 0xE0B48C, 0xC89870, 0xA87850, 0x84603C}),
    GREEK("greek", "Hellenes", new int[]{-1, 0, -1, 3, 1}, "arcane_res", 1.0f, F(Calling.HERALD, Calling.ANCHORITE),
            "Children of the old Greek cities, who were arguing about the Logos long before anyone else and later "
                    + "carried the Gospel in their own tongue. Sharp of mind. They resist the arcane.",
            new int[]{0xF0D0A8, 0xDDB088, 0xC49468, 0xA4744C, 0x80583A}),
    ROMAN("roman", "Romans", new int[]{2, -1, 2, -1, 0}, "frost_res", 1.0f, F(Calling.TEMPLAR, Calling.COLLIER),
            "Heirs of the legions that built the roads, and of the Church that rose in their capital. A Roman will "
                    + "dig a ditch around camp even if he is only staying one night. They resist frost.",
            new int[]{0xF2D4B4, 0xDEB690, 0xC69A72, 0xA67A54, 0x86603E}),
    NEPHILIM("nephilim", "Nephilim", new int[]{3, -1, 2, -2, -1}, "frost_res", 1.12f, F(Calling.TEMPLAR, Calling.HUSCARL),
            "\"There were giants in the earth in those days... mighty men which were of old, men of renown.\" The "
                    + "great-limbed kin of the giants stand a head taller than other folk. Strong, though slow to think. "
                    + "They resist frost.",
            new int[]{0xF4DCC0, 0xE4C09C, 0xCCA27C, 0xAE8460, 0x8A6644}),
    CAIN("cain", "Half-Squatch", new int[]{2, -1, 3, -2, -1}, "nature_res", 1.1f, F(Calling.MOONSHINER, Calling.LONGHUNTER),
            "Big, shaggy mountain folk from the high hollows, a head taller than most. They keep to their own "
                    + "ridges and will help any neighbour who asks, and most of them can run a still or call a hog. Down in "
                    + "the valley towns people are polite to them, mostly. Some still tell the old story about Cain's mark. "
                    + "They resist nature.",
            new int[]{0x6A4A30, 0x4E3624, 0x8A6A4A, 0x3A2A20, 0x9A8470}),
    SAXON("saxon", "Anglo-Saxons", new int[]{1, 0, 1, -1, 1}, "fire_res", 1.0f, F(Calling.HUSCARL, Calling.WYRD_READER),
            "Folk of the shire and the mead-hall, who took the Cross from Augustine of Canterbury and the plough from their "
                    + "fathers. Stubborn in a fight and merry after it. They resist fire.",
            new int[]{0xF6DCC4, 0xEAC8A8, 0xD6AE8C, 0xBE9272, 0x9C7456}),
    BRITON("briton", "Britons", new int[]{-1, 0, 0, 2, 1}, "all_res", 1.0f, F(Calling.HEDGE_WITCH, Calling.FIDDLER),
            "The old people of the island, Arthur's and Merlin's, who still leave offerings at the holy wells. "
                    + "Magic slides off them a little: they resist every school slightly.",
            new int[]{0xF6DECA, 0xE8C8AC, 0xD2AE8E, 0xB89070, 0x967254}),
    EDENITE("edenite", "Edenites", new int[]{-1, 3, -1, 0, 1}, "nature_res", 0.92f, F(Calling.WHEELWRIGHT, Calling.FIDDLER),
            "Small, quick folk who say their great-grandmothers lived by the east gate of the Garden. They still "
                    + "talk to growing things, and animals rarely run from them. They resist nature.",
            new int[]{0xE8C8A0, 0xC8A070, 0xA88050, 0x8A6A3C, 0x6C5030}),
    LEONINE("leonine", "Leonine", new int[]{1, 3, 0, -2, -1}, "shadow_res", 1.0f, F(Calling.MISSIONARY, Calling.REIVER),
            "Lion-folk, descended (they say) from the lion St. Jerome freed of a thorn, which served his monastery "
                    + "for the rest of its life. They are fast and know it. They resist shadow.",
            new int[]{0xD8A860, 0xB88440, 0xE8D0A0, 0x5A4030, 0xF0F0E8}),
    NEHUSHTANI("nehushtani", "Nehushtani", new int[]{0, 0, 2, -1, 2}, "nature_res", 1.0f, F(Calling.WHEELWRIGHT, Calling.HEDGE_WITCH),
            "The scaled folk of the coastal blackwater, kin to the brazen serpent Moses lifted up in the wilderness, by which "
                    + "the bitten were healed. They breathe water as easily as air, and they resist nature.",
            new int[]{0xA8783C, 0x4E7A3A, 0x2E6A6A, 0x3A3A2E, 0x8A9A3A}),
    PHILISTINE("philistine", "Philistines", new int[]{2, -1, 2, 0, 0}, "fire_res", 1.06f, F(Calling.COLLIER, Calling.FOOTPAD),
            "Sea Peoples who came over the water from the isles and built five cities on the coast: Gaza, "
                    + "Ashkelon, Ashdod, Ekron and Gath. They kept the secret of iron when no other smith could forge it, "
                    + "and Gath bred champions like Goliath. Broad and hard-handed. They resist fire.",
            new int[]{0xE8C49C, 0xD4A880, 0xBC8E64, 0x9C7048, 0x7C5634}),
    ETHIOPIAN("ethiopian", "Ethiopians", new int[]{0, 2, 1, 0, 1}, "frost_res", 1.0f, F(Calling.MISSIONARY, Calling.ANCHORITE),
            "From the highlands of Aksum, the Queen of Sheba's country, which took the Gospel when Philip baptised "
                    + "the queen's treasurer on the Gaza road. Their monks cut whole churches out of the living rock, and "
                    + "their runners cross the mountains without tiring. They resist frost.",
            new int[]{0xA8724A, 0x8A5A38, 0x6E4428, 0x56341E, 0x3E2416}),
    MOOR("moor", "Moors", new int[]{0, 1, 0, 2, 0}, "fire_res", 1.0f, F(Calling.HOSPITALLER, Calling.REIVER),
            "From al-Andalus, where the library at Cordoba held more books than the rest of the West put together. "
                    + "Europe learned to distil from their alembics and to tell the hour by their astrolabes, and their "
                    + "light horse was feared on every border. They resist fire.",
            new int[]{0xD8B088, 0xB88C64, 0x9A6E48, 0x7A5234, 0x5A3A24}),
    LUMBEE("lumbee", "Lumbee", new int[]{0, 2, 1, 0, 0}, "nature_res", 1.0f, F(Calling.MOONSHINER, Calling.FOOTPAD),
            "People of the dark water, from the swamps and pine flats of the Lumber River, kin by their own telling to the "
                    + "coast peoples who took in the lost colonists of Roanoke. They have held their ground for centuries against "
                    + "every power that tried to move them, and once ran a hooded mob out of Hayes Pond in a single night. They "
                    + "resist nature.",
            new int[]{0xD8AE84, 0xC09468, 0xA47850, 0x86603C, 0x684A2E}),
    CHINESE("chinese", "Chinese", new int[]{0, 1, 0, 1, 1}, "arcane_res", 1.0f, F(Calling.LONGHUNTER, Calling.WYRD_READER),
            "From the Song empire, which printed books by the thousand. Its alchemists were looking for the elixir "
                    + "of life when they found the fire-drug instead. The Church of the East reached the old capital of "
                    + "Chang'an long ago and left its story carved on a stone. They resist arcane.",
            new int[]{0xF4DCC0, 0xE8C8A4, 0xD8B48C, 0xC49C74, 0xA8805C});

    public final String id, displayName, resist, blurb;
    /** Added to the calling's base strength, agility, stamina, intellect and spirit. */
    public final int[] stats;
    /** Body size (the scale attribute). */
    public final float scale;
    /** Skin (or fur, or scale) colours offered when making a character, as 0xRRGGBB. */
    public final int[] tones;
    /** The two callings this people takes to most readily: each adds to the calling's main stat. */
    public final Calling[] favoured;
    /** Added to a favoured calling's main stat. */
    public static final int FAVOURED_BONUS = 3;

    Race(String id, String displayName, int[] stats, String resist, float scale, Calling[] favoured, String blurb, int[] tones) {
        this.favoured = favoured;
        this.id = id; this.displayName = displayName; this.stats = stats; this.resist = resist; this.scale = scale;
        this.blurb = blurb; this.tones = tones;
    }

    /** Racial resistance, the classic 10 points (Britons: 4 to every school). */
    public int resistAmount() { return resist.equals("all_res") ? 4 : 10; }

    /** Fur, scales or a hide instead of bare skin. */
    public boolean furred() { return this == CAIN || this == LEONINE; }
    public boolean scaled() { return this == NEHUSHTANI; }

    private static Calling[] F(Calling... c) { return c; }

    public boolean favours(Calling c) { for (Calling f : favoured) if (f == c) return true; return false; }

    public static Race byId(String s) {
        if (s == null) return null;
        for (Race r : values()) if (r.id.equals(s)) return r;
        return null;
    }
}
