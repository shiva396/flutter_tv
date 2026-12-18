import 'dart:async';

import 'package:flutter/services.dart';
import 'package:flutter/widgets.dart';

import 'apps.dart';
import 'casting.dart';
import 'dashboard.dart';
import 'navigation/tv_grid.dart';
import 'status_bar.dart';
import 'skins.dart';
import 'device_panel.dart';
import 'theme.dart';
import 'tv_controls.dart';

void main() => runApp(const FlutterTV());

class FlutterTV extends StatelessWidget {
  const FlutterTV({super.key, this.apps = const AndroidApps()});
  final AppCatalog apps;

  @override
  Widget build(BuildContext context) => WidgetsApp(
    color: background,
    textStyle: const TextStyle(fontFamily: 'Roboto', color: ink),
    debugShowCheckedModeBanner: false,
    pageRouteBuilder: <T>(settings, builder) => PageRouteBuilder<T>(
      settings: settings,
      transitionDuration: Duration.zero,
      reverseTransitionDuration: Duration.zero,
      pageBuilder: (context, _, _) => builder(context),
    ),
    routes: {'/controls': (_) => const TvControls()},
    home: _Home(apps),
  );
}

class _Home extends StatefulWidget {
  const _Home(this.apps);
  final AppCatalog apps;

  @override
  State<_Home> createState() => _HomeState();
}

class _HomeState extends State<_Home> with WidgetsBindingObserver {
  static const _controls = AppEntry(controlsId, 'TV controls');
  final _skin = ValueNotifier(TvSkin.canopy);
  final _ram = FocusNode(debugLabel: 'TV information');
  FocusNode? _returnTo;
  bool _isHome = false;

  void _about() {
    Navigator.of(context).push(
      PageRouteBuilder<void>(
        transitionDuration: Duration.zero,
        reverseTransitionDuration: Duration.zero,
        pageBuilder: (_, a, b) => DevicePanel(skin: _skin),
      ),
    );
  }

  Future<void> _loadSkin() async {
    final name = await TvServices.skin();
    if (mounted && name != null) {
      _skin.value =
          TvSkin.values.where((s) => s.name == name).firstOrNull ??
          TvSkin.canopy;
    }
  }

  bool _library = false;
  bool _editing = false;
  List<String>? _favorites;
  List<String> get _pins => _favorites ?? defaultFavorites(_entries);

  void _toggle(String id) {
    final next = [..._pins];
    if (!next.remove(id)) {
      if (next.length >= favoriteLimit) {
        _notify('Remove a favorite first');
        return;
      }
      next.add(id);
    }
    setState(() => _favorites = next);
    TvServices.saveFavorites(next).catchError((Object _) {
      if (mounted) _notify('Could not save favorites');
    });
  }

  int _homeGeneration = 0;
  bool _awayFromStart = false;
  final _icons = <String, Future<MemoryImage?>>{};
  final _selection = ValueNotifier<String?>(null);
  late final AppLifecycleListener _lifecycle;
  Map<String, AppEntry> _entries = {};
  bool _loading = true;
  bool _launching = false;
  String? _message;
  Timer? _dismiss;

  @override
  void initState() {
    super.initState();
    _loadSkin();
    WidgetsBinding.instance.addObserver(this);
    TvServices.onHome(() {
      if (!mounted) return;
      Navigator.of(context).popUntil((route) => route.isFirst);
      _showDashboard();
    });
    _lifecycle = AppLifecycleListener(onResume: _refresh);
    _refresh();
  }

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);
    TvServices.onHome(null);
    _lifecycle.dispose();
    _dismiss?.cancel();
    _ram.dispose();
    _skin.dispose();
    _selection.dispose();
    super.dispose();
  }

  @override
  void didHaveMemoryPressure() {
    // Flutter clears decoded images. Release the encoded bytes we own without forcing a collection or rebuilding the grid.
    _icons.clear();
  }

  int _refreshGeneration = 0;

  Future<void> _refresh() async {
    final generation = ++_refreshGeneration;
    final previous = _entries;
    try {
      // App enumeration and the system channel use independent Android queues.
      final (available, isHome, stored) = await (
        widget.apps.list(),
        TvServices.isHome(),
        _loading ? TvServices.favorites() : Future.value(_favorites),
      ).wait;
      if (!mounted || generation != _refreshGeneration) return;
      // Android can return the same apps in a different order on resume.
      // Compare the visible catalog before allocating sort keys or rebuilding.
      final visible = <String, AppEntry>{
        for (final app in available)
          if (!app.id.startsWith('com.vstv.mercurytransit/')) app.id: app,
      };
      if (!_loading &&
          _isHome == isHome &&
          previous.length == visible.length + 1 &&
          visible.values.every((app) {
            final old = previous[app.id];
            return old != null &&
                old.label == app.label &&
                old.tv == app.tv &&
                old.assetKey == app.assetKey;
          })) {
        return;
      }
      final apps = [
        for (final app in visible.values) (app, app.label.toLowerCase()),
      ];
      apps.sort((a, b) {
        if (a.$1.tv != b.$1.tv) return a.$1.tv ? -1 : 1;
        final byName = a.$2.compareTo(b.$2);
        return byName != 0 ? byName : a.$1.id.compareTo(b.$1.id);
      });
      final entries = {
        _controls.id: _controls,
        for (final (app, _) in apps) app.id: app,
      };
      for (final id
          in _icons.keys
              .where((id) => entries[id]?.assetKey != previous[id]?.assetKey)
              .toList()) {
        _icons.remove(id)!.then((image) {
          image?.evict();
        });
      }
      if (!entries.containsKey(_selection.value)) {
        _selection.value = entries.keys.first;
      }
      setState(() {
        _favorites = stored
            ?.where(entries.containsKey)
            .take(favoriteLimit)
            .toList();
        _loading = false;
        _entries = entries;
        _isHome = isHome;
      });
    } catch (_) {
      if (!mounted || generation != _refreshGeneration) return;
      setState(() => _loading = false);
      if (previous.isNotEmpty) _notify('Could not refresh apps');
    }
  }

  void _notify(String text) {
    _dismiss?.cancel();
    setState(() => _message = text);
    _dismiss = Timer(
      const Duration(seconds: 4),
      () => setState(() => _message = null),
    );
  }

  void _showDashboard() {
    if (_library || _awayFromStart) {
      setState(() {
        _library = false;
        _editing = false;
        _homeGeneration++;
        _awayFromStart = false;
      });
    }
  }

  Future<void> _open(String id) async {
    if (id == libraryId || id == editId) {
      _editing = id == editId;
      _selection.value = _entries.keys.first;
      setState(() => _library = true);
      return;
    }
    if (_launching) return;
    _launching = true;
    try {
      if (id == castId) {
        final available = receivers(_entries.values);
        if (available.isNotEmpty) {
          await Navigator.push(
            context,
            PageRouteBuilder<void>(
              transitionDuration: Duration.zero,
              reverseTransitionDuration: Duration.zero,
              pageBuilder: (_, _, _) =>
                  CastScreen(apps: widget.apps, available: available),
            ),
          );
        }
      } else if (id == _controls.id) {
        await Navigator.pushNamed(context, '/controls');
      } else {
        await widget.apps.launch(id);
      }
    } catch (_) {
      if (!mounted) return;
      _notify('Could not open ${_entries[id]?.label ?? "app"}');
      await _refresh();
    } finally {
      _launching = false;
    }
  }

  Future<MemoryImage?> _loadIcon(String id) async {
    try {
      final bytes = await widget.apps.icon(id);
      return bytes == null ? null : MemoryImage(bytes);
    } catch (_) {
      return null;
    }
  }

  Future<MemoryImage?> _icon(String id) {
    final image = _icons.remove(id) ?? _loadIcon(id);
    _icons[id] = image;
    if (_icons.length > 20) {
      _icons.remove(_icons.keys.first)!.then((old) {
        old?.evict();
      });
    }
    return image;
  }

  @override
  Widget build(BuildContext context) => PopScope(
    canPop: !_isHome && !_library && !_awayFromStart,
    onPopInvokedWithResult: (popped, _) {
      if (!popped) _showDashboard();
    },
    child: SkinScope(
      notifier: _skin,
      child: Builder(builder: (context) => _screen(context)),
    ),
  );

  Widget _screen(BuildContext context) {
    final skin = TvSkin.of(context);
    if (_entries.isEmpty) {
      return ColoredBox(
        color: background,
        child: Center(
          child: _loading
              ? const Text('Loading apps…')
              : Focus(
                  autofocus: true,
                  onKeyEvent: (_, event) {
                    if (event is KeyDownEvent &&
                        (event.logicalKey == LogicalKeyboardKey.select ||
                            event.logicalKey == LogicalKeyboardKey.enter)) {
                      setState(() => _loading = true);
                      _refresh();
                      return KeyEventResult.handled;
                    }
                    return KeyEventResult.ignored;
                  },
                  child: const Text(
                    'Could not load apps. Press OK to retry.',
                    style: TextStyle(fontSize: 26),
                  ),
                ),
        ),
      );
    }
    return ColoredBox(
      color: paper,
      child: FittedBox(
        child: SizedBox(
          width: 1280,
          height: 720,
          child: Stack(
            fit: StackFit.expand,
            children: [
              if (!_library)
                DecoratedBox(
                  decoration: BoxDecoration(
                    gradient: LinearGradient(
                      begin: Alignment.topRight,
                      end: Alignment.bottomLeft,
                      colors: [skin.start, skin.surface, skin.end],
                    ),
                  ),
                ),
              if (!_library)
                Positioned.fill(
                  left: 34,
                  top: 17,
                  right: 34,
                  bottom: 23,
                  child: DecoratedBox(
                    decoration: BoxDecoration(
                      border: Border.all(color: const Color(0xff2f4840)),
                    ),
                  ),
                ),
              if (!_library)
                const Positioned(
                  left: 34,
                  top: 90,
                  right: 34,
                  height: 1,
                  child: ColoredBox(color: Color(0xff2f4840)),
                ),
              Padding(
                padding: const EdgeInsets.fromLTRB(46, 32, 46, 32),
                child: Column(
                  children: [
                    Row(
                      children: [
                        const SizedBox(width: 12),
                        const Text(
                          'Flutter TV',
                          style: TextStyle(
                            color: ink,
                            fontSize: 30,
                            fontWeight: FontWeight.w900,
                            letterSpacing: -1,
                          ),
                        ),
                        Expanded(
                          child: Padding(
                            padding: const EdgeInsets.only(left: 22),
                            child: Text(
                              _message ??
                                  (_library
                                      ? (_editing
                                            ? 'Edit favorites'
                                            : 'All apps')
                                      : ''),
                              maxLines: 1,
                              overflow: TextOverflow.ellipsis,
                              style: TextStyle(
                                color: _message == null
                                    ? const Color(0xffafbed1)
                                    : const Color(0xffffb590),
                                fontSize: 22,
                                fontWeight: FontWeight.w600,
                              ),
                            ),
                          ),
                        ),
                        const SizedBox(width: 22),
                        SizedBox(
                          width: 740,
                          child: FittedBox(
                            fit: BoxFit.scaleDown,
                            alignment: Alignment.centerRight,
                            child: RepaintBoundary(
                              child: StatusBar(
                                node: _library ? null : _ram,
                                onOpen: _about,
                                onDown: () {
                                  if (_returnTo?.context != null) {
                                    _returnTo!.requestFocus();
                                  } else {
                                    _showDashboard();
                                  }
                                },
                              ),
                            ),
                          ),
                        ),
                      ],
                    ),
                    const SizedBox(height: 23),
                    Expanded(
                      child: _library
                          ? _appList()
                          : Dashboard(
                              key: ValueKey(_homeGeneration),
                              onHeader: (node) {
                                _returnTo = node;
                                _ram.requestFocus();
                              },
                              onPosition: (away) {
                                if (_awayFromStart != away) {
                                  if (_isHome) {
                                    _awayFromStart = away;
                                  } else {
                                    setState(() => _awayFromStart = away);
                                  }
                                }
                              },
                              entries: _entries,
                              favorites: _pins,
                              icon: _icon,
                              onOpen: _open,
                            ),
                    ),
                  ],
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }

  Widget _appList() {
    final ids = _entries.keys.toList();
    return Column(
      children: [
        Expanded(
          child: TvGrid<String>(
            key: const ValueKey('library'),
            items: ids,
            columns: 5,
            visibleRows: 2,
            aspectRatio: .93,
            spacing: 18,
            onFocused: (id) => _selection.value = id,
            onActivate: _editing ? _toggle : _open,
            tileBuilder: (_, id, focused) => _AppTile(
              app: _entries[id]!,
              pinned: _editing && _pins.contains(id),
              focused: focused,
              icon: id.startsWith('local:') ? null : _icon(id),
            ),
          ),
        ),
        Row(
          children: [
            Text(
              _editing
                  ? 'OK  ·  Add or remove    ${_pins.length}/5      Back  ·  Done'
                  : 'Back to home',
              style: const TextStyle(
                color: ink,
                fontSize: 21,
                fontWeight: FontWeight.w600,
              ),
            ),
            const SizedBox(width: 32),
            Expanded(
              child: ValueListenableBuilder(
                valueListenable: _selection,
                builder: (_, id, _) => Text(
                  '${_entries[id]?.label}     ${ids.indexOf(id!) + 1} / ${ids.length}',
                  textAlign: TextAlign.right,
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                  style: const TextStyle(fontSize: 22, color: ink),
                ),
              ),
            ),
          ],
        ),
      ],
    );
  }
}

class _AppTile extends StatelessWidget {
  const _AppTile({
    required this.app,
    required this.pinned,
    required this.focused,
    required this.icon,
  });
  final AppEntry app;
  final bool pinned;
  final bool focused;
  final Future<MemoryImage?>? icon;

  @override
  Widget build(BuildContext context) {
    final fallback = Text(
      app.label.characters.first.toUpperCase(),
      style: const TextStyle(fontSize: 42, color: mint),
    );
    return Container(
      alignment: Alignment.center,
      decoration: BoxDecoration(
        color: focused ? const Color(0xff174840) : const Color(0xff192434),
        border: Border.all(
          color: focused ? mint : const Color(0xff2b3b50),
          width: focused ? 5 : 1,
        ),
        borderRadius: BorderRadius.circular(18),
      ),
      child: Column(
        mainAxisSize: MainAxisSize.min,
        children: [
          SizedBox.square(
            dimension: 86,
            child: app.id == _HomeState._controls.id
                ? const CustomPaint(painter: _ControlsIcon())
                : icon == null
                ? Center(child: fallback)
                : FutureBuilder(
                    future: icon,
                    builder: (_, snapshot) => Center(
                      child: snapshot.data == null
                          ? fallback
                          : Image(
                              image: snapshot.data!,
                              width: 86,
                              height: 86,
                              errorBuilder: (_, _, _) => fallback,
                            ),
                    ),
                  ),
          ),
          const SizedBox(height: 14),
          Padding(
            padding: const EdgeInsets.symmetric(horizontal: 10),
            child: Text(
              pinned ? '★  ${app.label}' : app.label,
              maxLines: 1,
              overflow: TextOverflow.ellipsis,
              style: TextStyle(
                color: ink,
                fontSize: 21,
                fontWeight: FontWeight.w600,
              ),
            ),
          ),
        ],
      ),
    );
  }
}

class _ControlsIcon extends CustomPainter {
  const _ControlsIcon();
  @override
  void paint(Canvas canvas, Size size) {
    final paint = Paint()
      ..color = const Color(0xff76f0cf)
      ..strokeWidth = 5
      ..strokeCap = StrokeCap.round;
    for (final y in [20.0, 43.0, 66.0]) {
      canvas.drawLine(Offset(10, y), Offset(size.width - 10, y), paint);
      canvas.drawCircle(Offset(y == 43 ? 57 : 29, y), 9, paint);
    }
  }

  @override
  bool shouldRepaint(_ControlsIcon oldDelegate) => false;
}
