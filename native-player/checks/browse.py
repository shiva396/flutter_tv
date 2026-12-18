"""Prepare a small offline browsing supplement for checked files."""
import concurrent.futures as pool
import json
import re
import sys
import time
import urllib.request as http


def fetch(job):
    key, kind = job
    if not re.fullmatch(r'tt[0-9]+', key):
        return
    for attempt in range(2):
        try:
            with http.urlopen(f'https://v3-cinemeta.strem.io/meta/{kind}/{key}.json', timeout=12) as response:
                item = json.loads(response.read(8000000))['meta']
            if item['id'] != key:
                return
            return dict(id=key, name=item['name'], genres=item.get('genres', []),
                        year=str(item.get('releaseInfo',''))[:4], rating=item.get('imdbRating',''),
                        overview=(item.get('description') or '')[:320])
        except Exception:
            time.sleep(1)


if __name__ == '__main__':
    titles = {}
    for row in map(json.loads,sys.stdin):
        titles[row['id']] = ('series' if row['episode'] else 'movie', row['at'])
    jobs = [(key,kind) for key,(kind,_) in sorted(titles.items(),key=lambda pair:-pair[1][1])]
    with pool.ThreadPoolExecutor(3) as workers:
        for item in workers.map(fetch,jobs):
            if item:
                print(json.dumps(item,ensure_ascii=False),flush=True)
