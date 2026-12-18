package dev.saintsandsins.client;

import dev.saintsandsins.rpg.Calling;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

/** Choosing a calling outside character creation: click one to read about it, then confirm. */
final class CallingScreen extends CorinthioScreen {
    private Calling picked;
    private int scroll, maxScroll;

    CallingScreen() { super("Choose Your Calling", 500, 290); }

    private int listW() { return Math.min(210, (pw - 20) / 2); }

    @Override
    protected void init() {
        super.init();
        Calling[] all = Calling.values();
        int lw = listW(), bw = lw / 2 - 2;
        for (int i = 0; i < all.length; i++) {
            Calling c = all[i];
            Text label = Text.literal(c.displayName).withColor((c == picked ? 0xFFFFFF : c.color) & 0xFFFFFF);
            addDrawableChild(ButtonWidget.builder(label, b -> { picked = c; scroll = 0; clearAndInit(); })
                    .dimensions(px + 10 + (i % 2) * (bw + 4), py + 26 + (i / 2) * 20, bw, 18).build());
        }
        ButtonWidget ok = ButtonWidget.builder(Text.literal(picked == null ? "Confirm" : "Confirm " + picked.displayName), b -> {
            ClientState.send("pick_calling", picked.id, "", -1);
            close();
        }).dimensions(px + pw - 160, py + ph - 26, 150, 20).build();
        ok.active = picked != null;
        addDrawableChild(ok);
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        super.render(ctx, mouseX, mouseY, delta);
        header(ctx, "Choose Your Calling", 0xFFFFD200);
        int x = px + 18 + listW(), w = px + pw - 10 - x, top = py + 24, bottom = py + ph - 32;
        if (picked == null) {
            wrapped(ctx, "Every pilgrim who survives the road learns a trade of war or wonder. Click a calling to read about it, "
                    + "then confirm. Your calling decides the armor you can wear, the weapons you can wield and the abilities you will learn.", x, top + 2, w, 0xFFE0D8C0);
            return;
        }
        ctx.enableScissor(x, top, x + w, bottom);
        int end = callingInfo(ctx, picked, x, top + 2 - scroll, w);
        ctx.disableScissor();
        maxScroll = Math.max(0, end + scroll - bottom);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double h, double v) {
        scroll = (int) Math.max(0, Math.min(maxScroll, scroll - v * 12));
        return true;
    }

    @Override public boolean shouldCloseOnEsc() { return false; }
}
