"""Summarize diagnostic PageMap logs without exporting file names or addresses."""
import argparse
import csv
import struct
import sys
import zipfile
from collections import Counter, defaultdict


def native_ranges(path):
    with zipfile.ZipFile(path) as archive, open(path, 'rb') as stream:
        for entry in archive.infolist():
            if not entry.filename.endswith('.so') or entry.compress_type != zipfile.ZIP_STORED:
                continue
            stream.seek(entry.header_offset + 26)
            name, extra = struct.unpack('<HH', stream.read(4))
            start = entry.header_offset + 30 + name + extra
            yield start, start + entry.file_size, entry.filename.split('/')[-1]


def group(name, offset, libraries):
    if name == 'launcher.apk':
        return next((lib for start, end, lib in libraries if start <= offset < end), 'launcher other')
    if name.startswith('Roboto') and name.endswith('.ttf'):
        return 'Roboto'
    if name.startswith('Noto') and 'CJK' in name:
        return 'Noto CJK'
    if name == 'libart.so':
        return name
    if name.endswith(('.ttf', '.ttc', '.otf')):
        return 'other fonts'
    if name.endswith(('.oat', '.dex', '.vdex', '.art', '.odex', '.jar')):
        return 'Android runtime files'
    if name.endswith('.so'):
        return 'system libraries'
    if name == 'framework-res.apk':
        return name
    if name.endswith('.apk') or name == 'installed':
        return 'other packages'
    return 'anonymous' if name == 'anon' else 'other'


def summarize(lines, libraries, first_only=False):
    chunks = defaultdict(list)
    for line in lines:
        tag, _, data = line.rstrip('\n').partition(' ')
        if tag in ('0', '800', '3000'):
            chunks[tag].append(data)
    for tag in (('0',) if first_only else ('0', '800', '3000')):
        data = ''.join(chunks[tag])
        if not data.endswith('|'):
            raise ValueError('Missing or incomplete snapshot ' + tag)
        sums = defaultdict(Counter)
        for row in data[:-1].split('|'):
            name, offset, pss, clean, dirty = row.split(',')
            values = sums[group(name, int(offset, 16), libraries)]
            values.update(pss=int(pss), clean=int(clean), dirty=int(dirty))
        for label, values in sorted(sums.items()):
            yield tag, label, values['pss'], values['clean'], values['dirty']


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--first-only', action='store_true')
    parser.add_argument('apk')
    parser.add_argument('logs', nargs='+')
    args = parser.parse_args()
    libs = list(native_ranges(args.apk))
    out = csv.writer(sys.stdout, lineterminator='\n')
    out.writerow(['trial', 'delay_since_previous_ms', 'category', 'pss_kib', 'clean_kib', 'dirty_kib'])
    for trial, path in enumerate(args.logs, 1):
        with open(path) as log:
            for row in summarize(log, libs, args.first_only):
                out.writerow([trial, *row])
