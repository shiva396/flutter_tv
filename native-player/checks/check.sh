#!/bin/sh
# Run from the project root. Live queries are opt-in.
set -eu
docker build -t binge-check native-player/checks
network=none
if [ "${1:-}" = "--live" ]; then network=bridge; fi
docker run --rm --network "$network" --memory 448m --cpus 2 --pids-limit 110 \
  --security-opt no-new-privileges --read-only --tmpfs /tmp:size=48m \
  -v "$PWD/native-player/src:/src:ro" -v "$PWD/native-player/checks:/checks:ro" \
  -v "$PWD/tools/check-media-tracks.sh:/tracks.sh:ro" binge-check sh -ec '
    cd /tmp
    javac -d /tmp /src/main/java/dev/shiva/player/StreamBuffer.java /src/main/java/dev/shiva/player/CatalogMatch.java /checks/*.java
    java -ea -cp /tmp dev.shiva.player.CatalogCheck
    python /checks/collections_test.py
    python /checks/sample_test.py
    python /checks/coverage_test.py
    java -ea -cp /tmp dev.shiva.player.BufferCheck
    sh /tracks.sh
    if [ "$1" = bridge ]; then python /checks/catalog_probe.py; fi
  ' check "$network"
