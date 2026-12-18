import 'package:flutter/services.dart';
import 'package:flutter/widgets.dart';

import 'navigation/tv_grid.dart';
import 'theme.dart';

class TvServices {
  static const _channel = MethodChannel('dev.shiva.flutter_tv/services');

  static void onHome(VoidCallback? callback) {
    _channel.setMethodCallHandler(
      callback == null
          ? null
          : (call) async {
              if (call.method == 'home') callback();
            },
    );
  }

  static Future<String?> skin() async {
    try {
      return await _channel.invokeMethod<String>('skin');
    } on PlatformException {
      return null;
    } on MissingPluginException {
      return null;
    }
  }

  static Future<void> saveSkin(String name) =>
      _channel.invokeMethod<void>('saveSkin', name);
  static Future<String?> check(String kind) =>
      _channel.invokeMethod<String>('check', kind);
  static Future<Map<String, String>> device() async =>
      await _channel.invokeMapMethod<String, String>('device') ?? {};

  static Future<List<String>?> favorites() async {
    try {
      return await _channel.invokeListMethod<String>('favorites');
    } on MissingPluginException {
      return null;
    } on PlatformException {
      return null;
    }
  }

  static Future<void> saveFavorites(List<String> ids) =>
      _channel.invokeMethod<void>('saveFavorites', ids);

  static Future<bool> isHome() async {
    try {
      return await _channel.invokeMethod<bool>('isHome') ?? false;
    } on MissingPluginException {
      return false;
    } on PlatformException {
      return false;
    }
  }

  static Future<Map<String, dynamic>> status() async =>
      await _channel.invokeMapMethod<String, dynamic>('status') ?? {};

  static Future<Map<String, dynamic>> indicators() async =>
      await _channel.invokeMapMethod<String, dynamic>('indicators') ?? {};

  static Future<void> showWifiName() =>
      _channel.invokeMethod<void>('showWifiName');

  static Future<void> open(String key) =>
      _channel.invokeMethod<void>('open', key);
}

class TvControls extends StatefulWidget {
  const TvControls({super.key});
  @override
  State<TvControls> createState() => _TvControlsState();
}

class _TvControlsState extends State<TvControls> {
  static const _labels = {
    'network': 'Network',
    'sound': 'Sound',
    'settings': 'Settings',
    'about': 'About',
    'refresh': 'Refresh',
    'wifiName': 'Wi-Fi name',
  };
  late final AppLifecycleListener _listener;
  Map<String, dynamic> _status = {};
  String? _error;

  @override
  void initState() {
    super.initState();
    _listener = AppLifecycleListener(onResume: _refresh);
    _refresh();
  }

  @override
  void dispose() {
    _listener.dispose();
    super.dispose();
  }

  Future<void> _refresh() async {
    try {
      final status = await TvServices.status();
      if (!mounted) return;
      setState(() {
        _status = status;
        _error = null;
      });
    } catch (_) {
      if (mounted) {
        setState(
          () => _error = 'Could not read TV status. Choose Refresh to retry.',
        );
      }
    }
  }

  Future<void> _open(String key) async {
    if (key == 'refresh') return _refresh();
    try {
      if (key == 'wifiName') {
        await TvServices.showWifiName();
      } else {
        await TvServices.open(key);
      }
    } catch (_) {
      if (mounted) setState(() => _error = 'Could not open ${_labels[key]}');
    }
  }

  @override
  Widget build(BuildContext context) {
    if (_status.isEmpty && _error == null) {
      return const ColoredBox(
        color: background,
        child: Center(child: Text('Reading TV status…')),
      );
    }
    final actions = (_status['actions'] as List? ?? [])
        .whereType<String>()
        .where(_labels.containsKey);
    final volume = _status['volume'];
    final sound = _status['muted'] == true
        ? 'Muted'
        : volume == null
        ? 'Unknown'
        : '$volume / ${_status['maxVolume']}';
    final hdmi = _status['hdmi'];
    final inputs = hdmi == null
        ? 'Unknown'
        : hdmi == 0
        ? 'None reported'
        : '$hdmi reported';
    final home = _status['isHome'] == true
        ? 'Flutter TV'
        : _status['home'] ?? 'Unknown';
    return ColoredBox(
      color: background,
      child: Padding(
        padding: const EdgeInsets.symmetric(horizontal: 64, vertical: 40),
        child: FittedBox(
          child: SizedBox(
            width: 1120,
            height: 570,
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                const Text(
                  'Flutter TV',
                  style: TextStyle(
                    color: mint,
                    fontSize: 26,
                    fontWeight: FontWeight.bold,
                  ),
                ),
                const SizedBox(height: 10),
                Row(
                  children: [
                    const Text(
                      'TV controls',
                      style: TextStyle(
                        fontSize: 48,
                        fontWeight: FontWeight.bold,
                      ),
                    ),
                    const Spacer(),
                    if (_status['ipv4'] case final String ip)
                      Text(
                        'TV IP   $ip',
                        style: const TextStyle(
                          fontSize: 21,
                          color: Color(0xffadc1d4),
                        ),
                      ),
                  ],
                ),
                const SizedBox(height: 36),
                Row(
                  children: [
                    _Reading(
                      'Connection',
                      _status['ssid'] ?? _status['network'] ?? 'Unknown',
                    ),
                    _Reading('Media volume', sound),
                    _Reading('Home app', home),
                  ],
                ),
                const SizedBox(height: 28),
                Row(
                  children: [
                    _Reading('HDMI inputs', inputs),
                    _Reading('Live TV viewer', switch (_status['liveTv']) {
                      true => 'Available',
                      false => 'Unavailable',
                      _ => 'Unknown',
                    }),
                    const _Reading('Input switching', 'Use TV remote'),
                  ],
                ),
                const SizedBox(height: 40),
                Expanded(
                  child: TvGrid<String>(
                    columns: _status['askName'] == true ? 6 : 5,
                    aspectRatio: 2.25,
                    spacing: 16,
                    items: [
                      ...actions,
                      if (_status['askName'] == true) 'wifiName',
                      'refresh',
                    ],
                    onActivate: _open,
                    tileBuilder: (_, id, focused) => Container(
                      alignment: Alignment.center,
                      decoration: BoxDecoration(
                        color: focused ? mint : const Color(0xff202d3c),
                        borderRadius: BorderRadius.circular(16),
                      ),
                      child: Text(
                        _labels[id]!,
                        style: TextStyle(
                          fontWeight: FontWeight.w600,
                          fontSize: 24,
                          color: focused ? background : const Color(0xffffffff),
                        ),
                      ),
                    ),
                  ),
                ),
                if (_error != null)
                  Text(_error!, style: const TextStyle(fontSize: 22))
                else if (_status['askName'] == true)
                  const Text(
                    'Wi-Fi name is optional. Android asks for location access to show it.',
                    style: TextStyle(fontSize: 21),
                  )
                else
                  const Row(
                    children: [
                      KeyHint('OK', 'Select'),
                      SizedBox(width: 28),
                      KeyHint('Back', 'Apps'),
                    ],
                  ),
              ],
            ),
          ),
        ),
      ),
    );
  }
}

class _Reading extends StatelessWidget {
  const _Reading(this.label, this.value);
  final String label, value;

  @override
  Widget build(BuildContext context) => Expanded(
    child: Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Text(
          label,
          style: const TextStyle(fontSize: 21, color: Color(0xffadc1d4)),
        ),
        const SizedBox(height: 6),
        Text(
          value,
          maxLines: 1,
          overflow: TextOverflow.ellipsis,
          style: const TextStyle(fontSize: 30, fontWeight: FontWeight.w600),
        ),
      ],
    ),
  );
}
