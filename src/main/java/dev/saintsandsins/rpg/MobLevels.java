package dev.saintsandsins.rpg;

import dev.saintsandsins.CorinthioState;
import dev.saintsandsins.npc.CorinthioNpcEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.Identifier;
import dev.saintsandsins.SaintsAndSins;

/**
 * Every mob in Corinthio has a level, set when it first appears and saved on the mob (as a command tag). The land
 * gets more dangerous the further you go from Pilgrim's Cross, and the higher you climb.
 * <pre>
 *  zone level = 1 + distance from the hub / 400 + height above the hub / 150 (±1), up to 60
 *  mob health = 20 × (1 + 0.12 × (level − 1)) whatever the Minecraft mob (elites ×3, set by Wilds)
 *  mob damage: see WowDamage
 * </pre>
 */
public final class MobLevels {
    private MobLevels() {}

    private static final Identifier HP = SaintsAndSins.id("mob_level_health");
    private static final String TAG = "sas_lv_";

    public static int zoneLevel(MinecraftServer s, double x, double y, double z) {
        CorinthioState st = CorinthioState.of(s);
        double d = Math.hypot(x - st.hubX, z - st.hubZ);
        double up = Math.max(0, y - st.hubY);
        return (int) Math.max(1, Math.min(60, 1 + d / 400 + up / 150));
    }

    public static int level(Entity e) {
        for (String t : e.getCommandTags()) if (t.startsWith(TAG)) {
            try { return Integer.parseInt(t.substring(TAG.length())); } catch (NumberFormatException ignored) {}
        }
        return 1;
    }

    /** Gives a newly loaded mob its level and health. */
    static void onLoad(MobEntity m, MinecraftServer s) {
        if (m instanceof CorinthioNpcEntity) return;
        if (m.getCommandTags().contains("sas_stunned")) { m.setAiDisabled(false); m.removeCommandTag("sas_stunned"); }
        for (String t : m.getCommandTags()) if (t.startsWith(TAG)) return;
        int lv = zoneLevel(s, m.getX(), m.getY(), m.getZ()) + Combat.RNG.nextInt(3) - 1;
        if (!(m instanceof Monster)) lv = Math.max(1, lv - 2);
        lv = Math.max(1, Math.min(60, lv));
        m.addCommandTag(TAG + lv);
        normalize(m, lv);
    }

    /** Health by level, as in the classic game, not by which Minecraft mob it is; and no shoving about by ordinary blows. */
    static void normalize(MobEntity m, int lv) {
        EntityAttributeInstance hp = m.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH);
        if (hp != null && hp.getModifier(HP) == null) {
            hp.setBaseValue(20);
            if (lv > 1) hp.addPersistentModifier(new EntityAttributeModifier(HP, 0.12 * (lv - 1), EntityAttributeModifier.Operation.ADD_MULTIPLIED_BASE));
            m.setHealth(m.getMaxHealth());
        }
        EntityAttributeInstance kb = m.getAttributeInstance(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE);
        if (kb != null) kb.setBaseValue(1);
    }

    /** Sets a level on a mob before it is spawned (wild camps choose their own). */
    public static void apply(MobEntity m, int lv) {
        m.addCommandTag(TAG + lv);
        normalize(m, lv);
    }

    /** Experience for a kill (the classic MMO curve: grey mobs give nothing). */
    public static int xpFor(int playerLevel, int mobLevel, boolean beast) {
        int base = mobLevel * 5 + 45;
        double xp;
        if (mobLevel >= playerLevel) xp = base * (1 + 0.05 * Math.min(4, mobLevel - playerLevel));
        else if (mobLevel <= grayLevel(playerLevel)) xp = 0;
        else xp = base * (1 - (playerLevel - mobLevel) / (5.0 + playerLevel / 10.0));
        return (int) Math.round(beast ? xp / 3 : xp);
    }

    public static int grayLevel(int pl) {
        if (pl <= 5) return 0;
        if (pl <= 39) return pl - pl / 10 - 5;
        return pl - pl / 5 - 1;
    }
}
