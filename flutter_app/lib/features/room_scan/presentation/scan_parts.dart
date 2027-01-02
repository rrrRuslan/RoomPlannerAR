import 'package:cupertino_ui/cupertino_ui.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/ui/app_tokens.dart';
import 'package:room_planner_ar/features/ar_session/presentation/ar_announce.dart';
import 'package:room_planner_ar/features/ar_session/presentation/ar_controls.dart';

/// Buttons stand one under another with a large font or on a narrow screen
/// (`room-scan.md`, 10).
bool scanStacked(BuildContext context) =>
    arLargeFont(context) || MediaQuery.sizeOf(context).width < 360;

/// A button of the scan screen; [primary] in the accent, else quiet.
class ScanButton extends StatelessWidget {
  const ScanButton({
    required this.label,
    required this.onTap,
    this.primary = false,
    this.overCamera = false,
    super.key,
  });

  final String label;
  final VoidCallback? onTap;
  final bool primary;

  /// Quiet over the camera is translucent.
  final bool overCamera;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final scheme = theme.colorScheme;
    final background = primary
        ? scheme.primary
        : overCamera
        ? arOverlay(context)
        : scheme.surfaceContainerHighest;
    final foreground = primary ? scheme.onPrimary : scheme.onSurface;
    return TextButton(
      onPressed: onTap,
      style: TextButton.styleFrom(
        backgroundColor: background,
        foregroundColor: foreground,
        overlayColor: foreground,
        minimumSize: const Size(112, kMinTouchTarget),
        padding: const EdgeInsets.symmetric(
          horizontal: AppSpacing.lg,
          vertical: AppSpacing.md,
        ),
        shape: const StadiumBorder(),
        textStyle: theme.textTheme.titleMedium,
      ),
      child: Text(label, textAlign: TextAlign.center),
    );
  }
}

/// Two buttons at the bottom: [left] and [right] apart, or [right], the main
/// one, above [left]. With [equal] they share the width.
class ScanButtonRow extends StatelessWidget {
  const ScanButtonRow({
    required this.left,
    this.right,
    this.equal = false,
    super.key,
  });

  final Widget left;
  final Widget? right;
  final bool equal;

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: const EdgeInsets.fromLTRB(
        AppSpacing.lg,
        AppSpacing.sm,
        AppSpacing.lg,
        AppSpacing.sm,
      ),
      child: scanStacked(context)
          ? Column(
              mainAxisSize: MainAxisSize.min,
              crossAxisAlignment: CrossAxisAlignment.stretch,
              spacing: AppSpacing.md,
              children: [?right, left],
            )
          : Row(
              spacing: AppSpacing.md,
              mainAxisAlignment: MainAxisAlignment.spaceBetween,
              children: equal
                  ? [
                      Expanded(child: left),
                      if (right case final right?) Expanded(child: right),
                    ]
                  : [left, ?right],
            ),
    );
  }
}

/// The card in the middle of the camera; scrolls when it has to.
class ScanCard extends StatelessWidget {
  const ScanCard({required this.child, super.key});

  final Widget child;

  @override
  Widget build(BuildContext context) => Container(
    constraints: const BoxConstraints(maxWidth: 320),
    decoration: BoxDecoration(
      color: arOverlay(context),
      borderRadius: BorderRadius.circular(AppRadius.lg),
    ),
    child: SingleChildScrollView(
      padding: const EdgeInsets.all(AppSpacing.xl),
      child: child,
    ),
  );
}

/// An opaque screen with a spinner: "Starting" and "Processing scan".
class ScanBusy extends StatelessWidget {
  const ScanBusy({required this.text, super.key});

  final String text;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final color = context.extraColors.textAction;
    return Center(
      child: ArAnnounced(
        message: text,
        child: Column(
          mainAxisSize: MainAxisSize.min,
          spacing: AppSpacing.lg,
          children: [
            SizedBox.square(
              dimension: 32,
              child: theme.platform == TargetPlatform.iOS
                  ? CupertinoActivityIndicator(radius: 16, color: color)
                  : CircularProgressIndicator(color: color),
            ),
            Text(text, style: theme.textTheme.titleMedium),
          ],
        ),
      ),
    );
  }
}
