# Saints & Sins: Corinthio

A Fabric 1.21.1 mod (mod id `saintsandsins`, Java 21) that turns Minecraft into a WoW-style MMO set in Corinthio, an alternate-Earth version of the North Carolina High Country. The lore and the design are recorded in **DESIGN.md**; quests are listed in QUESTS.md.

## How to work here

- **Replies:** keep chat short. Use status lines and a few bullets, with no preamble.
- **Lore:** DESIGN.md is the canonical record. Put new lore and design decisions there as you make them.
- **Original work only:** names, characters, art and text are original. Only *mechanics* may come from World of Warcraft (Classic era). When a feature isn't a WoW mechanic, say so before adding it.
- **Lust content** stays crude and comic, never explicit.
- **Siting:** before placing a town, outpost, road, dungeon or building, check the real terrain at that spot (water, slope, height, valley or ridge). Put each where it would really be built: towns on dry, gently sloping ground near water but not in it, forts on high ground or passes, roads along valleys and contours, dungeons in hills and caves. Reject wet or steep ground with an automated check rather than trusting coordinates.
- **Multiplayer:** keep the mod server-authoritative and multiplayer-safe.

## Writing style (game text, lore, docs, commit messages)

Write plain, concrete sentences. Avoid these at all costs:
- em dashes;
- tricolons used for rhythm, especially an ascending "X, Y, and Z";
- "not only X, but also Y" and "the true meaning of";
- forward-looking closers ("As I..., I will carry this...");
- multiple endings (cut a last line that restates the one before);
- stock extended metaphors (weaving, threads, tapestries, cooking, painting, dance, classical music);
- the words delve, tapestry, testament and vibrant.

Check new text for these before finishing. Mechanical tooltip lists of effects are fine.

## Building and testing

- **Build:** `./gradlew.bat build --no-daemon -q` (JDK 21).
- **Run the client:** `./gradlew.bat runClient --no-daemon`. `play-corinthio.bat` starts it at the title screen as the player "Tester".
- **Map editor:** `corinthio-map.bat` runs it without Gradle on port 8765. Its edits go to `src/main/resources/corinthio/map-edits.json`. `MapEdits.java` must replay the terrain strokes the same way `map.js` `applyOp` does.
- **Generated content:** the generators are in `tools/` (for example `perl tools/gen_loot_progression.pl` and `java tools/PaintWeapons.java <texture dir>` for the weapon sprites). Rerun a generator after changing it instead of hand-editing its output.
- **Testing in game:**
  - `/corinthio prologue <faction>` replays a faction's opening cutscene.
  - `/corinthio quest <id>` force-starts a quest.
  - Backspace skips a cutscene.
  - F2 saves screenshots to `run/screenshots`.
  - To change data while the client runs, copy the JSON into `build/resources/main` and run `/reload`.

## Machine limits (the main dev PC has about 5.8 GB of RAM)

- Never run the Minecraft client, a Gradle build or daemon and the map editor at the same time. Never run two clients.
- Keep JVM heaps small (1 to 2.5 GB, already set in gradle.properties and build.gradle).
- **Don't close or restart a game you didn't start.** Before launching a test client, check whether a Minecraft window is already open. If it is, the owner may be playing: ask first. Stop only processes you started, by their id, and close Minecraft with CloseMainWindow rather than killing it.
- **Saves:** don't touch the player's saves ("Test World", "New World" and the like) or the "Corinthio High Country" region data. Use a save of your own for tests.

## Editing and tools

- **Editing files:** use the editor tools, or perl for mechanical changes. In PowerShell 5.1 never use Set-Content or Get-Content on source files: they double-encode UTF-8 and add a BOM that breaks javac.
- **Languages:** no Python. The scripts are Perl, Java single-file programs, PowerShell and Bash.
- **Asking first:** ask before pushing to GitHub, making a release or downloading anything. When you ask about a download, give the file name, the source and the size.
