import json,collections,sys
from pathlib import Path
folder=Path(sys.argv[1])
def load(s):
    return map(json.loads,(folder/(s+'.jsonl')).open())
def ident(row):return (row['id'],row['episode'])
done={ident(r) for r in load('initial-258')}
for s in sys.argv[3:]:done.update(ident(r) for r in load(s))
guide={key:len(eps) for key,title,eps in load('guides')}
choices=collections.defaultdict(list)
for r in load(sys.argv[2]):
    if ident(r) not in done:choices[ident(r)].append(r)
items=[min(opts,key=lambda r:(not r['file'].lower().endswith('mkv'),r['size'])) for opts in choices.values()]
# Start with short series and interleave longer shows.
for r in sorted(items,key=lambda r:(guide[r['id']]>24,r['episode'],guide[r['id']],r['title'])):
    print(json.dumps(r))
