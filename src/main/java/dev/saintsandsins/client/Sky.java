package dev.saintsandsins.client;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.Camera;
import net.minecraft.block.enums.CameraSubmersionType;
import net.minecraft.client.render.DimensionEffects;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

/**
 * The high-country sky: soft drifting cumulus instead of the block clouds, a warm glow round the sun, and layer on
 * layer of hazy blue ridges along the horizon, each farther one paler. In a scene the sky also takes the scene's mood:
 * the hour of the day, how heavy the cloud is, a colour wash and a dark edge round the picture.
 */
public final class Sky {
    private Sky() {}

    // ------------------------------------------------------------------ moods
    private static final class Mood {
        float time = -1, cover = 0.45f, ga, gr, gg, gb, vig;
        Mood copy() { Mood m = new Mood(); m.time = time; m.cover = cover; m.ga = ga; m.gr = gr; m.gg = gg; m.gb = gb; m.vig = vig; return m; }
    }
    private static Mood from = new Mood(), to = new Mood();
    private static long moodStart, moodDur = 1;
    private static boolean moody;

    static void onMood(JsonObject o) {
        Mood next = new Mood();
        next.time = o.get("time").getAsFloat();
        next.cover = o.get("cover").getAsFloat();
        int g = o.get("grade").getAsInt();
        next.ga = (g >>> 24) / 255f; next.gr = (g >> 16 & 255) / 255f; next.gg = (g >> 8 & 255) / 255f; next.gb = (g & 255) / 255f;
        next.vig = o.get("vig").getAsFloat();
        int t = o.get("t").getAsInt();
        from = moody ? now() : next.copy();
        if (from.time < 0) from.time = next.time;
        to = next; moodStart = System.currentTimeMillis(); moodDur = Math.max(1, t * 50L);
        moody = true;
    }
    static void clearMood() { moody = false; }

    private static Mood now() {
        float k = MathHelper.clamp((System.currentTimeMillis() - moodStart) / (float) moodDur, 0, 1);
        k = k * k * (3 - 2 * k);
        Mood m = new Mood();
        float dt = to.time - from.time;
        if (dt > 12000) dt -= 24000; else if (dt < -12000) dt += 24000;   // round the shorter way past midnight
        m.time = to.time < 0 ? -1 : ((from.time + dt * k) % 24000 + 24000) % 24000;
        m.cover = MathHelper.lerp(k, from.cover, to.cover);
        m.ga = MathHelper.lerp(k, from.ga, to.ga); m.gr = MathHelper.lerp(k, from.gr, to.gr);
        m.gg = MathHelper.lerp(k, from.gg, to.gg); m.gb = MathHelper.lerp(k, from.gb, to.gb);
        m.vig = MathHelper.lerp(k, from.vig, to.vig);
        return m;
    }

    /** The hour a scene holds the sky at, or -1 to leave the world's own. Read on the render thread only. */
    public static float timeOverride() {
        if (!moody || !Cine.active || !RenderSystem.isOnRenderThread()) return -1;
        return now().time;
    }

    /** The colour wash and the dark edge, drawn over the picture under the letterbox. */
    static void grade(DrawContext ctx, int w, int h) {
        if (!moody) return;
        Mood m = now();
        if (m.ga > 0.003f) ctx.fill(0, 0, w, h, ((int) (m.ga * 255) << 24) | ((int) (m.gr * 255) << 16) | ((int) (m.gg * 255) << 8) | (int) (m.gb * 255));
        if (m.vig > 0.01f) {
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            ctx.setShaderColor(1, 1, 1, MathHelper.clamp(m.vig, 0, 1));
            ctx.drawTexture(vignette(), 0, 0, w, h, 0, 0, 128, 128, 128, 128);
            ctx.setShaderColor(1, 1, 1, 1);
        }
    }

    // ------------------------------------------------------------------ textures, painted once
    private static final float[] COVERS = {0.3f, 0.6f, 0.92f};
    private static Identifier[] clouds;
    private static Identifier glow, vignette;

    private static Identifier vignette() {
        if (vignette == null) {
            NativeImage img = new NativeImage(128, 128, false);
            for (int y = 0; y < 128; y++) for (int x = 0; x < 128; x++) {
                double dx = (x - 63.5) / 63.5, dy = (y - 63.5) / 63.5;
                double r = Math.sqrt(dx * dx * 0.8 + dy * dy);
                double a = MathHelper.clamp((r - 0.55) / 0.75, 0, 1);
                a = a * a * (3 - 2 * a);
                img.setColor(x, y, ((int) (a * 235) << 24));   // ABGR: black with alpha
            }
            vignette = register("vignette", img);
        }
        return vignette;
    }

    private static Identifier glow() {
        if (glow == null) {
            NativeImage img = new NativeImage(64, 64, false);
            for (int y = 0; y < 64; y++) for (int x = 0; x < 64; x++) {
                double r = Math.hypot(x - 31.5, y - 31.5) / 31.5;
                double a = Math.max(0, 1 - r);
                a = a * a * a;
                img.setColor(x, y, ((int) (a * 255) << 24) | 0xFFFFFF);
            }
            glow = register("sun_glow", img);
        }
        return glow;
    }

    private static Identifier cloud(int i) {
        if (clouds == null) {
            clouds = new Identifier[COVERS.length];
            for (int k = 0; k < COVERS.length; k++) clouds[k] = register("clouds_" + k, paintClouds(COVERS[k], 512));
        }
        return clouds[i];
    }

    private static Identifier register(String name, NativeImage img) {
        Identifier id = Identifier.of("saintsandsins", "sky/" + name);
        NativeImageBackedTexture tex = new NativeImageBackedTexture(img);
        MinecraftClient.getInstance().getTextureManager().registerTexture(id, tex);
        tex.setFilter(true, false);   // soft, and the cloud sheets repeat (GL's default wrap)
        return id;
    }

    /** Tileable billowing cumulus: sunlit tops and edges, grey-blue bellies, and a little relief from a light off to one side. */
    private static NativeImage paintClouds(float cover, int n) {
        NativeImage img = new NativeImage(n, n, false);
        float t = 0.5f + (0.5f - cover) * 0.42f;
        double[] d = new double[n * n];
        for (int y = 0; y < n; y++) for (int x = 0; x < n; x++) {
            double u = x / (double) n, v = y / (double) n;
            d[y * n + x] = fbm(u, v, 6, 5, 0) * 0.8 + fbm(u, v, 3, 24, 7) * 0.2;
        }
        int off = Math.max(2, n / 96);
        for (int y = 0; y < n; y++) for (int x = 0; x < n; x++) {
            double dd = d[y * n + x];
            double a = smooth(t - 0.015, t + 0.07, dd);                       // a crisp edge
            double thick = smooth(t, t + 0.22, dd);                          // deep cloud is darker underneath
            double toward = d[Math.floorMod(y - off, n) * n + Math.floorMod(x - off, n)];
            double relief = MathHelper.clamp((dd - toward) * 9, -1, 1);       // faces turned to the light
            double lit = MathHelper.clamp(0.95 - thick * 0.55 + relief * 0.3, 0.28, 1);
            double r = MathHelper.lerp(lit, 0.46, 1.0), g = MathHelper.lerp(lit, 0.51, 1.0), b = MathHelper.lerp(lit, 0.62, 1.0);
            int ia = (int) (MathHelper.clamp(a * 0.97, 0, 1) * 255);
            img.setColor(x, y, (ia << 24) | ((int) (b * 255) << 16) | ((int) (g * 255) << 8) | (int) (r * 255));
        }
        return img;
    }    private static double smooth(double a, double b, double x) { double k = MathHelper.clamp((x - a) / (b - a), 0, 1); return k * k * (3 - 2 * k); }
    private static double fbm(double u, double v, int oct, int base, int seed) {
        double s = 0, amp = 0.5, tot = 0; int p = base;
        for (int o = 0; o < oct; o++) { s += amp * vnoise(u * p, v * p, p, seed + o * 31); tot += amp; amp *= 0.5; p *= 2; }
        return s / tot;
    }
    /** Value noise that repeats every `period` cells, so the sheet tiles. */
    private static double vnoise(double x, double y, int period, int seed) {
        int ix = (int) Math.floor(x), iy = (int) Math.floor(y);
        double fx = x - ix, fy = y - iy;
        fx = fx * fx * (3 - 2 * fx); fy = fy * fy * (3 - 2 * fy);
        double a = hash(ix, iy, period, seed), b = hash(ix + 1, iy, period, seed), c = hash(ix, iy + 1, period, seed), d = hash(ix + 1, iy + 1, period, seed);
        return MathHelper.lerp(fy, MathHelper.lerp(fx, a, b), MathHelper.lerp(fx, c, d));
    }
    private static double hash(int x, int y, int period, int seed) {
        x = Math.floorMod(x, period); y = Math.floorMod(y, period);
        int h = x * 374761393 + y * 668265263 + seed * 1442695041;
        h = (h ^ (h >>> 13)) * 1274126177;
        return ((h ^ (h >>> 16)) & 0xFFFF) / 65535.0;
    }
    private static double ridgeNoise(double a, int seed) {   // smooth 1-D noise round the circle (a in 0..1)
        return fbm(a, seed * 0.137, 4, 9, seed) * 0.75 + fbm(a, seed * 0.29, 2, 40, seed + 5) * 0.25;
    }

    // ------------------------------------------------------------------ drawing
    /** Whether the block clouds give way to these. */
    public static boolean replacesClouds() {
        var w = MinecraftClient.getInstance().world;
        return w != null && w.getDimensionEffects().getSkyType() == DimensionEffects.SkyType.NORMAL;
    }

    /** Drawn straight after the vanilla sky, before the land. */
    public static void render(Matrix4f view, float tickDelta, Camera camera, boolean thickFog) {
        MinecraftClient c = MinecraftClient.getInstance();
        var w = c.world;
        if (w == null || thickFog || !replacesClouds()) return;
        if (camera.getSubmersionType() != CameraSubmersionType.NONE) return;
        float[] fog = RenderSystem.getShaderFogColor();
        float fr = fog[0], fg = fog[1], fb = fog[2];
        float angle = w.getSkyAngle(tickDelta);
        float day = MathHelper.clamp(MathHelper.cos(angle * MathHelper.TAU) * 2 + 0.5f, 0, 1);   // 1 by day, 0 at night
        float cover = moody && Cine.active ? now().cover : 0.45f + 0.5f * w.getRainGradient(tickDelta);
        Vec3d cc = w.getCloudsColor(tickDelta);
        float[] sunset = w.getDimensionEffects().getFogColorOverride(angle, tickDelta);

        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        RenderSystem.disableCull();   // the sheets are seen from underneath

        // the warm haze round the sun, dimmed under heavy cloud
        Matrix4f sun = new Matrix4f(view).rotate(RotationAxis.POSITIVE_Y.rotationDegrees(-90)).rotate(RotationAxis.POSITIVE_X.rotationDegrees(angle * 360));
        float glowA = (0.55f * day + (sunset != null ? 0.45f * sunset[3] : 0)) * (1 - cover * 0.6f);
        if (glowA > 0.01f) {
            RenderSystem.blendFunc(com.mojang.blaze3d.platform.GlStateManager.SrcFactor.SRC_ALPHA, com.mojang.blaze3d.platform.GlStateManager.DstFactor.ONE);
            RenderSystem.setShader(GameRenderer::getPositionTexColorProgram);
            RenderSystem.setShaderTexture(0, glow());
            BufferBuilder b = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_TEXTURE_COLOR);
            float s = 70, gr = 1f, gg = sunset != null ? 0.72f : 0.9f, gb = sunset != null ? 0.45f : 0.72f;
            b.vertex(sun, -s, 100, -s).texture(0, 0).color(gr, gg, gb, glowA);
            b.vertex(sun, s, 100, -s).texture(1, 0).color(gr, gg, gb, glowA);
            b.vertex(sun, s, 100, s).texture(1, 1).color(gr, gg, gb, glowA);
            b.vertex(sun, -s, 100, s).texture(0, 1).color(gr, gg, gb, glowA);
            BufferRenderer.drawWithGlobalProgram(b.end());
        }
        RenderSystem.defaultBlendFunc();

        // two sheets of cloud drifting east, the farther parts sinking into the haze
        float tr = (float) cc.x, tg = (float) cc.y, tb = (float) cc.z;
        if (sunset != null) { float k = sunset[3] * 0.55f; tr = MathHelper.lerp(k, tr, sunset[0]); tg = MathHelper.lerp(k, tg, sunset[1] * 0.9f); tb = MathHelper.lerp(k, tb, sunset[2] * 0.85f); }
        double secs = (System.currentTimeMillis() % 10_000_000L) / 1000.0;
        Vec3d cam = camera.getPos();
        float pos = MathHelper.clamp(cover, COVERS[0], COVERS[COVERS.length - 1]);
        int i0 = pos >= COVERS[1] ? 1 : 0;
        float wgt = (pos - COVERS[i0]) / (COVERS[i0 + 1] - COVERS[i0]);
        RenderSystem.setShader(GameRenderer::getPositionTexColorProgram);
        for (int layer = 0; layer < 2; layer++) {
            float h = layer == 0 ? 24 : 38, tile = layer == 0 ? 260 : 420, lay = layer == 0 ? 1f : 0.55f;
            double du = (secs * (layer == 0 ? 0.9 : 0.5) + cam.x * 0.04) / tile, dv = (cam.z * 0.04 + layer * 0.37) / tile;
            for (int k = 0; k < 2; k++) {
                float a = (k == 0 ? 1 - wgt : wgt) * lay;
                if (a < 0.01f) continue;
                RenderSystem.setShaderTexture(0, cloud(i0 + k));
                cloudSheet(view, h, tile, du + layer * 0.5, dv, tr, tg, tb, a, fr, fg, fb);
            }
        }

        // the ridges, farthest and palest first
        RenderSystem.setShader(GameRenderer::getPositionColorProgram);
        float dr = fr * 0.42f, dg = fg * 0.52f, db = fb * 0.72f;   // the deep blue of the near hills, shaded with the hour
        for (int L = 0; L < 4; L++) {
            float haze = 0.92f - L / 3f * 0.72f;   // 1: nearly the fog colour, 0.22: near and dark
            float cr = MathHelper.lerp(haze, dr, fr), cg = MathHelper.lerp(haze, dg, fg), cb = MathHelper.lerp(haze, db, fb);
            float base = 4.6f - L * 0.95f, amp = 3.2f - L * 0.35f;
            BufferBuilder b = Tessellator.getInstance().begin(VertexFormat.DrawMode.TRIANGLE_STRIP, VertexFormats.POSITION_COLOR);
            int n = 240;
            for (int s = 0; s <= n; s++) {
                double a = s / (double) n;
                double deg = base + amp * (ridgeNoise(a, 11 + L * 17) - 0.35) * 2;
                float y = (float) (100 * Math.tan(Math.toRadians(Math.max(0.3, deg))));
                float x = (float) (Math.cos(a * Math.PI * 2) * 100), z = (float) (Math.sin(a * Math.PI * 2) * 100);
                b.vertex(view, x, y, z).color(cr, cg, cb, 1f);
                b.vertex(view, x, -2, z).color(MathHelper.lerp(0.7f, cr, fr), MathHelper.lerp(0.7f, cg, fg), MathHelper.lerp(0.7f, cb, fb), 1f);
            }
            BufferRenderer.drawWithGlobalProgram(b.end());
        }

        BufferBuilder mist = Tessellator.getInstance().begin(VertexFormat.DrawMode.TRIANGLE_STRIP, VertexFormats.POSITION_COLOR);
        for (int s = 0; s <= 60; s++) {
            double a = s / 60.0 * Math.PI * 2;
            float x = (float) (Math.cos(a) * 100), z = (float) (Math.sin(a) * 100);
            mist.vertex(view, x, -2, z).color(MathHelper.lerp(0.7f, dr, fr), MathHelper.lerp(0.7f, dg, fg), MathHelper.lerp(0.7f, db, fb), 1f);
            mist.vertex(view, x * 0.05f, -100, z * 0.05f).color(fr, fg, fb, 1f);
        }
        BufferRenderer.drawWithGlobalProgram(mist.end());

        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        RenderSystem.depthMask(true);
        RenderSystem.setShaderColor(1, 1, 1, 1);
    }

    private static void cloudSheet(Matrix4f view, float h, float tile, double du, double dv, float r, float g, float b, float a, float fr, float fg, float fb) {
        BufferBuilder bb = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_TEXTURE_COLOR);
        int n = 20; float R = 640, step = 2 * R / n;
        for (int i = 0; i < n; i++) for (int j = 0; j < n; j++) {
            float x0 = -R + i * step, z0 = -R + j * step, x1 = x0 + step, z1 = z0 + step;
            vtx(bb, view, x0, h, z0, tile, du, dv, r, g, b, a, fr, fg, fb, R);
            vtx(bb, view, x0, h, z1, tile, du, dv, r, g, b, a, fr, fg, fb, R);
            vtx(bb, view, x1, h, z1, tile, du, dv, r, g, b, a, fr, fg, fb, R);
            vtx(bb, view, x1, h, z0, tile, du, dv, r, g, b, a, fr, fg, fb, R);
        }
        BufferRenderer.drawWithGlobalProgram(bb.end());
    }
    private static void vtx(BufferBuilder bb, Matrix4f m, float x, float y, float z, float tile, double du, double dv,
                            float r, float g, float b, float a, float fr, float fg, float fb, float R) {
        float d = MathHelper.sqrt(x * x + z * z);
        float far = (float) smooth(R * 0.25, R * 0.95, d);   // distance into the haze
        float alpha = a * (1 - far);
        bb.vertex(m, x, y, z).texture((float) (x / tile + du), (float) (z / tile + dv))
                .color(MathHelper.lerp(far * 0.8f, r, fr), MathHelper.lerp(far * 0.8f, g, fg), MathHelper.lerp(far * 0.8f, b, fb), alpha);
    }
}
