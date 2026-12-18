import 'dart:async';

import 'package:flutter/widgets.dart';
import 'package:lottie/lottie.dart';

/// Mounted only on the focused tile. Skip cards passed during a held key.
class CardMotion extends StatefulWidget {
  const CardMotion(this.name, {super.key, required this.placeholder});
  final String name;
  final Widget placeholder;

  @override
  State<CardMotion> createState() => _CardMotionState();
}

class _CardMotionState extends State<CardMotion> {
  Timer? _delay;
  bool _ready = false;
  @override
  void initState() {
    super.initState();
    _delay = Timer(
      const Duration(milliseconds: 230),
      () => setState(() => _ready = true),
    );
  }

  @override
  void dispose() {
    _delay?.cancel();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    if (!_ready || MediaQuery.disableAnimationsOf(context)) {
      return widget.placeholder;
    }
    return Lottie.asset(
      'assets/motion/${widget.name}.json',
      repeat: false,
      frameRate: FrameRate.composition,
      fit: BoxFit.contain,
      frameBuilder: (_, child, composition) =>
          composition == null ? widget.placeholder : child,
      errorBuilder: (_, _, _) => widget.placeholder,
    );
  }
}
