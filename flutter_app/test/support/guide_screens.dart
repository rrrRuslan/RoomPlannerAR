import 'dart:io';

import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_riverpod/misc.dart' show Override;
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/analytics/collection.dart';
import 'package:room_planner_ar/core/network/reconnect_retry.dart';
import 'package:room_planner_ar/features/consent/data/consent_store.dart';
import 'package:room_planner_ar/features/consent/presentation/privacy_screen.dart';
import 'package:room_planner_ar/core/platform/connectivity.dart';
import 'package:room_planner_ar/core/platform/platform_info.dart';
import 'package:room_planner_ar/core/platform/video_device.dart';
import 'package:room_planner_ar/features/guide/data/plugin_guide_video.dart';
import 'package:room_planner_ar/core/platform/scan_support.dart';
import 'package:room_planner_ar/core/ui/app_theme.dart';
import 'package:room_planner_ar/features/catalog/data/catalog_image_store.dart';
import 'package:room_planner_ar/features/catalog/data/catalog_providers.dart';
import 'package:room_planner_ar/features/connectivity/presentation/connectivity_banner_overlay.dart';
import 'package:room_planner_ar/features/guide/presentation/guide_player_screen.dart';
import 'package:room_planner_ar/features/guide/presentation/guide_screen.dart';
import 'package:room_planner_ar/features/launch/domain/launch_part.dart';
import 'package:room_planner_ar/features/launch/domain/launch_snapshot.dart';
import 'package:room_planner_ar/features/launch/presentation/launch_loader.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

import 'fake_ar_bridge.dart';
import 'fake_connectivity.dart';
import 'fake_consent.dart';
import 'fake_guide_video.dart';
import 'launch_app.dart';

/// Launch data with the given guide topics.
LaunchSnapshot guideSnapshot(
  List<Map<String, dynamic>>? topics, {
  AttemptStatus attempt = AttemptStatus.finished,
  PartFailure? failure,
}) => LaunchSnapshot(
  attempt: attempt,
  parts: {
    LaunchPart.guide: PartState(
      freshness: topics == null ? PartFreshness.missing : PartFreshness.fresh,
      failure: failure,
      json: topics == null ? null : {'topics': topics},
    ),
  },
);

String topicId(int n) =>
    '77777777-7777-4777-8777-${n.toString().padLeft(12, '0')}';

Map<String, dynamic> topicJson(
  int n,
  String section,
  String title, {
  int? position,
  String? icon,
  List<String>? platforms,
}) => {
  'id': topicId(n),
  'section': section,
  'position': position ?? n,
  'title': title,
  'videoUrl': 'https://files.example/video$n',
  'iconUrl': ?icon,
  'platforms': ?platforms,
};

/// Two sections; only the first topic has an icon.
List<Map<String, dynamic>> someTopics() => [
  topicJson(
    1,
    'designs',
    'Creating the First Session',
    icon: 'https://files.example/icon1',
  ),
  topicJson(2, 'designs', 'Save, Manage & Export PDF'),
  topicJson(3, 'scans', 'Model Categories Menu Operations'),
];

/// The loader of the launch data as the guide sees it.
class FakeLoader extends LaunchLoader {
  FakeLoader(this._initial);

  final LaunchSnapshot _initial;
  int retries = 0;

  @override
  LaunchSnapshot build() => _initial;

  @override
  Future<void> retry() async => retries++;

  void set(LaunchSnapshot next) => state = next;
}

/// The guide screens over fakes, with the menu as the first route.
class GuideScreens {
  GuideScreens({
    LaunchSnapshot? snapshot,
    bool online = true,
    this.platform = TargetPlatform.android,
    this.themeMode = ThemeMode.light,
    this.pictures = const {},
    FakeArBridge? bridge,
    this.overrides = const [],
  }) : loader = FakeLoader(snapshot ?? guideSnapshot(someTopics())),
       source = FakeConnectivitySource(online: online),
       bridge = bridge ?? FakeArBridge();

  final FakeLoader loader;
  final FakeConnectivitySource source;
  final TargetPlatform platform;
  final ThemeMode themeMode;
  final FakeArBridge bridge;

  /// Icon files by the end of their address; others are missing.
  final Map<String, File> pictures;
  final List<Override> overrides;

  late final videos = FakeVideos(aspectRatio: videoAspectRatio);
  double videoAspectRatio = 384 / 848;
  final device = FakeVideoDevice();
  final consent = MemoryConsentStore.answered();
  final collection = FakeCollection();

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
          connectivitySourceProvider.overrideWithValue(source),
          appPlatformProvider.overrideWithValue(
            platform == TargetPlatform.iOS
                ? AppPlatform.ios
                : AppPlatform.android,
          ),
          arBridgeProvider.overrideWithValue(bridge),
          guideVideoFactoryProvider.overrideWithValue(videos.create),
          videoDeviceProvider.overrideWithValue(device),
          consentStoreProvider.overrideWithValue(consent),
          collectionControlProvider.overrideWithValue(collection),
          assetOriginProvider.overrideWithValue(null),
          launchLoaderProvider.overrideWith(() => loader),
          guideIconProvider.overrideWith((ref, url) async {
            for (final MapEntry(:key, :value) in pictures.entries) {
              if ('$url'.endsWith(key)) return value;
            }
            return null;
          }),
          ...overrides,
        ],
        child: Consumer(
          builder: (context, ref, _) {
            ref.watch(reconnectRetryProvider);
            return MaterialApp(
              debugShowCheckedModeBanner: false,
              theme: AppTheme.light().copyWith(platform: platform),
              darkTheme: AppTheme.dark().copyWith(platform: platform),
              themeMode: themeMode,
              supportedLocales: AppLocalizations.supportedLocales,
              localizationsDelegates: AppLocalizations.localizationsDelegates,
              builder: (context, child) =>
                  ConnectivityBannerOverlay(child: child!),
              home: Builder(
                builder: (context) => GuideScreen(
                  onOpenPrivacy: () => Navigator.of(context).push<void>(
                    MaterialPageRoute<void>(
                      builder: (_) => const PrivacyScreen(),
                    ),
                  ),
                  onOpenTopic: (args) => Navigator.of(context).push(
                    MaterialPageRoute<void>(
                      builder: (_) => GuidePlayerScreen(args: args),
                    ),
                  ),
                ),
              ),
            );
          },
        ),
      ),
    );
    await settleGuide(tester);
  }
}

/// Not `pumpAndSettle`: the skeleton pulses for ever.
Future<void> settleGuide(WidgetTester tester) async {
  for (var i = 0; i < 8; i++) {
    await tester.pump(const Duration(milliseconds: 100));
  }
}
