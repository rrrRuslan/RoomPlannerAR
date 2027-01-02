/// RoomPlannerAR native AR bridge.
///
/// Dart receives only the capability profile, session events and `RoomModel`
/// values; AR itself runs natively (docs/PROJECT.md, 11.1).
library;

export 'src/ar_bridge.dart';
export 'src/ar_bridge_channels.dart';
export 'src/ar_editor.dart' show ArEditor;
export 'src/ar_editor_state.dart';
export 'src/ar_services_install_result.dart';
export 'src/ar_session.dart' show ArSession;
export 'src/ar_session_state.dart';
export 'src/ar_view.dart';
export 'src/device_capability_profile.dart';
export 'src/guided_capture.dart';
export 'src/guided_scan.dart' show GuidedScan, ScanLabels;
export 'src/model_file_check.dart';
export 'src/room_model.dart';
export 'src/room_scan.dart' show RoomScan;
export 'src/room_scan_state.dart';
