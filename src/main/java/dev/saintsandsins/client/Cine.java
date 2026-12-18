package dev.saintsandsins.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.option.Perspective;
import net.minecraft.entity.boss.dragon.EnderDragonEntity;
import net.minecraft.entity.Entity;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

/**
 * The client half of a cutscene: a camera that glides between points the server sends, letterbox bars, subtitles,
 * title cards, fades, camera shake and the choice box.
 */
public final class Cine {
    private Cine() {}

    public static boolean active;
    private static Perspective before;
    // camera keyframes
    private static Vec3d from = Vec3d.ZERO, to = Vec3d.ZERO, lookFrom = Vec3d.ZERO, lookTo = Vec3d.ZERO;
    /** Dragons cut up in a scene, by entity id: 1 head gone, 2 left claw gone, 4 dead (no more wingbeats). */
    private static final it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap CUT = new it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap();
    public static int dragonCut(int id) { return active ? CUT.get(id) : 0; }
    private static float fromYaw, fromPitch, toYaw, toPitch;
    private static long camStart, camDur;
    private static boolean hasCam;
    // overlay
    private static String who = "", line = "";
    private static long lineUntil;
    private static String card = "";
    private static long cardStart, cardDur;
    private static float fadeFrom, fadeTo;
    private static int fadeColor;
    private static long fadeStart, fadeDur;
    private static float shakeAmt;
    private static long shakeStart, shakeDur;

    static void onUi(String kind, JsonObject o) {
        MinecraftClient c = MinecraftClient.getInstance();
        long now = System.currentTimeMillis();
        switch (kind) {
            case "cine" -> {
                boolean on = o.get("on").getAsBoolean();
                if (on && !active) { before = c.options.getPerspective(); c.options.setPerspective(Perspective.THIRD_PERSON_BACK); hasCam = false; }
                if (!on && active) {
                    if (before != null) c.options.setPerspective(before);
                    line = ""; card = ""; fadeFrom = fadeTo = 0; fadeDur = 0;
                    if (c.currentScreen instanceof ChoiceScreen) c.setScreen(null);
                    CUT.clear();
                    Ghosts.clear();
                    Sky.clearMood();
                }
                active = on;
            }
            case "cam" -> {
                Vec3d p = new Vec3d(o.get("x").getAsDouble(), o.get("y").getAsDouble(), o.get("z").getAsDouble());
                float yaw = o.get("yaw").getAsFloat(), pitch = o.get("pitch").getAsFloat();
                int t = o.get("t").getAsInt();
                Vec3d look = o.has("lx") ? new Vec3d(o.get("lx").getAsDouble(), o.get("ly").getAsDouble(), o.get("lz").getAsDouble()) : p;
                if (!hasCam || t <= 0) { from = p; fromYaw = yaw; fromPitch = pitch; lookFrom = look; }
                if (!hasCam || t <= 0) snap = true;
                else { from = camPos(now); fromYaw = camYaw(now); fromPitch = camPitch(now); lookFrom = lookPos(now); }
                to = p; lookTo = look; toYaw = fromYaw + MathHelper.wrapDegrees(yaw - fromYaw); toPitch = pitch;
                camStart = now; camDur = Math.max(1, t * 50L);
                hasCam = true;
                Ghosts.update(camPos(now), lookPos(now));
            }
            case "mood" -> Sky.onMood(o);
            case "cut" -> CUT.put(o.get("e").getAsInt(), o.get("m").getAsInt());
            case "sub" -> { who = ClientState.str(o, "who"); line = ClientState.str(o, "text"); lineUntil = now + o.get("t").getAsInt() * 50L; }
            case "card" -> { card = ClientState.str(o, "text"); cardStart = now; cardDur = o.get("t").getAsInt() * 50L; }
            case "fade" -> {
                fadeFrom = fade(now); fadeTo = o.get("to").getAsFloat(); fadeStart = now; fadeDur = o.get("t").getAsInt() * 50L;
                int col = o.has("c") ? o.get("c").getAsInt() : 0;
                if (fadeFrom < 0.02f || col != 0) fadeColor = col;
            }
            case "shake" -> { shakeAmt = o.get("a").getAsFloat(); shakeStart = now; shakeDur = o.get("t").getAsInt() * 50L; }
            case "choice" -> {
                JsonArray a = o.getAsJsonArray("opts");
                String[] opts = new String[a.size()];
                for (int i = 0; i < opts.length; i++) opts[i] = a.get(i).getAsString();
                c.setScreen(new ChoiceScreen(ClientState.str(o, "prompt"), opts));
            }
            default -> {}
        }
    }

    private static float k(long now) {
        float k = MathHelper.clamp((now - camStart) / (float) camDur, 0f, 1f);
        return k * k * (3 - 2 * k);
    }
    private static Vec3d camPos(long now) { return from.lerp(to, k(now)); }
    private static Vec3d lookPos(long now) { return lookFrom.lerp(lookTo, k(now)); }
    private static float camYaw(long now) { return MathHelper.lerp(k(now), fromYaw, toYaw); }
    private static float camPitch(long now) { return MathHelper.lerp(k(now), fromPitch, toPitch); }

    // what is shown: the scripted camera, eased again so a run of short moves (a follow or chase cam) flows instead of stepping
    private static Vec3d shownPos, shownLook;
    private static long shownAt;
    private static boolean snap;
    private static float shownYaw, shownPitch;

    /** The camera override, or null when there is none. */
    public static Vec3d cameraPos() {
        if (!active || !hasCam) return null;
        long now = System.currentTimeMillis();
        Vec3d want = unclip(camPos(now), lookPos(now)), wantLook = lookPos(now);
        if (snap || shownPos == null || now - shownAt > 500) { shownPos = want; shownLook = wantLook; snap = false; }
        else {
            double a = 1 - Math.exp(-(now - shownAt) / 220.0);
            shownPos = shownPos.lerp(want, a);
            shownLook = shownLook.lerp(wantLook, a);
        }
        shownAt = now;
        Vec3d d = shownLook.subtract(shownPos);
        if (d.lengthSquared() > 1e-4) {
            shownYaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
            shownPitch = (float) -Math.toDegrees(Math.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)));
        } else { shownYaw = camYaw(now); shownPitch = camPitch(now); }
        Vec3d p = shownPos;
        float s = shake(now);
        if (s > 0) p = p.add((Math.random() - .5) * s * .3, (Math.random() - .5) * s * .3, (Math.random() - .5) * s * .3);
        return p;
    }
    /** If the camera would sit in or against a block, it slides along its line of sight toward what it looks at until it is clear. */
    private static Vec3d unclip(Vec3d cam, Vec3d look) {
        MinecraftClient c = MinecraftClient.getInstance();
        if (c.world == null) return cam;
        Vec3d d = look.subtract(cam);
        double len = d.length();
        Vec3d u = len > 0.01 ? d.multiply(1 / len) : Vec3d.ZERO;
        for (double s = 0; s < Math.max(0, len - 1.0); s += 0.2) {
            Vec3d p = cam.add(u.multiply(s));
            if (c.world.isSpaceEmpty(new net.minecraft.util.math.Box(p.x - 0.3, p.y - 0.3, p.z - 0.3, p.x + 0.3, p.y + 0.3, p.z + 0.3))) return p;
        }
        // nowhere clear along the line: lift it straight up instead
        for (int k = 1; k <= 6; k++) {
            Vec3d p = cam.add(0, k * 0.5, 0);
            if (c.world.isSpaceEmpty(new net.minecraft.util.math.Box(p.x - 0.3, p.y - 0.3, p.z - 0.3, p.x + 0.3, p.y + 0.3, p.z + 0.3))) return p;
        }
        return cam;
    }
    public static float cameraYaw() { return shownYaw; }
    public static float cameraPitch() { return shownPitch; }

    private static float shake(long now) {
        if (now - shakeStart > shakeDur) return 0;
        return shakeAmt * (1 - (now - shakeStart) / (float) shakeDur);
    }
    private static float fade(long now) {
        if (fadeDur <= 0) return fadeTo;
        return MathHelper.lerp(MathHelper.clamp((now - fadeStart) / (float) fadeDur, 0f, 1f), fadeFrom, fadeTo);
    }

    /** Dragons playing a part have no AI, so their wings and neck are animated here. */
    static void tick(MinecraftClient c) {
        if (!active || c.world == null) { if (Ghosts.any) Ghosts.clear(); return; }
        if (hasCam) { long now = System.currentTimeMillis(); Ghosts.update(camPos(now), lookPos(now)); }
        c.world.setRainGradient(0); c.world.setThunderGradient(0);   // the stage keeps its own weather
        for (Entity e : c.world.getEntities()) {
            if (!(e instanceof EnderDragonEntity d) || !d.isAiDisabled()) continue;
            // without AI the dragon never follows its server position on the client, so it is eased there here
            double tx = d.getLerpTargetX(), ty = d.getLerpTargetY(), tz = d.getLerpTargetZ();
            d.setPosition(d.getX() + (tx - d.getX()) * 0.5, d.getY() + (ty - d.getY()) * 0.5, d.getZ() + (tz - d.getZ()) * 0.5);
            if (d.isSilent()) { float dy = net.minecraft.util.math.MathHelper.wrapDegrees(d.getLerpTargetYaw() - d.getYaw()); d.setYaw(d.getYaw() + dy * 0.2f); }   // netted: no sudden turns
            else d.setYaw(d.getLerpTargetYaw());
            if ((CUT.get(d.getId()) & 4) != 0) {   // slain: it lies where it fell, wings spread flat, neck and tail along the ground
                d.prevWingPosition = d.wingPosition = 0.52f;
                for (double[] seg : d.segmentCircularBuffer) { seg[0] = d.getYaw(); seg[1] = d.getY(); }
                continue;
            }
            if (d.isSilent()) d.prevWingPosition = d.wingPosition = 0.52f;   // netted: wings pinned under the chain
            else { d.prevWingPosition = d.age * 0.06f - 0.06f; d.wingPosition = d.age * 0.06f; }
            if (d.latestSegment < 0) for (double[] seg : d.segmentCircularBuffer) { seg[0] = d.getYaw(); seg[1] = d.getY(); }
            if (++d.latestSegment == d.segmentCircularBuffer.length) d.latestSegment = 0;
            d.segmentCircularBuffer[d.latestSegment][0] = d.getYaw();
            d.segmentCircularBuffer[d.latestSegment][1] = d.getY();
        }
    }

    static void render(DrawContext ctx) {
        MinecraftClient c = MinecraftClient.getInstance();
        int w = ctx.getScaledWindowWidth(), h = ctx.getScaledWindowHeight();
        long now = System.currentTimeMillis();
        int bar = h / 9;
        Sky.grade(ctx, w, h);
        ctx.fill(0, 0, w, bar, 0xFF000000);
        ctx.fill(0, h - bar, w, h, 0xFF000000);
        float f = fade(now);
        if (f > 0.001f) ctx.fill(0, 0, w, h, ((int) (MathHelper.clamp(f, 0, 1) * 255) << 24) | (fadeColor & 0xFFFFFF));
        // the card
        if (!card.isEmpty() && now - cardStart < cardDur) {
            float t = (now - cardStart) / (float) cardDur;
            int a = (int) (255 * Math.min(1, Math.min(t * 4, (1 - t) * 4)));
            if (a > 8) {
                ctx.getMatrices().push();
                ctx.getMatrices().scale(2f, 2f, 1f);
                int tw = c.textRenderer.getWidth(card);
                ctx.drawText(c.textRenderer, card, (w / 2 - tw) / 2, (h / 2 - 8) / 2, (a << 24) | 0xE8D8B0, true);
                ctx.getMatrices().pop();
            }
        }
        // the subtitle
        if (!line.isEmpty() && now < lineUntil) {
            int y = h - bar - 6;
            var lines = c.textRenderer.wrapLines(net.minecraft.text.StringVisitable.plain(line), Math.min(w - 40, 420));
            y -= lines.size() * 11;
            if (!who.isEmpty()) {
                ctx.drawText(c.textRenderer, who, (w - c.textRenderer.getWidth(who)) / 2, y - 12, 0xFFFFD200, true);
            }
            for (var l : lines) { ctx.drawText(c.textRenderer, l, (w - c.textRenderer.getWidth(l)) / 2, y, who.isEmpty() ? 0xFFB8B8C8 : 0xFFFFFFFF, true); y += 11; }
        }
        String hint = "Skip: press Backspace";
        ctx.drawText(c.textRenderer, hint, w - c.textRenderer.getWidth(hint) - 6, h - bar + (bar - 8) / 2, 0xFF606060, false);
    }

    static void skip() { if (active) ClientState.send("cine_skip", "", "", -1); }

    /** A choice in a cutscene: the options as buttons along the bottom of the screen. */
    static final class ChoiceScreen extends net.minecraft.client.gui.screen.Screen {
        private final String prompt;
        private final String[] opts;
        ChoiceScreen(String prompt, String[] opts) { super(Text.literal(prompt)); this.prompt = prompt; this.opts = opts; }

        @Override
        protected void init() {
            int widest = 0; for (String o : opts) widest = Math.max(widest, textRenderer.getWidth(o));
            int bw = Math.min(Math.max(360, widest + 24), width - 20), y = height - height / 9 - 10 - opts.length * 22;
            if (opts.length > 4) {   // two columns
                bw = Math.min(200, (width - 60) / 2);
                y = height - height / 9 - 10 - ((opts.length + 1) / 2) * 22;
                for (int i = 0; i < opts.length; i++) {
                    int idx = i;
                    addDrawableChild(ButtonWidget.builder(Text.literal(opts[i]), b -> pick(idx))
                            .dimensions(width / 2 + (i % 2 == 0 ? -bw - 4 : 4), y + (i / 2) * 22, bw, 20).build());
                }
                return;
            }
            for (int i = 0; i < opts.length; i++) {
                int idx = i;
                addDrawableChild(ButtonWidget.builder(Text.literal(opts[i]), b -> pick(idx)).dimensions((width - bw) / 2, y + i * 22, bw, 20).build());
            }
        }
        private void pick(int i) { ClientState.send("cine_choice", Integer.toString(i), "", -1); close(); }

        @Override
        public void renderBackground(DrawContext ctx, int mx, int my, float d) {}

        @Override
        public void render(DrawContext ctx, int mx, int my, float d) {
            int rows = opts.length > 4 ? (opts.length + 1) / 2 : opts.length;
            int y = height - height / 9 - 10 - rows * 22 - 14;
            ctx.drawText(textRenderer, prompt, (width - textRenderer.getWidth(prompt)) / 2, y, 0xFFFFD200, true);
            super.render(ctx, mx, my, d);
        }
        @Override public boolean shouldCloseOnEsc() { return false; }
        @Override public boolean shouldPause() { return false; }
    }
}
