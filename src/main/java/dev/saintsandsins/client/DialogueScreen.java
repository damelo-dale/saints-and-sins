package dev.saintsandsins.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.saintsandsins.Faction;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

/** Talking to an NPC: their greeting and the quests they have for you. */
final class DialogueScreen extends CorinthioScreen {
    private final JsonObject o;
    private final int entity;

    DialogueScreen(JsonObject o) {
        super(ClientState.str(o, "name"), 300, 230);
        this.o = o;
        this.entity = o.get("entity").getAsInt();
    }

    @Override
    protected void init() {
        super.init();
        int textBottom = py + 40 + lines(ClientState.str(o, "text"), pw - 24).size() * 10 + 8;
        int y = textBottom;
        for (JsonElement el : o.getAsJsonArray("options")) {
            JsonObject q = el.getAsJsonObject();
            String status = ClientState.str(q, "status");
            Text mark = switch (status) {
                case "available" -> Text.literal("! ").formatted(Formatting.YELLOW, Formatting.BOLD);
                case "ready" -> Text.literal("? ").formatted(Formatting.YELLOW, Formatting.BOLD);
                default -> Text.literal("? ").formatted(Formatting.GRAY, Formatting.BOLD);
            };
            String id = ClientState.str(q, "id");
            addDrawableChild(ButtonWidget.builder(mark.copy().append(Text.literal(ClientState.str(q, "title")).formatted(Formatting.WHITE)),
                    b -> ClientState.send("quest_view", id, "", entity)).dimensions(px + 12, y, pw - 24, 20).build());
            y += 22;
        }
        if (o.has("vendor") && o.get("vendor").getAsBoolean()) {
            addDrawableChild(ButtonWidget.builder(Text.literal("Browse goods").formatted(Formatting.GOLD),
                    b -> { close(); ClientState.send("vendor_open", "", "", entity); }).dimensions(px + 12, y, pw - 24, 20).build());
            y += 22;
        }
        if (o.has("services")) for (JsonElement el : o.getAsJsonArray("services")) {
            JsonObject sv = el.getAsJsonObject();
            String action = ClientState.str(sv, "action");
            addDrawableChild(ButtonWidget.builder(Text.literal(ClientState.str(sv, "label")).formatted(Formatting.GOLD),
                    b -> { close(); ClientState.send(action, "", "", entity); }).dimensions(px + 12, y, pw - 24, 20).build());
            y += 22;
        }
        addDrawableChild(ButtonWidget.builder(Text.literal("Goodbye"), b -> close()).dimensions(px + pw - 92, py + ph - 26, 80, 20).build());
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        super.render(ctx, mouseX, mouseY, delta);
        Faction f = Faction.byId(ClientState.str(o, "faction"));
        header(ctx, ClientState.str(o, "name"), f != null ? f.color : 0xFFFFD200);
        String title = ClientState.str(o, "title");
        if (!title.isEmpty()) ctx.drawText(textRenderer, "<" + title + ">", px + (pw - textRenderer.getWidth("<" + title + ">")) / 2, py + 22, 0xFFA09070, false);
        wrapped(ctx, ClientState.str(o, "text"), px + 12, py + 40, pw - 24, 0xFFE8E0C8);
    }
}
