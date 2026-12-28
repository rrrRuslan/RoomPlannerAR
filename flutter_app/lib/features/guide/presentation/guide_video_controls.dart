import 'package:cupertino_ui/cupertino_ui.dart';
import 'package:flutter/rendering.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/ui/app_tokens.dart';

/// Tells whether the controls over a video must not hide: a screen reader,
/// switch control or a keyboard is in use (`user-guide.md`, 4.2).
class ControlsPinned extends StatefulWidget {
  const ControlsPinned({required this.builder, super.key});

  final Widget Function(BuildContext context, bool pinned) builder;

  @override
  State<ControlsPinned> createState() => _ControlsPinnedState();
}

class _ControlsPinnedState extends State<ControlsPinned> {
  @override
  void initState() {
    super.initState();
    FocusManager.instance.addHighlightModeListener(_changed);
  }

  @override
  void dispose() {
    FocusManager.instance.removeHighlightModeListener(_changed);
    super.dispose();
  }

  void _changed(FocusHighlightMode mode) => setState(() {});

  @override
  Widget build(BuildContext context) => widget.builder(
    context,
    MediaQuery.accessibleNavigationOf(context) ||
        FocusManager.instance.highlightMode == FocusHighlightMode.traditional,
  );
}

/// Controls that fade out; hidden ones take no taps and no focus.
class FadingControls extends StatelessWidget {
  const FadingControls({required this.visible, required this.child, super.key});

  final bool visible;
  final Widget child;

  @override
  Widget build(BuildContext context) => IgnorePointer(
    ignoring: !visible,
    child: ExcludeSemantics(
      excluding: !visible,
      child: ExcludeFocus(
        excluding: !visible,
        child: AnimatedOpacity(
          opacity: visible ? 1 : 0,
          duration: MediaQuery.disableAnimationsOf(context)
              ? Duration.zero
              : const Duration(milliseconds: 150),
          child: child,
        ),
      ),
    ),
  );
}

/// A round button of the player.
class VideoButton extends StatelessWidget {
  const VideoButton({
    required this.icon,
    required this.label,
    required this.onPressed,
    required this.size,
    this.iconSize = 24,
    this.background,
    this.foreground,
    this.order,
    super.key,
  });

  final IconData icon;
  final String label;

  /// `null`: not available, kept in its place.
  final VoidCallback? onPressed;
  final double size;
  final double iconSize;

  /// Over a picture by default.
  final Color? background;
  final Color? foreground;

  /// Place in the order of a screen reader.
  final double? order;

  @override
  Widget build(BuildContext context) {
    final extra = Theme.of(context).extension<AppExtraColors>()!;
    return Semantics(
      container: true,
      button: true,
      enabled: onPressed != null,
      label: label,
      onTap: onPressed,
      sortKey: order == null ? null : OrdinalSortKey(order!),
      child: SizedBox.square(
        dimension: size,
        child: Material(
          color: background ?? extra.imageScrim,
          shape: const CircleBorder(),
          clipBehavior: Clip.antiAlias,
          child: InkWell(
            onTap: onPressed,
            excludeFromSemantics: true,
            child: Icon(
              icon,
              size: iconSize,
              color: onPressed == null
                  ? extra.textTertiary
                  : foreground ?? extra.onImage,
            ),
          ),
        ),
      ),
    );
  }
}

/// 32 dp; over a frame it sits on a circle of 48.
class VideoSpinner extends StatelessWidget {
  const VideoSpinner({this.onScrim = false, super.key});

  final bool onScrim;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final color = theme.colorScheme.primary;
    final spinner = SizedBox.square(
      dimension: AppSpacing.xxl,
      child: theme.platform == TargetPlatform.iOS
          ? CupertinoActivityIndicator(radius: 16, color: color)
          : CircularProgressIndicator(color: color),
    );
    if (!onScrim) return spinner;
    return Container(
      width: kMinTouchTarget,
      height: kMinTouchTarget,
      alignment: Alignment.center,
      decoration: BoxDecoration(
        color: theme.colorScheme.scrim,
        shape: BoxShape.circle,
      ),
      child: spinner,
    );
  }
}
