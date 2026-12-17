# 0046. Choose how the people of «Летопись Ветров» are drawn in the world

- Status: Proposed — a draft listing the options; Aika chooses (13.12.2026). Not to be accepted until she has.
- Date: 2026-12-11
- Would amend: [0024](0024-game3d-stylised-lowpoly-with-ink.md) — "people are built in code, faceless, read by silhouette".
- Pattern(s): depends on the option — B: Flyweight (one card node, many drawings) + State (view by camera angle); A/C: Builder (as today)

## Context
Aika does not like the 3D people: faceless and "made of cubes" (`Costume.stand_in`, 41 roles in
`game3d/scripts/costume.gd`), far from her ink-and-watercolour concept sheets (01–04, 26, 36, 44, 50, 56, 63, 76).
The comic pages already show her drawn faces (sheets 06–23, ADR-0037); she did not ask for one style for both, so the
comic portraits stay the character art either way.

Constraints: the sheets are the source of truth (`docs/design/README.md`); no copying of any game's characters or
look; a new asset pack or download needs Aika's yes; each island has its own technique and the captain is redrawn
in it (ADR-0025, 0026); the engine stays Godot 4.7.

Two facts found while mocking up: only sheets 01 and 03 draw a person from the front, side and back; the other
people sheets draw each person once, from the front (63 on a dark painted ground), and the Amber Cliff people have
faces only. Sheet 03 (older Mara) and sheet 08 (younger Mara of the comic) disagree.

Mock-ups and costs: `docs/demo/G3D-look-directions.md` §1.

## Options (not chosen)
| Option | What it is | For | Against | Effort |
|---|---|---|---|---|
| Keep (ADR-0024) | code bodies as now | no work; 3D light, any angle, every technique | what Aika dislikes | — |
| A. Rigged open bodies | MakeHuman bodies (CC0, already in `assets/`) or a CC0 pack, our costumes on top, faces painted from the sheets | real 3D, proper anatomy, existing gait idea | a realistic style rather than the sheets' drawing; 4 bodies only, garments must be refitted, 41 faces to paint; a pack = download + its own look | large (5–8 sessions + face reviews) |
| B. Paper cut-outs | the sheets' own drawings on cards turned to the camera, the view (front/side/back) by angle; walk as paper theatre first, Skeleton2D puppet later | exactly the approved drawings; one look with the comic portraits | ~39 turnaround sheets to draw and approve; pops between views; flat light; walking is new work | engine medium (2–3 sessions, +1–2 for a puppet); sheets long |
| C. Code bodies painted from the sheets | today's bodies, surfaces painted by projecting the sheet's drawings | stays 3D | needs B's sheets **and** per-role body tuning; paint smears where views meet and stretches in motion; first try far from the sheet | large, open-ended (6–10 sessions) |

## Decision
None yet. Aika picks an option (or a hybrid, e.g. B close up and in talks, code bodies far away). Then this ADR is
rewritten with the decision, the alternatives table kept, and accepted when the first role is built the new way.

## Risks and costs
Whichever is chosen applies to ~41 roles; until each is done the crowd is mixed. The Mara 03/08 question must be
settled before B or C (the world would show one Mara, the comic another).

## How to explain it (teaching note)
Choosing a character pipeline is a costly-to-reverse decision: it fixes what every new character costs (a drawing,
a model, a rig) for the rest of the project. The trade-off here is fidelity to approved art (cards) against freedom
of the camera and light (3D).
