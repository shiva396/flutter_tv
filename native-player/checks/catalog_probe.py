import time,os,json,urllib.request as u,urllib.parse as p, concurrent.futures as pool,subprocess,re
def get(url):
 for attempt in range(2):
  try:
   with u.urlopen(url,timeout=14) as r: return json.load(r)
  except (OSError,TimeoutError) as e:
   if attempt or getattr(e,"code",500)<500:raise
   time.sleep(1)
def check(case):
 title,kind=case
 key=p.quote(title)
 try:
  results=get('https://v3-cinemeta.strem.io/catalog/'+kind+'/top/search='+key+'.json')['metas']
  meta=[x['name'] for x in results[:1]]
 except Exception as e:meta=[type(e).__name__]
 try:
  terms='mediatype:movies AND title:("'+title+'") AND (format:"Matroska" OR format:"h.264" OR format:MPEG4) AND item_size:[150000000 TO 60000000000]'
  data=get('https://archive.org/advancedsearch.php?'+p.urlencode({'q':terms,'fl[]':'identifier,title,year','sort[]':'downloads desc','rows':24,'output':'json'}))['response']['docs']
  def score(row):
   s=re.sub('[^a-z0-9]+',' ',row['title'].lower()).strip()
   return (any(x in s for x in ['featurette','trailer','review','reaction','making of','behind the scenes']),not s.startswith(title.lower()),'1080p' not in s,len(s))
  ranked=sorted(data,key=score)
  for row in ranked[:3]:
   identifier=row['identifier']
   if not re.fullmatch(r'[a-zA-Z0-9_.-]{1,160}',identifier) or '..' in identifier:continue
   doc=get('https://archive.org/metadata/'+identifier)
   if str(doc.get('metadata',{}).get('access-restricted-item')).lower()=='true': continue
   files=[f for f in doc.get('files',[]) if not f.get('private') and f['name'].lower().endswith(('.mp4','.mkv')) and '/' not in f['name'] and int(f.get('height',0))<=1080 and int(f.get('width',0))<=1920 and float(f.get('length',0))>(600 if kind=='series' else 3600)]
   if not files:continue
   file=max(files,key=lambda f:int(f.get("height",0)))
   url='https://archive.org/download/'+identifier+'/'+p.quote(file['name'])
   token=os.urandom(5).hex()
   run=subprocess.run(['java','-Xmx48m','-cp','/tmp','dev.shiva.player.DecodeCheck',url,str(file['size']),token],capture_output=True,timeout=40)
   def frame(kind):
    path=kind+token
    return os.path.exists(path) and any(line.startswith("0,") for line in open(path))
   print(title,meta,row['title'][:45],file.get('height'),int(float(file['length'])/60),'video',frame("v"),'audio',frame("a"),run.returncode,flush=True)
   return
  print(title,meta,len(data),'no long candidate in first three',flush=True)
 except Exception as e:print(title,meta,type(e).__name__,getattr(e,'code',''),flush=True)
with pool.ThreadPoolExecutor(2) as ex:list(ex.map(check,[(s,'movie') for s in os.getenv('FILMS','Bethlehem Kudumba Unit|Home Alone|Jailer|Dhurandhar|Vikram|Interstellar|His Girl Friday|The General|Oppenheimer|The Elephant Whisperers').split('|')]+[(s,'series') for s in os.getenv('SHOWS','Panchayat|The Family Man|Stranger Things|Dear Tenant').split('|') if s]))
