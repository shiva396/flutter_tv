#!/bin/sh
# Start on the first Quick Launch card. Moves across Quick Launch and returns via an explicit Home intent.
set -eu
serial=${1:?Supply an authorized ADB serial}
adb -s "$serial" shell sh <<'ANDROID'
set -e
pkg=dev.shiva.flutter_tv
foreground() {
  dumpsys window windows | grep -F mCurrentFocus | grep -q "$pkg/" || {
    echo 'Cannot confirm Flutter TV is foreground. Stopping.' >&2
    exit 1
  }
}
sample() {
  foreground
  printf '%s ' "$1"
  dumpsys meminfo "$pkg" | grep -E 'TOTAL:|TOTAL PSS:'
}
foreground
sleep 5
for trial in 1 2 3; do
  sample "home-$trial"
  input keyevent 22 22 22 22 22 22 22
  sleep 2
  sample "right-$trial"
  input keyevent 21 21 21 21 21 21 21
  sleep 3
  sample "return-$trial"
  # Left at the first card enters the rail. Reset via the launcher activity.
  am start -W -a android.intent.action.MAIN -c android.intent.category.HOME -n dev.shiva.flutter_tv/.MainActivity >/dev/null
  sleep 2
done
ANDROID
