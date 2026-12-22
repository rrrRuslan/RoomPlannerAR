import 'package:flutter_test/flutter_test.dart';
import 'package:room_planner_ar/features/launch/domain/later_record.dart';
import 'package:room_planner_ar/features/launch/domain/app_version.dart';
import 'package:room_planner_ar/features/launch/domain/update_decision.dart';

final _now = DateTime.utc(2026, 12, 22, 12);

Map<String, dynamic> _config({
  Object? min,
  Object? recommended,
  String client = 'flutterIos',
}) => {
  'clients': {
    client: {'minVersion': ?min, 'recommendedVersion': ?recommended},
  },
};

UpdateDecision _decide(
  Map<String, dynamic>? config, {
  String? installed = '2.0.5',
  ClientKind client = ClientKind.flutterIos,
  bool fresh = true,
  bool allowSoft = true,
  LaterRecord? later,
}) => decideUpdate(
  clientConfig: config,
  client: client,
  installedVersion: installed,
  configFresh: fresh,
  allowSoft: allowSoft,
  later: later,
  now: _now,
);

LaterRecord _later(String version, Duration ago) => LaterRecord(
  version: AppVersion.tryParse(version)!,
  postponedAt: _now.subtract(ago),
);

void main() {
  group('appLaunch_forcedUpdateBlocksTheApp', () {
    test('versionBelowMinimumIsForced', () {
      expect(_decide(_config(min: '2.1.0')), UpdateDecision.forced);
    });

    test('versionMeetsTheMinimumIsNotForced', () {
      expect(_decide(_config(min: '2.0.5')), UpdateDecision.none);
      expect(_decide(_config(min: '2.0.0')), UpdateDecision.none);
    });

    test('versionsAreSetPerClient', () {
      // 2.1.0 for another client, 1.4.0 for this one, installed 1.5.0.
      final config = {
        'clients': {
          'androidNative': {'minVersion': '2.1.0'},
          'flutterAndroid': {'minVersion': '1.4.0'},
        },
      };
      expect(
        _decide(config, installed: '1.5.0', client: ClientKind.flutterAndroid),
        UpdateDecision.none,
      );
      // Without its own entry there is no check at all.
      expect(
        _decide(config, installed: '0.1.0', client: ClientKind.flutterIos),
        UpdateDecision.none,
      );
    });

    test('cachedConfigurationAlsoForces', () {
      expect(
        _decide(_config(min: '2.1.0'), fresh: false),
        UpdateDecision.forced,
      );
    });

    test('minimumHigherThanRecommendedShowsOnlyTheForcedScreen', () {
      final config = _config(min: '2.3.0', recommended: '2.2.0');
      expect(_decide(config, installed: '2.1.0'), UpdateDecision.forced);
    });
  });

  group('appLaunch_versionComparison', () {
    test('invalidValuesInConfigurationAreIgnoredIndividually', () {
      expect(_decide(_config(min: 'abc')), UpdateDecision.none);
      // Invalid minimum, valid recommendation: the recommendation applies.
      expect(
        _decide(_config(min: 'abc', recommended: '2.2.0')),
        UpdateDecision.soft,
      );
      // Valid minimum, invalid recommendation.
      expect(
        _decide(_config(min: '2.1.0', recommended: 'x')),
        UpdateDecision.forced,
      );
      expect(_decide(_config(min: 5)), UpdateDecision.none);
    });

    test('invalidInstalledVersionGivesNoDialogs', () {
      final config = _config(min: '9.0.0', recommended: '9.1.0');
      expect(_decide(config, installed: 'dev'), UpdateDecision.none);
      expect(_decide(config, installed: null), UpdateDecision.none);
    });

    test('buildNumberOfTheInstalledVersionIsIgnored', () {
      expect(
        _decide(_config(min: '2.1.0'), installed: '2.1.0+15'),
        UpdateDecision.none,
      );
    });

    test('missingConfigurationSkipsTheCheck', () {
      expect(_decide(null), UpdateDecision.none);
    });
  });

  group('appLaunch_softUpdateCanBePostponed', () {
    final config = _config(min: '2.0.0', recommended: '2.2.0');

    test('versionBelowRecommendedShowsTheDialog', () {
      expect(_decide(config, installed: '2.1.0'), UpdateDecision.soft);
    });

    test('noSoftUpdateOnCachedConfiguration', () {
      expect(
        _decide(config, installed: '2.1.0', fresh: false),
        UpdateDecision.none,
      );
    });

    test('noSoftUpdateMidSession', () {
      expect(
        _decide(config, installed: '2.1.0', allowSoft: false),
        UpdateDecision.none,
      );
    });

    test('postponedForTheSameVersionLessThan168HoursSilencesTheDialog', () {
      for (final ago in [
        Duration.zero,
        const Duration(hours: 167, minutes: 59),
      ]) {
        expect(
          _decide(config, installed: '2.1.0', later: _later('2.2.0', ago)),
          UpdateDecision.none,
        );
      }
    });

    test('dialogReturnsAfterSevenDays', () {
      expect(
        _decide(
          config,
          installed: '2.1.0',
          later: _later('2.2.0', const Duration(hours: 168)),
        ),
        UpdateDecision.soft,
      );
    });

    test('newRecommendedVersionShowsTheDialogAgain', () {
      final newer = _config(min: '2.0.0', recommended: '2.3.0');
      expect(
        _decide(
          newer,
          installed: '2.1.0',
          later: _later('2.2.0', const Duration(days: 1)),
        ),
        UpdateDecision.soft,
      );
      // Also a lower one.
      final lower = _config(min: '2.0.0', recommended: '2.1.5');
      expect(
        _decide(
          lower,
          installed: '2.1.0',
          later: _later('2.2.0', const Duration(days: 1)),
        ),
        UpdateDecision.soft,
      );
    });

    test('clockSetBackShowsTheDialog', () {
      expect(
        _decide(
          config,
          installed: '2.1.0',
          later: _later('2.2.0', const Duration(hours: -3)),
        ),
        UpdateDecision.soft,
      );
    });

    test('normalisedVersionMatchesTheStoredOne', () {
      // 2.2 and 2.2.0+3 are the same recommended version.
      expect(
        _decide(
          _config(recommended: '2.2.0+3'),
          installed: '2.1.0',
          later: _later('2.2', const Duration(days: 1)),
        ),
        UpdateDecision.none,
      );
    });
  });
}
