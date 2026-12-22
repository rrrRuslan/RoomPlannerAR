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
    final big = Uint8List(maxPartBytes + 1);
    await cache().write(LaunchPart.guide, big, null);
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
}
