import 'dart:convert';
import 'dart:io';

import 'package:flutter/foundation.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/formats/device_formats.dart';
import 'package:room_planner_ar/app/app.dart';

import '../support/launch_app.dart';

import 'package:room_planner_ar/core/platform/connectivity.dart';
import 'package:room_planner_ar/core/ui/app_theme.dart';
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
      // to a text widget or a text parameter in lib/ (outside l10n), also when
      // the formatter moved the literal to the next line.
      final pattern = RegExp(
        r'''(\bText(\.rich)?\(|\b(text|tooltip|message|label|labelText|hintText|helperText|errorText|semanticLabel|semanticsLabel):)\s*(const\s+)?r?['"]''',
      );
      final offenders = <String>[];
      for (final f in Directory('lib').listSync(recursive: true)) {
        if (f is! File || !f.path.endsWith('.dart')) continue;
        if (f.path.contains('lib/l10n/') || f.path.endsWith('.g.dart')) {
          continue;
        }
        final source = f.readAsStringSync();
        for (final match in pattern.allMatches(source)) {
          final line = '\n'.allMatches(source.substring(0, match.start)).length;
          offenders.add('${f.path}:${line + 1}');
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
                  ...hermeticLaunchOverrides(),
                ],
                child: const RoomPlannerApp(),
              ),
            );
            await tester.pump();
            final l10n = AppLocalizations.of(
              tester.element(find.byType(Scaffold).first),
            );
            expect(l10n.localeName, 'en');
            expect(l10n.galleryTitleDesigns, 'Designs');
            // Let the splash and the launch end before the tree goes away.
            await tester.pump(const Duration(seconds: 3));
            await tester.pumpWidget(const SizedBox());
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
}

Future<void> _size(WidgetTester tester, double width) async {
  tester.view.physicalSize = Size(width * 2, 700 * 2);
  tester.view.devicePixelRatio = 2;
  addTearDown(tester.view.reset);
}

Widget _pseudoApp(GalleryState state) => _pseudoWidget(
  (_) => GalleryView(
    state: state,
    now: DateTime.utc(2026),
    formats: DeviceFormats(),
  ),
);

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
