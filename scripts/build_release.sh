#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT_DIR"

echo "==> Checking Android string translations (strict)..."
python3 scripts/check_translations.py --strict "$@"

echo "==> Printing source language distribution..."
python3 scripts/apk_size_audit.py --lang-stats

echo "==> Building optimized signed release APK..."
./gradlew assembleRelease

APK_PATH="app/build/outputs/apk/release/app-release.apk"
if [[ -f "$APK_PATH" ]]; then
  echo "==> Auditing release APK size budget..."
  python3 scripts/apk_size_audit.py "$APK_PATH" --max-mb 5.0
else
  echo "==> Build finished. Check app/build/outputs/apk/release/ for output APK."
fi
