# What costs memory on a 474 MiB TV?

Sonivision hi352l · Android 9 · ARMv7 · 720p60 · 19 December 2026

[Sanitized trials](matrix.csv) · [Repeat on a TV](../../tools/benchmark/README.md#isolate-the-cost-of-the-flutter-ui) · [Earlier comparison](hi352l.md)

**The full Flutter screen used 8.08 MiB more after navigation.** It reached first display 246 ms sooner and used 39% less navigation CPU than TV Launcher in this sample. TV Launcher returned 97 ms sooner and had a 6.30 ms shorter median key interval. The earlier 27.4 MiB TV Launcher median did not reproduce. The new run measured 46.13 MiB with the same competitor APK. Comparing one round's Flutter result to another study's competitor number would be misleading.

## Six stages

One lab APK uses the launcher at `90a55ce`. The Android host, compiled Dart and Flutter libraries ship together in every stage. A launches a plain Android activity without starting Flutter. B–F use the same FlutterActivity, including its native service setup. C draws the backdrop and one Roboto title. D adds the real catalog, shell and dashboard with labels, static rail glyphs and no large card images or dashboard focus targets. E enables card icons and remote navigation. F adds the live status bar. G repeats F using an activity with host window acceleration disabled. T is the seven-shortcut F-Droid TV Launcher 1.6.3 from the earlier comparison.

| Stage | Cold ms | Early | Settled | After | Background | Swap in background |
|---|---:|---:|---:|---:|---:|---:|
| A · Android activity | 855 | 31.13 | 33.04 | 31.31 | 3.53 | 3.50 |
| B · Empty Flutter | 1370 | 40.80 | 48.17 | 46.44 | 6.05 | 6.02 |
| C · Title and backdrop | 1442 | 42.76 | 51.38 | 49.55 | 6.61 | 6.57 |
| D · Static dashboard | 1421 | 45.50 | 54.42 | 52.69 | 7.90 | 7.82 |
| E · Icons and D-pad | 1344 | 45.64 | 55.03 | 53.41 | 8.99 | 8.91 |
| F · Full Flutter TV | 1364 | 47.06 | 56.14 | 54.21 | 9.17 | 9.14 |
| G · Alternate host window | 1344 | 46.29 | 54.36 | 53.01 | 8.95 | 8.91 |
| T · TV Launcher | 1610 | 40.97 | 48.45 | 46.13 | 6.70 | 6.67 |

Numbers are medians across three process starts. Android reports process memory in KiB, converted here to MiB. Early is a request immediately after Android reports display, settled follows a four-second wait, and after follows either 4.6 seconds idle (A–D) or an eight-key navigation probe (E–T). Background follows a switch to Binge Watch. The table keeps Android's TOTAL and swap PSS separate. On this firmware the background TOTAL tracked swap closely. A small background value does not establish an active memory ceiling.

The empty Flutter activity alone ranged from 30.64 to 47.37 MiB across trials. In the first pass B to C jumped by 19.49 MiB, yet the second pass grew by only 3.11 MiB. A single subtraction would have greatly overstated the cost of the title. The median full screen was 7.77 MiB above the empty Flutter host. The D to E change was just 0.72 MiB and also introduced a different workload.

## Cost of the full interface

The two detailed passes put the private dirty gap at **2.10 MiB** and the private clean gap at **5.86 MiB**. Flutter TV had 16.38 MiB attributed to APK mappings versus 11.89 MiB for TV Launcher, and 2.47 versus 0.48 MiB in font mappings. These are process-wide file categories, including system resources. The entire difference cannot be assigned to the Flutter engine or to the visible icons.

| After (MiB) | Java heap | Native heap | Code | Private other | System | Private dirty¹ | Private clean¹ |
|---|---:|---:|---:|---:|---:|---:|---:|
| A · Android activity | 5.31 | 1.31 | 17.81 | 0.68 | 6.13 | 4.78 | 20.51 |
| B · Empty Flutter | 5.96 | 2.15 | 28.30 | 4.45 | 5.56 | 7.43 | 34.08 |
| C · Title and backdrop | 6.14 | 2.64 | 30.25 | 4.48 | 6.06 | 7.96 | 35.53 |
| D · Static dashboard | 6.60 | 3.15 | 31.49 | 5.23 | 5.89 | 9.41 | 37.40 |
| E · Icons and D-pad | 6.24 | 3.60 | 31.22 | 5.85 | 6.41 | 10.56 | 36.90 |
| F · Full Flutter TV | 6.37 | 3.99 | 31.88 | 5.64 | 6.29 | 10.69 | 37.39 |
| G · Alternate host window | 6.14 | 3.82 | 31.12 | 5.57 | 6.25 | 10.39 | 36.64 |
| T · TV Launcher | 7.55 | 3.26 | 28.03 | 1.01 | 6.28 | 8.59 | 31.53 |

¹ Private dirty and clean use two detailed runs.

Android's App Summary categories and its detailed mapping rows are different views of the same process. Do not add them together. Private dirty pages are modified memory unique to the process. Clean file pages can often be reclaimed. The Graphics field reported zero throughout, which leaves actual graphics memory unresolved. These release builds cannot isolate the Dart heap from the other native allocations. Component deltas also include changing OS page attribution, startup jobs and caches.

## Responsiveness

| Stage | Warm return ms | CPU | Key median ms | Key p90 ms | Matched |
|---|---:|---:|---:|---:|---:|
| E · Icons and D-pad | 467 | 6.16% | 49.11 | 56.23 | 23/24 |
| F · Full Flutter TV | 511 | 7.64% | 56.15 | 82.17 | 24/24 |
| G · Alternate host window | 500 | 7.39% | 58.26 | 90.03 | 24/24 |
| T · TV Launcher | 414 | 12.57% | 49.85 | 104.70 | 24/24 |

CPU is relative to one core during the key probe. The latency proxy matches injected keys to the next eligible SurfaceFlinger presentation. The physical remote and panel are excluded. Missing matches stay empty. Warm returns start from Binge Watch with the same PID. Cold launches use ThisTime, returns use TotalTime. No boot timing was measured.

## Test conditions

- Order was A B C D E F G T, then reversed, then D A F T B E C G. Both study processes were stopped before each trial. Each app received Android speed compilation. The original Flutter TV remained the selected Home handler during the trials.
- The first pass collected App Summary only. The next two added detailed meminfo rows. File caches, zygote sharing, swap and thermal state were uncontrolled. The sample is too small for a platform-wide ranking.
- The lab package used the default skin, no Home role and a separate app ID. The first launcher screen was warmed during setup. This differs from the earlier study and from the universal public download.
- Study APK SHA-256 `6531d5605161f286775f0df84d30e0b6f0dc9e7412f5b527d9ca2e5f8e0c558f`. TV Launcher SHA-256 `ec6ed936c2c1752969ee49c9b142ab27c6c49a35b47d931ce3afe4f024d5ec0d`.

## Optimization decision

G reduced median post-key PSS by 1.20 MiB but its median and p90 key times were both higher. With only three trials, the result offers too little evidence to change the shipping window configuration. The launcher keeps the original rendering path and full UI.
