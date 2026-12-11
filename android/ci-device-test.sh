#!/usr/bin/env bash
set -Eeuo pipefail
cd -- "$(dirname -- "${BASH_SOURCE[0]}")"
collect_results() {
  mkdir -p native-screenshots
  adb pull /sdcard/Android/data/com.ledgerly.app.native.debug/files/ native-screenshots >/dev/null 2>&1 || true
  adb logcat -d > native-screenshots/device.log || true
}
trap collect_results EXIT
./gradlew --no-daemon :app:connectedDebugAndroidTest
