package dev.saintsandsins.rpg;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.saintsandsins.Corinthio;
import dev.saintsandsins.SaintsAndSins;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.command.argument.BlockArgumentParser;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.item.BlockItem;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.Heightmap;
import net.minecraft.world.PersistentState;
import net.minecraft.world.World;

import java.time.DayOfWeek;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.*;

import static net.minecraft.server.command.CommandManager.literal;

/**
 * Dungeons and raids as instances, the classic-MMO way.
 * <pre>
 *  every group (or lone player) that walks through an entrance gets its own copy of the place, in a dimension of its own
 *  dungeons: 5 players; the copy is kept until 30 minutes after the last player leaves, or until the leader resets it
 *  raids: 10 or 40 players, in a raid group (or alone); killing a boss saves everyone inside to that copy until the
 *  weekly reset (Tuesday 15:00 UTC), and a saved player may enter no other copy of that raid
 *  no more than 5 new instances per player per hour
 *  dying inside sends you back to the entrance; the arch in the first room leads out
 * </pre>
 */
public final class Instances {
    private Instances() {}

    public static final RegistryKey<World> KEY = RegistryKey.of(RegistryKeys.WORLD, SaintsAndSins.id("instances"));
    static final int SPACING = 1024, BASE_Y = 80;
    static final long EMPTY_TICKS = 36000, HOUR_MS = 3_600_000L;

    // ------------------------------------------------------------------ definitions

    record Palette(List<BlockState> floor, List<BlockState> wall, List<BlockState> ceiling, BlockState light, BlockState accent,
                   List<BlockState> deco, BlockState liquid) {}
    record Room(int w, int h, int d, List<List<String>> packs, List<String> bosses, int water, boolean pillars) {}
    record MobDef(String key, EntityType<?> type, String name, boolean elite, double hp, double dmg, double scale, String kind) {}
    static final class Ability {
        final String type, name, yell;
        final JsonObject j;
        Ability(JsonObject o) { j = o; type = o.get("type").getAsString(); name = o.has("name") ? o.get("name").getAsString() : type; yell = o.has("yell") ? o.get("yell").getAsString() : null; }
        double d(String k, double def) { return j.has(k) ? j.get(k).getAsDouble() : def; }
        List<String> list(String k) { List<String> l = new ArrayList<>(); if (j.has(k)) for (JsonElement e : j.getAsJsonArray(k)) l.add(e.getAsString()); return l; }
    }
    record BossDef(String id, EntityType<?> type, String name, String title, double hp, double dmg, double scale, int lvBonus, String kind,
                   Map<String, String> yell, List<Ability> abilities, List<String> loot, int drops, double armor, String partner,
                   boolean invisible, double berserk) {}
    record Def(String id, String name, String kind, int size, int min, int max, int req, int ex, int ez, String style,
               Palette palette, List<Room> rooms, Map<String, MobDef> mobs, Map<String, BossDef> bosses, String lore, int layoutHash) {
        boolean raid() { return kind.equals("raid"); }
        String label() { return name + (raid() ? " (" + size + "-player raid, level " + max + ")" : " (dungeon, levels " + min + "–" + max + ")"); }
    }

    static volatile Map<String, Def> DEFS = Map.of();

    static BlockState block(String s) {
        try { return BlockArgumentParser.block(Registries.BLOCK.getReadOnlyWrapper(), s, false).blockState(); }
        catch (Exception e) { SaintsAndSins.LOG.error("Bad block {} in an instance", s); return Blocks.STONE.getDefaultState(); }
    }

    static List<BlockState> blocks(JsonObject o, String k, String def) {
        List<BlockState> l = new ArrayList<>();
        if (o != null && o.has(k)) {
            JsonElement e = o.get(k);
            if (e.isJsonArray()) for (JsonElement x : e.getAsJsonArray()) l.add(block(x.getAsString()));
            else l.add(block(e.getAsString()));
        }
        if (l.isEmpty() && def != null) l.add(block(def));
        return l;
    }

    static String s(JsonObject o, String k, String def) { return o.has(k) ? o.get(k).getAsString() : def; }
    static double n(JsonObject o, String k, double def) { return o.has(k) ? o.get(k).getAsDouble() : def; }
    static List<String> strs(JsonElement e) {
        List<String> l = new ArrayList<>();
        if (e == null) return l;
        if (e.isJsonArray()) for (JsonElement x : e.getAsJsonArray()) l.add(x.getAsString()); else l.add(e.getAsString());
        return l;
    }

    public static void load(List<JsonObject> list) {
        Map<String, Def> out = new LinkedHashMap<>();
        for (JsonObject o : list) {
            try {
                JsonObject p = o.getAsJsonObject("palette");
                Palette pal = new Palette(blocks(p, "floor", "minecraft:stone"), blocks(p, "wall", "minecraft:stone"), blocks(p, "ceiling", "minecraft:stone"),
                        blocks(p, "light", "minecraft:glowstone").get(0), blocks(p, "accent", "minecraft:stone_bricks").get(0), blocks(p, "deco", null),
                        p != null && p.has("liquid") ? block(p.get("liquid").getAsString()) : null);
                List<Room> rooms = new ArrayList<>();
                for (JsonElement e : o.getAsJsonArray("rooms")) {
                    JsonObject r = e.getAsJsonObject();
                    JsonArray sz = r.getAsJsonArray("size");
                    List<List<String>> packs = new ArrayList<>();
                    if (r.has("packs")) for (JsonElement pk : r.getAsJsonArray("packs")) packs.add(strs(pk));
                    rooms.add(new Room(sz.get(0).getAsInt(), sz.get(1).getAsInt(), sz.get(2).getAsInt(), packs, strs(r.get("boss")),
                            (int) n(r, "water", 0), !r.has("pillars") || r.get("pillars").getAsBoolean()));
                }
                Map<String, MobDef> mobs = new LinkedHashMap<>();
                if (o.has("mobs")) for (var e : o.getAsJsonObject("mobs").entrySet()) {
                    JsonObject m = e.getValue().getAsJsonObject();
                    mobs.put(e.getKey(), new MobDef(e.getKey(), Wilds.type(s(m, "entity", "minecraft:zombie")), s(m, "name", e.getKey()),
                            !m.has("elite") || m.get("elite").getAsBoolean(), n(m, "hp", 3), n(m, "dmg", 1.3), n(m, "scale", 1), s(m, "kind", "monster")));
                }
                Map<String, BossDef> bosses = new LinkedHashMap<>();
                if (o.has("bosses")) for (var e : o.getAsJsonObject("bosses").entrySet()) {
                    JsonObject b = e.getValue().getAsJsonObject();
                    Map<String, String> yell = new HashMap<>();
                    if (b.has("yell")) for (var y : b.getAsJsonObject("yell").entrySet()) yell.put(y.getKey(), y.getValue().getAsString());
                    List<Ability> ab = new ArrayList<>();
                    if (b.has("abilities")) for (JsonElement a : b.getAsJsonArray("abilities")) ab.add(new Ability(a.getAsJsonObject()));
                    bosses.put(e.getKey(), new BossDef(e.getKey(), Wilds.type(s(b, "entity", "minecraft:zombie")), s(b, "name", e.getKey()), s(b, "title", ""),
                            n(b, "hp", 15), n(b, "dmg", 2), n(b, "scale", 1.2), (int) n(b, "lv_bonus", 1), s(b, "kind", "monster"), yell, ab,
                            strs(b.get("loot")), (int) n(b, "drops", 2), n(b, "armor", 1), s(b, "partner", null),
                            b.has("invisible") && b.get("invisible").getAsBoolean(), n(b, "berserk", 0)));
                }
                JsonArray lv = o.getAsJsonArray("levels"), en = o.getAsJsonArray("entrance");
                out.put(o.get("id").getAsString(), new Def(o.get("id").getAsString(), s(o, "name", "?"), s(o, "kind", "dungeon"), (int) n(o, "size", 5),
                        lv.get(0).getAsInt(), lv.get(1).getAsInt(), (int) n(o, "req", Math.max(1, lv.get(0).getAsInt() - 4)), en.get(0).getAsInt(), en.get(1).getAsInt(),
                        s(o, "style", "cave"), pal, rooms, mobs, bosses, s(o, "lore", ""), o.getAsJsonArray("rooms").toString().hashCode() ^ String.valueOf(p).hashCode() ^ InstanceBuild.VERSION));
            } catch (Exception ex) {
                SaintsAndSins.LOG.error("Bad instance {}: {}", o.get("id"), ex.toString());
            }
        }
        DEFS = Collections.unmodifiableMap(out);
    }

    public static java.util.List<dev.saintsandsins.SiteCheck.Site> entranceSites() {
        java.util.List<dev.saintsandsins.SiteCheck.Site> l = new java.util.ArrayList<>();
        for (Def d : DEFS.values()) l.add(new dev.saintsandsins.SiteCheck.Site("door", d.name(), d.ex(), d.ez(), 30));
        return l;
    }

    // ------------------------------------------------------------------ live instances

    static final class Inst {
        int id, slot;
        Def def;
        String key;               // whose copy: "g<group id>" or "p<uuid>"
        InstanceBuild.Plan plan;
        final Set<String> killed = new HashSet<>();
        long emptySince = -1;
        boolean populated, persistent;
        final List<Encounters.IMob> mobs = new ArrayList<>();
        final Encounters.Fight fight = new Encounters.Fight();
        BlockPos origin;
    }

    static final Map<Integer, Inst> LIVE = new HashMap<>();
    static final Map<UUID, Integer> WHERE = new HashMap<>();        // who is in which instance
    static final Map<UUID, Deque<Long>> ENTERED = new HashMap<>();  // new instances per player in the last hour
    static final Map<UUID, Long> NEAR_MSG = new HashMap<>();

    public static ServerWorld world(MinecraftServer s) { return s.getWorld(KEY); }
    public static boolean inInstance(net.minecraft.entity.Entity e) { return e.getWorld().getRegistryKey() == KEY; }

    static Inst at(ServerPlayerEntity p) {
        Integer id = WHERE.get(p.getUuid());
        return id == null ? null : LIVE.get(id);
    }

    /** The zone line for a player inside an instance. */
    public static String zoneName(ServerPlayerEntity p) {
        Inst in = at(p);
        return in == null ? "An instance" : in.def.name();
    }

    // ------------------------------------------------------------------ init and hooks

    public static void init() {
        ServerTickEvents.END_SERVER_TICK.register(Instances::tick);
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> { LIVE.clear(); WHERE.clear(); ENTERED.clear(); Encounters.BY_UUID.clear(); });
        ServerLifecycleEvents.SERVER_STARTED.register(s -> { if (world(s) == null) SaintsAndSins.LOG.error("The instance dimension is missing: dungeons are off."); });
        ServerEntityEvents.ENTITY_LOAD.register((e, w) -> {
            if (w.getRegistryKey() != KEY || !(e instanceof MobEntity m)) return;
            Encounters.IMob im = Encounters.BY_UUID.get(m.getUuid());
            if (im != null) Encounters.rebind(im, m);
            else m.discard();   // leftovers from a closed instance, jockeys and the like
        });
        ServerPlayerEvents.AFTER_RESPAWN.register((old, now, alive) -> {
            if (old.getWorld().getRegistryKey() != KEY && !WHERE.containsKey(old.getUuid())) return;
            Inst in = at(old);
            WHERE.remove(old.getUuid());
            if (in != null) now.getServer().execute(() -> leave(now, in.def, "You return to the entrance."));
        });
        ServerPlayConnectionEvents.JOIN.register((h, sender, s) -> s.execute(() -> {
            ServerPlayerEntity p = h.player;
            if (p.getWorld().getRegistryKey() != KEY) return;
            Inst in = instanceAtPos(p.getBlockPos());
            if (in != null) { WHERE.put(p.getUuid(), in.id); return; }
            Def d = defAtPos(p.getServer(), p.getBlockPos());
            if (d != null) leave(p, d, "The instance you were in has been reset.");
            else { ServerWorld o = s.getOverworld(); p.teleport(o, o.getSpawnPos().getX() + .5, o.getSpawnPos().getY(), o.getSpawnPos().getZ() + .5, 0, 0); }
        }));
        PlayerBlockBreakEvents.BEFORE.register((w, p, pos, st, be) -> w.getRegistryKey() != KEY || p.isCreative());
        UseBlockCallback.EVENT.register((p, w, hand, hit) ->
                w.getRegistryKey() == KEY && !p.isCreative() && p.getStackInHand(hand).getItem() instanceof BlockItem ? ActionResult.FAIL : ActionResult.PASS);
        CommandRegistrationCallback.EVENT.register((d, reg, env) -> {
            d.register(literal("raidinfo").executes(c -> { raidInfo(c.getSource().getPlayerOrThrow()); return 1; }));
            d.register(literal("resetinstances").executes(c -> { resetAll(c.getSource().getPlayerOrThrow()); return 1; }));
        });
    }

    // ------------------------------------------------------------------ persistent state: slots, saved raids, lockouts

    static final class State extends PersistentState {
        final Map<String, Integer> columns = new HashMap<>();
        final Map<String, Integer> builtHash = new HashMap<>();        // "def:slot" → layout hash it was built with
        final Map<UUID, Map<String, Integer>> saved = new HashMap<>();  // player → raid → instance id
        final Map<Integer, NbtCompound> raids = new HashMap<>();        // saved raid instances: def, slot, killed
        final Set<String> entrances = new HashSet<>();
        int nextId = 1;
        long nextReset;

        @Override
        public NbtCompound writeNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup l) {
            NbtCompound c = new NbtCompound(); columns.forEach(c::putInt); nbt.put("columns", c);
            NbtCompound b = new NbtCompound(); builtHash.forEach(b::putInt); nbt.put("built", b);
            NbtCompound sv = new NbtCompound();
            saved.forEach((u, m) -> { NbtCompound x = new NbtCompound(); m.forEach(x::putInt); sv.put(u.toString(), x); });
            nbt.put("saved", sv);
            NbtList rl = new NbtList(); raids.values().forEach(rl::add); nbt.put("raids", rl);
            NbtList el = new NbtList(); entrances.forEach(e -> el.add(net.minecraft.nbt.NbtString.of(e))); nbt.put("entrances", el);
            nbt.putInt("next", nextId); nbt.putLong("reset", nextReset);
            return nbt;
        }

        static State read(NbtCompound nbt, RegistryWrapper.WrapperLookup l) {
            State s = new State();
            NbtCompound c = nbt.getCompound("columns"); for (String k : c.getKeys()) s.columns.put(k, c.getInt(k));
            NbtCompound b = nbt.getCompound("built"); for (String k : b.getKeys()) s.builtHash.put(k, b.getInt(k));
            NbtCompound sv = nbt.getCompound("saved");
            for (String k : sv.getKeys()) { Map<String, Integer> m = new HashMap<>(); NbtCompound x = sv.getCompound(k); for (String r : x.getKeys()) m.put(r, x.getInt(r)); s.saved.put(UUID.fromString(k), m); }
            NbtList rl = nbt.getList("raids", NbtElement.COMPOUND_TYPE); for (int i = 0; i < rl.size(); i++) s.raids.put(rl.getCompound(i).getInt("id"), rl.getCompound(i));
            NbtList el = nbt.getList("entrances", NbtElement.STRING_TYPE); for (int i = 0; i < el.size(); i++) s.entrances.add(el.getString(i));
            s.nextId = Math.max(1, nbt.getInt("next")); s.nextReset = nbt.getLong("reset");
            return s;
        }

        static final Type<State> TYPE = new Type<>(State::new, State::read, null);
        static State of(MinecraftServer s) { return s.getOverworld().getPersistentStateManager().getOrCreate(TYPE, "saintsandsins_instances"); }
    }

    static int column(MinecraftServer s, Def d) {
        State st = State.of(s);
        Integer c = st.columns.get(d.id());
        if (c == null) { c = st.columns.size() + 1; st.columns.put(d.id(), c); st.markDirty(); }
        return c;
    }

    static BlockPos origin(MinecraftServer s, Def d, int slot) { return new BlockPos(slot * SPACING + 200, BASE_Y, column(s, d) * SPACING); }

    static Inst instanceAtPos(BlockPos pos) {
        for (Inst in : LIVE.values()) if (in.origin != null && pos.getX() > in.origin.getX() - 200 && pos.getX() < in.origin.getX() + 820 && Math.abs(pos.getZ() - in.origin.getZ()) < 500) return in;
        return null;
    }

    static Def defAtPos(MinecraftServer s, BlockPos pos) {
        State st = State.of(s);
        int col = Math.round(pos.getZ() / (float) SPACING);
        for (var e : st.columns.entrySet()) if (e.getValue() == col) return DEFS.get(e.getKey());
        return null;
    }

    static long nextTuesday() {
        ZonedDateTime now = ZonedDateTime.now(ZoneOffset.UTC);
        ZonedDateTime t = now.with(TemporalAdjusters.nextOrSame(DayOfWeek.TUESDAY)).withHour(15).withMinute(0).withSecond(0).withNano(0);
        if (!t.isAfter(now)) t = t.plusWeeks(1);
        return t.toInstant().toEpochMilli();
    }

    // ------------------------------------------------------------------ entering and leaving

    static String groupKey(ServerPlayerEntity p) {
        Party.Group g = Party.of(p);
        return g != null ? "g" + g.id : "p" + p.getUuid();
    }

    static void enter(ServerPlayerEntity p, Def d) {
        MinecraftServer s = p.getServer();
        ServerWorld iw = world(s);
        if (iw == null) { Combat.err(p, "Instances are not available on this world."); return; }
        RpgData rd = Rpg.data(p);
        if (rd.level < d.req() && !p.isCreative()) { Combat.err(p, "You must be at least level " + d.req() + " to enter."); return; }
        Party.Group g = Party.of(p);
        if (d.raid() && g != null && !g.raid) { Combat.err(p, "You must be in a raid group to enter this instance."); return; }
        if (!d.raid() && g != null && g.raid) { Combat.err(p, "You can't enter a dungeon while in a raid group."); return; }
        State st = State.of(s);
        String key = groupKey(p);
        Inst in = null;
        for (Inst x : LIVE.values()) if (x.def == d && x.key.equals(key)) { in = x; break; }
        Integer savedTo = d.raid() ? st.saved.getOrDefault(p.getUuid(), Map.of()).get(d.id()) : null;
        if (d.raid() && savedTo != null) {
            if (in != null && in.id != savedTo) { Combat.err(p, "You are saved to a different instance of " + d.name() + " (ID " + savedTo + ")."); return; }
            if (in == null) {
                in = LIVE.get(savedTo);
                if (in == null && st.raids.containsKey(savedTo)) in = restore(s, st.raids.get(savedTo));
                if (in != null) in.key = key;
            }
        }
        if (in == null) {
            Deque<Long> q = ENTERED.computeIfAbsent(p.getUuid(), k -> new ArrayDeque<>());
            long now = System.currentTimeMillis();
            while (!q.isEmpty() && now - q.peekFirst() > HOUR_MS) q.pollFirst();
            if (q.size() >= 5 && !p.isCreative()) { Combat.err(p, "You have entered too many instances recently."); return; }
            q.addLast(now);
            in = create(s, d, key);
        }
        if (in == null) return;
        if (!in.populated) Encounters.populate(iw, in);
        dev.saintsandsins.prof.Mounts.dismount(p);
        BlockPos sp = in.plan.start();
        WHERE.put(p.getUuid(), in.id);
        p.teleport(iw, sp.getX() + .5, sp.getY(), sp.getZ() + .5, -90f, 0f);
        p.sendMessage(Text.literal("Entering " + d.label() + ".").formatted(Formatting.GOLD), false);
        if (!d.lore().isEmpty()) p.sendMessage(Text.literal(d.lore()).withColor(0xC8B88A), false);
        if (d.raid() && !in.killed.isEmpty()) p.sendMessage(Text.literal("Bosses already defeated here: " + in.killed.size() + " of " + bossCount(d) + ".").formatted(Formatting.YELLOW), false);
    }

    static int bossCount(Def d) { int n = 0; for (Room r : d.rooms()) n += r.bosses().size(); return n; }

    static Inst create(MinecraftServer s, Def d, String key) {
        ServerWorld iw = world(s);
        State st = State.of(s);
        Set<Integer> used = new HashSet<>();
        for (Inst x : LIVE.values()) if (x.def == d) used.add(x.slot);
        for (NbtCompound r : st.raids.values()) if (r.getString("def").equals(d.id())) used.add(r.getInt("slot"));
        int slot = 0;
        while (used.contains(slot)) slot++;
        Inst in = new Inst();
        in.id = st.nextId++;
        in.def = d; in.slot = slot; in.key = key;
        in.origin = origin(s, d, slot);
        in.plan = InstanceBuild.plan(d, in.origin);
        String bk = d.id() + ":" + slot;
        if (!Objects.equals(st.builtHash.get(bk), d.layoutHash())) {
            long t0 = System.currentTimeMillis();
            int n = InstanceBuild.build(iw, d, in.plan);
            st.builtHash.put(bk, d.layoutHash());
            SaintsAndSins.LOG.info("Built {} in slot {}: {} blocks in {} ms", d.id(), slot, n, System.currentTimeMillis() - t0);
        }
        st.markDirty();
        LIVE.put(in.id, in);
        return in;
    }

    static Inst restore(MinecraftServer s, NbtCompound r) {
        Def d = DEFS.get(r.getString("def"));
        if (d == null) return null;
        Inst in = new Inst();
        in.id = r.getInt("id"); in.def = d; in.slot = r.getInt("slot"); in.key = "";
        in.origin = origin(s, d, in.slot);
        in.plan = InstanceBuild.plan(d, in.origin);
        NbtList k = r.getList("killed", NbtElement.STRING_TYPE);
        for (int i = 0; i < k.size(); i++) in.killed.add(k.getString(i));
        in.persistent = true;
        LIVE.put(in.id, in);
        return in;
    }

    static void saveRaid(MinecraftServer s, Inst in) {
        State st = State.of(s);
        NbtCompound r = new NbtCompound();
        r.putInt("id", in.id); r.putString("def", in.def.id()); r.putInt("slot", in.slot);
        NbtList k = new NbtList(); in.killed.forEach(x -> k.add(net.minecraft.nbt.NbtString.of(x))); r.put("killed", k);
        st.raids.put(in.id, r);
        in.persistent = true;
        st.markDirty();
    }

    /** Back out through the entrance. */
    static void leave(ServerPlayerEntity p, Def d, String msg) {
        WHERE.remove(p.getUuid());
        ServerWorld o = p.getServer().getOverworld();
        BlockPos e = arch(o, d);
        p.teleport(o, e.getX() + 3.5, e.getY(), e.getZ() + .5, -90f, 0f);
        if (msg != null) p.sendMessage(Text.literal(msg).formatted(Formatting.YELLOW), false);
    }

    static void close(MinecraftServer s, Inst in) {
        for (Encounters.IMob im : in.mobs) { Encounters.BY_UUID.remove(im.uuid); if (im.e != null && !im.e.isRemoved()) im.e.discard(); }
        in.mobs.clear();
        in.fight.end();
        LIVE.remove(in.id);
    }

    // ------------------------------------------------------------------ entrances in the world

    static BlockPos entranceBase(ServerWorld o, Def d) {
        int[] ys = new int[9];
        int k = 0;
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            o.getChunk((d.ex() + dx * 3) >> 4, (d.ez() + dz * 3) >> 4);
            ys[k++] = o.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, d.ex() + dx * 3, d.ez() + dz * 3);
        }
        Arrays.sort(ys);
        return new BlockPos(d.ex(), ys[4], d.ez());
    }

    static final Map<String, BlockPos> ARCH = new HashMap<>();

    static BlockPos arch(ServerWorld o, Def d) {
        BlockPos b = ARCH.get(d.id());
        if (b == null) {
            State st = State.of(o.getServer());
            if (st.entrances.contains(d.id())) {
                // find the platform we built: the accent block under the arch
                b = entranceBase(o, d);
                for (int y = b.getY() + 3; y > b.getY() - 8; y--) {
                    BlockPos t = new BlockPos(d.ex(), y, d.ez() - 2);
                    if (o.getBlockState(t).isOf(Blocks.CHISELED_STONE_BRICKS)) { b = new BlockPos(d.ex(), y, d.ez()); break; }
                }
            } else b = buildArch(o, d);
            ARCH.put(d.id(), b);
        }
        return b;
    }

    static BlockPos buildArch(ServerWorld o, Def d) {
        BlockPos base = entranceBase(o, d);
        int x = base.getX(), y = base.getY(), z = base.getZ();
        BlockState floor = Blocks.MOSSY_STONE_BRICKS.getDefaultState(), frame = Blocks.STONE_BRICKS.getDefaultState(),
                corner = Blocks.CHISELED_STONE_BRICKS.getDefaultState(), air = Blocks.AIR.getDefaultState();
        BlockPos.Mutable m = new BlockPos.Mutable();
        for (int dx = -3; dx <= 4; dx++) for (int dz = -3; dz <= 3; dz++) {
            m.set(x + dx, y - 1, z + dz); o.setBlockState(m, floor, Block.NOTIFY_LISTENERS);
            for (int dy = 0; dy <= 5; dy++) { m.set(x + dx, y + dy, z + dz); o.setBlockState(m, air, Block.NOTIFY_LISTENERS); }
        }
        for (int dy = 0; dy <= 4; dy++) for (int dz : new int[]{-2, 2}) { m.set(x, y + dy, z + dz); o.setBlockState(m, dy == 0 ? corner : frame, Block.NOTIFY_LISTENERS); }
        for (int dz = -2; dz <= 2; dz++) { m.set(x, y + 4, z + dz); o.setBlockState(m, Math.abs(dz) == 2 ? corner : frame, Block.NOTIFY_LISTENERS); }
        m.set(x, y + 5, z); o.setBlockState(m, Blocks.LANTERN.getDefaultState(), Block.NOTIFY_LISTENERS);
        State st = State.of(o.getServer());
        st.entrances.add(d.id());
        st.markDirty();
        return new BlockPos(x, y, z);
    }

    // ------------------------------------------------------------------ tick

    static void tick(MinecraftServer s) {
        if (!Corinthio.isActive(s)) return;
        long t = s.getTicks();
        ServerWorld iw = world(s);
        if (iw == null) return;
        if (t % 5 == 0) {
            ServerWorld o = s.getOverworld();
            for (ServerPlayerEntity p : o.getPlayers()) {
                if (p.isSpectator()) continue;
                for (Def d : DEFS.values()) {
                    double dx = p.getX() - d.ex(), dz = p.getZ() - d.ez();
                    double d2 = dx * dx + dz * dz;
                    if (d2 > 96 * 96 || !o.isChunkLoaded(d.ex() >> 4, d.ez() >> 4)) continue;
                    BlockPos a = arch(o, d);
                    if (t % 10 == 0) o.spawnParticles(ParticleTypes.PORTAL, a.getX() + .5, a.getY() + 1.6, a.getZ() + .5, 12, .2, .9, 1.0, .2);
                    double ax = p.getX() - (a.getX() + .5), az = p.getZ() - (a.getZ() + .5), ay = p.getY() - a.getY();
                    if (Math.abs(ax) < 0.7 && Math.abs(az) < 1.6 && ay > -0.5 && ay < 3) { enter(p, d); break; }
                    if (ax * ax + az * az < 100 && t - NEAR_MSG.getOrDefault(p.getUuid(), -10000L) > 600) {
                        NEAR_MSG.put(p.getUuid(), t);
                        p.sendMessage(Text.literal(d.label() + ". Walk through the arch to enter.").formatted(Formatting.GOLD), true);
                    }
                }
            }
            // players inside: the way out, and keeping track of who is where
            for (ServerPlayerEntity p : iw.getPlayers()) {
                Inst in = at(p);
                if (in == null) { in = instanceAtPos(p.getBlockPos()); if (in != null) WHERE.put(p.getUuid(), in.id); else continue; }
                InstanceBuild.Box e = in.plan.exit();
                if (p.getX() < e.x0() + 1.6 && Math.abs(p.getZ() - (e.cz() + .5)) < 1.6 && p.getY() < e.y1() + 1) leave(p, in.def, null);
                if (t % 20 == 0) iw.spawnParticles(ParticleTypes.PORTAL, e.x0() + .6, e.y0() + 1.6, e.cz() + .5, 8, .1, .9, 1.0, .2);
            }
        }
        // instances: fights, emptiness, expiry
        for (Inst in : List.copyOf(LIVE.values())) {
            List<ServerPlayerEntity> inside = new ArrayList<>();
            for (ServerPlayerEntity p : iw.getPlayers()) if (Integer.valueOf(in.id).equals(WHERE.get(p.getUuid())) && p.isAlive()) inside.add(p);
            if (!inside.isEmpty()) { in.emptySince = -1; Encounters.tick(iw, in, inside, t); continue; }
            if (in.emptySince < 0) in.emptySince = t;
            if (Encounters.anyEngaged(in)) Encounters.evadeAll(iw, in);
            if (!in.def.raid() && t - in.emptySince > EMPTY_TICKS) close(s, in);
            else if (in.def.raid() && in.killed.isEmpty() && t - in.emptySince > EMPTY_TICKS) close(s, in);
            else if (in.def.raid() && t - in.emptySince > EMPTY_TICKS && in.populated) {
                // a saved raid nobody is in: drop the creatures, keep the save; they come back when someone enters
                for (Encounters.IMob im : in.mobs) { Encounters.BY_UUID.remove(im.uuid); if (im.e != null && !im.e.isRemoved()) im.e.discard(); }
                in.mobs.clear();
                in.populated = false;
            }
        }
        // the weekly raid reset
        if (t % 200 == 0) {
            State st = State.of(s);
            long now = System.currentTimeMillis();
            if (st.nextReset == 0) { st.nextReset = nextTuesday(); st.markDirty(); }
            else if (now >= st.nextReset) {
                st.nextReset = nextTuesday();
                st.saved.clear();
                for (Integer id : List.copyOf(st.raids.keySet())) {
                    Inst in = LIVE.get(id);
                    if (in != null) {
                        for (ServerPlayerEntity p : iw.getPlayers()) if (Integer.valueOf(in.id).equals(WHERE.get(p.getUuid()))) leave(p, in.def, "The raid has reset.");
                        close(s, in);
                    }
                }
                st.raids.clear();
                st.markDirty();
                for (ServerPlayerEntity p : s.getPlayerManager().getPlayerList()) p.sendMessage(Text.literal("Raid instances have reset for the week.").formatted(Formatting.YELLOW), false);
            }
        }
    }

    // ------------------------------------------------------------------ boss kills and lockouts

    /** A boss died: mark it, and save everyone inside to a raid. */
    static void bossKilled(MinecraftServer s, Inst in, String bossId, List<ServerPlayerEntity> inside) {
        in.killed.add(bossId);
        if (!in.def.raid()) return;
        State st = State.of(s);
        for (ServerPlayerEntity p : inside) {
            Map<String, Integer> m = st.saved.computeIfAbsent(p.getUuid(), k -> new HashMap<>());
            if (!Integer.valueOf(in.id).equals(m.get(in.def.id()))) {
                m.put(in.def.id(), in.id);
                p.sendMessage(Text.literal("You are now saved to this instance (" + in.def.name() + ", ID " + in.id + ").").formatted(Formatting.YELLOW), false);
            }
        }
        saveRaid(s, in);
    }

    static void raidInfo(ServerPlayerEntity p) {
        State st = State.of(p.getServer());
        Map<String, Integer> m = st.saved.getOrDefault(p.getUuid(), Map.of());
        if (m.isEmpty()) { Combat.err(p, "You are not saved to any raid."); return; }
        long left = Math.max(0, st.nextReset - System.currentTimeMillis()) / 60000;
        for (var e : m.entrySet()) {
            Def d = DEFS.get(e.getKey());
            NbtCompound r = st.raids.get(e.getValue());
            int k = r == null ? 0 : r.getList("killed", NbtElement.STRING_TYPE).size();
            p.sendMessage(Text.literal((d == null ? e.getKey() : d.name()) + " — ID " + e.getValue() + ", " + k + "/" + (d == null ? "?" : bossCount(d))
                    + " bosses, resets in " + left / 1440 + "d " + left / 60 % 24 + "h " + left % 60 + "m").formatted(Formatting.YELLOW), false);
        }
    }

    /** The leader (or a lone player) clears their dungeon copies, if nobody is inside. */
    static void resetAll(ServerPlayerEntity p) {
        Party.Group g = Party.of(p);
        if (g != null && !p.getUuid().equals(g.leader)) { Combat.err(p, "Only the group leader can reset instances."); return; }
        String key = groupKey(p);
        int n = 0;
        for (Inst in : List.copyOf(LIVE.values())) {
            if (!in.key.equals(key) || in.def.raid()) continue;
            boolean busy = WHERE.containsValue(in.id);
            if (busy) { Combat.err(p, "Cannot reset " + in.def.name() + ". There are players still inside the instance."); continue; }
            close(p.getServer(), in);
            n++;
            Text msg = Text.literal(in.def.name() + " has been reset.").formatted(Formatting.YELLOW);
            if (g != null) Party.tell(g, msg, null); else p.sendMessage(msg, false);
        }
        if (n == 0) Combat.err(p, "You have no dungeon instances to reset.");
    }

    // ------------------------------------------------------------------ testing

    /** Straight into an instance, from anywhere (for testing). */
    public static String testEnter(ServerPlayerEntity p, String id) {
        Def d = DEFS.get(id);
        if (d == null) return "No such instance. Known: " + String.join(", ", DEFS.keySet());
        enter(p, d);
        return "";
    }

    /** The overworld entrance of an instance (for testing). */
    public static BlockPos entrance(ServerPlayerEntity p, String id) {
        Def d = DEFS.get(id);
        return d == null ? null : arch(p.getServer().getOverworld(), d);
    }

    public static Set<String> ids() { return DEFS.keySet(); }
}
