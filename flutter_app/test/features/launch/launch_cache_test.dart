import 'dart:convert';
import 'dart:io';
import 'dart:typed_data';

import 'package:flutter_test/flutter_test.dart';
import 'package:room_planner_ar/features/launch/data/launch_cache.dart';
import 'package:room_planner_ar/features/launch/domain/launch_part.dart';
import 'package:room_planner_ar/features/launch/domain/part_validator.dart';

void main() {
  late Directory dir;
  const origin = 'https://api.example.test';

  FileLaunchCache cache({String o = origin}) => FileLaunchCache(dir, origin: o);

  setUp(() => dir = Directory.systemTemp.createTempSync('launch_cache_test'));
  tearDown(() => dir.deleteSync(recursive: true));

  test('appLaunch_launchDataCache_storesBodyByteForByteWithEtag', () async {
    // Body is not re-encoded: fields unknown to this version survive.
    final body = Uint8List.fromList(
      utf8.encode('{"topics": [],   "futureField":  1}\n'),
    );
    await cache().write(LaunchPart.guide, body, '"abc"');
    final read = await cache().read(LaunchPart.guide);
    expect(read!.body, body);
    expect(read.etag, '"abc"');
  });

  test(
    'appLaunch_launchDataCache_etagThatIsEmptyOrTooLongIsNotStored',
    () async {
      await cache().write(LaunchPart.guide, Uint8List(2), '');
      expect((await cache().read(LaunchPart.guide))!.etag, isNull);
      await cache().write(LaunchPart.guide, Uint8List(2), 'a' * 257);
      expect((await cache().read(LaunchPart.guide))!.etag, isNull);
      await cache().write(LaunchPart.guide, Uint8List(2), 'a' * 256);
      expect((await cache().read(LaunchPart.guide))!.etag, hasLength(256));
    },
  );

  test('appLaunch_launchDataCache_newWriteReplacesTheOld', () async {
    await cache().write(LaunchPart.menu, Uint8List.fromList([1]), '"1"');
    await cache().write(LaunchPart.menu, Uint8List.fromList([2]), '"2"');
    final read = await cache().read(LaunchPart.menu);
    expect(read!.body, [2]);
    expect(read.etag, '"2"');
  });

  test('appLaunch_launchDataCache_partsAreIndependent', () async {
    await cache().write(LaunchPart.menu, Uint8List.fromList([1]), null);
    expect(await cache().read(LaunchPart.models), isNull);
    expect(await cache().read(LaunchPart.menu), isNotNull);
  });

  test(
    'appLaunch_launchDataCache_corruptedCachedPartIsTreatedAsAbsent',
    () async {
      final c = cache();
      for (final part in LaunchPart.values) {
        await c.write(part, Uint8List.fromList([7, 7]), '"x"');
      }
      final menu = File('${dir.path}/${LaunchPart.menu.fileName}.part');
      menu.writeAsBytesSync([0xFF, 0x00, 0x01]); // no header
      File('${dir.path}/${LaunchPart.models.fileName}.part')
          .writeAsStringSync('{"formatVersion":1\n'); // header cut
      File('${dir.path}/${LaunchPart.tags.fileName}.part').writeAsStringSync(
        '{"formatVersion":9,"origin":"$origin","etag":null,"bodyLength":2}\nxx',
      ); // unknown format version
      expect(await c.read(LaunchPart.menu), isNull);
      expect(await c.read(LaunchPart.models), isNull);
      expect(await c.read(LaunchPart.tags), isNull);
      // The rest is still used.
      expect(await c.read(LaunchPart.guide), isNotNull);
    },
  );

  test('appLaunch_launchDataCache_truncatedBodyIsTreatedAsAbsent', () async {
    await cache().write(
      LaunchPart.guide,
      Uint8List.fromList([1, 2, 3, 4]),
      null,
    );
    final file = File('${dir.path}/${LaunchPart.guide.fileName}.part');
    final bytes = file.readAsBytesSync();
    file.writeAsBytesSync(bytes.sublist(0, bytes.length - 1));
    expect(await cache().read(LaunchPart.guide), isNull);
  });

  test('appLaunch_launchDataCache_recordOfAnotherOriginIsIgnored', () async {
    await cache().write(LaunchPart.guide, Uint8List(1), null);
    expect(await cache(o: 'https://other.test').read(LaunchPart.guide), isNull);
  });

  test('appLaunch_launchDataCache_recordOverTheLimitIsIgnored', () async {
    // `write` refuses such a body, so the record is made by hand.
    final header = jsonEncode({
      'formatVersion': 1,
      'origin': origin,
      'etag': null,
      'savedAt': 'x',
      'bodyLength': maxPartBytes + 1,
    });
    File('${dir.path}/${LaunchPart.guide.fileName}.part').writeAsBytesSync([
      ...utf8.encode(header),
      0x0A,
      ...Uint8List(maxPartBytes + 1),
    ]);
    expect(await cache().read(LaunchPart.guide), isNull);
  });

  test('appLaunch_launchDataCache_leftoverTemporaryFilesAreRemoved', () async {
    final temp = File('${dir.path}/guide.part.tmp')..writeAsStringSync('x');
    await cache().cleanUp();
    expect(temp.existsSync(), isFalse);
  });

  test('appLaunch_launchDataCache_failedWriteKeepsTheOldRecord', () async {
    final c = cache();
    await c.write(LaunchPart.guide, Uint8List.fromList([1]), '"1"');
    // A directory in place of the temporary file makes the next write fail.
    Directory('${dir.path}/guide.part.tmp').createSync();
    await expectLater(
      c.write(LaunchPart.guide, Uint8List.fromList([2]), '"2"'),
      throwsA(anything),
    );
    expect((await c.read(LaunchPart.guide))!.body, [1]);
  });

  test(
    'appLaunch_launchDataCache_etagWithNonAsciiCharactersIsNotStored',
    () async {
      await cache().write(LaunchPart.guide, Uint8List(2), '"caf\u00e9"');
      expect((await cache().read(LaunchPart.guide))!.etag, isNull);
      await cache().write(LaunchPart.guide, Uint8List(2), '"a\nb"');
      expect((await cache().read(LaunchPart.guide))!.etag, isNull);
      await cache().write(LaunchPart.guide, Uint8List(2), 'W/"ok 1"');
      expect((await cache().read(LaunchPart.guide))!.etag, 'W/"ok 1"');
    },
  );

  test('appLaunch_launchDataCache_etagWrittenByHandWithNonAsciiIsIgnoredOnRead', () async {
    await cache().write(LaunchPart.guide, Uint8List.fromList([49]), '"x"');
    final file = File('${dir.path}/${LaunchPart.guide.fileName}.part');
    file.writeAsBytesSync(
      utf8.encode(
        '${jsonEncode({'formatVersion': 1, 'origin': origin, 'etag': '"\u00e9"', 'savedAt': 'x', 'bodyLength': 1})}\n1',
      ),
    );
    final read = await cache().read(LaunchPart.guide);
    expect(read!.body, [49]);
    expect(read.etag, isNull);
  });

  test('appLaunch_launchDataPartsAreValidatedIndependently_writeOfABodyOverTheLimitIsRejected', () async {
    await cache().write(LaunchPart.menu, Uint8List.fromList([1]), '"1"');
    await expectLater(
      cache().write(LaunchPart.menu, Uint8List(maxPartBytes + 1), '"2"'),
      throwsArgumentError,
    );
    // The old record is intact; a body of exactly the limit is accepted.
    expect((await cache().read(LaunchPart.menu))!.body, [1]);
    await cache().write(LaunchPart.menu, Uint8List(maxPartBytes), null);
    expect(
      (await cache().read(LaunchPart.menu))!.body,
      hasLength(maxPartBytes),
    );
  });

  test('appLaunch_launchDataPartsAreValidatedIndependently_fileOfAnAbsurdSizeIsNotRead', () async {
    final file = File('${dir.path}/${LaunchPart.tags.fileName}.part');
    final raf = file.openSync(mode: FileMode.write);
    raf.truncateSync(maxPartBytes + FileLaunchCache.maxHeaderBytes + 1);
    raf.closeSync();
    expect(await cache().read(LaunchPart.tags), isNull);
  });

  test('appLaunch_launchDataCache_missingFileIsAnAbsentRecord', () async {
    expect(await cache().read(LaunchPart.tags), isNull);
    final missingDir = FileLaunchCache(
      Directory('${dir.path}/none'),
      origin: origin,
    );
    expect(await missingDir.read(LaunchPart.tags), isNull);
    await missingDir.cleanUp(); // does not throw
  });

  test('appLaunch_launchDataCache_writesOfOnePartRunOneAfterAnother', () async {
    final done = <int>[];
    final c = cache();
    // Started together; the last one must win and they finish in order.
    final writes = [
      for (var i = 1; i <= 5; i++)
        c
            .write(LaunchPart.models, Uint8List.fromList([i]), '"$i"')
            .then((_) => done.add(i)),
    ];
    await Future.wait(writes);
    expect(done, [1, 2, 3, 4, 5]);
    final read = await c.read(LaunchPart.models);
    expect(read!.body, [5]);
    expect(read.etag, '"5"');
    expect(dir.listSync().where((e) => e.path.endsWith('.tmp')), isEmpty);
  });

  test(
    'appLaunch_launchDataCache_aFailedWriteDoesNotBlockTheNextOne',
    () async {
      final c = cache();
      final failed = c.write(
        LaunchPart.models,
        Uint8List(maxPartBytes + 1),
        null,
      );
      final ok = c.write(LaunchPart.models, Uint8List.fromList([7]), null);
      await expectLater(failed, throwsArgumentError);
      await ok;
      expect((await c.read(LaunchPart.models))!.body, [7]);
    },
  );

  test('appLaunch_launchDataCache_etagBoundsAre0x20To0x7e', () async {
    // Same bounds as on Android: space (0x20) and tilde (0x7E) are accepted,
    // control characters, DEL (0x7F) and anything above are not.
    for (final (etag, stored) in [
      (' ', ' '),
      ('~', '~'),
      ('"a b~"', '"a b~"'),
      ('\x1f', null),
      ('\x7f', null),
      ('\t', null),
      ('"\u0080"', null),
    ]) {
      await cache().write(LaunchPart.guide, Uint8List(2), etag);
      expect(
        (await cache().read(LaunchPart.guide))!.etag,
        stored,
        reason: etag.codeUnits.toString(),
      );
    }
  });
}
