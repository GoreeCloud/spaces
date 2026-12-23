#!/usr/bin/env bash
# Boots a fresh emulator on a hosted runner, runs one Python test against it, then removes it.
# Usage: SPACES_DISPOSABLE_QA=yes tests/with_emulator.sh tests/<test>.py
set -euo pipefail
if [ "${GITHUB_ACTIONS:-}" != true ] || [ "${SPACES_DISPOSABLE_QA:-}" != yes ]; then
  echo "Hosted disposable QA opt-in required" >&2
  exit 1
fi
test -c /dev/kvm
sudo chgrp "$(id -gn)" /dev/kvm
sudo chmod g+rw /dev/kvm
export ANDROID_USER_HOME="$RUNNER_TEMP/spaces-android"
export ANDROID_EMULATOR_HOME="$ANDROID_USER_HOME"
export ANDROID_AVD_HOME="$ANDROID_USER_HOME/avd"
mkdir -p "$ANDROID_AVD_HOME"
printf 'no\n' | avdmanager create avd -n spaces_fixture -k 'system-images;android-36;default;x86_64' -p "$ANDROID_AVD_HOME/spaces_fixture.avd"
adb start-server
"$ANDROID_HOME/emulator/emulator" -avd spaces_fixture -port 5554 -no-window -no-audio -no-boot-anim -no-snapshot -gpu swiftshader_indirect -memory 2048 > "$RUNNER_TEMP/spaces-emulator.log" 2>&1 &
pid=$!
trap 'rc=$?; if [ "$rc" -ne 0 ]; then tail -80 "$RUNNER_TEMP/spaces-emulator.log" || true; fi; adb -s emulator-5554 emu kill || true; kill "$pid" 2>/dev/null || true' EXIT
for _ in $(seq 1 100); do
  kill -0 "$pid"
  if [ "$(adb -s emulator-5554 shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ]; then break; fi
  sleep 3
done
test "$(adb -s emulator-5554 shell getprop sys.boot_completed | tr -d '\r')" = 1
adb -s emulator-5554 shell wm size 1080x1920
adb -s emulator-5554 shell wm density 360
python3 "$1"
