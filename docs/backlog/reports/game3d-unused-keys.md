# game3d: unused translation keys (LE-229)

Made by `python3 game3d/tools/unused_keys.py` on 2026-12-12 (main at c04a354). A key of `game3d/i18n/strings.csv` is
used when it appears quoted in `game3d/scripts/**/*.gd` or `game3d/shared/*.gd`, or starts with a runtime prefix
(`RUNTIME_PREFIXES` in the script). Tests, scenes and `data/` files are not looked at. Nothing was deleted.

```
unused keys: 10
LADDER_SPREAD_NONE
LADDER_ASKS
LADDER_BIDS
LADDER_BACK
VOYAGE_TITLE
VOYAGE_PROGRESS
VOYAGE_ARRIVED
VOYAGE_HOME
VOYAGE_TITLE_HOME
VOYAGE_ARRIVED_HOME
```

## Groups

- `LADDER_SPREAD_NONE`, `LADDER_ASKS`, `LADDER_BIDS`, `LADDER_BACK` — copy of the order ladder; `board.gd` and
  `hall.gd` use the other `LADDER_*` keys but none of these four (likely left from an older ladder layout).
- `VOYAGE_TITLE`, `VOYAGE_PROGRESS`, `VOYAGE_ARRIVED`, `VOYAGE_HOME`, `VOYAGE_TITLE_HOME`, `VOYAGE_ARRIVED_HOME` — voyage
  screen copy; `voyage.gd` now builds its panel from `VOYAGE_COURSE`, `VOYAGE_LEFT`, `VOYAGE_ASHORE` and others, so
  these look superseded.

`HARBOUR_MARA`, named in the task as an example, is no longer in `game3d/i18n/strings.csv` (removed by LE-410, guarded
by `tests/unit/test_no_dead_harbour_mara.gd`).
