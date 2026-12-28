import 'package:flutter/widgets.dart';
import 'package:room_planner_ar/features/catalog/presentation/catalog_ui.dart';

/// Moves a screen reader to [key] on the screen of [context] once the route
/// that covered it is gone: until then the screen has no semantics.
void focusWhenUncovered(BuildContext context, GlobalKey key) {
  final covering = ModalRoute.of(context)?.secondaryAnimation;
  if (covering == null || covering.isDismissed) return focusSemantics(key);
  void changed(AnimationStatus status) {
    if (!status.isDismissed) return;
    covering.removeStatusListener(changed);
    focusSemantics(key);
  }

  covering.addStatusListener(changed);
}
