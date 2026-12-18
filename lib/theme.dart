import 'package:flutter/widgets.dart';

const mint = Color(0xff76f0cf);
const background = Color(0xff101923);

class KeyHint extends StatelessWidget {
  const KeyHint(this.button, this.action, {super.key});
  final String button, action;

  @override
  Widget build(BuildContext context) => Row(
    children: [
      DecoratedBox(
        decoration: BoxDecoration(
          borderRadius: BorderRadius.circular(7),
          color: const Color(0xff2b3845),
        ),
        child: Padding(
          padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 5),
          child: Text(
            button,
            style: const TextStyle(fontSize: 19, fontWeight: FontWeight.bold),
          ),
        ),
      ),
      const SizedBox(width: 10),
      Text(
        action,
        style: const TextStyle(fontSize: 20, color: Color(0xffbed0de)),
      ),
    ],
  );
}
