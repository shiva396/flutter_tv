"""Prefer another version where a movie container did not yield both frames."""
from pathlib import Path
import collections,sys,json
from export_checked import load

folder=Path(sys.argv[1])
def pair(row):return (row['id'],row['episode'])
def files(names):return load([folder/(n+'.jsonl') for n in names])
jobs=['pack-tests','other-tests','gap-tests']
attempted={pair(r):r for r in files([job+'-queue' for job in jobs])}
failed={pair(r) for r in files(jobs) if 'error' in r}
failed.difference_update(pair(r) for r in files(jobs+['retry-tests']) if 'error' not in r)
choices=collections.defaultdict(list)
for r in files(['packfiles','otherfiles','gapfiles']):
    if pair(r) in failed and r!=attempted[pair(r)]:choices[pair(r)].append(r)
already={(pair(r),r['key'],r['file']) for r in files(['tried'])}
for k in sorted(failed):
    versions=choices[k]
    if not versions or attempted[k]['file'].lower().endswith('mkv'):
        versions=[attempted[k]]+versions
    available=[r for r in versions if (k,r['key'],r['file']) not in already]
    if available:
        print(json.dumps(min(available,key=lambda r:(not r['file'].lower().endswith('mkv'),r['size']))))
