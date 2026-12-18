package dev.saintsandsins.world;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.ChunkRegion;
import net.minecraft.world.HeightLimitView;
import net.minecraft.world.Heightmap;
import net.minecraft.world.biome.source.BiomeAccess;
import net.minecraft.world.biome.source.BiomeSource;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.ChunkSection;
import net.minecraft.world.chunk.PalettedContainer;
import net.minecraft.world.gen.GenerationStep;
import net.minecraft.world.gen.StructureAccessor;
import net.minecraft.world.gen.chunk.Blender;
import net.minecraft.world.gen.chunk.ChunkGenerator;
import net.minecraft.world.gen.chunk.VerticalBlockSample;
import net.minecraft.world.gen.noise.NoiseConfig;

import java.util.EnumSet;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * The world the opening scenes are played in (type saintsandsins:opening_hills): endless rolling grassland with
 * trees and flowers from its biome, so every set stands in real country with no edge to the world anywhere.
 * Sets level the ground under themselves and blend it back into these hills.
 */
public final class OpeningChunkGenerator extends ChunkGenerator {
    public static final MapCodec<OpeningChunkGenerator> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            BiomeSource.CODEC.fieldOf("biome_source").forGetter(ChunkGenerator::getBiomeSource)
    ).apply(i, i.stable(OpeningChunkGenerator::new)));

    private static final BlockState STONE = Blocks.STONE.getDefaultState(), DIRT = Blocks.DIRT.getDefaultState(),
            GRASS = Blocks.GRASS_BLOCK.getDefaultState(), BEDROCK = Blocks.BEDROCK.getDefaultState();

    public OpeningChunkGenerator(BiomeSource biomeSource) { super(biomeSource); }

    @Override
    protected MapCodec<? extends ChunkGenerator> getCodec() { return CODEC; }

    /** The natural ground height (the y of the grass) at a column. */
    public static int surface(int x, int z) {
        double h = 66 + 9 * noise(x / 96.0, z / 96.0, 11) + 3.5 * noise(x / 37.0, z / 37.0, 23) + 1.2 * noise(x / 13.0, z / 13.0, 37);
        return (int) Math.floor(h);
    }

    // smooth value noise in [-1, 1]
    private static double noise(double x, double z, int seed) {
        int x0 = (int) Math.floor(x), z0 = (int) Math.floor(z);
        double fx = x - x0, fz = z - z0;
        double u = fx * fx * (3 - 2 * fx), v = fz * fz * (3 - 2 * fz);
        double a = hash(x0, z0, seed), b = hash(x0 + 1, z0, seed), c = hash(x0, z0 + 1, seed), d = hash(x0 + 1, z0 + 1, seed);
        return (a + (b - a) * u) + ((c + (d - c) * u) - (a + (b - a) * u)) * v;
    }
    private static double hash(int x, int z, int seed) {
        long h = x * 374761393L + z * 668265263L + seed * 2147483647L;
        h = (h ^ (h >>> 13)) * 1274126177L;
        h ^= h >>> 16;
        return ((h & 0xFFFF) / 32767.5) - 1;
    }

    @Override
    public CompletableFuture<Chunk> populateNoise(Blender blender, NoiseConfig noiseConfig, StructureAccessor structureAccessor, Chunk chunk) {
        int x0 = chunk.getPos().getStartX(), z0 = chunk.getPos().getStartZ();
        int bottom = chunk.getBottomY();
        int[] top = new int[256];
        int min = Integer.MAX_VALUE;
        for (int k = 0; k < 256; k++) { top[k] = surface(x0 + (k & 15), z0 + (k >> 4)); min = Math.min(min, top[k]); }
        ChunkSection[] sections = chunk.getSectionArray();
        for (int si = 0; si < sections.length; si++) {
            int sy = bottom + si * 16;
            if (sy + 15 < min - 4 && sy > bottom) {
                sections[si] = new ChunkSection(new PalettedContainer<>(Block.STATE_IDS, STONE, PalettedContainer.PaletteProvider.BLOCK_STATE),
                        sections[si].getBiomeContainer());
                continue;
            }
            ChunkSection section = sections[si];
            for (int ly = 0; ly < 16; ly++) {
                int y = sy + ly;
                for (int k = 0; k < 256; k++) {
                    int t = top[k];
                    if (y > t) continue;
                    BlockState s = y == bottom ? BEDROCK : y == t ? GRASS : y > t - 4 ? DIRT : STONE;
                    section.setBlockState(k & 15, ly, k >> 4, s, false);
                }
            }
        }
        Heightmap.populateHeightmaps(chunk, EnumSet.of(Heightmap.Type.OCEAN_FLOOR_WG, Heightmap.Type.WORLD_SURFACE_WG));
        return CompletableFuture.completedFuture(chunk);
    }

    @Override
    public void carve(ChunkRegion chunkRegion, long seed, NoiseConfig noiseConfig, BiomeAccess biomeAccess, StructureAccessor structureAccessor, Chunk chunk, GenerationStep.Carver carverStep) {}
    @Override
    public void buildSurface(ChunkRegion region, StructureAccessor structures, NoiseConfig noiseConfig, Chunk chunk) {}
    @Override
    public void populateEntities(ChunkRegion region) {}
    @Override
    public int getWorldHeight() { return 256; }
    @Override
    public int getSeaLevel() { return 40; }
    @Override
    public int getMinimumY() { return 0; }
    @Override
    public int getHeight(int x, int z, Heightmap.Type heightmap, HeightLimitView world, NoiseConfig noiseConfig) { return surface(x, z) + 1; }

    @Override
    public VerticalBlockSample getColumnSample(int x, int z, HeightLimitView world, NoiseConfig noiseConfig) {
        int top = surface(x, z), bottom = world.getBottomY();
        BlockState[] states = new BlockState[world.getHeight()];
        for (int i = 0; i < states.length; i++) {
            int y = bottom + i;
            states[i] = y < top - 3 ? STONE : y < top ? DIRT : y == top ? GRASS : Blocks.AIR.getDefaultState();
        }
        return new VerticalBlockSample(bottom, states);
    }

    @Override
    public void getDebugHudText(List<String> text, NoiseConfig noiseConfig, BlockPos pos) { text.add("Opening hills"); }
}
