import 'package:flutter/foundation.dart';

/// Where a catalog model stands: `Placement.surface` of the contract.
enum ModelSurface {
  /// Any horizontal surface that faces up, also real furniture.
  floor,
  wall,

  /// A horizontal surface that faces down.
  ceiling,
}

/// A downloaded catalog model for `ArEditor.addModel`.
@immutable
final class ArModel {
  const ArModel({
    required this.modelId,
    required this.version,
    required this.filePath,
    required this.surface,
    this.canHoldItems = false,
    this.canBePlacedOnItem = false,
  });

  final String modelId;
  final int version;

  /// The checked file of this platform; on iOS the name ends in `.usdz`.
  final String filePath;
  final ModelSurface surface;

  /// Not used before item on item placement (slice 7b).
  final bool canHoldItems;

  /// Not used before item on item placement (slice 7b).
  final bool canBePlacedOnItem;

  Map<String, Object> toWire() => {
    'modelId': modelId,
    'version': version,
    'filePath': filePath,
    'surface': surface.name,
    'canHoldItems': canHoldItems,
    'canBePlacedOnItem': canBePlacedOnItem,
  };
}

/// A model in the scene. The same catalog model may be placed many times, so
/// [itemId] tells the items apart; it is new in every session.
@immutable
final class PlacedModel {
  const PlacedModel({
    required this.itemId,
    required this.modelId,
    required this.version,
  });

  static PlacedModel? fromWire(Object? wire) => switch (wire) {
    {
      'itemId': final String itemId,
      'modelId': final String modelId,
      'version': final int version,
    } =>
      PlacedModel(itemId: itemId, modelId: modelId, version: version),
    _ => null,
  };

  final String itemId;
  final String modelId;
  final int version;

  @override
  bool operator ==(Object other) =>
      other is PlacedModel &&
      other.itemId == itemId &&
      other.modelId == modelId &&
      other.version == version;

  @override
  int get hashCode => Object.hash(itemId, modelId, version);

  @override
  String toString() => 'PlacedModel($itemId, $modelId v$version)';
}

/// What the editor shows (`ar-placement`): the placed models and the state of
/// the action panel.
@immutable
final class ArEditorState {
  const ArEditorState({this.placed = const [], this.mode = const EditorIdle()});

  /// Null for a state this version does not know.
  static ArEditorState? fromWire(Object? wire) {
    if (wire case {'placed': final List<Object?> placed, 'mode': final mode}) {
      final known = _modeFromWire(mode);
      if (known == null) return null;
      return ArEditorState(
        placed: List.unmodifiable(placed.map(PlacedModel.fromWire).nonNulls),
        mode: known,
      );
    }
    return null;
  }

  /// In the order of placing.
  final List<PlacedModel> placed;
  final EditorMode mode;

  @override
  bool operator ==(Object other) =>
      other is ArEditorState &&
      other.mode == mode &&
      listEquals(other.placed, placed);

  @override
  int get hashCode => Object.hash(mode, Object.hashAll(placed));

  @override
  String toString() => 'ArEditorState($mode, $placed)';
}

/// The state of the action panel.
@immutable
sealed class EditorMode {
  const EditorMode();
}

/// Nothing is pending or selected. The gestures on the placed models work only
/// here.
final class EditorIdle extends EditorMode {
  const EditorIdle();

  @override
  bool operator ==(Object other) => other is EditorIdle;

  @override
  int get hashCode => (EditorIdle).hashCode;

  @override
  String toString() => 'EditorIdle()';
}

/// The file is being opened, usually for less than a second. Next is
/// [EditorPending], or [EditorIdle] with a [ModelLoadFailed].
final class EditorLoading extends EditorMode {
  const EditorLoading({required this.modelId});

  final String modelId;

  @override
  bool operator ==(Object other) =>
      other is EditorLoading && other.modelId == modelId;

  @override
  int get hashCode => modelId.hashCode;

  @override
  String toString() => 'EditorLoading($modelId)';
}

/// The model is translucent on the reticle.
final class EditorPending extends EditorMode {
  const EditorPending({
    required this.modelId,
    required this.surface,
    required this.surfaceFits,
    required this.canConfirm,
  });

  final String modelId;

  /// For the hint after a tap on the unavailable confirmation.
  final ModelSurface surface;

  /// The reticle is on a surface of the right type and size. The native side
  /// draws the reticle; Dart only announces the change.
  final bool surfaceFits;

  /// [surfaceFits] for long enough: the confirmation is available.
  final bool canConfirm;

  @override
  bool operator ==(Object other) =>
      other is EditorPending &&
      other.modelId == modelId &&
      other.surface == surface &&
      other.surfaceFits == surfaceFits &&
      other.canConfirm == canConfirm;

  @override
  int get hashCode => Object.hash(modelId, surface, surfaceFits, canConfirm);

  @override
  String toString() =>
      'EditorPending($modelId, ${surface.name}, '
      'surfaceFits: $surfaceFits, canConfirm: $canConfirm)';
}

/// Selected by a long press; highlighted by the native side.
final class EditorSelected extends EditorMode {
  const EditorSelected({required this.itemId});

  final String itemId;

  @override
  bool operator ==(Object other) =>
      other is EditorSelected && other.itemId == itemId;

  @override
  int get hashCode => itemId.hashCode;

  @override
  String toString() => 'EditorSelected($itemId)';
}

/// Something that happened once. [ArEditorState] is already up to date when an
/// event comes. All but [ModelLoadFailed] change the design ("Discard Changes").
@immutable
sealed class ArEditorEvent {
  const ArEditorEvent();

  /// Null for an event this version does not know.
  static ArEditorEvent? fromWire(Object? wire) {
    if (wire is! Map) return null;
    if (wire case {
      'type': 'loadFailed',
      'modelId': final String modelId,
      'version': final int version,
    }) {
      return ModelLoadFailed(
        modelId: modelId,
        version: version,
        error:
            ModelLoadError.values.asNameMap()[wire['error']] ??
            ModelLoadError.unknown,
      );
    }
    final model = PlacedModel.fromWire(wire['model']);
    if (model == null) return null;
    return switch (wire['type']) {
      'placed' => ModelPlaced(model),
      'moved' => ModelMoved(model),
      'rotated' => ModelRotated(model),
      'deleted' => ModelDeleted(model),
      _ => null,
    };
  }
}

/// An event about a model of the scene.
sealed class PlacedModelEvent extends ArEditorEvent {
  const PlacedModelEvent(this.model);

  final PlacedModel model;

  @override
  bool operator ==(Object other) =>
      other is PlacedModelEvent &&
      other.runtimeType == runtimeType &&
      other.model == model;

  @override
  int get hashCode => Object.hash(runtimeType, model);

  @override
  String toString() => '$runtimeType($model)';
}

final class ModelPlaced extends PlacedModelEvent {
  const ModelPlaced(super.model);
}

/// Once, when the finger is lifted.
final class ModelMoved extends PlacedModelEvent {
  const ModelMoved(super.model);
}

/// Once, when the fingers are lifted.
final class ModelRotated extends PlacedModelEvent {
  const ModelRotated(super.model);
}

final class ModelDeleted extends PlacedModelEvent {
  const ModelDeleted(super.model);
}

/// The model cannot be shown; the scene and the panel are as before.
final class ModelLoadFailed extends ArEditorEvent {
  const ModelLoadFailed({
    required this.modelId,
    required this.version,
    required this.error,
  });

  final String modelId;
  final int version;
  final ModelLoadError error;

  @override
  bool operator ==(Object other) =>
      other is ModelLoadFailed &&
      other.modelId == modelId &&
      other.version == version &&
      other.error == error;

  @override
  int get hashCode => Object.hash(modelId, version, error);

  @override
  String toString() => 'ModelLoadFailed($modelId v$version, ${error.name})';
}

enum ModelLoadError {
  /// The file is not there or cannot be read.
  fileNotReadable,

  /// The file does not open as a 3D model.
  damaged,

  /// This platform has no editor yet (Android until task 6.4).
  notSupported,
  unknown,
}

EditorMode? _modeFromWire(Object? wire) => switch (wire) {
  {'mode': 'idle'} => const EditorIdle(),
  {'mode': 'loading', 'modelId': final String modelId} => EditorLoading(
    modelId: modelId,
  ),
  {
    'mode': 'pending',
    'modelId': final String modelId,
    'surface': final String surface,
    'surfaceFits': final bool surfaceFits,
    'canConfirm': final bool canConfirm,
  }
      when ModelSurface.values.asNameMap().containsKey(surface) =>
    EditorPending(
      modelId: modelId,
      surface: ModelSurface.values.byName(surface),
      surfaceFits: surfaceFits,
      canConfirm: canConfirm,
    ),
  {'mode': 'selected', 'itemId': final String itemId} => EditorSelected(
    itemId: itemId,
  ),
  _ => null,
};
