package dev.saintsandsins.client;

import dev.saintsandsins.rpg.AbilityDef;
import dev.saintsandsins.rpg.Calling;
import dev.saintsandsins.rpg.EquipSlot;
import dev.saintsandsins.rpg.ItemDef;
import dev.saintsandsins.rpg.Money;
import dev.saintsandsins.rpg.RpgContent;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;

/** Shared drawing: stone-and-gold frames, bars, item slots and the dark tooltips. */
public final class Ui {
    private Ui() {}

    public static final int GOLD = 0xFFC9A33A, GOLD_DARK = 0xFF5A4418, PANEL = 0xEE14100A, SLOT = 0xFF221A10;

    public static void panel(DrawContext ctx, int x, int y, int w, int h) {
        ctx.fill(x, y, x + w, y + h, PANEL);
        ctx.drawBorder(x, y, w, h, GOLD);
        ctx.drawBorder(x + 1, y + 1, w - 2, h - 2, GOLD_DARK);
    }

    public static void titleBar(DrawContext ctx, TextRenderer tr, int x, int y, int w, String title, int color) {
        ctx.fill(x + 2, y + 2, x + w - 2, y + 15, 0xFF2A1C0C);
        ctx.drawText(tr, title, x + (w - tr.getWidth(title)) / 2, y + 5, color, true);
    }

    /** A status bar with a centred "value / max" label. */
    public static void bar(DrawContext ctx, TextRenderer tr, int x, int y, int w, int h, double v, double max, int color, String label) {
        ctx.fill(x - 1, y - 1, x + w + 1, y + h + 1, 0xFF000000);
        ctx.fill(x, y, x + w, y + h, 0xFF1A1410);
        double r = max > 0 ? Math.max(0, Math.min(1, v / max)) : 0;
        int fw = (int) Math.round(w * r);
        ctx.fill(x, y, x + fw, y + h, color);
        ctx.fill(x, y, x + fw, y + Math.max(1, h / 3), (color & 0x00FFFFFF) | 0x50000000 | 0x40404040);   // a little shine
        if (label != null && h >= 6) small(ctx, tr, label, x + w / 2f, y + (h - 6) / 2f + 0.5f, 0xFFFFFFFF, true);
    }

    /** Text at 2/3 size; centred if asked. */
    public static void small(DrawContext ctx, TextRenderer tr, String s, float x, float y, int color, boolean center) {
        ctx.getMatrices().push();
        ctx.getMatrices().translate(x, y, 200);
        ctx.getMatrices().scale(0.67f, 0.67f, 1);
        ctx.drawText(tr, s, center ? -tr.getWidth(s) / 2 : 0, 0, color, true);
        ctx.getMatrices().pop();
    }

    /** An empty bag/paper-doll slot. */
    public static void slot(DrawContext ctx, int x, int y, int size, int border) {
        ctx.fill(x, y, x + size, y + size, SLOT);
        ctx.drawBorder(x, y, size, size, border);
    }

    /** An item in a slot, its border coloured by quality, with its count. */
    public static void item(DrawContext ctx, TextRenderer tr, ItemStack s, int x, int y, int size) {
        ItemDef d = RpgClient.def(s);
        int border = d != null ? d.quality().color : 0xFF3A3020;
        if (d != null && d.quality().ordinal() <= 1) border = 0xFF3A3020;
        slot(ctx, x, y, size, border);
        if (s.isEmpty()) return;
        int o = (size - 16) / 2;
        ctx.drawItemWithoutEntity(s, x + o, y + o);
        if (s.getCount() > 1) {
            String n = Integer.toString(s.getCount());
            ctx.getMatrices().push();
            ctx.getMatrices().translate(0, 0, 250);
            ctx.drawText(tr, n, x + size - 1 - tr.getWidth(n), y + size - 8, 0xFFFFFFFF, true);
            ctx.getMatrices().pop();
        }
    }

    // ------------------------------------------------------------------ tooltips

    public record Row(Text left, Text right) {}

    /** An item stack sent as SNBT text by the server's windows (bank, mail, auctions, buyback). */
    public static ItemStack decode(String snbt) {
        if (snbt == null || snbt.isEmpty()) return ItemStack.EMPTY;
        MinecraftClient c = MinecraftClient.getInstance();
        if (c.world == null) return ItemStack.EMPTY;
        try { return ItemStack.fromNbt(c.world.getRegistryManager(), net.minecraft.nbt.StringNbtReader.parse(snbt)).orElse(ItemStack.EMPTY); }
        catch (Exception e) { return ItemStack.EMPTY; }
    }

    public static List<Row> itemRows(ItemStack s) {
        List<Row> rows = new ArrayList<>();
        ItemDef d = RpgClient.def(s);
        if (d != null) {
            TextRenderer tr = MinecraftClient.getInstance().textRenderer;
            int max = d.maxDurability();
            for (ItemDef.Line l : d.tooltip(RpgClient.level(), RpgContent.soulbound(s), RpgClient.calling(), s.getCount())) {
                String lt = l.left().getString();
                if (max > 0 && (lt.startsWith("Sell Price") || lt.equals("No sell price") || lt.startsWith("Requires Level"))) {
                    Integer cur = s.get(RpgContent.DURABILITY);
                    int v = cur == null ? max : cur;
                    rows.add(new Row(Text.literal("Durability " + v + " / " + max).withColor(v <= 0 ? 0xFF2020 : 0xFFFFFF), null));
                    max = 0;
                }
                if (l.right() == null && tr.getWidth(l.left()) > 220) {   // long "Use:" and flavour lines wrap, keeping their colour
                    int color = l.left().getStyle().getColor() != null ? l.left().getStyle().getColor().getRgb() : 0xFFFFFF;
                    for (var part : tr.wrapLines(l.left(), 220)) rows.add(new Row(Text.literal(toStr(part)).withColor(color), null));
                } else rows.add(new Row(l.left(), l.right()));
            }
            return rows;
        }
        MinecraftClient c = MinecraftClient.getInstance();
        for (Text t : Screen.getTooltipFromItem(c, s)) rows.add(new Row(t, null));
        return rows;
    }

    public static List<Row> abilityRows(AbilityDef a) {
        List<Row> rows = new ArrayList<>();
        Calling c = RpgClient.calling();
        int rank = dev.saintsandsins.rpg.Talents.rank(RpgClient.trained(), RpgClient.level(), a);
        rows.add(new Row(Text.literal(a.name()).withColor(0xFFFFFF), Text.literal("Rank " + rank).withColor(0x9D9D9D)));
        String cost = a.costText(c);
        String range = a.range() > 0 ? (a.melee() ? "Melee range" : Math.round(a.range()) + " yd range") : "";
        if (!cost.isEmpty() || !range.isEmpty()) rows.add(new Row(Text.literal(cost).withColor(0xFFFFFF), range.isEmpty() ? null : Text.literal(range).withColor(0xFFFFFF)));
        String cast = a.cast() > 0 ? String.format("%.1f sec cast", a.cast()) : "Instant";
        String cd = a.cooldown() > 0 ? (a.cooldown() >= 60 ? Math.round(a.cooldown() / 60) + " min cooldown" : Math.round(a.cooldown()) + " sec cooldown") : "";
        rows.add(new Row(Text.literal(cast).withColor(0xFFFFFF), cd.isEmpty() ? null : Text.literal(cd).withColor(0xFFFFFF)));
        for (var line : MinecraftClient.getInstance().textRenderer.wrapLines(Text.literal(a.desc()), 200))
            rows.add(new Row(Text.literal(toStr(line)).withColor(0xFFD100), null));
        if (a.patron() && a.json().toString().contains("\"coef\"")) rows.add(new Row(Text.literal("Patron magic: grows with your Conviction.").withColor(0xF0C850), null));
        if (rank > 1) rows.add(new Row(Text.literal(String.format("Base effect x%.1f at this rank.", a.rankMultAt(rank))).withColor(0x1EFF00), null));
        if (a.level() <= RpgClient.level() && !dev.saintsandsins.rpg.Talents.trained(RpgClient.trained(), a)) rows.add(new Row(Text.literal("Not yet trained: visit a trainer of your calling.").withColor(0xFF2020), null));
        else if (rank < a.rank(RpgClient.level())) rows.add(new Row(Text.literal("Rank " + (rank + 1) + " is ready to train.").withColor(0xFFD100), null));
        if (a.level() > RpgClient.level()) rows.add(new Row(Text.literal("Requires Level " + a.level()).withColor(0xFF2020), null));
        return rows;
    }

    static String toStr(net.minecraft.text.OrderedText t) {
        StringBuilder b = new StringBuilder();
        t.accept((i, style, cp) -> { b.appendCodePoint(cp); return true; });
        return b.toString();
    }

    /** Draws a tooltip near the mouse; returns its width. {@code header} is a grey first line ("Currently Equipped"). */
    public static int tooltip(DrawContext ctx, TextRenderer tr, List<Row> rows, int mx, int my, String header, boolean leftOf, int anchorX) {
        if (rows.isEmpty()) return 0;
        int w = header != null ? tr.getWidth(header) : 0;
        for (Row r : rows) w = Math.max(w, tr.getWidth(r.left()) + (r.right() != null ? tr.getWidth(r.right()) + 16 : 0));
        int h = rows.size() * 10 + (header != null ? 10 : 0) + 6;
        int sw = ctx.getScaledWindowWidth(), sh = ctx.getScaledWindowHeight();
        int x = leftOf ? anchorX - w - 12 : mx + 12, y = my - 12;
        if (leftOf && x < 2 && anchorX < mx) x = mx + 12;   // no room left of the item tooltip: go right of the cursor instead
        else if (x + w + 8 > sw) x = mx - w - 16;
        if (x < 2) x = 2;
        if (y + h > sh - 2) y = sh - h - 2;
        if (y < 2) y = 2;
        ctx.getMatrices().push();
        ctx.getMatrices().translate(0, 0, 400);
        ctx.fill(x - 3, y - 3, x + w + 4, y + h - 2, 0xF2080A14);
        ctx.drawBorder(x - 3, y - 3, w + 7, h + 1, 0xFF7A7A8A);
        int ty = y;
        if (header != null) { ctx.drawText(tr, header, x, ty, 0xFF9D9D9D, true); ty += 10; }
        for (Row r : rows) {
            ctx.drawText(tr, r.left(), x, ty, 0xFFFFFFFF, true);
            if (r.right() != null) ctx.drawText(tr, r.right(), x + w - tr.getWidth(r.right()), ty, 0xFFFFFFFF, true);
            ty += 10;
        }
        ctx.getMatrices().pop();
        return w + 8;
    }

    /** An item tooltip, plus the equipped item it would replace (to compare). */
    public static void itemTooltip(DrawContext ctx, TextRenderer tr, ItemStack s, int mx, int my, boolean compare) {
        int w = tooltip(ctx, tr, itemRows(s), mx, my, null, false, 0);
        ItemDef d = RpgClient.def(s);
        if (!compare || d == null || !d.equippable()) return;
        for (EquipSlot slot : d.slots()) {
            ItemStack eq = RpgClient.gear(slot);
            if (eq.isEmpty() || RpgClient.def(eq) == null) continue;
            int x = mx + 12;
            if (x + w + 8 > ctx.getScaledWindowWidth()) x = mx - w - 16;
            tooltip(ctx, tr, itemRows(eq), mx, my, "Currently Equipped", true, x - 3);
            break;
        }
    }

    public static void money(DrawContext ctx, TextRenderer tr, long copper, int rightX, int y) {
        Text t = Money.text(copper);
        ctx.drawText(tr, t, rightX - tr.getWidth(t), y, 0xFFFFFFFF, true);
    }
}
