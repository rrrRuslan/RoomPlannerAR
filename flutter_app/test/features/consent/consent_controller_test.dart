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
}
