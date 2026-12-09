# G3D — comic panels rendered in the engine (ADR-0044, Proposed)

All 137 panels of `game3d/data/talks.json` rendered from the game's own islands and people, textless, into
`game3d/art/comic/` (+ `tails.json`, where each mouth is). The page letters, balloons and name plates are the game's,
laid over them as before. Regenerate (about 5 minutes, a visible window that nothing covers; `make assets` first):
```
make comic-panels            # all
make comic-panels ONLY=mara_first,keeper_first
```
To go back to the frames put together from the scene and the cut-out figures, delete the files.

**How a panel is made.** The talk's island is built as in play; the strollers, keepers and the captain are taken
away and the panel's cast is built again in their costumes where the speaker stands, the first on the left, the
second on the right. The camera follows the shot: `wide` far and high, `two` at chest height across them, `low`
from below, `close` head and shoulders. A close-up of somebody with an expression sheet is the place with Aika's
drawn face laid over it; everybody else is the faceless 3D figure (ADR-0024). Over the island's own technique goes a
comic pass written for this (`shaders/comic_panel.gdshader`): flat tone steps, a line from the picture's edges,
halftone dots in the mid shadows, hatching in the deep ones, the island's paper in the lights — softer where the
technique has its own texture (watercolour, oil, pixels).

## Before / after — the first page of eight talks, one per island (English)
Before: the frames as the game puts them together now (a blurred screenshot behind, the cut-out figures).
After: the rendered panels.

| Island, shots | Before | After |
|---|---|---|
| Spark Harbour — wide, close, two | ![](g3d-comic-render/mara_first-before.jpg) | ![](g3d-comic-render/mara_first-after.jpg) |
| Silk Reach — two, close, low | ![](g3d-comic-render/keeper_first-before.jpg) | ![](g3d-comic-render/keeper_first-after.jpg) |
| Amber Cliff — two, close, low, close | ![](g3d-comic-render/amber_bakery-before.jpg) | ![](g3d-comic-render/amber_bakery-after.jpg) |
| Short sellers' island (noir) — wide, two, close | ![](g3d-comic-render/shorts_exchange-before.jpg) | ![](g3d-comic-render/shorts_exchange-after.jpg) |
| Crypto island — wide, two, close | ![](g3d-comic-render/bot_trader-before.jpg) | ![](g3d-comic-render/bot_trader-after.jpg) |
| Index island (oil) — wide, two, close | ![](g3d-comic-render/index_exchange-before.jpg) | ![](g3d-comic-render/index_exchange-after.jpg) |
| Race island (deco) — wide, two, close | ![](g3d-comic-render/race_tower-before.jpg) | ![](g3d-comic-render/race_tower-after.jpg) |
| Pyramid island — wide, low, two | ![](g3d-comic-render/pyramid_stairs-before.jpg) | ![](g3d-comic-render/pyramid_stairs-after.jpg) |

## For Aika to judge
1. **Two-shots lose the faces.** With 3D bodies the two people in a two-shot are faceless; before, they were her
   drawn busts. An option already in the tool: `--faces=close,two` lays the drawn faces over the rendered place in
   two-shots too (only for people with a cut-out sheet; the one-portrait islanders stay 3D):
   ![](g3d-comic-render/hybrid-two-shots.jpg)
   (left: hybrid, Spark Harbour; middle and right: noir and index, whose people have no cut-out and stay 3D).
2. **Two looks of one person in one talk.** Mara and Olva in 3D still follow the older sheets (03, 04); their faces
   follow the later sheets (08, 10) — a wide shot and a close-up of the same talk now show both
   (`docs/design/README.md` already lists which wins as her call).
3. The halftone and hatching strength per technique (`ComicShot.POST`) and the camera numbers per shot
   (`ComicShot.CAMERA`) are first guesses.

## Not verified / known
- Body language is only standing and turning; no gestures per emotion (open animation packs would need her yes).
- A camera is checked against colliders only: something without a collider (glass, foliage) can still stand in
  front of the people. All 137 were rendered; not every one was looked at closely — the eight pages above were.
- Interiors (`amber_in`: the bank, the bookshop) are rendered at the shop door outside: the game has no interiors.
