package dev.saintsandsins.rpg;

import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.damage.DamageTypes;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.server.network.ServerPlayerEntity;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Damage by the classic-MMO rules rather than Minecraft's. Everything a creature deals comes from its level, not from
 * which Minecraft mob it happens to be, the world's difficulty or how often that mob's AI swings.
 * <pre>
 *  reference health at level L   H(L) = 20 × (1 + 0.12 × (L − 1))   (a normal mob's health, and about a player's)
 *  a normal mob's melee swing    H(L) / 20 every 2.0 s, ±15%         (about 5% of a same-level player's health)
 *  elites ×2, rares ×1.25; dungeon and raid creatures use their own multiplier from the instance file
 *  ranged and other attacks       scaled by the time since that creature last hurt anyone (at most one swing's worth)
 *  mob armour                     2.5 × L (bosses 3.1 × L), against physical attacks only, same formula as players'
 *  the world                      falls, lava, fire, drowning and the rest take a share of your maximum health
 * </pre>
 */
public final class WowDamage {
    private WowDamage() {}

    public static final int SWING_TICKS = 40;

    /** Set while a dungeon or raid ability deals its own, already scaled, damage. */
    static boolean mobAbility;
    /** The creature a player's swing is aimed at, while the swing is being made (anything else it touches is a sweep). */
    public static Entity swingTarget;

    private static final Map<Entity, Long> LAST_HIT = new WeakHashMap<>();

    public static double hpRef(int lv) { return 20 * (1 + 0.12 * (Math.max(1, lv) - 1)); }

    /** The classic game's health at a level (about 42 at 1, 600 at 20, 3200 at 60); its curve is far steeper than ours. */
    static double wowHp(int lv) { return 42 + 4.5 * Math.pow(Math.max(1, lv), 1.6); }

    /**
     * How much harder (or softer) a blow lands across a level gap, so that it takes the same share of the victim's
     * health as in the classic game: a level-15 creature barely scratches a level-60 player, and a level-60 player
     * makes short work of it. Equal levels: 1.
     */
    public static double gap(int attackerLv, int victimLv) {
        double wow = wowHp(attackerLv) / wowHp(victimLv), ours = hpRef(attackerLv) / hpRef(victimLv);
        return wow / ours;
    }

    /** One swing of a normal creature of this level, before armour. */
    public static double mobHit(int lv) { return hpRef(lv) / 20.0; }

    public static int mobArmor(LivingEntity e) {
        int lv = Combat.levelOf(e);
        return (int) Math.round(lv * (e.getCommandTags().contains("sas_boss") ? 3.1 : 2.5));
    }

    static boolean melee(DamageSource src, Entity attacker) {
        return src.getSource() == attacker && !src.isIn(DamageTypeTags.IS_PROJECTILE) && !src.isIn(DamageTypeTags.IS_EXPLOSION);
    }

    /**
     * True if this hit should not happen at all: a creature swinging before its 2.0 s swing timer is up, a sword's
     * sweep catching a second creature, or a guardian's thorns.
     */
    public static boolean cancel(LivingEntity victim, DamageSource src) {
        Entity a = src.getAttacker();
        if (victim instanceof PlayerEntity && a instanceof MobEntity m && leveled(m) && !mobAbility && !Combat.inAbility) {
            if (src.isOf(DamageTypes.THORNS)) return true;
            if (melee(src, a)) {
                Long last = LAST_HIT.get(m);
                return last != null && m.getWorld().getTime() - last < SWING_TICKS;
            }
        }
        if (a instanceof PlayerEntity && src.isOf(DamageTypes.PLAYER_ATTACK) && !Combat.inAbility && swingTarget != null && victim != swingTarget) return true;
        return false;
    }

    /** Players and levelled creatures in a Corinthio world take damage only by Corinthio's rules. */
    public static boolean ours(LivingEntity e) {
        if (e.getWorld().isClient() || !dev.saintsandsins.Corinthio.isActive(e.getServer())) return false;
        return e instanceof PlayerEntity || leveled(e);
    }

    static boolean leveled(Entity e) {
        for (String t : e.getCommandTags()) if (t.startsWith("sas_lv_")) return true;
        return false;
    }

    /** What a creature's own attack (melee, arrow, potion, explosion) does, before the victim's armour and defense. */
    static float mobAttack(MobEntity m, DamageSource src, float mcAmount) {
        int lv = MobLevels.level(m);
        double mult = 1;
        Encounters.IMob im = Encounters.BY_UUID.get(m.getUuid());
        if (im != null) mult = im.dmg * im.dmgMult;
        else {
            if (m.getCommandTags().contains("sas_elite")) mult *= 2;
            if (m.getCommandTags().contains("sas_rare")) mult *= 1.25;
        }
        long now = m.getWorld().getTime();
        Long last = LAST_HIT.put(m, now);
        double share = 1;
        if (!melee(src, src.getAttacker()) && last != null) share = Math.max(0.25, Math.min(1, (now - last) / (double) SWING_TICKS));
        if (src.isIn(DamageTypeTags.IS_EXPLOSION)) share *= 2.5 * Math.min(1, mcAmount / 20.0);   // a creeper's blast is a big hit, less at the edge
        return (float) (mobHit(lv) * mult * share * (0.85 + Combat.RNG.nextDouble() * 0.3));
    }

    /** The world hurts by a share of your maximum health, as in the classic game, not by fixed Minecraft amounts. */
    static float environment(ServerPlayerEntity p, DamageSource src, float amount) {
        float max = p.getMaxHealth();
        if (src.isOf(DamageTypes.OUT_OF_WORLD) || src.isOf(DamageTypes.GENERIC_KILL)) return amount;
        if (src.isOf(DamageTypes.FALL)) {
            Combat.Live L = Combat.live(p);
            if (p.getWorld().getTime() < L.safeFall) return 0;
            // no harm below 13 blocks, then rising to certain death at 60
            double d = amount + 3;
            return d < 13 ? 0 : (float) (max * Math.min(1.0, (d - 13) / 47.0));
        }
        if (src.isOf(DamageTypes.DROWN)) return max * 0.05f;          // 5% a second once your breath (60 s) runs out
        if (src.isOf(DamageTypes.LAVA)) return max * 0.05f;           // twice a second
        if (src.isOf(DamageTypes.ON_FIRE)) return max * 0.02f;
        if (src.isOf(DamageTypes.IN_FIRE)) return max * 0.03f;
        if (src.isOf(DamageTypes.IN_WALL)) return max * 0.01f;        // the classic game has no suffocation: just a nudge to get out
        if (src.isOf(DamageTypes.CRAMMING)) return 0;
        if (src.isOf(DamageTypes.MAGIC) || src.isOf(DamageTypes.WITHER)) return amount / 40f * max;   // potion poison and wither
        return amount / 20f * max;   // cactus, freezing, falling blocks, lightning and the like: their share of a 20-health body
    }
}
