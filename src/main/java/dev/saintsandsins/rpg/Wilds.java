package dev.saintsandsins.rpg;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.saintsandsins.CorinthioState;
import dev.saintsandsins.SaintsAndSins;
import dev.saintsandsins.world.MapEdits;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.UnbreakableComponent;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.mob.Angerable;
import net.minecraft.entity.mob.HoglinEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.SlimeEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.Heightmap;

import java.util.*;

/**
 * The wild: camps of creatures that stand in the same places day and night and come back five minutes after they are
 * killed, as in a classic MMO zone. The land is cut into 56-block cells; about three in five hold a camp whose family
 * is drawn by terrain (valley, slopes, summit, water, ruins, outlaw camps) and whose level is the zone's.
 * <pre>
 *  beasts (wolves, hogs, bears, spiders) ≈ half the camps, people (bandits, cultists) ≈ a quarter,
 *  the dead (restless dead, frost dead, river haints, bog revenants) and stranger things (oozes, wind haints) the rest
 *  low-level wolves and bears are neutral (yellow) until struck; the rest attack on sight
 *  aggro radius = 12 + (mob level − your level) blocks, 4 to 24; a mob pulled 45 blocks from its camp gives up,
 *  heals and walks home; 3% of camps are led by a named rare with better loot
 * </pre>
 * No camps in or near towns, nor within 150 blocks of Pilgrim's Cross. Camps out of everyone's reach (140 blocks)
 * are cleared, and their creatures come back when someone returns.
 */
public final class Wilds {
    private Wilds() {}

    record Fam(String id, EntityType<?> type, String kind, Map<String, Integer> terrain, int min, int max, int packMin, int packMax,
               List<Map.Entry<Integer, String>> names, int neutralBelow, String rare, EntityType<?> leader,
               List<Map.Entry<Integer, String>> leaderNames, boolean helmet, int size, boolean elite) {
        String name(int lv, boolean lead) {
            List<Map.Entry<Integer, String>> l = lead && !leaderNames.isEmpty() ? leaderNames : names;
            for (var e : l) if (lv <= e.getKey()) return e.getValue();
            return l.get(l.size() - 1).getValue();
        }
    }

    static volatile List<Fam> FAMS = List.of();

    public static void load(List<JsonObject> list) {
        List<Fam> out = new ArrayList<>();
        for (JsonObject o : list) {
            try {
                Map<String, Integer> terr = new LinkedHashMap<>();
                for (var e : o.getAsJsonObject("terrain").entrySet()) terr.put(e.getKey(), e.getValue().getAsInt());
                JsonArray lv = o.getAsJsonArray("levels"), pk = o.getAsJsonArray("pack");
                JsonObject lead = o.has("leader") ? o.getAsJsonObject("leader") : null;
                out.add(new Fam(o.get("id").getAsString(), type(o.get("entity").getAsString()), o.get("kind").getAsString(), terr,
                        lv.get(0).getAsInt(), lv.get(1).getAsInt(), pk.get(0).getAsInt(), pk.get(1).getAsInt(), names(o.getAsJsonArray("names")),
                        o.has("neutral_below") ? o.get("neutral_below").getAsInt() : 0, o.has("rare") ? o.get("rare").getAsString() : null,
                        lead == null ? null : type(lead.get("entity").getAsString()), lead == null ? List.of() : names(lead.getAsJsonArray("names")),
                        o.has("helmet") && o.get("helmet").getAsBoolean(), o.has("size") ? o.get("size").getAsInt() : 1,
                        o.has("elite") && o.get("elite").getAsBoolean()));
            } catch (Exception ex) {
                SaintsAndSins.LOG.error("Bad wild family {}: {}", o.get("id"), ex.toString());
            }
        }
        FAMS = List.copyOf(out);
    }

    static EntityType<?> type(String id) { return Registries.ENTITY_TYPE.get(Identifier.of(id)); }

    static List<Map.Entry<Integer, String>> names(JsonArray a) {
        List<Map.Entry<Integer, String>> l = new ArrayList<>();
        if (a.size() == 2 && a.get(0).isJsonPrimitive()) { l.add(Map.entry(a.get(0).getAsInt(), a.get(1).getAsString())); return l; }
        for (JsonElement e : a) { JsonArray x = e.getAsJsonArray(); l.add(Map.entry(x.get(0).getAsInt(), x.get(1).getAsString())); }
        return l;
    }

    // ------------------------------------------------------------------ camps

    static final int CELL = 56;
    static final class Camp {
        long key; int x, z, lv; Fam fam;
        Slot[] slots;
    }
    static final class Slot {
        Camp camp; boolean leader, rare;
        MobEntity mob; long respawnAt;
    }
    static final Map<Long, Camp> CAMPS = new HashMap<>();
    static final Map<UUID, Slot> BY_MOB = new HashMap<>();
    static final Set<Long> EMPTY = new HashSet<>();
    static boolean hooked;

    /** Forget every camp when a world closes, so another world opened in the same session starts clean. */
    public static void reset() { CAMPS.clear(); BY_MOB.clear(); EMPTY.clear(); }

    public static boolean isWild(Entity e) { return e.getCommandTags().contains("sas_wild"); }

    public static String kind(Entity e) {
        for (String t : e.getCommandTags()) if (t.startsWith("sas_kind_")) return t.substring(9);
        return "beast";
    }

    static final Set<String> SAFE = Set.of("capital", "town", "village", "settlement", "outpost", "castle");

    /** Terrain tags at a spot ([valley|slopes|summit], then water / ruin / camp if they apply), or null where nothing wild belongs. */
    public static List<String> terrain(ServerWorld w, int x, int z) {
        CorinthioState st = CorinthioState.of(w.getServer());
        if (Math.hypot(x - st.hubX, z - st.hubZ) < 150) return null;
        MapEdits.Feature f = MapEdits.featureAt(x, z);
        if (f != null && SAFE.contains(f.type())) return null;
        int y = w.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z);
        String path = w.getBiome(new BlockPos(x, y, z)).getKey().map(k -> k.getValue().getPath()).orElse("");
        List<String> tags = new ArrayList<>();
        tags.add(path.contains("summit") ? "summit" : path.contains("slopes") ? "slopes" : "valley");
        boolean water = false;
        for (int a = 0; a < 8 && !water; a++) {
            int sx = x + (int) Math.round(Math.cos(a * Math.PI / 4) * 5), sz = z + (int) Math.round(Math.sin(a * Math.PI / 4) * 5);
            int sy = w.getTopY(Heightmap.Type.MOTION_BLOCKING, sx, sz) - 1;
            water = !w.getFluidState(new BlockPos(sx, sy, sz)).isEmpty();
        }
        if (water) tags.add("water");
        if (f != null && (f.type().equals("ruin") || f.type().equals("dungeon") || f.type().equals("temple"))) tags.add("ruin");
        if (f != null && f.type().equals("camp")) tags.add("camp");
        return tags;
    }

    /** Ground that belongs to the land rather than to a building: soil, rock, sand, gravel, snow and ice. */
    public static boolean natural(net.minecraft.block.BlockState s) {
        return s.isIn(net.minecraft.registry.tag.BlockTags.DIRT) || s.isIn(net.minecraft.registry.tag.BlockTags.BASE_STONE_OVERWORLD)
                || s.isIn(net.minecraft.registry.tag.BlockTags.SAND) || s.isIn(net.minecraft.registry.tag.BlockTags.ICE) || s.isIn(net.minecraft.registry.tag.BlockTags.SNOW)
                || s.isOf(net.minecraft.block.Blocks.GRAVEL) || s.isOf(net.minecraft.block.Blocks.CLAY) || s.isOf(net.minecraft.block.Blocks.SNOW_BLOCK)
                || s.isOf(net.minecraft.block.Blocks.DIRT_PATH) || s.isOf(net.minecraft.block.Blocks.MOSSY_COBBLESTONE) || s.isOf(net.minecraft.block.Blocks.COBBLESTONE);
    }

    static long cellKey(int cx, int cz) { return ((long) cx << 32) ^ (cz & 0xffffffffL); }

    static Camp create(ServerWorld w, long key, int cx, int cz) {
        Random r = new Random(w.getSeed() ^ (key * 0x5DEECE66DL + 11));
        if (r.nextDouble() > 0.6) { EMPTY.add(key); return null; }
        int x = 0, z = 0;
        boolean found = false;
        for (int k = 0; k < 5 && !found; k++) {
            x = cx * CELL + 10 + r.nextInt(CELL - 20); z = cz * CELL + 10 + r.nextInt(CELL - 20);
            if (!w.getChunkManager().isChunkLoaded(x >> 4, z >> 4)) return null;
            BlockPos g = new BlockPos(x, w.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z) - 1, z);
            found = natural(w.getBlockState(g)) || !w.getFluidState(g).isEmpty();
        }
        if (!found) { EMPTY.add(key); return null; }
        List<String> tags = terrain(w, x, z);
        if (tags == null) { EMPTY.add(key); return null; }
        int y = w.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z);
        int zl = MobLevels.zoneLevel(w.getServer(), x, y, z);
        int total = 0;
        List<Fam> fams = new ArrayList<>();
        List<Integer> wts = new ArrayList<>();
        for (Fam f : FAMS) {
            if (zl < f.min() - 1 || zl > f.max() + 2) continue;
            int wt = 0;
            for (String t : tags) wt += f.terrain().getOrDefault(t, 0);
            if (wt <= 0) continue;
            fams.add(f); wts.add(wt); total += wt;
        }
        if (total == 0) { EMPTY.add(key); return null; }
        int roll = r.nextInt(total);
        Fam fam = fams.get(fams.size() - 1);
        for (int i = 0; i < fams.size(); i++) { roll -= wts.get(i); if (roll < 0) { fam = fams.get(i); break; } }
        Camp c = new Camp();
        c.key = key; c.x = x; c.z = z; c.fam = fam;
        c.lv = Math.max(fam.min(), Math.min(fam.max(), zl + r.nextInt(3) - 1));
        int n = fam.packMin() + r.nextInt(fam.packMax() - fam.packMin() + 1);
        boolean lead = fam.leader() != null && n >= 2;
        c.slots = new Slot[n];
        for (int i = 0; i < n; i++) { Slot s = new Slot(); s.camp = c; s.leader = lead && i == 0; c.slots[i] = s; }
        return c;
    }

    public static void tick(MinecraftServer s) {
        if (!hooked) {
            hooked = true;
            ServerEntityEvents.ENTITY_LOAD.register((e, w) -> { if (isWild(e) && !BY_MOB.containsKey(e.getUuid())) e.discard(); });
        }
        long t = s.getTicks();
        if (t % 10 != 3) return;
        ServerWorld w = s.getOverworld();
        List<ServerPlayerEntity> players = new ArrayList<>();
        for (ServerPlayerEntity p : s.getPlayerManager().getPlayerList()) if (p.getServerWorld() == w && !p.isSpectator()) players.add(p);
        if (t % 40 == 3) for (ServerPlayerEntity p : players) {
            int pcx = Math.floorDiv((int) p.getX(), CELL), pcz = Math.floorDiv((int) p.getZ(), CELL);
            for (int dx = -2; dx <= 2; dx++)
                for (int dz = -2; dz <= 2; dz++) {
                    long key = cellKey(pcx + dx, pcz + dz);
                    if (EMPTY.contains(key) || CAMPS.containsKey(key)) continue;
                    Camp c = create(w, key, pcx + dx, pcz + dz);
                    if (c != null) CAMPS.put(key, c);
                }
        }
        long now = w.getTime();
        Iterator<Camp> it = CAMPS.values().iterator();
        while (it.hasNext()) {
            Camp c = it.next();
            double near = Double.MAX_VALUE;
            for (ServerPlayerEntity p : players) near = Math.min(near, Math.hypot(p.getX() - c.x, p.getZ() - c.z));
            if (near > 140) {
                for (Slot sl : c.slots) if (sl.mob != null) { BY_MOB.remove(sl.mob.getUuid()); sl.mob.discard(); }
                it.remove();
                continue;
            }
            for (Slot sl : c.slots) {
                if (sl.mob != null && sl.mob.isRemoved()) {
                    boolean killed = sl.mob.getRemovalReason() == Entity.RemovalReason.KILLED;
                    BY_MOB.remove(sl.mob.getUuid());
                    sl.mob = null;
                    sl.respawnAt = killed ? now + (sl.rare ? 18000 : 6000) : now;
                }
                if (sl.mob == null) {
                    if (now >= sl.respawnAt && w.getChunkManager().isChunkLoaded(c.x >> 4, c.z >> 4) && near > 24) spawn(w, sl);
                    continue;
                }
                behave(w, sl, players);
            }
        }
    }

    static boolean waterFamily(Fam f) { return f.terrain().containsKey("water"); }

    static void spawn(ServerWorld w, Slot sl) {
        Camp c = sl.camp;
        Fam f = c.fam;
        Random r = new Random();
        BlockPos at = null;
        for (int k = 0; k < 10 && at == null; k++) {
            int x = c.x + r.nextInt(9) - 4, z = c.z + r.nextInt(9) - 4;
            int y = w.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z);
            BlockPos p = new BlockPos(x, y, z);
            boolean wet = !w.getFluidState(p.down()).isEmpty() || !w.getFluidState(p).isEmpty();
            if (wet && !waterFamily(f)) continue;
            if (!wet && !natural(w.getBlockState(p.down()))) continue;
            at = p;
        }
        if (at == null) { sl.respawnAt = w.getTime() + 600; return; }
        boolean rare = f.rare() != null && sl == c.slots[0] && r.nextDouble() < 0.03;
        EntityType<?> type = sl.leader && f.leader() != null ? f.leader() : f.type();
        Entity e = type.create(w);
        if (!(e instanceof MobEntity m)) { sl.respawnAt = Long.MAX_VALUE; return; }
        m.refreshPositionAndAngles(at.getX() + .5, at.getY(), at.getZ() + .5, r.nextFloat() * 360, 0);
        m.initialize(w, w.getLocalDifficulty(at), SpawnReason.EVENT, null);
        if (m instanceof SlimeEntity sm) sm.setSize(f.size(), true);
        if (m instanceof HoglinEntity h) h.setImmuneToZombification(true);
        if (m.isBaby()) m.setBaby(false);
        int lv = Math.max(1, Math.min(60, c.lv + r.nextInt(3) - 1));
        String name = rare ? f.rare() : f.name(lv, sl.leader);
        if (rare) lv = Math.min(60, lv + 2);
        m.setCustomName(Text.literal(name));
        m.setCustomNameVisible(false);
        m.addCommandTag("sas_wild");
        m.addCommandTag("sas_kind_" + f.kind());
        if (rare) m.addCommandTag("sas_rare");
        if (f.elite()) m.addCommandTag("sas_elite");
        if (lv < f.neutralBelow() && !rare) m.addCommandTag("sas_neutral");
        MobLevels.apply(m, lv);
        if (rare || f.elite()) {
            EntityAttributeInstance hp = m.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH);
            if (hp != null) {
                hp.addPersistentModifier(new EntityAttributeModifier(SaintsAndSins.id("wild_elite"), f.elite() ? 2.0 : 0.6, EntityAttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
                m.setHealth(m.getMaxHealth());
            }
        }
        EntityAttributeInstance fr = m.getAttributeInstance(EntityAttributes.GENERIC_FOLLOW_RANGE);
        if (fr != null) fr.setBaseValue(16);
        if ((f.helmet() || f.kind().equals("undead")) && m.getEquippedStack(EquipmentSlot.HEAD).isEmpty()) {
            ItemStack cap = new ItemStack(Items.LEATHER_HELMET);
            cap.set(DataComponentTypes.UNBREAKABLE, new UnbreakableComponent(false));
            m.equipStack(EquipmentSlot.HEAD, cap);
        }
        for (EquipmentSlot es : EquipmentSlot.values()) m.setEquipmentDropChance(es, 0f);
        m.setPersistent();
        sl.mob = m;
        sl.rare = rare;
        BY_MOB.put(m.getUuid(), sl);
        w.spawnEntity(m);
    }

    /** Aggro by level difference for the beasts that would otherwise only defend themselves; leashing for everyone. */
    static void behave(ServerWorld w, Slot sl, List<ServerPlayerEntity> players) {
        MobEntity m = sl.mob;
        Camp c = sl.camp;
        double home = Math.hypot(m.getX() - c.x, m.getZ() - c.z);
        if (home > 45) {
            m.setTarget(null);
            Party.untag(m);
            if (m instanceof Angerable a) a.stopAnger();
            m.setHealth(m.getMaxHealth());
            m.getNavigation().startMovingTo(c.x + .5, w.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, c.x, c.z), c.z + .5, 1.3);
            return;
        }
        if (m.getTarget() == null && home > 16) m.getNavigation().startMovingTo(c.x + .5, m.getY(), c.z + .5, 1.0);
        if (m.getTarget() != null || m.getCommandTags().contains("sas_neutral")) return;
        int lv = MobLevels.level(m);
        ServerPlayerEntity best = null;
        double bestD = Double.MAX_VALUE;
        for (ServerPlayerEntity p : players) {
            if (p.isCreative() || p.isInvisible() || p.isDead()) continue;
            int pl = Rpg.data(p).level;
            double r = Math.max(4, Math.min(24, 12 + lv - pl)), d2 = p.squaredDistanceTo(m);
            if (d2 > r * r || d2 >= bestD || !m.canSee(p)) continue;
            best = p; bestD = d2;
        }
        if (best == null) return;
        if (m instanceof Angerable a) { a.setAngryAt(best.getUuid()); a.chooseRandomAngerTime(); }
        m.setTarget(best);
    }

    /** Called when a player kills a wild creature: trade goods, a carcass for skinners, a rare's prize. */
    static void onKill(ServerPlayerEntity p, List<ServerPlayerEntity> sharers, RpgData d, MobEntity mob, int lv) {
        String kind = kind(mob);
        dev.saintsandsins.prof.Professions.killDrops(p, sharers, kind, lv);
        if (kind.equals("beast")) dev.saintsandsins.prof.Professions.corpse(p.getServerWorld(), mob, lv);
        if (mob.getCommandTags().contains("sas_rare") || mob.getCommandTags().contains("sas_elite"))
            Rpg.bonusLoot(p, sharers, lv, kind.equals("beast") ? "beast" : "monster", Combat.RNG.nextDouble() < 0.3 ? Quality.RARE : Quality.UNCOMMON);
    }
}
