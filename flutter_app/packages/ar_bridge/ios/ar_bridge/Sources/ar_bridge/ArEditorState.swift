/// A catalog model as Dart passes it, without its file.
struct EditorModel: Equatable {
  let modelId: String
  let version: Int
  let surface: ModelSurface
  /// For item on item placement (slice 7b).
  let canHoldItems: Bool
  /// For item on item placement (slice 7b).
  let canBePlacedOnItem: Bool
}

extension EditorModel {
  /// `ArModel.toWire` in `lib/src/ar_editor_state.dart`.
  init?(wire: [String: Any]) {
    guard let modelId = wire["modelId"] as? String, let version = wire["version"] as? Int,
      let surface = (wire["surface"] as? String).flatMap(ModelSurface.init)
    else { return nil }
    self.init(
      modelId: modelId, version: version, surface: surface,
      canHoldItems: wire["canHoldItems"] as? Bool ?? false,
      canBePlacedOnItem: wire["canBePlacedOnItem"] as? Bool ?? false)
  }
}

/// What the editor shows, sent to Dart as one map with at most one event.
/// Parsed by `lib/src/ar_editor_state.dart`; shared examples:
/// `test/fixtures/ar_editor_updates.json`.
struct ArEditorState: Equatable {
  struct Placed: Equatable {
    let itemId: String
    let modelId: String
    let version: Int
  }

  enum Mode: Equatable {
    case idle
    case loading(modelId: String)
    case pending(modelId: String, surface: ModelSurface, surfaceFits: Bool, canConfirm: Bool)
    case selected(itemId: String)
  }

  var placed: [Placed] = []
  var mode = Mode.idle

  func wire(with event: ArEditorEvent?) -> [String: Any] {
    var wire: [String: Any] = ["placed": placed.map(\.wire), "mode": mode.wire]
    wire["event"] = event?.wire
    return wire
  }
}

enum ArEditorEvent: Equatable {
  case placed(ArEditorState.Placed)
  case moved(ArEditorState.Placed)
  case rotated(ArEditorState.Placed)
  case deleted(ArEditorState.Placed)
  case loadFailed(modelId: String, version: Int, error: ModelLoadError)

  var wire: [String: Any] {
    switch self {
    case .placed(let model): ["type": "placed", "model": model.wire]
    case .moved(let model): ["type": "moved", "model": model.wire]
    case .rotated(let model): ["type": "rotated", "model": model.wire]
    case .deleted(let model): ["type": "deleted", "model": model.wire]
    case .loadFailed(let modelId, let version, let error):
      ["type": "loadFailed", "modelId": modelId, "version": version, "error": error.rawValue]
    }
  }
}

enum ModelLoadError: String, Error {
  case fileNotReadable, damaged, unknown
}

extension ArEditorState.Placed {
  var wire: [String: Any] { ["itemId": itemId, "modelId": modelId, "version": version] }
}

extension ArEditorState.Mode {
  var wire: [String: Any] {
    switch self {
    case .idle: ["mode": "idle"]
    case .loading(let modelId): ["mode": "loading", "modelId": modelId]
    case .pending(let modelId, let surface, let surfaceFits, let canConfirm):
      [
        "mode": "pending", "modelId": modelId, "surface": surface.rawValue,
        "surfaceFits": surfaceFits, "canConfirm": canConfirm,
      ]
    case .selected(let itemId): ["mode": "selected", "itemId": itemId]
    }
  }
}
