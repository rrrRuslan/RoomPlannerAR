import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

/// Loading state of the launch: the standard spinner (32 dp, `primary`) in the
/// centre, no text, no actions (`docs/design/screens/launch.md`, section 2).
class LaunchLoadingView extends StatelessWidget {
  const LaunchLoadingView({super.key});

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return ColoredBox(
      color: scheme.surface,
      child: SafeArea(
        child: Center(
          child: Semantics(
            label: AppLocalizations.of(context).launchLoading,
            liveRegion: false,
            child: SizedBox.square(
              dimension: 32,
              child: CircularProgressIndicator(
                color: scheme.primary,
                strokeWidth: 3,
              ),
            ),
          ),
        ),
      ),
    );
  }
}
