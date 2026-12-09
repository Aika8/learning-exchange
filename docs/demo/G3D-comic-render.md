# G3D — comic panels rendered in the engine (ADR-0045, Proposed)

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
from below, `close` head and shoulders. In `two`, `low` and `close` shots the speakers are Aika's drawn portraits
with the line's emotion, laid over the rendered place; the faceless 3D figures (ADR-0024) appear only in `wide`
shots, turned three-quarters to the camera. Over the island's own technique goes a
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
1. **Two looks of one person in one talk.** Mara and Olva in 3D (the wide shots) still follow the older sheets (03,
   04); their portraits follow the later sheets (08, 10) — `docs/design/README.md` already lists which wins as her call.
2. Islanders with one portrait card (noir, crypto, index, pyramid) appear as that card in its frame, as on the page
   before; with several speakers in a small frame a balloon can cover part of a card (pyramid, bottom right).
3. The halftone and hatching strength per technique (`ComicShot.POST`) and the camera numbers per shot
   (`ComicShot.CAMERA`) are first guesses.

## Not verified / known
- Body language of the 3D figures (wide shots) is only standing and turning; no gestures per emotion (open animation
  packs would need her yes). Amber Cliff's five strollers have no portrait, so they stay 3D in every shot.
- A camera is checked against colliders only: something without a collider (glass, foliage) can still stand in
  front of the people. All 137 were rendered; not every one was looked at closely — the eight pages above were.
- Interiors (`amber_in`: the bank, the bookshop) are rendered at the shop door outside: the game has no interiors.
