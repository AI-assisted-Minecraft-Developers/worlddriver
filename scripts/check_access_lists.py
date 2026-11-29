#!/usr/bin/env python3
"""Gate: the access widener and the access transformer open exactly the same members.

    common/src/main/resources/worlddriver.accesswidener          (fabric)
    common/src/main/resources/META-INF/accesstransformer.cfg     (common, neoforge)

They are two files only because Fabric Loom applies only access wideners and ModDevGradle
only access transformers, and neither converts one into the other. Nothing in the build ties
them together, so a member added to one and not the other compiles and ships: the feature
works on one loader and throws IllegalAccessError on the other, at run time, in whichever
code path happens to touch it.

Reads the two source files only; nothing has to be built first. Exit 0 = in step, 1 = drift.
"""
from __future__ import annotations

import pathlib
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
AW_PATH = ROOT / "common" / "src" / "main" / "resources" / "worlddriver.accesswidener"
AT_PATH = ROOT / "common" / "src" / "main" / "resources" / "META-INF" / "accesstransformer.cfg"


def widened() -> set[tuple[str, str, str]]:
    members = set()
    for raw in AW_PATH.read_text(encoding="utf-8").splitlines():
        line = raw.split("#", 1)[0].strip()
        if not line or line.startswith("accessWidener"):
            continue
        p = line.split()
        # accessible|mutable|extendable  field|method|class  <owner> [<name> <desc>]
        if len(p) >= 4 and p[1] in ("field", "method"):
            members.add((p[1], p[2].replace("/", "."), p[3]))
    return members


def transformed() -> set[tuple[str, str, str]]:
    members = set()
    for raw in AT_PATH.read_text(encoding="utf-8").splitlines():
        line = raw.split("#", 1)[0].strip()
        if not line:
            continue
        p = line.split()
        if len(p) >= 3:
            # <access> <class> <member>[<descriptor>]: a method carries "(" in the member
            member = p[2]
            kind = "method" if "(" in member else "field"
            members.add((kind, p[1], member.split("(", 1)[0]))
    return members


def main() -> int:
    if not AW_PATH.exists() and not AT_PATH.exists():
        return 0
    if AW_PATH.exists() != AT_PATH.exists():
        print(f"ACCESS-LISTS: only one of {AW_PATH.name} / {AT_PATH.name} exists")
        return 1
    aw, at = widened(), transformed()
    problems = [f"ACCESS-LISTS: {o}#{n} ({k}) is in {AW_PATH.name} but not {AT_PATH.name}: "
                f"open on fabric, private on neoforge" for k, o, n in sorted(aw - at)]
    problems += [f"ACCESS-LISTS: {o}#{n} ({k}) is in {AT_PATH.name} but not {AW_PATH.name}: "
                 f"open on neoforge, private on fabric" for k, o, n in sorted(at - aw)]
    for line in problems:
        print(line)
    if not problems:
        print(f"access lists in step: {len(aw)} members")
    return 1 if problems else 0


if __name__ == "__main__":
    sys.exit(main())
