import 'package:flutter/widgets.dart';

import 'navigation/tv_grid.dart';
import 'scene.dart';
import 'theme.dart';

class Gallery extends StatelessWidget {
  const Gallery({super.key});

  @override
  Widget build(BuildContext context) => ColoredBox(
    color: background,
    child: Padding(
      padding: const EdgeInsets.symmetric(horizontal: 64, vertical: 36),
      child: FittedBox(
        child: SizedBox(
          width: 1120,
          height: 580,
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              const Text(
                'Flutter TV',
                style: TextStyle(
                  color: mint,
                  fontSize: 24,
                  fontWeight: FontWeight.w600,
                ),
              ),
              const SizedBox(height: 6),
              const Text(
                'Landscapes',
                style: TextStyle(fontSize: 48, fontWeight: FontWeight.bold),
              ),
              const SizedBox(height: 30),
              Expanded(
                child: TvGrid<Scene>(
                  items: Scene.values,
                  columns: 4,
                  onActivate: (scene) => Navigator.of(context).push(
                    PageRouteBuilder<void>(
                      transitionDuration: Duration.zero,
                      reverseTransitionDuration: Duration.zero,
                      pageBuilder: (_, _, _) => CustomPaint(
                        painter: Landscape(scene),
                        child: const Align(
                          alignment: Alignment(0, -.85),
                          child: Text(
                            'Back to return',
                            style: TextStyle(
                              fontSize: 22,
                              shadows: [Shadow(blurRadius: 6)],
                            ),
                          ),
                        ),
                      ),
                    ),
                  ),
                  tileBuilder: (_, scene, focused) => _Tile(scene, focused),
                ),
              ),
              const Row(
                children: [
                  KeyHint('D-pad', 'Move'),
                  SizedBox(width: 32),
                  KeyHint('OK', 'Open'),
                  Spacer(),
                  KeyHint('Back', 'Exit'),
                ],
              ),
            ],
          ),
        ),
      ),
    ),
  );
}

class _Tile extends StatelessWidget {
  const _Tile(this.scene, this.focused);
  final Scene scene;
  final bool focused;

  @override
  Widget build(BuildContext context) => DecoratedBox(
    decoration: BoxDecoration(
      borderRadius: BorderRadius.circular(18),
      border: focused ? Border.all(color: mint, width: 5) : null,
    ),
    child: Padding(
      padding: const EdgeInsets.all(9),
      child: ClipRRect(
        borderRadius: BorderRadius.circular(10),
        child: CustomPaint(
          painter: Landscape(scene),
          child: Container(
            alignment: Alignment.bottomLeft,
            padding: const EdgeInsets.all(16),
            decoration: const BoxDecoration(
              gradient: LinearGradient(
                begin: Alignment.topCenter,
                end: Alignment.bottomCenter,
                colors: [Color(0x00040918), Color(0xd9040918)],
                stops: [.45, 1],
              ),
            ),
            child: Text(
              scene.title,
              style: const TextStyle(fontSize: 23, fontWeight: FontWeight.w600),
            ),
          ),
        ),
      ),
    ),
  );
}
