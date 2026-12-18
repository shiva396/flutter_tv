# Which pages are resident when Home appears?

19 December 2026 · Sonivision hi352l · Android 9 ARM32 · 720p60 · 474.5 MiB visible to Linux

[First-display samples](startup-pages.csv) · [Release trials](startup.csv) · [Key timing](startup-stages.csv) · [Reproduce](../../tools/benchmark/README.md#attribute-startup-memory-on-the-hi352l) · [Previous study](composition.md)

## Memory by file

A diagnostic build of 4cf15c9 read its own memory mappings from a background thread started at Flutter's first display callback. The table shows PSS in KiB. The parser used offsets into the exact diagnostic APK to distinguish the Flutter engine from compiled Dart code. Each row counts resident pages attributed to the process. The mappings include inherited pages, so their presence alone does not prove the launcher read them at startup.

| Mapping | Start 1 | Start 2 | Start 3 |
|---|---:|---:|---:|
| Android framework-res.apk | 10,545 | 2,722 | 10,545 |
| Android runtime files | 9,825 | 5,845 | 10,044 |
| System libraries including libart | 3,915 | 2,691 | 3,929 |
| Flutter engine | 3,376 | 3,380 | 3,376 |
| Compiled Dart | 1,920 | 1,924 | 1,920 |
| Roboto | 428 | 428 | 428 |
| Noto CJK | 2,040 | 2,040 | 2,040 |
| Other fonts | 2,348 | 2,348 | 2,348 |
| **All mappings including other categories** | **42,307** | **29,470** | **42,453** |

The engine and compiled app together varied by only 8 KiB. Android resources and runtime files explain most of the variation. The smallest snapshot coincided with the slowest diagnostic start (2,630 ms, versus 1,333 and 1,653 ms). Nothing here demonstrates that reducing residency would speed up launch. Removing the launcher's primary font would save at most 428 KiB in these samples even if it cost nothing to replace. We preserved multilingual labels and all fallback fonts.

The probe reads smaps sequentially and sums integer PSS per mapping. It skips entries with zero reported PSS. Its own allocations, rounding and time spent scanning make these approximate. Later snapshots include memory allocated to parse the first one. We used only the first complete snapshot from each streamed log. We excluded earlier buffered captures missing their beginning. The timed builds contain no probe, system tweaks, forced collection or page eviction.

## Release comparison

We repeated the [composition workload](composition.md) with full package compilation on the same TV. Each build had four process-cold starts, an early PSS sample roughly one second after Android reported launch, eight alternating direction keys per start and another PSS sample. These are sequential blocks with changing cache and memory pressure. They do not isolate small causal effects. Key timing uses injected events and SurfaceFlinger presentation timestamps, excluding physical remote transmission and panel response.

- **before** uses the installed 4cf15c9 launcher.
- **overlap** starts Flutter's existing asynchronous loader when Android attaches the activity context. The normal Flutter activity completes initialization. This overlaps engine library and font manager loading with Android window setup without creating another engine.
- **cards** adds a four-vertex diagonal color ramp for each large shortcut. Projecting the corners onto the gradient axis lets the GPU interpolate the two triangles. Local pixel tests check both sizes and focus states against the previous gradient, with a maximum per-channel difference of 2/255.

| Configuration | Starts | Cold ms | Return ms | Early MiB | After keys MiB | CPU % | Key p50 / p90 ms | Under 50 ms |
|---|---:|---:|---:|---:|---:|---:|---:|---:|
| before | 4 | 1476.5 | 545.5 | 50.78 | 51.00 | 5.91 | 56.14 / 77.98 | 7/32 |
| overlap | 4 | 1272.5 | 613.5 | 35.80 | 39.51 | 6.40 | 58.91 / 101.47 | 3/32 |
| cards | 4 | 1502.5 | 652 | 35.03 | 43.00 | 6.28 | 56.39 / 104.30 | 9/32 |

The timing and PSS columns are medians except for p90. CPU is relative to one core. Median launch varied across configurations. The installed cards build missed all three goals, with two of four cold starts below 1.5 seconds. Early PSS fell in these trials, but the large variation in framework page residency prevents attributing the difference to the code change. Warm return and slower key presses regressed in this sample.

### Frame timing in milliseconds

| Configuration | Unique frames | Key → desired | Desired → ready | Ready → present | Ready wait ≥ 33.33 ms |
|---|---:|---:|---:|---:|---:|
| before | 31/32 | 17.06 | 6.67 | 30.58 | 12/31 |
| overlap | 29/32 | 19.30 | 6.91 | 31.84 | 11/29 |
| cards | 29/32 | 18.85 | 4.73 | 31.72 | 13/29 |

The timing breakdown excludes non-unique matches. The overall table retains the first eligible frame per press. The desired-to-ready interval fell by 1.94 ms compared with the original release. This interval includes scheduler timing, so it cannot isolate GPU work. The improvement did not carry through to median presentation. The TV still took nearly two refresh periods after readiness.

### Additional launch check

A separate uninstrumented launch took 1,696 ms. We requested process memory immediately after Android reported launch and twice more. At request offsets of 0, 2.17 and 5.66 seconds, PSS measured 36,684, 53,293 and 51,889 KiB. Private clean memory was 15,572, 36,292 and 35,232 KiB. Early samples are snapshots and cannot guarantee a ceiling. A lower PSS at first display can be followed by a substantial increase as the launcher populates.

[Three further eight-key passes](startup-active.csv) in that same foreground process measured 49.86, 53.35 and 52.49 MiB PSS, with a pooled 53.50 ms median. This differs from the previous study's warm return followed by 35 seconds idle. There is no evidence of a reliable 30 MiB ceiling. The next comparison should alternate builds across matched device states and track first-key latency independently before promoting the changes to a public release.
