import 'package:flutter/semantics.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/ui/app_tokens.dart';

/// A row of a gallery menu.
class GalleryMenuItem {
  const GalleryMenuItem({
    required this.label,
    required this.icon,
    required this.onSelected,
    this.enabled = true,
  });

  final String label;
  final IconData icon;
  final VoidCallback onSelected;
  final bool enabled;
}

/// Told up the tree when a gallery menu opens or closes.
class GalleryMenuNotification extends Notification {
  const GalleryMenuNotification({required this.open});

  final bool open;
}

/// A menu of the gallery (`gallery.md`, 2.1 and 2.2) next to the button that
/// opens it, right edges aligned. A tap anywhere else or "back" closes it.
class GalleryMenu extends StatefulWidget {
  const GalleryMenu({
    required this.items,
    required this.builder,
    required this.width,
    this.above = false,
    this.validFor,
    super.key,
  });

  final List<GalleryMenuItem> items;

  /// The button; `open` shows the menu.
  final Widget Function(
    BuildContext context,
    VoidCallback open,
    FocusNode focus,
  )
  builder;

  /// The least width; the menu grows with its texts.
  final double width;

  /// Over the button instead of under it.
  final bool above;

  /// What the items were offered for; an open menu closes when it changes.
  final Object? validFor;

  @override
  State<GalleryMenu> createState() => _GalleryMenuState();
}

class _GalleryMenuState extends State<GalleryMenu> {
  final _portal = OverlayPortalController();
  final _link = LayerLink();
  final _focus = FocusNode();

  /// The menu is in the overlay; "back" must close it first.
  bool _open = false;

  @override
  void didUpdateWidget(GalleryMenu oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (!_open || widget.validFor == oldWidget.validFor) return;
    // The overlay cannot be hidden during a build.
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (mounted && _open) _close();
    });
  }

  @override
  void dispose() {
    _focus.dispose();
    super.dispose();
  }

  void _show() {
    _portal.show();
    setState(() => _open = true);
    const GalleryMenuNotification(open: true).dispatch(context);
  }

  void _close() {
    _portal.hide();
    setState(() => _open = false);
    const GalleryMenuNotification(open: false).dispatch(context);
    // Back to the button that opened the menu, for the keyboard and, once the
    // menu is gone, for a screen reader.
    _focus.requestFocus();
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (!mounted) return;
      _focus.context?.findRenderObject()?.sendSemanticsEvent(
        const FocusSemanticEvent(),
      );
    });
  }

  @override
  Widget build(BuildContext context) => PopScope(
    canPop: !_open,
    onPopInvokedWithResult: (didPop, _) {
      if (!didPop && _open) _close();
    },
    child: OverlayPortal(
      controller: _portal,
      overlayChildBuilder: _menu,
      child: CompositedTransformTarget(
        link: _link,
        child: widget.builder(context, _show, _focus),
      ),
    ),
  );

  Widget _menu(BuildContext context) {
    final theme = Theme.of(context);
    final reduced = MediaQuery.disableAnimationsOf(context);
    final radius = BorderRadius.circular(AppRadius.md);
    final above = widget.above;
    final corner = above ? Alignment.bottomRight : Alignment.topRight;

    final disabled = context.extraColors.textTertiary;

    Widget row(GalleryMenuItem item) => Semantics(
      button: true,
      enabled: item.enabled,
      child: InkWell(
        onTap: item.enabled
            ? () {
                _close();
                item.onSelected();
              }
            : null,
        child: ConstrainedBox(
          constraints: const BoxConstraints(minHeight: kMinTouchTarget),
          child: Padding(
            padding: const EdgeInsets.symmetric(
              horizontal: AppSpacing.lg,
              vertical: AppSpacing.md,
            ),
            child: Row(
              children: [
                Expanded(
                  child: Text(
                    item.label,
                    style: item.enabled
                        ? theme.textTheme.bodyLarge
                        : theme.textTheme.bodyLarge?.copyWith(color: disabled),
                  ),
                ),
                const SizedBox(width: AppSpacing.md),
                Icon(
                  item.icon,
                  size: 24,
                  color: item.enabled ? null : disabled,
                ),
              ],
            ),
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
          targetAnchor: above ? Alignment.topRight : Alignment.bottomRight,
          followerAnchor: corner,
          offset: Offset(0, above ? -AppSpacing.sm : 0),
          child: Align(
            alignment: corner,
            child: TweenAnimationBuilder<double>(
              tween: Tween(begin: 0, end: 1),
              duration: Duration(milliseconds: reduced ? 100 : 150),
              builder: (context, t, child) => Opacity(
                opacity: t,
                child: Transform.scale(
                  scale: reduced ? 1 : 0.95 + 0.05 * t,
                  alignment: corner,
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
                        minWidth: widget.width,
                        maxWidth:
                            MediaQuery.sizeOf(context).width -
                            2 * AppSpacing.lg,
                      ),
                      child: IntrinsicWidth(
                        child: SingleChildScrollView(
                          child: Column(
                            mainAxisSize: MainAxisSize.min,
                            crossAxisAlignment: CrossAxisAlignment.stretch,
                            children: [
                              for (final (i, item) in widget.items.indexed) ...[
                                if (i > 0)
                                  const Divider(height: 1, thickness: 1),
                                row(item),
                              ],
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
        ),
      ],
    );
  }
}
