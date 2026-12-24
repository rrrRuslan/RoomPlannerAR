import 'package:room_planner_ar/core/storage/local_flag.dart';
import 'package:room_planner_ar/features/permissions/data/camera_gateway.dart';
import 'package:room_planner_ar/features/permissions/domain/camera_status.dart';

class MemoryFlag implements LocalFlag {
  MemoryFlag([this.value = false]);

  bool value;

  @override
  Future<bool> isSet() async => value;

  @override
  Future<void> set(bool next) async => value = next;
}

/// The camera permission of a device: [now] is what it reports, a request
/// makes it report [after].
class FakeCameraGateway implements CameraGateway {
  CameraFacts now = const CameraFacts();
  CameraFacts after = const CameraFacts(granted: true);
  bool settingsOpen = true;

  /// Thrown by the call instead of an answer.
  Object? settingsFailure;
  Object? requestFailure;
  int requests = 0;
  int settings = 0;

  @override
  Future<CameraFacts> facts() async => now;

  @override
  Future<CameraFacts> request() async {
    requests++;
    if (requestFailure case final failure?) throw failure;
    return now = after;
  }

  @override
  Future<bool> openSettings() async {
    settings++;
    if (settingsFailure case final failure?) throw failure;
    return settingsOpen;
  }
}
