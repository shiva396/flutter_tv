import 'dart:async';

import 'package:flutter/services.dart';
import 'package:flutter/widgets.dart';

/// A remote-first TV grid. IDs must be unique and stable across updates.
class TvGrid<T extends Object> extends StatefulWidget {
  const TvGrid({
    super.key,
    required this.items,
    required this.columns,
    required this.tileBuilder,
    required this.onActivate,
    this.visibleRows,
    this.cells,
    this.onFocused,
    this.spacing = 24,
    this.aspectRatio = 1.6,
  }) : assert(columns > 0),
       assert(visibleRows == null || visibleRows > 0);

  final List<T> items;
  final int columns;

  /// Optional rectangular spans in row-major order. Each cell holds an item
  /// index. A repeated index occupies a single, larger focus target.
  final List<int>? cells;

  /// When set, build only this many rows and advance one row at a time.
  final int? visibleRows;
  final ValueChanged<T>? onFocused;
  final double spacing;
  final double aspectRatio;
  final Widget Function(BuildContext, T, bool focused) tileBuilder;
  final ValueChanged<T> onActivate;

  @override
  State<TvGrid<T>> createState() => _TvGridState<T>();
}

class _TvGridState<T extends Object> extends State<TvGrid<T>> {
  final _nodes = <T, FocusNode>{};
  T? _current;
  int _firstRow = 0;
  int _cell = 0;
  // Index rectangular spans once per layout change, outside key handling.
  List<int> _first = const [];
  List<int> _last = const [];

  int get _start => _firstRow * widget.columns;

  void _reveal(int index) {
    final rows = widget.visibleRows;
    if (rows == null || widget.items.isEmpty) {
      _firstRow = 0;
      return;
    }
    final cells = widget.cells;
    if (cells != null) {
      final top = _first[index] ~/ widget.columns;
      final bottom = _last[index] ~/ widget.columns;
      final end = (cells.length ~/ widget.columns - rows).clamp(
        0,
        cells.length,
      );
      _firstRow = _firstRow.clamp(bottom - rows + 1, top).clamp(0, end);
      return;
    }
    final row = index ~/ widget.columns;
    final lastRow = (widget.items.length - 1) ~/ widget.columns;
    _firstRow = _firstRow
        .clamp(row - rows + 1, row)
        .clamp(0, (lastRow - rows + 1).clamp(0, lastRow));
  }

  Timer? _repeatGate;

  static const _directions = {
    SingleActivator(LogicalKeyboardKey.arrowLeft): DirectionalFocusIntent(
      TraversalDirection.left,
    ),
    SingleActivator(LogicalKeyboardKey.arrowRight): DirectionalFocusIntent(
      TraversalDirection.right,
    ),
    SingleActivator(LogicalKeyboardKey.arrowUp): DirectionalFocusIntent(
      TraversalDirection.up,
    ),
    SingleActivator(LogicalKeyboardKey.arrowDown): DirectionalFocusIntent(
      TraversalDirection.down,
    ),
  };

  @override
  void initState() {
    super.initState();
    _syncItems();
  }

  @override
  void didUpdateWidget(TvGrid<T> oldWidget) {
    super.didUpdateWidget(oldWidget);
    _syncItems();
  }

  void _syncItems() {
    final cells = widget.cells;
    if (cells != null) {
      _first = List.filled(widget.items.length, -1);
      _last = List.filled(widget.items.length, -1);
      for (var cell = 0; cell < cells.length; cell++) {
        final index = cells[cell];
        if (_first[index] == -1) _first[index] = cell;
        _last[index] = cell;
      }
      assert(!_first.contains(-1), 'Each item needs at least one cell');
    }
    final ids = widget.items.toSet();
    assert(ids.length == widget.items.length, 'Duplicate TV grid ID');
    final restore = _nodes[_current]?.hasFocus ?? false;
    for (final id in _nodes.keys.toSet().difference(ids)) {
      _nodes.remove(id)!.dispose();
    }
    for (final id in ids) {
      _nodes.putIfAbsent(id, () => FocusNode(debugLabel: 'Tile $id'));
    }
    if (!ids.contains(_current)) {
      _current = widget.items.firstOrNull;
      if (restore) _nodes[_current]?.requestFocus();
    }
    _reveal(_current == null ? 0 : widget.items.indexOf(_current!));
  }

  @override
  void dispose() {
    _repeatGate?.cancel();
    for (final node in _nodes.values) {
      node.dispose();
    }
    super.dispose();
  }

  KeyEventResult _filterRepeat(FocusNode node, KeyEvent event) {
    // Consume held OK before WidgetsApp's default activation shortcuts.
    if (event is KeyRepeatEvent &&
        (event.logicalKey == LogicalKeyboardKey.select ||
            event.logicalKey == LogicalKeyboardKey.enter)) {
      return KeyEventResult.handled;
    }
    if (event is KeyUpEvent ||
        !_directions.keys.any((key) => key.trigger == event.logicalKey)) {
      return KeyEventResult.ignored;
    }
    // Throttle queued repeats on the UI thread, never separate presses.
    if (event is KeyRepeatEvent && _repeatGate != null) {
      return KeyEventResult.handled;
    }
    _repeatGate?.cancel();
    _repeatGate = Timer(
      const Duration(milliseconds: 120),
      () => _repeatGate = null,
    );
    return KeyEventResult.ignored;
  }

  void _move(DirectionalFocusIntent intent) {
    final id = _current;
    if (id == null) return;
    final i = widget.items.indexOf(id);
    final width = widget.columns;
    final cells = widget.cells;
    // Keep the row/column used to enter a wide card for the return trip.
    var cell = cells == null
        ? i
        : _cell < cells.length && cells[_cell] == i
        ? _cell
        : _first[i];
    if (cell < 0) return;
    int next;
    do {
      final target = switch (intent.direction) {
        TraversalDirection.left => cell % width == 0 ? cell : cell - 1,
        TraversalDirection.right => cell % width == width - 1 ? cell : cell + 1,
        TraversalDirection.up => cell - width,
        TraversalDirection.down => cell + width,
      };
      if (target == cell ||
          target < 0 ||
          target >= (cells?.length ?? widget.items.length)) {
        return;
      }
      cell = target;
      next = cells?[cell] ?? cell;
    } while (next == i);
    if (next < 0 || next >= widget.items.length) return;
    if (cells != null) _cell = cell;
    _current = widget.items[next];
    final previous = _firstRow;
    _reveal(next);
    if (_firstRow != previous) setState(() {});
    _nodes[_current]!.requestFocus();
  }

  @override
  Widget build(BuildContext context) {
    final visible = widget.cells != null
        ? widget.items
        : widget.items
              .skip(_start)
              .take(
                widget.visibleRows == null
                    ? widget.items.length
                    : widget.visibleRows! * widget.columns,
              )
              .toList();
    return Shortcuts(
      shortcuts: const <ShortcutActivator, Intent>{
        ..._directions,
        SingleActivator(LogicalKeyboardKey.select): ActivateIntent(),
        SingleActivator(LogicalKeyboardKey.enter): ActivateIntent(),
      },
      child: Actions(
        actions: {
          DirectionalFocusIntent: CallbackAction<DirectionalFocusIntent>(
            onInvoke: (intent) {
              _move(intent);
              return null;
            },
          ),
          ActivateIntent: CallbackAction<ActivateIntent>(
            onInvoke: (_) {
              final id = _current;
              if (id != null) widget.onActivate(id);
              return null;
            },
          ),
        },
        child: widget.cells != null
            ? _spans(widget.cells!)
            : GridView.builder(
                padding: EdgeInsets.zero,
                physics: const NeverScrollableScrollPhysics(),
                gridDelegate: SliverGridDelegateWithFixedCrossAxisCount(
                  crossAxisCount: widget.columns,
                  crossAxisSpacing: widget.spacing,
                  mainAxisSpacing: widget.spacing,
                  childAspectRatio: widget.aspectRatio,
                ),
                itemCount: visible.length,
                findChildIndexCallback: (key) {
                  final index = visible.indexOf((key as ValueKey<T>).value);
                  return index < 0 ? null : index;
                },
                itemBuilder: (_, index) => _tile(visible[index]),
              ),
      ),
    );
  }

  Widget _tile(T id) {
    return Focus(
      key: ValueKey(id),
      focusNode: _nodes[id],
      autofocus: id == _current,
      onKeyEvent: _filterRepeat,
      onFocusChange: (focused) {
        if (focused) {
          _current = id;
          widget.onFocused?.call(id);
        }
      },
      child: Builder(
        builder: (context) {
          return Semantics(
            button: true,
            onTap: () => widget.onActivate(id),
            child: widget.tileBuilder(
              context,
              id,
              Focus.of(context).hasPrimaryFocus,
            ),
          );
        },
      ),
    );
  }

  Widget _spans(List<int> cells) {
    final columns = widget.columns;
    final rows = cells.length ~/ columns;
    final gap = widget.spacing;
    final viewport = widget.visibleRows ?? rows;
    return LayoutBuilder(
      builder: (_, constraints) {
        // Include focus rings inside the clip. Only build cards that intersect
        // the moving viewport, even when the device has many installed apps.
        const inset = 9.0;
        final w = (constraints.maxWidth + gap - inset * 2) / columns;
        final h = (constraints.maxHeight + gap - inset * 2) / viewport;
        final tiles = <Widget>[];
        for (final (i, id) in widget.items.indexed) {
          final first = _first[i];
          final last = _last[i];
          final top = first ~/ columns;
          final bottom = last ~/ columns;
          if (bottom < _firstRow - 1 || top >= _firstRow + viewport + 1) {
            continue;
          }
          tiles.add(
            Positioned(
              key: ObjectKey(_nodes[id]),
              left: inset + first % columns * w,
              top: inset + top * h,
              width: (last % columns - first % columns + 1) * w - gap,
              height: (bottom - top + 1) * h - gap,
              child: _tile(id),
            ),
          );
        }
        return ClipRect(
          child: TweenAnimationBuilder<double>(
            duration: MediaQuery.disableAnimationsOf(context)
                ? Duration.zero
                : const Duration(milliseconds: 160),
            curve: Curves.easeOutCubic,
            tween: Tween(end: _firstRow.toDouble()),
            builder: (_, row, child) =>
                Transform.translate(offset: Offset(0, -row * h), child: child),
            child: Stack(clipBehavior: Clip.none, children: tiles),
          ),
        );
      },
    );
  }
}
