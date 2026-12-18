import 'package:flutter/widgets.dart';

/// Keep names stable. Android persists the enum name, never its position.
enum TvSkin {
  canopy(
    'Canopy',
    Color(0xff76f0cf),
    Color(0xff063427),
    Color(0xff020e0b),
    Color(0xff061e17),
  ),
  orbit(
    'Orbit',
    Color(0xff90caff),
    Color(0xff143967),
    Color(0xff050d1d),
    Color(0xff0b1d3d),
  ),
  ember(
    'Ember',
    Color(0xffffbc8e),
    Color(0xff542137),
    Color(0xff180b12),
    Color(0xff351914),
  );

  const TvSkin(this.label, this.accent, this.start, this.surface, this.end);
  final String label;
  final Color accent, start, surface, end;

  static TvSkin of(BuildContext context) =>
      context
          .dependOnInheritedWidgetOfExactType<SkinScope>()
          ?.notifier
          ?.value ??
      canopy;
}

class SkinScope extends InheritedNotifier<ValueNotifier<TvSkin>> {
  const SkinScope({super.key, required super.notifier, required super.child});
}
