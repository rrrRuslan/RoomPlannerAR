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

/// The text in Roboto instead of the square test font, under the family names
/// of both platforms. For screens whose layout depends on how wide a word is.
Future<void> loadTextFont() async {
  final fonts =
      '${Platform.environment['FLUTTER_ROOT']}/bin/cache/artifacts/'
      'material_fonts';
  for (final family in [
    'Roboto',
    'CupertinoSystemText',
    'CupertinoSystemDisplay',
  ]) {
    final loader = FontLoader(family);
    for (final weight in ['Regular', 'Medium', 'Bold']) {
      loader.addFont(
        File('$fonts/Roboto-$weight.ttf')
            .readAsBytes()
            .then(ByteData.sublistView),
      );
    }
    await loader.load();
  }
}
