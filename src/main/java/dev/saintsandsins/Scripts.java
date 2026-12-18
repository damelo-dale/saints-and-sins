package dev.saintsandsins;

import dev.saintsandsins.Prologue.Run;
import dev.saintsandsins.Prologue.Stage;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.decoration.DisplayEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.sound.SoundEvents;
import net.minecraft.state.property.Properties;
import net.minecraft.util.math.AffineTransformation;
import net.minecraft.util.math.Vec3d;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

import static dev.saintsandsins.Prologue.B;
import static dev.saintsandsins.Prologue.dust;

/**
 * The five faction prologues. Coordinates are relative to the current stage's origin, with the ground at y = 0.
 * Yaw: 0 faces south (+z), 90 west (-x), 180 north (-z), -90 east (+x).
 * Every beat a line or a caption speaks of is played out in front of the camera.
 */
final class Scripts {
    private Scripts() {}

    /** An actor skin painted from looks: race, tone, face, eyes, hair, hair colour, beard, shirt, trousers, slim, outfit. */
    static String L(String race, int tone, int face, int eyes, int hair, int hairC, int beard, int shirt, int trousers, int slim, int outfit) {
        return "looks:" + race + ":" + tone + "," + face + "," + eyes + "," + hair + "," + hairC + "," + beard + "," + shirt + "," + trousers + "," + slim + "," + outfit;
    }

    // cloth: 0 undyed 1 brown 2 grey 3 black 4 red 5 blue 6 green 7 ochre 8 purple 9 white
    // hair: 0 bald 1 cropped 2 shoulder 3 long 4 braided 5 tonsure 6 hood; outfit: 0 tunic 1 robe 2 jerkin 3 tabard

    // ------------------------------------------------------------------ timing and paths

    /** Runs fn once, delay ticks after this step (in the background). */
    static void at(Run r, int delay, Consumer<Run> fn) {
        r.then(x -> later(x, delay, fn));
    }
    static void later(Run x, int delay, Consumer<Run> fn) {
        int when = x.t + Math.max(1, delay);
        x.effects.add(new Prologue.Effect(when + 1, null, y -> { if (y.t == when) fn.accept(y); }));
    }
    /** Walks an actor through waypoints at a pace in blocks per tick, starting now; returns the ticks it takes. */
    static int routeNow(Run x, String id, double speed, double[]... pts) {
        Entity e = x.actors.get(id);
        if (e == null) return 0;
        Vec3d p = x.pos(id);
        double px = p.x, pz = p.z;
        int delay = 0;
        for (double[] q : pts) {
            int ticks = Math.max(1, (int) Math.round(Math.hypot(q[0] - px, q[1] - pz) / speed));
            double qx = q[0], qz = q[1];
            if (delay == 0) x.goNow(id, qx, 0, qz, ticks, 0, true, true);
            else later(x, delay, y -> y.goNow(id, qx, 0, qz, ticks, 0, true, true));
            delay += ticks;
            px = qx; pz = qz;
        }
        return delay;
    }
    /**
     * A melee between two sides, run in the background. Each fighter seeks the nearest foe, comes at him from an angle of
     * his own (so men spread round the enemy instead of queueing in pairs), then swings, parries, sidesteps or shoves.
     * Only the mortal die, after their hits run out. When routed, side b turns and runs for the given points while side
     * a gives chase. Fighters in busy are left alone for a scripted moment.
     */
    static final class Brawl {
        final List<String> a, b;
        final Set<String> mortal = new HashSet<>(), busy = new HashSet<>();
        final Map<String, Integer> hp = new HashMap<>(), next = new HashMap<>();
        final Map<String, Double> angle = new HashMap<>();
        boolean on = true, routed;
        double[][] flee = {{-24, 14}, {24, 14}};
        double[] box;   // a box nobody walks through: {bx, bz} round the origin
        Brawl(List<String> a, List<String> b) { this.a = a; this.b = b; }

        boolean alive(Run x, String id) { Entity e = x.actors.get(id); return e != null && e.getPose() != EntityPose.SLEEPING; }
        int left(Run x, List<String> side) { int n = 0; for (String id : side) if (alive(x, id)) n++; return n; }

        void start(Run x, int ticks) {
            for (String id : b) hp.putIfAbsent(id, 3 + x.rng.nextInt(3));
            for (String id : a) hp.putIfAbsent(id, 3);
            x.effects.add(new Prologue.Effect(x.t + ticks, null, this::tick));
        }

        void tick(Run x) {
            if (!on) return;
            for (int s = 0; s < 2; s++) {
                List<String> mine = s == 0 ? a : b, foes = s == 0 ? b : a;
                for (String id : mine) {
                    if (busy.contains(id) || !alive(x, id) || x.t < next.getOrDefault(id, 0)) continue;
                    Entity me = x.actors.get(id), mover = me.getVehicle() != null ? me.getVehicle() : me;   // a rider moves by his horse
                    if (x.tweens.stream().anyMatch(tw -> tw.e() == mover)) continue;
                    String foe = null; double best = 1e9;
                    for (String f : foes) {
                        if (!alive(x, f) || busy.contains(f)) continue;
                        double d = me.squaredDistanceTo(x.actors.get(f));
                        if (d < best) { best = d; foe = f; }
                    }
                    if (foe == null) continue;
                    Vec3d p = x.pos(id), q = x.pos(foe);
                    double dist = Math.sqrt(best);
                    if (routed && s == 1) {   // run for it
                        double[] to = flee[p.x < 0 ? 0 : 1];
                        double dx = to[0] - p.x, dz = to[1] - p.z, h = Math.max(0.01, Math.hypot(dx, dz)), step = Math.min(4, h);
                        if (h < 1) { next.put(id, x.t + 40); continue; }
                        x.goNow(id, p.x + dx / h * step, 0, p.z + dz / h * step, (int) Math.ceil(step / 0.2), 0, true, true);
                        next.put(id, x.t + 2);
                        continue;
                    }
                    double reach = routed ? 1.6 : 2.0;
                    if (dist > reach) {   // close in, from this man's own side
                        double ang = angle.computeIfAbsent(id, k -> (x.rng.nextDouble() - 0.5) * 1.6);
                        double bx = p.x - q.x, bz = p.z - q.z, h = Math.max(0.01, Math.hypot(bx, bz));
                        double ca = Math.cos(ang), sa = Math.sin(ang);
                        double ux = (bx * ca - bz * sa) / h, uz = (bx * sa + bz * ca) / h;
                        double tx = q.x + ux * 1.5, tz = q.z + uz * 1.5;
                        double mx = tx - p.x, mz = tz - p.z, m = Math.max(0.01, Math.hypot(mx, mz)), step = Math.min(3, m);
                        tx = p.x + mx / m * step; tz = p.z + mz / m * step;
                        if (box != null && Math.abs(tx) <= box[0] && Math.abs(tz) <= box[1]) tx = tx < 0 ? -box[0] - 1 : box[0] + 1;
                        double speed = routed && s == 0 ? 0.27 : 0.22;
                        x.goNow(id, tx, 0, tz, Math.max(3, (int) Math.ceil(step / speed)), 0, true, true);
                        next.put(id, x.t + 2);
                        continue;
                    }
                    Entity fe = x.actors.get(foe);
                    x.faceNow(me, fe);
                    int roll = x.rng.nextInt(100);
                    double sx = q.x, sy = q.y + 1.2, sz = q.z;
                    boolean wheel = s == 1;   // the outnumbered side never stands still: it gives ground, sidesteps and comes again
                    int blow = wheel ? 38 : 55, sideStep = wheel ? 62 : 75, back = wheel ? 80 : 75, shove = wheel ? 90 : 88;
                    if (roll < blow) {   // a blow
                        if (me instanceof net.minecraft.entity.mob.MobEntity mm) mm.swingHand(net.minecraft.util.Hand.MAIN_HAND);
                        if (x.rng.nextInt(routed ? 2 : 3) == 0) {
                            x.hurtNow(fe);
                            x.snd(SoundEvents.ENTITY_PLAYER_ATTACK_STRONG, sx, sy, sz, 1.2f, 0.85f + x.rng.nextFloat() * 0.3f);
                            if (mortal.contains(foe)) {
                                int h = hp.getOrDefault(foe, 3) - 1;
                                hp.put(foe, h);
                                if (h <= 0) x.killNow(foe, id);
                            }
                        } else {
                            x.snd(SoundEvents.ITEM_SHIELD_BLOCK, sx, sy, sz, 1f, 0.75f + x.rng.nextFloat() * 0.5f);
                            x.fx(ParticleTypes.CRIT, sx, sy, sz, 4, 0.2, 0.2, 0.2, 0.2);
                        }
                        next.put(id, x.t + 9 + x.rng.nextInt(10));
                    } else if (roll < sideStep) {   // a step to the side, circling
                        double bx = p.x - q.x, bz = p.z - q.z, h = Math.max(0.01, Math.hypot(bx, bz)), side = x.rng.nextBoolean() ? 1 : -1, w = wheel ? 1.5 : 0.9;
                        x.goNow(id, p.x - bz / h * w * side, 0, p.z + bx / h * w * side, wheel ? 8 : 6, 0, false, true);
                        next.put(id, x.t + 7);
                    } else if (roll < back) {   // giving ground: a step or two back, then in again
                        double bx = p.x - q.x, bz = p.z - q.z, h = Math.max(0.01, Math.hypot(bx, bz)), d = 1.2 + x.rng.nextDouble();
                        double tx = p.x + bx / h * d, tz = p.z + bz / h * d;
                        if (box == null || Math.abs(tx) > box[0] || Math.abs(tz) > box[1]) x.goNow(id, tx, 0, tz, 9, 0, false, true);
                        next.put(id, x.t + 10);
                    } else if (roll < shove) {   // a shove with the shield: the other man staggers back
                        if (me instanceof net.minecraft.entity.mob.MobEntity mm) mm.swingHand(net.minecraft.util.Hand.OFF_HAND);
                        if (x.tweens.stream().noneMatch(tw -> tw.e() == fe)) {
                            double bx = q.x - p.x, bz = q.z - p.z, h = Math.max(0.01, Math.hypot(bx, bz));
                            x.goNow(foe, q.x + bx / h * 1.1, 0, q.z + bz / h * 1.1, 5, 0.15, false, true);
                        }
                        x.snd(SoundEvents.ENTITY_PLAYER_ATTACK_KNOCKBACK, sx, sy, sz, 1f, 0.8f);
                        next.put(id, x.t + 10);
                    } else next.put(id, x.t + (wheel ? 3 + x.rng.nextInt(4) : 6 + x.rng.nextInt(8)));   // catching breath, sizing him up
                }
            }
        }
        /** Strikes down whoever on side b is still standing, each by the nearest man of side a. */
        void finish(Run x) {
            on = false;
            for (String f : b) {
                if (!alive(x, f)) continue;
                String by = null; double best = 1e9;
                for (String s : a) if (alive(x, s) && x.actors.get(s).squaredDistanceTo(x.actors.get(f)) < best) { best = x.actors.get(s).squaredDistanceTo(x.actors.get(f)); by = s; }
                x.killNow(f, best < 9 ? by : null);
            }
        }
    }

    /** Arrows loosed in a high arc from each archer to fall about (tx, tz), spread over a few blocks. */
    static void arrowsAt(Run x, List<String> archers, double tx, double tz, double spread, int perArcher) {
        for (String id : archers) {
            Entity e = x.actors.get(id);
            if (e == null) continue;
            if (e instanceof net.minecraft.entity.mob.MobEntity m) m.swingHand(net.minecraft.util.Hand.MAIN_HAND);
            for (int k = 0; k < perArcher; k++) {
                double ax = e.getX(), ay = e.getY() + 1.5, az = e.getZ();
                double gx = x.o.getX() + tx + (x.rng.nextDouble() - 0.5) * spread, gz = x.o.getZ() + tz + (x.rng.nextDouble() - 0.5) * spread, gy = x.o.getY();
                int T = 34 + x.rng.nextInt(6);
                double drag = (1 - Math.pow(0.99, T)) / 0.01;   // distance covered per unit of starting speed, with air drag
                double vx = (gx - ax) / drag, vz = (gz - az) / drag, vy = (gy - ay + 0.05 * T * T / 2 * 0.85) / drag;
                var ar = new net.minecraft.entity.projectile.ArrowEntity(x.w, ax, ay, az, new net.minecraft.item.ItemStack(Items.ARROW), null);
                ar.setVelocity(vx, vy, vz);
                ar.pickupType = net.minecraft.entity.projectile.PersistentProjectileEntity.PickupPermission.DISALLOWED;
                Prologue.LIVE.add(ar.getUuid());
                x.w.spawnEntity(ar);
                x.extras.add(ar);
            }
            Vec3d p = x.pos(id);
            x.snd(SoundEvents.ENTITY_ARROW_SHOOT, p.x, p.y + 1.5, p.z, 1.5f, 0.8f + x.rng.nextFloat() * 0.3f);
        }
    }

    /** A path from here to (tx, tz) that goes round a box (|x| <= bx, |z| <= bz) instead of through it. */
    static double[][] around(Vec3d from, double tx, double tz, double bx, double bz) {
        boolean hits = false;
        for (int i = 0; i <= 24; i++) {
            double k = i / 24.0, x = from.x + (tx - from.x) * k, z = from.z + (tz - from.z) * k;
            if (Math.abs(x) <= bx && Math.abs(z) <= bz) { hits = true; break; }
        }
        if (!hits) return new double[][]{{tx, tz}};
        double wx = (from.x + tx) / 2 >= 0 ? bx + 2 : -bx - 2;
        double z1 = from.z < tz ? -bz - 2 : bz + 2;
        return new double[][]{{wx, z1}, {wx, -z1}, {tx, tz}};
    }
    static void routeAround(Run r, String id, double speed, double tx, double tz, double bx, double bz) {
        r.then(x -> routeNow(x, id, speed, around(x.pos(id), tx, tz, bx, bz)));
    }

    /** An item display turned and sized freely (a spear driven in, a head on the grass). */
    static Run prop(Run r, String id, Item item, double x, double y, double z, Quaternionf rot, float scale, boolean glow) {
        return r.then(q -> {
            DisplayEntity.ItemDisplayEntity d = net.minecraft.entity.EntityType.ITEM_DISPLAY.create(q.w);
            if (d == null) return;
            d.setItemStack(new ItemStack(item));
            d.setTransformationMode(net.minecraft.client.render.model.json.ModelTransformationMode.FIXED);
            d.setTransformation(new AffineTransformation(new Vector3f(), rot, new Vector3f(scale, scale, scale), null));
            d.setTeleportDuration(3);
            if (glow) d.setBrightness(new net.minecraft.entity.decoration.Brightness(15, 15));
            d.refreshPositionAndAngles(q.o.getX() + x, q.o.getY() + y, q.o.getZ() + z, 0, 0);
            Prologue.LIVE.add(d.getUuid());
            q.w.spawnEntity(d);
            Entity old = q.actors.put(id, d);
            if (old != null) { Prologue.LIVE.remove(old.getUuid()); old.discard(); }
        });
    }
    static Quaternionf yawQ(float deg) { return new Quaternionf().rotationY((float) Math.toRadians(-deg)); }

    // ================================================================== Aquillar and Ashen: the siege of Eastwatch

    static void siege(Run r) {
        boolean ashen = r.faction == Faction.ASHEN;
        r.fade(1, 0).stage(0, 0).build(Scripts::castle).mood(11300, 0.62f, 0x14FF8A3A, 0.35f, 0);
        r.you(14.5, 0, 0.5, 90);
        r.actor("sergeant", "Sergeant Brannoc", L("roman", 2, 1, 0, 1, 1, 2, 5, 2, 0, 3), 4.5, 0, 6.5, 90)
                .gear("sergeant", Items.IRON_SWORD, null, Items.IRON_HELMET, null, Items.CHAINMAIL_LEGGINGS, Items.IRON_BOOTS, -1);
        r.actor("guard1", "Guard", L("saxon", 1, 0, 3, 1, 4, 0, 5, 2, 0, 3), 16.5, 10, -8.5, -90).gear("guard1", Items.CROSSBOW, null, Items.IRON_HELMET, null, null, null, -1);
        r.actor("guard2", "Guard", L("briton", 2, 1, 2, 1, 2, 1, 5, 2, 0, 3), 16.5, 10, 9.5, -90).gear("guard2", Items.CROSSBOW, null, Items.IRON_HELMET, null, null, null, -1);
        r.actor("woman", "Townswoman", L("saxon", 0, 2, 3, 3, 4, 0, 7, 1, 1, 1), -4.5, 0, -6.5, -90);
        r.actor("cooper", "Cooper Wat", L("abraham", 2, 3, 0, 1, 1, 3, 1, 1, 0, 2), 12.5, 0, 3.5, 135);
        r.actor("boy", "Boy", L("saxon", 1, 2, 3, 1, 5, 0, 0, 1, 0, 0), -10.5, 0, 2.5, -90).scale("boy", 0.6);
        // the Wheel's crew on the ridge
        for (int k = 0; k < 3; k++)
            r.actor("crew" + k, "Wheel engineer", L("roman", k % 3, 1, 0, 1, 0, 1, 6, 3, 0, 1), 41.5 + k, 0, -3.5 + k * 3, 90)
                    .gear("crew" + k, null, null, Items.CHAINMAIL_HELMET, null, Items.LEATHER_LEGGINGS, Items.LEATHER_BOOTS, 0x2E5A30);
        r.then(Scripts::engineArm);
        prop(r, "bomb0", ModContent.SIEGE_BOMB, 43, 5.5, 0.5, new Quaternionf(), 1.2f, false);
        r.card("Eastwatch, the toll fort on the Wilkes road", 100);
        r.cam(-30, 24, 34, 0, 3, 0, 0).fade(0, 50);
        r.cam(-14, 14, 22, 4, 3, 0, 160);
        // the Wheel's engine pounds the walls from the ridge to the east: stones fall short and burst in the ditch
        r.every(900, x -> {
            if (x.t % 37 != 0 || x.t % 2 != 0) return;
            double bx = 21 + x.rng.nextDouble() * 5, bz = x.rng.nextDouble() * 34 - 17;
            x.fx(ParticleTypes.EXPLOSION, bx, 1, bz, 3, 1, 1, 1, 0);
            x.fx(ParticleTypes.LARGE_SMOKE, bx, 2, bz, 12, 1.5, 2, 1.5, 0.02);
            x.snd(SoundEvents.ENTITY_GENERIC_EXPLODE, bx, 1, bz, 2.5f, 0.6f);
        });
        r.every(1400, x -> { if (x.t % 4 == 0) { x.fx(ParticleTypes.CAMPFIRE_COSY_SMOKE, -11, 6, 4, 1, 0.5, 0.2, 0.5, 0.01); x.fx(ParticleTypes.FLAME, -11, 5.2, 4, 2, 1.5, 0.2, 1.5, 0.01); } });
        r.waitT(60);
        r.move("woman", 6.5, 0, -2.5, 70).move("boy", -2.5, 0, 6.5, 80);
        r.faceTo("woman", 40, 0);
        r.say("Sergeant Brannoc", "Buckets to the stables! And keep that gate barred, or I'll bar it with you!");
        r.move("sergeant", 0.5, 0, 12.5, 70);
        // the townswoman stops dead and points over the east wall, up at the ridge
        r.cam(10.5, 2.0, -5.5, 6.5, 1.7, -2.5, 40).waitT(20).swing("woman").waitT(10).swing("woman");
        r.say("Townswoman", "They've dragged an engine up onto the ridge! Saints help us, they mean to bring the whole wall down!");
        r.cam(30, 7, -14, 37, 5, 0, 50).waitT(30).use("woman", false);
        r.cam(9, 2.4, 5, 14.5, 1.6, 0.5, 50);
        r.faceTo("cooper", 14.5, 0.5);
        r.say("Cooper Wat", "Don't stand there gawking, neighbour. Help me get these kegs away from the wall before something lands on them.");
        r.faceTo("you", 12.5, 3.5).move("you", 15.5, 0, -0.5, 30);
        // the engine looses: the arm swings over, the bomb flies, the wall comes down
        r.cam(31, 6, 10, 37, 6, 0, 0);
        r.sound(SoundEvents.ENTITY_TNT_PRIMED, 38, 6, 0, 2f, 0.7f).waitT(16);
        r.then(x -> armSwing(x, true)).sound(SoundEvents.ENTITY_PLAYER_ATTACK_SWEEP, 37, 9, 0, 3f, 0.5f);
        r.remove("bomb0");
        prop(r, "bomb", ModContent.SIEGE_BOMB, 33, 17, 0.5, new Quaternionf(), 1.4f, true);
        r.move("bomb", 17.5, 7, 0.5, 34, 6, false);
        r.every(34, x -> { Vec3d b = x.pos("bomb"); x.fx(ParticleTypes.FLAME, b.x, b.y + 0.4, b.z, 2, 0.05, 0.05, 0.05, 0.01); x.fx(ParticleTypes.SMOKE, b.x, b.y + 0.4, b.z, 2, 0.1, 0.1, 0.1, 0.01); });
        r.cam(26, 11, 9, 28, 11, 0.5, 12).waitT(12);
        r.say("Guard", "INCOMING! Off the wall, off the—", 22);
        r.cam(5, 3, 7, 17.5, 5, 0.5, 10).waitT(4);
        r.remove("bomb");
        r.boom(17.5, 6, 0.5, 4f).boom(16.5, 3, -1.5, 3f).shake(1.2f, 40);
        r.kill("guard1", null).kill("guard2", null);
        r.build(Scripts::breach);
        // the wall bursts inward: blocks of it fly over the yard and tumble down
        Item[] rubble = {Items.STONE_BRICKS, Items.COBBLESTONE, Items.CRACKED_STONE_BRICKS, Items.STONE_BRICKS, Items.MOSSY_COBBLESTONE, Items.COBBLESTONE, Items.STONE_BRICKS};
        double[][] lands = {{13.5, 0.3, -1.5}, {12.0, 0.3, 2.5}, {10.5, 0.3, -3.5}, {14.0, 0.3, 3.5}, {9.0, 0.3, 0.5}, {11.5, 0.3, -0.5}, {15.0, 0.3, -3.0}};
        for (int i = 0; i < rubble.length; i++) {
            prop(r, "rub" + i, rubble[i], 17.5, 4 + (i % 3), -1.5 + i * 0.6, new Quaternionf().rotationXYZ(i * 0.9f, i * 1.3f, i * 0.4f), 1.1f, false);
            r.move("rub" + i, lands[i][0], lands[i][1], lands[i][2], 14 + i * 2, 3 + i % 3, false);
        }
        // the two guards are thrown off the top of the wall
        r.fly("guard1", 18.5, 4, -9.5, 8).fly("guard2", 18.5, 4, 10.5, 8);
        r.waitT(8);
        r.fly("guard1", 19.5, 0.1, -10.5, 8).fly("guard2", 19.5, 0.1, 11.5, 8);
        // you and the cooper are thrown down; the wall comes down across your legs
        r.pose("you", EntityPose.SLEEPING).fly("you", 14.5, 0.1, 0.5, 6).face("you", 90);
        r.pose("cooper", EntityPose.SLEEPING).fly("cooper", 11.5, 0.1, 4.5, 6);
        r.every(200, x -> x.fx(ParticleTypes.CLOUD, 15.5, 1.5, 0.5, 6, 2.5, 1.5, 2.5, 0.03));
        r.every(200, x -> { if (x.t % 3 == 0) x.fx(new net.minecraft.particle.BlockStateParticleEffect(ParticleTypes.FALLING_DUST, Blocks.STONE.getDefaultState()), 16.5, 7, 0.5, 4, 1.5, 0.5, 2.5, 0); });
        r.waitT(30);
        r.then(Scripts::pinStones).sound(SoundEvents.BLOCK_STONE_BREAK, 15.5, 0.5, 0.5, 2f, 0.6f);
        r.cam(5, 3, 7, 17.5, 4, 0.5, 0).cam(9, 2.2, 4.5, 15.5, 0.5, 0.5, 60).waitT(60);
        // down on the ground: the stones across your legs, Cooper not moving, the world going quiet
        r.cam(13.0, 1.2, 2.6, 15.2, 0.3, 0.4, 40).waitT(30);
        if (!ashen) r.say("", "(Stone across your legs. Dust in your mouth. Somebody is shouting, very far away.)", 90);
        if (!ashen) aquillarWake(r); else ashenWake(r);
    }

    /** The engine's throwing arm, cocked down behind the frame. */
    static void engineArm(Run x) {
        int h = 3;
        var arm = x.blockDisplay(B(Blocks.DARK_OAK_LOG), 37.5, h + 7.5, 0.5);
        if (arm == null) return;
        x.actors.put("arm", arm);
        armSwing(x, false);
    }
    static void armSwing(Run x, boolean thrown) {
        if (!(x.actors.get("arm") instanceof DisplayEntity d)) return;
        // pivot at the axle; the long end points down to the east when cocked, up over the top to the west when loosed
        Vector3f tip = thrown ? new Vector3f(-4.5f, 6.5f, 0) : new Vector3f(5.5f, -5f, 0);
        Vector3f tail = new Vector3f(tip).mul(-0.35f);
        Prologue.Run.reshape(d, Prologue.Run.rod(tail, tip, 0.7f), thrown ? 5 : 0);
    }

    /** Stones over the legs of whoever lies at (14.5, 0.5). */
    static void pinStones(Run x) {
        double[][] st = {{15.3, 0.0, 0.2, 0.9}, {15.9, 0.0, 0.9, 1.0}, {15.1, 0.35, 0.8, 0.7}, {16.2, 0.1, -0.1, 0.8}};
        BlockState[] kinds = {B(Blocks.COBBLESTONE), B(Blocks.CRACKED_STONE_BRICKS), B(Blocks.STONE_BRICKS), B(Blocks.MOSSY_COBBLESTONE)};
        for (int i = 0; i < st.length; i++) {
            var d = x.blockDisplay(kinds[i], st[i][0], st[i][1], st[i][2]);
            if (d == null) continue;
            float s = (float) st[i][3];
            Prologue.Run.reshape(d, new AffineTransformation(new Vector3f(-s / 2, 0, -s / 2), new Quaternionf().rotationY(i * 0.7f), new Vector3f(s, s, s), null), 0);
        }
    }

    private static void aquillarWake(Run r) {
        r.fade(1, 6).waitT(40);
        r.sound(SoundEvents.ENTITY_WARDEN_HEARTBEAT, 14, 1, 0, 1f, 0.8f).waitT(30);
        r.sound(SoundEvents.ENTITY_WARDEN_HEARTBEAT, 14, 1, 0, 0.8f, 0.8f).waitT(50);
        r.remove("you").remove("cooper");
        r.stage(200, 0).build(Scripts::barracks).mood(12700, 0.75f, 0x18203048, 0.55f, 0);
        r.you(0.5, 1.0, 0.5, 0).pose("you", EntityPose.SLEEPING);
        r.actor("maud", "Sister Maud", L("abraham", 1, 2, 0, 6, 1, 0, 9, 9, 1, 1), -1.5, 0, 1.5, -90);
        r.actor("soldier", "Wounded soldier", L("saxon", 1, 3, 3, 1, 4, 2, 5, 2, 0, 3), 4.5, 1.0, -2.5, 0).pose("soldier", EntityPose.SLEEPING);
        r.cam(0.5, 3.6, 3.5, 0.5, 0.8, 0.5, 0);
        r.fade(0.6f, 40).waitT(30).fade(0, 60);
        r.say("Sister Maud", "Easy. Easy now. Don't try to sit up yet.");
        r.cam(1.5, 2.2, 3.5, -1.5, 1.6, 1.5, 40);
        r.say("Sister Maud", "You took half the east wall on your head and lived. The Saints must want you for something.");
        r.say("Sister Maud", "You're in the barracks. The Wheel's engines went quiet at dawn. What's your name, dear? Where's your family?");
        String[] opts = {"I... I don't know. I can't remember.", "There's nothing. Before the wall, there's just... nothing."};
        r.choice("Sister Maud asks who you are.", opts).sayChoice(opts);
        r.say("Sister Maud", "Nothing at all? Hm. A blow like that can knock the memories loose. Sometimes they come back on their own.");
        r.pose("you", EntityPose.STANDING).fly("you", 0.5, 0, 2.5, 12).faceTo("you", -1.5, 1.5);
        r.cam(3.5, 2.2, 5, 0, 1.4, 1.5, 30);
        r.say("Sister Maud", "Until they do, you're one of us. Warden Osric needs every pair of hands to get that wall back up before they come again.");
        r.say("Sister Maud", "Find him in the yard. And if anything comes back to you, a face, a name, anything at all, you come and tell me.");
        r.fade(1, 40).waitT(45).then(Run::finish);
    }

    private static void ashenWake(Run r) {
        r.cam(12.6, 0.9, 2.6, 14.5, 0.3, 0.5, 20).fade(0.25f, 20);
        r.every(300, x -> { if (x.t % 3 == 0) x.fx(ParticleTypes.CAMPFIRE_COSY_SMOKE, 14.5, 0.6, 0.5, 2, 1.2, 0.4, 1.2, 0.005); });
        r.say("", "(Your legs are pinned under the stones. The dust is so thick you can't draw breath to scream.)");
        r.actor("knight", "Sir Amory of Eastwatch", L("roman", 1, 1, 3, 1, 4, 2, 5, 2, 0, 3), -2.5, 0, -10.5, -90)
                .gear("knight", Items.IRON_SWORD, Items.SHIELD, Items.IRON_HELMET, Items.IRON_CHESTPLATE, Items.IRON_LEGGINGS, Items.IRON_BOOTS, -1);
        r.move("knight", 9.5, 0, -2.5, 80).waitT(60);
        r.cam(13.4, 0.7, 2.2, 9.5, 1.9, -2.5, 25).waitT(20);
        String[] opts = {"Sir! Sir knight, I'm trapped! Please, help me!", "Please... my legs. I can't move. Don't leave me here."};
        r.choice("A knight in the Hern blue strides past the rubble.", opts).sayChoice(opts);
        r.faceTo("knight", 14.5, 0.5).waitT(20);
        r.say("Sir Amory of Eastwatch", "I've a gate to hold and no time for one more body. Pray. Maybe someone will come.");
        r.move("knight", 1.5, 0, 14.5, 110);
        r.cam(13.6, 0.8, 1.6, 4, 1.6, 10, 60).waitT(100);
        r.fade(1, 100).waitT(110);
        r.remove("you").remove("knight").remove("cooper");
        r.stage(200, 120).build(Scripts::rubbleField).mood(800, 0.92f, 0x16384858, 0.45f, 0);
        r.you(0.5, 0.1, 0.5, 0).pose("you", EntityPose.SLEEPING);
        r.actor("mag", "Old Mag", L("briton", 1, 3, 4, 3, 6, 0, 1, 1, 1, 1), 2.5, 0, 2.5, 135);
        r.every(1600, x -> { if (x.t % 3 == 0) x.fx(ParticleTypes.CAMPFIRE_COSY_SMOKE, 0.5, 9, -26.5, 1, 4, 1, 1, 0.01); });
        r.cam(5, 3, 5, 0.5, 0.5, 0.5, 0).fade(0, 80).waitT(40);
        r.pose("you", EntityPose.STANDING).fly("you", 0.5, 0, 0.5, 8).faceTo("you", 2.5, 2.5);
        r.cam(-1.5, 2, 5, 1.5, 1.4, 1.5, 30);
        r.say("Old Mag", "There now, there. You're breathing. That's more than I'd have wagered.");
        r.say("Old Mag", "You were under half the east wall when they opened the gate this morning. Somebody dug you out and laid you here in the grass.");
        String[] ask = {"Who? Who pulled me out?", "Did you see who it was?"};
        r.choice("Someone saved you.", ask).sayChoice(ask);
        r.say("Old Mag", "Didn't see a face. Grey cloak, ash smeared on the brow. One of the Ashen, sure as sunrise. They never stay to be thanked.");
        r.say("Old Mag", "If you want to find them, the nearest of their holds is Free Fork, down at the bottom of Brushy Fork. Ask for Jack Coin's people.");
        r.say("Old Mag", "Go on. The knights won't miss you.");
        r.fade(1, 50).waitT(55).card("Two days later: Free Fork", 70).waitT(60).then(Run::finish);
    }

    static void castle(Stage s) {
        s.ground(46, 24, B(Blocks.GRASS_BLOCK));
        s.meadow(40, 500, 41);
        s.fill(-16, -1, -16, 16, -1, 16, B(Blocks.COARSE_DIRT));
        s.fill(-2, -1, -16, 2, -1, 16, B(Blocks.COBBLESTONE));
        s.fill(-16, -1, -2, 16, -1, 2, B(Blocks.COBBLESTONE));
        s.fill(-17, 0, -17, 17, 0, 17, B(Blocks.AIR));
        BlockState wall = B(Blocks.STONE_BRICKS), cracked = B(Blocks.CRACKED_STONE_BRICKS), mossy = B(Blocks.MOSSY_STONE_BRICKS);
        for (int t = 0; t < 2; t++) s.walls(-18 + t, -18 + t, 18 - t, 18 - t, 0, 10, t == 0 ? wall : cracked);
        java.util.Random rr = new java.util.Random(4);
        for (int i = 0; i < 90; i++) { int a = rr.nextInt(37) - 18, y = rr.nextInt(9); int side = rr.nextInt(4);
            int x = side == 0 ? -18 : side == 1 ? 18 : a, z = side == 2 ? -18 : side == 3 ? 18 : a; s.set(x, y, z, rr.nextBoolean() ? mossy : cracked); }
        for (int i = -18; i <= 18; i += 2) { s.set(i, 10, -18, wall); s.set(i, 10, 18, wall); s.set(-18, 10, i, wall); s.set(18, 10, i, wall); }
        // the wall walk
        s.fill(-17, 9, -17, 17, 9, -16, wall); s.fill(-17, 9, 16, 17, 9, 17, wall); s.fill(-17, 9, -17, -16, 9, 17, wall); s.fill(16, 9, -17, 17, 9, 17, wall);
        // corner towers
        for (int cx : new int[]{-18, 18}) for (int cz : new int[]{-18, 18}) {
            s.fill(cx - 2, 0, cz - 2, cx + 2, 13, cz + 2, wall);
            for (int i = -2; i <= 2; i += 2) { s.set(cx + i, 14, cz - 2, wall); s.set(cx + i, 14, cz + 2, wall); s.set(cx - 2, 14, cz + i, wall); s.set(cx + 2, 14, cz + i, wall); }
        }
        // the south gate
        s.fill(-2, 0, 16, 2, 5, 19, B(Blocks.AIR));
        s.fill(-2, 0, 18, 2, 4, 18, B(Blocks.SPRUCE_FENCE));
        // the keep, with the Hern blue
        s.room(-9, -16, 9, -8, 12, wall, B(Blocks.STONE_BRICKS), B(Blocks.STONE_BRICK_SLAB));
        s.fill(-1, 0, -8, 1, 3, -8, B(Blocks.AIR));
        for (int x = -7; x <= 7; x += 7) s.fill(x, 5, -8, x, 10, -8, B(Blocks.BLUE_WOOL));
        house(s, -14, -4, -8, 3, Blocks.OAK_PLANKS);
        house(s, -14, 6, -8, 13, Blocks.SPRUCE_PLANKS);
        house(s, 6, 8, 12, 14, Blocks.BIRCH_PLANKS);
        s.fill(-12, 5, 0, -10, 5, 2, B(Blocks.FIRE));
        for (int[] k : new int[][]{{13, 3}, {13, 4}, {12, 4}, {13, 2}}) s.set(k[0], 0, k[1], B(Blocks.BARREL));
        s.set(13, 1, 4, B(Blocks.BARREL));
        s.fill(10, 0, -6, 11, 0, -5, B(Blocks.HAY_BLOCK));
        s.set(4, 0, -2, B(Blocks.WATER_CAULDRON));
        // a grassy ridge beyond the east wall, and the Wheel's engine on it
        for (int x = 24; x <= 50; x++) for (int z = -14; z <= 14; z++) {
            double d = Math.hypot((x - 38) / 1.3, z);
            int h = (int) Math.round(3.2 - Math.max(0, d - 4) * 0.28);
            for (int y = 0; y < h; y++) s.set(x, y, z, y == h - 1 ? B(Blocks.GRASS_BLOCK) : B(Blocks.DIRT));
        }
        int h = 3;
        for (int z : new int[]{-1, 2}) { s.fill(37, h, z, 37, h + 6, z, B(Blocks.DARK_OAK_LOG)); s.set(36, h, z, B(Blocks.DARK_OAK_LOG)); s.set(38, h, z, B(Blocks.DARK_OAK_LOG)); }
        s.fill(37, h + 7, -1, 37, h + 7, 2, B(Blocks.DARK_OAK_FENCE));
        s.fill(35, h, -1, 39, h, 2, B(Blocks.DARK_OAK_PLANKS));
        s.fill(37, h + 1, 3, 37, h + 5, 3, B(Blocks.GREEN_WOOL)); s.fill(37, h + 1, -2, 37, h + 5, -2, B(Blocks.PURPLE_WOOL));
        for (int[] b : new int[][]{{40, 4}, {41, 4}, {40, 5}}) s.set(b[0], h, b[1], B(Blocks.COAL_BLOCK));
    }

    /** The bomb's breach: a gap torn in the east wall and the stones spilled inward over the yard. */
    static void breach(Stage s) {
        BlockState air = B(Blocks.AIR);
        s.fill(16, 2, -3, 19, 11, 4, air);
        s.fill(16, 6, -4, 19, 11, -4, air); s.fill(16, 7, 5, 19, 11, 5, air);
        BlockState[] rub = {B(Blocks.COBBLESTONE), B(Blocks.STONE_BRICKS), B(Blocks.CRACKED_STONE_BRICKS), B(Blocks.GRAVEL), B(Blocks.MOSSY_COBBLESTONE)};
        java.util.Random rr = new java.util.Random(7);
        for (int x = 11; x <= 18; x++) for (int z = -4; z <= 4; z++) {
            int hh = (int) Math.max(0, 2.6 - Math.abs(z) * 0.4 - Math.abs(x - 16) * 0.45 + rr.nextDouble());
            for (int y = 0; y < hh; y++) if (!((x == 14 || x == 15 || x == 13) && z == 0)) s.set(x, y, z, rub[rr.nextInt(rub.length)]);
        }
        s.set(13, 0, 1, B(Blocks.COBBLESTONE_SLAB)); s.set(15, 0, -1, B(Blocks.COBBLESTONE_SLAB));
    }

    static void house(Stage s, int x1, int z1, int x2, int z2, net.minecraft.block.Block plank) {
        s.room(x1, z1, x2, z2, 4, B(plank), B(Blocks.SPRUCE_PLANKS), B(Blocks.DARK_OAK_PLANKS));
        for (int y = 0; y < 4; y++) { s.set(x1, y, z1, B(Blocks.SPRUCE_LOG)); s.set(x2, y, z1, B(Blocks.SPRUCE_LOG)); s.set(x1, y, z2, B(Blocks.SPRUCE_LOG)); s.set(x2, y, z2, B(Blocks.SPRUCE_LOG)); }
        int cx = (x1 + x2) / 2;
        for (int k = 1; k <= 2; k++) s.fill(x1 + k, 4 + k, z1 + k, x2 - k, 4 + k, z2 - k, B(Blocks.DARK_OAK_PLANKS));
        s.set(x2, 0, (z1 + z2) / 2, B(Blocks.AIR)); s.set(x2, 1, (z1 + z2) / 2, B(Blocks.AIR));
        s.set(cx, 2, z1, B(Blocks.GLASS_PANE));
    }

    static void barracks(Stage s) {
        s.ground(16, 10, B(Blocks.GRASS_BLOCK));
        s.room(-6, -5, 6, 5, 6, B(Blocks.STONE_BRICKS), B(Blocks.SPRUCE_PLANKS), B(Blocks.SPRUCE_PLANKS));
        for (int x = -4; x <= 4; x += 4) { s.set(x, 0, 0, B(Blocks.OAK_SLAB)); s.set(x, 0, 1, B(Blocks.OAK_SLAB)); s.set(x, 0, -3, B(Blocks.OAK_SLAB)); s.set(x, 0, -2, B(Blocks.OAK_SLAB)); }
        s.set(0, 0, 0, B(Blocks.WHITE_WOOL)); s.set(0, 0, 1, B(Blocks.WHITE_WOOL));
        s.set(4, 0, -3, B(Blocks.WHITE_WOOL)); s.set(4, 0, -2, B(Blocks.WHITE_WOOL));
        s.set(-5, 1, 4, B(Blocks.LANTERN)); s.set(-5, 0, 4, B(Blocks.BARREL));
        s.set(5, 1, 4, B(Blocks.LANTERN)); s.set(5, 0, 4, B(Blocks.BARREL));
        s.set(5, 1, -4, B(Blocks.LANTERN)); s.set(5, 0, -4, B(Blocks.CRAFTING_TABLE));
        s.set(-5, 1, -4, B(Blocks.LANTERN)); s.set(-5, 0, -4, B(Blocks.CHEST));
        s.fill(-6, 2, -1, -6, 3, 1, B(Blocks.GLASS_PANE));
        s.fill(-3, 4, 5, 3, 5, 5, B(Blocks.BLUE_WOOL));
    }

    static void rubbleField(Stage s) {
        s.ground(40, 24, B(Blocks.GRASS_BLOCK));
        s.meadow(36, 600, 11);
        java.util.Random rr = new java.util.Random(11);
        for (int i = 0; i < 60; i++) s.set(rr.nextInt(24) - 12, 0, rr.nextInt(10) - 20, rr.nextBoolean() ? B(Blocks.COBBLESTONE) : B(Blocks.GRAVEL));
        for (int x = -20; x <= 20; x++) for (int y = 0; y < 12; y++) if (Math.abs(x) > 4 || y > 8 - Math.abs(x)) s.set(x, y, -26, B(Blocks.STONE_BRICKS));
        for (int x = -20; x <= 20; x += 2) s.set(x, 12, -26, B(Blocks.STONE_BRICKS));
        s.set(0, 0, 0, B(Blocks.AIR)); s.set(1, 0, 0, B(Blocks.AIR)); s.set(0, 0, 1, B(Blocks.AIR));
    }

    // ================================================================== Mishi: the doors

    static final String[] SHRINES = {"Lust's Parlour", "Wrath's Pyre", "Sloth's Bed", "Greed's Vault", "Gluttony's Table", "Envy's Mirror", "Pride's Throne"};

    static void mishi(Run r) {
        r.fade(1, 0).stage(0, 0).build(Scripts::dream).mood(18000, 0f, 0x22401070, 0.7f, 0);
        r.you(0.5, 0, 0.5, 0);
        r.cam(6, 3, 6, 0.5, 1, 0.5, 0).fade(0, 80);
        r.every(1400, x -> {
            x.fx(ParticleTypes.PORTAL, 0, 3, 0, 6, 8, 3, 8, 0.5);
            if (x.t % 3 == 0) x.fx(dust(0xFFFFFF & Sin.values()[(x.t / 20) % 7].color, 2f), 0, 4, 0, 6, 9, 4, 9, 0);
            if (x.t % 5 == 0) x.fx(ParticleTypes.ENCHANT, 0.5, 2, 0.5, 10, 3, 2, 3, 1);
        });
        // the floor breathes: slow swells roll out from under your feet
        r.every(1400, x -> {
            if (x.t % 4 != 0) return;
            Stage s = new Stage(x.w, x.o);
            BlockState a = B(Blocks.BLACK_GLAZED_TERRACOTTA), b = B(Blocks.PURPLE_GLAZED_TERRACOTTA), air = B(Blocks.AIR);
            Vec3d you = x.pos("you");
            for (int dx = -14; dx <= 14; dx++) for (int dz = -14; dz <= 14; dz++) {
                double d = Math.hypot(dx, dz);
                if (d > 14 || d < 1.2) continue;
                if (Math.abs(dx - (you.x - 0.5)) < 1.2 && Math.abs(dz - (you.z - 0.5)) < 1.2) continue;
                boolean up = Math.sin(d * 0.55 - x.t * 0.05) > 0.72;
                s.set(dx, 0, dz, up ? (((dx + dz) & 1) == 0 ? a : b) : air);
            }
        });
        // and you can hear the colours: every hue that drifts past rings its own note
        r.every(1400, x -> {
            if (x.t % 9 != 0) return;
            int i = (x.t / 9) % 7;
            x.snd(SoundEvents.BLOCK_NOTE_BLOCK_CHIME.value(), 0, 3, 0, 0.7f, 0.5f + i * 0.2f);
            double a = x.t * 0.21;
            x.fx(dust(Sin.values()[i].color & 0xFFFFFF, 2.4f), 0.5 + Math.cos(a) * 3, 2.2, 0.5 + Math.sin(a) * 3, 14, 0.3, 0.3, 0.3, 0);
        });
        r.every(500, x -> {
            double a = x.t * 0.012;
            x.camNow(0.5 + Math.cos(a) * 7, 3 + Math.sin(a * 2.3), 0.5 + Math.sin(a) * 7, 0.5, 1.2, 0.5, 2);
        });
        r.sound(SoundEvents.BLOCK_PORTAL_AMBIENT, 0, 2, 0, 1f, 0.5f);
        r.say("", "(The floor is breathing. You can hear the colours.)");
        r.fly("you", 3.5, 0.5, -2.5, 80);
        r.say("A voice like a bell rung backwards", "Do you hear them? The bells? They are ringing backwards, ringing you back.");
        r.sound(SoundEvents.ENTITY_ILLUSIONER_CAST_SPELL, 0, 2, 0, 1f, 0.6f);
        r.say("A voice from inside your own mouth", "Your hands are someone else's hands. Give them back when you are finished.");
        r.fly("you", -2.5, 1.5, 2.5, 80);
        r.say("Seven voices, one after another", "Seven doors. Seven doors. Seven doors. Only one of them is yours.");
        r.fade(1, 30, 0xFFFFFF).waitT(35);
        r.then(x -> x.effects.clear());
        r.skipTo = r.steps.size();
        r.remove("you");
        r.stage(160, 0).build(Scripts::doors).then(Scripts::doorDisplays).mood(18000, 0f, 0x18200030, 0.8f, 0);
        r.you(0.5, 0, 0.5, 180);
        r.cam(0.5, 4.5, 4.5, 0.5, 1.5, -6, 0).fade(0, 40, 0xFFFFFF);
        // a slow turn past every door
        for (int i = 0; i < 7; i++) {
            Sin sin = Sin.values()[i];
            double a = i * Math.PI * 2 / 7;
            double dx = Math.sin(a) * 9, dz = -Math.cos(a) * 9;
            r.cam(0.5 + Math.sin(a) * 2, 2.5, 0.5 - Math.cos(a) * 2, 0.5 + dx, 2, 0.5 + dz, 30);
            r.say(sin.displayName, "\"" + whisper(sin) + "\"", 70);
        }
        String[] opts = new String[7];
        for (int i = 0; i < 7; i++) opts[i] = "Open the door of " + Sin.values()[i].displayName;
        r.choice("Seven doors. Only one is yours.", opts);
        r.then(x -> {
            Sin sin = Sin.values()[x.choice];
            x.doorChosen = true;
            CorinthioState.PlayerData d = QuestService.data(x.p);
            if (d.faction == Faction.MISHI) { d.sin = sin; dev.saintsandsins.rpg.Rpg.dirty(x.p); }
            mishiAfter(x, sin);
        });
    }

    static String whisper(Sin s) {
        return switch (s) {
            case LUST -> "But what if you let yourself have it? All of it?";
            case WRATH -> "Someone hurt you. You remember who. Of course you do.";
            case SLOTH -> "You've walked so far. Lie down. Just for a little while.";
            case GREED -> "...";
            case GLUTTONY -> "There's always room for more. Always.";
            case ENVY -> "Look how happy they are. Why should they have it and not you?";
            case PRIDE -> "You were made to be looked up at.";
        };
    }

    static BlockState doorFrame(Sin sin) {
        return B(switch (sin) {
            case LUST -> Blocks.PINK_TERRACOTTA; case WRATH -> Blocks.RED_TERRACOTTA; case SLOTH -> Blocks.LIGHT_BLUE_TERRACOTTA;
            case GREED -> Blocks.GOLD_BLOCK; case GLUTTONY -> Blocks.ORANGE_TERRACOTTA; case ENVY -> Blocks.LIME_TERRACOTTA;
            case PRIDE -> Blocks.WHITE_TERRACOTTA;
        });
    }

    /** A block display box: local size (sx, sy, sz) with its corner at off, turned by q about the display's own spot. */
    static AffineTransformation box(Quaternionf q, float sx, float sy, float sz, Vector3f off) {
        return new AffineTransformation(q.transform(new Vector3f(off)), new Quaternionf(q), new Vector3f(sx, sy, sz), null);
    }

    /** Seven straight doors standing round the ring, each in its sin's colour, each squarely facing the middle. */
    static void doorDisplays(Run x) {
        for (int i = 0; i < 7; i++) {
            Sin sin = Sin.values()[i];
            double a = i * Math.PI * 2 / 7;
            double cx = 0.5 + Math.sin(a) * 9, cz = 0.5 - Math.cos(a) * 9;
            Quaternionf q = new Quaternionf().rotationY((float) -a);
            var l = x.blockDisplay(doorFrame(sin), cx, 0, cz); if (l != null) Prologue.Run.reshape(l, box(q, 0.5f, 4.5f, 0.6f, new Vector3f(-2.0f, 0, -0.3f)), 0);
            var rt = x.blockDisplay(doorFrame(sin), cx, 0, cz); if (rt != null) Prologue.Run.reshape(rt, box(q, 0.5f, 4.5f, 0.6f, new Vector3f(1.5f, 0, -0.3f)), 0);
            var top = x.blockDisplay(doorFrame(sin), cx, 0, cz); if (top != null) Prologue.Run.reshape(top, box(q, 4.0f, 0.6f, 0.6f, new Vector3f(-2.0f, 4.4f, -0.3f)), 0);
            var lamp = x.blockDisplay(B(Blocks.SOUL_LANTERN), cx, 0, cz); if (lamp != null) Prologue.Run.reshape(lamp, box(q, 1, 1, 1, new Vector3f(-0.5f, 5.0f, -0.5f)), 0);
            var door = x.blockDisplay(B(Blocks.DARK_OAK_PLANKS), cx, 0, cz);
            if (door != null) { Prologue.Run.reshape(door, box(q, 3.0f, 4.4f, 0.25f, new Vector3f(-1.5f, 0, -0.125f)), 0); x.actors.put("door" + i, door); }
            var ring = x.blockDisplay(B(Blocks.GOLD_BLOCK), cx, 0, cz);
            if (ring != null) { Prologue.Run.reshape(ring, box(q, 0.2f, 0.2f, 0.2f, new Vector3f(0.95f, 2.0f, 0.13f)), 0); x.actors.put("knob" + i, ring); }
        }
    }
    /** Swings door i inward on its hinge. */
    static void openDoor(Run x, int i) {
        double a = i * Math.PI * 2 / 7;
        Quaternionf q = new Quaternionf().rotationY((float) -a);
        Quaternionf open = new Quaternionf(q).rotateY(-1.75f);
        Vector3f hinge = new Vector3f(-1.5f, 0, 0), c = new Vector3f(-1.5f, 0, -0.125f);
        Vector3f t = new Quaternionf().rotationY(-1.75f).transform(new Vector3f(c).sub(hinge)).add(hinge);
        if (x.actors.get("door" + i) instanceof DisplayEntity d)
            Prologue.Run.reshape(d, new AffineTransformation(q.transform(new Vector3f(t)), open, new Vector3f(3.0f, 4.4f, 0.25f), null), 24);
        Entity k = x.actors.remove("knob" + i);
        if (k != null) k.discard();
    }

    static void mishiAfter(Run r, Sin sin) {
        int i = sin.ordinal();
        double a = i * Math.PI * 2 / 7;
        double dx = Math.sin(a) * 9, dz = -Math.cos(a) * 9;
        r.move("you", 0.5 + dx * 0.78, 0, 0.5 + dz * 0.78, 60);
        r.cam(0.5 - Math.sin(a) * 1, 2.4, 0.5 + Math.cos(a) * 1, 0.5 + dx, 1.8, 0.5 + dz, 60).waitT(62);
        r.then(x -> {
            openDoor(x, i);
            x.snd(SoundEvents.BLOCK_WOODEN_DOOR_OPEN, 0.5 + dx, 1.5, 0.5 + dz, 1.5f, 0.5f);
            x.fx(ParticleTypes.END_ROD, 0.5 + dx * 1.08, 1.8, 0.5 + dz * 1.08, 60, 0.6, 1.2, 0.6, 0.15);
            x.fx(dust(sin.color & 0xFFFFFF, 2.5f), 0.5 + dx * 1.08, 1.8, 0.5 + dz * 1.08, 80, 1, 1.5, 1, 0);
        });
        r.every(120, x -> x.fx(ParticleTypes.END_ROD, 0.5 + dx * 1.12, 2, 0.5 + dz * 1.12, 6, 0.8, 1.4, 0.8, 0.05));
        r.waitT(26);
        r.say(sin.displayName, sin == Sin.GREED ? "..." : "\"Come in.\"", 50);
        r.move("you", 0.5 + dx * 1.15, 0, 0.5 + dz * 1.15, 40);
        r.fade(1, 35, 0xFFFFFF).waitT(40).fade(1, 20).waitT(30);
        r.remove("you");
        // the ritual circle
        r.stage(320, 0).build(Scripts::ritual).mood(18000, 0.3f, 0x1C601808, 0.7f, 0);
        r.you(0.5, 0.1, 0.5, 0).pose("you", EntityPose.SLEEPING);
        for (int k = 0; k < 6; k++) {
            double ang = k * Math.PI / 3 + Math.PI / 6;
            double hx = 0.5 + Math.sin(ang) * 4.5, hz = 0.5 + Math.cos(ang) * 4.5;
            r.actor("hood" + k, "Hooded figure", L("greek", k % 4, 1, k % 6, 6, 0, 0, 3, 3, k % 2, 1), hx, 0, hz,
                    (float) Math.toDegrees(Math.atan2(-(0.5 - hx), 0.5 - hz)));
        }
        r.actor("hierophant", "Hooded leader", L("roman", 0, 1, 5, 6, 0, 0, 8, 3, 0, 1), 0.5, 0, -3.5, 0);
        // the chant: low voices, over and over
        r.every(2400, x -> { if (x.t % 50 == 0) x.snd(SoundEvents.ENTITY_EVOKER_AMBIENT, 0.5, 1.5, 0.5, 0.9f, 0.55f); if (x.t % 50 == 25) x.snd(SoundEvents.ENTITY_ILLUSIONER_AMBIENT, 0.5, 1.5, 0.5, 0.7f, 0.5f); });
        r.every(2400, x -> { if (x.t % 30 == 0) for (int k = 0; k < 6; k++) { Entity h = x.actors.get("hood" + k); if (h instanceof net.minecraft.entity.mob.MobEntity m && h.getPose() == EntityPose.STANDING && x.rng.nextInt(3) == 0) m.swingHand(net.minecraft.util.Hand.MAIN_HAND); } });
        r.cam(3.5, 2.2, 3.5, 0.5, 0.5, 0.5, 0).fade(0, 60);
        r.cam(2.0, 0.9, 1.6, 2.5, 1.9, 4.2, 50).waitT(55);
        r.cam(3.5, 2.6, 3.5, 0.5, 0.5, 0.5, 40);
        r.pose("you", EntityPose.STANDING).fly("you", 0.5, 0, 0.5, 8).faceTo("you", 0.5, -3.5);
        r.say("Hooded leader", "It wakes. Good. The doors do not always let them come back.");
        r.say("Hooded leader", "You walked the seven-fold dark and laid your hand on a door. Let us see whose door it was.");
        r.cam(4, 3, -1, 0.5, 2, -6, 40);
        r.swing("hierophant").then(x -> {
            x.fx(dust(sin.color & 0xFFFFFF, 2f), 0.5, 1.3, -5.5, 80, 0.4, 0.4, 0.4, 0);
            x.fx(ParticleTypes.FLAME, 0.5, 1.2, -5.5, 30, 0.3, 0.3, 0.3, 0.08);
            x.snd(SoundEvents.ENTITY_BLAZE_SHOOT, 0.5, 1, -5.5, 1.5f, 0.6f);
        }).waitT(20);
        if (sin == Sin.GREED) {
            r.every(80, x -> x.fx(ParticleTypes.SMOKE, 0.5, 1.3, -5.5, 3, 0.2, 0.4, 0.2, 0.01));
            r.sound(SoundEvents.BLOCK_FIRE_EXTINGUISH, 0.5, 1, -5.5, 1.2f, 0.6f).waitT(40);
            r.say("Hooded figure", "Nothing? There's nothing...");
            r.say("Hooded figure", "Throw more. Throw more powder.");
            r.swing("hierophant").sound(SoundEvents.BLOCK_FIRE_EXTINGUISH, 0.5, 1, -5.5, 1.2f, 0.4f).waitT(40);
            r.say("Hooded leader", "Enough. Greed shows its face to no one. It keeps what it has, even its own likeness.");
            r.say("Hooded leader", "No sign is a sign of a kind. Only Greed would give you nothing and call it a gift.");
        } else {
            r.then(x -> {
                var god = x.spawnActor("visage", sin.displayName, visageSkin(sin), 0.5, -4, -5.5, 0);
                if (god != null) {
                    var sc = god.getAttributeInstance(net.minecraft.entity.attribute.EntityAttributes.GENERIC_SCALE);
                    if (sc != null) sc.setBaseValue(sin == Sin.GLUTTONY ? 2.6 : 2.2);
                    if (sin == Sin.PRIDE) god.equipStack(net.minecraft.entity.EquipmentSlot.HEAD, new ItemStack(Items.GOLDEN_HELMET));
                    if (sin == Sin.WRATH) god.equipStack(net.minecraft.entity.EquipmentSlot.MAINHAND, new ItemStack(ModContent.WHITE_CANE));
                }
            });
            r.fly("visage", 0.5, 0.5, -6.5, 60);
            r.every(400, x -> {
                double ang = x.t * 0.2;
                x.fx(dust(sin.color & 0xFFFFFF, 1.6f), 0.5 + Math.cos(ang) * 2, 1 + (x.t % 40) / 8.0, -6.5 + Math.sin(ang) * 2, 3, 0.1, 0.1, 0.1, 0);
                if (x.t % 4 == 0) x.fx(ParticleTypes.LARGE_SMOKE, 0.5, 1.5, -6, 1, 0.8, 0.8, 0.8, 0.01);
            });
            r.sound(SoundEvents.ENTITY_EVOKER_PREPARE_SUMMON, 0.5, 2, -5.5, 1.5f, 0.5f);
            r.cam(3, 1.4, 1.5, 0.5, 4, -6.5, 60).waitT(40);
            r.say(sin.displayName, "\"" + godLine(sin) + "\"", 120);
            // they fall to their knees, one after another
            r.cam(5.5, 3.2, 4.5, 0.5, 0.8, 0.5, 30).waitT(20);
            for (int k = 0; k < 6; k++) r.pose("hood" + k, EntityPose.CROUCHING).sound(SoundEvents.BLOCK_WOOL_STEP, 0.5, 0.5, 0.5, 1f, 0.7f).waitT(12);
            r.pose("hierophant", EntityPose.CROUCHING).waitT(30);
            r.fly("visage", 0.5, -6, -6.5, 50).waitT(50).remove("visage");
            r.pose("hierophant", EntityPose.STANDING);
            for (int k = 0; k < 6; k++) r.pose("hood" + k, EntityPose.STANDING);
        }
        r.cam(-2.5, 2, 2.5, 0.5, 1.5, -2.5, 40);
        r.say("Hooded leader", sin.displayName + " has marked you. Few are claimed so plainly.");
        r.say("Hooded leader", "Climb to " + SHRINES[i] + ". Its priests will finish what we began here tonight. Go, and keep the mark covered on the road.");
        r.fade(1, 50).waitT(55).then(Run::finish);
    }

    static String godLine(Sin s) {
        return switch (s) {
            case LUST -> "Oh, look at you. Look at all you could have. But what if... you stopped asking, and simply took it?";
            case WRATH -> "There you are. I felt the heat of you through seven doors. Good. Keep it burning.";
            case SLOTH -> "Shh. You've worked so hard. Lie down with me. Let the others run themselves ragged. You will outlast them all.";
            case GLUTTONY -> "HA! Look at you, all skin and bone! Eat! Lift! Take! The world's a table, and you've only just sat down!";
            case ENVY -> "We want your face. We want your name. We want your hands, your days, your luck. We will share, if you will.";
            case PRIDE -> "Kneel. No. Stand. Stand up straight. Let them all see that I chose you.";
            case GREED -> "";
        };
    }

    static String visageSkin(Sin s) {
        return switch (s) {
            case LUST -> L("roman", 2, 0, 0, 2, 0, 1, 4, 3, 0, 0);
            case WRATH -> L("greek", 0, 1, 5, 1, 0, 0, 2, 2, 0, 0) + ":shades";
            case SLOTH -> L("saxon", 0, 2, 3, 3, 4, 0, 5, 5, 1, 1);
            case GLUTTONY -> L("nephilim", 2, 3, 0, 1, 1, 3, 7, 1, 0, 2);
            case ENVY -> L("nehushtani", 1, 0, 2, 3, 6, 0, 6, 6, 0, 1);
            case PRIDE -> L("briton", 0, 1, 3, 2, 4, 2, 9, 9, 0, 1);
            case GREED -> L("cain", 0, 0, 0, 6, 0, 0, 3, 3, 1, 1);
        };
    }

    static void dream(Stage s) {
        s.fill(-24, -3, -24, 24, 22, 24, B(Blocks.BLACK_CONCRETE));
        s.fill(-23, 0, -23, 23, 21, 23, B(Blocks.AIR));
        BlockState[] glow = {B(Blocks.SHROOMLIGHT), B(Blocks.SEA_LANTERN), B(Blocks.CRYING_OBSIDIAN), B(Blocks.MAGENTA_GLAZED_TERRACOTTA),
                B(Blocks.PURPLE_STAINED_GLASS), B(Blocks.LIME_STAINED_GLASS), B(Blocks.OCHRE_FROGLIGHT), B(Blocks.PEARLESCENT_FROGLIGHT), B(Blocks.VERDANT_FROGLIGHT)};
        java.util.Random rr = new java.util.Random(13);
        for (int i = 0; i < 260; i++) {
            int x = rr.nextInt(44) - 22, y = rr.nextInt(20) + 2, z = rr.nextInt(44) - 22;
            if (Math.abs(x) < 6 && Math.abs(z) < 6 && y < 7) continue;
            s.set(x, y, z, glow[rr.nextInt(glow.length)]);
        }
        for (int x = -23; x <= 23; x++) for (int z = -23; z <= 23; z++)
            s.set(x, -1, z, ((x + z) & 1) == 0 ? B(Blocks.BLACK_GLAZED_TERRACOTTA) : B(Blocks.PURPLE_GLAZED_TERRACOTTA));
    }

    static void doors(Stage s) {
        s.fill(-15, -3, -15, 15, 10, 15, B(Blocks.BLACKSTONE));
        s.fill(-14, 0, -14, 14, 9, 14, B(Blocks.AIR));
        s.disc(0, -1, 0, 12, B(Blocks.POLISHED_BLACKSTONE));
        s.disc(0, -1, 0, 2, B(Blocks.CRYING_OBSIDIAN));
        s.set(0, 8, 0, B(Blocks.SOUL_LANTERN));
        // an unseen glow before each door, so its frame reads out of the dark; the middle stays dim
        for (int i = 0; i < 7; i++) {
            double a = i * Math.PI * 2 / 7;
            s.set((int) Math.floor(0.5 + Math.sin(a) * 7.5), 3, (int) Math.floor(0.5 - Math.cos(a) * 7.5), B(Blocks.LIGHT).with(Properties.LEVEL_15, 11));
        }
        s.set(0, 6, 0, B(Blocks.LIGHT).with(Properties.LEVEL_15, 6));
    }

    static void ritual(Stage s) {
        s.ground(12, 10, B(Blocks.STONE));
        s.room(-9, -10, 9, 8, 7, B(Blocks.DEEPSLATE_BRICKS), B(Blocks.POLISHED_DEEPSLATE), B(Blocks.DEEPSLATE_TILES));
        for (int k = 0; k < 12; k++) {
            double ang = k * Math.PI / 6;
            s.set((int) Math.round(Math.sin(ang) * 3), 0, (int) Math.round(Math.cos(ang) * 3),
                    Blocks.CANDLE.getDefaultState().with(Properties.LIT, true).with(Properties.CANDLES, 3));
        }
        s.set(0, 0, -6, Blocks.CAMPFIRE.getDefaultState());
        s.set(0, -1, -6, B(Blocks.POLISHED_BLACKSTONE));
        for (int[] c : new int[][]{{-8, -9}, {8, -9}, {-8, 7}, {8, 7}}) s.set(c[0], 0, c[1], B(Blocks.SOUL_LANTERN));
        s.fill(-3, 3, -10, 3, 6, -10, B(Blocks.PURPLE_WOOL));
    }

    // ================================================================== Sons of St. George: the dragon at Thornwatch

    /** The top of the netted wyrm's head as it lies (stage height), where the Lord Marshal lands. */
    static final double HEAD_TOP = 2.4;
    static final String WHEEL_SOLDIER = L("roman", 2, 1, 0, 1, 0, 1, 6, 3, 0, 1), SON = L("saxon", 1, 1, 3, 1, 4, 2, 9, 2, 0, 4);
    /** The five battle leaders of the Sons, on diamond-barded horses (the rest ride iron, the Lord Marshal gold). */
    static final java.util.Set<String> LEADERS = java.util.Set.of("s2", "s5", "s9", "r3", "r8");
    /** Wheel soldiers still standing when the Sons arrive (w1 and w3 burn). */
    static final int[] ALIVE = {0, 2, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13};
    /** Where the five rings stand: centre of ring g. */
    static double[] ringCentre(int g) { double ga = g * Math.PI * 2 / 5; return new double[]{Math.sin(ga) * 13, 26 - Math.cos(ga) * 13}; }

    static void sons(Run r) {
        r.fade(1, 0).stage(0, 0).build(Scripts::scaffold).mood(10600, 0.88f, 0x162A3A50, 0.4f, 0);
        // nobody walks through the scaffold (with its steps) or the tower; only you, crawling, get under the boards
        r.solid(-4, 5, -3, 6).solid(14, 20, -6, 0).freeOf("you");
        // the condemned: one man already kneels on the platform; you are marched up the road between two gaolers
        r.actor("prisoner", "Condemned man", L("saxon", 1, 3, 3, 1, 5, 2, 0, 1, 0, 0), -2.5, 2, 1.5, 180).pose("prisoner", EntityPose.CROUCHING);
        r.actor("headsman", "Hangman", L("nephilim", 1, 1, 0, 6, 0, 0, 3, 3, 0, 0), 0.5, 2, -1.5, 0)
                .gear("headsman", ModContent.HEADSMAN_AXE, null, null, null, Items.LEATHER_LEGGINGS, Items.LEATHER_BOOTS, 0x202020).scale("headsman", 1.1);
        r.actor("magistrate", "Wheel magistrate", L("greek", 0, 1, 5, 6, 0, 0, 6, 3, 0, 1), 3.5, 2, -2.5, 45);
        double[] rankX = {-11.5, -8.5, -5.5, -2.5, 3.5, 6.5, 9.5};   // the crowd of soldiers parts to leave the road clear
        for (int k = 0; k < 14; k++) {
            double x = rankX[k % 7], z = 8 + (k / 7) * 3;
            r.actor("w" + k, "Wheel soldier", WHEEL_SOLDIER, x, 0, z, 180)
                    .gear("w" + k, k % 2 == 0 ? Items.IRON_AXE : Items.IRON_SWORD, k % 3 == 0 ? Items.SHIELD : null, Items.CHAINMAIL_HELMET, null, Items.LEATHER_LEGGINGS, Items.LEATHER_BOOTS, 0x2E5A30);
        }
        r.you(0.5, 0, 18, 180);
        for (int g = 0; g < 2; g++)
            r.actor("g" + g, "Wheel gaoler", WHEEL_SOLDIER, g == 0 ? -0.5 : 1.5, 0, 19.2, 180)
                    .gear("g" + g, ModContent.SPEAR, null, Items.CHAINMAIL_HELMET, null, Items.LEATHER_LEGGINGS, Items.LEATHER_BOOTS, 0x2E5A30);
        r.card("Thornwatch, on the Wheel's road down into the vale", 100);
        // up the road, through the soldiers, to the steps
        r.pov(0.5, 5, 0, 0).fade(0, 60);
        r.move("you", 0.5, 0, 7.5, 110).move("g0", -0.5, 0, 8.7, 110).move("g1", 1.5, 0, 8.7, 110);
        r.waitT(60);
        r.say("Wheel magistrate", "Hear the judgement of the High Draconic Elders. This man ate of the Elders' herb-right and walked unbidden on the sacred hill.");
        r.waitT(10);
        // up onto the platform: you are held at the side, under the second rope, to watch
        r.move("you", 1.5, 2, 1.6, 50).move("g0", 2.9, 2, 2.6, 50).move("g1", 2.9, 2, 1.0, 50);
        r.pov(-0.5, 3, 0.5, 50).waitT(52);
        r.faceTo("you", -0.5, 0.5).face("g0", 0).face("g1", 0);
        // the first hanging: the hangman stands the man up under his rope and puts the noose on him
        r.say("Wheel magistrate", "The Wheel turns. Let it turn on him.");
        r.pose("prisoner", EntityPose.STANDING).move("prisoner", -0.5, 2, 0.5, 30).hold("headsman", Items.LEAD).move("headsman", -0.5, 2, -0.5, 30).waitT(30);
        r.face("prisoner", 0).face("headsman", 0);
        r.cam(-0.5, 3.3, 7.0, -0.5, 3.0, 0.5, 0);   // from the front, between the gallows posts
        r.use("headsman", true).sound(SoundEvents.ENTITY_LEASH_KNOT_PLACE, -0.5, 3.5, 0.5, 1f, 0.8f).waitT(25);
        r.use("headsman", false).hold("headsman", null);
        r.cam(-0.5, 3.0, 6.0, -0.5, 2.8, 0.5, 60).waitT(20);
        r.say("Wheel magistrate", "Drop him.", 30);
        // the trap opens and the rope runs down after him
        r.move("headsman", 0.6, 2, -1.2, 10).waitT(8);
        r.then(x -> { x.w.setBlockState(x.o.add(-1, 1, 0), Blocks.AIR.getDefaultState()); x.w.setBlockState(x.o.add(-1, 3, 0), Blocks.CHAIN.getDefaultState()); });   // the trap falls open; the rope pays out a length
        r.sound(SoundEvents.BLOCK_WOODEN_TRAPDOOR_OPEN, -0.5, 1.5, 0.5, 1.6f, 0.7f).sound(SoundEvents.BLOCK_CHAIN_PLACE, -0.5, 2.5, 0.5, 1.4f, 0.6f);
        r.then(x -> { Entity b = x.actors.get("prisoner"); if (b != null) b.setNoGravity(true); });
        r.go("prisoner", -0.5, 1.75, 0.5, 4, 0, false, false).shake(0.4f, 8).waitT(6);
        r.cam(-3.0, 3.6, 6.5, -0.5, 2.0, 0.5, 0);   // the rope taut, his head and shoulders at the boards
        r.then(x -> { Entity b = x.actors.get("prisoner"); if (b != null) { b.setPitch(35); if (b instanceof net.minecraft.entity.LivingEntity le) le.setHeadYaw(b.getYaw() + 25); } });
        r.every(4000, x -> { Entity b = x.actors.get("prisoner"); if (b == null) return; float yaw = (float) (Math.sin(x.t * 0.05) * 9); b.setYaw(yaw); b.setBodyYaw(yaw); b.setPitch(35); });
        // a beat of silence: under the boards his feet turn slowly on the rope; then they come for you
        r.waitT(30).cam(-0.5, 2.9, 7.0, -0.5, 2.6, 0.5, 0).cam(-0.5, 2.8, 4.6, -0.5, 2.6, 0.5, 60).waitT(50);
        r.cam(-0.5, 3.3, 7.0, 1.0, 3.0, 0.5, 0);
        r.say("Wheel magistrate", "And this one. Sedition against the Elders, and invasion of their land. Rope.");
        r.move("you", 1.5, 2, 0.5, 20).waitT(20).face("you", 0);
        r.hold("headsman", Items.LEAD).move("headsman", 1.5, 2, -0.4, 30);
        r.cam(1.5, 3.5, 3.2, 1.5, 3.4, 0.4, 0).waitT(32).face("headsman", 0);
        r.use("headsman", true);
        r.sound(SoundEvents.ENTITY_LEASH_KNOT_PLACE, 1.5, 3.5, 0.5, 1f, 0.8f);
        r.cam(1.5, 3.6, 2.0, 1.5, 3.6, 0.3, 90).waitT(40);
        // the roar: the hangman freezes with the rope in his hands and looks east
        r.sound(SoundEvents.ENTITY_ENDER_DRAGON_GROWL, 30, 20, -20, 5f, 0.8f).shake(0.5f, 30);
        r.faceTo("magistrate", 40, -30).faceTo("headsman", 40, -30).faceTo("g0", 40, -30).faceTo("g1", 40, -30);
        r.waitT(20);
        r.dragon("dragon", 110, 36, -60, -120);
        r.watch("dragon", 5.5, 2.6, 13, 0);
        r.move("dragon", 30, 18, -14, 45).waitT(40);
        // it swoops low over the soldiers below the scaffold, breathing fire; they scatter
        r.move("dragon", -24, 8, 14, 50);
        r.sound(SoundEvents.ENTITY_ENDER_DRAGON_SHOOT, 0, 6, 8, 5f, 0.6f);
        r.every(60, x -> {
            Vec3d d = x.pos("dragon");
            if (d.x > 14 || d.x < -18) return;
            for (int k = 0; k < 5; k++) x.fx(ParticleTypes.FLAME, d.x + 3 + x.rng.nextDouble() * 2, d.y - 2 - k * 1.3, d.z - 2 + k * 0.2, 4, 0.4, 0.3, 0.4, 0.04);
            x.fx(ParticleTypes.DRAGON_BREATH, d.x + 3, d.y - 3, d.z - 2, 6, 0.6, 0.6, 0.6, 0.02);
            int fx = (int) Math.floor(d.x + 3), fz = (int) Math.floor(d.z - 6);
            if (fz < 7) return;   // not on the scaffold
            Stage s = new Stage(x.w, x.o);
            for (int dz = -1; dz <= 2; dz++) if (x.rng.nextInt(2) == 0 && x.w.getBlockState(x.o.add(fx, 0, fz + dz)).isAir()) s.set(fx, 0, fz + dz, B(Blocks.FIRE));
        });
        for (int k = 0; k < 14; k++) if (k != 1 && k != 3) { int kk = k; at(r, 6 + k, x -> routeNow(x, "w" + kk, 0.25, new double[]{x.pos("w" + kk).x + (kk % 2 == 0 ? 3 : -3), x.pos("w" + kk).z + 3})); }
        r.waitT(16).kill("w1", null).waitT(6).kill("w3", null);
        r.every(140, x -> { for (String id : new String[]{"w1", "w3"}) { Vec3d q = x.pos(id); x.fx(ParticleTypes.FLAME, q.x, q.y + 0.4, q.z, 3, 0.4, 0.2, 0.4, 0.01); x.fx(ParticleTypes.SMOKE, q.x, q.y + 0.5, q.z, 2, 0.4, 0.2, 0.4, 0.01); } });
        // while every eye is on the wyrm, you slip the hangman, drop off the side of the platform and crawl under it
        r.hold("headsman", null).use("headsman", false);
        r.then(x -> { routeNow(x, "g0", 0.28, new double[]{-1, 9}, new double[]{-9, 14}); routeNow(x, "g1", 0.28, new double[]{2, 9}, new double[]{10, 14}); });
        r.move("you", 1.5, 2, 2.6, 8).waitT(8).move("you", -3.6, 2, 2.6, 14).waitT(14);   // round the open trap, not over it
        r.go("you", -5.6, 0, 2.6, 12, 0.9, true, false).waitT(12);
        r.pose("you", EntityPose.SWIMMING).move("you", -2.0, 0, 0.5, 40);
        r.cam(-7.5, 1.4, 3.5, -3.0, 0.3, 0.5, 0).waitT(40);
        r.face("you", 0);
        r.cam(-6.5, 0.9, 2.8, -2.0, 0.3, 0.5, 120);
        r.move("dragon", -110, 44, 50, 70).waitT(30);
        r.use("headsman", false).remove("axe").hold("headsman", Items.IRON_AXE);
        r.every(700, x -> { if (x.t % 10 != 0) return; Stage s = new Stage(x.w, x.o);
            for (int fx = -34; fx <= 34; fx++) for (int fz = -40; fz <= 40; fz++) for (int y = -1; y <= 2; y++)
                if (x.w.getBlockState(x.o.add(fx, y, fz)).isOf(Blocks.FIRE)) { s.set(fx, y, fz, B(Blocks.AIR)); x.fx(ParticleTypes.SMOKE, fx + 0.5, y + 0.3, fz + 0.5, 2, 0.2, 0.2, 0.2, 0.01); } });
        r.say("Wheel magistrate", "Hold! Hold your places! The Elders' wyrms are no concern of yours!", 60);
        r.remove("dragon");
        // the horns: on the crest of the north hill, a line of horn-blowers in white
        for (int k = 0; k < 3; k++) r.actor("h" + k, "Son of St. George", SON, -6 + k * 6, 0, -62 - (k % 2), 0)
                .gear("h" + k, ModContent.BRASS_HORN, null, Items.IRON_HELMET, null, null, Items.IRON_BOOTS, -1).mount("h" + k, "iron");
        r.watch("h1", -5.5, 0.7, 2.5, 1.6);   // from beside your hiding place
        for (int k = 0; k < 3; k++) r.use("h" + k, true);
        r.sound(SoundEvents.EVENT_RAID_HORN, 0, 4, -50, 2f, 1.1f).waitT(25);
        r.sound(SoundEvents.EVENT_RAID_HORN, 0, 4, -40, 3f, 0.9f).sound(SoundEvents.EVENT_RAID_HORN, -10, 4, -40, 3f, 1.2f).waitT(40);
        // over the crest: the Lord Marshal on his horse, spear raised, and the Sons behind him
        r.horse("horse", -2, 0, -74, 0, "golden", 3);   // the Lord Marshal rides a gold-barded grey
        r.actor("marshal", "Lord Marshal Wystan", L("roman", 1, 1, 3, 1, 6, 2, 9, 2, 0, 4), -2, 0, -74, 0)
                .gear("marshal", ModContent.SPEAR, Items.SHIELD, Items.IRON_HELMET, null, null, Items.IRON_BOOTS, -1)
                .ride("marshal", "horse");
        for (int k = 0; k < 12; k++)
            r.actor("s" + k, "Son of St. George", SON, -11 + k * 2, 0, -70 - (k % 3) * 2, 0)
                    .gear("s" + k, Items.IRON_SWORD, Items.SHIELD, Items.IRON_HELMET, null, null, Items.IRON_BOOTS, -1).mount("s" + k, LEADERS.contains("s" + k) ? "diamond" : "iron");
        for (int k = 0; k < 10; k++)
            r.actor("r" + k, "Son of St. George", SON, -14 + (k % 8) * 4, 0, -80 - (k / 8) * 3, 0)
                    .gear("r" + k, Items.IRON_SWORD, Items.SHIELD, Items.IRON_HELMET, null, null, Items.IRON_BOOTS, -1).mount("r" + k, LEADERS.contains("r" + k) ? "diamond" : "iron");
        for (int g = 0; g < 5; g++)
            r.actor("a" + g, "Archer", L("saxon", g % 4, 0, g % 6, 1, g % 8, 0, 9, 2, 0, 4), -8 + g * 4, 0, -86, 0)
                    .gear("a" + g, Items.BOW, null, Items.IRON_HELMET, null, null, Items.IRON_BOOTS, -1).mount("a" + g, "iron");
        r.use("marshal", true);
        r.sound(SoundEvents.ENTITY_HORSE_GALLOP, -2, 1, -60, 3f, 1f);
        r.move("horse", -2, 0, -30, 60);
        for (int k = 0; k < 12; k++) r.move("s" + k, -11 + k * 2, 0, -38 - (k % 3) * 2, 70);
        for (int k = 0; k < 10; k++) r.move("r" + k, -14 + (k % 8) * 4, 0, -50 - (k / 8) * 3, 80);
        for (int g = 0; g < 5; g++) r.move("a" + g, -8 + g * 4, 0, -56, 80);
        r.chase("marshal", 5, 24, 1, 11, 520).chaseFocus(0, 1, -8).waitT(60);
        r.sound(SoundEvents.EVENT_RAID_HORN, 10, 4, -30, 4f, 0.8f);
        for (int k = 0; k < 3; k++) r.use("h" + k, false);
        // the Wheel's men form a shield wall two deep across the road, and six more run out of the tower to stiffen it
        for (int i = 0; i < ALIVE.length; i++) {
            String id = "w" + ALIVE[i];
            boolean front = i < 7;
            double tx = front ? -9 + i * 3 : -8.5 + (i - 7) * 4.2, tz = front ? -10 : -7.6;
            routeAround(r, id, 0.3, tx, tz, 5.5, 4.5);
        }
        r.then(x -> { for (int i = 0; i < 7; i++) if (x.actors.get("w" + ALIVE[i]) instanceof net.minecraft.entity.mob.MobEntity m)
            m.equipStack(net.minecraft.entity.EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD)); });
        for (int k = 14; k < 20; k++) {
            r.actor("w" + k, "Wheel soldier", WHEEL_SOLDIER, 13.5 + (k % 2), 0, -1.5 - (k % 3), 0)
                    .gear("w" + k, k % 2 == 0 ? ModContent.SPEAR : Items.IRON_AXE, null, Items.CHAINMAIL_HELMET, null, Items.LEATHER_LEGGINGS, Items.LEATHER_BOOTS, 0x2E5A30);
            double tx = -10 + (k - 14) * 4;
            routeAround(r, "w" + k, 0.3, tx, -5.4, 5.5, 4.5);
        }
        // and the rest of the garrison, twenty-five more, comes running up the south road to hold the wings
        for (int k = 20; k < 45; k++) {
            int j = k - 20, side = j % 2 == 0 ? -1 : 1, n = j / 2;
            r.actor("w" + k, "Wheel soldier", WHEEL_SOLDIER, side * (2 + n % 4), 0, 30 + n, 180)
                    .gear("w" + k, j % 3 == 0 ? ModContent.SPEAR : j % 3 == 1 ? Items.IRON_AXE : Items.IRON_SWORD, j % 4 == 0 ? Items.SHIELD : null, Items.CHAINMAIL_HELMET, null, Items.LEATHER_LEGGINGS, Items.LEATHER_BOOTS, 0x2E5A30);
            routeAround(r, "w" + k, 0.34, side * (8 + (n % 6) * 2.2), -9 + (n / 6) * 3.2, 5.5, 4.5);
        }
        r.use("headsman", false).move("headsman", 0.5, 1, -2.5, 10);
        r.waitT(36);
        r.say("Wheel serjeant", "Shields! Lock them! Let them come to us!", 45);
        // the Sons come on at a walk; the reserve splits to go round both ends of the wall, and the Marshal rides out in front of the line
        for (int k = 0; k < 12; k++) r.move("s" + k, -11 + k * 2 + (k % 2) * 0.6, 0, -24 - (k % 3) * 0.8, 50);
        for (int k = 0; k < 10; k++) { boolean west = k < 5; r.move("r" + k, west ? -22 + (k % 4) * 1.6 : 15 + (k % 4) * 1.6, 0, -30 - (k % 8 / 4) * 2.5, 60); }
        for (int g = 0; g < 5; g++) r.move("a" + g, -8 + g * 4, 0, -36, 50);
        r.move("horse", 0.5, 0, -21.5, 60);
        r.chaseFocus(0, 1, -10).waitT(50);
        // the archers loose over their own men's heads; the wall's shields go up and the arrows drum on them
        List<String> bows = new ArrayList<>();
        for (int g = 0; g < 5; g++) bows.add("a" + g);
        for (int g = 0; g < 5; g++) r.use("a" + g, true);
        r.waitT(14);
        r.then(x -> arrowsAt(x, bows, 0, -9, 14, 3));
        for (int i = 0; i < 7; i++) r.useOff("w" + ALIVE[i], true);
        r.waitT(30);
        r.sound(SoundEvents.ITEM_SHIELD_BLOCK, 0, 1.5, -10, 3f, 1.1f).sound(SoundEvents.ENTITY_ARROW_HIT, -4, 1.5, -8, 2f, 1f);
        r.kill("w12", null).waitT(4).kill("w16", null);
        for (int g = 0; g < 5; g++) r.use("a" + g, true);
        r.waitT(12).then(x -> arrowsAt(x, bows, 0, -8, 16, 3)).waitT(30);
        r.sound(SoundEvents.ITEM_SHIELD_BLOCK, 0, 1.5, -10, 3f, 0.9f).kill("w18", null);
        for (int g = 0; g < 5; g++) r.use("a" + g, false);
        // the charge: the front rank runs the last stretch and hits the wall; the reserve closes on both ends
        r.sound(SoundEvents.EVENT_RAID_HORN, 0, 4, -26, 4f, 1f);
        r.say("Lord Marshal Wystan", "For the Cross and St. George!", 30);
        for (int k = 0; k < 12; k++) r.move("s" + k, -9.6 + (k * 18.0 / 11) + (k % 2) * 0.3, 0, -11.3, 22 + (k % 3) * 2);
        for (int k = 0; k < 10; k++) { boolean west = k < 5; r.move("r" + k, west ? -14 - (k % 3) * 1.4 : 14 + (k % 3) * 1.4, 0, -14 + (k % 5) * 2, 40); }
        r.move("horse", 0.5, 0, -12.6, 20);   // he leads it, a length ahead of his men
        r.waitT(22);
        r.sound(SoundEvents.ENTITY_PLAYER_ATTACK_KNOCKBACK, -4, 1, -11, 3f, 0.6f).sound(SoundEvents.ITEM_SHIELD_BLOCK, 3, 1, -11, 3f, 0.6f).sound(SoundEvents.ENTITY_IRON_GOLEM_HURT, 0, 1, -11, 2f, 0.5f).shake(0.6f, 14);
        // the wall gives a step under the weight of it, and two of the front rank go down at once
        r.then(x -> { for (int i = 0; i < 7; i++) { String id = "w" + ALIVE[i]; Vec3d q = x.pos(id); x.goNow(id, q.x + (x.rng.nextDouble() - 0.5) * 0.6, 0, q.z + 1.0 + x.rng.nextDouble() * 0.8, 5, 0.12, false, true); } });
        r.waitT(4).kill("w0", "s0").waitT(3).kill("w6", "s7");
        for (int i = 0; i < 7; i++) r.useOff("w" + ALIVE[i], false);
        // then it is a press: every man for himself, the line bending, the Sons coming round the ends
        List<String> sons = new ArrayList<>(), wheel = new ArrayList<>();
        for (int k = 0; k < 12; k++) sons.add("s" + k);
        for (int k = 0; k < 10; k++) sons.add("r" + k);
        for (int i = 0; i < ALIVE.length; i++) wheel.add("w" + ALIVE[i]);
        for (int k = 14; k < 45; k++) wheel.add("w" + k);
        wheel.add("g0"); wheel.add("g1");   // the gaolers who fled the wyrm come back to fight
        Brawl melee = new Brawl(sons, wheel);
        melee.mortal.addAll(wheel);
        melee.mortal.add("s3"); melee.mortal.add("s8");
        melee.box = new double[]{5.5, 4.5};
        r.then(x -> { melee.hp.put("s3", 2); melee.hp.put("s8", 2); melee.start(x, 900); });
        r.waitT(60);
        r.waitT(50);
        // the Marshal rides down the east end of the line and spears the headsman as he comes off the scaffold
        r.move("headsman", 1.5, 0, -7.5, 30);
        r.then(x -> melee.busy.add("headsman"));
        r.move("horse", 3, 0, -8.5, 30);
        r.waitT(30);
        r.swing("marshal").kill("headsman", "marshal").use("marshal", true);
        r.waitT(50);
        // the magistrate runs for the tower; a Son breaks off and goes after him
        r.move("magistrate", 13.5, 0, -3.5, 60);
        r.then(x -> { melee.busy.add("s0"); routeNow(x, "s0", 0.26, new double[]{11.5, -6}, new double[]{12.5, -3.5}); });
        r.waitT(56);
        r.kill("magistrate", "s0").then(x -> melee.busy.remove("s0"));
        r.waitT(70);
        // the Wheel breaks: the serjeant calls the retreat and every man still standing runs for the woods, east and west
        r.then(x -> { melee.flee = new double[][]{{-70, 16}, {70, 24}}; melee.routed = true; });
        r.say("Wheel serjeant", "RETREAT!", 30);
        r.waitT(90);
        r.then(x -> { melee.on = false; for (String id : new String[]{"s3", "s8"}) if (melee.alive(x, id)) x.killNow(id, null); });
        // the Sons let them go; the last of the Wheel disappear into the trees
        r.then(x -> { for (String id : wheel) if (melee.alive(x, id)) { Vec3d p = x.pos(id); double side = p.x < 0 ? -1 : 1; x.goNow(id, side * 80, 0, p.z + 8, 140, 0, true, true); } });
        at(r, 140, x -> { for (String id : wheel) if (melee.alive(x, id)) x.removeNow(id); });
        r.use("marshal", false);
        // the field is theirs
        r.chase("marshal", 13, 18, 4, 8, 80).chaseFocus(0, 1, 22);
        r.mood(11200, 0.95f, 0x1C1C2838, 0.55f, 200);
        r.waitT(40);
        // the riders get down, and the grooms lead the horses over to stand by the tower
        List<String> riders = new ArrayList<>();
        for (int k = 0; k < 3; k++) riders.add("h" + k);
        for (int k = 0; k < 12; k++) riders.add("s" + k);
        for (int k = 0; k < 10; k++) riders.add("r" + k);
        for (int g = 0; g < 5; g++) riders.add("a" + g);
        r.dismountAll(riders, 28, 4).waitT(40);
        r.say("Lord Marshal Wystan", "The wyrm will come round again! Archers! The net!", 70);
        // the rings: every Son runs south into the field and forms round a kneeling archer
        List<String> ringMen = new ArrayList<>();
        for (int k : new int[]{0, 1, 2, 4, 5, 6, 7, 9, 10, 11}) ringMen.add("s" + k);
        for (int k = 0; k < 10; k++) ringMen.add("r" + k);
        for (int g = 0; g < 5; g++) {
            double[] c = ringCentre(g);
            routeAround(r, "a" + g, 0.34, c[0], c[1], 5.5, 4.5);
            for (int m = 0; m < 4; m++) {
                double ma = m * Math.PI * 2 / 4;
                routeAround(r, ringMen.get(g * 4 + m), 0.34, c[0] + Math.sin(ma) * 2, c[1] + Math.cos(ma) * 2, 5.5, 4.5);
            }
        }
        r.move("horse", -6, 0, 6, 80);
        r.chaseFocus(0, 0, 16).waitT(60);
        // cut: low beside the nearest ring, as its archer runs in and goes down on his knees
        double[] cA = ringCentre(0);
        r.cam(cA[0] + 3.6, 0.8, cA[1] - 3.2, cA[0], 0.9, cA[1], 0).waitT(90);
        for (int g = 0; g < 5; g++) { double[] c = ringCentre(g); r.faceTo("a" + g, c[0] * 2, c[1]).pose("a" + g, EntityPose.CROUCHING); }
        for (int g = 0; g < 5; g++) for (int m = 0; m < 4; m++) { double[] c = ringCentre(g); double ma = m * Math.PI * 2 / 4; r.faceTo(ringMen.get(g * 4 + m), c[0] + Math.sin(ma) * 9, c[1] + Math.cos(ma) * 9); }
        // the archers pray hard, heads bobbing over their bows
        r.every(120, x -> { for (int g = 0; g < 5; g++) { Entity a = x.actors.get("a" + g); if (a != null) { a.setPitch(25 + (float) (Math.sin(x.t * 0.45 + g) * 22)); a.setHeadYaw(a.getYaw()); } } });
        r.cam(cA[0] + 2.2, 0.9, cA[1] - 2.0, cA[0], 0.7, cA[1], 0);
        r.cam(cA[0] + 2.0, 0.9, cA[1] - 2.3, cA[0], 0.7, cA[1], 90);   // a slow creep in
        r.say("Archer", "Lord of hosts, who taught my hands to war: steady them now. Let not one arrow fly astray.", 90);
        // the wyrm comes back from the west
        r.dragon("dragon2", -130, 30, 26, 90);
        // cut: wide and low from the south, the whole field, the rings and the sky the wyrm comes back through
        r.cam(8, 0.4, 58, -5, 10, 25, 0);
        r.cam(6, 0.4, 56, -3, 11, 25, 200);   // a slow drift while it comes
        r.sound(SoundEvents.ENTITY_ENDER_DRAGON_GROWL, -60, 20, 26, 5f, 0.7f);
        r.move("dragon2", -14, 18.5, 26, 80);
        r.waitT(36);
        for (int g = 0; g < 5; g++) r.pose("a" + g, EntityPose.STANDING).use("a" + g, true);
        List<Vec3d> archers = new ArrayList<>();
        for (int g = 0; g < 5; g++) { double[] c = ringCentre(g); archers.add(new Vec3d(c[0], 0, c[1])); }
        r.netSpawn(0, 1.2, 26, archers);
        r.waitT(28);
        // the volley carries the net up, and it opens across the sky
        for (int g = 0; g < 5; g++) r.use("a" + g, false);
        r.volley("a0", "a1", "a2", "a3", "a4");
        r.net(0, 18.5, 26, 1.0, 0, 14);
        r.waitT(14);
        r.waitT(16);
        r.move("dragon2", 0, 18, 26, 14, 0, false).waitT(12);
        // straight into it: the net folds round the wyrm, and both come down
        r.sound(SoundEvents.ENTITY_ENDER_DRAGON_HURT, 0, 16, 26, 5f, 0.6f).sound(SoundEvents.BLOCK_CHAIN_PLACE, 0, 17, 26, 4f, 0.6f);
        r.silence("dragon2");   // wrapped in chain, its wings no longer beat
        r.net(0, 20, 26, 0.7, 5, 6).waitT(6);
        r.move("dragon2", 0, 1, 24, 20, 0, false);
        r.net(0, 6.5, 24, 0.85, 6, 20);
        r.waitT(20);
        r.boom(0, 1, 24, 5f).shake(1.5f, 30)
                .then(x -> { x.fx(ParticleTypes.CLOUD, 0, 1, 24, 80, 7, 1, 7, 0.12); x.snd(SoundEvents.BLOCK_ANVIL_LAND, 0, 1, 24, 4f, 0.5f); });
        List<Vec3d> stakes = new ArrayList<>();
        for (int g = 0; g < 5; g++) { double ga = g * Math.PI * 2 / 5; stakes.add(new Vec3d(Math.sin(ga) * 11.5, 0, 24 - Math.cos(ga) * 11.5)); }
        r.stake(stakes, 30);
        r.waitT(24);
        // cut back to the Marshal: he gets down to finish it on foot
        r.chase("marshal", 9, 10, 3, 3, 1).chaseFocus(0, 2, 24);
        r.dismount("marshal", -5, 0, 8);
        r.move("horse", 24, 0, 10, 120);   // his horse goes to stand with the others by the tower
        r.chaseFocus(0, 2, 24).waitT(60);
        r.chase("marshal", 10, 7, 3, 2, 90).chaseFocusOn("dragon2");
        // the rings close round the wyrm, swords out
        r.then(x -> {
            int n = 0;
            List<String> all = new ArrayList<>(ringMen);
            for (int g = 0; g < 5; g++) all.add("a" + g);
            for (String id : all) {
                double ang = (n++) * Math.PI * 2 / all.size() + 0.3;
                double tx = Math.sin(ang) * 22, tz = 24 + Math.cos(ang) * 22;   // ten blocks back from the net's edge
                if (tz < 12 && Math.abs(tx) < 7) tx += tx < 0 ? -7 : 7;   // leave the Marshal's lane to the head clear
                routeNow(x, id, 0.12, new double[]{tx, tz});
            }
        });
        r.chaseFocus(0, 2, 24);
        final boolean[] wyrmDead = {false};
        r.every(1600, x -> {
            var d = x.actors.get("dragon2");
            if (d == null || wyrmDead[0]) return;   // dead: no more thrashing or growls
            { float y = (float) (Math.sin(x.t * 0.06) * 4); d.setYaw(y); d.setBodyYaw(y); }   // a slow strain against the chain, side to side
            if (x.t % 70 == 0) x.snd(SoundEvents.ENTITY_ENDER_DRAGON_GROWL, 0, 2, 19, 2f, 1.4f);
        });
        r.waitT(70);
        r.then(x -> { for (String id : ringMen) x.faceNow(x.actors.get(id), x.actors.get("dragon2")); for (int g = 0; g < 5; g++) x.faceNow(x.actors.get("a" + g), x.actors.get("dragon2")); });
        r.chaseFocus(0.5, 2.6, 19);
        r.say("", "(Pinned under the chain, the wyrm can't lift its head more than a few inches.)", 70);
        // the tower shield, set down before the jaws
        r.hold("marshal", ModContent.TOWER_SHIELD);
        r.chaseFocus(0.5, 1.5, 7.2);
        r.move("marshal", 0.5, 0, 6.5, 70).waitT(70).face("marshal", 0);
        r.hold("marshal", null);
        prop(r, "shield", ModContent.TOWER_SHIELD, 0.5, 1.5, 7.2, yawQ(0), 2.6f, false);
        r.sound(SoundEvents.ITEM_ARMOR_EQUIP_IRON.value(), 0.5, 1, 7.2, 2f, 0.6f);
        r.pose("marshal", EntityPose.CROUCHING);
        r.chaseFocus(0.5, 1.6, 7.2);
        r.say("Lord Marshal Wystan", "Lord, you were a shield to David and a wall to Daniel. Be one now to your servant.", 80);
        // the wyrm breathes on the shield; it heats red, then white
        r.sound(SoundEvents.ENTITY_ENDER_DRAGON_SHOOT, 0.5, 2, 17.5, 4f, 0.6f);
        r.every(170, x -> {
            for (int k = 0; k < 5; k++) { double f = x.rng.nextDouble(); x.fx(ParticleTypes.FLAME, 0.5, 1.3 + x.rng.nextDouble() * 0.8, 17.4 - f * 9.8, 2, 0.3, 0.3, 0.1, 0.02); }
            x.fx(ParticleTypes.DRAGON_BREATH, 0.5, 1.5, 9.0, 5, 0.6, 0.7, 0.2, 0.02);
            if (x.t % 3 == 0) { x.fx(ParticleTypes.LAVA, 0.5, 1.8, 7.4, 1, 0.6, 0.7, 0.05, 0); x.fx(ParticleTypes.LARGE_SMOKE, 0.5, 3.6, 7.4, 1, 0.6, 0.2, 0.1, 0.02); }
            if (x.t % 20 == 0) x.snd(SoundEvents.BLOCK_FIRE_AMBIENT, 0.5, 1.5, 7.2, 3f, 0.6f);
        });
        r.chaseFocus(0.5, 1.6, 9.5).waitT(45);
        r.reitem("shield", ModContent.TOWER_SHIELD_HOT, true).sound(SoundEvents.BLOCK_LAVA_POP, 0.5, 1.5, 7.2, 2f, 0.8f).waitT(55);
        r.reitem("shield", ModContent.TOWER_SHIELD_WHITE_HOT, true).sound(SoundEvents.BLOCK_LAVA_POP, 0.5, 1.5, 7.2, 2f, 1.2f);
        r.chaseFocus(0.5, 1.6, 12).waitT(50);
        // the leap: spear in hand, over the shield, a run in under the chain, and up onto the wyrm's head
        r.pose("marshal", EntityPose.STANDING).hold("marshal", ModContent.SPEAR);
        // where the head really lies: the wyrm's own head part, read as it lies in the chain
        double[] hd = {0.5, HEAD_TOP, 17.4};
        r.then(x -> {
            if (x.actors.get("dragon2") instanceof net.minecraft.entity.boss.dragon.EnderDragonEntity d) {
                // the head lies six and a half blocks out along its facing, as the game places it; its top is a block and a half up (drawn half again as big)
                double yr = Math.toRadians(d.getYaw());
                hd[0] = d.getX() - x.o.getX() + Math.sin(yr) * 6.5; hd[1] = d.getY() - x.o.getY() + 1.3; hd[2] = d.getZ() - x.o.getZ() - Math.cos(yr) * 6.5;
            }
            SaintsAndSins.LOG.info("Marshal lands on the wyrm's head at {} {} {}", hd[0], hd[1], hd[2]);
            x.chaseFocus = new Vec3d(hd[0], hd[1], hd[2]); x.chaseFocusId = null;
        });
        r.go("marshal", 0.5, 0, 9.4, 14, 1.8, true, false).waitT(14);
        // a run in to the side of the head, then a jump up onto it
        r.then(x -> { double dx = hd[0] - 0.5, dz = hd[2] - 9.4, h = Math.max(0.01, Math.hypot(dx, dz)); x.goNow("marshal", hd[0] - dx / h * 2.2, 0, hd[2] - dz / h * 2.2, 22, 0, true, true); }).waitT(22);
        r.use("marshal", true);
        r.then(x -> x.goNow("marshal", hd[0], hd[1], hd[2], 14, 2.4, true, false)).waitT(16);
        // standing on its head, he drives the spear down into the neck behind it
        r.use("marshal", false).swing("marshal")
                .then(x -> { x.snd(SoundEvents.ENTITY_PLAYER_ATTACK_CRIT, hd[0], hd[1], hd[2] + 1.5, 3f, 0.7f); x.snd(SoundEvents.ENTITY_ENDER_DRAGON_HURT, hd[0], hd[1], hd[2] + 1.5, 5f, 0.4f);
                    x.fx(ParticleTypes.CRIT, hd[0], hd[1] - 0.3, hd[2] + 1.5, 40, 0.6, 0.6, 0.6, 0.4); x.fx(dust(0x6A0A0A, 1.6f), hd[0], hd[1] - 0.4, hd[2] + 1.5, 30, 0.4, 0.4, 0.4, 0); x.hurtNow(x.actors.get("dragon2")); })
                .shake(1f, 20);
        r.hold("marshal", null);
        prop(r, "spear", ModContent.SPEAR, 0.6, HEAD_TOP + 0.1, 19.6, new Quaternionf().rotationX((float) Math.toRadians(165)), 1.0f, false);
        r.then(x -> { Entity s = x.actors.get("spear"); if (s != null) s.refreshPositionAndAngles(x.o.getX() + hd[0] + 0.1, x.o.getY() + hd[1] + 0.1, x.o.getZ() + hd[2] + 1.4, 0, 0); });
        r.sound(SoundEvents.ENTITY_ENDER_DRAGON_DEATH, 0, 3, 22, 1.2f, 1.6f).cut("dragon2", 4).silence("dragon2");
        r.then(x -> wyrmDead[0] = true);
        r.move("dragon2", 0, 0.4, 24, 30, 0, false);   // the body slumps into the chain
        r.then(x -> { x.effects.removeIf(e -> e.tied == null && e.until - x.t > 1000); });
        r.remove("shield");
        r.then(x -> x.chaseFocus = new Vec3d(hd[0], hd[1], hd[2] + 1)).waitT(40);
        // it takes a long while: he draws his sword and hacks the head from the neck, then the left claw
        r.go("marshal", 2.4, 0, 18.2, 14, 1.2, true, false).waitT(16).faceTo("marshal", 0.5, 19).hold("marshal", Items.IRON_SWORD);
        r.chaseFocus(1.0, 1.8, 19);
        for (int k = 0; k < 6; k++) r.swing("marshal").sound(SoundEvents.ENTITY_PLAYER_ATTACK_STRONG, 1, 2, 19, 1.5f, 0.6f + k * 0.04f)
                .then(x -> x.fx(dust(0x5A0A0A, 1.4f), 1.0, 2.0, 19.0, 10, 0.3, 0.3, 0.3, 0)).waitT(12);
        r.fade(0.55f, 15).waitT(15).fade(0, 15);
        for (int k = 0; k < 5; k++) r.swing("marshal").sound(SoundEvents.ENTITY_PLAYER_ATTACK_STRONG, 1, 2, 19, 1.5f, 0.6f)
                .then(x -> x.fx(dust(0x5A0A0A, 1.4f), 1.0, 2.0, 19.0, 10, 0.3, 0.3, 0.3, 0)).waitT(12);
        r.cut("dragon2", 1 | 4).remove("spear");
        prop(r, "head", Items.DRAGON_HEAD, 2.2, 0.9, 16.8, yawQ(200).rotateZ(0.35f), 1.5f, false);
        r.sound(SoundEvents.BLOCK_ANVIL_LAND, 2, 0.5, 17, 1.5f, 0.4f).then(x -> x.fx(ParticleTypes.CLOUD, 2, 0.5, 17, 12, 0.8, 0.2, 0.8, 0.02));
        r.waitT(30);
        r.go("marshal", -3.0, 0, 20.4, 30, 0, true, true).waitT(30).faceTo("marshal", -4.5, 21.5);
        r.chaseFocus(-4.5, 0.8, 21.5);
        r.fade(0.55f, 10).waitT(10).fade(0, 10);
        for (int k = 0; k < 5; k++) r.swing("marshal").sound(SoundEvents.ENTITY_PLAYER_ATTACK_STRONG, -4, 1, 21, 1.5f, 0.7f)
                .then(x -> x.fx(dust(0x5A0A0A, 1.4f), -4.2, 0.9, 21.4, 10, 0.3, 0.3, 0.3, 0)).waitT(12);
        r.cut("dragon2", 1 | 2 | 4);
        prop(r, "claw", ModContent.WYRM_CLAW, -4.8, 0.5, 19.6, yawQ(70), 2.4f, false);
        r.sound(SoundEvents.BLOCK_ANVIL_LAND, -4.8, 0.5, 19.6, 1.2f, 0.5f).waitT(20);
        r.hold("marshal", ModContent.SPEAR);
        // the cheer
        r.chaseFocus(1, 1.8, 15);
        r.then(x -> {
            for (String id : ringMen) { if (x.actors.get(id) instanceof net.minecraft.entity.mob.MobEntity m) m.swingHand(net.minecraft.util.Hand.MAIN_HAND); }
            for (String id : ringMen) if (x.rng.nextInt(2) == 0) later(x, 1 + x.rng.nextInt(20), y -> { Vec3d q = y.pos(id); y.goNow(id, q.x, q.y, q.z, 8, 0.7, false, true); });
        });
        r.sound(SoundEvents.ENTITY_VILLAGER_CELEBRATE, -5, 1, 20, 3f, 0.8f).sound(SoundEvents.ENTITY_VILLAGER_CELEBRATE, 5, 1, 28, 3f, 0.9f);
        r.mood(11900, 0.45f, 0x16FF9840, 0.3f, 160);   // the cloud breaks and the low sun comes through
        r.say("Sons of St. George", "St. George! St. George! For the Cross and St. George!", 70);
        // three archers carry crosses out and drive them into the earth around the carcass
        int[][] crosses = {{14, 24}, {-8, 35}, {-9, 12}};
        for (int c = 0; c < 3; c++) {
            String a = "a" + (c * 2);
            r.hold(a, ModContent.GRAVE_CROSS);
            int cx = crosses[c][0], cz = crosses[c][1];
            r.then(x -> routeNow(x, a, 0.12, new double[]{cx + 0.5, cz + 1.6}));
        }
        r.chaseFocus(0, 1, 24).waitT(80);
        for (int c = 0; c < 3; c++) {
            String a = "a" + (c * 2);
            int cx = crosses[c][0], cz = crosses[c][1];
            r.faceTo(a, cx + 0.5, cz).swing(a).hold(a, null).build(s -> s.cross(cx, cz))
                    .sound(SoundEvents.BLOCK_WOOD_PLACE, cx, 1, cz, 2f, 0.6f).sound(SoundEvents.BLOCK_ROOTED_DIRT_PLACE, cx, 0, cz, 2f, 0.7f)
                    .then(x -> x.fx(ParticleTypes.CLOUD, cx + 0.5, 0.3, cz + 0.5, 6, 0.4, 0.1, 0.4, 0.01)).waitT(14);
        }
        r.waitT(20);
        // only now, the wyrm dead, does the Marshal look back at the scaffold, and see someone lying under the boards
        r.chase("marshal", 8, 10, 2.5, 3, 60).chaseFocus(-2, 0.3, 0.5);
        r.go("marshal", -2.5, 0, 7.2, 90, 0, true, true).waitT(90).faceTo("marshal", -2.2, 0.5);
        r.chaseFocusOn("you").waitT(15);
        r.pose("marshal", EntityPose.CROUCHING);
        r.cam(-2.5, 0.6, 5.0, -2.1, 0.3, 0.5, 0).waitT(20);
        r.say("Lord Marshal Wystan", "You there! Under the boards. Come out where I can see you.", 60);
        // you crawl out on your belly and get up before him
        r.pose("marshal", EntityPose.STANDING);
        r.face("you", 0).move("you", -2.5, 0, 4.5, 45);
        r.cam(-5.0, 1.4, 6.5, -2.5, 0.6, 3.5, 0).waitT(45);
        r.pose("you", EntityPose.STANDING).faceTo("you", -2.5, 7.2);
        r.povOn("marshal", 1.6, 25).waitT(20);
        r.say("Lord Marshal Wystan", "Pray tell, how did you survive the slaughter of your vile brothers?");
        String[] opts = {"What the hell are you talking about? They were about to kill me!",
                "No, I'm not one of them! They were going to hang me! I'm just an innocent pilgrim, I swear!"};
        r.choice("The Marshal takes you for one of the Wheel.", opts);
        r.camOn("you", 0, 1.65, 1.4, 1.6, 0).sayChoice(opts);
        r.povOn("marshal", 1.6, 20);
        r.say("Lord Marshal Wystan", "I sincerely apologize for leveling such a vile insult at you.", 70);
        r.say("Lord Marshal Wystan", "If The Wheel hates you, surely you are kin to us, and I welcome you as I would any other.");
        // he goes back to his men; you, close on your face as it sinks in, then round over your shoulder to the whole host about the carcass
        r.go("marshal", 1.5, 0, 15, 70, 0, true, true);
        r.faceTo("you", 0, 24);
        r.cam(-2.36, 1.62, 5.7, -2.5, 1.55, 4.5, 0).waitT(60);
        r.cam(-4.3, 1.8, 5.45, -2.5, 1.5, 4.5, 90).waitT(85);
        r.cam(-3.25, 2.3, 3.1, 0, 1.0, 22, 120).waitT(130);
        // the Marshal raises his spear, and the cheering stops
        r.face("marshal", 180);
        r.camOn("marshal", -2.5, 1.8, -3.0, 2.2, 0);
        r.use("marshal", true).waitT(40);
        r.say("Lord Marshal Wystan", "Let us give thanks to the Lord, for all our victories are from him.", 80);
        r.use("marshal", false);
        r.then(x -> {
            int n = 0;
            for (String id : ringMen) { int d = n++ * 2; later(x, 1 + d, y -> { Entity e = y.actors.get(id); if (e != null) e.setPose(EntityPose.CROUCHING); }); }
            for (int g = 0; g < 5; g++) { String id = "a" + g; later(x, 4 + g * 3, y -> { Entity e = y.actors.get(id); if (e != null) e.setPose(EntityPose.CROUCHING); }); }
            for (int k = 0; k < 3; k++) { String id = "h" + k; Entity e = x.actors.get(id); if (e != null) e.setPose(EntityPose.CROUCHING); }
        });
        r.cam(-3.25, 2.3, 3.1, 0, 1.0, 20, 0).waitT(40);
        r.pose("marshal", EntityPose.CROUCHING).pose("you", EntityPose.CROUCHING).waitT(60).pose("marshal", EntityPose.STANDING).pose("you", EntityPose.STANDING);
        // he sends you on
        r.faceTo("marshal", -2.5, 4.5).faceTo("you", 1.5, 15);
        r.povOn("marshal", 1.6, 30);
        r.say("Lord Marshal Wystan", "Sir Osric! This one rides back to camp with us. See them fed, and see them to General Aelfred.");
        r.say("Sir Osric", "At once, my lord. Up with you, friend. You'll ride behind me.", 60);
        r.fade(1, 40).waitT(45).card("Holy Cross camp, the Sons' fort in Valle Crucis, on Aquillar land", 70).waitT(60).then(Run::finish);
    }

    static void scaffold(Stage s) {
        s.ground(46, 30, B(Blocks.GRASS_BLOCK));
        s.meadow(44, 900, 5);
        // the gallows platform, raised one block on posts: a crawlspace under it, too low to stand in
        s.fill(-4, 1, -3, 4, 1, 3, B(Blocks.SPRUCE_PLANKS));
        for (int[] c : new int[][]{{-4, -3}, {4, -3}, {-4, 3}, {4, 3}, {0, -3}, {0, 3}}) s.fill(c[0], 0, c[1], c[0], 1, c[1], B(Blocks.SPRUCE_LOG));
        var stair = Blocks.SPRUCE_STAIRS.getDefaultState().with(Properties.HORIZONTAL_FACING, net.minecraft.util.math.Direction.NORTH);
        for (int k = 0; k < 2; k++) s.fill(-1, k, 5 - k, 1, k, 5 - k, stair);
        // the gallows: two posts, a beam, and the rope hanging over the trap
        s.fill(-2, 2, 0, -2, 5, 0, B(Blocks.DARK_OAK_LOG));
        s.fill(2, 2, 0, 2, 5, 0, B(Blocks.DARK_OAK_LOG));
        s.fill(-2, 6, 0, 2, 6, 0, Blocks.DARK_OAK_LOG.getDefaultState().with(Properties.AXIS, net.minecraft.util.math.Direction.Axis.X));
        s.fill(-1, 4, 0, -1, 5, 0, B(Blocks.CHAIN));   // two ropes: one for the man before you, one for you
        s.fill(1, 4, 0, 1, 5, 0, B(Blocks.CHAIN));
        // the Wheel's watchtower to the east, with its banners
        s.fill(14, 0, -6, 19, 14, -1, B(Blocks.STONE_BRICKS));
        s.fill(15, 0, -5, 18, 13, -2, B(Blocks.AIR));
        s.fill(14, 0, -4, 14, 2, -3, B(Blocks.AIR));
        for (int i = 14; i <= 19; i += 2) { s.set(i, 15, -6, B(Blocks.STONE_BRICKS)); s.set(i, 15, -1, B(Blocks.STONE_BRICKS)); }
        s.fill(14, 8, -7, 14, 13, -7, B(Blocks.GREEN_WOOL)); s.fill(19, 8, -7, 19, 13, -7, B(Blocks.PURPLE_WOOL));
        // the road north, over the hill
        for (int z = -90; z <= -4; z++) for (int x = -2; x <= 2; x++) {
            int y = s.top(x, z);
            s.set(x, y, z, B(Blocks.COARSE_DIRT)); s.set(x, y + 1, z, B(Blocks.AIR));
        }
    }

    // ================================================================== The Wheel: a childhood, and a calling

    static void wheel(Run r) {
        String mother = L("abraham", 1, 2, 1, 3, 1, 0, 8, 1, 1, 1), father = L("roman", 2, 1, 0, 1, 1, 2, 6, 1, 0, 2);
        String motherOld = L("abraham", 1, 3, 1, 3, 6, 0, 8, 1, 1, 1), fatherOld = L("roman", 2, 3, 0, 1, 6, 3, 6, 1, 0, 2);
        r.fade(1, 0).stage(0, 0).build(Scripts::nursery).mood(12900, 0.4f, 0x1CFF7A30, 0.55f, 0);
        r.actor("baby", "", Creation.skinOf(r.p), 0.5, 0.75, 1.5, 0).scale("baby", 0.32).pose("baby", EntityPose.SLEEPING);
        r.actor("mother", "Mother", mother, -1.0, 0, 1.5, -90).pose("mother", EntityPose.CROUCHING);
        r.actor("father", "Father", father, 2.0, 0, 1.5, 90).pose("father", EntityPose.CROUCHING);
        r.cam(0.5, 2.6, -1.5, 0.5, 0.6, 1.5, 0).fade(0, 100);
        r.every(800, x -> { if (x.t % 6 == 0) x.fx(ParticleTypes.SMOKE, 0.5, 2.6, 4.5, 1, 0.05, 0.05, 0.05, 0); });
        r.waitT(30);
        r.say("Father", "Elders of root and fire, who keep the old dragons' long sleep: watch over this little one.");
        r.say("Mother", "Let the Wheel turn gently for our child. Let it turn slow.");
        r.cam(-2.5, 2.2, -1.5, 0.5, 0.8, 1.5, 140);
        r.say("Father", "Look. Look how the little hand holds on. Strong already.");
        r.waitT(40).fade(1, 70).waitT(75).card("Six years later", 80).mood(17600, 0.7f, 0x1E5A2010, 0.6f, 0).waitT(80);
        // the bombardment
        r.remove("baby").pose("mother", EntityPose.STANDING).pose("father", EntityPose.STANDING);
        r.actor("child", "", Creation.skinOf(r.p), 0.5, 0, 1.5, 180).scale("child", 0.55);
        r.fly("mother", -2.5, 0, -0.5, 2).fly("father", 2.5, 0, 0.5, 2);
        r.cam(0.5, 2.4, -3.2, 0.5, 1, 1.5, 0).fade(0, 40).waitT(30);
        r.every(520, x -> {
            if (x.t % 23 != 0) return;
            double bx = x.rng.nextDouble() * 50 - 25, bz = -14 - x.rng.nextDouble() * 20;
            x.fx(ParticleTypes.EXPLOSION, bx, 4, bz, 3, 2, 2, 2, 0);
            x.fx(ParticleTypes.LARGE_SMOKE, bx, 5, bz, 10, 2, 3, 2, 0.02);
            x.snd(SoundEvents.ENTITY_GENERIC_EXPLODE, bx, 4, bz, 3f, 0.7f);
        });
        r.boom(4.5, 5, -12, 4f).shake(0.6f, 20).waitT(10);
        r.faceTo("father", 0.5, -12);
        r.say("Father", "Cannon. Aquillar cannon, on the hill. Down! Everybody down below, now!", 70);
        // the mother scoops the child up onto her hip and they run for the cellar hatch
        r.move("mother", 0.0, 0, 1.0, 24).waitT(24).faceTo("mother", 0.5, 1.5).swing("mother").waitT(6);
        r.carry("child", "mother", 400);
        r.cam(4, 2.2, 5.5, -1, 1.2, 2.5, 20);
        r.move("father", -2.5, 0, 3.5, 36).move("mother", -2.0, 0, 3.0, 44).waitT(46);
        r.boom(-6.5, 6, -10, 4f).shake(1f, 20);
        r.fade(1, 20).waitT(25);
        r.remove("child").remove("mother").remove("father");
        // the cellar
        r.stage(120, 0).build(Scripts::cellar);
        r.actor("mother", "Mother", mother, -0.5, 0, 0.5, 90).pose("mother", EntityPose.CROUCHING);
        r.actor("child", "", Creation.skinOf(r.p), -1.5, 0.1, 0.5, 0).scale("child", 0.55).pose("child", EntityPose.SLEEPING);
        r.actor("father", "Father", father, 1.5, 0, -1.5, 180);
        r.cam(2.5, 1.8, 2.5, -1, 0.5, 0.5, 0).fade(0, 50);
        r.every(1400, x -> {
            if (x.t % 37 == 0) { x.snd(SoundEvents.ENTITY_GENERIC_EXPLODE, 0, 8, -10, 0.8f, 0.5f); x.fx(ParticleTypes.ASH, 0, 2.6, 0, 30, 2.5, 0.1, 2.5, 0); x.fx(ParticleTypes.WHITE_ASH, 0, 2.7, 0, 20, 2.5, 0.05, 2.5, 0); x.snd(SoundEvents.BLOCK_GRAVEL_FALL, 0, 2.7, 0, 0.6f, 0.6f); }
        });
        r.every(1400, x -> { if (x.t % 7 == 0) { Entity c = x.actors.get("child"); if (c != null) { c.setYaw(c.getYaw() + (x.rng.nextBoolean() ? 4 : -4)); } } });
        r.say("", "(You're shaking. You can't stop crying. Every boom brings dust down out of the beams.)", 90);
        r.say("Mother", "Shh. Shh. Here. Put your head down. I'll sing you the old one.");
        r.cam(1.2, 1.2, 2.2, -1.2, 0.5, 0.5, 120);
        r.say("Mother", "♪ Hush now, the bells are only thunder, ♪", 80);
        r.say("Mother", "♪ hush now, the roots will hold the stone; ♪", 80);
        r.say("Mother", "♪ the old ones are sleeping down under, ♪", 80);
        r.say("Mother", "♪ and none of us sleeps here alone. ♪", 90);
        r.cam(0.5, 1.4, 2.5, -1.5, 0.3, 0.5, 80);
        r.say("Father", "(softly) Asleep. Thank the Elders.", 70);
        r.fade(1, 90).waitT(100);
        r.remove("child").remove("mother").remove("father");
        // morning: the ruin
        r.stage(240, 0).build(Scripts::ruin).mood(23650, 0.9f, 0x1A3A4A5C, 0.5f, 0);
        r.actor("father", "Father", father, -0.5, -4, 3.5, 180);
        r.actor("mother", "Mother", mother, -0.5, -4, 4.6, 180);
        r.actor("child", "", Creation.skinOf(r.p), -0.5, -4, 4.6, 180).scale("child", 0.55).carry("child", "mother", 2000);
        r.every(1800, x -> { if (x.t % 3 == 0) { x.fx(ParticleTypes.CAMPFIRE_COSY_SMOKE, 4.5, 2, -3.5, 1, 1, 0.3, 1, 0.01); x.fx(ParticleTypes.CAMPFIRE_COSY_SMOKE, -16, 12, -30, 1, 2, 1, 2, 0.01); x.fx(ParticleTypes.CAMPFIRE_COSY_SMOKE, 12, 14, -38, 1, 2, 1, 2, 0.01); } });
        // the father heaves the cellar hatch open; they climb out
        r.cam(3, 2.4, 6.5, -1, 0.5, 3.5, 0).fade(0, 70).waitT(20);
        r.then(x -> new Stage(x.w, x.o).set(-1, -1, 3, B(Blocks.AIR))).sound(SoundEvents.BLOCK_WOODEN_TRAPDOOR_OPEN, -1, 0, 3, 1.5f, 0.7f);
        r.fly("father", -0.5, 0, 3.5, 40).waitT(40).move("father", -0.5, 0, 1.0, 30).waitT(10);
        r.fly("mother", -0.5, -4, 3.5, 10).waitT(10).fly("mother", -0.5, 0, 3.5, 50).waitT(50).move("mother", -1.0, 0, 2.0, 30).waitT(30);
        r.then(x -> new Stage(x.w, x.o).set(-1, -1, 3, Blocks.SPRUCE_TRAPDOOR.getDefaultState().with(Properties.OPEN, true)));
        r.move("father", 0.5, 0, -1.5, 50).move("mother", -1.5, 0, -0.5, 60).waitT(60);
        r.cam(-2, 5.5, 3, 0, 6, -30, 70).waitT(20);
        r.say("", "(The house is gone. Beyond it, the city's gold and green domes stand broken against the smoke.)", 110);
        r.faceTo("mother", 0.5, -1.5);
        r.cam(1.5, 2, -3.5, -1.5, 1.6, -0.5, 30);
        r.then(x -> { if (x.actors.get("mother") instanceof net.minecraft.entity.mob.MobEntity m) m.setPose(EntityPose.CROUCHING); });
        r.every(80, x -> { if (x.t % 16 == 0) x.snd(SoundEvents.ENTITY_VILLAGER_HURT, -1.5, 1.6, -0.5, 0.5f, 1.4f); });
        r.say("", "(Your mother is sobbing.)", 60);
        r.cam(2.5, 2, -3.5, -0.5, 1.6, -1, 30);
        r.say("Father", "It's time to leave. We aren't safe here anymore.", 80);
        r.fade(1, 70).waitT(75).card("Years later: the Elk River road", 90).waitT(80);
        r.remove("child").remove("mother").remove("father");
        // the gate of Banner Elk
        r.stage(400, 0).build(Scripts::cityGate).mood(11400, 0.45f, 0x14FFAA55, 0.3f, 0);
        r.actor("father", "Father", fatherOld, 1.5, 0, 26.5, 180);
        r.actor("mother", "Mother", motherOld, -0.5, 0, 27.5, 180);
        r.you(0.5, 0, 28.5, 180);
        for (int k = 0; k < 5; k++)
            r.actor("ref" + k, "Refugee", L(k % 2 == 0 ? "roman" : "abraham", k % 5, 3, k % 6, 1 + k % 3, k % 8, k % 4, k % 10, 1, k % 2, 1), -5 + k * 2.5, 0, 31 + k % 2 * 2, 180);
        int[][] folk = {{-14, -8}, {-5, -9}, {6, -8}, {16, -9}, {-12, -16}, {0, -15}, {9, -12}, {-18, -22}, {18, -23}};
        for (int k = 0; k < folk.length; k++)
            r.actor("folk" + k, "Townsfolk", L(k % 3 == 0 ? "nephilim" : k % 3 == 1 ? "roman" : "abraham", k % 5, k % 4, k % 6, 1 + k % 5, k % 8, k % 4, (k * 3) % 10, (k + 2) % 10, k % 2, k % 4), folk[k][0], 0, folk[k][1], k * 40);
        r.every(4000, x -> {
            if (x.t % 30 != 0) return;
            String id = "folk" + x.rng.nextInt(9);
            Vec3d q = x.pos(id);
            if (x.actors.get(id) == null || x.tweens.stream().anyMatch(tw -> tw.e() == x.actors.get(id))) return;
            double nx = Math.max(-20, Math.min(20, q.x + x.rng.nextDouble() * 8 - 4)), nz = Math.max(-24, Math.min(-7, q.z + x.rng.nextDouble() * 8 - 4));
            if (Math.abs(nx - 10.5) < 3 && nz < -14) nx -= 6;
            x.goNow(id, nx, 0, nz, 90, 0, true, true);
        });
        r.cam(8, 5, 36, 0.5, 5, 4, 0).fade(0, 90);
        r.move("father", 1.5, 0, 8.5, 200).move("mother", -0.5, 0, 9.5, 200).move("you", 0.5, 0, 10.5, 200);
        for (int k = 0; k < 5; k++) r.move("ref" + k, -5 + k * 2.5, 0, 12 + k, 200);
        r.cam(5, 3, 16, 0.5, 4, 2, 200).waitT(200);
        r.faceTo("father", 0.5, 10.5).faceTo("mother", 0.5, 10.5).faceTo("you", 1, 9);
        r.cam(3.5, 2.2, 12.5, 0.5, 1.7, 9.5, 30);
        r.say("Father", "Banner Elk. The Elders' own city. They promised room for everyone who kept the old ways. Well. Here we are.");
        r.say("Mother", "We'll set the new house to rights. Go on into the city, love, and find yourself some work. You'll do well here. I know it.");
        for (int k = 0; k < 5; k++) r.move("ref" + k, -5 + k * 2.5, 0, -6 - k * 2, 260);
        r.move("father", 1.5, 0, -12.5, 220).move("mother", -0.5, 0, -12.5, 220).waitT(40);
        // through the gate and into the market
        r.move("you", 0.5, 0, -4.5, 150).follow("you", 3.5, 2.4, 5, 150).waitT(150);
        r.cam(-6, 3.2, -1, -6, 1.5, -12, 50).waitT(40);
        // the hooded man, walking against the crowd; no one looks at him
        r.actor("hooded", "A hooded man", L("greek", 0, 1, 5, 6, 0, 0, 3, 3, 0, 1), -16.5, 0, -10.5, -90).shimmer("hooded", 3000);
        r.move("hooded", 3.5, 0, -10.5, 260);
        r.cam(3.5, 2.2, -2, -8, 1.6, -10.5, 60).waitT(40);
        r.follow("hooded", 2.5, 1.0, 4.5, 120).waitT(120);
        r.cam(3.2, 2.9, -1.0, 3.0, 1.6, -10.5, 40).waitT(40);
        r.say("", "(A man in a deep hood walks through the crowd. Nobody else seems to see him. You feel, very strongly, that you must follow.)", 120);
        String[] opts = {"Follow him."};
        r.choice("The hooded man turns down an alley.", opts);
        r.mood(12300, 0.55f, 0x1A402850, 0.5f, 400);   // the light goes as you follow him
        // the follow: slow, through the stalls, into the alley, down the steps, to a dark door
        r.move("hooded", 10.5, 0, -14.5, 120).faceTo("you", 10.5, -14.5).waitT(20);
        r.move("you", 3.5, 0, -9.5, 130).follow("you", -1.5, 2.3, 4.5, 130).waitT(130);
        r.faceTo("hooded", 3.5, -9.5).cam(13.5, 2.0, -16.5, 10.5, 1.7, -14.5, 0).waitT(40);
        r.say("", "(He looks back once, as if to make sure you are still there.)", 70);
        r.move("hooded", 10.5, 0, -30.5, 200);
        r.move("you", 9.5, 0, -16.5, 120).follow("you", 0, 2.4, 5, 120).waitT(120);
        r.move("you", 10.5, 0, -27.5, 170).follow("you", 0.5, 2.1, 4.5, 170).waitT(100);
        r.cam(10.5, 3.2, -24, 10.5, 1.5, -33, 60).waitT(40);
        r.move("hooded", 10.5, 0, -35.5, 60).waitT(60);
        r.remove("hooded").sound(SoundEvents.BLOCK_WOODEN_DOOR_CLOSE, 10.5, 1, -36, 1.2f, 0.7f);
        r.move("you", 10.5, 0, -34.5, 110).waitT(110);
        r.fade(1, 40).waitT(45);
        r.remove("you");
        for (int k = 0; k < 5; k++) r.remove("ref" + k);
        for (int k = 0; k < 9; k++) r.remove("folk" + k);
        r.remove("father").remove("mother");
        // the High Draconic Temple
        r.stage(560, 0).build(Scripts::temple).mood(13200, 0.6f, 0x1E28103A, 0.7f, 0);
        r.you(0.5, 0, 10.5, 180);
        r.actor("hooded", "The hooded man", L("greek", 0, 1, 5, 6, 0, 0, 3, 3, 0, 1), 0.5, 1, -8.5, 0).shimmer("hooded", 2000);
        for (int k = 0; k < 5; k++) {
            double x = -4 + k * 2.25, z = -5.5 + Math.abs(k - 2) * 0.8;
            r.actor("acolyte" + k, "Draconic Acolyte", L("nephilim", k % 5, 1, 5, 6, 0, 0, 8, 3, 0, 1), x, 0, z, 0)
                    .gear("acolyte" + k, k % 2 == 0 ? Items.IRON_AXE : ModContent.SPEAR, Items.SHIELD, null, Items.NETHERITE_CHESTPLATE, Items.CHAINMAIL_LEGGINGS, Items.IRON_BOOTS, -1);
        }
        r.cam(0.5, 3, 14, 0.5, 2, -6, 0).fade(0, 60);
        r.move("you", 0.5, 0, -1.5, 160).cam(3, 2.4, 3, 0.5, 2, -8, 160).waitT(160);
        r.say("", "(Dragon skulls on every pillar. Five acolytes in black iron, watching you come.)", 80);
        r.cam(-2, 2, -0.5, 0.5, 2.4, -8.5, 40);
        r.say("The hooded man", "Glad to finally meet you.", 60);
        r.say("The hooded man", "I believe you felt called to work for the high elders, and I am more than happy to help you begin your glorious work.");
        r.fade(1, 60).waitT(65).then(Run::finish);
    }

    static void nursery(Stage s) {
        s.ground(40, 30, B(Blocks.GRASS_BLOCK));
        s.meadow(36, 500, 21);
        s.room(-4, -3, 5, 5, 5, B(ModContent.PLASTER_WHITE), B(Blocks.DARK_OAK_PLANKS), B(Blocks.DARK_OAK_PLANKS));
        for (int x : new int[]{-4, 5}) for (int z : new int[]{-3, 5}) s.fill(x, 0, z, x, 4, z, B(Blocks.DARK_OAK_LOG));
        s.fill(-4, 4, -3, 5, 4, -3, B(ModContent.CARVED_TRIM));
        s.fill(-1, 2, -3, 2, 3, -3, B(Blocks.GLASS_PANE));
        s.fill(-4, 2, 0, -4, 3, 2, B(Blocks.GLASS_PANE));
        // the cradle
        s.fill(0, 0, 1, 1, 0, 2, B(Blocks.OAK_SLAB));
        s.set(0, 0, 1, B(Blocks.WHITE_CARPET));
        s.set(1, 1, 4, B(Blocks.CANDLE).with(Properties.LIT, true));
        s.set(4, 0, 4, B(Blocks.CHEST)); s.set(-3, 0, 4, B(Blocks.BOOKSHELF)); s.set(-3, 1, 4, B(Blocks.POTTED_FERN));
        s.set(0, 3, 4, B(Blocks.LANTERN)); s.set(0, 4, 4, B(Blocks.CHAIN));
        s.set(-3, 0, -2, B(Blocks.BARREL));
        s.set(-1, -1, 3, B(Blocks.SPRUCE_TRAPDOOR));
        skyline(s);
    }

    /** The old city on the hill behind: a sturdy fieldstone wall and the onion domes of its churches. */
    static void skyline(Stage s) {
        BlockState fs = B(ModContent.FIELDSTONE_BRICKS), moss = B(ModContent.MOSSY_FIELDSTONE_BRICKS);
        java.util.Random rr = new java.util.Random(9);
        for (int x = -40; x <= 40; x++) for (int y = 0; y <= 6; y++) for (int z = -26; z <= -24; z++) s.set(x, y, z, rr.nextInt(6) == 0 ? moss : fs);
        for (int x = -40; x <= 40; x += 2) s.set(x, 7, -26, fs);
        church(s, -6, -40, 1.0);
        dome(s, -24, -32, 10, 3, B(ModContent.PLASTER_WHITE), B(ModContent.DOME_GREEN));
        dome(s, 20, -34, 12, 3, B(ModContent.PLASTER_OCHRE), B(ModContent.DOME_BLUE));
        dome(s, 32, -30, 9, 2, B(ModContent.PLASTER_WHITE), B(ModContent.DOME_GOLD));
    }

    /** A round tower with a kokoshnik band and an onion dome topped with a gilt cross. */
    static void dome(Stage s, int cx, int cz, int towerH, int r, BlockState tower, BlockState dome) {
        for (int y = 0; y < towerH; y++) s.disc(cx, y, cz, r, y == towerH - 2 ? B(ModContent.CARVED_TRIM) : tower);
        double[] prof = {1.0, 1.3, 1.45, 1.4, 1.25, 1.0, 0.7, 0.45, 0.25, 0.1};
        for (int i = 0; i < prof.length; i++) s.disc(cx, towerH + i, cz, r * prof[i], dome);
        int top = towerH + prof.length;
        s.set(cx, top, cz, B(Blocks.GOLD_BLOCK));
        s.set(cx, top + 1, cz, B(Blocks.CHAIN)); s.set(cx, top + 2, cz, B(Blocks.CHAIN)); s.set(cx, top + 3, cz, B(Blocks.CHAIN));
        s.set(cx - 1, top + 2, cz, B(Blocks.CHAIN)); s.set(cx + 1, top + 2, cz, B(Blocks.CHAIN));
    }

    /** A church of five domes: a great gilt one in the middle and four starry blue ones round it. */
    static void church(Stage s, int cx, int cz, double k) {
        BlockState wall = B(ModContent.PLASTER_WHITE), trim = B(ModContent.CARVED_TRIM);
        s.fill(cx - 7, 0, cz - 7, cx + 7, 11, cz + 7, wall);
        s.fill(cx - 6, 0, cz - 6, cx + 6, 10, cz + 6, B(Blocks.AIR));
        s.fill(cx - 7, 11, cz - 7, cx + 7, 11, cz + 7, trim);
        s.fill(cx - 7, 12, cz - 7, cx + 7, 12, cz + 7, B(ModContent.DOME_GREEN));
        for (int y = 3; y <= 7; y++) for (int i = -4; i <= 4; i += 4) { s.set(cx + i, y, cz + 7, B(Blocks.GLASS_PANE)); s.set(cx + i, y, cz - 7, B(Blocks.GLASS_PANE)); }
        s.fill(cx - 1, 0, cz + 7, cx + 1, 3, cz + 7, B(Blocks.AIR));
        dome(s, cx, cz, 18, 3, wall, B(ModContent.DOME_GOLD));
        for (int[] d : new int[][]{{-5, -5}, {5, -5}, {-5, 5}, {5, 5}}) dome(s, cx + d[0], cz + d[1], 15, 2, wall, B(ModContent.DOME_AZURE));
    }

    static void cellar(Stage s) {
        s.ground(10, 8, B(Blocks.STONE));
        s.fill(-6, 0, -5, 6, 6, 5, B(Blocks.DIRT));
        s.room(-4, -3, 4, 3, 3, B(Blocks.COBBLESTONE), B(Blocks.STONE), B(Blocks.SPRUCE_PLANKS));
        for (int x = -3; x <= 3; x += 3) s.fill(x, 2, -2, x, 2, 2, B(Blocks.STRIPPED_SPRUCE_LOG));
        s.set(3, 0, 2, B(Blocks.BARREL)); s.set(3, 1, 2, B(Blocks.BARREL)); s.set(-3, 0, -2, B(Blocks.BARREL));
        s.set(2, 0, -2, B(Blocks.CANDLE).with(Properties.LIT, true));
        s.fill(-3, 0, 0, -1, 0, 1, B(Blocks.BROWN_CARPET));
        s.fill(1, 0, -2, 1, 2, -2, B(Blocks.SPRUCE_STAIRS));
        s.set(0, 2, 2, B(Blocks.LANTERN));
    }

    static void ruin(Stage s) {
        s.ground(44, 30, B(Blocks.COARSE_DIRT));
        s.meadow(40, 200, 3);
        java.util.Random rr = new java.util.Random(3);
        for (int x = -4; x <= 5; x++) for (int z = -3; z <= 5; z++) {
            boolean edge = x == -4 || x == 5 || z == -3 || z == 5;
            if (edge) { int h = rr.nextInt(3); for (int y = 0; y < h; y++) s.set(x, y, z, y == 0 ? B(ModContent.PLASTER_WHITE) : B(Blocks.CRACKED_STONE_BRICKS)); }
            else if (rr.nextInt(4) == 0 && !(x == -1 && z >= 1)) s.set(x, 0, z, rr.nextBoolean() ? B(Blocks.DARK_OAK_SLAB) : B(Blocks.GRAVEL));
        }
        s.set(5, 0, 5, B(Blocks.DARK_OAK_LOG)); s.set(5, 1, 5, B(Blocks.DARK_OAK_LOG)); s.set(-4, 0, 5, B(Blocks.DARK_OAK_LOG));
        s.set(4, 0, -3, B(Blocks.CAMPFIRE));
        // the cellar below the hatch, so the family climbs out of a real hole
        s.fill(-2, -4, 2, 0, -2, 5, B(Blocks.AIR));
        s.set(-1, -1, 3, B(Blocks.SPRUCE_TRAPDOOR));
        skyline(s);
        // shell-holes in the wall and the domes
        s.fill(-2, 3, -26, 3, 7, -24, B(Blocks.AIR));
        s.fill(16, 0, -26, 23, 6, -24, B(Blocks.AIR));
        s.fill(-26, 14, -34, -22, 18, -30, B(Blocks.AIR));
        s.fill(-9, 24, -43, -3, 30, -37, B(Blocks.AIR));
        for (int i = 0; i < 40; i++) s.set(rr.nextInt(60) - 30, 0, -20 - rr.nextInt(4), rr.nextBoolean() ? B(ModContent.FIELDSTONE_BRICKS) : B(Blocks.COBBLESTONE));
    }

    /** Banner Elk's south gate: a thick fieldstone wall with battlements, round domed gate towers and the market square inside. */
    static void cityGate(Stage s) {
        s.ground(54, 34, B(Blocks.GRASS_BLOCK));
        s.meadow(52, 700, 33);
        BlockState fs = B(ModContent.FIELDSTONE_BRICKS), moss = B(ModContent.MOSSY_FIELDSTONE_BRICKS), sb = B(Blocks.STONE_BRICKS);
        java.util.Random rr = new java.util.Random(17);
        s.fill(-3, -1, -40, 3, -1, 40, B(Blocks.COBBLESTONE));
        s.fill(-24, -1, -26, 24, -1, -4, B(Blocks.COBBLESTONE));
        for (int i = 0; i < 160; i++) s.set(rr.nextInt(49) - 24, -1, -4 - rr.nextInt(22), rr.nextBoolean() ? B(Blocks.ANDESITE) : B(Blocks.STONE_BRICKS));
        // the wall: three blocks thick, eleven high, a walk on top behind the merlons
        for (int x = -50; x <= 50; x++) for (int z = -1; z <= 1; z++) for (int y = 0; y <= 10; y++) s.set(x, y, z, rr.nextInt(7) == 0 ? moss : fs);
        for (int x = -50; x <= 50; x++) { s.set(x, 0, 2, sb); s.set(x, 0, -2, sb); s.set(x, 10, 2, sb); }
        for (int x = -50; x <= 50; x += 2) { s.set(x, 11, 1, fs); s.set(x, 12, 1, fs); }
        for (int x = -50; x <= 50; x += 4) s.set(x, 11, -1, fs);
        // the gate arch
        s.fill(-3, 0, -2, 3, 6, 2, B(Blocks.AIR));
        s.fill(-2, 7, -2, 2, 7, 2, B(Blocks.AIR));
        s.fill(-3, 7, 2, 3, 8, 2, B(ModContent.CARVED_TRIM));
        s.fill(-2, 8, 2, 2, 9, 2, B(Blocks.PURPLE_WOOL));
        // round towers either side of the gate, and along the wall, each under an onion dome
        dome(s, -7, 0, 15, 3, fs, B(ModContent.DOME_GREEN));
        dome(s, 8, 0, 15, 3, fs, B(ModContent.DOME_GREEN));
        dome(s, -30, 0, 14, 3, fs, B(ModContent.DOME_BLUE));
        dome(s, 30, 0, 14, 3, fs, B(ModContent.DOME_BLUE));
        s.fill(-7, 0, 3, -7, 1, 3, B(Blocks.AIR)); s.fill(8, 0, 3, 8, 1, 3, B(Blocks.AIR));
        // the market inside
        for (int[] st : new int[][]{{-9, -6}, {-9, -13}, {12, -5}, {14, -19}, {-4, -19}, {4, -20}}) stall(s, st[0], st[1]);
        // plaster houses round the square, with steep shingled roofs and carved trim
        BlockState[] plaster = {B(ModContent.PLASTER_WHITE), B(ModContent.PLASTER_OCHRE), B(ModContent.PLASTER_ROSE)};
        int n = 0;
        for (int x = -24; x <= 24; x += 8) {
            if (x == 8) { n++; continue; }   // the alley
            BlockState wall = plaster[n++ % 3];
            s.room(x - 3, -40, x + 3, -27, 7, wall, B(Blocks.COBBLESTONE), B(Blocks.DARK_OAK_PLANKS));
            s.fill(x - 3, 6, -27, x + 3, 6, -27, B(ModContent.CARVED_TRIM));
            for (int k = 0; k <= 3; k++) s.fill(x - 3 + k, 7 + k, -40, x + 3 - k, 7 + k, -27, B(ModContent.DOME_RED));
            s.set(x, 2, -27, B(Blocks.GLASS_PANE)); s.set(x, 3, -27, B(Blocks.GLASS_PANE)); s.set(x - 2, 0, -27, B(Blocks.AIR)); s.set(x - 2, 1, -27, B(Blocks.AIR));
        }
        // the alley to the temple, and steps down to a dark door
        s.fill(7, 0, -42, 13, 12, -27, B(Blocks.AIR));
        s.fill(7, -1, -42, 13, -1, -27, B(Blocks.COBBLESTONE));
        s.fill(6, 0, -42, 6, 8, -27, plaster[0]); s.fill(14, 0, -42, 14, 8, -27, plaster[1]);
        s.fill(7, 0, -38, 13, 9, -38, fs);
        s.fill(9, 0, -38, 11, 3, -38, B(Blocks.AIR));
        s.set(10, 0, -37, Blocks.DARK_OAK_DOOR.getDefaultState().with(Properties.HORIZONTAL_FACING, net.minecraft.util.math.Direction.SOUTH).with(Properties.OPEN, true));
        s.set(10, 1, -37, Blocks.DARK_OAK_DOOR.getDefaultState().with(Properties.HORIZONTAL_FACING, net.minecraft.util.math.Direction.SOUTH).with(Properties.OPEN, true).with(Properties.DOUBLE_BLOCK_HALF, net.minecraft.block.enums.DoubleBlockHalf.UPPER));
        s.set(10, 4, -37, B(Blocks.SOUL_LANTERN));
        church(s, -14, -52, 1.0);
        dome(s, 22, -50, 18, 4, B(ModContent.PLASTER_WHITE), B(ModContent.DOME_GOLD));
        // the caravan outside
        wagon(s, -9, 16); wagon(s, 8, 22);
    }

    static void stall(Stage s, int x, int z) {
        for (int[] c : new int[][]{{0, 0}, {3, 0}, {0, 2}, {3, 2}}) s.fill(x + c[0], 0, z + c[1], x + c[0], 2, z + c[1], B(Blocks.SPRUCE_FENCE));
        s.fill(x, 3, z, x + 3, 3, z + 2, (x + z) % 2 == 0 ? B(Blocks.RED_WOOL) : B(Blocks.YELLOW_WOOL));
        s.fill(x + 1, 0, z, x + 2, 0, z, B(Blocks.BARREL));
        s.set(x + 1, 1, z, B(Blocks.MELON)); s.set(x + 2, 1, z, B(Blocks.PUMPKIN));
    }

    static void wagon(Stage s, int x, int z) {
        s.fill(x, 0, z, x + 2, 0, z + 4, B(Blocks.SPRUCE_SLAB));
        s.fill(x, 1, z, x, 2, z + 4, B(Blocks.WHITE_WOOL)); s.fill(x + 2, 1, z, x + 2, 2, z + 4, B(Blocks.WHITE_WOOL));
        s.fill(x, 3, z, x + 2, 3, z + 4, B(Blocks.WHITE_WOOL));
        s.set(x - 1, 0, z, B(Blocks.DARK_OAK_FENCE)); s.set(x + 3, 0, z + 4, B(Blocks.DARK_OAK_FENCE));
    }

    static void temple(Stage s) {
        s.ground(24, 18, B(Blocks.POLISHED_BLACKSTONE));
        s.room(-9, -12, 10, 14, 14, B(Blocks.POLISHED_DEEPSLATE), B(Blocks.POLISHED_BLACKSTONE_BRICKS), B(Blocks.DEEPSLATE_TILES));
        s.fill(-1, 0, -12, 2, 0, 14, B(Blocks.PURPLE_CARPET));
        s.fill(-3, 0, -11, 4, 0, -7, B(Blocks.POLISHED_BLACKSTONE_BRICKS));
        for (int z = -6; z <= 10; z += 4) for (int x : new int[]{-6, 7}) {
            s.fill(x, 0, z, x, 12, z, B(Blocks.POLISHED_BASALT));
            s.set(x, 13, z, B(Blocks.SOUL_LANTERN).with(Properties.HANGING, true));
            s.set(x + (x < 0 ? 1 : -1), 6, z, Blocks.DRAGON_WALL_HEAD.getDefaultState().with(Properties.HORIZONTAL_FACING, x < 0 ? net.minecraft.util.math.Direction.EAST : net.minecraft.util.math.Direction.WEST));
            s.set(x, 1, z + 1, B(Blocks.SOUL_LANTERN));
            s.set(x + (x < 0 ? 1 : -1), 3, z, Blocks.SOUL_WALL_TORCH.getDefaultState().with(Properties.HORIZONTAL_FACING, x < 0 ? net.minecraft.util.math.Direction.EAST : net.minecraft.util.math.Direction.WEST));
        }
        for (int z = -8; z <= 12; z += 5) s.set(0, 13, z, B(Blocks.LANTERN).with(Properties.HANGING, true));
        for (int z = -8; z <= 12; z += 5) s.set(1, 13, z, B(Blocks.LANTERN).with(Properties.HANGING, true));
        s.set(0, 1, -10, B(Blocks.DRAGON_HEAD)); s.set(1, 1, -10, B(Blocks.DRAGON_HEAD));
        s.fill(-4, 4, -12, 5, 11, -12, B(Blocks.PURPLE_WOOL));
        s.fill(-2, 6, -12, 3, 9, -12, B(Blocks.GREEN_WOOL));
        s.set(-2, 1, -9, B(Blocks.SOUL_CAMPFIRE)); s.set(3, 1, -9, B(Blocks.SOUL_CAMPFIRE));
        s.fill(0, 0, 14, 1, 3, 14, B(Blocks.AIR));
    }
}
