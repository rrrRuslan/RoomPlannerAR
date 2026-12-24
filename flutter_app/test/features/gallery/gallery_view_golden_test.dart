import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/ui/app_theme.dart';
import 'package:room_planner_ar/features/gallery/domain/gallery_item.dart';
import 'package:room_planner_ar/features/gallery/domain/gallery_state.dart';
import 'package:room_planner_ar/features/gallery/presentation/gallery_view.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

final _items = [
  GalleryItem(
    id: '1',
    name: 'Living room',
    kind: GalleryItemKind.design,
    savedAt: DateTime.utc(2026),
  ),
  GalleryItem(
    id: '2',
    name: 'Bedroom',
    kind: GalleryItemKind.design,
    savedAt: DateTime.utc(2026),
  ),
];

Widget _app(GalleryState state, {bool dark = false}) => MaterialApp(
  debugShowCheckedModeBanner: false,
  theme: dark ? AppTheme.dark() : AppTheme.light(),
  locale: const Locale('en'),
  supportedLocales: AppLocalizations.supportedLocales,
  localizationsDelegates: AppLocalizations.localizationsDelegates,
  home: GalleryView(state: state, onRetry: () {}),
);

const _requirement = {
  'loading': 'galleryContentLoading',
  'content': 'galleryMainScreen',
  'empty': 'emptyTabState',
  'error': 'galleryContentLoading',
  'offline': 'galleryMainScreen',
};

void main() {
  final cases = <String, GalleryState>{
    'loading': const GalleryState.loading(),
    'content': GalleryState.content(_items),
    'empty': const GalleryState.empty(),
    'error': const GalleryState.error(),
    'offline': GalleryState.offline(_items),
  };

  for (final MapEntry(:key, :value) in cases.entries) {
    testWidgets('gallery_${_requirement[key]}_${key}StateGolden', (
      tester,
    ) async {
      tester.view.physicalSize = const Size(390 * 2, 844 * 2);
      tester.view.devicePixelRatio = 2;
      addTearDown(tester.view.reset);

      await tester.pumpWidget(_app(value));
      await tester.pump();

      await expectLater(
        find.byType(MaterialApp),
        matchesGoldenFile('goldens/gallery_$key.png'),
      );
    });
  }

  for (final MapEntry(:key, :value) in cases.entries) {
    testWidgets('gallery_${_requirement[key]}_${key}DarkStateGolden', (
      tester,
    ) async {
      tester.view.physicalSize = const Size(390 * 2, 844 * 2);
      tester.view.devicePixelRatio = 2;
      addTearDown(tester.view.reset);

      await tester.pumpWidget(_app(value, dark: true));
      await tester.pump();

      await expectLater(
        find.byType(MaterialApp),
        matchesGoldenFile('goldens/gallery_${key}_dark.png'),
      );
    });
  }
}
