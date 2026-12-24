import 'dart:async';

import 'package:ar_bridge/ar_bridge.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/features/ar_session/presentation/ar_screen_controller.dart';
import 'package:room_planner_ar/features/ar_session/presentation/ar_session_view.dart';

/// The route of the AR session of a new design.
class ArSessionScreen extends ConsumerWidget {
  const ArSessionScreen({required this.onExit, super.key});

  final VoidCallback onExit;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final state = ref.watch(arScreenProvider);
    final screen = ref.read(arScreenProvider.notifier);
    // "Back" on Android leaves like "Cancel"; iOS has no swipe back here.
    return PopScope(
      canPop: Theme.of(context).platform != TargetPlatform.iOS,
      child: ArSessionView(
        state: state,
        camera: const ArView(),
        onExit: onExit,
        onScan: () => unawaited(screen.scan()),
        onSkip: () => unawaited(screen.skip()),
        onConfirm: () => unawaited(screen.confirm()),
        onRestart: () => unawaited(screen.restart()),
        onRetry: () => unawaited(screen.retry()),
      ),
    );
  }
}
