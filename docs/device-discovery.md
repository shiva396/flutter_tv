# Sonivision hi352l device discovery

18 December 2026 · Phase 0 · Read-only inspection

**Target the first feasibility test at API 28, 32-bit ARM and 720p.** The largest risks are memory pressure and renderer compatibility. Keep the existing launcher as the recovery path until both have been measured on this TV.

The M1 connection confirmed model hi352l, device Hi3751V350, SDK 28, 32-bit ARM ABIs and the original HOME handler. The detailed observations below are from Phase 0.

## Device evidence

The owner reported Android 11, 2 GB RAM and 16 GB storage. The running system exposes different limits. These observations describe what software can use, without establishing the physical RAM fitted, native panel resolution or retail product identity.

| Area | Observed on the TV | Evidence |
| --- | --- | --- |
| Identity | Model hi352l, manufacturer Hisilicon, brand field HiDPT HiDPT, board bigfish, device Hi3751V350 | Android properties |
| Firmware | Android 9, SDK 28, userdebug, patch property 2019-11-05 | Build properties and version 9 package installer |
| Kernel and CPU | 4.9.127_s5 armv7l, four CPUs present, ARM part 0xd03, NEON | uname, /proc/cpuinfo, CPU present mask |
| App ABIs | armeabi-v7a, armeabi only | ro.product.cpu.abilist |
| Memory | 485,884 KiB total (474.5 MiB), 245,896 KiB available at sample time, 300,996 KiB zram swap | /proc/meminfo and /proc/swaps |
| Memory pressure | Low-RAM flag true, status critical in one sample, Dalvik heap property 160m | getprop and dumpsys meminfo |
| Storage | mmcblk0 exposes 15,147,008 sectors of 512 bytes (7.22 GiB). /data reports 4.3G total and 3.0G available | sysfs, /proc/partitions and df |
| Display | One Android mode, 1280 × 720 at 60 Hz, 160 dpi. HDR support undetermined | wm and dumpsys display |
| Graphics | Mali-450 MP, OpenGL ES 2.0, no Vulkan feature advertised | SurfaceFlinger and pm list features |

The display build ID is `Hi3751V352E_16BIT_DMO-userdebug 9 PPR1.180610.011 eng.lirong.20240222.105832 dev-keys`. The fingerprint instead names Google shamu and Android 7.1.1. Treat firmware metadata as inconsistent. Check API availability at runtime and verify actual execution in M1. Available memory fluctuates and is not an app budget.

## Home, apps and services

- Android resolves MAIN + HOME to `com.vstv.mercurytransit/.TheActivity`, an updated system app (1.0.8078). The other candidate is `com.vstv.fallbackhome/.FallbackHome`. Package Manager lists a home selection command. Third-party HOME selection, persistence and hardware Home routing remain untested.
- MAIN returned 8 Leanback entries and 18 regular launcher entries. Netflix and Settings appeared only in the regular list. Query both categories, prefer the TV entry for duplicates and retain distinct activities. Shell visibility may exceed what an ordinary APK sees.
- Package Manager exposes installation commands, automatic install location and eight third-party packages. The current user's effective restrictions showed only `no_safe_boot`. APK installation was not attempted. Installer availability does not establish sideload permission.
- Advertised features include television, Leanback, Leanback-only and live TV. The standard `tv_input` service listed only VLC's preview service. Its hardware and HDMI lists were empty. No HDMI control service appeared by name. This snapshot cannot establish whether physical ports are accessible to an app.
- Vendor services include `hitvservice` (com.hisilicon.android.tv.ITvService), `hirmservice` and `hiaoservice`. Standard input, audio, display, package and power services were present. Vendor permissions and callable APIs remain unknown. No private service calls were made.

## Remote

Input devices included Hi keyboard, Hi Keypad, Hi mouse, qwerty and Logitech USB devices. Android associates Hi keyboard with `/vendor/usr/keylayout/Vendor_0001_Product_0001.kl`.

| Scan codes | Android mapping |
| --- | --- |
| 103, 108, 105, 106 | Up, Down, Left, Right |
| 28, 353 | D-pad center |
| 158 | Back |
| 102, 172 | Home |
| 113, 114, 115 | Mute, volume down, volume up |

Live directional capture returned no matching events and the input dispatcher showed no new key events during the check. The mappings above are configuration evidence only. Repeat with the physical remote during M1 and verify delivery to Flutter before designing repeat handling.

## Proposed architecture for review

1. **M1 feasibility gate.** Start with a standalone Leanback activity and one Flutter engine. Keep HOME out of the manifest. Check the chosen Flutter build for API 28, armeabi-v7a and actual GLES 2 rendering on the device. Measure a release build's cold start, process PSS, frame times against 16.7 ms at 60 Hz, and survival after launching another app and returning. Record idle system memory before and after. Revisit the renderer or SDK choice if this fails.
2. **M2 input.** Use Flutter Focus, Shortcuts and Actions for directional movement, selection and Back. Restore focus by stable item ID. Test repeats, grid edges, and returning from other apps. Leave Home, volume and power with Android.
3. **M3 shell UI.** Build lazy rows with bounded, display-sized icon caching. Keep navigation and rendering in Dart. Start with one small Kotlin adapter over a MethodChannel for listing and launching activities through PackageManager and explicit intents. Test package visibility and preserve access to regular apps. Defer default HOME registration to a separate decision with a tested recovery path.
4. **M4 TV integration.** Probe public TvInputManager capabilities from an ordinary app. Offer input switching only for verified sources. Keep OEM integration separate until supported access is established. Avoid background services and private Binder dependencies in the prototype.

## Repeating the inspection

The initial Mac ADB handshake identified the model. Subsequent inspection ran in the dedicated OrbStack Docker container `flutter-tv-discovery` (Debian bookworm-slim ARM64, ADB 1.0.41 / 29.0.6-debian) without host mounts. The TV accepted a direct LAN connection as UID 2000 (shell). ADB authentication policy was not verified. Use a trusted network and disconnect after discovery.

From the Mac, restart the existing container with `docker start flutter-tv-discovery`. If the container no longer exists, recreate it instead with the following commands. A new container may require fresh authorization.

```sh
docker run -d --platform linux/arm64 --name flutter-tv-discovery \
  --security-opt no-new-privileges debian:bookworm-slim sleep infinity
docker exec flutter-tv-discovery sh -c 'apt-get update && apt-get install -y --no-install-recommends adb'
```

Open the shell with `docker exec -it flutter-tv-discovery sh`. Inside, set `TV` to the confirmed TV address including port 5555. Check the model before continuing.

```sh
adb connect "$TV"
adb devices -l
adb -s "$TV" shell 'getprop ro.product.model; getprop ro.build.version.sdk; getprop ro.product.cpu.abilist'
adb -s "$TV" shell 'uname -rm; head /proc/meminfo; df -h /data; wm size; wm density'
adb -s "$TV" shell 'pm list features; service list; dumpsys tv_input'
adb -s "$TV" shell 'cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME'
adb -s "$TV" shell 'for c in HOME LEANBACK_LAUNCHER LAUNCHER; do cmd package query-activities --components -a android.intent.action.MAIN -c android.intent.category.$c; done'
adb disconnect "$TV"
```

No APK was installed, keys injected, settings changed, launcher replaced or firmware modified.

## Mac toolchain check

On 18 December 2026 the Apple Silicon Mac had Flutter stable 3.50.3 and Dart 3.14.3. The local Flutter Gradle plugin sets a default minimum API of 24 in `FlutterExtension.kt` and lists `armeabi-v7a` in `FlutterPluginConstants.kt`. These settings allow an M1 build attempt for the reported runtime. Renderer compatibility still needs a physical test.

ADB 1.0.41 was verified in the existing discovery container. The Mac had no ADB on PATH or SDK at the default location. Use the [scripted inspection](../README.md#repeat-discovery) for Phase 0. Configure the Android build SDK before M1.
