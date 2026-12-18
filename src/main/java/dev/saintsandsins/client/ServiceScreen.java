package dev.saintsandsins.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.saintsandsins.rpg.AbilityDef;
import dev.saintsandsins.rpg.ItemDef;
import dev.saintsandsins.rpg.Money;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/** Town services: the bank, the mailbox, the auction house, the hawk master's routes and a calling trainer. */
public final class ServiceScreen extends Screen {
    public enum Mode { BANK, MAIL, AUCTION, FLIGHTS, TRAINER, PTRAIN, CRAFT }

    private final Mode mode;
    private JsonObject data;
    private int tab, page, selected = -1, attach = -1, hours = 12;
    private TextFieldWidget f1, f2, f3, f4;
    private final String[] saved = {"", "", "", ""};
    private static final int S = 18, STEP = 19;
    private String abandonArmed;

    private ServiceScreen(Mode m, JsonObject o) { super(Text.literal(m.name())); mode = m; data = o; }

    static void show(Mode m, JsonObject o) {
        MinecraftClient c = MinecraftClient.getInstance();
        if (c.currentScreen instanceof ServiceScreen s && s.mode == m) {
            if (m == Mode.CRAFT && !ClientState.str(o, "sel").equals(ClientState.str(s.data, "sel"))) { s.page = 0; s.selected = -1; }
            s.data = o;
            if (m == Mode.AUCTION) { s.page = o.has("page") ? o.get("page").getAsInt() : 0; s.selected = -1; }
            return;
        }
        if (c.currentScreen != null && !(c.currentScreen instanceof ServiceScreen) && !(c.currentScreen instanceof DialogueScreen)) return;
        c.setScreen(new ServiceScreen(m, o));
    }

    @Override public boolean shouldPause() { return false; }
    @Override public void renderBackground(DrawContext ctx, int mx, int my, float d) {}

    @Override
    public void tick() {
        MinecraftClient c = MinecraftClient.getInstance();
        if (f1 != null && f1.isFocused() || f2 != null && f2.isFocused() || f3 != null && f3.isFocused() || f4 != null && f4.isFocused()) return;
        long h = c.getWindow().getHandle();
        for (var kb : new net.minecraft.client.option.KeyBinding[]{c.options.forwardKey, c.options.backKey, c.options.leftKey, c.options.rightKey, c.options.jumpKey}) {
            var k = net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper.getBoundKeyOf(kb);
            kb.setPressed(k.getCategory() == net.minecraft.client.util.InputUtil.Type.KEYSYM && k.getCode() > 0
                    && net.minecraft.client.util.InputUtil.isKeyPressed(h, k.getCode()));
        }
    }

    @Override
    public void removed() { net.minecraft.client.option.KeyBinding.unpressAll(); super.removed(); }

    // ------------------------------------------------------------------ layout

    private int px = 6, py = 58, pw = 270, ph = 236;
    private int bx, by, bw = 10 * STEP + 9, bh = 18 + 2 * STEP + 18;

    private boolean wantsBags() { return mode == Mode.BANK || mode == Mode.MAIL && tab == 1 || mode == Mode.AUCTION && tab == 1; }

    @Override
    protected void init() {
        if (MinecraftClient.getInstance().player != null) bh = 18 + Math.max(1, (dev.saintsandsins.rpg.Bags.capacity(MinecraftClient.getInstance().player) + 9) / 10) * STEP + 18;
        bx = width - bw - 6;
        by = Math.max(4, Hud.barsTop(height) - 10 - bh - 4);
        f1 = f2 = f3 = f4 = null;
        if (mode == Mode.MAIL && tab == 1) {
            f1 = field(px + 60, py + 24, 140, saved[0], 16);
            f2 = field(px + 60, py + 40, 200, saved[1], 64);
            f3 = field(px + 60, py + 56, 80, saved[2], 20);
            f4 = field(px + 8, py + 124, pw - 16, saved[3], 500);
        } else if (mode == Mode.AUCTION && tab == 0) {
            f1 = field(px + 8, py + 20, 150, saved[0], 40);
            f2 = field(px + 150, py + ph - 30, 60, saved[1], 20);
        } else if (mode == Mode.AUCTION && tab == 1) {
            f1 = field(px + 90, py + 70, 80, saved[0], 20);
            f2 = field(px + 90, py + 88, 80, saved[1], 20);
        }
    }

    private TextFieldWidget field(int x, int y, int w, String v, int max) {
        TextFieldWidget f = new TextFieldWidget(textRenderer, x, y, w, 13, Text.empty());
        f.setMaxLength(max);
        f.setText(v);
        addDrawableChild(f);
        return f;
    }

    private void saveFields() {
        TextFieldWidget[] fs = {f1, f2, f3, f4};
        for (int i = 0; i < 4; i++) if (fs[i] != null) saved[i] = fs[i].getText();
    }

    private void setTab(int t) {
        saveFields();
        tab = t; page = 0; selected = -1;
        java.util.Arrays.fill(saved, "");
        clearAndInit();
    }

    private static boolean in(double mx, double my, int x, int y, int w, int h) { return mx >= x && my >= y && mx < x + w && my < y + h; }

    private void button(DrawContext ctx, int x, int y, int w, String label, int mx, int my, boolean on) {
        boolean h = on && in(mx, my, x, y, w, 12);
        ctx.fill(x, y, x + w, y + 12, !on ? 0xFF201810 : h ? 0xFF5A4418 : 0xFF3A2C10);
        ctx.drawBorder(x, y, w, 12, on ? Ui.GOLD : 0xFF504030);
        Ui.small(ctx, textRenderer, label, x + w / 2f, y + 3, on ? 0xFFFFFFFF : 0xFF707070, true);
    }

    private void tabs(DrawContext ctx, String[] names, int mx, int my) {
        for (int i = 0; i < names.length; i++) {
            int x = px + 6 + i * 66;
            boolean sel = i == tab;
            ctx.fill(x, py + ph - 14, x + 62, py + ph - 2, sel ? 0xFF5A4418 : 0xFF2A2010);
            ctx.drawBorder(x, py + ph - 14, 62, 12, sel ? Ui.GOLD : 0xFF6A5A30);
            Ui.small(ctx, textRenderer, names[i], x + 31, py + ph - 11, 0xFFFFFFFF, true);
        }
    }

    private int tabAt(double mx, double my, int n) {
        for (int i = 0; i < n; i++) if (in(mx, my, px + 6 + i * 66, py + ph - 14, 62, 12)) return i;
        return -1;
    }

    private static List<JsonObject> list(JsonObject o, String k) {
        List<JsonObject> l = new ArrayList<>();
        if (o != null && o.has(k)) for (JsonElement e : o.getAsJsonArray(k)) l.add(e.getAsJsonObject());
        return l;
    }

    /** "1g 20s 5c", "1.5g" or a plain number of copper. */
    static long parseMoney(String s) {
        s = s.trim().toLowerCase();
        if (s.isEmpty()) return 0;
        try { return Long.parseLong(s); } catch (NumberFormatException ignored) {}
        long total = 0;
        var m = java.util.regex.Pattern.compile("([0-9]+(?:\\.[0-9]+)?)\\s*([gsc])").matcher(s);
        while (m.find()) {
            double v = Double.parseDouble(m.group(1));
            total += Math.round(v * switch (m.group(2)) { case "g" -> 10000; case "s" -> 100; default -> 1; });
        }
        return total;
    }

    // ------------------------------------------------------------------ drawing

    @Override
    public void render(DrawContext ctx, int mx, int my, float delta) {
        MinecraftClient c = MinecraftClient.getInstance();
        if (c.player == null) return;
        Ui.panel(ctx, px, py, pw, ph);
        Runnable tip = switch (mode) {
            case BANK -> drawBank(ctx, mx, my);
            case MAIL -> drawMail(ctx, mx, my);
            case AUCTION -> drawAuction(ctx, mx, my);
            case FLIGHTS -> drawFlights(ctx, mx, my);
            case TRAINER -> drawTrainer(ctx, mx, my);
            case PTRAIN -> drawPtrain(ctx, mx, my);
            case CRAFT -> drawCraft(ctx, mx, my);
        };
        if (wantsBags()) tip = or(tip, drawBags(ctx, c, mx, my));
        super.render(ctx, mx, my, delta);
        Ui.money(ctx, textRenderer, RpgClient.money(), px + pw - 6, mode == Mode.AUCTION ? py + 30 : py + ph - 26);
        if (tip != null) tip.run();
    }

    private static Runnable or(Runnable a, Runnable b) { return a != null ? a : b; }

    private int bagSlot(int i) { int[] o = dev.saintsandsins.rpg.Bags.order(MinecraftClient.getInstance().player); return i < o.length ? o[i] : -1; }
    private int[] bagPos(int i) { return new int[]{bx + 5 + (i % 10) * STEP, by + 18 + (i / 10) * STEP}; }

    private Runnable drawBags(DrawContext ctx, MinecraftClient c, int mx, int my) {
        Ui.panel(ctx, bx, by, bw, bh);
        Ui.titleBar(ctx, textRenderer, bx, by, bw, "Backpack", 0xFFFFD200);
        Runnable tip = null;
        for (int i = 0, n = dev.saintsandsins.rpg.Bags.capacity(MinecraftClient.getInstance().player); i < n; i++) {
            int[] p = bagPos(i);
            int slot = bagSlot(i);
            ItemStack s = dev.saintsandsins.rpg.Bags.get(c.player, slot);
            Ui.item(ctx, textRenderer, s, p[0], p[1], S);
            if (slot == attach) ctx.drawBorder(p[0], p[1], S, S, 0xFF40FF40);
            if (in(mx, my, p[0], p[1], S, S)) {
                ctx.fill(p[0] + 1, p[1] + 1, p[0] + S - 1, p[1] + S - 1, 0x40FFFFFF);
                if (!s.isEmpty()) tip = () -> Ui.itemTooltip(ctx, textRenderer, s, mx, my, false);
            }
        }
        Ui.small(ctx, textRenderer, mode == Mode.BANK ? "Click an item to deposit it." : "Click an item to choose it.", bx + 6, by + bh - 11, 0xFFB0A890, false);
        return tip;
    }

    private Runnable drawBank(DrawContext ctx, int mx, int my) {
        Ui.titleBar(ctx, textRenderer, px, py, pw, "Bank", 0xFFFFD200);
        Runnable tip = null;
        List<String> slots = new ArrayList<>();
        if (data.has("slots")) for (JsonElement e : data.getAsJsonArray("slots")) slots.add(e.getAsString());
        for (int i = 0; i < slots.size(); i++) {
            int x = px + 10 + (i % 7) * (STEP + 4), y = py + 24 + (i / 7) * (STEP + 4);
            ItemStack s = Ui.decode(slots.get(i));
            Ui.item(ctx, textRenderer, s, x, y, S);
            if (in(mx, my, x, y, S, S)) {
                ctx.fill(x + 1, y + 1, x + S - 1, y + S - 1, 0x40FFFFFF);
                if (!s.isEmpty()) tip = () -> Ui.itemTooltip(ctx, textRenderer, s, mx, my, false);
            }
        }
        Ui.small(ctx, textRenderer, "Click a stored item to take it back.", px + 8, py + 130, 0xFF908060, false);
        return tip;
    }

    private Runnable drawMail(DrawContext ctx, int mx, int my) {
        Ui.titleBar(ctx, textRenderer, px, py, pw, tab == 0 ? "Inbox" : "Send Mail", 0xFFFFD200);
        tabs(ctx, new String[]{"Inbox", "Send"}, mx, my);
        Runnable tip = null;
        if (tab == 0) {
            List<JsonObject> letters = list(data, "letters");
            int pages = Math.max(1, (letters.size() + 5) / 6);
            page = Math.min(page, pages - 1);
            if (letters.isEmpty()) Ui.small(ctx, textRenderer, "Your mailbox is empty.", px + 10, py + 30, 0xFFB0A890, false);
            for (int k = 0; k < 6; k++) {
                int idx = page * 6 + k;
                if (idx >= letters.size()) break;
                JsonObject m = letters.get(idx);
                int y = py + 20 + k * 30;
                ctx.fill(px + 6, y, px + pw - 6, y + 28, 0x60000000);
                ItemStack it = Ui.decode(ClientState.str(m, "item"));
                Ui.item(ctx, textRenderer, it, px + 8, y + 5, S);
                ctx.drawText(textRenderer, Hud.trim(textRenderer, ClientState.str(m, "subject"), 150), px + 30, y + 3, 0xFFFFD200, true);
                Ui.small(ctx, textRenderer, "From " + ClientState.str(m, "from") + "  -  " + m.get("days").getAsLong() + " days left", px + 30, y + 14, 0xFFB0A890, false);
                long cp = m.get("copper").getAsLong();
                if (cp > 0) Ui.money(ctx, textRenderer, cp, px + pw - 60, y + 15);
                boolean full = cp > 0 || !it.isEmpty();
                button(ctx, px + pw - 52, y + 3, 44, full ? "Take" : "Delete", mx, my, true);
                if (in(mx, my, px + 8, y + 5, S, S) && !it.isEmpty()) tip = () -> Ui.itemTooltip(ctx, textRenderer, it, mx, my, false);
                else if (in(mx, my, px + 30, y, 150, 28) && !ClientState.str(m, "body").isEmpty()) {
                    List<Ui.Row> rows = new ArrayList<>();
                    for (var line : textRenderer.wrapLines(Text.literal(ClientState.str(m, "body")), 200)) rows.add(new Ui.Row(Text.literal(Ui.toStr(line)), null));
                    tip = () -> Ui.tooltip(ctx, textRenderer, rows, mx, my, null, false, 0);
                }
            }
            if (pages > 1) Ui.small(ctx, textRenderer, "< " + (page + 1) + " / " + pages + " >", px + pw / 2f, py + ph - 28, 0xFFD0C090, true);
        } else {
            Ui.small(ctx, textRenderer, "To:", px + 10, py + 27, 0xFFD8D0B8, false);
            Ui.small(ctx, textRenderer, "Subject:", px + 10, py + 43, 0xFFD8D0B8, false);
            Ui.small(ctx, textRenderer, "Money:", px + 10, py + 59, 0xFFD8D0B8, false);
            Ui.small(ctx, textRenderer, "e.g. 1g 20s 5c", px + 146, py + 59, 0xFF807060, false);
            Ui.small(ctx, textRenderer, "Item:", px + 10, py + 80, 0xFFD8D0B8, false);
            ItemStack at = attach >= 0 ? dev.saintsandsins.rpg.Bags.get(client.player, attach) : ItemStack.EMPTY;
            Ui.item(ctx, textRenderer, at, px + 60, py + 74, S);
            Ui.small(ctx, textRenderer, at.isEmpty() ? "click an item in your bags" : at.getName().getString(), px + 84, py + 80, 0xFFB0A890, false);
            Ui.small(ctx, textRenderer, "Message:", px + 10, py + 114, 0xFFD8D0B8, false);
            long post = data.has("postage") ? data.get("postage").getAsLong() : 5;
            ctx.drawText(textRenderer, Text.literal("Postage: ").append(Money.text(post)), px + 10, py + 146, 0xFFD8D0B8, false);
            button(ctx, px + pw - 66, py + 144, 58, "Send", mx, my, f1 != null && !f1.getText().isBlank());
        }
        return tip;
    }

    private Runnable drawAuction(DrawContext ctx, int mx, int my) {
        String[] names = {"Browse", "Auctions", "Bids"};
        Ui.titleBar(ctx, textRenderer, px, py, pw, "Auction House - " + names[tab], 0xFFFFD200);
        tabs(ctx, names, mx, my);
        Runnable tip = null;
        if (tab == 0) button(ctx, px + 164, py + 20, 50, "Search", mx, my, true);
        int top = tab == 0 ? py + 38 : tab == 1 ? py + 112 : py + 20;
        int rows = tab == 1 ? 4 : tab == 0 ? 7 : 8;
        if (tab == 1) {
            Ui.small(ctx, textRenderer, "Item:", px + 10, py + 26, 0xFFD8D0B8, false);
            ItemStack at = attach >= 0 ? dev.saintsandsins.rpg.Bags.get(client.player, attach) : ItemStack.EMPTY;
            Ui.item(ctx, textRenderer, at, px + 60, py + 20, S);
            Ui.small(ctx, textRenderer, at.isEmpty() ? "click an item in your bags" : at.getName().getString(), px + 84, py + 26, 0xFFB0A890, false);
            Ui.small(ctx, textRenderer, "Duration:", px + 10, py + 50, 0xFFD8D0B8, false);
            for (int k = 0; k < 3; k++) {
                int hv = new int[]{12, 24, 48}[k];
                button(ctx, px + 60 + k * 36, py + 47, 32, hv + "h", mx, my, true);
                if (hv == hours) ctx.drawBorder(px + 60 + k * 36, py + 47, 32, 12, 0xFF40FF40);
            }
            Ui.small(ctx, textRenderer, "Starting bid:", px + 10, py + 73, 0xFFD8D0B8, false);
            Ui.small(ctx, textRenderer, "Buyout (optional):", px + 10, py + 91, 0xFFD8D0B8, false);
            ItemDef d = RpgClient.def(at);
            long dep = d == null ? 0 : Math.max(1, Math.round((long) d.sell() * at.getCount() * 0.15 * hours / 12.0));
            ctx.drawText(textRenderer, Text.literal("Deposit: ").append(Money.text(dep)), px + 178, py + 73, 0xFFD8D0B8, false);
            button(ctx, px + 178, py + 87, 84, "Create Auction", mx, my, !at.isEmpty());
        }
        List<JsonObject> lots = list(data, "lots");
        for (int k = 0; k < Math.min(rows, lots.size()); k++) {
            JsonObject l = lots.get(k);
            int y = top + k * 22;
            boolean sel = k == selected;
            ctx.fill(px + 6, y, px + pw - 6, y + 20, sel ? 0x80604010 : in(mx, my, px + 6, y, pw - 12, 20) ? 0x40FFFFFF : 0x40000000);
            ItemStack it = Ui.decode(ClientState.str(l, "item"));
            Ui.item(ctx, textRenderer, it, px + 7, y + 1, S);
            ItemDef d = RpgClient.def(it);
            ctx.drawText(textRenderer, Hud.trim(textRenderer, it.getName().getString() + (it.getCount() > 1 ? " x" + it.getCount() : ""), 110), px + 28, y + 2,
                    d != null ? d.quality().color : 0xFFFFFFFF, true);
            Ui.small(ctx, textRenderer, ClientState.str(l, "seller") + "  " + ClientState.str(l, "time") + (l.get("lead").getAsBoolean() ? "  (you lead)" : ""), px + 28, y + 12, 0xFFB0A890, false);
            Ui.money(ctx, textRenderer, l.get("bid").getAsLong(), px + pw - 8, y + 2);
            long bo = l.get("buyout").getAsLong();
            if (bo > 0) Ui.money(ctx, textRenderer, bo, px + pw - 8, y + 11);
            if (in(mx, my, px + 7, y + 1, S, S) && !it.isEmpty()) tip = () -> Ui.itemTooltip(ctx, textRenderer, it, mx, my, true);
        }
        if (lots.isEmpty()) Ui.small(ctx, textRenderer, "Nothing found.", px + 10, top + 4, 0xFFB0A890, false);
        int pages = data.has("pages") ? data.get("pages").getAsInt() : 1;
        if (pages > 1) Ui.small(ctx, textRenderer, "< " + (page + 1) + " / " + pages + " >", px + 40, py + ph - 28, 0xFFD0C090, true);
        if (selected >= 0 && selected < lots.size()) {
            JsonObject l = lots.get(selected);
            if (tab == 1 || l.get("mine").getAsBoolean()) button(ctx, px + 214, py + ph - 30, 50, "Cancel", mx, my, true);
            else {
                if (tab == 0 && f2 != null && f2.getText().isEmpty()) f2.setText(Money.plain(l.get("next").getAsLong()).replace(" ", ""));
                button(ctx, px + 100, py + ph - 30, 44, "Bid", mx, my, true);
                button(ctx, px + 214, py + ph - 30, 50, "Buyout", mx, my, l.get("buyout").getAsLong() > 0);
            }
        }
        return tip;
    }

    private Runnable drawFlights(DrawContext ctx, int mx, int my) {
        Ui.titleBar(ctx, textRenderer, px, py, pw, "Fly from " + ClientState.str(data, "here"), 0xFFFFD200);
        List<JsonObject> nodes = list(data, "nodes");
        if (nodes.isEmpty()) Ui.small(ctx, textRenderer, "You know no other roosts yet. Speak to hawk masters on your travels.", px + 10, py + 30, 0xFFB0A890, false);
        for (int k = 0; k < Math.min(9, nodes.size()); k++) {
            JsonObject n = nodes.get(k);
            int y = py + 22 + k * 20;
            boolean h = in(mx, my, px + 6, y, pw - 12, 18);
            ctx.fill(px + 6, y, px + pw - 6, y + 18, h ? 0x60604010 : 0x40000000);
            ctx.drawText(textRenderer, ClientState.str(n, "name"), px + 10, y + 5, 0xFFFFFFFF, true);
            Ui.small(ctx, textRenderer, String.format("%.1f km", n.get("dist").getAsLong() / 1000.0), px + 150, y + 6, 0xFFB0A890, false);
            long cost = n.get("cost").getAsLong();
            Ui.money(ctx, textRenderer, cost, px + pw - 10, y + 5);
        }
        Ui.small(ctx, textRenderer, "Click a destination to fly there.", px + 8, py + ph - 12, 0xFF908060, false);
        return null;
    }

    private Runnable drawTrainer(DrawContext ctx, int mx, int my) {
        Ui.titleBar(ctx, textRenderer, px, py, pw, ClientState.str(data, "name") + " - Training", 0xFFFFD200);
        List<JsonObject> spells = list(data, "spells");
        int pages = Math.max(1, (spells.size() + 7) / 8);
        page = Math.min(page, pages - 1);
        Runnable tip = null;
        if (spells.isEmpty()) Ui.small(ctx, textRenderer, "There is nothing more I can teach you.", px + 10, py + 30, 0xFFB0A890, false);
        for (int k = 0; k < 8; k++) {
            int idx = page * 8 + k;
            if (idx >= spells.size()) break;
            JsonObject s = spells.get(idx);
            AbilityDef a = RpgClient.abilities.get(ClientState.str(s, "id"));
            if (a == null) continue;
            int y = py + 22 + k * 22;
            int lv = s.get("level").getAsInt();
            long cost = s.get("cost").getAsLong();
            boolean can = lv <= RpgClient.level(), afford = RpgClient.money() >= cost;
            boolean h = in(mx, my, px + 6, y, pw - 12, 20);
            ctx.fill(px + 6, y, px + pw - 6, y + 20, h ? 0x60604010 : 0x40000000);
            ctx.drawItemWithoutEntity(RpgClient.stackOf(a.icon()), px + 8, y + 2);
            if (!can) ctx.fill(px + 8, y + 2, px + 24, y + 18, 0xA0000000);
            ctx.drawText(textRenderer, a.name() + " (Rank " + s.get("rank").getAsInt() + ")", px + 28, y + 2, can ? (afford ? 0xFF40FF40 : 0xFFFFD200) : 0xFFFF4040, true);
            Ui.small(ctx, textRenderer, "Requires level " + lv, px + 28, y + 12, 0xFFB0A890, false);
            Ui.money(ctx, textRenderer, cost, px + pw - 10, y + 6);
            if (h) tip = () -> Ui.tooltip(ctx, textRenderer, Ui.abilityRows(a), mx, my, null, false, 0);
        }
        if (pages > 1) Ui.small(ctx, textRenderer, "< " + (page + 1) + " / " + pages + " >", px + pw / 2f, py + ph - 28, 0xFFD0C090, true);
        Ui.small(ctx, textRenderer, "Click a green entry to train.", px + 8, py + ph - 12, 0xFF908060, false);
        return tip;
    }

    private Runnable drawPtrain(DrawContext ctx, int mx, int my) {
        Ui.titleBar(ctx, textRenderer, px, py, pw, ClientState.str(data, "name") + " - " + ClientState.str(data, "prof"), 0xFFFFD200);
        List<JsonObject> rows = list(data, "rows");
        int pages = Math.max(1, (rows.size() + 7) / 8);
        page = Math.min(page, pages - 1);
        Runnable tip = null;
        int mxs = data.has("max") ? data.get("max").getAsInt() : 0;
        if (mxs > 0) Ui.small(ctx, textRenderer, "Skill " + data.get("skill").getAsInt() + " / " + mxs, px + pw - 8 - textRenderer.getWidth("Skill 000 / 000") * 3 / 4f, py + 14, 0xFFB0A890, false);
        if (rows.isEmpty()) Ui.small(ctx, textRenderer, "There is nothing more I can teach you.", px + 10, py + 30, 0xFFB0A890, false);
        for (int k = 0; k < 8; k++) {
            int idx = page * 8 + k;
            if (idx >= rows.size()) break;
            JsonObject r = rows.get(idx);
            int y = py + 22 + k * 22;
            int st = r.get("state").getAsInt();
            boolean h = in(mx, my, px + 6, y, pw - 12, 20);
            ctx.fill(px + 6, y, px + pw - 6, y + 20, h ? 0x60604010 : 0x40000000);
            ctx.drawItemWithoutEntity(RpgClient.stackOf(ClientState.str(r, "icon")), px + 8, y + 2);
            if (st == 2) ctx.fill(px + 8, y + 2, px + 24, y + 18, 0xA0000000);
            ctx.drawText(textRenderer, Hud.trim(textRenderer, ClientState.str(r, "label"), 170), px + 28, y + 2, st == 0 ? 0xFF40FF40 : st == 1 ? 0xFFFFD200 : 0xFFFF4040, true);
            Ui.small(ctx, textRenderer, ClientState.str(r, "sub"), px + 28, y + 12, 0xFFB0A890, false);
            long cost = r.get("cost").getAsLong();
            if (cost > 0) Ui.money(ctx, textRenderer, cost, px + pw - 10, y + 6);
            if (h && !ClientState.str(r, "enc").isEmpty()) { ItemStack it = Ui.decode(ClientState.str(r, "enc")); tip = () -> Ui.itemTooltip(ctx, textRenderer, it, mx, my, false); }
        }
        if (pages > 1) Ui.small(ctx, textRenderer, "< " + (page + 1) + " / " + pages + " >", px + pw / 2f, py + ph - 28, 0xFFD0C090, true);
        Ui.small(ctx, textRenderer, "Click a green entry to learn it.", px + 8, py + ph - 12, 0xFF908060, false);
        return tip;
    }

    private Runnable drawCraft(DrawContext ctx, int mx, int my) {
        Ui.titleBar(ctx, textRenderer, px, py, pw, "Professions", 0xFFFFD200);
        List<JsonObject> profs = list(data, "profs");
        String sel = ClientState.str(data, "sel");
        Runnable tip = null;
        if (profs.isEmpty()) {
            Ui.small(ctx, textRenderer, "You know no professions yet.", px + 10, py + 28, 0xFFB0A890, false);
            Ui.small(ctx, textRenderer, "Profession trainers wait in every capital and at Pilgrim's Cross.", px + 10, py + 40, 0xFFB0A890, false);
            return null;
        }
        JsonObject cur = null;
        for (int i = 0; i < profs.size(); i++) {
            JsonObject p = profs.get(i);
            boolean on = ClientState.str(p, "id").equals(sel);
            if (on) cur = p;
            int x = px + 6 + i * 65;
            ctx.fill(x, py + 16, x + 62, py + 28, on ? 0xFF5A4418 : 0xFF2A2010);
            ctx.drawBorder(x, py + 16, 62, 12, on ? Ui.GOLD : 0xFF6A5A30);
            Ui.small(ctx, textRenderer, ClientState.str(p, "name"), x + 31, py + 19, 0xFFFFFFFF, true);
        }
        if (cur != null) Ui.bar(ctx, textRenderer, px + 8, py + 31, pw - 16, 9, cur.get("skill").getAsInt(), Math.max(1, cur.get("max").getAsInt()), 0xFF3060C0,
                ClientState.str(cur, "name") + " " + cur.get("skill").getAsInt() + " / " + cur.get("max").getAsInt());
        List<JsonObject> rec = list(data, "recipes");
        int per = 7, pages = Math.max(1, (rec.size() + per - 1) / per);
        page = Math.min(page, pages - 1);
        boolean gather = rec.isEmpty() && (sel.equals("mining") || sel.equals("herbalism") || sel.equals("skinning"));
        if (gather) Ui.small(ctx, textRenderer, sel.equals("skinning") ? "Skin slain beasts with a Skinning Knife." : sel.equals("mining")
                ? "Look for glinting ore veins on hillsides. Bring a Mining Pick." : "Look for sparkling herbs in the grass.", px + 10, py + 48, 0xFFB0A890, false);
        for (int k = 0; k < per; k++) {
            int idx = page * per + k;
            if (idx >= rec.size()) break;
            JsonObject r = rec.get(idx);
            int y = py + 44 + k * 20;
            boolean h = in(mx, my, px + 6, y, pw - 12, 18), on = idx == selected;
            ctx.fill(px + 6, y, px + pw - 6, y + 18, on ? 0x80604010 : h ? 0x40FFFFFF : 0x40000000);
            ItemStack it = Ui.decode(ClientState.str(r, "enc"));
            Ui.item(ctx, textRenderer, it, px + 7, y, S);
            int can = r.get("can").getAsInt();
            ctx.drawText(textRenderer, Hud.trim(textRenderer, ClientState.str(r, "name") + (can > 0 ? " [" + can + "]" : ""), 200), px + 28, y + 5, r.get("color").getAsInt(), true);
            if (h && in(mx, my, px + 7, y, S, S) && !it.isEmpty()) tip = () -> Ui.itemTooltip(ctx, textRenderer, it, mx, my, false);
        }
        if (selected >= 0 && selected < rec.size()) {
            JsonObject r = rec.get(selected);
            StringBuilder sb = new StringBuilder("Reagents: ");
            boolean first = true;
            for (JsonObject g : list(r, "reagents")) {
                if (!first) sb.append(", ");
                first = false;
                sb.append(ClientState.str(g, "name")).append(" ").append(g.get("have").getAsInt()).append("/").append(g.get("need").getAsInt());
            }
            int y = py + 44 + per * 20 + 2;
            for (var line : textRenderer.wrapLines(Text.literal(sb.toString()), (pw - 16) * 4 / 3)) {
                Ui.small(ctx, textRenderer, Ui.toStr(line), px + 8, y, 0xFFD8D0B8, false);
                y += 8;
            }
            String stn = ClientState.str(r, "station");
            if (!stn.isEmpty()) Ui.small(ctx, textRenderer, "Requires: " + stn, px + 8, y, 0xFFB0A890, false);
            button(ctx, px + pw - 64, py + ph - 15, 56, "Create", mx, my, r.get("can").getAsInt() > 0);
        }
        if (pages > 1) Ui.small(ctx, textRenderer, "< " + (page + 1) + " / " + pages + " >", px + pw / 2f, py + ph - 28, 0xFFD0C090, true);
        button(ctx, px + 8, py + ph - 15, 56, "Abandon", mx, my, true);
        return tip;
    }

    // ------------------------------------------------------------------ input
    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (super.mouseClicked(mx, my, button)) return true;
        MinecraftClient c = MinecraftClient.getInstance();
        int entity = data.has("entity") ? data.get("entity").getAsInt() : -1;
        if (wantsBags() && in(mx, my, bx, by, bw, bh)) {
            for (int i = 0, n = dev.saintsandsins.rpg.Bags.capacity(MinecraftClient.getInstance().player); i < n; i++) {
                int[] p = bagPos(i);
                if (!in(mx, my, p[0], p[1], S, S)) continue;
                int slot = bagSlot(i);
                if (dev.saintsandsins.rpg.Bags.get(c.player, slot).isEmpty()) return true;
                if (mode == Mode.BANK) ClientState.send("bank_dep", Integer.toString(slot), "", -1);
                else attach = attach == slot ? -1 : slot;
                return true;
            }
            return true;
        }
        if (!in(mx, my, px, py, pw, ph)) return false;
        int pageArrow = in(mx, my, px, py + ph - 30, pw, 12) ? (mx < px + pw / 2 ? -1 : 1) : 0;
        switch (mode) {
            case BANK -> {
                for (int i = 0; i < 28; i++) {
                    int x = px + 10 + (i % 7) * (STEP + 4), y = py + 24 + (i / 7) * (STEP + 4);
                    if (in(mx, my, x, y, S, S)) { ClientState.send("bank_wd", Integer.toString(i), "", -1); return true; }
                }
            }
            case MAIL -> {
                int t = tabAt(mx, my, 2);
                if (t >= 0) { setTab(t); return true; }
                if (tab == 0) {
                    List<JsonObject> letters = list(data, "letters");
                    for (int k = 0; k < 6; k++) {
                        int idx = page * 6 + k;
                        if (idx >= letters.size()) break;
                        JsonObject m = letters.get(idx);
                        int y = py + 20 + k * 30;
                        if (in(mx, my, px + pw - 52, y + 3, 44, 12)) {
                            boolean full = m.get("copper").getAsLong() > 0 || !ClientState.str(m, "item").isEmpty();
                            ClientState.send(full ? "mail_take" : "mail_del", Long.toString(m.get("id").getAsLong()), "", -1);
                            return true;
                        }
                    }
                    if (pageArrow != 0) page = Math.max(0, page + pageArrow);
                } else if (in(mx, my, px + pw - 66, py + 144, 58, 12) && f1 != null && !f1.getText().isBlank()) {
                    String b = f2.getText() + "\u001f" + f4.getText() + "\u001f" + attach + "\u001f" + parseMoney(f3.getText());
                    ClientState.send("mail_send", f1.getText().trim(), b, -1);
                    attach = -1;
                    f2.setText(""); f3.setText(""); f4.setText("");
                }
            }
            case AUCTION -> {
                int t = tabAt(mx, my, 3);
                if (t >= 0) {
                    setTab(t);
                    ClientState.send("ah_search", t == 1 ? "@mine" : t == 2 ? "@bids" : "", "0", -1);
                    return true;
                }
                String q = tab == 1 ? "@mine" : tab == 2 ? "@bids" : f1 != null ? f1.getText() : "";
                if (tab == 0 && in(mx, my, px + 164, py + 20, 50, 12)) { ClientState.send("ah_search", q, "0", -1); return true; }
                if (tab == 1) {
                    for (int k = 0; k < 3; k++) if (in(mx, my, px + 60 + k * 36, py + 47, 32, 12)) { hours = new int[]{12, 24, 48}[k]; return true; }
                    if (in(mx, my, px + 178, py + 87, 84, 12) && attach >= 0) {
                        ClientState.send("ah_post", Integer.toString(attach), parseMoney(f1.getText()) + ";" + parseMoney(f2.getText()) + ";" + hours, -1);
                        attach = -1;
                        f1.setText(""); f2.setText("");
                        return true;
                    }
                }
                List<JsonObject> lots = list(data, "lots");
                int top = tab == 0 ? py + 38 : tab == 1 ? py + 112 : py + 20;
                int rows = tab == 1 ? 4 : tab == 0 ? 7 : 8;
                for (int k = 0; k < Math.min(rows, lots.size()); k++)
                    if (in(mx, my, px + 6, top + k * 22, pw - 12, 20)) { selected = k; if (f2 != null && tab == 0) f2.setText(""); return true; }
                if (selected >= 0 && selected < lots.size()) {
                    JsonObject l = lots.get(selected);
                    String id = Long.toString(l.get("id").getAsLong());
                    if (in(mx, my, px + 214, py + ph - 30, 50, 12)) {
                        if (tab == 1 || l.get("mine").getAsBoolean()) ClientState.send("ah_cancel", id, "", -1);
                        else if (l.get("buyout").getAsLong() > 0) ClientState.send("ah_buyout", id, "", -1);
                        return true;
                    }
                    if (in(mx, my, px + 100, py + ph - 30, 44, 12) && f2 != null) {
                        long amt = parseMoney(f2.getText());
                        ClientState.send("ah_bid", id, Long.toString(amt), -1);
                        return true;
                    }
                }
                if (in(mx, my, px + 20, py + ph - 30, 50, 12)) {
                    int pages = data.has("pages") ? data.get("pages").getAsInt() : 1;
                    int np = Math.max(0, Math.min(pages - 1, page + (mx < px + 40 ? -1 : 1)));
                    ClientState.send("ah_search", q, Integer.toString(np), -1);
                }
            }
            case FLIGHTS -> {
                List<JsonObject> nodes = list(data, "nodes");
                for (int k = 0; k < Math.min(9, nodes.size()); k++)
                    if (in(mx, my, px + 6, py + 22 + k * 20, pw - 12, 18)) {
                        ClientState.send("fly", ClientState.str(nodes.get(k), "id"), "", entity);
                        close();
                        return true;
                    }
            }
            case TRAINER -> {
                List<JsonObject> spells = list(data, "spells");
                for (int k = 0; k < 8; k++) {
                    int idx = page * 8 + k;
                    if (idx >= spells.size()) break;
                    if (in(mx, my, px + 6, py + 22 + k * 22, pw - 12, 20)) { ClientState.send("train", ClientState.str(spells.get(idx), "id"), "", entity); return true; }
                }
                if (pageArrow != 0) page = Math.max(0, page + pageArrow);
            }
            case PTRAIN -> {
                List<JsonObject> rows = list(data, "rows");
                for (int k = 0; k < 8; k++) {
                    int idx = page * 8 + k;
                    if (idx >= rows.size()) break;
                    if (in(mx, my, px + 6, py + 22 + k * 22, pw - 12, 20)) { ClientState.send("prof_learn", ClientState.str(rows.get(idx), "key"), "", entity); return true; }
                }
                if (pageArrow != 0) page = Math.max(0, page + pageArrow);
            }
            case CRAFT -> {
                List<JsonObject> profs = list(data, "profs");
                String sel = ClientState.str(data, "sel");
                for (int i = 0; i < profs.size(); i++)
                    if (in(mx, my, px + 6 + i * 65, py + 16, 62, 12)) { ClientState.send("prof_open", ClientState.str(profs.get(i), "id"), "", -1); return true; }
                List<JsonObject> rec = list(data, "recipes");
                for (int k = 0; k < 7; k++) {
                    int idx = page * 7 + k;
                    if (idx >= rec.size()) break;
                    if (in(mx, my, px + 6, py + 44 + k * 20, pw - 12, 18)) { selected = idx; return true; }
                }
                if (selected >= 0 && selected < rec.size() && in(mx, my, px + pw - 64, py + ph - 15, 56, 12)) {
                    ClientState.send("craft", ClientState.str(rec.get(selected), "id"), "", -1);
                    return true;
                }
                if (in(mx, my, px + 8, py + ph - 15, 56, 12) && !sel.isEmpty()) {
                    if (sel.equals(abandonArmed)) { ClientState.send("prof_abandon", sel, "", -1); abandonArmed = null; }
                    else { abandonArmed = sel; if (client != null && client.player != null) client.player.sendMessage(Text.literal("Click Abandon again to unlearn " + sel.replace('_', ' ') + ". All its skill and recipes will be lost."), false); }
                    return true;
                }
                if (pageArrow != 0) page = Math.max(0, page + pageArrow);
            }
        }
        return true;
    }
    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == GLFW.GLFW_KEY_ESCAPE) { close(); return true; }
        if (key == GLFW.GLFW_KEY_ENTER && mode == Mode.AUCTION && tab == 0 && f1 != null && f1.isFocused()) {
            ClientState.send("ah_search", f1.getText(), "0", -1);
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }
}
