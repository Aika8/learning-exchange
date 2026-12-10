# G3D — the evening chronicle as a debrief of the captain's own decisions

Aika, 2026-12-10: learning in finance games comes from feedback on the player's *own* choices. So the evening review
is now told decision by decision. Each order the exchange's session review lists becomes "you bought N X at P → by
evening the price is M, result ±D (R)". The field guide's mistakes stand under the order that earned them, not in a
flat margin. The numbers are the server's (`GET /session-review` `entries` and `mistakes`). The words describe and
never advise. Code: `scripts/core/debrief.gd` (which order a mistake belongs to, the decision lines),
`review_lines.gd` («All facts»), `chronicle_comic.gd` (the page). Tests: `tests/unit/test_debrief.gd`.

Made with the short demo (day one: Mara's plan buy, its Anchor, then one unit bought on a whim with no «why» and no
Anchor):
```
make dev PORT=<free port> JOURNAL=memory
cd game3d && godot --path . --resolution 1920x1080 --always-on-top -- --server=http://localhost:<port> --demo=<dir> --short=1 --name=Aika
```

**Before vs after: the page.** It is still at most four frames. Before, the middle frames were bare mistake names.
Now each middle frame is one of the day's decisions ("Bought 126 SILK-SPARK → −26.60 ✦ by evening"), followed by the
one short balloon of a mistake it earned. The rest are counted in the last caption, before the no-advice line.

| | Before | After |
|---|---|---|
| Russian | ![](g3d-chronicle-comic/15-chronicle-page.jpg) | ![](g3d-chronicle-debrief/15-chronicle-page.jpg) |
| English | ![](g3d-chronicle-comic/16-chronicle-page-en.jpg) | ![](g3d-chronicle-debrief/16-chronicle-page-en.jpg) |
| «All facts» | ![](g3d-chronicle-comic/17-chronicle-facts-en.jpg) | ![](g3d-chronicle-debrief/17-chronicle-facts-en.jpg) |

**«All facts»:** "Your decisions today (2) — and what came of each", then each order with its own margin notes under
it.

**At the risky moment:** the plan's buy has filled and no Anchor is set yet. The hall says what is so, in the bottom
toast: «Груз в трюме, Якоря нет: если цена пойдёт вниз, ничто не продаст его само.»

![](g3d-chronicle-debrief/10-hall-no-anchor-word.jpg)

**Not verified:**
- **Russian bottom-left frame.** The mistake balloon's oval touches the last line of the decision balloon above it;
  the text stays readable. The fix belongs to the shared balloon stacking in `ComicFrame`.
- **A sell on the page.** Covered by the tests, not by a picture.
- **No "all in one asset" prompt.** The client has no concentration rule to reuse.
