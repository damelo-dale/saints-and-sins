package dev.saintsandsins.rpg;

import dev.saintsandsins.SaintsAndSins;
import dev.saintsandsins.mixin.MobEntityAccessor;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.UnbreakableComponent;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.boss.BossBar;
import net.minecraft.entity.boss.ServerBossBar;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.Angerable;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.SlimeEntity;
import net.minecraft.entity.mob.ZombieEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.particle.SimpleParticleType;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.*;

/**
 * The creatures of an instance and how they fight, the classic-MMO way.
 * <pre>
 *  packs stand where they were placed and pull together; aggro radius = 10 + (their level − yours) blocks, 5 to 20
 *  threat: 1 per point of damage (Templars ×1.5), healing ½ per point spread over every creature in the fight;
 *  a creature changes target only when someone passes 110% of its current target's threat (130% beyond melee range)
 *  a pack that loses everyone (all dead or gone) or is pulled 90 blocks from home evades: back home at full health
 *  bosses: scripted abilities on timers or at health thresholds, yells, a boss bar, adds; raids scale health with the
 *  number of players inside (flexible raid size), up to the raid's full size
 * </pre>
 */
final class Encounters {
    private Encounters() {}

    static final Map<UUID, IMob> BY_UUID = new HashMap<>();

    static final class IMob {
        UUID uuid;
        MobEntity e;
        Instances.Inst in;
        Instances.MobDef md;
        Instances.BossDef bd;
        Vec3d home;
        float yaw;
        int pack, room, lv;
        double hpUnits, dmg, div = 1, scale0 = 1, flex = 1;
        boolean add, feast, engaged, dead;
        final Map<UUID, Double> threat = new HashMap<>();
        UUID target;
        long engagedAt;
        // bosses
        long[] next;
        final Set<Integer> fired = new HashSet<>();
        Instances.Ability casting;
        long castEnd, exposedUntil, airUntil;
        Vec3d castDir;
        double dmgMult = 1;
        boolean airborne, berserk;
        ServerBossBar bar;
        boolean alive() { return !dead && e != null && !e.isRemoved() && e.isAlive(); }
        boolean loaded() { return e != null && !e.isRemoved(); }
    }

    record Pool(Vec3d at, double r, long until, double dmg, ParticleEffect particle, String name) {}
    record Timed(UUID player, long at, double r, double dmg, String kind, IMob boss) {}

    /** Per-instance fight state: puddles of bad stuff, bombs and marks, Sloth's drowsiness. */
    static final class Fight {
        final List<Pool> pools = new ArrayList<>();
        final List<Timed> timed = new ArrayList<>();
        final Map<UUID, Integer> drowsy = new HashMap<>();
        final Map<UUID, Vec3d> last = new HashMap<>();
        boolean active() { return !pools.isEmpty() || !timed.isEmpty(); }
        void end() { pools.clear(); timed.clear(); drowsy.clear(); last.clear(); }
    }

    // ------------------------------------------------------------------ spawning

    static boolean isGuardian(EntityType<?> t) { return t == EntityType.GUARDIAN || t == EntityType.ELDER_GUARDIAN; }

    /** One normal swing at this creature's level (WowDamage), times the instance's tier: raid abilities hit far harder than dungeon ones. */
    static double ref(IMob im) { return WowDamage.mobHit(im.lv) * tier(im.in); }

    static double tier(Instances.Inst in) { return in.def.size() >= 40 ? 3.5 : in.def.size() >= 10 ? 2.5 : 1; }

    static void populate(ServerWorld w, Instances.Inst in) {
        Instances.Def d = in.def;
        int pack = 0;
        for (InstanceBuild.RoomPlan rp : in.plan.rooms()) {
            Random r = new Random(d.id().hashCode() * 997L + rp.index());
            InstanceBuild.Box b = rp.box();
            for (List<String> pk : rp.def().packs()) {
                pack++;
                int cx = 0, cz = 0;
                for (int k = 0; k < 12; k++) {
                    cx = b.x0() + 4 + r.nextInt(Math.max(1, b.x1() - b.x0() - 7));
                    cz = b.z0() + 4 + r.nextInt(Math.max(1, b.z1() - b.z0() - 7));
                    if (rp.basin() == null || !rp.basin().has(cx, rp.basin().y1(), cz)) break;
                }
                for (int i = 0; i < pk.size(); i++) {
                    Instances.MobDef md = d.mobs().get(pk.get(i));
                    if (md == null) { SaintsAndSins.LOG.warn("Instance {}: no mob {}", d.id(), pk.get(i)); continue; }
                    double a = i * 2.4;
                    Vec3d at = new Vec3d(cx + .5 + Math.cos(a) * (i == 0 ? 0 : 1.8), b.y0(), cz + .5 + Math.sin(a) * (i == 0 ? 0 : 1.8));
                    int lv = d.raid() ? d.max() + r.nextInt(2) : d.min() + r.nextInt(d.max() - d.min() + 1);
                    IMob im = spawn(w, in, md.type(), md.name(), lv, md.hp(), md.dmg(), md.scale(), md.elite(), md.kind(), at, r.nextFloat() * 360, null);
                    if (im != null) { im.md = md; im.pack = pack; im.room = rp.index(); }
                }
            }
            List<String> bosses = rp.def().bosses();
            for (int i = 0; i < bosses.size(); i++) {
                Instances.BossDef bd = d.bosses().get(bosses.get(i));
                if (bd == null || in.killed.contains(bd.id())) continue;
                double bx = b.x0() + (b.x1() - b.x0()) * 0.7, bz = b.cz() + .5 + (i - (bosses.size() - 1) / 2.0) * 5;
                double by = b.y0();
                if (rp.basin() != null && rp.basin().has((int) bx, rp.basin().y1(), (int) bz) && !isGuardian(bd.type())) bx = b.x1() - 2;
                else if (rp.basin() != null && isGuardian(bd.type())) by = rp.basin().y0();
                IMob im = spawn(w, in, bd.type(), bd.name(), d.max() + bd.lvBonus(), bd.hp(), bd.dmg(), bd.scale(), true, bd.kind(), new Vec3d(bx, by, bz), 90f, bd);
                if (im != null) { im.pack = 10_000 + rp.index(); im.room = rp.index(); }
            }
        }
        in.populated = true;
    }

    static IMob spawn(ServerWorld w, Instances.Inst in, EntityType<?> type, String name, int lv, double hpUnits, double dmg, double scale,
                      boolean elite, String kind, Vec3d at, float yaw, Instances.BossDef bd) {
        Entity ent = type.create(w);
        if (!(ent instanceof MobEntity m)) return null;
        m.refreshPositionAndAngles(at.x, at.y, at.z, yaw, 0);
        m.initialize(w, w.getLocalDifficulty(BlockPos.ofFloored(at)), SpawnReason.EVENT, null);
        if (m.isBaby()) m.setBaby(false);
        if (m instanceof ZombieEntity z) z.setCanBreakDoors(false);
        if (m instanceof SlimeEntity sl) sl.setSize(Math.max(2, (int) scale * 2), true);
        IMob im = new IMob();
        im.uuid = m.getUuid(); im.e = m; im.in = in; im.bd = bd; im.lv = lv; im.home = at; im.yaw = yaw;
        im.hpUnits = hpUnits; im.dmg = dmg; im.scale0 = scale;
        m.setCustomName(Text.literal(name));
        m.setCustomNameVisible(false);
        m.addCommandTag("sas_inst");
        m.addCommandTag("sas_lv_" + lv);
        m.addCommandTag("sas_kind_" + kind);
        if (elite) m.addCommandTag("sas_elite");
        if (bd != null) m.addCommandTag("sas_boss");
        setHealth(im, 1);
        // blows do not shove creatures about (abilities that knock back do it on purpose); damage comes from WowDamage
        EntityAttributeInstance kbr = m.getAttributeInstance(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE);
        if (kbr != null) kbr.setBaseValue(1);
        EntityAttributeInstance fr = m.getAttributeInstance(EntityAttributes.GENERIC_FOLLOW_RANGE);
        if (fr != null) fr.setBaseValue(64);
        EntityAttributeInstance sc = m.getAttributeInstance(EntityAttributes.GENERIC_SCALE);
        if (sc != null) sc.setBaseValue(scale);
        if (bd != null) {
            EntityAttributeInstance kb = m.getAttributeInstance(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE);
            if (kb != null) kb.setBaseValue(1);
            im.next = new long[bd.abilities().size()];
            if (bd.invisible()) { m.addStatusEffect(new StatusEffectInstance(StatusEffects.INVISIBILITY, -1, 0, false, false)); m.setGlowing(true); }
        }
        if (kind.equals("undead") && m.getEquippedStack(EquipmentSlot.HEAD).isEmpty()) {
            ItemStack cap = new ItemStack(Items.LEATHER_HELMET);
            cap.set(DataComponentTypes.UNBREAKABLE, new UnbreakableComponent(false));
            m.equipStack(EquipmentSlot.HEAD, cap);
        }
        for (EquipmentSlot es : EquipmentSlot.values()) m.setEquipmentDropChance(es, 0f);
        m.setPersistent();
        ((MobEntityAccessor) m).sas$targetSelector().clear(g -> true);
        BY_UUID.put(im.uuid, im);
        in.mobs.add(im);
        w.spawnEntity(m);
        return im;
    }

    /** Max health from the mob's health units, its level and (in raids) the flexible scale, keeping its health fraction. */
    static void setHealth(IMob im, double flex) {
        MobEntity m = im.e;
        double frac = m.getMaxHealth() > 0 ? m.getHealth() / m.getMaxHealth() : 1;
        double eff = 20 * im.hpUnits * (1 + 0.12 * (im.lv - 1)) * flex;
        double max = Math.min(1024, eff);
        EntityAttributeInstance hp = m.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH);
        if (hp != null) hp.setBaseValue(max);
        im.div = eff / max;
        im.flex = flex;
        m.setHealth((float) (m.getMaxHealth() * Math.max(0.01, Math.min(1, frac))));
    }

    static void rebind(IMob im, MobEntity m) {
        im.e = m;
        ((MobEntityAccessor) m).sas$targetSelector().clear(g -> true);
        if (im.airborne) m.setNoGravity(true);
    }

    // ------------------------------------------------------------------ threat

    static List<ServerPlayerEntity> inside(ServerWorld w, Instances.Inst in) {
        List<ServerPlayerEntity> l = new ArrayList<>();
        for (ServerPlayerEntity p : w.getPlayers()) if (Integer.valueOf(in.id).equals(Instances.WHERE.get(p.getUuid())) && p.isAlive() && !p.isSpectator()) l.add(p);
        return l;
    }

    static void engage(ServerWorld w, IMob im, ServerPlayerEntity p) {
        long now = w.getTime();
        int n = inside(w, im.in).size();
        for (IMob o : im.in.mobs) {
            if (o.pack != im.pack || o.engaged || !o.alive() || o.feast) continue;
            o.engaged = true;
            o.engagedAt = now;
            o.threat.put(p.getUuid(), 1.0);
            if (im.in.def.raid()) setHealth(o, Math.max(1.0, n) / im.in.def.size());
            if (o.bd != null) startBoss(w, o, now);
        }
    }

    /** Damage dealt to an instance creature: threat, Spearfinger's stone skin, and the health scale of big bosses. */
    static float incoming(LivingEntity victim, DamageSource src, float amount) {
        IMob im = BY_UUID.get(victim.getUuid());
        if (im == null || amount <= 0) return amount;
        if (src.getAttacker() instanceof ServerPlayerEntity p && victim.getWorld() instanceof ServerWorld w) {
            if (!im.engaged && !im.feast) engage(w, im, p);
            Calling pc = Rpg.data(p).calling;
            double mult = pc != null && pc.tank() ? 1.5 : 1.0;
            im.threat.merge(p.getUuid(), amount * mult, Double::sum);
        }
        if (im.bd != null && im.bd.armor() < 1 && victim.getWorld().getTime() >= im.exposedUntil) amount *= (float) im.bd.armor();
        return (float) (amount / im.div);
    }

    /** Healing done inside an instance draws threat from every creature in the fight. */
    static void onHeal(ServerPlayerEntity healer, float done) {
        Integer id = Instances.WHERE.get(healer.getUuid());
        Instances.Inst in = id == null ? null : Instances.LIVE.get(id);
        if (in == null || done <= 0) return;
        List<IMob> fighting = new ArrayList<>();
        for (IMob im : in.mobs) if (im.engaged && im.alive()) fighting.add(im);
        for (IMob im : fighting) im.threat.merge(healer.getUuid(), done * 0.5 / fighting.size(), Double::sum);
    }

    static ServerPlayerEntity pickTarget(ServerWorld w, IMob im, List<ServerPlayerEntity> inside) {
        ServerPlayerEntity cur = null, top = null;
        double curT = -1, topT = -1;
        for (ServerPlayerEntity p : inside) {
            Double t = im.threat.get(p.getUuid());
            if (t == null) continue;
            if (p.getUuid().equals(im.target)) { cur = p; curT = t; }
            if (t > topT) { top = p; topT = t; }
        }
        if (cur == null) return top;
        if (top != cur) {
            double need = top.squaredDistanceTo(im.e) <= 16 ? 1.1 : 1.3;
            if (topT > curT * need) return top;
        }
        return cur;
    }

    // ------------------------------------------------------------------ tick

    static void tick(ServerWorld w, Instances.Inst in, List<ServerPlayerEntity> inside, long t) {
        if (t % 5 != 0) return;
        long now = w.getTime();
        for (IMob im : List.copyOf(in.mobs)) {
            if (im.e == null) continue;
            if (im.e.isRemoved()) {
                Entity.RemovalReason why = im.e.getRemovalReason();
                if (why == Entity.RemovalReason.UNLOADED_TO_CHUNK || why == Entity.RemovalReason.UNLOADED_WITH_PLAYER) continue;
                if (why == Entity.RemovalReason.KILLED && !im.dead) died(w, im, null, List.of(), false);
                forget(im);
                continue;
            }
            if (im.feast) { feastTick(w, im); continue; }
            if (!im.engaged) {
                for (ServerPlayerEntity p : inside) {
                    if (p.isCreative()) continue;
                    double r = MathHelper.clamp(10 + im.lv - Rpg.data(p).level, 5, 20);
                    if (p.squaredDistanceTo(im.e) < r * r && im.e.canSee(p)) { engage(w, im, p); break; }
                }
                if (!im.engaged) {
                    if (im.e.getPos().squaredDistanceTo(im.home) > 4 && im.e.getNavigation().isIdle())
                        im.e.getNavigation().startMovingTo(im.home.x, im.home.y, im.home.z, 1.0);
                    continue;
                }
            }
            im.threat.keySet().removeIf(u -> inside.stream().noneMatch(p -> p.getUuid().equals(u)));
            if (im.threat.isEmpty() || im.e.getPos().squaredDistanceTo(im.home) > 90 * 90) { evadePack(w, in, im.pack); continue; }
            ServerPlayerEntity tgt = pickTarget(w, im, inside);
            if (tgt != null && !im.airborne && im.casting == null) {
                im.target = tgt.getUuid();
                if (im.e.getTarget() != tgt) im.e.setTarget(tgt);
                if (im.e instanceof Angerable a) a.setAngryAt(tgt.getUuid());
            }
            if (im.bd != null) bossTick(w, in, im, inside, now);
        }
        fightTick(w, in, inside, now);
    }

    static void forget(IMob im) {
        BY_UUID.remove(im.uuid);
        im.in.mobs.remove(im);
        if (im.bar != null) { im.bar.clearPlayers(); im.bar = null; }
    }

    static boolean anyEngaged(Instances.Inst in) {
        for (IMob im : in.mobs) if (im.engaged) return true;
        return in.fight.active();
    }

    static void evadeAll(ServerWorld w, Instances.Inst in) {
        Set<Integer> packs = new HashSet<>();
        for (IMob im : in.mobs) if (im.engaged) packs.add(im.pack);
        for (int p : packs) evadePack(w, in, p);
        in.fight.end();
    }

    static void evadePack(ServerWorld w, Instances.Inst in, int pack) {
        for (IMob im : List.copyOf(in.mobs)) {
            if (im.pack != pack) continue;
            if (im.add || im.feast) { if (im.loaded()) im.e.discard(); forget(im); continue; }
            if (!im.alive()) continue;
            MobEntity m = im.e;
            im.engaged = false;
            im.threat.clear();
            im.target = null;
            m.setTarget(null);
            if (m instanceof Angerable a) a.stopAnger();
            for (String ty : new String[]{"dot", "slow", "stun", "root", "fear", "stillness"}) Combat.removeAuras(m, ty);
            if (im.bd != null) endBoss(im);
            if (im.in.def.raid()) setHealth(im, 1);
            m.setHealth(m.getMaxHealth());
            m.refreshPositionAndAngles(im.home.x, im.home.y, im.home.z, im.yaw, 0);
            m.getNavigation().stop();
        }
        in.fight.end();
    }

    // ------------------------------------------------------------------ bosses

    static void yell(ServerWorld w, Instances.Inst in, String who, String line) {
        if (line == null || line.isEmpty()) return;
        Text t = Text.literal(who + " yells: " + line).withColor(0xFF3030);
        for (ServerPlayerEntity p : inside(w, in)) p.sendMessage(t, false);
    }

    static void emote(ServerWorld w, Instances.Inst in, String line) {
        Text t = Text.literal(line).withColor(0xFF8020);
        for (ServerPlayerEntity p : inside(w, in)) { p.sendMessage(t, false); p.sendMessage(t, true); }
    }

    static void startBoss(ServerWorld w, IMob im, long now) {
        Instances.BossDef bd = im.bd;
        for (int i = 0; i < bd.abilities().size(); i++) {
            Instances.Ability a = bd.abilities().get(i);
            im.next[i] = now + (long) (a.d("first", a.d("every", 20)) * 20);
        }
        im.fired.clear();
        im.dmgMult = 1;
        im.berserk = false;
        im.bar = new ServerBossBar(Text.literal(bd.name()), BossBar.Color.RED, BossBar.Style.NOTCHED_10);
        for (ServerPlayerEntity p : inside(w, im.in)) im.bar.addPlayer(p);
        yell(w, im.in, bd.name(), bd.yell().get("aggro"));
    }

    static void endBoss(IMob im) {
        if (im.bar != null) { im.bar.clearPlayers(); im.bar = null; }
        im.casting = null;
        im.airborne = false;
        im.dmgMult = 1;
        im.fired.clear();
        if (im.loaded()) {
            im.e.setNoGravity(false);
            im.e.setAiDisabled(false);
            EntityAttributeInstance sc = im.e.getAttributeInstance(EntityAttributes.GENERIC_SCALE);
            if (sc != null) sc.setBaseValue(im.scale0);
        }
    }

    static void setDmgMult(IMob im, double m) {
        im.dmgMult = m;
    }

    static void bossTick(ServerWorld w, Instances.Inst in, IMob im, List<ServerPlayerEntity> inside, long now) {
        MobEntity m = im.e;
        Instances.BossDef bd = im.bd;
        if (im.bar != null) {
            im.bar.setPercent(MathHelper.clamp(m.getHealth() / m.getMaxHealth(), 0, 1));
            for (ServerPlayerEntity p : inside) if (!im.bar.getPlayers().contains(p)) im.bar.addPlayer(p);
        }
        double pct = 100.0 * m.getHealth() / m.getMaxHealth();
        if (bd.berserk() > 0 && !im.berserk && now - im.engagedAt > bd.berserk() * 20) {
            im.berserk = true;
            setDmgMult(im, im.dmgMult * 5);
            emote(w, in, bd.name() + " goes berserk!");
            yell(w, in, bd.name(), bd.yell().get("berserk"));
        }
        if (im.casting != null) {
            m.getNavigation().stop();
            if (now >= im.castEnd) {
                Instances.Ability a = im.casting;
                im.casting = null;
                if (!im.airborne) m.setAiDisabled(false);
                execute(w, in, im, a, inside, now);
            }
            return;
        }
        if (im.airborne) {
            airTick(w, in, im, inside, now, pct);
            return;
        }
        for (int i = 0; i < bd.abilities().size(); i++) {
            Instances.Ability a = bd.abilities().get(i);
            if (a.j.has("at")) {
                if (im.fired.contains(i) || pct > a.d("at", 0)) continue;
                im.fired.add(i);
            } else if (a.j.has("every")) {
                if (a.j.has("below") && pct > a.d("below", 100)) continue;   // a recurring ability that only starts below some health
                if (now < im.next[i]) continue;
                im.next[i] = now + (long) (a.d("every", 20) * 20);
            } else continue;
            if (start(w, in, im, a, inside, now)) return;
        }
    }

    /** Begins an ability: a cast with a warning, or at once. True if a cast began. */
    static boolean start(ServerWorld w, Instances.Inst in, IMob im, Instances.Ability a, List<ServerPlayerEntity> inside, long now) {
        double cast = a.d("cast", 0);
        if (cast > 0) {
            im.casting = a;
            im.castEnd = now + (long) (cast * 20);
            LivingEntity tg = im.e.getTarget();
            im.castDir = tg != null ? tg.getPos().subtract(im.e.getPos()).multiply(1, 0, 1).normalize() : im.e.getRotationVec(1f).multiply(1, 0, 1).normalize();
            im.e.getNavigation().stop();
            im.e.setAiDisabled(true);
            emote(w, in, im.bd.name() + " begins to cast " + a.name + "!");
            if (a.type.equals("nova")) ring(w, im.e.getPos(), a.d("r", 10), ParticleTypes.ENCHANT);
            return true;
        }
        execute(w, in, im, a, inside, now);
        return false;
    }

    static List<ServerPlayerEntity> random(List<ServerPlayerEntity> from, int n, UUID notThis) {
        List<ServerPlayerEntity> l = new ArrayList<>(from);
        if (l.size() > 1 && notThis != null) l.removeIf(p -> p.getUuid().equals(notThis));
        Collections.shuffle(l, Combat.RNG);
        return l.subList(0, Math.min(n, l.size()));
    }

    static void hurt(ServerWorld w, IMob im, ServerPlayerEntity p, double mult, boolean physical) {
        p.timeUntilRegen = 0;
        DamageSource src = physical ? w.getDamageSources().mobAttack(im.e) : w.getDamageSources().indirectMagic(im.e, im.e);
        WowDamage.mobAbility = true;
        try { p.damage(src, (float) (ref(im) * mult * im.dmgMult)); } finally { WowDamage.mobAbility = false; }
    }

    static void hurtFlat(ServerWorld w, ServerPlayerEntity p, double amount) {
        p.timeUntilRegen = 0;
        WowDamage.mobAbility = true;
        try { p.damage(w.getDamageSources().magic(), (float) amount); } finally { WowDamage.mobAbility = false; }
    }

    static void execute(ServerWorld w, Instances.Inst in, IMob im, Instances.Ability a, List<ServerPlayerEntity> inside, long now) {
        MobEntity m = im.e;
        Vec3d bp = m.getPos();
        double dmg = a.d("dmg", 1), r = a.d("r", 8);
        int n = (int) a.d("targets", 1);
        if (a.yell != null) yell(w, in, im.bd.name(), a.yell);
        switch (a.type) {
            case "cleave" -> {
                Vec3d f = m.getRotationVec(1f).multiply(1, 0, 1).normalize();
                for (ServerPlayerEntity p : inside) {
                    Vec3d to = p.getPos().subtract(bp).multiply(1, 0, 1);
                    if (to.length() <= r && (to.length() < 1 || to.normalize().dotProduct(f) > 0.3)) hurt(w, im, p, dmg, true);
                }
                w.spawnParticles(ParticleTypes.SWEEP_ATTACK, bp.x + f.x * 2, bp.y + 1, bp.z + f.z * 2, 3, .8, .2, .8, 0);
            }
            case "nova", "roar" -> {
                for (ServerPlayerEntity p : inside) if (p.squaredDistanceTo(m) <= r * r) {
                    if (a.type.equals("roar")) stun(p, a.name, a.d("dur", 3)); else hurt(w, im, p, dmg, false);
                }
                ring(w, bp, r, a.type.equals("roar") ? ParticleTypes.SONIC_BOOM : ParticleTypes.EXPLOSION);
                w.playSound(null, m.getBlockPos(), a.type.equals("roar") ? SoundEvents.ENTITY_RAVAGER_ROAR : SoundEvents.ENTITY_GENERIC_EXPLODE.value(), SoundCategory.HOSTILE, 1.5f, 0.8f);
            }
            case "breath" -> {
                Vec3d f = im.castDir != null ? im.castDir : m.getRotationVec(1f).multiply(1, 0, 1).normalize();
                double cos = Math.cos(Math.toRadians(a.d("angle", 60) / 2));
                for (ServerPlayerEntity p : inside) {
                    Vec3d to = p.getPos().subtract(bp).multiply(1, 0, 1);
                    if (to.length() <= r && to.length() > 0.1 && to.normalize().dotProduct(f) >= cos) hurt(w, im, p, dmg, false);
                }
                for (double k = 1; k <= r; k += 1) w.spawnParticles(particle(a, ParticleTypes.FLAME), bp.x + f.x * k, bp.y + 1, bp.z + f.z * k, 6, k * .12, .3, k * .12, .02);
            }
            case "volley" -> {
                for (ServerPlayerEntity p : random(inside, n, null)) {
                    hurt(w, im, p, dmg, false);
                    line(w, bp.add(0, 1.5, 0), p.getPos().add(0, 1, 0), particle(a, ParticleTypes.CRIT));
                }
            }
            case "dot" -> {
                for (ServerPlayerEntity p : random(inside, n, null)) {
                    Combat.Aura au = new Combat.Aura("boss_" + a.name, a.name, a.j.has("icon") ? a.j.get("icon").getAsString() : "minecraft:fermented_spider_eye", "dot");
                    au.interval = 40;
                    au.end = now + (long) (a.d("dur", 12) * 20);
                    au.next = now + 40;
                    au.amount = ref(im) * dmg * im.dmgMult;
                    au.debuff = true;
                    Combat.addAura(p, au);
                    p.sendMessage(Text.literal("You are afflicted by " + a.name + ".").withColor(0xFF8020), false);
                }
            }
            case "slow", "stun" -> {
                List<ServerPlayerEntity> who = a.j.has("targets") ? random(inside, n, im.target) : inside.stream().filter(p -> p.squaredDistanceTo(m) <= r * r).toList();
                for (ServerPlayerEntity p : who) {
                    if (a.type.equals("stun")) stun(p, a.name, a.d("dur", 3));
                    else {
                        Combat.Aura au = new Combat.Aura("boss_" + a.name, a.name, "minecraft:cobweb", "slow");
                        au.end = now + (long) (a.d("dur", 6) * 20);
                        au.debuff = true;
                        Combat.addAura(p, au);
                    }
                }
            }
            case "pool" -> {
                for (ServerPlayerEntity p : random(inside, n, null))
                    in.fight.pools.add(new Pool(p.getPos(), a.d("r", 2.5), now + (long) (a.d("dur", 10) * 20), ref(im) * dmg * im.dmgMult, particle(a, ParticleTypes.FLAME), a.name));
            }
            case "eruption" -> {
                InstanceBuild.Box b = in.plan.rooms().get(im.room).box();
                Random rr = Combat.RNG;
                for (int k = 0; k < (int) a.d("count", 4); k++) {
                    Vec3d at = new Vec3d(b.x0() + 2 + rr.nextInt(Math.max(1, b.x1() - b.x0() - 3)), b.y0(), b.z0() + 2 + rr.nextInt(Math.max(1, b.z1() - b.z0() - 3)));
                    in.fight.pools.add(new Pool(at, a.d("r", 3), now + (long) (a.d("dur", 6) * 20), ref(im) * dmg * im.dmgMult, particle(a, ParticleTypes.LAVA), a.name));
                }
            }
            case "knock" -> {
                for (ServerPlayerEntity p : inside) if (p.squaredDistanceTo(m) <= r * r) {
                    hurt(w, im, p, dmg, true);
                    Vec3d away = p.getPos().subtract(bp).multiply(1, 0, 1).normalize();
                    Combat.knock(p, a.d("power", 1.5), away.x, away.z);
                    p.velocityModified = true;
                }
                w.spawnParticles(ParticleTypes.GUST, bp.x, bp.y + 1, bp.z, 6, r / 3, .5, r / 3, 0);
            }
            case "charge" -> {
                List<ServerPlayerEntity> l = random(inside.stream().filter(p -> p.squaredDistanceTo(m) < 40 * 40).toList(), 1, im.target);
                if (!l.isEmpty()) {
                    ServerPlayerEntity p = l.get(0);
                    Vec3d to = p.getPos().subtract(bp).multiply(1, 0, 1);
                    Vec3d at = p.getPos().subtract(to.normalize().multiply(1.5));
                    line(w, bp.add(0, 1, 0), at.add(0, 1, 0), ParticleTypes.CLOUD);
                    m.refreshPositionAndAngles(at.x, p.getY(), at.z, m.getYaw(), 0);
                    hurt(w, im, p, dmg, true);
                    im.threat.merge(p.getUuid(), 0.0, Double::sum);
                }
                if (a.j.has("expose")) {
                    im.exposedUntil = now + (long) (a.d("expose", 6) * 20);
                    emote(w, in, a.j.has("expose_text") ? a.j.get("expose_text").getAsString() : im.bd.name() + " is exposed!");
                }
            }
            case "summon", "feast" -> {
                List<String> adds = a.list("adds");
                int count = (int) a.d("count", 1);
                InstanceBuild.Box b = in.plan.rooms().get(im.room).box();
                int k = 0;
                for (String key : adds) for (int c = 0; c < count; c++) {
                    Instances.MobDef md = in.def.mobs().get(key);
                    if (md == null) continue;
                    Vec3d at;
                    if (a.type.equals("feast") || a.j.has("edges")) {
                        int side = Combat.RNG.nextInt(4);
                        at = switch (side) {
                            case 0 -> new Vec3d(b.x0() + 1.5, b.y0(), b.z0() + 1.5 + Combat.RNG.nextInt(Math.max(1, b.z1() - b.z0() - 2)));
                            case 1 -> new Vec3d(b.x1() - .5, b.y0(), b.z0() + 1.5 + Combat.RNG.nextInt(Math.max(1, b.z1() - b.z0() - 2)));
                            case 2 -> new Vec3d(b.x0() + 1.5 + Combat.RNG.nextInt(Math.max(1, b.x1() - b.x0() - 2)), b.y0(), b.z0() + 1.5);
                            default -> new Vec3d(b.x0() + 1.5 + Combat.RNG.nextInt(Math.max(1, b.x1() - b.x0() - 2)), b.y0(), b.z1() - .5);
                        };
                    } else {
                        double ang = (k++) * 1.7;
                        at = new Vec3d(bp.x + Math.cos(ang) * 4, im.e.getY(), bp.z + Math.sin(ang) * 4);
                    }
                    IMob add = spawn(w, in, md.type(), md.name(), im.lv - 2, md.hp(), md.dmg(), md.scale(), md.elite(), md.kind(), at, 0, null);
                    if (add == null) continue;
                    add.md = md; add.add = true; add.pack = im.pack; add.room = im.room;
                    if (im.in.def.raid()) setHealth(add, im.flex);
                    if (a.type.equals("feast")) { add.feast = true; continue; }
                    add.engaged = true;
                    add.engagedAt = now;
                    List<ServerPlayerEntity> t = random(inside, 1, null);
                    if (!t.isEmpty()) add.threat.put(t.get(0).getUuid(), 1.0);
                }
            }
            case "faces" -> {
                List<ServerPlayerEntity> who = random(inside, (int) a.d("count", 2), null);
                for (int k = 0; k < who.size(); k++) {
                    ServerPlayerEntity p = who.get(k);
                    double ang = k * 2.1;
                    IMob add = spawn(w, in, im.bd.type(), im.bd.name() + ", wearing " + p.getName().getString() + "'s face", im.lv - 1,
                            im.bd.hp() * a.d("hp", 0.08), im.bd.dmg() * 0.6, im.scale0 * 0.7, true, im.bd.kind(),
                            new Vec3d(bp.x + Math.cos(ang) * 4, im.e.getY(), bp.z + Math.sin(ang) * 4), 0, null);
                    if (add == null) continue;
                    add.add = true; add.pack = im.pack; add.room = im.room; add.engaged = true; add.engagedAt = now;
                    if (im.in.def.raid()) setHealth(add, im.flex);
                    add.threat.put(p.getUuid(), 1.0);
                }
            }
            case "enrage" -> {
                setDmgMult(im, im.dmgMult * a.d("mult", 1.5));
                emote(w, in, im.bd.name() + " becomes enraged!");
            }
            case "heal" -> m.heal((float) (m.getMaxHealth() * a.d("pct", 5) / 100));
            case "bomb", "mark" -> {
                List<ServerPlayerEntity> who = random(inside, n, a.type.equals("mark") ? im.target : null);
                for (ServerPlayerEntity p : who) {
                    p.setGlowing(true);
                    in.fight.timed.add(new Timed(p.getUuid(), now + (long) (a.d("delay", 6) * 20), a.type.equals("mark") ? a.d("safe", 20) : r,
                            dmg, a.type + ":" + a.name, im));
                    p.sendMessage(Text.literal(a.type.equals("mark")
                            ? a.name + "! Get at least " + (int) a.d("safe", 20) + " blocks away from " + im.bd.name() + "!"
                            : a.name + "! Move away from your allies!").withColor(0xFF3030), true);
                }
            }
            case "air" -> {
                im.airborne = true;
                im.airUntil = now + (long) (a.d("dur", 45) * 20);
                m.getNavigation().stop();
                m.setTarget(null);
                m.setAiDisabled(true);
                m.setNoGravity(true);
                m.refreshPositionAndAngles(im.home.x, im.home.y + a.d("height", 7), im.home.z, m.getYaw(), 0);
                emote(w, in, im.bd.name() + " takes to the air!");
            }
            case "pilfer" -> {
                List<ServerPlayerEntity> who = random(inside, 1, null);
                if (!who.isEmpty()) {
                    ServerPlayerEntity p = who.get(0);
                    List<Combat.Aura> l = Combat.auras(p);
                    Combat.Aura buff = null;
                    for (Combat.Aura x : l) if (x.type.equals("buff") && !x.debuff) { buff = x; break; }
                    if (buff != null) { l.remove(buff); p.sendMessage(Text.literal(im.bd.name() + " pilfers your " + buff.name + ".").withColor(0xFF8020), false); }
                    m.heal((float) (m.getMaxHealth() * a.d("pct", 3) / 100));
                }
            }
            case "backstab" -> {
                for (ServerPlayerEntity p : inside) {
                    if (p.squaredDistanceTo(m) > r * r) continue;
                    Vec3d look = p.getRotationVec(1f).multiply(1, 0, 1).normalize();
                    Vec3d to = bp.subtract(p.getPos()).multiply(1, 0, 1).normalize();
                    if (look.dotProduct(to) < 0.2) {
                        hurt(w, im, p, dmg, false);
                        w.spawnParticles(ParticleTypes.DAMAGE_INDICATOR, p.getX(), p.getY() + 1, p.getZ(), 4, .3, .3, .3, 0);
                        p.sendMessage(Text.literal(a.name + ": face " + im.bd.name() + "!").withColor(0xFF3030), true);
                    }
                }
            }
            default -> {}   // passives (drowsy, devour) are handled every second
        }
    }

    static ParticleEffect particle(Instances.Ability a, ParticleEffect def) {
        if (!a.j.has("particle")) return def;
        var pt = Registries.PARTICLE_TYPE.get(Identifier.of(a.j.get("particle").getAsString()));
        return pt instanceof SimpleParticleType s ? s : def;
    }

    static void stun(ServerPlayerEntity p, String name, double secs) {
        Combat.Aura au = new Combat.Aura("boss_" + name, name, "minecraft:red_bed", "stun");
        au.end = p.getWorld().getTime() + (long) (secs * 20);
        au.debuff = true;
        Combat.addAura(p, au);
    }

    static void ring(ServerWorld w, Vec3d c, double r, ParticleEffect pe) {
        for (int k = 0; k < 36; k++) {
            double a = k * Math.PI / 18;
            w.spawnParticles(pe, c.x + Math.cos(a) * r, c.y + .3, c.z + Math.sin(a) * r, 1, 0, 0, 0, 0);
        }
    }

    static void line(ServerWorld w, Vec3d a, Vec3d b, ParticleEffect pe) {
        Vec3d d = b.subtract(a);
        int n = (int) Math.max(2, d.length() * 2);
        for (int k = 0; k <= n; k++) { Vec3d p = a.add(d.multiply(k / (double) n)); w.spawnParticles(pe, p.x, p.y, p.z, 1, 0, 0, 0, 0); }
    }

    static void airTick(ServerWorld w, Instances.Inst in, IMob im, List<ServerPlayerEntity> inside, long now, double pct) {
        MobEntity m = im.e;
        m.setVelocity(Vec3d.ZERO);
        Instances.Ability air = null;
        for (Instances.Ability a : im.bd.abilities()) if (a.type.equals("air")) air = a;
        if (air == null) { land(w, in, im); return; }
        if (pct <= air.d("until", 40) || now >= im.airUntil) { land(w, in, im); return; }
        if ((now - im.engagedAt) % 60 < 5)
            for (ServerPlayerEntity p : random(inside, (int) air.d("fireballs", 1), null)) {
                line(w, m.getPos().add(0, 1, 0), p.getPos(), ParticleTypes.FLAME);
                in.fight.pools.add(new Pool(p.getPos(), 3, now + 160, ref(im) * air.d("dmg", 1.2) * im.dmgMult, ParticleTypes.FLAME, "Fireball"));
                hurt(w, im, p, air.d("dmg", 1.2), false);
            }
        if ((now - im.engagedAt) % 400 < 5 && air.j.has("adds")) {
            Instances.Ability s = new Instances.Ability(air.j.deepCopy());
            s.j.addProperty("type", "summon");
            s.j.addProperty("edges", true);
            s.j.remove("yell");
            execute(w, in, im, new Instances.Ability(s.j), inside, now);
        }
    }

    static void land(ServerWorld w, Instances.Inst in, IMob im) {
        im.airborne = false;
        im.e.setNoGravity(false);
        im.e.setAiDisabled(false);
        im.e.refreshPositionAndAngles(im.home.x, im.home.y, im.home.z, im.e.getYaw(), 0);
        emote(w, in, im.bd.name() + " lands!");
        yell(w, in, im.bd.name(), im.bd.yell().get("land"));
    }

    static void feastTick(ServerWorld w, IMob f) {
        IMob boss = null;
        for (IMob o : f.in.mobs) if (o.pack == f.pack && o.bd != null && o.alive()) boss = o;
        if (boss == null || !boss.engaged) { if (f.loaded()) f.e.discard(); forget(f); return; }
        f.e.setTarget(null);
        f.e.getNavigation().startMovingTo(boss.e.getX(), boss.e.getY(), boss.e.getZ(), 0.8);
        if (f.e.squaredDistanceTo(boss.e) < 3.5 * 3.5) {
            f.e.discard();
            forget(f);
            boss.e.heal(boss.e.getMaxHealth() * 0.06f);
            EntityAttributeInstance sc = boss.e.getAttributeInstance(EntityAttributes.GENERIC_SCALE);
            if (sc != null) sc.setBaseValue(Math.min(boss.scale0 * 2, sc.getBaseValue() + 0.08));
            setDmgMult(boss, boss.dmgMult * 1.1);
            emote(w, f.in, boss.bd.name() + " devours " + f.md.name() + " and grows!");
            w.playSound(null, boss.e.getBlockPos(), SoundEvents.ENTITY_GENERIC_EAT, SoundCategory.HOSTILE, 2f, 0.6f);
        }
    }

    /** Every second: bad ground, bombs and marks going off, Sloth's drowsiness. Particles four times a second. */
    static void fightTick(ServerWorld w, Instances.Inst in, List<ServerPlayerEntity> inside, long now) {
        Fight f = in.fight;
        f.pools.removeIf(p -> now >= p.until());
        for (Pool p : f.pools) {
            int k = (int) Math.max(4, p.r() * p.r() * 2);
            w.spawnParticles(p.particle(), p.at().x, p.at().y + .2, p.at().z, k, p.r() / 2, .05, p.r() / 2, 0.01);
        }
        if (now % 20 != 0) return;
        for (Pool p : f.pools)
            for (ServerPlayerEntity pl : inside) {
                double dx = pl.getX() - p.at().x, dz = pl.getZ() - p.at().z;
                if (dx * dx + dz * dz <= p.r() * p.r() && Math.abs(pl.getY() - p.at().y) < 2.5) hurtFlat(w, pl, p.dmg());
            }
        for (Timed t : List.copyOf(f.timed)) {
            if (now < t.at()) continue;
            f.timed.remove(t);
            ServerPlayerEntity p = w.getServer().getPlayerManager().getPlayer(t.player());
            if (p == null) continue;
            p.setGlowing(false);
            if (!inside.contains(p) || !t.boss().alive()) continue;
            if (t.kind().startsWith("mark")) {
                if (p.squaredDistanceTo(t.boss().e) < t.r() * t.r()) {
                    hurt(w, t.boss(), p, t.dmg(), false);
                    w.spawnParticles(ParticleTypes.SOUL_FIRE_FLAME, p.getX(), p.getY() + 1, p.getZ(), 40, .5, 1, .5, .05);
                } else p.sendMessage(Text.literal("The gaze passes over you.").withColor(0xFFD200), true);
            } else {
                w.spawnParticles(ParticleTypes.EXPLOSION_EMITTER, p.getX(), p.getY() + 1, p.getZ(), 1, 0, 0, 0, 0);
                w.playSound(null, p.getBlockPos(), SoundEvents.ENTITY_GENERIC_EXPLODE.value(), SoundCategory.HOSTILE, 1.2f, 1f);
                for (ServerPlayerEntity o : inside) if (o.squaredDistanceTo(p) <= t.r() * t.r()) hurt(w, t.boss(), o, t.dmg(), false);
            }
        }
        // Sloth: those who stand still fall asleep
        IMob sloth = null;
        for (IMob im : in.mobs) if (im.bd != null && im.engaged && im.alive() && im.bd.abilities().stream().anyMatch(a -> a.type.equals("drowsy"))) sloth = im;
        if (sloth != null) {
            Instances.Ability a = sloth.bd.abilities().stream().filter(x -> x.type.equals("drowsy")).findFirst().get();
            for (ServerPlayerEntity p : inside) {
                Vec3d was = f.last.put(p.getUuid(), p.getPos());
                boolean moved = was != null && was.squaredDistanceTo(p.getPos()) > 0.25;
                int s = Math.max(0, f.drowsy.getOrDefault(p.getUuid(), 0) + (moved ? -1 : 1));
                if (s >= (int) a.d("stacks", 5)) {
                    stun(p, a.name, a.d("dur", 6));
                    p.sendMessage(Text.literal("You fall into " + sloth.bd.name() + "'s endless sleep...").withColor(0xB080FF), true);
                    s = 0;
                } else if (s >= 3) p.sendMessage(Text.literal("You grow drowsy (" + s + "). Keep moving!").withColor(0xB080FF), true);
                f.drowsy.put(p.getUuid(), s);
            }
        }
    }

    // ------------------------------------------------------------------ deaths

    /** Called when a player's side kills an instance creature. True if it was a boss (whose loot this handled). */
    static boolean onKill(ServerPlayerEntity owner, List<ServerPlayerEntity> sharers, MobEntity mob, int lv) {
        IMob im = BY_UUID.get(mob.getUuid());
        if (im == null || !(mob.getWorld() instanceof ServerWorld w)) return false;
        boolean boss = im.bd != null;
        died(w, im, owner, sharers, true);
        forget(im);
        return boss;
    }

    static void died(ServerWorld w, IMob im, ServerPlayerEntity owner, List<ServerPlayerEntity> sharers, boolean loot) {
        im.dead = true;
        im.engaged = false;
        if (im.bd == null) return;
        Instances.Inst in = im.in;
        Instances.BossDef bd = im.bd;
        if (im.bar != null) { im.bar.clearPlayers(); im.bar = null; }
        yell(w, in, bd.name(), bd.yell().get("death"));
        List<ServerPlayerEntity> inside = inside(w, in);
        Instances.bossKilled(w.getServer(), in, bd.id(), inside);
        in.fight.end();
        for (ServerPlayerEntity p : inside) p.setGlowing(false);
        // a partner left alive grieves
        if (bd.partner() != null)
            for (IMob o : in.mobs) if (o.bd != null && o.bd.id().equals(bd.partner()) && o.alive()) {
                setDmgMult(o, o.dmgMult * 1.5);
                emote(w, in, o.bd.name() + " flies into a rage at " + bd.name() + "'s death!");
                yell(w, in, o.bd.name(), o.bd.yell().get("grief"));
            }
        int total = Instances.bossCount(in.def);
        if (in.killed.size() >= total) for (ServerPlayerEntity p : inside)
            p.sendMessage(Text.literal(in.def.name() + " has been cleared!").formatted(Formatting.GOLD), false);
        if (!loot || owner == null) return;
        int drops = in.def.raid() ? Math.max(bd.drops(), (int) Math.round(inside.size() / 5.0)) : bd.drops();
        List<String> pool = new ArrayList<>();
        for (String id : bd.loot()) if (RpgContent.ITEMS.containsKey(id)) pool.add(id);
        Collections.shuffle(pool, Combat.RNG);
        // raid bosses drop one tier-set piece and the rest from their own table, as in the classic raids
        if (in.def.raid()) {
            List<String> tier = new ArrayList<>(), own = new ArrayList<>();
            for (String id : pool) (RpgContent.ITEMS.get(id).json().has("set") ? tier : own).add(id);
            if (!tier.isEmpty() && !own.isEmpty()) { pool.clear(); pool.add(tier.remove(0)); pool.addAll(own); pool.addAll(tier); }
        }
        for (int k = 0; k < Math.min(drops, pool.size()); k++) Party.item(owner, sharers, RpgContent.create(pool.get(k), 1));
        Party.coin(sharers, (long) im.lv * im.lv * (in.def.raid() ? 12 : 4) + Combat.RNG.nextInt(im.lv * 20 + 1));
    }

    /** Elites and bosses give twice the experience of a normal creature of their level, as in the classic game. */
    static boolean elite(MobEntity m) { return m.getCommandTags().contains("sas_elite"); }
}
