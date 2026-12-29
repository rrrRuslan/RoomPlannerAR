import 'dart:math';

import 'package:flutter/semantics.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/ui/app_tokens.dart';
import 'package:room_planner_ar/features/catalog/presentation/catalog_ui.dart';
import 'package:room_planner_ar/features/connectivity/presentation/banner_inset.dart';
import 'package:room_planner_ar/features/launch/presentation/launch_state_layout.dart';

const _sides = AppSpacing.xxl;
const _maxWidth = 400.0;

/// An action of a one-time screen.
class OneTimeAction {
  const OneTimeAction(this.label, this.onPressed, {this.primary = false});

  final String label;
  final VoidCallback onPressed;
  final bool primary;
}

/// The frame of consent, intro and tips (`onboarding-and-consent.md`, 2): the
/// content centred or scrolled, the actions pinned under it unless, with their
/// padding and the safe area, they would take more than 40 % of the screen.
class OneTimeLayout extends ConsumerWidget {
  const OneTimeLayout({
    required this.content,
    required this.actions,
    super.key,
  });

  final List<Widget> content;
  final List<OneTimeAction> actions;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    // Read here: below the safe area it is gone.
    final inset = MediaQuery.paddingOf(context).bottom;
    return BannerInsetScope(
      extent: 0,
      child: Scaffold(
        body: LaunchStateLayout(
          child: LayoutBuilder(
            builder: (context, constraints) {
              final width = min(constraints.maxWidth - _sides * 2, _maxWidth);
              final style = Theme.of(context).textTheme.titleMedium;
              final scaler = wordFitScaler(context, [
                for (final action in actions) (action.label, style),
              ], width - AppSpacing.xl * 2);
              var height = AppSpacing.md * (actions.length - 1);
              for (final action in actions) {
                final painter = TextPainter(
                  text: TextSpan(text: action.label, style: style),
                  textDirection: Directionality.of(context),
                  textScaler: scaler,
                )..layout(maxWidth: width - AppSpacing.xl * 2);
                height += max(
                  kMinTouchTarget,
                  painter.height + AppSpacing.md * 2,
                );
                painter.dispose();
              }
              const under = EdgeInsets.only(
                top: AppSpacing.lg,
                bottom: AppSpacing.xl,
              );
              // What the pinned block would take from the text above it.
              final pinned =
                  height + under.vertical + inset <=
                  MediaQuery.sizeOf(context).height * 0.4;
              final buttons = Column(
                mainAxisSize: MainAxisSize.min,
                crossAxisAlignment: CrossAxisAlignment.stretch,
                spacing: AppSpacing.md,
                children: [
                  for (final action in actions)
                    OneTimeButton(action: action, scaler: scaler),
                ],
              );
              Widget block(Widget child) => Center(
                child: SizedBox(width: width, child: child),
              );
              return Column(
                children: [
                  Expanded(
                    child: LayoutBuilder(
                      builder: (context, area) => SingleChildScrollView(
                        child: ConstrainedBox(
                          constraints: BoxConstraints(
                            minHeight: area.maxHeight,
                          ),
                          child: Column(
                            mainAxisAlignment: MainAxisAlignment.center,
                            children: [
                              const SizedBox(height: AppSpacing.xl),
                              block(
                                Column(
                                  crossAxisAlignment:
                                      CrossAxisAlignment.stretch,
                                  children: content,
                                ),
                              ),
                              if (!pinned)
                                Padding(padding: under, child: block(buttons)),
                            ],
                          ),
                        ),
                      ),
                    ),
                  ),
                  if (pinned) Padding(padding: under, child: block(buttons)),
                ],
              );
            },
          ),
        ),
      ),
    );
  }
}

/// A button of the full width: primary or secondary.
class OneTimeButton extends StatelessWidget {
  const OneTimeButton({required this.action, required this.scaler, super.key});

  final OneTimeAction action;
  final TextScaler scaler;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final scheme = theme.colorScheme;
    final background = action.primary
        ? scheme.primary
        : scheme.surfaceContainerHighest;
    final foreground = action.primary ? scheme.onPrimary : scheme.onSurface;
    return FilledButton(
      onPressed: action.onPressed,
      style: FilledButton.styleFrom(
        backgroundColor: background,
        foregroundColor: foreground,
        overlayColor: foreground,
        minimumSize: const Size.fromHeight(kMinTouchTarget),
        padding: const EdgeInsets.symmetric(
          horizontal: AppSpacing.xl,
          vertical: AppSpacing.md,
        ),
        shape: RoundedRectangleBorder(
          borderRadius: BorderRadius.circular(AppRadius.lg),
        ),
        textStyle: theme.textTheme.titleMedium,
      ),
      child: Text(
        action.label,
        textAlign: TextAlign.center,
        textScaler: scaler,
      ),
    );
  }
}

/// Text whose words are never broken (`onboarding-and-consent.md`, 2.1).
class WholeWords extends StatelessWidget {
  const WholeWords(this.text, {this.style, this.align, this.room, super.key});

  final String text;
  final TextStyle? style;
  final TextAlign? align;

  /// The width there is, where a parent cannot wait for it to be measured.
  final double? room;

  @override
  Widget build(BuildContext context) {
    Widget fitted(double width) => Text(
      text,
      style: style,
      textAlign: align ?? TextAlign.center,
      textScaler: wordFitScaler(context, [(text, style)], width),
    );
    final known = room;
    if (known != null) return fitted(known);
    return LayoutBuilder(
      builder: (context, constraints) => fitted(constraints.maxWidth),
    );
  }
}

/// The title of a step: the screen reader starts on it, and it names the
/// screen.
class OneTimeTitle extends StatefulWidget {
  const OneTimeTitle(
    this.text, {
    this.style,
    this.room,
    this.sortKey,
    super.key,
  });

  final String text;
  final TextStyle? style;
  final double? room;
  final SemanticsSortKey? sortKey;

  @override
  State<OneTimeTitle> createState() => _OneTimeTitleState();
}

class _OneTimeTitleState extends State<OneTimeTitle> {
  final _node = GlobalKey();

  @override
  void initState() {
    super.initState();
    focusWhenEntered(context, _node);
  }

  @override
  Widget build(BuildContext context) => Semantics(
    key: _node,
    container: true,
    header: true,
    namesRoute: true,
    sortKey: widget.sortKey,
    child: SizedBox(
      width: double.infinity,
      child: WholeWords(widget.text, style: widget.style, room: widget.room),
    ),
  );
}

/// An icon with a line of text; the icon goes above it with a large font.
class OneTimePoint extends StatelessWidget {
  const OneTimePoint({required this.icon, required this.text, super.key});

  final IconData icon;
  final String text;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final picture = ExcludeSemantics(
      child: Icon(icon, size: 24, color: theme.colorScheme.onSurface),
    );
    final words = WholeWords(
      text,
      style: theme.textTheme.bodyLarge,
      align: TextAlign.start,
    );
    if (fontScaleOf(context) > 1.3) {
      return Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        spacing: AppSpacing.sm,
        children: [
          picture,
          SizedBox(width: double.infinity, child: words),
        ],
      );
    }
    return Row(
      spacing: AppSpacing.md,
      children: [
        picture,
        Expanded(child: words),
      ],
    );
  }
}

/// The mark of the product on its light tile, the same in both themes.
class ProductLogo extends StatelessWidget {
  const ProductLogo({required this.size, super.key});

  static const asset = 'assets/images/logo/logo.png';

  final double size;

  @override
  Widget build(BuildContext context) => Center(
    child: ExcludeSemantics(
      child: ClipRRect(
        borderRadius: BorderRadius.circular(size * 0.22),
        child: Image.asset(asset, width: size, height: size),
      ),
    ),
  );
}
