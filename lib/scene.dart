import 'dart:math' as math;

import 'package:flutter/widgets.dart';

enum Scene {
  alpine('Alpine dawn', 0xff6562a6, 0xffffb797, 0xff463d75),
  tide('Still waters', 0xff207da3, 0xff98f0db, 0xff115674),
  dunes('Amber dunes', 0xffe76950, 0xffffda88, 0xffa43536),
  night('Midnight', 0xff151e51, 0xff7b71cf, 0xff30275b),
  pine('Evergreen', 0xff16716c, 0xffd5eaac, 0xff115651),
  canyon('Red canyon', 0xff954767, 0xffffba86, 0xff883344),
  mist('Blue ridge', 0xff224181, 0xff7bc4ed, 0xff204e83),
  dusk('Afterglow', 0xff883e83, 0xffffa292, 0xff682960);

  const Scene(this.title, this.sky, this.horizon, this.land);
  final String title;
  final int sky, horizon, land;
}

/// Vector landscapes keep the sample offline and avoid bitmap decoding.
class Landscape extends CustomPainter {
  const Landscape(this.scene);
  final Scene scene;

  @override
  void paint(Canvas canvas, Size size) {
    canvas.save();
    canvas.scale(size.width / 320, size.height / 200);
    const bounds = Rect.fromLTWH(0, 0, 320, 200);
    final paint = Paint()
      ..shader = LinearGradient(
        begin: Alignment.topCenter,
        end: Alignment.bottomCenter,
        colors: [Color(scene.sky), Color(scene.horizon)],
        stops: const [0, .62],
      ).createShader(bounds);
    canvas.drawRect(bounds, paint);
    paint.shader = null;
    final random = math.Random(scene.index + 42);
    final water = scene == Scene.tide || scene == Scene.dusk;
    final night = scene == Scene.night;
    paint.color = const Color(0xffffefbf);
    if (night) {
      for (var i = 0; i < 45; i++) {
        canvas.drawCircle(
          Offset(random.nextDouble() * 320, random.nextDouble() * 96),
          random.nextDouble() + .35,
          paint,
        );
      }
    }
    final sun = Offset(
      [218, 104, 210, 230, 130, 160, 85, 192][scene.index].toDouble(),
      water ? 98 : 59,
    );
    canvas.drawCircle(sun, night ? 18 : 30, paint);
    for (int layer = 0; layer < 3; layer++) {
      final base = 85.0 + layer * 30;
      paint.color = Color.lerp(
        Color(scene.horizon),
        Color(scene.land),
        .5 + layer * .25,
      )!;
      final path = Path()..moveTo(0, 200);
      if (scene == Scene.dunes || water) {
        final crest = layer.isEven ? 40.0 : -40.0;
        path
          ..lineTo(0, base)
          ..cubicTo(90, base + crest, 210, base - crest, 320, base + 10);
      } else {
        for (var x = 0; x <= 320; x += 8) {
          final wave = math.sin(x / 32 + layer * 3 + scene.index);
          final y = scene == Scene.canyon
              ? base + (x > 74 - layer * 22 && x < 250 + layer * 22 ? 40 : -36)
              : base + wave * 24;
          path.lineTo(x.toDouble(), y + random.nextDouble() * 12);
        }
      }
      path
        ..lineTo(320, 200)
        ..close();
      canvas.drawPath(path, paint);
      if (water) {
        canvas.drawRect(
          const Rect.fromLTWH(0, 112, 320, 88),
          paint..color = Color(scene.land),
        );
        paint.color = const Color(0x99ffebbd);
        for (var i = 0; i < 16; i++) {
          final x = sun.dx + random.nextDouble() * 34 - 17;
          canvas.drawRect(
            Rect.fromLTWH(x - 12, 114 + i * 3, random.nextDouble() * 32, 1.3),
            paint,
          );
        }
        break;
      }
    }
    if (scene == Scene.pine || night) {
      paint.color = const Color(0xff102334);
      for (var x = 0; x < 340; x += 12) {
        final top = 80 + 54 * math.sin(x / 110) + random.nextDouble() * 25;
        canvas.drawPath(
          Path()
            ..moveTo(x - 20, 200)
            ..lineTo(x.toDouble(), top)
            ..lineTo(x + 20, 200)
            ..close(),
          paint,
        );
      }
    }
    canvas.restore();
  }

  @override
  bool shouldRepaint(Landscape oldDelegate) => scene != oldDelegate.scene;
}
