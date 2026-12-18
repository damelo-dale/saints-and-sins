package dev.saintsandsins;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.resource.Resource;
import net.minecraft.resource.ResourceManager;
import net.minecraft.util.Identifier;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Everything NPCs say lives in plain text files you can edit, one per quest and one per NPC:
 * <pre>
 *   &lt;game folder&gt;/corinthio/dialogue/quests/&lt;quest id&gt;.txt   [offer] [progress] [complete]
 *   &lt;game folder&gt;/corinthio/dialogue/npcs/&lt;npc id&gt;.txt       [greeting]
 * </pre>
 * Missing files are written from the mod's built-in text (data/saintsandsins/corinthio/dialogue). Your edits always
 * win and are never overwritten; delete a file to get the original back. Changes apply on /reload. On a server the
 * server's files are the ones used.
 */
public final class Dialogue {
    private Dialogue() {}

    public static Path dir() { return FabricLoader.getInstance().getGameDir().resolve("corinthio").resolve("dialogue"); }

    /** "quests/slow_and_steady" -> section -> text. */
    static Map<String, Map<String, String>> load(ResourceManager m) {
        Map<String, String> defaults = new LinkedHashMap<>();
        for (Map.Entry<Identifier, Resource> e : m.findResources("corinthio/dialogue", i -> i.getPath().endsWith(".txt")).entrySet()) {
            try (Reader r = e.getValue().getReader()) {
                defaults.put(key(e.getKey().getPath().substring("corinthio/dialogue/".length())), readAll(r));
            } catch (IOException ex) {
                SaintsAndSins.LOG.error("Could not read built-in dialogue {}: {}", e.getKey(), ex.toString());
            }
        }
        Path dir = dir();
        Map<String, Map<String, String>> out = new HashMap<>();
        defaults.forEach((k, text) -> out.put(k, parse(text)));
        try {
            Files.createDirectories(dir);
            Path readme = dir.resolve("README.txt");
            if (!Files.exists(readme)) Files.writeString(readme, README, StandardCharsets.UTF_8);
            for (Map.Entry<String, String> d : defaults.entrySet()) {
                Path f = dir.resolve(d.getKey() + ".txt");
                if (!Files.exists(f)) { Files.createDirectories(f.getParent()); Files.writeString(f, d.getValue(), StandardCharsets.UTF_8); }
            }
            try (Stream<Path> files = Files.walk(dir)) {
                for (Path f : (Iterable<Path>) files.filter(p -> p.toString().endsWith(".txt") && !p.getFileName().toString().equals("README.txt"))::iterator) {
                    String k = key(dir.relativize(f).toString().replace('\\', '/'));
                    Map<String, String> sections = parse(Files.readString(f, StandardCharsets.UTF_8));
                    out.computeIfAbsent(k, x -> new HashMap<>()).putAll(sections);   // an edited file wins, section by section
                }
            }
        } catch (IOException ex) {
            SaintsAndSins.LOG.error("Could not use the dialogue folder {}: {}", dir, ex.toString());
        }
        return out;
    }

    private static String key(String relPath) {
        return relPath.substring(0, relPath.length() - ".txt".length());
    }

    /**
     * [section] headers; lines starting with # are ignored. Lines of one paragraph are joined with spaces, and a blank
     * line starts a new paragraph, so you can wrap long lines however you like.
     */
    static Map<String, String> parse(String text) {
        Map<String, String> out = new LinkedHashMap<>();
        String section = null;
        List<String> paragraphs = new ArrayList<>();
        StringBuilder para = new StringBuilder();
        for (String raw : text.replace("\r", "").split("\n", -1)) {
            String line = raw.strip();
            if (line.startsWith("#")) continue;
            if (line.startsWith("[") && line.endsWith("]") && line.length() > 2) {
                flush(out, section, paragraphs, para);
                section = line.substring(1, line.length() - 1).strip().toLowerCase();
                continue;
            }
            if (line.isEmpty()) {
                if (!para.isEmpty()) { paragraphs.add(para.toString()); para.setLength(0); }
            } else {
                if (!para.isEmpty()) para.append(' ');
                para.append(line);
            }
        }
        flush(out, section, paragraphs, para);
        return out;
    }

    private static void flush(Map<String, String> out, String section, List<String> paragraphs, StringBuilder para) {
        if (!para.isEmpty()) paragraphs.add(para.toString());
        para.setLength(0);
        if (section != null && !paragraphs.isEmpty()) out.put(section, String.join("\n\n", paragraphs));
        paragraphs.clear();
    }

    private static String readAll(Reader r) throws IOException {
        StringBuilder sb = new StringBuilder();
        char[] buf = new char[4096];
        for (int n; (n = r.read(buf)) > 0; ) sb.append(buf, 0, n);
        return sb.toString();
    }

    private static final String README = """
            Saints & Sins: Corinthio dialogue
            =================================

            Everything the NPCs say is in these files. Edit them in any text editor, save, then type /reload in game
            (or restart) to see the change.

              quests/<quest id>.txt   [offer]     what the quest giver says when offering the quest
                                      [progress]  what the turn-in NPC says while you are still working on it
                                      [complete]  what they say when you hand it in
              npcs/<npc id>.txt       [greeting]  what the NPC says when you talk to them

            Rules:
              - Lines starting with # are notes and are ignored.
              - $N is replaced by the player's name.
              - A blank line starts a new paragraph. Otherwise lines are joined, so wrap long lines however you like.
              - Delete a file to get the original text back the next time the game loads.

            On a multiplayer server, the server's own dialogue folder is the one used.
            """;
}
