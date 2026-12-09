# G3D — the evening chronicle as a comic page

Aika chose it on 2026-12-09: the evening review reads like the rest of the game. The Chronicler (his drawn faces)
tells the day in 2–6 frames: the result, one balloon per trading mistake the exchange's session review found, with
its field-guide name, and the day against Бабушка Ветла's basket; the no-advice line is the last caption. On the
right a small chart draws the captain and the basket over the day. «All facts» shows everything the text chronicle
showed before, nothing lost; the replay uses it. Code: `scripts/core/chronicle_comic.gd` (mapping, tested in
`tests/unit/test_chronicle_comic.gd`), `scripts/ui/chronicle_chart.gd`, `scripts/chronicle.gd`.

Made with the short demo (day one; the captain buys one unit on a whim, with no «why» note and no Anchor over it,
so the review finds two mistakes — B3 no reason and B7 no exit plan):
```
make dev PORT=8091 JOURNAL=memory
cd game3d && godot --path . --resolution 1920x1080 --always-on-top -- --server=http://localhost:8091 --demo=<dir> --short=1 --name=Aika
make stop PORT=8091
```

| | Before | After |
|---|---|---|
| Russian | ![](g3d-teaches/16-chronicle-review.jpg) | ![](g3d-chronicle-comic/15-chronicle-page.jpg) |
| English | ![](g3d-teaches/17-chronicle-en.jpg) | ![](g3d-chronicle-comic/16-chronicle-page-en.jpg) |
| «All facts» | — | ![](g3d-chronicle-comic/17-chronicle-facts-en.jpg) |

The extra unit bought on a whim: ![](g3d-chronicle-comic/12-hall-extra-no-anchor.jpg)

Not verified: a day with five or more mistakes on screen (the page then shows four and counts the rest; covered by
the tests, not by a picture); the chart over a long day of many syncs.
