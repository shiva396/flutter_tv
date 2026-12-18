#!/bin/sh
set -eu
# Uses Flutter test fixtures only. Does not require a connected device.
mkdir -p discovery-local docs/art
fonts="$(dirname "$(command -v flutter)")/cache/artifacts/material_fonts"
test -d "$fonts" || { echo 'Run with the Flutter SDK bin directory on PATH.' >&2; exit 1; }
flutter test --dart-define="DEMO_FONTS=$fonts" test/launcher_tour_test.dart
ffmpeg -loglevel error -y -framerate 1 -i discovery-local/tour%d.png -frames:v 12 \
    -vf "scale=896:-2:flags=lanczos,split[a][b];[a]palettegen[p];[b][p]paletteuse=dither=bayer" -loop 0 docs/art/remote.gif
ffmpeg -loglevel error -y -framerate 1 -i discovery-local/tour%d.png \
    -vf fps=24 -t 12 -pix_fmt yuv420p -c:v libx264 -crf 19 -movflags +faststart docs/art/remote.mp4
