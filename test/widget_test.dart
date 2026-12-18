import 'dart:async';

import 'package:flutter/services.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:flutter_tv/apps.dart';
import 'package:flutter_tv/dashboard.dart' show Dashboard;
import 'package:flutter_tv/main.dart';
import 'package:flutter_tv/navigation/tv_grid.dart';

class FakeApps implements AppCatalog {
  List<AppEntry> entries = [];
  final launched = <String>[];
  final requested = <String>[];
  bool failList = false;
  bool failLaunch = false;

  @override
  Future<List<AppEntry>> list() async {
    if (failList) throw StateError('unavailable');
    return entries;
  }

  @override
  Future<Uint8List?> icon(String id) async {
    requested.add(id);
    return null;
  }

  @override
  Future<void> launch(String id) async {
    if (failLaunch) throw StateError('unavailable');
    launched.add(id);
  }
}

class DelayedApps extends FakeApps {
  final ready = Completer<List<AppEntry>>();

  @override
  Future<List<AppEntry>> list() => ready.future;
}

void main() {
  setUp(() {
    TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger
        .setMockMethodCallHandler(
          const MethodChannel('dev.shiva.flutter_tv/services'),
          (call) async => call.method == 'isHome' ? false : null,
        );
  });

  const right = LogicalKeyboardKey.arrowRight;
  const down = LogicalKeyboardKey.arrowDown;
  const left = LogicalKeyboardKey.arrowLeft;
  const up = LogicalKeyboardKey.arrowUp;

  Future<void> press(WidgetTester tester, LogicalKeyboardKey key) async {
    await tester.sendKeyEvent(key);
    await tester.pumpAndSettle();
  }

  void focused<T extends Object>(WidgetTester tester, T id) {
    final tile = tester.widget<Focus>(find.byKey(ValueKey(id)));
    expect(tile.focusNode!.hasPrimaryFocus, isTrue, reason: 'Expected $id');
  }

  testWidgets('home queries independent settings during slow app discovery', (
    tester,
  ) async {
    final apps = DelayedApps();
    final calls = <String>[];
    tester.binding.defaultBinaryMessenger.setMockMethodCallHandler(
      const MethodChannel('dev.shiva.flutter_tv/services'),
      (call) async {
        calls.add(call.method);
        if (call.method == 'isHome') return true;
        if (call.method == 'favorites') return ['id'];
        return null;
      },
    );
    await tester.pumpWidget(FlutterTV(apps: apps));
    expect(calls, containsAll(['isHome', 'favorites']));
    expect(find.text('Loading apps…'), findsOneWidget);
    apps.ready.complete([const AppEntry('id', 'Weather')]);
    await tester.pumpAndSettle();
    expect(find.byKey(const ValueKey('pin:id')), findsOneWidget);
    focused(tester, 'local:controls');
    await tester.pumpWidget(const SizedBox.shrink());
  });

  testWidgets(
    'home requests one installed icon and opens Binge Watch directly',
    (tester) async {
      const movie = 'dev.shiva.player/MainActivity';
      final apps = FakeApps()..entries = [const AppEntry(movie, 'Binge Watch')];
      await tester.pumpWidget(FlutterTV(apps: apps));
      await tester.pumpAndSettle();
      focused(tester, movie);
      expect(find.byType(Image), findsNothing);
      expect(apps.requested, [movie]);
      await press(tester, LogicalKeyboardKey.enter);
      expect(apps.launched, [movie]);
    },
  );

  testWidgets('rail, carousel and favorite rows return focus predictably', (
    tester,
  ) async {
    const video = 'com.google.android.youtube.tv/Play';
    final apps = FakeApps()
      ..entries = [
        const AppEntry(video, 'YouTube'),
        const AppEntry('id', 'Weather'),
      ];
    await tester.pumpWidget(FlutterTV(apps: apps));
    await tester.pumpAndSettle();
    focused(tester, video);
    await press(tester, left);
    focused(tester, 'rail:local:library');
    await press(tester, down);
    focused(tester, 'rail:local:controls');
    await press(tester, right);
    focused(tester, video);
    await press(tester, down);
    await press(tester, right);
    focused(tester, 'pin:id');
    await press(tester, LogicalKeyboardKey.select);
    expect(apps.launched, ['id']);
    await press(tester, up);
    focused(tester, video);
    await press(tester, right);
    await tester.binding.handlePopRoute();
    await tester.pumpAndSettle();
    focused(tester, video);
    await press(tester, left);
    await press(tester, LogicalKeyboardKey.select);
    focused(tester, 'local:controls');
    await tester.binding.handlePopRoute();
    await tester.pumpAndSettle();
    focused(tester, video);
  });

  testWidgets('carousel reveals final poster and Back resets it', (
    tester,
  ) async {
    final apps = FakeApps()
      ..entries = [
        const AppEntry('com.google.android.youtube.tv/Play', 'YouTube'),
        const AppEntry('org.videolan.vlc/Play', 'VLC'),
        const AppEntry('com.android.vending/Play', 'Play Store'),
        const AppEntry('com.phlox.tvwebbrowser/Play', 'TV Bro'),
      ];
    await tester.pumpWidget(FlutterTV(apps: apps));
    await tester.pumpAndSettle();
    for (var i = 0; i < 7; i++) {
      await press(tester, right);
    }
    focused(tester, 'local:library');
    expect(
      tester.getRect(find.byKey(const ValueKey('local:library'))).right,
      lessThan(800),
    );
    await tester.binding.handlePopRoute();
    await tester.pumpAndSettle();
    focused(tester, 'com.google.android.youtube.tv/Play');
  });

  testWidgets('favorites are editable and saved by stable ID', (tester) async {
    const channel = MethodChannel('dev.shiva.flutter_tv/services');
    List<String>? saved;
    tester.binding.defaultBinaryMessenger.setMockMethodCallHandler(channel, (
      call,
    ) async {
      if (call.method == 'favorites') return ['missing', 'id'];
      if (call.method == 'saveFavorites') {
        saved = List<String>.from(call.arguments as List);
      }
      return null;
    });
    final apps = FakeApps()..entries = [const AppEntry('id', 'Weather')];
    await tester.pumpWidget(FlutterTV(apps: apps));
    await tester.pumpAndSettle();
    await press(tester, down);
    focused(tester, 'pin:id');
    await press(tester, right);
    await press(tester, LogicalKeyboardKey.enter);
    await press(tester, right);
    await press(tester, LogicalKeyboardKey.enter);
    expect(saved, isEmpty);
    await tester.binding.handlePopRoute();
    await tester.pumpAndSettle();
    await press(tester, down);
    focused(tester, 'pin:local:edit');
    expect(apps.launched, isEmpty);
  });

  testWidgets(
    'Cast screen routes both receiver choices to installed activities',
    (tester) async {
      const android = 'com.hisilicon.miracast/Receiver';
      const ios = 'com.nero.swiftlink.mirror.tv/Receiver';
      final apps = FakeApps()
        ..entries = [
          const AppEntry(android, 'Miracast'),
          const AppEntry(ios, '1001 TVs'),
        ];
      await tester.pumpWidget(FlutterTV(apps: apps));
      await tester.pumpAndSettle();
      focused(tester, 'local:cast');
      await press(tester, LogicalKeyboardKey.select);
      expect(find.text('IPHONE + ANDROID'), findsOneWidget);
      await press(tester, LogicalKeyboardKey.select);
      await press(tester, right);
      await press(tester, LogicalKeyboardKey.select);
      expect(apps.launched, [android, ios]);
      await tester.binding.handlePopRoute();
      await tester.pumpAndSettle();
      focused(tester, 'local:cast');
    },
  );

  testWidgets('720p launcher omits the Landscapes gallery', (tester) async {
    await tester.binding.setSurfaceSize(const Size(1280, 720));
    addTearDown(() => tester.binding.setSurfaceSize(null));
    await tester.pumpWidget(FlutterTV(apps: FakeApps()));
    await tester.pumpAndSettle();
    expect(find.text('Landscapes'), findsNothing);
    focused(tester, 'local:controls');
  });

  testWidgets(
    'windowed home loads visible icons and launches a stable activity',
    (tester) async {
      final apps = FakeApps()
        ..entries = [
          for (int i = 0; i < 19; i++)
            AppEntry('id$i', 'App ${i.toString().padLeft(2, '0')}'),
          const AppEntry('tv', 'Zed', tv: true),
        ];
      await tester.pumpWidget(FlutterTV(apps: apps));
      await tester.pumpAndSettle();
      focused(tester, 'local:controls');
      expect(apps.requested, isEmpty);
      await press(tester, left);
      await press(tester, LogicalKeyboardKey.enter);
      focused(tester, 'local:controls');
      expect(apps.requested.length, 9);
      await press(tester, down);
      await press(tester, down);
      focused(tester, 'id8');
      expect(apps.requested.length, 14);
      await press(tester, down);
      await press(tester, right);
      focused(tester, 'id14');
      await press(tester, LogicalKeyboardKey.enter);
      expect(apps.launched, ['id14']);
      apps.entries.removeAt(0);
      tester.binding.handleAppLifecycleStateChanged(AppLifecycleState.inactive);
      tester.binding.handleAppLifecycleStateChanged(AppLifecycleState.resumed);
      await tester.pumpAndSettle();
      focused(tester, 'id14');
      for (final key in [up, up, up]) {
        await press(tester, key);
      }
      focused(tester, 'local:controls');
      expect(apps.requested.length, 20);
      expect(apps.requested.toSet().length, 20);
    },
  );

  testWidgets(
    'resume ignores enumeration order but refreshes names and TV priority',
    (tester) async {
      final apps = FakeApps()
        ..entries = [
          const AppEntry('b', 'Beta'),
          const AppEntry('a', 'alpha'),
          const AppEntry('com.vstv.mercurytransit/Hidden', 'Hidden'),
        ];
      await tester.pumpWidget(FlutterTV(apps: apps));
      await tester.pumpAndSettle();
      Dashboard dashboard() => tester.widget<Dashboard>(find.byType(Dashboard));
      Future<void> resume() async {
        tester.binding.handleAppLifecycleStateChanged(
          AppLifecycleState.inactive,
        );
        tester.binding.handleAppLifecycleStateChanged(
          AppLifecycleState.resumed,
        );
        await tester.pumpAndSettle();
      }

      final before = dashboard().entries;
      expect(before.keys, ['local:controls', 'a', 'b']);
      apps.entries = apps.entries.reversed.toList();
      await resume();
      expect(dashboard().entries, same(before));
      apps.entries = [
        const AppEntry('a', 'alpha'),
        const AppEntry('b', 'Zulu', tv: true),
      ];
      await resume();
      expect(dashboard().entries.keys, ['local:controls', 'b', 'a']);
      expect(dashboard().entries['b']!.label, 'Zulu');
    },
  );

  testWidgets('an updated package reloads only its changed icon', (
    tester,
  ) async {
    const video = 'dev.shiva.player/Main';
    const other = 'com.google.android.youtube.tv/Main';
    final apps = FakeApps()
      ..entries = [
        const AppEntry(video, 'Binge Watch', assetKey: 'first'),
        const AppEntry(other, 'YouTube'),
      ];
    await tester.pumpWidget(FlutterTV(apps: apps));
    await tester.pumpAndSettle();
    expect(apps.requested, [video, other]);
    apps.entries[0] = const AppEntry(video, 'Binge Watch', assetKey: 'second');
    tester.binding.handleAppLifecycleStateChanged(AppLifecycleState.inactive);
    tester.binding.handleAppLifecycleStateChanged(AppLifecycleState.resumed);
    await tester.pumpAndSettle();
    expect(apps.requested, [video, other, video]);
    focused(tester, video);
  });

  testWidgets('memory pressure drops icon references without losing focus', (
    tester,
  ) async {
    final apps = FakeApps()..entries = [const AppEntry('s', 'Settings')];
    await tester.pumpWidget(FlutterTV(apps: apps));
    await tester.pumpAndSettle();
    await press(tester, left);
    await press(tester, LogicalKeyboardKey.enter);
    expect(apps.requested, ['s']);
    tester.binding.handleMemoryPressure();
    await tester.pumpAndSettle();
    focused(tester, 'local:controls');
    await tester.binding.handlePopRoute();
    await tester.pumpAndSettle();
    await press(tester, left);
    await press(tester, LogicalKeyboardKey.enter);
    expect(apps.requested, ['s', 's']);
    focused(tester, 'local:controls');
  });

  testWidgets('the stock launcher is absent from both app lists', (
    tester,
  ) async {
    const stock = 'com.vstv.mercurytransit/com.vstv.mercurytransit.TheActivity';
    final apps = FakeApps()
      ..entries = [
        const AppEntry(stock, 'Mercury Transit', tv: true),
        const AppEntry('settings', 'Settings'),
      ];
    await tester.pumpWidget(FlutterTV(apps: apps));
    await tester.pumpAndSettle();
    expect(find.byKey(const ValueKey(stock)), findsNothing);
    await press(tester, left);
    await press(tester, LogicalKeyboardKey.enter);
    expect(find.byKey(const ValueKey(stock)), findsNothing);
    expect(find.byKey(const ValueKey('settings')), findsOneWidget);
    expect(apps.requested, isNot(contains(stock)));
  });

  testWidgets('OK retries failed listing and a failed launch keeps focus', (
    tester,
  ) async {
    final apps = FakeApps()
      ..failList = true
      ..entries = [const AppEntry('s', 'Settings')];
    await tester.pumpWidget(FlutterTV(apps: apps));
    await tester.pumpAndSettle();
    expect(find.textContaining('retry'), findsOneWidget);
    apps.failList = false;
    await press(tester, LogicalKeyboardKey.select);
    await press(tester, down);
    apps.failLaunch = true;
    await press(tester, LogicalKeyboardKey.select);
    expect(find.text('Could not open Settings'), findsOneWidget);
    focused(tester, 'pin:s');
    await tester.pump(const Duration(seconds: 5));
    expect(find.text('Could not open Settings'), findsNothing);
  });

  testWidgets('TV panel exposes supported settings and Home returns to apps', (
    tester,
  ) async {
    const channel = MethodChannel('dev.shiva.flutter_tv/services');
    final messenger = tester.binding.defaultBinaryMessenger;
    String? opened;
    messenger.setMockMethodCallHandler(channel, (call) async {
      switch (call.method) {
        case 'indicators':
          return {'ramTotal': 474, 'ramUsed': 210};
        case 'isHome':
          return true;
        case 'status':
          return {
            'actions': ['network', 'sound'],
            'network': 'Ethernet',
            'volume': 7,
            'maxVolume': 15,
            'hdmi': 0,
            'liveTv': false,
            'isHome': true,
          };
        case 'open':
          opened = call.arguments as String;
          return null;
      }
      throw MissingPluginException();
    });
    addTearDown(() => messenger.setMockMethodCallHandler(channel, null));
    await tester.pumpWidget(FlutterTV(apps: FakeApps()));
    await tester.pumpAndSettle();
    expect(find.text('RAM  210 / 474 MiB'), findsOneWidget);
    expect(find.text('Exit'), findsNothing);
    await press(tester, LogicalKeyboardKey.select);
    expect(find.text('Ethernet'), findsOneWidget);
    expect(find.text('7 / 15'), findsOneWidget);
    expect(find.text('None reported'), findsOneWidget);
    expect(find.text('About'), findsNothing);
    focused(tester, 'network');
    await press(tester, right);
    await press(tester, LogicalKeyboardKey.select);
    expect(opened, 'sound');
    await messenger.handlePlatformMessage(
      channel.name,
      channel.codec.encodeMethodCall(const MethodCall('home')),
      (_) {},
    );
    await tester.pumpAndSettle();
    focused(tester, 'local:controls');
    await tester.binding.handlePopRoute();
    await tester.pumpAndSettle();
    focused(tester, 'local:controls');
  });

  final activations = <String>[];
  Widget grid(List<String> items) => WidgetsApp(
    color: const Color(0xff000000),
    builder: (_, _) => TvGrid<String>(
      columns: 3,
      items: items,
      tileBuilder: (_, id, focused) => Text(focused ? 'selected $id' : id),
      onActivate: activations.add,
    ),
  );

  testWidgets(
    'stable IDs survive reorder and removal, incomplete row stops movement',
    (tester) async {
      await tester.pumpWidget(grid(['a', 'b', 'c', 'd']));
      await tester.pumpAndSettle();
      await press(tester, right);
      await press(tester, down);
      focused(tester, 'b');
      await tester.pumpWidget(grid(['a', 'c', 'd', 'b']));
      await tester.pumpAndSettle();
      focused(tester, 'b');
      await tester.pumpWidget(grid(['d', 'a']));
      await tester.pumpAndSettle();
      focused(tester, 'd');
      await tester.pumpWidget(grid([]));
      await tester.pumpAndSettle();
      await tester.pumpWidget(grid(['z']));
      await tester.pumpAndSettle();
      focused(tester, 'z');
    },
  );

  testWidgets('held direction throttles repeats and held OK activates once', (
    tester,
  ) async {
    await tester.pumpWidget(grid(['a', 'b', 'c']));
    await tester.pumpAndSettle();
    await tester.sendKeyDownEvent(right);
    await tester.pump();
    await tester.sendKeyRepeatEvent(right);
    await tester.pump();
    focused(tester, 'b');
    await tester.pump(const Duration(milliseconds: 150));
    await tester.sendKeyRepeatEvent(right);
    await tester.sendKeyUpEvent(right);
    await tester.pumpAndSettle();
    focused(tester, 'c');
    const ok = LogicalKeyboardKey.select;
    await tester.sendKeyDownEvent(ok);
    await tester.sendKeyRepeatEvent(ok);
    await tester.sendKeyUpEvent(ok);
    await tester.pumpAndSettle();
    expect(activations, ['c']);
  });
}
