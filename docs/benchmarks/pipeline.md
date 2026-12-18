# From D-pad to display on Android 9

19 December 2026 · Sonivision hi352l · Mali-450 MP · 1280 × 720 at 60 Hz · Flutter TV 90afe46

[Instrumented presses](pipeline-stages.csv) · [Release trials](pipeline-release.csv) · [After settling](pipeline-active.csv) · [Repeat the experiment](../../tools/benchmark/README.md#follow-a-press-through-the-display-pipeline)

**The four release trials missed both goals.** The median key-to-next-frame time was 73.3 ms against 50 ms, and median post-navigation PSS was 39.0 MiB against 30 MiB. The desired-to-ready interval fell from 20.6 to 6.6 ms in instrumented trials. An individual 47 ms trace did not generalize to repeated launches.

## Where the time went

This TV lacks the tracing filesystem used by atrace. [Perfetto FrameTimeline](https://perfetto.dev/docs/data-sources/frametimeline) requires Android 12 or newer. Instead, a disposable test patch combines the shell's monotonic injection clock, Android activity dispatch, the Dart key handler, [Flutter FrameTiming](https://api.flutter.dev/flutter/dart-ui/FrameTiming-class.html) and [Android 9 SurfaceFlinger frame records](https://android.googlesource.com/platform/frameworks/native/+/android-9.0.0_r1/services/surfaceflinger/FrameTracker.cpp). The contribution here is a repeatable way to connect existing measurements on this older board. We have no evidence for a world-first claim.

Each row shows median milliseconds across eight simulated presses. Dispatch starts at injection. The next column ends at the Dart handler. Wait ends at build start. Build ends at build finish. The remaining columns divide the interval through desired presentation, frame readiness and actual presentation. Stage medians do not sum to the median total.

| Experiment | Dispatch | To Dart | Wait | Build | To desired | To ready | To present | Total |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| Baseline | 3.2 | 1.7 | 18.5 | 3.6 | 8.2 | 20.6 | 19.1 | 72.9 |
| One visible layer | 4.3 | 2.2 | 16.0 | 3.7 | 8.0 | 20.8 | 19.5 | 86.5 |
| Backdrop mesh | 4.4 | 2.1 | 12.3 | 3.8 | 7.6 | 9.4 | 29.8 | 69.3 |
| Backdrop repeat | 4.4 | 2.1 | 12.5 | 4.3 | 8.1 | 9.4 | 32.1 | 72.6 |
| Backdrop and fade meshes | 3.2 | 1.8 | 9.6 | 3.4 | 5.5 | 6.6 | 17.3 | 47.0 |

- The first experiment put the Flutter surface on top. Android reported one visible layer instead of two. The timings gave no reason to keep the override.
- The backdrop experiment used a six-vertex strip for the diagonal gradient and skipped the fully transparent area of the card fade. The final experiment also interpolated the card fade with six vertices. No image cache or additional texture was introduced. A pixel test compares every channel against the original Flutter gradients on all three skins and both card sizes with a tolerance of 2/255 in Flutter tests.
- Each matched presentation must follow the Dart handler, fall within 250 ms of injection and have a desired timestamp within 10 ms of raster finish. We excluded one ambiguous final trace with an extra redraw and repeated it with 4.2 seconds of rest instead of five. The first two presses of the repeat still took about 81 ms each. Instrumentation adds overhead. Desired presentation is a scheduler timestamp, so time to readiness cannot be attributed exclusively to GPU work.
- Grouped process mappings in the repeat showed roughly 6.8 MiB anonymous and 6.7 MiB mapped from the launcher package. The remaining PSS included native libraries, fonts, other APKs and system mappings. These categories are approximate. We did not force GC, purge code pages, lower resolution or change system settings.

## Release verification

Same [standard workload](hi352l.md#how-the-measurements-work), 32 synthetic presses per build. Both builds ran on the same board in separate batches. Timing differences include refresh phase, system load and cache effects.

| Build | Cold start | Return | PSS after navigation | Navigation CPU | Frame p50 / p90 |
| --- | ---: | ---: | ---: | ---: | ---: |
| [Previous](hi352l-cache.md) | 1,408.5 ms | 716 ms | 36.2 MiB | 8.1% | 84.1 / 100.3 ms |
| Triangle strips | 1,548 ms | 688.5 ms | 39.0 MiB | 8.4% | 73.3 / 104.2 ms |

The median improved by 10.7 ms. The slowest tenth did not improve. Two of 32 presses produced a frame within 50 ms. This proxy includes input injection and excludes physical remote transmission. A new frame can also be a status refresh. The timing does not prove that a particular pixel has changed.

### Navigation after settling

After 25 seconds without input and a 10.1-second idle check, Flutter TV used 26.6 MiB PSS with 3.0 MiB swap PSS. CPU was 0.4% of one core. We then ran three eight-press passes without relaunching, measuring PSS after each pass. A 507 ms interval shifts the injection phase across the 60 Hz refresh cycle, unlike 500 ms which is nominally 30 refreshes.

| Post-navigation PSS | Frame median | Frame p90 | Under 50 ms |
| --- | ---: | ---: | ---: |
| 29.95, 29.14, 28.92 MiB | 58.3 ms | 77.4 ms | 3 of 24 |

The median was 29.1 MiB after navigation in this settled process. This is a snapshot, not peak memory. All three samples passed the 30 MiB threshold. The different cadence and elapsed time changed together, so we cannot isolate either effect. There was no pre-change 507 ms baseline. No release workload had a median below 50 ms.

The tested release-mode build used ARMv7 with split debug symbols and local development signing. SHA-256 was `5c08060e7a87f6f528ba1552a9260e8f43f9dfd8edf8da4e29ad770c1839c16a`. The public installer is unchanged.
