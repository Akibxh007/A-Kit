#!/usr/bin/env python3
"""Audit an Android release APK size breakdown and enforce the 5.0 MB budget.

Inspects ZIP entries grouped by category (DEX, Resources, Assets, Native Libs,
Kotlin/META-INF/Other) and prints the largest entries so bloat is immediately
visible. Exits non-zero if the APK exceeds --max-mb (default 5.0 MB).
"""

from __future__ import annotations

import argparse
import sys
import zipfile
from collections import defaultdict
from pathlib import Path
from typing import Dict, List, Tuple


DEFAULT_APK_PATH = Path("app/build/outputs/apk/release/app-release.apk")


def categorize(entry_name: str) -> str:
    if entry_name.endswith(".dex"):
        return "DEX bytecode"
    if entry_name.startswith("lib/"):
        return "Native libs (.so)"
    if entry_name.startswith("assets/"):
        return "Assets"
    if entry_name.startswith("res/") or entry_name == "resources.arsc":
        return "Resources"
    if entry_name == "AndroidManifest.xml":
        return "Manifest"
    return "META-INF & Other"


def fmt_bytes(size: int) -> str:
    if size >= 1024 * 1024:
        return f"{size / (1024 * 1024):.2f} MB"
    if size >= 1024:
        return f"{size / 1024:.1f} KB"
    return f"{size} B"


def audit_apk(apk_path: Path, max_mb: float, top_n: int) -> int:
    if not apk_path.is_file():
        print(f"ERROR: APK not found at {apk_path}", file=sys.stderr)
        return 1

    apk_bytes = apk_path.stat().st_size
    apk_mb = apk_bytes / (1024 * 1024)

    category_compressed: Dict[str, int] = defaultdict(int)
    category_uncompressed: Dict[str, int] = defaultdict(int)
    entries: List[Tuple[int, int, str]] = []

    with zipfile.ZipFile(apk_path, "r") as zf:
        for info in zf.infolist():
            if info.is_dir():
                continue
            cat = categorize(info.filename)
            category_compressed[cat] += info.compress_size
            category_uncompressed[cat] += info.file_size
            entries.append((info.compress_size, info.file_size, info.filename))

    print(f"=== A-Kit APK Size Audit ===")
    print(f"File:   {apk_path}")
    print(f"Total:  {apk_mb:.2f} MB ({apk_bytes:,} bytes)")
    print(f"Budget: {max_mb:.2f} MB")
    print()
    print(f"{'Category':<20} {'Compressed':>12} {'Uncompressed':>14}")
    print("-" * 48)
    for cat, comp in sorted(category_compressed.items(), key=lambda kv: kv[1], reverse=True):
        print(f"{cat:<20} {fmt_bytes(comp):>12} {fmt_bytes(category_uncompressed[cat]):>14}")

    print()
    print(f"Top {top_n} largest compressed entries:")
    for comp, uncomp, name in sorted(entries, key=lambda item: item[0], reverse=True)[:top_n]:
        print(f"  {fmt_bytes(comp):>9} (raw {fmt_bytes(uncomp):>9})  {name}")

    if apk_mb > max_mb:
        print()
        print(
            f"FAIL: APK size ({apk_mb:.2f} MB) exceeds budget ({max_mb:.2f} MB).",
            file=sys.stderr,
        )
        return 1

    print()
    print(f"PASS: APK size ({apk_mb:.2f} MB) is within {max_mb:.2f} MB budget.")
    return 0


def print_lang_stats(repo_root: Path) -> int:
    tracked = {".kt", ".java", ".html", ".css", ".js", ".py", ".sh"}
    skip_dirs = {".git", ".gradle", "build", ".idea", "__pycache__", ".kotlin"}
    totals: Dict[str, int] = defaultdict(int)
    file_counts: Dict[str, int] = defaultdict(int)

    for path in repo_root.rglob("*"):
        if not path.is_file():
            continue
        if any(part in skip_dirs for part in path.parts):
            continue
        ext = path.suffix.lower()
        if ext in tracked:
            totals[ext] += path.stat().st_size
            file_counts[ext] += 1

    grand_total = sum(totals.values()) or 1
    print("=== A-Kit Source Language Distribution ===")
    print(f"{'Ext':<8} {'Files':>6} {'Bytes':>12} {'Share':>8}")
    print("-" * 38)
    for ext, size in sorted(totals.items(), key=lambda kv: kv[1], reverse=True):
        pct = (size / grand_total) * 100.0
        print(f"{ext:<8} {file_counts[ext]:>6} {size:>12,} {pct:>7.2f}%")
    print("-" * 38)
    print(f"{'TOTAL':<8} {sum(file_counts.values()):>6} {grand_total:>12,} {'100.00%':>8}")
    return 0


def main() -> int:
    parser = argparse.ArgumentParser(description="Audit A-Kit release APK size and language stats.")
    parser.add_argument(
        "apk",
        nargs="?",
        type=Path,
        default=DEFAULT_APK_PATH,
        help=f"Path to APK file (default: {DEFAULT_APK_PATH})",
    )
    parser.add_argument(
        "--max-mb",
        type=float,
        default=5.0,
        help="Maximum allowed APK size in MB (default: 5.0)",
    )
    parser.add_argument(
        "--top",
        type=int,
        default=10,
        help="Number of largest ZIP entries to display (default: 10)",
    )
    parser.add_argument(
        "--lang-stats",
        action="store_true",
        help="Print source codebase language distribution (no APK required).",
    )
    args = parser.parse_args()
    if args.lang_stats:
        return print_lang_stats(Path("."))
    return audit_apk(args.apk, args.max_mb, args.top)


if __name__ == "__main__":
    raise SystemExit(main())
