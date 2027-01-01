import 'package:go_router/go_router.dart';
import 'package:riverpod_annotation/riverpod_annotation.dart';
import 'package:room_planner_ar/features/ar_entry/presentation/ar_entry_host.dart';
import 'package:room_planner_ar/features/ar_session/presentation/ar_session_screen.dart';
import 'package:room_planner_ar/app/crossfade_page.dart';
import 'package:room_planner_ar/core/platform/platform_info.dart';
import 'package:room_planner_ar/features/gallery/presentation/gallery_tab.dart';
import 'package:room_planner_ar/features/room_scan/presentation/room_scan_screen.dart';
import 'package:room_planner_ar/features/consent/presentation/consent_screen.dart';
import 'package:room_planner_ar/features/consent/presentation/privacy_screen.dart';
import 'package:room_planner_ar/features/launch/presentation/launch_flow.dart';
import 'package:room_planner_ar/features/onboarding/presentation/onboarding_screen.dart';
import 'package:room_planner_ar/features/gallery/domain/gallery_item.dart';
import 'package:room_planner_ar/features/gallery/presentation/coming_soon_screen.dart';
import 'package:room_planner_ar/features/gallery/presentation/gallery_screen.dart';
import 'package:room_planner_ar/features/guide/presentation/guide_player_screen.dart';
import 'package:room_planner_ar/features/guide/presentation/guide_screen.dart';
import 'package:room_planner_ar/features/launch/presentation/launch_screen.dart';

part 'router.g.dart';

abstract final class AppRoutes {
  static const launch = '/launch';
  static const gallery = '/';
  static const consent = '/consent';
  static const onboarding = '/onboarding';
  static const comingSoon = '/coming-soon';
  static const arDesign = '/ar/design';
  static const roomScan = '/scan';
  static const guide = '/guide';
  static const guidePlayer = '/guide/player';
  static const privacy = '/guide/privacy';
}

@Riverpod(keepAlive: true)
GoRouter appRouter(Ref ref) {
  return GoRouter(
    initialLocation: AppRoutes.launch,
    routes: [
      GoRoute(
        path: AppRoutes.launch,
        builder: (context, state) => const LaunchScreen(),
      ),
      GoRoute(
        path: AppRoutes.consent,
        pageBuilder: (context, state) => CrossfadePage<void>(
          key: state.pageKey,
          child: ConsentScreen(
            onDone: () async {
              final next = await ref.read(routeAfterConsentProvider)();
              if (context.mounted) context.go(next);
            },
          ),
        ),
      ),
      GoRoute(
        path: AppRoutes.onboarding,
        pageBuilder: (context, state) => CrossfadePage<void>(
          key: state.pageKey,
          child: OnboardingScreen(onDone: () => context.go(AppRoutes.gallery)),
        ),
      ),
      GoRoute(
        path: AppRoutes.gallery,
        pageBuilder: (context, state) => CrossfadePage<void>(
          key: state.pageKey,
          child: ArEntryHost(
            onOpenAr: (kind) async {
              if (kind == GalleryItemKind.design) {
                return context.push<void>(AppRoutes.arDesign);
              }
              // The guided scan of Android comes later, its action still
              // opens the stub.
              if (ref.read(appPlatformProvider) == AppPlatform.android) {
                return context.push<void>(AppRoutes.comingSoon);
              }
              final tab = ref.read(galleryTabProvider.notifier);
              // Every way out of a scan ends on Scans.
              tab.select(GalleryItemKind.scan);
              await context.push<void>(AppRoutes.roomScan);
            },
            builder: (context, creating, create) => GalleryScreen(
              onOpenComingSoon: () => context.push(AppRoutes.comingSoon),
              onOpenGuide: () => context.push(AppRoutes.guide),
              onCreate: create,
              creating: creating,
            ),
          ),
        ),
      ),
      GoRoute(
        path: AppRoutes.arDesign,
        builder: (context, state) => ArSessionScreen(onExit: context.pop),
      ),
      GoRoute(
        path: AppRoutes.roomScan,
        builder: (context, state) => RoomScanScreen(onExit: context.pop),
      ),
      GoRoute(
        path: AppRoutes.guide,
        builder: (context, state) => GuideScreen(
          onOpenPrivacy: () => context.push<void>(AppRoutes.privacy),
          onOpenTopic: (args) =>
              context.push<void>(AppRoutes.guidePlayer, extra: args),
        ),
      ),
      GoRoute(
        path: AppRoutes.guidePlayer,
        // Without the topics (a restored or typed location) there is no player.
        redirect: (context, state) =>
            state.extra is GuidePlayerArgs ? null : AppRoutes.guide,
        builder: (context, state) =>
            GuidePlayerScreen(args: state.extra! as GuidePlayerArgs),
      ),
      GoRoute(
        path: AppRoutes.privacy,
        builder: (context, state) => const PrivacyScreen(),
      ),
      GoRoute(
        path: AppRoutes.comingSoon,
        builder: (context, state) => const ComingSoonScreen(),
      ),
    ],
  );
}
