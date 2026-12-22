import 'dart:io';

import 'package:flutter_test/flutter_test.dart';
import 'package:room_planner_ar/features/launch/domain/launch_part.dart';

/// The launch data does not use the generated client, so the paths and the
/// operation ids written in [LaunchPart] are checked against the contract.
void main() {
  test('appLaunch_launchDataIsLoadedOncePerColdStart_partPathsAndOperationIdsMatchTheContract', () {
    final lines = File('../contracts/openapi.yaml').readAsLinesSync();
    // path -> operationId of its `get`
    final operations = <String, String>{};
    String? path;
    for (final line in lines) {
      final pathMatch = RegExp(r'^  (/[^ :]+):\s*$').firstMatch(line);
      if (pathMatch != null) {
        path = pathMatch.group(1);
        continue;
      }
      if (RegExp(r'^\S').hasMatch(line)) path = null; // next top-level key
      final op = RegExp(r'^      operationId:\s*(\S+)\s*$').firstMatch(line);
      if (op != null && path != null) operations[path] = op.group(1)!;
    }
    expect(operations, isNotEmpty);
    for (final part in LaunchPart.values) {
      expect(
        operations[part.path],
        part.operationId,
        reason: '${part.name}: ${part.path}',
      );
    }
    expect(LaunchPart.values, hasLength(5));
  });
}
