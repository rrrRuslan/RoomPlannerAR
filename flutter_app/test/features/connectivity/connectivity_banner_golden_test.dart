import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

import '../../support/banner_app.dart';
import '../../support/fake_connectivity.dart';

enum _Kind { lost, restored }

class _Case {
  const _Case(
    this.name,
    this.kind, {
    this.dark = false,
    this.textScale = 1.0,
    this.cutout = false,
  });

  final String name;
  final _Kind kind;
  final bool dark;
  final double textScale;
  final bool cutout;
}

const _cases = [
  _Case('lost_light', _Kind.lost),
  _Case('lost_dark', _Kind.lost, dark: true),
  _Case('restored_light', _Kind.restored),
  _Case('restored_dark', _Kind.restored, dark: true),
  _Case('restored_light_largestFont', _Kind.restored, textScale: 2),
  _Case('lost_dark_largestFont', _Kind.lost, dark: true, textScale: 2),
  _Case('lost_light_cutout', _Kind.lost, cutout: true),
];

void main() {
  for (final c in _cases) {
    final requirement = c.textScale > 1 || c.cutout
        ? 'connectionBannersAreAccessible'
        : c.kind == _Kind.lost
        ? 'connectionLostBanner'
        : 'connectionRestoredBanner';
    testWidgets('connectivity_${requirement}_${c.name}Golden', (tester) async {
      tester.view.physicalSize = const Size(390 * 2, 844 * 2);
      tester.view.devicePixelRatio = 2;
      if (c.cutout) tester.view.padding = const FakeViewPadding(top: 59 * 2);
      tester.platformDispatcher.textScaleFactorTestValue = c.textScale;
      addTearDown(tester.view.reset);
      addTearDown(tester.platformDispatcher.clearAllTestValues);

      final source = FakeConnectivitySource();
      await tester.pumpWidget(
        BannerHarness(
          source: source,
          themeMode: c.dark ? ThemeMode.dark : ThemeMode.light,
        ),
      );
      await tester.pump();
      source.set(online: false);
      await tester.pump(const Duration(seconds: 2));
      if (c.kind == _Kind.restored) {
        await tester.pump(const Duration(milliseconds: 300));
        source.set(online: true);
      }
      await tester.pump();
      await tester.pump(const Duration(milliseconds: 50));
      await tester.pump(const Duration(milliseconds: 500)); // transitions done

      await expectLater(
        find.byType(MaterialApp),
        matchesGoldenFile('goldens/banner_${c.name}.png'),
      );
    });
  }
}
