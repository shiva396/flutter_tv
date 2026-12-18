import unittest
from report import COLUMNS, read_csv, read_trials, read_active


def fixture():
    yield "RUN ours"
    yield "ThisTime: 1000"
    yield "TotalTime: 30000"
    yield "TOTAL: 1024 TOTAL SWAP PSS: 0"
    yield "CPU 100 5 5000000000 500 4000000000"
    for i in range(8):
        yield f"KEY {5000000000 + i * 500000000}"
    yield "FRAME 4900000000 5010000000"  # queued before the first key
    for i in range(8):
        start = 5000000000 + i * 500000000
        yield f"FRAME {start+20000000} {start+50000000}"
    yield "TOTAL: 2048 TOTAL SWAP PSS: 18"
    yield "TotalTime: 400"
    yield "WARM"
    yield "END"


class TestReader(unittest.TestCase):
    def test_activity_time_and_frame_matching(self):
        trial, = read_trials(fixture())
        self.assertEqual(trial[:10], ['ours', 1000, 400, 1024, 2048, 0, 18, 1, 125, 1])
        self.assertEqual(trial[10:18], [50] * 8)
        self.assertEqual(trial[18], 30000)

    def test_no_frame_or_process_restart(self):
        lines = [s for s in fixture() if not s.startswith('FRAME') and s != 'WARM']
        trial, = read_trials(lines)
        self.assertIsNone(trial[2])
        self.assertEqual(trial[10:18], [None] * 8)

    def test_short_idle_and_three_column_surface_history(self):
        lines = [line + ' 0' if line.startswith('FRAME') else
                 line.replace(' 5000000000 500 ', ' 500000000 500 ')
                 for line in fixture()]
        trial, = read_trials(lines)
        self.assertIsNone(trial[9])
        self.assertEqual(trial[10:18], [50] * 8)

    def test_partial_ring(self):
        lines = [s for s in fixture() if not s.startswith('FRAME')]
        lines[-1:-1] = [f'FRAME {t} {t+1000}' for t in range(5250000000, 8425000000, 25000000)]
        trial, = read_trials(lines)
        self.assertIsNone(trial[10])
        self.assertIsNotNone(trial[11])

    def test_csv_preserves_missing_observations(self):
        header = ','.join(COLUMNS)
        trial, = read_csv([header, 'ours,1100' + ',' * (len(COLUMNS)-2)])
        self.assertEqual(trial[:3], ['ours', 1100, None])
        with self.assertRaises(ValueError):
            list(read_csv([header, 'ours,1100']))

    def test_active_pass(self):
        lines = ['PASS 1'] + [s for s in fixture() if s.startswith(('FRAME', 'KEY'))]
        with self.assertRaises(ValueError):
            list(read_active(lines))
        lines.append('TOTAL: 31000 TOTAL SWAP PSS: 104')
        result, = read_active(lines)
        self.assertEqual(result, [1, 31000, 104] + [50] * 8)

    def test_incomplete(self):
        with self.assertRaises(ValueError):
            list(read_trials(['RUN fl', 'ABORT focus changed']))
        with self.assertRaises(ValueError):
            list(read_trials(['RUN ours']))


if __name__ == '__main__':
    unittest.main()
