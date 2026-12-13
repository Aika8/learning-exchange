#!/usr/bin/env python3
"""The game's data is in the repository and whole. Needs no Godot, so CI can run it (`make check-game3d-data`).

Checks that every file the scripts name with a literal `res://…` path exists and is not ignored by git, that the
comic talks (data/talks.json) parse, that every word they use has text in every language of its catalogue, and that
every hero with an expression sheet has a portrait for every emotion, that no catalogue text sits in the wrong
language's column (LE-227), that no goal hint names an instrument (LE-238); a talk in the game's language has ru and en
for every word, an Amber Cliff talk has its French and a gloss (LE-040). Written after talks.json was silently left out
of git by a `data/` rule in .gitignore.
"""
import csv
import json
import re
import subprocess
import sys
import unittest
from pathlib import Path

GAME = Path(__file__).resolve().parent.parent
CATALOGUES = [GAME / "i18n" / "strings.csv", GAME / "i18n" / "talk.csv", GAME / "i18n" / "amber.csv",
              GAME.parent / "game" / "i18n" / "strings.csv"]  # the CSVs Locale.load_catalogue reads (LE-226)
OPTIONAL: set = set()  # files a script names but may live without
EMOTIONS = ["neutral", "happy", "surprised", "sly", "worried", "angry"]  # the portraits of a hero, left to right on sheets 06–23 (docs/design/README.md)
problems = []
CYRILLIC = re.compile(r"[\u0400-\u04FF]")
LETTER = re.compile(r"[^\W\d_]")
PLACEHOLDER = re.compile(r"%[sd]|%%|\{([A-Za-z_][A-Za-z0-9_]*)\}")  # tr(key) % [...] and ComicPage's text.format(_vars);
# the one definition, used by placeholders() (LE-228) and language_problems() (LE-227)
INSTRUMENT_ID = re.compile(r"\b[A-Z]+-SPARK\b")  # how the scripts name an instrument: SILK-SPARK, FORGE-SPARK, IDX-SPARK
# LE-238: the names strings.csv gives each instrument as a thing to hold or trade, as case-insensitive patterns (the
# stems take Russian case endings). Source rows: VOYAGE_ARRIVED (wind silk), CHR_BASKET / CHC_BASKET_* / CHC_CHART_*
# (Grandma Vetla's basket), QUEST_OUTCOME_RECORD_BUT_FELL and GOAL_REPORT_NIGHT_ANCHOR (the Forge's shares), amber.csv
# AMB_ETUDIANTE_1 (le Panier de Vetla). "The Forge" alone (the company that reports), "silk" alone (Silk Reach, the silk
# market) and provisions are places and lessons, not instruments (DECISIONS.md, LE-238).
INSTRUMENT_LORE_NAMES = {
    "SILK-SPARK": [r"wind silk", r"ветрян\w* ш[её]лк"],
    "FORGE-SPARK": [r"Forge(?:'s)? (?:shares?|stocks?)", r"(?:shares?|stocks?) (?:of|in) the Forge", r"акци\w* Кузни"],
    "IDX-SPARK": [r"Vetla's basket", r"корзин\w* (?:Бабушки )?Ветлы", r"panier de Vetla"],
}
LATIN_RU_OK = {  # keys whose text is the same in every language on purpose; exempt from both the ru and the en rule
    "LANG_RU",  # the language picker names each language in itself: «Русский» stays Cyrillic in English too
    "LANG_EN",  # …and «English» stays Latin in Russian
}


def named_files():
    found = set()
    for script in list((GAME / "scripts").rglob("*.gd")) + list((GAME / "shared").glob("*.gd")):
        for m in re.finditer(r'"res://([A-Za-z0-9_./-]+\.[a-z]+)"', script.read_text(encoding="utf-8")):
            if not m.group(1).startswith("assets/") and m.group(1) not in OPTIONAL:  # assets: downloaded by `make assets`, ignored on purpose (ADR-0019)
                found.add(m.group(1))
    return sorted(found)


def ignored(paths):
    """Paths git would refuse to add. Empty outside a git checkout."""
    try:
        out = subprocess.run(["git", "check-ignore", "--no-index", *paths], cwd=GAME, capture_output=True, text=True)
    except OSError:
        return []
    return [line for line in out.stdout.splitlines() if line]


def catalogue(name):
    with open(GAME / "i18n" / name, encoding="utf-8", newline="") as f:
        return read_catalogue(f)


def read_catalogue(f):
    """(languages, {key: texts}) of a `keys,<lang>,…` CSV."""
    rows = list(csv.reader(f))
    return rows[0][1:], {r[0]: r[1:] for r in rows[1:] if r and r[0]}


def numbered_rows(f):
    """(line, cells) of every record of a CSV file; the line is where the record starts, so a quoted cell that spans
    lines does not shift the numbers of the rows below it."""
    reader = csv.reader(f)
    line = 1
    for cells in reader:
        yield line, cells
        line = reader.line_num + 1


def column_problems(name, rows):
    """One problem per row whose cell count differs from the header's (the first row); empty lines are skipped.
    An unquoted comma in a text splits it into two cells, and Godot then shows half of it in the wrong language."""
    rows = [(line, cells) for line, cells in rows if cells]
    if not rows:
        return []
    width = len(rows[0][1])
    return [f"{name}:{line}: {len(cells)} cells, header has {width}" for line, cells in rows[1:] if len(cells) != width]


def language_problems(name, langs, texts):
    """LE-227: a text sits in the column of its language. `en` and `fr` have no Cyrillic letter; `ru` has at least one
    unless the text has no letters at all (numbers, symbols, %s, {name} slots: the slots are PLACEHOLDER's, stripped
    first). Keys in LATIN_RU_OK are exempt."""
    out = []
    for key, cells in texts.items():
        if key in LATIN_RU_OK:
            continue
        for lang, text in zip(langs, cells):
            if lang in ("en", "fr") and CYRILLIC.search(text):
                out.append(f"{name}: {key}: Cyrillic in the {lang} text")
            if lang == "ru" and not CYRILLIC.search(text) and LETTER.search(PLACEHOLDER.sub("", text)):
                out.append(f"{name}: {key}: the ru text has no Cyrillic — left untranslated?")
    return out


def key_problems(name, rows):
    """LE-226: one problem per data row with an empty key and per key seen again. Locale.load_catalogue skips the
    first and lets the second silently replace the earlier text, so either loses a translation without an error."""
    rows = [(line, cells) for line, cells in rows if cells]
    out, first = [], {}
    for line, cells in rows[1:]:
        key = cells[0].strip()
        if not key:
            out.append(f"{name}:{line}: empty key")
        elif key in first:
            out.append(f"{name}:{line}: key {key} already on line {first[key]}")
        else:
            first[key] = line
    return out


def csv_problems(path, name=None):
    """Problems of one `keys,<lang>,…` catalogue file: rows whose cell count differs from the header's, empty keys
    and duplicate keys. `name` is how the file is called in the messages (its path by default)."""
    name = name or str(path)
    with open(path, encoding="utf-8", newline="") as f:
        rows = list(numbered_rows(f))
    return column_problems(name, rows) + key_problems(name, rows)


def instrument_ids():
    """LE-238: the instrument ids the game's scripts name (`[A-Z]+-SPARK` in scripts/**/*.gd), sorted."""
    found = set()
    for script in (GAME / "scripts").rglob("*.gd"):
        found.update(INSTRUMENT_ID.findall(script.read_text(encoding="utf-8")))
    return sorted(found)


def goal_hint_problems(name, rows, ids, lore=None):
    """LE-238: a goal tells the player what to do next and never becomes advice to buy or sell an instrument
    (intent 04 item 6). One problem per `GOAL_*` row and language whose text contains one of `ids` or one of the lore
    names (INSTRUMENT_LORE_NAMES by default). The first row is the `keys,<lang>,…` header."""
    lore = INSTRUMENT_LORE_NAMES if lore is None else lore
    rows = [(line, cells) for line, cells in rows if cells]
    if not rows:
        return []
    langs = rows[0][1][1:]
    names = [(ins, re.compile(p, re.IGNORECASE)) for ins, patterns in sorted(lore.items()) for p in patterns]
    out = []
    for line, cells in rows[1:]:
        if not cells[0].strip().startswith("GOAL_"):
            continue
        for lang, text in zip(langs, cells[1:]):
            hits = [i for i in ids if i in text] + [f"{m.group(0)!r} ({ins})" for ins, rx in names if (m := rx.search(text))]
            if hits:
                out.append(f"{name}:{line}: {cells[0]}: the {lang} goal names an instrument: {', '.join(hits)}")
    return out


def said(talk):
    """(keys, emotions) of one talk: the captions and balloons on its pages, the names of the people it shows, and
    every emotion a line or a mood asks for."""
    keys, emotions = set(), []
    for page in talk.get("pages", []):
        for panel in page.get("panels", []):
            if "caption" in panel:
                keys.add(panel["caption"])
            for line in panel.get("lines", []):
                keys.add(line[1])
                if len(line) > 2:
                    emotions.append(line[2])
            emotions.extend(panel.get("mood", {}).values())
    return keys, emotions


def shown(talk):
    """Cast ids a talk puts in a frame or lets speak."""
    who = set()
    for page in talk.get("pages", []):
        for panel in page.get("panels", []):
            who.update(panel.get("cast", []))
            who.update(line[0] for line in panel.get("lines", []))
    return who


def complete(key, table, langs, where):
    """Problems if `key` is missing from a catalogue or has an empty text in one of `langs`."""
    columns, texts = table
    if key not in texts:
        return [f"{key}: not in {where}"]
    row = dict(zip(columns, texts[key] + [""] * len(columns)))
    return [f"{key}: no {lang} text in {where}" for lang in langs if not row.get(lang, "").strip()]


def placeholders(text):
    """(count of %s, count of %d, set of {name}) in one text; `%%` is a literal percent sign, not a slot."""
    s = d = 0
    names = set()
    for m in PLACEHOLDER.finditer(text):
        if m.group(0) == "%s":
            s += 1
        elif m.group(0) == "%d":
            d += 1
        elif m.group(1):
            names.add(m.group(1))
    return s, d, names


def placeholder_problems(name, rows):
    """LE-228: one problem per row whose texts do not take the same slots in every language: as many `%s` and `%d`,
    and the same `{name}`s (filled by `String.format`, as ComicPage.say does with a talk's vars). The first row is the
    `keys,<lang>,…` header; empty rows and rows without texts are skipped."""
    rows = [(line, cells) for line, cells in rows if cells]
    if not rows:
        return []
    langs = rows[0][1][1:]
    out = []
    for line, cells in rows[1:]:
        texts = [(lang, text) for lang, text in zip(langs, cells[1:]) if text.strip()]
        if len(texts) < 2:
            continue
        first_lang, first = texts[0][0], placeholders(texts[0][1])
        for lang, text in texts[1:]:
            got = placeholders(text)
            if got != first:
                out.append(f"{name}:{line}: {cells[0]}: {lang} has {describe(got)}, {first_lang} has {describe(first)}")
    return out


def describe(slots):
    s, d, names = slots
    parts = [f"{s} %s", f"{d} %d"] + ["{" + n + "}" for n in sorted(names)]
    return " ".join(parts)


def talk_problems(data, talk_table, amber_table):
    """LE-040: every talk line is whole. A talk in the game's language takes its words from i18n/talk.csv with ru and
    en; a talk marked `"speak": "fr"` (Amber Cliff, ADR-0028) from i18n/amber.csv with the French and its gloss in ru
    and en. A name in the cast lives where the talks that show the person are spoken. Every emotion is one that has a
    portrait (docs/design/README.md, sheets 06–23; a one-face hero has the same picture for each)."""
    out, home = [], {}
    cast = data.get("cast", {})
    for tid, talk in sorted(data.get("talks", {}).items()):
        french = talk.get("speak") == "fr"
        keys, emotions = said(talk)
        for who in shown(talk):
            if who in cast:
                keys.add(cast[who]["name"])
        for key in keys:
            home.setdefault(key, set()).add("fr" if french else "")
        for emotion in emotions:
            if emotion not in EMOTIONS:
                out.append(f"talks.json: {tid}: no portrait for the emotion {emotion}")
    for key in sorted(home):
        if "" in home[key]:
            out += complete(key, talk_table, ["ru", "en"], "i18n/talk.csv")
        if "fr" in home[key]:
            out += complete(key, amber_table, ["fr", "ru", "en"], "i18n/amber.csv")
    return out


def main():
    for path in sorted(set((GAME / "i18n").glob("*.csv")) | {p for p in CATALOGUES if p.is_file()}):
        problems.extend(csv_problems(path, path.relative_to(GAME.parent).as_posix()))
    for name in ("strings.csv", "talk.csv", "amber.csv"):
        problems.extend(language_problems(f"i18n/{name}", *catalogue(name)))
    files = named_files()
    for rel in files:
        if not (GAME / rel).is_file():
            problems.append(f"{rel}: named in a script but not in the repository")
    portraits = []
    talks_path = GAME / "data" / "talks.json"
    if talks_path.is_file():
        data = json.loads(talks_path.read_text(encoding="utf-8"))
        if len(data.get("talks", {})) < 8:
            problems.append("data/talks.json: fewer than 8 talks")
        words = [catalogue("talk.csv"), catalogue("amber.csv")]
        problems.extend(talk_problems(data, *words))
        keys = {c["name"] for c in data["cast"].values()}
        for talk in data["talks"].values():
            for page in talk["pages"]:
                for panel in page["panels"]:
                    if "caption" in panel:
                        keys.add(panel["caption"])
                    for who, at in panel.get("tail", {}).items():
                        if who not in panel.get("cast", []) or len(at) != 2 or not all(0 <= v <= 1 for v in at):
                            problems.append(f"talks.json: bad tail {who} {at}")
                    for line in panel.get("lines", []):
                        keys.add(line[1])
        art = GAME / "art" / "comic"  # drawn panels: art/comic/<talk>/<page>-<panel>.jpg, each one a panel that exists
        if art.is_dir():
            for pic in sorted(art.glob("*/*")):
                talk = data["talks"].get(pic.parent.name)
                nums = pic.stem.split("-")
                ok = talk is not None and pic.suffix in (".jpg", ".png") and len(nums) == 2 and all(n.isdigit() for n in nums)
                if ok:
                    page, panel = int(nums[0]), int(nums[1])
                    ok = 1 <= page <= len(talk["pages"]) and 1 <= panel <= len(talk["pages"][page - 1]["panels"])
                if not ok:
                    problems.append(f"art/comic/{pic.parent.name}/{pic.name}: no such talk, page or panel")
            tails = art / "tails.json"  # where the mouths are in the rendered panels (ADR-0045)
            try:
                tail_data = json.loads(tails.read_text(encoding="utf-8")) if tails.is_file() else {}
            except ValueError as e:
                problems.append(f"art/comic/tails.json: not JSON ({e})")
                tail_data = {}
            if not isinstance(tail_data, dict):
                problems.append("art/comic/tails.json: not an object")
                tail_data = {}
            if tail_data:
                for key, mouths in tail_data.items():
                    talk_id, _, num = key.partition("/")
                    nums = num.split("-")
                    talk = data["talks"].get(talk_id)
                    panel = None
                    if talk is not None and len(nums) == 2 and all(n.isdigit() for n in nums):
                        page, index = int(nums[0]), int(nums[1])
                        if 1 <= page <= len(talk["pages"]) and 1 <= index <= len(talk["pages"][page - 1]["panels"]):
                            panel = talk["pages"][page - 1]["panels"][index - 1]
                    if panel is None:
                        problems.append(f"art/comic/tails.json: {key}: no such talk, page or panel")
                        continue
                    if not isinstance(mouths, dict):
                        problems.append(f"art/comic/tails.json: {key}: not an object")
                        continue
                    for who, at in mouths.items():
                        ok = isinstance(at, list) and len(at) == 2 and all(isinstance(v, (int, float)) and 0 <= v <= 1 for v in at)
                        if who not in panel.get("cast", []) or not ok:
                            problems.append(f"art/comic/tails.json: {key}: bad tail {who} {at}")
        for key in sorted(keys):
            homes = [(langs, table[key]) for langs, table in words if key in table]
            if not homes:
                problems.append(f"{key}: no text in i18n/talk.csv or i18n/amber.csv")
            for langs, texts in homes:
                for lang, text in zip(langs, texts + [""] * len(langs)):
                    if not text.strip():
                        problems.append(f"{key}: no {lang} text")
        for face in sorted({c["face"] for c in data["cast"].values() if c.get("face")}):
            one = any(c.get("face") == face and c.get("one_face") for c in data["cast"].values())
            for emotion in (["neutral"] if one else EMOTIONS):
                rel = f"art/portraits/{face}_{emotion}.jpg"
                portraits.append(rel)
                if not (GAME / rel).is_file():
                    problems.append(f"{rel}: the portrait is not in the repository")
                cut = f"art/cutouts/{face}_{emotion}.webp"
                portraits.append(cut)
                if not (GAME / cut).is_file():
                    problems.append(f"{cut}: the portrait is not cut out (godot --headless --path game3d -s tools/cut_portraits.gd)")
    for csv_name in ("strings.csv", "talk.csv", "amber.csv"):  # LE-228: the same slots in every language
        with open(GAME / "i18n" / csv_name, encoding="utf-8", newline="") as f:
            problems.extend(placeholder_problems(f"i18n/{csv_name}", numbered_rows(f)))
    with open(GAME / "i18n" / "strings.csv", encoding="utf-8", newline="") as f:  # LE-238: goals are not trade advice
        problems.extend(goal_hint_problems("i18n/strings.csv", numbered_rows(f), instrument_ids()))
    for rel in ignored(files + portraits):
        problems.append(f"{rel}: ignored by git (.gitignore) — it will not reach anybody else")

    if problems:
        print("game3d data check FAILED:")
        for p in problems:
            print("  " + p)
    # The tools' own unit tests (test_*.py here) run with the data check, because CI already runs this script and the
    # Makefile is not ours to change. Undo: drop this block once `make check-game3d-data` runs the discover itself.
    tests = unittest.TextTestRunner(verbosity=1).run(unittest.defaultTestLoader.discover(str(GAME / "tools"), pattern="test_*.py"))
    if problems or not tests.wasSuccessful():
        sys.exit(1)
    print(f"game3d data check: {len(files)} files named in scripts, {len(portraits)} portraits, talks whole")


if __name__ == "__main__":
    main()
