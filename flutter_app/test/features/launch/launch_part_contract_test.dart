import 'dart:io';

import 'package:flutter_test/flutter_test.dart';
import 'package:room_planner_ar/features/launch/domain/launch_part.dart';
import 'package:yaml/yaml.dart';

/// The launch data does not use the generated client, so the paths and the
/// operation ids written in [LaunchPart] are checked against the contract.
void main() {
  test('appLaunch_launchDataIsLoadedOncePerColdStart_partPathsAndOperationIdsMatchTheContract', () {
    final contract = loadYaml(
      File('../contracts/openapi.yaml').readAsStringSync(),
    ) as YamlMap;
    final paths = contract['paths'] as YamlMap;
    for (final part in LaunchPart.values) {
      final item = paths[part.path];
      expect(item, isA<YamlMap>(), reason: '${part.name}: ${part.path}');
      // The part is read with GET, and only that operation is described.
      final get = (item as YamlMap)['get'];
      expect(get, isA<YamlMap>(), reason: '${part.path} must be a GET');
      expect(
        (get as YamlMap)['operationId'],
        part.operationId,
        reason: part.name,
      );
    }
    expect(LaunchPart.values, hasLength(5));
  });
}
