import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/ui/app_theme.dart';
import 'package:room_planner_ar/core/ui/app_tokens.dart';

void main() {
  test('skeleton_theme_lightTokensMatchDesignReadme', () {
    final t = AppTheme.light();
    expect(t.colorScheme.primary, const Color(0xFFFFC424));
    expect(t.colorScheme.surface, const Color(0xFFF2F2F7));
    expect(t.colorScheme.error, const Color(0xFFFF3838));
    expect(t.extension<AppExtraColors>()!.success, const Color(0xFF75DC64));
    expect(t.textTheme.titleLarge!.fontSize, 17);
    expect(t.textTheme.labelLarge!.fontWeight, FontWeight.w600);
  });

  test('skeleton_theme_darkTokensMatchDesignReadme', () {
    final t = AppTheme.dark();
    expect(t.colorScheme.primary, const Color(0xFFF8CC37));
    expect(t.colorScheme.surface, const Color(0xFF020203));
    expect(t.colorScheme.error, const Color(0xFFFF6D6D));
    expect(
      t.extension<AppExtraColors>()!.surfaceElevated,
      const Color(0xFF1C1C1E),
    );
  });
}
