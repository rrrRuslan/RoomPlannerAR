import 'dart:io';

import 'package:flutter_test/flutter_test.dart';
import 'package:room_planner_ar/features/catalog/data/model_file_verifier.dart';
import 'package:room_planner_ar/features/catalog/domain/catalog.dart';

import '../../support/catalog_harness.dart';

void main() {
  for (final (name, format, bytes, valid) in [
    ('glb', ModelFormat.glb, glb(), true),
    ('glbWithWrongLength', ModelFormat.glb, glb().sublist(0, 40), false),
    ('glbOfAnotherVersion', ModelFormat.glb, glb()..[4] = 1, false),
    ('usdz', ModelFormat.usdz, usdz(), true),
    ('zipThatIsNotUsdz', ModelFormat.usdz, usdz('readme.txt'), false),
    ('notAZip', ModelFormat.usdz, glb(), false),
  ]) {
    test(
      'modelCatalog_modelDownloadFailuresAreReported_temporaryCheck_$name',
      () async {
        final directory = Directory.systemTemp.createTempSync('verify');
        addTearDown(() => directory.deleteSync(recursive: true));
        final file = File('${directory.path}/model')..writeAsBytesSync(bytes);

        expect(
          await const HeaderModelFileVerifier().isModel(file, format),
          valid,
        );
      },
    );
  }
}
