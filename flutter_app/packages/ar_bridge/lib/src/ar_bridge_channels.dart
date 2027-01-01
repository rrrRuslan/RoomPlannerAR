/// Channel names shared by the Dart side and the native plugin classes.
///
/// The same strings are declared in `ArBridgePlugin.kt` and
/// `ArBridgePlugin.swift`; change all three together.
abstract final class ArBridgeChannels {
  /// Method channel for the capability profile and the session commands.
  static const String methods = 'com.roomplannerar.ar_bridge/methods';

  /// Event channel that streams the session states and, as `{'editor': ...}`,
  /// the changes of the editor to Dart.
  static const String sessionEvents =
      'com.roomplannerar.ar_bridge/session_events';

  /// Event channel that streams the states of a room scan.
  static const String scanEvents = 'com.roomplannerar.ar_bridge/scan_events';

  /// Platform view type of the native AR camera view.
  static const String arViewType = 'com.roomplannerar.ar_bridge/ar_view';
}

/// Method names on [ArBridgeChannels.methods].
abstract final class ArBridgeMethods {
  static const String getCapabilityProfile = 'getCapabilityProfile';
  static const String installArServices = 'installArServices';

  /// Argument: the path of the file.
  static const String checkModelFile = 'checkModelFile';

  // The session. No arguments; only startViewSnapshot returns a value.
  static const String openSession = 'openSession';
  static const String closeSession = 'closeSession';
  static const String scan = 'scan';
  static const String skip = 'skip';
  static const String confirm = 'confirm';
  static const String restart = 'restart';
  static const String startViewSnapshot = 'startViewSnapshot';

  // The editor. addModel takes `ArModel.toWire`, confirmPlacement returns a
  // bool.
  static const String addModel = 'addModel';
  static const String confirmPlacement = 'confirmPlacement';
  static const String cancelPlacement = 'cancelPlacement';
  static const String done = 'done';
  static const String deleteSelected = 'deleteSelected';

  // The room scan. openScan takes {'withTips': bool, 'units': ScanUnits.name};
  // none returns a value.
  static const String openScan = 'openScan';
  static const String startScan = 'startScan';
  static const String finishScan = 'finishScan';
  static const String closeScan = 'closeScan';

  // The guided scan. scanMark and scanSaveOpening return the name of the problem
  // or null, scanUndo the number of the removed openings.
  static const String scanMark = 'scanMark';
  static const String scanUndo = 'scanUndo';
  static const String scanSetWallHeight = 'scanSetWallHeight';
  static const String scanAddOpening = 'scanAddOpening';
  static const String scanEditOpening = 'scanEditOpening';
  static const String scanSaveOpening = 'scanSaveOpening';
  static const String scanCancelOpening = 'scanCancelOpening';
  static const String scanDeleteOpening = 'scanDeleteOpening';
  static const String scanSetLabels = 'scanSetLabels';
}
