package dev.saintsandsins.client;

import dev.saintsandsins.Faction;
import dev.saintsandsins.Sin;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

/** First join: choose one of the five factions (Mishi also choose a patron sin). */
final class FactionScreen extends CorinthioScreen {
    private Faction picked;
    private Sin sin;

    FactionScreen() { super("Choose Your Allegiance", 420, 250); }

    @Override
    protected void init() {
        super.init();
        int y = py + 28;
        for (Faction f : Faction.values()) {
            Text label = Text.literal(f.displayName).withColor((f == picked ? 0xFFFFFF : f.color) & 0xFFFFFF);
            addDrawableChild(ButtonWidget.builder(label, b -> { picked = f; sin = null; clearAndInit(); })
                    .dimensions(px + 10, y, 130, 20).build());
            y += 24;
        }
        if (picked == Faction.MISHI) {
            int x = px + 10, w = (pw - 20 - 6 * 3) / 7;
            for (Sin s : Sin.values()) {
                Text label = Text.literal(s.displayName).withColor((s == sin ? 0xFFFFFF : s.color) & 0xFFFFFF);
                addDrawableChild(ButtonWidget.builder(label, b -> { sin = s; clearAndInit(); }).dimensions(x, py + ph - 52, w, 20).build());
                x += w + 3;
            }
        }
        ButtonWidget pledge = ButtonWidget.builder(Text.literal("Pledge"), b -> {
            ClientState.send("pick_faction", picked.id, sin != null ? sin.name() : "", -1);
            close();
        }).dimensions(px + pw - 110, py + ph - 26, 100, 20).build();
        pledge.active = picked != null && (picked != Faction.MISHI || sin != null);
        addDrawableChild(pledge);
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        super.render(ctx, mouseX, mouseY, delta);
        header(ctx, "Choose Your Allegiance", 0xFFFFD200);
        int x = px + 152, w = pw - 162, y = py + 30;
        if (picked == null) {
            wrapped(ctx, "Corinthio is a land of saints and sinners, crowns and rebels. Five powers contend for it. "
                    + "Choose the one you will serve. Your choice decides who welcomes you, who offers you work, "
                    + "and who will not speak to you at all.", x, y, w, 0xFFE0D8C0);
            return;
        }
        ctx.drawText(textRenderer, picked.displayName, x, y, picked.color, true);
        y = wrapped(ctx, picked.blurb, x, y + 14, w, 0xFFE0D8C0);
        if (picked == Faction.MISHI) {
            y += 6;
            if (sin == null) wrapped(ctx, "Choose your patron among the Seven:", x, y, w, 0xFFB0A080);
            else {
                ctx.drawText(textRenderer, "Patron: " + sin.displayName, x, y, sin.color, true);
                wrapped(ctx, sin.blurb, x, y + 12, w, 0xFFC8B8E0);
            }
        }
    }

    @Override
    public boolean shouldCloseOnEsc() { return false; }
}
