package dev.saintsandsins;

import dev.saintsandsins.world.CorinthioChunkGenerator;
import dev.saintsandsins.world.CorinthioWorld;
import dev.saintsandsins.world.RegionData;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.world.border.WorldBorder;

/**
 * The mod is switched on only in worlds created with the "Corinthio" world type, whose overworld uses
 * {@link CorinthioChunkGenerator}: the real High Country of North Carolina at 1:1.
 */
public final class Corinthio {
    private Corinthio() {}

    public static boolean isActive(MinecraftServer server) {
        if (server == null) return false;
        ServerWorld o = server.getOverworld();
        return o != null && o.getChunkManager().getChunkGenerator() instanceof CorinthioChunkGenerator;
    }

    static void init() {
        Landmarks.init();
        Fauna.init();
        ServerLifecycleEvents.SERVER_STARTED.register(s -> {
            if (!isActive(s)) return;
            SaintsAndSins.LOG.info("Corinthio world detected: Saints & Sins is active");
            border(s);
            if (!CorinthioState.of(s).hubBuilt) placeSpawn(s);
            Hub.ensure(s);
            Landmarks.ensure(s);
            SiteCheck.startupCheck();
        });
    }

    /** Pilgrim's Cross stands on Sanford Mall, the lawn at the heart of Appalachian State's campus in Boone. */
    private static void placeSpawn(MinecraftServer s) {
        RegionData d = CorinthioWorld.get().data;
        // fallback: the mall's coordinates (36.2142 N, 81.6795 W) in the region's projection
        int x = (int) Math.round((-81.6795 - d.lon0) * 111320.0 * Math.cos(Math.toRadians(d.lat0)));
        int z = (int) Math.round(-(36.2142 - d.lat0) * 110574.0);
        for (RegionData.Named n : d.named)
            if (n.name().equalsIgnoreCase("Sanford Mall")) { x = n.x(); z = n.z(); break; }
        int y = CorinthioWorld.get().surfaceY(x, z) + 1;
        s.getOverworld().setSpawnPos(new net.minecraft.util.math.BlockPos(x, y, z), 0f);
        SaintsAndSins.LOG.info("Corinthio spawn: Sanford Mall at {} {} {}", x, y, z);
    }

    /** The edge of the mapped land: a world border just inside the data's box. */
    private static void border(MinecraftServer s) {
        RegionData d = CorinthioWorld.get().data;
        double cx = (d.minX + d.maxX) / 2.0, cz = (d.minZ + d.maxZ) / 2.0;
        double size = Math.max(d.maxX - d.minX, d.maxZ - d.minZ) - 32;   // the box is near-square; a sliver past it repeats its edge
        WorldBorder b = s.getOverworld().getWorldBorder();
        if (Math.abs(b.getCenterX() - cx) > 1 || Math.abs(b.getCenterZ() - cz) > 1 || Math.abs(b.getSize() - size) > 1) {
            b.setCenter(cx, cz);
            b.setSize(size);
            SaintsAndSins.LOG.info("Corinthio border: centre {} {}, {} blocks", (int) cx, (int) cz, (int) size);
        }
    }
}
