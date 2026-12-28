import 'dart:io';

import 'package:ar_bridge/ar_bridge.dart';
import 'package:riverpod_annotation/riverpod_annotation.dart';
import 'package:room_planner_ar/core/platform/scan_support.dart';

part 'model_file_verifier.g.dart';

/// Whether a downloaded file opens as a 3D model. Never throws. The name of
/// the file ends in the extension of its format: iOS opens nothing else. The
/// file stays unchanged until the answer.
typedef ModelFileVerifier = Future<ModelFileCheck> Function(File file);

@riverpod
ModelFileVerifier modelFileVerifier(Ref ref) {
  final bridge = ref.watch(arBridgeProvider);
  return (file) => bridge.checkModelFile(file.path);
}
