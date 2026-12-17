# 0047. Choose how a comic page looks: the panel art and the page layout

- Status: Proposed — a draft listing the options; Aika chooses (13.12.2026). Not to be accepted until she has.
- Date: 2026-12-11
- Would amend: [0045](0045-game3d-comic-panels-rendered-in-the-engine.md) (how a panel is rendered) and, for option 3,
  [0037](0037-game3d-comic-pages-second-pass.md) (how a page is laid out and lettered).
- Pattern(s): Strategy by data (post-effect values per technique; page templates as data), Build step for assets (as 0045)

## Context
Aika does not like the talk pages: the drawn portrait cut-outs look pasted onto a flat 3D render and do not sit in
the scene (ADR-0037, ADR-0045, `make comic-panels`), and she dislikes the page itself — frames, balloons, lettering,
captions (`scripts/ui/comic_page.gd`, `comic_frame.gd`). Panels went back twice already (faceless 3D heads, then cards
over faces). The portraits (sheets 06–23) stay the character art.

Constraints: the look checks of `docs/design/look-check.md` (no balloon over a face, palette); no text in the
pictures; a new font needs Aika's yes (open licence, Latin + Cyrillic + French accents); the chronicle debrief (#388)
is changing `comic_frame.gd` and `comic_page.gd` now.

Mock-ups of `mara_first` in each option: `docs/demo/G3D-look-directions.md` §2.

## Options (not chosen; 1 and 2 combine, 3 goes with either)
| Option | What it is | For | Against | Effort |
|---|---|---|---|---|
| Keep (0045) | portrait over the filtered render, untouched | no work | the "pasted" look | — |
| 1. Lit into the scene | the portrait toned by the island's key light and the place's colour, darker on the far side, a rim of light, a cast shadow on the place | small change in `ComicRender`; the drawing stays crisp | subtle: two styles still meet at the edge | small (1 session + re-render) |
| 2. Fully drawn panels | the comic post-effect pushed: three tone steps, heavier line, halftone and hatching, lights to paper, no lens blur | the 3D look goes; the place reads as a drawing | a filter line wobbles on thin things; wide shots' 3D bodies turn crude; values per technique | small (1 session + tuning 8 techniques) |
| 3. A better page | page templates: establishing → medium → close, panels of several shapes and slanted gutters, panels rendered to their shape, tails at the mouth stopping above the head, capitals, a narrator caption, linked balloons, the first speaker on the left | reads as a comic page, teaches through emphasis (terms in red) | touches the files of #388; long Russian lines; templates must fit every talk (fallback: today's grid) | medium (3–4 sessions, after #388) |

## Decision
None yet. Aika picks the panel art (keep, 1, 2, or 1 + 2) and whether the page gets option 3. Then this ADR is
rewritten with the decision and accepted when the re-rendered panels land.

## Risks and costs
Any panel change means re-rendering all talks (`make comic-panels`, a visible window, minutes per island) and the
look checks again; `tails.json` is rewritten with the pictures.

## How to explain it (teaching note)
A post-effect is a Strategy chosen by data (the island's technique picks its values), so a look change is a data
change plus a re-render, not new code per island. Option 3 moves the page layout from code to templates (data), so a
new talk picks a template instead of a new layout routine.
