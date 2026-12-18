import 'package:flutter/widgets.dart';

import 'apps.dart';
import 'navigation/tv_grid.dart';

const castId = 'local:cast';
const miracastPackage = 'com.hisilicon.miracast';
const mirrorPackage = 'com.nero.swiftlink.mirror.tv';

Map<String, AppEntry> receivers(Iterable<AppEntry> apps) {
  final result = <String, AppEntry>{};
  for (final app in apps) {
    final package = app.id.split('/').first;
    if (package == miracastPackage || package == mirrorPackage) {
      result.putIfAbsent(package, () => app);
    }
  }
  return result;
}

class CastScreen extends StatefulWidget {
  const CastScreen({super.key, required this.apps, required this.available});
  final AppCatalog apps;
  final Map<String, AppEntry> available;
  @override
  State<CastScreen> createState() => _CastScreenState();
}

class _CastScreenState extends State<CastScreen> {
  bool _opening = false;
  bool _failed = false;

  Future<void> _open(String package) async {
    if (_opening) return;
    setState(() {
      _opening = true;
      _failed = false;
    });
    try {
      await widget.apps.launch(widget.available[package]!.id);
    } catch (_) {
      _failed = true;
    } finally {
      if (mounted) setState(() => _opening = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final options = [
      miracastPackage,
      mirrorPackage,
    ].where(widget.available.containsKey).toList();
    return ColoredBox(
      color: const Color(0xff0b101a),
      child: DefaultTextStyle(
        style: const TextStyle(color: Color(0xfff6f8ff), fontSize: 22),
        child: FittedBox(
          child: SizedBox(
            width: 1280,
            height: 720,
            child: Padding(
              padding: const EdgeInsets.fromLTRB(64, 48, 64, 40),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  const Text(
                    'Cast screen',
                    style: TextStyle(
                      fontSize: 52,
                      fontWeight: FontWeight.w900,
                      letterSpacing: -1.5,
                    ),
                  ),
                  const SizedBox(height: 10),
                  const Text(
                    'Choose a receiver, then start mirroring from your phone.',
                  ),
                  const SizedBox(height: 34),
                  Expanded(
                    child: TvGrid<String>(
                      items: options,
                      columns: 2,
                      spacing: 18,
                      aspectRatio: 1.29,
                      onActivate: _open,
                      tileBuilder: (_, id, focused) {
                        final direct = id == miracastPackage;
                        final steps = direct
                            ? [
                                'Open Miracast on this TV.',
                                'On Android, open Smart View or Wireless Display if available.',
                                'Select this TV and confirm.',
                              ]
                            : [
                                'Use the same Wi-Fi on both devices.',
                                'Open 1001 TVs on both devices. Fees may apply.',
                                'In the phone app, tap Screen Mirroring and scan the TV code.',
                              ];
                        return Container(
                          decoration: BoxDecoration(
                            borderRadius: BorderRadius.circular(26),
                            border: Border.all(
                              color: focused
                                  ? const Color(0xff85ffe0)
                                  : const Color(0x00000000),
                              width: 5,
                            ),
                          ),
                          padding: const EdgeInsets.all(4),
                          child: DecoratedBox(
                            decoration: BoxDecoration(
                              color: direct
                                  ? const Color(0xff095777)
                                  : const Color(0xff372c61),
                              borderRadius: BorderRadius.circular(18),
                            ),
                            child: Padding(
                              padding: const EdgeInsets.all(25),
                              child: DefaultTextStyle(
                                style: const TextStyle(
                                  color: Color(0xffffffff),
                                  fontSize: 20,
                                  height: 1.16,
                                ),
                                child: Column(
                                  crossAxisAlignment: CrossAxisAlignment.start,
                                  children: [
                                    Text(
                                      direct ? 'ANDROID' : 'IPHONE + ANDROID',
                                      style: const TextStyle(
                                        fontWeight: FontWeight.w800,
                                        fontSize: 16,
                                        letterSpacing: 1.5,
                                      ),
                                    ),
                                    Text(
                                      direct ? 'Miracast' : '1001 TVs',
                                      style: const TextStyle(
                                        fontSize: 36,
                                        fontWeight: FontWeight.w800,
                                      ),
                                    ),
                                    const SizedBox(height: 18),
                                    for (final (i, step) in steps.indexed)
                                      Padding(
                                        padding: const EdgeInsets.only(
                                          bottom: 12,
                                        ),
                                        child: Row(
                                          crossAxisAlignment:
                                              CrossAxisAlignment.start,
                                          children: [
                                            Text(
                                              '${i + 1}.  ',
                                              style: const TextStyle(
                                                fontWeight: FontWeight.bold,
                                              ),
                                            ),
                                            Expanded(child: Text(step)),
                                          ],
                                        ),
                                      ),
                                    const Spacer(),
                                    Text(
                                      focused
                                          ? 'OK   Open receiver'
                                          : 'Select to open',
                                      style: const TextStyle(
                                        fontWeight: FontWeight.w800,
                                      ),
                                    ),
                                  ],
                                ),
                              ),
                            ),
                          ),
                        );
                      },
                    ),
                  ),
                  Text(
                    _failed
                        ? 'Could not open the receiver. Press Back and try again.'
                        : _opening
                        ? 'Opening receiver…'
                        : 'Back to home     •     Only accept connections from devices you recognize.',
                    style: const TextStyle(fontSize: 20),
                  ),
                ],
              ),
            ),
          ),
        ),
      ),
    );
  }
}
