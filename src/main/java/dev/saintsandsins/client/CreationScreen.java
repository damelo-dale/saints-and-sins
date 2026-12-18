package dev.saintsandsins.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.saintsandsins.Faction;
import dev.saintsandsins.rpg.AbilityDef;
import dev.saintsandsins.rpg.Calling;
import dev.saintsandsins.rpg.Race;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

/**
 * Character creation, in pages: a personality quiz that suggests a calling, the result (take it or pick any other),
 * the faction, the race and the looks. Characters from before races existed see only the race and looks pages.
 */
final class CreationScreen extends CorinthioScreen {
    private enum Page { QUIZ, RESULT, FACTION, RACE, LOOKS }

    private record Answer(String text, Calling... c) {}
    private record Question(String text, Answer... answers) {}

    private static final Calling T = Calling.TEMPLAR, F = Calling.FOOTPAD, W = Calling.HEDGE_WITCH, H = Calling.HERALD, R = Calling.WHEELWRIGHT,
            M = Calling.MISSIONARY, O = Calling.HOSPITALLER, X = Calling.HUSCARL, L = Calling.LONGHUNTER, S = Calling.MOONSHINER,
            C = Calling.COLLIER, D = Calling.FIDDLER, Y = Calling.WYRD_READER, A = Calling.ANCHORITE, V = Calling.REIVER;
    /** Each answer gives 3 points to its first calling and 1 to each of the others. */
    private static final Question[] QUIZ = {
            new Question("A wolf has your neighbour's lamb by the throat. You...",
                    new Answer("Charge it. Someone has to stand between the flock and the teeth.", T, X, O),
                    new Answer("Circle round behind it, quiet as you can.", F, V, L),
                    new Answer("Whisper a bargain to whatever saint watches over lambs.", W, Y, A),
                    new Answer("Shout at it so loudly, and so sure, that it believes you.", H, M, D),
                    new Answer("Toss it meat dosed with sleepwort, then see to the lamb.", R, S, C)),
            new Question("Which would you rather be remembered for?",
                    new Answer("A secret you kept for someone, all your life.", A, W, F),
                    new Answer("Being the one who mended what was broken.", O, R, C),
                    new Answer("Courage, when everyone else ran.", X, T, V),
                    new Answer("Words people still quote, or a tune they still play.", D, H, M),
                    new Answer("Getting away with it.", S, F, L)),
            new Question("The lord's tax-man has come for more than is fair. You...",
                    new Answer("Argue the law with him until he gives up and goes.", H, Y, O),
                    new Answer("Ride over the hill that night and take it all back, and some besides.", V, F, S),
                    new Answer("Stand in the doorway, arms folded, pick-handle in reach.", C, T, X),
                    new Answer("Sit him down, feed him, and tell him the good news.", M, R, D),
                    new Answer("Wish him a long journey home, and mean it.", W, A, L)),
            new Question("Choose a treasure.",
                    new Answer("A ring with a key to every lock in the shire.", F, V, S),
                    new Answer("A satchel of seeds from every valley in the realm.", R, L, M),
                    new Answer("A staff cut with runes no one else can read.", Y, H, A),
                    new Answer("A worn fiddle, and every tune your grandmother knew.", D, W, M),
                    new Answer("A sword blessed at the altar of a cathedral.", T, O, X)),
            new Question("Night falls on the road. Where do you sleep?",
                    new Answer("At a crossroads, after leaving something out for whoever passes.", W, Y, S),
                    new Answer("By the fire, blade in reach, horse saddled.", V, X, T),
                    new Answer("Under the stars, listening to the woods talk.", L, R, M),
                    new Answer("In a hermit's cave, alone with your prayers.", A, O, C),
                    new Answer("At the inn, where the music and the stories are.", D, H, F)),
            new Question("What frightens you most?",
                    new Answer("Being ignored.", H, D, M),
                    new Answer("Owing a debt you can't pay.", S, W, V),
                    new Answer("Being a coward when it counts.", X, T, C),
                    new Answer("Someone dying who you could have saved.", O, R, Y),
                    new Answer("Being caught. Or worse, being found.", L, F, A)),
            new Question("A stranger's child is sick with fever. You...",
                    new Answer("Brew a draught from the hedgerow and sit with them.", R, S, O),
                    new Answer("Talk the town physician into coming, for free.", H, D, F),
                    new Answer("Keep watch at the bedside, praying, all night.", A, O, T),
                    new Answer("Cast the runes over the child and ward off the fever.", Y, W, C),
                    new Answer("Run over two mountains in the night for the healer, and back by dawn.", M, L, V)),
            new Question("In a fight, you would rather...",
                    new Answer("End it with a single word.", A, H, Y),
                    new Answer("Never be seen at all.", S, F, L),
                    new Answer("Keep your friends on their feet, and quicker than the enemy.", M, R, D),
                    new Answer("Be out in front, taking the blows.", C, T, O),
                    new Answer("Hew through the middle of them.", X, V, T)),
            new Question("A priest of the Seven Devils offers you a gift, freely. You...",
                    new Answer("Take it, knowing that nothing is ever free.", W, Y, S),
                    new Answer("Refuse it to his face.", T, O, C),
                    new Answer("Take it, and pick his pocket while you're at it.", V, F, S),
                    new Answer("Ask him why, and listen very carefully.", Y, H, A),
                    new Answer("Tell him you have a better gift, and it's free.", M, D, R)),
            new Question("Choose a sound.",
                    new Answer("Footsteps in an empty hall.", F, A, L),
                    new Answer("Rain on leaves.", L, R, Y),
                    new Answer("A fiddle starting up across the holler.", D, S, M),
                    new Answer("A church bell.", O, T, M),
                    new Answer("Picks ringing on stone, and a war-horn far off.", C, X, V)),
    };

    private static final int[] LOOK_ORDER = {Skins.TONE, Skins.FACE, Skins.EYES, Skins.HAIR, Skins.HAIR_COLOR, Skins.BEARD, Skins.SHIRT, Skins.TROUSERS, Skins.OUTFIT, Skins.SLIM};
    private static final String[] LOOK_NAMES = {"Skin", "Face", "Eyes", "Hair", "Hair colour", "Beard", "Shirt", "Trousers", "Outfit", "Build"};

    private final boolean looksOnly;
    private Page page;
    private int q;
    private final int[] score = new int[Calling.values().length];
    private Calling suggested, calling;
    private Faction faction;
    private Race race;
    /** The calling or race being read about, before it is confirmed. */
    private Calling viewCalling;
    private Race viewRace;
    private int scroll, maxScroll;
    private final int[] looks = new int[Skins.SIZE];

    CreationScreen(JsonObject o) {
        super("Make Your Character", 500, 290);
        looksOnly = "looks".equals(ClientState.str(o, "mode"));
        calling = Calling.byId(ClientState.str(o, "calling"));
        faction = Faction.byId(ClientState.str(o, "faction"));
        page = looksOnly ? Page.RACE : Page.QUIZ;
        looks[Skins.HAIR] = 1; looks[Skins.SHIRT] = 1; looks[Skins.TROUSERS] = 1; looks[Skins.TONE] = 1;
        // changing looks later starts from the race and looks you already have
        race = Race.byId(ClientState.str(o, "race")); viewRace = race;
        if (o.has("looks")) { var a = o.getAsJsonArray("looks"); for (int i = 0; i < Math.min(a.size(), looks.length); i++) looks[i] = a.get(i).getAsInt(); }
    }

    @Override
    protected void init() {
        super.init();
        int x = px + 12, y = py + 26;
        switch (page) {
            case QUIZ -> {
                Question qq = QUIZ[q];
                int by = py + 70;
                for (Answer a : qq.answers) {
                    addDrawableChild(ButtonWidget.builder(Text.literal(a.text), b -> answer(a.c)).dimensions(px + 20, by, pw - 40, 20).build());
                    by += 24;
                }
                if (q > 0) addDrawableChild(ButtonWidget.builder(Text.literal("Start over"), b -> { java.util.Arrays.fill(score, 0); q = 0; clearAndInit(); })
                        .dimensions(px + 10, py + ph - 26, 70, 20).build());
            }
            case RESULT -> {
                if (viewCalling == null) viewCalling = calling != null ? calling : suggested;
                Calling[] all = Calling.values();
                grid(all.length, i -> Text.literal((all[i] == suggested ? "* " : "") + all[i].displayName).withColor((all[i] == viewCalling ? 0xFFFFFF : all[i].color) & 0xFFFFFF),
                        i -> { viewCalling = all[i]; scroll = 0; clearAndInit(); });
                addDrawableChild(ButtonWidget.builder(Text.literal("Retake quiz"), b -> { q = 0; java.util.Arrays.fill(score, 0); viewCalling = null; go(Page.QUIZ); })
                        .dimensions(px + 10, py + ph - 26, 80, 20).build());
                addDrawableChild(ButtonWidget.builder(Text.literal("Confirm " + viewCalling.displayName), b -> { calling = viewCalling; go(Page.FACTION); })
                        .dimensions(px + pw - 160, py + ph - 26, 150, 20).build());
            }
            case FACTION -> {
                for (Faction f : Faction.values()) {
                    Text label = Text.literal(f.displayName).withColor((f == faction ? 0xFFFFFF : f.color) & 0xFFFFFF);
                    addDrawableChild(ButtonWidget.builder(label, b -> { faction = f; clearAndInit(); }).dimensions(x, y, 140, 20).build());
                    y += 24;
                }
                back(Page.RESULT);
                next(faction != null, Page.RACE, "Pledge >");
            }
            case RACE -> {
                if (viewRace == null) viewRace = race != null ? race : Race.values()[0];
                Race[] all = Race.values();
                grid(all.length, i -> Text.literal((calling != null && all[i].favours(calling) ? "* " : "") + all[i].displayName).withColor(all[i] == viewRace ? 0xFFFFFF : 0xE0C890),
                        i -> { viewRace = all[i]; scroll = 0; clearAndInit(); });
                if (!looksOnly) back(Page.FACTION);
                addDrawableChild(ButtonWidget.builder(Text.literal("Confirm " + viewRace.displayName), b -> {
                    race = viewRace; looks[Skins.TONE] = Math.min(looks[Skins.TONE], race.tones.length - 1); preview(); go(Page.LOOKS);
                }).dimensions(px + pw - 160, py + ph - 26, 150, 20).build());
            }
            case LOOKS -> {
                for (int i = 0; i < LOOK_ORDER.length; i++) {
                    int idx = LOOK_ORDER[i], row = y + i * lookStep();
                    addDrawableChild(ButtonWidget.builder(Text.literal("<"), b -> step(idx, -1)).dimensions(x + 70, row, 16, Math.min(18, lookStep() - 1)).build());
                    addDrawableChild(ButtonWidget.builder(Text.literal(">"), b -> step(idx, 1)).dimensions(x + 194, row, 16, Math.min(18, lookStep() - 1)).build());
                }
                addDrawableChild(ButtonWidget.builder(Text.literal("Randomise"), b -> { randomise(); clearAndInit(); }).dimensions(x + 220, py + ph - 26, 80, 20).build());
                back(Page.RACE);
                addDrawableChild(ButtonWidget.builder(Text.literal(looksOnly ? "Done" : "Begin"), b -> finish())
                        .dimensions(px + pw - 110, py + ph - 26, 100, 20).build());
                preview();
            }
        }
    }

    /** Row spacing on the looks page, squeezed so the last row stays above the buttons in a small window. */
    private int lookStep() { return Math.max(16, Math.min(21, (ph - 26 - 30) / LOOK_ORDER.length)); }

    private int listW() { return Math.min(210, (pw - 20) / 2); }

    /** Two columns of choice buttons down the left side. */
    private void grid(int n, java.util.function.IntFunction<Text> label, java.util.function.IntConsumer click) {
        int lw = listW(), bw = lw / 2 - 2, x0 = px + 10, y0 = py + 38;
        for (int i = 0; i < n; i++) {
            int k = i;
            addDrawableChild(ButtonWidget.builder(label.apply(i), b -> click.accept(k)).dimensions(x0 + (i % 2) * (bw + 4), y0 + (i / 2) * 20, bw, 18).build());
        }
    }

    /** The description beside the list, clipped and scrolled with the mouse wheel. */
    private void describe(DrawContext ctx, java.util.function.ToIntBiFunction<Integer, Integer> draw) {
        int tx = px + 18 + listW(), tw = px + pw - 10 - tx, top = py + 24, bottom = py + ph - 44;
        ctx.enableScissor(tx, top, tx + tw, bottom);
        int end = draw.applyAsInt(top + 2 - scroll, tw);
        ctx.disableScissor();
        maxScroll = Math.max(0, end + scroll - bottom);
        if (scroll < maxScroll) ctx.drawText(textRenderer, "(scroll for more)", tx + tw - textRenderer.getWidth("(scroll for more)"), bottom + 2, 0xFF908060, false);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double h, double v) {
        if (page == Page.RESULT || page == Page.RACE) { scroll = (int) Math.max(0, Math.min(maxScroll, scroll - v * 12)); return true; }
        return super.mouseScrolled(mouseX, mouseY, h, v);
    }

    private void back(Page to) { addDrawableChild(ButtonWidget.builder(Text.literal("< Back"), b -> go(to)).dimensions(px + 10, py + ph - 26, 70, 20).build()); }
    private void next(boolean ok, Page to, String label) {
        ButtonWidget b = ButtonWidget.builder(Text.literal(label), x -> go(to)).dimensions(px + pw - 110, py + ph - 26, 100, 20).build();
        b.active = ok;
        addDrawableChild(b);
    }
    private void go(Page p) { page = p; clearAndInit(); }

    private void answer(Calling... cs) {
        for (int i = 0; i < cs.length; i++) score[cs[i].ordinal()] += i == 0 ? 3 : 1;
        q++;
        if (q >= QUIZ.length) {
            int best = 0;
            for (int i = 1; i < score.length; i++) if (score[i] > score[best]) best = i;
            suggested = Calling.values()[best];
            go(Page.RESULT);
        } else clearAndInit();
    }

    private void step(int idx, int d) {
        int n = Skins.options(idx, race);
        looks[idx] = Math.floorMod(looks[idx] + d, n);
        preview();
    }

    private void randomise() {
        java.util.Random r = new java.util.Random();
        for (int idx : LOOK_ORDER) looks[idx] = r.nextInt(Skins.options(idx, race));
        preview();
    }

    private void preview() {
        if (client != null && client.player != null && race != null) Skins.set(client.player.getUuid(), race, looks);
    }

    private void finish() {
        JsonObject j = new JsonObject();
        j.addProperty("race", race.id);
        if (!looksOnly) { j.addProperty("faction", faction.id); j.addProperty("calling", calling.id); }
        JsonArray a = new JsonArray();
        for (int v : looks) a.add(v);
        j.add("looks", a);
        ClientState.send("create", j.toString(), "", -1);
        close();
    }

    private String lookValue(int idx) {
        int v = looks[idx];
        return switch (idx) {
            case Skins.TONE -> race != null && (race.furred() || race.scaled()) ? (race.scaled() ? "Scales " : "Fur ") + (v + 1) : "Tone " + (v + 1);
            case Skins.FACE -> Skins.FACES[v];
            case Skins.EYES -> Skins.EYE_NAMES[v];
            case Skins.HAIR -> Skins.HAIRS[v];
            case Skins.HAIR_COLOR -> Skins.HAIR_NAMES[v];
            case Skins.BEARD -> Skins.BEARDS[v];
            case Skins.SHIRT, Skins.TROUSERS -> Skins.CLOTH_NAMES[v];
            case Skins.OUTFIT -> Skins.OUTFITS[v];
            case Skins.SLIM -> v == 1 ? "Slender" : "Broad";
            default -> "";
        };
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        super.render(ctx, mouseX, mouseY, delta);
        int x = px + 12, w = pw - 24;
        switch (page) {
            case QUIZ -> {
                header(ctx, "Who Are You?  (" + (q + 1) + " of " + QUIZ.length + ")", 0xFFFFD200);
                wrapped(ctx, QUIZ[q].text, x + 8, py + 34, w - 16, 0xFFE0D8C0);
            }
            case RESULT -> {
                header(ctx, "Choose Your Calling", 0xFFFFD200);
                ctx.drawText(textRenderer, "The quiz suggests: " + suggested.displayName, px + 10, py + 25, suggested.color, true);
                int tx = px + 18 + listW();
                describe(ctx, (yy, ww) -> callingInfo(ctx, viewCalling, tx, yy, ww));
            }
            case FACTION -> {
                header(ctx, "Choose Your Faction", 0xFFFFD200);
                int tx = px + 164, tw = pw - 176, y = py + 28;
                if (faction == null) { wrapped(ctx, "Five powers fight over Corinthio and the Sword in the Stone. Pledge yourself to one. Where you begin, and what you see first, depends on it.", tx, y, tw, 0xFFE0D8C0); break; }
                ctx.drawText(textRenderer, faction.displayName, tx, y, faction.color, true);
                y = wrapped(ctx, faction.blurb, tx, y + 14, tw, 0xFFE0D8C0) + 6;
                if (faction == Faction.MISHI) wrapped(ctx, "Your patron among the Seven will choose you in the opening.", tx, y, tw, 0xFFC090E0);
            }
            case RACE -> {
                header(ctx, "Choose Your Race", 0xFFFFD200);
                ctx.drawText(textRenderer, calling != null ? "* favours your calling" : "Click a people to read about them", px + 10, py + 25, 0xFFB0A080, false);
                int tx = px + 18 + listW();
                describe(ctx, (yy, ww) -> raceInfo(ctx, viewRace, calling, tx, yy, ww));
            }
            case LOOKS -> {
                header(ctx, "Your Looks", 0xFFFFD200);
                int y = py + 26;
                for (int i = 0; i < LOOK_ORDER.length; i++) {
                    ctx.drawText(textRenderer, LOOK_NAMES[i], x, y + i * lookStep() + 5, 0xFFE0D8C0, false);
                    String v = lookValue(LOOK_ORDER[i]);
                    ctx.drawText(textRenderer, v, x + 140 - textRenderer.getWidth(v) / 2, y + i * lookStep() + 5, 0xFFFFFFFF, false);
                }
                if (client.player != null) {
                    int bx = px + pw - 150;
                    // always shown standing, whatever the body is doing in the world (swimming, lying in a scene)
                    var pl = client.player; var was = pl.getPose(); boolean swim = pl.isSwimming(), fly = pl.isFallFlying();
                    pl.setPose(net.minecraft.entity.EntityPose.STANDING); pl.setSwimming(false);
                    var la = (dev.saintsandsins.mixin.LivingLeanAccess) pl; float lean = la.sas$lean(), lastLean = la.sas$lastLean(); la.sas$setLean(0); la.sas$setLastLean(0);
                    InventoryScreen.drawEntity(ctx, bx, py + 24, px + pw - 12, py + ph - 34, 70, 0.0625f, mouseX, mouseY, pl);
                    pl.setPose(was); pl.setSwimming(swim); la.sas$setLean(lean); la.sas$setLastLean(lastLean);
                }
            }
        }
    }

    @Override public boolean shouldCloseOnEsc() { return false; }
}
