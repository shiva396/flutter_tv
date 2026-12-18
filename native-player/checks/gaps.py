"""Find second candidates for holes. Use exact season prefixes to narrow crowded result pages."""
from expand import scan, pool, norm, json, re, read, urlencode, sys
from collections import defaultdict
coverage=defaultdict(set)
visited=set()
for path in ('/initial','/packs','/otherfiles'):
    for r in map(json.loads,open(path)):
        coverage[r['id']].add(r['episode'])
        visited.add((r['id'],r['key']))
guides={k:(name,set(episodes)-coverage[k]) for k,name,episodes in map(json.loads,open('/guides'))}

def search(job):
    key,name,season=job
    title=norm(name)
    phrases=['"'+title+' '+suffix+'"' for n in season for suffix in
             (f's{n:02}',f's {n:02}',f'season {n}',f'season {n:02}',f's{n:02}e01')]
    q='mediatype:movies AND title:('+' OR '.join(phrases)+') AND (format:"Matroska" OR format:"h.264" OR format:MPEG4)'
    try:
        url='https://archive.org/advancedsearch.php?'+urlencode({'q':q,'rows':250,'fl[]':'identifier,title','sort[]':'downloads desc','output':'json'})
        docs=json.loads(read(url,512000))['response']['docs']
        out=[]
        for doc in docs:
            label=norm(str(doc.get('title','')))
            if not label.startswith(title+' ') or not re.match(r'^(?:season|s) *\d',label[len(title)+1:]):continue
            if re.search(r'\b(trailer|reaction|clips?|extras|recap|review|interview|explained)\b',label):continue
            if key=='tt0056751' and '1963' not in label:continue
            pair=(key,doc['identifier'])
            if pair not in visited:out.append(pair)
        return out
    except Exception as e:
        print(name,type(e).__name__,file=sys.stderr)
        return []

jobs=[]
for key,(name,gaps) in guides.items():
    seasons=sorted({int(t[1:t.index('E')]) for t in gaps})
    for i in range(0,len(seasons),4):jobs.append((key,name,seasons[i:i+4]))
with pool.ThreadPoolExecutor(2) as ex:
    hits=set()
    for group in ex.map(search,jobs):hits.update(group)
    jobs=[(k,*guides[k],a) for k,a in sorted(hits)]
    print('additional listings',len(jobs),file=sys.stderr,flush=True)
    for result in ex.map(scan,jobs):
        for row in result:print(json.dumps(row),flush=True)
