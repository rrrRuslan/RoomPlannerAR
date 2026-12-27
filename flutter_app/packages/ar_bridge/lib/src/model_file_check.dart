/// What [ArBridge.checkModelFile] found out about a downloaded model.
enum ModelFileCheck {
  /// Opens as a 3D model: it can be inserted.
  ready,

  /// The problem is in the file, so another check gives the same: delete the
  /// file and show the download error with "Retry".
  damaged,

  /// Nothing is known about the file: it could not be read, the phone had no
  /// memory, or the engine did not start. Never treat it as [damaged]; check
  /// again later.
  notChecked,
}
