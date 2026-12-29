import 'dart:async';

import 'package:flutter/rendering.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/analytics/collection.dart';
import 'package:room_planner_ar/features/consent/data/consent_store.dart';
import 'package:room_planner_ar/features/consent/domain/consent.dart';
import 'package:room_planner_ar/features/consent/presentation/consent_screen.dart';

import '../../support/fake_consent.dart';
import '../../support/one_time_app.dart';

const before = 'analytics_consentBeforeDataCollection';

void main() {
  late MemoryConsentStore store;
  late FakeCollection collection;
  var done = 0;

  setUp(() {
    store = MemoryConsentStore();
    collection = FakeCollection();
    done = 0;
  });

  Future<int Function()> open(
    WidgetTester tester, {
    TargetPlatform platform = TargetPlatform.android,
    bool online = true,
    double textScale = 1,
    double width = 390,
    double height = 844,
  }) async {
    final minimizer = await pumpOneTime(
      tester,
      ConsentScreen(onDone: () => done++),
      overrides: [
        consentStoreProvider.overrideWithValue(store),
        collectionControlProvider.overrideWithValue(collection),
      ],
      platform: platform,
      online: online,
      textScale: textScale,
      width: width,
      height: height,
    );
    return () => minimizer.calls;
  }

  Finder button(String label) => find.widgetWithText(FilledButton, label);

  for (final (label, granted) in [('Allow', true), ("Don't allow", false)]) {
    testWidgets(
      '${before}_${granted ? 'userGrantsConsentOnFirstLaunch' : 'userDeclinesConsent'}',
      (tester) async {
        await open(tester);
        await tester.tap(button(label));
        await tester.pumpAndSettle();

        expect(store.record, ConsentRecord(granted: granted));
        expect(done, 1);
        expect(find.byType(AlertDialog), findsNothing);
      },
    );
  }

  testWidgets('${before}_consentAskedWhileOffline', (tester) async {
    await open(tester, online: false);
    await tester.tap(button('Allow'));
    await tester.pumpAndSettle();

    expect(store.record, const ConsentRecord(granted: true));
    expect(collection.calls, ['accept', 'start fresh']);
    expect(done, 1);
  });

  testWidgets('${before}_theTwoAnswersAreEqual', (tester) async {
    await open(tester);
    final allow = tester.widget<FilledButton>(button('Allow'));
    final deny = tester.widget<FilledButton>(button("Don't allow"));

    Color? color(FilledButton b) => b.style!.backgroundColor!.resolve({});
    expect(color(allow), color(deny));
    expect(
      tester.getSize(button('Allow')),
      tester.getSize(button("Don't allow")),
    );
    expect(
      FocusManager.instance.primaryFocus?.context?.widget,
      isNot(isA<FilledButton>()),
    );
    expect(store.record, isNull);
    expect(collection.calls, isEmpty);
  });

  testWidgets('${before}_tapsAreIgnoredWhileTheAnswerIsSaved', (tester) async {
    store.gate = Completer<void>();
    await open(tester);
    await tester.tap(button('Allow'));
    await tester.tap(button("Don't allow"));
    await tester.pump();
    store.gate!.complete();
    await tester.pumpAndSettle();

    expect(store.written, [const ConsentRecord(granted: true)]);
    expect(done, 1);
  });

  for (final platform in [TargetPlatform.android, TargetPlatform.iOS]) {
    testWidgets('${before}_answerCannotBeStored_${platform.name}', (
      tester,
    ) async {
      store.failWrites = true;
      await open(tester, platform: platform);
      await tester.tap(button('Allow'));
      await tester.pumpAndSettle();

      expect(find.text('Choice not saved'), findsOneWidget);
      expect(done, 0);
      // A tap beside the dialog does nothing.
      await tester.tapAt(const Offset(5, 5));
      await tester.pumpAndSettle();
      expect(find.text('Choice not saved'), findsOneWidget);

      await tester.tap(find.text('Continue'));
      await tester.pumpAndSettle();

      expect(done, 1);
      expect(store.record, isNull);
      expect(collection.calls, isEmpty);
    });
  }

  testWidgets('${before}_androidBackOnTheFailureDialogContinues', (
    tester,
  ) async {
    store.failWrites = true;
    await open(tester);
    await tester.tap(button("Don't allow"));
    await tester.pumpAndSettle();

    await tester.binding.handlePopRoute();
    await tester.pumpAndSettle();

    expect(find.byType(AlertDialog), findsNothing);
    expect(done, 1);
  });

  testWidgets('${before}_androidBackOnTheConsentRequest', (tester) async {
    final minimized = await open(tester);
    await tester.binding.handlePopRoute();
    await tester.pumpAndSettle();

    expect(minimized(), 1);
    expect(find.byType(ConsentScreen), findsOneWidget);
    expect(store.record, isNull);
    expect(done, 0);
  });

  testWidgets('analytics_consentBeforeDataCollection_screenReaderOrder', (
    tester,
  ) async {
    final semantics = tester.ensureSemantics();
    await open(tester);

    final labels = [
      for (final node in tester.semantics.simulatedAccessibilityTraversal())
        if (node.label.isNotEmpty) node.label,
    ];
    expect(labels.first, 'Share usage data?');
    expect(labels.sublist(labels.length - 2), ['Allow', "Don't allow"]);
    expect(labels, hasLength(6));
    expect(
      tester.getSemantics(find.text('Share usage data?')),
      isSemantics(isHeader: true, namesRoute: true),
    );
    semantics.dispose();
  });

  for (final (platform, scale) in [
    (TargetPlatform.android, 2.0),
    (TargetPlatform.iOS, 3.1),
  ]) {
    testWidgets(
      'onboarding_oneTimeScreensSupportLargeText_consent_${platform.name}',
      (tester) async {
        await open(
          tester,
          platform: platform,
          textScale: scale,
          width: 320,
          height: 568,
        );
        for (final label in ['Allow', "Don't allow"]) {
          await tester.ensureVisible(button(label));
          await tester.pump();
          expect(button(label).hitTestable(), findsOneWidget);
        }
        for (final paragraph in tester.renderObjectList<RenderParagraph>(
          find.byType(RichText),
        )) {
          expect(paragraph.didExceedMaxLines, isFalse);
        }
        expect(tester.takeException(), isNull);
      },
    );
  }
}
