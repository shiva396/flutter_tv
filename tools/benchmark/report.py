"""Parse the TV's clock, process CPU counters and SurfaceFlinger history."""
import csv
import math
import statistics
import sys
from collections import defaultdict


def match_frames(events, frames):
    frames.sort()
    # On this firmware the SurfaceFlinger ring holds 127 samples.
    # Exclude the partial interval where old entries were overwritten.
    truncated = len(frames) >= 127
    # Require a new desired presentation timestamp, not one queued before the press.
    latency = []
    for event in events:
        if truncated and event < frames[0][0]:
            latency.append(None)
            continue
        value = next(((shown-event)/1e6 for desired, shown in frames
                      if event <= desired <= shown < event + 500000000), None)
        latency.append(value)
    return latency, truncated


def read_active(lines):
    active = False
    for line in lines:
        parts = line.split()
        if not parts:
            continue
        if parts[0] == 'PASS':
            if active:
                raise ValueError('Incomplete active pass')
            active = True
            number = int(parts[1])
            events, frames = [], []
        elif parts[0] == 'KEY' and active:
            events.append(int(parts[1]))
        elif parts[0] == 'FRAME' and active:
            desired, shown = map(int, parts[1:3])
            if 0 < desired <= shown < 2**63 - 1:
                frames.append((desired, shown))
        elif parts[0] == 'TOTAL:' and active:
            if len(events) != 8:
                raise ValueError('Expected eight presses')
            latency, _ = match_frames(events, frames)
            yield [number, int(parts[1]), int(parts[-1]), *latency]
            active = False
    if active:
        raise ValueError('Incomplete active pass')


def read_trials(lines):
    trial = None
    for line in lines:
        parts = line.split()
        if not parts:
            continue
        key = parts[0]
        if key == 'RUN':
            if trial is not None:
                raise ValueError('Incomplete trial')
            trial = parts[1]
            times, memory, swap, events, frames = [], [], [], [], []
            activity_ms = None
            cpu = None
            warm = False
        elif key == 'ThisTime:':
            activity_ms = int(parts[1])
        elif key == 'TotalTime:':
            times.append(int(parts[1]))
        elif key == 'TOTAL:':
            memory.append(int(parts[1]))
            swap.append(int(parts[-1]))
        elif key == 'CPU':
            hz, idle, elapsed, active, duration = map(int, parts[1:])
            cpu = (100e9 * idle / hz / elapsed, 100e9 * active / hz / duration)
        elif key == 'KEY':
            events.append(int(parts[1]))
        elif key == 'FRAME':
            desired, shown = map(int, parts[1:3])
            if 0 < desired <= shown < 2**63 - 1:
                frames.append((desired, shown))
        elif key == 'WARM':
            warm = True
        elif key == 'END':
            if len(times) != 2 or len(memory) != 2 or len(events) != 8 or cpu is None:
                raise ValueError('Missing trial measurements')
            latency, truncated = match_frames(events, frames)
            yield [trial, activity_ms or times[0], times[1] if warm else None, *memory, *swap, *cpu,
                   None if truncated or elapsed < 4_000_000_000 else
                   sum(events[0]-4000000000 <= t < events[0] for t, _ in frames),
                   *latency, times[0]]
            trial = None
        elif key == 'ABORT':
            raise ValueError(line)
    if trial is not None:
        raise ValueError('Incomplete trial')


def summarize(rows):
    grouped = defaultdict(list)
    for row in rows:
        grouped[row[0]].append(row)
    print("target runs start return pss1 pss2 swap1 swap2 idleCPU navCPU idleFrames n p50 p90", file=sys.stderr)
    for name, trials in grouped.items():
        stats = [statistics.median([r[i] for r in trials if r[i] is not None] or [math.nan])
                 for i in range(1, 10)]
        samples = sorted(t for trial in trials for t in trial[10:18] if t is not None)
        timing = [statistics.median(samples), samples[math.ceil(.9 * len(samples))-1]] if samples else []
        print(name, len(trials), *(round(x, 2) for x in stats), len(samples),
              *(round(x, 2) for x in timing), file=sys.stderr)


COLUMNS = ['target', 'start_ms', 'return_ms', 'idle_kib', 'after_kib',
           'idle_swap_kib', 'after_swap_kib', 'idle_cpu_pct', 'nav_cpu_pct',
           'idle_frames_4s'] + ['key%d_ms' % i for i in range(1, 9)] + ['start_total_ms']


def read_csv(lines):
    reader = csv.reader(lines)
    if next(reader, None) != COLUMNS:
        raise ValueError('Unexpected benchmark columns')
    for row in reader:
        if len(row) != len(COLUMNS):
            raise ValueError('Incomplete result')
        yield [row[0], *(float(value) if value else None for value in row[1:])]


if __name__ == '__main__':
    if sys.argv[1:] == ['--csv']:
        summarize(read_csv(sys.stdin))
    elif sys.argv[1:] == ['--active']:
        passes = list(read_active(sys.stdin))
        if [row[0] for row in passes] != [1, 2, 3]:
            raise ValueError('Expected three passes')
        output = csv.writer(sys.stdout, lineterminator='\n')
        output.writerow(['pass', 'after_kib', 'after_swap_kib', *COLUMNS[10:18]])
        for row in passes:
            output.writerow([round(x, 3) if x is not None else None for x in row])
    elif len(sys.argv) == 1:
        data = list(read_trials(sys.stdin))
        if not data:
            raise ValueError('No completed trials')
        summarize(data)
        output = csv.writer(sys.stdout, lineterminator='\n')
        output.writerow(COLUMNS)
        for record in data:
            output.writerow([round(x, 3) if isinstance(x, float) else x for x in record])
    else:
        sys.exit('usage: report.py [--csv|--active] < input')
