import 'package:ar_bridge/ar_bridge.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

import '../../support/editor_app.dart';
import '../../support/icon_font.dart';

void main() {
  setUpAll(loadTextFont);

  testWidgets('arPlacement_selectAPlacedModel_touchesReachTheCamera', (
    tester,
  ) async {
    var touches = 0;
    await pumpEditor(
      tester,
      mode: const EditorPending(
        modelId: 'm',
        surface: ModelSurface.floor,
        surfaceFits: false,
        canConfirm: false,
      ),
      camera: Listener(
        behavior: HitTestBehavior.opaque,
        onPointerDown: (_) => touches++,
        child: const SizedBox.expand(),
      ),
    );
    final message = tester.getRect(
      find.text('Choose a spot, then tap the check mark'),
    );
    final remove = tester.getRect(find.byIcon(Icons.delete));
    final place = tester.getRect(find.byIcon(Icons.check));
    for (final point in [
      // The message, the middle of the screen, the margin beside the panel.
      message.center,
      const Offset(195, 400),
      Offset(4, place.center.dy),
      // The panel between two buttons.
      Offset((remove.right + place.left) / 2, place.center.dy),
    ]) {
      final before = touches;
      await tester.tapAt(point);
      expect(touches, before + 1, reason: '$point');
    }
    final before = touches;
    await tester.tapAt(place.center);
    expect(touches, before);
  });
}
