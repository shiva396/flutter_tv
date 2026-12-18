from expand import tags
from export_checked import plausible

assert tags("Show S01/Show.S02E03.mp4")=="S02E03"
assert tags("Show S1 E100.mkv")=="S01E100"
assert tags("Series Season 03 Episode 8.MKV")=="S03E08"
assert tags("Folder.S01E04/clip.mp4")==""
assert not plausible(dict(episode="S04E01",seconds=461),57)
assert not plausible(dict(episode="S01E01",seconds=780),60)
assert plausible(dict(episode="S02E01",seconds=660),22)
assert plausible(dict(episode="S01E01",seconds=4420),42)
assert not plausible(dict(episode="",seconds=3675),126)
assert plausible(dict(episode="",seconds=6100),101)
print("PASS: exact episode IDs, clips, compilation and runtime checks")
