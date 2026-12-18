package dev.saintsandsins.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.saintsandsins.rpg.Calling;
import dev.saintsandsins.rpg.ItemDef;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/** Party member frames down the left side, Need / Greed / Pass roll frames over the action bar, and the group invite. */
public final class PartyHud {
    private PartyHud() {}

    static final int FX = 6, FY = 82, FW = 128, FH = 30, FGAP = 4;
    static final int RW = 230, RH = 30;
    static final int CW = 62, CH = 18;

    static boolean raid() {
        JsonObject p = RpgClient.rpg.has("party") ? RpgClient.rpg.getAsJsonObject("party") : null;
        return p != null && p.has("raid") && p.get("raid").getAsBoolean();
    }

    /** Where each member frame goes: a column per frame for a party, a grid of subgroups (four across) for a raid. */
    static int[][] boxes(List<JsonObject> ms) {
        int[][] out = new int[ms.size()][];
        boolean raid = raid();
        int[] inGroup = new int[8];
        for (int i = 0; i < ms.size(); i++) {
            if (!raid) { out[i] = new int[]{FX, FY + i * (FH + FGAP), FW, FH}; continue; }
            int g = ms.get(i).has("g") ? Math.min(7, ms.get(i).get("g").getAsInt()) : 0;
            int k = inGroup[g]++;
            out[i] = new int[]{FX + (g % 4) * (CW + 3), FY + (g / 4) * (5 * (CH + 2) + 8) + k * (CH + 2), CW, CH};
        }
        return out;
    }

    record RollFrame(int id, ItemStack item, long shown, long ticks) {}
    static final List<RollFrame> ROLLS = new ArrayList<>();
    static String inviteFrom;
    static long inviteAt;

    static void reset() { ROLLS.clear(); inviteFrom = null; }

    static void onUi(String kind, JsonObject o) {
        switch (kind) {
            case "roll" -> ROLLS.add(new RollFrame(o.get("id").getAsInt(), Ui.decode(ClientState.str(o, "item")), System.currentTimeMillis(), o.get("t").getAsLong()));
            case "roll_end" -> { int id = o.get("id").getAsInt(); ROLLS.removeIf(r -> r.id() == id); }
            case "invite" -> { inviteFrom = ClientState.str(o, "from"); inviteAt = System.currentTimeMillis(); }
            default -> {}
        }
    }

    static List<JsonObject> members() {
        List<JsonObject> l = new ArrayList<>();
        JsonObject p = RpgClient.rpg.has("party") ? RpgClient.rpg.getAsJsonObject("party") : null;
        if (p != null && p.has("m")) for (JsonElement e : p.getAsJsonArray("m")) l.add(e.getAsJsonObject());
        return l;
    }

    static void render(DrawContext ctx, TextRenderer tr, MinecraftClient c, int mx, int my) {
        int sw = c.getWindow().getScaledWidth(), sh = c.getWindow().getScaledHeight();
        List<JsonObject> ms = members();
        int[][] bx = boxes(ms);
        for (int i = 0; i < ms.size(); i++) {
            if (bx[i][2] == FW) frame(ctx, tr, c, ms.get(i), bx[i][0], bx[i][1]);
            else cell(ctx, tr, ms.get(i), bx[i][0], bx[i][1]);
        }
        long now = System.currentTimeMillis();
        ROLLS.removeIf(r -> now - r.shown() > r.ticks() * 50 + 2000);
        for (int i = 0; i < ROLLS.size(); i++) {
            int[] b = rollBox(sw, sh, i);
            rollFrame(ctx, tr, ROLLS.get(i), b[0], b[1], mx, my, now);
        }
        if (inviteFrom != null && now - inviteAt > 60_000) inviteFrom = null;
        if (inviteFrom != null) {
            int[] b = inviteBox(sw);
            Ui.panel(ctx, b[0], b[1], b[2], b[3]);
            Ui.small(ctx, tr, inviteFrom + " invites you to join a group.", b[0] + b[2] / 2f, b[1] + 8, 0xFFFFD200, true);
            button(ctx, tr, b[0] + 20, b[1] + 24, 70, "Accept", mx, my);
            button(ctx, tr, b[0] + b[2] - 90, b[1] + 24, 70, "Decline", mx, my);
        }
    }

    static void frame(DrawContext ctx, TextRenderer tr, MinecraftClient c, JsonObject m, int x, int y) {
        boolean on = m.has("on") && m.get("on").getAsBoolean();
        boolean far = on && m.has("far") && m.get("far").getAsBoolean();
        boolean dead = on && m.get("dead").getAsBoolean();
        Ui.panel(ctx, x, y, FW, FH);
        if (on && m.get("id").getAsInt() == ClientState.targetId && ClientState.targetId != -1) ctx.drawBorder(x, y, FW, FH, 0xFFFFFFFF);
        String name = ClientState.str(m, "name") + (m.get("lead").getAsBoolean() ? " (L)" : "");
        ctx.drawText(tr, Hud.trim(tr, name, FW - 30), x + 4, y + 3, !on || far ? 0xFF909090 : 0xFFFFFFFF, true);
        if (!on) { Ui.small(ctx, tr, "Offline", x + 4, y + 16, 0xFF808080, false); return; }
        Ui.small(ctx, tr, Integer.toString(m.get("lv").getAsInt()), x + FW - 6, y + 4, 0xFFFFD200, true);
        if (dead) { Ui.small(ctx, tr, "Dead", x + 4, y + 16, 0xFFC04040, false); return; }
        int alpha = far ? 0x80000000 : 0;
        Ui.bar(ctx, tr, x + 4, y + 13, FW - 8, 8, m.get("hp").getAsDouble(), Math.max(1, m.get("mhp").getAsDouble()), far ? 0xFF406040 : 0xFF22A022,
                m.get("hp").getAsInt() + " / " + m.get("mhp").getAsInt());
        Calling cl = Calling.byId(ClientState.str(m, "cl"));
        double rm = m.get("rm").getAsDouble();
        if (cl != null && rm > 0) Ui.bar(ctx, tr, x + 4, y + 23, FW - 8, 4, m.get("rv").getAsDouble(), rm, cl.resource.color, null);
        if (alpha != 0) ctx.fill(x, y, x + FW, y + FH, 0x40000000);
    }

    /** A compact raid frame: name over a health bar. */
    static void cell(DrawContext ctx, TextRenderer tr, JsonObject m, int x, int y) {
        boolean on = m.has("on") && m.get("on").getAsBoolean();
        boolean far = on && m.has("far") && m.get("far").getAsBoolean();
        boolean dead = on && m.has("dead") && m.get("dead").getAsBoolean();
        ctx.fill(x, y, x + CW, y + CH, 0xC0101010);
        if (on && !dead && m.has("hp")) {
            double f = m.get("hp").getAsDouble() / Math.max(1, m.get("mhp").getAsDouble());
            Calling cl = Calling.byId(ClientState.str(m, "cl"));
            int col = cl != null ? cl.color : 0xFF22A022;
            ctx.fill(x + 1, y + 1, x + 1 + (int) ((CW - 2) * f), y + CH - 1, far ? (col & 0x00FFFFFF) | 0x60000000 : col);
        }
        if (on && m.has("id") && m.get("id").getAsInt() == ClientState.targetId && ClientState.targetId != -1) ctx.drawBorder(x, y, CW, CH, 0xFFFFFFFF);
        else ctx.drawBorder(x, y, CW, CH, 0xFF404040);
        String name = ClientState.str(m, "name");
        Ui.small(ctx, tr, Hud.trim(tr, name, CW - 6), x + 3, y + 3, !on || far ? 0xFF909090 : 0xFFFFFFFF, true);
        if (!on) Ui.small(ctx, tr, "Offline", x + 3, y + 10, 0xFFA0A0A0, false);
        else if (dead) Ui.small(ctx, tr, "Dead", x + 3, y + 10, 0xFFFF5050, false);
    }

    static int[] rollBox(int sw, int sh, int i) { return new int[]{sw / 2 - RW / 2, Hud.barsTop(sh) - 58 - i * (RH + 4)}; }
    static int[] inviteBox(int sw) { return new int[]{sw / 2 - 120, 60, 240, 42}; }

    static void rollFrame(DrawContext ctx, TextRenderer tr, RollFrame r, int x, int y, int mx, int my, long now) {
        Ui.panel(ctx, x, y, RW, RH);
        Ui.item(ctx, tr, r.item(), x + 4, y + 6, 18);
        ItemDef d = RpgClient.def(r.item());
        ctx.drawText(tr, Hud.trim(tr, r.item().getName().getString(), RW - 110), x + 26, y + 5, d != null ? d.quality().color : 0xFFFFFFFF, true);
        double left = Math.max(0, r.ticks() * 50 - (now - r.shown())) / (r.ticks() * 50.0);
        ctx.fill(x + 26, y + 19, x + 26 + (int) ((RW - 110) * left), y + 23, 0xFFE0B020);
        String[] lab = {"Need", "Greed", "Pass"};
        for (int k = 0; k < 3; k++) button(ctx, tr, x + RW - 80 + k * 26, y + 9, 24, lab[k], mx, my);
        if (in(mx, my, x + 4, y + 6, 18, 18) && !r.item().isEmpty()) Ui.itemTooltip(ctx, tr, r.item(), mx, my, true);
    }

    static void button(DrawContext ctx, TextRenderer tr, int x, int y, int w, String label, int mx, int my) {
        boolean h = in(mx, my, x, y, w, 12);
        ctx.fill(x, y, x + w, y + 12, h ? 0xFF5A4418 : 0xFF3A2C10);
        ctx.drawBorder(x, y, w, 12, Ui.GOLD);
        Ui.small(ctx, tr, label, x + w / 2f, y + 3, 0xFFFFFFFF, true);
    }

    static boolean in(double mx, double my, int x, int y, int w, int h) { return mx >= x && my >= y && mx < x + w && my < y + h; }

    /** A click in scaled coordinates; true if a party frame, roll or invite used it. */
    static boolean click(MinecraftClient c, double mx, double my) {
        int sw = c.getWindow().getScaledWidth(), sh = c.getWindow().getScaledHeight();
        if (inviteFrom != null) {
            int[] b = inviteBox(sw);
            if (in(mx, my, b[0] + 20, b[1] + 24, 70, 12)) { ClientState.send("party_accept", "", "", -1); inviteFrom = null; return true; }
            if (in(mx, my, b[0] + b[2] - 90, b[1] + 24, 70, 12)) { ClientState.send("party_decline", "", "", -1); inviteFrom = null; return true; }
        }
        String[] what = {"need", "greed", "pass"};
        for (int i = 0; i < ROLLS.size(); i++) {
            int[] b = rollBox(sw, sh, i);
            for (int k = 0; k < 3; k++)
                if (in(mx, my, b[0] + RW - 80 + k * 26, b[1] + 9, 24, 12)) {
                    ClientState.send("roll", Integer.toString(ROLLS.get(i).id()), what[k], -1);
                    ROLLS.remove(i);
                    return true;
                }
        }
        List<JsonObject> ms = members();
        int[][] bx = boxes(ms);
        for (int i = 0; i < ms.size(); i++) {
            if (!in(mx, my, bx[i][0], bx[i][1], bx[i][2], bx[i][3])) continue;
            JsonObject m = ms.get(i);
            if (m.has("id") && m.get("id").getAsInt() >= 0 && c.world != null) {
                Entity e = c.world.getEntityById(m.get("id").getAsInt());
                if (e instanceof LivingEntity le) Controls.setTarget(le);
            }
            return true;
        }
        return false;
    }
}
