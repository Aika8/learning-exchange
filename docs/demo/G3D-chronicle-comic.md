# G3D — the evening chronicle as a comic page

Aika chose it on 2026-12-09: the evening review reads like the rest of the game. The Chronicler (his drawn faces)
tells the day in 2–4 frames: the result, a frame for each of the first two trading mistakes the exchange's session
review found (a short balloon: its field-guide name and the instrument; repeats merged as «×2», the rest counted), and the day against Бабушка Ветла's basket; the no-advice line is the last caption. On the
right a small chart draws the captain and the basket over the day. «All facts» shows everything the text chronicle
showed before, nothing lost; the replay uses it. Code: `scripts/core/chronicle_comic.gd` (mapping, tested in
`tests/unit/test_chronicle_comic.gd`), `scripts/ui/chronicle_chart.gd`, `scripts/chronicle.gd`.

Made with the short demo (day one; the captain buys one unit on a whim, with no «why» note and no Anchor over it,
so the review finds mistakes — here B3 no reason, B7 no exit plan and B6 averaging down twice, which the page merges as «×2»):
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

Replay (all facts, the chart hidden so the events fit): ![](g3d-chronicle-comic/18-chronicle-replay-en.jpg)

Not verified: a day with three or more different mistakes on screen (the page then shows two and counts the rest;
covered by the tests, not by a picture); the chart over a long day of many syncs.
