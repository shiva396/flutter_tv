import 'dart:ui' as ui;

import 'package:flutter/widgets.dart';

import 'skins.dart';

// Interpolate the two halves of the diagonal gradient as triangles.
// The midpoint intersects both horizontal edges on this landscape canvas.
class HomeBackdrop extends CustomPainter {
  const HomeBackdrop(this.skin);
  final TvSkin skin;

  @override
  void paint(Canvas canvas, Size size) {
    final w = size.width, h = size.height;
    // Project the corners onto the original top-right to bottom-left axis.
    // t = ((w-x)*w + y*h) / (w*w + h*h). The seam is t = 0.5.
    final x = (w * w - h * h) / (2 * w);
    final edge = h * h / (w * w + h * h) * 2;
    final mesh = ui.Vertices(
      ui.VertexMode.triangleStrip,
      [
        Offset(0, 0),
        Offset(0, h),
        Offset(x, 0),
        Offset(w - x, h),
        Offset(w, 0),
        Offset(w, h),
      ],
      colors: [
        Color.lerp(skin.end, skin.surface, edge)!,
        skin.end,
        skin.surface,
        skin.surface,
        skin.start,
        Color.lerp(skin.start, skin.surface, edge)!,
      ],
    );
    canvas.drawVertices(mesh, BlendMode.dst, Paint());
    mesh.dispose();
  }

  @override
  bool shouldRepaint(HomeBackdrop old) => skin != old.skin;
}

// No geometry above the first nontransparent stop. The strip matches the
// original .38, .78 and 1.0 gradient stops over icons and card backgrounds.
class CardShade extends CustomPainter {
  const CardShade();

  @override
  void paint(Canvas canvas, Size size) {
    final w = size.width, h = size.height;
    const clear = Color(0x00000202),
        mid = Color(0xed000404),
        end = Color(0xff000303);
    final mesh = ui.Vertices(
      ui.VertexMode.triangleStrip,
      [
        Offset(0, .38 * h),
        Offset(w, .38 * h),
        Offset(0, .78 * h),
        Offset(w, .78 * h),
        Offset(0, h),
        Offset(w, h),
      ],
      colors: const [clear, clear, mid, mid, end, end],
    );
    canvas.drawVertices(mesh, BlendMode.dst, Paint());
    mesh.dispose();
  }

  @override
  bool shouldRepaint(CardShade old) => false;
}

// Project each corner onto the diagonal once. Interpolating these opaque
// colors over two triangles gives the same linear ramp without a shader.
class CardBackdrop extends CustomPainter {
  const CardBackdrop(this.start);
  final Color start;

  @override
  void paint(Canvas canvas, Size size) {
    if (size.isEmpty) return;
    const end = Color(0xff061210);
    final w = size.width, h = size.height;
    final across = w * w / (w * w + h * h);
    final mesh = ui.Vertices(
      ui.VertexMode.triangleStrip,
      [Offset.zero, Offset(w, 0), Offset(0, h), Offset(w, h)],
      colors: [
        start,
        Color.lerp(start, end, across)!,
        Color.lerp(start, end, 1 - across)!,
        end,
      ],
    );
    canvas.drawVertices(mesh, BlendMode.dst, Paint());
    mesh.dispose();
  }

  @override
  bool shouldRepaint(CardBackdrop old) => start != old.start;
}
