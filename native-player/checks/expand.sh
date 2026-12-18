#!/bin/sh
# Run after audit.sh using the same private title CSV. Preserve the prior export.
set -eu
directory=$(cd "${1:-discovery-local}" && pwd)
test -s "$directory/checked.jsonl"
test -s "$directory/Binge-Watch.csv"
docker build -t binge-check native-player/checks
work=$(mktemp -d "$directory/expand.XXXXXXXX")
echo "Audit directory $work"
cp "$directory/Binge-Watch.csv" "$work/"
cp "$directory/checked.jsonl" "$work/initial-258.jsonl"
touch "$work/guides.jsonl" "$work/packfiles.jsonl" "$work/otherfiles.jsonl"
run() {
    docker run --rm -i --read-only --tmpfs /tmp:size=64m --memory=384m --cpus=2 \
        --pids-limit 100 --security-opt no-new-privileges \
        -v "$PWD/native-player/checks:/checks:ro" -v "$work/Binge-Watch.csv:/titles.csv:ro" \
        -v "$work/initial-258.jsonl:/initial:ro" -v "$work/guides.jsonl:/guides:ro" \
        -v "$work/packfiles.jsonl:/packs:ro" -v "$work/otherfiles.jsonl:/otherfiles:ro" \
        -v "$work/candidates.jsonl:/prior:ro" binge-check python -B "$@"
}
touch "$work/candidates.jsonl"
run /checks/lookup.py >"$work/candidates.jsonl"
run /checks/guides.py >"$work/guides.jsonl"
run /checks/expand.py >"$work/packfiles.jsonl"
run /checks/expand.py more >"$work/otherfiles.jsonl"
run /checks/gaps.py >"$work/gapfiles.jsonl"
run /checks/remaining_movies.py >"$work/remaining.jsonl"
run /checks/sample.py <"$work/remaining.jsonl" >"$work/movie-tests.jsonl"
set --
for stage in pack other gap; do
    python3 native-player/checks/episode_queue.py "$work" "${stage}files" "$@" >"$work/$stage-tests-queue.jsonl"
    run /checks/expand.py probe <"$work/$stage-tests-queue.jsonl" >"$work/$stage-tests.jsonl"
    set -- "$@" "$stage-tests-queue"
done
python3 native-player/checks/retry_queue.py "$work" >"$work/retry-queue.jsonl"
run /checks/expand.py probe retry <"$work/retry-queue.jsonl" >"$work/retry-tests.jsonl"
python3 native-player/checks/export_checked.py "$work"
python3 - "$work" >"$work/runtime-queue.jsonl" <<'PY'
from pathlib import Path
import json,sys
seen=set()
for item in map(json.loads,(Path(sys.argv[1])/'checked.jsonl').open()):
    if item['id'] in seen:continue
    seen.add(item['id'])
    print(json.dumps([item['id'],'series' if item['episode'] else 'movie']))
PY
run /checks/runtime_check.py <"$work/runtime-queue.jsonl" >"$work/runtimes.jsonl"
python3 native-player/checks/export_checked.py "$work"
python3 native-player/checks/coverage.py "$work"
