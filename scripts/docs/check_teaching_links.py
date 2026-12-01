#!/usr/bin/env python3
"""Check that the teaching index points at files and classes that exist.

Reads every `backticked` token in `docs/teaching/README.md` and checks the ones that name code:
  1. a repo path (has a `/` or ends with a source extension) must match a tracked file (`git ls-files`). The README
     writes paths relative to a module (`app/web/ApiController.java`) or with `...` for skipped directories, so a
     path matches when it is the tail of a tracked path; `...` stands for one or more directories, and a path ending
     in `/` is a directory that must hold a tracked file;
  2. a class name (`TradingService`, `Event.TradeExecuted`, `Exchange.replay`) must be declared in a tracked source
     file: a `Name.java` file, a `class|interface|record|enum Name` in Java, or a `class_name Name` / inner
     `class Name` in GDScript. After a dot, the member (method, nested type) must appear in a file declaring the class.

Everything else in backticks is prose, not a reference, and is skipped: HTTP routes (`/bff/...`, `POST /orders`),
commands (`./gradlew test`), calls (`Instant.now()`), constants (`ANTHROPIC_API_KEY`), headers (`Idempotency-Key`),
lowercase words (`decide`). Standard library and git only. Exit 0 when every reference resolves, 1 with the broken
ones otherwise.

Usage: python3 scripts/docs/check_teaching_links.py [--root DIR] [--readme FILE]
"""
from __future__ import annotations

import argparse
import re
import subprocess
import sys
from pathlib import Path

SOURCE_EXT = (".java", ".gd", ".yaml", ".yml", ".ts", ".tsx", ".kt", ".py", ".md", ".json", ".tscn")
CODE_EXT = (".java", ".kt", ".gd")
TICKED = re.compile(r"`([^`\n]+)`")
CLASS_REF = re.compile(r"^([A-Z][A-Za-z0-9]*)(?:\.([A-Za-z_][A-Za-z0-9_]*))?$")
ALL_CAPS = re.compile(r"^[A-Z0-9_]+$")


def tracked_files(root: Path) -> list[str]:
    out = subprocess.run(["git", "ls-files"], cwd=root, check=True, capture_output=True, text=True).stdout
    return [line for line in out.splitlines() if line]


def references(readme: Path) -> list[tuple[int, str]]:
    refs: list[tuple[int, str]] = []
    for number, line in enumerate(readme.read_text(encoding="utf-8").splitlines(), start=1):
        refs += [(number, token.strip()) for token in TICKED.findall(line)]
    return refs


def is_path(token: str) -> bool:
    if " " in token or token.startswith(("/", "./")):
        return False
    return "/" in token or token.endswith(SOURCE_EXT)


def path_pattern(token: str) -> re.Pattern[str]:
    parts = [re.escape(p) for p in token.split("/.../")]
    return re.compile(r"(?:^|/)" + r"/(?:[^/]+/)+".join(parts) + r"$")


def path_exists(token: str, files: list[str]) -> bool:
    if token.endswith("/"):  # a directory: some tracked file lies under it
        pattern = re.compile(path_pattern(token.rstrip("/")).pattern[:-1] + "/")
    else:
        pattern = path_pattern(token)
    return any(pattern.search(f) for f in files)


class Declarations:
    """Where each class name is declared, read lazily from the tracked source files."""

    JAVA_DECL = re.compile(r"\b(?:class|interface|record|enum)\s+([A-Z][A-Za-z0-9]*)")
    GD_DECL = re.compile(r"^\s*(?:class_name|class)\s+([A-Z][A-Za-z0-9]*)", re.MULTILINE)

    def __init__(self, root: Path, files: list[str]):
        self.root = root
        self.where: dict[str, set[str]] = {}
        for f in files:
            if not f.endswith(CODE_EXT):
                continue
            stem = Path(f).stem
            if f.endswith((".java", ".kt")):
                self.where.setdefault(stem, set()).add(f)
            text = self.read(f)
            regex = self.GD_DECL if f.endswith(".gd") else self.JAVA_DECL
            for name in regex.findall(text):
                self.where.setdefault(name, set()).add(f)

    def read(self, f: str) -> str:
        try:
            return (self.root / f).read_text(encoding="utf-8", errors="replace")
        except OSError:
            return ""

    def problem(self, name: str, member: str | None) -> str | None:
        files = self.where.get(name)
        if not files:
            return f"class {name} is not declared in any tracked source file"
        if member is None:
            return None
        word = re.compile(r"\b" + re.escape(member) + r"\b")
        if any(word.search(self.read(f)) for f in files):
            return None
        return f"{name} has no member {member} (looked in {', '.join(sorted(files))})"


def check(root: Path, readme: Path) -> tuple[list[str], int]:
    files = tracked_files(root)
    decls = Declarations(root, files)
    errors: list[str] = []
    checked = 0
    for number, token in references(readme):
        where = f"{readme.name}:{number}"
        if is_path(token):
            checked += 1
            if not path_exists(token, files):
                errors.append(f"{where}: path `{token}` matches no tracked file")
            continue
        m = CLASS_REF.match(token)
        if not m or ALL_CAPS.match(m.group(1)):
            continue
        checked += 1
        problem = decls.problem(m.group(1), m.group(2))
        if problem:
            errors.append(f"{where}: `{token}`: {problem}")
    return errors, checked


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--root", type=Path, default=Path(__file__).resolve().parents[2])
    parser.add_argument("--readme", type=Path, default=None, help="default: docs/teaching/README.md under --root")
    args = parser.parse_args(argv)
    readme = args.readme or args.root / "docs" / "teaching" / "README.md"
    errors, checked = check(args.root, readme)
    for error in errors:
        print(error)
    if errors:
        print(f"{len(errors)} broken reference(s) of {checked} in {readme.name}")
        return 1
    print(f"all {checked} code references in {readme.name} resolve")
    return 0


if __name__ == "__main__":
    sys.exit(main())
