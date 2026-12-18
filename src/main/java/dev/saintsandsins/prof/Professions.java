package dev.saintsandsins.prof;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.saintsandsins.Content;
import dev.saintsandsins.Corinthio;
import dev.saintsandsins.Net;
import dev.saintsandsins.SaintsAndSins;
import dev.saintsandsins.npc.CorinthioNpcEntity;
import dev.saintsandsins.rpg.Combat;
import dev.saintsandsins.rpg.ItemDef;
import dev.saintsandsins.rpg.MobLevels;
import dev.saintsandsins.rpg.Rpg;
import dev.saintsandsins.rpg.RpgContent;
import dev.saintsandsins.rpg.RpgData;
import dev.saintsandsins.rpg.Wilds;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.decoration.InteractionEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.Heightmap;
import net.minecraft.world.PersistentState;

import java.util.*;

/**
 * Classic-MMO professions. Gathering: Mining (ore veins on hillsides), Herbalism (herbs in the grass) and Skinning
 * (the carcasses of beasts). Crafting: Blacksmithing, Leatherworking, Tailoring and Alchemy, with Cooking and First Aid
 * as secondary skills anyone may learn. Two primary professions at most. Skill runs 1–300 through four ranks bought
 * from trainers (Apprentice 75, Journeyman 150, Expert 225, Artisan 300); recipes are bought from the same trainers.
 * <pre>
 *  each recipe or node has four thresholds: orange (learned) → yellow → green → grey
 *  skill-up chance: 100% while orange, then (grey − skill) / (grey − yellow), nothing once grey
 *  skinning a beast needs skill 1 (level ≤ 10), (level − 10) × 10 (level ≤ 20), level × 5 above
 * </pre>
 * A gather or a craft is a short cast that moving interrupts. Veins and herbs sit one to a 40-block cell, chosen by
 * terrain and the zone's level, and grow back elsewhere in the cell five minutes after they are taken.
 */
public final class Professions {
    private Professions() {}

    public static final Map<String, String> NAMES = new LinkedHashMap<>();
    static {
        NAMES.put("mining", "Mining"); NAMES.put("herbalism", "Herbalism"); NAMES.put("skinning", "Skinning");
        NAMES.put("blacksmithing", "Blacksmithing"); NAMES.put("leatherworking", "Leatherworking"); NAMES.put("tailoring", "Tailoring");
        NAMES.put("alchemy", "Alchemy"); NAMES.put("cooking", "Cooking"); NAMES.put("first_aid", "First Aid");
    }
    public static final Set<String> SECONDARY = Set.of("cooking", "first_aid");
    static final String[] RANK = {"Apprentice", "Journeyman", "Expert", "Artisan"};
    static final int[] RANK_CAP = {75, 150, 225, 300}, RANK_LEVEL = {5, 10, 20, 35};
    static final long[] RANK_COST = {10, 500, 2500, 10000};
    static final String SEP = "\u001f";
    static final Random RNG = new Random();

    public record Recipe(String id, String prof, String product, int count, Map<String, Integer> reagents, int[] skill, long cost, String station) {}
    public record NodeKind(String id, String name, String prof, int tier, int req, String block, String item, String bonus, String meat, String cloth,
                           int pullsMin, int pullsMax, String gem, double gemChance, double rare, Set<Integer> rareTiers) {}

    public static volatile Map<String, Recipe> RECIPES = Map.of();
    static volatile List<NodeKind> NODES = List.of();
    static volatile NodeKind[] SKIN = new NodeKind[0];

    public static void load(List<JsonObject> recipes, List<JsonObject> gathering) {
        Map<String, Recipe> r = new LinkedHashMap<>();
        for (JsonObject o : recipes) {
            Map<String, Integer> reag = new LinkedHashMap<>();
            for (var e : o.getAsJsonObject("reagents").entrySet()) reag.put(e.getKey(), e.getValue().getAsInt());
            JsonArray s = o.getAsJsonArray("skill");
            int[] sk = {s.get(0).getAsInt(), s.get(1).getAsInt(), s.get(2).getAsInt(), s.get(3).getAsInt()};
            r.put(o.get("id").getAsString(), new Recipe(o.get("id").getAsString(), o.get("prof").getAsString(), o.get("product").getAsString(),
                    o.has("count") ? o.get("count").getAsInt() : 1, reag, sk, o.has("cost") ? o.get("cost").getAsLong() : 0, str(o, "station")));
        }
        List<NodeKind> nodes = new ArrayList<>();
        NodeKind[] skin = new NodeKind[5];
        for (JsonObject o : gathering) {
            NodeKind k = new NodeKind(str(o, "id"), str(o, "name"), str(o, "prof"), o.get("tier").getAsInt(), o.has("req") ? o.get("req").getAsInt() : 1,
                    str(o, "block"), str(o, "item"), str(o, "bonus"), str(o, "meat"), str(o, "cloth"),
                    o.has("pulls") ? o.getAsJsonArray("pulls").get(0).getAsInt() : 1,
                    o.has("pulls") ? o.getAsJsonArray("pulls").get(1).getAsInt() : (str(o, "prof").equals("mining") ? 3 : 1),
                    str(o, "gem"), o.has("gem_chance") ? o.get("gem_chance").getAsDouble() : 0,
                    o.has("rare") ? o.get("rare").getAsDouble() : 0, tiers(o));
            if (k.prof().equals("skinning")) { if (k.tier() >= 0 && k.tier() < 5) skin[k.tier()] = k; }
            else nodes.add(k);
        }
        List<Recipe> sorted = new ArrayList<>(r.values());
        sorted.sort(Comparator.comparingInt(x -> x.skill()[0]));
        Map<String, Recipe> out = new LinkedHashMap<>();
        for (Recipe x : sorted) out.put(x.id(), x);
        RECIPES = Collections.unmodifiableMap(out);
        NODES = List.copyOf(nodes);
        SKIN = skin;
    }

    static Set<Integer> tiers(JsonObject o) {
        Set<Integer> t = new HashSet<>();
        if (o.has("rare_tiers")) for (JsonElement e : o.getAsJsonArray("rare_tiers")) t.add(e.getAsInt());
        return t;
    }

    static String str(JsonObject o, String k) { return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString() : ""; }

    public static void init() {
        ServerTickEvents.END_SERVER_TICK.register(Professions::tick);
        UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
            if (!(player instanceof ServerPlayerEntity p) || !Corinthio.isActive(p.getServer())) return ActionResult.PASS;
            Long cell = nodeAt(p.getServer(), hit.getBlockPos());
            if (cell == null) return ActionResult.PASS;
            if (hand == Hand.MAIN_HAND) startGather(p, cell);
            return ActionResult.SUCCESS;
        });
        // a click on a node starts gathering at once (blocks never break under a player's hands)
        net.fabricmc.fabric.api.event.player.AttackBlockCallback.EVENT.register((player, world, hand, pos, dir) -> {
            if (!(player instanceof ServerPlayerEntity p) || p.isCreative() || !Corinthio.isActive(p.getServer())) return ActionResult.PASS;
            Long cell = nodeAt(p.getServer(), pos);
            if (cell == null) return ActionResult.PASS;
            startGather(p, cell);
            return ActionResult.SUCCESS;
        });
        PlayerBlockBreakEvents.BEFORE.register((world, player, pos, state, be) -> {
            if (!(player instanceof ServerPlayerEntity p) || !Corinthio.isActive(p.getServer())) return true;
            Long cell = nodeAt(p.getServer(), pos);
            if (cell == null) return true;
            startGather(p, cell);
            return false;
        });
        UseEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
            if (!(player instanceof ServerPlayerEntity p) || !(entity instanceof InteractionEntity) || !CORPSES.containsKey(entity.getUuid())) return ActionResult.PASS;
            if (hand == Hand.MAIN_HAND) startSkin(p, entity);
            return ActionResult.SUCCESS;
        });
        Mounts.init();
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STOPPED.register(s -> {
            INDEX.clear(); EMPTY.clear(); indexed = null; CORPSES.clear(); Mounts.RIDING.clear(); Wilds.reset();
        });
    }

    // ------------------------------------------------------------------ skill

    public static int skill(RpgData d, String prof) { return d.prof.getOrDefault(prof, 0); }
    static int max(RpgData d, String prof) { return d.profMax.getOrDefault(prof, 0); }
    static boolean knows(RpgData d, String prof) { return d.prof.containsKey(prof); }

    static int primaries(RpgData d) {
        int n = 0;
        for (String k : d.prof.keySet()) if (!SECONDARY.contains(k)) n++;
        return n;
    }

    /** Skill-up roll against orange/yellow/green/grey thresholds. */
    static void skillUp(ServerPlayerEntity p, RpgData d, String prof, int[] th) {
        int s = skill(d, prof), mx = max(d, prof);
        if (s >= mx) return;
        double ch = s < th[1] ? 1 : s < th[3] ? (double) (th[3] - s) / Math.max(1, th[3] - th[1]) : 0;
        if (RNG.nextDouble() >= ch) return;
        d.prof.put(prof, s + 1);
        p.sendMessage(Text.literal("Your skill in " + NAMES.get(prof) + " has increased to " + (s + 1) + ".").withColor(0x6FA8FF), false);
        Rpg.dirty(p);
    }

    static int color(int s, int[] th) {
        if (s < th[1]) return 0xFFFF8040;
        if (s < th[2]) return 0xFFFFFF00;
        if (s < th[3]) return 0xFF40C040;
        return 0xFF808080;
    }

    // ------------------------------------------------------------------ bags

    static int count(ServerPlayerEntity p, String id) {
        int n = 0;
        for (int i : dev.saintsandsins.rpg.Bags.order(p)) { ItemStack s = dev.saintsandsins.rpg.Bags.get(p, i); if (id.equals(s.get(RpgContent.ITEM_ID))) n += s.getCount(); }
        return n;
    }

    static void take(ServerPlayerEntity p, String id, int n) {
        int[] o = dev.saintsandsins.rpg.Bags.order(p);
        for (int j = o.length - 1; j >= 0 && n > 0; j--) {
            ItemStack s = dev.saintsandsins.rpg.Bags.get(p, o[j]);
            if (!id.equals(s.get(RpgContent.ITEM_ID))) continue;
            int k = Math.min(n, s.getCount());
            s.decrement(k);
            n -= k;
        }
        dev.saintsandsins.rpg.Bags.flush(p);
    }

    static void give(ServerPlayerEntity p, String id, int n) {
        while (n > 0) {
            ItemStack s = RpgContent.create(id, n);
            if (s.isEmpty()) return;
            n -= s.getCount();
            ItemDef def = RpgContent.ITEMS.get(id);
            p.sendMessage(Text.literal("You receive item: ").formatted(Formatting.GREEN)
                    .append(Text.literal("[" + def.name() + "]").withColor(def.quality().color & 0xFFFFFF))
                    .append(s.getCount() > 1 ? Text.literal("x" + s.getCount()).formatted(Formatting.GREEN) : Text.empty()), false);
            Rpg.give(p, s);
        }
    }

    static String itemName(String id) { ItemDef d = RpgContent.ITEMS.get(id); return d == null ? id : d.name(); }

    // ------------------------------------------------------------------ casts (gather, skin, craft)

    static String cast(String key, String label, String icon) { return key + SEP + label + SEP + icon; }

    /** Called when a profession cast ("gather:", "skin:", "craft:", "mount:") completes. */
    public static boolean finishCast(ServerPlayerEntity p, RpgData d, String use) {
        String key = use.contains(SEP) ? use.substring(0, use.indexOf(SEP)) : use;
        int c = key.indexOf(':');
        if (c < 0) return false;
        String kind = key.substring(0, c), arg = key.substring(c + 1);
        switch (kind) {
            case "gather" -> finishGather(p, d, Long.parseLong(arg));
            case "skin" -> finishSkin(p, d, UUID.fromString(arg));
            case "craft" -> finishCraft(p, d, arg);
            case "mount" -> Mounts.finishSummon(p, d, arg);
            default -> { return false; }
        }
        Rpg.syncSoon(p);
        return true;
    }

    // ------------------------------------------------------------------ gathering nodes
    //
    // As in a classic MMO: every area has many fixed spawn points and only some of them hold a node at a time.
    // Ore points sit on the steepest natural ground of their cell (hillsides and cliff foots), herb points on grass.
    // An area (320 blocks square) keeps about two in five of its points filled, separately for ore and herbs. When a
    // node is used up its slot stays empty for 2½ to 7½ minutes, then a node appears at a random empty point in the
    // area, not necessarily the same one. A vein can be mined one to three times (rich veins three to five) before it
    // is used up; each strike gives ore, often stone, now and then a gem. Rare veins (silver, gold, rich star-iron)
    // sometimes take a point in place of the area's usual ore.

    static final int CELL = 40, AREA = 8;
    static final double POINT_CHANCE = 0.35, ACTIVE_SHARE = 0.4;
    /** Packed block position of each live node's clickable block → its cell. */
    static final Map<Long, Long> INDEX = new HashMap<>();
    static final Set<Long> EMPTY = new HashSet<>();
    static NodeState indexed;

    static boolean active(Node n) { return n != null && !n.bad && !n.kind.isEmpty() && n.respawn == 0; }

    static Long nodeAt(MinecraftServer s, BlockPos pos) {
        NodeState st = NodeState.of(s);
        reindex(st);
        Long c = INDEX.get(pos.asLong());
        if (c == null) c = INDEX.get(pos.up().asLong());
        return c;
    }

    static void reindex(NodeState st) {
        if (indexed == st) return;
        INDEX.clear();
        st.nodes.values().removeIf(n -> n.pos == 0 && !n.bad);        // cells from the old system: look again
        st.nodes.forEach((cell, n) -> { if (active(n)) INDEX.put(n.pos, cell); });
        indexed = st;
    }

    static long cellKey(int cx, int cz) { return ((long) cx << 32) ^ (cz & 0xffffffffL); }
    static int cellX(long key) { return (int) (key >> 32); }
    static int cellZ(long key) { return (int) (key & 0xffffffffL); }
    static long areaOf(long cell) { return cellKey(Math.floorDiv(cellX(cell), AREA), Math.floorDiv(cellZ(cell), AREA)); }

    static void tick(MinecraftServer s) {
        if (!Corinthio.isActive(s)) return;
        long t = s.getTicks();
        Wilds.tick(s);
        Mounts.tick(s);
        if (t % 20 == 7) { tickCorpses(s); sparkle(s); }
        if (t % 40 != 13) return;
        ServerWorld w = s.getOverworld();
        NodeState st = NodeState.of(s);
        reindex(st);
        long now = w.getTime();
        Set<Long> areas = new HashSet<>();
        for (ServerPlayerEntity p : s.getPlayerManager().getPlayerList()) {
            if (p.getServerWorld() != w) continue;
            int pcx = Math.floorDiv((int) p.getX(), CELL), pcz = Math.floorDiv((int) p.getZ(), CELL);
            for (int dx = -3; dx <= 3; dx++)
                for (int dz = -3; dz <= 3; dz++) {
                    long key = cellKey(pcx + dx, pcz + dz);
                    discover(w, st, key);
                    areas.add(areaOf(key));
                }
        }
        if (areas.isEmpty()) return;
        Map<Long, List<Long>> byArea = new HashMap<>();
        for (long cell : st.nodes.keySet()) { long a = areaOf(cell); if (areas.contains(a)) byArea.computeIfAbsent(a, k -> new ArrayList<>()).add(cell); }
        for (List<Long> cells : byArea.values()) { populate(w, st, cells, true, now); populate(w, st, cells, false, now); }
    }

    static boolean groundOk(ServerWorld w, BlockPos top, boolean ore) {
        BlockPos ground = top.down();
        BlockState gs = w.getBlockState(ground), ts = w.getBlockState(top);
        if (!ts.isReplaceable() || !ts.getFluidState().isEmpty() || !gs.getFluidState().isEmpty()) return false;
        if (gs.isIn(BlockTags.LEAVES) || gs.isIn(BlockTags.LOGS) || !gs.isSolidBlock(w, ground)) return false;
        return ore ? Wilds.natural(gs) : gs.isIn(BlockTags.DIRT);
    }

    /** How steep the ground is around a spot: the biggest height step to a block two away. */
    static int steep(ServerWorld w, int x, int z) {
        int y = w.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z), m = 0;
        for (int[] o : new int[][]{{2, 0}, {-2, 0}, {0, 2}, {0, -2}})
            m = Math.max(m, Math.abs(w.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x + o[0], z + o[1]) - y));
        return m;
    }

    /** A cell's spawn point, fixed for the world: chosen once, the first time a player comes near. */
    static void discover(ServerWorld w, NodeState st, long key) {
        if (EMPTY.contains(key) || st.nodes.containsKey(key)) return;
        Random r = new Random(w.getSeed() * 31 + key * 0x9E3779B97F4A7C15L + 7);
        if (r.nextDouble() > POINT_CHANCE) { EMPTY.add(key); return; }
        int cx = cellX(key), cz = cellZ(key);
        if (!w.getChunkManager().isChunkLoaded((cx * CELL) >> 4, (cz * CELL) >> 4)
                || !w.getChunkManager().isChunkLoaded((cx * CELL + CELL - 1) >> 4, (cz * CELL + CELL - 1) >> 4)) return;
        List<String> tags = Wilds.terrain(w, cx * CELL + CELL / 2, cz * CELL + CELL / 2);
        if (tags == null) { EMPTY.add(key); return; }
        String terr = tags.get(0);
        boolean ore = r.nextDouble() < (terr.equals("summit") ? 0.7 : terr.equals("slopes") ? 0.55 : 0.3);
        BlockPos best = null;
        int bestSteep = -1;
        for (int k = 0; k < 10; k++) {
            int x = cx * CELL + 3 + r.nextInt(CELL - 6), z = cz * CELL + 3 + r.nextInt(CELL - 6);
            if (Wilds.terrain(w, x, z) == null) continue;
            BlockPos top = new BlockPos(x, w.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z), z);
            if (!groundOk(w, top, ore)) continue;
            int sv = steep(w, x, z);
            if (!ore) { if (sv <= 1) { best = top; break; } continue; }
            if (sv > bestSteep && sv <= 6) { best = top; bestSteep = sv; }
        }
        Node n = new Node();
        n.ore = ore;
        if (best == null) n.bad = true;
        else { n.pos = best.asLong(); n.ground = Registries.BLOCK.getId(w.getBlockState(best.down()).getBlock()).toString(); }
        st.nodes.put(key, n);
        st.markDirty();
    }

    /** Keep an area's share of ore (or herb) points filled. */
    static void populate(ServerWorld w, NodeState st, List<Long> cells, boolean ore, long now) {
        int points = 0, busy = 0;
        List<Long> free = new ArrayList<>();
        for (long c : cells) {
            Node n = st.nodes.get(c);
            if (n.bad || n.ore != ore) continue;
            points++;
            if (active(n)) {
                // a node left on a building by the old system: take it away
                if (ore && !Wilds.natural(Registries.BLOCK.get(Identifier.of(n.ground.isEmpty() ? "minecraft:stone" : n.ground)).getDefaultState())
                        && w.isChunkLoaded(BlockPos.fromLong(n.pos))) { clear(w, n); n.bad = true; INDEX.remove(n.pos); st.markDirty(); continue; }
                busy++;
            } else if (n.respawn > now) busy++;
            else if (w.isChunkLoaded(BlockPos.fromLong(n.pos))) free.add(c);
        }
        int cap = Math.max(1, (int) Math.round(points * ACTIVE_SHARE));
        while (busy < cap && !free.isEmpty()) {
            long c = free.remove(RNG.nextInt(free.size()));
            if (activate(w, st, c, st.nodes.get(c))) busy++;
        }
    }

    static boolean activate(ServerWorld w, NodeState st, long cell, Node n) {
        BlockPos top = BlockPos.fromLong(n.pos);
        if (!groundOk(w, top, n.ore) || !Registries.BLOCK.getId(w.getBlockState(top.down()).getBlock()).toString().equals(n.ground)) {
            n.bad = true; st.markDirty(); return false;
        }
        int zl = MobLevels.zoneLevel(w.getServer(), top.getX(), top.getY(), top.getZ());
        int tier = Math.max(0, Math.min(4, (zl - 1) / 12));
        if (tier > 0 && RNG.nextDouble() < 0.25) tier--;
        String prof = n.ore ? "mining" : "herbalism";
        NodeKind k = null;
        for (NodeKind x : NODES)
            if (x.prof().equals(prof) && x.rare() > 0 && x.rareTiers().contains(tier) && RNG.nextDouble() < x.rare()) { k = x; break; }
        if (k == null) {
            List<NodeKind> pick = new ArrayList<>();
            for (NodeKind x : NODES) if (x.prof().equals(prof) && x.rare() == 0 && x.tier() == tier) pick.add(x);
            if (pick.isEmpty()) return false;
            k = pick.get(RNG.nextInt(pick.size()));
        }
        Block b = Registries.BLOCK.get(Identifier.of(k.block()));
        if (n.ore) w.setBlockState(top.down(), b.getDefaultState(), Block.NOTIFY_LISTENERS);
        w.setBlockState(top, b.getDefaultState(), Block.NOTIFY_LISTENERS);
        n.kind = k.id();
        n.pulls = k.pullsMin() + RNG.nextInt(Math.max(1, k.pullsMax() - k.pullsMin() + 1));
        n.respawn = 0;
        n.gen++;
        INDEX.put(n.pos, cell);
        st.markDirty();
        return true;
    }

    static void clear(ServerWorld w, Node n) {
        BlockPos top = BlockPos.fromLong(n.pos);
        w.setBlockState(top, Blocks.AIR.getDefaultState());
        if (n.ore) w.setBlockState(top.down(), Registries.BLOCK.get(Identifier.of(n.ground.isEmpty() ? "minecraft:stone" : n.ground)).getDefaultState());
        n.kind = "";
    }

    /** Spawn points, live nodes and empty slots in the area you stand in (for testing). */
    public static String areaReport(ServerPlayerEntity p) {
        NodeState st = NodeState.of(p.getServer());
        long area = areaOf(cellKey(Math.floorDiv((int) p.getX(), CELL), Math.floorDiv((int) p.getZ(), CELL)));
        long now = p.getServerWorld().getTime();
        int[] pts = new int[2], live = new int[2], wait = new int[2], bad = new int[1];
        Map<String, Integer> kinds = new TreeMap<>();
        st.nodes.forEach((c, n) -> {
            if (areaOf(c) != area) return;
            if (n.bad) { bad[0]++; return; }
            int i = n.ore ? 0 : 1;
            pts[i]++;
            if (active(n)) { live[i]++; kinds.merge(n.kind, 1, Integer::sum); } else if (n.respawn > now) wait[i]++;
        });
        return "Area: ore points " + pts[0] + " (live " + live[0] + ", respawning " + wait[0] + "), herb points " + pts[1] + " (live " + live[1]
                + ", respawning " + wait[1] + "), unusable " + bad[0] + ". Live: " + kinds;
    }

    /** The nearest live node (for testing). */
    public static BlockPos nearestNode(ServerPlayerEntity p, boolean oreOnly) {
        NodeState st = NodeState.of(p.getServer());
        reindex(st);
        BlockPos best = null;
        for (var e : INDEX.entrySet()) {
            if (oreOnly && !st.nodes.get(e.getValue()).ore) continue;
            BlockPos b = BlockPos.fromLong(e.getKey());
            if (best == null || b.getSquaredDistance(p.getPos()) < best.getSquaredDistance(p.getPos())) best = b;
        }
        return best;
    }

    static NodeKind kind(String id) {
        for (NodeKind k : NODES) if (k.id().equals(id)) return k;
        return null;
    }

    /** Stand-in for Find Minerals / Find Herbs: nodes glint for players who have the profession. */
    static void sparkle(MinecraftServer s) {
        ServerWorld w = s.getOverworld();
        NodeState st = NodeState.of(s);
        for (ServerPlayerEntity p : s.getPlayerManager().getPlayerList()) {
            if (p.getServerWorld() != w) continue;
            RpgData d = Rpg.data(p);
            boolean mine = knows(d, "mining"), herb = knows(d, "herbalism");
            if (!mine && !herb) continue;
            for (var e : INDEX.entrySet()) {
                BlockPos pos = BlockPos.fromLong(e.getKey());
                if (pos.getSquaredDistance(p.getPos()) > 48 * 48) continue;
                Node n = st.nodes.get(e.getValue());
                if (n == null || (n.ore ? !mine : !herb)) continue;
                w.spawnParticles(p, n.ore ? ParticleTypes.WAX_OFF : ParticleTypes.HAPPY_VILLAGER, true,
                        pos.getX() + .5, pos.getY() + 1.1, pos.getZ() + .5, 3, .3, .3, .3, 0);
            }
        }
    }

    static void startGather(ServerPlayerEntity p, long cell) {
        RpgData d = Rpg.data(p);
        NodeState st = NodeState.of(p.getServer());
        Node n = st.nodes.get(cell);
        NodeKind k = active(n) ? kind(n.kind) : null;
        if (k == null) return;
        if (Combat.live(p).cast != null) return;
        if (!knows(d, k.prof())) { Combat.err(p, "Requires " + NAMES.get(k.prof())); return; }
        if (skill(d, k.prof()) < k.req()) { Combat.err(p, "Requires " + NAMES.get(k.prof()) + " " + k.req()); return; }
        if (k.prof().equals("mining") && count(p, "mining_pick") == 0) { Combat.err(p, "Requires Mining Pick"); return; }
        Mounts.dismount(p);
        Combat.startItemCast(p, cast("gather:" + cell, k.prof().equals("mining") ? "Mining" : "Herb Gathering", k.block()), k.prof().equals("mining") ? 3f : 1.5f);
    }

    static void finishGather(ServerPlayerEntity p, RpgData d, long cell) {
        ServerWorld w = p.getServerWorld();
        NodeState st = NodeState.of(p.getServer());
        Node n = st.nodes.get(cell);
        NodeKind k = active(n) ? kind(n.kind) : null;
        if (k == null) return;
        BlockPos top = BlockPos.fromLong(n.pos);
        if (top.getSquaredDistance(p.getPos()) > 6 * 6) { Combat.err(p, "You are too far away."); return; }
        give(p, k.item(), k.prof().equals("mining") ? 1 + RNG.nextInt(2) : 1 + RNG.nextInt(3));
        if (!k.bonus().isEmpty() && RNG.nextDouble() < 0.5) give(p, k.bonus(), 1);
        if (!k.gem().isEmpty() && RNG.nextDouble() < k.gemChance()) give(p, k.gem(), 1);
        skillUp(p, d, k.prof(), new int[]{k.req(), k.req() + 25, k.req() + 50, k.req() + 100});
        w.playSound(null, top, n.ore ? SoundEvents.BLOCK_STONE_BREAK : SoundEvents.BLOCK_GRASS_BREAK, SoundCategory.BLOCKS, 1f, 1f);
        if (--n.pulls > 0) { st.markDirty(); Rpg.dirty(p); return; }      // the vein holds more
        clear(w, n);
        INDEX.remove(n.pos);
        n.respawn = w.getTime() + 3000 + RNG.nextInt(6000);
        st.markDirty();
        Rpg.dirty(p);
    }
    // ------------------------------------------------------------------ skinning

    record Corpse(Entity marker, int level, long expires) {}
    static final Map<UUID, Corpse> CORPSES = new HashMap<>();

    public static int skinReq(int lv) { return lv <= 10 ? 1 : lv <= 20 ? (lv - 10) * 10 : lv * 5; }

    /** A slain beast leaves a carcass for a minute that skinners can work. */
    public static void corpse(ServerWorld w, MobEntity mob, int level) {
        InteractionEntity e = EntityType.INTERACTION.create(w);
        if (e == null) return;
        NbtCompound nbt = new NbtCompound();
        nbt.putFloat("width", Math.max(0.9f, mob.getWidth()));
        nbt.putFloat("height", 0.7f);
        nbt.putBoolean("response", true);
        e.readNbt(nbt);
        e.refreshPositionAndAngles(mob.getX(), mob.getY(), mob.getZ(), 0, 0);
        e.addCommandTag("sas_corpse");
        CORPSES.put(e.getUuid(), new Corpse(e, level, w.getTime() + 1200));
        w.spawnEntity(e);
    }

    static void tickCorpses(MinecraftServer s) {
        ServerWorld w = s.getOverworld();
        long now = w.getTime();
        CORPSES.values().removeIf(c -> {
            if (now < c.expires() && !c.marker().isRemoved()) {
                for (ServerPlayerEntity p : s.getPlayerManager().getPlayerList())
                    if (knows(Rpg.data(p), "skinning") && p.getWorld() == c.marker().getWorld() && p.squaredDistanceTo(c.marker()) < 40 * 40)
                        ((ServerWorld) c.marker().getWorld()).spawnParticles(p, ParticleTypes.CRIT, true, c.marker().getX(), c.marker().getY() + .4, c.marker().getZ(), 2, .3, .1, .3, 0);
                return false;
            }
            c.marker().discard();
            return true;
        });
    }

    /** Leftover carcass markers from before a restart are cleared when they load. */
    public static boolean strayMarker(Entity e) { return e instanceof InteractionEntity && e.getCommandTags().contains("sas_corpse") && !CORPSES.containsKey(e.getUuid()); }

    static void startSkin(ServerPlayerEntity p, Entity marker) {
        RpgData d = Rpg.data(p);
        Corpse c = CORPSES.get(marker.getUuid());
        if (c == null || Combat.live(p).cast != null) return;
        int req = skinReq(c.level());
        if (!knows(d, "skinning")) { Combat.err(p, "Requires Skinning"); return; }
        if (skill(d, "skinning") < req) { Combat.err(p, "Requires Skinning " + req); return; }
        if (count(p, "skinning_knife") == 0) { Combat.err(p, "Requires Skinning Knife"); return; }
        Combat.startItemCast(p, cast("skin:" + marker.getUuid(), "Skinning", "minecraft:leather"), 2f);
    }

    static void finishSkin(ServerPlayerEntity p, RpgData d, UUID id) {
        Corpse c = CORPSES.remove(id);
        if (c == null) return;
        c.marker().discard();
        int tier = Math.max(0, Math.min(4, (c.level() - 1) / 12));
        NodeKind k = SKIN.length > tier ? SKIN[tier] : null;
        if (k == null) return;
        give(p, k.item(), 1 + (RNG.nextDouble() < 0.4 ? 1 : 0));
        int req = skinReq(c.level());
        skillUp(p, d, "skinning", new int[]{req, req + 25, req + 50, req + 100});
        p.playSoundToPlayer(SoundEvents.ENTITY_SHEEP_SHEAR, SoundCategory.PLAYERS, 0.8f, 0.9f);
        Rpg.dirty(p);
    }

    /** What a slain wild creature drops for cooks and tailors: meat from beasts, cloth from people and the dead. */
    public static void killDrops(ServerPlayerEntity p, List<ServerPlayerEntity> sharers, String kind, int level) {
        int tier = Math.max(0, Math.min(4, (level - 1) / 12));
        NodeKind k = SKIN.length > tier ? SKIN[tier] : null;
        if (k == null) return;
        String id = null;
        int n = 1;
        if (kind.equals("beast") && RNG.nextDouble() < 0.45) id = k.meat();
        else if (kind.equals("humanoid") && RNG.nextDouble() < 0.4) { id = k.cloth(); n = 1 + RNG.nextInt(2); }
        else if (kind.equals("undead") && RNG.nextDouble() < 0.25) id = k.cloth();
        if (id != null) dev.saintsandsins.rpg.Party.item(p, sharers, RpgContent.create(id, n));
    }

    // ------------------------------------------------------------------ crafting

    static boolean stationNear(ServerPlayerEntity p, String station) {
        if (station.isEmpty()) return true;
        ServerWorld w = p.getServerWorld();
        BlockPos c = p.getBlockPos();
        for (BlockPos q : BlockPos.iterate(c.add(-6, -3, -6), c.add(6, 3, 6))) {
            BlockState s = w.getBlockState(q);
            boolean hit = switch (station) {
                case "anvil" -> s.isIn(BlockTags.ANVIL);
                case "forge" -> s.isOf(Blocks.FURNACE) || s.isOf(Blocks.BLAST_FURNACE) || s.isOf(Blocks.LAVA_CAULDRON);
                case "fire" -> s.isIn(BlockTags.CAMPFIRES) || s.isIn(BlockTags.FIRE) || s.isOf(Blocks.FURNACE) || s.isOf(Blocks.SMOKER) || s.isOf(Blocks.LAVA_CAULDRON);
                default -> true;
            };
            if (hit) return true;
        }
        return false;
    }

    static String stationName(String s) {
        return switch (s) { case "anvil" -> "Anvil"; case "forge" -> "Forge (a furnace)"; case "fire" -> "Cooking Fire"; default -> ""; };
    }

    static void sendCraft(ServerPlayerEntity p, RpgData d, String sel) {
        JsonObject j = new JsonObject();
        JsonArray profs = new JsonArray();
        String first = null;
        for (String k : NAMES.keySet()) {
            if (!knows(d, k)) continue;
            JsonObject o = new JsonObject();
            o.addProperty("id", k); o.addProperty("name", NAMES.get(k)); o.addProperty("skill", skill(d, k)); o.addProperty("max", max(d, k));
            profs.add(o);
            if (first == null) first = k;
        }
        if (sel == null || sel.isEmpty() || !knows(d, sel)) sel = first;
        j.add("profs", profs);
        j.addProperty("sel", sel == null ? "" : sel);
        JsonArray list = new JsonArray();
        if (sel != null) {
            int s = skill(d, sel);
            List<Recipe> known = new ArrayList<>();
            for (Recipe r : RECIPES.values()) if (r.prof().equals(sel) && d.recipes.contains(r.id())) known.add(r);
            known.sort((a, b) -> Integer.compare(b.skill()[0], a.skill()[0]));
            for (Recipe r : known) {
                JsonObject o = new JsonObject();
                o.addProperty("id", r.id());
                o.addProperty("name", itemName(r.product()));
                o.addProperty("count", r.count());
                o.addProperty("color", color(s, r.skill()));
                o.addProperty("enc", enc(p, r.product()));
                int can = Integer.MAX_VALUE;
                JsonArray re = new JsonArray();
                for (var e : r.reagents().entrySet()) {
                    JsonObject x = new JsonObject();
                    int have = count(p, e.getKey());
                    x.addProperty("name", itemName(e.getKey())); x.addProperty("need", e.getValue()); x.addProperty("have", have);
                    re.add(x);
                    can = Math.min(can, have / e.getValue());
                }
                o.add("reagents", re);
                o.addProperty("can", can == Integer.MAX_VALUE ? 0 : can);
                o.addProperty("station", stationName(r.station()));
                list.add(o);
            }
        }
        j.add("recipes", list);
        j.addProperty("secondary", sel != null && SECONDARY.contains(sel));
        Net.ui(p, "craft", j);
    }

    static String enc(ServerPlayerEntity p, String id) {
        ItemStack s = RpgContent.create(id, 1);
        return s.isEmpty() ? "" : s.encode(p.getRegistryManager()).toString();
    }

    static void startCraft(ServerPlayerEntity p, RpgData d, String id) {
        Recipe r = RECIPES.get(id);
        if (r == null || !d.recipes.contains(id) || !knows(d, r.prof())) return;
        if (Combat.live(p).cast != null) { Combat.err(p, "Another action is in progress."); return; }
        if (skill(d, r.prof()) < r.skill()[0]) { Combat.err(p, "Requires " + NAMES.get(r.prof()) + " " + r.skill()[0]); return; }
        for (var e : r.reagents().entrySet()) if (count(p, e.getKey()) < e.getValue()) { Combat.err(p, "Missing reagent: " + itemName(e.getKey())); return; }
        if (!stationNear(p, r.station())) { Combat.err(p, "Requires " + stationName(r.station())); return; }
        if (r.prof().equals("blacksmithing") && count(p, "smith_hammer") == 0) { Combat.err(p, "Requires Blacksmith's Hammer"); return; }
        ItemDef def = RpgContent.ITEMS.get(r.product());
        Mounts.dismount(p);
        Combat.startItemCast(p, cast("craft:" + id, def == null ? "Crafting" : def.name(), def == null ? "minecraft:crafting_table" : def.base()), r.prof().equals("mining") ? 2f : 3f);
    }

    static void finishCraft(ServerPlayerEntity p, RpgData d, String id) {
        Recipe r = RECIPES.get(id);
        if (r == null) return;
        for (var e : r.reagents().entrySet()) if (count(p, e.getKey()) < e.getValue()) { Combat.err(p, "Missing reagent: " + itemName(e.getKey())); return; }
        for (var e : r.reagents().entrySet()) take(p, e.getKey(), e.getValue());
        give(p, r.product(), r.count());
        skillUp(p, d, r.prof(), r.skill());
        p.playSoundToPlayer(switch (r.prof()) {
            case "blacksmithing", "mining" -> SoundEvents.BLOCK_ANVIL_USE;
            case "alchemy" -> SoundEvents.BLOCK_BREWING_STAND_BREW;
            case "cooking" -> SoundEvents.BLOCK_FIRE_EXTINGUISH;
            default -> SoundEvents.ITEM_ARMOR_EQUIP_LEATHER.value();
        }, SoundCategory.PLAYERS, 0.5f, 1.1f);
        Rpg.dirty(p);
        sendCraft(p, d, r.prof());
    }

    // ------------------------------------------------------------------ trainers

    static String trainerProf(CorinthioNpcEntity n) {
        Content.Npc def = Content.NPCS.get(n.npcId());
        return def == null || !def.json().has("prof") ? null : def.json().get("prof").getAsString();
    }

    static CorinthioNpcEntity trainer(ServerPlayerEntity p, int entity) {
        Entity e = p.getServerWorld().getEntityById(entity);
        if (!(e instanceof CorinthioNpcEntity n) || p.squaredDistanceTo(n) > 10 * 10) return null;
        Content.Npc def = Content.NPCS.get(n.npcId());
        if (def == null || dev.saintsandsins.QuestService.hostile(dev.saintsandsins.QuestService.data(p), n.npcId())) return null;
        return n;
    }

    public static String trainLabel(Content.Npc def) {
        String k = def.json().has("prof") ? def.json().get("prof").getAsString() : "";
        return "Train me in " + NAMES.getOrDefault(k, "my trade") + ".";
    }

    static int rank(RpgData d, String prof) {
        int m = max(d, prof);
        for (int i = 0; i < 4; i++) if (m <= RANK_CAP[i]) return m == 0 ? -1 : i;
        return 3;
    }

    static void sendTrainer(ServerPlayerEntity p, RpgData d, int entity) {
        CorinthioNpcEntity n = trainer(p, entity);
        String prof = n == null ? null : trainerProf(n);
        if (prof == null) return;
        JsonObject j = new JsonObject();
        j.addProperty("entity", entity);
        j.addProperty("name", n.npcName());
        j.addProperty("prof", NAMES.get(prof));
        j.addProperty("skill", skill(d, prof));
        j.addProperty("max", max(d, prof));
        JsonArray rows = new JsonArray();
        int r = rank(d, prof), s = skill(d, prof);
        if (r < 3) {
            int next = r + 1;
            JsonObject o = new JsonObject();
            o.addProperty("key", "rank:" + prof);
            o.addProperty("label", RANK[next] + " " + NAMES.get(prof));
            boolean full = next == 0 && !SECONDARY.contains(prof) && primaries(d) >= 2;
            String sub = full ? "You already know two professions." : "Requires level " + RANK_LEVEL[next] + (next > 0 ? ", " + NAMES.get(prof) + " " + (RANK_CAP[next - 1] - 25) : "");
            boolean met = !full && d.level >= RANK_LEVEL[next] && (next == 0 || s >= RANK_CAP[next - 1] - 25);
            o.addProperty("sub", sub);
            o.addProperty("cost", RANK_COST[next]);
            o.addProperty("icon", "minecraft:writable_book");
            o.addProperty("state", !met ? 2 : d.copper < RANK_COST[next] ? 1 : 0);
            rows.add(o);
        }
        if (r >= 0) for (Recipe x : RECIPES.values()) {
            if (!x.prof().equals(prof) || d.recipes.contains(x.id())) continue;
            ItemDef def = RpgContent.ITEMS.get(x.product());
            JsonObject o = new JsonObject();
            o.addProperty("key", x.id());
            o.addProperty("label", itemName(x.product()));
            o.addProperty("sub", "Requires " + NAMES.get(prof) + " " + x.skill()[0]);
            o.addProperty("cost", x.cost());
            o.addProperty("icon", def == null ? "minecraft:paper" : def.base());
            o.addProperty("enc", enc(p, x.product()));
            o.addProperty("state", s < x.skill()[0] ? 2 : d.copper < x.cost() ? 1 : 0);
            rows.add(o);
        }
        j.add("rows", rows);
        Net.ui(p, "ptrain", j);
    }

    static void learn(ServerPlayerEntity p, RpgData d, int entity, String key) {
        CorinthioNpcEntity n = trainer(p, entity);
        String prof = n == null ? null : trainerProf(n);
        if (prof == null) return;
        if (key.equals("rank:" + prof)) {
            int next = rank(d, prof) + 1;
            if (next > 3) return;
            if (next == 0 && !SECONDARY.contains(prof) && primaries(d) >= 2) { Combat.err(p, "You can only learn two professions."); return; }
            if (d.level < RANK_LEVEL[next]) { Combat.err(p, "You are not experienced enough."); return; }
            if (next > 0 && skill(d, prof) < RANK_CAP[next - 1] - 25) { Combat.err(p, "Your skill is too low."); return; }
            if (d.copper < RANK_COST[next]) { Combat.err(p, "You don't have enough money."); return; }
            d.copper -= RANK_COST[next];
            d.profMax.put(prof, RANK_CAP[next]);
            if (next == 0) {
                d.prof.put(prof, 1);
                for (Recipe x : RECIPES.values()) if (x.prof().equals(prof) && x.cost() == 0) d.recipes.add(x.id());
            }
            p.sendMessage(Text.literal("You have learned a new skill: ").formatted(Formatting.YELLOW)
                    .append(Text.literal("[" + RANK[next] + " " + NAMES.get(prof) + "]").formatted(Formatting.GOLD)), false);
        } else {
            Recipe x = RECIPES.get(key);
            if (x == null || !x.prof().equals(prof) || d.recipes.contains(key) || !knows(d, prof)) return;
            if (skill(d, prof) < x.skill()[0]) { Combat.err(p, "Your skill is too low."); return; }
            if (d.copper < x.cost()) { Combat.err(p, "You don't have enough money."); return; }
            d.copper -= x.cost();
            d.recipes.add(key);
            p.sendMessage(Text.literal("You have learned how to create a new item: ").formatted(Formatting.YELLOW)
                    .append(Text.literal("[" + itemName(x.product()) + "]").formatted(Formatting.GOLD)), false);
        }
        p.playSoundToPlayer(SoundEvents.ENTITY_PLAYER_LEVELUP, SoundCategory.PLAYERS, 0.5f, 1.4f);
        Rpg.dirty(p);
        Rpg.syncSoon(p);
        sendTrainer(p, d, entity);
    }

    static void abandon(ServerPlayerEntity p, RpgData d, String prof) {
        if (!knows(d, prof)) return;
        d.prof.remove(prof);
        d.profMax.remove(prof);
        d.recipes.removeIf(r -> RECIPES.containsKey(r) && RECIPES.get(r).prof().equals(prof));
        p.sendMessage(Text.literal("You have unlearned " + NAMES.get(prof) + ".").formatted(Formatting.YELLOW), false);
        Rpg.dirty(p);
        sendCraft(p, d, "");
    }

    /** Client actions; returns false if the action is not ours. */
    public static boolean act(ServerPlayerEntity p, RpgData d, String action, String a, String b, int entity) {
        switch (action) {
            case "prof_open" -> sendCraft(p, d, a);
            case "craft" -> startCraft(p, d, a);
            case "prof_trainer" -> sendTrainer(p, d, entity);
            case "prof_learn" -> learn(p, d, entity, a);
            case "prof_abandon" -> abandon(p, d, a);
            case "ride_train" -> Mounts.train(p, d, entity);
            default -> { return false; }
        }
        return true;
    }

    // ------------------------------------------------------------------ saved node state

    static final class Node {
        long pos, respawn;
        String kind = "", ground = "";
        boolean ore, bad;
        int gen, pulls;
    }

    static final class NodeState extends PersistentState {
        final Map<Long, Node> nodes = new HashMap<>();

        @Override
        public NbtCompound writeNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup l) {
            NbtList list = new NbtList();
            nodes.forEach((k, n) -> {
                NbtCompound c = new NbtCompound();
                c.putLong("cell", k); c.putLong("pos", n.pos); c.putLong("respawn", n.respawn);
                c.putString("kind", n.kind); c.putString("ground", n.ground); c.putBoolean("ore", n.ore); c.putInt("gen", n.gen);
                c.putInt("pulls", n.pulls); c.putBoolean("bad", n.bad);
                list.add(c);
            });
            nbt.put("nodes", list);
            return nbt;
        }

        static NodeState read(NbtCompound nbt, RegistryWrapper.WrapperLookup l) {
            NodeState s = new NodeState();
            NbtList list = nbt.getList("nodes", NbtElement.COMPOUND_TYPE);
            for (int i = 0; i < list.size(); i++) {
                NbtCompound c = list.getCompound(i);
                Node n = new Node();
                n.pos = c.getLong("pos"); n.respawn = c.getLong("respawn"); n.kind = c.getString("kind");
                n.ground = c.getString("ground"); n.ore = c.getBoolean("ore"); n.gen = c.getInt("gen");
                n.pulls = c.contains("pulls") ? c.getInt("pulls") : 1; n.bad = c.getBoolean("bad");
                s.nodes.put(c.getLong("cell"), n);
            }
            return s;
        }

        private static final Type<NodeState> TYPE = new Type<>(NodeState::new, NodeState::read, null);

        static NodeState of(MinecraftServer s) { return s.getOverworld().getPersistentStateManager().getOrCreate(TYPE, "saintsandsins_nodes"); }
    }

    static JsonElement unused() { return null; }
}
