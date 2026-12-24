import 'package:go_router/go_router.dart';
import 'package:riverpod_annotation/riverpod_annotation.dart';
import 'package:room_planner_ar/features/ar_entry/presentation/ar_entry_host.dart';
import 'package:room_planner_ar/features/gallery/presentation/coming_soon_screen.dart';
import 'package:room_planner_ar/features/gallery/presentation/gallery_screen.dart';
import 'package:room_planner_ar/features/launch/presentation/launch_screen.dart';

part 'router.g.dart';

abstract final class AppRoutes {
  static const launch = '/launch';
  static const gallery = '/';
  static const comingSoon = '/coming-soon';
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
        path: AppRoutes.gallery,
        // Until the AR screen is here, the stub stands for it.
        builder: (context, state) => ArEntryHost(
          onOpenAr: (_) => context.push<void>(AppRoutes.comingSoon),
          builder: (context, creating, create) => GalleryScreen(
            onOpenComingSoon: () => context.push(AppRoutes.comingSoon),
            onCreate: create,
            creating: creating,
          ),
        ),
      ),
      GoRoute(
        path: AppRoutes.comingSoon,
        builder: (context, state) => const ComingSoonScreen(),
      ),
    ],
  );
}
