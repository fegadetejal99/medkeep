#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT_DIR"

INSTALL=false
if [[ "${1:-}" == "--install" ]]; then
  INSTALL=true
fi

echo "==> Running unit tests & building debug APK..."
./gradlew testDebugUnitTest assembleDebug --console=plain

APK="$(ls -1t app/build/outputs/apk/debug/MedKeep-v*-debug.apk | head -n 1)"
echo "==> Built APK: $APK"

if [[ "$INSTALL" == true ]]; then
  ADB_BIN="$(command -v adb || echo /usr/local/share/android-commandlinetools/platform-tools/adb)"
  if [[ ! -x "$ADB_BIN" ]]; then
    echo "Error: adb not found" >&2
    exit 1
  fi
  DEV="$("$ADB_BIN" devices | awk 'NR>1 && $2=="device"{print $1; exit}')"
  if [[ -z "$DEV" ]]; then
    echo "Error: No connected Android device found via adb" >&2
    exit 1
  fi
  echo "==> Installing $APK on $DEV..."
  "$ADB_BIN" -s "$DEV" install -r "$APK"
  "$ADB_BIN" -s "$DEV" shell monkey -p com.medkeep.app -c android.intent.category.LAUNCHER 1
  echo "==> Launched com.medkeep.app on $DEV"
fi

echo "==> Done. Follow test-pack/AGENT_INSTRUCTIONS.md & test-pack/FEATURE_CHECKLIST.md for full verification."
