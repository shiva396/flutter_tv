import 'package:flutter/services.dart';

class AppEntry {
  const AppEntry(this.id, this.label, {this.tv = false, this.assetKey = ''});

  final String id;
  final String label;
  final String assetKey;
  final bool tv;
}

abstract interface class AppCatalog {
  Future<List<AppEntry>> list();
  Future<Uint8List?> icon(String id);
  Future<void> launch(String id);
}

class AndroidApps implements AppCatalog {
  const AndroidApps();
  static const _channel = MethodChannel('dev.shiva.flutter_tv/apps');

  @override
  Future<List<AppEntry>> list() async {
    final rows = await _channel.invokeListMethod<Map>('list') ?? [];
    return [
      for (final row in rows)
        AppEntry(
          row['id'] as String,
          row['label'] as String,
          tv: row['tv'] as bool,
          assetKey: row['assetKey'] as String? ?? '',
        ),
    ];
  }

  @override
  Future<Uint8List?> icon(String id) =>
      _channel.invokeMethod<Uint8List>('icon', id);

  @override
  Future<void> launch(String id) => _channel.invokeMethod<void>('launch', id);
}
