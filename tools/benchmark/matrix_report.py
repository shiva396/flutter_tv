"""Read one or more complete Android 9 matrix runs on stdin."""
import csv
import re
import sys

from report import match_frames

FIELDS = ['Java Heap', 'Native Heap', 'Code', 'Stack', 'Graphics', 'Private Other', 'System']


def trials(lines):
    trial = None
    for line in lines:
        line = line.strip()
        if line.startswith('RUN '):
            if trial is not None:
                raise ValueError('Interrupted run')
            trial = dict(mode=line.split()[1])
            events, frames = [], []
            phase = 'cold'
        elif trial is None:
            continue
        elif line == 'RETURN':
            phase = 'return'
        elif line.startswith('ThisTime:') and phase == 'cold':
            trial['cold_ms'] = int(line.split()[1])
        elif line.startswith('TotalTime:') and phase == 'return':
            trial['return_ms'] = int(line.split()[1])
        elif line in ('WARM', 'RESTARTED'):
            trial['warm'] = int(line == 'WARM')
        elif line.startswith('SAMPLE '):
            sample = line.split()[1]
        elif line.startswith('TOTAL '):
            _, _, dirty, clean, *_ = line.split()
            trial[sample + '_dirty'] = int(dirty)
            trial[sample + '_clean'] = int(clean)
        elif line.startswith(('.so mmap ', '.apk mmap ', '.ttf mmap ', '.dex mmap ', '.oat mmap ', '.art mmap ')):
            name, _, val, *_ = line.split()
            trial[sample + '_' + name[1:]] = int(val)
        elif line.startswith('TOTAL:'):
            trial[sample + '_kib'] = int(line.split()[1])
            trial[sample + '_swap_kib'] = int(line.split()[-1])
        elif line.startswith('CPU '):
            hz, _, _, ticks, nanos = map(float, line.split()[1:])
            trial['cpu_pct'] = round(1e11 * ticks / hz / nanos, 3)
        elif line.startswith('KEY '):
            events.append(int(line.split()[1]))
        elif line.startswith('FRAME '):
            desired, shown = map(int, line.split()[1:3])
            if 0 < desired <= shown < 2**63 - 1:
                frames.append((desired, shown))
        elif line == 'END':
            if trial['mode'] in 'EFGT':
                if len(events) != 8:
                    raise ValueError('Incomplete key probe')
                latency, _ = match_frames(events, frames)
                for i, ms in enumerate(latency, 1):
                    if ms is not None:
                        trial[f'key{i}_ms'] = round(ms, 3)
            for name in ('cold_ms', 'early_kib', 'settled_kib', 'after_kib', 'return_ms', 'warm'):
                if name not in trial:
                    raise ValueError(name)
            yield trial
            trial = None
        elif (match := re.fullmatch(r'(.+):\s+(\d+)', line)) and match[1] in FIELDS:
            trial[sample + '_' + match[1].lower().replace(' ', '_')] = int(match[2])
    if trial is not None:
        raise ValueError('Incomplete trial')


if __name__ == '__main__':
    rows = list(trials(sys.stdin))
    writer = csv.DictWriter(sys.stdout, list(dict.fromkeys(k for row in rows for k in row)), lineterminator='\n')
    writer.writeheader()
    writer.writerows(rows)
