# hi352l performance notes

See the [same-TV launcher benchmark](benchmarks/hi352l.md) for repeated launch, memory, CPU and navigation measurements.

The [shortcut cache follow-up](benchmarks/hi352l-cache.md) tests six launcher builds after removing the temporary competitor apps.

The [input and display study](benchmarks/pipeline.md) follows D-pad presses from Android dispatch through Flutter to SurfaceFlinger.

The [frame scheduling trials](benchmarks/scheduling.md) separate the cost of navigating immediately after launch from navigating after idle.

The [composition and compilation study](benchmarks/composition.md) measures Android layer costs and compares installation profiles with full local compilation.

The [startup study](benchmarks/startup.md) breaks down first-display RAM by mapped file and compares asynchronous engine initialization and card drawing.

## Flutter web in a separate browser, 18 December 2026

The TV exposes 485,884 KiB RAM and 300,996 KiB compressed swap. The system WebView 66 reported a syntax error in Flutter bootstrap. The isolated GeckoView 162 test app reached sign-in. The deployed bootstrap maps CanvasKit to dart2js and Skwasm to dart2wasm. Android logged canvaskit.js. No specific cause for Flutter selecting that path was established.

During sign-in the TV reached 4,680 KiB available with swap full. Android reported an unresponsive service. The Flutter launcher was absent from the process list at that point. Stopping the test app stalled and a restart was requested. Avoid another full-size browser run without a recovery plan.

## Launcher 0.4.4

On Android memory pressure, drop cached icon references. On resume, prune removed applications and skip unchanged dashboard rebuilds. Retain automatic collection. There is no evidence that a forced collection in the launcher could reclaim the browser's working set.

## Comparing releases

1. Connect the authorized TV. Run `tools/tv-profile.sh "$ANDROID_SERIAL"` after a minute idle on Home. Save output only under discovery-local.
2. Use the same D-pad sequence on each build. Open All apps, traverse the same rows, return Home, and repeat five times. Capture another snapshot after returning and after a minute idle.
3. Compare available memory, swap free and process PSS across the same checkpoints. A missing process is not a zero-memory sample. Avoid repeated dumps under pressure.
4. Android gfxinfo counters are cumulative and can omit Flutter surface frames. For Flutter frame timings, use a profile build with Flutter frame instrumentation. Do not infer Flutter frame rates from Android UI counters.

## Launcher 0.4.5

The dashboard records first and last cells for each item when the grid changes. Previously it searched both ends of the entire cell list for each item on each layout, including off-screen ones. The index takes two integer slots per item. The layout loop now has linear cost in the number of items. This is an algorithmic improvement. Frame time and memory savings require measurement on the TV.

Flutter TV omits Mercury Transit from the dashboard and app library. This does not change Android's preferred Home or disable an OEM package. The profile script reports both the resolved Home and the foreground window to distinguish a changed preference from another app bringing the OEM menu forward. Collect these before pressing Home after startup.

### On-device samples

On the hi352l, Android reported a 1,790 ms launcher start after the 0.4.5 update. Flutter TV PSS was 31,190 KiB shortly after launch, 39,908 KiB after navigating the app library and 34,294 KiB in a later sample. Mercury Transit measured 22,529 KiB PSS before removal for user 0 and was absent afterwards. These were separate snapshots under changing system load. They cannot establish a sustained memory saving or a speedup. Android gfxinfo counted just one launcher frame, so the sample cannot establish navigation smoothness.

## Launcher 0.5.0 · Illustrated Home

The ARMv7 release is 13,491,485 bytes. The skyline is a single 1088 × 612 WebP. The carousel paints a window of up to six local 310-pixel-high illustrations, with one translation for the row. The focus clip plays once. The header compares readings before updating and has its own repaint boundary. It stops polling when inactive.

On the hi352l, launcher PSS samples were 39,442 KiB on Home, 36,350 KiB at the end of the carousel and 39,842 KiB after returning from the editor. SurfaceFlinger showed no new presentations on the Flutter surface during a ten-second idle interval with unchanged status. A separate interval across the minute boundary recorded one new presentation. These checks cover idle rendering, not a sustained frame rate.

A physical display check confirmed the SSID, volume, date, time, app art and favorites. ADB directional events exercised the rail and carousel, opened Edit favorites and returned Home. Widget tests cover changing the pinned list and sending stable IDs to the Android adapter.

## Launcher 0.6.1

The ARMv7 release is 12,056,584 bytes, down from 13,573,405 in 0.5.1. The home screen uses 96 × 96 Android icons and static Flutter gradients. The selection indicator listens separately so moving within the same visible window can update the focused cards and the indicator without rebuilding the whole dashboard. Scrolling to another window still changes layout.

Single runs on the hi352l, in KiB of proportional set size (PSS), with Home, seven Right presses and Back. These short samples include differing levels of swap use. They do not establish a consistent memory saving or frame rate improvement.

| Build | Home | After navigation | Back |
| --- | ---: | ---: | ---: |
| 0.5.1 | 41170 | 36550 | 36969 |
| 0.6.0 | 28012 | 47559 | 36741 |
| 0.6.1 | 18423 | 49750 | 43343 |

App discovery, bitmap conversion and service reads already use background Kotlin task queues. Keep those calls close to Android APIs. Consider Rust via FFI if profiling identifies a CPU-heavy operation over a batch of data. The browser has its own rendering and decoding processes, outside the launcher's Dart heap.

The TV reports a userdebug build with low-RAM mode enabled. Bootloader lock state was unavailable. No boot, root, swap, or system policy settings were changed.

## Launcher 0.6.2

The header reports total RAM minus available RAM, alongside total RAM. Android supplies both values through ActivityManager.MemoryInfo on the existing background indicators request. Values are truncated to MiB. This is a system estimate, distinct from launcher PSS and compressed swap usage. It shares the five-second active status timer and stops polling when the launcher is inactive.
