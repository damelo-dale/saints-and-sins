package dev.saintsandsins.rpg;

import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

/**
 * Classic gear wear. Weapons wear when they land blows, armour when you are struck (a small chance each time), and
 * every equipped piece loses 10% of its durability when you die. Broken gear (0) gives none of its stats until a
 * smith repairs it.
 */
public final class Durability {
    private Durability() {}

    public static int max(ItemStack s) {
        ItemDef d = RpgContent.def(s);
        return d == null ? 0 : d.maxDurability();
    }

    public static int get(ItemStack s) {
        int m = max(s);
        if (m <= 0) return 0;
        Integer v = s.get(RpgContent.DURABILITY);
        return v == null ? m : Math.max(0, Math.min(m, v));
    }

    public static boolean broken(ItemStack s) { return max(s) > 0 && get(s) <= 0; }

    static void set(ItemStack s, int v) {
        int m = max(s);
        if (m <= 0) return;
        if (v >= m) s.remove(RpgContent.DURABILITY); else s.set(RpgContent.DURABILITY, Math.max(0, v));
    }

    /** Wears one piece by {@code amount}; says so when it breaks. */
    static void wear(ServerPlayerEntity p, ItemStack s, int amount) {
        int m = max(s);
        if (m <= 0 || s.isEmpty()) return;
        int before = get(s);
        if (before <= 0) return;
        set(s, before - amount);
        if (get(s) <= 0) {
            p.sendMessage(Text.literal("Your ").formatted(Formatting.RED).append(s.getName()).append(Text.literal(" has broken!").formatted(Formatting.RED)), false);
            Rpg.refreshStats(p);
        }
    }

    /** A landed blow (weapon skill) or a blow taken (defense): a small chance to wear the weapon or one armour piece. */
    static void onSkillUse(ServerPlayerEntity p, RpgData d, String key) {
        if (key == null) return;
        if (key.equals("defense")) {
            if (Combat.RNG.nextDouble() >= 0.12) return;
            EquipSlot[] armour = {EquipSlot.HEAD, EquipSlot.SHOULDER, EquipSlot.CHEST, EquipSlot.WRIST, EquipSlot.HANDS,
                    EquipSlot.WAIST, EquipSlot.LEGS, EquipSlot.FEET, EquipSlot.OFF_HAND};
            ItemStack s = Rpg.getGear(p, d, armour[Combat.RNG.nextInt(armour.length)]);
            wear(p, s, 1);
        } else {
            if (Combat.RNG.nextDouble() >= 0.08) return;
            boolean ranged = key.equals("bow") || key.equals("crossbow") || key.equals("gun") || key.equals("wand") || key.equals("sling");
            wear(p, Rpg.getGear(p, d, ranged ? EquipSlot.RANGED : EquipSlot.MAIN_HAND), 1);
        }
    }

    /** Death: every equipped piece loses 10% of its maximum. */
    static void onDeath(ServerPlayerEntity p, RpgData d) {
        boolean any = false;
        for (EquipSlot slot : EquipSlot.values()) {
            ItemStack s = Rpg.getGear(p, d, slot);
            int m = max(s);
            if (m <= 0) continue;
            set(s, get(s) - Math.max(1, (int) Math.ceil(m * 0.10)));
            any = true;
        }
        if (any) p.sendMessage(Text.literal("Your equipment has been damaged. (10% durability lost)").formatted(Formatting.YELLOW), false);
    }

    /** The lowest durability fraction among equipped gear (1 = all whole), for the HUD's armour warning. */
    public static double worst(ServerPlayerEntity p, RpgData d) {
        double w = 1;
        for (EquipSlot slot : EquipSlot.values()) {
            ItemStack s = Rpg.getGear(p, d, slot);
            int m = max(s);
            if (m > 0) w = Math.min(w, get(s) / (double) m);
        }
        return w;
    }

    /** What a smith charges to mend one stack: its vendor value times the share that is worn away, at least 1c. */
    public static long cost(ItemStack s) {
        ItemDef d = RpgContent.def(s);
        int m = max(s), v = get(s);
        if (d == null || m <= 0 || v >= m) return 0;
        double base = Math.max(d.sell(), d.ilvl() * 2);
        return Math.max(1, Math.round(base * (m - v) / (double) m));
    }

    /** Everything worn and carried that needs mending. */
    public static long repairAllCost(ServerPlayerEntity p, RpgData d) {
        long c = 0;
        for (EquipSlot slot : EquipSlot.values()) c += cost(Rpg.getGear(p, d, slot));
        for (int i : Bags.order(p)) c += cost(Bags.get(p, i));
        return c;
    }

    public static void repairAll(ServerPlayerEntity p, RpgData d) {
        for (EquipSlot slot : EquipSlot.values()) set(Rpg.getGear(p, d, slot), Integer.MAX_VALUE);
        for (int i : Bags.order(p)) set(Bags.get(p, i), Integer.MAX_VALUE);
        Bags.flush(p);
        Rpg.refreshStats(p);
    }
}
