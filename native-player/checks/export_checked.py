"""Join audit results to the original index. Only export unambiguous samples to the TV."""
import collections
import csv
import json
import re
import sys
import time
from pathlib import Path

def load(files):
    for path in files:
        if path.exists():
            with path.open() as stream:
                for line in stream:
                    if line.endswith('\n'):
                        yield json.loads(line)

def plausible(sample,minutes):
    seconds=sample.get("seconds",0)
    if sample['episode']:
        # Episodic guides provide typical runtimes. Allow double-length premieres.
        return seconds >= 480 and (not minutes or 0.45*minutes*60 <= seconds <= 2.5*minutes*60)
    return seconds >= 3600 and (not minutes or 0.86*minutes*60 <= seconds <= 1.30*minutes*60)


def publish(folder):
    runtimes=dict(load([folder/'runtimes.jsonl']))
    with (folder/'Binge-Watch.csv').open(encoding='utf-8-sig') as source:
        rows=list(csv.DictReader(source))
    candidates={}
    for key,items,error in load([folder/'candidates.jsonl',folder/'series-candidates.jsonl',folder/'remaining.jsonl']):
        if items is not None:
            candidates[key]=items
    classics=dict(load([folder/'classic-results.jsonl']))
    probes={}
    for sample in load([folder/(s+'.jsonl') for s in ('samples','more','extra','priority-results','priority-final','movie-tests')]):
        key=sample['id']
        if key not in probes or 'error' not in sample:
            probes[key]=sample
    # Carry forward only the exact checked editions in the seven-day window.
    for previous in load([folder/'initial-258.jsonl']):
        if previous['episode'] in ('','S01E01') and time.time()-previous['at']<=604800:
            key=previous['id']
            if key not in probes or 'error' in probes[key] or probes[key]['at']<previous['at']:
                probes[key]=previous
                candidates[key]=[previous['key']]
    versions=collections.defaultdict(list)
    for row in rows:
        versions[row['Title'].casefold(),row['Type']].append(row['Year'][:4])

    def ambiguous(row,sample):
        years=versions[row['Title'].casefold(),row['Type']]
        year=row['Year'][:4]
        if len(years)==1:
            return False
        if not year.isdigit() or years.count(year)!=1:
            return True
        # Films have a release-year constraint in the filename. For remade
        # series also require a unique year hint in the source or file.
        hints=set(re.findall(r'(?<!\d)(?:19|20)\d{2}(?!\d)',sample['key']+' '+sample['file']))
        return hints.intersection(years)!={year}

    status=collections.Counter()
    checked=[]
    result=[]
    for row in rows:
        key=row['IMDb ID']
        s=probes.get(key)
        if not key:
            if 'YouTube' in row['Evidence']:stage='Publisher player'
            elif row['Title'] not in classics:stage='Built-in • untested'
            else:
                s=classics[row['Title']]
                stage='Built-in sample decoded' if s else 'Inconclusive'
        elif key not in candidates:stage='Lookup incomplete'
        elif not candidates[key]:stage='No candidate in batch'
        elif not s:stage='Awaiting file check'
        elif 'error' in s or min(map(int,s['resolution'].split('x')))<16:stage='Inconclusive'
        elif not plausible(s,runtimes.get(key)):stage='Runtime mismatch'
        elif ambiguous(row,s):
            stage='Ambiguous match'
        elif time.time()-s['at']>604800:stage='Expired'
        else:
            stage='Sample decoded'
            label=row['Title']+' '+(s['episode'] or row['Year'][:4])
            checked.append(dict(s,title=label.strip()))
        status[stage]+=1
        if stage not in ('Sample decoded','Built-in sample decoded'):s={}
        result.append([row['Title'],row['Type'],row['Year'],stage,s.get('episode',''),s.get('resolution',''),
                       ', '.join(s.get('audio',[])),', '.join(s.get('subs',[])),s.get('codec',''),key])
    result.sort(key=lambda r:(r[3]!='Sample decoded',r[0].lower()))
    # Optional additional episode probes are never promoted to whole-series checks.
    episodes={(r['id'],r['episode']) for r in checked if r['episode']}
    titles={r['IMDb ID']:r for r in rows if r['Type']=='Series'}
    for s in load([folder/'initial-258.jsonl',folder/'episodes.jsonl',folder/'late.jsonl',folder/'second.jsonl',folder/'pack-tests.jsonl',folder/'other-tests.jsonl',folder/'gap-tests.jsonl',folder/'retry-tests.jsonl']):
        if 'error' in s or not s.get('episode'):continue
        if not plausible(s,runtimes.get(s['id'])):continue
        pair=(s['id'],s['episode'])
        if pair in episodes or s['id'] not in titles or not s.get('audio') or time.time()-s['at']>604800:
            continue
        row=titles[s['id']]
        episodes.add(pair)
        checked.append(dict(s,title=row['Title']+' '+s['episode']))
        result.append([row['Title'],'Episode',row['Year'],'Sample decoded',s['episode'],s['resolution'],
                       ', '.join(s['audio']),', '.join(s['subs']),s['codec'],s['id']])
    def order(r):
        tag=r['episode']
        return (r['title'].removesuffix(tag).strip().casefold(),int(tag[1:tag.index('E')]) if tag else 0,int(tag.split('E')[1]) if tag else 0)
    checked.sort(key=order)
    columns=['Title','Type','Year','Check','Episode','Resolution','Audio','Subtitles','Video','IMDb ID']
    def write(name,value):
        temp=folder/(name+'.part')
        temp.write_text(value)
        temp.replace(folder/name)
    write('checked.jsonl',''.join(json.dumps(r)+'\n' for r in checked))
    with (folder/'Playback.csv.part').open('w',encoding='utf-8-sig') as f:
        writer=csv.writer(f)
        writer.writerow(columns)
        writer.writerows(result)
    (folder/'Playback.csv.part').replace(folder/'Playback.csv')
    page=Path(__file__).with_name('playback.html').read_text()
    write('Playback.html',page.replace('ROWS_JSON',json.dumps(result).replace('<','\\u003c')))
    print(dict(status),flush=True)

if __name__=='__main__':
    publish(Path(sys.argv[1]))
