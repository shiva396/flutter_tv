# Contribute to Flutter TV

A good first change is a skin, a remote navigation test or a compatibility report for a second TV. Start from main on a feat/, fix/, docs/, refactor/ or chore/ branch. Keep the pull request focused and include the device, steps and validation results.

## Add a skin

Add a value to [TvSkin](lib/skins.dart) before the enum's terminating semicolon. The four opaque colors set focus, gradient start, base and end. For example, try this palette.

```dart
iris('Iris', Color(0xffdabaff), Color(0xff372653),
  Color(0xff100b1b), Color(0xff271834))
```

Preserve existing enum names because Android stores them locally. The selector automatically includes new values. Use **Up → RAM → OK → Skin**. Check focus on the rail, Quick launch, favorites and the system panel. Compare text on the selected and unselected surfaces. Keep skins asset-free and avoid idle animations. Test Back, relaunch and confirm your selection survived.

## Add a collection

Edit [collections.json](native-player/src/main/res/raw/collections.json). Use a film ID, display title, year, runtime and up to three genres. Confirm the ID against Cinemeta. Do not include media URLs, accounts, poster files or personal catalog exports. Collection entries are discovery metadata. Audio languages come from checked media.

## Run checks

Follow the [build guide](README.md#build-and-install), then run from the root.

```sh
flutter analyze lib test
flutter test
android/gradlew -p native-player lintRelease assembleRelease
sh native-player/checks/check.sh
git diff --check
```

The last player checks require Docker. They use generated media with networking disabled during tests. Live catalog audits are optional. To reproduce the walkthrough, install FFmpeg, put Flutter's own bin directory on PATH and run `sh tools/record-tour.sh`. The widget test supplies fictional TV data and does not connect to a device.

For a compatibility report include Android API level, ABI, resolution, remote behavior and any missing capabilities. Keep network names, device IDs, viewing history, private links, signing keys and captured logs out of issues and pull requests. Never include vendor APKs.
