# Build Flutter TV and Binge Watch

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

Local builds use development keys. The [published APKs](https://github.com/shiva396/flutter_tv/releases/latest) use a dedicated release key. Android requires matching signatures for in-place updates. Keep the original launcher enabled and back up app data before switching signing keys.

## Compatibility and recovery

Tested on a **Sonivision hi352l**, Android 9 / API 28, ARMv7, 1280 × 720 at 60 Hz. Android exposes about 474 MiB of RAM. For this board, add `--target-platform android-arm` to the Flutter build. Both APKs declare Android 7+ (API 24). Leanback, Wi-Fi, location and microphone hardware are optional. The universal launcher includes ARMv7, ARM64 and x86-64. Other devices, TV input services, codecs and Home selection need testing. This project runs above Android and does not replace firmware.

Try the launcher as an ordinary app first. Keep a working system launcher installed. Where supported, use Android's default Home setting to switch or revert. The [Home helper](../tools/tv-home.sh) and [backup tool](../tools/tv-backup.sh) are specific to the hi352l. Read [recovery notes](m4.md) before making changes.

The launcher keeps preferences local. Android can require location permission to expose a Wi-Fi name. The optional player sends search terms and media requests to its [providers](../native-player/README.md#sources-and-limits).
