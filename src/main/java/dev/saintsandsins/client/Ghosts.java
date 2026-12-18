package dev.saintsandsins.client;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.block.BlockRenderType;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.TexturedRenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Keeps the cutscene camera's view clear: any block between the camera and what it is looking at, or around the
 * camera itself, is taken out of the chunk meshes and drawn faintly instead. Nothing in the world changes, and the
 * camera never shows the inside of a block.
 */
public final class Ghosts {
    private Ghosts() {}

    private static final Set<Long> SET = ConcurrentHashMap.newKeySet();
    public static volatile boolean any;
    private static final float ALPHA = 0.28f;

    public static boolean has(BlockPos p) { return SET.contains(p.asLong()); }

    /** Works out this frame's ghosts from the camera and its target; null clears them. */
    static void update(Vec3d cam, Vec3d target) {
        cam = null;   // switched off: cutscenes never turn blocks see-through; the camera is placed with a clear view instead
        MinecraftClient c = MinecraftClient.getInstance();
        ClientWorld w = c.world;
        Set<Long> want = new HashSet<>();
        if (cam != null && target != null && w != null) {
            BlockPos.Mutable m = new BlockPos.Mutable();
            // the camera's own surroundings
            around(w, m, cam, 0.7, want);
            // the line of sight, as a tube about an actor's width
            Vec3d d = target.subtract(cam);
            double len = d.length();
            if (len > 0.01) {
                Vec3d u = d.multiply(1 / len);
                for (double s = 0; s < len - 0.4; s += 0.25) around(w, m, cam.add(u.multiply(s)), s > len - 2 ? 0.35 : 0.55, want);
            }
        }
        if (want.equals(SET)) return;
        Set<Long> changed = new HashSet<>(SET);
        changed.addAll(want);
        for (Long l : want) if (SET.contains(l)) changed.remove(l);
        SET.retainAll(want);
        SET.addAll(want);
        any = !SET.isEmpty();
        if (c.worldRenderer == null) return;
        for (Long l : changed) {
            int x = BlockPos.unpackLongX(l), y = BlockPos.unpackLongY(l), z = BlockPos.unpackLongZ(l);
            c.worldRenderer.scheduleBlockRenders(x - 1, y - 1, z - 1, x + 1, y + 1, z + 1);
        }
    }

    private static void around(ClientWorld w, BlockPos.Mutable m, Vec3d p, double r, Set<Long> out) {
        int x0 = MathHelper.floor(p.x - r), x1 = MathHelper.floor(p.x + r);
        int y0 = MathHelper.floor(p.y - r), y1 = MathHelper.floor(p.y + r);
        int z0 = MathHelper.floor(p.z - r), z1 = MathHelper.floor(p.z + r);
        for (int x = x0; x <= x1; x++) for (int y = y0; y <= y1; y++) for (int z = z0; z <= z1; z++) {
            double dx = Math.max(0, Math.max(x - p.x, p.x - (x + 1))), dy = Math.max(0, Math.max(y - p.y, p.y - (y + 1))), dz = Math.max(0, Math.max(z - p.z, p.z - (z + 1)));
            if (dx * dx + dy * dy + dz * dz > r * r) continue;
            BlockState s = w.getBlockState(m.set(x, y, z));
            if (s.isAir() || s.isOf(Blocks.BARRIER) || s.getRenderType() != BlockRenderType.MODEL) continue;
            out.add(m.asLong());
        }
    }

    static void clear() { update(null, null); }

    /** Draws the ghosted blocks see-through, after the world's own translucent pass. */
    static void render(WorldRenderContext ctx) {
        if (!any) return;
        MinecraftClient c = MinecraftClient.getInstance();
        ClientWorld w = c.world;
        if (w == null) return;
        Vec3d cam = ctx.camera().getPos();
        MatrixStack ms = ctx.matrixStack() != null ? ctx.matrixStack() : new MatrixStack();
        VertexConsumerProvider.Immediate imm = c.getBufferBuilders().getEntityVertexConsumers();
        VertexConsumer base = imm.getBuffer(TexturedRenderLayers.getEntityTranslucentCull());
        VertexConsumer faint = new Faint(base);
        VertexConsumerProvider one = layer -> faint;
        BlockPos.Mutable m = new BlockPos.Mutable();
        for (Long l : SET) {
            m.set(l);
            BlockState s = w.getBlockState(m);
            if (s.isAir()) continue;
            ms.push();
            ms.translate(m.getX() - cam.x, m.getY() - cam.y, m.getZ() - cam.z);
            int light = Math.max(WorldRenderer.getLightmapCoordinates(w, m.up()), WorldRenderer.getLightmapCoordinates(w, m.offset(net.minecraft.util.math.Direction.fromRotation(ctx.camera().getYaw()).getOpposite())));
            c.getBlockRenderManager().renderBlockAsEntity(s, ms, one, light, OverlayTexture.DEFAULT_UV);
            ms.pop();
        }
        imm.draw(TexturedRenderLayers.getEntityTranslucentCull());
    }

    /** Passes vertices through with their alpha scaled down. */
    private record Faint(VertexConsumer d) implements VertexConsumer {
        @Override public VertexConsumer vertex(float x, float y, float z) { d.vertex(x, y, z); return this; }
        @Override public VertexConsumer color(int r, int g, int b, int a) { d.color(r, g, b, (int) (a * ALPHA)); return this; }
        @Override public VertexConsumer texture(float u, float v) { d.texture(u, v); return this; }
        @Override public VertexConsumer overlay(int u, int v) { d.overlay(u, v); return this; }
        @Override public VertexConsumer light(int u, int v) { d.light(u, v); return this; }
        @Override public VertexConsumer normal(float x, float y, float z) { d.normal(x, y, z); return this; }
    }
}
