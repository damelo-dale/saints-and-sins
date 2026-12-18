package dev.saintsandsins.rpg;

import java.util.Set;

/**
 * A character's calling (class). Each has a resource, the heaviest armour it can wear, the weapons it is trained in,
 * and base stats that grow with level. Stats: strength, agility, stamina, intellect, spirit.
 */
public enum Calling {
    TEMPLAR("templar", "Templar", 0xFFD8B070, Resource.FAITH, 4, Set.of("sword", "axe", "mace", "polearm", "dagger", "fist", "shield", "bow", "crossbow", "gun", "thrown", "halberd", "flail"),
            new int[]{22, 18, 22, 16, 17}, new int[]{3, 1, 2, 0, 1}, "Tank or melee damage",
            "A sworn knight in heavy plate, fighting on Faith. A Templar goes into battle with Faith full and "
                    + "spends it on every great blow. Prayer renews it, even in the thick of a fight, and so does every blow "
                    + "struck or taken in the cause. Any banner may knight a Templar, though St. George's Sons made the "
                    + "order famous."),
    FOOTPAD("footpad", "Footpad", 0xFFE8E070, Resource.ENERGY, 2, Set.of("dagger", "sword", "mace", "fist", "bow", "crossbow", "gun", "thrown", "sling"),
            new int[]{18, 23, 20, 17, 18}, new int[]{1, 3, 1, 0, 1}, "Melee damage",
            "A cutpurse or a knife for hire, in quiet leather. A Footpad works a mark over with small cuts, then "
                    + "spends every one of them on a single ugly finishing blow. The Ashen's free hands train the best of "
                    + "them."),
    HEDGE_WITCH("hedge_witch", "Hedge-Witch", 0xFF9C72D8, Resource.MANA, 1, Set.of("dagger", "staff", "wand", "sword", "held"),
            new int[]{16, 17, 19, 23, 21}, new int[]{0, 0, 1, 3, 2}, "Ranged damage (curses)",
            "A worker of Rituals and Spells who serves no patron. A Hedge-Witch knows the old rites of the hedgerow (poppets, "
                    + "candles, knotted thread, graveyard dirt) and the words that make flesh believe it is rotting. Their curses rot and wither."),
    HERALD("herald", "Herald", 0xFF68B8F0, Resource.MANA, 1, Set.of("dagger", "staff", "wand", "sword", "held"),
            new int[]{16, 17, 18, 24, 20}, new int[]{0, 0, 1, 3, 1}, "Ranged damage (Spells)",
            "A speaker of Spells: words said so convincingly that the world obeys. \"This air is fire.\" \"You are "
                    + "standing still.\" Heralds need no patron, only a voice and a mind sharp enough to make the lie true."),
    WHEELWRIGHT("wheelwright", "Wheelwright", 0xFF70D080, Resource.MANA, 2, Set.of("staff", "mace", "dagger", "fist", "axe", "held", "shield", "flail", "sling"),
            new int[]{17, 18, 20, 21, 23}, new int[]{1, 1, 1, 2, 2}, "Healer or nature damage",
            "An herbalist-priest in the Wheel's tradition, who brews draughts and listens to the spirits of root "
                    + "and stone. A Wheelwright can mend a wound or bind a foe in bramble, depending on what the day needs."),

    MISSIONARY("missionary", "Missionary", 0xFFF4E4A0, Resource.MANA, 2, Set.of("staff", "mace", "fist", "dagger", "polearm", "held", "flail", "sling"),
            new int[]{18, 21, 19, 20, 21}, new int[]{1, 2, 1, 1, 2}, "Support and evasion",
            "\"How beautiful upon the mountains are the feet of him that bringeth good tidings.\" A Missionary "
                    + "carries the Word over every ridge in Corinthio on foot, praying strength into friends and speaking "
                    + "plain Spells (\"Fear not.\" \"Be thou whole.\"). They fight the way they travel. A Missionary reaches "
                    + "a friend before the blow lands and is out of reach before the enemy can turn."),
    HOSPITALLER("hospitaller", "Hospitaller", 0xFFE04848, Resource.MANA, 3, Set.of("sword", "mace", "axe", "polearm", "shield", "held", "halberd", "flail"),
            new int[]{21, 16, 21, 19, 20}, new int[]{2, 0, 2, 1, 1}, "Healer or tank",
            "A brother or sister of the Hospital of St. John, sworn at Jerusalem in the year of the First Crusade "
                    + "to serve \"our lords the sick.\" Hospitallers wear mail under a black mantle with the white "
                    + "eight-pointed cross. They heal with one hand and hold the gate with the other."),
    HUSCARL("huscarl", "Huscarl", 0xFFB08A5A, Resource.RAGE, 3, Set.of("axe", "sword", "mace", "polearm", "shield", "dagger", "thrown", "halberd", "flail"),
            new int[]{23, 17, 22, 15, 17}, new int[]{3, 1, 2, 0, 1}, "Melee damage",
            "A household warrior of the old English kings, oath-bound to the ring-giver's hall. Huscarls swing the "
                    + "great Dane-axe two-handed, and they do not leave the field while their lord lies on it. Fury fills "
                    + "them as they fight."),
    LONGHUNTER("longhunter", "Longhunter", 0xFF8CA050, Resource.MANA, 2, Set.of("gun", "bow", "crossbow", "thrown", "axe", "dagger", "sword", "polearm", "halberd", "sling"),
            new int[]{17, 23, 20, 17, 18}, new int[]{1, 3, 1, 0, 1}, "Ranged damage",
            "Hunters who cross the mountain for a whole season with a long rifle and a sack of lead. A good one "
                    + "can bark a squirrel off a limb at a hundred yards, and knows when to lie still and play possum."),
    MOONSHINER("moonshiner", "Moonshiner", 0xFFC8D8E0, Resource.ENERGY, 2, Set.of("thrown", "gun", "dagger", "mace", "fist", "axe", "flail", "sling"),
            new int[]{18, 22, 20, 18, 17}, new int[]{1, 3, 1, 0, 1}, "Ranged and melee damage",
            "Keepers of copper stills hidden deep in the hollows. A Moonshiner's jars of white lightning catch "
                    + "fire where they land. When the revenuers finally come up the creek, they find a cold fire and nobody "
                    + "home."),
    COLLIER("collier", "Collier", 0xFF6A6A78, Resource.RAGE, 3, Set.of("axe", "mace", "polearm", "shield", "thrown", "gun", "halberd", "flail"),
            new int[]{22, 16, 23, 15, 17}, new int[]{2, 0, 3, 0, 1}, "Tank",
            "Coal-diggers of the deep seams, who know the mountain from the inside. Colliers swing a pick and set "
                    + "black-powder charges that bring the roof down on whatever follows them. Every blow they take feeds "
                    + "their Fury."),
    FIDDLER("fiddler", "Fiddler", 0xFFD89050, Resource.MANA, 2, Set.of("dagger", "sword", "mace", "staff", "wand", "held", "sling"),
            new int[]{16, 19, 18, 21, 22}, new int[]{0, 1, 1, 2, 2}, "Ranged damage and party songs",
            "The old tunes came over the water with the Ulster Scots and found the mountains waiting. A Fiddler's "
                    + "reels quicken a whole party, and a hard enough breakdown can put an enemy on the ground."),
    WYRD_READER("wyrd_reader", "Wyrd-Reader", 0xFF8090C8, Resource.MANA, 1, Set.of("staff", "wand", "dagger", "held"),
            new int[]{15, 17, 19, 22, 23}, new int[]{0, 0, 1, 2, 3}, "Healer (shields and foresight)",
            "Readers of the runes and of wyrd, the old English word for what must come. A Wyrd-Reader sees the "
                    + "blow before it falls and puts a ward in its way. Against enemies they read out a doom, and it tends "
                    + "to come true."),
    ANCHORITE("anchorite", "Anchorite", 0xFFE8E8F8, Resource.MANA, 1, Set.of("staff", "wand", "dagger", "mace", "held"),
            new int[]{15, 16, 19, 23, 22}, new int[]{0, 0, 1, 3, 2}, "Ranged damage (holy and shadow)",
            "Hermits walled into a cell beside the church, as St. Cuthbert lived on his island and the Desert Fathers in "
                    + "their caves. Years of prayer in the dark have given Anchorites visions: blinding light for their "
                    + "enemies, and lamentation that eats them from within."),
    REIVER("reiver", "Reiver", 0xFF6080B0, Resource.RAGE, 2, Set.of("polearm", "sword", "axe", "dagger", "crossbow", "bow", "thrown", "shield", "halberd", "sling"),
            new int[]{21, 21, 20, 15, 16}, new int[]{2, 2, 1, 0, 1}, "Melee damage (hit and run)",
            "Border raiders in steel bonnets and plated jacks, who rode by moonlight and gave the world the word "
                    + "\"blackmail.\" Their grandchildren crossed the sea and settled the Appalachian hollows. Reivers hit "
                    + "with the lance and are gone before the hot trod finds them.");

    public enum Resource {
        MANA("Mana", 0xFF2F6FE0), RAGE("Fury", 0xFFD03030), ENERGY("Energy", 0xFFE8D040), FAITH("Faith", 0xFFF0C850);
        public final String displayName; public final int color;
        Resource(String n, int c) { displayName = n; color = c; }
    }

    public final String id, displayName, blurb, role;
    public final int color;
    public final Resource resource;
    /** 1 cloth, 2 leather, 3 mail, 4 plate. */
    public final int armorTier;
    public final Set<String> weapons;
    public final int[] baseStats, statsPerLevel;

    Calling(String id, String name, int color, Resource r, int armorTier, Set<String> weapons, int[] base, int[] per, String role, String blurb) {
        this.id = id; this.displayName = name; this.color = color; this.resource = r; this.armorTier = armorTier;
        this.weapons = weapons; this.baseStats = base; this.statsPerLevel = per; this.role = role; this.blurb = blurb;
    }

    public static Calling byId(String s) {
        for (Calling c : values()) if (c.id.equals(s)) return c;
        return null;
    }

    /** Heaviest armour at a level: Templars and Hospitallers wear mail until 40, then plate; Wheelwrights, Longhunters and Reivers leather until 40, then mail. */
    public int armorTierAt(int level) {
        if (this == TEMPLAR || this == HOSPITALLER) return level >= 40 ? 4 : 3;
        if (this == WHEELWRIGHT || this == LONGHUNTER || this == REIVER) return level >= 40 ? 3 : 2;
        return armorTier;
    }

    /** Can this calling parry (front-line melee) ? */
    public boolean parries() {
        return this == TEMPLAR || this == FOOTPAD || this == HOSPITALLER || this == HUSCARL || this == COLLIER || this == REIVER || this == MISSIONARY;
    }

    /** The front-line callings whose threat counts half again. */
    public boolean tank() { return this == TEMPLAR || this == COLLIER || this == HOSPITALLER; }

    /** Fury from blows taken (Fury callings), as a multiple of the damage. */
    public double furyFromHits() {
        return switch (this) { case HUSCARL -> 3; case TEMPLAR -> 1.5; case COLLIER -> 4; case REIVER -> 1.5; default -> 0; };
    }

    /** Melee attack power from strength and agility. */
    public int attackPower(int str, int agi) {
        return switch (this) {
            case TEMPLAR, HUSCARL, COLLIER, HOSPITALLER -> str * 2;
            case FOOTPAD, MISSIONARY, REIVER, MOONSHINER, LONGHUNTER -> str + agi;
            default -> str;
        };
    }

    /** Ranged attack power from agility. */
    public int rangedAttackPower(int agi) {
        return switch (this) {
            case LONGHUNTER -> agi * 2;
            case TEMPLAR, FOOTPAD, HUSCARL, REIVER, MOONSHINER, COLLIER -> agi;
            default -> 0;
        };
    }

    /** Conviction: how committed one is to their ideals and their faith. It feeds patron magic and the Templar's Faith.
     *  The sworn and the devout grow in it fastest. */
    public int baseConviction() { return this == TEMPLAR ? 22 : 15; }

    public int convictionPerLevel() {
        return switch (this) {
            case TEMPLAR -> 3;
            case HOSPITALLER, MISSIONARY, ANCHORITE, WHEELWRIGHT -> 2;
            default -> 1;
        };
    }

    /** The stat this calling gains fastest (strength 0 ... spirit 4): a favoured race adds to it. */
    public int mainStat() {
        int best = 0;
        for (int i = 1; i < 5; i++) if (statsPerLevel[i] > statsPerLevel[best]) best = i;
        return best;
    }

    /** How much each stat (str, agi, sta, int, spi) is worth to this calling, for picking quest rewards. */
    public double[] statWeights() {
        return switch (this) {
            case TEMPLAR, HUSCARL -> new double[]{1, .5, .8, 0, .1};
            case COLLIER -> new double[]{.8, .3, 1, 0, .1};
            case FOOTPAD, REIVER -> new double[]{.5, 1, .6, 0, .1};
            case LONGHUNTER, MOONSHINER -> new double[]{.2, 1, .6, .2, .1};
            case MISSIONARY -> new double[]{.3, .8, .6, .8, .8};
            case HOSPITALLER -> new double[]{.7, .1, .8, .8, .5};
            case WHEELWRIGHT -> new double[]{.1, .1, .6, 1, .9};
            default -> new double[]{0, 0, .5, 1, .6};
        };
    }

    public String armorName() {
        String now = switch (armorTier) { case 4 -> "Plate"; case 3 -> "Mail"; case 2 -> "Leather"; default -> "Cloth"; };
        int later = armorTierAt(60);
        return later > armorTier ? now + ", " + (later == 4 ? "plate" : "mail") + " from level 40" : now;
    }

    public static int armorTier(String type) {
        return switch (type == null ? "" : type) {
            case "cloth" -> 1; case "leather" -> 2; case "mail" -> 3; case "plate" -> 4; default -> 0;
        };
    }
}
