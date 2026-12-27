/// Channel names shared by the Dart side and the native plugin classes.
///
/// The same strings are declared in `ArBridgePlugin.kt` and
/// `ArBridgePlugin.swift`; change all three together.
abstract final class ArBridgeChannels {
  /// Method channel for the capability profile and the session commands.
  static const String methods = 'com.roomplannerar.ar_bridge/methods';

  /// Event channel that streams AR session events to Dart.
  static const String sessionEvents =
      'com.roomplannerar.ar_bridge/session_events';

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
}
