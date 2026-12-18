package dev.saintsandsins.econ;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.saintsandsins.Content;
import dev.saintsandsins.Corinthio;
import dev.saintsandsins.CorinthioState;
import dev.saintsandsins.Net;
import dev.saintsandsins.QuestService;
import dev.saintsandsins.npc.CorinthioNpcEntity;
import dev.saintsandsins.rpg.AbilityDef;
import dev.saintsandsins.rpg.Calling;
import dev.saintsandsins.rpg.Combat;
import dev.saintsandsins.rpg.Durability;
import dev.saintsandsins.rpg.ItemDef;
import dev.saintsandsins.rpg.Money;
import dev.saintsandsins.rpg.Rpg;
import dev.saintsandsins.rpg.RpgContent;
import dev.saintsandsins.rpg.RpgData;
import dev.saintsandsins.rpg.Talents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.entity.Entity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.MathHelper;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;

/**
 * The staple town services of the classic MMO: buyback and repairs at merchants, the bank, binding your hearth at an
 * inn, flight masters, calling trainers, the mailbox and the auction house. Every request is checked here (distance
 * to the right townsperson, coin, bag space) before anything changes.
 */
public final class Econ {
    private Econ() {}

    static final Random RNG = new Random();
    static final double NEAR = 10 * 10;

    public static void init() {
        ServerTickEvents.END_SERVER_TICK.register(Econ::tick);
        UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
            if (world.isClient || !(player instanceof ServerPlayerEntity p) || !Corinthio.isActive(p.getServer())) return ActionResult.PASS;
            if (!EconState.of(p.getServer()).mailboxes.contains(hit.getBlockPos().asLong())) return ActionResult.PASS;
            if (hand == net.minecraft.util.Hand.MAIN_HAND) mailOpen(p);
            return ActionResult.SUCCESS;
        });
        ServerPlayConnectionEvents.DISCONNECT.register((h, s) -> {
            Flight f = FLIGHTS.remove(h.player.getUuid());
            if (f != null) land(h.player, f);
        });
        ServerPlayConnectionEvents.JOIN.register((h, sender, s) -> s.execute(() -> {
            if (!Corinthio.isActive(s)) return;
            if (!EconState.of(s).inbox(h.player.getUuid()).isEmpty()) h.player.sendMessage(Text.literal("You have mail.").formatted(Formatting.YELLOW), false);
        }));
    }

    // ------------------------------------------------------------------ helpers

    static String role(CorinthioNpcEntity n) {
        Content.Npc def = Content.NPCS.get(n.npcId());
        return def == null ? "" : def.role();
    }

    /** The townsperson with this entity id if they are close, do this job and will deal with you. */
    static CorinthioNpcEntity staff(ServerPlayerEntity p, int entity, String... roles) {
        Entity e = p.getServerWorld().getEntityById(entity);
        if (!(e instanceof CorinthioNpcEntity n) || p.squaredDistanceTo(n) > NEAR) return null;
        if (QuestService.hostile(QuestService.data(p), n.npcId())) return null;
        String r = role(n);
        for (String x : roles) if (x.equals(r)) return n;
        return null;
    }

    public static boolean repairs(CorinthioNpcEntity n) {
        String r = role(n);
        return r.equals("armorer") || r.equals("weaponsmith");
    }

    /** An item stack as SNBT text, for the client's windows. */
    static String enc(ServerPlayerEntity p, ItemStack s) {
        return s.isEmpty() ? "" : s.encode(p.getRegistryManager()).toString();
    }

    static String name(ItemStack s) {
        ItemDef d = RpgContent.def(s);
        return (d != null ? d.name() : s.getName().getString()) + (s.getCount() > 1 ? " x" + s.getCount() : "");
    }

    static void money(ServerPlayerEntity p, RpgData d, long delta) {
        d.copper += delta;
        Rpg.dirty(p);
        Rpg.syncSoon(p);
    }

    static void ok(ServerPlayerEntity p) { p.playSoundToPlayer(SoundEvents.ENTITY_VILLAGER_YES, SoundCategory.PLAYERS, 0.5f, 1.2f); }

    static long parseLong(String s, long def) {
        try { return Long.parseLong(s.trim()); } catch (Exception e) { return def; }
    }

    // ------------------------------------------------------------------ dialogue

    /** The service buttons a townsperson's dialogue offers. */
    public static void services(ServerPlayerEntity p, CorinthioNpcEntity npc, Content.Npc def, JsonObject j) {
        if (def == null) return;
        JsonArray s = new JsonArray();
        switch (def.role()) {
            case "innkeeper" -> add(s, "Make this inn your home.", "inn_bind");
            case "banker" -> add(s, "I would like to check my deposit box.", "bank_open");
            case "auctioneer" -> add(s, "I'd like to browse the auctions.", "ah_open");
            case "flightmaster" -> {
                discover(p, npc, def);
                add(s, "Show me where I can fly.", "flight_open");
            }
            case "trainer" -> {
                Calling c = Calling.byId(def.json().has("calling") ? def.json().get("calling").getAsString() : "");
                RpgData d = Rpg.data(p);
                if (c != null && c == d.calling) add(s, "I seek more training.", "train_open");
            }
            case "profession" -> add(s, dev.saintsandsins.prof.Professions.trainLabel(def), "prof_trainer");
            case "riding" -> {
                String l = dev.saintsandsins.prof.Mounts.trainLabel(Rpg.data(p));
                if (l != null) add(s, l, "ride_train");
            }
            default -> {}
        }
        if (repairs(npc) && !RpgContent.VENDORS.containsKey(npc.npcId())) add(s, "I need repairs.", "vendor_open");
        if (!s.isEmpty()) j.add("services", s);
    }

    static void add(JsonArray a, String label, String action) {
        JsonObject o = new JsonObject();
        o.addProperty("label", label);
        o.addProperty("action", action);
        a.add(o);
    }

    // ------------------------------------------------------------------ actions

    public static void act(ServerPlayerEntity p, RpgData d, Combat.Live L, String action, String a, String b, int entity) {
        switch (action) {
            case "buyback" -> buyback(p, d, L, (int) parseLong(a, -1));
            case "repair_all" -> repairAll(p, d, L);
            case "bank_open" -> { if (staff(p, entity, "banker") != null) { OPEN.put(p.getUuid(), entity); bankSend(p, d); } }
            case "bank_dep" -> bankDeposit(p, d, (int) parseLong(a, -1));
            case "bank_wd" -> bankWithdraw(p, d, (int) parseLong(a, -1));
            case "inn_bind" -> innBind(p, d, entity);
            case "flight_open" -> flightOpen(p, d, entity);
            case "fly" -> fly(p, d, entity, a);
            case "train_open" -> trainOpen(p, d, entity);
            case "train" -> train(p, d, entity, a);
            case "mail_take" -> mailTake(p, d, parseLong(a, -1));
            case "mail_del" -> mailDelete(p, parseLong(a, -1));
            case "mail_send" -> mailSend(p, d, a, b);
            case "ah_open" -> { if (staff(p, entity, "auctioneer") != null) { OPEN.put(p.getUuid(), entity); Auctions.search(p, "", 0); } }
            case "ah_search" -> { if (ahNear(p)) Auctions.search(p, a, (int) parseLong(b, 0)); }
            case "ah_bid" -> { if (ahNear(p)) Auctions.bid(p, d, parseLong(a, -1), parseLong(b, 0), false); }
            case "ah_buyout" -> { if (ahNear(p)) Auctions.bid(p, d, parseLong(a, -1), 0, true); }
            case "ah_post" -> { if (ahNear(p)) Auctions.post(p, d, (int) parseLong(a, -1), b); }
            case "ah_cancel" -> { if (ahNear(p)) Auctions.cancel(p, d, parseLong(a, -1)); }
            default -> {}
        }
    }

    /** Which bank or auction house window a player has open (the townsperson's entity id). */
    static final Map<UUID, Integer> OPEN = new HashMap<>();

    static boolean ahNear(ServerPlayerEntity p) {
        Integer e = OPEN.get(p.getUuid());
        return e != null && staff(p, e, "auctioneer") != null;
    }

    // ------------------------------------------------------------------ merchants: buyback and repairs

    record Sold(ItemStack item, long price) {}
    static final Map<UUID, Deque<Sold>> BUYBACK = new HashMap<>();

    public static void recordSale(ServerPlayerEntity p, ItemStack s, long price) {
        Deque<Sold> q = BUYBACK.computeIfAbsent(p.getUuid(), k -> new ArrayDeque<>());
        q.addFirst(new Sold(s, price));
        while (q.size() > 12) q.removeLast();
    }

    public static void vendorExtras(ServerPlayerEntity p, CorinthioNpcEntity n, JsonObject j) {
        JsonArray bb = new JsonArray();
        int i = 0;
        for (Sold s : BUYBACK.getOrDefault(p.getUuid(), new ArrayDeque<>())) {
            JsonObject o = new JsonObject();
            o.addProperty("i", i++);
            o.addProperty("item", enc(p, s.item()));
            o.addProperty("price", s.price());
            bb.add(o);
        }
        j.add("buyback", bb);
        if (repairs(n)) {
            j.addProperty("repairs", true);
            j.addProperty("repairCost", Durability.repairAllCost(p, Rpg.data(p)));
        }
    }

    static void buyback(ServerPlayerEntity p, RpgData d, Combat.Live L, int index) {
        if (L.vendorEntity == -1 || Rpg.vendor(p, L.vendorEntity) == null) return;
        Deque<Sold> q = BUYBACK.get(p.getUuid());
        if (q == null || index < 0 || index >= q.size()) return;
        Sold s = new ArrayList<>(q).get(index);
        if (d.copper < s.price()) { Combat.err(p, "You don't have enough money."); return; }
        if (Rpg.freeBagSlot(p, -1) < 0) { Combat.err(p, "Inventory is full."); return; }
        q.remove(s);
        money(p, d, -s.price());
        Rpg.give(p, s.item());
        ok(p);
        reopenVendor(p, L);
    }

    static void repairAll(ServerPlayerEntity p, RpgData d, Combat.Live L) {
        CorinthioNpcEntity n = L.vendorEntity == -1 ? null : Rpg.vendor(p, L.vendorEntity);
        if (n == null || !repairs(n)) return;
        long c = Durability.repairAllCost(p, d);
        if (c <= 0) return;
        if (d.copper < c) { Combat.err(p, "You don't have enough money."); return; }
        money(p, d, -c);
        Durability.repairAll(p, d);
        p.playSoundToPlayer(SoundEvents.BLOCK_ANVIL_USE, SoundCategory.PLAYERS, 0.5f, 1.2f);
        p.sendMessage(Text.literal("Repaired all items for ").formatted(Formatting.YELLOW).append(Money.text(c)), false);
        reopenVendor(p, L);
    }

    static void reopenVendor(ServerPlayerEntity p, Combat.Live L) {
        dev.saintsandsins.rpg.Rpg.act(p, "vendor_open", "", "", L.vendorEntity);
    }

    // ------------------------------------------------------------------ bank

    static boolean bankNear(ServerPlayerEntity p) {
        Integer e = OPEN.get(p.getUuid());
        return e != null && staff(p, e, "banker") != null;
    }

    static void bankSend(ServerPlayerEntity p, RpgData d) {
        JsonObject j = new JsonObject();
        JsonArray a = new JsonArray();
        for (ItemStack s : d.bank) a.add(enc(p, s));
        j.add("slots", a);
        Net.ui(p, "bank", j);
    }

    static void bankDeposit(ServerPlayerEntity p, RpgData d, int slot) {
        if (!bankNear(p) || !Rpg.isBag(p, slot)) return;
        ItemStack s = dev.saintsandsins.rpg.Bags.get(p, slot);
        if (s.isEmpty()) return;
        for (int i = 0; i < RpgData.BANK && !s.isEmpty(); i++) {
            ItemStack o = d.bank[i];
            if (!o.isEmpty() && ItemStack.areItemsAndComponentsEqual(o, s) && o.getCount() < o.getMaxCount()) {
                int n = Math.min(s.getCount(), o.getMaxCount() - o.getCount());
                o.increment(n); s.decrement(n);
            }
        }
        if (!s.isEmpty()) {
            int free = -1;
            for (int i = 0; i < RpgData.BANK; i++) if (d.bank[i].isEmpty()) { free = i; break; }
            if (free < 0) { Combat.err(p, "Your bank is full."); }
            else { d.bank[free] = s.copy(); s.setCount(0); }
        }
        dev.saintsandsins.rpg.Bags.set(p, slot, s.isEmpty() ? ItemStack.EMPTY : s);
        Rpg.dirty(p);
        Rpg.syncSoon(p);
        bankSend(p, d);
    }

    static void bankWithdraw(ServerPlayerEntity p, RpgData d, int i) {
        if (!bankNear(p) || i < 0 || i >= RpgData.BANK || d.bank[i].isEmpty()) return;
        if (Rpg.freeBagSlot(p, -1) < 0) { Combat.err(p, "Inventory is full."); return; }
        ItemStack s = d.bank[i];
        d.bank[i] = ItemStack.EMPTY;
        Rpg.give(p, s);
        Rpg.dirty(p);
        Rpg.syncSoon(p);
        bankSend(p, d);
    }

    // ------------------------------------------------------------------ inns

    static void innBind(ServerPlayerEntity p, RpgData d, int entity) {
        CorinthioNpcEntity n = staff(p, entity, "innkeeper");
        if (n == null) return;
        Content.Npc def = Content.NPCS.get(n.npcId());
        String town = def != null && !def.town().isEmpty() ? def.town() : "Pilgrim's Cross";
        d.hearthName = town;
        d.hearthX = p.getBlockX(); d.hearthY = p.getBlockY(); d.hearthZ = p.getBlockZ();
        Rpg.dirty(p);
        Rpg.syncSoon(p);
        p.playSoundToPlayer(SoundEvents.BLOCK_RESPAWN_ANCHOR_SET_SPAWN, SoundCategory.PLAYERS, 0.6f, 1.2f);
        p.sendMessage(Text.literal(town + " is now your home.").formatted(Formatting.YELLOW), false);
    }

    // ------------------------------------------------------------------ flight masters

    static String nodeName(Content.Npc def) { return !def.town().isEmpty() ? def.town() : "Pilgrim's Cross"; }

    /** Talking to a flight master learns their roost (and records where it is, for everyone). */
    static void discover(ServerPlayerEntity p, CorinthioNpcEntity npc, Content.Npc def) {
        EconState es = EconState.of(p.getServer());
        int[] pos = {npc.getBlockX(), npc.getBlockY(), npc.getBlockZ()};
        int[] old = es.nodes.get(def.id());
        if (old == null || old[0] != pos[0] || old[2] != pos[2]) { es.nodes.put(def.id(), pos); es.nodeNames.put(def.id(), nodeName(def)); es.markDirty(); }
        RpgData d = Rpg.data(p);
        if (d.flights.add(def.id())) {
            Rpg.dirty(p);
            p.sendMessage(Text.literal("New flight path discovered!").formatted(Formatting.GREEN), false);
            p.playSoundToPlayer(SoundEvents.ENTITY_PLAYER_LEVELUP, SoundCategory.PLAYERS, 0.4f, 1.6f);
        }
    }

    /** The fare: 5 + 1.5 per level copper for every 1000 blocks, at least 2c (about a tenth of a kill's coin per few hundred yards, as in the classic game). */
    static long fare(RpgData d, int[] from, int[] to) {
        double dist = Math.hypot(to[0] - from[0], to[2] - from[2]);
        return Math.max(2, Math.round(dist / 1000 * (5 + 1.5 * d.level)));
    }

    static void flightOpen(ServerPlayerEntity p, RpgData d, int entity) {
        CorinthioNpcEntity n = staff(p, entity, "flightmaster");
        if (n == null) return;
        EconState es = EconState.of(p.getServer());
        int[] here = es.nodes.get(n.npcId());
        if (here == null) return;
        JsonObject j = new JsonObject();
        j.addProperty("entity", entity);
        j.addProperty("here", es.nodeNames.getOrDefault(n.npcId(), "?"));
        JsonArray a = new JsonArray();
        for (String id : d.flights) {
            int[] pos = es.nodes.get(id);
            if (pos == null || id.equals(n.npcId())) continue;
            JsonObject o = new JsonObject();
            o.addProperty("id", id);
            o.addProperty("name", es.nodeNames.getOrDefault(id, id));
            o.addProperty("cost", fare(d, here, pos));
            o.addProperty("dist", Math.round(Math.hypot(pos[0] - here[0], pos[2] - here[2])));
            a.add(o);
        }
        j.add("nodes", a);
        Net.ui(p, "flights", j);
    }

    static final class Flight {
        double x0, z0, x1, z1, len, pos;
        int y0, y1;
        double[] cruise;      // altitude every STEP blocks
        String name;
    }

    static final Map<UUID, Flight> FLIGHTS = new HashMap<>();
    static final double SPEED = 1.6, STEP = 16;

    static void fly(ServerPlayerEntity p, RpgData d, int entity, String dest) {
        CorinthioNpcEntity n = staff(p, entity, "flightmaster");
        if (n == null || FLIGHTS.containsKey(p.getUuid()) || !d.flights.contains(dest)) return;
        EconState es = EconState.of(p.getServer());
        int[] here = es.nodes.get(n.npcId()), to = es.nodes.get(dest);
        if (here == null || to == null || dest.equals(n.npcId())) return;
        long cost = fare(d, here, to);
        if (d.copper < cost) { Combat.err(p, "You don't have enough money."); return; }
        if (Combat.inCombat(p)) { Combat.err(p, "You can't do that while in combat."); return; }
        money(p, d, -cost);
        dev.saintsandsins.prof.Mounts.dismount(p);
        Flight f = new Flight();
        f.x0 = p.getX(); f.z0 = p.getZ(); f.y0 = p.getBlockY();
        // land beside the flight master, not on top of them
        f.x1 = to[0] + 2.5; f.z1 = to[2] + 0.5; f.y1 = to[1];
        f.len = Math.hypot(f.x1 - f.x0, f.z1 - f.z0);
        f.name = es.nodeNames.getOrDefault(dest, dest);
        int n2 = (int) Math.ceil(f.len / STEP) + 1;
        double[] ground = new double[n2];
        var cw = dev.saintsandsins.world.CorinthioWorld.get();
        for (int i = 0; i < n2; i++) {
            double t = Math.min(1, i * STEP / Math.max(1, f.len));
            int gx = (int) Math.floor(MathHelper.lerp(t, f.x0, f.x1)), gz = (int) Math.floor(MathHelper.lerp(t, f.z0, f.z1));
            ground[i] = cw != null ? cw.surfaceY(gx, gz) : p.getServerWorld().getTopY();
        }
        f.cruise = new double[n2];
        for (int i = 0; i < n2; i++) {
            double m = 0;
            for (int k = Math.max(0, i - 4); k <= Math.min(n2 - 1, i + 4); k++) m = Math.max(m, ground[k]);
            f.cruise[i] = m + 30;
        }
        FLIGHTS.put(p.getUuid(), f);
        var ab = p.getAbilities();
        ab.allowFlying = true; ab.flying = true;
        p.sendAbilitiesUpdate();
        p.setInvulnerable(true);
        p.playSoundToPlayer(SoundEvents.ENTITY_PARROT_FLY, SoundCategory.PLAYERS, 1f, 0.6f);
        p.sendMessage(Text.literal("Flying to " + f.name + "...").formatted(Formatting.YELLOW), true);
    }

    static double altitude(Flight f, double s) {
        double c = f.cruise[Math.min(f.cruise.length - 1, (int) (s / STEP))];
        double c2 = f.cruise[Math.min(f.cruise.length - 1, (int) (s / STEP) + 1)];
        double cr = MathHelper.lerp((s % STEP) / STEP, c, c2);
        double up = MathHelper.clamp(s / 60, 0, 1), down = MathHelper.clamp((f.len - s) / 80, 0, 1);
        double y = MathHelper.lerp(smooth(up), f.y0 + 1, cr);
        return Math.min(y, MathHelper.lerp(smooth(down), f.y1 + 1, cr));
    }

    static double smooth(double t) { return t * t * (3 - 2 * t); }

    static void tickFlights(MinecraftServer s) {
        for (Iterator<Map.Entry<UUID, Flight>> it = FLIGHTS.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            ServerPlayerEntity p = s.getPlayerManager().getPlayer(e.getKey());
            Flight f = e.getValue();
            if (p == null) { it.remove(); continue; }
            f.pos = Math.min(f.len, f.pos + SPEED);
            double t = f.len <= 0 ? 1 : f.pos / f.len;
            double x = MathHelper.lerp(t, f.x0, f.x1), z = MathHelper.lerp(t, f.z0, f.z1), y = altitude(f, f.pos);
            float yaw = (float) Math.toDegrees(Math.atan2(-(f.x1 - f.x0), f.z1 - f.z0));
            p.networkHandler.requestTeleport(x, y, z, yaw, 10f);
            p.fallDistance = 0;
            if (f.pos >= f.len) { it.remove(); land(p, f); }
        }
    }

    static void land(ServerPlayerEntity p, Flight f) {
        p.networkHandler.requestTeleport(f.x1, f.y1 + 0.1, f.z1, p.getYaw(), 0f);
        var ab = p.getAbilities();
        boolean creative = p.isCreative() || p.isSpectator();
        ab.flying = creative && ab.flying;
        ab.allowFlying = creative;
        p.sendAbilitiesUpdate();
        p.setInvulnerable(false);
        p.fallDistance = 0;
    }

    public static boolean flying(ServerPlayerEntity p) { return FLIGHTS.containsKey(p.getUuid()); }

    // ------------------------------------------------------------------ trainers

    static Calling trainerCalling(CorinthioNpcEntity n) {
        Content.Npc def = Content.NPCS.get(n.npcId());
        return def == null || !def.json().has("calling") ? null : Calling.byId(def.json().get("calling").getAsString());
    }

    static void trainOpen(ServerPlayerEntity p, RpgData d, int entity) {
        CorinthioNpcEntity n = staff(p, entity, "trainer");
        if (n == null || d.calling == null || trainerCalling(n) != d.calling) return;
        JsonObject j = new JsonObject();
        j.addProperty("entity", entity);
        j.addProperty("name", n.npcName());
        JsonArray a = new JsonArray();
        List<AbilityDef> list = new ArrayList<>();
        for (AbilityDef ab : RpgContent.ABILITIES.values())
            if (ab.knownBy(d.calling) && !ab.json().has("talent")) list.add(ab);
        for (AbilityDef ab : list) {
            int have = ab.level() <= 1 ? Math.max(1, d.trained.getOrDefault(ab.id(), 1)) : d.trained.getOrDefault(ab.id(), 0);
            int max = ab.rank(RpgData.MAX_LEVEL);
            if (have >= max) continue;
            int next = have + 1;
            JsonObject o = new JsonObject();
            o.addProperty("id", ab.id());
            o.addProperty("rank", next);
            o.addProperty("level", ab.rankLevel(next));
            o.addProperty("cost", Talents.trainCost(ab, next));
            a.add(o);
        }
        List<com.google.gson.JsonElement> sorted = new ArrayList<>();
        a.forEach(sorted::add);
        sorted.sort(Comparator.comparingInt(x -> x.getAsJsonObject().get("level").getAsInt()));
        JsonArray out = new JsonArray();
        sorted.forEach(out::add);
        j.add("spells", out);
        Net.ui(p, "trainer", j);
    }

    static void train(ServerPlayerEntity p, RpgData d, int entity, String id) {
        CorinthioNpcEntity n = staff(p, entity, "trainer");
        AbilityDef ab = RpgContent.ABILITIES.get(id);
        if (n == null || ab == null || d.calling == null || trainerCalling(n) != d.calling || !ab.knownBy(d.calling) || ab.json().has("talent")) return;
        int have = ab.level() <= 1 ? Math.max(1, d.trained.getOrDefault(id, 1)) : d.trained.getOrDefault(id, 0);
        int next = have + 1;
        if (next > ab.rank(RpgData.MAX_LEVEL)) return;
        if (ab.rankLevel(next) > d.level) { Combat.err(p, "You are not experienced enough."); return; }
        long cost = Talents.trainCost(ab, next);
        if (d.copper < cost) { Combat.err(p, "You don't have enough money."); return; }
        money(p, d, -cost);
        d.trained.put(id, next);
        p.playSoundToPlayer(SoundEvents.ENTITY_PLAYER_LEVELUP, SoundCategory.PLAYERS, 0.5f, 1.4f);
        if (next == 1) {
            p.sendMessage(Text.literal("You have learned a new ability: ").formatted(Formatting.YELLOW)
                    .append(Text.literal("[" + ab.name() + "]").formatted(Formatting.GOLD)), false);
            Rpg.placeOnBar(d, "a:" + id);
        } else {
            p.sendMessage(Text.literal("You have learned ").formatted(Formatting.YELLOW)
                    .append(Text.literal("[" + ab.name() + "]").formatted(Formatting.GOLD)).append(Text.literal(" (Rank " + next + ").").formatted(Formatting.YELLOW)), false);
        }
        Rpg.dirty(p);
        Rpg.syncSoon(p);
        trainOpen(p, d, entity);
    }

    // ------------------------------------------------------------------ mail

    public static final long POSTAGE = 5;

    static boolean mailNear(ServerPlayerEntity p) {
        EconState es = EconState.of(p.getServer());
        for (long l : es.mailboxes) {
            var bp = net.minecraft.util.math.BlockPos.fromLong(l);
            if (p.squaredDistanceTo(bp.getX() + .5, bp.getY() + .5, bp.getZ() + .5) < 8 * 8) return true;
        }
        return false;
    }

    static void mailOpen(ServerPlayerEntity p) {
        EconState es = EconState.of(p.getServer());
        List<EconState.Letter> box = es.inbox(p.getUuid());
        long now = System.currentTimeMillis();
        JsonObject j = new JsonObject();
        JsonArray a = new JsonArray();
        for (int i = box.size() - 1; i >= 0; i--) {
            EconState.Letter m = box.get(i);
            JsonObject o = new JsonObject();
            o.addProperty("id", m.id);
            o.addProperty("from", m.from);
            o.addProperty("subject", m.subject);
            o.addProperty("body", m.body);
            o.addProperty("item", enc(p, m.item));
            o.addProperty("copper", m.copper);
            o.addProperty("days", Math.max(0, 30 - (now - m.sent) / 86_400_000L));
            a.add(o);
        }
        j.add("letters", a);
        j.addProperty("postage", POSTAGE);
        Net.ui(p, "mail", j);
    }

    static void mailTake(ServerPlayerEntity p, RpgData d, long id) {
        if (!mailNear(p)) return;
        EconState es = EconState.of(p.getServer());
        for (EconState.Letter m : es.inbox(p.getUuid())) {
            if (m.id != id) continue;
            if (!m.item.isEmpty()) {
                if (Rpg.freeBagSlot(p, -1) < 0) { Combat.err(p, "Inventory is full."); return; }
                Rpg.give(p, m.item);
                m.item = ItemStack.EMPTY;
            }
            if (m.copper > 0) { p.sendMessage(Text.literal("You take ").formatted(Formatting.YELLOW).append(Money.text(m.copper)), false); money(p, d, m.copper); m.copper = 0; }
            es.markDirty();
            Rpg.syncSoon(p);
            break;
        }
        mailOpen(p);
    }

    static void mailDelete(ServerPlayerEntity p, long id) {
        if (!mailNear(p)) return;
        EconState es = EconState.of(p.getServer());
        es.inbox(p.getUuid()).removeIf(m -> m.id == id && m.item.isEmpty() && m.copper == 0);
        es.markDirty();
        mailOpen(p);
    }

    /** {@code b} = subject \u001f body \u001f bag slot (-1 none) \u001f copper. */
    static void mailSend(ServerPlayerEntity p, RpgData d, String to, String b) {
        if (!mailNear(p)) return;
        String[] f = b.split("\u001f", -1);
        if (f.length < 4) return;
        MinecraftServer s = p.getServer();
        Optional<UUID> target = findPlayer(s, to.trim());
        if (target.isEmpty()) { Combat.err(p, "Cannot find player \"" + to + "\"."); return; }
        if (target.get().equals(p.getUuid())) { Combat.err(p, "You cannot send mail to yourself."); return; }
        int slot = (int) parseLong(f[2], -1);
        long copper = Math.max(0, parseLong(f[3], 0));
        ItemStack item = ItemStack.EMPTY;
        if (slot >= 0) {
            if (!Rpg.isBag(p, slot) || dev.saintsandsins.rpg.Bags.get(p, slot).isEmpty()) return;
            item = dev.saintsandsins.rpg.Bags.get(p, slot);
            if (RpgContent.soulbound(item)) { Combat.err(p, "You can't mail soulbound items."); return; }
            ItemDef def = RpgContent.def(item);
            if (def != null && def.json().has("quest") && def.json().get("quest").getAsBoolean()) { Combat.err(p, "You can't mail quest items."); return; }
        }
        if (d.copper < copper + POSTAGE) { Combat.err(p, "You don't have enough money."); return; }
        money(p, d, -(copper + POSTAGE));
        if (!item.isEmpty()) dev.saintsandsins.rpg.Bags.set(p, slot, ItemStack.EMPTY);
        EconState.Letter m = new EconState.Letter();
        m.from = p.getName().getString();
        m.subject = f[0].isBlank() ? (item.isEmpty() ? "(no subject)" : name(item)) : f[0].substring(0, Math.min(64, f[0].length()));
        m.body = f[1].substring(0, Math.min(500, f[1].length()));
        m.item = item;
        m.copper = copper;
        EconState.of(s).send(target.get(), m);
        notifyMail(s, target.get());
        p.sendMessage(Text.literal("Mail sent.").formatted(Formatting.YELLOW), false);
        mailOpen(p);
    }

    static Optional<UUID> findPlayer(MinecraftServer s, String name) {
        ServerPlayerEntity on = s.getPlayerManager().getPlayer(name);
        if (on != null) return Optional.of(on.getUuid());
        var uc = s.getUserCache();
        if (uc == null) return Optional.empty();
        return uc.findByName(name).map(g -> g.getId()).filter(id -> CorinthioState.of(s).players.containsKey(id));
    }

    static void notifyMail(MinecraftServer s, UUID who) {
        ServerPlayerEntity r = s.getPlayerManager().getPlayer(who);
        if (r != null) {
            r.sendMessage(Text.literal("You have new mail.").formatted(Formatting.YELLOW), false);
            r.playSoundToPlayer(SoundEvents.BLOCK_NOTE_BLOCK_BELL.value(), SoundCategory.PLAYERS, 0.5f, 1.5f);
        }
    }

    /** Game mail (auction results and the like). */
    static void post(MinecraftServer s, UUID to, String from, String subject, ItemStack item, long copper) {
        EconState.Letter m = new EconState.Letter();
        m.from = from; m.subject = subject; m.item = item; m.copper = copper;
        EconState.of(s).send(to, m);
        notifyMail(s, to);
    }

    /** Something that didn't fit in your bags goes to your mailbox instead of the ground. */
    public static void postmaster(ServerPlayerEntity p, ItemStack item, String subject) {
        post(p.getServer(), p.getUuid(), "The Postmaster", subject, item, 0);
    }

    // ------------------------------------------------------------------ tick

    static void tick(MinecraftServer s) {
        if (!Corinthio.isActive(s)) return;
        tickFlights(s);
        long t = s.getTicks();
        if (t % 100 == 0) Auctions.tick(s);
        if (t % 40 == 0) Towns.tick(s);
    }

}
