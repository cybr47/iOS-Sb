#!/usr/bin/env bash
set -euo pipefail

package=dev.cybr47.iossb
activity="$package/.ui.SettingsActivity"
layout=/sdcard/launcher-smoke.xml

test -s "${1:?Pass the signed debug APK}"
adb install "$1"
adb logcat -b crash -c

for night_mode in no yes; do
  adb shell cmd uimode night "$night_mode"
  adb shell am force-stop "$package"
  launch="$(adb shell am start -W -a android.intent.action.MAIN \
    -c android.intent.category.LAUNCHER -n "$activity")"
  printf '%s\n' "$launch"
  if ! grep -Fq 'Status: ok' <<< "$launch"; then
    adb logcat -b crash -d
    exit 1
  fi

  adb shell uiautomator dump "$layout"
  screen="$(adb exec-out cat "$layout")"
  if ! grep -Fq 'text="iBar"' <<< "$screen" ||
     ! grep -Fq 'text="General"' <<< "$screen"; then
    adb logcat -b crash -d
    exit 1
  fi
  printf 'Settings opened with night mode set to %s\n' "$night_mode"
done

crashes="$(adb logcat -b crash -d)"
if grep -Fq "Process: $package," <<< "$crashes"; then
  printf '%s\n' "$crashes"
  exit 1
fi
