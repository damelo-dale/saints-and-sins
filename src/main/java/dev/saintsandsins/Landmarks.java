package dev.saintsandsins;

import dev.saintsandsins.npc.CorinthioNpcEntity;
import dev.saintsandsins.world.CorinthioWorld;
import dev.saintsandsins.world.RegionData;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.world.Heightmap;

/**
 * Places in the world that the story needs: lat/lon to block conversion, the Stone on Howard's Knob, and NPCs who
 * stand out in the wilds instead of at Pilgrim's Cross (an NPC file's "at": "lat,lon").
 */
public final class Landmarks {
    private Landmarks() {}

    /** The Stone with the sword in it, on the summit of Howard's Knob above Boone. */
    public static final double STONE_LAT = 36.2275, STONE_LON = -81.6930;
    private static final int VERSION = 8;

    /** Block x and z for a latitude and longitude, in the same projection the terrain was built with. */
    public static double[] toBlock(double lat, double lon) {
        RegionData d = CorinthioWorld.get().data;
        double phi = Math.toRadians(d.lat0);
        double mz = 111132.92 - 559.82 * Math.cos(2 * phi) + 1.175 * Math.cos(4 * phi);
        double mx = 111412.84 * Math.cos(phi) - 93.5 * Math.cos(3 * phi);
        return new double[]{(lon - d.lon0) * mx, (d.lat0 - lat) * mz};
    }

    /** Parses "lat,lon" into block x,z; null if malformed. */
    public static double[] parse(String latLon) {
        if (latLon == null) return null;
        if (latLon.startsWith("xz:")) {   // plain block coordinates
            String[] q = latLon.substring(3).split(",");
            try { return new double[]{Double.parseDouble(q[0].trim()), Double.parseDouble(q[1].trim())}; } catch (Exception e) { return null; }
        }
        String[] p = latLon.split(",");
        if (p.length != 2) return null;
        try { return toBlock(Double.parseDouble(p[0].trim()), Double.parseDouble(p[1].trim())); }
        catch (NumberFormatException e) { return null; }
    }

    public static int top(ServerWorld w, int x, int z) {
        w.getChunk(x >> 4, z >> 4);
        return w.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z);
    }

    static void init() {
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents.ENTITY_LOAD.register((e, w) -> {
            if (!(e instanceof CorinthioNpcEntity npc) || !Corinthio.isActive(w.getServer())) return;
            java.util.UUID keep = CorinthioState.of(w.getServer()).wild.get(npc.npcId());
            if (keep != null && !keep.equals(npc.getUuid())) npc.discard();
        });
    }

    static void ensure(MinecraftServer s) {
        CorinthioState st = CorinthioState.of(s);
        if (st.landmarks >= VERSION) return;
        ServerWorld w = s.getOverworld();
        buildStone(w);
        SonsCamp.build(w);
        Camps.buildAll(w);
        spawnWildNpcs(w);
        st.landmarks = VERSION;
        st.markDirty();
    }

    private static void buildStone(ServerWorld w) {
        double[] b = toBlock(STONE_LAT, STONE_LON);
        int cx = (int) Math.round(b[0]), cz = (int) Math.round(b[1]);
        // the ground level is the median of the ground round about, so a tree trunk or the Stone itself does not count
        int[] ys = new int[8];
        for (int k = 0; k < 8; k++) ys[k] = top(w, cx + (int) Math.round(6 * Math.cos(k * Math.PI / 4)), cz + (int) Math.round(6 * Math.sin(k * Math.PI / 4)));
        java.util.Arrays.sort(ys);
        int y = ys[3];
        BlockPos.Mutable m = new BlockPos.Mutable();
        BlockState moss = Blocks.MOSSY_COBBLESTONE.getDefaultState(), stone = Blocks.STONE.getDefaultState(),
                path = Blocks.COARSE_DIRT.getDefaultState();
        // a level glade: trees and rock cut away, hollows filled, trodden earth near the Stone and grass round the edge
        BlockState grass = Blocks.GRASS_BLOCK.getDefaultState(), dirt = Blocks.DIRT.getDefaultState(), air = Blocks.AIR.getDefaultState();
        for (int dx = -8; dx <= 8; dx++) for (int dz = -8; dz <= 8; dz++) {
            int r2 = dx * dx + dz * dz;
            if (r2 > 64) continue;
            int x = cx + dx, z = cz + dz;
            for (int yy = y; yy < y + 28; yy++) w.setBlockState(m.set(x, yy, z), air);
            w.setBlockState(m.set(x, y - 1, z), r2 <= 18 ? path : grass);
            for (int yy = y - 2; yy > y - 10 && !w.getBlockState(m.set(x, yy, z)).isOpaqueFullCube(w, m); yy--) w.setBlockState(m, dirt);
        }
        w.getServer().getCommandManager().executeWithPrefix(w.getServer().getCommandSource().withSilent().withWorld(w),
                "kill @e[type=item_display,tag=sas_sword_in_stone]");        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++)
            w.setBlockState(m.set(cx + dx, y, cz + dz), (dx + dz) % 2 == 0 ? moss : stone);
        w.setBlockState(m.set(cx, y + 1, cz), Blocks.ANVIL.getDefaultState());
        // the sword itself, point down in the anvil
        String cmd = String.format(java.util.Locale.ROOT,
                "summon item_display %d.5 %.2f %d.5 {Tags:[\"sas_sword_in_stone\"],item:{id:\"minecraft:iron_sword\",count:1},"
                        + "transformation:{left_rotation:[0f,0f,0.9239f,0.3827f],right_rotation:[0f,0f,0f,1f],translation:[0f,0f,0f],scale:[1.6f,1.6f,1.6f]}}",
                cx, y + 2.35, cz);
        w.getServer().getCommandManager().executeWithPrefix(w.getServer().getCommandSource().withSilent().withWorld(w), cmd);
        SaintsAndSins.LOG.info("Raised the Stone on Howard's Knob at {} {} {}", cx, y, cz);
    }

    /** NPCs with an "at" position, standing where the story puts them. */
    static void spawnWildNpcs(ServerWorld w) {
        for (Content.Npc def : Content.NPCS.values()) {
            if (def.at() == null) continue;
            double[] b = parse(def.at());
            if (b == null) continue;
            int x = (int) Math.round(b[0]), z = (int) Math.round(b[1]);
            int y = top(w, x, z);
            for (CorinthioNpcEntity e : w.getEntitiesByClass(CorinthioNpcEntity.class, new Box(x - 24, y - 24, z - 24, x + 24, y + 24, z + 24),
                    e -> def.id().equals(e.npcId()))) e.discard();
            CorinthioNpcEntity e = SaintsAndSins.NPC.create(w);
            if (e == null) continue;
            e.refreshPositionAndAngles(x + 0.5, y, z + 0.5, 0f, 0f);
            e.apply(def);
            w.spawnEntity(e);
            CorinthioState st = CorinthioState.of(w.getServer());
            st.wild.put(def.id(), e.getUuid());
            st.markDirty();
        }
    }
}
