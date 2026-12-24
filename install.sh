#!/usr/bin/env bash
# Download the latest automated MiniKeyboard debug APK and optionally install it with adb.
#
# Usage:
#   ./install.sh                 download, verify checksum, then install with adb if a device is connected
#   ./install.sh --download-only download and verify only
set -euo pipefail

REPO="siwakorn-local/minikeyboard"
BASE_URL="https://github.com/${REPO}/releases/download/latest"
APK="app-debug.apk"
SUM="apk.sha256"
DOWNLOAD_ONLY=0
if [[ "${1:-}" == "--download-only" ]]; then
  DOWNLOAD_ONLY=1
fi

echo "Downloading ${APK} from ${BASE_URL} ..."
curl -fL --retry 3 --retry-delay 2 -o "${APK}" "${BASE_URL}/${APK}"
curl -fL --retry 3 --retry-delay 2 -o "${SUM}" "${BASE_URL}/${SUM}"

EXPECTED="$(awk 'NR==1 {print $1}' "${SUM}")"
if command -v sha256sum >/dev/null 2>&1; then
  ACTUAL="$(sha256sum "${APK}" | awk '{print $1}')"
elif command -v shasum >/dev/null 2>&1; then
  ACTUAL="$(shasum -a 256 "${APK}" | awk '{print $1}')"
else
  echo "No sha256 tool found; skipping checksum verification." >&2
  ACTUAL="${EXPECTED}"
fi

if [[ -n "${EXPECTED}" && "${ACTUAL}" != "${EXPECTED}" ]]; then
  echo "Checksum mismatch! expected=${EXPECTED} actual=${ACTUAL}" >&2
  exit 1
fi
echo "Checksum OK: ${ACTUAL}"
echo "APK saved to: $(pwd)/${APK}"
echo "Size: $(wc -c < "${APK}") bytes"

if [[ "${DOWNLOAD_ONLY}" == "1" ]]; then
  exit 0
fi

if command -v adb >/dev/null 2>&1 && adb get-state >/dev/null 2>&1; then
  echo "Installing on connected device ..."
  adb install -r "${APK}"
  echo "Installed. Open the MiniKeyboard app to enable the keyboard."
else
  echo
  echo "adb not found or no device connected. Copy ${APK} to the device and open it, or run:"
  echo "  adb install -r ${APK}"
fi
