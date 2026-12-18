#!/bin/sh
# Run inside the dedicated discovery container. Only query the specified TV.
set -eu
tv=${1:-}
if ! printf '%s\n' "$tv" | grep -Eq '^[0-9]{1,3}(\.[0-9]{1,3}){3}:[0-9]{1,5}$'; then
  echo 'Usage: sh discover.sh TV_IPV4:PORT' >&2
  exit 2
fi

query() {
  timeout 20 adb -s "$tv" shell -n "$1"
}

# Leave an existing authorized session connected.
if [ "$(adb -s "$tv" get-state 2>/dev/null || true)" != device ]; then
  trap 'adb disconnect "$tv" >/dev/null 2>&1 || true' EXIT
  timeout 15 adb connect "$tv"
fi
model=$(query 'getprop ro.product.model')
if [ "$model" != hi352l ]; then
  echo "Expected hi352l, got $model. Stopping." >&2
  exit 1
fi
echo "Model $model"
query 'id; uname -rm; for p in ro.product.manufacturer ro.product.board ro.product.device ro.product.cpu.abilist ro.build.version.release ro.build.version.sdk ro.build.version.security_patch ro.build.display.id ro.build.fingerprint ro.config.low_ram dalvik.vm.heapsize ro.opengles.version; do echo "$p=$(getprop "$p")"; done'
query 'head /proc/cpuinfo; cat /sys/devices/system/cpu/present; head /proc/meminfo; cat /proc/swaps; cat /sys/block/mmcblk0/size; df -h /data'
query 'wm size; wm density; dumpsys display | grep -E "supportedModes|DisplayDeviceInfo"; dumpsys SurfaceFlinger | grep GLES'
query 'pm list features; pm get-install-location; pm list packages -3; cmd package help | grep -E "install |set-home-activity"'
query 'cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME'
query 'for c in HOME LEANBACK_LAUNCHER LAUNCHER; do echo "$c"; cmd package query-activities --components -a android.intent.action.MAIN -c android.intent.category.$c; done'
query 'service list; dumpsys tv_input'
query 'dumpsys input | grep -E "KeyLayoutFile|Hi keyboard|Hi Keypad"; grep -E "DPAD|BACK|HOME|VOLUME" /vendor/usr/keylayout/Vendor_0001_Product_0001.kl'
