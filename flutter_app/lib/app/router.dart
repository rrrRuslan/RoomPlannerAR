import 'package:flutter/foundation.dart';
import 'package:go_router/go_router.dart';
import 'package:riverpod_annotation/riverpod_annotation.dart';
import 'package:room_planner_ar/features/ar_entry/presentation/ar_entry_host.dart';
import 'package:room_planner_ar/features/ar_session/presentation/ar_session_screen.dart';
import 'package:room_planner_ar/features/catalog/presentation/catalog_debug_screen.dart';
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
  static const comingSoon = '/coming-soon';
  static const arDesign = '/ar/design';
  static const guide = '/guide';
  static const guidePlayer = '/guide/player';

  /// Registered in debug builds only.
  static const debugCatalog = '/debug/catalog';
}

/// Whether the entries that stand for later slices exist: debug builds only
/// (`kDebugMode` is a constant, so a release build drops them).
@Riverpod(keepAlive: true)
bool debugEntries(Ref ref) => kDebugMode;

@Riverpod(keepAlive: true)
GoRouter appRouter(Ref ref) {
  // The constant first: a release build drops the screens behind it.
  final debug = kDebugMode && ref.watch(debugEntriesProvider);
  return GoRouter(
    initialLocation: AppRoutes.launch,
    routes: [
      GoRoute(
        path: AppRoutes.launch,
        builder: (context, state) => const LaunchScreen(),
      ),
      GoRoute(
        path: AppRoutes.gallery,
        builder: (context, state) => ArEntryHost(
          // Room scanning comes later, its action still opens the stub.
          onOpenAr: (kind) => context.push<void>(switch (kind) {
            GalleryItemKind.design => AppRoutes.arDesign,
            GalleryItemKind.scan => AppRoutes.comingSoon,
          }),
          builder: (context, creating, create) => GalleryScreen(
            onOpenComingSoon: () => context.push(AppRoutes.comingSoon),
            onOpenGuide: () => context.push(AppRoutes.guide),
            onCreate: create,
            creating: creating,
            onOpenDebugCatalog: debug
                ? () => context.push(AppRoutes.debugCatalog)
                : null,
          ),
        ),
      ),
      if (debug)
        GoRoute(
          path: AppRoutes.debugCatalog,
          builder: (context, state) => const CatalogDebugScreen(),
        ),
      GoRoute(
        path: AppRoutes.arDesign,
        builder: (context, state) => ArSessionScreen(onExit: context.pop),
      ),
      GoRoute(
        path: AppRoutes.guide,
        builder: (context, state) => GuideScreen(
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
        path: AppRoutes.comingSoon,
        builder: (context, state) => const ComingSoonScreen(),
      ),
    ],
  );
}
