#!/usr/bin/env bash
set -e

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "$SCRIPT_DIR"

export ANDROID_HOME="${ANDROID_HOME:-$HOME/Android/Sdk}"
APP_ID="com.scc.votes"
MAIN_ACTIVITY="com.scc.votes/.ui.auth.LoginActivity"

deploy() {
  echo ""
  echo "[$(date +%H:%M:%S)] Building & installing SCC VOTES onto your phone..."
  if ./gradlew installDebug; then
    echo "[$(date +%H:%M:%S)] Relaunching SCC VOTES..."
    adb shell am force-stop "$APP_ID" 2>/dev/null || true
    adb shell am start -n "$MAIN_ACTIVITY" >/dev/null 2>&1 || \
      adb shell monkey -p "$APP_ID" -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1
    echo "[$(date +%H:%M:%S)] Live on phone! Watching app/src/ for changes..."
  else
    echo "[$(date +%H:%M:%S)] Build failed — fix the error and save to retry."
  fi
}

get_checksum() {
  find app/src app/build.gradle -type f -printf '%T@ %p\n' 2>/dev/null | sort | md5sum | awk '{print $1}'
}

echo "=== SCC VOTES — Auto-Build & Live Preview Watcher ==="
if ! adb devices | grep -qE '[[:space:]]device$'; then
  echo "No ADB device connected! Run ./connect-wireless.sh first (or plug in USB)."
  exit 1
fi

LAST_HASH="$(get_checksum)"
deploy

while true; do
  sleep 1.5
  NEW_HASH="$(get_checksum)"
  if [ "$NEW_HASH" != "$LAST_HASH" ]; then
    LAST_HASH="$NEW_HASH"
    deploy
  fi
done
