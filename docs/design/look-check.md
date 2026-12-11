# How agents check a look change in `game3d/`

The concept sheets in `concepts/` are Aika's approved designs. Twice, comic panels went back to agents because only
her eye compared them with the sheets. This page is the loop that comes before her eye: **checks in code first, then a
reviewer that did not write the change, then Aika — only for what the sheets do not cover.**

## 1. Machine checks (run on every change, in CI)

`make test-game3d` (GUT, headless; CI runs it) includes:

| Test | What it holds | Data |
|---|---|---|
| `tests/unit/test_look_palette.gd` | every colour a costume role or an island paints with is within ΔE 12 (CIE76) of a swatch on its sheets, or is an exception in `DECISIONS.md` (`- palette exception: <scope> #<hex> — why`); every costume role and every island is mapped to its sheets | `game3d/data/look/sheets.json` — the palettes as written on the sheets, transcribed once; the role → sheets and island → sheets maps; per-role crops |
| `tests/unit/test_look_balloons.gd` | on the rendered comic panels no balloon covers a drawn face (`ComicShot.face_box`, in every language the talk is shown in); a panel picture whose mouths are not where the renderer would put them now is stale; the same without pictures (the page's own layout) | `game3d/art/comic/tails.json`, `game3d/data/talks.json`, `game3d/data/cutouts.json` |

What the checks flagged when they were written is in `game3d/data/look/known.json`. A **new** finding fails the
test; a known one that was **fixed** fails too, until it is taken out of `known.json` — the list only shrinks.
Do not add to `known.json` to make a test pass: either fix the colour, or ask Aika and write the exception in
`DECISIONS.md` (an exception also covers the shades within ΔE 4 of it: island grass and rock are one colour jittered
into many). `make look-known` prints what the checks flag now in the same shape, to compare. One shade folds into a
known finding within ΔE 4, so a new colour that close to a known one is not caught; the known list is a debt, not an
allowance.

How the palette check reads a colour: the albedo of every material of the built figure or town (vertex colours
included), emission colours and the colour uniforms of shaders (a uniform left at its default is read from the
shader's code), plus the island's `IslandStyle` row. What it does not see: the pyramid island's later stages (only
stage 1 is built), Spark Harbour's scattered props (`_dress`: signposts, crates, notice board), and a role's other
coats than its first in `talks.json` (the game tints a coat by at most 12 %). It is the colour
**before** the island's technique shader: on islands whose shader remaps colours (crypto's pixel palette, noir) the
picture can follow the sheet better than the albedo does — the golden views and the judge cover that.

## 2. Pictures (need a visible window: run on Aika's Mac, not in CI)

The renderer does not draw headless, so these targets open a small 1280×720 window for about a minute and close it
when the shots are taken. It is not kept on top: macOS does not draw a covered window, so leave it uncovered — a run
whose window was not drawn says so ("the window is not drawn … stale") and its pictures must not be used. Never
touch Aika's own running game or the exchange on 8080.

A cloud session can take the same pictures without a GPU (`make render-cloud`, `game3d/README.md`): use them for
layout, not as the look's reference, and never compare them with `tests/golden/` (the wrapper refuses `--golden`).

- `make sheet-check ROLE=<role>` or `ISLAND=<id>` (`OUT=/tmp/le-look` by default) writes `<OUT>/<name>.png`: the
  sheet (cropped to the role on sheets of several people) on the left, the game's render on the right — front, side
  and back of a figure on its own island, or three fixed views of an island — both labelled; under them the sheet's
  palette and every colour the game paints with, off-palette ones crossed in red. Make one **before** and one
  **after** the change. `ISLAND=harbour` shows the square, the houses and the wharf; `ISLAND=ship` the ship at the
  pier (sheet 67). A run whose window was not drawn exits 1 and says so.
  Examples: `docs/demo/look-check/noir_broker.jpg` (a role cropped from a sheet of four), `crypto.jpg`, `harbour.jpg` (islands).
- `make look-golden` renders one key view per island (`SheetCheck.GOLDEN`) and compares it with
  `game3d/tests/golden/*.png` (384×216): it fails when the mean channel difference is over 0.006 or more than
  0.8 % of the pixels changed (two runs of the same code: mean ≤ 0.0008, ≤ 0.24 % changed). 0.8 % is about a
  120×70 px patch of the 1280×720 view: a smaller local change (one shop sign) can pass — the golden views guard
  against an island's change leaking into another, they do not replace looking. The people are taken out of these
  views, so a costume change never shows here (the palette test and `sheet-check` cover costumes). It is a make
  target, not a CI test: it never runs by itself. A change meant for one island must leave the others' views alone.
  When a look change is approved, `make look-golden-update` (or `ONLY=<island>`) writes the new golden pictures in
  the same PR; a frame that was not drawn is never written.

## 3. The independent judge

After the checks are green and the before/after pictures exist, a reviewer subagent that did **not** write the change
looks at them. It gets only: the task, the sheet(s), the before and after `sheet-check` images, the `look-golden`
output, and this checklist. It answers each question **yes / no / can't tell** with one line of what it saw. It does
not score, rank or suggest a redesign.

### Checklist (copy the questions that apply)

Silhouette — first, as the sheet rules say:
1. Is the hat the sheet's hat (shape: tricorn / wide brim / cap / scarf / bare; size against the head)?
2. Does the coat end where the sheet's coat ends (hip, knee, calf, floor) and open or close as on the sheet?
3. Is there a sash / belt / apron where the sheet has one, and none where it has none?
4. Are the boots / shoes / stockings the sheet's (boot tops, height)?
5. Do the proportions read as on the sheet (tall, stocky, child, old; head size)?

Colour — second:
6. Is every large area (coat, trousers or skirt, hat) the sheet's colour for it?
7. Are the crossed (off-palette) swatches in the `sheet-check` image new in this change?
8. On a noir / pixel / toy / oil island: does the picture keep to that technique's colours?

Faces and panels:
9. Does any balloon, plate or caption cover a face on a panel in the after images?
10. Is any face cut at the top of a frame, or a card or oval cut by the frame?

Leaks:
11. Did a technique leak to another island (an outline, palette, pattern or shader look of one island visible on
    another's view)? `look-golden` should say which views changed — is every changed view one the task named?
12. Does the change add anything the sheet does not show (a garment, a prop, a sign with words)?

Anything answered "can't tell", and anything the sheets do not cover, goes to Aika as a before/after pair with the
question — it is never decided by the agent or the judge.

### The judge's prompt

> You review one look change in the game «Летопись Ветров» against the concept sheets it must follow. You did not
> make the change. Task: <the task, one paragraph>. Sheets: <paths in docs/design/concepts/>. Before: <sheet-check
> image>. After: <sheet-check image>. Golden views: <look-golden output, and the changed pictures>.
> Answer each question below with **yes**, **no** or **can't tell**, and one line of what you saw that decides it
> (where in which picture). Do not score, rank or propose changes. Do not judge taste — only whether the after picture
> matches the sheet on that point, and whether it is worse than the before picture on it.
> <the checklist questions that apply>
> End with: the questions answered "no" or "can't tell", one line each.

The implementer fixes the "no"s and runs the loop again; "can't tell"s go to Aika with the pictures.

## Findings when the checks were written (2026-12-10) — follow-ups, not fixed here

All of them are in `game3d/data/look/known.json`; nothing in the game was changed by the task that added the checks.

**Comic panels.** On the rendered panels no balloon covers a face (171 faces checked) and no picture is stale.
Without the pictures (if `art/comic/` were deleted) the page's own layout puts a balloon over 28 faces
(`balloons_without_art`): the fallback would need the renderer's face-stepping before the pictures can be dropped.

**Colours of the figures.**
- The skin `#d9a882` of every human stand-in is on none of the people sheets (35 roles). Question for Aika: is skin
  outside the palette rule, or should each sheet's skin be taken?
- Hair `#5a3a26` (and grey `#9a9a96`, boots `#6b4630`) recur on islands whose sheets do not have them (deco, crypto,
  toy, pyramid, oil roles).
- The noir islanders carry brass `#d9a441` (buckles; `Costume.metal`) on a black-white-red sheet.
- Pyramid people use brass and `#e1b04a` gold, `#ffffff`; the sheet's swatches are sampled pastels (no codes written).
- Oil people: linen `#efe9da` and very dark browns are off the six-colour sheet 63 (its swatches have no codes).
- The Chronicler (sheet 26): nine colours, mostly the feather robe's slate blues and the lantern glow.
- Spark Harbour's people: Mara (5 colours), Olva (2), the stocky sailor's knit cap and sash (2), the old sailor's
  slops, the townsman's waistcoat and cane, the child's grey.

**Colours of the islands.** Every island town shares the floating-island base — grass `#7fb069`/`#4b784d`, rock
`#684638`/`#96684a`, timber `#8a5a3c`, ether crystal `#7fe3ff` — from `game3d-style.md`, which the later islands'
sheets do not show (crypto, race, pyramid, shorts, index, amber, silk). Beyond that: Amber Cliff 33 colours
(watercolour house tints), Silk Reach 33 (the harbour's houses and flowers, before the katazome shader), Spark Harbour
28 (sheet 24's palette is short), Index 21, Crypto 22, Race 18, Pyramid 18, Shorts 13; the ship 5 (lantern glows,
and the flag's cloth `#101010` — darker than sheet 67's darkest swatch).
Whether the base belongs on every island is a question for Aika.

**Sheets.** Several sheets have no hex written (28, 30, 41, 45, 46, 59, 63, 66, 67, 73, 74, 76, 78, 79): their
swatches are sampled from the scan and are rough (`sampled` in `sheets.json`). The noir sheets disagree on the red
(`#c4302b` on 35–37, `#ff0000` on 38 and 40); the race and Dutch sheets give one name different codes from sheet to
sheet. Sheet 60's brick red `#9a3626` is hard to read.
