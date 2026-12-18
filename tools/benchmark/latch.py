"""Split short release trials at SurfaceFlinger's three timing markers."""
import csv
import sys
from pathlib import Path


def split(events, frames):
    if len(events) != 8 or len(frames) >= 127:
        raise ValueError('Incomplete input or potentially wrapped history')
    if any(b - a < 250_000_000 for a, b in zip(events, events[1:])):
        raise ValueError('Overlapping observation windows')
    for index, key in enumerate(events, 1):
        matches = [(desired, present, ready) for desired, present, ready in frames
                   if key <= desired < key + 250_000_000]
        if len(matches) != 1:
            yield index, 'missing' if not matches else 'ambiguous', *([None] * 4)
            continue
        desired, present, ready = matches[0]
        if not desired <= ready <= present < key + 250_000_000:
            yield index, 'invalid', *([None] * 4)
            continue
        yield index, 'ok', *((t - s) / 1e6 for s, t in (
            (key, desired), (desired, ready), (ready, present), (key, present)))


def trials(lines):
    run = 0
    active = False
    for line in lines:
        fields = line.split()
        if not fields:
            continue
        if fields[0] == 'RUN':
            if active:
                raise ValueError('Missing END')
            run += 1
            active = True
            keys, frames = [], []
        elif fields[0] == 'KEY' and active:
            keys.append(int(fields[1]))
        elif fields[0] == 'FRAME' and active:
            frames.append(tuple(map(int, fields[1:])))
        elif fields[0] == 'END' and active:
            for row in split(keys, frames):
                yield run, *row
            active = False
    if active or not run:
        raise ValueError('Expected complete runs')


if __name__ == '__main__':
    out = csv.writer(sys.stdout, lineterminator='\n')
    out.writerow(['build', 'trial', 'key', 'status', 'key_desired_ms',
                  'desired_ready_ms', 'ready_present_ms', 'total_ms'])
    for path in sys.argv[1:]:
        with open(path) as log:
            for row in trials(log):
                out.writerow([Path(path).stem, *row])
