import 'dart:async';

import 'package:cupertino_ui/cupertino_ui.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:mocktail/mocktail.dart';
import 'package:room_planner_ar/core/platform/connectivity.dart';
import 'package:room_planner_ar/core/ui/app_theme.dart';
import 'package:room_planner_ar/features/gallery/data/gallery_repository.dart';
import 'package:room_planner_ar/features/gallery/domain/gallery_item.dart';
import 'package:room_planner_ar/features/gallery/presentation/gallery_controller.dart';
import 'package:room_planner_ar/features/gallery/presentation/gallery_screen.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

import '../../support/fake_connectivity.dart';

class _MockRepo extends Mock implements GalleryRepository {}

const _permanent = 'They will be permanently deleted and cannot be recovered.';

void main() {
  late _MockRepo repo;
  late List<String> stored;
  late List<Set<String>> deletions;

  /// Ids the storage fails to remove.
  late Set<String> stuck;
  Completer<void>? slow;

  setUp(() {
    repo = _MockRepo();
    stored = ['Kitchen', 'Old kitchen', 'Bedroom'];
    deletions = [];
    stuck = {};
    slow = null;
    for (final kind in GalleryItemKind.values) {
      when(() => repo.list(kind)).thenAnswer(
        (_) async => [
          for (final name in stored)
            GalleryItem(
              id: name,
              name: name,
              kind: kind,
              savedAt: DateTime.utc(2026),
            ),
        ],
      );
      when(() => repo.delete(kind, any())).thenAnswer((invocation) async {
        final ids = invocation.positionalArguments[1] as Set<String>;
        deletions.add(ids);
        await slow?.future;
        final failed = ids.intersection(stuck);
        stored.removeWhere((id) => ids.contains(id) && !failed.contains(id));
        return failed;
      });
    }
  });

  Future<void> pump(
    WidgetTester tester, {
    TargetPlatform platform = TargetPlatform.android,
  }) async {
    tester.view.physicalSize = const Size(390 * 2, 1200 * 2);
    tester.view.devicePixelRatio = 2;
    addTearDown(tester.view.reset);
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

  Future<void> select(
    WidgetTester tester, [
    List<String> names = const [],
  ]) async {
    await tap(tester, find.byTooltip('More options'));
    await tap(tester, find.text('Select Items'));
    for (final name in names) {
      await tap(tester, find.text(name));
    }
  }

  /// The action of the open dialog, not the one of the bar under it.
  Finder inDialog(String text) => find.descendant(
    of: find.byWidgetPredicate(
      (w) => w is AlertDialog || w is CupertinoAlertDialog,
    ),
    matching: find.text(text),
  );

  testWidgets('gallery_deleteConfirmation_selected', (tester) async {
    await pump(tester);
    await select(tester, ['Bedroom']);
    await tap(tester, find.text('Delete'));
    expect(inDialog('Delete 1 design?'), findsOneWidget);
    expect(
      inDialog('It will be permanently deleted and cannot be recovered.'),
      findsOneWidget,
    );

    await tap(tester, inDialog('Delete'));
    expect(deletions, [
      {'Bedroom'},
    ]);
    expect(find.text('Bedroom'), findsNothing);
    expect(find.text('2 items'), findsOneWidget);
    expect(find.text('Done'), findsNothing);
  });

  for (final scale in [1.0, 2.0]) {
    testWidgets('gallery_deleteConfirmation_androidMarginsAtScale_$scale', (
      tester,
    ) async {
      tester.platformDispatcher.textScaleFactorTestValue = scale;
      addTearDown(tester.platformDispatcher.clearAllTestValues);
      await pump(tester);
      await select(tester);
      await tap(tester, find.text('Delete All'));

      final dialog = tester.getRect(
        find
            .descendant(
              of: find.byType(Dialog),
              matching: find.byType(Material),
            )
            .first,
      );
      final title = tester.getRect(inDialog('Delete all 3 designs?'));
      final message = tester.getRect(inDialog(_permanent));
      expect(title.top - dialog.top, 16);
      for (final text in [title, message]) {
        expect(text.left - dialog.left, 16);
        expect(dialog.right - text.right, 16);
      }
      expect(message.top - title.bottom, 16);
    });
  }

  testWidgets('gallery_deleteConfirmation_all', (tester) async {
    await pump(tester);
    await select(tester);
    await tap(tester, find.text('Delete All'));
    expect(inDialog('Delete all 3 designs?'), findsOneWidget);
    expect(inDialog(_permanent), findsOneWidget);
    await tap(tester, inDialog('Delete All'));
    expect(deletions.single, hasLength(3));
    expect(find.text('There are no designs here!'), findsOneWidget);
  });

  testWidgets('gallery_deleteConfirmation_onlyFound', (tester) async {
    await pump(tester);
    await tester.enterText(find.byType(TextField), 'kitchen');
    await tester.pumpAndSettle();
    await select(tester);
    await tap(tester, find.text('Delete All'));
    expect(inDialog('Delete 2 found designs?'), findsOneWidget);
    expect(
      inDialog('$_permanent Items hidden by your search will be kept.'),
      findsOneWidget,
    );
    await tap(tester, inDialog('Delete All'));
    expect(deletions, [
      {'Kitchen', 'Old kitchen'},
    ]);
    expect(stored, ['Bedroom']);
  });

  testWidgets('gallery_deleteConfirmation_scans', (tester) async {
    await pump(tester);
    await tap(tester, find.text('Scans'));
    await select(tester);
    await tap(tester, find.text('Delete All'));
    expect(inDialog('Delete all 3 scans?'), findsOneWidget);
  });

  for (final way in ['cancel', 'back', 'outside']) {
    testWidgets('gallery_deleteConfirmation_android_dismissedBy_$way', (
      tester,
    ) async {
      await pump(tester);
      await select(tester, ['Bedroom']);
      await tap(tester, find.text('Delete'));
      switch (way) {
        case 'cancel':
          await tap(tester, inDialog('Cancel'));
        case 'back':
          await tester.binding.handlePopRoute();
          await tester.pumpAndSettle();
        default:
          await tester.tapAt(const Offset(5, 5));
          await tester.pumpAndSettle();
      }
      expect(find.byType(AlertDialog), findsNothing);
      // The selection stays.
      expect(find.text('1 item selected'), findsOneWidget);
      expect(deletions, isEmpty);
    });
  }

  testWidgets('gallery_deleteConfirmation_iOSDialog', (tester) async {
    await pump(tester, platform: TargetPlatform.iOS);
    await select(tester, ['Bedroom']);
    await tap(tester, find.text('Delete'));
    expect(find.byType(CupertinoAlertDialog), findsOneWidget);
    expect(find.byType(AlertDialog), findsNothing);
    await tester.tapAt(const Offset(5, 5));
    await tester.pumpAndSettle();
    expect(find.byType(CupertinoAlertDialog), findsOneWidget);
    await tap(tester, inDialog('Cancel'));
    expect(find.text('1 item selected'), findsOneWidget);
    expect(deletions, isEmpty);

    await tap(tester, find.text('Delete'));
    await tap(tester, inDialog('Delete'));
    expect(deletions, hasLength(1));
  });

  testWidgets('gallery_deleteConfirmation_itemsFixedWhenAsked', (tester) async {
    await pump(tester);
    await select(tester);
    await tap(tester, find.text('Delete All'));
    stored.add('Hall');
    final container = ProviderScope.containerOf(
      tester.element(find.byType(GalleryScreen)),
    );
    await container
        .read(galleryControllerProvider(GalleryItemKind.design).notifier)
        .reload();
    await tester.pumpAndSettle();
    await tap(tester, inDialog('Delete All'));
    expect(deletions.single, {'Kitchen', 'Old kitchen', 'Bedroom'});
    expect(find.text('Hall'), findsOneWidget);
  });

  testWidgets('gallery_galleryUpdatesAfterDeletion_progressWhileSlow', (
    tester,
  ) async {
    await pump(tester);
    await tester.enterText(find.byType(TextField), 'bed');
    await tester.pumpAndSettle();
    await select(tester);
    await tap(tester, find.text('Delete All'));
    slow = Completer();
    await tester.tap(inDialog('Delete All'));
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 250));
    expect(find.byType(CircularProgressIndicator), findsNothing);
    await tester.pump(const Duration(milliseconds: 100));
    expect(find.byType(CircularProgressIndicator), findsOneWidget);

    // Neither taps nor "back" do anything meanwhile.
    await tester.tap(find.byTooltip('More options'), warnIfMissed: false);
    await tester.binding.handlePopRoute();
    await tester.pump(const Duration(seconds: 1));
    expect(find.text('Select Items'), findsNothing);
    expect(find.text('Cancel'), findsOneWidget);

    slow!.complete();
    await tester.pumpAndSettle();
    expect(find.byType(CircularProgressIndicator), findsNothing);
    expect(find.text('No designs found'), findsOneWidget);
  });

  for (final (scenario, failing, message) in [
    ('partialFailure', {'Bedroom'}, '1 design could not be deleted'),
    (
      'nothingDeleted',
      {'Kitchen', 'Old kitchen', 'Bedroom'},
      '3 designs could not be deleted',
    ),
  ]) {
    testWidgets('gallery_galleryUpdatesAfterDeletion_$scenario', (
      tester,
    ) async {
      stuck = failing;
      await pump(tester);
      await select(tester);
      await tap(tester, find.text('Delete All'));
      await tap(tester, inDialog('Delete All'));
      expect(find.text(message), findsOneWidget);
      expect(find.byType(SnackBarAction), findsNothing);
      expect(find.text('Done'), findsNothing);
      expect(find.text('Bedroom'), findsOneWidget);
      await tester.pump(const Duration(seconds: 4));
      await tester.pumpAndSettle();
      expect(find.text(message), findsNothing);
    });
  }
}
