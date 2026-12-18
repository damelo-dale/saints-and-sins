package dev.saintsandsins.rpg;

import net.minecraft.text.MutableText;
import net.minecraft.text.Text;

/** Coin: 100 copper to the silver, 100 silver to the crown (gold). */
public final class Money {
    private Money() {}

    public static final int GOLD = 0xFFD700, SILVER = 0xC7C7CF, COPPER = 0xEDA55F;

    public static MutableText text(long copper) {
        long g = copper / 10000, s = copper / 100 % 100, c = copper % 100;
        MutableText t = Text.empty();
        if (g > 0) t.append(Text.literal(g + "g ").withColor(GOLD));
        if (s > 0 || g > 0) t.append(Text.literal(s + "s ").withColor(SILVER));
        t.append(Text.literal(c + "c").withColor(COPPER));
        return t;
    }

    public static String plain(long copper) {
        long g = copper / 10000, s = copper / 100 % 100, c = copper % 100;
        return (g > 0 ? g + " gold, " : "") + (s > 0 || g > 0 ? s + " silver, " : "") + c + " copper";
    }
}
