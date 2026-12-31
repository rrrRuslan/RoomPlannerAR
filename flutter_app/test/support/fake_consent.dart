import 'dart:async';
import 'dart:io';

import 'package:room_planner_ar/core/analytics/collection.dart';
import 'package:room_planner_ar/features/consent/data/consent_store.dart';
import 'package:room_planner_ar/features/consent/domain/consent.dart';

class MemoryConsentStore implements ConsentStore {
  MemoryConsentStore([this.record]);

  /// A device where consent was answered before.
  MemoryConsentStore.answered({bool granted = false})
    : record = ConsentRecord(granted: granted);

  ConsentRecord? record;
  bool failWrites = false;

  /// Set to make the next writes wait for it.
  Completer<void>? gate;
  final written = <ConsentRecord>[];

  @override
  Future<ConsentRecord?> read() async => record;

  @override
  Future<void> write(ConsentRecord value) async {
    await gate?.future;
    if (failWrites) throw const FileSystemException('full');
    written.add(value);
    record = value;
  }
}

class FakeCollection implements CollectionControl {
  final calls = <String>[];

  /// What [cleanUp] answers.
  bool cleaned = true;
  bool failCleanUp = false;

  /// Set to make the next call of its kind wait for it.
  Completer<void>? cleanGate;
  Completer<void>? startGate;

  @override
  void accept({required bool accepted}) =>
      calls.add(accepted ? 'accept' : 'drop');

  @override
  Future<void> start({
    required bool fresh,
    required bool cleanupPending,
  }) async {
    calls.add(
      'start${fresh ? ' fresh' : ''}${cleanupPending ? ' cleanupPending' : ''}',
    );
    await startGate?.future;
  }

  @override
  Future<void> stop() async => calls.add('stop');

  @override
  Future<bool> cleanUp() async {
    calls.add('cleanUp');
    await cleanGate?.future;
    if (failCleanUp) throw StateError('cleanup');
    return cleaned;
  }
}
