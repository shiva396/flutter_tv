<div align="center">

# Flutter TV

**A home screen for Android TVs, built around the D-pad.**

[![Download Flutter TV 0.7.0 APK](https://img.shields.io/badge/Download_Flutter_TV-0.7.0_APK-76f0cf?style=for-the-badge&logo=android&logoColor=white)](https://github.com/shiva396/flutter_tv/releases/download/v0.7.0/Flutter-TV.apk)
[![Download Binge Watch 0.15 APK](https://img.shields.io/badge/Download_Binge_Watch-0.15_APK-ff4662?style=for-the-badge&logo=android&logoColor=white)](https://github.com/shiva396/flutter_tv/releases/download/v0.7.0/Binge-Watch.apk)

**Android 7+** · Universal launcher (40 MiB) · Optional standalone player (90 KiB)

[Release notes](https://github.com/shiva396/flutter_tv/releases/tag/v0.7.0) · [Verify downloads](https://github.com/shiva396/flutter_tv/releases/download/v0.7.0/SHA256SUMS) · [MIT license](LICENSE)

[Install with USB](docs/install.md) · [Build from source](#build-and-install) · [Binge Watch](#binge-watch) · [Skins](#skins) · [Benchmarks](docs/benchmarks/hi352l.md) · [Contribute](CONTRIBUTING.md) · [Roadmap](docs/roadmap.md)

<img src="docs/art/remote.gif" width="896" alt="Using the D-pad to browse apps, open About this TV from RAM and switch the home screen from Canopy to Orbit">

[Watch the 720p walkthrough](docs/art/remote.mp4) · [Reproduce the tour](tools/record-tour.sh)

</div>

The walkthrough uses the actual Flutter interface with sample apps and fictional device readings. On a TV, Android supplies installed app icons and system information.

## Binge Watch

Install the [companion player](native-player/README.md) and it appears first in Quick Launch. Both apps work independently. The launcher never loads the player engine.

- **Discover** 51 films in seven collections, from space exploration and technology to romance and documentaries. Search movies and series with a floating keyboard. Use Movies, Series, Genres and Audio to narrow the local catalog.
- **Preview** runtime, genres and known audio languages on focus. Hold OK to save a title to My list. Choose a show to browse available seasons.
- **Play** compatible files with Android's native player. OK reveals centered playback controls with ten-second skips. Audio, subtitles and settings sit on the right. Publisher videos use the YouTube player separately.

The included [collections](native-player/src/main/res/raw/collections.json) contain title metadata. **Find sources** means a title needs a provider match. A film appearing in search does not guarantee a stream, HD, a particular dub or subtitles. No films, private media lists or credentials ship in the repository. Use media you have permission to play.

## Use the remote

| From | Action |
| --- | --- |
| Quick Launch | Move left or right. Move left from the first tile for the shortcut rail. All apps is also at the far right. |
| Favorites | Press Down from Quick Launch. Select the pencil to pin up to five apps. Back finishes editing. |
| RAM | Press Up from Quick Launch, then OK for About this TV. Down restores your previous card. |
| TV controls | Inspect network and input details or open supported Android settings. Casting requires a compatible installed receiver. |
| Back / Home | Return toward the first card. Android routes Home to the preferred launcher where supported. |

### About this TV

Read Android's model, build, kernel, CPU, display mode, usable RAM, free data storage, audio input count and uptime. **Refresh** takes another snapshot. **Speaker** plays a short tone at the existing media volume. **Microphone** requests permission only when selected. Select it again after granting permission to measure a two-second peak locally. No audio file is saved. Some remote microphones only work with the system assistant.

### Skins

Choose **Up → RAM → OK → Skin** and press OK to cycle. Changes persist on the TV.

| Canopy | Orbit | Ember |
| --- | --- | --- |
| Evergreen and mint | Midnight and ice blue | Plum and apricot |
| Default | Cool contrast | Warm contrast |

All three use the same focus model and lightweight gradients. [Add your own palette](CONTRIBUTING.md#add-a-skin) without adding a dependency or wallpaper.

## Build and install

Start with Flutter 3.50.3, JDK 21, Android SDK platform tools and the SDK platforms required by Flutter and the player (37.2). Select an authorized Android TV with ADB. On a fresh checkout, build Flutter first to generate the Android Gradle wrapper.

```sh
flutter doctor
flutter pub get
flutter test
flutter build apk --release
adb devices
adb install -r build/app/outputs/flutter-apk/app-release.apk
adb shell am start -n dev.shiva.flutter_tv/.MainActivity
```

For the optional player, run these from the repository root with the Android SDK on your path and ANDROID_HOME set.

```sh
android/gradlew -p native-player lintRelease assembleRelease
adb install -r native-player/build/outputs/apk/release/NativePlayer-release.apk
adb shell am start -n dev.shiva.player/.PlayerActivity
```

Local builds use development keys. The APKs linked at the top use a dedicated release key. Android requires matching signatures for in-place updates. Keep the original launcher enabled and back up app data before switching signing keys.

## Compatibility and recovery

Tested on a **Sonivision hi352l**, Android 9 / API 28, ARMv7, 1280 × 720 at 60 Hz. Android exposes about 474 MiB of RAM. For this board, add `--target-platform android-arm` to the Flutter build. Both APKs declare Android 7+ (API 24). Leanback, Wi-Fi, location and microphone hardware are optional. The universal launcher includes ARMv7, ARM64 and x86-64. Other devices, TV input services, codecs and Home selection need testing. This project runs above Android and does not replace firmware.

Try the launcher as an ordinary app first. Keep a working system launcher installed. Where supported, use Android's default Home setting to switch or revert. The [Home helper](tools/tv-home.sh) and [backup tool](tools/tv-backup.sh) are specific to the hi352l. Read [recovery notes](docs/m4.md) before making changes.

The launcher keeps preferences local. Android can require location permission to expose a Wi-Fi name. The optional player sends search terms and media requests to its [providers](native-player/README.md#sources-and-limits).

## Explore

[Architecture and device discovery](docs/device-discovery.md) · [Release checks](docs/release-audit.md) · [Launcher comparison](docs/comparison.md) · [Performance](docs/performance.md) · [LG webOS comparison](docs/webos-comparison.md) · [Contribution guide](CONTRIBUTING.md)

Original project code is available under the [MIT License](LICENSE). Third-party services, artwork, trademarks and media retain their own terms.
