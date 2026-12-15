# 0048. Model the people of «Летопись Ветров» on a parametric rigged body and move them with animation clips

- Status: Proposed — the prototype (the captain) is in the game behind `-- --rigged`; Aika chooses before any other
  role is built (Gate 2 of the visual-quality brief, 15.12.2026). Not to be accepted until she has.
- Date: 2026-12-15
- Would amend: [0024](0024-game3d-stylised-lowpoly-with-ink.md) — "people are built in code, faceless, read by silhouette".
  Builds on the options of the draft ADR-0046 (PR #423, not merged): this is its option A, made concrete and stylised.
- Pattern(s): Strategy (`Walker` ↔ `Actor` behind the same calls), Builder (a role's data → a model), Adapter (clips
  of another skeleton baked onto ours)

## Context
Aika finds the people «made of cubes»: bodies built in code have no face, no hands, garments rigid on one bone each,
and a computed gait that moves 9 bones. Her brief (15.12) asks for real, expressive characters with real skeletal
animation, inside the look of the concept sheets and each island's technique, built by agents by script, with
nothing downloaded without her yes. She said yes to: Blender 4.5 LTS, MPFB 2, the MakeHuman CC0 packs (system assets,
faceunits01, visemes02, hair01) and Quaternius' Universal Animation Library 1 and 2 (free tier, CC0); that built
models and the baked clip library may be committed; and that the newer sheets win for Mara (08) and Olva (10).

## Decision
**Bodies.** A role is data (`game3d/tools/people/roles.json`: MakeHuman macro values, shape targets that push the
body towards the sheet — a larger head and eyes, the sheet's build —, the sheet's colours, a list of what is worn).
`tools/people/build_role.py` (Blender headless + MPFB) makes the body on MakeHuman's "game engine" rig (53 bones with
fingers; the bone names the game already uses), bakes the shape in, loads 31 ARKit-style face shape keys, and
dresses it without any downloaded clothes: what lies on the body (shirt, breeches, boots) **is the body's surface**
pushed out and coloured, so it bends exactly like the body; what stands off it (coat and skirt, cuffs, collar, sash,
hat, hair, gear) is modelled from measurements of that body and weighted to its bones. **The face is drawn, not photographed** (Aika's choice of 15.12: «painted from the sheets»): MakeHuman's textured
eyeballs and eyebrow cards are replaced by eyes built as geometry (a white ball, a clear iris, a pupil, a point of
light), and the front of the head carries one small painted picture (1024², our own, made by the build script):
its colours are taken from the pixels of the comic sheet (the lit skin, the skin in shade, the pen's ink, the
blush), and its features are drawn in the sheet's manner (written as strokes in the build script, not traced from
the drawing) — thick tapering brows above the eyes, a heavy line on the upper lid,
the shaded side of the nose and the nostril, the line where the lips meet and the lower lip's shade, a blush on
the cheeks — painted where this head's own features are (found from what the face units move and from the
eyes' place), so the paint sits on any build of head and moves with every expression. The face units are files of vertex numbers of the whole base mesh:
they are read while the mesh still has those numbers and attached at the very end by number (the first build
attached them after deleting the bare feet, and the left half of the face moved the left hand instead; a test now
checks that both sides move and nothing below the collar bones does). The comic's six moods are pushed past 1 on those keys and made
asymmetric where the sheet's are (one brow up for sly, the inner brows up for worried); the eyes and everything
round them are grown by 45 % about their centres (lids, socket, eyeball, and what the face units do there), a dark
mouth with a row of teeth sits behind the lips, and each grown eyeball is set just behind where its lid lies when
shut, so a blink closes over it (tested on the mesh). This is the one exception to «flat colours, no textures»
(DECISIONS.md, 15.12.2026): a face picture derived only from our own sheets. Everything else is flat palette colour; the painted face is the only picture. Output:
`game3d/people/<role>.glb`, committed (the captain: 31.0k triangles, 1.6 MB), so CI, cloud runs and Aika's checkout need no Blender.

**Motion.** `tools/people/bake_clips.gd` bakes the libraries' clips onto our rig offline (the two rests differ: theirs
a T-pose with a straight back, ours arms down with a standing person's back; each bone gets the library bone's turn
since rest, from the pose in which our body stands like theirs; the library's standing lean is taken off the trunk).
Rotations and the hips' travel only, so one library (`game3d/people/clips.res`, 25 clips, 1.15 MB) fits every build.
In the game `Actor` plays them through an AnimationTree: idle, walk, jog and run, each moving clip played faster
or slower so that its feet match the ground (its pace is measured on our own body when it is baked: how fast a foot
goes back while it is down; the library's root motion is the cross-check; two clips are mixed only in the short
bands where one gait becomes the next). What the free libraries have no clip for is made over the clips: turning on
the spot (planted feet stay, the legs step round by IK), a lean into the start and back into the stop, a wave and
a pointing arm (the arm's bones aimed and eased). In the harbour a modelled captain waves to a stroller he starts
a talk with, points at the ship as the chart opens, and talks with his hands while a page is open; the comic
renderer gives a modelled speaker the line's mood and talking hands. Also talking on the
upper body, one-shot gestures, the look at somebody, the comic's six moods and blinking on the face.

**Seams.** `Proc.figure` returns the model when a role has one (`People`), else the figure built in code; `Walker.attach`
returns an `Actor` for a model. Everything else — `Mover`, `Nav`, the captain's camera, talks, the island's ink pass
(screen-space: a model is redrawn in every technique with no material work) — is untouched. Until this ADR is
accepted the models show only with `-- --rigged` (`People.on`).

## Why this and not the alternatives
| Alternative | Why not (now) |
|---|---|
| Keep bodies built in code (ADR-0024) | what Aika dislikes; no face, hands or soft joints are reachable that way |
| MakeHuman as it is (realistic skin and clothes; 0046 A, mock-up in PR #423) | photographic faces and modern clothes against ink-and-watercolour sheets |
| Paper cut-outs of the sheets (0046 B) | the approved drawings exactly, but ~39 turnaround sheets to draw, pops between three views, flat light, and no real walk: fails the brief's animation bar |
| Code bodies painted from the sheets (0046 C) | needs B's sheets and per-role tuning; the first try was far from the sheet |
| A CC0 character pack (Quaternius, KayKit, Kenney) | no faces, another artist's proportions: reads as an asset pack; Quaternius' base stays the fallback |
| Godot's import-time retarget (BoneMap + humanoid profile) | renames our bones (the game looks bones up by name) and its settings live in `.import` files written by hand; a baked library is one tested tool and a 1 MB file |
| Mixamo, Ready Player Me, VRoid | redistribution terms / gone / another style |

## Pros
- A new person is a block of JSON and a build, not a modelling session; age, build and sex come from MakeHuman's own sliders.
- Real anatomy, fingers, a face that can show the comic's moods; clothes that cannot poke through.
- One clip library for every build; adding a clip is a line in `clips.json`.
- No runtime dependency: two committed files a role and a library.

## Risks and costs
- **Where the captain still differs from sheets 01 and 07** (four independent judges' lists over the rounds): the
  face is a painted 3D face, not the comic's ink drawing — the jaw is soft and has no drawn line, the skin has no
  hatching, the painted lines do not change with the island's technique beyond what the ink pass does to
  everything, and in the game's light the skin is greyer than the sheet's peach; in the world, at the distance of
  a talk seen by the game's own camera, the face is some twenty pixels tall and the moods cannot be read there —
  they read in close-ups, less well in the comic's panels: in the two-person panels he stands side-on to the camera
  and small, next to a drawn portrait of the other speaker (two ways of drawing in one panel) — the panels' staging
  was made for portraits and has to be redone for models; the brows are painted angled, so his resting face is
  stern; neutral and sly are the closest pair; the iris is the palette's blue, not sampled from the sheet; the hair is wavy tufts, still with hard edges;
  the shirt's edge under the coat is ragged where the coat's shell was cut; the boots are simple with long toes;
  the sash, spyglass and pouch are plain shapes.
- Known and not fixed in the prototype (the last independent check): a wide-open mouth (surprised, angry) shows
  grey beside the small dark of the mouth; under the comic panels' filter his eyes go dark, so «happy» can look
  sinister and «worried» barely reads; the wave and the pointing arm play as a page or the chart opens, mostly
  behind them; specks show in the hair and at the temples; the pen lines on the nose are stair-stepped.
- The painted face is fitted to the front of the head by a flat map from metres to picture, good between brow
  and mouth; a very different head (a child, a broad old face) must be looked at before it is trusted.
- An agent cannot sculpt a likeness: a person matches the sheet by hair, hat, build, dress and colour, not as a portrait.
- Turning, starting, stopping, waving and pointing are procedural layers, not captured motion: correct and eased,
  plainer than a clip (no weight shift in the hips on a turn, an open hand when pointing, a lean of 6–12° on a start
or stop; the arm points up to 120° round from ahead and no further). The paid tiers
  (9.99–14.99 USD each, CC0) would add captured turns and 8-direction steps; not needed, not asked for.
- Measured where it shows (a foot's lowest point while it is on the ground, the body moving over the ground): a
  planted foot moves at 0.01 m/s at 0.98, 1.5, 4.2 and 7.0 m/s, and 1–2 cm in a half turn on the spot. A stroller's
  1.5 m/s is the walk clip at 1.5×; the captain's «walk» (4.2 m/s) is the jog clip at 0.7×, his run (7.0) the jog at
  1.15×: his speeds were **not** changed (that would be a gameplay change). Where two clips are mixed (about
  2.2–3.4 and 7.9–8.6 m/s on his body: no speed the game uses) the feet are not timed. Feet are not yet put on
  slopes and stairs by IK (`Walker` does that; `Actor` does not).
- Cloth is weighted, not simulated: the coat's skirt follows the thighs; spring bones are the next step.
- ~41 roles to build; until each is done the crowd is mixed. ~1.5 MB a role in git (≈60–70 MB in the end).
- Blender, MPFB and the packs are needed only to rebuild; their versions are pinned in `game3d/ASSETS.md`.

## How to explain it (teaching note)
Two Strategies behind one interface: the game asks a person to step, look and speak and does not know whether a
computed gait or an animation tree answers. The costly-to-reverse part is the production pipeline — what a new
character costs for the rest of the project — so it is decided on a prototype and an ADR, not by the first code that works.
