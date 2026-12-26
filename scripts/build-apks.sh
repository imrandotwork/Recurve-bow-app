#!/usr/bin/env bash
set -euo pipefail

# Automated build script for Recurve Scorebook.
# Stages webapp assets, verifies prerequisites, and builds debug/release APKs (and optional AAB).

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT_DIR"

MODE="all"
RUN_TESTS=0
RUN_CLEAN=0
BUILD_BUNDLE=0
EMBED_WEBAPP=0
DIST_DIR="dist"

usage() {
  cat <<EOF
Usage: $0 [options]

Build targets (pick one; default is --all):
  --debug            Build signed debug APK (uses debug.keystore)
  --release          Build signed release APK (requires KEYSTORE_PATH/STORE_PASSWORD/KEY_PASSWORD)
  --all              Build debug APK, and release APK if release signing env vars are set
  --bundle           Also build release App Bundle (.aab) when building release

Options:
  --test             Run unit tests (and Firestore rules tests if emulator on 127.0.0.1:8085 is up)
  --embed-in-assets  Copy the staged HTML webapp into app/src/main/assets/webapp/
  --clean            Run Gradle clean before building (slower; off by default)
  -h, --help         Show this help message

Release signing environment variables:
  KEYSTORE_PATH      Path to upload keystore (default: ./my-upload-key.jks)
  STORE_PASSWORD     Keystore password (required for release)
  KEY_PASSWORD       Key password for alias 'upload' (required for release)
EOF
}

for arg in "$@"; do
  case "$arg" in
    --debug) MODE="debug" ;;
    --release) MODE="release" ;;
    --all) MODE="all" ;;
    --bundle) BUILD_BUNDLE=1 ;;
    --test) RUN_TESTS=1 ;;
    --embed-in-assets) EMBED_WEBAPP=1 ;;
    --clean) RUN_CLEAN=1 ;;
    -h|--help) usage; exit 0 ;;
    *)
      echo "Unknown option: $arg" >&2
      usage >&2
      exit 1
      ;;
  esac
done

hash_file() {
  if command -v sha256sum >/dev/null 2>&1; then
    sha256sum "$1"
  else
    shasum -a 256 "$1"
  fi
}

echo "==> Step 1: Checking toolchain prerequisites"
if ! command -v java >/dev/null 2>&1; then
  echo "ERROR: java not found on PATH. Install JDK 17 or newer." >&2
  exit 1
fi
if [[ -z "${ANDROID_SDK_ROOT:-}" && -z "${ANDROID_HOME:-}" ]]; then
  echo "WARNING: Neither ANDROID_SDK_ROOT nor ANDROID_HOME is set. Ensure your Android SDK is configured." >&2
fi
if [[ ! -x "./gradlew" ]]; then
  if [[ -f "./gradlew" ]]; then
    chmod +x ./gradlew
  else
    echo "ERROR: ./gradlew not found in project root." >&2
    exit 1
  fi
fi

echo "==> Step 2: Compiling / validating webapp assets"
ASSET_ARGS=()
if [[ "$EMBED_WEBAPP" -eq 1 ]]; then
  ASSET_ARGS+=(--embed-in-assets)
fi
bash scripts/build-webapp-assets.sh "${ASSET_ARGS[@]}"

if [[ "$RUN_CLEAN" -eq 1 ]]; then
  echo "==> Step 2b: Running Gradle clean (--clean requested)"
  ./gradlew clean
fi

if [[ "$RUN_TESTS" -eq 1 ]]; then
  echo "==> Step 3: Running tests"
  ./gradlew :app:testDebugUnitTest
  if command -v node >/dev/null 2>&1 && curl -s -o /dev/null http://127.0.0.1:8085; then
    echo "==> Running Firestore security rules tests against emulator"
    FIRESTORE_EMULATOR_HOST="127.0.0.1:8085" node --test firestore.test.js
  else
    echo "    Skipping Firestore rules test (emulator on 127.0.0.1:8085 or node not detected)."
  fi
fi

mkdir -p "$DIST_DIR"
SUMS_FILE="$DIST_DIR/SHA256SUMS.txt"
: > "$SUMS_FILE"

ensure_debug_keystore() {
  if [[ ! -f "debug.keystore" && -f "debug.keystore.base64" ]]; then
    echo "==> Restoring debug.keystore from debug.keystore.base64"
    base64 -d debug.keystore.base64 > debug.keystore
  fi
  if [[ ! -f "debug.keystore" ]]; then
    echo "ERROR: debug.keystore is missing and debug.keystore.base64 is unavailable." >&2
    exit 1
  fi
}

can_sign_release() {
  local ks="${KEYSTORE_PATH:-$ROOT_DIR/my-upload-key.jks}"
  [[ -f "$ks" && -n "${STORE_PASSWORD:-}" && -n "${KEY_PASSWORD:-}" ]]
}

if [[ "$MODE" == "debug" || "$MODE" == "all" ]]; then
  ensure_debug_keystore
  echo "==> Building debug APK (:app:assembleDebug)"
  ./gradlew :app:assembleDebug
  DEBUG_SRC="app/build/outputs/apk/debug/app-debug.apk"
  DEBUG_OUT="$DIST_DIR/RecurveScorebook-debug.apk"
  cp "$DEBUG_SRC" "$DEBUG_OUT"
  hash_file "$DEBUG_OUT" | tee -a "$SUMS_FILE"
  ls -lh "$DEBUG_OUT"
fi

if [[ "$MODE" == "release" || "$MODE" == "all" ]]; then
  if can_sign_release; then
    echo "==> Building signed release APK (:app:assembleRelease)"
    ./gradlew :app:assembleRelease
    RELEASE_SRC="app/build/outputs/apk/release/app-release.apk"
    RELEASE_OUT="$DIST_DIR/RecurveScorebook-release.apk"
    cp "$RELEASE_SRC" "$RELEASE_OUT"
    hash_file "$RELEASE_OUT" | tee -a "$SUMS_FILE"
    ls -lh "$RELEASE_OUT"

    if [[ "$BUILD_BUNDLE" -eq 1 ]]; then
      echo "==> Building signed release App Bundle (:app:bundleRelease)"
      ./gradlew :app:bundleRelease
      AAB_SRC="app/build/outputs/bundle/release/app-release.aab"
      AAB_OUT="$DIST_DIR/RecurveScorebook-release.aab"
      cp "$AAB_SRC" "$AAB_OUT"
      hash_file "$AAB_OUT" | tee -a "$SUMS_FILE"
      ls -lh "$AAB_OUT"
    fi
  elif [[ "$MODE" == "release" ]]; then
    cat >&2 <<EOF
ERROR: Release signing credentials are not configured.
Set the following environment variables (do not commit keystores or passwords):
  export KEYSTORE_PATH="\$PWD/my-upload-key.jks"
  export STORE_PASSWORD="<your-store-password>"
  export KEY_PASSWORD="<your-key-password>"

To create a new upload keystore (alias must be 'upload' to match app/build.gradle.kts):
  keytool -genkeypair -v -keystore my-upload-key.jks -keyalg RSA -keysize 2048 -validity 10000 -alias upload
EOF
    exit 1
  else
    echo "==> Skipping release APK (set KEYSTORE_PATH, STORE_PASSWORD, and KEY_PASSWORD to build release)."
  fi
fi

echo ""
echo "==> Build complete. Artifacts staged in $DIST_DIR/:"
ls -lh "$DIST_DIR"
