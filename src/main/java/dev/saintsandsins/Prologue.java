package dev.saintsandsins;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.saintsandsins.npc.CorinthioNpcEntity;
import dev.saintsandsins.rpg.Rpg;
import dev.saintsandsins.rpg.RpgData;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.DyedColorComponent;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.boss.dragon.EnderDragonEntity;
import net.minecraft.entity.decoration.DisplayEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.passive.HorseEntity;
import net.minecraft.entity.projectile.ArrowEntity;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.StringNbtReader;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.state.property.Properties;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.ToIntFunction;

/**
 * The opening cutscene of each faction, played once for a new character in a private set built in the prologue
 * dimension. The character is held out of sight under the set while a cinematic camera, subtitles and fades play on
 * the client; actors are NPCs (one of them wearing the player's own looks), a horse, a dragon and item displays.
 * Some beats ask the player to choose a line or a door. At the end the character is sent to their faction's start.
 */
public final class Prologue {
    private Prologue() {}

    /** Keeps a stage's chunks loaded while it plays: actors further off than the view distance would otherwise be unloaded at once. */
    static final net.minecraft.server.world.ChunkTicketType<net.minecraft.util.math.ChunkPos> STAGE = net.minecraft.server.world.ChunkTicketType.create("sas_stage", java.util.Comparator.comparingLong(net.minecraft.util.math.ChunkPos::toLong));
    public static final RegistryKey<World> KEY = RegistryKey.of(RegistryKeys.WORLD, SaintsAndSins.id("opening"));
    static final int GROUND = 64;
    static final Map<UUID, Run> RUNS = new HashMap<>();
    /** Every entity a live run has spawned; anything else that loads in the prologue world is removed. */
    static final Set<UUID> LIVE = new HashSet<>();

    // ------------------------------------------------------------------ hooks

    public static void init() {
        ServerTickEvents.END_SERVER_TICK.register(Prologue::tick);
        ServerEntityEvents.ENTITY_LOAD.register((e, w) -> {
            if (w.getRegistryKey() != KEY || e instanceof ServerPlayerEntity || LIVE.contains(e.getUuid())) return;
            e.discard();
        });
        ServerPlayConnectionEvents.DISCONNECT.register((h, s) -> s.execute(() -> {
            Run r = RUNS.remove(h.player.getUuid());
            if (r != null) r.cleanup();
        }));
    }

    static ServerWorld world(MinecraftServer s) { return s.getWorld(KEY); }

    public static boolean playing(ServerPlayerEntity p) { return RUNS.containsKey(p.getUuid()); }

    // ------------------------------------------------------------------ start, choose, skip, finish

    public static void start(ServerPlayerEntity p) { start(p, null); }

    /** Plays a prologue; a faction other than the character's own is for testing. */
    public static void start(ServerPlayerEntity p, Faction as) {
        if (RUNS.containsKey(p.getUuid())) return;
        CorinthioState.PlayerData d = QuestService.data(p);
        ServerWorld w = world(p.getServer());
        Faction f = as != null ? as : d.faction;
        if (f == null) return;
        if (w == null) { SaintsAndSins.LOG.error("The prologue dimension is missing; sending {} straight to their start.", p.getName().getString()); finish(p, f, false); return; }
        int slot = Math.floorMod(p.getUuid().hashCode(), 400);
        BlockPos o = new BlockPos(slot * 1024, GROUND, f.ordinal() * 2048 + 1024);
        Run r = new Run(p, w, o, f);
        RUNS.put(p.getUuid(), r);
        p.getAbilities().invulnerable = true;
        p.sendAbilitiesUpdate();
        JsonObject j = new JsonObject();
        j.addProperty("on", true);
        Net.ui(p, "cine", j);
        try {
            switch (f) {
                case AQUILLAR, ASHEN -> Scripts.siege(r);
                case MISHI -> Scripts.mishi(r);
                case SONS_OF_ST_GEORGE -> Scripts.sons(r);
                case WHEEL -> Scripts.wheel(r);
            }
        } catch (Exception e) {
            SaintsAndSins.LOG.error("Prologue script failed", e);
            r.steps.clear();
            r.then(x -> x.finish());
        }
    }

    static void choose(ServerPlayerEntity p, String a) {
        Run r = RUNS.get(p.getUuid());
        if (r == null || !r.awaiting) return;
        try { r.choice = Integer.parseInt(a); } catch (NumberFormatException e) { return; }
        if (r.choice < 0 || r.choice >= r.options) return;
        r.awaiting = false;
    }

    static void skip(ServerPlayerEntity p) {
        Run r = RUNS.get(p.getUuid());
        if (r == null) return;
        if (r.faction == Faction.MISHI && !r.doorChosen) {   // the door must be chosen: skip only to the doors
            if (r.skipTo >= 0 && r.pc < r.skipTo) { r.pc = r.skipTo; r.wait = 0; r.awaiting = false; r.tweens.clear(); r.effects.clear(); }
            return;
        }
        r.steps.clear();
        r.pc = 0; r.wait = 0; r.awaiting = false;
        r.then(Run::finish);
    }

    /** Sends the character to their faction's starting place. */
    static void finish(ServerPlayerEntity p, Faction f, boolean fromScene) {
        CorinthioState.PlayerData d = QuestService.data(p);
        RpgData rd = d.rpg;
        boolean tutorial = !rd.prologue;   // the first arrival: the tutorial begins, and with it the starting kit
        rd.prologue = true;
        Rpg.dirty(p);
        ServerWorld o = p.getServer().getOverworld();
        int[] at = startOf(f, f == Faction.MISHI ? d.sin : null);
        int y = Landmarks.top(o, at[0], at[1]);
        while (y < o.getTopY() - 2 && (!o.getFluidState(new BlockPos(at[0], y, at[1])).isEmpty() || !o.getFluidState(new BlockPos(at[0], y + 1, at[1])).isEmpty())) y++;
        p.teleport(o, at[0] + 0.5, y, at[1] + 0.5, openYaw(o, at[0], y, at[1], at[2]), 0);
        p.getAbilities().invulnerable = p.isCreative();
        p.sendAbilitiesUpdate();
        if (tutorial) Rpg.giveStarterKit(p, rd);
        p.setHealth(p.getMaxHealth());
        JsonObject j = new JsonObject();
        j.addProperty("on", false);
        Net.ui(p, "cine", j);
        p.sendMessage(Text.literal(switch (f) {
            case AQUILLAR -> "Eastwatch. Sister Maud said to find the Warden in the yard.";
            case ASHEN -> "Free Fork, at the bottom of Brushy Fork. Somebody here knows who pulled you out.";
            case MISHI -> d.sin != null ? "The shrine of " + d.sin.displayName + ". Its priests are waiting." : "The Seven Devils.";
            case SONS_OF_ST_GEORGE -> "Holy Cross camp, held by the Sons for the Aquillar crown. General Aelfred is expecting you.";
            case WHEEL -> "Banner Elk, the Elders' city. The hooded man is waiting.";
        }).formatted(Formatting.YELLOW), false);
        QuestService.sync(p);
    }

    /** Block x, z and facing yaw of each faction's start. Mishi start at their patron's shrine. */
    /** The facing nearest the given one that is not staring into a wall or a tree trunk at arrival. */
    static float openYaw(ServerWorld w, int x, int y, int z, float want) {
        float best = want; int bestRun = -1;
        for (int k = 0; k < 16; k++) {
            float yaw = want + (k % 2 == 0 ? 1 : -1) * ((k + 1) / 2) * 22.5f;
            double dx = -Math.sin(Math.toRadians(yaw)), dz = Math.cos(Math.toRadians(yaw));
            int run = 0;
            for (; run < 8; run++) {
                var b = BlockPos.ofFloored(x + 0.5 + dx * (run + 1), y + 1.6, z + 0.5 + dz * (run + 1));
                if (!w.getBlockState(b).getCollisionShape(w, b).isEmpty() || !w.getBlockState(b.down()).getCollisionShape(w, b.down()).isEmpty()) break;
            }
            if (run >= 8) return yaw;
            if (run > bestRun) { bestRun = run; best = yaw; }
        }
        return best;
    }

    static int[] startOf(Faction f, Sin sin) {
        return switch (f) {
            case AQUILLAR -> new int[]{12151, -5101, 0};
            case ASHEN -> Camps.sited("Free Fork", 11877, -6905, 22);
            case SONS_OF_ST_GEORGE -> new int[]{-1900, -4306, 0};
            case WHEEL -> Camps.sited("the Wheel's waystation", -10031, 1303, 21);
            case MISHI -> {
                if (sin == null) yield new int[]{-5500, 2994, 0};
                yield switch (sin) {
                    case PRIDE -> new int[]{-5796, 2362, 0}; case GREED -> new int[]{-5340, 2410, 0};
                    case WRATH -> new int[]{-6204, 3034, 0}; case GLUTTONY -> new int[]{-6036, 4186, 0};
                    case ENVY -> new int[]{-4788, 2314, 0}; case SLOTH -> new int[]{-5652, 3946, 0};
                    case LUST -> new int[]{-5604, 1954, 0};
                };
            }
        };
    }

    private static void tick(MinecraftServer s) {
        if (RUNS.isEmpty()) return;
        for (Run r : new ArrayList<>(RUNS.values())) {
            if (r.p.isRemoved() || r.p.getServer() == null) { RUNS.remove(r.p.getUuid()); r.cleanup(); continue; }
            try { r.tick(); }
            catch (Exception e) {
                SaintsAndSins.LOG.error("Prologue failed; skipping to the start", e);
                RUNS.remove(r.p.getUuid());
                r.cleanup();
                finish(r.p, r.faction, false);
            }
        }
    }

    // ------------------------------------------------------------------ the running cutscene

    static final class Run {
        final ServerPlayerEntity p;
        final ServerWorld w;
        final Faction faction;
        BlockPos o;            // the current stage's origin
        final BlockPos base;
        final List<ToIntFunction<Run>> steps = new ArrayList<>();
        final List<Tween> tweens = new ArrayList<>();
        final List<Effect> effects = new ArrayList<>();
        final Map<String, Entity> actors = new HashMap<>();
        final Random rng = new Random();
        int pc, wait, t, choice = -1, options, skipTo = -1;
        boolean awaiting, done, doorChosen;

        Run(ServerPlayerEntity p, ServerWorld w, BlockPos o, Faction f) { this.p = p; this.w = w; this.base = o; this.o = o; this.faction = f; hold(); }

        net.minecraft.util.math.ChunkPos held;
        void hold() {
            release();
            held = new net.minecraft.util.math.ChunkPos(o);
            w.getChunkManager().addTicket(STAGE, held, 9, held);
        }
        void release() { if (held != null) w.getChunkManager().removeTicket(STAGE, held, 9, held); held = null; }

        void tick() {
            t++;
            // hold the character in their hidden pocket under the stage
            Vec3d hold = Vec3d.ofBottomCenter(o.add(0, -9, 0));
            if (p.getServerWorld() != w || p.squaredDistanceTo(hold) > 1) p.teleport(w, hold.x, hold.y, hold.z, 0, 0);
            for (int i = tweens.size() - 1; i >= 0; i--) if (tweens.get(i).step(this)) tweens.remove(i);
            if (pov) povTick();
            if (chaseId != null) chaseTick();
            for (int i = effects.size() - 1; i >= 0; i--) {
                Effect e = effects.get(i);
                if (t >= e.until || e.entityGone()) effects.remove(i); else e.fn.accept(this);
            }
            if (awaiting) return;
            if (wait > 0) { wait--; return; }
            while (pc < steps.size() && !done) {
                int n = steps.get(pc++).applyAsInt(this);
                if (n < 0) { awaiting = true; return; }
                if (n > 0) { wait = n - 1; return; }
            }
        }

        void finish() {
            if (done) return;
            done = true;
            RUNS.remove(p.getUuid());
            cleanup();
            Prologue.finish(p, faction, true);
        }

        void cleanup() {
            for (Entity e : actors.values()) { LIVE.remove(e.getUuid()); if (!e.isRemoved()) { e.stopRiding(); e.discard(); } }
            for (Entity e : extras) { LIVE.remove(e.getUuid()); if (!e.isRemoved()) e.discard(); }
            actors.clear(); extras.clear();
            release();
        }
        final List<Entity> extras = new ArrayList<>();

        // ---------------------------------------------------------------- the script vocabulary (each call adds a step)

        Run then(Consumer<Run> fn) { steps.add(r -> { fn.accept(r); return 0; }); return this; }
        Run waitT(int ticks) { steps.add(r -> ticks); return this; }
        /** A step that waits for a choice. */
        Run choice(String prompt, String... opts) {
            steps.add(r -> {
                JsonObject j = new JsonObject();
                j.addProperty("prompt", prompt);
                JsonArray a = new JsonArray();
                for (String s : opts) a.add(s);
                j.add("opts", a);
                r.options = opts.length;
                r.choice = -1;
                Net.ui(r.p, "choice", j);
                return -1;
            });
            return this;
        }
        /** Moves the stage (and the hidden character, so chunks and entities stay loaded) to base + dx, dz. */
        Run stage(int dx, int dz) {
            return then(r -> { r.o = r.base.add(dx, 0, dz); r.hold(); pocket(r); });
        }
        Run build(Consumer<Stage> fn) { return then(r -> fn.accept(new Stage(r.w, r.o))); }

        Run card(String text, int ticks) {
            return then(r -> { JsonObject j = new JsonObject(); j.addProperty("text", text); j.addProperty("t", ticks); Net.ui(r.p, "card", j); });
        }
        Run fade(float to, int ticks) { return fade(to, ticks, 0x000000); }
        Run fade(float to, int ticks, int color) {
            return then(r -> { JsonObject j = new JsonObject(); j.addProperty("to", to); j.addProperty("t", ticks); j.addProperty("c", color); Net.ui(r.p, "fade", j); });
        }
        /** The scene's light: the hour (0-24000), cloud cover (0 fair to 1 overcast), a colour wash (ARGB, keep alpha low) and a dark edge (0-1), eased in over the ticks. */
        Run mood(int time, float cover, int grade, float vignette, int ticks) {
            return then(r -> { JsonObject j = new JsonObject(); j.addProperty("time", time); j.addProperty("cover", cover); j.addProperty("grade", grade);
                j.addProperty("vig", vignette); j.addProperty("t", ticks); Net.ui(r.p, "mood", j); });
        }
        Run shake(float amount, int ticks) {
            return then(r -> { JsonObject j = new JsonObject(); j.addProperty("a", amount); j.addProperty("t", ticks); Net.ui(r.p, "shake", j); });
        }
        /** Camera glides to (x, y, z) looking at (lx, ly, lz) over the given ticks (0 = cut). */
        Run cam(double x, double y, double z, double lx, double ly, double lz, int ticks) {
            return then(r -> { r.pov = false; r.chaseId = null; r.camNow(x, y, z, lx, ly, lz, ticks); });
        }
        void camNow(double x, double y, double z, double lx, double ly, double lz, int ticks) {
            double dx = lx - x, dy = ly - y, dz = lz - z;
            float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
            float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
            JsonObject j = new JsonObject();
            j.addProperty("x", o.getX() + x); j.addProperty("y", o.getY() + y); j.addProperty("z", o.getZ() + z);
            j.addProperty("yaw", yaw); j.addProperty("pitch", pitch); j.addProperty("t", ticks);
            j.addProperty("lx", o.getX() + lx); j.addProperty("ly", o.getY() + ly); j.addProperty("lz", o.getZ() + lz);
            Net.ui(p, "cam", j);
        }
        /** The camera moves to an offset from wherever an actor now stands, looking at them (lookY above their feet). */
        Run camOn(String id, double ox, double oy, double oz, double lookY, int ticks) {
            return then(r -> { r.pov = false; r.chaseId = null; Entity e = r.actors.get(id); if (e == null) return;
                double ex = e.getX() - r.o.getX(), ey = e.getY() - r.o.getY(), ez = e.getZ() - r.o.getZ();
                r.camNow(ex + ox, ey + oy, ez + oz, ex, ey + lookY, ez, ticks); });
        }
        // the over-the-shoulder camera: it rides just behind your own character's head and turns to look at things
        boolean pov;
        String povId;
        Vec3d povLook, povCur, povDir;
        double povLookY, povRate = 1;
        /** From now on the camera rides at your shoulder, turning to look at (lx, ly, lz) over about the given ticks (0 = at once). */
        Run pov(double lx, double ly, double lz, int ticks) {
            return then(r -> { r.povStart(ticks); r.povId = null; r.povLook = new Vec3d(lx, ly, lz); });
        }
        /** The shoulder camera keeps an actor in view (lookY above their feet) wherever they go. */
        Run povOn(String id, double lookY, int ticks) {
            return then(r -> { r.povStart(ticks); r.povId = id; r.povLookY = lookY; });
        }
        void povStart(int ticks) {
            chaseId = null;
            if (!pov) povCur = null;
            pov = true;
            povRate = ticks <= 0 ? 1 : 1 - Math.pow(0.05, 1.0 / ticks);   // most of the way round in the given ticks
        }
        void povTick() {
            Entity you = actors.get("you");
            if (you == null) { pov = false; return; }
            Vec3d target = povLook;
            if (povId != null) { Entity e = actors.get(povId); if (e == null) return; target = pos(povId).add(0, povLookY, 0); }
            if (target == null) return;
            povCur = povCur == null ? target : povCur.lerp(target, povRate);
            if (povRate >= 1) povRate = 0.2;
            Vec3d feet = pos("you");
            Vec3d eye = feet.add(0, you.getPose() == EntityPose.CROUCHING ? 1.2 : 1.6, 0);
            double dx = povCur.x - eye.x, dz = povCur.z - eye.z, h = Math.hypot(dx, dz);
            if (h > 0.6 || povDir == null) povDir = h > 0.001 ? new Vec3d(dx / h, 0, dz / h) : new Vec3d(0, 0, 1);
            Vec3d right = new Vec3d(-povDir.z, 0, povDir.x);
            Vec3d cam = eye.subtract(povDir.multiply(1.25)).add(right.multiply(0.5)).add(0, 0.3, 0);
            camNow(cam.x, cam.y, cam.z, povCur.x, povCur.y, povCur.z, 2);
            // your character looks where the camera looks
            if (tweens.stream().noneMatch(tw -> tw.e == you)) {
                float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
                you.setHeadYaw(yaw);
                if (you.getPose() != EntityPose.SLEEPING) you.setBodyYaw(yaw);
            }
        }
        // the chase camera: it follows an actor from behind, on the far side from what they are looking at, so both are in frame
        String chaseId, chaseFocusId;
        Vec3d chaseFocus, chaseDir, chaseFixed;
        double chD0, chD1, chH0, chH1;
        int chStart, chDur;
        /** The camera follows an actor, pulling out from d0 to d1 blocks behind (and h0 to h1 up) over the given ticks. */
        Run chase(String id, double d0, double d1, double h0, double h1, int ticks) {
            return then(r -> { r.pov = false; r.chaseFixed = null; if (!id.equals(r.chaseId)) { r.chaseDir = null; r.chaseFocusSm = null; r.chaseAnchor = null; } r.chaseId = id;
                r.chD0 = d0; r.chD1 = d1; r.chH0 = h0; r.chH1 = h1; r.chStart = r.t; r.chDur = Math.max(1, ticks); });
        }
        /** The camera stands at (x, y, z) and turns to follow an actor (lookY above their feet). */
        Run watch(String id, double x, double y, double z, double lookY) {
            return then(r -> { r.pov = false; r.chaseId = id; r.chaseFixed = new Vec3d(x, y, z); r.chD0 = lookY; });
        }
        /** What the chase camera keeps in frame beyond its actor: a point, or (chaseFocusOn) another actor. */
        Vec3d chaseFocusSm;
        Vec3d chaseAnchor;
        Run chaseFocus(double x, double y, double z) { return then(r -> { r.chaseFocusId = null; r.chaseFocus = new Vec3d(x, y, z); }); }
        Run chaseFocusOn(String id) { return then(r -> r.chaseFocusId = id); }
        void chaseTick() {
            Entity e = actors.get(chaseId);
            if (e == null) return;
            Vec3d a = pos(chaseId);
            if (chaseFixed != null) {   // watch: the camera stands still and turns to keep the actor in view
                Vec3d at = a.add(0, chD0, 0);
                camNow(chaseFixed.x, chaseFixed.y, chaseFixed.z, at.x, at.y, at.z, 3);
                return;
            }
            Vec3d raw = chaseFocusId != null && actors.containsKey(chaseFocusId) ? pos(chaseFocusId).add(0, 1.2, 0) : chaseFocus;
            // the focus point itself drifts to a new mark rather than jumping, so a change of subject is a slow pan
            if (raw == null) chaseFocusSm = null;
            else chaseFocusSm = chaseFocusSm == null ? raw : chaseFocusSm.lerp(raw, 0.03);
            Vec3d focus = chaseFocusSm;
            Vec3d want = chaseDir;
            double fd = focus == null ? 0 : Math.hypot(focus.x - a.x, focus.z - a.z);
            if (focus != null && fd > 6) want = new Vec3d(focus.x - a.x, 0, focus.z - a.z).normalize();
            else if (chaseDir == null) { double yr = Math.toRadians(e.getYaw()); want = new Vec3d(-Math.sin(yr), 0, Math.cos(yr)); }
            // close to the subject the bearing is unsteady, so the camera holds its side; otherwise it comes round very slowly
            chaseDir = chaseDir == null ? want : chaseDir.lerp(want, 0.012).normalize();
            double k = MathHelper.clamp((t - chStart) / (double) chDur, 0, 1);
            k = k * k * (3 - 2 * k);
            double d = MathHelper.lerp(k, chD0, chD1), h = MathHelper.lerp(k, chH0, chH1);
            Vec3d right = new Vec3d(-chaseDir.z, 0, chaseDir.x);
            Vec3d topNow = a.add(0, e.hasVehicle() ? 2.4 : 1.6, 0);
            // a loose follow: the camera trails its subject, who drifts about the middle third of the frame rather than sitting dead centre
            chaseAnchor = chaseAnchor == null || chaseAnchor.distanceTo(topNow) > 12 ? topNow : chaseAnchor.lerp(topNow, 0.06);
            Vec3d top = chaseAnchor;
            Vec3d cam = top.subtract(chaseDir.multiply(d)).add(right.multiply(d * 0.18)).add(0, h, 0);
            double reach = focus == null ? 4 : Math.min(Math.min(14, d * 0.5), focus.distanceTo(top) * 0.45);
            Vec3d look = top.add(chaseDir.multiply(reach)).add(0, -h * 0.25, 0);
            // never through a wall: if a block stands between the subject and the camera, the camera comes in in front of it
            Vec3d from = topNow.add(o.getX(), o.getY(), o.getZ()), to = cam.add(o.getX(), o.getY(), o.getZ());
            var hit = w.raycast(new net.minecraft.world.RaycastContext(from, to, net.minecraft.world.RaycastContext.ShapeType.VISUAL, net.minecraft.world.RaycastContext.FluidHandling.NONE, e));
            if (hit.getType() == net.minecraft.util.hit.HitResult.Type.BLOCK) {
                Vec3d p = hit.getPos().subtract(o.getX(), o.getY(), o.getZ());
                cam = p.add(topNow.subtract(p).normalize().multiply(0.4));
            }
            camNow(cam.x, cam.y, cam.z, look.x, look.y, look.z, 3);
        }
        /** The camera follows an actor from an offset for the given ticks. */
        Run follow(String id, double ox, double oy, double oz, int ticks) {
            return then(r -> { r.pov = false; r.chaseId = null; r.effects.add(new Effect(r.t + ticks, r.actors.get(id), x -> {
                Entity e = x.actors.get(id);
                if (e == null) return;
                double ex = e.getX() - x.o.getX(), ey = e.getY() - x.o.getY(), ez = e.getZ() - x.o.getZ();
                x.camNow(ex + ox, ey + oy, ez + oz, ex, ey + 1.2, ez, 3);
            })); });
        }

        /** A line of dialogue; waits long enough to read it. */
        Run say(String who, String text) { return say(who, text, 50 + text.length() * 2); }
        Run say(String who, String text, int ticks) {
            steps.add(r -> { r.sub(who, text, ticks); return ticks; });
            return this;
        }
        /** Says the option the player picked, as their own line. */
        Run sayChoice(String... opts) {
            steps.add(r -> {
                String s = r.choice >= 0 && r.choice < opts.length ? opts[r.choice] : opts[0];
                int t = 40 + s.length() * 2;
                r.sub(r.p.getName().getString(), s, t);
                return t;
            });
            return this;
        }
        void sub(String who, String text, int ticks) {
            JsonObject j = new JsonObject();
            j.addProperty("who", who); j.addProperty("text", text); j.addProperty("t", ticks);
            Net.ui(p, "sub", j);
        }

        Run actor(String id, String name, String skin, double x, double y, double z, float yaw) {
            return then(r -> r.spawnActor(id, name, skin, x, y, z, yaw));
        }
        CorinthioNpcEntity spawnActor(String id, String name, String skin, double x, double y, double z, float yaw) {
            CorinthioNpcEntity e = SaintsAndSins.NPC.create(w);
            if (e == null) return null;
            e.actor("actor_" + id, name, skin);
            e.setAiDisabled(true);
            e.setNoGravity(true);
            e.setInvulnerable(true);
            double ay = o.getY() + y;
            if (y == 0) ay = groundAt(o.getX() + x, ay, o.getZ() + z, 24);   // "on the ground": stand on whatever is there
            e.refreshPositionAndAngles(o.getX() + x, ay, o.getZ() + z, yaw, 0);
            e.setHeadYaw(yaw); e.setBodyYaw(yaw);
            LIVE.add(e.getUuid());
            w.spawnEntity(e);
            Entity old = actors.put(id, e);
            if (old != null) { LIVE.remove(old.getUuid()); old.discard(); }
            return e;
        }
        Run you(double x, double y, double z, float yaw) { return then(r -> r.spawnActor("you", r.p.getName().getString(), Creation.skinOf(r.p), x, y, z, yaw)); }

        Run gear(String id, Item main, Item off, Item head, Item chest, Item legs, Item feet, int dye) {
            return then(r -> {
                if (!(r.actors.get(id) instanceof MobEntity m)) return;
                Item[] items = {main, off, head, chest, legs, feet};
                EquipmentSlot[] slots = {EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND, EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
                for (int i = 0; i < 6; i++) {
                    ItemStack s = items[i] == null ? ItemStack.EMPTY : new ItemStack(items[i]);
                    if (dye >= 0 && !s.isEmpty() && Registries.ITEM.getId(items[i]).getPath().startsWith("leather_"))
                        s.set(DataComponentTypes.DYED_COLOR, new DyedColorComponent(dye, false));
                    m.equipStack(slots[i], s);
                    m.setEquipmentDropChance(slots[i], 0);
                }
            });
        }
        Run hold(String id, Item main) {
            return then(r -> { if (r.actors.get(id) instanceof MobEntity m) m.equipStack(EquipmentSlot.MAINHAND, main == null ? ItemStack.EMPTY : new ItemStack(main)); });
        }
        Run pose(String id, EntityPose pose) { return then(r -> { Entity e = r.actors.get(id); if (e != null) e.setPose(pose); }); }
        Run scale(String id, double s) {
            return then(r -> { if (r.actors.get(id) instanceof MobEntity m && m.getAttributeInstance(EntityAttributes.GENERIC_SCALE) != null)
                m.getAttributeInstance(EntityAttributes.GENERIC_SCALE).setBaseValue(s); });
        }
        Run swing(String id) { return then(r -> { if (r.actors.get(id) instanceof MobEntity m) m.swingHand(Hand.MAIN_HAND); }); }
        Run face(String id, float yaw) { return then(r -> { Entity e = r.actors.get(id); if (e != null) { e.setYaw(yaw); e.setHeadYaw(yaw); e.setBodyYaw(yaw); } }); }
        Run faceTo(String id, double x, double z) {
            return then(r -> { Entity e = r.actors.get(id); if (e == null) return;
                float yaw = (float) Math.toDegrees(Math.atan2(-(r.o.getX() + x - e.getX()), r.o.getZ() + z - e.getZ()));
                e.setYaw(yaw); e.setHeadYaw(yaw); e.setBodyYaw(yaw); });
        }
        Run remove(String id) { return then(r -> r.removeNow(id)); }
        void removeNow(String id) { Entity e = actors.remove(id); if (e != null) { LIVE.remove(e.getUuid()); e.stopRiding(); e.discard(); } }
        /**
         * Walks an actor to (x, z) over the given ticks, feet on the ground the whole way (up steps, over hills); a
         * dragon, a display or a lying body moves in a straight line instead. arc lifts the middle of the path (a jump).
         */
        Run move(String id, double x, double y, double z, int ticks) { return move(id, x, y, z, ticks, 0, true); }
        Run move(String id, double x, double y, double z, int ticks, double arc, boolean turn) { return go(id, x, y, z, ticks, arc, turn, true); }
        /** Moves an actor in a straight line through the air (rising out of the floor, a body laid down). */
        Run fly(String id, double x, double y, double z, int ticks) { return go(id, x, y, z, ticks, 0, false, false); }
        Run go(String id, double x, double y, double z, int ticks, double arc, boolean turn, boolean onFoot) {
            return then(r -> r.goNow(id, x, y, z, ticks, arc, turn, onFoot));
        }
        void goNow(String id, double x, double y, double z, int ticks, double arc, boolean turn, boolean onFoot) {
            Entity e = actors.get(id);
            if (e == null) return;
            if (e.getVehicle() != null) e = e.getVehicle();   // a rider goes where the horse goes
            final Entity mover = e;
            tweens.removeIf(tw -> tw.e == mover);
            // solid things on the stage (a scaffold, a tower): a walk on the ground goes round them, never through
            if (onFoot && arc == 0 && !solids.isEmpty() && !free.contains(id) && Math.abs(y) < 0.6 && e.getY() - o.getY() < 0.6) {
                double sx = e.getX() - o.getX(), sz = e.getZ() - o.getZ(), pad = e.getWidth() / 2 + 0.15;
                for (double[] b : solids) {
                    double x0 = b[0] - pad, x1 = b[1] + pad, z0 = b[2] - pad, z1 = b[3] + pad;
                    if (x > x0 && x < x1 && z > z0 && z < z1) {   // a mark inside it: stop at its nearest side instead
                        double dl = x - x0, dr = x1 - x, dn = z - z0, ds = z1 - z, m = Math.min(Math.min(dl, dr), Math.min(dn, ds));
                        if (m == dl) x = x0; else if (m == dr) x = x1; else if (m == dn) z = z0; else z = z1;
                    }
                    if (!crosses(sx, sz, x, z, x0 + 0.05, x1 - 0.05, z0 + 0.05, z1 - 0.05)) continue;
                    // round the corner that makes the shorter walk, with neither leg cutting through
                    double[][] corners = {{x0, z0}, {x1, z0}, {x0, z1}, {x1, z1}};
                    double bestLen = 1e9; double[] via = null;
                    for (double[] c : corners) {
                        if (crosses(sx, sz, c[0], c[1], x0 + 0.05, x1 - 0.05, z0 + 0.05, z1 - 0.05) || crosses(c[0], c[1], x, z, x0 + 0.05, x1 - 0.05, z0 + 0.05, z1 - 0.05)) continue;
                        double len = Math.hypot(c[0] - sx, c[1] - sz) + Math.hypot(x - c[0], z - c[1]);
                        if (len < bestLen) { bestLen = len; via = c; }
                    }
                    if (via == null) via = corners[sx < (x0 + x1) / 2 ? (sz < (z0 + z1) / 2 ? 0 : 2) : (sz < (z0 + z1) / 2 ? 1 : 3)];
                    double total = Math.max(0.01, Math.hypot(x - sx, z - sz)), pace = ticks / total;   // keep the same walking speed
                    int t1 = Math.max(2, (int) Math.round(Math.hypot(via[0] - sx, via[1] - sz) * pace)), t2 = Math.max(2, (int) Math.round(Math.hypot(x - via[0], z - via[1]) * pace));
                    final double fx = x, fz = z;
                    final double[] v = via;
                    tweens.add(new Tween(e, e.getPos(), new Vec3d(o.getX() + v[0], o.getY() + y, o.getZ() + v[1]), t, t1, 0, turn, false, (e instanceof CorinthioNpcEntity || e instanceof HorseEntity)));
                    Scripts.later(this, t1, r -> { if (r.tweens.stream().noneMatch(tw -> tw.e == mover)) r.goNow(id, fx, y, fz, t2, 0, turn, true); });
                    return;
                }
            }
            boolean walk = onFoot && arc == 0 && (e instanceof CorinthioNpcEntity || e instanceof HorseEntity) && e.getPose() != EntityPose.SLEEPING;
            tweens.add(new Tween(e, e.getPos(), new Vec3d(o.getX() + x, o.getY() + y, o.getZ() + z), t, ticks, arc, turn, e instanceof EnderDragonEntity, walk));
        }

        /** Boxes nobody walks through, as {x0, x1, z0, z1} in stage coordinates, and the actors allowed inside them. */
        final List<double[]> solids = new ArrayList<>();
        final Set<String> free = new HashSet<>();
        Run solid(double x0, double x1, double z0, double z1) { return then(r -> r.solids.add(new double[]{x0, x1, z0, z1})); }
        Run freeOf(String id) { return then(r -> r.free.add(id)); }
        /** Whether the segment from (ax,az) to (bx,bz) passes through the open box. */
        static boolean crosses(double ax, double az, double bx, double bz, double x0, double x1, double z0, double z1) {
            double t0 = 0, t1 = 1, dx = bx - ax, dz = bz - az;
            double[] p = {-dx, dx, -dz, dz}, q = {ax - x0, x1 - ax, az - z0, z1 - az};
            for (int i = 0; i < 4; i++) {
                if (p[i] == 0) { if (q[i] <= 0) return false; continue; }
                double s = q[i] / p[i];
                if (p[i] < 0) { if (s > t1) return false; if (s > t0) t0 = s; }
                else { if (s < t0) return false; if (s < t1) t1 = s; }
            }
            return t0 < t1;
        }

        /** Where feet rest at (x, z) near height y (absolute): climbs out of up to `up` blocks of ground, drops down to the next floor. */
        double groundAt(double x, double y, double z, int up) {
            BlockPos.Mutable m = new BlockPos.Mutable();
            int bx = MathHelper.floor(x), bz = MathHelper.floor(z), by = MathHelper.floor(y + 0.5);
            for (int k = 0; k < up && solid(m.set(bx, by, bz)); k++) by++;
            if (solid(m.set(bx, by, bz))) return y;
            for (int k = 0; k < 16 && !solid(m.set(bx, by - 1, bz)); k++) by--;
            m.set(bx, by - 1, bz);
            var sh = w.getBlockState(m).getCollisionShape(w, m);
            return sh.isEmpty() ? y : by - 1 + sh.getMax(Direction.Axis.Y);
        }
        private boolean solid(BlockPos q) {
            BlockState s = w.getBlockState(q);
            return !s.isAir() && !s.isOf(Blocks.BARRIER) && !s.getCollisionShape(w, q).isEmpty();
        }
        Run ride(String rider, String mount) { return then(r -> { Entity a = r.actors.get(rider), b = r.actors.get(mount); if (a != null && b != null) a.startRiding(b, true); }); }
        Run dismount(String rider, double x, double y, double z) {
            return then(r -> { Entity a = r.actors.get(rider); if (a == null) return; a.stopRiding();
                a.refreshPositionAndAngles(r.o.getX() + x, r.o.getY() + y, r.o.getZ() + z, a.getYaw(), 0); });
        }

        /** Runs fn every tick for the given ticks (in the background). */
        Run every(int ticks, Consumer<Run> fn) { return then(r -> r.effects.add(new Effect(r.t + ticks, null, fn))); }

        Run sound(Object ev, double x, double y, double z, float vol, float pitch) { return then(r -> r.snd(ev, x, y, z, vol, pitch)); }
        @SuppressWarnings("unchecked")
        void snd(Object ev, double x, double y, double z, float vol, float pitch) {
            double ax = o.getX() + x, ay = o.getY() + y, az = o.getZ() + z;
            if (ev instanceof SoundEvent s) w.playSound(null, ax, ay, az, s, SoundCategory.MASTER, vol, pitch);
            else if (ev instanceof RegistryEntry<?> re) w.playSound(null, ax, ay, az, (RegistryEntry<SoundEvent>) re, SoundCategory.MASTER, vol, pitch);
        }
        void fx(ParticleEffect pe, double x, double y, double z, int n, double sx, double sy, double sz, double speed) {
            w.spawnParticles(p, pe, true, o.getX() + x, o.getY() + y, o.getZ() + z, n, sx, sy, sz, speed);
        }
        Run boom(double x, double y, double z, float vol) {
            return then(r -> {
                r.fx(ParticleTypes.EXPLOSION_EMITTER, x, y, z, 1, 0, 0, 0, 0);
                r.fx(ParticleTypes.LARGE_SMOKE, x, y, z, 30, 1.5, 1.5, 1.5, 0.05);
                r.fx(ParticleTypes.FLAME, x, y, z, 20, 1, 1, 1, 0.08);
                r.snd(SoundEvents.ENTITY_GENERIC_EXPLODE, x, y, z, vol, 0.8f + r.rng.nextFloat() * 0.3f);
            });
        }

        /** An item display (a shield, a visage), registered as an actor. */
        Run display(String id, String item, double x, double y, double z, float yaw, float scale, boolean glow) {
            return then(r -> {
                DisplayEntity.ItemDisplayEntity d = EntityType.ITEM_DISPLAY.create(r.w);
                if (d == null) return;
                try {
                    d.readNbt(StringNbtReader.parse("{item:{id:\"" + item + "\",count:1},teleport_duration:3,item_display:\"fixed\","
                            + "transformation:{left_rotation:[0f,0f,0f,1f],right_rotation:[0f,0f,0f,1f],translation:[0f,0f,0f],scale:["
                            + scale + "f," + scale + "f," + scale + "f]}" + (glow ? ",brightness:{sky:15,block:15}" : "") + "}"));
                } catch (Exception ex) { SaintsAndSins.LOG.warn("Bad display", ex); }
                d.refreshPositionAndAngles(r.o.getX() + x, r.o.getY() + y, r.o.getZ() + z, yaw, 0);
                LIVE.add(d.getUuid());
                r.w.spawnEntity(d);
                r.actors.put(id, d);
            });
        }
        Run horse(String id, double x, double y, double z, float yaw) { return horse(id, x, y, z, yaw, "diamond", 0); }
        /** A barded warhorse: armor is iron, gold or diamond; variant picks the coat. */
        Run horse(String id, double x, double y, double z, float yaw, String armor, int variant) {
            return then(r -> r.spawnHorse(id, r.o.getX() + x, r.o.getY() + y, r.o.getZ() + z, yaw, armor, variant));
        }
        HorseEntity spawnHorse(String id, double ax, double ay, double az, float yaw, String armor, int variant) {
            HorseEntity h = EntityType.HORSE.create(w);
            if (h == null) return null;
            try { h.readNbt(StringNbtReader.parse("{Variant:" + variant + ",Tame:1b,NoAI:1b,Invulnerable:1b,NoGravity:1b,body_armor_item:{id:\"minecraft:" + armor + "_horse_armor\",count:1}}")); }
            catch (Exception ex) { SaintsAndSins.LOG.warn("Bad horse", ex); }
            h.refreshPositionAndAngles(ax, ay, az, yaw, 0);
            h.setHeadYaw(yaw); h.setBodyYaw(yaw);
            LIVE.add(h.getUuid());
            w.spawnEntity(h);
            Entity old = actors.put(id, h);
            if (old != null) { LIVE.remove(old.getUuid()); old.discard(); }
            return h;
        }
        /** Puts an actor in the saddle of a new barded horse where they stand (the horse is "&lt;rider&gt;_h"). */
        Run mount(String rider, String armor) {
            return then(r -> { Entity a = r.actors.get(rider); if (a == null) return;
                HorseEntity h = r.spawnHorse(rider + "_h", a.getX(), a.getY(), a.getZ(), a.getYaw(), armor, Math.floorMod(rider.hashCode(), 7));
                if (h != null) a.startRiding(h, true); });
        }
        /** Everyone listed gets down beside their horse, and the horses are led off to the given point in a loose herd. */
        Run dismountAll(List<String> riders, double hx, double hz) {
            return then(r -> { int n = 0;
                for (String id : riders) {
                    Entity a = r.actors.get(id);
                    if (a == null || !(a.getVehicle() instanceof HorseEntity h)) continue;
                    a.stopRiding();
                    double yr = Math.toRadians(h.getYaw());
                    a.refreshPositionAndAngles(h.getX() + Math.cos(yr) * 1.1, h.getY(), h.getZ() + Math.sin(yr) * 1.1, h.getYaw(), 0);
                    String hid = id + "_h";
                    int k = n++;
                    Scripts.later(r, 10 + k, x -> x.goNow(hid, hx + (k % 6) * 2.2 - 5.5, 0, hz - (k / 6) * 2.5, 90, 0, true, true));
                } }); }
        Run dragon(String id, double x, double y, double z, float faceYaw) {
            return then(r -> {
                EnderDragonEntity d = EntityType.ENDER_DRAGON.create(r.w);
                if (d == null) return;
                d.setAiDisabled(true);
                d.setNoGravity(true);
                d.setInvulnerable(true);
                d.refreshPositionAndAngles(r.o.getX() + x, r.o.getY() + y, r.o.getZ() + z, faceYaw + 180, 0);
                LIVE.add(d.getUuid());
                r.w.spawnEntity(d);
                r.actors.put(id, d);
            });
        }
        /** Arrows loosed straight up from each archer. */
        Run volley(String... archers) {
            return then(r -> {
                for (String a : archers) {
                    Entity e = r.actors.get(a);
                    if (e == null) continue;
                    ArrowEntity ar = new ArrowEntity(r.w, e.getX(), e.getY() + 1.5, e.getZ(), new ItemStack(Items.ARROW), null);
                    ar.setVelocity((r.rng.nextDouble() - .5) * .1, 2.2, (r.rng.nextDouble() - .5) * .1);
                    ar.pickupType = PersistentProjectileEntity.PickupPermission.DISALLOWED;
                    LIVE.add(ar.getUuid());
                    r.w.spawnEntity(ar);
                    r.extras.add(ar);
                    if (e instanceof MobEntity m) m.swingHand(Hand.MAIN_HAND);
                }
                r.snd(SoundEvents.ENTITY_ARROW_SHOOT, 0, 2, 24, 2f, 0.8f);
            });
        }
        Vec3d pos(String id) { Entity e = actors.get(id); return e == null ? Vec3d.ZERO : e.getPos().subtract(o.getX(), o.getY(), o.getZ()); }

        // ---------------------------------------------------------------- fighting

        /** The red flash and cry of a blow landing. */
        void hurtNow(Entity e) { if (e != null && !e.isRemoved()) w.sendEntityDamage(e, w.getDamageSources().generic()); }
        void faceNow(Entity e, Entity at) {
            if (e == null || at == null) return;
            float yaw = (float) Math.toDegrees(Math.atan2(-(at.getX() - e.getX()), at.getZ() - e.getZ()));
            e.setYaw(yaw); e.setHeadYaw(yaw); e.setBodyYaw(yaw);
        }
        /** Two actors trade blows for the given ticks: swings, parries on shields, now and then a hit. */
        Run fight(String a, String b, int ticks) { return then(r -> r.fightNow(a, b, ticks)); }
        void fightNow(String a, String b, int ticks) {
            Run r = this;
            {
                int phase = r.rng.nextInt(12);
                r.effects.add(new Effect(r.t + ticks, r.actors.get(a), x -> {
                    Entity ea = x.actors.get(a), eb = x.actors.get(b);
                    if (ea == null || eb == null || eb.getPose() == EntityPose.SLEEPING || ea.getPose() == EntityPose.SLEEPING) return;
                    if (x.tweens.stream().noneMatch(tw -> tw.e == ea)) x.faceNow(ea, eb);
                    if (x.tweens.stream().noneMatch(tw -> tw.e == eb)) x.faceNow(eb, ea);
                    int c = (x.t + phase) % 24;
                    if (c != 0 && c != 12) return;
                    Entity att = c == 0 ? ea : eb, def = c == 0 ? eb : ea;
                    if (att instanceof MobEntity m) m.swingHand(Hand.MAIN_HAND);
                    double sx = def.getX() - x.o.getX(), sy = def.getY() - x.o.getY() + 1.2, sz = def.getZ() - x.o.getZ();
                    if (x.rng.nextInt(3) == 0) { x.hurtNow(def); x.snd(SoundEvents.ENTITY_PLAYER_ATTACK_STRONG, sx, sy, sz, 1.2f, 0.9f + x.rng.nextFloat() * 0.2f); }
                    else { x.snd(SoundEvents.ITEM_SHIELD_BLOCK, sx, sy, sz, 1f, 0.8f + x.rng.nextFloat() * 0.4f); x.fx(ParticleTypes.CRIT, sx, sy, sz, 4, 0.2, 0.2, 0.2, 0.2); }
                }));
            }
        }
        /** by strikes victim down: a swing, a hit, and the body falls. */
        Run kill(String victim, String by) { return then(r -> r.killNow(victim, by)); }
        void killNow(String victim, String by) {
            Run r = this;
            {
                Entity v = r.actors.get(victim), k = by == null ? null : r.actors.get(by);
                if (v == null) return;
                if (v.getVehicle() instanceof HorseEntity h) {   // out of the saddle, and the horse bolts
                    v.stopRiding();
                    v.refreshPositionAndAngles(h.getX() + 1.0, h.getY(), h.getZ(), v.getYaw(), 0);
                    double ang = r.rng.nextDouble() * Math.PI * 2;
                    r.tweens.removeIf(tw -> tw.e == h);
                    r.tweens.add(new Tween(h, h.getPos(), h.getPos().add(Math.sin(ang) * 14, 0, Math.cos(ang) * 14), r.t, 50, 0, true, false, true));
                }
                if (k instanceof MobEntity m) { r.faceNow(k, v); m.swingHand(Hand.MAIN_HAND); }
                r.hurtNow(v);
                r.tweens.removeIf(tw -> tw.e == v);
                r.effects.removeIf(ef -> ef.tied == v);
                Vec3d q = r.pos(victim);
                r.snd(SoundEvents.ENTITY_PLAYER_ATTACK_CRIT, q.x, q.y + 1, q.z, 1.4f, 0.8f);
                r.snd(SoundEvents.ENTITY_PLAYER_HURT, q.x, q.y + 1, q.z, 1f, 0.7f);
                r.fx(dust(0x8A1010, 1.2f), q.x, q.y + 1.1, q.z, 12, 0.25, 0.3, 0.25, 0);
                if (v instanceof MobEntity m) { m.equipStack(EquipmentSlot.MAINHAND, ItemStack.EMPTY); m.clearActiveItem(); }
                v.setPose(EntityPose.SLEEPING);
            }
        }
        /** A hit that does not kill. */
        Run hurt(String id) { return then(r -> { Entity e = r.actors.get(id); r.hurtNow(e); if (e != null) { Vec3d q = r.pos(id); r.snd(SoundEvents.ENTITY_PLAYER_HURT, q.x, q.y + 1, q.z, 1f, 1f); } }); }
        /** Raises what an actor holds: a spear overhead, a bow drawn, a horn to the lips, a shield up; false lowers it. */
        Run use(String id, boolean on) {
            return then(r -> { if (r.actors.get(id) instanceof MobEntity m) { if (on) m.setCurrentHand(Hand.MAIN_HAND); else m.clearActiveItem(); } });
        }
        Run useOff(String id, boolean on) {
            return then(r -> { if (r.actors.get(id) instanceof MobEntity m) { if (on) m.setCurrentHand(Hand.OFF_HAND); else m.clearActiveItem(); } });
        }
        /** A child held on a parent's hip, for the given ticks. */
        Run carry(String child, String by, int ticks) {
            return then(r -> r.effects.add(new Effect(r.t + ticks, r.actors.get(by), x -> {
                Entity c = x.actors.get(child), b = x.actors.get(by);
                if (c == null || b == null) return;
                float yaw = b.getYaw();
                double fx = -Math.sin(Math.toRadians(yaw)), fz = Math.cos(Math.toRadians(yaw));
                double rx = -fz, rz = fx;   // to the carrier's right
                c.refreshPositionAndAngles(b.getX() + fx * 0.32 + rx * 0.22, b.getY() + 0.62, b.getZ() + fz * 0.32 + rz * 0.22, yaw, 0);
                c.setHeadYaw(yaw); c.setBodyYaw(yaw);
            })));
        }
        /** A faint glimmer that hangs about an actor, there and gone again, for the given ticks. */
        Run shimmer(String id, int ticks) {
            return then(r -> r.effects.add(new Effect(r.t + ticks, r.actors.get(id), x -> {
                Entity e = x.actors.get(id);
                if (e == null) return;
                double ex = e.getX() - x.o.getX(), ey = e.getY() - x.o.getY(), ez = e.getZ() - x.o.getZ();
                if (x.t % 2 == 0) x.fx(dust(0xF2EEDC, 0.55f), ex, ey + 1.0, ez, 2, 0.28, 0.75, 0.28, 0);
                if (x.t % 9 == 0) x.fx(ParticleTypes.END_ROD, ex, ey + 1.0, ez, 1, 0.3, 0.7, 0.3, 0.004);
                if (x.t % 13 == 0) x.fx(ParticleTypes.WAX_OFF, ex, ey + 1.2, ez, 1, 0.3, 0.6, 0.3, 0.02);
            })));
        }
        /** Silences an actor: no ambient calls, wingbeats or hurt sounds (a dead wyrm stays quiet). */
        Run silence(String id) { return then(r -> { Entity e = r.actors.get(id); if (e != null) e.setSilent(true); }); }
        /** Takes parts off a dragon on the client: 1 the head, 2 the left claw, 4 lies dead (bits add up). */
        Run cut(String id, int mask) {
            return then(r -> { Entity e = r.actors.get(id); if (e == null) return;
                JsonObject j = new JsonObject(); j.addProperty("e", e.getId()); j.addProperty("m", mask); Net.ui(r.p, "cut", j); });
        }
        /** Changes what an item display shows (a shield heating, say). */
        Run reitem(String id, Item item, boolean glow) {
            return then(r -> { if (r.actors.get(id) instanceof DisplayEntity.ItemDisplayEntity d) {
                d.setItemStack(new ItemStack(item));
                if (glow) d.setBrightness(new net.minecraft.entity.decoration.Brightness(15, 15));
            } });
        }

        // ---------------------------------------------------------------- block displays and the net

        DisplayEntity.BlockDisplayEntity blockDisplay(BlockState s, double x, double y, double z) {
            DisplayEntity.BlockDisplayEntity d = EntityType.BLOCK_DISPLAY.create(w);
            if (d == null) return null;
            d.setBlockState(s);
            d.setTeleportDuration(2);
            d.refreshPositionAndAngles(o.getX() + x, o.getY() + y, o.getZ() + z, 0, 0);
            LIVE.add(d.getUuid());
            w.spawnEntity(d);
            extras.add(d);
            return d;
        }
        /** A display's block stretched from a to b (relative to the display) as a rod k thick. */
        static net.minecraft.util.math.AffineTransformation rod(Vector3f a, Vector3f b, float k) {
            Vector3f dv = new Vector3f(b).sub(a);
            float len = dv.length();
            if (len < 1e-4f) { dv.set(0, 1, 0); len = 1e-4f; }
            org.joml.Quaternionf q = new org.joml.Quaternionf().rotationTo(0, 1, 0, dv.x / len, dv.y / len, dv.z / len);
            Vector3f off = q.transform(new Vector3f(-0.5f * k, 0, -0.5f * k));
            return new net.minecraft.util.math.AffineTransformation(new Vector3f(a).add(off), q, new Vector3f(k, len, k), null);
        }
        static void reshape(DisplayEntity d, net.minecraft.util.math.AffineTransformation tr, int ticks) {
            d.setTransformation(tr);
            d.setInterpolationDuration(ticks);
            d.setStartInterpolation(0);
        }

        /** A net of chain: N x N knots `gap` apart, with tethers down to anchor points on the ground. */
        final List<DisplayEntity.BlockDisplayEntity> netRods = new ArrayList<>();
        final List<int[]> netEdges = new ArrayList<>();
        final List<DisplayEntity.BlockDisplayEntity> tethers = new ArrayList<>();
        final List<Vec3d> anchors = new ArrayList<>();
        int netN = 9; double netGap = 2.6;
        Vec3d netAt = Vec3d.ZERO;
        double netSpread = 0.06, netDrape = 0, netLift = 0;

        Vector3f knot(int i, int j) {
            double h = (netN - 1) / 2.0;
            double u = (i - h) * netGap * netSpread, v = (j - h) * netGap * netSpread;
            double rr = (u * u + v * v) / Math.pow(h * netGap, 2);
            double y = -netDrape * Math.min(1.4, rr) + netLift * (1 - Math.min(1, rr));
            return new Vector3f((float) u, (float) y, (float) v);
        }
        /** Knots on the rim where the tethers tie on, one per anchor. */
        Vector3f rimKnot(int k) {
            double a = k * Math.PI * 2 / Math.max(1, anchors.size());
            int h = (netN - 1) / 2;
            int i = (int) Math.round(h + Math.sin(a) * h), j = (int) Math.round(h - Math.cos(a) * h);
            return knot(i, j);
        }
        Run netSpawn(double x, double y, double z, List<Vec3d> anchorPts) {
            return then(r -> {
                r.netAt = new Vec3d(x, y, z);
                r.anchors.clear(); r.anchors.addAll(anchorPts);
                BlockState chain = Blocks.CHAIN.getDefaultState();
                for (int i = 0; i < r.netN; i++) for (int j = 0; j < r.netN; j++) {
                    if (i + 1 < r.netN) r.netEdges.add(new int[]{i, j, i + 1, j});
                    if (j + 1 < r.netN) r.netEdges.add(new int[]{i, j, i, j + 1});
                }
                for (int[] e : r.netEdges) {
                    var d = r.blockDisplay(chain, x, y, z);
                    if (d != null) { reshape(d, rod(r.knot(e[0], e[1]), r.knot(e[2], e[3]), 1.5f), 0); r.netRods.add(d); }
                }
                for (Vec3d an : r.anchors) {
                    var d = r.blockDisplay(chain, an.x, an.y, an.z);
                    if (d != null) r.tethers.add(d);
                }
                r.netShapeNow(0);
            });
        }
        void netShapeNow(int ticks) {
            for (int k = 0; k < netRods.size(); k++) { int[] e = netEdges.get(k); reshape(netRods.get(k), rod(knot(e[0], e[1]), knot(e[2], e[3]), 1.5f), ticks); }
            for (int k = 0; k < tethers.size(); k++) {
                Vec3d an = anchors.get(k);
                Vector3f rim = rimKnot(k).add((float) (netAt.x - an.x), (float) (netAt.y - an.y), (float) (netAt.z - an.z));
                reshape(tethers.get(k), rod(new Vector3f(0, 1.2f, 0), rim, 1.2f), ticks);
            }
        }
        void netMoveNow(double x, double y, double z, int ticks) {
            netAt = new Vec3d(x, y, z);
            for (var d : netRods) { d.setTeleportDuration(Math.min(59, Math.max(1, ticks))); d.refreshPositionAndAngles(o.getX() + x, o.getY() + y, o.getZ() + z, 0, 0); }
            netShapeNow(ticks);
        }
        /** Moves the net to (x, y, z) and reshapes it (spread 0..1 open, drape: how far the rim sags) over the given ticks. */
        Run net(double x, double y, double z, double spread, double drape, int ticks) {
            return then(r -> { r.netSpread = spread; r.netDrape = drape; r.netMoveNow(x, y, z, ticks); });
        }
        /** Moves the tethers' ground ends (staked down round the catch). */
        Run stake(List<Vec3d> pts, int ticks) {
            return then(r -> {
                for (int k = 0; k < r.tethers.size() && k < pts.size(); k++) {
                    Vec3d an = pts.get(k); r.anchors.set(k, an);
                    var d = r.tethers.get(k); d.setTeleportDuration(Math.min(59, ticks));
                    d.refreshPositionAndAngles(r.o.getX() + an.x, r.o.getY() + an.y, r.o.getZ() + an.z, 0, 0);
                }
                r.netShapeNow(ticks);
            });
        }
    }

    /** Builds the character's hidden pocket under the current stage. */
    static void pocket(Run r) {
        Stage s = new Stage(r.w, r.o);
        s.fill(-1, -11, -1, 1, -6, 1, Blocks.BARRIER.getDefaultState());
        s.fill(0, -10, 0, 0, -8, 0, Blocks.AIR.getDefaultState());
        s.set(0, -11, 0, Blocks.BARRIER.getDefaultState());
    }

    record Tween(Entity e, Vec3d from, Vec3d to, int start, int ticks, double arc, boolean turn, boolean dragon, boolean walk) {
        Tween(Entity e, Vec3d from, Vec3d to, int start, int ticks, double arc, boolean turn, boolean dragon) { this(e, from, to, start, ticks, arc, turn, dragon, false); }
        boolean step(Run r) {
            if (e.isRemoved()) return true;
            float k = Math.min(1f, (r.t - start) / (float) Math.max(1, ticks));
            double x = MathHelper.lerp(k, from.x, to.x), y = MathHelper.lerp(k, from.y, to.y) + arc * 4 * k * (1 - k), z = MathHelper.lerp(k, from.z, to.z);
            if (walk) y = r.groundAt(x, e.getY(), z, 1);
            float yaw = e.getYaw();
            if (turn && (to.x != from.x || to.z != from.z)) {
                yaw = (float) Math.toDegrees(Math.atan2(-(to.x - from.x), to.z - from.z));
                if (dragon) yaw += 180;
            }
            if (e.hasVehicle()) return true;
            e.refreshPositionAndAngles(x, y, z, yaw, e.getPitch());
            e.setHeadYaw(dragon ? yaw : yaw); e.setBodyYaw(yaw);
            return k >= 1f;
        }
    }

    static final class Effect {
        final int until; final Entity tied; final Consumer<Run> fn;
        Effect(int until, Entity tied, Consumer<Run> fn) { this.until = until; this.tied = tied; this.fn = fn; }
        boolean entityGone() { return tied != null && tied.isRemoved(); }
    }

    // ------------------------------------------------------------------ set building

    static final class Stage {
        final ServerWorld w; final BlockPos o; final BlockPos.Mutable m = new BlockPos.Mutable();
        Stage(ServerWorld w, BlockPos o) { this.w = w; this.o = o; }
        void set(int x, int y, int z, BlockState s) { w.setBlockState(m.set(o.getX() + x, o.getY() + y, o.getZ() + z), s, 2 | 16); }
        void fill(int x1, int y1, int z1, int x2, int y2, int z2, BlockState s) {
            for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++) for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++)
                for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++) set(x, y, z, s);
        }
        /**
         * Levels the hills into a yard 2r+1 across with its floor at y = -1 (anything left standing up to h, or 40,
         * is cleared away), then blends the ground back into the natural hills over the next 18 blocks so the set sits
         * in the country instead of on a cut-out shelf.
         */
        void ground(int r, int h, BlockState floor) { ground(r, h, floor, 18); }
        void ground(int r, int h, BlockState floor, int blend) {
            BlockState air = Blocks.AIR.getDefaultState(), dirt = Blocks.DIRT.getDefaultState(), stone = Blocks.STONE.getDefaultState(),
                    grass = Blocks.GRASS_BLOCK.getDefaultState();
            BlockState[] tufts = {B(Blocks.SHORT_GRASS), B(Blocks.SHORT_GRASS), B(Blocks.SHORT_GRASS), B(Blocks.FERN), B(Blocks.DANDELION), B(Blocks.POPPY), B(Blocks.OXEYE_DAISY), B(Blocks.CORNFLOWER)};
            Random rr = new Random(o.asLong());
            int R = r + blend, top = Math.max(h, 40);
            for (int x = -R; x <= R; x++) for (int z = -R; z <= R; z++) {
                int d = Math.max(Math.abs(x), Math.abs(z));
                int nat = dev.saintsandsins.world.OpeningChunkGenerator.surface(o.getX() + x, o.getZ() + z) - o.getY();
                if (d <= r) {
                    for (int y = 0; y <= Math.max(top, nat + 14); y++) set(x, y, z, air);
                    set(x, -1, z, floor);
                    for (int y = Math.min(nat, -4); y <= -2; y++) set(x, y, z, y < -4 ? stone : dirt);
                } else {
                    double k = (d - r) / (double) blend;
                    k = k * k * (3 - 2 * k);
                    int target = (int) Math.round(MathHelper.lerp(k, -1, nat));
                    for (int y = Math.min(target, nat) - 3; y < target; y++) set(x, y, z, y < target - 3 ? stone : dirt);
                    set(x, target, z, grass);
                    int clear = Math.max(nat, target) + (d <= r + 4 ? top : 14);
                    for (int y = target + 1; y <= clear; y++) set(x, y, z, air);
                    if (rr.nextInt(4) == 0) set(x, target + 1, z, tufts[rr.nextInt(tufts.length)]);
                }
            }
        }
        /** Tufts of grass and flowers scattered over a grassy yard. */
        void meadow(int r, int n, long seed) {
            BlockState[] tufts = {B(Blocks.SHORT_GRASS), B(Blocks.SHORT_GRASS), B(Blocks.SHORT_GRASS), B(Blocks.FERN), B(Blocks.DANDELION), B(Blocks.POPPY), B(Blocks.OXEYE_DAISY), B(Blocks.AZURE_BLUET)};
            Random rr = new Random(seed);
            for (int i = 0; i < n; i++) {
                int x = rr.nextInt(2 * r + 1) - r, z = rr.nextInt(2 * r + 1) - r;
                BlockPos q = new BlockPos(o.getX() + x, o.getY() - 1, o.getZ() + z);
                if (w.getBlockState(q).isOf(Blocks.GRASS_BLOCK) && w.getBlockState(q.up()).isAir()) set(x, 0, z, tufts[rr.nextInt(tufts.length)]);
            }
        }
        /** The y (relative) of the highest solid ground block at a column, ignoring plants and leaves. */
        int top(int x, int z) {
            for (int y = 40; y > -30; y--) {
                BlockState s = w.getBlockState(m.set(o.getX() + x, o.getY() + y, o.getZ() + z));
                if (s.isOf(Blocks.GRASS_BLOCK) || s.isOf(Blocks.DIRT) || s.isOf(Blocks.STONE) || s.isOf(Blocks.COARSE_DIRT)) return y;
            }
            return -1;
        }
        /** The natural ground height (relative) at a column outside the levelled yard. */
        int natural(int x, int z) { return dev.saintsandsins.world.OpeningChunkGenerator.surface(o.getX() + x, o.getZ() + z) - o.getY(); }
        /** Hollow walls (no roof) from (x1, z1) to (x2, z2), h high. */
        void walls(int x1, int z1, int x2, int z2, int y0, int h, BlockState s) {
            for (int y = y0; y < y0 + h; y++) {
                for (int x = x1; x <= x2; x++) { set(x, y, z1, s); set(x, y, z2, s); }
                for (int z = z1; z <= z2; z++) { set(x1, y, z, s); set(x2, y, z, s); }
            }
        }
        /** A room: walls, a floor and a flat roof. */
        void room(int x1, int z1, int x2, int z2, int h, BlockState wall, BlockState floor, BlockState roof) {
            fill(x1, 0, z1, x2, h, z2, Blocks.AIR.getDefaultState());
            fill(x1, -1, z1, x2, -1, z2, floor);
            walls(x1, z1, x2, z2, 0, h, wall);
            fill(x1, h, z1, x2, h, z2, roof);
        }
        /** An onion dome on a round tower, the way the old eastern kingdoms built them. */
        void onion(int cx, int cz, int towerH, int r, BlockState tower, BlockState dome) {
            for (int y = 0; y < towerH; y++) disc(cx, y, cz, r, tower);
            double[] prof = {1.0, 1.25, 1.35, 1.3, 1.15, 0.9, 0.6, 0.35, 0.15};
            for (int i = 0; i < prof.length; i++) disc(cx, towerH + i, cz, r * prof[i], dome);
            set(cx, towerH + prof.length, cz, Blocks.GOLD_BLOCK.getDefaultState());
            set(cx, towerH + prof.length + 1, cz, Blocks.END_ROD.getDefaultState());
        }
        void disc(int cx, int y, int cz, double r, BlockState s) {
            int ri = (int) Math.ceil(r);
            for (int dx = -ri; dx <= ri; dx++) for (int dz = -ri; dz <= ri; dz++) if (dx * dx + dz * dz <= r * r + 0.5) set(cx + dx, y, cz + dz, s);
        }
        /** A wooden cross of fence posts. */
        void cross(int x, int z) {
            BlockState f = Blocks.DARK_OAK_FENCE.getDefaultState();
            for (int y = 0; y < 4; y++) set(x, y, z, f);
            set(x - 1, 2, z, f); set(x + 1, 2, z, f);
            for (int dx = -1; dx <= 1; dx++) for (int y = 0; y < 4; y++) {
                BlockPos q = new BlockPos(o.getX() + x + dx, o.getY() + y, o.getZ() + z);
                BlockState st = w.getBlockState(q);
                if (st.isOf(Blocks.DARK_OAK_FENCE)) w.setBlockState(q, net.minecraft.block.Block.postProcessState(st, w, q), 2);
            }
        }
    }

    static BlockState B(net.minecraft.block.Block b) { return b.getDefaultState(); }
    static DustParticleEffect dust(int rgb, float size) {
        return new DustParticleEffect(new Vector3f((rgb >> 16 & 0xFF) / 255f, (rgb >> 8 & 0xFF) / 255f, (rgb & 0xFF) / 255f), size);
    }
    static Item item(String id) { return Registries.ITEM.get(Identifier.of(id)); }
}
