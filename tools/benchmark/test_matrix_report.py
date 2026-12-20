import unittest
from matrix_report import trials


def sample_log(mode='A'):
    yield 'RUN ' + mode
    yield 'ThisTime: 765'
    for phase in ('early', 'settled', 'after', 'background'):
        yield 'SAMPLE ' + phase
        yield '    .ttf mmap 300 0 100 1'
        yield '   TOTAL 1000 500 200 10 200 300 400'
        yield '    Java Heap: 128'
        yield '    Native Heap: 256'
        yield '   TOTAL: 1000 TOTAL SWAP PSS: 10'
    yield 'RETURN'
    yield 'TotalTime: 333'
    yield 'WARM'
    yield 'END'


class MatrixTest(unittest.TestCase):
    def test_breakdown(self):
        row, = trials(sample_log())
        self.assertEqual(row['after_ttf'], 300)
        self.assertEqual(row['settled_dirty'], 500)
        self.assertEqual(row['early_clean'], 200)
        self.assertEqual(row['after_native_heap'], 256)
        self.assertEqual(row['background_swap_kib'], 10)
        self.assertEqual(row['return_ms'], 333)
        self.assertNotIn('key1_ms', row)

    def test_timing(self):
        lines = list(sample_log('F'))
        lines[2:2] = ['CPU 100 0 500000000 25 4000000000'] + [
            f'KEY {n * 1000000000}' for n in range(1, 9)
        ] + ['FRAME 1000200000 1050000000 0']
        row, = trials(lines)
        self.assertEqual(row['key1_ms'], 50)
        self.assertNotIn('key2_ms', row)
        self.assertEqual(row['cpu_pct'], 6.25)

    def test_reject_incomplete(self):
        for log in (list(sample_log())[:-1], sample_log('F')):
            with self.assertRaises(ValueError):
                list(trials(log))
