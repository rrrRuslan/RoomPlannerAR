import 'dart:convert';
import 'dart:isolate';
import 'dart:typed_data';

import 'package:room_planner_ar/features/launch/domain/launch_part.dart';

/// Client limit per part, after decompression (`x-max-body-bytes`, 4 MiB).
const maxPartBytes = 4194304;

/// Nesting limit of a launch document (arrays and objects together, the root
/// counts as level 1): 64 is accepted, 65 is not. The same limit as on
/// Android (`StrictJson.MAX_DEPTH`).
const maxJsonDepth = 64;

enum PartInvalidReason { oversize, invalidStructure }

/// Result of checking one part: either the decoded document or a reason.
final class PartCheck {
  const PartCheck.valid(Map<String, dynamic> this.json) : reason = null;
  const PartCheck.invalid(PartInvalidReason this.reason) : json = null;

  final Map<String, dynamic>? json;
  final PartInvalidReason? reason;

  bool get isValid => json != null;
}

/// Same checks for network and cached bodies (`design.md` section 4, steps 1
/// and 2). Rules for single elements (step 3) are not applied here: the
/// catalog and the guide hide such elements when showing them.
PartCheck validatePart(LaunchPart part, Uint8List bytes) {
  if (bytes.length > maxPartBytes) {
    return const PartCheck.invalid(PartInvalidReason.oversize);
  }
  // A byte order mark is not JSON (RFC 8259): `utf8.decode` would drop it
  // silently, so the bytes are looked at first.
  final hasBom =
      bytes.length >= 3 &&
      bytes[0] == 0xEF &&
      bytes[1] == 0xBB &&
      bytes[2] == 0xBF;
  // Nesting before the parser, so a body of 4 MiB of `[` never reaches it.
  if (hasBom || !nestingWithinLimit(bytes)) {
    return const PartCheck.invalid(PartInvalidReason.invalidStructure);
  }
  try {
    final decoded = jsonDecode(utf8.decode(bytes));
    if (decoded is Map<String, dynamic> && _schemas[part]!.check(decoded)) {
      return PartCheck.valid(decoded);
    }
  } on Object {
    // Not UTF-8, not JSON, nested too deep: the same outcome.
  }
  return const PartCheck.invalid(PartInvalidReason.invalidStructure);
}

/// Whether the nesting of [bytes] stays within [maxJsonDepth]: one pass over
/// the bytes, no recursion. Brackets inside strings do not count; a backslash
/// inside a string escapes the next byte (so `\"` does not end the string).
/// Bytes of multi-byte UTF-8 characters are all above 0x7F and never match.
/// Malformed JSON is not judged here, that is the parser's business.
bool nestingWithinLimit(Uint8List bytes) {
  var depth = 0;
  var inString = false;
  var escaped = false;
  for (final byte in bytes) {
    if (inString) {
      if (escaped) {
        escaped = false;
      } else if (byte == 0x5C) {
        escaped = true;
      } else if (byte == 0x22) {
        inString = false;
      }
      continue;
    }
    switch (byte) {
      case 0x22: // "
        inString = true;
      case 0x5B || 0x7B: // [ {
        if (++depth > maxJsonDepth) return false;
      case 0x5D || 0x7D: // ] }
        if (depth > 0) depth--;
    }
  }
  return true;
}

/// Bodies up to this size are parsed in place: starting an isolate costs more
/// than parsing them.
const inlineParseBytes = 64 * 1024;

/// [validatePart] that moves the parsing of a large body (up to 4 MiB) to a
/// separate isolate, so that the splash animation does not stutter.
Future<PartCheck> validatePartOffMainIsolate(
  LaunchPart part,
  Uint8List bytes,
) async {
  if (bytes.length <= inlineParseBytes || bytes.length > maxPartBytes) {
    return validatePart(part, bytes);
  }
  try {
    return await Isolate.run(() => validatePart(part, bytes));
  } on Object {
    return validatePart(part, bytes);
  }
}

enum _Kind { string, boolean, integer, number, uuid, uuidList, stringList }

final _uuid = RegExp(
  r'^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$',
);

/// A JSON object: known fields by kind, nested objects.
class _Obj {
  const _Obj({this.fields = const {}, this.objects = const {}});

  final Map<String, _Kind> fields;
  final Map<String, _Obj> objects;

  /// Optional fields: `null` means "absent"; a wrong type invalidates.
  bool check(Map<String, dynamic> json) {
    for (final entry in fields.entries) {
      final value = json[entry.key];
      if (value != null && !_matches(entry.value, value)) return false;
    }
    for (final entry in objects.entries) {
      final value = json[entry.key];
      if (value == null) continue;
      if (value is! Map<String, dynamic> || !entry.value.check(value)) {
        return false;
      }
    }
    return true;
  }
}

/// An array element: an object with a mandatory UUID `id`.
class _Item extends _Obj {
  const _Item({super.fields, super.objects});

  @override
  bool check(Map<String, dynamic> json) {
    final id = json['id'];
    if (id is! String || !_uuid.hasMatch(id)) return false;
    return super.check(json);
  }
}

class _Doc {
  const _Doc({this.arrays = const {}, this.object});

  final Map<String, _Item> arrays;
  final MapEntry<String, _Obj>? object;

  bool check(Map<String, dynamic> json) {
    for (final entry in arrays.entries) {
      final list = json[entry.key];
      if (list is! List) return false; // also null: required at top level
      for (final element in list) {
        if (element is! Map<String, dynamic> || !entry.value.check(element)) {
          return false;
        }
      }
    }
    final obj = object;
    if (obj != null) {
      final value = json[obj.key];
      if (value is! Map<String, dynamic> || !obj.value.check(value)) {
        return false;
      }
    }
    return true;
  }
}

bool _matches(_Kind kind, Object value) => switch (kind) {
  _Kind.string => value is String,
  _Kind.boolean => value is bool,
  // `"12"` is not a number; `1.0` and `1e2` decode as double: not integers.
  _Kind.integer => value is int,
  _Kind.number => value is num,
  _Kind.uuid => value is String && _uuid.hasMatch(value),
  _Kind.uuidList =>
    value is List && value.every((e) => e is String && _uuid.hasMatch(e)),
  _Kind.stringList => value is List && value.every((e) => e is String),
};

const _policy = _Obj(
  fields: {
    'minVersion': _Kind.string,
    'recommendedVersion': _Kind.string,
    'storeUrl': _Kind.string,
  },
);

const _modelFile = _Obj(
  fields: {
    'url': _Kind.string,
    'format': _Kind.string,
    'sizeBytes': _Kind.integer,
    'sha256': _Kind.string,
  },
);

final Map<LaunchPart, _Doc> _schemas = {
  LaunchPart.clientConfig: const _Doc(
    object: MapEntry(
      'clients',
      _Obj(
        objects: {
          'androidNative': _policy,
          'flutterIos': _policy,
          'flutterAndroid': _policy,
        },
      ),
    ),
  ),
  LaunchPart.menu: const _Doc(
    arrays: {
      'rooms': _Item(
        fields: {
          'name': _Kind.string,
          'posterUrl': _Kind.string,
          'iconUrl': _Kind.string,
          'active': _Kind.boolean,
          'tagId': _Kind.uuid,
          'categoryIds': _Kind.uuidList,
        },
      ),
      'categories': _Item(
        fields: {
          'name': _Kind.string,
          'posterUrl': _Kind.string,
          'active': _Kind.boolean,
        },
      ),
    },
  ),
  LaunchPart.tags: const _Doc(
    arrays: {
      'tagTypes': _Item(
        fields: {'name': _Kind.string, 'isRoom': _Kind.boolean},
      ),
      'tags': _Item(
        fields: {
          'name': _Kind.string,
          'typeId': _Kind.uuid,
          'iconUrl': _Kind.string,
        },
      ),
    },
  ),
  LaunchPart.models: const _Doc(
    arrays: {
      'models': _Item(
        fields: {
          'name': _Kind.string,
          'previewUrl': _Kind.string,
          'version': _Kind.integer,
          'categoryId': _Kind.uuid,
          'tagIds': _Kind.uuidList,
        },
        objects: {
          'placement': _Obj(
            fields: {
              'surface': _Kind.string,
              'canHoldItems': _Kind.boolean,
              'canBePlacedOnItem': _Kind.boolean,
            },
          ),
          'dimensions': _Obj(
            fields: {
              'width': _Kind.number,
              'height': _Kind.number,
              'depth': _Kind.number,
            },
          ),
          'files': _Obj(objects: {'ios': _modelFile, 'android': _modelFile}),
        },
      ),
    },
  ),
  LaunchPart.guide: const _Doc(
    arrays: {
      'topics': _Item(
        fields: {
          'section': _Kind.string,
          'position': _Kind.integer,
          'title': _Kind.string,
          'iconUrl': _Kind.string,
          'videoUrl': _Kind.string,
          'platforms': _Kind.stringList,
        },
      ),
    },
  ),
};
