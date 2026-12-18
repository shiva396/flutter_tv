"""Bounded public Archive sample check. Run only in the checks container."""
import csv, re, json, subprocess, sys, time, concurrent.futures as pool
import urllib.request as http
from urllib.parse import quote

def read(url, limit, partial=False):
    headers={'Range':f'bytes=0-{limit-1}'} if partial else {}
    with http.urlopen(http.Request(url,headers=headers),timeout=10) as response:
        if not response.url.startswith('https://') or response.status != (206 if partial else 200):
            raise ValueError('Unavailable')
        return response.read(limit)

def decode(data,path=None):
    cmd=['ffmpeg','-nostdin','-hide_banner','-cpucount','1','-protocol_whitelist']
    cmd+=['file','-f','mov','-enable_drefs','0','-i',path] if path else ['pipe','-i','pipe:0']
    cmd+=['-map','0:v:0','-map','0:a:0','-t','2','-f','framemd5','-']
    run=subprocess.run(cmd,input=data,capture_output=True,timeout=8)
    headers=run.stderr.decode(errors='replace').split('Stream mapping:')[0]
    if not all(re.search(rb'(?m)^%d,'%i,run.stdout) for i in (0,1)):return
    video=re.search(r'Video: (h264|hevc)\b.*? ([1-9]\d{1,3})x([1-9]\d{1,3})\b',headers)
    if not video or int(video[2])>1920 or int(video[3])>1080:return
    def tracks(kind):
        return list(dict.fromkeys(tag or 'und' for tag in re.findall(
            r'Stream #0:\d+(?:\[.*?\])?(?:\(([a-zA-Z-]{2,12})\))?: '+kind,headers)))
    if not tracks('Audio'):return
    return dict(resolution=video[2]+'x'+video[3],codec=video[1],audio=tracks('Audio'),subs=tracks('Subtitle'))

def mp4_sample(url, data, size):
    # Progressive MP4 often places its sample tables after the last frame.
    import tempfile
    if not (data[4:8]==b'ftyp' and len(data)<size<=60000000000):return
    start=data[:128].find(b'moov')
    if start>=4:
        end=start-4+int.from_bytes(data[start-4:start],'big')
        if end+524288 > len(data) and 0<end<=4194304:
            return decode(read(url,min(size,end+786432),True))
        return
    with tempfile.NamedTemporaryFile() as f:
        f.write(data)
        if b'moov' not in data[:128]:
            offset=max(len(data),size-3145728)
            req=http.Request(url,headers={'Range':f'bytes={offset}-{size-1}'})
            with http.urlopen(req,timeout=18) as response:
                if response.status!=206 or response.headers.get('Content-Range')!=f'bytes {offset}-{size-1}/{size}':return
                tail=response.read(size-offset)
                if b'moov' not in tail:return
            f.seek(offset)
            f.write(tail)
        f.flush()
        return decode(None,f.name)

def probe(job):
    row,ids=job
    series=row['Type']=='Series'
    status='No matching file'
    for key in ids[:2]:
        if not re.fullmatch('[a-zA-Z0-9_.-]{1,160}',key) or '..' in key:continue
        try:
            doc=json.loads(read('https://archive.org/metadata/'+key,524288))
            if str(doc['metadata'].get('access-restricted-item')).lower()=='true':continue
            files=[]
            for f in doc['files']:
                name=f['name']
                if f.get('private') or not name.lower().endswith(('.mp4','.mkv')):continue
                if any(x in ('','.','..') for x in name.split('/')) or '\\' in name:continue
                if int(f.get('height') or 0)>1080 or int(f.get('width') or 0)>1920:continue
                if float(f.get('length') or 0)<(600 if series else 3600):continue
                base=name.split('/')[-1].lower()
                tag=re.search(r'(?<![a-z0-9])[st]0*(\d+)[ ._-]*e0*(\d+)(?!\d)',base)
                if series and (not tag or tag.groups()!=('1','1')):continue
                if not series and tag:continue
                normal=lambda s:re.sub(r'[\W_]+',' ',s.lower()).strip()
                if not (' '+normal(row['Title'])+' ') in (' '+normal(base)+' '):continue
                if not series and row['Year'][:4] not in normal(base).split():continue
                files.append(f)
            if not files:continue
            f=max(files,key=lambda x:(x['name'].lower().endswith('mkv'),int(x.get('height') or 0)))
            url='https://archive.org/download/'+key+'/'+quote(f['name'])
            data=read(url,786432,True)
            info=decode(data) or mp4_sample(url,data,int(f['size']))
            if info:
                return dict(id=row['IMDb ID'],key=key,file=f['name'],seconds=int(float(f['length'])),
                            at=int(time.time()),episode='S01E01' if series else '',**info)
            status='Sample inconclusive'
        except Exception as e:status=type(e).__name__
    return dict(id=row['IMDb ID'],error=status)

if __name__=='__main__':
    rows={r['IMDb ID']:r for r in csv.DictReader(open('/titles.csv',encoding='utf-8-sig'))}
    jobs=[(rows[k],ids) for k,ids,_ in map(json.loads,sys.stdin) if ids and k in rows]
    with pool.ThreadPoolExecutor(3) as ex:
        for f in pool.as_completed([ex.submit(probe,j) for j in jobs]):
            print(json.dumps(f.result()),flush=True)
