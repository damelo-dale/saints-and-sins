package dev.saintsandsins.rpg;

import dev.saintsandsins.CorinthioState;
import dev.saintsandsins.Faction;
import dev.saintsandsins.QuestService;
import dev.saintsandsins.world.MapEdits;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;

import java.util.Set;

/**
 * Who holds the ground a player stands on, from the map editor: realms (areas whose kind is "realm:<faction>") are the
 * zones, world features (castles, towns, shrines...) the subzones. Drives the zone text, rest areas, trespass warnings
 * and reputation for killing on a faction's land.
 */
public final class Territory {
    private Territory() {}

    /** Where a player is. {@code holder} is the faction whose ground it is (null for the wilds); {@code status} as WoW colours it. */
    public record Zone(String zone, String sub, Faction holder, String type, Status status, String placeFaction, String realmFaction) {
        String key() { return zone + "|" + sub; }
    }

    public enum Status { SANCTUARY, FRIENDLY, HOSTILE, CONTESTED, NEUTRAL }

    /** Feature types with an inn, barracks or guesthouse: resting there fills the rested pool. */
    private static final Set<String> REST_TYPES = Set.of("capital", "town", "village", "castle", "temple");

    public static Zone at(ServerPlayerEntity p) {
        if (Instances.inInstance(p)) return new Zone(Instances.zoneName(p), "", null, "instance", Status.NEUTRAL, "", "");
        double x = p.getX(), z = p.getZ();
        MapEdits.Feature realm = MapEdits.realmAt(x, z), place = MapEdits.featureAt(x, z);
        String zone = realm != null ? plain(realm.name()) : "The Wilds";
        String sub = place != null ? plain(place.name()) : "";
        String fid = place != null ? place.faction() : realm != null ? realm.faction() : "none";
        Faction holder = Faction.byId(fid);
        Status st;
        if (Rpg.atHearth(p)) st = Status.SANCTUARY;
        else if ("contested".equals(fid)) st = Status.CONTESTED;
        else if (holder == null) st = Status.NEUTRAL;
        else st = rep(p, holder) < -3000 ? Status.HOSTILE : rep(p, holder) >= 3000 ? Status.FRIENDLY : Status.NEUTRAL;
        return new Zone(zone, sub, holder, place != null ? place.type() : "", st, place != null ? place.faction() : "", realm != null ? realm.faction() : "");
    }

    /** A map name without its editor note: "Hern Hall (royal castle)" shows as "Hern Hall"; "Howard's Knob: the Sword..." as "Howard's Knob". */
    static String plain(String n) {
        int k = n.indexOf(" ("), c = n.indexOf(": ");
        if (k > 0) n = n.substring(0, k);
        if (c > 0) n = n.substring(0, c);
        return n.trim();
    }

    static int rep(ServerPlayerEntity p, Faction f) {
        var d = QuestService.data(p);
        return d.faction == null ? 0 : d.rep[f.ordinal()];
    }

    /** Rest areas: the hearth, and the towns, castles and shrines of a faction that is at least neutral to you. */
    static boolean restArea(ServerPlayerEntity p) {
        if (Rpg.atHearth(p)) return true;
        Zone z = at(p);
        return z.holder() != null && REST_TYPES.contains(z.type()) && rep(p, z.holder()) >= 0;
    }

    /** Called every second per player: announces a new zone and warns trespassers. */
    static void tick(ServerPlayerEntity p, Combat.Live L) {
        Zone z = at(p);
        if (z.key().equals(L.zoneKey)) return;
        boolean first = L.zoneKey.isEmpty();
        L.zoneKey = z.key();
        L.zone = z;
        Rpg.syncSoon(p);
        if (!first && z.status() == Status.HOSTILE)
            p.sendMessage(Text.literal("You are trespassing on " + z.holder().displayName + " ground. Their people will not welcome you here.").withColor(0xFF4040), false);
    }

    /** Killing on a faction's ground defends it: 5 reputation per kill (grey kills too, as in WoW), up to Honored, unless they hate you. */
    static void onKill(ServerPlayerEntity p, int xp) {
        Zone z = at(p);
        if (z.holder() == null || z.status() == Status.HOSTILE) return;
        var d = QuestService.data(p);
        if (d.faction == null || d.rep[z.holder().ordinal()] >= 9000) return;
        QuestService.addRep(p, d, z.holder(), 5);
        CorinthioState.of(p.getServer()).markDirty();
    }
}
