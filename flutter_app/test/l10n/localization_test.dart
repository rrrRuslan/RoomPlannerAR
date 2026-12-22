import 'dart:convert';
import 'dart:io';

import 'package:flutter/foundation.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/app/app.dart';
import 'package:room_planner_ar/core/platform/connectivity.dart';
import 'package:room_planner_ar/core/ui/app_theme.dart';
import 'package:room_planner_ar/core/ui/state_view.dart';
import 'package:room_planner_ar/features/gallery/domain/design_summary.dart';
import 'package:room_planner_ar/features/gallery/domain/gallery_state.dart';
import 'package:room_planner_ar/features/gallery/presentation/gallery_view.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

import '../support/fake_connectivity.dart';
import '../support/pseudo_localizations.dart';

void main() {
  test(
    'localization_externalizedInterfaceStrings_noHardcodedTextInWidgets',
    () {
      // Visible text must come from AppLocalizations: no string literal passed
      // to Text/SnackBar/tooltip/label/semanticLabel in lib/ (outside l10n).
      final pattern = RegExp(
        r'''(Text\(\s*|tooltip:\s*|semanticLabel:\s*|label:\s*|hintText:\s*|title:\s*Text\(\s*)(const\s+)?['"]''',
      );
      final offenders = <String>[];
      for (final f in Directory('lib').listSync(recursive: true)) {
        if (f is! File || !f.path.endsWith('.dart')) continue;
        if (f.path.contains('lib/l10n/') || f.path.endsWith('.g.dart')) {
          continue;
        }
        final lines = f.readAsLinesSync();
        for (var i = 0; i < lines.length; i++) {
          if (pattern.hasMatch(lines[i])) offenders.add('${f.path}:${i + 1}');
        }
      }
      expect(offenders, isEmpty);
    },
  );

  test(
    'localization_externalizedInterfaceStrings_pseudoLocaleCoversEveryArbKey',
    () {
      final arb = jsonDecode(
        File('lib/l10n/app_en.arb').readAsStringSync(),
      ) as Map<String, dynamic>;
      final keys = arb.keys.where((k) => !k.startsWith('@')).toSet();
      expect(PseudoAppLocalizations.keys, keys);
    },
  );

  testWidgets(
    'localization_externalizedInterfaceStrings_pseudoLocaleShowsNoUntranslatedText',
    (tester) async {
      await _size(tester, 390);
      await tester.pumpWidget(_pseudoApp(const GalleryState.empty()));
      await tester.pump();
      final texts = tester
          .widgetList<Text>(find.byType(Text))
          .map((t) => t.data ?? '')
          .where((t) => t.isNotEmpty);
      expect(texts, isNotEmpty);
      for (final t in texts) {
        expect(t, startsWith('['), reason: 'not from resources: $t');
      }
    },
  );

  for (final platform in [TargetPlatform.iOS, TargetPlatform.android]) {
    for (final (tag, locales) in [
      ('enGB', [const Locale('en', 'GB')]),
      ('ukUA', [const Locale('uk', 'UA')]),
      ('invalid', [const Locale('xx', 'ZZ')]),
    ]) {
      testWidgets(
        'localization_fallbackToEnglishForUnsupportedLanguages_${tag}_${platform.name}',
        (tester) async {
          debugDefaultTargetPlatformOverride = platform;
          tester.platformDispatcher.localesTestValue = locales;
          addTearDown(tester.platformDispatcher.clearLocalesTestValue);
          try {
            await tester.pumpWidget(
              ProviderScope(
                overrides: [
                  connectivitySourceProvider.overrideWithValue(
                    FakeConnectivitySource(),
                  ),
                ],
                child: const RoomPlannerApp(),
              ),
            );
            await tester.pump();
            final l10n = AppLocalizations.of(
              tester.element(find.byType(Scaffold).first),
            );
            expect(l10n.localeName, 'en');
            expect(l10n.galleryTitle, 'Designs');
          } finally {
            debugDefaultTargetPlatformOverride = null;
          }
        },
      );
    }
  }

  test('localization_fallbackToEnglishForUnsupportedLanguages_supportedLanguagesAreOnlyEnglish', () {
    expect(AppLocalizations.supportedLocales, [const Locale('en')]);
    // Android 13+ per-app language list and iOS Settings entry.
    final locales = File('android/app/src/main/res/xml/locales_config.xml')
        .readAsStringSync();
    expect(RegExp('<locale ').allMatches(locales), hasLength(1));
    expect(locales, contains('android:name="en"'));
    expect(
      File('android/app/src/main/AndroidManifest.xml').readAsStringSync(),
      contains('android:localeConfig="@xml/locales_config"'),
    );
    final plist = File('ios/Runner/Info.plist').readAsStringSync();
    expect(
      plist,
      matches(
        RegExp(
          r'<key>CFBundleLocalizations</key>\s*<array>\s*<string>en</string>\s*</array>',
        ),
      ),
    );
  });

  group('layouts tolerate longer translations (pseudo-locale, 320dp)', () {
    final screens = <String, Widget Function(BuildContext)>{
      'galleryContent': (_) => GalleryView(
        state: GalleryState.content([
          DesignSummary(
            id: '1',
            name: 'Living room',
            updatedAt: DateTime.utc(2026),
          ),
        ]),
      ),
      'galleryEmpty': (_) => const GalleryView(state: GalleryState.empty()),
      'galleryError': (_) => const GalleryView(state: GalleryState.error()),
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

Widget _pseudoApp(GalleryState state) =>
    _pseudoWidget((_) => GalleryView(state: state));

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
