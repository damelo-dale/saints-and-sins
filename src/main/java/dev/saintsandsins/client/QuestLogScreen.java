package dev.saintsandsins.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.saintsandsins.Faction;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

/** J: the quest log, plus a reputation page. */
final class QuestLogScreen extends CorinthioScreen {
    private String selected = "";
    private boolean repPage;

    QuestLogScreen() { super("Quest Log", 440, 260); }

    void refresh() { clearAndInit(); }

    private JsonArray quests() {
        return ClientState.sync.has("quests") ? ClientState.sync.getAsJsonArray("quests") : new JsonArray();
    }

    private JsonObject current() {
        for (JsonElement el : quests()) if (ClientState.str(el.getAsJsonObject(), "id").equals(selected)) return el.getAsJsonObject();
        return null;
    }

    @Override
    protected void init() {
        super.init();
        if (current() == null && !quests().isEmpty()) selected = ClientState.str(quests().get(0).getAsJsonObject(), "id");
        int y = py + 26;
        for (JsonElement el : quests()) {
            if (y > py + ph - 60) break;
            JsonObject q = el.getAsJsonObject();
            String id = ClientState.str(q, "id");
            Text t = Text.literal(Hud.trim(textRenderer, ClientState.str(q, "title"), 120))
                    .formatted(q.get("ready").getAsBoolean() ? Formatting.GREEN : id.equals(selected) && !repPage ? Formatting.YELLOW : Formatting.WHITE);
            addDrawableChild(ButtonWidget.builder(t, b -> { selected = id; repPage = false; clearAndInit(); }).dimensions(px + 8, y, 134, 18).build());
            y += 20;
        }
        addDrawableChild(ButtonWidget.builder(Text.literal(repPage ? "Quests" : "Reputation"), b -> { repPage = !repPage; clearAndInit(); })
                .dimensions(px + 8, py + ph - 26, 134, 20).build());
        if (!repPage && current() != null) {
            addDrawableChild(ButtonWidget.builder(Text.literal("Abandon Quest"), b -> {
                ClientState.send("quest_abandon", selected, "", -1);
                selected = "";
            }).dimensions(px + pw - 112, py + ph - 26, 104, 20).build());
            addDrawableChild(ButtonWidget.builder(Text.literal("Share Quest"), b -> ClientState.send("quest_share", selected, "", -1))
                    .dimensions(px + pw - 220, py + ph - 26, 104, 20).build());
        }
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        super.render(ctx, mouseX, mouseY, delta);
        header(ctx, repPage ? "Reputation" : "Quest Log", 0xFFFFD200);
        ctx.fill(px + 148, py + 22, px + 149, py + ph - 6, 0xFF5A4418);
        int x = px + 156, w = pw - 166, y = py + 26;
        if (repPage) {
            JsonObject rep = ClientState.sync.has("rep") ? ClientState.sync.getAsJsonObject("rep") : new JsonObject();
            for (Faction f : Faction.values()) {
                int r = rep.has(f.id) ? rep.get(f.id).getAsInt() : 0;
                ctx.drawText(textRenderer, f.displayName, x, y, f.color, true);
                String s = Faction.standing(r);
                ctx.drawText(textRenderer, s, x + w - textRenderer.getWidth(s), y, standingColor(r), true);
                y += 11;
                ctx.fill(x, y, x + w, y + 5, 0xFF301808);
                ctx.fill(x, y, x + Math.round(w * barFill(r)), y + 5, standingColor(r));
                y += 14;
            }
            return;
        }
        JsonObject q = current();
        if (q == null) {
            wrapped(ctx, "You have no quests. Look for folk with a golden ! above their heads.", x, y, w, 0xFFB0A080);
            return;
        }
        ctx.drawText(textRenderer, ClientState.str(q, "title"), x, y, 0xFFFFD200, true);
        y = wrapped(ctx, ClientState.str(q, "text"), x, y + 14, w, 0xFFE8E0C8) + 6;
        if (q.get("ready").getAsBoolean()) {
            y = wrapped(ctx, "Return to " + ClientState.str(q, "turn_in") + ".", x, y, w, 0xFF60E060) + 6;
        }
        QuestScreenHelper.objectives(this, ctx, q.getAsJsonArray("objectives"), x, y, w);
    }

    private static int standingColor(int r) {
        return r < -3000 ? 0xFFC03030 : r < 0 ? 0xFFE07030 : r < 3000 ? 0xFFE0D030 : 0xFF30C030;
    }

    /** How far through the current standing band. */
    private static float barFill(int r) {
        int[] edges = {-42000, -6000, -3000, 0, 3000, 9000, 21000, 42000, 43000};
        for (int i = 0; i < edges.length - 1; i++)
            if (r < edges[i + 1]) return (r - edges[i]) / (float) (edges[i + 1] - edges[i]);
        return 1f;
    }

    /** Draws the objective list (shared look with the quest window). */
    static final class QuestScreenHelper {
        static void objectives(QuestLogScreen s, DrawContext ctx, JsonArray a, int x, int y, int w) {
            if (a == null || a.isEmpty()) return;
            ctx.drawText(s.textRenderer, "Objectives", x, y, 0xFFFFD200, true);
            y += 12;
            for (JsonElement el : a) {
                JsonObject j = el.getAsJsonObject();
                int have = j.get("have").getAsInt(), need = j.get("need").getAsInt();
                String line = "- " + ClientState.str(j, "label") + (!ClientState.str(j, "show").isEmpty() ? ": " + ClientState.str(j, "show") : need > 1 ? ": " + have + "/" + need : have >= need ? " (done)" : "");
                y = s.wrapped(ctx, line, x + 4, y, w - 4, have >= need ? 0xFF808080 : 0xFFFFFFFF);
            }
        }
    }
}
