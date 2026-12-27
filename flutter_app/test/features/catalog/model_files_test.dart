import 'dart:io';

import 'package:flutter_test/flutter_test.dart';
import 'package:room_planner_ar/core/files/sha256.dart';
import 'package:room_planner_ar/features/catalog/data/model_file_verifier.dart';
import 'package:room_planner_ar/features/catalog/domain/catalog.dart';

import '../../support/catalog_harness.dart';

void main() {
  // FIPS 180-4 examples.
  for (final (name, input, digest) in [
    (
      'empty',
      '',
      'e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855',
    ),
    (
      'abc',
      'abc',
      'ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad',
    ),
    (
      'twoBlocks',
      'abcdbcdecdefdefgefghfghighijhijkijkljklmklmnlmnomnopnopq',
      '248d6a61d20638b8e5c026930c3e6039a33ce45964ff2167f6ecedd419db06c1',
    ),
    (
      'millionA',
      null,
      'cdc76e5c9914fb9281a1c7e284d73e67f1809a48a497200e046d39ccc7112cd0',
    ),
  ]) {
    test('modelCatalog_modelDownloadFailuresAreReported_sha256_$name', () {
      final bytes = (input ?? 'a' * 1000000).codeUnits;
      final hash = Sha256();
      // Uneven pieces, as a network stream delivers them.
      for (var from = 0; from < bytes.length; from += 7919) {
        hash.add(bytes.sublist(from, (from + 7919).clamp(0, bytes.length)));
      }
      expect(hash.close(), digest);
    });
  }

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
