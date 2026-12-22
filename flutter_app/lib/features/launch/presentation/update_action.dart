import 'package:riverpod_annotation/riverpod_annotation.dart';
import 'package:room_planner_ar/features/launch/data/update_platform.dart';
import 'package:room_planner_ar/features/launch/domain/launch_part.dart';
import 'package:room_planner_ar/features/launch/domain/store_link.dart';
import 'package:room_planner_ar/features/launch/domain/update_decision.dart';
import 'package:room_planner_ar/features/launch/presentation/launch_flow.dart';
import 'package:room_planner_ar/features/launch/presentation/launch_loader.dart';

part 'update_action.g.dart';

enum UpdateOutcome {
  /// The store page opened; the screen or dialog stays.
  opened,

  /// Flutter Android: no store listing, nothing was opened.
  testChannelMessage,

  /// Neither the store nor the fallback link could be opened.
  storeUnavailable,
}

/// What "Update" does (spec `app-launch`, "Update action opens the store
/// page"): the configured link if it passes the allowed forms, else the
/// standard page; on Flutter Android nothing is opened, only a message.
class UpdateAction {
  const UpdateAction(this._run);

  final Future<UpdateOutcome> Function() _run;

  Future<UpdateOutcome> call() => _run();
}

@Riverpod(keepAlive: true)
UpdateAction updateAction(Ref ref) => UpdateAction(() async {
  final client = ref.read(clientKindProvider);
  if (client == ClientKind.flutterAndroid) {
    // The configured link is not even read.
    return UpdateOutcome.testChannelMessage;
  }
  final configured = storeUrlOf(
    ref.read(launchLoaderProvider).part(LaunchPart.clientConfig).json,
    client,
  );
  final links = storeLinksFor(
    client: client,
    configured: configured,
    appStoreId: ref.read(configuredAppStoreIdProvider),
  );
  final launcher = ref.read(storeLauncherProvider);
  for (final link in links) {
    if (await launcher.open(link)) return UpdateOutcome.opened;
  }
  return UpdateOutcome.storeUnavailable;
});
