"""LE-229: report the keys of i18n/strings.csv that no script uses (a report, not a gate: always exits 0).

A key counts as used when it appears quoted ("KEY" or 'KEY') in game3d/scripts/**/*.gd or game3d/shared/*.gd, or when
it starts with one of RUNTIME_PREFIXES, the prefixes the code glues to a value at runtime (so the full key never
appears quoted). Keys referenced only from data files (data/*.json, scenes) are reported as unused: the report says so.

    python3 game3d/tools/unused_keys.py
"""
import csv
import glob
import os
import re
import sys

GAME3D = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))

# Prefixes the code builds keys from at runtime. Found by searching scripts/ and shared/ for `"<PREFIX>_" +` and `% `.
RUNTIME_PREFIXES = (
    "AMB_PROMPT_",  # harbour.gd: "AMB_PROMPT_" + id.to_upper(), the Amber Cliff door prompts
    "CHC_",  # core/chronicle_comic.gd: "CHC_" + code, the comic line for a mistake code
    "DEB_",  # core/debrief.gd: "DEB_" + side (+ "_R"), "DEB_UNFILLED_" + side
    "DEC_",  # core/debrief.gd: "DEC_" + side, "DEC_UNFILLED_" + side
    "ERR_",  # main_menu.gd, hall.gd, harbour.gd: "ERR_" + code, the exchange's error codes
    "EV_",  # chronicle.gd: "EV_" + kind, a chronicle event line
    "FLOW_",  # chronicle.gd: "FLOW_" + state; game_hud.gd shows FLOW_* refusals
    "GOAL_",  # core/goals.gd and the *_goals.gd: "hint_key": "GOAL_" + id
    "ISLE_",  # core/island_goals.gd: "ISLE_%s_%s" % [island, spot], island goals
    "LANG_",  # lang_button.gd: "LANG_" + code.to_upper()
    "LESSON_",  # core/lessons.gd: title_key/real_key/text_key build "LESSON_%s", "LESSON_%s_REAL", "LESSON_%s_TEXT"
    "QUEST_OUTCOME_",  # game_hud.gd, core/chronicler.gd: "QUEST_OUTCOME_" + outcome
    "REV_",  # core/review_lines.gd: "REV_" + code, the season review lines
    "SIDE_",  # hall.gd, chronicle.gd: "SIDE_" + side (BUY/SELL)
    "STATUS_",  # hall.gd: "STATUS_" + order status
    "TYPE_",  # hall.gd: "TYPE_" + order type
)

QUOTED = re.compile(r"""["']([A-Z][A-Z0-9_]*)["']""")


def catalogue_keys(path):
    with open(path, encoding="utf-8", newline="") as f:
        rows = csv.reader(f)
        next(rows, None)  # header: keys,ru,en
        return [row[0].strip() for row in rows if row and row[0].strip()]


def script_files(root):
    files = glob.glob(os.path.join(root, "scripts", "**", "*.gd"), recursive=True)
    return sorted(files + glob.glob(os.path.join(root, "shared", "*.gd")))


def quoted_tokens(files):
    found = set()
    for path in files:
        with open(path, encoding="utf-8") as f:
            found.update(QUOTED.findall(f.read()))
    return found


def unused_keys(root, prefixes=RUNTIME_PREFIXES):
    keys = catalogue_keys(os.path.join(root, "i18n", "strings.csv"))
    used = quoted_tokens(script_files(root))
    return [k for k in keys if k not in used and not k.startswith(tuple(prefixes))]


def main(root=GAME3D, out=sys.stdout):
    keys = unused_keys(root)
    print("unused keys: %d" % len(keys), file=out)
    for k in keys:
        print(k, file=out)
    return 0


if __name__ == "__main__":
    sys.exit(main())
