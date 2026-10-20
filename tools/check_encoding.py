#!/usr/bin/env python3
"""Fail if Android source files are not valid UTF-8 or contain CP1251 mojibake."""
from pathlib import Path
import sys

ROOT = Path(__file__).resolve().parents[1]
SOURCE = ROOT / "app" / "src" / "main"
invalid = []
suspicious = []


def has_cyrillic(value: str) -> bool:
    return any("\u0400" <= ch <= "\u04ff" for ch in value)


for path in sorted(SOURCE.rglob("*")):
    if path.suffix not in (".kt", ".xml"):
        continue
    try:
        text = path.read_text(encoding="utf-8")
    except Exception as exc:
        invalid.append((path, str(exc)))
        continue
    if "\ufffd" in text:
        suspicious.append((path, 0, "contains U+FFFD replacement character", ""))
    for number, line in enumerate(text.splitlines(), 1):
        if not any(ord(ch) > 127 for ch in line):
            continue
        try:
            fixed = line.encode("cp1251").decode("utf-8")
        except Exception:
            continue
        if fixed != line and has_cyrillic(fixed):
            suspicious.append((path, number, line.strip()[:180], fixed.strip()[:180]))

if invalid:
    print("INVALID UTF-8:")
    for path, error in invalid:
        print(f"  {path}: {error}")
if suspicious:
    print("LIKELY MOJIBAKE:")
    for path, number, old, new in suspicious:
        print(f"  {path}:{number}")
        print(f"    old: {old}")
        print(f"    new: {new}")

if invalid or suspicious:
    print(f"\nFailed: {len(invalid)} invalid file(s), {len(suspicious)} suspicious line(s).")
    sys.exit(1)

print("Encoding check passed.")
