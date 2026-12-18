package dev.saintsandsins;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.saintsandsins.rpg.Calling;
import dev.saintsandsins.rpg.Race;
import dev.saintsandsins.rpg.Rpg;
import dev.saintsandsins.rpg.RpgData;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * Character creation: the personality quiz, calling, faction, race and looks are all chosen on the client in one
 * screen and sent here as one "create" action. A new character then plays their faction's prologue.
 * Characters made before races existed are asked for a race and looks only.
 */
public final class Creation {
    private Creation() {}

    /** While a character is still being made, the body standing in the world cannot drown, burn, starve or be hurt. */
    static void init() {
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.register(s -> {
            for (ServerPlayerEntity p : s.getPlayerManager().getPlayerList()) {
                if (!creating(p)) continue;
                p.setAir(p.getMaxAir());
                p.setFireTicks(0);
                p.fallDistance = 0;
                if (p.getHealth() < p.getMaxHealth()) p.setHealth(p.getMaxHealth());
                p.getHungerManager().setFoodLevel(20);
            }
        });
        net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents.ALLOW_DAMAGE.register((e, src, amt) ->
                !(e instanceof ServerPlayerEntity p) || !creating(p));
    }

    static boolean creating(ServerPlayerEntity p) {
        CorinthioState.PlayerData d = QuestService.data(p);
        return d.faction == null || d.rpg.calling == null || d.rpg.race == null;
    }

    static void onJoin(ServerPlayerEntity p) {
        CorinthioState.PlayerData d = QuestService.data(p);
        RpgData r = d.rpg;
        broadcastLooks(p);
        sendAllLooks(p);
        if (p.getWorld().getRegistryKey() == Prologue.KEY) {   // left in the middle of a scene: its stage is gone
            if (d.faction != null && r.prologue) Prologue.finish(p, d.faction, false);
            else if (d.faction == null || r.calling == null || r.race == null) {
                var o = p.getServer().getOverworld(); var sp = o.getSpawnPos();
                p.teleport(o, sp.getX() + 0.5, Landmarks.top(o, sp.getX(), sp.getZ()), sp.getZ() + 0.5, 0, 0);
            }
        }
        if (d.faction == null || r.calling == null) open(p, "new");
        else if (r.race == null) open(p, "looks");
        else if (!r.prologue) Prologue.start(p);
    }

    static void open(ServerPlayerEntity p, String mode) {
        JsonObject j = new JsonObject();
        j.addProperty("mode", mode);
        CorinthioState.PlayerData d = QuestService.data(p);
        if (d.faction != null) j.addProperty("faction", d.faction.id);
        if (d.rpg.calling != null) j.addProperty("calling", d.rpg.calling.id);
        if (d.rpg.race != null) j.addProperty("race", d.rpg.race.id);
        if (d.rpg.looks != null && d.rpg.looks.length > 0) { JsonArray a = new JsonArray(); for (int v : d.rpg.looks) a.add(v); j.add("looks", a); }
        Net.ui(p, "create", j);
    }

    static void create(ServerPlayerEntity p, String json) {
        CorinthioState.PlayerData d = QuestService.data(p);
        RpgData r = d.rpg;
        JsonObject o;
        try { o = JsonParser.parseString(json).getAsJsonObject(); } catch (Exception e) { return; }
        Race race = Race.byId(str(o, "race"));
        if (race == null) return;
        int[] looks = new int[10];
        if (o.has("looks")) {
            JsonArray a = o.getAsJsonArray("looks");
            for (int i = 0; i < looks.length && i < a.size(); i++) looks[i] = Math.max(0, Math.min(15, a.get(i).getAsInt()));
        }
        boolean fresh = d.faction == null || r.calling == null;
        if (fresh) {
            Faction f = Faction.byId(str(o, "faction"));
            Calling c = Calling.byId(str(o, "calling"));
            if (f == null || c == null) return;
            QuestService.pickFaction(p, d, f.id, "later");
            if (d.faction == null) return;
            Rpg.pickCalling(p, r, c.id);
            r.prologue = false;
        }
        r.race = race;
        r.looks = looks;
        Rpg.dirty(p);
        Rpg.refreshStats(p);
        Rpg.syncSoon(p);
        broadcastLooks(p);
        if (fresh) Prologue.start(p);
    }

    /** Everyone online learns this player's looks. */
    public static void broadcastLooks(ServerPlayerEntity p) {
        JsonObject j = new JsonObject();
        j.add(p.getUuidAsString(), looksJson(QuestService.data(p).rpg));
        for (ServerPlayerEntity o : p.getServer().getPlayerManager().getPlayerList()) Net.ui(o, "looks", j);
    }

    private static void sendAllLooks(ServerPlayerEntity to) {
        JsonObject j = new JsonObject();
        for (ServerPlayerEntity o : to.getServer().getPlayerManager().getPlayerList())
            j.add(o.getUuidAsString(), looksJson(QuestService.data(o).rpg));
        Net.ui(to, "looks", j);
    }

    private static JsonObject looksJson(RpgData r) {
        JsonObject e = new JsonObject();
        e.addProperty("race", r.race != null ? r.race.id : "");
        JsonArray a = new JsonArray();
        for (int v : r.looks) a.add(v);
        e.add("looks", a);
        return e;
    }

    /** The actor skin of this player, for cutscenes. */
    public static String skinOf(ServerPlayerEntity p) { return "player:" + p.getUuidAsString(); }

    private static String str(JsonObject o, String k) { return o.has(k) ? o.get(k).getAsString() : ""; }
}
