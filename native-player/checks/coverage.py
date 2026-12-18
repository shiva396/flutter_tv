"""Measure decoded files against episode guides, including shows with no extra matches."""
from collections import defaultdict
from pathlib import Path
import csv,json,sys
from export_checked import load

def report(folder):
    guides=list(load([folder/'guides.jsonl']))
    samples=defaultdict(dict)
    for item in load([folder/'checked.jsonl']):
        if item['episode']:
            samples[item['id']][item['episode']]=item
    if not guides or any(not e for _,_,e in guides):
        raise ValueError('Missing episode guide')
    complete=0
    total=0
    count=0
    seasons=[]
    with (folder/'Episode-checks.csv').open('w',encoding='utf-8-sig') as f:
        w=csv.writer(f)
        w.writerow(['Series','ID','Episode','Name','Check','Resolution','Audio','Subtitles','Guide'])
        for k,name,episodes in sorted(guides,key=lambda x:x[1].casefold()):
            matched=samples[k].keys() & episodes.keys()
            total+=len(episodes)
            count+=len(matched)
            complete+=len(episodes)==len(matched)
            season=defaultdict(list)
            for ep in sorted(episodes,key=lambda x:tuple(map(int,x[1:].split('E')))):
                item=samples[k].get(ep,{})
                season[ep.split('E')[0]].append(ep)
                w.writerow([name,k,ep,episodes[ep],'Sample decoded' if item else 'Unverified',
                    item.get('resolution',''),', '.join(item.get('audio',[])),', '.join(item.get('subs',[])),
                    'https://www.tvmaze.com/shows/27436' if k=='tt6468322' else 'Cinemeta'])
            for number,ids in season.items():
                missing=[ep for ep in ids if ep not in matched]
                seasons.append([name,number,len(ids)-len(missing),len(ids),', '.join(missing)])
    with (folder/'Seasons.csv').open('w',encoding='utf-8-sig') as f:
        w=csv.writer(f)
        w.writerow(['Series','Season','Decoded','Listed','Missing or inconclusive'])
        w.writerows(seasons)
    print('complete',complete,'partial',len(guides)-complete,'episodes',count,'listed',total,'missing',total-count)
    template=Path(__file__).with_name('coverage.html').read_text()
    (folder/'Series.html').write_text(template.replace('SERIES_DATA',json.dumps(seasons).replace('<','\\u003c')))
if __name__=='__main__': report(Path(sys.argv[1]))
