#!/bin/sh
# Read only the two known hi352l launcher APKs. No app data is copied.
set -eu
umask 077
cd "$(dirname "$0")/.."
serial=${1:?Supply the TV ADB serial}
device() { adb -s "$serial" "$@" </dev/null; }
[ "$(device shell getprop ro.product.model)" = hi352l ] || {
  echo "Expected hi352l" >&2
  exit 1
}
dir=discovery-local/mercury-backup
mkdir -p "$dir"
details=$(device shell dumpsys package com.vstv.mercurytransit)
updated=$(printf '%s\n' "$details" | sed -n 's|^ *codePath=\(/data/app/com\.vstv\.mercurytransit-[A-Za-z0-9_+=/-]*\)$|\1|p' | head -1)
tmp=$(mktemp -d "$dir/.pending.XXXXXX")
trap 'rm -f "$tmp"/*.apk; rmdir "$tmp"' EXIT
while read -r expected name; do
  case "$name" in
    MercuryTransit-1.0.8066.apk) src=/system/app/VsMercuryLauncher/VsMercuryLauncher.apk ;;
    MercuryTransit-1.0.8078.apk)
      [ -n "$updated" ] || { echo 'Missing launcher update' >&2; exit 1; }
      src="$updated/base.apk" ;;
    *) echo 'Unexpected backup name' >&2; exit 1 ;;
  esac
  actual=$(device shell sha256sum "$src")
  [ "${actual%% *}" = "$expected" ] || {
    echo "Unrecognized version of $name. Review the firmware before continuing." >&2
    exit 1
  }
  if [ ! -e "$dir/$name" ]; then
    device pull "$src" "$tmp/$name"
    printf '%s  %s\n' "$expected" "$tmp/$name" | shasum -a 256 -c -
    mv -n "$tmp/$name" "$dir/$name"
  fi
done < docs/recovery/SHA256SUMS
(cd "$dir" && shasum -a 256 -c ../../docs/recovery/SHA256SUMS)
