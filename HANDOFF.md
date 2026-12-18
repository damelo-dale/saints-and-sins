# Handoff (2026-12-17)

Read CLAUDE.md and DESIGN.md first. Nothing below is committed yet (last push: v0.2.0).

## Done this session (builds clean, uncommitted)
- **Sons opening** (Scripts.java `sons()`):
  - Execution has one prisoner; you are charged with "Sedition and Invasion".
  - The prisoner is hanged through the trap, then a pause, then the wyrm comes.
  - 22 Sons (r0..r9); rings are 4 men each.
  - "RETREAT!" call; the Wheel flee into the woods and are removed.
  - The Sons dismount after the rout; all horses go to the tower.
  - The men stand 10 blocks back from the net; the Marshal's shield is about 5 blocks out in front of the head.
  - Head landing is computed from dragon2's position and yaw (`hd[]`).
- **Pathing:** Prologue.Run `solid(x0,x1,z0,z1)` / `freeOf(id)`. Ground walks go round the boxes (scaffold and tower).
- **Netted wyrm:** slow yaw sway (server) and yaw smoothing (client Cine).
- **Camps**, built once per world via Landmarks `VERSION=7`:
  - SonsCamp.java (Holy Cross).
  - Camps.java: Eastwatch, Free Fork, the Wheel's waystation, the Seven Devils gate, seven shrines.
  - Tower methods were taken from two mcbuild.org blueprints, studied only (in the scratchpad, not in the repo).
- **Command:** `/corinthio join <faction> [sin]` (op) sets your faction and sends you to its start.
- DESIGN.md has sections on the Sons opening and the faction start camps.

## Camps tested in game (2026-12-18)
- All camps and `/corinthio join` work. Landmarks is now `VERSION=8`.
- `Camps.sited()` moves a camp to the nearest spot with no mapped building and no water within its reach. It is used for Free Fork (moved 14) and the Wheel (moved 80, out of Banner Elk where it had cut a brick building).
- `yard()` now fells trees on the bank ring so no leaf walls hang over the yard.
- In ClaudeTestWorld the old Wheel and Free Fork builds are still standing at their old spots.

## Not verified in game
- The hanged man's final pose (y 1.75, pitch 35).
- The Marshal landing on the head (log line "Marshal lands on the wyrm's head").

## Open ideas
- Spiral slab stair round a central post, and a timber-framed top storey for towers.

## Gotchas
- **Test save:** quickplay needs a save name with no spaces. Rename "Claude Test World" to `ClaudeTestWorld`, launch with `--quickPlaySingleplayer ClaudeTestWorld`, then rename it back. Click "I know what I'm doing!" on the experimental-settings prompt.
- **Chat in the client:** T doesn't open chat. Use `/`.
- **Quickplay:** each launch gets a new random player name, so you go through character creation every time. Keyboard flow:
  1. Quiz: Tab, Enter ×10.
  2. Shift+Tab, Enter (calling).
  3. Enter, Shift+Tab, Enter (Sons).
  4. Shift+Tab, Enter (race).
  5. Shift+Tab, Enter (Begin).
- **Check before driving a window:** confirm the Minecraft window belongs to saints-and-sins with `Get-CimInstance Win32_Process` (command line). Another project's client was once mistaken for the test client.
- **Tokens:** the user is token-sensitive. Keep replies short and avoid screenshot test loops unless asked.
