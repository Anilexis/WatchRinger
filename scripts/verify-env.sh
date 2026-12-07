#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
SDK_DIR="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-/opt/android-sdk}}"
FAIL=0

check_cmd() {
  local name="$1"
  if command -v "$name" >/dev/null 2>&1; then
    printf "[OK]   %-14s -> %s\n" "$name" "$(command -v "$name")"
  else
    printf "[FAIL] %-14s -> not found in PATH\n" "$name"
    FAIL=1
  fi
}

check_dir() {
  local label="$1"
  local path="$2"
  if [ -d "$path" ]; then
    printf "[OK]   %-14s -> %s\n" "$label" "$path"
  else
    printf "[FAIL] %-14s -> missing %s\n" "$label" "$path"
    FAIL=1
  fi
}

echo "=== WATCH Development Environment Check ==="
check_cmd java
check_cmd javac
check_cmd adb
check_cmd apksigner
check_cmd ktlint
check_cmd git
check_cmd keytool

check_dir "ANDROID_HOME" "$SDK_DIR"
check_dir "android-36" "$SDK_DIR/platforms/android-36"
check_dir "android-37.2" "$SDK_DIR/platforms/android-37.2"
check_dir "build-tools" "$SDK_DIR/build-tools/37.0.0"

echo
echo "--- Versions ---"
java -version 2>&1 | head -n 2
adb --version | head -n 2
ktlint --version
git --version

if [ -x "$ROOT_DIR/android/gradlew" ]; then
  echo "--- Gradle Wrapper ---"
  (cd "$ROOT_DIR/android" && ./gradlew --version | grep -E '^(Gradle |Kotlin:|JVM:)')
else
  echo "[FAIL] gradlew not found or not executable at $ROOT_DIR/android/gradlew"
  FAIL=1
fi

if [ "$FAIL" -ne 0 ]; then
  echo
  echo "Environment check FAILED."
  exit 1
fi

echo
echo "Environment check PASSED."
