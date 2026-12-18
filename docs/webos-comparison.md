# LG webOS and the hi352l

[LG’s 2024 engineering report](https://webostv.developer.lge.com/news/2024-07-15-new-and-successful-experiment-of-webos-with-flutter) describes rewriting the Japanese electronic program guide in Flutter. LG measured twice the launch speed and lower runtime memory for that app. It shipped on 2024 Japanese models. The report also describes a prototype of the primary TV interface. The [Flutter SDK announcement](https://webostv.developer.lge.com/news/flutter-for-webos-tv-is-now-available-for-developers) covers packaging and running apps. Neither establishes that the whole operating system is written in Dart.

## What to adopt

Keep the existing Android input, networking, audio, display and hardware decoding stack. Keep the Flutter launcher separate so browsing and decoding can release memory independently. Preserve Android's native video surface and draw controls only when needed. Treat the program guide experiment as a method for comparing one screen at a time. The LG result cannot predict this board's speed.

## Binge Watch 0.14 on the hi352l

The installed release reported 1,305 ms for Android activity launch after installation. This excludes completion of artwork and metadata loading. After a search and filter cycle, Back returned to Home. With local artwork available, the test reset gfxinfo, sent three Right and three Left key events with a 600 ms pause between commands, then waited two seconds.

| App process or frame metric | Observation |
| --- | ---: |
| PSS before | 34,495 KiB |
| PSS after | 35,694 KiB |
| Median / p90 frame | 12 / 28 ms |
| Janky frames | 3 of 18 |
| Slow bitmap uploads | 0 |

These are two memory snapshots, not a peak or a leak test. They exclude other processes and playback. ADB command latency varies. This small sample cannot establish a speedup. The build bounds artwork decode dimensions, delays artwork requests by 80 ms during navigation and queues featured artwork separately from thumbnails.

## Follow-up experiment

Compare the same six titles with identical local artwork on each build. Repeat ten cold starts, then twenty carousel loops after warm-up. Record first useful content, p95 frame times, peak and settled PSS, swap and system available memory. Repeat with uncached artwork to isolate network waits. Test native playback separately for startup, seeking and audio changes. Prototype Flutter for a single screen only if it can improve the measured bottleneck. Consider Rust FFI only if profiling identifies a CPU-bound routine worth moving across the boundary.
