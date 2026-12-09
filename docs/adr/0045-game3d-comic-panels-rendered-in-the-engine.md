# 0045. Render the comic panels in the engine from the game's own islands and people

- Status: Proposed
- Date: 2026-12-09
- Amends: [0037](0037-game3d-comic-pages-second-pass.md) — where a drawn panel (`art/comic/<talk>/<page>-<panel>.jpg`) comes from. How a page is laid out, lettered and read does not change.
- Pattern(s): Build step for assets (a generator run by hand, its output committed), Strategy by data (camera by shot, post-effect by island technique), Pure model + thin scene

## Context
ADR-0037 let a talk's panel be a drawn picture: `ComicPage.art()` loads `game3d/art/comic/<talk>/<page>-<panel>.jpg`
and the game lays balloons, captions and name plates over it; without a picture the frame is put together from a
softened screenshot and the cut-out figures. `docs/design/comic-script.md` (from `tools/comic_script.py`) holds a
prompt per panel for an image model; Aika drew a few by hand in a chat model. 137 panels by hand is slow, the faces
and costumes drift from panel to panel, and every rewrite of a talk means drawing again.

Everything a panel needs is already in the game: each island built in its own technique (ADR-0026 and the island
ADRs), every speaker built in code in the costume of Aika's sheets (ADR-0024, `Costume`), the faces cut out of her
expression sheets (`art/cutouts`, ADR-0037), and per panel the place, the shot, who is in frame and how they feel
(`data/talks.json`). Aika approved rendering the panels in the engine on 2026-12-09.

Limits: no new download, asset source or third-party shader without Aika's yes; no text in the pictures; the people
have no faces in 3D (ADR-0024); a render needs a visible, uncovered window (a covered window gives stale frames).

## Decision
A tool run renders every panel from the game's own world: `make comic-panels` =
`godot --path game3d --resolution 1920x1080 --always-on-top -- --comic=res://art/comic [--only=<talk>] [--panel=<talk>/<page>-<n>]`.
It lives in `scripts/comic_render.gd` (the scene work) and `scripts/core/comic_shot.gd` (pure: sizes, places in
frame, the camera of a shot — unit-tested).

1. **Where.** The talk's island is built as in play (`harbour.tscn` with `Game.island`); the place of the talk is
   where its speaker stands in the game (a keeper's spot, a stroller's home, Mara's pier). Strollers, keepers and
   the captain are hidden; the panel's cast is built again with `Proc.figure` (their costumes) and stood there, the
   first on the left, the second on the right, facing each other — where `ComicFrame` expects them.
2. **Camera by shot** (Strategy by data, `ComicShot.CAMERA`): `wide` — the whole place, full figures small, camera
   far and high; `two` — both from the waist up, camera at chest height across the line between them; `low` —
   camera below the waist looking up, from the knees up; `close` — head and shoulders. The camera stands on the open
   side of the place (a ray from the people to the camera must not hit a wall; else the other side, else closer).
   From each way round the place the camera must see the middle and every head and hip (rays against the colliders);
   the first such way is taken. The heads are framed below the top third, which stays background for the balloons
   and the caption. A `two` shot in a tall frame brings the people closer and stops the camera at 3.4 m.
3. **Faces.** The 3D people stay faceless (ADR-0024), so they appear only in `wide` shots, where faces are small,
   turned three-quarters to the camera (never the back of the head). In every `two`, `low` and `close` shot the
   speakers are Aika's drawn portraits (`ComicFaces`, the line's emotion) laid over the rendered place where
   `ComicFrame` would stand them — a cut-out figure on the frame's edge, its head never cut at the top; a portrait
   card or oval fades into the place at its edges (no box). The balloons are laid out as the page lays them, in each
   language the talk is shown in, and a face a balloon would cover is moved down below it. Each person is decided on
   their own: one with no portrait at all (Amber Cliff's five strollers, for now) is a 3D figure beside the other's
   portrait.
4. **Balloon tails.** The tool knows where each mouth is in the picture (the projected head, or the cut-out's
   mouth) and writes it to `art/comic/tails.json` beside the pictures (they are regenerated together);
   `ComicPage.art_tails` gives it to the frame when the panel has a picture. A `tail` set by hand in
   `data/talks.json` still wins. `make check-game3d-data` checks the file's keys and values.
5. **The comic post-effect** (`shaders/comic_panel.gdshader`, written here): over the island's own technique, flat
   colour (a few tone steps), a dark outline from the picture's edges, halftone dots in the mid shadows and cross
   hatching in the deep ones, both in the island's ink colour, and the island's paper tone in the lights. Its numbers
   per island are read from `IslandStyle` (ink, paper) plus a strength per technique (noir keeps its black, white
   and red; pixel keeps its pixels).
6. **Output.** Textless JPEG at twice the frame's size on a 1920×1080 page (the shape from `ComicPage.LAYOUTS`),
   committed like the portraits; `ComicPage` already loads it and falls back without it. A run prints what it wrote
   and which panels it could not frame.

## Why this and not the alternatives
| Alternative | Why not (now) |
|---|---|
| Keep drawing panels in a chat image model | Hand work per panel; faces and costumes drift; every rewrite redraws; Aika in the loop |
| Image model run locally (mflux with FLUX.2 Klein, Apache-2.0) | 10–40 GB of weights and a new tool = Aika's yes; drift remains without per-hero training. Kept for later as a *finishing* pass over these renders |
| Paid image API (Gemini, …) | Needs a key and billing — Aika's account and money |
| Third-party comic shaders (MIT packs on the Godot forum) | A new source needs Aika's yes; the effect is small enough to write and own |
| Composite at runtime instead of files | Every page open would build an island scene off-screen; files are cheap and reviewable |

## Pros
- The panels show the game's own islands and people in their approved techniques: the comic and the world match.
- Regenerated by one command after a talk changes; no hand step, no outside account.
- The balloon room and the mouths are known, not hoped for.

## Risks and costs
- The 3D figures and the drawn portraits are two looks of one person (Mara and Olva in 3D still follow their older
  sheets); a wide shot and a close-up of one talk can disagree until the figures are rebuilt to the newer sheets.
- A camera can still land inside geometry on a crowded island: the run lists such panels; they are fixed by a nudge
  in `ComicShot` or left to the old fallback (delete the file).
- 137 JPEGs (≈ 30–60 MB) in the repository; regenerating rewrites them all.
- Body language is only the idle stance and turning; poses per emotion are later (open animation packs need Aika's yes).

## How to explain it (teaching note)
The panels are a build artefact: a generator turns data (who, where, which shot) into pictures with the same engine
that draws the game, so the comic can never drift from the world. Camera framing per shot type is a Strategy chosen
by data, and the pure framing maths is separated from the scene so it can be unit-tested. The trade-off: the 3D people
have no faces, so emotion lives in the close-ups that use Aika's drawn faces.
