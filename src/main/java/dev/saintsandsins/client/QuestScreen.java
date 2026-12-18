package dev.saintsandsins.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

/** A quest offered, in progress, or ready to hand in. */
final class QuestScreen extends CorinthioScreen {
    private final JsonObject o;
    private final String mode, id;
    private final int entity;

    QuestScreen(JsonObject o) {
        super(ClientState.str(o, "title"), 320, 260);
        this.o = o;
        this.mode = ClientState.str(o, "mode");
        this.id = ClientState.str(o, "id");
        this.entity = o.get("entity").getAsInt();
    }

    @Override
    protected void init() {
        super.init();
        int by = py + ph - 26;
        switch (mode) {
            case "offer" -> {
                addDrawableChild(ButtonWidget.builder(Text.literal("Accept"), b -> { ClientState.send("quest_accept", id, "", entity); close(); })
                        .dimensions(px + 12, by, 100, 20).build());
                addDrawableChild(ButtonWidget.builder(Text.literal("Decline"), b -> close()).dimensions(px + pw - 112, by, 100, 20).build());
            }
            case "complete" -> {
                addDrawableChild(ButtonWidget.builder(Text.literal("Complete Quest"), b -> { ClientState.send("quest_complete", id, "", entity); close(); })
                        .dimensions(px + 12, by, 120, 20).build());
                addDrawableChild(ButtonWidget.builder(Text.literal("Back"), b -> close()).dimensions(px + pw - 112, by, 100, 20).build());
            }
            default -> addDrawableChild(ButtonWidget.builder(Text.literal("Goodbye"), b -> close()).dimensions(px + pw - 112, by, 100, 20).build());
        }
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        super.render(ctx, mouseX, mouseY, delta);
        header(ctx, ClientState.str(o, "title"), 0xFFFFD200);
        int x = px + 12, w = pw - 24;
        int y = wrapped(ctx, ClientState.str(o, "text"), x, py + 26, w, 0xFFE8E0C8) + 6;
        if (!mode.equals("complete")) y = objectives(ctx, o.getAsJsonArray("objectives"), x, y, w, !mode.equals("offer"));
        rewards(ctx, o.getAsJsonArray("rewards"), x, y + 4, w);
    }

    int objectives(DrawContext ctx, JsonArray a, int x, int y, int w, boolean showProgress) {
        if (a == null || a.isEmpty()) return y;
        ctx.drawText(textRenderer, "Objectives", x, y, 0xFFFFD200, true);
        y += 12;
        for (JsonElement el : a) {
            JsonObject j = el.getAsJsonObject();
            int have = j.get("have").getAsInt(), need = j.get("need").getAsInt();
            String line = !ClientState.str(j, "show").isEmpty() ? "- " + ClientState.str(j, "label") + (showProgress ? ": " + ClientState.str(j, "show") : "") : "- " + ClientState.str(j, "label") + (need > 1 ? (showProgress ? ": " + have + "/" + need : " (" + need + ")") : "");
            y = wrapped(ctx, line, x + 4, y, w - 4, showProgress && have >= need ? 0xFF808080 : 0xFFFFFFFF);
        }
        return y + 4;
    }

    void rewards(DrawContext ctx, JsonArray a, int x, int y, int w) {
        if (a == null || a.isEmpty()) return;
        ctx.drawText(textRenderer, "Rewards", x, y, 0xFFFFD200, true);
        y += 12;
        for (JsonElement el : a) y = wrapped(ctx, "- " + el.getAsString(), x + 4, y, w - 4, 0xFFB8E0B8);
    }
}
