import 'package:flutter/rendering.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:mocktail/mocktail.dart';
import 'package:room_planner_ar/app/router.dart';
import 'package:room_planner_ar/core/platform/connectivity.dart';
import 'package:room_planner_ar/core/ui/app_theme.dart';
import 'package:room_planner_ar/features/catalog/data/catalog_image_store.dart';
import 'package:room_planner_ar/features/catalog/data/catalog_providers.dart';
import 'package:room_planner_ar/features/gallery/data/gallery_repository.dart';
import 'package:room_planner_ar/features/gallery/domain/gallery_item.dart';
import 'package:room_planner_ar/features/guide/presentation/guide_player_screen.dart';
import 'package:room_planner_ar/features/guide/presentation/guide_screen.dart';
import 'package:room_planner_ar/features/launch/data/launch_cache.dart';
import 'package:room_planner_ar/features/launch/data/launch_providers.dart';
import 'package:room_planner_ar/features/launch/data/launch_remote.dart';
import 'package:room_planner_ar/features/launch/domain/launch_part.dart';
import 'package:room_planner_ar/features/launch/domain/launch_snapshot.dart';
import 'package:room_planner_ar/features/launch/presentation/launch_loader.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

import '../../support/fake_ar_bridge.dart';
import '../../support/fake_connectivity.dart';
import '../../support/guide_screens.dart';
import '../../support/launch_app.dart';
import '../../support/launch_fixtures.dart';

class _Gallery extends Mock implements GalleryRepository {}

const entry = 'userGuide_guideEntryOnTheMainScreen';
const sections = 'userGuide_guideMenuSections';
const scans = 'userGuide_scansSectionFollowsScansModeAvailability';
const states = 'userGuide_guideMenuStates';
const accessible = 'userGuide_guideScreensAreAccessible';

/// The routes of the app, opened on the main screen with the guide in the
/// launch cache.
Future<void> openMainScreen(WidgetTester tester, {bool online = true}) async {
  phoneSurface(tester);
  final bodies = {
    ...validBodies(),
    LaunchPart.guide: jsonBytes({'topics': someTopics()}),
  };
  final repository = _Gallery();
  registerFallbackValue(GalleryItemKind.design);
  when(() => repository.list(any())).thenAnswer(
    (_) async => [
      GalleryItem(
        id: '1',
        name: 'Kitchen',
        kind: GalleryItemKind.design,
        savedAt: DateTime.utc(2026),
      ),
    ],
  );
  late ProviderContainer container;
  await tester.pumpWidget(
    ProviderScope(
      overrides: [
        galleryRepositoryProvider.overrideWithValue(repository),
        connectivitySourceProvider.overrideWithValue(
          FakeConnectivitySource(online: online),
        ),
        launchCacheProvider.overrideWith(
          (ref) async => MemoryLaunchCache({
            for (final e in bodies.entries) e.key: storedPart(e.value),
          }) as LaunchCache,
        ),
        launchRemoteProvider.overrideWithValue(
          FakeLaunchRemote(bodies: bodies) as LaunchRemote,
        ),
        assetOriginProvider.overrideWithValue(null),
        catalogImageProvider.overrideWith((ref, url) async => null),
      ],
      child: Consumer(
        builder: (context, ref, _) {
          container = ProviderScope.containerOf(context);
          return MaterialApp.router(
            theme: AppTheme.light(),
            routerConfig: ref.watch(appRouterProvider),
            supportedLocales: AppLocalizations.supportedLocales,
            localizationsDelegates: AppLocalizations.localizationsDelegates,
          );
        },
      ),
    ),
  );
  await tester.pump();
  // What the launch screen does, without its splash.
  container.read(appRouterProvider).go(AppRoutes.gallery);
  await container.read(launchLoaderProvider.notifier).start();
  await settleGuide(tester);
}

Future<void> openGuide(WidgetTester tester) async {
  debugPrint(
    '${find.byType(Text).evaluate().map((e) => (e.widget as Text).data).toList()}',
  );
  await tester.tap(find.byTooltip('Open guide'));
  await settleGuide(tester);
}

double top(WidgetTester tester, String text) =>
    tester.getTopLeft(find.text(text)).dy;

void main() {
  testWidgets('${entry}_openTheGuideFromTheMainScreen', (tester) async {
    await openMainScreen(tester);

    await openGuide(tester);

    expect(find.text('User Guide'), findsOneWidget);
    expect(find.byTooltip('Back'), findsOneWidget);
    await tester.tap(find.byTooltip('Back'));
    await settleGuide(tester);
    expect(find.byTooltip('Open guide'), findsOneWidget);
  });

  testWidgets('${entry}_openTheGuideOffline', (tester) async {
    await openMainScreen(tester, online: false);

    await openGuide(tester);

    expect(find.text('Creating the First Session'), findsOneWidget);
  });

  testWidgets('${entry}_androidBackFromTheMenu', (tester) async {
    await openMainScreen(tester);
    await openGuide(tester);

    await tester.binding.handlePopRoute();
    await settleGuide(tester);

    expect(find.byType(GuideScreen), findsNothing);
    expect(find.byTooltip('Open guide'), findsOneWidget);
  });

  testWidgets('${entry}_guideEntryHiddenInSelectionMode', (tester) async {
    await openMainScreen(tester);
    await tester.tap(find.byTooltip('More options'));
    await settleGuide(tester);
    await tester.tap(find.text('Select Items'));
    await settleGuide(tester);
    expect(find.byTooltip('Open guide'), findsNothing);

    await tester.tap(find.text('Done'));
    await settleGuide(tester);
    expect(find.byTooltip('Open guide'), findsOneWidget);
  });

  testWidgets('${entry}_onTheScansTab', (tester) async {
    await openMainScreen(tester);
    await tester.tap(find.text('Scans'));
    await settleGuide(tester);

    await openGuide(tester);

    expect(find.text('User Guide'), findsOneWidget);
  });

  testWidgets('${sections}_bothSectionsInOrder', (tester) async {
    await GuideScreens().pump(tester);

    expect(
      top(tester, 'Designs'),
      lessThan(top(tester, 'Creating the First Session')),
    );
    expect(
      top(tester, 'Creating the First Session'),
      lessThan(top(tester, 'Save, Manage & Export PDF')),
    );
    expect(
      top(tester, 'Save, Manage & Export PDF'),
      lessThan(top(tester, 'Scans')),
    );
    expect(
      top(tester, 'Scans'),
      lessThan(top(tester, 'Model Categories Menu Operations')),
    );
  });

  testWidgets('${sections}_onlyScanTopics', (tester) async {
    await GuideScreens(snapshot: guideSnapshot([topicJson(1, 'scans', 'Scan')]))
        .pump(tester);

    expect(find.text('Scans'), findsOneWidget);
    expect(find.text('Designs'), findsNothing);
  });

  testWidgets('${sections}_topicWithoutIcon', (tester) async {
    await GuideScreens().pump(tester);

    // The place of the icon is kept: the titles stay in one column.
    double left(String text) => tester.getTopLeft(find.text(text)).dx;
    expect(
      left('Save, Manage & Export PDF'),
      left('Creating the First Session'),
    );
    await tester.tap(
      find.text('Save, Manage & Export PDF'),
      warnIfMissed: false,
    );
    await settleGuide(tester);
    expect(find.byType(GuidePlayerScreen), findsOneWidget);
    expect(find.text('2 of 2'), findsOneWidget);
    expect(find.text('Designs'), findsOneWidget);
  });

  testWidgets('userGuide_guidePlayerNavigation_backToTheMenu', (tester) async {
    await GuideScreens().pump(tester);
    await tester.tap(
      find.text('Model Categories Menu Operations'),
      warnIfMissed: false,
    );
    await settleGuide(tester);
    expect(find.text('1 of 1'), findsOneWidget);

    await tester.binding.handlePopRoute();
    await settleGuide(tester);

    expect(find.byType(GuidePlayerScreen), findsNothing);
    expect(find.text('User Guide'), findsOneWidget);
  });

  testWidgets('${scans}_iphoneWithoutLidar', (tester) async {
    await GuideScreens(
      platform: TargetPlatform.iOS,
      bridge: FakeArBridge([arProfile(scans: false)]),
    ).pump(tester);

    expect(find.text('Designs'), findsOneWidget);
    expect(find.text('Scans'), findsNothing);
    expect(find.text('Model Categories Menu Operations'), findsNothing);
  });

  testWidgets('${scans}_theSectionAppearsOnceTheProfileIsRead', (tester) async {
    final bridge = FakeArBridge([null, arProfile()]);
    final screens = GuideScreens(platform: TargetPlatform.iOS, bridge: bridge);

    await screens.pump(tester);

    // The first read failed; opening the menu asked again.
    expect(bridge.reads, 2);
    expect(find.text('Scans'), findsOneWidget);
  });

  testWidgets('${states}_loading', (tester) async {
    final semantics = tester.ensureSemantics();
    final screens = GuideScreens(
      snapshot: guideSnapshot(null, attempt: AttemptStatus.running),
    );
    await screens.pump(tester);

    expect(find.byType(GuideSkeleton), findsOneWidget);
    expect(find.bySemanticsLabel('Loading'), findsOneWidget);
    screens.loader.set(guideSnapshot([]));
    await settleGuide(tester);
    expect(find.byType(GuideSkeleton), findsNothing);
    semantics.dispose();
  });

  testWidgets('${states}_emptyGuide', (tester) async {
    await GuideScreens(snapshot: guideSnapshot([])).pump(tester);

    expect(find.text('No guide topics yet'), findsOneWidget);
    expect(find.text('There is nothing to show here for now.'), findsOneWidget);
    expect(find.text('Retry'), findsNothing);
  });

  testWidgets('${states}_unavailableAfterAServerError', (tester) async {
    final screens = GuideScreens(
      snapshot: guideSnapshot(null, failure: PartFailure.server),
    );
    await screens.pump(tester);

    expect(find.text('Something went wrong'), findsOneWidget);
    await tester.tap(find.text('Retry'));
    await tester.pump();
    expect(screens.loader.retries, 1);
  });

  const hint =
      'Still no internet connection. Check your connection and try again.';

  testWidgets('${states}_retryWithoutAConnectionShowsAHint', (tester) async {
    final screens = GuideScreens(
      snapshot: guideSnapshot(null, failure: PartFailure.offline),
      online: false,
    );
    await screens.pump(tester);
    expect(find.text('No internet connection'), findsOneWidget);

    await tester.tap(find.text('Retry'));
    await tester.pump();

    expect(find.text(hint), findsOneWidget);
    expect(screens.loader.retries, 0);
  });

  testWidgets('${states}_menuLoadsAfterTheConnectionReturns', (tester) async {
    final screens = GuideScreens(
      snapshot: guideSnapshot(null, failure: PartFailure.offline),
      online: false,
    );
    await screens.pump(tester);

    screens.source.set(online: true);
    await settleGuide(tester);

    expect(screens.loader.retries, 1);
    screens.loader.set(guideSnapshot(someTopics()));
    await settleGuide(tester);
    expect(find.text('Creating the First Session'), findsOneWidget);
  });

  testWidgets('${states}_everyStateOnIos', (tester) async {
    final screens = GuideScreens(
      platform: TargetPlatform.iOS,
      snapshot: guideSnapshot(null, attempt: AttemptStatus.running),
    );
    await screens.pump(tester);
    expect(find.byType(GuideSkeleton), findsOneWidget);

    for (final (snapshot, text) in [
      (
        guideSnapshot(null, failure: PartFailure.offline),
        'No internet connection',
      ),
      (
        guideSnapshot(null, failure: PartFailure.server),
        'Something went wrong',
      ),
      (guideSnapshot([]), 'No guide topics yet'),
      (guideSnapshot(someTopics()), 'Creating the First Session'),
    ]) {
      screens.loader.set(snapshot);
      await settleGuide(tester);
      expect(find.text(text), findsOneWidget);
      expect(find.text('User Guide'), findsOneWidget);
    }
  });

  testWidgets('${states}_contentRefreshedWhileTheMenuIsOpen', (tester) async {
    List<Map<String, dynamic>> many(int from) => [
      for (var i = from; i < 30; i++) topicJson(i, 'designs', 'Topic $i'),
    ];
    final screens = GuideScreens(snapshot: guideSnapshot(many(5)));
    await screens.pump(tester);
    await tester.drag(find.byType(Scrollable).first, const Offset(0, -300));
    await settleGuide(tester);
    final before = top(tester, 'Topic 15');

    // Five topics more above the ones on the screen.
    screens.loader.set(guideSnapshot(many(0)));
    await settleGuide(tester);

    expect(top(tester, 'Topic 15'), moreOrLessEquals(before, epsilon: 1));
    expect(find.byType(GuideSkeleton), findsNothing);
  });

  testWidgets('${states}_theScreenReaderMovesFromATopicThatIsGone', (
    tester,
  ) async {
    final semantics = tester.ensureSemantics();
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
    final screens = GuideScreens();
    await screens.pump(tester);
    final read = tester.getSemantics(find.text('Creating the First Session'));
    tester.binding.performSemanticsAction(
      SemanticsActionEvent(
        type: SemanticsAction.didGainAccessibilityFocus,
        nodeId: read.id,
        viewId: tester.view.viewId,
      ),
    );

    screens.loader.set(guideSnapshot([...someTopics().skip(1)]));
    await settleGuide(tester);

    expect(
      focused.last,
      tester.getSemantics(find.text('Save, Manage & Export PDF')).id,
    );
    semantics.dispose();
  });

  testWidgets('${states}_anOpenPlayerKeepsItsTopics', (tester) async {
    final screens = GuideScreens();
    await screens.pump(tester);
    await tester.tap(
      find.text('Creating the First Session'),
      warnIfMissed: false,
    );
    await settleGuide(tester);

    screens.loader.set(guideSnapshot([topicJson(9, 'designs', 'Another')]));
    await settleGuide(tester);
    expect(find.text('Creating the First Session'), findsOneWidget);
    expect(find.text('1 of 2'), findsOneWidget);

    await tester.binding.handlePopRoute();
    await settleGuide(tester);
    expect(find.text('Another'), findsOneWidget);
    expect(find.text('Creating the First Session'), findsNothing);
  });

  testWidgets('${accessible}_rowsAreButtonsAndSectionsAreHeadings', (
    tester,
  ) async {
    final semantics = tester.ensureSemantics();
    await GuideScreens().pump(tester);

    expect(
      tester.getSemantics(find.text('Creating the First Session')),
      isSemantics(
        label: 'Creating the First Session',
        isButton: true,
        hasTapAction: true,
      ),
    );
    expect(
      tester.getSemantics(find.text('Designs')).flagsCollection.isHeader,
      isTrue,
    );
    await expectLater(tester, meetsGuideline(androidTapTargetGuideline));
    await expectLater(tester, meetsGuideline(labeledTapTargetGuideline));
    semantics.dispose();
  });
}
