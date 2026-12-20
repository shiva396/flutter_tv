# Repeat the launcher benchmark

These scripts target the Android 9 shell and SurfaceFlinger output on the hi352l. They interrupt viewing, force-stop each selected launcher, foreground Binge Watch, then send Left and Right to the TV. Use an authorized test device with no unsaved work. They do not clear app data or set Home. Installing additional launchers can reset Android's Home choice. Record it before installing anything and verify it again afterwards.

1. Install Android SDK platform-tools, platform 36, Build Tools 36.0.0 and a JDK with javac. Set ANDROID_HOME and ANDROID_SERIAL. From the repository root run the following commands.

```sh
adb shell cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME
sh tools/benchmark/prepare.sh
python3 -B tools/benchmark/test_report.py
```

2. Install Flutter TV, Binge Watch and the [tested launchers](../../docs/benchmarks/hi352l.md). Complete onboarding and dismiss permission prompts. Leave Binge Watch on its home page. Ensure every initial launcher row has at least two shortcuts and that Right then Left moves focus. Check the actual layer names with `adb shell dumpsys SurfaceFlinger --list` while each launcher is visible. Adjust run.sh for other firmware. Wait until the device is quiet and keep the app set, output mode, network and power settings fixed.
3. Keep the remote untouched. The four rounds put each launcher in every position once. Save raw logs locally and inspect them before using any numbers. A missing foreground, permission dialog or incomplete trial requires a rerun. A process restart invalidates the warm result.

```sh
mkdir -p discovery-local
adb shell sh -s -- ours tv proj fl tv fl ours proj fl proj tv ours proj ours fl tv \
  <tools/benchmark/run.sh >discovery-local/run.log 2>&1 &&
python3 -B tools/benchmark/report.py <discovery-local/run.log >discovery-local/trials.csv
```

4. For a paired build comparison, repeat the same procedure after installing a compatible update. Use the same device signing key. Record the APK hashes and build flags. The parser prints medians in ms, KiB and percent to stderr. Empty cells indicate unavailable measurements. Check that SurfaceFlinger returned the right layer before interpreting frame timings.
5. For a separate settled check, run the following after testing. Each block prints the process name, two pairs of CPU ticks and uptime seconds, then memory in KiB. Divide the tick difference by elapsed seconds and multiply by 100 divided by the clock rate from the CPU line in the trial log.

```sh
adb shell sh -s -- dev.shiva.flutter_tv/.MainActivity com.tvlauncher/.MainActivity \
  me.efesser.flauncher/.MainActivity com.spocky.projengmenu/.ui.home.MainActivity \
  <tools/benchmark/idle.sh >discovery-local/idle.log
adb shell rm -f /data/local/tmp/flutter-tv-bench.jar
adb shell cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME
```

Remove only apps installed for testing. Keep APKs, device identifiers and raw system logs out of Git. Publish aggregate results and sanitized trial rows with the device and firmware limitations.

## Verify published numbers without a TV

```sh
python3 -B tools/benchmark/report.py --csv <docs/benchmarks/hi352l.csv
```

The summary groups trials by target and pools nonempty key timings. The CSV rounds raw samples to three decimal places. Divide PSS by 1024 for MiB. An empty idle frame count indicates truncated history. A zero counts no observed frames in the preceding four seconds on that layer.

## Check the shortcut cache

With a Kotlin compiler and a JDK, run the standalone checks for package changes, locale changes, removal, cache reuse and unavailable storage.

```sh
mkdir -p discovery-local
kotlinc android/app/src/main/kotlin/dev/shiva/flutter_tv/ShortcutCache.kt \
  tools/benchmark/ShortcutCacheTest.kt -include-runtime -d discovery-local/cache-check.jar
java -jar discovery-local/cache-check.jar
```

See the [on-device cache experiments](../../docs/benchmarks/hi352l-cache.md) for the trial data.

## Follow a press through the display pipeline

Use only a local test build. The optional patch logs timestamps for directional input, Flutter frame times and grouped memory counters for the launcher process. No key text, package list or mapped paths are logged by the patch. Apply it in a clean checkout. The release build has none of these probes.

```sh
mkdir -p discovery-local
git apply --check tools/benchmark/trace.patch
git apply tools/benchmark/trace.patch
flutter build apk --release --no-pub --target-platform android-arm --split-debug-info=discovery-local/symbols
git apply -R tools/benchmark/trace.patch
adb install -r build/app/outputs/flutter-apk/app-release.apk
sh tools/benchmark/prepare.sh
adb shell 'PIPELINE=1 sh -s -- ours' <tools/benchmark/run.sh >discovery-local/profile.log
python3 -B tools/benchmark/pipeline.py <discovery-local/profile.log >discovery-local/stages.csv
```

Install the instrumented APK only after a successful build. Restore the uninstrumented build after the trace. The script samples the Flutter SurfaceView on Android 9 and uses a 4.2-second rest to reduce collisions with the periodic status update. One invocation collects one trial. Missing logs or ambiguous frames abort the analysis. Check foreground and layer names before retrying. Each stage uses the on-device monotonic clock. See [pipeline notes](../../docs/benchmarks/pipeline.md) for interpretation.

## Test navigation after settling

On the uninstrumented build run idle.sh for Flutter TV, leaving the first card focused. Then run the commands below. The 507 ms cadence samples different points in the 60 Hz refresh cycle. The three passes reuse the same process. Keep these results separate from cold-launch trials.

```sh
adb shell sh -s <tools/benchmark/active.sh >discovery-local/active.log
python3 -B tools/benchmark/report.py --active <discovery-local/active.log >discovery-local/active.csv
adb shell rm -f /data/local/tmp/flutter-tv-bench.jar
```

## Compare D-pad scheduling within one build

Use the hi352l Android 9 ARM32 build on a 60 Hz display. The special path is limited to this model. On other devices both arms use standard Flutter timing. A single-task launcher keeps its original intent, so the runner always starts a fresh process for each trial. It passes `--ez dev.shiva.flutter_tv.standardVsync true` for the standard arm. This comparison uses the normal release APK, without the trace patch.

```sh
mkdir -p discovery-local
sh tools/benchmark/prepare.sh
adb shell 'INTERVAL_MS=507 SETTLE=1 IDLE_MS=500 sh -s -- standard ours ours standard ours standard standard ours' \
  <tools/benchmark/run.sh >discovery-local/paired.log 2>&1 &&
python3 -B tools/benchmark/report.py <discovery-local/paired.log >discovery-local/paired.csv
adb shell sh -s -- dev.shiva.flutter_tv/.MainActivity <tools/benchmark/idle.sh >discovery-local/idle.log
adb shell sh -s <tools/benchmark/active.sh >discovery-local/active.log
python3 -B tools/benchmark/report.py --active <discovery-local/active.log >discovery-local/active.csv
adb shell rm -f /data/local/tmp/flutter-tv-bench.jar
```

The default benchmark still waits four seconds before sampling and five seconds before sending keys. This shorter workload waits one second before sampling, starts the helper and then waits 500 ms. Both use eight presses. The short workload leaves the four-second idle frame column empty. Alternating the order within adjacent pairs reduces order bias. Keep first-launch results in the data. See the [timing report](../../docs/benchmarks/scheduling.md).

The frame gate has a standalone Kotlin test. It checks idle admission, expiry, single consumption and suppression during ongoing frames.

```sh
kotlinc android/app/src/main/kotlin/dev/shiva/flutter_tv/KeyFrameGate.kt \
  tools/benchmark/KeyFrameGateTest.kt -include-runtime -d discovery-local/gate-check.jar
java -jar discovery-local/gate-check.jar
```

## Compare buffer composition and ART compilation

Use a locally signed release build compatible with the installed signing key. Installing interrupts the launcher. The following reproduces the profile install on this API 28 device. Confirm the APK and matching dex metadata path in the same build's `output-metadata.json` first. The Android Gradle plugin emits different files for different API levels. Do not reuse a .dm from another APK.

```sh
flutter build apk --release --no-pub --target-platform android-arm --split-debug-info=discovery-local/symbols
release=build/app/outputs/apk/release
cat "$release/output-metadata.json"
adb install-multiple -r "$release/app-release.apk" "$release/baselineProfiles/1/app-release.dm"
adb shell dumpsys package dev.shiva.flutter_tv | grep -A4 'Dexopt state'
```

For a separate full-compilation experiment on this TV, run `adb shell cmd package compile -m speed -f dev.shiva.flutter_tv`. Check for success and confirm `status=speed` in the package dump. This compiles the launcher's Android bytecode locally. It uses additional storage and an update can replace the compiled output. A normal reinstall of the same APK restores installation-time compilation on this firmware.

Prepare the remote helper as above, start on the Binge Watch home screen and repeat for each configuration. Use a unique filename per build.

```sh
adb shell 'SETTLE=1 IDLE_MS=500 INTERVAL_MS=507 sh -s -- ours ours ours ours' <tools/benchmark/run.sh >discovery-local/profile.log
python3 -B tools/benchmark/report.py <discovery-local/profile.log >discovery-local/profile.csv
python3 -B tools/benchmark/latch.py discovery-local/profile.log >discovery-local/stages.csv
adb shell dumpsys SurfaceFlinger >discovery-local/layers.txt
```

The [composition study](../../docs/benchmarks/composition.md) reports two views of the same data. The headline metric from report.py keeps the first eligible presentation as before. For the stage breakdown, latch.py requires one desired timestamp within 250 ms of each key and ordered ready/present timestamps in that window. It labels non-unique and missing matches, and refuses wrapped histories. Neither analysis directly observes a buffer latch or photons.

## Attribute startup memory on the hi352l

The temporary patch samples the launcher's own Linux smaps in a worker launched by Flutter's first-display callback. Only build it for a local test. Raw logcat includes mapping names. Keep it private and restore the uninstrumented build before timing or distribution. The worker itself allocates memory, especially after the first snapshot.

```sh
mkdir -p discovery-local/pages
git apply --check tools/benchmark/pages.patch
git apply tools/benchmark/pages.patch
flutter build apk --release --no-pub --target-platform android-arm --split-debug-info=discovery-local/pages/symbols
git apply -R tools/benchmark/pages.patch
cp build/app/outputs/flutter-apk/app-release.apk discovery-local/pages/probe.apk
adb install -r discovery-local/pages/probe.apk
adb shell cmd package compile -m speed -f dev.shiva.flutter_tv
```

Use the same signing key for both builds. Start with Binge Watch idle. Stream the tag before launch because the TV's small log buffer can drop earlier messages. In a shell with the test TV selected, repeat the following for each sample and use a new filename.

```sh
adb shell am start -W -n dev.shiva.player/.PlayerActivity
adb shell am force-stop dev.shiva.flutter_tv
adb logcat -T 1 -b main -v raw -s PageMap:I >discovery-local/pages/sample1.txt &
reader=$!
sleep 1
adb shell am start -W -n dev.shiva.flutter_tv/.MainActivity --ez measurePages true
sleep 15
kill "$reader"
python3 -B tools/benchmark/pages.py --first-only discovery-local/pages/probe.apk discovery-local/pages/sample1.txt
```

Check that the first record starts with app_process32 on this firmware. Discard truncated or repeated captures. Remove `--first-only` for all three snapshots. The second and third waits are relative to completion of the preceding scan. Use the exact probe APK for analysis. The parser reads ZIP local headers to map file offsets to uncompressed libraries. The [startup study](../../docs/benchmarks/startup.md) uses only first-display snapshots.

## Isolate the cost of the Flutter UI

Use the hi352l setup above. This study runs a separate ARMv7 release package with **no Home filter**. It starts with an empty Android activity, then adds Flutter, text and backdrop, dashboard, icons and navigation, and the live status bar. The extra G activity changes only the Android host window acceleration setting for the rendering experiment. T runs TV Launcher 1.6.3 with seven pinned apps. Installing T can reset Home. Record and restore your original Home choice. Only use the temporary package name if it is unused on your TV.

From a clean repository with a configured Android SDK and Flutter Gradle wrapper, run the following. The generator copies local build files under ignored storage. Do not publish that directory. For the recorded matrix use the launcher sources at 90a55ce with the current benchmark tools.

```sh
out=discovery-local/matrix
python3 tools/benchmark/matrix.py "$out/app"
(cd "$out/app" && flutter build apk --release --target-platform android-arm --split-debug-info=../symbols)
adb install "$out/app/build/app/outputs/flutter-apk/app-release.apk"
adb shell cmd package compile -m speed -f dev.shiva.tvstudy
adb shell cmd package compile -m speed -f com.tvlauncher
sh tools/benchmark/prepare.sh
adb shell sh -s -- A B C D E F G T <tools/benchmark/matrix.sh >"$out/r1.log"
adb shell sh -s -- T G F E D C B A <tools/benchmark/matrix.sh >"$out/r2.log"
adb shell sh -s -- D A F T B E C G <tools/benchmark/matrix.sh >"$out/r3.log"
cat "$out"/r[123].log | python3 -B tools/benchmark/matrix_report.py >"$out/results.csv"
```

After the study, remove the temporary package and helper.

```sh
adb uninstall dev.shiva.tvstudy
adb shell rm -f /data/local/tmp/flutter-tv-bench.jar
```

Remove TV Launcher only if it was installed specifically for the test. Recheck the original Home handler. Keep raw logs and screenshots local.
