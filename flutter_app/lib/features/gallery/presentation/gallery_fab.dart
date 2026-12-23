import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/ui/app_tokens.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

const double _fabSize = 56;
const double _menuMinWidth = 220;

/// The "+" button (`gallery.md`, 2.1). With scans it offers "Add new design"
/// and "Add new scan" in a menu; without them it starts a design at once.
/// While something is being opened it shows progress and ignores taps.
class GalleryFab extends StatefulWidget {
  const GalleryFab({
    required this.scans,
    required this.launching,
    required this.onAddDesign,
    required this.onAddScan,
    super.key,
  });

  final bool scans;
  final bool launching;
  final VoidCallback onAddDesign;
  final VoidCallback onAddScan;

  @override
  State<GalleryFab> createState() => _GalleryFabState();
}

class _GalleryFabState extends State<GalleryFab> {
  final _portal = OverlayPortalController();
  final _link = LayerLink();
  final _focus = FocusNode();

  /// The menu is in the overlay; the back button must close it first.
  bool _open = false;

  @override
  void dispose() {
    _focus.dispose();
    super.dispose();
  }

  void _show() {
    _portal.show();
    setState(() => _open = true);
  }

  void _close() {
    _portal.hide();
    setState(() => _open = false);
    // Back to the button that opened the menu.
    _focus.requestFocus();
  }

  void _choose(VoidCallback action) {
    _close();
    action();
  }

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final scheme = Theme.of(context).colorScheme;
    final launching = widget.launching;
    final onTap = launching
        ? null
        : widget.scans
        ? _show
        : widget.onAddDesign;
    return PopScope(
      canPop: !_open,
      onPopInvokedWithResult: (didPop, _) {
        if (!didPop && _open) _close();
      },
      child: OverlayPortal(
        controller: _portal,
        overlayChildBuilder: _menu,
        child: CompositedTransformTarget(
          link: _link,
          child: Semantics(
            button: true,
            container: true,
            enabled: !launching,
            label: launching
                ? l10n.galleryStarting
                : widget.scans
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
                  focusNode: _focus,
                  customBorder: const CircleBorder(),
                  onTap: onTap,
                  child: SizedBox.square(
                    dimension: _fabSize,
                    child: Center(
                      child: launching
                          ? SizedBox.square(
                              dimension: 24,
                              child: CircularProgressIndicator.adaptive(
                                strokeWidth: 2,
                                valueColor: AlwaysStoppedAnimation(
                                  scheme.onPrimary,
                                ),
                              ),
                            )
                          : Icon(Icons.add, size: 24, color: scheme.onPrimary),
                    ),
                  ),
                ),
              ),
            ),
          ),
        ),
      ),
    );
  }

  /// Over the button, right edges aligned; a tap anywhere else closes it.
  Widget _menu(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final theme = Theme.of(context);
    final reduced = MediaQuery.disableAnimationsOf(context);
    final radius = BorderRadius.circular(AppRadius.md);

    Widget row(String text, IconData icon, VoidCallback action) => InkWell(
      onTap: () => _choose(action),
      child: ConstrainedBox(
        constraints: const BoxConstraints(minHeight: kMinTouchTarget),
        child: Padding(
          padding: const EdgeInsets.symmetric(
            horizontal: AppSpacing.lg,
            vertical: AppSpacing.md,
          ),
          child: Row(
            children: [
              Expanded(child: Text(text, style: theme.textTheme.bodyLarge)),
              const SizedBox(width: AppSpacing.md),
              Icon(icon, size: 24),
            ],
          ),
        ),
      ),
    );

    return Stack(
      children: [
        Positioned.fill(
          child: GestureDetector(
            behavior: HitTestBehavior.opaque,
            excludeFromSemantics: true,
            onTap: _close,
          ),
        ),
        CompositedTransformFollower(
          link: _link,
          targetAnchor: Alignment.topRight,
          followerAnchor: Alignment.bottomRight,
          offset: const Offset(0, -AppSpacing.sm),
          child: Align(
            alignment: Alignment.bottomRight,
            child: TweenAnimationBuilder<double>(
              tween: Tween(begin: 0, end: 1),
              duration: Duration(milliseconds: reduced ? 100 : 150),
              builder: (context, t, child) => Opacity(
                opacity: t,
                child: Transform.scale(
                  scale: reduced ? 1 : 0.95 + 0.05 * t,
                  alignment: Alignment.bottomRight,
                  child: child,
                ),
              ),
              child: Semantics(
                scopesRoute: true,
                explicitChildNodes: true,
                onDismiss: _close,
                child: DecoratedBox(
                  decoration: BoxDecoration(
                    borderRadius: radius,
                    boxShadow: AppElevation.dialog,
                  ),
                  child: Material(
                    color: context.extraColors.surfaceElevated,
                    borderRadius: radius,
                    clipBehavior: Clip.antiAlias,
                    child: ConstrainedBox(
                      constraints: BoxConstraints(
                        minWidth: _menuMinWidth,
                        maxWidth:
                            MediaQuery.sizeOf(context).width -
                            2 * AppSpacing.lg,
                      ),
                      child: IntrinsicWidth(
                        child: Column(
                          mainAxisSize: MainAxisSize.min,
                          crossAxisAlignment: CrossAxisAlignment.stretch,
                          children: [
                            row(
                              l10n.galleryAddDesign,
                              Icons.weekend,
                              widget.onAddDesign,
                            ),
                            const Divider(height: 1, thickness: 1),
                            row(
                              l10n.galleryAddScan,
                              Icons.view_in_ar,
                              widget.onAddScan,
                            ),
                          ],
                        ),
                      ),
                    ),
                  ),
                ),
              ),
            ),
          ),
        ),
      ],
    );
  }
}
