import 'dart:async';

import 'package:material_ui/material_ui.dart';

/// Over the gallery while items are being deleted (`gallery.md`, 3.9): taps
/// are ignored at once, so that nothing is deleted twice; after 300 ms the
/// screen is dimmed with a spinner.
class GalleryDeleteProgress extends StatefulWidget {
  const GalleryDeleteProgress({super.key});

  @override
  State<GalleryDeleteProgress> createState() => _GalleryDeleteProgressState();
}

class _GalleryDeleteProgressState extends State<GalleryDeleteProgress> {
  bool _shown = false;
  late final Timer _delay;

  @override
  void initState() {
    super.initState();
    _delay = Timer(
      const Duration(milliseconds: 300),
      () => setState(() => _shown = true),
    );
  }

  @override
  void dispose() {
    _delay.cancel();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return BlockSemantics(
      child: Stack(
        children: [
          ModalBarrier(dismissible: false, color: _shown ? scheme.scrim : null),
          if (_shown)
            Center(
              child: SizedBox.square(
                dimension: 32,
                child: CircularProgressIndicator.adaptive(
                  valueColor: AlwaysStoppedAnimation(scheme.primary),
                ),
              ),
            ),
        ],
      ),
    );
  }
}
