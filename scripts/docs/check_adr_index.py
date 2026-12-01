#!/usr/bin/env python3
"""Check that the ADR index agrees with the ADR files.

Reads the `- Status:` line of every `docs/adr/NNNN-*.md` (the template 0000 is skipped) and checks that
  1. `docs/adr/README.md` has one table row per ADR, linking to its file, with the same status kind;
  2. the line under `## ADRs (all)` in `docs/STATUS.md` names the same sets of Accepted, Superseded and Proposed ADRs.

The status kind is the first word of the status: Accepted, Proposed or Superseded. Text after it (milestone,
"amended by", "part superseded by") is free. Standard library only. Exit 0 when everything agrees, 1 with the
differences otherwise.

Usage: python3 scripts/docs/check_adr_index.py [--root DIR]
"""
from __future__ import annotations

import argparse
import re
import sys
from pathlib import Path

KINDS = ("Accepted", "Proposed", "Superseded")
ADR_FILE = re.compile(r"^(\d{4})-.+\.md$")
STATUS_LINE = re.compile(r"^\s*-\s*\**Status\**\s*:\s*(.+)$", re.IGNORECASE)
README_ROW = re.compile(r"^\|\s*\[(\d{4})\]\(([^)]+)\)\s*\|.*\|\s*([^|]+?)\s*\|\s*$")
NUMBER_OR_RANGE = re.compile(r"(\d{4})(?:\s*[–-]\s*(\d{4}))?")


def kind_of(status: str) -> str | None:
    first = re.sub(r"[^A-Za-z]", " ", status).split()
    return first[0].capitalize() if first and first[0].capitalize() in KINDS else None


def read_files(adr_dir: Path) -> tuple[dict[str, tuple[str, str]], list[str]]:
    """number -> (file name, kind); plus errors."""
    adrs: dict[str, tuple[str, str]] = {}
    errors: list[str] = []
    for path in sorted(adr_dir.glob("[0-9][0-9][0-9][0-9]-*.md")):
        m = ADR_FILE.match(path.name)
        if not m or m.group(1) == "0000":
            continue
        status = next((s.group(1) for s in map(STATUS_LINE.match, path.read_text(encoding="utf-8").splitlines()) if s), None)
        kind = kind_of(status) if status else None
        if kind is None:
            errors.append(f"{path.name}: no status line starting with one of {', '.join(KINDS)}")
            continue
        if m.group(1) in adrs:
            errors.append(f"{path.name}: number {m.group(1)} used by two files")
        adrs[m.group(1)] = (path.name, kind)
    return adrs, errors


def check_readme(readme: Path, adrs: dict[str, tuple[str, str]]) -> list[str]:
    errors: list[str] = []
    rows: dict[str, tuple[str, str | None, str]] = {}
    for line in readme.read_text(encoding="utf-8").splitlines():
        m = README_ROW.match(line)
        if m:
            if m.group(1) in rows:
                errors.append(f"{readme.name}: ADR {m.group(1)} listed twice")
            rows[m.group(1)] = (m.group(2), kind_of(m.group(3)), m.group(3))
    for number, (name, kind) in sorted(adrs.items()):
        if number not in rows:
            errors.append(f"{readme.name}: ADR {number} ({name}) is missing")
            continue
        link, row_kind, raw = rows[number]
        if link != name:
            errors.append(f"{readme.name}: ADR {number} links to {link}, the file is {name}")
        if row_kind != kind:
            errors.append(f"{readme.name}: ADR {number} says '{raw}', the file says {kind}")
    for number in sorted(set(rows) - set(adrs)):
        errors.append(f"{readme.name}: ADR {number} is listed but there is no such file")
    return errors


def parse_numbers(text: str) -> set[str]:
    text = re.sub(r"\([^)]*\)", "", text)  # "(by 0019)", "(M4)" are comments, not members
    numbers: set[str] = set()
    for m in NUMBER_OR_RANGE.finditer(text):
        start = int(m.group(1))
        end = int(m.group(2)) if m.group(2) else start
        numbers.update(f"{n:04d}" for n in range(start, end + 1))
    return numbers


def check_status(status_md: Path, adrs: dict[str, tuple[str, str]]) -> list[str]:
    lines = status_md.read_text(encoding="utf-8").splitlines()
    try:
        heading = next(i for i, line in enumerate(lines) if line.strip() == "## ADRs (all)")
    except StopIteration:
        return [f"{status_md.name}: no '## ADRs (all)' heading"]
    paragraph: list[str] = []
    for line in lines[heading + 1:]:
        if line.startswith("#") or (not line.strip() and paragraph):
            break
        paragraph.append(line)
    body = " ".join(paragraph)
    parts = re.split(r"\b(" + "|".join(KINDS) + r")\s*:", body)
    listed: dict[str, set[str]] = {k: set() for k in KINDS}
    for kind, text in zip(parts[1::2], parts[2::2]):
        if text.strip().rstrip(".").lower() != "none":
            listed[kind] |= parse_numbers(text)
    errors: list[str] = []
    for kind in KINDS:
        expected = {n for n, (_, k) in adrs.items() if k == kind}
        for n in sorted(expected - listed[kind]):
            errors.append(f"{status_md.name}: '{kind}' in 'ADRs (all)' lacks {n}")
        for n in sorted(listed[kind] - expected):
            errors.append(f"{status_md.name}: '{kind}' in 'ADRs (all)' names {n}, the file says "
                          f"{adrs[n][1] if n in adrs else 'no such ADR'}")
    return errors


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--root", type=Path, default=Path(__file__).resolve().parents[2])
    args = parser.parse_args(argv)
    adr_dir = args.root / "docs" / "adr"
    adrs, errors = read_files(adr_dir)
    errors += check_readme(adr_dir / "README.md", adrs)
    errors += check_status(args.root / "docs" / "STATUS.md", adrs)
    for error in errors:
        print(error)
    if errors:
        print(f"{len(errors)} difference(s) between the ADR files and their index")
        return 1
    print(f"ADR index agrees with {len(adrs)} ADR files")
    return 0


if __name__ == "__main__":
    sys.exit(main())
