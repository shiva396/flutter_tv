import 'package:flutter/services.dart';
import 'package:flutter/widgets.dart';

import 'skins.dart';
import 'tv_controls.dart';

class DevicePanel extends StatefulWidget {
  const DevicePanel({super.key, required this.skin});
  final ValueNotifier<TvSkin> skin;
  @override
  State<DevicePanel> createState() => _DevicePanelState();
}

class _DevicePanelState extends State<DevicePanel> {
  Map<String, String> info = {};
  int selected = 0;
  bool busy = false;
  String? message;

  @override
  void initState() {
    super.initState();
    _run(0);
  }

  Future<void> _run(int i) async {
    if (busy) return;
    final next =
        TvSkin.values[(widget.skin.value.index + 1) % TvSkin.values.length];
    setState(() {
      busy = true;
      message = switch (i) {
        0 => 'Reading Android services…',
        1 => 'Playing a short beep…',
        2 => 'Speak now   ·   2 seconds',
        _ => 'Saving…',
      };
    });
    String? result;
    try {
      if (i == 0) {
        final values = await TvServices.device();
        if (!mounted) return;
        info = values;
        if (values.isEmpty) result = 'Device details unavailable';
      } else if (i == 3) {
        await TvServices.saveSkin(next.name);
        if (!mounted) return;
        widget.skin.value = next;
        result = 'Skin saved   ·   ${next.label}';
      } else {
        result = await TvServices.check(i == 1 ? 'tone' : 'mic');
      }
    } catch (_) {
      result = 'This feature is unavailable on this TV.';
    }
    if (mounted) {
      setState(() {
        message = result;
        busy = false;
      });
    }
  }

  @override
  Widget build(BuildContext context) {
    final skin = widget.skin.value;
    final labels = [
      'Refresh',
      'Speaker',
      'Microphone',
      'Skin   ·   ${skin.label}',
    ];
    const tips = [
      'Read current memory and storage',
      'Play a short tone at the current media volume',
      'Measure the level for two seconds. No audio saved.',
      'Press OK to cycle through launcher skins',
    ];
    return Focus(
      autofocus: true,
      onKeyEvent: (_, e) {
        if (e is! KeyDownEvent) return KeyEventResult.ignored;
        final key = e.logicalKey;
        if (key == LogicalKeyboardKey.arrowDown ||
            key == LogicalKeyboardKey.arrowUp) {
          setState(() {
            selected = (selected + (key == LogicalKeyboardKey.arrowUp ? -1 : 1))
                .clamp(0, labels.length - 1);
            if (!busy) message = null;
          });
        } else if (key == LogicalKeyboardKey.enter ||
            key == LogicalKeyboardKey.select ||
            key == LogicalKeyboardKey.numpadEnter) {
          _run(selected);
        } else {
          return KeyEventResult.ignored;
        }
        return KeyEventResult.handled;
      },
      child: ColoredBox(
        color: skin.surface,
        child: FittedBox(
          child: Container(
            width: 1280,
            height: 720,
            decoration: BoxDecoration(
              gradient: LinearGradient(
                colors: [skin.surface, skin.end, skin.start],
              ),
            ),
            padding: const EdgeInsets.fromLTRB(72, 48, 72, 38),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  'FLUTTER TV    /    SYSTEM',
                  style: TextStyle(
                    color: skin.accent,
                    letterSpacing: 2,
                    fontSize: 17,
                  ),
                ),
                const SizedBox(height: 12),
                const Text(
                  'About this TV',
                  style: TextStyle(fontSize: 40, fontWeight: FontWeight.bold),
                ),
                const SizedBox(height: 30),
                Expanded(
                  child: Row(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Expanded(
                        child: Column(
                          children: [
                            for (final entry in info.entries)
                              Container(
                                height: 41,
                                decoration: const BoxDecoration(
                                  border: Border(
                                    bottom: BorderSide(
                                      color: Color(0x22ffffff),
                                    ),
                                  ),
                                ),
                                child: Row(
                                  children: [
                                    SizedBox(
                                      width: 180,
                                      child: Text(
                                        entry.key,
                                        style: const TextStyle(
                                          fontSize: 19,
                                          color: Color(0xffb9c8d3),
                                        ),
                                      ),
                                    ),
                                    Expanded(
                                      child: Text(
                                        entry.value,
                                        maxLines: 1,
                                        overflow: TextOverflow.ellipsis,
                                        style: const TextStyle(fontSize: 20),
                                      ),
                                    ),
                                  ],
                                ),
                              ),
                          ],
                        ),
                      ),
                      const SizedBox(width: 58),
                      SizedBox(
                        width: 330,
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            for (final (i, name) in labels.indexed)
                              GestureDetector(
                                onTap: () {
                                  setState(() => selected = i);
                                  _run(i);
                                },
                                child: Container(
                                  height: 60,
                                  alignment: Alignment.centerLeft,
                                  margin: const EdgeInsets.only(bottom: 12),
                                  padding: const EdgeInsets.symmetric(
                                    horizontal: 22,
                                  ),
                                  decoration: BoxDecoration(
                                    color: i == selected
                                        ? skin.accent
                                        : const Color(0x18ffffff),
                                    borderRadius: BorderRadius.circular(12),
                                  ),
                                  child: Text(
                                    name,
                                    style: TextStyle(
                                      fontSize: 21,
                                      fontWeight: FontWeight.w600,
                                      color: i == selected
                                          ? skin.surface
                                          : const Color(0xffffffff),
                                    ),
                                  ),
                                ),
                              ),
                            const SizedBox(height: 12),
                            Text(
                              message ?? tips[selected],
                              style: const TextStyle(
                                fontSize: 19,
                                height: 1.35,
                              ),
                            ),
                          ],
                        ),
                      ),
                    ],
                  ),
                ),
                Text(
                  '↑ ↓   Move          OK   Select          Back   Close',
                  style: TextStyle(fontSize: 18, color: skin.accent),
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }
}
