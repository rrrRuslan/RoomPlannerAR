import 'package:riverpod_annotation/riverpod_annotation.dart';

part 'collection.g.dart';

/// The collection of analytics and crash reports as consent drives it
/// (ADR-013, section 2). The consent controller is its only caller: it says
/// when to start, stop and delete, the implementation says how. Calls come one
/// after another, never two at once.
abstract interface class CollectionControl {
  /// Events and reports are accepted or dropped, at once and without I/O: the
  /// first step of a withdrawal, taken back if it cannot be saved.
  void accept({required bool accepted});

  /// There is consent: at launch with a saved one, and right after "Allow" or
  /// the switch, when it is [fresh]: what is on the device from before it is
  /// then deleted first. While [cleanupPending], crash reporting stays off.
  Future<void> start({required bool fresh, required bool cleanupPending});

  /// The withdrawal is saved: stop, delete what is not sent, reset the id.
  Future<void> stop();

  /// At launch while the cleanup mark is set. `true` when nothing is left to
  /// delete: the mark is then removed.
  Future<bool> cleanUp();
}

/// There is no SDK yet: nothing is collected, so there is nothing to delete.
class NoCollection implements CollectionControl {
  const NoCollection();

  @override
  void accept({required bool accepted}) {}

  @override
  Future<void> start({
    required bool fresh,
    required bool cleanupPending,
  }) async {}

  @override
  Future<void> stop() async {}

  @override
  Future<bool> cleanUp() async => true;
}

@Riverpod(keepAlive: true)
CollectionControl collectionControl(Ref ref) => const NoCollection();
