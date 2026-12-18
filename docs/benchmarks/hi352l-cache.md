# Flutter TV on the hi352l · shortcut cache experiment

18–19 December 2026 · Sonivision hi352l · Android 9 · ARMv7 · 474.5 MiB visible RAM · 720p60

[Trial CSV](hi352l-cache.csv) · [Protocol and caveats](hi352l.md#how-the-measurements-work) · [Benchmark scripts](../../tools/benchmark/README.md)

**One of three targets met.** The final build reached a 1.409 s median cold start against a 1.5 s goal, with three of four runs below the threshold. The first launch after installation took 2.216 s. The baseline also met the median startup goal.

Post-navigation process memory fell from 39.7 to **36.2 MiB**, still above 30 MiB. The median key-to-frame interval rose from 74.5 to **84.1 ms**, above the 50 ms goal. The 90th percentile improved slightly, while returns from Binge Watch took 37 ms longer at the median. These results do not show an overall navigation speedup. The next useful measurement is a trace that separates input dispatch, Flutter frame submission and display queue time.

## Same TV, new baseline

We removed the three temporary competitor launchers after the [original comparison](hi352l.md) and reran the previous build before making changes. The app catalog and system memory pressure affect the results. Compare the rows within this batch. We ran builds in sequence, with four repetitions for the baseline and final build and three or four for exploratory builds. The samples include the first launch after each install. File caches, swap and temperature were uncontrolled.

| Build | Runs | Cold ms | Return ms | PSS MiB | D-pad CPU | Frame p50 / p90 ms |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| before | 4 | 1454.5 | 679 | 39.7 | 7.9% | 74.5 / 107.4 |
| assets | 4 | 1604.5 | 780.5 | 38.0 | 8.0% | 81.3 / 97.3 |
| nav | 3 | 1500 | 579 | 44.5 | 7.7% | 90.7 / 121.6 |
| raster | 3 | 1463 | 578 | 44.5 | 8.0% | 74.7 / 106.4 |
| split | 3 | 1385 | 658 | 44.2 | 8.0% | 76.7 / 110.7 |
| final | 4 | 1408.5 | 716 | 36.2 | 8.1% | 84.1 / 100.3 |

Times are Android activity display and same-process return from Binge Watch. PSS is process memory immediately after navigation. CPU is a percentage of one core during eight alternating Right and Left presses. Frame timings use the next presented frame on Flutter's SurfaceView following injection. They exclude the physical remote and can pick up unrelated redraws. Four runs cannot resolve small differences or prove every launch meets a target.

### Settled memory and frame timing

After the last return we waited 25 seconds, then sampled 7 CPU ticks in 10.12 seconds at 100 Hz (0.69% of one core). The following memory snapshot read 21,570 KiB PSS (21.1 MiB) with 3,347 KiB swap PSS. This single idle reading does not meet the active-memory requirement.

Across 32 final key presses, the median time from injection to the layer’s desired presentation timestamp was 32.2 ms. From that timestamp to actual presentation the median was another 49.3 ms (49.9 ms on the baseline). The medians are computed separately and need not add up. These timestamps alone cannot isolate the cause. Even the fastest matched frame took 61.0 ms from injection.

## What the experiments tested

- **before** ran the previously installed ARMv7 build from 2ff9884.
- **assets** reused package labels and icons from the app cache. The first scan including cache population took 1,109 ms, with later scans taking 102, 82 and 98 ms. Two baseline log samples were 624 and 657 ms. These are native catalog method times. Android can report a displayed activity while the catalog is still loading.
- **nav** requested an extra Flutter warm-up frame on isolated horizontal key presses. Median response was worse, so the change was discarded.
- **raster** requested software rendering and disabled Android host acceleration. **split** requested a separate Flutter UI thread. Neither configuration clearly improved navigation. The engine can ignore requested flags. Both overrides were removed.
- **final** keeps default rendering, unchanged layout and the same 96-pixel icons. The cache uses temporary files and rename instead of forcing synchronous writes per package. The build stores debug symbols separately. A prior build had already populated the disk cache. The four native catalog scans took 377, 136, 75 and 88 ms. The final run measures process restarts with a populated cache, not first installation on a new TV.

Android still supplies every launch intent. At most 128 activities can cache a label and icon of up to 64 KiB each in app-private cache storage. Entries use component ID, APK path and modification time, locale list, density and UI mode. A rescan prunes obsolete files. Changes outside these inputs, such as a vendor theme overlay, may require clearing the launcher cache. Unavailable storage falls back to loading resources directly.

## Reproduce

Use the [launcher benchmark setup](../../tools/benchmark/README.md) and run the following from the repository root with the same apps, skin and output resolution. Keep signing keys, symbols and logs local. Use a test device with matching signing identity.

```sh
mkdir -p discovery-local
flutter build apk --release --no-pub --target-platform android-arm --split-debug-info=discovery-local/symbols
adb install -r build/app/outputs/flutter-apk/app-release.apk
adb shell sh -s -- ours ours ours ours <tools/benchmark/run.sh >discovery-local/repeat.log
python3 -B tools/benchmark/report.py <discovery-local/repeat.log >discovery-local/repeat.csv
python3 -B tools/benchmark/report.py --csv <docs/benchmarks/hi352l-cache.csv
```

The tested APK for 63ddb37 had SHA-256 `ab8644159b491673f65fb8f17593f6ad479db2a83dcf8f2077d3927ba3d905e4`. Signing and toolchain differences can change this hash. The public universal installer is unchanged.
