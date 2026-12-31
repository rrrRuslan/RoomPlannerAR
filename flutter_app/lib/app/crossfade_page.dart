import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/ui/entry_guard.dart';

/// A page of the first launch and the main screen after it: it fades in
/// (`onboarding-and-consent.md`, 7); how it is covered stays the platform's.
class CrossfadePage<T> extends Page<T> {
  const CrossfadePage({required this.child, super.key});

  final Widget child;

  @override
  Route<T> createRoute(BuildContext context) => _CrossfadeRoute<T>(this);
}

class _CrossfadeRoute<T> extends PageRoute<T>
    with MaterialRouteTransitionMixin<T> {
  _CrossfadeRoute(CrossfadePage<T> page) : super(settings: page);

  @override
  Widget buildContent(BuildContext context) =>
      EntryGuard(child: (settings as CrossfadePage<T>).child);

  @override
  bool get maintainState => true;

  @override
  Duration get transitionDuration => const Duration(milliseconds: 200);

  @override
  Widget buildTransitions(
    BuildContext context,
    Animation<double> animation,
    Animation<double> secondaryAnimation,
    Widget child,
  ) => FadeTransition(
    opacity: MediaQuery.disableAnimationsOf(context)
        ? kAlwaysCompleteAnimation
        : animation,
    // The next screen takes the focus before it is fully visible.
    alwaysIncludeSemantics: true,
    child: super.buildTransitions(
      context,
      kAlwaysCompleteAnimation,
      secondaryAnimation,
      child,
    ),
  );
}
