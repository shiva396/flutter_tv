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

**0.6.3 · Development build** &nbsp; / &nbsp; **ARMv7 · 720p** &nbsp; / &nbsp; **Sonivision hi352l · Android 9**

## Binge Watch

[Build the optional native player](native-player/README.md) to put **Binge Watch** first in Quick launch. Search across open films, browse classics and resume playback from the couch. The player runs separately from Flutter TV so the launcher does not load a video engine.

## Use the remote

Home starts on the first available shortcut. **All apps** is at the far right of Quick launch and at the top of the left rail. The focused card grows and has a mint outline. Move left from the first card to reach the shortcut rail.

**My favorites** holds up to five shortcuts. Select the pencil to edit the row. Press OK on an app to add or remove it, then Back to finish. Stars identify pinned apps in the editor. The TV stores your choices locally.

| Button | Action |
| --- | --- |
| **D-pad** | Left and Right move between cards. Down opens the favorites row. Up returns to your last card. |
| **OK** | Open the focused app or control. Hold without launching twice. |
| **Back** | Return to the first shortcut from the carousel, favorites or app library. |
| **Home** | Return to the dashboard when Flutter TV is the preferred launcher. |

**TV controls** opens Android settings and shows network details, volume, the current Home app and available inputs. The header shows system RAM used and total in MiB, Wi-Fi strength, sound, date and time. To display a hidden network name, choose **TV controls → Wi-Fi name**. Android may also require location services. The launcher does not save or upload network names or addresses.

## Designed for a small memory budget

Android reports **474.5 MiB of RAM** on the test TV. The dashboard uses a dark green gradient, built-in symbols and small icons supplied by Android. Favorites use text labels. The launcher bundles no wallpaper, poster images or animation files.

The 0.6.3 ARMv7 APK is 12.06 MB. [On-device samples](docs/performance.md#launcher-061) varied with system load. See the [measurement guide](docs/performance.md) to compare releases.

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

Select **Cast screen** in the carousel or use the cast icon in the left rail. Choose a receiver, then connect from the phone. Flutter TV opens an installed receiver and does not handle the stream itself.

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
