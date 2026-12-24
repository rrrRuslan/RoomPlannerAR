import 'package:intl/intl.dart';
import 'package:flutter/semantics.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/ui/app_tokens.dart';
import 'package:room_planner_ar/features/ar_session/presentation/ar_announce.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

/// Background of the cards and buttons over the camera.
Color arOverlay(BuildContext context) =>
    Theme.of(context).colorScheme.surface.withValues(alpha: 0.75);

/// Above this the central button gets its own row.
bool arLargeFont(BuildContext context) =>
    MediaQuery.textScalerOf(context).scale(10) > 13;

/// The central button of the AR screen.
sealed class ArCenter {
  const ArCenter();
}

/// "Scan" or "OK"; disabled without [onTap].
final class ArCenterAction extends ArCenter {
  const ArCenterAction(this.label, this.onTap);

  final String label;
  final VoidCallback? onTap;
}

final class ArCenterProgress extends ArCenter {
  const ArCenterProgress(this.percent);

  final int percent;
}

final class ArCenterRestart extends ArCenter {
  const ArCenterRestart(this.onTap);

  final VoidCallback onTap;
}

/// A pill on the left or the right of the control row.
typedef ArPill = ({String label, VoidCallback? onTap});

/// The control row (`ar-session.md`, 2.2). The screen reader goes: left,
/// center, right.
class ArControls extends StatelessWidget {
  const ArControls({this.left, this.center, this.right, super.key});

  final ArPill? left;
  final ArCenter? center;
  final ArPill? right;

  @override
  Widget build(BuildContext context) {
    final large = arLargeFont(context);
    Widget side(ArPill? pill, Alignment alignment, double order) => Expanded(
      child: pill == null
          ? const SizedBox.shrink()
          : Align(
              alignment: alignment,
              heightFactor: 1,
              child: _Pill(pill, order: order, fill: large),
            ),
    );
    final middle = center == null
        ? null
        : Semantics(sortKey: const OrdinalSortKey(3), child: _Center(center!));
    return Padding(
      padding: const EdgeInsets.fromLTRB(
        AppSpacing.lg,
        0,
        AppSpacing.lg,
        AppSpacing.sm,
      ),
      child: Column(
        mainAxisSize: MainAxisSize.min,
        children: [
          if (large && middle != null) ...[
            middle,
            const SizedBox(height: AppSpacing.md),
          ],
          ConstrainedBox(
            constraints: BoxConstraints(
              minHeight: large ? kMinTouchTarget : 68,
            ),
            child: Row(
              children: [
                side(left, Alignment.centerLeft, 2),
                if (large)
                  const SizedBox(width: AppSpacing.md)
                else
                  SizedBox(width: 68, child: middle),
                side(right, Alignment.centerRight, 4),
              ],
            ),
          ),
        ],
      ),
    );
  }
}

class _Pill extends StatelessWidget {
  const _Pill(this.pill, {required this.order, required this.fill});

  final ArPill pill;
  final double order;
  final bool fill;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final color = theme.colorScheme.onSurface;
    final disabled = context.extraColors.textTertiary;
    return Semantics(
      sortKey: OrdinalSortKey(order),
      child: SizedBox(
        width: fill ? double.infinity : 112,
        child: TextButton(
          onPressed: pill.onTap,
          style: TextButton.styleFrom(
            backgroundColor: arOverlay(context),
            disabledBackgroundColor: arOverlay(context),
            foregroundColor: color,
            disabledForegroundColor: disabled,
            overlayColor: color,
            minimumSize: const Size(80, kMinTouchTarget),
            padding: const EdgeInsets.symmetric(horizontal: AppSpacing.sm),
            shape: const StadiumBorder(),
            textStyle: theme.textTheme.titleMedium,
          ),
          child: Text(pill.label, textAlign: TextAlign.center),
        ),
      ),
    );
  }
}

class _Center extends StatelessWidget {
  const _Center(this.center);

  final ArCenter center;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final scheme = theme.colorScheme;
    final extra = context.extraColors;
    final l10n = AppLocalizations.of(context);
    final size = MediaQuery.textScalerOf(context).scale(68).clamp(68.0, 112.0);

    Widget label(String text, Color color) => Padding(
      padding: const EdgeInsets.all(AppSpacing.sm),
      child: FittedBox(
        fit: BoxFit.scaleDown,
        child: Text(
          text,
          style: theme.textTheme.titleSmall?.copyWith(color: color),
        ),
      ),
    );
    Widget inner(Widget child, {required bool filled}) => Container(
      width: size - 12,
      height: size - 12,
      alignment: Alignment.center,
      decoration: BoxDecoration(
        shape: BoxShape.circle,
        color: filled ? scheme.primary : null,
      ),
      child: child,
    );
    Widget button(String name, VoidCallback? onTap, Widget child) => Semantics(
      button: true,
      enabled: onTap != null,
      label: name,
      onTap: onTap,
      excludeSemantics: true,
      child: Material(
        color: arOverlay(context),
        shape: const CircleBorder(),
        clipBehavior: Clip.antiAlias,
        child: InkWell(
          onTap: onTap,
          child: SizedBox.square(
            dimension: size,
            child: Center(child: child),
          ),
        ),
      ),
    );

    return switch (center) {
      ArCenterAction(label: final text, :final onTap) => button(
        text,
        onTap,
        inner(
          label(text, onTap == null ? extra.textTertiary : scheme.onPrimary),
          filled: onTap != null,
        ),
      ),
      ArCenterRestart(:final onTap) => button(
        l10n.arRestart,
        onTap,
        inner(
          Image.asset(
            'assets/images/ar/update.png',
            width: 24,
            height: 24,
            color: scheme.onPrimary,
          ),
          filled: true,
        ),
      ),
      ArCenterProgress(:final percent) => _Milestones(
        percent: percent,
        size: size,
        child: _progress(context, percent, size, label),
      ),
    };
  }

  Widget _progress(
    BuildContext context,
    int percent,
    double size,
    Widget Function(String text, Color color) label,
  ) {
    final scheme = Theme.of(context).colorScheme;
    final extra = context.extraColors;
    final l10n = AppLocalizations.of(context);
    return Container(
      width: size,
      height: size,
      decoration: BoxDecoration(
        shape: BoxShape.circle,
        color: arOverlay(context),
      ),
      child: Stack(
        fit: StackFit.expand,
        children: [
          Padding(
            padding: const EdgeInsets.all(2),
            child: CircularProgressIndicator(
              value: percent / 100,
              strokeWidth: 4,
              color: extra.textAction,
              backgroundColor: scheme.outline,
              semanticsLabel: l10n.arScanningProgress(percent),
            ),
          ),
          ExcludeSemantics(
            child: Center(
              child: label(
                NumberFormat.percentPattern(l10n.localeName)
                    .format(percent / 100),
                scheme.onSurface,
              ),
            ),
          ),
        ],
      ),
    );
  }
}

/// Announces the progress at 25, 50 and 75 percent.
class _Milestones extends StatefulWidget {
  const _Milestones({
    required this.percent,
    required this.size,
    required this.child,
  });

  final int percent;
  final double size;
  final Widget child;

  @override
  State<_Milestones> createState() => _MilestonesState();
}

class _MilestonesState extends State<_Milestones> {
  @override
  void didUpdateWidget(_Milestones oldWidget) {
    super.didUpdateWidget(oldWidget);
    final reached = widget.percent ~/ 25;
    if (reached > oldWidget.percent ~/ 25 && reached < 4) {
      arAnnounce(
        context,
        AppLocalizations.of(context).arScanningProgress(reached * 25),
      );
    }
  }

  @override
  Widget build(BuildContext context) => widget.child;
}
