import 'dart:typed_data';
import 'dart:ui' as ui;

import 'package:ar_bridge/ar_bridge.dart';
import 'package:riverpod_annotation/riverpod_annotation.dart';
import 'package:room_planner_ar/core/ui/app_theme.dart';
import 'package:room_planner_ar/features/room_scan/presentation/room_plan_painter.dart';

part 'scan_thumbnail.g.dart';

/// The picture of a scan for its card; null when it cannot be made.
typedef ScanThumbnailRenderer = Future<Uint8List?> Function(RoomModel model);

const _size = ui.Size(600, 450);

/// The plan without lengths, in the light colors whatever the theme is: the
/// file stays when the theme changes.
Future<Uint8List?> renderScanThumbnail(RoomModel model) async {
  ui.Image? image;
  try {
    final recorder = ui.PictureRecorder();
    final canvas = ui.Canvas(recorder);
    final scheme = AppTheme.light().colorScheme;
    canvas.drawColor(scheme.surface, ui.BlendMode.src);
    // Drawn small and scaled up, so that the lines are seen on the card.
    canvas.scale(2);
    RoomPlanPainter(
      model: model,
      colors: RoomPlanColors.of(scheme),
    ).paint(canvas, _size / 2);
    final picture = recorder.endRecording();
    image = await picture.toImage(_size.width.toInt(), _size.height.toInt());
    picture.dispose();
    final bytes = await image.toByteData(format: ui.ImageByteFormat.png);
    return bytes?.buffer.asUint8List();
  } on Exception {
    return null;
  } finally {
    image?.dispose();
  }
}

@Riverpod(keepAlive: true)
ScanThumbnailRenderer scanThumbnail(Ref ref) => renderScanThumbnail;
