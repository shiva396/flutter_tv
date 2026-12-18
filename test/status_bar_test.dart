import 'package:flutter/services.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:flutter_tv/status_bar.dart';
import 'package:flutter_tv/tv_controls.dart';

void main() {
  const channel = MethodChannel('dev.shiva.flutter_tv/services');
  testWidgets(
    'name truncates, muted and offline status refresh without a permission prompt',
    (tester) async {
      final calls = <String>[];
      const name = 'Long network name used to test ellipsis';
      var info = <String, dynamic>{
        'network': 'Wi-Fi',
        'volume': 6,
        'maxVolume': 100,
        'bars': 3,
        'ssid': name,
      };
      tester.binding.defaultBinaryMessenger.setMockMethodCallHandler(channel, (
        call,
      ) async {
        calls.add(call.method);
        return info;
      });
      await tester.pumpWidget(
        const Directionality(
          textDirection: TextDirection.ltr,
          child: Center(child: StatusBar()),
        ),
      );
      await tester.pumpAndSettle();
      expect(
        tester.widget<Text>(find.text(name)).overflow,
        TextOverflow.ellipsis,
      );
      expect(find.text('6%'), findsOneWidget);
      info = {...info, 'volume': 9};
      await tester.sendKeyEvent(LogicalKeyboardKey.audioVolumeUp);
      await tester.pump(const Duration(milliseconds: 200));
      await tester.pumpAndSettle();
      expect(find.text('9%'), findsOneWidget);
      info = {'network': 'Wi-Fi', 'volume': 0, 'maxVolume': 100};
      await tester.pump(const Duration(seconds: 5));
      await tester.pumpAndSettle();
      expect(find.text('Wi-Fi'), findsOneWidget);
      expect(find.text('Muted'), findsOneWidget);
      info = {'network': 'Offline'};
      await tester.pump(const Duration(seconds: 5));
      await tester.pumpAndSettle();
      expect(find.text('Offline'), findsOneWidget);
      expect(calls, everyElement('indicators'));
    },
  );

  testWidgets('TV IP is in controls and SSID permission is opt-in', (
    tester,
  ) async {
    final calls = <String>[];
    tester.binding.defaultBinaryMessenger.setMockMethodCallHandler(channel, (
      call,
    ) async {
      calls.add(call.method);
      if (call.method == 'status') {
        return {
          'network': 'Wi-Fi',
          'askName': true,
          'ipv4': '192.0.2.28',
          'actions': ['network', 'sound', 'settings', 'about'],
        };
      }
      return null;
    });
    await tester.pumpWidget(
      WidgetsApp(
        color: const Color(0xff000000),
        builder: (_, _) => const TvControls(),
      ),
    );
    await tester.pumpAndSettle();
    expect(find.text('TV IP   192.0.2.28'), findsOneWidget);
    expect(calls, ['status']);
    for (var i = 0; i < 4; i++) {
      await tester.sendKeyEvent(LogicalKeyboardKey.arrowRight);
      await tester.pumpAndSettle();
    }
    await tester.sendKeyEvent(LogicalKeyboardKey.select);
    expect(calls.last, 'showWifiName');
  });
}
