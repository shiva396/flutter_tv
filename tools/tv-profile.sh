#!/bin/sh
# Read-only snapshot. Never reset frame counters or force a collection.
set -eu
serial=${1:?Supply an ADB serial}
tv() { adb -s "$serial" shell "$@"; }
[ "$(tv getprop ro.product.model | tr -d '\r')" = hi352l ] || {
  echo 'Expected a connected hi352l' >&2
  exit 1
}
tv 'date
uptime
getprop sys.boot_completed
cmd package resolve-activity --brief --user 0 -a android.intent.action.MAIN -c android.intent.category.HOME
cmd package query-activities --components --user 0 -a android.intent.action.MAIN -c android.intent.category.HOME
dumpsys wifi | grep -E "^Wi-Fi is |^Wifi is " | head -1
grep -E "^(MemTotal|MemAvailable|SwapTotal|SwapFree):" /proc/meminfo
dumpsys window windows | grep mCurrentFocus
processes=$(ps -A)
for pkg in com.vstv.mercurytransit dev.shiva.flutter_tv; do
  echo "$pkg"
  echo "$processes" | grep -F "$pkg" | while read -r uid pid rest; do
    echo "PID $pid"
    dumpsys meminfo "$pid" | grep -E "TOTAL:|TOTAL PSS:"
  done
  if pidof "$pkg" >/dev/null; then
    dumpsys gfxinfo "$pkg" | grep -E "Total frames rendered|Janky frames|percentile:"
  fi
done
exit 0'
