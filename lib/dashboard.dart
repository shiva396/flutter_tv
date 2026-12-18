import 'dart:math' as math;

import 'package:flutter/services.dart';
import 'package:flutter/foundation.dart' show listEquals;
import 'package:flutter/widgets.dart';

import 'apps.dart';
import 'casting.dart';
import 'skins.dart';
import 'tv_icons.dart';

const paper = Color(0xff020e0b);
const ink = Color(0xfff6f8ff);
const libraryId = 'local:library';
const controlsId = 'local:controls';
const editId = 'local:edit';
const favoriteLimit = 5;

enum _ShortcutStyle {
  movies(Icons.movie_rounded, 0xffff394d),
  library(Icons.apps_rounded, 0xff46efac),
  video(Icons.smart_display_rounded, 0xffff4646),
  media(Icons.headphones_rounded, 0xffff7948),
  cast(Icons.cast_rounded, 0xff2bdeb9),
  store(Icons.shopping_bag_rounded, 0xffac6af7),
  browser(Icons.public_rounded, 0xff6299fc),
  controls(Icons.settings_rounded, 0xff7fa6cb);

  const _ShortcutStyle(this.icon, this.accent);
  final IconData icon;
  final int accent;
}

const _packages = {
  'dev.shiva.player': _ShortcutStyle.movies,
  'com.google.android.youtube.tv': _ShortcutStyle.video,
  'org.videolan.vlc': _ShortcutStyle.media,
  'com.phlox.tvwebbrowser': _ShortcutStyle.browser,
  'com.android.vending': _ShortcutStyle.store,
  'com.netflix.mediaclient': _ShortcutStyle.video,
  'com.amazon.amazonvideo.livingroom': _ShortcutStyle.video,
  'com.spotify.tv.android': _ShortcutStyle.media,
  'com.android.browser': _ShortcutStyle.browser,
};

_ShortcutStyle _art(String id) => switch (id) {
  libraryId => _ShortcutStyle.library,
  controlsId => _ShortcutStyle.controls,
  castId => _ShortcutStyle.cast,
  _ => _packages[id.split('/').first]!,
};

List<AppEntry> shortcuts(Map<String, AppEntry> entries) {
  final picks = <_ShortcutStyle, AppEntry>{};
  for (final package in _packages.keys) {
    final entry = entries.values
        .where((e) => e.id.startsWith('$package/'))
        .firstOrNull;
    if (entry != null) picks.putIfAbsent(_packages[package]!, () => entry);
  }
  return [
    ?picks[_ShortcutStyle.movies],
    ?picks[_ShortcutStyle.video],
    ?picks[_ShortcutStyle.media],
    if (receivers(entries.values).isNotEmpty)
      const AppEntry(castId, 'Cast screen'),
    if (picks.isEmpty) entries[controlsId]!,
    ?picks[_ShortcutStyle.browser],
    ?picks[_ShortcutStyle.store],
    if (picks.isNotEmpty) entries[controlsId]!,
    const AppEntry(libraryId, 'All apps'),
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
    this.onHeader,
    required this.entries,
    required this.onOpen,
    required this.onPosition,
    required this.icon,
    required this.favorites,
  });
  final Map<String, AppEntry> entries;
  final ValueChanged<FocusNode>? onHeader;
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
  final _selected = ValueNotifier<String>('');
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
      for (final id in [libraryId, castId, controlsId])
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
    if (!ids.contains(_selected.value) || lost) {
      _selected.value = cards.first.id;
    }
    _first = math.max(0, cards.indexWhere((e) => e.id == _selected.value) - 3);
    if (lost) _nodes[cards.first.id]!.requestFocus();
  }

  @override
  void dispose() {
    _selected.dispose();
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
    if (row == 1 && dy == -1) {
      widget.onHeader?.call(_nodes[_selected.value]!);
    } else if (row == 0) {
      if (dx == 1) {
        _nodes[_selected.value]!.requestFocus();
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
      _nodes[_selected.value]!.requestFocus();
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
      autofocus: id == cards.first.id,
      onKeyEvent: (_, event) => _key(row, index, event),
      onFocusChange: (active) {
        if (!active) return;
        if (row == 1) {
          _selected.value = id;
          final first = _first.clamp(math.max(0, index - 3), index).toInt();
          if (first != _first) setState(() => _first = first);
        }
        widget.onPosition(id != cards.first.id);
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
    return Stack(
      children: [
        Positioned(
          left: 0,
          top: 74,
          width: 66,
          height: 276,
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
                      border: active ? Border.all(color: ink) : null,
                      color: active
                          ? TvSkin.of(context).accent
                          : const Color(0x00000000),
                    ),
                    child: Icon(
                      _art(e.id).icon,
                      size: 29,
                      color: active ? paper : const Color(0xff97afa7),
                    ),
                  ),
                ),
            ],
          ),
        ),
        Positioned(
          left: 80,
          right: 0,
          top: 62,
          height: 302,
          child: Stack(
            children: [
              for (final (i, e) in cards.indexed)
                Positioned(
                  key: ValueKey('card:${e.id}'),
                  left: 10 + (i - _first) * 263.0,
                  width: 250,
                  height: 302,
                  child: _target(
                    1,
                    i,
                    e,
                    (active) => i < _first || i > _first + 4
                        ? const SizedBox.shrink()
                        : _Shortcut(
                            e,
                            active,
                            image: e.id.startsWith('local:')
                                ? null
                                : widget.icon(e.id),
                          ),
                  ),
                ),
            ],
          ),
        ),
        const Positioned(
          top: 0,
          bottom: 0,
          left: 67,
          width: 1,
          child: ColoredBox(color: _line),
        ),
        const Positioned(left: 90, top: 19, child: _Heading('Quick launch')),
        Positioned(
          left: 90,
          top: 376,
          right: 0,
          height: 3,
          child: ValueListenableBuilder<String>(
            valueListenable: _selected,
            builder: (_, selected, _) => Row(
              children: [
                for (final e in cards)
                  Expanded(
                    child: Padding(
                      padding: const EdgeInsets.only(right: 4),
                      child: ColoredBox(
                        color: e.id == selected
                            ? TvSkin.of(context).accent
                            : _line,
                        child: const SizedBox.expand(),
                      ),
                    ),
                  ),
              ],
            ),
          ),
        ),
        const Positioned(left: 90, top: 408, child: _Heading('My favorites')),
        Positioned(
          left: 90,
          right: 0,
          top: 453,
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
                    (active) => _Shortcut(e, active, compact: true),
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

const _line = Color(0xff2f4840);

class _Heading extends StatelessWidget {
  const _Heading(this.label);
  final String label;
  @override
  Widget build(BuildContext context) => Row(
    children: [
      SizedBox(
        width: 7,
        height: 7,
        child: ColoredBox(color: TvSkin.of(context).accent),
      ),
      const SizedBox(width: 11),
      Text(
        label.toUpperCase(),
        style: const TextStyle(
          color: Color(0xffcee5db),
          fontSize: 18,
          letterSpacing: 2.3,
          fontWeight: FontWeight.w600,
        ),
      ),
    ],
  );
}

class _Shortcut extends StatelessWidget {
  const _Shortcut(this.entry, this.focused, {this.compact = false, this.image});
  final AppEntry entry;
  final bool focused, compact;
  final Future<MemoryImage?>? image;

  @override
  Widget build(BuildContext context) {
    final label = Text(
      entry.label,
      maxLines: compact ? 2 : 1,
      textAlign: TextAlign.center,
      overflow: TextOverflow.ellipsis,
      style: TextStyle(
        color: compact && focused ? paper : ink,
        fontSize: compact ? 20 : 26,
        fontWeight: FontWeight.w600,
      ),
    );
    if (compact) {
      return Container(
        alignment: Alignment.center,
        padding: const EdgeInsets.all(5),
        decoration: BoxDecoration(
          color: focused ? TvSkin.of(context).accent : const Color(0xff10211d),
          border: Border.all(color: focused ? ink : _line),
        ),
        child: entry.id == editId
            ? Icon(
                Icons.edit_outlined,
                size: 27,
                color: focused ? paper : TvSkin.of(context).accent,
              )
            : label,
      );
    }
    final art = _art(entry.id);
    final accent = Color(art.accent);
    final symbol = Icon(art.icon, color: accent, size: focused ? 126 : 106);
    return Padding(
      padding: focused
          ? EdgeInsets.zero
          : const EdgeInsets.symmetric(horizontal: 6, vertical: 17),
      child: DecoratedBox(
        decoration: BoxDecoration(
          gradient: LinearGradient(
            begin: Alignment.topLeft,
            end: Alignment.bottomRight,
            colors: [
              Color.alphaBlend(accent.withAlpha(focused ? 135 : 90), paper),
              const Color(0xff061210),
            ],
          ),
        ),
        child: Stack(
          fit: StackFit.expand,
          children: [
            Align(
              alignment: const Alignment(0, -.34),
              child: image == null
                  ? symbol
                  : FutureBuilder<MemoryImage?>(
                      future: image,
                      builder: (_, snapshot) {
                        final icon = snapshot.data;
                        final size = focused ? 152.0 : 130.0;
                        return icon == null
                            ? symbol
                            : Image(
                                image: icon,
                                width: size,
                                height: size,
                                filterQuality: FilterQuality.low,
                                errorBuilder: (_, _, _) => symbol,
                              );
                      },
                    ),
            ),
            DecoratedBox(
              decoration: BoxDecoration(
                border: Border.all(
                  color: focused ? TvSkin.of(context).accent : _line,
                  width: focused ? 3 : 1,
                ),
                gradient: const LinearGradient(
                  begin: Alignment.topCenter,
                  end: Alignment.bottomCenter,
                  colors: [
                    Color(0x00000202),
                    Color(0x00000202),
                    Color(0xed000404),
                    Color(0xff000303),
                  ],
                  stops: [0, .38, .78, 1],
                ),
              ),
            ),
            Positioned(
              left: 10,
              right: 10,
              bottom: focused ? 40 : 25,
              child: label,
            ),
            if (focused)
              Positioned(
                bottom: 16,
                left: 103,
                right: 103,
                height: 3,
                child: ColoredBox(color: TvSkin.of(context).accent),
              ),
          ],
        ),
      ),
    );
  }
}
