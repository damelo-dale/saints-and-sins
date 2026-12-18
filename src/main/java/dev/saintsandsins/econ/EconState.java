package dev.saintsandsins.econ;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.PersistentState;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** The world's shared economy: the auction house, everyone's mail, and which town buildings have been fitted out. */
public final class EconState extends PersistentState {

    public static final class Auction {
        public long id;
        public UUID seller;            // null = a trader the game runs (single-player stock)
        public String sellerName = "";
        public ItemStack item = ItemStack.EMPTY;
        public long bid, minBid, buyout;
        public UUID bidder;
        public long expires;           // epoch ms
        public long deposit;           // refunded when it sells

        NbtCompound write(RegistryWrapper.WrapperLookup l) {
            NbtCompound n = new NbtCompound();
            n.putLong("id", id);
            if (seller != null) n.putUuid("seller", seller);
            n.putString("sellerName", sellerName);
            n.put("item", item.encode(l));
            n.putLong("bid", bid); n.putLong("minBid", minBid); n.putLong("buyout", buyout);
            if (bidder != null) n.putUuid("bidder", bidder);
            n.putLong("expires", expires);
            n.putLong("deposit", deposit);
            return n;
        }

        static Auction read(NbtCompound n, RegistryWrapper.WrapperLookup l) {
            Auction a = new Auction();
            a.id = n.getLong("id");
            if (n.containsUuid("seller")) a.seller = n.getUuid("seller");
            a.sellerName = n.getString("sellerName");
            a.item = ItemStack.fromNbt(l, n.get("item")).orElse(ItemStack.EMPTY);
            a.bid = n.getLong("bid"); a.minBid = n.getLong("minBid"); a.buyout = n.getLong("buyout");
            if (n.containsUuid("bidder")) a.bidder = n.getUuid("bidder");
            a.expires = n.getLong("expires");
            a.deposit = n.getLong("deposit");
            return a;
        }
    }

    public static final class Letter {
        public long id;
        public String from = "", subject = "", body = "";
        public ItemStack item = ItemStack.EMPTY;
        public long copper;
        public long sent;              // epoch ms; letters keep 30 days

        NbtCompound write(RegistryWrapper.WrapperLookup l) {
            NbtCompound n = new NbtCompound();
            n.putLong("id", id); n.putString("from", from); n.putString("subject", subject); n.putString("body", body);
            if (!item.isEmpty()) n.put("item", item.encode(l));
            n.putLong("copper", copper); n.putLong("sent", sent);
            return n;
        }

        static Letter read(NbtCompound n, RegistryWrapper.WrapperLookup l) {
            Letter m = new Letter();
            m.id = n.getLong("id"); m.from = n.getString("from"); m.subject = n.getString("subject"); m.body = n.getString("body");
            if (n.contains("item")) m.item = ItemStack.fromNbt(l, n.get("item")).orElse(ItemStack.EMPTY);
            m.copper = n.getLong("copper"); m.sent = n.getLong("sent");
            return m;
        }
    }

    public final List<Auction> auctions = new ArrayList<>();
    public final Map<UUID, List<Letter>> mail = new HashMap<>();
    public long nextId = 1;
    /** Fitted-out service buildings ("town/role"), and mailbox block positions (packed longs). */
    public final Set<String> fitted = new HashSet<>();
    public final Set<Long> mailboxes = new HashSet<>();
    /** Town staff (npc ids) who already have a shop or stall. */
    public final Set<String> placed = new HashSet<>();
    /** When the game's own traders last restocked the auction house (epoch ms). */
    public long traderStock;
    public int townsVersion;
    /** Flight points: flight master id → x, y, z where you land, and the name shown. */
    public final Map<String, int[]> nodes = new HashMap<>();
    public final Map<String, String> nodeNames = new HashMap<>();

    public List<Letter> inbox(UUID who) { return mail.computeIfAbsent(who, k -> new ArrayList<>()); }

    public void send(UUID to, Letter m) {
        m.id = nextId++;
        if (m.sent == 0) m.sent = System.currentTimeMillis();
        inbox(to).add(m);
        markDirty();
    }

    @Override
    public NbtCompound writeNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup l) {
        NbtList al = new NbtList();
        for (Auction a : auctions) al.add(a.write(l));
        nbt.put("auctions", al);
        NbtCompound ml = new NbtCompound();
        mail.forEach((k, v) -> { NbtList x = new NbtList(); for (Letter m : v) x.add(m.write(l)); ml.put(k.toString(), x); });
        nbt.put("mail", ml);
        nbt.putLong("nextId", nextId);
        NbtList f = new NbtList();
        for (String s : fitted) f.add(net.minecraft.nbt.NbtString.of(s));
        nbt.put("fitted", f);
        NbtList pl = new NbtList();
        for (String x : placed) pl.add(net.minecraft.nbt.NbtString.of(x));
        nbt.put("placed", pl);
        nbt.putLongArray("mailboxes", mailboxes.stream().mapToLong(Long::longValue).toArray());
        nbt.putLong("traderStock", traderStock);
        nbt.putInt("townsVersion", townsVersion);
        NbtCompound nd = new NbtCompound();
        nodes.forEach((k, v) -> { NbtCompound c = new NbtCompound(); c.putIntArray("p", v); c.putString("n", nodeNames.getOrDefault(k, k)); nd.put(k, c); });
        nbt.put("nodes", nd);
        return nbt;
    }

    static EconState read(NbtCompound nbt, RegistryWrapper.WrapperLookup l) {
        EconState s = new EconState();
        NbtList al = nbt.getList("auctions", NbtElement.COMPOUND_TYPE);
        for (int i = 0; i < al.size(); i++) { Auction a = Auction.read(al.getCompound(i), l); if (!a.item.isEmpty()) s.auctions.add(a); }
        NbtCompound ml = nbt.getCompound("mail");
        for (String k : ml.getKeys()) {
            try {
                List<Letter> list = new ArrayList<>();
                NbtList x = ml.getList(k, NbtElement.COMPOUND_TYPE);
                for (int i = 0; i < x.size(); i++) list.add(Letter.read(x.getCompound(i), l));
                s.mail.put(UUID.fromString(k), list);
            } catch (IllegalArgumentException ignored) {}
        }
        s.nextId = Math.max(1, nbt.getLong("nextId"));
        NbtList f = nbt.getList("fitted", NbtElement.STRING_TYPE);
        for (int i = 0; i < f.size(); i++) s.fitted.add(f.getString(i));
        NbtList pl = nbt.getList("placed", NbtElement.STRING_TYPE);
        for (int i = 0; i < pl.size(); i++) s.placed.add(pl.getString(i));
        for (long v : nbt.getLongArray("mailboxes")) s.mailboxes.add(v);
        s.traderStock = nbt.getLong("traderStock");
        s.townsVersion = nbt.getInt("townsVersion");
        NbtCompound nd = nbt.getCompound("nodes");
        for (String k : nd.getKeys()) { NbtCompound c = nd.getCompound(k); s.nodes.put(k, c.getIntArray("p")); s.nodeNames.put(k, c.getString("n")); }
        return s;
    }

    private static final Type<EconState> TYPE = new Type<>(EconState::new, EconState::read, null);

    public static EconState of(MinecraftServer server) {
        return server.getOverworld().getPersistentStateManager().getOrCreate(TYPE, "saintsandsins_econ");
    }
}
