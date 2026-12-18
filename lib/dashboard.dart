import 'package:flutter/widgets.dart';

import 'apps.dart';
import 'navigation/tv_grid.dart';
import 'scene.dart';

const paper = Color(0xfff8f9fc);
const ink = Color(0xff101b2b);
const _white = Color(0xffffffff);
const _orange = Color(0xffff6836);
const libraryId = 'local:library';
const controlsId = 'local:controls';
const galleryId = 'local:gallery';

// Prefer familiar TV shortcuts, filling absent slots only with installed apps.
List<AppEntry> shortcuts(Map<String, AppEntry> entries) {
  final available = entries.values
      .where((e) => !e.id.startsWith('local:'))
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
  return [const AppEntry(libraryId, 'All apps'), entries[controlsId]!, ...apps];
}

class Dashboard extends StatelessWidget {
  const Dashboard({
    super.key,
    required this.entries,
    required this.onOpen,
    required this.icon,
  });
  final Map<String, AppEntry> entries;
  final ValueChanged<String> onOpen;
  final Future<MemoryImage?> Function(String) icon;

  @override
  Widget build(BuildContext context) {
    final cards = shortcuts(entries);
    // Compact layouts keep every direction reachable on sparse installs.
    final cells = switch (cards.length) {
      3 => [0, 0, 1, 1, 0, 0, 2, 2],
      4 => [0, 0, 1, 1, 0, 0, 2, 3],
      5 => [0, 0, 1, 1, 0, 0, 2, 3, 4, 4, 4, 4],
      6 => [0, 0, 1, 1, 0, 0, 2, 3, 4, 4, 5, 5],
      7 => [0, 0, 1, 1, 0, 0, 2, 3, 4, 4, 5, 6],
      _ => [0, 0, 1, 1, 0, 0, 2, 3, 4, 5, 6, 7],
    };
    final ids = cards.map((e) => e.id).toList();
    return TvGrid<String>(
      items: ids,
      columns: 4,
      cells: cells,
      spacing: 20,
      onActivate: onOpen,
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
    Color(0xff0085c5),
    Color(0xff0c192b),
    Color(0xff220f12),
    _white,
    Color(0xff079962),
    _white,
    Color(0xff181819),
  ];

  String get category => switch (entry.id.split('/').first) {
    controlsId => 'QUICK SETTINGS',
    galleryId => 'EXPLORE',
    'com.google.android.youtube.tv' => 'WATCH',
    'com.amazon.amazonvideo.livingroom' ||
    'com.netflix.mediaclient' => 'STREAM',
    'com.android.vending' => 'DISCOVER',
    'org.videolan.vlc' => 'MEDIA PLAYER',
    _ => entry.tv ? 'TV APP' : 'APP',
  };

  @override
  Widget build(BuildContext context) {
    final color = _colors[slot];
    final light = color == _white;
    final foreground = light ? ink : _white;
    final secondary = light ? const Color(0xff52627a) : const Color(0xffecf1fb);
    final hero = slot == 0;
    return DecoratedBox(
      decoration: BoxDecoration(
        color: color,
        gradient: hero
            ? const LinearGradient(
                begin: Alignment.bottomLeft,
                end: Alignment.topRight,
                colors: [Color(0xffff6027), Color(0xffff885b)],
              )
            : slot == 3
            ? const LinearGradient(
                begin: Alignment.topLeft,
                end: Alignment.bottomRight,
                colors: [Color(0xff110f10), Color(0xff441417)],
              )
            : null,
        borderRadius: BorderRadius.circular(22),
        border: light
            ? Border.all(color: const Color(0xffd7deea), width: 2)
            : null,
        boxShadow: focused
            ? const [
                BoxShadow(color: ink, spreadRadius: 8),
                BoxShadow(color: _white, spreadRadius: 3),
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
                      Arrow(
                        color: slot == 3 ? const Color(0xffff4444) : secondary,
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
      const SizedBox.square(
        dimension: 53,
        child: CustomPaint(painter: _Glyph(false)),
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
