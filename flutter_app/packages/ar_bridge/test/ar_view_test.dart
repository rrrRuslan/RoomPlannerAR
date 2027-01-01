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

  testWidgets('arPlacement_moveAPlacedModel_androidTouchesGoToTheNativeView', (
    tester,
  ) async {
    final touches = <Object?>[];
    final messenger = tester.binding.defaultBinaryMessenger;
    messenger.setMockMethodCallHandler(SystemChannels.platform_views, (
      call,
    ) async {
      if (call.method == 'touch') touches.add(call.arguments);
      return null;
    });
    addTearDown(
      () => messenger.setMockMethodCallHandler(
        SystemChannels.platform_views,
        null,
      ),
    );
    var taps = 0;
    var drags = 0;
    debugDefaultTargetPlatformOverride = TargetPlatform.android;
    try {
      await tester.pumpWidget(
        Directionality(
          textDirection: TextDirection.ltr,
          // Something like the back swipe around the camera.
          child: GestureDetector(
            onHorizontalDragStart: (_) => drags++,
            child: Stack(
              children: [
                const Positioned.fill(child: ArView()),
                Positioned(
                  left: 0,
                  top: 0,
                  width: 100,
                  height: 100,
                  child: GestureDetector(
                    behavior: HitTestBehavior.opaque,
                    onTap: () => taps++,
                  ),
                ),
              ],
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();

      // A Flutter control over the camera keeps its touches.
      await tester.tapAt(const Offset(50, 50));
      await tester.pump();
      expect(taps, 1);
      expect(touches, isEmpty);

      // The finger is still down: a long press needs the touch at once.
      final finger = await tester.startGesture(const Offset(300, 300));
      await tester.pump();
      expect(touches, hasLength(1));
      await finger.moveBy(const Offset(80, 0));
      await finger.up();
      await tester.pump();
      expect(touches.length, greaterThan(2));
      expect(drags, 0);
    } finally {
      debugDefaultTargetPlatformOverride = null;
    }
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
