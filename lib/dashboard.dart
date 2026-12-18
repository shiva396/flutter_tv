import 'dart:math' as math;

import 'package:flutter/services.dart';
import 'package:flutter/foundation.dart' show listEquals;
import 'package:flutter/widgets.dart';

import 'apps.dart';
import 'card_motion.dart';
import 'casting.dart';
import 'theme.dart';
import 'tv_icons.dart';

const paper = Color(0xff080f1d);
const ink = Color(0xfff6f8ff);
const libraryId = 'local:library';
const controlsId = 'local:controls';
const galleryId = 'local:gallery';
const editId = 'local:edit';
const favoriteLimit = 5;

enum _Art {
  library(Icons.apps_rounded, 0xff47c9e1, 0xff075587, 'library'),
  video(Icons.smart_display_rounded, 0xffffc058, 0xffa94e08, 'play'),
  media(Icons.headphones_rounded, 0xffff7948, 0xffb32c10, 'play'),
  scenery(Icons.landscape_rounded, 0xffcf9be8, 0xff6834a3, 'sun'),
  cast(Icons.cast_rounded, 0xff2bdeb9, 0xff006e69, 'cast'),
  store(Icons.shopping_bag_rounded, 0xffac6af7, 0xff512772, 'open'),
  browser(Icons.public_rounded, 0xff6299fc, 0xff183b98, 'open'),
  controls(Icons.settings_rounded, 0xff7fa6cb, 0xff2e445f, 'controls');

  const _Art(this.icon, this.top, this.base, this.motion);
  final IconData icon;
  final int top, base;
  final String motion;
}

const _packages = {
  'com.google.android.youtube.tv': _Art.video,
  'org.videolan.vlc': _Art.media,
  'com.phlox.tvwebbrowser': _Art.browser,
  'com.android.vending': _Art.store,
  'com.netflix.mediaclient': _Art.video,
  'com.amazon.amazonvideo.livingroom': _Art.video,
  'com.spotify.tv.android': _Art.media,
  'com.android.browser': _Art.browser,
};

_Art _art(String id) => switch (id) {
  libraryId => _Art.library,
  galleryId => _Art.scenery,
  controlsId => _Art.controls,
  castId => _Art.cast,
  _ => _packages[id.split('/').first]!,
};

List<AppEntry> shortcuts(Map<String, AppEntry> entries) {
  final picks = <_Art, AppEntry>{};
  for (final package in _packages.keys) {
    final entry = entries.values
        .where((e) => e.id.startsWith('$package/'))
        .firstOrNull;
    if (entry != null) picks.putIfAbsent(_packages[package]!, () => entry);
  }
  return [
    const AppEntry(libraryId, 'All apps'),
    ?picks[_Art.video],
    ?picks[_Art.media],
    if (receivers(entries.values).isNotEmpty)
      const AppEntry(castId, 'Cast screen'),
    if (picks.isEmpty) entries[controlsId]!,
    entries[galleryId]!,
    ?picks[_Art.browser],
    ?picks[_Art.store],
    if (picks.isNotEmpty) entries[controlsId]!,
  ];
}

List<String> defaultFavorites(Map<String, AppEntry> entries) {
  final featured = shortcuts(entries).where((e) => !e.id.startsWith('local:'));
  return {
    ...featured.map((e) => e.id),
    ...entries.keys.where((id) => !id.startsWith('local:')),
  }.take(favoriteLimit).toList();
}

class Dashboard extends StatefulWidget {
  const Dashboard({
    super.key,
    required this.entries,
    required this.onOpen,
    required this.onPosition,
    required this.icon,
    required this.favorites,
  });
  final Map<String, AppEntry> entries;
  final List<String> favorites;
  final ValueChanged<String> onOpen;
  final ValueChanged<bool> onPosition;
  final Future<MemoryImage?> Function(String) icon;
  @override
  State<Dashboard> createState() => _DashboardState();
}

class _DashboardState extends State<Dashboard> {
  final _nodes = <String, FocusNode>{};
  late List<AppEntry> cards, rail, pins;
  int _first = 0;
  String _lastCard = libraryId;
  Duration? _lastMove;

  @override
  void initState() {
    super.initState();
    _sync();
  }

  @override
  void didUpdateWidget(Dashboard old) {
    super.didUpdateWidget(old);
    if (widget.entries != old.entries ||
        !listEquals(widget.favorites, old.favorites)) {
      _sync();
    }
  }

  void _sync() {
    cards = shortcuts(widget.entries);
    rail = [
      for (final id in [libraryId, castId, galleryId, controlsId])
        ...cards.where((e) => e.id == id),
    ];
    pins = [
      for (final id in widget.favorites) ?widget.entries[id],
      const AppEntry(editId, 'Edit favorites'),
    ];
    final ids = {
      for (final e in cards) e.id,
      for (final e in rail) 'rail:${e.id}',
      for (final e in pins) 'pin:${e.id}',
    };
    final lost = _nodes.entries.any(
      (e) => e.value.hasPrimaryFocus && !ids.contains(e.key),
    );
    for (final key in _nodes.keys.toSet().difference(ids)) {
      _nodes.remove(key)!.dispose();
    }
    for (final key in ids) {
      _nodes.putIfAbsent(key, () => FocusNode(debugLabel: key));
    }
    if (!ids.contains(_lastCard) || lost) _lastCard = libraryId;
    _first = math.max(0, cards.indexWhere((e) => e.id == _lastCard) - 3);
    if (lost) _nodes[libraryId]!.requestFocus();
  }

  @override
  void dispose() {
    for (final n in _nodes.values) {
      n.dispose();
    }
    super.dispose();
  }

  KeyEventResult _key(int row, int i, KeyEvent event) {
    if (event is KeyUpEvent) return KeyEventResult.ignored;
    final key = event.logicalKey;
    final list = row == 0
        ? rail
        : row == 1
        ? cards
        : pins;
    if (key == LogicalKeyboardKey.select ||
        key == LogicalKeyboardKey.enter ||
        key == LogicalKeyboardKey.numpadEnter) {
      if (event is KeyDownEvent) widget.onOpen(list[i].id);
      return KeyEventResult.handled;
    }
    final dx = key == LogicalKeyboardKey.arrowLeft
        ? -1
        : key == LogicalKeyboardKey.arrowRight
        ? 1
        : 0;
    final dy = key == LogicalKeyboardKey.arrowUp
        ? -1
        : key == LogicalKeyboardKey.arrowDown
        ? 1
        : 0;
    if (dx == 0 && dy == 0) return KeyEventResult.ignored;
    if (event is KeyRepeatEvent &&
        _lastMove != null &&
        event.timeStamp - _lastMove! < const Duration(milliseconds: 120)) {
      return KeyEventResult.handled;
    }
    _lastMove = event.timeStamp;
    if (row == 0) {
      if (dx == 1) {
        _nodes[_lastCard]!.requestFocus();
      } else if (dy != 0) {
        _nodes['rail:${rail[(i + dy).clamp(0, rail.length - 1)].id}']!
            .requestFocus();
      }
    } else if (dx == -1 && i == 0) {
      _nodes['rail:${row == 1 ? libraryId : controlsId}']!.requestFocus();
    } else if (row == 1 && dy == 1) {
      _nodes['pin:${pins[math.min(i - _first, pins.length - 1)].id}']!
          .requestFocus();
    } else if (row == 2 && dy == -1) {
      _nodes[_lastCard]!.requestFocus();
    } else if (dx != 0) {
      final next = list[(i + dx).clamp(0, list.length - 1)].id;
      _nodes[row == 1 ? next : 'pin:$next']!.requestFocus();
    }
    return KeyEventResult.handled;
  }

  Widget _target(
    int row,
    int index,
    AppEntry entry,
    Widget Function(bool) child,
  ) {
    final id = switch (row) {
      0 => 'rail:${entry.id}',
      1 => entry.id,
      _ => 'pin:${entry.id}',
    };
    return Focus(
      key: ValueKey(id),
      focusNode: _nodes[id],
      autofocus: id == libraryId,
      onKeyEvent: (_, event) => _key(row, index, event),
      onFocusChange: (active) {
        if (!active) return;
        if (row == 1) {
          _lastCard = id;
          final first = _first.clamp(math.max(0, index - 3), index).toInt();
          if (first != _first) setState(() => _first = first);
        }
        widget.onPosition(id != libraryId);
      },
      child: Builder(
        builder: (context) => Semantics(
          button: true,
          label: entry.label,
          onTap: () => widget.onOpen(entry.id),
          child: child(Focus.of(context).hasPrimaryFocus),
        ),
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final duration = MediaQuery.disableAnimationsOf(context)
        ? Duration.zero
        : const Duration(milliseconds: 165);
    return Stack(
      children: [
        Positioned(
          left: 0,
          top: 91,
          width: 66,
          height: 304,
          child: Column(
            mainAxisAlignment: MainAxisAlignment.spaceEvenly,
            children: [
              for (final (i, e) in rail.indexed)
                _target(
                  0,
                  i,
                  e,
                  (active) => Container(
                    width: 55,
                    height: 55,
                    decoration: BoxDecoration(
                      shape: BoxShape.circle,
                      color: active ? mint : const Color(0x65071223),
                    ),
                    child: Icon(
                      _art(e.id).icon,
                      size: 29,
                      color: active ? paper : ink,
                    ),
                  ),
                ),
            ],
          ),
        ),
        Positioned(
          left: 80,
          right: 0,
          top: 0,
          height: 401,
          child: ClipRect(
            child: TweenAnimationBuilder<double>(
              duration: duration,
              curve: Curves.easeOutCubic,
              tween: Tween(end: _first * 263.0),
              builder: (_, offset, child) =>
                  Transform.translate(offset: Offset(-offset, 0), child: child),
              child: Stack(
                clipBehavior: Clip.none,
                children: [
                  for (final (i, e) in cards.indexed)
                    Positioned(
                      key: ValueKey('card:${e.id}'),
                      left: 10 + i * 263.0,
                      top: 0,
                      width: 241,
                      height: 396,
                      child: _target(
                        1,
                        i,
                        e,
                        (active) => i < _first - 1 || i > _first + 4
                            ? const SizedBox.shrink()
                            : _Poster(e, active),
                      ),
                    ),
                ],
              ),
            ),
          ),
        ),
        Positioned(
          left: 90,
          top: 429,
          child: Row(
            children: [
              const Icon(Icons.star_rounded, color: mint, size: 25),
              const SizedBox(width: 9),
              const Text(
                'My favorites',
                style: TextStyle(
                  fontSize: 24,
                  color: ink,
                  fontWeight: FontWeight.w700,
                ),
              ),
            ],
          ),
        ),
        Positioned(
          left: 90,
          right: 0,
          top: 476,
          height: 94,
          child: Row(
            children: [
              for (final (i, e) in pins.indexed) ...[
                if (i > 0) const SizedBox(width: 16),
                SizedBox(
                  width: e.id == editId ? 76 : 184,
                  child: _target(
                    2,
                    i,
                    e,
                    (active) => _Favorite(
                      e,
                      active,
                      e.id.startsWith('local:') ? null : widget.icon(e.id),
                    ),
                  ),
                ),
              ],
            ],
          ),
        ),
      ],
    );
  }
}

class _Poster extends StatelessWidget {
  const _Poster(this.entry, this.focused);
  final AppEntry entry;
  final bool focused;

  @override
  Widget build(BuildContext context) {
    final art = _art(entry.id);
    final base = Color(art.base);
    const radius = BorderRadius.all(Radius.circular(19));
    final symbol = Icon(art.icon, size: 30, color: ink);
    return Stack(
      clipBehavior: Clip.none,
      children: [
        Positioned.fill(
          top: 82,
          bottom: 9,
          child: DecoratedBox(
            decoration: BoxDecoration(
              borderRadius: radius,
              gradient: LinearGradient(
                begin: Alignment.topLeft,
                end: Alignment.bottomRight,
                colors: [Color(art.top), base],
              ),
              boxShadow: focused
                  ? const [
                      BoxShadow(color: mint, spreadRadius: 6),
                      BoxShadow(color: paper, spreadRadius: 2),
                    ]
                  : null,
            ),
          ),
        ),
        Positioned(
          left: 0,
          right: 0,
          top: focused ? 16 : 28,
          bottom: 9,
          child: ClipRRect(
            borderRadius: radius,
            child: Stack(
              fit: StackFit.expand,
              children: [
                Align(
                  alignment: Alignment.topCenter,
                  child: Image.asset(
                    'assets/home/${art.name}.webp',
                    width: 241,
                    height: 264,
                    fit: art == _Art.scenery ? BoxFit.cover : BoxFit.fill,
                    alignment: Alignment.topCenter,
                    filterQuality: FilterQuality.low,
                    excludeFromSemantics: true,
                  ),
                ),
                DecoratedBox(
                  decoration: BoxDecoration(
                    gradient: LinearGradient(
                      begin: Alignment.topCenter,
                      end: Alignment.bottomCenter,
                      colors: [
                        base.withAlpha(0),
                        base.withAlpha(175),
                        base,
                        Color.lerp(base, paper, .34)!,
                      ],
                      stops: const [.41, .62, .71, 1],
                    ),
                  ),
                ),
              ],
            ),
          ),
        ),
        Positioned(
          left: 16,
          right: 12,
          bottom: 30,
          child: Row(
            children: [
              SizedBox.square(
                dimension: 32,
                child: focused
                    ? CardMotion(art.motion, placeholder: symbol)
                    : symbol,
              ),
              const SizedBox(width: 10),
              Expanded(
                child: Text(
                  entry.label,
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                  style: const TextStyle(
                    fontSize: 24,
                    color: ink,
                    fontWeight: FontWeight.w700,
                  ),
                ),
              ),
            ],
          ),
        ),
      ],
    );
  }
}

class _Favorite extends StatelessWidget {
  const _Favorite(this.app, this.active, this.image);
  final AppEntry app;
  final bool active;
  final Future<MemoryImage?>? image;
  @override
  Widget build(BuildContext context) {
    return Container(
      height: 87,
      padding: const EdgeInsets.symmetric(horizontal: 12),
      decoration: BoxDecoration(
        color: active ? const Color(0xff204555) : const Color(0xe51b2a42),
        borderRadius: BorderRadius.circular(16),
        border: Border.all(
          color: active ? mint : const Color(0x35ffffff),
          width: active ? 4 : 1,
        ),
      ),
      child: app.id == editId
          ? const Icon(Icons.edit_rounded, color: ink, size: 28)
          : Row(
              children: [
                SizedBox.square(
                  dimension: 42,
                  child: image == null
                      ? Icon(_art(app.id).icon, color: mint, size: 32)
                      : FutureBuilder(
                          future: image,
                          builder: (_, s) {
                            const fallback = Icon(
                              Icons.apps_rounded,
                              size: 32,
                              color: mint,
                            );
                            return s.data == null
                                ? fallback
                                : Image(
                                    image: s.data!,
                                    errorBuilder: (_, _, _) => fallback,
                                  );
                          },
                        ),
                ),
                const SizedBox(width: 10),
                Expanded(
                  child: Text(
                    app.label,
                    maxLines: 2,
                    overflow: TextOverflow.ellipsis,
                    style: const TextStyle(
                      fontSize: 19,
                      fontWeight: FontWeight.w600,
                      color: ink,
                    ),
                  ),
                ),
              ],
            ),
    );
  }
}
