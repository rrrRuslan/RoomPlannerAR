import 'package:ar_bridge/ar_bridge.dart';
import 'package:flutter/foundation.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  Future<void> pumpArView(WidgetTester tester, TargetPlatform platform) async {
    debugDefaultTargetPlatformOverride = platform;
    try {
      await tester.pumpWidget(
        const Directionality(textDirection: TextDirection.ltr, child: ArView()),
      );
    } finally {
      debugDefaultTargetPlatformOverride = null;
    }
  }

  testWidgets('skeleton_arBridge_arViewUsesAndroidPlatformView', (
    tester,
  ) async {
    await pumpArView(tester, TargetPlatform.android);

    final view = tester.widget<AndroidView>(find.byType(AndroidView));
    expect(view.viewType, ArView.viewType);
  });

  testWidgets('skeleton_arBridge_arViewUsesUiKitPlatformView', (tester) async {
    await pumpArView(tester, TargetPlatform.iOS);

    final view = tester.widget<UiKitView>(find.byType(UiKitView));
    expect(view.viewType, ArView.viewType);
  });

  testWidgets('skeleton_arBridge_arViewIsEmptyOnOtherPlatforms', (
    tester,
  ) async {
    await pumpArView(tester, TargetPlatform.linux);

    expect(find.byType(AndroidView), findsNothing);
    expect(find.byType(UiKitView), findsNothing);
  });
}
