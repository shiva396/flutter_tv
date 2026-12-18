import unittest

from latch import split, trials


class ReleaseStages(unittest.TestCase):
    def setUp(self):
        self.keys = [500_000_000 * i for i in range(1, 9)]
        self.frames = [(k + 12_000_000, k + 52_000_000, k + 18_000_000) for k in self.keys]

    def test_ring_order_and_queued_frame(self):
        frames = [(490_000_000, 506_000_000, 501_000_000), *reversed(self.frames)]
        rows = list(split(self.keys, frames))
        self.assertEqual(len(rows), 8)
        self.assertEqual(rows[0], (1, 'ok', 12, 6, 34, 52))

    def test_flags_uncertain_matches_in_place(self):
        frames = [self.frames[0], self.frames[0], (1_500_000_001, 2**63 - 1, 0)]
        rows = list(split(self.keys, frames))
        self.assertEqual([r[1] for r in rows[:3]], ['ambiguous', 'missing', 'invalid'])
        self.assertTrue(all(r[-1] is None for r in rows))

    def test_refuses_incomplete_or_wrapped_data(self):
        with self.assertRaises(ValueError):
            list(trials(['RUN ours', 'KEY 500']))
        with self.assertRaises(ValueError):
            list(split(self.keys, self.frames * 16))
        with self.assertRaises(ValueError):
            list(split([0] * 8, self.frames))
