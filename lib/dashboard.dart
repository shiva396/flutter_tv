import 'package:flutter/widgets.dart';

import 'apps.dart';
import 'card_motion.dart';
import 'casting.dart';
import 'navigation/tv_grid.dart';
import 'scene.dart';

const paper = Color(0xff0b101a);
const ink = Color(0xfff6f8ff);
const _white = Color(0xffffffff);
const _orange = Color(0xffa43724);
const libraryId = 'local:library';
const controlsId = 'local:controls';
const galleryId = 'local:gallery';

// Prefer familiar TV shortcuts, filling absent slots only with installed apps.
List<AppEntry> shortcuts(Map<String, AppEntry> entries) {
  final castApps = receivers(entries.values);
  final available = entries.values
      .where((e) => !e.id.startsWith('local:') && !castApps.containsValue(e))
      .toList();
  const packages = [
    'com.amazon.amazonvideo.livingroom',
    'com.google.android.youtube.tv',
    'com.android.vending',
    'org.videolan.vlc',
    'com.netflix.mediaclient',
  ];
  final picks = <AppEntry?>[];
  for (final package in packages) {
    final i = available.indexWhere((app) => app.id.startsWith('$package/'));
    picks.add(i < 0 ? null : available.removeAt(i));
  }
  final apps = [
    for (final pick in picks)
      if (pick != null)
        pick
      else if (available.isNotEmpty)
        available.removeAt(0),
  ];
  apps.insert(apps.length.clamp(0, 4), entries[galleryId]!);
  final controls = entries[controlsId]!;
  if (castApps.isNotEmpty) {
    apps.insert(apps.length.clamp(0, 2), controls);
    return [
      const AppEntry(libraryId, 'All apps'),
      const AppEntry(castId, 'Cast screen'),
      ...apps,
    ];
  }
  return [const AppEntry(libraryId, 'All apps'), controls, ...apps];
}

class Dashboard extends StatelessWidget {
  const Dashboard({
    super.key,
    required this.entries,
    required this.onOpen,
    required this.onPosition,
    required this.icon,
  });
  final Map<String, AppEntry> entries;
  final ValueChanged<String> onOpen;
  final ValueChanged<bool> onPosition;
  final Future<MemoryImage?> Function(String) icon;

  @override
  Widget build(BuildContext context) {
    final cards = shortcuts(entries);
    final used = {
      ...cards.map((e) => e.id),
      ...receivers(entries.values).values.map((e) => e.id),
    };
    cards.addAll(entries.values.where((e) => !used.contains(e.id)));
    // Compact layouts keep every direction reachable on sparse installs.
    final cells = switch (cards.length) {
      3 => [0, 0, 1, 1, 0, 0, 2, 2],
      4 => [0, 0, 1, 1, 0, 0, 2, 3],
      5 => [0, 0, 1, 1, 0, 0, 2, 3, 4, 4, 4, 4],
      6 => [0, 0, 1, 1, 0, 0, 2, 3, 4, 4, 5, 5],
      7 => [0, 0, 1, 1, 0, 0, 2, 3, 4, 4, 5, 6],
      _ => [0, 0, 1, 1, 0, 0, 2, 3, 4, 5, 6, 7],
    };
    for (int i = 8; i < cards.length; i++) {
      cells.add(i);
    }
    while (cells.length % 4 != 0) {
      cells.add(cells.last);
    }
    final ids = cards.map((e) => e.id).toList();
    return TvGrid<String>(
      items: ids,
      columns: 4,
      cells: cells,
      visibleRows: (cells.length ~/ 4).clamp(1, 3),
      spacing: 20,
      onActivate: onOpen,
      onFocused: (id) => onPosition(ids.indexOf(id) >= 8),
      tileBuilder: (_, id, focused) {
        final slot = ids.indexOf(id);
        final entry = cards[slot];
        return _Card(
          slot: slot,
          focused: focused,
          entry: entry,
          count: entries.length - 2,
          icon: id.startsWith('local:') ? null : icon(id),
        );
      },
    );
  }
}

class _Card extends StatelessWidget {
  const _Card({
    required this.slot,
    required this.focused,
    required this.entry,
    required this.count,
    required this.icon,
  });
  final int slot, count;
  final bool focused;
  final AppEntry entry;
  final Future<MemoryImage?>? icon;

  static const _colors = [
    _orange,
    Color(0xff075a83),
    Color(0xff162842),
    Color(0xff220f12),
    Color(0xff27364d),
    Color(0xff086351),
    Color(0xff493876),
    Color(0xff241c29),
    Color(0xff25374d),
    Color(0xff143e50),
    Color(0xff352e59),
    Color(0xff1d4344),
    Color(0xff502d41),
  ];

  String get category => switch (entry.id.split('/').first) {
    castId => 'PHONE TO TV',
    controlsId => 'QUICK SETTINGS',
    galleryId => 'EXPLORE',
    'com.google.android.youtube.tv' => 'WATCH',
    'com.amazon.amazonvideo.livingroom' ||
    'com.netflix.mediaclient' => 'STREAM',
    'com.android.vending' => 'DISCOVER',
    'org.videolan.vlc' => 'MEDIA PLAYER',
    'com.android.tv.settings' => 'SYSTEM',
    'com.vstv.mercurytransit' => 'ORIGINAL MENU',
    _ => entry.tv ? 'TV APP' : 'APP',
  };

  @override
  Widget build(BuildContext context) {
    final color = _colors[slot < 8 ? slot : 8 + (slot - 8) % 5];
    const foreground = _white;
    const secondary = Color(0xffd3dfef);
    final hero = slot == 0;
    return DecoratedBox(
      decoration: BoxDecoration(
        color: color,
        gradient: hero
            ? const LinearGradient(
                begin: Alignment.bottomLeft,
                end: Alignment.topRight,
                colors: [Color(0xff852a25), Color(0xffd65026)],
              )
            : slot == 3
            ? const LinearGradient(
                begin: Alignment.topLeft,
                end: Alignment.bottomRight,
                colors: [Color(0xff2c1923), Color(0xff611e2a)],
              )
            : null,
        borderRadius: BorderRadius.circular(22),
        border: Border.all(color: const Color(0x22ffffff)),
        boxShadow: focused
            ? const [
                BoxShadow(color: Color(0xff85ffe0), spreadRadius: 7),
                BoxShadow(color: paper, spreadRadius: 3),
              ]
            : null,
      ),
      child: Padding(
        padding: EdgeInsets.all(hero ? 32 : 21),
        child: hero
            ? _library()
            : Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Row(
                    children: [
                      SizedBox.square(dimension: 50, child: _icon(foreground)),
                      const Spacer(),
                      SizedBox.square(
                        dimension: 42,
                        child: focused
                            ? CardMotion(
                                switch (category) {
                                  'STREAM' ||
                                  'WATCH' ||
                                  'MEDIA PLAYER' => 'play',
                                  'EXPLORE' => 'sun',
                                  'QUICK SETTINGS' || 'SYSTEM' => 'controls',
                                  'PHONE TO TV' => 'cast',
                                  _ => 'open',
                                },
                                placeholder: const Center(
                                  child: Arrow(color: secondary),
                                ),
                              )
                            : const Center(child: Arrow(color: secondary)),
                      ),
                    ],
                  ),
                  const Spacer(),
                  _Label(category, secondary),
                  const SizedBox(height: 5),
                  Text(
                    entry.label,
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    style: TextStyle(
                      color: foreground,
                      fontSize: 30,
                      fontWeight: FontWeight.w800,
                      letterSpacing: -.6,
                    ),
                  ),
                ],
              ),
      ),
    );
  }

  Widget _library() => Column(
    crossAxisAlignment: CrossAxisAlignment.start,
    children: [
      SizedBox.square(
        dimension: 53,
        child: focused
            ? const CardMotion(
                'library',
                placeholder: CustomPaint(painter: _Glyph(false)),
              )
            : const CustomPaint(painter: _Glyph(false)),
      ),
      const Spacer(),
      const _Label('APP LIBRARY', _white),
      const SizedBox(height: 9),
      const Text(
        'All apps',
        style: TextStyle(
          fontSize: 66,
          height: 1.05,
          fontWeight: FontWeight.w900,
          letterSpacing: -2,
          color: _white,
        ),
      ),
      const SizedBox(height: 14),
      Text(
        '$count installed ${count == 1 ? "app" : "apps"}',
        style: const TextStyle(
          fontSize: 24,
          fontWeight: FontWeight.w500,
          color: _white,
        ),
      ),
      const Spacer(),
      Container(
        padding: const EdgeInsets.symmetric(horizontal: 24, vertical: 14),
        decoration: BoxDecoration(
          color: _white,
          borderRadius: BorderRadius.circular(38),
        ),
        child: const Row(
          mainAxisSize: MainAxisSize.min,
          children: [
            Text(
              'Browse apps',
              style: TextStyle(
                fontSize: 22,
                fontWeight: FontWeight.w800,
                color: Color(0xffc33b0c),
              ),
            ),
            SizedBox(width: 12),
            Arrow(color: Color(0xffc33b0c)),
          ],
        ),
      ),
    ],
  );

  Widget _icon(Color foreground) {
    if (entry.id == castId) return const CustomPaint(painter: _CastIcon());
    if (entry.id == controlsId) return const CustomPaint(painter: _Glyph(true));
    if (entry.id == galleryId) {
      return const ClipRRect(
        borderRadius: BorderRadius.all(Radius.circular(11)),
        child: CustomPaint(painter: Landscape(Scene.alpine)),
      );
    }
    final fallback = Center(
      child: Text(
        entry.label.characters.first.toUpperCase(),
        style: TextStyle(fontSize: 32, color: foreground),
      ),
    );
    return FutureBuilder(
      future: icon,
      builder: (_, snapshot) => snapshot.data == null
          ? fallback
          : Image(image: snapshot.data!, errorBuilder: (_, _, _) => fallback),
    );
  }
}

class _Label extends StatelessWidget {
  const _Label(this.label, this.color);
  final String label;
  final Color color;
  @override
  Widget build(BuildContext context) => Text(
    label,
    style: TextStyle(
      fontSize: 16,
      fontWeight: FontWeight.w800,
      letterSpacing: 1.6,
      color: color,
    ),
  );
}

class Arrow extends StatelessWidget {
  const Arrow({super.key, required this.color});
  final Color color;
  @override
  Widget build(BuildContext context) =>
      CustomPaint(size: const Size(24, 18), painter: _ArrowPainter(color));
}

class _ArrowPainter extends CustomPainter {
  const _ArrowPainter(this.color);
  final Color color;
  @override
  void paint(Canvas canvas, Size size) {
    canvas.drawPath(
      Path()
        ..moveTo(0, 7)
        ..lineTo(15, 7)
        ..lineTo(15, 1)
        ..lineTo(24, 9)
        ..lineTo(15, 17)
        ..lineTo(15, 11)
        ..lineTo(0, 11)
        ..close(),
      Paint()..color = color,
    );
  }

  @override
  bool shouldRepaint(_ArrowPainter old) => color != old.color;
}

class _Glyph extends CustomPainter {
  const _Glyph(this.controls);
  final bool controls;
  @override
  void paint(Canvas canvas, Size size) {
    final paint = Paint()
      ..color = _white
      ..strokeCap = StrokeCap.round
      ..strokeWidth = 3.5;
    if (controls) {
      for (final y in [9.0, 25.0, 41.0]) {
        canvas.drawLine(Offset(2, y), Offset(48, y), paint);
        canvas.drawCircle(Offset(y == 25 ? 34 : 14, y), 6, paint);
      }
    } else {
      for (final x in [0.0, 30.0]) {
        for (final y in [0.0, 30.0]) {
          canvas.drawRRect(
            RRect.fromRectAndRadius(
              Rect.fromLTWH(x, y, 23, 23),
              const Radius.circular(6),
            ),
            paint,
          );
        }
      }
    }
  }

  @override
  bool shouldRepaint(_Glyph old) => old.controls != controls;
}

class _CastIcon extends CustomPainter {
  const _CastIcon();
  @override
  void paint(Canvas canvas, Size size) {
    final pen = Paint()
      ..style = PaintingStyle.stroke
      ..color = _white
      ..strokeWidth = 3.5
      ..strokeCap = StrokeCap.round;
    canvas.drawPath(
      Path()
        ..moveTo(3, 18)
        ..lineTo(3, 7)
        ..lineTo(47, 7)
        ..lineTo(47, 41)
        ..lineTo(30, 41),
      pen,
    );
    for (final r in [11.0, 20.0]) {
      canvas.drawArc(
        Rect.fromCircle(center: const Offset(3, 41), radius: r),
        -1.57,
        1.57,
        false,
        pen,
      );
    }
    canvas.drawCircle(const Offset(4, 40), 3, pen..style = PaintingStyle.fill);
  }

  @override
  bool shouldRepaint(_CastIcon old) => false;
}
