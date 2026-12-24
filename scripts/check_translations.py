#!/usr/bin/env python3
"""Validate Android strings.xml translations against the base English resource file.

Checks:
  1. XML syntax errors across values/strings.xml and all values-*/strings.xml files
  2. Missing translation keys compared to base values/strings.xml
  3. Extra/stale keys not present in base values/strings.xml
  4. Mismatched printf-style format specifiers (%s, %d, %1$s, etc.)

Exit codes:
  0 — valid (warnings printed if non-strict mode sees missing/extra keys)
  1 — XML syntax error, format specifier mismatch, or missing/extra keys with --strict
"""

from __future__ import annotations

import argparse
import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path
from typing import Dict, List, Tuple

FORMAT_SPEC_RE = re.compile(
    r"%(?!%)(?:(\d+)\$)?[-#+0,(]*(?:\d+)?(?:\.\d+)?([sdifFeEgGxXobhcCaA])"
)


def extract_specifiers(text: str) -> List[str]:
    specs: List[str] = []
    positional_index = 1
    for match in FORMAT_SPEC_RE.finditer(text):
        pos = match.group(1)
        conv = match.group(2)
        if pos:
            specs.append(f"{pos}${conv}")
        else:
            specs.append(f"{positional_index}${conv}")
            positional_index += 1
    return sorted(specs)


def parse_strings_xml(path: Path) -> Tuple[Dict[str, str], str | None]:
    try:
        tree = ET.parse(path)
    except ET.ParseError as exc:
        return {}, str(exc)
    root = tree.getroot()
    strings: Dict[str, str] = {}
    for elem in root.findall("string"):
        name = elem.attrib.get("name")
        if not name:
            continue
        if elem.attrib.get("translatable", "true").lower() == "false":
            continue
        strings[name] = "".join(elem.itertext())
    return strings, None


def main() -> int:
    parser = argparse.ArgumentParser(description="Check A-Kit Android string translations.")
    parser.add_argument(
        "--res-dir",
        type=Path,
        default=Path("app/src/main/res"),
        help="Path to Android res directory (default: app/src/main/res)",
    )
    parser.add_argument(
        "--strict",
        action="store_true",
        help="Fail with non-zero exit code if any missing or extra keys exist.",
    )
    args = parser.parse_args()

    res_dir: Path = args.res_dir
    base_file = res_dir / "values" / "strings.xml"
    if not base_file.is_file():
        print(f"ERROR: Base file not found: {base_file}", file=sys.stderr)
        return 1

    base_strings, base_err = parse_strings_xml(base_file)
    if base_err is not None:
        print(f"ERROR: XML syntax error in {base_file}: {base_err}", file=sys.stderr)
        return 1

    locale_files = sorted(
        p for p in res_dir.glob("values-*/strings.xml") if p.is_file()
    )

    print(f"Base: {base_file} ({len(base_strings)} translatable strings)")
    if not locale_files:
        print("No locale values-*/strings.xml files found.")
        return 0

    has_fatal_error = False
    has_warnings = False

    for loc_file in locale_files:
        locale_name = loc_file.parent.name
        loc_strings, loc_err = parse_strings_xml(loc_file)
        if loc_err is not None:
            print(f"[ERROR] {locale_name}: XML syntax error — {loc_err}", file=sys.stderr)
            has_fatal_error = True
            continue

        missing = sorted(set(base_strings.keys()) - set(loc_strings.keys()))
        extra = sorted(set(loc_strings.keys()) - set(base_strings.keys()))
        mismatches: List[str] = []

        for key in sorted(set(base_strings.keys()) & set(loc_strings.keys())):
            base_specs = extract_specifiers(base_strings[key])
            loc_specs = extract_specifiers(loc_strings[key])
            if base_specs != loc_specs:
                mismatches.append(
                    f"  - {key}: base={base_specs or '[]'} vs {locale_name}={loc_specs or '[]'}"
                )

        if not missing and not extra and not mismatches:
            print(f"[OK] {locale_name}: {len(loc_strings)} strings in sync")
            continue

        if mismatches:
            has_fatal_error = True
            print(f"[ERROR] {locale_name}: {len(mismatches)} format specifier mismatch(es)", file=sys.stderr)
            for line in mismatches:
                print(line, file=sys.stderr)

        if missing or extra:
            has_warnings = True
            status = "ERROR" if args.strict else "WARN"
            print(
                f"[{status}] {locale_name}: {len(missing)} missing, {len(extra)} extra"
            )
            if missing:
                preview = ", ".join(missing[:12])
                suffix = f" ... (+{len(missing) - 12} more)" if len(missing) > 12 else ""
                print(f"  Missing: {preview}{suffix}")
            if extra:
                preview = ", ".join(extra[:12])
                suffix = f" ... (+{len(extra) - 12} more)" if len(extra) > 12 else ""
                print(f"  Extra:   {preview}{suffix}")

    if has_fatal_error:
        return 1
    if args.strict and has_warnings:
        return 1
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
