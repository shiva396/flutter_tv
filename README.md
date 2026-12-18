<p align="center">
  <img src="docs/art/flutter-tv.svg" width="100%" alt="Flutter TV — a remote beside the dark dashboard with a mint focus ring">
</p>

<p align="center">
  <a href="#use-the-remote">Remote guide</a> ·
  <a href="#build-on-macos">Quick start</a> ·
  <a href="#choose-your-home-screen">Home &amp; recovery</a> ·
  <a href="docs/performance.md">Performance</a>
</p>

# Flutter TV

A lightweight Android TV launcher built with Flutter. Browse installed apps, open a screen receiver and check the network from the couch. Android keeps running the TV’s drivers, system services and apps.

**0.4.5 · Development build** &nbsp; / &nbsp; **ARMv7 · 720p** &nbsp; / &nbsp; **Sonivision hi352l · Android 9**

## Use the remote

Start on **All apps**. Follow the mint outline as you move between cards. Pause on a card and its icon animates once. The dashboard keeps your entry column when you move back through a wide tile.

| Button | Action |
| --- | --- |
| **D-pad** | Move between cards. Press Down at the bottom to reveal more apps. |
| **OK** | Open the focused app or control. Hold without launching twice. |
| **Back** | Jump to the top from lower rows or return from the app library. |
| **Home** | Return to the dashboard when Flutter TV is the preferred launcher. |

**TV controls** opens Android settings and shows network details, volume, the current Home app and available inputs. The header shows Wi-Fi strength, sound, date and time. To display a hidden network name, choose **TV controls → Wi-Fi name**. Android may also require location services. The launcher does not save or upload network names or addresses.

## Designed for a small memory budget

Android reports **474.5 MiB of RAM** on the test TV. The dashboard builds visible cards and a neighboring row on either side. Only the focused card plays a [local animation](assets/motion), after a 230 ms pause. Reduced motion skips it.

| Measurement on the hi352l | Observed on 0.4.2 |
| --- | ---: |
| Release APK | 13.1 MB |
| First launch after installation | 2.2 s |
| Launcher memory, sampled PSS | 36.5–42.0 MiB |
| New frames over four idle seconds | 0 |

These are [single-device observations](docs/dashboard.md). Version 0.4.5 adds indexed card positions, cache cleanup under memory pressure and fewer rebuilds on resume. See the [measurement guide](docs/performance.md) to compare releases.

## Build on macOS

Use Flutter 3.50.3 with OpenJDK 21, Android SDK platform 36 and the Android build tools. Set these variables in the terminal session used for development.

```sh
export JAVA_HOME="$(brew --prefix openjdk@21)/libexec/openjdk.jdk/Contents/Home"
export ANDROID_HOME="$HOME/Library/Android/sdk"
export PATH="$JAVA_HOME/bin:$ANDROID_HOME/platform-tools:$PATH"
flutter pub get
flutter analyze lib test
flutter test
flutter build apk --release --target-platform android-arm
```

The APK is at `build/app/outputs/flutter-apk/app-release.apk`. This local feasibility build uses the development signing key. Keep it off production distribution channels.

### Connect and install

On the same trusted network, run `adb mdns services` and look for an `_adb._tcp` entry. Alternatively, check the connected network details in TV Settings. The TV previously used port 5555. Enter its current address including the port.

```sh
printf 'TV IPv4:port > '
read -r TV
adb connect "$TV"
adb -s "$TV" shell 'getprop ro.product.model; getprop ro.build.version.sdk'
```

Verify hi352l and API 28 before installing. The following commands install or update a matching development build, launch it and report memory use.

```sh
adb -s "$TV" install -r build/app/outputs/flutter-apk/app-release.apk
adb -s "$TV" shell am start -W -n dev.shiva.flutter_tv/.MainActivity
adb -s "$TV" shell dumpsys meminfo dev.shiva.flutter_tv
adb disconnect "$TV"
```

## Choose your Home screen

Try Flutter TV as a regular app first. On the hi352l, the [Home helper](tools/tv-home.sh) checks the model and active Android user before changing the preferred launcher. Use the address from the previous step.

```sh
tools/tv-home.sh "$TV" status
tools/tv-home.sh "$TV" flutter
```

**Recovery** · To return to Mercury Transit, run `tools/tv-home.sh "$TV" stock` before uninstalling Flutter TV. The [recovery helper](docs/m4.md#restore-the-original-home) restores Mercury Transit from the installed system image if it was removed for user 0. The [backup guide](docs/m4.md#back-up-the-stock-launcher) includes verified APK checksums. The stock launcher is hidden from Flutter TV’s cards. This firmware can open the stock activity directly at startup even when Android still resolves Home to Flutter TV.

## Mirror a phone

Move right from All apps and press OK. Choose a receiver, then connect from the phone. Flutter TV opens an installed receiver and does not handle the stream itself.

- **Miracast** works with compatible Android phones. Open the receiver and choose the TV from Wireless Display or [Samsung Smart View](https://www.samsung.com/us/support/answer/ANS10001896/). Availability depends on the phone.
- **1001 TVs** supports [iPhone](https://www.1001tvs.com/ios/) and [Android](https://www.1001tvs.com/how-to-use-screen-receiver/). Use the same Wi-Fi network and install the phone app. Choose Screen Mirroring and scan the receiver code or select the TV. The provider may charge for mirroring.

Only confirm connection requests you recognize. The receiver apps control their own setup, permissions and terms. Native AirPlay and Google Cast are unverified on this firmware.

The [companion app proposal](docs/phone-mirroring.md) describes a possible future receiver and Android and iOS senders.

## Explore the project

| Area | Implementation | Field notes |
| --- | --- | --- |
| Device discovery | [Read-only checks](tools/discover.sh) | [Hardware and constraints](docs/device-discovery.md) |
| First launch | [Flutter entry point](lib/main.dart) | [M1 baseline](docs/m1.md) |
| Remote navigation | [Focus grid](lib/navigation/tv_grid.dart) | [M2 remote checks](docs/m2.md) |
| Installed apps | [Catalog](lib/apps.dart) · [Android adapter](android/app/src/main/kotlin/dev/shiva/flutter_tv/MainActivity.kt) | [M3 app launching](docs/m3.md) |
| Android integration | [TV controls](lib/tv_controls.dart) · [Native services](android/app/src/main/kotlin/dev/shiva/flutter_tv/TvServices.kt) | [M4 Home and recovery](docs/m4.md) |

<details>
<summary>Repeat hardware discovery</summary>

Use the dedicated Docker container described in the [device report](docs/device-discovery.md). Confirm the TV's IPv4 address and ADB port on your trusted network. Run from the repository root with the container running.

```sh
printf 'TV IPv4:port > '
read -r TV
docker exec -i flutter-tv-discovery sh -s -- "$TV" < tools/discover.sh
```

Approve the Mac's container key on the TV if prompted and retry if necessary. The script checks the model before collecting details and disconnects sessions it opens on normal exit. It leaves existing authorized sessions open. Review the output for missing commands and permission errors. Keep raw logs in the ignored `discovery-local/` directory because they can contain identifiers and installed app names.

This check reads configuration. It cannot establish remote key delivery, app permissions, installation success or Flutter performance.

</details>
