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
hat, hair, gear) is modelled from measurements of that body and weighted to its bones. Flat palette colours, no
textures but the eyes' and eyebrows' own. Output: `game3d/people/<role>.glb`, committed (the captain: 30.6k
triangles, 1.65 MB), so CI, cloud runs and Aika's checkout need no Blender.

**Motion.** `tools/people/bake_clips.gd` bakes the libraries' clips onto our rig offline (the two rests differ: theirs
a T-pose with a straight back, ours arms down with a standing person's back; each bone gets the library bone's turn
since rest, from the pose in which our body stands like theirs; the library's standing lean is taken off the trunk).
Rotations and the hips' travel only, so one library (`game3d/people/clips.res`, 25 clips, 1.15 MB) fits every build.
In the game `Actor` plays them through an AnimationTree: idle, walk, jog and run, each moving clip played faster
or slower so that its feet match the ground (its pace is the travel of the root in the library's root-motion
file, scaled to our legs; two clips are mixed only in the short bands where one gait becomes the next), talking on the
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
- **Where the captain still differs from sheet 01** (a reviewer's list): the hair is hanging locks, not the sheet's
  tousled waves; the cuffs have no buttoned turn-back and the coat's back no half-belt; one row of small buttons a
  side where the sheet has pairs; the boots are blocky with long toes; the sash, spyglass and pouch are simple
  shapes; the lips' colour is not one of the sheet's swatches.
- **The face is the weakest part today**: MakeHuman's realistic face in flat colour reads as a mask close up (small
  eyes, a patchy lip line). It needs its own stylisation pass (larger eyes, a drawn lash line, a cleaner mouth) before
  roll-out; if that cannot be made to please, the fallback is to keep close-ups to the comic's drawn portraits.
- An agent cannot sculpt a likeness: a person matches the sheet by hair, hat, build, dress and colour, not as a portrait.
- The free clip tiers have no turns on the spot, no start/stop, no pointing or waving, no 8-direction steps: turning
  shuffles the walk in place; the rest are scripted or wait for a paid tier (9.99–14.99 USD each, still CC0).
- Measured where it shows (a foot's lowest point while it is on the ground, the body moving over the ground): the
  foot slides at 0.02–0.03 m/s walking (0.98 and 1.5 m/s), 0.41 m/s at the captain's 4.2 m/s and 0.69 m/s at his
  7.0 m/s run (about 10 %: the jog clip plays that much too fast). A stroller's 1.5 m/s is the walk clip at 1.5×, the
  captain's «walk» is a jog: the game's speeds are a mechanic and were not changed. Where two clips are mixed
  (2.3–3.2 and 7.4–8.1 m/s on his body: no speed the game uses) the feet sink up to 8 cm. Feet are not yet put on
  slopes and stairs by IK (`Walker` does that; `Actor` does not).
- Cloth is weighted, not simulated: the coat's skirt follows the thighs; spring bones are the next step.
- ~41 roles to build; until each is done the crowd is mixed. ~1.5 MB a role in git (≈60–70 MB in the end).
- Blender, MPFB and the packs are needed only to rebuild; their versions are pinned in `game3d/ASSETS.md`.

## How to explain it (teaching note)
Two Strategies behind one interface: the game asks a person to step, look and speak and does not know whether a
computed gait or an animation tree answers. The costly-to-reverse part is the production pipeline — what a new
character costs for the rest of the project — so it is decided on a prototype and an ADR, not by the first code that works.
