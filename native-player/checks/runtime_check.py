"""Optional independent runtime check to reject short clips and compilation mismatches."""
import json,re,sys,time,concurrent.futures as pool
from sample import read

def check(job):
    k,t=job
    try:
        if not re.fullmatch('tt[0-9]+',k) or t not in ('movie','series'):return
        meta=json.loads(read('https://v3-cinemeta.strem.io/meta/'+t+'/'+k+'.json',8000000))['meta']
        m=re.fullmatch(r'(\d+) min',meta.get('runtime',''))
        if m:return [k,int(m[1])]
    except Exception:pass
    finally:time.sleep(0.6)

with pool.ThreadPoolExecutor(2) as ex:
    for r in ex.map(check,map(json.loads,sys.stdin)):
        if r:print(json.dumps(r),flush=True)
