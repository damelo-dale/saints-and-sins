package dev.saintsandsins.rpg;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.saintsandsins.SaintsAndSins;
import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;

import java.util.HashMap;
import java.util.Map;

/**
 * A character's totals: calling base stats for the level, plus gear, item-set bonuses and buffs. Health, armour and
 * melee damage become Minecraft attributes; the rest is used by {@link Combat}'s attack tables.
 *
 * <pre>
 *  Max health   = 10 + 2 × level + stamina / 2           (Minecraft health points; 20 = ten hearts)
 *  Max mana     = 20 + 3 × intellect                     (mana callings only)
 *  Attack power = strength × 2 (Templar), strength + agility (Footpad), strength (others), + gear
 *  Ranged AP    = agility (Templar, Footpad), + gear
 *  Spell power  = intellect × 0.12 + gear
 *  Melee hit    = weapon damage + attack power × weapon speed / 56   (haste shortens the swing)
 *  Crit         = 5% + agility / 20 (melee), 5% + intellect / 40 (spells), + gear
 *  Dodge        = agility / 25 + gear;  Parry 5% (Templar, Footpad) + gear;  Block 5% with a shield + gear
 *  Block value  = shield + strength / 20  (damage a block stops, ×0.05 in Corinthio's small health scale)
 *  Weapon skill = trained skill (5 × level max) + gear;  Defense = trained + gear
 * </pre>
 */
public final class Stats {
    public int str, agi, sta, intel, spi, conv, armor, ap, rap, mp5, hp5, speedPct;
    public double armorDr, sp, psp, critMelee, critSpell, dodge, parry, block, blockValue, hit, spellHit, haste;
    public int defense, weaponSkill, rangedSkill, undeadAp, undeadSp;
    public String skillKey = "unarmed", rangedKey = null;
    public float scale = 1f;
    public final int[] res = new int[5];   // fire frost nature shadow arcane
    public float maxHp, maxMana;
    public float wMin = 1, wMax = 2, wSpeed = 2.0f, baseSpeed = 2.0f;
    public float rMin, rMax, rSpeed = 2.0f;
    public boolean hasWeapon, hasRanged, hasShield, wand;
    public ItemDef mainDef;
    public static final String[] RES = {"fire_res", "frost_res", "nature_res", "shadow_res", "arcane_res"};

    public static Stats compute(ServerPlayerEntity p, RpgData d, Iterable<Combat.Aura> buffs) {
        Stats s = new Stats();
        Calling c = d.calling;
        int[] base = c != null ? c.baseStats : new int[]{18, 18, 20, 18, 18};
        int[] per = c != null ? c.statsPerLevel : new int[]{1, 1, 1, 1, 1};
        int lv = d.level - 1;
        s.str = base[0] + per[0] * lv; s.agi = base[1] + per[1] * lv; s.sta = base[2] + per[2] * lv;
        s.intel = base[3] + per[3] * lv; s.spi = base[4] + per[4] * lv;
        s.conv = c != null ? c.baseConviction() + c.convictionPerLevel() * lv : 15;
        Race race = d.race;
        if (race != null) { s.str += race.stats[0]; s.agi += race.stats[1]; s.sta += race.stats[2]; s.intel += race.stats[3]; s.spi += race.stats[4]; s.scale = race.scale;
            if (c != null && race.favours(c)) { int[] fb = new int[5]; fb[c.mainStat()] = Race.FAVOURED_BONUS; s.str += fb[0]; s.agi += fb[1]; s.sta += fb[2]; s.intel += fb[3]; s.spi += fb[4]; } }
        Map<String, Double> g = new HashMap<>();
        Map<String, Integer> setCount = new HashMap<>();
        for (EquipSlot slot : EquipSlot.values()) {
            ItemStack st = Rpg.getGear(p, d, slot);
            ItemDef def = RpgContent.def(st);
            if (def == null || def.req() > d.level || (c != null && !def.canUse(c, d.level)) || Durability.broken(st)) continue;
            addStats(s, def.stats());
            s.armor += def.armor();
            def.bonus().forEach((k, v) -> g.merge(k, (double) v, Double::sum));
            if (!def.set().isEmpty()) setCount.merge(def.set(), 1, Integer::sum);
            if (slot == EquipSlot.MAIN_HAND && def.isWeapon() && def.dmgMax() > 0) {
                s.hasWeapon = true; s.wMin = def.dmgMin(); s.wMax = def.dmgMax(); s.baseSpeed = def.speed(); s.mainDef = def;
                if (def.skill() != null) s.skillKey = def.skill();
            }
            if (slot == EquipSlot.OFF_HAND && def.slot().equals("shield")) s.hasShield = true;
            if (slot == EquipSlot.RANGED && def.dmgMax() > 0) {
                s.hasRanged = true; s.rMin = def.dmgMin(); s.rMax = def.dmgMax(); s.rSpeed = def.speed();
                s.rangedKey = def.skill(); s.wand = def.weapon().equals("wand");
            }
        }
        setCount.forEach((id, n) -> {
            ItemDef.SetDef set = ItemDef.SETS.get(id);
            if (set != null) for (ItemDef.SetBonus b : set.bonuses()) if (n >= b.count()) {
                addStats(s, b.stats());
                b.bonus().forEach((k, v) -> g.merge(k, (double) v, Double::sum));
            }
        });
        for (Combat.Aura a : buffs) {
            if (a.stats == null) continue;
            a.stats.forEach((k, v) -> {
                switch (k) {
                    case "strength", "agility", "stamina", "intellect", "spirit", "conviction" -> addStats(s, Map.of(k, v));
                    case "armor" -> s.armor += v;
                    default -> g.merge(k, (double) v, Double::sum);
                }
            });
        }
        if (race != null) g.merge(race.resist, (double) race.resistAmount(), Double::sum);
        Talents.addBonuses(d.talents, g);
        s.str += (int) gv(g, "strength"); s.agi += (int) gv(g, "agility"); s.sta += (int) gv(g, "stamina");
        s.intel += (int) gv(g, "intellect"); s.spi += (int) gv(g, "spirit");
        s.conv += (int) gv(g, "conviction");
        s.str = (int) Math.round(s.str * (1 + Talents.statPct(d.talents, "strength") / 100));
        s.agi = (int) Math.round(s.agi * (1 + Talents.statPct(d.talents, "agility") / 100));
        s.sta = (int) Math.round(s.sta * (1 + Talents.statPct(d.talents, "stamina") / 100));
        s.intel = (int) Math.round(s.intel * (1 + Talents.statPct(d.talents, "intellect") / 100));
        s.spi = (int) Math.round(s.spi * (1 + Talents.statPct(d.talents, "spirit") / 100));
        s.conv = (int) Math.round(s.conv * (1 + Talents.statPct(d.talents, "conviction") / 100));
        s.armor = (int) Math.round(s.armor * (1 + Talents.statPct(d.talents, "armor") / 100));
        s.armor += (int) gv(g, "armor");
        s.ap = (c == null ? s.str : c.attackPower(s.str, s.agi)) + (int) gv(g, "attack_power");
        s.rap = (c == null ? 0 : c.rangedAttackPower(s.agi)) + (int) gv(g, "ranged_attack_power") + (int) gv(g, "attack_power") / 2;
        s.sp = s.intel * 0.12 + gv(g, "spell_power");
        s.psp = s.conv * 0.15 + gv(g, "spell_power");   // patron magic: the patron gives as much as one believes
        s.undeadAp = (int) gv(g, "undead_ap"); s.undeadSp = (int) gv(g, "undead_sp");
        s.critMelee = 5 + s.agi / 20.0 + gv(g, "crit");
        s.critSpell = 5 + s.intel / 40.0 + gv(g, "spell_crit");
        s.hit = gv(g, "hit"); s.spellHit = gv(g, "spell_hit"); s.haste = gv(g, "haste");
        s.defense = d.skill("defense") + (int) gv(g, "defense");
        int defBonus = s.defense - d.skillCap();
        s.dodge = s.agi / 25.0 + gv(g, "dodge") + defBonus * 0.04;
        s.parry = c != null && c.parries() ? 5 + gv(g, "parry") + defBonus * 0.04 : 0;
        s.block = s.hasShield ? 5 + gv(g, "block") + defBonus * 0.04 : 0;
        s.blockValue = s.hasShield ? gv(g, "block_value") + s.str / 20.0 : 0;
        s.weaponSkill = d.skill(s.skillKey) + (int) gv(g, "skill_" + s.skillKey);
        if (s.rangedKey != null) s.rangedSkill = d.skill(s.rangedKey) + (int) gv(g, "skill_" + s.rangedKey);
        for (int i = 0; i < 5; i++) s.res[i] = (int) gv(g, RES[i]) + (int) gv(g, "all_res");
        s.mp5 = (int) gv(g, "mp5"); s.hp5 = (int) gv(g, "health_regen"); s.speedPct = (int) gv(g, "speed");
        s.wSpeed = (float) (s.baseSpeed / (1 + s.haste / 100.0));
        s.armorDr = Combat.armorReduction(s.armor, d.level) * 100;
        s.maxHp = 10 + 2 * d.level + s.sta / 2f;
        s.maxMana = c != null && c.resource == Calling.Resource.MANA ? 20 + 3 * s.intel : c != null && c.resource == Calling.Resource.FAITH ? faithMax(s.conv) : 100;
        return s;
    }

    /** A Templar's Faith pool grows with their Conviction: 90 at level 1, about 175 at 60. */
    public static float faithMax(int conv) { return Math.round(80 + conv * 0.5f); }

    /** How quickly Faith renews, from prayer and from blows struck: 1.1x at level 1, about 2x at 60. */
    public double faithRate() { return 1 + conv / 200.0; }

    private static double gv(Map<String, Double> g, String k) { return g.getOrDefault(k, 0.0); }

    private static void addStats(Stats s, Map<String, Integer> m) {
        s.str += m.getOrDefault("strength", 0); s.agi += m.getOrDefault("agility", 0); s.sta += m.getOrDefault("stamina", 0);
        s.intel += m.getOrDefault("intellect", 0); s.spi += m.getOrDefault("spirit", 0);
        s.conv += m.getOrDefault("conviction", 0);
    }

    /** Attack power against this target (undead slaying gear). */
    public int apVs(net.minecraft.entity.LivingEntity t) { return ap + (undeadAp > 0 && Combat.isUndead(t) ? undeadAp : 0); }
    /** Spell power for an ability: patron magic draws on Conviction, all other magic on Intellect. */
    public double spFor(boolean patron) { return patron ? psp : sp; }
    public double spVs(net.minecraft.entity.LivingEntity t, boolean patron) { return spFor(patron) + (undeadSp > 0 && Combat.isUndead(t) ? undeadSp : 0); }
    public double spVs(net.minecraft.entity.LivingEntity t) { return sp + (undeadSp > 0 && Combat.isUndead(t) ? undeadSp : 0); }

    /** Average melee hit before armour, as Minecraft's attack damage. */
    public double meleeAverage() { return (wMin + wMax) / 2.0 + ap * baseSpeed / 56.0; }
    // ------------------------------------------------------------------ attributes

    private static final Identifier HP = SaintsAndSins.id("rpg_health"), ARMOR = SaintsAndSins.id("rpg_armor"),
            DMG = SaintsAndSins.id("rpg_damage"), SPEED = SaintsAndSins.id("rpg_attack_speed"), MOVE = SaintsAndSins.id("rpg_move"),
            NOBREAK = SaintsAndSins.id("rpg_no_break"), SCALE = SaintsAndSins.id("rpg_race_size"), KNOCK = SaintsAndSins.id("rpg_steady");

    public void apply(ServerPlayerEntity p) {
        set(p, EntityAttributes.GENERIC_MAX_HEALTH, HP, maxHp - 20, EntityAttributeModifier.Operation.ADD_VALUE);
        // armour: Minecraft caps useful armour at 30, so big numbers are scaled down past 20
        // armour is applied by Combat with the classic formula, so Minecraft's own armour stays at nothing
        set(p, EntityAttributes.GENERIC_ARMOR, ARMOR, 0, EntityAttributeModifier.Operation.ADD_VALUE);
        set(p, EntityAttributes.GENERIC_ATTACK_DAMAGE, DMG, meleeAverage() - 1, EntityAttributeModifier.Operation.ADD_VALUE);
        set(p, EntityAttributes.GENERIC_ATTACK_SPEED, SPEED, 1.0 / wSpeed - 4.0, EntityAttributeModifier.Operation.ADD_VALUE);
        set(p, EntityAttributes.GENERIC_MOVEMENT_SPEED, MOVE, speedPct / 100.0, EntityAttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        // blows do not throw you about (and so do not break your casting); knockback abilities move you deliberately
        set(p, EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, KNOCK, 1.0, EntityAttributeModifier.Operation.ADD_VALUE);
        set(p, EntityAttributes.GENERIC_SCALE, SCALE, scale - 1.0, EntityAttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        // the world can't be dug up: no block ever breaks under your hands (gathering nodes are a cast, not mining)
        set(p, EntityAttributes.PLAYER_BLOCK_BREAK_SPEED, NOBREAK, -1.0, EntityAttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        if (p.getHealth() > p.getMaxHealth()) p.setHealth(p.getMaxHealth());
    }

    public static void clear(ServerPlayerEntity p) {
        for (var e : new Object[][]{{EntityAttributes.GENERIC_MAX_HEALTH, HP}, {EntityAttributes.GENERIC_ARMOR, ARMOR},
                {EntityAttributes.GENERIC_ATTACK_DAMAGE, DMG}, {EntityAttributes.GENERIC_ATTACK_SPEED, SPEED},
                {EntityAttributes.GENERIC_MOVEMENT_SPEED, MOVE}, {EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, KNOCK}, {EntityAttributes.PLAYER_BLOCK_BREAK_SPEED, NOBREAK}, {EntityAttributes.GENERIC_SCALE, SCALE}}) {
            @SuppressWarnings("unchecked") EntityAttributeInstance i = p.getAttributeInstance((RegistryEntry<EntityAttribute>) e[0]);
            if (i != null) i.removeModifier((Identifier) e[1]);
        }
    }

    private static void set(ServerPlayerEntity p, RegistryEntry<EntityAttribute> attr, Identifier id, double v, EntityAttributeModifier.Operation op) {
        EntityAttributeInstance i = p.getAttributeInstance(attr);
        if (i == null) return;
        EntityAttributeModifier old = i.getModifier(id);
        if (old != null && Math.abs(old.value() - v) < 1e-6) return;
        i.removeModifier(id);
        i.addTemporaryModifier(new EntityAttributeModifier(id, v, op));
    }

    private static double r2(double v) { return Math.round(v * 100) / 100.0; }

    public JsonObject json() {
        JsonObject j = new JsonObject();
        j.addProperty("str", str); j.addProperty("agi", agi); j.addProperty("sta", sta); j.addProperty("int", intel);
        j.addProperty("spi", spi); j.addProperty("conv", conv); j.addProperty("armor", armor); j.addProperty("ap", ap);
        j.addProperty("sp", Math.round(sp * 10) / 10.0); j.addProperty("psp", Math.round(psp * 10) / 10.0);
        j.addProperty("crit", Math.round(critMelee * 100) / 100.0); j.addProperty("scrit", Math.round(critSpell * 100) / 100.0);
        j.addProperty("dodge", r2(dodge)); j.addProperty("parry", r2(parry)); j.addProperty("block", r2(block));
        j.addProperty("bv", Math.round(blockValue)); j.addProperty("def", defense); j.addProperty("adr", r2(armorDr));
        j.addProperty("hit", r2(hit)); j.addProperty("shit", r2(spellHit)); j.addProperty("haste", r2(haste));
        j.addProperty("rap", rap); j.addProperty("skill", weaponSkill); j.addProperty("skname", ItemDef.skillName(skillKey));
        j.addProperty("dmin", Math.round((wMin + ap * baseSpeed / 56.0) * 10) / 10.0);
        j.addProperty("dmax", Math.round((wMax + ap * baseSpeed / 56.0) * 10) / 10.0);
        j.addProperty("speed", Math.round(wSpeed * 100) / 100.0);
        if (hasRanged) {
            j.addProperty("rmin", Math.round((rMin + (wand ? 0 : rap * rSpeed / 56.0)) * 10) / 10.0);
            j.addProperty("rmax", Math.round((rMax + (wand ? 0 : rap * rSpeed / 56.0)) * 10) / 10.0);
            j.addProperty("rskill", rangedSkill);
        }
        JsonArray rs = new JsonArray();
        for (int v : res) rs.add(v);
        j.add("res", rs);
        j.addProperty("mp5", mp5);
        return j;
    }
}
