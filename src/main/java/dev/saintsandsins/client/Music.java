package dev.saintsandsins.client;

import dev.saintsandsins.SaintsAndSins;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.sound.MovingSoundInstance;
import net.minecraft.client.sound.Sound;
import net.minecraft.client.sound.SoundInstance;
import net.minecraft.client.sound.SoundManager;
import net.minecraft.client.sound.WeightedSoundSet;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.random.Random;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Stream;

/**
 * Background music for Corinthio worlds, from .ogg files in &lt;game folder&gt;/corinthio/music.
 * <ul>
 *   <li>Each faction's tracks live in a sub-folder named for it (aquillar, wheel, mishi, sons_of_st_george, ashen).
 *   They play while you are on that faction's ground. In one of its settlements, the track whose name starts with
 *   "00" (the settlement theme) plays first.</li>
 *   <li>Tracks loose in the music folder itself play in the wilds.</li>
 * </ul>
 * Tracks are shuffled, with a stretch of silence between them as in WoW, at the volume of the Music slider. Moving to
 * another faction's ground fades the old music out. While Corinthio music is in charge, Minecraft's own stays quiet.
 */
public final class Music {
    private Music() {}

    public static final String NAMESPACE = "saintsandsins_music";
    public static final List<String> FACTIONS = List.of("aquillar", "wheel", "mishi", "sons_of_st_george", "ashen");
    private static final Set<String> SETTLEMENTS = Set.of("capital", "town", "village", "castle", "temple", "settlement", "camp", "outpost");
    private static final int FIRST_DELAY_TICKS = 60, MIN_GAP_TICKS = 20 * 20, MAX_GAP_TICKS = 20 * 60, RESCAN_TICKS = 20 * 10, SWITCH_GAP_TICKS = 20 * 3, FADE_TICKS = 50;

    /** Tracks by group: a faction id, or "" for the wilds. */
    private static final Map<String, List<Path>> tracks = new HashMap<>();
    private static final Map<String, List<Path>> queues = new HashMap<>();
    private static final Map<Identifier, Path> files = new ConcurrentHashMap<>();
    private static Track current, fading;
    private static String group = null, lastPlace = "";
    private static boolean themeDue;
    private static int wait = FIRST_DELAY_TICKS, rescan;

    public static Path dir() { return FabricLoader.getInstance().getGameDir().resolve("corinthio").resolve("music"); }

    static void init() {
        try {
            Files.createDirectories(dir());
            for (String f : FACTIONS) Files.createDirectories(dir().resolve(f));
            Files.writeString(dir().resolve("README.txt"), README, StandardCharsets.UTF_8);
        } catch (IOException e) {
            SaintsAndSins.LOG.warn("Could not create the music folder {}: {}", dir(), e.toString());
        }
    }

    /** True while Corinthio music is in charge, so Minecraft's own music tracker stays quiet. */
    public static boolean replacingVanilla() {
        if (!ClientState.active) return false;
        String g = group == null ? "" : group;
        return !tracks.getOrDefault(g, List.of()).isEmpty() || current != null;
    }

    /** The file behind one of our sound locations, for the sound loader. */
    public static Path file(Identifier location) {
        if (!location.getNamespace().equals(NAMESPACE)) return null;
        String p = location.getPath();
        if (p.startsWith("sounds/")) p = p.substring(7);
        if (p.endsWith(".ogg")) p = p.substring(0, p.length() - 4);
        return files.get(Identifier.of(NAMESPACE, p));
    }

    /** Which music belongs where the player stands: the faction of the place, else of the realm, else the wilds (""). */
    private static String groupHere() {
        var r = RpgClient.rpg;
        if (r == null || !r.has("zone")) return "";
        String type = ClientState.str(r, "ztype");
        if ("instance".equals(type)) return "";
        String place = ClientState.str(r, "zpf"), realm = ClientState.str(r, "zrf");
        if (FACTIONS.contains(place)) return place;
        if (FACTIONS.contains(realm)) return realm;
        return "";
    }

    private static boolean inSettlement() {
        var r = RpgClient.rpg;
        return r != null && FACTIONS.contains(ClientState.str(r, "zpf")) && SETTLEMENTS.contains(ClientState.str(r, "ztype"));
    }

    static void tick(MinecraftClient c) {
        if (!ClientState.active || Cine.active) { stop(c); return; }
        if (--rescan <= 0) { rescan = RESCAN_TICKS; scan(); }
        SoundManager sm = c.getSoundManager();
        if (fading != null && (fading.isDone() || !sm.isPlaying(fading))) fading = null;

        String here = groupHere();
        var r = RpgClient.rpg;
        String place = r == null ? "" : ClientState.str(r, "sub");
        if (!place.equals(lastPlace)) { lastPlace = place; if (inSettlement()) themeDue = true; }
        if (!here.equals(group)) {
            group = here;
            if (current != null) { current.fadeOut(); fading = current; current = null; }
            wait = SWITCH_GAP_TICKS;
            themeDue = inSettlement();
        }
        List<Path> pool = tracks.getOrDefault(group, List.of());
        if (pool.isEmpty() && current == null) return;
        c.getMusicTracker().stop();                     // vanilla music never overlaps ours
        if (current != null) {
            if (sm.isPlaying(current)) return;
            current = null;                             // finished: a stretch of silence, then the next one
            wait = ThreadLocalRandom.current().nextInt(MIN_GAP_TICKS, MAX_GAP_TICKS);
        }
        if (--wait > 0 || pool.isEmpty()) return;
        Path next = null;
        if (themeDue) {
            themeDue = false;
            next = pool.stream().filter(p -> p.getFileName().toString().startsWith("00")).findFirst().orElse(null);
        }
        if (next == null) next = nextShuffled(group, pool);
        Identifier id = Identifier.of(NAMESPACE, "track_" + Integer.toUnsignedString(next.hashCode(), 36));
        files.put(id, next);
        current = new Track(id);
        sm.play(current);
        SaintsAndSins.LOG.info("Corinthio music ({}): {}", group.isEmpty() ? "wilds" : group, dir().relativize(next));
    }

    private static Path nextShuffled(String g, List<Path> pool) {
        List<Path> q = queues.computeIfAbsent(g, k -> new ArrayList<>());
        q.retainAll(pool);
        if (q.isEmpty()) {                              // shuffle, without repeating a track until all have played
            q.addAll(pool);
            if (q.size() > 1) q.removeIf(p -> p.getFileName().toString().startsWith("00"));   // the theme has its own moment
            Collections.shuffle(q);
        }
        return q.remove(0);
    }

    static void stop(MinecraftClient c) {
        if (current != null) c.getSoundManager().stop(current);
        if (fading != null) c.getSoundManager().stop(fading);
        current = fading = null;
        group = null;
        wait = FIRST_DELAY_TICKS;
    }

    private static void scan() {
        tracks.clear();
        if (!Files.isDirectory(dir())) return;
        try (Stream<Path> s = Files.walk(dir(), 2)) {
            s.filter(p -> p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".ogg")).sorted().forEach(p -> {
                Path rel = dir().relativize(p);
                String g = rel.getNameCount() > 1 ? rel.getName(0).toString().toLowerCase(Locale.ROOT) : "";
                if (g.isEmpty() || FACTIONS.contains(g)) tracks.computeIfAbsent(g, k -> new ArrayList<>()).add(p);
            });
        } catch (IOException e) {
            SaintsAndSins.LOG.warn("Could not read the music folder: {}", e.toString());
        }
    }

    /** One streamed music track that is not in any sounds.json; it can fade itself out. */
    private static final class Track extends MovingSoundInstance {
        private final Identifier id;
        private int fadeLeft = -1;

        Track(Identifier id) {
            super(net.minecraft.sound.SoundEvent.of(id), SoundCategory.MUSIC, Random.create());
            this.id = id;
            this.relative = true;
            this.attenuationType = AttenuationType.NONE;
            this.volume = 1f;
            this.repeat = false;
        }

        void fadeOut() { if (fadeLeft < 0) fadeLeft = FADE_TICKS; }

        @Override public void tick() {
            if (fadeLeft < 0) return;
            volume = Math.max(0f, fadeLeft / (float) FADE_TICKS);
            if (--fadeLeft <= 0) setDone();
        }

        @Override public WeightedSoundSet getSoundSet(SoundManager manager) {
            sound = new Sound(id, r -> 1f, r -> 1f, 1, Sound.RegistrationType.FILE, true, false, 16);
            return new WeightedSoundSet(id, null);
        }

        @Override public boolean shouldAlwaysPlay() { return true; }
    }

    private static final String README = """
            Saints & Sins: Corinthio music
            ==============================

            Each faction's music lives in its own folder here and plays on that faction's ground:
                aquillar, wheel, mishi, sons_of_st_george, ashen
            In one of the faction's settlements, the track whose file name starts with "00" (its settlement theme)
            plays first. Tracks loose in this folder play in the wilds. Minecraft's own music stays quiet while
            Corinthio music has something to play. The Music volume slider controls it.

              - Files must be Ogg Vorbis (.ogg). Convert MP3s with Audacity or ffmpeg, for example:
                    ffmpeg -i "My Track.mp3" -c:a libvorbis -q:a 5 "My Track.ogg"
              - New files are picked up within a few seconds.

            Only use music you have the right to use. See MUSIC-SOURCES.md in the mod's source for the licences
            of the tracks that came with it.
            """;
}
