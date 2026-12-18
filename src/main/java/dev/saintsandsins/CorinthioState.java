package dev.saintsandsins;

import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtString;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.PersistentState;

import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Everything the mod saves for a world: each player's faction, reputation and quests, and whether the hub is built. */
public final class CorinthioState extends PersistentState {

    public static final class PlayerData {
        public Faction faction;
        public Sin sin;
        public final int[] rep = new int[Faction.values().length];
        /** Active quests in the order accepted, with progress per objective. */
        public final LinkedHashMap<String, int[]> active = new LinkedHashMap<>();
        public final Set<String> done = new HashSet<>();
        /** Daily and weekly quests: when each was last handed in (the reset period number; see QuestService.period). */
        public final java.util.Map<String, Long> repeats = new java.util.HashMap<>();
        /** Calling, level, gear, coin and action bar. */
        public dev.saintsandsins.rpg.RpgData rpg = new dev.saintsandsins.rpg.RpgData();

        NbtCompound write(RegistryWrapper.WrapperLookup lookup) {
            NbtCompound n = new NbtCompound();
            n.put("rpg", rpg.write(lookup));
            if (faction != null) n.putString("faction", faction.id);
            if (sin != null) n.putString("sin", sin.name());
            n.putIntArray("rep", rep);
            NbtCompound a = new NbtCompound();
            active.forEach(a::putIntArray);
            n.put("active", a);
            NbtList d = new NbtList();
            for (String s : done) d.add(NbtString.of(s));
            n.put("done", d);
            NbtCompound rp = new NbtCompound();
            repeats.forEach(rp::putLong);
            n.put("repeats", rp);
            return n;
        }

        static PlayerData read(NbtCompound n, RegistryWrapper.WrapperLookup lookup) {
            PlayerData p = new PlayerData();
            if (n.contains("rpg")) p.rpg = dev.saintsandsins.rpg.RpgData.read(n.getCompound("rpg"), lookup);
            p.faction = Faction.byId(n.getString("faction"));
            p.sin = Sin.byId(n.getString("sin"));
            int[] r = n.getIntArray("rep");
            System.arraycopy(r, 0, p.rep, 0, Math.min(r.length, p.rep.length));
            NbtCompound a = n.getCompound("active");
            for (String k : a.getKeys()) p.active.put(k, a.getIntArray(k));
            NbtList d = n.getList("done", NbtElement.STRING_TYPE);
            for (int i = 0; i < d.size(); i++) p.done.add(d.getString(i));
            NbtCompound rp = n.getCompound("repeats");
            for (String k : rp.getKeys()) p.repeats.put(k, rp.getLong(k));
            return p;
        }
    }

    public final Map<UUID, PlayerData> players = new HashMap<>();
    public boolean hubBuilt;
    public int hubX, hubY, hubZ;
    /** Which version of the story landmarks (the Stone, NPCs out in the wilds) this world has. */
    public int landmarks;
    /** The one living copy of each NPC that stands out in the wilds; any other copy is removed when it loads. */
    public final Map<String, UUID> wild = new HashMap<>();

    public PlayerData get(UUID id) {
        return players.computeIfAbsent(id, k -> { markDirty(); return new PlayerData(); });
    }

    @Override
    public NbtCompound writeNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup lookup) {
        NbtCompound ps = new NbtCompound();
        players.forEach((k, v) -> ps.put(k.toString(), v.write(lookup)));
        nbt.put("players", ps);
        nbt.putBoolean("hubBuilt", hubBuilt);
        nbt.putIntArray("hub", new int[]{hubX, hubY, hubZ});
        nbt.putInt("landmarks", landmarks);
        NbtCompound wl = new NbtCompound();
        wild.forEach((k, v) -> wl.putUuid(k, v));
        nbt.put("wild", wl);
        return nbt;
    }

    static CorinthioState read(NbtCompound nbt, RegistryWrapper.WrapperLookup lookup) {
        CorinthioState s = new CorinthioState();
        NbtCompound ps = nbt.getCompound("players");
        for (String k : ps.getKeys()) {
            try { s.players.put(UUID.fromString(k), PlayerData.read(ps.getCompound(k), lookup)); }
            catch (IllegalArgumentException ignored) {}
        }
        s.hubBuilt = nbt.getBoolean("hubBuilt");
        s.landmarks = nbt.getInt("landmarks");
        NbtCompound wl = nbt.getCompound("wild");
        for (String k : wl.getKeys()) s.wild.put(k, wl.getUuid(k));
        int[] h = nbt.getIntArray("hub");
        if (h.length == 3) { s.hubX = h[0]; s.hubY = h[1]; s.hubZ = h[2]; }
        return s;
    }

    private static final Type<CorinthioState> TYPE = new Type<>(CorinthioState::new, CorinthioState::read, null);

    public static CorinthioState of(MinecraftServer server) {
        return server.getOverworld().getPersistentStateManager().getOrCreate(TYPE, "saintsandsins");
    }
}
