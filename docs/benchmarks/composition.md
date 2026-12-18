# Can one less layer save a refresh?

19 December 2026 · Sonivision hi352l · Android 9 ARM32 · 1280 × 720 · 60 Hz

[All runs](composition.csv) · [Per-key timing](composition-stages.csv) · [Repeat the test](../../tools/benchmark/README.md#compare-buffer-composition-and-art-compilation) · [Previous timing study](scheduling.md)

**No configuration met all three targets.** Across 23 cold starts and 184 injected keys, the best group median for navigation was 51.35 ms. The installed configuration measured 52.96 ms, 1.63 s cold start and 44.62 MiB early PSS. The original layout remains in use.

## Release results

| Configuration | Starts | Cold ms | Return ms | Early MiB | After keys MiB | CPU % | Key p50 / p90 ms | Under 50 ms |
|---|---:|---:|---:|---:|---:|---:|---:|---:|
| base | 4 | 1479 | 514 | 55.09 | 53.67 | 9.12 | 56.86 / 122.70 | 8/32 |
| top | 3 | 1710 | 636 | 50.74 | 48.01 | 9.12 | 54.67 / 95.08 | 8/24 |
| topart | 4 | 993 | 355.5 | 42.90 | 40.35 | 5.67 | 51.35 / 79.34 | 14/32 |
| baseart | 4 | 1062.5 | 360.5 | 32.68 | 34.17 | 6.41 | 57.08 / 84.55 | 8/32 |
| profile | 4 | 1420 | 581 | 39.68 | 34.80 | 6.90 | 62.41 / 93.61 | 3/32 |
| final | 4 | 1628.5 | 589.5 | 44.62 | 35.26 | 6.16 | 52.96 / 75.14 | 12/32 |

Times, PSS and CPU use medians except for the nearest-rank p90. CPU is relative to one core. The conventional key metric measures injection to the next eligible SurfaceView presentation. It includes injection overhead, excludes remote transmission and panel response, and can match incidental redraws.

## Compositor findings

The firmware reports a 16,666,666 ns period, 1 ms application and compositor phases, and zero present offset. In the normal layout the opaque Flutter surface sits behind a transparent full-screen Android window. Both appear as client-composed layers. An experimental override of FlutterActivity.onFlutterSurfaceViewCreated called `view.setZOrderOnTop(true)` before attachment. The display then reported one client-composed layer. It still needed GPU composition.

In a normal-layout snapshot the display queue had one acquired buffer, one free buffer and an empty FIFO. The Flutter layer reported zero queued frames. This point-in-time observation cannot rule out transient waits during a press. The TV exposes neither the atrace filesystem nor a per-key latch timestamp in this dump. We did not modify global phase offsets, force buffer counts or disable synchronization.

### Where the frame waited

| Configuration | Unique frames | Key → desired | Desired → ready | Ready → present | Ready wait ≥ 33.33 ms |
|---|---:|---:|---:|---:|---:|
| base | 31/32 | 17.63 | 6.80 | 28.98 | 10/31 |
| top | 24/24 | 18.58 | 7.05 | 27.06 | 5/24 |
| topart | 30/32 | 18.06 | 6.74 | 23.86 | 4/30 |
| baseart | 29/32 | 17.63 | 6.73 | 31.31 | 11/29 |
| profile | 29/32 | 19.25 | 6.92 | 31.69 | 12/29 |
| final | 30/32 | 16.92 | 6.74 | 27.38 | 5/30 |

Stage medians in milliseconds use only uniquely matched frames with ordered timestamps. Desired presentation is a timing marker. Actual buffer submission may differ. Five of 30 unambiguous frames in the final group waited at least two refresh periods after readiness. The front surface reduced the median ready-to-present interval by only 1.92 ms in the initial comparison. We left out the override because its benefit was variable and changing the stacking order could obscure Android overlays.

## Test design

Each row groups consecutive process-cold launches. After Android's timed start we waited one second, verified focus, sampled process PSS and started an on-device key injector. It waited 500 ms and sent eight alternating Right/Left presses at 507 ms intervals. A second PSS sample followed navigation. The test then returned via Binge Watch. It includes first launches and first presses. Snapshot PSS excludes transient peaks. The app's RAM indicator shows system memory usage, a different metric.

- **base** uses the previously installed d1f69d2 release build.
- **top** moves the Flutter surface to the front with no changes to Dart.
- **topart** uses the same top APK with full Android bytecode compilation for this package.
- **baseart** restores the original APK and applies the same compilation command.
- **profile** ships targeted Android Runtime (ART) profile rules for Flutter initialization, platform messaging, catalog loading and remote dispatch. The APK and matching API 28 dex metadata were installed together. Only the two profile entries changed inside the APK compared with base. A standalone APK install may compile at a different time.
- **final** repeats full on-device compilation with the profile APK. Android reported the speed compiler filter. This is an installation-specific setting that an update can replace. The new profile by itself lowered CPU in these runs but had slower overall navigation. The profile is not a substitute for measuring the install path.

The builds ran sequentially on a shared TV, with variable memory pressure, package installation and cache state. The first baseline block also overlapped the transfer of the next build. The baseline APK stayed installed through those runs. With only three or four runs per configuration the differences are exploratory. No equivalent effect is established for other TVs.

## What happens after idle?

In the final process after the last warm return, we waited 25 seconds and observed five CPU ticks in 10.11 seconds at 100 Hz. Idle PSS was 18,576 KiB with 3,152 KiB swap PSS. [Three more navigation passes](composition-active.csv) measured **22.61, 22.84 and 20.74 MiB** after each pass. The median across 24 keys was 55.02 ms. These results do not demonstrate low startup memory.

A separate diagnostic start took 1,955 ms. We requested meminfo immediately after Android reported launch, then waited one and three seconds between dumps. The time column measures requests relative to the first request, including prior dump overhead. This instrumented run is separate from the 23 trials above.

| Elapsed s | PSS KiB | Private dirty KiB | Private clean KiB | Swap PSS KiB |
|---:|---:|---:|---:|---:|
| 0 | 46457 | 10376 | 28472 | 224 |
| 1.82 | 47022 | 10464 | 28624 | 154 |
| 5.33 | 36052 | 10308 | 15668 | 145 |

Private clean pages account for most of the early variation. The first native and Dalvik heap PSS values were only 3,730 and 816 KiB. A forced collection cannot explain or reliably recover the gap to the 30 MiB target. We did not evict pages, force GC or lower rendering quality. The next useful experiment is to attribute those early clean pages by file and compare page faults under matched conditions before changing the engine.
