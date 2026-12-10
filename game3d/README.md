# game3d/ — «Летопись Ветров» 3D (Chronicle of Winds 3D)

Second game client: Godot 4.7, 3D, Forward+, typed GDScript (ADR-0017). Same world and rules as `game/`;
style guide: `docs/design/game3d-style.md`; **the look follows the concept sheets: `docs/design/README.md`**. Demo with screenshots: `docs/demo/G3D.md`.

M3 vertical slice (`docs/demo/M3.md`, ADR-0023): one game day — Port → Plan voyage with Mara (risk ≤ 1%, the Anchor =
stop-loss) → Trading on the Ladder → Sailing (the clock runs ×60, a storm) → Evening chronicle with replay. Act I
(debt, provisions, garden, fog), spread/fees/liquidity, the Anchor and a gap, the Forge report season, the captain's
glossary (G), the «Реальный мир» board. Islands: Spark Harbour, Silk Reach, the short sellers' island (a noir town; a place and a style for now, ADR-0030), the crypto island (a neon town in pixel art; likewise, ADR-0031), the index island (a canal town of the Dutch Golden Age in oil paint; likewise, ADR-0035), the race island (the Grand Prix of the Winds as an art-deco poster; likewise, ADR-0034), and Amber Cliff — «La Falaise d'Ambre», where
everything is in French (hold T for the translation; `docs/demo/G3D-amber.md`, ADR-0028).

## Run
1. Godot 4.7 on PATH (`brew install --cask godot`). 2. `make dev`. 3. `make game3d`.
The default look is stylised low-poly built in code (ADR-0024) and needs no downloads. The old PBR look: `make assets`
(once, ~170 MB of CC0 art from Poly Haven; ADR-0019), then `godot --path game3d -- --pbr`.
Without `make assets` the game still runs with the old procedural look.
The MakeHuman people are **not** part of `make assets`: build them with `game3d/tools/people/build.sh` (Blender + MPFB) or
copy `game3d/assets/models/people/` from a checkout that has them; without them dressed stand-in figures are shown.
Other server: `godot --path game3d -- --server=http://localhost:8090`. Keys: WASD, Shift (run), mouse, Tab (fly camera), E (interact),
in flight W/S (sail), A/D (wheel), Space/Shift (up/down), E (moor), G (glossary), T (hold on Amber Cliff: translation), V (look: colour / ink outline / engraving), Enter (close a lesson card), F3 (fps), Esc (release the mouse / leave the hall).

## Tests
`make test-game3d` — GUT headless. `tests/unit/test_world_walk.gd` walks a grid over both islands and the hall: nobody
falls, spawns and spots are free, colliders follow the shapes, villagers stay on the ground; the captain is never
trapped and walks through nothing he can see, villagers can finish their strolls (`docs/demo/G3D-walk.md`).
Look checks against the concept sheets (`test_look_*.gd`, `make sheet-check`, `make look-golden`, golden views in `tests/golden/`): `docs/design/look-check.md`.
3D physics is Jolt (`project.godot`): Godot Physics froze walkers on wide flat floors.

## Agents: Godot MCP (see and play the running game)
`.mcp.json` (repo root, this project only) gives Claude Code the `godot` MCP server: `godot-mcp-runtime@4.0.1`
(Erodenn, MIT, run by `npx`, needs Node 20+). It edits scenes headless and drives a running game: `take_screenshot`,
`get_ui_elements`, `simulate_input` (keys, clicks on a Control by name, actions), `run_script` (GDScript against the
live scene tree), `profile_project`. Claude Code asks once to trust the project's MCP servers; prompts inside the
server are off (`GODOT_MCP_DISABLE_ELICITATION`), so unattended runs do not stall.

How an agent plays (attach mode only; never `run_project` without `attach: true`: a game it spawns talks to Aika's
exchange on 8080):
1. Own exchange: `make dev PORT=8093 JOURNAL=memory` (any free port but 8080; check `make ps`).
2. In one message: Bash `game3d/tools/agent_game.sh start --port 8093` (in the background) and
   `run_project {projectPath: "<your worktree>/game3d", attach: true}`. The script waits for the bridge the server
   injects into `project.godot`, then opens the game in a 640x360 window in the bottom-right corner, never on top,
   capped at 30 fps, and hands the focus straight back (`--size`, `--fps`, `--front` to change). It passes `--agent`:
   the game keeps its day log in `user://agent_day.json`, never Aika's `m3_day.json`.
3. Look and play: `take_screenshot`, `get_ui_elements`, `simulate_input` (`click_element: "Start"` enters the harbour),
   `run_script`.
4. Finish: `stop_project` (removes the bridge line from `project.godot`), `game3d/tools/agent_game.sh stop`,
   `make stop PORT=8093`. Don't commit while a session is attached: `project.godot` carries `McpBridge=` meanwhile.
   Only your own worktree's `game3d/`, never Aika's checkout. Screenshots land in `game3d/.mcp/` (git-ignored).

Turn it off: delete the `godot` entry from `.mcp.json` (or disable the server in the session's MCP list); nothing is
installed elsewhere. The window is safe to cover, to send to another desktop (Space) or to ignore: Aika keeps typing.

Measured on Aika's Mac (macOS 26.5, M5, Godot 4.7.2; 2026-12-10):

| Window | Screenshots | Game loop | Focus |
|---|---|---|---|
| Corner 640x360 via `agent_game.sh` (default) | fresh | 30 fps (cap); ~20 % CPU | in front ≤ 0.2 s at start, handed back |
| Covered / off-screen (= another Space) | fresh: the bridge forces a draw (`RenderingServer.force_draw`) | 145 fps uncapped, still 145 after 150 s (no App Nap) | — |
| `run_project` `background: true` (off-screen + flags) | fresh | as above | in front ~1 s: the flag change activates Godot |
| `open -j` (hidden) or `--position -9999,-9999` | fresh | as above | in front 10+ s: Godot unhides, the position is clamped on screen |

Godot 4.7 calls `activateIgnoringOtherApps` whenever it shows its main window (`platform/macos`,
`DisplayServerMacOS::show_window`), so no launch flag keeps it from taking the focus; the script gives it back by pid
(her own game has the same bundle id). An offscreen SubViewport is not needed: a covered window gives fresh frames.
App Nap did not throttle the covered game, so `NSAppSleepDisabled` is not set. Not measured: an actual second Space
(the window is occluded there, the same state as covered). Not tried (new tools or purchases, need Aika's yes): a
virtual display app (e.g. BetterDisplay) or a dummy HDMI plug.

## Playtest
`make playtest` — a bot plays one whole day the way a player does (keys, clicks, the HUD goals; `scripts/playtest.gd`):
the menu, provisions, Mara's plan, an order and the Anchor in the hall, a voyage to Silk Reach and back, the chronicle,
the next morning; then a second run tries each refusal of the day loop (`SCENARIO=day|refusals`). It starts its own
exchange on 8091 (`JOURNAL=memory`) and stops it. After every step it checks: no script error, the day's state, the
HUD goal and that its place is reachable, the money shown = the exchange's `/me`. Out: `build/playtest/<scenario>/`
— `playtest.log`, `steps.json`, a screenshot per step (the window must stay visible); FINDING lines are worth a look
but do not fail the run. `make playtest HEADLESS=1`: no window, no screenshots, about 5 s a scenario — what CI runs.

## Pictures in a cloud session (no GPU, no screen)
`make render-cloud ARGS="--views=/tmp/v --only=harbour"` (or `game3d/tools/render_cloud.sh …`) runs any render flag
below in a virtual screen (Xvfb) through Mesa's software Vulkan (lavapipe), with the same Forward+ renderer, ink
outline and post effects as on the Mac; `ARGS="make sheet-check ROLE=captain"` runs a whole target that way. `scripts/cloud/setup-env.sh` installs the packages. The agent looks at the PNGs it wrote (Read
tool) — it sees what is on screen. Measured in Docker (`docs/demo/G3D-cloud-render.md`): a fixed view ≈ 2.5 s, all
57 `--views` ≈ 2.5 min, `--people` ≈ 15 s, every `--talk` page ≈ 3.5 min, peak memory ≈ 3 GB.
- Good for layout: balloons and their text, faces and portraits, framing, what is on screen, the HUD, crashes.
  Without `make assets` (polyhaven is not on the cloud allowlist) the low-poly look barely changes.
- The playtest with screenshots does not fit yet: at 3–6 fps its real-time waits (20 s for a scene, 5 s for a panel)
  run out. Its logic runs headless (`make playtest HEADLESS=1`).
- Not the reference for the final look: the Mac render is. Cloud pictures differ from the Mac by 1-px outline
  jitter, slightly different shadows and the animation phase (a few fps: the windmill's sails are elsewhere) —
  mean ≈ 0.005–0.023, up to 5.5 % changed pixels against `tests/golden/`, over that set's tolerance. So the wrapper
  refuses `--golden`: cloud renders are never compared with the Mac goldens at the Mac tolerance; a cloud golden set
  would be its own, made with `--fixed-fps 60`: then two cloud runs are pixel-identical, and x86_64 and arm64 Linux
  differ by mean 0.0001.

## World audit and measurements (`docs/demo/G3D-polish.md`)
`godot --path game3d -- --audit=<dir>` (every problem with a picture, `audit.json`; about a minute, `--only=harbour|silk|hall` for one place), `--views=<dir>` (fixed views),
`--gait=<dir>` (idle, walk, run, a doorstep), `--talk=<dir>` (every talk as comic pages; ADR-0027), `--flight=<dir>` (a voyage steered by the compass; ADR-0032), `--stroll=<dir>` (a walking camera, to look for shimmer), `--read=<dir>` (Amber Cliff's prompts and signs, then with T), `--attune=<dir>` (the island's wind restyling the captain, a frame every 0.1 s; ADR-0025), `--people=<dir>` (line-up of the costumes; `--plain` = as downloaded), `--fps=<file.json>` (run at 1920x1080), `--profile=1` (cost of each
effect). `--sdfgi` turns SDFGI on (off by default: it cost ~9 fps and a long frame after every camera jump).

## Layout
| Path | What |
|---|---|
| `shared/` | Symlinks to `game/scripts/` (locale, exchange_api, market_stream, money, book_model, order_draft) — one implementation for both games |
| `scripts/market_stream_3d.gd` | Autoload: extends the shared stream with the `clock` channel |
| `scripts/session.gd` | Autoload: `--server=`, scene fades, fps overlay, `--demo=` screenshots |
| `scripts/sim_clock.gd`, `flight_model.gd`, `ports.gd`, `board_layout.gd` | Pure logic, covered by GUT: the clock, the rules of free flight (ADR-0032), the islands as the ship sees them |
| `scripts/proc.gd`, `archipelago.gd`, `shaders/` | Procedural art: meshes, sky, light, fog, cloud sea |
| `scripts/core/` | M3 pure logic, covered by GUT: `GameFlow` (state machine), `VoyagePlan` (Mara's check), `DayLog` (day events), `SessionFacts` (fold), `Chronicler` (port + template adapter), `Lessons`, `ReportSeason`, `CaptainGlossary` |
| `scripts/game.gd` | Autoload `Game`: the day, its log, plan, Anchor, sync with the exchange, report-season watch |
| `scripts/ui/` | `GameHud` (flow bar, lesson cards, glossary, report banner), `PlanPanel` |
| `scripts/mover.gd`, `walker.gd`, `captain.gd` | Walking for everybody: acceleration, slopes, stairs (`Mover`); computed gait with foot IK — idle, walk, run (`Walker`); the captain with a spring-arm camera |
| `scripts/island_style.gd` | The technique of each island as data: pen and ink, katazome, pen and watercolour (ADR-0026, 0029) |
| `scripts/style.gd`, `shaders/ink.gdshader` | The art style switch (low-poly by default, `--pbr`) and the ink post-effect (`--ink=0|1|2`, key V) |
| `scripts/costume.gd` | Period dress for the MakeHuman people: re-materials their clothes and adds skinned pieces (roles: captain, sailor, trader, townsman, child) |
| `scripts/nav.gd`, `villager.gd` | Navmesh baked from the colliders; villagers who walk it and steer round each other |
| `scripts/solid.gd`, `kit.gd`, `houses.gd`, `decals.gd`, `hall_room.gd` | Colliders that follow shapes; one mesh per building; modular half-timbered houses; grime decals; the hall interior |
| `scripts/world_probe.gd`, `audit.gd` | The world audit (`WorldProbe`) and its runs |
| `scripts/playtest.gd`, `tools/playtest.sh` | The scripted playtest: a bot player for one day, and its runner (`make playtest`) |
| `data/talks.json`, `i18n/talk.csv`, `art/portraits/`, `scripts/core/comic_script.gd`, `comic_reader.gd`, `scripts/ui/comic_page.gd`, `comic_frame.gd`, `comic_faces.gd`, `comic_doodle.gd` | Talks as comic pages (ADR-0027): the data and words, the drawn faces (one per hero and emotion), the reader, the page, the stand-in for people without a sheet |
| `scripts/amber_cliff.gd`, `scripts/core/island_tongue.gd`, `i18n/amber.csv` | Amber Cliff, the French-speaking island (ADR-0028): the town, the island's tongue, its words (`fr,ru,en`) |
| `scripts/index_isle.gd` | The index island (ADR-0035): a canal town — gabled brick houses, a canal with bridges, the Exchange, the coin fountain, sky ships |
| `scripts/race_isle.gd` | The race island (ADR-0034): a banked track in the air on brackets, the timing tower, pit boxes, a grandstand, four sky skiffs as decoration |
| `scripts/wayfarer.gd` | The hero's ship «Попутчик» (ADR-0036): the one realistic thing, drawn after the island's technique; hull, rig, stern, figurehead, wing sails, crystal, flag |
| `tools/cut_portraits.gd`, `data/cutouts.json` | Cuts the comic portraits out of their paper into `art/cutouts/` (ADR-0037); the corrections and each sheet's mouth |
| `scripts/monkey.gd`, `scripts/core/monkey_mind.gd` | The ship's monkey: her body, and her decisions as a pure model (in the rig under way, near the captain ashore) |
| `scripts/crypto_isle.gd` | The crypto island (ADR-0031): neon towers, palms, the Exchange That Never Closes, the wind coin, the three robots |
| `scripts/short_isle.gd` | The short sellers' island (ADR-0030): the slab, crooked houses and towers, the Exchange of Falling Prices, its props |
| `scripts/props.gd` | The props of the props sheet built in code: lamp, stall, crate, barrel, chest, rope coil, bollard, anchor, signboards |
| `scripts/chronicle.gd`, `scripts/demo.gd` | Evening chronicle scene; the self-run demo for screenshots |
| `scripts/main_menu.gd`, `harbour.gd`, `captain.gd`, `hall.gd`, `board.gd`, `voyage.gd` | Scenes (`scenes/*.tscn` are a root node + script) |

## Rules
Same as `game/`: no user-visible literals (keys in `i18n/strings.csv`, ru + en together); scenes never touch HTTP or the
socket, only the autoloads do; money is integer minor units. Windows: clone with `git config core.symlinks true`.
