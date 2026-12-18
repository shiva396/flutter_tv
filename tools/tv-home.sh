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
# A user-scoped uninstall leaves the signed system package on the TV.
# Only restore that package when the operator explicitly selects stock.
if [ "$2" = stock ]; then
  stock_pkg=com.vstv.mercurytransit
  installed=$(device shell pm list packages --user 0 "$stock_pkg")
  if ! printf '%s\n' "$installed" | grep -Fxq "package:$stock_pkg"; then
    available=$(device shell pm list packages -s -u --user 0 "$stock_pkg")
    if ! printf '%s\n' "$available" | grep -Fxq "package:$stock_pkg"; then
      echo 'Mercury Transit is missing from the system image. Stopping.' >&2
      exit 1
    fi
    device shell cmd package install-existing --user 0 "$stock_pkg"
  fi
fi
candidates=$(device shell cmd package query-activities --components --user 0 \
  -a android.intent.action.MAIN -c android.intent.category.HOME)
if ! printf '%s\n' "$candidates" | grep -Fxq "$target"; then
  echo "Missing HOME candidate $target. Stopping." >&2
  exit 1
fi
device shell cmd package set-home-activity --user 0 "$target"
actual=$(resolve_home)
echo "Home resolves to $actual"
[ "$actual" = "$target" ] || exit 1
device shell am start -W -a android.intent.action.MAIN -c android.intent.category.HOME
