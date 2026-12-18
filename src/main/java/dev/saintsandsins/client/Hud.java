package dev.saintsandsins.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.saintsandsins.Faction;
import dev.saintsandsins.Sin;
import dev.saintsandsins.npc.CorinthioNpcEntity;
import dev.saintsandsins.rpg.AbilityDef;
import dev.saintsandsins.rpg.Calling;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.PlayerSkinDrawer;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Vector4f;

/**
 * The MMO HUD: player and target frames with portraits, the action bar with cooldowns, the experience bar,
 * the micro-menu, the cast bar, buffs and debuffs, error messages, floating combat text and the quest tracker.
 * Minecraft's own hotbar, hearts, hunger and XP bar are hidden in Corinthio.
 */
public final class Hud {
    private Hud() {}

    static final int GOLD = Ui.GOLD, BG = 0xB0100C08;
    static final int BTN = 22, GAP = 2;

    static void render(DrawContext ctx, RenderTickCounter tc) {
        MinecraftClient c = MinecraftClient.getInstance();
        if (Cine.active) { Cine.render(ctx); return; }
        if (!ClientState.active || c.player == null || c.options.hudHidden || c.getDebugHud().shouldShowDebugHud()) return;
        TextRenderer tr = c.textRenderer;
        playerFrame(ctx, tr, c);
        targetFrame(ctx, tr, c);
        actionBar(ctx, tr, c);
        castBar(ctx, tr);
        floatingText(ctx, tr, c);
        messages(ctx, tr);
        tracker(ctx, tr, c);
        int sw = c.getWindow().getScaledWidth(), sh = c.getWindow().getScaledHeight();
        PartyHud.render(ctx, tr, c, (int) (c.mouse.getX() * sw / c.getWindow().getWidth()), (int) (c.mouse.getY() * sh / c.getWindow().getHeight()));
    }

    // ------------------------------------------------------------------ unit frames

    private static void playerFrame(DrawContext ctx, TextRenderer tr, MinecraftClient c) {
        int x = 6, y = 6, w = 168, h = 46;
        boolean combat = RpgClient.inCombat();
        Ui.panel(ctx, x, y, w, h);
        if (combat) ctx.drawBorder(x, y, w, h, 0xFFC03030);
        // portrait
        int px = x + 4, py = y + 4, ps = 38;
        ctx.fill(px - 1, py - 1, px + ps + 1, py + ps + 1, 0xFF000000);
        if (c.player instanceof AbstractClientPlayerEntity ap) PlayerSkinDrawer.draw(ctx, ap.getSkinTextures(), px, py, ps);
        levelBadge(ctx, tr, px - 2, py + ps - 9, RpgClient.level(), 0xFFFFD200);
        // name, calling, faction
        int tx = px + ps + 5, bw = w - ps - 14;
        Calling cl = RpgClient.calling();
        ctx.drawText(tr, trim(tr, c.player.getName().getString(), bw - 40), tx, y + 5, 0xFFFFFFFF, true);
        Faction f = Faction.byId(ClientState.str(ClientState.sync, "faction"));
        Sin sin = Sin.byId(ClientState.str(ClientState.sync, "sin"));
        String sub = (cl != null ? cl.displayName : "No calling") + (f != null ? " · " + f.displayName : "") + (sin != null ? " (" + sin.displayName + ")" : "");
        Ui.small(ctx, tr, trim(tr, sub, (int) ((bw) * 1.45)), tx, y + 15, f != null ? f.color : 0xFFAAAAAA, false);
        Ui.bar(ctx, tr, tx, y + 22, bw, 9, c.player.getHealth(), c.player.getMaxHealth(), 0xFF22A022,
                Math.round(c.player.getHealth()) + " / " + Math.round(c.player.getMaxHealth()));
        JsonObject res = RpgClient.rpg.has("res") ? RpgClient.rpg.getAsJsonObject("res") : null;
        if (res != null && cl != null) {
            double v = res.get("v").getAsDouble(), m = res.get("m").getAsDouble();
            Ui.bar(ctx, tr, tx, y + 34, bw, 7, v, m, cl.resource.color, Math.round(v) + " / " + Math.round(m));
        }
        auras(ctx, tr, RpgClient.rpg.has("me") ? RpgClient.rpg.getAsJsonArray("me") : null, x + 2, y + h + 3, false);
    }

    private static void targetFrame(DrawContext ctx, TextRenderer tr, MinecraftClient c) {
        Entity t = ClientState.targetId == -1 ? null : c.world.getEntityById(ClientState.targetId);
        if (!(t instanceof LivingEntity le)) return;
        int x = 182, y = 6, w = 168, h = 46;
        Ui.panel(ctx, x, y, w, h);
        int ps = 38, px = x + w - ps - 4, py = y + 4;
        ctx.fill(px - 1, py - 1, px + ps + 1, py + ps + 1, 0xFF000000);
        ctx.fill(px, py, px + ps, py + ps, 0xFF1C2028);
        if (le instanceof AbstractClientPlayerEntity ap) PlayerSkinDrawer.draw(ctx, ap.getSkinTextures(), px, py, ps);
        else {
            float size = 30f / Math.max(le.getHeight(), le.getWidth() * 1.2f);
            ctx.enableScissor(px, py, px + ps, py + ps);
            InventoryScreen.drawEntity(ctx, px, py, px + ps, py + ps, (int) Math.max(4, size), 0.0625f, px + ps / 2f, py + ps / 2f, le);
            ctx.disableScissor();
        }
        JsonObject tg = RpgClient.rpg.has("tg") ? RpgClient.rpg.getAsJsonObject("tg") : null;
        int lv = tg != null && tg.get("id").getAsInt() == le.getId() ? tg.get("lv").getAsInt() : 0;
        boolean mine = tg != null && tg.get("id").getAsInt() == le.getId();
        boolean boss = mine && tg.has("boss"), elite = mine && tg.has("elite");
        if (boss || elite) ctx.drawBorder(px - 2, py - 2, ps + 4, ps + 4, boss ? 0xFFFF4040 : GOLD);
        levelBadge(ctx, tr, px + ps - 12, py + ps - 9, boss ? 999 : lv, boss ? 0xFFFF2020 : levelColor(lv));
        String name = le instanceof CorinthioNpcEntity n ? n.npcName() : le.getDisplayName().getString();
        String sub = le instanceof CorinthioNpcEntity n ? "<" + n.npcTitle() + ">" : le instanceof PlayerEntity ? "Player" : le instanceof Monster ? "Hostile" : "Beast";
        if (boss) sub = "Boss"; else if (elite) sub = "Elite " + sub;
        if (tg != null && tg.get("id").getAsInt() == le.getId() && tg.has("tap")) sub = "Tapped";
        boolean hostile = Controls.isHostile(le);
        boolean tapped = tg != null && tg.get("id").getAsInt() == le.getId() && tg.has("tap");
        int nameColor = tapped ? 0xFF9D9D9D : hostile ? 0xFFFF4040 : le instanceof CorinthioNpcEntity || le instanceof PlayerEntity ? 0xFF40E040 : 0xFFFFE040;
        int bx = x + 5, bw = w - ps - 14;
        ctx.drawText(tr, trim(tr, name, bw), bx, y + 5, nameColor, true);
        Ui.small(ctx, tr, sub, bx, y + 15, 0xFFB0A890, false);
        Ui.bar(ctx, tr, bx, y + 22, bw, 9, le.getHealth(), le.getMaxHealth(), 0xFF22A022,
                Math.round(le.getHealth()) + " / " + Math.round(le.getMaxHealth()) + "  (" + Math.round(100 * le.getHealth() / Math.max(1, le.getMaxHealth())) + "%)");
        // combo points on this target
        if (RpgClient.calling() == Calling.FOOTPAD && RpgClient.rpg.has("ct") && RpgClient.rpg.get("ct").getAsInt() == le.getId()) {
            int cp = RpgClient.rpg.get("combo").getAsInt();
            for (int i = 0; i < 5; i++) {
                int cx = bx + i * 11, cy = y + 35;
                ctx.fill(cx, cy, cx + 8, cy + 6, 0xFF000000);
                ctx.fill(cx + 1, cy + 1, cx + 7, cy + 5, i < cp ? 0xFFE04020 : 0xFF302018);
            }
        }
        auras(ctx, tr, tg != null && tg.get("id").getAsInt() == le.getId() ? tg.getAsJsonArray("auras") : null, x + 2, y + h + 3, true);
    }

    /** Level colour against yours: grey (no reward), green, yellow (even), orange, red. */
    static int levelColor(int lv) {
        if (lv <= 0) return 0xFFFFFFFF;
        int me = RpgClient.level(), d = lv - me;
        if (lv <= dev.saintsandsins.rpg.MobLevels.grayLevel(me)) return 0xFF9D9D9D;
        if (d >= 5) return 0xFFFF2020;
        if (d >= 3) return 0xFFFF8040;
        if (d >= -2) return 0xFFFFFF00;
        return 0xFF40C040;
    }

    private static void levelBadge(DrawContext ctx, TextRenderer tr, int x, int y, int lv, int color) {
        String s = lv <= 0 ? "-" : lv >= RpgClient.level() + 10 ? "??" : Integer.toString(lv);
        int w = Math.max(14, tr.getWidth(s) + 4);
        ctx.fill(x, y, x + w, y + 11, 0xFF000000);
        ctx.drawBorder(x, y, w, 11, GOLD);
        ctx.drawText(tr, s, x + (w - tr.getWidth(s)) / 2, y + 2, color, true);
    }

    private static void auras(DrawContext ctx, TextRenderer tr, JsonArray list, int x, int y, boolean debuffsFirst) {
        if (list == null) return;
        int i = 0;
        for (JsonElement el : list) {
            JsonObject a = el.getAsJsonObject();
            int ax = x + (i % 10) * 17, ay = y + (i / 10) * 20;
            boolean debuff = a.get("d").getAsBoolean();
            ctx.fill(ax, ay, ax + 16, ay + 16, 0xFF000000);
            ctx.drawBorder(ax, ay, 16, 16, debuff ? 0xFFC02020 : 0xFF404040);
            ItemStack icon = RpgClient.stackOf(ClientState.str(a, "i"));
            ctx.getMatrices().push();
            ctx.getMatrices().translate(ax + 1, ay + 1, 0);
            ctx.getMatrices().scale(0.875f, 0.875f, 1);
            ctx.drawItemWithoutEntity(icon, 0, 0);
            ctx.getMatrices().pop();
            double left = a.get("l").getAsDouble() / 20.0;
            Ui.small(ctx, tr, left >= 60 ? Math.round(left / 60) + "m" : Math.round(left) + "", ax + 8, ay + 17, 0xFFFFFFFF, true);
            i++;
            if (i >= 20) break;
        }
    }

    // ------------------------------------------------------------------ action bar, XP bar, micro-menu

    static int barX(DrawContext ctx) { return ctx.getScaledWindowWidth() / 2 - (12 * (BTN + GAP)) / 2; }
    static int barY(DrawContext ctx) { return ctx.getScaledWindowHeight() - BTN - 12; }

    static final int ROW = BTN + GAP + 8;

    /** The extra bars sit above the main bar: Bottom Left (slots 61-72), then Bottom Right (49-60). They show once anything is on them, or while a window is open so you can drag onto them. */
    static boolean showExtra(int first) {
        if (MinecraftClient.getInstance().currentScreen instanceof WindowsScreen) return true;
        for (int i = 0; i < 12; i++) if (!RpgClient.bar(first + i).isEmpty()) return true;
        return false;
    }

    /** The visible bar rows, bottom first: {first slot (-1 = the main bar), y}. */
    static java.util.List<int[]> rows(int sh) {
        java.util.List<int[]> l = new java.util.ArrayList<>();
        int y = sh - BTN - 12;
        l.add(new int[]{-1, y});
        if (showExtra(60)) { y -= ROW; l.add(new int[]{60, y}); }
        if (showExtra(48)) { y -= ROW; l.add(new int[]{48, y}); }
        return l;
    }

    /** The top of the action bars, for whatever sits above them. */
    static int barsTop(int sh) { var r = rows(sh); return r.get(r.size() - 1)[1]; }

    /** The key bound to a button, shortened to fit on it. */
    static String keyLabel(net.minecraft.client.option.KeyBinding kb) {
        if (kb == null || kb.isUnbound()) return "";
        String s = kb.getBoundKeyLocalizedText().getString().replace("Keypad ", "N").replace("Mouse Button ", "M").replace("Button ", "M");
        return s.length() > 3 ? s.substring(0, 3) : s;
    }

    static net.minecraft.client.option.KeyBinding keyOf(int first, int i) {
        return first == -1 ? ClientMod.actionButton[i] : first == 60 ? ClientMod.bottomLeft[i] : ClientMod.bottomRight[i];
    }

    /** The action slot under a GUI position, or -1. */
    static int barSlotAt(int sw, int sh, double mx, double my) {
        int x0 = sw / 2 - (12 * (BTN + GAP)) / 2;
        for (int[] r : rows(sh)) {
            if (my < r[1] || my >= r[1] + BTN) continue;
            int i = (int) Math.floor((mx - x0) / (BTN + GAP));
            if (i < 0 || i >= 12 || mx - x0 - i * (BTN + GAP) >= BTN) return -1;
            return r[0] == -1 ? RpgClient.mainSlot(i) : r[0] + i;
        }
        return -1;
    }

    /** The page arrows left of the main bar: +1 (up), -1 (down) or 0. */
    static int pageArrowAt(int sw, int sh, double mx, double my) {
        int px = sw / 2 - (12 * (BTN + GAP)) / 2 - 19, y0 = sh - BTN - 12;
        if (mx < px || mx >= px + 12) return 0;
        if (my >= y0 - 1 && my < y0 + 8) return 1;
        if (my >= y0 + BTN - 8 && my < y0 + BTN + 1) return -1;
        return 0;
    }

    static final String[] MICRO = {"Character (C)", "Spellbook (P)", "Talents (N)", "Quest Log (L)", "Bags (B)", "Professions (K)", "Game Menu (Esc)"};
    static final String[] MICRO_ICONS = {"minecraft:leather_chestplate", "minecraft:enchanted_book", "minecraft:experience_bottle", "minecraft:writable_book", "minecraft:bundle", "minecraft:iron_pickaxe", "minecraft:compass"};

    static int microAt(int sw, int sh, double mx, double my) {
        int x0 = sw / 2 + (12 * (BTN + GAP)) / 2 + 8, y0 = sh - BTN - 12;
        if (my < y0 || my >= y0 + BTN) return -1;
        int i = (int) Math.floor((mx - x0) / 18);
        if (i < 0 || i >= MICRO.length || mx - x0 - i * 18 >= 16) return -1;
        return i;
    }

    private static void actionBar(DrawContext ctx, TextRenderer tr, MinecraftClient c) {
        int sw = ctx.getScaledWindowWidth(), sh = ctx.getScaledWindowHeight();
        int x0 = barX(ctx), y0 = barY(ctx), bw = 12 * (BTN + GAP) - GAP;
        double gcd = RpgClient.gcdLeft();
        double res = RpgClient.resource();
        double mx = c.mouse.getX() * sw / c.getWindow().getWidth(), my = c.mouse.getY() * sh / c.getWindow().getHeight();
        int hover = c.currentScreen == null || c.currentScreen instanceof WindowsScreen ? barSlotAt(sw, sh, mx, my) : -1;
        for (int[] row : rows(sh)) {
            int ry = row[1];
            if (row[0] == -1) Ui.panel(ctx, x0 - 5, ry - 5, bw + 10, BTN + 17);
            else Ui.panel(ctx, x0 - 3, ry - 3, bw + 6, BTN + 6);
            for (int i = 0; i < 12; i++) {
                int slot = row[0] == -1 ? RpgClient.mainSlot(i) : row[0] + i;
                button(ctx, tr, slot, x0 + i * (BTN + GAP), ry, slot == hover, keyLabel(keyOf(row[0], i)), gcd, res);
            }
        }
        // page number and arrows, left of the main bar
        int px = x0 - 19;
        Ui.panel(ctx, px - 3, y0 - 5, 17, BTN + 10);
        int pa = c.currentScreen == null || c.currentScreen instanceof WindowsScreen ? pageArrowAt(sw, sh, mx, my) : 0;
        ctx.drawText(tr, "\u25B2", px + 2, y0, pa == 1 ? 0xFFFFE080 : 0xFFB0A070, true);
        String pg = RpgClient.stealthed() && RpgClient.page == 0 ? "S" : Integer.toString(RpgClient.page + 1);
        ctx.drawText(tr, pg, px + 6 - tr.getWidth(pg) / 2, y0 + 7, 0xFFFFFFFF, true);
        ctx.drawText(tr, "\u25BC", px + 2, y0 + BTN - 8, pa == -1 ? 0xFFFFE080 : 0xFFB0A070, true);
        // experience
        int xy = y0 + BTN + 4;
        int lv = RpgClient.level();
        double xp = RpgClient.rpg.has("xp") ? RpgClient.rpg.get("xp").getAsDouble() : 0, next = RpgClient.rpg.has("next") ? RpgClient.rpg.get("next").getAsDouble() : 1;
        ctx.fill(x0 - 1, xy - 1, x0 + bw + 1, xy + 5, 0xFF000000);
        double rest = RpgClient.rpg.has("rest") ? RpgClient.rpg.get("rest").getAsDouble() : 0;
        if (rest > 0 && next > 0) ctx.fill(x0, xy, x0 + (int) Math.round(bw * Math.min(1, (xp + rest) / next)), xy + 4, 0xFF3A5ED0);   // rested: shaded ahead of the bar
        ctx.fill(x0, xy, x0 + (int) Math.round(bw * Math.min(1, next > 0 ? xp / next : 1)), xy + 4, rest > 0 ? 0xFF4A7CF0 : 0xFF8A3CD0);
        for (int k = 1; k < 10; k++) ctx.fill(x0 + bw * k / 10, xy, x0 + bw * k / 10 + 1, xy + 4, 0x90000000);
        if (my >= xy - 2 && my <= xy + 6 && mx >= x0 && mx <= x0 + bw)
            Ui.tooltip(ctx, tr, java.util.List.of(new Ui.Row(net.minecraft.text.Text.literal(next > 0 ? "XP: " + (long) xp + " / " + (long) next + "  (level " + lv + ")" + (rest > 0 ? "  Rested: " + (long) rest : "") : "Maximum level"), null)), (int) mx, (int) my - 14, null, false, 0);
        // micro-menu
        int mx0 = x0 + bw + 13;
        Ui.panel(ctx, mx0 - 5, y0 - 5, MICRO.length * 18 + 8, BTN + 10);
        int mh = c.currentScreen == null || c.currentScreen instanceof WindowsScreen ? microAt(sw, sh, mx, my) : -1;
        for (int i = 0; i < MICRO.length; i++) {
            int x = mx0 + i * 18;
            Ui.slot(ctx, x, y0 + 2, 16, i == mh ? 0xFFFFE080 : 0xFF6A5A30);
            ctx.getMatrices().push(); ctx.getMatrices().translate(x + 1, y0 + 3, 0); ctx.getMatrices().scale(0.875f, 0.875f, 1);
            ctx.drawItemWithoutEntity(RpgClient.stackOf(MICRO_ICONS[i]), 0, 0);
            ctx.getMatrices().pop();
        }
        if (hover >= 0 && c.currentScreen == null) {
            String e = RpgClient.bar(hover);
            if (e.startsWith("a:") && RpgClient.abilities.containsKey(e.substring(2)))
                Ui.tooltip(ctx, tr, Ui.abilityRows(RpgClient.abilities.get(e.substring(2))), (int) mx, (int) my - 40, null, false, 0);
            else if (!e.isEmpty()) {
                int slot = findBagItem(c, e);
                if (slot >= 0) Ui.itemTooltip(ctx, tr, dev.saintsandsins.rpg.Bags.get(c.player, slot), (int) mx, (int) my - 40, false);
            }
        }
        if (mh >= 0 && c.currentScreen == null)
            Ui.tooltip(ctx, tr, java.util.List.of(new Ui.Row(net.minecraft.text.Text.literal(MICRO[mh]), null)), (int) mx, (int) my - 20, null, false, 0);
    }

    /** One action button: icon, count, tints, cooldown sweep and its key. */
    private static void button(DrawContext ctx, TextRenderer tr, int slot, int x, int y0, boolean hovered, String key, double gcd, double res) {
        String e = RpgClient.bar(slot);
        Ui.slot(ctx, x, y0, BTN, hovered ? 0xFFFFE080 : 0xFF6A5A30);
        int keyColor = 0xFFD0D0D0;
        if (!e.isEmpty()) {
            ItemStack icon = RpgClient.icon(e);
            ctx.drawItemWithoutEntity(icon, x + 3, y0 + 3);
            AbilityDef a = e.startsWith("a:") ? RpgClient.abilities.get(e.substring(2)) : null;
            double cd = 0, total = 1;
            if (a != null) {
                double own = RpgClient.cooldownLeft(a.id());
                if (own > 0) { cd = own; total = a.cooldown() * 20; }
                if (a.gcd() && gcd > cd) { cd = gcd; total = RpgClient.calling() != null && RpgClient.calling().resource == Calling.Resource.ENERGY ? 20 : 30; }
                if (RpgClient.outOfRange(a)) keyColor = 0xFFFF3030;   // the hotkey turns red out of range, as in the classic game
                if (a.cost() > res) ctx.fill(x + 1, y0 + 1, x + BTN - 1, y0 + BTN - 1, 0x803040C0);
            } else {
                int n = RpgClient.count(e);
                if (n == 0) ctx.fill(x + 1, y0 + 1, x + BTN - 1, y0 + BTN - 1, 0xA0000000);
                if (n > 1) { ctx.getMatrices().push(); ctx.getMatrices().translate(0, 0, 250);
                    ctx.drawText(tr, Integer.toString(n), x + BTN - 2 - tr.getWidth(Integer.toString(n)), y0 + BTN - 9, 0xFFFFFFFF, true);
                    ctx.getMatrices().pop(); }
                String id = e.substring(2);
                var def = RpgClient.items.get(id);
                if (def != null && def.use() != null) {
                    String grp = def.use().has("cooldown_group") ? def.use().get("cooldown_group").getAsString() : id;
                    double own = RpgClient.cooldownLeft("item:" + grp);
                    if (own > 0) { cd = own; total = def.use().has("cooldown") ? def.use().get("cooldown").getAsDouble() * 20 : own; }
                }
            }
            if (cd > 0) {
                int hgt = (int) Math.round((BTN - 2) * Math.min(1, cd / Math.max(1, total)));
                ctx.getMatrices().push(); ctx.getMatrices().translate(0, 0, 220);
                ctx.fill(x + 1, y0 + BTN - 1 - hgt, x + BTN - 1, y0 + BTN - 1, 0xB0000000);
                if (cd > 30) {
                    double s = cd / 20;
                    String t = s >= 60 ? Math.round(s / 60) + "m" : Integer.toString((int) Math.ceil(s));
                    ctx.drawText(tr, t, x + (BTN - tr.getWidth(t)) / 2, y0 + 7, 0xFFFFE060, true);
                }
                ctx.getMatrices().pop();
            }
        }
        ctx.getMatrices().push(); ctx.getMatrices().translate(0, 0, 260);
        Ui.small(ctx, tr, key, x + 2, y0 + 2, keyColor, false);
        ctx.getMatrices().pop();
    }

    static int findBagItem(MinecraftClient c, String e) {
        for (int i : dev.saintsandsins.rpg.Bags.order(c.player)) {
            ItemStack s = dev.saintsandsins.rpg.Bags.get(c.player, i);
            if (s.isEmpty()) continue;
            String id = s.get(dev.saintsandsins.rpg.RpgContent.ITEM_ID);
            if (e.startsWith("i:") ? e.substring(2).equals(id) : id == null && net.minecraft.registry.Registries.ITEM.getId(s.getItem()).toString().equals(e.substring(2))) return i;
        }
        return -1;
    }

    /** A click on the HUD with no window open. Returns true if it was used. */
    static boolean click(MinecraftClient c, double wx, double wy) {
        int sw = c.getWindow().getScaledWidth(), sh = c.getWindow().getScaledHeight();
        double mx = wx * sw / c.getWindow().getWidth(), my = wy * sh / c.getWindow().getHeight();
        int b = barSlotAt(sw, sh, mx, my);
        if (b >= 0) { RpgClient.barPress(b); return true; }
        int pa = pageArrowAt(sw, sh, mx, my);
        if (pa != 0) { RpgClient.turnPage(pa); return true; }
        int m = microAt(sw, sh, mx, my);
        if (m >= 0) { micro(c, m); return true; }
        return PartyHud.click(c, mx, my);
    }

    static void micro(MinecraftClient c, int m) {
        switch (m) {
            case 0 -> WindowsScreen.toggle(WindowsScreen.Panel.CHARACTER);
            case 1 -> WindowsScreen.toggle(WindowsScreen.Panel.SPELLBOOK);
            case 2 -> WindowsScreen.toggle(WindowsScreen.Panel.TALENTS);
            case 3 -> c.setScreen(new QuestLogScreen());
            case 4 -> WindowsScreen.toggle(WindowsScreen.Panel.BAGS);
            case 5 -> { if (c.currentScreen instanceof ServiceScreen) c.setScreen(null); else ClientState.send("prof_open", "", "", -1); }
            default -> c.setScreen(new net.minecraft.client.gui.screen.GameMenuScreen(true));
        }
    }

    // ------------------------------------------------------------------ cast bar, messages, floating text

    private static void castBar(DrawContext ctx, TextRenderer tr) {
        if (!RpgClient.rpg.has("cast")) return;
        JsonObject cast = RpgClient.rpg.getAsJsonObject("cast");
        double total = cast.get("t").getAsDouble(), left = RpgClient.ticksLeft(cast, "l");
        if (left <= 0) return;
        int w = 180, x = ctx.getScaledWindowWidth() / 2 - w / 2, y = barsTop(ctx.getScaledWindowHeight()) - 34;
        Ui.panel(ctx, x - 3, y - 3, w + 6, 16);
        Ui.bar(ctx, tr, x, y, w, 10, total - left, total, 0xFFE0A020, null);
        String n = ClientState.str(cast, "n");
        ctx.drawText(tr, n, x + (w - tr.getWidth(n)) / 2, y + 1, 0xFFFFFFFF, true);
        String s = String.format("%.1f", left / 20);
        Ui.small(ctx, tr, s, x + w - 4 - tr.getWidth(s) * 0.67f, y + 3, 0xFFFFFFFF, false);
    }

    private static void messages(DrawContext ctx, TextRenderer tr) {
        long now = System.currentTimeMillis();
        int y = ctx.getScaledWindowHeight() / 5, cx = ctx.getScaledWindowWidth() / 2;
        for (RpgClient.Msg m : RpgClient.errors) {
            int alpha = (int) Math.max(0, Math.min(255, 255 * (3000 - (now - m.at())) / 1000.0));
            if (alpha < 8) continue;
            ctx.drawText(tr, m.text(), cx - tr.getWidth(m.text()) / 2, y, (alpha << 24) | 0xFF2020, true);
            y += 11;
        }
        zoneText(ctx, tr, now, cx);
        breathBar(ctx, tr, cx);
        // worn gear: yellow below a quarter, red when something is broken (the classic armour figure)
        if (RpgClient.rpg.has("dur")) {
            int dur = RpgClient.rpg.get("dur").getAsInt();
            if (dur < 25) {
                String s = dur <= 0 ? "Some of your equipment is broken!" : "Your equipment is badly damaged.";
                int w = ctx.getScaledWindowWidth();
                Ui.small(ctx, tr, s, w - 8 - tr.getWidth(s) * 0.67f, ctx.getScaledWindowHeight() / 2f, dur <= 0 ? 0xFFFF3030 : 0xFFFFD200, false);
            }
        }
        if (now - RpgClient.levelUpAt < 4000) {
            float a = Math.max(0, Math.min(1, (4000 - (now - RpgClient.levelUpAt)) / 1000f));
            int alpha = (int) (a * 255);
            if (alpha > 8) {
                String s = "Level " + RpgClient.levelUpTo;
                ctx.getMatrices().push();
                ctx.getMatrices().translate(cx, ctx.getScaledWindowHeight() / 3f, 0);
                ctx.getMatrices().scale(2.5f, 2.5f, 1);
                ctx.drawText(tr, s, -tr.getWidth(s) / 2, 0, (alpha << 24) | 0xFFD200, true);
                ctx.getMatrices().pop();
                String t = "You have reached level " + RpgClient.levelUpTo + "!";
                ctx.drawText(tr, t, cx - tr.getWidth(t) / 2, (int) (ctx.getScaledWindowHeight() / 3f + 26), (alpha << 24) | 0xFFFFFF, true);
            }
        }
    }

    // ------------------------------------------------------------------ zone text (WoW colours)

    private static String lastZoneKey = "";
    private static long zoneAt = -100000;

    /** WoW's zone colours: sanctuary blue, friendly green, hostile red, contested orange, otherwise yellow. */
    static int zoneColor(String st) {
        return switch (st) {
            case "SANCTUARY" -> 0x69CCF0; case "FRIENDLY" -> 0x40FF40; case "HOSTILE" -> 0xFF2020; case "CONTESTED" -> 0xFF9A1A;
            default -> 0xFFD200;
        };
    }

    /** The classic breath bar: a minute of air, shown while it is less than full. */
    private static void breathBar(DrawContext ctx, TextRenderer tr, int cx) {
        var pl = net.minecraft.client.MinecraftClient.getInstance().player;
        if (pl == null) return;
        int air = pl.getAir(), max = 1200;
        if (!pl.isSubmergedInWater() && air > 0) return;   // shown under water only, as in the classic game
        float f = Math.max(0, Math.min(1, air / (float) max));
        int w = 180, x = cx - w / 2, y = ctx.getScaledWindowHeight() / 6 + 40;
        ctx.fill(x - 1, y - 1, x + w + 1, y + 13, 0xFF000000);
        ctx.fill(x, y, x + w, y + 12, 0xFF202838);
        ctx.fill(x, y, x + (int) (w * f), y + 12, 0xFF3A7CFF);
        String t = air <= 0 ? "Drowning!" : "Breath";
        ctx.drawText(tr, t, cx - tr.getWidth(t) / 2, y + 2, air <= 0 ? 0xFFFF5050 : 0xFFFFFFFF, true);
    }

    private static void zoneText(DrawContext ctx, TextRenderer tr, long now, int cx) {
        var r = RpgClient.rpg;
        if (r == null || !r.has("zone")) return;
        String zone = r.get("zone").getAsString(), sub = r.get("sub").getAsString(), st = r.get("zst").getAsString();
        String fac = r.has("zfac") ? r.get("zfac").getAsString() : "";
        String key = zone + "|" + sub;
        if (!key.equals(lastZoneKey)) {
            // a new zone shows the big title; a new subzone inside the same zone shows only the smaller line
            if (lastZoneKey.isEmpty() || !lastZoneKey.startsWith(zone + "|") || !sub.isEmpty()) zoneAt = now;
            lastZoneKey = key;
        }
        int col = zoneColor(st);
        // the always-on label, top centre
        String label = sub.isEmpty() ? zone : sub;
        // below any boss bars (each takes 19 px), as WoW keeps the zone name clear of boss frames
        int bars = ((dev.saintsandsins.mixin.BossBarHudAccessor) net.minecraft.client.MinecraftClient.getInstance().inGameHud.getBossBarHud()).sas$bossBars().size();
        ctx.drawText(tr, label, cx - tr.getWidth(label) / 2, bars == 0 ? 4 : 12 + Math.min(bars, 3) * 19, 0xFF000000 | col, true);
        long age = now - zoneAt;
        if (age > 5000) return;
        int alpha = (int) (255 * Math.max(0, Math.min(1, Math.min(age / 400f, (5000 - age) / 1200f))));
        if (alpha < 8) return;
        float y = ctx.getScaledWindowHeight() / 4.2f;
        String big = sub.isEmpty() ? zone : sub;
        ctx.getMatrices().push();
        ctx.getMatrices().translate(cx, y, 0);
        ctx.getMatrices().scale(2.2f, 2.2f, 1);
        ctx.drawText(tr, big, -tr.getWidth(big) / 2, 0, (alpha << 24) | col, true);
        ctx.getMatrices().pop();
        String small = (sub.isEmpty() ? "" : zone) + (switch (st) {
            case "SANCTUARY" -> (sub.isEmpty() ? "" : "  ") + "(Sanctuary)";
            case "CONTESTED" -> (sub.isEmpty() ? "" : "  ") + "(Contested Territory)";
            case "HOSTILE", "FRIENDLY" -> fac.isEmpty() ? "" : (sub.isEmpty() ? "" : "  ") + "(" + fac + " Territory)";
            default -> "";
        });
        if (!small.isEmpty()) ctx.drawText(tr, small, cx - tr.getWidth(small) / 2, (int) (y + 22), (alpha << 24) | col, true);
    }

    // floating combat text: entity positions projected with last frame's camera
    private static final Matrix4f VIEW = new Matrix4f(), PROJ = new Matrix4f();
    private static Vec3d camPos = Vec3d.ZERO;

    static void captureCamera(WorldRenderContext wc) {
        VIEW.set(wc.positionMatrix());
        PROJ.set(wc.projectionMatrix());
        camPos = wc.camera().getPos();
    }

    private static float[] project(DrawContext ctx, Vec3d p) {
        Vector4f v = new Vector4f((float) (p.x - camPos.x), (float) (p.y - camPos.y), (float) (p.z - camPos.z), 1f);
        VIEW.transform(v);
        PROJ.transform(v);
        if (v.w <= 0.05f) return null;
        float nx = v.x / v.w, ny = v.y / v.w;
        return new float[]{(nx + 1) / 2 * ctx.getScaledWindowWidth(), (1 - ny) / 2 * ctx.getScaledWindowHeight()};
    }

    private static void floatingText(DrawContext ctx, TextRenderer tr, MinecraftClient c) {
        long now = System.currentTimeMillis();
        for (RpgClient.Fct f : RpgClient.fct) {
            Entity e = c.world.getEntityById(f.entity());
            if (e == null) continue;
            float t = (now - f.at()) / 1400f;
            float[] s = project(ctx, e.getLerpedPos(1f).add(0, e.getHeight() + 0.3, 0));
            if (s == null) continue;
            int alpha = (int) (255 * Math.max(0, Math.min(1, (1 - t) * 2)));
            if (alpha < 8) continue;
            float scale = f.crit() ? 1.6f - Math.min(0.4f, t * 2) : 1.1f;
            ctx.getMatrices().push();
            ctx.getMatrices().translate(s[0] + f.jitter(), s[1] - t * 40, 0);
            ctx.getMatrices().scale(scale, scale, 1);
            ctx.drawText(tr, f.text(), -tr.getWidth(f.text()) / 2, 0, (alpha << 24) | (f.color() & 0xFFFFFF), true);
            ctx.getMatrices().pop();
        }
    }

    // ------------------------------------------------------------------ quest tracker

    private static void tracker(DrawContext ctx, TextRenderer tr, MinecraftClient c) {
        if (!ClientState.sync.has("quests")) return;
        int x = ctx.getScaledWindowWidth() - 176, y = 60, shown = 0;
        for (JsonElement el : ClientState.sync.getAsJsonArray("quests")) {
            if (shown++ >= 5) break;
            JsonObject q = el.getAsJsonObject();
            boolean ready = q.get("ready").getAsBoolean();
            ctx.drawText(tr, trim(tr, ClientState.str(q, "title"), 170), x, y, 0xFFFFD200, true);
            y += 10;
            if (ready) {
                for (var part : tr.wrapLines(net.minecraft.text.Text.literal("- Return to " + ClientState.str(q, "turn_in")), 164)) {
                    ctx.drawText(tr, part, x + 4, y, 0xFF60E060, true);
                    y += 10;
                }
            } else for (JsonElement oe : q.getAsJsonArray("objectives")) {
                JsonObject o = oe.getAsJsonObject();
                int have = o.get("have").getAsInt(), need = o.get("need").getAsInt();
                String line = "- " + ClientState.str(o, "label") + (!ClientState.str(o, "show").isEmpty() ? ": " + ClientState.str(o, "show") : need > 1 ? ": " + have + "/" + need : "");
                for (var part : tr.wrapLines(net.minecraft.text.Text.literal(line), 164)) {
                    ctx.drawText(tr, part, x + 4, y, have >= need ? 0xFF808080 : 0xFFFFFFFF, true);
                    y += 10;
                }
            }
            y += 4;
        }
    }

    static String trim(TextRenderer tr, String s, int w) {
        return tr.getWidth(s) <= w ? s : tr.trimToWidth(s, w - tr.getWidth("...")) + "...";
    }
}
