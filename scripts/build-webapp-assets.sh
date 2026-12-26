#!/usr/bin/env bash
set -euo pipefail

# Validates the source HTML webapp and verifies all bundled Android visual/config assets.
# Stages a clean archival copy of the HTML webapp under build/webapp-dist/ (without bloating
# the native APK unless --embed-in-assets is passed explicitly).

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT_DIR"

WEBAPP_SRC="public/assets/aistudio/Recurve_Scorebook__3__63949b01.html"
STAGE_DIR="build/webapp-dist"
EMBED_IN_ASSETS=0

for arg in "$@"; do
  case "$arg" in
    --embed-in-assets)
      EMBED_IN_ASSETS=1
      ;;
    -h|--help)
      echo "Usage: $0 [--embed-in-assets]"
      echo "  --embed-in-assets  Also copy index.html into app/src/main/assets/webapp/"
      exit 0
      ;;
    *)
      echo "Unknown option: $arg" >&2
      exit 1
      ;;
  esac
done

echo "==> Validating source HTML webapp asset"
if [[ ! -s "$WEBAPP_SRC" ]]; then
  echo "ERROR: Source HTML webapp not found or empty: $WEBAPP_SRC" >&2
  exit 1
fi

mkdir -p "$STAGE_DIR"
cp "$WEBAPP_SRC" "$STAGE_DIR/index.html"

if command -v sha256sum >/dev/null 2>&1; then
  HASH_CMD=(sha256sum)
else
  HASH_CMD=(shasum -a 256)
fi

HTML_BYTES=$(wc -c < "$STAGE_DIR/index.html" | tr -d ' ')
HTML_SHA=$("${HASH_CMD[@]}" "$STAGE_DIR/index.html" | awk '{print $1}')
echo "    Staged: $STAGE_DIR/index.html (${HTML_BYTES} bytes)"
echo "    SHA256: $HTML_SHA"

if [[ "$EMBED_IN_ASSETS" -eq 1 ]]; then
  ASSET_DIR="app/src/main/assets/webapp"
  mkdir -p "$ASSET_DIR"
  cp "$STAGE_DIR/index.html" "$ASSET_DIR/index.html"
  echo "    Embedded copy written to: $ASSET_DIR/index.html"
fi

echo "==> Verifying bundled Android resources and Firebase config"
REQUIRED_FILES=(
  "app/src/main/res/font/lora.ttf"
  "app/src/main/res/font/plus_jakarta_sans.ttf"
  "app/src/main/res/drawable/ic_launcher_background.xml"
  "app/src/main/res/drawable/ic_launcher_foreground.xml"
  "app/src/main/res/mipmap-xxxhdpi/ic_launcher.png"
  "app/src/main/res/mipmap-xxxhdpi/ic_launcher_round.png"
  "app/google-services.json"
  "app/src/main/res/values/firebase_applet_config.xml"
)

MISSING=0
for f in "${REQUIRED_FILES[@]}"; do
  if [[ ! -s "$f" ]]; then
    echo "ERROR: Missing or empty required file: $f" >&2
    MISSING=1
  else
    echo "    OK: $f"
  fi
done

if [[ "$MISSING" -ne 0 ]]; then
  exit 1
fi

echo "==> Webapp assets and Android resources verified."
