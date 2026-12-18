#!/bin/sh
set -eu
: "${ANDROID_HOME:?set Android SDK path}"
: "${ANDROID_SERIAL:?select a TV}"
out=$(mktemp -d)
trap 'rm -rf "$out"' EXIT
sdk="$ANDROID_HOME/platforms/android-36/android.jar"
javac --release 8 -cp "$sdk" -d "$out" tools/benchmark/RemoteProbe.java
"$ANDROID_HOME/build-tools/36.0.0/d8" --min-api 24 --lib "$sdk" --output "$out/probe.jar" "$out/RemoteProbe.class"
adb push "$out/probe.jar" /data/local/tmp/flutter-tv-bench.jar
