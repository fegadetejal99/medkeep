#!/usr/bin/env bash
set -euo pipefail

# Build MedKeep Android APK and print exact output path, size, and SHA-256.
# Usage:
#   ./scripts/build-apk.sh            # builds debug APK
#   ./scripts/build-apk.sh --test     # runs unit tests first, then builds debug APK
#   ./scripts/build-apk.sh release    # builds release APK (unsigned unless keystore configured)

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
PROJECT_DIR="$(cd "$SCRIPT_DIR/.." && pwd)"
cd "$PROJECT_DIR"

if [[ -z "${ANDROID_HOME:-}" && -d "/usr/local/share/android-commandlinetools" ]]; then
  export ANDROID_HOME="/usr/local/share/android-commandlinetools"
fi

BUILD_TYPE="debug"
RUN_TESTS=false
for arg in "$@"; do
  case "$arg" in
    release) BUILD_TYPE="release" ;;
    debug) BUILD_TYPE="debug" ;;
    --test) RUN_TESTS=true ;;
    -h|--help)
      echo "Usage: ./scripts/build-apk.sh [debug|release] [--test]"
      exit 0
      ;;
    *)
      echo "Unknown option: $arg" >&2
      exit 1
      ;;
  esac
done

TASKS=()
if [[ "$RUN_TESTS" == true ]]; then
  TASKS+=("testDebugUnitTest")
fi
if [[ "$BUILD_TYPE" == "release" ]]; then
  TASKS+=("assembleRelease")
else
  TASKS+=("assembleDebug")
fi

echo "==> Building MedKeep (${BUILD_TYPE}) in: $PROJECT_DIR"
./gradlew "${TASKS[@]}" --no-daemon

RAW_DIR="$PROJECT_DIR/app/build/outputs/apk/$BUILD_TYPE"
RAW_APK="$(find "$RAW_DIR" -maxdepth 1 -name '*.apk' -type f | sort | head -n 1)"

if [[ -z "$RAW_APK" || ! -f "$RAW_APK" ]]; then
  echo "ERROR: APK not found in $RAW_DIR" >&2
  exit 1
fi

VERSION="$(grep -E 'versionName\s*=' "$PROJECT_DIR/app/build.gradle.kts" | head -n 1 | sed -E 's/.*"([^"]+)".*/\1/')"
VERSION="${VERSION:-1.0.0}"

DIST_DIR="$PROJECT_DIR/dist"
mkdir -p "$DIST_DIR"
OUT_APK="$DIST_DIR/MedKeep-v${VERSION}.apk"
cp -f "$RAW_APK" "$OUT_APK"

SIZE_HUMAN="$(ls -lh "$OUT_APK" | awk '{print $5}')"
SHA256="$(shasum -a 256 "$OUT_APK" | awk '{print $1}')"

echo ""
echo "============================================================"
echo "  MedKeep APK Build Successful!"
echo "============================================================"
echo "  Build type : $BUILD_TYPE"
echo "  Version    : $VERSION"
echo "  Size       : $SIZE_HUMAN"
echo "  SHA-256    : $SHA256"
echo "  Gradle APK : $RAW_APK"
echo "  Clean APK  : $OUT_APK"
echo "============================================================"
echo "  Install via ADB: adb install -r \"$OUT_APK\""
echo ""
