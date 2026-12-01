#!/usr/bin/env python3
"""Report which classes named in the teaching index lack the `Pattern:` doc comment.

CLAUDE.md: a class implementing a named pattern starts with a doc comment
`Pattern: <name> — <why>. See docs/adr/NNNN-….md`. This script reads the pattern table in
`docs/teaching/README.md`, finds every class the "Where in code" column names (Java classes and Godot scripts),
and reports for each one:
  - whether its class doc comment (Java: the `/** … */` right before the type; GDScript: the leading `##` block)
    has a `Pattern:` line, and whether the comment seems to name the indexed pattern (a word match, a hint only);
  - which ADRs the comment cites (`docs/adr/NNNN-….md` or `ADR-NNNN`) and whether those files exist.
Names in the column that are not a class (a header name, a YAML or generated file) or that are not found are listed
under the table.

It only reports; it never edits code. Output is deterministic (no dates), so a rerun on an unchanged tree gives the
same file. Standard library only. Exit 0 when the report was written, 1 when the index table cannot be read.

Usage: python3 scripts/docs/pattern_comments.py [--root DIR] [--out FILE]
The Markdown report goes to FILE (default docs/backlog/reports/pattern-comments.md) and to stdout.
"""
from __future__ import annotations

import argparse
import re
import sys
from dataclasses import dataclass, field
from pathlib import Path

INDEX = Path("docs/teaching/README.md")
DEFAULT_OUT = Path("docs/backlog/reports/pattern-comments.md")
ROW = re.compile(r"^\|\s*(\d+)\s*\|\s*([^|]+?)\s*\|\s*([^|]+?)\s*\|\s*([^|]+?)\s*\|\s*$")
TICKED = re.compile(r"`([^`]+)`")
ADR_PATH = re.compile(r"docs/adr/(\d{4})-[A-Za-z0-9._-]+?\.md")
ADR_REF = re.compile(r"\bADR[- ]?(\d{4})\b")
CODE_EXT = (".java", ".gd")
SKIP_DIRS = {"node_modules", "build", ".gradle", ".godot", ".git", "addons", "dist", ".expo"}
STOP_WORDS = {"and", "the", "read", "side", "write", "first", "models", "model", "key", "hexagon"}
ALIASES = {"bff": "backend-for-frontend"}
JAVA_TYPE = r"^\s*(?:(?:public|protected|private|abstract|final|sealed|non-sealed|static)\s+)*" \
            r"(?:class|interface|record|enum|@interface)\s+{name}\b"


@dataclass
class Entry:
    number: int
    pattern: str
    index_adrs: str
    names: list[str] = field(default_factory=list)


@dataclass
class Row:
    entry: Entry
    name: str
    path: Path | None
    pattern_lines: list[str]
    comment: str
    cited: list[str]          # ADR numbers, in order of first mention
    missing: list[str]        # cited numbers with no file


def read_index(root: Path) -> list[Entry]:
    entries = []
    for line in (root / INDEX).read_text(encoding="utf-8").splitlines():
        m = ROW.match(line)
        if not m:
            continue
        entry = Entry(int(m.group(1)), m.group(2), m.group(4))
        for token in TICKED.findall(m.group(3)):
            entry.names.append(token.strip())
        entries.append(entry)
    return entries


def source_files(root: Path) -> list[Path]:
    found = []
    for path in root.rglob("*"):
        if path.suffix in CODE_EXT and path.is_file() and not (set(path.relative_to(root).parts) & SKIP_DIRS):
            found.append(path.relative_to(root))
    return sorted(found)


def class_name(token: str) -> str | None:
    """`app/web/ApiController.java` → ApiController; `Exchange.replay` → Exchange; `core/proc.gd` → proc.gd."""
    token = token.split()[0]
    if token.endswith(".gd"):
        return token
    if token.endswith(".java"):
        return Path(token).stem
    head = token.split(".")[0].split("/")[-1]
    return head if re.fullmatch(r"[A-Z][A-Za-z0-9]*", head) else None


def resolve(token: str, files: list[Path], root: Path) -> Path | None:
    """The source file a token names; main code before test code, game3d before the 2D game."""
    name = class_name(token)
    if name is None:
        return None
    if name.endswith(".gd"):
        suffix = token.split()[0].lstrip("./")
        candidates = [f for f in files if f.as_posix().endswith("/" + suffix) or f.as_posix() == suffix]
        if not candidates:
            candidates = [f for f in files if f.name == Path(suffix).name]
    else:
        candidates = [f for f in files if f.name == name + ".java"]
        if not candidates:  # a Godot class_name
            candidates = [f for f in files if f.suffix == ".gd"
                          and re.search(rf"^class_name\s+{name}\b", (root / f).read_text(encoding="utf-8"), re.M)]
        tail = token.split()[0]
        if "/" in tail:
            narrowed = [f for f in candidates if f.as_posix().endswith(tail)]
            candidates = narrowed or candidates
    if not candidates:
        return None
    return sorted(candidates, key=lambda f: ("/test/" in f.as_posix(), not f.as_posix().startswith("game3d/"),
                                             f.as_posix()))[0]


def strip_annotations(code: str) -> str:
    """Remove Java annotations, including `@A(x = {"a", "b"})` spanning lines, so only real code is left."""
    out, i = [], 0
    while i < len(code):
        m = re.compile(r"@\s*[\w.]+").match(code, i)
        if not m or m.group(0).strip() == "@interface":
            out.append(code[i])
            i += 1
            continue
        i = m.end()
        j = i
        while j < len(code) and code[j] in " \t\n":
            j += 1
        if j < len(code) and code[j] == "(":
            depth, quote = 0, None
            while j < len(code):
                c = code[j]
                if quote:
                    if c == "\\":
                        j += 1
                    elif c == quote:
                        quote = None
                elif c in "\"'":
                    quote = c
                elif c == "(":
                    depth += 1
                elif c == ")":
                    depth -= 1
                    if depth == 0:
                        j += 1
                        break
                j += 1
            i = j
        out.append(" ")
    return "".join(out)


def class_comment(path: Path, root: Path) -> str:
    text = (root / path).read_text(encoding="utf-8")
    if path.suffix == ".gd":
        lines = []
        for line in text.splitlines():
            if line.startswith("#"):
                lines.append(line.lstrip("#").strip())
            elif line.strip():
                break
        return "\n".join(lines)
    decl = re.search(JAVA_TYPE.format(name=re.escape(path.stem)), text, re.M)
    if not decl:
        return ""
    before = text[:decl.start()]
    end = before.rfind("*/")
    start = before.rfind("/**", 0, end) if end >= 0 else -1
    if start < 0 or before[end + 2:].strip(" \t\n").startswith(("package", "import")):
        return ""
    between = strip_annotations(before[end + 2:])
    if re.search(r"[;{}]", between):  # code between the comment and the type: not its doc comment
        return ""
    return before[start:end]


def pattern_lines(comment: str) -> list[str]:
    flat = re.sub(r"\n\s*\*?\s*", " ", comment)
    return [m.group(0).strip() for m in re.finditer(r"Pattern:[^.]*", flat)]


def cited_adrs(comment: str) -> list[str]:
    numbers = []
    for m in sorted(list(ADR_PATH.finditer(comment)) + list(ADR_REF.finditer(comment)), key=lambda m: m.start()):
        if m.group(1) not in numbers:
            numbers.append(m.group(1))
    return numbers


def adr_numbers(root: Path) -> set[str]:
    return {p.name[:4] for p in (root / "docs/adr").glob("[0-9][0-9][0-9][0-9]-*.md")}


def names_pattern(pattern: str, comment: str) -> bool:
    words = {ALIASES.get(w, w).rstrip("s") for w in re.findall(r"[a-z]+", pattern.lower())
             if len(w) >= 3 and w not in STOP_WORDS}
    return any(w in comment.lower() for w in words)


def build(root: Path) -> tuple[list[Row], list[tuple[Entry, str, str]]]:
    files = source_files(root)
    known = adr_numbers(root)
    rows, others = [], []
    for entry in read_index(root):
        for token in entry.names:
            if class_name(token) is None:
                others.append((entry, token, "not a class"))
                continue
            path = resolve(token, files, root)
            if path is None:
                others.append((entry, token, "no file or class of that name (may be a name inside another class)"))
                continue
            comment = class_comment(path, root)
            cited = cited_adrs(comment)
            rows.append(Row(entry, token, path, pattern_lines(comment), comment, cited, [n for n in cited if n not in known]))
    return rows, others


def render(rows: list[Row], others: list[tuple[Entry, str, str]]) -> str:
    out = ["# `Pattern:` comments — gaps", "",
           "Generated by `python3 scripts/docs/pattern_comments.py` from `docs/teaching/README.md`. Do not edit by hand;",
           "rerun the script. CLAUDE.md rule: a class implementing a named pattern starts with",
           "`Pattern: <name> — <why>. See docs/adr/NNNN-….md`.", "",
           "Columns: **Pattern: line** — the class doc comment has one; **names it** — the doc comment shares a word with",
           "the indexed pattern (a hint, check by eye); **ADRs cited** — `docs/adr/NNNN-….md` or `ADR-NNNN` anywhere in the",
           "doc comment; **ADR exists** — every cited number has a file in `docs/adr/`; **index ADR** — the teaching",
           "index's column, for comparison.", ""]
    no_line = [r for r in rows if not r.pattern_lines]
    no_adr = [r for r in rows if r.pattern_lines and not r.cited]
    broken = [r for r in rows if r.missing]
    out += ["## Summary", "",
            f"- classes checked: {len(rows)}",
            f"- without a `Pattern:` line: {len(no_line)}",
            f"- with a `Pattern:` line but no ADR cited: {len(no_adr)}",
            f"- citing an ADR that does not exist: {len(broken)}",
            f"- names in the index that are not a class or were not found: {len(others)}", "",
            "## Classes", "",
            "| # | Pattern | Class | File | Pattern: line | names it | ADRs cited | ADR exists | index ADR |",
            "|---|---|---|---|---|---|---|---|---|"]
    for r in rows:
        has = bool(r.pattern_lines)
        out.append("| {} | {} | `{}` | `{}` | {} | {} | {} | {} | {} |".format(
            r.entry.number, r.entry.pattern, r.name, r.path.as_posix(),
            "yes" if has else "**no**",
            ("yes" if names_pattern(r.entry.pattern, r.comment) else "no?") if has else "—",
            ", ".join(r.cited) if r.cited else ("**none**" if has else "—"),
            ("**no: " + ", ".join(r.missing) + "**") if r.missing else ("yes" if r.cited else "—"),
            r.entry.index_adrs))
    out += ["", "## Not a class / not found", ""]
    if others:
        out += ["| # | Pattern | Name in the index | Why |", "|---|---|---|---|"]
        out += [f"| {e.number} | {e.pattern} | `{t}` | {why} |" for e, t, why in others]
    else:
        out.append("none")
    return "\n".join(out) + "\n"


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--root", type=Path, default=Path(__file__).resolve().parents[2])
    parser.add_argument("--out", type=Path, default=None)
    args = parser.parse_args(argv)
    root = args.root.resolve()
    if not (root / INDEX).is_file():
        print(f"no {INDEX} under {root}", file=sys.stderr)
        return 1
    rows, others = build(root)
    if not rows and not others:
        print(f"no pattern rows found in {INDEX}", file=sys.stderr)
        return 1
    report = render(rows, others)
    out = args.out or root / DEFAULT_OUT
    out.parent.mkdir(parents=True, exist_ok=True)
    out.write_text(report, encoding="utf-8")
    sys.stdout.write(report)
    return 0


if __name__ == "__main__":
    sys.exit(main())
