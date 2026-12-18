package dev.saintsandsins;

import dev.saintsandsins.npc.CorinthioNpcEntity;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.world.GameRules;
import net.minecraft.world.Heightmap;

/** Pilgrim's Cross: the starting plaza built at world spawn, where the emissaries of all five factions wait. */
public final class Hub {
    private Hub() {}

    static final int R = 12, SLOPE = 10;

    static void ensure(MinecraftServer s) {
        CorinthioState st = CorinthioState.of(s);
        if (st.hubBuilt) return;
        ServerWorld w = s.getOverworld();
        BlockPos spawn = w.getSpawnPos();
        int cx = spawn.getX(), cz = spawn.getZ();
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) w.getChunk((cx >> 4) + dx, (cz >> 4) + dz);
        w.getGameRules().get(GameRules.SPAWN_RADIUS).set(0, s);   // new players appear at Pilgrim's Cross, not scattered
        int y = Math.max(w.getSeaLevel(), w.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, cx, cz));
        build(w, cx, y, cz);
        st.hubBuilt = true;
        st.hubX = cx; st.hubY = y; st.hubZ = cz;
        st.markDirty();
        w.setSpawnPos(new BlockPos(cx, y, cz + 3), 180f);
        spawnNpcs(w, cx, y, cz);
        SaintsAndSins.LOG.info("Built Pilgrim's Cross at {} {} {}", cx, y, cz);
    }

    private static void build(ServerWorld w, int cx, int y, int cz) {
        BlockState floor = Blocks.STONE_BRICKS.getDefaultState(), path = Blocks.SMOOTH_STONE.getDefaultState(),
                rim = Blocks.POLISHED_ANDESITE.getDefaultState(), fill = Blocks.COBBLESTONE.getDefaultState(),
                air = Blocks.AIR.getDefaultState();
        BlockPos.Mutable m = new BlockPos.Mutable();
        for (int dx = -R; dx <= R; dx++)
            for (int dz = -R; dz <= R; dz++) {
                int x = cx + dx, z = cz + dz;
                boolean edge = Math.abs(dx) == R || Math.abs(dz) == R;
                boolean road = Math.abs(dx) <= 1 || Math.abs(dz) <= 1;
                w.setBlockState(m.set(x, y - 1, z), edge ? rim : road ? path : floor);
                for (int yy = y - 2; yy >= y - 8; yy--) {
                    BlockState b = w.getBlockState(m.set(x, yy, z));
                    if (b.isOpaqueFullCube(w, m)) break;
                    w.setBlockState(m, fill);
                }
                for (int yy = y; yy <= y + 10; yy++) if (!w.getBlockState(m.set(x, yy, z)).isAir()) w.setBlockState(m, air);
            }
        // slope the ground away from the plaza instead of leaving sheer walls where it was cut into a hill
        for (int dx = -R - SLOPE; dx <= R + SLOPE; dx++)
            for (int dz = -R - SLOPE; dz <= R + SLOPE; dz++) {
                int d = Math.max(Math.abs(dx), Math.abs(dz)) - R;
                if (d <= 0) continue;
                int x = cx + dx, z = cz + dz, top = y + d - 1;
                boolean cut = false;
                for (int yy = top + 1; yy <= y + 24; yy++)
                    if (!w.getBlockState(m.set(x, yy, z)).isAir()) { w.setBlockState(m, air); cut = true; }
                if (cut && w.getBlockState(m.set(x, top, z)).isOf(Blocks.DIRT)) w.setBlockState(m, Blocks.GRASS_BLOCK.getDefaultState());
            }
        // the cross
        BlockState col = Blocks.CHISELED_STONE_BRICKS.getDefaultState(), arm = Blocks.STONE_BRICKS.getDefaultState();
        for (int i = 0; i < 5; i++) w.setBlockState(m.set(cx, y + i, cz), i == 0 ? Blocks.MOSSY_STONE_BRICKS.getDefaultState() : col);
        w.setBlockState(m.set(cx - 1, y + 3, cz), arm);
        w.setBlockState(m.set(cx + 1, y + 3, cz), arm);
        w.setBlockState(m.set(cx, y + 5, cz), Blocks.LANTERN.getDefaultState());
        // lamp posts at the corners and road ends
        int[][] posts = {{-11, -11}, {-11, 11}, {11, -11}, {11, 11}, {-3, -11}, {3, -11}, {-3, 11}, {3, 11}, {-11, -3}, {-11, 3}, {11, -3}, {11, 3}};
        for (int[] p : posts) {
            w.setBlockState(m.set(cx + p[0], y, cz + p[1]), Blocks.SPRUCE_FENCE.getDefaultState());
            w.setBlockState(m.set(cx + p[0], y + 1, cz + p[1]), Blocks.SPRUCE_FENCE.getDefaultState());
            w.setBlockState(m.set(cx + p[0], y + 2, cz + p[1]), Blocks.LANTERN.getDefaultState());
        }
    }

    static void spawnNpcs(ServerWorld w, int cx, int y, int cz) {
        for (Content.Npc def : Content.NPCS.values()) {
            if (def.hub() == null) continue;
            CorinthioNpcEntity e = SaintsAndSins.NPC.create(w);
            if (e == null) continue;
            int dx = def.hub()[0], dz = def.hub()[1];
            float yaw = (float) Math.toDegrees(Math.atan2(dx, -dz));   // face the cross
            e.refreshPositionAndAngles(cx + dx + 0.5, y, cz + dz + 0.5, yaw, 0f);
            e.setHeadYaw(yaw);
            e.setBodyYaw(yaw);
            e.apply(def);
            w.spawnEntity(e);
        }
    }

    /** Removes the hub's NPCs and places them again from the current data pack. */
    public static int respawnNpcs(MinecraftServer s) {
        CorinthioState st = CorinthioState.of(s);
        if (!st.hubBuilt) { ensure(s); return Content.NPCS.size(); }
        ServerWorld w = s.getOverworld();
        Box box = new Box(st.hubX - R - 4, st.hubY - 8, st.hubZ - R - 4, st.hubX + R + 4, st.hubY + 16, st.hubZ + R + 4);
        for (CorinthioNpcEntity e : w.getEntitiesByClass(CorinthioNpcEntity.class, box, e -> true)) e.discard();
        spawnNpcs(w, st.hubX, st.hubY, st.hubZ);
        Landmarks.spawnWildNpcs(w);
        return (int) Content.NPCS.values().stream().filter(n -> n.hub() != null).count();
    }
}
