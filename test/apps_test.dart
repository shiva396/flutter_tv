import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:flutter_tv/apps.dart';

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  test(
    'activity identity survives list, icon, and launch channel calls',
    () async {
      const channel = MethodChannel('dev.shiva.flutter_tv/apps');
      const id = 'sample.package/sample.package.TvActivity';
      final messenger =
          TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger;
      final calls = <String>[];
      messenger.setMockMethodCallHandler(channel, (call) async {
        calls.add(call.method);
        if (call.method == 'list') {
          return [
            {'id': id, 'label': 'Sample', 'tv': true},
            {
              'id': 'sample.package/sample.package.Other',
              'label': 'Sample',
              'tv': false,
            },
          ];
        }
        expect(call.arguments, id);
        if (call.method == 'icon') return Uint8List.fromList([1, 2, 3]);
        return null;
      });
      addTearDown(() => messenger.setMockMethodCallHandler(channel, null));
      const catalog = AndroidApps();
      final apps = await catalog.list();
      expect(apps.length, 2);
      expect(apps.first.tv, isTrue);
      expect(apps.last.tv, isFalse);
      expect(apps.first.id, isNot(apps.last.id));
      expect(await catalog.icon(apps.first.id), [1, 2, 3]);
      await catalog.launch(apps.first.id);
      expect(calls, ['list', 'icon', 'launch']);
    },
  );
}
