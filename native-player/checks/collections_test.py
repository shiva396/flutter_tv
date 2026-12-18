"""Validate bundled discovery metadata independently of any personal index."""
import json
from pathlib import Path
import re

groups = json.loads(Path('/src/main/res/raw/collections.json').read_text())
names = set()
ids = set()
assert groups
for group in groups:
    name = group['group'].strip()
    assert name and name not in names and group['titles']
    names.add(name)
    for film in group['titles']:
        assert set(film) == {'name', 'id', 'year', 'duration', 'genres'}, film
        assert film['name'].strip()
        assert re.fullmatch(r'tt[0-9]{5,12}', film['id'])
        assert film['id'] not in ids, film
        ids.add(film['id'])
        assert re.fullmatch(r'[0-9]{4}', film['year'])
        assert re.fullmatch(r'[1-9][0-9]{0,3} min', film['duration'])
        assert 1 <= len(film['genres']) <= 3 and all(film['genres'])
print(f'PASS: {len(ids)} distinct films in {len(names)} collections')
