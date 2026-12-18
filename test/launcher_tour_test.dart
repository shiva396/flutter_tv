import 'dart:io';
import 'dart:ui' as ui;

import 'package:flutter/rendering.dart';
import 'package:flutter/services.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:flutter_tv/apps.dart';
import 'package:flutter_tv/main.dart';

class _DemoApps implements AppCatalog {
  @override
  Future<List<AppEntry>> list() async => const [
    AppEntry('dev.shiva.player/Main', 'Binge Watch'),
    AppEntry('com.google.android.youtube.tv/Main', 'YouTube'),
    AppEntry('org.videolan.vlc/Main', 'VLC'),
    AppEntry('com.android.browser/Main', 'Browser'),
    AppEntry('com.android.vending/Main', 'Play Store'),
  ];
  @override
  Future<Uint8List?> icon(String id) async => null;
  @override
  Future<void> launch(String id) async {}
}

void main() {
  for (final size in const [
    Size(720, 480),
    Size(854, 480),
    Size(1024, 768),
    Size(1280, 720),
    Size(1920, 1080),
    Size(3840, 2160),
  ]) {
    testWidgets('D-pad and About without OEM services at $size', (
      tester,
    ) async {
      tester.binding.defaultBinaryMessenger.setMockMethodCallHandler(
        const MethodChannel('dev.shiva.flutter_tv/services'),
        (call) async {
          if (call.method == 'device' || call.method == 'indicators') {
            throw PlatformException(code: 'unsupported');
          }
          return null;
        },
      );
      tester.view.physicalSize = size;
      tester.view.devicePixelRatio = size.width >= 3000 ? 2 : 1;
      addTearDown(tester.view.reset);
      await tester.pumpWidget(FlutterTV(apps: _DemoApps()));
      await tester.pumpAndSettle();
      final card = FocusManager.instance.primaryFocus?.debugLabel;
      expect(card, 'dev.shiva.player/Main');
      await tester.sendKeyEvent(LogicalKeyboardKey.arrowUp);
      await tester.pumpAndSettle();
      expect(find.text('TV info'), findsOneWidget);
      await tester.sendKeyEvent(LogicalKeyboardKey.enter);
      await tester.pumpAndSettle();
      expect(find.text('About this TV'), findsOneWidget);
      expect(
        find.text('This feature is unavailable on this TV.'),
        findsOneWidget,
      );
      await tester.binding.handlePopRoute();
      await tester.pumpAndSettle();
      await tester.sendKeyEvent(LogicalKeyboardKey.arrowDown);
      await tester.pumpAndSettle();
      expect(FocusManager.instance.primaryFocus?.debugLabel, card);
      await tester.pumpWidget(const SizedBox.shrink());
    });
  }
  testWidgets(
    'remote tour opens diagnostics, changes skin and restores card focus',
    (tester) async {
      const fonts = String.fromEnvironment('DEMO_FONTS');
      if (fonts.isNotEmpty) {
        await tester.runAsync(() async {
          for (final family in ['Roboto', 'MaterialIcons']) {
            final loader = FontLoader(family);
            for (final file
                in family == 'Roboto'
                    ? ['Roboto-Regular.ttf', 'Roboto-Bold.ttf']
                    : ['MaterialIcons-Regular.otf']) {
              loader.addFont(
                File('$fonts/$file')
                    .readAsBytes()
                    .then((b) => ByteData.sublistView(b)),
              );
            }
            await loader.load();
          }
        });
      }
      tester.view.devicePixelRatio = 1;
      tester.view.physicalSize = const Size(1280, 720);
      addTearDown(tester.view.reset);
      String? skin;
      final checks = <Object?>[];
      tester.binding.defaultBinaryMessenger.setMockMethodCallHandler(
        const MethodChannel('dev.shiva.flutter_tv/services'),
        (call) async {
          switch (call.method) {
            case 'isHome':
              return true;
            case 'saveSkin':
              skin = call.arguments as String;
              return null;
            case 'check':
              checks.add(call.arguments);
              return 'Test';
            case 'indicators':
              return {
                'ramTotal': 1024,
                'ramUsed': 425,
                'network': 'Wi-Fi',
                'ssid': 'Studio',
                'bars': 4,
                'volume': 20,
                'maxVolume': 100,
              };
            case 'device':
              return {
                'Device': 'Studio TV',
                'Android': '12   ·   API 31',
                'Firmware': 'Demo',
                'Kernel': '5.10',
                'CPU': 'arm64-v8a   ·   4 cores',
                'Display mode': '1280 × 720   ·   60 Hz',
                'RAM': '599 MiB available of 1024 MiB',
                'Data storage': '5080 MiB free of 8192 MiB',
                'Audio inputs': '1',
                'Uptime': '45 min',
              };
          }
          return null;
        },
      );
      final key = GlobalKey();
      await tester.pumpWidget(
        RepaintBoundary(
          key: key,
          child: FlutterTV(apps: _DemoApps()),
        ),
      );
      int frame = 0;
      Future<void> step([LogicalKeyboardKey? button]) async {
        if (button != null) await tester.sendKeyEvent(button);
        await tester.pumpAndSettle();
        if (fonts.isEmpty) return;
        final boundary =
            key.currentContext!.findRenderObject()! as RenderRepaintBoundary;
        await tester.runAsync(() async {
          final image = await boundary.toImage();
          final data = await image.toByteData(format: ui.ImageByteFormat.png);
          await File('discovery-local/tour${frame++}.png')
              .writeAsBytes(data!.buffer.asUint8List());
          image.dispose();
        });
      }

      const down = LogicalKeyboardKey.arrowDown;
      const up = LogicalKeyboardKey.arrowUp;
      const ok = LogicalKeyboardKey.select;
      await step();
      await step(LogicalKeyboardKey.arrowRight);
      await step(down);
      await step(up);
      await step(up);
      await step(ok);
      expect(find.text('About this TV'), findsOneWidget);
      expect(find.text('Studio TV'), findsOneWidget);
      for (int i = 0; i < 3; i++) {
        await step(down);
      }
      await step(ok);
      expect(skin, 'orbit');
      expect(checks, isEmpty);
      await tester.binding.handlePopRoute();
      await step();
      await step(down);
      expect(
        FocusManager.instance.primaryFocus?.debugLabel,
        'com.google.android.youtube.tv/Main',
      );
      await tester.pumpWidget(const SizedBox.shrink());
    },
  );
}
