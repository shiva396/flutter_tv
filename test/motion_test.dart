import 'dart:io';
import 'dart:ui';

import 'package:flutter_test/flutter_test.dart';
import 'package:lottie/lottie.dart';

Future<List<int>> paintFrame(LottieDrawable clip, double progress) async {
  final recorder = PictureRecorder();
  clip.setProgress(progress);
  clip.draw(Canvas(recorder), const Rect.fromLTWH(0, 0, 64, 64));
  final picture = recorder.endRecording();
  final image = await picture.toImage(64, 64);
  final pixels = await image.toByteData();
  image.dispose();
  picture.dispose();
  return pixels!.buffer.asUint8List();
}

void main() {
  test(
    'all six local focus clips decode and finish in under a second',
    () async {
      for (final name in [
        'library',
        'play',
        'controls',
        'cast',
        'sun',
        'open',
      ]) {
        final clip = await LottieComposition.fromBytes(
          await File('assets/motion/$name.json').readAsBytes(),
        );
        expect(clip.layers, isNotEmpty);
        expect(clip.duration.inMilliseconds, inInclusiveRange(800, 950));
        expect(clip.frameRate, 18);
        final drawable = LottieDrawable(clip);
        final start = await paintFrame(drawable, 0);
        final middle = await paintFrame(drawable, .375);
        expect(middle.any((byte) => byte != 0), isTrue, reason: name);
        expect(start, isNot(orderedEquals(middle)), reason: name);
      }
    },
  );
}
