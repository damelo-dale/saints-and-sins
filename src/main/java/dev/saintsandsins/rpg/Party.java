package dev.saintsandsins.rpg;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import dev.saintsandsins.Corinthio;
import dev.saintsandsins.Net;
import dev.saintsandsins.npc.CorinthioNpcEntity;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.command.argument.EntityArgumentType;
import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.ClickEvent;
import net.minecraft.text.HoverEvent;
import net.minecraft.text.MutableText;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.*;

import static net.minecraft.server.command.CommandManager.argument;
import static net.minecraft.server.command.CommandManager.literal;

/**
 * Groups of up to five, as in a classic MMO, or raid groups of up to 40 in subgroups of five (/party raid; /ra speaks to it).
 * <pre>
 *  /invite &lt;player&gt;   /party accept | decline | leave | kick | promote | loot | threshold   /p &lt;message&gt;   /roll [max]
 *  the first player (or group) to damage a creature tags it: only they get experience, loot and quest credit from it
 *  experience: worked out for the highest-level member in range, times a group bonus (3: ×1.166, 4: ×1.3, 5: ×1.4),
 *  then shared by level: each member gets total × bonus × own level ÷ sum of levels (raids get no bonus)
 *  money is split evenly among members in range
 *  loot: Free for All (the tagger), Round Robin (members take turns), Group Loot (round robin below the threshold,
 *  Need / Greed / Pass rolls at or above it; Need beats Greed, highest roll of 1–100 wins)
 * </pre>
 * Members must be alive and within 100 blocks of the kill to share in it. Groups last until the server stops.
 */
public final class Party {
    private Party() {}

    public static final int MAX = 5, RAID_MAX = 40;
    static int nextGroupId;
    static int cap(Group g) { return g != null && g.raid ? RAID_MAX : MAX; }
    static final double RANGE = 100;
    static final int PARTY_COLOR = 0xAAAAFF;

    public enum Loot {
        FFA("ffa", "Free for All"), ROUND_ROBIN("rr", "Round Robin"), GROUP("group", "Group Loot");
        final String id, name;
        Loot(String id, String name) { this.id = id; this.name = name; }
    }

    public static final class Group {
        final List<UUID> members = new ArrayList<>();
        final Map<UUID, String> names = new HashMap<>();
        public final int id = ++nextGroupId;
        public boolean raid;
        UUID leader;
        Loot loot = Loot.GROUP;
        Quality threshold = Quality.UNCOMMON;
        int turn;
    }

    record Invite(UUID from, long expires) {}
    record Tag(UUID player, long time) {}

    static final Map<UUID, Group> OF = new HashMap<>();
    static final Map<UUID, Invite> INVITES = new HashMap<>();
    static final Map<UUID, Tag> TAGS = new HashMap<>();
    static final Map<Integer, Roll> ROLLS = new HashMap<>();
    static int nextRoll = 1;

    public static void init() {
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((e, src, amt) -> {
            if (e instanceof MobEntity m && !(e instanceof CorinthioNpcEntity) && src.getAttacker() instanceof ServerPlayerEntity p
                    && Corinthio.isActive(p.getServer())) {
                Tag t = TAGS.get(m.getUuid());
                long now = p.getServer().getTicks();
                if (t == null || now - t.time() > 12000 || m.getHealth() >= m.getMaxHealth() && m.getTarget() == null) TAGS.put(m.getUuid(), new Tag(p.getUuid(), now));
            }
            return true;
        });
        ServerTickEvents.END_SERVER_TICK.register(Party::tick);
        ServerPlayConnectionEvents.DISCONNECT.register((h, s) -> {
            Group g = OF.get(h.player.getUuid());
            if (g != null) tell(g, h.player.getName().getString() + " has gone offline.", null);
        });
        ServerPlayConnectionEvents.JOIN.register((h, sender, s) -> {
            Group g = OF.get(h.player.getUuid());
            if (g != null) { g.names.put(h.player.getUuid(), h.player.getName().getString()); tell(g, h.player.getName().getString() + " has come online.", h.player); }
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> { OF.clear(); INVITES.clear(); TAGS.clear(); ROLLS.clear(); });
        CommandRegistrationCallback.EVENT.register((d, reg, env) -> {
            d.register(literal("invite").then(argument("player", EntityArgumentType.player()).executes(c -> {
                invite(c.getSource().getPlayerOrThrow(), EntityArgumentType.getPlayer(c, "player")); return 1; })));
            d.register(literal("p").then(argument("message", StringArgumentType.greedyString()).executes(c -> {
                say(c.getSource().getPlayerOrThrow(), StringArgumentType.getString(c, "message")); return 1; })));
            d.register(literal("ra").then(argument("message", StringArgumentType.greedyString()).executes(c -> {
                say(c.getSource().getPlayerOrThrow(), StringArgumentType.getString(c, "message")); return 1; })));
            d.register(literal("roll").executes(c -> { randomRoll(c.getSource().getPlayerOrThrow(), 100); return 1; })
                    .then(argument("max", IntegerArgumentType.integer(1, 1_000_000)).executes(c -> {
                        randomRoll(c.getSource().getPlayerOrThrow(), IntegerArgumentType.getInteger(c, "max")); return 1; })));
            d.register(literal("party").executes(c -> { list(c.getSource().getPlayerOrThrow()); return 1; })
                    .then(literal("accept").executes(c -> { accept(c.getSource().getPlayerOrThrow()); return 1; }))
                    .then(literal("decline").executes(c -> { decline(c.getSource().getPlayerOrThrow()); return 1; }))
                    .then(literal("leave").executes(c -> { leave(c.getSource().getPlayerOrThrow()); return 1; }))
                    .then(literal("raid").executes(c -> { convert(c.getSource().getPlayerOrThrow()); return 1; }))
                    .then(literal("kick").then(argument("name", StringArgumentType.word()).executes(c -> {
                        kick(c.getSource().getPlayerOrThrow(), StringArgumentType.getString(c, "name")); return 1; })))
                    .then(literal("promote").then(argument("name", StringArgumentType.word()).executes(c -> {
                        promote(c.getSource().getPlayerOrThrow(), StringArgumentType.getString(c, "name")); return 1; })))
                    .then(literal("loot").then(argument("method", StringArgumentType.word()).executes(c -> {
                        setLoot(c.getSource().getPlayerOrThrow(), StringArgumentType.getString(c, "method")); return 1; })))
                    .then(literal("threshold").then(argument("quality", StringArgumentType.word()).executes(c -> {
                        setThreshold(c.getSource().getPlayerOrThrow(), StringArgumentType.getString(c, "quality")); return 1; }))));
        });
    }

    // ------------------------------------------------------------------ membership

    public static Group of(ServerPlayerEntity p) { return OF.get(p.getUuid()); }
    static String name(Group g, UUID u) { return g.names.getOrDefault(u, "?"); }

    static void err(ServerPlayerEntity p, String s) { p.sendMessage(Text.literal(s).formatted(Formatting.YELLOW), false); }

    static void invite(ServerPlayerEntity p, ServerPlayerEntity t) {
        if (t == p) { err(p, "You can't invite yourself."); return; }
        Group g = of(p);
        if (g != null && !p.getUuid().equals(g.leader)) { err(p, "You are not the party leader."); return; }
        if (g != null && g.members.size() >= cap(g)) { err(p, g.raid ? "Your raid is full." : "Your party is full."); return; }
        if (of(t) != null) { err(p, t.getName().getString() + " is already in a group."); return; }
        Invite old = INVITES.get(t.getUuid());
        if (old != null && old.expires() > p.getServer().getTicks() && !old.from().equals(p.getUuid())) {
            err(p, t.getName().getString() + " has already been invited to a group."); return;
        }
        INVITES.put(t.getUuid(), new Invite(p.getUuid(), p.getServer().getTicks() + 1200));
        err(p, "You have invited " + t.getName().getString() + " to join your group.");
        MutableText m = Text.literal(p.getName().getString() + " invites you to a group. ").formatted(Formatting.YELLOW)
                .append(link("[Accept]", "/party accept", Formatting.GREEN)).append(" ")
                .append(link("[Decline]", "/party decline", Formatting.RED));
        t.sendMessage(m, false);
        JsonObject j = new JsonObject();
        j.addProperty("from", p.getName().getString());
        Net.ui(t, "invite", j);
        t.playSoundToPlayer(SoundEvents.BLOCK_NOTE_BLOCK_BELL.value(), SoundCategory.PLAYERS, 0.6f, 1.4f);
    }

    static MutableText link(String label, String cmd, Formatting f) {
        return Text.literal(label).setStyle(Style.EMPTY.withColor(f).withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, cmd))
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Text.literal(cmd))));
    }

    static void accept(ServerPlayerEntity p) {
        Invite inv = INVITES.remove(p.getUuid());
        MinecraftServer s = p.getServer();
        if (inv == null || inv.expires() < s.getTicks()) { err(p, "You have no pending invitation."); return; }
        if (of(p) != null) { err(p, "You are already in a group."); return; }
        ServerPlayerEntity from = s.getPlayerManager().getPlayer(inv.from());
        Group g = OF.get(inv.from());
        if (g == null) {
            if (from == null) { err(p, "That invitation has lapsed."); return; }
            g = new Group();
            g.leader = from.getUuid();
            g.members.add(from.getUuid());
            g.names.put(from.getUuid(), from.getName().getString());
            OF.put(from.getUuid(), g);
            err(from, "You are now the group leader.");
        }
        if (g.members.size() >= cap(g)) { err(p, "That group is full."); return; }
        tell(g, p.getName().getString() + " joins the party.", null);
        g.members.add(p.getUuid());
        g.names.put(p.getUuid(), p.getName().getString());
        OF.put(p.getUuid(), g);
        err(p, "You have joined " + name(g, g.leader) + "'s group. Loot: " + g.loot.name + ".");
        syncAll(g);
    }

    static void decline(ServerPlayerEntity p) {
        Invite inv = INVITES.remove(p.getUuid());
        if (inv == null) { err(p, "You have no pending invitation."); return; }
        ServerPlayerEntity from = p.getServer().getPlayerManager().getPlayer(inv.from());
        if (from != null) err(from, p.getName().getString() + " declines your group invitation.");
        err(p, "Invitation declined.");
    }

    static void leave(ServerPlayerEntity p) {
        Group g = of(p);
        if (g == null) { err(p, "You aren't in a group."); return; }
        remove(p.getServer(), g, p.getUuid());
        err(p, "You leave the group.");
        Rpg.syncSoon(p);
    }

    static UUID find(Group g, String name) {
        for (UUID u : g.members) if (name(g, u).equalsIgnoreCase(name)) return u;
        return null;
    }

    static void kick(ServerPlayerEntity p, String name) {
        Group g = of(p);
        if (g == null || !p.getUuid().equals(g.leader)) { err(p, "You are not the party leader."); return; }
        UUID u = find(g, name);
        if (u == null || u.equals(p.getUuid())) { err(p, "No such member: " + name); return; }
        ServerPlayerEntity t = p.getServer().getPlayerManager().getPlayer(u);
        remove(p.getServer(), g, u);
        if (t != null) { err(t, "You have been removed from the group."); Rpg.syncSoon(t); }
    }

    static void promote(ServerPlayerEntity p, String name) {
        Group g = of(p);
        if (g == null || !p.getUuid().equals(g.leader)) { err(p, "You are not the party leader."); return; }
        UUID u = find(g, name);
        if (u == null) { err(p, "No such member: " + name); return; }
        g.leader = u;
        tell(g, name(g, u) + " is now the group leader.", null);
        syncAll(g);
    }

    static void remove(MinecraftServer s, Group g, UUID u) {
        String n = name(g, u);
        g.members.remove(u);
        OF.remove(u);
        if (g.members.size() <= 1) {
            for (UUID m : g.members) {
                OF.remove(m);
                ServerPlayerEntity mp = s.getPlayerManager().getPlayer(m);
                if (mp != null) { err(mp, "Your group has been disbanded."); Rpg.syncSoon(mp); }
            }
            g.members.clear();
            return;
        }
        tell(g, n + " leaves the party.", null);
        if (u.equals(g.leader)) {
            g.leader = g.members.get(0);
            tell(g, name(g, g.leader) + " is now the group leader.", null);
        }
        syncAll(g);
    }

    /** The leader turns the party into a raid group of up to 40 (subgroups of five). */
    static void convert(ServerPlayerEntity p) {
        Group g = of(p);
        if (g == null) { err(p, "You must be in a party to form a raid group."); return; }
        if (!p.getUuid().equals(g.leader)) { err(p, "You are not the party leader."); return; }
        if (g.raid) { err(p, "You are already in a raid group."); return; }
        g.raid = true;
        tell(g, "Your party has been converted to a raid group.", null);
        syncAll(g);
    }

    static void setLoot(ServerPlayerEntity p, String m) {
        Group g = of(p);
        if (g == null || !p.getUuid().equals(g.leader)) { err(p, "You are not the party leader."); return; }
        for (Loot l : Loot.values())
            if (l.id.equalsIgnoreCase(m) || l.name().equalsIgnoreCase(m) || l.name.replace(" ", "").equalsIgnoreCase(m)) {
                g.loot = l;
                tell(g, "Looting changed to " + l.name + ".", null);
                syncAll(g);
                return;
            }
        err(p, "Loot methods: ffa, rr, group");
    }

    static void setThreshold(ServerPlayerEntity p, String q) {
        Group g = of(p);
        if (g == null || !p.getUuid().equals(g.leader)) { err(p, "You are not the party leader."); return; }
        for (Quality x : new Quality[]{Quality.UNCOMMON, Quality.RARE, Quality.EPIC})
            if (x.name().equalsIgnoreCase(q)) {
                g.threshold = x;
                tell(g, "Loot threshold set to " + x.name().charAt(0) + x.name().substring(1).toLowerCase() + ".", null);
                return;
            }
        err(p, "Thresholds: uncommon, rare, epic");
    }

    static void list(ServerPlayerEntity p) {
        Group g = of(p);
        if (g == null) { err(p, "You aren't in a group. Use /invite <player>."); return; }
        StringBuilder b = new StringBuilder("Party (" + g.loot.name + ", threshold " + g.threshold.name().toLowerCase() + "): ");
        for (UUID u : g.members) {
            ServerPlayerEntity m = p.getServer().getPlayerManager().getPlayer(u);
            b.append(name(g, u)).append(u.equals(g.leader) ? " (leader)" : "").append(m == null ? " (offline)" : " lv " + Rpg.data(m).level).append(", ");
        }
        err(p, b.substring(0, b.length() - 2));
    }

    static void say(ServerPlayerEntity p, String msg) {
        Group g = of(p);
        if (g == null) { err(p, "You aren't in a party."); return; }
        Text t = Text.literal((g.raid ? "[Raid] [" : "[Party] [") + p.getName().getString() + "]: " + msg).withColor(g.raid ? 0xFF7F00 : PARTY_COLOR);
        for (UUID u : g.members) {
            ServerPlayerEntity m = p.getServer().getPlayerManager().getPlayer(u);
            if (m != null) m.sendMessage(t, false);
        }
    }

    static void randomRoll(ServerPlayerEntity p, int max) {
        int r = 1 + Combat.RNG.nextInt(max);
        Text t = Text.literal(p.getName().getString() + " rolls " + r + " (1-" + max + ")").formatted(Formatting.YELLOW);
        Group g = of(p);
        if (g != null) for (UUID u : g.members) { ServerPlayerEntity m = p.getServer().getPlayerManager().getPlayer(u); if (m != null) m.sendMessage(t, false); }
        else for (ServerPlayerEntity m : p.getServerWorld().getPlayers()) if (m.squaredDistanceTo(p) < 60 * 60) m.sendMessage(t, false);
    }

    /** A system line to every online member (except {@code skip}). */
    static void tell(Group g, String msg, ServerPlayerEntity skip) {
        tell(g, Text.literal(msg).formatted(Formatting.YELLOW), skip);
    }

    static void tell(Group g, Text msg, ServerPlayerEntity skip) {
        MinecraftServer s = server();
        if (s == null) return;
        for (UUID u : g.members) {
            ServerPlayerEntity m = s.getPlayerManager().getPlayer(u);
            if (m != null && m != skip) m.sendMessage(msg, false);
        }
    }

    static MinecraftServer server;
    static MinecraftServer server() { return server; }

    static void syncAll(Group g) {
        MinecraftServer s = server();
        if (s == null) return;
        for (UUID u : g.members) { ServerPlayerEntity m = s.getPlayerManager().getPlayer(u); if (m != null) Rpg.syncSoon(m); }
    }

    // ------------------------------------------------------------------ kills

    /** Who earns a kill: the player (with their group) that tagged it, else the one who struck the blow. */
    public static ServerPlayerEntity owner(MobEntity mob, Entity attacker) {
        Tag t = TAGS.get(mob.getUuid());
        if (t != null) {
            ServerPlayerEntity p = mob.getServer().getPlayerManager().getPlayer(t.player());
            if (p != null) return p;
        }
        return attacker instanceof ServerPlayerEntity p ? p : null;
    }

    public static ServerPlayerEntity questOwner(MobEntity mob, Entity attacker) { return owner(mob, attacker); }

    /** True if someone outside your group has tagged this creature (its frame greys out). */
    public static boolean tappedByOther(ServerPlayerEntity me, Entity mob) {
        Tag t = TAGS.get(mob.getUuid());
        if (t == null || t.player().equals(me.getUuid())) return false;
        Group g = of(me);
        return g == null || !g.members.contains(t.player());
    }

    public static void untag(Entity mob) { TAGS.remove(mob.getUuid()); }

    /** The owner and every group member alive, online and within range of the kill. */
    public static List<ServerPlayerEntity> sharers(ServerPlayerEntity owner, Entity at) {
        List<ServerPlayerEntity> out = new ArrayList<>();
        out.add(owner);
        Group g = of(owner);
        if (g == null) return out;
        for (UUID u : g.members) {
            if (u.equals(owner.getUuid())) continue;
            ServerPlayerEntity m = owner.getServer().getPlayerManager().getPlayer(u);
            if (m == null || m.isDead() || m.getServerWorld() != at.getWorld() || m.squaredDistanceTo(at) > RANGE * RANGE) continue;
            out.add(m);
        }
        return out;
    }

    /** Members who would share quest credit (in range of the kill, alive, any distance limit the caller applies). */
    public static boolean sameGroup(ServerPlayerEntity a, ServerPlayerEntity b) {
        if (a == b) return true;
        Group g = of(a);
        return g != null && g.members.contains(b.getUuid());
    }

    static double bonus(int n) { return n >= 5 ? 1.4 : n == 4 ? 1.3 : n == 3 ? 1.166 : 1.0; }

    /** Each sharer's experience for a kill of a level-{@code lv} creature. */
    public static Map<ServerPlayerEntity, Integer> xp(List<ServerPlayerEntity> sharers, int lv, boolean beast) {
        Map<ServerPlayerEntity, Integer> out = new LinkedHashMap<>();
        int top = 0, sum = 0;
        for (ServerPlayerEntity m : sharers) { int l = Rpg.data(m).level; top = Math.max(top, l); sum += l; }
        int base = MobLevels.xpFor(top, lv, beast);
        Group grp = sharers.isEmpty() ? null : of(sharers.get(0));
        double b = grp != null && grp.raid ? 1.0 : bonus(sharers.size());
        for (ServerPlayerEntity m : sharers)
            out.put(m, sharers.size() == 1 ? base : (int) Math.round(base * b * Rpg.data(m).level / Math.max(1, sum)));
        return out;
    }

    /** Money from a kill, split evenly among the sharers. */
    public static void coin(List<ServerPlayerEntity> sharers, long c) {
        if (c <= 0) return;
        int n = sharers.size();
        long each = c / n, rest = c - each * n;
        for (int i = 0; i < n; i++) {
            ServerPlayerEntity m = sharers.get(i);
            long got = each + (i == 0 ? rest : 0);
            if (got <= 0) continue;
            Rpg.data(m).copper += got;
            m.sendMessage((n == 1 ? Text.literal("You loot ") : Text.literal("Your share of the loot is ")).formatted(Formatting.YELLOW).append(Money.text(got)), false);
            m.playSoundToPlayer(SoundEvents.ENTITY_ITEM_PICKUP, SoundCategory.PLAYERS, 0.6f, 1.4f);
            Rpg.dirty(m);
        }
    }

    /** An item from a kill: given by the group's loot rules. */
    public static void item(ServerPlayerEntity owner, List<ServerPlayerEntity> sharers, ItemStack s) {
        if (s.isEmpty()) return;
        ItemDef def = RpgContent.def(s);
        Group g = of(owner);
        if (g == null || sharers.size() == 1) { award(owner, s, null); return; }
        Quality q = def == null ? Quality.COMMON : def.quality();
        switch (g.loot) {
            case FFA -> award(owner, s, g);
            case ROUND_ROBIN -> award(sharers.get(Math.floorMod(g.turn++, sharers.size())), s, g);
            case GROUP -> {
                if (q.ordinal() < g.threshold.ordinal()) award(sharers.get(Math.floorMod(g.turn++, sharers.size())), s, g);
                else startRoll(owner, g, sharers, s);
            }
        }
    }

    static Text itemLink(ItemStack s) {
        ItemDef def = RpgContent.def(s);
        String n = def != null ? def.name() : s.getName().getString();
        int col = def != null ? def.quality().color & 0xFFFFFF : 0xFFFFFF;
        return Text.literal("[" + n + "]").withColor(col).append(s.getCount() > 1 ? Text.literal("x" + s.getCount()).formatted(Formatting.WHITE) : Text.empty());
    }

    static void award(ServerPlayerEntity to, ItemStack s, Group g) {
        Text link = itemLink(s);
        to.sendMessage(Text.literal("You receive loot: ").formatted(Formatting.GREEN).append(link), false);
        if (g != null) tell(g, Text.literal(to.getName().getString() + " receives loot: ").formatted(Formatting.GREEN).append(link), to);
        Rpg.give(to, s);
        Rpg.dirty(to);
    }

    // ------------------------------------------------------------------ need / greed

    static final class Roll {
        int id;
        ItemStack stack;
        Group group;
        UUID owner;
        final Map<UUID, String> choice = new LinkedHashMap<>();
        final List<UUID> eligible = new ArrayList<>();
        long expires;
    }

    static void startRoll(ServerPlayerEntity owner, Group g, List<ServerPlayerEntity> sharers, ItemStack s) {
        Roll r = new Roll();
        r.id = nextRoll++;
        r.stack = s.copy();
        r.group = g;
        r.owner = owner.getUuid();
        r.expires = owner.getServer().getTicks() + 1200;
        JsonObject j = new JsonObject();
        j.addProperty("id", r.id);
        j.addProperty("item", s.encode(owner.getRegistryManager()).toString());
        j.addProperty("t", 1200);
        for (ServerPlayerEntity m : sharers) { r.eligible.add(m.getUuid()); Net.ui(m, "roll", j); }
        ROLLS.put(r.id, r);
    }

    /** A member's Need, Greed or Pass. */
    public static void choose(ServerPlayerEntity p, String id, String what) {
        Roll r;
        try { r = ROLLS.get(Integer.parseInt(id)); } catch (NumberFormatException e) { return; }
        if (r == null || !r.eligible.contains(p.getUuid()) || r.choice.containsKey(p.getUuid())) return;
        if (!what.equals("need") && !what.equals("greed")) what = "pass";
        r.choice.put(p.getUuid(), what);
        Text link = itemLink(r.stack);
        tell(r.group, Text.literal(p.getName().getString() + (what.equals("pass") ? " passed on: " : " has selected " + cap(what) + " for: ")).formatted(Formatting.GREEN).append(link), null);
        if (r.choice.size() >= r.eligible.size()) resolve(p.getServer(), r);
    }

    static String cap(String s) { return Character.toUpperCase(s.charAt(0)) + s.substring(1); }

    static void resolve(MinecraftServer s, Roll r) {
        ROLLS.remove(r.id);
        JsonObject end = new JsonObject();
        end.addProperty("id", r.id);
        for (UUID u : r.eligible) { ServerPlayerEntity m = s.getPlayerManager().getPlayer(u); if (m != null) Net.ui(m, "roll_end", end); }
        Text link = itemLink(r.stack);
        for (String kind : new String[]{"need", "greed"}) {
            UUID best = null;
            int top = -1;
            for (var e : r.choice.entrySet()) {
                if (!e.getValue().equals(kind)) continue;
                ServerPlayerEntity m = s.getPlayerManager().getPlayer(e.getKey());
                if (m == null) continue;
                int roll = 1 + Combat.RNG.nextInt(100);
                tell(r.group, Text.literal(cap(kind) + " Roll - " + roll + " for ").formatted(Formatting.GREEN).append(link).append(Text.literal(" by " + m.getName().getString()).formatted(Formatting.GREEN)), null);
                if (roll > top) { top = roll; best = e.getKey(); }
            }
            if (best != null) {
                ServerPlayerEntity w = s.getPlayerManager().getPlayer(best);
                tell(r.group, Text.literal(w.getName().getString() + " won: ").formatted(Formatting.GREEN).append(link), null);
                w.sendMessage(Text.literal("You receive loot: ").formatted(Formatting.GREEN).append(link), false);
                Rpg.give(w, r.stack);
                Rpg.dirty(w);
                return;
            }
        }
        // everyone passed: it stays with whoever earned the kill
        tell(r.group, Text.literal("Everyone passed on: ").formatted(Formatting.GREEN).append(link), null);
        ServerPlayerEntity o = s.getPlayerManager().getPlayer(r.owner);
        if (o != null) { o.sendMessage(Text.literal("You receive loot: ").formatted(Formatting.GREEN).append(link), false); Rpg.give(o, r.stack); }
    }

    static void tick(MinecraftServer s) {
        server = s;
        long now = s.getTicks();
        if (now % 20 != 0) return;
        for (Roll r : List.copyOf(ROLLS.values()))
            if (now >= r.expires) {
                for (UUID u : r.eligible) r.choice.putIfAbsent(u, "pass");
                resolve(s, r);
            }
        INVITES.values().removeIf(i -> i.expires() < now);
        if (now % 1200 == 0) TAGS.values().removeIf(t -> now - t.time() > 24000);
    }

    /** Testing alone: a group with an offline stand-in member, and a Need / Greed roll on a green. */
    public static void test(ServerPlayerEntity p) {
        Group g = of(p);
        if (g == null) {
            g = new Group();
            g.leader = p.getUuid();
            g.members.add(p.getUuid());
            g.names.put(p.getUuid(), p.getName().getString());
            UUID ghost = UUID.nameUUIDFromBytes("party-test".getBytes());
            g.members.add(ghost);
            g.names.put(ghost, "Stand-in");
            OF.put(p.getUuid(), g);
        }
        for (ItemDef d : RpgContent.ITEMS.values())
            if (d.drop() && d.quality() == Quality.UNCOMMON) { startRoll(p, g, List.of(p), RpgContent.create(d.id(), 1)); break; }
        syncAll(g);
    }

    // ------------------------------------------------------------------ sync

    /** The party block of a member's sync: the other members' frames, the leader and the loot rule. */
    public static JsonObject json(ServerPlayerEntity me) {
        Group g = of(me);
        if (g == null) return null;
        JsonObject j = new JsonObject();
        j.addProperty("lead", me.getUuid().equals(g.leader));
        j.addProperty("loot", g.loot.name);
        j.addProperty("raid", g.raid);
        JsonArray a = new JsonArray();
        for (int idx = 0; idx < g.members.size(); idx++) {
            UUID u = g.members.get(idx);
            if (u.equals(me.getUuid()) && !g.raid) continue;
            JsonObject o = new JsonObject();
            ServerPlayerEntity m = me.getServer().getPlayerManager().getPlayer(u);
            o.addProperty("name", name(g, u));
            o.addProperty("lead", u.equals(g.leader));
            o.addProperty("g", idx / 5);
            if (u.equals(me.getUuid())) o.addProperty("me", true);
            if (m == null) { o.addProperty("on", false); a.add(o); continue; }
            RpgData d = Rpg.data(m);
            Combat.Live L = Combat.live(m);
            o.addProperty("on", true);
            o.addProperty("id", m.getServerWorld() == me.getServerWorld() ? m.getId() : -1);
            o.addProperty("lv", d.level);
            o.addProperty("cl", d.calling != null ? d.calling.id : "");
            o.addProperty("hp", Math.round(m.getHealth()));
            o.addProperty("mhp", Math.round(m.getMaxHealth()));
            o.addProperty("dead", m.isDead());
            o.addProperty("far", m.getServerWorld() != me.getServerWorld() || m.squaredDistanceTo(me) > RANGE * RANGE);
            o.addProperty("rv", Math.floor(L.resource));
            o.addProperty("rm", d.calling == null ? 0 : d.calling.resource == Calling.Resource.MANA || d.calling.resource == Calling.Resource.FAITH ? Math.round(L.stats.maxMana) : 100);
            a.add(o);
        }
        j.add("m", a);
        return j;
    }
}
