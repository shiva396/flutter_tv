import tempfile
import unittest
import zipfile
from pathlib import Path

from pages import group, native_ranges, summarize


class PageMapTest(unittest.TestCase):
    def test_native_range_uses_data_offset(self):
        with tempfile.TemporaryDirectory() as folder:
            path = Path(folder) / 'sample.apk'
            with zipfile.ZipFile(path, 'w') as z:
                z.writestr('lib/armeabi-v7a/libflutter.so', b'engine test')
                z.writestr('lib/armeabi-v7a/libapp.so', b'app test')
            ranges = list(native_ranges(path))
            start = path.read_bytes().index(b'engine test')
            self.assertEqual(group('launcher.apk', start, ranges), 'libflutter.so')
            self.assertEqual(group('launcher.apk', start + 11, ranges), 'launcher other')
            self.assertEqual(group('launcher.apk', ranges[1][0], ranges), 'libapp.so')

    def test_chunks_are_reassembled_before_grouping(self):
        lines = ['0 Roboto-Regular.ttf,0,12,4,0|NotoSansCJK-\n',
                 '0 Regular.ttc,0,20,20,0|Roboto-Bold.ttf,0,4,4,0|\n']
        self.assertEqual(list(summarize(lines, [], True)), [
            ('0', 'Noto CJK', 20, 20, 0), ('0', 'Roboto', 16, 8, 0)])
        with self.assertRaises(ValueError):
            list(summarize(lines, []))
        with self.assertRaises(ValueError):
            list(summarize(lines[:1], [], True))

    def test_no_installed_package_names_in_summary(self):
        self.assertEqual(group('vendor-name.apk', 0, []), 'other packages')
        self.assertEqual(group('system@framework@boot.art', 0, []), 'Android runtime files')
        self.assertEqual(group('libart.so', 0, []), 'libart.so')
