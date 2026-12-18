#!/bin/sh
# Select one installed HOME activity on the Sonivision hi352l, Android user 0.
set -eu

if [ "$#" -ne 2 ]; then
  echo "Usage: $0 TV_IP:PORT status|stock|flutter" >&2
  exit 2
fi
tv=$1
case "$2" in
  stock) target=com.vstv.mercurytransit/.TheActivity ;;
  flutter) target=dev.shiva.flutter_tv/.MainActivity ;;
  status) target= ;;
  *) echo "Use status, stock or flutter" >&2; exit 2 ;;
esac

adb_bin=${ANDROID_HOME:-"$HOME/Library/Android/sdk"}/platform-tools/adb
if [ ! -x "$adb_bin" ]; then adb_bin=adb; fi
device() { "$adb_bin" -s "$tv" "$@"; }
resolve_home() {
  device shell cmd package resolve-activity --brief --user 0 \
    -a android.intent.action.MAIN -c android.intent.category.HOME | tail -1
}

if [ "$(device get-state 2>/dev/null || true)" != device ]; then
  "$adb_bin" connect "$tv"
  trap '"$adb_bin" disconnect "$tv" >/dev/null 2>&1 || true' EXIT
fi
if [ "$(device shell getprop ro.product.model)" != hi352l ] ||
   [ "$(device shell am get-current-user)" != 0 ]; then
  echo 'Expected hi352l with Android user 0 active. Stopping.' >&2
  exit 1
fi
if [ -z "$target" ]; then
  resolve_home
  exit
fi
candidates=$(device shell cmd package query-activities --components --user 0 \
  -a android.intent.action.MAIN -c android.intent.category.HOME)
for component in com.vstv.mercurytransit/.TheActivity "$target"; do
  if ! printf '%s\n' "$candidates" | grep -Fxq "$component"; then
    echo "Missing HOME candidate $component. Stopping." >&2
    exit 1
  fi
done
device shell cmd package set-home-activity --user 0 "$target"
actual=$(resolve_home)
echo "Home resolves to $actual"
[ "$actual" = "$target" ] || exit 1
device shell am start -W -a android.intent.action.MAIN -c android.intent.category.HOME
