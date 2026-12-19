/// Lifecycle state of the native AR session, as reported by the platform.
///
/// The states describe the camera/tracking session only and do not depend on
/// how a room is scanned or a design is restored (ADR-006 is not accepted
/// yet). Domain events such as "scan started", "plan ready" or "model placed"
/// will carry a `RoomModel` and are added once
/// `contracts/room-model.schema.json` exists.
enum ArSessionState {
  /// The session is starting: camera opening, tracking not established yet.
  initializing('initializing'),

  /// Tracking is normal.
  tracking('tracking'),

  /// Tracking is limited or paused (ARKit `.limited`, ARCore `PAUSED`), for
  /// example because of too little texture, light or excessive motion.
  limited('limited'),

  /// The session was interrupted, for example by backgrounding the app or
  /// losing the camera; it may resume.
  interrupted('interrupted'),

  /// The session was stopped by the app.
  stopped('stopped'),

  /// The session failed and cannot continue without a restart.
  failed('failed');

  const ArSessionState(this.wireName);

  /// Value sent over the event channel under the `state` key.
  final String wireName;

  /// Parses a wire value; returns `null` for values this version does not
  /// know, so newer native code does not break older Dart code.
  static ArSessionState? fromWire(Object? value) {
    for (final state in values) {
      if (state.wireName == value) return state;
    }
    return null;
  }
}
