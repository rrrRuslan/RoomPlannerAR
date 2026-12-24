import 'dart:convert';
import 'dart:io';

import 'package:flutter/foundation.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/formats/device_formats.dart';
import 'package:room_planner_ar/core/ui/app_theme.dart';
import 'package:room_planner_ar/features/gallery/domain/gallery_item.dart';
import 'package:room_planner_ar/features/gallery/domain/gallery_state.dart';
import 'package:room_planner_ar/features/gallery/presentation/gallery_bottom_bar.dart';
import 'package:room_planner_ar/features/gallery/presentation/gallery_fab.dart';
import 'package:room_planner_ar/features/gallery/presentation/gallery_header.dart';
import 'package:room_planner_ar/features/gallery/presentation/gallery_list.dart';
import 'package:room_planner_ar/features/gallery/presentation/gallery_snackbar.dart';
import 'package:room_planner_ar/features/gallery/presentation/gallery_selection_bar.dart';
import 'package:room_planner_ar/features/gallery/presentation/gallery_view.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

final _now = DateTime.utc(2026, 12, 14, 12);

/// A white picture: the worst case for the text over it.
late final String _white;

GalleryItem _item(String name, DateTime savedAt, {String? preview}) =>
    GalleryItem(
      id: name,
      kind: GalleryItemKind.design,
      name: name,
      savedAt: savedAt,
      previewPath: preview,
    );

List<GalleryItem> get _items => [
  _item('Kitchen', DateTime.utc(2026, 12, 12, 15, 5), preview: _white),
  _item(
    'Living room with a corner sofa, two bookcases and a very long name',
    DateTime.utc(2026, 11, 20, 9),
  ),
  _item('Nursery', DateTime.utc(2026, 3, 1, 8)),
];

Widget _app(
  GalleryState state, {
  bool dark = false,
  GalleryItemKind kind = GalleryItemKind.design,
  bool tabs = false,
  bool scans = true,
  bool grid = false,
  String query = '',
  bool checkingAr = false,
  Set<String>? selected,
  ScrollController? controller,
}) => MaterialApp(
  debugShowCheckedModeBanner: false,
  theme: dark ? AppTheme.dark() : AppTheme.light(),
  locale: const Locale('en'),
  supportedLocales: AppLocalizations.supportedLocales,
  localizationsDelegates: AppLocalizations.localizationsDelegates,
  home: GalleryView(
    state: state,
    kind: kind,
    scrollController: controller,
    bottomBar: selected != null
        ? GallerySelectionBar(
            count: selected.length,
            formats: DeviceFormats(region: 'US'),
            onDelete: () {},
          )
        : tabs
        ? GalleryBottomBar(
            selected: scans ? kind : null,
            action: GalleryFab(
              scans: scans,
              launching: false,
              checking: checkingAr,
              onAddDesign: () {},
              onAddScan: () {},
            ),
          )
        : null,
    now: _now,
    formats: DeviceFormats(region: 'US', toLocal: (time) => time),
    onRetry: () {},
    onGuide: () {},
    grid: grid,
    onToggleView: () {},
    query: query,
    checkingAr: checkingAr,
    selected: selected,
    onDone: () {},
  ),
);

Future<void> _golden(
  WidgetTester tester,
  Widget app,
  String name, {
  double textScale = 1,
  Future<void> Function()? beforeCapture,
}) async {
  tester.view.physicalSize = const Size(390 * 2, 844 * 2);
  tester.view.devicePixelRatio = 2;
  tester.platformDispatcher.textScaleFactorTestValue = textScale;
  addTearDown(tester.view.reset);
  addTearDown(tester.platformDispatcher.clearAllTestValues);

  // Decoded on the real event loop before the screen, so that the card finds
  // the picture (same key as its own) in the cache.
  await tester.pumpWidget(const SizedBox());
  await tester.runAsync(
    () => precacheImage(
      ResizeImage(FileImage(File(_white)), width: (390 - 32) * 2),
      tester.element(find.byType(SizedBox)),
    ),
  );
  await tester.pumpWidget(app);
  await tester.pump();
  await beforeCapture?.call();

  expect(tester.takeException(), isNull);
  await expectLater(
    find.byType(MaterialApp),
    matchesGoldenFile('goldens/gallery_$name.png'),
  );
}

const _requirement = {
  'loading': 'galleryContentLoading',
  'content': 'galleryMainScreen',
  'empty': 'emptyTabState',
  'error': 'galleryContentLoading',
  'offline': 'galleryMainScreen',
};

void main() {
  setUpAll(() {
    final directory = Directory.systemTemp.createTempSync('gallery_golden');
    final file = File('${directory.path}/white.png')
      ..writeAsBytesSync(
        base64Decode(
          'iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAAAAAA6fptVAAAACklEQVR4nGP4DwAB'
          'AQEAsTj2FAAAAABJRU5ErkJggg==',
        ),
      );
    _white = file.path;
  });
  tearDownAll(() => File(_white).parent.deleteSync(recursive: true));

  final cases = <String, GalleryState Function()>{
    'loading': () => const GalleryState.loading(),
    'content': () => GalleryState.content(_items),
    'empty': () => const GalleryState.empty(),
    'error': () => const GalleryState.error(),
    'offline': () => GalleryState.offline(_items),
  };

  for (final MapEntry(key: name, value: state) in cases.entries) {
    for (final (suffix, dark) in [('', false), ('_dark', true)]) {
      final variant = dark ? '${name}Dark' : name;
      testWidgets('gallery_${_requirement[name]}_${variant}StateGolden', (
        tester,
      ) async {
        await _golden(tester, _app(state(), dark: dark), '$name$suffix');
      });
    }
  }

  testWidgets('gallery_galleryItemCard_contentLargestFontStateGolden', (
    tester,
  ) async {
    await _golden(
      tester,
      _app(GalleryState.content(_items)),
      'content_largestFont',
      textScale: 2,
    );
  });

  for (final name in ['loading', 'empty', 'error']) {
    testWidgets('gallery_${_requirement[name]}_${name}LargestFontStateGolden', (
      tester,
    ) async {
      await _golden(
        tester,
        _app(cases[name]!()),
        '${name}_largestFont',
        textScale: 2,
      );
    });
  }

  testWidgets('gallery_emptyTabState_emptyScansStateGolden', (tester) async {
    await _golden(
      tester,
      _app(const GalleryState.empty(), kind: GalleryItemKind.scan),
      'emptyScans',
    );
  });

  for (final (suffix, dark, scale) in [
    ('', false, 1.0),
    ('_dark', true, 1.0),
    ('_largestFont', false, 2.0),
  ]) {
    testWidgets('gallery_galleryContentLoading_refreshFailed${suffix}Golden', (
      tester,
    ) async {
      final app = _app(GalleryState.content(_items), dark: dark);
      await _golden(
        tester,
        app,
        'refreshFailed$suffix',
        textScale: scale,
        beforeCapture: () async {
          final context = tester.element(find.byType(GalleryList));
          ScaffoldMessenger.of(context).showSnackBar(
            gallerySnackBar(
              context,
              message: 'Could not refresh your designs.',
              actionLabel: 'Retry',
              onAction: () {},
            ),
          );
          await tester.pumpAndSettle();
        },
      );
    });
  }

  for (final (suffix, dark, scale) in [
    ('', false, 1.0),
    ('_dark', true, 1.0),
    ('_largestFont', false, 2.0),
  ]) {
    testWidgets('gallery_designsAndScansTabs_tabs${suffix}Golden', (
      tester,
    ) async {
      await _golden(
        tester,
        _app(GalleryState.content(_items), dark: dark, tabs: true),
        'tabs$suffix',
        textScale: scale,
      );
    });
  }

  testWidgets('deviceSupport_scansModeAvailability_noTabsGolden', (
    tester,
  ) async {
    await _golden(
      tester,
      _app(GalleryState.content(_items), tabs: true, scans: false),
      'noTabs',
    );
  });

  for (final (suffix, dark, scale) in [
    ('', false, 1.0),
    ('_dark', true, 1.0),
    ('_largestFont', false, 2.0),
  ]) {
    testWidgets('gallery_createActions_menu${suffix}Golden', (tester) async {
      await _golden(
        tester,
        _app(GalleryState.content(_items), dark: dark, tabs: true),
        'fabMenu$suffix',
        textScale: scale,
        beforeCapture: () async {
          await tester.tap(find.byType(GalleryFab));
          await tester.pumpAndSettle();
        },
      );
    });
  }

  for (final (suffix, dark, scale) in [
    ('', false, 1.0),
    ('_dark', true, 1.0),
    ('_largestFont', false, 2.0),
  ]) {
    testWidgets('gallery_listAndGridViews_grid${suffix}Golden', (tester) async {
      await _golden(
        tester,
        _app(
          GalleryState.content([
            for (final name in ['Kitchen', 'Bedroom', 'Hall', 'Study'])
              _item(name, DateTime.utc(2026, 12, 12, 15, 5)),
            ..._items.skip(1),
          ]),
          dark: dark,
          grid: true,
        ),
        'grid$suffix',
        textScale: scale,
      );
    });
  }

  testWidgets('gallery_listAndGridViews_gridLoadingGolden', (tester) async {
    await _golden(
      tester,
      _app(const GalleryState.loading(), grid: true),
      'gridLoading',
    );
  });

  testWidgets('gallery_listAndGridViews_moreMenuGolden', (tester) async {
    await _golden(
      tester,
      _app(GalleryState.content(_items)),
      'moreMenu',
      beforeCapture: () async {
        await tester.tap(find.byTooltip('More options'));
        await tester.pumpAndSettle();
      },
    );
  });

  for (final (name, query) in [('search', 'kit'), ('noResults', 'garage')]) {
    for (final (suffix, dark, scale) in [
      ('', false, 1.0),
      ('_dark', true, 1.0),
      ('_largestFont', false, 2.0),
    ]) {
      testWidgets('gallery_searchByName_$name${suffix}Golden', (tester) async {
        await _golden(
          tester,
          _app(
            GalleryState.content(_items),
            dark: dark,
            query: query,
            tabs: true,
          ),
          '$name$suffix',
          textScale: scale,
        );
      });
    }
  }

  for (final (suffix, dark, scale, grid) in [
    ('', false, 1.0, false),
    ('_dark', true, 1.0, false),
    ('_largestFont', false, 2.0, false),
    ('_grid', false, 1.0, true),
  ]) {
    testWidgets(
      'deviceSupport_onDeviceArSupportDetection_checking${suffix}Golden',
      (tester) async {
        await _golden(
          tester,
          _app(
            GalleryState.content(_items),
            dark: dark,
            grid: grid,
            tabs: true,
            checkingAr: true,
          ),
          'checkingAr$suffix',
          textScale: scale,
        );
      },
    );
  }

  for (final (name, grid, count) in [
    ('selection', false, 2),
    ('selectionNone', false, 0),
    ('selectionGrid', true, 2),
  ]) {
    for (final (suffix, dark, scale) in [
      ('', false, 1.0),
      ('_dark', true, 1.0),
      ('_largestFont', false, 2.0),
    ]) {
      testWidgets('gallery_selectionMode_$name${suffix}Golden', (tester) async {
        await _golden(
          tester,
          _app(
            GalleryState.content(_items),
            dark: dark,
            grid: grid,
            selected: {for (final item in _items.take(count)) item.id},
          ),
          '$name$suffix',
          textScale: scale,
        );
      });
    }
  }

  // The bar is the tightest with the largest font: "Cancel" of a search next to
  // the title, which iOS centres.
  for (final (suffix, platform, query) in [
    ('', TargetPlatform.android, ''),
    ('_ios', TargetPlatform.iOS, ''),
    ('_search_ios', TargetPlatform.iOS, 'item'),
  ]) {
    testWidgets('gallery_galleryMainScreen_collapsedLargestFont$suffix'
        'StateGolden', (tester) async {
      debugDefaultTargetPlatformOverride = platform;
      final controller = ScrollController();
      addTearDown(controller.dispose);
      await _golden(
        tester,
        _app(
          GalleryState.content([
            for (var i = 0; i < 8; i++)
              _item('Item $i', DateTime.utc(2026, 12, 12, 15, 5)),
          ]),
          query: query,
          controller: controller,
        ),
        'collapsedLargestFont$suffix',
        textScale: 2,
        beforeCapture: () async {
          controller.jumpTo(400);
          await tester.pumpAndSettle();
          final header = find.byType(GalleryHeader);
          final title = tester.getRect(
            find.descendant(of: header, matching: find.text('Designs')),
          );
          // Within the bar, clear of the buttons at both sides.
          expect(title.top, greaterThanOrEqualTo(0));
          expect(title.bottom, lessThanOrEqualTo(56));
          expect(
            title.right,
            lessThanOrEqualTo(
              tester.getRect(find.byTooltip('Open guide')).left,
            ),
          );
          if (query.isNotEmpty) {
            expect(
              title.left,
              greaterThanOrEqualTo(tester.getRect(find.text('Cancel')).right),
            );
          }
        },
      );
      debugDefaultTargetPlatformOverride = null;
    });
  }
}
