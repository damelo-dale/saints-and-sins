package dev.saintsandsins.rpg;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.saintsandsins.CorinthioState;
import dev.saintsandsins.Net;
import dev.saintsandsins.npc.CorinthioNpcEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.damage.DamageTypes;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.mob.PathAwareEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * Abilities, auras (damage and healing over time, shields, stuns, roots, fear, buffs), resources, mob levels and
 * the damage rules. All of it runs on the server; clients only ask ("cast X at Y") and draw what they are sent.
 */
public final class Combat {
    private Combat() {}

    public static final Random RNG = new Random();
    public static final int GCD = 30, GCD_ENERGY = 20;   // ticks

    // ------------------------------------------------------------------ per-player live state

    /** What is not saved: resource, cooldowns, the cast in progress, target and combo points. */
    public static final class Live {
        public double resource;
        public int combo, comboTarget = -1, targetId = -1;
        public final Map<String, Long> cooldowns = new HashMap<>();
        public long gcdUntil, lastCombat = -1000, lastSpend = -1000;
        /** No fall damage until this tick (after a leap). */
        public long safeFall = -1000;
        public Cast cast;
        public int pushbacks;
        public String zoneKey = "";
        public Territory.Zone zone;
        public int vendorEntity = -1;
        public Stats stats = new Stats();
        public String lastSync = "";
        public long gearHash;
        public boolean initialised;
        /** The spell queue: an ability pressed just before the global cooldown or a cast ends goes off as soon as it can. */
        public String queued;
        public int queuedTarget = -1;
        public long queuedAt;
    }

    public record Cast(AbilityDef ability, String itemUse, int targetId, long start, long end, Vec3d from) {}

    private static final Map<UUID, Live> LIVE = new HashMap<>();
    public static Live live(ServerPlayerEntity p) { return LIVE.computeIfAbsent(p.getUuid(), k -> new Live()); }
    public static void forget(ServerPlayerEntity p) { LIVE.remove(p.getUuid()); }

    // ------------------------------------------------------------------ auras

    public static final class Aura {
        public String id, name, icon, type;     // type: dot hot absorb stun root slow fear stillness buff stealth food
        public UUID source;
        public long end, next;
        public int interval = 60;
        public double amount, leech, absorb;
        public Map<String, Integer> stats;
        public boolean debuff, magic = true;
        public Aura(String id, String name, String icon, String type) { this.id = id; this.name = name; this.icon = icon; this.type = type; }
    }

    private static final Map<LivingEntity, List<Aura>> AURAS = new IdentityHashMap<>();

    public static List<Aura> auras(LivingEntity e) { return AURAS.getOrDefault(e, List.of()); }

    static void addAura(LivingEntity e, Aura a) {
        List<Aura> l = AURAS.computeIfAbsent(e, k -> new ArrayList<>());
        // the same aura (ability and kind) from the same caster refreshes instead of stacking
        l.removeIf(o -> { boolean same = o.id.equals(a.id) && o.type.equals(a.type) && java.util.Objects.equals(o.source, a.source); if (same) onEnd(e, o); return same; });
        l.add(a);
        onStart(e, a);
    }

    private static void onStart(LivingEntity e, Aura a) {
        int ticks = (int) Math.max(1, a.end - e.getWorld().getTime());
        switch (a.type) {
            case "stun", "stillness" -> { if (e instanceof MobEntity m) m.setAiDisabled(true); m(e).addCommandTag("sas_stunned");
                if (e instanceof PlayerEntity) e.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, ticks, 9, false, false, true)); }
            case "root" -> e.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, ticks, 9, false, false, true));
            case "slow" -> e.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, ticks, 1, false, false, true));
            case "stealth" -> {
                e.addStatusEffect(new StatusEffectInstance(StatusEffects.INVISIBILITY, ticks, 0, false, false, true));
                // the first time you stealth, the stealth bar starts as a copy of your first page, as in the classic game
                if (e instanceof ServerPlayerEntity sp) {
                    RpgData d = Rpg.data(sp);
                    boolean empty = true;
                    for (int i = 0; i < 12; i++) if (!d.bar[RpgData.STEALTH_BAR + i].isEmpty()) empty = false;
                    if (empty) { System.arraycopy(d.bar, 0, d.bar, RpgData.STEALTH_BAR, 12); Rpg.dirty(sp); }
                    Rpg.syncSoon(sp);
                }
            }
            case "sprint" -> e.addStatusEffect(new StatusEffectInstance(StatusEffects.SPEED, ticks, 2, false, false, true));
            default -> {}
        }
    }

    private static LivingEntity m(LivingEntity e) { return e; }

    private static void onEnd(LivingEntity e, Aura a) {
        switch (a.type) {
            case "stun", "stillness" -> {
                if (AURAS.getOrDefault(e, List.of()).stream().noneMatch(o -> o != a && (o.type.equals("stun") || o.type.equals("stillness")))) {
                    if (e instanceof MobEntity m) m.setAiDisabled(false);
                    e.removeCommandTag("sas_stunned");
                    if (e instanceof PlayerEntity) e.removeStatusEffect(StatusEffects.SLOWNESS);
                }
            }
            case "root", "slow" -> e.removeStatusEffect(StatusEffects.SLOWNESS);
            case "stealth" -> e.removeStatusEffect(StatusEffects.INVISIBILITY);
            case "sprint" -> e.removeStatusEffect(StatusEffects.SPEED);
            default -> {}
        }
    }

    public static void removeAuras(LivingEntity e, String type) {
        List<Aura> l = AURAS.get(e);
        if (l == null) return;
        l.removeIf(a -> { if (a.type.equals(type)) { onEnd(e, a); return true; } return false; });
    }

    public static boolean hasAura(LivingEntity e, String type) {
        for (Aura a : auras(e)) if (a.type.equals(type)) return true;
        return false;
    }

    /** Runs every server tick: damage and heal over time, fear movement, expiry. */
    static void tickAuras(ServerWorld w) {
        long now = w.getTime();
        Iterator<Map.Entry<LivingEntity, List<Aura>>> it = AURAS.entrySet().iterator();
        while (it.hasNext()) {
            var en = it.next();
            LivingEntity e = en.getKey();
            if (e.getWorld() != w) continue;
            if (e.isRemoved() || !e.isAlive()) {
                for (Aura a : en.getValue()) onEnd(e, a);
                it.remove();
                continue;
            }
            List<Aura> list = en.getValue();
            for (Aura a : List.copyOf(list)) {
                if (now >= a.next && (a.type.equals("dot") || a.type.equals("hot") || a.type.equals("food"))) {
                    a.next = now + a.interval;
                    ServerPlayerEntity src = a.source == null ? null : w.getServer().getPlayerManager().getPlayer(a.source);
                    if (a.type.equals("dot")) {
                        float dealt = dealMagic(src, e, (float) a.amount, a.name, false);
                        if (a.leech > 0 && src != null && dealt > 0) heal(src, src, (float) (dealt * a.leech), false);
                    } else heal(src != null ? src : (e instanceof ServerPlayerEntity sp ? sp : null), e, (float) a.amount, false);
                }
                if (a.type.equals("fear") && now % 10 == 0 && e instanceof PathAwareEntity m) {
                    ServerPlayerEntity src = a.source == null ? null : w.getServer().getPlayerManager().getPlayer(a.source);
                    m.setTarget(null);
                    Vec3d from = src != null ? src.getPos() : e.getPos().add(1, 0, 0);
                    Vec3d away = e.getPos().subtract(from).multiply(1, 0, 1).normalize().multiply(8).add(e.getPos());
                    m.getNavigation().startMovingTo(away.x, away.y, away.z, 1.3);
                }
                if (now >= a.end) { list.remove(a); onEnd(e, a); }
            }
            if (list.isEmpty()) it.remove();
        }
    }

    // ------------------------------------------------------------------ casting

    /** The player pressed an ability. */
    public static void cast(ServerPlayerEntity p, RpgData d, String abilityId, int targetId) {
        Live L = live(p);
        AbilityDef a = RpgContent.ABILITIES.get(abilityId);
        if (a == null || !Talents.knows(d, a)) { err(p, "You don't know that ability."); return; }
        if (targetId != -1) L.targetId = targetId;
        long now = p.getWorld().getTime();
        // pressed within 400 ms of being able to: queue it, as the classic game does
        long wait = Math.max(L.cast != null ? L.cast.end() - now : 0, Math.max(a.gcd() ? L.gcdUntil - now : 0, L.cooldowns.getOrDefault(a.id(), 0L) - now));
        if (wait > 0 && wait <= QUEUE_TICKS && (L.cast == null || L.cast.itemUse() == null)) {
            L.queued = abilityId; L.queuedTarget = targetId; L.queuedAt = now;
            return;
        }
        if (L.cast != null) { err(p, "Another action is in progress."); return; }
        if (p.isDead()) return;
        if (hasAura(p, "stun") || hasAura(p, "stillness")) { err(p, "You are stunned."); return; }
        if (a.gcd() && now < L.gcdUntil) { err(p, "Ability is not ready yet."); return; }
        if (L.cooldowns.getOrDefault(a.id(), 0L) > now) { err(p, "Ability is not ready yet."); return; }
        LivingEntity tgt = resolveTarget(p, L, a);
        if (tgt == null) return;
        if (!requirementsMet(p, L, a, tgt)) return;
        if (L.resource < cost(d, a)) { err(p, "Not enough " + d.calling.resource.displayName.toLowerCase() + "."); return; }
        if (a.gcd()) L.gcdUntil = now + (d.calling.resource == Calling.Resource.ENERGY ? GCD_ENERGY : GCD);
        dev.saintsandsins.prof.Mounts.dismount(p);
        if (castTime(d, a) > 0) {
            L.pushbacks = 0;
            L.cast = new Cast(a, null, tgt.getId(), now, now + Math.round(castTime(d, a) * 20 / (1 + L.stats.haste / 100.0)), p.getPos());
            Rpg.syncSoon(p);
            return;
        }
        execute(p, d, L, a, tgt);
    }

    // ------------------------------------------------------------------ capstone test (op command)

    private record CapTest(String ability, LivingEntity target, float hp0) {}
    private static final List<CapTest> CAPTESTS = new ArrayList<>();

    private static String auraText(LivingEntity e) {
        StringBuilder b = new StringBuilder();
        for (Aura au : auras(e)) b.append(au.type).append(":").append(au.id)
                .append(au.stats != null ? au.stats.toString() : "").append(au.absorb > 0 ? " absorb=" + Math.round(au.absorb) : "")
                .append(au.amount > 0 ? " amt=" + Math.round(au.amount) : "").append(au.leech > 0 ? " leech=" + au.leech : "").append(" ");
        return b.toString().trim();
    }

    /** Casts every talent capstone at a fresh target and logs what happened; "report" logs the targets again later. */
    public static void capTest(ServerPlayerEntity p, boolean report) {
        RpgData d = Rpg.data(p);
        Live L = live(p);
        if (report) {
            for (CapTest c : CAPTESTS) dev.saintsandsins.SaintsAndSins.LOG.info("captest-report {} target hp {} -> {} alive={} auras=[{}]",
                    c.ability(), c.hp0(), c.target().getHealth(), c.target().isAlive(), auraText(c.target()));
            dev.saintsandsins.SaintsAndSins.LOG.info("captest-report player hp {} auras=[{}]", p.getHealth(), auraText(p));
            for (CapTest c : CAPTESTS) c.target().discard();
            CAPTESTS.clear();
            return;
        }
        Calling oldCalling = d.calling;
        Map<String, Integer> oldTalents = new java.util.LinkedHashMap<>(d.talents);
        ServerWorld w = p.getServerWorld();
        int k = 0;
        for (AbilityDef a : RpgContent.ABILITIES.values()) {
            if (!a.json().has("talent")) continue;
            Talents.TalentDef grant = null;
            for (Talents.TalentDef t : Talents.ALL.values()) if (a.id().equals(t.grants())) grant = t;
            Calling c = Calling.byId(a.json().get("calling").getAsString());
            d.calling = c;
            d.talents.clear();
            if (grant != null) d.talents.put(grant.id(), 1);
            boolean knows = Talents.knows(d, a);
            AURAS.remove(p);
            L.resource = 1000; L.cooldowns.clear(); L.gcdUntil = 0; L.cast = null;
            var z = net.minecraft.entity.EntityType.HUSK.create(w);
            Vec3d look = Vec3d.fromPolar(0, p.getYaw()).multiply(3);
            Vec3d side = Vec3d.fromPolar(0, p.getYaw() + 90).multiply((k - 7) * 1.5);
            z.refreshPositionAndAngles(p.getX() + look.x + side.x, p.getY(), p.getZ() + look.z + side.z, 0, 0);
            z.setAiDisabled(true);
            z.getAttributeInstance(net.minecraft.entity.attribute.EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(500);
            z.setHealth(500);
            w.spawnEntity(z);
            k++;
            L.targetId = z.getId();
            if (a.has("combo")) { L.combo = 0; L.comboTarget = z.getId(); }
            p.setHealth(p.getMaxHealth() / 2);
            boolean self = !a.target().equals("enemy");
            LivingEntity tgt = self ? p : z;
            float php = p.getHealth(), zhp = z.getHealth();
            Vec3d zv = z.getVelocity();
            String err = null;
            try { execute(p, d, L, a, tgt); } catch (Exception ex) { err = ex.toString(); }
            dev.saintsandsins.SaintsAndSins.LOG.info("captest {} ({}, talent {} knows={} cost={} cast={}) target hp {} -> {} | player hp {} -> {} | combo={} | knock={} | resource left {} | cd={} | player auras=[{}] | target auras=[{}]{}",
                    a.id(), c.id, grant == null ? "NONE" : grant.id(), knows, cost(d, a), castTime(d, a), zhp, z.getHealth(), php, p.getHealth(), L.combo,
                    String.format("%.2f", z.getVelocity().subtract(zv).horizontalLength()), Math.round(L.resource),
                    L.cooldowns.getOrDefault(a.id(), 0L) - w.getTime(), auraText(p), auraText(z), err == null ? "" : " ERROR " + err);
            CAPTESTS.add(new CapTest(a.id(), z, 500));
        }
        AURAS.remove(p);
        d.calling = oldCalling;
        d.talents.clear(); d.talents.putAll(oldTalents);
        L.resource = 0; L.cooldowns.clear();
    }

    /** An ability's cost and cast time after talents. */
    public static int cost(RpgData d, AbilityDef a) { return (int) Math.max(0, Math.round(a.cost() + Talents.mod(d.talents, a, "cost"))); }
    public static double castTime(RpgData d, AbilityDef a) { return Math.max(0, a.cast() + Talents.mod(d.talents, a, "cast")); }

    /** Called every tick for a player casting: moving interrupts, finishing applies. */
    static final int QUEUE_TICKS = 8;

    /** Fires a queued ability once nothing stands in its way (dropped if it waited a second). */
    static void tickQueue(ServerPlayerEntity p, RpgData d, Live L) {
        if (L.queued == null) return;
        long now = p.getWorld().getTime();
        if (now - L.queuedAt > 20) { L.queued = null; return; }
        AbilityDef a = RpgContent.ABILITIES.get(L.queued);
        if (a == null) { L.queued = null; return; }
        if (L.cast != null || (a.gcd() && now < L.gcdUntil) || L.cooldowns.getOrDefault(a.id(), 0L) > now) return;
        String id = L.queued;
        L.queued = null;
        cast(p, d, id, L.queuedTarget);
    }

    static void tickCast(ServerPlayerEntity p, RpgData d, Live L) {
        Cast c = L.cast;
        if (c == null) return;
        long now = p.getWorld().getTime();
        double mx = p.getX() - c.from().x, mz = p.getZ() - c.from().z;
        if (p.isDead() || mx * mx + mz * mz > 0.04 || p.getY() - c.from().y > 0.4 || hasAura(p, "stun")) {   // walking or jumping interrupts; falling a step does not
            L.cast = null;
            err(p, "Interrupted");
            Rpg.syncSoon(p);
            return;
        }
        if (now < c.end()) return;
        L.cast = null;
        if (c.itemUse() != null) { Rpg.finishItemCast(p, d, c.itemUse()); Rpg.syncSoon(p); return; }
        Entity t = p.getServerWorld().getEntityById(c.targetId());
        if (!(t instanceof LivingEntity tgt) || !tgt.isAlive()) { err(p, "Invalid target."); Rpg.syncSoon(p); return; }
        if (tgt != p && !inRange(p, tgt, c.ability().range())) { err(p, "Out of range."); Rpg.syncSoon(p); return; }
        if (L.resource < cost(d, c.ability())) { err(p, "Not enough " + d.calling.resource.displayName.toLowerCase() + "."); Rpg.syncSoon(p); return; }
        execute(p, d, L, c.ability(), tgt);
    }

    public static void startItemCast(ServerPlayerEntity p, String use, float seconds) {
        Live L = live(p);
        long now = p.getWorld().getTime();
        L.cast = new Cast(null, use, p.getId(), now, now + Math.round(seconds * 20), p.getPos());
        Rpg.syncSoon(p);
    }

    private static LivingEntity resolveTarget(ServerPlayerEntity p, Live L, AbilityDef a) {
        Entity t = L.targetId == -1 ? null : p.getServerWorld().getEntityById(L.targetId);
        switch (a.target()) {
            case "enemy" -> {
                if (!(t instanceof LivingEntity le) || !le.isAlive()) { err(p, "You have no target."); return null; }
                if (!isEnemy(p, le)) { err(p, "Invalid target."); return null; }
                if (!inRange(p, le, a.range())) { err(p, "Out of range."); return null; }
                if (a.melee() && !facing(p, le)) { err(p, "You are facing the wrong way!"); return null; }
                if (!p.canSee(le)) { err(p, "Target not in line of sight."); return null; }
                return le;
            }
            case "friendly" -> {
                if (t instanceof PlayerEntity pl && pl.isAlive() && inRange(p, pl, a.range() > 0 ? a.range() : 30)) return pl;
                return p;
            }
            default -> { return p; }
        }
    }

    /** "arrow" for bows and crossbows, "bullet" for guns, "stone" for slings; null for wands and thrown weapons, which need none. */
    static String ammoKind(Stats st) {
        if (!st.hasRanged || st.wand || st.rangedKey == null) return null;
        return switch (st.rangedKey) { case "bow", "crossbow" -> "arrow"; case "gun" -> "bullet"; case "sling" -> "stone"; default -> null; };
    }

    /** The bag slot of the best ammunition of that kind you are high enough level to fire, or -1. */
    static int ammoSlot(ServerPlayerEntity p, String kind) {
        int lv = Rpg.data(p).level, best = -1;
        double bestDps = -1;
        for (int i : Bags.order(p)) {
            ItemDef d = RpgContent.def(Bags.get(p, i));
            if (d == null || !d.json().has("ammo") || !kind.equals(d.json().get("ammo").getAsString()) || d.req() > lv) continue;
            double dps = d.json().get("ammo_dps").getAsDouble();
            if (dps > bestDps) { bestDps = dps; best = i; }
        }
        return best;
    }

    private static boolean requirementsMet(ServerPlayerEntity p, Live L, AbilityDef a, LivingEntity tgt) {
        JsonObject req = a.json().has("requires") ? a.json().getAsJsonObject("requires") : null;
        if (a.has("finisher") && (L.combo <= 0 || L.comboTarget != tgt.getId())) { err(p, "That ability requires combo points."); return false; }
        if (a.has("ranged") && !L.stats.hasRanged) { err(p, "You need a ranged weapon equipped."); return false; }
        if (a.has("ranged") && ammoKind(L.stats) != null && ammoSlot(p, ammoKind(L.stats)) < 0) { err(p, "You have no " + (ammoKind(L.stats).equals("bullet") ? "shot" : "arrows") + "."); return false; }
        if (req == null) return true;
        if (req.has("target_below") && tgt.getHealth() / tgt.getMaxHealth() > req.get("target_below").getAsFloat()) {
            err(p, "Your target is not weak enough."); return false;
        }
        if (req.has("stealth") && req.get("stealth").getAsBoolean() && !hasAura(p, "stealth")) { err(p, "You must be stealthed."); return false; }
        if (req.has("out_of_combat") && inCombat(p)) { err(p, "You can't do that while in combat."); return false; }
        if (req.has("min_distance") && p.distanceTo(tgt) < req.get("min_distance").getAsFloat()) { err(p, "Target is too close."); return false; }
        return true;
    }

    static boolean isEnemy(ServerPlayerEntity p, LivingEntity e) {
        return e != p && !(e instanceof PlayerEntity) && !(e instanceof CorinthioNpcEntity) && !(e instanceof net.minecraft.entity.decoration.ArmorStandEntity);
    }

    static boolean inRange(ServerPlayerEntity p, LivingEntity e, float range) {
        if (range <= 0) return true;
        double r = range + e.getWidth() / 2 + 0.5;
        return p.squaredDistanceTo(e) <= r * r;
    }

    static boolean facing(LivingEntity p, Entity e) {
        Vec3d to = e.getPos().subtract(p.getPos()).multiply(1, 0, 1);
        if (to.lengthSquared() < 1) return true;
        Vec3d look = Vec3d.fromPolar(0, p.getYaw());
        return to.normalize().dotProduct(look) > 0;
    }

    /** Pays for and applies an ability. */
    private static void execute(ServerPlayerEntity p, RpgData d, Live L, AbilityDef a, LivingEntity tgt) {
        long now = p.getWorld().getTime();
        int cost = cost(d, a);
        L.resource -= cost;
        if (d.calling.resource == Calling.Resource.MANA && cost > 0) L.lastSpend = now;
        double cd = a.cooldown() + Talents.mod(d.talents, a, "cooldown");
        if (cd > 0) L.cooldowns.put(a.id(), now + Math.round(cd * 20));
        if (!a.json().has("keeps_stealth")) removeAuras(p, "stealth");
        Map<LivingEntity, Boolean> avoided = new IdentityHashMap<>();
        if (a.target().equals("enemy")) { L.lastCombat = now; p.lookAt(net.minecraft.command.argument.EntityAnchorArgumentType.EntityAnchor.EYES, tgt.getEyePos()); }
        for (JsonObject fx : a.effects()) {
            List<LivingEntity> targets;
            if (fx.has("radius")) {
                float r = fx.get("radius").getAsFloat();
                boolean aroundTarget = fx.has("around") && fx.get("around").getAsString().equals("target");
                LivingEntity center = aroundTarget ? tgt : p;
                boolean friendly = fx.has("friendly") && fx.get("friendly").getAsBoolean();
                targets = p.getServerWorld().getEntitiesByClass(LivingEntity.class, center.getBoundingBox().expand(r),
                        e -> e.isAlive() && e.squaredDistanceTo(center) <= r * r
                                && (friendly ? e instanceof PlayerEntity : isEnemy(p, e) && (e instanceof Monster || e == tgt || e instanceof MobEntity mb && mb.getTarget() == p)));
            } else targets = List.of(fx.has("self") && fx.get("self").getAsBoolean() ? p : tgt);
            for (LivingEntity t : targets) {
                if (t != p && isEnemy(p, t) && avoided.computeIfAbsent(t, x -> avoids(p, d, L, a, x))) continue;
                effect(p, d, L, a, fx, t);
            }
        }
        if (a.has("ranged")) L.cooldowns.put(a.id(), now + Math.round(L.stats.rSpeed * 20 / (1 + L.stats.haste / 100.0)));
        sound(p, a);
        Rpg.syncSoon(p);
    }

    private static void sound(ServerPlayerEntity p, AbilityDef a) {
        SoundEvent s = switch (a.school()) {
            case "fire" -> SoundEvents.ITEM_FIRECHARGE_USE;
            case "frost" -> SoundEvents.BLOCK_GLASS_BREAK;
            case "shadow" -> SoundEvents.ENTITY_WITHER_SHOOT;
            case "nature" -> SoundEvents.BLOCK_AZALEA_LEAVES_BREAK;
            case "holy" -> SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME;
            case "arcane" -> SoundEvents.BLOCK_ENCHANTMENT_TABLE_USE;
            default -> SoundEvents.ENTITY_PLAYER_ATTACK_STRONG;
        };
        p.getServerWorld().playSound(null, p.getX(), p.getY(), p.getZ(), s, SoundCategory.PLAYERS, 0.8f, 0.9f + RNG.nextFloat() * 0.2f);
    }

    private static int i(JsonObject o, String k, int d) { return o.has(k) ? o.get(k).getAsInt() : d; }
    private static float f(JsonObject o, String k, float d) { return o.has(k) ? o.get(k).getAsFloat() : d; }
    private static String s(JsonObject o, String k, String d) { return o.has(k) ? o.get(k).getAsString() : d; }

    private static void effect(ServerPlayerEntity p, RpgData d, Live L, AbilityDef a, JsonObject fx, LivingEntity t) {
        Stats st = L.stats;
        long now = p.getWorld().getTime();
        String type = s(fx, "type", "");
        double rk = a.rankMultAt(Talents.rank(d, a));
        double dm = 1 + Talents.mod(d.talents, a, "damage") / 100, hm = 1 + Talents.mod(d.talents, a, "heal") / 100;
        double xc = Talents.mod(d.talents, a, "crit");
        switch (type) {
            case "weapon" -> {
                double dmg = (st.wMin + RNG.nextDouble() * (st.wMax - st.wMin) + st.apVs(t) * (st.hasWeapon ? st.baseSpeed : 2.0) / 56.0)
                        * f(fx, "mult", 1) + f(fx, "bonus", 0) * rk;
                dealPhysical(p, t, (float) (dmg * dm), st.critMelee + xc);
                procs(p, t, st);
            }
            case "ranged" -> {
                double dmg = st.rMin + RNG.nextDouble() * (st.rMax - st.rMin);
                // bows and crossbows fire arrows, guns fire shot: each shot uses one and adds its damage per second
                String kind = ammoKind(st);
                if (kind != null) {
                    int slot = ammoSlot(p, kind);
                    if (slot < 0) { err(p, "You have no " + (kind.equals("bullet") ? "shot" : "arrows") + "."); return; }
                    net.minecraft.item.ItemStack ammo = Bags.get(p, slot);
                    dmg += RpgContent.def(ammo).json().get("ammo_dps").getAsDouble() * st.rSpeed;
                    ammo.decrement(1);
                    Rpg.syncSoon(p);
                }
                rangedFx(p, t, st);
                if (st.wand) {
                    dmg += f(fx, "coef", 0) * st.spVs(t, a.patron());
                    boolean crit = RNG.nextDouble() * 100 < st.critSpell;
                    dealMagic(p, t, (float) (crit ? dmg * 1.5 : dmg), null, crit);
                } else dealPhysical(p, t, (float) ((dmg + st.rap * st.rSpeed / 56.0) * f(fx, "mult", 1) + f(fx, "bonus", 0) * rk), st.critMelee + xc);
            }
            case "damage" -> {
                double dmg = (f(fx, "min", 1) + RNG.nextDouble() * (f(fx, "max", 1) - f(fx, "min", 1))) * rk + f(fx, "coef", 0) * st.spVs(t, a.patron())
                        + f(fx, "ap_coef", 0) * st.apVs(t);
                dmg *= dm;
                boolean crit = RNG.nextDouble() * 100 < (a.school().equals("physical") ? st.critMelee : st.critSpell) + xc;
                if (crit) dmg *= 1.5;
                if (a.school().equals("physical")) dealPhysical(p, t, (float) dmg, -1);
                else dealMagic(p, t, (float) dmg, null, crit);
                if (a.school().equals("fire")) t.setOnFireFor(3);
                particles(p, t, a.school());
            }
            case "dot", "hot" -> {
                Aura au = new Aura(a.id(), a.name(), a.icon(), type);
                au.source = p.getUuid();
                au.interval = Math.round(f(fx, "interval", 3) * 20);
                int ticks = i(fx, "ticks", 4);
                au.end = now + (long) au.interval * ticks;
                au.next = now + au.interval;
                au.amount = (f(fx, "per_tick", 1) * rk + f(fx, "coef", 0) * st.spFor(a.patron()) + f(fx, "ap_coef", 0) * st.ap) * (type.equals("hot") ? hm : dm);
                au.leech = f(fx, "leech", 0);
                au.debuff = type.equals("dot");
                addAura(t, au);
                particles(p, t, a.school());
            }
            case "heal" -> {
                double h = (f(fx, "min", 1) + RNG.nextDouble() * (f(fx, "max", 1) - f(fx, "min", 1))) * rk + f(fx, "coef", 0) * st.spFor(a.patron());
                h *= hm;
                boolean crit = RNG.nextDouble() * 100 < st.critSpell + xc;
                heal(p, t, (float) (crit ? h * 1.5 : h), crit);
                particles(p, t, "heal");
            }
            case "absorb" -> {
                Aura au = new Aura(a.id(), a.name(), a.icon(), "absorb");
                au.source = p.getUuid();
                au.end = now + Math.round(f(fx, "duration", 15) * 20);
                au.absorb = (f(fx, "amount", 5) * rk + f(fx, "coef", 0) * st.spFor(a.patron()) + f(fx, "ap_coef", 0) * st.ap) * hm;
                addAura(t, au);
            }
            case "stun", "root", "slow", "fear", "stillness", "stealth", "sprint" -> {
                if (!type.equals("stealth") && !type.equals("sprint") && t instanceof PlayerEntity && t != p) return;
                Aura au = new Aura(a.id(), a.name(), a.icon(), type);
                au.source = p.getUuid();
                au.end = now + Math.round(f(fx, "duration", 3) * 20);
                au.debuff = !type.equals("stealth") && !type.equals("sprint");
                addAura(t, au);
                if (type.equals("stealth")) clearAggro(p, 32);
            }
            case "buff" -> {
                List<LivingEntity> who = new ArrayList<>();
                if (fx.has("party") && fx.get("party").getAsBoolean())
                    who.addAll(p.getServerWorld().getEntitiesByClass(PlayerEntity.class, p.getBoundingBox().expand(30), PlayerEntity::isAlive));
                else who.add(t);
                for (LivingEntity w : who) {
                    Aura au = new Aura(a.id(), a.name(), a.icon(), "buff");
                    au.source = p.getUuid();
                    au.end = now + Math.round(f(fx, "duration", 120) * 20);
                    au.stats = new HashMap<>();
                    for (var e : fx.getAsJsonObject("stats").entrySet()) au.stats.put(e.getKey(), e.getValue().getAsInt());
                    addAura(w, au);
                    if (w instanceof ServerPlayerEntity sp) Rpg.refreshStats(sp);
                }
            }
            case "combo" -> addCombo(L, t, i(fx, "add", 1));
            case "finisher" -> {
                int cp = L.comboTarget == t.getId() ? L.combo : 0;
                L.combo = 0; L.comboTarget = -1;
                double amount = ((f(fx, "base", 1) + f(fx, "per_combo", 1) * cp) * rk + f(fx, "ap_coef", 0) * st.ap * cp) * dm;
                if (s(fx, "kind", "damage").equals("dot")) {
                    Aura au = new Aura(a.id(), a.name(), a.icon(), "dot");
                    au.source = p.getUuid(); au.interval = 40; au.debuff = true;
                    int ticks = 2 + cp * 2;
                    au.end = now + 40L * ticks; au.next = now + 40; au.amount = amount / ticks;
                    addAura(t, au);
                } else dealPhysical(p, t, (float) amount, st.critMelee + xc);
                if (fx.has("stun_per_combo")) {
                    Aura au = new Aura(a.id() + "_stun", a.name(), a.icon(), "stun");
                    au.source = p.getUuid(); au.debuff = true;
                    au.end = now + Math.round(f(fx, "stun_per_combo", 1) * cp * 20);
                    addAura(t, au);
                }
            }
            case "charge" -> {
                Vec3d to = t.getPos().subtract(p.getPos()).multiply(1, 0, 1);
                double len = to.length();
                if (len > 2) {
                    Vec3d dest = p.getPos().add(to.normalize().multiply(len - 1.6));
                    p.requestTeleport(dest.x, t.getY(), dest.z);
                    p.getServerWorld().spawnParticles(ParticleTypes.CLOUD, p.getX(), p.getY() + 0.2, p.getZ(), 12, 0.4, 0.1, 0.4, 0.05);
                }
            }
            case "blink" -> {
                float dist = f(fx, "distance", 8);
                Vec3d dir = Vec3d.fromPolar(0, p.getYaw());
                Vec3d dest = p.getPos();
                for (float k = 0.5f; k <= dist; k += 0.5f) {
                    Vec3d c = p.getPos().add(dir.multiply(k));
                    if (!p.getServerWorld().isSpaceEmpty(p, p.getBoundingBox().offset(c.subtract(p.getPos())))) break;
                    dest = c;
                }
                p.getServerWorld().spawnParticles(ParticleTypes.PORTAL, p.getX(), p.getY() + 1, p.getZ(), 30, 0.3, 0.6, 0.3, 0.5);
                p.requestTeleport(dest.x, dest.y, dest.z);
            }
            case "leap" -> {
                // a running leap or a back-flip away (direction: forward, back), never taking fall damage on the landing
                Vec3d look = Vec3d.fromPolar(0, p.getYaw());
                double pw = f(fx, "power", 1.0f) * (s(fx, "dir", "forward").equals("back") ? -1 : 1);
                p.setVelocity(look.x * pw, f(fx, "up", 0.45f), look.z * pw);
                p.velocityModified = true;
                p.fallDistance = 0;
                L.safeFall = now + 60;
                p.getServerWorld().spawnParticles(ParticleTypes.CLOUD, p.getX(), p.getY() + 0.1, p.getZ(), 10, 0.3, 0.05, 0.3, 0.03);
            }
            case "knockback" -> {
                Vec3d v = t.getPos().subtract(p.getPos());
                knock(t, f(fx, "strength", 1.2f), v.x, v.z);
            }
            case "gain" -> L.resource = Math.min(L.stats.maxMana, L.resource + f(fx, "amount", 10)
                    * (d.calling != null && d.calling.resource == Calling.Resource.FAITH ? L.stats.faithRate() : 1));   // a prayer means more from one who believes it
            case "life_tap" -> {
                float hp = p.getMaxHealth() * f(fx, "health", 0.15f);
                p.setHealth(Math.max(1, p.getHealth() - hp));
                L.resource = Math.min(L.stats.maxMana, L.resource + hp * f(fx, "mana", 3) + st.spFor(a.patron()));
                fct(p, p, "-" + Math.round(hp), 0xFF6060, false);
            }
            case "cleanse" -> { removeAuras(t, "dot"); removeAuras(t, "slow"); removeAuras(t, "root"); }
            default -> {}
        }
    }

    static void addCombo(Live L, LivingEntity t, int n) {
        if (L.comboTarget != t.getId()) { L.combo = 0; L.comboTarget = t.getId(); }
        L.combo = Math.min(5, L.combo + n);
    }

    private static void clearAggro(ServerPlayerEntity p, double r) {
        for (MobEntity m : p.getServerWorld().getEntitiesByClass(MobEntity.class, p.getBoundingBox().expand(r), m -> m.getTarget() == p))
            m.setTarget(null);
    }

    private static void particles(ServerPlayerEntity p, LivingEntity t, String school) {
        var type = switch (school) {
            case "fire" -> ParticleTypes.FLAME; case "frost" -> ParticleTypes.SNOWFLAKE; case "shadow" -> ParticleTypes.SQUID_INK;
            case "nature" -> ParticleTypes.COMPOSTER; case "holy" -> ParticleTypes.END_ROD; case "arcane" -> ParticleTypes.ENCHANT;
            case "heal" -> ParticleTypes.HAPPY_VILLAGER; default -> ParticleTypes.CRIT;
        };
        p.getServerWorld().spawnParticles(type, t.getX(), t.getY() + t.getHeight() * 0.6, t.getZ(), 14, 0.3, 0.4, 0.3, 0.02);
    }

    // ------------------------------------------------------------------ attack tables (the classic MMO rules)

    public enum Outcome {
        MISS("Miss"), DODGE("Dodge"), PARRY("Parry"), GLANCE("Glancing"), BLOCK("Block"), CRIT("Crit"), CRUSH("Crushing"), HIT("Hit"), RESIST("Resist");
        public final String label;
        Outcome(String l) { label = l; }
    }

    public static boolean isUndead(LivingEntity e) { return e.getType().isIn(net.minecraft.registry.tag.EntityTypeTags.UNDEAD); }

    static int levelOf(LivingEntity e) {
        if (e instanceof ServerPlayerEntity sp) return Rpg.data(sp).level;
        if (e instanceof MobEntity m) return MobLevels.level(m);
        return 1;
    }

    /**
     * A player's melee swing against a mob, one roll down the table: miss, dodge, parry (only from the front, and
     * only monsters parry), glancing (auto-attacks only), crit, hit. Every point of the target's defense (5 per level)
     * above your weapon skill adds 0.1% miss (0.2% past 10 points), 0.1% dodge and parry, and takes 0.04% crit.
     */
    static Outcome meleeRoll(ServerPlayerEntity p, LivingEntity t, int skill, double hit, double crit, boolean special) {
        return meleeRoll(levelOf(t), t instanceof Monster && facing(t, p), skill, hit, crit, special);
    }

    public static Outcome meleeRoll(int tLevel, boolean canParry, int skill, double hit, double crit, boolean special) {
        int diff = 5 * tLevel - skill;
        double miss = 5 + (diff > 10 ? 1 + diff * 0.2 : diff * 0.1) - hit;
        double dodge = 5 + diff * 0.1;
        double parry = canParry ? 5 + diff * 0.1 : 0;
        double glance = special ? 0 : 10 + diff * 2;
        double cr = crit - Math.max(0, diff) * 0.04;
        double r = RNG.nextDouble() * 100, acc = 0;
        if (r < (acc += Math.max(0, miss))) return Outcome.MISS;
        if (r < (acc += Math.max(0, dodge))) return Outcome.DODGE;
        if (r < (acc += Math.max(0, parry))) return Outcome.PARRY;
        if (r < (acc += Math.max(0, glance))) return Outcome.GLANCE;
        if (!special && r < acc + Math.max(0, cr)) return Outcome.CRIT;
        return Outcome.HIT;
    }

    /** How much of a glancing blow lands: about 95% against your own level, less as the skill gap grows. */
    static float glance(int skill, LivingEntity t) {
        int diff = 5 * levelOf(t) - skill;
        double lo = MathHelper.clamp(1.3 - 0.05 * diff, 0.01, 0.91), hi = MathHelper.clamp(1.2 - 0.03 * diff, 0.2, 0.99);
        return (float) (lo + RNG.nextDouble() * Math.max(0, hi - lo));
    }

    /** Spell hit: 96% against your own level, 95/94% at +1/+2, then 11% less per level; never better than 99%. */
    static boolean spellMisses(int casterLevel, LivingEntity t, double spellHit) { return spellMisses(casterLevel, levelOf(t), spellHit); }

    public static boolean spellMisses(int casterLevel, int targetLevel, double spellHit) {
        int d = targetLevel - casterLevel;
        double miss = d <= 2 ? Math.max(1, 4 + d) : 6 + (d - 2) * 11;
        return RNG.nextDouble() * 100 < Math.max(1, miss - spellHit);
    }

    /** Does a hostile ability fail to land on this target? Shows Miss, Dodge, Parry or Resist. */
    private static boolean avoids(ServerPlayerEntity p, RpgData d, Live L, AbilityDef a, LivingEntity t) {
        Stats st = L.stats;
        boolean ranged = a.has("ranged");
        Outcome o;
        if (ranged && st.wand) o = spellMisses(d.level, t, st.spellHit) ? Outcome.RESIST : Outcome.HIT;
        else if (a.school().equals("physical") && ranged) {
            int diff = 5 * levelOf(t) - st.rangedSkill;
            double miss = 5 + (diff > 10 ? 1 + diff * 0.2 : diff * 0.1) - st.hit;
            o = RNG.nextDouble() * 100 < Math.max(0, miss) ? Outcome.MISS : Outcome.HIT;
        } else if (a.school().equals("physical")) o = meleeRoll(p, t, st.weaponSkill, st.hit, 0, true);
        else o = spellMisses(d.level, t, st.spellHit) ? Outcome.RESIST : Outcome.HIT;
        if (o == Outcome.HIT) {
            if (a.school().equals("physical") || ranged) skillUp(p, d, ranged ? st.rangedKey : st.skillKey);
            return false;
        }
        fct(p, t, o.label, 0xFFFFFF, false);
        return true;
    }

    /** A chance to raise a weapon or defense skill, with the classic message. */
    static void skillUp(ServerPlayerEntity p, RpgData d, String key) {
        Durability.onSkillUse(p, d, key);
        if (key == null || !d.trySkillUp(key, RNG)) return;
        Live L = live(p);
        if (key.equals("defense")) L.stats.defense++;
        else if (key.equals(L.stats.skillKey)) L.stats.weaponSkill++;
        else if (key.equals(L.stats.rangedKey)) L.stats.rangedSkill++;
        int v = d.skills.get(key);
        p.getServer().execute(() -> p.sendMessage(net.minecraft.text.Text.literal("Your skill in " + ItemDef.skillName(key) + " has increased to " + v + ".").withColor(0x5B8CFF), false));
    }

    /**
     * A mob's attack on a player, one roll: miss, dodge, parry, block (these three only from the front; arrows
     * cannot be parried), crit, crushing blow (mobs 15+ skill above your defense), hit. Magic is resisted instead:
     * each point of a school's resistance stops on average 0.75 / (5 × attacker level) of it.
     */
    static float defend(ServerPlayerEntity vp, Live L, DamageSource src, Entity attacker, float amount) {
        Stats st = L.stats;
        RpgData d = Rpg.data(vp);
        int school = schoolOf(src);
        if (school >= 0) {
            int lv = attacker instanceof LivingEntity al ? levelOf(al) : d.level;
            // a creature's spell misses as a player's does: 4% at the same level, 5% and 6% one and two below you, then 11% more a level
            if (attacker instanceof LivingEntity && !(attacker instanceof PlayerEntity)) {
                int diff = d.level - lv;
                double miss = diff <= 0 ? Math.max(1, 4 + diff) : diff <= 2 ? 4 + diff : 6 + (diff - 2) * 11;
                if (RNG.nextDouble() * 100 < miss) { fct(vp, vp, Outcome.RESIST.label, 0xFFFFFF, false); return 0; }
            }
            double red = Math.min(0.75, 0.75 * st.res[school] / (5.0 * Math.max(1, lv)));
            if (red > 0) amount *= (float) (1 - Math.min(1, red * (0.5 + RNG.nextDouble())));
            return Math.max(0, amount);
        }
        if (!(attacker instanceof LivingEntity al) || attacker instanceof PlayerEntity || src.isIn(net.minecraft.registry.tag.DamageTypeTags.IS_EXPLOSION))
            return amount;
        // armour: reduction = armour / (armour + 20 + 4.25 × attacker level), at most 75%
        amount *= (float) (1 - armorReduction(st.armor, levelOf(al)));
        int mobSkill = 5 * levelOf(al);
        int gap = st.defense - mobSkill;
        boolean front = facing(vp, al), arrow = src.isIn(net.minecraft.registry.tag.DamageTypeTags.IS_PROJECTILE);
        double lvAdj = gap * 0.04;   // your defense skill against the creature's weapon skill
        double miss = 5 + gap * 0.04, dodge = front ? st.dodge + lvAdj : 0, parry = front && !arrow && st.parry > 0 ? st.parry + lvAdj : 0;
        double block = front && st.block > 0 ? st.block + lvAdj : 0;
        double crit = 5 - gap * 0.04, crush = -gap >= 15 && !arrow ? -gap * 2 - 15 : 0;
        skillUp(vp, d, "defense");
        double r = RNG.nextDouble() * 100, acc = 0;
        Outcome o = Outcome.HIT;
        if (r < (acc += Math.max(0, miss))) o = Outcome.MISS;
        else if (r < (acc += Math.max(0, dodge))) o = Outcome.DODGE;
        else if (r < (acc += Math.max(0, parry))) o = Outcome.PARRY;
        else if (r < (acc += Math.max(0, block))) o = Outcome.BLOCK;
        else if (r < (acc += Math.max(0, crit))) o = Outcome.CRIT;
        else if (r < acc + Math.max(0, crush)) o = Outcome.CRUSH;
        switch (o) {
            case MISS, DODGE, PARRY -> { fct(vp, vp, o.label, 0xFFFFFF, false); return 0; }
            case BLOCK -> {
                float stop = (float) (st.blockValue * 0.05);
                fct(vp, vp, "Block " + Math.round(Math.min(amount, stop) * 10) / 10.0, 0xFFFFFF, false);
                return Math.max(0, amount - stop);
            }
            case CRIT -> amount *= 2;
            case CRUSH -> amount *= 1.5f;
            default -> {}
        }
        // a blow from behind can leave you Dazed: slowed for 4 sec, likelier from a creature above your level
        if (!front && !arrow && RNG.nextDouble() < Math.min(0.6, 0.2 + 0.04 * Math.max(0, levelOf(al) - d.level))) {
            Aura dz = new Aura("dazed", "Dazed", "minecraft:feather", "slow");
            dz.end = vp.getWorld().getTime() + 80;
            dz.debuff = true;
            dz.source = al.getUuid();
            addAura(vp, dz);
        }
        return amount;
    }

    /** A deliberate shove (abilities): ignores knockback resistance, which every creature and player has against ordinary blows. */
    public static void knock(LivingEntity t, double strength, double dx, double dz) {
        net.minecraft.util.math.Vec3d d = new net.minecraft.util.math.Vec3d(dx, 0, dz);
        if (d.lengthSquared() < 1e-6) return;
        d = d.normalize().multiply(strength);
        t.setVelocity(t.getVelocity().multiply(0.5).add(d.x, t.isOnGround() ? Math.min(0.4, 0.1 + strength * 0.3) : 0, d.z));
        t.velocityModified = true;
    }

    public static double armorReduction(int armor, int attackerLevel) {
        return Math.min(0.75, Math.max(0, armor) / (armor + 20.0 + 4.25 * Math.max(1, attackerLevel)));
    }

    /** The resistance school of incoming damage (fire frost nature shadow arcane), or -1 for physical. */
    static int schoolOf(DamageSource src) {
        if (src.isIn(net.minecraft.registry.tag.DamageTypeTags.IS_FIRE)) return 0;
        if (src.isIn(net.minecraft.registry.tag.DamageTypeTags.IS_FREEZING)) return 1;
        if (src.isIn(net.minecraft.registry.tag.DamageTypeTags.IS_LIGHTNING)) return 2;
        if (src.isOf(DamageTypes.WITHER) || src.isOf(DamageTypes.WITHER_SKULL)) return 3;
        if (src.isOf(DamageTypes.MAGIC) || src.isOf(DamageTypes.INDIRECT_MAGIC) || src.isOf(DamageTypes.DRAGON_BREATH) || src.isOf(DamageTypes.SONIC_BOOM)) return 4;
        return -1;
    }

    /** "Chance on hit" effects of the main-hand weapon. */
    static void procs(ServerPlayerEntity p, LivingEntity t, Stats st) {
        if (st.mainDef == null || !st.mainDef.json().has("proc") || !t.isAlive()) return;
        JsonObject pr = st.mainDef.json().getAsJsonObject("proc");
        // a "ppm" proc fires that many times a minute on average, whatever the weapon speed
        double chance = pr.has("ppm") ? pr.get("ppm").getAsDouble() * st.baseSpeed / 60.0 : f(pr, "chance", 5) / 100.0;
        if (RNG.nextDouble() >= chance) return;
        double amt = f(pr, "min", 1) + RNG.nextDouble() * (f(pr, "max", 1) - f(pr, "min", 1));
        switch (s(pr, "type", "damage")) {
            case "damage" -> { dealMagic(p, t, (float) amt, null, false); particles(p, t, s(pr, "school", "arcane")); }
            case "drain" -> { float done = dealMagic(p, t, (float) amt, null, false); heal(p, p, done, false); }
            case "heal" -> heal(p, p, (float) amt, false);
            case "buff" -> {
                Aura au = new Aura(st.mainDef.id() + "_proc", s(pr, "name", st.mainDef.name()), st.mainDef.base(), "buff");
                au.end = p.getWorld().getTime() + Math.round(f(pr, "duration", 10) * 20);
                au.stats = new HashMap<>();
                for (var e : pr.getAsJsonObject("stats").entrySet()) au.stats.put(e.getKey(), e.getValue().getAsInt());
                addAura(p, au);
                Rpg.refreshStats(p);
            }
            case "stun" -> {
                Aura au = new Aura(st.mainDef.id() + "_proc", s(pr, "name", "Stunned"), st.mainDef.base(), "stun");
                au.debuff = true; au.source = p.getUuid();
                au.end = p.getWorld().getTime() + Math.round(f(pr, "duration", 2) * 20);
                addAura(t, au);
            }
            default -> {}
        }
    }

    /** A shot's trail and sound. */
    private static void rangedFx(ServerPlayerEntity p, LivingEntity t, Stats st) {
        ServerWorld w = p.getServerWorld();
        Vec3d a = p.getEyePos(), b = t.getPos().add(0, t.getHeight() * 0.6, 0);
        int n = (int) Math.min(40, a.distanceTo(b) * 2);
        for (int i = 1; i < n; i++) {
            Vec3d q = a.lerp(b, i / (double) n);
            w.spawnParticles(st.wand ? ParticleTypes.WITCH : ParticleTypes.CRIT, q.x, q.y, q.z, 1, 0, 0, 0, 0);
        }
        var snd = st.wand ? SoundEvents.ENTITY_EVOKER_CAST_SPELL : "gun".equals(st.rangedKey) ? SoundEvents.ENTITY_FIREWORK_ROCKET_BLAST
                : "crossbow".equals(st.rangedKey) ? SoundEvents.ITEM_CROSSBOW_SHOOT : "sling".equals(st.rangedKey) ? SoundEvents.ENTITY_SNOWBALL_THROW : SoundEvents.ENTITY_ARROW_SHOOT;
        w.playSound(null, p.getX(), p.getY(), p.getZ(), snd, SoundCategory.PLAYERS, 0.8f, 1f);
    }

    // ------------------------------------------------------------------ dealing damage and healing

    /** True while an ability or aura deals damage, so the melee rules (weapon roll, crit) are not applied twice. */
    static boolean inAbility;

    static void dealPhysical(ServerPlayerEntity p, LivingEntity t, float amount, double critChance) {
        boolean crit = critChance >= 0 && RNG.nextDouble() * 100 < critChance;
        if (crit) amount *= 2;
        float before = t.getHealth();
        inAbility = true;
        try { t.timeUntilRegen = 0; t.damage(p.getDamageSources().playerAttack(p), amount); }
        finally { inAbility = false; }
        float dealt = Math.max(0, before - t.getHealth());
        if (dealt > 0 || !t.isAlive()) fct(p, t, Integer.toString(Math.max(1, Math.round(dealt))), crit ? 0xFFFF40 : 0xFFFFFF, crit);
        onDealt(p, dealt);
    }

    /** Spell, ritual and over-time damage: ignores armour. Returns the damage done. */
    static float dealMagic(ServerPlayerEntity p, LivingEntity t, float amount, String label, boolean crit) {
        float before = t.getHealth();
        inAbility = true;
        try {
            t.timeUntilRegen = 0;
            DamageSource src = p != null ? p.getDamageSources().indirectMagic(p, p) : t.getDamageSources().magic();
            t.damage(src, amount);
        } finally { inAbility = false; }
        float dealt = Math.max(0, before - t.getHealth());
        if (p != null) {
            if (dealt > 0) fct(p, t, Integer.toString(Math.max(1, Math.round(dealt))), crit ? 0xFFFF40 : 0xFFE080, crit);
            onDealt(p, dealt);
        }
        return dealt;
    }

    static void heal(ServerPlayerEntity src, LivingEntity t, float amount, boolean crit) {
        float before = t.getHealth();
        t.heal(amount);
        float done = t.getHealth() - before;
        if (src != null && t instanceof ServerPlayerEntity && done > 0) Encounters.onHeal(src, done);
        if (done > 0.05f) {
            if (src != null) fct(src, t, "+" + Math.max(1, Math.round(done)), 0x40FF40, crit);
            if (t instanceof ServerPlayerEntity tp && tp != src) fct(tp, t, "+" + Math.max(1, Math.round(done)), 0x40FF40, crit);
        }
    }

    private static void onDealt(ServerPlayerEntity p, float dealt) {
        if (p == null) return;
        Live L = live(p);
        L.lastCombat = p.getWorld().getTime();
    }

    /**
     * Every hit in a Corinthio world passes through here (from the damage mixin) before armour: mob level scaling,
     * the weapon roll and crits on auto-attacks, shields, Fury, and crowd control that breaks on damage.
     */
    public static float modifyDamage(LivingEntity victim, DamageSource src, float amount) {
        Entity attacker = src.getAttacker();
        // a creature's blow is set by its level (WowDamage), not by the Minecraft mob, the difficulty or its AI's swing rate
        if (attacker instanceof MobEntity mob && !(attacker instanceof CorinthioNpcEntity) && !WowDamage.mobAbility && !inAbility)
            amount = WowDamage.mobAttack(mob, src, amount);
        // no invulnerability frames against creatures: every swing in a pack lands, as in the classic game
        if (victim instanceof ServerPlayerEntity && attacker instanceof MobEntity) victim.timeUntilRegen = 0;
        // the world hurts by a share of your health
        if (victim instanceof ServerPlayerEntity ep && attacker == null && !inAbility && !WowDamage.mobAbility)
            amount = WowDamage.environment(ep, src, amount);
        // a player's auto-attack: roll the weapon and check for a critical strike
        if (attacker instanceof ServerPlayerEntity p && !inAbility && src.getSource() == p && src.isOf(DamageTypes.PLAYER_ATTACK)) {
            Live L = live(p);
            Stats st = L.stats;
            RpgData d = Rpg.data(p);
            L.lastCombat = p.getWorld().getTime();
            Outcome o = meleeRoll(p, victim, st.weaponSkill, st.hit, st.critMelee, false);
            if (o == Outcome.MISS || o == Outcome.DODGE || o == Outcome.PARRY) {
                removeAuras(p, "stealth");
                p.getServer().execute(() -> fct(p, victim, o.label, 0xFFFFFF, false));
                return 0;
            }
            double roll = st.wMin + RNG.nextDouble() * (st.wMax - st.wMin) + st.apVs(victim) * st.baseSpeed / 56.0;
            amount = (float) roll;   // the weapon roll alone: no Minecraft jump-crits, enchantments or half-charged swings
            if (o == Outcome.GLANCE) amount *= glance(st.weaponSkill, victim);
            boolean crit = o == Outcome.CRIT;
            if (crit) amount *= 2;
            skillUp(p, d, st.skillKey);
            p.getServer().execute(() -> procs(p, victim, st));
            if (d.calling != null && d.calling.resource == Calling.Resource.RAGE) L.resource = Math.min(100, L.resource + Math.max(2, amount * 2.5));
            else if (d.calling != null && d.calling.resource == Calling.Resource.FAITH) L.resource = (float) Math.min(L.stats.maxMana, L.resource + Math.max(1, amount * 1.2) * L.stats.faithRate());   // every blow struck for the cause renews a little Faith
            removeAuras(p, "stealth");
            float shown = amount;
            p.getServer().execute(() -> fct(p, victim, Integer.toString(Math.max(1, Math.round(shown))), crit ? 0xFFFF40 : 0xFFFFFF, crit));
        }
        // across a level gap a blow takes the share of health it would in the classic game
        if (amount > 0 && attacker instanceof MobEntity && !(attacker instanceof CorinthioNpcEntity) && victim instanceof ServerPlayerEntity)
            amount *= (float) WowDamage.gap(levelOf((LivingEntity) attacker), levelOf(victim));
        else if (amount > 0 && attacker instanceof ServerPlayerEntity && victim instanceof MobEntity && !(victim instanceof CorinthioNpcEntity))
            amount *= (float) WowDamage.gap(levelOf((LivingEntity) attacker), levelOf(victim));
        // creatures' armour against physical blows, by the same formula as players' (spells ignore it)
        if (attacker instanceof PlayerEntity && !(victim instanceof PlayerEntity) && !(victim instanceof CorinthioNpcEntity) && amount > 0
                && (src.isOf(DamageTypes.PLAYER_ATTACK) || src.isIn(net.minecraft.registry.tag.DamageTypeTags.IS_PROJECTILE)))
            amount *= (float) (1 - armorReduction(WowDamage.mobArmor(victim), attacker instanceof ServerPlayerEntity sp ? levelOf(sp) : levelOf(victim)));
        // being hit
        if (victim instanceof ServerPlayerEntity vp) {
            Live L = live(vp);
            L.lastCombat = vp.getWorld().getTime();
            Calling vc = Rpg.data(vp).calling;
            if (vc != null && vc.furyFromHits() > 0 && amount > 0) L.resource = Math.min(100, L.resource + amount * vc.furyFromHits());
            if (L.cast != null && attacker != null && L.cast.ability() == null) { L.cast = null; err(vp, "Interrupted"); }
            else if (L.cast != null && attacker != null && amount > 0 && L.pushbacks < 2) {   // pushback: 0.5 sec, twice per cast at most
                Cast c = L.cast;
                L.cast = new Cast(c.ability(), c.itemUse(), c.targetId(), c.start(), c.end() + 10, c.from());
                L.pushbacks++;
                Rpg.syncSoon(vp);
            }
            amount = defend(vp, L, src, attacker, amount);
            if (amount <= 0) return 0;
            removeAuras(vp, "food");
            removeAuras(vp, "stealth");
        }
        // crowd control that breaks on damage
        if (attacker instanceof PlayerEntity) removeAuras(victim, "stillness");
        if (attacker instanceof PlayerEntity && !inAbility) removeAuras(victim, "fear");
        // shields soak damage first
        List<Aura> l = AURAS.get(victim);
        if (l != null && amount > 0) for (Aura a : List.copyOf(l)) {
            if (!a.type.equals("absorb")) continue;
            double soak = Math.min(a.absorb, amount);
            a.absorb -= soak; amount -= (float) soak;
            if (victim instanceof ServerPlayerEntity vp && soak > 0) fct(vp, vp, "Absorb " + Math.round(soak), 0x9090FF, false);
            if (a.absorb <= 0.01) l.remove(a);
            if (amount <= 0) break;
        }
        return Math.max(0, Encounters.incoming(victim, src, amount));
    }

    public static boolean inCombat(ServerPlayerEntity p) { return p.getWorld().getTime() - live(p).lastCombat < 100; }

    // ------------------------------------------------------------------ messages to the client

    public static void err(ServerPlayerEntity p, String msg) {
        JsonObject j = new JsonObject();
        j.addProperty("t", msg);
        Net.ui(p, "err", j);
    }

    /** Floating combat text above an entity, for one player. */
    static void fct(ServerPlayerEntity p, Entity e, String text, int color, boolean crit) {
        JsonObject j = new JsonObject();
        j.addProperty("e", e.getId());
        j.addProperty("t", text);
        j.addProperty("c", color);
        j.addProperty("crit", crit);
        Net.ui(p, "fct", j);
    }

    static JsonArray aurasJson(LivingEntity e, long now) {
        JsonArray a = new JsonArray();
        for (Aura au : auras(e)) {
            JsonObject j = new JsonObject();
            j.addProperty("n", au.name);
            j.addProperty("i", au.icon);
            j.addProperty("l", Math.max(0, au.end - now));
            j.addProperty("d", au.debuff);
            if (au.type.equals("absorb")) j.addProperty("abs", Math.round(au.absorb));
            a.add(j);
        }
        return a;
    }

    static CorinthioState.PlayerData data(ServerPlayerEntity p) { return dev.saintsandsins.QuestService.data(p); }

    static float clamp(float v, float lo, float hi) { return MathHelper.clamp(v, lo, hi); }
}
