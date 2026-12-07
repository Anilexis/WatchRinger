#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
SDK_DIR="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-/opt/android-sdk}}"
APKANALYZER="$SDK_DIR/cmdline-tools/23.0/bin/apkanalyzer"
APKSIGNER="$SDK_DIR/build-tools/37.0.0/apksigner"

PHONE_APK="${1:-$ROOT_DIR/android/phone/build/outputs/apk/debug/phone-debug.apk}"
WEAR_APK="${2:-$ROOT_DIR/android/wear/build/outputs/apk/debug/wear-debug.apk}"

for apk in "$PHONE_APK" "$WEAR_APK"; do
  if [ ! -f "$apk" ]; then
    echo "ERROR: APK not found: $apk" >&2
    exit 1
  fi
done

get_app_id() {
  "$APKANALYZER" manifest application-id "$1"
}

get_cert_sha256() {
  "$APKSIGNER" verify --print-certs "$1" 2>/dev/null | awk '/certificate SHA-256 digest:/ {print $NF}' | head -n 1
}

PHONE_ID="$(get_app_id "$PHONE_APK")"
WEAR_ID="$(get_app_id "$WEAR_APK")"
PHONE_CERT="$(get_cert_sha256 "$PHONE_APK")"
WEAR_CERT="$(get_cert_sha256 "$WEAR_APK")"

echo "=== APK Verification ==="
echo "Phone APK : $PHONE_APK"
echo "  applicationId : $PHONE_ID"
echo "  cert SHA-256  : $PHONE_CERT"
echo "  file SHA-256  : $(sha256sum "$PHONE_APK" | awk '{print $1}')"
echo
echo "Wear APK  : $WEAR_APK"
echo "  applicationId : $WEAR_ID"
echo "  cert SHA-256  : $WEAR_CERT"
echo "  file SHA-256  : $(sha256sum "$WEAR_APK" | awk '{print $1}')"
echo

if [ "$PHONE_ID" != "$WEAR_ID" ]; then
  echo "ERROR: applicationId mismatch ($PHONE_ID != $WEAR_ID)" >&2
  exit 1
fi

if [ -z "$PHONE_CERT" ] || [ "$PHONE_CERT" != "$WEAR_CERT" ]; then
  echo "ERROR: Signing certificate SHA-256 mismatch ($PHONE_CERT != $WEAR_CERT)" >&2
  exit 1
fi

echo "[OK] Both APKs share identical applicationId ($PHONE_ID) and signing certificate."
