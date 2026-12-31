import 'dart:async';
import 'dart:io';

import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:room_planner_ar/core/analytics/collection.dart';
import 'package:room_planner_ar/features/consent/data/consent_store.dart';
import 'package:room_planner_ar/features/consent/domain/consent.dart';
import 'package:room_planner_ar/features/consent/presentation/consent_controller.dart';

import '../../support/fake_consent.dart';

const before = 'analytics_consentBeforeDataCollection';
const later = 'analytics_consentCanBeChangedLater';

void main() {
  late MemoryConsentStore store;
  late FakeCollection collection;

  setUp(() {
    store = MemoryConsentStore();
    collection = FakeCollection();
  });

  Future<Consent> open() async {
    final container = ProviderContainer(
      overrides: [
        consentStoreProvider.overrideWithValue(store),
        collectionControlProvider.overrideWithValue(collection),
      ],
    );
    addTearDown(container.dispose);
    await container.read(consentProvider.future);
    await pumpEventQueue();
    return container.read(consentProvider.notifier);
  }

  Future<bool> save(Consent consent, {required bool granted}) async {
    final saved = await consent.save(granted: granted);
    await pumpEventQueue();
    return saved;
  }

  test('${before}_nothingStartsWithoutAnAnswer', () async {
    await open();
    expect(collection.calls, isEmpty);
    expect(store.written, isEmpty);
  });

  test('${before}_userGrantsConsentOnFirstLaunch', () async {
    final consent = await open();
    expect(await save(consent, granted: true), isTrue);
    expect(store.record, const ConsentRecord(granted: true));
    expect(collection.calls, ['accept', 'start fresh']);
  });

  test('${before}_userDeclinesConsent', () async {
    final consent = await open();
    expect(await save(consent, granted: false), isTrue);
    expect(store.record, const ConsentRecord(granted: false));
    // Nothing ran, so there is nothing to stop or delete.
    expect(collection.calls, isEmpty);
  });

  for (final granted in [true, false]) {
    test(
      '${before}_answerCannotBeStored_${granted ? 'allow' : 'deny'}',
      () async {
        store.failWrites = true;
        final consent = await open();
        expect(await save(consent, granted: granted), isFalse);
        expect(store.record, isNull);
        expect(collection.calls, isEmpty);
      },
    );
  }

  test('${before}_aSavedConsentStartsAtLaunch', () async {
    store = MemoryConsentStore.answered(granted: true);
    await open();
    expect(collection.calls, ['start']);
  });

  test('${later}_userRevokesConsent', () async {
    store = MemoryConsentStore.answered(granted: true);
    final consent = await open();
    collection.calls.clear();

    expect(await save(consent, granted: false), isTrue);

    // Dropped before the write, stopped and deleted after it.
    expect(collection.calls, ['drop', 'stop']);
    expect(
      store.record,
      const ConsentRecord(granted: false, cleanupPending: true),
    );
  });

  test('${later}_userGrantsConsentAfterDeclining', () async {
    store = MemoryConsentStore.answered();
    final consent = await open();
    expect(await save(consent, granted: true), isTrue);
    expect(collection.calls, ['accept', 'start fresh']);
  });

  test('${later}_consentSettingCannotBeStored_on', () async {
    store = MemoryConsentStore.answered(granted: true)..failWrites = true;
    final consent = await open();
    collection.calls.clear();

    expect(await save(consent, granted: false), isFalse);

    expect(store.record, const ConsentRecord(granted: true));
    expect(collection.calls, ['drop', 'accept']);
  });

  test('${later}_theCleanupMarkGoesAtTheNextLaunch', () async {
    store = MemoryConsentStore(
      const ConsentRecord(granted: false, cleanupPending: true),
    );
    await open();
    expect(collection.calls, ['cleanUp']);
    expect(store.record, const ConsentRecord(granted: false));
  });

  test('${later}_theCleanupMarkStaysWhileSomethingIsLeft', () async {
    store = MemoryConsentStore(
      const ConsentRecord(granted: true, cleanupPending: true),
    );
    collection.cleaned = false;
    await open();
    expect(collection.calls, ['cleanUp', 'start cleanupPending']);
    expect(store.written, isEmpty);
  });

  test('${later}_grantedAgainBeforeTheCleanupKeepsTheMark', () async {
    store = MemoryConsentStore.answered(granted: true);
    final consent = await open();
    await save(consent, granted: false);
    collection.calls.clear();

    await save(consent, granted: true);

    expect(
      store.record,
      const ConsentRecord(granted: true, cleanupPending: true),
    );
    expect(collection.calls, ['accept', 'start fresh cleanupPending']);
  });

  group('file', () {
    late Directory directory;

    setUp(() async {
      directory = await Directory.systemTemp.createTemp('consent');
      addTearDown(() => directory.delete(recursive: true));
    });

    FileConsentStore file() => FileConsentStore(() async => directory);

    test('${before}_theDecisionIsKeptOnTheDevice', () async {
      expect(await file().read(), isNull);
      const record = ConsentRecord(granted: true, cleanupPending: true);
      await file().write(record);
      expect(await file().read(), record);
    });

    test('${before}_anUnreadableDecisionIsNoAnswer', () async {
      for (final content in ['', 'granted', '{"granted":"yes"}']) {
        await File('${directory.path}/consent').writeAsString(content);
        expect(await file().read(), isNull, reason: content);
      }
    });

    test('${before}_aFailedWriteKeepsWhatWasSaved', () async {
      await file().write(const ConsentRecord(granted: false));
      // The temporary file cannot be created over a directory.
      await Directory('${directory.path}/consent.tmp').create();
      await expectLater(
        file().write(const ConsentRecord(granted: true)),
        throwsA(isA<FileSystemException>()),
      );
      expect(await file().read(), const ConsentRecord(granted: false));
    });
  });

  group('an overlap with the cleanup', () {
    const marked = ConsentRecord(granted: true, cleanupPending: true);
    const withdrawn = ConsentRecord(granted: false, cleanupPending: true);

    Future<Consent> openMarked() async {
      store.record = marked;
      collection.cleanGate = Completer<void>();
      return open();
    }

    Future<void> release(Completer<void> gate) async {
      gate.complete();
      await pumpEventQueue();
    }

    test('${later}_withdrawalDuringTheCleanupStays', () async {
      final consent = await openMarked();
      await save(consent, granted: false);
      await release(collection.cleanGate!);

      expect(store.record, withdrawn);
      expect(collection.calls, ['cleanUp', 'drop', 'stop']);
    });

    test('${later}_withdrawalStillBeingSavedWhenTheCleanupEnds', () async {
      final consent = await openMarked();
      final write = store.gate = Completer<void>();
      final saved = consent.save(granted: false);
      await pumpEventQueue();
      await release(collection.cleanGate!);
      await release(write);

      expect(await saved, isTrue);
      expect(store.record, withdrawn);
      expect(collection.calls, ['cleanUp', 'drop', 'stop']);
    });

    test('${later}_onThenOffWhileBusyStartsNothing', () async {
      store.record = const ConsentRecord(granted: false, cleanupPending: true);
      collection.cleanGate = Completer<void>();
      final consent = await open();
      await save(consent, granted: true);
      await save(consent, granted: false);
      await release(collection.cleanGate!);

      expect(store.record, withdrawn);
      expect(collection.calls, ['cleanUp', 'drop', 'stop']);
    });

    test('${later}_grantedAgainDuringTheCleanupStartsOnce', () async {
      final consent = await openMarked();
      await save(consent, granted: false);
      await save(consent, granted: true);
      await release(collection.cleanGate!);

      expect(store.record!.granted, isTrue);
      expect(collection.calls.where((c) => c.startsWith('start')), [
        'start fresh cleanupPending',
      ]);
    });

    test('${later}_aWithdrawalThatIsNotSavedKeepsTheStart', () async {
      store.record = const ConsentRecord(granted: false, cleanupPending: true);
      collection.cleanGate = Completer<void>();
      final consent = await open();
      await save(consent, granted: true);
      store.failWrites = true;
      expect(await save(consent, granted: false), isFalse);
      store.failWrites = false;
      await release(collection.cleanGate!);

      expect(store.record!.granted, isTrue);
      expect(collection.calls.last, startsWith('start fresh'));
      expect(collection.calls, isNot(contains('stop')));
    });

    test('${later}_aFailedCleanupKeepsTheMarkAndTheConsent', () async {
      store.record = marked;
      collection.failCleanUp = true;
      final consent = await open();

      expect(store.record, marked);
      expect(collection.calls, ['cleanUp']);
      // Nor later in the same session.
      await save(consent, granted: false);
      await save(consent, granted: true);
      expect(store.record!.granted, isTrue);
      expect(store.record!.cleanupPending, isTrue);
      expect(collection.calls.where((c) => c.startsWith('start')), isEmpty);
    });

    test('${later}_theStartGoesOnWhenTheMarkCannotBeRemoved', () async {
      store
        ..record = marked
        ..failWrites = true;
      await open();

      expect(store.record, marked);
      expect(collection.calls, ['cleanUp', 'start']);
    });
  });
}
