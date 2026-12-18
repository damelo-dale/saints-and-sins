package dev.saintsandsins.world;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.biome.source.BiomeSource;
import net.minecraft.world.biome.source.util.MultiNoiseUtil;

import java.util.stream.Stream;

/**
 * Biomes by real elevation: the valley towns (Boone, Banner Elk, Foscoe), the northern-hardwood slopes, and the
 * spruce-fir summits (Grandfather, Sugar, Beech). Each is a saintsandsins biome whose temperature is set high enough
 * that a thousand blocks of height never turn rain into permanent snow.
 */
public final class CorinthioBiomeSource extends BiomeSource {
    public static final MapCodec<CorinthioBiomeSource> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Biome.REGISTRY_CODEC.fieldOf("valley").forGetter(s -> s.valley),
            Biome.REGISTRY_CODEC.fieldOf("slopes").forGetter(s -> s.slopes),
            Biome.REGISTRY_CODEC.fieldOf("summit").forGetter(s -> s.summit)
    ).apply(i, i.stable(CorinthioBiomeSource::new)));

    final RegistryEntry<Biome> valley, slopes, summit;

    public CorinthioBiomeSource(RegistryEntry<Biome> valley, RegistryEntry<Biome> slopes, RegistryEntry<Biome> summit) {
        this.valley = valley;
        this.slopes = slopes;
        this.summit = summit;
    }

    @Override
    protected MapCodec<? extends BiomeSource> getCodec() { return CODEC; }

    @Override
    protected Stream<RegistryEntry<Biome>> biomeStream() { return Stream.of(valley, slopes, summit); }

    @Override
    public RegistryEntry<Biome> getBiome(int x, int y, int z, MultiNoiseUtil.MultiNoiseSampler noise) {
        int g = CorinthioWorld.get().surfaceY(x << 2, z << 2);
        return g > CorinthioWorld.SPRUCE_LINE ? summit : g > CorinthioWorld.HARDWOOD_LINE ? slopes : valley;
    }
}
