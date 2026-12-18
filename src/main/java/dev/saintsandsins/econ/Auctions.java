package dev.saintsandsins.econ;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.saintsandsins.Net;
import dev.saintsandsins.rpg.Combat;
import dev.saintsandsins.rpg.ItemDef;
import dev.saintsandsins.rpg.Money;
import dev.saintsandsins.rpg.Quality;
import dev.saintsandsins.rpg.Rpg;
import dev.saintsandsins.rpg.RpgContent;
import dev.saintsandsins.rpg.RpgData;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;

/**
 * One auction house shared by every auctioneer (the classic neutral-house rules: a deposit to list, a 5% cut of the
 * sale, bids raise by at least 5%, outbid coin and unsold goods come back by mail). In a world with few players the
 * house would sit empty, so travelling traders the game runs keep a few dozen lots on it (not part of the classic
 * game).
 */
final class Auctions {
    private Auctions() {}

    static final int PAGE = 8;
    static final double CUT = 0.05;
    static final String HOUSE = "Auction House";

    static long minBid(EconState.Auction a) {
        return a.bidder == null ? a.minBid : a.bid + Math.max(1, (long) Math.ceil(a.bid * 0.05));
    }

    static String timeLeft(long ms) {
        return ms < 30 * 60_000L ? "Short" : ms < 2 * 3_600_000L ? "Medium" : ms < 12 * 3_600_000L ? "Long" : "Very Long";
    }

    /** {@code query}: text in the name, "@mine" your lots, "@bids" lots you lead. */
    static void search(ServerPlayerEntity p, String query, int page) {
        EconState es = EconState.of(p.getServer());
        String q = query.trim().toLowerCase(Locale.ROOT);
        List<EconState.Auction> hits = new ArrayList<>();
        for (EconState.Auction a : es.auctions) {
            if (q.equals("@mine")) { if (p.getUuid().equals(a.seller)) hits.add(a); }
            else if (q.equals("@bids")) { if (p.getUuid().equals(a.bidder)) hits.add(a); }
            else if (q.isEmpty() || Econ.name(a.item).toLowerCase(Locale.ROOT).contains(q)) hits.add(a);
        }
        hits.sort(Comparator.comparing((EconState.Auction a) -> Econ.name(a.item)).thenComparingLong(a -> a.buyout > 0 ? a.buyout : Long.MAX_VALUE));
        int pages = Math.max(1, (hits.size() + PAGE - 1) / PAGE);
        page = Math.max(0, Math.min(pages - 1, page));
        long now = System.currentTimeMillis();
        JsonObject j = new JsonObject();
        j.addProperty("query", query);
        j.addProperty("page", page);
        j.addProperty("pages", pages);
        j.addProperty("total", hits.size());
        JsonArray arr = new JsonArray();
        for (int i = page * PAGE; i < Math.min(hits.size(), (page + 1) * PAGE); i++) {
            EconState.Auction a = hits.get(i);
            JsonObject o = new JsonObject();
            o.addProperty("id", a.id);
            o.addProperty("item", Econ.enc(p, a.item));
            o.addProperty("seller", a.sellerName);
            o.addProperty("bid", a.bidder == null ? a.minBid : a.bid);
            o.addProperty("next", minBid(a));
            o.addProperty("buyout", a.buyout);
            o.addProperty("time", timeLeft(a.expires - now));
            o.addProperty("mine", p.getUuid().equals(a.seller));
            o.addProperty("lead", p.getUuid().equals(a.bidder));
            arr.add(o);
        }
        j.add("lots", arr);
        Net.ui(p, "auction", j);
    }

    static EconState.Auction find(EconState es, long id) {
        for (EconState.Auction a : es.auctions) if (a.id == id) return a;
        return null;
    }

    static void bid(ServerPlayerEntity p, RpgData d, long id, long amount, boolean buyout) {
        MinecraftServer s = p.getServer();
        EconState es = EconState.of(s);
        EconState.Auction a = find(es, id);
        if (a == null) { Combat.err(p, "That auction has ended."); return; }
        if (p.getUuid().equals(a.seller)) { Combat.err(p, "You cannot bid on your own auction."); return; }
        if (buyout) {
            if (a.buyout <= 0) return;
            amount = a.buyout;
        } else {
            if (p.getUuid().equals(a.bidder)) { Combat.err(p, "You are already the highest bidder."); return; }
            if (amount < minBid(a)) { Combat.err(p, "Your bid must be at least " + Money.plain(minBid(a)) + "."); return; }
            if (a.buyout > 0 && amount >= a.buyout) { amount = a.buyout; buyout = true; }
        }
        // what you already have on it as the leader comes back to you first
        long owed = amount - (p.getUuid().equals(a.bidder) ? a.bid : 0);
        if (d.copper < owed) { Combat.err(p, "You don't have enough money."); return; }
        Econ.money(p, d, -owed);
        refundBidder(s, a, p);
        a.bid = amount;
        a.bidder = p.getUuid();
        if (buyout) {
            es.auctions.remove(a);
            settle(s, a, p.getName().getString());
            p.sendMessage(Text.literal("You won an auction for " + Econ.name(a.item) + ". It is in your mailbox.").formatted(Formatting.YELLOW), false);
        } else {
            p.sendMessage(Text.literal("Bid accepted.").formatted(Formatting.YELLOW), false);
        }
        es.markDirty();
        search(p, "", 0);
    }

    /** The old leader gets their coin back by mail (not the one bidding now, who is just raising their own bid). */
    static void refundBidder(MinecraftServer s, EconState.Auction a, ServerPlayerEntity now) {
        if (a.bidder == null || a.bidder.equals(now.getUuid())) return;
        Econ.post(s, a.bidder, HOUSE, "Outbid on " + Econ.name(a.item), ItemStack.EMPTY, a.bid);
    }

    /** Sold: the item to the winner, the price less the cut (and the deposit back) to the seller. */
    static void settle(MinecraftServer s, EconState.Auction a, String winner) {
        Econ.post(s, a.bidder, HOUSE, "Auction won: " + Econ.name(a.item), a.item, 0);
        if (a.seller != null) {
            long pay = a.bid - Math.round(a.bid * CUT) + a.deposit;
            Econ.post(s, a.seller, HOUSE, "Auction successful: " + Econ.name(a.item) + " (to " + winner + ")", ItemStack.EMPTY, pay);
        }
    }

    /** The listing deposit: 15% of the vendor price per 12 hours, at least 1c; refunded if the lot sells. */
    static long deposit(ItemStack item, int hours) {
        ItemDef def = RpgContent.def(item);
        long vendor = def == null ? 1 : (long) def.sell() * item.getCount();
        return Math.max(1, Math.round(vendor * 0.15 * hours / 12.0));
    }

    /** {@code spec} = "bid;buyout;hours". */
    static void post(ServerPlayerEntity p, RpgData d, int slot, String spec) {
        if (!Rpg.isBag(p, slot)) return;
        ItemStack s = dev.saintsandsins.rpg.Bags.get(p, slot);
        if (s.isEmpty()) return;
        if (RpgContent.soulbound(s)) { Combat.err(p, "You can't auction soulbound items."); return; }
        ItemDef def = RpgContent.def(s);
        if (def != null && def.json().has("quest") && def.json().get("quest").getAsBoolean()) { Combat.err(p, "You can't auction quest items."); return; }
        String[] f = spec.split(";");
        if (f.length < 3) return;
        long bid = Econ.parseLong(f[0], 0), buyout = Econ.parseLong(f[1], 0);
        int hours = (int) Econ.parseLong(f[2], 12);
        if (hours != 12 && hours != 24 && hours != 48) hours = 12;
        if (bid < 1) { Combat.err(p, "Enter a starting bid."); return; }
        if (buyout > 0 && buyout < bid) { Combat.err(p, "The buyout must be at least the starting bid."); return; }
        long dep = deposit(s, hours);
        if (d.copper < dep) { Combat.err(p, "You don't have enough money for the deposit."); return; }
        Econ.money(p, d, -dep);
        EconState es = EconState.of(p.getServer());
        EconState.Auction a = new EconState.Auction();
        a.id = es.nextId++;
        a.seller = p.getUuid();
        a.sellerName = p.getName().getString();
        a.item = s.copy();
        a.minBid = bid;
        a.buyout = buyout;
        a.deposit = dep;
        a.expires = System.currentTimeMillis() + hours * 3_600_000L;
        es.auctions.add(a);
        es.markDirty();
        dev.saintsandsins.rpg.Bags.set(p, slot, ItemStack.EMPTY);
        Rpg.syncSoon(p);
        p.sendMessage(Text.literal("Auction created. Deposit: ").formatted(Formatting.YELLOW).append(Money.text(dep)), false);
        search(p, "@mine", 0);
    }

    static void cancel(ServerPlayerEntity p, RpgData d, long id) {
        MinecraftServer s = p.getServer();
        EconState es = EconState.of(s);
        EconState.Auction a = find(es, id);
        if (a == null || !p.getUuid().equals(a.seller)) return;
        if (a.bidder != null) {
            long fee = Math.max(1, Math.round(a.bid * CUT));
            if (d.copper < fee) { Combat.err(p, "You need " + Money.plain(fee) + " to cancel an auction with bids."); return; }
            Econ.money(p, d, -fee);
            Econ.post(s, a.bidder, HOUSE, "Auction cancelled: " + Econ.name(a.item), ItemStack.EMPTY, a.bid);
        }
        es.auctions.remove(a);
        Econ.post(s, a.seller, HOUSE, "Auction cancelled: " + Econ.name(a.item), a.item, 0);
        es.markDirty();
        search(p, "@mine", 0);
    }

    static void tick(MinecraftServer s) {
        EconState es = EconState.of(s);
        long now = System.currentTimeMillis();
        boolean changed = false;
        for (Iterator<EconState.Auction> it = es.auctions.iterator(); it.hasNext(); ) {
            EconState.Auction a = it.next();
            if (a.expires > now) continue;
            it.remove();
            changed = true;
            if (a.bidder != null) settle(s, a, "?");
            else if (a.seller != null) Econ.post(s, a.seller, HOUSE, "Auction expired: " + Econ.name(a.item), a.item, 0);
        }
        if (now - es.traderStock > 30 * 60_000L) { restock(es, now); changed = true; }
        if (changed) es.markDirty();
    }

    static final String[] TRADERS = {"Hezekiah Pell", "Widow Ransome", "Abner Coldiron", "Tilda Fenwick", "Josiah Blackmer", "Orrin Cade"};

    /** Keeps about 36 trader lots: green and blue gear and consumable stacks, priced 3 to 8 times what a merchant pays. */
    static void restock(EconState es, long now) {
        es.traderStock = now;
        long have = es.auctions.stream().filter(a -> a.seller == null).count();
        List<ItemDef> gear = new ArrayList<>(), goods = new ArrayList<>();
        for (ItemDef d : RpgContent.ITEMS.values()) {
            if (!d.drop() || d.json().has("quest")) continue;
            if (d.equippable() && (d.quality() == Quality.UNCOMMON || d.quality() == Quality.RARE) && !d.bind().equals("pickup")) gear.add(d);
            else if (!d.equippable() && d.stack() > 1 && d.buy() > 0) goods.add(d);
        }
        if (gear.isEmpty() && goods.isEmpty()) return;
        for (long i = have; i < 36; i++) {
            boolean g = !gear.isEmpty() && (goods.isEmpty() || Econ.RNG.nextDouble() < 0.75);
            ItemDef d = g ? gear.get(Econ.RNG.nextInt(gear.size())) : goods.get(Econ.RNG.nextInt(goods.size()));
            int count = g ? 1 : 5 * (1 + Econ.RNG.nextInt(4));
            ItemStack st = RpgContent.create(d.id(), count);
            if (st.isEmpty()) continue;
            st.setCount(Math.min(count, st.getMaxCount()));
            long unit = g ? Math.max(1, d.sell()) * (3 + Econ.RNG.nextInt(6)) : Math.max(1, Math.round(d.buy() * (0.8 + Econ.RNG.nextDouble() * 0.7)));
            long buyout = unit * st.getCount();
            EconState.Auction a = new EconState.Auction();
            a.id = es.nextId++;
            a.sellerName = TRADERS[Econ.RNG.nextInt(TRADERS.length)];
            a.item = st;
            a.buyout = buyout;
            a.minBid = Math.max(1, Math.round(buyout * 0.7));
            a.expires = now + (12 + Econ.RNG.nextInt(37)) * 3_600_000L;
            es.auctions.add(a);
        }
    }
}
