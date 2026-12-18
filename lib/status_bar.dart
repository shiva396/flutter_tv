import 'dart:async';
import 'dart:math' as math;

import 'package:flutter/foundation.dart';
import 'package:flutter/services.dart';
import 'package:flutter/widgets.dart';

import 'theme.dart';
import 'skins.dart';
import 'tv_controls.dart';

/// Only refresh the small status area when its values actually change.
class StatusBar extends StatefulWidget {
  const StatusBar({super.key, this.node, this.onOpen, this.onDown});
  final FocusNode? node;
  final VoidCallback? onOpen, onDown;
  @override
  State<StatusBar> createState() => _StatusBarState();
}

class _StatusBarState extends State<StatusBar> {
  late final AppLifecycleListener _lifecycle;
  Timer? _timer;
  Timer? _volumeRefresh;
  bool _reading = false;
  DateTime _now = DateTime.now();
  Map<String, dynamic> _info = {};

  @override
  void initState() {
    super.initState();
    HardwareKeyboard.instance.addHandler(_volumeKey);
    _lifecycle = AppLifecycleListener(onResume: _start, onInactive: _stop);
    _start();
  }

  void _start() {
    _stop();
    _read();
    _timer = Timer.periodic(const Duration(seconds: 5), (_) => _read());
  }

  void _stop() {
    _timer?.cancel();
    _volumeRefresh?.cancel();
  }

  // Android owns the volume keys. Refresh after a burst without consuming it.
  bool _volumeKey(KeyEvent event) {
    if (_timer?.isActive == true &&
        const [
          LogicalKeyboardKey.audioVolumeUp,
          LogicalKeyboardKey.audioVolumeDown,
          LogicalKeyboardKey.audioVolumeMute,
        ].contains(event.logicalKey)) {
      _volumeRefresh?.cancel();
      _volumeRefresh = Timer(const Duration(milliseconds: 180), _read);
    }
    return false;
  }

  Future<void> _read() async {
    if (_reading) return;
    _reading = true;
    Map<String, dynamic> status;
    try {
      status = await TvServices.indicators();
    } catch (_) {
      status = {};
    } finally {
      _reading = false;
    }
    if (!mounted) return;
    final now = DateTime.now();
    if (mapEquals(_info, status) &&
        now.millisecondsSinceEpoch ~/ 60000 ==
            _now.millisecondsSinceEpoch ~/ 60000) {
      return;
    }
    setState(() {
      _info = status;
      _now = now;
    });
  }

  @override
  void dispose() {
    _stop();
    HardwareKeyboard.instance.removeHandler(_volumeKey);
    _lifecycle.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final total = _info['ramTotal'] as int? ?? 0;
    final used = _info['ramUsed'] as int?;
    final transport = _info['network'];
    final volume = _info['volume'] as int?;
    final maxVolume = _info['maxVolume'] as int?;
    final muted = _info['muted'] == true || volume == 0;
    const days = ['Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat', 'Sun'];
    const months = [
      'Jan',
      'Feb',
      'Mar',
      'Apr',
      'May',
      'Jun',
      'Jul',
      'Aug',
      'Sep',
      'Oct',
      'Nov',
      'Dec',
    ];
    return DefaultTextStyle(
      style: const TextStyle(
        fontFamily: 'Roboto',
        color: Color(0xffdeebfb),
        fontSize: 18,
        fontWeight: FontWeight.w500,
      ),
      child: Row(
        mainAxisSize: MainAxisSize.min,
        children: [
          if (widget.node != null || total > 0) ...[
            Focus(
              focusNode: widget.node,
              canRequestFocus: widget.node != null,
              onKeyEvent: (_, event) {
                if (event is! KeyDownEvent) return KeyEventResult.ignored;
                final key = event.logicalKey;
                if (key == LogicalKeyboardKey.arrowDown) {
                  widget.onDown?.call();
                } else if (key == LogicalKeyboardKey.select ||
                    key == LogicalKeyboardKey.enter ||
                    key == LogicalKeyboardKey.numpadEnter) {
                  widget.onOpen?.call();
                } else {
                  return KeyEventResult.ignored;
                }
                return KeyEventResult.handled;
              },
              child: Builder(
                builder: (context) {
                  final active = Focus.of(context).hasPrimaryFocus;
                  final accent = TvSkin.of(context).accent;
                  return GestureDetector(
                    onTap: widget.onOpen,
                    child: Container(
                      padding: const EdgeInsets.symmetric(
                        horizontal: 10,
                        vertical: 6,
                      ),
                      color: active ? accent : const Color(0x00000000),
                      child: Text(
                        total > 0 && used != null
                            ? 'RAM  $used / $total MiB'
                            : 'TV info',
                        style: TextStyle(color: active ? background : accent),
                      ),
                    ),
                  );
                },
              ),
            ),
            const SizedBox(width: 14),
          ],
          if (transport != null) ...[
            if (transport == 'Wi-Fi') ...[
              CustomPaint(
                size: const Size(24, 22),
                painter: _Wifi(_info['bars'] as int? ?? 0),
              ),
              const SizedBox(width: 8),
            ],
            ConstrainedBox(
              constraints: const BoxConstraints(maxWidth: 190),
              child: Text(
                transport == 'Wi-Fi' ? _info['ssid'] ?? transport : transport,
                maxLines: 1,
                overflow: TextOverflow.ellipsis,
                style: TextStyle(
                  color: transport == 'Offline'
                      ? const Color(0xffffb78f)
                      : const Color(0xffdeebfb),
                ),
              ),
            ),
            const SizedBox(width: 24),
          ],
          if (volume != null) ...[
            CustomPaint(size: const Size(23, 22), painter: _Speaker(muted)),
            const SizedBox(width: 6),
            Text(
              muted
                  ? 'Muted'
                  : maxVolume != null && maxVolume > 0
                  ? '${(100 * volume / maxVolume).round()}%'
                  : '$volume',
            ),
            const SizedBox(width: 22),
          ],
          Container(width: 1, height: 20, color: const Color(0xff3a4757)),
          const SizedBox(width: 20),
          Text(
            '${days[_now.weekday - 1]}, ${_now.day} ${months[_now.month - 1]}',
          ),
          const SizedBox(width: 16),
          Text(
            '${_now.hour.toString().padLeft(2, '0')}:${_now.minute.toString().padLeft(2, '0')}',
            style: const TextStyle(
              color: Color(0xfff6f8ff),
              fontSize: 26,
              fontWeight: FontWeight.w700,
            ),
          ),
        ],
      ),
    );
  }
}

class _Wifi extends CustomPainter {
  const _Wifi(this.bars);
  final int bars;
  @override
  void paint(Canvas canvas, Size size) {
    const center = Offset(12, 19);
    final paint = Paint()..color = mint;
    canvas.drawCircle(center, 2, paint);
    paint
      ..style = PaintingStyle.stroke
      ..strokeWidth = 2.3
      ..strokeCap = StrokeCap.round;
    for (int i = 1; i <= 3; i++) {
      paint.color = i < bars ? mint : const Color(0xff4d5e71);
      canvas.drawArc(
        Rect.fromCircle(center: center, radius: 1 + i * 5),
        -math.pi * .75,
        math.pi * .5,
        false,
        paint,
      );
    }
  }

  @override
  bool shouldRepaint(_Wifi old) => bars != old.bars;
}

class _Speaker extends CustomPainter {
  const _Speaker(this.muted);
  final bool muted;
  @override
  void paint(Canvas canvas, Size size) {
    final p = Paint()..color = const Color(0xffdeebfb);
    canvas.drawPath(
      Path()
        ..moveTo(1, 7)
        ..lineTo(6, 7)
        ..lineTo(12, 2)
        ..lineTo(12, 20)
        ..lineTo(6, 15)
        ..lineTo(1, 15)
        ..close(),
      p,
    );
    p
      ..strokeWidth = 2
      ..strokeCap = StrokeCap.round
      ..style = PaintingStyle.stroke;
    if (muted) {
      canvas.drawLine(const Offset(16, 8), const Offset(22, 14), p);
      canvas.drawLine(const Offset(16, 14), const Offset(22, 8), p);
    } else {
      for (final radius in [6.0, 10.0]) {
        canvas.drawArc(
          Rect.fromCircle(center: const Offset(11, 11), radius: radius),
          -.78,
          1.56,
          false,
          p,
        );
      }
    }
  }

  @override
  bool shouldRepaint(_Speaker old) => muted != old.muted;
}
