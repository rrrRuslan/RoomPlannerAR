import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';
import 'package:riverpod_annotation/riverpod_annotation.dart';
import 'package:room_planner_ar/features/connectivity/presentation/banner_inset.dart';
import 'package:room_planner_ar/features/launch/domain/launch_part.dart';
import 'package:room_planner_ar/features/launch/domain/update_decision.dart';
import 'package:room_planner_ar/features/launch/presentation/blocking_deferral.dart';
import 'package:room_planner_ar/features/launch/presentation/launch_flow.dart';
import 'package:room_planner_ar/features/launch/presentation/launch_loader.dart';
import 'package:room_planner_ar/features/launch/presentation/update_views.dart';
import 'package:room_planner_ar/features/launch/data/launch_providers.dart';
import 'package:room_planner_ar/features/launch/domain/launch_snapshot.dart';

part 'update_gate.g.dart';

/// The blocking screen is due in the session that follows the launch: the
/// installed version is below the minimum of the latest configuration (fresh
/// or cached), nothing defers it. Only the minimum counts here: a soft dialog
/// is never shown mid-session and writes nothing to "Later".
@Riverpod(keepAlive: true)
bool sessionUpdateRequired(Ref ref) {
  final flow = ref.watch(launchFlowProvider);
  if (!flow.proceeded) return false; // the launch route decides until then
  final snapshot = ref.watch(launchLoaderProvider);
  final config = snapshot.part(LaunchPart.clientConfig);
  final decision = decideUpdate(
    clientConfig: config.json,
    client: ref.watch(clientKindProvider),
    installedVersion: flow.installedVersion,
    configFresh: config.freshness == PartFreshness.fresh,
    allowSoft: false,
    later: null,
    now: ref.read(launchNowProvider)(),
  );
  return decision == UpdateDecision.forced &&
      ref.watch(blockingDeferralProvider).isEmpty;
}

/// Full-screen layer over the navigator (`MaterialApp.builder`): the blocking
/// update screen over any route. The screens below stay alive and keep their
/// state, but are not reachable by touch, focus or back.
class UpdateGate extends ConsumerStatefulWidget {
  const UpdateGate({required this.child, super.key});

  final Widget child;

  @override
  ConsumerState<UpdateGate> createState() => _UpdateGateState();
}

class _UpdateGateState extends ConsumerState<UpdateGate>
    with WidgetsBindingObserver {
  bool _blocked = false;

  // Registered for the whole life of the gate, before the router below it:
  // observers are asked in registration order and the first `true` wins, so
  // the system back is swallowed before it can pop a route under the screen.
  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
  }

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);
    super.dispose();
  }

  @override
  Future<bool> didPopRoute() async => _blocked;

  @override
  Widget build(BuildContext context) {
    _blocked = ref.watch(sessionUpdateRequiredProvider);
    return Stack(
      children: [
        // Hidden from the screen reader while the blocking screen is up.
        ExcludeSemantics(
          excluding: _blocked,
          // Also out of the keyboard and screen-reader focus traversal.
          child: ExcludeFocus(excluding: _blocked, child: widget.child),
        ),
        if (_blocked)
          const Positioned.fill(
            // No top bar here: the connection banner must not keep the inset
            // of the screen underneath.
            child: BannerInsetScope(
              extent: 0,
              child: Scaffold(body: ForcedUpdateView()),
            ),
          ),
      ],
    );
  }
}
