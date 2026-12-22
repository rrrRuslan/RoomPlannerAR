import 'dart:convert';
import 'dart:io';

import 'package:flutter_test/flutter_test.dart';
import 'package:room_planner_ar/features/launch/data/launch_prefs.dart';
import 'package:room_planner_ar/features/launch/domain/app_version.dart';
import 'package:room_planner_ar/features/launch/domain/later_record.dart';

void main() {
  late Directory dir;
  FileLaunchPrefs prefs() => FileLaunchPrefs(dir);
  File later() => File('${dir.path}/later.json');

  setUp(() => dir = Directory.systemTemp.createTempSync('launch_prefs_test'));
  tearDown(() => dir.deleteSync(recursive: true));

  test('appLaunch_brandedSplashOnColdStart_noMarkMeansFirstLaunch', () async {
    expect(await prefs().isFirstLaunchDone(), isFalse);
  });

  test('appLaunch_brandedSplashOnColdStart_markSurvivesARestart', () async {
    await prefs().markFirstLaunchDone();
    expect(await prefs().isFirstLaunchDone(), isTrue);
    expect(await FileLaunchPrefs(dir).isFirstLaunchDone(), isTrue);
  });

  test(
    'appLaunch_brandedSplashOnColdStart_missingDirectoryIsFirstLaunch',
    () async {
      final missing = FileLaunchPrefs(Directory('${dir.path}/nope/deeper'));
      expect(await missing.isFirstLaunchDone(), isFalse);
      // Writing creates the directory.
      await missing.markFirstLaunchDone();
      expect(await missing.isFirstLaunchDone(), isTrue);
    },
  );

  group('appLaunch_softUpdateCanBePostponed_laterRecord', () {
    test('absentRecordIsNull', () async {
      expect(await prefs().readLater(), isNull);
    });

    test('storesTheNormalisedVersionAndUtcTime', () async {
      final at = DateTime.parse('2026-12-20T10:00:00+02:00'); // not UTC
      await prefs().writeLater(
        LaterRecord(version: AppVersion.tryParse('2.1+15')!, postponedAt: at),
      );
      final json = jsonDecode(later().readAsStringSync()) as Map;
      expect(json['version'], '2.1.0');
      expect(json['postponedAt'], '2026-12-20T08:00:00.000Z');
      final read = (await prefs().readLater())!;
      expect(read.version, AppVersion.tryParse('2.1.0'));
      expect(read.postponedAt.isUtc, isTrue);
      expect(read.postponedAt, at.toUtc());
    });

    test('newRecordReplacesTheOldOne', () async {
      final at = DateTime.utc(2026, 12, 1);
      await prefs().writeLater(
        LaterRecord(version: AppVersion.tryParse('2.1.0')!, postponedAt: at),
      );
      await prefs().writeLater(
        LaterRecord(version: AppVersion.tryParse('2.2.0')!, postponedAt: at),
      );
      expect(
        (await prefs().readLater())!.version,
        AppVersion.tryParse('2.2.0'),
      );
    });

    for (final (name, content) in [
      ('notJson', 'garbage'),
      ('notAnObject', '[1,2]'),
      ('missingVersion', '{"postponedAt":"2026-12-01T00:00:00Z"}'),
      (
        'invalidVersion',
        '{"version":"abc","postponedAt":"2026-12-01T00:00:00Z"}',
      ),
      ('missingTime', '{"version":"2.1.0"}'),
      ('invalidTime', '{"version":"2.1.0","postponedAt":"yesterday"}'),
      ('wrongTypes', '{"version":5,"postponedAt":7}'),
      ('empty', ''),
    ]) {
      test('unreadableRecordIsNullSoTheDialogIsShown_$name', () async {
        later().writeAsStringSync(content);
        expect(await prefs().readLater(), isNull);
      });
    }

    test('writeIsAtomicAFailedWriteLeavesNoTemporaryFile', () async {
      final at = DateTime.utc(2026, 12, 1);
      // The rename fails: a non-empty directory sits in place of the target.
      Directory(later().path).createSync();
      File('${later().path}/keep').writeAsStringSync('x');
      await expectLater(
        prefs().writeLater(
          LaterRecord(version: AppVersion.tryParse('2.2.0')!, postponedAt: at),
        ),
        throwsA(isA<FileSystemException>()),
      );
      expect(dir.listSync().map((e) => e.path.split('/').last).toList(), [
        'later.json',
      ], reason: 'the failed write removed its own temporary file');
      expect(Directory(later().path).existsSync(), isTrue);
    });

    test('concurrentWritesDoNotShareATemporaryFile', () async {
      final at = DateTime.utc(2026, 12, 1);
      final writes = [
        for (final v in ['2.1.0', '2.2.0', '2.3.0', '2.4.0'])
          prefs().writeLater(
            LaterRecord(version: AppVersion.tryParse(v)!, postponedAt: at),
          ),
        for (var i = 0; i < 3; i++) prefs().markFirstLaunchDone(),
      ];
      await Future.wait(writes);
      // One complete record, whichever write came last; nothing left over.
      expect((await prefs().readLater()), isNotNull);
      expect(await prefs().isFirstLaunchDone(), isTrue);
      expect(
        dir.listSync().map((e) => e.path.split('/').last).toList()..sort(),
        ['first_launch_done', 'later.json'],
      );
    });

    test('successfulWriteLeavesNoTemporaryFile', () async {
      await prefs().writeLater(
        LaterRecord(
          version: AppVersion.tryParse('2.1.0')!,
          postponedAt: DateTime.utc(2026, 12, 1),
        ),
      );
      expect(dir.listSync().map((e) => e.path.split('/').last), ['later.json']);
    });
  });
}
