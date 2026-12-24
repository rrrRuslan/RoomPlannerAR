import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/formats/device_formats.dart';
import 'package:room_planner_ar/core/ui/app_theme.dart';
import 'package:room_planner_ar/core/ui/state_view.dart';
import 'package:room_planner_ar/features/gallery/presentation/coming_soon_screen.dart';
import 'package:room_planner_ar/features/gallery/domain/gallery_item.dart';
import 'package:room_planner_ar/features/gallery/domain/gallery_state.dart';
import 'package:room_planner_ar/features/gallery/presentation/gallery_view.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

import '../support/pseudo_localizations.dart';

void main() {
  group('layouts tolerate longer translations (pseudo-locale, 320dp)', () {
    final screens = <String, Widget Function(BuildContext)>{
      'galleryContent': (_) => GalleryView(
        now: DateTime.utc(2026),
        // The card shows the time of saving, and the golden was recorded two
        // hours ahead of UTC: the same picture in every time zone.
        formats: DeviceFormats(
          toLocal: (time) => time.add(const Duration(hours: 2)),
        ),
        state: GalleryState.content([
          GalleryItem(
            id: '1',
            name: 'Living room',
            kind: GalleryItemKind.design,
            savedAt: DateTime.utc(2026),
          ),
        ]),
      ),
      'galleryEmpty': (_) => GalleryView(
        state: const GalleryState.empty(),
        now: DateTime.utc(2026),
        formats: DeviceFormats(),
      ),
      'galleryError': (_) => GalleryView(
        state: const GalleryState.error(),
        now: DateTime.utc(2026),
        formats: DeviceFormats(),
      ),
      'galleryComingSoon': (_) =>
          const ProviderScope(child: ComingSoonScreen()),
      'stateOffline': (c) => Scaffold(
        body: StateView.offline(
          c,
          onRetry: () {},
          secondaryLabel: '[Continue ~~]',
          onSecondary: () {},
        ),
      ),
      'stateError': (c) => Scaffold(body: StateView.error(c, onRetry: () {})),
    };
    for (final MapEntry(:key, :value) in screens.entries) {
      testWidgets(
        'localization_layoutsTolerateLongerTranslations_pseudoLocale_$key',
        (tester) async {
          await _size(tester, 320);
          await tester.pumpWidget(_pseudoWidget(value));
          await tester.pump();
          expect(tester.takeException(), isNull);
          await expectLater(
            find.byType(MaterialApp),
            matchesGoldenFile('goldens/pseudo_$key.png'),
          );
        },
      );
    }
  });
}

Future<void> _size(WidgetTester tester, double width) async {
  tester.view.physicalSize = Size(width * 2, 700 * 2);
  tester.view.devicePixelRatio = 2;
  addTearDown(tester.view.reset);
}

Widget _pseudoWidget(Widget Function(BuildContext) build) => MaterialApp(
  debugShowCheckedModeBanner: false,
  theme: AppTheme.light(),
  locale: const Locale('en'),
  supportedLocales: AppLocalizations.supportedLocales,
  localizationsDelegates: [
    const PseudoLocalizationsDelegate(),
    ...AppLocalizations.localizationsDelegates.where(
      (d) => d != AppLocalizations.delegate,
    ),
  ],
  home: Builder(builder: build),
);
