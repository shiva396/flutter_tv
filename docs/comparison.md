# Where Flutter TV fits

The strongest reason to try Flutter TV is the combination of a small, inspectable launcher, TV diagnostics reached directly from RAM, and an independently installable native media browser. The Flutter framework, customizable rows and media discovery all have precedents. This is a comparison of public implementations and feature descriptions. It cannot establish a world-first design or a speed ranking.

| Project | What already exists | What we learned |
| --- | --- | --- |
| [FLauncher](https://gitlab.com/flauncher/flauncher) | Open-source Flutter TV launcher, editable categories, sideloaded apps and wallpaper | Its [Android implementation](https://gitlab.com/flauncher/flauncher/-/blob/4930cd738a5ab32967953fe8b12790bc4b452872/android/app/src/main/kotlin/me/efesser/flauncher/MainActivity.kt#L64) listens for package changes and assembles icon and banner bytes with app metadata. Flutter TV uses Android change notifications for invalidation and requests icons separately for visible tiles. |
| [Projectivy Launcher](https://play.google.com/store/apps/details?id=com.spocky.projengmenu) | Detailed channel layouts, icon packs, adaptive colors, video backgrounds and plugins | Projectivy offers broader personalization. Our three palettes share one layout and need no wallpaper decoder. |
| [TV Launcher](https://f-droid.org/packages/com.tvlauncher/) | Compact app grid, shortcuts and optional wallpapers. F-Droid lists a 1 MiB APK for 1.6.3. | Our ARMv7 launcher is about 11.5 MiB. A small native launcher has a clear download-size advantage here. Package size is not resident memory. |
| [Kodi](https://kodi.tv/about/) | Cross-platform media center with a mature ecosystem | Our launcher can run without the player. The companion uses the system decoder and is constrained by the firmware's codec support. |
| [LG webOS](webos-comparison.md) | Flutter introduced for specific interfaces, with published results for the Japanese TV guide | Benchmark one screen on the same hardware. LG's app-launch gain cannot be extrapolated to this board. |

## What changed in 0.7

Android package enumeration and label resolution now run on a background queue only when the cached list is missing, stale, invalidated or unsupported. Package notifications, a locale change and launch failures invalidate the cached result. Reuse ends after 60 seconds. There is no polling service for the catalog. On firmware without working callback registration, each resume still scans.

On the hi352l, installing the companion followed by three switches from Binge Watch to Flutter TV produced the following observations. The timer measures the native list method before channel encoding. Android's activity timing is a different measurement and can end before the last icon appears.

| Return | Catalog | Native method | Android activity TotalTime |
| --- | --- | ---: | ---: |
| 1 | Scan | 70.508 ms | 476 ms |
| 2 | Reuse | 0.100 ms | 435 ms |
| 3 | Reuse | 0.340 ms | 435 ms |

For a repeat, alternate the two activities within a minute. Record `adb logcat -d -s FlutterTvCatalog:D` and `adb shell am start -W -a android.intent.action.MAIN -c android.intent.category.HOME -n dev.shiva.flutter_tv/.MainActivity`. The diagnostic tag reports timing only. A cold scan can be substantially slower. These three returns do not isolate all effects of OS caching.

## Memory experiment

Run [measure-home.sh](../tools/measure-home.sh) with an authorized ADB serial while Flutter TV is on the first card. It moves the selection, samples the foreground process at three points per pass and returns to Home. No forced garbage collection. [Android PSS](https://developer.android.com/tools/dumpsys) apportions shared memory across processes. Values below are KiB from one TV.

| Build | Home samples | Right edge | Return path | Median across nine |
| --- | --- | --- | --- | ---: |
| Before caching | 36562, 41922, 43430 | 36235, 37205, 38483 | 37415, 38612, 36813 | 37415 |
| With caching | 38084, 37161, 49795 | 36449, 36353, 48995 | 35963, 36138, 48720 | 37161 |

Median process memory was effectively unchanged, 36.54 versus 36.29 MiB. The maximum observation increased from 42.41 to 48.63 MiB. Changes in memory pressure, swap and GC timing were uncontrolled. This route measures dashboard navigation, not catalog refresh speed. Existing [field notes](performance.md) include an older Mercury Transit snapshot of 22,529 KiB. It was collected in another session and was lower than these samples.

A credible head-to-head test needs the same TV, installed apps, output mode and input sequence, with repeated cold and warm launches in alternating order. Track time to first usable focus, per-process PSS, dropped frames, peak swap and cold-start failures. No competitor binary was installed or timed in this run.
