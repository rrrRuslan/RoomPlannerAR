import 'package:ar_bridge/ar_bridge.dart';
import 'package:flutter/foundation.dart';
import 'package:flutter/gestures.dart';
import 'package:flutter/services.dart';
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

  testWidgets(
    'arSessionSetup_arSessionStartStates_androidCameraUsesHybridComposition',
    (tester) async {
      final created = <Map<Object?, Object?>>[];
      final messenger = tester.binding.defaultBinaryMessenger;
      messenger.setMockMethodCallHandler(SystemChannels.platform_views, (
        call,
      ) async {
        if (call.method == 'create') {
          created.add(call.arguments as Map<Object?, Object?>);
        }
        return null;
      });
      addTearDown(
        () => messenger.setMockMethodCallHandler(
          SystemChannels.platform_views,
          null,
        ),
      );

      await pumpArView(tester, TargetPlatform.android);

      expect(created.single['viewType'], ArView.viewType);
      expect(created.single['hybrid'], isTrue);
    },
  );

  testWidgets('skeleton_arBridge_arViewUsesUiKitPlatformView', (tester) async {
    await pumpArView(tester, TargetPlatform.iOS);

    final view = tester.widget<UiKitView>(find.byType(UiKitView));
    expect(view.viewType, ArView.viewType);
  });

  testWidgets('arPlacement_moveAPlacedModel_touchesGoToTheNativeView', (
    tester,
  ) async {
    await pumpArView(tester, TargetPlatform.iOS);

    final view = tester.widget<UiKitView>(find.byType(UiKitView));
    expect(
      view.gestureRecognizers!.single.constructor(),
      isA<EagerGestureRecognizer>(),
    );
  });

  testWidgets('skeleton_arBridge_arViewIsEmptyOnOtherPlatforms', (
    tester,
  ) async {
    await pumpArView(tester, TargetPlatform.linux);

    expect(find.byType(PlatformViewLink), findsNothing);
    expect(find.byType(UiKitView), findsNothing);
  });
}
