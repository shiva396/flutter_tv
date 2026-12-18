#!/bin/sh
# Read a title export, probe public samples in a disposable container, publish local results.
set -eu
directory=$(cd "${1:-discovery-local}" && pwd)
test -s "$directory/Binge-Watch.csv"
docker build -t binge-check native-player/checks
run_check() {
    docker run --rm -i --memory=384m --cpus=2 --read-only --pids-limit=100 \
        --security-opt no-new-privileges --tmpfs /tmp:size=64m \
        -v "$PWD/native-player/checks:/checks:ro" \
        -v "$directory/Binge-Watch.csv:/titles.csv:ro" binge-check python -B "/checks/$1"
}
work=$(mktemp -d "$directory/audit.XXXXXXXX")
trap 'rm -rf "$work"' EXIT
cp "$directory/Binge-Watch.csv" "$work/"
run_check lookup.py >"$work/candidates.jsonl"
run_check sample.py <"$work/candidates.jsonl" >"$work/samples.jsonl"
python3 native-player/checks/export_checked.py "$work"
for result in checked.jsonl Playback.csv Playback.html; do
    mv "$work/$result" "$directory/$result"
done
