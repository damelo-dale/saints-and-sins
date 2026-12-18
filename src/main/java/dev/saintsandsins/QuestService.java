package dev.saintsandsins;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.saintsandsins.CorinthioState.PlayerData;
import dev.saintsandsins.Content.ItemReward;
import dev.saintsandsins.Content.Npc;
import dev.saintsandsins.Content.Objective;
import dev.saintsandsins.Content.Quest;
import dev.saintsandsins.npc.CorinthioNpcEntity;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.mob.Angerable;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.util.math.Box;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

public final class QuestService {
    private QuestService() {}

    public enum Status { NONE, AVAILABLE, ACTIVE, READY, DONE }

    /** Kills count for the group that earned the kill, for members this close to it. */
    private static final double SHARE_RANGE = 100;
    private static final java.util.Random RNG = new java.util.Random();
    /** When each quest spawn last appeared, so a wiped-out group does not reappear the instant it dies. */
    private static final Map<String, Long> LAST_SPAWN = new java.util.HashMap<>();

    static void init() {
        ServerLivingEntityEvents.AFTER_DEATH.register(QuestService::onDeath);
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> server.execute(() -> onJoin(handler.player)));
        ServerTickEvents.END_SERVER_TICK.register(QuestService::tick);
        ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((s, rm, ok) -> {
            if (Corinthio.isActive(s)) s.getPlayerManager().getPlayerList().forEach(QuestService::sync);
        });
    }

    public static PlayerData data(ServerPlayerEntity p) { return CorinthioState.of(p.getServer()).get(p.getUuid()); }

    private static void dirty(ServerPlayerEntity p) { CorinthioState.of(p.getServer()).markDirty(); }

    // ---------------------------------------------------------------- status

    public static Status status(PlayerData d, Quest q) {
        int[] pr = d.active.get(q.id());
        if (pr != null) return finished(q, progress(d, q)) ? Status.READY : Status.ACTIVE;
        if (q.repeat() == null) { if (d.done.contains(q.id())) return Status.DONE; }
        else { Long last = d.repeats.get(q.id()); if (last != null && last == period(q.repeat())) return Status.DONE; }
        if (d.faction == null) return Status.NONE;
        if (q.faction() != null && q.faction() != d.faction) return Status.NONE;
        if (q.minLevel() > 1 && d.rpg.level < q.minLevel()) return Status.NONE;
        for (String r : q.requires()) if (!d.done.contains(r)) return Status.NONE;
        for (String x : q.excludes()) if (d.done.contains(x) || d.active.containsKey(x)) return Status.NONE;
        // a breadcrumb is pointless once you have already found its NPC and taken up their work
        if (q.breadcrumb()) for (Quest o : Content.QUESTS.values())
            if (o != q && o.giver().equals(q.turnIn()) && (d.done.contains(o.id()) || d.active.containsKey(o.id()))) return Status.NONE;
        return Status.AVAILABLE;
    }

    /** Which reset period it is: dailies reset each day at 10:00 UTC, weeklies on Tuesday at the same hour. */
    public static long period(String repeat) {
        long day = Math.floorDiv(System.currentTimeMillis() / 1000 - 10 * 3600, 86400);
        return "weekly".equals(repeat) ? Math.floorDiv(day - 5, 7) : day;     // day 0 (1 Jan 1970) was a Thursday
    }

    /** The progress array for an active quest, resized if the quest's objectives changed since it was accepted. */
    private static int[] progress(PlayerData d, Quest q) {
        int[] pr = d.active.get(q.id());
        if (pr == null) return null;
        if (pr.length != q.objectives().size()) { pr = Arrays.copyOf(pr, q.objectives().size()); d.active.put(q.id(), pr); }
        return pr;
    }

    private static boolean finished(Quest q, int[] pr) {
        for (int i = 0; i < q.objectives().size(); i++) if (pr[i] < q.objectives().get(i).count()) return false;
        return true;
    }

    /** "!" = a quest to pick up, "d" = a daily or weekly to pick up (blue !), "?" = one to hand in, "q" = one in progress (gray ?), "" = nothing. */
    private static String marker(PlayerData d, String npcId) {
        String best = "";
        for (Quest q : Content.QUESTS.values()) {
            Status s = status(d, q);
            if (s == Status.READY && q.turnIn().equals(npcId)) return "?";
            if (s == Status.AVAILABLE && q.giver().equals(npcId) && !hostile(d, npcId)) best = q.repeat() == null || best.equals("!") ? "!" : "d";
            if (s == Status.ACTIVE && q.turnIn().equals(npcId) && best.isEmpty()) best = "q";
        }
        return best;
    }

    public static boolean hostile(PlayerData d, String npcId) {
        Npc n = Content.NPCS.get(npcId);
        return n != null && n.faction() != null && d.rep[n.faction().ordinal()] < -3000;
    }

    // ---------------------------------------------------------------- events

    private static void onJoin(ServerPlayerEntity p) {
        if (!Corinthio.isActive(p.getServer())) return;
        sync(p);
        Creation.onJoin(p);
    }

    private static void tick(MinecraftServer s) {
        if (s.getTicks() % 20 != 0 || !Corinthio.isActive(s)) return;
        for (ServerPlayerEntity p : s.getPlayerManager().getPlayerList()) {
            PlayerData d = data(p);
            if (d.active.isEmpty()) continue;
            boolean changed = refreshCollect(p, d);
            changed |= tickPlaces(p, d);
            if (changed) sync(p);
        }
    }

    private static void onDeath(LivingEntity victim, DamageSource src) {
        if (!(victim.getWorld() instanceof ServerWorld w) || !Corinthio.isActive(w.getServer())) return;
        if (victim.getCommandTags().contains(ESCORT_TAG)) { escortDied(w, victim); return; }
        Entity a = src.getAttacker();
        ServerPlayerEntity killer = victim instanceof net.minecraft.entity.mob.MobEntity mob ? dev.saintsandsins.rpg.Party.questOwner(mob, a)
                : a instanceof ServerPlayerEntity sp ? sp : null;
        if (killer == null) return;
        String type = Registries.ENTITY_TYPE.getId(victim.getType()).toString();
        for (ServerPlayerEntity p : w.getPlayers()) {
            if (p != killer && (!dev.saintsandsins.rpg.Party.sameGroup(killer, p) || p.isDead() || p.squaredDistanceTo(victim) > SHARE_RANGE * SHARE_RANGE)) continue;
            PlayerData d = data(p);
            boolean changed = starterDrop(p, d, type);
            for (Map.Entry<String, int[]> e : d.active.entrySet()) {
                Quest q = Content.QUESTS.get(e.getKey());
                if (q == null) continue;
                int[] pr = progress(d, q);
                boolean wasDone = finished(q, pr);
                for (int i = 0; i < q.objectives().size(); i++) {
                    Objective o = q.objectives().get(i);
                    if (o.type().equals("progress") && pr[i] < o.count()) {
                        int add = 0;
                        for (Content.Part part : o.parts()) if (matches(part.target(), type)) { add = part.value(); break; }
                        double[] at = o.target().isEmpty() ? null : Landmarks.parse(o.target());
                        if (add <= 0 || at != null && sq(victim.getX() - at[0], victim.getZ() - at[1]) > o.radius() * (double) o.radius()) continue;
                        pr[i] = Math.min(o.count(), pr[i] + add);
                        changed = true;
                        p.sendMessage(Text.literal(o.label() + ": " + pr[i] + "%").formatted(Formatting.YELLOW), true);
                        continue;
                    }
                    if (o.type().equals("collect") && o.from() != null && matches(o.from(), type)
                            && count(p, o.target()) < o.count() && RNG.nextDouble() < o.chance()) {
                        giveQuestItem(p, o.target());
                        pr[i] = Math.min(count(p, o.target()), o.count());
                        changed = true;
                        continue;
                    }
                    if (!o.type().equals("kill") || pr[i] >= o.count()) continue;
                    if (o.spawn() != null ? !victim.getCommandTags().contains(spawnTag(q, i)) : !matches(o.target(), type)) continue;
                    pr[i]++;
                    changed = true;
                    p.sendMessage(Text.literal(o.label() + ": " + pr[i] + "/" + o.count()).formatted(Formatting.YELLOW), true);
                }
                if (!wasDone && finished(q, pr)) announceReady(p, q);
            }
            if (changed) { dirty(p); sync(p); }
        }
    }

    /** A quest-starting item can drop for a player who could take its quest and doesn't already carry one. */
    private static boolean starterDrop(ServerPlayerEntity p, PlayerData d, String mobType) {
        for (Quest q : Content.QUESTS.values()) {
            Content.Extra x = q.extra();
            if (x.starter() == null || x.starterFrom() == null || !matches(x.starterFrom(), mobType)) continue;
            if (status(d, q) != Status.AVAILABLE || count(p, "corinthio:" + x.starter()) > 0 || RNG.nextDouble() >= x.starterChance()) continue;
            giveQuestItem(p, "corinthio:" + x.starter());
            p.sendMessage(Text.literal("This item begins a quest. Use it from your bags.").formatted(Formatting.YELLOW), false);
            return true;
        }
        return false;
    }

    private static boolean matches(String targets, String id) {
        for (String t : targets.split("\\|")) if (t.trim().equals(id)) return true;
        return false;
    }

    private static void announceReady(ServerPlayerEntity p, Quest q) {
        Npc n = Content.NPCS.get(q.turnIn());
        p.sendMessage(Text.literal(q.title() + " (Complete)").formatted(Formatting.GOLD)
                .append(Text.literal(n != null ? "  Return to " + n.name() + "." : "").formatted(Formatting.YELLOW)), false);
        p.playSoundToPlayer(SoundEvents.BLOCK_NOTE_BLOCK_BELL.value(), SoundCategory.PLAYERS, 0.7f, 1.2f);
    }

    /** Collect objectives track what is in the bag right now. Returns true if anything changed. */
    private static boolean refreshCollect(ServerPlayerEntity p, PlayerData d) {
        boolean changed = false;
        for (String id : List.copyOf(d.active.keySet())) {
            Quest q = Content.QUESTS.get(id);
            if (q == null) continue;
            int[] pr = progress(d, q);
            boolean wasDone = finished(q, pr);
            for (int i = 0; i < q.objectives().size(); i++) {
                Objective o = q.objectives().get(i);
                if (!o.type().equals("collect")) continue;
                int have = Math.min(count(p, o.target()), o.count());
                if (have != pr[i]) { pr[i] = have; changed = true; }
            }
            if (!wasDone && finished(q, pr)) announceReady(p, q);
        }
        if (changed) dirty(p);
        return changed;
    }

    private static Item item(String id) { return Registries.ITEM.get(Identifier.of(id)); }

    /** Does this stack count as the item an objective names? corinthio:&lt;id&gt; means a Corinthio item; a plain id means the vanilla item. */
    private static boolean is(ItemStack s, String target) {
        if (s.isEmpty()) return false;
        String cid = s.get(dev.saintsandsins.rpg.RpgContent.ITEM_ID);
        if (target.startsWith("corinthio:")) return target.substring(10).equals(cid);
        return cid == null && s.isOf(item(target));
    }

    private static int count(ServerPlayerEntity p, String target) {
        int n = 0;
        for (int i : dev.saintsandsins.rpg.Bags.order(p)) { ItemStack s = dev.saintsandsins.rpg.Bags.get(p, i); if (is(s, target)) n += s.getCount(); }
        return n;
    }

    private static void giveQuestItem(ServerPlayerEntity p, String target) {
        if (target.startsWith("corinthio:")) { dev.saintsandsins.rpg.Rpg.reward(p, Identifier.of(target), 1); return; }
        ItemStack s = new ItemStack(item(target));
        p.sendMessage(Text.literal("You receive item: ").formatted(Formatting.GREEN).append(s.getName()), false);
        dev.saintsandsins.rpg.Rpg.give(p, s);
    }

    private static void take(ServerPlayerEntity p, String target, int amount) {
        for (int i : dev.saintsandsins.rpg.Bags.order(p)) {
            if (amount <= 0) break;
            ItemStack s = dev.saintsandsins.rpg.Bags.get(p, i);
            if (!is(s, target)) continue;
            int t = Math.min(amount, s.getCount());
            s.decrement(t);
            amount -= t;
        }
        dev.saintsandsins.rpg.Bags.flush(p);
    }

    // ---------------------------------------------------------------- places: explore objectives and named quest mobs

    static String spawnTag(Quest q, int i) { return "sas_q_" + q.id() + "_" + i; }

    private static boolean tickPlaces(ServerPlayerEntity p, PlayerData d) {
        boolean changed = false;
        for (String id : List.copyOf(d.active.keySet())) {
            Quest q = Content.QUESTS.get(id);
            if (q == null) continue;
            int[] pr = progress(d, q);
            boolean wasDone = finished(q, pr);
            for (int i = 0; i < q.objectives().size(); i++) {
                Objective o = q.objectives().get(i);
                if (pr[i] >= o.count()) continue;
                if (o.type().equals("explore")) {
                    double[] b = Landmarks.parse(o.target());
                    if (b == null || sq(p.getX() - b[0], p.getZ() - b[1]) > o.radius() * (double) o.radius()) continue;
                    pr[i] = o.count();
                    changed = true;
                    p.sendMessage(Text.literal(o.label() + ": explored").formatted(Formatting.YELLOW), true);
                    p.playSoundToPlayer(SoundEvents.BLOCK_NOTE_BLOCK_CHIME.value(), SoundCategory.PLAYERS, 0.6f, 1.4f);
                } else if (o.type().equals("escort")) {
                    tickEscort(p, q, i, o);
                } else if (o.type().equals("defend")) {
                    changed |= tickDefend(p, q, i, o, pr);
                } else if (o.type().equals("kill") && o.spawn() != null) {
                    maybeSpawn(p, q, i, o, o.count() - pr[i]);
                }
            }
            if (!wasDone && finished(q, pr)) announceReady(p, q);
        }
        if (changed) dirty(p);
        return changed;
    }

    private static double sq(double a, double b) { return a * a + b * b; }

    /** Brings a quest's named mobs into the world when a player who needs them comes within 64 blocks of their lair. */
    private static void maybeSpawn(ServerPlayerEntity p, Quest q, int i, Objective o, int need) {
        Content.Spawn sp = o.spawn();
        double[] b = Landmarks.parse(sp.at());
        if (b == null || sq(p.getX() - b[0], p.getZ() - b[1]) > 64 * 64) return;
        ServerWorld w = p.getServerWorld();
        String tag = spawnTag(q, i);
        Box box = new Box(b[0] - 64, w.getBottomY(), b[1] - 64, b[0] + 64, w.getTopY(), b[1] + 64);
        if (!w.getEntitiesByClass(MobEntity.class, box, e -> e.isAlive() && e.getCommandTags().contains(tag)).isEmpty()) return;
        long now = w.getTime();
        Long last = LAST_SPAWN.get(tag);
        if (last != null && now - last < 600) return;
        LAST_SPAWN.put(tag, now);
        for (int k = 0; k < need; k++) {
            int x = (int) Math.floor(b[0]) + (need > 1 ? RNG.nextInt(9) - 4 : 0), z = (int) Math.floor(b[1]) + (need > 1 ? RNG.nextInt(9) - 4 : 0);
            if (spawnOne(w, sp, x, z, tag, p, true) == null) return;
        }
        p.sendMessage(Text.literal(sp.name() + (need > 1 ? " and their band appear!" : " appears!")).formatted(Formatting.RED), true);
        p.playSoundToPlayer(SoundEvents.EVENT_RAID_HORN.value(), SoundCategory.HOSTILE, 0.5f, 1.2f);
    }

    /** One named quest mob on the ground at x, z, set on {@code target}. {@code keep}: it stays when nobody is near. */
    private static MobEntity spawnOne(ServerWorld w, Content.Spawn sp, int x, int z, String tag, LivingEntity target, boolean keep) {
        var type = Registries.ENTITY_TYPE.getOrEmpty(Identifier.of(sp.entity()));
        if (type.isEmpty() || !(type.get().create(w) instanceof MobEntity m)) return null;
        int y = Landmarks.top(w, x, z);
        m.refreshPositionAndAngles(x + 0.5, y, z + 0.5, RNG.nextFloat() * 360f, 0f);
        m.initialize(w, w.getLocalDifficulty(m.getBlockPos()), SpawnReason.EVENT, null);
        if (sp.nbt() != null) {
            try {
                var n = m.writeNbt(new net.minecraft.nbt.NbtCompound());
                n.copyFrom(net.minecraft.nbt.StringNbtReader.parse(sp.nbt()));
                m.readNbt(n);
            } catch (Exception ex) { SaintsAndSins.LOG.warn("Bad spawn nbt for {}: {}", tag, ex.toString()); }
        }
        int lv = sp.level() > 0 ? sp.level() : dev.saintsandsins.rpg.MobLevels.zoneLevel(w.getServer(), x, y, z);
        m.addCommandTag("sas_lv_" + lv);
        m.addCommandTag(tag);
        EntityAttributeInstance hp = m.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH);
        if (hp != null) hp.setBaseValue(sp.health() > 0 ? sp.health() : hp.getBaseValue() * (1 + 0.12 * (lv - 1)));
        EntityAttributeInstance sc = m.getAttributeInstance(EntityAttributes.GENERIC_SCALE);
        if (sc != null && sp.scale() != 1) sc.setBaseValue(sp.scale());
        m.setHealth(m.getMaxHealth());
        if (sp.head() != null) {
            m.equipStack(net.minecraft.entity.EquipmentSlot.HEAD, new ItemStack(item(sp.head())));
            m.setEquipmentDropChance(net.minecraft.entity.EquipmentSlot.HEAD, 0f);
        }
        m.setCustomName(Text.literal(sp.name()));
        m.setCustomNameVisible(true);
        if (keep) m.setPersistent();
        if (target != null) {
            if (m instanceof Angerable a) { a.setAngryAt(target.getUuid()); a.chooseRandomAngerTime(); }
            m.setTarget(target);
        }
        w.spawnEntity(m);
        return m;
    }

    // ---------------------------------------------------------------- escorts

    static final String ESCORT_TAG = "sas_escort";

    /** An escort under way, shared by everyone on the quest. */
    private static final class Escort {
        java.util.UUID id;
        double total, lastX, lastZ;
        int wave, still;
        long tick;
    }

    private static final Map<String, Escort> ESCORTS = new java.util.HashMap<>();

    private static void tickEscort(ServerPlayerEntity p, Quest q, int i, Objective o) {
        Content.Spawn sp = o.spawn();
        double[] a = sp == null ? null : Landmarks.parse(sp.at()), b = Landmarks.parse(o.target());
        if (a == null || b == null) return;
        ServerWorld w = p.getServerWorld();
        String tag = spawnTag(q, i);
        Escort e = ESCORTS.get(tag);
        LivingEntity m = e != null && w.getEntity(e.id) instanceof LivingEntity le && le.isAlive() ? le : null;
        if (m == null) {
            ESCORTS.remove(tag);
            // pick up one left standing when everyone went away, or start a new one when a player comes to the start
            Box box = new Box(p.getX() - 64, w.getBottomY(), p.getZ() - 64, p.getX() + 64, w.getTopY(), p.getZ() + 64);
            m = w.getEntitiesByClass(LivingEntity.class, box, x -> x.isAlive() && x.getCommandTags().contains(tag)).stream().findFirst().orElse(null);
            if (m == null) {
                if (sq(p.getX() - a[0], p.getZ() - a[1]) > 24 * 24) return;
                Long last = LAST_SPAWN.get(tag);
                if (last != null && w.getTime() - last < 300) return;
                LAST_SPAWN.put(tag, w.getTime());
                m = spawnEscort(w, sp, a, tag);
                if (m == null) return;
                say(w, m, "Stay close to me. I won't make it there alone.");
            }
            e = new Escort();
            e.id = m.getUuid();
            e.total = Math.max(1, Math.sqrt(sq(b[0] - a[0], b[1] - a[1])));
            e.lastX = m.getX(); e.lastZ = m.getZ();
            ESCORTS.put(tag, e);
            return;
        }
        long now = w.getTime();
        if (e.tick == now) return;          // already moved this second for another player on the quest
        e.tick = now;
        double dx = b[0] - m.getX(), dz = b[1] - m.getZ(), dist = Math.sqrt(dx * dx + dz * dz);
        List<ServerPlayerEntity> with = escortPlayers(w, q, i, m);
        if (dist <= o.radius()) { escortArrived(w, q, i, o, m, with); return; }
        if (!(m instanceof MobEntity mob)) return;
        if (with.isEmpty()) { mob.getNavigation().stop(); return; }    // waits for the players to catch up
        double step = Math.min(dist, 14);
        int tx = (int) Math.floor(m.getX() + dx / dist * step), tz = (int) Math.floor(m.getZ() + dz / dist * step);
        int ty = Landmarks.top(w, tx, tz);
        mob.getNavigation().startMovingTo(tx + 0.5, ty, tz + 0.5, 1.0);
        // a path that won't go round a cliff or across a river: hop a few blocks along the road
        if (sq(m.getX() - e.lastX, m.getZ() - e.lastZ) < 1) {
            if (++e.still >= 4) {
                int hx = (int) Math.floor(m.getX() + dx / dist * 5), hz = (int) Math.floor(m.getZ() + dz / dist * 5);
                m.requestTeleport(hx + 0.5, Landmarks.top(w, hx, hz), hz + 0.5);
                e.still = 0;
            }
        } else e.still = 0;
        e.lastX = m.getX(); e.lastZ = m.getZ();
        // ambushes, spread evenly along the way
        int n = o.waves().size();
        if (e.wave < n && 1 - dist / e.total >= (e.wave + 1.0) / (n + 1)) {
            Content.Spawn wv = o.waves().get(e.wave++);
            for (int k = 0; k < Math.max(1, wv.count()); k++) {
                double ang = RNG.nextDouble() * Math.PI * 2;
                spawnOne(w, wv, (int) Math.floor(m.getX() + Math.cos(ang) * 10), (int) Math.floor(m.getZ() + Math.sin(ang) * 10), tag + "_wave", m, false);
            }
            say(w, m, "Ambush! Help me!");
            for (ServerPlayerEntity pl : with) pl.playSoundToPlayer(SoundEvents.EVENT_RAID_HORN.value(), SoundCategory.HOSTILE, 0.5f, 1.3f);
        }
    }

    private static LivingEntity spawnEscort(ServerWorld w, Content.Spawn sp, double[] at, String tag) {
        int x = (int) Math.floor(at[0]), z = (int) Math.floor(at[1]);
        MobEntity m;
        if (sp.entity().equals("corinthio:npc")) {
            CorinthioNpcEntity npc = SaintsAndSins.NPC.create(w);
            if (npc == null) return null;
            npc.escort(sp.name(), sp.skin());
            npc.refreshPositionAndAngles(x + 0.5, Landmarks.top(w, x, z), z + 0.5, 0f, 0f);
            m = npc;
        } else {
            m = spawnOne(w, sp, x, z, tag, null, true);
            if (m == null) return null;
            m.setAiDisabled(false);
        }
        EntityAttributeInstance hp = m.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH);
        if (hp != null) hp.setBaseValue(sp.health() > 0 ? sp.health() : 60);
        EntityAttributeInstance sp2 = m.getAttributeInstance(EntityAttributes.GENERIC_MOVEMENT_SPEED);
        if (sp2 != null) sp2.setBaseValue(0.25);
        m.setHealth(m.getMaxHealth());
        m.addCommandTag(tag);
        m.addCommandTag(ESCORT_TAG);
        m.setCustomName(Text.literal(sp.name()));
        if (m instanceof CorinthioNpcEntity) w.spawnEntity(m);
        return m;
    }

    /** Players on this escort within 24 blocks of the one they guard. */
    private static List<ServerPlayerEntity> escortPlayers(ServerWorld w, Quest q, int i, LivingEntity m) {
        List<ServerPlayerEntity> out = new ArrayList<>();
        for (ServerPlayerEntity pl : w.getPlayers()) {
            int[] pr = data(pl).active.get(q.id());
            if (pr != null && i < pr.length && pr[i] < q.objectives().get(i).count() && !pl.isDead() && pl.squaredDistanceTo(m) < 24 * 24) out.add(pl);
        }
        return out;
    }

    private static void escortArrived(ServerWorld w, Quest q, int i, Objective o, LivingEntity m, List<ServerPlayerEntity> with) {
        ESCORTS.remove(spawnTag(q, i));
        say(w, m, "We made it. Thank you, truly.");
        w.spawnParticles(net.minecraft.particle.ParticleTypes.HAPPY_VILLAGER, m.getX(), m.getY() + 1, m.getZ(), 12, 0.4, 0.6, 0.4, 0);
        m.discard();
        for (ServerPlayerEntity pl : with) {
            PlayerData d = data(pl);
            int[] pr = progress(d, q);
            if (pr == null) continue;
            boolean wasDone = finished(q, pr);
            pr[i] = o.count();
            pl.sendMessage(Text.literal(o.label() + ": done").formatted(Formatting.YELLOW), true);
            if (!wasDone && finished(q, pr)) announceReady(pl, q);
            dirty(pl);
            sync(pl);
        }
    }

    private static void escortDied(ServerWorld w, LivingEntity victim) {
        String tag = victim.getCommandTags().stream().filter(t -> t.startsWith("sas_q_")).findFirst().orElse(null);
        if (tag == null) return;
        ESCORTS.remove(tag);
        String name = victim.getCustomName() != null ? victim.getCustomName().getString() : "Your charge";
        for (ServerPlayerEntity pl : w.getPlayers())
            if (pl.squaredDistanceTo(victim) < 96 * 96)
                for (String id : data(pl).active.keySet())
                    if (tag.startsWith("sas_q_" + id + "_")) {
                        pl.sendMessage(Text.literal(name + " has died. Go back to where you met them to try again.").formatted(Formatting.RED), false);
                        break;
                    }
    }

    private static void say(ServerWorld w, LivingEntity m, String line) {
        String name = m.getCustomName() != null ? m.getCustomName().getString() : "";
        Text t = Text.literal(name + " says: ").formatted(Formatting.WHITE).append(Text.literal(line).formatted(Formatting.WHITE));
        for (ServerPlayerEntity pl : w.getPlayers()) if (pl.squaredDistanceTo(m) < 40 * 40) pl.sendMessage(t, false);
    }

    // ---------------------------------------------------------------- defend

    /** When each player's next wave comes, by player and objective. */
    private static final Map<String, Integer> NEXT_WAVE = new java.util.HashMap<>();

    private static boolean tickDefend(ServerPlayerEntity p, Quest q, int i, Objective o, int[] pr) {
        double[] b = Landmarks.parse(o.target());
        if (b == null) return false;
        String key = p.getUuid() + "/" + spawnTag(q, i);
        boolean inside = !p.isDead() && sq(p.getX() - b[0], p.getZ() - b[1]) <= o.radius() * (double) o.radius();
        if (!inside) {
            NEXT_WAVE.remove(key);
            if (pr[i] == 0) return false;
            pr[i] = 0;
            p.sendMessage(Text.literal("You left your post. " + o.label() + " starts over.").formatted(Formatting.RED), false);
            return true;
        }
        if (pr[i] == 0) p.sendMessage(Text.literal(o.label() + ": hold here for " + clock(o.count()) + ".").formatted(Formatting.YELLOW), false);
        int t = pr[i]++;
        if (!o.waves().isEmpty() && t >= NEXT_WAVE.getOrDefault(key, 0)) {
            NEXT_WAVE.put(key, t + Math.max(5, o.every()));
            Content.Spawn wv = o.waves().get((t / Math.max(5, o.every())) % o.waves().size());
            ServerWorld w = p.getServerWorld();
            for (int k = 0; k < Math.max(1, wv.count()); k++) {
                double ang = RNG.nextDouble() * Math.PI * 2, r = o.radius() + 8;
                spawnOne(w, wv, (int) Math.floor(b[0] + Math.cos(ang) * r), (int) Math.floor(b[1] + Math.sin(ang) * r), spawnTag(q, i) + "_wave", p, false);
            }
            p.sendMessage(Text.literal(wv.name() + (wv.count() > 1 ? "s are coming!" : " is coming!")).formatted(Formatting.RED), true);
            p.playSoundToPlayer(SoundEvents.EVENT_RAID_HORN.value(), SoundCategory.HOSTILE, 0.5f, 1.1f);
        }
        if (pr[i] >= o.count()) { NEXT_WAVE.remove(key); p.sendMessage(Text.literal(o.label() + ": done").formatted(Formatting.YELLOW), true); }
        return true;
    }

    private static String clock(int s) { return s / 60 + ":" + String.format("%02d", s % 60); }

    // ---------------------------------------------------------------- talking to NPCs

    public static void interact(ServerPlayerEntity p, CorinthioNpcEntity npc) {
        if (!Corinthio.isActive(p.getServer())) {
            p.sendMessage(Text.literal("This soul only stirs in the lands of Corinthio.").formatted(Formatting.GRAY), true);
            return;
        }
        if (npc.npcId().equals("escort")) { say(p.getServerWorld(), npc, "Lead on. I'm right behind you."); return; }
        PlayerData d = data(p);
        if (d.faction == null) { Net.ui(p, "faction", new JsonObject()); return; }
        String nid = npc.npcId();
        Npc def = Content.NPCS.get(nid);

        // "speak with" objectives
        boolean changed = false;
        for (Map.Entry<String, int[]> e : d.active.entrySet()) {
            Quest q = Content.QUESTS.get(e.getKey());
            if (q == null) continue;
            int[] pr = progress(d, q);
            boolean wasDone = finished(q, pr);
            for (int i = 0; i < q.objectives().size(); i++) {
                Objective o = q.objectives().get(i);
                if (o.type().equals("talk") && o.target().equals(nid) && pr[i] < o.count()) {
                    pr[i] = o.count();
                    changed = true;
                    p.sendMessage(Text.literal(o.label() + ": done").formatted(Formatting.YELLOW), true);
                }
            }
            if (!wasDone && finished(q, pr)) announceReady(p, q);
        }
        if (changed) { dirty(p); sync(p); }

        JsonObject j = new JsonObject();
        j.addProperty("entity", npc.getId());
        j.addProperty("name", def != null ? def.name() : npc.npcName());
        j.addProperty("title", def != null ? def.title() : "");
        j.addProperty("faction", def != null && def.faction() != null ? def.faction().id : "");
        JsonArray opts = new JsonArray();
        if (hostile(d, nid)) {
            j.addProperty("text", "Begone, " + p.getName().getString() + ". Your kind are not welcome here.");
        } else {
            j.addProperty("text", fill(def != null ? directions(npc, def, dev.saintsandsins.npc.Routine.greeting(npc, def, valleyManners(p, def))) : "...", p, d));
            for (Quest q : Content.QUESTS.values()) {
                Status s = status(d, q);
                String kind = s == Status.AVAILABLE && q.giver().equals(nid) ? "available"
                        : s == Status.READY && q.turnIn().equals(nid) ? "ready"
                        : s == Status.ACTIVE && q.turnIn().equals(nid) ? "active" : null;
                if (kind == null) continue;
                JsonObject o = new JsonObject();
                o.addProperty("id", q.id());
                o.addProperty("title", q.shownTitle());
                o.addProperty("status", kind);
                opts.add(o);
            }
        }
        j.add("options", opts);
        j.addProperty("vendor", !hostile(d, nid) && dev.saintsandsins.rpg.RpgContent.VENDORS.containsKey(nid));
        if (!hostile(d, nid)) dev.saintsandsins.econ.Econ.services(p, npc, def, j);
        Net.ui(p, "dialogue", j);
    }

    /** Shopkeepers in the well-to-do valley towns are polite to Half-Squatch customers, just a little too carefully. */
    private static final String[] COOL = {
            "Oh. Yes. What can I do for you?",
            "We get all sorts through here. What is it you need?",
            "Mind the rug, $N. Now, what can I get you?",
            "Prices are as marked. What can I do for you?",
            "I'll need the coin before I wrap anything, $N. House rule.",
            "You're a long way down from the hills. What brings you in?",
            "You speak very well. What can I get you?"
    };
    private static final java.util.Set<String> VALLEY_TOWNS = java.util.Set.of("Three Forks", "Banner Elk", "Valle Crucis");
    private static final java.util.Set<String> SHOP_ROLES = java.util.Set.of("innkeeper", "banker", "auctioneer", "general", "armorer", "weaponsmith", "trainer", "profession", "mounts", "riding", "flightmaster");

    private static final java.util.LinkedHashMap<String, String> PLACES = new java.util.LinkedHashMap<>();
    static {
        PLACES.put("innkeeper", "The inn"); PLACES.put("banker", "The bank"); PLACES.put("auctioneer", "The auction house");
        PLACES.put("general", "General goods"); PLACES.put("armorer", "The armorer"); PLACES.put("weaponsmith", "The weaponsmith");
        PLACES.put("trainer", "Trainers of the callings"); PLACES.put("profession", "Trade masters"); PLACES.put("flightmaster", "The hawk roost");
    }

    /** The watch answer "Where is the bank?": who keeps each service in this town, and which way. */
    static String directions(CorinthioNpcEntity self, Content.Npc def, String greeting) {
        if (!"guard".equals(def.role()) || !def.json().has("town")) return greeting;
        String town = def.json().get("town").getAsString();
        java.util.Map<String, CorinthioNpcEntity> found = new java.util.HashMap<>();
        for (CorinthioNpcEntity e : self.getWorld().getEntitiesByClass(CorinthioNpcEntity.class, self.getBoundingBox().expand(160), e -> true)) {
            Content.Npc o = Content.NPCS.get(e.npcId());
            if (o == null || !o.json().has("town") || !town.equals(o.json().get("town").getAsString()) || !PLACES.containsKey(o.role())) continue;
            CorinthioNpcEntity was = found.get(o.role());
            if (was == null || e.squaredDistanceTo(self) < was.squaredDistanceTo(self)) found.put(o.role(), e);
        }
        if (found.isEmpty()) return greeting;
        StringBuilder sb = new StringBuilder(greeting).append("\n");
        for (var place : PLACES.entrySet()) {
            CorinthioNpcEntity e = found.get(place.getKey());
            if (e == null) continue;
            double dx = e.getX() - self.getX(), dz = e.getZ() - self.getZ();
            int paces = (int) Math.round(Math.hypot(dx, dz));
            String[] dirs = {"east", "south-east", "south", "south-west", "west", "north-west", "north", "north-east"};
            String dir = dirs[Math.floorMod((int) Math.round(Math.atan2(dz, dx) / (Math.PI / 4)), 8)];
            Content.Npc o = Content.NPCS.get(e.npcId());
            sb.append("\n").append(place.getValue()).append(": ").append(place.getKey().equals("trainer") || place.getKey().equals("profession") ? "" : o.name() + ", ")
                    .append(paces < 8 ? "right here." : paces + " paces " + dir + ".");
        }
        return sb.toString();
    }

    static String valleyManners(ServerPlayerEntity p, Content.Npc def) {
        var o = def.json();
        if (dev.saintsandsins.rpg.Rpg.data(p).race != dev.saintsandsins.rpg.Race.CAIN || !o.has("town") || !o.has("role")) return def.greeting();
        if (!VALLEY_TOWNS.contains(o.get("town").getAsString()) || !SHOP_ROLES.contains(o.get("role").getAsString())) return def.greeting();
        if (p.getRandom().nextInt(3) != 0) return def.greeting();
        return COOL[p.getRandom().nextInt(COOL.length)];
    }

    static String fill(String text, ServerPlayerEntity p, PlayerData d) {
        return text.replace("$N", p.getName().getString()).replace("$F", d.faction != null ? d.faction.displayName : "stranger");
    }

    // ---------------------------------------------------------------- client actions

    static void act(ServerPlayerEntity p, String action, String a, String b, int entity) {
        if (!Corinthio.isActive(p.getServer())) return;
        PlayerData d = data(p);
        switch (action) {
            case "pick_faction" -> pickFaction(p, d, a, b);
            case "create" -> Creation.create(p, a);
            case "cine_choice" -> Prologue.choose(p, a);
            case "cine_skip" -> Prologue.skip(p);
            case "quest_abandon" -> {
                Quest q = Content.QUESTS.get(a);
                if (d.active.remove(a) != null) {
                    if (q != null) takeProvided(p, q);
                    dirty(p);
                    sync(p);
                    p.sendMessage(Text.literal((q != null ? q.title() : a) + " abandoned.").formatted(Formatting.YELLOW), false);
                }
            }
            case "quest_share" -> share(p, d, a);
            case "quest_accept" -> {
                if (entity != FROM_ITEM && entity != SHARED) { npcQuest(p, d, action, a, entity); return; }
                Quest q = Content.QUESTS.get(a);
                if (q == null || status(d, q) != Status.AVAILABLE) return;
                if (entity == FROM_ITEM) {
                    String st = q.extra().starter();
                    if (st == null || count(p, "corinthio:" + st) == 0) return;
                    take(p, "corinthio:" + st, 1);
                } else {
                    java.util.Set<String> offers = SHARE_OFFERS.get(p.getUuid());
                    if (offers == null || !offers.remove(q.id())) return;
                }
                accept(p, d, q);
            }
            case "quest_view", "quest_complete" -> npcQuest(p, d, action, a, entity);
            default -> dev.saintsandsins.rpg.Rpg.act(p, action, a, b, entity);
        }
    }

    /** The quest window's entity for a quest started from an item, and for one a party member shared. */
    static final int FROM_ITEM = -2, SHARED = -3;
    private static final Map<java.util.UUID, java.util.Set<String>> SHARE_OFFERS = new java.util.HashMap<>();

    private static void accept(ServerPlayerEntity p, PlayerData d, Quest q) {
        int[] pr = new int[q.objectives().size()];
        d.active.put(q.id(), pr);
        // the quest's own tools: the net, the bottle, the torch
        for (Objective o : q.objectives())
            if (o.item() != null && count(p, "corinthio:" + o.item()) == 0) giveQuestItem(p, "corinthio:" + o.item());
        refreshCollect(p, d);
        dirty(p);
        p.sendMessage(Text.literal("Quest accepted: ").formatted(Formatting.YELLOW).append(Text.literal(q.shownTitle()).formatted(Formatting.GOLD)), false);
        p.playSoundToPlayer(SoundEvents.ITEM_BOOK_PAGE_TURN, SoundCategory.PLAYERS, 1f, 1f);
        if (finished(q, progress(d, q))) announceReady(p, q);     // a breadcrumb: just go and see them
        sync(p);
    }

    private static void takeProvided(ServerPlayerEntity p, Quest q) {
        for (Objective o : q.objectives()) if (o.item() != null) take(p, "corinthio:" + o.item(), Integer.MAX_VALUE);
    }

    /** Quest sharing: party members nearby are offered the quest, if they could take it. */
    private static void share(ServerPlayerEntity p, PlayerData d, String id) {
        Quest q = Content.QUESTS.get(id);
        if (q == null || !d.active.containsKey(id)) return;
        List<ServerPlayerEntity> party = dev.saintsandsins.rpg.Party.sharers(p, p);
        if (party.size() < 2) { dev.saintsandsins.rpg.Combat.err(p, "You are not in a party, or no one in it is close by."); return; }
        for (ServerPlayerEntity m : party) {
            if (m == p) continue;
            PlayerData md = data(m);
            String who = m.getName().getString();
            switch (status(md, q)) {
                case ACTIVE, READY -> p.sendMessage(Text.literal(who + " is already on that quest.").formatted(Formatting.YELLOW), false);
                case DONE -> p.sendMessage(Text.literal(who + " has completed that quest.").formatted(Formatting.YELLOW), false);
                case NONE -> p.sendMessage(Text.literal(who + " can't take that quest.").formatted(Formatting.YELLOW), false);
                case AVAILABLE -> {
                    SHARE_OFFERS.computeIfAbsent(m.getUuid(), k -> new java.util.HashSet<>()).add(q.id());
                    sendQuest(m, md, q, "offer", p.getName().getString() + " has shared a quest with you.\n\n" + q.text(), SHARED);
                    p.sendMessage(Text.literal("Sharing quest with " + who + "...").formatted(Formatting.YELLOW), false);
                }
            }
        }
    }

    /** A Corinthio item with use type "quest" was used from the bags: it may start a quest, or be a quest's tool. */
    public static void useItem(ServerPlayerEntity p, String itemId) {
        if (!Corinthio.isActive(p.getServer())) return;
        PlayerData d = data(p);
        for (Quest q : Content.QUESTS.values()) {
            if (!itemId.equals(q.extra().starter())) continue;
            switch (status(d, q)) {
                case AVAILABLE -> sendQuest(p, d, q, "offer", q.text(), FROM_ITEM);
                case NONE -> dev.saintsandsins.rpg.Combat.err(p, "You can't take up this quest yet.");
                default -> dev.saintsandsins.rpg.Combat.err(p, "You have already taken up this quest.");
            }
            return;
        }
        String why = null;
        for (String id : List.copyOf(d.active.keySet())) {
            Quest q = Content.QUESTS.get(id);
            if (q == null) continue;
            int[] pr = progress(d, q);
            boolean wasDone = finished(q, pr);
            for (int i = 0; i < q.objectives().size(); i++) {
                Objective o = q.objectives().get(i);
                if (!o.type().equals("use") || !itemId.equals(o.item()) || pr[i] >= o.count()) continue;
                double[] at = Landmarks.parse(o.target());
                ServerWorld w = p.getServerWorld();
                if (at != null) {
                    if (sq(p.getX() - at[0], p.getZ() - at[1]) > o.radius() * (double) o.radius()) { why = "You are not in the right place."; continue; }
                    w.spawnParticles(net.minecraft.particle.ParticleTypes.FLAME, p.getX(), p.getY() + 1, p.getZ(), 20, 0.6, 0.8, 0.6, 0.02);
                } else {
                    LivingEntity t = useTarget(p, q, i, o);
                    if (t == null) { why = "There is no valid target in range."; continue; }
                    w.spawnParticles(net.minecraft.particle.ParticleTypes.SOUL, t.getX(), t.getY() + 1, t.getZ(), 16, 0.4, 0.6, 0.4, 0.02);
                    w.playSound(null, t.getX(), t.getY(), t.getZ(), SoundEvents.PARTICLE_SOUL_ESCAPE.value(), SoundCategory.PLAYERS, 1f, 1f);
                    dev.saintsandsins.rpg.Party.untag(t);
                    t.discard();
                }
                pr[i]++;
                p.sendMessage(Text.literal(o.label() + ": " + (o.count() > 1 ? pr[i] + "/" + o.count() : "done")).formatted(Formatting.YELLOW), true);
                p.playSoundToPlayer(SoundEvents.BLOCK_NOTE_BLOCK_CHIME.value(), SoundCategory.PLAYERS, 0.6f, 1.4f);
                if (!wasDone && finished(q, pr)) announceReady(p, q);
                dirty(p);
                sync(p);
                return;
            }
        }
        dev.saintsandsins.rpg.Combat.err(p, why != null ? why : "You have no use for that now.");
    }

    /** The mob a quest item is used on: your target if it is one, else the nearest one in range. */
    private static LivingEntity useTarget(ServerPlayerEntity p, Quest q, int i, Objective o) {
        double r = o.radius();
        Entity t = p.getServerWorld().getEntityById(dev.saintsandsins.rpg.Combat.live(p).targetId);
        if (t instanceof LivingEntity le && le.isAlive() && !(le instanceof ServerPlayerEntity)
                && matches(o.target(), Registries.ENTITY_TYPE.getId(le.getType()).toString()) && p.squaredDistanceTo(le) <= r * r) return le;
        return p.getServerWorld().getEntitiesByClass(LivingEntity.class, p.getBoundingBox().expand(r),
                        e -> e.isAlive() && !(e instanceof ServerPlayerEntity) && matches(o.target(), Registries.ENTITY_TYPE.getId(e.getType()).toString()))
                .stream().min(java.util.Comparator.comparingDouble(p::squaredDistanceTo)).orElse(null);
    }

    private static void npcQuest(ServerPlayerEntity p, PlayerData d, String action, String a, int entity) {
        switch (action) {
            case "quest_view", "quest_accept", "quest_complete" -> {
                Entity e = p.getServerWorld().getEntityById(entity);
                if (!(e instanceof CorinthioNpcEntity npc) || p.squaredDistanceTo(npc) > 12 * 12) return;
                Quest q = Content.QUESTS.get(a);
                if (q == null || hostile(d, npc.npcId())) return;
                String nid = npc.npcId();
                Status s = status(d, q);
                switch (action) {
                    case "quest_view" -> {
                        if (s == Status.AVAILABLE && q.giver().equals(nid)) sendQuest(p, d, q, "offer", q.text(), entity);
                        else if (s == Status.ACTIVE && q.turnIn().equals(nid)) sendQuest(p, d, q, "progress", q.progress(), entity);
                        else if (s == Status.READY && q.turnIn().equals(nid)) sendQuest(p, d, q, "complete", q.complete(), entity);
                    }
                    case "quest_accept" -> {
                        if (s == Status.AVAILABLE && q.giver().equals(nid)) accept(p, d, q);
                    }
                    case "quest_complete" -> complete(p, d, q, nid);
                    default -> {}
                }
            }
            default -> {}
        }
    }

    static void pickFaction(ServerPlayerEntity p, PlayerData d, String a, String b) {
        if (d.faction != null) return;
        Faction f = Faction.byId(a);
        if (f == null) return;
        Sin sin = Sin.byId(b);
        if (f == Faction.MISHI && sin == null && !"later".equals(b)) return;
        d.faction = f;
        d.sin = f == Faction.MISHI ? sin : null;
        for (Faction o : Faction.values()) d.rep[o.ordinal()] = f.startingRepWith(o);
        dirty(p);
        sync(p);
        Text who = Text.literal(f.displayName).withColor(f.color & 0xFFFFFF);
        p.sendMessage(Text.literal("You have pledged yourself to ").append(who)
                .append(sin != null ? Text.literal(", in the service of " + sin.displayName) : Text.empty()).append("."), false);
        p.getServer().getPlayerManager().broadcast(Text.literal(p.getName().getString() + " has joined ").formatted(Formatting.GRAY).append(who), false);
        p.playSoundToPlayer(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundCategory.PLAYERS, 0.6f, 1f);
    }

    private static void complete(ServerPlayerEntity p, PlayerData d, Quest q, String nid) {
        refreshCollect(p, d);
        if (status(d, q) != Status.READY || !q.turnIn().equals(nid)) { sync(p); return; }
        for (Objective o : q.objectives()) if (o.type().equals("collect")) take(p, o.target(), o.count());
        takeProvided(p, q);
        d.active.remove(q.id());
        d.done.add(q.id());
        if (q.repeat() != null) d.repeats.put(q.id(), period(q.repeat()));
        int xp = (int) Math.round(q.xp() * dev.saintsandsins.rpg.Rpg.QUEST_XP_SCALE);
        for (ItemReward r : q.items()) dev.saintsandsins.rpg.Rpg.reward(p, r.item(), r.count());
        String pick = dev.saintsandsins.rpg.Rpg.bestChoice(p, q.choice());
        if (pick != null) dev.saintsandsins.rpg.Rpg.reward(p, Identifier.of("corinthio", pick), 1);
        for (Map.Entry<Faction, Integer> e : q.rep().entrySet()) addRep(p, d, e.getKey(), e.getValue());
        dirty(p);
        p.sendMessage(Text.literal(q.shownTitle() + " completed.").formatted(Formatting.GOLD), false);
        if (xp > 0) { p.sendMessage(Text.literal("Experience gained: " + xp + ".").formatted(Formatting.LIGHT_PURPLE), false); dev.saintsandsins.rpg.Rpg.giveXp(p, xp); }
        p.playSoundToPlayer(SoundEvents.ENTITY_PLAYER_LEVELUP, SoundCategory.PLAYERS, 0.6f, 1.1f);
        sync(p);
    }

    public static void addRep(ServerPlayerEntity p, PlayerData d, Faction f, int amount) {
        int before = d.rep[f.ordinal()];
        int after = Math.max(Faction.MIN_REP, Math.min(Faction.MAX_REP, before + amount));
        d.rep[f.ordinal()] = after;
        p.sendMessage(Text.literal("Your reputation with " + f.displayName + " has " + (amount >= 0 ? "increased" : "decreased")
                + " by " + Math.abs(amount) + ".").withColor(amount >= 0 ? 0x8080FF : 0xFF6060), false);
        if (!Faction.standing(before).equals(Faction.standing(after)))
            p.sendMessage(Text.literal("You are now " + Faction.standing(after) + " with " + f.displayName + ".").formatted(Formatting.AQUA), false);
    }

    private static void sendQuest(ServerPlayerEntity p, PlayerData d, Quest q, String mode, String text, int entity) {
        JsonObject j = new JsonObject();
        j.addProperty("id", q.id());
        j.addProperty("entity", entity);
        j.addProperty("mode", mode);
        j.addProperty("title", q.shownTitle());
        j.addProperty("text", fill(text, p, d));
        j.add("objectives", objectives(d, q));
        j.add("rewards", rewards(q, p));
        Net.ui(p, "quest", j);
    }

    private static JsonArray objectives(PlayerData d, Quest q) {
        int[] pr = progress(d, q);
        JsonArray a = new JsonArray();
        for (int i = 0; i < q.objectives().size(); i++) {
            Objective o = q.objectives().get(i);
            JsonObject j = new JsonObject();
            j.addProperty("label", o.label());
            j.addProperty("have", pr != null ? pr[i] : 0);
            j.addProperty("need", o.count());
            if (o.type().equals("progress")) j.addProperty("show", (pr != null ? pr[i] : 0) + "%");
            else if (o.type().equals("defend")) j.addProperty("show", clock(pr != null ? pr[i] : 0) + " / " + clock(o.count()));
            a.add(j);
        }
        return a;
    }

    private static JsonArray rewards(Quest q, ServerPlayerEntity p) {
        List<String> l = new ArrayList<>();
        if (q.xp() > 0) l.add(Math.round(q.xp() * dev.saintsandsins.rpg.Rpg.QUEST_XP_SCALE) + " experience");
        for (ItemReward r : q.items()) l.add(dev.saintsandsins.rpg.Rpg.rewardName(r.item(), r.count()));
        String pick = dev.saintsandsins.rpg.Rpg.bestChoice(p, q.choice());
        if (pick != null) l.add(dev.saintsandsins.rpg.Rpg.rewardName(Identifier.of("corinthio", pick), 1) + " (chosen for your calling)");
        q.rep().forEach((f, v) -> l.add((v >= 0 ? "+" : "") + v + " reputation with " + f.displayName));
        JsonArray a = new JsonArray();
        l.forEach(a::add);
        return a;
    }

    // ---------------------------------------------------------------- sync

    public static void sync(ServerPlayerEntity p) {
        boolean active = Corinthio.isActive(p.getServer());
        JsonObject j = new JsonObject();
        j.addProperty("active", active);
        if (!active) { Net.ui(p, "sync", j); return; }
        PlayerData d = data(p);
        j.addProperty("faction", d.faction != null ? d.faction.id : "");
        j.addProperty("sin", d.sin != null ? d.sin.name() : "");
        JsonObject rep = new JsonObject();
        for (Faction f : Faction.values()) rep.addProperty(f.id, d.rep[f.ordinal()]);
        j.add("rep", rep);
        JsonArray qs = new JsonArray();
        for (String id : d.active.keySet()) {
            Quest q = Content.QUESTS.get(id);
            if (q == null) continue;
            JsonObject o = new JsonObject();
            o.addProperty("id", q.id());
            o.addProperty("title", q.shownTitle());
            o.addProperty("text", fill(q.text(), p, d));
            o.addProperty("ready", status(d, q) == Status.READY);
            Npc n = Content.NPCS.get(q.turnIn());
            o.addProperty("turn_in", n != null ? n.name() : "");
            o.add("objectives", objectives(d, q));
            o.add("rewards", rewards(q, p));
            qs.add(o);
        }
        j.add("quests", qs);
        JsonObject markers = new JsonObject();
        for (String nid : Content.NPCS.keySet()) {
            String m = marker(d, nid);
            if (!m.isEmpty()) markers.addProperty(nid, m);
        }
        j.add("markers", markers);
        Net.ui(p, "sync", j);
    }
}
