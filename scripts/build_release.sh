#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT_DIR"

echo "==> Checking Android string translations..."
python3 scripts/check_translations.py "$@"

echo "==> Building optimized signed release APK..."
./gradlew assembleRelease

APK_PATH="app/build/outputs/apk/release/app-release.apk"
if [[ -f "$APK_PATH" ]]; then
  SIZE_BYTES="$(wc -c < "$APK_PATH" | tr -d '[:space:]')"
  SIZE_MB="$(python3 -c "print(f'{${SIZE_BYTES} / (1024 * 1024):.2f} MB')")"
  echo "==> Release APK built successfully: $APK_PATH ($SIZE_MB)"
else
  echo "==> Build finished. Check app/build/outputs/apk/release/ for output APK."
fi
