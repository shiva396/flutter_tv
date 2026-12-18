import 'package:flutter_test/flutter_test.dart';
import 'package:flutter_tv/apps.dart';
import 'package:flutter_tv/dashboard.dart';

void main() {
  const controls = AppEntry(controlsId, 'TV controls');
  const gallery = AppEntry(galleryId, 'Landscapes');

  test(
    'installed shortcuts stay unique and unavailable apps leave no dead cards',
    () {
      const video = AppEntry('com.google.android.youtube.tv/Player', 'Video');
      final entries = {
        controlsId: controls,
        galleryId: gallery,
        for (int i = 0; i < 10; i++) 'id$i': AppEntry('id$i', 'App $i'),
        video.id: video,
      };
      final cards = shortcuts(entries);
      expect(cards.length, 4);
      expect(cards.first, video);
      expect(cards.last.id, libraryId);
      expect(cards.map((card) => card.id).toSet().length, cards.length);
      entries.remove(video.id);
      expect(shortcuts(entries), isNot(contains(video)));
      expect(
        shortcuts({controlsId: controls, galleryId: gallery})
            .map((app) => app.id),
        [controlsId, galleryId, libraryId],
      );
    },
  );
}
