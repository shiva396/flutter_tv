import json,csv,concurrent.futures as pool,re
from urllib.parse import urlencode
from lookup import norm
from sample import read

def batch(rows):
    phrases={'"'+norm(r['Title'])+'"' for r in rows if len(norm(r['Title']))>1}
    q='mediatype:movies AND title:('+' OR '.join(sorted(phrases))+') AND year:'+rows[0]['Year'][:4]+' AND (format:"Matroska" OR format:"h.264" OR format:MPEG4) AND item_size:[150000000 TO 60000000000]'
    try:
        url='https://archive.org/advancedsearch.php?'+urlencode({'q':q,'rows':500,'fl[]':'identifier,title','sort[]':'downloads desc','output':'json'})
        docs=json.loads(read(url,1024000))['response']['docs']
    except Exception as e:
        print(type(e).__name__,file=__import__('sys').stderr)
        docs=[]
    for r in rows:
        title=norm(r['Title'])
        matches=[]
        for item in docs:
            name=norm(str(item.get('title','')))
            if title and (name+' ').startswith(title+' ') and not re.search(r'\b(trailers?|extras|commentary|review|teaser|clips?|gameplay|reaction|soundtrack|interview|making of|behind the scenes|featurettes?)\b',name):
                matches.append(item['identifier'])
        k=r['IMDb ID']
        old=prior.get(k) or []
        choices=list(dict.fromkeys(old[2:3]+matches+old))
        print(json.dumps([k,choices,'']),flush=True)

if __name__=='__main__':
    initial={r['id'] for r in map(json.loads,open('/initial'))}
    prior={k:v for k,v,_ in map(json.loads,open('/prior'))}
    groups={}
    for r in csv.DictReader(open('/titles.csv',encoding='utf-8-sig')):
        if r['Type']=='Movie' and r['IMDb ID'] and r['IMDb ID'] not in initial and re.fullmatch('[12][0-9]{3}',r['Year'][:4]):
            groups.setdefault(r['Year'][:4],[]).append(r)
    jobs=[group[i:i+20] for group in groups.values() for i in range(0,len(group),20)]
    with pool.ThreadPoolExecutor(2) as ex:list(ex.map(batch,jobs))
