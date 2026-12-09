# G3D — the game teaches: the next goal on the HUD, the evening review in the chronicle

Two things the backend had and the running game did not use: the goals model (intent 04, LE-052/053/055) and the
session review with the field guide's trading mistakes (LE-056/057/300/324, table B of
`docs/teaching/field-guide-lessons.md`).

Self-run short demo (day one only, ≈ 3 minutes; fresh exchange on another port, in-memory journal):
```
make dev PORT=8091 JOURNAL=memory
cd game3d && godot --path . --resolution 1920x1080 --always-on-top -- --server=http://localhost:8091 --demo=../docs/demo/g3d-teaches --short=1 --name=Aika
make stop PORT=8091
```
`--short` plays Act I, Mara's plan and the Ladder with the Anchor, buys one more unit with no Anchor over it, then
goes straight to the Chronicler. The demo writes the game's save file (`user://m3_day.json`) like the full demo.
"Before" pictures are the full M3 demo's (`docs/demo/m3/`, `docs/demo/M3.md`).

## 1. «Что дальше?» — the one next goal over the day's flow bar
`GameHud` (the overlay every scene adds) shows `Goals.next(state, Game.ctx())` with the goal's hint, ru/en, and
repaints when the flow, the day log or a guard fact (provisions, the plan, the Anchor) changes; a new goal glows
brass for a moment. `Game.ctx()` now gives the goals model the day and whether an order filled today.

| Before (M3) | After |
|---|---|
| ![](m3/01-harbour-captain-walks.jpg) | ![](g3d-teaches/01-harbour-captain-walks.jpg) |

Through day one the line follows the player:

| Step | Goal line |
|---|---|
| New game | ![](g3d-teaches/01-harbour-captain-walks.jpg) Buy provisions for six moons |
| Provisions bought | ![](g3d-teaches/03-act1-provisions.jpg) Make a voyage plan with Mara |
| Plan approved | ![](g3d-teaches/08-mara-approves.jpg) Place your first order on the Ladder |
| Cargo bought | ![](g3d-teaches/10-hall-fees.jpg) Set an Anchor on your cargo |
| Anchor set | ![](g3d-teaches/11-hall-anchor.jpg) At the wheel: sail out or stay |
| Back on the quay | ![](g3d-teaches/14-harbour-goal-chronicle.jpg) In the evening read the Chronicler's review |
| The chronicle | ![](g3d-teaches/15-chronicle.jpg) Close the book of the day and start a new day |

A refusal of the day loop now says what removes it (`Goals.for_refusal`, LE-055): «Груз без Якоря (стоп-лосса) —
Мара не выпустит в море. → Что сделать: Поставь Якорь (стоп-лосс) на свой груз в зале Биржи.» (unit-tested in
`test_goal_hud.gd`; the demo hits no refusal).

## 2. The session review in the evening chronicle
`chronicle.gd` asks the exchange once for `GET /session-review?from=<day start>` and adds, before the Chronicler's
disclaimer: the measures of the day's orders (count, with a «why» note, in profit, result, mean R) and, in the margin,
one line per trading mistake found (`ReviewLines`, every code of the contract worded in ru and en; the numbers are
the server's `detail`, unchanged). It describes what the captain did, never what to buy. Without the exchange the
chronicle goes on without it.

| Before (M3) | After |
|---|---|
| ![](m3/25-chronicle.jpg) | ![](g3d-teaches/16-chronicle-review.jpg) |

English: ![](g3d-teaches/17-chronicle-en.jpg)

The unit bought without an Anchor shows twice: B7 «no exit plan» (106 in the hold, 105 under the Anchor) and B6
«averaging down» (bought below the average cost of a losing hold). The first B6 line is the plan order itself, which
filled at several prices — see Not verified.

## Not verified / open
- B6 fires inside one market order that sweeps several price levels (its later fill counts as "added to a losing
  position" at a slightly lower price). That is the backend detector (`TradingMistakes`), not the game; left as is.
- The goal line is text with a shadow like the other HUD prompts; on the sandy quay in daylight it is faint
  (picture 14). A backing panel would be a new visual element — Aika's call.
- The review is shown as the Chronicler's text lines, not as a comic page: a comic page needs new panels.
