package dev.saintsandsins.client;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.OrderedText;
import net.minecraft.text.StringVisitable;
import net.minecraft.text.Text;

import java.util.List;

/** A dark parchment panel with a gold border, shared by all of the mod's windows. */
abstract class CorinthioScreen extends Screen {
    protected int px, py, pw, ph;

    protected CorinthioScreen(String title, int w, int h) {
        super(Text.literal(title));
        pw = w; ph = h;
    }

    @Override
    protected void init() {
        pw = Math.min(pw, width - 8);
        ph = Math.min(ph, height - 8);
        px = (width - pw) / 2;
        py = (height - ph) / 2;
    }

    @Override
    public void renderBackground(DrawContext ctx, int mouseX, int mouseY, float delta) {
        super.renderBackground(ctx, mouseX, mouseY, delta);
        ctx.fill(px, py, px + pw, py + ph, 0xF0181008);
        ctx.fill(px + 2, py + 2, px + pw - 2, py + 18, 0xFF2A1C0C);
        ctx.drawBorder(px, py, pw, ph, Hud.GOLD);
        ctx.drawBorder(px + 1, py + 1, pw - 2, ph - 2, 0xFF5A4418);
    }

    protected void header(DrawContext ctx, String s, int color) {
        ctx.drawText(textRenderer, s, px + (pw - textRenderer.getWidth(s)) / 2, py + 6, color, true);
    }

    /** Draws wrapped text and returns the y below it. */
    protected int wrapped(DrawContext ctx, String s, int x, int y, int w, int color) {
        for (OrderedText line : lines(s, w)) { ctx.drawText(textRenderer, line, x, y, color, false); y += 10; }
        return y;
    }

    protected List<OrderedText> lines(String s, int w) {
        return textRenderer.wrapLines(StringVisitable.plain(s), w);
    }

    private static final String[] STAT = {"Strength", "Agility", "Stamina", "Intellect", "Spirit"};

    /** A calling's page: role, story, armour and weapons, the races that favour it and its first abilities. Returns the y below. */
    protected int callingInfo(DrawContext ctx, dev.saintsandsins.rpg.Calling c, int x, int y, int w) {
        ctx.drawText(textRenderer, c.displayName, x, y, c.color, true);
        y = wrapped(ctx, c.role, x, y + 12, w, 0xFFB0A080) + 3;
        y = wrapped(ctx, c.blurb, x, y, w, 0xFFE0D8C0) + 4;
        y = wrapped(ctx, "Resource: " + c.resource.displayName + "    Armor: " + c.armorName(), x, y, w, c.resource.color) + 2;
        java.util.List<String> ws = new java.util.ArrayList<>();
        for (String k : new String[]{"sword", "axe", "mace", "flail", "polearm", "halberd", "staff", "dagger", "fist", "wand", "shield", "held", "bow", "crossbow", "gun", "sling", "thrown"})
            if (c.weapons.contains(k)) ws.add(switch (k) {
                case "held" -> "off-hand relics"; case "fist" -> "fist weapons"; case "thrown" -> "thrown weapons"; case "gun" -> "guns";
                case "shield" -> "shields"; case "staff" -> "staves"; default -> k + "s"; });
        y = wrapped(ctx, "Weapons: " + String.join(", ", ws), x, y, w, 0xFFC8C0A8) + 2;
        java.util.List<String> fav = new java.util.ArrayList<>();
        for (dev.saintsandsins.rpg.Race r : dev.saintsandsins.rpg.Race.values()) if (r.favours(c)) fav.add(r.displayName);
        y = wrapped(ctx, "Favoured by: " + String.join(", ", fav) + " (+" + dev.saintsandsins.rpg.Race.FAVOURED_BONUS + " " + STAT[c.mainStat()] + ")", x, y, w, 0xFF80E080) + 2;
        StringBuilder first = new StringBuilder();
        for (dev.saintsandsins.rpg.AbilityDef a : RpgClient.abilities.values())
            if (a.calling().equals(c.id) && a.level() <= 2) first.append(first.length() > 0 ? ", " : "").append(a.name());
        if (first.length() > 0) y = wrapped(ctx, "Starts with: " + first, x, y, w, 0xFFB0A080);
        return y;
    }

    /** A race's page: story, stats, resistance, racial power and favoured callings. Returns the y below. */
    protected int raceInfo(DrawContext ctx, dev.saintsandsins.rpg.Race race, dev.saintsandsins.rpg.Calling yours, int x, int y, int w) {
        ctx.drawText(textRenderer, race.displayName, x, y, 0xFFFFE680, true);
        y = wrapped(ctx, race.blurb, x, y + 14, w, 0xFFE0D8C0) + 4;
        StringBuilder sb = new StringBuilder();
        String[] st = {"Str", "Agi", "Sta", "Int", "Spi"};
        for (int i = 0; i < 5; i++) if (race.stats[i] != 0) sb.append(race.stats[i] > 0 ? "+" : "").append(race.stats[i]).append(' ').append(st[i]).append("  ");
        if (sb.length() > 0) y = wrapped(ctx, sb.toString().trim(), x, y, w, 0xFF80E080) + 2;
        String res = race.resist.equals("all_res") ? "+4 to all resistances" : "+10 " + race.resist.replace("_res", "") + " resistance";
        y = wrapped(ctx, res + (race.scale != 1f ? (race.scale > 1 ? "    Tall" : "    Small") : ""), x, y, w, 0xFF80C0E0) + 2;
        for (dev.saintsandsins.rpg.AbilityDef a : RpgClient.abilities.values())
            if (a.calling().equals("race:" + race.id)) y = wrapped(ctx, a.name() + ": " + a.desc().replace("Racial. ", ""), x, y, w, 0xFFFFD200) + 2;
        java.util.List<String> fav = new java.util.ArrayList<>();
        for (dev.saintsandsins.rpg.Calling c : race.favoured) fav.add(c.displayName);
        y = wrapped(ctx, "Favoured callings: " + String.join(", ", fav), x, y, w, 0xFFC8C0A8) + 2;
        if (yours != null) y = race.favours(yours)
                ? wrapped(ctx, "Favours your calling: +" + dev.saintsandsins.rpg.Race.FAVOURED_BONUS + " " + STAT[yours.mainStat()] + ".", x, y, w, 0xFF60FF60)
                : wrapped(ctx, "Does not favour your calling (no bonus, but nothing lost).", x, y, w, 0xFF909090);
        return y;
    }

    @Override
    public boolean shouldPause() { return false; }
}
