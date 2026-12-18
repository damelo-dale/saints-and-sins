package dev.saintsandsins;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.minecraft.entity.passive.ParrotEntity;
import net.minecraft.entity.passive.RabbitEntity;
import net.minecraft.entity.passive.WolfEntity;
import net.minecraft.entity.passive.WolfVariant;
import net.minecraft.entity.passive.WolfVariants;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;

/**
 * Native coats for the vanilla animals that stand in for the High Country's wildlife: Eastern cottontails are brown,
 * the flocks of parrots in the river bottoms are Carolina parakeets (green), and the wolves are gray timber wolves
 * or the smaller, rust-flanked red wolf. Set from each animal's UUID, so a reload never changes a coat.
 */
final class Fauna {
    private Fauna() {}

    private static final java.util.List<RegistryKey<WolfVariant>> WOLVES = java.util.List.of(
            WolfVariants.WOODS, WolfVariants.WOODS, WolfVariants.BLACK, WolfVariants.RUSTY, WolfVariants.RUSTY);

    static void init() {
        ServerEntityEvents.ENTITY_LOAD.register((e, w) -> {
            if (!(e instanceof RabbitEntity) && !(e instanceof ParrotEntity) && !(e instanceof WolfEntity)) return;
            if (!Corinthio.isActive(w.getServer())) return;
            if (e instanceof RabbitEntity r && r.getVariant() != RabbitEntity.RabbitType.BROWN) r.setVariant(RabbitEntity.RabbitType.BROWN);
            else if (e instanceof ParrotEntity p && p.getVariant() != ParrotEntity.Variant.GREEN) p.setVariant(ParrotEntity.Variant.GREEN);
            else if (e instanceof WolfEntity wolf && !wolf.isTamed()) {
                RegistryKey<WolfVariant> want = WOLVES.get(Math.floorMod(wolf.getUuid().hashCode(), WOLVES.size()));
                if (!wolf.getVariant().matchesKey(want))
                    w.getRegistryManager().get(RegistryKeys.WOLF_VARIANT).getEntry(want).ifPresent(wolf::setVariant);
            }
        });
    }
}
