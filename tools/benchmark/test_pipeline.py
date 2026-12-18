import unittest
from pipeline import stages


def trace():
    for i in range(8):
        t = i*500_000_000
        yield f'KEY {t}'
        yield f'INPUT {t+1000000} {t+4000000}'
        yield f'DART {t//1000+3000}'
        yield f'PIPE {t//1000+5000} {t//1000+6000} {t//1000+8000} {t//1000+9000} {t//1000+12000}'
        yield f'FRAME {t+11000000} {t+51000000} {t+31000000}'


class PipelineTest(unittest.TestCase):
    def test_monotonic_clocks(self):
        self.assertEqual(list(stages(trace())), [[1,2,3,2,3,20,20,51]] * 8)

    def test_rejects_missing_ambiguous_or_unpresented(self):
        samples = list(trace())
        for invalid in (samples[:-1], samples + [samples[-1]], samples[1:],
                        samples[:-1] + ['FRAME 3511000000 9223372036854775807 3531000000']):
            with self.assertRaises(ValueError):
                list(stages(invalid))


if __name__ == '__main__':
    unittest.main()
