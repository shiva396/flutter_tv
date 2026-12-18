import 'dart:typed_data';
import 'dart:ui' as ui;

import 'package:flutter/widgets.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:flutter_tv/gradient_painters.dart';
import 'package:flutter_tv/skins.dart';

Future<Uint8List> render(Size size, void Function(Canvas) draw) async {
  final recorder = ui.PictureRecorder();
  final canvas = Canvas(recorder);
  // A light opaque surface makes even a small fade mismatch visible.
  canvas.drawColor(const Color(0xffefddff), BlendMode.src);
  draw(canvas);
  final picture = recorder.endRecording();
  final image = await picture.toImage(size.width.toInt(), size.height.toInt());
  final bytes = await image.toByteData(format: ui.ImageByteFormat.rawRgba);
  image.dispose();
  picture.dispose();
  return bytes!.buffer.asUint8List();
}

Future<void> compare(
  Size size,
  CustomPainter painter,
  LinearGradient original,
) async {
  final rect = Offset.zero & size;
  final before = await render(
    size,
    (canvas) =>
        canvas.drawRect(rect, Paint()..shader = original.createShader(rect)),
  );
  final after = await render(size, (canvas) => painter.paint(canvas, size));
  var maxError = 0;
  for (var i = 0; i < before.length; i++) {
    final error = (after[i] - before[i]).abs();
    if (error > maxError) maxError = error;
  }
  expect(maxError, lessThanOrEqualTo(2));
}

void main() {
  for (final skin in TvSkin.values) {
    test(
      '720p ${skin.name} matches the original three-stop gradient',
      () => compare(
        const Size(1280, 720),
        HomeBackdrop(skin),
        LinearGradient(
          begin: Alignment.topRight,
          end: Alignment.bottomLeft,
          colors: [skin.start, skin.surface, skin.end],
        ),
      ),
    );
  }
  for (final size in [const Size(250, 302), const Size(238, 268)]) {
    test('card backdrop matches the diagonal at $size', () async {
      for (final accent in const [
        Color(0xffff394d),
        Color(0xff46efac),
        Color(0xff36afff),
      ]) {
        for (final alpha in [90, 135]) {
          final start = Color.alphaBlend(
            accent.withAlpha(alpha),
            const Color(0xff020e0b),
          );
          await compare(
            size,
            CardBackdrop(start),
            LinearGradient(
              begin: Alignment.topLeft,
              end: Alignment.bottomRight,
              colors: [start, const Color(0xff061210)],
            ),
          );
        }
      }
    });
    test(
      'card shade matches the original at $size',
      () => compare(
        size,
        const CardShade(),
        const LinearGradient(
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
    );
  }
}
