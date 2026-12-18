package dev.saintsandsins.prof;

import com.google.gson.JsonObject;
import dev.saintsandsins.Content;
import dev.saintsandsins.npc.CorinthioNpcEntity;
import dev.saintsandsins.rpg.Combat;
import dev.saintsandsins.rpg.ItemDef;
import dev.saintsandsins.rpg.Rpg;
import dev.saintsandsins.rpg.RpgContent;
import dev.saintsandsins.rpg.RpgData;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.passive.AbstractHorseEntity;
import net.minecraft.entity.passive.HorseColor;
import net.minecraft.entity.passive.HorseEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Riding. Apprentice Riding (level 40) allows 60% mounts, Journeyman Riding (level 60) 100% mounts; both are bought
 * from riding trainers. A mount is an item ("Reins of ...") that summons a saddled horse, mule, camel or bone-horse
 * after a short cast outdoors and out of combat. Casting, gathering, crafting, taking a flight or getting off
 * sends it away.
 */
public final class Mounts {
    private Mounts() {}

    static final Map<UUID, AbstractHorseEntity> RIDING = new HashMap<>();
    static final long APPRENTICE_COST = 20_000, JOURNEYMAN_COST = 200_000;

    static void init() {
        ServerEntityEvents.ENTITY_LOAD.register((e, w) -> {
            if (e.getCommandTags().contains("sas_mount") && !RIDING.containsValue(e)) e.discard();
            else if (Professions.strayMarker(e)) e.discard();
        });
        ServerPlayConnectionEvents.DISCONNECT.register((h, s) -> dismount(h.player));
    }

    public static boolean mounted(ServerPlayerEntity p) { return RIDING.containsKey(p.getUuid()); }

    public static void dismount(ServerPlayerEntity p) {
        AbstractHorseEntity h = RIDING.remove(p.getUuid());
        if (h == null) return;
        if (p.getVehicle() == h) p.stopRiding();
        h.discard();
    }

    /** A mount item was used: summon it (after a cast), or send the current one away. */
    public static void use(ServerPlayerEntity p, RpgData d, ItemDef def) {
        if (mounted(p)) { dismount(p); return; }
        JsonObject u = def.use();
        int need = u.has("riding") ? u.get("riding").getAsInt() : 75;
        if (d.level < def.req()) { Combat.err(p, "You must reach level " + def.req() + " to use that."); return; }
        if (d.riding < need) { Combat.err(p, "Requires " + (need >= 150 ? "Journeyman" : "Apprentice") + " Riding"); return; }
        if (Combat.inCombat(p)) { Combat.err(p, "You can't mount while in combat."); return; }
        if (dev.saintsandsins.econ.Econ.flying(p) || p.hasVehicle()) return;
        if (p.isSubmergedInWater()) { Combat.err(p, "You can't mount here."); return; }
        if (!p.getServerWorld().isSkyVisible(p.getBlockPos().up())) { Combat.err(p, "You can't mount indoors."); return; }
        if (Combat.live(p).cast != null) { Combat.err(p, "Another action is in progress."); return; }
        Combat.startItemCast(p, Professions.cast("mount:" + def.id(), def.name().replace("Reins of the ", ""), def.base()), 3f);
    }

    static void finishSummon(ServerPlayerEntity p, RpgData d, String itemId) {
        ItemDef def = RpgContent.ITEMS.get(itemId);
        if (def == null || def.use() == null || mounted(p)) return;
        JsonObject u = def.use();
        ServerWorld w = p.getServerWorld();
        EntityType<?> type = Registries.ENTITY_TYPE.get(Identifier.of(u.has("entity") ? u.get("entity").getAsString() : "minecraft:horse"));
        Entity e = type.create(w);
        if (!(e instanceof AbstractHorseEntity h)) return;
        h.refreshPositionAndAngles(p.getX(), p.getY(), p.getZ(), p.getYaw(), 0);
        h.bondWithPlayer(p);
        if (h instanceof HorseEntity he && u.has("color")) {
            try { he.setVariant(HorseColor.valueOf(u.get("color").getAsString().toUpperCase())); } catch (IllegalArgumentException ignored) {}
        }
        h.saddle(new ItemStack(Items.SADDLE), null);
        if (u.has("armor")) h.equipStack(EquipmentSlot.BODY, new ItemStack(Registries.ITEM.get(Identifier.of(u.get("armor").getAsString()))));
        double speed = u.has("speed") ? u.get("speed").getAsDouble() : 60;
        EntityAttributeInstance ms = h.getAttributeInstance(EntityAttributes.GENERIC_MOVEMENT_SPEED);
        if (ms != null) ms.setBaseValue(0.1025 * (1 + speed / 100.0));
        EntityAttributeInstance js = h.getAttributeInstance(EntityAttributes.GENERIC_JUMP_STRENGTH);
        if (js != null) js.setBaseValue(0.7);
        h.setInvulnerable(true);
        h.addCommandTag("sas_mount");
        RIDING.put(p.getUuid(), h);
        w.spawnEntity(h);
        p.startRiding(h, true);
        w.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.ENTITY_HORSE_SADDLE, SoundCategory.PLAYERS, 0.8f, 1f);
    }

    static void tick(MinecraftServer s) {
        if (s.getTicks() % 5 != 0 || RIDING.isEmpty()) return;
        RIDING.entrySet().removeIf(en -> {
            ServerPlayerEntity p = s.getPlayerManager().getPlayer(en.getKey());
            AbstractHorseEntity h = en.getValue();
            if (p != null && !p.isDead() && p.getVehicle() == h && !h.isRemoved()) return false;
            h.discard();
            return true;
        });
    }

    static void train(ServerPlayerEntity p, RpgData d, int entity) {
        CorinthioNpcEntity n = Professions.trainer(p, entity);
        if (n == null) return;
        Content.Npc def = Content.NPCS.get(n.npcId());
        if (def == null || !def.role().equals("riding")) return;
        if (d.riding >= 150) { Combat.err(p, "There is nothing more I can teach you."); return; }
        boolean first = d.riding < 75;
        int lv = first ? 40 : 60;
        long cost = first ? APPRENTICE_COST : JOURNEYMAN_COST;
        if (d.level < lv) { Combat.err(p, "You must be level " + lv + " to learn that."); return; }
        if (d.copper < cost) { Combat.err(p, "You don't have enough money."); return; }
        d.copper -= cost;
        d.riding = first ? 75 : 150;
        p.sendMessage(Text.literal("You have learned a new skill: ").formatted(Formatting.YELLOW)
                .append(Text.literal("[" + (first ? "Apprentice" : "Journeyman") + " Riding]").formatted(Formatting.GOLD)), false);
        p.playSoundToPlayer(SoundEvents.ENTITY_PLAYER_LEVELUP, SoundCategory.PLAYERS, 0.5f, 1.4f);
        Rpg.dirty(p);
        Rpg.syncSoon(p);
    }

    public static String trainLabel(RpgData d) {
        if (d.riding >= 150) return null;
        return d.riding < 75 ? "Teach me to ride. (Apprentice Riding: level 40, 2g)" : "Teach me to ride faster. (Journeyman Riding: level 60, 20g)";
    }
}
