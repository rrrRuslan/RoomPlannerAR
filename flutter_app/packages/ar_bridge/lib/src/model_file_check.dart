/// What [ArBridge.checkModelFile] found out about a downloaded model.
enum ModelFileCheck {
  /// Opens as a 3D model: it can be inserted.
  ready,

  /// The problem is in the file: delete it and show the download error with
  /// "Tap to retry".
  ///
  /// The decoders and the engines do not say why they fail. A rare lack of
  /// memory inside of them, without a warning of the system, cannot be told
  /// from a wrong file and is [damaged] too.
  damaged,

  /// The phone, not the file: the file could not be read, there was no memory,
  /// or the engine did not start. On iOS also a name that does not end in
  /// `.usdz`, and a failure while the app had been in the background or the
  /// phone was short of memory.
  ///
  /// Do not publish the file and show the ordinary error with "Tap to retry".
  /// Never report or log it as a damaged file.
  notChecked,
}
