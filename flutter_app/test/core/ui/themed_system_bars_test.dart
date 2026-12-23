import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/app/app.dart';
import 'package:room_planner_ar/core/platform/connectivity.dart';
import 'package:room_planner_ar/features/gallery/data/gallery_repository.dart';
import 'package:room_planner_ar/features/gallery/domain/gallery_item.dart';

import '../../support/fake_connectivity.dart';
import '../../support/launch_app.dart';

class _NoItems extends Fake implements GalleryRepository {
  @override
  Future<List<GalleryItem>> list(GalleryItemKind kind) async => [];
}

void main() {
  for (final brightness in Brightness.values) {
    testWidgets('skeleton_statusBar_${brightness.name}Theme', (tester) async {
      phoneSurface(tester);
      tester.platformDispatcher.platformBrightnessTestValue = brightness;
      await tester.pumpWidget(
        ProviderScope(
          overrides: [
            connectivitySourceProvider.overrideWithValue(
              FakeConnectivitySource(),
            ),
            // Without files: the demo items cannot be written in fake time.
            galleryRepositoryProvider.overrideWithValue(_NoItems()),
            ...hermeticLaunchOverrides(),
          ],
          child: const RoomPlannerApp(),
        ),
      );
      await tester.pump();
      await tester.pump();
      // The splash is dark in both themes.
      expect(
        SystemChrome.latestStyle?.statusBarIconBrightness,
        Brightness.light,
      );

      // The splash and the launch are over: the main screen.
      await tester.pump(const Duration(seconds: 3));
      await tester.pumpAndSettle();
      final icons = brightness == Brightness.light
          ? Brightness.dark
          : Brightness.light;
      expect(find.text('Designs'), findsWidgets);
      expect(SystemChrome.latestStyle?.statusBarIconBrightness, icons);
      expect(SystemChrome.latestStyle?.statusBarBrightness, brightness);
      await tester.pumpWidget(const SizedBox());
    });
  }
}
