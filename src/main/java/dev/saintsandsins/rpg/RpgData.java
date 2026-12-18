package dev.saintsandsins.rpg;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtString;
import net.minecraft.registry.RegistryWrapper;

import java.util.Arrays;
import java.util.EnumMap;

/** The saved part of a character: calling, level, experience, coin, the mod-held gear slots and the action bar. */
public final class RpgData {
    /** Action slots, as in the classic game: six pages of twelve (page 5 is the bottom-right bar, page 6 the bottom-left), then the stealth bar. */
    public static final int BAR = 84, PAGES = 6, STEALTH_BAR = 72, MAX_LEVEL = 60;

    public Calling calling;
    public Race race;
    /** Looks from character creation: tone, face, eyes, hair style, hair colour, beard, shirt, trousers, slim arms. */
    public int[] looks = new int[0];
    /** The prologue has been seen (or skipped by an old character). */
    public boolean prologue;
    public int level = 1;
    public int xp;
    public long copper;
    /** Hearth-rested experience: doubles kill experience until spent. */
    public int rested;
    /** When the player was last seen (epoch ms), and whether they left from a hearth (Pilgrim's Cross). */
    public long lastSeen;
    public boolean atHearth;

    /** Talent ranks by talent id, and how many times they have been reset. */
    public final java.util.Map<String, Integer> talents = new java.util.LinkedHashMap<>();
    public int talentResets;

    public int restedCap() { return (int) (xpToNext(level) * 1.5); }
    /** Gear in the slots Minecraft has no place for (neck, back, rings...). */
    public final EnumMap<EquipSlot, ItemStack> gear = new EnumMap<>(EquipSlot.class);
    /** Action bar: "a:&lt;ability&gt;", "i:&lt;item id&gt;" (a Corinthio item) or "v:&lt;vanilla item id&gt;", or "". */
    public final String[] bar = new String[BAR];

    /** Weapon and defense skills ("sword", "2h_axe", "bow", "defense"...), each capped at 5 × level. */
    public final java.util.Map<String, Integer> skills = new java.util.HashMap<>();

    public static final int BANK = 28;
    /** The bank: 28 slots kept by any banker. */
    public final ItemStack[] bank = new ItemStack[BANK];
    /** Where the Pilgrim's Token takes you (an inn you made your home); empty = Pilgrim's Cross. */
    public String hearthName = "";
    public int hearthX, hearthY, hearthZ;
    /** Flight masters you have spoken to (node ids). */
    public final java.util.Set<String> flights = new java.util.LinkedHashSet<>();
    /** Ability ranks bought from trainers: ability id → highest rank learned. */
    public final java.util.Map<String, Integer> trained = new java.util.HashMap<>();
    /** 0 = from before trainers existed: everything known then is granted once. */
    public int trainVer;
    /** Profession skill by id ("mining", "cooking"...), the cap its trained rank allows, and the recipes known. */
    public final java.util.Map<String, Integer> prof = new java.util.LinkedHashMap<>(), profMax = new java.util.HashMap<>();
    public final java.util.Set<String> recipes = new java.util.LinkedHashSet<>();
    /** Riding skill: 0, 75 (apprentice, 60% mounts) or 150 (journeyman, 100% mounts). */
    public int riding;

    public RpgData() { Arrays.fill(bar, ""); Arrays.fill(bank, ItemStack.EMPTY); }

    public int skillCap() { return 5 * level; }

    /** A skill's value; one never used starts 25 points behind the cap (a newly trained weapon), defense at the cap. */
    public int skill(String key) {
        Integer v = skills.get(key);
        if (v == null) { v = key.equals("defense") ? skillCap() : Math.max(1, skillCap() - 25); skills.put(key, v); }
        return Math.min(v, skillCap());
    }

    /** Chance to raise a skill by one point after using it. Returns true if it went up. */
    public boolean trySkillUp(String key, java.util.Random rng) {
        int v = skill(key), cap = skillCap();
        if (v >= cap) return false;
        double chance = Math.min(1.0, (cap - v) / 12.0) * (key.equals("defense") ? 0.15 : 0.6);
        if (rng.nextDouble() >= chance) return false;
        skills.put(key, v + 1);
        return true;
    }

    /** Experience needed to go from {@code level} to the next (8 × level × (45 + 5 × level), to the nearest 100). */
    public static int xpToNext(int level) {
        if (level >= MAX_LEVEL) return 0;
        return (int) (Math.round(8.0 * level * (45 + 5 * level) / 100.0) * 100);
    }

    public NbtCompound write(RegistryWrapper.WrapperLookup lookup) {
        NbtCompound n = new NbtCompound();
        if (calling != null) n.putString("calling", calling.id);
        if (race != null) n.putString("race", race.id);
        n.putIntArray("looks", looks);
        n.putBoolean("prologue", prologue);
        n.putInt("level", level);
        n.putInt("xp", xp);
        n.putLong("copper", copper);
        NbtCompound tl = new NbtCompound();
        talents.forEach(tl::putInt);
        n.put("talents", tl); n.putInt("talentResets", talentResets);
        n.putInt("rested", rested); n.putLong("lastSeen", lastSeen); n.putBoolean("atHearth", atHearth);
        NbtCompound g = new NbtCompound();
        gear.forEach((slot, stack) -> { if (!stack.isEmpty()) g.put(slot.name(), stack.encode(lookup)); });
        n.put("gear", g);
        NbtList b = new NbtList();
        for (String s : bar) b.add(NbtString.of(s));
        n.put("bar", b);
        NbtCompound sk = new NbtCompound();
        skills.forEach(sk::putInt);
        n.put("skills", sk);
        NbtCompound bk = new NbtCompound();
        for (int i = 0; i < BANK; i++) if (!bank[i].isEmpty()) bk.put(Integer.toString(i), bank[i].encode(lookup));
        n.put("bank", bk);
        n.putString("hearth", hearthName);
        n.putIntArray("hearthPos", new int[]{hearthX, hearthY, hearthZ});
        NbtList fl = new NbtList();
        for (String f : flights) fl.add(NbtString.of(f));
        n.put("flights", fl);
        NbtCompound tr = new NbtCompound();
        trained.forEach(tr::putInt);
        n.put("trained", tr);
        n.putInt("trainVer", trainVer);
        NbtCompound pf = new NbtCompound(), pm = new NbtCompound();
        prof.forEach(pf::putInt); profMax.forEach(pm::putInt);
        n.put("prof", pf); n.put("profMax", pm);
        NbtList rc = new NbtList();
        for (String r : recipes) rc.add(NbtString.of(r));
        n.put("recipes", rc);
        n.putInt("riding", riding);
        return n;
    }

    public static RpgData read(NbtCompound n, RegistryWrapper.WrapperLookup lookup) {
        RpgData d = new RpgData();
        d.calling = Calling.byId(n.getString("calling"));
        d.race = Race.byId(n.getString("race"));
        d.looks = n.getIntArray("looks");
        d.prologue = n.getBoolean("prologue") || (d.calling != null && !n.contains("prologue"));
        d.level = Math.max(1, Math.min(MAX_LEVEL, n.contains("level") ? n.getInt("level") : 1));
        d.xp = n.getInt("xp");
        d.copper = n.getLong("copper");
        NbtCompound tl = n.getCompound("talents");
        for (String k : tl.getKeys()) d.talents.put(k, tl.getInt(k));
        d.talentResets = n.getInt("talentResets");
        d.rested = n.getInt("rested"); d.lastSeen = n.getLong("lastSeen"); d.atHearth = n.getBoolean("atHearth");
        NbtCompound g = n.getCompound("gear");
        for (String k : g.getKeys()) {
            EquipSlot slot = EquipSlot.byName(k);
            if (slot != null) ItemStack.fromNbt(lookup, g.get(k)).ifPresent(s -> d.gear.put(slot, s));
        }
        NbtList b = n.getList("bar", NbtElement.STRING_TYPE);
        for (int i = 0; i < Math.min(BAR, b.size()); i++) d.bar[i] = b.getString(i);
        NbtCompound sk = n.getCompound("skills");
        for (String k : sk.getKeys()) d.skills.put(k, sk.getInt(k));
        NbtCompound bk = n.getCompound("bank");
        for (String k : bk.getKeys()) {
            try { int i = Integer.parseInt(k); if (i >= 0 && i < BANK) ItemStack.fromNbt(lookup, bk.get(k)).ifPresent(s -> d.bank[i] = s); }
            catch (NumberFormatException ignored) {}
        }
        d.hearthName = n.getString("hearth");
        int[] hp = n.getIntArray("hearthPos");
        if (hp.length == 3) { d.hearthX = hp[0]; d.hearthY = hp[1]; d.hearthZ = hp[2]; }
        NbtList fl = n.getList("flights", NbtElement.STRING_TYPE);
        for (int i = 0; i < fl.size(); i++) d.flights.add(fl.getString(i));
        NbtCompound tr = n.getCompound("trained");
        for (String k : tr.getKeys()) d.trained.put(k, tr.getInt(k));
        d.trainVer = n.getInt("trainVer");
        NbtCompound pf = n.getCompound("prof"), pm = n.getCompound("profMax");
        for (String k : pf.getKeys()) d.prof.put(k, pf.getInt(k));
        for (String k : pm.getKeys()) d.profMax.put(k, pm.getInt(k));
        NbtList rc = n.getList("recipes", NbtElement.STRING_TYPE);
        for (int i = 0; i < rc.size(); i++) d.recipes.add(rc.getString(i));
        d.riding = n.getInt("riding");
        return d;
    }
}
