"""Index exact episodes for series with a previously decoded pilot."""
import concurrent.futures as pool, json, re, sys, time
from sample import read, decode, mp4_sample
from lookup import norm
from urllib.parse import quote, urlencode

def tags(name):
    m=re.search(r'(?i)(?<![a-z0-9])(?:s(?:eason)?|t)[ ._-]*(\d{1,3})[ ._-]*e(?:pisode|p)?[ ._-]*(\d{1,4})(?!\d)',name.split('/')[-1])
    return 'S%02dE%02d'%(int(m[1]),int(m[2])) if m else ''

def scan(job):
    key,title,episodes,archive=job
    if not re.fullmatch('[A-Za-z0-9_.-]{1,160}',archive) or '..' in archive:return []
    try:
        data=json.loads(read('https://archive.org/metadata/'+archive,524288))
        if str(data['metadata'].get('access-restricted-item')).lower()=='true':return []
        matches=[]
        for f in data['files']:
            name=f['name']
            if f.get('private') or not name.lower().endswith(('.mp4','.mkv')):continue
            if any(x in ('','.','..') for x in name.split('/')) or '\\' in name:continue
            if int(f.get('width') or 0)>1920 or int(f.get('height') or 0)>1080:continue
            tag=tags(name)
            if tag not in episodes:continue
            if ' '+norm(title)+' ' not in ' '+norm(name)+' ':continue
            if re.search(r'\b(trailer|teaser|extras|sample|reaction|recap)\b',norm(name)):continue
            seconds=int(float(f.get('length') or 0))
            if seconds<300:continue
            matches.append(dict(id=key,title=title+' '+tag,episode=tag,key=archive,file=name,
                                  seconds=seconds,size=int(f['size'])))
        return matches
    except Exception as e:
        print(key,type(e).__name__,file=sys.stderr,flush=True)
        return []

def listings(job):
    key,title,episodes=job
    if key in ('tt5753856','tt9319668'):return []
    name=norm(title)
    terms='mediatype:movies AND title:("'+name+'") AND (format:"Matroska" OR format:"h.264" OR format:MPEG4) AND item_size:[75000000 TO 60000000000]'
    url='https://archive.org/advancedsearch.php?'+urlencode({'q':terms,'rows':300,'fl[]':'identifier,title','sort[]':'downloads desc','output':'json'})
    try:
        docs=json.loads(read(url,512000))['response']['docs']
        hits=[]
        for doc in docs:
            text=norm(str(doc.get('title','')))
            if not text.startswith(name+' '):continue
            suffix=text[len(name)+1:]
            if not re.match(r'^(?:(?:19|20)\d\d )?(?:s(?:eason)? *\d|complete series)',suffix):continue
            if re.search(r'\b(dvd iso|extras|review|trailer|recap)\b',suffix):continue
            if key=='tt11737520' and '2023' not in text:continue
            if key=='tt0056751' and '1963' not in text:continue
            hits.append((key,title,episodes,doc['identifier']))
        return hits
    except Exception as e:
        print(key,type(e).__name__,file=sys.stderr,flush=True)
        return []

def probe(row):
    url='https://archive.org/download/'+row['key']+'/'+quote(row['file'])
    try:
        data=read(url,2621440 if 'retry' in sys.argv else 786432,True)
        result=decode(data) or mp4_sample(url,data,row['size'])
        if result:return dict(row,at=int(time.time()),**result)
    except Exception: pass
    return dict(id=row['id'],episode=row['episode'],error='inconclusive')

def main():
    guide={key:(name,eps) for key,name,eps in map(json.loads,open('/guides'))}
    known=[x for x in map(json.loads,open('/initial')) if x['episode']]
    sources={(x['id'],x['key']) for x in known}
    if 'probe' in sys.argv:
        rows=list(map(json.loads,sys.stdin))
        with pool.ThreadPoolExecutor(3) as ex:
            for job in pool.as_completed([ex.submit(probe,r) for r in rows]):
                print(json.dumps(job.result()),flush=True)
        return
    with pool.ThreadPoolExecutor(3) as ex:
        if 'more' in sys.argv:
            jobs=[(k,t,e) for k,(t,e) in guide.items()]
            sources={(k,a) for group in ex.map(listings,jobs) for k,t,e,a in group}-sources
        work=[(k,*guide[k],a) for k,a in sorted(sources) if k in guide and k not in ('tt5753856','tt9319668')]
        for result in ex.map(scan,work):
            for row in result:print(json.dumps(row),flush=True)

if __name__=='__main__':main()
