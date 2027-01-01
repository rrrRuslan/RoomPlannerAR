import 'dart:math';

import 'package:ar_bridge/ar_bridge.dart';
import 'package:material_ui/material_ui.dart';

/// The colors of a plan (`room-scan.md`, 7).
@immutable
class RoomPlanColors {
  const RoomPlanColors({
    required this.background,
    required this.line,
    required this.object,
    required this.objectBorder,
  });

  RoomPlanColors.of(ColorScheme scheme)
    : background = scheme.surface,
      line = scheme.onSurface,
      object = scheme.surfaceContainerHighest,
      objectBorder = scheme.outline;

  final Color background;
  final Color line;
  final Color object;
  final Color objectBorder;

  @override
  bool operator ==(Object other) =>
      other is RoomPlanColors &&
      other.background == background &&
      other.line == line &&
      other.object == object &&
      other.objectBorder == objectBorder;

  @override
  int get hashCode => Object.hash(background, line, object, objectBorder);
}

const double _wallWidth = 3;
const double _margin = 24;
const double _gap = 4;

/// The plan of a room from above: X to the right and Z down, so that it is not
/// mirrored. Without [wallLabel] no lengths are written.
class RoomPlanPainter extends CustomPainter {
  RoomPlanPainter({
    required this.model,
    required this.colors,
    this.wallLabel,
    this.labelStyle,
    this.textScaler = TextScaler.noScaling,
  });

  final RoomModel model;
  final RoomPlanColors colors;
  final String Function(double meters)? wallLabel;
  final TextStyle? labelStyle;
  final TextScaler textScaler;

  /// The corners of an object from above.
  static List<Offset> objectCorners(RoomObject object) {
    final r = object.rotation;
    final width = Offset(cos(r), -sin(r)) * (object.width / 2);
    final depth = Offset(sin(r), cos(r)) * (object.depth / 2);
    final center = _point(object.position);
    return [
      center - width - depth,
      center + width - depth,
      center + width + depth,
      center - width + depth,
    ];
  }

  static Offset _point(FloorPoint point) => Offset(point.x, point.z);

  /// From meters to [size], with the whole plan in the middle and [inset] free
  /// around it.
  static Offset Function(Offset) fit(RoomModel model, Size size, Size inset) {
    final points = [
      for (final wall in model.walls) ...[_point(wall.start), _point(wall.end)],
      for (final object in model.objects) ...objectCorners(object),
    ];
    var bounds = Rect.fromPoints(points.first, points.first);
    for (final point in points) {
      bounds = bounds.expandToInclude(Rect.fromPoints(point, point));
    }
    final scale = [
      if (bounds.width > 0) (size.width - 2 * inset.width) / bounds.width,
      if (bounds.height > 0) (size.height - 2 * inset.height) / bounds.height,
    ].fold<double?>(null, (a, b) => a == null ? b : min(a, b));
    final s = max(scale ?? 1, 0).toDouble();
    final center = size.center(Offset.zero);
    return (point) => center + (point - bounds.center) * s;
  }

  @override
  void paint(Canvas canvas, Size size) {
    final labels = {
      if (wallLabel case final label?)
        for (final wall in model.walls) wall.id: _text(label(wall.length)),
    };
    // The lengths stand outside of the walls and need their room.
    var label = Size.zero;
    for (final text in labels.values) {
      label = Size(
        max(label.width, text.width),
        max(label.height, text.height),
      );
    }
    final inset = Size(
      _margin + (labels.isEmpty ? 0 : label.width + _gap),
      _margin + (labels.isEmpty ? 0 : label.height + _gap),
    );
    final map = fit(model, size, inset);

    final fill = Paint()..color = colors.object;
    final border = Paint()
      ..color = colors.objectBorder
      ..style = PaintingStyle.stroke
      ..strokeWidth = 1;
    for (final object in model.objects) {
      final path = Path()
        ..addPolygon([for (final c in objectCorners(object)) map(c)], true);
      canvas
        ..drawPath(path, fill)
        ..drawPath(path, border);
    }

    final wallPaint = Paint()
      ..color = colors.line
      ..strokeWidth = _wallWidth
      ..strokeCap = StrokeCap.round;
    for (final wall in model.walls) {
      _wall(canvas, map, wall, wallPaint);
    }

    final outline = _inside(map);
    for (final wall in model.walls) {
      final text = labels[wall.id];
      if (text == null) continue;
      final start = map(_point(wall.start)), end = map(_point(wall.end));
      // Too short to be told from its neighbours.
      if ((end - start).distance < _margin) continue;
      final middle = (start + end) / 2;
      final out = -_inward(start, end, outline);
      final offset = Offset(
        out.dx * (text.width / 2 + _gap + _wallWidth),
        out.dy * (text.height / 2 + _gap + _wallWidth),
      );
      text.paint(
        canvas,
        middle + offset - Offset(text.width / 2, text.height / 2),
      );
    }
    for (final text in labels.values) {
      text.dispose();
    }
  }

  TextPainter _text(String text) => TextPainter(
    text: TextSpan(text: text, style: labelStyle),
    textDirection: TextDirection.ltr,
    textScaler: textScaler,
  )..layout();

  /// A wall with its openings: a gap for a door or a passage, two thin lines
  /// for a window, and the swing of a door.
  void _wall(
    Canvas canvas,
    Offset Function(Offset) map,
    Wall wall,
    Paint paint,
  ) {
    final start = map(_point(wall.start)), end = map(_point(wall.end));
    final length = wall.length;
    final along = end - start;
    Offset at(double meters) => start + along * (meters / length);
    // An automatic scan may give openings past the end or over each other.
    final openings = [
      for (final opening in model.openings)
        if (opening.wallId == wall.id)
          (
            from: (opening.offset - opening.width / 2).clamp(0.0, length),
            to: (opening.offset + opening.width / 2).clamp(0.0, length),
            type: opening.type,
          ),
    ]..sort((a, b) => a.from.compareTo(b.from));

    var drawn = 0.0;
    for (final opening in openings) {
      if (opening.from > drawn) {
        canvas.drawLine(at(drawn), at(opening.from), paint);
      }
      drawn = max(drawn, opening.to);
    }
    if (drawn < length) canvas.drawLine(at(drawn), end, paint);

    final thin = Paint()
      ..color = colors.line
      ..style = PaintingStyle.stroke
      ..strokeWidth = 1;
    final unit = along / along.distance;
    final normal = Offset(-unit.dy, unit.dx);
    final inside = _inside(map);
    for (final opening in openings) {
      final from = at(opening.from), to = at(opening.to);
      switch (opening.type) {
        case OpeningType.window:
          for (final side in [-_wallWidth, _wallWidth]) {
            canvas.drawLine(from + normal * side, to + normal * side, thin);
          }
          for (final point in [from, to]) {
            canvas.drawLine(
              point - normal * _wallWidth,
              point + normal * _wallWidth,
              thin,
            );
          }
        case OpeningType.door:
          // The scan does not know how a door opens: drawn into the room.
          final swing = _inward(start, end, inside);
          final leaf = from + swing * (to - from).distance;
          canvas.drawLine(from, leaf, thin);
          final first = (to - from).direction;
          var sweep = (leaf - from).direction - first;
          if (sweep > pi) sweep -= 2 * pi;
          if (sweep < -pi) sweep += 2 * pi;
          canvas.drawArc(
            Rect.fromCircle(center: from, radius: (to - from).distance),
            first,
            sweep,
            false,
            thin,
          );
        case OpeningType.opening:
          break;
      }
    }
  }

  /// Whether a point of the canvas is in the room: by the floor of the scan,
  /// else nearer to its middle.
  ({List<Offset> floor, Offset center}) _inside(Offset Function(Offset) map) {
    final ends = [
      for (final wall in model.walls) ...[
        map(_point(wall.start)),
        map(_point(wall.end)),
      ],
    ];
    final corners =
        model.floorOutline ??
        (model.scanMode == ScanMode.guided
            ? [for (final wall in model.walls) wall.start]
            : const <FloorPoint>[]);
    return (
      floor: [for (final point in corners) map(_point(point))],
      center: ends.reduce((a, b) => a + b) / ends.length.toDouble(),
    );
  }

  /// The normal of a wall that points into the room.
  Offset _inward(
    Offset start,
    Offset end,
    ({List<Offset> floor, Offset center}) room,
  ) {
    final unit = (end - start) / (end - start).distance;
    final normal = Offset(-unit.dy, unit.dx);
    final middle = (start + end) / 2;
    final inward = room.floor.length >= 3
        ? (Path()..addPolygon(room.floor, true)).contains(middle + normal * 2)
        : (room.center - middle).dx * normal.dx +
                  (room.center - middle).dy * normal.dy >=
              0;
    return inward ? normal : -normal;
  }

  @override
  bool shouldRepaint(RoomPlanPainter old) =>
      old.model != model ||
      old.colors != colors ||
      old.labelStyle != labelStyle ||
      old.textScaler != textScaler ||
      // The units may have changed with the settings.
      old.wallLabel != wallLabel;
}
