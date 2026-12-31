import 'dart:async';
import 'dart:ui' show Tristate;

import 'package:cupertino_ui/cupertino_ui.dart';
import 'package:flutter/rendering.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/features/connectivity/presentation/connectivity_banner_view.dart';
import 'package:room_planner_ar/features/consent/domain/consent.dart';
import 'package:room_planner_ar/features/consent/presentation/privacy_screen.dart';
import 'package:room_planner_ar/features/launch/domain/launch_part.dart';
import 'package:room_planner_ar/features/launch/domain/launch_snapshot.dart';

import '../../support/guide_screens.dart';
import '../../support/privacy.dart';

const changed = 'analytics_consentCanBeChangedLater';

const failedOn =
    'Your choice was not saved. Analytics and crash reports are still on.';
const failedOff =
    'Your choice was not saved. Analytics and crash reports are still off.';

GuideScreens _screens({
  bool granted = false,
  bool online = true,
  TargetPlatform platform = TargetPlatform.android,
  LaunchSnapshot? snapshot,
}) {
  final screens = GuideScreens(
    online: online,
    platform: platform,
    snapshot: snapshot,
  );
  screens.consent.record = ConsentRecord(granted: granted);
  return screens;
}

bool _on(WidgetTester tester) =>
    tester.widget<Switch>(find.byType(Switch)).value;

Future<void> _toggle(WidgetTester tester) async {
  await tester.tap(find.text('Analytics and crash reports'));
  await settleGuide(tester);
}

void main() {
  testWidgets('${changed}_userRevokesConsent', (tester) async {
    final screens = _screens(granted: true);
    await screens.pump(tester);
    await openPrivacy(tester);
    expect(_on(tester), isTrue);
    screens.collection.calls.clear();

    await _toggle(tester);

    expect(_on(tester), isFalse);
    expect(screens.consent.record!.granted, isFalse);
    expect(screens.consent.record!.cleanupPending, isTrue);
    expect(screens.collection.calls, ['drop', 'stop']);
  });

  testWidgets('${changed}_userGrantsConsentAfterDeclining', (tester) async {
    final screens = _screens();
    await screens.pump(tester);
    await openPrivacy(tester);
    expect(_on(tester), isFalse);
    screens.collection.calls.clear();

    await _toggle(tester);

    expect(_on(tester), isTrue);
    expect(screens.consent.record!.granted, isTrue);
    expect(screens.collection.calls, ['accept', 'start fresh']);
  });

  testWidgets('${changed}_consentSettingCannotBeStored_turningOff', (
    tester,
  ) async {
    final screens = _screens(granted: true);
    await screens.pump(tester);
    await openPrivacy(tester);
    screens.consent.failWrites = true;

    await _toggle(tester);

    expect(_on(tester), isTrue);
    expect(find.text(failedOn), findsOneWidget);
    expect(screens.consent.record!.granted, isTrue);
  });

  testWidgets('${changed}_consentSettingCannotBeStored_turningOn', (
    tester,
  ) async {
    final screens = _screens();
    await screens.pump(tester);
    await openPrivacy(tester);
    screens.consent.failWrites = true;
    screens.collection.calls.clear();

    await _toggle(tester);

    expect(_on(tester), isFalse);
    expect(find.text(failedOff), findsOneWidget);
    expect(screens.collection.calls, isNot(contains('start fresh')));
  });

  testWidgets('${changed}_secondTapWhileSavingIsIgnored', (tester) async {
    final screens = _screens();
    await screens.pump(tester);
    await openPrivacy(tester);
    final gate = screens.consent.gate = Completer<void>();

    await _toggle(tester);
    // The new position at once.
    expect(_on(tester), isTrue);
    await _toggle(tester);
    gate.complete();
    await settleGuide(tester);

    expect(screens.consent.written, hasLength(1));
    expect(_on(tester), isTrue);
  });

  testWidgets('${changed}_consentRevokedWhileOffline', (tester) async {
    final screens = _screens(granted: true, online: false);
    await screens.pump(tester);
    await openPrivacy(tester);

    await _toggle(tester);

    expect(_on(tester), isFalse);
    expect(screens.consent.record!.granted, isFalse);
    expect(find.text(failedOn), findsNothing);
  });

  testWidgets('${changed}_privacyOfflineBannerDoesNotCoverTheSwitch', (
    tester,
  ) async {
    final screens = _screens(online: false);
    await screens.pump(tester);
    await openPrivacy(tester);
    // The banner comes after two seconds offline.
    await tester.pump(const Duration(seconds: 2));
    await settleGuide(tester);

    final banner = tester.getRect(find.byType(ConnectivityBannerView));
    final label = tester.getRect(find.text('Analytics and crash reports'));
    expect(label.top, greaterThanOrEqualTo(banner.bottom));
  });

  final states = {
    'loading': () => guideSnapshot(null, attempt: AttemptStatus.running),
    'empty': () => guideSnapshot([]),
    'error': () => guideSnapshot(null, failure: PartFailure.server),
    'offline': () => guideSnapshot(null, failure: PartFailure.offline),
    'content': () => guideSnapshot(someTopics()),
  };
  for (final MapEntry(key: name, value: snapshot) in states.entries) {
    testWidgets('${changed}_privacyIsReachableWithoutGuideContent_$name', (
      tester,
    ) async {
      final screens = _screens(snapshot: snapshot());
      await screens.pump(tester);

      await openPrivacy(tester);

      expect(find.byType(PrivacyScreen), findsOneWidget);
      expect(find.byType(Switch), findsOneWidget);
    });

    testWidgets('${changed}_privacyRowIsReachableWithTheLargestFont_$name', (
      tester,
    ) async {
      final screens = _screens(snapshot: snapshot());
      await screens.pump(tester, textScale: 3.2, width: 320, height: 568);

      await openPrivacy(tester);

      expect(find.byType(PrivacyScreen), findsOneWidget);
      expect(tester.takeException(), isNull);
      // The control is under its label.
      expect(
        tester.getTopLeft(find.byType(Switch)).dy,
        greaterThan(
          tester.getBottomLeft(find.text('Analytics and crash reports')).dy,
        ),
      );
    });
  }

  testWidgets('${changed}_privacySwitchIsOneToggleForAScreenReader', (
    tester,
  ) async {
    final handle = tester.ensureSemantics();
    final screens = _screens(granted: true);
    await screens.pump(tester);
    await openPrivacy(tester);

    final node = tester.getSemantics(
      find.bySemanticsLabel('Analytics and crash reports'),
    );
    final data = node.getSemanticsData();
    expect(data.flagsCollection.isToggled, Tristate.isTrue);
    // Without it iOS reads a switch as dimmed.
    expect(data.flagsCollection.isEnabled, Tristate.isTrue);
    expect(data.hasAction(SemanticsAction.tap), isTrue);
    handle.dispose();
  });

  testWidgets('${changed}_menuRowsAreEnabledForAScreenReader', (tester) async {
    final handle = tester.ensureSemantics();
    final screens = _screens();
    await screens.pump(tester);

    for (final label in ['Creating the First Session', 'Privacy']) {
      final data = tester
          .getSemantics(find.text(label).last)
          .getSemanticsData();
      expect(data.flagsCollection.isEnabled, Tristate.isTrue, reason: label);
    }
    handle.dispose();
  });

  testWidgets('${changed}_privacyOnIosHasTheSystemSwitch', (tester) async {
    final screens = _screens(platform: TargetPlatform.iOS);
    await screens.pump(tester);
    await openPrivacy(tester);

    expect(find.byType(CupertinoSwitch), findsOneWidget);
    await _toggle(tester);
    expect(screens.consent.record!.granted, isTrue);
  });

  group('screen reader', () {
    int row(WidgetTester tester) =>
        tester.getSemantics(find.text('Privacy').last).id;

    testWidgets('${changed}_focusStartsOnTheTitleOfPrivacy', (tester) async {
      final semantics = tester.ensureSemantics();
      final focused = _focusEvents(tester);
      final screens = _screens();
      await screens.pump(tester);
      await openPrivacy(tester);

      expect(focused.last, tester.getSemantics(find.text('Privacy').last).id);
      semantics.dispose();
    });

    testWidgets('${changed}_focusReturnsToThePrivacyRow', (tester) async {
      final semantics = tester.ensureSemantics();
      final focused = _focusEvents(tester);
      final screens = _screens();
      await screens.pump(tester);
      await openPrivacy(tester);

      await tester.pageBack();
      await settleGuide(tester);

      expect(focused.last, row(tester));
      semantics.dispose();
    });

    testWidgets('${changed}_focusStaysOnThePrivacyRowWhenTheMenuChanges', (
      tester,
    ) async {
      final semantics = tester.ensureSemantics();
      final focused = _focusEvents(tester);
      final screens = _screens(snapshot: guideSnapshot([]));
      await screens.pump(tester);
      final before = row(tester);
      tester.binding.performSemanticsAction(
        SemanticsActionEvent(
          type: SemanticsAction.didGainAccessibilityFocus,
          nodeId: before,
          viewId: tester.view.viewId,
        ),
      );

      screens.loader.set(guideSnapshot(someTopics()));
      await settleGuide(tester);

      expect(row(tester), before);
      expect(focused.where((id) => id != before), isEmpty);
      semantics.dispose();
    });

    for (final MapEntry(key: name, value: snapshot) in states.entries) {
      testWidgets('${changed}_privacyIsLastInTheMenu_$name', (tester) async {
        final semantics = tester.ensureSemantics();
        final screens = _screens(snapshot: snapshot());
        await screens.pump(tester);

        final labels = [
          for (final node in tester.semantics.simulatedAccessibilityTraversal())
            if (node.label.isNotEmpty) node.label,
        ];
        expect(labels.last, 'Privacy');
        semantics.dispose();
      });
    }
  });
}

/// Ids of the nodes a screen reader was moved to.
List<int> _focusEvents(WidgetTester tester) {
  final focused = <int>[];
  final messenger = tester.binding.defaultBinaryMessenger;
  messenger.setMockDecodedMessageHandler<Object?>(
    SystemChannels.accessibility,
    (message) async {
      if (message case {'type': 'focus', 'nodeId': final int node}) {
        focused.add(node);
      }
      return null;
    },
  );
  addTearDown(
    () => messenger.setMockDecodedMessageHandler<Object?>(
      SystemChannels.accessibility,
      null,
    ),
  );
  return focused;
}
