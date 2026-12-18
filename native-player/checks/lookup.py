import csv,json,re,sys,time,urllib.parse as p,urllib.request as u,concurrent.futures as pool

def norm(s):
    return re.sub(r'[\W_]+',' ',s.lower()).strip()

def patterns(row):
    title=norm(row['Title'])
    year=row['Year'][:4]
    if not title: return []
    result=[title+' '+year] if year.isdigit() else [title]
    if row['Type']=='Series':
        result.extend([title+' s01e01',title+' season 1',title+' s 01 e 01'])
    return result

def lookup(batch):
    phrases={key for row in batch for key in patterns(row)}
    terms='mediatype:movies AND title:('+' OR '.join('"'+x+'"' for x in sorted(phrases))+') AND (format:"Matroska" OR format:"h.264" OR format:MPEG4) AND item_size:[150000000 TO 60000000000]'
    url='https://archive.org/advancedsearch.php?'+p.urlencode(dict(q=terms,rows=500,output='json'),safe='')+'&fl%5B%5D=identifier,title,year&sort%5B%5D=downloads%20desc'
    for attempt in range(2):
        try:
            with u.urlopen(url,timeout=22) as response:
                docs=json.load(response)['response']
            break
        except Exception as exc:
            if attempt:
                return [(row['IMDb ID'],None,str(exc)[:60]) for row in batch]
            time.sleep(2)
    out=[]
    for row in batch:
        matches=[]
        for item in docs['docs']:
            name=norm(str(item.get('title','')))
            if not any((name+' ').startswith(key+' ') for key in patterns(row)):continue
            if re.search(r'\b(interview|extras|review|reaction|teaser|recap|behind the scenes|sample|featurettes?|trailers?|making of|soundtrack|commentary|gameplay)\b',name):continue
            key=item.get('identifier','')
            if re.fullmatch(r'[\w.-]{1,160}',key,re.ASCII) and '..' not in key: matches.append(key)
        out.append((row['IMDb ID'],matches,'limited' if docs['numFound']>500 else ''))
    return out

if __name__=='__main__':
    rows=[r for r in csv.DictReader(open('/titles.csv',encoding='utf-8-sig')) if r['IMDb ID']]
    rows.sort(key=lambda r:not r['Search terms tested'])
    batches=[]
    for kind,size in [('Movie',40),('Series',7)]:
        group=[r for r in rows if r['Type']==kind]
        batches.extend(group[i:i+size] for i in range(0,len(group),size))
    batches.sort(key=lambda b:not b[0]['Search terms tested'])
    with pool.ThreadPoolExecutor(3) as workers:
        for batch in workers.map(lookup,batches):
            for item in batch:print(json.dumps(item),flush=True)
