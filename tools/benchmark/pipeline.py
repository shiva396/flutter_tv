"""Correlate the eight isolated Android D-pad events in one instrumented trial."""
import csv
import statistics
import sys
from collections import defaultdict

COLUMNS = ['dispatch', 'to_dart', 'wait_build', 'build', 'to_desired',
           'desired_ready', 'ready_present', 'total']


def stages(lines):
    data = defaultdict(list)
    for line in lines:
        fields = line.split()
        if fields and fields[0] in {'KEY', 'INPUT', 'DART', 'PIPE', 'FRAME'}:
            kind, *values = fields
            scale = 1000 if kind in {'DART', 'PIPE'} else 1
            data[kind].append([int(v)*scale for v in values])
    if any(len(data[k]) != 8 for k in ('KEY', 'INPUT', 'DART')):
        raise ValueError('Expected exactly eight injections and horizontal key downs')
    for (start,), (dispatch, end), (dart,) in zip(data['KEY'], data['INPUT'], data['DART']):
        limit = start + 250_000_000  # First half of each 500 ms interval.
        if not start <= dispatch <= dart < limit or end < dispatch:
            raise ValueError('Unmatched Android and Dart events')
        # Require a single frame following the key, with a desired timestamp
        # close to raster finish. Never substitute an unrelated idle frame.
        matches = []
        for _, build, built, raster, finish in data['PIPE']:
            if not dart <= build <= built <= raster <= finish < limit:
                continue
            for desired, shown, ready in data['FRAME']:
                if (raster <= desired <= ready <= shown < limit and
                        abs(desired - finish) <= 10_000_000):
                    matches.append([start, dispatch, dart, build, built, desired, ready, shown])
        if len(matches) != 1:
            raise ValueError(f'Expected one matching presentation, got {len(matches)}')
        points = matches[0]
        yield [(b-a)/1e6 for a,b in zip(points,points[1:])] + [(points[-1]-start)/1e6]


if __name__ == '__main__':
    rows = list(stages(sys.stdin))
    writer = csv.writer(sys.stdout, lineterminator='\n')
    writer.writerow([name+'_ms' for name in COLUMNS])
    for row in rows:
        writer.writerow([round(n,3) for n in row])
    print(dict(zip(COLUMNS, [round(statistics.median(v),2) for v in zip(*rows)])),
          file=sys.stderr)
