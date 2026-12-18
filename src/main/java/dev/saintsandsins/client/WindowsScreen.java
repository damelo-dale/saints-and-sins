package dev.saintsandsins.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.saintsandsins.Faction;
import dev.saintsandsins.rpg.AbilityDef;
import dev.saintsandsins.rpg.Bags;
import dev.saintsandsins.rpg.Calling;
import dev.saintsandsins.rpg.EquipSlot;
import dev.saintsandsins.rpg.ItemDef;
import dev.saintsandsins.rpg.Talents;
import java.util.Map;
import dev.saintsandsins.rpg.Money;
import dev.saintsandsins.rpg.Quality;
import dev.saintsandsins.rpg.RpgContent;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

/**
 * The game's windows, any of which can be open together over the live world: Character (paper doll and stats),
 * Bags, Spellbook and a merchant. Items and abilities are moved by clicking to pick up and clicking to put down;
 * right-click equips, uses or (at a merchant) sells. Clicking the action bar while holding something puts it there.
 */
public final class WindowsScreen extends Screen {
    public enum Panel { CHARACTER, BAGS, SPELLBOOK, VENDOR, TALENTS }

    private final EnumSet<Panel> open = EnumSet.noneOf(Panel.class);
    private JsonObject vendor;
    private int bookPage, vendorPage;
    private boolean buybackTab;

    /** What is on the cursor. */
    private sealed interface Held permits FromBag, FromBagSlot, FromGear, FromBook, FromBar {}
    private record FromBag(int slot) implements Held {}
    private record FromBagSlot(int bag) implements Held {}
    private record FromGear(EquipSlot slot) implements Held {}
    private record FromBook(String ability) implements Held {}
    private record FromBar(String entry) implements Held {}
    private Held held;
    private int confirmDestroy = -1;

    private WindowsScreen() { super(Text.literal("Corinthio")); }

    /** Left-side panels in the order they were opened. */
    private final java.util.ArrayList<Panel> leftOrder = new java.util.ArrayList<>();

    private static int panelWidth(Panel p) { return switch (p) { case CHARACTER -> 300; case SPELLBOOK -> 262; case VENDOR -> 262; case TALENTS -> 184; default -> 0; }; }

    /** Opens a panel; like the MMO, left-side panels that no longer fit beside it are closed, oldest first. */
    private void openPanel(Panel p) {
        open.add(p);
        if (p == Panel.BAGS) return;
        leftOrder.remove(p);
        leftOrder.add(p);
        int avail = width - (7 * STEP + 9) - 16;
        while (leftOrder.size() > 1 && leftOrder.stream().mapToInt(WindowsScreen::panelWidth).sum() + 4 * leftOrder.size() > avail) {
            Panel old = leftOrder.remove(0);
            open.remove(old);
            if (old == Panel.VENDOR && vendor != null) { ClientState.send("vendor_close", "", "", -1); vendor = null; }
        }
    }

    private void closePanel(Panel p) { open.remove(p); leftOrder.remove(p); }

    @Override
    protected void init() {
        super.init();
        for (Panel p : new java.util.ArrayList<>(leftOrder)) openPanel(p);   // re-fit after a resize
    }

    public static void toggle(Panel p) {
        MinecraftClient c = MinecraftClient.getInstance();
        if (c.currentScreen instanceof WindowsScreen w) {
            if (w.open.contains(p)) w.closePanel(p); else w.openPanel(p);
            if (w.open.isEmpty()) w.close();
        } else if (c.currentScreen == null) {
            WindowsScreen w = new WindowsScreen();
            w.width = c.getWindow().getScaledWidth();
            w.openPanel(p);
            c.setScreen(w);
        }
    }

    static void openVendor(JsonObject o) {
        MinecraftClient c = MinecraftClient.getInstance();
        WindowsScreen w = c.currentScreen instanceof WindowsScreen ws ? ws : new WindowsScreen();
        if (w.vendor == null || w.vendor.get("entity").getAsInt() != o.get("entity").getAsInt()) { w.vendorPage = 0; w.buybackTab = false; }
        w.vendor = o;
        w.width = c.getWindow().getScaledWidth();
        w.openPanel(Panel.VENDOR);
        w.openPanel(Panel.BAGS);
        if (c.currentScreen != w) c.setScreen(w);
    }

    @Override public boolean shouldPause() { return false; }

    /** You can keep walking with windows open. */
    @Override
    public void tick() {
        MinecraftClient c = MinecraftClient.getInstance();
        long h = c.getWindow().getHandle();
        for (var kb : new net.minecraft.client.option.KeyBinding[]{c.options.forwardKey, c.options.backKey, c.options.leftKey, c.options.rightKey,
                c.options.jumpKey, ClientMod.strafeLeft, ClientMod.strafeRight}) {
            var k = net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper.getBoundKeyOf(kb);
            kb.setPressed(k.getCategory() == net.minecraft.client.util.InputUtil.Type.KEYSYM && k.getCode() > 0
                    && net.minecraft.client.util.InputUtil.isKeyPressed(h, k.getCode()));
        }
    }

    @Override
    public void removed() {
        MinecraftClient c = MinecraftClient.getInstance();
        net.minecraft.client.option.KeyBinding.unpressAll();
        super.removed();
    }
    @Override public void renderBackground(DrawContext ctx, int mx, int my, float d) {}

    @Override
    public void close() {
        if (vendor != null) ClientState.send("vendor_close", "", "", -1);
        super.close();
    }

    // ------------------------------------------------------------------ layout

    private static final int S = 18, STEP = 19;
    private int cx, cy, cw = 300, ch = 186;      // character
    private int bx, by, bw = COLS * STEP + 9, bh = 18 + 3 * STEP + 18;   // bags
    private int sx, sy, sw = 262, sh = 18 + 4 * 26 + 22;   // spellbook
    private int vx, vy, vw = 262, vh = 18 + 5 * 24 + 22;   // vendor
    private int tx, ty, tw = 184, th = 20 + 7 * 24 + 30;   // talents
    private int talentTree;

    private void layout() {
        if (MinecraftClient.getInstance().player != null) bh = bagHeight(MinecraftClient.getInstance().player);
        bx = width - bw - 6;
        by = Math.max(4, Hud.barsTop(height) - 10 - bh - 4);
        int x = 6, y = 58;            // below the unit frames
        if (open.contains(Panel.VENDOR)) { vx = x; vy = y; x += vw + 4; }
        if (open.contains(Panel.CHARACTER)) {
            if (x + cw > bx && x > 6) { x = 6; y += vh + 4; }
            cx = x; cy = y; x += cw + 4;
        }
        if (open.contains(Panel.SPELLBOOK)) {
            if (x + sw > width - 4 && x > 6) { x = 6; y = Math.max(y + (open.contains(Panel.CHARACTER) ? ch : vh) + 4, 6); }
            sx = x; sy = y; x += sw + 4;
        }
        if (open.contains(Panel.TALENTS)) {
            if (x + tw > bx && x > 6) { x = 6; y = Math.max(y + ch + 4, 6); }
            tx = x; ty = y;
        }
    }

    private static final EquipSlot[] LEFT = {EquipSlot.HEAD, EquipSlot.NECK, EquipSlot.SHOULDER, EquipSlot.BACK, EquipSlot.CHEST, EquipSlot.TABARD, EquipSlot.WRIST};
    private static final EquipSlot[] RIGHT = {EquipSlot.HANDS, EquipSlot.WAIST, EquipSlot.LEGS, EquipSlot.FEET, EquipSlot.FINGER1, EquipSlot.FINGER2, EquipSlot.TRINKET1, EquipSlot.TRINKET2};

    /** Empty-slot silhouettes, in EquipSlot order. */
    private static final String[] SLOT_ICONS = {"minecraft:leather_helmet", "minecraft:string", "minecraft:leather_horse_armor",
            "minecraft:brown_banner", "minecraft:leather_chestplate", "minecraft:white_banner", "minecraft:leather", "minecraft:rabbit_hide",
            "minecraft:lead", "minecraft:leather_leggings", "minecraft:leather_boots", "minecraft:gold_nugget", "minecraft:gold_nugget",
            "minecraft:amethyst_shard", "minecraft:amethyst_shard", "minecraft:wooden_sword", "minecraft:shield", "minecraft:bow"};

    private int[] gearPos(EquipSlot s) {
        for (int i = 0; i < LEFT.length; i++) if (LEFT[i] == s) return new int[]{cx + 6, cy + 20 + i * STEP};
        for (int i = 0; i < RIGHT.length; i++) if (RIGHT[i] == s) return new int[]{cx + 124, cy + 20 + i * STEP};
        if (s == EquipSlot.MAIN_HAND) return new int[]{cx + 45, cy + 20 + 8 * STEP};
        if (s == EquipSlot.RANGED) return new int[]{cx + 89, cy + 20 + 8 * STEP};
        return new int[]{cx + 67, cy + 20 + 8 * STEP};
    }

    // the bag window: a bar with the four bag slots, then the backpack and each bag, ten to a row
    private static final int COLS = 10;
    private int bagHeight(net.minecraft.entity.player.PlayerEntity p) {
        int h = 18 + STEP + 4;
        for (int b = 0; b <= Bags.SLOTS; b++) { int n = Bags.size(p, b); if (n > 0) h += (n + COLS - 1) / COLS * STEP + 3; }
        return h + 15;
    }
    private int[] bagBarPos(int b) { return new int[]{bx + 5 + (b - 1) * STEP, by + 18}; }
    /** Every bag cell: {bag position, x, y}. */
    private List<int[]> bagCells(net.minecraft.entity.player.PlayerEntity p) {
        List<int[]> l = new ArrayList<>();
        int y = by + 18 + STEP + 4;
        for (int b = 0; b <= Bags.SLOTS; b++) {
            int n = Bags.size(p, b);
            if (n == 0) continue;
            for (int i = 0; i < n; i++) l.add(new int[]{b * Bags.STRIDE + i, bx + 5 + (i % COLS) * STEP, y + (i / COLS) * STEP});
            y += (n + COLS - 1) / COLS * STEP + 3;
        }
        return l;
    }

    private List<AbilityDef> book() {
        List<AbilityDef> l = new ArrayList<>();
        Calling c = RpgClient.calling();
        for (AbilityDef a : RpgClient.abilities.values()) if (a.knownBy(c, RpgClient.race()) && dev.saintsandsins.rpg.Talents.granted(RpgClient.talents(), a)) l.add(a);
        l.sort((a, b) -> a.level() != b.level() ? Integer.compare(a.level(), b.level()) : a.name().compareTo(b.name()));
        return l;
    }

    private int[] bookPos(int k) { return new int[]{sx + 6 + (k % 2) * 128, sy + 20 + (k / 2) * 26}; }
    private int[] vendorPos(int k) { return new int[]{vx + 6 + (k % 2) * 128, vy + 20 + (k / 2) * 24}; }

    private static boolean in(double mx, double my, int x, int y, int w, int h) { return mx >= x && my >= y && mx < x + w && my < y + h; }

    // ------------------------------------------------------------------ drawing

    @Override
    public void render(DrawContext ctx, int mx, int my, float delta) {
        MinecraftClient c = MinecraftClient.getInstance();
        if (c.player == null) return;
        layout();
        super.render(ctx, mx, my, delta);
        Runnable tip = null;
        if (open.contains(Panel.VENDOR) && vendor != null) tip = or(tip, drawVendor(ctx, mx, my));
        if (open.contains(Panel.CHARACTER)) tip = or(tip, drawCharacter(ctx, c, mx, my));
        if (open.contains(Panel.SPELLBOOK)) tip = or(tip, drawBook(ctx, mx, my));
        if (open.contains(Panel.TALENTS)) tip = or(tip, drawTalents(ctx, mx, my));
        if (open.contains(Panel.BAGS)) tip = or(tip, drawBags(ctx, c, mx, my));
        int bar = Hud.barSlotAt(width, height, mx, my);
        if (tip == null && bar >= 0 && held == null) {
            String e = RpgClient.bar(bar);
            if (e.startsWith("a:") && RpgClient.abilities.containsKey(e.substring(2))) {
                AbilityDef a = RpgClient.abilities.get(e.substring(2));
                tip = () -> Ui.tooltip(ctx, textRenderer, Ui.abilityRows(a), mx, my - 40, null, false, 0);
            }
        }
        if (confirmDestroy >= 0) drawConfirm(ctx, c, mx, my);
        // the held thing follows the cursor
        ItemStack h = heldIcon(c);
        if (!h.isEmpty()) {
            ctx.getMatrices().push();
            ctx.getMatrices().translate(0, 0, 500);
            ctx.drawItemWithoutEntity(h, mx - 8, my - 8);
            ctx.getMatrices().pop();
        } else if (tip != null) tip.run();
    }

    private static Runnable or(Runnable a, Runnable b) { return a != null ? a : b; }

    private ItemStack heldIcon(MinecraftClient c) {
        if (held instanceof FromBag b) return Bags.get(c.player, b.slot());
        if (held instanceof FromBagSlot b) return Bags.bag(c.player, b.bag());
        if (held instanceof FromGear g) return RpgClient.gear(g.slot());
        if (held instanceof FromBook bk) return RpgClient.icon("a:" + bk.ability());
        if (held instanceof FromBar br) return RpgClient.icon(br.entry());
        return ItemStack.EMPTY;
    }

    private Runnable drawCharacter(DrawContext ctx, MinecraftClient c, int mx, int my) {
        Ui.panel(ctx, cx, cy, cw, ch);
        Calling cl = RpgClient.calling();
        String title = c.player.getName().getString() + "  -  Level " + RpgClient.level() + (cl != null ? " " + cl.displayName : "");
        Ui.titleBar(ctx, textRenderer, cx, cy, cw, title, cl != null ? cl.color : 0xFFFFD200);
        // the character between the two columns of slots
        ctx.fill(cx + 26, cy + 20, cx + 122, cy + 20 + 8 * STEP - 2, 0xFF0C0A08);
        InventoryScreen.drawEntity(ctx, cx + 26, cy + 20, cx + 122, cy + 20 + 8 * STEP - 2, 44, 0.0625f, cx + 74, cy + 60, c.player);   // faces you, as a paper doll
        Runnable tip = null;
        for (EquipSlot s : EquipSlot.values()) {
            int[] p = gearPos(s);
            ItemStack st = RpgClient.gear(s);
            if (held instanceof FromGear g && g.slot() == s) st = ItemStack.EMPTY;
            Ui.item(ctx, textRenderer, st, p[0], p[1], S);
            if (st.isEmpty()) {   // a faded silhouette of what goes there
                ctx.drawItemWithoutEntity(RpgClient.stackOf(SLOT_ICONS[s.ordinal()]), p[0] + 1, p[1] + 1);
                ctx.getMatrices().push(); ctx.getMatrices().translate(0, 0, 210);
                ctx.fill(p[0] + 1, p[1] + 1, p[0] + S - 1, p[1] + S - 1, 0xC0221A10);
                ctx.getMatrices().pop();
            }
            if (in(mx, my, p[0], p[1], S, S)) {
                ctx.fill(p[0] + 1, p[1] + 1, p[0] + S - 1, p[1] + S - 1, 0x40FFFFFF);
                ItemStack fs = st;
                tip = !fs.isEmpty() ? () -> Ui.itemTooltip(ctx, textRenderer, fs, mx, my, false)
                        : () -> Ui.tooltip(ctx, textRenderer, List.of(new Ui.Row(Text.literal(s.displayName), null)), mx, my, null, false, 0);
            }
        }
        // stats
        JsonObject st = RpgClient.stats();
        int x = cx + 148, y = cy + 22;
        Faction f = Faction.byId(ClientState.str(ClientState.sync, "faction"));
        if (f != null) { ctx.drawText(textRenderer, f.displayName, x, y, f.color, true); y += 12; }
        y = statHeader(ctx, "Attributes", x, y);
        String[][] attrs = {{"Strength", "str"}, {"Agility", "agi"}, {"Stamina", "sta"}, {"Intellect", "int"}, {"Spirit", "spi"}, {"Conviction", "conv"}, {"Armor", "armor"}};
        for (String[] a : attrs) y = statRow(ctx, a[0], num(st, a[1]), x, y);
        y += 3;
        // one category at a time, like the classic character sheet; click the header to switch
        if (statCat < 0) statCat = cl != null && cl.resource == Calling.Resource.MANA ? 2 : 0;
        catY = y;
        y = statHeader(ctx, "< " + CATS[statCat] + " >", x, y);
        switch (statCat) {
            case 0 -> {
                y = statRow(ctx, "Damage", num(st, "dmin") + " - " + num(st, "dmax"), x, y);
                y = statRow(ctx, "Speed", num(st, "speed"), x, y);
                y = statRow(ctx, "Attack Power", num(st, "ap"), x, y);
                y = statRow(ctx, "Hit", "+" + num(st, "hit") + "%", x, y);
                y = statRow(ctx, "Crit Chance", num(st, "crit") + "%", x, y);
                statRow(ctx, ClientState.str(st, "skname"), num(st, "skill"), x, y);
            }
            case 1 -> {
                y = statRow(ctx, "Damage", st.has("rmin") ? num(st, "rmin") + " - " + num(st, "rmax") : "-", x, y);
                y = statRow(ctx, "Attack Power", num(st, "rap"), x, y);
                y = statRow(ctx, "Hit", "+" + num(st, "hit") + "%", x, y);
                y = statRow(ctx, "Crit Chance", num(st, "crit") + "%", x, y);
                statRow(ctx, "Skill", st.has("rskill") ? num(st, "rskill") : "-", x, y);
            }
            case 2 -> {
                y = statRow(ctx, "Spell Power", num(st, "sp"), x, y);
                y = statRow(ctx, "Patron Power", num(st, "psp"), x, y);
                y = statRow(ctx, "Spell Hit", "+" + num(st, "shit") + "%", x, y);
                y = statRow(ctx, "Spell Crit", num(st, "scrit") + "%", x, y);
                y = statRow(ctx, "Haste", num(st, "haste") + "%", x, y);
                statRow(ctx, "Mana Regen", num(st, "mp5") + " mp5", x, y);
            }
            case 3 -> {
                y = statRow(ctx, "Defense", num(st, "def"), x, y);
                y = statRow(ctx, "Armor", num(st, "armor") + " (-" + num(st, "adr") + "%)", x, y);
                y = statRow(ctx, "Dodge", num(st, "dodge") + "%", x, y);
                y = statRow(ctx, "Parry", num(st, "parry") + "%", x, y);
                y = statRow(ctx, "Block", num(st, "block") + "%", x, y);
                statRow(ctx, "Block Value", num(st, "bv"), x, y);
            }
            default -> {
                String[] n = {"Fire", "Frost", "Nature", "Shadow", "Arcane"};
                var rs = st.has("res") ? st.getAsJsonArray("res") : null;
                for (int i = 0; i < 5; i++) y = statRow(ctx, n[i], rs != null && rs.size() > i ? rs.get(i).getAsString() : "0", x, y);
            }
        }        return tip;
    }

    private static final String[] CATS = {"Melee", "Ranged", "Spell", "Defense", "Resistance"};
    private int statCat = -1, catY = -100;

    private int statHeader(DrawContext ctx, String s, int x, int y) {
        ctx.drawText(textRenderer, s, x, y, 0xFFFFD200, true);
        return y + 10;
    }

    private int statRow(DrawContext ctx, String k, String v, int x, int y) {
        Ui.small(ctx, textRenderer, k, x + 2, y, 0xFFD8D0B8, false);
        Ui.small(ctx, textRenderer, v, x + 140 - textRenderer.getWidth(v) * 0.67f, y, 0xFFFFFFFF, false);
        return y + 8;
    }

    private static String num(JsonObject o, String k) {
        if (!o.has(k)) return "-";
        double d = o.get(k).getAsDouble();
        return d == Math.rint(d) ? Long.toString((long) d) : String.format("%.1f", d);
    }

    private Runnable drawBags(DrawContext ctx, MinecraftClient c, int mx, int my) {
        Ui.panel(ctx, bx, by, bw, bh);
        Ui.titleBar(ctx, textRenderer, bx, by, bw, "Bags", 0xFFFFD200);
        Runnable tip = null;
        int free = 0;
        // the four bag slots
        for (int b = 1; b <= Bags.SLOTS; b++) {
            int[] p = bagBarPos(b);
            ItemStack bag = Bags.bag(c.player, b);
            if (held instanceof FromBagSlot h && h.bag() == b) bag = ItemStack.EMPTY;
            Ui.slot(ctx, p[0], p[1], S, 0xFF8A7A40);
            if (bag.isEmpty()) ctx.fill(p[0] + 4, p[1] + 4, p[0] + S - 4, p[1] + S - 4, 0x30FFFFFF);
            else ctx.drawItemWithoutEntity(bag, p[0] + 1, p[1] + 1);
            if (in(mx, my, p[0], p[1], S, S)) {
                ctx.fill(p[0] + 1, p[1] + 1, p[0] + S - 1, p[1] + S - 1, 0x40FFFFFF);
                ItemStack fb = bag;
                tip = fb.isEmpty() ? () -> Ui.tooltip(ctx, textRenderer, List.of(new Ui.Row(Text.literal("Empty bag slot"), null)), mx, my, null, false, 0)
                        : () -> Ui.itemTooltip(ctx, textRenderer, fb, mx, my, false);
            }
        }
        Ui.small(ctx, textRenderer, Bags.capacity(c.player) + " slots", bx + 5 + Bags.SLOTS * STEP + 6, by + 24, 0xFFB0A890, false);
        for (int[] cell : bagCells(c.player)) {
            int[] p = {cell[1], cell[2]};
            int slot = cell[0];
            ItemStack s = Bags.get(c.player, slot);
            if (s.isEmpty()) free++;
            if (held instanceof FromBag b && b.slot() == slot) s = ItemStack.EMPTY;
            Ui.item(ctx, textRenderer, s, p[0], p[1], S);
            ItemDef d = RpgClient.def(s);
            if (d != null && d.quality() == Quality.POOR) Ui.small(ctx, textRenderer, "junk", p[0] + 2, p[1] + 1, 0xFF9D9D9D, false);
            if (d != null && d.req() > RpgClient.level()) ctx.fill(p[0] + 1, p[1] + 1, p[0] + S - 1, p[1] + S - 1, 0x50FF0000);
            if (in(mx, my, p[0], p[1], S, S)) {
                ctx.fill(p[0] + 1, p[1] + 1, p[0] + S - 1, p[1] + S - 1, 0x40FFFFFF);
                ItemStack fs = s;
                if (!fs.isEmpty()) tip = () -> Ui.itemTooltip(ctx, textRenderer, fs, mx, my, true);
            }
        }
        int fy = by + bh - 13;
        Ui.small(ctx, textRenderer, free + " free", bx + 6, fy + 2, 0xFFB0A890, false);
        Ui.money(ctx, textRenderer, RpgClient.money(), bx + bw - 5, fy);
        if (vendor != null && open.contains(Panel.VENDOR)) {
            int jx = bx + 40, jw = 44;
            boolean h = in(mx, my, jx, fy - 1, jw, 11);
            ctx.fill(jx, fy - 1, jx + jw, fy + 10, h ? 0xFF5A4418 : 0xFF3A2C10);
            ctx.drawBorder(jx, fy - 1, jw, 11, Ui.GOLD);
            Ui.small(ctx, textRenderer, "Sell junk", jx + jw / 2f, fy + 2, 0xFFFFFFFF, true);
        }
        return tip;
    }

    private Runnable drawBook(DrawContext ctx, int mx, int my) {
        Ui.panel(ctx, sx, sy, sw, sh);
        Calling cl = RpgClient.calling();
        Ui.titleBar(ctx, textRenderer, sx, sy, sw, "Spellbook" + (cl != null ? " - " + cl.displayName : ""), 0xFFFFD200);
        List<AbilityDef> list = book();
        int pages = Math.max(1, (list.size() + 7) / 8);
        bookPage = Math.min(bookPage, pages - 1);
        Runnable tip = null;
        for (int k = 0; k < 8; k++) {
            int idx = bookPage * 8 + k;
            if (idx >= list.size()) break;
            AbilityDef a = list.get(idx);
            int[] p = bookPos(k);
            boolean known = a.level() <= RpgClient.level() && Talents.trained(RpgClient.trained(), a);
            Ui.slot(ctx, p[0], p[1], 22, known ? 0xFF8A7A40 : 0xFF3A3020);
            ctx.drawItemWithoutEntity(RpgClient.stackOf(a.icon()), p[0] + 3, p[1] + 3);
            if (!known) ctx.fill(p[0] + 1, p[1] + 1, p[0] + 21, p[1] + 21, 0xB0000000);
            ctx.drawText(textRenderer, Hud.trim(textRenderer, a.name(), 98), p[0] + 25, p[1] + 2, known ? 0xFFFFFFFF : 0xFF808080, true);
            String sub = known ? (a.cast() > 0 ? String.format("%.1fs cast", a.cast()) : "Instant") + (a.cost() > 0 ? ", " + a.costText(cl) : "")
                    : a.level() <= RpgClient.level() ? "Visit your trainer" : "Learned at level " + a.level();
            Ui.small(ctx, textRenderer, sub, p[0] + 25, p[1] + 13, known ? 0xFFD0C090 : 0xFFA04040, false);
            if (in(mx, my, p[0], p[1], 124, 22)) tip = () -> Ui.tooltip(ctx, textRenderer, Ui.abilityRows(a), mx, my, null, false, 0);
        }
        pager(ctx, sx, sy, sw, sh, bookPage, pages, mx, my);
        Ui.small(ctx, textRenderer, "Click an ability, then click an action button.", sx + 6, sy + sh - 12, 0xFF908060, false);
        return tip;
    }

    private Runnable drawVendor(DrawContext ctx, int mx, int my) {
        Ui.panel(ctx, vx, vy, vw, vh);
        Ui.titleBar(ctx, textRenderer, vx, vy, vw, ClientState.str(vendor, "name"), 0xFFFFD200);
        List<JsonObject> items = new ArrayList<>();
        for (JsonElement e : vendor.getAsJsonArray(buybackTab ? "buyback" : "items")) items.add(e.getAsJsonObject());
        if (buybackTab) return drawBuyback(ctx, mx, my, items);
        int pages = Math.max(1, (items.size() + 9) / 10);
        vendorPage = Math.min(vendorPage, pages - 1);
        Runnable tip = null;
        for (int k = 0; k < 10; k++) {
            int idx = vendorPage * 10 + k;
            if (idx >= items.size()) break;
            JsonObject it = items.get(idx);
            ItemDef d = RpgClient.items.get(ClientState.str(it, "id"));
            if (d == null) continue;
            int[] p = vendorPos(k);
            ItemStack icon = RpgClient.stackOf(d.base());
            Ui.slot(ctx, p[0], p[1], 20, d.quality().ordinal() >= 2 ? d.quality().color : 0xFF6A5A30);
            ctx.drawItemWithoutEntity(icon, p[0] + 2, p[1] + 2);
            if (it.has("count")) {   // sold by the stack, like arrows
                String n = String.valueOf(it.get("count").getAsInt());
                ctx.getMatrices().push(); ctx.getMatrices().translate(0, 0, 200);
                ctx.drawText(textRenderer, n, p[0] + 19 - textRenderer.getWidth(n), p[1] + 11, 0xFFFFFFFF, true);
                ctx.getMatrices().pop();
            }
            ctx.drawText(textRenderer, Hud.trim(textRenderer, d.name(), 98), p[0] + 23, p[1] + 1, d.quality().color, true);
            long price = it.get("price").getAsLong();
            boolean afford = RpgClient.money() >= price;
            ctx.drawText(textRenderer, Money.text(price), p[0] + 23, p[1] + 11, afford ? 0xFFFFFFFF : 0xFFFF4040, false);
            if (d.req() > RpgClient.level()) ctx.fill(p[0] + 1, p[1] + 1, p[0] + 19, p[1] + 19, 0x60FF0000);
            if (in(mx, my, p[0], p[1], 124, 20)) {
                ItemStack preview = previewStack(d);
                tip = () -> Ui.itemTooltip(ctx, textRenderer, preview, mx, my, true);
            }
        }
        pager(ctx, vx, vy, vw, vh, vendorPage, pages, mx, my);
        vendorButtons(ctx, mx, my);
        return tip;
    }

    private Runnable drawBuyback(DrawContext ctx, int mx, int my, List<JsonObject> items) {
        Runnable tip = null;
        if (items.isEmpty()) Ui.small(ctx, textRenderer, "Nothing sold recently.", vx + 8, vy + 24, 0xFFB0A890, false);
        for (int k = 0; k < Math.min(10, items.size()); k++) {
            JsonObject it = items.get(k);
            ItemStack s = Ui.decode(ClientState.str(it, "item"));
            int[] p = vendorPos(k);
            ItemDef d = RpgClient.def(s);
            Ui.slot(ctx, p[0], p[1], 20, d != null && d.quality().ordinal() >= 2 ? d.quality().color : 0xFF6A5A30);
            Ui.item(ctx, textRenderer, s, p[0] + 1, p[1] + 1, S);
            ctx.drawText(textRenderer, Hud.trim(textRenderer, s.getName().getString(), 98), p[0] + 23, p[1] + 1, d != null ? d.quality().color : 0xFFFFFFFF, true);
            long price = it.get("price").getAsLong();
            ctx.drawText(textRenderer, Money.text(price), p[0] + 23, p[1] + 11, RpgClient.money() >= price ? 0xFFFFFFFF : 0xFFFF4040, false);
            if (in(mx, my, p[0], p[1], 124, 20) && !s.isEmpty()) tip = () -> Ui.itemTooltip(ctx, textRenderer, s, mx, my, true);
        }
        vendorButtons(ctx, mx, my);
        return tip;
    }

    /** Merchant / Buyback tabs and the smith's Repair All button along the bottom of the merchant window. */
    private void vendorButtons(DrawContext ctx, int mx, int my) {
        int y = vy + vh - 14;
        String[] tabs = {"Merchant", "Buyback"};
        for (int k = 0; k < 2; k++) {
            int x = vx + 6 + k * 50;
            boolean sel = (k == 1) == buybackTab;
            ctx.fill(x, y, x + 46, y + 11, sel ? 0xFF5A4418 : in(mx, my, x, y, 46, 11) ? 0xFF3A2C10 : 0xFF2A2010);
            ctx.drawBorder(x, y, 46, 11, sel ? Ui.GOLD : 0xFF6A5A30);
            Ui.small(ctx, textRenderer, tabs[k], x + 23, y + 3, 0xFFFFFFFF, true);
        }
        if (vendor.has("repairs") && vendor.get("repairs").getAsBoolean()) {
            long cost = vendor.get("repairCost").getAsLong();
            int x = vx + 108;
            boolean on = cost > 0;
            ctx.fill(x, y, x + 46, y + 11, !on ? 0xFF201810 : in(mx, my, x, y, 46, 11) ? 0xFF5A4418 : 0xFF3A2C10);
            ctx.drawBorder(x, y, 46, 11, on ? Ui.GOLD : 0xFF504030);
            Ui.small(ctx, textRenderer, "Repair All", x + 23, y + 3, on ? 0xFFFFFFFF : 0xFF707070, true);
            if (in(mx, my, x, y, 46, 11)) {
                List<Ui.Row> rows = List.of(new Ui.Row(on ? Text.literal("Repair all items: ").append(Money.text(cost)) : Text.literal("Nothing needs repair."), null));
                Ui.tooltip(ctx, textRenderer, rows, mx, my, null, false, 0);
            }
        }
    }

    // ------------------------------------------------------------------ talents

    private int[] talentPos(Talents.TalentDef t) { return new int[]{tx + 14 + t.col() * 40, ty + 20 + (t.tier() - 1) * 24}; }

    private Runnable drawTalents(DrawContext ctx, int mx, int my) {
        Ui.panel(ctx, tx, ty, tw, th);
        Calling cl = RpgClient.calling();
        List<Talents.TreeDef> trees = cl == null ? List.of() : Talents.BY_CALLING.getOrDefault(cl.id, List.of());
        Map<String, Integer> ranks = RpgClient.talents();
        int free = RpgClient.rpg.has("tp") ? RpgClient.rpg.get("tp").getAsInt() : 0;
        if (trees.isEmpty()) { Ui.titleBar(ctx, textRenderer, tx, ty, tw, "Talents", 0xFFFFD200); return null; }
        talentTree = Math.min(talentTree, trees.size() - 1);
        Talents.TreeDef tree = trees.get(talentTree);
        int inTree = Talents.spentIn(ranks, tree.id());
        Ui.titleBar(ctx, textRenderer, tx, ty, tw, tree.name() + " (" + inTree + ")", 0xFFFFD200);
        Runnable tip = null;
        // arrows from a talent to the one that needs it
        for (Talents.TalentDef t : tree.talents()) {
            if (t.requires() == null || !Talents.ALL.containsKey(t.requires())) continue;
            int[] a = talentPos(Talents.ALL.get(t.requires())), b = talentPos(t);
            int x0 = a[0] + 9, y0 = a[1] + 20, ym = b[1] + 9;
            if (a[0] == b[0]) ctx.fill(x0, y0, x0 + 2, b[1], 0xFFB08A30);
            else {   // down, then across to the talent
                ctx.fill(x0, y0, x0 + 2, ym + 2, 0xFFB08A30);
                ctx.fill(Math.min(x0, b[0] + 20), ym, Math.max(x0 + 2, b[0]), ym + 2, 0xFFB08A30);
            }
        }
        for (Talents.TalentDef t : tree.talents()) {
            int[] p = talentPos(t);
            int r = ranks.getOrDefault(t.id(), 0);
            boolean can = Talents.whyNot(cl, RpgClient.level(), ranks, t) == null;
            int border = r >= t.max() ? 0xFFFFD200 : can || r > 0 ? 0xFF40C040 : 0xFF505050;
            Ui.slot(ctx, p[0], p[1], 20, border);
            ctx.drawItemWithoutEntity(RpgClient.stackOf(t.icon()), p[0] + 2, p[1] + 2);
            if (!can && r == 0) { ctx.getMatrices().push(); ctx.getMatrices().translate(0, 0, 210); ctx.fill(p[0] + 1, p[1] + 1, p[0] + 19, p[1] + 19, 0xB0101010); ctx.getMatrices().pop(); }
            String rt = r + "/" + t.max();
            ctx.getMatrices().push(); ctx.getMatrices().translate(0, 0, 220);
            ctx.fill(p[0] + 12, p[1] + 13, p[0] + 14 + textRenderer.getWidth(rt) * 2 / 3 + 2, p[1] + 21, 0xE0000000);
            Ui.small(ctx, textRenderer, rt, p[0] + 14, p[1] + 14, r >= t.max() ? 0xFFFFD200 : 0xFF40FF40, false);
            ctx.getMatrices().pop();
            if (in(mx, my, p[0], p[1], 20, 20)) {
                List<Ui.Row> rows = new ArrayList<>();
                rows.add(new Ui.Row(Text.literal(t.name()).withColor(0xFFFFFF), null));
                rows.add(new Ui.Row(Text.literal("Rank " + r + "/" + t.max()).withColor(0xFFFFFF), null));
                String why = Talents.whyNot(cl, RpgClient.level(), ranks, t);
                if (why != null && r < t.max() && !why.startsWith("You have no")) rows.add(new Ui.Row(Text.literal(why).withColor(0xFF2020), null));
                for (var line : textRenderer.wrapLines(Text.literal(Talents.describe(t, Math.max(1, r))), 200))
                    rows.add(new Ui.Row(Text.literal(Ui.toStr(line)).withColor(0xFFD100), null));
                if (r > 0 && r < t.max()) {
                    rows.add(new Ui.Row(Text.literal("Next rank:").withColor(0xFFFFFF), null));
                    for (var line : textRenderer.wrapLines(Text.literal(Talents.describe(t, r + 1)), 200))
                        rows.add(new Ui.Row(Text.literal(Ui.toStr(line)).withColor(0xFFD100), null));
                }
                if (why == null) rows.add(new Ui.Row(Text.literal("Click to learn").withColor(0x40FF40), null));
                tip = () -> Ui.tooltip(ctx, textRenderer, rows, mx, my, null, false, 0);
            }
        }
        // tree tabs, points and the confession button
        int fy = ty + th - 26;
        for (int k = 0; k < trees.size(); k++) {
            int bx0 = tx + 6 + k * 40;
            boolean sel = k == talentTree;
            ctx.fill(bx0, fy, bx0 + 36, fy + 20, sel ? 0xFF5A4418 : 0xFF2A2010);
            ctx.drawBorder(bx0, fy, 36, 20, sel ? Ui.GOLD : 0xFF6A5A30);
            ctx.drawItemWithoutEntity(RpgClient.stackOf(trees.get(k).icon()), bx0 + 10, fy + 2);
            if (in(mx, my, bx0, fy, 36, 20)) {
                String nm = trees.get(k).name() + " (" + Talents.spentIn(ranks, trees.get(k).id()) + ")";
                tip = () -> Ui.tooltip(ctx, textRenderer, List.of(new Ui.Row(Text.literal(nm), null)), mx, my, null, false, 0);
            }
        }
        Ui.small(ctx, textRenderer, "Points: " + free, tx + 128, fy + 1, free > 0 ? 0xFF40FF40 : 0xFFD0C090, false);
        boolean hv = in(mx, my, tx + 126, fy + 9, 52, 11);
        ctx.fill(tx + 126, fy + 9, tx + 178, fy + 20, hv ? 0xFF5A2418 : 0xFF3A1C10);
        Ui.small(ctx, textRenderer, "Confess", tx + 138, fy + 12, 0xFFFFFFFF, false);
        if (hv) {
            long cost = RpgClient.rpg.has("tcost") ? RpgClient.rpg.get("tcost").getAsLong() : 100;
            List<Ui.Row> rows = List.of(new Ui.Row(Text.literal("Unlearn all talents").withColor(0xFFFFFF), null),
                    new Ui.Row(Text.literal("Only at Pilgrim's Cross. Alms: ").withColor(0xFFD100).append(Money.text(cost)), null));
            tip = () -> Ui.tooltip(ctx, textRenderer, rows, mx, my, null, false, 0);
        }
        return tip;
    }

    private boolean clickTalents(double mx, double my) {
        Calling cl = RpgClient.calling();
        List<Talents.TreeDef> trees = cl == null ? List.of() : Talents.BY_CALLING.getOrDefault(cl.id, List.of());
        int fy = ty + th - 26;
        for (int k = 0; k < trees.size(); k++) if (in(mx, my, tx + 6 + k * 40, fy, 36, 20)) { talentTree = k; return true; }
        if (in(mx, my, tx + 126, fy + 9, 52, 11)) { ClientState.send("talent_reset", "", "", -1); return true; }
        if (trees.isEmpty()) return true;
        for (Talents.TalentDef t : trees.get(Math.min(talentTree, trees.size() - 1)).talents()) {
            int[] p = talentPos(t);
            if (in(mx, my, p[0], p[1], 20, 20)) { ClientState.send("talent_learn", t.id(), "", -1); return true; }
        }
        return true;
    }

    /** A client-side stack that shows a vendor item's tooltip. */
    private static ItemStack previewStack(ItemDef d) {
        ItemStack s = RpgClient.stackOf(d.base());
        s.set(RpgContent.ITEM_ID, d.id());
        return s;
    }

    private void pager(DrawContext ctx, int x, int y, int w, int h, int page, int pages, int mx, int my) {
        if (pages <= 1) return;
        String t = (page + 1) + " / " + pages;
        int py = y + h - 13;
        ctx.drawText(textRenderer, t, x + w - 44 - textRenderer.getWidth(t) / 2, py, 0xFFD0C090, true);
        ctx.drawText(textRenderer, "<", x + w - 62, py, page > 0 ? 0xFFFFFFFF : 0xFF505050, true);
        ctx.drawText(textRenderer, ">", x + w - 24, py, page < pages - 1 ? 0xFFFFFFFF : 0xFF505050, true);
    }

    private void drawConfirm(DrawContext ctx, MinecraftClient c, int mx, int my) {
        ItemStack s = Bags.get(c.player, confirmDestroy);
        int w = 200, h = 56, x = width / 2 - w / 2, y = height / 3;
        ctx.getMatrices().push(); ctx.getMatrices().translate(0, 0, 450);
        Ui.panel(ctx, x, y, w, h);
        Text q = Text.literal("Destroy ").append(s.getName()).append("?");
        ctx.drawText(textRenderer, q, x + (w - textRenderer.getWidth(q)) / 2, y + 10, 0xFFFFFFFF, true);
        for (int k = 0; k < 2; k++) {
            int bx0 = x + 30 + k * 80;
            boolean h2 = in(mx, my, bx0, y + 30, 60, 16);
            ctx.fill(bx0, y + 30, bx0 + 60, y + 46, h2 ? 0xFF5A4418 : 0xFF3A2C10);
            ctx.drawBorder(bx0, y + 30, 60, 16, Ui.GOLD);
            String l = k == 0 ? "Yes" : "No";
            ctx.drawText(textRenderer, l, bx0 + 30 - textRenderer.getWidth(l) / 2, y + 34, 0xFFFFFFFF, true);
        }
        ctx.getMatrices().pop();
    }

    // ------------------------------------------------------------------ input

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        MinecraftClient c = MinecraftClient.getInstance();
        layout();
        boolean left = button == 0, right = button == 1;
        if (confirmDestroy >= 0) {
            int w = 200, x = width / 2 - w / 2, y = height / 3;
            if (in(mx, my, x + 30, y + 30, 60, 16)) ClientState.send("destroy", Integer.toString(confirmDestroy), "", -1);
            confirmDestroy = -1;
            held = null;
            return true;
        }
        // action bar and micro-menu (drawn by the HUD under this screen)
        int bar = Hud.barSlotAt(width, height, mx, my);
        if (bar >= 0) { clickBar(c, bar, left); return true; }
        int micro = Hud.microAt(width, height, mx, my);
        if (micro >= 0) { held = null; Hud.micro(c, micro); return true; }
        if (PartyHud.click(c, mx, my)) return true;
        if (open.contains(Panel.BAGS) && in(mx, my, bx, by, bw, bh)) {
            for (int b = 1; b <= Bags.SLOTS; b++) {
                int[] p = bagBarPos(b);
                if (!in(mx, my, p[0], p[1], S, S)) continue;
                if (right) { ClientState.send("bag_unequip", Integer.toString(b), "", -1); held = null; }
                else if (held instanceof FromBag h) { ClientState.send("bag_equip", Integer.toString(h.slot()), Integer.toString(b), -1); held = null; }
                else if (held == null && !Bags.bag(c.player, b).isEmpty()) held = new FromBagSlot(b);
                else held = null;
                return true;
            }
            for (int[] cell : bagCells(c.player))
                if (in(mx, my, cell[1], cell[2], S, S)) { clickBag(c, cell[0], left, right); return true; }
            int fy = by + bh - 13;
            if (vendor != null && open.contains(Panel.VENDOR) && in(mx, my, bx + 40, fy - 1, 44, 11)) ClientState.send("sell_junk", "", "", -1);
            return true;
        }
        if (open.contains(Panel.TALENTS) && in(mx, my, tx, ty, tw, th)) return clickTalents(mx, my);
        if (open.contains(Panel.CHARACTER) && in(mx, my, cx, cy, cw, ch)) {
            if (in(mx, my, cx + 148, catY - 1, 140, 10)) { statCat = (statCat + (right ? CATS.length - 1 : 1)) % CATS.length; return true; }
            for (EquipSlot s : EquipSlot.values()) {
                int[] p = gearPos(s);
                if (!in(mx, my, p[0], p[1], S, S)) continue;
                if (right) { ClientState.send("unequip", s.name(), "", -1); held = null; }
                else if (held instanceof FromBag b) { ClientState.send("equip", Integer.toString(b.slot()), "", -1); held = null; }
                else if (held == null && !RpgClient.gear(s).isEmpty()) held = new FromGear(s);
                else held = null;
                return true;
            }
            return true;
        }
        if (open.contains(Panel.SPELLBOOK) && in(mx, my, sx, sy, sw, sh)) {
            List<AbilityDef> list = book();
            if (pageClick(mx, my, sx, sy, sw, sh)) { bookPage = Math.max(0, bookPage + (mx < sx + sw - 44 ? -1 : 1)); return true; }
            for (int k = 0; k < 8; k++) {
                int idx = bookPage * 8 + k;
                if (idx >= list.size()) break;
                int[] p = bookPos(k);
                if (in(mx, my, p[0], p[1], 124, 22)) {
                    AbilityDef a = list.get(idx);
                    if (a.level() <= RpgClient.level() && Talents.trained(RpgClient.trained(), a)) {
                        if (right) ClientState.send("cast", a.id(), "", ClientState.targetId);
                        else held = new FromBook(a.id());
                    }
                    return true;
                }
            }
            return true;
        }
        if (open.contains(Panel.VENDOR) && vendor != null && in(mx, my, vx, vy, vw, vh)) {
            int by0 = vy + vh - 14;
            if (in(mx, my, vx + 6, by0, 46, 11)) { buybackTab = false; return true; }
            if (in(mx, my, vx + 56, by0, 46, 11)) { buybackTab = true; return true; }
            if (in(mx, my, vx + 108, by0, 46, 11) && vendor.has("repairs")) { ClientState.send("repair_all", "", "", -1); return true; }
            if (buybackTab) {
                var bb = vendor.getAsJsonArray("buyback");
                for (int k = 0; k < Math.min(10, bb.size()); k++) {
                    int[] p = vendorPos(k);
                    if (in(mx, my, p[0], p[1], 124, 20)) { ClientState.send("buyback", Integer.toString(bb.get(k).getAsJsonObject().get("i").getAsInt()), "", -1); return true; }
                }
                return true;
            }
            if (pageClick(mx, my, vx, vy, vw, vh)) { vendorPage = Math.max(0, vendorPage + (mx < vx + vw - 44 ? -1 : 1)); return true; }
            var items = vendor.getAsJsonArray("items");
            for (int k = 0; k < 10; k++) {
                int idx = vendorPage * 10 + k;
                if (idx >= items.size()) break;
                int[] p = vendorPos(k);
                if (in(mx, my, p[0], p[1], 124, 20)) {
                    ClientState.send("buy", ClientState.str(items.get(idx).getAsJsonObject(), "id"), "", vendor.get("entity").getAsInt());
                    return true;
                }
            }
            return true;
        }
        // outside every window
        if (held instanceof FromBag b && left) { confirmDestroy = b.slot(); return true; }
        held = null;
        return super.mouseClicked(mx, my, button);
    }

    private static boolean pageClick(double mx, double my, int x, int y, int w, int h) {
        int py = y + h - 13;
        return my >= py - 2 && my < py + 10 && ((mx >= x + w - 64 && mx < x + w - 54) || (mx >= x + w - 26 && mx < x + w - 16));
    }

    private void clickBag(MinecraftClient c, int slot, boolean left, boolean right) {
        ItemStack s = Bags.get(c.player, slot);
        if (right) {
            held = null;
            if (s.isEmpty()) return;
            if (vendor != null && open.contains(Panel.VENDOR)) ClientState.send("sell", Integer.toString(slot), "", -1);
            else ClientState.send("use", Integer.toString(slot), "", -1);
            return;
        }
        if (!left) return;
        if (held instanceof FromBag b) { if (b.slot() != slot) ClientState.send("bag_move", Integer.toString(b.slot()), Integer.toString(slot), -1); held = null; }
        else if (held instanceof FromGear g) { ClientState.send("unequip", g.slot().name(), Integer.toString(slot), -1); held = null; }
        else if (held instanceof FromBagSlot b) { ClientState.send("bag_unequip", Integer.toString(b.bag()), Integer.toString(slot), -1); held = null; }
        else if (held != null) held = null;
        else if (!s.isEmpty()) {
            if (hasShiftDown()) { placeOnFreeBar(entryFor(s)); return; }
            held = new FromBag(slot);
        }
    }

    private void clickBar(MinecraftClient c, int i, boolean left) {
        String cur = RpgClient.bar(i);
        if (!left) { ClientState.send("bar_set", Integer.toString(i), "", -1); held = null; return; }
        String put = null;
        if (held instanceof FromBook b) put = "a:" + b.ability();
        else if (held instanceof FromBar b) put = b.entry();
        else if (held instanceof FromBag b) put = entryFor(Bags.get(c.player, b.slot()));
        if (put != null) {
            ClientState.send("bar_set", Integer.toString(i), put, -1);
            held = !cur.isEmpty() && held instanceof FromBar ? new FromBar(cur) : null;
            return;
        }
        if (held == null && !cur.isEmpty()) {
            held = new FromBar(cur);
            ClientState.send("bar_set", Integer.toString(i), "", -1);
        }
    }

    private static String entryFor(ItemStack s) {
        if (s.isEmpty()) return "";
        String id = s.get(RpgContent.ITEM_ID);
        return id != null ? "i:" + id : "v:" + Registries.ITEM.getId(s.getItem());
    }

    private void placeOnFreeBar(String entry) {
        for (int i = 0; i < 12; i++) if (RpgClient.bar(i).isEmpty()) { ClientState.send("bar_set", Integer.toString(i), entry, -1); return; }
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            if (held != null || confirmDestroy >= 0) { held = null; confirmDestroy = -1; return true; }
            close();
            return true;
        }
        switch (key) {
            case GLFW.GLFW_KEY_B -> { toggle(Panel.BAGS); return true; }
            case GLFW.GLFW_KEY_C -> { toggle(Panel.CHARACTER); return true; }
            case GLFW.GLFW_KEY_P -> { toggle(Panel.SPELLBOOK); return true; }
            case GLFW.GLFW_KEY_N -> { toggle(Panel.TALENTS); return true; }
            case GLFW.GLFW_KEY_L -> { client.setScreen(new QuestLogScreen()); return true; }
            default -> {}
        }
        if (RpgClient.pageKey(key, scan, mods)) return true;
        int bar = RpgClient.barIndex(key, scan);
        if (bar >= 0) { if ((mods & GLFW.GLFW_MOD_ALT) != 0) RpgClient.barPressSelf(bar); else RpgClient.barPress(bar); return true; }
        return super.keyPressed(key, scan, mods);
    }
}
