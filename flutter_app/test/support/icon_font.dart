import 'dart:io';

import 'package:flutter/services.dart';
import 'package:material_ui/material_ui.dart';

/// Without it the icons are squares, and "play" looks like "pause".
Future<void> loadIconFont() async {
  final file = File(
    '${Platform.environment['FLUTTER_ROOT']}/bin/cache/artifacts/'
    'material_fonts/MaterialIcons-Regular.otf',
  );
  final icons = FontLoader(Icons.play_arrow.fontFamily!)
    ..addFont(file.readAsBytes().then(ByteData.sublistView));
  await icons.load();
}
