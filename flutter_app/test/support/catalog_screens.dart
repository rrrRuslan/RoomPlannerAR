import 'dart:io';

import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_riverpod/misc.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/platform/connectivity.dart';
import 'package:room_planner_ar/core/platform/platform_info.dart';
import 'package:room_planner_ar/core/ui/app_theme.dart';
import 'package:room_planner_ar/features/catalog/data/catalog_image_store.dart';
import 'package:room_planner_ar/features/catalog/data/catalog_providers.dart';
import 'package:room_planner_ar/features/catalog/domain/catalog.dart';
import 'package:room_planner_ar/features/catalog/domain/catalog_builder.dart';
import 'package:room_planner_ar/features/catalog/domain/model_download.dart';
import 'package:room_planner_ar/features/catalog/presentation/catalog_controller.dart';
import 'package:room_planner_ar/features/catalog/presentation/catalog_flow.dart';
import 'package:room_planner_ar/features/catalog/presentation/category_controller.dart';
import 'package:room_planner_ar/features/catalog/presentation/model_downloads.dart';
import 'package:room_planner_ar/features/connectivity/presentation/connectivity_banner_overlay.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

import 'catalog_fixtures.dart';
import 'catalog_harness.dart';
import 'fake_connectivity.dart';
import 'launch_app.dart';

/// The catalog the screens are shown with; [set] stands for new launch data.
class TestCatalog extends Notifier<CatalogState> {
  TestCatalog(this._initial);

  final CatalogState _initial;

  @override
  CatalogState build() => _initial;

  void set(CatalogState next) => state = next;
}

/// Downloads without files: records what the screens ask for, and [emit]
/// puts a card into any state.
class FakeDownloads extends ModelDownloads {
  FakeDownloads(this._initial);

  final ModelDownloadsState _initial;
  final lists = <ModelList, ModelInsertion>{};
  final closed = <ModelList>[];
  final selected = <String>[];
  SelectOutcome outcome = SelectOutcome.downloading;

  @override
  ModelDownloadsState build() => _initial;

  @override
  ModelList openList(String categoryId, ModelInsertion insertion) {
    final list = ModelList(categoryId, insertion);
    lists[list] = insertion;
    return list;
  }

  @override
  void closeList(ModelList list) => closed.add(list);

  @override
  Future<void> refresh() async {}

  @override
  Future<SelectOutcome> select(ModelList list, CatalogModel model) async {
    selected.add(model.id);
    if (!state.onDevice.contains(model.id)) return outcome;
    lists[list]!.insert((
      model: model,
      file: File('model'),
      version: model.version,
    ));
    return SelectOutcome.inserted;
  }

  void emit(ModelDownloadsState next) => state = next;
}

Catalog testCatalog({
  Map<String, dynamic>? menu,
  Map<String, dynamic>? models,
  Map<String, dynamic>? tags,
}) => buildCatalog(
  menu: menu ?? menuJson(),
  models: models ?? modelsJson(),
  tags: tags ?? tagsJson(),
  format: ModelFormat.usdz,
  apiOrigin: Uri.parse('https://files.example'),
);

/// Records the pictures the screens throw away.
class FakePictureStore implements CatalogImageStore {
  final discarded = <Uri>[];
  void Function()? onDiscard;

  @override
  Future<void> discard(Uri url) async {
    discarded.add(url);
    onDiscard?.call();
  }

  @override
  dynamic noSuchMethod(Invocation invocation) => super.noSuchMethod(invocation);
}

/// The catalog screens over fakes, opened by a button that stands for the
/// editor.
class CatalogScreens {
  CatalogScreens({
    CatalogState? state,
    ModelDownloadsState downloads = const ModelDownloadsState(),
    bool online = true,
    this.platform = TargetPlatform.android,
    this.themeMode = ThemeMode.light,
    this.pictures = const {},
    this.replacement,
    this.replacedCategory,
    this.room,
    this.home,
    this.textScaler,
    this.overrides = const [],
  }) : initial = state ?? CatalogState.content(testCatalog()),
       source = FakeConnectivitySource(online: online),
       isOnline = online,
       downloads = FakeDownloads(downloads);

  final CatalogState initial;
  final FakeConnectivitySource source;
  final FakeDownloads downloads;
  final TargetPlatform platform;
  final ThemeMode themeMode;

  /// Picture files by the end of their address; others are missing.
  final Map<String, File> pictures;
  final Replacement? replacement;
  final String? replacedCategory;
  final String? room;

  /// Instead of the editor stub; nothing is opened then.
  final Widget? home;

  /// Instead of the linear one of the platform, as on Android 14.
  final TextScaler? textScaler;

  /// On top of the fakes of the catalog.
  final List<Override> overrides;

  late ProviderContainer container;
  final results = <ReadyModel?>[];
  final pictureStore = FakePictureStore();
  final requestedPictures = <Uri>[];
  int retries = 0;

  /// What "Retry" finds.
  bool isOnline;

  late final _catalog = NotifierProvider<TestCatalog, CatalogState>(
    () => TestCatalog(initial),
  );

  void setCatalog(CatalogState next) =>
      container.read(_catalog.notifier).set(next);

  Future<void> pump(
    WidgetTester tester, {
    double textScale = 1,
    double width = 390,
    double height = 844,
  }) async {
    phoneSurface(tester, textScale: textScale, width: width, height: height);
    await tester.pumpWidget(
      ProviderScope(
        overrides: [
          ...overrides,
          connectivitySourceProvider.overrideWithValue(source),
          appPlatformProvider.overrideWithValue(
            platform == TargetPlatform.iOS
                ? AppPlatform.ios
                : AppPlatform.android,
          ),
          catalogProvider.overrideWith((ref) => ref.watch(_catalog)),
          modelDownloadsProvider.overrideWith(() => downloads),
          selectedRoomStoreProvider.overrideWith((ref) => MemoryText(room)),
          catalogRetryProvider.overrideWith(
            (ref) => () {
              retries++;
              return isOnline;
            },
          ),
          catalogImageStoreProvider.overrideWith((ref) async => pictureStore),
          catalogImageProvider.overrideWith((ref, url) async {
            requestedPictures.add(url);
            for (final MapEntry(:key, :value) in pictures.entries) {
              if ('$url'.endsWith(key)) return value;
            }
            return null;
          }),
        ],
        child: Consumer(
          builder: (context, ref, _) {
            container = ProviderScope.containerOf(context);
            return MaterialApp(
              debugShowCheckedModeBanner: false,
              theme: AppTheme.light().copyWith(platform: platform),
              darkTheme: AppTheme.dark().copyWith(platform: platform),
              themeMode: themeMode,
              supportedLocales: AppLocalizations.supportedLocales,
              localizationsDelegates: AppLocalizations.localizationsDelegates,
              builder: (context, child) {
                final banners = ConnectivityBannerOverlay(child: child!);
                final scaler = textScaler;
                if (scaler == null) return banners;
                return MediaQuery(
                  data: MediaQuery.of(context).copyWith(textScaler: scaler),
                  child: banners,
                );
              },
              home:
                  home ??
                  Scaffold(
                    body: Center(
                      child: Builder(
                        builder: (context) => TextButton(
                          onPressed: () async {
                            final replace = replacement;
                            results.add(
                              replace == null
                                  ? await openCatalog(context)
                                  : await openReplacement(
                                      context,
                                      categoryId: replacedCategory!,
                                      replacement: replace,
                                    ),
                            );
                          },
                          child: const Text('EDITOR'),
                        ),
                      ),
                    ),
                  ),
            );
          },
        ),
      ),
    );
    await tester.pump();
    if (home != null) return settleScreens(tester);
    await tester.tap(find.text('EDITOR'));
    await settleScreens(tester);
  }

  /// "Kitchen" is selected by default in the test data.
  Future<void> open(WidgetTester tester, String category) async {
    await tester.tap(find.bySemanticsLabel(category));
    await settleScreens(tester);
  }
}

/// Transitions and lazy providers; not `pumpAndSettle`, since placeholders
/// and progress rings animate for ever.
Future<void> settleScreens(WidgetTester tester) async {
  for (var i = 0; i < 8; i++) {
    await tester.pump(const Duration(milliseconds: 100));
  }
}
