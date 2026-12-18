package dev.saintsandsins;

import dev.saintsandsins.npc.CorinthioNpcEntity;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class SaintsAndSins implements ModInitializer {
    public static final String MOD_ID = "saintsandsins";
    public static final Logger LOG = LoggerFactory.getLogger(MOD_ID);

    public static Identifier id(String path) { return Identifier.of(MOD_ID, path); }

    public static final EntityType<CorinthioNpcEntity> NPC = Registry.register(Registries.ENTITY_TYPE, id("npc"),
            EntityType.Builder.create(CorinthioNpcEntity::new, SpawnGroup.MISC).dimensions(0.6f, 1.8f).vehicleAttachment(net.minecraft.entity.player.PlayerEntity.VEHICLE_ATTACHMENT_POS).maxTrackingRange(10).build("npc"));

    @Override
    public void onInitialize() {
        if (System.getProperty("sas.floraPreview") != null) {   // offline forest check, see the floraPreview run in build.gradle
            try { dev.saintsandsins.world.FloraPreview.run(System.getProperty("sas.floraPreview")); } catch (Exception e) { e.printStackTrace(); }
            System.exit(0);
        }
        FabricDefaultAttributeRegistry.register(NPC, CorinthioNpcEntity.createAttributes());
        Registry.register(Registries.CHUNK_GENERATOR, id("corinthio"), dev.saintsandsins.world.CorinthioChunkGenerator.CODEC);
        Registry.register(Registries.BIOME_SOURCE, id("corinthio"), dev.saintsandsins.world.CorinthioBiomeSource.CODEC);
        Registry.register(Registries.CHUNK_GENERATOR, id("opening_hills"), dev.saintsandsins.world.OpeningChunkGenerator.CODEC);
        Content.init();
        Net.init();
        QuestService.init();
        dev.saintsandsins.rpg.Rpg.init();
        Commands.init();
        Corinthio.init();
        ModContent.init();
        Prologue.init();
        Creation.init();
    }
}
