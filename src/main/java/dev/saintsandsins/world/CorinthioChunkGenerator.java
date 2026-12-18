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
 * Corinthio's overworld generator (type saintsandsins:corinthio): the real High Country at 1:1, from {@link CorinthioWorld}.
 * Its presence is also how the mod knows it is running in a Corinthio world.
 */
public final class CorinthioChunkGenerator extends ChunkGenerator {
    public static final MapCodec<CorinthioChunkGenerator> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            BiomeSource.CODEC.fieldOf("biome_source").forGetter(ChunkGenerator::getBiomeSource)
    ).apply(i, i.stable(CorinthioChunkGenerator::new)));

    private static final BlockState STONE = Blocks.STONE.getDefaultState(), DEEPSLATE = Blocks.DEEPSLATE.getDefaultState(),
            BEDROCK = Blocks.BEDROCK.getDefaultState();

    public CorinthioChunkGenerator(BiomeSource biomeSource) {
        super(biomeSource);
    }

    public CorinthioWorld world() { return CorinthioWorld.get(); }

    @Override
    protected MapCodec<? extends ChunkGenerator> getCodec() { return CODEC; }

    @Override
    public CompletableFuture<Chunk> populateNoise(Blender blender, NoiseConfig noiseConfig, StructureAccessor structureAccessor, Chunk chunk) {
        int x0 = chunk.getPos().getStartX(), z0 = chunk.getPos().getStartZ();
        int bottom = chunk.getBottomY();
        ChunkBuf buf = world().generate(x0, z0, bottom, chunk.getTopY() - 1);
        ChunkSection[] sections = chunk.getSectionArray();
        for (int si = 0; si < sections.length; si++) {
            int sy = bottom + si * 16;
            if (sy + 15 < buf.minY && sy > bottom) {
                // solid rock under the surface band: one single-state section instead of 4096 block writes
                BlockState rock = sy < 0 ? DEEPSLATE : STONE;
                sections[si] = new ChunkSection(new PalettedContainer<>(Block.STATE_IDS, rock, PalettedContainer.PaletteProvider.BLOCK_STATE),
                        sections[si].getBiomeContainer());
                continue;
            }
            ChunkSection section = sections[si];
            for (int ly = 0; ly < 16; ly++) {
                int y = sy + ly;
                if (y > buf.maxY) break;
                if (y < buf.minY) {
                    BlockState fill = y == bottom ? BEDROCK : y < 0 ? DEEPSLATE : STONE;
                    for (int k = 0; k < 256; k++) section.setBlockState(k & 15, ly, k >> 4, fill, false);
                    continue;
                }
                int base = (y - buf.minY) << 8;
                for (int k = 0; k < 256; k++) {
                    BlockState s = buf.s[base | k];
                    if (s != null && !s.isAir()) section.setBlockState(k & 15, ly, k >> 4, s, false);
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
    public int getWorldHeight() { return 1600; }

    @Override
    public int getSeaLevel() { return 63; }

    @Override
    public int getMinimumY() { return -64; }

    @Override
    public int getHeight(int x, int z, Heightmap.Type heightmap, HeightLimitView world, NoiseConfig noiseConfig) {
        return world().surfaceY(x, z) + 1;
    }

    @Override
    public VerticalBlockSample getColumnSample(int x, int z, HeightLimitView world, NoiseConfig noiseConfig) {
        int top = world().surfaceY(x, z);
        int bottom = world.getBottomY();
        BlockState[] states = new BlockState[world.getHeight()];
        for (int i = 0; i < states.length; i++) {
            int y = bottom + i;
            states[i] = y < top - 3 ? STONE : y < top ? Blocks.DIRT.getDefaultState()
                    : y == top ? Blocks.GRASS_BLOCK.getDefaultState() : Blocks.AIR.getDefaultState();
        }
        return new VerticalBlockSample(bottom, states);
    }

    @Override
    public void getDebugHudText(List<String> text, NoiseConfig noiseConfig, BlockPos pos) {
        text.add("Corinthio 1:1 (" + (pos.getY() - 63 + CorinthioWorld.BASE_ELEVATION) + " m above sea level)");
    }
}
