# flutter_tv

A remote-first Flutter shell for Android televisions. Android retains control of drivers, system services and installed apps.

## Home screen

Start on **All apps** and press OK to browse the full library. Press Right for **TV controls** or Down for the bottom row. A dark outline marks the selected card. Back returns from the library to the dashboard. Home returns to the dashboard when Android has selected Flutter TV as its Home app.

The dashboard prioritizes Prime Video, YouTube, Play Store, VLC and Netflix when installed. Other launchable activities fill vacant shortcuts. Landscapes opens the local gallery. Shortcut choices are fixed for this build.

## M4 · Android Home and TV controls

Flutter TV can handle Android Home. The blue card opens TV controls with connection, media volume, current Home app and input availability. The panel refreshes on resume or when you choose Refresh. Network, Sound, Settings and About open native Android screens when available. See [device checks and limitations](docs/m4.md).

### Restore the original launcher

From this repository on the Mac, set `TV` to the current TV address and port on a trusted network. The helper connects with ADB when necessary. It checks the model, current user and HOME candidates before selecting a launcher. Keep Mercury Transit installed and enabled as the recovery path.

```sh
TV=192.0.2.1:5555  # Replace with your TV address
tools/tv-home.sh "$TV" status
tools/tv-home.sh "$TV" stock
```

To select Flutter TV again, run `tools/tv-home.sh "$TV" flutter`. Each selection changes Android's preferred launcher for user 0 and opens the HOME intent. The Mercury Transit tile opens the original menu without changing that preference.

## M3 · App launcher

Open Flutter TV from the existing launcher. Use the D-pad to move through installed apps and OK to launch the highlighted activity. The next row appears when focus crosses the bottom edge. Android handles Back in the launched app. The grid keeps its focus while the Flutter activity survives. The Landscapes tile opens the built-in M2 gallery.

- [Home screen](lib/main.dart) displays TV apps first, followed by other launchable activities.
- [App catalog](lib/apps.dart) isolates Flutter from the [Android adapter](android/app/src/main/kotlin/dev/shiva/flutter_tv/MainActivity.kt).
- [M3 validation](docs/m3.md) records device checks and current limits.

## M2 · Remote navigation

Use the D-pad to move through the two rows of landscapes. A mint outline marks the focused tile. Press OK to open a scene, then Back to return to the same tile. Back from the gallery grid returns to the app list. The M2 release predated Home integration.

- [Navigation grid](lib/navigation/tv_grid.dart) handles focus, key repeats and activation.
- [Gallery](lib/gallery.dart) demonstrates the grid and uses the Flutter navigator for Back.
- [Device validation](docs/m2.md) covers the M2 release.
- [M1 baseline](docs/m1.md) records the initial hardware and physical remote checks.

### Build on this Mac

Use Flutter 3.50.3 with OpenJDK 21, Android SDK platform 36 and the Android build tools. Set these variables in the terminal session used for development.

```sh
export JAVA_HOME="$(brew --prefix openjdk@21)/libexec/openjdk.jdk/Contents/Home"
export ANDROID_HOME="$HOME/Library/Android/sdk"
export PATH="$JAVA_HOME/bin:$ANDROID_HOME/platform-tools:$PATH"
flutter pub get
flutter analyze
flutter test
flutter build apk --release --target-platform android-arm
```

The APK is at `build/app/outputs/flutter-apk/app-release.apk`. This local feasibility build uses the development signing key. Keep it off production distribution channels.

### Find the TV and set `TV`

On the same trusted network, run `adb mdns services` and look for an `_adb._tcp` entry. Alternatively, check the connected network details in TV Settings. The TV previously used port 5555. Enter its current address including the port.

```sh
printf 'TV IPv4:port > '
read -r TV
adb connect "$TV"
adb -s "$TV" shell 'getprop ro.product.model; getprop ro.build.version.sdk'
```

Verify hi352l and API 28 before installing. For a first install and timed launch use the following commands. To update the existing development build, use `install -r` in place of `install`.

```sh
adb -s "$TV" install build/app/outputs/flutter-apk/app-release.apk
adb -s "$TV" shell am start -W -n dev.shiva.flutter_tv/.MainActivity
adb -s "$TV" shell dumpsys meminfo dev.shiva.flutter_tv
adb disconnect "$TV"
```

## Phase 0

The [device report and architecture proposal](docs/device-discovery.md) cover the Sonivision hi352l. M1 established that Flutter runs on its 32-bit, low-memory system.

## Repeat discovery

Use the dedicated Docker container described in the report. Confirm the TV's IPv4 address and ADB port on your trusted network. Run from the repository root with the container running.

```sh
printf 'TV IPv4:port > '
read -r TV
docker exec -i flutter-tv-discovery sh -s -- "$TV" < tools/discover.sh
```

Approve the Mac's container key on the TV if prompted and retry if necessary. The script checks the model before collecting details and disconnects sessions it opens on normal exit. It leaves existing authorized sessions open. Review the output for missing commands and permission errors. Keep raw logs in the ignored `discovery-local/` directory because they can contain identifiers and installed app names.

This check reads configuration. It cannot establish remote key delivery, app permissions, installation success or Flutter performance.
