package dev.saintsandsins.rpg;

import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.ContainerComponent;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.collection.DefaultedList;

import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Function;

/**
 * Classic-MMO bags. Every character has a 16-slot backpack and four bag slots. A bag is an item ("bag_slots": n) put
 * into a bag slot, and it holds n more items. A bag can only be moved while it is empty.
 * <p>
 * Bag positions are numbered {@code bag × 32 + index}: the backpack is bag 0 (0..15), the bags 1..4 (32.., 64.., ...).
 * The backpack is vanilla inventory slots 9..24, the four equipped bags sit in slots 32..35, and what each bag holds
 * is stored in that bag item (its container component), so it saves and reaches the client with the inventory.
 * Slot 0 is the main hand; the other vanilla slots stay empty (stray items are swept into the bags).
 * <p>
 * On the server {@link #get} gives the live stack: change it in place as usual and it is written back into the bag
 * by {@link #flush}, which runs every tick and after every action.
 */
public final class Bags {
    private Bags() {}

    public static final int BACKPACK = 16, SLOTS = 4, STRIDE = 32, FIRST = 9, BAG_BASE = 31;

    /** The client's item definitions (the server's come from RpgContent). */
    public static Function<ItemStack, ItemDef> clientDefs = s -> null;

    static ItemDef def(ItemStack s) {
        ItemDef d = RpgContent.def(s);
        return d != null ? d : clientDefs.apply(s);
    }

    /** How many items a bag item holds, or 0 if it is not a bag. */
    public static int bagSlots(ItemStack s) {
        ItemDef d = def(s);
        return d != null && d.json().has("bag_slots") ? d.json().get("bag_slots").getAsInt() : 0;
    }

    public static boolean isBagItem(ItemStack s) { return !s.isEmpty() && bagSlots(s) > 0; }

    /** The bag in bag slot b (1..4), or empty. */
    public static ItemStack bag(PlayerEntity p, int b) {
        if (b < 1 || b > SLOTS) return ItemStack.EMPTY;
        ItemStack s = p.getInventory().main.get(BAG_BASE + b);
        return isBagItem(s) ? s : ItemStack.EMPTY;
    }

    public static int size(PlayerEntity p, int b) { return b == 0 ? BACKPACK : bagSlots(bag(p, b)); }

    public static boolean valid(PlayerEntity p, int v) { return v >= 0 && v % STRIDE < size(p, v / STRIDE); }

    /** Every usable bag position, backpack first. */
    public static int[] order(PlayerEntity p) {
        int n = 0;
        for (int b = 0; b <= SLOTS; b++) n += size(p, b);
        int[] o = new int[n];
        int k = 0;
        for (int b = 0; b <= SLOTS; b++) for (int i = 0, m = size(p, b); i < m; i++) o[k++] = b * STRIDE + i;
        return o;
    }

    public static int capacity(PlayerEntity p) { return order(p).length; }

    public static ItemStack get(PlayerEntity p, int v) {
        if (!valid(p, v)) return ItemStack.EMPTY;
        int b = v / STRIDE, i = v % STRIDE;
        if (b == 0) return p.getInventory().main.get(FIRST + i);
        return list(p, b).get(i);
    }

    public static void set(PlayerEntity p, int v, ItemStack s) {
        if (!valid(p, v)) return;
        int b = v / STRIDE, i = v % STRIDE;
        if (b == 0) { p.getInventory().main.set(FIRST + i, s); return; }
        list(p, b).set(i, s);
        if (p instanceof ServerPlayerEntity sp) flush(sp);
    }

    /** The first empty bag position (other than {@code except}), or -1. */
    public static int free(PlayerEntity p, int except) {
        for (int v : order(p)) if (v != except && get(p, v).isEmpty()) return v;
        return -1;
    }

    public static int freeCount(PlayerEntity p) {
        int n = 0;
        for (int v : order(p)) if (get(p, v).isEmpty()) n++;
        return n;
    }

    /** True if bag b holds nothing. */
    public static boolean emptyBag(PlayerEntity p, int b) {
        for (int i = 0, m = size(p, b); i < m; i++) if (!get(p, b * STRIDE + i).isEmpty()) return false;
        return true;
    }

    // ------------------------------------------------------------------ the server's live copy of each bag

    private static final class Live {
        ItemStack bag = ItemStack.EMPTY;
        ContainerComponent written;
        DefaultedList<ItemStack> list = DefaultedList.of();
    }

    private static final Map<PlayerEntity, Live[]> LIVE = new WeakHashMap<>();

    private static DefaultedList<ItemStack> list(PlayerEntity p, int b) {
        ItemStack bag = bag(p, b);
        int n = bagSlots(bag);
        if (!(p instanceof ServerPlayerEntity)) {   // the client only reads
            DefaultedList<ItemStack> l = DefaultedList.ofSize(n, ItemStack.EMPTY);
            ContainerComponent c = bag.get(DataComponentTypes.CONTAINER);
            if (c != null) c.copyTo(l);
            return l;
        }
        Live[] all = LIVE.computeIfAbsent(p, k -> new Live[SLOTS + 1]);
        Live L = all[b];
        if (L == null) L = all[b] = new Live();
        ContainerComponent now = bag.get(DataComponentTypes.CONTAINER);
        if (L.bag != bag || L.written != now || L.list.size() != n) {
            L.bag = bag;
            L.written = now;
            L.list = DefaultedList.ofSize(n, ItemStack.EMPTY);
            if (now != null) now.copyTo(L.list);
        }
        return L.list;
    }

    /** Writes what changed in each bag back into the bag item. */
    public static void flush(ServerPlayerEntity p) {
        Live[] all = LIVE.get(p);
        if (all == null) return;
        for (int b = 1; b <= SLOTS; b++) {
            Live L = all[b];
            if (L == null || L.bag.isEmpty() || L.bag != bag(p, b)) continue;
            ContainerComponent c = ContainerComponent.fromStacks(L.list);
            if (c.equals(L.written) || (L.written == null && c.equals(ContainerComponent.DEFAULT))) continue;
            L.bag.set(DataComponentTypes.CONTAINER, c);
            L.written = c;
        }
    }

    /**
     * Vanilla inventory slots outside the backpack and bag slots hold nothing: anything that lands there (a pick-up,
     * a /give, an old save) moves into the bags, or is sent to you by mail if they are full.
     */
    public static void sweep(ServerPlayerEntity p) {
        if (p.isCreative()) return;
        var main = p.getInventory().main;
        for (int i = 1; i < main.size(); i++) {
            if (i >= FIRST && i < FIRST + BACKPACK) continue;
            ItemStack s = main.get(i);
            if (s.isEmpty() || (i > BAG_BASE && isBagItem(s))) continue;
            main.set(i, ItemStack.EMPTY);
            if (!Rpg.giveNoDrop(p, s)) dev.saintsandsins.econ.Econ.postmaster(p, s, "Your bags were full");
        }
    }
}
