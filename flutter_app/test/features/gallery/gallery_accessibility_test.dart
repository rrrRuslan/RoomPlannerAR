import 'package:cupertino_ui/cupertino_ui.dart';
import 'package:flutter/rendering.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/platform/connectivity.dart';
import 'package:room_planner_ar/core/ui/app_theme.dart';
import 'package:room_planner_ar/features/gallery/data/gallery_repository.dart';
import 'package:room_planner_ar/features/gallery/domain/gallery_item.dart';
import 'package:room_planner_ar/features/gallery/presentation/gallery_fab.dart';
import 'package:room_planner_ar/features/gallery/presentation/gallery_screen.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

import '../../support/fake_connectivity.dart';

class _Repo extends Fake implements GalleryRepository {
  final names = ['Kitchen', 'Bedroom', 'Hall'];
  bool fails = false;

  @override
  Future<List<GalleryItem>> list(GalleryItemKind kind) async {
    if (fails) throw Exception('boom');
    return [
      for (final name in names)
        GalleryItem(
          id: name,
          name: name,
          kind: kind,
          savedAt: DateTime.utc(2026),
        ),
    ];
  }

  @override
  Future<Set<String>> delete(GalleryItemKind kind, Set<String> ids) async {
    names.removeWhere(ids.contains);
    return {};
  }
}

void main() {
  late _Repo repo;

  setUp(() => repo = _Repo());

  Future<void> pump(
    WidgetTester tester, {
    double width = 390,
    double height = 844,
    double textScale = 1,
    bool reducedMotion = false,
    TargetPlatform platform = TargetPlatform.android,
  }) async {
    tester.view.physicalSize = Size(width * 2, height * 2);
    tester.view.devicePixelRatio = 2;
    tester.platformDispatcher.textScaleFactorTestValue = textScale;
    tester.platformDispatcher.accessibilityFeaturesTestValue =
        FakeAccessibilityFeatures(disableAnimations: reducedMotion);
    addTearDown(tester.view.reset);
    addTearDown(tester.platformDispatcher.clearAllTestValues);
    await tester.pumpWidget(
      ProviderScope(
        overrides: [
          galleryRepositoryProvider.overrideWithValue(repo),
          connectivitySourceProvider.overrideWithValue(
            FakeConnectivitySource(),
          ),
        ],
        child: MaterialApp(
          theme: AppTheme.light().copyWith(platform: platform),
          supportedLocales: AppLocalizations.supportedLocales,
          localizationsDelegates: AppLocalizations.localizationsDelegates,
          home: const GalleryScreen(),
        ),
      ),
    );
    await tester.pumpAndSettle();
  }

  Future<void> tap(WidgetTester tester, Finder finder) async {
    await tester.tap(finder);
    await tester.pumpAndSettle();
  }

  Future<void> select(WidgetTester tester) async {
    await tap(tester, find.byTooltip('More options'));
    await tap(tester, find.text('Select Items'));
  }

  /// Every state of the screen, one after another.
  Future<void> visit(
    WidgetTester tester,
    Future<void> Function(String state) check,
  ) async {
    await check('content');
    await tap(tester, find.byTooltip('More options'));
    await check('moreMenu');
    await tap(tester, find.text('View as Grid'));
    await check('grid');
    await tap(tester, find.byType(GalleryFab));
    await check('createMenu');
    await tester.tapAt(const Offset(5, 300));
    await tester.pumpAndSettle();
    await select(tester);
    await check('selection');
    await tap(tester, find.text('Delete All'));
    await check('deleteDialog');
    await tap(tester, find.text('Cancel'));
    await tap(tester, find.text('Done'));
    await tester.enterText(find.byType(TextField), 'kit');
    await tester.pumpAndSettle();
    await check('search');
    await tester.enterText(find.byType(TextField), 'zzz');
    await tester.pumpAndSettle();
    await check('noResults');
  }

  for (final (width, scale) in [(390.0, 2.0), (320.0, 2.0)]) {
    testWidgets('gallery_galleryAccessibility_largestFontAt$width', (
      tester,
    ) async {
      await pump(tester, width: width, textScale: scale);
      await visit(tester, (state) async {
        expect(tester.takeException(), isNull, reason: state);
      });
      // A tab label wraps instead of being cut.
      for (final label in ['Designs', 'Scans']) {
        final text = tester.renderObject<RenderParagraph>(
          find.text(label).last,
        );
        expect(text.didExceedMaxLines, isFalse, reason: label);
      }
    });
  }

  testWidgets('gallery_galleryAccessibility_largestFontEmptyAndError', (
    tester,
  ) async {
    repo.names.clear();
    await pump(tester, width: 320, textScale: 2);
    expect(tester.takeException(), isNull);
    repo.fails = true;
    await tester.pumpWidget(const SizedBox());
    await pump(tester, width: 320, textScale: 2);
    expect(tester.takeException(), isNull);
    // "Retry" can be scrolled clear of the bottom bar.
    await tester.ensureVisible(find.text('Retry'));
    await tester.pumpAndSettle();
    repo.fails = false;
    repo.names.add('Kitchen');
    await tap(tester, find.text('Retry'));
    expect(find.text('Kitchen'), findsOneWidget);
  });

  for (final platform in [TargetPlatform.android, TargetPlatform.iOS]) {
    testWidgets('gallery_galleryAccessibility_touchTargets_${platform.name}', (
      tester,
    ) async {
      final semantics = tester.ensureSemantics();
      await pump(tester, platform: platform);
      await visit(tester, (state) async {
        // The system dialog of iOS keeps its own sizes.
        if (platform == TargetPlatform.iOS && state == 'deleteDialog') return;
        await expectLater(
          tester,
          meetsGuideline(androidTapTargetGuideline),
          reason: state,
        );
        await expectLater(
          tester,
          meetsGuideline(labeledTapTargetGuideline),
          reason: state,
        );
      });
      semantics.dispose();
    });
  }

  testWidgets('gallery_galleryAccessibility_focusOrder', (tester) async {
    final semantics = tester.ensureSemantics();
    await pump(tester);
    await tester.enterText(find.byType(TextField), 'h');
    await tester.pumpAndSettle();
    final labels = [
      for (final node in tester.semantics.simulatedAccessibilityTraversal())
        [
          node.getSemanticsData().label,
          node.getSemanticsData().tooltip,
          node.getSemanticsData().value,
        ].firstWhere((text) => text.isNotEmpty, orElse: () => ''),
    ];
    int at(String start) {
      final index = labels.indexWhere((label) => label.startsWith(start));
      expect(index, isNonNegative, reason: '$start in $labels');
      return index;
    }

    final order = [
      at('Cancel'),
      at('Open guide'),
      at('More options'),
      at('Designs'),
      at('h'),
      at('Clear search'),
      at('2/3 items'),
      at('Older'),
      at('Hall, '),
      labels.lastIndexOf('Designs'),
      at('Scans'),
      at('Add new design or scan'),
    ];
    expect(order, [...order]..sort(), reason: '$labels');
    semantics.dispose();
  });

  /// The nodes a screen reader was asked to move to.
  List<int> focusRequests(WidgetTester tester) {
    final nodes = <int>[];
    tester.binding.defaultBinaryMessenger.setMockDecodedMessageHandler<Object?>(
      SystemChannels.accessibility,
      (message) async {
        if (message case {'type': 'focus', 'nodeId': final int node}) {
          nodes.add(node);
        }
        return null;
      },
    );
    addTearDown(
      () => tester.binding.defaultBinaryMessenger
          .setMockDecodedMessageHandler<Object?>(
            SystemChannels.accessibility,
            null,
          ),
    );
    return nodes;
  }

  testWidgets('gallery_galleryAccessibility_focusAfterDialog', (tester) async {
    final semantics = tester.ensureSemantics();
    final requests = focusRequests(tester);
    // Tall enough for three cards above the bottom bar.
    await pump(tester, height: 1200);
    await select(tester);
    await tap(tester, find.text('Kitchen'));
    await tap(tester, find.text('Delete'));
    await tap(tester, find.text('Cancel'));
    expect(requests.last, tester.getSemantics(find.text('Delete')).id);

    await tap(tester, find.text('Delete'));
    await tap(tester, find.text('Delete').last);
    expect(requests.last, tester.getSemantics(find.text('2 items')).id);
    semantics.dispose();
  });

  for (final platform in [TargetPlatform.android, TargetPlatform.iOS]) {
    testWidgets(
      'gallery_galleryAccessibility_dialogOnlyFades_${platform.name}',
      (tester) async {
        await pump(tester, platform: platform, reducedMotion: true);
        await select(tester);
        await tester.tap(find.text('Delete All'));
        await tester.pump();
        await tester.pump(const Duration(milliseconds: 16));
        final dialog = find.byWidgetPredicate(
          (w) => w is AlertDialog || w is CupertinoAlertDialog,
        );
        // Half way it is in its place and size: nothing moves, only fades.
        final halfWay = tester.getRect(dialog);
        await tester.pump(const Duration(milliseconds: 100));
        final opacity = tester
            .widget<FadeTransition>(
              find
                  .ancestor(of: dialog, matching: find.byType(FadeTransition))
                  .first,
            )
            .opacity;
        expect(opacity.value, 1);
        expect(tester.getRect(dialog), halfWay);
      },
    );
  }

  testWidgets('gallery_galleryAccessibility_focusBackToMenuButton', (
    tester,
  ) async {
    final semantics = tester.ensureSemantics();
    final requests = focusRequests(tester);
    await pump(tester);
    for (final (button, spoken) in [
      (find.byTooltip('More options'), find.byIcon(Icons.more_horiz)),
      (
        find.byType(GalleryFab),
        find.bySemanticsLabel('Add new design or scan'),
      ),
    ]) {
      await tap(tester, button);
      await tester.tapAt(const Offset(5, 300));
      await tester.pumpAndSettle();
      final node = tester.getSemantics(spoken);
      expect(node.getSemanticsData().flagsCollection.isButton, isTrue);
      expect(requests.last, node.id);
    }
    semantics.dispose();
  });

  testWidgets('gallery_galleryAccessibility_retryTouchTargets', (tester) async {
    final semantics = tester.ensureSemantics();
    await pump(tester);
    repo.fails = true;
    goToBackground(tester);
    goToForeground(tester);
    await tester.pumpAndSettle();
    expect(find.byType(SnackBarAction), findsOneWidget);
    await expectLater(tester, meetsGuideline(androidTapTargetGuideline));

    // Nothing read before: the error state.
    await tester.pumpWidget(const SizedBox());
    await pump(tester);
    expect(find.text('Retry'), findsOneWidget);
    await expectLater(tester, meetsGuideline(androidTapTargetGuideline));
    semantics.dispose();
  });
}
