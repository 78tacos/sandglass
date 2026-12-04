#!/usr/bin/env bash
# Build sideloadable Android APKs for sandglass. Usage: scripts/build-release.sh [version]
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

VERSION="${1:-}"
if [[ -z "$VERSION" ]]; then
  VERSION="$(git describe --tags --always --dirty 2>/dev/null || true)"
fi
if [[ -z "$VERSION" ]]; then
  VERSION="dev"
fi
if [[ "$VERSION" != v* && "$VERSION" != dev* ]]; then
  VERSION="v${VERSION}"
fi

for var in SANDGLASS_KEYSTORE_FILE SANDGLASS_KEYSTORE_PASSWORD SANDGLASS_KEY_ALIAS SANDGLASS_KEY_PASSWORD; do
  if [[ -z "${!var:-}" ]]; then
    echo "Missing required release signing environment variable: ${var}" >&2
    exit 1
  fi
done

if [[ ! -f "$SANDGLASS_KEYSTORE_FILE" ]]; then
  echo "Release keystore file not found: ${SANDGLASS_KEYSTORE_FILE}" >&2
  exit 1
fi

OUT="${ROOT}/dist"
rm -rf "$OUT"
mkdir -p "$OUT"

chmod +x gradlew
./gradlew assembleRelease --stacktrace

APK_DIR="${ROOT}/app/build/outputs/apk/release"
UNIVERSAL=""
ARM64=""

if [[ -f "${APK_DIR}/app-universal-release.apk" ]]; then
  UNIVERSAL="${APK_DIR}/app-universal-release.apk"
elif [[ -f "${APK_DIR}/app-release.apk" ]]; then
  UNIVERSAL="${APK_DIR}/app-release.apk"
fi

if [[ -f "${APK_DIR}/app-arm64-v8a-release.apk" ]]; then
  ARM64="${APK_DIR}/app-arm64-v8a-release.apk"
fi

if [[ -z "$UNIVERSAL" ]]; then
  echo "No signed release APK found under ${APK_DIR}" >&2
  find "${ROOT}/app/build/outputs" -name '*.apk' -print >&2 || true
  exit 1
fi

cp "$UNIVERSAL" "${OUT}/sandglass-${VERSION}-android-universal-release.apk"
if [[ -n "$ARM64" ]]; then
  cp "$ARM64" "${OUT}/sandglass-${VERSION}-android-arm64-v8a-release.apk"
fi

(cd "$OUT" && sha256sum -- * > SHA256SUMS)
ls -la "$OUT"
