package dev.saintsandsins.econ;

import dev.saintsandsins.Content;
import dev.saintsandsins.CorinthioState;
import dev.saintsandsins.Hub;
import dev.saintsandsins.SaintsAndSins;
import dev.saintsandsins.npc.CorinthioNpcEntity;
import dev.saintsandsins.world.CorinthioWorld;
import dev.saintsandsins.world.MapEdits;
import dev.saintsandsins.world.RegionData;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.DoorBlock;
import net.minecraft.block.LanternBlock;
import net.minecraft.block.StairsBlock;
import net.minecraft.block.WallSignBlock;
import net.minecraft.block.entity.SignBlockEntity;
import net.minecraft.block.entity.SignText;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Fits out the service buildings of each town the first time a player comes near: real mapped buildings near the
 * town's busiest street become the inn, bank, auction house, smithies, general store and calling halls, each with a
 * door to the street, a floor, lanterns, a counter with its keeper behind it, furnishings for the trade and a sign
 * outside. A hawk master's roost and a mailbox stand outdoors. A town without a fitting building gets a market stall.
 */
public final class Towns {
    private Towns() {}

    static final int VERSION = 2;
    static final Set<String> LOGGED = new HashSet<>();
    static Map<String, List<Content.Npc>> sites = Map.of();
    static Map<String, Content.Npc> sitesFor;

    static void tick(MinecraftServer s) {
        EconState es = EconState.of(s);
        ServerWorld w = s.getOverworld();
        if (es.townsVersion < VERSION) upgrade(s, es);
        if (sitesFor != Content.NPCS) rebuildSites();
        for (ServerPlayerEntity p : s.getPlayerManager().getPlayerList()) {
            if (p.getServerWorld() != w) continue;
            for (var e : sites.entrySet()) {
                if (es.fitted.contains(e.getKey())) { if (late(w, es, p, e.getKey(), e.getValue())) return; continue; }
                MapEdits.Feature f = feature(e.getKey());
                if (f == null) { es.fitted.add(e.getKey()); continue; }
                double r = Math.sqrt(f.area() / Math.PI);
                if (Math.hypot(p.getX() - f.centerX(), p.getZ() - f.centerZ()) > r + 96) continue;
                int[] anchor = anchor(f, r);
                double dist = Math.hypot(p.getX() - anchor[0], p.getZ() - anchor[1]);
                if (LOGGED.add(e.getKey())) SaintsAndSins.LOG.info("Town {}: shops centre on {} {} ({} blocks away)", e.getKey(), anchor[0], anchor[1], (int) dist);
                if (dist > 40) continue;
                try {
                    if (fit(w, es, e.getKey(), f, anchor, e.getValue())) { es.fitted.add(e.getKey()); es.markDirty(); }
                } catch (Exception ex) {
                    SaintsAndSins.LOG.error("Fitting out {} failed", e.getKey(), ex);
                    es.fitted.add(e.getKey());
                }
                return;   // one town per pass
            }
        }
    }

    @SuppressWarnings("unchecked")
    static void rebuildSites() {
        Map<String, List<Content.Npc>> m = new LinkedHashMap<>();
        for (Content.Npc n : Content.NPCS.values()) {
            if (!n.json().has("site") || n.hub() != null) continue;
            m.computeIfAbsent(n.json().get("site").getAsString(), k -> new ArrayList<>()).add(n);
        }
        sites = m;
        sitesFor = (Map<String, Content.Npc>) (Map<?, ?>) Content.NPCS;
    }

    /** Pilgrim's Cross gets its new townsfolk and a mailbox. */
    static void upgrade(MinecraftServer s, EconState es) {
        CorinthioState st = CorinthioState.of(s);
        if (!st.hubBuilt) return;
        Hub.respawnNpcs(s);
        ServerWorld w = s.getOverworld();
        if (es.townsVersion < 1) {
            BlockPos post = new BlockPos(st.hubX - 6, st.hubY, st.hubZ + 10);
            w.setBlockState(post, Blocks.SPRUCE_FENCE.getDefaultState());
            w.setBlockState(post.up(), Blocks.BARREL.getDefaultState());
            es.mailboxes.add(post.up().asLong());
        }
        if (es.townsVersion < 2) {
            // towns fitted before professions existed: their old staff are in place, the new ones get stalls
            rebuildSites();
            Set<String> fresh = Set.of("profession", "riding", "mounts");
            for (var e : sites.entrySet())
                if (es.fitted.contains(e.getKey()))
                    for (Content.Npc n : e.getValue()) if (!fresh.contains(n.role())) es.placed.add(n.id());
        }
        es.townsVersion = VERSION;
        es.markDirty();
    }

    /** Staff added after a town was fitted out set up stalls in its square. */
    static boolean late(ServerWorld w, EconState es, ServerPlayerEntity p, String site, List<Content.Npc> staff) {
        List<Content.Npc> missing = new ArrayList<>();
        for (Content.Npc n : staff) if (!es.placed.contains(n.id())) missing.add(n);
        if (missing.isEmpty()) return false;
        MapEdits.Feature f = feature(site);
        if (f == null) { for (Content.Npc n : missing) es.placed.add(n.id()); return false; }
        int[] anchor = anchor(f, Math.sqrt(f.area() / Math.PI));
        if (Math.hypot(p.getX() - anchor[0], p.getZ() - anchor[1]) > 40) return false;
        for (int dx = -32; dx <= 32; dx += 16)
            for (int dz = -32; dz <= 32; dz += 16)
                if (!w.getChunkManager().isChunkLoaded((anchor[0] + dx) >> 4, (anchor[1] + dz) >> 4)) return false;
        Set<Long> claimed = new HashSet<>();
        for (Content.Npc n : missing) {
            try { if (outdoors(n.role())) standAbout(w, anchor, n, claimed); else stall(w, anchor, n, claimed); } catch (Exception ex) { SaintsAndSins.LOG.error("Stall for {} failed", n.id(), ex); }
            es.placed.add(n.id());
        }
        es.markDirty();
        SaintsAndSins.LOG.info("{} new stalls in {}", missing.size(), site);
        return true;
    }

    static MapEdits.Feature feature(String name) {
        for (MapEdits.Feature f : MapEdits.FEATURES) if (f.name().equals(name)) return f;
        return null;
    }

    static RegionData data() { return CorinthioWorld.get().data; }

    // ------------------------------------------------------------------ choosing buildings

    record Cand(RegionData.Building b, int stand, double cx, double cz, int cells) {}

    /** Buildings that suit a shop: whole, ground-level, 40 to 1500 square metres, inside this town and not inside a smaller place (a castle in a town). */
    static List<Cand> candidates(MapEdits.Feature f, double cx, double cz, double r) {
        RegionData d = data();
        List<Cand> out = new ArrayList<>();
        Set<Integer> seen = new HashSet<>();
        d.buildings((int) (cx - r), (int) (cz - r), (int) (cx + r), (int) (cz + r), id -> {
            if (!seen.add(id)) return;
            RegionData.Building b = d.buildings.get(id);
            if (b.part || b.skip || b.church || b.lo != b.base || b.top - b.base < 3) return;
            double a = b.poly.area();
            if (a < 40 || a > 1500) return;
            double[] c = b.poly.centroid();
            if (Math.hypot(c[0] - cx, c[1] - cz) > r) return;
            if (MapEdits.featureAt(c[0], c[1]) != f) return;
            out.add(new Cand(b, b.house ? b.base : b.base + 1, c[0], c[1], (int) a));
        });
        return out;
    }

    static final Map<String, int[]> ANCHORS = new HashMap<>();

    /** The town's busiest spot: where the most shop-sized buildings stand within 80 blocks of each other. */
    static int[] anchor(MapEdits.Feature f, double r) {
        return ANCHORS.computeIfAbsent(f.name(), k -> {
            List<Cand> cs = candidates(f, f.centerX(), f.centerZ(), Math.min(r, 600));
            if (cs.isEmpty()) return new int[]{f.centerX(), f.centerZ()};
            Cand best = null; int bestN = -1;
            for (Cand a : cs) {
                int n = 0;
                for (Cand b : cs) if (Math.hypot(a.cx - b.cx, a.cz - b.cz) < 80) n++;
                if (n > bestN) { bestN = n; best = a; }
            }
            return new int[]{(int) best.cx, (int) best.cz};
        });
    }

    // ------------------------------------------------------------------ the fit-out

    static final List<String> ORDER = List.of("innkeeper", "auctioneer", "banker", "general", "armorer", "weaponsmith", "trainer", "profession", "mounts", "riding", "flightmaster", "townsfolk", "resident", "guard");

    /** Townsfolk and the watch stand out in the street, not behind a counter. */
    static boolean outdoors(String role) { return role.equals("townsfolk") || role.equals("guard") || role.equals("resident"); }

    /** The town's square (its busiest street), for routines; null if the site is not on the map. */
    public static int[] square(String site) {
        MapEdits.Feature f = feature(site);
        return f == null ? null : anchor(f, Math.sqrt(f.area() / Math.PI));
    }

    static boolean fit(ServerWorld w, EconState es, String site, MapEdits.Feature f, int[] anchor, List<Content.Npc> staff) {
        List<Cand> cands = new ArrayList<>(candidates(f, anchor[0], anchor[1], 90));
        cands.sort(Comparator.comparingDouble(c -> Math.hypot(c.cx - anchor[0], c.cz - anchor[1])));
        // everything we may touch must be loaded, or try again later
        for (int dx = -64; dx <= 64; dx += 16)
            for (int dz = -64; dz <= 64; dz += 16)
                if (!w.getChunkManager().isChunkLoaded((anchor[0] + dx) >> 4, (anchor[1] + dz) >> 4)) return false;
        List<Content.Npc> list = new ArrayList<>(staff);
        list.sort(Comparator.comparingInt(n -> ORDER.indexOf(n.role())));
        Set<RegionData.Building> used = new HashSet<>();
        Set<Long> claimed = new HashSet<>();
        int shops = 0, stalls = 0;
        for (Content.Npc n : list) {
            es.placed.add(n.id());
            if (n.role().equals("flightmaster")) { roost(w, es, anchor, n, claimed); continue; }
            if (outdoors(n.role())) { standAbout(w, anchor, n, claimed); continue; }
            int need = n.role().equals("innkeeper") || n.role().equals("auctioneer") ? 30 : 12;
            Room room = null;
            for (int pass = 0; pass < 2 && room == null; pass++)
                for (Cand c : cands) {
                    if (used.contains(c.b)) continue;
                    Room r = Room.of(w, c);
                    if (r == null || r.interior.size() < (pass == 0 ? need : 10)) continue;
                    used.add(c.b);
                    room = r;
                    break;
                }
            if (room != null) {
                boolean inn = n.role().equals("innkeeper");
                furnish(w, room, n, es, inn);
                shops++;
            } else {
                stall(w, anchor, n, claimed);
                stalls++;
            }
        }
        SaintsAndSins.LOG.info("Fitted out {}: {} shops, {} stalls", site, shops, stalls);
        return true;
    }

    /** One building's ground floor: interior cells, walls, and the door to the street. */
    static final class Room {
        final Cand c;
        final int stand;
        final List<long[]> interior = new ArrayList<>();
        final Set<Long> inside = new HashSet<>(), walls = new HashSet<>();
        int doorX, doorZ;
        Direction out;

        Room(Cand c) { this.c = c; this.stand = c.stand; }

        static long k(int x, int z) { return ((long) x << 32) ^ (z & 0xffffffffL); }
        boolean in(int x, int z) { return inside.contains(k(x, z)); }

        static Room of(ServerWorld w, Cand c) {
            Room r = new Room(c);
            var p = c.b.poly;
            for (int x = (int) Math.floor(p.minX); x <= (int) Math.ceil(p.maxX); x++)
                for (int z = (int) Math.floor(p.minZ); z <= (int) Math.ceil(p.maxZ); z++)
                    if (p.contains(x + .5, z + .5)) r.inside.add(k(x, z));
            int clear = 0;
            for (long key : r.inside) {
                int x = (int) (key >> 32), z = (int) key;
                if (r.in(x - 1, z) && r.in(x + 1, z) && r.in(x, z - 1) && r.in(x, z + 1)) {
                    r.interior.add(new long[]{x, z});
                    BlockPos b = new BlockPos(x, r.stand, z);
                    if (w.getBlockState(b).isAir() && w.getBlockState(b.up()).isAir()) clear++;
                } else r.walls.add(key);
            }
            if (r.interior.size() < 10 || clear < r.interior.size() * 0.6) return null;
            if (!r.findDoor(w)) return null;
            return r;
        }

        /** The wall cell that opens onto open ground nearest a road (a house keeps its own door). */
        boolean findDoor(ServerWorld w) {
            RegionData d = data();
            if (c.b.house && c.b.doorX != Integer.MIN_VALUE && walls.contains(k(c.b.doorX, c.b.doorZ))) {
                doorX = c.b.doorX; doorZ = c.b.doorZ; out = c.b.doorFacing;
                return true;
            }
            List<RegionData.Line> roads = new ArrayList<>();
            var p = c.b.poly;
            d.lines((int) p.minX - 40, (int) p.minZ - 40, (int) p.maxX + 40, (int) p.maxZ + 40, id -> {
                RegionData.Line l = d.lines.get(id);
                if (l.prio >= 3 && !l.bridge) roads.add(l);
            });
            double best = Double.MAX_VALUE;
            for (long key : walls) {
                int x = (int) (key >> 32), z = (int) key;
                for (Direction dir : Direction.Type.HORIZONTAL) {
                    int ox = x + dir.getOffsetX(), oz = z + dir.getOffsetZ();
                    int ix = x - dir.getOffsetX(), iz = z - dir.getOffsetZ();
                    if (in(ox, oz) || !in(ix, iz) || walls.contains(k(ix, iz)) || inOtherBuilding(ox, oz)) continue;
                    // a doorway needs wall on both sides along the wall line
                    Direction side = dir.rotateYClockwise();
                    if (!walls.contains(k(x + side.getOffsetX(), z + side.getOffsetZ())) || !walls.contains(k(x - side.getOffsetX(), z - side.getOffsetZ()))) continue;
                    double score = roads.isEmpty() ? 0 : Double.MAX_VALUE;
                    for (RegionData.Line l : roads)
                        for (int i = 0; i + 1 < l.xs.length; i++) score = Math.min(score, segDist(ox + .5, oz + .5, l.xs[i], l.zs[i], l.xs[i + 1], l.zs[i + 1]));
                    if (score < best) { best = score; doorX = x; doorZ = z; out = dir; }
                }
            }
            return out != null;
        }

        boolean inOtherBuilding(int x, int z) {
            RegionData d = data();
            boolean[] hit = {false};
            d.buildings(x, z, x, z, id -> { RegionData.Building o = d.buildings.get(id); if (o != c.b && !o.part && o.poly.contains(x + .5, z + .5)) hit[0] = true; });
            return hit[0];
        }
    }

    static double segDist(double px, double pz, double ax, double az, double bx, double bz) {
        double dx = bx - ax, dz = bz - az, l = dx * dx + dz * dz;
        double t = l == 0 ? 0 : Math.max(0, Math.min(1, ((px - ax) * dx + (pz - az) * dz) / l));
        return Math.hypot(px - (ax + t * dx), pz - (az + t * dz));
    }

    static void set(ServerWorld w, int x, int y, int z, BlockState s) { w.setBlockState(new BlockPos(x, y, z), s, Block.NOTIFY_LISTENERS | Block.FORCE_STATE); }
    static void set(ServerWorld w, BlockPos p, BlockState s) { w.setBlockState(p, s, Block.NOTIFY_LISTENERS | Block.FORCE_STATE); }

    record Style(BlockState floor, BlockState counter, BlockState[] wall, String sign) {}

    static Style style(Content.Npc n) {
        BlockState barrel = Blocks.BARREL.getDefaultState(), chest = Blocks.CHEST.getDefaultState();
        return switch (n.role()) {
            case "innkeeper" -> new Style(Blocks.SPRUCE_PLANKS.getDefaultState(), Blocks.STRIPPED_SPRUCE_LOG.getDefaultState(),
                    new BlockState[]{barrel, Blocks.SMOKER.getDefaultState(), barrel, Blocks.CAULDRON.getDefaultState()}, "Inn");
            case "banker" -> new Style(Blocks.POLISHED_ANDESITE.getDefaultState(), Blocks.POLISHED_DIORITE.getDefaultState(),
                    new BlockState[]{chest, Blocks.LECTERN.getDefaultState(), chest, Blocks.IRON_BARS.getDefaultState()}, "Bank");
            case "auctioneer" -> new Style(Blocks.SMOOTH_STONE.getDefaultState(), Blocks.DARK_OAK_PLANKS.getDefaultState(),
                    new BlockState[]{Blocks.LECTERN.getDefaultState(), chest, barrel, Blocks.LOOM.getDefaultState()}, "Auction House");
            case "armorer" -> new Style(Blocks.STONE_BRICKS.getDefaultState(), Blocks.SMOOTH_STONE_SLAB.getDefaultState(),
                    new BlockState[]{Blocks.ANVIL.getDefaultState(), Blocks.BLAST_FURNACE.getDefaultState(), Blocks.GRINDSTONE.getDefaultState(), Blocks.LAVA_CAULDRON.getDefaultState(), Blocks.SMITHING_TABLE.getDefaultState()}, "Armorer");
            case "weaponsmith" -> new Style(Blocks.COBBLESTONE.getDefaultState(), Blocks.SMOOTH_STONE_SLAB.getDefaultState(),
                    new BlockState[]{Blocks.GRINDSTONE.getDefaultState(), Blocks.ANVIL.getDefaultState(), Blocks.SMITHING_TABLE.getDefaultState(), Blocks.BLAST_FURNACE.getDefaultState()}, "Weaponsmith");
            case "trainer" -> new Style(Blocks.DARK_OAK_PLANKS.getDefaultState(), Blocks.DARK_OAK_PLANKS.getDefaultState(),
                    new BlockState[]{Blocks.BOOKSHELF.getDefaultState(), Blocks.BOOKSHELF.getDefaultState(), Blocks.LECTERN.getDefaultState(), Blocks.BOOKSHELF.getDefaultState()}, n.title());
            default -> new Style(Blocks.OAK_PLANKS.getDefaultState(), Blocks.OAK_PLANKS.getDefaultState(),
                    new BlockState[]{barrel, chest, Blocks.COMPOSTER.getDefaultState(), barrel, Blocks.CRAFTING_TABLE.getDefaultState()}, n.title());
        };
    }

    static void furnish(ServerWorld w, Room r, Content.Npc n, EconState es, boolean inn) {
        Style st = style(n);
        int y = r.stand;
        // clear the room and lay the floor
        for (long[] c : r.interior) {
            int x = (int) c[0], z = (int) c[1];
            set(w, x, y - 1, z, st.floor());
            for (int h = 0; h < 3; h++) if (!w.getBlockState(new BlockPos(x, y + h, z)).isAir()) set(w, x, y + h, z, Blocks.AIR.getDefaultState());
        }
        // the door, and a step or landing outside
        Direction out = r.out;
        int dx = r.doorX, dz = r.doorZ;
        BlockState door = Blocks.SPRUCE_DOOR.getDefaultState().with(DoorBlock.FACING, out.getOpposite());
        set(w, dx, y + 1, dz, door.with(DoorBlock.HALF, DoubleBlockHalf.UPPER));
        set(w, dx, y, dz, door.with(DoorBlock.HALF, DoubleBlockHalf.LOWER));
        set(w, dx, y - 1, dz, st.floor());
        steps(w, dx, y, dz, out);
        // keeper at the far end, counter between them and the door
        int ix = dx - out.getOffsetX(), iz = dz - out.getOffsetZ();
        long[] spot = r.interior.get(0);
        int far = -1;
        for (long[] c : r.interior) {
            int d = (int) (Math.abs(c[0] - ix) + Math.abs(c[1] - iz));
            boolean deep = r.in((int) c[0] - 1, (int) c[1]) && r.in((int) c[0] + 1, (int) c[1]);
            if (d > far || (d == far && deep)) { far = d; spot = c; }
        }
        int sx = (int) spot[0], sz = (int) spot[1];
        int vx = Integer.signum(ix - sx), vz = Integer.signum(iz - sz);
        if (Math.abs(ix - sx) >= Math.abs(iz - sz)) vz = 0; else vx = 0;
        if (vx == 0 && vz == 0) vx = 1;
        Set<Long> keep = new HashSet<>();
        // a walkway from the door to the counter
        List<long[]> path = path(r, ix, iz, sx + 2 * vx, sz + 2 * vz);
        for (long[] p : path) keep.add(Room.k((int) p[0], (int) p[1]));
        keep.add(Room.k(ix, iz));
        keep.add(Room.k(sx, sz));
        Set<Long> interiorKeys = new HashSet<>();
        for (long[] c : r.interior) interiorKeys.add(Room.k((int) c[0], (int) c[1]));
        for (int k = -1; k <= 1; k++) {
            int cx = sx + vx + (vz != 0 ? k : 0), cz = sz + vz + (vx != 0 ? k : 0);
            long key = Room.k(cx, cz);
            if (!interiorKeys.contains(key) || keep.contains(key) && k != 0) continue;
            set(w, cx, y, cz, st.counter());
            keep.add(key);
        }
        // the gap behind the counter stays open
        for (int k = -1; k <= 1; k++) keep.add(Room.k(sx + (vz != 0 ? k : 0), sz + (vx != 0 ? k : 0)));
        // furnishings along the walls, tables in the inn's common room
        int wi = 0, cell = 0;
        for (long[] c : r.interior) {
            int x = (int) c[0], z = (int) c[1];
            long key = Room.k(x, z);
            if (keep.contains(key)) continue;
            boolean byWall = r.walls.contains(Room.k(x - 1, z)) || r.walls.contains(Room.k(x + 1, z)) || r.walls.contains(Room.k(x, z - 1)) || r.walls.contains(Room.k(x, z + 1));
            boolean byDoor = Math.abs(x - dx) + Math.abs(z - dz) <= 2;
            if (byDoor) continue;
            if (byWall) {
                if ((cell++ & 1) == 0) set(w, x, y, z, st.wall()[wi++ % st.wall().length]);
            } else if (inn && Math.floorMod(x, 3) == 0 && Math.floorMod(z, 3) == 0) {
                set(w, x, y, z, Blocks.SPRUCE_FENCE.getDefaultState());
                set(w, x, y + 1, z, Blocks.SPRUCE_PRESSURE_PLATE.getDefaultState());
                for (Direction d : Direction.Type.HORIZONTAL) {
                    int cx = x + d.getOffsetX(), cz = z + d.getOffsetZ();
                    long ck = Room.k(cx, cz);
                    if (!interiorKeys.contains(ck) || keep.contains(ck) || (d.getHorizontal() & 1) == 1) continue;
                    set(w, cx, y, cz, Blocks.SPRUCE_STAIRS.getDefaultState().with(StairsBlock.FACING, d));
                }
            } else if (n.role().equals("auctioneer") && (Math.floorMod(x + z, 2) == 0)) {
                set(w, x, y, z, Blocks.RED_CARPET.getDefaultState());
            }
        }
        // lanterns hang from the ceiling
        for (long[] c : r.interior) {
            int x = (int) c[0], z = (int) c[1];
            if (Math.floorMod(x, 4) != 1 || Math.floorMod(z, 4) != 1) continue;
            if (!w.getBlockState(new BlockPos(x, y + 3, z)).isSolidBlock(w, new BlockPos(x, y + 3, z))) continue;
            if (w.getBlockState(new BlockPos(x, y + 2, z)).isAir()) set(w, x, y + 2, z, Blocks.LANTERN.getDefaultState().with(LanternBlock.HANGING, true));
        }
        if (w.getBlockState(new BlockPos(sx, y + 2, sz)).isAir() && w.getBlockState(new BlockPos(sx, y + 3, sz)).isSolidBlock(w, new BlockPos(sx, y + 3, sz)))
            set(w, sx, y + 2, sz, Blocks.LANTERN.getDefaultState().with(LanternBlock.HANGING, true));
        // sign beside the door, and the inn's mailbox on the other side
        Direction side = out.rotateYClockwise();
        sign(w, new BlockPos(dx + side.getOffsetX() + out.getOffsetX(), y + 1, dz + side.getOffsetZ() + out.getOffsetZ()), out, st.sign(), n.town());
        if (inn) {
            BlockPos mb = new BlockPos(dx - side.getOffsetX() + out.getOffsetX(), y, dz - side.getOffsetZ() + out.getOffsetZ());
            if (w.getBlockState(mb).isReplaceable() && w.getBlockState(mb.up()).isReplaceable()) {
                set(w, mb, Blocks.SPRUCE_FENCE.getDefaultState());
                set(w, mb.up(), Blocks.BARREL.getDefaultState());
                es.mailboxes.add(mb.up().asLong());
            }
        }
        spawn(w, n, sx + .5, y, sz + .5, vx, vz);
    }

    /** Breadth-first walk over the room's interior cells. */
    static List<long[]> path(Room r, int x0, int z0, int x1, int z1) {
        Map<Long, Long> prev = new HashMap<>();
        Set<Long> interior = new HashSet<>();
        for (long[] c : r.interior) interior.add(Room.k((int) c[0], (int) c[1]));
        ArrayDeque<long[]> q = new ArrayDeque<>();
        long start = Room.k(x0, z0), goal = Room.k(x1, z1);
        q.add(new long[]{x0, z0});
        prev.put(start, start);
        while (!q.isEmpty()) {
            long[] c = q.poll();
            if (Room.k((int) c[0], (int) c[1]) == goal) break;
            for (Direction d : Direction.Type.HORIZONTAL) {
                int nx = (int) c[0] + d.getOffsetX(), nz = (int) c[1] + d.getOffsetZ();
                long nk = Room.k(nx, nz);
                if (!interior.contains(nk) || prev.containsKey(nk)) continue;
                prev.put(nk, Room.k((int) c[0], (int) c[1]));
                q.add(new long[]{nx, nz});
            }
        }
        List<long[]> out = new ArrayList<>();
        if (!prev.containsKey(goal)) return out;
        for (long k = goal; ; k = prev.get(k)) {
            out.add(new long[]{(int) (k >> 32), (int) k});
            if (k == start) break;
        }
        return out;
    }

    /** Makes the ground outside a doorway meet it: a landing, then steps down (or a cut if the hill is higher). */
    static void steps(ServerWorld w, int dx, int y, int dz, Direction out) {
        for (int k = 1; k <= 5; k++) {
            int x = dx + out.getOffsetX() * k, z = dz + out.getOffsetZ() * k;
            int top = y - 1 - (k - 1);
            int g = w.getTopY(net.minecraft.world.Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z) - 1;
            if (k == 1) {
                for (int h = 0; h < 3; h++) if (!w.getBlockState(new BlockPos(x, y + h, z)).isAir()) set(w, x, y + h, z, Blocks.AIR.getDefaultState());
            }
            if (g >= top) {
                if (k == 1 && g > top) for (int yy = top + 1; yy <= g; yy++) set(w, x, yy, z, Blocks.AIR.getDefaultState());
                set(w, x, top, z, Blocks.COBBLESTONE.getDefaultState());
                return;
            }
            for (int yy = g + 1; yy < top; yy++) set(w, x, yy, z, Blocks.COBBLESTONE.getDefaultState());
            set(w, x, top, z, k == 1 ? Blocks.COBBLESTONE.getDefaultState() : Blocks.COBBLESTONE_STAIRS.getDefaultState().with(StairsBlock.FACING, out.getOpposite()));
        }
    }

    static void sign(ServerWorld w, BlockPos p, Direction facing, String l1, String l2) {
        if (!w.getBlockState(p).isReplaceable() || !w.getBlockState(p.offset(facing.getOpposite())).isSolidBlock(w, p.offset(facing.getOpposite()))) return;
        set(w, p, Blocks.SPRUCE_WALL_SIGN.getDefaultState().with(WallSignBlock.FACING, facing));
        if (w.getBlockEntity(p) instanceof SignBlockEntity s) {
            SignText t = new SignText().withMessage(1, Text.literal(l1)).withMessage(2, Text.literal(l2));
            s.setText(t, true);
            s.setWaxed(true);
            s.markDirty();
            w.updateListeners(p, w.getBlockState(p), w.getBlockState(p), Block.NOTIFY_LISTENERS);
        }
    }

    static void spawn(ServerWorld w, Content.Npc def, double x, int y, double z, int fx, int fz) {
        CorinthioNpcEntity e = SaintsAndSins.NPC.create(w);
        if (e == null) return;
        float yaw = (float) Math.toDegrees(Math.atan2(-fx, fz));
        e.refreshPositionAndAngles(x, y, z, yaw, 0f);
        e.setHeadYaw(yaw);
        e.setBodyYaw(yaw);
        e.apply(def);
        w.spawnEntity(e);
    }

    // ------------------------------------------------------------------ outdoors: roosts and stalls

    /** A flat 3×3 patch of open ground near the anchor, outside buildings and water. */
    static BlockPos open(ServerWorld w, int[] anchor, Set<Long> claimed) {
        for (int ring = 6; ring < 90; ring += 3)
            for (int i = 0; i < ring * 8; i += 3) {
                double a = i * Math.PI * 2 / (ring * 8);
                int x = anchor[0] + (int) Math.round(Math.cos(a) * ring), z = anchor[1] + (int) Math.round(Math.sin(a) * ring);
                if (fits(w, x, z, claimed)) {
                    for (int ox = -3; ox <= 3; ox++) for (int oz = -3; oz <= 3; oz++) claimed.add(Room.k(x + ox, z + oz));
                    int g = w.getTopY(net.minecraft.world.Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z);
                    return new BlockPos(x, g, z);
                }
            }
        return null;
    }

    static boolean fits(ServerWorld w, int x, int z, Set<Long> claimed) {
        int g0 = w.getTopY(net.minecraft.world.Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z);
        for (int ox = -2; ox <= 2; ox++)
            for (int oz = -2; oz <= 2; oz++) {
                int cx = x + ox, cz = z + oz;
                if (claimed.contains(Room.k(cx, cz))) return false;
                int g = w.getTopY(net.minecraft.world.Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, cx, cz);
                if (Math.abs(g - g0) > 1) return false;
                BlockState ground = w.getBlockState(new BlockPos(cx, g - 1, cz));
                if (!ground.getFluidState().isEmpty() || !ground.isSolidBlock(w, new BlockPos(cx, g - 1, cz))) return false;
                if (ground.isIn(net.minecraft.registry.tag.BlockTags.LEAVES) || ground.isIn(net.minecraft.registry.tag.BlockTags.LOGS)) return false;
                for (int h = 0; h < 4; h++) if (!w.getBlockState(new BlockPos(cx, g0 + h, cz)).isReplaceable()) return false;
                boolean[] hit = {false};
                data().buildings(cx, cz, cx, cz, id -> { if (data().buildings.get(id).poly.contains(cx + .5, cz + .5)) hit[0] = true; });
                if (hit[0]) return false;
            }
        return true;
    }

    static void level(ServerWorld w, BlockPos c, BlockState floor) {
        for (int ox = -1; ox <= 1; ox++)
            for (int oz = -1; oz <= 1; oz++) {
                set(w, c.getX() + ox, c.getY() - 1, c.getZ() + oz, floor);
                for (int h = 0; h < 4; h++) set(w, c.getX() + ox, c.getY() + h, c.getZ() + oz, Blocks.AIR.getDefaultState());
            }
    }

    /** The hawk master's roost: a plank deck, perches with lanterns, hay for the birds. */
    static void roost(ServerWorld w, EconState es, int[] anchor, Content.Npc n, Set<Long> claimed) {
        BlockPos c = open(w, anchor, claimed);
        if (c == null) return;
        level(w, c, Blocks.SPRUCE_PLANKS.getDefaultState());
        int[][] corners = {{-1, -1}, {1, -1}, {-1, 1}, {1, 1}};
        for (int i = 0; i < 4; i++) {
            int x = c.getX() + corners[i][0], z = c.getZ() + corners[i][1];
            if (i == 3) { set(w, x, c.getY(), z, Blocks.HAY_BLOCK.getDefaultState()); continue; }
            set(w, x, c.getY(), z, Blocks.SPRUCE_FENCE.getDefaultState());
            set(w, x, c.getY() + 1, z, Blocks.SPRUCE_FENCE.getDefaultState());
            set(w, x, c.getY() + 2, z, i == 0 ? Blocks.LANTERN.getDefaultState() : Blocks.SPRUCE_FENCE.getDefaultState());
        }
        spawn(w, n, c.getX() + .5, c.getY(), c.getZ() + .5, anchor[0] - c.getX() > 0 ? 1 : -1, 0);
        es.nodes.put(n.id(), new int[]{c.getX(), c.getY(), c.getZ()});
        es.nodeNames.put(n.id(), n.town());
        es.markDirty();
    }

    /** A townsperson at their spot in the street: a bench, a barrel, a hay bale or a woodpile beside them. The watch get a lantern post. */
    static void standAbout(ServerWorld w, int[] anchor, Content.Npc n, Set<Long> claimed) {
        BlockPos c = open(w, anchor, claimed);
        if (c == null) return;
        int fx = Integer.signum(anchor[0] - c.getX()), fz = Integer.signum(anchor[1] - c.getZ());
        if (fx == 0 && fz == 0) fx = 1;
        int sx = fz != 0 ? 1 : 0, sz = fz != 0 ? 0 : 1;   // to one side
        BlockPos side = c.add(sx, 0, sz);
        if (n.role().equals("guard")) {
            set(w, side, Blocks.SPRUCE_FENCE.getDefaultState());
            set(w, side.up(), Blocks.SPRUCE_FENCE.getDefaultState());
            set(w, side.up(2), Blocks.LANTERN.getDefaultState());
        } else switch (Math.floorMod(n.id().hashCode(), 4)) {
            case 0 -> set(w, side, Blocks.SPRUCE_STAIRS.getDefaultState());
            case 1 -> set(w, side, Blocks.BARREL.getDefaultState());
            case 2 -> set(w, side, Blocks.HAY_BLOCK.getDefaultState());
            default -> { set(w, side, Blocks.OAK_LOG.getDefaultState().with(net.minecraft.block.PillarBlock.AXIS, Direction.Axis.X)); set(w, side.up(), Blocks.OAK_SLAB.getDefaultState()); }
        }
        spawn(w, n, c.getX() + .5, c.getY(), c.getZ() + .5, fx, fz);
    }

    static final BlockState[] CANOPY = {Blocks.RED_WOOL.getDefaultState(), Blocks.BLUE_WOOL.getDefaultState(), Blocks.GREEN_WOOL.getDefaultState(), Blocks.YELLOW_WOOL.getDefaultState(), Blocks.WHITE_WOOL.getDefaultState()};

    /** A market stall: four posts, a cloth canopy, a counter in front of the keeper. */
    static void stall(ServerWorld w, int[] anchor, Content.Npc n, Set<Long> claimed) {
        BlockPos c = open(w, anchor, claimed);
        if (c == null) return;
        level(w, c, Blocks.COARSE_DIRT.getDefaultState());
        BlockState cloth = CANOPY[Math.floorMod(n.id().hashCode(), CANOPY.length)];
        for (int ox = -1; ox <= 1; ox++)
            for (int oz = -1; oz <= 1; oz++) {
                int x = c.getX() + ox, z = c.getZ() + oz;
                if (ox != 0 && oz != 0) for (int h = 0; h < 3; h++) set(w, x, c.getY() + h, z, Blocks.SPRUCE_FENCE.getDefaultState());
                set(w, x, c.getY() + 3, z, cloth);
            }
        int fx = Integer.signum(anchor[0] - c.getX()), fz = 0;
        if (fx == 0) fx = 1;
        set(w, c.getX() + fx, c.getY(), c.getZ(), Blocks.SPRUCE_SLAB.getDefaultState().with(net.minecraft.block.SlabBlock.TYPE, net.minecraft.block.enums.SlabType.TOP));
        set(w, c.getX() - fx, c.getY(), c.getZ(), Blocks.BARREL.getDefaultState());
        set(w, c.getX(), c.getY() + 2, c.getZ(), Blocks.LANTERN.getDefaultState().with(LanternBlock.HANGING, true));
        spawn(w, n, c.getX() + .5, c.getY(), c.getZ() + .5, fx, fz);
    }
}
