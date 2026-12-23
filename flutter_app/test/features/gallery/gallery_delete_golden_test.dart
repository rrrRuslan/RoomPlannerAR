import 'dart:async';

import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/formats/device_formats.dart';
import 'package:room_planner_ar/core/platform/connectivity.dart';
import 'package:room_planner_ar/core/platform/device_settings.dart';
import 'package:room_planner_ar/core/platform/wall_clock.dart';
import 'package:room_planner_ar/core/ui/app_theme.dart';
import 'package:room_planner_ar/features/gallery/data/gallery_repository.dart';
import 'package:room_planner_ar/features/gallery/domain/gallery_item.dart';
import 'package:room_planner_ar/features/gallery/presentation/gallery_screen.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

import '../../support/fake_connectivity.dart';

/// Designs whose deletion fails, or never ends.
class _Repo extends Fake implements GalleryRepository {
  _Repo({this.slow = false});

  final bool slow;

  @override
  Future<List<GalleryItem>> list(GalleryItemKind kind) async => [
    for (final name in ['Kitchen', 'Bedroom'])
      GalleryItem(
        id: name,
        name: name,
        kind: kind,
        savedAt: DateTime.utc(2026, 12, 12, 15, 5),
      ),
  ];

  @override
  Future<Set<String>> delete(GalleryItemKind kind, Set<String> ids) =>
      slow ? Completer<Set<String>>().future : Future.value(ids);
}

/// The same dates in every time zone: the goldens were recorded two hours
/// ahead of UTC.
class _Formatting extends DeviceFormatting {
  @override
  DeviceFormats build() => DeviceFormats(
    region: 'US',
    toLocal: (time) => time.add(const Duration(hours: 2)),
  );
}

void main() {
  Future<void> open(
    WidgetTester tester, {
    bool dark = false,
    double textScale = 1,
    TargetPlatform platform = TargetPlatform.android,
    bool slow = false,
  }) async {
    tester.view.physicalSize = const Size(390 * 2, 844 * 2);
    tester.view.devicePixelRatio = 2;
    tester.platformDispatcher.textScaleFactorTestValue = textScale;
    addTearDown(tester.view.reset);
    addTearDown(tester.platformDispatcher.clearAllTestValues);
    await tester.pumpWidget(
      ProviderScope(
        overrides: [
          galleryRepositoryProvider.overrideWithValue(_Repo(slow: slow)),
          wallClockProvider.overrideWithValue(() => DateTime.utc(2026, 12, 14)),
          deviceFormattingProvider.overrideWith(_Formatting.new),
          connectivitySourceProvider.overrideWithValue(
            FakeConnectivitySource(),
          ),
        ],
        child: MaterialApp(
          debugShowCheckedModeBanner: false,
          theme: (dark ? AppTheme.dark() : AppTheme.light()).copyWith(
            platform: platform,
          ),
          supportedLocales: AppLocalizations.supportedLocales,
          localizationsDelegates: AppLocalizations.localizationsDelegates,
          home: const GalleryScreen(),
        ),
      ),
    );
    await tester.pumpAndSettle();
    await tester.tap(find.byTooltip('More options'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Select Items'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Delete All'));
    await tester.pumpAndSettle();
  }

  Future<void> capture(String name) => expectLater(
    find.byType(MaterialApp),
    matchesGoldenFile('goldens/gallery_$name.png'),
  );

  for (final platform in [TargetPlatform.android, TargetPlatform.iOS]) {
    for (final (suffix, dark, scale) in [
      ('', false, 1.0),
      ('_dark', true, 1.0),
      ('_largestFont', false, 2.0),
    ]) {
      final name = 'deleteDialog_${platform.name}$suffix';
      testWidgets('gallery_deleteConfirmation_${name}Golden', (tester) async {
        await open(tester, dark: dark, textScale: scale, platform: platform);
        expect(tester.takeException(), isNull);
        await capture(name);
      });
    }
  }

  Future<void> confirm(WidgetTester tester) async {
    await tester.tap(find.text('Delete All').last);
    await tester.pump();
  }

  testWidgets('gallery_galleryUpdatesAfterDeletion_progressGolden', (
    tester,
  ) async {
    await open(tester, slow: true);
    await confirm(tester);
    await tester.pump(const Duration(milliseconds: 600));
    await capture('deleteProgress');
  });

  testWidgets('gallery_galleryUpdatesAfterDeletion_partialFailureGolden', (
    tester,
  ) async {
    await open(tester);
    await confirm(tester);
    await tester.pumpAndSettle();
    await capture('deleteFailed');
  });
}
