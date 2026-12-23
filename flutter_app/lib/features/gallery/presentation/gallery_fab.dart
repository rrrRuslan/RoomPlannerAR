import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/ui/app_tokens.dart';
import 'package:room_planner_ar/features/gallery/presentation/gallery_menu.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

const double _fabSize = 56;
const double _menuMinWidth = 220;

/// The "+" button (`gallery.md`, 2.1). With scans it offers "Add new design"
/// and "Add new scan" in a menu; without them it starts a design at once.
/// While something is being opened, and while the AR support is being checked,
/// it shows progress and ignores taps.
class GalleryFab extends StatelessWidget {
  const GalleryFab({
    required this.scans,
    required this.launching,
    required this.onAddDesign,
    required this.onAddScan,
    this.checking = false,
    super.key,
  });

  final bool scans;
  final bool launching;

  /// The AR support of the device is still being checked.
  final bool checking;
  final VoidCallback onAddDesign;
  final VoidCallback onAddScan;

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    return GalleryMenu(
      above: true,
      width: _menuMinWidth,
      validFor: (scans, launching, checking),
      items: [
        GalleryMenuItem(
          label: l10n.galleryAddDesign,
          icon: Icons.weekend,
          onSelected: onAddDesign,
        ),
        GalleryMenuItem(
          label: l10n.galleryAddScan,
          icon: Icons.view_in_ar,
          onSelected: onAddScan,
        ),
      ],
      builder: _button,
    );
  }

  Widget _button(BuildContext context, VoidCallback open, FocusNode focus) {
    final l10n = AppLocalizations.of(context);
    final scheme = Theme.of(context).colorScheme;
    final busy = launching || checking;
    final onTap = busy
        ? null
        : scans
        ? open
        : onAddDesign;
    return Semantics(
      button: true,
      container: true,
      enabled: !busy,
      label: launching
          ? l10n.galleryStarting
          : checking
          ? l10n.galleryCheckingAr
          : scans
          ? l10n.galleryAdd
          : l10n.galleryAddDesign,
      onTap: onTap,
      excludeSemantics: true,
      child: DecoratedBox(
        decoration: const BoxDecoration(
          shape: BoxShape.circle,
          boxShadow: AppElevation.floating,
        ),
        child: Material(
          color: scheme.primary,
          shape: const CircleBorder(),
          child: InkWell(
            focusNode: focus,
            customBorder: const CircleBorder(),
            onTap: onTap,
            child: SizedBox.square(
              dimension: _fabSize,
              child: Center(
                child: busy
                    ? SizedBox.square(
                        dimension: 24,
                        child: CircularProgressIndicator.adaptive(
                          strokeWidth: 2,
                          valueColor: AlwaysStoppedAnimation(scheme.onPrimary),
                        ),
                      )
                    : Icon(Icons.add, size: 24, color: scheme.onPrimary),
              ),
            ),
          ),
        ),
      ),
    );
  }
}
