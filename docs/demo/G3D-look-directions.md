# game3d — look directions for the people and the comic pages (to choose on 13.12)

Mock-ups, not changes: the game is not rebuilt. Two choices for Aika, each with a Proposed ADR that lists the options
without choosing: [ADR-0046](../adr/0046-game3d-how-people-are-drawn.md) (people) and
[ADR-0047](../adr/0047-game3d-comic-page-look.md) (comic pages). Pictures: `docs/demo/g3d-look-directions/`.

**Which Mara.** The mock-ups of the people use **sheet 03** (older Mara, grey hair, wide hat): it is the only Mara
drawn full length from the front, side and back. The comic pages use **sheet 08** (younger Mara with a headband):
the portraits of every talk. That the two sheets disagree is already an open question (`docs/design/README.md`);
direction B of the people makes it unavoidable — the world would show sheet 03 and the comic sheet 08. (The split already shows on today's pages: panel 1-1 has the in-world Mara with the wide hat
next to sheet 08's headband portraits.)

How the pictures were made: `godot --path game3d --resolution 1280x720 -- --mockup=<dir> --part=people|comic`
(`game3d/tools/mockups/look_mockup.gd`, a tool run like `--comic`; the camera of a panel is ComicRender's own), the
pages by the game's own `ComicPage` (`--talk`) over the mock panels, direction 3's page by
`game3d/tools/mockups/page_layout.html`, the side-by-side boards by `game3d/tools/mockups/board.html`. No download,
no new font, no new asset: everything is in the repo or already in `game3d/assets/` (MakeHuman bodies, ADR-0019).

---

## 1. The people

Each board: sheet 03 (Mara) and sheet 01 (the captain) on the left and right, the game at **play distance** (the
captain's own camera: arm 9 m, pitch −0.32, fov 60), **close** from the side, and **Mara's face**.

The real game for scale (taken through the Godot MCP, the captain next to Mara on the wharf, 640×360 corner window):
![live](g3d-look-directions/live-game-wharf.jpg)

### Now — bodies built in code (ADR-0024)

![now](g3d-look-directions/people-now.jpg)

Faceted shapes skinned to a small skeleton, a long nose for a face, no eyes or mouth; Mara's red headscarf runs
across her eyes. The silhouette follows the sheets only roughly: Mara reads as a hip-length jacket over a
floor-length white panelled skirt (the sheet: one coat to mid-calf over a cream skirt, boots showing), the captain's
tricorn reads as a flat plate from the side. Nothing of the drawing's line, texture or face is there.

### A — a rigged, openly licensed body in our costume

![A](g3d-look-directions/people-a.jpg)

What is shown: the MakeHuman bodies already in `game3d/assets/models/people/` (CC0 exports, ADR-0019; used today
only by `--pbr`) dressed by our own `Costume` roles, in the ink look. **As it fits today, not refitted**: Mara's
headscarf sits over her eyes, the cravat is a ball, the skirt and jacket are the code body's (not sheet 03's coat) —
the garments are placed for the code bodies' proportions. Faces painted from the sheets are **not** mocked:
MakeHuman's own face is shown, and the "trader" body gives Mara long black hair and a young face (the sheet: grey
curls, older).

- Cost: refit every garment builder to the MakeHuman proportions; only 4 bodies exist (child, old man, sailor,
  trader) — more builds (stocky, tall, old woman, the Edge-Chronicles exaggeration of ADR-0024) need the MakeHuman
  app or another source (a download: Aika's yes); a face texture painted after each sheet (07–23 and the islands'
  sheets) per role; the gait (`Walker`) retargeted to the MakeHuman skeleton.
- Risk: realistic bodies and faces against ink-and-watercolour sheets — a different style rather than closer to it;
  the sheets' exaggerated proportions (big heads, long noses, big hats) are hard on a realistic base; an uncanny face
  at close range. A CC0 low-poly character pack was **not** tried: it brings its own look and needs a download.
- The other ~40 roles: each needs a body build (from 4 bases), its garments refitted, a painted face.
- Effort: large — 5–8 agent sessions, plus Aika's review of ~41 faces.

### B — paper cut-outs from the sheets (2.5D)

![B](g3d-look-directions/people-b.jpg)

What is shown: the sheet's own front, side and back drawings, cut out of their paper (flood fill from the crop's
edge, the biggest piece kept), on a card that turns to the camera about its vertical axis; which drawing is shown
follows where the camera stands (the captain seen from behind at play distance shows the sheet's back view); a soft
round contact shadow. Defect of the quick cut: at play distance a little left-over paper shows between Mara's boots
(the flood fill does not reach paper enclosed by the figure; a hand mask or `data/cutouts.json`-style corrections
fix it). The island's ink pass draws over them as over everything else. **Not mocked**: walking. A
Skeleton2D puppet needs each drawing cut into limbs and coat tails by hand; a cheaper first step is a paper-theatre
walk (the card bobs and sways, no moving limbs).

- Cost: per role a **turnaround sheet** (front, side, back; for a puppet also limbs drawn apart). Only sheets 01 and
  03 have one now. Sheets 02 and 04 and the islands' people sheets (36, 44, 50, 56, 63, 76) draw each person once,
  from the front; sheet 63 is painted on a dark ground (no clean cut). The Amber Cliff people (19–23, the merchant)
  have faces only. So ~39 new sheets drawn by the image model from the existing ones and approved by Aika.
- Risk: a card has no depth — seen from above or turning, the change of drawing pops (3 views, 4 with mirroring;
  smooth turning needs 8); lighting does not fall on a flat card (the sheet's own painted light stays); at close range
  the drawn figure in a 3D place has the same "pasted" problem as the comic panels (see comic direction 1/2); the
  captain must be redrawn per island technique (ADR-0025) — the island pass does part of it, not verified beyond
  Spark Harbour.
- Gain: looks exactly like the approved sheets; the same drawings as the comic portraits, so one look for the
  character in the world and on the page — once the sheets themselves agree (Mara 03 vs 08).
- The other ~40 roles: each waits for its turnaround sheet; until then it stays a code body (a mixed crowd).
- Effort: engine side medium — 2–3 sessions (paper figure node, view choice, shadow, outline, bob walk; a puppet
  rig is 1–2 more); the sheets are the long part and depend on Aika's approvals.

### C — code bodies painted from the sheets (replaces "code bodies but much better")

![C](g3d-look-directions/people-c.jpg)

The task's C was "keep the code-built bodies but much better: proper proportions, painted faces, smoother meshes".
Tried as the strongest form of it: the code body keeps its shape, and its surfaces are **painted with the sheet's
own drawings**, projected along the body's axes (front drawing on the front, back on the back, side on the sides),
the face included. First try, no hand tuning, and it shows: the drawings land off the code shapes — Mara's face is an
unreadable collage at close range, sashes break into red fragments, coats read grey rather than navy, the captain's
hat stays a flat plate — the paint smears where drawings meet, and the code nose still sticks out.

- Cost: per role a turnaround sheet (as B) **and** the body rebuilt to the drawing's silhouette so the paint lands
  on the right parts; the projection shader (one, shared); the nose and faceted head replaced by a smooth head.
- Risk: the worst of both — the sheet's paint on a shape that is not the sheet's shape shows every mismatch, and
  every new pose (walking, turning) stretches the paint; getting it close is per-role hand work with no ceiling.
- Gain: stays 3D — real light, any angle, the island techniques and the gait as today.
- The other ~40 roles: as B, plus each body tuned to its drawing.
- Effort: large and open-ended — 6–10 sessions for a look still short of B.

**Not tried:** a hybrid — B's cards at close range and in talks, today's code bodies far away (a level-of-detail
switch); and a CC0 low-poly pack for A (needs a download).

---

## 2. The comic pages — `mara_first`, both pages

The sheets behind the pages: [06 (the comic style)](../design/concepts/06-comic-style.jpg),
[07 (the captain's faces)](../design/concepts/07-faces-captain.jpg), [08 (Mara's faces)](../design/concepts/08-faces-mara.jpg).

### Now (ADR-0037, ADR-0045)

![now 1](g3d-look-directions/comic-now-1.jpg)
![now 2](g3d-look-directions/comic-now-2.jpg)

The rendered place under the comic post-effect, the portrait laid on top untouched: its colours, line and paper
light come from the sheet, the place's from the 3D scene — the cut edge is where the two styles meet.

### 1 — the characters lit into the scene

![lit 1](g3d-look-directions/comic-lit-1.jpg)
![lit 2](g3d-look-directions/comic-lit-2.jpg)

The portrait is multiplied by the island's key light (a little of the place's mean colour mixed in), the side away
from the light a step darker, a thin rim of light on the edge meant to face the light, and its blurred silhouette as a
shadow on the place behind. The effect is subtle at page size, and the independent check could not confirm on 2-3
that the rim and the shadow fall on opposite sides (not verified panel by panel). Tried and dropped: putting the portrait **under** the comic filter
(the filter re-posterises the drawing and doubles its line — the faces got crude).

- Cost: about 40 lines in `ComicRender._panel` (the mock-up's `GRADE` and `SILHOUETTE` shaders), then
  `make comic-panels` for all talks and the look checks. Effort: small — 1 session.
- Risk: low; the light direction per island needs a check on the noir, pixel and oil islands; the grade is subtle —
  it helps, it does not make one drawing of the two.

### 2 — fully drawn panels

![drawn 1](g3d-look-directions/comic-drawn-1.jpg)
![drawn 2](g3d-look-directions/comic-drawn-2.jpg)

The same comic post-effect pushed hard: three tone steps, a heavier line, more halftone and hatching, more of the
lights turned to paper, no lens blur (the hatching is too fine to see at page size). A dark band across the top of
the wide panel is the sky posterised into steps. The 3D shading and the soft focus go; the place reads as flat colour with an
ink line. The portraits as now.

- Cost: new values in `ComicShot.POST` per technique, the depth-of-field switched off, a re-render. Effort: small —
  1 session, plus tuning the other seven techniques.
- Risk: the line is a filter line, not a drawn one — it wobbles on thin things (rigging, rails) and makes the 3D
  bodies of wide shots crude; each island's technique needs its own values.

### 1 + 2 together

![both 1](g3d-look-directions/comic-both-1.jpg)
![both 2](g3d-look-directions/comic-both-2.jpg)

### 3 — a better page (over 1 + 2)

![layout 1](g3d-look-directions/comic-layout-ru-1.jpg)
![layout 2](g3d-look-directions/comic-layout-ru-2.jpg)

English: [page 1](g3d-look-directions/comic-layout-en-1.jpg), [page 2](g3d-look-directions/comic-layout-en-2.jpg).

What changes against "now": an **establishing band** across the top, then medium and close (page 1), and a tall
low-angle panel against two stacked ones (page 2); **slanted gutters** and frames of several sizes; panels rendered
for their own shape (the mock-up renders each at its frame's size); **tails that point at the mouth and stop short of the head** (above it on 1-3 and 2-3, beside it on 1-2 and
2-2); **lettering in capitals** (the current OFL font, Comic Relief, in caps with a little spacing — no new font),
glossary terms in red; a **narrator caption** in the corner instead of a separate box; **linked balloons** for one
speaker's long line; **the first speaker stands left** (panel 1-3 is mirrored so the captain, who speaks first, is
on the left and the balloons read left to right). Defects: on 2-3 the linked balloon touches the top of the captain's
hat; the wide band has the posterised dark sky of direction 2. The name plates are gone (a caption can name the speaker the
first time).

- Cost: page templates as data (`talks.json` or a new `data/pages.json`): panel polygons per template, the renderer
  rendering at the frame's shape, `ComicFrame` drawing polygons and slanted gutters, balloon placement against the
  new shapes, linked balloons, capitals, the staging rule. `comic_frame.gd` and `comic_page.gd` are being changed by
  the chronicle debrief (#388): after it merges. Effort: medium — 3–4 sessions, and the balloon-over-face test
  (`test_look_balloons.gd`) extended to the new shapes.
- Risk: Russian lines are long (page 2's last line needs two balloons); a template that fits one talk may not fit
  another — templates by the number of panels and their shots, with the current grid as the fallback.
- A new lettering font is optional: a candidate must have Latin, Cyrillic and French accents and an open licence, and
  needs Aika's yes (none downloaded).

---

## What the mock-ups do not show

- People: walking and turning (B, C); the other islands' techniques on B/C; A refitted; painted faces on A.
- Comics: the other talks and islands; direction 3 in the game (it is an HTML page over the mock panels).
- The cut-outs' own defects show in every direction (the captain's hat brim has a square corner on 2-2 and 2-3:
  `data/cutouts.json`, not a look direction).
