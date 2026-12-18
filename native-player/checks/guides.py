import json, concurrent.futures as pool, datetime, time
from sample import read

def guide(key):
    for attempt in range(3):
        try:
            if key=='tt6468322':
                # TVmaze's original broadcast order for La Casa de Papel.
                shows=json.loads(read('https://api.tvmaze.com/shows/27436/episodes',1024000))
                return [key,'Money Heist',{f"S{x['season']:02}E{x['number']:02}":x['name']
                    for x in shows if x.get('number') and x.get('airdate','')<=datetime.date.today().isoformat()}]
            meta=json.loads(read('https://v3-cinemeta.strem.io/meta/series/'+key+'.json',8000000))['meta']
            episodes={}
            for entry in meta['videos']:
                season=entry.get('season') or 0
                ep=entry.get('episode') or entry.get('number') or 0
                air=(entry.get('released') or '')[:10]
                if season>0 and ep>0 and (not air or air<=datetime.date.today().isoformat()):
                    episodes[f'S{season:02}E{ep:02}']=entry.get('name','')
            if not episodes:raise ValueError('empty')
            return [key,meta['name'],episodes]
        except Exception as e:
            if attempt==2:return [key,str(e),{}]
            time.sleep(1)
if __name__=='__main__':
    keys={r['id'] for r in map(json.loads,open('/initial')) if r['episode']}
    with pool.ThreadPoolExecutor(3) as ex:
        for row in ex.map(guide,sorted(keys)):print(json.dumps(row),flush=True)
