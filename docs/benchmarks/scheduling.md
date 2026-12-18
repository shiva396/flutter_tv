# Can Home respond within three refresh intervals?

19 December 2026 · Sonivision hi352l · Android 9 ARM32 · 1280 × 720 at 60 Hz · 474.5 MiB visible to Linux

**Median navigation improved by 11.24 ms (15.4%) in the paired test.** We missed 50 ms and did not achieve 30 MiB PSS during early use. The first press and the slow tail remain expensive. After idle, all three post-navigation samples came in below 25 MiB.

[Follow-up on composition and compilation](composition.md) · [Trial data](scheduling.csv) · [Per-key timing](scheduling-stages.csv) · [After idle](scheduling-active.csv) · [Reproduction](../../tools/benchmark/README.md) · [Earlier pipeline trace](pipeline.md)

## One APK, two scheduling modes

| Median unless indicated | Standard Flutter | Early frame |
|---|---:|---:|
| Cold activity start | 1,366 ms | 1,521 ms |
| Warm return | 727 ms | 738 ms |
| PSS shortly after start | 51.92 MiB | 51.88 MiB |
| PSS after eight keys | 36.35 MiB | 37.17 MiB |
| Navigation CPU, one core | 10.46% | 9.48% |
| Key to presentation, 32 samples per mode | 72.78 ms | 61.54 ms |
| 90th percentile | 112.17 ms | 112.18 ms |
| First key only, four samples | 121.42 ms | 123.44 ms |
| Remaining keys | 72.05 ms | 58.03 ms |
| Keys below 50 ms | 2/32 | 4/32 |

Eight cold process starts used the same ARMv7 release APK, with Binge Watch as the intervening app. Adjacent pairs ran AB, BA, BA, AB. A selects standard timing with the launch extra `--ez dev.shiva.flutter_tv.standardVsync true`. Both paths include the selection indicator repaint change. The test isolates scheduling and cannot measure the separate contribution of that repaint change.

We waited one second after Android reported launch, checked focus, sampled PSS, started the on-device helper, then waited 500 ms before eight alternating Right/Left presses spaced 507 ms apart to vary refresh phase. We measured PSS again, switched apps and checked warm return. The early frame won three of four pairs on per-run median latency. These are small samples on one TV. Cold starts were slower in the early-frame group, and the numbers do not establish a reproducible startup or RAM gain.

## Where the time went

| SurfaceFlinger timestamps, median | Standard | Early frame |
|---|---:|---:|
| Injection to desired presentation | 32.09 ms | 20.73 ms |
| Desired presentation to frame ready | 6.89 ms | 6.87 ms |
| Frame ready to actual presentation | 31.70 ms | 31.68 ms |

We matched each injection to the next eligible SurfaceView frame. Desired presentation is a timing marker, not an exact queue timestamp. An unrelated repaint can match. The proxy includes injection overhead and excludes physical remote transmission and panel response. Medians of segments need not sum to the overall median. The improvement comes before the frame is ready. The compositor still takes nearly two refresh intervals. The next experiment should correlate buffer latching with scanout and isolate first-use work before changing frame pacing again.

On the tested Java vsync path, an isolated direction press lets the next frame request use the current instant as a synthetic frame start. The opportunity expires after one refresh interval and requires three quiet intervals since the last delivered frame. Repeats do not arm it. Other requests wait for Choreographer. The single-engine launcher restores Flutter's process-wide delegate on pause. This integration depends on Flutter internals and needs retesting on engine upgrades. It is restricted to the hi352l on API 28, 32-bit processes and approximately 60 Hz. Other devices retain stock scheduling. No system display properties were changed.

## Memory after settling

After the last return we allowed 25 seconds idle, sampled CPU over about ten seconds and measured 20.22 MiB PSS with 3.17 MiB swap PSS. Three more eight-key passes in that same process measured **24.19, 23.85 and 24.31 MiB** after navigation. Median key latency was **55.84 ms**, p90 was **63.04 ms**, and 4/24 keys beat 50 ms. There was no matched idle control. These snapshots exclude transient peaks and do not guarantee a constant memory ceiling.

One earlier 54,928 KiB foreground PSS snapshot included 36,832 KiB private clean and 11,128 KiB private dirty. Native and Dalvik heap PSS were 4,296 and 1,683 KiB. Clean file-backed pages can come and go under memory pressure. Forcing collection would not address most of that footprint. We retained the existing UI and compared raw pixels across 12 local 720p widget tour frames with identical icon fixtures. All matched.

## Exploratory builds

[Sequential trials](scheduling-experiments.csv) used a longer four-second settling period and five-second helper wait. Each variant had three starts, except the four-start baseline. Timing and memory conditions differ from the paired test.

| Build | Median key | p90 | Median post-navigation PSS |
|---|---:|---:|---:|
| base, previous launcher | 63.38 ms | 98.81 ms | 54.48 MiB |
| early, initial scheduling experiment | 55.26 ms | 77.01 ms | 49.87 MiB |
| host, Android host acceleration off | 64.06 ms | 92.10 ms | 50.35 MiB |
| paint, larger retained layout change | 54.74 ms | 74.65 ms | 36.16 MiB |
| extract, separate library extraction | 57.21 ms | 84.77 ms | 51.40 MiB |

The host change cost time. The larger layout rewrite gained only half a millisecond over early and its memory samples still reached 52 MiB. Extraction did not consistently reduce PSS. We left all three experiments out of the installed build.
