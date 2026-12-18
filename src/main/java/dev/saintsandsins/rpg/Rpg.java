package dev.saintsandsins.rpg;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import dev.saintsandsins.Corinthio;
import dev.saintsandsins.CorinthioState;
import dev.saintsandsins.Net;
import dev.saintsandsins.QuestService;
import dev.saintsandsins.npc.CorinthioNpcEntity;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.passive.AnimalEntity;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.item.ItemStack;
import net.minecraft.network.packet.s2c.play.UpdateSelectedSlotS2CPacket;
import net.minecraft.registry.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameRules;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The character system: callings, levels and experience, gear on the paper doll, bags, coin, vendors, loot,
 * consumables and the action bar. Every request from a client is checked here before anything changes.
 */
public final class Rpg {
    private Rpg() {}

    public static final double QUEST_XP_SCALE = 5;   // quest JSON "xp" values are multiplied by this

    public static void init() {
        RpgContent.init();
        dev.saintsandsins.econ.Econ.init();
        dev.saintsandsins.prof.Professions.init();
        Party.init();
        Instances.init();
        ServerTickEvents.END_SERVER_TICK.register(Rpg::tick);
        ServerEntityEvents.ENTITY_LOAD.register((e, w) -> {
            if (e instanceof MobEntity m && Corinthio.isActive(w.getServer())) MobLevels.onLoad(m, w.getServer());
        });
        ServerLivingEntityEvents.AFTER_DEATH.register(Rpg::onDeath);
        // the world's anvils, grindstones, enchanting and crafting tables and furnaces are scenery: gear is made by professions
        net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.register((pl, w, hand, hit) -> {
            if (w.isClient || pl.isCreative() || !(pl instanceof ServerPlayerEntity p) || !Corinthio.isActive(p.getServer())) return net.minecraft.util.ActionResult.PASS;
            var b = w.getBlockState(hit.getBlockPos()).getBlock();
            if (b instanceof net.minecraft.block.AnvilBlock || b instanceof net.minecraft.block.GrindstoneBlock || b instanceof net.minecraft.block.CraftingTableBlock
                    || b instanceof net.minecraft.block.EnchantingTableBlock || b instanceof net.minecraft.block.LoomBlock || b instanceof net.minecraft.block.StonecutterBlock
                    || b instanceof net.minecraft.block.AbstractFurnaceBlock || b instanceof net.minecraft.block.BrewingStandBlock || b instanceof net.minecraft.block.AbstractCauldronBlock) {
                Combat.err(p, "You can't use that.");
                return net.minecraft.util.ActionResult.FAIL;
            }
            return net.minecraft.util.ActionResult.PASS;
        });
        // the world is fixed, as in the classic game: nothing is broken (gathering nodes start a cast instead; see Professions)
        net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents.BEFORE.register((w, pl, pos, st, be) ->
                pl.isCreative() || !(pl instanceof ServerPlayerEntity p) || !Corinthio.isActive(p.getServer()));
        // item frames and armour stands don't take your weapon
        net.fabricmc.fabric.api.event.player.UseEntityCallback.EVENT.register((pl, w, hand, e, hit) ->
                !w.isClient && !pl.isCreative() && (e instanceof net.minecraft.entity.decoration.ItemFrameEntity || e instanceof net.minecraft.entity.decoration.ArmorStandEntity)
                        && pl instanceof ServerPlayerEntity p && Corinthio.isActive(p.getServer()) ? net.minecraft.util.ActionResult.FAIL : net.minecraft.util.ActionResult.PASS);
        ServerPlayConnectionEvents.JOIN.register((h, s, server) -> server.execute(() -> onJoin(h.player)));
        ServerPlayConnectionEvents.DISCONNECT.register((h, server) -> {
            if (Corinthio.isActive(server)) { RpgData d = data(h.player); d.lastSeen = System.currentTimeMillis(); d.atHearth = Territory.restArea(h.player); dirty(h.player); }
            Combat.forget(h.player);
        });
        ServerPlayerEvents.AFTER_RESPAWN.register((o, n, alive) -> { Combat.live(n).gearHash = 0; Combat.live(n).lastSync = ""; });
        ServerLifecycleEvents.SERVER_STARTED.register(s -> {
            if (!Corinthio.isActive(s)) return;
            // health comes back through Spirit and food, not a full hunger bar
            s.getGameRules().get(GameRules.NATURAL_REGENERATION).set(false, s);
            s.getGameRules().get(GameRules.KEEP_INVENTORY).set(true, s);   // death costs you a run back, not your bags
            s.getGameRules().get(GameRules.DO_MOB_LOOT).set(false, s);
            // the world doesn't change: creepers and endermen don't move blocks, fire doesn't spread
            s.getGameRules().get(GameRules.DO_MOB_GRIEFING).set(false, s);
            s.getGameRules().get(GameRules.DO_FIRE_TICK).set(false, s);     // creatures drop their own loot (corpses), not rotten flesh and XP orbs
        });
        ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((s, rm, ok) -> {
            if (Corinthio.isActive(s)) for (ServerPlayerEntity p : s.getPlayerManager().getPlayerList()) sendDefs(p);
        });
    }

    public static RpgData data(ServerPlayerEntity p) { return QuestService.data(p).rpg; }
    public static void dirty(ServerPlayerEntity p) { CorinthioState.of(p.getServer()).markDirty(); }

    private static void onJoin(ServerPlayerEntity p) {
        if (!Corinthio.isActive(p.getServer())) { Stats.clear(p); return; }
        sendDefs(p);
        Combat.Live L = Combat.live(p);
        L.gearHash = 0; L.lastSync = "";
        RpgData d = data(p);
        if (d.calling != null) migrateTraining(d); else d.trainVer = 1;

        // time away fills the rested pool: 5% of a level per 8 hours at a hearth, a quarter of that elsewhere
        if (d.lastSeen > 0 && d.level < RpgData.MAX_LEVEL) {
            double hours = (System.currentTimeMillis() - d.lastSeen) / 3_600_000.0;
            int gain = (int) (RpgData.xpToNext(d.level) * 0.05 * hours / 8 * (d.atHearth ? 1 : 0.25));
            if (gain > 0) d.rested = Math.min(d.restedCap(), d.rested + gain);
        }
        d.lastSeen = System.currentTimeMillis();
        if (d.rested > 0) p.sendMessage(Text.literal("You feel rested.").withColor(0x6FA8FF), false);
        dirty(p);
    }

    public static void sendDefs(ServerPlayerEntity p) { Net.ui(p, "defs", RpgContent.CLIENT_DEFS); }

    // ------------------------------------------------------------------ gear access

    public static ItemStack getGear(ServerPlayerEntity p, RpgData d, EquipSlot slot) {
        if (slot == EquipSlot.MAIN_HAND) return p.getInventory().main.get(0);
        if (slot == EquipSlot.OFF_HAND) return p.getInventory().offHand.get(0);
        if (slot.vanilla != null) return p.getInventory().armor.get(slot.vanilla.getEntitySlotId());
        return d.gear.getOrDefault(slot, ItemStack.EMPTY);
    }

    public static void setGear(ServerPlayerEntity p, RpgData d, EquipSlot slot, ItemStack s) {
        if (slot == EquipSlot.MAIN_HAND) p.getInventory().main.set(0, s);
        else if (slot == EquipSlot.OFF_HAND) p.getInventory().offHand.set(0, s);
        else if (slot.vanilla != null) p.getInventory().armor.set(slot.vanilla.getEntitySlotId(), s);
        else if (s.isEmpty()) d.gear.remove(slot);
        else d.gear.put(slot, s);
        dirty(p);
    }

    /** A usable bag position (see Bags). */
    public static boolean isBag(ServerPlayerEntity p, int slot) { return Bags.valid(p, slot); }

    public static int freeBagSlot(ServerPlayerEntity p, int except) { return Bags.free(p, except); }

    /** Puts a stack in the bags (stacking first), dropping it at your feet if they are full. */
    public static void give(ServerPlayerEntity p, ItemStack s) {
        if (giveNoDrop(p, s)) return;
        Combat.err(p, "Inventory is full.");
        var e = new net.minecraft.entity.ItemEntity(p.getWorld(), p.getX(), p.getY() + 0.5, p.getZ(), s);
        e.setPickupDelay(40);
        e.setOwner(p.getUuid());   // only you can pick it up again
        p.getWorld().spawnEntity(e);
    }

    /** Puts a stack in the bags, stacking first. False, with what is left still in the stack, if they are full. */
    public static boolean giveNoDrop(ServerPlayerEntity p, ItemStack s) {
        for (int i : Bags.order(p)) {
            ItemStack o = Bags.get(p, i);
            if (!o.isEmpty() && ItemStack.areItemsAndComponentsEqual(o, s) && o.getCount() < o.getMaxCount()) {
                int n = Math.min(s.getCount(), o.getMaxCount() - o.getCount());
                o.increment(n); s.decrement(n);
                if (s.isEmpty()) { Bags.flush(p); return true; }
            }
        }
        int f = Bags.free(p, -1);
        if (f < 0) { Bags.flush(p); return false; }
        Bags.set(p, f, s);
        return true;
    }

    public static int[] bagOrder(ServerPlayerEntity p) { return Bags.order(p); }

    // ------------------------------------------------------------------ tick

    private static final Set<UUID> SYNC_NOW = new HashSet<>();
    public static void syncSoon(ServerPlayerEntity p) { SYNC_NOW.add(p.getUuid()); }

    private static void tick(MinecraftServer s) {
        if (!Corinthio.isActive(s)) return;
        for (ServerWorld w : s.getWorlds()) Combat.tickAuras(w);
        long t = s.getTicks();
        for (ServerPlayerEntity p : s.getPlayerManager().getPlayerList()) {
            RpgData d = data(p);
            Combat.Live L = Combat.live(p);
            // the main hand is always hotbar slot 0
            if (p.getInventory().selectedSlot != 0) {
                p.getInventory().selectedSlot = 0;
                p.networkHandler.sendPacket(new UpdateSelectedSlotS2CPacket(0));
            }
            if (t % 10 == 0 && !p.isCreative()) checkGear(p, d);
            Bags.flush(p);
            if (t % 20 == 7) Bags.sweep(p);
            // nothing is placed, poured, lit or tilled: Minecraft's adventure-mode rule, which the client honours too
            if (p.getAbilities().allowModifyWorld != p.isCreative()) { p.getAbilities().allowModifyWorld = p.isCreative(); p.sendAbilitiesUpdate(); }
            // gear changed (or first tick, or respawn): recompute stats
            long gh = gearHash(p, d);
            if (gh != L.gearHash || t % 20 == 0) refreshStats(p, d, L, gh);
            if (!L.initialised) { L.initialised = true; L.resource = d.calling != null && d.calling.resource == Calling.Resource.FAITH ? L.stats.maxMana : d.calling != null && d.calling.resource == Calling.Resource.RAGE ? 0 : L.stats.maxMana; }
            Combat.tickCast(p, d, L);
            Combat.tickQueue(p, d, L);
            regen(p, d, L, t);
            if (t % 20 == 0) { p.getHungerManager().setFoodLevel(20); p.getHungerManager().setSaturationLevel(5); }
            if (SYNC_NOW.remove(p.getUuid()) || t % 4 == 0) sync(p, d, L);
        }
    }

    private static long gearHash(ServerPlayerEntity p, RpgData d) {
        long h = 17 + d.level * 31L + (d.calling != null ? d.calling.ordinal() * 7919L : 0);
        for (EquipSlot slot : EquipSlot.values()) {
            ItemStack st = getGear(p, d, slot);
            String id = st.isEmpty() ? "" : st.getOrDefault(RpgContent.ITEM_ID, "");
            h = h * 1000003L + id.hashCode() + slot.ordinal() + (Durability.broken(st) ? 99991 : 0);
        }
        for (Combat.Aura a : Combat.auras(p)) if (a.stats != null) h = h * 31 + a.id.hashCode() + a.end;
        return h;
    }

    public static void refreshStats(ServerPlayerEntity p) { refreshStats(p, data(p), Combat.live(p), gearHash(p, data(p))); }

    private static void refreshStats(ServerPlayerEntity p, RpgData d, Combat.Live L, long hash) {
        L.stats = Stats.compute(p, d, Combat.auras(p));
        L.stats.apply(p);
        L.gearHash = hash;
        if (d.calling != null && (d.calling.resource == Calling.Resource.MANA || d.calling.resource == Calling.Resource.FAITH)) L.resource = Math.min(L.resource, L.stats.maxMana);
    }

    /** Pilgrim's Cross is Corinthio's inn: within 40 blocks of its centre you rest. */
    static boolean atHearth(ServerPlayerEntity p) {
        var st = dev.saintsandsins.CorinthioState.of(p.getServer());
        if (!st.hubBuilt) return false;
        double dx = p.getX() - st.hubX, dz = p.getZ() - st.hubZ;
        return dx * dx + dz * dz < 40 * 40;
    }

    private static void regen(ServerPlayerEntity p, RpgData d, Combat.Live L, long t) {
        // resting at the hearth while online, at the same rate as offline (once a minute)
        if (t % 20 == 0) Territory.tick(p, L);
        if (t % 1200 == 0 && d.level < RpgData.MAX_LEVEL && Territory.restArea(p) && d.rested < d.restedCap()) {
            if (d.rested == 0) p.sendMessage(Text.literal("You feel rested.").withColor(0x6FA8FF), false);
            d.rested = Math.min(d.restedCap(), d.rested + Math.max(1, (int) (RpgData.xpToNext(d.level) * 0.05 / 480)));
            dirty(p);
        }
        if (p.isDead() || d.calling == null) return;
        long now = p.getWorld().getTime();
        boolean combat = now - L.lastCombat < 100;
        Stats st = L.stats;
        switch (d.calling.resource) {
            case ENERGY -> L.resource = Math.min(100, L.resource + 0.5);
            case RAGE -> { if (!combat && t % 20 == 0) L.resource = Math.max(0, L.resource - 2); }
            // Faith: a Templar goes into a fight with full Faith. Prayer between fights restores it quickly; in a fight it renews slowly, faster from every blow given or taken.
            case FAITH -> { if (t % 20 == 0) L.resource = (float) Math.min(st.maxMana, L.resource + (combat ? 1 : 8) * st.faithRate()); }   // the deeper the Conviction, the faster Faith returns
            case MANA -> {
                if (t % 40 == 0) {
                    double r = st.mp5 * 0.4;
                    if (now - L.lastSpend > 100) r += st.spi * 0.25 + st.maxMana * 0.02;
                    L.resource = Math.min(st.maxMana, L.resource + r);
                }
            }
        }
        if (t % 40 == 0 && p.getHealth() < p.getMaxHealth()) {
            double h = st.hp5 * 0.4;
            if (!combat) h += st.spi * 0.06 + p.getMaxHealth() * 0.03;
            if (h > 0) p.heal((float) h);
        }
        // drinking restores mana over time
        if (t % 40 == 0) for (Combat.Aura a : Combat.auras(p))
            if (a.type.equals("drink")) L.resource = Math.min(st.maxMana, L.resource + a.amount);
    }

    // ------------------------------------------------------------------ sync

    public static void sync(ServerPlayerEntity p, RpgData d, Combat.Live L) {
        long now = p.getWorld().getTime();
        JsonObject j = new JsonObject();
        j.addProperty("lv", d.level);
        j.addProperty("xp", d.xp);
        j.addProperty("next", RpgData.xpToNext(d.level));
        j.addProperty("rest", d.rested);
        if (L.zone != null) {
            j.addProperty("zone", L.zone.zone());
            j.addProperty("sub", L.zone.sub());
            j.addProperty("zst", L.zone.status().name());
            j.addProperty("zfac", L.zone.holder() != null ? L.zone.holder().displayName : "");
            j.addProperty("ztype", L.zone.type());
            j.addProperty("zpf", L.zone.placeFaction());
            j.addProperty("zrf", L.zone.realmFaction());
        }
        j.add("tal", Talents.ranksJson(d.talents));
        j.addProperty("tp", Talents.points(d.level) - Talents.spent(d.talents));
        j.addProperty("tcost", Talents.resetCost(d.talentResets));
        j.addProperty("cl", d.calling != null ? d.calling.id : "");
        j.addProperty("race", d.race != null ? d.race.id : "");
        JsonObject res = new JsonObject();
        res.addProperty("t", d.calling != null ? d.calling.resource.name() : "MANA");
        res.addProperty("v", Math.floor(L.resource));
        res.addProperty("m", d.calling == null ? 0 : d.calling.resource == Calling.Resource.MANA || d.calling.resource == Calling.Resource.FAITH ? Math.round(L.stats.maxMana) : 100);
        j.add("res", res);
        j.addProperty("combo", L.combo);
        j.addProperty("ct", L.comboTarget);
        j.addProperty("money", d.copper);
        j.addProperty("combat", now - L.lastCombat < 100);
        j.addProperty("gcd", Math.max(0, L.gcdUntil - now));
        JsonObject cds = new JsonObject();
        L.cooldowns.forEach((k, v) -> { if (v > now) cds.addProperty(k, v - now); });
        j.add("cds", cds);
        if (L.cast != null) {
            JsonObject c = new JsonObject();
            if (L.cast.ability() != null) { c.addProperty("n", L.cast.ability().name()); c.addProperty("i", L.cast.ability().icon()); }
            else if (L.cast.itemUse().contains("\u001f")) { String[] v = L.cast.itemUse().split("\u001f"); c.addProperty("n", v[1]); c.addProperty("i", v[2]); }
            else { ItemDef def = RpgContent.ITEMS.get(L.cast.itemUse()); c.addProperty("n", def != null ? def.name() : "Using"); c.addProperty("i", def != null ? def.base() : "minecraft:paper"); }
            c.addProperty("t", L.cast.end() - L.cast.start());
            c.addProperty("l", L.cast.end() - now);
            j.add("cast", c);
        }
        j.add("me", Combat.aurasJson(p, now));
        Entity te = L.targetId == -1 ? null : p.getServerWorld().getEntityById(L.targetId);
        if (te instanceof LivingEntity le && le.isAlive()) {
            JsonObject tg = new JsonObject();
            tg.addProperty("id", le.getId());
            tg.addProperty("lv", le instanceof ServerPlayerEntity tp ? data(tp).level : le instanceof CorinthioNpcEntity ? 30 : MobLevels.level(le));
            tg.add("auras", Combat.aurasJson(le, now));
            if (Party.tappedByOther(p, le)) tg.addProperty("tap", true);
            if (le.getCommandTags().contains("sas_boss")) tg.addProperty("boss", true);
            else if (le.getCommandTags().contains("sas_elite")) tg.addProperty("elite", true);
            j.add("tg", tg);
        }
        j.add("st", L.stats.json());
        JsonArray bar = new JsonArray();
        for (String b : d.bar) bar.add(b);
        j.add("bar", bar);
        j.addProperty("stealthed", Combat.hasAura(p, "stealth"));
        JsonObject gear = new JsonObject();
        var ops = p.getRegistryManager().getOps(JsonOps.INSTANCE);
        for (var e : d.gear.entrySet()) if (!e.getValue().isEmpty())
            ItemStack.CODEC.encodeStart(ops, e.getValue()).result().ifPresent(el -> gear.add(e.getKey().name(), el));
        j.add("gear", gear);
        JsonObject trn = new JsonObject();
        d.trained.forEach(trn::addProperty);
        j.add("trn", trn);
        j.addProperty("dur", Math.round(Durability.worst(p, d) * 100));
        j.addProperty("home", d.hearthName.isEmpty() ? "Pilgrim's Cross" : d.hearthName);
        JsonObject party = Party.json(p);
        if (party != null) j.add("party", party);
        String str = j.toString();
        if (str.equals(L.lastSync) && now % 40 != 0) return;
        L.lastSync = str;
        Net.ui(p, "rpg", j);
    }

    // ------------------------------------------------------------------ experience

    public static void giveXp(ServerPlayerEntity p, int amount) {
        RpgData d = data(p);
        if (amount <= 0 || d.level >= RpgData.MAX_LEVEL) return;
        d.xp += amount;
        while (d.level < RpgData.MAX_LEVEL && d.xp >= RpgData.xpToNext(d.level)) {
            d.xp -= RpgData.xpToNext(d.level);
            d.level++;
            levelUp(p, d);
        }
        if (d.level >= RpgData.MAX_LEVEL) d.xp = 0;
        dirty(p);
        syncSoon(p);
    }

    private static void levelUp(ServerPlayerEntity p, RpgData d) {
        p.sendMessage(Text.literal("Congratulations, you have reached level " + d.level + "!").formatted(Formatting.YELLOW), false);
        p.playSoundToPlayer(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundCategory.PLAYERS, 0.8f, 1.0f);
        p.getServerWorld().spawnParticles(net.minecraft.particle.ParticleTypes.TOTEM_OF_UNDYING, p.getX(), p.getY() + 1, p.getZ(), 40, 0.4, 0.8, 0.4, 0.3);
        JsonObject j = new JsonObject();
        j.addProperty("lv", d.level);
        Net.ui(p, "levelup", j);
        Combat.Live L = Combat.live(p);
        float hpBefore = L.stats.maxHp, manaBefore = L.stats.maxMana;
        refreshStats(p, d, L, gearHash(p, d));
        if (d.calling != null) {
            boolean mana = d.calling.resource == Calling.Resource.MANA;
            int hp = Math.round(L.stats.maxHp - hpBefore), mp = Math.round(L.stats.maxMana - manaBefore);
            p.sendMessage(Text.literal("You have gained " + hp + " hit points" + (mana ? " and " + mp + " mana" : "") + ".").formatted(Formatting.YELLOW), false);
            for (int i = 0; i < 5; i++) if (d.calling.statsPerLevel[i] > 0)
                p.sendMessage(Text.literal("Your " + ItemDef.STAT_NAMES[i] + " increases by " + d.calling.statsPerLevel[i] + ".").formatted(Formatting.YELLOW), false);
            p.sendMessage(Text.literal("Your Conviction increases by " + d.calling.convictionPerLevel() + ".").formatted(Formatting.YELLOW), false);
            // new abilities and ranks are bought from a trainer of your calling, the classic way
            boolean news = false;
            for (AbilityDef a : RpgContent.ABILITIES.values()) {
                if (!a.knownBy(d.calling) || a.json().has("talent") || a.level() > d.level) continue;
                if (a.level() == d.level || (Talents.knows(d, a) && a.rank(d.level) > a.rank(d.level - 1))) news = true;
            }
            if (news) p.sendMessage(Text.literal("New abilities or ranks are available from your calling's trainer.").formatted(Formatting.YELLOW), false);
        }
        p.setHealth(p.getMaxHealth());
        if (d.calling != null && d.calling.resource == Calling.Resource.MANA) L.resource = L.stats.maxMana;
    }

    /** Characters from before trainers existed keep every rank they could already use. */
    public static void migrateTraining(RpgData d) {
        if (d.trainVer >= 1) return;
        for (AbilityDef a : RpgContent.ABILITIES.values())
            if (a.knownBy(d.calling) && a.level() <= d.level && !a.json().has("talent")) d.trained.put(a.id(), a.rank(d.level));
        d.trainVer = 1;
    }

    private static void learnTalent(ServerPlayerEntity p, RpgData d, String id) {
        Talents.TalentDef t = Talents.ALL.get(id);
        if (t == null) return;
        String why = Talents.whyNot(d.calling, d.level, d.talents, t);
        if (why != null) { Combat.err(p, why); return; }
        int r = d.talents.merge(id, 1, Integer::sum);
        p.playSoundToPlayer(SoundEvents.BLOCK_ENCHANTMENT_TABLE_USE, SoundCategory.PLAYERS, 0.6f, 1.2f);
        if (t.grants() != null && r == 1) {
            AbilityDef a = RpgContent.ABILITIES.get(t.grants());
            if (a != null) {
                p.sendMessage(Text.literal("You have learned a new ability: ").formatted(Formatting.YELLOW)
                        .append(Text.literal("[" + a.name() + "]").formatted(Formatting.GOLD)), false);
                placeOnBar(d, "a:" + a.id());
            }
        }
        refreshStats(p);
        dirty(p);
        syncSoon(p);
    }

    /** Unlearning talents is a confession, heard only at Pilgrim's Cross, and the price rises each time. */
    private static void resetTalents(ServerPlayerEntity p, RpgData d) {
        if (d.talents.isEmpty()) return;
        if (!atHearth(p)) { Combat.err(p, "Confession is heard only at Pilgrim's Cross."); return; }
        long cost = Talents.resetCost(d.talentResets);
        if (d.copper < cost) { Combat.err(p, "You need " + Money.plain(cost) + " for the alms box."); return; }
        d.copper -= cost;
        d.talentResets++;
        for (var e : d.talents.keySet()) {
            Talents.TalentDef t = Talents.ALL.get(e);
            if (t != null && t.grants() != null) for (int i = 0; i < d.bar.length; i++) if (d.bar[i].equals("a:" + t.grants())) d.bar[i] = "";
        }
        d.talents.clear();
        p.sendMessage(Text.literal("You confess your choices and are absolved. Your talents are unlearned (").formatted(Formatting.YELLOW)
                .append(Money.text(cost)).append(Text.literal(" to the alms box).").formatted(Formatting.YELLOW)), false);
        refreshStats(p);
        dirty(p);
        syncSoon(p);
    }

    public static void placeOnBar(RpgData d, String entry) {
        for (String b : d.bar) if (b.equals(entry)) return;
        for (int i = 0; i < RpgData.STEALTH_BAR; i++) if (d.bar[i].isEmpty()) { d.bar[i] = entry; return; }
    }

    // ------------------------------------------------------------------ kills: experience and loot

    private static void onDeath(LivingEntity victim, DamageSource src) {
        if (!(victim.getWorld() instanceof ServerWorld w) || !Corinthio.isActive(w.getServer())) return;
        if (victim instanceof ServerPlayerEntity vp) { Combat.removeAuras(vp, "buff"); Durability.onDeath(vp, data(vp)); return; }
        if (!(victim instanceof MobEntity mob) || victim instanceof CorinthioNpcEntity) return;
        ServerPlayerEntity p = Party.owner(mob, src.getAttacker());
        if (p == null) return;
        RpgData d = data(p);
        int lv = MobLevels.level(mob);
        boolean wild = Wilds.isWild(mob);
        boolean inst = mob.getCommandTags().contains("sas_inst");
        boolean beast = wild || inst ? Wilds.kind(mob).equals("beast") : !(mob instanceof Monster);
        List<ServerPlayerEntity> sharers = Party.sharers(p, mob);
        boolean elite = Encounters.elite(mob);
        Party.xp(sharers, lv, beast && !wild && !inst).forEach((m, xp0) -> {
            int xp = elite ? xp0 * 2 : xp0;
            RpgData md = data(m);
            if (xp > 0 && md.level < RpgData.MAX_LEVEL) {
                int bonus = Math.min(xp, md.rested);
                md.rested -= bonus;
                m.sendMessage(Text.literal(victim.getName().getString() + " dies, you gain " + (xp + bonus) + " experience."
                        + (bonus > 0 ? " (+" + bonus + " exp Rested bonus)" : "") + (sharers.size() > 1 ? " (group)" : "")).withColor(0xB080FF), false);
                if (bonus > 0 && md.rested == 0) m.sendMessage(Text.literal("You feel normal.").withColor(0x6FA8FF), false);
                giveXp(m, xp + bonus);
            }
            Territory.onKill(m, xp);
        });
        if (Encounters.onKill(p, sharers, mob, lv)) return;
        loot(p, sharers, mob, lv, beast);
        if (wild) Wilds.onKill(p, sharers, d, mob, lv);
        else if (inst) {
            dev.saintsandsins.prof.Professions.killDrops(p, sharers, Wilds.kind(mob), lv);
            if (beast) dev.saintsandsins.prof.Professions.corpse(p.getServerWorld(), mob, lv);
        }
    }

    /** One extra piece of loot of a given quality (rare and elite kills). */
    static void bonusLoot(ServerPlayerEntity p, List<ServerPlayerEntity> sharers, int lv, String cat, Quality q) {
        List<ItemDef> pool = new ArrayList<>();
        for (ItemDef def : RpgContent.ITEMS.values()) {
            if (!def.drop() || def.quality() != q) continue;
            String lc = def.json().has("loot") ? def.json().get("loot").getAsString() : "any";
            if (!lc.equals("any") && !lc.equals(cat)) continue;
            if (Math.abs(def.ilvl() - lv) > 6) continue;
            pool.add(def);
        }
        if (pool.isEmpty()) return;
        ItemDef pick = pool.get(Combat.RNG.nextInt(pool.size()));
        Party.item(p, sharers, RpgContent.create(pick.id(), 1));
    }

    private static void loot(ServerPlayerEntity p, List<ServerPlayerEntity> sharers, MobEntity mob, int lv, boolean beast) {
        var rng = Combat.RNG;
        if (!beast && rng.nextDouble() < 0.7) Party.coin(sharers, 1 + rng.nextInt(lv * 3 + 3) + (long) lv * lv / 2);
        String cat = beast ? "beast" : "monster";
        double roll = rng.nextDouble();
        // classic world-drop odds: grey vendor trash often, worn white gear sometimes, greens about one kill in
        // twenty, blues one in two hundred, epics one in two thousand. Beasts drop only trash (and their skins).
        Quality q = beast ? (roll < 0.45 ? Quality.POOR : null)
                : roll < 0.0005 ? Quality.EPIC : roll < 0.005 ? Quality.RARE : roll < 0.05 ? Quality.UNCOMMON
                : roll < 0.14 ? Quality.COMMON : roll < 0.50 ? Quality.POOR : null;
        if (q == null) return;
        List<ItemDef> pool = new ArrayList<>(), far = new ArrayList<>();
        int window = switch (q) { case POOR -> 6; case COMMON -> lv > 52 ? 8 : 5; case UNCOMMON -> 6; default -> 4; };
        for (ItemDef def : RpgContent.ITEMS.values()) {
            if (!def.drop() || def.quality() != q) continue;
            if (q == Quality.COMMON && !def.equippable()) continue;
            String lc = def.json().has("loot") ? def.json().get("loot").getAsString() : "any";
            if (!lc.equals("any") && !lc.equals(cat)) continue;
            if (Math.abs(def.ilvl() - lv) <= window) pool.add(def);
            else if (q == Quality.POOR && def.ilvl() <= lv) far.add(def);
        }
        if (pool.isEmpty()) pool = far;
        if (pool.isEmpty()) return;
        ItemDef pick = pool.get(rng.nextInt(pool.size()));
        Party.item(p, sharers, RpgContent.create(pick.id(), 1));
    }

    // ------------------------------------------------------------------ actions from the client

    public static void act(ServerPlayerEntity p, String action, String a, String b, int entity) {
        if (!Corinthio.isActive(p.getServer())) return;
        RpgData d = data(p);
        Combat.Live L = Combat.live(p);
        switch (action) {
            case "pick_calling" -> pickCalling(p, d, a);
            case "talent_learn" -> learnTalent(p, d, a);
            case "talent_reset" -> resetTalents(p, d);
            case "target" -> { L.targetId = entity; syncSoon(p); }
            case "cast" -> Combat.cast(p, d, a, entity);
            case "stop_cast" -> { if (L.cast != null) { L.cast = null; syncSoon(p); } }
            case "bar_press" -> barPress(p, d, L, parse(a), b, entity);
            case "bar_press_self" -> {   // Alt + key: a helpful ability on yourself, keeping your target
                int i = parse(a), keep = L.targetId;
                String e = i >= 0 && i < RpgData.BAR ? d.bar[i] : "";
                AbilityDef ab = e.startsWith("a:") ? RpgContent.ABILITIES.get(e.substring(2)) : null;
                if (ab == null || ab.target().equals("enemy")) { barPress(p, d, L, i, b, -1); break; }   // harmful: Alt changes nothing
                barPress(p, d, L, i, b, p.getId());
                L.targetId = keep;
            }
            case "bar_set" -> barSet(p, d, parse(a), b);
            case "bag_move" -> bagMove(p, parse(a), parse(b));
            case "bag_equip" -> equipBag(p, parse(a), parse(b));
            case "bag_unequip" -> unequipBag(p, parse(a), b.isEmpty() ? -1 : parse(b));
            case "equip" -> equip(p, d, parse(a));
            case "unequip" -> unequip(p, d, EquipSlot.byName(a), b.isEmpty() ? -1 : parse(b));
            case "use" -> useSlot(p, d, parse(a), b);
            case "destroy" -> destroy(p, parse(a));
            case "sell" -> sell(p, d, L, parse(a));
            case "sell_junk" -> sellJunk(p, d, L);
            case "vendor_open" -> vendorOpen(p, L, entity);
            case "vendor_close" -> L.vendorEntity = -1;
            case "buy" -> buy(p, d, L, a, entity);
            case "roll" -> Party.choose(p, a, b);
            case "party_accept" -> Party.accept(p);
            case "party_decline" -> Party.decline(p);
            case "party_leave" -> Party.leave(p);
            default -> { if (!dev.saintsandsins.prof.Professions.act(p, d, action, a, b, entity)) dev.saintsandsins.econ.Econ.act(p, d, L, action, a, b, entity); }
        }
        Bags.flush(p);
    }

    private static int parse(String s) { try { return Integer.parseInt(s.trim()); } catch (Exception e) { return -1; } }

    // ------------------------------------------------------------------ calling and starting gear

    private static final Map<Calling, String[]> STARTER = Map.ofEntries(
            Map.entry(Calling.TEMPLAR, new String[]{"squires_arming_sword", "squires_heater_shield", "dented_breastplate", "pilgrims_boots"}),
            Map.entry(Calling.FOOTPAD, new String[]{"rusty_shiv", "patched_jerkin", "soft_soled_boots"}),
            Map.entry(Calling.HEDGE_WITCH, new String[]{"crooked_hazel_staff", "hedge_robe", "rag_slippers"}),
            Map.entry(Calling.HERALD, new String[]{"speakers_short_staff", "speakers_robe", "rag_slippers"}),
            Map.entry(Calling.WHEELWRIGHT, new String[]{"oak_cudgel", "bundle_of_dried_herbs", "barkweave_vest", "soft_soled_boots"}),
            Map.entry(Calling.MISSIONARY, new String[]{"way_walkers_staff", "circuit_coat", "soft_soled_boots"}),
            Map.entry(Calling.HOSPITALLER, new String[]{"almoners_mace", "squires_heater_shield", "hospitallers_mantle", "pilgrims_boots"}),
            Map.entry(Calling.HUSCARL, new String[]{"bearded_dane_axe", "ringmail_byrnie", "pilgrims_boots"}),
            Map.entry(Calling.LONGHUNTER, new String[]{"flintlock_long_rifle", "fringed_hunting_shirt", "soft_soled_boots"}),
            Map.entry(Calling.MOONSHINER, new String[]{"copper_mash_paddle", "patched_overalls", "soft_soled_boots"}),
            Map.entry(Calling.COLLIER, new String[]{"colliers_pick", "squires_heater_shield", "coal_black_jerkin", "pilgrims_boots"}),
            Map.entry(Calling.FIDDLER, new String[]{"barlow_knife", "grandsirs_fiddle", "homespun_vest", "soft_soled_boots"}),
            Map.entry(Calling.WYRD_READER, new String[]{"rune_cut_staff", "seers_cloak", "rag_slippers"}),
            Map.entry(Calling.ANCHORITE, new String[]{"hermits_crook", "sackcloth_habit", "rag_slippers"}),
            Map.entry(Calling.REIVER, new String[]{"border_lance", "jack_of_plates", "soft_soled_boots"}));

    /** Whether a calling's starting kit holds a ranged weapon (so it gets Shoot on its bar). */
    static boolean usesRanged(Calling c) {
        for (String item : STARTER.getOrDefault(c, new String[0])) {
            ItemDef def = RpgContent.ITEMS.get(item);
            if (def != null && def.slots().contains(EquipSlot.RANGED)) return true;
        }
        return false;
    }

    /** The starting kit, handed over as the tutorial begins: basic armour and one basic weapon for the calling, with bread, water and the pilgrim's token. */
    public static void giveStarterKit(ServerPlayerEntity p, RpgData d) {
        Calling c = d.calling;
        if (c == null) return;
        // whatever was in the hands goes to the bags, so the starting weapon can be equipped
        for (EquipSlot hand : new EquipSlot[]{EquipSlot.MAIN_HAND, EquipSlot.OFF_HAND}) {
            ItemStack held = getGear(p, d, hand);
            if (held.isEmpty()) continue;
            setGear(p, d, hand, ItemStack.EMPTY);
            give(p, held);
        }
        for (String item : STARTER.get(c)) {
            ItemStack s = RpgContent.create(item, 1);
            ItemDef def = RpgContent.def(s);
            if (def == null) continue;
            EquipSlot slot = def.slots().isEmpty() ? null : def.slots().get(0);
            if (slot != null && getGear(p, d, slot).isEmpty()) { s.set(RpgContent.SOULBOUND, true); setGear(p, d, slot, s); }
            else give(p, s);
        }
        if (c == Calling.LONGHUNTER) give(p, RpgContent.create("lead_ball", 200));
        give(p, RpgContent.create("pilgrims_token", 1));
        give(p, RpgContent.create("wayfarers_bread", 6));
        if (c.resource == Calling.Resource.MANA) give(p, RpgContent.create("spring_water", 6));
        refreshStats(p, d, Combat.live(p), gearHash(p, d));
        dirty(p);
        p.sendMessage(Text.literal("You are given your calling's kit: armour, a weapon, bread and a pilgrim's token.").formatted(Formatting.YELLOW), false);
        p.playSoundToPlayer(SoundEvents.ITEM_ARMOR_EQUIP_IRON.value(), SoundCategory.PLAYERS, 0.8f, 1f);
        syncSoon(p);
    }

    public static void pickCalling(ServerPlayerEntity p, RpgData d, String id) {
        Calling c = Calling.byId(id);
        if (c == null || d.calling != null || QuestService.data(p).faction == null) return;
        d.calling = c;
        d.level = Math.max(1, d.level);
        // the starting kit is handed over when the tutorial begins (giveStarterKit), not here
        java.util.Arrays.fill(d.bar, "");
        d.bar[0] = "a:attack";   // every calling can swing at its target from the first moment, as in the classic game
        boolean ranged = usesRanged(c);
        RpgContent.ABILITIES.values().stream().filter(a -> Talents.knows(d, a))
                .filter(a -> ranged || !a.id().equals("shoot"))   // Shoot only for a calling that starts with a ranged weapon
                .forEach(a -> placeOnBar(d, "a:" + a.id()));
        d.bar[9] = "i:wayfarers_bread";
        if (c.resource == Calling.Resource.MANA) d.bar[10] = "i:spring_water";
        d.bar[11] = "i:pilgrims_token";
        Combat.Live L = Combat.live(p);
        refreshStats(p, d, L, gearHash(p, d));
        L.resource = c.resource == Calling.Resource.FAITH ? L.stats.maxMana : c.resource == Calling.Resource.RAGE ? 0 : L.stats.maxMana;
        p.setHealth(p.getMaxHealth());
        dirty(p);
        p.sendMessage(Text.literal("You have taken up the calling of the ").formatted(Formatting.YELLOW)
                .append(Text.literal(c.displayName).withColor(c.color & 0xFFFFFF)).append("."), false);
        p.playSoundToPlayer(SoundEvents.ITEM_ARMOR_EQUIP_IRON.value(), SoundCategory.PLAYERS, 0.8f, 1f);
        syncSoon(p);
    }

    // ------------------------------------------------------------------ action bar

    private static void barSet(ServerPlayerEntity p, RpgData d, int i, String entry) {
        if (i < 0 || i >= RpgData.BAR) return;
        if (entry.startsWith("a:")) {
            AbilityDef a = RpgContent.ABILITIES.get(entry.substring(2));
            if (a == null || !Talents.knows(d, a)) return;
        } else if (entry.startsWith("i:")) { if (!RpgContent.ITEMS.containsKey(entry.substring(2))) return; }
        else if (entry.startsWith("v:")) { if (!Registries.ITEM.containsId(Identifier.tryParse(entry.substring(2)))) return; }
        else if (!entry.isEmpty()) return;
        d.bar[i] = entry;
        dirty(p);
        syncSoon(p);
    }

    private static void barPress(ServerPlayerEntity p, RpgData d, Combat.Live L, int i, String hit, int target) {
        if (i < 0 || i >= RpgData.BAR) return;
        String e = d.bar[i];
        if (target != -1) L.targetId = target;
        if (e.equals("a:attack")) return;   // auto-attack runs on the client
        if (e.startsWith("a:")) Combat.cast(p, d, e.substring(2), target);
        else if (e.startsWith("i:") || e.startsWith("v:")) {
            int slot = findItem(p, e);
            if (slot < 0) { Combat.err(p, "You don't have that item."); return; }
            useSlot(p, d, slot, hit);
        }
    }

    /** The bag slot holding the first stack matching an action-bar entry. */
    public static int findItem(ServerPlayerEntity p, String entry) {
        for (int i : Bags.order(p)) {
            ItemStack s = Bags.get(p, i);
            if (s.isEmpty()) continue;
            if (entry.startsWith("i:") ? entry.substring(2).equals(s.get(RpgContent.ITEM_ID))
                    : s.get(RpgContent.ITEM_ID) == null && Registries.ITEM.getId(s.getItem()).toString().equals(entry.substring(2))) return i;
        }
        return -1;
    }

    // ------------------------------------------------------------------ bags

    /** Puts the bag at bag position {@code from} into bag slot {@code to} (1..4; -1 for the first empty one). */
    static void equipBag(ServerPlayerEntity p, int from, int to) {
        ItemStack s = Bags.get(p, from);
        if (!Bags.isBagItem(s)) { Combat.err(p, "That isn't a bag."); return; }
        if (to < 0) for (int b = 1; b <= Bags.SLOTS && to < 0; b++) if (Bags.bag(p, b).isEmpty()) to = b;
        if (to < 1 || to > Bags.SLOTS) { Combat.err(p, "You have no empty bag slots."); return; }
        if (from / Bags.STRIDE == to) return;
        ItemStack old = Bags.bag(p, to);
        if (!old.isEmpty() && !Bags.emptyBag(p, to)) { Combat.err(p, "You can only put empty bags inside other bags."); return; }
        ItemDef def = RpgContent.def(s);
        if (def != null && def.bind().equals("equip")) s.set(RpgContent.SOULBOUND, true);
        if (!old.isEmpty()) old.remove(net.minecraft.component.DataComponentTypes.CONTAINER);
        p.getInventory().main.set(Bags.BAG_BASE + to, ItemStack.EMPTY);
        Bags.set(p, from, old);
        p.getInventory().main.set(Bags.BAG_BASE + to, s);
        p.playSoundToPlayer(SoundEvents.ITEM_ARMOR_EQUIP_LEATHER.value(), SoundCategory.PLAYERS, 0.6f, 1f);
        syncSoon(p);
    }

    /** Takes the bag out of bag slot {@code b} and puts it at bag position {@code to} (-1 for any). It must be empty. */
    static void unequipBag(ServerPlayerEntity p, int b, int to) {
        ItemStack s = Bags.bag(p, b);
        if (s.isEmpty()) return;
        if (!Bags.emptyBag(p, b)) { Combat.err(p, "You can only put empty bags inside other bags."); return; }
        if (to >= 0 && (to / Bags.STRIDE == b || !Bags.valid(p, to) || !Bags.get(p, to).isEmpty())) to = -1;
        p.getInventory().main.set(Bags.BAG_BASE + b, ItemStack.EMPTY);
        if (to < 0) to = Bags.free(p, -1);
        if (to < 0) { p.getInventory().main.set(Bags.BAG_BASE + b, s); Combat.err(p, "Inventory is full."); return; }
        s.remove(net.minecraft.component.DataComponentTypes.CONTAINER);
        Bags.set(p, to, s);
        syncSoon(p);
    }

    private static void bagMove(ServerPlayerEntity p, int from, int to) {
        if (!Bags.valid(p, from) || !Bags.valid(p, to) || from == to) return;
        ItemStack a = Bags.get(p, from), b = Bags.get(p, to);
        if (!a.isEmpty() && !b.isEmpty() && ItemStack.areItemsAndComponentsEqual(a, b) && b.getCount() < b.getMaxCount()) {
            int n = Math.min(a.getCount(), b.getMaxCount() - b.getCount());
            b.increment(n); a.decrement(n);
        } else { Bags.set(p, from, b); Bags.set(p, to, a); }
        Bags.flush(p);
        syncSoon(p);
    }

    private static void destroy(ServerPlayerEntity p, int slot) {
        ItemStack s = Bags.get(p, slot);
        if (s.isEmpty()) return;
        p.sendMessage(Text.literal("Destroyed ").formatted(Formatting.GRAY).append(s.getName()), false);
        Bags.set(p, slot, ItemStack.EMPTY);
    }

    // ------------------------------------------------------------------ equipping

    private static final EquipSlot[] WORN = {EquipSlot.HEAD, EquipSlot.CHEST, EquipSlot.LEGS, EquipSlot.FEET, EquipSlot.MAIN_HAND, EquipSlot.OFF_HAND};

    /**
     * Only gear you could equip stays in the slots Minecraft also reaches (armour, hands). Vanilla armour, elytra,
     * totems, a stack that landed in the weapon slot, or a piece put there through a container go back to the bags.
     */
    static void checkGear(ServerPlayerEntity p, RpgData d) {
        if (d.calling == null) return;
        boolean changed = false;
        for (EquipSlot slot : WORN) {
            ItemStack s = getGear(p, d, slot);
            if (s.isEmpty()) continue;
            ItemDef def = RpgContent.def(s);
            boolean ok = def != null && def.slots().contains(slot) && def.req() <= d.level && def.canUse(d.calling, d.level)
                    && (slot != EquipSlot.OFF_HAND || !isTwoHand(getGear(p, d, EquipSlot.MAIN_HAND)));
            if (ok) {
                if (def.bind().equals("equip") && !RpgContent.soulbound(s)) s.set(RpgContent.SOULBOUND, true);
                if (s.contains(net.minecraft.component.DataComponentTypes.TOOL)) s.remove(net.minecraft.component.DataComponentTypes.TOOL);
                continue;
            }
            setGear(p, d, slot, ItemStack.EMPTY);
            give(p, s);
            changed = true;
        }
        if (changed) { refreshStats(p); syncSoon(p); }
    }

    private static boolean isTwoHand(ItemStack s) { ItemDef d = RpgContent.def(s); return d != null && d.slot().equals("two_hand"); }

    /** Classic "Unique": you can only have one, carried or worn. */
    static boolean hasUnique(ServerPlayerEntity p, RpgData d, String id, int exceptBagSlot) {
        for (int i : Bags.order(p)) if (i != exceptBagSlot && id.equals(Bags.get(p, i).get(RpgContent.ITEM_ID))) return true;
        for (EquipSlot e : EquipSlot.values()) if (id.equals(getGear(p, d, e).get(RpgContent.ITEM_ID))) return true;
        return false;
    }

    private static void equip(ServerPlayerEntity p, RpgData d, int from) {
        ItemStack s = Bags.get(p, from);
        ItemDef def = RpgContent.def(s);
        if (def == null || !def.equippable()) { Combat.err(p, "You can't equip that."); return; }
        if (d.calling == null) return;
        if (def.req() > d.level) { Combat.err(p, "You must reach level " + def.req() + " to use that item."); return; }
        if (!def.canUse(d.calling, d.level)) { Combat.err(p, "You can't use that item."); return; }
        if (Combat.live(p).cast != null) { Combat.err(p, "Another action is in progress."); return; }
        List<EquipSlot> slots = def.slots();
        EquipSlot slot = slots.get(0);
        for (EquipSlot o : slots) if (getGear(p, d, o).isEmpty()) { slot = o; break; }
        if (def.json().has("unique") && def.json().get("unique").getAsBoolean()) {
            for (EquipSlot o : EquipSlot.values())
                if (o != slot && def.id().equals(getGear(p, d, o).get(RpgContent.ITEM_ID))) { Combat.err(p, "You can't equip more than one of those."); return; }
        }
        // what ends up in the bag slot the new item came from
        ItemStack back = getGear(p, d, slot);
        // a two-hander takes both hands; an off-hand item pushes a two-hander out
        if (def.slot().equals("two_hand") && !getGear(p, d, EquipSlot.OFF_HAND).isEmpty()) {
            ItemStack off = getGear(p, d, EquipSlot.OFF_HAND);
            int free = freeBagSlot(p, from);
            if (free >= 0) Bags.set(p, free, off);
            else if (back.isEmpty()) back = off;
            else { Combat.err(p, "Inventory is full."); return; }
            setGear(p, d, EquipSlot.OFF_HAND, ItemStack.EMPTY);
        }
        if (slot == EquipSlot.OFF_HAND) {
            ItemDef main = RpgContent.def(getGear(p, d, EquipSlot.MAIN_HAND));
            if (main != null && main.slot().equals("two_hand")) {
                if (!back.isEmpty()) { Combat.err(p, "Inventory is full."); return; }
                back = getGear(p, d, EquipSlot.MAIN_HAND);
                setGear(p, d, EquipSlot.MAIN_HAND, ItemStack.EMPTY);
            }
        }
        if (def.bind().equals("equip")) s.set(RpgContent.SOULBOUND, true);
        Bags.set(p, from, back);
        setGear(p, d, slot, s);
        p.playSoundToPlayer(SoundEvents.ITEM_ARMOR_EQUIP_GENERIC.value(), SoundCategory.PLAYERS, 0.7f, 1f);
        refreshStats(p);
        syncSoon(p);
    }

    private static void unequip(ServerPlayerEntity p, RpgData d, EquipSlot slot, int to) {
        if (slot == null) return;
        ItemStack s = getGear(p, d, slot);
        if (s.isEmpty()) return;
        if (to >= 0 && (!Bags.valid(p, to) || !Bags.get(p, to).isEmpty())) to = -1;
        if (to < 0) to = freeBagSlot(p, -1);
        if (to < 0) { Combat.err(p, "Inventory is full."); return; }
        Bags.set(p, to, s);
        setGear(p, d, slot, ItemStack.EMPTY);
        refreshStats(p);
        syncSoon(p);
    }

    // ------------------------------------------------------------------ using items

    static void useSlot(ServerPlayerEntity p, RpgData d, int slot, String hit) {
        ItemStack s = Bags.get(p, slot);
        if (s.isEmpty()) return;
        ItemDef def = RpgContent.def(s);
        Combat.Live L = Combat.live(p);
        if (Bags.isBagItem(s)) { equipBag(p, slot, -1); return; }
        if (def != null) {
            if (def.equippable()) { equip(p, d, slot); return; }
            if (def.use() == null) { Combat.err(p, "That item can't be used."); return; }
            useCorinthio(p, d, L, slot, s, def);
            return;
        }
        // vanilla items: blocks are placed where the cursor points; food heals over time; anything else is used in hand
        BlockHitResult bh = parseHit(p, hit);
        if (s.getItem() instanceof BlockItem && !p.isCreative()) { Combat.err(p, "You can't place that."); return; }
        var food = s.get(net.minecraft.component.DataComponentTypes.FOOD);
        if (food != null) {
            if (Combat.inCombat(p)) { Combat.err(p, "You can't eat while in combat."); return; }
            Combat.Aura a = new Combat.Aura("food", "Food", Registries.ITEM.getId(s.getItem()).toString(), "food");
            a.interval = 40; a.next = p.getWorld().getTime() + 40; a.end = p.getWorld().getTime() + 200;
            a.amount = food.nutrition() * 0.6; a.source = p.getUuid();
            Combat.addAura(p, a);
            s.decrement(1);
            p.playSoundToPlayer(SoundEvents.ENTITY_GENERIC_EAT, SoundCategory.PLAYERS, 0.8f, 1f);
            return;
        }
        if (p.getPreferredEquipmentSlot(s).getType() == net.minecraft.entity.EquipmentSlot.Type.HUMANOID_ARMOR || s.isOf(net.minecraft.item.Items.TOTEM_OF_UNDYING)) {
            Combat.err(p, "You can't equip that."); return;
        }
        // swap into the hand for one use, then swap back
        var inv = p.getInventory();
        ItemStack hand = inv.main.get(0);
        inv.main.set(0, s);
        try {
            if (bh != null) p.interactionManager.interactBlock(p, p.getServerWorld(), s, Hand.MAIN_HAND, bh);
            else p.interactionManager.interactItem(p, p.getServerWorld(), s, Hand.MAIN_HAND);
        } finally {
            ItemStack after = inv.main.get(0);
            inv.main.set(0, hand);
            Bags.set(p, slot, after);
            p.stopUsingItem();
        }
    }

    private static BlockHitResult parseHit(ServerPlayerEntity p, String hit) {
        if (hit == null || hit.isEmpty()) return null;
        try {
            String[] v = hit.split(",");
            BlockPos pos = new BlockPos(Integer.parseInt(v[0]), Integer.parseInt(v[1]), Integer.parseInt(v[2]));
            Direction side = Direction.byId(Integer.parseInt(v[3]));
            Vec3d at = new Vec3d(Double.parseDouble(v[4]), Double.parseDouble(v[5]), Double.parseDouble(v[6]));
            if (p.getEyePos().squaredDistanceTo(at) > 7 * 7) return null;
            return new BlockHitResult(at, side, pos, false);
        } catch (Exception e) { return null; }
    }

    private static void useCorinthio(ServerPlayerEntity p, RpgData d, Combat.Live L, int slot, ItemStack s, ItemDef def) {
        JsonObject u = def.use();
        String type = u.has("type") ? u.get("type").getAsString() : "";
        long now = p.getWorld().getTime();
        String cdKey = "item:" + (u.has("cooldown_group") ? u.get("cooldown_group").getAsString() : def.id());
        if (L.cooldowns.getOrDefault(cdKey, 0L) > now) { Combat.err(p, "Item is not ready yet."); return; }
        if (L.cast != null) { Combat.err(p, "Another action is in progress."); return; }
        float cd = u.has("cooldown") ? u.get("cooldown").getAsFloat() : 0;
        switch (type) {
            case "food", "drink" -> {
                if (Combat.inCombat(p)) { Combat.err(p, "You can't do that while in combat."); return; }
                Combat.Aura a = new Combat.Aura(type, type.equals("food") ? "Food" : "Drink", def.base(), type);
                float dur = u.has("duration") ? u.get("duration").getAsFloat() : 18;
                a.interval = 40; a.next = now + 40; a.end = now + Math.round(dur * 20); a.source = p.getUuid();
                a.amount = (u.has(type.equals("food") ? "heal" : "mana") ? u.get(type.equals("food") ? "heal" : "mana").getAsFloat() : 10) / (dur / 2);
                Combat.addAura(p, a);
                if (u.has("well_fed")) {
                    Combat.Aura wf = new Combat.Aura("well_fed", "Well Fed", def.base(), "buff");
                    wf.end = now + Math.round(dur * 20) + 18000; wf.source = p.getUuid(); wf.magic = false;
                    wf.stats = new java.util.HashMap<>();
                    for (var e : u.getAsJsonObject("well_fed").entrySet()) wf.stats.put(e.getKey(), e.getValue().getAsInt());
                    Combat.addAura(p, wf);
                    refreshStats(p);
                }
                p.playSoundToPlayer(type.equals("food") ? SoundEvents.ENTITY_GENERIC_EAT : SoundEvents.ENTITY_GENERIC_DRINK, SoundCategory.PLAYERS, 0.8f, 1f);
            }
            case "potion" -> {
                if (u.has("heal")) Combat.heal(p, p, u.get("heal").getAsFloat(), false);
                if (u.has("mana") && d.calling != null && d.calling.resource == Calling.Resource.MANA)
                    L.resource = Math.min(L.stats.maxMana, L.resource + u.get("mana").getAsFloat());
                p.playSoundToPlayer(SoundEvents.ENTITY_GENERIC_DRINK, SoundCategory.PLAYERS, 0.8f, 1f);
            }
            case "scroll" -> {
                Combat.Aura a = new Combat.Aura(def.id(), def.name(), def.base(), "buff");
                a.end = now + Math.round((u.has("duration") ? u.get("duration").getAsFloat() : 1800) * 20); a.source = p.getUuid();
                a.stats = new java.util.HashMap<>();
                for (var e : u.getAsJsonObject("stats").entrySet()) a.stats.put(e.getKey(), e.getValue().getAsInt());
                Combat.addAura(p, a);
                refreshStats(p);
            }
            case "mount" -> { dev.saintsandsins.prof.Mounts.use(p, d, def); return; }
            case "quest" -> { dev.saintsandsins.QuestService.useItem(p, def.id()); return; }
            case "bandage" -> {
                if (Combat.hasAura(p, "recently_bandaged")) { Combat.err(p, "You can't bandage yet: Recently Bandaged."); return; }
                Combat.Aura a = new Combat.Aura("first_aid", "First Aid", def.base(), "food");
                float dur = u.has("duration") ? u.get("duration").getAsFloat() : 8;
                a.interval = 20; a.next = now + 20; a.end = now + Math.round(dur * 20); a.source = p.getUuid();
                a.amount = (u.has("heal") ? u.get("heal").getAsFloat() : 20) / dur;
                Combat.addAura(p, a);
                Combat.Aura rb = new Combat.Aura("recently_bandaged", "Recently Bandaged", "minecraft:paper", "recently_bandaged");
                rb.end = now + 1200; rb.debuff = true; rb.magic = false;
                Combat.addAura(p, rb);
                p.playSoundToPlayer(SoundEvents.ITEM_ARMOR_EQUIP_LEATHER.value(), SoundCategory.PLAYERS, 0.8f, 1f);
            }
            case "hearth" -> {
                if (Combat.inCombat(p)) { Combat.err(p, "You can't do that while in combat."); return; }
                Combat.startItemCast(p, def.id(), u.has("cast") ? u.get("cast").getAsFloat() : 10);
                return;     // cooldown and teleport when the cast finishes
            }
            default -> { Combat.err(p, "That item can't be used."); return; }
        }
        if (cd > 0) L.cooldowns.put(cdKey, now + Math.round(cd * 20));
        if (!u.has("consume") || u.get("consume").getAsBoolean()) s.decrement(1);
        syncSoon(p);
    }

    /** A cast item (the Pilgrim's Token) finished casting. */
    static void finishItemCast(ServerPlayerEntity p, RpgData d, String itemId) {
        if (dev.saintsandsins.prof.Professions.finishCast(p, d, itemId)) return;
        ItemDef def = RpgContent.ITEMS.get(itemId);
        if (def == null || def.use() == null) return;
        JsonObject u = def.use();
        if ("hearth".equals(u.has("type") ? u.get("type").getAsString() : "")) {
            CorinthioState st = CorinthioState.of(p.getServer());
            ServerWorld w = p.getServer().getOverworld();
            if (!d.hearthName.isEmpty()) p.teleport(w, d.hearthX + 0.5, d.hearthY, d.hearthZ + 0.5, p.getYaw(), p.getPitch());
            else p.teleport(w, st.hubX + 0.5, st.hubY + 1, st.hubZ + 0.5, p.getYaw(), p.getPitch());
            w.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.ENTITY_ENDERMAN_TELEPORT, SoundCategory.PLAYERS, 0.8f, 1f);
            float cd = u.has("cooldown") ? u.get("cooldown").getAsFloat() : 900;
            Combat.live(p).cooldowns.put("item:" + def.id(), p.getWorld().getTime() + Math.round(cd * 20));
        }
    }

    // ------------------------------------------------------------------ vendors

    public static CorinthioNpcEntity vendor(ServerPlayerEntity p, int entity) {
        Entity e = p.getServerWorld().getEntityById(entity);
        if (!(e instanceof CorinthioNpcEntity n) || (!RpgContent.VENDORS.containsKey(n.npcId()) && !dev.saintsandsins.econ.Econ.repairs(n))) return null;
        if (p.squaredDistanceTo(n) > 10 * 10) return null;
        return n;
    }

    private static void vendorOpen(ServerPlayerEntity p, Combat.Live L, int entity) {
        CorinthioNpcEntity n = vendor(p, entity);
        if (n == null) return;
        L.vendorEntity = entity;
        JsonObject j = new JsonObject();
        j.addProperty("entity", entity);
        j.addProperty("name", n.npcName());
        JsonArray items = new JsonArray();
        for (String id : RpgContent.VENDORS.getOrDefault(n.npcId(), List.of())) {
            ItemDef def = RpgContent.ITEMS.get(id);
            if (def == null) continue;
            JsonObject it = new JsonObject();
            it.addProperty("id", id);
            it.addProperty("price", def.buy());
            if (def.json().has("buy_count")) it.addProperty("count", def.json().get("buy_count").getAsInt());
            items.add(it);
        }
        j.add("items", items);
        dev.saintsandsins.econ.Econ.vendorExtras(p, n, j);
        Net.ui(p, "vendor", j);
    }

    private static void buy(ServerPlayerEntity p, RpgData d, Combat.Live L, String id, int entity) {
        CorinthioNpcEntity n = vendor(p, entity);
        if (n == null || !RpgContent.VENDORS.getOrDefault(n.npcId(), List.of()).contains(id)) return;
        ItemDef def = RpgContent.ITEMS.get(id);
        if (def == null) return;
        if (d.copper < def.buy()) { Combat.err(p, "You don't have enough money."); return; }
        if (def.json().has("faction")) {
            var fac = dev.saintsandsins.Faction.byId(def.json().get("faction").getAsString());
            var pd = QuestService.data(p);
            if (fac != null && pd.faction != fac) { Combat.err(p, "Only those pledged to " + fac.displayName + " may buy that."); return; }
        }
        if (freeBagSlot(p, -1) < 0 && findItem(p, "i:" + id) < 0) { Combat.err(p, "Inventory is full."); return; }
        if (def.json().has("unique") && def.json().get("unique").getAsBoolean() && hasUnique(p, d, id, -1)) { Combat.err(p, "You can't carry any more of those items."); return; }
        d.copper -= def.buy();
        give(p, RpgContent.create(id, def.json().has("buy_count") ? def.json().get("buy_count").getAsInt() : 1));
        p.playSoundToPlayer(SoundEvents.ENTITY_VILLAGER_YES, SoundCategory.PLAYERS, 0.5f, 1.2f);
        dirty(p);
        syncSoon(p);
    }

    private static boolean vendorNear(ServerPlayerEntity p, Combat.Live L) {
        if (L.vendorEntity == -1) return false;
        if (vendor(p, L.vendorEntity) == null) { L.vendorEntity = -1; return false; }
        return true;
    }

    private static void sell(ServerPlayerEntity p, RpgData d, Combat.Live L, int slot) {
        if (!Bags.valid(p, slot) || !vendorNear(p, L)) return;
        ItemStack s = Bags.get(p, slot);
        ItemDef def = RpgContent.def(s);
        if (def == null || def.sell() <= 0) { Combat.err(p, "The merchant doesn't want that item."); return; }
        d.copper += (long) def.sell() * s.getCount();
        dev.saintsandsins.econ.Econ.recordSale(p, s.copy(), (long) def.sell() * s.getCount());
        Bags.set(p, slot, ItemStack.EMPTY);
        p.playSoundToPlayer(SoundEvents.ENTITY_ITEM_PICKUP, SoundCategory.PLAYERS, 0.6f, 0.8f);
        dirty(p);
        syncSoon(p);
    }

    private static void sellJunk(ServerPlayerEntity p, RpgData d, Combat.Live L) {
        if (!vendorNear(p, L)) return;
        long total = 0;
        for (int i : Bags.order(p)) {
            ItemStack s = Bags.get(p, i);
            ItemDef def = RpgContent.def(s);
            if (def == null || def.quality() != Quality.POOR || def.sell() <= 0) continue;
            total += (long) def.sell() * s.getCount();
            dev.saintsandsins.econ.Econ.recordSale(p, s.copy(), (long) def.sell() * s.getCount());
            Bags.set(p, i, ItemStack.EMPTY);
        }
        if (total == 0) return;
        d.copper += total;
        p.sendMessage(Text.literal("Sold your junk for ").formatted(Formatting.YELLOW).append(Money.text(total)), false);
        p.playSoundToPlayer(SoundEvents.ENTITY_ITEM_PICKUP, SoundCategory.PLAYERS, 0.6f, 0.8f);
        dirty(p);
        syncSoon(p);
    }

    /** Quest item rewards: "corinthio:&lt;item id&gt;" gives a Corinthio item; "corinthio:coin" gives copper. */
    public static void reward(ServerPlayerEntity p, Identifier id, int count) {
        if (id.getNamespace().equals("corinthio")) {
            if (id.getPath().equals("coin")) { data(p).copper += count; p.sendMessage(Text.literal("You receive ").formatted(Formatting.YELLOW).append(Money.text(count)), false); return; }
            ItemStack s = RpgContent.create(id.getPath(), count);
            if (!s.isEmpty()) { ItemDef def = RpgContent.def(s);
                p.sendMessage(Text.literal("You receive item: ").formatted(Formatting.GREEN).append(Text.literal("[" + def.name() + "]").withColor(def.quality().color & 0xFFFFFF)), false);
                give(p, s); }
            return;
        }
        give(p, new ItemStack(Registries.ITEM.get(id), count));
    }

    /**
     * Of a quest's "choose one" rewards, the one that suits the player: items they can use first, then the heaviest
     * armour their calling wears at their level, then the stats their calling wants most.
     */
    public static String bestChoice(ServerPlayerEntity p, List<String> choice) {
        if (choice == null || choice.isEmpty()) return null;
        RpgData d = data(p);
        String best = null; double bestScore = -1e9;
        for (String raw : choice) {
            String id = raw.startsWith("corinthio:") ? raw.substring(10) : raw;
            ItemDef def = RpgContent.ITEMS.get(id);
            if (def == null) continue;
            double s = 0;
            if (d.calling != null) {
                if (!def.canUse(d.calling, Math.max(d.level, def.req()))) s -= 1000;
                if (!def.armorType().isEmpty()) s += 50 * Calling.armorTier(def.armorType());
                double[] w = d.calling.statWeights();
                for (int i = 0; i < 5; i++) s += w[i] * def.stat(ItemDef.STATS[i]) * 4;
                s += (d.calling == Calling.TEMPLAR ? 1.0 : d.calling.convictionPerLevel() >= 2 ? 0.5 : 0.1) * def.stat("conviction") * 4;
                boolean caster = d.calling.resource == Calling.Resource.MANA;
                s += def.bonus().getOrDefault(caster ? "spell_power" : "attack_power", 0) * 2;
                if (def.isWeapon() && caster != (def.weapon().equals("staff") || def.weapon().equals("wand") || def.weapon().equals("held"))) s -= 30;
            }
            if (s > bestScore) { bestScore = s; best = id; }
        }
        return best;
    }

    public static String rewardName(Identifier id, int count) {
        if (id.getNamespace().equals("corinthio")) {
            if (id.getPath().equals("coin")) return Money.plain(count);
            ItemDef def = RpgContent.ITEMS.get(id.getPath());
            return (count > 1 ? count + "x " : "") + (def != null ? def.name() : id.getPath());
        }
        return count + "x " + Registries.ITEM.get(id).getName().getString();
    }

    static JsonElement unused() { return null; }
}
