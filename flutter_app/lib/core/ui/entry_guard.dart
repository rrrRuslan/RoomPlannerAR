import 'package:flutter/gestures.dart';
import 'package:flutter/rendering.dart';
import 'package:flutter/widgets.dart';

/// Takes no touches for a moment after [child] has come: the second tap of a
/// double tap must not press what appeared under the finger. Nothing looks
/// disabled, and a screen reader is not held back.
class EntryGuard extends StatefulWidget {
  const EntryGuard({required this.child, super.key});

  /// Not shorter than the fade it covers, nor than a double tap. The same
  /// without the fade, under "Reduce motion".
  static const duration = kDoubleTapTimeout;

  final Widget child;

  @override
  State<EntryGuard> createState() => _EntryGuardState();
}

class _EntryGuardState extends State<EntryGuard>
    with SingleTickerProviderStateMixin {
  late final _guard = AnimationController(
    vsync: this,
    duration: EntryGuard.duration,
    // Not an animation to shorten under "Reduce motion".
    animationBehavior: AnimationBehavior.preserve,
  )..forward();

  @override
  void dispose() {
    _guard.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) =>
      _Guard(guard: _guard, child: widget.child);
}

class _Guard extends SingleChildRenderObjectWidget {
  const _Guard({required this.guard, required super.child});

  final Animation<double> guard;

  @override
  RenderObject createRenderObject(BuildContext context) => _RenderGuard(guard);
}

/// Unlike `IgnorePointer`, leaves the semantics as they are.
class _RenderGuard extends RenderProxyBox {
  _RenderGuard(this.guard);

  final Animation<double> guard;

  @override
  bool hitTest(BoxHitTestResult result, {required Offset position}) =>
      guard.isCompleted
      ? super.hitTest(result, position: position)
      : size.contains(position);
}
